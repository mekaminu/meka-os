package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Every page under Ask in one shape, slice 16: Ask → Trips as the page shape. */
class TripsPageTest {
    private fun d(m: Int, day: Int, y: Int = 2026) = CivilDate.toEpochDay(y, m, day)
    private val today = d(11, 9)

    private fun bk(id: String, kind: BookingKind, title: String, day: Long, end: Long? = null, minute: Int? = null, ref: String? = null) =
        TripBooking(id, "b", kind, title, day, end, minute, ref, 0)

    private val bcn = TripItem(
        "b", "Barcelona", d(11, 14), d(11, 18), 0,
        bookings = listOf(
            bk("f1", BookingKind.FLIGHT, "Flight BA478", d(11, 14), minute = 7 * 60 + 40, ref = "ABC123"),
            bk("h1", BookingKind.STAY, "Hotel Arts", d(11, 14), end = d(11, 18)),
            bk("f2", BookingKind.FLIGHT, "Flight BA479", d(11, 18), minute = 18 * 60 + 20),
        ),
    )
    private val rome = TripItem("r", "Rome", d(3, 1), d(3, 5), 0)
    private val docs = listOf(
        DocumentItem("1", "Alex passport", DocKind.PASSPORT, d(5, 1, 2030), 0),
        DocumentItem("2", "GHIC", DocKind.HEALTH_CARD, d(11, 16), 0),
    )

    private fun page(trips: List<TripItem>, on: Long = today, withDocs: List<DocumentItem>? = docs) =
        TripsPageRules.page(TripRules.view(trips, on, withDocs), on)

    @Test
    fun noTripsSaysItOnceWithNoTilesCardsOrNote() {
        // Walk-through 2026-11-22 A15: the blank page said it three ways (its summary, the tile "No trips coming up",
        // Your trips' line naming "+ Add"); now only the header's one line and its button.
        val v = TripRules.view(emptyList(), today, docs)
        val p = TripsPageRules.page(v, today)
        assertTrue(TripsPageRules.blank(v))
        assertFalse(TripsPageRules.showsTiles(v))
        assertEquals(0, p.tileCount)
        assertEquals(0, p.cards.size)
        assertEquals(TripRules.EMPTY_LINE, v.summary)
        assertTrue(v.summary.startsWith("No trips yet."))
        assertFalse("+ Add" in v.summary)
        assertEquals("Add a trip", TripsPageRules.ADD_FIRST)
        assertEquals(listOf("A trip", "A booking"), p.addChoices.map { it.label })
        // One trip brings the tiles and Your trips back.
        val one = TripRules.view(listOf(bcn), today, docs)
        assertFalse(TripsPageRules.blank(one))
        assertEquals(3, TripsPageRules.page(one, today).tileCount)
    }

    @Test
    fun onlyPastTripsIsNotBlankAndSaysNothingIsComing() {
        val p = page(listOf(rome))
        assertFalse(TripsPageRules.blank(TripRules.view(listOf(rome), today, docs)))
        assertEquals(3, p.tileCount)
        assertEquals("No trips", p.tileAt(0).number)
        // Week 10 A10: the tile says none are coming; no empty Your trips card under it.
        assertEquals(listOf(TripsPageRules.PAST), p.cards.map { it.key })
    }

    @Test
    fun aTileThatSaysNoneHasNoEmptyCardUnderIt() {
        // Walk-through 2026-12-01 A17 (g6e 8) left a card saying only what to tap; walk-through 2026-12-27 A10 (g21 7):
        // "None booked for Seville" still sat over an empty "Booked for Seville" card. The tile says it once and + Add is
        // the way in, so the card is left out. Travel documents keeps its card: it points to Settings → Vault.
        val soon = rome.copy(startDay = d(11, 20), endDay = d(11, 22))
        val p = page(listOf(soon), withDocs = emptyList())
        assertEquals(PageTile("None", "booked for Rome", false), p.tileAt(1))
        assertEquals(PageTile("No", "travel documents", false), p.tileAt(2))
        assertTrue(p.cards.none { it.key == TripsPageRules.BOOKED })
        assertTrue(p.cards.all { it.rows.isNotEmpty() || it.key == TripsPageRules.DOCS })
        val docsCard = p.cards.firstOrNull { it.key == TripsPageRules.DOCS }
        if (docsCard != null) assertEquals("Add passports and travel cards in Settings → Vault.", docsCard.empty)
        assertTrue(TripsPageRules.bookedCardLeftOut(TripRules.view(listOf(soon), today, docs).rows.single()))
        // Only past trips: "No trips · coming up" and no empty Your trips card.
        val past = page(listOf(rome))
        assertEquals(PageTile("No trips", "coming up", false), past.tileAt(0))
        assertTrue(past.cards.none { it.key == TripsPageRules.TRIPS })
        // A booking in brings the card back with its row.
        val booked = page(listOf(bcn))
        assertTrue(booked.cards.any { it.key == TripsPageRules.BOOKED && it.rows.isNotEmpty() })
    }

