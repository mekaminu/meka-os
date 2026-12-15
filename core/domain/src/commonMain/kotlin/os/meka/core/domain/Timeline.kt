package os.meka.core.domain

/** What a row of Today's timeline is. */
enum class TimelineKind {
    EVENT, TASK, GAP, NOW,

    /** A booked session (the Gym, [SessionRules]) still to come or on now; Today's session card answers it. */
    SESSION,

    /**
     * Work hours (Fold review 2026-10-08): a quiet block "Work 09:00–17:30", not an event. It takes its time out of the
     * free gaps and leaves the timeline once it's over.
     */
    WORK,

    /**
     * The door-to-door commute on an office day (the commute counts everywhere, slice 2): a thin band before work
     * ("Commute 07:40–09:00") and after it ("Commute home 17:30–18:50 · Home about 18:50"), not an event. Like work it
     * takes its time out of the free gaps, isn't folded into "earlier", leaves once over and isn't offered to Up next.
     */
    COMMUTE,
}

/**
 * One row of Today's timeline (calendar redesign, slice 1). Events and planned tasks share one list in time order,
 * with a "now" line and the free gaps between things.
 */
data class TimelineRow(
    /**
     * Stable across re-projections: "e-<event>", "t-<task>", "s-<habit>" (a booked session), "w-<start minute>" (work),
     * "c-to" / "c-home" (the commute),
     * "gap-<the row after it>" (stable while now moves), "now".
     */
    val id: String,
    val kind: TimelineKind,
    /**
     * "09:30–10:00" · "Until 10:00" (started before today) · "14:00" (a planned task) · "11:00" (a gap) · "14:32" (now) ·
     * "09:00–17:30" (work).
     */
    val time: String,
    /** The event or task title; "1 h 30 free" / "1 h free before work" / "30 min free after work" for a gap; "Now"; "Work". */
    val title: String,
    /**
     * "Camp Nou · Outlook" for an event; "30 min · 1/3 · ↻ Every weekday" for a task; "Leave by 17:30" or
     * "Now · until 18:45" for a session; "Now · until 17:30" while at work; "1 h free until Work" on the now line when the free stretch starts now; null when there's nothing to say.
     */
    val detail: String?,
    val task: Task?,
    val event: CalendarEvent?,
    /** An event happening right now. */
    val running: Boolean,
    val startMs: Long,
    /** The booked session, for a [TimelineKind.SESSION] row. */
    val session: BookedSession? = null,
    /**
     * A planned task whose time has gone by and isn't done ([LateTaskRules.isLate]): its line starts "Since 09:15" and
     * is lit in the accent colour (Fold review 2026-10-09 13:45, item 3).
     */
    val late: Boolean = false,
    /**
     * An event during work hours ([WorkClashRules], Fold review 2026-10-12, bug 4): "Clashes with work · who's taking
     * Theo?", shown under the event in the accent colour on Today and the Calendar; null otherwise.
     */
    val clash: String? = null,
)

/** The next event within the hour, shown in Up next: "Call with Tunde in 25 min". */
data class UpNextEvent(
    val event: CalendarEvent,
    /** "Call with Tunde in 25 min" · "Standup in 1 h" */
    val line: String,
    val minutes: Int,
    /** "09:30–10:00 · Camp Nou" */
    val detail: String,
)

/**
 * One row of Today's "All day" group (Today clarity, 2026-10-07): the title with its calendar under it, and whether it
 * reads like a to-do ("Check if to pay for…"), which offers "Make it a task".
 */
data class AllDayItem(
    val event: CalendarEvent,
    /**
     * "Personal" · "Fixtures" · "Personal · until Thu 8 Oct"; "until Thu 8 Oct" alone when the group's label already
     * names the calendar (all-day polish); null when there's nothing to say.
     */
    val line: String?,
    val todo: Boolean,
    /** The calendar it comes from ([CalendarRules.key]), for "Hide <calendar> from Today". */
    val calendarKey: String = CalendarRules.key(event),
    /** "Timestripe" · "Fixtures" · "Outlook" · "Google Calendar": the calendar's name in menus. */
    val calendarLabel: String = CalendarRules.label(event),
)

