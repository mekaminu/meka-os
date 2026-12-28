package os.meka.core.domain

/**
 * Found and fixing, week 9, A15 (walk-through 2026-12-20, g09 4): Today's face drew about nine gold things at once: the
 * header clock's rim, the whole battery line ("Android may pause Navilife · Keep Navilife awake"), a ticked habit's
 * filled check, the fasting card's ring, its "2 h 30 to go · 19:45" and its gold-ringed End, Up next's filled Done, a
 * done evening step's filled check and the capture bar's orb. Today now keeps **one gold thing to tap: Up next's Done**.
 *
 * Two marks stay in the brass because they are not actions: the header clock, Today's now mark ([TodayInkRules]), and
 * the capture bar's orb, Obi's own resting face. Everything else is in Today's ink:
 *
 * - the fasting card's ring sweeps in the strong ink, its line is the secondary grey and End is an outlined pill in
 *   the strong ink (the Fasting page keeps its own gold ring, [FastingGold]);
 * - the battery line's words are the secondary grey (a stop stays critical red) and its "Keep Navilife awake" and the
 *   steps' actions are the strong ink;
 * - a ticked habit chip and a done evening step draw their check in the strong ink; a habit behind its pace names
 *   itself in amber ([TodayInk.ATTENTION]), the colour of a line that wants a look.
 *
 * Found and fixing, week 10, A9 slice 5 (walk-through 2026-12-27, g11 4): Today still drew four or five gold things:
 * beside the lead, the tasks heading's "Day list ›" (or "Plan today's tasks · Day list ›"), its done bar, the Set up
 * card's "Open Setup" (the Mac's setup line's "Open Setup ›"), and a done task's filled check (the "2 done today" line
 * and the ticked rows). All four are now the strong ink (the link and Open Setup as words, the bar's fill and the
 * checks), so the lead stands alone.
 *
 * Week 10, A9 slice 6 (g11 4, the rest): the "You're clear." ring breathes in the strong ink, and Today's health line
 * ("Navilife health · 2 things need a look") is amber with its unfolded fixes in the strong ink ([HealthGold]). Two
 * golds the reviewer counted stay, on purpose: the capture bar's mic is Obi's orb (his resting face, kept in week 9),
 * and the now line's time, dot and hairline are the now mark Meka approved in the Today mockup
 * (`docs/design/day-list/TodayNew.dc.html`, the gold "NOW" and "Now" row); neither is an action beside the lead.
 *
 * Non-AI and pure; the Fold and the Mac both draw from here.
 */
object TodayGold {
    /** The lead: Up next's Done, filled gold. */
    const val UP_NEXT_DONE_IS_GOLD = true

    /** The fasting card's ring sweep. */
    const val FASTING_RING_IS_GOLD = false

    /** The fasting card's "2 h 30 to go · 19:45". */
    const val FASTING_LINE_IS_GOLD = false

    /** The fasting card's End pill (its word and its outline). */
    const val FASTING_END_IS_GOLD = false

    /** The battery line's words (a stop is critical red whatever this says). */
    const val BATTERY_LINE_IS_GOLD = false

    /** "Allow in Android", "Open Samsung battery" and "Got it" under the battery line. */
    const val BATTERY_ACTION_IS_GOLD = false

    /** A ticked habit chip's check. */
    const val HABIT_TICK_IS_GOLD = false

    /** A done evening step's filled check. */
    const val EVENING_DONE_IS_GOLD = false

    /** The tasks heading's "Day list ›" / "Plan today's tasks · Day list ›" (week 10 A9 slice 5). */
    const val DAY_LIST_LINK_IS_GOLD = false

    /** The thin done bar under the tasks heading (week 10 A9 slice 5). */
    const val DONE_BAR_IS_GOLD = false

    /** The Set up card's "Open Setup" and the Mac setup line's "Open Setup ›" (week 10 A9 slice 5). */
    const val SETUP_OPEN_IS_GOLD = false

    /** A done task's check: the "2 done today" line's and each ticked row's (week 10 A9 slice 5). */
    const val DONE_TICK_IS_GOLD = false

    /** The breathing ring beside "You're clear." (week 10 A9 slice 6). */
    const val CLEAR_RING_IS_GOLD = false

    /** A habit chip's name while it's behind its pace: amber, a line that wants a look. */
    fun habitTitle(done: Boolean, behind: Boolean): TodayInk? = when {
        done -> TodayInk.LIVE
        behind -> TodayInk.ATTENTION
        else -> null // the strong ink
    }

    /** The marks drawn in the brass that are not actions: the clock (now mark) and Obi's orb. */
    const val CLOCK_IS_NOW_MARK = true
    const val ORB_IS_OBI = true

    /** Whether anything on Today's face that you tap is gold beside the lead: never. */
    fun anyGoldBesideLead(): Boolean = FASTING_RING_IS_GOLD || FASTING_LINE_IS_GOLD || FASTING_END_IS_GOLD ||
        BATTERY_LINE_IS_GOLD || BATTERY_ACTION_IS_GOLD || HABIT_TICK_IS_GOLD || EVENING_DONE_IS_GOLD ||
        DAY_LIST_LINK_IS_GOLD || DONE_BAR_IS_GOLD || SETUP_OPEN_IS_GOLD || DONE_TICK_IS_GOLD || CLEAR_RING_IS_GOLD ||
        HealthGold.TODAY_LINE_IS_GOLD || HealthGold.TODAY_FIX_IS_GOLD

    /** How many gold things Today's face shows with every card out: the lead, the clock and the orb. */
    fun goldCount(): Int = listOf(UP_NEXT_DONE_IS_GOLD, CLOCK_IS_NOW_MARK, ORB_IS_OBI).count { it } +
        listOf(FASTING_RING_IS_GOLD, FASTING_LINE_IS_GOLD, FASTING_END_IS_GOLD, BATTERY_LINE_IS_GOLD,
            BATTERY_ACTION_IS_GOLD, HABIT_TICK_IS_GOLD, EVENING_DONE_IS_GOLD, DAY_LIST_LINK_IS_GOLD, DONE_BAR_IS_GOLD,
            SETUP_OPEN_IS_GOLD, DONE_TICK_IS_GOLD, CLEAR_RING_IS_GOLD, HealthGold.TODAY_LINE_IS_GOLD, HealthGold.TODAY_FIX_IS_GOLD).count { it }
}
