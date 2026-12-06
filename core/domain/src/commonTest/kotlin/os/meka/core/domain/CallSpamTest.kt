package os.meka.core.domain

import os.meka.core.testing.SyncWorld
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Spam call protection (build plan "Call assistant live — polish" 8b): the decision table, the block list, contact numbers. */
class CallSpamTest {
    private val t = 1_791_360_000_000L
    private val lists = PeopleLists(family = setOf("Jordan"), alwaysNotify = setOf("Ada"))
        .withNumber("Jordan", "+447700900111")
        .withNumber("Ada", "07700 900222")
    private val scam = "01632 960691"
    private val blocked = setOf(BlockedCallerRules.keyOf(scam)!!)

    private fun decide(
        number: String?, on: Boolean = true, atWork: Boolean = false, signals: CallSignals = CallSignals.NONE,
        recent: List<ScreenedCall> = emptyList(), block: Set<String> = blocked, protection: Boolean = true,
    ) = CallScreeningRules.decide(on, atWork, number, lists, recent, t, block, signals, spamProtection = protection)

    @Test
    fun aBlockedNumberIsRejectedAnyTimeEvenWithTheAssistantOff() {
        for (on in listOf(true, false)) for (atWork in listOf(true, false)) {
            val d = decide("+441632960691", on = on, atWork = atWork)
            assertEquals(CallVerdict.BLOCK, d.verdict, "on=$on atWork=$atWork")
            assertEquals(CallReason.BLOCKED, d.reason)
        }
        // Written any way, it is the same number.
        assertEquals(CallVerdict.BLOCK, decide("01632960691").verdict)
    }

    @Test
    fun familyListedContactsAndPeopleMekaCalledAreNeverBlockedOrTreatedAsSpam() {
        val mine = setOf(CallScreeningRules.callerKey("07700900111"), CallScreeningRules.callerKey("07700900222"), CallScreeningRules.callerKey("07700900333"))
        assertEquals(CallReason.OFF_WORK, decide("07700 900111", block = mine).reason)
        assertEquals(CallReason.OFF_WORK, decide("+447700900222", block = mine, signals = CallSignals(verificationFailed = true)).reason)
        assertTrue(decide("07700900333", block = mine, signals = CallSignals(knownContact = true)).rings)
        assertTrue(decide("07700900333", block = mine, signals = CallSignals(calledRecently = true, verificationFailed = true)).rings)
        assertEquals(CallVerdict.BLOCK, decide("07700900333", block = mine).verdict)
        // At work family still rings as family.
        assertEquals(CallReason.FAMILY, decide("07700900111", atWork = true, block = mine).reason)
    }

    @Test
    fun aNumberThatFailedTheCallerCheckIsBlockedWithSpamProtectionOnWhateverTheAssistantSwitchSays() {
        for (on in listOf(true, false)) for (atWork in listOf(true, false)) {
            val d = decide("01632 960000", on = on, atWork = atWork, signals = CallSignals(verificationFailed = true))
            assertEquals(CallVerdict.BLOCK, d.verdict, "on=$on atWork=$atWork")
            assertEquals(CallReason.AUTO_BLOCKED, d.reason)
        }
        // Spam protection off (Advanced): as before — to the assistant while it's on, else it rings.
        val off = decide("01632 960000", signals = CallSignals(verificationFailed = true), protection = false)
        assertEquals(CallVerdict.DECLINE, off.verdict)
        assertEquals(CallReason.LIKELY_SPAM, off.reason)
        assertTrue(CallScreeningRules.remembers(off))
        val again = decide("01632 960000", signals = CallSignals(verificationFailed = true), recent = listOf(ScreenedCall(off.callerKey, t - 60_000)), protection = false)
        assertEquals(CallReason.LIKELY_SPAM, again.reason)
        assertTrue(decide("01632 960000", on = false, signals = CallSignals(verificationFailed = true), protection = false).rings)
        // Withheld: never auto-blocked (nothing to block).
        assertTrue(decide(null, on = false, signals = CallSignals(verificationFailed = true)).rings)
    }

    @Test
    fun householdOfficialClaimsAndEmergencyNumbersAreNeverAutoBlocked() {
        val failed = CallSignals(verificationFailed = true)
        // The household profile's numbers (partner, the assistant, voicemail) ring.
        assertEquals(CallReason.SWITCHED_OFF, decide("01632 960000", on = false, signals = failed.copy(household = true)).reason)
        // A caller whose network name claims the police rings, even when the check failed; a heads-up follows.
        val police = decide("01632 960000", atWork = true, signals = failed.copy(networkName = "Eastshire Police"))
        assertEquals(CallVerdict.RING, police.verdict)
        assertEquals(CallReason.OFFICIAL_CLAIM, police.reason)
        assertTrue(UnknownCallRules.watch(police, "01632 960000", failed))
        // …but one already on the block list stays blocked.
        assertEquals(CallReason.BLOCKED, decide(scam, signals = failed.copy(networkName = "NatWest Fraud Team")).reason)
        // 999, 112, 101, 111: never screened, even on the list.
        for (n in listOf("999", "112", "101", "111")) {
            assertEquals(CallReason.EMERGENCY, decide(n, atWork = true, signals = failed, block = setOf(CallScreeningRules.callerKey(n))).reason, n)
        }
    }

