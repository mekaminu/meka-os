package os.meka.core.domain

/**
 * Goals with habits, step 4 (Meka 2026-12-29): a goal's page shows what it asks of today. Under an open goal: its
 * habits, each with today's mark (kept, missed, not yet) and the week's dots; its open tasks, today's first; and one
 * line, "Today for this goal: 3 habits · 1 task". "+ Habit towards this" adds a habit to the goal in one go
 * ([GoalTodayRules.towardsSheet], [os.meka.core.facade] `addHabitTowards`). Pure; both apps draw the same rows.
 */
data class GoalTodayHabit(
    val id: String,
    val title: String,
    val avoid: Boolean,
    /** Its list: Morning, All day, Night time or his own. */
    val list: String,
    /** Today's mark: done (kept off, for Avoid), missed (a slip) or not marked yet. */
    val today: HabitMark,
    /** It is asked of today: a daily habit, or an N-a-week one that is due or behind (or ticked today). */
    val onToday: Boolean,
    /** The seven days ending today, oldest first (the Habits screen's and Goals' dots). */
    val dots: List<HabitMark>,
    /** "Kept today", "Kept off today", "Missed today", "Slipped today", "Not yet today", "0/1 this week". */
    val markLine: String,
    /** For a screen reader: "Stretch, Kept today, Done 3 of the last 7 days". */
    val spoken: String,
)

data class GoalTodayTask(
    val id: String,
    val title: String,
    /** "Today", "Sat 14 Nov", "overdue · was Mon 9 Nov", "No day yet". */
    val whenLine: String,
    /** On Today's list now. */
    val onToday: Boolean,
    /** Coloured tags, slice 4: the tag he put on the task, as its pill; null for none. */
    val tag: TagPill? = null,
)

data class GoalToday(
    val goalId: String,
    /** "Today for this goal: 3 habits · 1 task"; "Nothing for this goal today" when it asks nothing of today. */
    val line: String,
    val habits: List<GoalTodayHabit>,
    val tasks: List<GoalTodayTask>,
    /** "+ 2 more tasks" when [GoalTodayRules.TASKS_SHOWN] leaves some out; null otherwise. */
    val moreTasks: String? = null,
) {
    val habitsToday: Int get() = habits.count { it.onToday }
    val tasksToday: Int get() = tasks.count { it.onToday }

    companion object {
        fun empty(goalId: String) = GoalToday(goalId, GoalTodayRules.NOTHING_TODAY, emptyList(), emptyList())
    }
}

object GoalTodayRules {
    const val NOTHING_TODAY = "Nothing for this goal today"
    const val HABITS_LABEL = "Habits"
    const val TASKS_LABEL = "Open tasks"
    const val ADD_HABIT = "+ Habit towards this"
    /** The most open tasks listed under a goal; the rest are counted. */
    const val TASKS_SHOWN = 5
    const val NO_DAY = "No day yet"

    /** The sheet's choices (the same chip rows as + New habit's). */
    const val KIND = "Do or keep off"
    const val DO = "Do"
    const val AVOID = "Avoid"
    const val LIST = "Which list"
    val LISTS: List<String> = HabitBoardRules.DEFAULT_LISTS
    const val DEFAULT_LIST = HabitBoardRules.ALL_DAY

    val addHabitRow = GoalAddRow(ADD_HABIT, "Something to do, or keep off, for this goal")

    /** The "+ Habit towards this" sheet: New habit's shape, naming the goal it counts towards. */
    fun towardsSheet(goalTitle: String): GoalAddSheet = GoalAddSheet(
        title = "Habit towards ${goalTitle.trim().ifEmpty { "this goal" }}",
        hint = "Stretch for ten minutes",
        spokenHint = "The habit's name",
        note = "It counts towards this goal and sits in Habits and Today on its days. Change how often or its list from the habit at any time.",
        addLabel = GoalAddRules.ADD,
    )

    /** A habit is asked of today (the same test as Today's habits tile, [DayTileRules.habitsToday]). */
    fun onToday(h: HabitItem): Boolean = h.doneToday || h.pace == HabitPace.DUE || h.pace == HabitPace.BEHIND

