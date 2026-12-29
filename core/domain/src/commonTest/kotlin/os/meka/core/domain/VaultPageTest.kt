package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Walk-through 2026-12-06 A15 (g12b 5): the Vault in the page shape, its help said once in the ⓘ. */
class VaultPageTest {
    @Test
    fun theInfoSaysEachThingOnceAndEncryptedOnce() {
        val info = VaultPage.info(DataExport.PHONE, DatabaseProtectionRules.PHONE_LINE)
        assertTrue(info.startsWith(DocumentRules.VAULT_LINE))
        assertEquals(1, Regex("in time to renew").findAll(info).count())
        // "encrypted" once, by the phone's line; the export's file says it isn't.
        assertEquals(1, Regex("\\bencrypted\\b").findAll(info.replace("isn't encrypted", "")).count())
        assertTrue("document numbers" in info)
        assertTrue("fingerprint" in info)
        assertTrue("JSON" in info)
    }

    @Test
    fun aBlankDeviceLineIsLeftOut() {
        val info = VaultPage.info(DataExport.PHONE, "  ")
        assertFalse("  " in info)
        assertTrue(info.endsWith(VaultPage.EXPORT_FILE))
    }

    @Test
    fun theExportsSentenceIsInTheInfoToo() {
        assertTrue(DataExport.intro(DataExport.MAC) in VaultPage.info(DataExport.MAC, ""))
        assertTrue(VaultPage.ADD_IN_HEADER)
    }

    /** Walk-through 2026-12-27 A10 (g25 2): a blank Vault is one raised card with its one button, no loose line. */
    @Test
    fun aBlankVaultIsOneCardWithItsOneButton() {
        // Still loading: not blank, so the card never flashes over documents on their way.
        assertFalse(VaultPage.blank(null))
        assertTrue(VaultPage.showsLabel(null))
        val empty = DocumentsView.EMPTY
        assertTrue(VaultPage.blank(empty))
        assertFalse(VaultPage.showsLabel(empty))
        assertTrue(VaultPage.BLANK_CARD_LINE.startsWith(DocumentRules.EMPTY_LINE))
        assertEquals("Add a document", VaultPage.ADD_FIRST)
        // The ⓘ says "in time to renew"; the card doesn't say it again.
        assertFalse("in time to renew" in VaultPage.BLANK_CARD_LINE)
        // The card's button is the page's one add: + Add steps back beside it.
        assertFalse(LifePageRules.addShown(VaultPage.blank(empty)))
        val one = DocumentsView(listOf(DocumentRow("p", "Passport", "Expires Tue 3 Mar 2029", "", false, "")), "1 document")
        assertFalse(VaultPage.blank(one))
    }
}
