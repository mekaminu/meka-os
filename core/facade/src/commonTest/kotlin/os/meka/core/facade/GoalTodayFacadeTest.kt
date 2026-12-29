package os.meka.core.facade

import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import os.meka.core.domain.GoalHorizon
import os.meka.core.domain.HabitBoardRules
import os.meka.core.domain.HabitMark
import os.meka.core.sync.InMemoryReplicaStore
import os.meka.core.sync.InMemoryServerOpStore
import os.meka.core.sync.SyncService
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Goals with habits, step 4 (Meka 2026-12-29): a goal's page shows its habits with today's mark, its open tasks and
 * "Today for this goal", a habit added from the goal ("+ Habit towards this") shows there at once, and the Mac reads
 * the same. Invented goals only.
 */
class GoalTodayFacadeTest {
    private var now = 1_798_538_400_000L // Tue 29 Dec 2026, 10:00 in London

    private val ops = InMemoryServerOpStore()

    private fun core(device: String) = MekaCore(
        householdId = "hh", deviceId = device, store = InMemoryReplicaStore(),
        transport = os.meka.core.testing.FaultyTransport(SyncService(ops)),
        secureRandom = Random(device.hashCode()), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    @Test
    fun aGoalsPageShowsTodaysHabitsAndTasksOnBothDevices() = runTest {
        val fold = core("android")
        val mac = core("mac")
        fold.tick()
        val year = fold.addGoal("Get fitter", null, GoalHorizon.YEAR)
        assertEquals("Nothing for this goal today", fold.goalToday(year).line)

        val stretch = fold.addHabitTowards(year, "Stretch", avoid = false, list = HabitBoardRules.MORNING, perWeek = 7)
        val takeaway = fold.addHabitTowards(year, "No takeaway", avoid = true, list = HabitBoardRules.ALL_DAY, perWeek = 7)
        fold.addHabitTowards(year, "Long run", avoid = false, list = HabitBoardRules.ALL_DAY, perWeek = 1)
        val shoes = fold.addTask("Buy running shoes")
        fold.setTaskGoal(shoes, year)
        fold.addTask("Email Sam")
        fold.tick()

        var v = fold.goalToday(year)
        assertEquals(listOf("Stretch", "Long run", "No takeaway"), v.habits.map { it.title })
        assertEquals(listOf("Buy running shoes"), v.tasks.map { it.title })
        assertEquals("Today", v.tasks.single().whenLine)
        assertTrue(v.line.startsWith("Today for this goal: "), v.line)
        assertTrue(v.line.endsWith(" · 1 task"), v.line)

        fold.setHabitDone(stretch, true)
        fold.setHabitMark(takeaway, fold.goalsView.value.today, HabitMark.MISSED)
        fold.tick()
        v = fold.goalToday(year)
        assertEquals("Kept today", v.habits.single { it.id == stretch }.markLine)
        assertEquals("Slipped today", v.habits.single { it.id == takeaway }.markLine)
        assertEquals(HabitMark.DONE, v.habits.single { it.id == stretch }.dots.last())

        fold.complete(shoes); fold.tick()
        assertTrue(fold.goalToday(year).tasks.isEmpty())

        fold.syncNow(); mac.syncNow(); mac.tick()
        val m = mac.goalToday(year)
        assertEquals(v.habits.map { it.id to it.markLine }, m.habits.map { it.id to it.markLine })
        assertTrue(m.tasks.isEmpty())
    }
}
