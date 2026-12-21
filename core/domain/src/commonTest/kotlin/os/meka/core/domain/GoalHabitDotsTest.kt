package os.meka.core.domain

import os.meka.core.testing.SyncWorld
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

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

    /**
     * Walk-through week 9, A4 (g06 2): Read 20 pages' one red dot beside Floss's none at the same "0 of 7" read as a
     * keep-off habit's slip. A habit to do says what its red is beside the dots; a keep-off habit's line already does.
     */
    @Test
    fun aHabitToDoSaysWhatItsRedDotIs() {
        val read = added("Read 20 pages")
        val floss = added("Floss")
        val biscuits = added("No biscuits").also { g.setHabitAvoid(it, true) }
        val run = g.addHabit("Run", 3)
        g.setHabitMark(read, today() - 2, HabitMark.MISSED)
        g.setHabitMark(biscuits, today() - 1, HabitMark.MISSED)
        g.setHabitMark(run, today() - 1, HabitMark.MISSED)
        val v = view()
        assertEquals("1 marked missed", v.habits.single { it.id == read }.dotsNote)
        assertEquals(null, v.habits.single { it.id == floss }.dotsNote)
        val b = v.habits.single { it.id == biscuits }
        assertEquals(null, b.dotsNote)
        assertEquals("1 slip in the last 7 days", b.meta)
        assertEquals(null, v.habits.single { it.id == run }.dotsNote)
        g.setHabitMark(read, today() - 4, HabitMark.MISSED)
        assertEquals("2 marked missed", view().habits.single { it.id == read }.dotsNote)
    }

    /** Walk-through week 6, A9 (g4b 4): "No cake · Behind · 0 of 7 this week" with no slip at all. */
    @Test
    fun aKeepOffHabitWithNoSlipIsNeverBehind() {
        val cake = added("No cake").also { g.setHabitAvoid(it, true) }
        val biscuits = added("No biscuits").also { g.setHabitAvoid(it, true) }
        val read = added("Read 20 pages")
        g.setHabitMark(biscuits, today() - 1, HabitMark.MISSED)
        val v = view()
        val c = v.habits.single { it.id == cake }
        val b = v.habits.single { it.id == biscuits }
        assertEquals(HabitPace.DUE, c.pace)
        assertEquals("No slips in 7 days", c.meta)
        assertEquals(HabitPace.DUE, b.pace)
        // Still today's to mark (Today's tile holds it), but nothing to make room for or to list as one to do.
        assertTrue(c in NeedsYouMeanwhileRules.habitsToday(v))
        assertFalse(c.needsRoomToday)
        assertEquals(listOf("read 20 pages"), BriefScriptRules.habits(v.habits))
        assertEquals("1 slip in the last 7 days", b.meta)
        // A habit to do with nothing done since Monday is still behind, and the only one counted.
        assertEquals(HabitPace.BEHIND, v.habits.single { it.id == read }.pace)
        assertEquals(1, v.behind)
        // Kept off today, and a slip today, say so.
        g.setHabitMark(cake, today(), HabitMark.DONE)
        g.setHabitMark(biscuits, today(), HabitMark.MISSED)
        val after = view()
        assertEquals(HabitPace.DONE_TODAY, after.habits.single { it.id == cake }.pace)
        assertEquals("Kept off today", after.habits.single { it.id == cake }.meta)
        assertEquals("Slipped today", after.habits.single { it.id == biscuits }.meta)
        assertEquals(HabitPace.DUE, after.habits.single { it.id == biscuits }.pace)
    }

    @Test
    fun anInstantTickOfAKeepOffHabitKeepsItsOwnLine() {
        val cake = added("No cake").also { g.setHabitAvoid(it, true) }
        val v = view()
        val ticked = InstantHabitRules.shown(v, mapOf(cake to true)).habits.single { it.id == cake }
        assertEquals(HabitPace.DONE_TODAY, ticked.pace)
        assertEquals("Kept off today", ticked.meta)
        val back = InstantHabitRules.apply(ticked, false, v.today)
        assertEquals(HabitPace.DUE, back.pace)
        assertEquals("No slips in 7 days", back.meta)
    }
}
