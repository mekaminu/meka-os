package os.meka.core.domain

import os.meka.core.sync.FieldValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Travel mode, bookings from email: what a confirmation says, the trip it's offered on, and what never asks. */
class MailBookingTest {
    private val got = CivilDate.toEpochDay(2026, 10, 14)
    private fun nov(d: Int) = CivilDate.toEpochDay(2026, 11, d)
    private fun read(subject: String?, preview: String? = null, name: String? = null, address: String? = "no-reply@travelco.example") =
        MailBookingRules.read(name, address, subject, preview, got)

    @Test
    fun aFlightWithItsReturnIsTwoLegs() {
        val legs = read(
            "Your booking confirmation ABC123",
            "Flight BA0478 London Heathrow to Barcelona Sat 14 Nov 2026 07:40. Return flight BA0479 Wed 18 Nov 2026 at 18:20.", "British Airways",
        )
        assertEquals(
            listOf(
                MailBooking(BookingKind.FLIGHT, "Flight BA478", nov(14), null, 7 * 60 + 40, "ABC123"),
                MailBooking(BookingKind.FLIGHT, "Flight BA479", nov(18), null, 18 * 60 + 20, "ABC123"),
            ),
            legs,
        )
        assertEquals(2, legs.map { MailBookingRules.findId("a", it) }.toSet().size)
    }

    @Test
    fun withoutANumberItIsNamedByWhereItGoes() {
        val f = read("Booking reference: K2ABCD", "Booked on 14 October 2026. Your flight to Lisbon departs 14/11/2026 at 6:05am", "easyJet").single()
        assertEquals("Flight to Lisbon", f.title)
        assertEquals(nov(14), f.day)
        assertEquals(6 * 60 + 5, f.minute)
        assertEquals("K2ABCD", f.ref)
        val t = read("Your tickets to Manchester Piccadilly", "Booking confirmed. 16 Nov, 13:05 from London Euston", "Trainline").single()
        assertEquals(BookingKind.TRAIN, t.kind)
        assertEquals("Train to Manchester Piccadilly", t.title)
        assertEquals(nov(16) to 13 * 60 + 5, t.day to t.minute)
    }

    @Test
    fun aStayHasItsTwoDaysNameAndPlace() {
        val s = read(
            "Your booking is confirmed at Hotel Miramar",
            "Confirmation number: 4471220981. Hotel Miramar, Barcelona. Check-in Saturday 14 November 2026 (from 15:00) Check-out Wednesday 18 November 2026. Free cancellation until 10 November 2026",
        ).single()
        assertEquals(MailBooking(BookingKind.STAY, "Hotel Miramar", nov(14), nov(18), null, "4471220981", "Barcelona"), s)
        val a = read("Reservation confirmed for Lisbon", "Check-in Sat, Nov 14 · Check-out Wed, Nov 18", "Airbnb").single()
        assertEquals("Stay in Lisbon", a.title)
        assertEquals(nov(14) to nov(18), a.day to a.endDay)
        val r = read("Booking confirmed: The Grange Hotel", "14–18 Nov, 2 adults").single()
        assertEquals(nov(14) to nov(18), r.day to r.endDay)
        assertEquals("Grange Hotel", r.title)
        assertNull(r.place)
        val c = read("Your stay is confirmed", "The Grange Hotel Check-in 14 Nov Check-out 18 Nov").single()
        assertEquals("Grange Hotel", c.title)
    }

    @Test
    fun aHireCarIsNamedByItsCompany() {
        val c = read("Your car hire booking is confirmed", "Pick-up 14 Nov 10:00, drop-off 18 Nov 10:00", "Hertz").single()
        assertEquals("Car hire with Hertz", c.title)
        assertEquals(nov(14) to nov(18), c.day to c.endDay)
    }

    @Test
    fun whatIsntABookingToComeReadsAsNothing() {
        assertTrue(read("Your booking has been cancelled", "Flight BA478 on 14 Nov 2026").isEmpty())
        assertTrue(read("Complete your booking", "Your flight to Lisbon 14 Nov is waiting").isEmpty())
        assertTrue(read("Flights to Lisbon from £29", "Fly 14 Nov").isEmpty())
        assertTrue(read("Booking confirmed", "Flight BA478, see your account for dates").isEmpty())
        assertTrue(read("Booking confirmed: flight BA478", "Departed 1 Oct 2026").isEmpty())
        assertTrue(read("Your table booking is confirmed", "Dinner for two, 14 Nov 19:30").isEmpty())
        assertTrue(read("How was your stay?", "Booking reference ABC123, 14 Nov").isEmpty())
        assertTrue(read(null, null).isEmpty())
    }

