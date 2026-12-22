package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Every page under Ask in one shape, slice 10: Ask → Appointments as the page shape (both apps). */
class AppointmentsPageTest {
    private fun d(m: Int, day: Int, y: Int = 2026) = CivilDate.toEpochDay(y, m, day)
    private val today = d(11, 13)
    private fun item(
        id: String, title: String, weeks: Int = 0, months: Int = 0, last: Long? = null, booked: Long? = null, minute: Int? = null, later: Long? = null,
    ) = AppointmentItem(id, title, weeks, months, last, booked, minute, later, 1L)

    // Due: last went 13 May, every 6 months → due 13 Nov (today).
    private val dentist = item("a1", "Dentist", months = 6, last = d(5, 13))
    // Overdue: haircut every 6 weeks, last 1 Sep.
    private val haircut = item("a2", "Haircut", weeks = 6, last = d(9, 1))
    // No visit noted.
    private val physio = item("a3", "Physio", months = 3)
    // Booked for Tue 17 Nov 09:30.
    private val hygienist = item("a4", "Hygienist", months = 6, last = d(5, 1), booked = d(11, 17), minute = 9 * 60 + 30)
    // Later: optician every 2 years, last March 2026.
    private val optician = item("a5", "Optician", months = 24, last = d(3, 10))

    private fun view(items: List<AppointmentItem> = listOf(dentist, haircut, physio, hygienist, optician)) = AppointmentRules.view(items, today)

    @Test
    fun theThreeNumbersAreDueToBookTheNextBookedVisitAndHowManyHeKeepsUpWith() {
        val p = AppointmentsPageRules.page(view(), today)
        assertEquals("Appointments", p.title)
        // The first number is the To book card's count (walk-through 2026-11-15 A9); Physio only needs a date, so "to book".
        // The last is the booked Hygienist and the Optician not due yet; the three to book aren't kept up with.
        assertEquals(listOf("3", "4 days", "2"), p.tiles.map { it.number })
        assertEquals(listOf("to book", "to Hygienist", "kept up with"), p.tiles.map { it.label })
        assertEquals(listOf(true, true, false), p.tiles.map { it.lit })
        assertEquals(listOf(AppointmentsPageRules.TO_BOOK, AppointmentsPageRules.BOOKED, AppointmentsPageRules.NEXT_DUE), p.cards.map { it.key })
    }

    @Test
    fun keptUpWithCountsOnlyTheBookedAndTheNotYetDueNeverOneToBook() {
        // Walk-through 2026-12-06 A9: "5 kept up with" counted the overdue Dentist; "1 kept up with" beside an only one overdue.
        val onlyOverdue = AppointmentsPageRules.page(view(listOf(haircut)), today)
        assertEquals("None" to "kept up with", onlyOverdue.tiles[2].number to onlyOverdue.tiles[2].label)
        assertEquals("1", onlyOverdue.tiles[0].number)
        // Put off with Not yet, or with no visit noted: still to book, not kept up with.
        val putOff = item("a6", "Dentist", months = 6, last = d(5, 13), later = d(11, 30))
        assertEquals(0, AppointmentsPageRules.keptCount(view(listOf(putOff, physio))))
        // Booked and not due yet are.
        assertEquals(2, AppointmentsPageRules.keptCount(view(listOf(hygienist, optician, dentist))))
        assertEquals("2", AppointmentsPageRules.page(view(listOf(hygienist, optician, dentist)), today).tiles[2].number)
    }

    @Test
    fun theFirstNumberNeverSaysNoneOverAToBookCardWithARow() {
        // Walk-through 2026-11-15 A9: "None due to book" over To book 1 · Dentist · Add a date.
        val p = AppointmentsPageRules.page(view(listOf(item("a1", "Dentist", months = 6), optician)), today)
        assertEquals(1, p.cards.first { it.key == AppointmentsPageRules.TO_BOOK }.rows.size)
        assertEquals("1" to "to book", p.tiles[0].number to p.tiles[0].label)
        assertTrue(p.tiles[0].lit)
        // Only due ones: "due to book"; nothing in the card: "None".
        assertEquals("2" to "due to book", AppointmentsPageRules.page(view(listOf(dentist, haircut)), today).tiles[0].let { it.number to it.label })
        assertEquals("None", AppointmentsPageRules.page(view(listOf(optician)), today).tiles[0].number)
    }

