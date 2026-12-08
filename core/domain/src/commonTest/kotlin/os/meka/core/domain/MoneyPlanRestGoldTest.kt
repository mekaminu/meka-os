package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertFalse

/** Walk-through 2026-12-06 A15: PAYING ABROAD and Goals' empty card keep gold to Plan's lead button. */
class MoneyPlanRestGoldTest {
    @Test
    fun abroadAndTheEmptyGoalsCardAreNotGold() {
        assertFalse(MoneyPlanRestGold.NO_FEES_IS_GOLD)
        assertFalse(MoneyPlanRestGold.EMPTY_MARK_IS_GOLD)
        assertFalse(MoneyPlanRestGold.START_ICON_IS_GOLD)
        assertFalse(MoneyPlanRestGold.anyGold())
    }
}
