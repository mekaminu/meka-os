package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13): the **choice sheet** every settings page opens (Quiet hours,
 * News's Topics, …) drew the chosen name, its dot and Close in gold, and Topics had a gold name and dot per lane. A sheet
 * now keeps one gold thing: **the chosen choice's dot** where one is chosen; **Done** where several may be ticked, whose
 * dots are then in the page's strong ink. With nothing chosen (Following, a day to move to) nothing is gold. Names, Close
 * and what a choice unfolds (quiet hours' − and +) are always in ink. The Fold draws from here; the Mac's choices are the
 * system's menus, which have no gold.
 */
object ChoiceSheetGold {
    const val NAME_IS_GOLD = false
    /** The − and + a choice unfolds in the sheet (quiet hours' From and Until). */
    const val STEPS_ARE_GOLD = false

    /** A choice's dot: gold only for the one choice in force. */
    fun dotIsGold(sheet: NotifyChoiceSheet, choice: NotifyChoice, several: Boolean): Boolean =
        !several && choice.lit && sheet.choices.count { it.lit } == 1

    /** The sheet's button: Done where several may be ticked, else Close, which only leaves. */
    fun buttonIsGold(several: Boolean): Boolean = several

    /**
     * Found and fixing, week 9, A14 (g13 12, g09 9, g15 12): a sheet's Close or Done sits under its choices, outside
     * their scroll, so a long sheet always shows its way out; an unchosen choice is an open ring in the third grey and
     * the chosen one fills, so the radio and the ticks read as choices. The mark is [MARK_DP] across, its ring [RING_DP].
     */
    const val BUTTON_PINNED = true
    const val UNCHOSEN_IS_RING = true
    const val MARK_DP = 14
    const val RING_DP = 2

    /**
     * Found and fixing, week 9, A14 (g06 8): a choice that adds something rather than picks it ("+ New list" last in
     * Habits' Showing sheet) is a button, not one of the radio's choices: no ring or dot, a button's role, and it is
     * never lit. Any choice whose label starts "+ " is one.
     */
    const val ADD_PREFIX = "+ "

    fun isAdd(choice: NotifyChoice): Boolean = choice.label.startsWith(ADD_PREFIX)

    /** Whether a choice draws the radio's mark (or the tick's box): every choice but an add. */
    fun hasMark(choice: NotifyChoice): Boolean = !isAdd(choice)
}
