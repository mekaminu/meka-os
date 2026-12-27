package os.meka.android.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.assertCountEquals
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import kotlin.test.fail
import org.junit.Rule
import android.os.Looper
import org.robolectric.Shadows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import os.meka.android.ask.MoneyPane
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.core.domain.MoneyAccountList
import os.meka.core.domain.MoneyRules
import os.meka.core.domain.MoneyTab
import os.meka.core.domain.MoneyTabs
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore
import kotlin.random.Random

/**
 * The quality gate, slice 11 (build plan: "the same shots for every other screen (Money, …)"): Ask → Life → Money on the
 * Fold's cover and inner screens, opened (the fingerprint's yes stood in by [MekaCore.openMoney]): nothing imported yet,
 * one account with a few payments, and a full month (two accounts, September and October, groceries, eating out,
 * transport, bills, salary, a pension counted in net worth), Dark and Light. Saved under `money/` (the `fold-screens`
 * artifact, then the `screens` branch's docs/screens/fold/money/) and read for nonsense, cut lines and words broken in
 * two. Invented data only (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class MoneyScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London

    private lateinit var shotCore: MekaCore

    private fun core(): MekaCore = MekaCore(
        householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
        secureRandom = Random(23), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    private companion object {
        const val SETTLE_MS = 3_000L

        const val ONE = "Date,Description,Amount\n" +
            "02/10/2026,TESCO STORES 2041,-40.00\n" +
            "03/10/2026,COSTA COFFEE,-3.20\n" +
            "05/10/2026,SALARY OAKFIELD LTD,2500.00\n"

    }

    private enum class Fill { EMPTY, ONE, MANY }

    private fun settle() {
        repeat((SETTLE_MS / 100).toInt()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(100)
    }

    /**
     * Found and fixing, week 8, A15 (g2a 8): on Spending the only gold thing is "Sort them ›" when it is on screen; [checked]
     * other things must have said they're in ink, so an unmarked gold line can't pass unseen.
     */
    private fun assertSpendingGold(name: String, checked: Int) {
        fun marked(gold: Boolean) = compose.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, gold), useUnmergedTree = true).fetchSemanticsNodes()
        val gold = marked(true).map { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.TestTag) ?: "unnamed" }
        val want = if (compose.onAllNodesWithTag("money-sort-them", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) emptyList() else listOf("money-sort-them")
        if (gold != want) fail("$name: gold on Spending is $gold, not $want")
        val ink = marked(false).size
        if (ink < checked) fail("$name: only $ink things on Spending checked for gold, not $checked")
    }

    private fun shoot(name: String, fill: Fill, theme: ThemeChoice = ThemeChoice.DARK, tab: MoneyTab = MoneyTabs.FIRST) {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        val core = core()
        shotCore = core
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            // The fingerprint's yes: the pane only asks for it while Money is locked.
            core.openMoney()
            when (fill) {
                Fill.EMPTY -> Unit
                Fill.ONE -> check(!core.importMoneyStatement("Current account", ONE).refused)
                Fill.MANY -> {
                    MoneyShotMonth.fill(core)
                }
            }
            core.tick()
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    MoneyPane(core, onClose = {})
                }
            }
        }
        settle()
        // Money redesign (B), slice 1: the tab's pill, as he'd tap it.
        if (tab != MoneyTabs.FIRST) {
            // The row scrolls sideways on the cover screen, so Accounts may start partly off the edge: its click action, not
            // a touch at its centre (and not performScrollTo, whose animated scroll never ends with the clock held).
            compose.onNodeWithContentDescription(MoneyTabs.spoken(tab, chosen = false), useUnmergedTree = true)
                .performSemanticsAction(SemanticsActions.OnClick)
            // The main looper runs too (the view's flow and the tab's state land there), else the shot catches the tab
            // before it switched: the mockup check of 2026-10-28 found Bills, Plan and Trading shot empty under "Spending".
            settle()
        }
        // Shot first, so a failing screen is still in the `fold-screens` artifact to look at.
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", name))
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertReadable(compose, name, emptyList(), mustShow = false)
        ScreenShots.assertNoBrokenWords(compose, name)
        // Walk-through 2026-12-01 A21: every pill, chip, tab and link on each tab takes a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, alsoRoles = setOf(Role.Tab, Role.RadioButton))
        ScreenShots.assertShows(compose, name, MoneyRules.TITLE)
        // Walk-through 2026-11-22 A12: the ring's middle stays inside its hole (it checks something on a full Spending).
        val ringLines = ScreenShots.assertInsideRing(compose, name)
        if (fill == Fill.MANY && tab == MoneyTab.SPENDING && ringLines < 2) fail("$name: the ring's middle drew $ringLines lines")
        val v = core.moneyView.value
        if (v.locked) fail("$name: Money is still locked after opening")
        // Walk-through 2026-11-22, A22: the forecast's and payday's not-ready lines and every idea's why break at their dot
        // where they wrap (Plan's "A forecast needs two whole months / of statements", the open Fold's lead idea "… £191.75
        // so far / in October · 10 days to go."), never ending or starting a line on it.
        val dotted = listOfNotNull(v.forecast?.notReady, v.payday?.notReady) + v.check?.ideas.orEmpty().map { it.why }
        ScreenShots.assertNoDotEndingALine(compose, name, dotted)
        ScreenShots.assertNoDotStartingALine(compose, name, dotted)
        fun tagged(t: String) = compose.onAllNodesWithTag(t, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        if (tagged("money-check-lead") && !tagged("money-lead-why")) fail("$name: the lead idea's why isn't laid at its dot")
        // Money's top as the mockup: the line under the title only when nothing is in yet ("2 accounts · …" is gone), and
        // the chosen tab's pill really is the chosen one in the shot.
        val summaryShown = compose.onAllNodesWithTag("money-summary", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        if (summaryShown != os.meka.core.domain.MoneyHeader.showsSummary(v)) fail("$name: the line under the title shows=$summaryShown")
        if (compose.onAllNodesWithContentDescription(MoneyTabs.spoken(tab, chosen = true), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
            fail("$name: the ${tab.label} pill isn't the chosen one")
        // Slice 1 of the redesign: five tabs, the chosen one selected, and only its own sections on screen.
        MoneyTabs.ALL.forEach { t ->
            val spoken = MoneyTabs.spoken(t, chosen = t == tab)
            if (compose.onAllNodesWithContentDescription(spoken, useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
                fail("$name: no \"$spoken\" pill")
        }
        // Walk-through 2026-11-02, A14: a row that runs off the screen ends in a peek of a pill (part way along it), never
        // with a pill's end right at the screen's edge.
        val edge = compose.onNodeWithTag("screen").fetchSemanticsNode().boundsInRoot.right
        val pills = MoneyTabs.ALL.map { t ->
            compose.onNodeWithContentDescription(MoneyTabs.spoken(t, chosen = t == tab), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        }
        if (pills.last().right > edge) {
            val cut = pills.firstOrNull { it.left < edge && it.right > edge }
                ?: fail("$name: the tab row's edge falls between two pills")
            val shown = (edge - cut.left) / cut.width
            if (shown < 0.25f || shown > 0.75f) fail("$name: the pill at the screen's edge shows ${"%.0f".format(shown * 100)}% (want a peek)")
        }
        // Walk-through 2026-11-08, A25: the open tab is whole on screen (Accounts was cut to "Ac" at the cover's edge).
        val open = pills[MoneyTabs.ALL.indexOf(tab)]
        val left = compose.onNodeWithTag("screen").fetchSemanticsNode().boundsInRoot.left
        if (open.left < left - 0.5f || open.right > edge + 0.5f)
            fail("$name: the open ${tab.label} pill runs off the screen (${open.left}..${open.right} of $left..$edge)")
        val importShown = compose.onAllNodesWithText(os.meka.core.domain.MoneyMore.DATA).fetchSemanticsNodes().isNotEmpty()
        // (A lazy list only lays out what's on screen, so Import is only required on Accounts with nothing above it.)
        if (importShown && tab != MoneyTab.ACCOUNTS) fail("$name: Import a statement shows on ${tab.label}")
        if (!importShown && tab == MoneyTab.ACCOUNTS && fill == Fill.EMPTY) fail("$name: Import a statement is missing from Accounts")
        // Walk-through 2026-11-08 A8: Spending's "Bills to come" tile and the Bills tab's card say the same figure, and the
        // full month's fixture has a bill to come (it showed £0 beside a £142 council tax and no Bills card).
        if (fill == Fill.MANY) {
            val toCome = v.month?.spending?.tiles?.firstOrNull { it.label == "Bills to come" }?.value
                ?: fail("$name: no Bills to come tile with a payday found")
            val card = v.bills?.amount ?: fail("$name: no Bills card while Spending says $toCome to come")
            if (toCome != card) fail("$name: Spending says $toCome to come, the Bills tab $card")
            if (toCome == "£0") fail("$name: the full month's fixture has nothing to come")
            // Walk-through 2026-11-08 A32: beside the bills to come, the last tile takes them off and says so.
            val last = v.month?.spending?.tiles?.lastOrNull()?.label
            if (last != os.meka.core.domain.MoneySpending.TILE_AFTER_BILLS) fail("$name: the tile beside Bills to come says $last, not After bills")
            // Found and fixing week 5, A13 (g1a 1, g1b 1): the council tax in the Bills row was paid Thu 1 Oct and the one
            // in Bills to come is the next; the row says so, so the £142 never reads as taken off twice.
            val billsRow = v.month?.spending?.rows?.firstOrNull { it.key == os.meka.core.domain.MoneyCategory.BILLS.key }
                ?: fail("$name: no Bills row on Spending")
            if (billsRow.note != "paid Thu 1 Oct · next Sun 1 Nov") fail("$name: the Bills row says \"${billsRow.note}\", not when it was paid and is next due")
        }
        // Walk-through 2026-11-08 A19: the three tiles' labels are one size ("Bills to come" read smaller than its
        // neighbours on the closed Fold), and so are their figures.
        if (tab == MoneyTab.SPENDING && fill == Fill.MANY) {
            val tiles = v.month?.spending?.tiles.orEmpty()
            fun sizeOf(text: String): Float? {
                val n = compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull() ?: return null
                val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
                n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
                return results.firstOrNull()?.layoutInput?.style?.fontSize?.value
            }
            val labels = tiles.mapNotNull { t -> sizeOf(t.label)?.let { t.label to it } }
            if (labels.size == tiles.size && labels.map { it.second }.distinct().size > 1) fail("$name: the tiles' labels differ in size: $labels")
            val values = tiles.mapNotNull { t -> sizeOf(t.value)?.let { t.value to it } }
            if (values.size == tiles.size && values.map { it.second }.distinct().size > 1) fail("$name: the tiles' figures differ in size: $values")
        }
        // Walk-through 2026-11-08 A10: the total card's head and the outside row said "Outside these accounts" twice.
        // Week 8, A15: no bank waits to be reconnected in these shots, so nothing on Accounts is gold.
        if (tab == MoneyTab.ACCOUNTS) {
            val gold = compose.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, true), useUnmergedTree = true)
                .fetchSemanticsNodes().map { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.TestTag) ?: "unnamed" }
            if (gold.isNotEmpty()) fail("$name: gold on Accounts is $gold, not nothing")
        }
        // Week 8, A15: the bar of the month's bills already paid is Bills' one gold thing.
        if (tab == MoneyTab.BILLS) ScreenShots.assertBillsGold(compose, name)
        if (tab == MoneyTab.ACCOUNTS && fill == Fill.MANY) {
            val said = compose.onAllNodesWithText(os.meka.core.domain.MoneyWorthOther.TITLE, useUnmergedTree = true).fetchSemanticsNodes().size
            if (said > 1) fail("$name: \"${os.meka.core.domain.MoneyWorthOther.TITLE}\" shows $said times")
        }
        if (tab != MoneyTab.SPENDING) {
            if (compose.onAllNodesWithText("WHERE IT WENT").fetchSemanticsNodes().isNotEmpty()) fail("$name: Spending's categories show on ${tab.label}")
            MoneyTabs.emptyCard(tab, v)?.let { e ->
                ScreenShots.assertShows(compose, name, e.title)
                ScreenShots.assertShows(compose, name, e.line)
                // Week 9 A8: the empty tab is a card, never a bare sentence under the tabs.
                if (compose.onAllNodesWithTag("money-tab-empty", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) fail("$name: the empty ${tab.label} isn't a card")
            }
            return
        }
        // Close and the mic at least; with a month in, the arrows, a tile and the ring's line too.
        assertSpendingGold(name, checked = if (fill == Fill.EMPTY) 2 else 5)
        when (fill) {
            // Nothing in: the line says how to start, never a month of "£0".
            Fill.EMPTY -> {
                ScreenShots.assertShows(compose, name, MoneyRules.EMPTY_SUMMARY.substringBefore(" ·"))
                ScreenShots.assertShows(compose, name, MoneyTabs.EMPTY_SPENDING)
                // Week 9 A8: one card, its Go to Accounts button, and the title not said again over the tabs.
                if (compose.onAllNodesWithTag("money-tab-empty-go", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) fail("$name: no Go to Accounts")
                val titleSaid = compose.onAllNodes(ScreenShots.plainText(MoneyRules.EMPTY_SUMMARY)).fetchSemanticsNodes().size
                if (titleSaid != 1) fail("$name: \"${MoneyRules.EMPTY_SUMMARY}\" shows $titleSaid times")
                // Slice 12: the how-to is said once (under Import a statement), never under the title as well.
                val said = compose.onAllNodes(ScreenShots.plainText(MoneyRules.EMPTY)).fetchSemanticsNodes().size
                if (said > 1) fail("$name: the empty line is said $said times")
            }
            else -> {
                val m = v.month ?: fail("$name: no month shown with a statement in")
                ScreenShots.assertShows(compose, name, m.label)
                // Money redesign (B2): the ring's middle says what went out (the old "Spent … · in …" line is gone).
                val sp = m.spending ?: fail("$name: no Spending view with a statement in")
                ScreenShots.assertShows(compose, name, sp.centre.top)
                ScreenShots.assertShows(compose, name, sp.centre.big)
                if (compose.onAllNodes(ScreenShots.plainText(m.spentLine)).fetchSemanticsNodes().isNotEmpty()) fail("$name: the old spent line still shows")
                // As the mockup: Categories · Needs vs wants sit under the ring and its tiles (over the rows), not above it
                // (on the open Fold they top the right column, beside the ring, as the mockup at Fold size).
                val columns = compose.onAllNodesWithTag("money-columns", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
                if (sp.needs != null && !columns) {
                    val chips = compose.onAllNodesWithTag("money-view-categories", useUnmergedTree = true).fetchSemanticsNodes()
                    val big = compose.onAllNodesWithText(sp.centre.big, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
                    if (chips.isNotEmpty() && big != null && chips.first().boundsInRoot.top < big.boundsInRoot.bottom)
                        fail("$name: the view chips sit above the ring")
                }
                // Slice 12: an average is named by the months it covers (two months of statements here, never "6-month").
                m.vsLine?.let { if ("6-month" in it) fail("$name: \"$it\" from ${v.accounts.size} account(s) of at most two months") }
                // Slice 13: a current account is never offered as a card (it waits behind "Show 1 more account"),
                // and the year's line doesn't repeat its head ("2026 SO FAR" over "Your year so far · …").
                if (compose.onAllNodesWithContentDescription("Current account is a card", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
                    fail("$name: the Current account is offered as a card")
                if (compose.onAllNodesWithText("Your year so far", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
                    fail("$name: the year's line repeats its head")
                // Slice 12: with no Hyperliquid address the set-up block waits below the month (and Import).
                val t = v.trading
                if (t != null && !v.tradingFirst) {
                    val monthTop = compose.onAllNodesWithText(m.label).fetchSemanticsNodes().firstOrNull()?.boundsInRoot?.top
                        ?: fail("$name: the month's label isn't on screen")
                    compose.onAllNodesWithText(t.head).fetchSemanticsNodes().forEach { n ->
                        if (n.boundsInRoot.top < monthTop) fail("$name: ${t.head} sits above the month")
                    }
                }
            }
        }
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverEmpty() = shoot("cover-dark-empty", Fill.EMPTY)

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverOne() = shoot("cover-dark-one", Fill.ONE)

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverMany() {
        shoot("cover-dark-many", Fill.MANY)
        // One column on the cover (MoneyColumns only on the open Fold); a cover-dark-one-column shot was this one's bytes.
        compose.onAllNodesWithTag("money-columns", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverManyLight() = shoot("cover-light-many", Fill.MANY, ThemeChoice.LIGHT)

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverBills() = shoot("cover-dark-bills", Fill.MANY, tab = MoneyTab.BILLS)

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverPlan() {
        shoot("cover-dark-plan", Fill.MANY, tab = MoneyTab.PLAN)
        checkHasItsBigLine("cover-dark-plan")
        MoneyShotMonth.assertCheck(shotCore, "cover-dark-plan")
        checkOneUsualAndShootWhatIf()
    }

    /**
     * Walk-through 2026-11-15 A4: Groceries' usual had three values across the shots (Spending's "£151 over usual", Plan's
     * "£131.50 over your 2-month average", What if's "Halve Groceries +£60" from another statement). The What if sheet is
     * now shot on the same month as Spending and Plan, and all three come from one usual month.
     */
    private fun checkOneUsualAndShootWhatIf() {
        val v = shotCore.moneyView.value
        val spend = v.month?.spending?.rows?.firstOrNull { it.key == os.meka.core.domain.MoneyCategory.GROCERIES.key }
            ?: fail("the shared month has no Groceries on Spending")
        val idea = v.check?.ideas?.firstOrNull { it.id == "over-groceries" } ?: fail("Groceries should be over usual on Plan")
        // One figure on both: Spending's note and Plan's idea.
        if (spend.note != idea.figure.removeSuffix(" over") + " over usual")
            fail("Spending says \"${spend.note}\" for Groceries, Plan's idea \"${idea.figure}\"")
        // One usual: the idea names it, and What if's Halve is half of it.
        val usual = Regex("""about £(\d+) a month""").find(idea.why)?.groupValues?.get(1)?.toLong()
            ?: fail("Plan's idea doesn't name its usual month: ${idea.why}")
        val halve = v.forecast?.cuts?.firstOrNull { it.key == os.meka.core.domain.MoneyCategory.GROCERIES.key }
            ?: fail("What if offers no Halve Groceries")
        val save = Regex("""£(\d+)""").find(halve.line)?.groupValues?.get(1)?.toLong() ?: fail("Halve's line has no figure: ${halve.line}")
        if (kotlin.math.abs(save * 2 - usual) > 10) fail("Halve Groceries saves £$save a month beside a usual of £$usual")
        // The What if sheet, as he'd open it from the forecast card.
        compose.mainClock.autoAdvance = true
        compose.onNode(androidx.compose.ui.test.hasScrollToIndexAction())
            .performScrollToNode(androidx.compose.ui.test.hasTestTag("money-forecast-card"))
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        settle()
        compose.onNodeWithTag("money-whatif-row", useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        settle()
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-plan-whatif"))
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-plan-whatif")
        // Walk-through 2026-12-20 A5 (g04 1): a cut is a whole-width row, never squeezed to a letter wide beside the others.
        val chips = compose.onAllNodesWithTag("money-cut-chip", useUnmergedTree = true).fetchSemanticsNodes()
        if (chips.size != v.forecast?.cuts?.size) fail("the What if sheet shows ${chips.size} cuts, the forecast has ${v.forecast?.cuts?.size}")
        val wide = chips.maxOf { it.boundsInRoot.width }
        chips.forEach { n ->
            val w = n.boundsInRoot.width; val h = n.boundsInRoot.height
            if (w < wide - 1f) fail("a What if cut is ${w}px wide beside one of ${wide}px: they should be whole-width rows")
            if (h > 72f * compose.density.density) fail("a What if cut is ${h}px tall: its words are squeezed")
        }
        if (compose.onAllNodes(ScreenShots.plainText(halve.label, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
            fail("the What if sheet doesn't show ${halve.label}")
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverTrading() = shoot("cover-dark-trading", Fill.MANY, tab = MoneyTab.TRADING)

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverAccounts() = shoot("cover-dark-accounts", Fill.MANY, tab = MoneyTab.ACCOUNTS)

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverEmptyAccounts() {
        shoot("cover-dark-empty-accounts", Fill.EMPTY, tab = MoneyTab.ACCOUNTS)
        // Found and fixing week 10, A1 (g04 2): "… import it here" has its Import a statement button, opening the sheet.
        val import = compose.onAllNodesWithTag("money-tab-empty-import", useUnmergedTree = true).fetchSemanticsNodes()
        if (import.isEmpty()) fail("cover-dark-empty-accounts: the empty card says import it here but has no Import button")
        compose.onNodeWithTag("money-tab-empty-import", useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        settle()
        if (compose.onAllNodesWithTag("money-more-sheet", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
            fail("cover-dark-empty-accounts: Import a statement didn't open Import, export and delete's sheet")
        if (compose.onAllNodesWithText(MoneyRules.ACCOUNT_HINT).fetchSemanticsNodes().isEmpty())
            fail("cover-dark-empty-accounts: the import sheet has no account field")
    }

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerAccountsLight() = shoot("inner-light-accounts", Fill.MANY, ThemeChoice.LIGHT, tab = MoneyTab.ACCOUNTS)

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerEmpty() = shoot("inner-dark-empty", Fill.EMPTY)

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerOne() = shoot("inner-dark-one", Fill.ONE)

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerManyLight() = shoot("inner-light-many", Fill.MANY, ThemeChoice.LIGHT)

    // Money on the open Fold (MoneyColumns): each tab's body in two columns, as the mockup at Fold size; one on the cover.
    // Walk-through A20: this is the open Fold's busy Spending shot (an inner-dark-many beside it was the same bytes), and
    // the cover's one column is checked on cover-dark-many's own shot.
    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerTwoColumns() {
        shoot("inner-dark-columns-spending", Fill.MANY)
        compose.onNodeWithTag("money-column-start", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("money-column-end", useUnmergedTree = true).assertExists()
    }

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerBills() {
        shoot("inner-dark-columns-bills", Fill.MANY, tab = MoneyTab.BILLS)
        // Walk-through A32: one pay month's bills (Streamly paid since payday on 5 Oct, the council tax due 1 Nov), not
        // "£153 of £295 this month" with the council tax counted twice, above Plan's whole month out.
        val line = "£11 of £153 already paid since payday"
        if (compose.onAllNodes(ScreenShots.plainText(line, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) {
            fail("the Bills card should say \"$line\"")
        }
        // Walk-through 2026-11-15 A17: the bills list at the top of the right column starts level with the card on the
        // left (it sat ~40 px higher).
        val cardY = compose.onNodeWithTag("money-bills-card", useUnmergedTree = true).fetchSemanticsNode().positionInRoot.y
        val listY = compose.onNodeWithTag("money-bills-list", useUnmergedTree = true).fetchSemanticsNode().positionInRoot.y
        val cardX = compose.onNodeWithTag("money-bills-card", useUnmergedTree = true).fetchSemanticsNode().positionInRoot.x
        val listX = compose.onNodeWithTag("money-bills-list", useUnmergedTree = true).fetchSemanticsNode().positionInRoot.x
        if (listX > cardX + 2f && kotlin.math.abs(cardY - listY) > 2f) fail("the bills list should start level with the Bills card (card y $cardY, list y $listY)")
    }

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerPlan() {
        shoot("inner-dark-columns-plan", Fill.MANY, tab = MoneyTab.PLAN)
        checkHasItsBigLine("inner-dark-columns-plan")
        MoneyShotMonth.assertCheck(shotCore, "inner-dark-columns-plan")
        // Walk-through 2026-11-15 A13: one OUT / MONTH on every Plan shot.
        val out = shotCore.moneyView.value.forecast?.outRounded
        if (out != MoneyShotMonth.FORECAST_OUT_PENCE) fail("OUT / MONTH is ${out}p, not the Money shots' ${MoneyShotMonth.FORECAST_OUT_PENCE}p")
        // Found and fixing week 10, A1 (g04 1, g06 1): Spending's "£645 · £190 over usual by the 21st" implies a usual by
        // the 21st (£455) that must fit inside the whole average month Plan shows as OUT / MONTH (it was £390).
        val centre = shotCore.moneyView.value.month?.spending?.centre ?: fail("no Spending ring on this month")
        val spent = Regex("£([0-9,]+)").find(centre.big)?.groupValues?.get(1)?.replace(",", "")?.toLong() ?: fail("the ring says no amount: ${centre.big}")
        val over = centre.sub?.let { Regex("^£([0-9,]+) over").find(it) }?.groupValues?.get(1)?.replace(",", "")?.toLong() ?: 0L
        if ((spent - over) * 100 > (out ?: 0L)) fail("the ring's usual by today (£${spent - over}, from ${centre.big} and \"${centre.sub}\") is more than OUT / MONTH (${out}p)")
    }

    /** Walk-through 2026-11-15, A3: with ideas, Obi's money check has its big line ("2 ideas"), never just "from 2 ideas". */
    private fun checkHasItsBigLine(name: String) {
        val c = shotCore.moneyView.value.check ?: return
        // Only when the card is laid out in this shot (a lazy column leaves what's below the screen out).
        if (c.ideas.isEmpty() || compose.onAllNodesWithTag("money-check-card", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) return
        if (compose.onAllNodesWithTag("money-check-total", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
            fail("$name: Obi's money check has ${c.ideas.size} ideas but no big line over \"${c.from}\"")
    }

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerAccounts() = shoot("inner-dark-columns-accounts", Fill.MANY, tab = MoneyTab.ACCOUNTS)

}
