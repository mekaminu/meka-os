package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13, g2a 8): **Money's Accounts tab** drew gold on every account's
 * two letters, each card's owed amount, the net worth line, the bank card's line, Refresh, Sync them again and Open Lunch
 * Flow, the year's Open and figures, and the side hustle's near date; an account's sheet had a gold Import, gold switches
 * and a gold Remove over its gold Done. Now the tab has at most one gold thing, the one to do next: "Open Lunch Flow ›"
 * while his banks need him ([openBankIsGold]), else nothing. The sheet's one gold thing is its Done.
 *
 * What's owed, a bank to reconnect, a card due soon, a year that spent more and a tax date near are Money's amber, as
 * on Trading and Spending ([TradingGold], [SpendingGold]); the rest is in ink. Both apps draw from here.
 */
object MoneyAccountsGold {
    /** An account's two letters in its tile: the secondary ink. */
    const val INITIALS_ARE_GOLD = false
    /** A card's "−£4,200", and what he typed outside his accounts when it's owed: amber. */
    const val OWED_IS_GOLD = false
    /** The banks' line and each Reconnect line, a card due soon, the year's "more than last year", a tax date near: amber. */
    const val WARNING_IS_GOLD = false
    /** Net worth, month by month: the strong ink, as Trading's line. */
    const val LINE_IS_GOLD = false
    /** Refresh, Sync them again, the year's Open and Fold, the sheet's Import. */
    const val LINK_IS_GOLD = false
    /** It's a card and Side hustle account, switched on: the raised fill ringed in the strong ink. */
    const val SWITCH_IS_GOLD = false
    /** The remove question's own "Remove": the critical red. */
    const val REMOVE_IS_GOLD = false
    /** The account sheet's Done: its one gold thing. */
    const val SHEET_DONE_IS_GOLD = true

    /** "Open Lunch Flow ›": the tab's gold while an account waits to be reconnected or the banks couldn't be read. */
    fun openBankIsGold(b: MoneyBankView?): Boolean = b?.lit == true

    /** A lit More row is a warning only for the side hustle (a tax date near); who owes whom is news, in the strong ink. */
    fun moreIsWarning(r: MoneyMoreRow): Boolean = r.lit && r.kind == MoneyMoreKind.SIDE_HUSTLE

    /** Whether anything but the lead is gold on the tab, or but Done on the sheet: never. */
    fun anyGoldBesideLead(): Boolean = INITIALS_ARE_GOLD || OWED_IS_GOLD || WARNING_IS_GOLD || LINE_IS_GOLD ||
        LINK_IS_GOLD || SWITCH_IS_GOLD || REMOVE_IS_GOLD
}
