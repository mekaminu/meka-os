package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: Money's side hustle, shared costs, outside things and Edit category sheets have one gold thing. */
class MoneyMoreGoldTest {
    @Test
    fun nothingBesideDoneOrSaveIsGold() {
        assertTrue(MoneyMoreGold.DONE_IS_GOLD)
        assertFalse(MoneyMoreGold.anyGoldBesideLead())
    }

    @Test
    fun saveLeadsOnlyWhileTheCategoryHasAName() {
        assertTrue(MoneyMoreGold.saveIsGold("Treats"))
        assertFalse(MoneyMoreGold.saveIsGold(""))
        assertFalse(MoneyMoreGold.saveIsGold("   "))
    }
}
