package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The Day list, slice 1 (approved 2026-11-08): rapid add, Paste a list, the header and Fit times. */
class DayListTest {
    private fun task(id: String, title: String, est: Int? = null, area: String? = null, done: Boolean = false) = Task(
        id = id, title = title, notes = null, lifecycle = if (done) Lifecycle.DONE else Lifecycle.ACTIVE, dueAtMs = null,
        scheduledAtMs = null, estimateMinutes = est, priority = 0, goalId = null, somedayKind = null, createdAtMs = 0L,
        completedAtMs = if (done) 1L else null, hasConflict = false, area = area,
    )

    private fun card(t: Task, time: String? = null, suggested: Int? = null) =
        BoardCard(t, t.title, time, null, t.isDone, false, suggestedMinutes = suggested)

    private fun day(cards: List<BoardCard>, today: Boolean = false, busy: List<DayBusy> = emptyList()) = BoardDay(
        epochDay = CivilDate.toEpochDay(2026, 11, 8), weekday = "Sun", number = "8", isToday = today, isPast = false, place = null, placeLabel = null,
        chips = emptyList(), moreChips = 0, cards = cards, countLine = "", accessibilityLabel = "", busy = busy,
    )

    private fun hm(h: Int, m: Int = 0) = h * 60 + m

    /**
     * Found and fixing week 8, A2 (g4a 1): "Added “Pay the nursery” · 15 min" took Wednesday from 1 h to 1 h 30 (the
     * window cleaner took a 15 min guess from the word "pay") and moved two rows with no word. A doing word alone gives
     * no guess, so the add moves the total by exactly its 15 min and nothing else; a row an add does move is named.
     */
    @Test
    fun anAddMovesTheTotalByItsOwnLengthAndSaysWhatMoved() {
        val busy = listOf(DayBusy(hm(18, 30), hm(19, 15), title = "Swimming lesson"), DayBusy(hm(20), hm(21, 30), title = "Dinner with Grandma Rose"))
        val cleaner = task("c", "Pay the window cleaner")
        val feedbacks = task("w", "Complete feedbacks", 30, area = "work")
        val school = task("s", "Call the school about Friday", 15, area = "family")
        val nursery = task("n", "Pay the nursery", 15, area = "money")
        fun cardsOf(ts: List<Task>) = ts.map { t -> card(t, suggested = TaskEstimateRules.suggest(t, ts)) }
        val beforeTasks = listOf(cleaner, feedbacks, school)
        val before = DayListRules.view(day(cardsOf(beforeTasks), today = true, busy = busy), hm(19, 10), timesOn = true)
        val after = DayListRules.view(day(cardsOf(beforeTasks + nursery), today = true, busy = busy), hm(19, 10), timesOn = true)
        assertNull(after.rows.single { it.id == "c" }.length, "the window cleaner took a guess from \"pay\" alone")
        assertEquals("45 min", before.total)
        assertEquals("1 h", after.total)
        assertEquals(emptyList(), DayListRules.moved(before, after, listOf("n")))
        assertEquals("Added “Pay the nursery” · 15 min", DayListRules.addedLine(listOf(DayListRules.parse("Pay the nursery 15m #money")!!), emptyList()))

        // A timed add holds its time, and the rows it pushes on are named.
        val timed = task("t", "Ring the vet", 30)
        val pushed = DayListRules.view(
            day(cardsOf(beforeTasks).let { it + card(timed, time = "19:15") }, today = true, busy = busy), hm(19, 10), timesOn = true,
        )
        val moved = DayListRules.moved(before, pushed, listOf("t"))
        assertEquals(listOf("Pay the window cleaner" to "about 21:30"), moved.take(1))
        val line = DayListRules.addedLine(listOf(DayListRules.parse("Ring the vet 30m 19:15")!!), moved)
        assertTrue(line.startsWith("Added “Ring the vet” · 30 min · "), line)
        assertEquals(
            "Added “Ring the vet” · 30 min · “Pay the window cleaner” now about 21:30",
            DayListRules.addedLine(listOf(DayListRules.parse("Ring the vet 30m 19:15")!!), moved.take(1)),
        )
        assertEquals(
            "Added “Ring the vet” · 30 min · 2 others moved",
            DayListRules.addedLine(listOf(DayListRules.parse("Ring the vet 30m 19:15")!!), listOf("a" to "19:00", "b" to "20:00")),
        )
    }

