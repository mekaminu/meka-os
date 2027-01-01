package os.meka.android.work

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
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
import os.meka.core.domain.CallsSettingsRules

/**
 * The type pass, slice 5b (docs/reviews/2027-01-type-pass.md): Work mode named itself at 34 sp like the old greeting
 * and drew its rows at 15 or 17 sp beside Ask's 16. Now its page title is `pageTitle`, a row `rowTitle` with its
 * line in `itemMeta`, as on Ask and Goals. Invented words only.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = ShotApplication::class)
class WorkTypeTest {
    @get:Rule
    val compose = createComposeRule()

    private fun styleOf(text: String): TextStyle {
        val node = compose.onNode(hasText(text), useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results.first().layoutInput.style
    }

    private fun assertRole(what: String, role: TextStyle, s: TextStyle) {
        assertEquals("$what's size", role.fontSize, s.fontSize)
        assertEquals("$what's weight", role.fontWeight, s.fontWeight)
    }

    @Test
    fun obiOnCallsRowIsARowTitleWithAMetaLine() {
        compose.setContent {
            MekaTheme {
                Column(Modifier.width(360.dp)) {
                    ObiCallsEntry("Quiet", onOpen = {})
                }
            }
        }
        compose.waitForIdle()
        assertRole("the row's name", MekaType.rowTitle, styleOf(CallsSettingsRules.ENTRY))
        assertRole("the row's line", MekaType.itemMeta, styleOf("Quiet"))
    }
}
