package os.meka.core.domain

/**
 * Walk-through 2026-12-06 A15 (g12b 5): the Vault was outside the page shape every other page under Ask has. It had no
 * Close, no ⓘ and no + Add in its header; a sentence sat under its title ([DocumentRules.VAULT_LINE]) and three help
 * paragraphs on the page, saying "encrypted" three times. The Vault now has the shared header: Close (the Fold; the
 * Mac's sidebar is its way out), the title with its ⓘ, and the one gold + Add opening the document sheet, so the
 * "+ Add a document" row under DOCUMENTS goes. What it does is said once, in the ⓘ ([info]); the page keeps only the
 * documents, the Vault key and the export.
 */
object VaultPage {
    const val TITLE = "Vault"
    const val CLOSE = "Close"

    /** + Add sits in the header, gold, and opens the document sheet; no add row under DOCUMENTS. */
    const val ADD_IN_HEADER = true

    /** Names and dates only (the page's old note, its first half). */
    const val NUMBERS = "Names and dates only: Navilife keeps no document numbers."

    /** Copies: how one is added and how it locks (the copy note and the lock note, said once). */
    const val COPIES =
        "Open a document to add a copy, a photo or PDF. Copies open only after your fingerprint (Touch ID or your " +
            "password on the Mac) and lock again when you leave the Vault or after 5 minutes."

    /** The export's file (the line that sat under Export everything). */
    const val EXPORT_FILE = "The export file isn't encrypted: keep it somewhere only you can open. It's JSON, readable without Navilife."

    /**
     * The ⓘ's words: what the Vault does, then names and dates, copies, how this device keeps it ([deviceLine]:
     * [DatabaseProtectionRules.PHONE_LINE] on the Fold, the Mac's own line on the Mac), then the export's file.
     * "Encrypted" is said once, by the device's line; a blank [deviceLine] is left out.
     */
    fun info(deviceLine: String): String =
        listOf(DocumentRules.VAULT_LINE, NUMBERS, COPIES, deviceLine.trim(), EXPORT_FILE)
            .filter { it.isNotEmpty() }
            .joinToString(" ")

    /**
     * Whether the help lines (the documents' notes, the export file's and the database's) stand on the page: only on
     * Your data, which has no ⓘ; on the Vault they are in [info].
     */
    fun helpOnPage(onVault: Boolean): Boolean = !onVault
}
