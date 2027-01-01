package os.meka.core.domain

/**
 * One line typed (or pasted) into the Day list's add bar, read by [DayListRules.parse]: the title without the bits
 * Navilife understood, how long it takes ("30m", "1h", "1h30", "45 min"), a start time ("9:00", "14:30") and an area
 * ("#work", "#family", "#house", "#money", "#side"). Anything not understood stays in the title.
 */
data class DayListEntry(
    val title: String,
    val minutes: Int?,
    val startMinute: Int?,
    val area: BoardArea?,
    /** Coloured tags: the tag "#office" or "tag office" named, when one of his tags matched (then [area] is null). */
    val tagId: String? = null,
)

/** One row of the Day list: tick · time · title · area dot and name · length chip. */
data class DayListRow(
    val id: String,
    val title: String,
    /** "09:00": its own time, or (Times on) where it falls if the day runs in order; null with Times off and no time. */
    val time: String?,
    /** True when [time] is the task's own planned time; false for a projected start (drawn quieter). */
    val timeIsSet: Boolean,
    val area: BoardArea?,
    /** "Work"; null with no area. */
    val areaLabel: String?,
    /** "30m": its estimate, else Navilife's guess; null when neither. */
    val length: String?,
    /** True when [length] is a guess, not his estimate (drawn quieter). */
    val lengthGuessed: Boolean,
    val done: Boolean,
    val card: BoardCard,
    /**
     * Found and fixing week 6, A14 (g4a 7): what keeps the list from running straight on to this row, drawn as a quiet
     * line above it: "Dinner with Grandma Rose 20:00–21:30" when the tasks jump from 19:45 to 21:30 round the dinner.
     * Null when the row follows on (a gap under [DayListRules.GAP_MIN]) or nothing busy explains the gap.
     */
    val breakBefore: String? = null,
    /**
     * Found and fixing week 9, A2 (g07 5): today, with Times on, a task whose own time has already gone (the 12:00
     * window cleaner at 19:10) still shows "12:00" but takes its slot in the plan from now, so the call after it landed
     * at 19:45 with nothing saying what filled 19:15–19:45. This says where it runs now, in one quiet line under the
     * title (week 10: "Was 12:00 · time passed", [late], with the row's time showing the slot, [slot]). [lateAt] is that slot's start ("19:15"); null otherwise.
     */
    val lateAt: String? = null,
    /**
     * Coloured tags, slice 3 (Meka 2027-01-01 10:46): the tag he put on the task ("● Office"), drawn in place of the
     * area dot; null for none (then a guessed area, if any, still shows as before).
     */
    val tag: TagPill? = null,
) {
    /**
     * "Was 12:00 · time passed" while [lateAt] is set; null otherwise. Found and fixing week 10, A4 (g08 4): the row
     * read "12:00" under "Earlier: … · Swimming lesson 18:30–19:15", so the line over the first row seemed to sit over
     * a midday task; the row now shows where it runs ([slot], "19:15") and its gone time on this quiet line.
     */
    val late: String?
        get() = lateAt?.let { "$LATE_WAS$time$LATE_PASSED" }

    /** The time drawn in the row's time column: where it runs in the plan ([lateAt]) for a time already gone, else [time]. */
    val slot: String?
        get() = lateAt ?: time

    /** True when [slot] is the task's own planned time (drawn in the stronger grey); a gone time's slot is a projection. */
    val slotIsSet: Boolean
        get() = timeIsSet && lateAt == null

    /** Where the row runs in the plan: "about 19:15" for a time already gone ([lateAt]), else [lineTime]. */
    val planTime: String?
        get() = lateAt?.let { "$ABOUT$it" } ?: lineTime

    /**
     * Found and fixing week 7, A1 (g4a 6): the time on its own line (the open Fold's narrow columns, the Mac's): its own
     * time as is, a projected start as "about 16:50", so an untimed task the Calendar calls "Any time" isn't read as
     * booked at 16:50. Null when [time] is.
     */
    val lineTime: String?
        get() = time?.let { if (timeIsSet) it else "$ABOUT$it" }

    /** Screen readers: "Book MOT, 09:00, 30 minutes, Work, done"; a projected start is "about 16:50". */
    val spoken: String
        get() = listOfNotNull(title, planTime, late, length?.let { "$it long" }, tag?.let { "${it.name} tag" } ?: areaLabel, if (done) "done" else null).joinToString(", ")

    companion object {
        /** What a projected start is prefixed with on its own line and to a screen reader. */
        const val ABOUT = "about "

        /** [late]'s words before the gone time, and after it. */
        const val LATE_WAS = "Was "
        const val LATE_PASSED = " · time passed"
    }
}

