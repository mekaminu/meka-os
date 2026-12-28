package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Found and fixing, week 9, A15 (g07 10): the Calendar's gold is the now mark alone. */
class CalendarGoldTest {
    @Test
    fun theNowMarkIsTheOneGold() {
        assertTrue(CalendarGold.NOW_MARK_IS_GOLD)
        assertFalse(CalendarGold.anyGoldBesideNowMark())
        assertEquals(1, CalendarGold.goldKinds())
    }

    @Test
    fun showLinesLabelDotsAndBarsAreInk() {
        assertFalse(CalendarGold.SHOW_IS_GOLD)
        assertFalse(CalendarGold.RUNNING_LINE_IS_GOLD)
        assertFalse(CalendarGold.FIXTURE_LINE_IS_GOLD)
        assertFalse(CalendarGold.CLASH_LINE_IS_GOLD)
        assertFalse(CalendarGold.WORK_LABEL_IS_GOLD)
        assertFalse(CalendarGold.TODAY_DOTS_ARE_GOLD)
        assertFalse(CalendarGold.LOAD_BARS_ARE_GOLD)
        // Show is a quiet answer like Undo on Tomorrow and the Day list.
        assertEquals(TomorrowPageRules.UNDO_IS_GOLD, CalendarGold.SHOW_IS_GOLD)
        assertEquals(DayListGold.UNDO_IS_GOLD, CalendarGold.SHOW_IS_GOLD)
    }

    @Test
    fun theClashLineIsTheGridsClashColour() {
        assertEquals(CalendarGold.ClashInk.CLASH, CalendarGold.CLASH_LINE_INK)
    }

    @Test
    fun aMovesHintIsBrassOnlyWhileHeld() {
        assertTrue(CalendarGold.moveHintIsGold(held = true))
        assertFalse(CalendarGold.moveHintIsGold(held = false))
        assertEquals(2, CalendarGold.goldKinds(held = true))
        assertEquals(DayListGold.landingRingIsGold(true), CalendarGold.moveHintIsGold(true))
    }

    @Test
    fun theInfoSheetClosesInTheStrongInkAndTheEmptyPageKeepsItsLead() {
        // Week 10 A9 slice 7 (g09 5): the ⓘ sheet's Close was gold over the now mark.
        assertFalse(CalendarGold.INFO_CLOSE_IS_GOLD)
        assertEquals(PageCloseRules.CLOSE_IS_GOLD, CalendarGold.INFO_CLOSE_IS_GOLD)
        assertEquals(CalendarsGold.CLOSE_IS_GOLD, CalendarGold.INFO_CLOSE_IS_GOLD)
        assertTrue(CalendarGold.EMPTY_CONNECT_IS_LEAD)
        assertEquals(2, CalendarGold.emptyGoldCount())
        assertEquals(1, CalendarGold.goldKinds())
    }
}
