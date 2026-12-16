package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13, g2a 8): **Money's Import, export and delete sheet** drew Import
 * a statement file, Export all payments and the delete question's Delete in gold over a gold Done. Now the sheet has one
 * gold thing, the one to do next: "Import a statement file" once the account is named ([importIsGold]), else Done
 * ([doneIsGold]). While the file is being read, and once it's in (the name clears), that's Done again.
 *
 * Export is in the strong ink, and the Delete that really deletes takes the critical red its first tap has, never the
 * colour of the thing to do next. Both apps draw from here.
 */
object MoneyDataGold {
    /** "Export all payments (CSV)". */
    const val EXPORT_IS_GOLD = false
    /** The delete question's own "Delete": the critical red. */
    const val DELETE_IS_GOLD = false

    /** "Import a statement file": the lead once [account] names where it goes, until the file is being read ([busy]). */
    fun importIsGold(account: String, busy: Boolean): Boolean = account.isNotBlank() && !busy

    /** Done: the lead whenever Import isn't. */
    fun doneIsGold(account: String, busy: Boolean): Boolean = !importIsGold(account, busy)

    /** The account field after an import: cleared once the file is in, kept to try again when it was refused or retyped. */
    fun accountAfter(imported: String, refused: Boolean, typedNow: String): String =
        if (!refused && typedNow == imported) "" else typedNow

    /** Whether anything but the lead is gold: never. */
    fun anyGoldBesideLead(): Boolean = EXPORT_IS_GOLD || DELETE_IS_GOLD
}