/** The Day list for one day (the approved `docs/design/day-list/Main.dc.html`). */
data class DayListView(
    val epochDay: Long,
    /** "Sunday 8 November" */
    val title: String,
    val isToday: Boolean,
    /** "2h 30m" planned in all (open and done); "Nothing yet" with no tasks. */
    val total: String,
    /** "2 of 5 done" */
    val doneLine: String,
    /** "ends about 11:15" (open tasks run from now on today, from 9:00 on another day); null when all are done. */
    val endsLine: String?,
    /** 0..1: the done share of the day's planned minutes. */
    val progress: Float,
    val rows: List<DayListRow>,
    val timesOn: Boolean,
    /**
     * Where Fit times starts for this list ([DayListRules.fitFrom]), read from the same clock as the rows' times, so the
     * chip says the first time the list shows (walk-through 2026-11-15 A18: the rows ran from 19:10 while the chip,
     * reading the wall clock on its own, offered "Fit times from 19:30").
     */
    val fitFrom: Int = DayListRules.DAY_START,
    /** The day's busy stretches the times step round ([BoardDay.busy]): events, work and the commute. */
    val busy: List<DayBusy> = emptyList(),
    /** Where the day's open tasks run from before the busy stretches push it on (now on today, else 09:00). */
    val fitBase: Int = fitFrom,
    /**
     * Found and fixing week 9, A4 (g07 3): the day's calendar events the rows don't already name, in one quiet line
     * under the day's title ([DayListRules.calendarLine]): "On the calendar: Book fair week all day · Parents' evening
     * 18:00–19:00". Null when there are none or every one is named over a row.
     */
    val calendarLine: String? = null,
    /**
     * Found and fixing week 10, A4 (g08 3): the open Fold's narrow columns (and the Mac's spread) put the day's all-day
     * events at the column's top, "All day: Book fair week", where a "↓ 1 more" can't hide them; the timed ones the rows
     * don't name stay under the rows as [calendarFoot]. Null when there are none.
     */
    val calendarTop: String? = null,
    /** The timed half of [calendarLine] for the narrow columns' foot: "On the calendar: Dinner with Grandma Rose 20:00–21:30". */
    val calendarFoot: String? = null,
) {
    val isEmpty: Boolean get() = rows.isEmpty()

    /**
     * Coloured tags, slice 3: the list with only the rows showing [tagId] (the filter row's lit tag); the whole list for
     * null ("All"). The day's title, total and progress stay the whole day's.
     */
    fun tagged(tagId: String?): DayListView = if (tagId == null) this else copy(rows = rows.filter { it.tag?.tagId == tagId })

    val openIds: List<String> get() = rows.filter { !it.done }.map { it.id }
}

/**
 * A stretch of a day the Day list's times step round (the walk-through 2026-11-22, A3: Fit times put 19:10 tasks on
 * top of the 18:30–19:15 swimming lesson, and Friday's "Fit times from 09:00" started inside work):
 * [startMinute]–[endMinute] past local midnight. [work] marks his working hours, which a Work task may still use;
 * timed events and the commute block every task.
 */
data class DayBusy(val startMinute: Int, val endMinute: Int, val work: Boolean = false, val title: String? = null) {
    fun blocks(area: BoardArea?): Boolean = !(work && area == BoardArea.WORK)

    /** "Dinner with Grandma Rose 20:00–21:30"; null with no title. */
    val label: String?
        get() = title?.let { "$it ${TaskWhenRules.timeLabel(startMinute)}–${TaskWhenRules.timeLabel(endMinute.coerceAtMost(24 * 60 - 1))}" }
}

/** What the add bar did: the tasks made and the one line said under it ("Added 3 tasks · 1h 15m"). */
data class DayListAdded(val ids: List<String>, val line: String)

/** What Fit times did: the line ("Fitted 4 tasks from 09:00 · ends about 11:15") and what Undo puts back. */
data class DayListFit(val line: String, val before: List<Pair<String, Int?>>, val day: Long)

/**
 * The Day list (Meka approved 2026-11-08 22:04): one screen per day where a long list of tasks goes in fast. Non-AI and
 * pure, the same on the Fold and the Mac; the tasks are the Week board's own (nothing new to sync).
 *
 * - **Rapid add**: Enter adds the line and clears the bar for the next; "30m"/"1h", "9:00" and "#work" are read out of
 *   the text ([parse]); anything else stays in the title.
 * - **Paste a list**: one task per line, bullets, numbers and "[ ]" boxes stripped ([pasted]).
 * - **Fit times from 9:00**: the open tasks get start times one after another in the list's order ([fit]); a task
 *   without a length counts [DEFAULT_MINUTES].
 */