data class DayTimeline(
    /** "Tuesday 6 October" */
    val dateLabel: String,
    /** All-day events touching today, by title. */
    val allDay: List<CalendarEvent>,
    /** Events that have ended, folded away under [earlierLabel]. */
    val earlier: List<TimelineRow>,
    /** "3 earlier" · "1 earlier"; null when nothing has ended yet. */
    val earlierLabel: String?,
    /** What's still to come (plus planned tasks whose time has passed but aren't done), with the now line and gaps. */
    val rows: List<TimelineRow>,
    /** Open tasks for today with no time: "Anytime today". */
    val anytime: List<Task>,
    val nextEvent: UpNextEvent?,
    /** [allDay] as rows of the "All day" group at the top of the timeline. */
    val allDayItems: List<AllDayItem> = emptyList(),
    /** The group's label, shown once above its rows: "All day", or "All day · Timestripe" when they share a calendar. */
    val allDayLabel: String = AllDayRules.LABEL,
    /**
     * Today's events during work, or on an office day during the commute (before he's home, after he's left; commute
     * slice 3), still to come or on ([WorkClashRules], Fold review 2026-10-12, bug 4), first first;
     * Today's header says the first one's [WorkClash.line] in the accent.
     */
    val clashes: List<WorkClash> = emptyList(),
    /**
     * The clash Today's HEADS UP tile names: the first of [clashes] still to start, else the first (walk-through
     * 2026-12-06, A6, g5 5: the tile named the 17:00 call already under way, not the 18:30 swimming lesson before he's
     * home). Null when nothing clashes.
     */
    val headsUp: WorkClash? = clashes.firstOrNull(),
) {
    /** "Training at 16:55 while you're at work — who's taking Theo?"; null when nothing clashes. */
    val clashLine: String? get() = headsUp?.line

    /** Timed events (or booked sessions) still to come or running today. */
    val hasEventsAhead: Boolean get() = rows.any { it.kind == TimelineKind.EVENT || it.kind == TimelineKind.SESSION }

    /** Nothing timed, nothing all-day, nothing ended: the timeline section can be left out. */
    val hasTimedOrAllDay: Boolean get() = allDay.isNotEmpty() || earlier.isNotEmpty() || rows.isNotEmpty()

    /**
     * What the section holds, said in its label (Fold review 2026-10-09 07:26, item 6: on the closed Fold a work day's
     * section started at the foot of the screen, so "TODAY" sat alone over the capture bar and read as empty):
     * "1 all day · Work 09:00–17:30 · 2 events" · "At work until 17:30 · Gym 18:00" · "1 planned"; at most
     * [TimelineRules.SUMMARY_PARTS] parts, null when there's nothing ahead to name (the label is then just "Today").
     */
    val summary: String? get() = TimelineRules.summary(this)

    /** The section's label: "Today · Work 09:00–17:30 · 2 events", or "Today". */
    val sectionLabel: String get() = summary?.let { "${TimelineRules.SECTION} · $it" } ?: TimelineRules.SECTION

    /**
     * Which item carries the label, so the label never stands apart from what it heads (it rides with the first thing
     * under it): the All day group, else the "3 earlier" fold, else the first row; null when none would show.
     */
    val head: DayHead? get() = when {
        allDayItems.isNotEmpty() -> DayHead.ALL_DAY
        earlierLabel != null -> DayHead.EARLIER
        rows.isNotEmpty() -> DayHead.ROW
        else -> null
    }

    companion object {
        val EMPTY = DayTimeline("", emptyList(), emptyList(), null, emptyList(), emptyList(), null)
    }
}

