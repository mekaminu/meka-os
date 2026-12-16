package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13: help in sentences on Car): a car's Bluetooth sheet opened on
 * three paragraphs and + Add's parking timer on another, and beside the gold + Add its Close, Undo, a refused line, a
 * timer running out and, in the sheets, every price, pick and Close were gold too. The help is behind the title's ⓘ
 * ([CarPageRules.INFO]) and the page keeps gold for **+ Add** ([CarPageRules.gold]; on a blank page, its one button).
 *
 * A sheet over the page has at most one gold thing. A parked car's: Find my car, then, once the arrow shows, the arrow
 * itself within 15 m. The Fuel sheet's: Allow or Look again, only while there are no prices to read ([fuelActionIsGold]).
 * A forecourt's: Directions. A car's Bluetooth: Allow, while the spot can't be saved without a tap. A refused line, a
 * timer in its last ten minutes and Bluetooth being off are the calendar's amber; the rest is in ink. Both apps draw
 * from here.
 */
object CarGold {
    const val ADD_IS_GOLD = true
    const val CLOSE_IS_GOLD = false
    /** The kind picked in + Add's sheet, and the car picked there. */
    const val CHOICE_IS_GOLD = false
    const val UNDO_IS_GOLD = false
    /** A refused line, a timer running out or ended, Bluetooth off on the phone: amber, not gold. */
    const val WARNING_IS_GOLD = false
    /** The cheapest forecourt's price, the fuel a car takes, the device it's linked to, a parked car's bay. */
    const val PICK_IS_GOLD = false

    /** A forecourt's sheet: Directions. */
    const val DIRECTIONS_IS_GOLD = true

    /** A parked car's sheet: Photo of the bay (or Retake). */
    const val PHOTO_IS_GOLD = false

    /** A car's Bluetooth sheet: Allow, shown only until location is allowed all the time. */
    const val ALWAYS_ALLOW_IS_GOLD = true

    /** A parked car's sheet: Find my car, until the arrow shows (then Hide the arrow is in ink). */
    fun findIsGold(arrowShown: Boolean): Boolean = !arrowShown

    /** The Fuel sheet's Allow or Look again: gold while it is what gets the prices, in ink once they are there to read. */
    fun fuelActionIsGold(fuel: FuelView): Boolean = fuel.blocks.none { it.rows.isNotEmpty() } &&
        fuel.state in setOf(FuelRules.NO_LOCATION, FuelRules.LOADING, FuelRules.FAILED, FuelRules.OFFLINE)
}
