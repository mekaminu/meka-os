package os.meka.core.domain

import os.meka.core.testing.Device
import os.meka.core.testing.SyncWorld
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The Habits screen rebuilt to the approved design (`docs/design/habits/Habits.dc.html`). */
class HabitBoardTest {
    private val world = SyncWorld()
    private val dayMs = CivilDate.DAY_MS
    private var n = 0
    private fun ids(): String = "H${n++}"
    private fun goals(d: Device) = Goals(d.replica, ::ids, { world.clock.nowMs })

    private val fold = world.device("android")
    private val mac = world.device("mac")
    private val g = goals(fold)

    init {
        // Thu 12 Nov 2026, 08:00 UTC.
        world.clock.nowMs = CivilDate.toEpochDay(2026, 11, 12) * dayMs + 8 * 3_600_000L
    }

    private fun today() = world.clock.nowMs.floorDiv(dayMs)
    private fun view() = g.view(fold.tasks.all())
    private fun board(sel: Int = 6, list: String = HabitBoardRules.ALL) = HabitBoardRules.board(view(), sel, list)

    /** Added a week ago, so every day on the strip counts. */
    private fun added(title: String, timing: HabitTiming = HabitTiming.ANYTIME): String {
        val now = world.clock.nowMs
        world.clock.nowMs = now - 6 * dayMs
        val id = g.addHabit(title, timing = timing)
        world.clock.nowMs = now
        return id
    }

    @Test
    fun theStripIsTheSevenDaysEndingTodayWithEachDaysShareDone() {
        val teeth = added("Brush teeth", HabitTiming.MORNING)
        val water = added("Drink water", HabitTiming.MORNING)
        g.setHabitDone(teeth, true)
        g.setHabitMark(water, today() - 1, HabitMark.DONE)
        val b = board()
        assertEquals(listOf("Fri", "Sat", "Sun", "Mon", "Tue", "Wed", "Thu"), b.days.map { it.weekday })
        assertEquals(listOf(6, 7, 8, 9, 10, 11, 12), b.days.map { it.dayOfMonth })
        assertEquals(50, b.days[6].pct)
        assertEquals(50, b.days[5].pct)
        assertTrue(b.days[6].selected && b.days[6].isToday)
        assertEquals("Thu 12, 1 of 2 done", b.days[6].label)
        assertEquals("1 of 2 done today", b.doneLine)
        assertEquals(50, b.pct)
    }

    @Test
    fun theCircleCyclesDoneMissedClearAndAnEarlierDayCanBeMarked() {
        val h = added("Walk 20 minutes")
        assertEquals(HabitMark.DONE, HabitMark.CLEAR.next())
        assertEquals(HabitMark.MISSED, HabitMark.DONE.next())
        assertEquals(HabitMark.CLEAR, HabitMark.MISSED.next())
        val tue = today() - 2
        g.setHabitMark(h, tue, HabitMark.MISSED)
        var row = board(sel = 4).groups.single().rows.single()
        assertEquals(HabitMark.MISSED, row.mark)
        assertEquals("Missed, tap to clear", row.markLabel)
        assertEquals("0 of 1 done · Tue 10", board(sel = 4).doneLine)
        g.setHabitMark(h, tue, HabitMark.DONE)
        row = board(sel = 4).groups.single().rows.single()
        assertEquals(HabitMark.DONE, row.mark)
        assertEquals(listOf(HabitMark.CLEAR, HabitMark.CLEAR, HabitMark.CLEAR, HabitMark.CLEAR, HabitMark.DONE, HabitMark.CLEAR, HabitMark.CLEAR), row.week)
        g.setHabitMark(h, tue, HabitMark.CLEAR)
        assertEquals(HabitMark.CLEAR, board(sel = 4).groups.single().rows.single().mark)
        // Only the strip's days: not tomorrow, not before last Friday.
        assertFailsWith<ValidationException> { g.setHabitMark(h, today() + 1, HabitMark.DONE) }
        assertFailsWith<ValidationException> { g.setHabitMark(h, today() - 7, HabitMark.DONE) }
    }

