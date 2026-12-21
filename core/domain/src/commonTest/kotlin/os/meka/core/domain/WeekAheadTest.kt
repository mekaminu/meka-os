package os.meka.core.domain

import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The Sunday week ahead (Meka approved 2026-10-10), slice 1: the coming week day by day and the family sync. */
class WeekAheadTest {
    @BeforeTest
    fun household() {
        // Rule 13, release 2: the children and clubs come from About you; these are invented.
        Household.useTyped("Max, U7\nFelix, U10", "OTFC Lindenbrook United, HRFC", "Jordan")
    }

    @AfterTest
    fun noHousehold() { Household.set(HouseholdNames.EMPTY) }

    // Sunday 11 October 2026, British Summer Time (UTC+1).
    private val offset = 3_600_000L
    private val cal = LocalCalendar.fixedOffset(offset)
    private val sun = CivilDate.toEpochDay(2026, 10, 11)
    private val mon = sun + 1
    private fun at(day: Long, h: Int, m: Int = 0) = cal.toEpochMs(day, h * 60 + m)
    private fun window(day: Long) = DayWindow(at(day, 0), at(day + 1, 0), offset)

    private fun ev(id: String, title: String, day: Long, h: Int, provider: String = "google", calendar: String? = "Personal", place: String? = null) =
        CalendarEvent(id, title, at(day, h), at(day, h + 1), false, place, provider, "meka@gmail.com", calendar)

    private fun allDay(id: String, title: String, first: Long, last: Long) =
        CalendarEvent(id, title, first * CivilDate.DAY_MS, (last + 1) * CivilDate.DAY_MS, true, null, "google", "meka@gmail.com", "Personal")

    private fun school(id: String, kind: SchoolKind, title: String, who: String, start: Long, end: Long = start, weekday: Int = 0) =
        SchoolItem(id, kind, title, who, start, end, weekday, null, emptyList(), 0L)

    private fun renewal(id: String, title: String, due: Long, cancelBy: Long? = null, pence: Long? = null) = RenewalItem(
        id, title, ObligationKind.SUBSCRIPTION, null, null, due, cancelBy, 7, pence, null, "Every month", RenewalState.SOON, "", "Renewed", "Cancelled it", false,
    )

    private fun inputs(
        homeDays: Set<Long> = setOf(mon + 2), leaveDays: Set<Long> = setOf(mon + 4),
    ) = WeekAheadInputs(
        events = listOf(
            ev("p", "Parents' evening", mon + 1, 18, calendar = "Family"),
            ev("b", "Barça v Getafe", mon + 5, 17, provider = "fixtures", calendar = null),
            ev("f", "OTFC U10 v Hilltop", mon + 6, 10, place = "Hilltop Town FC, Station Rd"),
            ev("w", "Team lunch", mon, 12),
            allDay("h", "Half term", mon + 3, mon + 4),
        ),
        work = WorkHours(WorkSchedule.DEFAULT, HolidayCalendar.NONE, homeDays = homeDays, leaveDays = leaveDays),
        holidays = HolidayCalendar.NONE,
        school = listOf(
            school("inset", SchoolKind.OFF, "INSET day", "", mon + 3),
            school("pe", SchoolKind.WEEKLY, "PE", "Max", mon - 30, mon + 365, weekday = 2),
        ),
        dateNight = DateNightSetting(weekday = 5, startMin = 19 * 60, anchorDay = mon + 4),
        renewals = listOf(renewal("n", "Netflix", mon + 2, pence = 1099), renewal("g", "Gym", mon + 9, cancelBy = mon + 3)),
        appointments = listOf(AppointmentItem("d", "Dentist", 0, 6, null, mon, 9 * 60 + 30, null, 0L)),
    )

    private fun view(nowMs: Long = at(sun, 18), i: WeekAheadInputs = inputs()) = WeekAheadRules.view(i, nowMs, cal, ::window)

    @Test
    fun familyEventsAndTheSyncTitleFollowAboutYou() {
        // Rule 13 release 2 slice 2: names come from About you (set in @BeforeTest: Jordan, Max and Felix).
        assertTrue(WeekAheadRules.isFamilyEvent(ev("e1", "Jordan's dentist", mon, 10)))
        assertTrue(WeekAheadRules.isFamilyEvent(ev("e2", "Felix party", mon, 10)))
        assertEquals("To sort out with Jordan", WeekAheadRules.syncTitle())
        Household.set(HouseholdNames.EMPTY)
        assertFalse(WeekAheadRules.isFamilyEvent(ev("e3", "Jordan's dentist", mon, 10)))
        assertTrue(WeekAheadRules.isFamilyEvent(ev("e4", "School play", mon, 10)))
        assertEquals("To sort out together", WeekAheadRules.syncTitle())
    }

