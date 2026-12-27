package os.meka.core.domain

/**
 * Study plan, slice 2b part 1 (the board: "the Study plan's auto-schedule fills the days he hasn't planned, never
 * moving ones he set by hand"): lessons he hasn't planned are suggested for his next study sessions, in course order,
 * as many as each session's time holds.
 *
 * Nothing is written: the suggestion is worked out on each device from the same synced lessons, courses and calendar,
 * so the Fold and the Mac agree, a lesson not done simply moves on to the next session, and a lesson he plans by hand
 * (Plan for…) is his and never moves. A suggested lesson shows on the course ("Tomorrow · suggested"), on Today, in the
 * Tomorrow sheet and on the Week board like a planned one.
 *
 * Sessions come from his calendar's "Study…" events in the next [HORIZON] days (matched to a course by the words of its
 * name; an event that names none goes to the first course with lessons left), each holding its own length. With no
 * such event, from the times he picked in YOUR PLAN: Train mornings on office days (three a week at most), Thursday
 * after work, Saturday morning, Evenings on Monday and Wednesday, Nights on Tuesday and Sunday, each a session long.
 */
data class StudySession(
    val day: Long, val mins: Int, val courseId: String,
    /** Slice 2b part 2: when it starts (minute of the day; null for an all-day event) and what it is ("Train morning", the event's title). */
    val startMin: Int? = null,
    val label: String? = null,
)

object StudyAutoRules {
    /** Sessions are looked for from today to this many days ahead. */
    const val HORIZON = 14
    const val SUGGESTED = "suggested"
    const val FROM_CALENDAR = "from your calendar"
    const val FROM_SLOTS = "from the times you picked"

    /** The weekdays (ISO, Monday = 1) each picked time falls on when the calendar has no study sessions. */
    private val SLOT_DAYS = mapOf(
        "thu" to setOf(4), "sat" to setOf(6), "eve" to setOf(1, 3), "night" to setOf(2, 7),
    )
    private const val TRAIN_PER_WEEK = 3
    /** Slice 2b part 2: when each picked time starts (the mockup's times) and what THIS WEEK calls it. */
    private val SLOT_START = mapOf("train" to 7 * 60 + 45, "thu" to 16 * 60, "sat" to 9 * 60, "eve" to 20 * 60 + 30, "night" to 22 * 60)
    internal val SLOT_LABEL = mapOf(
        "train" to "Train morning", "thu" to "After work", "sat" to "Saturday morning", "eve" to "Evening", "night" to "Night",
    )

    /** Whether an event is a study session: its title starts with "Study" ("Study · Data analytics", "Study: SQL"). */
    fun isStudy(title: String): Boolean {
        val t = title.trim()
        if (!t.startsWith("study", ignoreCase = true)) return false
        return t.length == 5 || !t[5].isLetter()
    }

