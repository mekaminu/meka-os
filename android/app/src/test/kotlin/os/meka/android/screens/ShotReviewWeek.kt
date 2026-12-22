package os.meka.android.screens

import os.meka.core.domain.CivilDate
import os.meka.core.domain.EndedFast
import os.meka.core.domain.InterruptionRules
import os.meka.core.domain.InterruptionWeek
import os.meka.core.domain.LocalCalendar
import os.meka.core.domain.NorthStarRules
import os.meka.core.domain.ReviewDone
import os.meka.core.domain.ReviewGoal
import os.meka.core.domain.ReviewHabit
import os.meka.core.domain.ReviewOpen
import os.meka.core.domain.ReviewRules
import os.meka.core.domain.ReviewTile
import os.meka.core.domain.WeeklyReviewView
import os.meka.core.domain.Win

/**
 * One review week for every Review shot (the walk-through 2026-11-22, A6): ReviewScreensTest and
 * ReviewBalanceReflectScreensTest each kept their own "many" week, so Reflect's facts read "9 done · 2 still open" over a
 * still-open list of five and two more, and "2 wins" beside a Wins card of three. Both now read the same week, wins and
 * (for Reflect) earlier weeks' answers, which repeat no win of another week. Mon 19 Oct 2026; "today" is Saturday 24th,
 * so every "Was due" is a day already gone. Invented data only (rule 13).
 */
object ShotReviewWeek {
    enum class Fill { EMPTY, ONE, MANY }

    private val cal = LocalCalendar.fixedOffset(3_600_000L)

    /** Mon 19 Oct 2026. */
    val ws = CivilDate.toEpochDay(2026, 10, 19)

    /** Saturday 24th. */
    val today = ws + 5

    /**
     * Found and fixing week 7, A12 (g3a 7): Review's Still open said the car insurance "Was due Wed 21 Oct" (and last
     * week "Was due Wed 14 Oct") while Car, Life admin and Lists all have it due Sat 24 Oct (their Wed 21 Oct plus
     * [ShotCar.INSURANCE_DAYS]). Review now has it due that same day: "Due today" on this week, and not on last week.
     */
    val carInsuranceDue = ws + 2 + ShotCar.INSURANCE_DAYS

    private fun at17(day: Long) = cal.toEpochMs(day, 17 * 60)

    /**
     * Fasting's "many" fasts (FastingScreensTest): four evenings from Fri 16 Oct at 20:00, each to the next day. The
     * walk-through 2026-12-01 A9 (g4c 2): Review said "Fasts 4 · 3 reached the goal", Fasting's rolling seven days; its
     * Mon–Sun week holds only the two that ended Mon 19 and Tue 20, so the tile and line come from these through the core.
     */
    val FAST_MINUTES = listOf(16 * 60 + 40, 9 * 60 + 30, 17 * 60 + 10, 16 * 60 + 5)

    private val fasts: List<EndedFast> = FAST_MINUTES.mapIndexed { i, minutes ->
        val start = cal.toEpochMs(ws - 3 + i, 20 * 60)
        EndedFast(start, start + minutes * 60_000L, targetHours = 16)
    }

    /** The fasts that ended in the review week, as WeeklyReview counts them. */
    val weekFasts: List<EndedFast> = fasts.filter { it.endedAtMs >= cal.toEpochMs(ws, 0) && it.endedAtMs < cal.toEpochMs(ws + 7, 0) }

    /** Counting began a month before; the walk-through's "North Star mostly says nothing" (A18 g4b 13). */
    private val countingSince = ws - 30

    private fun north(weekStart: Long, interruptions: InterruptionWeek, handled: NorthStarRules.Handled, approved: Int, answered: Int) =
        NorthStarRules.split(
            ReviewRules.NORTH_STAR_PENDING.map {
                when (it.key) {
                    InterruptionRules.KEY -> InterruptionRules.metric(weekStart, countingSince, interruptions)
                    NorthStarRules.HANDLED -> NorthStarRules.handled(weekStart, countingSince, handled, weekStart == ws)
                    NorthStarRules.TIME -> NorthStarRules.time(weekStart, countingSince, handled, weekStart == ws)
                    NorthStarRules.APPROVAL -> NorthStarRules.approval(weekStart, countingSince, approved, answered, weekStart == ws)
                    else -> it
                }
            },
        )

    /**
     * Found and fixing week 8, A8 (g3b 3): "many" is this week and "one" is last week on the same timeline, so this
     * week's "more done than the week before" and "fewer/more than the week before" count from last week's own Done tile
     * and Interruptions total (it read "4 more done" over last week's Done 1, and "2 fewer" than a week showing 2).
     */
    const val LAST_WEEK_DONE = 1

    /** Last week's interruptions, as its own North star row shows them: 2 heads-ups. */
    val lastWeekInterruptions = InterruptionWeek(0, 0, 2, before = 2)

