package os.meka.core.domain

/** One row of Top priorities: its place (1, 2, 3…), the task, and the goal it counts towards, if any. */
data class TopPriorityRow(
    val number: Int,
    val id: String,
    val title: String,
    /** The linked goal's id, or null. */
    val goalId: String?,
    /** "Towards Get fitter", or null when it isn't linked to a goal. */
    val goalLine: String?,
    /** Among the first [TopPriorityRules.ON_TODAY], so it shows on Today. */
    val onToday: Boolean,
    /** Coloured tags, slice 4: the tag he put on the task, as its pill; null for none. */
    val tag: TagPill? = null,
)

/** Top priorities on Goals: the rows in his order, the line under the label, and whether anything waits to be added. */
data class TopPrioritiesView(
    val rows: List<TopPriorityRow>,
    val line: String,
    val canAdd: Boolean,
) {
    val isEmpty: Boolean get() = rows.isEmpty()

    companion object {
        val EMPTY = TopPrioritiesView(emptyList(), TopPriorityRules.EMPTY_LINE, false)
    }
}

/**
 * Goals with habits, step 6 (Meka 2026-12-29): **Top priorities**, non-AI and pure. His loose tasks (open, with no time
 * and no later day, not parked on the Board or put away for Someday) can be put in order on Goals; he drags to reorder,
 * and each may be linked to a goal. The first [ON_TODAY] lead Today's Anytime list in that order (so the first is Up
 * next when nothing is planned at a time) and wear their number there.
 *
 * - The order is [TaskFields.TOP_RANK] (Lww, [RANK_STEP] apart); a task leaves the list when it is done, given a time
 *   or a later day, or taken off (its rank cleared).
 * - [reorder] returns only the ranks that change: one when there is room between its new neighbours, else the whole
 *   list renumbered.
 */
object TopPriorityRules {
    const val LABEL = "Top priorities"
    /** How many lead Today. */
    const val ON_TODAY = 3
    const val RANK_STEP = 1_000L
    const val MAX = 12
    const val ADD_ROW = "+ Add a priority"
    const val ADD_TITLE = "Add to Top priorities"
    const val ADD_EMPTY = "No loose tasks to add. Tasks with no time or day show here."
    const val EMPTY_LINE = "Put your loose tasks in order; the first three lead Today."
    const val TAKE_OFF = "Take off the list"
    const val MOVE_UP = "Move up"
    const val MOVE_DOWN = "Move down"
    const val LINK_GOAL = "Towards a goal"
    const val NO_GOAL = "No goal"
    const val CLOSE = "Close"
    const val UNDO = "Undo"
    /** "+ Add a priority" on Goals, opening the pick from his loose tasks. */
    val addRow = GoalAddRow(ADD_ROW, "Pick from your tasks with no time or day")
    /** What a row says to a screen reader: "1, Email Sam, towards Clear the garage, leads Today". */
    fun spoken(r: TopPriorityRow): String = listOfNotNull(
        "${r.number}", r.title, r.tag?.let { "${it.name} tag" }, r.goalLine?.replaceFirstChar { it.lowercase() },
        if (r.onToday) "leads Today" else null,
    ).joinToString(", ")

    /** Open (not done, not Someday), with no time and no day after [today], not parked on the Board. */
    fun isLoose(t: Task, today: Long, dayOf: (Long) -> Long): Boolean =
        (t.lifecycle == Lifecycle.ACTIVE || t.lifecycle == Lifecycle.INBOX) &&
            t.scheduledAtMs == null && !WeekBoardRules.parked(t) && !t.waitsForItsDay(today) &&
            (t.dueAtMs == null || dayOf(t.dueAtMs) <= today)

    /** The list in his order: loose tasks with a rank, smallest first (then as added, so ties read the same on both apps). */
    fun list(tasks: List<Task>, today: Long, dayOf: (Long) -> Long): List<Task> =
        tasks.filter { it.topRank != null && isLoose(it, today, dayOf) }
            .sortedWith(compareBy<Task> { it.topRank }.thenBy { it.createdAtMs }.thenBy { it.id })

