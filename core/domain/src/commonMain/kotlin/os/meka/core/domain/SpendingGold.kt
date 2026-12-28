package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13, g2a 8): **Money's Spending tab** drew gold on almost every
 * line: the ring's and the rows' "£N over usual", Came in and Left, the month's arrows, the view chips, every "All N ›"
 * and "See all", money in, a payment worth a look and its That's fine, the travel card, Undo and the mic beside Ask Obi.
 * Now the tab has at most one gold thing, the one to do next: "Sort them ›" while payments wait for a category
 * ([sortIsGold]), else nothing. The chosen tab is the strong ink ([MoneyTabGold], week 10) and Obi's dot his colour, as on every Money tab, and the
 * categories keep their own colours.
 *
 * Over usual, a charge worth a look and a month above the average are warnings, so they take Money's amber, as Trading's
 * do ([TradingGold]). Money in is said by its "+" in the strong ink. Both apps draw from here.
 */
object SpendingGold {
    /** "£113 over usual by the 21st" in the ring and on the rows, a payment worth a look, above the average: amber. */
    const val WARNING_IS_GOLD = false
    /** Came in and Left in the tiles, the month in review's too, and a payment in: the strong ink. */
    const val MONEY_IN_IS_GOLD = false
    /** ‹ › either side of the month. */
    const val ARROW_IS_GOLD = false
    /** Categories · Needs vs wants: the chosen one ringed in the strong ink. */
    const val VIEW_CHIP_IS_GOLD = false
    /** "All 10 ›", "See all 42 ›", "2 more ›", That's fine and Undo. */
    const val LINK_IS_GOLD = false
    /** The card to use abroad, or on the trip that's near. */
    const val TRAVEL_IS_GOLD = false
    /** The mic beside Ask Obi, on every Money tab (each has its own lead). */
    const val MIC_IS_GOLD = false

    /** "Sort them ›": the tab's gold while a payment has no category. */
    fun sortIsGold(m: MoneyMonth?): Boolean = m?.unsorted != null

    /** Whether anything but the lead is gold: never. */
    fun anyGoldBesideLead(): Boolean = WARNING_IS_GOLD || MONEY_IN_IS_GOLD || ARROW_IS_GOLD || VIEW_CHIP_IS_GOLD ||
        LINK_IS_GOLD || TRAVEL_IS_GOLD || MIC_IS_GOLD
}
