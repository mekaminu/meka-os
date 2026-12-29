package os.meka.core.domain

import os.meka.core.testing.SyncWorld
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Goals with habits, step 4: a goal's page shows its habits with today's marks, its open tasks and "Today for this goal". */
class GoalTodayTest {
    private val world = SyncWorld()
    private val dayMs = CivilDate.DAY_MS
    private var n = 0
    private val fold = world.device("android")
    private val g = Goals(fold.replica, { "G${n++}" }, { world.clock.nowMs })

    init {
        // Thu 12 Nov 2026, 10:00 UTC.
        world.clock.nowMs = CivilDate.toEpochDay(2026, 11, 12) * dayMs + 10 * 3_600_000L
    }

    private fun today() = world.clock.nowMs.floorDiv(dayMs)
    private fun window() = DayWindow(today() * dayMs, (today() + 1) * dayMs)
    private fun later() { world.clock.nowMs += 1_000L }
    private fun goalToday(goalId: String): GoalToday {
        val all = fold.tasks.all()
        val t = TodayProjection.project(all, world.clock.nowMs, window())
        val ids = (listOfNotNull(t.upNext) + t.yourDay).map { it.id }.toSet()
        return GoalTodayRules.view(goalId, g.view(all).habits, all, ids, today()) { it.floorDiv(dayMs) }
    }

    @Test
    fun aYearGoalShowsItsHabitsWithTodaysMarksAndTheLine() {
        val year = g.addGoal("Get fitter", horizon = GoalHorizon.YEAR)
        val stretch = g.addHabitToList("Stretch", avoid = false, list = HabitBoardRules.MORNING, goalId = year)
        val walk = g.addHabitToList("Walk after lunch", avoid = false, list = HabitBoardRules.ALL_DAY, goalId = year)
        val run = g.addHabitToList("Long run", avoid = false, list = HabitBoardRules.ALL_DAY, perWeek = 1, goalId = year)
        val takeaway = g.addHabitToList("No takeaway", avoid = true, list = HabitBoardRules.ALL_DAY, goalId = year)
        val bed = g.addHabitToList("No phone in bed", avoid = true, list = HabitBoardRules.NIGHT, goalId = year)
        g.addHabitToList("Floss", avoid = false, list = HabitBoardRules.NIGHT) // not this goal's

        var v = goalToday(year)
        // By list, Do before Avoid, then by the day added and name.
        assertEquals(listOf(stretch, run, walk, takeaway, bed), v.habits.map { it.id })
        assertEquals("Today for this goal: 4 habits", v.line)
        assertEquals("Not yet today", v.habits.first().markLine)
        // Thursday: the weekly run has days to spare, so it isn't today's.
        val r = v.habits.single { it.id == run }
        assertFalse(r.onToday)
        assertEquals("0/1 this week", r.markLine)
        assertEquals(7, v.habits.first().dots.size)

        g.setHabitMark(stretch, today(), HabitMark.DONE)
        g.setHabitMark(takeaway, today(), HabitMark.DONE)
        g.setHabitMark(walk, today(), HabitMark.MISSED)
        g.setHabitMark(bed, today(), HabitMark.MISSED)
        v = goalToday(year)
        assertEquals("Kept today", v.habits.single { it.id == stretch }.markLine)
        assertEquals("Kept off today", v.habits.single { it.id == takeaway }.markLine)
        assertEquals("Missed today", v.habits.single { it.id == walk }.markLine)
        assertEquals("Slipped today", v.habits.single { it.id == bed }.markLine)
        assertEquals(HabitMark.DONE, v.habits.single { it.id == stretch }.dots.last())
        assertTrue(v.habits.single { it.id == stretch }.spoken.startsWith("Stretch, Kept today, Done 1 of the last 7 days"))

        // Saturday: the weekly run is due.
        world.clock.nowMs += 2 * dayMs
        v = goalToday(year)
        assertTrue(v.habits.single { it.id == run }.onToday)
        assertEquals("Today for this goal: 5 habits", v.line)
    }

    @Test
    fun aWeekGoalShowsItsOpenTasksTodaysFirst() {
        val garage = g.addGoal("Clear the garage", horizon = GoalHorizon.WEEK)
        g.setGoalDue(garage, today() + 7)
        val steps = listOf("Book the tip run", "Buy boxes", "Sort the shelves", "Sell the old bike").map {
            later(); fold.tasks.create(NewTask(it, goalId = garage))
        }
        fold.tasks.setWhen(steps[1], today() + 2, null)
        fold.tasks.setWhen(steps[3], today() + 1, null)
        later(); fold.tasks.create(NewTask("Email Sam")) // loose
        val v = goalToday(garage)
        assertEquals(listOf(steps[0], steps[2], steps[3], steps[1]), v.tasks.map { it.id })
        assertEquals(listOf("Today", "Today", "Tomorrow", CivilDate.shortLabel(today() + 2)), v.tasks.map { it.whenLine })
        assertEquals("Today for this goal: 2 tasks", v.line)
        assertNull(v.moreTasks)
        assertTrue(v.habits.isEmpty())

        fold.tasks.complete(steps[0])
        assertEquals("Today for this goal: 1 task", goalToday(garage).line)
    }

    @Test
    fun aGoalWithNothingTodaySaysSoAndLongListsAreCut() {
        val month = g.addGoal("Read two books", horizon = GoalHorizon.MONTH)
        assertEquals(GoalTodayRules.NOTHING_TODAY, goalToday(month).line)
        repeat(7) { i -> later(); val id = fold.tasks.create(NewTask("Chapter ${i + 1}", goalId = month)); fold.tasks.setWhen(id, today() + 3 + i, null) }
        val v = goalToday(month)
        assertEquals(GoalTodayRules.TASKS_SHOWN, v.tasks.size)
        assertEquals("+ 2 more tasks", v.moreTasks)
        assertEquals(GoalTodayRules.NOTHING_TODAY, v.line)
        assertEquals("Today for this goal: 3 habits · 1 task", GoalTodayRules.line(3, 1))
        assertEquals("Habit towards Read two books", GoalTodayRules.towardsSheet("Read two books").title)
    }
}
