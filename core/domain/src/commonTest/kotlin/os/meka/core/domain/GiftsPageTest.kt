package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Every page under Ask in one shape, slice 3: Gifts' three numbers, Coming up and the whole list, and + Add's field. */
class GiftsPageTest {
    private val today = CivilDate.toEpochDay(2026, 10, 12) // Mon 12 Oct 2026

    private fun occ(id: String, person: String, m: Int, d: Int, year: Int = 0, kind: OccasionKind = OccasionKind.BIRTHDAY, sortedFor: Long = 0, ideas: List<String> = emptyList()) =
        Occasion(id, person, kind, m, d, year, 3, sortedFor, 0, ideas.mapIndexed { i, t -> GiftIdea("$id-i$i", id, t, 0) })

    private fun view(vararg o: Occasion) = GiftRules.view(o.toList(), today)

    @Test
    fun threeNumbersTheNextOccasionWhatToSortAndTheIdeas() {
        val p = GiftsPageRules.page(
            view(occ("a", "Theo", 10, 17, 2016, ideas = listOf("Lego", "A ball")), occ("b", "Mum", 11, 3), occ("c", "Jo", 3, 1, ideas = listOf("Book"))),
            today,
        )
        assertEquals("Gifts", p.title)
        assertEquals(3, p.tileCount)
        assertEquals(PageTile("Sat", "Theo's birthday", true), p.tileAt(0))
        assertEquals(PageTile("1", GiftsPageRules.SORT_ONE, true), p.tileAt(1))
        assertEquals(PageTile("3", "gift ideas noted", false), p.tileAt(2))
        // A9: the ideas counted are named on their occasions' rows.
        val all = p.cardAt(1).rows
        assertTrue(all.first { it.name == "Theo's birthday" }.line.endsWith(" · Ideas: Lego, A ball"))
        assertTrue(all.first { it.name == "Jo's birthday" }.line.endsWith(" · Idea: Book"))
        assertTrue("Idea" !in all.first { it.name == "Mum's birthday" }.line)
        val many = GiftsPageRules.page(view(occ("a", "Theo", 10, 17, ideas = listOf("Lego", "A ball", "Kite", "Bike"))), today)
        assertTrue(many.cardAt(1).rows.single().line.endsWith(" · Ideas: Lego, A ball +2 more"))
        // Week 8 A6: a 47-character idea shows whole; one past IDEA_CHARS is cut on a word.
        val long = GiftsPageRules.page(view(occ("a", "Theo", 10, 17, ideas = listOf("A space Lego set with the rocket and launch pad"))), today)
        assertTrue(long.cardAt(1).rows.single().line.endsWith(" · Idea: A space Lego set with the rocket and launch pad"))
        val longer = GiftsPageRules.page(view(occ("a", "Theo", 10, 17, ideas = listOf("A space Lego set with the rocket, the launch pad and the crew"))), today)
        assertTrue(longer.cardAt(1).rows.single().line.endsWith(" · Idea: A space Lego set with the rocket, the launch…"))
        assertEquals(listOf("birthday", "anniversary"), p.addChoices.map { it.key })
    }

    /**
     * Found and fixing, week 9, A5: Alex's row read "Birthday Sat 31 Oct · turns 7 · Ideas: Football boots, size 13; A space
     * Lego set with the rocket and la…", a third line cut mid-word on the cover. The whole grey line now fits
     * [GiftsPageRules.ROW_CHARS]: an idea that doesn't fit whole is counted, never cut on the row.
     */
    @Test
    fun aRowsLineHoldsWholeIdeasAndCountsTheRest() {
        val alex = GiftsPageRules.page(
            view(occ("a", "Alex", 10, 31, 2019, ideas = listOf("Football boots, size 13", "A space Lego set with the rocket and launch pad"))), today,
        ).cardAt(1).rows.single().line
        assertTrue(alex.endsWith(" · Ideas: Football boots, size 13 +1 more"), alex)
        assertTrue(alex.length <= GiftsPageRules.ROW_CHARS, alex)
        assertTrue("…" !in alex, alex)
        // Two short ones still both show; a third is counted as before.
        val short = GiftsPageRules.page(view(occ("a", "Alex", 10, 31, 2019, ideas = listOf("Lego", "A ball", "Kite"))), today).cardAt(1).rows.single().line
        assertTrue(short.endsWith(" · Ideas: Lego, A ball +1 more"), short)
        // The CI shot's order (the long one first, "in 10 days" in the line): the one that fits whole is named, never cut.
        val shot = GiftsPageRules.page(
            view(occ("a", "Alex", 10, 22, 2019, ideas = listOf("A space Lego set with the rocket and launch pad", "Football boots, size 13"))), today,
        ).cardAt(1).rows.single().line
        assertTrue(shot.endsWith(" · Ideas: Football boots, size 13 +1 more"), shot)
        // Two long ideas after a long day line: neither fits whole, so the row just counts them.
        val long = GiftsPageRules.page(
            view(occ("a", "Alexandra-Josephine Montgomery", 10, 31, 2019, kind = OccasionKind.ANNIVERSARY,
                ideas = listOf("A space Lego set with the rocket and launch pad", "A wooden castle with knights and a drawbridge"))), today,
        ).cardAt(1).rows.single().line
        assertTrue(long.length <= GiftsPageRules.ROW_CHARS, long)
        assertTrue(long.endsWith(" · 2 gift ideas") || long.endsWith("+1 more"), long)
        assertTrue("…" !in long, long)
        // Every row's line, whatever its ideas, stays within the two lines it's given.
        val many = GiftsPageRules.page(
            view(occ("a", "Theo", 10, 17, 2016, ideas = List(5) { "A really quite long gift idea number $it for Theo" })), today,
        ).cardAt(1).rows.single().line
        assertTrue(many.length <= GiftsPageRules.ROW_CHARS, many)
        assertTrue("…" !in many, many)
    }

