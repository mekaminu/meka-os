package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13: help in sentences on Bins): the Council's dates sheet held two
 * paragraphs, a bin's and a one-off's sheet a sentence each, and beside the gold + Add its Close, a bin's next collection,
 * the reminder's time and a refused line were gold too. The help is behind the title's ⓘ ([BinsPageRules.info]) and the page
 * keeps gold for **+ Add** (or, while there are no bins, its empty card's one button).
 *
 * Of the sheets only Council's dates has something that leads: **Use the council's dates**, while his own days are in use
 * ([councilIsGold]). A line or a file that can't be read is the calendar's amber; the rest is in ink. Both apps draw from
 * here.
 */
object BinsGold {
    const val ADD_IS_GOLD = true
    const val CLOSE_IS_GOLD = false
    /** The kind picked in + Add's sheet. */
    const val CHOICE_IS_GOLD = false
    /** The reminder's time as it stands. */
    const val PICK_IS_GOLD = false
    const val REMOVE_IS_GOLD = false
    /** A typed line or a calendar file that couldn't be read: amber, not gold. */
    const val WARNING_IS_GOLD = false

    /** Council's dates: Use the council's dates leads until they are in use; then Pick a newer calendar is in ink. */
    fun councilIsGold(view: BinsView): Boolean = view.councilLine == null
}
