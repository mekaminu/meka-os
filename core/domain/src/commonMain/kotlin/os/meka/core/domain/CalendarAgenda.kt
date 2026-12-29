package os.meka.core.domain

/** One day pill in the Calendar tab's week strip. */
data class DayPill(
    val epochDay: Long,
    /** "T" */
    val letter: String,
    /** "6" */
    val number: String,
    val isToday: Boolean,
    /** Inside the agenda's window (today and the next 29 days); days outside it are shown dimmed and can't be tapped. */
    val inRange: Boolean,
    /** 0–3 dots for how busy the day is (events, all-day events and planned tasks). */
    val dots: Int,
    /** The agenda section a tap jumps to (the day, or the free stretch it sits in); null outside the window. */
    val sectionId: String?,
    /**
     * Screen readers: "Thursday 8 October, 2 events, 1 task" · "Friday 9 October, work 09:00–17:30" · "Saturday 10
     * October, nothing planned".
     */
    val accessibilityLabel: String,
)

/** Seven pills, Monday to Sunday. */
data class WeekStrip(
    val startEpochDay: Long,
    /** "This week" · "Next week" · "Last week" · "19–25 Oct" */
    val title: String,
    /** "5–11 Oct" · "28 Sep – 4 Oct" */
    val range: String,
    val days: List<DayPill>,
)

enum class AgendaKind {
    /** A day with things on it (today and tomorrow are always days, even when empty). */
    DAY,

    /** One or more days in a row with nothing on them, folded into one quiet line. */
    FREE,
}

/** One section of the agenda: a day, or a free stretch of days. */
data class AgendaSection(
    /** "d-<epochDay>" for a day, "f-<first epochDay>" for a free stretch. */
    val id: String,
    val kind: AgendaKind,
    val firstDay: Long,
    val lastDay: Long,
    /** "Today" · "Tomorrow" · "Thu 8 Oct" · "Thu 8 – Sat 10 Oct" */
    val title: String,
    /** "Tuesday 6 October" under Today and Tomorrow; "2 events · 1 fixture" under other days; "Nothing planned" when free. */
    val subtitle: String?,
    val allDay: List<CalendarEvent>,
    /** Today only: events that have ended and open tasks whose time has passed, in time order, shown dimmed at the top. */
    val ended: List<TimelineRow>,
    /** Events and planned tasks in time order; today's carry a now line after what has started. */
    val rows: List<TimelineRow>,
    /** "Nothing planned" for an empty today or tomorrow; null otherwise. */
    val emptyLine: String?,
    /** Events hidden from my day (calendar actions), listed quietly at the bottom of the day with "Show". */
    val hidden: List<CalendarEvent> = emptyList(),
    /** "Work 09:00–17:30" on a work day (Fold review 2026-10-08), shown as a quiet line above the day's rows; else null. */
    val workLine: String? = null,
    /**
     * The work band as Today draws it (Meka's 10:48 screenshots, 2026-10-09: the Calendar's work line was a short pill):
     * its title — "Work" (or "Work from home") with "Now · until 17:30" in [workDetail] while at work today, else
     * [workLine] — and whether it is on now ([workRunning], the band's bar lit).
     */
    val workTitle: String? = workLine,
    val workDetail: String? = null,
    val workRunning: Boolean = false,
    /**
     * The day's "All day" group as Today shows it (Fold review 2026-10-08, item 9): "All day", or "All day · Timestripe"
     * when every entry shares one calendar; empty when the day has none.
     */
    val allDayLabel: String = "",
    /** One row per all-day entry ([allDay] in order), with its calendar under the title only when calendars are mixed. */
    val allDayItems: List<AllDayItem> = emptyList(),
    /**
     * The commute on an office day (the commute counts everywhere, slice 2), a quiet line under the heading:
     * "Leave 07:40 · home about 18:50" ([CommuteRules.calendarLine]); null on any other day.
     */
    val commuteLine: String? = null,
) {
    /**
     * The quiet label beside the day's heading (Fold review 2026-10-12, polish 5: the Work row repeated under every day
     * read as an event): "Work 09:00–17:30", or "Work until 17:30" (lit) while at work today; null on a day off.
     */
    /**
     * The subtitle when the heading line is too narrow for it (the quality gate's Agenda shots, 2026-10-22: on the cover
     * screen "Tomorrow  Thursday 22 October" beside the Work label was cut to "Thursday 22 Oct…"): Today's and Tomorrow's
     * date as "Thu 22 Oct"; other subtitles are already short and stay as they are.
     */
    val subtitleShort: String? get() = if (subtitle != null && subtitle == CivilDate.longLabel(firstDay)) CivilDate.shortLabel(firstDay) else subtitle

    val workLabel: String? get() = if (workRunning && workTitle != null && workDetail != null) {
        "$workTitle until ${workDetail.substringAfter("until ")}"
    } else workLine

    /** "1 hidden from your day" · "2 hidden from your day"; null when none. */
    val hiddenLabel: String? get() = if (hidden.isEmpty()) null else "${hidden.size} hidden from your day"
}

