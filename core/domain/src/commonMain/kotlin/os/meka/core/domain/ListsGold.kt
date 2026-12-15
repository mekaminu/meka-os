package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13, g7a 11): **Lists** drew gold on the due line, the tabs with
 * something due, every due row, an opened row's every action and lit chip, Renewals' badges and first button, Shop mode
 * and Clear, all beside its gold + Add. The page now keeps gold for **+ Add**; what is due reads in the strong ink beside
 * the quiet grey of what isn't, and an opened renewal's first button is filled in the strong ink.
 *
 * A sheet over the page has its own one gold thing: + Add's form its Add (once something is typed), a renewal's Edit its
 * Done, and Shop mode its Done. Both apps draw from here.
 */
object ListsGold {
    const val ADD_IS_GOLD = true

    /** "1 promise due · 1 to chase" under the title. */
    const val DUE_LINE_IS_GOLD = false
    /** A tab with something due. */
    const val TAB_IS_GOLD = false
    /** A due row's line ("Casey · due today"). */
    const val ROW_DUE_IS_GOLD = false
    /** An opened row's actions (Kept, Chased, Do it now, Add another car, Undo). */
    const val ROW_ACTION_IS_GOLD = false
    /** The chosen chip, on a row or in a sheet. */
    const val CHIP_IS_GOLD = false
    /** A renewal's "cancel in 2 days" and its Cancel by tile. */
    const val BADGE_IS_GOLD = false
    /** An opened renewal's first button (Renewed, Paid, Put it back). */
    const val CARD_BUTTON_IS_GOLD = false
    /** Shopping's Shop mode and Clear. */
    const val LINK_IS_GOLD = false
    /** Something got, ticked on the list and in Shop mode. */
    const val TICK_IS_GOLD = false

    /** Whether anything on the page is gold beside + Add. */
    fun anyGoldBesideLead(): Boolean = DUE_LINE_IS_GOLD || TAB_IS_GOLD || ROW_DUE_IS_GOLD || ROW_ACTION_IS_GOLD ||
        CHIP_IS_GOLD || BADGE_IS_GOLD || CARD_BUTTON_IS_GOLD || LINK_IS_GOLD || TICK_IS_GOLD

    /** + Add's sheet: the form's Add leads; the list chosen and Close are in ink. */
    const val SHEET_ADD_IS_GOLD = true
    const val SHEET_CHOICE_IS_GOLD = false
    const val SHEET_CLOSE_IS_GOLD = false
    /** A renewal's Edit sheet: its Done. */
    const val EDIT_DONE_IS_GOLD = true

    /** Whether anything in + Add's sheet is gold beside the form's Add. */
    fun anyGoldBesideSheetLead(): Boolean = SHEET_CHOICE_IS_GOLD || SHEET_CLOSE_IS_GOLD || CHIP_IS_GOLD
}
