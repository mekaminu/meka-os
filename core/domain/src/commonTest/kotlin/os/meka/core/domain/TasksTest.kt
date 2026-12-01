package os.meka.core.domain

import os.meka.core.testing.SyncWorld
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TasksTest {
    private val d = SyncWorld().device("android")

    @Test
    fun createValidatesTitle() {
        assertFailsWith<ValidationException> { d.tasks.create(NewTask("   ")) }
        assertEquals("Trimmed", d.tasks.get(d.tasks.create(NewTask("  Trimmed  ")))!!.title)
    }

    @Test
    fun unchangedEditWritesNoOps() {
        val id = d.tasks.create(NewTask("Same"))
        val before = d.store.opCount
        d.tasks.edit(id, TaskEdit(title = "Same"))
        assertEquals(before, d.store.opCount)
    }

    @Test
    fun somedayDefaultsToIdeaAndDoesNotConsumeCapacity() {
        val id = d.tasks.create(NewTask("Learn piano", lifecycle = Lifecycle.SOMEDAY))
        val t = d.tasks.get(id)!!
        assertEquals(SomedayKind.IDEA, t.somedayKind)
        assertTrue(!t.lifecycle.consumesCapacity)
    }

    @Test
    fun completedAtOnlyWhileDone() {
        val id = d.tasks.create(NewTask("x"))
        d.tasks.complete(id)
        assertTrue(d.tasks.get(id)!!.completedAtMs != null)
        d.tasks.reopen(id)
        assertNull(d.tasks.get(id)!!.completedAtMs)
    }

    @Test
    fun deleteAndRestore() {
        val id = d.tasks.create(NewTask("x"))
        d.tasks.delete(id)
        assertNull(d.tasks.get(id))
        assertFailsWith<ValidationException> { d.tasks.complete(id) }
        d.tasks.restore(id)
        assertEquals("x", d.tasks.get(id)!!.title)
    }

    @Test
    fun invalidEstimateRejected() {
        assertFailsWith<ValidationException> { d.tasks.create(NewTask("x", estimateMinutes = 0)) }
    }

    /**
     * Walk-through 2026-12-01, A1: tasks made one by one in the same millisecond sorted by their random ids, so Today's
     * Up next and the brief's Focus (on another device, or in another shot) picked different ones. They now keep the
     * order they were made in, whatever their ids.
     */
    @Test
    fun tasksMadeInTheSameMillisecondKeepTheOrderTheyWereMadeIn() {
        val ids = ArrayDeque(listOf("z", "y", "x", "w"))
        val now = 1_760_000_000_000L
        val tasks = Tasks(d.replica, { ids.removeFirst() }, { now })
        val made = listOf("Book the MOT", "Fix the gate latch", "Pay the window cleaner").map { tasks.create(NewTask(it)) }
        val all = tasks.all().filter { it.id in made }
        assertEquals(listOf("Book the MOT", "Fix the gate latch", "Pay the window cleaner"), all.sortedWith(BoardTodayRules.anytimeOrder).map { it.title })
        assertEquals(now, all.minOf { it.createdAtMs }, "the first is stamped now")
        val day = DayWindow(now - 3_600_000, now + 3_600_000)
        assertEquals("Book the MOT", TodayProjection.project(all, now, day).upNext?.title)
        // A pasted list after them still follows them.
        tasks.createInOrder(listOf(NewTask("Ring the school")))
        assertEquals("Ring the school", tasks.all().maxBy { it.createdAtMs }.title)
    }
}
