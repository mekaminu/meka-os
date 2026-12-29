package os.meka.core.domain

import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Every page under Ask in one shape, slice 14: Ask → School as the page shape. */
class SchoolPageTest {
    @BeforeTest
    fun household() { Household.useTyped("Max, U7\nFelix, U10", "") }

    @AfterTest
    fun noHousehold() { Household.set(HouseholdNames.EMPTY) }

    private fun d(m: Int, day: Int, y: Int = 2026) = CivilDate.toEpochDay(y, m, day)
    private val sat = d(10, 10)
    private val work = WorkHours(WorkSchedule.DEFAULT)
    private var n = 0

    private fun item(kind: SchoolKind, title: String, start: Long, end: Long = start, who: String = "", weekday: Int = 0, cover: String? = null) =
        SchoolItem("s${n++}", kind, title, who, start, end, weekday, cover, emptyList(), n.toLong())

    private fun view(vararg items: SchoolItem) = SchoolRules.view(items.toList(), sat, work)

    @Test
    fun anEmptySchoolIsOneLineAndItsButton() {
        val p = SchoolPageRules.page(SchoolView.EMPTY, sat)
        // Week 8 A12: no "No / No / None" over three cards each saying "None coming up"; the raised card says it once.
        assertTrue(SchoolPageRules.blank(SchoolView.EMPTY))
        assertTrue(p.tiles.isEmpty())
        assertTrue(p.cards.isEmpty())
        assertFalse("+ Add" in SchoolPageRules.EMPTY_LINE)
        // One weekly thing in: the numbers and the other cards' lines are back, each reading whole.
        val one = view(item(SchoolKind.WEEKLY, "PE", sat, weekday = 2))
        assertFalse(SchoolPageRules.blank(one))
        val q = SchoolPageRules.page(one, sat)
        assertEquals(listOf("No", "No", "1"), q.tiles.map { it.number })
        assertTrue(q.tiles.all(LifePageRules::readsWhole))
        // Week 10 A10 (g21 7): "No · days off" and "No · school dates" say none once; no empty cards under them.
        assertEquals(listOf("Every week"), q.cards.map { it.title }.filter { it != SchoolTerms.CARD_TITLE })
        assertTrue(q.cards.all { it.rows.isNotEmpty() || it.key == SchoolPageRules.COUNCIL })
        // A day off in and nothing weekly: "None · weekly yet" has no empty Every week card under it.
        val dayOff = SchoolPageRules.page(view(item(SchoolKind.OFF, "INSET day", sat + 10)), sat)
        assertEquals("None", dayOff.tileAt(2).number)
        assertTrue(dayOff.cards.none { it.key == SchoolPageRules.WEEKLY })
        assertTrue(dayOff.cards.any { it.key == SchoolPageRules.OFF })
        assertEquals(SchoolPageRules.ADD_CHOICES, p.addChoices)
        assertEquals("Add to School", p.addTitle)
    }

    @Test
    fun aDayOffWithinAWeekOnAnOfficeDayAsksWhosCoveringInBrass() {
        val v = view(
            item(SchoolKind.OFF, "INSET day", d(10, 13)),
            item(SchoolKind.OFF, "Half term", d(10, 26), d(10, 30)),
            item(SchoolKind.DAY, "Felix's trip", d(10, 15), who = "Felix"),
            item(SchoolKind.WEEKLY, "PE", d(10, 1), who = "Max", weekday = 2),
        )
        val p = SchoolPageRules.page(v, sat)
        // The next day off is 3 days away and lit; one office day to cover; one weekly thing.
        assertEquals(PageTile("3 days", "to INSET day", true), p.tiles[0])
        assertEquals(PageTile("1", "office day to cover", true), p.tiles[1])
        assertEquals(PageTile("1", "every week", false), p.tiles[2])
        val off = p.cards.first { it.key == SchoolPageRules.OFF }
        val inset = off.rows.first()
        assertEquals("INSET day", inset.name)
        // Its date stays beside the question, so "3 days" on the right reads as how far away it is.
        assertEquals("Tue 13 Oct · ${SchoolPageRules.COVER_ASK}", inset.line)
        assertEquals("3 days", inset.whenText)
        assertTrue(inset.lit)
        // Half term is more than a week off: its days on the left, how far on the right, not lit.
        val half = off.rows[1]
        assertTrue(half.line.startsWith("Mon 26"), half.line)
        assertEquals("2 wks", half.whenText)
        assertFalse(half.lit)
        // The cover question is behind the row's key; answering it is the existing cover.
        assertNotNull(SchoolPageRules.cover(v, inset.key))
        assertNull(SchoolPageRules.cover(v, half.key))
        val date = p.cards.first { it.key == SchoolPageRules.DATES }.rows.single()
        assertEquals("5 days", date.whenText)
        assertTrue(date.lit)
        val pe = p.cards.first { it.key == SchoolPageRules.WEEKLY }.rows.single()
        assertEquals("", pe.whenText)
        assertTrue(pe.line.startsWith("Every Tuesday"), pe.line)
    }

