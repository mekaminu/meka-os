package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** Walk-through 2026-12-06 A15: nothing on Obi's money check is gold, so Plan's lead button is its one gold. */
class MoneyCheckGoldTest {
    @Test
    fun nothingOnObisMoneyCheckIsGold() {
        assertFalse(MoneyCheckGold.CARD_IS_GOLD)
        assertFalse(MoneyCheckGold.HEAD_IS_GOLD)
        assertFalse(MoneyCheckGold.FIGURE_IS_GOLD)
        assertFalse(MoneyCheckGold.ACT_IS_GOLD)
        assertFalse(MoneyCheckGold.LINK_IS_GOLD)
        assertFalse(MoneyCheckGold.anyGold())
    }

    @Test
    fun plansOneGoldIsStillItsLeadButton() {
        assertEquals(MoneyPlanLayout.LEAD_SAVE, MoneyPlanLayout.lead(save = true, clear = true))
        assertEquals(MoneyPlanLayout.LEAD_COUNT, MoneyPlanLayout.lead(save = false, clear = false))
    }
}
