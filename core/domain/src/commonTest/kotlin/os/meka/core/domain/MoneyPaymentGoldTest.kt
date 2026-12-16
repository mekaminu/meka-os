package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: a payment's sheet, its New category form and the sorter have one gold thing. */
class MoneyPaymentGoldTest {
    @Test
    fun nothingBesideTheLeadIsGold() = assertFalse(MoneyPaymentGold.anyGoldBesideLead())

    @Test
    fun createLeadsOnlyWhileTheOpenFormHasAName() {
        assertTrue(MoneyPaymentGold.createIsGold(making = true, name = "Treats"))
        assertFalse(MoneyPaymentGold.createIsGold(making = true, name = "  "))
        assertFalse(MoneyPaymentGold.createIsGold(making = false, name = "Treats"))
    }

    @Test
    fun exactlyOneOfCreateAndDoneLeads() {
        for (making in listOf(true, false)) for (name in listOf("", " ", "Treats")) {
            assertEquals(!MoneyPaymentGold.createIsGold(making, name), MoneyPaymentGold.doneIsGold(making, name), "$making '$name'")
        }
    }
}
