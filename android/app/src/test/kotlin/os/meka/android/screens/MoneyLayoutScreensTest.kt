package os.meka.android.screens

import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import kotlin.random.Random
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
import os.meka.core.domain.MoneyRules
import os.meka.core.domain.MoneyTabs
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore

/**
 * Money's layout rules on Spending (Meka 2026-10-26 22:18): on 5 Oct last month's review leads as one card of Spent ·
 * Came in · Left with at most two short lines (its sentences behind ⓘ), the category rows and the latest payments sit in
 * cards, and the tab ends on one "Read-only · not financial advice" line whose ⓘ says where the numbers came from. Shot
 * on the cover screen and the open Fold in Dark. Invented data (rule 13).
 * Found and fixing week 10, A1 (g04 3): every shot here sat on 5 Oct (Spent £216, Groceries £71.25, "too early to
 * compare") beside every other Money shot's 21st. Only the review needs the month's first days, so only its two shots
 * stay on 5 Oct and say so in their names ("-5-oct"); the foot and the open Fold's Spending are on the 21st, on the
 * shared month ([MoneyShotMonth.fill]).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class MoneyLayoutScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val fifth = 1_791_190_800_000L // Mon 5 Oct 2026, 10:00 in London
    private val twentyFirst = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London, as every other Money shot

    private companion object {
        const val SETTLE_MS = 3_000L
        /** The Money shots' shared statement as it stood on this test's Mon 5 Oct (A5: one month across every shot). */
        val CURRENT = MoneyShotMonth.currentTo(kotlinx.datetime.LocalDate(2026, 10, 5))
    }

    /** On the 5th with the statement as it stood ([CURRENT]) for the review, else on the 21st on the shared month. */
    private fun open(review: Boolean): MekaCore {
        val now = if (review) fifth else twentyFirst
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, ThemeChoice.DARK)
        val core = MekaCore(
            householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
            secureRandom = Random(41), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
        )
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            core.openMoney()
            if (review) {
                check(!core.importMoneyStatement("Current account", CURRENT).refused)
                MoneyShotMonth.sortStreaming(core)
            } else {
                MoneyShotMonth.fill(core)
            }
            core.tick()
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) { MoneyPane(core, onClose = {}) }
            }
        }
        settle()
        if (review && core.moneyView.value.review == null) fail("September's review should lead on 5 Oct")
        if (!review) MoneyShotMonth.assertCheck(core, "MoneyLayoutScreensTest")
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

    private fun scrollTo(tag: String) {
        compose.mainClock.autoAdvance = true
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag(tag))
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        settle()
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun theReviewIsTilesAndItsSentencesSitBehindInfo() {
        val core = open(review = true)
        scrollTo("money-review-card")
        assertTrue(showsText("Came in"), "the review should show its tiles")
        assertTrue(!showsText("In September you spent"), "the review's sentences live behind ⓘ")
        // Walk-through A3 (2026-11-08): each tile's figure is drawn whole on the cover ("£2,125.91", never "£2,125.").
        val rv = core.moneyView.value.review ?: fail("no month in review")
        ScreenShots.assertNotCut(compose, "money-layout-review-5-oct-cover", rv.tiles.map { it.value })
        compose.onNodeWithTag("screen").captureRoboImage("build/outputs/roborazzi/money-layout-review-5-oct-cover.png")
        ScreenShots.assertSquareTarget(compose, "MoneyLayoutScreensTest", "money-review-info")
        tap("money-review-info")
        assertTrue(shows("money-info-sheet"), "ⓘ should open the review's sheet")
        // Found and fixing week 9, A9 (g05 7): the sheet says what the card doesn't, never its tiles again.
        assertTrue(showsText(rv.info.first()), "the sheet should open on ${rv.info.first()}")
        assertTrue(!showsText("In September you spent"), "the tiles aren't said again behind ⓘ")
        compose.onNodeWithTag("screen").captureRoboImage("build/outputs/roborazzi/money-layout-review-5-oct-info-cover.png")
        tap("money-info-sheet-done")
        assertTrue(!shows("money-info-sheet"))
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun theRowsSitInCardsAndTheSourceSitsBehindInfo() {
        val core = open(review = false)
        scrollTo("money-spend-card")
        assertTrue(shows("money-spend-card"), "the category rows should sit in a card")
        scrollTo("money-latest-card")
        scrollTo("money-foot-info")
        assertTrue(showsText(MoneyTabs.FOOT_SHORT), "Spending should end on one foot line")
        assertTrue(!showsText(MoneyRules.FOOT), "the long read-only line lives behind ⓘ")
        compose.onNodeWithTag("screen").captureRoboImage("build/outputs/roborazzi/money-layout-foot-cover.png")
        // Walk-through 2026-11-15, A15: a payment's grey line never leaves a word alone ("Groceries · Current / account").
        val rowLines = core.moneyView.value.month!!.txns.flatMap { listOf(os.meka.core.domain.MoneyPaymentSheet.rowLine(it), os.meka.core.domain.MoneyPaymentSheet.rowLine(it, showDay = false)) }
        ScreenShots.assertNoLoneWords(compose, "money-layout-foot-cover", rowLines)
        // Walk-through 2026-11-22, A22: nor ends a line on a dot ("Groceries · / Current account").
        ScreenShots.assertNoDotEndingALine(compose, "money-layout-foot-cover", rowLines)
        ScreenShots.assertNoDotStartingALine(compose, "money-layout-foot-cover", rowLines)
        ScreenShots.assertSquareTarget(compose, "MoneyLayoutScreensTest", "money-foot-info")
        tap("money-foot-info")
        assertTrue(showsText(MoneyRules.FOOT) && showsText("From your statements"), "the foot's ⓘ says where the numbers came from")
        if (core.moneyView.value.month == null) fail("the month should still show")
    }

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun spendingInCardsOnTheOpenFold() {
        open(review = false)
        // Ask Obi's bar sits under the tabs, so the category card can start below the first screen.
        scrollTo("money-spend-card")
        assertTrue(shows("money-spend-card"))
        compose.onNodeWithTag("screen").captureRoboImage("build/outputs/roborazzi/money-layout-spending-unfolded.png")
    }
}