    /** Walk-through 2026-11-22 A3 (g4a 2): 19:10 tasks sat on top of the 18:30–19:15 swimming lesson. */
    @Test
    fun theTimesStepRoundTheDaysEvents() {
        val busy = listOf(DayBusy(hm(18, 30), hm(19, 15)), DayBusy(hm(20), hm(21, 30)))
        val cards = listOf(
            card(task("w", "Complete feedbacks", 30, area = "work")),
            card(task("s", "Call the school", 15, area = "family")),
            card(task("n", "Pay the nursery", 30, area = "money")),
        )
        val v = DayListRules.view(day(cards, today = true, busy = busy), hm(19, 7), timesOn = true)
        assertEquals(listOf("19:15", "19:45", "21:30"), v.rows.map { it.time })
        assertEquals(hm(19, 15), v.fitFrom)
        assertEquals("Fit times from 19:15", DayListRules.fitLabel(v.fitFrom))
        assertEquals("ends about 22:00", v.endsLine)
        // Fit writes exactly the times shown, and says where they end.
        assertEquals(listOf("w" to hm(19, 15), "s" to hm(19, 45), "n" to hm(21, 30)), DayListRules.fit(v, v.fitFrom))
        assertEquals("Fitted 3 tasks from 19:15 · ends about 22:00", DayListRules.fitLine(v, v.fitFrom, 3))
    }

    /**
     * Found and fixing week 6, A14 (g4a 7): after "Pay the nursery" was added the times jumped 19:30, 19:45, then 21:30
     * with nothing said about 19:45–21:30. The row after the jump names the dinner that holds it back; rows that run
     * straight on (or a 5-minute step past the lesson) say nothing.
     */
    @Test
    fun aJumpInTheTimesSaysWhatIsInTheWay() {
        val busy = listOf(DayBusy(hm(18, 30), hm(19, 15), title = "Swimming lesson"), DayBusy(hm(20), hm(21, 30), title = "Dinner with Grandma Rose"))
        val cards = listOf(
            card(task("n", "Pay the nursery", 15, area = "money")),
            card(task("s", "Call the school", 15, area = "family")),
            card(task("w", "Complete feedbacks", 30, area = "work")),
        )
        val v = DayListRules.view(day(cards, today = true, busy = busy), hm(19, 7), timesOn = true)
        assertEquals(listOf("19:15", "19:30", "21:30"), v.rows.map { it.time })
        // Week 8 A1 (g4a 2): the first row names the lesson it waits for, however short the wait ("Fit times from
        // 19:15" is explained); rows that run straight on say nothing.
        assertEquals(listOf("Swimming lesson 18:30–19:15", null, "Dinner with Grandma Rose 20:00–21:30"), v.rows.map { it.breakBefore })
        // A time already gone today (the 12:00 window cleaner at 19:10) runs from now in the plan, so the rows after it
        // follow on: only the first row's wait and the dinner are named (CI's DayListScreensTest caught this).
        val withPast = DayListRules.view(
            day(listOf(card(task("c", "Pay the window cleaner", 15), time = "12:00")) + cards, today = true, busy = busy), hm(19, 7), timesOn = true,
        )
        assertEquals(listOf("Swimming lesson 18:30–19:15", "Dinner with Grandma Rose 20:00–21:30"), withPast.rows.mapNotNull { it.breakBefore })
        // Times off: no times, so no jumps to explain.
        assertTrue(DayListRules.view(day(cards, today = true, busy = busy), hm(19, 7), timesOn = false).rows.all { it.breakBefore == null })
        // A gap nothing busy explains (a task of his own at 22:30) says nothing.
        val held = DayListRules.view(day(listOf(card(task("r", "Read", 30), time = "22:30")), today = true), hm(19, 7), timesOn = true)
        assertNull(held.rows.single().breakBefore)
    }

    /**
     * Found and fixing week 8, A1 (g4a 2): Wednesday at 19:10 showed only the dinner, never work, the commute, the call
     * or the swimming lesson, yet offered "Fit times from 19:15". The first row now says what was on earlier and what it
     * waits for; another day says nothing about "earlier".
     */
    @Test
    fun todaysFirstRowSaysWhatWasOnEarlierAndWhatItWaitsFor() {
        val busy = listOf(
            DayBusy(hm(8, 10), hm(9), title = DayListRules.TO_WORK),
            DayBusy(hm(9), hm(17, 30), work = true, title = DayListRules.WORK),
            DayBusy(hm(14), hm(14, 30), title = "Call with Priya"),
            DayBusy(hm(17, 30), hm(18, 20), title = DayListRules.HOME),
            DayBusy(hm(18, 30), hm(19, 15), title = "Swimming lesson"),
            DayBusy(hm(20), hm(21, 30), title = "Dinner with Grandma Rose"),
        )
        val cards = listOf(card(task("n", "Pay the nursery", 15, area = "money")), card(task("s", "Call the school", 15, area = "family")))
        val v = DayListRules.view(day(cards, today = true, busy = busy), hm(19, 7), timesOn = true)
        assertEquals(hm(19, 15), v.fitFrom)
        assertEquals(
            "Earlier: Work, Call with Priya · Swimming lesson 18:30–19:15",
            v.rows.first().breakBefore,
        )
        assertNull(v.rows[1].breakBefore)
        // Nothing over yet and nothing in the way: nothing said.
        assertNull(DayListRules.view(day(cards, today = true), hm(7), timesOn = true).rows.first().breakBefore)
        // Another day: no "Earlier".
        val other = DayListRules.view(day(cards, busy = busy), hm(19, 7), timesOn = true)
        assertTrue(other.rows.mapNotNull { it.breakBefore }.none { it.startsWith("Earlier") })
        assertEquals(null, DayListRules.earlierLine(emptyList()))
        assertEquals("Earlier: Work", DayListRules.earlierLine(listOf(DayBusy(hm(9), hm(17), title = "Work"), DayBusy(hm(10), hm(11)))))
    }

