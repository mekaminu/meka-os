package os.meka.core.facade

import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import os.meka.core.domain.GoalHorizon
import os.meka.core.domain.GoalsTodayRules
import os.meka.core.domain.HabitBoardRules
import os.meka.core.sync.InMemoryReplicaStore
import os.meka.core.sync.InMemoryServerOpStore
import os.meka.core.sync.SyncService
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Goals with habits, step 5: "From your goals today" on the Day list. A kept task moves onto today's list, a kept habit
 * waits for its tick, a dropped row goes for today, Undo puts it back, and the Mac shows the same card. Invented goals.
 */
class GoalsTodayFacadeTest {
    private var now = 1_798_538_400_000L // Tue 29 Dec 2026, 10:00 in London

    private val ops = InMemoryServerOpStore()

    private fun core(device: String) = MekaCore(
        householdId = "hh", deviceId = device, store = InMemoryReplicaStore(),
        transport = os.meka.core.testing.FaultyTransport(SyncService(ops)),
        secureRandom = Random(device.hashCode()), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    @Test
    fun keepMovesTheTaskToTodayDropHidesAndTheMacAgrees() = runTest {
        val fold = core("android")
        val mac = core("mac")
        fold.tick()
        assertNull(fold.goalsToday())
        val year = fold.addGoal("Get fitter", null, GoalHorizon.YEAR)
        val stretch = fold.addHabitTowards(year, "Stretch", avoid = false, list = HabitBoardRules.MORNING, perWeek = 7)
        val walk = fold.addHabitTowards(year, "Walk after lunch", avoid = false, list = HabitBoardRules.ALL_DAY, perWeek = 7)
        val books = fold.addGoal("Read two books", null, GoalHorizon.MONTH)
        val ch1 = fold.addTask("Chapter 1")
        fold.setTaskGoal(ch1, books)
        val today = fold.goalsView.value.today
        fold.setWhen(ch1, today + 3, null)
        fold.tick()

        var c = fold.goalsToday()!!
        assertEquals(listOf("Stretch", "Walk after lunch", "Chapter 1"), c.open.map { it.title })
        assertEquals("2 habits and 1 task to plan", c.line)

        assertEquals("Moved “Chapter 1” to today", fold.chooseGoalsToday(listOf(GoalsTodayRules.taskKey(ch1)), keep = true))
        fold.tick()
        assertTrue(fold.dayList(fold.weekBoard.value, today, timesOn = false)!!.rows.any { it.id == ch1 })
        c = fold.goalsToday()!!
        assertEquals(listOf("Stretch", "Walk after lunch"), c.open.map { it.title })

        // Undo: the task goes back to its day and the row waits again.
        assertTrue(fold.undoGoalsToday()); fold.tick()
        assertTrue(fold.dayList(fold.weekBoard.value, today, timesOn = false)!!.rows.none { it.id == ch1 })
        assertEquals(3, fold.goalsToday()!!.open.size)

        assertEquals("Kept “Stretch” for today", fold.chooseGoalsToday(listOf(GoalsTodayRules.habitKey(stretch)), keep = true))
        assertEquals("Dropped “Walk after lunch” for today", fold.chooseGoalsToday(listOf(GoalsTodayRules.habitKey(walk)), keep = false))
        fold.tick()
        c = fold.goalsToday()!!
        assertEquals(listOf("Chapter 1"), c.open.map { it.title })
        assertEquals(listOf(stretch), c.kept.map { it.id })

        fold.syncNow(); mac.syncNow(); mac.tick()
        val m = mac.goalsToday()!!
        assertEquals(c.open.map { it.key }, m.open.map { it.key })
        assertEquals(c.kept.map { it.key }, m.kept.map { it.key })

        // Keep all on the Mac, then the kept habit ticked: nothing waits.
        mac.chooseGoalsToday(m.keys, keep = true); mac.tick()
        mac.setHabitDone(stretch, true); mac.tick()
        assertNull(mac.goalsToday())
    }
}