    /** Found and fixing, week 8, A6: "Football boots, size 13, A bike helmet" read as three ideas. */
    @Test
    fun anIdeaWithACommaReadsAsOne() {
        val p = GiftsPageRules.page(view(occ("a", "Alex", 10, 17, ideas = listOf("Football boots, size 13", "A bike helmet"))), today)
        assertTrue(p.cardAt(1).rows.single().line.endsWith(" · Ideas: Football boots, size 13; A bike helmet"))
        assertEquals("Scarf, Book", GiftRules.ideaList(listOf("Scarf", " ", "Book ")))
        assertEquals("Football boots, size 13; A bike helmet", GiftRules.ideaList(listOf("Football boots, size 13", "A bike helmet")))
        assertEquals(
            "Order by Tuesday 27 October for delivery in time\nIdeas: Football boots, size 13; A bike helmet\nFrom Gifts",
            BoardFeedRules.giftNotes(today + 15, today, listOf("Football boots, size 13", "A bike helmet")),
        )
    }

    @Test
    fun comingUpIsTheNextTwoMonthsSoonestFirstWithWhatToDo() {
        val theo = CivilDate.toEpochDay(2026, 10, 17)
        val p = GiftsPageRules.page(
            view(occ("c", "Jo", 3, 1), occ("b", "Mum", 11, 3), occ("a", "Theo", 10, 17, sortedFor = theo)),
            today,
        )
        val coming = p.cardAt(0)
        assertEquals("Coming up", coming.title)
        assertEquals(listOf("Theo's birthday", "Mum's birthday"), coming.rows.map { it.name }) // Jo's is months off
        // Walk-through 2026-12-27 A11 (g23 3): sorted is said once, under the name; the right keeps the day.
        assertEquals(PeoplePageRules.dayWord(theo, today), coming.rows[0].whenText)
        assertEquals("Gift sorted", coming.rows[0].line)
        assertTrue(GiftsPageRules.SORTED_SAID_ONCE)
        assertTrue(coming.rows.none { "sorted" in it.whenText })
        assertEquals("3 Nov", coming.rows[1].whenText)
        assertTrue(coming.rows[1].line.startsWith("Order by "))
        val all = p.cardAt(1)
        assertEquals("Birthdays and anniversaries", all.title)
        assertEquals(3, all.count)
        assertNull(all.more)
        // A sorted gift two weeks out isn't one to sort.
        assertEquals(PageTile("All sorted", "for the next two weeks", false), p.tileAt(1))
    }

    @Test
    fun moreThanFiveOccasionsShowFiveWithSeeAll() {
        val many = (1..7).map { occ("o$it", "Person$it", 12, it) }.toTypedArray()
        val all = GiftsPageRules.page(view(*many), today).cardAt(1)
        assertEquals(7, all.count)
        assertEquals(5, all.rowCount)
        assertEquals("See all", all.more)
    }

