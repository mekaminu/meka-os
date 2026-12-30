package os.meka.core.domain

import os.meka.core.sync.FieldValue
import os.meka.core.sync.fv

/**
 * Goals with habits, step 5 (Meka 2026-12-29, "plan like daily plan"): the day's plan from his goals, on today's Day
 * list. A card, "From your goals today", suggests the habits his goals ask of today, by list (Morning, All day, Night
 * time), and for each goal with nothing on today's list yet, its next task (the one due soonest). He keeps or drops
 * each row (or Keep all): a kept task moves onto today's list; a kept habit stays on the card with its tick until it is
 * marked; a dropped row goes for today. Nothing is planned until he keeps it. Pure; both apps draw the same rows.
 *
 * His choices live in one synced `context_mode` entity ([ENTITY_ID]) for the day they were made, so the Fold and the
 * Mac show the same card and tomorrow starts fresh.
 */
enum class GoalsTodayKind { HABIT, TASK }

data class GoalsTodayRow(
    /** "h:<habit id>" or "t:<task id>": what Keep and Drop are given. */
    val key: String,
    val kind: GoalsTodayKind,
    val id: String,
    val title: String,
    /** The section it sits under: the habit's list, or [GoalsTodayRules.TASKS_SECTION]. */
    val section: String,
    /** "Get fitter" for a habit; "Get fitter · due Sat 2 Jan" for a task; an Avoid habit says "Keep off · Get fitter". */
    val detail: String,
    val avoid: Boolean = false,
    /** A kept habit: marked done today (kept, or kept off). */
    val done: Boolean = false,
    /** A kept habit: marked missed today (a slip). */
    val missed: Boolean = false,
) {
    /** For a screen reader: "Stretch, Morning, Get fitter". */
    val spoken: String get() = listOf(title, section, detail).joinToString(", ")
}

data class GoalsTodayCard(
    val title: String,
    /** "3 habits and 1 task to plan" while rows wait; "Kept for today: 2 habits" once all are chosen. */
    val line: String,
    /** Rows still to keep or drop, habits by list then tasks; [GoalsTodayRow.section] heads each run. */
    val open: List<GoalsTodayRow>,
    /** Habits he kept for today, with their tick. */
    val kept: List<GoalsTodayRow>,
) {
    val keys: List<String> get() = open.map { it.key }
}

/** What he chose today. */
data class GoalsTodayChoice(val day: Long, val kept: Set<String>, val dropped: Set<String>) {
    val decided: Set<String> get() = kept + dropped
    companion object { val NONE = GoalsTodayChoice(0, emptySet(), emptySet()) }
}

object GoalsTodayFields {
    const val DAY = "goalsTodayDay"
    const val KEPT = "goalsTodayKept"
    const val DROPPED = "goalsTodayDropped"
}

object GoalsTodayRules {
    const val ENTITY_ID = "goals_today"
    const val TITLE = "From your goals today"
    const val KEEP = "Keep"
    const val DROP = "Drop"
    const val KEEP_ALL = "Keep all"
    const val TASKS_SECTION = "Next for each goal"
    const val KEEP_OFF = "Keep off"
    const val DUE = "due "
    const val NO_DAY = "no day yet"

    fun habitKey(id: String) = "h:$id"
    fun taskKey(id: String) = "t:$id"

    /** His choices, for [today] only (an earlier day's are forgotten). */
    fun read(fields: Map<String, FieldValue>?, today: Long): GoalsTodayChoice {
        val day = fields?.get(GoalsTodayFields.DAY)?.longOrNull ?: return GoalsTodayChoice.NONE
        if (day != today) return GoalsTodayChoice.NONE
        return GoalsTodayChoice(day, decode(fields[GoalsTodayFields.KEPT]?.textOrNull), decode(fields[GoalsTodayFields.DROPPED]?.textOrNull))
    }

    fun fields(c: GoalsTodayChoice): Map<String, FieldValue> = mapOf(
        GoalsTodayFields.DAY to c.day.fv(),
        GoalsTodayFields.KEPT to encode(c.kept).fv(),
        GoalsTodayFields.DROPPED to encode(c.dropped).fv(),
    )

    /** [keys] kept (or, [keep] false, dropped) on [today], on top of what he chose already today. */
    fun choose(c: GoalsTodayChoice, today: Long, keys: Collection<String>, keep: Boolean): GoalsTodayChoice {
        val base = if (c.day == today) c else GoalsTodayChoice(today, emptySet(), emptySet())
        val ks = keys.toSet()
        return if (keep) base.copy(day = today, kept = base.kept + ks, dropped = base.dropped - ks)
        else base.copy(day = today, kept = base.kept - ks, dropped = base.dropped + ks)
    }