    @Test
    fun aReferenceIsNeverAWordOrAYear() {
        assertEquals("ABC123", MailBookingRules.refIn("Booking reference number is: ABC123."))
        assertEquals("XKQPLM", MailBookingRules.refIn("PNR XKQPLM"))
        assertNull(MailBookingRules.refIn("Booking confirmed for your trip"))
        assertNull(MailBookingRules.refIn("booking 2026"))
    }

    // ---- On his trips ----

    private val trip = TripItem("t1", "Barcelona", nov(14), nov(18), 0)
    private fun find(b: MailBooking, id: String = "f", state: MailFindState = MailFindState.OPEN): MailFind =
        MailRenewalRules.read(id, MailBookingRules.serverFields(b, "Personal", "Your booking", got) + (MailFindFields.STATE to FieldValue.Text(state.name)))!!

    private val flight = MailBooking(BookingKind.FLIGHT, "Flight BA478", nov(14), null, 460, "ABC123")
    private val stay = MailBooking(BookingKind.STAY, "Hotel Miramar", nov(14), nov(18), null, "4471", "Barcelona")

    @Test
    fun aBookingIsOfferedOnlyOnTheTripItFallsOn() {
        val f = find(flight)
        assertTrue(MailBookingRules.showable(f, listOf(trip), got))
        // No trip covers it: a day's ticket never asks.
        assertTrue(!MailBookingRules.showable(f, emptyList(), got))
        assertTrue(!MailBookingRules.showable(find(flight, state = MailFindState.DISMISSED), listOf(trip), got))
        assertTrue(!MailBookingRules.showable(f, listOf(trip), nov(15)))
        val typed = TripBooking("b", "t1", BookingKind.FLIGHT, "Flight to Barcelona", nov(14), null, 460, "abc123", 0)
        assertTrue(!MailBookingRules.showable(f, listOf(trip.copy(bookings = listOf(typed))), got))
        assertTrue(MailBookingRules.showable(f, listOf(trip.copy(bookings = listOf(typed.copy(day = nov(18))))), got))
        val row = MailBookingRules.row(f, listOf(trip), got)
        assertEquals("Flight BA478", row.title)
        assertEquals("Sat 14 Nov 07:40 · ref\u00A0ABC123 · for Barcelona", row.line)
        assertEquals("Add" to "Add Flight BA478 to Barcelona", row.addLabel to row.addSpoken)
    }

    @Test
    fun aStayInAKnownPlaceCanStartItsTrip() {
        val f = find(stay)
        assertEquals(TripEntry("Barcelona", nov(14), nov(18)), MailBookingRules.newTrip(f))
        assertNull(MailBookingRules.newTrip(find(stay.copy(place = null))))
        assertNull(MailBookingRules.newTrip(find(flight)))
        val row = MailBookingRules.row(f, emptyList(), got)
        assertEquals("Start trip", row.addLabel)
        assertTrue(row.line.endsWith("ref\u00A04471 · starts a trip to Barcelona"), row.line)
        assertTrue(!MailBookingRules.showable(f, listOf(trip.copy(bookings = listOf(TripBooking("b", "t1", BookingKind.STAY, "Our hotel", nov(14), nov(18), null, null, 0)))), got))
    }

