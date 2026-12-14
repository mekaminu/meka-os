package os.meka.core.domain

/**
 * Found and fixing week 8, A7 (g5a 2): on the open Fold, once the right column scrolled to the evening, the Schedule's
 * label went under the column's top fade with the card's first rows, so the column showed a headless, faded card. Now
 * a section's label stays pinned at the column's top while any of its rows are still in view, the column's top fade
 * starts under it (rows dissolve below the label, never through it), and once the section's rows left in view are
 * shorter than the label, it goes, whole: a label riding up with them showed a 2 dp sliver under the header on the
 * open Fold's end shot. At rest nothing is pinned: the label is the one in the list, where it always was.
 *
 * Pure layout arithmetic in pixels, so the Fold's list and the tests read the same rule.
 */
object PinnedHead {
    /** One laid-out item of the list: its top and bottom in the viewport; [inSection] for the section's rows, [first] for its first one. */
    data class Span(val top: Int, val bottom: Int, val inSection: Boolean, val first: Boolean = false)

    /**
     * Where the pinned label's top sits (always 0, whole), or null when nothing is pinned: the section's first row
     * (which carries the label) is still whole at the top, or what is left of the section in view is shorter than the
     * label. [headPx] is the label's height with its gap.
     */
    fun headTop(spans: List<Span>, headPx: Int): Int? {
        val section = spans.filter { it.inSection }
        if (section.isEmpty()) return null
        if (section.any { it.first && it.top >= 0 }) return null
        val last = section.last()
        if (last.bottom < headPx) return null
        return 0
    }

    /** How far down the column's top fade starts: under the pinned label, or at the edge when none is pinned. */
    fun fadeStart(headTop: Int?, headPx: Int): Int = headTop?.let { maxOf(0, it + headPx) } ?: 0
}