    @Test
    fun habitsAreBoxedByListInOrderWithCountsAndWhen() {
        added("Read 10 pages", HabitTiming.EVENING)
        val teeth = added("Brush teeth", HabitTiming.MORNING)
        added("Walk", HabitTiming.AFTERNOON)
        val gym = added("Stretch")
        g.setHabitList(gym, "  gym   days ")
        g.setHabitDone(teeth, true)
        val b = board()
        assertEquals(listOf("Morning", "All day", "Night time", "gym days"), b.groups.map { it.title })
        assertEquals(listOf("before work", "any time", "before bed", ""), b.groups.map { it.whenLine })
        assertEquals("1 of 1", b.groups[0].count)
        assertEquals(listOf("All", "Morning", "All day", "Night time", "gym days"), b.chips.map { it.name })
        val night = board(list = "Night time")
        assertEquals(listOf("Night time"), night.groups.map { it.title })
        assertEquals("0 of 1 done today", night.doneLine)
        assertTrue(night.chips.single { it.selected }.name == "Night time")
        // A list that no longer exists falls back to All.
        assertEquals(4, board(list = "Weekend").groups.size)
    }

    @Test
    fun aDefaultListSetsThePartOfTheDayAndClearsHisOwn() {
        val h = added("Stretch")
        g.setHabitList(h, "Weekend")
        assertEquals("Weekend", view().habits.single().list)
        g.setHabitList(h, "night TIME")
        val item = view().habits.single()
        assertNull(item.list)
        assertEquals(HabitTiming.EVENING, item.timing)
        assertEquals("Night time", HabitBoardRules.listName(item))
        assertFailsWith<ValidationException> { g.setHabitList(h, "   ") }
        assertNull(HabitBoardRules.cleanList("all"))
    }

    @Test
    fun addIntoAListIsOneChangeSoNoViewSeesItHalfMade() {
        // The flaky HabitsScreensTest (ci run 43523059596): the add and its Avoid were two commits, and a view between
        // them showed a Do habit. Now every listener hears of it once, already Avoid, in its list, with its reminder.
        val seen = mutableListOf<HabitItem?>()
        fold.replica.addListener { seen += view().habits.firstOrNull { it.title == "No phone" } }
        val h = g.addHabitToList("No phone", avoid = true, list = "Weekend", perWeek = 2, remindAt = 21 * 60)
        assertEquals(1, seen.size)
        val item = seen.single()!!
        assertTrue(item.avoid)
        assertEquals("Weekend", item.list)
        assertEquals(21 * 60, item.remindAt)
        assertEquals(2, item.targetPerWeek)
        // A default list sets the part of the day and keeps no list of his own; a blank one is All day.
        val teeth = g.addHabitToList("Brush teeth", avoid = false, list = "night time")
        val t = view().habits.first { it.id == teeth }
        assertEquals(HabitTiming.EVENING, t.timing)
        assertNull(t.list)
        assertEquals(false, t.avoid)
        val water = g.addHabitToList("Water", false, "  ")
        assertEquals("All day", HabitBoardRules.listName(view().habits.first { it.id == water }))
        assertFailsWith<ValidationException> { g.addHabitToList("Late", false, "Morning", remindAt = 24 * 60) }
        assertFailsWith<ValidationException> { g.addHabitToList("  ", false, "Morning") }
        // It syncs as it was made.
        fold.sync(); mac.sync()
        assertTrue(goals(mac).view(mac.tasks.all()).habits.first { it.id == h }.avoid)
    }

    @Test
    fun avoidHabitsSayAvoidAndTheirStreakCountsDaysKeptClear() {
        val h = added("No biscuits")
        g.setHabitAvoid(h, true)
        var row = board().groups.single().rows.single()
        assertTrue(row.avoid)
        assertEquals("Avoid · no slips in 7 days", row.meta)
        g.setHabitMark(h, today() - 2, HabitMark.DONE)
        g.setHabitMark(h, today() - 1, HabitMark.DONE)
        g.setHabitMark(h, today(), HabitMark.DONE)
        row = board().groups.single().rows.single()
        assertEquals("Avoid · 3 day streak", row.meta)
        assertEquals("best streak 3 days", board().streakLine)
        g.setHabitAvoid(h, false)
        assertEquals("Do · 3 day streak", board().groups.single().rows.single().meta)
    }

