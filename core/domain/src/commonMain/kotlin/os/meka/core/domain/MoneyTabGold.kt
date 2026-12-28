package os.meka.core.domain

/**
 * Found and fixing, week 10, A9 (walk-through 2026-12-27, g04 6, g05 4): every Money screen showed more than one gold
 * thing, because the chosen tab was gold-tinted (a brass fill and a gold label, on the Fold's pills and the Mac's side
 * tabs) beside the tab's own lead (Sort them ›, the bills bar, Make it a goal, Open Lunch Flow ›…). In Ask Obi's money
 * chat his own question sat in a gold-tinted bubble beside the answer's gold button.
 *
 * Now the chosen tab reads as Lists' does ([ListsGold.tabInk]): the strong ink on the raised fill, the others the quiet
 * grey; and his question sits on a quiet strong-ink tint, so the chat's one gold thing is still [MoneyChatGold]'s.
 * Obi's orb keeps his colour, as on every page. Both apps draw from here.
 */
object MoneyTabGold {
    /** The chosen tab's label and fill. */
    const val TAB_IS_GOLD = false
    /** His own question's bubble in Ask Obi's money chat. */
    const val QUESTION_IS_GOLD = false

    /** A Money tab's label ink: [PageInk.STRONG] for the chosen tab, else [PageInk.QUIET]. */
    fun tabInk(chosen: Boolean): PageInk = if (chosen) PageInk.STRONG else PageInk.QUIET

    /** How many tabs read in the strong ink with [chosen] picked: always one. */
    fun strongTabs(chosen: MoneyTab): Int = MoneyTabs.ALL.count { tabInk(it == chosen) == PageInk.STRONG }

    /** Gold that the tab strip and the chat's question add beside a tab's own lead: none. */
    fun goldBesideLead(): Int = listOf(TAB_IS_GOLD, QUESTION_IS_GOLD).count { it }
}
