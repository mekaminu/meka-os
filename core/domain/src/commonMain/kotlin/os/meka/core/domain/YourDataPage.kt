package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13: page shape on Your data): the page had a bare title, then its
 * own name for itself again ("EXPORT EVERYTHING" over an Export everything button), a sentence listing what is saved over
 * the count that lists it, and two paragraphs of small print under the button.
 *
 * All of that is help, so it is behind the title's ⓘ ([info]); the page is one card: how much there is, what it is made
 * of, and the button. Nothing is added here, so there is no + Add. On the Vault the same card keeps its EXPORT EVERYTHING
 * label, which parts it from the documents, and the sentence is in the Vault's own ⓘ ([VaultPage.info]).
 *
 * **Export everything is Your data's one gold thing** until the file is saved; then nothing is: Export again is outlined
 * and the saved line is in ink beside its ✓. A file that couldn't be made or saved is amber: nothing of his was lost.
 * Both apps draw from here.
 */
object YourDataPageRules {
    const val TITLE = "Your data"

    /** The button once a file is saved, and after one that wasn't. */
    const val AGAIN = "Export again"
    const val TRY_AGAIN = "Try again"

    const val CLOSE_IS_GOLD = false
    /** The ✓ and the line naming the saved file. */
    const val SAVED_IS_GOLD = false
    /** A file that couldn't be put together or saved: amber, not gold and not critical. */
    const val WARNING_IS_GOLD = false

    /** Whether the export's button is gold: on Your data, while there is something to save ([total]) and no file [saved] yet. */
    fun exportIsGold(onVault: Boolean, total: Int, saved: Boolean): Boolean =
        VaultGold.exportIsGold(onVault) && total > 0 && !saved

    /** EXPORT EVERYTHING over the card: only on the Vault, under the documents; on Your data the button says it. */
    fun showsLabel(onVault: Boolean): Boolean = onVault

    /**
     * Whether the export shows at all (walk-through 2026-12-20 A8, g22 9): on the Vault with nothing kept anywhere it
     * steps aside, label and card, so the empty Vault is its "No documents yet." and + Add, not a sentence over a dimmed
     * button; on Your data it always shows (it is the page). While the count is still loading ([summary] null) it shows.
     */
    fun showsExport(onVault: Boolean, summary: ExportSummary?): Boolean = !(onVault && summary?.total == 0)

    /**
     * Whether the export's count shows (walk-through 2026-12-20 A9, g22 9): never with nothing kept, and not on the Vault
     * when the export holds only its documents, which the page's line ("6 documents · …") has already counted.
     */
    fun showsCount(onVault: Boolean, summary: ExportSummary): Boolean =
        DataExport.showsCount(summary) && !(onVault && DataExport.onlyDocuments(summary))

    /** Whether Export everything's button is drawn: never dimmed with nothing to export; the card's line says so alone. */
    fun showsButton(summary: ExportSummary?): Boolean = summary?.total != 0

    /** The one line over the button with nothing kept ([DataExport.EMPTY_LINE]), else none: the count says it. */
    fun lead(summary: ExportSummary?): String? = if (summary?.total == 0) DataExport.EMPTY_LINE else null

    /**
     * What the ⓘ says, a paragraph each: what the file holds on this [device] ([DataExport.PHONE], [DataExport.MAC]), how
     * the device keeps it ([deviceLine], left out while blank), and where to keep the file.
     */
    fun info(device: String, deviceLine: String): String =
        listOf(DataExport.intro(device), deviceLine.trim(), VaultPage.EXPORT_FILE)
            .filter { it.isNotEmpty() }
            .joinToString(LifePageRules.PARAGRAPH)

    /** "Saved navilife-export-2026-10-07.json": how much is in it is already said over it. */
    fun savedLine(fileName: String): String = "Saved $fileName"
}