/**
 * Builds Today's timeline (non-AI). Pure, unit-tested.
 *
 * - Timed events touching today and today's planned tasks merge in time order (an event that began before today is
 *   keyed at the start of the day and says "Until 10:00"); at the same minute, events come first.
 * - Events that have ended fold into "N earlier". Planned tasks never fold: until done they still need doing.
 * - The now line sits after everything that has started and before what's still to come.
 * - From now on, a free stretch of at least [MIN_GAP_MIN] minutes between things shows as "1 h 30 free" (rounded down
 *   to 5 minutes so it doesn't tick every minute). A planned task with no estimate takes [DEFAULT_TASK_MIN] minutes.
 *   When the first stretch starts now (nothing running), it is said on the now line instead of a row of its own:
 *   the now row's detail reads "1 h free until Work" (Fold review 2026-10-08: the time was said twice).
 * - The next event starting within [UP_NEXT_WINDOW_MIN] minutes is offered to Up next.
 * - Today's booked sessions still to come or on now (the Gym, [SessionRules]) sit in time order like events, "Gym · Push"
 *   with "Leave by 17:30" (or "Now · until 18:45"), and take their time out of the free gaps. Once a session is over
 *   (or answered) it leaves the timeline: Today's session card asks "Did you go?".
 * - Work hours on a work day ([WorkHours], Fold review 2026-10-08) sit in time order as one quiet "Work" row
 *   ("09:00–17:30"); they take their time out of the free gaps (an event during work makes no gap), the gap before
 *   reads "1 h free before work" and the one after "30 min free after work". Once work is over the row leaves (it
 *   isn't folded into "earlier"). Work isn't offered to Up next and doesn't count as an event ahead.
 */
/** The first item of Today's timeline section, which carries its label ([DayTimeline.head]). */
enum class DayHead { ALL_DAY, EARLIER, ROW }

object TimelineRules {
    const val SECTION = "Today"
    const val SUMMARY_PARTS = 3
    const val MIN_GAP_MIN = 30
    const val DEFAULT_TASK_MIN = 30
    const val UP_NEXT_WINDOW_MIN = 60
    private const val MIN_MS = 60_000L