    /**
     * Walk-through 2026-12-27 A3 (g08 1): Habits said "start today" for habits added days ago, while Goals said
     * "Behind · 0 of 7 this week" and "No slips in 7 days" for the same ones, and their dots showed days missed.
     */
    @Test
    fun habitsSaysWhatGoalsSaysForAHabitWithNoStreak() {
        val floss = added("Floss", HabitTiming.EVENING)
        val read = added("Read 20 pages", HabitTiming.EVENING)
        val cake = added("No cake", HabitTiming.EVENING)
        val biscuits = added("No biscuits")
        g.setHabitAvoid(cake, true)
        g.setHabitAvoid(biscuits, true)
        g.setHabitMark(read, today() - 2, HabitMark.MISSED)
        g.setHabitMark(biscuits, today() - 1, HabitMark.MISSED)
        val fresh = g.addHabit("Stretch")
        val goals = view().habits.associateBy { it.id }
        val rows = board().groups.flatMap { it.rows }.associateBy { it.id }
        for (id in listOf(floss, read, cake, biscuits)) {
            val meta = rows.getValue(id).meta
            assertFalse("start today" in meta, meta)
            assertTrue(meta.endsWith(goals.getValue(id).meta.replaceFirstChar { it.lowercase() }), "$meta vs ${goals.getValue(id).meta}")
        }
        assertEquals("Avoid · no slips in 7 days", rows.getValue(cake).meta)
        assertEquals("Avoid · 1 slip in the last 7 days", rows.getValue(biscuits).meta)
        assertTrue(rows.getValue(read).meta.startsWith("Do · "))
        // Only a habit added today, with no days behind it, says so.
        assertEquals("Do · ${HabitBoardRules.ADDED_TODAY}", rows.getValue(fresh).meta)
    }

    @Test
    fun aHabitAddedTodayCountsOnlyFromToday() {
        added("Old one")
        g.addHabit("New one")
        val b = board()
        assertEquals(1, b.days[0].total)
        assertEquals(2, b.days[6].total)
        assertEquals("0 of 1 done · Fri 6", board(sel = 0).doneLine)
        // A list whose habits all started later: no "0 of 0".
        g.setHabitList(view().habits.first { it.title == "New one" }.id, "Weekend")
        val fri = board(sel = 0, list = "Weekend")
        assertEquals("No habits yet · Fri 6", fri.doneLine)
        assertEquals("", fri.groups.single().count)
        // A19: nothing counted that day, so no empty track; a day with one counted keeps its bar.
        assertFalse(fri.showsBar)
        assertTrue(fri.days[6].showsBar)
        assertTrue(board().showsBar)
    }

    @Test
    fun marksSyncAndTheLatestMarkOfADayWins() {
        val h = added("Drink water")
        fold.sync(); mac.sync()
        val onMac = goals(mac)
        g.setHabitMark(h, today(), HabitMark.DONE)
        world.clock.advance(1_000)
        onMac.setHabitMark(h, today(), HabitMark.MISSED)
        fold.sync(); mac.sync(); fold.sync()
        assertEquals(HabitMark.MISSED, board().groups.single().rows.single().mark)
        assertEquals(HabitMark.MISSED, HabitBoardRules.board(onMac.view(mac.tasks.all())).groups.single().rows.single().mark)
    }

    @Test
    fun aTapShowsAtOnceOverTheCoresView() {
        val h = added("Drink water")
        val v = view()
        assertTrue(v === HabitBoardRules.shown(v, emptyMap()))
        val shown = HabitBoardRules.shown(v, mapOf(HabitBoardRules.key(h, today() - 1) to HabitMark.MISSED))
        assertEquals(HabitMark.MISSED, shown.habits.single().recent[5])
        // Today's instant tick from the other screens lights today's dot too.
        val ticked = InstantHabitRules.shown(v, mapOf(h to true))
        assertEquals(HabitMark.DONE, ticked.habits.single().recent[6])
    }