    /** The ids of the first [ON_TODAY], in order. */
    fun onToday(tasks: List<Task>, today: Long, dayOf: (Long) -> Long): List<String> =
        list(tasks, today, dayOf).take(ON_TODAY).map { it.id }

    /** Loose tasks not yet in the list, newest first, for "+ Add a priority". */
    fun candidates(tasks: List<Task>, today: Long, dayOf: (Long) -> Long): List<Task> =
        tasks.filter { it.topRank == null && isLoose(it, today, dayOf) }
            .sortedWith(compareByDescending<Task> { it.createdAtMs }.thenBy { it.id })

    fun view(
        tasks: List<Task>, goalTitles: Map<String, String>, today: Long,
        tags: List<TaskTag> = emptyList(), dayOf: (Long) -> Long,
    ): TopPrioritiesView {
        val l = list(tasks, today, dayOf)
        val rows = l.mapIndexed { i, t ->
            val goal = t.goalId?.let { goalTitles[it] }
            TopPriorityRow(i + 1, t.id, t.title, t.goalId?.takeIf { goal != null }, goal?.let { "Towards $it" }, i < ON_TODAY, TaskTagRules.pill(t, tags))
        }
        val canAdd = l.size < MAX && candidates(tasks, today, dayOf).isNotEmpty()
        return TopPrioritiesView(rows, line(rows.size), canAdd)
    }

    /** "The first three lead Today" under the label; with one or two, "Leads Today" / "Both lead Today". */
    fun line(count: Int): String = when (count) {
        0 -> EMPTY_LINE
        1 -> "1 priority · it leads Today"
        2 -> "2 priorities · both lead Today"
        3 -> "3 priorities · all three lead Today"
        else -> "$count priorities · the first three lead Today"
    }

    /** "Top 1" on a Today row among the first three; null otherwise. */
    fun todayTag(id: String, onToday: List<String>): String? = onToday.indexOf(id).takeIf { it >= 0 }?.let { "Top ${it + 1}" }

    /** The rank for a task added at the end of [list]. */
    fun rankForEnd(list: List<Task>): Long = (list.mapNotNull { it.topRank }.maxOrNull() ?: 0L) + RANK_STEP

    /** Where a drag of [rowHeight] rows from [from] by [dy] lands, within [size] rows. */
    fun dropIndex(from: Int, dy: Float, rowHeight: Float, size: Int): Int {
        if (size <= 0 || rowHeight <= 0f) return from
        val steps = kotlin.math.round(dy / rowHeight).toInt()
        return (from + steps).coerceIn(0, size - 1)
    }

    /** New ranks after moving [id] to [toIndex] in [list] (his order); empty when nothing moves. */
    fun reorder(list: List<Task>, id: String, toIndex: Int): Map<String, Long> {
        val from = list.indexOfFirst { it.id == id }
        if (from < 0) return emptyMap()
        val to = toIndex.coerceIn(0, list.size - 1)
        if (to == from) return emptyMap()
        val moved = list[from]
        val rest = list.filterIndexed { i, _ -> i != from }
        val before = rest.getOrNull(to - 1)?.topRank
        val after = rest.getOrNull(to)?.topRank
        val pos: Long? = when {
            before == null && after != null -> after - RANK_STEP
            after == null && before != null -> before + RANK_STEP
            before != null && after != null && after - before >= 2 -> before + (after - before) / 2
            else -> null
        }
        if (pos != null) return mapOf(moved.id to pos)
        val order = rest.toMutableList().apply { add(to, moved) }
        return order.mapIndexedNotNull { i, t ->
            val r = (i + 1) * RANK_STEP
            if (t.topRank == r) null else t.id to r
        }.toMap()
    }

    /** "Moved Call the plumber to 1"; "Added Call the plumber"; "Took Call the plumber off". */
    fun movedLine(title: String, number: Int) = "Moved $title to $number"
    fun addedLine(title: String) = "Added $title to Top priorities"
    fun removedLine(title: String) = "Took $title off Top priorities"
}
