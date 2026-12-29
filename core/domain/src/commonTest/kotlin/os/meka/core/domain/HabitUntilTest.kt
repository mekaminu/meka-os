package os.meka.core.domain

import os.meka.core.testing.SyncWorld
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Goals with habits, step 2: a habit that runs "until" (a last day, or its goal's number) finishes by itself once
 * reached, leaves Habits and its goal, and says so in Activity once, whichever device finished it. Invented goals only.
 */
class HabitUntilTest {
    private val world = SyncWorld()
    private val dayMs = CivilDate.DAY_MS
    private var n = 0
    private val fold = world.device("android")
    private val mac = world.device("mac")
    private val g = Goals(fold.replica, { "G${n++}" }, { world.clock.nowMs })
    private val gMac = Goals(mac.replica, { "M${n++}" }, { world.clock.nowMs })
    private val log = ActivityLog(fold.replica, { "A${n++}" }, { world.clock.nowMs })
    private val logMac = ActivityLog(mac.replica, { "B${n++}" }, { world.clock.nowMs })

    init {
        // Tue 29 Dec 2026, 10:00 UTC.
        world.clock.nowMs = CivilDate.toEpochDay(2026, 12, 29) * dayMs + 10 * 3_600_000L
    }

    private fun today() = world.clock.nowMs.floorDiv(dayMs)
    private fun nextDay() { world.clock.nowMs += dayMs }
    private fun finish(goals: Goals = g, activity: ActivityLog = log) = goals.finishReachedHabits().onEach { activity.recordHabitFinished(it) }
    private fun habitIds() = g.habits().map { it.id }
    private fun finishedLines() = log.items().filter { it.summary.startsWith("Finished a habit") }

    @Test
    fun aHabitWithALastDayRunsThroughItAndFinishesTheDayAfter() {
        val year = g.addGoal("Get fitter", horizon = GoalHorizon.YEAR)
        val stretch = g.addHabitToList("Stretch", avoid = false, list = HabitBoardRules.MORNING, goalId = year)
        val last = today() + 2 // Thu 31 Dec
        g.setHabitUntil(stretch, last, null)
        assertEquals(last, g.habits().single().untilDay)
        assertEquals("Until Thu 31 Dec", HabitUntilRules.line(last, null, null))

        assertTrue(finish().isEmpty())
        nextDay(); nextDay() // its last day: still running
        assertTrue(finish().isEmpty())
        assertEquals(listOf(stretch), habitIds())

        nextDay() // the day after: finished
        val done = finish()
        assertEquals(1, done.size)
        assertEquals("Its last day was Thu 31 Dec", done.single().detail)
        assertTrue(habitIds().isEmpty(), "a finished habit leaves Habits")
        assertEquals(0, g.view(fold.tasks.all()).goals.single { it.id == year }.habitCount)
        val line = finishedLines().single()
        assertEquals("Finished a habit: Stretch", line.summary)
        assertEquals("Its last day was Thu 31 Dec", line.detail)
        assertEquals(ActivityKind.CHANGED, line.kind)
        assertTrue(!line.canUndo)

        // Never twice.
        assertTrue(finish().isEmpty())
        assertEquals(1, finishedLines().size)
    }

    @Test
    fun aWeeklyHabitRunsUntilItsGoalsNumberIsReached() {
        val run = g.addGoal("Run 20 km", horizon = GoalHorizon.MONTH)
        assertTrue(g.setMetric(run, "20 km"))
        val longRun = g.addHabitToList("Long run", avoid = false, list = HabitBoardRules.ALL_DAY, perWeek = 1, goalId = run)
        g.setHabitUntil(longRun, null, 2_000)
        assertEquals(2_000L, g.habits().single().untilX100)

        g.addMetricEntry(run, "+8")
        assertTrue(finish().isEmpty())
        g.addMetricEntry(run, "+12")
        val done = finish().single()
        assertTrue(done.byNumber)
        assertEquals("Run 20 km reached 20 km", done.detail)
        assertTrue(habitIds().isEmpty())
        assertEquals("Run 20 km reached 20 km", finishedLines().single().detail)
    }

    @Test
    fun anEndIsCheckedWhenSet() {
        val loose = g.addHabitToList("Floss", avoid = false, list = HabitBoardRules.NIGHT)
        assertFailsWith<ValidationException> { g.setHabitUntil(loose, today() - 1, null) }
        assertFailsWith<ValidationException> { g.setHabitUntil(loose, null, 1_000) } // no goal with a number
        assertFailsWith<ValidationException> { g.setHabitUntil(loose, today(), 1_000) }
        val read = g.addGoal("Read two books", horizon = GoalHorizon.MONTH)
        g.setHabitGoal(loose, read)
        assertFailsWith<ValidationException> { g.setHabitUntil(loose, null, 1_000) } // a goal, but no number
        g.setHabitUntil(loose, today(), null)
        g.setHabitUntil(loose, null, null) // back to no end
        assertNull(g.habits().single().untilDay)
    }

    @Test
    fun bothDevicesFinishingItWriteOneLine() {
        val h = g.addHabitToList("No takeaway", avoid = true, list = HabitBoardRules.ALL_DAY)
        g.setHabitUntil(h, today(), null)
        fold.sync(); mac.sync()
        nextDay()
        assertEquals(1, finish().size)
        assertEquals(1, finish(gMac, logMac).size) // offline: the Mac finishes it too
        fold.sync(); mac.sync(); fold.sync()
        assertEquals(1, finishedLines().size)
        assertEquals(1, logMac.items().count { it.summary.startsWith("Finished a habit") })
        assertTrue(gMac.habits().isEmpty())
    }

    @Test
    fun theRunsUntilSheetOffersTheEndsAndTheGoalsNumber() {
        val today = today()
        val goal = HabitUntilGoal("Run 20 km", 2_000, "km", 800)
        val row = HabitBoardRow("h", "Long run", "", false, emptyList(), 6, HabitMark.CLEAR, "", "All day", untilGoal = goal)
        assertEquals("No end", HabitUntilRules.row(row).value)
        val sheet = HabitUntilRules.sheet(row, today)
        assertEquals(listOf("No end", "End of this month", "30 days", "Run 20 km reaches 20 km"), sheet.choices.map { it.label })
        assertTrue(sheet.choices.first().lit)
        assertEquals("Its last day is Thu 31 Dec, then it finishes", sheet.choices[1].line)
        assertEquals("Now 8 km; it finishes when the goal's number gets there", sheet.choices[3].line)
        assertNull(HabitUntilRules.named(row, HabitUntilRules.NONE, today))
        assertEquals(HabitUntilPick(today + 2, null), HabitUntilRules.named(row, HabitUntilRules.MONTH, today))
        assertEquals(HabitUntilPick(today + 29, null), HabitUntilRules.named(row, HabitUntilRules.DAYS_30, today))
        val pick = HabitUntilRules.named(row, HabitUntilRules.GOAL, today)!!
        assertEquals(HabitUntilPick(null, 2_000), pick)
        assertEquals("Runs until Run 20 km reaches 20 km", HabitUntilRules.savedLine(pick, goal))

        // A date set on another day shows as its own lit choice.
        val set = row.copy(untilDay = today + 10)
        val s2 = HabitUntilRules.sheet(set, today)
        assertEquals("Fri 8 Jan", s2.choices[1].label)
        assertTrue(s2.choices[1].lit)
        assertEquals("Fri 8 Jan", HabitUntilRules.row(set).value)

        // No goal with a number: no goal choice.
        assertEquals(3, HabitUntilRules.sheet(row.copy(untilGoal = null), today).choices.size)
    }
}