    @Test
    fun aTripToComeShowsHowSoonItsBookingsAndDocuments() {
        val p = page(listOf(bcn))
        assertEquals("5 days", p.tileAt(0).number)
        assertEquals("to Barcelona", p.tileAt(0).label)
        assertTrue(p.tileAt(0).lit)
        assertEquals("3", p.tileAt(1).number)
        assertEquals("bookings for Barcelona", p.tileAt(1).label)
        // The GHIC runs out during the trip: one to check, in brass.
        assertEquals("1", p.tileAt(2).number)
        assertTrue(p.tileAt(2).lit)
        assertEquals(listOf(TripsPageRules.TRIPS, TripsPageRules.BOOKED, TripsPageRules.DOCS), p.cards.map { it.key })
        assertEquals("Booked for Barcelona", p.cardAt(1).title)
        val trip = p.cardAt(0).rowAt(0)
        assertEquals("trip:b", trip.key)
        assertEquals("5 days", trip.whenText)
        assertTrue(trip.lit)
        assertTrue(trip.line.length <= TripsPageRules.SHORT_LINE)
        // Each booking line a row in the timeline's order (a day's untimed first), the check-out its own, a time on
        // the right when there is one.
        val booked = p.cardAt(1).rows
        assertEquals(listOf("Hotel Arts", "Flight BA478", "Check out · Hotel Arts", "Flight BA479"), booked.map { it.name })
        assertEquals("", booked[0].whenText)
        assertEquals("07:40", booked[1].whenText)
        val gh = p.cardAt(2).rows.first { it.name == "Your GHIC" }
        assertEquals(TripsPageRules.CHECK, gh.whenText)
        assertTrue(gh.lit)
    }

    @Test
    fun theDocumentsTileSaysTheyLastTheTripNeverAllSet() {
        // Walk-through 2026-12-06 A9 (g10a 2): "All set · travel documents" read as packed beside Trip lists'
        // "Documents 1 of 3" for the same trip; the tile now says what it checked, that they're valid for the trip.
        val lasting = listOf(
            DocumentItem("1", "Alex passport", DocKind.PASSPORT, d(5, 1, 2030), 0),
            DocumentItem("2", "Passport", DocKind.PASSPORT, d(6, 1, 2031), 0),
            DocumentItem("3", "GHIC", DocKind.HEALTH_CARD, d(1, 1, 2029), 0),
        )
        val all = page(listOf(bcn), withDocs = lasting).tileAt(2)
        assertEquals(PageTile("All 3", "documents last the trip", false), all)
        val one = page(listOf(bcn), withDocs = lasting.take(1)).tileAt(2)
        assertEquals(PageTile("Valid", "for the whole trip", false), one)
        // One with no expiry date can't be said to last: the count says how many do.
        val undated = lasting.take(2) + DocumentItem("4", "GHIC", DocKind.HEALTH_CARD, null, 0)
        assertEquals(PageTile("2 of 3", "documents last the trip", false), page(listOf(bcn), withDocs = undated).tileAt(2))
        val none = listOf(DocumentItem("4", "GHIC", DocKind.HEALTH_CARD, null, 0))
        assertEquals(PageTile("No expiry", "dates to go by", false), page(listOf(bcn), withDocs = none).tileAt(2))
        listOf(all, one).forEach { assertFalse(it.number.contains("set", ignoreCase = true)) }
    }

    @Test
    fun onATripTheFirstNumberSaysWhichDayAndBookedStartsToday() {
        val on = d(11, 16)
        val p = page(listOf(bcn), on)
        assertEquals("Day 3 of 5", p.tileAt(0).number)
        assertEquals("in Barcelona", p.tileAt(0).label)
        val booked = p.cardAt(1).rows.map { it.name }
        assertFalse("Flight BA478" in booked)
        assertTrue("Flight BA479" in booked)
    }

    @Test
    fun noVaultReadMeansNoDocumentsCardAndPastTripsHaveTheirOwn() {
        val p = page(listOf(bcn, rome), withDocs = null)
        assertEquals(listOf(TripsPageRules.TRIPS, TripsPageRules.BOOKED, TripsPageRules.PAST), p.cards.map { it.key })
        assertEquals("No", p.tileAt(2).number)
        assertTrue(p.tiles.all(LifePageRules::readsWhole))
        assertEquals("Rome", p.cardAt(2).rowAt(0).name)
        assertEquals("trip:r", p.cardAt(2).rowAt(0).key)
    }

