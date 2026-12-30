package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Goals with habits, step 3: Plan my goals reads an outline into proposals (invented goals only). */
class GoalPlanTest {
    private val today = CivilDate.toEpochDay(2026, 11, 12) // Thu 12 Nov 2026

    private val outline = """
        Get fitter this year
          - Stretch every morning
          - Walk after lunch daily
          - Lights out by eleven every night
          - Long run once a week
          - Avoid takeaway
          - No phone in bed
          - Don't snack after eight
        Read two books (month)
        Clear the garage in a week
          - Book the tip run
          - Buy boxes on Saturday
          - Sort the shelves
          - Sell the old bike
        Tasks
          - Renew the car insurance
          - Call the plumber tomorrow
          - Pay the nursery
          - Email Sam
          - Order printer ink
    """.trimIndent()

    @Test
    fun hisOutlineReadsIntoGoalsHabitsAndTasks() {
        val plan = GoalPlanRules.read(outline, today)
        val goals = plan.rows.filter { it.isGoal }
        assertEquals(listOf("Get fitter", "Read two books", "Clear the garage"), goals.map { it.title })
        assertEquals(listOf(GoalHorizon.YEAR, GoalHorizon.MONTH, GoalHorizon.WEEK), goals.map { it.horizon })
        assertEquals(today + 7, goals[2].dueDay)
        assertEquals("Week goal · by Thu 19 Nov", goals[2].meta)

        val habits = plan.rows.filter { it.isHabit }
        assertEquals(
            listOf("Stretch", "Walk after lunch", "Lights out by eleven", "Long run", "No takeaway", "No phone in bed", "Don't snack after eight"),
            habits.map { it.title },
        )
        assertTrue(habits.all { it.parentKey == goals[0].key })
        assertEquals(listOf(false, false, false, false, true, true, true), habits.map { it.avoid })
        assertEquals(listOf(7, 7, 7, 1, 7, 7, 7), habits.map { it.perWeek })
        assertEquals(
            listOf(HabitBoardRules.MORNING, HabitBoardRules.ALL_DAY, HabitBoardRules.NIGHT, HabitBoardRules.ALL_DAY,
                HabitBoardRules.ALL_DAY, HabitBoardRules.NIGHT, HabitBoardRules.ALL_DAY),
            habits.map { it.list },
        )
        assertEquals("Habit · Morning · every day", habits[0].meta)
        assertEquals("Habit · All day · once a week", habits[3].meta)
        assertEquals("Avoid · All day · every day", habits[4].meta)

        val tasks = plan.rows.filter { it.isTask }
        assertEquals(
            listOf("Book the tip run", "Buy boxes", "Sort the shelves", "Sell the old bike",
                "Renew the car insurance", "Call the plumber", "Pay the nursery", "Email Sam", "Order printer ink"),
            tasks.map { it.title },
        )
        assertTrue(tasks.take(4).all { it.parentKey == goals[2].key })
        assertTrue(tasks.drop(4).all { it.parentKey == null })
        assertEquals(today + 2, tasks[1].day) // Saturday
        assertEquals(today + 1, tasks[5].day)
        assertEquals("Task · tomorrow · not under a goal", tasks[5].meta)
        assertEquals("3 goals, 7 habits and 9 tasks to choose from", GoalPlanRules.readyLine(plan))
    }

    @Test
    fun headingsAndPrefixesSayWhatTheLinesAre() {
        val plan = GoalPlanRules.read(
            "Year goal: Learn Spanish\n  Habits:\n    Practise 15 minutes 5 days a week\n  Avoid:\n    Skipping lessons\n  Steps:\n    Buy the course",
            today,
        )
        val g = plan.rows.first()
        assertEquals("Learn Spanish", g.title)
        assertEquals(GoalHorizon.YEAR, g.horizon)
        val h = plan.rows.filter { it.isHabit }
        assertEquals(listOf("Practise 15 minutes", "Skipping lessons"), h.map { it.title })
        assertEquals(listOf(5, 7), h.map { it.perWeek })
        assertEquals(listOf(false, true), h.map { it.avoid })
        assertEquals("Buy the course", plan.rows.single { it.isTask }.title)
        assertTrue(plan.rows.drop(1).all { it.parentKey == g.key })
    }

    @Test
    fun aLineWithLinesUnderItIsAGoalUnderItsGoal() {
        val plan = GoalPlanRules.read("Get fitter this year\n- Run a 10k\n  - Run three times a week\n  - Buy running shoes", today)
        val sub = plan.rows[1]
        assertTrue(sub.isGoal)
        assertEquals(plan.rows[0].key, sub.parentKey)
        assertEquals(GoalHorizon.QUARTER, sub.horizon) // one step shorter than the year goal
        assertEquals(3, plan.rows[2].perWeek)
        assertEquals("Run", plan.rows[2].title)
        assertEquals(sub.key, plan.rows[3].parentKey)
    }

