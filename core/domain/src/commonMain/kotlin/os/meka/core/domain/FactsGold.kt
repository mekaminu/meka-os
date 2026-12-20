package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13: help in sentences on What Navilife knows): a paragraph closed
 * the page saying what its ⓘ already said, and beside the gold + Add its Close, the kind picked, "Kept from AI", Copy
 * and a refused line were gold too. The help is behind the title's ⓘ ([FactsPageRules.INFO]) and the page keeps gold for
 * **+ Add** (or, while nothing is in, its empty card's one button).
 *
 * A fact's own sheet keeps gold for **Copy**, what a fact is opened for (a form to fill, a number to read out). A line
 * turned away is the calendar's amber; the rest is in ink. Both apps draw from here.
 */
object FactsGold {
    const val ADD_IS_GOLD = true
    const val CLOSE_IS_GOLD = false
    /** The kind picked in + Add's sheet. */
    const val CHOICE_IS_GOLD = false
    /** A fact's sheet: its Copy, the one gold thing there. */
    const val COPY_IS_GOLD = true
    /** "Kept from AI" under a fact: how it stands, not something to tap. */
    const val KEPT_IS_GOLD = false
    /** A sheet's Save, shown while the field holds a change (walk-through 2026-12-20 A2): in ink, the change is his own. */
    const val SAVE_IS_GOLD = false
    /** Keep from AI, Let Navilife use it and Remove. */
    const val OTHER_ACTION_IS_GOLD = false
    /** A line turned away (a password, a card number): amber, not gold. */
    const val WARNING_IS_GOLD = false
}
