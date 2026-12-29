package os.meka.core.domain

import os.meka.core.testing.SyncWorld
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FastingScreenTest {
    private val world = SyncWorld()
    private val dayMs = CivilDate.DAY_MS
    private val hourMs = 3_600_000L
    private var n = 0
    private val d = world.device("android")
    private val f = Fasting(d.replica, { "F${n++}" }, { world.clock.nowMs })

    init {
        // Start every test on a Monday at 20:00 UTC.
        val today = world.clock.nowMs.floorDiv(dayMs)
        val toMonday = (8 - CivilDate.isoDayOfWeek(today)) % 7
        world.clock.nowMs = (today + toMonday) * dayMs + 20 * hourMs
    }

    private fun mins(m: Int) = world.clock.advance(m * 60_000L)
    private fun hours(h: Int) = world.clock.advance(h * hourMs)
    private fun near(want: Float, got: Float) = assertTrue(kotlin.math.abs(want - got) < 0.001f, "$want vs $got")
    private fun screen() = FastingScreenRules.screen(f.view(), world.clock.nowMs)

    @Test
    fun aFastStartedAndEndedAtOnceIsNeverCounted() {
        // The quality gate's "Last fast 0 m · average 0 m · longest 0 m": Start then End straight after.
        f.start(); f.end()
        hours(1)
        f.start(); mins(9); f.end()
        val v = f.view()
        assertNull(v.last)
        assertNull(v.weekLine)
        assertNull(v.history.totalsLine)
        assertTrue(v.history.fasts.isEmpty())
        assertTrue(v.week.all { it.hours == 0.0 })
        assertTrue(f.ended().isEmpty())
        // A real fast after them is counted as usual, and nothing says 0 m.
        hours(1)
        f.start(); hours(16); f.end()
        val after = f.view()
        assertEquals("Last fast 16 h · goal reached", assertNotNull(after.last).line)
        assertEquals("1 fast this week · average 16 h · 1 reached the goal", after.weekLine)
        assertEquals(1, after.history.fasts.size)
        assertFalse(listOfNotNull(after.last?.line, after.weekLine, after.history.totalsLine).any { Regex("(^| )0 min") in it })
    }

    @Test
    fun notFastingTheRingShowsThePlanAndWhenTheNextFastBegins() {
        val s = screen()
        assertEquals("16:8", s.planChip)
        assertEquals("Not fasting", s.topLine)
        assertEquals("16 h", s.bigTime)
        assertEquals("Next fast from 20:00", s.subLine)
        assertEquals("Start fast", s.mainLabel)
        assertFalse(s.isFasting)
        assertFalse(s.showTip)
        assertNull(s.now)
        assertNull(s.startedTile)
        assertEquals(listOf("4h", "8h", "12h"), s.marks.map { it.label })
        assertTrue(s.stages.none { it.reached || it.here })
        assertNull(s.weekLine)
        assertEquals(7, s.week.size)
    }

    @Test
    fun aRunningFastReadsLikeTheDesign() {
        f.start() // Monday 20:00, goal Tuesday 12:00
        hours(13); mins(30) // Tuesday 09:30
        val s = screen()
        assertEquals("Fasting", s.topLine)
        assertEquals("13:30", s.bigTime)
        assertEquals("2 h 30 to go · 12:00", s.subLine)
        assertEquals("Mon 20:00", s.startedTile)
        assertEquals("Tue 12:00 · 16 h", s.goalTile)
        assertEquals("End fast", s.mainLabel)
        assertTrue(s.showTip)
        near(13.5f / 16f, s.fraction)
        assertEquals(listOf(true, true, true), s.marks.map { it.passed })
        near(0.75f, s.marks.last().fraction)
        val now = assertNotNull(s.now)
        assertEquals("Switching to fat", now.stage.name)
        assertEquals("Well established", now.stage.evidence)
        assertEquals(EvidenceTone.STRONG, now.tone)
        assertEquals("Next: ketones rising in 2 h 30", now.next)
        assertEquals(listOf("digest", "sugar", "fat"), s.stages.filter { it.reached }.map { it.stage.id })
        assertEquals(listOf("fat"), s.stages.filter { it.here }.map { it.stage.id })
        // Today's small ring fills with the running fast.
        near(13.5f / 16f, s.week.single { it.isToday }.fill)
        assertEquals("Tue, fasting now", s.week.single { it.isToday }.spoken)
        assertEquals("Wed, still to come", s.week[2].spoken)

        hours(3) // 16:30 in
        val past = screen()
        assertEquals("Goal reached", past.topLine)
        assertEquals("30 min past your goal", past.subLine)
        assertEquals("Ketones rising", assertNotNull(past.now).stage.name)
    }

    @Test
    fun theStagesAreTheDesignsWithTheirEvidence() {
        val ids = FastingScreenRules.STAGES.map { it.id }
        assertEquals(listOf("digest", "sugar", "fat", "ketones", "gh", "auto", "long"), ids)
        val auto = FastingScreenRules.STAGES.first { it.id == "auto" }
        assertEquals("Early evidence", auto.evidence)
        assertEquals(EvidenceTone.EARLY, FastingScreenRules.tone(auto.evidence))
        assertTrue("animal studies" in auto.body)
        assertEquals(EvidenceTone.MODERATE, FastingScreenRules.tone("Moderate evidence"))
        assertTrue(FastingScreenRules.STAGES.none { "regenerat" in (it.name + it.body).lowercase() })
        // Autophagy is never "what's happening now".
        assertEquals("Growth hormone up", FastingScreenRules.stageAt(30.0).name)
        assertEquals("Deep ketosis", FastingScreenRules.stageAt(60.0).name)
        assertNull(FastingScreenRules.nextLine(50 * hourMs))
        assertTrue("GP" in FastingScreenRules.STAGES_NOTE)
        // Walk-through 2026-12-06 A15: the timing caveat is said once, behind the stages' ⓘ, never again in a stage.
        assertTrue("Timings are typical" in FastingScreenRules.STAGES_NOTE)
        assertTrue(FastingScreenRules.STAGES.none { "timing" in it.body.lowercase() || "vary" in it.body.lowercase() || "varies" in it.body.lowercase() })
    }

    @Test
    fun anExtendedFastMarksEachDay() {
        f.startExtended(120) // 5 days
        hours(30)
        val s = screen()
        assertEquals("30:00", s.bigTime)
        assertEquals(listOf("24h", "48h", "72h", "96h"), s.marks.map { it.label })
        assertEquals(listOf(true, false, false, false), s.marks.map { it.passed })
        assertEquals("Sat 20:00 · 5 days", s.goalTile)
        assertEquals("3 d 18 h to go · Sat 20:00", s.subLine)
    }

    @Test
    fun everyLengthOnThePageReadsOneWay() {
        // Walk-through 2026-11-22 A22 (g6c 11): the page read "13:30" in the ring, "Ends in 2:30", "16h 05m" in History,
        // "6½h short" and "Goal … 16h". Now only the ring's running time and times of day are clock-shaped; every length
        // is written as the rest of the app writes one ("2 h 30", "16 h 05", "40 min", "6½ h short").
        f.start(); hours(16); mins(5); f.end()
        hours(4); mins(30)
        f.start(); hours(9); mins(30); f.end()
        hours(4)
        f.start(); hours(13); mins(30)
        val s = screen()
        val card = assertNotNull(s.todayCard)
        val lines = listOf(s.subLine, assertNotNull(s.now?.next), s.goalTile.orEmpty(), card.line) +
            s.history.flatMap { listOf(it.length, it.goal, FastingBesideRules.goalOnRow(it.goal)) }
        val stray = Regex("""\d[hm]\b|\d m\b|in \d+:\d{2}|[+−]\d+:\d{2}""")
        assertEquals(emptyList(), lines.filter { stray in it })
        assertTrue(s.subLine.startsWith("2 h 30 to go · "), s.subLine)
        assertEquals(listOf("16 h 05" to "on goal", "9 h 30" to "6 h 30 short"), s.history.map { it.length to it.goal }.reversed())
        assertEquals("6½ h short", FastingBesideRules.goalOnRow(s.history.first().goal))
        assertEquals("13:30", s.bigTime)
        hours(3)
        assertEquals("30 min past your goal", screen().subLine)
    }

    @Test
    fun theWeekAndHistoryReadShortAndPlain() {
        f.start(); hours(16); mins(40); f.end() // Mon 20:00 → Tue 12:40, on goal
        hours(7); mins(20) // Tue 20:00
        f.start(); hours(17); mins(10); f.end() // → Wed 13:10, on goal
        hours(7); mins(50) // Wed 21:00
        f.start(); hours(9); mins(30); f.end() // → Thu 06:30, 6 h 30 short
        val s = screen()
        assertEquals(
            listOf(
                FastingHistoryRow("F2", "Wed 21 → Thu 22", "9 h 30", "6 h 30 short", false),
                FastingHistoryRow("F1", "Tue 20 → Wed 21", "17 h 10", "on goal", true),
                FastingHistoryRow("F0", "Mon 19 → Tue 20", "16 h 40", "on goal", true),
            ).map { it.length to it.goal },
            s.history.map { it.length to it.goal },
        )
        assertTrue(s.history.all { "→" in it.span })
        // Today (Thu) is short; the streak counts back only through on-goal days.
        assertEquals("2 of 3 on goal", s.weekLine)
        val i = s.week.indexOfFirst { it.isToday }
        val thu = s.week[i]
        near(9.5f / 16f, thu.fill)
        assertFalse(thu.onGoal)
        assertEquals(1f, s.week[i - 1].fill)
        assertEquals("Wed, 17 hours 10 minutes, on goal", s.week[i - 1].spoken)
    }

    @Test
    fun aStreakCountsBackFromYesterdayWhileTodayIsEmpty() {
        f.start(); hours(16); f.end() // Tue 12:00
        hours(8)
        f.start(); hours(16); f.end() // Wed 12:00
        hours(12) // Thu 00:00, nothing today yet
        assertEquals("2 of 2 on goal · 2-day streak", screen().weekLine)
    }

    @Test
    fun thisWeekIsMondayToSundayNotARollingSevenDays() {
        // Walk-through 2026-12-06 A9: on a Wednesday the rings ran Thu–Wed and "3 of 4 on goal" counted last Friday's
        // fast. Fasts end Fri, Sat (on goal), Sun (short), Mon, Tue (on goal); it is now Wednesday 17:15.
        world.clock.nowMs -= 4 * dayMs // the Thursday before, 20:00
        f.start(); hours(16); f.end(); hours(8)          // → Fri 12:00, on goal
        f.start(); hours(16); f.end(); hours(8)          // → Sat 12:00, on goal
        f.start(); hours(9); mins(30); f.end(); mins(870) // → Sun 05:30, short; on to Sun 20:00
        f.start(); hours(16); f.end(); hours(8)          // → Mon 12:00, on goal
        f.start(); hours(16); f.end(); hours(8)          // → Tue 12:00, on goal
        hours(21); mins(15)                              // Wed 17:15
        val s = screen()
        assertEquals(listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"), s.week.map { it.day })
        assertEquals(listOf(1f, 1f, 0f, 0f, 0f, 0f, 0f), s.week.map { it.fill })
        assertTrue(s.week[2].isToday)
        // Only Monday's and Tuesday's fasts are this week's; the streak still knows Sunday was short.
        assertEquals("2 of 2 on goal · 2-day streak", s.weekLine)
        assertEquals("2 fasts this week · average 16 h · 2 reached the goal", f.view().weekLine)
    }

    @Test
    fun aStreakReachesBackIntoLastWeek() {
        // Fasts end Fri, Sat, Sun and Mon, all on goal; it is Monday evening: four days in a row, one of them this week.
        world.clock.nowMs -= 4 * dayMs // the Thursday before, 20:00
        repeat(4) { f.start(); hours(16); f.end(); hours(8) }
        assertEquals("1 of 1 on goal · 4-day streak", screen().weekLine)
    }

    @Test
    fun lengthsNeverReadAsSixteenHoursZeroMinutes() {
        assertEquals("16 h", FastingScreenRules.length(16 * hourMs))
        assertEquals("16 h 05", FastingScreenRules.length(16 * hourMs + 5 * 60_000L))
        assertEquals("45 min", FastingScreenRules.length(45 * 60_000L))
        assertEquals("4 d 18 h", FastingScreenRules.length(114 * hourMs))
        assertEquals("on goal", FastingScreenRules.goalWord(16 * hourMs, 17 * hourMs))
        // Countdowns round up: ten seconds short of 2 h 30 left still reads 2 h 30, and the in-time plus the left make the goal.
        assertEquals("2 h 30", FastingScreenRules.left(150 * 60_000L - 10_000L))
        assertEquals("2 h 30", FastingScreenRules.left(150 * 60_000L))
        assertEquals("1 min", FastingScreenRules.left(1_000L))
        assertEquals("0 min", FastingScreenRules.left(0L))
        assertEquals("40 min short", FastingScreenRules.goalWord(16 * hourMs, 15 * hourMs + 20 * 60_000L))
    }

    @Test
    fun theWeekShowsOnlyWithAFastInItAndUndoEndFollowsTheEnd() {
        // Nothing this week: no seven empty rings, a line instead; the Goals tile says so.
        val idle = screen()
        assertFalse(idle.weekShown)
        // Walk-through 2026-12-27 A10 (g10 3): nothing this week and nothing kept is one card, no headings over help.
        assertFalse(idle.historyShown)
        assertTrue(idle.blank)
        assertNull(idle.undoEndId)
        assertEquals("Not fasting", idle.tileTitle)
        // A running fast fills today's ring, so the week shows; the tile carries the time.
        val id = f.start(); hours(2)
        val running = screen()
        assertTrue(running.weekShown)
        assertFalse(running.blank)
        assertFalse(running.historyShown) // nothing finished yet: no HISTORY heading over a sentence
        assertEquals("Fasting · 2:00", running.tileTitle)
        hours(15)
        assertEquals("Goal reached · 17:00", screen().tileTitle)
        // Just ended: Undo end brings it back for a few minutes, then goes.
        f.end()
        val ended = screen()
        assertEquals(id, ended.undoEndId)
        assertTrue(ended.weekShown)
        assertTrue(ended.historyShown)
        assertFalse(ended.blank)
        hours(1)
        assertNull(screen().undoEndId)
        // A week on, last week's fast is in History only: no THIS WEEK, and no blank card over it.
        hours(8 * 24)
        val nextWeek = screen()
        assertFalse(nextWeek.weekShown)
        assertTrue(nextWeek.historyShown)
        assertFalse(nextWeek.blank)
    }

    @Test
    fun todaysCardReadsLikeTheDesignWhileAFastRuns() {
        assertNull(screen().todayCard)
        f.start() // Monday 20:00, goal Tuesday 12:00
        hours(13); mins(30)
        val c = assertNotNull(screen().todayCard)
        assertEquals("Fasting", c.label)
        assertEquals("13:30", c.time)
        assertEquals("Switching to fat", c.stage)
        assertEquals("2 h 30 to go · 12:00", c.line)
        assertEquals("End", c.endLabel)
        near(13.5f / 16f, c.fraction)
        assertEquals("Fasting, 13 hours 30 minutes in, switching to fat. 2 hours 30 minutes to go · 12:00. Tap for the Fasting screen.", c.spoken)
        // Past the goal: the label and line say so, the ring full.
        hours(3)
        val past = assertNotNull(screen().todayCard)
        assertEquals("Goal reached", past.label)
        assertEquals("30 min past your goal", past.line)
        assertEquals("Ketones rising", past.stage)
        near(1f, past.fraction)
        // Ended: no card.
        f.end()
        assertNull(screen().todayCard)
    }

    @Test
    fun todaysStripDropsItsFastTileOnlyWhileTheCardShows() {
        val tiles = listOf(
            DayTile(DayTileKind.NEXT_EVENT, 25, label = "until Standup"),
            DayTile(DayTileKind.FAST, 810, label = "Fasting · goal 16 h"),
        )
        assertEquals(tiles, FastingScreenRules.stripTiles(tiles, null))
        f.start(); hours(2)
        assertEquals(listOf(DayTileKind.NEXT_EVENT), FastingScreenRules.stripTiles(tiles, screen().todayCard).map { it.kind })
        assertEquals("1 minute", FastingScreenRules.spokenLength(60_000L))
        assertEquals("2 hours", FastingScreenRules.spokenLength(2 * hourMs))
    }

    @Test
    fun stagesNotReachedDimOnlyInDark() {
        // A18: Light keeps a not-yet stage whole (0.7 there took it under 3:1); Dark still dims it.
        assertEquals(FastingScreenRules.NOT_YET_ALPHA_DARK, FastingScreenRules.notYetAlpha(dark = true))
        assertTrue(FastingScreenRules.NOT_YET_ALPHA_DARK < 1f)
        assertEquals(1f, FastingScreenRules.notYetAlpha(dark = false))
    }
}
