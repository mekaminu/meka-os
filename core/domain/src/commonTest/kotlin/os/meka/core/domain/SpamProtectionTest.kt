package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Spam calls still ring, slice 1: official claims, the repeat-caller rule, the Health row and the household's numbers. */
class SpamProtectionTest {
    @Test
    fun aNetworkNameClaimingAnOfficialBodyIsSpotted() {
        assertEquals(OfficialClaim.POLICE, OfficialCallerRules.claim("Eastshire Police"))
        assertEquals(OfficialClaim.POLICE, OfficialCallerRules.claim("ACTION FRAUD"))
        assertEquals(OfficialClaim.BANK, OfficialCallerRules.claim("Barclays Fraud Dept"))
        assertEquals(OfficialClaim.NHS, OfficialCallerRules.claim("Oakfield Surgery"))
        assertEquals(OfficialClaim.SCHOOL, OfficialCallerRules.claim("Oakfield School"))
        assertEquals(OfficialClaim.GOVERNMENT, OfficialCallerRules.claim("HMRC"))
        assertNull(OfficialCallerRules.claim("Alex Smith"))
        assertNull(OfficialCallerRules.claim(""))
        assertNull(OfficialCallerRules.claim(null))
        // Whole words only: "Banksy" isn't a bank.
        assertNull(OfficialCallerRules.claim("Banksy Prints"))
        assertEquals(
            "Calls claiming to be the police can be spoofed · call 101 to check, not this number back",
            OfficialCallerRules.headsUp(OfficialClaim.POLICE),
        )
        assertTrue(OfficialCallerRules.isEmergency("999"))
        assertTrue(OfficialCallerRules.isEmergency(" 111 "))
        assertFalse(OfficialCallerRules.isEmergency("01632 960999"))
        assertFalse(OfficialCallerRules.isEmergency(null))
    }

    @Test
    fun anOfficialClaimsHeadsUpReplacesBlockIt() {
        val t = 1_791_590_400_000L
        val o = UnknownCallRules.offer("01632 960555", CallOutcome.ANSWERED, 95, t, t + 60_000, emptySet(), emptyList(), LocalCalendar.UTC, OfficialClaim.BANK)!!
        assertTrue(o.line.endsWith(" · Calls claiming to be a bank can be spoofed · call the number on the back of your card, not this one"), o.line)
        assertTrue(UnknownCallRules.offer("01632 960555", CallOutcome.MISSED, 0, t, t + 60_000, emptySet(), emptyList(), LocalCalendar.UTC)!!.line.endsWith(" · Not blocked · it will ring again"))
    }

    @Test
    fun twoCallsInAWeekWithoutAMessageMeansBlock() {
        assertFalse(AutoBlockRules.repeatCaller(1, leftVoiceMessage = false))
        assertTrue(AutoBlockRules.repeatCaller(2, leftVoiceMessage = false))
        assertTrue(AutoBlockRules.repeatCaller(5, leftVoiceMessage = false))
        assertFalse(AutoBlockRules.repeatCaller(5, leftVoiceMessage = true))
        assertEquals("Blocked 01632 960123 · it won't ring again", AutoBlockRules.blockedLine("+441632960123"))
        val tue = 1_791_590_400_000L // Tue 13 Oct 2026 (UTC)
        assertEquals(
            "Auto-blocked · failed the network's caller check · " + CivilDate.shortLabel(LocalCalendar.UTC.epochDayOf(tue)),
            AutoBlockRules.why(AutoBlockTrigger.NETWORK_CHECK, tue, LocalCalendar.UTC),
        )
    }

    @Test
    fun healthShowsSpamCallsRedWhenTheRoleIsLost() {
        val lost = SpamProtectionRules.healthRow(roleHeld = false, protectionOn = true, mac = false)!!
        assertEquals(HealthState.BAD, lost.state)
        assertEquals(HealthFix.CALL_ROLE, lost.fix)
        assertEquals("Fix", lost.fixLabel)
        assertEquals("Unknown callers can ring · Navilife isn't your Caller ID & spam app", lost.line)
        assertEquals(HealthState.WARN, SpamProtectionRules.healthRow(true, protectionOn = false, mac = false)!!.state)
        assertEquals(HealthState.OK, SpamProtectionRules.healthRow(true, protectionOn = true, mac = false)!!.state)
        assertNull(SpamProtectionRules.healthRow(false, protectionOn = true, mac = true))
        assertNull(SpamProtectionRules.healthRow(null, protectionOn = true, mac = false))
    }