    @Test
    fun toBookHoldsTheOverdueTheDueAndTheUndatedLitWithWhenOnTheRight() {
        val p = AppointmentsPageRules.page(view(), today)
        val toBook = p.cards.first { it.key == AppointmentsPageRules.TO_BOOK }.rows
        assertEquals(listOf("Haircut", "Dentist", "Physio"), toBook.map { it.name })
        // The haircut was due 13 Oct: how long overdue is said (walk-through 2026-12-20 A9, g21 15).
        assertEquals(listOf("Overdue 4 wks", "Today", AppointmentsPageRules.ADD_A_DATE), toBook.map { it.whenText })
        assertTrue(toBook.all { it.lit })
        assertEquals("appt:a2", toBook[0].key)
        // Only how often on the page (one line on the cover screen); the last visit is in the sheet.
        assertEquals(listOf("Every 6 weeks", "Every 6 months", "Every 3 months"), toBook.map { it.line })
    }

    @Test
    fun bookedShowsTheDayAndTimeAndNextDueTheMonthWhenFarOff() {
        val p = AppointmentsPageRules.page(view(), today)
        val booked = p.cards.first { it.key == AppointmentsPageRules.BOOKED }.rows.single()
        assertEquals("Hygienist", booked.name)
        assertEquals("Tue 17 Nov 09:30", DateGlue.plain(booked.whenText))
        assertTrue(booked.lit)
        val later = p.cards.first { it.key == AppointmentsPageRules.NEXT_DUE }.rows.single()
        assertEquals("Optician", later.name)
        assertEquals("Mar 2028", DateGlue.plain(later.whenText))
        assertFalse(later.lit)
    }

    @Test
    fun notYetSaysSoAndIsNotCountedAsDue() {
        val p = AppointmentsPageRules.page(view(listOf(dentist.copy(laterDay = today + 14))), today)
        val row = p.cards.first().rows.single()
        assertEquals(AppointmentsPageRules.NOT_YET, row.whenText)
        assertEquals("None", p.tiles[0].number)
    }

    @Test
    fun anEmptyPageSaysItOnceWithNoTilesCardsOrNote() {
        // Walk-through 2026-11-22 A15: the blank page said it four ways (its summary, three "None" tiles, To book's line
        // naming "+ Add", the typed-line note); now only the header's one line and its button.
        val v = AppointmentView.EMPTY
        val p = AppointmentsPageRules.page(v, today)
        assertTrue(AppointmentsPageRules.blank(v))
        assertFalse(AppointmentsPageRules.showsTiles(v))
        assertEquals(0, p.tiles.size)
        assertEquals(0, p.cards.size)
        assertEquals(AppointmentsPageRules.EMPTY_SUMMARY, AppointmentsPageRules.summary(v))
        assertTrue(AppointmentsPageRules.EMPTY_SUMMARY.startsWith("No appointments yet."))
        assertFalse("+ Add" in AppointmentsPageRules.EMPTY_SUMMARY)
        assertEquals("Add an appointment", AppointmentsPageRules.ADD_FIRST)
        // The button opens + Add on the common ones, which are all there to pick.
        assertEquals(AppointmentsPageRules.ADD_COMMON, AppointmentsPageRules.firstChoice(v))
        assertEquals(listOf(AppointmentsPageRules.ADD_KEPT, AppointmentsPageRules.ADD_BOOKED, AppointmentsPageRules.ADD_COMMON), p.addChoices.map { it.key })
        assertEquals(AppointmentRules.HINT, AppointmentsPageRules.hint(AppointmentsPageRules.ADD_KEPT))
        assertNull(AppointmentsPageRules.hint(AppointmentsPageRules.ADD_COMMON))
        // One appointment brings the tiles and To book back, and the view's own count; how to type one stays behind
        // the ⓘ (walk-through 2026-12-06 A15).
        val one = view(listOf(physio))
        assertFalse(AppointmentsPageRules.blank(one))
        assertTrue(DateGlue.plain(AppointmentsPageRules.page(one, today).info).contains("Haircut every 6 weeks, last 26 Sep"))
        assertEquals(3, AppointmentsPageRules.page(one, today).tiles.size)
        assertEquals(one.summary, AppointmentsPageRules.summary(one))
        assertTrue(AppointmentsPageRules.showsSummary(v))
        assertFalse(AppointmentsPageRules.showsSummary(one))
        assertEquals(AppointmentsPageRules.TO_BOOK, AppointmentsPageRules.page(one, today).cards.first().key)
    }

