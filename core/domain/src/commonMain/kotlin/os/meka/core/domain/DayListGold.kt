package os.meka.core.domain

/**
 * Found and fixing, week 9, A15 (walk-through 2026-12-20, g07 10, "many gold things"): the Day list drew gold on its
 * Close (or the Mac's "‹ Day list"), a board column's total pill, the done bar, a done row's filled check, the chips'
 * picked edge (Times on, Say them while listening), the Say chip's mic at rest, the Undo bar's Undo and the strip's
 * pill in view filled gold, beside its gold + that adds a task. The Day list now keeps **one gold thing to tap: + (the
 * add bar's disc)**; the open Fold's columns each have their own add bar, so each column's + is its one.
 *
 * One mark stays in the brass because it is not an action: today's number on the strip when today isn't in view, the
 * now mark, as Today's header clock ([TodayGold.CLOCK_IS_NOW_MARK]). Drag's landing ring shows only while a task is
 * held, so it keeps the brass. Everything else is in the page's ink:
 *
 * - Close is the strong ink ([PageCloseRules]); a column's total is the strong ink on the raised surface;
 * - the done bar fills in the strong ink, and a done row's check is the strong ink with the page's colour in it;
 * - a picked chip's edge is the strong ink, and Say them's mic is the strong ink, gold only while it listens;
 * - Undo on the bar is the strong ink, as on Tomorrow ([TomorrowPageRules.UNDO_IS_GOLD]);
 * - the strip's day in view is filled in the strong ink with the page's colour for its letters, as a picked day is
 *   on Work mode.
 *
 * Non-AI and pure; the Fold and the Mac both draw from here.
 */
object DayListGold {
    /** The lead: the add bar's + disc. */
    const val ADD_IS_GOLD = true

    const val CLOSE_IS_GOLD = false
    /** A board column's total pill ("2 h 15"). */
    const val TOTAL_IS_GOLD = false
    /** The bar that fills as the day's planned minutes are done. */
    const val BAR_IS_GOLD = false
    /** A done row's filled check. */
    const val DONE_TICK_IS_GOLD = false
    /** A picked chip's edge (Times on, Say them listening). */
    const val CHIP_EDGE_IS_GOLD = false
    const val UNDO_IS_GOLD = false
    /** The strip's pill for a day in view. */
    const val PILL_IN_VIEW_IS_GOLD = false

    /** Say them's mic: the strong ink at rest, gold only while listening (as Ask Obi's money mic, [MoneyChatGold]). */
    fun micIsGold(listening: Boolean): Boolean = listening

    /** Today's number on the strip, when today isn't the day in view: the now mark, not an action. */
    fun todayNumberIsBrass(inView: Boolean): Boolean = !inView

    /** Drag's landing ring on a pill or column: brass, only while a task is held over it. */
    fun landingRingIsGold(held: Boolean): Boolean = held

    /** Whether anything at rest on the Day list that you tap is gold beside +: never. */
    fun anyGoldBesideAdd(listening: Boolean = false): Boolean = CLOSE_IS_GOLD || TOTAL_IS_GOLD || BAR_IS_GOLD ||
        DONE_TICK_IS_GOLD || CHIP_EDGE_IS_GOLD || UNDO_IS_GOLD || PILL_IN_VIEW_IS_GOLD || micIsGold(listening)

    /** How many gold things a day's list shows at rest with something done and the Undo bar up: + alone. */
    fun goldCount(listening: Boolean = false): Int = listOf(ADD_IS_GOLD, CLOSE_IS_GOLD, TOTAL_IS_GOLD, BAR_IS_GOLD,
        DONE_TICK_IS_GOLD, CHIP_EDGE_IS_GOLD, UNDO_IS_GOLD, PILL_IN_VIEW_IS_GOLD, micIsGold(listening)).count { it }
}