    @Test
    fun rowsKeysOpenTheirThingUntilItGoes() {
        val v = TripRules.view(listOf(bcn, rome), today, docs)
        assertEquals("Barcelona", TripsPageRules.trip(v, "trip:b")?.name)
        assertEquals("Rome", TripsPageRules.trip(v, "trip:r")?.name)
        val key = TripsPageRules.bookingKey("bk-f1")
        assertEquals("f1", TripsPageRules.booking(v, key)?.bookingId)
        assertEquals("Barcelona", TripsPageRules.bookingTrip(v, key)?.name)
        assertEquals(d(11, 14), TripsPageRules.bookingDay(v, key)?.epochDay)
        assertEquals("Flight BA478", TripsPageRules.sheetTitle(v, key, today))
        assertNotNull(TripsPageRules.doc(v, "doc:2", today))
        val gone = TripRules.view(listOf(bcn.copy(bookings = bcn.bookings.drop(1))), today, docs)
        assertNull(TripsPageRules.booking(gone, key))
        assertNull(TripsPageRules.trip(gone, "trip:r"))
        assertEquals(TripsPageRules.TITLE, TripsPageRules.sheetTitle(gone, key, today))
    }

    @Test
    fun fiveRowsAThenSeeAll() {
        val many = (1..7).map { TripItem("t$it", "Trip $it", d(12, it * 2), d(12, it * 2 + 1), 0) }
        val c = page(many).cardAt(0)
        assertEquals(5, c.rowCount)
        assertEquals(7, c.count)
        assertEquals(LifePageRules.SEE_ALL, c.more)
        assertEquals(7, TripsPageRules.allRows(TripRules.view(many, today), TripsPageRules.TRIPS, today).size)
    }

    @Test
    fun aLongLineKeepsWholePartsThatFit() {
        assertEquals("Sat 14 – Wed 18 Nov · 5 days", TripsPageRules.shortLine("Sat 14 – Wed 18 Nov · 5 days · 3 bookings").replace(LifeTileRules.GLUE[0], ' '))
        val cut = TripsPageRules.shortLine("A very long single part that has no dots at all in it anywhere")
        assertTrue(cut.endsWith("…"))
        assertTrue(cut.length <= TripsPageRules.SHORT_LINE)
    }

    @Test
    fun aTripWeeksAwayCountsDownInTheTilesUnit() {
        // Walk-through 2026-11-22 A22: the tile said "3 wks to Barcelona" beside its row's "In 24 days".
        val away = bcn.copy(startDay = today + 24, endDay = today + 28)
        val p = page(listOf(away, rome))
        assertEquals("3 wks", p.tileAt(0).number)
        val rows = p.cardAt(0).rows
        assertEquals(p.tileAt(0).number, rows.first { it.key == "trip:b" }.whenText)
        // Every trip to come in the one unit; none in the trip's own "In N days".
        assertTrue(rows.none { it.whenText.startsWith("In ") })
        // On the trip the row keeps its own words.
        val on = page(listOf(bcn), d(11, 16)).cardAt(0).rowAt(0)
        assertEquals("Day 3 of 5", on.whenText)
    }

    /** Found and fixing, week 7, A15: "Next: Barcelona · Sat 14 Nov · 5 days" sat over the tile "5 days to Barcelona". */
    @Test
    fun theTilesAreTheNumbersSoNoLineRepeatsThemUnderTheHeader() {
        val v = TripRules.view(listOf(bcn), today, docs)
        assertTrue(TripsPageRules.showsTiles(v))
        assertNull(TripsPageRules.headerLine(v))
        // On the trip, and with only past trips, the tiles say it too.
        assertNull(TripsPageRules.headerLine(TripRules.view(listOf(bcn), d(11, 16), docs)))
        assertNull(TripsPageRules.headerLine(TripRules.view(listOf(rome), today, docs)))
        // A blank page says its one line in its raised card, not under the header.
        assertNull(TripsPageRules.headerLine(TripRules.view(emptyList(), today, docs)))
    }

    /**
     * Found and fixing week 9, A12 (g19 10): the typed-times note is the ⓘ's second paragraph, never a footer under the
     * cards; the whole ⓘ stays within the help's limit, on a blank page and a full one alike.
     */
    @Test
    fun theTypedTimesNoteIsBehindTheInfo() {
        val info = TripsPageRules.info
        val (what, times) = info.split(LifePageRules.PARAGRAPH)
        assertEquals(TripsPageRules.INFO, what)
        assertEquals(TripRules.NOTE, times)
        assertTrue(times.startsWith("Times as on your tickets"))
        assertTrue(LifePageRules.words(info) <= LifePageRules.INFO_MAX_WORDS, "${LifePageRules.words(info)} words")
        assertEquals(info, TripsPageRules.page(TripRules.view(emptyList(), today, docs), today).info)
        assertEquals(info, page(listOf(bcn)).info)
    }
}
