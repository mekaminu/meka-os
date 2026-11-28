package os.meka.android.screens

import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import os.meka.android.ask.COUNTDOWNS_ADDED_TAG
import os.meka.android.ask.COUNTDOWNS_ADD_TAG
import os.meka.android.ask.CountdownsPane
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.android.goals.GOAL_ADD_SHEET_TAG
import os.meka.core.domain.CountdownAddRules
import os.meka.core.domain.CountdownRules
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore
import kotlin.random.Random
import kotlin.test.fail

/**
 * Walk-through week 5, A17 (open input boxes on pages): Ask → Life → Countdowns with only Christmas and with two typed
 * ones, on the Fold's cover screen in Dark and Light. No open input box sits on the page in any state; + Add opens the
 * one-line sheet. By hand: Add is dark until something is typed; a line with no date keeps the sheet open with the reason
 * under the field; one with a date closes it, and the page says what was added. Invented data only (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class CountdownsScreensTest {
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private var now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London

    private enum class Fill { CHRISTMAS, MANY }

    private fun core(): MekaCore = MekaCore(
        householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
        secureRandom = Random(70), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    private fun turns(ms: Long = 3_000L) {
        repeat((ms / 100).toInt()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
    }

    private fun until(done: () -> Boolean) {
        repeat(40) {
            if (done()) return@repeat
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
        }
        turns()
    }

    private fun noOpenBox(name: String) {
        if (compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
            fail("$name: an open input box is on the page")
        }
    }

    private fun pane(name: String, fill: Fill, theme: ThemeChoice = ThemeChoice.DARK): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        val core = core()
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            if (fill == Fill.MANY) {
                listOf("Holiday 13 Feb", "Sports day 3 July 2027").forEach { line ->
                    val r = core.addCountdown(line)
                    if (r.refused) fail("$name: couldn't add \"$line\": ${r.line}")
                }
            }
            core.tick()
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) { CountdownsPane(core, onClose = {}) }
            }
        }
        turns()
        compose.waitForIdle()
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("countdowns", name))
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertShows(compose, name, CountdownRules.TITLE)
        noOpenBox(name)
        if (compose.onAllNodes(hasTestTag(COUNTDOWNS_ADD_TAG), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) fail("$name: no + Add")
        return core
    }

    private fun byHand(core: MekaCore) {
        val name = "countdowns-by-hand"
        fun sheetOpen() = compose.onAllNodes(hasTestTag(GOAL_ADD_SHEET_TAG), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        val box = hasContentDescription(CountdownRules.ADD_DESCRIPTION) and SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText)
        val add = hasContentDescription(CountdownAddRules.addSpoken)
        fun addDark() = compose.onAllNodes(add, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.config?.contains(SemanticsProperties.Disabled) == true
        fun type(text: String) {
            compose.onAllNodes(box, useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString(text)) }
            turns(500)
        }
        if (sheetOpen()) fail("$name: the add sheet is open before + Add is tapped")
        compose.onNodeWithTag(COUNTDOWNS_ADD_TAG, useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        turns(1_000)
        if (!sheetOpen()) fail("$name: + Add opened no sheet")
        if (!addDark()) fail("$name: Add is lit with nothing typed")
        // No date: the sheet stays open and says why under the field.
        type("Sports day")
        if (addDark()) fail("$name: Add stayed dark with words typed")
        compose.onAllNodes(add, useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.OnClick)
        until { compose.onAllNodes(hasTestTag("goal-sheet-problem"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        if (!sheetOpen()) fail("$name: a line with no date closed the sheet")
        if (compose.onAllNodes(hasTestTag("goal-sheet-problem"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) {
            fail("$name: a line with no date said nothing in the sheet")
        }
        compose.onNodeWithTag(GOAL_ADD_SHEET_TAG, useUnmergedTree = true).captureRoboImage(ScreenShots.path("countdowns", "cover-dark-add-refused"))
        // With a date: added, the sheet closes and the page says what was added.
        type("Half term 26 Oct")
        compose.onAllNodes(add, useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.OnClick)
        until { !sheetOpen() }
        if (sheetOpen()) fail("$name: the add sheet stayed open after a countdown was added")
        until { core.countdownsView.value.let { v -> (listOfNotNull(v.hero) + v.rows).any { it.name == "Half term" } } }
        val v = core.countdownsView.value
        if ((listOfNotNull(v.hero) + v.rows).none { it.name == "Half term" }) fail("$name: Half term wasn't added")
        if (compose.onAllNodes(hasTestTag(COUNTDOWNS_ADDED_TAG), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) {
            fail("$name: the page didn't say what was added")
        }
        noOpenBox(name)
        ScreenShots.reshootAfterHand(compose, "countdowns", "cover-dark-by-hand")
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun coverChristmas() { pane("cover-dark-christmas", Fill.CHRISTMAS) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverMany() { pane("cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverManyLight() { pane("cover-light-many", Fill.MANY, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun byHand() { byHand(pane("cover-dark-by-hand", Fill.CHRISTMAS)) }
}
