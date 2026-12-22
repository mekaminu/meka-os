package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13: help in sentences on Leave): a paragraph closed the page saying
 * again what the title's ⓘ already said ([LeavePageRules.INFO]), and beside the gold + Add its Close, the steppers' − and +,
 * a stretch's note, days over the allowance and a refused line were gold too. The page keeps gold for **+ Add** (or, while
 * nothing is booked, its empty card's one button).
 *
 * Of the sheets a school holiday's leads with **Book n days**, while any are open, and + Add's with its **Add** (week 9, A8). Days over the
 * allowance, a holiday to book soon and a line that can't be read are the calendar's amber; the rest is in ink. Both apps
 * draw from here.
 */
object LeaveGold {
    const val ADD_IS_GOLD = true
    /** A school holiday's sheet: Book n days. */
    const val BOOK_IS_GOLD = true
    const val CLOSE_IS_GOLD = false
    /** + Add's sheet: its Add under the field (week 9, A8), the sheet's lead as Book is a holiday's. */
    const val SHEET_ADD_IS_GOLD = true
    /** + Add's one choice. */
    const val CHOICE_IS_GOLD = false
    /** Allowance's sheet: − and +. */
    const val STEPPER_IS_GOLD = false
    /** A stretch's sheet: Remove. */
    const val REMOVE_IS_GOLD = false
    /** Days over the allowance, a holiday to book soon, a typed line with no date in it: amber, not gold. */
    const val WARNING_IS_GOLD = false
}
