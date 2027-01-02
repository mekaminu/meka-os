package os.meka.android.ask

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.MekaType
import os.meka.android.screens.ShotApplication

/**
 * The type pass, slice 3 (docs/reviews/2027-01-type-pass.md): Ask's pages named themselves at three sizes (the 34 sp
 * greeting on most, 22 or 26 on others; the Mac 20 pt). Every page under Ask now has one page-title step,
 * `pageTitle`, 28 sp bold, as the approved Ask hub and Life page mockups draw it. A title too long for one line steps
 * down on that line, never below the card title. Invented words only.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = ShotApplication::class)
class AskPageTitleTypeTest {
    @get:Rule
    val compose = createComposeRule()

    private fun layoutOf(text: String): TextLayoutResult {
        val node = compose.onNode(hasText(text), useUnmergedTree = true).fetchSemanticsNode()
        check(node.config.getOrNull(SemanticsProperties.Text) != null)
        val results = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results.first()
    }

    private fun styleOf(text: String): TextStyle = layoutOf(text).layoutInput.style

    @Test
    fun aLifePageAndSettingsShareThePageTitleStep() {
        compose.setContent {
            MekaTheme {
                Column(Modifier.width(360.dp)) {
                    LifePageHeader("Tags", "Your own tags.", infoOpen = false, onInfo = {}, onAdd = {})
                    SettingsTitle()
                }
            }
        }
        for (title in listOf("Tags", "Settings")) {
            val s = styleOf(title)
            assertEquals("$title's size", MekaType.pageTitle.fontSize, s.fontSize)
            assertEquals("$title's weight", MekaType.pageTitle.fontWeight, s.fontWeight)
        }
    }

    @Test
    fun aLongTitleStepsDownOnOneLineNoSmallerThanACardTitle() {
        val long = "Everything Navilife knows about home"
        compose.setContent {
            MekaTheme {
                Column(Modifier.width(300.dp)) {
                    LifePageHeader(long, "Help.", infoOpen = false, onInfo = {}, onAdd = {})
                }
            }
        }
        val size = styleOf(long).fontSize.value
        check(size <= MekaType.pageTitle.fontSize.value) { "drawn at $size" }
        check(size >= MekaType.cardTitle.fontSize.value) { "drawn at $size, below the card title" }
    }

    @Test
    fun thePageTitleIsTheLooksPageStep() {
        // Above the card title (17): the Ask hub and Life page mockups' 28 bold, the greeting's step since slice 4.
        assertEquals(28f, MekaType.pageTitle.fontSize.value)
        assertEquals(MekaType.greeting.fontSize, MekaType.pageTitle.fontSize)
        check(MekaType.pageTitle.fontSize.value > MekaType.cardTitle.fontSize.value)
    }
}
