package os.meka.core.domain

/**
 * Walk-through 2026-12-06 A15 (the rest after [MoneyPlanCardGold]): two more of Plan's cards drew gold beside the tab's
 * one gold button ([MoneyPlanLayout.lead]). PAYING ABROAD's account with no foreign fees had a full gold bar and its
 * "No fees" in gold, and Goals' empty card had a gold-ringed ◎ and a gold icon on each start tile. They now read in the
 * page's ink: a fee-free account's bar and "No fees" in the strong ink (an account that charged fees keeps its bar in
 * the alarm tone, as it is a warning, not an action), the empty card's ring in the faint ink with its ◎ grey, and the
 * start tiles' icons in the strong ink. The lead stays gold.
 */
object MoneyPlanRestGold {
    /** PAYING ABROAD: a fee-free account's bar and its "No fees", the strong ink. */
    const val NO_FEES_IS_GOLD = false

    /** Goals' empty card: the ring and ◎ beside its title, the faint ink and grey. */
    const val EMPTY_MARK_IS_GOLD = false

    /** Goals' empty card: each start tile's icon, the strong ink. */
    const val START_ICON_IS_GOLD = false

    /** Whether anything on PAYING ABROAD or Goals' empty card is gold: never. */
    fun anyGold(): Boolean = NO_FEES_IS_GOLD || EMPTY_MARK_IS_GOLD || START_ICON_IS_GOLD
}