object DayListRules {
    const val DEFAULT_MINUTES = 30
    const val DAY_START = 9 * 60
    /** A jump between rows shorter than this reads as the list running on, so no line explains it. */
    const val GAP_MIN = 15
    const val WORK = "Work"
    const val TO_WORK = "Journey to work"
    const val HOME = "Journey home"
    const val MAX_PASTE = 50
    const val HINT = "Type one after another · “30m”, “9:00”, “#work” work in the text · paste a list for many at once"
    const val PLACEHOLDER = "New task"
    const val PASTE = "Paste a list"
    /**
     * Walk-through 2026-11-15 A11: a column of the open Fold's spread (~270 dp) had no room for "Say them · Paste a
     * list · Fit times from 19:30", so the last chip slid off as "F". There the chips read [SAY_SHORT], [PASTE_SHORT]
     * and [FIT_SHORT] (a screen reader still hears the whole names) and all three sit whole on one line.
     */
    const val SAY_SHORT = "Say"
    const val PASTE_SHORT = "Paste"
    const val FIT_SHORT = "Fit times"
    /**
     * An empty day's one line. Walk-through 2026-11-22 A15 (g4a 11): it read "Nothing planned yet. Type a task and press
     * Enter, then the next." right over the add bar's own "Add · Enter for next" / "Add to Saturday · Enter for the
     * next", so the instruction was said twice; the add bar says how, this line only says the day is clear.
     */
    const val EMPTY = "Nothing planned yet."
    /** The way in beside Today's "Anytime today" heading, and under Today when nothing is unplanned (both apps). */
    const val LINK = "Day list ›"
    const val EMPTY_LINK = "Plan today’s tasks · Day list ›"
    const val TYPE_FIRST = "Type a task first"
    /**
     * The Day list's way in from the app icon (slice 2, `Today.dc.html`: "hold the app icon → Add tasks"): the Fold's
     * launcher shortcut and the Mac's Dock menu open today's Day list with the add bar ready for the first task.
     */
    const val SHORTCUT = "Add tasks"
    const val SHORTCUT_LONG = "Add tasks for today"
    const val SHORTCUT_ID = "add_tasks"
    const val COPY_FIRST = "Copy a list first, one task per line"

    private val LENGTH = Regex("""(?i)(?<![A-Za-z0-9_:])(\d{1,2}(?:\.5)?)\s*h(?:rs?|ours?)?\s*(\d{1,2})?\s*(?:m(?:ins?)?)?(?![A-Za-z0-9_:])|(?<![A-Za-z0-9_:])(\d{1,3})\s*m(?:ins?|inutes?)?(?![A-Za-z0-9_:])""")
    private val TIME = Regex("""(?<![A-Za-z0-9_:])([01]?\d|2[0-3])[.:]([0-5]\d)(?![A-Za-z0-9_:])""")
    private val TAG = Regex("""(?<!\S)#([A-Za-z][A-Za-z-]*)""")
    private val BULLET = Regex("""^\s*(?:[-*•–·]|\d{1,3}[.)]|\[\s?[xX]?\s?])\s*""")
    private val SPACE = Regex("""\s+""")

    /** "#work" and friends, by the start of the word (so "#fam", "#side", "#home" work too). */
    fun areaOf(tag: String): BoardArea? {
        val t = tag.lowercase().replace("-", "")
        return when {
            t.startsWith("work") || t == "job" || t == "office" -> BoardArea.WORK
            t.startsWith("fam") || t == "kids" || t == "family" -> BoardArea.FAMILY
            t.startsWith("side") || t == "hustle" || t == "biz" -> BoardArea.SIDE_HUSTLE
            t.startsWith("money") || t == "bills" || t == "finance" -> BoardArea.MONEY
            t.startsWith("house") || t == "home" -> BoardArea.HOUSE
            else -> null
        }
    }

    /** Reads one typed line; null when nothing is left to be a title. */
    fun parse(text: String, tags: List<TaskTag> = emptyList()): DayListEntry? {
        val tagged = TaskTagRules.extract(text.replace(SPACE, " ").trim(), tags)
        var s = " " + tagged.text + " "
        var minutes: Int? = null
        LENGTH.find(s)?.let { m ->
            val mins = if (m.groupValues[3].isNotEmpty()) m.groupValues[3].toInt()
            else ((m.groupValues[1].toDouble() * 60).toInt() + (m.groupValues[2].toIntOrNull() ?: 0))
            if (mins in 1..TaskEstimateRules.MAX_MIN) {
                minutes = mins
                s = s.removeRange(m.range).let { " $it " }
            }
        }
        var start: Int? = null
        TIME.find(s)?.let { m ->
            start = m.groupValues[1].toInt() * 60 + m.groupValues[2].toInt()
            s = s.removeRange(m.range)
        }
        var area: BoardArea? = null
        for (m in TAG.findAll(s).toList().reversed()) {
            val a = areaOf(m.groupValues[1]) ?: continue
            if (area == null && tagged.tagId == null) area = a
            s = s.removeRange(m.range)
        }
        val title = s.replace(SPACE, " ").trim().trim(',', ';', '·', '-').trim()
        if (title.isEmpty()) return null
        return DayListEntry(title.take(QuickCapture.MAX_TITLE), minutes, start, area, tagged.tagId)
    }