data class CalendarView(
    /** "Tuesday 6 October" */
    val todayLabel: String,
    val todayEpochDay: Long,
    /** From the week holding today to the week holding the last day of the window. */
    val weeks: List<WeekStrip>,
    val sections: List<AgendaSection>,
    /** "4 events in the next 30 days · 2 fixtures" */
    val summary: String,
    /** Each calendar's colour ([CalendarTones]), by [CalendarRules.key]. */
    val tones: Map<String, Int> = emptyMap(),
    /** The calendars on screen with their colours, for the key under the summary; empty when there's only one. */
    val legend: List<CalendarTone> = emptyList(),
    /**
     * No calendar is behind the tab at all (no event in the mirror, hidden or not): Week and Agenda show
     * [CalendarNoneRules]' card with Connect a calendar instead of a bare "Nothing in your calendars" page.
     */
    val noCalendar: Boolean = false,
) {
    /** The summary line under "Calendar", or null while the no-calendar card says it instead (said once, A9). */
    val summaryShown: String? get() = summary.takeIf { !noCalendar }

    /** The colour of [event]'s calendar ([CalendarTones]): fixtures are [CalendarTones.FIXTURE], others 1–5. */
    fun toneOf(event: CalendarEvent): Int = if (event.isFixture) CalendarTones.FIXTURE else tones[CalendarRules.key(event)] ?: 1

    /** The week strip index holding [epochDay], or 0. */
    fun weekIndexOf(epochDay: Long): Int = weeks.indexOfFirst { epochDay in it.startEpochDay until it.startEpochDay + 7 }.coerceAtLeast(0)

    /** The section index holding [epochDay] (a day or a free stretch), or -1 outside the window. */
    fun sectionIndexOf(epochDay: Long): Int = sections.indexOfFirst { epochDay in it.firstDay..it.lastDay }

    companion object {
        val EMPTY = CalendarView("", 0, emptyList(), emptyList(), "")
    }
}

/** One calendar in the Calendar tab's key: "Personal", "Fixtures", with its colour. */
data class CalendarTone(val key: String, val label: String, val tone: Int)

/**
 * Calendar colours (Fold review 2026-10-08, item 9), non-AI and pure: each calendar gets a small colour dot so sources
 * read apart at a glance (kids' football vs Barça vs work). Fixtures always use Barça's colour ([FIXTURE]); every
 * other calendar takes one of [COUNT] calm hues (`calendar1`…`calendar5` in the design tokens) in the order of its key,
 * so the same calendars get the same colours on the Fold and the Mac, and five calendars never share one.
 */
object CalendarTones {
    const val FIXTURE = 0
    const val COUNT = 5