    private fun words(s: String): Set<String> =
        s.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 3 && it != "study" }.toSet()

    /** The course an event's title names (most words in common), else null. */
    fun courseFor(title: String, courses: List<StudyCourse>): String? {
        val w = words(title)
        if (w.isEmpty()) return null
        return courses.map { it to (words(it.title) intersect w).size }.filter { it.second > 0 }
            .maxByOrNull { it.second }?.first?.id
    }

    /**
     * The study sessions from [today] for [HORIZON] days: his calendar's "Study…" events ([dayOf] turns an event's start
     * into its day) when there are any, else each course's picked times ([office] says whether a day is an office day).
     * The second value is true when they came from the calendar.
     */
    fun sessions(
        courses: List<StudyCourse>, lessons: List<StudyLesson>, events: List<CalendarEvent>, today: Long,
        dayOf: (Long) -> Long, office: (Long) -> Boolean, minuteOf: (Long) -> Int? = { null },
    ): Pair<List<StudySession>, Boolean> {
        val left = courses.filter { c -> lessons.any { it.courseId == c.id && !it.done } }
        if (left.isEmpty()) return emptyList<StudySession>() to false
        val last = today + HORIZON - 1
        val study = events.filter { isStudy(it.title) }
            .map { it to dayOf(it.startAtMs) }.filter { it.second in today..last }
            .sortedWith(compareBy<Pair<CalendarEvent, Long>> { it.second }.thenBy { it.first.startAtMs }.thenBy { it.first.id })
        if (study.isNotEmpty()) {
            val first = left.first()
            return study.map { (e, day) ->
                val course = courseFor(e.title, left)?.let { id -> left.first { it.id == id } } ?: first
                val mins = if (e.allDay) course.sessionMins ?: StudyRules.DEFAULT_SESSION
                else ((e.endAtMs - e.startAtMs) / 60_000L).toInt().coerceIn(StudyRules.MIN_SESSION, StudyRules.MAX_SESSION)
                StudySession(day, mins, course.id, if (e.allDay) null else minuteOf(e.startAtMs), e.title.trim().take(60).ifEmpty { null })
            } to true
        }
        val out = mutableListOf<StudySession>()
        for (c in left) {
            if (c.slots.isEmpty()) continue
            val mins = c.sessionMins ?: StudyRules.DEFAULT_SESSION
            // Walk-through 2026-11-22 g4b 5: "2 sessions a week · you need 2" over lessons suggested for Thu, Fri and
            // Sat; with a finish date a week (Monday to Sunday) books only the sessions the plan says it takes.
            val booked = StudyRules.booked(StudyRules.planInput(c, lessons.filter { it.courseId == c.id }, today))
            val trainsInWeek = mutableMapOf<Long, Int>()
            val inWeek = mutableMapOf<Long, Int>()
            for (day in today..last) {
                val dow = CivilDate.isoDayOfWeek(day)
                val week = day - (dow - 1)
                val todays = mutableListOf<StudySession>()
                if ("train" in c.slots && office(day)) {
                    val n = trainsInWeek[week] ?: 0
                    if (n < TRAIN_PER_WEEK) { trainsInWeek[week] = n + 1; todays += slotSession(day, mins, c.id, "train") }
                }
                for ((key, days) in SLOT_DAYS) if (key in c.slots && dow in days) todays += slotSession(day, mins, c.id, key)
                for (s in todays.sortedBy { it.startMin ?: 0 }) {
                    val n = inWeek[week] ?: 0
                    if (booked != null && n >= booked) break
                    inWeek[week] = n + 1; out += s
                }
            }
        }
        return out.sortedWith(compareBy<StudySession> { it.day }.thenBy { it.startMin ?: 0 }) to false
    }

    private fun slotSession(day: Long, mins: Int, courseId: String, key: String) =
        StudySession(day, mins, courseId, SLOT_START[key], SLOT_LABEL[key])

    /**
     * [lessons] with the unplanned ones he hasn't done given a day ([StudyLesson.suggested]): each course's in course
     * order, into its [sessions] by day, as many as a session's minutes hold (a lesson that doesn't say counts as the
     * course's average, else a session; a session always takes one). Lessons he planned for a session's day use its time
     * first. A lesson he ticked today that had no day counts on today when today has a session for its course.
     */
    fun suggest(
        courses: List<StudyCourse>, lessons: List<StudyLesson>, sessions: List<StudySession>, today: Long,
        doneDay: (Long) -> Long,
    ): List<StudyLesson> {
        if (sessions.isEmpty()) return lessons
        val given = mutableMapOf<String, Long>()
        val parts = mutableMapOf<String, List<StudyPart>>()
        for (c in courses) {
            val mine = lessons.filter { it.courseId == c.id }
            val mineSessions = sessions.filter { it.courseId == c.id }
            if (mineSessions.isEmpty()) continue
            val known = mine.mapNotNull { it.mins }
            val avg = if (known.isEmpty()) null else (known.sum() + known.size / 2) / known.size
            fun len(l: StudyLesson) = l.mins ?: avg ?: c.sessionMins ?: StudyRules.DEFAULT_SESSION
            // Each day's time, less what he planned by hand for it (and what he ticked today with no day).
            val room = mineSessions.groupBy { it.day }.mapValues { (_, s) -> s.sumOf { it.mins } }.toMutableMap()
            val count = mineSessions.groupBy { it.day }.mapValues { 0 }.toMutableMap()
            for (l in mine) {
                val day = l.plannedDay ?: continue
                if (day !in room || (l.done && l.doneAtMs?.let(doneDay) != day)) continue
                room[day] = room.getValue(day) - len(l); count[day] = count.getValue(day) + 1
            }
            if (today in room) for (l in mine) {
                if (l.plannedDay != null || !l.done || l.doneAtMs?.let(doneDay) != today) continue
                given[l.id] = today
                room[today] = room.getValue(today) - len(l); count[today] = count.getValue(today) + 1
            }
            val queue = ArrayDeque(mine.filter { !it.done && it.plannedDay == null })
            val days = room.keys.sorted()
            for ((i, day) in days.withIndex()) {
                while (queue.isNotEmpty()) {
                    val l = queue.first()
                    val need = len(l)
                    val fits = need <= room.getValue(day)
                    if (!fits && (count.getValue(day) > 0 || room.getValue(day) <= 0)) break
                    queue.removeFirst()
                    given[l.id] = day
                    count[day] = count.getValue(day) + 1
                    if (fits) { room[day] = room.getValue(day) - need; continue }
                    // Walk-through 2026-12-27 A3 (g10 1): "Pivot tables · Thu 07:45 · 1 h" booked into a 45 min session.
                    // A lesson longer than its session fills it and carries on into the next sessions, so no session
                    // holds more than its time (past the sessions found, the rest waits for the next ones).
                    var left = need
                    val p = mutableListOf<StudyPart>()
                    for (d in days.drop(i)) {
                        val r = room.getValue(d)
                        if (r <= 0) continue
                        val take = minOf(r, left)
                        p += StudyPart(d, take)
                        room[d] = r - take
                        if (d != day) count[d] = count.getValue(d) + 1
                        left -= take
                        if (left == 0) break
                    }
                    parts[l.id] = p
                }
                if (queue.isEmpty()) break
            }
        }
        if (given.isEmpty()) return lessons
        return lessons.map { l -> given[l.id]?.let { l.copy(plannedDay = it, suggested = true, parts = parts[l.id].orEmpty()) } ?: l }
    }

    /** A suggested lesson's chip: "Tomorrow · suggested", "Thu 29 Oct · suggested". */
    fun chip(day: Long, today: Long): String = "${StudyRules.plannedLabel(day, today)} · $SUGGESTED"

    /**
     * The plan card's line for one course: "5 lessons suggested for your next 3 sessions · Thu, Sat, Mon · from your
     * calendar"; null when nothing is suggested.
     */
    fun line(courseId: String, lessons: List<StudyLesson>, fromCalendar: Boolean, allSessions: List<StudySession> = emptyList()): String? {
        val mine = lessons.filter { it.courseId == courseId && it.suggested && !it.done }
        if (mine.isEmpty()) return null
        // Walk-through 2026-12-27 A3: a lesson that carries on into the next session takes that session too.
        val days = (mine.mapNotNull { it.plannedDay } + mine.flatMap { l -> l.parts.map { it.day } }).distinct().sorted()
        // Walk-through 2026-11-08 A9: "Mon, Wed, Mon, …" named next week's Monday like this one's. Walk-through 2026-11-22
        // g4b 6: "Wed, Mon, Wed 28 Oct" mixed bare days with a date; when the days named run into a second week, each
        // carries its date ("Wed 21 Oct, Mon 26 Oct, Wed 28 Oct, …").
        val shown = days.take(3)
        val dated = shown.last() - shown.first() >= 7
        val names = shown.map { if (dated) CivilDate.shortLabel(it) else LocalClock.DAY_SHORT[CivilDate.isoDayOfWeek(it) - 1] } +
            listOfNotNull("…".takeIf { days.size > 3 })
        val n = mine.size
        val what = if (n == 1) "1 lesson suggested" else "$n lessons suggested"
        val sessions = if (days.size == 1) "your next session" else "your next ${days.size} sessions"
        val line = "$what for $sessions · ${names.joinToString(", ")} · ${if (fromCalendar) FROM_CALENDAR else FROM_SLOTS}"
        return over(courseId, lessons, fromCalendar, allSessions)?.let { "$line. $it" } ?: line
    }

    /**
     * Walk-through 2026-11-15 A19 (Study's sums): "about 4½ h left" in 5 lessons beside "5 lessons suggested for your
     * next 5 sessions" at 45 min didn't add up (five 45 min sessions are 3¾ h): a lesson longer than a whole session
     * fills that session and carries on into the next ([suggest]). The line says which, and what fits them all:
     * "Pivot tables is longer than a 45 min session: 1 h sessions fit every lesson.", "Pivot tables and 2 more are
     * "longer than a 45 min session, so they carry on into the next sessions." From his calendar: "… longer than its
     * session in your calendar, so it carries on into the next session." Null when every suggested lesson fits its
     * day's session (or [sessions] are unknown).
     */
    fun over(courseId: String, lessons: List<StudyLesson>, fromCalendar: Boolean, sessions: List<StudySession>): String? =
        overParts(courseId, lessons, fromCalendar, sessions)?.first

    /**
     * Walk-through 2026-12-01 A15 (g4b 6): the line said "1 h sessions fit every lesson" with no way to take it there.
     * The session length [over] names as fitting every lesson, for the card's quiet "Use 1 h sessions"; null when the
     * line names none (every lesson fits, the sessions are his calendar's, or no choice is long enough).
     */
    fun fitsAll(courseId: String, lessons: List<StudyLesson>, fromCalendar: Boolean, sessions: List<StudySession>): Int? =
        overParts(courseId, lessons, fromCalendar, sessions)?.second

    /**
     * The card's action taking the plan to [mins]-minute sessions. Week 8, A15: it says why itself, since the sentence
     * that did ([over]) is behind the page's ⓘ.
     */
    fun useLabel(mins: Int): String = "Use ${StudyRules.minsLabel(mins)} sessions to fit every lesson"

    /** What a tap on [useLabel] did: "Each session is 1 h now". */
    fun usedLine(mins: Int): String = "Each session is ${StudyRules.minsLabel(mins)} now"

    private fun overParts(courseId: String, lessons: List<StudyLesson>, fromCalendar: Boolean, sessions: List<StudySession>): Pair<String, Int?>? {
        val mine = sessions.filter { it.courseId == courseId }
        if (mine.isEmpty()) return null
        val room = mine.groupBy { it.day }.mapValues { (_, s) -> s.sumOf { it.mins } }
        val course = lessons.filter { it.courseId == courseId }
        val known = course.mapNotNull { it.mins }
        val avg = if (known.isEmpty()) null else (known.sum() + known.size / 2) / known.size
        val sessionMins = mine.first().mins
        fun len(l: StudyLesson) = l.mins ?: avg ?: sessionMins
        val long = StudyRules.courseOrder(course).flatten()
            .filter { l -> l.suggested && !l.done && l.plannedDay?.let { room[it] }?.let { len(l) > it } == true }
        if (long.isEmpty()) return null
        val who = when (long.size) {
            1 -> "${long[0].title} is"
            2 -> "${long[0].title} and ${long[1].title} are"
            else -> "${long[0].title} and ${long.size - 1} more are"
        }
        // Walk-through 2026-12-27 A3: such a lesson now carries on into the next session ([suggest]), and the line says so.
        val runs = if (long.size == 1) "it carries on into the next session" else "they carry on into the next sessions"
        if (fromCalendar) return "$who longer than ${if (long.size == 1) "its session" else "their sessions"} in your calendar, so $runs." to null
        val longest = course.filter { !it.done }.maxOf { len(it) }
        val fitsAll = StudyRules.SESSION_CHOICES.firstOrNull { it > sessionMins && it >= longest }
        val head = "$who longer than a ${StudyRules.minsLabel(sessionMins)} session"
        return if (fitsAll != null) "$head: ${StudyRules.minsLabel(fitsAll)} sessions fit every lesson." to fitsAll else "$head, so $runs." to null
    }
}

