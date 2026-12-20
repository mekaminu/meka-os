package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13: help in sentences on Emergency card): a paragraph closed the
 * page saying again who sees the card and what is turned away, and beside the gold + Add its Close, the part picked and a
 * refused line were gold too. The help is behind the title's ⓘ ([EmergencyPageRules.INFO]) and the page keeps gold for
 * **+ Add** (or, while nothing is on it, its empty card's one button).
 *
 * A line's own sheet holds nothing that leads: its details are the point, so nothing there is gold. A line turned away is
 * the calendar's amber; the rest is in ink. Both apps draw from here.
 */
object EmergencyGold {
    const val ADD_IS_GOLD = true
    const val CLOSE_IS_GOLD = false
    /** The part picked in + Add's sheet. */
    const val CHOICE_IS_GOLD = false
    /** A sheet's Save, shown while the field holds a change (walk-through 2026-12-20 A2): in ink, the change is his own. */
    const val SAVE_IS_GOLD = false
    /** A line's sheet: Remove. */
    const val REMOVE_IS_GOLD = false
    /** A line turned away (a password, a PIN, an account number): amber, not gold. */
    const val WARNING_IS_GOLD = false
}
