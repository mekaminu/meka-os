package os.meka.android.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import os.meka.core.domain.ChipRowFit
import kotlin.math.floor

/**
 * A row of chips that stays one line while it can (walk-through 2026-11-22, A22: Needs you's chips left "Mail" alone on
 * a second row on the closed Fold). Each child is a chip drawn WITHOUT side padding (its background, clip and tap on the
 * child itself); the row measures the words, gives every chip [maxPad] a side while the row fits, the same smaller
 * amount down to [minPad] when that makes it fit ([ChipRowFit.pad]; a chip is never under [minChip], a whole target),
 * and only then wraps, a lone last chip taking its
 * neighbour with it ([ChipRowFit.lines]).
 */
@Composable
fun FitChipRow(
    modifier: Modifier = Modifier,
    gap: Dp = MekaSpace.xs,
    lineGap: Dp = MekaSpace.xs,
    maxPad: Dp = MekaSpace.m,
    minPad: Dp = MIN_CHIP_PAD,
    minChip: Dp = 48.dp,
    content: @Composable () -> Unit,
) {
    Layout(content, modifier) { measurables, constraints ->
        val avail = constraints.maxWidth
        val gapPx = gap.roundToPx()
        val texts = measurables.map { it.maxIntrinsicWidth(Constraints.Infinity) }
        val minChipPx = minChip.roundToPx()
        val fitted = ChipRowFit.pad(texts.map(Int::toFloat), avail.toFloat(), gapPx.toFloat(), maxPad.toPx(), minPad.toPx(), minChipPx.toFloat())
        val padPx = floor(fitted ?: minPad.toPx()).toInt()
        val placeables = measurables.mapIndexed { i, m ->
            val w = maxOf(texts[i] + 2 * padPx, minChipPx).coerceAtMost(avail)
            m.measure(Constraints(minWidth = w, maxWidth = w, minHeight = 0, maxHeight = constraints.maxHeight))
        }
        val counts = ChipRowFit.lines(placeables.map { it.width.toFloat() }, avail.toFloat(), gapPx.toFloat())
        val lineGapPx = lineGap.roundToPx()
        var start = 0
        val rows = counts.map { n -> placeables.subList(start, start + n).also { start += n } }
        val heights = rows.map { r -> r.maxOf { it.height } }
        val height = (heights.sum() + lineGapPx * (rows.size - 1).coerceAtLeast(0)).coerceAtLeast(constraints.minHeight)
        val width = if (constraints.hasBoundedWidth) avail else rows.maxOfOrNull { r -> r.sumOf { it.width } + gapPx * (r.size - 1) } ?: 0
        layout(width, height) {
            var y = 0
            rows.forEachIndexed { li, r ->
                var x = 0
                r.forEach { p ->
                    p.placeRelative(x, y + (heights[li] - p.height) / 2)
                    x += p.width + gapPx
                }
                y += heights[li] + lineGapPx
            }
        }
    }
}

/** The least a chip's words keep from its edge each side while its row gives up padding to stay one line. */
val MIN_CHIP_PAD = 6.dp