    @Test
    fun theCardNamesWhatItHolds() {
        val cal = LocalCalendar.UTC
        val now = cal.toEpochMs(got, 600)
        val card = MailRenewalRules.card(listOf(find(flight, "a"), find(stay, "b")), emptyList(), now, cal, trips = listOf(trip))!!
        assertEquals(MailBookingRules.TITLE, card.title)
        assertEquals("2 bookings for your trips · nothing goes on until you tap", card.headline)
        assertNull(MailRenewalRules.card(listOf(find(flight)), emptyList(), now, cal))
        // Needs you never counts a flight as a renewal.
        assertEquals(0 to 2, card.renewalRows to card.otherRows)
        val G = NeedsYouGroupRules
        assertEquals("3 mail · 2 to add", G.subtitle(0, 0, 0, 3, 0, 0, 0, card.otherRows))
        val head = G.head(NeedsYouGroup.RENEWALS, 2, "", open = true)
        assertEquals("Found in your mail", G.named(head, card).title)
        assertEquals("Found in your mail, 2. Open.", G.named(head, card).spoken)
        val renewals = card.copy(rows = card.rows.map { it.copy(renewal = true) })
        assertEquals(head, G.named(head, renewals))
        assertEquals(head, G.named(head, null))
        assertEquals("Still waiting on you: 1 renewal · 2 to add from your mail", NeedsYouStackRules.captionBeside(0, 1, 0, 2))
    }

    // ---- Slice 2: read whole, and cancelled ----

    private fun whole(subject: String?, body: String, preview: String? = null, name: String? = null): MailBookingWhole {
        assertTrue(MailBookingRules.needsWhole(name, "no-reply@travelco.example", subject, preview, got))
        return MailBookingRules.readWhole(name, "no-reply@travelco.example", subject, preview, body, got)
    }

    @Test
    fun onlyAConfirmationThatNamesNoDayIsReadWhole() {
        fun needs(s: String, p: String? = null) = MailBookingRules.needsWhole(null, "no-reply@travelco.example", s, p, got)
        assertTrue(needs("Your flight booking is confirmed", "Thank you for booking with us"))
        assertTrue(!needs("Your flight booking is confirmed", "BA478 Sat 14 Nov 2026 07:40"))
        assertTrue(!needs("Your table booking is confirmed", "See you soon"))
        assertTrue(!needs("Flights from £29", "Book now"))
        assertTrue(!needs("Complete your flight booking"))
        assertTrue(needs("Your booking has been cancelled"))
        assertTrue(!needs("Your booking ABC123 has been cancelled"))
    }

    @Test
    fun aFlightIsReadFromTheWholeEmail() {
        val legs = whole(
            "Your flight booking is confirmed",
            """
            Thank you for booking with us. Booked on 14 October 2026.
            Booking reference
            ABC123
            LONDON to BARCELONA
            Outbound flight BA0478
            Sat 14-Nov-2026 07:40
            Return flight BA0479
            Wed 18-Nov-2026 18:20
            Free cancellation until 1 November 2026.
            Offer: flights to Rome, pay by 30 October 2026.
            """.trimIndent(),
            name = "British Airways",
        ).legs
        assertEquals(
            listOf(
                MailBooking(BookingKind.FLIGHT, "Flight BA478", nov(14), null, 7 * 60 + 40, "ABC123"),
                MailBooking(BookingKind.FLIGHT, "Flight BA479", nov(18), null, 18 * 60 + 20, "ABC123"),
            ),
            legs,
        )
    }

    @Test
    fun aStayIsReadFromTheWholeEmailPastTheDaysThatArentIts() {
        val s = whole(
            "Booking confirmed: Hotel Miramar",
            "Hello Alex,\nYou can cancel for free until 23:59 on 10 November 2026.\nConfirmation number: 4471220981\n" +
                "Hotel Miramar, Barcelona\nCheck-in\nSaturday 14 November 2026\nfrom 15:00\nCheck-out\nWednesday 18 November 2026\nPayment due 1 December 2026",
        ).legs.single()
        assertEquals(MailBooking(BookingKind.STAY, "Hotel Miramar", nov(14), nov(18), null, "4471220981", "Barcelona"), s)
        // Both headings, then both days.
        val a = whole("Reservation confirmed for Lisbon", "Check-in Checkout\nSat, Nov 14 Wed, Nov 18", name = "Airbnb").legs.single()
        assertEquals(nov(14) to nov(18), a.day to a.endDay)
    }