    @Test
    fun healthAsksForContactsAndCallLogWhenTheyCantBeRead() {
        // Slice 5: the Fold's report said "contacts/call log NOT readable": only spoofed numbers were being stopped.
        val half = SpamProtectionRules.healthRow(roleHeld = true, protectionOn = true, mac = false, lookups = false)!!
        assertEquals(HealthState.WARN, half.state)
        assertEquals(HealthFix.CALLER_LOOKUPS, half.fix)
        assertEquals("Allow", half.fixLabel)
        assertEquals(SpamProtectionRules.LOOKUPS_LINE, half.line)
        assertEquals(HealthState.OK, SpamProtectionRules.healthRow(true, protectionOn = true, mac = false, lookups = true)!!.state)
        assertEquals(HealthState.OK, SpamProtectionRules.healthRow(true, protectionOn = true, mac = false, lookups = null)!!.state)
        // A lost role or protection turned off says that first; the Mac has no row.
        assertEquals(HealthFix.CALL_ROLE, SpamProtectionRules.healthRow(false, protectionOn = true, mac = false, lookups = false)!!.fix)
        assertEquals(HealthFix.WORK, SpamProtectionRules.healthRow(true, protectionOn = false, mac = false, lookups = false)!!.fix)
        assertNull(SpamProtectionRules.healthRow(true, protectionOn = true, mac = true, lookups = false))
        assertEquals("Repeat callers can ring · allow contacts and call log to block them", half.line)
    }

    @Test
    fun theHouseholdProfilesNumbersAreKeys() {
        val a = AboutYou.EMPTY.copy(partnerPhone = "07700 900111", assistantNumber = "+44 1632 960000", voicemailNumber = "not a number")
        assertEquals(
            setOf(CallScreeningRules.callerKey("07700900111"), CallScreeningRules.callerKey("01632 960000")),
            SpamProtectionRules.householdKeys(a),
        )
    }

    @Test
    fun hangupsOnTheAssistantAreRecordedForRealNumbersAndBlockOnlyStrangers() {
        assertTrue(AssistantHangupRules.shouldRecord("+441632960123"))
        assertFalse(AssistantHangupRules.shouldRecord(null))
        assertFalse(AssistantHangupRules.shouldRecord("anonymous"))
        assertFalse(AssistantHangupRules.shouldRecord("999"))
        val f = AssistantHangupRules.fields(" 01632 960123 ", 42L)
        assertEquals(os.meka.core.sync.FieldValue.Text("01632 960123"), f[BlockedCallerFields.NUMBER])
        assertEquals(os.meka.core.sync.FieldValue.Int64(42L), f[BlockedCallerFields.HUNG_UP_AT])

        assertTrue(AssistantHangupRules.shouldBlock(protection = true, lookups = true, known = false, household = false, leftVoiceMessage = false))
        assertFalse(AssistantHangupRules.shouldBlock(protection = false, lookups = true, known = false, household = false, leftVoiceMessage = false))
        assertFalse(AssistantHangupRules.shouldBlock(protection = true, lookups = false, known = false, household = false, leftVoiceMessage = false))
        assertFalse(AssistantHangupRules.shouldBlock(protection = true, lookups = true, known = true, household = false, leftVoiceMessage = false))
        assertFalse(AssistantHangupRules.shouldBlock(protection = true, lookups = true, known = false, household = true, leftVoiceMessage = false))
        assertFalse(AssistantHangupRules.shouldBlock(protection = true, lookups = true, known = false, household = false, leftVoiceMessage = true))
        assertEquals("Reached your call assistant and hung up without saying who they were or why", AutoBlockRules.detail(AutoBlockTrigger.ASSISTANT_HANGUP))
    }

