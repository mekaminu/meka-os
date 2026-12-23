package os.meka.core.domain

/**
 * Found and fixing, week 9, A10 (walk-through 2026-12-20, g01 11): the **task detail** (a task opened beside Needs you's
 * or Today's list on the open Fold and the Mac, or over it on the closed Fold) let its rows' scrolling part fill the
 * whole pane, so a short task (When, Remind me, Repeat, "+ Add notes") left a ~200 px empty band between its last row and
 * Done · Tomorrow · Someday at the pane's foot. The rows now take only their own height and the pills follow them; only
 * when the rows are taller than the pane do they scroll, the pills then staying in view at its foot. Both apps draw
 * from here.
 */
object TaskSheetLayout {
    /** The rows' scrolling part grows to fill the pane (pinning the pills to its foot): never. */
    const val ROWS_FILL_PANE = false

    /**
     * The rows' height in the pane: their own [rowsDp], never more than the room the pane has left for them
     * ([roomDp]), where they scroll. A row height not measured yet (negative) takes the room, as before.
     */
    fun rowsHeight(rowsDp: Float, roomDp: Float): Float =
        if (ROWS_FILL_PANE || rowsDp < 0f) roomDp else minOf(rowsDp, roomDp)

    /**
     * The empty band left between the rows and the pills (the room given to the rows that they don't use; what is
     * spare now sits under the pills): none unless the rows fill the pane by rule.
     */
    fun bandUnderRows(rowsDp: Float, roomDp: Float): Float = maxOf(0f, rowsHeight(rowsDp, roomDp) - maxOf(rowsDp, 0f))
}