    @Test
    fun onSundayItIsNextWeekDayByDay() {
        val v = view()
        assertEquals(mon, v.weekStart)
        assertEquals("Next week", v.title)
        assertEquals("Mon 12 – Sun 18 Oct", v.rangeLabel)
        assertEquals(7, v.days.size)
        assertEquals(
            listOf("Office 09:00–17:30", "Office 09:00–17:30", "Work from home 09:00–17:30", "Office 09:00–15:30", "Annual leave", null, null),
            v.days.map { it.dayLine },
        )
        // Monday: the dentist, then lunch, in time order; lunch is inside the office hours and says so, as Today and the
        // Calendar do (walk-through 2026-12-20, A4, g10 2).
        assertEquals(listOf("09:30 Dentist", "12:00 Team lunch · Clashes with work until 17:30"), v.days[0].lines.map { "${it.time} ${it.text}" })
        assertEquals("Team lunch" to "Clashes with work until 17:30", v.days[0].lines[1].let { it.title to it.markLine })
        assertTrue(v.days[0].lines[1].lit)
        // Tuesday: PE (no time) before the evening, which starts before he's home from the office (commute slice 3).
        assertEquals(listOf("Max: PE", "Parents' evening · Before you're home · about 18:50"), v.days[1].lines.map { it.text })
        assertEquals("Parents' evening" to "Before you're home · about 18:50", v.days[1].lines[1].let { it.title to it.markLine })
        assertTrue(v.days[1].lines[1].lit)
        // Wednesday: Netflix with its price under the "Due" mark (walk-through 2026-12-01, A17: "due" once); the spoken
        // line, which has no mark, still says it's due.
        assertEquals("Netflix · £10.99", v.days[2].lines.single().text)
        assertEquals("Netflix due · £10.99", v.days[2].lines.single().spoken)
        // Thursday: half term (all day, until Friday) first, then the INSET day lit (an office day), Gym's cancel-by lit.
        val thu = v.days[3].lines
        assertEquals("Half term · until Fri 16 Oct", thu[0].text)
        assertEquals("All day", thu[0].time)
        assertTrue(thu.first { it.kind == WeekAheadKind.SCHOOL }.lit)
        assertTrue(thu.first { it.kind == WeekAheadKind.DUE }.lit)
        // The all-day event isn't repeated on Friday; date night is there.
        assertEquals(listOf("19:00 Date night"), v.days[4].lines.map { "${it.time} ${it.text}" })
        // Barça and the boys' club both count as fixtures; the ground is shortened.
        assertEquals(WeekAheadKind.FIXTURE, v.days[5].lines.single().kind)
        assertEquals(WeekAheadKind.FIXTURE, v.days[6].lines.single().kind)
        assertEquals(
            "3 office days · 1 from home · 2 matches · Max and Felix off Thu · date night Fri · 4 events · 2 due",
            v.summary,
        )
    }

    @Test
    fun theFamilySyncListsWhatNeedsThemBoth() {
        val v = view()
        assertEquals(
            listOf(
                "Tue 13 Oct 18:00 · Parents' evening — who's going?",
                "Thu 15 Oct · Max and Felix are off and you're in the office — who's covering?",
                "Fri 16 Oct · Date night — sitter and plans sorted?",
                "Sun 18 Oct 10:00 · OTFC U10 v Hilltop — who's taking them?",
            ),
            v.sync,
        )
        // Walk-through 2026-12-01, A17: in the week's order, and every line asks something (not the diary again).
        assertTrue(v.sync.all { it.endsWith("?") })
        // Working from home on the INSET day: nobody needs to cover, and it isn't lit.
        val home = view(i = inputs(homeDays = setOf(mon + 3)))
        assertTrue(home.sync.none { it.contains("who's covering") })
        assertTrue(home.days[3].lines.first { it.kind == WeekAheadKind.SCHOOL }.lit.not())
        assertTrue(home.spoken.startsWith("Your week ahead. "))
        assertTrue(home.spoken.contains("To sort out with Jordan: "))
    }