/** Slice 2b part 2: where a THIS WEEK row is. */
enum class StudyWeekState { START, ON, DONE }

/**
 * One row of a course's THIS WEEK card (mockup): "Today" · "07:45", "Pivot tables + 1 more · 1 h 15", "Train morning",
 * and its button: Start, then Done once started (ticks its lessons), and a quiet Done once they're all ticked. [key]
 * names the day's sessions of that course ([StudyWeekRules.key]); [lessonIds] are what Done ticks. A day with nothing
 * left to put in it is a catch-up ([catchUp], no button).
 */
data class StudyWeekRow(
    val key: String,
    val day: Long,
    val dayLabel: String,
    val time: String?,
    val lessons: String,
    /** Where it is: "Train morning", the event's title, or [StudyWeekRules.CATCH_UP_LINE]. */
    val place: String,
    val lessonIds: List<String>,
    val state: StudyWeekState,
    val button: String?,
    /** "Started 14:05" while it's on. */
    val note: String?,
    val catchUp: Boolean,
    val spoken: String,
    /** Slice 2b rest: when it starts (minute of the day; null for an all-day event) and how long it lasts, for the nudge. */
    val startMin: Int? = null,
    val mins: Int = 0,
    /** Where it is without the session's length ([place] may add "· 1 h session"), for the nudge's one line. */
    val where: String = place,
    /**
     * Walk-through 2026-12-20 A5 (g08 3): what the row's first line draws: the lessons without their length
     * ("Welcome and setup"), so a lesson's name keeps its line in the narrow column beside the day and Start; a
     * catch-up keeps its short "Catch-up · 45 min".
     */
    val title: String = lessons,
    /** The second line: the length, then where ("30 min · Evening", "45 min · Train morning"). */
    val sub: String = place,
) {
    /**
     * Walk-through 2026-12-20 A5 (g08 3): on the cover the day column left the lesson's name a third of the row, so
     * "Welcome and / setup · 30 min / Evening · 1 h session" took three lines; there the day and time lead the second
     * line instead ("Today 20:30 · 30 min · Evening") and the name has the row's width.
     */
    val compactSub: String get() = listOfNotNull(listOfNotNull(dayLabel, time).joinToString(" "), sub).joinToString(" · ")
}

