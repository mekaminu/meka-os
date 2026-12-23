package os.meka.core.domain

/**
 * Checklists in tasks (Meka, 2026-10-10: "a checklist I can tick off… going shopping with a list, check it off as I
 * shop"). The data is the task's existing steps ([ChecklistItem], synced `checklist_item` entities); these are the
 * plain, non-AI rules the task detail reads on both apps: what one typed or pasted line adds, the order rows show in
 * (still to tick first, then "Ticked"), the line under the label, when to offer completing the task, and the positions
 * a reordered item takes.
 */
data class ChecklistView(
    /** "Checklist", or "Routine steps" for a repeating task (each occurrence brings them back unticked). */
    val label: String,
    /** Still to tick, in the list's order. */
    val toTick: List<ChecklistItem>,
    /** Ticked, in the list's order (under "Ticked"). */
    val ticked: List<ChecklistItem>,
    /** "3 of 7 ticked", "7 items", "All 7 ticked"; null while the list is empty. */
    val line: String?,
    /** Every item ticked and the task still open: offer "Complete the task?". */
    val offerComplete: Boolean,
    /** Something ticked: "Untick all" to reuse the list. */
    val canUntickAll: Boolean,
) {
    val isEmpty: Boolean get() = toTick.isEmpty() && ticked.isEmpty()
    val size: Int get() = toTick.size + ticked.size
}

object ChecklistRules {
    /** At most this many items from one paste. */
    const val MAX_ADD = 30
    const val MAX_TEXT = 200
    const val ADD_HINT = "Add an item… (or paste a list)"
    /**
     * Walk-through 2026-11-22 A17: the task sheet keeps no open box under the list. This row says what it does and
     * opens the field ([ADD_HINT]) in place on a tap; "Break it down" opens it at once.
     */
    const val ADD_ROW = "+ Add an item"
    const val ADD_ROW_LINE = "or paste a list"
    /** Closes the open field, adding what was typed. */
    const val ADD_DONE = "Done"
    const val TICKED_LABEL = "Ticked"
    const val UNTICK_ALL = "Untick all"
    /**
     * Walk-through 2026-12-20 A5 (g17 1): said in the sheet's foot, right over Done, never as a card of its own with a
     * "Complete" button in the scrolling rows: that card sat under the foot's fade, cut by the bottom bar, and its
     * button did what Done beside it does. See [footLine].
     */
    const val COMPLETE_OFFER = "All ticked · complete the task?"
    /** Room between positions when a list is renumbered, so later moves can land between two items. */
    const val GAP = 1024L

    private val bullet = Regex("""^(?:[-*•·]|\[[ xX]?]|\d{1,3}[.)])\s+""")

