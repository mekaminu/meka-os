package os.meka.core.domain

import os.meka.core.testing.SyncWorld
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Settings → Watch (Galaxy Watch, slice 1): the code as typed, each row's line, the summary, the watch's screen, Activity. */
class WatchLinkTest {
    private val hour = 3_600_000L
    private val cal = LocalCalendar.fixedOffset(hour)
    private val sat = CivilDate.toEpochDay(2026, 10, 10)
    private fun at(day: Long, h: Int) = cal.toEpochMs(day, h * 60)
    private val now = at(sat, 10)

    @Test
    fun theCodeReadsHoweverItWasTyped() {
        assertEquals("12345678", WatchLinkRules.normaliseCode("1234 5678"))
        assertEquals("12345678", WatchLinkRules.normaliseCode(" 1234-5678 "))
        assertEquals("01234567", WatchLinkRules.normaliseCode("01234567"))
        assertNull(WatchLinkRules.normaliseCode("1234 567"))
        assertNull(WatchLinkRules.normaliseCode("1234 567a"))
        assertNull(WatchLinkRules.normaliseCode(""))
        assertEquals("1234 5678", WatchLinkRules.showCode("12345678"))
        assertEquals("123", WatchLinkRules.showCode("123"))
    }

    @Test
    fun aNewWatchIdIsTheShapeTheServerTakes() {
        val id = WatchLinkRules.newDeviceId(Random(7))
        assertTrue(id.startsWith("watch") && !id.contains('-'))
        assertEquals(21, id.length)
        assertTrue(id.drop(5).all { it in '0'..'9' || it in 'a'..'f' })
        assertTrue(WatchLinkRules.isWatchId(id))
        assertFalse(WatchLinkRules.isWatchId("android"))
        assertTrue(WatchLinkRules.newDeviceId(Random(1)) != WatchLinkRules.newDeviceId(Random(2)))
    }

    @Test
    fun theCardSaysWhatAWatchDoesNotWhatTheRowsSay() {
        // Walk-through week 10, A11 (g12 5): "Galaxy Watch is linked · …" sat over the "Galaxy Watch · Linked today" row.
        assertTrue(WatchLinkRules.CARD_REPEATS_NO_ROW)
        for (watches in listOf(
            listOf(LinkedWatch("watch-a", "Galaxy Watch", at(sat, 9))),
            listOf(LinkedWatch("watch-a", "Galaxy Watch", at(sat, 9)), LinkedWatch("watch-b", "Wrist two", at(sat - 2, 9))),
        )) {
            val v = WatchLinkRules.view(watches, now, cal)
            assertTrue(v.rows.none { v.summary.contains(it.title) }, v.summary)
            assertTrue(!v.summary.contains("linked", ignoreCase = true), v.summary)
            assertTrue(v.summary.contains("Up next") && v.summary.contains("Done"), v.summary)
        }
    }

    @Test
    fun theScreenSaysWhatIsLinkedNewestFirst() {
        val none = WatchLinkRules.view(emptyList(), now, cal)
        assertEquals("No watch linked yet", none.summary)
        assertTrue(none.rows.isEmpty())

        val one = WatchLinkRules.view(listOf(LinkedWatch("watch-a", "Galaxy Watch", at(sat, 9))), now, cal, problem = "x")
        assertEquals("Your watch shows Up next and takes Done", one.summary)
        assertEquals(listOf(LinkedWatchRow("watch-a", "Galaxy Watch", "Linked today")), one.rows)
        assertEquals("x", one.problem)

        val two = WatchLinkRules.view(
            listOf(LinkedWatch("watch-old", "Old watch", at(sat - 3, 9)), LinkedWatch("watch-new", "Galaxy Watch", at(sat - 1, 9))),
            now, cal,
        )
        assertEquals("Your watches show Up next and take Done", two.summary)
        assertEquals(listOf("watch-new", "watch-old"), two.rows.map { it.id })
        assertEquals(listOf("Linked yesterday", "Linked Wed 7 Oct"), two.rows.map { it.line })
    }

    @Test
    fun refusalsReadInWords() {
        assertEquals(WatchLinkRules.WRONG_CODE, WatchLinkRules.refusal("code"))
        assertEquals(WatchLinkRules.WRONG_CODE, WatchLinkRules.refusal(null))
        assertEquals(WatchLinkRules.TOO_MANY, WatchLinkRules.refusal("wait"))
        assertEquals(WatchLinkRules.UNLINKED_BEFORE, WatchLinkRules.refusal("revoked"))
    }

    @Test
    fun theWatchShowsTheCodeAndTheTimeLeft() {
        val s = WatchLinkRules.codeScreen("12345678", now + WatchLinkRules.CODE_MS, now)
        assertEquals("Link to Navilife", s.title)
        assertEquals("1234 5678", s.code)
        assertEquals("On your phone: Ask → More → Watch", s.line)
        assertEquals("10 min left", s.left)
        assertFalse(s.expired)
        assertEquals("9 min left", WatchLinkRules.codeScreen("12345678", now + 9 * 60_000 - 1, now).left)
        assertEquals("Less than a minute left", WatchLinkRules.codeScreen("12345678", now + 30_000, now).left)
        val gone = WatchLinkRules.codeScreen("12345678", now, now)
        assertTrue(gone.expired)
        assertEquals("Tap for a new code", gone.left)
        assertEquals("That code ran out", gone.line)
    }