    /** Paste a list: one entry per non-empty line (at most [MAX_PASTE]), bullets and numbering stripped. */
    fun pasted(text: String, tags: List<TaskTag> = emptyList()): List<DayListEntry> =
        text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
            .map { it.replace(BULLET, "") }
            .mapNotNull { parse(it, tags) }
            .take(MAX_PASTE)

    /** True when the field holds more than one line (the add bar then offers "Add N tasks"). */
    fun isList(text: String): Boolean = pasted(text).size > 1

    /** "Added “Book MOT” · 30m" · "Added 3 tasks · 1h 15m". */
    fun addedLine(entries: List<DayListEntry>): String {
        val mins = entries.sumOf { it.minutes ?: 0 }
        val head = if (entries.size == 1) "Added “${entries[0].title}”" else "Added ${entries.size} tasks"
        return if (mins > 0) "$head · ${TaskEstimateRules.label(mins)}" else head
    }

    /**
     * Found and fixing week 8, A2 (g4a 1): what the add did to the rows already there. "Complete feedbacks" went from
     * 21:30 to 19:30 and "Call the school" from 22:00 to 21:30 after an add, with no word. The open rows in both [before]
     * and [after] (other than the [added] ones) whose time on the list changed, as (title, the time it now reads).
     */
    fun moved(before: DayListView?, after: DayListView?, added: Collection<String>): List<Pair<String, String>> {
        if (before == null || after == null) return emptyList()
        val was = before.rows.filter { !it.done }.associate { it.id to it.time }
        return after.rows.filter { !it.done && it.id !in added && it.id in was && was[it.id] != it.time }
            .mapNotNull { r -> r.lineTime?.let { r.title to it } }
    }

    /**
     * The add bar's line with what moved ([moved]): "Added “Pay the nursery” · 15 min · “Complete feedbacks” now about
     * 19:30" for one, "… · 2 others moved" for more, so a row never changes place unsaid.
     */
    fun addedLine(entries: List<DayListEntry>, moved: List<Pair<String, String>>): String = addedLine(entries) + when (moved.size) {
        0 -> ""
        1 -> " · “${moved[0].first}” now ${moved[0].second}"
        else -> " · ${moved.size} others moved"
    }

    /**
     * Found and fixing week 9, A2 (g07 5): the undo bar after a reorder in the Day list. With Times on, Move down on
     * "Complete feedbacks" said "Moved “Complete feedbacks” down" while the row the eye saw move was "Call the school",
     * up to 19:45, and "Complete feedbacks" kept its 21:30. The line now says whose time changed: the moved task's own
     * new time ("Moved “Book MOT” to about 19:30", with one other "· “Gym” now about 20:00"), or, when only another row's
     * time changed, that row ("“Call the school” now about 19:45, before “Complete feedbacks”"). With nothing on the
     * clock changed (Times off, or timed rows that hold), it stays "Moved “Book MOT” up" / "down".
     */
    fun reorderedLine(taskId: String, title: String, movedUp: Boolean, before: DayListView?, after: DayListView?): String {
        val t = TaskTitleRules.display(title)
        val plain = "Moved “$t” ${if (movedUp) "up" else "down"}"
        if (before == null || after == null || !after.timesOn) return plain
        // A time already gone keeps showing it but runs at [DayListRow.lateAt]: its slot moving counts as a change.
        val was = before.rows.filter { !it.done }.associate { it.id to it.planTime }
        val changed = after.rows.filter { !it.done && it.id in was && was[it.id] != it.planTime && it.planTime != null }
        val self = changed.firstOrNull { it.id == taskId }
        val others = changed.filter { it.id != taskId }
        fun now(r: DayListRow) = "“${r.title}” now ${r.planTime}"
        return when {
            self != null -> "Moved “$t” to ${self.planTime}" + when (others.size) {
                0 -> ""
                1 -> " · ${now(others[0])}"
                else -> " · ${others.size} others moved"
            }
            others.size == 1 -> "${now(others[0])}, ${if (movedUp) "after" else "before"} “$t”"
            others.size > 1 -> "$plain · ${others.size} others moved"
            else -> plain
        }
    }

    private fun minuteOf(time: String?): Int? = time?.let { TIME.matchEntire(it) }?.let { it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt() }

    /**
     * A task's minutes in the plan (Fit times, "ends about", the gold bar's share): its estimate, else the suggested
     * length, else [DEFAULT_MINUTES] (a slot has to be some length).
     */
    fun minutesOf(card: BoardCard): Int = card.task.estimateMinutes ?: card.suggestedMinutes ?: DEFAULT_MINUTES

    /**
     * The length a row shows (its estimate, else Navilife's faint guess), or null when it shows none. Week 7 A4 (g4a 1):
     * the day's total counted a row with no length as a hidden [DEFAULT_MINUTES], so Wednesday read "1 h 30" over 1 h of
     * lengths on screen, and adding a 15 min task left it at "1 h 30" (the new task's word gave the hidden row a 15 min
     * guess in place of the 30). Totals now add only what the rows show, as Today's head does.
     */
    fun shownMinutesOf(card: BoardCard): Int? = card.task.estimateMinutes ?: card.suggestedMinutes

