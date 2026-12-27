package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Calendar → Week, Option A (approved 2026-11-10): the calm time grid. Invented titles only (rule 13). */
class CalendarWeekTest {
    private val cal = LocalCalendar.UTC
    private val dayMs = CivilDate.DAY_MS
    private val min = 60_000L
    /** Monday 9 November 2026. */
    private val mon = CivilDate.toEpochDay(2026, 11, 9)

    private fun ms(d: Long, minute: Int) = d * dayMs + minute * min
    private fun ev(id: String, title: String, d: Long, from: Int, to: Int, allDay: Boolean = false, provider: String = "google") =
        CalendarEvent(id, title, ms(d, from), ms(d, to), allDay, null, provider, null, null)

    private fun task(id: String, title: String) = Task(id, title, null, Lifecycle.ACTIVE, null, null, null, 0, null, null, 0, null, false)

    private fun board(d: Long, vararg cards: BoardCard): WeekBoard {
        val days = (0 until 7).map { i ->
            val e = mon + i
            BoardDay(e, LocalClock.DAY_SHORT[i], "${9 + i}", e == mon, false, null, null, emptyList(), 0,
                if (e == d) cards.toList() else emptyList(), "", "")
        }
        return WeekBoard(mon, listOf(BoardWeek(mon, "This week", "9–15 Nov", days)))
    }

    @Test
    fun theOpenGridIsMondayToFridayWithTheMonthWeekAndBookedHours() {
        val events = listOf(
            ev("s", "Stand-up", mon, 9 * 60, 9 * 60 + 15),
            ev("c", "Booked call", mon + 1, 11 * 60, 12 * 60),
            ev("m", "Match", mon + 5, 10 * 60 + 40, 12 * 60, provider = "fixtures"),
        )
        val g = CalendarWeekRules.build(mon, 5, events, null, null, ms(mon, 19 * 60 + 20), cal)
        assertEquals("November 2026", g.title)
        assertEquals("Week 46", g.weekLabel)
        assertEquals(listOf("Mon 9", "Tue 10", "Wed 11", "Thu 12", "Fri 13"), g.days.map { "${it.weekday} ${it.number}" })
        // The whole week counts, Saturday's match too: 15 + 60 + 80 minutes = 2 h 35, written as every length (A22).
        assertEquals("2 h 35", g.booked)
        // The match's 1 h 20 is off the five-day grid, so the line says where it is (A10, week 4).
        assertEquals("1 h 20 at the weekend", g.outOfView)
        assertEquals("Booked this week 2 h 35 · 1 h 20 at the weekend", g.bookedLine)
        assertEquals("Week 46 · booked 2 h 35", g.foldedLine)
        assertTrue(g.days[0].isToday)
        assertEquals(19 * 60 + 20, g.days[0].nowMinute)
        assertNull(g.days[1].nowMinute)
    }

    @Test
    fun theBookedLineAddsUpToTheGridItShows() {
        val events = listOf(
            ev("s", "Stand-up", mon, 9 * 60, 10 * 60),
            ev("m", "Match", mon + 5, 10 * 60, 11 * 60),
        )
        // Seven days show the weekend, so nothing is out of view.
        val seven = CalendarWeekRules.build(mon, 7, events, null, null, ms(mon, 0), cal)
        assertEquals("", seven.outOfView)
        assertEquals("Booked this week 2 h", seven.bookedLine)
        // Nothing booked at the weekend: the five-day line is the plain one.
        val weekdays = CalendarWeekRules.build(mon, 5, events.take(1), null, null, ms(mon, 0), cal)
        assertEquals("Booked this week 1 h", weekdays.bookedLine)
        // Folded three days from Wednesday: Monday's hour and Saturday's are on other days.
        val folded = CalendarWeekRules.build(mon + 2, 3, events, null, null, ms(mon, 0), cal)
        assertEquals("2 h on other days", folded.outOfView)
        assertEquals("", CalendarWeekRules.outOfViewLabel(0, true))
    }

    @Test
    fun aShortEventIsOneLineAndBlocksSitOnFortyDpHoursFromEight() {
        val g = CalendarWeekRules.build(mon, 5, listOf(ev("s", "Stand-up", mon, 9 * 60, 9 * 60 + 15), ev("t", "Training", mon, 18 * 60, 19 * 60)), null, null, ms(mon, 0), cal)
        val (stand, training) = g.days[0].blocks
        assertTrue(stand.oneLine(CalendarWeekRules.HOUR_DP))
        assertFalse(training.oneLine(CalendarWeekRules.HOUR_DP))
        assertEquals("09:00–09:15", stand.time)
        assertEquals(40f, stand.topDp(CalendarWeekRules.HOUR_DP))
        assertEquals(18f, stand.heightDp(CalendarWeekRules.HOUR_DP))
        assertEquals(400f, training.topDp(CalendarWeekRules.HOUR_DP))
        assertEquals(38f, training.heightDp(CalendarWeekRules.HOUR_DP))
        assertEquals(520f, CalendarWeekRules.heightDp(CalendarWeekRules.HOUR_DP))
        assertEquals("08:00", CalendarWeekRules.hours.first())
        assertEquals("20:00", CalendarWeekRules.hours.last())
        assertEquals(0f, CalendarWeekRules.CORNER_DP)
    }

