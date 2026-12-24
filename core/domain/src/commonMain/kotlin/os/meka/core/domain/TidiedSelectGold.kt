package os.meka.core.domain

/**
 * Found and fixing, week 9, A15 (g02 3): All tidied mail while selecting wore about five gold things at once: Close at the
 * top, the Done pill that ends selecting, every picked email's tick (filled gold), and Put back N. Picking is not
 * deciding; the page keeps one gold thing to tap, the move that acts on what was picked:
 *  - Close is the strong ink ([CLOSE_IS_GOLD]; the Mac's raised pill, not a filled gold button);
 *  - Done (stop selecting) is the strong ink ([DONE_IS_GOLD]);
 *  - a picked email's tick fills with the strong ink, not gold ([TICK_IS_GOLD]);
 *  - Select all / Clear stays the quiet grey, Trash N the critical red;
 *  - Put back N, once something that can be put back is picked, is the one gold ([PUT_BACK_IS_GOLD]).
 * Shared by the Fold and the Mac. Non-AI, pure, unit-tested.
 */
object TidiedSelectGold {
    const val CLOSE_IS_GOLD = false
    const val DONE_IS_GOLD = false
    const val TICK_IS_GOLD = false
    const val PUT_BACK_IS_GOLD = true

    /** How many gold things the page draws while selecting with [bar] shown: Put back N, when offered, and nothing else. */
    fun goldCount(bar: ArchivedSelectBar): Int =
        (if (CLOSE_IS_GOLD) 1 else 0) + (if (DONE_IS_GOLD) 1 else 0) +
            (if (bar.putBack != null && PUT_BACK_IS_GOLD) 1 else 0)

    /** How many gold ticks [picked] picked emails draw: none. */
    fun goldTicks(picked: Int): Int = if (TICK_IS_GOLD) picked else 0
}