    @Test
    fun withNoQuestionTheMiddleNumberIsTheDatesAhead() {
        val v = view(
            item(SchoolKind.OFF, "Half term", d(10, 26), d(10, 30)),
            item(SchoolKind.DAY, "Non-uniform day", d(11, 6)),
            item(SchoolKind.DAY, "Trip payment", d(11, 14)),
        )
        val p = SchoolPageRules.page(v, sat)
        assertEquals(PageTile("2", "school dates ahead", false), p.tiles[1])
        assertEquals("2 wks", p.tiles[0].number)
        assertEquals("to half term", p.tiles[0].label)
        assertFalse(p.tiles[0].lit)
        assertEquals(PageTile("None", "weekly yet", false), p.tiles[2])
    }

    @Test
    fun aRowsKeyFindsItAsItIsNowAndNothingOnceRemoved() {
        val a = item(SchoolKind.DAY, "Sports day", d(10, 20))
        val v = view(a)
        val key = SchoolPageRules.allRows(v, SchoolPageRules.DATES, sat).single().key
        assertEquals("Sports day", SchoolPageRules.row(v, key)?.title)
        assertEquals("School date", SchoolPageRules.partLabel(v, SchoolPageRules.row(v, key)!!))
        assertNull(SchoolPageRules.row(view(), key))
        assertNull(SchoolPageRules.row(v, SchoolPageRules.councilKey("x")))
        assertTrue(SchoolPageRules.isCouncil(SchoolPageRules.councilKey("x")))
    }

    @Test
    fun aCardShowsFiveAndSeeAllHasEveryRow() {
        val items = (0 until 7).map { item(SchoolKind.DAY, "Thing $it", d(10, 12) + it) }.toTypedArray()
        val v = view(*items)
        val card = SchoolPageRules.page(v, sat).cards.first { it.key == SchoolPageRules.DATES }
        assertEquals(5, card.rows.size)
        assertEquals(7, card.count)
        assertEquals(LifePageRules.SEE_ALL, card.more)
        assertEquals(7, SchoolPageRules.allRows(v, SchoolPageRules.DATES, sat).size)
    }

    @Test
    fun aLongLineIsCutToItsDaysThenItsWords() {
        assertEquals(PhraseGlue.kept("Mon 26 – Fri 30 Oct"), SchoolPageRules.shortLine("Mon 26 – Fri 30 Oct · Maximilian and Felix-Alexander"))
        val cut = SchoolPageRules.shortLine("A very long line with no dot in it at all, going on and on")
        assertTrue(cut.endsWith("…") && cut.length <= SchoolPageRules.SHORT_LINE, cut)
        assertEquals(PhraseGlue.kept("Fri 15 Oct · Felix"), SchoolPageRules.shortLine("Fri 15 Oct · Felix"))
    }

    @Test
    fun addChoicesSayWhichReaderTakesTheLine() {
        assertTrue(SchoolPageRules.isInset(SchoolPageRules.ADD_INSET))
        assertFalse(SchoolPageRules.isInset(SchoolPageRules.ADD_OFF))
        assertEquals("Every week, for example Alex PE Tue", SchoolPageRules.spokenHint(SchoolPageRules.ADD_WEEKLY))
        assertTrue(SchoolPageRules.isNotRead(SchoolRules.NOT_READ))
        assertTrue(SchoolPageRules.isNotRead(SchoolTerms.INSET_NONE))
        assertFalse(SchoolPageRules.isNotRead("Added"))
        // Each hint is one short example.
        SchoolPageRules.ADD_CHOICES.forEach { assertTrue(it.hint.length <= 40, it.hint) }
    }

