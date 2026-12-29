package os.meka.core.domain

import os.meka.core.sync.EntitySnapshot
import os.meka.core.sync.FieldValue
import os.meka.core.sync.Replica
import os.meka.core.sync.fv

/**
 * Weekly review (build plan M1, ADR-013), non-AI: a look back at one Monday–Sunday week — what got done, how the
 * habits went, fasts, what closed on your lists, what is still open — then the week ahead, and the north-star
 * numbers. Everything is counted from what MEKA already stores; nothing is inferred from free text and nothing is
 * changed except "Done reviewing", which is stored on one `context_mode` entity with the fixed id [ENTITY_ID] (the
 * week's Monday as an epoch day, and when), plain last-writer-wins, so reviewing on the Mac shows on the Fold too.
 *
 * Which week opens first: from Thursday the week in progress, Monday to Wednesday the week just gone (the usual
 * time for a review is Sunday evening or Monday morning). The screen can step back [ReviewRules.MAX_WEEKS_BACK]
 * weeks.
 */
object ReviewFields {
    /** The Monday (local epoch day) of the last week marked "Done reviewing". */
    const val REVIEWED_WEEK = "reviewedWeek"
    const val REVIEWED_AT = "reviewedAtMs"
    /** Weekly reflection, slice 3: the card's Sunday start, minutes after midnight (on [ReviewRules.TIME_ENTITY_ID]). */
    const val START_MIN = "startMinute"
    /** Weekly reflection, slice 4: "Later tonight" — the card's week (a Monday) and when it comes back, on [WeeklyReview.ENTITY_ID]. */
    const val LATER_WEEK = "laterWeek"
    const val LATER_UNTIL = "laterUntilMs"
}

/** A number at the top of the review; it counts up on appear. */
data class ReviewTile(val label: String, val value: Int, val detail: String?)

/** A task finished in the week. */
data class ReviewDone(val id: String, val title: String, val dayLabel: String)

data class ReviewHabit(
    val id: String,
    val title: String,
    val done: Int,
    /** The week's target (pro rata in the week the habit was added). */
    val target: Int,
    val met: Boolean,
    /** Monday..Sunday. */
    val days: List<Boolean>,
    /** "5 of 7 · met" */
    val line: String,
)

data class ReviewGoal(val id: String, val title: String, val progressPct: Int, val line: String)

/** Something still open from the week: planned or due in it and not done. */
data class ReviewOpen(val id: String, val title: String, val detail: String)

/** One north-star metric (ADR-013). [value] is null while MEKA can't count it yet; [line] then says when it will. */
data class NorthStarMetric(val key: String, val label: String, val value: String?, val line: String)

data class WeeklyReviewView(
    /** The week's Monday (local epoch day). */
    val weekStart: Long,
    /** 0 is the week in progress, -1 last week, and so on. */
    val offset: Int,
    /** "This week", "Last week", "Week of 21 Sep". */
    val title: String,
    /** "Mon 5 – Sun 11 Oct" */
    val rangeLabel: String,
    val isCurrent: Boolean,
    val canGoBack: Boolean,
    val canGoForward: Boolean,
    val tiles: List<ReviewTile>,
    /** "3 more done than the week before" / "the same as the week before"; null with nothing to compare. */
    val comparedLine: String?,
    val done: List<ReviewDone>,
    /** Finished tasks not listed in [done]. */
    val doneMore: Int,
    val habits: List<ReviewHabit>,
    /** "2 of 3 habits met their week"; null with no habits. */
    val habitsLine: String?,
    val goals: List<ReviewGoal>,
    /** "4 fasts · average 16 h 10 m · 3 reached the goal"; null with none. */
    val fastingLine: String?,
    /** "2 things you were waiting for arrived", "1 decision made", "1 renewal or bill dealt with". */
    val listsLines: List<String>,
    val stillOpen: List<ReviewOpen>,
    val stillOpenMore: Int,
    /** "Ahead · next week", or "Ahead · this week" when reviewing last week; null when the following week is past. */
    val aheadTitle: String?,
    /** "3 events · 2 tasks planned · 1 renewal due · 1 decision to review · 2 to chase". */
    val aheadLines: List<String>,
    val northStar: List<NorthStarMetric>,
    val reviewed: Boolean,
    /** "Reviewed Sun 11 Oct at 18:42"; null until reviewed. */
    val reviewedLine: String?,
    /** The Sunday-evening card in Today (and its heads-up), for the week that is ending or just ended. */
    val card: ReviewCard = ReviewCard.NONE,
    /**
     * The north-star rows never counted yet, said once under the counted ones ([NorthStarRules.split]); [northStar]
     * then holds only rows with something to say. Null when every row is counted.
     */
    val northStarPendingLine: String? = null,
) {
    companion object {
        val EMPTY = WeeklyReviewView(
            weekStart = 0, offset = 0, title = "This week", rangeLabel = "", isCurrent = true, canGoBack = false, canGoForward = false,
            tiles = emptyList(), comparedLine = null, done = emptyList(), doneMore = 0, habits = emptyList(), habitsLine = null,
            goals = emptyList(), fastingLine = null, listsLines = emptyList(), stillOpen = emptyList(), stillOpenMore = 0,
            aheadTitle = null, aheadLines = emptyList(), northStar = emptyList(), reviewed = false, reviewedLine = null,
            northStarPendingLine = NorthStarRules.split(ReviewRules.NORTH_STAR_PENDING).pendingLine,
        )
    }
}

