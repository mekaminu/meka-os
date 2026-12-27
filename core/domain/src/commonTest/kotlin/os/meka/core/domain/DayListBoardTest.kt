package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The folded Week board as Day lists (approved 2026-11-08, `BoardFolded.dc.html`): the strip, header and week steps. */
class DayListBoardTest {
    private fun task(id: String, est: Int?, done: Boolean = false) = Task(
        id = id, title = id, notes = null, lifecycle = if (done) Lifecycle.DONE else Lifecycle.ACTIVE, dueAtMs = null,
        scheduledAtMs = null, estimateMinutes = est, priority = 0, goalId = null, somedayKind = null, createdAtMs = 0L,
        completedAtMs = if (done) 1L else null, hasConflict = false, area = null,
    )

    private fun card(t: Task) = BoardCard(t, t.title, null, null, t.isDone, false)

    private val names = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    private val mon = CivilDate.toEpochDay(2026, 11, 9)

    private fun day(e: Long, today: Long, cards: List<BoardCard> = emptyList()) = BoardDay(
        epochDay = e, weekday = names[CivilDate.isoDayOfWeek(e) - 1], number = CivilDate.fromEpochDay(e).day.toString(),
        isToday = e == today, isPast = e < today, place = null, placeLabel = null, chips = emptyList(), moreChips = 0,
        cards = cards, countLine = "", accessibilityLabel = "",
    )

    private fun week(start: Long, today: Long, filled: Map<Long, List<BoardCard>> = emptyMap()) =
        BoardWeek(start, "", "", (0 until 7).map { day(start + it, today, filled[start + it].orEmpty()) })

    private val today = mon + 1 // Tue 10 Nov
    private val board = WeekBoard(today, listOf(
        week(mon, today, mapOf(
            mon to listOf(card(task("a", 30)), card(task("b", 15, done = true))),
            today to listOf(card(task("c", null)), card(task("d", 60))),
        )),
        week(mon + 7, today),
    ))

    @Test
    fun theStripShowsEachDaysPlannedLengthDoneIncluded() {
        val strip = DayListBoardRules.strip(board.weeks[0])
        assertEquals(listOf("M", "T", "W", "T", "F", "S", "S"), strip.map { it.letter })
        assertEquals(listOf("9", "10", "11"), strip.take(3).map { it.number })
        // Tuesday's "c" shows no length, so it adds nothing (week 7 A4: it had counted a hidden 30 min).
        assertEquals(listOf("45 min", "1 h", "·"), strip.take(3).map { it.length })
        assertEquals("Tuesday 10 November, today, 1 h planned", strip[1].spoken)
        assertEquals("Wednesday 11 November, nothing planned", strip[2].spoken)
        // The day's total on its Day list says the same as its pill.
        assertEquals(strip[1].length, DayListRules.view(board.weeks[0].days[1], 0, true).total)
    }

    /** Week 7 A4: a day whose tasks show no length says how many, never "nothing planned". */
    @Test
    fun aDayOfTasksWithNoLengthsSaysSo() {
        val w = week(mon, today, mapOf(today to listOf(card(task("x", null)), card(task("y", null)))))
        val strip = DayListBoardRules.strip(w)
        assertEquals("2 tasks", strip[1].length)
        assertEquals("Tuesday 10 November, today, 2 tasks, no lengths yet", strip[1].spoken)
        assertEquals("Week 46 · no lengths yet", DayListBoardRules.head(w).weekLine)
        assertEquals(DayListRules.NO_LENGTHS, DayListRules.view(w.days[1], 0, true).total)
    }

    @Test
    fun theHeaderNamesTheMonthTheWeekAndItsTotal() {
        val h = DayListBoardRules.head(board.weeks[0])
        assertEquals("November", h.month)
        assertEquals("Week 46 · 1 h 45 planned", h.weekLine)
        // Folded, the week alone, as the folded mockup: never a total cut in half beside the month (A10, week 4).
        assertEquals("Week 46", h.foldedLine)
        assertEquals("Week 47", DayListBoardRules.head(board.weeks[1]).foldedLine)
        assertEquals("Week 47 · nothing planned", DayListBoardRules.head(board.weeks[1]).weekLine)
    }

    @Test
    fun theDayLineAndThePrompt() {
        val d = board.weeks[0].days
        assertEquals("Tue 10 November · today", DayListBoardRules.dayTitle(d[1]))
        assertEquals("Wed 11 November", DayListBoardRules.dayTitle(d[2]))
        assertEquals("Add to Wed · Enter for the next", DayListBoardRules.placeholder(d[2]))
        assertEquals("Add to today · Enter for the next", DayListBoardRules.placeholder(d[0]))
    }

