package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: Money's Spending has at most one gold thing, Sort them. */
class SpendingGoldTest {
    private fun month(unsorted: Int) = MoneyMonth(
        0, "October 2026", "Spent £40 in October", null, false, emptyList(), emptyList(), 0,
        unsorted = if (unsorted == 0) null else MoneyUnsortedView(unsorted, MoneySorter.line(unsorted), emptyList(), "spoken"),
    )

    @Test
    fun nothingButSortThemIsGold() = assertFalse(SpendingGold.anyGoldBesideLead())

    @Test
    fun sortThemLeadsOnlyWhilePaymentsWaitForACategory() {
        assertTrue(SpendingGold.sortIsGold(month(3)))
        assertFalse(SpendingGold.sortIsGold(month(0)))
        assertFalse(SpendingGold.sortIsGold(null))
    }
}