    @Test
    fun activityEntriesAreWrittenOnceWhicheverDeviceSeesThemFirst() {
        val world = SyncWorld()
        world.clock.nowMs = now
        val fold = world.device("android")
        val mac = world.device("mac")
        val logFold = ActivityLog(fold.replica, { "x" }, { world.clock.nowMs }, cal)
        val logMac = ActivityLog(mac.replica, { "y" }, { world.clock.nowMs }, cal)
        val id = WatchLinkRules.linkedId("watch-a")
        logFold.recordDevice(id, at(sat, 8), WatchLinkRules.linkedSummary("Galaxy Watch"), WatchLinkRules.WHY_YOU)
        fold.sync(); mac.sync()
        logMac.recordDevice(id, at(sat, 9), "again", WatchLinkRules.WHY_YOU)
        val items = logMac.items().filter { it.kind == ActivityKind.DEVICE }
        assertEquals(1, items.size)
        assertEquals("Linked Galaxy Watch", items[0].summary)
        assertEquals(at(sat, 8), items[0].atMs)
        assertFalse(items[0].canUndo)
        assertTrue(WatchLinkRules.linkedId("watch-a") != WatchLinkRules.unlinkedId("watch-a"))
        assertEquals("Unlinked Galaxy Watch", WatchLinkRules.unlinkedSummary("Galaxy Watch"))
    }

    @Test
    fun aWrongCodeIsSaidOnlyUnderACode() {
        // Walk-through A11: "That code doesn't match" sat under an empty field.
        assertNull(WatchLinkRules.problemShown(WatchLinkRules.WRONG_CODE, ""))
        assertNull(WatchLinkRules.problemShown(WatchLinkRules.WRONG_CODE, "  "))
        assertEquals(WatchLinkRules.WRONG_CODE, WatchLinkRules.problemShown(WatchLinkRules.WRONG_CODE, "1234 5678"))
        // Other problems aren't about the typed code: they stay.
        assertEquals(WatchLinkRules.NOT_CONNECTED, WatchLinkRules.problemShown(WatchLinkRules.NOT_CONNECTED, ""))
        assertEquals(WatchLinkRules.TOO_MANY, WatchLinkRules.problemShown(WatchLinkRules.TOO_MANY, ""))
        assertNull(WatchLinkRules.problemShown(null, "1234"))
    }

    @Test
    fun theCodeIsTypedInASheetOpenedFromARowNotAnOpenField() {
        // Walk-through week 5, A17: "+ Link a watch" is a card row opening the code's sheet.
        assertEquals(GoalAddRow("+ Link a watch", "Open Navilife on the watch for its 8-digit code"), WatchLinkRules.linkRow(0))
        assertEquals("+ Link another watch", WatchLinkRules.linkRow(2).label)
        // Walk-through week 6, A13: not connected, the row says what to do and doesn't open; the page doesn't say it twice.
        assertEquals(GoalAddRow("+ Link a watch", WatchLinkRules.LINK_WAITS), WatchLinkRules.linkRow(0, WatchLinkRules.NOT_CONNECTED))
        assertEquals(false, WatchLinkRules.canOpenLink(WatchLinkRules.NOT_CONNECTED))
        assertEquals(true, WatchLinkRules.canOpenLink(WatchLinkRules.OFFLINE))
        assertEquals(true, WatchLinkRules.canOpenLink(null))
        assertEquals("Open Navilife on the watch for its 8-digit code", WatchLinkRules.linkRow(0, WatchLinkRules.TOO_MANY).line)
        assertNull(WatchLinkRules.pageProblem(WatchLinkRules.NOT_CONNECTED))
        assertNull(WatchLinkRules.pageProblem(WatchLinkRules.WRONG_CODE))
        assertEquals(WatchLinkRules.OFFLINE, WatchLinkRules.pageProblem(WatchLinkRules.OFFLINE))
        assertEquals("Link a watch, Open Navilife on the watch for its 8-digit code", GoalAddRules.rowSpoken(WatchLinkRules.linkRow(0)))
        val s = WatchLinkRules.linkSheet
        assertEquals("Link a watch", s.title)
        assertEquals("Code from the watch", s.spokenHint)
        assertEquals("Link", s.addLabel)
        assertEquals(WatchLinkRules.showCode("12345678"), s.hint)
        assertTrue(s.note.contains("10 minutes"))
        // Walk-through week 6, A17 (g3b 8): where the code comes from is said once, by the row, not again in the sheet.
        assertFalse(s.note.contains("Open Navilife"))
        assertEquals("A code lasts 10 minutes; the watch shows a new one when it runs out.", s.note)
        assertEquals("1234 5678", WatchLinkRules.typedCode("1234 5678 9"))
        assertEquals("12345678", WatchLinkRules.typedCode("12-34-5678"))
        assertEquals("", WatchLinkRules.typedCode("abc"))
        assertFalse(WatchLinkRules.canLink("  ", busy = false))
        assertFalse(WatchLinkRules.canLink("1234 5678", busy = true))
        assertTrue(WatchLinkRules.canLink("1234", busy = false))
    }
}
