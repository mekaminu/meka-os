package os.meka.core.domain

/**
 * Found and fixing, week 10, A9 (walk-through 2026-12-27, g19 6): typing in Ask's field showed two gold things, the
 * "See all 7 matches" link under the matches and the chosen Life · Daily · Settings tab under it (a brass pill with a
 * gold label).
 *
 * Now the chosen tab reads as Money's and Lists' do ([MoneyTabGold], [ListsGold.tabInk]): the strong ink on the raised
 * fill, the others the quiet grey. So while the matches show, See all is the one gold thing; with nothing typed the
 * tabs add no gold beside the page's own lead. Obi's orb keeps his colour, as on every page. Both apps draw from here.
 */
object AskSearchGold {
    /** The chosen hub tab's label and pill. */
    const val TAB_IS_GOLD = false
    /** "See all 7 matches" under the field's matches. */
    const val SEE_ALL_IS_GOLD = true

    /** A hub tab's label ink: [PageInk.STRONG] for the chosen tab, else [PageInk.QUIET]. */
    fun tabInk(chosen: Boolean): PageInk = if (chosen) PageInk.STRONG else PageInk.QUIET

    /** How many hub tabs read in the strong ink with [chosen] picked: always one. */
    fun strongTabs(chosen: AskTab): Int = AskHubRules.TABS.count { tabInk(it == chosen) == PageInk.STRONG }

    /** Gold things while the field's matches show: See all (when there are more than shown) plus the tab strip's. */
    fun goldWhileSearching(seeAll: Boolean): Int =
        listOf(seeAll && SEE_ALL_IS_GOLD, TAB_IS_GOLD).count { it }
}