    @Test
    fun midweekItIsTheRestOfThisWeek() {
        val wed = mon + 2
        val v = view(nowMs = at(wed, 9))
        assertEquals(mon, v.weekStart)
        assertEquals("This week", v.title)
        assertEquals((wed..mon + 6).toList(), v.days.map { it.epochDay })
        // No heads-up and no Today line outside Sunday.
        assertTrue(WeekAheadRules.notices(v, at(wed, 18), cal).isEmpty())
        assertNull(WeekAheadRules.todayLine(v, at(wed, 19), cal))
        // An empty week says so.
        val empty = WeekAheadInputs(emptyList(), WorkHours(WorkSchedule.DEFAULT.copy(enabled = false)), HolidayCalendar.NONE)
        assertEquals(WeekAheadRules.QUIET, WeekAheadRules.view(empty, at(sun, 18), cal, ::window).summary)
        val workOnly = WeekAheadInputs(emptyList(), WorkHours(WorkSchedule.DEFAULT), HolidayCalendar.NONE)
        assertEquals("5 office days · otherwise quiet", WeekAheadRules.view(workOnly, at(sun, 18), cal, ::window).summary)
    }

    @Test
    fun sundayEveningsHeadsUpAndTodayLine() {
        val v = view(nowMs = at(sun, 9))
        val n = WeekAheadRules.notices(v, at(sun, 9), cal).single()
        assertEquals(NoticeSource.WEEK_AHEAD, n.source)
        assertEquals(NoticeTarget.WEEK_AHEAD, n.target)
        assertEquals(at(sun, 18, 5), n.atMs) // after the 18:00 evening digest
        assertEquals(at(mon, 12), n.expiresAtMs)
        assertEquals("Your week ahead", n.title)
        assertTrue(n.text.endsWith("4 things to sort out with Jordan."))
        // Today's header carries it from 18:00 until midnight.
        assertNull(WeekAheadRules.todayLine(v, at(sun, 17, 59), cal))
        assertEquals("Your week ahead · ${v.summary}", WeekAheadRules.todayLine(v, at(sun, 18), cal)!!.text)
        // A bank holiday says so instead of the hours.
        val hol = HolidayCalendar(mapOf(mon to "Bank holiday"))
        assertEquals("Bank holiday · no work", WeekAheadRules.dayLine(WorkHours(WorkSchedule.DEFAULT, hol), hol, mon))
    }

    @Test
    fun theTimeSettingMovesTheHeadsUpAndOffStopsIt() {
        val v = view(nowMs = at(sun, 9))
        // The default heads-up carries Listen.
        assertEquals(listOf(NoticeAction.LISTEN), WeekAheadRules.notices(v, at(sun, 9), cal).single().actions)
        // 19:00: no digest then, so it comes on the hour; Today's line from 19:00.
        val seven = WeekAheadSetting(true, 19 * 60)
        assertEquals(at(sun, 19), WeekAheadRules.notices(v, at(sun, 9), cal, seven).single().atMs)
        assertNull(WeekAheadRules.todayLine(v, at(sun, 18, 30), cal, seven))
        assertEquals("Your week ahead · ${v.summary}", WeekAheadRules.todayLine(v, at(sun, 19), cal, seven)!!.text)
        // A time that is a digest's waits five minutes; with digests moved, 18:00 comes on the hour.
        assertEquals(18 * 60 + 5, WeekAheadRules.headsUpMinute(18 * 60, NotificationSettings.DEFAULT_DIGESTS))
        assertEquals(at(sun, 18), WeekAheadRules.notices(v, at(sun, 9), cal, WeekAheadSetting.DEFAULT, listOf(12 * 60)).single().atMs)
        // Off: no heads-up, no Today line; the week itself is unchanged.
        val off = WeekAheadSetting(false, 18 * 60)
        assertTrue(WeekAheadRules.notices(v, at(sun, 9), cal, off).isEmpty())
        assertNull(WeekAheadRules.todayLine(v, at(sun, 20), cal, off))
        // Reading what's stored: a bad minute falls back to 18:00; the view offers the choices plus an odd stored time.
        assertEquals(WeekAheadSetting.DEFAULT, WeekAheadRules.read(null))
        assertEquals(WeekAheadSetting(false, 18 * 60), WeekAheadRules.read(mapOf(WeekAheadFields.ON to os.meka.core.sync.FieldValue.Bool(false), WeekAheadFields.MINUTE to os.meka.core.sync.FieldValue.Int64(18L * 60 + 7))))
        assertTrue(WeekAheadRules.validMinute(17 * 60 + 45))
        assertTrue(!WeekAheadRules.validMinute(23 * 60))
        val sv = WeekAheadRules.settingView(WeekAheadSetting(true, 18 * 60 + 30))
        assertEquals("18:30", sv.timeLabel)
        assertEquals("On · Sundays at 18:30 · Listen reads it out", sv.summary)
        assertEquals(listOf(16 * 60, 17 * 60, 18 * 60, 18 * 60 + 30, 19 * 60, 20 * 60), sv.choices)
        assertEquals("Off · no Sunday heads-up · the week ahead is still here", WeekAheadRules.summary(off))
    }