    fun build(
        planned: List<Task>,
        anytime: List<Task>,
        events: List<CalendarEvent>,
        nowMs: Long,
        today: DayWindow,
        calendar: LocalCalendar,
        sessions: List<BookedSession> = emptyList(),
        /** Today's work blocks ([WorkHours.blocks]); none on a day off. */
        work: List<WorkBlock> = emptyList(),
        /** Anytime tasks still to do today, Up next's included (the now line counts them at work: "4 anytime tasks"). */
        anytimeLeft: Int = anytime.size,
        /**
         * Up next is one of the anytime tasks (walk-through 2026-11-02, A5): the now line counts the others as "3 more
         * anytime tasks", the same number as "Anytime today · 3" over the rows under it, not "4" over 3 rows.
         */
        upNextAnytime: Boolean = false,
        /** Whom Meka set for each club series ([ClubChildRules]): the clash asks "who's taking Theo?", the row names him. */
        children: Map<String, String> = emptyMap(),
        /** Today's commute bands ([CommuteRules.bands]); none unless it's an office day. */
        commute: List<CommuteBand> = emptyList(),
    ): DayTimeline {
        fun hhmm(ms: Long) = LocalClock.formatMinute(calendar.minuteOfDay(ms))

        val dayEvents = events.filter { it.overlaps(today) }
        val allDay = dayEvents.filter { it.allDay }.sortedBy { it.title }

        /**
         * [isEvent]: an event, session or work, which comes first at the same minute and takes time from gaps; events
         * and sessions fold once ended, work just leaves.
         */
        data class Item(val row: TimelineRow, val start: Long, val end: Long, val isEvent: Boolean) {
            /** Work or the commute: quiet bands that just leave once over. */
            val isWork: Boolean get() = row.kind == TimelineKind.WORK || row.kind == TimelineKind.COMMUTE
            val isCommute: Boolean get() = row.kind == TimelineKind.COMMUTE
        }
        val clashes = WorkClashRules.clashes(dayEvents, work, calendar, children, commute).associateBy { it.eventId }
        val items = buildList {
            dayEvents.filter { !it.allDay }.forEach { e ->
                val start = maxOf(e.startAtMs, today.startMs)
                val time = if (e.startAtMs < today.startMs) "Until ${hhmm(e.endAtMs)}" else "${hhmm(e.startAtMs)}–${hhmm(e.endAtMs)}"
                val detail = listOfNotNull(ClubChildRules.line(e, children, calendar), eventDetail(e)).joinToString(" · ").ifEmpty { null }
                val running = e.startAtMs <= nowMs && e.endAtMs > nowMs
                val row = TimelineRow("e-" + e.id, TimelineKind.EVENT, time, e.title, detail, null, e, running, start, clash = WorkClashRules.markWhileAhead(clashes[e.id], e.endAtMs, nowMs))
                add(Item(row, start, e.endAtMs, true))
            }
            planned.filter { it.scheduledAtMs != null && it.scheduledAtMs in today }.forEach { t ->
                val start = t.scheduledAtMs!!
                val late = LateTaskRules.isLate(t, nowMs)
                val detail = taskDetail(t, today.epochDay).let { d ->
                    if (late) listOfNotNull(LateTaskRules.sinceLabel(hhmm(start)), d).joinToString(" · ") else d
                }
                val end = start + (t.estimateMinutes ?: DEFAULT_TASK_MIN) * MIN_MS
                add(Item(TimelineRow("t-" + t.id, TimelineKind.TASK, hhmm(start), TaskTitleRules.display(t.title), detail, t, null, false, start, late = late), start, end, false))
            }
            sessions.filter { it.startMs in today && it.endMs > nowMs }.forEach { s ->
                val running = s.startMs <= nowMs
                val title = listOfNotNull(s.title, s.label).joinToString(" · ")
                val detail = if (running) "Now · until ${hhmm(s.endMs)}"
                else "Leave by ${hhmm(s.startMs - SessionRules.BUFFER_MIN * MIN_MS)}"
                val row = TimelineRow("s-" + s.habitId, TimelineKind.SESSION, "${hhmm(s.startMs)}–${hhmm(s.endMs)}", title, detail,
                    null, null, running, s.startMs, s)
                add(Item(row, s.startMs, s.endMs, true))
            }
            work.filter { it.endMs > today.startMs && it.startMs < today.endMs && it.endMs > it.startMs }.forEach { w ->
                val running = w.startMs <= nowMs && w.endMs > nowMs
                val row = TimelineRow("w-${w.startMinute}", TimelineKind.WORK, w.label, w.title,
                    if (running) "Now · until ${LocalClock.formatMinute(w.endMinute)}" else null, null, null, running, w.startMs)
                add(Item(row, w.startMs, w.endMs, true))
            }
            commute.filter { it.endMs > nowMs && it.endMs > today.startMs && it.startMs < today.endMs && it.endMs > it.startMs }.forEach { b ->
                val running = b.startMs <= nowMs && b.endMs > nowMs
                val row = TimelineRow(if (b.toWork) "c-to" else "c-home", TimelineKind.COMMUTE, b.label,
                    if (b.toWork) CommuteRules.TO_WORK_TITLE else CommuteRules.HOME_TITLE, CommuteRules.detail(b, running),
                    null, null, running, b.startMs)
                add(Item(row, b.startMs, b.endMs, true))
            }
        }.sortedWith(compareBy<Item> { it.start }.thenBy { !it.isEvent }.thenBy { it.isWork }.thenBy { it.row.title })

        val ended = items.filter { it.isEvent && !it.isWork && it.end <= nowMs }
        val endedIds = ended.map { it.row.id }.toSet()
        val live = items.filter { it.row.id !in endedIds && !(it.isWork && it.end <= nowMs) }

        val rows = buildList<TimelineRow> {
            val started = live.filter { it.start <= nowMs }
            val ahead = live.filter { it.start > nowMs }
            started.forEach { add(it.row) }
            if (items.any { !it.isWork } || live.isNotEmpty()) {
                add(TimelineRow("now", TimelineKind.NOW, hhmm(nowMs), "Now", null, null, null, false, nowMs))
            }
            // Free time counts from now, past anything still running (work included).
            val runningEnds = started.filter { it.isEvent }.map { it.end }
            var cursor = (runningEnds + nowMs).max()
            // The gap after work says so: it starts where work ended.
            var afterWork = started.any { it.isWork && !it.isCommute && it.end == cursor }
            var afterCommuteHome = started.any { it.isCommute && it.row.id == "c-home" && it.end == cursor }
            ahead.forEachIndexed { i, item ->
                val free = ((item.start - cursor) / MIN_MS).toInt()
                if (free >= MIN_GAP_MIN) {
                    val nowAt = lastIndex
                    if (i == 0 && cursor == nowMs && nowAt >= 0 && this[nowAt].kind == TimelineKind.NOW) {
                        // The free stretch starts now: say it on the now line, once ("07:57 ● 1 h free until Work").
                        val words = if (item.isCommute && item.row.id == "c-to") "${freeLabel(free)} before you leave"
                        else untilLabel(free, item.row.title)
                        this[nowAt] = this[nowAt].copy(detail = words)
                    } else {
                        val label = when {
                            item.isCommute && item.row.id == "c-to" -> "${freeLabel(free)} before you leave"
                            item.isWork && !item.isCommute -> "${freeLabel(free)} before work"
                            afterCommuteHome -> "${freeLabel(free)} at home"
                            afterWork -> "${freeLabel(free)} after work"
                            else -> freeLabel(free)
                        }
                        add(TimelineRow("gap-" + item.row.id, TimelineKind.GAP, hhmm(cursor), label, null, null, null, false, cursor))
                    }
                }
                add(item.row)
                if (item.end >= cursor) {
                    afterWork = item.isWork && !item.isCommute
                    afterCommuteHome = item.isCommute && item.row.id == "c-home"
                }
                cursor = maxOf(cursor, item.end)
            }
            // Nothing ahead while something is on (work, an event): the now line says so, instead of leaving a bare
            // line and an empty stretch above "1 done today" (Meka's 10:48 screenshots, 2026-10-09).
            val nowAt = indexOfFirst { it.kind == TimelineKind.NOW }
            // At work it reads as work, with the anytime tasks still to do (Fold review 2026-10-09 13:45, item 4).
            // Only the commute home still to come counts as nothing ahead: nothing else planned after he's home.
            if (ahead.all { it.isCommute } && started.isNotEmpty() && nowAt >= 0 && this[nowAt].detail == null) {
                val until = if (cursor > nowMs && cursor < today.endMs) hhmm(cursor) else null
                val homeBy = ahead.lastOrNull()?.end
                val atWork = started.firstOrNull { it.isWork && (it.end == cursor || it.end == ahead.firstOrNull()?.start && homeBy == cursor) }?.row?.title
                val tasksLeft = anytimeLeftLabel(anytimeLeft, upNextAnytime)
                // Found and fixing week 6, A1 (g3a 5): "Nothing else planned after 18:50" sat right above "17:30 Commute
                // home", reading as if the commute weren't planned. With only the commute home ahead and no task left,
                // the line says so in the commute's own terms; its row below gives the time ("Home about 18:50").
                val homeLast = ahead.lastOrNull()?.let { it.isCommute && it.row.id == "c-home" && it.end == cursor } == true
                this[nowAt] = this[nowAt].copy(detail = if (tasksLeft == null && homeLast && until != null) ONLY_COMMUTE_LEFT
                    else restWords(until, atWork, tasksLeft))
            }
        }

        val next = dayEvents.filter { !it.allDay && it.startAtMs > nowMs && it.startAtMs - nowMs <= UP_NEXT_WINDOW_MIN * MIN_MS }
            .minWithOrNull(compareBy<CalendarEvent> { it.startAtMs }.thenBy { it.title })
            ?.let { e ->
                val minutes = ((e.startAtMs - nowMs + MIN_MS - 1) / MIN_MS).toInt()
                val detail = listOfNotNull("${hhmm(e.startAtMs)}–${hhmm(e.endAtMs)}", e.location).joinToString(" · ")
                UpNextEvent(e, "${e.title} in ${inLabel(minutes)}", minutes, detail)
            }

        val group = AllDayRules.group(allDay, today.epochDay)
        val ahead = clashes.values.filter { c -> dayEvents.any { it.id == c.eventId && it.endAtMs > nowMs } }.sortedBy { it.startMs }
        return DayTimeline(
            dateLabel = CivilDate.longLabel(today.epochDay),
            allDay = allDay,
            allDayItems = group.items,
            allDayLabel = group.label,
            earlier = ended.map { it.row },
            earlierLabel = if (ended.isEmpty()) null else "${ended.size} earlier",
            rows = rows,
            anytime = anytime,
            nextEvent = next,
            clashes = ahead,
            headsUp = ahead.firstOrNull { it.startMs > nowMs } ?: ahead.firstOrNull(),
        )
    }

