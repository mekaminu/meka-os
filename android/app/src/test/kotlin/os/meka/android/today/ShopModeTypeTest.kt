package os.meka.android.today

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.MekaType
import os.meka.android.screens.ShotApplication
import os.meka.core.domain.ShopModeView
import os.meka.core.domain.ShopRow

/**
 * The type pass, slice 5d part 2 (docs/reviews/2027-01-type-pass.md): Shop mode named itself at Today's 34 sp greeting.
 * Now its name is `pageTitle` as every other page; its rows stay big on purpose (read at arm's length in a shop), the
 * sheet's title step, with the meta line under them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = ShotApplication::class)
class ShopModeTypeTest {
    @get:Rule
    val compose = createComposeRule()

    private val view = ShopModeView(
        title = "Big shop",
        toGet = listOf(ShopRow("a", "Bread", done = false, meta = "Bakery"), ShopRow("b", "Milk", done = false, meta = null)),
        done = listOf(ShopRow("c", "Apples", done = true, meta = null)),
        doneLabel = "Ticked",
        line = "2 left · 1 ticked",
    )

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
    fun shopModeNamesItselfWithThePageTitleAndKeepsItsBigRows() {
        compose.setContent { MekaTheme { ShopModeScreen(view, onTick = {}, onClose = {}) } }
        compose.waitForIdle()
        assertRole("Shop mode's title", MekaType.pageTitle, styleOf("Big shop"))
        assertRole("Shop mode's line", MekaType.itemMeta, styleOf("2 left · 1 ticked"))
        assertRole("A row", MekaType.nowTitle, styleOf("Bread"))
        assertRole("A row's meta", MekaType.itemMeta, styleOf("Bakery"))
    }
}