    @Test
    fun theDaysToCoverLeaveOutBookedLeaveAndCountTheInsetDayAfter() {
        // Walk-through 2026-11-22, A7: School said "5 office days to cover" for half term while Annual leave had Tue 27 –
        // Fri 30 Oct booked, and left out the INSET day on the Monday back. Booked leave isn't an office day.
        val wed = d(10, 21)
        val items = listOf(item(SchoolKind.OFF, "Half term", d(10, 26), d(10, 30)), item(SchoolKind.OFF, "INSET day", d(11, 2)))
        val leave = (d(10, 27)..d(10, 30)).toSet()
        val v = SchoolRules.view(items, wed, WorkHours(WorkSchedule.DEFAULT, leaveDays = leave))
        assertEquals(listOf(d(10, 26)), v.covers.single().days)
        assertEquals(2, v.toCover)
        assertEquals(PageTile("2", "office days to cover", true), SchoolPageRules.page(v, wed).tiles[1])
        // Beyond two weeks a day off isn't counted yet; an answered one never is.
        val later = SchoolRules.view(listOf(item(SchoolKind.OFF, "INSET day", d(11, 20))), wed, work)
        assertEquals(0, later.toCover)
        val answered = SchoolRules.view(listOf(item(SchoolKind.OFF, "INSET day", d(10, 26), cover = SchoolRules.COVER_COVERED)), wed, work)
        assertEquals(0, answered.toCover)
        // Not asked yet (12 days away), so it isn't lit.
        val notAsked = SchoolRules.view(listOf(item(SchoolKind.OFF, "INSET day", d(11, 2))), wed, work)
        assertEquals(PageTile("1", "office day to cover", false), SchoolPageRules.page(notAsked, wed).tiles[1])
    }

    @Test
    fun aHalfTermWaitingOnItsQuestionCountsItsOfficeDaysAndKeepsItsDates() {
        // Walk-through 2026-11-15, A10: a five-day half term said "1 day off to cover" and its row "5 days" alone.
        val mon = d(10, 19)
        val v = SchoolRules.view(listOf(item(SchoolKind.OFF, "Half term", d(10, 26), d(10, 30))), mon, work)
        val officeDays = v.covers.single().days.size
        assertTrue(officeDays > 1, "the default week has more than one office day in a school week")
        val p = SchoolPageRules.page(v, mon)
        assertEquals(PageTile("$officeDays", "office days to cover", true), p.tiles[1])
        val row = p.cards.first { it.key == SchoolPageRules.OFF }.rows.single()
        assertEquals("26–30 Oct · ${SchoolPageRules.COVER_ASK}", row.line)
        assertEquals("7 days", row.whenText)
        // Across a month's end the months are both said, and it still fits the cover screen's line.
        val across = SchoolRow("x", "Half term", "", null, "", startDay = d(10, 28), endDay = d(11, 3))
        assertEquals("28 Oct–3 Nov · ${SchoolPageRules.COVER_ASK}", SchoolPageRules.askLine(across))
        assertTrue(SchoolPageRules.askLine(across).length <= SchoolPageRules.SHORT_LINE)
    }

    @Test
    fun aHalfTermWithLeaveBookedSaysWhichDayIsLeftAndWhy() {
        // Walk-through 2026-12-06, A9: "2 office days to cover" sat beside "Half term 26–30 Oct · Who's covering?" (five
        // weekdays) with the booked leave that explains it never said.
        val wed = d(10, 21)
        val items = listOf(item(SchoolKind.OFF, "Half term", d(10, 26), d(10, 30)), item(SchoolKind.OFF, "INSET day", d(11, 2)))
        val leave = (d(10, 27)..d(10, 30)).toSet()
        val v = SchoolRules.view(items, wed, WorkHours(WorkSchedule.DEFAULT, leaveDays = leave))
        val cover = v.covers.single()
        assertEquals(SchoolRules.FREE_LEAVE, cover.freeReason)
        assertEquals(leave.sorted(), cover.freeDays)
        val p = SchoolPageRules.page(v, wed)
        assertEquals(PageTile("2", "office days to cover", true), p.tiles[1])
        val half = p.cards.first { it.key == SchoolPageRules.OFF }.rows.first()
        assertEquals("Cover Mon 26 · leave booked 27–30", half.line)
        assertFalse("only" in half.line, "reads as a one-day half term")
        assertTrue(half.line.length <= SchoolPageRules.SHORT_LINE)
        assertTrue(half.lit)
        assertEquals("Leave booked Tue 27 – Fri 30 Oct, so only Mon 26 Oct needs cover.", SchoolPageRules.freeLine(cover))
        // The INSET day after it still asks, as before (not yet asked: no cover, so its plain line).
        assertNull(SchoolPageRules.cover(v, p.cards.first { it.key == SchoolPageRules.OFF }.rows[1].key))
    }

