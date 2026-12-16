package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13: help in sentences on Dinners): a paragraph closed the page
 * saying again who else sees it and where the ingredients go, and beside the gold + Add its Close, Undo, the dinner or day
 * picked and a refused line were gold too. The help is behind the title's ⓘ ([MealsPageRules.INFO]) and the page keeps gold
 * for **+ Add** (or, while there are no favourites, its empty card's one button).
 *
 * Of the sheets only Shopping's has something that leads: **Add n ingredients to shopping**, while there is anything to
 * add. A dinner that can't be read is the calendar's amber; the rest is in ink. Both apps draw from here.
 */
object MealsGold {
    const val ADD_IS_GOLD = true
    /** Shopping's sheet: Add n ingredients to shopping. */
    const val SHOP_IS_GOLD = true
    const val CLOSE_IS_GOLD = false
    /** The dinner picked for a day, the days a favourite is planned on, and + Add's one choice. */
    const val CHOICE_IS_GOLD = false
    /** Undo, after Remove and after Add to shopping. */
    const val UNDO_IS_GOLD = false
    /** A favourite's sheet: Remove. */
    const val REMOVE_IS_GOLD = false
    /** A typed line with no dinner's name in it: amber, not gold. */
    const val WARNING_IS_GOLD = false
}
