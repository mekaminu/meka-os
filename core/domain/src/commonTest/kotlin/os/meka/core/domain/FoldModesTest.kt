package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FoldModesTest {
    private val cal = LocalCalendar.UTC
    private val dayMs = CivilDate.DAY_MS
    private val hourMs = 3_600_000L
    private val minMs = 60_000L

    /** Wednesday 7 October 2026. */
    private val wed = CivilDate.toEpochDay(2026, 10, 7)
    private fun at(day: Long, h: Int, m: Int = 0) = day * dayMs + h * hourMs + m * minMs

    private val emptyToday = Today(emptyList(), null, emptyList(), emptyList())
    private val brief = MorningBriefView.EMPTY.copy(
        daySummary = "2 events · 4 tasks · first at 09:30", workLine = "Work 09:00–17:30", dateLabel = "Wed 7 Oct",
    )
    private val shutdown = ShutdownView.EMPTY.copy(
        tomorrow = TomorrowPreview(
            "Tomorrow · Thu 8 Oct", "Work 09:00–17:30", emptyList(), 3, 2, "3 events · 2 tasks · first at 09:00",
            glance = "Tomorrow: first thing 09:00 Standup · 3 events · 2 tasks",
        ),
    )

    private fun bedside(
        now: Long, alarm: Long? = null, today: Today = emptyToday, b: MorningBriefView = brief, s: ShutdownView = shutdown,
        quiet: QuietHours = QuietHours.DEFAULT,
    ) = FoldModeRules.bedside(now, cal, alarm, quiet, today, b, s)

    private fun task(id: String, title: String) =
        Task(id, title, null, Lifecycle.ACTIVE, null, null, null, 0, null, null, 0, null, false)

    @Test
    fun halfFoldedOnATableIsTheBedsideClockWhateverTheWidth() {
        assertEquals(FoldMode.BEDSIDE, FoldModeRules.mode(820f, FoldPosture.TABLETOP))
        assertEquals(FoldMode.BEDSIDE, FoldModeRules.mode(400f, FoldPosture.TABLETOP))
        assertEquals(FoldMode.UNFOLDED, FoldModeRules.mode(820f, FoldPosture.FLAT))
        assertEquals(FoldMode.UNFOLDED, FoldModeRules.mode(700f, FoldPosture.BOOK))
        assertEquals(FoldMode.UNFOLDED, FoldModeRules.mode(600f, FoldPosture.FLAT))
        assertEquals(FoldMode.COVER, FoldModeRules.mode(599f, FoldPosture.FLAT))
    }

    @Test
    fun theScreenStaysOnOnlyAtTheBedsideWhileCharging() {
        assertTrue(FoldModeRules.keepScreenOn(FoldMode.BEDSIDE, charging = true))
        assertFalse(FoldModeRules.keepScreenOn(FoldMode.BEDSIDE, charging = false))
        assertFalse(FoldModeRules.keepScreenOn(FoldMode.UNFOLDED, charging = true))
        assertFalse(FoldModeRules.keepScreenOn(FoldMode.COVER, charging = true))
    }

    @Test
    fun theClockNamesTheSoonerOfThePhonesAlarmAndTheWakeAlarm() {
        val now = at(wed, 20, 30)
        // Walk-through week 8 A1 (g6 5): Shut down's 06:00 for the gym comes before the phone's daily 06:30.
        assertEquals(at(wed + 1, 6, 0), FoldModeRules.soonestAlarm(now, at(wed + 1, 6, 30), at(wed + 1, 6, 0)))
        assertEquals(at(wed + 1, 6, 30), FoldModeRules.soonestAlarm(now, at(wed + 1, 6, 30), at(wed + 1, 7, 0)))
        assertEquals(at(wed + 1, 6, 0), FoldModeRules.soonestAlarm(now, null, at(wed + 1, 6, 0)))
        assertEquals(at(wed + 1, 6, 30), FoldModeRules.soonestAlarm(now, at(wed + 1, 6, 30), null))
        // One already gone (ringing now) doesn't hide the next.
        assertEquals(at(wed + 1, 6, 30), FoldModeRules.soonestAlarm(now, at(wed + 1, 6, 30), now - minMs))
        assertEquals(null, FoldModeRules.soonestAlarm(now, null, null))
    }

    private fun wake(atMs: Long, line: String = "Gym before work at 07:00", kind: AlarmKind = AlarmKind.WAKE, snoozed: Boolean = false) =
        AlarmRing("alarm-wake", atMs, "06:00", "Wake up", line, snoozed, null, kind)

    @Test
    fun theClockSaysWhyTheWakeAlarmIsNotThePhonesOwn() {
        val now = at(wed, 20, 30)
        val six = at(wed + 1, 6, 0)
        // Walk-through week 10 A3 (g12 3): 06:30 by day, 06:00 by evening, and nothing said it moved.
        assertEquals("Earlier than your 06:30 · for Gym before work at 07:00", FoldModeRules.alarmWhy(now, at(wed + 1, 6, 30), wake(six), cal))
        assertEquals("Earlier than your 06:30", FoldModeRules.alarmWhy(now, at(wed + 1, 6, 30), wake(six, AlarmRules.GOOD_MORNING), cal))
        // On a phone the platform's next alarm is Navilife's own once set: the reason alone.
        assertEquals("Wake alarm for Gym before work at 07:00", FoldModeRules.alarmWhy(now, six, wake(six), cal))
        assertEquals("Wake alarm for Gym before work at 07:00", FoldModeRules.alarmWhy(now, null, wake(six), cal))
        assertEquals(FoldModeRules.OWN_WAKE, FoldModeRules.alarmWhy(now, null, wake(six, ""), cal))
        // The phone's own comes first, or rings a day later: no "earlier than".
        assertEquals(null, FoldModeRules.alarmWhy(now, at(wed + 1, 5, 30), wake(six), cal))
        assertEquals("Wake alarm for Gym before work at 07:00", FoldModeRules.alarmWhy(now, at(wed + 2, 6, 30), wake(six), cal))
        // A quick alarm, a timer, a snoozed or a gone wake alarm says nothing.
        assertEquals(null, FoldModeRules.alarmWhy(now, at(wed + 1, 6, 30), wake(six, kind = AlarmKind.ALARM), cal))
        assertEquals(null, FoldModeRules.alarmWhy(now, at(wed + 1, 6, 30), wake(six, snoozed = true), cal))
        assertEquals(null, FoldModeRules.alarmWhy(now, at(wed + 1, 6, 30), wake(now - minMs), cal))
        assertEquals(null, FoldModeRules.alarmWhy(now, at(wed + 1, 6, 30), null, cal))
    }

    @Test
    fun theAlarmLineSaysWhenAndHowLongUntil() {
        val now = at(wed, 22, 42)
        assertEquals("Alarm 06:30 · in 7 h 48", FoldModeRules.alarmLine(now, at(wed + 1, 6, 30), cal))
        assertEquals("Alarm 06:42 · in 8 h", FoldModeRules.alarmLine(now, at(wed + 1, 6, 42), cal))
        assertEquals("Alarm 23:00 · in 18 min", FoldModeRules.alarmLine(now, at(wed, 23, 0), cal))
        // 30 seconds away rounds up rather than saying "in 0 min".
        assertEquals("Alarm 22:42 · in 1 min", FoldModeRules.alarmLine(now, now + 30_000, cal))
        // More than a day off: the weekday instead.
        assertEquals("Alarm Fri 07:00", FoldModeRules.alarmLine(now, at(wed + 2, 7, 0), cal))
        // None, or one that has already gone off.
        assertEquals(FoldModeRules.NO_ALARM, FoldModeRules.alarmLine(now, null, cal))
        assertEquals(FoldModeRules.NO_ALARM, FoldModeRules.alarmLine(now, now - minMs, cal))
        assertEquals(FoldModeRules.NO_ALARM, FoldModeRules.alarmLine(now, now, cal))
    }

    @Test
    fun theClockFollowsTheLocalTimeAndDate() {
        val v = bedside(at(wed, 22, 42), alarm = at(wed + 1, 6, 30))
        assertEquals("22:42", v.time)
        assertEquals("Wednesday 7 October", v.dateLabel)
        assertTrue(v.alarmSet)
        assertEquals("Alarm 06:30 · in 7 h 48", v.alarmLine)
        // An hour ahead of UTC, the same instant is 23:42.
        val bst = FoldModeRules.bedside(at(wed, 22, 42), LocalCalendar.fixedOffset(hourMs), null, QuietHours.DEFAULT, emptyToday, brief, shutdown)
        assertEquals("23:42", bst.time)
        assertFalse(bst.alarmSet)
        assertEquals(FoldModeRules.NO_ALARM, bst.alarmLine)
    }

    @Test
    fun itDimsInQuietHours() {
        assertTrue(bedside(at(wed, 22, 30)).dim)
        assertTrue(bedside(at(wed, 3, 0)).dim)
        assertFalse(bedside(at(wed, 7, 0)).dim)
        assertFalse(bedside(at(wed, 14, 0)).dim)
        assertFalse(bedside(at(wed, 23, 0), quiet = QuietHours(false, 22 * 60, 7 * 60)).dim)
    }

    @Test
    fun theMorningShowsTheBriefUntilItIsRead() {
        val v = bedside(at(wed, 7, 10), b = brief.copy(offered = true, waitingLine = "Waiting on 3 things · 1 to chase today"))
        assertEquals(BedsideSection.MORNING, v.section)
        assertEquals("Morning brief", v.heading)
        assertEquals(listOf("2 events · 4 tasks · first at 09:30", "Work 09:00–17:30", "Waiting on 3 things · 1 to chase today"), v.lines)
        assertEquals(BedsideOpens.BRIEF, v.opens)
        // At most three lines.
        val full = bedside(at(wed, 7, 10), b = brief.copy(offered = true, waitingLine = "Waiting on 3 things", fastingLine = "Fasting since 20:05"))
        assertEquals(FoldModeRules.MAX_LINES, full.lines.size)
    }

    @Test
    fun theEveningShowsTomorrowAtAGlance() {
        val v = bedside(at(wed, 21, 0), s = shutdown.copy(evening = true))
        assertEquals(BedsideSection.EVENING, v.section)
        assertEquals("Tomorrow · Thu 8 Oct", v.heading)
        assertEquals(listOf("First thing 09:00 Standup · 3 events · 2 tasks", "Work 09:00–17:30"), v.lines)
        assertEquals(BedsideOpens.SHUTDOWN, v.opens)
        // Nothing planned yet reads as a sentence too.
        val empty = bedside(at(wed, 21, 0), s = shutdown.copy(evening = true, tomorrow = shutdown.tomorrow.copy(glance = ShutdownRules.GLANCE_EMPTY, workLine = null)))
        assertEquals(listOf("Nothing planned yet"), empty.lines)
    }

    @Test
    fun theClockSaysTheWeatherForTheDayItShows() {
        // Weather slice 2: the morning reads today's, the evening tomorrow's, each after the day's first line.
        val morning = bedside(at(wed, 7, 10), b = brief.copy(offered = true, weatherLine = "9–15°, light rain from 15:00 — take a coat",
            waitingLine = "Waiting on 3 things"))
        assertEquals(listOf("2 events · 4 tasks · first at 09:30", "9–15°, light rain from 15:00 — take a coat", "Work 09:00–17:30"), morning.lines)
        val evening = bedside(at(wed, 21, 0), s = shutdown.copy(evening = true, tomorrow = shutdown.tomorrow.copy(weatherLine = "7–13°, cloudy")))
        assertEquals(listOf("First thing 09:00 Standup · 3 events · 2 tasks", "7–13°, cloudy", "Work 09:00–17:30"), evening.lines)
        val early = bedside(at(wed, 5, 0), b = brief.copy(startMinute = 7 * 60, weatherLine = "9–15°, cloudy"))
        assertEquals(listOf("2 events · 4 tasks · first at 09:30", "9–15°, cloudy", "Work 09:00–17:30"), early.lines)
    }

    @Test
    fun tomorrowsWorkLineWithItsCommuteIsOnePhraseSoAWrapNeverDropsADot() {
        // Found and fixing week 9, A13 (g11 10): on the screen saver's cover the dotted line wrapped at a dot and dropped
        // it, leaving "home about 16:50" starting a line; the bedside says it as one phrase, so a comma ends the line.
        val office = shutdown.copy(evening = true, tomorrow = shutdown.tomorrow.copy(workLine = "Work 09:00–15:30 · leave 07:40 · home about 16:50"))
        val v = bedside(at(wed, 23, 30), s = office)
        assertEquals("Work 09:00–15:30, leave 07:40, home about 16:50", v.lines.last())
        assertTrue(v.lines.none { "home about" in it && " · " in it })
        // The brief's line too, when it carries the commute; a line without one keeps its words.
        val early = bedside(at(wed, 5, 0), b = brief.copy(startMinute = 7 * 60, workLine = "Work 09:00–17:30 · leave 07:40 · home about 18:50"))
        assertEquals("Work 09:00–17:30, leave 07:40, home about 18:50", early.lines.last())
        val leave = shutdown.copy(evening = true, tomorrow = shutdown.tomorrow.copy(workLine = "Annual leave · no work · back Mon 2 Nov"))
        assertEquals("Annual leave · no work · back Mon 2 Nov", bedside(at(wed, 21, 0), s = leave).lines.last())
    }

    @Test
    fun afterMidnightItShowsWhatTodayHolds() {
        // 02:00: the evening flag belongs to yesterday's view; today's brief hasn't started.
        val v = bedside(at(wed, 2, 0), b = brief.copy(startMinute = 7 * 60))
        assertEquals(BedsideSection.EARLY, v.section)
        assertEquals("Today · Wed 7 Oct", v.heading)
        assertEquals(listOf("2 events · 4 tasks · first at 09:30", "Work 09:00–17:30"), v.lines)
        assertNull(v.opens)
    }

    @Test
    fun theDayShowsWhatIsNext() {
        val event = CalendarEvent("e1", "Call with Tunde", at(wed, 14, 0), at(wed, 14, 30), false, null, "google", null, null)
        val today = emptyToday.copy(
            upNext = task("t1", "Send the invoice"),
            timeline = DayTimeline.EMPTY.copy(nextEvent = UpNextEvent(event, "Call with Tunde in 25 min", 25, "14:00–14:30")),
        )
        val v = bedside(at(wed, 13, 35), today = today)
        assertEquals(BedsideSection.DAY, v.section)
        assertEquals("Up next", v.heading)
        assertEquals(listOf("Call with Tunde in 25 min", "Next: Send the invoice"), v.lines)
        assertNull(v.opens)
        // Nothing left: says so rather than an empty half. A day with nothing at all says "Nothing planned today"
        // (walk-through week 9 A2, g11 13); "else" only once something was on today.
        assertEquals(listOf(FoldModeRules.NOTHING_TODAY), bedside(at(wed, 13, 35)).lines)
        assertEquals("Nothing planned today", FoldModeRules.NOTHING_TODAY)
        val doneOne = emptyToday.copy(doneToday = listOf(task("t2", "Book the MOT")))
        assertEquals(listOf(FoldModeRules.NOTHING_NEXT), bedside(at(wed, 13, 35), today = doneOne).lines)
        val endedEvent = emptyToday.copy(events = listOf(CalendarEvent("e2", "Stand-up", at(wed, 9, 0), at(wed, 9, 15), false, null, "google", null, null)))
        assertEquals(listOf(FoldModeRules.NOTHING_NEXT), bedside(at(wed, 13, 35), today = endedEvent).lines)
        // The now line alone (an empty day's timeline still draws it) is not something on today.
        val nowOnly = emptyToday.copy(timeline = DayTimeline.EMPTY.copy(rows = listOf(TimelineRow("now", TimelineKind.NOW, "13:35", "Now", null, null, null, false, at(wed, 13, 35)))))
        assertEquals(listOf(FoldModeRules.NOTHING_TODAY), bedside(at(wed, 13, 35), today = nowOnly).lines)
    }

    @Test
    fun theBriefWinsOverAnEveningFlagAndTheEveningOverEarly() {
        assertEquals(BedsideSection.MORNING, bedside(at(wed, 7, 30), b = brief.copy(offered = true), s = shutdown.copy(evening = true)).section)
        assertEquals(BedsideSection.EVENING, bedside(at(wed, 23, 30), b = brief.copy(startMinute = 7 * 60), s = shutdown.copy(evening = true)).section)
    }

    @Test
    fun durationsReadNaturally() {
        assertEquals("45 min", FoldModeRules.inWords(45))
        assertEquals("1 h", FoldModeRules.inWords(60))
        assertEquals("7 h 48", FoldModeRules.inWords(468))
    }

    @Test
    fun theBedsideRingIsLargerThanTodaysAndOnlyWhereItFitsBesideTheTime() {
        // The open Fold half folded (~840 × 350 dp a half): four fifths of the half's height.
        assertEquals(280f * 0.8f, FoldModeRules.bedsideRingDp(280f, 840f))
        // Never larger than 260 dp, never smaller than 150 dp.
        assertEquals(FoldModeRules.BEDSIDE_RING_MAX_DP, FoldModeRules.bedsideRingDp(400f, 840f))
        assertEquals(null, FoldModeRules.bedsideRingDp(150f, 840f))
        // Too narrow to sit beside the 96 sp digits: the clock alone.
        assertEquals(null, FoldModeRules.bedsideRingDp(350f, 400f))
        // Larger than Today's (196 dp) wherever the half allows it.
        assertTrue((FoldModeRules.bedsideRingDp(350f, 840f) ?: 0f) > 196f)
    }

    /** Week 10 A7 (g11 4): the work day's phrase wraps only at its commas; other bedside lines as before. */
    @Test
    fun bedsideWorkPhraseWrapsOnlyAtCommas() {
        val nb = LifeTileRules.GLUE[0]
        val line = "Work 07:30–16:00, leave 06:40, home about 16:50"
        assertTrue(CommuteRules.isDayPhrase(line))
        val kept = FoldModeRules.bedsideLineKept(line)
        assertEquals("Work${nb}07:30–16:00, leave${nb}06:40, home${nb}about${nb}16:50", kept)
        assertEquals(line, DateGlue.plain(kept))
        // Not a work phrase: laid as before.
        val glance = "First thing 07:00 Gym before work · 1 event · 2 tasks"
        assertTrue(!CommuteRules.isDayPhrase(glance))
        assertEquals(LoneWordGlue.kept(glance), FoldModeRules.bedsideLineKept(glance))
        assertTrue(!CommuteRules.isDayPhrase("Work 09:00–17:30"))
    }
}
