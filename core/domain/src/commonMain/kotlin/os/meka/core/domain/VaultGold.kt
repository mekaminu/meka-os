package os.meka.core.domain

/**
 * Walk-through 2026-12-06 A15 (g12b 3): the Vault drew "+ Add another document" in gold beside a filled gold "Export
 * everything" and a gold "Add a copy" under an opened document, with a lit status, the Vault key's waiting line, a
 * device's request line, its Allow and Ask again in gold too. The page keeps gold to its lead, "+ Add a document";
 * the rest reads in the page's ink: a copy action (Add a copy, Open copy, Open the email) and a lit status ("Renew
 * now") in the strong ink, Export everything on the Vault outlined in the hairline with its words in the strong ink
 * (on Your data, where it is the page's only action, it stays gold), and the Vault key's line, request line, Allow
 * and Ask again in the strong ink.
 */
object VaultGold {
    /** "+ Add a document" (another once one is kept) is the Vault's lead, its label gold. */
    const val ADD_ROW_IS_GOLD = true

    /** An opened document's Add a copy, Open copy and Open the email: the strong ink (the others stay grey). */
    const val COPY_ACTION_IS_GOLD = false

    /** A document's status while its renewal window is open ("Renew now · 3 weeks left"): the strong ink. */
    const val STATUS_IS_GOLD = false

    /** Export everything under the Vault's documents: outlined in the hairline, its words in the strong ink. */
    const val EXPORT_ON_VAULT_IS_GOLD = false

    /** The Vault key's waiting line, a device's request line, its Allow and Ask again: the strong ink. */
    const val KEY_IS_GOLD = false

    /** Whether Export everything is filled gold: only on Your data, where it is the one action. */
    fun exportIsGold(onVault: Boolean): Boolean = !onVault || EXPORT_ON_VAULT_IS_GOLD

    /** Whether anything beside the lead is gold on the Vault: never. */
    fun anyGoldBesideLead(): Boolean = COPY_ACTION_IS_GOLD || STATUS_IS_GOLD || EXPORT_ON_VAULT_IS_GOLD || KEY_IS_GOLD
}