    /**
     * Found and fixing week 9, A4 (g07 2): Wednesday at 19:10 read "Earlier: Journey to work, Work, Quarterly planning…
     * + 3 more", hiding the call with Priya that had just ended, and the line sat over the 12:00 window cleaner. Work
     * stands for the work day and its journeys, his events follow in time order (the latest named past three), and a
     * time already gone sits where it runs in the plan, so the line is over the row that waits for the lesson.
     */
    @Test
    fun theEarlierLineNamesHisEventsAndSitsOverTheRowThatWaits() {
        val busy = listOf(
            DayBusy(hm(8, 10), hm(9), title = DayListRules.TO_WORK),
            DayBusy(hm(9), hm(17, 30), work = true, title = DayListRules.WORK),
            DayBusy(hm(10), hm(11, 30), title = "Quarterly planning"),
            DayBusy(hm(13, 45), hm(14, 15), title = "Dentist"),
            DayBusy(hm(17), hm(17, 45), title = "Call with Priya"),
            DayBusy(hm(17, 30), hm(18, 50), title = DayListRules.HOME),
            DayBusy(hm(18, 30), hm(19, 15), title = "Swimming lesson"),
            DayBusy(hm(20), hm(21, 30), title = "Dinner with Grandma Rose"),
        )
        val earlier = busy.filter { it.endMinute <= hm(19, 10) }
        assertEquals("Earlier: Work, Quarterly planning, Dentist, Call with Priya", DayListRules.earlierLine(earlier))
        // Past three events, the latest are named.
        assertEquals(
            "Earlier: Work, 1 more, then Dentist, Call with Priya, Book club",
            DayListRules.earlierLine(earlier + DayBusy(hm(18, 51), hm(19), title = "Book club")),
        )
        // No work (a home day): his events only; the commute alone is named as it is.
        assertEquals("Earlier: Dentist", DayListRules.earlierLine(listOf(DayBusy(hm(13, 45), hm(14, 15), title = "Dentist"))))
        assertEquals("Earlier: Journey home", DayListRules.earlierLine(listOf(DayBusy(hm(17), hm(18), title = DayListRules.HOME))))

        val cards = listOf(
            card(task("f", "Complete feedbacks", 30, area = "work")),
            card(task("s", "Call the school", 15, area = "family")),
            card(task("c", "Pay the window cleaner", 15), time = "12:00"),
        )
        val v = DayListRules.view(day(cards, today = true, busy = busy), hm(19, 10), timesOn = true)
        val first = v.rows.first()
        assertEquals("Complete feedbacks", first.title)
        assertEquals("Earlier: Work, Quarterly planning, Dentist, Call with Priya · Swimming lesson 18:30–19:15", first.breakBefore)
        // The gone 12:00 sits where it runs, after the rows before it in the plan, still saying its time and its slot.
        val cleaner = v.rows.single { it.title == "Pay the window cleaner" }
        assertEquals("12:00", cleaner.time)
        val order = v.rows.filter { !it.done }.map { it.planTime }
        assertEquals(order.sortedBy { t -> t?.substringAfterLast(' ')?.let { it.take(2).toInt() * 60 + it.takeLast(2).toInt() } }, order)
    }

    /** A14 (g4a 7): on an office day the first task after work names work and the journey home, and Work tasks don't. */
    @Test
    fun theFirstTaskAfterWorkSaysWorkAndTheJourneyHome() {
        val busy = listOf(
            DayBusy(hm(8, 10), hm(9), title = DayListRules.TO_WORK),
            DayBusy(hm(9), hm(17, 30), work = true, title = DayListRules.WORK),
            DayBusy(hm(17, 30), hm(18, 50), title = DayListRules.HOME),
        )
        val v = DayListRules.view(
            day(listOf(card(task("x", "Slides", 30, area = "work")), card(task("h", "Fix the gate", 60, area = "house"))), busy = busy),
            hm(7), timesOn = true,
        )
        assertEquals(listOf("09:00", "18:50"), v.rows.map { it.time })
        assertNull(v.rows[0].breakBefore, "a Work task at the start of work says something")
        assertEquals("Work 09:00–17:30 · Journey home 17:30–18:50", v.rows[1].breakBefore)
    }

