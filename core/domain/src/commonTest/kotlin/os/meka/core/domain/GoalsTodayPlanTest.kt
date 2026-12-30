package os.meka.core.domain

import os.meka.core.testing.SyncWorld
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Goals with habits, step 5: "From your goals today" on the Day list, kept or dropped per row. */
class GoalsTodayPlanTest {
    private val world = SyncWorld()
    private val dayMs = CivilDate.DAY_MS
    private var n = 0
    private val fold = world.device("android")
    private val g = Goals(fold.replica, { "G${n++}" }, { world.clock.nowMs })

    init {
        // Thu 12 Nov 2026, 08:00 UTC.
        world.clock.nowMs = CivilDate.toEpochDay(2026, 11, 12) * dayMs + 8 * 3_600_000L
    }

    private fun today() = world.clock.nowMs.floorDiv(dayMs)
    private fun later() { world.clock.nowMs += 1_000L }
    private fun onToday(): Set<String> {
        val all = fold.tasks.all()
        return all.filter { !it.lifecycle.isTerminal && TaskWhenRules.dayOf(it, today(), LocalCalendar.UTC) == today() && it.boardWeek == null }.map { it.id }.toSet()
    }
    private fun card(choice: GoalsTodayChoice = GoalsTodayChoice.NONE): GoalsTodayCard? {
        val all = fold.tasks.all()
        val v = g.view(all)
        return GoalsTodayRules.card(v.goals, v.habits, all, onToday(), choice, today()) { it.floorDiv(dayMs) }
    }

    @Test
    fun theDaysHabitsByListThenTheNextTaskOfEachGoal() {
        val year = g.addGoal("Get fitter", horizon = GoalHorizon.YEAR)
        val stretch = g.addHabitToList("Stretch", avoid = false, list = HabitBoardRules.MORNING, goalId = year)
        val walk = g.addHabitToList("Walk after lunch", avoid = false, list = HabitBoardRules.ALL_DAY, goalId = year)
        val snack = g.addHabitToList("No snacks after eight", avoid = true, list = HabitBoardRules.NIGHT, goalId = year)
        g.addHabitToList("Long run", avoid = false, list = HabitBoardRules.ALL_DAY, perWeek = 1, goalId = year) // not due Thursday
        g.addHabitToList("Floss", avoid = false, list = HabitBoardRules.NIGHT) // no goal
        val books = g.addGoal("Read two books", horizon = GoalHorizon.MONTH)
        later(); val ch2 = fold.tasks.create(NewTask("Chapter 2", goalId = books)); fold.tasks.setWhen(ch2, today() + 4, null)
        later(); val ch1 = fold.tasks.create(NewTask("Chapter 1", goalId = books)); fold.tasks.setWhen(ch1, today() + 1, null)
        val garage = g.addGoal("Clear the garage", horizon = GoalHorizon.WEEK)
        later(); fold.tasks.create(NewTask("Buy boxes", goalId = garage)) // on today already: nothing suggested for it

        val c = card()!!
        assertEquals(GoalsTodayRules.TITLE, c.title)
        assertEquals(listOf(GoalsTodayRules.habitKey(stretch), GoalsTodayRules.habitKey(walk), GoalsTodayRules.habitKey(snack), GoalsTodayRules.taskKey(ch1)), c.keys)
        assertEquals(listOf("Morning", "All day", "Night time", GoalsTodayRules.TASKS_SECTION), c.open.map { it.section })
        assertEquals("Keep off · Get fitter", c.open[2].detail)
        assertEquals("Read two books · due tomorrow", c.open[3].detail)
        assertEquals("3 habits and 1 task to plan", c.line)
        assertEquals("Stretch, Morning, Get fitter", c.open[0].spoken)
    }

    @Test
    fun keepAndDropAreForTodayOnlyAndKeptHabitsWaitForTheirTick() {
        val year = g.addGoal("Get fitter", horizon = GoalHorizon.YEAR)
        val stretch = g.addHabitToList("Stretch", avoid = false, list = HabitBoardRules.MORNING, goalId = year)
        val walk = g.addHabitToList("Walk after lunch", avoid = false, list = HabitBoardRules.ALL_DAY, goalId = year)
        var choice = GoalsTodayRules.choose(GoalsTodayChoice.NONE, today(), listOf(GoalsTodayRules.habitKey(stretch)), keep = true)
        choice = GoalsTodayRules.choose(choice, today(), listOf(GoalsTodayRules.habitKey(walk)), keep = false)
        // Through the synced fields and back.
        choice = GoalsTodayRules.read(GoalsTodayRules.fields(choice), today())

        var c = card(choice)!!
        assertTrue(c.open.isEmpty())
        assertEquals(listOf(stretch), c.kept.map { it.id })
        assertEquals("Kept for today: 1 habit", c.line)

        g.setHabitMark(stretch, today(), HabitMark.DONE)
        assertNull(card(choice))

        // Tomorrow starts fresh.
        world.clock.nowMs += dayMs
        assertEquals(GoalsTodayChoice.NONE, GoalsTodayRules.read(GoalsTodayRules.fields(choice), today()))
        c = card(GoalsTodayRules.read(GoalsTodayRules.fields(choice), today()))!!
        assertEquals(2, c.open.size)
    }

    @Test
    fun aMarkedHabitIsntSuggestedAndLinesRead() {
        val year = g.addGoal("Get fitter", horizon = GoalHorizon.YEAR)
        val stretch = g.addHabitToList("Stretch", avoid = false, list = HabitBoardRules.MORNING, goalId = year)
        g.setHabitMark(stretch, today(), HabitMark.MISSED)
        assertNull(card())
        val stretchRow = GoalsTodayRow("h:1", GoalsTodayKind.HABIT, "1", "Stretch", "Morning", "Get fitter")
        val task = GoalsTodayRow("t:2", GoalsTodayKind.TASK, "2", "Chapter 1", GoalsTodayRules.TASKS_SECTION, "Read · due tomorrow")
        assertEquals("Kept “Stretch” for today", GoalsTodayRules.chosenLine(listOf(stretchRow), true))
        assertEquals("Moved “Chapter 1” to today", GoalsTodayRules.chosenLine(listOf(task), true))
        assertEquals("Dropped “Stretch” for today", GoalsTodayRules.chosenLine(listOf(stretchRow), false))
        assertEquals("Kept 2 for today", GoalsTodayRules.chosenLine(listOf(stretchRow, task), true))
        assertEquals("1 habit and 2 tasks to plan", GoalsTodayRules.line(1, 2, 0))
    }
}