    private fun encode(keys: Set<String>): String = keys.sorted().joinToString(",")
    private fun decode(s: String?): Set<String> = s?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }?.toSet().orEmpty()

    /**
     * The card for [today], or null when his goals ask nothing of today (or every row is chosen and no kept habit
     * waits). [goals] and [habits] come from the goals view; [tasks] are all tasks; [onTodaysList] the ids of today's
     * Day list rows (open or done). [dayOf] turns a time (ms) into its local day.
     */
    fun card(
        goals: List<GoalItem>,
        habits: List<HabitItem>,
        tasks: List<Task>,
        onTodaysList: Set<String>,
        choice: GoalsTodayChoice,
        today: Long,
        dayOf: (Long) -> Long,
    ): GoalsTodayCard? {
        val open = goals.filter { !it.done }
        val goalTitle = open.associate { it.id to it.title.trim() }
        val c = if (choice.day == today) choice else GoalsTodayChoice.NONE
        fun listOrder(h: HabitItem): Int {
            val name = HabitBoardRules.listName(h)
            return HabitBoardRules.DEFAULT_LISTS.indexOf(name).let { if (it < 0) HabitBoardRules.DEFAULT_LISTS.size else it }
        }
        val dayHabits = habits
            .filter { h -> h.goalId != null && h.goalId in goalTitle && GoalTodayRules.onToday(h) }
            .sortedWith(compareBy<HabitItem> { listOrder(it) }.thenBy { HabitBoardRules.listName(it) }.thenBy { it.avoid }
                .thenBy { it.createdDay }.thenBy { it.title.lowercase() }.thenBy { it.id })
        fun habitRow(h: HabitItem): GoalsTodayRow {
            val last = h.dots.lastOrNull() ?: HabitMark.CLEAR
            val goal = goalTitle[h.goalId].orEmpty()
            return GoalsTodayRow(
                key = habitKey(h.id), kind = GoalsTodayKind.HABIT, id = h.id, title = h.title.trim(),
                section = HabitBoardRules.listName(h),
                detail = if (h.avoid) "$KEEP_OFF · $goal" else goal,
                avoid = h.avoid,
                done = h.doneToday,
                missed = !h.doneToday && last == HabitMark.MISSED,
            )
        }
        val habitRows = dayHabits.map(::habitRow)
        // A habit already marked today needs no plan: it is neither suggested nor waiting.
        val openHabits = habitRows.filter { it.key !in c.decided && !it.done && !it.missed }
        val keptHabits = habitRows.filter { it.key in c.kept }

        val taskRows = open.mapNotNull { g ->
            val mine = tasks.filter { it.goalId == g.id && !it.lifecycle.isTerminal }
            if (mine.isEmpty() || mine.any { it.id in onTodaysList }) return@mapNotNull null
            val next = nextTask(mine, dayOf) ?: return@mapNotNull null
            val d = taskDay(next, dayOf)
            val whenPart = whenPart(d, today)
            Triple(d ?: Long.MAX_VALUE, g, GoalsTodayRow(
                key = taskKey(next.id), kind = GoalsTodayKind.TASK, id = next.id, title = next.title.trim(),
                section = TASKS_SECTION, detail = "${g.title.trim()} · $whenPart",
            ))
        }.sortedWith(compareBy<Triple<Long, GoalItem, GoalsTodayRow>> { it.first }.thenBy { it.third.title.lowercase() })
            .map { it.third }
            .filter { it.key !in c.decided }

        val rows = openHabits + taskRows
        val waitingKept = keptHabits.filter { !it.done && !it.missed }
        if (rows.isEmpty() && waitingKept.isEmpty()) return null
        return GoalsTodayCard(TITLE, line(openHabits.size, taskRows.size, keptHabits.size), rows, keptHabits)
    }

    /** The day a task sits on: its later day, its time's day or its due day; null when it has none. */
    fun taskDay(t: Task, dayOf: (Long) -> Long): Long? = t.deferredToDay ?: t.scheduledAtMs?.let(dayOf) ?: t.dueAtMs?.let(dayOf)

    /** A goal's next task among [mine] (its open tasks): the one due soonest, then the most important, then the oldest. */
    fun nextTask(mine: List<Task>, dayOf: (Long) -> Long): Task? = mine.filter { !it.lifecycle.isTerminal }.minWithOrNull(
        compareBy<Task> { taskDay(it, dayOf) ?: Long.MAX_VALUE }.thenByDescending { it.priority }
            .thenBy { it.createdAtMs }.thenBy { it.id },
    )

    /** "no day yet", "overdue · was Mon 28 Dec", "due tomorrow", "due Sat 2 Jan". */
    fun whenPart(d: Long?, today: Long): String = when {
        d == null -> NO_DAY
        d < today -> "overdue · was ${CivilDate.shortLabel(d)}"
        d == today + 1 -> "${DUE}tomorrow"
        else -> "$DUE${CivilDate.shortLabel(d)}"
    }

    /** "3 habits and 1 task to plan"; "Kept for today: 2 habits" once every row is chosen. */
    fun line(habits: Int, tasks: Int, kept: Int): String {
        fun n(k: Int, word: String) = "$k $word${if (k == 1) "" else "s"}"
        val parts = listOfNotNull(habits.takeIf { it > 0 }?.let { n(it, "habit") }, tasks.takeIf { it > 0 }?.let { n(it, "task") })
        return if (parts.isNotEmpty()) "${parts.joinToString(" and ")} to plan"
        else "Kept for today: ${n(kept, "habit")}"
    }

    /** The bar's line after Keep or Drop: "Kept “Stretch” for today", "Moved “Book physio” to today", "Kept 4 for today". */
    fun chosenLine(rows: List<GoalsTodayRow>, keep: Boolean): String = when {
        rows.isEmpty() -> "Nothing to plan"
        rows.size == 1 && keep && rows[0].kind == GoalsTodayKind.TASK -> "Moved “${rows[0].title}” to today"
        rows.size == 1 && keep -> "Kept “${rows[0].title}” for today"
        rows.size == 1 -> "Dropped “${rows[0].title}” for today"
        keep -> "Kept ${rows.size} for today"
        else -> "Dropped ${rows.size} for today"
    }
}