/**
 * Study plan, slice 2b part 2 (the board: "Start/Done on a session ticking its lessons"; mockup's THIS WEEK): a course's
 * study sessions from today for a week, each day's with the lessons planned or suggested for it. Start marks it on
 * (kept on that device only: a session lasts under an hour); Done ticks its lessons not yet done, and one done ahead of
 * its day is planned for today, where it was done, so the later session takes the next lessons. Nothing else is stored.
 */
object StudyWeekRules {
    const val LABEL = "This week"
    /**
     * Walk-through 2026-12-01 A15 (g4b 5): the card runs seven days from today, so from Tuesday on it holds next week's
     * Monday; it is then called "Next 7 days", never "This week" over a day of next week.
     */
    const val NEXT_DAYS = "Next 7 days"
    const val START = "Start"
    const val DONE = "Done"
    const val CATCH_UP = "Catch-up"
    const val CATCH_UP_LINE = "Nothing left to put in it"
    const val DONE_WORD = "done"
    /** "Pivot tables, part 1 of 2": a lesson longer than its session, on each session it takes. */
    const val PART = "part"
    const val DAYS = 7
    /** Walk-through 2026-12-20 A5 (g08 3): a card narrower than this (the cover) puts the day on the second line. */
    const val COMPACT_BELOW_DP = 360