    @Test
    fun aTitleWrapsToTheLinesItsBlockHoldsBeforeItIsCut() {
        // Found and fixing week 10, A2 (g09 1): "Gym before …", "Ring the sch…" were cut on one line in an hour's block.
        val g = CalendarWeekRules.build(mon, 5, listOf(
            ev("s", "Stand-up", mon, 9 * 60, 9 * 60 + 15),
            ev("c", "Call with Priya", mon, 11 * 60, 11 * 60 + 45),
            ev("g", "Gym before work", mon, 13 * 60, 14 * 60),
            ev("p", "Quarterly planning with the team", mon, 15 * 60, 16 * 60 + 30),
        ), null, null, ms(mon, 0), cal)
        val (stand, call, gym, planning) = g.days[0].blocks
        val open = CalendarWeekRules.HOUR_DP
        val folded = CalendarWeekRules.FOLDED_HOUR_DP
        val wide = CalendarWeekRules.ONE_LINE_TIME_DP
        val narrow = 96f
        // An hour's block (38 dp open, 36 folded) gives the title two lines; its time stays under one line only.
        assertEquals(2, gym.titleLines(open, narrow))
        assertEquals(2, gym.titleLines(folded, narrow))
        assertTrue(gym.timeFitsUnder(1, open))
        assertFalse(gym.timeFitsUnder(2, open))
        // An hour and a half holds three title lines, with the time under two.
        assertEquals(3, planning.titleLines(open, narrow))
        assertTrue(planning.timeFitsUnder(2, open))
        assertFalse(planning.timeFitsUnder(3, open))
        // 45 min is too short for the title over its time: two title lines and no time beside them, open or folded.
        assertTrue(call.oneLine(folded))
        assertTrue(call.oneLine(open))
        assertEquals(2, call.titleLines(folded, narrow))
        assertEquals(2, call.titleLines(open, wide))
        assertFalse(call.timeBeside(open, wide))
        // A quarter hour is one line, with its time beside the title only where the block is wide enough.
        assertEquals(1, stand.titleLines(open, narrow))
        assertTrue(stand.timeBeside(open, wide))
        assertFalse(stand.timeBeside(open, narrow))
        assertEquals(2, CalendarWeekRules.CHIP_LINES)
    }

    @Test
    fun aPersonalEventInWorkHoursClashesAndTheWorkBandIsDrawnWithoutTheCommute() {
        val work = WorkHours(WorkSchedule.DEFAULT, homeDays = setOf(mon))
        val g = CalendarWeekRules.build(
            mon, 5, listOf(ev("t", "Training", mon, 16 * 60 + 55, 17 * 60 + 55), ev("e", "Dinner", mon, 19 * 60, 20 * 60)),
            null, work, ms(mon, 0), cal,
        )
        val d = g.days[0]
        assertEquals(listOf(true, false), d.blocks.map { it.clash })
        assertEquals("Training, 16:55 to 17:55, clashes with work", d.blocks[0].spoken)
        assertEquals(9 * 60, d.workStartMinute)
        assertEquals(17 * 60 + 30, d.workEndMinute)
        // No commute blocks on the grid: only the two events.
        assertEquals(2, d.blocks.size)
        // A Saturday has no band.
        assertNull(CalendarWeekRules.build(mon + 5, 3, emptyList(), null, work, ms(mon, 0), cal).days[0].workStartMinute)
    }