    @Test
    fun whatHeAlreadyHasIsNotProposedTwice() {
        val plan = GoalPlanRules.read(
            "Get fitter\n- Stretch every morning\n- Drink water daily\n- Book the gym",
            today, existingGoals = mapOf("get fitter" to "g-1"), existingHabits = listOf("Stretch"), openTasks = listOf("book the gym"),
        )
        assertEquals("g-1", plan.rows[0].existingGoalId)
        assertEquals("Already a goal · what's under it is added to it", plan.rows[0].meta)
        assertEquals(listOf("Drink water"), plan.rows.filter { it.isHabit }.map { it.title })
        assertTrue(plan.rows.none { it.isTask })
        assertEquals("1 habit to choose from", GoalPlanRules.readyLine(plan))
        assertTrue(GoalPlanRules.read("Get fitter", today, existingGoals = mapOf("Get fitter" to "g-1")).isEmpty)
        assertTrue(GoalPlanRules.read("   \n\n", today).isEmpty)
    }

    @Test
    fun ordinaryWordsAreNotDaysOrHorizons() {
        assertEquals("Have a great year", GoalPlanRules.read("Have a great year", today).rows[0].title)
        val t = GoalPlanRules.read("Tasks\n- Sit in the sun\n- Fix the bike by Fri", today).rows.filter { it.isTask }
        assertEquals(listOf("Sit in the sun", "Fix the bike"), t.map { it.title })
        assertNull(t[0].day)
        assertEquals(today + 1, t[1].day)
        assertEquals("Take a day off", GoalPlanRules.read("Rest\n- Take a day off", today).rows[1].title)
        assertTrue(GoalPlanRules.read("Rest\n- Take a day off", today).rows[1].isTask)
    }

    @Test
    fun aHabitMayCarryItsLastDay() {
        val h = GoalPlanRules.read("Habits\n- Walk daily until 31 Dec", today).rows.single()
        assertTrue(h.isHabit)
        assertNull(h.parentKey)
        assertEquals("Walk", h.title)
        assertEquals(CivilDate.toEpochDay(2026, 12, 31), h.untilDay)
        assertEquals("Habit · All day · every day · until Thu 31 Dec", h.meta)
    }

    @Test
    fun aGoalsNumberAndAHabitThatRunsUntilIt() {
        val plan = GoalPlanRules.read(
            "Run 100 km this year\n" +
                "- Long run once a week until 20 km\n" +
                "- Parkrun once a week till I reach 50 km\n" +
                "- Stretch every morning until the goal is reached\n" +
                "- Swim twice a week until 30 laps\n" +
                "Save £2,000 by 31 Dec\n" +
                "- Put money aside weekly until I've saved £500\n" +
                "Get fitter\n" +
                "- Walk daily until 10 km",
            today,
        )
        val (run, save, fit) = plan.rows.filter { it.isGoal }
        assertEquals("Run 100 km", run.title)
        assertEquals(10_000L, run.targetX100)
        assertEquals("100 km", run.targetText)
        assertEquals("Year goal · to reach 100 km", run.meta)
        assertEquals("£2,000", save.targetText)
        assertEquals("Quarter goal · to reach £2,000 · by Thu 31 Dec", save.meta)
        assertNull(fit.targetText)
        assertEquals("Month goal", fit.meta)

        val h = plan.rows.filter { it.isHabit }
        assertEquals(listOf("Long run", "Parkrun", "Stretch", "Swim until 30 laps", "Put money aside", "Walk until 10 km"), h.map { it.title })
        assertEquals(listOf(2_000L, 5_000L, 10_000L, null, 50_000L, null), h.map { it.untilX100 })
        assertEquals("Habit · All day · once a week · until the goal reaches 20 km", h[0].meta)
        assertEquals("Habit · Morning · every day · until the goal reaches 100 km", h[2].meta)
        assertEquals("Habit · All day · once a week · until the goal reaches £500", h[4].meta)
        assertEquals("Habit · All day · every day", h[5].meta)
        assertTrue(h.all { it.untilDay == null })

        // A goal he already has keeps its own number; a habit under it can follow it.
        val again = GoalPlanRules.read(
            "Get fitter\n- Walk daily until 10 km", today,
            existingGoals = mapOf("Get fitter" to "g1"), existingNumbers = mapOf("Get fitter" to (5_000L to "km")),
        )
        val walk = again.rows.single { it.isHabit }
        assertEquals("Walk", walk.title)
        assertEquals(1_000L, walk.untilX100)
        assertNull(again.rows.first().targetX100)
        // A date is still a date; "up to" isn't an end.
        assertEquals(CivilDate.toEpochDay(2026, 12, 31), GoalPlanRules.read("Run 100 km\n- Run daily until 31 Dec", today).rows[1].untilDay)
        assertEquals("Walk up to 5 km", GoalPlanRules.read("Run 100 km\n- Walk up to 5 km every day", today).rows[1].title)
    }

    @Test
    fun untickingAGoalUnticksWhatIsUnderIt() {
        val plan = GoalPlanRules.read(outline, today)
        val all = GoalPlanRules.allKeys(plan)
        val fit = plan.rows.first().key
        val off = GoalPlanRules.toggle(plan, all, fit)
        assertEquals(all.size - 8, off.size)
        val stretch = plan.rows.first { it.title == "Stretch" }.key
        val back = GoalPlanRules.toggle(plan, off, stretch)
        assertEquals(setOf(fit, stretch), back - off)
        assertEquals("Keep ${all.size}", GoalPlanRules.keepLabel(all.size))
        assertEquals("Added 2 goals, 7 habits and 1 task", GoalPlanRules.keptLine(2, 7, 1))
        assertEquals("Added 1 goal", GoalPlanRules.keptLine(1, 0, 0))
    }
}
