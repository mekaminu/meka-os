package os.meka.core.domain

import os.meka.core.testing.SyncWorld
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Today's Habits card (goals with habits, step 5; `docs/design/habits/TodayHabits.dc.html`). Invented habits only. */
class TodayHabitsTest {
    private val world = SyncWorld()
    private val dayMs = CivilDate.DAY_MS
    private var n = 0
    private fun ids(): String = "H${n++}"
    private val fold = world.device("android")
    private val g = Goals(fold.replica, ::ids, { world.clock.nowMs })

    init {
        // Thu 12 Nov 2026, 08:00 UTC.
        world.clock.nowMs = CivilDate.toEpochDay(2026, 11, 12) * dayMs + 8 * 3_600_000L
    }

    private fun today() = world.clock.nowMs.floorDiv(dayMs)
    private fun view() = g.view(fold.tasks.all())

    /** Added a week ago. */
    private fun added(title: String, list: String, avoid: Boolean = false, perWeek: Int = 7): String {
        val now = world.clock.nowMs
        world.clock.nowMs = now - 6 * dayMs
        val id = g.addHabitToList(title, avoid, list, perWeek)
        world.clock.nowMs = now
        return id
    }

    private val night = 21 * 60
    private val morning = 7 * 60

    @Test
    fun noHabitsMeansNoCard() {
        assertNull(TodayHabitsRules.card(view(), morning))
        assertNull(TodayHabitsRules.card(null, morning))
    }

    @Test
    fun theListFollowsTheTimeOfDay() {
        assertEquals(HabitBoardRules.MORNING, TodayHabitsRules.listForTime(0))
        assertEquals(HabitBoardRules.MORNING, TodayHabitsRules.listForTime(11 * 60 + 59))
        assertEquals(HabitBoardRules.ALL_DAY, TodayHabitsRules.listForTime(12 * 60))
        assertEquals(HabitBoardRules.NIGHT, TodayHabitsRules.listForTime(18 * 60))
        added("Stretch", HabitBoardRules.MORNING)
        added("Read 10 pages", HabitBoardRules.NIGHT)
        added("Walk 20 minutes", HabitBoardRules.ALL_DAY)
        assertEquals(HabitBoardRules.MORNING, TodayHabitsRules.card(view(), morning)!!.list)
        assertEquals(HabitBoardRules.NIGHT, TodayHabitsRules.card(view(), night)!!.list)
        assertEquals(listOf("Morning", "All day", "Night time"), TodayHabitsRules.card(view(), night)!!.lists.map { it.name })
        // His pick wins; one that isn't there falls back to the time's list.
        assertEquals(HabitBoardRules.ALL_DAY, TodayHabitsRules.card(view(), night, HabitBoardRules.ALL_DAY)!!.list)
        assertEquals(HabitBoardRules.NIGHT, TodayHabitsRules.card(view(), night, "Weekend")!!.list)
    }

    @Test
    fun aTimeWithNoHabitsShowsTheFirstListThatHasSomeAndNoSwitchForOneList() {
        added("Read 10 pages", HabitBoardRules.NIGHT)
        val c = TodayHabitsRules.card(view(), morning)!!
        assertEquals(HabitBoardRules.NIGHT, c.list)
        assertFalse(c.showsSwitch)
    }

