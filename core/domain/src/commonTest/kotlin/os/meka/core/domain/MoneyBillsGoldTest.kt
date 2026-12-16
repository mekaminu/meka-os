package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: Money's Bills keeps gold to the paid bar, and its sheets to Done. */
class MoneyBillsGoldTest {
    @Test
    fun onlyThePaidBarAndDoneAreGold() {
        assertTrue(MoneyBillsGold.BAR_IS_GOLD)
        assertTrue(MoneyBillsGold.DONE_IS_GOLD)
        assertFalse(MoneyBillsGold.anyGoldBesideLead())
    }
}
