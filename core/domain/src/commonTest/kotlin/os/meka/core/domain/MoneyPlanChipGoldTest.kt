package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MoneyPlanChipGoldTest {
    @Test
    fun aChosenChipIsTheStrongInkNotBrass() {
        assertFalse(MoneyPlanChipGold.SPAN_CHIP_IS_GOLD)
        assertFalse(MoneyPlanChipGold.FUN_CHIP_IS_GOLD)
        assertEquals(PageInk.STRONG, MoneyPlanChipGold.chipInk(chosen = true))
        assertEquals(PageInk.QUIET, MoneyPlanChipGold.chipInk(chosen = false))
        assertTrue(MoneyPlanChipGold.CHOSEN_TINT_ALPHA in 0.05f..0.2f)
    }

    @Test
    fun planKeepsOneGoldWithBothChipsChosen() {
        assertEquals(0, MoneyPlanChipGold.goldBesideLead(spanChosen = true, funChosen = true))
        assertEquals(0, MoneyPlanChipGold.goldBesideLead(spanChosen = true, funChosen = false))
    }
}