/**
 * The weekly review's card in Today: offered from Sunday evening ([ReviewRules.CARD_START_MIN]) through Monday until
 * that week is reviewed on either device. Its heads-up goes out when the card starts ([NoticeSources]).
 */
data class ReviewCard(
    /** Show the card in Today now. */
    val offered: Boolean,
    /** The week it is about: Monday's epoch day (0 for [NONE]). On a Monday that is last week, otherwise this week. */
    val weekStart: Long,
    /** The review offset that week has today (0 or -1), for opening the Review tab on it. */
    val offset: Int,
    /** That week has been reviewed already. */
    val reviewed: Boolean,
    /** "Review your week" (Sunday) or "Review last week" (Monday). */
    val title: String,
    /** "12 done · 3 of 4 habits met · 2 still open"; empty outside the card's window (kept while put off). */
    val line: String,
    /** Weekly reflection, slice 3: when on Sunday the card (and its heads-up) starts, minutes after midnight. */
    val startMinute: Int = ReviewRules.CARD_START_MIN,
    /**
     * Weekly reflection, slice 4: when "Later tonight" puts it back (epoch ms), 0 when it wasn't put off. While that is
     * still ahead the card is not [offered] and the heads-up waits for it.
     */
    val laterUntilMs: Long = 0,
    /** "Later tonight" can be offered now (Sunday, at least a quarter of an hour before 22:00), on the card and its heads-up. */
    val laterOffered: Boolean = false,
) {
    companion object {
        val NONE = ReviewCard(offered = false, weekStart = 0, offset = 0, reviewed = false, title = "", line = "")
    }
}

/** Pure rules, unit-tested without a replica. */
object ReviewRules {
    /**
     * Walk-through 2026-11-22, A18 g4b 14: the same slot says the same thing on a quiet week and a busy one. The week
     * after the one reviewed is always "Ahead", then which week it is; fasting and what closed in Lists are their own
     * sections, so "1 decision made" never sits under a Fasting heading; the finish control keeps its words once done.
     */
    const val AHEAD_NEXT_WEEK = "Ahead · next week"
    const val AHEAD_THIS_WEEK = "Ahead · this week"
    const val FASTING_TITLE = "Fasting"
    const val LISTS_TITLE = "From your lists"
    const val DONE_REVIEWING = "Done reviewing"
    /** The finish control once the week is reviewed: the same words with the check, no longer a button. */
    const val DONE_REVIEWING_MARK = "✓ Done reviewing"

    const val DONE_TITLE = "Done"
    const val HABITS_TITLE = "Habits"
    const val GOALS_TITLE = "Goals"
    const val STILL_OPEN_TITLE = "Still open"
    const val NORTH_STAR_TITLE = "North star"

    /**
     * Walk-through 2026-12-20 A11 (g06 5, g05 9: Review's rows sat loose on the page, Still open, Ahead, North star and
     * the reflections among them, while its tiles, reflection and wins are cards): each section under the wins is its
     * label over one raised card holding all its rows (and its "and N more"), and "Your reflections" with its weeks is
     * one raised card too. The card is padded [SECTION_CARD_PAD_DP] all round.
     */
    const val SECTIONS_IN_CARDS = true
    const val JOURNAL_IN_CARD = true
    const val SECTION_CARD_PAD_DP = 16

    /** The sections drawn as cards on [v], in page order: Done and North star always, the rest when they've rows. */
    fun cardSections(v: WeeklyReviewView): List<String> = buildList {
        add(DONE_TITLE)
        if (v.habits.isNotEmpty()) add(HABITS_TITLE)
        if (v.goals.isNotEmpty()) add(GOALS_TITLE)
        if (v.fastingLine != null) add(FASTING_TITLE)
        if (v.listsLines.isNotEmpty()) add(LISTS_TITLE)
        if (v.stillOpen.isNotEmpty()) add(STILL_OPEN_TITLE)
        v.aheadTitle?.let { add(it) }
        add(NORTH_STAR_TITLE)
    }

    /**
     * Walk-through 2026-12-01 A9 (g4b 2): a still-open row whose day has gone read "Planned Thu 22 Oct" as if it were
     * still to come. A day already gone says what it was ("Was planned Thu 22 Oct", "Was due Fri 23 Oct"); today's says
     * today ("Planned today", "Due today"); a day still to come (a hand-built week) keeps "Planned"/"Due".
     */
    fun openLine(day: Long, due: Boolean, today: Long): String = when {
        day == today -> if (due) "Due today" else "Planned today"
        day < today -> (if (due) "Was due " else "Was planned ") + CivilDate.shortLabel(day)
        else -> (if (due) "Due " else "Planned ") + CivilDate.shortLabel(day)
    }

