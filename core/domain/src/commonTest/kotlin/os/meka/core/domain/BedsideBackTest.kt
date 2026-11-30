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
}
