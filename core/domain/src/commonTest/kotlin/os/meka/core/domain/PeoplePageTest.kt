package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Every page under Ask in one shape, slice 2: People's three numbers, Coming up and Everyone, and + Add's field. */
class PeoplePageTest {
    private val hour = 3_600_000L
    private val cal = LocalCalendar.fixedOffset(hour)
    private val today = CivilDate.toEpochDay(2026, 10, 12) // Mon 12 Oct 2026
    private val now = cal.toEpochMs(today, 15 * 60)

    private fun promise(id: String, title: String, to: String?, state: DueState = DueState.LATER) =
        PromiseItem(id, title, to, null, 0, null, state, "$to · by Thu 15 Oct", false)

    private fun waiting(id: String, title: String, who: String?, state: DueState = DueState.NONE) =
        WaitingItem(id, title, who, null, 0, null, null, state, "$who · since Sat 10 Oct", false)

    private fun birthday(person: String, m: Int, d: Int, year: Int = 0) =
        Occasion("o-$person", person, OccasionKind.BIRTHDAY, m, d, year, 3, 0, 0)

    private fun view(contacts: List<ContactSeen> = emptyList()) = PeopleRules.view(
        promises = listOf(promise("p1", "Fix the bike", "Theo"), promise("p2", "Lift to football", "Sam", DueState.DUE)),
        waiting = listOf(waiting("w1", "The drill back", "Alex")),
        occasions = listOf(birthday("Theo", 10, 17, 2016), birthday("Mum", 11, 3, 1966), birthday("Jo", 3, 1)),
        contacts = contacts, today = today, nowMs = now, cal = cal,
    )

    @Test
    fun threeNumbersTheNextBirthdayWhatsDueAndHowMany() {
        val p = PeoplePageRules.page(view(), today)
        assertEquals("People", p.title)
        assertEquals(3, p.tileCount)
        assertEquals(PageTile("Sat", "Theo's birthday", true), p.tileAt(0))
        assertEquals(PageTile("1", "due or to chase", true), p.tileAt(1))
        assertEquals(PageTile("5", "people", false), p.tileAt(2))
        assertEquals(listOf("birthday", "promise", "waiting"), p.addChoices.map { it.key })
    }

    @Test
    fun comingUpIsWhatsDueThenBirthdaysInTheMonthSoonestFirst() {
        val p = PeoplePageRules.page(view(), today)
        val coming = p.cardAt(0)
        assertEquals("Coming up", coming.title)
        assertEquals(listOf("Sam", "Theo", "Mum"), coming.rows.map { it.name }) // Jo's birthday is months off
        assertEquals("due", coming.rows[0].whenText)
        assertTrue(coming.rows[0].lit)
        assertEquals("You promised 1, 1 due", coming.rows[0].line)
        assertEquals("Birthday · turns 10", coming.rows[1].line)
        assertEquals("Sat", coming.rows[1].whenText)
        assertEquals("3 Nov", coming.rows[2].whenText)
        assertFalse(coming.rows[2].lit) // three weeks off: not brass
        assertNull(coming.more)
    }

    @Test
    fun aRowWithOnlySomethingToChaseSaysChaseNotDue() {
        // Walk-through 2026-12-06 A9 (g10b 1): Taylor's chase read "due" beside Casey's promise due.
        val v = PeopleRules.view(
            promises = listOf(promise("p2", "Lift to football", "Sam", DueState.DUE)),
            waiting = listOf(waiting("w1", "The drill back", "Alex", DueState.DUE)),
            occasions = emptyList(), contacts = emptyList(), today = today, nowMs = now, cal = cal,
        )
        val rows = PeoplePageRules.page(v, today).cardAt(0).rows.associateBy { it.name }
        assertEquals("due", rows.getValue("Sam").whenText)
        assertEquals("chase", rows.getValue("Alex").whenText)
        assertTrue(rows.getValue("Alex").lit)
        // Someone owed a promise and owing him something keeps "due": the promise is his to keep.
        val both = PeopleRules.view(
            promises = listOf(promise("p3", "Return the book", "Alex", DueState.DUE)),
            waiting = listOf(waiting("w1", "The drill back", "Alex", DueState.DUE)),
            occasions = emptyList(), contacts = emptyList(), today = today, nowMs = now, cal = cal,
        )
        assertEquals("due", PeoplePageRules.page(both, today).cardAt(0).rows.single().whenText)
    }

