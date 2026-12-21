package os.meka.core.domain

/**
 * Found and fixing week 9, A5 (g04 9): a sheet whose chips scroll between its head and a fixed foot (Money's payment
 * sheet: categories, then Need · Shared · Always shared · Side hustle over Done) could open with its lower edge across a
 * row of chips, so the fourth mark read as sliced behind Done. At rest the scrolling body now ends where a row starts:
 * the row the edge would cut waits whole below, under the "more below" fade, for a scroll.
 *
 * The mirror of [TopWhole] at a body's foot. Pure layout arithmetic in pixels, measured as laid out unscrolled, so the
 * Fold's sheet and the tests read the same rule.
 */
object BottomWhole {
    /** The body never gives up more than this share of the room it has to end on a whole row. */
    const val MAX_TRIM_SHARE = 1f / 3f

    /**
     * The body's height, in px from its top, that ends just above the first row its full [room] would cut, or null to
     * keep [room] (nothing is cut, or ending on a whole row would give up more than [MAX_TRIM_SHARE] of it). [spans] are
     * the body's pieces (one per chip or line) as laid out from the body's top, unscrolled; pieces of one row share a top.
     */
    fun cap(spans: List<TopWhole.Span>, room: Int, gapPx: Int): Int? {
        if (room <= 0) return null
        val cutTop = spans.filter { it.top < room && it.bottom > room }.minOfOrNull { it.top } ?: return null
        // Every piece wholly above the cut row ends before its top; the body stops half a gap under the last of them.
        val above = spans.filter { it.bottom <= cutTop }.maxOfOrNull { it.bottom } ?: return null
        val height = minOf(cutTop, above + (gapPx + 1) / 2)
        return height.takeIf { room - it <= (room * MAX_TRIM_SHARE).toInt() && it > 0 }
    }
}
