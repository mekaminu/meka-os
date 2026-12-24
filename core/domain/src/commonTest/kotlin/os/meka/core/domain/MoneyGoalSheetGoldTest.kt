package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Week 9 A15 (g05 2): a money goal's sheet keeps one gold thing, Done. */
class MoneyGoalSheetGoldTest {
    private fun row(follows: String?, picked: Boolean) = MoneyGoalRow(
        "g1", "Holiday", "£800 of £3,000 · 27%", 27, follows,
        listOf(MoneyGoalChoice("a1", "Savings", picked), MoneyGoalChoice("a2", "Current", false)), "Holiday",
    )

    @Test
    fun theFollowedLineAndChipAreNeverGold() {
        assertFalse(MoneyGoalSheetGold.FOLLOWS_LINE_IS_GOLD)
        assertFalse(MoneyGoalSheetGold.PICKED_CHIP_IS_GOLD)
    }

    @Test
    fun doneIsTheOneGoldWhetherOrNotItFollows() {
        assertTrue(MoneyGoalSheetGold.DONE_IS_GOLD)
        assertEquals(1, MoneyGoalSheetGold.goldCount(row("Savings · up to date with its balance", picked = true)))
        assertEquals(1, MoneyGoalSheetGold.goldCount(row(null, picked = false)))
    }
}
