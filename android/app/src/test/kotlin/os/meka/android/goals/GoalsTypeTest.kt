package os.meka.android.goals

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
import os.meka.core.domain.GoalAddRow
import os.meka.core.domain.TopPriorityRow

/**
 * The type pass, slice 5a (docs/reviews/2027-01-type-pass.md): Goals drew its habits, goals, add rows and Top
 * priorities in the old 19 sp medium item title (retired in slice 4) or 17 sp `body`, beside Ask's 16 sp rows. Now a row is `rowTitle`
 * with its line in `itemMeta`, a card's title `cardTitle`, on Goals as on Ask. Invented words only.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = ShotApplication::class)
class GoalsTypeTest {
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
    fun anAddRowAndATopPriorityAreRowTitles() {
        compose.setContent {
            MekaTheme {
                Column(Modifier.width(360.dp)) {
                    GoalAddRowView(GoalAddRow("Plan the week", "Pick three things that matter"), onOpen = {})
                    PriorityLine(TopPriorityRow(1, "t1", "Email Sam", goalId = "g1", goalLine = "Towards Read two books", onToday = true))
                }
            }
        }
        compose.waitForIdle()
        assertRole("the add row's label", MekaType.rowTitle, styleOf("Plan the week"))
        assertRole("a priority's title", MekaType.rowTitle, styleOf("Email Sam"))
        assertRole("a priority's goal line", MekaType.itemMeta, styleOf("Towards Read two books"))
    }
}
