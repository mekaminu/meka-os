package os.meka.android.ask

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaColors
import os.meka.android.designsystem.MekaTheme
import os.meka.android.screens.ShotApplication
import os.meka.core.domain.BargeInRules
import os.meka.core.domain.TalkOnOpenRules
import os.meka.core.domain.TalkPageRules
import os.meka.core.domain.TalkSetupSection

/**
 * Walk-through week 5, A22: Settings → Talk's "On: …" lines were drawn wholly in link gold, so a three-line state read
 * as a link. The state line is plain words in On and Off alike; the row above it says which is chosen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = ShotApplication::class)
class TalkOnLineInkTest {
    @get:Rule
    val compose = createComposeRule()

    private fun colourOf(text: String): Color {
        val node = compose.onNode(hasText(text, substring = true), useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results.first().layoutInput.style.color
    }

    @Test
    fun onLinesAreNotLinkGold() {
        lateinit var colors: MekaColors
        val sections = listOf(TalkOnOpenRules.section(on = true), BargeInRules.section(on = true))
        compose.setContent {
            MekaTheme {
                colors = Meka.colors
                Column { sections.forEach { s -> TalkSection(s, Modifier) {} } }
            }
        }
        compose.waitForIdle()
        for (s in sections) {
            val ink = colourOf(TalkPageRules.card(s).line.take(20))
            assertNotEquals(s.label, colors.accent, ink)
            assertEquals(s.label, colors.textSecondary, ink) // week 8, A15: the line sits under its row, in its card
        }
    }

    @Test
    fun aLitSpeakingUpLineIsPlainToo() {
        lateinit var colors: MekaColors
        val s = TalkSetupSection("Hold the side key", "On: hold the side key to talk.", lit = true, steps = emptyList(), action = null)
        compose.setContent {
            MekaTheme {
                colors = Meka.colors
                SpeakSection(s, Modifier, onOpen = {}) {}
            }
        }
        compose.waitForIdle()
        assertEquals(colors.textPrimary, colourOf("On: hold"))
    }
}