    @Test
    fun itOpensOnTodayAndKeepsTheChosenDay() {
        assertEquals(today, DayListBoardRules.shownDay(board, null))
        assertEquals(mon + 4, DayListBoardRules.shownDay(board, mon + 4))
        assertEquals(today, DayListBoardRules.shownDay(board, mon + 40))
        assertNull(DayListBoardRules.shownDay(WeekBoard(today, emptyList()), null))
    }

    @Test
    fun theArrowsStepAWeekAndBackLandsOnToday() {
        assertEquals(mon + 9, DayListBoardRules.stepWeek(board, mon + 2, 1))
        assertEquals(today, DayListBoardRules.stepWeek(board, mon + 9, -1))
        assertNull(DayListBoardRules.stepWeek(board, mon + 9, 1))
        assertNull(DayListBoardRules.stepWeek(board, today, -1))
    }

    @Test
    fun theSpreadShowsThreeDaysFromTheChosenOneHeldInsideTheWeek() {
        val w = board.weeks[0]
        assertEquals(3, DayListSpreadRules.countOrDefault(null))
        assertEquals(3, DayListSpreadRules.countOrDefault(5))
        assertEquals(listOf(today, today + 1, today + 2), DayListSpreadRules.inView(w, today, 3).map { it.epochDay })
        // Sunday with three across shows Fri · Sat · Sun.
        assertEquals(listOf(mon + 4, mon + 5, mon + 6), DayListSpreadRules.inView(w, mon + 6, 3).map { it.epochDay })
        assertEquals(listOf(mon + 5, mon + 6), DayListSpreadRules.inView(w, mon + 6, 2).map { it.epochDay })
        assertEquals(listOf(mon + 2), DayListSpreadRules.inView(w, mon + 2, 1).map { it.epochDay })
        // A day off the week starts at its Monday.
        assertEquals(mon, DayListSpreadRules.inView(w, mon + 30, 3).first().epochDay)
        assertEquals(listOf("1 day", "2 days", "3 days"), DayListSpreadRules.COUNTS.map(DayListSpreadRules::countLabel))
    }

    @Test
    fun theMacShowsThreeFiveOrSevenDaysFiveByDefault() {
        val today = mon + 2
        val w = week(mon, today)
        assertEquals(5, DayListSpreadRules.macCountOrDefault(null))
        assertEquals(5, DayListSpreadRules.macCountOrDefault(2))
        assertEquals(7, DayListSpreadRules.macCountOrDefault(7))
        // Five from Wednesday held inside the week: Wed · Thu · Fri · Sat · Sun.
        assertEquals((2L..6L).map { mon + it }, DayListSpreadRules.macInView(w, today, 5).map { it.epochDay })
        // Five from Monday: the working week.
        assertEquals((0L..4L).map { mon + it }, DayListSpreadRules.macInView(w, mon, 5).map { it.epochDay })
        // Seven is the whole week whichever day is chosen.
        assertEquals((0L..6L).map { mon + it }, DayListSpreadRules.macInView(w, mon + 5, 7).map { it.epochDay })
        assertEquals(listOf(mon + 4, mon + 5, mon + 6), DayListSpreadRules.macInView(w, mon + 6, 3).map { it.epochDay })
        // Narrow headings at every Mac count.
        val cs = DayListSpreadRules.macColumns(w, mon, 7)
        assertEquals(7, cs.size)
        assertEquals(true, cs[2].title.endsWith(" · today"))
        assertEquals("Add to Thu · Enter", cs[3].placeholder)
        assertEquals("Add to today · Enter", cs[0].placeholder)
    }

    @Test
    fun everyCountNamesTheDayTheSameWayAndNarrowColumnsOnlyShortenThePrompt() {
        val d = board.weeks[0].days
        val three = DayListSpreadRules.column(d[1], 3)
        assertEquals("Tue 10 · today", three.title)
        assertEquals("Add to Tue · Enter", three.placeholder)
        val two = DayListSpreadRules.column(d[2], 2)
        assertEquals("Wed 11", two.title)
        assertEquals("Add to Wed · Enter for the next", two.placeholder)
        // The same words as the one-day list's add bar.
        assertEquals(DayListBoardRules.placeholder(d[2]), two.placeholder)
        assertEquals("Wed 11", DayListSpreadRules.column(d[2], 3).title)
        assertEquals("Add to today · Enter for the next", DayListSpreadRules.column(d[0], 1).placeholder)
        assertEquals("Add to today · Enter", DayListSpreadRules.column(d[0], 3).placeholder)
    }