    @Test
    fun aClashOverIsNoLongerMarkedAsTheAgendaAndTheKeyNamesTheAmber() {
        // Walk-through 2026-11-15, A18 (g4a 11): at 17:15 the Agenda marks only the call still to come, so Week does too.
        val work = WorkHours(WorkSchedule.DEFAULT, homeDays = setOf(mon))
        val events = listOf(
            ev("p", "Planning", mon, 10 * 60, 11 * 60 + 30),
            ev("d", "Dentist", mon, 13 * 60 + 45, 14 * 60 + 15),
            ev("c", "Call", mon, 17 * 60, 17 * 60 + 45),
            ev("t", "Training", mon + 1, 16 * 60 + 55, 17 * 60 + 55),
        )
        val now = ms(mon, 17 * 60 + 15)
        val g = CalendarWeekRules.build(mon, 5, events, null, work, now, cal)
        assertEquals(listOf(false, false, true), g.days[0].blocks.map { it.clash })
        assertEquals(listOf(true), g.days[1].blocks.map { it.clash })
        assertEquals("Clashes with work", g.clashKey)
        // Walk-through 2026-12-06, A10 (g4b 1): the ended planning and Dentist keep a quiet dot, said and in the key.
        assertEquals(listOf(true, true, false), g.days[0].blocks.map { it.wasDuringWork })
        assertEquals(listOf(false), g.days[1].blocks.map { it.wasDuringWork })
        assertEquals("Dentist, 13:45 to 14:15, was during work", g.days[0].blocks[1].spoken)
        assertEquals("Was during work", g.pastClashKey)
        // The same rule as the Agenda's rows: amber while its mark is the live one, the quiet dot once it's the past one.
        g.days[0].blocks.forEach { b ->
            val c = WorkClashRules.clash(b.event, work.blocks(mon, cal), cal)
            val agenda = WorkClashRules.markWhileAhead(c, b.event.endAtMs, now)
            assertEquals(agenda != null && agenda == c?.mark, b.clash, b.title)
            assertEquals(agenda != null && agenda == c?.pastMark, b.wasDuringWork, b.title)
        }
        // Nothing in view clashes (still to come): no amber in the key.
        assertEquals("", CalendarWeekRules.build(mon, 5, events.take(2), null, work, now, cal).clashKey)
        assertEquals("", CalendarWeekRules.build(mon, 5, events, null, null, now, cal).clashKey)
        assertEquals("", CalendarWeekRules.build(mon, 5, events, null, null, now, cal).pastClashKey)
        // Before the planning meeting, nothing is past yet: no quiet key.
        assertEquals("", CalendarWeekRules.build(mon, 5, events, null, work, ms(mon, 9 * 60), cal).pastClashKey)
    }

    @Test
    fun aSchoolDayOffOnAnOfficeDayCarriesTheAmberAndAHomeDayOrPastOneDoesNot() {
        // Walk-through 2026-12-01, A14 (g4a 6): Friday's INSET day sat in a full work day with nothing said.
        val work = WorkHours(WorkSchedule.DEFAULT, homeDays = setOf(mon + 1))
        val events = listOf(
            ev("i0", "Inset day", mon, 0, 24 * 60, allDay = true),
            ev("i1", "INSET day", mon + 1, 0, 24 * 60, allDay = true),
            ev("i4", "Inset day", mon + 4, 0, 24 * 60, allDay = true),
            ev("b4", "Book fair", mon + 4, 0, 24 * 60, allDay = true),
            ev("i5", "School closed", mon + 5, 0, 24 * 60, allDay = true),
        )
        // Tuesday at noon: Monday's is over, Tuesday's is a home day, Saturday has no work.
        val g = CalendarWeekRules.build(mon, 7, events, null, work, ms(mon + 1, 12 * 60), cal)
        assertEquals(listOf(false, false, false, false, true, false, false), g.days.map { d -> d.chips.any { it.clash } })
        val fri = g.days[4].chips.associateBy { it.text }
        assertEquals(true, fri.getValue("Inset day").clash)
        assertEquals(false, fri.getValue("Book fair").clash)
        assertEquals("Inset day, all day, no school while you're at work", fri.getValue("Inset day").spoken)
        assertEquals("Book fair, all day", fri.getValue("Book fair").spoken)
        assertEquals("Clashes with work", g.clashKey)
        assertTrue(SchoolMailRules.isSchoolOff("Staff training day"))
        assertFalse(SchoolMailRules.isSchoolOff("Football training"))
        // No work hours set: nothing to clash with.
        assertEquals("", CalendarWeekRules.build(mon, 7, events, null, null, ms(mon + 1, 12 * 60), cal).clashKey)
    }

    @Test
    fun aJourneyClashIsNamedForTheJourneyNotWork() {
        // Walk-through 2026-11-22, A3 (g4a 3): the 18:30 lesson after work ends at 17:30 clashes with the journey home
        // (the Agenda says "Before you're home"), so the key and the block don't call it a clash with work.
        val work = WorkHours(WorkSchedule.DEFAULT)
        val home = CommuteRules.bands(work, mon, cal).first { !it.toWork }
        assertTrue(home.startMinute >= 17 * 60 + 30)
        val lesson = ev("s", "Swimming lesson", mon, home.startMinute + 10, home.endMinute + 20)
        val now = ms(mon, 17 * 60 + 15)
        val journey = CalendarWeekRules.build(mon, 5, listOf(lesson), null, work, now, cal)
        val b = journey.days[0].blocks.single()
        assertTrue(b.clash)
        assertEquals(ClashWith.HOME, b.clashWith)
        assertTrue(b.spoken.endsWith(", before you're home"), b.spoken)
        assertEquals("Clashes with the commute", journey.clashKey)
        // With a call still to come inside work too, the key names both.
        val both = CalendarWeekRules.build(mon, 5, listOf(lesson, ev("c", "Call", mon, 17 * 60, 17 * 60 + 25)), null, work, now, cal)
        assertEquals(listOf(ClashWith.WORK, ClashWith.HOME), both.days[0].blocks.map { it.clashWith })
        assertEquals("Clashes with work or the commute", both.clashKey)
        // The Agenda's own mark for the lesson is the journey's.
        assertEquals(ClashWith.HOME, WorkClashRules.clash(lesson, work.blocks(mon, cal), cal, commute = CommuteRules.bands(work, mon, cal))?.against)
    }

