package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/** Walk-through 2026-11-22 A22: one back line per place, whatever page is open over the bedside clock. */
class BedsideBackTest {
    @Test
    fun everyPageOverTheClockGoesBackToTheClock() {
        assertEquals("‹ Clock", BedsideBackRules.label(overClock = true))
        // The whole day and Talk over the clock say the same as the brief and the shutdown.
        assertEquals(BedsideBackRules.label(overClock = true), WatchFaceRules.BEDSIDE_SHEET_BACK)
        assertEquals(BedsideBackRules.label(overClock = true), TalkStartRules.BEDSIDE_BACK)
    }

    @Test
    fun aPageOverTheAppClosesAndTheClockItselfGoesBack() {
        assertEquals("Close", BedsideBackRules.label(overClock = false))
        assertEquals("‹ Back", BedsideBackRules.LEAVE_CLOCK)
        assertNotEquals(BedsideBackRules.LEAVE_CLOCK, BedsideBackRules.OVER_CLOCK)
    }

    @Test
    fun aPageOverAnyTabClosesAndAPageInsideAPageNamesIt() {
        // A20 (2026-12-01): Tomorrow, Fasting and the rest over Today say what the brief over Today says.
        assertEquals("Close", BackLabelRules.overTab())
        assertEquals(BackLabelRules.overTab(), BedsideBackRules.label(overClock = false))
        assertEquals("‹ Trips", BackLabelRules.inside("Trips"))
        assertNotEquals(BackLabelRules.overTab(), BedsideBackRules.OVER_CLOCK)
    }

    @Test
    fun pagesOpenedFromGoalsGoBackToTheGoalsPageByItsTitle() {
        // Walk-through 2026-12-20 A14 (g06 7, g08 17): Habits, Fasting and Study said "‹ Goals and habits" over a page titled "Goals".
        assertEquals("‹ Goals", BackLabelRules.GOALS)
        assertEquals(BackLabelRules.inside("Goals"), BackLabelRules.GOALS)
        assertEquals("Back to Goals", BackLabelRules.GOALS_SPOKEN)
    }
}