    @Test
    fun aHeldTaskLandsOnTheDayUnderTheFingerTodayOrLater() {
        // Pills along the top (40 px tall), three columns under them (Tue · Wed · Thu, 100 px wide).
        val pills = (0 until 7).map { k -> DayDropZone(mon + k, 10f + 40f * k, 0f, 48f + 40f * k, 40f, isColumn = false) }
        val cols = (0 until 3).map { k -> DayDropZone(today + k, 100f * k, 60f, 100f * k + 96f, 500f, isColumn = true) }
        val zones = pills + cols
        // Across into Wednesday's column, or onto Friday's pill.
        assertEquals(today + 1, DayListSpreadRules.dropDay(zones, 150f, 200f, board, today))
        assertEquals(mon + 4, DayListSpreadRules.dropDay(zones, 10f + 40f * 4 + 5f, 20f, board, today))
        // Its own column, Monday (past), the gap between columns or off the board: back where it was.
        assertNull(DayListSpreadRules.dropDay(zones, 50f, 200f, board, today))
        assertNull(DayListSpreadRules.dropDay(zones, 15f, 20f, board, today))
        assertNull(DayListSpreadRules.dropDay(zones, 98f, 200f, board, today))
        assertNull(DayListSpreadRules.dropDay(zones, 50f, 900f, board, today))
        // Next week's days are on the board; a day past it isn't.
        assertEquals(true, DayListSpreadRules.canDropOn(board, today, mon + 13))
        assertEquals(false, DayListSpreadRules.canDropOn(board, today, mon + 14))
        // The card under the finger shows once it leaves its own column.
        assertEquals(false, DayListSpreadRules.leftColumn(zones, 50f, 200f, today))
        assertEquals(true, DayListSpreadRules.leftColumn(zones, 150f, 200f, today))
        assertEquals(true, DayListSpreadRules.leftColumn(zones, 50f, 20f, today))
    }

    @Test
    fun anEmptyDaySaysItOnceAndNamesNoHandle() {
        // A18 (walk-through 2026-11-15, g4a 4): no "Nothing yet" total, no "0 of 0 done" bar, no drag hint.
        val empty = DayListRules.view(board.weeks[0].days[2], 0, true)
        assertEquals(false, DayListHints.showsCounts(empty))
        assertNull(DayListHints.hint(empty, DayListPlace.SPREAD))
        assertNull(DayListHints.hint(empty, DayListPlace.FOLDED_BOARD))
        // On its own the Day list keeps its typing tip (it names no handle).
        assertEquals(DayListRules.HINT, DayListHints.hint(empty, DayListPlace.ALONE))
        assertEquals(true, DayListHints.showsCounts(DayListRules.view(board.weeks[0].days[1], 0, true)))
    }

    @Test
    fun aHintNamesTheHandleOnlyWhenARowHasOne() {
        // A18 (g4a 15): a lone open task has no ≡ on the folded board, so the hint offers the tap alone.
        val lone = day(mon + 4, today, listOf(card(task("e", 45)), card(task("f", 15, done = true))))
        val v = DayListRules.view(lone, 0, false)
        assertEquals(false, DayListHints.hasGrip(v, v.rows[0], acrossDays = false))
        assertEquals(DayListHints.TAP_ONLY, DayListHints.hint(v, DayListPlace.FOLDED_BOARD))
        // In the spread the same task drags to another day, so its ≡ and the hint stay.
        assertEquals(true, DayListHints.hasGrip(v, v.rows[0], acrossDays = true))
        assertEquals(DayListSpreadRules.HINT, DayListHints.hint(v, DayListPlace.SPREAD))
        // Two open tasks: the folded board's ≡ reorders them.
        val two = DayListRules.view(board.weeks[0].days[1], 0, false)
        assertEquals(DayListBoardRules.HINT, DayListHints.hint(two, DayListPlace.FOLDED_BOARD))
        // Only done tasks: nothing to drag or move, so no hint at all.
        val allDone = DayListRules.view(day(mon + 5, today, listOf(card(task("g", 15, done = true)))), 0, false)
        assertNull(DayListHints.hint(allDone, DayListPlace.FOLDED_BOARD))
        assertNull(DayListHints.hint(allDone, DayListPlace.SPREAD))
    }

