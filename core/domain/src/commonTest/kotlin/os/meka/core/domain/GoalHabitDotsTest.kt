package os.meka.core.domain

import os.meka.core.testing.SyncWorld
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Walk-through week 5, A18 (g4b 8): Goals and Habits drew the same habit differently. On a Wednesday Goals lit three
 * of seven dots for a 7 day streak (Monday to Sunday) while Habits lit seven (the seven days ending today), and a tick
 * today lit Goals' third dot but Habits' last. Goals' dots are now Habits' dots.
 */
class GoalHabitDotsTest {
    private val world = SyncWorld()
    private val dayMs = CivilDate.DAY_MS
    private var n = 0
    private val fold = world.device("android")
    private val g = Goals(fold.replica, { "H${n++}" }, { world.clock.nowMs })

    init {
        // Wed 21 Oct 2026, 08:00 UTC, as the shots' week.
        world.clock.nowMs = CivilDate.toEpochDay(2026, 10, 21) * dayMs + 8 * 3_600_000L
    }

    private fun today() = world.clock.nowMs.floorDiv(dayMs)
    private fun view() = g.view(fold.tasks.all())

    private fun added(title: String): String {
        val now = world.clock.nowMs
        world.clock.nowMs = now - 6 * dayMs
        val id = g.addHabit(title)
        world.clock.nowMs = now
        return id
    }

    @Test
    fun aSevenDayStreakLightsSevenDotsOnGoalsAsOnHabits() {
        val teeth = added("Brush teeth")
        for (back in 0..6) g.setHabitMark(teeth, today() - back, HabitMark.DONE)
        val h = view().habits.single { it.id == teeth }
        val row = HabitBoardRules.board(view(), 6, HabitBoardRules.ALL).groups.flatMap { it.rows }.single { it.id == teeth }
        assertEquals(List(7) { HabitMark.DONE }, h.dots)
        assertEquals(row.week, h.dots)
        assertEquals(7, h.streak)
        assertEquals("Done 7 of the last 7 days", h.dotsLabel)
        // Monday to Sunday still counts the week for the meta line (three days so far).
        assertEquals(3, h.week.count { it })
    }

    @Test
    fun todaysTickIsTheLastDotAndAMissIsItsOwnMark() {
        val water = added("Drink water")
        val biscuits = g.addHabitToList("No biscuits", avoid = true, list = HabitBoardRules.ALL_DAY)
        g.setHabitMark(water, today(), HabitMark.DONE)
        g.setHabitMark(biscuits, today() - 1, HabitMark.MISSED)
        val v = view()
        val w = v.habits.single { it.id == water }
        val b = v.habits.single { it.id == biscuits }
        assertEquals(HabitMark.DONE, w.dots.last())
        assertEquals(6, w.dots.count { it == HabitMark.CLEAR })
        assertEquals(HabitMark.MISSED, b.dots[5])
        assertEquals("Kept off 0 of the last 7 days · 1 slip", b.dotsLabel)
        val rows = HabitBoardRules.board(v, 6, HabitBoardRules.ALL).groups.flatMap { it.rows }
        assertEquals(rows.single { it.id == water }.week, w.dots)
        assertEquals(rows.single { it.id == biscuits }.week, b.dots)
    }
}