    /** The card (and its heads-up) starts at 18:00 on Sunday by default and stays through Monday. */
    const val CARD_START_MIN = 18 * 60

    /**
     * Weekly reflection, slice 3: the Sunday time the review card, its heads-up and the reflection open, shared by both
     * (one `context_mode` entity [TIME_ENTITY_ID], field [ReviewFields.START_MIN], last writer wins). Absent = 18:00.
     */
    const val TIME_ENTITY_ID = "review_time"
    /** The times offered on both apps (any quarter hour from 12:00 to 22:00 is accepted). */
    val TIME_CHOICES: List<Int> = listOf(16 * 60, 17 * 60, 18 * 60, 19 * 60, 20 * 60, 21 * 60)
    private val TIME_RANGE = 12 * 60..22 * 60

    fun validStart(minute: Int): Boolean = minute in TIME_RANGE && minute % 15 == 0

    fun readStart(fields: Map<String, FieldValue>?): Int =
        fields?.get(ReviewFields.START_MIN)?.longOrNull?.toInt()?.takeIf { validStart(it) } ?: CARD_START_MIN

    /** "Comes on Sundays at 18:00 · through Monday" — the line under the reflection card, with Change. */
    fun whenLine(start: Int): String = "Comes on Sundays at ${LocalClock.formatMinute(start)} · through Monday"

    /** What choosing a time says: "Your review and reflection now come on Sundays at 19:00". */
    fun startSaid(start: Int): String = "Your review and reflection now come on Sundays at ${LocalClock.formatMinute(start)}"

    /** The choices shown, with the set time among them even when it was typed elsewhere (e.g. 18:30). */
    fun timeChoices(start: Int): List<Int> = (TIME_CHOICES + start).distinct().sorted()

    /** The week the card is about on [today]: last week on a Monday, otherwise this week (the offset, 0 or -1). */
    fun cardOffset(today: Long): Int = if (CivilDate.isoDayOfWeek(today) == 1) -1 else 0

    /** Whether the card's window is open: Sunday from [start] ([CARD_START_MIN] unless set), or any time on Monday. */
    fun cardWindow(today: Long, minute: Int, start: Int = CARD_START_MIN): Boolean = when (CivilDate.isoDayOfWeek(today)) {
        7 -> minute >= start
        1 -> true
        else -> false
    }

    /** Weekly reflection, slice 4: how long "Later tonight" puts the review off, and the latest it comes back on Sunday. */
    const val LATER_MIN = 120
    /** The button, on Today's card and on the heads-up ([NoticeAction.LATER_TONIGHT]). */
    const val LATER_LABEL = "Later tonight"
    const val LATER_LATEST_MIN = 22 * 60
    private const val LATER_AT_LEAST_MIN = 15

    /**
     * When "Later tonight" pressed at [minute] on [today] brings the review back, minutes after midnight that same
     * Sunday: two hours on, rounded up to the quarter hour, but never after 22:00; null on any other day, or when that
     * would be less than a quarter of an hour away.
     */
    fun laterMinute(today: Long, minute: Int): Int? {
        if (CivilDate.isoDayOfWeek(today) != 7) return null
        val m = minOf(((minute + LATER_MIN + 14) / 15) * 15, LATER_LATEST_MIN)
        return m.takeIf { it - minute >= LATER_AT_LEAST_MIN }
    }

    /** What pressing it says: "Your weekly review comes back at 20:15". */
    fun laterSaid(minute: Int): String = "Your weekly review comes back at ${LocalClock.formatMinute(minute)}"

    /** The heads-up's key once put off: a fresh key, so it posts again when it comes back. */
    fun laterKey(weekStart: Long, untilMs: Long): String = "${NOTICE_PREFIX}$weekStart:later:$untilMs"

    /** The weekly review's heads-ups ("weekly-review:<Monday>", and the put-off "…:later:<ms>"). */
    const val NOTICE_PREFIX = "weekly-review:"

    fun cardTitle(offset: Int): String = if (offset == 0) "Review your week" else "Review last week"

    /** "12 done · 3 of 4 habits met · 2 still open", or "A look back, and the week ahead" with nothing to count. */
    fun cardLine(done: Int, habitsMet: Int, habits: Int, stillOpen: Int): String = listOfNotNull(
        "$done done".takeIf { done > 0 },
        "$habitsMet of ${ShutdownRules.count(habits, "habit")} met".takeIf { habits > 0 },
        "$stillOpen still open".takeIf { stillOpen > 0 },
    ).joinToString(" · ").ifEmpty { "A look back, and the week ahead" }

    const val MAX_WEEKS_BACK = 12
    const val MAX_DONE = 12
    const val MAX_OPEN = 5

    /** The week the review opens on: Monday–Wednesday the week just gone, otherwise this week. */
    fun defaultOffset(today: Long): Int = if (CivilDate.isoDayOfWeek(today) <= 3) -1 else 0

    fun clampOffset(offset: Int): Int = offset.coerceIn(-MAX_WEEKS_BACK, 0)

    fun title(offset: Int, weekStart: Long): String = when (offset) {
        0 -> "This week"
        -1 -> "Last week"
        else -> "Week of " + CivilDate.fromEpochDay(weekStart).let { "${it.day} ${Recurrence.MONTH_SHORT[it.month - 1]}" }
    }