    @Test
    fun theNextThreeShowWithHowManyMoreAndKeptOrMissedLeaveTheRows() {
        val read = added("Read 10 pages", HabitBoardRules.NIGHT)
        val phone = added("Phone away by 10", HabitBoardRules.NIGHT, avoid = true)
        val clothes = added("Tidy the desk", HabitBoardRules.NIGHT)
        added("Water the plants", HabitBoardRules.NIGHT)
        added("Write tomorrow’s top 3", HabitBoardRules.NIGHT)
        var c = TodayHabitsRules.card(view(), night)!!
        assertEquals("0 of 5", c.count)
        assertEquals("0 of 5 night time habits marked", c.countLabel)
        assertEquals(3, c.rows.size)
        assertEquals("2 more after these", c.foot)
        val p = c.rows.first { it.id == phone }
        assertTrue(p.avoid)
        assertTrue(p.meta.startsWith("Avoid"))
        assertEquals("Kept off: Phone away by 10", p.keepLabel)
        assertEquals("Slipped: Phone away by 10", p.missLabel)
        assertEquals("Done: Read 10 pages", c.rows.first { it.id == read }.keepLabel)

        g.setHabitMark(read, today(), HabitMark.DONE)
        g.setHabitMark(phone, today(), HabitMark.MISSED)
        c = TodayHabitsRules.card(view(), night)!!
        assertEquals("2 of 5", c.count)
        assertEquals(1, c.kept)
        assertEquals(1, c.missed)
        assertEquals(0.2f, c.keptShare)
        assertEquals(0.2f, c.missedShare)
        assertFalse(c.rows.any { it.id == read || it.id == phone })
        assertEquals("Last 3 for night time", c.foot)

        g.setHabitMark(clothes, today(), HabitMark.DONE)
        for (r in TodayHabitsRules.card(view(), night)!!.rows.drop(1)) g.setHabitMark(r.id, today(), HabitMark.DONE)
        assertEquals("Last one for night time", TodayHabitsRules.card(view(), night)!!.foot)
    }

    @Test
    fun aFinishedListFoldsItsRowsAndSaysHowItWent() {
        val a = added("Read 10 pages", HabitBoardRules.NIGHT)
        val b = added("No late snack", HabitBoardRules.NIGHT, avoid = true)
        g.setHabitMark(a, today(), HabitMark.DONE)
        g.setHabitMark(b, today(), HabitMark.MISSED)
        val c = TodayHabitsRules.card(view(), night)!!
        assertTrue(c.finished)
        assertTrue(c.rows.isEmpty())
        assertEquals("Night time habits finished · 1 kept, 1 missed", c.foot)
        assertEquals("2 of 2", c.count)
    }

    @Test
    fun marksOnTheirWayShowAtOnce() {
        val a = added("Stretch", HabitBoardRules.MORNING)
        val shown = HabitBoardRules.shown(view(), mapOf(HabitBoardRules.key(a, today()) to HabitMark.DONE))
        val c = TodayHabitsRules.card(shown, morning)!!
        assertTrue(c.finished)
        assertEquals(1, c.kept)
    }

    @Test
    fun aWeekThatIsAlreadyMetStopsAskingButAHabitAddedLaterDoesNotCountYet() {
        val gym = added("Long walk", HabitBoardRules.ALL_DAY, perWeek = 1)
        g.setHabitMark(gym, today() - 1, HabitMark.DONE)
        g.addHabitToList("Stretch", false, HabitBoardRules.MORNING)
        val v = view()
        val walk = v.habits.first { it.id == gym }
        assertEquals(HabitPace.WEEK_MET, walk.pace)
        assertFalse(TodayHabitsRules.counts(walk, v.today))
        assertNull(TodayHabitsRules.card(v, 13 * 60)!!.lists.firstOrNull { it.name == HabitBoardRules.ALL_DAY })
        // A habit added today counts today.
        assertEquals(HabitBoardRules.MORNING, TodayHabitsRules.card(v, morning)!!.list)
        val future = v.habits.first { it.title == "Stretch" }.copy(createdDay = v.today + 1)
        assertFalse(TodayHabitsRules.counts(future, v.today))
    }

    @Test
    fun hisOwnListComesAfterTheDefaultsAndReadsAsHeWroteIt() {
        added("Call home", "Weekend")
        added("Stretch", HabitBoardRules.MORNING)
        val c = TodayHabitsRules.card(view(), morning, "Weekend")!!
        assertEquals(listOf("Morning", "Weekend"), c.lists.map { it.name })
        assertEquals("Last one for Weekend", c.foot)
    }

    @Test
    fun nothingOnTheCardIsGold() {
        assertFalse(TodayHabitsRules.TICK_IS_GOLD || TodayHabitsRules.SEE_ALL_IS_GOLD || TodayHabitsRules.UNDO_IS_GOLD)
    }
}
