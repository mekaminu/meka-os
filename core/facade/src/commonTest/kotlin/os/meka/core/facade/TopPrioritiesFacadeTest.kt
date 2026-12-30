package os.meka.core.facade

import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import os.meka.core.domain.GoalHorizon
import os.meka.core.sync.InMemoryReplicaStore
import os.meka.core.sync.InMemoryServerOpStore
import os.meka.core.sync.SyncService
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Goals with habits, step 6: Top priorities on Goals. His loose tasks put in order, one linked to a goal; the first
 * three lead Today in that order with their numbers; a move, a take-off and Undo; the Mac sees the same list.
 */
class TopPrioritiesFacadeTest {
    private var now = 1_794_477_600_000L // Thu 12 Nov 2026, 10:00 in London

    private val ops = InMemoryServerOpStore()

    private fun core(device: String) = MekaCore(
        householdId = "hh", deviceId = device, store = InMemoryReplicaStore(),
        transport = os.meka.core.testing.FaultyTransport(SyncService(ops)),
        secureRandom = Random(device.hashCode()), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    @Test
    fun hisLooseTasksInHisOrderLeadTodayOnBothApps() = runTest {
        val fold = core("android")
        val mac = core("mac")
        fold.tick()
        val loose = listOf("Renew the car insurance", "Call the plumber", "Pay the nursery", "Email Sam", "Order printer ink")
            .map { now += 1_000L; fold.addTask(it) }
        val garage = fold.addGoal("Clear the garage", null, GoalHorizon.WEEK)
        val timed = fold.addTask("Dentist")
        fold.setWhen(timed, fold.todayEpochDay(), 16 * 60)

        assertTrue(fold.topPriorities().isEmpty)
        // The timed task isn't loose, so it isn't offered.
        assertEquals(loose.reversed(), fold.topPriorityCandidates().map { it.id })

        assertEquals("Added Email Sam to Top priorities", fold.addTopPriority(loose[3]))
        fold.addTopPriority(loose[1])
        fold.addTopPriority(loose[4])
        fold.addTopPriority(loose[0])
        fold.setTaskGoal(loose[1], garage)
        var v = fold.topPriorities()
        assertEquals(listOf("Email Sam", "Call the plumber", "Order printer ink", "Renew the car insurance"), v.rows.map { it.title })
        assertEquals("Towards Clear the garage", v.rows[1].goalLine)
        assertEquals("4 priorities · the first three lead Today", v.line)

        // Today: the timed task first (it is planned), then his priorities in his order, then the rest as added.
        var t = fold.today.value
        assertEquals(timed, t.upNext?.id)
        assertEquals(listOf(loose[3], loose[1], loose[4], loose[0], loose[2]), t.yourDay.map { it.id })
        assertEquals(listOf(loose[3], loose[1], loose[4]), t.topPriorityIds)

        // A drag: the insurance to the top; Undo puts it back.
        assertEquals("Moved Renew the car insurance to 1", fold.moveTopPriority(loose[0], 0))
        assertEquals(loose[0], fold.topPriorities().rows.first().id)
        assertEquals(listOf(loose[0], loose[3], loose[1]), fold.today.value.topPriorityIds)
        assertTrue(fold.undoTopPriority())
        assertEquals(loose[3], fold.topPriorities().rows.first().id)
        assertNull(fold.moveTopPriority(loose[3], 0))

        // Taken off: the task stays on Today, out of the list.
        assertEquals("Took Call the plumber off Top priorities", fold.removeTopPriority(loose[1]))
        t = fold.today.value
        assertEquals(listOf(loose[3], loose[4], loose[0]), t.topPriorityIds)
        assertTrue(t.yourDay.any { it.id == loose[1] })

        // The Mac sees the same list.
        fold.syncNow(); mac.syncNow()
        v = mac.topPriorities()
        assertEquals(listOf("Email Sam", "Order printer ink", "Renew the car insurance"), v.rows.map { it.title })
        assertEquals(listOf(loose[3], loose[4], loose[0]), mac.today.value.topPriorityIds)
    }
}
