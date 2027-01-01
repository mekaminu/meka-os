package os.meka.core.domain

import os.meka.core.sync.FieldValue
import os.meka.core.testing.SyncWorld
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Goals with habits, step 6: Top priorities, his loose tasks in his order, the first three leading Today. */
class TopPrioritiesTest {
    private val world = SyncWorld()
    private val dayMs = CivilDate.DAY_MS
    private val fold = world.device("android")
    private val mac = world.device("mac")

    init {
        // Thu 12 Nov 2026, 08:00 UTC.
        world.clock.nowMs = CivilDate.toEpochDay(2026, 11, 12) * dayMs + 8 * 3_600_000L
    }

    private fun today() = world.clock.nowMs.floorDiv(dayMs)
    private fun dayOf(ms: Long) = ms.floorDiv(dayMs)
    private fun add(title: String): String { world.clock.nowMs += 1_000L; return fold.tasks.create(NewTask(title)) }
    private fun list(tasks: List<Task> = fold.tasks.all()) = TopPriorityRules.list(tasks, today(), ::dayOf).map { it.title }
    private fun putAtEnd(id: String) = fold.tasks.setTopRanks(mapOf(id to TopPriorityRules.rankForEnd(TopPriorityRules.list(fold.tasks.all(), today(), ::dayOf))))
    private fun move(id: String, to: Int) = fold.tasks.setTopRanks(TopPriorityRules.reorder(TopPriorityRules.list(fold.tasks.all(), today(), ::dayOf), id, to))
    private fun window() = DayWindow(today() * dayMs, (today() + 1) * dayMs)

    @Test
    fun hisOrderLeadsTodayAndTheFirstThreeWearTheirNumber() {
        val ids = listOf("Renew the car insurance", "Call the plumber", "Pay the nursery", "Email Sam", "Order printer ink").map(::add)
        // Before any order: Today as added.
        var t = TodayProjection.project(fold.tasks.all(), world.clock.nowMs, window())
        assertEquals(ids[0], t.upNext?.id)
        assertTrue(t.topPriorityIds.isEmpty())

        listOf(ids[3], ids[1], ids[4], ids[0]).forEach(::putAtEnd)
        assertEquals(listOf("Email Sam", "Call the plumber", "Order printer ink", "Renew the car insurance"), list())
        // A drag: the printer ink to the top.
        move(ids[4], 0)
        assertEquals(listOf("Order printer ink", "Email Sam", "Call the plumber", "Renew the car insurance"), list())
        // And the insurance up one, into the space between.
        val changed = TopPriorityRules.reorder(TopPriorityRules.list(fold.tasks.all(), today(), ::dayOf), ids[0], 2)
        assertEquals(setOf(ids[0]), changed.keys)
        fold.tasks.setTopRanks(changed)
        assertEquals(listOf("Order printer ink", "Email Sam", "Renew the car insurance", "Call the plumber"), list())

        t = TodayProjection.project(fold.tasks.all(), world.clock.nowMs, window())
        assertEquals(ids[4], t.upNext?.id)
        assertEquals(listOf(ids[3], ids[0], ids[1], ids[2]), t.yourDay.map { it.id })
        assertEquals(listOf(ids[4], ids[3], ids[0]), t.topPriorityIds)
        assertEquals("Top 2", TopPriorityRules.todayTag(ids[3], t.topPriorityIds))
        assertNull(TopPriorityRules.todayTag(ids[1], t.topPriorityIds))

        // The Mac sees the same order.
        fold.sync(); mac.sync()
        assertEquals(list(), list(mac.tasks.all()))
    }

    @Test
    fun onlyLooseTasksAndTheListMovesOnWhenOneIsDoneOrPlanned() {
        val a = add("Call the plumber")
        val b = add("Pay the nursery")
        val c = add("Email Sam")
        val timed = add("Dentist")
        fold.tasks.setWhen(timed, today(), 15 * 60)
        val later = add("Book the tip run")
        fold.tasks.setWhen(later, today() + 3, null)
        val cands = TopPriorityRules.candidates(fold.tasks.all(), today(), ::dayOf).map { it.id }
        assertEquals(listOf(c, b, a), cands)
        listOf(a, b, c).forEach(::putAtEnd)

        fold.tasks.complete(a)
        assertEquals(listOf("Pay the nursery", "Email Sam"), list())
        fold.tasks.setWhen(b, today() + 1, null)
        assertEquals(listOf("Email Sam"), list())
        // Taken off: back among the candidates.
        val before = fold.tasks.setTopRanks(mapOf(c to null))
        assertTrue(list().isEmpty())
        assertTrue(TopPriorityRules.candidates(fold.tasks.all(), today(), ::dayOf).any { it.id == c })
        // Undo puts it back where it was.
        fold.tasks.setTopRanks(before)
        assertEquals(listOf("Email Sam"), list())
    }

    @Test
    fun theViewNamesEachGoalAndSaysWhatLeadsToday() {
        val a = add("Buy boxes")
        val b = add("Call the plumber")
        fold.replica.commitLocal(EntityTypes.TASK, a, mapOf(ActionableFields.GOAL_ID to FieldValue.Text("g1")))
        putAtEnd(a); putAtEnd(b)
        val v = TopPriorityRules.view(fold.tasks.all(), mapOf("g1" to "Clear the garage"), today(), dayOf = ::dayOf)
        assertEquals(listOf(1, 2), v.rows.map { it.number })
        assertEquals("Towards Clear the garage", v.rows[0].goalLine)
        assertNull(v.rows[1].goalLine)
        assertEquals("2 priorities · both lead Today", v.line)
        assertFalse(v.canAdd)
        add("Email Sam")
        assertTrue(TopPriorityRules.view(fold.tasks.all(), emptyMap(), today(), dayOf = ::dayOf).canAdd)
        // A goal that's gone (finished or deleted) isn't named.
        assertNull(TopPriorityRules.view(fold.tasks.all(), emptyMap(), today(), dayOf = ::dayOf).rows[0].goalId)
    }

    @Test
    fun aDragLandsByWholeRows() {
        assertEquals(0, TopPriorityRules.dropIndex(2, -130f, 56f, 5))
        assertEquals(3, TopPriorityRules.dropIndex(2, 60f, 56f, 5))
        assertEquals(4, TopPriorityRules.dropIndex(2, 900f, 56f, 5))
        assertEquals(2, TopPriorityRules.dropIndex(2, 20f, 56f, 5))
    }

    @Test
    fun aRowSaysItsTag() {
        val tagged = TopPriorityRow(1, "t1", "Email Sam", "g1", "Towards Clear the garage", true, TagPill("office", "Office", TagColour.TEAL))
        assertEquals("1, Email Sam, Office tag, towards Clear the garage, leads Today", TopPriorityRules.spoken(tagged))
        assertEquals("2, Email Sam", TopPriorityRules.spoken(TopPriorityRow(2, "t1", "Email Sam", null, null, false)))
    }
}