    @Test
    fun theNowLinePassesBehindWhatIsRunningAndTheDotSaysWhat() {
        // Walk-through 2026-11-15, A18 (g4a 13): the gold line ran through "Call with Sam"'s title. It is drawn under the
        // blocks now, so the dot names what it passes behind.
        val events = listOf(
            ev("p", "Planning", mon, 10 * 60, 11 * 60),
            ev("c", "Call with Sam", mon, 17 * 60, 17 * 60 + 45),
        )
        val walk = task("w", "Walk the dog").copy(scheduledAtMs = ms(mon, 17 * 60 + 10))
        val b = board(mon, BoardCard(walk, walk.title, "17:10", null, false, false))
        val d = CalendarWeekRules.build(mon, 5, events, b, null, ms(mon, 17 * 60 + 15), cal).days[0]
        assertEquals(listOf("Call with Sam", "Walk the dog"), d.nowDuring)
        assertEquals("Now, 17:15, during Call with Sam and Walk the dog", d.nowSpoken)
        // Between things: just the time. An event that ends at now is over.
        val quiet = CalendarWeekRules.build(mon, 5, events, null, null, ms(mon, 11 * 60), cal).days[0]
        assertEquals(emptyList(), quiet.nowDuring)
        assertEquals("Now, 11:00", quiet.nowSpoken)
        // Not today: no line, nothing to say.
        assertNull(CalendarWeekRules.build(mon, 5, events, null, null, ms(mon, 11 * 60), cal).days[1].nowSpoken)
    }

    @Test
    fun overlappingEventsShareTheColumnSideBySide() {
        val g = CalendarWeekRules.build(mon, 5, listOf(ev("a", "A", mon, 10 * 60, 11 * 60), ev("b", "B", mon, 10 * 60 + 30, 11 * 60 + 30)), null, null, ms(mon, 0), cal)
        assertEquals(listOf(0 to 2, 1 to 2), g.days[0].blocks.map { it.column to it.columns })
    }

    @Test
    fun theFoldedStripsLoadBarGrowsWithTheDaysThingsUpToFourteenDp() {
        val events = listOf(
            ev("s", "Stand-up", mon, 9 * 60, 9 * 60 + 15),
            ev("h", "Half term", mon, 0, 24 * 60, allDay = true),
            ev("c", "Booked call", mon + 1, 11 * 60, 12 * 60),
        )
        val t = task("t1", "Cancel a subscription")
        val b = board(mon, BoardCard(t, t.title, null, null, false, false), BoardCard(t.copy(id = "t2"), "Call the garage", null, null, false, false))
        val g = CalendarWeekRules.build(mon, 7, events, b, null, ms(mon, 0), cal)
        assertEquals(listOf(4, 1, 0, 0, 0, 0, 0), g.days.map { it.load })
        assertEquals(listOf(14f, 5f, 0f, 0f, 0f, 0f, 0f), g.days.map { it.loadBarDp })
        assertEquals(10f, CalendarWeekRules.loadBarDp(2))
        assertEquals(0f, CalendarWeekRules.loadBarDp(-1))
    }

    @Test
    fun theStripHoldsAllDayEventsVeryEarlyOnesAndOpenTasks() {
        val events = listOf(
            ev("h", "Half term", mon, 0, 24 * 60, allDay = true),
            ev("f", "Flight", mon, 5 * 60 + 30, 7 * 60),
            ev("y", "Night ferry", mon, 4 * 60, 5 * 60),
        )
        val t = task("t1", "Cancel a subscription")
        val b = board(mon, BoardCard(t, t.title, null, null, false, false), BoardCard(t.copy(id = "t2"), "Call the garage", "14:30", null, false, false))
        val g = CalendarWeekRules.build(mon, 5, events, b, null, ms(mon, 0), cal)
        val d = g.days[0]
        // Nothing timed from 06:00 needs more room, so the grid keeps 08:00 to 21:00 and the early ones are chips.
        assertEquals(8, g.firstHour)
        assertEquals(21, g.endHour)
        assertTrue(d.blocks.isEmpty())
        // The open task with no time is drawn on the grid where the Day list pencils it in (found and fixing week 9, A4).
        assertEquals(listOf("Half term", "04:00 Night ferry", "05:30 Flight", "14:30 Call the garage"), d.chips.map { it.text })
        assertEquals(listOf(WeekChipKind.ALL_DAY, WeekChipKind.OUTSIDE, WeekChipKind.OUTSIDE, WeekChipKind.TASK), d.chips.map { it.kind })
        assertEquals(listOf("Cancel a subscription" to "about 09:00"), d.taskBlocks.map { it.title to it.time })
        assertEquals("Monday 9 November, today, 3 events, 2 tasks", d.spoken)
        val shown = CalendarWeekRules.shownChips(d.chips)
        assertEquals(listOf("Half term", "04:00 Night ferry", "+2 more"), shown.map { it.text })
    }

