package os.meka.core.domain

import os.meka.core.testing.SyncWorld
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Goals with habits and a daily plan, slice 1 (Meka 2026-12-29: "want to have habits attached to them and also plan like
 * daily plan"). His outline's shape, with invented goals: a year goal with three daily Do habits, one weekly habit and
 * three Avoid habits under it; a month goal; a goal due in 7 days with four linked tasks; five loose tasks in a priority
 * order. Each must show on Goals, Habits and Today on the right days.
 */
class GoalsShapeTest {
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
    private fun view() = g.view(fold.tasks.all())
    private fun todayView() = TodayProjection.project(fold.tasks.all(), world.clock.nowMs, window())
    private fun habitsTile() = DayTileRules.build(emptyList(), world.clock.nowMs, window(), null, view().habits, 0)
        .single { it.kind == DayTileKind.HABITS }

    private class Shape(
        val year: String, val month: String, val garage: String,
        val daily: List<String>, val weekly: String, val avoid: List<String>,
        val steps: List<String>, val loose: List<String>,
    )

    private fun later() { world.clock.nowMs += 1_000L }

    private fun build(): Shape {
        val year = g.addGoal("Get fitter", horizon = GoalHorizon.YEAR)
        val daily = listOf(
            g.addHabitToList("Stretch", avoid = false, list = HabitBoardRules.MORNING, goalId = year),
            g.addHabitToList("Walk after lunch", avoid = false, list = HabitBoardRules.ALL_DAY, goalId = year),
            g.addHabitToList("Lights out by eleven", avoid = false, list = HabitBoardRules.NIGHT, goalId = year),
        )
        val weekly = g.addHabitToList("Long run", avoid = false, list = HabitBoardRules.ALL_DAY, perWeek = 1, goalId = year)
        val avoid = listOf(
            g.addHabitToList("No takeaway", avoid = true, list = HabitBoardRules.ALL_DAY, goalId = year),
            g.addHabitToList("No phone in bed", avoid = true, list = HabitBoardRules.NIGHT, goalId = year),
            g.addHabitToList("No snacks after eight", avoid = true, list = HabitBoardRules.NIGHT, goalId = year),
        )
        val month = g.addGoal("Read two books", horizon = GoalHorizon.MONTH)
        later()
        val garage = g.addGoal("Clear the garage", horizon = GoalHorizon.WEEK)
        g.setGoalDue(garage, today() + 7)
        val steps = listOf("Book the tip run", "Buy boxes", "Sort the shelves", "Sell the old bike").map {
            later(); fold.tasks.create(NewTask(it, goalId = garage))
        }
        fold.tasks.setWhen(steps[1], today() + 2, null)
        // Five loose tasks, most important first.
        val loose = listOf("Renew the car insurance", "Call the plumber", "Pay the nursery", "Email Sam", "Order printer ink")
            .mapIndexed { i, t -> later(); fold.tasks.create(NewTask(t, priority = 5 - i)) }
        return Shape(year, month, garage, daily, weekly, avoid, steps, loose)
    }

    @Test
    fun goalsShowsEachGoalWithWhatSitsUnderIt() {
        val s = build()
        val v = view()
        assertEquals(listOf("Clear the garage", "Read two books", "Get fitter"), v.goals.map { it.title })
        val year = v.goals.single { it.id == s.year }
        assertEquals(7, year.habitCount)
        assertEquals("This year · 7 habits", year.meta)
        assertTrue(year.counted)
        assertEquals(7, v.habits.count { it.goalId == s.year })
        val garage = v.goals.single { it.id == s.garage }
        assertEquals(today() + 7, garage.dueDay)
        assertEquals(4, garage.tasksTotal)
        assertEquals("This week · ${GoalRules.dueLabel(today() + 7, today())} · 0 of 4 tasks", garage.meta)
        assertEquals("Book the tip run", garage.nextStep)
        val month = v.goals.single { it.id == s.month }
        assertFalse(month.counted)
        assertEquals("This month · set by hand", month.meta)
    }

    @Test
    fun habitsSitInTheirListsAsDoOrAvoidWithTheWeeklyOneCounted() {
        val s = build()
        val b = HabitBoardRules.board(view(), 6, HabitBoardRules.ALL)
        assertEquals(listOf(HabitBoardRules.MORNING, HabitBoardRules.ALL_DAY, HabitBoardRules.NIGHT), b.groups.map { it.title })
        assertEquals(listOf(1, 3, 3), b.groups.map { it.rows.size })
        val rows = b.groups.flatMap { it.rows }
        assertEquals((s.daily + s.weekly + s.avoid).toSet(), rows.map { it.id }.toSet())
        s.avoid.forEach { id -> assertTrue(rows.single { it.id == id }.meta.startsWith("Avoid"), rows.single { it.id == id }.meta) }
        val run = view().habits.single { it.id == s.weekly }
        assertEquals("0/1", run.countLabel)
        assertEquals(HabitPace.ON_TRACK, run.pace)
    }

    @Test
    fun todayHasTheDaysHabitsAndTasksInPriorityOrderAndTheRestOnTheirDays() {
        val s = build()
        // Thursday: the daily and Avoid habits are today's; the weekly one has days to spare.
        var tile = habitsTile()
        assertEquals(0, tile.value)
        assertEquals(6, tile.total)
        val t = todayView()
        assertEquals(s.loose[0], t.upNext?.id)
        assertEquals(s.loose.drop(1) + listOf(s.steps[0], s.steps[2], s.steps[3]), t.yourDay.map { it.id })
        assertFalse(t.yourDay.any { it.id == s.steps[1] })

        // A kept habit and a day kept off move the tile and the year goal.
        g.setHabitMark(s.daily[0], today(), HabitMark.DONE)
        g.setHabitMark(s.avoid[0], today(), HabitMark.DONE)
        tile = habitsTile()
        assertEquals(2, tile.value)
        assertEquals(6, tile.total)
        assertTrue(view().goals.single { it.id == s.year }.progressPct > 0)

        // Saturday: the weekly habit is due, and the step planned for Saturday is on Today.
        world.clock.nowMs += 2 * dayMs
        tile = habitsTile()
        assertEquals(0, tile.value)
        assertEquals(7, tile.total)
        assertEquals(HabitPace.DUE, view().habits.single { it.id == s.weekly }.pace)
        assertTrue(todayView().let { d -> listOfNotNull(d.upNext) + d.yourDay }.any { it.id == s.steps[1] })
    }
}
