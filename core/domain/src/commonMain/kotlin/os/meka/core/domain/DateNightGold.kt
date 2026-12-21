package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13, g13a 3: "'Turn off' reads as a label; four gold things; chips
 * wrap with big gaps"): the evening's sheet lit the weekday, the time and the first night in gold with a gold Close under
 * them, and beside the gold + Add the page's own Close was gold too. The page keeps gold for **+ Add** (or, while date
 * night is off, its empty card's one button).
 *
 * A night's sheet leads with **Mark as booked**, until it is. The evening's sheet has nothing that leads: each pick saves as it is
 * tapped, so the picks, Turn off (a whole outlined pill) and Close are in ink. Both apps draw from here.
 */
object DateNightGold {
    const val ADD_IS_GOLD = true
    const val CLOSE_IS_GOLD = false
    /** The weekday, the time and the first night picked in the evening's sheet. */
    const val CHOICE_IS_GOLD = false
    const val OFF_IS_GOLD = false
    /** A night's sheet: Skip this one, or Keep it. */
    const val SKIP_IS_GOLD = false

    /** A night's sheet: Mark as booked leads until the night is booked (then Mark as not booked is a quiet pill). */
    fun bookIsGold(r: DateNightRow): Boolean = DateNightPageRules.canBook(r) && !r.booked
}