    /**
     * Tasks on the Calendar (the Week grid's chips and timed blocks): the neutral ink (`textSecondary`), never one of
     * the calendars' hues. Found and fixing, week 8, A9 (g4a 4): tasks were drawn in `calendar1`, the teal the first
     * calendar (often Kids) also wears, so a task read as a kids' event. [assign] never gives this value to a calendar.
     */
    const val TASK = -1

    /** Colours for every calendar in [events]; a sixth calendar wraps round to the first hue. */
    fun assign(events: List<CalendarEvent>): Map<String, Int> =
        events.asSequence().filter { !it.isFixture }.map { CalendarRules.key(it) }.distinct().sorted()
            .withIndex().associate { (i, k) -> k to 1 + i % COUNT } +
            events.filter { it.isFixture }.map { CalendarRules.key(it) }.distinct().associateWith { FIXTURE }

    /** The key under the summary: each calendar with something in [shown], by name; empty when there's one or none. */
    fun legend(shown: List<CalendarEvent>, tones: Map<String, Int>): List<CalendarTone> {
        val seen = LinkedHashMap<String, CalendarTone>()
        for (e in shown) {
            val k = CalendarRules.key(e)
            if (k !in seen) seen[k] = CalendarTone(k, CalendarRules.label(e), if (e.isFixture) FIXTURE else tones[k] ?: 1)
        }
        if (seen.size < 2) return emptyList()
        return seen.values.sortedWith(compareBy<CalendarTone>({ it.tone == FIXTURE }, { it.label.lowercase() }, { it.key }))
    }
}

/**
 * The Calendar tab (calendar redesign, slice 2), non-AI and pure: a week strip and a 30-day agenda grouped by day.
 *
 * - The agenda runs from today for [DAYS] days (the server mirrors 30 days ahead). Today and Tomorrow always show;
 *   later days with nothing on them fold into one "Nothing planned" line per stretch ("Thu 8 – Sat 10 Oct").
 * - A day holds its all-day events (an "All day" group like Today's) and its timed events and open planned tasks in time order, then tasks put on that (later) day with no time, "Any time" (events first
 *   at the same minute). An event that runs over midnight shows on each day it touches: "From 22:00", "All day",
 *   "Until 01:00".
 * - Today's events that have ended and open tasks whose time has passed are listed first in time order (dimmed; a
 *   task says "Not done yet"), then what has started, a now line, and what's ahead.
 * - Fixtures (the fixtures feed) are marked so they stand out.
 * - Week strips run Monday–Sunday from the week holding today; each day pill has up to 3 busy dots and jumps to its
 *   section. Days before today or past the window are dimmed.
 * - Work days ([WorkHours], bank holidays off) carry "Work 09:00–17:30" and so are never folded away as "Nothing
 *   planned"; work isn't counted in the busy dots or the counts. An event during work carries its mark
 *   ([TimelineRow.clash], [WorkClashRules]): "Clashes with work · who's taking Theo?".
 */
object CalendarAgenda {
    const val DAYS = 30
    const val MAX_DOTS = 3

    /** A folded stretch with nothing in it but work days (week 10 A10). */
    const val NOTHING_BUT_WORK = "Work days only"
    private const val MIN_MS = 60_000L

