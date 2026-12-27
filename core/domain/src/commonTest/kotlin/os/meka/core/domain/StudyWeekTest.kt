package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import os.meka.core.testing.SyncWorld

/** Study plan, slice 2b part 2: THIS WEEK, with Start and Done on a session ticking its lessons. */
class StudyWeekTest {
    private val mon = 20752L // Mon 26 Oct 2026
    private val day = CivilDate.DAY_MS
    private val dayOf: (Long) -> Long = { it.floorDiv(day) }
    private val timeOf: (Long) -> String = { LocalClock.formatMinute(((it.mod(day)) / 60_000L).toInt()) }

    private val course = StudyCourse("c1", "Data analytics certificate", 0L, sessionMins = 60, slots = setOf("train", "sat"))

    private fun lesson(id: String, mins: Int?, pos: Long, done: Boolean = false, doneAt: Long? = null, planned: Long? = null) =
        StudyLesson(id, "c1", "1 · Foundations", "Lesson $id", mins, pos, done, doneAt, planned)

    private fun event(id: String, title: String, d: Long, h: Int, m: Int, mins: Int) =
        CalendarEvent(id, title, d * day + (h * 60 + m) * 60_000L, d * day + (h * 60 + m + mins) * 60_000L, false, null, "google", "alex@x", "Personal")

    @Test
    fun thePickedTimesGiveAWeekOfSessionsWithTheirTimesAndLessons() {
        val lessons = listOf(lesson("a", 30, 1), lesson("b", 30, 2), lesson("c", 45, 3), lesson("d", 60, 4))
        val (s, _) = StudyAutoRules.sessions(listOf(course), lessons, emptyList(), mon, dayOf, { d -> CivilDate.isoDayOfWeek(d) <= 3 }, { null })
        assertEquals(listOf(7 * 60 + 45, 7 * 60 + 45, 7 * 60 + 45, 9 * 60), s.take(4).map { it.startMin })
        assertEquals("Train morning", s.first().label)
        val suggested = StudyAutoRules.suggest(listOf(course), lessons, s, mon, dayOf)
        val rows = StudyWeekRules.rows("c1", suggested, s, mon, emptyMap(), dayOf, timeOf)
        // Mon, Tue, Wed trains and Saturday; next Monday is past the week.
        assertEquals(listOf("Today", "Tue", "Wed", "Sat"), rows.map { it.dayLabel })
        assertEquals("07:45", rows.first().time)
        assertEquals("Lesson a + 1 more · 1 h", rows[0].lessons)
        assertEquals("Lesson c · 45 min", rows[1].lessons)
        assertEquals("Lesson d · 1 h", rows[2].lessons)
        assertEquals(listOf("a", "b"), rows[0].lessonIds)
        assertEquals("Train morning", rows[0].place)
        assertEquals(StudyWeekRules.START, rows[0].button)
        // Nothing left for Saturday: a catch-up with no button.
        assertTrue(rows[3].catchUp); assertNull(rows[3].button)
        assertEquals("Catch-up · 1 h", rows[3].lessons)
        assertEquals(StudyWeekRules.CATCH_UP_LINE, rows[3].place)
        // Walk-through 2026-12-01 A15: a 45 min lesson in a 1 h session from the picked times says the session's length.
        assertEquals("Train morning · 1 h session", rows[1].place)
        // From Monday the seven days are this week's.
        assertEquals(StudyWeekRules.LABEL, StudyWeekRules.label(rows, mon))
        assertEquals("c1:$mon", rows[0].key)
        assertEquals(mon, StudyWeekRules.dayOf(rows[0].key)); assertEquals("c1", StudyWeekRules.courseOf(rows[0].key))
    }

    @Test
    fun aCalendarSessionKeepsItsTimeAndTitleAndTwoOnADayAreOneRow() {
        val lessons = listOf(lesson("a", 30, 1), lesson("b", 30, 2), lesson("c", 30, 3))
        val (s, cal) = StudyAutoRules.sessions(
            listOf(course), lessons,
            listOf(event("e1", "Study · Data analytics", mon + 1, 19, 0, 30), event("e2", "Study · Data analytics", mon + 1, 7, 15, 30)),
            mon, dayOf, { false }, { ms -> ((ms.mod(day)) / 60_000L).toInt() },
        )
        assertTrue(cal)
        val rows = StudyWeekRules.rows("c1", StudyAutoRules.suggest(listOf(course), lessons, s, mon, dayOf), s, mon, emptyMap(), dayOf, timeOf)
        val r = rows.single()
        assertEquals("Tue", r.dayLabel); assertEquals("07:15", r.time)
        assertEquals("Lesson a + 1 more · 1 h", r.lessons)
        assertEquals("Study · Data analytics", r.place)
    }