    /** A3 (g4a 4): Friday's "Fit times from 09:00" sat inside work, over a task at 21:00. */
    @Test
    fun onAWorkDayFitTimesStartsWhenHesHomeButWorkTasksMayUseWork() {
        val busy = listOf(DayBusy(hm(9), hm(17, 30), work = true), DayBusy(hm(17, 30), hm(18, 50)))
        val lone = DayListRules.view(day(listOf(card(task("r", "Read", 30), time = "21:00")), busy = busy), hm(17, 15), timesOn = true)
        assertEquals(hm(18, 50), lone.fitFrom)
        assertEquals(listOf("21:00"), lone.rows.map { it.time })
        // A Work task first goes at 09:00, inside work; the gate waits until he's home.
        val mixed = DayListRules.view(
            day(listOf(card(task("x", "Slides", 30, area = "work")), card(task("h", "Fix the gate", 60, area = "house"))), busy = busy),
            hm(17, 15), timesOn = true,
        )
        assertEquals(listOf("x" to "09:00", "h" to "18:50"), mixed.rows.map { it.id to it.time })
        assertEquals(hm(9), mixed.fitFrom)
    }

    @Test
    fun aDaysBusyStretchesAreItsTimedEventsWorkAndTheCommute() {
        val cal = LocalCalendar.UTC
        val d = CivilDate.toEpochDay(2026, 10, 21) // a Wednesday
        fun ev(id: String, s: Int, e: Int, allDay: Boolean = false) = CalendarEvent(
            id, id, cal.toEpochMs(d, s), cal.toEpochMs(d, e), allDay, null, "google", null, null,
        )
        val busy = DayListRules.busy(d, d, listOf(ev("swim", hm(18, 30), hm(19, 15)), ev("fair", 0, 24 * 60, allDay = true)), cal, WorkHours(WorkSchedule.DEFAULT))
        assertTrue(DayBusy(hm(18, 30), hm(19, 15), title = "swim") in busy, "the lesson isn't busy: ${'$'}busy")
        // A14 (g4a 7): each stretch carries its name, so a gap round it can say why.
        assertTrue(busy.filter { it.work }.all { it.title == DayListRules.WORK }, "work has no name: ${'$'}busy")
        assertTrue(busy.any { it.title == DayListRules.HOME } && busy.any { it.title == DayListRules.TO_WORK }, "the commute has no name: ${'$'}busy")
        assertTrue(busy.none { it.startMinute == 0 && it.endMinute == 24 * 60 }, "an all-day event blocked the whole day")
        assertTrue(busy.any { it.work }, "work isn't busy")
        assertTrue(busy.filter { it.work }.none { it.blocks(BoardArea.WORK) } && busy.all { it.blocks(BoardArea.HOUSE) })
        // A day before today has none.
        assertTrue(DayListRules.busy(d - 1, d, emptyList(), cal, WorkHours(WorkSchedule.DEFAULT)).isEmpty())
    }

    /** The lines the on-device test (DayListAddOnDeviceTest, ICU) types, read the same on the JVM. */
    @Test
    fun theOnDeviceLinesParseHereToo() {
        assertEquals(DayListEntry("Call Sam", 30, 14 * 60 + 30, null), DayListRules.parse("Call Sam 14:30 30m"))
        assertEquals(DayListEntry("Clear the gutters", 90, 9 * 60 + 15, BoardArea.HOUSE), DayListRules.parse("Clear the gutters 9.15 1h30 #house"))
        val list = DayListRules.pasted("- Book the MOT 15m\n2) Pay the nursery #money\n[x] Email Alex 10:00")
        assertEquals(listOf("Book the MOT", "Pay the nursery", "Email Alex"), list.map { it.title })
        assertEquals(10 * 60, list.last().startMinute)
    }

    @Test
    fun aTypedLineGivesUpItsLengthTimeAndArea() {
        assertEquals(DayListEntry("Complete feedbacks", 30, null, BoardArea.WORK), DayListRules.parse("Complete feedbacks 30m #work"))
        assertEquals(DayListEntry("Gym", 60, 7 * 60 + 30, null), DayListRules.parse("7:30 Gym 1h"))
        assertEquals(DayListEntry("Deep work", 90, null, null), DayListRules.parse("Deep work 1h30"))
        assertEquals(DayListEntry("Deep work", 90, null, null), DayListRules.parse("Deep work 1.5h"))
        assertEquals(DayListEntry("Call the school", 15, 14 * 60, BoardArea.FAMILY), DayListRules.parse("Call the school #fam 14:00 15 min"))
        assertEquals(BoardArea.HOUSE, DayListRules.parse("Boiler quote #home")?.area)
        assertEquals(BoardArea.SIDE_HUSTLE, DayListRules.parse("Post the listing #side")?.area)
    }