    fun build(
        tasks: List<Task>,
        events: List<CalendarEvent>,
        nowMs: Long,
        calendar: LocalCalendar,
        days: Int = DAYS,
        hidden: Set<String> = emptySet(),
        work: WorkHours? = null,
        /** Whom Meka set for each club series ([EventMarks.clubChildren], [ClubChildRules]). */
        children: Map<String, String> = emptyMap(),
        /** Any calendar in the mirror, including ones kept off the tab ([CalendarView.noCalendar] when false). */
        anyCalendar: Boolean = events.isNotEmpty(),
    ): CalendarView {
        val today = calendar.epochDayOf(nowMs)
        val lastDay = today + days - 1
        fun hhmm(ms: Long) = LocalClock.formatMinute(calendar.minuteOfDay(ms))

        val planned = tasks.filter {
            (it.lifecycle == Lifecycle.ACTIVE || it.lifecycle == Lifecycle.INBOX) && it.scheduledAtMs != null
        }
        val dayOnly = tasks.filter {
            (it.lifecycle == Lifecycle.ACTIVE || it.lifecycle == Lifecycle.INBOX) && it.scheduledAtMs == null && it.showsFromDay != null
        }

        // The same event on several calendars is one row ([DuplicateEvents]); hiding any of them hides the row.
        val merged = DuplicateEvents.merge(events)
        val shown = merged.filter { !DuplicateEvents.hiddenIn(it, hidden) }
        val hiddenEvents = merged.filter { DuplicateEvents.hiddenIn(it, hidden) }

        data class Day(val epochDay: Long, val allDay: List<CalendarEvent>, val ended: List<TimelineRow>, val rows: List<TimelineRow>, val events: Int, val fixtures: Int, val tasks: Int, val hidden: List<CalendarEvent>) {
            val count get() = allDay.size + ended.size + rows.count { it.kind != TimelineKind.NOW }
        }

        val dayData = (today..lastDay).map { d ->
            val w = window(d, calendar)
            val dayEvents = shown.filter { it.overlaps(w) }
            val allDay = dayEvents.filter { it.allDay }.sortedWith(compareBy({ it.startAtMs }, { it.title }))

            data class Item(val row: TimelineRow, val start: Long, val end: Long, val isEvent: Boolean)
            // An event during that day's work is marked (Fold review 2026-10-12, bug 4), and on an office day one before
            // he's home or after he's left (the commute counts everywhere, slice 3).
            val clashes = work?.let { WorkClashRules.clashes(dayEvents, it.blocks(d, calendar), calendar, children, CommuteRules.bands(it, d, calendar)) }.orEmpty().associateBy { it.eventId }
            val items = buildList {
                dayEvents.filter { !it.allDay }.forEach { e ->
                    val startsBefore = e.startAtMs < w.startMs
                    val endsAfter = e.endAtMs > w.endMs
                    val time = when {
                        startsBefore && endsAfter -> "All day"
                        startsBefore -> "Until ${hhmm(e.endAtMs)}"
                        endsAfter -> "From ${hhmm(e.startAtMs)}"
                        e.endAtMs <= e.startAtMs -> hhmm(e.startAtMs)
                        else -> "${hhmm(e.startAtMs)}–${hhmm(e.endAtMs)}"
                    }
                    val start = maxOf(e.startAtMs, w.startMs)
                    val running = e.startAtMs <= nowMs && e.endAtMs > nowMs
                    add(Item(TimelineRow("e-" + e.id, TimelineKind.EVENT, time, e.title, eventDetail(e, ClubChildRules.line(e, children, calendar)), null, e, running, start, clash = WorkClashRules.markWhileAhead(clashes[e.id], e.endAtMs, nowMs)), start, e.endAtMs, true))
                }
                planned.filter { it.scheduledAtMs!! in w }.forEach { t ->
                    val start = t.scheduledAtMs!!
                    val detail = taskDetail(t, d)
                    add(Item(TimelineRow("t-" + t.id, TimelineKind.TASK, hhmm(start), TaskTitleRules.display(t.title), detail, t, null, false, start), start, start, false))
                }
                // A task put on a later day with no time is that day's too, after its timed rows, as the Week grid and
                // the Day list show it (walk-through 2026-12-01, A1, g4a 1: Thursday's "Ring the school…" was on the grid
                // but not in the agenda). Today's untimed tasks stay on Today.
                if (d > today) dayOnly.filter { it.showsFromDay == d }.forEach { t ->
                    val start = w.endMs - 1
                    add(Item(TimelineRow("t-" + t.id, TimelineKind.TASK, BoardMatchRules.ANY_TIME, TaskTitleRules.display(t.title), taskDetail(t, d), t, null, false, start), start, start, false))
                }
            }.sortedWith(compareBy<Item> { it.start }.thenBy { !it.isEvent }.thenBy { it.row.title })

            val isToday = d == today
            // What's behind him today sits together in time order, dimmed (walk-through 2026-12-01, A2, g4a 2: the
            // 12:00 task came after the ended 13:45 Dentist, below them, and wasn't dimmed): events that have ended and
            // still-open tasks whose time has passed ("Not done yet" under them; they stay open on Today).
            val endedItems = if (isToday) items.filter { if (it.isEvent) it.end <= nowMs else it.start < nowMs }
                .map { if (it.isEvent) it else it.copy(row = it.row.copy(detail = pastTaskDetail(it.row.detail))) } else emptyList()
            val endedIds = endedItems.map { it.row.id }.toSet()
            val live = items.filter { it.row.id !in endedIds }
            val rows = if (!isToday) live.map { it.row } else buildList {
                val started = live.filter { it.start <= nowMs }
                started.forEach { add(it.row) }
                if (items.isNotEmpty()) add(TimelineRow("now", TimelineKind.NOW, hhmm(nowMs), "Now", null, null, null, false, nowMs))
                live.filter { it.start > nowMs }.forEach { add(it.row) }
            }
            val timedEvents = items.filter { it.isEvent }.map { it.row.event!! }
            Day(
                epochDay = d,
                allDay = allDay,
                ended = endedItems.map { it.row },
                rows = rows,
                events = allDay.size + timedEvents.size,
                fixtures = (allDay + timedEvents).count { it.isFixture },
                tasks = items.count { !it.isEvent },
                hidden = hiddenEvents.filter { it.overlaps(w) }.sortedWith(compareBy({ it.startAtMs }, { it.title })),
            )
        }

        // Found and fixing week 10, A10 (g09 7): with nothing in the whole window (no event, hidden event or task), the
        // Agenda was a column of day headings each with only its work hours under them, and only the weekends said
        // "Nothing planned". Today and Tomorrow still stand as days; every day after them folds into one quiet stretch,
        // "Work days only" when work days are in it (the Week grid still draws the hours). A home or away work day
        // still stands as its own day between stretches, so "Work from home" is never folded away.
        val nothingAhead = dayData.all { it.count == 0 && it.hidden.isEmpty() }
        val sections = buildList {
            var i = 0
            while (i < dayData.size) {
                val day = dayData[i]
                val d = day.epochDay
                // A day that isn't his usual work day (from home, away on a trip) still stands as its own day.
                fun special(e: Long) = work != null && work.isWorkDay(e) && (e in work.homeDays || e in work.away)
                if (nothingAhead && d > today + 1 && !special(d)) {
                    var j = i
                    while (j + 1 < dayData.size && !special(dayData[j + 1].epochDay)) j++
                    val last = dayData[j].epochDay
                    val workDays = work != null && (d..last).any { work.line(it) != null }
                    add(AgendaSection("f-$d", AgendaKind.FREE, d, last, spanLabel(d, last), if (workDays) NOTHING_BUT_WORK else "Nothing planned", emptyList(), emptyList(), emptyList(), null))
                    i = j + 1
                    continue
                }
                val workLine = work?.line(d)
                val workNow = if (d == today) work?.blocks(d, calendar)?.firstOrNull { it.startMs <= nowMs && it.endMs > nowMs } else null
                if (day.count > 0 || day.hidden.isNotEmpty() || workLine != null || d <= today + 1) {
                    val named = d == today || d == today + 1
                    val allDayGroup = if (day.allDay.isEmpty()) null else group(day.allDay, d)
                    add(
                        AgendaSection(
                            id = "d-$d",
                            kind = AgendaKind.DAY,
                            firstDay = d,
                            lastDay = d,
                            title = when (d) {
                                today -> "Today"
                                today + 1 -> "Tomorrow"
                                else -> CivilDate.shortLabel(d)
                            },
                            subtitle = if (named) CivilDate.longLabel(d)
                            else countsLine(day.events, day.fixtures, day.tasks) ?: if (workLine != null) null else "Nothing planned",
                            allDay = day.allDay,
                            ended = day.ended,
                            rows = day.rows,
                            emptyLine = if (day.count == 0 && named && workLine == null) "Nothing planned" else null,
                            hidden = day.hidden,
                            workLine = workLine,
                            workTitle = if (workNow != null) workNow.title else workLine,
                            workDetail = workNow?.let { "Now · until ${LocalClock.formatMinute(it.endMinute)}" },
                            workRunning = workNow != null,
                            allDayLabel = allDayGroup?.label ?: "",
                            allDayItems = allDayGroup?.items ?: emptyList(),
                            commuteLine = work?.let { CommuteRules.calendarLine(it, d, calendar) },
                        ),
                    )
                    i++
                } else {
                    var j = i
                    while (j + 1 < dayData.size && dayData[j + 1].count == 0 && dayData[j + 1].hidden.isEmpty() && work?.line(dayData[j + 1].epochDay) == null) j++
                    val last = dayData[j].epochDay
                    add(AgendaSection("f-$d", AgendaKind.FREE, d, last, spanLabel(d, last), "Nothing planned", emptyList(), emptyList(), emptyList(), null))
                    i = j + 1
                }
            }
        }

        val byDay = dayData.associateBy { it.epochDay }
        val firstWeek = today - (CivilDate.isoDayOfWeek(today) - 1)
        val weeks = generateSequence(firstWeek) { it + 7 }.takeWhile { it <= lastDay }.map { ws ->
            WeekStrip(
                startEpochDay = ws,
                title = when (ws) {
                    firstWeek -> "This week"
                    firstWeek + 7 -> "Next week"
                    else -> rangeLabel(ws, ws + 6)
                },
                range = rangeLabel(ws, ws + 6),
                days = (ws until ws + 7).map { d ->
                    val data = byDay[d]
                    val section = sections.firstOrNull { d in it.firstDay..it.lastDay }
                    val ymd = CivilDate.fromEpochDay(d)
                    val counts = data?.let { countsLine(it.events, it.fixtures, it.tasks) }
                    DayPill(
                        epochDay = d,
                        letter = CivilDate.DAY_LONG[CivilDate.isoDayOfWeek(d) - 1].take(1),
                        number = ymd.day.toString(),
                        isToday = d == today,
                        inRange = data != null,
                        dots = data?.count?.coerceAtMost(MAX_DOTS) ?: 0,
                        sectionId = section?.id,
                        accessibilityLabel = buildString {
                            append(CivilDate.longLabel(d))
                            if (d == today) append(", today")
                            val workLine = data?.let { work?.line(d) }
                            when {
                                data == null -> {}
                                counts == null && workLine != null -> append(", ").append(workLine.lowercase())
                                counts == null -> append(", nothing planned")
                                workLine != null -> append(", ").append(workLine.lowercase()).append(", ").append(counts)
                                else -> append(", ").append(counts)
                            }
                        },
                    )
                },
            )
        }.toList()

        val totalEvents = shown.filter { e -> dayData.any { e.overlaps(window(it.epochDay, calendar)) } }
        // Found and fixing week 10, A8 (g09 3): the count is every event in the window, hidden ones too, as Calendars'
        // account line counts them, with how many are hidden said after it ("12 events in the next 30 days · 1 hidden"),
        // never "11 events" here beside "12 events" there for the same calendars.
        val hiddenAhead = hiddenEvents.count { e -> dayData.any { e.overlaps(window(it.epochDay, calendar)) } }
        val counted = totalEvents.size + hiddenAhead
        val summary = listOfNotNull(
            when (counted) {
                0 -> "Nothing in your calendars for the next $days days"
                1 -> "1 event in the next $days days"
                else -> "$counted events in the next $days days"
            },
            totalEvents.count { it.isFixture }.takeIf { it > 0 }?.let { plural(it, "fixture") },
            hiddenAhead.takeIf { it > 0 }?.let { "$it hidden" },
        ).joinToString(" · ")

        val tones = CalendarTones.assign(events)
        val legend = CalendarTones.legend(totalEvents, tones)
        return CalendarView(CivilDate.longLabel(today), today, weeks, sections, summary, tones, legend, noCalendar = !anyCalendar)
    }

