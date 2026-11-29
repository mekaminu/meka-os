package os.meka.core.domain

import os.meka.core.sync.fv
import os.meka.core.testing.Device
import os.meka.core.testing.SyncWorld
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The shared shopping list (family sharing, slice 1): adding, Got, Put back, Remove, Clear, and two devices. */
class ShoppingTest {
    private val hour = 3_600_000L
    private val world = SyncWorld()
    private val cal = LocalCalendar.fixedOffset(hour)
    private val sat = CivilDate.toEpochDay(2026, 10, 10)
    private fun at(day: Long, h: Int) = cal.toEpochMs(day, h * 60)
    private var n = 0
    private val fold = world.device("android")
    private val mac = world.device("mac")
    private fun shopping(d: Device) = Shopping(d.replica, { "shop${99 - n++}" }, { world.clock.nowMs }, cal)
    private val sFold = shopping(fold)
    private val sMac = shopping(mac)

    init { world.clock.nowMs = at(sat, 10) }

    private fun sync() { fold.sync(); mac.sync(); fold.sync() }

    @Test
    fun oneLineAddsSeveralThingsSplitOnCommasNeverOnAnd() {
        assertEquals(listOf("Milk", "fish and chips", "eggs"), ShoppingRules.split(" Milk,  fish and chips ;eggs,, milk\n"))
        assertEquals(listOf("Fish and chips"), ShoppingRules.split("Fish   and chips"))
        assertEquals(emptyList(), ShoppingRules.split(" , ;\n"))
        assertEquals(ShoppingRules.MAX_TITLE, ShoppingRules.tidy("x".repeat(500)).length)
    }

    @Test
    fun toBuyReadsInTheOrderAddedAndARepeatNeverMakesASecondRow() {
        val first = sFold.add("Milk, eggs")
        world.clock.nowMs += 60_000
        val again = sFold.add("bread, MILK")
        assertEquals(first[0], again[1])
        val v = sFold.view()
        assertEquals(listOf("Milk", "Eggs", "Bread"), v.toBuy.map { it.title })
        assertEquals("3 to buy", v.line)
        assertNull(v.toBuy[0].meta) // Meka's own: no line
        assertEquals(3, v.count)
    }

    @Test
    fun gotMovesItUnderGotAndPutBackOrAddingAgainBringsItBack() {
        val (milk, eggs) = sFold.add("Milk, eggs")
        world.clock.nowMs += hour
        assertTrue(sFold.got(milk))
        assertFalse(sFold.got(milk)) // already got
        var v = sFold.view()
        assertEquals(listOf("Eggs"), v.toBuy.map { it.title })
        assertEquals(listOf("Milk"), v.got.map { it.title })
        assertEquals("Got today", v.got[0].meta)
        assertEquals("1 to buy · 1 got", v.line)
        assertTrue(sFold.putBack(milk))
        assertEquals(listOf("Milk", "Eggs"), sFold.view().toBuy.map { it.title }) // back in its first place
        // Got again, then typed again: the same row comes back, now at the end.
        sFold.got(milk)
        world.clock.nowMs += hour
        assertEquals(listOf(milk), sFold.add("milk"))
        v = sFold.view()
        assertEquals(listOf("Eggs", "Milk"), v.toBuy.map { it.title })
        assertTrue(v.got.isEmpty())
        sFold.got(eggs)
        sFold.got(milk)
        assertEquals("All got · 2 this week", sFold.view().line)
    }

    @Test
    fun gotItemsDropOffAfterAWeekAndClearRemovesThemForGood() {
        val (milk, eggs, tea) = sFold.add("Milk, eggs, tea")
        sFold.got(milk)
        world.clock.nowMs = at(sat + 3, 9)
        sFold.got(eggs)
        assertEquals("Got Sat 10 Oct", sFold.view().got.last().meta)
        world.clock.nowMs = at(sat + 7, 9)
        assertEquals(listOf("Eggs"), sFold.view().got.map { it.title }) // a week on, the first drops off
        assertEquals(1, sFold.clearGot())
        assertTrue(sFold.view().got.isEmpty())
        assertTrue(sFold.remove(tea))
        assertFalse(sFold.remove(tea))
        assertEquals("Nothing to buy", sFold.view().line)
        // A removed item is gone for good: typing it again makes a new one.
        assertFalse(sFold.add("tea").single() == tea)
    }

