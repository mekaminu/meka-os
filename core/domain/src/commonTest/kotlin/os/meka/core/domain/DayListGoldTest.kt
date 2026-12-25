package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Found and fixing, week 9, A15 (g07 10): the Day list keeps one gold thing to tap, its +. */
class DayListGoldTest {
    @Test
    fun plusIsTheOneGoldThingToTap() {
        assertTrue(DayListGold.ADD_IS_GOLD)
        assertFalse(DayListGold.anyGoldBesideAdd())
        assertEquals(1, DayListGold.goldCount())
    }

    @Test
    fun closeTotalBarTicksChipsUndoAndThePillInViewAreInk() {
        assertFalse(DayListGold.CLOSE_IS_GOLD)
        assertFalse(DayListGold.TOTAL_IS_GOLD)
        assertFalse(DayListGold.BAR_IS_GOLD)
        assertFalse(DayListGold.DONE_TICK_IS_GOLD)
        assertFalse(DayListGold.CHIP_EDGE_IS_GOLD)
        assertFalse(DayListGold.UNDO_IS_GOLD)
        assertFalse(DayListGold.PILL_IN_VIEW_IS_GOLD)
        // The same as its siblings: a page's Close and Tomorrow's Undo.
        assertEquals(PageCloseRules.CLOSE_IS_GOLD, DayListGold.CLOSE_IS_GOLD)
        assertEquals(TomorrowPageRules.UNDO_IS_GOLD, DayListGold.UNDO_IS_GOLD)
    }

    @Test
    fun theMicIsGoldOnlyWhileListening() {
        assertFalse(DayListGold.micIsGold(listening = false))
        assertTrue(DayListGold.micIsGold(listening = true))
        assertEquals(2, DayListGold.goldCount(listening = true))
    }

    @Test
    fun todaysNumberIsTheNowMarkAndTheLandingRingShowsOnlyWhileHeld() {
        assertTrue(DayListGold.todayNumberIsBrass(inView = false))
        assertFalse(DayListGold.todayNumberIsBrass(inView = true))
        assertTrue(DayListGold.landingRingIsGold(held = true))
        assertFalse(DayListGold.landingRingIsGold(held = false))
    }
}
