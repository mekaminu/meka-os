package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13, g2a 8): **Money's Bills tab and its sheets** drew gold on the
 * paid bar, a bill due tomorrow, a card due soon, a tight payday, a late refund, "See all" and "2 more ›"; a card's sheet
 * had gold warnings, Paid and Charge card over its gold Done, and a refund's a gold Close it or Copy. Now the tab's one
 * gold thing is the bar of the month's bills already paid, as in the approved mockup, and each sheet's is its Done.
 *
 * What needs a look is Money's amber, as on the other tabs ([SpendingGold], [MoneyAccountsGold]); a bill paid and a
 * refund that's back stay green; the rest is in ink. Both apps draw from here.
 */
object MoneyBillsGold {
    /** The month's bills already paid, as a bar: the tab's one gold thing. */
    const val BAR_IS_GOLD = true
    /** Done on a card's, Until payday's and a refund's sheets: their one gold thing. */
    const val DONE_IS_GOLD = true
    /**
     * A bill due today or tomorrow, a card due soon, near its limit, its 0% ending or charging fees, little safe to
     * spend, a late refund, a regular payment that went up: amber.
     */
    const val WARNING_IS_GOLD = false
    /** "See all 9 ›", "2 more ›", a card's Paid, a refund's Close it and Copy the chase. */
    const val LINK_IS_GOLD = false
    /** Charge card, switched on: the raised fill ringed in the strong ink. */
    const val SWITCH_IS_GOLD = false

    /** Whether anything but the bar is gold on the tab, or but Done on a sheet: never. */
    fun anyGoldBesideLead(): Boolean = WARNING_IS_GOLD || LINK_IS_GOLD || SWITCH_IS_GOLD
}