    /**
     * [DayTimeline.summary]: the all-day count, work ("Work 09:00–17:30", or "At work until 17:30" while on), the
     * events still to come or on now, booked sessions by name and start ("Gym 18:00"), then planned tasks; the first
     * [SUMMARY_PARTS] of them.
     */
    fun summary(tl: DayTimeline): String? {
        val parts = buildList {
            if (tl.allDayItems.isNotEmpty()) add("${tl.allDayItems.size} all day")
            tl.rows.filter { it.kind == TimelineKind.WORK }.forEach { w ->
                val until = "until " + w.time.substringAfter('–')
                add(when {
                    !w.running -> "${w.title} ${w.time}"
                    w.title == WorkHours.HOME_TITLE -> "Working from home $until"
                    w.title == WorkHours.AWAY_TITLE -> "Working away $until"
                    else -> "At work $until"
                })
            }
            tl.rows.count { it.kind == TimelineKind.EVENT }.takeIf { it > 0 }?.let { add(eventsPart(it, tl.earlier.isNotEmpty())) }
            tl.rows.filter { it.kind == TimelineKind.SESSION }.forEach { s ->
                add("${s.title.substringBefore(" · ")} ${s.time.substringBefore('–')}")
            }
            tl.rows.count { it.kind == TimelineKind.TASK }.takeIf { it > 0 }?.let { add("$it planned") }
        }
        return parts.take(SUMMARY_PARTS).joinToString(" · ").ifEmpty { null }
    }