    @Test
    fun tasksWearTheNeutralInkNeverACalendarsHue() {
        // Found and fixing, week 8, A9 (g4a 4): tasks on the week grid were drawn in the first calendar's teal (often
        // Kids), so a task read as a kids' event. Task chips and "+N more" now carry CalendarTones.TASK, which no
        // calendar is ever given.
        val events = (1..6).map { i -> ev("e$i", "Event $i", mon, 0, 24 * 60, allDay = true, provider = "p$i") }
        val t = task("t1", "Cancel a subscription")
        val g = CalendarWeekRules.build(mon, 5, events, board(mon, BoardCard(t, t.title, "22:30", null, false, false)), null, ms(mon, 0), cal)
        val d = g.days[0]
        val tasks = d.chips.filter { it.kind == WeekChipKind.TASK }
        assertEquals(listOf(CalendarTones.TASK), tasks.map { it.tone })
        assertTrue(d.chips.filter { it.kind != WeekChipKind.TASK }.none { it.tone == CalendarTones.TASK })
        assertFalse(CalendarTones.TASK in CalendarTones.assign(events).values)
        assertFalse(CalendarTones.TASK == CalendarTones.FIXTURE || CalendarTones.TASK in 1..CalendarTones.COUNT)
        assertEquals(CalendarTones.TASK, CalendarWeekRules.shownChips(d.chips).last().tone)
    }

    @Test
    fun theCalendarTabsInfoNamesItsViewsColoursAndWhereToConnect() {
        // Found and fixing, week 8, A9 (g4a 7): the Calendar tab had no ⓘ.
        val all = CalendarTabHelp.LINES.joinToString(" ")
        listOf("Week", "Board", "Agenda", "grey edge", "Amber", "Ask → Settings → Calendars").forEach { assertTrue(it in all, it) }
        assertEquals("Calendar", CalendarTabHelp.TITLE)
    }

    @Test
    fun theCalendarTabsInfoExplainsEveryDotTheKeyCanShow() {
        // Found and fixing, week 9, A2 (g07 4): the ⓘ said the amber dot "clashes with work" while the key said "work or
        // the commute" and a swim after work carried the dot; the grey "Was during work" dot was never explained.
        val dots = CalendarTabHelp.LINES.filter { "dot" in it }
        val amber = dots.single { "Amber" in it }
        listOf("work", "commute", "before you're home", "after you've left").forEach { assertTrue(it in amber, it) }
        val grey = dots.single { "grey dot" in it }
        assertTrue(WorkClash.PAST_WORK.lowercase() in grey.lowercase(), grey)
        // Every key the grid can draw is covered by the amber line's words.
        listOf(CalendarWeekRules.CLASH_KEY, CalendarWeekRules.CLASH_JOURNEY_KEY, CalendarWeekRules.CLASH_BOTH_KEY).forEach { key ->
            key.removePrefix("Clashes with ").split(" or ").map { it.removePrefix("the ") }.forEach { assertTrue(it in amber, "$key → $it") }
        }
    }

    /** Week 9 A12 (g07 11): the ⓘ ran to six lines, five of them two or three lines long; now two short paragraphs. */
    @Test
    fun theCalendarTabsInfoIsTwoShortParagraphs() {
        assertEquals(2, CalendarTabHelp.LINES.size)
        val words = CalendarTabHelp.LINES.sumOf { LifePageRules.words(it) }
        assertTrue(words <= LifePageRules.INFO_MAX_WORDS, "$words words")
        // The views and colours first; the dots, adding and moving, and where to connect after.
        assertTrue(CalendarTabHelp.LINES[0].startsWith("Week is a time grid"))
        listOf("Amber", "grey dot", "empty hours", "drag").forEach { assertTrue(it in CalendarTabHelp.LINES[1], it) }
    }