    @Test
    fun startThenDoneAndADoneSessionIsQuiet() {
        val s = listOf(StudySession(mon, 60, "c1", 7 * 60 + 45, "Train morning"))
        val lessons = listOf(lesson("a", 30, 1), lesson("b", 30, 2))
        val sug = StudyAutoRules.suggest(listOf(course), lessons, s, mon, dayOf)
        val started = mapOf("c1:$mon" to mon * day + (14 * 60 + 5) * 60_000L)
        val on = StudyWeekRules.rows("c1", sug, s, mon, started, dayOf, timeOf).single()
        assertEquals(StudyWeekState.ON, on.state); assertEquals(StudyWeekRules.DONE, on.button); assertEquals("Started 14:05", on.note)
        assertEquals("Today, 07:45, Lesson a + 1 more, 1 h, Train morning, Started 14:05", on.spoken)
        // Both ticked today: the session shows done.
        val ticked = lessons.map { it.copy(done = true, doneAtMs = mon * day + 15 * 3_600_000L) }
        val done = StudyWeekRules.rows("c1", StudyAutoRules.suggest(listOf(course), ticked, s, mon, dayOf), s, mon, started, dayOf, timeOf).single()
        assertEquals(StudyWeekState.DONE, done.state); assertEquals(StudyWeekRules.DONE, done.button)
        assertNull(done.note); assertTrue(done.lessonIds.isEmpty())
        // Walk-through 2026-12-20 A3 (g08 1): a day whose lessons are all ticked says they're done, never a length.
        assertEquals("Lesson a + 1 more · done", done.lessons)
        assertTrue(done.spoken.endsWith("Lesson a + 1 more, done, Train morning"), done.spoken)
        assertEquals("Ticked 2 lessons", StudyWeekRules.doneSaid(listOf("a", "b"), mon, mon))
        assertEquals("Ticked “Pivot tables” · done ahead of Thu", StudyWeekRules.doneSaid(listOf("Pivot tables"), mon + 3, mon))
    }

    @Test
    fun doneTicksTheSessionsLessonsOnBothDevicesAndUndoPutsThemBack() {
        val world = SyncWorld()
        var n = 0
        val fold = world.device("android"); val mac = world.device("mac")
        world.clock.nowMs = 1_793_008_800_000L
        val sFold = Study(fold.replica, { "s${n++}" }, { world.clock.nowMs })
        val sMac = Study(mac.replica, { "s${n++}" }, { world.clock.nowMs })
        val id = assertNotNull(sFold.addCourse("Data analytics\nWelcome 30 min\nBasics 30 min\nCharts 30 min").courseId)
        val ls = sFold.lessons().filter { it.courseId == id }
        assertTrue(sFold.planLesson(ls[2].id, mon + 4))
        // Done on a session three days ahead: the two are ticked and planned for today, where they were done.
        val token = assertNotNull(sFold.finishSession(listOf(ls[0].id, ls[1].id), planFor = mon))
        assertNull(sFold.finishSession(listOf(ls[0].id), planFor = null))
        fold.sync(); mac.sync()
        val onMac = sMac.lessons().associateBy { it.id }
        assertTrue(onMac.getValue(ls[0].id).done); assertEquals(mon, onMac.getValue(ls[0].id).plannedDay)
        assertFalse(onMac.getValue(ls[2].id).done)
        assertTrue(sMac.undoFinish(token))
        mac.sync(); fold.sync()
        val back = sFold.lessons().associateBy { it.id }
        assertFalse(back.getValue(ls[0].id).done); assertNull(back.getValue(ls[0].id).plannedDay)
        assertEquals(mon + 4, back.getValue(ls[2].id).plannedDay)
    }