    /**
     * The label's count of events still ahead (or on now): "3 events", or "3 events left" once some have ended and sit
     * folded under "2 earlier" (walk-through 2026-12-13, A1, g5a 1: "3 EVENTS" over "2 earlier" read as the day's
     * count while the Brief said "6 events" for the same Wednesday; all day, earlier and left now add up to the Brief's).
     */
    fun eventsPart(ahead: Int, someEarlier: Boolean): String =
        (if (ahead == 1) "1 event" else "$ahead events") + if (someEarlier) " $LEFT" else ""

    /** The word after the count of events still ahead once some have ended: "3 events left". */
    const val LEFT = "left"

    /**
     * The now line's words when nothing else is planned today but something is on: "Nothing else planned after 17:30"
     * (at work until 17:30), or "Nothing else planned today" when what's on runs past midnight.
     */
    fun nothingAfterLabel(until: String?): String = if (until == null) NOTHING_ELSE else "$NOTHING_ELSE_AFTER $until"

    /**
     * The now line's words when nothing timed is ahead but something is on (Fold review 2026-10-09 13:45, item 4):
     * at work just "4 anytime tasks", since the work row right above says "Work · Now · until 17:30" (Fold review
     * 2026-10-12, polish 6: say it once), or "Nothing else planned after 17:30" with none left; after an event with
     * anytime tasks left "Free after 15:00 · 2 anytime tasks"; "Nothing else planned after 15:00" / "… today" only
     * when no anytime task is left either. [until] null when what's on runs past midnight; [work] the running work
     * block's title when work is what ends last.
     */
    fun restLabel(until: String?, work: String?, anytime: Int): String =
        restWords(until, work, if (anytime > 0) anytimeLabel(anytime) else null)

