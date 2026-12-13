package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** Walk-through 2026-12-06 A15: Plan's clear and save cards keep gold to the tab's lead button. */
class MoneyPlanCardGoldTest {
    @Test
    fun plansCardsAreNotGoldBesideTheLead() {
        assertFalse(MoneyPlanCardGold.ORDER_CHIP_IS_GOLD)
        assertFalse(MoneyPlanCardGold.OUTLINE_IS_GOLD)
        assertFalse(MoneyPlanCardGold.DEBT_FREE_IS_GOLD)
        assertFalse(MoneyPlanCardGold.SAVE_TOTAL_IS_GOLD)
        assertFalse(MoneyPlanCardGold.anyGold())
    }

    @Test
    fun onlyTheChosenOrderChipIsFilled() {
        // Walk-through 2026-12-13 A3: a filled unchosen chip read as the chosen one.
        assertFalse(MoneyPlanCardGold.ORDER_CHIP_UNCHOSEN_IS_FILLED)
    }

    @Test
    fun theLeadIsStillOneButton() {
        assertEquals(MoneyPlanLayout.LEAD_SAVE, MoneyPlanLayout.lead(save = true, clear = true))
    }
}
