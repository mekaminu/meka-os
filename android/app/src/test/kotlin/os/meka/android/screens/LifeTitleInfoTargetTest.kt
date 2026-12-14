package os.meka.android.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import os.meka.android.ask.LifePageHeader
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.core.domain.LifePageRules

/**
 * Walk-through 2026-11-15 A20: a Life page title's ⓘ took the tap only on its 24 dp circle's width. It is now a whole
 * 48 × 48 target laid over the title's end and the gap before + Add, so the title keeps its room ("Appointments" stays on one line on
 * the closed Fold, which a plain 48 dp square broke), and a tap near either outer edge of the target, past the circle,
 * still unfolds or folds what the page does.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class, qualifiers = ScreenShots.COVER)
class LifeTitleInfoTargetTest {
    @get:Rule
    val compose = createComposeRule()

    private val info = "Visits you keep up with: the dentist, the optician, the GP."

    private fun show(title: String) {
        compose.setContent {
            var open by remember { mutableStateOf(false) }
            MekaTheme {
                // The closed Fold's page: 344 dp wide less the page's 16 dp each side.
                Column(Modifier.width(344.dp).background(Meka.colors.background).padding(horizontal = 16.dp)) {
                    LifePageHeader(title = title, info = info, infoOpen = open, onInfo = { open = !open }, onAdd = {})
                }
            }
        }
        compose.waitForIdle()
    }

    private fun lines(text: String): Int {
        val n = compose.onNode(hasText(text), useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results.firstOrNull()?.lineCount ?: throw AssertionError("no text layout for $text")
    }

    @Test
    fun theInfoIsAWholeSquareAndTheTitleKeepsItsLine() {
        show("Appointments")
        val target = hasContentDescription(LifePageRules.INFO_LABEL)
        ScreenShots.assertTallTarget(compose, "Appointments", target, square = true)
        ScreenShots.assertHeaderWhole(compose, "Appointments")
        if (lines("Appointments") != 1) fail("Appointments breaks across ${lines("Appointments")} lines on the closed Fold")
        // The target reaches past the drawn circle on both sides: a tap 2 dp inside its right edge unfolds the words and
        // one 2 dp inside its left edge folds them (read from the ⓘ's own state, so the fold's animation doesn't count).
        val d = compose.density.density
        fun state() = compose.onNode(target).fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription)
        // Tap from the root at the square's own position: it starts 12 dp left of the drawn circle and ends 12 dp right of it.
        fun tapAt(x: Float) {
            val at = compose.onNode(target).fetchSemanticsNode().positionInRoot
            compose.onRoot().performTouchInput { click(Offset(at.x + x * d, at.y + 24f * d)) }
            compose.waitForIdle()
        }
        val size = compose.onNode(target).fetchSemanticsNode().size
        if (size.width / d < 47.5f) fail("the ⓘ's square is ${size.width / d} dp wide")
        // 5 dp inside the right edge: only the square's last 4 dp may lie under + Add's own target, as the circle keeps a
        // whole 8 dp before + Add (week 8 A7; it was 4 dp, and the reviewer saw ~3 dp).
        tapAt(43f)
        if (state() != "Shown") {
            val i = compose.onNode(target).fetchSemanticsNode()
            val add = compose.onNode(hasContentDescription("Add")).fetchSemanticsNode()
            val t = compose.onNode(hasText("Appointments"), useUnmergedTree = true).fetchSemanticsNode()
            fail("a tap 5 dp inside the target's right edge didn't unfold the words (state ${state()}); " +
                "title x ${t.positionInRoot.x / d}..${(t.positionInRoot.x + t.size.width) / d} dp, " +
                "ⓘ x ${i.positionInRoot.x / d}..${(i.positionInRoot.x + i.size.width) / d} dp, " +
                "Add x ${add.positionInRoot.x / d}..${(add.positionInRoot.x + add.size.width) / d} dp")
        }
        compose.onNode(hasText(LifePageRules.shown(info), substring = true)).assertExists()
        tapAt(2f)
        if (state() != "Hidden") fail("a tap 2 dp inside the target's left edge didn't fold the words (state ${state()})")
    }

    @Test
    fun aLongTitleStillLeavesAddWhole() {
        show("What Navilife knows")
        ScreenShots.assertTallTarget(compose, "Facts", hasContentDescription(LifePageRules.INFO_LABEL), square = true)
        ScreenShots.assertHeaderWhole(compose, "Facts")
    }
    /**
     * Walk-through 2026-11-22 A22: the drawn ⓘ circle touched the title's last letter on Date night, Car, Bins and
     * Appointments. It now starts at least 4 dp after the title (6 dp unless the title fills its room) and ends at least
     * 8 dp before + Add (week 8 A7).
     */
    @Test
    fun theCircleNeverTouchesTheTitle() {
        val d = compose.density.density
        var current by mutableStateOf("Car")
        compose.setContent {
            MekaTheme {
                Column(Modifier.width(344.dp).background(Meka.colors.background).padding(horizontal = 16.dp)) {
                    LifePageHeader(title = current, info = info, infoOpen = false, onInfo = {}, onAdd = {})
                }
            }
        }
        for (title in listOf("Car", "Bins", "Date night", "Appointments", "What Navilife knows")) {
            current = title
            compose.waitForIdle()
            val t = compose.onNode(hasText(title), useUnmergedTree = true).fetchSemanticsNode()
            val square = compose.onNode(hasContentDescription(LifePageRules.INFO_LABEL)).fetchSemanticsNode()
            val add = compose.onNode(hasContentDescription("Add")).fetchSemanticsNode()
            val titleEnd = (t.positionInRoot.x + lastLineRight(title)) / d
            // The 24 dp circle sits in the middle of the 48 dp square.
            val circleStart = square.positionInRoot.x / d + 12f
            val circleEnd = circleStart + 24f
            if (circleStart - titleEnd < 3.5f) fail("$title: the ⓘ circle starts ${circleStart - titleEnd} dp after the title")
            if (title.length <= 10 && circleStart - titleEnd < 5.5f) fail("$title: a short title's ⓘ is only ${circleStart - titleEnd} dp away")
            // Found and fixing, week 8, A7: Appointments' ⓘ sat ~3 dp from + Add; every circle now ends a whole 8 dp before it.
            if (add.positionInRoot.x / d - circleEnd < 7.5f) fail("$title: the ⓘ circle ends ${add.positionInRoot.x / d - circleEnd} dp before + Add")
        }
    }

    private fun layoutOf(text: String): TextLayoutResult {
        val n = compose.onNode(hasText(text), useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results.firstOrNull() ?: throw AssertionError("no text layout for $text")
    }

    /** Where the title's last line ends, from the title's left, in px. */
    private fun lastLineRight(text: String): Float = layoutOf(text).let { it.getLineRight(it.lineCount - 1) }

    /**
     * Walk-through 2026-11-22 A22 (Facts and Emergency on the cover): a title on two lines is as wide as its room, so the
     * ⓘ floated out by + Add, away from the title's last word. It now follows the last line, 4–8 dp after its end and
     * level with it, and still ends 4 dp or more before + Add.
     */
    @Test
    fun aTwoLineTitlesCircleFollowsItsLastLine() {
        val d = compose.density.density
        var current by mutableStateOf("What Navilife knows")
        compose.setContent {
            MekaTheme {
                Column(Modifier.width(344.dp).background(Meka.colors.background).padding(horizontal = 16.dp)) {
                    LifePageHeader(title = current, info = info, infoOpen = false, onInfo = {}, onAdd = {})
                }
            }
        }
        var wrapped = 0
        for (title in listOf("What Navilife knows", "Emergency card", "Things to sort at the places you pass most weeks")) {
            current = title
            compose.waitForIdle()
            val lay = layoutOf(title)
            if (lay.lineCount < 2) continue
            wrapped++
            val t = compose.onNode(hasText(title), useUnmergedTree = true).fetchSemanticsNode()
            val square = compose.onNode(hasContentDescription(LifePageRules.INFO_LABEL)).fetchSemanticsNode()
            val add = compose.onNode(hasContentDescription("Add")).fetchSemanticsNode()
            val last = lay.lineCount - 1
            val lastEnd = (t.positionInRoot.x + lay.getLineRight(last)) / d
            val lastMid = (t.positionInRoot.y + (lay.getLineTop(last) + lay.getLineBottom(last)) / 2f) / d
            val circleStart = square.positionInRoot.x / d + 12f
            val circleMid = (square.positionInRoot.y + square.size.height / 2f) / d
            if (circleStart - lastEnd < 3.5f) fail("$title: the ⓘ starts ${circleStart - lastEnd} dp after its last line")
            if (circleStart - lastEnd > 8.5f && add.positionInRoot.x / d - (circleStart + 24f) > 4.5f)
                fail("$title: the ⓘ floats ${circleStart - lastEnd} dp after its last line's end")
            if (kotlin.math.abs(circleMid - lastMid) > 2f) fail("$title: the ⓘ sits ${circleMid - lastMid} dp off its last line")
            if (add.positionInRoot.x / d - (circleStart + 24f) < 7.5f) fail("$title: the ⓘ ends too near + Add")
        }
        if (wrapped == 0) fail("no title wrapped, so the two-line case was never seen")
    }

    @Test
    fun aShortTitleStepsDownOnOneLineBesideAdd() {
        // Found and fixing, week 8, A7: "Life admin / hour", "Emergency / card" and "What Navilife / knows" took two
        // Display lines on the closed Fold once + Add was there. A title steps down on one line first; only one too long
        // for one line at the item size wraps.
        var current by mutableStateOf("Life admin hour")
        compose.setContent {
            MekaTheme {
                Column(Modifier.width(344.dp).background(Meka.colors.background).padding(horizontal = 16.dp)) {
                    LifePageHeader(title = current, info = info, infoOpen = false, onInfo = {}, onAdd = {})
                }
            }
        }
        for (title in listOf("Life admin hour", "Emergency card", "What Navilife knows", "Appointments")) {
            current = title
            compose.waitForIdle()
            if (lines(title) != 1) fail("$title breaks across ${lines(title)} lines beside + Add on the closed Fold")
            ScreenShots.assertHeaderWhole(compose, title)
        }
        current = "Things to sort at the places you pass most weeks"
        compose.waitForIdle()
        if (lines(current) != 2) fail("a title too long for one line takes ${lines(current)} lines, not two")
    }
}