    /** "Mon 5 – Sun 11 Oct", "Mon 28 Sep – Sun 4 Oct", "Mon 29 Dec 2025 – Sun 4 Jan 2026" (year only across years). */
    fun rangeLabel(weekStart: Long): String {
        val a = CivilDate.fromEpochDay(weekStart)
        val b = CivilDate.fromEpochDay(weekStart + 6)
        val m = Recurrence.MONTH_SHORT
        return when {
            a.year != b.year -> "Mon ${a.day} ${m[a.month - 1]} ${a.year} – Sun ${b.day} ${m[b.month - 1]} ${b.year}"
            a.month != b.month -> "Mon ${a.day} ${m[a.month - 1]} – Sun ${b.day} ${m[b.month - 1]}"
            else -> "Mon ${a.day} – Sun ${b.day} ${m[b.month - 1]}"
        }
    }

    /** "3 more done than the week before", "2 fewer …", "The same as the week before"; null when both are 0. */
    fun comparedLine(thisWeek: Int, before: Int): String? = when {
        thisWeek == 0 && before == 0 -> null
        thisWeek > before -> "${thisWeek - before} more done than the week before"
        thisWeek < before -> "${before - thisWeek} fewer done than the week before"
        else -> "The same as the week before"
    }

    fun habitLine(done: Int, target: Int, met: Boolean, inProgress: Boolean): String =
        "$done of $target" + when {
            met -> " · met"
            inProgress -> " so far"
            else -> ""
        }

    /**
     * The Fasts tile: the fasts that *ended* in the review's Mon–Sun week, so one from Sunday evening to Monday counts in
     * Monday's week and a fast still running isn't counted yet (the walk-through 2026-12-01 A9, g4c 2: Review's "Fasts 4 ·
     * 3 reached the goal" was Fasting's rolling seven days, not the week). Null with none.
     */
    fun fastsTile(weekFasts: List<EndedFast>): ReviewTile? =
        if (weekFasts.isEmpty()) null else ReviewTile("Fasts", weekFasts.size, fastsMet(weekFasts.size, weekFasts.count { it.reachedGoal }))

    /**
     * Walk-through 2026-12-27 A11 (g07 5): the tile read "Fasts 2 · 2 reached the goal", its number said twice. Under the
     * count it says only how many of them reached the goal: "All reached the goal" (one: "Reached the goal"), "None
     * reached the goal", else "3 reached the goal".
     */
    fun fastsMet(fasts: Int, met: Int): String = when {
        met <= 0 -> "None reached the goal"
        met >= fasts -> if (fasts == 1) "Reached the goal" else "All reached the goal"
        else -> "$met reached the goal"
    }

    /** "4 fasts · average 16 h 10 m · 3 reached the goal" */
    fun fastingLine(fasts: List<EndedFast>): String? {
        if (fasts.isEmpty()) return null
        val avg = fasts.sumOf { it.endedAtMs - it.startedAtMs } / fasts.size
        return "${ShutdownRules.count(fasts.size, "fast")} · average ${FastingRules.duration(avg)} · ${fasts.count { it.reachedGoal }} reached the goal"
    }

    /**
     * The north-star metrics (ADR-013) before anything is counted. Interruptions are counted from what the devices
     * post ([Interruptions]), prevented misses from the activity log's reminders ([PreventedMisses]); the rest measure what MEKA does for you (acting, reminding, asking), which starts with
     * the activity log, approvals and the assistant layer (V1).
     */
    val NORTH_STAR_PENDING: List<NorthStarMetric> = listOf(
        NorthStarMetric("handled", "Handled without you", null, "Counted once Navilife acts for you"),
        NorthStarMetric(PreventedMissRules.KEY, PreventedMissRules.LABEL, null, PreventedMissRules.PENDING_LINE),
        NorthStarMetric("interruptions", "Interruptions", null, "Counted once Navilife can notify you on a device"),
        NorthStarMetric("approval", "Approval rate", null, "Counted once Navilife asks you to approve things"),
        NorthStarMetric("false-positive", "Suggestions you dismissed", null, "Counted with the assistant"),
        NorthStarMetric("time", "Time returned", null, "An estimate, once Navilife acts for you"),
    )
}

