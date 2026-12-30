package os.meka.core.domain

/** One habit on Today's Habits card: its kind tile, name, line, and the cross and tick beside it. */
data class TodayHabitsRow(
    val id: String,
    val name: String,
    /** The Habits page's own line: "Do · 9 day streak", "Avoid · no slips in 7 days", "Do · added today". */
    val meta: String,
    val avoid: Boolean,
    /** "Done: Stretch" / "Kept off: No biscuits" (the tick, for a screen reader). */
    val keepLabel: String,
    /** "Missed: Stretch" / "Slipped: No biscuits" (the cross, for a screen reader). */
    val missLabel: String,
)

/** A list to switch to on the card (Morning, All day, Night time, then his own lists with habits today). */
data class TodayHabitsList(val name: String, val selected: Boolean)

/**
 * Today's Habits card (Goals with habits, step 5; design `TodayHabits.dc.html`, approved by Meka 2026-12-30 10:35;
 * a copy in docs/design/habits/). One list at a time (the one for the time of day unless he picks another), "2 of 5"
 * marked, a bar of kept and missed, and the next [TodayHabitsRules.MAX_ROWS] habits still to mark, each with a cross
 * (missed) and a tick (kept or done). Once the list is all marked the rows fold away and the foot says how it went.
 */
data class TodayHabitsCard(
    /** The list shown. */
    val list: String,
    /** The lists to switch between; one alone draws no switch. */
    val lists: List<TodayHabitsList>,
    /** "2 of 5": habits marked (kept or missed) of the list's habits today. */
    val count: String,
    /** "2 of 5 night time habits marked" for a screen reader. */
    val countLabel: String,
    val kept: Int,
    val missed: Int,
    val total: Int,
    /** The next habits still to mark, at most [TodayHabitsRules.MAX_ROWS]; empty once the list is finished. */
    val rows: List<TodayHabitsRow>,
    /** "2 more after these", "Last 2 for night time", "Night time habits finished · 4 kept, 1 missed". */
    val foot: String,
    /** Every habit on the list marked: the rows fold away and [foot] reads in green. */
    val finished: Boolean,
    /** The local epoch day the marks are for. */
    val day: Long,
) {
    /** 0–1, the kept share of the bar (green). */
    val keptShare: Float get() = if (total == 0) 0f else kept.toFloat() / total
    /** 0–1, the missed share of the bar (red), after the kept share. */
    val missedShare: Float get() = if (total == 0) 0f else missed.toFloat() / total
    /** Whether the switch between lists shows (two or more lists with habits today). */
    val showsSwitch: Boolean get() = lists.size > 1
}

/** Today's Habits card (non-AI, pure, unit-tested); see [TodayHabitsCard]. */
object TodayHabitsRules {
    const val TITLE = "Habits"
    const val SEE_ALL = "See all ›"
    const val SEE_ALL_LABEL = "Open Habits"
    const val UNDO = "Undo"
    const val MAX_ROWS = 3
    /** Morning until noon, All day until 18:00, then Night time. */
    const val NOON = 12 * 60
    const val EVENING = 18 * 60

    /** Nothing on the card is gold (Today keeps its one gold, the lead: [TodayGold.anyGoldBesideLead]). */
    const val TICK_IS_GOLD = false
    const val SEE_ALL_IS_GOLD = false
    const val UNDO_IS_GOLD = false

    /** The list for the time of day ([minuteOfDay] after local midnight). */
    fun listForTime(minuteOfDay: Int): String = when {
        minuteOfDay < NOON -> HabitBoardRules.MORNING
        minuteOfDay < EVENING -> HabitBoardRules.ALL_DAY
        else -> HabitBoardRules.NIGHT
    }

    /** Today's mark on [h]: the last of its seven days (ending on the view's today), else its tick. */
    fun todayMark(h: HabitItem): HabitMark =
        h.recent.lastOrNull() ?: if (h.doneToday) HabitMark.DONE else HabitMark.CLEAR

    /**
     * Whether [h] asks for a mark today: added by today, and not an N-a-week habit whose week is already met (left
     * unmarked, it would sit there asking all week; marked today it stays, so the count holds).
     */
    fun counts(h: HabitItem, today: Long): Boolean {
        if (h.createdDay > today) return false
        if (h.weekly && h.pace == HabitPace.WEEK_MET && todayMark(h) == HabitMark.CLEAR) return false
        return true
    }

    /**
     * The card for [view] (with any marks on their way drawn in, [HabitBoardRules.shown]) at [minuteOfDay], showing
     * [chosen] when he picked a list (else the time of day's, or the first list with habits today); null when no
     * habit asks for a mark today.
     */
    fun card(view: GoalsView?, minuteOfDay: Int, chosen: String? = null): TodayHabitsCard? {
        if (view == null) return null
        val today = view.today
        val habits = view.habits.filter { counts(it, today) }
        if (habits.isEmpty()) return null
        val own = habits.mapNotNull { it.list }.distinct().sortedBy { it.lowercase() }
        val names = (HabitBoardRules.DEFAULT_LISTS + own).distinct()
            .filter { n -> habits.any { HabitBoardRules.listName(it) == n } }
        val timeList = listForTime(minuteOfDay)
        val list = when {
            chosen != null && chosen in names -> chosen
            timeList in names -> timeList
            else -> names.first()
        }
        // The Habits page's order inside a list: oldest first, then by name.
        val inList = habits.filter { HabitBoardRules.listName(it) == list }
            .sortedWith(compareBy<HabitItem> { it.createdDay }.thenBy { it.title.lowercase() }.thenBy { it.id })
        val kept = inList.count { todayMark(it) == HabitMark.DONE }
        val missed = inList.count { todayMark(it) == HabitMark.MISSED }
        val open = inList.filter { todayMark(it) == HabitMark.CLEAR }
        val total = inList.size
        val finished = open.isEmpty()
        val said = spoken(list)
        val foot = when {
            finished -> "$list habits finished · $kept kept, $missed missed"
            open.size > MAX_ROWS -> "${open.size - MAX_ROWS} more after these"
            open.size == 1 -> "Last one for $said"
            else -> "Last ${open.size} for $said"
        }
        return TodayHabitsCard(
            list = list,
            lists = names.map { TodayHabitsList(it, it == list) },
            count = "${kept + missed} of $total",
            countLabel = "${kept + missed} of $total $said habits marked",
            kept = kept, missed = missed, total = total,
            rows = open.take(MAX_ROWS).map { row(it, today) },
            foot = foot,
            finished = finished,
            day = today,
        )
    }

    fun row(h: HabitItem, today: Long): TodayHabitsRow {
        val name = h.title.trim()
        return TodayHabitsRow(
            id = h.id,
            name = name,
            meta = HabitBoardRules.meta(h, today),
            avoid = h.avoid,
            keepLabel = (if (h.avoid) "Kept off: " else "Done: ") + name,
            missLabel = (if (h.avoid) "Slipped: " else "Missed: ") + name,
        )
    }

    /** "night time" for a default list inside a line; his own list's name as he wrote it. */
    fun spoken(list: String): String = if (list in HabitBoardRules.DEFAULT_LISTS) list.lowercase() else list
}
