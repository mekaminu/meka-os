package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Found and fixing, week 9, A15 (g09 4): Today's face keeps one gold thing to tap, Up next's Done. */
class TodayGoldTest {
    @Test
    fun upNextsDoneIsTheOneGoldThingToTap() {
        assertTrue(TodayGold.UP_NEXT_DONE_IS_GOLD)
        assertFalse(TodayGold.anyGoldBesideLead())
    }

    @Test
    fun theFastingCardAndTheBatteryLineAreInk() {
        assertFalse(TodayGold.FASTING_RING_IS_GOLD)
        assertFalse(TodayGold.FASTING_LINE_IS_GOLD)
        assertFalse(TodayGold.FASTING_END_IS_GOLD)
        assertFalse(TodayGold.BATTERY_LINE_IS_GOLD)
        assertFalse(TodayGold.BATTERY_ACTION_IS_GOLD)
        // The Fasting page keeps its own gold ring while a fast runs.
        assertTrue(FastingGold.ringIsGold(fasting = true))
    }

    @Test
    fun doneChecksAreTheStrongInkAndABehindHabitIsAmber() {
        assertFalse(TodayGold.HABIT_TICK_IS_GOLD)
        assertFalse(TodayGold.EVENING_DONE_IS_GOLD)
        assertEquals(TodayInk.ATTENTION, TodayGold.habitTitle(done = false, behind = true))
        assertEquals(TodayInk.LIVE, TodayGold.habitTitle(done = true, behind = true))
        assertNull(TodayGold.habitTitle(done = false, behind = false))
        assertFalse(TodayInkRules.isGold(TodayGold.habitTitle(done = false, behind = true)!!))
    }

    @Test
    fun nineGoldThingsBecomeThreeWithOneToTap() {
        // The lead, the clock (Today's now mark) and Obi's orb.
        assertEquals(3, TodayGold.goldCount())
        assertTrue(TodayGold.CLOCK_IS_NOW_MARK)
        assertTrue(TodayGold.ORB_IS_OBI)
    }

    @Test
    fun theDayListLinkDoneBarOpenSetupAndDoneTicksAreInk() {
        // Week 10 A9 slice 5 (g11 4): Today's four or five gold things are back to the lead, the clock and the orb.
        assertFalse(TodayGold.DAY_LIST_LINK_IS_GOLD)
        assertFalse(TodayGold.DONE_BAR_IS_GOLD)
        assertFalse(TodayGold.SETUP_OPEN_IS_GOLD)
        assertFalse(TodayGold.DONE_TICK_IS_GOLD)
        assertFalse(TodayGold.anyGoldBesideLead())
        assertEquals(3, TodayGold.goldCount())
    }
}
