package os.meka.android.screens

import androidx.compose.ui.semantics.getOrNull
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
import androidx.compose.ui.test.onNodeWithContentDescription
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
import os.meka.core.domain.MoneyClear
import os.meka.core.domain.MoneyTab
import os.meka.core.domain.MoneyTabs
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore

/**
 * Money redesign, Plan (mockup): Clear my cards on the Plan tab, on the Money shots' month ([MoneyShotMonth]: walk-through
 * 2026-11-15 A13, its Rewards card was on no other shot). The month's two cards with their statements and APRs typed in
 * their sheets; the card lists both with their rates, the Debt-free and Interest tiles fill, switching to
 * Smallest balance first changes Obi's line, and Use this plan puts "Clear my cards by …" in Goals. Shot on the cover
 * screen and the open Fold in Dark. Invented data (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class MoneyClearScreensTest {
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

    private fun plan(core: MekaCore) {
        pick(MoneyTab.PLAN)
        val v = core.moneyView.value
        val clear = v.clear ?: fail("no cards to clear on this month")
        // Walk-through 2026-11-15 A13 (g1a 10): the cards Plan clears are the cards Bills and Accounts list, no others.
        val onBills = v.cards?.rows.orEmpty().map { it.id }.toSet()
        if (clear.cards.map { it.id }.toSet() != onBills) fail("Clear my cards lists ${clear.cards.map { it.name }}, Bills ${v.cards?.rows?.map { it.name }}")
        val names = v.accounts.map { it.name }.toSet()
        if (!names.containsAll(MoneyShotMonth.CARD_NAMES)) fail("Accounts has $names")
        scrollTo("money-clear-card")
    }

    /**
     * Walk-through 2026-12-06 A15: nothing on Clear my cards but Plan's lead is gold: the chosen order chip, the Debt-free
     * date and an outlined Use this plan read in the strong ink; [atLeast] of them are checked.
     */
    private fun assertCardNotGold(shot: String, atLeast: Int) {
        val gold = compose.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, true), useUnmergedTree = true).fetchSemanticsNodes().size
        assertTrue(gold == 0, "$shot: $gold of Clear my cards' chips, tiles or outlines in gold")
        val checked = compose.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(os.meka.android.ask.LitGoldKey), useUnmergedTree = true).fetchSemanticsNodes().size
        assertTrue(checked >= atLeast, "$shot: only $checked of Clear my cards' chips, tiles and outlines checked for gold")
    }

    /** The order chips: [key] alone says Selected; the others don't. */
    private fun assertOnlyChosen(key: String) {
        for (k in listOf(MoneyClear.BY_RATE, MoneyClear.BY_SMALL)) {
            val state = compose.onNodeWithTag("money-clear-order-$k", useUnmergedTree = true).fetchSemanticsNode()
                .config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.StateDescription)
            if (k == key) assertTrue(state == "Selected", "$k should be the chosen order")
            else assertTrue(state == null, "$k isn't chosen but says $state")
        }
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun planClearsTheCardsInEitherOrderAndMakesItAGoal() {
        val core = open()
        plan(core)
        assertTrue(showsText("24.9% APR"), "the typed APR should show on its card")
        // Week 10 A1 (g04 5): each card owes on Plan what it owes on Accounts, sign and all, and the same card's sheet on
        // Bills has the same APR and a due day (the shared month types them all).
        val listed = os.meka.core.domain.MoneyAccountList.items(core.moneyView.value).associateBy { it.id }
        for (c in core.moneyView.value.clear!!.cards) {
            val owed = compose.onNodeWithTag("money-clear-owed-${c.id}", useUnmergedTree = true).fetchSemanticsNode()
                .config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.Text) { emptyList() }.joinToString { it.text }
            assertTrue(owed == listed[c.id]?.amount, "${c.name} owes $owed on Plan but ${listed[c.id]?.amount} on Accounts")
            val card = core.moneyView.value.cards!!.rows.first { it.id == c.id }
            assertTrue(card.dueLine != os.meka.core.domain.MoneyCards.NO_DUE, "${c.name} has an APR on Plan but no due day on Bills")
            assertTrue(card.fields.first { it.key == os.meka.core.domain.MoneyCards.APR }.value.isNotEmpty(), "${c.name}'s sheet has no APR")
        }
        assertTrue(showsText("Pay each month, both cards"))
        assertTrue(shows("money-clear-free") && shows("money-clear-interest"))
        assertTrue(showsText("Paying only the minimums"))
        assertTrue(showsText("first saves about"), "highest interest first should say what it saves")
        // Walk-through 2026-12-13 A3 (g2b 4): the cover's shot picks the same order as the open Fold's, so the two read
        // alike; only the chosen chip says Selected (and only it is filled).
        assertOnlyChosen(MoneyClear.BY_RATE)
        compose.onNodeWithTag("screen").captureRoboImage("build/outputs/roborazzi/money-plan-clear-cover.png")
        assertCardNotGold("money-plan-clear-cover", atLeast = 3)
        tap("money-clear-order-${MoneyClear.BY_SMALL}")
        assertTrue(showsText("Smallest-first clears"), "smallest first should say it costs more")
        assertOnlyChosen(MoneyClear.BY_SMALL)
        // Walk-through 2026-11-15, A15: the Debt-free tile never leaves "mo" alone ("Dec 2027 · 14 / mo").
        // 2026-11-22, A22: nor ends a line on its dot ("Dec 2027 · / 14 mo"); the tile is laid by DotListText.
        compose.onAllNodesWithTag("money-clear-free", useUnmergedTree = true).fetchSemanticsNodes().forEach { n ->
            val free: String = (listOf(n) + n.children).firstNotNullOf { c: androidx.compose.ui.semantics.SemanticsNode ->
                c.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.joinToString("") { s -> s.text }
            }
            val plain = os.meka.core.domain.DotBreak.plain(free)
            ScreenShots.assertNoLoneWords(compose, "money-plan-clear-cover", listOf(free))
            ScreenShots.assertNoDotEndingALine(compose, "money-plan-clear-cover", listOf(plain))
            assertTrue(plain.contains(" · ") && plain.endsWith(" mo"), "the Debt-free tile reads its date and months: $plain")
        }
        tap("money-clear-use")
        fun made() = core.goalsView.value.goals.any { it.title.startsWith("Clear my cards by ") }
        repeat(40) { if (!made()) { Thread.sleep(50); runBlocking { core.tick() }; settle() } }
        assertTrue(made(), "Use this plan didn't put the goal in Goals")
    }

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun clearMyCardsOnTheOpenFold() {
        val core = open()
        plan(core)
        assertTrue(showsText("Rewards card") && showsText("Platinum card"))
        assertOnlyChosen(MoneyClear.BY_RATE)
        compose.onNodeWithTag("screen").captureRoboImage("build/outputs/roborazzi/money-plan-clear-unfolded.png")
        assertCardNotGold("money-plan-clear-unfolded", atLeast = 3)
    }
}
