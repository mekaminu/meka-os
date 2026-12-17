package os.meka.core.facade

import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import os.meka.core.domain.CivilDate
import os.meka.core.domain.EntityTypes
import os.meka.core.domain.BookingKind
import os.meka.core.domain.MailBooking
import os.meka.core.domain.MailBookingRules
import os.meka.core.sync.FieldValue
import os.meka.core.sync.HlcClock
import os.meka.core.sync.InMemoryReplicaStore
import os.meka.core.sync.Op
import os.meka.core.sync.InMemoryServerOpStore
import os.meka.core.sync.SyncService
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Travel mode, bookings from email: offered on the trip they fall on, added on a tap with Undo, on both devices. */
class MailBookingFacadeTest {
    private var now = 1_792_225_800_000L // Sat 17 Oct 2026, 09:30 London
    private val serverOps = InMemoryServerOpStore()
    private val transport = os.meka.core.testing.FaultyTransport(SyncService(serverOps))

    private fun core(device: String) = MekaCore(
        householdId = "hh", deviceId = device, store = InMemoryReplicaStore(), transport = transport,
        secureRandom = Random(if (device == "android") 1 else 2), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    private val clock = HlcClock("server", { now })
    private var k = 0
    private fun serverFind(id: String, b: MailBooking, today: Long) =
        MailBookingRules.serverFields(b, "Personal", "Your booking is confirmed", today).forEach { (f, v) ->
            serverOps.append(Op("srvbk${k++}", "hh", EntityTypes.MAIL_FIND, id, f, v, clock.now(), emptyList(), "server"))
        }

    @Test
    fun aConfirmedFlightIsOfferedOnceTheTripIsThereAndAddsOnATap() = runTest {
        val fold = core("android")
        val mac = core("mac")
        val today = fold.todayEpochDay()
        val day = CivilDate.toEpochDay(2026, 11, 14)
        val b = MailBooking(BookingKind.FLIGHT, "Flight BA478", day, null, 460, "ABC123")
        val fid = MailBookingRules.findId("acc1", b)
        serverFind(fid, b, today)
        assertTrue(fold.syncNow())
        // No trip yet: nothing is asked. The trip typed: the flight is offered on it.
        assertNull(fold.mailFinds.value)
        fold.addTrip("Barcelona 14–18 Nov")
        fold.syncNow()
        val row = fold.mailFinds.value!!.rows.single()
        assertEquals("Sat 14 Nov 07:40 · ref\u00A0ABC123 · for Barcelona", row.line)
        assertEquals("Added to Barcelona · Flight BA478 · Sat 14 Nov 07:40 · ref ABC123", fold.addMailFind(fid))
        assertNull(fold.mailFinds.value)
        assertTrue(fold.syncNow()); assertTrue(mac.syncNow())
        assertNull(mac.mailFinds.value)
        assertEquals(listOf(MailBookingRules.bookingId(fid)), mac.tripsView.value.rows.single().timeline.flatMap { it.lines }.map { it.bookingId })

        fold.undoMailFind()
        assertTrue(fold.tripsView.value.rows.single().timeline.flatMap { it.lines }.isEmpty())
        assertEquals(listOf(fid), fold.mailFinds.value!!.rows.map { it.id })
        // Added again after Undo: it's back on the trip.
        fold.addMailFind(fid)
        assertEquals(1, fold.tripsView.value.rows.single().timeline.flatMap { it.lines }.size)
    }

    @Test
    fun aStayStartsItsTripAndUndoTakesBothOff() = runTest {
        val fold = core("android")
        val today = fold.todayEpochDay()
        val b = MailBooking(BookingKind.STAY, "Hotel Miramar", today + 31, today + 35, null, null, "Barcelona")
        val fid = MailBookingRules.findId("acc1", b)
        serverFind(fid, b, today)
        assertTrue(fold.syncNow())
        assertEquals(MailBookingRules.START_TRIP, fold.mailFinds.value!!.rows.single().addLabel)
        assertTrue(fold.addMailFind(fid).startsWith("Started a trip · Barcelona · Hotel Miramar"))
        assertEquals("Barcelona", fold.tripsView.value.rows.single().name)
        fold.undoMailFind()
        assertTrue(fold.tripsView.value.isEmpty)
        assertEquals(listOf(fid), fold.mailFinds.value!!.rows.map { it.id })
        fold.notNeededMailFind(fid)
        assertNull(fold.mailFinds.value)
        assertTrue(fold.tripsView.value.isEmpty)
    }

    @Test
    fun aCancelledBookingLeavesNeedsYouAndOneAlreadyAddedStaysOnItsTrip() = runTest {
        val fold = core("android")
        val mac = core("mac")
        val today = fold.todayEpochDay()
        val out = MailBooking(BookingKind.FLIGHT, "Flight BA478", CivilDate.toEpochDay(2026, 11, 14), null, 460, "ABC123")
        val back = MailBooking(BookingKind.FLIGHT, "Flight BA479", CivilDate.toEpochDay(2026, 11, 18), null, 1100, "ABC123")
        val ids = listOf(out, back).map { b -> MailBookingRules.findId("acc1", b).also { serverFind(it, b, today) } }
        fold.addTrip("Barcelona 14–18 Nov")
        assertTrue(fold.syncNow())
        assertEquals(ids, fold.mailFinds.value!!.rows.map { it.id })
        fold.addMailFind(ids[0])
        now += 10_000
        ids.forEach { id ->
            MailBookingRules.cancelledFields(now).forEach { (f, v) ->
                serverOps.append(Op("srvbk${k++}", "hh", EntityTypes.MAIL_FIND, id, f, v, clock.now(), emptyList(), "server"))
            }
        }
        assertTrue(fold.syncNow()); assertTrue(mac.syncNow())
        assertNull(fold.mailFinds.value)
        assertNull(mac.mailFinds.value)
        assertEquals(listOf(MailBookingRules.bookingId(ids[0])), mac.tripsView.value.rows.single().timeline.flatMap { it.lines }.map { it.bookingId })
    }
}