    /** The week before last, which last week compares against: 3 tasks done. */
    const val WEEK_BEFORE_LAST_DONE = 3

    /** Many: 4 changes kept, 2 calls screened, 6 emails tidied (12), 3 of 4 requests approved, 7 interruptions. */
    val manyNorth = north(ws, InterruptionWeek(0, 2, 5, before = lastWeekInterruptions.total), NorthStarRules.Handled(4, 2, 6), approved = 3, answered = 4)

    /** One (last week): a quiet week, 1 change kept and 2 heads-ups, nothing to approve. */
    val oneNorth = north(ws - 7, lastWeekInterruptions, NorthStarRules.Handled(1, 0, 0), approved = 0, answered = 0)

    /** This week's done tasks on "many". */
    const val MANY_DONE = 15

    /**
     * Walk-through 2026-12-20 A6 (g06 11): Review listed "Walk 10k steps", "Stretch for ten minutes" and "Read to the boys
     * at bedtime" while Habits and Goals keep eight others ([ShotLife.HABITS], "Walk 20 minutes" among them). The review's
     * habits are those eight, ticked as [ShotLife.habitMarks] has them up to Wed 21 Oct, and on the days after it as
     * [LATER_TICKS] says (none after "today", Saturday).
     */
    val LATER_TICKS: Map<String, Set<Long>> = mapOf(
        "Brush teeth" to setOf(ws + 3, ws + 4, ws + 5),
        "No shop coffee" to setOf(ws + 3, ws + 4, ws + 5),
        "Drink water" to setOf(ws + 3, ws + 4, ws + 5),
        "Walk 20 minutes" to setOf(ws + 3, ws + 5),
        "No biscuits" to setOf(ws + 3, ws + 4, ws + 5),
        "No cake" to setOf(ws + 3, ws + 4),
        "Floss" to setOf(ws + 4),
        "Read 20 pages" to setOf(ws + 3, ws + 4, ws + 5),
    )

    /** Whether [name] is ticked on [day]: Habits' own mark up to Wed 21 Oct, [LATER_TICKS] after it, nothing after today. */
    fun ticked(name: String, day: Long): Boolean = when {
        day > today || day < ShotLife.HABITS_MADE -> false
        day <= ShotLife.DAY -> ShotLife.habitMarks().any { (n, d, m) -> n == name && d == day && m == os.meka.core.domain.HabitMark.DONE }
        else -> day in LATER_TICKS[name].orEmpty()
    }

    /** The week from [weekStart]'s habits as WeeklyReview builds them: target against the day made, met first last. */
    fun habits(weekStart: Long): List<ReviewHabit> {
        val current = weekStart == ws
        return ShotLife.HABITS.mapIndexed { i, h ->
            val days = (0..6).map { ticked(h.name, weekStart + it) }
            val n = days.count { it }
            val target = os.meka.core.domain.GoalRules.weekTarget(7, minOf(today, weekStart + 6), ShotLife.HABITS_MADE)
            ReviewHabit("h$i", h.name, n, target, n >= target, days, ReviewRules.habitLine(n, target, n >= target, current))
        }.sortedWith(compareBy<ReviewHabit> { it.met }.thenBy { it.title.lowercase() }.thenBy { it.id })
    }

    private fun habitTile(weekStart: Long): ReviewTile = habits(weekStart).let { hs -> ReviewTile("Habit ticks", hs.sumOf { it.done }, "of ${hs.sumOf { it.target }}") }

    private fun habitsLine(weekStart: Long): String = habits(weekStart).let { hs ->
        "${hs.count { it.met }} of ${hs.size} habits ${if (weekStart == ws) "met so far" else "met their week"}"
    }