    @Test
    fun aDayOffWithEveryWorkDayToCoverKeepsItsDatesAndSaysNoReason() {
        val mon = d(10, 19)
        val v = SchoolRules.view(listOf(item(SchoolKind.OFF, "Half term", d(10, 26), d(10, 30))), mon, work)
        val cover = v.covers.single()
        // The default week is five office days: nothing to explain, the dates stay beside the question.
        assertTrue(cover.freeDays.isEmpty())
        assertNull(SchoolPageRules.freeLine(cover))
        assertNull(SchoolPageRules.partLine(cover))
        assertEquals("26–30 Oct · ${SchoolPageRules.COVER_ASK}", SchoolPageRules.page(v, mon).cards.first().rows.single().line)
        // Mixed reasons say none: a leave day and a home day.
        val mixed = SchoolRules.view(listOf(item(SchoolKind.OFF, "Half term", d(10, 26), d(10, 30))), mon,
            WorkHours(WorkSchedule.DEFAULT, leaveDays = setOf(d(10, 27)), homeDays = setOf(d(10, 28))))
        assertNull(mixed.covers.single().freeReason)
        assertEquals("26–30 Oct · ${SchoolPageRules.COVER_ASK}", SchoolPageRules.page(mixed, mon).cards.first().rows.single().line)
        // Three office days left by a trip: their weekdays, then the trip's days.
        val trip = SchoolRules.view(listOf(item(SchoolKind.OFF, "Half term", d(10, 26), d(10, 30))), mon,
            WorkHours(WorkSchedule.DEFAULT, away = mapOf(d(10, 29) to "Rome", d(10, 30) to "Rome")))
        val t = trip.covers.single()
        assertEquals(SchoolRules.FREE_AWAY, t.freeReason)
        assertEquals("Cover Mon, Tue, Wed · away 29–30", SchoolPageRules.page(trip, mon).cards.first().rows.single().line)
        assertEquals("Away Thu 29 – Fri 30 Oct, so only 3 days need cover.", SchoolPageRules.freeLine(t))
        // Free days across two months have no short numbers: the line still says what's left to cover.
        val across = SchoolRules.view(listOf(item(SchoolKind.OFF, "Half term", d(10, 29), d(11, 3))), d(10, 26),
            WorkHours(WorkSchedule.DEFAULT, leaveDays = setOf(d(10, 30), d(11, 2))))
        assertEquals("Thu, Tue need cover", SchoolPageRules.page(across, d(10, 26)).cards.first().rows.single().line)
    }

    @Test
    fun theDateSheetAndTheCouncilCardKeepOneGold() {
        // Week 9, A15 (g19 7): the note and the cover question were gold beside the filled gold I'll work from home, and
        // every council's Fill in was gold.
        assertEquals(0, SchoolPageGold.goldBesideHome())
        assertTrue(SchoolPageGold.HOME_IS_GOLD)
        assertFalse(SchoolPageGold.QUESTION_IS_GOLD)
        assertFalse(SchoolPageGold.NOTE_IS_GOLD)
        val a = TermChoice("a", "Oakfield Council", "Autumn half term 26 Oct")
        val b = TermChoice("b", "Elmside Council", "Autumn half term 2 Nov")
        val picking = SchoolTermCard(SchoolTerms.CARD_TITLE, "Pick your council", listOf(a, b), null)
        assertEquals(1, SchoolPageGold.councilGold(picking))
        assertTrue(SchoolPageGold.fillInGold(picking, 0))
        assertFalse(SchoolPageGold.fillInGold(picking, 1))
        val fresh = SchoolTermCard(SchoolTerms.CARD_TITLE, "In", emptyList(), a, TermRefresh("3 new dates", "Add them", "a", null))
        assertEquals(1, SchoolPageGold.councilGold(fresh))
        assertTrue(SchoolPageGold.refreshActionGold(fresh))
        assertEquals(0, SchoolPageGold.councilGold(fresh.copy(refresh = null)))
    }

    @Test
    fun aSchoolDatesSheetKeepsOneGold() {
        // Week 10, A9 (g21 5): To a day… and Close were both gold on a date's sheet.
        assertFalse(SchoolPageGold.SHEET_CLOSE_IS_GOLD)
        assertTrue(SchoolPageGold.toDayGold(asksCover = false))
        assertFalse(SchoolPageGold.toDayGold(asksCover = true))
        assertEquals(1, SchoolPageGold.rowSheetGold(asksCover = false, dated = true))
        assertEquals(1, SchoolPageGold.rowSheetGold(asksCover = true, dated = true))
        assertEquals(1, SchoolPageGold.rowSheetGold(asksCover = true, dated = false))
        assertEquals(0, SchoolPageGold.rowSheetGold(asksCover = false, dated = false))
    }
}
