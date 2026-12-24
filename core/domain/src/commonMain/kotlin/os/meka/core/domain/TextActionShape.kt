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

    /**
     * Walk-through 2026-12-20 A14 (g17 14): a task's checklist had "Shop mode" by its label and "Untick all" over the
     * ticked items as bare words in the strong ink. Each is a compact pill now, on the raised fill, inside its 48 dp tap.
     */
    const val SHOP_MODE_IS_PILL = true

    /** The checklist's "Untick all" over its ticked items: a compact pill (g17 14). */
    const val UNTICK_ALL_IS_PILL = true

    /**
     * Your team's unfolded helper: "Whole day ›" was the one of its three pills drawn with no fill, so it read as a
     * caption beside Open and Pause (g17 14). It gets the same fill as its two siblings.
     */
    const val WHOLE_DAY_IS_FILLED = true

    /** Whether [label] is one of these answers drawn as a pill rather than bare words. */
    fun isPill(label: String): Boolean = when (label) {
        BoardFeedRules.TO_DAY -> TO_DAY_IS_PILL
        MailMomentRules.NOT_TODAY -> NOT_TODAY_IS_PILL
        ShopModeRules.OPEN -> SHOP_MODE_IS_PILL
        ChecklistRules.UNTICK_ALL -> UNTICK_ALL_IS_PILL
        TeamSimplerRules.WHOLE_DAY -> WHOLE_DAY_IS_FILLED
        else -> false
    }

    /** Whether a pill answer is ever gold: never; the lead beside it is. */
    const val PILL_IS_GOLD = false

    /**
     * Walk-through 2026-12-20 A14 (g08 10, g15 11): a Study lesson's Delete (and a module's Delete module) sat beside
     * Mark done in the same ink and fill, so nothing said it removes the lesson, and What Obi remembers' Forget all was a
     * quiet pill in the strong ink. A button that throws something away now says so in the critical red (its word, never a
     * red fill), at the same size as its neighbours, inside the whole 48 dp tap; it still asks first or offers Undo. On the
     * Mac the same words are destructive (red) in their menus.
     */
    const val DESTRUCTIVE_IS_RED = true

    /** Whether [label] throws something away, so it is drawn in the critical red. */
    fun isDestructive(label: String): Boolean = DESTRUCTIVE_IS_RED && when (label) {
        StudyRules.DELETE, StudyRules.DELETE_MODULE, CompanionMemoryRules.FORGET_ALL -> true
        else -> false
    }
}
