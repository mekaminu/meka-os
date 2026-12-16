package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13, g2a 8): **Money's side hustle, shared costs, outside things and
 * Edit category sheets** drew gold over a gold Done or Save: a profit, who owes whom, the chosen share, a tax date near, an
 * email's money not in the statements, Settled up, a cap nearly used, Hide from the ring when on, Delete and Undo. Now each
 * sheet has one gold thing, the one that finishes it: Done, or Save on Edit category ([saveIsGold]).
 *
 * What needs a look is Money's amber, as on Accounts ([MoneyAccountsGold]); the Delete that deletes takes the critical
 * red; the rest is in ink. Both apps draw from here.
 */
object MoneyMoreGold {
    /** Done on the side hustle's, the shared costs' and the outside things' sheets: their one gold thing. */
    const val DONE_IS_GOLD = true
    /** The tax year's "Profit £1,240" and who owes whom: the strong ink, the words say it. */
    const val FIGURE_IS_GOLD = false
    /** The chosen share to put aside, his share of the shared costs, Hide from the ring: raised, ringed in the strong ink. */
    const val CHIP_IS_GOLD = false
    /** A tax date within 30 days, an email's money not in the statements, a cap nearly used or over: amber. */
    const val WARNING_IS_GOLD = false
    /** Settled up, Change on Edit category's colour and icon, and Undo on its bar. */
    const val LINK_IS_GOLD = false
    /** Delete category and the question's own Delete: the critical red. */
    const val DELETE_IS_GOLD = false

    /** Edit category's Save: its one gold thing while [name] can be kept; with no name, nothing is gold. */
    fun saveIsGold(name: String): Boolean = MoneyOwnCategories.clean(name) != null

    /** Whether anything but Done or Save is gold on these sheets: never. */
    fun anyGoldBesideLead(): Boolean = FIGURE_IS_GOLD || CHIP_IS_GOLD || WARNING_IS_GOLD || LINK_IS_GOLD || DELETE_IS_GOLD
}
