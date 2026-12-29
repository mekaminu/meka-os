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
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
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
import os.meka.core.domain.EntityTypes
import os.meka.core.domain.MekaSchema
import os.meka.core.domain.MoneyAccountFields
import os.meka.core.domain.MoneyAccountList
import os.meka.core.domain.MoneyBank
import os.meka.core.domain.MoneyBankAccountFields
import os.meka.core.domain.MoneyBankSync
import os.meka.core.domain.MoneyBusiness
import os.meka.core.domain.MoneyMore
import os.meka.core.domain.MoneyRules
import os.meka.core.domain.MoneyShared
import os.meka.core.domain.MoneyWorth
import os.meka.core.domain.MoneyWorthOther
import os.meka.core.domain.MoneyTotal
import os.meka.core.domain.MoneyTab
import os.meka.core.domain.MoneyTabs
import os.meka.core.facade.MekaCore
import os.meka.core.sync.HlcClock
import os.meka.core.sync.InMemoryReplicaStore
import os.meka.core.sync.Replica
import os.meka.core.sync.fv

/**
 * Money review (Meka 2026-10-26 22:12, Accounts: "one clean list … tap → account sheet"): Accounts lists each account
 * once (a short name, its balance or Add balance), no Remove links, Side hustle switches, import chips or "Which
 * account?" field on the page; a row opens the account's sheet with its balance, It's a card, Side hustle account,
 * Import and Remove (which asks first). Shot on the cover screen in Dark. Invented data (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class MoneyAccountsScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London

    private companion object {
        const val SETTLE_MS = 3_000L
    }

    /** [cards] false starts with no card statements typed, for the shot of the empty total card. */
    private fun open(cards: Boolean = true, store: InMemoryReplicaStore = InMemoryReplicaStore()): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, ThemeChoice.DARK)
        val core = MekaCore(
            householdId = "hh", deviceId = "android", store = store, transport = null,
            secureRandom = Random(31), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
        )
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            core.openMoney()
            // Walk-through 2026-11-15 A13: the same month as Spending's shots, so 2026 SO FAR reads one way everywhere.
            MoneyShotMonth.fill(core, pension = false, cards = cards)
            core.tick()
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

    /** The data sheet's only gold thing is [lead]; at least [inInk] other things on it say they're not. */
    private fun assertDataSheetGold(name: String, lead: String, inInk: Int) {
        fun marked(gold: Boolean) = compose.onAllNodes(
            SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, gold).and(hasTestTag("money-more-sheet").or(hasAnyAncestor(hasTestTag("money-more-sheet")))),
            useUnmergedTree = true,
        ).fetchSemanticsNodes()
        assertEquals(listOf(lead), marked(true).map { it.config.getOrNull(SemanticsProperties.TestTag) ?: "unnamed" }, "$name: gold on the sheet")
        assertTrue(marked(false).size >= inInk, "$name: only ${marked(false).size} things beside $lead checked for gold, not $inInk")
    }

    /** Week 8, A15: everything on the screen that says it's gold is exactly [gold]; at least [inInk] things say they're not. */
    private fun assertGold(name: String, gold: List<String>, inInk: Int) {
        fun marked(on: Boolean) = compose.onAllNodes(SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, on), useUnmergedTree = true).fetchSemanticsNodes()
        assertEquals(gold, marked(true).map { it.config.getOrNull(SemanticsProperties.TestTag) ?: "unnamed" }, "$name: gold on Accounts")
        assertTrue(marked(false).size >= inInk, "$name: only ${marked(false).size} things on Accounts checked for gold, not $inInk")
    }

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
    fun accountsIsOneCleanListAndARowOpensItsSheet() {
        val core = open()
        pick(MoneyTab.ACCOUNTS)
        // Found and fixing week 5, A11: the list sits on Accounts' first screen, so the scroll moves nothing and the shot
        // would be byte for byte cover-dark-accounts-layout; it's kept only if the list ever needs scrolling to.
        val list = hasTestTag("money-accounts-card")
        val before = ScreenShots.topOf(compose, list)
        scrollTo("money-accounts-card")
        ScreenShots.shootIfScrolled(compose, "money", "cover-dark-accounts-list", list, before)
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-accounts-list")
        val v = core.moneyView.value
        val items = MoneyAccountList.items(v)
        // The Money shots' month: the current account, its two cards (walk-through 2026-11-15 A13, the Rewards card too) and
        // the savings account Plan's Holiday goal follows (Found and fixing week 5, A5).
        assertTrue(items.size == 2 + MoneyShotMonth.CARD_NAMES.size, "expected the current account, both cards and Savings, got ${items.map { it.name }}")
        assertTrue(items.any { it.name == MoneyShotMonth.SAVINGS_NAME }, "Savings, which Plan's Holiday goal follows, isn't in the list")
        items.forEach { assertTrue(showsText(it.name), "\"${it.name}\" isn't in the list") }
        // Found and fixing week 8, A3 (g2b 2): both cards owe what Plan's Clear my cards clears, never "Add balance".
        val cardRows = items.filter { it.sub.startsWith("Card") }
        assertEquals(MoneyShotMonth.CARD_NAMES.size, cardRows.size, "expected both cards, got ${items.map { it.name to it.sub }}")
        cardRows.forEach { assertTrue(!it.addBalance && it.owes, "${it.name} says ${it.amount}, not what Clear my cards says it owes") }
        assertEquals(setOf("−£4,200", "−£1,800"), cardRows.map { it.amount }.toSet(), "the cards don't owe Clear my cards' amounts")
        // Found and fixing week 8, A3 (g2b 3): Savings has the £800 balance Plan's Holiday goal follows, never "Add balance".
        val savingsRow = items.first { it.name == MoneyShotMonth.SAVINGS_NAME }
        assertTrue(!savingsRow.addBalance && savingsRow.amount == MoneyShotMonth.SAVINGS_BALANCE,
            "Savings says ${savingsRow.amount}, not the ${MoneyShotMonth.SAVINGS_BALANCE} its goal follows")
        // A13 (g1b 6): the current account says how far its statement reaches, the day Challenges counts to, not the
        // day it was imported (a second, later date beside it).
        assertTrue(showsText(MoneyAccountList.STATEMENT_TO + "Tue 20 Oct"), "the current account should say Statement to Tue 20 Oct")
        if (showsText("Imported ")) fail("an imported account still says the day it was imported")
        // Walk-through 2026-11-22, A22: a row's line breaks at a dot, never inside a part ("Card · Statement / to Tue 20 Oct").
        val subs = items.map { it.sub }
        ScreenShots.assertNoDotEndingALine(compose, "cover-dark-accounts-list", subs)
        ScreenShots.assertNoDotStartingALine(compose, "cover-dark-accounts-list", subs)
        items.forEach { assertTrue(shows("money-account-sub-${it.id}"), "\"${it.name}\" has no line laid at its dots") }
        // Nothing scattered on the page any more.
        if (showsText("Remove it?") || compose.onAllNodesWithText("Remove", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
            fail("a Remove link is still on the page")
        // (Exact text: the side hustle's intro line names the switch, which is fine.)
        if (compose.onAllNodesWithText(MoneyBusiness.SWITCH, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() ||
            showsText(MoneyBusiness.SWITCH + " ✓")) fail("a Side hustle account switch is still on the page")
        if (showsText(MoneyRules.ACCOUNT_HINT)) fail("the Which account? field sits open on the page")
        if (showsText(MoneyWorth.BALANCE_HINT)) fail("a balance field sits open on the page")
        // Week 8, A15: the letters, what the cards owe and every line are in ink or amber; nothing on the tab is gold.
        assertGold("cover-dark-accounts-list", emptyList(), inInk = items.size * 2)
        val current = v.accounts.first { it.name == "Current account" }
        tap("money-account-${current.id}")
        assertTrue(shows("money-account-sheet"), "the account's sheet didn't open")
        assertTrue(shows("money-account-card"), "no It's a card in the sheet")
        assertTrue(shows("money-account-import"), "no Import in the sheet")
        assertGold("cover-dark-account-sheet", listOf("money-account-sheet-done"), inInk = 2)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-account-sheet"))
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-account-sheet")
        // Walk-through 2026-11-22, A22: the sheet's line ended one on a dot ("20 Oct 2026 · / imported Wed 21 Oct").
        assertTrue(shows("money-account-line"), "no line under the account's name")
        val sheetLine = listOfNotNull(MoneyAccountList.sheet(core.moneyView.value, current.id)?.line)
        ScreenShots.assertNoDotEndingALine(compose, "cover-dark-account-sheet", sheetLine)
        ScreenShots.assertNoDotStartingALine(compose, "cover-dark-account-sheet", sheetLine)
        // Remove asks first, and Cancel keeps it.
        tap("money-account-remove")
        assertTrue(showsText("Remove Current account and its"), "Remove didn't ask first")
        assertGold("the remove question", listOf("money-account-sheet-done"), inInk = 3)
        assertTrue(core.moneyView.value.accounts.any { it.id == current.id }, "Remove removed before asking")
        tap("money-account-remove-yes")
        // The removal runs off the main thread: wait for it in bounded turns (ci run 43566421595 read it a turn early).
        repeat(40) {
            if (core.moneyView.value.accounts.none { it.id == current.id }) return@repeat
            runBlocking { core.tick() }
            Thread.sleep(25)
            settle()
        }
        settle()
        if (core.moneyView.value.accounts.any { it.id == current.id }) fail("Remove didn't remove the account")
        if (shows("money-account-sheet")) fail("the sheet stayed open on a removed account")
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun importExportAndDeleteLiveInTheMoreCardsSheet() {
        // Accounts' rest (mockup): Side hustle and tax, Shared costs, and Import, export and delete are one card of rows.
        val core = open()
        pick(MoneyTab.ACCOUNTS)
        scrollTo("money-more-card")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-accounts-more"))
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-accounts-more")
        assertTrue(showsText(MoneyMore.DATA), "no Import, export and delete row")
        if (showsText(MoneyRules.DELETE_ALL)) fail("Delete all money data still sits on the page")
        if (showsText(MoneyBusiness.HEAD)) fail("the side hustle's block still sits open on the page")
        tap("money-more-data")
        assertTrue(shows("money-more-sheet"), "Import, export and delete's sheet didn't open")
        assertTrue(showsText(MoneyRules.ACCOUNT_HINT), "the sheet has no account field")
        assertTrue(shows("money-export-all"), "the sheet has no Export")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-accounts-data-sheet"))
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-accounts-data-sheet")
        // Week 8, A15: one gold thing on the sheet, Done until the account is named, then Import.
        assertDataSheetGold("cover-dark-accounts-data-sheet", "money-more-sheet-done", inInk = 2)
        // Walk-through week 5 A14: no developer copy, and the account hint sits on one line in its field.
        for (w in listOf("server", "its key")) if (showsText(w)) fail("the import sheet still says \"$w\"")
        val hint = compose.onAllNodes(ScreenShots.plainText(MoneyRules.ACCOUNT_HINT, substring = true), useUnmergedTree = true)
            .fetchSemanticsNodes().first().boundsInRoot
        assertTrue(hint.height < 30f * compose.density.density, "the account hint wraps (${hint.height} px tall)")
        // Walk-through A26: the sheet stops short of the screen's top edge.
        val sheetTop = compose.onNodeWithTag("money-more-sheet").fetchSemanticsNode().boundsInRoot.top
        assertTrue(sheetTop >= 16f, "the money data sheet sits against the top edge (top $sheetTop)")
        // Named (after the hint's check, which needs the field empty): Import takes the gold.
        val field = compose.onNode(hasSetTextAction().and(hasAnyAncestor(hasTestTag("money-more-sheet"))), useUnmergedTree = true)
        field.performTextInput("Joint account")
        settle()
        // The keyboard's Done keeps the name (it used to clear it, so Import then asked for it again).
        field.performImeAction()
        settle()
        assertEquals("Joint account", field.fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text, "the keyboard's Done cleared the account's name")
        assertDataSheetGold("cover-dark-accounts-data-sheet-named", "money-import-file", inInk = 2)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-accounts-data-sheet-named"))
        // Delete all asks first, and Cancel keeps everything.
        tap("money-delete-all")
        assertTrue(showsText(MoneyRules.DELETE_ASK), "Delete all didn't ask first")
        assertDataSheetGold("the delete question", "money-import-file", inInk = 3)
        assertTrue(core.moneyView.value.accounts.isNotEmpty(), "Delete all deleted before asking")
        tap("money-more-sheet-done")
        if (shows("money-more-sheet")) fail("Done didn't close the sheet")
        assertTrue(core.moneyView.value.accounts.isNotEmpty(), "closing the sheet deleted the money data")
        // The side hustle's row opens its year in a sheet.
        tap("money-more-side_hustle")
        assertTrue(shows("money-more-sheet") && showsText(MoneyMore.SIDE_HUSTLE), "the side hustle's sheet didn't open")
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun theSideHustleAndSharedCostsSheetsKeepGoldToDone() {
        // Week 8, A15: the profit, who owes whom, the chosen share and Settled up are in ink; each sheet's one gold thing is Done.
        val core = open()
        val current = core.moneyView.value.accounts.first { it.name == "Current account" }
        runBlocking {
            check(!core.moneyBusinessAccount(current.id, true).refused)
            check(!core.moneySharedAdd("Groceries £42.50").refused)
            core.tick()
        }
        settle()
        assertTrue(core.moneyView.value.business?.profitLine != null, "no tax year for the side hustle")
        assertTrue(core.moneyView.value.shared?.balanceLit == true, "nobody owes anyone")
        pick(MoneyTab.ACCOUNTS)
        scrollTo("money-more-card")
        tap("money-more-side_hustle")
        assertTrue(shows("money-biz-chip-20"), "no shares to put aside")
        // The last share keeps its "%" on the cover: it's as wide as the first, not squeezed by the row's end.
        fun wide(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.width
        assertTrue(wide("money-biz-chip-40") >= wide("money-biz-chip-10") - 4f, "40% is cut: ${wide("money-biz-chip-40")} px wide, 10% ${wide("money-biz-chip-10")}")
        assertDataSheetGold("cover-dark-side-hustle-sheet", "money-more-sheet-done", inInk = 7)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-side-hustle-sheet"))
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-side-hustle-sheet")
        // Week 9 A12 (g04 14): one short foot line; the sentences are behind its ⓘ, which opens over the sheet.
        assertTrue(showsText(os.meka.core.domain.MoneyBusiness.FOOT), "no short foot on the side hustle sheet")
        assertFalse(showsText("Navilife never files or pays anything"), "the not-tax-advice sentences are still on the sheet")
        assertFalse(showsText(os.meka.core.domain.MoneyBusinessExport.INFO), "the export's paragraph is still on the sheet")
        tap("money-biz-info")
        assertTrue(shows("money-info-sheet") && showsText("Navilife never files or pays anything"), "the ⓘ didn't open the side hustle's help")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-side-hustle-info"))
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-side-hustle-info")
        tap("money-info-sheet-done")
        assertFalse(shows("money-info-sheet"), "Done didn't close the ⓘ")
        assertTrue(shows("money-more-sheet"), "closing the ⓘ closed the side hustle sheet")
        tap("money-more-sheet-done")
        tap("money-more-shared_costs")
        assertTrue(shows("money-shared-chip-50") && showsText(MoneyShared.SETTLE), "no split or Settled up on the shared costs")
        // Week 10 A11 (g05 5): each figure is said once: who owes whom's amount appears on one line only, no £0 line.
        val owed = Regex("£[0-9.,]+").find(core.moneyView.value.shared!!.balanceLine!!)!!.value
        // On the sheet only: the Accounts row under its scrim says the balance as its own line.
        val saying = compose.onAllNodes(ScreenShots.plainText(owed, substring = true) and hasAnyAncestor(hasTestTag("money-more-sheet")),
            useUnmergedTree = true).fetchSemanticsNodes().size
        assertEquals(1, saying, "the shared costs sheet says $owed on $saying lines")
        assertFalse(showsText("You paid £0"), "a £0 line for what he paid")
        assertDataSheetGold("cover-dark-shared-costs-sheet", "money-more-sheet-done", inInk = 6)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-shared-costs-sheet"))
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-shared-costs-sheet")
        // Week 9 A12 (g03 13): one short foot line; the sentences are behind its ⓘ, which opens over the sheet.
        assertTrue(showsText(MoneyShared.FOOT), "no short foot on the shared costs sheet")
        assertFalse(showsText(MoneyShared.INFO_SETTLE), "Settled up's sentence is still on the sheet")
        tap("money-shared-info")
        assertTrue(shows("money-info-sheet") && showsText(MoneyShared.INFO_SETTLE), "the ⓘ didn't open the shared costs' help")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-shared-costs-info"))
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-shared-costs-info")
        tap("money-info-sheet-done")
        assertFalse(shows("money-info-sheet"), "Done didn't close the ⓘ")
        assertTrue(shows("money-more-sheet"), "closing the ⓘ closed the shared costs sheet")
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun aBankToReconnectMakesOpenLunchFlowTheTabsOneGoldThing() {
        // Week 8, A15: the banks' line, each Reconnect line and the account's row are amber, Refresh is in ink.
        val store = InMemoryReplicaStore()
        var k = 0
        val server = Replica("hh", "server", HlcClock("server", { now }), store, MekaSchema) { "bank${k++}" }
        server.commitLocal(EntityTypes.MONEY_ACCOUNT, MoneyBank.accountId("101"), mapOf(
            MoneyAccountFields.NAME to "Oakbank Current".fv(), MoneyAccountFields.SOURCE to MoneyBank.SOURCE.fv(),
            // Week 9 A1: its bank stopped sharing nine days ago, as it really happens; the sync just now brought nothing.
            MoneyBankAccountFields.STATUS to MoneyBank.RECONNECT.fv(), MoneyAccountFields.IMPORTED_AT to (now - 9 * 86_400_000L).fv(),
        ))
        server.commitLocal(EntityTypes.CONTEXT_MODE, MoneyBank.SYNC_ID,
            MoneyBank.fields(MoneyBankSync(MoneyBank.RECONNECT, now, now, accounts = 1, txns = 0, reconnect = 1)))
        val core = open(store = store)
        pick(MoneyTab.ACCOUNTS)
        assertTrue(core.moneyView.value.bank?.lit == true, "the bank to reconnect didn't light the card")
        assertFalse(core.moneyView.value.bank!!.line.contains("updated"), "the banks' line said updated over a bank to reconnect")
        // The title row with a bank in: "Money" whole beside the time of the last sync (it broke as "Mone / y").
        assertTrue(shows("money-updated"), "no Updated pill with a bank connected")
        ScreenShots.assertNoBrokenWords(compose, "Accounts' title row with a bank")
        scrollTo("money-bank-card")
        assertTrue(shows("money-bank-open"), "no Open Lunch Flow while a bank waits")
        assertGold("cover-dark-accounts-reconnect", listOf("money-bank-open"), inInk = 3)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-accounts-reconnect"))
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-accounts-reconnect")
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun anAccountCanBeRenamedInItsSheet() {
        val core = open()
        pick(MoneyTab.ACCOUNTS)
        scrollTo("money-accounts-card")
        val current = core.moneyView.value.accounts.first { it.name == "Current account" }
        tap("money-account-${current.id}")
        assertTrue(shows("money-account-name"), "no Name field in the account's sheet")
        runBlocking { check(!core.renameMoneyAccount(current.id, "Joint bills").refused); core.tick() }
        settle()
        assertTrue(showsText("Joint bills"), "the new name doesn't show")
        assertTrue(MoneyAccountList.items(core.moneyView.value).any { it.name == "Joint bills" }, "the list didn't take the new name")
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun whatHeTypedIntoNetWorthLivesInASheet() {
        // Money review, layout rule (e): no field on the page; one "Outside these accounts" row opens a sheet. No card
        // statements typed, so the pension is all the total counts (A14's Change below).
        val core = open(cards = false)
        pick(MoneyTab.ACCOUNTS)
        scrollTo("money-worth-other")
        assertTrue(showsText(MoneyWorthOther.ADD), "no Add… on the empty row")
        if (showsText(MoneyWorth.HINT) || showsText(MoneyWorthOther.HINT)) fail("net worth's add field sits open on the page")
        runBlocking { check(!core.moneyWorthAdd("Pension £42,000").refused); core.tick() }
        settle()
        assertTrue(showsText("£42,000"), "the card doesn't show the typed total")
        // Walk-through A14: the pension is all the total counts, so its row says Change, not £42,000 a second time.
        assertTrue(showsText(MoneyWorthOther.CHANGE), "the row doesn't say Change")
        assertEquals(1, compose.onAllNodesWithText("£42,000", substring = true).fetchSemanticsNodes().size, "£42,000 shows twice")
        // Found and fixing week 5, A11: with the pension typed in, Accounts is the Money shots' own Accounts, byte for byte
        // cover-dark-accounts (MoneyScreensTest), which already shows the row with Change; so no second picture of it here,
        // the checks still run.
        ScreenShots.assertNoBrokenWords(compose, "worth-other-row")
        if (shows("money-worth-remove-n-pension")) fail("a typed thing's Remove sits on the page")
        // Found and fixing week 9, A1 (g04 5): the sheet's shot showed "Your 4 accounts aren't in it yet" behind it while
        // every other Accounts shot of this month owes £4,200 and £1,800 on the cards and has Savings' £800. The sheet is
        // shot over that same month, so Accounts reads the same behind it (cover-dark-accounts).
        runBlocking {
            MoneyShotMonth.typeCardStatements(core)
            MoneyShotMonth.typeSavingsBalance(core)
        }
        settle()
        if (showsText("aren't in it yet")) fail("the sheet's Accounts still counts no account")
        tap("money-worth-other")
        assertTrue(shows("money-other-sheet"), "the typed things' sheet didn't open")
        // Week 9, A1 (g04 6): the field's examples leave out the pension he typed.
        val hint = MoneyWorthOther.hint(MoneyWorthOther.rows(core.moneyView.value.worth))
        assertTrue(!hint.contains("Pension"), "the hint still offers the pension: $hint")
        assertTrue(showsText(hint), "the sheet has no add field")
        assertTrue(shows("money-worth-remove-n-pension"), "the sheet doesn't list the pension with Remove")
        // Week 9 A12 (g04 14): one short line under the field; "counted at today's figure" is behind Accounts' ⓘ.
        assertTrue(showsText(MoneyWorthOther.LINE), "the sheet's short line is missing")
        if (showsText("counted at today's figure")) fail("the sheet still says how it's counted")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-worth-other-sheet"))
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-worth-other-sheet")
        assertGold("cover-dark-worth-other-sheet", listOf("money-other-sheet-done"), inInk = 1)
        tap("money-worth-remove-n-pension")
        // Remove runs on the core and the money view is rebuilt off the main thread: give it a moment.
        fun gone() = core.moneyView.value.worth?.rows?.none { it.id == "n-pension" } == true
        repeat(40) { if (!gone()) { Thread.sleep(50); runBlocking { core.tick() }; settle() } }
        if (core.moneyView.value.worth?.rows?.any { it.id == "n-pension" } == true) fail("Remove didn't take the pension off")
        assertTrue(shows("money-other-sheet"), "the sheet closed on Remove")
        tap("money-other-sheet-done")
        if (shows("money-other-sheet")) fail("Done didn't close the sheet")
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun accountsOpensOnTheMockupsTotalCard() {
        // Money's mockup check, item 7: "Across N accounts" over the total and one breakdown line, no NET WORTH label or
        // "You have … · you owe …"; before anything counts, one short line says what to do.
        val core = open(cards = false)
        pick(MoneyTab.ACCOUNTS)
        assertTrue(shows("money-total"), "no total card on Accounts")
        assertTrue(showsText(MoneyTotal.EMPTY), "the empty total card doesn't say what to do")
        // Found and fixing week 4, A16: said once, not again as "Partial · … have no balance yet" under it.
        if (showsText("have no balance yet") || showsText("has no balance yet")) fail("the empty total card says it twice")
        if (showsText(MoneyWorth.EMPTY)) fail("the old set-up sentence still shows")
        val v0 = core.moneyView.value
        val current = v0.accounts.first { it.name == "Current account" }
        val savings = v0.accounts.first { it.name == MoneyShotMonth.SAVINGS_NAME }
        // Found and fixing week 5, A5 (g1a 2): the cards owe what Plan's Clear my cards clears (MoneyShotMonth's statements),
        // not a £300 of this shot's own beside Plan's £4,200 and £1,800.
        runBlocking {
            check(!core.moneyBalance(current.id, "£1,240").refused)
            check(!core.moneyBalance(savings.id, MoneyShotMonth.SAVINGS_BALANCE).refused)
            MoneyShotMonth.typeCardStatements(core)
        }
        settle()
        val c = MoneyTotal.card(core.moneyView.value.worth)!!
        assertTrue(c.head == "Across 4 accounts", "head was ${c.head}")
        assertTrue(c.total == "−£3,960", "total was ${c.total}")
        assertTrue(c.breakdown == "Cash £2,040 · owed on cards ${MoneyShotMonth.OWED_ON_CARDS}", "breakdown was ${c.breakdown}")
        assertTrue(showsText(c.head) && showsText(c.total!!) && showsText(c.breakdown!!), "the total card doesn't show its words")
        // Found and fixing week 5, A5 (g1a 6): "Up £1,989.02 since the end of Sep" left the cards' October spending out.
        // Savings' statement starts in October, so this month's line waits for its second month and no change shows;
        // the change itself is checked against a month's money on every account in MoneyWorthTest.
        val w = core.moneyView.value.worth!!
        assertEquals(null, w.changeLine, "a change since September shows before every account has a September")
        // Found and fixing week 6, A8 (g1a 1): the line names the account it waits for, beside the current account's
        // August-to-October statements, instead of "once a second month is in your statements".
        assertEquals(MoneyWorth.chartWaitLine(MoneyShotMonth.SAVINGS_NAME, 2026 * 12 + 9), w.chartLine)
        assertTrue(w.chartLine!!.contains("line shows here from November: ${MoneyShotMonth.SAVINGS_NAME}"), "chart line was ${w.chartLine}")
        if (showsText("since the end of")) fail("a change line shows")
        if (showsText(MoneyWorth.HEAD) || showsText("You have ")) fail("the NET WORTH label or the have/owe line still shows")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-accounts-total"))
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-accounts-total")
    }
}
