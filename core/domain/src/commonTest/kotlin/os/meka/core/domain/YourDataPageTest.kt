package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Week 8, A15: Your data in the page shape, its help behind the ⓘ and one gold thing. */
class YourDataPageTest {
    private fun summary(total: Int) = ExportSummary(total, if (total == 0) "Nothing to export yet" else "$total items", "")

    @Test
    fun theInfoHoldsWhatTheFileIsHowItIsKeptAndWhereToPutIt() {
        val parts = YourDataPageRules.info(DataExport.PHONE, DatabaseProtectionRules.PHONE_LINE).split(LifePageRules.PARAGRAPH)
        assertEquals(listOf(DataExport.intro(DataExport.PHONE), DatabaseProtectionRules.PHONE_LINE, VaultPage.EXPORT_FILE), parts)
        assertEquals(2, YourDataPageRules.info(DataExport.MAC, " ").split(LifePageRules.PARAGRAPH).size)
    }

    @Test
    fun theCardSaysALineOnlyWithNothingKept() {
        assertNull(YourDataPageRules.lead(null))
        assertNull(YourDataPageRules.lead(summary(3)))
        assertEquals(DataExport.EMPTY_LINE, YourDataPageRules.lead(summary(0)))
        assertFalse(YourDataPageRules.showsLabel(onVault = false))
        assertTrue(YourDataPageRules.showsLabel(onVault = true))
    }

    @Test
    fun withNothingKeptTheVaultLeavesTheExportOutAndYourDataDrawsNoDimmedButton() {
        assertFalse(YourDataPageRules.showsExport(onVault = true, summary = summary(0)))
        assertTrue(YourDataPageRules.showsExport(onVault = true, summary = summary(2)))
        assertTrue(YourDataPageRules.showsExport(onVault = true, summary = null))
        assertTrue(YourDataPageRules.showsExport(onVault = false, summary = summary(0)))
        assertFalse(YourDataPageRules.showsButton(summary(0)))
        assertTrue(YourDataPageRules.showsButton(summary(1)))
        assertTrue(YourDataPageRules.showsButton(null))
    }

    @Test
    fun exportIsGoldUntilItIsSavedAndNeverOnTheVault() {
        assertTrue(YourDataPageRules.exportIsGold(onVault = false, total = 3, saved = false))
        assertFalse(YourDataPageRules.exportIsGold(onVault = false, total = 3, saved = true))
        assertFalse(YourDataPageRules.exportIsGold(onVault = false, total = 0, saved = false))
        assertFalse(YourDataPageRules.exportIsGold(onVault = true, total = 3, saved = false))
        assertFalse(YourDataPageRules.CLOSE_IS_GOLD || YourDataPageRules.SAVED_IS_GOLD || YourDataPageRules.WARNING_IS_GOLD)
    }
}
