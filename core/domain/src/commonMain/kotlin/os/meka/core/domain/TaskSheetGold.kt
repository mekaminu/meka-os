package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13, g5b 2 and g1b 2): the **task sheet** (a task opened from Today,
 * Needs you, Tomorrow, the Calendar or search) drew seven gold things: Close, When's and Repeat's values, "+ Add notes",
 * "+ Add an item", "Start from template" and Done. It now keeps gold for its one lead, the Done pill. Every value, link
 * and tick is in the page's ink, a chosen chip is filled with the strong ink, and an overdue When reads in red, as
 * Needs you's card does. Both apps draw from here.
 */
object TaskSheetGold {
    const val CLOSE_IS_GOLD = false
    /** When's, Remind me's, Repeat's and (Mac) Goal's value beside its name. */
    const val VALUE_IS_GOLD = false
    /** A chosen day, reminder or goal chip: filled with the strong ink, its words in the page's colour. */
    const val CHIP_IS_GOLD = false
    /** "+ Add notes", "+ Add an item", the templates' links, Shop mode, Untick all, a field's own Done, ‹ › and ✓. */
    const val LINK_IS_GOLD = false
    /** A ticked checklist item's circle. */
    const val TICK_IS_GOLD = false
    /** A template's Save: outlined in the strong ink; Done is still the lead ("All ticked" is a line over Done, no button). */
    const val SECOND_BUTTON_IS_GOLD = false

    /** Whether anything but Done is gold: never. */
    fun anyGoldBesideLead(): Boolean =
        CLOSE_IS_GOLD || VALUE_IS_GOLD || CHIP_IS_GOLD || LINK_IS_GOLD || TICK_IS_GOLD || SECOND_BUTTON_IS_GOLD

    /**
     * Done is the sheet's gold, unless the sheet is open beside a list that already has one ([besideLead]: Needs you with
     * its own Done → on the same screen); then it is outlined in the strong ink, so the screen keeps one.
     */
    fun doneIsGold(besideLead: Boolean): Boolean = !besideLead
}
