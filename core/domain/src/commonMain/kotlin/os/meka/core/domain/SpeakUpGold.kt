package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13, g8a 3 and g8b 6): **Speaking up** drew Close, How it works and
 * Mute's button in gold. The page now keeps gold for **Mute's button** (Mute for 2 hours, then Speak again now), the one
 * thing it does rather than sets; Close and what each row says are in the page's ink, and the how-to is behind the
 * title's ⓘ ([SpeakUpRules.INTRO]), as on every other page. Both apps draw from here.
 */
object SpeakUpGold {
    /** Mute for 2 hours / Speak again now, filled. */
    const val MUTE_IS_GOLD = true

    const val CLOSE_IS_GOLD = false
    /** "Not muted" / "Muted till 19:15". */
    const val STATUS_IS_GOLD = false

    /** Whether anything on the page is gold beside Mute's button. */
    fun anyGoldBesideLead(): Boolean = CLOSE_IS_GOLD || STATUS_IS_GOLD
}