    @Test
    fun fromAWednesdayTheSevenDaysAreTheNextSevenNotThisWeek() {
        // Walk-through 2026-12-01 A15 (g4b 5): Mon and Wed evenings from a Wednesday put next Monday under "This week".
        val wed = mon + 2
        val eve = StudyCourse("c1", "Data analytics certificate", 0L, sessionMins = 60, slots = setOf("eve"))
        val lessons = listOf(lesson("a", 30, 1), lesson("b", 45, 2), lesson("c", 45, 3))
        val (s, _) = StudyAutoRules.sessions(listOf(eve), lessons, emptyList(), wed, dayOf, { false }, { null })
        val rows = StudyWeekRules.rows("c1", StudyAutoRules.suggest(listOf(eve), lessons, s, wed, dayOf), s, wed, emptyMap(), dayOf, timeOf)
        assertEquals(listOf("Today", "Mon"), rows.map { it.dayLabel })
        assertEquals(StudyWeekRules.NEXT_DAYS, StudyWeekRules.label(rows, wed))
        assertEquals("Lesson a · 30 min", rows[0].lessons)
        assertEquals("Evening · 1 h session", rows[0].place)
        // A calendar session keeps its own title, never a length added to it.
        val (cs, _) = StudyAutoRules.sessions(listOf(eve), lessons, listOf(event("e1", "Study · Data analytics", wed, 19, 0, 60)), wed, dayOf, { false }, { ms -> ((ms.mod(day)) / 60_000L).toInt() })
        val cal = StudyWeekRules.rows("c1", StudyAutoRules.suggest(listOf(eve), lessons, cs, wed, dayOf), cs, wed, emptyMap(), dayOf, timeOf)
        assertEquals("Study · Data analytics", cal.single().place)
    }

    @Test
    fun aModuleTickedTodayWithNoDayReadsDoneNotAsTwoHoursInItsSession() {
        // Walk-through 2026-12-20 A3 (g08 1): "Today 07:45 · Welcome and setup + 2 more · 2 h" in a 45 min Train morning.
        val c = course.copy(sessionMins = 45)
        val at = mon * day + 10 * 3_600_000L
        val lessons = listOf(lesson("a", 30, 1, true, at), lesson("b", 45, 2, true, at), lesson("c", 45, 3, true, at), lesson("d", 60, 4))
        val s = listOf(StudySession(mon, 45, "c1", 7 * 60 + 45, "Train morning"), StudySession(mon + 1, 45, "c1", 7 * 60 + 45, "Train morning"))
        val rows = StudyWeekRules.rows("c1", StudyAutoRules.suggest(listOf(c), lessons, s, mon, dayOf), s, mon, emptyMap(), dayOf, timeOf)
        // Week 10 A3: Lesson d (1 h) fills Tuesday's 45 min session, and the rest waits for a session past these two.
        assertEquals(listOf("Lesson a + 2 more · done", "Lesson d, part 1 · 45 min"), rows.map { it.lessons })
        assertEquals(emptyList(), rows[1].lessonIds)
        assertEquals(StudyWeekState.DONE, rows[0].state)
        assertFalse(rows.any { it.lessons.endsWith("2 h") })
    }