class WeeklyReview(
    private val replica: Replica,
    private val nowMs: () -> Long,
    private val calendar: LocalCalendar = LocalCalendar.UTC,
) {
    private val interruptions = Interruptions(replica, calendar)
    private val prevented = PreventedMisses(replica, calendar)
    private val counts = NorthStarCounts(replica, calendar)

    /** The Sunday time the card starts (slice 3 of the weekly reflection; 18:00 until set). */
    fun startMinute(): Int = ReviewRules.readStart(replica.entity(EntityTypes.CONTEXT_MODE, ReviewRules.TIME_ENTITY_ID)?.fields)

    /** Sets it; false (nothing written) when not a quarter hour from 12:00 to 22:00, or already that. */
    fun setStartMinute(minute: Int): Boolean {
        if (!ReviewRules.validStart(minute) || minute == startMinute()) return false
        replica.commitLocal(EntityTypes.CONTEXT_MODE, ReviewRules.TIME_ENTITY_ID, mapOf(ReviewFields.START_MIN to minute.toLong().fv()))
        return true
    }

    /**
     * Weekly reflection, slice 4: "Later tonight" on the week [weekStart]'s card: it comes back at [untilMs] on both
     * devices (synced, last writer wins).
     */
    fun putOff(weekStart: Long, untilMs: Long) {
        replica.commitLocal(
            EntityTypes.CONTEXT_MODE, ENTITY_ID,
            mapOf(ReviewFields.LATER_WEEK to GoalRules.weekStart(weekStart).fv(), ReviewFields.LATER_UNTIL to untilMs.fv()),
        )
    }

    private fun laterUntil(weekStart: Long): Long {
        val s = replica.entity(EntityTypes.CONTEXT_MODE, ENTITY_ID) ?: return 0
        return if (s[ReviewFields.LATER_WEEK].longOrNull == weekStart) s[ReviewFields.LATER_UNTIL].longOrNull ?: 0 else 0
    }

    fun reviewedWeek(): Long? = replica.entity(EntityTypes.CONTEXT_MODE, ENTITY_ID)?.get(ReviewFields.REVIEWED_WEEK)?.longOrNull

    /** "Done reviewing" for the week starting [weekStart] (a Monday); synced. */
    fun markReviewed(weekStart: Long) {
        replica.commitLocal(
            EntityTypes.CONTEXT_MODE, ENTITY_ID,
            mapOf(ReviewFields.REVIEWED_WEEK to GoalRules.weekStart(weekStart).fv(), ReviewFields.REVIEWED_AT to nowMs().fv()),
        )
    }

    /**
     * The review of the week [offset] weeks from this one (null: [ReviewRules.defaultOffset]). [window] gives the
     * local day window of an epoch day (for events).
     */
    fun view(
        offset: Int?,
        all: List<Task>,
        events: List<CalendarEvent>,
        goals: GoalsView,
        fasts: List<EndedFast>,
        window: (Long) -> DayWindow,
    ): WeeklyReviewView {
        val now = nowMs()
        val today = calendar.epochDayOf(now)
        val off = ReviewRules.clampOffset(offset ?: ReviewRules.defaultOffset(today))
        val main = build(off, all, events, goals, fasts, window)
        // The card: the week ending (Sunday) or just ended (Monday), until it is reviewed.
        val cardOff = ReviewRules.cardOffset(today)
        val cardWs = GoalRules.weekStart(today) + 7L * cardOff
        val reviewed = reviewedWeek() == cardWs
        val start = startMinute()
        val later = laterUntil(cardWs)
        val inWindow = !reviewed && ReviewRules.cardWindow(today, calendar.minuteOfDay(now), start)
        val offered = inWindow && now >= later
        val line = if (!inWindow) "" else (if (cardOff == off) main else build(cardOff, all, events, goals, fasts, window)).let { v ->
            ReviewRules.cardLine(v.done.size + v.doneMore, v.habits.count { it.met }, v.habits.size, v.stillOpen.size + v.stillOpenMore)
        }
        val laterOffered = inWindow && ReviewRules.laterMinute(today, calendar.minuteOfDay(now)) != null
        return main.copy(card = ReviewCard(offered, cardWs, cardOff, reviewed, ReviewRules.cardTitle(cardOff), line, start, later, laterOffered))
    }

    private fun build(
        off: Int,
        all: List<Task>,
        events: List<CalendarEvent>,
        goals: GoalsView,
        fasts: List<EndedFast>,
        window: (Long) -> DayWindow,
    ): WeeklyReviewView {
        val now = nowMs()
        val today = calendar.epochDayOf(now)
        val ws = GoalRules.weekStart(today) + 7L * off
        val we = ws + 6
        val isCurrent = off == 0
        val startMs = calendar.toEpochMs(ws, 0)
        val endMs = calendar.toEpochMs(ws + 7, 0)
        fun inWeek(ms: Long?) = ms != null && ms >= startMs && ms < endMs

        // Done: finished tasks, newest first.
        val doneTasks = all.filter { it.isDone && inWeek(it.completedAtMs) }.sortedByDescending { it.completedAtMs }
        val beforeStart = calendar.toEpochMs(ws - 7, 0)
        val doneBefore = all.count { it.isDone && it.completedAtMs != null && it.completedAtMs >= beforeStart && it.completedAtMs < startMs }
        val done = doneTasks.take(ReviewRules.MAX_DONE).map {
            ReviewDone(it.id, it.title, LocalClock.DAY_SHORT[CivilDate.isoDayOfWeek(calendar.epochDayOf(it.completedAtMs!!)) - 1])
        }

        // Habits: ticks in the week against its target (habits added after the week are left out).
        val ticks = habitTicks()
        val habits = replica.entities(EntityTypes.HABIT).mapNotNull { s ->
            val id = s.ref.entityId
            val createdDay = calendar.epochDayOf(s[ActionableFields.CREATED_AT].longOrNull ?: now)
            if (createdDay > we) return@mapNotNull null
            val perWeek = (s[HabitFields.TARGET_PER_WEEK].longOrNull?.toInt() ?: 7).coerceIn(1, 7)
            val target = GoalRules.weekTarget(perWeek, minOf(today, we), createdDay)
            val days = ticks[id].orEmpty()
            val weekDays = (0..6).map { (ws + it) in days }
            val n = weekDays.count { it }
            val met = n >= target
            ReviewHabit(id, s[ActionableFields.TITLE].textOrNull ?: "", n, target, met, weekDays,
                ReviewRules.habitLine(n, target, met, isCurrent))
        }.sortedWith(compareBy<ReviewHabit> { it.met }.thenBy { it.title.lowercase() }.thenBy { it.id })
        val habitsLine = habits.takeIf { it.isNotEmpty() }?.let { hs ->
            "${hs.count { it.met }} of ${ShutdownRules.count(hs.size, "habit")} ${if (isCurrent) "met so far" else "met their week"}"
        }

        // Goals: where open ones stand now (progress isn't stored by week).
        val reviewGoals = goals.goals.map { g ->
            val linkedDone = doneTasks.count { it.goalId == g.id }
            ReviewGoal(g.id, g.title, g.progressPct,
                listOfNotNull("${g.progressPct} %", linkedDone.takeIf { it > 0 }?.let { "${ShutdownRules.count(it, "task")} done this week" }).joinToString(" · "))
        }

        val weekFasts = fasts.filter { inWeek(it.endedAtMs) }

        // Lists: what closed in the week.
        val closed = replica.entities(EntityTypes.COMMITMENT).filter { s ->
            !s.deleted && lifecycle(s) == Lifecycle.DONE && inWeek(s[ActionableFields.COMPLETED_AT].longOrNull)
        }
        val keptPromises = closed.count { it[CommitmentFields.DIRECTION].textOrNull == CommitmentDirection.OWED_BY_ME.name }
        val received = closed.size - keptPromises
        val decided = replica.entities(EntityTypes.DECISION).count { s ->
            !s.deleted && inWeek(s[DecisionFields.DECIDED_AT].longOrNull ?: s[ActionableFields.CREATED_AT].longOrNull)
        }
        val renewed = replica.entities(EntityTypes.OBLIGATION).count { s -> !s.deleted && inWeek(s[ObligationFields.LAST_DONE_AT].longOrNull) }
        val listsLines = listOfNotNull(
            received.takeIf { it > 0 }?.let { if (it == 1) "1 thing you were waiting for arrived" else "$it things you were waiting for arrived" },
            keptPromises.takeIf { it > 0 }?.let { if (it == 1) "1 promise kept" else "$it promises kept" },
            decided.takeIf { it > 0 }?.let { ShutdownRules.count(it, "decision") + " made" },
            renewed.takeIf { it > 0 }?.let { (if (it == 1) "1 renewal or bill" else "$it renewals and bills") + " dealt with" },
        )

        // Still open: planned or due in the week (up to now) and not done.
        val upTo = minOf(endMs, now)
        val open = all.filter { t ->
            t.lifecycle.consumesCapacity && !t.waitsForItsDay(today) &&
                listOfNotNull(t.dueAtMs, t.scheduledAtMs).any { it >= startMs && it < upTo }
        }.sortedBy { minOf(it.dueAtMs ?: Long.MAX_VALUE, it.scheduledAtMs ?: Long.MAX_VALUE) }
        val stillOpen = open.take(ReviewRules.MAX_OPEN).map { t ->
            val due = t.dueAtMs?.takeIf { it >= startMs && it < upTo }
            val at = due ?: t.scheduledAtMs!!
            ReviewOpen(t.id, t.title, ReviewRules.openLine(calendar.epochDayOf(at), due != null, today))
        }

        // Ahead: the week after the one reviewed, while it isn't over.
        val aheadStart = ws + 7
        val aheadTitle = when (off) {
            0 -> ReviewRules.AHEAD_NEXT_WEEK
            -1 -> ReviewRules.AHEAD_THIS_WEEK
            else -> null
        }
        val aheadLines = if (aheadTitle == null) emptyList() else ahead(aheadStart, all, events, window)

        // Tiles.
        val habitTarget = habits.sumOf { it.target }
        val tiles = buildList {
            add(ReviewTile("Done", doneTasks.size, if (doneTasks.size == 1) "task" else "tasks"))
            if (habits.isNotEmpty()) add(ReviewTile("Habit ticks", habits.sumOf { it.done }, "of $habitTarget"))
            ReviewRules.fastsTile(weekFasts)?.let { add(it) }
            add(ReviewTile("Lists", received + decided + renewed, "closed"))
        }

        val thisWeek = off == 0
        val (handled, time) = counts.handledAndTime(ws, thisWeek)
        val northStar = NorthStarRules.split(
            ReviewRules.NORTH_STAR_PENDING.map {
                when (it.key) {
                    InterruptionRules.KEY -> interruptions.metric(ws)
                    PreventedMissRules.KEY -> prevented.metric(ws, all, thisWeek)
                    NorthStarRules.HANDLED -> handled
                    NorthStarRules.APPROVAL -> counts.approval(ws, thisWeek)
                    NorthStarRules.TIME -> time
                    else -> it
                }
            },
        )

        val reviewedWeek = reviewedWeek()
        val reviewed = reviewedWeek == ws
        val reviewedAt = replica.entity(EntityTypes.CONTEXT_MODE, ENTITY_ID)?.get(ReviewFields.REVIEWED_AT)?.longOrNull
        val reviewedLine = if (reviewed && reviewedAt != null) {
            "Reviewed ${CivilDate.shortLabel(calendar.epochDayOf(reviewedAt))} at ${LocalClock.formatMinute(calendar.minuteOfDay(reviewedAt))}"
        } else null

        return WeeklyReviewView(
            weekStart = ws,
            offset = off,
            title = ReviewRules.title(off, ws),
            rangeLabel = ReviewRules.rangeLabel(ws),
            isCurrent = isCurrent,
            canGoBack = off > -ReviewRules.MAX_WEEKS_BACK,
            canGoForward = off < 0,
            tiles = tiles,
            comparedLine = ReviewRules.comparedLine(doneTasks.size, doneBefore),
            done = done,
            doneMore = doneTasks.size - done.size,
            habits = habits,
            habitsLine = habitsLine,
            goals = reviewGoals,
            fastingLine = ReviewRules.fastingLine(weekFasts),
            listsLines = listsLines,
            stillOpen = stillOpen,
            stillOpenMore = open.size - stillOpen.size,
            aheadTitle = aheadTitle,
            aheadLines = aheadLines,
            northStar = northStar.rows,
            reviewed = reviewed,
            reviewedLine = reviewedLine,
            northStarPendingLine = northStar.pendingLine,
        )
    }

    /** Lines for the week starting [ws]: events, planned/due tasks, renewals due, decisions to review, chases. */
    private fun ahead(ws: Long, all: List<Task>, events: List<CalendarEvent>, window: (Long) -> DayWindow): List<String> {
        val startMs = calendar.toEpochMs(ws, 0)
        val endMs = calendar.toEpochMs(ws + 7, 0)
        fun inWeek(ms: Long?) = ms != null && ms >= startMs && ms < endMs
        val days = (0..6).map { window(ws + it) }
        val eventCount = events.count { e -> days.any { e.overlaps(it) } }
        val tasks = all.count { t -> t.lifecycle.consumesCapacity && (inWeek(t.scheduledAtMs) || inWeek(t.dueAtMs)) }
        val renewals = replica.entities(EntityTypes.OBLIGATION).count { s ->
            !s.deleted && lifecycle(s)?.isTerminal != true && (inWeek(s[ActionableFields.DUE_AT].longOrNull) || inWeek(s[ObligationFields.CANCEL_BY_AT].longOrNull))
        }
        val reviews = replica.entities(EntityTypes.DECISION).count { s ->
            !s.deleted && s[DecisionFields.STATUS].textOrNull != DecisionStatus.SUPERSEDED.name && inWeek(s[DecisionFields.REVIEW_AT].longOrNull)
        }
        val chases = replica.entities(EntityTypes.COMMITMENT).count { s ->
            !s.deleted && lifecycle(s)?.isTerminal != true && inWeek(s[CommitmentFields.FOLLOW_UP_AT].longOrNull)
        }
        val promisesDue = replica.entities(EntityTypes.COMMITMENT).count { s ->
            !s.deleted && lifecycle(s)?.isTerminal != true &&
                s[CommitmentFields.DIRECTION].textOrNull == CommitmentDirection.OWED_BY_ME.name && inWeek(s[ActionableFields.DUE_AT].longOrNull)
        }
        val parts = listOfNotNull(
            eventCount.takeIf { it > 0 }?.let { ShutdownRules.count(it, "event") },
            tasks.takeIf { it > 0 }?.let { ShutdownRules.count(it, "task") + " planned or due" },
            renewals.takeIf { it > 0 }?.let { (if (it == 1) "1 renewal or bill" else "$it renewals and bills") + " due" },
            reviews.takeIf { it > 0 }?.let { ShutdownRules.count(it, "decision") + " to review" },
            chases.takeIf { it > 0 }?.let { "$it to chase" },
            promisesDue.takeIf { it > 0 }?.let { if (it == 1) "1 promise due" else "$it promises due" },
        )
        return parts.ifEmpty { listOf("Nothing in the diary yet") }
    }

    /**
     * Balance view, slice 2: the habits of the week starting [weekStart] (habits added after it left out), each with
     * its title and Monday..Sunday ticks, for the four-week trend.
     */
    fun habitDays(weekStart: Long): List<Pair<String, List<Boolean>>> {
        val ticks = habitTicks()
        val now = nowMs()
        return replica.entities(EntityTypes.HABIT).mapNotNull { s ->
            val createdDay = calendar.epochDayOf(s[ActionableFields.CREATED_AT].longOrNull ?: now)
            if (createdDay > weekStart + 6) return@mapNotNull null
            val days = ticks[s.ref.entityId].orEmpty()
            (s[ActionableFields.TITLE].textOrNull ?: "") to (0..6).map { (weekStart + it) in days }
        }
    }

    private fun habitTicks(): Map<String, Set<Long>> =
        replica.entities(EntityTypes.HABIT_COMPLETION)
            .filter { it[HabitCompletionFields.DONE].boolOrNull == true }
            .mapNotNull { s ->
                val h = s[HabitCompletionFields.HABIT_ID].textOrNull ?: return@mapNotNull null
                val d = s[HabitCompletionFields.DAY].longOrNull ?: return@mapNotNull null
                h to d
            }
            .groupBy({ it.first }, { it.second })
            .mapValues { it.value.toSet() }

    private fun lifecycle(s: EntitySnapshot): Lifecycle? = s[ActionableFields.LIFECYCLE].textOrNull?.let { enumOrNull<Lifecycle>(it) }

    companion object {
        const val ENTITY_ID = "review"
    }
}

