package os.meka.core.domain

/**
 * Found and fixing week 8, A7 (g5a 4): on the open Fold, each of Today's columns scrolls under the fixed header and
 * fades its top over a whole row ([TodayColumnsRules.TOP_FADE_DP]) so nothing reads as sliced. Scrolled to its end, a
 * card that sat across the fade's lower edge stayed: its top dissolved, its bottom crisp, a ghost half-card at the top
 * of the column. At rest a scrolled column now starts on a whole item: everything in the fade's band (from the column's
 * top, or from under a pinned label, [PinnedHead]) is left undrawn, so the first thing drawn starts below the band, crisp.
 * While the column scrolls nothing is held back and the fade works as before. A card too tall to give up (more than
 * [MAX_HIDE_SHARE] of the column) keeps the fade, so the card being read never vanishes.
 *
 * The mirror of [DayListFoot] at a list's top. Pure layout arithmetic in pixels, so the Fold's columns and the tests
 * read the same rule.
 */
object TopWhole {
    /** At most this share of the column is left empty at its top to start it on a whole item. */
    const val MAX_HIDE_SHARE = 1f / 3f

    /** One laid-out item of the list: its top and bottom in the viewport. */
    data class Span(val top: Int, val bottom: Int)

    /**
     * Draw nothing above the returned line, or null when the band from [line] down [fadePx] holds nothing (or giving up
     * what's in it would empty more than [maxHidePx] under [line]). Every item that shows any part inside the band goes.
     */
    fun clipAt(spans: List<Span>, line: Int, fadePx: Int, maxHidePx: Int): Int? {
        val inBand = spans.filter { it.bottom > line && it.top < line + fadePx }
        if (inBand.isEmpty()) return null
        val at = inBand.maxOf { it.bottom }
        if (at - line > maxHidePx) return null
        return at
    }

    /** A column at rest: where its pinned label sits (null for none) and the line nothing is drawn above (null for none). */
    data class Rest(val headTop: Int?, val clipAt: Int?)

    /**
     * A column at rest with a section whose label may be pinned ([PinnedHead]). The band starts under the pinned label;
     * if giving up the band would leave the label over none of its own rows, the label goes too and the band starts at
     * the column's top. [viewportPx] sizes the most that may be left empty ([MAX_HIDE_SHARE]).
     */
    fun rest(spans: List<PinnedHead.Span>, headPx: Int, fadePx: Int, viewportPx: Int): Rest {
        val plain = spans.map { Span(it.top, it.bottom) }
        val maxHide = (viewportPx * MAX_HIDE_SHARE).toInt()
        val head = PinnedHead.headTop(spans, headPx)
        if (head != null) {
            val clip = clipAt(plain, PinnedHead.fadeStart(head, headPx), fadePx, maxHide)
            if (clip == null || spans.any { it.inSection && it.top >= clip }) return Rest(head, clip)
        }
        // The row carrying the section's own label is never given up (that was the headless card of g5a 2): while it is
        // whole in the band, the column draws as before.
        if (spans.any { it.first && it.top in 0 until fadePx }) return Rest(null, null)
        return Rest(null, clipAt(plain, 0, fadePx, maxHide))
    }
}