    /** Walk-through 2026-11-22, A17 (g3b 10): a sync line's day and time go over what it is, inside its card. */
    @Test
    fun syncLinesSplitIntoTheirDayAndWhatItIs() {
        assertEquals(WeekSyncLine("Wed 21 Oct 18:30", "Swimming lesson"), WeekAheadRules.syncParts("Wed 21 Oct 18:30 · Swimming lesson"))
        assertEquals(
            WeekSyncLine("Fri 23 Oct", "Alex is off and you're in the office · who's covering?"),
            WeekAheadRules.syncParts("Fri 23 Oct · Alex is off and you're in the office · who's covering?"),
        )
        assertEquals(WeekSyncLine(null, "Date night"), WeekAheadRules.syncParts("Date night"))
    }

    /** Walk-through 2026-12-13 A12 (g5b 7): an empty week was five identical "Nothing in the diary" cards. */
    @Test
    fun daysInARowWithNothingOnAreOneCard() {
        val first = CivilDate.toEpochDay(2026, 10, 28)
        fun day(i: Int, dayLine: String? = null, weather: String? = null, protectedLine: String? = null) =
            WeekAheadDay(first + i, CivilDate.shortLabel(first + i), dayLine, weather, emptyList(), 0, "", protectedLine)
        val empty = WeekAheadRules.shownDays((0..4).map { day(it) })
        assertEquals(listOf("Wed 28 Oct – Sun 1 Nov"), empty.map { it.label })
        assertEquals(first, empty.single().epochDay)
        assertTrue(WeekAheadRules.nothingOn(empty.single()))
        // A working day, a day's own weather and a change in what's protected each keep their card; order is kept.
        val mixed = WeekAheadRules.shownDays(listOf(
            day(0, dayLine = "Office 09:00–17:30"), day(1), day(2), day(3, weather = "Rain 12°"), day(4, protectedLine = "Protected all day"),
        ))
        assertEquals(listOf("Wed 28 Oct", "Thu 29 – Fri 30 Oct", "Sat 31 Oct", "Sun 1 Nov"), mixed.map { it.label })
        assertEquals(emptyList(), WeekAheadRules.shownDays(emptyList()))
    }

    /**
     * Walk-through 2026-12-20, A4 (g10 2): on an office day the 13:45 Dentist and the 17:00 call with Priya sat inside
     * "Office 09:00–17:30" with no mark, while Today and the Calendar marked both. Each now says why, as they do.
     */
    @Test
    fun eventsInsideOfficeHoursSayTheyClash() {
        fun timed(id: String, title: String, h: Int, m: Int, mins: Int) =
            CalendarEvent(id, title, at(mon, h, m), at(mon, h, m) + mins * 60_000L, false, null, "google", "meka@gmail.com", "Personal")
        val i = inputs().copy(events = listOf(timed("d", "Dentist", 13, 45, 30), timed("c", "Call with Priya", 17, 0, 45)), appointments = emptyList())
        val mon0 = view(i = i).days[0]
        assertEquals("Office 09:00–17:30", mon0.dayLine)
        val (dentist, call) = mon0.lines
        assertEquals("Dentist" to "Clashes with work until 17:30", dentist.title to dentist.markLine)
        assertEquals("Call with Priya", call.title)
        assertTrue(call.markLine!!.startsWith("Clashes with work and the commute"), call.markLine)
        assertTrue(dentist.lit && call.lit)
        assertTrue("Clashes with work" in dentist.spoken)
        // A weekend event isn't during work and stays plain.
        val sat = inputs().copy(events = listOf(ev("s", "Swim", mon + 5, 10)), appointments = emptyList())
        assertEquals(null, view(i = sat).days[5].lines.single().markLine)
    }
}
