package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Every page under Ask in one shape, slice 11: Ask → Date night as the page shape (both apps). */
class DateNightPageTest {
    private fun d(m: Int, day: Int, y: Int = 2026) = CivilDate.toEpochDay(y, m, day)
    // Mon 16 Nov; every other Friday from 19:00, the first Fri 20 Nov.
    private val today = d(11, 16)
    private val friday = d(11, 20)
    private fun setting(skipped: Set<Long> = emptySet(), booked: Set<Long> = emptySet()) =
        DateNightSetting(5, 19 * 60, friday, skipped, booked)
    private fun view(s: DateNightSetting? = setting(skipped = setOf(d(12, 4)))) = DateNightRules.view(s, today, 9 * 60)

    @Test
    fun theThreeNumbersAreHowSoonWhetherItsBookedAndTheEvening() {
        val p = DateNightPageRules.page(view(), today)
        assertEquals("Date night", p.title)
        assertEquals(listOf("4 days", DateNightPageRules.TO_BOOK, "19:00"), p.tiles.map { it.number })
        assertEquals(listOf("to date night", "somewhere and cover", "every other Friday"), p.tiles.map { it.label })
        assertEquals(listOf(true, true, false), p.tiles.map { it.lit })
        assertEquals(listOf(DateNightPageRules.COMING_UP, DateNightPageRules.EVENING), p.cards.map { it.key })
    }

    @Test
    fun aNightNotYetBookedAndNotYetAskedAboutSaysSoInTwoShortWords() {
        // Found and fixing week 10, A7 (g24 3): "Not yet / to book · a / week before" left "a" alone at a line's end.
        // Tue 10 Nov: the 20th is more than a week off, so nothing has asked yet.
        val p = DateNightPageRules.page(DateNightRules.view(setting(), d(11, 10), 9 * 60), d(11, 10))
        assertEquals("Not yet", p.tiles[1].number)
        assertEquals("booked", p.tiles[1].label)
        assertFalse(p.tiles[1].lit)
    }

    @Test
    fun comingUpSaysToBookForTheNudgedNightSkippedForASkippedOneAndHowFarOffTheRest() {
        val rows = DateNightPageRules.page(view(), today).cards.first().rows
        assertEquals(4, rows.size)
        assertEquals(listOf("Fri 20 Nov", "Fri 4 Dec", "Fri 18 Dec", "Fri 1 Jan"), rows.map { DateGlue.plain(it.name) })
        assertEquals(listOf(DateNightPageRules.TO_BOOK, DateNightPageRules.SKIPPED, "4 wks", "6 wks"), rows.map { it.whenText })
        assertEquals(listOf("From 19:00 · kept clear", DateNightPageRules.FREE, "From 19:00 · kept clear", "From 19:00 · kept clear"), rows.map { it.line })
        assertEquals(listOf(true, false, false, false), rows.map { it.lit })
        assertEquals(DateNightPageRules.nightKey(friday), rows[0].key)
    }

    @Test
    fun aBookedNightSaysBookedAndTheTileFollows() {
        val v = view(setting(booked = setOf(friday)))
        val p = DateNightPageRules.page(v, today)
        assertEquals(DateNightPageRules.BOOKED, p.cards.first().rows[0].whenText)
        assertFalse(p.cards.first().rows[0].lit)
        assertEquals(DateNightPageRules.BOOKED, p.tiles[1].number)
        val night = DateNightPageRules.night(v, p.cards.first().rows[0].key)!!
        assertTrue(night.booked)
        assertEquals(DateNightPageRules.UNMARK_BOOKED, DateNightPageRules.bookLabel(night))
        assertEquals(DateNightRules.SKIP_LABEL, DateNightPageRules.skipLabel(night))
        assertEquals("19:00 · kept clear · booked", DateNightPageRules.sheetLine(night))
    }

    @Test
    fun anUnbookedNightsSheetSaysSoAndItsButtonSaysWhatATapDoes() {
        // Walk-through 2026-12-20 A2 (g21 2): "Booked" as a filled pill on a night that isn't booked read as its state.
        val v = view()
        val night = DateNightPageRules.night(v, DateNightPageRules.nightKey(friday))!!
        assertFalse(night.booked)
        assertEquals("Mark as booked", DateNightPageRules.bookLabel(night))
        assertTrue(DateNightGold.bookIsGold(night))
        assertEquals("19:00 · kept clear · not booked yet", DateNightPageRules.sheetLine(night))
        assertTrue(DateNightPageRules.bookLabel(night) != DateNightPageRules.BOOKED)
        val skipped = DateNightPageRules.night(v, DateNightPageRules.nightKey(d(12, 4)))!!
        assertEquals(skipped.line, DateNightPageRules.sheetLine(skipped))
    }