    @Test
    fun everyoneShowsTheLastContactElseWhatsOwedAndSeeAllPastFive() {
        val seen = listOf(ContactSeen("Alex", now - hour, CaptureApp.WHATSAPP, false))
        val p = PeoplePageRules.page(view(seen), today)
        val all = p.cardAt(1)
        assertEquals(5, all.count)
        assertTrue(all.rows.first { it.name == "Alex" }.line.startsWith("Last message"))
        assertEquals("You promised 1", all.rows.first { it.name == "Theo" }.line)
        assertEquals(PeoplePageRules.rowKey("theo"), all.rows.first { it.name == "Theo" }.key)
        assertEquals("Theo", PeoplePageRules.person(view(), "person:theo")?.name)
        assertNull(all.more)
        val many = PeopleRules.view(
            (1..7).map { promise("p$it", "Thing", "Person $it") }, emptyList(), emptyList(), emptyList(), today, now, cal,
        )
        val big = PeoplePageRules.page(many, today).cardAt(1)
        assertEquals(7, big.count)
        assertEquals(5, big.rowCount)
        assertEquals("See all", big.more)
    }

    @Test
    fun aBlankPageSaysItOnceInOneCardWithItsOneButton() {
        // Found and fixing, week 10, A10 (g22 4): the header line, the tiles and both cards' "… show here" said it three times.
        assertTrue(PeoplePageRules.blank(PeopleView.EMPTY))
        val p = PeoplePageRules.page(PeopleView.EMPTY, today)
        assertTrue(p.tiles.isEmpty())
        assertTrue(p.cards.isEmpty())
        assertEquals(3, p.addChoiceCount)
        assertEquals(PeoplePageRules.ADD_TITLE, PeoplePageRules.ADD_FIRST)
        assertNull(PeoplePageRules.headerLine(PeopleView.EMPTY))
        assertFalse(LifePageRules.addShown(PeoplePageRules.blank(PeopleView.EMPTY)))
        assertTrue(LifePageRules.words(PeoplePageRules.BLANK_LINE) <= LifePageRules.NOTE_MAX_WORDS)
        assertFalse(PeoplePageRules.blank(view()))
        assertEquals(2, PeoplePageRules.page(view(), today).cardCount)
    }

    @Test
    fun aBirthdayTodayTomorrowOrNextWeekReadsPlainly() {
        assertEquals("Today", PeoplePageRules.dayWord(today, today))
        assertEquals("Tomorrow", PeoplePageRules.dayWord(today + 1, today))
        assertEquals("Fri", PeoplePageRules.dayWord(today + 4, today))
        assertEquals("19 Oct", PeoplePageRules.dayWord(today + 7, today))
    }

    @Test
    fun addsFieldReadsWhoAndWhat() {
        assertEquals(PeoplePageRules.Owed("Sam", "Fix his bike"), PeoplePageRules.readOwed("  Sam:   fix his bike "))
        assertEquals(PeoplePageRules.Owed(null, "Return the books"), PeoplePageRules.readOwed("return the books"))
        assertNull(PeoplePageRules.readOwed("Sam:  "))
        assertNull(PeoplePageRules.readOwed("   "))
        assertEquals("Added your promise to Sam: Fix his bike", PeoplePageRules.addedLine("promise", PeoplePageRules.Owed("Sam", "Fix his bike")))
        assertEquals("Added to Waiting for: The drill back, from Alex", PeoplePageRules.addedLine("waiting", PeoplePageRules.Owed("Alex", "The drill back")))
        assertEquals("Added your promise: Tidy up", PeoplePageRules.addedLine("promise", PeoplePageRules.Owed(null, "Tidy up")))
    }

    /** Week 8 A8: Kept took a promise off a person's sheet with no trace; now the page says so, with Undo. */
    @Test
    fun keptSaysWhichPromiseLeft() {
        assertEquals("Kept your promise to Casey: Return the drill", PeoplePageRules.keptLine("Casey", "Return the drill"))
        assertEquals("Kept your promise: Tidy up", PeoplePageRules.keptLine(null, "Tidy up"))
        assertTrue(PeoplePageRules.KEPT != PeoplePageRules.ADD_PROMISE && PeoplePageRules.KEPT != PeoplePageRules.ADD_WAITING)
    }

    /** Found and fixing, week 7, A15: "4 people · 1 promise due" sat over the tiles "4 people" and "1 due or to chase". */
    @Test
    fun theTilesAreTheNumbersSoNoLineRepeatsThemUnderTheHeader() {
        val v = view()
        assertTrue(v.rows.isNotEmpty())
        assertNull(PeoplePageRules.headerLine(v))
        // With no one yet the blank card says it, so no line goes under the header either (week 10 A10).
        assertNull(PeoplePageRules.headerLine(PeopleView.EMPTY))
    }
}
