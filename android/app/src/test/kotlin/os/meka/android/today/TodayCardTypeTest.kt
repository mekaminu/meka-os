package os.meka.android.today

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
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
import os.meka.core.domain.DateNightNudge
import os.meka.core.domain.SchoolCover

/**
 * The type pass, slice 2 (docs/reviews/2027-01-type-pass.md): Today's cards titled themselves in two sizes and two
 * weights (the old 19 sp medium item title on most, 17 sp bold on Up next, Money and renewals). Every card's title is
 * the look's Heading step now (`cardTitle`, 17 sp bold), one size and one weight, with its question in body and its
 * footnote in caption under it. Invented words only.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = ShotApplication::class)
class TodayCardTypeTest {
    @get:Rule
    val compose = createComposeRule()

    private fun styleOf(text: String): TextStyle {
        val node = compose.onNode(hasText(text), useUnmergedTree = true).fetchSemanticsNode()
        check(node.config.getOrNull(SemanticsProperties.Text) != null)
        val results = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results.first().layoutInput.style
    }

    @Test
    fun everyCardTitleIsTheCardTitleRole() {
        val night = DateNightNudge(
            day = 100L, line = "Fortnightly · Friday", title = "Date night on Friday", question = "Is it booked?",
            detail = "Booked takes this off Needs you.", spoken = "A date night nudge",
        )
        val cover = SchoolCover(
            id = "c1", title = "Alex and Sam are off Monday", line = "INSET day · in 5 days",
            question = "You're in the office that day. Who's covering?", detail = "Monday shows as work from home.",
            days = listOf(101L), spoken = "A school cover question",
        )
        compose.setContent {
            MekaTheme {
                Column {
                    DateNightCardView(night, onBooked = {}, onSkip = {})
                    SchoolCoverCardView(cover, onAnswer = {})
                }
            }
        }
        for (title in listOf(night.title, cover.title)) {
            val s = styleOf(title)
            assertEquals("$title's size", MekaType.cardTitle.fontSize, s.fontSize)
            assertEquals("$title's weight", MekaType.cardTitle.fontWeight, s.fontWeight)
        }
        // Under the title: the question in body, the footnote in caption, both smaller than the title.
        for ((text, role) in listOf(night.question to MekaType.body, cover.detail to MekaType.caption)) {
            assertEquals("$text's size", role.fontSize, styleOf(text).fontSize)
        }
    }

    @Test
    fun aCardTitleIsTheOldUpNextCardTitle() {
        // Up next, Money and renewals already drew 17 bold; the role is the same step, so those cards don't move.
        assertEquals(MekaType.upNextCardTitle.fontSize, MekaType.cardTitle.fontSize)
        assertEquals(MekaType.upNextCardTitle.fontWeight, MekaType.cardTitle.fontWeight)
        // Slice 4: the old 19 sp item title is gone; a button is the look's 16 sp semibold button step, below a card's title.
        check(MekaType.cardTitle.fontSize.value > MekaType.button.fontSize.value)
    }

    @Test
    fun buttonsFiguresAndFittedTitlesShareTheLooksButtonStep() {
        // Slice 4 part 2b: itemTitle's call sites split into three named roles, drawn exactly as before (16 sp semibold).
        for ((name, role) in listOf("button" to MekaType.button, "figure" to MekaType.figure, "fittedTitle" to MekaType.fittedTitle)) {
            assertEquals("$name's size", 16f, role.fontSize.value)
            assertEquals("$name's weight", 600, role.fontWeight?.weight)
            check(role.fontSize.value == MekaType.rowTitle.fontSize.value) { "$name sits at the row step's size" }
        }
    }
}