    /** The day's all-day group, as Today's: "until Fri 9 Oct" is counted from [epochDay], the day it sits under. */
    private fun group(allDay: List<CalendarEvent>, epochDay: Long) = AllDayRules.group(allDay, epochDay)

    /** The local day [epochDay] as a window (DST-safe: its own midnight to the next). */
    fun window(epochDay: Long, calendar: LocalCalendar): DayWindow {
        val start = calendar.toEpochMs(epochDay, 0)
        val end = calendar.toEpochMs(epochDay + 1, 0)
        return DayWindow(start, end, epochDay * CivilDate.DAY_MS - start)
    }

    /** "2 events · 1 fixture · 1 task"; null when there's nothing. */
    fun countsLine(events: Int, fixtures: Int, tasks: Int): String? = buildList {
        if (events > 0) add(plural(events, "event"))
        if (fixtures > 0) add(plural(fixtures, "fixture"))
        if (tasks > 0) add(plural(tasks, "task"))
    }.takeIf { it.isNotEmpty() }?.joinToString(" · ")

    /** "5–11 Oct" · "28 Sep – 4 Oct" · "29 Dec – 4 Jan" */
    fun rangeLabel(first: Long, last: Long): String {
        val a = CivilDate.fromEpochDay(first)
        val b = CivilDate.fromEpochDay(last)
        val mb = Recurrence.MONTH_SHORT[b.month - 1]
        return if (a.month == b.month && a.year == b.year) "${a.day}–${b.day} $mb"
        else "${a.day} ${Recurrence.MONTH_SHORT[a.month - 1]} – ${b.day} $mb"
    }