    @Test
    fun noHabitsIsAnEmptyBoard() {
        val b = board()
        assertTrue(b.empty)
        assertEquals("No habits yet", b.doneLine)
        assertEquals("Thu 12, no habits yet", b.days[6].label)
        assertTrue(b.groups.isEmpty())
        assertNull(b.streakLine)
        // A19: no empty tracks with nothing set, neither the summary's nor the days'.
        assertFalse(b.showsBar)
        assertTrue(b.days.none { it.showsBar })
        // Walk-through 2026-11-22 A15: the blank board says it once, in the empty card, with its one button.
        assertTrue(HabitBoardRules.blank(b))
        assertTrue(HabitBoardRules.EMPTY_LINE.startsWith("No habits yet."))
        assertEquals("Add a habit", HabitBoardRules.ADD_FIRST)
        assertFalse("+ Add" in HabitBoardRules.EMPTY_LINE)
        assertTrue(ScreenSenseRules.problems(listOf(HabitBoardRules.EMPTY_LINE)).isEmpty())
    }

    /** Walk-through 2026-12-06 A15: + Add (or a blank board's one button) is the page's only gold. */
    @Test
    fun habitsHasOneGold() {
        assertEquals(HabitBoardRules.Gold.EMPTY_CARD_BUTTON, HabitBoardRules.gold(board()))
        added("Floss", HabitTiming.EVENING)
        assertEquals(HabitBoardRules.Gold.ADD, HabitBoardRules.gold(board()))
        assertFalse(HabitBoardRules.DAY_IS_GOLD)
        assertFalse(HabitBoardRules.BAR_IS_GOLD)
        assertFalse(HabitBoardRules.RING_IS_GOLD)
        assertFalse(HabitBoardRules.LINK_IS_GOLD)
    }

    /** Walk-through 2026-12-20 A14 (g06 9): a Do habit's tile is a target, not a "+" that reads as an add button. */
    @Test
    fun aDoHabitsTileIsATargetNotAPlus() {
        assertEquals(HabitBoardRules.KindGlyph.TARGET, HabitBoardRules.kindGlyph(avoid = false))
        assertEquals(HabitBoardRules.KindGlyph.BARRED, HabitBoardRules.kindGlyph(avoid = true))
        assertFalse(HabitBoardRules.KIND_TILE_IS_PLUS)
    }

    /** Walk-through 2026-12-01 A19: the list chips are one "Showing" row opening a sheet of what each list shows. */
    @Test
    fun showingIsOneRowOpeningASheetOfLists() {
        added("Read 10 pages", HabitTiming.EVENING)
        added("Brush teeth", HabitTiming.MORNING)
        added("Floss", HabitTiming.MORNING)
        val gym = added("Stretch")
        g.setHabitList(gym, "Gym days")
        val b = board()
        val row = HabitShowChoiceRules.row(b)
        assertEquals("Showing", row.title)
        assertEquals("All lists", row.value)
        val sheet = HabitShowChoiceRules.sheet(b)
        assertEquals(listOf("All lists", "Morning", "All day", "Night time", "Gym days", "+ New list"), sheet.choices.map { it.label })
        // Week 9, A14 (g06 8): + New list is the sheet's one add, drawn as a button with no radio mark.
        assertEquals(listOf("+ New list"), sheet.choices.filter { ChoiceSheetGold.isAdd(it) }.map { it.label })
        assertEquals(listOf(
            "Every habit, a box for each list · 4 habits", "Before work · 2 habits", "Any time · none yet",
            "Before bed · 1 habit", "Your own list · 1 habit", "Name a list of your own and add its first habit",
        ), sheet.choices.map { it.line })
        assertEquals(listOf("All"), sheet.choices.filter { it.lit }.map { it.name })
        assertNull(HabitShowChoiceRules.named(b, "All"))
        assertEquals("Morning", HabitShowChoiceRules.named(b, "Morning"))
        assertEquals(HabitShowChoiceRules.NEW_LIST, HabitShowChoiceRules.named(b, HabitShowChoiceRules.NEW_LIST))
        assertNull(HabitShowChoiceRules.named(b, "Weekend"))
        val morning = board(list = "Morning")
        assertEquals("Morning", HabitShowChoiceRules.row(morning).value)
        assertEquals(listOf("Morning"), HabitShowChoiceRules.sheet(morning).choices.filter { it.lit }.map { it.name })
        assertEquals("All", HabitShowChoiceRules.named(morning, "All"))
        assertTrue(ScreenSenseRules.problems(sheet.choices.map { it.line } + HabitShowChoiceRules.NOTE).isEmpty())
    }
}
