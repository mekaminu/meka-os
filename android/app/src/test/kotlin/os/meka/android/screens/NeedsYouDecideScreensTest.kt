package os.meka.android.screens

import android.os.Looper
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.android.today.NEEDS_YOU_DECIDE_TAG
import os.meka.android.today.NEEDS_YOU_DECIDE_WHAT_TAG
import os.meka.android.today.NeedsYouDecideCardView
import os.meka.android.today.NeedsYouHead
import os.meka.android.today.RequestChoice
import os.meka.core.domain.LocalCalendar
import os.meka.core.domain.MessageRequestRules
import os.meka.core.domain.NeedsYouDecideRules
import os.meka.core.domain.NeedsYouLayoutRules
import os.meka.core.domain.RequestKind
import os.meka.core.domain.RequestMessage
import os.meka.core.domain.RequestProposal
import kotlin.test.fail

/**
 * The approved Needs you look, slice 3 on the Fold (`docs/design/needs-you/needs-you.dc.html`): TO DECIDE as compact
 * cards (icon, what, from whom, Add · Change · No), from invented requests (rule 13), on the cover and inner screens,
 * Dark and Light. Saved under `needs-you/`. Each card's what and from stay on one line on the cover, and its buttons
 * answer with the request card's own choices.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class NeedsYouDecideScreensTest {
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val cal = LocalCalendar.UTC
    // Walk-through 2026-12-20 A6 (g01 17): Wed 21 Oct 2026, the day every other Needs you shot is drawn on (it was
    // Mon 14 Dec, so the decide shots read December beside their October siblings).
    private val day = ShotLife.DAY

    private fun request(id: String, who: String, text: String, p: RequestProposal) =
        MessageRequestRules.card(RequestMessage(id, ShotLife.sender(who), text, cal.toEpochMs(day, 9 * 60)), 0, p, day, cal)

    private val cards = listOf(
        request("m1", ShotLife.PARTNER, "the school show is that day", RequestProposal(RequestKind.WORK_FROM_HOME, "Work from home", day + 2, null)),
        request("m2", "Game testing group", "can you check the algorithm today?", RequestProposal(RequestKind.TASK, "Check the algorithm", day, null)),
    ).map(NeedsYouDecideRules::card)

    private val choices = mutableListOf<RequestChoice>()

    private fun turns(ms: Long = 2_000L) {
        repeat((ms / 100).toInt()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
    }

    private fun draw(theme: ThemeChoice) {
        ThemeChoice.save(ApplicationProvider.getApplicationContext<ShotApplication>(), theme)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                NeedsYouDecideShotPage {
                    NeedsYouHead(NeedsYouLayoutRules.head(NeedsYouLayoutRules.DECIDE_HEAD, cards.size))
                    // Week 9 A15 (g01 3): each card gets the gold the route gives it, only the first answer's.
                    cards.forEachIndexed { i, c ->
                        androidx.compose.runtime.CompositionLocalProvider(os.meka.android.today.LocalDecideGold provides
                            os.meka.core.domain.NeedsYouGroupRules.decisionGold(i)) { NeedsYouDecideCardView(c, { choices += it }) }
                    }
                }
            }
        }
        turns()
    }

    private fun onScreen(text: String) = ScreenShots.texts(compose).any { os.meka.core.domain.DotBreak.plain(it).contains(os.meka.core.domain.DateGlue.plain(text)) }

    /** On the narrow cover a long "what" may take its second line (the card allows two); on the inner screen it's one. */
    private fun shoot(name: String, theme: ThemeChoice = ThemeChoice.DARK, wide: Boolean = false) {
        draw(theme)
        listOf("TO DECIDE · 2", "Work from home · Fri 23 Oct", "Task: Check the algorithm · Today", "${ShotLife.PARTNER} · “the school show",
            "Add", "Change", "No").forEach { if (!onScreen(it)) fail("$name: $it is missing") }
        if (compose.onAllNodesWithTag(NEEDS_YOU_DECIDE_TAG, useUnmergedTree = true).fetchSemanticsNodes().size != 2) fail("$name: not two cards")
        ScreenShots.assertEachOneLine(compose, name, listOf("Add", "Change", "No") +
            (if (wide) listOf("Work from home · Fri 23 Oct", "Task: Check the algorithm · Today") else emptyList()))
        // Walk-through 2026-11-15, A15 part 3: the cover read "Task: Check the algorithm · / Today".
        ScreenShots.assertNoLoneWords(compose, name, listOf("Work from home · Fri 23 Oct"))
        // Walk-through 2026-11-22, A22 (g2-needs-00 9): it then broke "Task: Check / the algorithm · Today" with room
        // left; now each card's line is laid at its dot, so where it wraps it reads "Task: Check the algorithm / Today".
        val whats = listOf("Work from home · Fri 23 Oct", "Task: Check the algorithm · Today")
        fun textOf(n: androidx.compose.ui.semantics.SemanticsNode): String? =
            n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.joinToString("") { it.text }
                ?: n.children.firstNotNullOfOrNull { textOf(it) }
        val laid = compose.onAllNodesWithTag(NEEDS_YOU_DECIDE_WHAT_TAG, useUnmergedTree = true).fetchSemanticsNodes().mapNotNull { textOf(it) }
        if (laid.size != 2) fail("$name: the cards' lines aren't laid at their dots (${laid.size})")
        val task = laid.firstOrNull { os.meka.core.domain.DotBreak.plain(it) == whats[1] } ?: fail("$name: the task card's line is missing")
        val taskLines = os.meka.core.domain.DotBreak.lines(task)
        if (taskLines != listOf(whats[1]) && taskLines != listOf("Task: Check the algorithm", "Today"))
            fail("$name: the task card's line is laid as $taskLines, not at its dot")
        ScreenShots.assertNoDotEndingALine(compose, name, whats)
        ScreenShots.assertNoDotStartingALine(compose, name, whats)
        assertDecideInLeftColumn(compose, name, NEEDS_YOU_DECIDE_TAG)
        // two yes answers and two icon tiles
        assertOneDecideGold(compose, name, atLeastMarked = 4)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("needs-you", name))
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun decideCoverDark() = shoot("decide-cover-dark")
    @Test @Config(qualifiers = ScreenShots.COVER) fun decideCoverLight() = shoot("decide-cover-light", ThemeChoice.LIGHT)
    @Test @Config(qualifiers = ScreenShots.INNER) fun decideInnerDark() = shoot("decide-inner-dark", wide = true)

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun theButtonsAnswerWithTheRequestsOwnChoices() {
        draw(ThemeChoice.DARK)
        compose.onAllNodesWithText("Add")[0].performClick()
        compose.onAllNodesWithText("Change")[0].performClick() // only the task has Change
        compose.onAllNodesWithText("No")[1].performClick()
        turns(300)
        if (choices != listOf(RequestChoice.ADD, RequestChoice.CHANGE, RequestChoice.DECLINE)) fail("the buttons answered $choices")
    }
}
