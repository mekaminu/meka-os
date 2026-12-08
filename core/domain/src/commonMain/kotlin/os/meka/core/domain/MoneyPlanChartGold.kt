package os.meka.core.domain

/**
 * Walk-through 2026-12-06 A15 (g2a 8, g2b 4): beside Plan's one gold button ([MoneyPlanLayout.lead]) its charts and
 * tiles drew gold too: the sliders (What if I save…, What if I cut…, the clear plan's), the forecast's 6th and 12th
 * bars and their totals, the lit LEFT OVER tile, the cut's "£0 a month", Stop counting's gold words, fun money's bar
 * and the cap row's "Set ›". They now read in the page's ink: a slider's knob and filled track and the key bars in the
 * strong ink (the other bars a faint strong ink), a lit tile on the plain raised fill with its label and figure in the
 * strong ink (an unlit label stays grey), the cut's figure, Stop counting's words, the cap row's Set in the strong
 * ink, fun money's bar the strong ink, and an outlined Start counting outlined in the hairline. Below zero still shows
 * in the alarm tone. A no-spend day's dot keeps its gold: it marks a good day, like a met habit on Review.
 */
object MoneyPlanChartGold {
    /** A slider's knob and filled track are the strong ink, never gold. */
    const val SLIDER_IS_GOLD = false

    /** The forecast's bars (the 6th and 12th solid, the rest faint) and the totals over them are the strong ink. */
    const val BAR_IS_GOLD = false

    /** A lit tile (LEFT OVER) is the plain raised fill with its label and figure in the strong ink. */
    const val TILE_IS_GOLD = false

    /** What if I cut…'s "£20 a month" is the strong ink. */
    const val CUT_IS_GOLD = false

    /** Start / Stop counting's words and outline: strong words, the hairline outline; only Plan's lead may be gold. */
    const val COUNT_IS_GOLD = false

    /** Fun money's bar is the strong ink. */
    const val FUN_BAR_IS_GOLD = false

    /** The cap row's "Set ›" is the strong ink. */
    const val SET_IS_GOLD = false

    /** A no-spend day's dot keeps its gold: a good day, like a met habit. */
    const val GOOD_DAY_IS_GOLD = true

    /** Whether anything on Plan's charts and tiles, besides a good day's dot, is gold: never. */
    fun anyGold(): Boolean =
        SLIDER_IS_GOLD || BAR_IS_GOLD || TILE_IS_GOLD || CUT_IS_GOLD || COUNT_IS_GOLD || FUN_BAR_IS_GOLD || SET_IS_GOLD
}
