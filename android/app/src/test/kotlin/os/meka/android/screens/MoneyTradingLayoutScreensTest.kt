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
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import kotlin.random.Random
import kotlin.test.assertEquals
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
import os.meka.core.domain.ApprovalKind
import os.meka.core.domain.ApprovalRules
import os.meka.core.domain.EntityTypes
import os.meka.core.domain.MekaSchema
import os.meka.core.domain.MoneyRules
import os.meka.core.domain.TradingCoinStats
import os.meka.core.domain.TradingCurvePoint
import os.meka.core.domain.TradingEquity
import os.meka.core.domain.TradingPosition
import os.meka.core.domain.TradingWalletFields
import os.meka.core.domain.MoneyColumn
import os.meka.core.domain.MoneyColumns
import os.meka.core.domain.MoneyTradingLayout
import os.meka.core.domain.TradingTiles
import os.meka.core.domain.TradingTracker
import os.meka.core.domain.MoneyTab
import os.meka.core.domain.MoneyTabs
import os.meka.core.facade.MekaCore
import os.meka.core.sync.HlcClock
import os.meka.core.sync.InMemoryReplicaStore
import os.meka.core.sync.Replica
import os.meka.core.sync.fv

/**
 * Money's layout rules on Trading (Meka 2026-10-26 22:18; the approved mockup's Trading tab): the tracker as cards under
 * their labels (equity with a Read-only mark, YOUR ADDRESSES, ALERTS, EXPORT FOR TAX), its long source line off the page,
 * and the tab ending on one "Read-only · not trading advice" line whose ⓘ says where the figures come from. One invented
 * public address (never a key), not yet read. Shot on the cover screen and the open Fold in Dark.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class MoneyTradingLayoutScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London

    private companion object {
        const val SETTLE_MS = 3_000L
        const val CURRENT = "Date,Description,Amount\n" +
            "05/10/2026,SALARY OAKFIELD LTD,2500.00\n" +
            "09/10/2026,TESCO STORES 2041,-64.90\n"
        // Invented: 0x and 40 hex digits, a public address shape only.
        val ADDRESS = "0x" + "ab12".repeat(10)
        /** The ECB's rate the equity card's shots carry: £0.775 a dollar, in micros. */
        const val RATE_MICROS = 775_000L
        /**
         * Walk-through A32 (2026-11-14): Kestrel's request says its size in pounds at the rate the equity card uses, so
         * the two never disagree on one tab: ETH 0.8 at $3,420 is $2,736, about £2,120 at £0.775 (it said £2,140).
         * Kestrel writes the line itself; the shot's invented one is worked out here, to the nearest £10, as Kestrel does.
         */
        val KESTREL_POUNDS: String = run {
            val pence = 80L * 342_000L / 100L * RATE_MICROS / 1_000_000L // 0.8 × $3,420 in cents, then pence
            val tens = (pence + 500) / 1_000 * 10
            "About £" + tens.toString().reversed().chunked(3).joinToString(",").reversed()
        }
    }

    /**
     * What the server would have written: the address read (equity, a BTC long 5× about 17% from liquidation, funding
     * paid over the month) and one request from Kestrel waiting in the approvals inbox. All invented.
     */
    /** The seeded BTC long: down $100 from entry on 0.1, so $10.00 not yet taken; 5×, liquidation 17% below now. */
    private val SEED_BTC = TradingPosition("BTC", "0.1", "60000", "59900", "49800", -1_000, 5)

    /** The month's P&L the trades give: closed 4,200 − fees 300 − funding 3,820 − not yet taken 1,000 (cents). */
    private val MONTH_PNL = 4_200L - 300L - 3_820L - 1_000L
    /** A month of day ends before today, so 1M draws the month. */
    private val MONTH_DAYS = 30
    /**
     * Walk-through 2026-12-13 A8 (g2b 9): each day's wobble round the month's drift, in cents. Invented and uneven, as a
     * real account's days are; it was a regular four-day sawtooth (0, +9, +4, −6 over and over).
     */
    private val WOBBLE = listOf(0L, 700L, 1_100L, -300L, 250L, -900L, -400L, 600L, 1_500L, 900L, -1_200L, -200L, 350L, 50L,
        -650L, 1_000L, 1_800L, 400L, -100L, -1_400L, -500L, 300L, 1_200L, 650L, -250L, 150L, 900L, -700L, 0L, 450L)

    private fun seedKestrelAndRisk(store: InMemoryReplicaStore, equityCard: Boolean = false) {
        var k = 0
        val server = Replica("hh", "server", HlcClock("server", { now }), store, MekaSchema) { "seed${k++}" }
        val id = TradingTracker.walletId(ADDRESS)
        server.commitLocal(EntityTypes.TRADING_WALLET, id, mapOf(
            TradingWalletFields.ADDRESS to ADDRESS.fv(), TradingWalletFields.LABEL to "Main".fv(),
            TradingWalletFields.STATE to TradingTracker.OK.fv(), TradingWalletFields.READ_AT to now.fv(),
            TradingWalletFields.EQUITY to 650_000L.fv(), TradingWalletFields.UNREALISED to (-1_000L).fv(),
            TradingWalletFields.POSITIONS to TradingTracker.encode(listOf(SEED_BTC)).fv(),
            TradingWalletFields.TRADES to TradingTracker.encodeTrades(listOf(TradingCoinStats("BTC", 3, 2, 1, 4_200, 300, -3_820, 6_000, -1_800, 4_000, -1_800))).fv(),
            TradingWalletFields.TRADES_AT to now.fv(),
        ) + if (!equityCard) emptyMap() else mapOf(
            // The equity card as the mockup: the month's P&L, a month's day ends and the ECB's rate (all invented).
            // Walk-through 2026-11-15 A2: the month comes from the month's trades (closed +$42.00, fees −$3.00, funding
            // −$38.20, the open long's −$10.00 not yet taken: −$9.20), and its line runs the whole month to today.
            TradingWalletFields.PNL_DAY to 1_200L.fv(), TradingWalletFields.PNL_WEEK to (-2_400L).fv(),
            TradingWalletFields.PNL_MONTH to MONTH_PNL.fv(), TradingWalletFields.PNL_ALL to 120_000L.fv(),
            TradingWalletFields.CURVE to TradingTracker.encodeCurve((MONTH_DAYS downTo 1).map { d ->
                val i = MONTH_DAYS - d
                val pnl = MONTH_PNL * i / MONTH_DAYS + WOBBLE[i]
                TradingCurvePoint(now.floorDiv(86_400_000L) - d, 650_000L - MONTH_PNL + pnl, pnl)
            }).fv(),
            TradingWalletFields.CURVE_NOW to MONTH_PNL.fv(), TradingWalletFields.GBP_PER_USD to RATE_MICROS.fv(),
            TradingWalletFields.FX_DAY to now.floorDiv(86_400_000L).fv(),
        ))
        ApprovalRules.requestFields(ApprovalKind.TRADE, "Kestrel", "Go long ETH 0.8 at 3,420", listOf(KESTREL_POUNDS, "Stop 3,330"),
            now - 5 * 60_000L, now + 40 * 60_000L)!!.let { server.commitLocal(EntityTypes.APPROVAL, ApprovalRules.entityId("Kestrel", "r1"), it) }
    }

    /**
     * Walk-through 2026-12-13 A8 (g2b 9): an address read with a month of trades has its month's day ends read with
     * them (the server reads both at once), so every seeded shot carries the equity card's line; the risk shots said
     * "The line draws once two days have been read" over a month of trade figures.
     */
    private fun open(seed: Boolean = false, equityCard: Boolean = seed): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, ThemeChoice.DARK)
        val store = InMemoryReplicaStore()
        if (seed) seedKestrelAndRisk(store, equityCard)
        val core = MekaCore(
            householdId = "hh", deviceId = "android", store = store, transport = null,
            secureRandom = Random(43), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
        )
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            core.openMoney()
            check(!core.importMoneyStatement("Current account", CURRENT).refused)
            if (!seed) check(!core.tradingWalletAdd("Main $ADDRESS").refused)
            core.tick()
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    MoneyPane(core, onClose = {}, onNeedsYou = { reviewed++ })
                }
            }
        }
        settle()
        return core
    }

    private var reviewed = 0

    private fun settle() {
        repeat((SETTLE_MS / 100).toInt()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(100)
    }

    /**
     * Found and fixing, week 8, A15 (g2a 8, g2b 7): whatever part of Trading is on screen, the only gold thing is [lead]
     * (Kestrel's Review while a trade waits, the add row before the first address), or nothing when it is null. [checked]
     * other things on screen must have said they're in ink, so an unmarked gold line can't pass unseen.
     */
    private fun assertGold(name: String, lead: String?, checked: Int) {
        fun marked(gold: Boolean) = compose.onAllNodes(SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, gold), useUnmergedTree = true).fetchSemanticsNodes()
        val gold = marked(true).map { it.config.getOrNull(SemanticsProperties.TestTag) ?: it.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: "unnamed" }
        assertEquals(listOfNotNull(lead), gold, "$name: what is gold")
        val ink = marked(false).size
        assertTrue(ink >= checked, "$name: only $ink things checked for gold, not $checked")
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

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun tradingInCardsWithOneFootLine() {
        val core = open()
        pick(MoneyTab.TRADING)
        val t = core.moneyView.value.trading ?: fail("Trading has no view with an address in")
        assertTrue(shows("money-trading-card"), "equity should sit in one card")
        // The walk-through's A4: before figures, one line saying it's reading, said once; no Read-only mark (the foot
        // says it) and no Dollars · Pounds row with nothing to show in either.
        assertTrue(shows("money-trading-note"), "before the first read the equity card says it's reading")
        assertEquals(1, compose.onAllNodesWithText("Reading it from Hyperliquid", substring = true, ignoreCase = true, useUnmergedTree = true)
            .fetchSemanticsNodes().size, "reading from Hyperliquid should be said once")
        // Walk-through 2026-11-08, A14 ("minute or / two"): on the cover screen the reading line never ends on a lone word.
        val note = compose.onNodeWithTag("money-trading-note", useUnmergedTree = true).fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsProperties.Text].joinToString("") { it.text }
        ScreenShots.assertNoLoneWords(compose, "trading-cover-reading", listOf(note))
        ScreenShots.assertNoDotStartingALine(compose, "trading-cover-reading", listOf(note))
        if (shows("money-trading-readonly")) fail("the Read-only mark sits on a card with no figures")
        if (showsText("Dollars")) fail("the Dollars · Pounds row still shows before any figures")
        if (showsText(TradingTracker.FOOT)) fail("the tracker's long source line still sits on the page")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-trading-layout"))
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-trading-layout")
        scrollTo("money-addresses-card")
        assertTrue(showsText(MoneyTradingLayout.ADDRESSES_HEAD), "the addresses sit under their own label")
        assertTrue(showsText(t.wallets.first().name), "the address's name shows in its card")

        scrollTo("money-foot-info")
        assertTrue(showsText(MoneyTradingLayout.FOOT_SHORT), "Trading should end on one foot line")
        if (showsText(MoneyRules.FOOT)) fail("Money's long read-only line sits on Trading")
        ScreenShots.assertSquareTarget(compose, "MoneyTradingLayoutScreensTest", "money-foot-info")
        tap("money-foot-info")
        assertTrue(showsText(TradingTracker.FOOT.substringBefore(" · ")), "the foot's ⓘ says where the figures come from")
    }

    /**
     * Found and fixing, week 8, A15: with no trade waiting nothing on Trading is gold, and the tax export's card says one
     * line, the rest behind the foot's ⓘ.
     */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun theLowerCardsKeepToInk() {
        open()
        pick(MoneyTab.TRADING)
        assertGold("cover-dark-trading-layout", lead = null, checked = 1)
        // When the whole tab already fits, cover-dark-trading-layout is this shot too (no byte-for-byte copy).
        val fits = ScreenShots.wholeOnScreen(compose, "money-foot-info")
        scrollTo("money-foot-info")
        assertTrue(showsText(os.meka.core.domain.TradingExportRules.LINE), "the export card says its one line")
        if (showsText("HMRC")) fail("the export's long sentence still sits on the card")
        assertGold("cover-dark-trading-lower", lead = null, checked = 3)
        if (!fits) compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-trading-lower"))
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-trading-lower")
        tap("money-foot-info")
        assertTrue(showsText("HMRC's monthly rates"), "the foot's ⓘ says what the export holds")
    }

    /** Layout rule (e) on Trading: no field on the page; "Add an address ›" opens a sheet with it, and adding works there. */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun theAddressFieldSitsInASheet() {
        val core = open()
        pick(MoneyTab.TRADING)
        scrollTo("money-addresses-card")
        val field = hasContentDescription(MoneyTradingLayout.ADD_HINT) and hasSetTextAction()
        if (compose.onAllNodes(field, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) fail("the address field still sits open on the page")
        assertTrue(showsText(MoneyTradingLayout.ADD_TITLE), "YOUR ADDRESSES should end on one Add an address row")
        tap("money-address-add")
        assertTrue(shows("money-address-sheet"), "Add an address should open its sheet")
        assertTrue(showsText(MoneyTradingLayout.ADD_SHEET_LINE.substringBefore(".")), "the sheet should say it's the public address only")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-trading-add-address"))
        compose.onAllNodes(field, useUnmergedTree = true)[0].performTextInput("Spare 0x" + "cd34".repeat(10))
        settle()
        compose.onAllNodes(field, useUnmergedTree = true)[0].performImeAction()
        repeat(40) { if (core.moneyView.value.trading?.wallets?.size != 2) { Thread.sleep(50); runBlocking { core.tick() }; settle() } }
        assertEquals(2, core.moneyView.value.trading?.wallets?.size, "the second address should be followed")
        // Flaked once on CI (run 43719093575): the wallet was followed a frame before the sheet's line was drawn.
        repeat(80) { if (!showsText("Added Spare")) { Thread.sleep(25); settle() } }
        assertTrue(showsText("Added Spare"), "the sheet should say the address was added")
    }

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun tradingInCardsOnTheOpenFold() {
        // Walk-through 2026-11-08 A23: the open Fold's layout shot was only the reading line. It now has figures read
        // and shows the page's lower cards (the addresses and the foot line); its top is inner-dark-trading-risk's.
        val core = open(seed = true)
        pick(MoneyTab.TRADING)
        assertTrue(shows("money-trading-card"))
        if (shows("money-trading-note")) fail("the open Fold's layout shot still shows only the reading line")
        // Walk-through 2026-11-15 A17: the addresses, alerts and export go under the shorter column, so the left half
        // doesn't sit empty beside them; each card sits in the column the core's split names.
        val flow = MoneyColumns.tradingFlow(core.moneyView.value.trading!!, core.tradingKestrel.value != null)
        assertTrue(flow.values.any { it == MoneyColumn.START }, "some of Trading's lower parts should fill the left: $flow")
        val leftX = compose.onNodeWithTag("money-column-start", useUnmergedTree = true).fetchSemanticsNode().positionInRoot.x
        val rightX = compose.onNodeWithTag("money-column-end", useUnmergedTree = true).fetchSemanticsNode().positionInRoot.x
        val cards = mapOf("trading-addresses" to "money-addresses-card", "trading-alerts" to "money-trading-alerts-card",
            "trading-export" to "money-trading-export-card", "trading-trades" to "money-trades-card", "trading-review" to "money-trading-review-card")
        flow.forEach { (key, col) ->
            val tag = cards.getValue(key)
            val x = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().positionInRoot.x
            val want = if (col == MoneyColumn.START) leftX else rightX
            assertTrue(kotlin.math.abs(x - want) < 2f, "$key should sit in the ${col.name.lowercase()} column (x $x, column at $want)")
        }
        scrollTo("money-foot-info")
        assertTrue(showsText(MoneyTradingLayout.ADDRESSES_HEAD), "the addresses card should be in the layout shot")
        // Walk-through week 5, A15: with figures read the card wears Read-only, so the foot doesn't say it again.
        val foot = MoneyTradingLayout.foot(core.moneyView.value.trading!!)
        assertEquals(MoneyTradingLayout.FOOT_MARKED, foot)
        assertTrue(showsText(foot), "Trading's foot line should be in the layout shot")
        if (showsText(MoneyTradingLayout.FOOT_SHORT)) fail("Read-only is said by the equity card's mark and again at the foot")
        val shot = java.io.File(ScreenShots.path("money", "inner-dark-trading-layout"))
        compose.onNodeWithTag("screen").captureRoboImage(shot.path)
        val top = java.io.File(ScreenShots.path("money", "inner-dark-trading-risk"))
        if (top.exists() && top.readBytes().contentEquals(shot.readBytes())) fail("the layout shot is byte for byte inner-dark-trading-risk")
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun obisRiskLineAndKestrelsCard() {
        val core = open(seed = true)
        pick(MoneyTab.TRADING)
        val risk = core.moneyView.value.trading?.risk ?: fail("Trading has no risk line with a position read")
        assertTrue(risk.line.contains("Your BTC long is 5×: a 17% drop reaches its liquidation price."), risk.line)
        assertTrue(risk.line.contains("Funding has cost $38.20"), risk.line)
        assertTrue(shows("money-trading-risk-card"), "Obi's risk line sits in its own card")
        // Walk-through A2 (2026-11-08): the shot's position adds up — its entry-to-now move is what's not yet taken.
        assertEquals(SEED_BTC.unrealisedCents, SEED_BTC.priceMoveCents, "entry ${SEED_BTC.entry}, now ${SEED_BTC.mark}")
        // Walk-through 2026-12-13 A8 (g2b 9): a month of trades read comes with its month's line, so the card never
        // says the line is still to come over a month of figures.
        val eq = core.moneyView.value.trading?.equity ?: fail("no equity card once the address is read")
        assertTrue(TradingEquity.range(eq, TradingEquity.DEFAULT).points.size >= 28, "1M should draw the month the trades cover")
        if (showsText(TradingEquity.NO_LINE)) fail("the card says its line is still to come over a month of trades")
        // The top of the page is cover-dark-trading-equity's: when Obi's risk card is already whole there, that shot is
        // this one too (no byte-for-byte copy); otherwise scroll to it for its own.
        if (!ScreenShots.wholeOnScreen(compose, "money-trading-risk-card")) {
            scrollTo("money-trading-risk-card")
            compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-trading-risk"))
        }
        scrollTo("money-kestrel-card")
        assertTrue(showsText("1 trade waiting for your OK"), "Kestrel's card says what's waiting")
        assertTrue(showsText("Go long ETH 0.8 at 3,420"), "the waiting request's title shows")
        assertEquals("About £2,120", KESTREL_POUNDS, "Kestrel's pounds are its dollars at the equity card's rate")
        assertTrue(showsText(KESTREL_POUNDS), "Kestrel's card says the request's size in pounds")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-trading-kestrel"))
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-trading-kestrel")
        assertGold("cover-dark-trading-kestrel", lead = "money-kestrel-review", checked = 2)
        // Review takes him to Needs you; nothing on Trading approves.
        if (showsText(ApprovalRules.APPROVE)) fail("Trading must not offer Approve")
        tap("money-kestrel-review")
        assertTrue(reviewed == 1, "Review should open Needs you")
    }

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun obisRiskLineAndKestrelsCardOnTheOpenFold() {
        open(seed = true)
        pick(MoneyTab.TRADING)
        assertTrue(shows("money-trading-risk-card"))
        if (showsText(TradingEquity.NO_LINE)) fail("the card says its line is still to come over a month of trades")
        // With the card read, the open Fold's first screen is inner-dark-trading-equity's: when the risk card is
        // already whole there, that shot is this one too (no byte-for-byte copy); otherwise scroll to it.
        if (!ScreenShots.wholeOnScreen(compose, "money-trading-risk-card")) {
            scrollTo("money-trading-risk-card")
            compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "inner-dark-trading-risk"))
        }
    }

    /**
     * README item 5: once read, Trading leads with the equity card as the mockup — its label inside (no TRADING ·
     * HYPERLIQUID above), the value with "≈ £" beside it, the month's change, its line, 1D · 1W · 1M — and the separate
     * P&L card and the Dollars · Pounds row are gone. A range chip changes the line; a tap on "≈ £" shows pounds.
     */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun theEquityCardLeadsAsTheMockup() {
        val core = open(seed = true, equityCard = true)
        pick(MoneyTab.TRADING)
        val c = core.moneyView.value.trading?.equity ?: fail("no equity card once the address is read")
        assertTrue(showsText(c.label), "the card carries its own label")
        if (showsText(TradingTracker.HEAD)) fail("TRADING · HYPERLIQUID still sits above the card")
        assertTrue(shows("money-trading-other"), "the other currency sits beside the value")
        val month = TradingEquity.range(c, TradingEquity.MONTH).change!!
        assertTrue(showsText(month), "the month's change shows first: $month")
        // Walk-through 2026-11-15 A2: the month is what its trades and the open long add up to, and 1M draws the month.
        assertTrue(month.startsWith("−$9.20"), "the month should come from its trades: $month")
        val t = core.moneyView.value.trading?.tiles ?: fail("no tiles once trades are read")
        assertEquals(listOf("+$42.00", "−$38.20", "−$3.00"), t.tiles.take(3).map { it.value })
        assertTrue(TradingEquity.range(c, TradingEquity.MONTH).points.size >= 28, "1M should draw a month of day ends")
        if (shows("money-curve-card")) fail("the P&L line still has a card of its own")
        if (showsText("Dollars")) fail("the Dollars · Pounds row still sits on the card")
        // Walk-through A19: under the line, how to read it, not Now's figure and the account again.
        assertTrue(showsText(TradingEquity.TAP_A_DAY), "the line should say to tap a day until one is tapped")
        if (showsText("Now · ")) fail("the line's readout repeats the headline before a day is tapped")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-trading-equity"))
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-trading-equity")
        // Close, the line and its three chips at least; Kestrel's Review may be further down.
        assertGold("cover-dark-trading-equity", lead = "money-kestrel-review".takeIf { shows(it) }, checked = 5)
        // Walk-through 2026-11-15 A20: each range chip takes the tap on its whole 48 dp, not only its ~24 dp pill.
        TradingEquity.chips(c, TradingEquity.MONTH).forEach { ch ->
            ScreenShots.assertTallTarget(compose, "cover-dark-trading-equity", hasContentDescription(ch.spoken))
        }
        compose.onNodeWithContentDescription(TradingEquity.chips(c, TradingEquity.MONTH)[1].spoken, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.OnClick)
        settle()
        assertTrue(showsText(TradingEquity.range(c, TradingEquity.WEEK).change!!), "1W shows the week's change")
        tap("money-trading-other")
        repeat(40) { if (core.moneyView.value.trading?.equity?.total?.startsWith("£") != true) { Thread.sleep(50); runBlocking { core.tick() }; settle() } }
        assertTrue(core.moneyView.value.trading?.equity?.total?.startsWith("£") == true, "a tap on ≈ £ shows Trading in pounds")
        // Walk-through 2026-11-22, A22: the reading line and each address's line break at a dot, never ending a line on it.
        val read = core.moneyView.value.trading!!
        listOfNotNull(read.equity?.foot).let { f ->
            if (f.isNotEmpty()) assertTrue(shows("money-trading-foot"), "the reading line isn't laid at its dots")
            ScreenShots.assertNoDotEndingALine(compose, "cover-dark-trading-equity", f)
        }
        scrollTo("money-addresses-card")
        val lines = read.wallets.map { it.line }
        read.wallets.forEach { w -> assertTrue(shows("money-address-line-${w.id}"), "${w.name}'s line isn't laid at its dots") }
        ScreenShots.assertNoDotEndingALine(compose, "cover-dark-trading-addresses", lines)
        ScreenShots.assertNoDotStartingALine(compose, "cover-dark-trading-addresses", lines)
    }

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun theEquityCardOnTheOpenFold() {
        open(seed = true, equityCard = true)
        pick(MoneyTab.TRADING)
        assertTrue(shows("money-trading-other"))
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "inner-dark-trading-equity"))
        assertGold("inner-dark-trading-equity", lead = "money-kestrel-review", checked = 5)
    }

    /**
     * README item 5 (rest): the month as four tiles under the equity card (closed profit, funding paid, fees, winning
     * trades), YOUR TRADES no longer repeating them, and ALERTS as one row whose sheet holds the choices.
     */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun theMonthsTilesAndTheAlertsRow() {
        val core = open(seed = true, equityCard = true)
        pick(MoneyTab.TRADING)
        val t = core.moneyView.value.trading ?: fail("no trading view")
        val tiles = t.tiles ?: fail("no tiles once trades are read")
        assertEquals(listOf("+$42.00", "−$38.20", "−$3.00", "2 of 3"), tiles.tiles.map { it.value })
        // Walk-through A20: tiles already whole under the equity card are in cover-dark-trading-equity; no copy of it.
        val tilesInEquity = ScreenShots.wholeOnScreen(compose, "money-trading-tiles")
        scrollTo("money-trading-tiles")
        assertTrue(showsText(TradingTiles.HEAD), "the tiles sit under their label")
        tiles.tiles.forEach { assertTrue(showsText(it.label), "the ${it.label} tile shows") }
        if (!tilesInEquity) compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-trading-tiles"))
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-trading-tiles")
        scrollTo("money-trades-card")
        if (showsText(t.trades?.summary ?: fail("no trades summary"))) fail("YOUR TRADES still repeats the trades closed and won")
        // Walk-through week 5, A15 on Trading: BTC is the only coin, so its one line names it ("BTC after fees and
        // funding +…") instead of "After fees and funding" sitting over a BTC row with the same figure.
        val shown = TradingTiles.trades(t) ?: fail("no trades card")
        assertTrue(shown.coins.isEmpty(), "one coin's row repeats the line above it")
        assertTrue(showsText("BTC after fees and funding"), "the one line names the coin")
        if (showsText(MoneyTradingLayout.FOOT_SHORT)) fail("Read-only is said by the equity card's mark and again at the foot")
        scrollTo("money-trading-alerts-card")
        val row = TradingTiles.alertsRow(t.alerts ?: fail("no alerts"))
        assertTrue(showsText(row.title), "ALERTS is one row: ${row.title}")
        // Walk-through A28: the row's line never ends on "5× ·".
        ScreenShots.assertNoDotEndingALine(compose, "cover-dark-trading-alerts-row", listOf(row.line))
        if (showsText(t.alerts!!.dropLabel)) fail("the alert choices still sit open on the page")
        tap("money-alerts-row")
        assertTrue(shows("money-alerts-sheet"), "the alerts row opens its sheet")
        assertTrue(showsText(t.alerts!!.dropLabel), "the sheet holds the choices")
        // Walk-through week 5, A15 on Trading: the sheet's line no longer spells out the four choices its chips show.
        assertTrue(showsText(TradingTiles.ALERTS_SHEET_LINE), "the sheet says when the alerts come, once")
        if (showsText(t.alerts!!.line)) fail("the sheet's paragraph still spells out every choice the chips show")
        ScreenShots.assertNoDotEndingALine(compose, "cover-dark-trading-alerts-sheet", listOf(TradingTiles.ALERTS_SHEET_LINE))
        // Week 8, A15: the sheet's chosen chips are ringed in ink, so its Done is its one gold.
        t.alerts!!.liqChips.forEach { c ->
            val chip = compose.onNodeWithTag("trading-alert-${c.kind}-${c.key}", useUnmergedTree = true).fetchSemanticsNode()
            assertEquals(false, chip.config.getOrNull(os.meka.android.ask.LitGoldKey), "the ${c.label} chip is gold")
        }
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-trading-alerts-sheet"))
        compose.onNodeWithContentDescription(t.alerts!!.liqChips.first { !it.on }.spoken, useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.OnClick)
        settle()
        repeat(40) { if (core.moneyView.value.trading?.alerts == t.alerts) { Thread.sleep(50); runBlocking { core.tick() }; settle() } }
        assertTrue(core.moneyView.value.trading?.alerts != t.alerts, "a choice in the sheet changes the alert")
    }

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun theMonthsTilesOnTheOpenFold() {
        open(seed = true, equityCard = true)
        pick(MoneyTab.TRADING)
        assertTrue(shows("money-trading-tiles"))
        // Walk-through A20: the open Fold opens on the same screen as theEquityCardOnTheOpenFold, so
        // inner-dark-trading-equity is the tiles' shot too (a second one here was the same bytes); this test only checks.
    }
}