    /** The total's words when the day has tasks but none shows a length (the done line already counts them). */
    const val NO_LENGTHS = "No lengths yet"

    private fun lengthOf(card: BoardCard): Int = minutesOf(card)

    /** The clock a day's open tasks run from: now (to the next 5 minutes) on today, else [DAY_START]. */
    fun startOf(isToday: Boolean, nowMinute: Int): Int =
        if (isToday) ((nowMinute + 4) / 5 * 5).coerceAtMost(24 * 60 - 5) else DAY_START

    /** Where "Fit times" starts: today from now (to the next 5 minutes, never before [DAY_START]); another day [DAY_START]. */
    fun fitFrom(isToday: Boolean, nowMinute: Int): Int = if (isToday) maxOf(DAY_START, startOf(true, nowMinute)) else DAY_START

    /**
     * Day [d]'s busy stretches ([DayBusy]): its timed events (every calendar, the boys' lessons included), his working
     * hours and the commute either side, clipped to the day. Empty on a day before today.
     */
    fun busy(d: Long, today: Long, events: List<CalendarEvent>, calendar: LocalCalendar, work: WorkHours?): List<DayBusy> {
        if (d < today) return emptyList()
        val dayStart = calendar.toEpochMs(d, 0)
        val dayEnd = calendar.toEpochMs(d + 1, 0)
        fun minute(ms: Long, end: Boolean): Int = when {
            ms <= dayStart -> 0
            ms >= dayEnd -> 24 * 60
            else -> calendar.minuteOfDay(ms).let { if (end && calendar.toEpochMs(d, it) < ms) it + 1 else it }
        }
        fun span(s: Long, e: Long, w: Boolean): DayBusy? =
            if (e <= dayStart || s >= dayEnd || e <= s) null else DayBusy(minute(s, false), minute(e, true), w).takeIf { it.endMinute > it.startMinute }
        return buildList {
            events.filter { !it.allDay }.forEach { e -> span(e.startAtMs, e.endAtMs, false)?.copy(title = e.title.trim().ifEmpty { null })?.let(::add) }
            work?.let { w ->
                w.blocks(d, calendar).forEach { b -> span(b.startMs, b.endMs, true)?.copy(title = WORK)?.let(::add) }
                CommuteRules.bands(w, d, calendar).forEach { b ->
                    span(b.startMs, b.endMs, false)?.copy(title = if (b.toWork) TO_WORK else HOME)?.let(::add)
                }
            }
        }.sortedBy { it.startMinute }
    }

    /** How many of the day's earlier events [earlierLine] names (the latest ones) besides work. */
    const val EARLIER_MAX = 3

    /**
     * "Earlier: Work, Dentist, Call with Priya"; null when nothing named is over yet.
     *
     * Found and fixing week 9, A4 (g07 2): Wednesday at 19:10 read "Earlier: Journey to work, Work, Quarterly planning…
     * + 3 more", so the call with Priya that had just ended was hidden behind the commute, and the open Fold's narrow
     * column cut the line at "+ 3 more ·…". Work stands for the whole work day (the journeys either side aren't named
     * beside it), then his own events in time order; past [EARLIER_MAX] the latest are named, as they're what he'll
     * remember: "Earlier: Work, 1 more, then Dentist, Call with Priya, Book club".
     */
    fun earlierLine(earlier: List<DayBusy>): String? {
        val sorted = earlier.sortedBy { it.startMinute }
        val titles = sorted.mapNotNull { it.title }.distinct()
        if (titles.isEmpty()) return null
        val hasWork = WORK in titles
        val lead = if (hasWork) listOf(WORK) else titles.filter { it == TO_WORK || it == HOME }
        val events = titles.filter { it != WORK && it != TO_WORK && it != HOME }
        val names = if (events.size <= EARLIER_MAX) (lead + events).joinToString(", ") else {
            val cut = events.size - EARLIER_MAX
            (lead + "$cut more").joinToString(", ") + ", then " + events.takeLast(EARLIER_MAX).joinToString(", ")
        }
        return "Earlier: $names"
    }

    /** [from] pushed past every busy stretch it falls in (for [area]; null area: past all of them). */
    internal fun pastBusy(from: Int, busy: List<DayBusy>, area: BoardArea? = null, all: Boolean = true): Int {
        var at = from
        while (true) {
            val b = busy.firstOrNull { (all || it.blocks(area)) && at >= it.startMinute && at < it.endMinute } ?: return at
            at = b.endMinute
        }
    }

    /** "Fit times from 9:00". */
    fun fitLabel(fromMinute: Int): String = "Fit times from ${TaskWhenRules.timeLabel(fromMinute)}"

