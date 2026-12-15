package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13, g4a 10 and g4b 3): **Calendars** drew Close, every account's
 * Reconnect and Allow editing, "Editing allowed · …", the phone's Allow, each Rename, the weather's lit lines, Where I am
 * now's button and Refresh in gold beside its gold + Add. The page now keeps one gold thing:
 *
 * - **the first Reconnect** while a sign-in has ended, since nothing from that calendar comes through until he taps it
 *   (+ Add then steps back to an outline in ink);
 * - else **+ Add**, or the empty card's Connect a calendar while nothing is connected ([CalendarsPageRules.emptyCardAdds]).
 *
 * Everything else is in the page's ink; a weather line that needs a look (a town not found, location not allowed) is in
 * the calendar's amber, as Week ahead's warnings are. In the sheets it opens Close is in ink. The Fold and the Mac both
 * draw from here.
 */
object CalendarsGold {
    /** An ended account's Reconnect: gold for the first one down the page ([endedBefore] accounts above it have ended too). */
    fun reconnectIsGold(endedBefore: Int): Boolean = endedBefore == 0

    /** + Add: the page's gold unless one of the [ended] sign-ins' Reconnect has it. */
    fun addIsGold(ended: Int): Boolean = ended == 0

    const val CLOSE_IS_GOLD = false
    /** Allow editing (Stop editing was already quiet). */
    const val EDITING_IS_GOLD = false
    /** "Editing allowed · events you add or change in Navilife go to Google". */
    const val EDITING_LINE_IS_GOLD = false
    /** This phone's calendars' Allow. */
    const val PHONE_ALLOW_IS_GOLD = false
    const val RENAME_IS_GOLD = false
    /** Where I am now's Turn on / Turn off, and the Mac's Use About you's. */
    const val WEATHER_BUTTON_IS_GOLD = false
    /** A weather line that needs a look: amber, not gold. */
    const val WARNING_IS_GOLD = false
    const val REFRESH_IS_GOLD = false

    /** Whether anything on the page is gold beside its lead. */
    fun anyGoldBesideLead(): Boolean = CLOSE_IS_GOLD || EDITING_IS_GOLD || EDITING_LINE_IS_GOLD || PHONE_ALLOW_IS_GOLD ||
        RENAME_IS_GOLD || WEATHER_BUTTON_IS_GOLD || WARNING_IS_GOLD || REFRESH_IS_GOLD
}
