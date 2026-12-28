package os.meka.core.domain

/**
 * Found and fixing, week 9, A15 (walk-through 2026-12-20, g07 10, "the Day list's and Calendar's many"): the Calendar
 * drew gold on a hidden event's Show, the running event's "Now · …" line, a fixture's line, the "Clashes with work …"
 * line, the Work label while at work, today's busy dots and the folded week strip's load bars, beside its now mark.
 *
 * The Calendar's gold is **the now mark alone**: today's number (the Agenda's pill, the strip's number, the Week grid's
 * today pill) and the now line with its breathing dot, as Today's header clock ([TodayGold.CLOCK_IS_NOW_MARK]). Nothing
 * you tap on the Calendar is gold: + Add event was already the raised pill in the strong ink. While an event is held to
 * move, its time hint and the landing ring stay brass (they show only while held, as [DayListGold.landingRingIsGold]).
 * Everything else is in the page's inks:
 *
 * - Show, beside a hidden event, is the strong ink, as Undo is ([TomorrowPageRules.UNDO_IS_GOLD]);
 * - the running event's "Now · …" line and a fixture's line are the strong ink (information, not an action);
 * - the "Clashes with work …" line is the clash colour, the same amber as the Week grid's clash dot and outline, so
 *   the legend's one colour means a clash everywhere;
 * - the Work label while at work is the strong ink (off work, its dim grey as before);
 * - today's busy dots are the secondary grey, as every other day's; the strip's load bars the secondary grey.
 *
 * Found and fixing, week 10, A9 slice 7 (walk-through 2026-12-27, g09 5): the ⓘ's sheet ("Calendar" over the tab's
 * lines) closed on a gold Close over the gold now mark, on Week and Agenda alike (the Mac's popover a filled default
 * button). Its Close is now the strong ink, as every page's Close ([PageCloseRules.CLOSE_IS_GOLD]) and Calendars'
 * sheet's ([CalendarsGold.CLOSE_IS_GOLD]). With nothing connected, the empty Calendar keeps two golds on purpose: the
 * now mark (today's number) and its one thing to tap, Connect a calendar, as Today keeps its clock beside its lead.
 *
 * Non-AI and pure; the Fold and the Mac both draw from here.
 */
object CalendarGold {
    /** The now mark: today's number and the now line. Not an action. */
    const val NOW_MARK_IS_GOLD = true

    const val SHOW_IS_GOLD = false
    /** The running event's "Now · …" line. */
    const val RUNNING_LINE_IS_GOLD = false
    /** A fixture's line under its title. */
    const val FIXTURE_LINE_IS_GOLD = false
    /** "Clashes with work · …" under an event. */
    const val CLASH_LINE_IS_GOLD = false
    /** The heading's Work label while at work. */
    const val WORK_LABEL_IS_GOLD = false
    /** The busy dots under today's number. */
    const val TODAY_DOTS_ARE_GOLD = false
    /** The folded week strip's load bars. */
    const val LOAD_BARS_ARE_GOLD = false
    /** The ⓘ sheet's Close (the Mac's popover Done): the strong ink (week 10 A9 slice 7). */
    const val INFO_CLOSE_IS_GOLD = false
    /** The empty Calendar's Connect a calendar: its one thing to tap, gold beside the now mark. */
    const val EMPTY_CONNECT_IS_LEAD = true

    /** The ink the clash line is drawn in. */
    enum class ClashInk { CLASH, STRONG, GOLD }
    val CLASH_LINE_INK = ClashInk.CLASH

    /** A move's time hint and the landing ring: brass only while an event is held. */
    fun moveHintIsGold(held: Boolean): Boolean = held

    /** Whether anything on the Calendar at rest, beside the now mark, is gold: never. */
    fun anyGoldBesideNowMark(): Boolean = SHOW_IS_GOLD || RUNNING_LINE_IS_GOLD || FIXTURE_LINE_IS_GOLD ||
        CLASH_LINE_IS_GOLD || WORK_LABEL_IS_GOLD || TODAY_DOTS_ARE_GOLD || LOAD_BARS_ARE_GOLD ||
        INFO_CLOSE_IS_GOLD || CLASH_LINE_INK == ClashInk.GOLD

    /** How many kinds of gold the Calendar shows at rest: the now mark alone. */
    fun goldKinds(held: Boolean = false): Int = listOf(NOW_MARK_IS_GOLD, SHOW_IS_GOLD, RUNNING_LINE_IS_GOLD,
        FIXTURE_LINE_IS_GOLD, CLASH_LINE_IS_GOLD, WORK_LABEL_IS_GOLD, TODAY_DOTS_ARE_GOLD, LOAD_BARS_ARE_GOLD,
        INFO_CLOSE_IS_GOLD, moveHintIsGold(held)).count { it }

    /** How many gold things the Calendar shows with nothing connected: the now mark and Connect a calendar. */
    fun emptyGoldCount(): Int = listOf(NOW_MARK_IS_GOLD, EMPTY_CONNECT_IS_LEAD, INFO_CLOSE_IS_GOLD).count { it }
}