    @Test
    fun emptySaysItOnceWithNoTilesOrCards() {
        // Walk-through 2026-11-22 A15: the blank page said it four ways ("Nothing entered yet…", three "No …" tiles,
        // Coming up's and the whole list's "+ Add …" lines); now only the header's one line and its button.
        val p = GiftsPageRules.page(GiftsView.EMPTY, today)
        assertTrue(GiftsPageRules.blank(GiftsView.EMPTY))
        assertTrue(!GiftsPageRules.showsTiles(GiftsView.EMPTY))
        assertEquals(0, p.tiles.size)
        assertEquals(0, p.cards.size)
        assertEquals(GiftRules.EMPTY_LINE, GiftsView.EMPTY.summary)
        assertTrue(GiftRules.EMPTY_LINE.startsWith("No birthdays or anniversaries yet."))
        assertTrue("+ Add" !in GiftRules.EMPTY_LINE && "Nothing entered" !in GiftRules.EMPTY_LINE)
        assertEquals("Add to Gifts", p.addTitle)
        assertEquals(GiftsPageRules.ADD_BIRTHDAY, p.addChoices.first().key)
        assertEquals("Add a birthday", GiftsPageRules.ADD_FIRST)
    }

    @Test
    fun aRowOpensItsOccasion() {
        val v = view(occ("a", "Theo", 10, 17))
        val key = GiftsPageRules.page(v, today).cardAt(0).rowAt(0).key
        assertEquals("gift:a", key)
        assertNotNull(GiftsPageRules.occasion(v, key))
        assertNull(GiftsPageRules.occasion(v, "gift:gone"))
        assertNull(GiftsPageRules.occasionId("person:a"))
    }

    @Test
    fun eachChangeInASheetSaysWhatChanged() {
        // Walk-through 2026-12-27 A8 (g23 2): an idea noted or Gift sorted left no line saying so.
        assertEquals("Noted for Alex's birthday: A bike helmet", GiftsPageRules.ideaNoted("Alex's birthday", " A bike helmet "))
        assertEquals("Took off Alex's birthday: A bike helmet", GiftsPageRules.ideaRemoved("Alex's birthday", "A bike helmet"))
        assertEquals("Gift sorted for Alex's birthday", GiftsPageRules.sortedLine("Alex's birthday", true))
        assertEquals("Not sorted yet: Alex's birthday", GiftsPageRules.sortedLine("Alex's birthday", false))
        val long = "A very long idea about a particular model of bike helmet with lights and a visor"
        assertTrue(GiftsPageRules.ideaNoted("Alex's birthday", long).endsWith("…"))
    }

    @Test
    fun anAnniversaryChoiceAddsItsWordOnlyWhenMissing() {
        assertEquals("Alex and Sam 3 May anniversary", GiftsPageRules.entry("anniversary", " Alex and Sam 3 May "))
        assertEquals("Wedding 20 Aug 2015", GiftsPageRules.entry("anniversary", "Wedding 20 Aug 2015"))
        assertEquals("Sam 14 Nov", GiftsPageRules.entry("birthday", "Sam 14 Nov"))
        val read = GiftRules.read(GiftsPageRules.entry("anniversary", "Wedding 20 Aug 2015"), 2026)
        assertEquals(OccasionKind.ANNIVERSARY, read?.kind)
        assertEquals(OccasionKind.ANNIVERSARY, GiftRules.read(GiftsPageRules.entry("anniversary", "Alex and Sam 3 May"), 2026)?.kind)
    }

    @Test
    fun theSecondNumberIsTheLitRowsOnComingUp() {
        // Found and fixing, week 5, A6: "3 gifts to sort soon" over Coming up 4; one is 16 days off, past two weeks.
        val p = GiftsPageRules.page(
            view(occ("a", "Priya", 10, 14), occ("b", "Theo", 10, 22), occ("c", "Sam", 10, 25), occ("d", "Rose", 10, 28)),
            today,
        )
        val coming = p.cardAt(0)
        assertEquals(4, coming.count)
        assertEquals(PageTile("3", "to sort, next two weeks", true), p.tileAt(1))
        assertEquals(3, coming.rows.count { it.lit })
        // The one too late for its delivery is counted, the most urgent.
        assertTrue(coming.rows[0].line.startsWith("Too late for 3 days' delivery"))
        assertTrue(coming.rows[0].lit)
    }

    @Test
    fun theFirstTileAloneSaysWhatsNext() {
        // Walk-through 2026-12-20 A9 (g19 12): "Next: Theo's birthday · Sat 17 Oct" under the title said the first tile
        // again; the apps draw the summary only on a blank page now.
        val v = view(occ("a", "Theo", 10, 17))
        assertTrue(v.summary.startsWith("Next: "))
        assertTrue(!GiftsPageRules.showsSummary(v))
        assertTrue(GiftsPageRules.showsSummary(GiftsView.EMPTY))
        assertEquals(3, GiftsPageRules.page(v, today).tiles.size)
    }
}
