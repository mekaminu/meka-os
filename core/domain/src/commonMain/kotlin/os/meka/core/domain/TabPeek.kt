package os.meka.core.domain

/**
 * A row of pills that scrolls sideways when it doesn't fit (Money's tabs). Walk-through 2026-11-02, A14: on the cover
 * screen the fourth pill ("Trading") ended right at the screen's edge, so the row read as cut against the edge rather
 * than as one that scrolls. When the row overflows, each pill's side padding is nudged (never below [MIN_PAD], never
 * above [MAX_PAD]) so the screen's edge falls in the middle part of a pill: a clear peek that says "more this way".
 * A row that fits keeps its base padding. Non-AI, pure, in dp.
 *
 * Walk-through 2026-12-13, A7 (g2a 11): opened on Accounts, the row scrolls to its end and the left edge then cut
 * Spending to a lone "ng": a third of the pill showed, but that third was mostly the pill's own padding. A word cut at
 * its start reads as the end of a word, so the left edge is held to the word, not the pill: the padding chosen also
 * leaves the left edge at the row's end in a gap or showing at least [LEFT_WORD_MIN] of the cut label ([leftClean]),
 * and a scroll part way that would leave less of a word at the left edge, or a sliver of a pill at the right edge, moves
 * to the nearest offset that reads cleanly at both edges while the open pill stays whole ([edgesClean]).
 */
object TabPeekRules {
    const val MIN_PAD = 12f
    const val MAX_PAD = 22f

    /** The share of the cut pill that should show: between these, the edge reads as a peek. */
    const val PEEK_MIN = 0.3f
    const val PEEK_MAX = 0.7f

    /** At the left edge, the share of the cut pill's label (its word, not its padding) that must show. */
    const val LEFT_WORD_MIN = 0.5f

    /** How far past those shares a scroll first tries to keep each edge (A7: CI's shot came out 0.28 at a 0.3 boundary). */
    const val EDGE_MARGIN = 0.05f

    /**
     * The side padding for each pill. [labels] are the labels' widths, [start] the row's leading padding, [gap] the space
     * between pills, [viewport] the width the row is seen through, [base] the padding it would use.
     */
    fun padding(labels: List<Float>, start: Float, gap: Float, viewport: Float, base: Float): Float {
        if (labels.isEmpty() || viewport <= 0f) return base
        if (end(labels, start, gap, base) <= viewport - start) return base
        // Try paddings nearest the base first, in half-dp steps either way.
        val tries = buildList {
            add(base)
            var d = 0.5f
            while (base - d >= MIN_PAD || base + d <= MAX_PAD) {
                if (base - d >= MIN_PAD) add(base - d)
                if (base + d <= MAX_PAD) add(base + d)
                d += 0.5f
            }
        }
        // Both ends clean first (the right edge a peek at the start, the left edge no lone letters at the end), else the right.
        return tries.firstOrNull { p -> peeks(labels, start, gap, viewport, p) && leftClean(labels, start, gap, viewport, p) }
            ?: tries.firstOrNull { p -> peeks(labels, start, gap, viewport, p) } ?: base
    }

    /**
     * True when, at padding [pad] and the row scrolled to its end, the left edge falls in a gap or shows at least
     * [LEFT_WORD_MIN] of the cut pill's label and no more than [PEEK_MAX] of the pill (a pill missing only its first letters
     * reads as cut, not as a peek). Seen from the end, the row is its labels reversed with the same [start].
     */
    fun leftClean(labels: List<Float>, start: Float, gap: Float, viewport: Float, pad: Float): Boolean {
        var x = start
        for (w in labels.reversed()) {
            val pill = w + 2 * pad
            if (viewport < x) return true // in a gap
            if (viewport <= x + pill) return leftWord(viewport - x, w, pad) >= LEFT_WORD_MIN && (viewport - x) / pill <= PEEK_MAX
            x += pill + gap
        }
        return true
    }

