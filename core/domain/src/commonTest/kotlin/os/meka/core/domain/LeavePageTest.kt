package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Every page under Ask in one shape, slice 9: Ask → Annual leave as the page shape (both apps). */
class LeavePageTest {
    private fun d(m: Int, day: Int, y: Int = 2026) = CivilDate.toEpochDay(y, m, day)
    private val sat = d(10, 10)
    private val work = WorkHours(WorkSchedule.DEFAULT, HolidayCalendar(mapOf(d(12, 25) to "Christmas Day", d(12, 28) to "Boxing Day (substitute day)", d(1, 1, 2027) to "New Year’s Day")))
    private fun item(id: String, title: String, a: Long, b: Long) = LeaveItem(id, title, a, b, 1L)
    private fun off(id: String, title: String, a: Long, b: Long) =
        SchoolItem(id, SchoolKind.OFF, title, "", a, b, 0, null, emptyList(), 1L)

    private val octLeave = item("l1", LeaveRules.TITLE, d(10, 27), d(10, 30))
    private val spain = item("l2", "Spain", d(12, 18), d(1, 4, 2027))
    private val august = item("l3", LeaveRules.TITLE, d(8, 3), d(8, 7))
    private val halfTerm = off("s1", "Half term", d(10, 26), d(10, 30))
    private val inset = off("s2", "INSET day", d(11, 2), d(11, 2))
    private val christmas = off("s3", "Christmas holidays", d(12, 21), d(1, 1, 2027))

    private fun view(items: List<LeaveItem> = listOf(octLeave, spain, august), school: List<SchoolItem> = listOf(halfTerm, inset, christmas), today: Long = sat) =
        LeaveRules.view(items, school, work, LeaveSettings(), today)

    @Test
    fun theThreeNumbersAreTheDaysLeftTheNextLeaveAndTheHolidaysToBook() {
        val v = view()
        val p = LeavePageRules.page(v, sat)
        assertEquals("Annual leave", p.title)
        assertEquals(listOf("${v.daysLeft}", "2 wks", "2"), p.tiles.map { it.number })
        assertEquals(listOf("days left", "to your next leave", "holidays to book"), p.tiles.map { it.label })
        // The INSET day within eight weeks with nothing booked is the nudge, so the third number is lit.
        assertEquals(listOf(false, false, true), p.tiles.map { it.lit })
        // Spain's Mon 4 Jan counts against the next leave year, so that card is there too (week 9 A6, g22 7).
        assertEquals(listOf(LeavePageRules.BOOKED, LeavePageRules.NEXT_YEAR, LeavePageRules.HOLIDAYS, LeavePageRules.TAKEN, LeavePageRules.ALLOWANCE), p.cards.map { it.key })
        assertEquals(listOf("A stretch of leave"), p.addChoices.map { it.label })
        assertEquals(LeaveRules.ADD_HINT, LeavePageRules.hint(LeavePageRules.ADD_LEAVE))
    }

    @Test
    fun bookedIsSoonestFirstWithHowFarOffAndTheNextLeaveYearSaid() {
        val p = LeavePageRules.page(view(), sat)
        val booked = p.cards.first { it.key == LeavePageRules.BOOKED }.rows
        assertEquals(listOf("Annual leave", "Spain"), booked.map { it.name })
        assertEquals(listOf("2 wks", "2 mths"), booked.map { it.whenText })
        assertEquals(listOf(false, false), booked.map { it.lit })
        assertTrue(booked[0].line.filter { it.isLetterOrDigit() }.endsWith("4days"), booked[0].line)
        val taken = p.cards.first { it.key == LeavePageRules.TAKEN }.rows
        assertEquals(listOf("Annual leave"), taken.map { it.name })
        assertEquals("", taken[0].whenText)
        // A leave year from April: a stretch in next April is next year's; the row's line stays one line (the cover
        // screen cut "… · Next leave year") and its sheet says so.
        val april = LeaveRules.view(listOf(item("l4", "Ski", d(4, 2, 2027), d(4, 9, 2027))), emptyList(), work, LeaveSettings(25, 4), sat)
        val aprilPage = LeavePageRules.page(april, sat)
        // Walk-through 2026-11-15 A10: next year's stretch has its own card, so Booked holds only this year's.
        assertEquals(LeavePageRules.BOOKED_EMPTY_THIS_YEAR, aprilPage.cards.first { it.key == LeavePageRules.BOOKED }.empty)
        assertTrue(aprilPage.cards.first { it.key == LeavePageRules.BOOKED }.rows.isEmpty())
        val ski = aprilPage.cards.first { it.key == LeavePageRules.NEXT_YEAR }.rows.single()
        assertTrue(!ski.line.contains("Next leave year"), ski.line)
        assertEquals("Next leave year", LeavePageRules.leave(april, ski.key)?.note)
    }