    @Test
    fun aCallerThatClaimedAnOfficialBodyIsSpottedInTheScreenLog() {
        val tag = CallScreenLogRules.tag("01632 960123", "salt")
        val claim = CallDecision(CallVerdict.RING, CallReason.OFFICIAL_CLAIM, "tel:441632960123")
        val log = listOf(CallScreenLogRules.entry(1_000L, tag, claim, null, null, true))
        assertTrue(CallScreenLogRules.claimedOfficial(log, tag, 0L))
        assertFalse(CallScreenLogRules.claimedOfficial(log, tag, 2_000L))
        assertFalse(CallScreenLogRules.claimedOfficial(log, CallScreenLogRules.tag("01632 960999", "salt"), 0L))
    }

    @Test
    fun blockedCallsLinesCountTheStoppedCalls() {
        val t = 1_791_622_800_000L // Sat 10 Oct 2026, 09:00 UTC
        assertEquals("Rang once · stopped today 09:00", StoppedCallRules.line(1, t, t + 60_000, LocalCalendar.UTC))
        assertEquals("Rang twice · both stopped · last today 09:00", StoppedCallRules.line(2, t, t + 60_000, LocalCalendar.UTC))
        assertEquals("Rang 3 times · all stopped · last yesterday 09:00", StoppedCallRules.line(3, t, t + 86_400_000L, LocalCalendar.UTC))
        assertNull(StoppedCallRules.summary(emptyList()))
        val row = StoppedCallerRow("tel:+441632960691", "01632 960691", "", "", true, t, 1)
        // Walk-through week 6, A17: the section counts numbers only; each card counts its calls.
        assertEquals("1 number in the last 30 days", StoppedCallRules.summary(listOf(row)))
        assertEquals(
            "2 numbers in the last 30 days",
            StoppedCallRules.summary(listOf(row, row.copy(key = "tel:+447700900555", count = 3))),
        )
    }

    @Test
    fun activitysTitleLineLeavesTheStoppedCallsToBlockedCalls() {
        val day = listOf(ActivityDay(0, "Today", emptyList()))
        fun intro(week: String, below: Boolean) = ActivityRules.introLine(ActivityView(week, day, ActivityRules.EMPTY_LINE), below)
        val week = "This week: 1 reminder (1 digest), 3 changes and 2 calls stopped"
        assertEquals("This week: 1 reminder (1 digest) and 3 changes", intro(week, true))
        assertEquals("This week: 1 reminder, 3 changes and 1 phone build",
            intro("This week: 1 reminder, 3 changes, 1 phone build and 1 call stopped", true))
        assertEquals("This week: 1 change", intro("This week: 1 change and 1 call stopped", true))
        assertEquals(week, intro(week, false))
        assertEquals("", intro("This week: 1 call stopped", true))
        assertEquals("This week: 2 changes", intro("This week: 2 changes", true))
        assertEquals("Nothing this week", intro("Nothing this week", true))
        assertEquals("", ActivityRules.introLine(ActivityView("", emptyList(), ActivityRules.EMPTY_LINE), true))
    }

    @Test
    fun everySpamHealthLineStartsWithACapitalAndStaysShort() {
        // Week 9 A2 (g14 2): Health's "can ring · allow contacts and call log…" was lowercase and ran to five lines.
        val rows = listOf(
            SpamProtectionRules.healthRow(roleHeld = false, protectionOn = true, mac = false),
            SpamProtectionRules.healthRow(roleHeld = true, protectionOn = false, mac = false),
            SpamProtectionRules.healthRow(roleHeld = true, protectionOn = true, mac = false, lookups = false),
            SpamProtectionRules.healthRow(roleHeld = true, protectionOn = true, mac = false, lookups = true),
        ).map { it!!.line }
        for (line in rows) {
            assertTrue(line.first().isUpperCase(), "starts lowercase: $line")
            assertTrue(line.length <= 72, "too long for two lines on the folded Fold: $line (${line.length})")
        }
    }
}
