package os.meka.core.facade

import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import os.meka.core.domain.DayTileKind
import os.meka.core.domain.GoalHorizon
import os.meka.core.domain.HabitBoardRules
import os.meka.core.domain.HabitMark
import os.meka.core.sync.InMemoryReplicaStore
import os.meka.core.sync.InMemoryServerOpStore
import os.meka.core.sync.SyncService
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Goals with habits and a daily plan, slice 1 (Meka 2026-12-29): his outline's shape, with invented goals, set up on the
 * Fold through the facade: a year goal with three daily Do habits, one weekly habit and three Avoid habits towards it; a
 * month goal; a goal due in 7 days with four steps; five loose tasks, most important first. It shows on Goals, Habits,
 * Today and the Day list on the right days, and the Mac sees the same goals and habits.
 */
class GoalsShapeFacadeTest {
    private var now = 1_794_477_600_000L // Thu 12 Nov 2026, 10:00 in London

    private val ops = InMemoryServerOpStore()

    private fun core(device: String) = MekaCore(
        householdId = "hh", deviceId = device, store = InMemoryReplicaStore(),
        transport = os.meka.core.testing.FaultyTransport(SyncService(ops)),
        secureRandom = Random(device.hashCode()), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    @Test
    fun hisOutlineShowsOnGoalsHabitsTodayAndTheDayListOnBothApps() = runTest {
        val fold = core("android")
        val mac = core("mac")
        fold.tick()
        val today = fold.goalsView.value.today

        val loose = listOf("Renew the car insurance", "Call the plumber", "Pay the nursery", "Email Sam", "Order printer ink")
            .map { now += 1_000L; fold.addTask(it) }
        val year = fold.addGoal("Get fitter", null, GoalHorizon.YEAR)
        val daily = listOf(
            fold.addHabitTowards(year, "Stretch", avoid = false, list = HabitBoardRules.MORNING, perWeek = 7),
            fold.addHabitTowards(year, "Walk after lunch", avoid = false, list = HabitBoardRules.ALL_DAY, perWeek = 7),
            fold.addHabitTowards(year, "Lights out by eleven", avoid = false, list = HabitBoardRules.NIGHT, perWeek = 7),
        )
        val weekly = fold.addHabitTowards(year, "Long run", avoid = false, list = HabitBoardRules.ALL_DAY, perWeek = 1)
        val avoid = listOf(
            fold.addHabitTowards(year, "No takeaway", avoid = true, list = HabitBoardRules.ALL_DAY, perWeek = 7),
            fold.addHabitTowards(year, "No phone in bed", avoid = true, list = HabitBoardRules.NIGHT, perWeek = 7),
            fold.addHabitTowards(year, "No snacks after eight", avoid = true, list = HabitBoardRules.NIGHT, perWeek = 7),
        )
        fold.addGoal("Read two books", null, GoalHorizon.MONTH)
        now += 1_000L
        val garage = fold.addGoal("Clear the garage", null, GoalHorizon.WEEK)
        fold.setGoalDue(garage, today + 7)
        val steps = listOf("Book the tip run", "Buy boxes", "Sort the shelves", "Sell the old bike")
            .map { now += 1_000L; fold.addGoalStep(garage, it) }
        fold.setWhen(steps[1], today + 2, null)

        // Goals: the week goal, the month goal, the year goal with its seven habits.
        val v = fold.goalsView.value
        assertEquals(listOf("Clear the garage", "Read two books", "Get fitter"), v.goals.map { it.title })
        assertEquals("This year · 7 habits", v.goals.single { it.id == year }.meta)
        val g = v.goals.single { it.id == garage }
        assertEquals(4, g.tasksTotal)
        assertEquals(today + 7, g.dueDay)
        assertEquals("Book the tip run", g.nextStep)
        assertEquals((daily + weekly + avoid).toSet(), v.habits.filter { it.goalId == year }.map { it.id }.toSet())

        // Habits: Morning, All day and Night time, the Avoid ones marked so, the weekly one counted 0/1.
        val b = fold.habitBoard()
        assertEquals(listOf(HabitBoardRules.MORNING, HabitBoardRules.ALL_DAY, HabitBoardRules.NIGHT), b.groups.map { it.title })
        assertEquals(listOf(1, 3, 3), b.groups.map { it.rows.size })
        val rows = b.groups.flatMap { it.rows }
        avoid.forEach { id -> assertTrue(rows.single { it.id == id }.meta.startsWith("Avoid")) }
        assertEquals("0/1", v.habits.single { it.id == weekly }.countLabel)

        // Today: the loose tasks first in his order, then the steps with no day; six habits today (not the weekly one yet).
        var t = fold.today.value
        assertEquals(loose[0], t.upNext?.id)
        assertEquals(loose.drop(1) + listOf(steps[0], steps[2], steps[3]), t.yourDay.map { it.id })
        assertFalse(t.yourDay.any { it.id == steps[1] })
        var tile = t.dayTiles.single { it.kind == DayTileKind.HABITS }
        assertEquals(0, tile.value)
        assertEquals(6, tile.total)
        fold.setHabitMark(daily[0], today, HabitMark.DONE)
        fold.setHabitMark(avoid[0], today, HabitMark.DONE)
        tile = fold.today.value.dayTiles.single { it.kind == DayTileKind.HABITS }
        assertEquals(2, tile.value)
        assertTrue(fold.goalsView.value.goals.single { it.id == year }.progressPct > 0)

        // The Day list: Saturday has the step planned for it.
        val sat = fold.dayList(fold.weekBoard.value, today + 2, timesOn = false)!!
        assertTrue(sat.rows.any { it.title == "Buy boxes" })

        // The Mac sees the same goals and habits.
        fold.syncNow(); mac.syncNow()
        val onMac = mac.goalsView.value
        assertEquals(listOf("Clear the garage", "Read two books", "Get fitter"), onMac.goals.map { it.title })
        assertEquals(7, onMac.habits.count { it.goalId == year })
        assertEquals(listOf(1, 3, 3), mac.habitBoard().groups.map { it.rows.size })

        // Saturday: the weekly habit joins today's habits and the planned step is on Today.
        now += 2 * 86_400_000L
        fold.tick()
        t = fold.today.value
        tile = t.dayTiles.single { it.kind == DayTileKind.HABITS }
        assertEquals(7, tile.total)
        assertTrue((listOfNotNull(t.upNext) + t.yourDay).any { it.id == steps[1] })
    }
}