    /**
     * Found and fixing week 9, A4 (g07 3): the Board left out Thursday's Parents' evening, Friday's Inset day and
     * Wednesday's Book fair week. A day's events the rows don't name sit in one line under its title, all-day first.
     */
    @Test
    fun theDaysEventsAreNamedUnderItsTitleOnceEach() {
        val thu = day(mon + 3, today).copy(busy = listOf(
            DayBusy(9 * 60, 17 * 60 + 30, work = true, title = DayListRules.WORK),
            DayBusy(17 * 60 + 30, 18 * 60, title = DayListRules.HOME),
            DayBusy(18 * 60, 19 * 60, title = "Parents' evening"),
        ))
        assertEquals("On the calendar: Parents' evening 18:00–19:00", DayListRules.view(thu, 0, true).calendarLine)
        val fri = day(mon + 4, today).copy(allDay = listOf("Inset day"))
        assertEquals("On the calendar: Inset day all day", DayListRules.view(fri, 0, false).calendarLine)
        // A day with nothing on its calendar, or only work and the journeys, says nothing.
        assertNull(DayListRules.view(day(mon + 2, today), 0, true).calendarLine)
        assertNull(DayListRules.view(thu.copy(busy = thu.busy.take(2)), 0, true).calendarLine)

        // An event a row's line already names (the dinner the tasks wait for) isn't said again; the rest are.
        val wed = day(mon + 2, today, listOf(card(task("late", 60).copy(scheduledAtMs = null)))).copy(
            allDay = listOf("Book fair week"),
            busy = listOf(DayBusy(9 * 60, 12 * 60, title = "Dinner with Grandma Rose"), DayBusy(15 * 60, 16 * 60, title = "Dentist")),
        )
        val v = DayListRules.view(wed, 0, true)
        val said = v.rows.mapNotNull { it.breakBefore }.joinToString()
        assertEquals(true, said.contains("Dinner with Grandma Rose"), said)
        assertEquals("On the calendar: Book fair week all day · Dentist 15:00–16:00", v.calendarLine)

        // Past four it ends "+ N more"; a whole-day timed event is named once, as all day.
        val many = day(mon + 5, today).copy(
            allDay = listOf("Half term", "Long day"),
            busy = listOf(DayBusy(0, 24 * 60, title = "Long day")) + (1..4).map { DayBusy(10 * 60 + it * 60, 10 * 60 + it * 60 + 30, title = "E$it") },
        )
        assertEquals(
            "On the calendar: Half term all day · Long day all day · E1 11:00–11:30 · E2 12:00–12:30 · + 2 more",
            DayListRules.view(many, 0, true).calendarLine,
        )
    }

    /**
     * Found and fixing week 10, A4 (g08 3): the open Board's narrow columns drew the calendar line under the rows, where
     * Wednesday's "↓ 1 more" cut off Book fair week. A narrow column names the all-day events at its top and the timed
     * ones under the rows, each once, the two together saying what [DayListView.calendarLine] says.
     */
    @Test
    fun aNarrowColumnNamesItsAllDayEventsAtTheTop() {
        val wed = day(mon + 2, today, listOf(card(task("late", 60).copy(scheduledAtMs = null)))).copy(
            allDay = listOf("Book fair week"),
            busy = listOf(DayBusy(9 * 60, 12 * 60, title = "Dinner with Grandma Rose"), DayBusy(15 * 60, 16 * 60, title = "Dentist")),
        )
        val v = DayListRules.view(wed, 0, true)
        assertEquals("All day: Book fair week", v.calendarTop)
        assertEquals("On the calendar: Dentist 15:00–16:00", v.calendarFoot)
        // Friday's inset day is all at the top, nothing at the foot.
        val fri = DayListRules.view(day(mon + 4, today).copy(allDay = listOf("Inset day")), 0, false)
        assertEquals("All day: Inset day", fri.calendarTop)
        assertNull(fri.calendarFoot)
        // A day with only timed events has no top line; one with nothing has neither.
        val thu = DayListRules.view(day(mon + 3, today).copy(busy = listOf(DayBusy(18 * 60, 19 * 60, title = "Parents' evening"))), 0, true)
        assertNull(thu.calendarTop)
        assertEquals("On the calendar: Parents' evening 18:00–19:00", thu.calendarFoot)
        val none = DayListRules.view(day(mon + 2, today), 0, true)
        assertNull(none.calendarTop)
        assertNull(none.calendarFoot)
        // Past four all-day events the top line ends "+ N more".
        val many = DayListRules.view(day(mon + 5, today).copy(allDay = (1..6).map { "A$it" }), 0, true)
        assertEquals("All day: A1 · A2 · A3 · A4 · + 2 more", many.calendarTop)
    }
}
