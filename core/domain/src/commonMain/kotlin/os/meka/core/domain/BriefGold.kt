package os.meka.core.domain

/**
 * Walk-through 2026-12-06 A15 (g5 8): the Brief drew three gold things at once: a gold Close, a gold "▶ Listen" and
 * the filled gold Got it. The page's one gold is now its lead: Got it while the brief is unread, and the ✓ that pops
 * once it is read. Close and Listen read in the strong ink, and the read brief's Done is a quiet button with its word
 * in the strong ink. (Warnings and chases due today keep their lit tone; they are states, not actions.)
 */
object BriefGold {
    /** Close (or "‹ Clock" over the bedside clock) at the top: the strong ink. */
    const val CLOSE_IS_GOLD = false

    /** "▶ Listen" / "■ Stop" under the date: its word in the strong ink on the raised pill. */
    const val LISTEN_IS_GOLD = false

    /** The read brief's Done under the ✓: a quiet button, its word in the strong ink. */
    const val DONE_IS_GOLD = false

    /** The lead: Got it, filled gold, while the brief is unread (the ✓ takes its place once read). */
    const val GOT_IT_IS_GOLD = true

    /** Whether anything beside the lead is gold: never. */
    fun anyGoldBesideLead(): Boolean = CLOSE_IS_GOLD || LISTEN_IS_GOLD || DONE_IS_GOLD
}
