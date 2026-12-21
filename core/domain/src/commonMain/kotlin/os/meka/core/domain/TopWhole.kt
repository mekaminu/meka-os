package os.meka.core.domain

/**
 * Found and fixing week 8, A7 (g5a 4): on the open Fold, each of Today's columns scrolls under the fixed header and
 * fades its top over a whole row ([TodayColumnsRules.TOP_FADE_DP]) so nothing reads as sliced. Scrolled to its end, a
 * card that sat across the fade's lower edge stayed: its top dissolved, its bottom crisp, a ghost half-card at the top
 * of the column. At rest a scrolled column starts on a whole item ([settle]); while it scrolls the fade works as before.
 *
 * The mirror of [DayListFoot] at a list's top. Pure layout arithmetic in pixels, so the Fold's columns and the tests
 * read the same rule.
 */
object TopWhole {
    /** At most this share of the column is moved at rest to start it on a whole item. */
    const val MAX_SHIFT_SHARE = 1f / 3f

    /** One laid-out item of the list: its top and bottom in the viewport. */
    data class Span(val top: Int, val bottom: Int)

    /**
     * Found and fixing week 9, A5 (g09 1, 2): leaving the fade's band undrawn at rest made dead bands on the open Fold
     * (a whole Setup card's worth of black above the column's first item, a "Navilife health" line ghosting in the fade
     * over it, the Schedule's card cut flat under an empty band). A column at rest now settles on a whole item instead:
     * nothing is hidden, and what the column's top [line] cuts glides whole into view ([Settle.shift] < 0, the nearer
     * way while the list can still scroll on) or out of it, the next item landing on the line ([Settle.shift] > 0;
     * [Settle.tail] is the room added under the list's end when it can't scroll that far). Once nothing is cut the
     * column is [Settle.whole]: its top fade goes, so the first item is drawn crisp from its top. A cut card that would
     * move more than [maxShiftPx] either way is the one being read: it stays, under the fade. [gapPx] is the list's gap
     * between items; [roomBelowPx] how far the list can still scroll on (0 at its end).
     */
    fun settle(spans: List<Span>, line: Int, gapPx: Int, maxShiftPx: Int, roomBelowPx: Int): Settle {
        val cut = spans.sortedBy { it.top }.firstOrNull { it.top < line && it.bottom > line } ?: return Settle.WHOLE
        val back = line - cut.top
        val on = cut.bottom + gapPx - line
        val reveal = back.takeIf { it <= maxShiftPx && roomBelowPx > 0 }
        val forward = on.takeIf { it <= maxShiftPx }
        return when {
            reveal != null && (forward == null || reveal <= forward) -> Settle(-reveal)
            forward != null -> Settle(forward, tail = (forward - maxOf(0, roomBelowPx)).coerceAtLeast(0))
            else -> Settle.KEEP
        }
    }

    /** What a column at rest does: scroll by [shift] px (after adding [tail] px under its end); [whole] when nothing is cut. */
    data class Settle(val shift: Int, val tail: Int = 0, val whole: Boolean = false) {
        companion object {
            val WHOLE = Settle(0, whole = true)
            val KEEP = Settle(0)
        }
    }
}
