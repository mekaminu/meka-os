package os.meka.core.facade

import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import os.meka.core.domain.BoardArea
import os.meka.core.domain.BoardAreaRules
import os.meka.core.sync.InMemoryReplicaStore
import os.meka.core.sync.InMemoryServerOpStore
import os.meka.core.sync.SyncService
import os.meka.core.testing.FaultyTransport
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The Day list, slice 1 (Meka's check on the Fold): type a few tasks for Saturday one after another with lengths, a
 * time and an area, paste a list, fit times from 9:00 and undo it, and the Mac sees the same list.
 */
class DayListFacadeTest {
    private var now = 1_791_476_100_000L // Thu 8 Oct 2026, 17:15 in London
    private val service = SyncService(InMemoryServerOpStore())

    private fun core(device: String) = MekaCore(
        householdId = "hh", deviceId = device, store = InMemoryReplicaStore(), transport = FaultyTransport(service),
        secureRandom = Random(device.hashCode()), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    @Test
    fun typePasteFitAndUndoThenTheMacSeesIt() = runTest {
        val fold = core("android"); val mac = core("mac")
        fold.tick()
        val day = fold.weekBoard.value.todayEpochDay + 2

        val one = fold.addToDayList("Complete feedbacks 30m #work", day)!!
        assertEquals("Added “Complete feedbacks” · 30 min", one.line)
        now += 1_000L
        val two = fold.addToDayList("Dentist 14:00 1h", day)!!
        now += 1_000L
        val list = fold.addToDayList("- Email Sam 15m\n- Pay the nursery #money\n\n", day)!!
        assertEquals("Added 2 tasks · 15 min", list.line)
        assertNull(fold.addToDayList("  #work 30m ", day))

        var v = fold.dayList(fold.weekBoard.value, day, timesOn = true)!!
        // With times on, the rows read as the day would run: the dentist holds 14:00, the rest from 9:00.
        assertEquals(listOf("Complete feedbacks", "Email Sam", "Pay the nursery", "Dentist"), v.rows.map { it.title })
        assertEquals(listOf("09:00", "09:30", "09:45", "14:00"), v.rows.map { it.time })
        assertEquals(listOf(false, false, false, true), v.rows.map { it.timeIsSet })
        assertEquals(listOf("30 min", "15 min", null, "1 h"), v.rows.map { it.length })
        assertEquals(BoardArea.WORK, v.rows[0].area)
        assertEquals(BoardArea.MONEY, v.rows[2].area)
        assertEquals("ends about 15:00", v.endsLine)

        val fit = fold.fitDayList(day, 9 * 60)!!
        v = fold.dayList(fold.weekBoard.value, day, timesOn = true)!!
        assertEquals(listOf("09:00", "09:30", "09:45", "14:00"), v.rows.map { it.time })
        assertTrue(v.rows.all { it.timeIsSet })
        assertEquals("Fitted 3 tasks from 09:00 · ends about 15:00", fit.line)

        fold.syncNow(); mac.syncNow()
        val onMac = mac.dayList(mac.weekBoard.value, day, timesOn = false)!!
        assertEquals(v.rows.map { it.id }, onMac.rows.map { it.id })
        assertEquals("09:45", onMac.rows[2].time)

        assertTrue(fold.undoFitDayList(fit))
        v = fold.dayList(fold.weekBoard.value, day, timesOn = false)!!
        assertEquals(listOf("14:00", null, null, null), v.rows.map { it.time })
        assertEquals(BoardAreaRules.raw(BoardArea.WORK), fold.weekBoard.value.day(day)!!.cards.single { it.id == one.ids.single() }.task.area)
        assertEquals(1, two.ids.size)
    }

    /**
     * Found and fixing week 8, A2 (g4a 1): an add moved rows already on the list with no word. A timed add that pushes a
     * row on now names it on the add bar's line; an add that moves nothing says only what it added.
     */
    @Test
    fun anAddThatMovesARowSaysSo() = runTest {
        val fold = core("android")
        fold.tick()
        val day = fold.weekBoard.value.todayEpochDay + 2
        assertEquals("Added “Complete feedbacks” · 30 min", fold.addToDayList("Complete feedbacks 30m #work", day)!!.line)
        now += 1_000L
        assertEquals("Added “Pay the nursery” · 15 min", fold.addToDayList("Pay the nursery 15m", day)!!.line)
        now += 1_000L
        val vet = fold.addToDayList("Ring the vet 9:00 30m", day)!!
        assertEquals("Added “Ring the vet” · 30 min · 2 others moved", vet.line)
        now += 1_000L
        assertEquals("Added “Pay the window cleaner”", fold.addToDayList("Pay the window cleaner", day)!!.line)
        val v = fold.dayList(fold.weekBoard.value, day, timesOn = true)!!
        assertEquals(listOf("09:00", "09:30", "10:00", "10:15"), v.rows.map { it.time })
        assertNull(v.rows.single { it.title == "Pay the window cleaner" }.length, "a guess from \"pay\" alone")
    }

    @Test
    fun dragToReorderMovesOnTheBoardUndoesAndTheMacSeesTheOrder() = runTest {
        val fold = core("android"); val mac = core("mac")
        fold.tick()
        val day = fold.weekBoard.value.todayEpochDay + 2
        fold.addToDayList("Complete feedbacks 30m\nEmail Sam 15m\nPay the nursery 30m\nDentist 14:00 1h", day)!!
        fun titles(timesOn: Boolean) = fold.dayList(fold.weekBoard.value, day, timesOn)!!.rows.map { it.title }
        assertEquals(listOf("Complete feedbacks", "Email Sam", "Pay the nursery", "Dentist"), titles(true))
        val pay = fold.dayList(fold.weekBoard.value, day, true)!!.rows[2].id

        // Found and fixing week 9, A2 (g07 5): the line says whose time changed, not only "up".
        assertEquals("Moved “Pay the nursery” to about 09:00 · 2 others moved", fold.reorderDayList(day, pay, 0, timesOn = true))
        val v = fold.dayList(fold.weekBoard.value, day, true)!!
        assertEquals(listOf("Pay the nursery", "Complete feedbacks", "Email Sam", "Dentist"), v.rows.map { it.title })
        assertEquals(listOf("09:00", "09:30", "10:00", "14:00"), v.rows.map { it.time })

        // The dentist keeps its time: with Times on it doesn't drag.
        assertNull(fold.reorderDayList(day, v.rows[3].id, 0, timesOn = true))

        fold.syncNow(); mac.syncNow()
        assertEquals(v.rows.map { it.id }, mac.dayList(mac.weekBoard.value, day, true)!!.rows.map { it.id })

        assertTrue(fold.undoBoardMove())
        assertEquals(listOf("Complete feedbacks", "Email Sam", "Pay the nursery", "Dentist"), titles(true))
    }

    @Test
    fun saidTasksLandInTheOrderSaid() = runTest {
        val fold = core("android"); val mac = core("mac")
        fold.tick()
        val day = fold.weekBoard.value.todayEpochDay + 2
        val added = fold.sayToDayList("call the garage then half an hour of email for work then pick up the boys at half past three", day)!!
        assertEquals("Added 3 tasks · 30 min", added.line)
        assertNull(fold.sayToDayList("um then", day))
        val v = fold.dayList(fold.weekBoard.value, day, timesOn = true)!!
        assertEquals(listOf("Call the garage", "Email", "Pick up the boys"), v.rows.map { it.title })
        assertEquals(listOf("09:00", "09:30", "15:30"), v.rows.map { it.time })
        assertEquals(listOf(false, false, true), v.rows.map { it.timeIsSet })
        assertEquals(BoardArea.WORK, v.rows[1].area)
        fold.syncNow(); mac.syncNow()
        assertEquals(v.rows.map { it.id }, mac.dayList(mac.weekBoard.value, day, true)!!.rows.map { it.id })
    }

    /** The Day list, slice 6b: the Mac's desktop widget ticks only a task still open on today's list. */
    @Test
    fun theDesktopWidgetTicksOnlyTodaysOpenTasks() = runTest {
        val mac = core("mac")
        mac.tick()
        val today = mac.weekBoard.value.todayEpochDay
        mac.addToDayList("Call Sam 15m", today)!!
        now += 1_000L
        mac.addToDayList("Email Alex 30m", today + 1)!!
        val todays = mac.dayList(mac.weekBoard.value, today, timesOn = false)!!.rows.single()
        val tomorrows = mac.dayList(mac.weekBoard.value, today + 1, timesOn = false)!!.rows.single()
        assertTrue(mac.isOpenOnTodaysDayList(todays.id))
        assertEquals(false, mac.isOpenOnTodaysDayList(tomorrows.id))
        assertEquals(false, mac.isOpenOnTodaysDayList("not-a-task"))
        assertEquals(listOf(todays.id), mac.dayListWidget().rows.map { it.id })
        mac.completeFromWidget(todays.id)
        assertEquals(false, mac.isOpenOnTodaysDayList(todays.id))
        assertTrue(mac.dayListWidget().rows.isEmpty())
    }
}
