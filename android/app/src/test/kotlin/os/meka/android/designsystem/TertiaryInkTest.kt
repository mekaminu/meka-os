package os.meka.android.designsystem

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Walk-through 2026-12-06, A14 (faint text): the third-level grey ("Why: It is on your block list" on Activity, Voice
 * notes' "2 cards offered", Your data's footnotes) measured about 3.0:1 on Dark's card and 3.6:1 on Light's raised tile.
 * The tertiary token now reads as small text (4.5:1) on the page, a card and a raised tile in both themes, and stays a
 * step quieter than the secondary grey so the three levels still read as three.
 */
class TertiaryInkTest {
    private fun contrast(a: Color, b: Color): Double {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }

    @Test
    fun theThirdGreyReadsAsSmallTextInBothThemes() {
        listOf(MekaDarkColors, MekaLightColors).forEach { c ->
            listOf(c.background, c.surface, c.surfaceRaised).forEach { bg ->
                val r = contrast(c.textTertiary, bg)
                assertTrue(r >= 4.5, "the third grey is $r:1 on $bg")
            }
        }
    }

    @Test
    fun theThirdGreyStaysQuieterThanTheSecond() {
        listOf(MekaDarkColors, MekaLightColors).forEach { c ->
            listOf(c.background, c.surface, c.surfaceRaised).forEach { bg ->
                assertTrue(contrast(c.textSecondary, bg) > contrast(c.textTertiary, bg) * 1.2, "secondary over tertiary on $bg")
            }
        }
    }

    @Test
    fun activitysWhyLineIsTheSecondGrey() {
        // Week 9 A15 (g16 16, core FaintMarks): the "Why: …" line under each Activity row and Blocked calls row was the
        // caption in the third grey, the faintest words on the page; it reads in the second grey now.
        val src = java.io.File("src/main/kotlin/os/meka/android/activity/ActivityPane.kt").readText()
        assertTrue(Regex("kept\\((row\\.)?why\\), style = MekaType\\.caption, color = Meka\\.colors\\.textTertiary").find(src) == null, "a Why line in the third grey")
        assertTrue(Regex("kept\\((row\\.)?why\\), style = MekaType\\.caption, color = activityWhyInk\\(\\)").findAll(src).count() == 2)
    }
}
