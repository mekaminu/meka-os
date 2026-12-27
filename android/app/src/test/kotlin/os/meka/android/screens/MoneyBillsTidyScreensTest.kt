package os.meka.android.screens

import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import os.meka.android.lists.FieldSavedInk
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasAnyAncestor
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
import os.meka.core.domain.MoneyCards
import os.meka.core.domain.MoneyPayday
import os.meka.core.domain.MoneyTab
import os.meka.core.domain.MoneyBills
import os.meka.core.domain.MoneyTabs
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore

/**
 * Money review (Meka 2026-10-26 22:12, Bills: "remove the inline forms"): on Bills a card is one row ("Add its due day"; was "Due ? · tap to
 * add") that opens its sheet with the fields, Until payday is one row that opens its sheet with the balance field, no
 * field sits open on the page and the regular payments don't repeat the bills; the accounts that could be a card are on
 * Accounts. Shot on the cover screen in Dark. Invented data (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class MoneyBillsTidyScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London

    private companion object {
        const val SETTLE_MS = 3_000L
        // Walk-through 2026-11-08 A23: three months of the council tax and the streaming bill, so Bills finds them and
        // the tidy shot shows a bill to come, not "£0 · no bills found yet".
        const val CURRENT = "Date,Description,Amount\n" +
            "01/08/2026,OAKFIELD COUNCIL TAX,-142.00\n" +
            "05/08/2026,SALARY OAKFIELD LTD,2500.00\n" +
            "15/08/2026,STREAMLY.COM,-10.99\n" +
            "01/09/2026,OAKFIELD COUNCIL TAX,-142.00\n" +
            "05/09/2026,SALARY OAKFIELD LTD,2500.00\n" +
            "15/09/2026,STREAMLY.COM,-10.99\n" +
            "01/10/2026,OAKFIELD COUNCIL TAX,-142.00\n" +
            "05/10/2026,SALARY OAKFIELD LTD,2500.00\n" +
            "09/10/2026,TESCO STORES 2041,-64.90\n" +
            "15/10/2026,STREAMLY.COM,-10.99\n"
        const val CARD = "Date,Description,Amount\n" +
            "06/10/2026,AMAZON MARKETPLACE,-32.49\n" +
            "13/10/2026,DELIVEROO,-21.80\n"
    }

    private fun open(typed: Boolean = true): MekaCore {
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
            check(!core.importMoneyStatement("Current account", CURRENT).refused)
            check(!core.importMoneyStatement("Platinum Card", CARD).refused)
            core.tick()
            val card = core.moneyView.value.accounts.firstOrNull { it.name == "Platinum Card" } ?: error("no card account")
            check(!core.moneyCardKind(card.id, card = true, charge = false).refused)
            // Walk-through 2026-11-15 A13: the Rewards Card Plan's Clear my cards lists is on Bills' CARDS too.
            MoneyShotMonth.addRewards(core)
            core.tick()
            // Week 10 A1 (g04 5): the card sheet shows what Plan's and Accounts' shots typed off the statements (APR,
            // statement, due day), not an empty APR beside Plan's 24.9%.
            if (typed) MoneyShotMonth.typeCardStatements(core)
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

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun billsHasNoOpenFormsAndEachRowOpensItsSheet() {
        val core = open()
        pick(MoneyTab.BILLS)
        val v = core.moneyView.value
        val cv = v.cards ?: fail("no cards view with a card marked")
        if (cv.rows.isEmpty()) fail("the card isn't on Bills")
        // Walk-through 2026-11-08 A23: the tidy shot shows Bills with a bill in it, not its empty card.
        val bills = v.bills ?: fail("Bills has no card with three months of statements in")
        if (bills.rows.none { !it.paid }) fail("Bills found no bill to come: ${bills.count}")
        if (showsText(MoneyBills.NONE_FOUND)) fail("Bills says \"${MoneyBills.NONE_FOUND}\" with the council tax on three statements")
        // Walk-through 2026-12-20 A1 (g03 4, g04 13): a card's figure on Bills is Accounts' figure, sign and all.
        val accounts = os.meka.core.domain.MoneyAccountList.items(v).associateBy { it.id }
        for (b in os.meka.core.domain.MoneyCards.briefs(cv)) {
            val a = accounts[b.id] ?: continue
            if (a.addBalance) { if (b.amount != null) fail("${b.name} shows ${b.amount} on Bills but Add balance on Accounts") }
            else if (b.amount != a.amount || b.owes != a.owes) fail("${b.name} is ${b.amount} on Bills but ${a.amount} on Accounts")
        }
        scrollTo("money-cards-card")
        // Week 10 A1: with the same cards typed, this state is cover-dark-bills' byte for byte (MoneyScreensTest), so it
        // is checked here but shot there only.
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-bills-tidy")
        ScreenShots.assertBillsGold(compose, "cover-dark-bills-tidy", inInk = 2)
        // Week 10 A1 (g04 5): the due days typed off the statements show, as on Accounts; no row asks for one.
        if (showsText(MoneyCards.ADD_DETAILS)) fail("a card's row says \"${MoneyCards.ADD_DETAILS}\" with its due day typed")
        if (cv.rows.any { it.dueLine == MoneyCards.NO_DUE }) fail("a card has no due day: ${cv.rows.map { it.dueLine }}")
        // No form on the page: the card's fields and the balance field wait in their sheets.
        if (showsText(MoneyPayday.BALANCE_HINT)) fail("the balance field sits open on Bills")
        if (showsText("Statement balance, e.g.")) fail("a card's fields sit open on Bills")
        if (showsText("Edit details") || showsText("Done editing")) fail("the old Edit details toggle is still there")
        // The regular payments are the bills' list, and the accounts that could be a card moved to Accounts.
        if (showsText("REGULAR PAYMENTS")) fail("the regular payments repeat the bills")
        if (showsText(MoneyCards.OFFER_MORE) || showsText(MoneyCards.MARK)) fail("Bills still offers accounts as cards")
        tap("money-card-${cv.rows.first().id}")
        assertTrue(shows("money-card-sheet"), "the card's sheet didn't open")
        // Week 10 A1 (g04 5): the typed statement, due day and APR show as set; the untyped minimum keeps its hint.
        assertTrue(showsText("Minimum payment, e.g."), "the card's sheet has no fields")
        for (set in listOf("Statement balance", "Due on the", "24.9%")) assertTrue(showsText(set), "the card's sheet doesn't show its typed $set")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-card-sheet"))
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-card-sheet")
        ScreenShots.assertBillsSheetGold(compose, "cover-dark-card-sheet", "money-card-sheet", inInk = 2)
        // Walk-through 2026-12-13 A7: the heading sits above the form and Done whole at the sheet's foot, on screen,
        // with only the form between them scrolling; no placeholder takes a second line.
        run {
            val screen = compose.onNodeWithTag("screen").fetchSemanticsNode().boundsInRoot
            val sheet = compose.onNodeWithTag("money-card-sheet").fetchSemanticsNode().boundsInRoot
            val title = compose.onNodeWithTag("money-card-sheet-title", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val body = compose.onNodeWithTag("money-card-sheet-body").fetchSemanticsNode().boundsInRoot
            val done = compose.onNodeWithTag("money-card-sheet-done", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertTrue(title.bottom <= body.top + 1f, "the heading overlaps the form ($title vs $body)")
            assertTrue(done.top >= body.bottom - 1f, "Done sits inside the scrolling form ($done vs $body)")
            assertTrue(done.bottom <= sheet.bottom + 1f && done.bottom <= screen.bottom + 1f, "Done is cut at the foot ($done, sheet $sheet)")
            assertTrue(done.height >= 47f * compose.density.density, "Done isn't whole: ${done.height}")
            val lineH = with(compose.density) { os.meka.android.designsystem.MekaType.body.lineHeight.toPx() }
            cv.rows.first().fields.forEach { f ->
                val n = compose.onNode(hasText(os.meka.android.ask.moneyShown(f.shown)) and hasAnyAncestor(hasTestTag("money-card-sheet")), useUnmergedTree = true)
                    .fetchSemanticsNode().boundsInRoot
                assertTrue(n.height < lineH * 1.5f, "\"${f.shown}\" wraps in its field (${n.height} px)")
            }
        }
        // Walk-through A28: the card sheet's lines and hints wrap whole (no lone "due", "one)" or "on Plan)", no "0% / ends").
        val card = cv.rows.first()
        val sheetLines = listOfNotNull(card.dueLine, card.kindLine, card.paidLine, card.statementLine, card.useLine, card.promoLine,
            card.feesLine, MoneyCards.FOOT) + card.fields.map { it.shown }
        ScreenShots.assertNoLoneWords(compose, "cover-dark-card-sheet", sheetLines)
        ScreenShots.assertNoDotEndingALine(compose, "cover-dark-card-sheet", sheetLines)
        // Walk-through A32: Charge card and Not a card are pills inside whole 48 dp targets; Charge card says if it's on.
        listOf("money-card-charge", "money-card-not-card").forEach { t ->
            compose.onNodeWithTag(t).assertHeightIsAtLeast(48.dp)
            // Walk-through 2026-11-15 A20: the pill itself is drawn at the settings pills' 32 dp, not ~23 dp.
            compose.onNode(hasTestTag("touch-pill") and hasAnyAncestor(hasTestTag(t)), useUnmergedTree = true).assertHeightIsAtLeast(32.dp)
        }
        compose.onNodeWithTag("money-card-charge").assert(
            androidx.compose.ui.test.SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.StateDescription,
                if (card.charge) "On" else "Off"))
        ScreenShots.assertWholeTargets(compose, "cover-dark-card-sheet")
        tap("money-card-sheet-done")
        if (shows("money-card-sheet")) fail("Done didn't close the card's sheet")
        if (v.payday != null) {
            scrollTo("money-payday-row")
            tap("money-payday-row")
            assertTrue(shows("money-payday-sheet"), "Until payday's sheet didn't open")
            ScreenShots.assertBillsSheetGold(compose, "Until payday's sheet", "money-payday-sheet")
            tap("money-payday-sheet-done")
        }
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun aCardDueSoonIsAmberAndDoneIsItsSheetsOneGoldThing() {
        // Week 8, A15: due in two days, with Paid and Charge card on: the warning is amber, Paid and the switch in ink.
        // Nothing typed off the statements yet (week 10 A1): only its balance, typed below.
        val core = open(typed = false)
        // By its account: Bills says the card's short name ("Platinum card"), the account keeps the one imported.
        val id = core.moneyView.value.accounts.first { it.name == "Platinum Card" }.id
        runBlocking {
            check(!core.moneyCardField(id, MoneyCards.DUE, "23rd").refused)
            check(!core.moneyCardKind(id, card = true, charge = true).refused)
            // Week 10 A1 (g04 4): its balance typed on Accounts, no statement typed yet.
            check(!core.moneyBalance(id, "-£4,200").refused)
            core.tick()
        }
        settle()
        val card = core.moneyView.value.cards!!.rows.first { it.id == id }
        assertTrue(card.dueLit && card.canPay && card.charge, "the card isn't a charge card due soon: ${card.dueLine}")
        pick(MoneyTab.BILLS)
        scrollTo("money-cards-card")
        ScreenShots.assertBillsGold(compose, "Bills with a card due soon", inInk = 2)
        tap("money-card-$id")
        assertTrue(shows("money-card-paid"), "the card's sheet has no Paid")
        assertPaidOnTheDueLine("cover-dark-card-sheet-due")
        // Week 10 A1 (g04 4): the set "Due on the 23rd" is in the strong ink, the empty fields' hints stay grey, and with
        // no statement typed the sheet says what the balance owes, as Accounts' −£4,200 does.
        val strong = compose.onAllNodes(SemanticsMatcher.expectValue(FieldSavedInk, true), useUnmergedTree = true).fetchSemanticsNodes()
            .flatMap { it.config.getOrElse(SemanticsProperties.Text) { emptyList() } }.map { it.text.replace('\u00A0', ' ') }
        assertTrue("Due on the 23rd" in strong, "the set due day isn't in the strong ink: $strong")
        assertTrue(strong.none { "e.g." in it }, "a placeholder is drawn as if set: $strong")
        assertTrue(compose.onAllNodes(SemanticsMatcher.expectValue(FieldSavedInk, false), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(),
            "no empty field left grey")
        val owed = compose.onNodeWithTag("money-card-owed", useUnmergedTree = true).fetchSemanticsNode()
            .config.getOrElse(SemanticsProperties.Text) { emptyList() }.joinToString { it.text }.replace("\u2060", "").replace(Regex("[\\s\u00A0\u202F]+"), " ")
        assertTrue(card.statementLine == null && card.owedPence == 420_000L, "the card should owe £4,200 by its balance: ${card.owedPence}")
        assertTrue(owed == "£4,200 owed now · by its balance",
            "the sheet doesn't say what the balance owes: $owed")
        ScreenShots.assertBillsSheetGold(compose, "cover-dark-card-sheet-due", "money-card-sheet", inInk = 3)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-card-sheet-due"))
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-card-sheet-due")
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun anAccountThatCouldBeACardIsMarkedInItsSheetOnAccounts() {
        val core = open()
        pick(MoneyTab.ACCOUNTS)
        // Money review, Accounts: no "Is one of these a card?" list on the page; each account's sheet has It's a card.
        if (showsText(MoneyCards.OFFERS_HEAD)) fail("Accounts still lists the accounts that could be a card")
        val current = core.moneyView.value.accounts.first { it.name == "Current account" }
        scrollTo("money-account-${current.id}")
        tap("money-account-${current.id}")
        assertTrue(shows("money-account-card"), "the account's sheet has no It's a card switch")
    }

    /** Week 9 A10 (g03 5): Paid sits level with the due line, and the first field follows the card's lines at one gap. */
    private fun assertPaidOnTheDueLine(name: String) {
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        fun bounds(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val due = bounds("money-card-due")
        val paid = bounds("money-card-paid")
        val lines = bounds("money-card-lines")
        val field = bounds("money-card-first-field")
        val paidMid = (paid.top + paid.bottom) / 2
        if (paidMid < due.top || paidMid > due.bottom) fail("$name: Paid isn't level with the due line (Paid ${paid.top}–${paid.bottom}, due ${due.top}–${due.bottom})")
        if (paid.left < due.right - 1f) fail("$name: Paid overlaps the due line")
        val gapDp = with(compose.density) { (field.top - lines.bottom).toDp().value }
        if (gapDp > MoneyCards.LINES_TO_FIELDS_DP + 2f) fail("$name: a ${gapDp.toInt()} dp band sits between the card's lines and its fields")
    }
}
