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

    /**
     * The blank Vault's card (walk-through 2026-12-27 A10, g25 2): "No documents yet." sat loose under DOCUMENTS with no
     * card and nothing to tap in the body, where Bins and Appointments each show one raised card with their one button.
     * With no document kept the page is its header and this card (the house rule for a blank Life page: its button is
     * the one gold thing and + Add isn't drawn beside it); no DOCUMENTS label and no count line over it.
     */
    const val BLANK_CARD_LINE =
        "No documents yet. Keep a passport, licence or railcard and the day it runs out, and Navilife reminds you before then."

    /** The blank Vault's one button under [BLANK_CARD_LINE]; it opens the document sheet, as + Add does. */
    const val ADD_FIRST = "Add a document"

    /** Whether the Vault is blank: its documents have loaded ([view] not null) and none is kept. */
    fun blank(view: DocumentsView?): Boolean = view != null && view.rows.isEmpty()

    /** Whether DOCUMENTS and its count line show: not on a blank Vault, where its card ([BLANK_CARD_LINE]) says it once. */
    fun showsLabel(view: DocumentsView?): Boolean = !blank(view)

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
     * [DatabaseProtectionRules.PHONE_LINE] on the Fold, the Mac's own line on the Mac), then what the export saves from
     * this [device] (week 8, A15: that sentence sat open over its button) and its file. A paragraph each.
     * "Encrypted" is said once, by the device's line; a blank [deviceLine] is left out.
     */
    fun info(device: String, deviceLine: String): String =
        listOf("${DocumentRules.VAULT_LINE} $NUMBERS", COPIES, deviceLine.trim(), "${DataExport.intro(device)} $EXPORT_FILE")
            .filter { it.isNotEmpty() }
            .joinToString(LifePageRules.PARAGRAPH)
}
