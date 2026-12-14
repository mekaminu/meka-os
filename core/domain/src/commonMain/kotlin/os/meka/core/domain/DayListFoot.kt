package os.meka.core.domain

/**
 * Found and fixing week 8, A7 (g4a 5): on the open Fold's Week board, Wednesday's last row ("Book the MOT") still sat
 * sliced through its tick by the add bar; week 7's fade only softened the cut. At rest, a Day list whose rows run on
 * below its foot now ends on a whole row: everything below the last row that fits is left undrawn, and a quiet
 * "↓ 2 more" line in the freed room says how many tasks a scroll shows. While the list scrolls, nothing is held back.
 *
 * Pure layout arithmetic in pixels, so the Fold's list and the tests read the same rule.
 */
object DayListFoot {
    /** One laid-out item of the list: its top and bottom in the viewport, and how many task rows come after it. */
    data class Span(val top: Int, val bottom: Int, val rowsAfter: Int)

    /** Draw nothing below [clipAt]; [moreRows] > 0 puts the cue line under it. */
    data class Foot(val clipAt: Int, val moreRows: Int)

    /**
     * The list's foot at rest. Null when nothing is cut (or nothing whole fits), so the list draws as it is.
     * [spans] are the visible items in order; [viewportEnd] the list's bottom edge; [cuePx] the room the cue line needs.
     */
    fun foot(spans: List<Span>, viewportEnd: Int, cuePx: Int): Foot? {
        if (spans.none { it.bottom > viewportEnd }) return null
        val whole = spans.lastOrNull { it.bottom <= viewportEnd } ?: return null
        if (whole.rowsAfter == 0) return Foot(whole.bottom, 0)
        // Rows wait below: leave room for the cue, giving up a whole row if the cut one left too little.
        val kept = spans.lastOrNull { it.bottom <= viewportEnd - cuePx } ?: return null
        return Foot(kept.bottom, kept.rowsAfter)
    }

    /** "↓ 1 more" · "↓ 3 more": the tasks a scroll brings into view. */
    fun moreLine(rows: Int): String = "↓ $rows more"

    /** Read aloud in place of the arrow. */
    fun moreSpoken(rows: Int): String = if (rows == 1) "1 more task below" else "$rows more tasks below"
}
