package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Walk-through 2026-12-06 A15: To decide and Booked…'s sheet keep one gold per screen. */
class NeedsYouDecideGoldTest {
    @Test
    fun onlyTheLeadIsGold() {
        assertFalse(NeedsYouDecideGold.anyGoldBesideLead())
        assertTrue(NeedsYouDecideGold.SHEET_SAVE_IS_GOLD)
    }

    @Test
    fun oneAnswerIsGoldHoweverManyWait() {
        assertEquals(0, NeedsYouDecideGold.goldCount(0))
        assertEquals(1, NeedsYouDecideGold.goldCount(1))
        assertEquals(1, NeedsYouDecideGold.goldCount(3))
        assertEquals(1, NeedsYouDecideGold.goldCount(7))
    }
}
