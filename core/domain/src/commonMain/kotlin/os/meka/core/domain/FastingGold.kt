package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13, g4b 3 and 7): the **Fasting** page drew almost everything in
 * gold: the back link, the plan chip, the ring and its line, both pencils, End fast, More options, the whole "What's
 * happening now" card, the stages' dots, the week's line and rings, and History's dots and goals. It now keeps one gold
 * thing:
 *
 * - **the big ring** while a fast runs (its sweep, tip and burst), the one thing to read then;
 * - else **Start fast**, the one thing to tap, round a ring that is empty.
 *
 * Everything else is in the page's ink: a day or fast on goal in the strong ink, a short one in a grey, an early finding's
 * badge in its amber. The sheets the chip and tiles open keep their own gold ([ChoiceSheetGold]). The Fold and the Mac
 * both draw from here.
 */
object FastingGold {
    /** The big ring's sweep: drawn only while a fast runs, and the page's gold then. */
    fun ringIsGold(fasting: Boolean): Boolean = fasting

    /** The main button: Start fast is filled gold; End fast is outlined in ink, so the ring keeps the gold. */
    fun mainIsGold(fasting: Boolean): Boolean = !fasting

    /** ‹ Goals and habits, or Close. */
    const val BACK_IS_GOLD = false

    /** The plan chip, plain and while its sheet is open. */
    const val PLAN_IS_GOLD = false

    /** "2 h 30 to go · 12:00", "Next fast from 20:00", "You did it" and the week's "2 of 2 on goal". */
    const val LINE_IS_GOLD = false

    /** The Started and Goal tiles' pencils. */
    const val PENCIL_IS_GOLD = false

    /** Undo end, More options, Pick a day and time and what it unfolds (its chosen day, ‹ ›, Start fast until …). */
    const val ACTION_IS_GOLD = false

    /** "What's happening now": its heading, its fill and its edge. */
    const val NOW_IS_GOLD = false

    /** A stage's dot, the row he's in and a well-established badge. */
    const val STAGE_IS_GOLD = false

    /** This week's rings and today's name, and History's dots and "on goal". */
    const val PAST_IS_GOLD = false

    /** Whether anything on the page is gold beside its lead. */
    fun anyGoldBesideLead(): Boolean = BACK_IS_GOLD || PLAN_IS_GOLD || LINE_IS_GOLD || PENCIL_IS_GOLD || ACTION_IS_GOLD ||
        NOW_IS_GOLD || STAGE_IS_GOLD || PAST_IS_GOLD
}
