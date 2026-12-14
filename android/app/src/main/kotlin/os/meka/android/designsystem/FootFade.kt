package os.meka.android.designsystem

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/**
 * The list's foot above a bar: rows fade out over the last [MotionMath.FOOT_FADE_DP] rather than being cut mid-row
 * where the list meets the capture bar or the tabs. Pair it with a bottom content padding of at least that much
 * ([MotionMath.footClear]) so the last row scrolls fully clear once you reach the end. No motion of its own, so
 * reduced motion changes nothing.
 */
fun Modifier.footFade(): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val fade = MotionMath.FOOT_FADE_DP.dp.toPx().coerceAtMost(size.height)
        val top = size.height - fade
        drawRect(
            brush = Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, startY = top, endY = size.height),
            topLeft = Offset(0f, top),
            size = Size(size.width, fade),
            blendMode = BlendMode.DstIn,
        )
    }

/**
 * Walk-through week 4, A6: a list under a fixed header (Today's two columns on the open Fold) fades its top edge as well
 * as its foot once it has scrolled ([scrolled]), so a row passing under the header's habit chips softens over
 * [MotionMath.FOOT_FADE_DP] instead of being sliced through its title. At rest the top is crisp. No motion of its own.
 * Walk-through week 5, A12: [more] says whether anything is still below (a sheet's body over its fixed Cancel · Save
 * foot), so the foot fades only while there is more to scroll to and the last line sits crisp at the end.
 * [topDp] is how deep the top fades once scrolled (Today's split columns fade over a whole row, core
 * TodayColumnsRules.TOP_FADE_DP, so a row under the habit chips dissolves rather than reading as sliced).
 * [topStops], when given, are the top fade's alphas at even steps down it (core TodayColumnsRules.topFadeStops, an
 * eased fade so a row's stub at rest is all but gone); null keeps the straight ramp.
 * Found and fixing week 8, A7 (g5a 2): [topInset] (px) clears a band at the top for a label pinned over the list (core
 * PinnedHead) and starts the fade under it, so rows dissolve below the label, never through it. 0 for none.
 * Found and fixing week 8, A7 (g5a 4): [topHide] (px) clears everything above it, at [topHideAlpha] (0–1), so a column
 * at rest starts on a whole item (core TopWhole). 0 for none. [topFadeOff] (0–1) turns the top fade off at rest when a
 * tall card is kept whole (TopWhole.Clip.fade false). 0 keeps the fade.
 */
fun Modifier.edgeFades(
    more: () -> Boolean = { true },
    topDp: Int = MotionMath.FOOT_FADE_DP,
    topStops: List<Float>? = null,
    topInset: () -> Float = { 0f },
    topHide: () -> Float = { 0f },
    topHideAlpha: () -> Float = { 1f },
    topFadeOff: () -> Float = { 0f },
    scrolled: () -> Boolean,
): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        val fade = MotionMath.FOOT_FADE_DP.dp.toPx().coerceAtMost(size.height / 2)
        if (scrolled()) {
            val inset = topInset().coerceIn(0f, size.height / 2)
            if (inset > 0f) drawRect(Color.Transparent, topLeft = Offset.Zero, size = Size(size.width, inset), blendMode = BlendMode.Clear)
            val topFade = topDp.dp.toPx().coerceAtMost(size.height / 2)
            // Week 8 A7 (g5a 4): [topFadeOff] (0–1) lifts the fade toward none, so a tall card kept at rest is crisp.
            val off = topFadeOff().coerceIn(0f, 1f)
            fun lift(a: Float) = a.coerceIn(0f, 1f) + (1f - a.coerceIn(0f, 1f)) * off
            val brush = if (topStops != null && topStops.size >= 2) {
                val last = (topStops.size - 1).toFloat()
                Brush.verticalGradient(
                    *Array(topStops.size) { i -> (i / last) to Color.Black.copy(alpha = lift(topStops[i])) },
                    startY = inset, endY = inset + topFade,
                )
            } else {
                Brush.verticalGradient(0f to Color.Black.copy(alpha = lift(0f)), 1f to Color.Black, startY = inset, endY = inset + topFade)
            }
            drawRect(
                brush = brush,
                topLeft = Offset(0f, inset),
                size = Size(size.width, topFade),
                blendMode = BlendMode.DstIn,
            )
            // Found and fixing week 8, A7 (g5a 4): at rest, what sat in the fade's band is left undrawn (core TopWhole),
            // eased out by [topHideAlpha], so the column starts on a whole item instead of a ghost half-card.
            val hide = topHide().coerceIn(0f, size.height)
            val hideAlpha = topHideAlpha().coerceIn(0f, 1f)
            if (hide > 0f && hideAlpha > 0f) drawRect(
                Color.Black.copy(alpha = hideAlpha), topLeft = Offset.Zero, size = Size(size.width, hide), blendMode = BlendMode.DstOut,
            )
        }
        if (!more()) return@drawWithContent
        val top = size.height - fade
        drawRect(
            brush = Brush.verticalGradient(0f to Color.Black, 1f to Color.Transparent, startY = top, endY = size.height),
            topLeft = Offset(0f, top),
            size = Size(size.width, fade),
            blendMode = BlendMode.DstIn,
        )
    }
