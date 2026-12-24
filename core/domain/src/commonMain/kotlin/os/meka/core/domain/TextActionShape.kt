package os.meka.core.domain

/**
 * Walk-through 2026-12-20 A14 (g01 10): Needs you's "To a day…" under a decision card and the ten-minute inbox's
 * "Not today" beside Start were bare words, so they read as captions rather than things to tap. Each is now a small
 * pill, as every quiet Remove, Done and Undo has been since week 8 (A15: no bare small words to tap): drawn 32 dp tall
 * on a fill that shows against what it sits on, inside the whole 48 dp tap, never gold (the screen's one gold stays
 * its lead: the card's Done → or Mail's Start).
 */
object TextActionShape {
    /** The stack's "To a day…": a small pill in the strong ink. */
    const val TO_DAY_IS_PILL = true

    /** The ten-minute inbox's "Not today" beside Start: a compact pill in the secondary grey (the quiet answer). */
    const val NOT_TODAY_IS_PILL = true

    /** Whether [label] is one of these answers drawn as a pill rather than bare words. */
    fun isPill(label: String): Boolean = when (label) {
        BoardFeedRules.TO_DAY -> TO_DAY_IS_PILL
        MailMomentRules.NOT_TODAY -> NOT_TODAY_IS_PILL
        else -> false
    }

    /** Whether a pill answer is ever gold: never; the lead beside it is. */
    const val PILL_IS_GOLD = false
}