    /**
     * What's left to do anytime, in the now line's words: "4 anytime tasks"; with Up next one of them, the others,
     * "3 more anytime tasks" ("1 anytime task" when Up next is the only one), so the count is the one ANYTIME TODAY
     * shows over its rows (walk-through 2026-11-02, A5). Null when none is left.
     */
    fun anytimeLeftLabel(left: Int, upNextIsOne: Boolean): String? = when {
        left <= 0 -> null
        upNextIsOne && left > 1 -> if (left == 2) "1 more anytime task" else "${left - 1} more anytime tasks"
        else -> anytimeLabel(left)
    }

    private fun restWords(until: String?, work: String?, tasks: String?): String {
        return when {
            work != null && until != null -> tasks ?: nothingAfterLabel(until)
            tasks == null -> nothingAfterLabel(until)
            until != null -> "Free after $until · $tasks"
            else -> "$NOTHING_ELSE_TIMED · $tasks"
        }
    }

    /** "1 anytime task" · "4 anytime tasks" */
    fun anytimeLabel(n: Int): String = if (n == 1) "1 anytime task" else "$n anytime tasks"
    const val NOTHING_ELSE_TIMED = "Nothing else timed"
    const val NOTHING_ELSE = "Nothing else planned today"
    const val NOTHING_ELSE_AFTER = "Nothing else planned after"
    /**
     * The now line with only the commute home still ahead and nothing after it (walk-through week 6, A1). It said "Nothing
     * else planned once you're home", read at 17:15 while still at work (walk-through 2026-12-13 A12, g5a 8).
     */
    const val ONLY_COMMUTE_LEFT = "Only the commute home left today"

    /** "45 min free" · "2 h free" · "1 h 30 free", rounded down to 5 minutes. */
    fun freeLabel(minutes: Int): String {
        val m = minutes - minutes % 5
        return when {
            m < 60 -> "$m min free"
            m % 60 == 0 -> "${m / 60} h free"
            else -> "${m / 60} h ${(m % 60).toString().padStart(2, '0')} free"
        }
    }

    /**
     * The now line's words when the free stretch starts now (Fold review 2026-10-08, item 3): "1 h free until Work" ·
     * "45 min free until Standup".
     */
    fun untilLabel(minutes: Int, next: String): String = "${freeLabel(minutes)} until $next"

    /** "25 min" · "1 h" */
    fun inLabel(minutes: Int): String = if (minutes >= 60) "${minutes / 60} h" else "$minutes min"

    private fun taskDetail(t: Task, epochDay: Long): String? = buildList {
        t.estimateMinutes?.let { add("$it min") }
        t.checklist.takeIf { it.isNotEmpty() }?.let { cl -> add("${cl.count { it.checked }}/${cl.size}") }
        t.repeatMeta(epochDay)?.let { add("↻ $it") }
    }.takeIf { it.isNotEmpty() }?.joinToString(" · ")

    /**
     * "Camp Nou · Outlook"; a row standing for the same event on several calendars lists them all: "AB1 · Personal ·
     * Kids" ([DuplicateEvents]).
     */
    fun eventDetail(e: CalendarEvent): String? {
        val source = if (e.alsoOn.isEmpty()) listOfNotNull(providerLabel(e.provider)) else e.calendarLabels
        return (listOfNotNull(e.location) + source).joinToString(" · ").ifEmpty { null }
    }

    private fun providerLabel(p: String): String? = when (p) {
        "microsoft" -> "Outlook"
        "fixtures" -> "Fixtures"
        AppointmentCalendarRules.PROVIDER -> AppointmentCalendarRules.CALENDAR
        else -> null // Google is the default calendar and needs no label
    }
}