    /**
     * The day's plan from [fromMinute]: open tasks with their own time at or after [holdFrom] hold it; the rest, in
     * the list's order, start one after another in the gaps around them (a task never overlaps a held one). A task that
     * would run past midnight gets no start. Returns each open task's start (null when it doesn't fit) and the end.
     */
    internal fun flow(
        cards: List<BoardCard>, fromMinute: Int, holdFrom: Int = fromMinute, busy: List<DayBusy> = emptyList(),
    ): Pair<Map<String, Int?>, Int> {
        val open = cards.filter { !it.done }
        val held = open.mapNotNull { c -> minuteOf(c.time)?.takeIf { it >= holdFrom }?.let { c.id to (it until it + lengthOf(c)) } }.toMap()
        val starts = mutableMapOf<String, Int?>()
        var end = fromMinute
        held.forEach { (id, r) -> starts[id] = r.first; end = maxOf(end, r.last + 1) }
        var clock = fromMinute
        for (c in open) {
            if (c.id in held) continue
            val len = lengthOf(c)
            val area = BoardAreaRules.of(c)
            val blocks = held.values.toList() + busy.filter { it.blocks(area) }.map { it.startMinute until it.endMinute }
            var at = clock
            while (true) {
                val clash = blocks.firstOrNull { at < it.last + 1 && it.first < at + len } ?: break
                at = clash.last + 1
            }
            if (at + len > 24 * 60) { starts[c.id] = null; continue }
            starts[c.id] = at
            clock = at + len
            end = maxOf(end, clock)
        }
        return starts to end
    }

    fun view(day: BoardDay, nowMinute: Int, timesOn: Boolean): DayListView {
        val cards = day.cards
        // Another day keeps every planned time (a 7:00 gym is real); today, a time already gone runs from now. The open
        // tasks without a time run from where Fit times would put them (today from now, never before 9:00), so the
        // times shown are the ones Fit writes; a time of his own from now on still holds (A18).
        val now = startOf(day.isToday, nowMinute)
        val base = fitFrom(day.isToday, nowMinute)
        val busy = day.busy
        val holdFrom = if (day.isToday) now else 0
        val (starts, end) = flow(cards, base, holdFrom = holdFrom, busy = busy)
        // Fit times says where its first task goes: past the swimming lesson, or after work and the journey home (A3).
        val firstFree = cards.firstOrNull { !it.done && starts[it.id] != null && minuteOf(it.time)?.let { m -> m >= holdFrom } != true }
        val from = firstFree?.let { starts[it.id] } ?: pastBusy(base, busy)
        val built = cards.map { c ->
            val set = if (c.done) null else minuteOf(c.time)
            val time = when {
                c.done -> null
                set != null -> TaskWhenRules.timeLabel(set)
                timesOn -> starts[c.id]?.let(TaskWhenRules::timeLabel)
                else -> null
            }
            val est = c.task.estimateMinutes
            // Week 9 A2 (g07 5): a time already gone today runs from now in the plan; say where, so the gap is its slot.
            val late = if (timesOn && day.isToday && set != null && set < holdFrom) {
                starts[c.id]?.takeIf { it != set }?.let(TaskWhenRules::timeLabel)
            } else null
            DayListRow(
                id = c.id, title = c.title, time = time, timeIsSet = set != null,
                area = BoardAreaRules.of(c), areaLabel = BoardAreaRules.cardLabel(c),
                length = (est ?: c.suggestedMinutes)?.let(TaskEstimateRules::label), lengthGuessed = est == null,
                done = c.done, card = c, lateAt = late,
            )
        }
        // With times showing, the open rows read as the day runs (stable for ties); done ones stay at the foot.
        // Found and fixing week 8, A1 (g4a 2): today the first open row also says what has already been on (work, the
        // commute, the call), so the list doesn't read as an empty day that only starts at 19:15.
        val earlier = if (day.isToday) busy.filter { it.title != null && it.endMinute <= base } else emptyList()
        val rows = if (!timesOn) built else withBreaks(
            // Week 9 A4 (g07 2): a time already gone today sits where it runs in the plan ("19:15 · Was 12:00 · time
            // passed"), not first, so the line over the first row ("Earlier: … · Swimming lesson 18:30–19:15") is
            // over the row that waits for it, never over a 12:00.
            built.filter { !it.done }.sortedBy { r -> (minuteOf(r.lateAt) ?: minuteOf(r.time)) ?: Int.MAX_VALUE }, base, busy, starts, earlier,
        ) + built.filter { it.done }
        val total = cards.sumOf(::lengthOf)
        val calendar = calendarLine(day, rows)
        val doneMin = cards.filter { it.done }.sumOf(::lengthOf)
        val shown = cards.sumOf { shownMinutesOf(it) ?: 0 }
        val open = cards.count { !it.done }
        return DayListView(
            epochDay = day.epochDay,
            title = if (day.isToday) "Today · ${CivilDate.longLabel(day.epochDay)}" else CivilDate.longLabel(day.epochDay),
            isToday = day.isToday,
            total = when {
                cards.isEmpty() -> "Nothing yet"
                shown > 0 -> TaskEstimateRules.label(shown)
                else -> NO_LENGTHS
            },
            doneLine = "${cards.size - open} of ${cards.size} done",
            endsLine = if (open > 0) "ends about ${TaskWhenRules.timeLabel(end.coerceAtMost(24 * 60 - 1))}" else null,
            progress = if (total > 0) doneMin.toFloat() / total else 0f,
            rows = rows,
            timesOn = timesOn,
            fitFrom = from,
            busy = busy,
            fitBase = base,
            calendarLine = calendar,
            calendarTop = calendarTop(day),
            calendarFoot = calendarFoot(day, rows),
        )
    }

