package os.meka.core.domain

/**
 * Walk-through 2026-12-06 A15 (the rest after [MoneyPlanChartGold]): Plan's two working cards still drew gold beside the
 * tab's one gold button ([MoneyPlanLayout.lead]): Clear my cards' chosen order chip (Highest interest first) filled gold,
 * its Debt-free tile's date in gold, What if I save…'s total and its last month's bar in gold, and whichever of Make it a
 * goal / Use this plan wasn't the lead outlined in gold with gold words. They now read in the page's ink: the chosen chip
 * is the raised fill ringed in the strong ink with strong words (the other chip plain), the Debt-free date and the save
 * total in the strong ink, the last bar solid strong ink (the rest faint), and a button that isn't the lead outlined in
 * the hairline with words in the strong ink. The lead stays gold; amber (a rate unknown, a plan that never clears) stays.
 */
object MoneyPlanCardGold {
    /** Clear my cards' chosen order: the raised fill ringed in the strong ink, never a gold fill. */
    const val ORDER_CHIP_IS_GOLD = false

    /**
     * Walk-through 2026-12-13 A3 (g2b 4): with both order chips on the raised fill, the one NOT chosen read as the
     * filled, chosen one, so the cover (Smallest balance first ringed) and the open Fold (Highest interest first ringed)
     * seemed to pick opposite ways. Now only the chosen chip has a fill: the raised fill, ringed in the strong ink with
     * strong words; the other is clear, ringed in the hairline with the secondary words. One look on every size.
     */
    const val ORDER_CHIP_UNCHOSEN_IS_FILLED = false

    /** A Plan button that isn't the lead (Make it a goal, Use this plan): outlined in the hairline, strong words. */
    const val OUTLINE_IS_GOLD = false

    /** Clear my cards' Debt-free date: the strong ink (amber when it doesn't fit stays). */
    const val DEBT_FREE_IS_GOLD = false

    /** What if I save…'s total and its last month's bar: the strong ink. */
    const val SAVE_TOTAL_IS_GOLD = false

    /** Whether anything on Plan's two working cards, besides the lead button, is gold: never. */
    fun anyGold(): Boolean = ORDER_CHIP_IS_GOLD || OUTLINE_IS_GOLD || DEBT_FREE_IS_GOLD || SAVE_TOTAL_IS_GOLD
}
