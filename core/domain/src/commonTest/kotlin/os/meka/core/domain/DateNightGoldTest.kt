package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: Date night and the AI's row keep one gold thing at a time. */
class DateNightGoldTest {
    private fun night(skipped: Boolean = false, booked: Boolean = false) =
        DateNightRow(1L, "Fri 20 Nov", "From 19:00", skipped, "Fri 20 Nov", booked)

    @Test
    fun addLeadsThePageAndBookedAnUnbookedNight() {
        assertTrue(DateNightGold.ADD_IS_GOLD)
        assertTrue(DateNightGold.bookIsGold(night()))
        assertFalse(DateNightGold.bookIsGold(night(booked = true)))
        // A skipped night has no Booked to lead with; Keep it is in ink.
        assertFalse(DateNightGold.bookIsGold(night(skipped = true)))
        val rest = listOf(DateNightGold.CLOSE_IS_GOLD, DateNightGold.CHOICE_IS_GOLD, DateNightGold.OFF_IS_GOLD, DateNightGold.SKIP_IS_GOLD)
        assertEquals(0, rest.count { it })
    }

    @Test
    fun theAisRowHasNothingGold() {
        assertFalse(AiGold.WARNING_IS_GOLD)
        assertFalse(AiGold.BAR_IS_GOLD)
    }
}