    @Test
    fun aRowsFirstLineIsTheLessonAndItsLengthGoesOnThePlaceLine() {
        // Walk-through 2026-12-20 A5 (g08 3): "Welcome and / setup · 30 min / Evening · 1 h session" took three lines.
        val wed = mon + 2
        val eve = StudyCourse("c1", "Data analytics certificate", 0L, sessionMins = 60, slots = setOf("eve"))
        val lessons = listOf(lesson("a", 30, 1), lesson("b", 45, 2), lesson("c", 45, 3))
        val (s, _) = StudyAutoRules.sessions(listOf(eve), lessons, emptyList(), wed, dayOf, { false }, { null })
        val rows = StudyWeekRules.rows("c1", StudyAutoRules.suggest(listOf(eve), lessons, s, wed, dayOf), s, wed, emptyMap(), dayOf, timeOf)
        assertEquals("Lesson a", rows[0].title)
        assertEquals("30 min · Evening", rows[0].sub)
        assertEquals("Today 19:00 · 30 min · Evening", rows[0].compactSub.replace(rows[0].time!!, "19:00"))
        assertEquals("Lesson b", rows[1].title)
        assertEquals("45 min · Evening", rows[1].sub)
        assertTrue(rows[1].compactSub.startsWith("Mon "), rows[1].compactSub)
        // Nothing of the old lines is lost: the spoken row still says the lesson, its length and where.
        assertTrue(rows[0].spoken.contains("Lesson a, 30 min, Evening"), rows[0].spoken)
        // A session its lessons fill says only the length; a catch-up keeps its short title over its own line.
        val train = listOf(lesson("a", 30, 1), lesson("b", 30, 2), lesson("c", 45, 3), lesson("d", 60, 4))
        val (ts, _) = StudyAutoRules.sessions(listOf(course), train, emptyList(), mon, dayOf, { d -> CivilDate.isoDayOfWeek(d) <= 3 }, { null })
        val tr = StudyWeekRules.rows("c1", StudyAutoRules.suggest(listOf(course), train, ts, mon, dayOf), ts, mon, emptyMap(), dayOf, timeOf)
        assertEquals("Lesson a + 1 more", tr[0].title); assertEquals("1 h · Train morning", tr[0].sub)
        assertEquals("Catch-up · 1 h", tr[3].title); assertEquals(StudyWeekRules.CATCH_UP_LINE, tr[3].sub)
        assertEquals("Sat 09:00 · ${StudyWeekRules.CATCH_UP_LINE}", tr[3].compactSub)
        // A calendar session's own title follows the length.
        val (cs, _) = StudyAutoRules.sessions(listOf(eve), lessons, listOf(event("e1", "Study · Data analytics", wed, 19, 0, 60)), wed, dayOf, { false }, { ms -> ((ms.mod(day)) / 60_000L).toInt() })
        val cal = StudyWeekRules.rows("c1", StudyAutoRules.suggest(listOf(eve), lessons, cs, wed, dayOf), cs, wed, emptyMap(), dayOf, timeOf).single()
        assertTrue(cal.sub.endsWith(" · Study · Data analytics"), cal.sub)
    }
    @Test
    fun aLessonLongerThanItsSessionCarriesOnIntoTheNextOne() {
        // Walk-through 2026-12-27 A3 (g10 1): "Pivot tables · Thu 07:45 · 1 h" in a 45 min session. It fills Thursday's
        // and carries on into Saturday's, no session holds more than its 45 min, and only Saturday's Done ticks it.
        val c = course.copy(sessionMins = 45)
        val lessons = listOf(lesson("p", 60, 1), lesson("q", 20, 2), lesson("r", 40, 3))
        val s = listOf(StudySession(mon + 3, 45, "c1", 7 * 60 + 45, "Train morning"), StudySession(mon + 5, 45, "c1", 9 * 60, "Saturday morning"))
        val sug = StudyAutoRules.suggest(listOf(c), lessons, s, mon, dayOf).associateBy { it.id }
        assertEquals(listOf(StudyPart(mon + 3, 45), StudyPart(mon + 5, 15)), sug.getValue("p").parts)
        assertEquals(mon + 3, sug.getValue("p").plannedDay)
        assertEquals(mon + 5, sug.getValue("q").plannedDay)
        assertTrue(sug.getValue("q").parts.isEmpty())
        val rows = StudyWeekRules.rows("c1", sug.values.toList(), s, mon, emptyMap(), dayOf, timeOf)
        assertEquals("Lesson p, part 1 of 2 · 45 min", rows[0].lessons)
        assertEquals("Lesson p, part 2 of 2 + 1 more · 35 min", rows[1].lessons)
        assertTrue(rows.all { it.mins <= 45 }, rows.map { it.mins }.toString())
        assertEquals(emptyList(), rows[0].lessonIds)
        assertEquals(listOf("p", "q"), rows[1].lessonIds)
        // Thursday's part still starts; once started there's nothing to tick there, so no Done.
        assertEquals(StudyWeekRules.START, rows[0].button)
        val on = StudyWeekRules.rows("c1", sug.values.toList(), s, mon, mapOf(rows[0].key to (mon + 3) * day), dayOf, timeOf)[0]
        assertEquals(StudyWeekState.ON, on.state); assertNull(on.button)
        // The plan's line says it carries on rather than runs over.
        assertEquals(
            "Lesson p is longer than a 45 min session: 1 h sessions fit every lesson.",
            StudyAutoRules.over("c1", sug.values.toList(), false, s),
        )
    }

    @Test
    fun lessonsTickedTodayBeyondTheSessionSayHowLongTheyTook() {
        // Walk-through 2026-12-27 A3 (g10 1): three lessons (about 2 h) ticked today sat under a 45 min Train morning.
        val c = course.copy(sessionMins = 45)
        val at = mon * day + 10 * 3_600_000L
        val lessons = listOf(lesson("a", 30, 1, done = true, doneAt = at), lesson("b", 45, 2, done = true, doneAt = at), lesson("c", 45, 3, done = true, doneAt = at), lesson("d", 30, 4))
        val s = listOf(StudySession(mon, 45, "c1", 7 * 60 + 45, "Train morning"), StudySession(mon + 2, 45, "c1", 7 * 60 + 45, "Train morning"))
        val row = StudyWeekRules.rows("c1", StudyAutoRules.suggest(listOf(c), lessons, s, mon, dayOf), s, mon, emptyMap(), dayOf, timeOf)[0]
        assertEquals("Lesson a + 2 more · done", row.lessons)
        assertEquals("2 h done today", row.sub)
    }
}