    @Test
    fun allInHandSaysSoAndTheCommonChoiceGoesOnceEveryPresetIsIn() {
        val all = AppointmentRules.PRESETS.mapIndexed { i, pr -> item("p$i", pr.title, pr.everyWeeks, pr.everyMonths, last = today - 1) }
        val p = AppointmentsPageRules.page(view(all), today)
        assertEquals(AppointmentsPageRules.TO_BOOK_EMPTY, p.cards.first().empty)
        assertTrue(p.cards.first().rows.isEmpty())
        assertTrue(p.addChoices.none { it.key == AppointmentsPageRules.ADD_COMMON })
        // Six on Next due: five shown, See all for the rest.
        val next = p.cards.first { it.key == AppointmentsPageRules.NEXT_DUE }
        assertEquals(6, next.count)
        assertEquals(LifePageRules.MAX_ROWS, next.rows.size)
        assertEquals(LifePageRules.SEE_ALL, next.more)
        assertEquals(6, AppointmentsPageRules.allRows(view(all), AppointmentsPageRules.NEXT_DUE, today).size)
    }

    @Test
    fun aRowsKeyFindsItAndTheLastWentFieldTypesALineForIt() {
        val v = view()
        assertEquals("Physio", AppointmentsPageRules.row(v, "appt:a3")?.title)
        assertNull(AppointmentsPageRules.row(v, "appt:gone"))
        assertTrue(AppointmentsPageRules.asksLastWent(AppointmentsPageRules.row(v, "appt:a3")!!))
        assertFalse(AppointmentsPageRules.asksLastWent(AppointmentsPageRules.row(v, "appt:a1")!!))
        assertEquals("Physio last 12 Apr", AppointmentsPageRules.lastWentLine("Physio", "12 Apr"))
        assertEquals("Physio last March", AppointmentsPageRules.lastWentLine("Physio", " last March"))
        // The typed line updates the one on the list (the same thing by name).
        val parsed = AppointmentRules.parse(AppointmentsPageRules.lastWentLine("Physio", "12 Apr"), today, 12 * 60)
        assertEquals(d(4, 12), parsed?.lastDay)
    }

    @Test
    fun theTilesAloneCountAndAnOverdueRowSaysByHowMuch() {
        // Walk-through 2026-12-20 A9 (g21 15): "5 appointments · 2 due · 1 needs a date" under the title repeated the
        // tiles; it shows only on a blank page now. And "Overdue" said no length.
        val v = view()
        assertFalse(AppointmentsPageRules.showsSummary(v))
        assertEquals(3, AppointmentsPageRules.page(v, today).tiles.size)
        assertEquals("Overdue 1 day", AppointmentsPageRules.overdueFor(1))
        assertEquals("Overdue 5 days", AppointmentsPageRules.overdueFor(5))
        assertEquals("Overdue 2 wks", AppointmentsPageRules.overdueFor(14))
        assertEquals("Overdue 8 wks", AppointmentsPageRules.overdueFor(62))
        assertEquals("Overdue 3 mths", AppointmentsPageRules.overdueFor(95))
    }
}
