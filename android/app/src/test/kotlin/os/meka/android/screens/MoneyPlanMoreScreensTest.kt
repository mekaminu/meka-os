package os.meka.android.screens

import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import kotlin.math.abs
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
import os.meka.core.domain.MoneyPlanMore
import os.meka.core.domain.MoneyTab
import os.meka.core.domain.MoneyTabs
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore

/**
 * Plan's lower half, slice 1 (approved mockup `Phone-PlanMore.dc.html`): with no £ goal, GOALS is a card of start tiles
 * and Add a £ goal opens its sheet; the forecast is In / Out / Left over tiles, the 6 · 12 months toggle, the bars and
 * the By tiles, with What if I cut… under them. Three whole months of invented statements; shot on the cover screen
 * and the open Fold in Dark (rule 13: invented data only).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class MoneyPlanMoreScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London

    private companion object {
        const val SETTLE_MS = 3_000L
        // Walk-through 2026-12-06 A5 (g2b 1): these shots read the Money shots' month ([MoneyShotMonth.fill]); their own
        // statement (council tax, pay and two shops a month) had nothing over usual, so Obi's money check said "Nothing to
        // look at just now" here beside "2 ideas" on Plan's other shots and Spending's "Groceries over usual".
        /**
         * Slice 2: a week away on the card in invented statements — two payments abroad, each with a foreign fee.
         * Walk-through 2026-11-08 A32: they end on the day the other Money shots' statements end (they ended on 13).
         * Walk-through 2026-11-15 A13 (g1b 6): that day is Tue 20 Oct ([MoneyShotMonth]'s last line, Accounts'
         * "Statement to Tue 20 Oct"); Challenges said "Your statements reach Thu 15 Oct" beside it.
         * Found and fixing week 9, A1 (g05 1, g04 8): the week is the Money shots' own card month now, so every shot of
         * this month has it (Plan's "October so far" read £645 here and £583 on the forecast and goals shots).
         */
        const val CARD = MoneyShotMonth.CARD
        /** [CARD]'s account: the Platinum Card Accounts and Bills list on the other Money shots (the week abroad joins its statement). */
        const val CARD_NAME = MoneyShotMonth.CARD_NAME
        /** The last day of [CARD], the day every Money shot's statements run to. */
        const val LAST_DAY = "20/10/2026"
    }

    private fun open(card: Boolean = false, goals: Boolean = true): MekaCore {
        // [card] names the shots that show the week abroad (Challenges, Paying abroad); every shot's month holds it.
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, ThemeChoice.DARK)
        val core = MekaCore(
            householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
            secureRandom = Random(43), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
        )
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            core.openMoney()
            // Found and fixing week 9, A1 (g05 2): the month's two money goals come with it, as on every Plan shot;
            // only the empty goals card's own shot leaves them out.
            MoneyShotMonth.fill(core, goals = goals)
            // Walk-through 2026-11-22 A13 (g1b 8): the card is the Money shots' own Platinum card; "Credit card" was
            // a card Accounts and Bills never list. Week 9, A1: its week abroad comes with [MoneyShotMonth.fill].
            core.tick()
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) { MoneyPane(core, onClose = {}) }
            }
        }
        settle()
        // Walk-through 2026-12-06 A5: the same money check as every Plan shot on this month (a week abroad adds no idea).
        MoneyShotMonth.assertCheck(core, if (card) "plan-challenges" else "plan-forecast")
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

    private fun plan(core: MekaCore, goals: Boolean = true) {
        pick(MoneyTab.PLAN)
        val v = core.moneyView.value
        val f = v.forecast ?: fail("the forecast isn't on Plan")
        if (MoneyPlanMore.forecast(f, 12, 0) == null) fail("three whole months with pay should make the forecast's tiles: ${f.notReady}")
        if (f.outRounded != MoneyShotMonth.FORECAST_OUT_PENCE) fail("OUT / MONTH is ${f.outRounded}p, not the Money shots' ${MoneyShotMonth.FORECAST_OUT_PENCE}p")
        val titles = v.goals?.rows.orEmpty().map { it.title }
        if (goals && titles.sorted() != listOf(MoneyShotMonth.CHRISTMAS, MoneyShotMonth.HOLIDAY)) fail("the month's two money goals should be on Plan, not $titles")
        if (!goals && titles.isNotEmpty()) fail("there should be no £ goal yet, not $titles")
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun theForecastIsTilesAndBars() {
        val core = open()
        // Found and fixing week 9, A1 (g05 1, g04 8): the forecast's month is the challenges shots' month, week abroad
        // and all, and Spending's latest payments show it (Paying abroad named payments Spending never listed).
        val month = core.moneyView.value.month ?: fail("no month")
        assertTrue(month.txns.any { it.merchant.startsWith(MoneyShotMonth.MARKET) && it.category == "groceries" }, "the week abroad isn't in the forecast shots' month")
        assertTrue(month.spending?.latest.orEmpty().flatMap { it.rows }.any { it.merchant.startsWith(MoneyShotMonth.MARKET) },
            "Spending's latest payments leave out the week abroad")
        plan(core)
        scrollTo("money-forecast-tiles")
        assertTrue(showsText(MoneyPlanMore.IN) && showsText(MoneyPlanMore.LEFT), "the forecast should open on its tiles")
        assertTrue(shows("money-forecast-bars") && shows("money-cut-slider"), "the bars and What if I cut… should be on the card")
        assertTrue(showsText(MoneyPlanMore.CUT_HINT))
        assertTrue(showsText("LEFT BY OCT 2027"), "the 12-month tile should name its month")
        // Walk-through A11 (2026-11-08): the tiles' labels whole ("OUT / MONTH", never "OUT /").
        ScreenShots.assertNotCut(compose, "plan-forecast-tiles-cover", listOf(MoneyPlanMore.IN, MoneyPlanMore.OUT, MoneyPlanMore.LEFT, "LEFT BY OCT 2027"))
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "plan-forecast-tiles-cover"))
        assertChartsNotGold("plan-forecast-tiles-cover", atLeast = 3)
        // Found and fixing week 7, A5: the shots' October runs ahead of the average month the forecast uses, so the card
        // says so under its tiles (OUT / MONTH isn't read as this month's pace).
        val ahead = core.moneyView.value.forecast?.aheadLine ?: fail("October runs ahead of the average month, so the forecast should say so")
        assertTrue(ahead.startsWith("October so far: "), ahead)
        // Walk-through A32: the month names under the twelve bars never touch ("Apr" ran into "May" on the cover).
        val names = compose.onAllNodes(
            SemanticsMatcher("a forecast month") { n -> n.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("money-forecast-month-") == true },
            useUnmergedTree = true,
        ).fetchSemanticsNodes().map { it.boundsInRoot }.sortedBy { it.left }
        assertTrue(names.size == 6, "over 12 months every other month should be named, not ${names.size}")
        names.zipWithNext().forEach { (a, b) -> assertTrue(a.right < b.left, "two month names touch: $a and $b") }
        // Walk-through A32: What if I cut…'s track runs edge to edge under the bars (it stopped ~10 dp short each side).
        // (With Obi's money check above the forecast the card runs past the cover's bottom: bring the track on screen.)
        compose.mainClock.autoAdvance = true
        compose.onNodeWithTag("money-cut-slider-track", useUnmergedTree = true).performScrollTo()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        settle()
        val bars = compose.onNodeWithTag("money-forecast-bars").fetchSemanticsNode().boundsInRoot
        val track = compose.onNodeWithTag("money-cut-slider-track", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue(abs(track.left - bars.left) <= 1f && abs(track.right - bars.right) <= 1f, "the slider's track $track should span the bars $bars")
        tap("money-forecast-span-6")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "plan-forecast-six-cover"))
        // Found and fixing week 9, A1 (g05 2): the month's goals sit under the forecast, as on the goals card's own shots.
        scrollTo("money-goals-card")
        assertTrue(showsText(MoneyShotMonth.CHRISTMAS) && showsText(MoneyShotMonth.HOLIDAY), "the month's goals aren't under the forecast")
        if (showsText(MoneyPlanMore.GOALS_EMPTY_TITLE)) fail("Plan says there are no money goals beside the month's two")
    }

    /**
     * Found and fixing week 9, A1 (g05 2): the empty goals card is its own shot, the one Plan shot of this month with no
     * goal (every other has Christmas and Holiday 2027), named so.
     */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun goalsStartFromATileWithNoGoalYet() {
        val core = open(goals = false)
        plan(core, goals = false)
        scrollTo("money-goals-empty")
        assertTrue(showsText(MoneyPlanMore.GOALS_EMPTY_TITLE), "no £ goal should show the start card")
        assertTrue(shows("money-goal-start-add"), "Add a £ goal should always be a tile")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "plan-goals-empty-cover"))
        // Week 10 A7 (g06 5): the £ goes down with its word, "Add / a £ goal", never "Add a £ / goal".
        ScreenShots.assertWholeOnALine(compose, "plan-goals-empty-cover", listOf("a £ goal"))
        // Walk-through 2026-12-06 A15: the empty card's ring and its start tiles' icons aren't gold beside Plan's lead.
        assertTrue(shows("money-goals-empty-mark"), "Goals' empty card should have its ring")
        assertChartsNotGold("plan-goals-empty-cover", atLeast = 2)
        tap("money-goal-start-add")
        assertTrue(shows("money-add-goal-sheet") && showsText(MoneyPlanMore.ADD_AMOUNT_HINT), "Add a £ goal should open its sheet")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "plan-add-goal-cover"))
        // Walk-through A26: one gold button (Add goal); the way out is a quiet Cancel, not a second gold Done.
        compose.onNodeWithTag("money-add-goal-sheet-done").assertTextEquals(MoneyPlanMore.CANCEL)
    }

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun theForecastTilesOnTheOpenFold() {
        val core = open()
        plan(core)
        scrollTo("money-forecast-tiles")
        assertTrue(showsText(MoneyPlanMore.OUT))
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "plan-forecast-tiles-unfolded"))
        assertChosenChipsNotGold("plan-forecast-tiles-unfolded", span = true, funChip = false)
    }

    /**
     * Week 10 A9 (g06 2): the forecast's chosen span chip (and, once picked, fun money's chosen amount) is marked not gold,
     * a quiet strong-ink tint, so Make it a goal stays Plan's one gold thing.
     */
    private fun assertChosenChipsNotGold(name: String, span: Boolean, funChip: Boolean) {
        if (span) {
        val spans = compose.onAllNodes(SemanticsMatcher.keyIsDefined(os.meka.android.ask.LitGoldKey) and hasTestTagPrefix("money-forecast-span-"), useUnmergedTree = true)
            .fetchSemanticsNodes()
        assertTrue(spans.isNotEmpty(), "$name: the chosen span chip isn't checked for gold")
        assertTrue(spans.none { it.config[os.meka.android.ask.LitGoldKey] }, "$name: the chosen span chip is brass")
        }
        if (funChip) {
            val chip = compose.onAllNodesWithTag("money-fun-chip-60", useUnmergedTree = true).fetchSemanticsNodes().singleOrNull()
                ?: fail("$name: no £60 chip")
            if (chip.config.getOrNull(os.meka.android.ask.LitGoldKey) != false) fail("$name: the chosen £60 chip is brass")
        }
    }

    private fun hasTestTagPrefix(prefix: String) = SemanticsMatcher("tag starts with $prefix") {
        it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.TestTag)?.startsWith(prefix) == true
    }

    private fun until(core: MekaCore, check: () -> Boolean) {
        repeat(40) { if (!check()) { Thread.sleep(50); runBlocking { core.tick() }; settle() } }
    }

    /** Slice 2: CHALLENGES as two tiles (No-spend days, Fun money with £40/£60/£80) and PAYING ABROAD's fees tile and bars. */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun challengesAreTwoTilesAndPayingAbroadShowsItsFees() {
        val core = open(card = true)
        pick(MoneyTab.PLAN)
        scrollTo("money-challenge-tiles")
        assertTrue(showsText(MoneyPlanMore.NO_SPEND) && showsText(MoneyPlanMore.FUN), "the challenges should be two tiles")
        assertTrue(showsText(MoneyPlanMore.START_COUNTING) && showsText(MoneyPlanMore.FUN_NOT_SET), "nothing set yet")
        // Week 10 A1 (g06 7): Not set has no empty track under it, and no key while nothing is counted.
        if (shows("money-fun-bar")) fail("Not set fun money shouldn't draw an empty bar")
        if (shows("money-nospend-key")) fail("the dots' key should wait until counting starts")
        assertPlanOneGold(core, "plan-challenges-tiles-cover")
        // Walk-through A28: "Pick a week's fun money" keeps "fun money" together, and the cap row wraps whole.
        ScreenShots.assertNoLoneWords(compose, "plan-challenges-tiles-cover", listOf(MoneyPlanMore.FUN_PICK, MoneyPlanMore.CAP_ROW))
        // Week 10 A7 (g06 5): both say it short enough for one line on the cover, beside FUN MONEY and Set ›.
        ScreenShots.assertLaidOneLine(compose, "plan-challenges-tiles-cover", MoneyPlanMore.FUN_PICK)
        ScreenShots.assertLaidOneLine(compose, "plan-challenges-tiles-cover", MoneyPlanMore.CAP_ROW)
        // Walk-through A32: the week's dots are round 24 dp marks (they were ~17 dp ovals), seven of them inside the
        // tile, none a tap target (Start counting is the tile's one control).
        val d = compose.density.density
        val dots = compose.onAllNodes(hasTestTag("money-nospend-dot"), useUnmergedTree = true).fetchSemanticsNodes()
        if (dots.size != 7) fail("the week should have seven no-spend dots, not ${dots.size}")
        val tile = compose.onNodeWithTag("money-nospend-tile").fetchSemanticsNode().boundsInRoot
        dots.forEach { n ->
            val w = n.size.width / d
            val h = n.size.height / d
            if (w < MoneyPlanMore.DAY_DOT - 0.5f || kotlin.math.abs(w - h) > 0.5f)
                fail("a no-spend dot is ${w.toInt()} × ${h.toInt()} dp, not a round ${MoneyPlanMore.DAY_DOT} dp mark")
            val b = n.boundsInRoot
            if (b.left < tile.left - 0.5f || b.right > tile.right + 0.5f) fail("a no-spend dot runs out of its tile")
        }
        if (compose.onAllNodes(hasTestTag("money-nospend-dots") and androidx.compose.ui.test.hasClickAction())
                .fetchSemanticsNodes().isNotEmpty()) fail("the no-spend dots only show the week; they shouldn't be a target")
        assertTrue(shows("money-cap-row"), "Cap a category for the month should follow the tiles")
        val tv = core.moneyView.value.travel ?: fail("the card's week abroad should make PAYING ABROAD")
        if (MoneyPlanMore.abroadTiles(tv) == null) fail("PAYING ABROAD should have the card's row: ${tv.tip}")
        // Found and fixing week 7, A12 (g2b 9): the untouched tiles, as the forecast's shots show them; the hand's
        // started state is its own by-hand shot at the end.
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "plan-challenges-tiles-cover"))
        scrollTo("money-abroad-fees")
        assertTrue(showsText(MoneyPlanMore.ABROAD_HEAD) && showsText("£1.80"), "the year's foreign fees should be the big tile")
        assertTrue(shows("money-abroad-payments-toggle"))
        tap("money-abroad-payments-toggle")
        assertTrue(shows("money-abroad-payments") && showsText("£1.20 fee"), "See the payments behind it should list each fee")
        // Walk-through 2026-11-22 A13 (g1b 8): each fee names who was paid and the bar the card he has.
        assertTrue(showsText("Restaurante Sol · Sun 18 Oct") && showsText("Mercado Central · Tue 20 Oct"),
            "each fee row should name the payee abroad, not the payment's category")
        if (showsText("Other · ")) fail("a fee row shows the category \"Other\" where the payee goes")
        // Walk-through 2026-12-27 A8 (g05 8): by the short name Accounts gives it ("Platinum card"), not the imported one.
        assertTrue(showsText(os.meka.core.domain.MoneyAccountNames.shortName(CARD_NAME)) && !showsText(CARD_NAME),
            "PAYING ABROAD's bar should be the Platinum card Accounts lists")
        // A32: the fees' days are the card's own, ending on the 15th like the other Money shots.
        assertTrue(CARD.trimEnd().lines().last().startsWith(LAST_DAY) && showsText("Tue 20 Oct"),
            "the last fee should be on Tue 20 Oct, the day the other Money shots' statements end")
        assertTrue(MoneyShotMonth.CURRENT.trimEnd().lines().last().startsWith(LAST_DAY), "the shots' month should end on $LAST_DAY too")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "plan-abroad-tiles-cover"))
        // Walk-through 2026-12-06 A15: PAYING ABROAD's bars are never gold beside Plan's lead (a fee-free one is the strong ink).
        assertChartsNotGold("plan-abroad-tiles-cover", atLeast = 1)
        startedByHand(core, "plan-challenges-by-hand-cover")
    }

    /**
     * The hand starts No-spend days and picks £60 of fun money, the state both the cover and the open Fold shoot
     * (walk-through 2026-12-01 A12, g1b 4: the cover showed "Stop counting" and "£60 of £60" while the open Fold of the
     * same state showed "Start counting" and "Not set").
     */
    private fun startBothChallenges(core: MekaCore) {
        tap("money-nospend-toggle")
        until(core) { showsText(MoneyPlanMore.STOP_COUNTING) }
        assertTrue(showsText(MoneyPlanMore.STOP_COUNTING), "Start counting should switch no-spend days on")
        tap("money-fun-chip-60")
        // Waits on the tile's own value: "of £60" alone also matched PAYING ABROAD's "about 3% of £60", so the open
        // Fold's shot was taken while the tile still said "Not set".
        until(core) { funSet() }
        assertTrue(funSet(), "£60 should set the week's fun money on its tile")
    }

    /**
     * Walk-through 2026-12-01 A16 (g1a 6, g1b 5): the open Fold had "Make it a goal" and "Start counting" filled gold side
     * by side. Plan has one gold button, the first of its order; Start counting is outlined while Make it a goal shows.
     */
    private fun assertPlanOneGold(core: MekaCore, name: String) {
        val marked = compose.onAllNodes(SemanticsMatcher.keyIsDefined(os.meka.android.ask.MoneyPlanGoldKey), useUnmergedTree = true)
            .fetchSemanticsNodes().map { it.config[os.meka.android.ask.MoneyPlanGoldKey] }
        if (marked.count { it } > 1) fail("$name: Plan has ${marked.count { it }} gold buttons on screen, not 1")
        if (core.moneyView.value.save == null) fail("$name: What if I save… should be on Plan to lead")
        val toggle = compose.onNodeWithTag("money-nospend-toggle", useUnmergedTree = true).fetchSemanticsNode()
        if (toggle.config.getOrNull(os.meka.android.ask.MoneyPlanGoldKey) != false) fail("$name: Start counting is gold beside Make it a goal")
    }

    /**
     * Walk-through 2026-12-06 A15: nothing on Plan's charts and tiles is gold (the sliders, the bars, a lit tile, the cut's
     * figure, Stop counting, fun money's bar, Set ›), so Plan's lead button is its one gold; [atLeast] of them are checked.
     */
    private fun assertChartsNotGold(shot: String, atLeast: Int) {
        val gold = compose.onAllNodes(SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, true), useUnmergedTree = true).fetchSemanticsNodes().size
        assertTrue(gold == 0, "$shot: $gold of Plan's charts and tiles in gold")
        val checked = compose.onAllNodes(SemanticsMatcher.keyIsDefined(os.meka.android.ask.LitGoldKey), useUnmergedTree = true).fetchSemanticsNodes().size
        assertTrue(checked >= atLeast, "$shot: only $checked of Plan's charts and tiles checked for gold")
    }

    /**
     * The tile's own value is what's left of the week's £60 (walk-through 2026-12-06 A5: on the Money shots' month the week
     * already has spending, so it isn't "£60"); set means no "Not set" in it and "left of £60" (or "over £60") under it.
     */
    private fun funSet(): Boolean {
        val values = compose.onAllNodesWithTag("money-fun-value", useUnmergedTree = true).fetchSemanticsNodes()
            .map { n -> n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }.orEmpty() }
        return values.isNotEmpty() && values.none { it == MoneyPlanMore.FUN_NOT_SET } && !showsText(MoneyPlanMore.FUN_NOT_SET) &&
            (showsText("${MoneyPlanMore.FUN_LEFT_OF} £60") || showsText("over £60"))
    }

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun challengesAndPayingAbroadOnTheOpenFold() {
        val core = open(card = true)
        pick(MoneyTab.PLAN)
        scrollTo("money-challenge-tiles")
        assertTrue(showsText(MoneyPlanMore.START_COUNTING) && showsText(MoneyPlanMore.FUN_NOT_SET), "nothing set yet")
        assertPlanOneGold(core, "plan-challenges-tiles-unfolded")
        // A12: the same untouched state as the cover's shot and the forecast's shots; the started one is by hand.
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "plan-challenges-tiles-unfolded"))
        assertChartsNotGold("plan-challenges-tiles-unfolded", atLeast = 2)
        scrollTo("money-abroad-fees")
        assertTrue(showsText(MoneyPlanMore.FEES_LABEL))
        // Walk-through 2026-11-08 A23: scrolling only to the fees left PAYING ABROAD at the screen's bottom edge, so
        // scroll on to its last row and check the fees and the bars' toggle both sit wholly on screen.
        scrollTo("money-abroad-payments-toggle")
        if (!ScreenShots.wholeOnScreen(compose, "money-abroad-fees")) fail("PAYING ABROAD's fees tile isn't wholly in the shot")
        if (!ScreenShots.wholeOnScreen(compose, "money-abroad-payments-toggle")) fail("PAYING ABROAD's last row isn't wholly in the shot")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "plan-abroad-tiles-unfolded"))
        assertChartsNotGold("plan-abroad-tiles-unfolded", atLeast = 1)
        startedByHand(core, "plan-challenges-by-hand-unfolded")
    }

    /**
     * Found and fixing week 7, A12 (g2b 9): the cover's forecast shots showed the challenges untouched ("Not set", empty
     * days) while the open Fold's challenge and abroad shots, with no by-hand in their names, showed them started
     * ("£60", "Stop counting"). Every plain shot now shows the untouched tiles, on both sizes; the hand starts both
     * challenges last and that state is its own `*-by-hand-*` shot, the same on the cover and the open Fold.
     */
    /**
     * Found and fixing week 10, A1 (g06 3, 4, 7): a day with spending was a dark filled mark that read as ticked under
     * "0 this week". Only a no-spend day is filled (gold), the key says so, and fun money says what's left.
     */
    private fun assertWeekDotsRead(core: MekaCore, name: String) {
        assertTrue(shows("money-nospend-key") && showsText(MoneyPlanMore.NO_SPEND_KEY), "$name: the no-spend dots need their key while counting")
        val t = MoneyPlanMore.challengeTiles(core.moneyView.value.challenges ?: fail("$name: no challenges"))
        val filled = t.noSpend.dots.count { it.noSpend }
        if (t.noSpend.count != "$filled") fail("$name: ${t.noSpend.count} this week but $filled days filled")
        assertTrue(t.funMoney.of.startsWith(MoneyPlanMore.FUN_LEFT_OF) || t.funMoney.over, "$name: fun money should say it's what's left: ${t.funMoney.of}")
        assertTrue(shows("money-fun-bar"), "$name: a set pot has its bar")
    }

    private fun startedByHand(core: MekaCore, name: String) {
        scrollTo("money-challenge-tiles")
        assertTrue(showsText(MoneyPlanMore.START_COUNTING) && showsText(MoneyPlanMore.FUN_NOT_SET),
            "$name: every shot before the hand's should show the challenges untouched")
        startBothChallenges(core)
        scrollTo("money-challenge-tiles")
        assertPlanOneGold(core, name)
        assertWeekDotsRead(core, name)
        assertChosenChipsNotGold(name, span = false, funChip = true)
        ScreenShots.reshootAfterHand(compose, "money", name)
    }
}