    /**
     * Found and fixing, week 10, A3 (g09 4): the ⓘ said "An amber dot clashes…" on the Agenda too, where a clash keeps its
     * calendar's dot and only its line is amber. The amber line now says where each view shows it.
     */
    @Test
    fun theCalendarTabsInfoSaysHowEachViewShowsAClash() {
        val amber = CalendarTabHelp.LINES.single { "Amber" in it }
        assertTrue("a dot on Week" in amber, amber)
        assertTrue("words on Agenda" in amber, amber)
        assertFalse("An amber dot clashes" in amber, amber)
    }

    @Test
    fun aTaskWithNoTimeSaysWhereTheDayListPencilsItIn() {
        // Walk-through 2026-12-13, A1 (g4a 3): Thursday's school call sat in the week grid's "all day" strip as if it took
        // the day, while the open Board pencilled it in "about 16:50". The chip now carries the Board's own start.
        val thu = mon + 3
        val t = task("s", "Ring the school")
        val b = board(thu, BoardCard(t, t.title, null, null, false, false))
        // Found and fixing week 9, A4 (g07 1): it still sat in the all-day strip, only worded "about 16:50"; inside the
        // grid's hours it is now drawn on the grid at that time, its time "about 16:50", never in the strip.
        val g = CalendarWeekRules.build(mon, 5, emptyList(), b, null, ms(mon, 12 * 60), cal)
        val about = DayListRules.view(b.day(thu)!!, 12 * 60, timesOn = true).rows.single().lineTime!!
        assertTrue(about.startsWith(DayListRow.ABOUT), about)
        assertTrue(g.days[3].chips.isEmpty(), "${g.days[3].chips}")
        val block = g.days[3].taskBlocks.single()
        assertEquals("Ring the school", block.title)
        assertEquals(about, block.time)
        assertTrue(block.pencilled)
        assertEquals(about.removePrefix(DayListRow.ABOUT), LocalClock.formatMinute(block.startMinute))
        assertEquals("Task Ring the school, pencilled in $about", block.spoken)
        // Pencilled in after the grid's last hour, it stays a chip that says where.
        val tonight = WeekBoard(mon, b.weeks.map { w -> w.copy(days = w.days.map { it.copy(isToday = it.epochDay == thu) }) })
        val late = CalendarWeekRules.build(mon, 5, emptyList(), tonight, null, ms(thu, 21 * 60 + 30), cal).days[3]
        assertTrue(late.taskBlocks.isEmpty(), "${late.taskBlocks}")
        val chip = late.chips.single()
        assertTrue(chip.text.startsWith(DayListRow.ABOUT) && chip.text.endsWith(" Ring the school"), chip.text)
        assertTrue(chip.spoken.startsWith("Task Ring the school, pencilled in about "), chip.spoken)
        // A task with its own time keeps it, never "about".
        val set = board(thu, BoardCard(t, t.title, "22:30", null, false, false))
        assertEquals("22:30 Ring the school", CalendarWeekRules.build(mon, 5, emptyList(), set, null, ms(mon, 12 * 60), cal).days[3].chips.single().text)
    }

    @Test
    fun theGridStretchesToHoldAnEarlyGymAndALateFilmAtTheirTimes() {
        // Walk-through 2026-12-01, A14 (g4a 5): "07:00 Gym before work" sat in Thursday's all-day strip because the grid
        // started at 08:00, while the Agenda, Tomorrow and Bedside all put it at 07:00.
        val thu = mon + 3
        val events = listOf(
            ev("w", "Stand-up", thu, 9 * 60, 9 * 60 + 15),
            ev("x", "Late film", mon + 1, 21 * 60 + 15, 23 * 60),
        )
        val gym = task("g", "Gym before work").copy(scheduledAtMs = ms(thu, 7 * 60), estimateMinutes = 60)
        val b = board(thu, BoardCard(gym, gym.title, "07:00", null, false, false))
        val g = CalendarWeekRules.build(mon, 5, events, b, null, ms(mon + 2, 17 * 60 + 15), cal)
        assertEquals(7, g.firstHour)
        assertEquals(23, g.endHour)
        assertEquals("07:00", g.hourLabels.first())
        assertEquals("22:00", g.hourLabels.last())
        assertEquals("07", g.foldedHourLabels.first())
        assertEquals(16 * 40f, g.heightDp(40f))
        val d = g.days[3]
        assertTrue(d.chips.isEmpty())
        assertEquals(listOf("Gym before work"), d.taskBlocks.map { it.title })
        assertEquals("07:00–08:00", d.taskBlocks.single().time)
        assertEquals(0f, d.taskBlocks.single().topDp(40f))
        assertEquals(38f, d.taskBlocks.single().heightDp(40f))
        // The stand-up at 09:00 is two hours down; every day shares the grid's hours.
        assertEquals(80f, d.blocks.single().topDp(40f))
        assertEquals(80f, d.minuteDp(9 * 60, 40f))
        assertTrue(g.days.all { it.firstHour == 7 && it.endHour == 23 && it.hourCount == 16 })
        // The late film is on Tuesday's grid, not in its strip.
        assertEquals(listOf("Late film"), g.days[1].blocks.map { it.title })
        assertTrue(g.days[1].chips.isEmpty())
        // On Wednesday at 17:15 the grid opens at the gym still to come on Thursday, not two hours before now.
        assertEquals(17 * 60 + 15, g.days[2].nowMinute)
        assertNull(g.openMinute)
        // With nothing ahead earlier than that, it opens two hours before now.
        val later = CalendarWeekRules.build(mon, 5, listOf(ev("w", "Stand-up", mon + 2, 9 * 60, 9 * 60 + 15)), null, null, ms(mon + 2, 17 * 60 + 15), cal)
        assertEquals(15 * 60 + 15, later.openMinute)
        // Not in view: the top.
        assertNull(CalendarWeekRules.build(mon + 7, 5, events, b, null, ms(mon + 2, 17 * 60), cal).openMinute)
    }

