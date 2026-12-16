package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: Money's Import, export and delete sheet has exactly one gold thing. */
class MoneyDataGoldTest {
    @Test
    fun nothingBesideTheLeadIsGold() = assertFalse(MoneyDataGold.anyGoldBesideLead())

    @Test
    fun importLeadsOnlyOnceTheAccountIsNamedAndUntilTheFileIsRead() {
        assertTrue(MoneyDataGold.importIsGold("Current account", busy = false))
        assertFalse(MoneyDataGold.importIsGold("", busy = false))
        assertFalse(MoneyDataGold.importIsGold("  ", busy = false))
        assertFalse(MoneyDataGold.importIsGold("Current account", busy = true))
    }

    @Test
    fun oneOfImportAndDoneAlwaysLeads() {
        for (name in listOf("", " ", "Current account")) for (busy in listOf(true, false))
            assertTrue(MoneyDataGold.importIsGold(name, busy) != MoneyDataGold.doneIsGold(name, busy), "\"$name\" busy=$busy")
    }

    @Test
    fun anImportThatLandsClearsTheNameAndARefusedOneKeepsIt() {
        assertEquals("", MoneyDataGold.accountAfter("Current account", refused = false, typedNow = "Current account"))
        assertEquals("Current account", MoneyDataGold.accountAfter("Current account", refused = true, typedNow = "Current account"))
        // Typed the next one while the file was being read: that stays.
        assertEquals("Savings", MoneyDataGold.accountAfter("Current account", refused = false, typedNow = "Savings"))
    }
}