    /**
     * What one typed or pasted line adds: "eggs, milk\nbread" → [eggs, milk, bread]. New lines, commas and semicolons
     * separate (never "and", so "fish and chips" stays one item); list bullets ("- ", "• ", "1. ", "[ ] ") come off;
     * blanks and repeats within the paste are dropped; at most [MAX_ADD] items, each cut at [MAX_TEXT].
     */
    fun split(text: String): List<String> =
        text.split('\n', ',', ';')
            .map { it.trim().replace(bullet, "").replace(Regex("\\s+"), " ").trim().take(MAX_TEXT).trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
            .take(MAX_ADD)

    /** Positions for [count] new items after [existing]: after the last one and never before [nowMs]. */
    fun positionsAfter(existing: List<ChecklistItem>, count: Int, nowMs: Long): List<Long> {
        val base = maxOf(nowMs, (existing.maxOfOrNull { it.position } ?: Long.MIN_VALUE / 2) + 1)
        return List(count) { base + it }
    }

    fun view(task: Task): ChecklistView {
        val items = task.checklist.sortedBy { it.position }
        val toTick = items.filter { !it.checked }
        val ticked = items.filter { it.checked }
        return ChecklistView(
            label = if (task.isRepeating) "Routine steps" else "Checklist",
            toTick = toTick,
            ticked = ticked,
            line = line(ticked.size, items.size),
            offerComplete = items.isNotEmpty() && toTick.isEmpty() && !task.lifecycle.isTerminal,
            canUntickAll = ticked.isNotEmpty(),
        )
    }

    /**
     * The line the task sheet's foot shows over its Done pill: [COMPLETE_OFFER] while every item is ticked and the task
     * is still open, else null. Done is its one button (both apps), so the offer is never cut by the bar or said twice.
     */
    fun footLine(task: Task): String? = if (view(task).offerComplete) COMPLETE_OFFER else null

    /**
     * A task row's short count, "1/3", beside its time and length (Today, the Calendar's agenda); null without a
     * checklist. Walk-through 2026-12-20 A9 (g17 9): the task sheet's line under the title leaves it out ([inSheet]),
     * because the sheet's Checklist already says "1 of 3 ticked" ([line]).
     */
    fun countTag(task: Task, inSheet: Boolean = false): String? {
        if (inSheet || task.checklist.isEmpty()) return null
        return "${task.checklist.count { it.checked }}/${task.checklist.size}"
    }

    fun line(ticked: Int, total: Int): String? = when {
        total == 0 -> null
        ticked == 0 -> if (total == 1) "1 item" else "$total items"
        ticked == total -> if (total == 1) "Ticked" else "All $total ticked"
        else -> "$ticked of $total ticked"
    }

    fun addedLine(texts: List<String>): String = when (texts.size) {
        0 -> "Nothing to add"
        1 -> "Added “${texts[0]}”"
        else -> "Added ${texts.size} items"
    }

    fun removedLine(text: String): String = "Removed “$text”"

    fun untickedLine(count: Int): String = if (count == 1) "Unticked 1 item" else "Unticked $count items"

    /**
     * Drag to reorder (slice 2): rows are dragged within their own group (still to tick, or Ticked), so [toGroupIndex]
     * counts only that group's rows. Returns the index in the whole list's order (by position) for [reorder]: right
     * after the group's row it lands below, or right before the first one; null when the item isn't there or is alone
     * in its group.
     */
    fun listIndexForGroupMove(items: List<ChecklistItem>, itemId: String, toGroupIndex: Int): Int? {
        val sorted = items.sortedBy { it.position }
        val moved = sorted.firstOrNull { it.id == itemId } ?: return null
        val rest = sorted.filter { it.id != itemId }
        val group = rest.filter { it.checked == moved.checked }
        if (group.isEmpty()) return null
        val to = toGroupIndex.coerceIn(0, group.size)
        return if (to > 0) rest.indexOfFirst { it.id == group[to - 1].id } + 1 else rest.indexOfFirst { it.id == group[0].id }
    }

    /** The row a drag of [dragPx] from [fromIndex] lands on, rows [rowPx] tall, within [0, count). */
    fun dropIndex(fromIndex: Int, dragPx: Float, rowPx: Float, count: Int): Int {
        if (count <= 0 || rowPx <= 0f) return fromIndex
        val steps = kotlin.math.round(dragPx / rowPx).toInt()
        return (fromIndex + steps).coerceIn(0, count - 1)
    }

    /**
     * Moving [itemId] to [toIndex] in [items] (the list's order): the positions to write. Only the moved item changes
     * when there is room between its new neighbours; otherwise the whole list is renumbered [GAP] apart (keeping its
     * first position), so the order is the same on every device once synced. Empty when nothing moves.
     */
    fun reorder(items: List<ChecklistItem>, itemId: String, toIndex: Int): Map<String, Long> {
        val sorted = items.sortedBy { it.position }
        val from = sorted.indexOfFirst { it.id == itemId }
        if (from < 0) return emptyMap()
        val to = toIndex.coerceIn(0, sorted.size - 1)
        if (to == from) return emptyMap()
        val moved = sorted[from]
        val rest = sorted.filterIndexed { i, _ -> i != from }
        val before = rest.getOrNull(to - 1)
        val after = rest.getOrNull(to)
        val pos: Long? = when {
            before == null && after != null -> after.position - GAP
            after == null && before != null -> before.position + GAP
            before != null && after != null && after.position - before.position >= 2 ->
                before.position + (after.position - before.position) / 2
            else -> null
        }
        if (pos != null) return mapOf(moved.id to pos)
        val order = rest.toMutableList().apply { add(to, moved) }
        val start = sorted.first().position
        return order.mapIndexedNotNull { i, item ->
            val p = start + i * GAP
            if (p != item.position) item.id to p else null
        }.toMap()
    }
}