    @Test
    fun aWithheldNumberInQuietHoursGoesToTheAssistantUnlessItCallsAgain() {
        val first = decide(null, signals = CallSignals(quietHours = true))
        assertEquals(CallReason.WITHHELD_QUIET, first.reason)
        val recent = CallScreeningRules.remember(emptyList(), first, t - 60_000)
        assertTrue(decide(null, signals = CallSignals(quietHours = true), recent = recent).rings)
        assertEquals(CallReason.REPEAT, decide(null, atWork = true, signals = CallSignals(quietHours = true), recent = recent).reason)
        // Outside quiet hours and off work it rings; a withheld number can never be on the block list.
        assertEquals(CallReason.OFF_WORK, decide(null).reason)
        assertNull(BlockedCallerRules.keyOf(null))
        assertNull(BlockedCallerRules.keyOf("Withheld"))
        assertNull(BlockedCallerRules.keyOf("123"))
    }

    @Test
    fun theUsualWorkRulesStillApplyToEveryoneElse() {
        assertEquals(CallReason.AT_WORK, decide("07700 900999", atWork = true).reason)
        assertEquals(CallReason.SWITCHED_OFF, decide("07700 900999", on = false, atWork = true).reason)
    }

    @Test
    fun activityLinesSayWhatHappenedAndWhy() {
        val (summary, why) = CallScreeningRules.activityLine(decide("+441632960691"), "+441632960691")!!
        assertEquals("Blocked a call from 01632 960691", summary)
        assertEquals("It is on your block list", why)
        assertEquals("Sent a withheld call to the assistant", CallScreeningRules.activityLine(decide(null, signals = CallSignals(quietHours = true)), null)!!.first)
        assertNull(CallScreeningRules.activityLine(decide("07700 900999", atWork = true), "07700 900999"))
    }

    @Test
    fun numbersShowTheWayTheyAreWritten() {
        assertEquals("01632 960691", BlockedCallerRules.display("+441632960691"))
        assertEquals("07700 900123", BlockedCallerRules.display("07700900123"))
        assertEquals("020 7946 0000", BlockedCallerRules.display("+44 20 7946 0000"))
        assertEquals("0113 496 0000", BlockedCallerRules.display("01134960000"))
        assertEquals("+1 212 555 0100", BlockedCallerRules.display(" +1 212  555 0100 "))
    }

    @Test
    fun theBlockListSyncsAndUnblockingIsAField() {
        val world = SyncWorld()
        val fold = world.device("android")
        val mac = world.device("mac")
        val onFold = BlockedCallers(fold.replica, { world.clock.nowMs })
        val onMac = BlockedCallers(mac.replica, { world.clock.nowMs })

        assertTrue(onFold.block(scam, "Scam call claiming to be the police"))
        assertEquals("1 blocked number · rejected silently, any time", onFold.view().line)
        assertEquals("01632 960691", onFold.view().rows.single().number)
        assertTrue(onFold.view().rows.single().line.endsWith("Scam call claiming to be the police"))
        assertFalse(onFold.block("not a number", null))
        assertTrue(onFold.block("+44 7700 900555", "Kept ringing"))
        fold.sync(); mac.sync()
        assertEquals(2, onMac.view().rows.size)
        assertEquals(onFold.view().keys, onMac.view().keys)

        assertTrue(onMac.unblock(BlockedCallerRules.keyOf(scam)!!))
        assertFalse(onMac.unblock("tel:0000000000"))
        mac.sync(); fold.sync()
        assertEquals(listOf("07700 900555"), onFold.view().rows.map { it.number })
    }

    @Test
    fun aContactsNumbersAreAllKeptAndA07CallerMatchesTheStoredPlus44() {
        assertEquals("+447700900111", ContactNumbers.e164("07700 900111"))
        assertEquals("+447700900111", ContactNumbers.e164("0044 7700 900111"))
        assertEquals("+12125550100", ContactNumbers.e164("+1 (212) 555-0100"))
        assertNull(ContactNumbers.e164(""))
        assertNull(ContactNumbers.e164("12"))
        assertNull(ContactNumbers.e164("Mum mobile"))

        val l = PeopleLists(family = setOf("Jordan")).withNumbers("Jordan", listOf("07700 900444", "+44 7700 900444", null, "01632 600000"))
        assertEquals(setOf("+447700900444", "+441632600000"), l.numbers["Jordan"])
        assertEquals("Jordan", l.nameForNumber("07700900444"))
        assertEquals("Jordan", l.nameForNumber("01632 600000"))
        assertFalse(PeopleLists(family = setOf("Jordan")).withNumbers("Jordan", listOf(null, "")).hasNumber("Jordan"))
    }

