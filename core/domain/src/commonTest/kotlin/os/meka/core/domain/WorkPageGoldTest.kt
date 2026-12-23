package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WorkPageGoldTest {
    @Test
    fun workModeHasOneGoldButtonTheSwitch() {
        assertEquals("Stop work now", WorkPageGold.switchLabel(atWork = true))
        assertEquals("Start work now", WorkPageGold.switchLabel(atWork = false))
        assertTrue(WorkPageGold.gold(WorkPageGold.switchLabel(true)))
        assertTrue(WorkPageGold.gold(WorkPageGold.switchLabel(false)))
        listOf(WorkPageGold.BACK, WorkPageGold.SAME_AS_USUAL, WorkPageGold.SCREEN_CALLS, WorkPageGold.HOURS_ON, WorkPageGold.HOURS_OFF).forEach {
            assertFalse(WorkPageGold.gold(it), it)
        }
    }

    @Test
    fun letNavilifeScreenCallsIsOutlinedNotASecondFill() {
        assertTrue(WorkPageGold.outlined(WorkPageGold.SCREEN_CALLS))
        assertFalse(WorkPageGold.outlined(WorkPageGold.STOP))
        assertFalse(WorkPageGold.outlined(WorkPageGold.BACK))
    }

    @Test
    fun theLowerSectionsLinksAreInInk() {
        assertEquals(10, WorkPageGold.LOWER_LINKS.toSet().size)
        assertTrue("Open default apps" in WorkPageGold.LOWER_LINKS)
        WorkPageGold.LOWER_LINKS.forEach {
            assertFalse(WorkPageGold.gold(it), it)
            assertFalse(WorkPageGold.outlined(it), it)
        }
    }

    @Test
    fun theHoursEditorFoldsUnderOneRowSayingTheHours() {
        // Walk-through 2026-12-06 A15 (g8 4): nothing open on the page until tapped.
        assertFalse(WorkPageGold.HOURS_EDITOR_STARTS_OPEN)
        val row = WorkPageGold.hoursRow(WorkSchedule.DEFAULT)
        assertEquals(WorkPageGold.HOURS_ROW_TITLE, row.title)
        assertEquals("Mon–Wed, Fri · 09:00–17:30 · Thu 09:00–15:30", row.value)
        assertTrue(row.spoken.endsWith("Opens the hours"), row.spoken)
        assertTrue(WorkPageGold.hoursRow(WorkSchedule.DEFAULT, open = true).spoken.endsWith("Closes the hours"))
        assertEquals(WorkPageGold.HOURS_SWITCH_ONLY, WorkPageGold.hoursRow(WorkSchedule.DEFAULT.copy(enabled = false)).value)
        assertEquals("No set hours", WorkPageGold.hoursRow(WorkSchedule(emptySet(), 540, 1050)).value)
        assertFalse(WorkPageGold.gold(WorkPageGold.HOURS_ROW_TITLE))
    }

    @Test
    fun theOpenedHoursAreOneCardOnTheRowsEdge() {
        // Found and fixing week 9, A11 (g13 10): the opened editor is a card of its own, never bare rows on the page,
        // with the hours row's 16 dp side padding (so every › shares one edge) and the page's 8 dp gap under the row.
        assertTrue(WorkPageGold.HOURS_EDITOR_IN_CARD)
        assertEquals(16, WorkPageGold.HOURS_EDITOR_PAD_DP)
        assertEquals(8, WorkPageGold.HOURS_EDITOR_GAP_DP)
    }

    @Test
    fun theAddRowsCloseAndOutlinesAreInInkBesideTheSwitch() {
        // Walk-through 2026-12-06 A15: the switch is the only gold on Work mode.
        assertFalse(WorkPageGold.ADD_ROW_IS_GOLD)
        assertFalse(WorkPageGold.CLOSE_IS_GOLD)
        assertFalse(WorkPageGold.OUTLINE_IS_GOLD)
        listOf(BlockedCallerRules.ADD_ROW, RequestWatchRules.ADD_PERSON_ROW, RequestWatchRules.ADD_GROUP_ROW).forEach {
            assertFalse(WorkPageGold.gold(it), it)
        }
    }
}