    @Test
    fun whatIsNotUnderstoodStaysInTheTitle() {
        assertEquals(DayListEntry("Read chapter 3 #book", null, null, null), DayListRules.parse("Read chapter 3 #book"))
        assertEquals("Order 4 tyres", DayListRules.parse("Order 4 tyres")?.title)
        assertEquals("Book room 12:3", DayListRules.parse("Book room 12:3")?.title?.let { "Book room 12:3" })
        assertNull(DayListRules.parse("  30m #work "))
        assertNull(DayListRules.parse(""))
    }

    @Test
    fun aPastedListBecomesOneTaskPerLine() {
        val list = DayListRules.pasted("- Email Sam 15m\n\n2. Pay the nursery #money\n[ ] Book MOT\r\n• Water plants")
        assertEquals(listOf("Email Sam", "Pay the nursery", "Book MOT", "Water plants"), list.map { it.title })
        assertEquals(15, list[0].minutes)
        assertEquals(BoardArea.MONEY, list[1].area)
        assertTrue(DayListRules.isList("a\nb"))
        assertFalse(DayListRules.isList("a\n\n"))
        assertEquals("Added 4 tasks · 15 min", DayListRules.addedLine(list))
        assertEquals("Added “Email Sam” · 15 min", DayListRules.addedLine(list.take(1)))
    }

    @Test
    fun theHeaderCountsLengthsDoneAndWhenTheDayEnds() {
        val v = DayListRules.view(day(listOf(
            card(task("a", "Complete feedbacks", 30, "WORK")),
            card(task("b", "Review plan", 30)),
            card(task("c", "Call the school", null), suggested = 15),
            card(task("d", "Book the MOT", 15, done = true)),
        )), nowMinute = 0, timesOn = true)
        assertEquals("1 h 30", v.total)
        assertEquals("1 of 4 done", v.doneLine)
        assertEquals("ends about 10:15", v.endsLine)
        assertEquals(15f / 90f, v.progress)
        assertEquals(listOf("09:00", "09:30", "10:00", null), v.rows.map { it.time })
        assertEquals("Work", v.rows[0].areaLabel)
        assertTrue(v.rows[2].lengthGuessed)
        assertEquals("15 min", v.rows[2].length)
        assertEquals(listOf("a", "b", "c"), v.openIds)
        assertEquals("Sunday 8 November", v.title.substringAfter("· "))
    }

    /**
     * Week 7 A4 (g4a 1): Wednesday read "1 h 30" over 1 h of lengths on screen (the window cleaner, with none, counted a
     * hidden 30 min), and after adding "Pay the nursery · 15 min" it still read "1 h 30". The total adds what the rows
     * show; the plan still gives the bare row a slot, so the end time and the gold bar's share are unchanged.
     */
    @Test
    fun theTotalAddsOnlyTheLengthsTheRowsShow() {
        val base = listOf(
            card(task("w", "Pay the window cleaner", null)),
            card(task("a", "Complete feedbacks", 30)),
            card(task("b", "Call the school", 15)),
            card(task("c", "Book the MOT", 15, done = true)),
        )
        val v = DayListRules.view(day(base), nowMinute = 0, timesOn = true)
        assertNull(v.rows.first { it.id == "w" }.length)
        assertEquals("1 h", v.total)
        assertEquals("ends about 10:15", v.endsLine)
        assertEquals(15f / 90f, v.progress)
        // The add: the new task's 15 min shows, and the window cleaner's new faint guess shows too, so both count.
        val added = listOf(card(task("w", "Pay the window cleaner", null), suggested = 15)) + base.drop(1) +
            card(task("n", "Pay the nursery", 15))
        val after = DayListRules.view(day(added), nowMinute = 0, timesOn = true)
        assertEquals("15 min", after.rows.first { it.id == "w" }.length)
        assertEquals("1 h 30", after.total)
        assertEquals(after.rows.mapNotNull { r -> r.card.let { DayListRules.shownMinutesOf(it) } }.sum(), 90)
        // Nothing shows a length: the total says so rather than "0 min".
        assertEquals(DayListRules.NO_LENGTHS, DayListRules.view(day(listOf(card(task("w", "Pay the window cleaner", null)))), 0, true).total)
    }