    @Test
    fun someoneElsesItemSaysWhoAddedItAndBothDevicesAgree() {
        val (bread) = sMac.add("Bread", by = "Jordan")
        sync()
        val row = sFold.view().toBuy.single()
        assertEquals("Bread", row.title)
        assertEquals("jordan", row.by)
        assertEquals("From Jordan · today", row.meta)
        // Got on the Fold while the Mac puts it back later: the latest wins on both.
        sFold.got(bread)
        world.clock.nowMs += 60_000
        sync()
        sMac.putBack(bread)
        sync()
        assertEquals(listOf("Bread"), sFold.view().toBuy.map { it.title })
        assertEquals(sFold.view(), sMac.view())
        // A removal on one device wins over a later tick on the other.
        sFold.remove(bread)
        sMac.got(bread)
        sync()
        assertEquals(ShoppingView.EMPTY, sFold.view())
        assertEquals(ShoppingView.EMPTY, sMac.view())
    }

    @Test
    fun thePureRulesReadPlainFieldsAsTheServerHoldsThem() {
        // MEKA's server (Jordan's page) has each item's latest fields, not a replica: the same rules read them.
        val now = at(sat, 10)
        val items = mapOf(
            "a" to mapOf(ShoppingFields.TITLE to "Milk".fv(), ShoppingFields.GOT to false.fv(), ShoppingFields.ADDED_AT to now.fv()),
            "b" to mapOf(ShoppingFields.TITLE to "Eggs".fv(), ShoppingFields.GOT to true.fv(), ShoppingFields.GOT_AT to now.fv()),
            "c" to mapOf(ShoppingFields.TITLE to "Tea".fv(), ShoppingFields.DELETED to true.fv()),
        )
        val v = ShoppingRules.view(items, now, cal)
        assertEquals(listOf("Milk"), v.toBuy.map { it.title })
        assertEquals(listOf("Eggs"), v.got.map { it.title })
        var k = 0
        val add = ShoppingRules.add("milk, eggs, tea, bread", items, " Jordan", now, { "new${k++}" })
        // Milk is already to buy, eggs come back on their own row, tea was removed so it is new, as is bread.
        assertEquals(listOf("a", "b", "new0", "new1"), add.ids)
        assertEquals(listOf("b", "new0", "new1"), add.writes.map { it.first })
        assertEquals("jordan".fv(), add.writes[0].second[ShoppingFields.BY])
        assertEquals((now + 3).fv(), add.writes[2].second[ShoppingFields.ADDED_AT])
        assertNull(ShoppingRules.gotFields(items["b"], now)) // already got
        assertNull(ShoppingRules.gotFields(items["c"], now)) // removed
        assertNull(ShoppingRules.gotFields(null, now))
        assertEquals(true.fv(), ShoppingRules.gotFields(items["a"], now)!![ShoppingFields.GOT])
        assertNull(ShoppingRules.putBackFields(items["a"]))
        assertEquals(false.fv(), ShoppingRules.putBackFields(items["b"])!![ShoppingFields.GOT])
    }

    @Test
    fun aThingTypedInSmallLettersGetsItsCapital() {
        // Walk-through 2026-11-22 A22: "eggs" and "butter" sat beside "Washing-up liquid" and "Bananas".
        assertEquals("Eggs", ShoppingRules.capital("eggs"))
        assertEquals("Fish and chips", ShoppingRules.capital("  fish   and chips "))
        assertEquals("iPhone cable", ShoppingRules.capital("iPhone cable"))
        assertEquals("UHT milk", ShoppingRules.capital("UHT milk"))
        assertEquals("2 pints of milk", ShoppingRules.capital("2 pints of milk"))
        assertEquals("", ShoppingRules.capital(" "))
        var k = 0
        val add = ShoppingRules.add("eggs, butter, iPad case", emptyMap(), "meka", at(sat, 10), { "n${k++}" })
        assertEquals(listOf("Eggs", "Butter", "iPad case"), add.writes.map { it.second[ShoppingFields.TITLE]!!.textOrNull })
        // A got thing typed again comes back under the name it already had, and still matches ignoring case.
        val items = mapOf("g" to mapOf(ShoppingFields.TITLE to "oat milk".fv(), ShoppingFields.GOT to true.fv(), ShoppingFields.GOT_AT to at(sat, 9).fv()))
        val back = ShoppingRules.add("Oat Milk", items, "meka", at(sat, 10), { "x" })
        assertEquals(listOf("g"), back.ids)
        assertEquals(null, back.writes.single().second[ShoppingFields.TITLE])
        sFold.add("bread, tea")
        assertEquals(listOf("Bread", "Tea"), sFold.view().toBuy.map { it.title }.takeLast(2))
    }

    @Test
    fun namesReadNaturally() {
        assertNull(ShoppingRules.byName("meka"))
        assertNull(ShoppingRules.byName(" "))
        assertEquals("Jordan", ShoppingRules.byName("jordan"))
        assertEquals("Nothing to buy", ShoppingRules.line(0, 0))
        assertEquals("2 to buy · 1 got", ShoppingRules.line(2, 1))
    }
}
