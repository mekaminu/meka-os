package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Every page under Ask in one shape, slice 5: Bins' three numbers, its three cards, + Add's choices and the row keys. */
class BinsPageTest {
    private fun d(m: Int, day: Int, y: Int = 2026) = CivilDate.toEpochDay(y, m, day)
    private val mon = d(10, 12) // Mon 12 Oct 2026
    private val none = HolidayCalendar.NONE

    private fun bin(name: String, weekday: Int, every: Int, anchor: Long, moves: List<BinMove> = emptyList()) =
        BinItem(name, name, weekday, every, anchor, 0, moves)

    private fun view(today: Long, vararg b: BinItem, holidays: HolidayCalendar = none) = BinRules.view(b.toList(), today, holidays)

    @Test
    fun threeNumbersTheNextCollectionTheBinsAndTheOneOffs() {
        val p = BinsPageRules.page(
            view(mon, bin("Black bin", 2, 2, d(10, 13)), bin("Food caddy", 2, 1, d(10, 13)), bin("Green bin", 5, 1, d(10, 16))),
            mon,
        )
        assertEquals("Bins", p.title)
        assertEquals(3, p.tileCount)
        // Both Tuesday bins go out tonight for tomorrow: lit.
        assertEquals(PageTile("Tomorrow", "Black bin and food caddy", true), p.tileAt(0))
        assertEquals(PageTile("3", "bins on your list", false), p.tileAt(1))
        assertEquals(PageTile("No", "one-offs to come", false), p.tileAt(2))
        assertEquals(listOf("bin", "one-off", "council"), p.addChoices.map { it.key })
        assertFalse(BinsPageRules.takesText(BinsPageRules.ADD_COUNCIL))
        assertTrue(BinsPageRules.takesText(BinsPageRules.ADD_ONE_OFF))
    }

    @Test
    fun yourBinsAreSoonestFirstWithTheDayOnTheRight() {
        val p = BinsPageRules.page(view(mon, bin("Green bin", 5, 1, d(10, 16)), bin("Black bin", 2, 2, d(10, 20))), mon)
        val yours = p.cardAt(0)
        assertEquals("Your bins", yours.title)
        assertEquals(listOf("Green bin", "Black bin"), yours.rows.map { it.name })
        assertEquals("Fri 16 Oct", yours.rowAt(0).whenText)
        assertFalse(yours.rowAt(0).lit)
        assertEquals("Every Friday", yours.rowAt(0).line)
        assertEquals("Tue 20 Oct", yours.rowAt(1).whenText)
        assertEquals("Every other Tuesday", yours.rowAt(1).line)
        // Walk-through 2026-11-22 A22: the tile names the day as its row and the subtitle do, never a lone "Fri".
        assertEquals(PageTile("Fri 16 Oct", "Green bin", false), p.tileAt(0))
        assertEquals(yours.rowAt(0).whenText, p.tileAt(0).number)
        // One bin on the card: no "1" pill beside its one row; two bins keep their "2".
        assertTrue(yours.showsCount)
        val one = BinsPageRules.page(view(mon, bin("Green bin", 5, 1, d(10, 16))), mon).cardAt(0)
        assertEquals(1, one.count)
        assertFalse(one.showsCount)
        // Today and Tomorrow stay words in the column.
        assertEquals("Tomorrow", BinsPageRules.rowWhen(mon + 1, mon))
    }

    @Test
    fun aBankHolidayShiftSaysSoOnTheRow() {
        val xmas = HolidayCalendar(mapOf(d(12, 25) to "Christmas Day"))
        val today = d(12, 21)
        val v = view(today, bin("Black bin", 5, 1, d(12, 4)), holidays = xmas)
        val row = v.rows.single()
        assertNotNull(row.nextDay)
        val p = BinsPageRules.page(v, today)
        assertEquals(BinsPageRules.rowWhen(row.nextDay!!, today), p.cardAt(0).rowAt(0).whenText)
        if (row.shiftNote != null) assertTrue(p.cardAt(0).rowAt(0).line.endsWith(" · ${row.shiftNote}"))
    }