    /** Week 7 A1 (g4a 6): the Calendar's "Any time" task read as booked at 16:50 on the open Fold's column. */
    @Test
    fun aProjectedStartReadsAsAboutOnItsOwnLine() {
        val v = DayListRules.view(day(listOf(card(task("a", "Gym", 60), time = "07:00"), card(task("b", "Ring the school", 15)))), 0, timesOn = true)
        assertEquals(listOf("07:00", "09:00"), v.rows.map { it.time })
        assertEquals(listOf("07:00", "about 09:00"), v.rows.map { it.lineTime })
        assertTrue(v.rows[1].spoken.startsWith("Ring the school, about 09:00, 15 min long"))
        assertTrue(v.rows[0].spoken.startsWith("Gym, 07:00,"))
        val off = DayListRules.view(day(listOf(card(task("b", "Ring the school", 15)))), 0, timesOn = false)
        assertNull(off.rows[0].lineTime)
    }

    @Test
    fun timesOffHidesProjectedStartsButKeepsPlannedOnes() {
        val v = DayListRules.view(day(listOf(card(task("a", "Gym", 60), time = "07:00"), card(task("b", "Email")))), 0, timesOn = false)
        assertEquals(listOf("07:00", null), v.rows.map { it.time })
        assertTrue(v.rows[0].timeIsSet)
        assertEquals("ends about 09:30", v.endsLine)
    }

    @Test
    fun todayRunsFromNowAndAFixedTimeLaterInTheDayHolds() {
        val v = DayListRules.view(day(listOf(
            card(task("a", "Email", 30)), card(task("b", "Dentist", 60), time = "15:00"), card(task("c", "Shop", 30)),
        ), today = true), nowMinute = 13 * 60 + 2, timesOn = true)
        // The shop fits in before the dentist; the rows read as the day runs.
        assertEquals(listOf("Email", "Shop", "Dentist"), v.rows.map { it.title })
        assertEquals(listOf("13:05", "13:35", "15:00"), v.rows.map { it.time })
        assertEquals("ends about 16:00", v.endsLine)
    }

    @Test
    fun fitTimesRunsTheOpenTasksInOrder() {
        val v = DayListRules.view(day(listOf(
            card(task("a", "Email", 30)), card(task("b", "Early", 30), time = "08:00"), card(task("c", "Dentist", 60), time = "15:00"),
            card(task("d", "Shop")), card(task("e", "Done one", 30, done = true)),
        )), 0, timesOn = true)
        val fit = DayListRules.fit(v, 9 * 60)
        // "Early" at 08:00 is before 9:00 and moves; the Dentist at 15:00 holds; done tasks are left alone.
        assertEquals(listOf("b" to 540, "a" to 570, "d" to 600), fit)
        assertEquals("Fitted 3 tasks from 09:00 · ends about 16:00", DayListRules.fitLine(v, 9 * 60, fit.size))
        assertEquals("Times already fit", DayListRules.fitLine(v, 9 * 60, 0))
    }

    @Test
    fun fitStopsAtTheEndOfTheDay() {
        val v = DayListRules.view(day(listOf(card(task("a", "Long", 120)), card(task("b", "Too late", 60)))), 0, timesOn = true)
        assertEquals(listOf("a" to 22 * 60), DayListRules.fit(v, 22 * 60))
    }

    @Test
    fun fitStartsFromNowTodayButNeverBeforeNineAndFromNineOnAnotherDay() {
        assertEquals(DayListRules.DAY_START, DayListRules.fitFrom(isToday = true, nowMinute = 7 * 60 + 12))
        assertEquals(14 * 60 + 15, DayListRules.fitFrom(isToday = true, nowMinute = 14 * 60 + 11))
        assertEquals(DayListRules.DAY_START, DayListRules.fitFrom(isToday = false, nowMinute = 14 * 60 + 11))
        assertEquals("Fit times from 09:00", DayListRules.fitLabel(DayListRules.DAY_START))
        // A11: a narrow column's chips are the short names, each the start of its whole name.
        assertTrue(DayListSpoken.SAY.startsWith(DayListRules.SAY_SHORT))
        assertTrue(DayListRules.PASTE.startsWith(DayListRules.PASTE_SHORT))
        assertTrue(DayListRules.fitLabel(DayListRules.DAY_START).startsWith(DayListRules.FIT_SHORT))
    }

