package os.meka.core.facade

import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import os.meka.core.domain.CountdownRules
import os.meka.core.domain.LifeTile
import os.meka.core.sync.InMemoryReplicaStore
import os.meka.core.sync.InMemoryServerOpStore
import os.meka.core.sync.SyncService
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Countdowns through the facade (slice 1): typed on the Fold, seen on the Mac; Gifts' birthdays, Sleeps, the one on Today. */
class CountdownsFacadeTest {
    private var now = 1_794_477_600_000L // Thu 12 Nov 2026, 10:00 in London

    private val ops = InMemoryServerOpStore()
    private val day = 24 * 3_600_000L

    private fun core(device: String) = MekaCore(
        householdId = "hh", deviceId = device, store = InMemoryReplicaStore(),
        transport = os.meka.core.testing.FaultyTransport(SyncService(ops)),
        secureRandom = Random(device.hashCode()), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    @Test
    fun aCountdownTypedOnTheFoldCountsDownOnBothApps() = runTest {
        val fold = core("android")
        val mac = core("mac")
        // Christmas is there before anything is typed, and on Ask's Life tile.
        assertEquals("Christmas", fold.countdownsView.value.hero?.name)
        assertEquals("43", fold.countdownsView.value.hero?.number)
        assertEquals("Christmas in 43 days", fold.lifeLines.value.of(LifeTile.COUNTDOWNS)?.text)
        assertTrue(fold.today.value.alsoToday.none { it.kind == os.meka.core.domain.AlsoKind.COUNTDOWN })

        val added = fold.addCountdown("Holiday 13 Feb")
        assertEquals("Added Holiday · Sat 13 Feb · 93 days to go", added.line)
        assertEquals("Added Holiday", added.page)
        assertTrue(fold.addCountdown("Holiday soon").refused)
        // A birthday in Gifts appears by itself.
        fold.addOccasion("Sam's birthday 2 Dec 2017")
        val v = fold.countdownsView.value
        assertEquals("Sam's birthday", v.hero?.name)
        assertEquals("turns 9", v.hero?.extra)
        assertEquals(listOf("Christmas", "Holiday"), v.rows.map { it.name })

        // Holiday on Today and Sleeps, chosen on the Fold, reach the Mac.
        val holiday = v.rows.first { it.name == "Holiday" }.key
        assertTrue(fold.showCountdownOnToday(holiday))
        assertTrue(fold.setCountdownSleeps(true))
        fold.syncNow(); mac.syncNow()
        val m = mac.countdownsView.value
        assertEquals("Holiday", m.hero?.name)
        assertTrue(m.heroOnToday)
        assertTrue(m.sleeps)
        assertEquals("93 sleeps", "${m.hero?.number} ${m.hero?.unit}")
        assertEquals("Holiday in 93 sleeps", mac.lifeLines.value.of(LifeTile.COUNTDOWNS)?.text)
        // Slice 2: the one chosen for Today is Today's COUNTDOWN tile on both apps (none before it was chosen).
        val tile = mac.today.value.alsoToday.first { it.kind == os.meka.core.domain.AlsoKind.COUNTDOWN }
        assertEquals("Holiday", tile.value)
        assertEquals("93 sleeps to go · Sat 13 Feb", tile.line)

        // The next day it's one fewer.
        now += day
        mac.tick()
        assertEquals("92", mac.countdownsView.value.hero?.number)

        // Christmas hidden on the Mac, then shown again; the holiday removed for good.
        assertTrue(mac.removeCountdown(CountdownRules.CHRISTMAS_KEY))
        assertEquals(1, mac.countdownsView.value.hiddenCount)
        assertTrue(mac.showHiddenCountdowns())
        assertFalse(mac.showHiddenCountdowns())
        assertTrue(mac.removeCountdown(holiday))
        mac.syncNow(); fold.syncNow()
        val f = fold.countdownsView.value
        assertFalse(f.heroOnToday)
        assertTrue(fold.today.value.alsoToday.none { it.kind == os.meka.core.domain.AlsoKind.COUNTDOWN }, "removed: off Today")
        assertEquals("Sam's birthday", f.hero?.name)
        assertEquals(listOf("Christmas"), f.rows.map { it.name })
    }

    @Test
    fun theHomeScreenWidgetShowsTheOneOnTodayElseTheSoonest() = runTest {
        val fold = core("android")
        // Countdowns, slice 4: Christmas before anything is typed.
        val w0 = fold.countdownWidget()!!
        assertEquals("Christmas", w0.name)
        assertEquals("43", w0.number)
        assertEquals("days", w0.unit)
        assertEquals("Fri 25 Dec", w0.dateLine)
        assertTrue(w0.next.isEmpty())
        fold.addCountdown("Holiday 13 Feb")
        fold.addCountdown("Pancake day 17 Feb every year")
        val w1 = fold.countdownWidget()!!
        assertEquals("Christmas", w1.name)
        assertEquals(listOf("Holiday" to "93 days", "Pancake day" to "97 days"), w1.next.map { it.name to it.count })
        // The one chosen with Show on Today leads the widget, and Sleeps counts sleeps.
        val holiday = fold.countdownsView.value.rows.first { it.name == "Holiday" }.key
        fold.showCountdownOnToday(holiday)
        fold.setCountdownSleeps(true)
        val w2 = fold.countdownWidget()!!
        assertEquals("Holiday", w2.name)
        assertEquals("93 sleeps", "${w2.number} ${w2.unit}")
        assertEquals(listOf("Christmas" to "43 sleeps", "Pancake day" to "97 sleeps"), w2.next.map { it.name to it.count })
        assertEquals(
            "Countdown. Holiday, 93 sleeps to go, Sat 13 Feb. Then Christmas, 43 sleeps. Then Pancake day, 97 sleeps. Opens Countdowns.",
            w2.spoken,
        )
        assertFalse(w2.empty)
    }
}
