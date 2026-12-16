package os.meka.android.review

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import os.meka.android.designsystem.LightInk
import os.meka.android.designsystem.MekaDarkColors
import os.meka.android.designsystem.MekaLightColors
import os.meka.core.domain.BalanceTone
import kotlin.test.Test
import kotlin.test.assertTrue

/** Week 8, A15: Review's figures are in ink, so met, short and over must each read on their track and apart, in both themes. */
class ReviewInkTest {
    private fun contrast(a: Color, b: Color): Double {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }

    private val themes = listOf(true to MekaDarkColors, false to MekaLightColors)

    @Test
    fun everyToneReadsOnItsTrackAndNoneIsGold() = themes.forEach { (dark, c) ->
        val track = LightInk.barTrack(c, dark)
        BalanceTone.entries.forEach { t ->
            val ink = ReviewInk.balance(c, t)
            assertTrue(ink != c.accent, "dark=$dark: $t is gold")
            assertTrue(contrast(ink, track) >= 3.0, "dark=$dark: $t is ${contrast(ink, track)}:1 on the track")
            assertTrue(contrast(ink, c.background) >= 4.5, "dark=$dark: $t's words are ${contrast(ink, c.background)}:1 on the page")
        }
    }

    @Test
    fun metIsApartFromShortAndOver() = themes.forEach { (dark, c) ->
        val met = ReviewInk.balance(c, BalanceTone.MET)
        listOf(
            "short" to ReviewInk.balance(c, BalanceTone.QUIET),
            "a short week" to ReviewInk.balance(c, BalanceTone.QUIET, quiet = c.textTertiary),
            "over" to ReviewInk.balance(c, BalanceTone.OVER),
        ).forEach { (what, ink) -> assertTrue(contrast(met, ink) >= 1.5, "dark=$dark: met and $what look the same (${contrast(met, ink)}:1)") }
    }
}