    /** [calendarLine]'s words before the events. */
    const val ON_CALENDAR = "On the calendar: "

    /** How many events [calendarLine] names before "+ N more". */
    const val CALENDAR_MAX = 4

    /**
     * Found and fixing week 9, A4 (g07 3): the Board (the folded Day lists, the open spread, the Mac's) left out
     * Thursday's Parents' evening, Friday's Inset day and Wednesday's Book fair week while the Calendar showed them: the
     * Day list only named an event when it pushed a task's time on ([withBreaks]), and never an all-day one. The day's
     * events now sit in one line under its title, all-day first ("Book fair week all day"), then the timed ones in time
     * order ("Parents' evening 18:00–19:00"), leaving out any a row's line over it already names (Earlier: …, a gap's
     * "Dinner with Grandma Rose 20:00–21:30"), so nothing is said twice. Work and the journeys aren't events. Past
     * [CALENDAR_MAX] it ends "+ N more". Null when nothing is left to name.
     */
    fun calendarLine(day: BoardDay, rows: List<DayListRow>): String? =
        named(ON_CALENDAR, day.allDay.map { "$it all day" } + timedNames(day, rows))

    /** [DayListView.calendarTop]'s words before the all-day events. */
    const val ALL_DAY = "All day: "

    /**
     * Found and fixing week 10, A4 (g08 3): the open Board's narrow columns drew [calendarLine] under the rows, and on
     * Wednesday "↓ 1 more" cut it off, so Book fair week was on the folded board and not the open one. A narrow column
     * names its all-day events at its top ("All day: Book fair week"), one short line about the whole day; the timed ones
     * stay under the rows ([calendarFoot]).
     */
    fun calendarTop(day: BoardDay): String? = named(ALL_DAY, day.allDay.map { it.trim() }.filter { it.isNotEmpty() })

    /** The timed events [calendarLine] names, for under a narrow column's rows. */
    fun calendarFoot(day: BoardDay, rows: List<DayListRow>): String? = named(ON_CALENDAR, timedNames(day, rows))

    private fun timedNames(day: BoardDay, rows: List<DayListRow>): List<String> {
        val said = rows.mapNotNull { it.breakBefore }
        fun isSaid(title: String) = said.any { it.contains(title) }
        return day.busy.filter { b ->
            !b.work && b.title != null && b.title != WORK && b.title != TO_WORK && b.title != HOME && !isSaid(b.title) &&
                b.title.trim() !in day.allDay
        }.sortedBy { it.startMinute }.mapNotNull { it.label }.distinct()
    }

    private fun named(lead: String, names: List<String>): String? {
        if (names.isEmpty()) return null
        val shown = names.take(CALENDAR_MAX)
        val more = names.size - shown.size
        return lead + (shown + listOfNotNull(if (more > 0) "+ $more more" else null)).joinToString(" · ")
    }