    @Test
    fun offSaysItOnceWithNoTilesOrCards() {
        // Walk-through 2026-11-22 A15: "Off / date night", "None / to book", "Not set / the evening" over Coming up's
        // "Off. To keep one evening clear…" and the summary's "Off · pick an evening…"; now the one line and its button.
        val v = view(null)
        val p = DateNightPageRules.page(v, today)
        assertTrue(DateNightPageRules.blank(v))
        assertEquals(0, p.tileCount)
        assertEquals(0, p.cards.size)
        assertEquals(DateNightPageRules.INFO, p.info)
        // Walk-through 2026-12-06 A15: skipping is said behind the ⓘ, not under the cards and again in the sheet.
        assertTrue(DateNightPageRules.INFO.contains("Skip one and that evening is free to plan again."))
        assertFalse("+ Add" in DateNightPageRules.EMPTY_LINE)
        assertEquals("Pick the evening", DateNightPageRules.ADD_FIRST)
        assertTrue(ScreenSenseRules.problems(listOf(DateNightPageRules.EMPTY_LINE)).isEmpty())
        assertEquals("Pick the weekday and time, kept clear every two weeks", p.addChoices.single().hint)
        // Once an evening is picked the page is back: three numbers, Coming up and The evening.
        val on = DateNightPageRules.page(view(), today)
        assertFalse(DateNightPageRules.blank(view()))
        assertEquals(3, on.tileCount)
        assertEquals(listOf(DateNightPageRules.COMING_UP, DateNightPageRules.EVENING), on.cards.map { it.key })
    }

    @Test
    fun theEveningRowAndAddSayTheWeekdayAndTime() {
        val p = DateNightPageRules.page(view(), today)
        val row = p.cards.first { it.key == DateNightPageRules.EVENING }.rows.single()
        assertEquals(DateNightPageRules.EVENING_KEY, row.key)
        assertEquals(DateNightPageRules.EVENING_ROW, row.name)
        assertEquals(DateNightPageRules.EVENING_ROW_LINE, row.line)
        assertEquals(DateNightPageRules.CHANGE, row.whenText)
        assertEquals("Every other Friday from 19:00 · change it", p.addChoices.single().hint)
        assertNull(DateNightPageRules.night(view(), row.key))
    }

    @Test
    fun theWeekdayAndTimeAreSaidOnceOnThePage() {
        // Walk-through 2026-12-20 A9 (g21 7): the summary, the third tile and the evening's row each said
        // "every other Friday · 19:00". The apps draw no summary while on; the tile says it, the row says what it changes.
        val p = DateNightPageRules.page(view(), today)
        val words = p.tiles.map { "${it.number} ${it.label}" } + p.cards.flatMap { c -> c.rows.map { "${it.name} ${it.line} ${it.whenText}" } }
        assertEquals(1, words.count { it.contains("every other Friday", ignoreCase = true) })
        assertEquals(1, words.count { it.startsWith("19:00") })
    }

    @Test
    fun aSkippedNightOffersKeepItAndNoBooking() {
        val v = view()
        val skipped = DateNightPageRules.night(v, DateNightPageRules.nightKey(d(12, 4)))!!
        assertFalse(DateNightPageRules.canBook(skipped))
        assertEquals(DateNightRules.KEEP_LABEL, DateNightPageRules.skipLabel(skipped))
    }

    @Test
    fun tonightIsLitAndTheTileSaysTonight() {
        val v = DateNightRules.view(setting(), friday, 12 * 60)
        val p = DateNightPageRules.page(v, friday)
        assertEquals("Tonight", p.tiles[0].number)
        assertEquals("Tonight", p.cards.first().rows[0].name)
        assertTrue(p.cards.first().rows[0].lit)
    }

    @Test
    fun everyLineOnTheCoverScreenStaysShort() {
        // A card row's line is one line on the cover screen (ci runs 43395185015, 43402124758).
        DateNightPageRules.page(view(), today).cards.flatMap { it.rows }.forEach { assertTrue(it.line.length <= 24, it.line) }
    }
}