    private fun voice(from: String, at: Long = t, family: Boolean = false) =
        CapturedItem("v$from$at", CaptureApp.PHONE, CaptureKind.VOICE_MESSAGE, from, "Your account is suspended", null, at, family = family)

    @Test
    fun onlyACallerNobodyKnowsGetsBlockAndReport() {
        val names = CallerNames({ n -> if (People.key(n) == People.key("07700900333")) "Tunde" else null }, ownNumbers = setOf("07700 900999"))
        val s = AfterWorkSummaries.build(
            listOf(voice("+441632960691"), voice("+447700900111"), voice("+447700900222"), voice("+447700900333"), voice("07700900999"),
                CapturedItem("m1", CaptureApp.WHATSAPP, CaptureKind.MESSAGE, "Bola", "hi", null, t)),
            lists, names,
        )
        val by = s.people.associate { it.personName to it.blockNumber }
        assertEquals("+441632960691", by["01632 960691"])
        assertNull(by["Jordan"]); assertNull(by["Ada"]); assertNull(by["Tunde"]); assertNull(by[CallerNames.TEST_CALL]); assertNull(by["Bola"])
        // The Mac (no lists, no contacts) still knows the number, and a family flag from the Fold keeps Block off.
        val mac = AfterWorkSummaries.build(listOf(voice("+441632960691"), voice("+447700900111", family = true)), PeopleLists())
        assertEquals("+441632960691", mac.people.single { !it.isFamily }.blockNumber)
        assertNull(mac.people.single { it.isFamily }.blockNumber)
        // Re-applying the Fold's lists to a synced summary keeps the caller's number.
        assertEquals("+441632960691", mac.withLists(lists, names).people.first { it.personName == "01632 960691" }.blockNumber)
        // A withheld caller can't be blocked.
        assertNull(AfterWorkSummaries.build(listOf(voice("Unknown")), PeopleLists()).people.single().blockNumber)
    }

    @Test
    fun reportingToSevenSevenTwoSixAndWhyItWasBlocked() {
        assertEquals("Call 01632960691", BlockedCallerRules.reportText("+44 1632 960691"))
        assertEquals("Call 07700900123", BlockedCallerRules.reportText("07700 900123"))
        assertNull(BlockedCallerRules.reportText("Unknown"))
        assertEquals("To report it, text \u201cCall 01632960691\u201d to 7726 from your phone.", BlockedCallerRules.macReportHint("01632960691"))
        val cal = LocalCalendar.UTC
        assertEquals("Left a message · today", BlockedCallerRules.whyFromHeld(CaptureKind.VOICE_MESSAGE, t, t + 60_000, cal))
        assertEquals("Missed call · yesterday", BlockedCallerRules.whyFromHeld(CaptureKind.MISSED_CALL, t - 86_400_000, t, cal))
        val world = SyncWorld()
        val d = world.device("fold")
        val list = BlockedCallers(d.replica, { world.clock.nowMs })
        assertFalse(list.view().has("01632 960691"))
        assertTrue(list.block("+441632960691", "Left a message · today"))
        assertTrue(list.view().has("01632 960691"))
        assertFalse(list.view().has(null))
        assertEquals(3, CallScreeningRules.ONE_SCREENER_LINES.size)
        assertTrue(CallScreeningRules.ONE_SCREENER_LINES.last().contains("Caller ID & spam app"))
    }

    /** Walk-through 2026-12-01 A18: Spam protection's explanations live behind its ⓘ, the Fold's with Recognise callers. */
    @Test fun spamProtectionInfoHoldsEveryExplanation() {
        val fold = SpamProtectionRules.infoLines(fold = true)
        val mac = SpamProtectionRules.infoLines(fold = false)
        assertEquals(SpamProtectionRules.HINT, fold.first())
        // Walk-through 2026-12-06 A6 (g8 3): the lead is short (it's drawn in body type), the detail follows it.
        assertTrue(SpamProtectionRules.HINT.length <= 90, "the ⓘ's lead runs ${SpamProtectionRules.HINT.length} characters")
        assertEquals(SpamProtectionRules.HINT_DETAIL, fold[1])
        assertTrue(SpamProtectionRules.HINT_DETAIL.contains("always get through"))
        assertTrue(fold.containsAll(CallScreeningRules.ONE_SCREENER_LINES))
        assertTrue(fold.contains(InCallWarningRules.SETTINGS_LINE) && fold.contains(NumberLookupRules.HINT) && fold.contains(SpamProtectionRules.SYSTEM_LIST_LINE))
        assertEquals(SpamProtectionRules.RECOGNISE_INFO, fold.last())
        assertEquals(fold.dropLast(1), mac)
        assertEquals(fold.size, fold.toSet().size)
        val row = SpamProtectionRules.recogniseRow()
        assertEquals("Recognise callers", row.title)
        assertEquals("Allow", row.value)
        assertEquals("Recognise callers, Allow", row.spoken)
    }
}