    /**
     * Found and fixing week 6, A14 (g4a 7): after "Pay the nursery" was added the times ran 19:15, 19:30 and then 21:30
     * with nothing on the list between 19:45 and 21:30: the dinner at 20:00 was in the way, but the Day list didn't say.
     * Each open row (in time order, from [from]) whose start comes [GAP_MIN] or more after the row before it ends gets the
     * busy stretches in that gap that hold it back as its [DayListRow.breakBefore] (at most two, then "+ N more").
     *
     * Found and fixing week 8, A1 (g4a 2): at 19:10 on Wednesday the list offered "Fit times from 19:15" and its first
     * row sat at 19:15 with nothing said: the swimming lesson running to 19:15 was a 5 minute gap, under [GAP_MIN]. The
     * first row now names whatever holds it back from [from] however short the wait, and, after "Earlier:", the
     * [earlier] stretches already over today ([earlierLine]), so work, the commute and the call aren't hidden either.
     */
    internal fun withBreaks(
        open: List<DayListRow>, from: Int, busy: List<DayBusy>, starts: Map<String, Int?> = emptyMap(),
        earlier: List<DayBusy> = emptyList(),
    ): List<DayListRow> {
        // The plan's own starts: a time already gone today (the 12:00 window cleaner at 19:10) still shows 12:00 but runs
        // in the plan from now, so it fills that slot rather than leaving a gap the swimming lesson seems to explain.
        fun at(r: DayListRow): Int? = starts[r.id] ?: minuteOf(r.time)
        var clock = from
        val breaks = mutableMapOf<String, String>()
        val timed = open.filter { at(it) != null }.sortedBy { at(it) }
        timed.forEachIndexed { i, r ->
            val start = at(r)!!
            val first = i == 0
            val parts = mutableListOf<String>()
            if (first) earlierLine(earlier)?.let(parts::add)
            if (start - clock >= GAP_MIN || (first && start > clock)) {
                val gap = busy.filter { it.label != null && it.blocks(r.area) && it.startMinute < start && it.endMinute > clock }
                if (gap.isNotEmpty()) {
                    val shown = gap.take(2).mapNotNull { it.label }
                    val more = gap.size - shown.size
                    parts += (shown + listOfNotNull(if (more > 0) "+ $more more" else null)).joinToString(" · ")
                }
            }
            if (parts.isNotEmpty()) breaks[r.id] = parts.joinToString(" · ")
            clock = maxOf(clock, start + lengthOf(r.card))
        }
        return open.map { r -> breaks[r.id]?.let { r.copy(breakBefore = it) } ?: r }
    }

    /**
     * Fit times from [fromMinute]: the plan [flow] works out, written down. Times at or after [fromMinute] hold; every
     * other open task gets its start in the list's order, around them. Returns (task, start) for each that changes.
     */
    fun fit(view: DayListView, fromMinute: Int): List<Pair<String, Int>> {
        val (starts, _) = flow(view.rows.map { it.card }, fromMinute, minOf(fromMinute, view.fitBase), view.busy)
        return view.rows.filter { !it.done }.mapNotNull { r ->
            val at = starts[r.id] ?: return@mapNotNull null
            if (r.timeIsSet && minuteOf(r.time) == at) null else r.id to at
        }
    }

    /**
     * Drag to reorder (slice 1c): whether [r] has a grip. Open rows only; with Times on a row with its own time is placed
     * by that time (a 14:00 dentist stays at 14:00), so only the rest drag. With Times off every open row drags.
     */
    fun canDrag(r: DayListRow, timesOn: Boolean): Boolean = !r.done && !(timesOn && r.timeIsSet)

    /** The open rows' indexes a screen reader's Move up / Move down step to: the nearest draggable row above or below. */
    fun stepTo(view: DayListView, taskId: String, up: Boolean): Int? {
        val open = view.rows.filter { !it.done }
        val from = open.indexOfFirst { it.id == taskId }
        if (from < 0 || !canDrag(open[from], view.timesOn)) return null
        val range = if (up) (from - 1 downTo 0) else (from + 1 until open.size)
        return range.firstOrNull { canDrag(open[it], view.timesOn) }
    }

    /**
     * Drag to reorder: [taskId] dropped at row [toRow] among the view's open rows (0 = top). Returns its place among the
     * day's other open cards in the board's order ([openOrder], the Week board's `openCards`) for
     * `WeekBoardRules.move`, or null when it can't move or nothing changes. Times on, the open rows read as the day runs,
     * so the task goes right after the nearest draggable row above where it lands (or before the first draggable one):
     * the untimed tasks then run in the order he dropped them, and the timed ones keep their times.
     */
    fun boardIndex(view: DayListView, openOrder: List<String>, taskId: String, toRow: Int): Int? {
        val open = view.rows.filter { !it.done }
        val from = open.indexOfFirst { it.id == taskId }
        if (from < 0 || !canDrag(open[from], view.timesOn)) return null
        val to = toRow.coerceIn(0, open.size - 1)
        if (to == from) return null
        val moved = open.map { it.id }.toMutableList().apply { removeAt(from); add(to, taskId) }
        val free = open.filter { canDrag(it, view.timesOn) }.map { it.id }.toSet()
        val others = openOrder.filter { it != taskId }
        val before = moved.subList(0, to).lastOrNull { it in free && it in others }
        return if (before != null) others.indexOf(before) + 1
        else others.indexOfFirst { it in free }.let { if (it < 0) others.size else it }
    }

    /** "Fitted 4 tasks from 09:00 · ends about 11:15"; "Times already fit" when nothing changes. */
    fun fitLine(view: DayListView, fromMinute: Int, changed: Int): String {
        if (changed == 0) return "Times already fit"
        val (_, end) = flow(view.rows.map { it.card }, fromMinute, minOf(fromMinute, view.fitBase), view.busy)
        val n = if (changed == 1) "1 task" else "$changed tasks"
        return "Fitted $n from ${TaskWhenRules.timeLabel(fromMinute)} · ends about ${TaskWhenRules.timeLabel(end.coerceAtMost(24 * 60 - 1))}"
    }
}