    fun markLine(h: HabitItem, mark: HabitMark, onToday: Boolean): String = when (mark) {
        HabitMark.DONE -> if (h.avoid) "Kept off today" else "Kept today"
        HabitMark.MISSED -> if (h.avoid) "Slipped today" else "Missed today"
        HabitMark.CLEAR -> when {
            onToday -> "Not yet today"
            h.weekly -> "${h.slotsFilled}/${h.weekTarget} this week"
            else -> "Not today"
        }
    }

    /**
     * [goalId]'s day: its running [habits] (from the goals view), its open tasks among [tasks] ([todayTaskIds] are
     * the ones on Today's list now), on [today]. [dayOf] turns a time (ms) into its local day.
     */
    fun view(
        goalId: String,
        habits: List<HabitItem>,
        tasks: List<Task>,
        todayTaskIds: Set<String>,
        today: Long,
        tags: List<TaskTag> = emptyList(),
        dayOf: (Long) -> Long,
    ): GoalToday {
        val listOrder = { h: HabitItem ->
            val name = HabitBoardRules.listName(h)
            HabitBoardRules.DEFAULT_LISTS.indexOf(name).let { if (it < 0) HabitBoardRules.DEFAULT_LISTS.size else it }
        }
        val hs = habits.filter { it.goalId == goalId }
            .sortedWith(compareBy<HabitItem> { listOrder(it) }.thenBy { it.avoid }.thenBy { it.createdDay }.thenBy { it.title.lowercase() }.thenBy { it.id })
            .map { h ->
                // A tick still on its way shows as today's mark (taps feel instant: the view's doneToday leads).
                val last = h.dots.lastOrNull() ?: HabitMark.CLEAR
                val mark = when {
                    h.doneToday -> HabitMark.DONE
                    last == HabitMark.DONE -> HabitMark.CLEAR
                    else -> last
                }
                val on = onToday(h)
                val line = markLine(h, mark, on)
                GoalTodayHabit(
                    id = h.id, title = h.title, avoid = h.avoid, list = HabitBoardRules.listName(h), today = mark,
                    onToday = on, dots = h.dots, markLine = line, spoken = "${h.title}, $line, ${h.dotsLabel}",
                )
            }
        fun dayOfTask(t: Task): Long? = t.deferredToDay ?: t.scheduledAtMs?.let(dayOf) ?: t.dueAtMs?.let(dayOf)
        val open = tasks.filter { it.goalId == goalId && !it.lifecycle.isTerminal }
            .sortedWith(
                compareBy<Task> { if (it.id in todayTaskIds) 0 else 1 }
                    .thenBy { dayOfTask(it) ?: Long.MAX_VALUE }
                    .thenByDescending { it.priority }
                    .thenBy { it.createdAtMs }.thenBy { it.id },
            )
            .map { t ->
                val on = t.id in todayTaskIds
                val d = dayOfTask(t)
                val whenLine = when {
                    on -> "Today"
                    d == null -> NO_DAY
                    d < today -> "overdue · was ${CivilDate.shortLabel(d)}"
                    d == today -> "Today"
                    d == today + 1 -> "Tomorrow"
                    else -> CivilDate.shortLabel(d)
                }
                GoalTodayTask(t.id, t.title.trim(), whenLine, on, TaskTagRules.pill(t, tags))
            }
        val shown = open.take(TASKS_SHOWN)
        val more = (open.size - shown.size).takeIf { it > 0 }?.let { "+ $it more ${if (it == 1) "task" else "tasks"}" }
        return GoalToday(goalId, line(hs.count { it.onToday }, open.count { it.onToday }), hs, shown, more)
    }

    /** "Today for this goal: 3 habits · 1 task"; [NOTHING_TODAY] for none of either. */
    fun line(habits: Int, tasks: Int): String {
        val parts = listOfNotNull(
            habits.takeIf { it > 0 }?.let { "$it ${if (it == 1) "habit" else "habits"}" },
            tasks.takeIf { it > 0 }?.let { "$it ${if (it == 1) "task" else "tasks"}" },
        )
        return if (parts.isEmpty()) NOTHING_TODAY else "Today for this goal: ${parts.joinToString(" · ")}"
    }
}