/**
 * Today's "All day" group (Today clarity, Meka 2026-10-07: the chip row cut titles off and didn't say it scrolled).
 * Non-AI, pure, unit-tested.
 *
 * - One row each: the title, and under it the calendar's name (Google's calendar name, else "Outlook" / "Fixtures")
 *   and, for an entry running past today, "until Thu 8 Oct".
 * - At most [SHOWN] rows, then "+2 more", which unfolds the rest.
 * - The group says "All day" once, above its rows (all-day polish, Meka 2026-10-07 22:37). When every entry comes from
 *   one calendar, the label names it ("All day · Timestripe") and the rows drop the repeated caption; with calendars
 *   mixed each row keeps its own.
 * - An entry that reads like a to-do gets "Make it a task": its first word is one of [TODO_VERBS] ("Check if to pay
 *   for…", "Pay council tax", "Call the garage"), or it starts "To do", "Todo" or "Reminder". Fixtures never do.
 */
object AllDayRules {
    const val SHOWN = 3
    const val LABEL = "All day"

    /** The "All day" group: its label and rows. */
    data class Group(val label: String, val items: List<AllDayItem>)

    /** Rows for [events] (already sorted), with the calendar named once in the label when they all share one. */
    fun group(events: List<CalendarEvent>, todayEpochDay: Long): Group {
        val keys = events.map { CalendarRules.key(it) }.distinct()
        // A merged row ([DuplicateEvents]) names its calendars itself, so the label can't speak for it.
        val shared = if (keys.size == 1 && events.none { it.alsoOn.isNotEmpty() }) calendarLabel(events.first()) else null
        if (shared == null) return Group(LABEL, events.map { item(it, todayEpochDay) })
        return Group("$LABEL · $shared", events.map { item(it, todayEpochDay, showCalendar = false) })
    }

    /** First words that make an all-day entry read like something to do. Lower case. */
    val TODO_VERBS = setOf(
        "apply", "arrange", "ask", "book", "buy", "call", "cancel", "chase", "check", "collect", "confirm", "email",
        "file", "fill", "finish", "fix", "follow", "get", "order", "pay", "phone", "pick", "post", "prepare", "print",
        "register", "remember", "renew", "reply", "return", "ring", "schedule", "send", "sign", "sort", "submit",
        "text", "top", "transfer", "update",
    )

    private val PREFIXES = listOf("to do", "to-do", "todo", "reminder")

    fun item(e: CalendarEvent, todayEpochDay: Long, showCalendar: Boolean = true): AllDayItem {
        // All-day bounds are UTC midnights with an exclusive end: the last day is the one before.
        val lastDay = (e.endAtMs - 1).floorDiv(CivilDate.DAY_MS)
        val until = if (lastDay > todayEpochDay) "until ${CivilDate.shortLabel(lastDay)}" else null
        val calendars = if (e.alsoOn.isEmpty()) calendarLabel(e) else e.calendarLabels.joinToString(" · ")
        val line = listOfNotNull(if (showCalendar) calendars else null, until).joinToString(" · ").ifEmpty { null }
        return AllDayItem(e, line, !e.isFixture && looksLikeTodo(e.title))
    }

    fun looksLikeTodo(title: String): Boolean {
        val t = title.trim().trimStart('-', '*', '•', '[', ']', ' ').lowercase()
        if (PREFIXES.any { t.startsWith(it) && (t.length == it.length || !t[it.length].isLetter()) }) return true
        val first = t.takeWhile { it.isLetter() }
        return first in TODO_VERBS
    }

    /** The rows to show: all of them when [open] or when there are no more than [SHOWN]; else the first [SHOWN]. */
    fun shown(items: List<AllDayItem>, open: Boolean): List<AllDayItem> =
        if (open || items.size <= SHOWN) items else items.take(SHOWN)

    /** "+2 more" while folded; null when everything is shown. */
    fun moreLabel(items: List<AllDayItem>, open: Boolean): String? =
        if (open || items.size <= SHOWN) null else "+${items.size - SHOWN} more"

    private fun calendarLabel(e: CalendarEvent): String? = when {
        e.isFixture -> "Fixtures"
        CalendarRules.name(e) != null -> CalendarRules.name(e)
        e.provider == "microsoft" -> "Outlook"
        else -> null
    }
}
