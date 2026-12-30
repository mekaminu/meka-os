package os.meka.core.facade

import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import os.meka.core.domain.DayTileKind
import os.meka.core.domain.GoalHorizon
import os.meka.core.sync.InMemoryReplicaStore
import os.meka.core.sync.InMemoryServerOpStore
import os.meka.core.sync.SyncService
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Goals with habits, step 3: Plan my goals. His outline (invented goals) is read into proposals, nothing is written
 * until Keep, what he unticked is left out, everything lands on Goals, Habits, Today and the Day list, the Mac sees it,
 * and one Undo takes it all back.
 */
class GoalPlanFacadeTest {
    private var now = 1_794_477_600_000L // Thu 12 Nov 2026, 10:00 in London

    private val ops = InMemoryServerOpStore()

    private fun core(device: String) = MekaCore(
        householdId = "hh", deviceId = device, store = InMemoryReplicaStore(),
        transport = os.meka.core.testing.FaultyTransport(SyncService(ops)),
        secureRandom = Random(device.hashCode()), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    private val outline = """
        Get fitter this year
        - Stretch every morning
        - Walk after lunch daily
        - Lights out by eleven every night
        - Long run once a week
        - Avoid takeaway
        - No phone in bed
        - Don't snack after eight
        Read two books this month
        Clear the garage in a week
        - Book the tip run
        - Buy boxes on Saturday
        - Sort the shelves
        - Sell the old bike
        Tasks
        - Renew the car insurance
        - Call the plumber
        - Pay the nursery
        - Email Sam
        - Order printer ink
    """.trimIndent()

    @Test
    fun hisOutlineIsKeptInOneGoAndUndoneInOne() = runTest {
        val fold = core("android")
        val mac = core("mac")
        fold.tick()
        val today = fold.goalsView.value.today

        val plan = fold.readGoalPlan(outline)
        assertEquals(3, plan.newGoals)
        assertEquals(7, plan.habits)
        assertEquals(9, plan.tasks)
        assertTrue(fold.goalsView.value.goals.isEmpty(), "nothing is added before Keep")

        // He unticks one loose task.
        val ink = plan.rows.single { it.title == "Order printer ink" }.key
        val ticked = os.meka.core.domain.GoalPlanRules.toggle(plan, os.meka.core.domain.GoalPlanRules.allKeys(plan), ink)
        val kept = fold.keepGoalPlan(plan, ticked.toList())
        assertEquals("Added 3 goals, 7 habits and 8 tasks", kept.line)

        val v = fold.goalsView.value
        assertEquals(listOf("Clear the garage", "Read two books", "Get fitter"), v.goals.map { it.title })
        val year = v.goals.single { it.title == "Get fitter" }
        assertEquals(GoalHorizon.YEAR, year.horizon)
        assertEquals("This year · 7 habits", year.meta)
        val garage = v.goals.single { it.title == "Clear the garage" }
        assertEquals(today + 7, garage.dueDay)
        assertEquals(4, garage.tasksTotal)
        assertEquals(listOf(1, 4, 2), fold.habitBoard().groups.map { it.rows.size })
        assertEquals(3, v.habits.count { it.goalId == year.id && it.avoid })

        // Today: the loose tasks in his order, the undated steps, not Saturday's step or what he unticked; six habits
        // today (not the weekly one yet).
        val t = fold.today.value
        val onToday = (listOfNotNull(t.upNext) + t.yourDay).map { it.title }
        val loose = listOf("Renew the car insurance", "Call the plumber", "Pay the nursery", "Email Sam")
        assertEquals(loose, onToday.filter { it in loose })
        assertTrue(onToday.containsAll(listOf("Book the tip run", "Sort the shelves", "Sell the old bike")))
        assertTrue(onToday.none { it == "Buy boxes" || it == "Order printer ink" })
        assertEquals(6, t.dayTiles.single { it.kind == DayTileKind.HABITS }.total)
        // The Day list: Saturday has the step planned for it.
        assertTrue(fold.dayList(fold.weekBoard.value, today + 2, timesOn = false)!!.rows.any { it.title == "Buy boxes" })

        // The Mac sees it.
        fold.syncNow(); mac.syncNow()
        assertEquals(3, mac.goalsView.value.goals.size)
        assertEquals(7, mac.goalsView.value.habits.size)

        // Reading it again proposes nothing new: the goals take what's under them, nothing twice.
        val again = fold.readGoalPlan(outline)
        assertEquals(0, again.newGoals)
        assertEquals(listOf("Order printer ink"), again.rows.filter { it.isTask }.map { it.title })

        // One Undo takes it all back.
        fold.undoGoalPlan(kept)
        assertTrue(fold.goalsView.value.goals.isEmpty())
        assertTrue(fold.goalsView.value.habits.isEmpty())
        assertTrue(fold.today.value.upNext == null && fold.today.value.yourDay.isEmpty())
        fold.syncNow(); mac.syncNow()
        assertTrue(mac.goalsView.value.goals.isEmpty())
    }

    @Test
    fun whatSitsUnderAnUntickedGoalIsNotKept() = runTest {
        val fold = core("android")
        fold.tick()
        val plan = fold.readGoalPlan("Get fitter this year\n- Stretch every morning\nRead two books this month\n- Pick the first book")
        val fit = plan.rows.first().key
        // Even if a client sends the habit without its goal, it isn't kept alone.
        val ticked = os.meka.core.domain.GoalPlanRules.allKeys(plan) - fit
        val kept = fold.keepGoalPlan(plan, ticked.toList())
        assertEquals("Added 1 goal and 1 task", kept.line)
        assertEquals(listOf("Read two books"), fold.goalsView.value.goals.map { it.title })
        assertTrue(fold.goalsView.value.habits.isEmpty())
    }
    /** A goal's number from his outline, and a habit that runs until it: kept, it finishes itself when reached. */
    @Test
    fun aNumberFromTheOutlineAndAHabitThatRunsUntilIt() = runTest {
        val fold = core("android")
        val mac = core("mac")
        fold.tick()
        val plan = fold.readGoalPlan("Run 100 km this year\n- Long run once a week until 20 km\n- Stretch every morning")
        assertEquals("Year goal · to reach 100 km", plan.rows.first().meta)
        val kept = fold.keepGoalPlan(plan, os.meka.core.domain.GoalPlanRules.allKeys(plan).toList())
        assertEquals("Added 1 goal and 2 habits", kept.line)
        val goal = fold.goalsView.value.goals.single()
        assertEquals("100 km", goal.metric?.targetText)
        val longRun = fold.goalsView.value.habits.single { it.title == "Long run" }

        // Read again on the Mac: the goal he has now carries its number, so the habit's end reads the same.
        fold.syncNow(); mac.syncNow(); mac.tick()
        val again = mac.readGoalPlan("Run 100 km\n- Easy jog daily until 50 km")
        assertEquals(5_000L, again.rows.single { it.isHabit }.untilX100)

        fold.addGoalUpdate(goal.id, "+19"); fold.tick()
        assertTrue(fold.goalsView.value.habits.any { it.id == longRun.id })
        fold.addGoalUpdate(goal.id, "+1"); fold.tick()
        assertTrue(fold.goalsView.value.habits.none { it.id == longRun.id }, "finished at 20 km")
        assertTrue(fold.goalsView.value.habits.any { it.title == "Stretch" })

        fold.undoGoalPlan(kept)
        assertTrue(fold.goalsView.value.goals.isEmpty())
    }
}
