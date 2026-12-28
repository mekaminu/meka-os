package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AlsoTodayTest {
    private val day = 20_400L

    private fun renewal(
        id: String, title: String, state: RenewalState, due: Long, cancelBy: Long? = null, kind: ObligationKind = ObligationKind.SUBSCRIPTION,
    ) = RenewalItem(
        id = id, title = title, kind = kind, subject = null, notes = null, dueDay = due,
        cancelByDay = cancelBy, leadDays = 14, costPence = null, repeats = RenewalRepeat.MONTHLY, repeatLabel = "Every month",
        state = state, meta = "", doneLabel = "Renewed", stopLabel = "Cancelled it", hasConflict = false,
    )

    private val empty = Today(needsYou = emptyList(), upNext = null, yourDay = emptyList(), doneToday = emptyList())

    @Test
    fun aRenewalSaysWhatAndByWhen() {
        val r = AlsoTodayRules.renewal(listOf(renewal("r1", "Streaming app", RenewalState.CANCEL_BY, day + 9, day + 4)), day)!!
        assertEquals("RENEWAL", r.key)
        assertEquals("Streaming app", r.value)
        assertEquals("cancel by ${CivilDate.shortLabel(day + 4)}", r.line)
        assertTrue(r.lit)
        assertEquals("r1", r.targetId)
        val two = AlsoTodayRules.renewal(listOf(
            renewal("r1", "Car tax", RenewalState.OVERDUE, day - 2), renewal("r2", "Gym", RenewalState.SOON, day + 3),
        ), day)!!
        assertEquals("overdue · was ${CivilDate.shortLabel(day - 2)} · 1 more", two.line)
        assertTrue(two.spoken.contains("1 more renewal needs you"))
        val soon = AlsoTodayRules.renewal(listOf(renewal("r2", "Gym", RenewalState.SOON, day + 1)), day)!!
        assertEquals("renews tomorrow", soon.line)
        assertEquals(false, soon.lit)
        assertNull(AlsoTodayRules.renewal(emptyList(), day))
    }

    /** Walk-through 2026-12-27, A8 (g11 5): a bill is a bill on Today as on Tomorrow, not a renewal that "renews". */
    @Test
    fun aBillIsDueNotRenewed() {
        val bill = AlsoTodayRules.renewal(listOf(renewal("b1", "Water bill", RenewalState.SOON, day + 1, kind = ObligationKind.BILL)), day)!!
        assertEquals("BILL DUE", bill.key)
        assertEquals("Water bill", bill.value)
        assertEquals("due tomorrow", bill.line)
        assertTrue(bill.spoken.startsWith("Water bill: due tomorrow."))
        val licence = AlsoTodayRules.renewal(listOf(renewal("l1", "Passport", RenewalState.SOON, day + 1, kind = ObligationKind.LICENCE)), day)!!
        assertEquals("RENEWAL", licence.key)
        assertEquals("expires tomorrow", licence.line)
    }

    @Test
    fun oneLineNotesBecomeAValueAndALine() {
        val bins = AlsoTodayRules.bins(BinLine("Black bin and food caddy out tonight", "Black bin and food caddy go out tonight."))
        assertEquals("Black bin and food caddy", bins.value)
        assertEquals("out tonight", bins.line)
        assertTrue(bins.lit)
        val held = AlsoTodayRules.bins(BinLine("Garden bin moved to Saturday · not out tonight", "x"))
        assertEquals("Garden bin moved to Saturday", held.value)
        assertEquals(false, held.lit)
        val study = AlsoTodayRules.split(AlsoKind.STUDY, "Study today · 3 lessons · about 1 h 30 · next: Pivot tables", "s", false, drop = "Study today", id = "c1")
        assertEquals("3 lessons", study.value)
        assertEquals("about 1 h 30 · next: Pivot tables", study.line)
        assertEquals("c1", study.targetId)
        val dinner = AlsoTodayRules.dinner(MealLine("Dinner tonight: Chilli", "Dinner tonight is chilli."))
        assertEquals("Chilli", dinner.value)
        assertEquals("dinner tonight", dinner.line)
        val one = AlsoTodayRules.reflection(ReflectionWeekLine("This week's one thing · Run 5k", "s", lit = true))
        assertEquals("Run 5k", one.value)
        assertEquals("this week's one thing", one.line)
        val plain = AlsoTodayRules.split(AlsoKind.DATE_NIGHT, "Date night tonight from 19:00", "s", lit = true, drop = "Date night")
        assertEquals("Date night tonight from 19:00", plain.value)
        assertEquals("", plain.line)
    }

    @Test
    fun litTilesComeFirstThenTheMockupsOrder() {
        val today = empty.copy(
            weekAhead = WeekAheadToday("Your week ahead · 4 office days · 2 matches", "w"),
            study = StudyDayLine("Study today · 2 lessons", "s", left = 2, done = 0, lit = false),
            bins = BinLine("Blue bin out tonight", "b"),
            dinner = MealLine("Dinner tonight: Chilli", "d"),
        )
        val tiles = AlsoTodayRules.tiles(today, listOf(renewal("r1", "Streaming app", RenewalState.SOON, day + 5)), day)
        assertEquals(listOf(AlsoKind.BINS, AlsoKind.STUDY, AlsoKind.RENEWAL, AlsoKind.WEEK_AHEAD, AlsoKind.DINNER), tiles.map { it.kind })
        assertEquals("4 office days", tiles[3].value)
        assertEquals(emptyList(), AlsoTodayRules.tiles(empty, emptyList(), day))
    }

    @Test
    fun theHeadersOtherNotesFoldIntoTiles() {
        val clash = AlsoTodayRules.clash("Training at 16:55 while you're at work — who's taking Alex?")
        assertEquals("HEADS UP", clash.key)
        assertEquals("Training at 16:55 while you're at work", clash.value)
        assertEquals("who's taking Alex?", clash.line)
        assertTrue(clash.lit)
        val school = AlsoTodayRules.colon(AlsoKind.SCHOOL, "Alex: PE today", "Alex has PE today.", lit = false)
        assertEquals("PE today", school.value)
        assertEquals("Alex", school.line)
        val goals = AlsoTodayRules.colon(AlsoKind.GOALS, "This week: 2 of 3 goals moving", "g", lit = false)
        assertEquals("2 of 3 goals moving", goals.value)
        assertEquals("this week", goals.line)
        val today = empty.copy(
            trainQueue = QueueLine("For the train · 2 articles · 1 podcast", "q"),
            trading = TradingTodayLine("Trading · up today · 2 positions open", "t", lit = false),
            mailReplies = MailRepliesLine("3 emails need a reply · 2 drafted", "r", lit = true),
            school = SchoolLine("Alex: PE today", "s"),
        )
        val tiles = AlsoTodayRules.tiles(today, emptyList(), day)
        assertEquals(listOf(AlsoKind.TRAIN_QUEUE, AlsoKind.REPLIES, AlsoKind.SCHOOL, AlsoKind.TRADING), tiles.map { it.kind })
        assertEquals("2 articles", tiles[0].value)
        assertEquals("up today", tiles[3].value)
        assertEquals("q", tiles[0].spoken)
        val more = AlsoTodayRules.withHeader(tiles, RouteLine("South Rail · good service", lit = false, spoken = "Trains: good service."), "This week: 2 of 3 goals moving")
        assertEquals(listOf(AlsoKind.TRAIN_QUEUE, AlsoKind.REPLIES, AlsoKind.TRAINS, AlsoKind.SCHOOL, AlsoKind.TRADING, AlsoKind.GOALS), more.map { it.kind })
        assertEquals(more, AlsoTodayRules.withHeader(more, RouteLine("x", lit = true, spoken = "x"), "This week: 1 of 3 goals moving"))
        assertEquals(tiles, AlsoTodayRules.withHeader(tiles, null, null))
    }

    @Test
    fun meetingPrepAndAStackingDayAreTilesThatUnfold() {
        val prep = MeetingPrep(
            eventId = "e1", startAtMs = 0L, headline = "Prep · Quote review at 14:00 · in 12 min",
            whoLine = "With Sam Taylor and Alex Green", people = emptyList(), lines = listOf("Sam · Last email Tue 13:02"),
            spoken = "Prep. Quote review at 14:00. In 12 min. With Sam Taylor and Alex Green.",
        )
        val p = AlsoTodayRules.prep(prep)
        assertEquals("PREP", p.key)
        assertEquals("Quote review at 14:00", p.value)
        assertEquals("in 12 min · with Sam Taylor and Alex Green", p.line)
        assertEquals("e1", p.targetId)
        assertTrue(p.lit)
        assertTrue(p.spoken.endsWith(AlsoTodayRules.UNFOLD_PREP))
        val fix = PressureFix("t1", "Gym", day + 2, "Move “Gym” to Sat", earlier = false)
        val stacking = DayPressure(day + 1, "Tomorrow", evening = false, items = emptyList(),
            line = "Tomorrow is stacking up: Trip form, Council tax and Gym", short = "s",
            spoken = "Tomorrow is stacking up: Trip form, Council tax and Gym.", fixes = listOf(fix))
        val s = AlsoTodayRules.pressure(stacking)
        assertEquals("STACKING UP", s.key)
        assertEquals("Tomorrow", s.value)
        assertEquals("Trip form, Council tax and Gym", s.line)
        assertTrue(s.lit)
        assertFalse(AlsoTodayRules.pressure(stacking.copy(fixes = emptyList())).lit)
        assertEquals("This evening", AlsoTodayRules.pressure(stacking.copy(dayName = "This evening", evening = true)).value)
        assertTrue(AlsoTodayRules.unfolds(AlsoKind.PREP) && AlsoTodayRules.unfolds(AlsoKind.PRESSURE))
        assertFalse(AlsoTodayRules.unfolds(AlsoKind.BINS))
        // Both lit: prep first (minutes away), then the clash, then the stacking day, then the rest.
        val clash = AlsoTodayRules.clash("Training at 16:55 while you're at work — who's taking Alex?")
        val all = AlsoTodayRules.withHeader(listOf(clash), null, null, prep = prep, pressure = stacking)
        assertEquals(listOf(AlsoKind.PREP, AlsoKind.CLASH, AlsoKind.PRESSURE), all.map { it.kind })
    }

    @Test
    fun theReceiptIsOneQuietLine() {
        val r = DailyReceipt("Navilife handled 63 things today", "52 changes · 9 reminders · 2 digests", 63)
        assertEquals("Navilife sorted 63 things for you today", r.sortedLine)
        assertEquals("Navilife sorted 63 things for you today: 52 changes, 9 reminders, 2 digests. Opens Activity.", r.spoken)
        assertEquals("Navilife sorted 1 thing for you today. Opens Activity.", DailyReceipt("x", "", 1).spoken)
    }

    private fun checkinRow(id: String, week: String, next: String) =
        StudyCheckinRow(id, "Course $id", week, status = null, behind = false, next = next, spoken = "Course $id.")

    @Test
    fun theStudyCheckInIsATileThatUnfolds() {
        val c = StudyCheckin(
            key = StudyCheckinRules.key(day), headline = StudyCheckinRules.HEADLINE, sub = "", obi = "", spoken = "",
            rows = listOf(
                checkinRow("a", "This week · " + StudyCheckinRules.NOTHING_TICKED, "Next week · " + StudyCheckinRules.NO_SESSIONS),
                checkinRow("b", "This week · 2 lessons · about 1 h", "Next week · 2 sessions · Mon, Wed · 3 lessons"),
            ),
        )
        val t = AlsoTodayRules.checkin(c)!!
        assertEquals(AlsoKind.STUDY_WEEK, t.kind)
        assertEquals("STUDY WEEK", t.key)
        assertEquals("1 of 2 courses", t.value)
        assertEquals("this week · plan next", t.line)
        assertTrue(t.lit)
        assertTrue(AlsoTodayRules.unfolds(AlsoKind.STUDY_WEEK))
        assertTrue(t.spoken.endsWith(AlsoTodayRules.UNFOLD_STUDY_WEEK))
        val set = AlsoTodayRules.checkin(c.copy(rows = c.rows.drop(1)))!!
        assertEquals("1 of 1 course", set.value)
        assertEquals("this week · next week set", set.line)
        assertNull(AlsoTodayRules.checkin(c.copy(rows = emptyList())))
        // In the row it comes with the other lit tiles, never twice.
        val row = AlsoTodayRules.withHeader(AlsoTodayRules.withHeader(emptyList(), null, null, checkin = c), null, null, checkin = c)
        assertEquals(listOf(AlsoKind.STUDY_WEEK), row.map { it.kind })
    }

    @Test
    fun mondaysReviewIsATileThatOpensReview() {
        val card = ReviewCard(offered = true, weekStart = day - 7, offset = -1, reviewed = false,
            title = "Review last week", line = "12 done · 2 still open")
        val t = AlsoTodayRules.review(card)!!
        assertEquals("REVIEW", t.key)
        assertEquals("Review last week", t.value)
        assertEquals("12 done · 2 still open", t.line)
        assertTrue(t.lit)
        assertFalse(AlsoTodayRules.unfolds(AlsoKind.REVIEW))
        assertEquals("Review last week: 12 done, 2 still open. Opens Review.", t.spoken)
        assertNull(AlsoTodayRules.review(card.copy(offered = false)))
        assertNull(AlsoTodayRules.review(ReviewCard.NONE))
        val row = AlsoTodayRules.withHeader(emptyList(), null, "This week: 2 of 3 goals moving", review = card)
        assertEquals(listOf(AlsoKind.REVIEW, AlsoKind.GOALS), row.map { it.kind })
    }

    @Test
    fun eachTileSaysWhereItsTapGoes() {
        val tile = { k: AlsoKind, lit: Boolean, id: String? -> AlsoTile(k, AlsoTodayRules.key(k), "v", "l", "s.", lit, id) }
        assertEquals(AlsoPlace.RENEWALS, AlsoTodayRules.place(tile(AlsoKind.RENEWAL, true, "r1")))
        assertEquals(AlsoPlace.INFO, AlsoTodayRules.place(tile(AlsoKind.STUDY, false, null)))
        assertEquals(AlsoPlace.STUDY, AlsoTodayRules.place(tile(AlsoKind.STUDY, false, "c1")))
        assertEquals(AlsoPlace.BINS, AlsoTodayRules.place(tile(AlsoKind.BINS, true, null)))
        assertEquals(AlsoPlace.MAIL, AlsoTodayRules.place(tile(AlsoKind.REPLIES, true, null)))
        assertEquals(AlsoPlace.UNFOLD, AlsoTodayRules.place(tile(AlsoKind.PREP, true, "e1")))
        assertEquals(AlsoPlace.UNFOLD, AlsoTodayRules.place(tile(AlsoKind.STUDY_WEEK, true, null)))
        // A day stacking up with no fix to offer only tells.
        assertEquals(AlsoPlace.INFO, AlsoTodayRules.place(tile(AlsoKind.PRESSURE, false, null)))
        assertEquals(AlsoPlace.UNFOLD, AlsoTodayRules.place(tile(AlsoKind.PRESSURE, true, null)))
        // Meka 2026-11-11: no tile is a dead end; the ones that only told now open somewhere.
        assertEquals(AlsoPlace.MONEY_TRADING, AlsoTodayRules.place(tile(AlsoKind.TRADING, true, null)))
        assertEquals(AlsoPlace.GOALS, AlsoTodayRules.place(tile(AlsoKind.GOALS, false, null)))
        assertEquals(AlsoPlace.REVIEW, AlsoTodayRules.place(tile(AlsoKind.REFLECTION, true, null)))
        assertEquals(AlsoPlace.CALENDAR, AlsoTodayRules.place(tile(AlsoKind.CLASH, true, null)))
        assertEquals(AlsoPlace.UNFOLD, AlsoTodayRules.place(tile(AlsoKind.PARCELS, true, null)))
        assertTrue(AlsoTodayRules.unfolds(AlsoKind.PARCELS))
        assertEquals("Shows the parcels", AlsoTodayRules.hint(tile(AlsoKind.PARCELS, false, null)))
        assertEquals("Opens Trading", AlsoTodayRules.hint(tile(AlsoKind.TRADING, false, null)))
        assertEquals("Opens Renewals", AlsoTodayRules.hint(tile(AlsoKind.RENEWAL, true, "r1")))
        assertEquals("Shows the check-in", AlsoTodayRules.hint(tile(AlsoKind.STUDY_WEEK, true, null)))
        assertEquals("Opens Goals", AlsoTodayRules.hint(tile(AlsoKind.GOALS, false, null)))
        // Every kind has a place (the when is exhaustive) and every tappable one a hint.
        AlsoKind.entries.forEach { k ->
            val t = tile(k, true, "x")
            assertEquals(AlsoTodayRules.place(t) == AlsoPlace.INFO, AlsoTodayRules.hint(t).isEmpty(), k.name)
            // No tile that can show goes nowhere: a lit tile with its target always has a place.
            assertTrue(AlsoTodayRules.place(t) != AlsoPlace.INFO, k.name)
        }
    }
}