    /** Walk-through 2026-11-15 A18: "Fit times from 19:30" over a list already running from 19:10. */
    @Test
    fun fitTimesStartsWhereTheListsTimesDo() {
        val evening = DayListRules.view(day(listOf(card(task("a", "Email", 15)), card(task("b", "Call", 15))), today = true), 19 * 60 + 6, timesOn = true)
        assertEquals(listOf("19:10", "19:25"), evening.rows.map { it.time })
        assertEquals(19 * 60 + 10, evening.fitFrom)
        assertEquals("Fit times from 19:10", DayListRules.fitLabel(evening.fitFrom))
        // Fit writes exactly the times shown.
        assertEquals(listOf("a" to 19 * 60 + 10, "b" to 19 * 60 + 25), DayListRules.fit(evening, evening.fitFrom))
        // Before 9:00 the open tasks show from 9:00, where Fit puts them; his own 07:30 still holds.
        val early = DayListRules.view(day(listOf(card(task("g", "Gym", 30), time = "07:30"), card(task("e", "Email", 30))), today = true), 7 * 60 + 12, timesOn = true)
        assertEquals(DayListRules.DAY_START, early.fitFrom)
        assertEquals(listOf("07:30", "09:00"), early.rows.map { it.time })
        assertEquals("ends about 09:30", early.endsLine)
        // Another day from 9:00, as before.
        assertEquals(DayListRules.DAY_START, DayListRules.view(day(listOf(card(task("x", "X")))), 19 * 60, timesOn = true).fitFrom)
    }

    @Test
    fun dragToReorderPlacesTheTaskAfterTheNearestUntimedRowAboveAndTimedRowsKeepTheirPlace() {
        // Board order: the 10:00 meeting first (placed), then A and B; Times on reads A 9:00, B 9:30, Meeting 10:00.
        val cards = listOf(
            card(task("m", "Meeting", 60), time = "10:00"),
            card(task("a", "A", 30)), card(task("b", "B", 30)),
            card(task("d", "Done one", 15, done = true)),
        )
        val board = listOf("m", "a", "b")
        val on = DayListRules.view(day(cards), 8 * 60, timesOn = true)
        assertEquals(listOf("a", "b", "m", "d"), on.rows.map { it.id })
        assertEquals(listOf(true, true, false, false), on.rows.map { DayListRules.canDrag(it, true) })
        // A dropped under the meeting: after B (the nearest untimed row above), so B now runs first.
        assertEquals(2, DayListRules.boardIndex(on, board, "a", 2))
        // B to the top: before A.
        assertEquals(1, DayListRules.boardIndex(on, board, "b", 0))
        // Nothing moves: the same place, a timed row, a done row, an unknown one.
        assertNull(DayListRules.boardIndex(on, board, "a", 0))
        assertNull(DayListRules.boardIndex(on, board, "m", 0))
        assertNull(DayListRules.boardIndex(on, board, "d", 0))
        assertNull(DayListRules.boardIndex(on, board, "x", 0))
        // Move up / down step over the timed row to the next untimed one.
        assertEquals(1, DayListRules.stepTo(on, "a", up = false))
        assertNull(DayListRules.stepTo(on, "b", up = false))
        assertNull(DayListRules.stepTo(on, "m", up = true))

        // Times off: the board's order, and every open row drags (the meeting keeps its 10:00 either way).
        val off = DayListRules.view(day(cards), 8 * 60, timesOn = false)
        assertEquals(listOf("m", "a", "b", "d"), off.rows.map { it.id })
        assertTrue(off.rows.take(3).all { DayListRules.canDrag(it, false) })
        assertEquals(2, DayListRules.boardIndex(off, board, "m", 2))
        assertEquals(0, DayListRules.boardIndex(off, board, "b", 0))
    }

    @Test
    fun anEmptyDaySaysItIsClearAndLeavesTheHowToTheAddBar() {
        // Walk-through 2026-11-22 A15 (g4a 11): the empty line repeated the add bar's "Enter for the next".
        assertEquals("Nothing planned yet.", DayListRules.EMPTY)
        assertFalse("Enter" in DayListRules.EMPTY)
        assertFalse("Type" in DayListRules.EMPTY)
    }

