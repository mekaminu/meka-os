package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: Car keeps its help behind the ⓘ, and one gold thing at a time. */
class CarGoldTest {
    private val row = FuelPriceRow("Alex's Forecourt", "138.9p", "1.2 km", cheapest = true, stale = false, lat = 51.5, lon = -0.1)
    private fun priced(state: String) = FuelView(state, "line", listOf(FuelBlock(FuelKind.E10, "UNLEADED", "Cheapest", null, listOf(row))))

    @Test
    fun addLeadsThePageAndEachSheetHasOneThing() {
        assertTrue(CarGold.ADD_IS_GOLD && CarGold.DIRECTIONS_IS_GOLD && CarGold.ALWAYS_ALLOW_IS_GOLD)
        assertTrue(CarGold.findIsGold(arrowShown = false))
        assertFalse(CarGold.findIsGold(arrowShown = true))
        val rest = listOf(
            CarGold.CLOSE_IS_GOLD, CarGold.CHOICE_IS_GOLD, CarGold.UNDO_IS_GOLD, CarGold.WARNING_IS_GOLD,
            CarGold.PICK_IS_GOLD, CarGold.PHOTO_IS_GOLD,
        )
        assertEquals(0, rest.count { it })
    }

    @Test
    fun theFuelSheetsActionLeadsOnlyWhileThereAreNoPrices() {
        listOf(FuelRules.NO_LOCATION, FuelRules.LOADING, FuelRules.FAILED, FuelRules.OFFLINE).forEach {
            assertTrue(CarGold.fuelActionIsGold(FuelView(it, "line", emptyList())), it)
            assertFalse(CarGold.fuelActionIsGold(priced(it)), it)
        }
        // Nothing to get by looking again: the prices are there, or Navilife has none to look up.
        listOf(FuelRules.OK, FuelRules.OFF, FuelRules.IDLE, FuelRules.LOOKING).forEach {
            assertFalse(CarGold.fuelActionIsGold(FuelView(it, "line", emptyList())), it)
        }
        assertFalse(CarGold.fuelActionIsGold(priced(FuelRules.OK)))
    }

    @Test
    fun theInfoHoldsWhatTheSheetsSaid() {
        listOf("10 minutes before it ends", "parking app's confirmation", "when it disconnects", "the spot is cleared", "never synced, sent or backed up")
            .forEach { assertTrue(it in CarPageRules.INFO, "the ⓘ doesn't say \"$it\"") }
        assertTrue("parking app's confirmation" in CarPageRules.MAC_INFO)
        assertFalse("Bluetooth" in CarPageRules.MAC_INFO)
        assertEquals(emptyList(), ScreenSenseRules.problems(listOf(CarPageRules.INFO, CarPageRules.MAC_INFO)))
        // + Add's own line still says a confirmation can be pasted, and nothing names a button that has gone.
        assertTrue("confirmation" in CarPageRules.ADD_CHOICES.first { it.key == CarPageRules.ADD_TIMER }.hint)
        assertFalse("I've parked here" in CarBluetoothRules.NOT_LINKED)
    }
}