    /** The review week each fill shows, the same on every Review shot. */
    fun week(fill: Fill): WeeklyReviewView = when (fill) {
        Fill.EMPTY -> WeeklyReviewView.EMPTY.copy(
            weekStart = ws, rangeLabel = ReviewRules.rangeLabel(ws), canGoBack = true,
            tiles = listOf(ReviewTile("Done", 0, "tasks"), ReviewTile("Lists", 0, "closed")),
            aheadTitle = ReviewRules.AHEAD_NEXT_WEEK, aheadLines = listOf("Nothing in the diary yet"),
        )
        Fill.ONE -> WeeklyReviewView.EMPTY.copy(
            weekStart = ws - 7, offset = -1, title = ReviewRules.title(-1, ws - 7), rangeLabel = ReviewRules.rangeLabel(ws - 7),
            isCurrent = false, canGoBack = true, canGoForward = true,
            tiles = listOf(ReviewTile("Done", LAST_WEEK_DONE, "task"), habitTile(ws - 7), ReviewTile("Lists", 1, "closed")),
            comparedLine = ReviewRules.comparedLine(LAST_WEEK_DONE, WEEK_BEFORE_LAST_DONE),
            done = listOf(ReviewDone("d1", "Book the boiler service", "Thu")),
            habits = habits(ws - 7),
            habitsLine = habitsLine(ws - 7),
            // Walk-through 2026-12-01 A9 (g4c 5): the week's one done task is the boiler, so the goal claims no task done.
            goals = listOf(ReviewGoal("g1", "Run 5k", 40, "40 %")),
            listsLines = listOf("1 decision made"),
            // A12 (g3a 7): the car insurance isn't due until this Saturday, so last week's open task is the loft boxes.
            stillOpen = listOf(ReviewOpen("o1", "Sort the loft boxes for the charity shop", ReviewRules.openLine(ws - 5, due = false, today = today))),
            aheadTitle = ReviewRules.AHEAD_THIS_WEEK, aheadLines = listOf("3 events · 2 tasks planned or due"),
            reviewed = true, reviewedLine = "Reviewed Sun 18 Oct at 18:42",
            northStar = oneNorth.rows, northStarPendingLine = oneNorth.pendingLine,
        )
        Fill.MANY -> {
            val days = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
            val titles = listOf(
                "Book the boiler service", "Send the school trip form back", "Call the garage about the MOT", "Pay the window cleaner",
                "Fix the gate latch", "Renew the parking permit", "Order the boys' football boots", "Reply to the landlord about the boiler",
                "Pick up the dry cleaning", "Back up the laptop", "Cancel the gym trial", "Write the quarterly report summary",
            )
            WeeklyReviewView.EMPTY.copy(
                weekStart = ws, rangeLabel = ReviewRules.rangeLabel(ws), canGoBack = true,
                tiles = listOf(ReviewTile("Done", MANY_DONE, "tasks"), habitTile(ws),
                    ReviewRules.fastsTile(weekFasts)!!, ReviewTile("Lists", 5, "closed")),
                comparedLine = ReviewRules.comparedLine(MANY_DONE, LAST_WEEK_DONE),
                done = titles.mapIndexed { i, t -> ReviewDone("d$i", t, days[i % days.size]) },
                doneMore = 3,
                habits = habits(ws),
                habitsLine = habitsLine(ws),
                goals = listOf(
                    ReviewGoal("g1", "Run 5k without stopping", 60, "60 % · 2 tasks done this week"),
                    ReviewGoal("g2", "Clear the garage", 25, "25 %"),
                ),
                fastingLine = ReviewRules.fastingLine(weekFasts),
                listsLines = listOf("2 things you were waiting for arrived", "1 promise kept", "1 decision made", "1 renewal or bill dealt with"),
                stillOpen = listOf(
                    // Walk-through 2026-12-01 A9 (g4b 2): each line is the core's, so a day gone says "Was planned".
                    ReviewOpen("o2", "Sort the loft boxes for the charity shop", ReviewRules.openLine(ws + 3, due = false, today = today)),
                    ReviewOpen("o3", "Ring the dentist", ReviewRules.openLine(ws + 4, due = false, today = today)),
                    ReviewOpen("o4", "Return the parcel", ReviewRules.openLine(ws + 4, due = true, today = today)),
                    // A12 (g3a 7): the car insurance on Car's, Life admin's and Lists' day, Sat 24 Oct.
                    ReviewOpen("o1", ShotLife.CAR_INSURANCE, ReviewRules.openLine(carInsuranceDue, due = true, today = today)),
                    ReviewOpen("o5", "Book the half-term swimming lessons", ReviewRules.openLine(ws + 5, due = false, today = today)),
                ),
                stillOpenMore = 2,
                aheadTitle = ReviewRules.AHEAD_NEXT_WEEK,
                aheadLines = listOf("9 events · 6 tasks planned or due · 1 renewal or bill due · 1 decision to review · 2 to chase"),
                northStar = manyNorth.rows,
                northStarPendingLine = manyNorth.pendingLine,
            )
        }
    }

    /** Three wins this week (Tue, Thu, Fri), one in each of the two weeks before; each kept at 17:00 on its day. */
    val wins: List<Win> = listOf(
        Win("w1", "Shipped the release notes a day early", ws + 1, at17(ws + 1)),
        Win("w2", "Calm handover with the new starter", ws + 3, at17(ws + 3)),
        Win("w3", "Closed the audit actions", ws + 4, at17(ws + 4)),
        Win("w4", "Ran the team retro", ws - 10, at17(ws - 10)),
        Win("w5", "Fixed the rota clash", ws - 3, at17(ws - 3)),
    )

    /** The wins a fill keeps: none, last week's one, or all five. */
    fun wins(fill: Fill): List<Win> = when (fill) {
        Fill.EMPTY -> emptyList()
        Fill.ONE -> wins.filter { it.id == "w5" }
        Fill.MANY -> wins
    }
}