    @Test
    fun aTaskWithATimeInsideTheGridSitsOnTheGridNotInTheStrip() {
        // Walk-through 2026-11-15, A18: "12:00 Pay the window cleaner" sat in Thursday's all-day strip while the Agenda
        // listed it at 12:00.
        val thu = mon + 3
        val events = listOf(ev("p", "Planning", thu, 12 * 60 + 15, 13 * 60))
        val noon = task("t1", "Pay the window cleaner").copy(scheduledAtMs = ms(thu, 12 * 60))
        val early = task("t2", "Feed the cat").copy(scheduledAtMs = ms(thu, 7 * 60))
        val long = task("t3", "Sort the loft").copy(scheduledAtMs = ms(thu, 15 * 60), estimateMinutes = 90)
        val loose = task("t4", "Call the garage")
        val b = board(thu, BoardCard(noon, noon.title, "12:00", null, false, false), BoardCard(early, early.title, "07:00", null, false, false),
            BoardCard(long, long.title, "15:00", null, false, false), BoardCard(loose, loose.title, null, null, false, false))
        val d = CalendarWeekRules.build(mon, 5, events, b, null, ms(mon, 0), cal).days[3]
        // The 07:00 task starts the grid at 07:00 and sits on it too (A14, week 6).
        // With no time it sits on the grid where the Day list pencils it in, "about 09:00" (found and fixing week 9, A4,
        // g07 1; before, a chip in the strip: walk-through 2026-12-13, A1).
        assertEquals(listOf("Feed the cat", "Call the garage", "Pay the window cleaner", "Sort the loft"), d.taskBlocks.map { it.title })
        assertEquals(listOf("07:00–07:30", "about 09:00", "12:00–12:30", "15:00–16:30"), d.taskBlocks.map { it.time })
        assertEquals(listOf(false, true, false, false), d.taskBlocks.map { it.pencilled })
        val noonBlock = d.taskBlocks[2]
        assertEquals("t1", noonBlock.taskId)
        assertEquals("Task Pay the window cleaner, 12:00 to 12:30", noonBlock.spoken)
        // It shares the width with the event it overlaps.
        assertEquals(2, noonBlock.columns)
        assertEquals(2, d.blocks.single().columns)
        assertEquals(1, d.taskBlocks[3].columns)
        assertTrue(d.chips.isEmpty(), "${d.chips}")
        assertEquals("Thursday 12 November, 1 event, 4 tasks", d.spoken)
        assertEquals(5, d.load)
        assertEquals(200f, noonBlock.topDp(40f))
    }

    @Test
    fun fiveOrSevenDaysGoAWeekAtATimeAndFoldedThreeDaysAtATime() {
        val wed = mon + 2
        assertEquals(mon, CalendarWeekRules.start(wed, 5))
        assertEquals(mon, CalendarWeekRules.start(wed, 7))
        assertEquals(wed, CalendarWeekRules.start(wed, 3))
        assertEquals(mon + 7, CalendarWeekRules.step(mon, 5, 1))
        assertEquals(wed - 3, CalendarWeekRules.step(wed, 3, -1))
        assertEquals(5, CalendarWeekRules.openDays(null))
        assertEquals(7, CalendarWeekRules.openDays(7))
        assertEquals(5, CalendarWeekRules.openDays(4))
        assertEquals("7 days", CalendarWeekRules.daysLabel(7))
    }

    @Test
    fun weekIsCalendarsFirstView() {
        assertEquals(CalendarMode.WEEK, CalendarMode.of(null))
        assertEquals(CalendarMode.AGENDA, CalendarMode.of("agenda"))
        assertEquals(listOf("Week", "Board", "Agenda"), CalendarMode.entries.map { it.label })
        assertEquals("0 h", CalendarWeekRules.hoursLabel(0))
        assertEquals("12 h", CalendarWeekRules.hoursLabel(720))
        assertEquals("5 h 50", CalendarWeekRules.hoursLabel(348))
        assertEquals("10 min", CalendarWeekRules.hoursLabel(9))
    }

