package os.meka.core.facade

import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import os.meka.core.domain.GoalHorizon
import os.meka.core.domain.HabitBoardRules
import os.meka.core.domain.HabitUntilRules
import os.meka.core.sync.InMemoryReplicaStore
import os.meka.core.sync.InMemoryServerOpStore
import os.meka.core.sync.SyncService
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Goals with habits, step 2 (Meka 2026-12-29): a habit that runs "until" finishes by itself, on the next refresh after
 * its end is reached (a new day, or an update to its goal's number), leaves Habits and says so in Activity once, and the
 * Mac sees it finished. Invented goals only.
 */
class HabitUntilFacadeTest {
    private var now = 1_798_538_400_000L // Tue 29 Dec 2026, 10:00 in London
    private val dayMs = 86_400_000L

    private val ops = InMemoryServerOpStore()

    private fun core(device: String) = MekaCore(
        householdId = "hh", deviceId = device, store = InMemoryReplicaStore(),
        transport = os.meka.core.testing.FaultyTransport(SyncService(ops)),
        secureRandom = Random(device.hashCode()), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    private fun finishedRows(c: MekaCore) =
        c.activityView.value.days.flatMap { it.rows }.filter { it.summary.startsWith("Finished a habit") }

    @Test
    fun aHabitRunsUntilItsLastDayThenFinishesWithALineInActivity() = runTest {
        val fold = core("android")
        val mac = core("mac")
        fold.tick()
        val today = fold.goalsView.value.today
        val year = fold.addGoal("Get fitter", null, GoalHorizon.YEAR)
        val stretch = fold.addHabitTowards(year, "Stretch", avoid = false, list = HabitBoardRules.MORNING, perWeek = 7)
        fold.setHabitUntil(stretch, today + 2, null)
        val row = fold.habitBoard().groups.flatMap { it.rows }.single { it.id == stretch }
        assertEquals("Thu 31 Dec", HabitUntilRules.row(row).value)

        now += 2 * dayMs; fold.tick() // its last day
        assertTrue(fold.goalsView.value.habits.any { it.id == stretch })
        now += dayMs; fold.tick() // the day after
        assertTrue(fold.goalsView.value.habits.none { it.id == stretch }, "finished: off Habits")
        val line = finishedRows(fold).single()
        assertEquals("Finished a habit: Stretch", line.summary)
        assertEquals("Its last day was Thu 31 Dec", line.detail)

        fold.syncNow(); mac.syncNow(); mac.tick()
        assertTrue(mac.goalsView.value.habits.none { it.id == stretch })
        assertEquals(1, finishedRows(mac).size)
    }

    @Test
    fun aWeeklyHabitFinishesWhenItsGoalsNumberIsReached() = runTest {
        val fold = core("android")
        fold.tick()
        val run = fold.addGoal("Run 20 km", null, GoalHorizon.MONTH)
        assertTrue(fold.setGoalNumber(run, "20 km"))
        val longRun = fold.addHabitTowards(run, "Long run", avoid = false, list = HabitBoardRules.ALL_DAY, perWeek = 1)
        fold.tick()
        val row = fold.habitBoard().groups.flatMap { it.rows }.single { it.id == longRun }
        val pick = HabitUntilRules.named(row, HabitUntilRules.GOAL, fold.goalsView.value.today)!!
        fold.setHabitUntil(longRun, pick.day, pick.x100)

        fold.addGoalUpdate(run, "+15"); fold.tick()
        assertTrue(fold.goalsView.value.habits.any { it.id == longRun })
        fold.addGoalUpdate(run, "+5"); fold.tick()
        assertTrue(fold.goalsView.value.habits.none { it.id == longRun })
        assertEquals("Run 20 km reached 20 km", finishedRows(fold).single().detail)
    }
}