    fun key(courseId: String, day: Long): String = "$courseId:$day"

    /** The card's heading: [LABEL] while every row is in this week (to Sunday), else [NEXT_DAYS]. */
    fun label(rows: List<StudyWeekRow>, today: Long): String {
        val sunday = today + (7 - CivilDate.isoDayOfWeek(today))
        return if (rows.any { it.day > sunday }) NEXT_DAYS else LABEL
    }

    /** The day a [key] names, or null. */
    fun dayOf(key: String): Long? = key.substringAfterLast(':', "").toLongOrNull()

    /** The course a [key] names, or null. */
    fun courseOf(key: String): String? = key.substringBeforeLast(':', "").ifEmpty { null }

    /**
     * The rows for [courseId]: its [sessions] from [today] for [DAYS] days, one row a day (the earliest start, the
     * minutes together), with the lessons ([lessons] as [StudyAutoRules.suggest] gave them) planned for that day; done
     * ones only when ticked that day ([doneDay]). [started] holds when each key was started ([timeOf] says it).
     */
    fun rows(
        courseId: String, lessons: List<StudyLesson>, sessions: List<StudySession>, today: Long,
        started: Map<String, Long>, doneDay: (Long) -> Long, timeOf: (Long) -> String,
    ): List<StudyWeekRow> {
        val mine = sessions.filter { it.courseId == courseId && it.day in today until today + DAYS }
        if (mine.isEmpty()) return emptyList()
        val course = lessons.filter { it.courseId == courseId }
        val known = course.mapNotNull { it.mins }
        val avg = if (known.isEmpty()) null else (known.sum() + known.size / 2) / known.size
        val ordered = StudyRules.courseOrder(course).flatten()
        return mine.groupBy { it.day }.entries.sortedBy { it.key }.map { (day, s) ->
            // Walk-through 2026-12-27 A3 (g10 1): a lesson longer than its session is on each day it has a part
            // ([StudyLesson.parts]) with that part's minutes, and Done ticks it only on the day it finishes.
            val on = ordered.filter { l ->
                if (l.parts.isNotEmpty() && !l.done) l.parts.any { it.day == day }
                else l.plannedDay == day && (!l.done || l.doneAtMs?.let(doneDay) == day)
            }
            fun minsOn(l: StudyLesson): Int = l.parts.firstOrNull { it.day == day && !l.done }?.mins ?: l.mins ?: avg ?: s.sumOf { it.mins }
            // A lesson whose rest falls past the sessions found has parts that don't add up to it: "part 1", no "of".
            fun whole(l: StudyLesson): Boolean = l.parts.sumOf { it.mins } >= (l.mins ?: avg ?: 0)
            fun nameOn(l: StudyLesson): String {
                if (l.done || l.parts.isEmpty() || (l.parts.size == 1 && whole(l))) return l.title
                val i = l.parts.indexOfFirst { it.day == day }
                return if (whole(l)) "${l.title}, $PART ${i + 1} of ${l.parts.size}" else "${l.title}, $PART ${i + 1}"
            }
            val ticks = on.filter { l -> !l.done && (l.parts.isEmpty() || (l.parts.last().day == day && whole(l))) }
            val k = key(courseId, day)
            val allDone = on.isNotEmpty() && on.all { it.done }
            val state = when {
                allDone -> StudyWeekState.DONE
                k in started -> StudyWeekState.ON
                else -> StudyWeekState.START
            }
            val dayLabel = if (day == today) StudyRules.TODAY else LocalClock.DAY_SHORT[CivilDate.isoDayOfWeek(day) - 1]
            val startMin = s.mapNotNull { it.startMin }.minOrNull()
            val time = startMin?.let { LocalClock.formatMinute(it) }
            val sessionMins = s.sumOf { it.mins }
            val mins = if (on.isEmpty()) sessionMins else on.sumOf { minsOn(it) }
            val what = when (on.size) {
                0 -> CATCH_UP
                1 -> nameOn(on.first())
                else -> "${nameOn(on.first())} + ${on.size - 1} more"
            }
            // Walk-through 2026-12-20 A3 (g08 1): "Today 07:45 · Welcome and setup + 2 more · 2 h" in a 45 min Train
            // morning read as a 2 h plan for the module he'd already finished; a day whose lessons are all ticked says
            // they're done, not a length its session can't hold.
            val lessonsLine = if (allDone) "$what · $DONE_WORD" else "$what · ${StudyRules.minsLabel(mins)}"
            val where = s.mapNotNull { it.label }.distinct().joinToString(" · ").ifEmpty { "Study" }
            // Walk-through 2026-12-01 A15 (g4b 5): "Each session 1 h" picked, and the row said only "Welcome and setup ·
            // 30 min" (the next lesson, 45 min, doesn't fit what's left), so it read as if the choice were ignored. A
            // session from the times he picked that its lessons don't fill says its length: "Evening · 1 h session".
            val picked = s.all { it.label != null && it.label in StudyAutoRules.SLOT_LABEL.values }
            val place = when {
                on.isEmpty() -> CATCH_UP_LINE
                allDone -> where
                picked && mins < sessionMins -> "$where · ${StudyRules.minsLabel(sessionMins)} session"
                else -> where
            }
            // Walk-through 2026-12-20 A5 (g08 3): "Welcome and / setup · 30 min / Evening · 1 h session" took three lines
            // beside Start; the length moves down to the place line, and that line no longer adds "1 h session" (g08 2:
            // under a 30 min lesson it read as a mistake; the plan's "Each session 1 h" sits just above).
            val title = if (on.isEmpty()) lessonsLine else what
            val sub = when {
                on.isEmpty() -> CATCH_UP_LINE
                // Walk-through 2026-12-27 A3 (g10 1): "Welcome and setup + 2 more" ticked today (about 2 h) sat under
                // a 45 min Train morning as if it held them; more than the session says how long they took that day.
                allDone && mins > sessionMins -> "${StudyRules.minsLabel(mins)} $DONE_WORD ${if (day == today) "today" else "that day"}"
                allDone -> where
                else -> "${StudyRules.minsLabel(mins)} · $where"
            }
            val note = started[k]?.takeIf { state == StudyWeekState.ON }?.let { "Started ${timeOf(it)}" }
            val button = when {
                on.isEmpty() -> null
                state == StudyWeekState.START -> START
                // Only the first part of a long lesson: nothing to tick until the session it finishes in.
                ticks.isEmpty() && !allDone -> null
                else -> DONE
            }
            val spoken = listOfNotNull(
                CivilDate.longLabel(day).takeIf { day != today } ?: "Today", time, lessonsLine.replace(" · ", ", "), place.takeIf { on.isNotEmpty() },
                note, // a done day says "done" in its lessons line
            ).joinToString(", ")
            StudyWeekRow(
                k, day, dayLabel, time, lessonsLine, place, ticks.map { it.id }, state, button, note,
                catchUp = on.isEmpty(), spoken = spoken, startMin = startMin, mins = mins,
                where = if (on.isEmpty()) CATCH_UP_LINE else where,
                title = title, sub = sub,
            )
        }
    }

    /** What Done says: "Ticked “Pivot tables”", "Ticked 3 lessons"; with the row's [day] ahead, "· done ahead of Thu". */
    fun doneSaid(titles: List<String>, day: Long, today: Long): String {
        val what = if (titles.size == 1) "Ticked “${titles.first()}”" else "Ticked ${titles.size} lessons"
        return if (day > today) "$what · done ahead of ${LocalClock.DAY_SHORT[CivilDate.isoDayOfWeek(day) - 1]}" else what
    }

    const val NOTHING_TO_TICK = "Nothing left to tick in that session"
}
