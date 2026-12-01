package os.meka.core.domain

/**
 * How a row of filter chips fits its width (walk-through 2026-11-22, A22, g2a 14: Needs you's "All · Decide 2 · Reply 4 ·
 * FYI 4 · Mail 138" wrapped on the closed Fold and left "Mail" alone on a second row). Pure and unit-free: widths are in
 * whatever the screen measures in (dp on the Fold, points on the Mac).
 *
 * First the chips' side padding gives: each chip keeps [maxPad] while the row fits, and gives up the same amount down to
 * [minPad] until it does, so the row stays one line. Only when even [minPad] doesn't fit does the row wrap, and then a
 * lone last chip takes its neighbour with it, so no line holds one chip under a full one.
 */
object ChipRowFit {
    /** Rounding slack: a row that fits to a hundredth fits. */
    private const val EPS = 0.01f

    /**
     * The side padding (each side) every chip gets so the row of [textWidths] fits [available] on one line with [gap]
     * between chips: [maxPad] when it fits as is, less (never below [minPad]) when that makes it fit, null when it can't
     * (the row wraps at [minPad]). A chip is never narrower than [minChip] (a whole 48 dp target for "All"), so a short
     * chip's padding is free and the longer ones give up theirs.
     */
    fun pad(textWidths: List<Float>, available: Float, gap: Float, maxPad: Float, minPad: Float, minChip: Float = 0f): Float? {
        if (textWidths.isEmpty()) return maxPad
        fun row(p: Float) = textWidths.sumOf { maxOf(it + 2 * p, minChip).toDouble() }.toFloat() + gap * (textWidths.size - 1)
        if (row(maxPad) <= available + EPS) return maxPad
        if (row(minPad) > available + EPS) return null
        var lo = minPad
        var hi = maxPad
        repeat(30) {
            val mid = (lo + hi) / 2
            if (row(mid) <= available) lo = mid else hi = mid
        }
        return lo
    }

    /** A chip's whole width at side padding [pad], never under [minChip]. */
    fun width(textWidth: Float, pad: Float, minChip: Float = 0f): Float = maxOf(textWidth + 2 * pad, minChip)

    /**
     * How many chips each line holds when the row of [widths] (whole chips, padding included) wraps in [available]:
     * greedy, then while the last line holds one chip and the line before it holds three or more, that line's last chip
     * moves down beside it. A chip wider than a line sits alone on its own.
     */
    fun lines(widths: List<Float>, available: Float, gap: Float): List<Int> {
        if (widths.isEmpty()) return emptyList()
        val counts = mutableListOf<Int>()
        var n = 0
        var used = 0f
        for (w in widths) {
            val next = if (n == 0) w else used + gap + w
            if (n > 0 && next > available + EPS) {
                counts += n
                n = 1
                used = w
            } else {
                n += 1
                used = next
            }
        }
        counts += n
        if (counts.size >= 2 && counts.last() == 1 && counts[counts.size - 2] >= 3) {
            val start = counts.dropLast(2).sum()
            val moved = widths[start + counts[counts.size - 2] - 1]
            val last = widths.last()
            if (moved + gap + last <= available + EPS) {
                counts[counts.size - 2] -= 1
                counts[counts.size - 1] += 1
            }
        }
        return counts
    }
}