    @Test
    fun aBookedRowSaysWhichWeekNotASecondDayCount() {
        // Walk-through 2026-12-06 A9: "Tue 27 – Fri 30 Oct · 4 days" with a lit "6 days" beside it on Wed 21 Oct.
        val wed = d(10, 21)
        val row = LeavePageRules.page(view(today = wed), wed).cards.first { it.key == LeavePageRules.BOOKED }.rows.first()
        assertEquals(LeavePageRules.NEXT_WEEK, row.whenText)
        assertTrue(row.lit)
        assertTrue(!Regex("""\d+ days?""").matches(row.whenText), row.whenText)
        // Weeks run Monday to Sunday.
        assertEquals("tomorrow", LeavePageRules.startsIn(d(10, 22), wed))
        assertEquals(LeavePageRules.THIS_WEEK, LeavePageRules.startsIn(d(10, 25), wed))
        assertEquals(LeavePageRules.NEXT_WEEK, LeavePageRules.startsIn(d(11, 1), wed))
        assertEquals("2 wks", LeavePageRules.startsIn(d(11, 2), wed))
        assertEquals("2 wks", LeavePageRules.startsIn(d(11, 4), wed))
        // From a Sunday, the Monday after next is two weeks on, not "8 days".
        assertEquals("2 wks", LeavePageRules.startsIn(d(10, 26), d(10, 18)))
        // From 14 days on, the same as the tile above.
        assertEquals("2 wks", LeavePageRules.startsIn(d(10, 27), sat))
        assertEquals("Now", LeavePageRules.page(view(today = d(10, 28)), d(10, 28)).cards.first { it.key == LeavePageRules.BOOKED }.rows.first().whenText)
    }

    @Test
    fun bookedAndTakenAddUpToTheHeadlineWithNextYearsLeaveInItsOwnCard() {
        // Walk-through 2026-11-15 A10: "13 of 25 days booked" over rows that added to 17 (Spain's 9 with 1 in 2027,
        // and two stretches in the next leave year listed under Booked).
        val feb = item("l5", LeaveRules.TITLE, d(2, 5, 2027), d(2, 8, 2027))
        val v = view(listOf(octLeave, spain, august, feb))
        val p = LeavePageRules.page(v, sat)
        assertEquals(
            listOf(LeavePageRules.BOOKED, LeavePageRules.NEXT_YEAR, LeavePageRules.HOLIDAYS, LeavePageRules.TAKEN, LeavePageRules.ALLOWANCE),
            p.cards.map { it.key },
        )
        fun days(line: String): Int = Regex("(\\d+)[ \u00A0]days?").findAll(line).last().groupValues[1].toInt()
        val thisYear = (p.cards.first { it.key == LeavePageRules.BOOKED }.rows + p.cards.first { it.key == LeavePageRules.TAKEN }.rows)
        assertEquals(v.daysBooked, thisYear.sumOf { days(it.line) })
        assertEquals(17, v.daysBooked)
        val spainRow = p.cards.first { it.key == LeavePageRules.BOOKED }.rows.first { it.name == "Spain" }
        assertTrue(spainRow.line.replace("\u00A0", " ").endsWith("8 days this year"), spainRow.line)
        assertEquals("1 day more in the next leave year", LeavePageRules.leave(v, spainRow.key)?.note)
        val next = p.cards.first { it.key == LeavePageRules.NEXT_YEAR }.rows
        // Found and fixing week 9, A6 (g22 7): Spain's day in the next leave year is in that card too, soonest first.
        assertEquals(listOf("Spain", LeaveRules.TITLE), next.map { it.name })
        assertEquals(listOf(1, 2), next.map { days(it.line) })
        assertEquals("Mon 4 Jan · 1 day · ${LeavePageRules.REST_THIS_YEAR}", next[0].line.replace("\u00A0", " "))
        assertEquals(spainRow.key, next[0].key)
        assertEquals(v.daysBooked + 3, (thisYear + next).sumOf { days(it.line) })
        // Only this year's are summed on the headline; next year's still lead the "next leave" tile when soonest.
        assertTrue(v.summary.startsWith("17 of 25 days booked"), v.summary)
    }

    @Test
    fun onLeaveNowAndLeaveWithinAWeekAreBrass() {
        val now = LeavePageRules.page(view(today = d(10, 28)), d(10, 28))
        assertEquals("Now", now.tiles[1].number)
        assertEquals("on leave", now.tiles[1].label)
        assertTrue(now.tiles[1].lit)
        val row = now.cards.first().rows.first()
        assertEquals("Now", row.whenText)
        assertTrue(row.lit)
        val soon = LeavePageRules.page(view(today = d(10, 23)), d(10, 23))
        assertEquals(LeavePageRules.NEXT_WEEK, soon.cards.first().rows.first().whenText)
        assertTrue(soon.cards.first().rows.first().lit)
        assertTrue(soon.tiles[1].lit)
    }