/**
 * Walk-through 2026-12-01 A16 (g4): Review had two or three gold fills at once: the reflection's Save, its lit "Also
 * keep in Wins" chip (and each added suggestion, lit gold), and "Done reviewing" at the foot, with gold links between
 * them. Now the page has one gold button: while the reflection's form is open, its [SAVE] is gold and "Done reviewing"
 * is outlined in gold (still one tap); otherwise "Done reviewing" is the gold one. "Also keep in Wins" and an added
 * suggestion are filled in the page's ink when lit; the week's ‹ ›, Reflect now, Edit, Skip this week, the journal,
 * Targets and Forget are written in the page's ink. Since 2026-12-06 A15 the asking lines, the open dates, Undo and the
 * "+ Add a win" label are in the ink too ([ADD_WIN_IS_GOLD]). Shared by the Fold and the Mac.
 */
object ReviewPageGold {
    const val SAVE = "Save"
    const val KEEP_WINS = "Also keep in Wins"

    /** Whether the action labelled [label] is the page's one filled gold button, given whether the reflection's form shows. */
    fun gold(label: String, reflecting: Boolean): Boolean = when (label) {
        SAVE -> reflecting
        ReviewRules.DONE_REVIEWING -> !reflecting
        else -> false
    }

    /** Whether [label] is drawn as a quiet outline: "Done reviewing" while the reflection's Save is the gold one. */
    fun outlined(label: String, reflecting: Boolean): Boolean = label == ReviewRules.DONE_REVIEWING && reflecting

