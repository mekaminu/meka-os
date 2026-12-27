package os.meka.android.screens

import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import os.meka.android.ask.MoneyPane
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.android.notify.NOTIFY_CHOICE_SHEET_TAG
import os.meka.core.domain.MoneyClear
import os.meka.core.domain.MoneyForecast
import os.meka.core.domain.MoneyGoalNeed
import os.meka.core.domain.MoneyGoalsAside
import os.meka.core.domain.MoneyRules
import os.meka.core.domain.MoneySave
import os.meka.core.domain.MoneyTab
import os.meka.core.domain.MoneyTabs
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore

/**
 * Money redesign, Plan (mockup): What if I save… on the Plan tab. The card shows the slider's amount and the total by
 * its month; picking 12 months moves the total and month at once; Make it a goal makes a £ goal and says so with Undo.
 * Shot on the cover screen in Dark, on [MoneyShotMonth]'s shared month. Invented data (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class MoneySaveScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London

    private companion object {
        const val SETTLE_MS = 3_000L
    }

    private fun open(): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, ThemeChoice.DARK)
        val core = MekaCore(
            householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
            secureRandom = Random(31), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
        )
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            core.openMoney()
            // Found and fixing week 5, A5 (g1a 4): this shot imported a statement of its own from 1 Sep, one whole month, so
            // Obi said "Once two whole months are in" beside the account sheet's 1 Aug–20 Oct; it opens on the shared month.
            MoneyShotMonth.fill(core)
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) { MoneyPane(core, onClose = {}) }
            }
        }
        settle()
        return core
    }

    private fun settle() {
        repeat((SETTLE_MS / 100).toInt()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(100)
    }

    private fun shows(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun showsText(text: String) = compose.onAllNodes(ScreenShots.plainText(text, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun tap(tag: String) {
        compose.onNodeWithTag(tag, useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }

    private fun sheetOpen() = compose.onAllNodes(hasTestTag(NOTIFY_CHOICE_SHEET_TAG), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun chooseInSheet(label: String) {
        compose.onAllNodes(hasText(label) and hasClickAction() and hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)))[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        settle()
        if (sheetOpen()) fail("choosing $label didn't close the sheet")
    }

    private fun pick(tab: MoneyTab) {
        compose.onNodeWithContentDescription(MoneyTabs.spoken(tab, chosen = false), useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }

    private fun scrollTo(tag: String) {
        // A lazy list's scroll waits for a frame, so the clock runs while it scrolls.
        compose.mainClock.autoAdvance = true
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag(tag))
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        settle()
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun planWorksOutWhatIfISaveAndMakesItAGoal() {
        val core = open()
        pick(MoneyTab.PLAN)
        val start = core.moneyView.value.save?.startPence ?: fail("no save base on this month")
        // The slider starts at half his average month (£1,000 on the shared month), as on Plan's other shots.
        assertEquals(MoneyShotMonth.SAVE_START_PENCE, start, "the slider doesn't start where Plan's other shots do")
        scrollTo("money-save-card")
        assertTrue(showsText(MoneyRules.fmt(start * 6)), "six months of ${MoneyRules.fmt(start)} should total ${MoneyRules.fmt(start * 6)}")
        // Found and fixing week 5, A5: the total says it's what's saved, so it isn't read as the forecast's left over by
        // then ("LEFT BY APR 2027" on the forecast beside it).
        assertTrue(showsText("saved by Apr 2027"), "the saving's total doesn't say it's what's saved")
        // Walk-through 2026-12-01 A19: no 3/6/12/24 or No interest/2%/4% chip rows on the card; two rows, each a sheet.
        assertFalse(shows("money-save-months-12"), "the months are still a chip row on the card")
        assertTrue(showsText("6 months") && showsText("No interest"), "the For and Interest rows don't say what's chosen")
        tap("money-save-for")
        assertTrue(sheetOpen(), "For opened no sheet")
        // Each choice says what it comes to, so he can compare without trying each one.
        assertTrue(showsText(MoneyRules.fmt(start * 12) + " saved by Oct 2027"), "the 12 months choice doesn't say what it comes to")
        chooseInSheet("12 months")
        assertTrue(showsText(MoneyRules.fmt(start * 12)), "twelve months should total ${MoneyRules.fmt(start * 12)}")
        assertTrue(showsText("saved by Oct 2027"))
        // A5 (g1a 4, 5): the shared month has two whole months, so Obi says what's spare, from the same average month as
        // Plan's tiles and Ask Obi (£1,990 left over less the £200).
        val base = core.moneyView.value.save ?: fail("no save base")
        val left = base.leftPence ?: fail("the shared month's two whole months should make a forecast")
        assertEquals(MoneyShotMonth.FORECAST_LEFT_PENCE, MoneyForecast.roundTen(left), "Plan's average month isn't the shared month's")
        assertFalse(showsText("Once two whole months"), "Obi still says two whole months aren't in")
        // Found and fixing week 9, A1 (g05 3): the month's Christmas goal needs £180 a month, so what's spare is after it
        // as well (£1,990 less £180 less the £200), and Obi says so.
        assertEquals(MoneyShotMonth.CHRISTMAS_ASIDE, MoneyGoalsAside.of(base.goals).words, "the save card's base should carry Christmas's monthly need")
        // Found and fixing week 10, A1 (g06 1, g04 1): Clear my cards sits on the same page, so its slider as it stands
        // (where it starts, even before the list has drawn it) comes off too: "after £… a month for Christmas and the cards".
        val clear = core.moneyView.value.clear ?: fail("the shared month should have cards to clear")
        val aside = MoneyGoalsAside.of(base.goals, MoneyGoalNeed(MoneyClear.HEAD, clear.startPence, MoneyClear.NEED_LABEL))
        assertEquals("${MoneyRules.fmt(18_000 + clear.startPence)} a month for Christmas and the cards", aside.words)
        val spare = MoneyRules.fmt(MoneySave.spareAfter(base.startPence, left, aside.pence))
        assertTrue(MoneySave.obi(base.startPence, left, aside).first.contains("about $spare"), "Obi's sum isn't the split line's")
        assertTrue(showsText("about $spare"), "Obi's line isn't what's spare after the amount and the cards ($spare)")
        assertTrue(showsText("after ${aside.words}"), "Obi's line doesn't say Christmas and the cards come off first")
        // Found and fixing week 5, A15 (Plan open): the split line no longer says the same spare above Obi's line.
        if (showsText("after saving this")) fail("What if I save says what's spare twice (the split line and Obi's)")
        assertEquals(1, compose.onAllNodes(ScreenShots.plainText(spare, substring = true) and hasAnyAncestor(hasTestTag("money-save-card")), useUnmergedTree = true).fetchSemanticsNodes().size,
            "$spare is said more than once on the save card")
        assertTrue(showsText("12 months"), "the For row doesn't say 12 months once it's chosen")
        compose.onNodeWithTag("screen").captureRoboImage("build/outputs/roborazzi/money-plan-save-cover.png")
        // Walk-through 2026-12-06 A15: the save card's total and bars read in the strong ink, not gold beside Plan's lead.
        val gold = compose.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, true), useUnmergedTree = true).fetchSemanticsNodes().size
        assertEquals(0, gold, "money-plan-save-cover: $gold of the save card's total, bars or outline in gold")
        val checked = compose.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(os.meka.android.ask.LitGoldKey), useUnmergedTree = true).fetchSemanticsNodes().size
        assertTrue(checked >= 2, "money-plan-save-cover: only $checked of the save card's total and bars checked for gold")
        tap("money-save-goal")
        // The goal is made on the core (off the main thread): give it a moment, then it's in Goals with a £ number.
        fun made() = core.goalsView.value.goals.any { it.title == "Save ${MoneyRules.fmt(start * 12)} by Oct 2027" && it.metric?.unit == "£" }
        repeat(40) { if (!made()) { Thread.sleep(50); runBlocking { core.tick() }; settle() } }
        assertTrue(made(), "Make it a goal didn't put the goal in Goals with a £ number")
    }
}