    @Test
    fun aHolidayWithNothingBookedNeverReadsPartBooked() {
        // Walk-through 2026-11-22, A7: with Spain removed, Christmas said "Part booked" with no December leave.
        val rows = LeavePageRules.page(view(items = listOf(octLeave, august)), sat).cards.first { it.key == LeavePageRules.HOLIDAYS }.rows
        val xmas = rows.single { it.name == "Christmas holidays" }
        assertEquals("", xmas.whenText)
        val v = view(items = listOf(octLeave, august)).holidays.single { it.title == "Christmas holidays" }
        assertEquals("Not booked", v.note)
        assertEquals("Part booked", LeavePageRules.holidayWhen(v.copy(note = "3 of 7 booked")))
    }

    @Test
    fun aHolidaySaysBookedPartBookedOrBookSoonOnTheRight() {
        val rows = LeavePageRules.page(view(), sat).cards.first { it.key == LeavePageRules.HOLIDAYS }.rows
        assertEquals(listOf("Half term", "INSET day", "Christmas holidays"), rows.map { it.name })
        assertEquals(listOf("Part booked", "Book soon", "Booked"), rows.map { it.whenText })
        assertEquals(listOf(false, true, false), rows.map { it.lit })
        // A holiday answered with cover says so.
        val covered = LeaveRules.view(emptyList(), listOf(halfTerm.copy(cover = SchoolRules.COVER_COVERED)), work, LeaveSettings(), sat)
        assertEquals("Covered", LeavePageRules.page(covered, sat).cards.first { it.key == LeavePageRules.HOLIDAYS }.rows.single().whenText)
    }

    @Test
    fun overTheAllowanceTheFirstNumberSaysByHowMuchInBrass() {
        val v = LeaveRules.view(listOf(octLeave, spain, august), emptyList(), work, LeaveSettings(10, 1), sat)
        val t = LeavePageRules.page(v, sat).tiles[0]
        assertEquals("${-v.daysLeft} over", t.number)
        assertEquals("your 10 days", t.label)
        assertTrue(t.lit)
        // Week 9 A9 (g22 2) / week 10 A11 (g26 4): the header under it says neither "· 7 over your 10" nor the days booked.
        assertEquals("Leave year Jan – Dec 2026", LeavePageRules.headerLine(v))
        val under = LeavePageRules.headerLine(view())!!
        assertFalse("left" in under || "over" in under || "booked" in under, under)
    }

    @Test
    fun theEmptyPageSaysItInWordsWithTheAllowanceStillThere() {
        val p = LeavePageRules.page(view(emptyList(), emptyList()), sat)
        // Week 8 A12: no "No / leave to come" tiles and no empty Booked card; the raised card says it once.
        assertTrue(LeavePageRules.blank(view(emptyList(), emptyList())))
        assertNull(LeavePageRules.headerLine(view(emptyList(), emptyList())))
        assertTrue(p.tiles.isEmpty())
        assertEquals(listOf(LeavePageRules.ALLOWANCE), p.cards.map { it.key })
        assertFalse("+ Add" in LeavePageRules.EMPTY_LINE)
        // A school holiday still to book is something to show: the tiles and Booked's line are back, the header's isn't.
        val holiday = view(emptyList(), listOf(halfTerm))
        assertFalse(LeavePageRules.blank(holiday))
        assertNull(LeavePageRules.headerLine(holiday))
        val h = LeavePageRules.page(holiday, sat)
        assertEquals(3, h.tiles.size)
        assertTrue(h.tiles.all(LifePageRules::readsWhole))
        assertEquals(LeavePageRules.BOOKED_EMPTY, h.cards.first().empty)
        // Week 10 A11 (g26 4): the header says only the leave year, never a number the tiles or cards say.
        assertEquals("Leave year Jan – Dec 2026", LeavePageRules.headerLine(view()))
        assertFalse(LeavePageRules.YEAR_LINE_DRAWN)
        val a = p.cards.last().rows.single()
        assertEquals("25 days a year", a.name)
        assertEquals("The leave year starts 1 Jan", a.line)
        assertEquals(LeavePageRules.KEY_ALLOWANCE, a.key)
    }

    @Test
    fun aRowsStretchAndHolidayAreFoundAsTheyAreNow() {
        val v = view()
        assertEquals("Spain", LeavePageRules.leave(v, LeavePageRules.leaveKey("l2"))?.title)
        assertEquals(d(8, 3), LeavePageRules.leave(v, LeavePageRules.leaveKey("l3"))?.startDay)
        assertEquals("Book 1 day", LeavePageRules.holiday(v, LeavePageRules.holidayKey("s1"))?.bookLabel)
        assertNull(LeavePageRules.leave(v, LeavePageRules.leaveKey("gone")))
        assertNull(LeavePageRules.holiday(v, LeavePageRules.leaveKey("s1")))
        assertNull(LeavePageRules.leave(v, LeavePageRules.KEY_ALLOWANCE))
        assertEquals("1 Apr", LeavePageRules.yearStartLabel(4))
        assertEquals(12, LeavePageRules.monthBefore(1))
        assertEquals(1, LeavePageRules.monthAfter(12))
    }