    /** A free stretch: "Thu 8 Oct" · "Thu 8 – Sat 10 Oct" · "Wed 30 Sep – Fri 2 Oct". */
    fun spanLabel(first: Long, last: Long): String {
        if (first == last) return CivilDate.shortLabel(first)
        val a = CivilDate.fromEpochDay(first)
        val b = CivilDate.fromEpochDay(last)
        val da = LocalClock.DAY_SHORT[CivilDate.isoDayOfWeek(first) - 1]
        return if (a.month == b.month && a.year == b.year) "$da ${a.day} – ${CivilDate.shortLabel(last)}"
        else "${CivilDate.shortLabel(first)} – ${CivilDate.shortLabel(last)}"
    }

    private fun plural(n: Int, word: String) = if (n == 1) "1 $word" else "$n ${word}s"

    /** "Theo · Oakfield Park" · "Theo or Finn? · …" for a club session ([ClubChildRules.line]) first, then the place. */
    private fun eventDetail(e: CalendarEvent, child: String? = null): String? = listOfNotNull(
        child,
        e.location,
        when {
            e.alsoOn.isNotEmpty() -> e.calendarLabels.joinToString(" · ") // one row for several calendars
            e.provider == "microsoft" -> "Outlook"
            e.provider == "fixtures" -> "Fixture"
            else -> null // Google is the default calendar and needs no label
        },
    ).joinToString(" · ").ifEmpty { null }

    /** A planned task whose time has passed today, still open: "Not done yet", then its own detail. */
    const val NOT_DONE_YET = "Not done yet"

    private fun pastTaskDetail(detail: String?): String = listOfNotNull(NOT_DONE_YET, detail).joinToString(" · ")

    private fun taskDetail(t: Task, epochDay: Long): String? = buildList {
        t.estimateMinutes?.let { add(TaskLengthRules.label(it)) }
        ChecklistRules.countTag(t)?.let { add(it) }
        t.repeatMeta(epochDay)?.let { add("↻ $it") }
    }.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}