    /**
     * Walk-through 2026-12-27 A9 (g07 2): with the reflection open, its gold Save sat over a full-width gold-outlined
     * "Done reviewing", which still read as a second gold thing. The outline and its words are now the strong ink, so
     * Save is the page's one gold thing while the form shows (still one tap to finish). Shared by the Fold and the Mac.
     */
    const val OUTLINE_IS_GOLD = false

    /** The links and lit pills written or filled in the page's ink: never [gold] or [outlined]. */
    val INK: List<String> = listOf(KEEP_WINS, "Reflect now", "Edit", "Skip this week", ReflectionRules.JOURNAL, "Targets", "Forget", UNDO)

    /** Balance's Undo after a "count as" choice. */
    const val UNDO = "Undo"

    /**
     * Walk-through 2026-12-06 A15 (g3a 3, g3a 8): Review still drew gold beside its one gold button: the "+ Add a win"
     * row's label, Balance's Undo, the still-open rows' "Was due / Was planned / Planned today" dates, and the Wins and
     * Reflect lines while Obi asks (so an empty week's "Nothing yet. A line or two…" read in gold). Now those read in the
     * page's ink: the Add a win label and Undo in the strong ink, the open dates and Obi's asking line in the strong ink
     * (still the line that changes), so the finish button alone is gold. (A met habit or target kept its gold until
     * week 8's A15, [MET_IS_GOLD].)
     */
    const val ADD_WIN_IS_GOLD = false

    /** Balance's Undo is never gold ([ADD_WIN_IS_GOLD]). */
    const val UNDO_IS_GOLD = false

    /** A still-open row's date ("Was due Sun 18 Oct") is never gold ([ADD_WIN_IS_GOLD]). */
    const val OPEN_DATE_IS_GOLD = false

    /** The Wins line and the Reflect title while Obi asks are never gold ([ADD_WIN_IS_GOLD]). */
    const val ASKING_IS_GOLD = false

    /**
     * Week 8, A15 (walk-through 2026-12-13, g3a 5): Balance's bars were gold both short and met, beside a met habit's
     * line and dots and every goal's bar. A met target or habit, a ticked day and a goal's progress are now in the
     * strong ink, so the finish button is the only gold thing on the page ([BalanceRow.tone] for Balance's three inks).
     */
    const val MET_IS_GOLD = false

    /** What kept slipping on the Board, and a win or reflection that didn't save: the calendar's amber. */
    const val WARNING_IS_GOLD = false

    /** A reviewed week's check is the page's gold, unless the reflection's form is open and its Save is. */
    fun checkIsGold(reflecting: Boolean): Boolean = !reflecting
}
