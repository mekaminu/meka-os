package os.meka.android.ask

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasTestTag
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
import os.meka.core.domain.PageCard
import os.meka.core.domain.PageRow

/**
 * The type pass, slice 3b (docs/reviews/2027-01-type-pass.md): Ask's rows were drawn at three sizes (15 in the hub,
 * 17 or 19 medium in its pages) and a Life card's title at 19 medium. Now a card's title is `cardTitle`, a row's name
 * `rowTitle` (the look's Body step) and the line under it and its day `itemMeta` (the Meta step), on every Life page.
 * Invented words only.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = ShotApplication::class)
class AskRowTypeTest {
    @get:Rule
    val compose = createComposeRule()

    private fun styleOf(node: SemanticsNode): TextStyle {
        val results = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results.first().layoutInput.style
    }

    private fun styleOf(text: String): TextStyle =
        styleOf(compose.onNode(hasText(text), useUnmergedTree = true).fetchSemanticsNode())

    private fun assertRole(what: String, role: TextStyle, s: TextStyle) {
        assertEquals("$what's size", role.fontSize, s.fontSize)
        assertEquals("$what's weight", role.fontWeight, s.fontWeight)
    }

    @Test
    fun aLifeCardsTitleRowAndLineTakeTheirRoles() {
        val card = PageCard(
            "books", "Reading now", 1,
            listOf(PageRow(key = "r:oak", name = "The oak house", line = "Chapter four", whenText = "Sat", lit = false)),
            more = null,
        )
        compose.setContent {
            MekaTheme { Column(Modifier.width(360.dp)) { LifePageCard(card, onMore = {}, onRow = {}) } }
        }
        compose.waitForIdle()
        assertRole("the card's title", MekaType.cardTitle, styleOf("Reading now"))
        assertRole("the row's name", MekaType.rowTitle, styleOf("The oak house"))
        val line = compose.onAllNodes(hasTestTag(LIFE_ROW_LINE_TAG), useUnmergedTree = true).fetchSemanticsNodes().first()
        assertRole("the row's line", MekaType.itemMeta, styleOf(line))
        assertRole("the row's day", MekaType.itemMeta, styleOf("Sat"))
    }

    @Test
    fun theRolesKeepTheirOrder() {
        // A card's title over a row's name over the line under it, as the look's Heading, Body and Meta steps.
        check(MekaType.cardTitle.fontSize.value > MekaType.rowTitle.fontSize.value)
        check(MekaType.rowTitle.fontSize.value > MekaType.itemMeta.fontSize.value)
    }
}
