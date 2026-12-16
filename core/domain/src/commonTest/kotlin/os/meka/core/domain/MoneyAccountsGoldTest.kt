package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: Money's Accounts has at most one gold thing, and an account's sheet only its Done. */
class MoneyAccountsGoldTest {
    private fun bank(lit: Boolean) = MoneyBankView(MoneyBank.HEAD, "Through Lunch Flow", lit, refreshing = false, reconnect = emptyList(), restoreLine = null, spoken = "")
    private fun row(kind: MoneyMoreKind, lit: Boolean) = MoneyMoreRow(kind, "Title", "Line", lit, "")

    @Test
    fun nothingBesideTheLeadIsGold() {
        assertFalse(MoneyAccountsGold.anyGoldBesideLead())
        assertTrue(MoneyAccountsGold.SHEET_DONE_IS_GOLD)
    }

    @Test
    fun openLunchFlowLeadsOnlyWhileTheBanksNeedHim() {
        assertTrue(MoneyAccountsGold.openBankIsGold(bank(lit = true)))
        assertFalse(MoneyAccountsGold.openBankIsGold(bank(lit = false)))
        assertFalse(MoneyAccountsGold.openBankIsGold(null))
    }

    @Test
    fun onlyANearTaxDateWarnsInMore() {
        assertTrue(MoneyAccountsGold.moreIsWarning(row(MoneyMoreKind.SIDE_HUSTLE, lit = true)))
        assertFalse(MoneyAccountsGold.moreIsWarning(row(MoneyMoreKind.SIDE_HUSTLE, lit = false)))
        assertFalse(MoneyAccountsGold.moreIsWarning(row(MoneyMoreKind.SHARED_COSTS, lit = true)))
    }
}
