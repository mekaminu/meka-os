package os.meka.android.designsystem

import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import os.meka.core.domain.FaintMarks

/**
 * Walk-through 2026-11-08, A31 (Light contrast): inks for the quiet things that read in Dark but fade on Light's
 * off-white page. Dark keeps its approved look; Light gets the next ink up ([LightInkTest] measures each):
 * - [small]: small grey words (a caption's "34%"): the tertiary ink was 3.9:1 on Light's page, under the 4.5:1 small
 *   text needs, so Light uses the secondary ink (since walk-through 2026-12-06, A14, the tertiary token itself reads
 *   at 4.5:1 in both themes, [TertiaryInkTest]; these words keep the secondary ink they were given).
 * - [barTrack]: a thin bar's empty track: surfaceRaised is 1.1:1 on Light's page, so Light uses the `track` token.
 * - [pillEdge]: a pill or chip filled with the surface on the page (an unchosen tab): 1.0:1 in Light, so it gets a 1 dp
 *   edge in the `track` ink there; none in Dark.
 * - [cardEdge]: walk-through 2026-11-15, A21: a white card (the surface) or a raised tile on Light's off-white page
 *   (1.0–1.1:1) gets the same 1 dp `track` edge; none in Dark, where the surfaces already step up from the page.
 * - [emptyMark]: walk-through 2026-12-06, A14: a day not ticked (a habit's week dot) is drawn in the bars' empty-track
 *   ink, so in Light it reads as a shape on the page instead of near-white on off-white.
 * - [emptyDot]: walk-through 2026-12-13, A11: a 6 to 10 dp dot in that ink (1.5:1) was still faint, being so small; in
 *   Light it is half way to the tertiary ink (about 2.6:1). Week 9 A15 (g06 6): in Dark it had stayed the raised
 *   surface (1.1:1 on its card); it is now the track token 0.55 of the way to the tertiary ink (at least 2.4:1).
 */
object LightInk {
    fun small(c: MekaColors, dark: Boolean): Color = if (dark) c.textTertiary else c.textSecondary
    fun barTrack(c: MekaColors, dark: Boolean): Color = if (dark) c.surfaceRaised else c.track
    fun pillEdge(c: MekaColors, dark: Boolean): Color? = if (dark) null else c.track
    fun cardEdge(c: MekaColors, dark: Boolean): Color? = pillEdge(c, dark)
    fun emptyMark(c: MekaColors, dark: Boolean): Color = barTrack(c, dark)
    fun emptyDot(c: MekaColors, dark: Boolean): Color = lerp(c.track, c.textTertiary, FaintMarks.emptyDotToward(dark))

    /**
     * Week 9 A15 (g06 6, core [FaintMarks]): an empty ring's track. Light: the `track` token, as before. Dark: the track
     * token a quarter of the way to the tertiary ink (the raised surface and the bare token were 1.1 to 1.3:1 on Dark's
     * cards, so an empty ring had no shape).
     */
    fun ringTrack(c: MekaColors, dark: Boolean): Color = lerp(c.track, c.textTertiary, FaintMarks.ringTrackToward(dark))
}

/** Walk-through 2026-11-15, A21: a card's 1 dp edge in Light ([LightInk.cardEdge]); nothing in Dark. */
@Composable
fun Modifier.lightCardEdge(shape: Shape): Modifier {
    val edge = LightInk.cardEdge(Meka.colors, Meka.theme.isDark) ?: return this
    return border(1.dp, edge, shape)
}