    /** The share of a label [w] wide that shows when [shown] dp of its pill, counted from the pill's right end, is in view. */
    private fun leftWord(shown: Float, w: Float, pad: Float): Float = if (w <= 0f) 1f else ((shown - pad) / w).coerceIn(0f, 1f)

    /** True when, at padding [pad], the edge cuts a pill with between [PEEK_MIN] and [PEEK_MAX] of it showing. */
    fun peeks(labels: List<Float>, start: Float, gap: Float, viewport: Float, pad: Float): Boolean {
        var x = start
        for (w in labels) {
            val pill = w + 2 * pad
            if (viewport < x) return false // the edge falls in a gap
            if (viewport <= x + pill) {
                val shown = (viewport - x) / pill
                return shown in PEEK_MIN..PEEK_MAX
            }
            x += pill + gap
        }
        return false
    }

    /**
     * Walk-through 2026-11-08, A25: on the cover screen the row opened on Accounts with that pill cut to "Ac" at the right
     * edge, as the row didn't scroll to it. The sideways offset that shows the [chosen] pill whole, with the row's own
     * [start] padding clear on both sides of it, moving as little as possible from [current]: a pill already in view
     * keeps the row where it is. Clamped to the row's scroll range (the content is [start] + pills + [start]).
     */
    fun scrollTo(labels: List<Float>, start: Float, gap: Float, viewport: Float, pad: Float, chosen: Int, current: Float = 0f): Float {
        if (chosen !in labels.indices || viewport <= 0f) return current.coerceAtLeast(0f)
        val max = (end(labels, start, gap, pad) + start - viewport).coerceAtLeast(0f)
        var x = start
        for (i in 0 until chosen) x += labels[i] + 2 * pad + gap
        val right = x + labels[chosen] + 2 * pad
        var s = current
        if (x - start < s) s = x - start
        if (right + start > s + viewport) s = right + start - viewport
        s = s.coerceIn(0f, max)
        // A7: where both edges don't read as peeks (a word cut to a letter or two at the left, "ng", or a sliver of a pill at
        // the right), the nearest offset that keeps the open pill whole and both edges clean, in half-dp steps.
        // A margin clear of the thresholds first, so the screen's own rounding can't tip an edge back into a sliver.
        val lo = (right + start - viewport).coerceIn(0f, max)
        val hi = (x - start).coerceIn(0f, max)
        for (margin in listOf(EDGE_MARGIN, 0f)) {
            if (edgesClean(labels, start, gap, viewport, pad, s, margin)) return s
            var d = 0.5f
            while (s - d >= lo || s + d <= hi) {
                if (s - d >= lo && edgesClean(labels, start, gap, viewport, pad, s - d, margin)) return s - d
                if (s + d <= hi && edgesClean(labels, start, gap, viewport, pad, s + d, margin)) return s + d
                d += 0.5f
            }
        }
        return s
    }

    /**
     * True when, with the row scrolled by [s], the left edge is in a gap or shows at least [LEFT_WORD_MIN] of the cut word,
     * and the right edge is in a gap or shows at least [PEEK_MIN] of the cut pill.
     */
    fun edgesClean(labels: List<Float>, start: Float, gap: Float, viewport: Float, pad: Float, s: Float, margin: Float = 0f): Boolean {
        var x = start
        for (w in labels) {
            val pill = w + 2 * pad
            val l = x - s
            if (l < 0f && l + pill > 0f && leftWord(l + pill, w, pad) < LEFT_WORD_MIN + margin) return false
            if (l < viewport && l + pill > viewport && (viewport - l) / pill < PEEK_MIN + margin) return false
            x += pill + gap
        }
        return true
    }

    private fun end(labels: List<Float>, start: Float, gap: Float, pad: Float): Float =
        start + labels.sumOf { (it + 2 * pad).toDouble() }.toFloat() + gap * (labels.size - 1)
}