    @Test
    fun oneOffsAndTheReminderAndCouncilRows() {
        val black = bin("Black bin", 2, 1, d(10, 13), listOf(BinMove("m1", "Black bin", d(10, 20), null)))
        val p = BinsPageRules.page(view(mon, black), mon)
        assertEquals(PageTile("1", "one-off to come", false), p.tileAt(2))
        val oneOffs = p.cardAt(1)
        assertEquals("One-offs", oneOffs.title)
        assertEquals("move:m1", oneOffs.rowAt(0).key)
        assertEquals("No collection on Tue 20 Oct", oneOffs.rowAt(0).line)
        val settings = p.cardAt(2)
        assertEquals(listOf(BinsPageRules.KEY_REMIND, BinsPageRules.KEY_COUNCIL), settings.rows.map { it.key })
        assertEquals("19:00", settings.rowAt(0).whenText)
        // g7 7: the row's line says only when, never the time again ("… at 19:00 · …" was cut under it).
        assertEquals("A heads-up at this time the evening before", settings.rowAt(0).line)
        // A22 (g6 9): one time on the row, the one on its right; Today's 16:00 isn't a second time beside it.
        assertFalse(Regex("\\d{1,2}:\\d{2}").containsMatchIn(settings.rowAt(0).line), settings.rowAt(0).line)
        assertTrue(settings.rowAt(0).line.length <= 44, settings.rowAt(0).line)
        assertEquals(BinsPageRules.OWN_DAYS, settings.rowAt(1).line)
        // A12: short enough for the cover's two lines, and it names the sheet's own button.
        assertTrue(BinsPageRules.OWN_DAYS.length <= 60, BinsPageRules.OWN_DAYS)
        assertTrue("Use the council's dates".lowercase() in BinsPageRules.OWN_DAYS.lowercase())
    }

    @Test
    fun aBlankPageSaysItOnceWithNoTilesOrCards() {
        // Walk-through 2026-11-22 A15: the blank page said it four ways (the summary, "Nothing / to put out yet",
        // "0 bins on your list", Your bins' and One-offs' lines naming "+ Add"); now only the one line and its button.
        val v = BinsView.EMPTY
        val p = BinsPageRules.page(v, mon)
        assertTrue(BinsPageRules.blank(v))
        assertEquals(0, p.tileCount)
        assertEquals(0, p.cards.size)
        assertEquals(BinsPageRules.EMPTY_LINE, BinsPageRules.summary(v))
        assertFalse("+ Add" in BinsPageRules.EMPTY_LINE)
        assertFalse("Type" in BinsPageRules.EMPTY_LINE)
        assertEquals("Add a bin", BinsPageRules.ADD_FIRST)
        assertEquals(BinsPageRules.info(v), p.info)
        assertEquals(listOf(BinsPageRules.ADD_BIN, BinsPageRules.ADD_ONE_OFF, BinsPageRules.ADD_COUNCIL), p.addChoices.map { it.key })
        // The council's calendar in use (even with nothing read for six weeks) is not blank.
        assertFalse(BinsPageRules.blank(v.copy(councilLine = "Council dates · read Mon 2 Nov · to Fri 5 Feb")))
        // One bin brings the tiles and cards back, numbers in words where there are none.
        val one = view(mon, bin("Food caddy", 2, 1, d(10, 13)))
        assertFalse(BinsPageRules.blank(one))
        assertEquals(one.summary, BinsPageRules.summary(one))
        val q = BinsPageRules.page(one, mon)
        assertEquals(3, q.tileCount)
        assertTrue(q.tiles.all(LifePageRules::readsWhole))
        assertEquals(PageTile("No", "one-offs to come", false), q.tileAt(2))
        assertTrue(q.cardAt(1).rows.isEmpty() && q.cardAt(1).empty != null)
        assertTrue(q.tiles.none { it.number.trim() == "—" || it.number.isBlank() })
    }

    @Test
    fun moreThanFiveBinsShowFiveWithSeeAll() {
        val many = (1..7).map { bin("Bin $it", 1 + it % 7, 1, d(10, 12) + it % 7) }.toTypedArray()
        val yours = BinsPageRules.page(view(mon, *many), mon).cardAt(0)
        assertEquals(7, yours.count)
        assertEquals(5, yours.rowCount)
        assertEquals("See all", yours.more)
    }

    @Test
    fun aRowOpensItsBinOrOneOff() {
        val black = bin("Black bin", 2, 1, d(10, 13), listOf(BinMove("m1", "Black bin", d(10, 20), null)))
        val v = view(mon, black)
        val p = BinsPageRules.page(v, mon)
        assertEquals("bin:Black bin", p.cardAt(0).rowAt(0).key)
        assertNotNull(BinsPageRules.bin(v, p.cardAt(0).rowAt(0).key))
        assertNotNull(BinsPageRules.oneOff(v, "move:m1"))
        assertNull(BinsPageRules.bin(v, "bin:gone"))
        assertNull(BinsPageRules.binId("move:m1"))
        assertEquals("No black bin 29 Dec", BinsPageRules.hint(BinsPageRules.ADD_ONE_OFF))
    }

    /** Found and fixing, week 7, A15: "Next: Garden waste · Fri 23 Oct" said the first tile again word for word. */
    @Test
    fun theTilesAreTheNumbersSoNoLineRepeatsThemUnderTheHeader() {
        val v = view(mon, bin("Green bin", 5, 1, d(10, 16)))
        assertTrue(BinsPageRules.showsTiles(v))
        assertEquals("Next: Green bin · Fri 16 Oct", v.summary)
        assertNull(BinsPageRules.headerLine(v))
        // A blank page says its one line in its raised card, not under the header.
        val blank = view(mon)
        assertFalse(BinsPageRules.showsTiles(blank))
        assertNull(BinsPageRules.headerLine(blank))
    }
}
