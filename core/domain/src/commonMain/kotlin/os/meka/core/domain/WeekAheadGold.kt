package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13, g5b 3): **Week ahead** drew gold on Close, Listen, every line
 * that needs a look, each Family sync dot and the picked goals, so gold meant a clash and a choice at once. The page now
 * keeps it for its one lead, "▶ Listen" / "■ Stop"; Close, the sync's dots and a picked goal's tick are in the page's ink.
 *
 * What needs a look (an event before he's home, the children off on an office day, a last day to cancel) takes the
 * calendar's amber, as the Calendar's clash dot: a warning, not the thing to tap. Where the line has a reason
 * ([WeekAheadLine.mark]) only the reason is amber, under its event in the strong ink. Both apps draw from here.
 */
object WeekAheadGold {
    const val LISTEN_IS_GOLD = true
    const val CLOSE_IS_GOLD = false
    /** A lit line, or its reason: amber. */
    const val WARNING_IS_GOLD = false
    /** Family sync's dots: the faint ink. */
    const val SYNC_DOT_IS_GOLD = false
    /** A goal picked for the week: its tick in the strong ink. */
    const val PICK_IS_GOLD = false

    /** Whether anything but Listen is gold: never. */
    fun anyGoldBesideLead(): Boolean = CLOSE_IS_GOLD || WARNING_IS_GOLD || SYNC_DOT_IS_GOLD || PICK_IS_GOLD
}