    @Test
    fun allowanceIsASettingWithNoCountPill() {
        // Walk-through 2026-11-15, A22: "Allowance 1" sat on every Leave shot; a setting counts nothing.
        val cards = LeavePageRules.page(view(), sat).cards
        val allowance = cards.single { it.key == LeavePageRules.ALLOWANCE }
        assertEquals(1, allowance.rows.size)
        assertEquals(0, allowance.count)
        kotlin.test.assertFalse(allowance.showsCount)
        kotlin.test.assertTrue(cards.first { it.key == LeavePageRules.BOOKED }.showsCount)
    }

    @Test
    fun sixStretchesShowFiveWithSeeAll() {
        val many = (0 until 6).map { i -> item("m$i", "Trip $i", d(11, 2) + i * 7, d(11, 2) + i * 7) }
        val card = LeavePageRules.page(view(many, emptyList()), sat).cards.first()
        assertEquals(6, card.count)
        assertEquals(LifePageRules.MAX_ROWS, card.rows.size)
        assertEquals(LifePageRules.SEE_ALL, card.more)
        assertEquals(6, LeavePageRules.allRows(view(many, emptyList()), LeavePageRules.BOOKED, sat).size)
    }

    @Test
    fun steppersShareTheWidestValueSoTheirButtonsLineUp() {
        assertEquals("60 days", LeavePageRules.STEPPER_WIDEST)
        val widest = LeavePageRules.STEPPER_WIDEST.length
        LeavePageRules.stepperValues().forEach { v ->
            kotlin.test.assertTrue(v.length <= widest, "$v is wider than the steppers' shared width")
        }
    }

    /**
     * Found and fixing week 9, A8 (g22 5): with no holiday left to book the third tile read "No / holidays / to book".
     * It reads as one sentence: "All / holidays covered" while some are listed, "None / to book" with none at all.
     */
    @Test
    fun noHolidayToBookReadsAsOneSentence() {
        val booked = view(items = listOf(octLeave, item("l5", "INSET", d(11, 2), d(11, 2))), school = listOf(inset))
        assertTrue(booked.holidays.isNotEmpty() && booked.holidays.none { it.bookLabel != null })
        val covered = LeavePageRules.page(booked, sat).tiles[2]
        assertEquals(LeavePageRules.ALL_COVERED_NUMBER to LeavePageRules.ALL_COVERED, covered.number to covered.label)
        assertFalse(covered.lit)
        val none = LeavePageRules.page(view(school = emptyList()), sat).tiles[2]
        assertEquals("None" to LeavePageRules.NONE_TO_BOOK, none.number to none.label)
        assertTrue(LifePageRules.readsWhole(none))
        // No page's third tile is ever the old "No / holidays to book".
        listOf(view(), booked, view(school = emptyList())).forEach { v ->
            val t = LeavePageRules.page(v, sat).tiles[2]
            assertFalse(t.number == "No" && t.label == "holidays to book", "${t.number} / ${t.label}")
        }
    }

    /** Week 9, A8 (g22 1): + Add's sheet has an Add to tap after a refusal, live only while something is typed. */
    @Test
    fun theAddSheetHasAnAddForTheFixedWords() {
        assertEquals("Add", LeavePageRules.ADD_BUTTON)
        assertTrue(LeavePageRules.canAdd("Spain 18 Dec – 4 Jan"))
        assertFalse(LeavePageRules.canAdd("   "))
        assertFalse(LeavePageRules.canAdd(""))
    }

    @Test
    fun theHeaderSaysOnlyTheLeaveYearNoNumberTheTilesOrCardsSay() {
        // Week 10 A11 (g26 4): "13 of 25 days booked · 13 to come" over "12 / days left" said the tiles again.
        val v = view()
        val h = LeavePageRules.headerLine(v)!!
        assertFalse(Regex("""\d+ (of|days?|taken|to come)""").containsMatchIn(h), h)
        val p = LeavePageRules.page(v, sat)
        p.tiles.forEach { t -> assertFalse(t.number in h.split(" "), "${t.number} in $h") }
        // A leave year from April names both years.
        val april = LeaveRules.view(listOf(octLeave), emptyList(), work, LeaveSettings(25, 4), sat)
        assertEquals("Leave year Apr 2026 – Mar 2027", LeavePageRules.headerLine(april))
    }
}