    private fun block(start: Int, end: Int) =
        WeekBlock("e:x", "Gym", "", start, end, 1, ev("x", "Gym", mon, start, end), clash = false)

    @Test
    fun aHeldEventSnapsToQuarterHoursAndWholeDays() {
        val b = block(10 * 60, 11 * 60)
        // 40 dp an hour, 100 dp columns: 25 dp down is 37.5 min, so 45 min (rounded to the quarter); 130 dp across is a day.
        val d = CalendarWeekRules.drop(b, 0, mon, 5, 130f, 25f, 100f, 40f, today = mon)!!
        assertEquals(1, d.days)
        assertEquals(45, d.minutes)
        assertEquals(mon + 1, d.day)
        assertEquals(10 * 60 + 45, d.startMinute)
        assertEquals("Move to Tomorrow · 10:45", d.hint)
        assertEquals(100f to 30f, CalendarWeekRules.dropOffsetDp(d, 100f, 40f))
    }

    @Test
    fun aHeldEventLetGoWhereItWasDoesNothing() {
        val b = block(10 * 60, 11 * 60)
        assertNull(CalendarWeekRules.drop(b, 2, mon, 5, 20f, 4f, 100f, 40f, today = mon))
        assertEquals(0f to 0f, CalendarWeekRules.dropOffsetDp(null, 100f, 40f))
    }

    @Test
    fun aHeldEventStaysOnTheDaysInViewAndOnTheGrid() {
        val b = block(19 * 60, 20 * 60)
        // Far right from Friday (index 4 of 5): stays Friday; far down: no later than 20:45.
        val d = CalendarWeekRules.drop(b, 4, mon, 5, 900f, 400f, 100f, 40f, today = mon)!!
        assertEquals(0, d.days)
        assertEquals(20 * 60 + 45, d.startMinute)
        // Far left from Monday: stays Monday; far up: no earlier than 08:00.
        val up = CalendarWeekRules.drop(block(9 * 60, 10 * 60), 0, mon, 5, -900f, -400f, 100f, 40f, today = mon)!!
        assertEquals(0, up.days)
        assertEquals(8 * 60, up.startMinute)
        assertEquals("Move to Today · 08:00", up.hint)
        // A later day is named.
        val thu = CalendarWeekRules.drop(b, 0, mon, 5, 300f, 0f, 100f, 40f, today = mon)!!
        assertEquals(mon + 3, thu.day)
        assertEquals("Move to " + CivilDate.shortLabel(mon + 3) + " · 19:00", thu.hint)
    }

    @Test
    fun aBlockTooShortForTwoLinesIsOneLineAtItsGridsHourHeight() {
        val g = CalendarWeekRules.build(mon, 5, listOf(
            ev("d", "Dentist", mon, 13 * 60 + 45, 14 * 60 + 15),
            ev("c", "Call", mon, 15 * 60, 15 * 60 + 45),
            ev("p", "Planning", mon, 10 * 60, 11 * 60),
        ), null, null, ms(mon, 0), cal)
        val (planning, dentist, call) = g.days[0].blocks.sortedBy { it.startMinute }
        // 30 min = 18 dp and 45 min = 28 dp: neither holds two lines; an hour (38 dp) does, open and folded.
        assertTrue(dentist.oneLine(CalendarWeekRules.HOUR_DP))
        assertTrue(call.oneLine(CalendarWeekRules.HOUR_DP))
        assertFalse(planning.oneLine(CalendarWeekRules.HOUR_DP))
        assertFalse(planning.oneLine(CalendarWeekRules.FOLDED_HOUR_DP))
        // The folded three days (~100 dp a column) keep the title whole and drop the time; open columns show both.
        assertFalse(CalendarWeekRules.oneLineShowsTime(100f))
        assertTrue(CalendarWeekRules.oneLineShowsTime(150f))
    }

    @Test
    fun hourLabelsSitOnTheirLinesAndFoldedOnesAreHoursOnly() {
        assertEquals("08", CalendarWeekRules.foldedHours.first())
        assertEquals("20", CalendarWeekRules.foldedHours.last())
        assertEquals(CalendarWeekRules.hours.size, CalendarWeekRules.foldedHours.size)
        assertEquals(0f, CalendarWeekRules.hourLabelTopDp(0, 40f))
        assertEquals(73f, CalendarWeekRules.hourLabelTopDp(2, 40f))
        assertEquals("all day", CalendarWeekRules.allDayLabel(folded = false))
        assertEquals("", CalendarWeekRules.allDayLabel(folded = true))
    }
}
