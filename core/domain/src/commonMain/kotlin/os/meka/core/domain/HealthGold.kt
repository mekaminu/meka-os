package os.meka.core.domain

/**
 * Found and fixing, week 10, A9 slice 6 (walk-through 2026-12-27, g16 1): Health drew three or four gold buttons at once
 * (Turn on, Reconnect, Allow, Allow; or Turn on, Allow, Work mode, Fix, Keep awake), all the same weight, and the
 * summary "2 things need a look" in the gold too. Health now keeps **one gold thing to tap: the first fix shown**, a
 * broken row's before one that only needs a look. Every other fix pill reads in the strong ink on the same raised
 * pill, so it is still a button, just not the lead.
 *
 * Words that only tell you something are never gold: the summary is the critical colour when something is broken,
 * amber ([TodayInk.ATTENTION]) when something needs a look, else the secondary grey. Today's health line follows the
 * same rule, and its unfolded fixes and "Open Health" are the strong ink, since Today's one gold is Up next's Done
 * ([TodayGold]).
 *
 * Non-AI and pure; the Fold and the Mac both draw from here. Each app says which rows show their fix there (the Mac
 * can't reach the phone's settings), and passes those rows' keys in order.
 */
object HealthGold {
    /** The summary while something needs a look (not broken): amber, never gold. */
    const val SUMMARY_IS_GOLD = false

    /** Today's health line while something needs a look: amber, never gold. */
    const val TODAY_LINE_IS_GOLD = false

    /** The fixes unfolded under Today's health line, and its "Open Health". */
    const val TODAY_FIX_IS_GOLD = false

    /**
     * The one fix drawn gold among [shown] (the rows whose fix this screen shows, in the page's order): the first broken
     * row's, else the first row's. Null when nothing shows a fix.
     */
    fun leadFixKey(shown: List<HealthRow>): String? =
        (shown.firstOrNull { it.state == HealthState.BAD } ?: shown.firstOrNull())?.key

    /** Whether [row]'s fix pill is gold, given the rows whose fix shows ([shown]). */
    fun fixIsGold(row: HealthRow, shown: List<HealthRow>): Boolean = row.key == leadFixKey(shown)

    /** The summary's ink: null for the critical colour (something broken), else amber or the secondary grey. */
    fun summaryInk(view: HealthView): TodayInk? = when {
        view.critical -> null
        view.attention > 0 -> TodayInk.ATTENTION
        else -> TodayInk.LIVE
    }

    /** How many gold things the page shows with [shown] fixes: at most one. */
    fun goldCount(shown: List<HealthRow>): Int = shown.count { fixIsGold(it, shown) }
}