    /**
     * Found and fixing week 9, A2 (g07 5): Move down on "Complete feedbacks" said "Moved “Complete feedbacks” down" while
     * the row that moved on the clock was "Call the school", up to 19:45 (the 12:00 window cleaner, already late, runs
     * 19:15–19:45 in the plan). The undo bar now names whose time changed.
     */
    @Test
    fun aReorderSaysWhoseTimeChanged() {
        val busy = listOf(DayBusy(hm(18, 30), hm(19, 15), title = "Swimming lesson"), DayBusy(hm(20), hm(21, 30), title = "Dinner with Grandma Rose"))
        val late = card(task("c", "Pay the window cleaner"), time = "12:00")
        val w = card(task("w", "Complete feedbacks", 30, area = "work"))
        val s = card(task("s", "Call the school about Friday", 15, area = "family"))
        fun v(vararg cards: BoardCard, timesOn: Boolean = true) = DayListRules.view(day(cards.toList(), today = true, busy = busy), hm(19, 10), timesOn)
        val before = v(late, w, s)
        assertEquals(listOf("12:00", "21:30", "22:00"), before.rows.map { it.time })
        val after = v(late, s, w)
        assertEquals(listOf("12:00", "19:45", "21:30"), after.rows.map { it.time })
        assertEquals(
            "“Call the school about Friday” now about 19:45, before “Complete feedbacks”",
            DayListRules.reorderedLine("w", "Complete feedbacks", movedUp = false, before, after),
        )
        // The other way round: Complete feedbacks keeps 21:30 round the dinner, so the call is named again.
        assertEquals(
            "“Call the school about Friday” now about 22:00, after “Complete feedbacks”",
            DayListRules.reorderedLine("w", "Complete feedbacks", movedUp = true, after, before),
        )
        // Another day from 09:00: the moved task's own time changes, and the other row's.
        val a = DayListRules.view(day(listOf(w, s)), 0, true)
        val b = DayListRules.view(day(listOf(s, w)), 0, true)
        assertEquals(
            "Moved “Complete feedbacks” to about 09:15 · “Call the school about Friday” now about 09:00",
            DayListRules.reorderedLine("w", "Complete feedbacks", movedUp = false, a, b),
        )
        // Times off: nothing on the clock to name.
        assertEquals(
            "Moved “Complete feedbacks” down",
            DayListRules.reorderedLine("w", "Complete feedbacks", movedUp = false, v(late, w, s, timesOn = false), v(late, s, w, timesOn = false)),
        )
        // Rows whose times hold (no busy stretch, the swap only trades places): the plain line.
        val free = DayListRules.view(day(listOf(w, s)), 0, true)
        assertEquals("Moved “Complete feedbacks” down", DayListRules.reorderedLine("w", "Complete feedbacks", false, free, free))
    }

    @Test
    fun aTimeAlreadyGoneSaysWhereItRunsNow() {
        // Week 9 A2 (g07 5): at 19:10 the 12:00 window cleaner still reads 12:00 but fills 19:15–19:45 in the plan, which
        // is why the call lands at 19:45 and not Fit times' 19:15. The row now says so.
        val busy = listOf(DayBusy(hm(18, 30), hm(19, 15), title = "Swimming lesson"), DayBusy(hm(20), hm(21, 30), title = "Dinner with Grandma Rose"))
        val late = card(task("c", "Pay the window cleaner"), time = "12:00")
        val w = card(task("w", "Complete feedbacks", 30, area = "work"))
        val s = card(task("s", "Call the school about Friday", 15, area = "family"))
        val v = DayListRules.view(day(listOf(late, s, w), today = true, busy = busy), hm(19, 10), timesOn = true)
        val cleaner = v.rows.first { it.id == "c" }
        assertEquals("12:00", cleaner.time)
        assertTrue(cleaner.timeIsSet)
        assertEquals("Was 12:00 · time passed", cleaner.late)
        assertEquals("about 19:15", cleaner.planTime)
        // Week 10 A4 (g08 4): the row's time column shows where it runs (19:15, quieter, as a projection), so the
        // "Earlier: … · Swimming lesson 18:30–19:15" line over it isn't read as sitting over a midday task.
        assertEquals("19:15", cleaner.slot)
        assertFalse(cleaner.slotIsSet)
        assertTrue(cleaner.spoken.startsWith("Pay the window cleaner, about 19:15, Was 12:00 · time passed"), cleaner.spoken)
        assertEquals(v.rows.filter { it.id != "c" }.map { it.time }, v.rows.filter { it.id != "c" }.map { it.slot })
        assertTrue(v.rows.filter { it.id != "c" }.all { it.slotIsSet == it.timeIsSet })
        assertEquals("about 19:45", v.rows.first { it.id == "s" }.lineTime, "the call follows the cleaner's slot")
        // Only the gone time says it: the others, Times off, another day and a time still to come say nothing.
        assertEquals(listOf(null, null), v.rows.filter { it.id != "c" }.map { it.late })
        assertNull(DayListRules.view(day(listOf(late, s, w), today = true, busy = busy), hm(19, 10), timesOn = false).rows.first { it.id == "c" }.late)
        assertNull(DayListRules.view(day(listOf(late, s, w), busy = busy), 0, timesOn = true).rows.first { it.id == "c" }.late)
        assertNull(DayListRules.view(day(listOf(late, s, w), today = true), hm(11), timesOn = true).rows.first { it.id == "c" }.late)
        // Moving the cleaner below the call moves its slot, and the bar says so.
        val after = DayListRules.view(day(listOf(s, late, w), today = true, busy = busy), hm(19, 10), timesOn = true)
        assertEquals("about 19:30", after.rows.first { it.id == "c" }.planTime)
        assertEquals("Was 12:00 · time passed", after.rows.first { it.id == "c" }.late)
        assertEquals(
            "Moved “Pay the window cleaner” to about 19:30 · “Call the school about Friday” now about 19:15",
            DayListRules.reorderedLine("c", "Pay the window cleaner", movedUp = false, v, after),
        )
    }
}