    @Test
    fun aWholeEmailWithNoDayOfTravelReadsAsNothing() {
        val t = "Your flight booking is confirmed"
        assertTrue(whole(t, "See your account for your flights.\nInsurance offer valid until 20 November 2026.").legs.isEmpty(), "an offer's day")
        assertTrue(whole(t, "Booked on 14 October 2026. Payment due 1 November 2026.").legs.isEmpty(), "a payment's day")
        assertTrue(whole(t, "Your booking has since been changed. Your flight on 14 November 2026 has been cancelled.").legs.isEmpty(), "a cancelled flight's day")
        assertTrue(whole(t, "").legs.isEmpty(), "no words")
        // The terms' "if" isn't a cancellation.
        assertEquals(nov(14), whole(t, "Departs 14 November 2026 07:40.\nIf your flight is cancelled we will tell you.").legs.single().day)
    }

    private fun cancel(subject: String?, preview: String? = null, body: String? = null) =
        MailBookingRules.cancelled(null, "no-reply@travelco.example", subject, preview, got, body)

    @Test
    fun onlyAnEmailThatSaysSoCancels() {
        assertEquals("ABC123", cancel("Your booking ABC123 has been cancelled")?.ref)
        assertEquals("ABC123", cancel("Booking cancelled: ABC123")?.ref)
        assertEquals("ABC123", cancel("Cancellation of your booking", "Booking reference ABC123")?.ref)
        assertEquals("ABC123", cancel("You’ve cancelled your reservation", body = "Reference: ABC123")?.ref)
        assertNull(cancel("Your booking is confirmed", "Free cancellation until 10 Nov"))
        assertNull(cancel("Your booking is confirmed", "If your flight is cancelled, we will tell you"))
        assertNull(cancel("Your booking can be cancelled online"))
        assertNull(cancel("Your booking has not been cancelled"))
        assertNull(cancel(null))
        // An earlier booking word doesn't hide the one that was cancelled; up to four words may stand between, in one sentence.
        val earlier = "Your booking has since been changed."
        assertTrue(cancel("$earlier Your flight on 14 November 2026 has been cancelled") != null, "after an earlier booking word")
        assertTrue(cancel("$earlier Your car hire was cancelled") != null, "car hire")
        assertNull(cancel("Your flight from London to Barcelona on Saturday has been cancelled"), "six words between")
        assertNull(cancel("Your booking is safe. The concert has been cancelled"), "another sentence")
    }

    @Test
    fun aCancellationTakesAwayOnlyItsOwnBooking() {
        fun takes(c: MailBookingCancel?, b: MailBooking) = MailBookingRules.cancels(c!!, find(b))
        val back = flight.copy(title = "Flight BA479", day = nov(18))
        val all = cancel("Your booking ABC123 has been cancelled")
        assertTrue(takes(all, flight) && takes(all, back))
        assertTrue(!takes(all, flight.copy(ref = "ZZZ999")))
        // One leg of two, named by its number.
        val one = cancel("Your flight BA478 has been cancelled", "Booking reference ABC123")
        assertTrue(takes(one, flight) && !takes(one, back))
        // No reference: the same kind, name and day.
        val hotel = cancel("Your reservation at Hotel Miramar has been cancelled", "Your stay, check-in 14 Nov 2026")
        assertTrue(takes(hotel, stay))
        assertTrue(!takes(hotel, stay.copy(title = "Hotel Arts")))
        assertTrue(!takes(hotel, stay.copy(day = nov(15))))
        assertTrue(!takes(hotel, flight.copy(ref = null)))
        assertTrue(takes(cancel("Your reservation at Hotel Miramar has been cancelled"), stay))
        // Two references never match, even for the same hotel and day.
        assertTrue(!takes(cancel("Your reservation 9981 at Hotel Miramar has been cancelled", "14 Nov 2026"), stay))
        // Nothing to tell it by: nothing is hidden.
        assertTrue(!takes(cancel("Your booking has been cancelled"), flight) && !takes(cancel("Your booking has been cancelled"), stay))
    }

    @Test
    fun aCancelledBookingIsNotOfferedUntilItsConfirmedAgain() {
        val fields = MailBookingRules.serverFields(flight, "Personal", "Your booking", got)
        val gone = fields + MailBookingRules.cancelledFields(5L)
        assertTrue(!MailBookingRules.showable(MailRenewalRules.read("f", gone)!!, listOf(trip), got))
        assertTrue(MailBookingRules.showable(MailRenewalRules.read("f", gone + MailBookingRules.confirmedAgain())!!, listOf(trip), got))
    }
}
