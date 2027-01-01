package os.meka.android.ask

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.widthIn
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.graphics.drawscope.clipRect
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.runtime.withFrameNanos
import os.meka.core.domain.FeelMoment
import kotlinx.coroutines.withContext
import os.meka.android.designsystem.SmallPill
import os.meka.android.designsystem.UndoPill
import os.meka.android.designsystem.lightCardEdge
import os.meka.android.designsystem.LightInk
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.RemovePill
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.minTouchInPlace
import os.meka.android.designsystem.minTouchSquare
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.designsystem.sharedTitleInPane
import os.meka.android.lists.Field
import os.meka.android.security.FoldBiometric
import os.meka.android.shell.MoreItem
import os.meka.android.shell.SharedMotion
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.MoneyLook
import os.meka.core.domain.MoneyMore
import os.meka.core.domain.MoneyMoreKind
import os.meka.core.domain.MoneySorter
import os.meka.core.domain.MoneyBank
import os.meka.core.domain.MoneyBankView
import os.meka.core.domain.MoneyBills
import os.meka.core.domain.MoneyPlanLayout
import os.meka.core.domain.MoneyPlanMore
import os.meka.core.domain.MoneyCardRow
import os.meka.core.domain.MoneyCards
import os.meka.core.domain.MoneyCardsView
import os.meka.core.domain.MoneyCategoryRow
import os.meka.core.domain.MoneyChallengeBar
import os.meka.core.domain.MoneyChallenges
import os.meka.core.domain.MoneyChallengesView
import os.meka.core.domain.MoneyColumn
import os.meka.core.domain.MoneyColumns
import os.meka.core.domain.MoneyCutChip
import os.meka.core.domain.MoneyForecast
import os.meka.core.domain.MoneyForecastRow
import os.meka.core.domain.MoneyForecastView
import os.meka.core.domain.MoneyPayday
import os.meka.core.domain.MoneyPaydayView
import os.meka.core.domain.MoneyRefundRow
import os.meka.core.domain.MoneyRefunds
import os.meka.core.domain.MoneyRules
import os.meka.core.domain.MoneyRegularRow
import os.meka.core.domain.MoneyOwnCategories
import os.meka.core.domain.MoneyAccountList
import os.meka.core.domain.MoneySave
import os.meka.core.domain.MoneyClear
import os.meka.core.domain.MoneySaved
import os.meka.core.domain.MoneySection
import os.meka.core.domain.MoneySheetMark
import os.meka.core.domain.MoneyNeeds
import os.meka.core.domain.MoneyTab
import os.meka.core.domain.TabPeekRules
import os.meka.core.domain.MoneyTabs
import os.meka.core.domain.MoneyTabGold
import os.meka.core.domain.MoneyChat
import os.meka.core.domain.MoneyChatTurn
import os.meka.core.domain.MoneySpending
import os.meka.core.domain.InstantPaymentRules
import os.meka.core.domain.PaymentTap
import os.meka.core.domain.MoneyCheck
import os.meka.core.domain.MoneyIdea
import os.meka.core.domain.MoneyTxnRow
import os.meka.core.domain.MoneyWatch
import os.meka.core.domain.MoneyBusiness
import os.meka.core.domain.MoneyBusinessView
import os.meka.core.domain.MoneyBusinessMail
import os.meka.core.domain.MoneyBusinessMailView
import os.meka.core.domain.MoneyShared
import os.meka.core.domain.MoneySharedView
import os.meka.core.domain.MoneyWorthPoint
import os.meka.core.domain.MoneyWorthRow
import os.meka.core.domain.MoneyWorthView
import os.meka.core.domain.MoneyGoalSheetGold
import os.meka.core.domain.MoneyChatGold
import os.meka.core.domain.MoneyGoals
import os.meka.core.domain.MoneyHeader
import os.meka.core.domain.MoneyWorthOther
import os.meka.core.domain.MoneyTotal
import os.meka.core.domain.MoneyWorthOtherRow
import os.meka.core.domain.MoneyTradingLayout
import os.meka.core.domain.TradingAddRow
import os.meka.core.domain.SpendingGold
import os.meka.core.domain.MoneyAccountsGold
import os.meka.core.domain.MoneyDataGold
import os.meka.core.domain.MoneyMoreGold
import os.meka.core.domain.MoneyBillsGold
import os.meka.core.domain.TradingGold
import os.meka.core.domain.TradingKestrel
import os.meka.core.domain.TradingKestrelView
import os.meka.core.domain.TradingRiskView
import os.meka.core.domain.TradingAlertsRow
import os.meka.core.domain.TradingAlertsView
import os.meka.core.domain.TradingTiles
import os.meka.core.domain.TradingTilesView
import os.meka.core.domain.TradingCurveView
import os.meka.core.domain.TradingExportRules
import os.meka.core.domain.TradingExportView
import os.meka.core.domain.TradingReviewView
import os.meka.core.domain.TradingTradesView
import os.meka.core.domain.TradingView
import os.meka.core.domain.TradingCurrencyRules
import os.meka.core.domain.TradingEquityCard
import os.meka.core.domain.TradingEquity
import os.meka.core.facade.MekaCore

/**
 * Ask → Life → Money (Money manager, slice 1): behind his fingerprint (or the phone's PIN when none is set up), the
 * month's spending by category from the statement files he imports — ‹ month ›, "Spent £1,234 · in £2,500", against
 * the 6 months before, each category with its share as a bar (brass when well over its average), and the month's
 * payments; tap one to put that shop in another category from now on (Undo). Import: name the account, pick the CSV file
 * from the bank. Remove an account (tap twice), Delete all money data (asks first). Read-only; nothing is ever paid.
 *
 * Slice 3: this month leads with **WORTH A LOOK**: a possible double charge, a payment much bigger than usual or a first big
 * one, and fees (foreign, late, interest), each with "That's fine" (on both devices, Undo); Navilife never acts on them.
 *
 * Slice 6: **UNTIL PAYDAY** — payday from his pay, what he's spent since, what's still to go out before it (regular
 * payments and the radar's bills) and, with the pay account's balance (a statement's Balance column, or typed here),
 * what's safe to spend a day; lit when it's tight (the low-balance warning).
 *
 * Slice 7: **CARDS** — the accounts he marks as cards (It's a card; a charge card is paid in full), each with when its payment
 * is due (lit three days out; Paid with Undo stops the reminder), the statement and minimum, how much of the limit it
 * uses (lit from 75%), a 0% period ending (lit within 30 days) and interest or late fees charged; Edit details types
 * what the statement says (statement, minimum, due day, limit, 0% end), all synced with Undo. Navilife never pays.
 *
 * Slice 8: **NET WORTH** — one total from the accounts' balances (an account with none has a field to type it), what each
 * card's statement says he owes, and things he types ("Pension £42,000", "Car loan £3,200"; Remove with Undo), with "You
 * have … · you owe …", the change since last month and a brass line over up to 12 months (tap a month for its total).
 * Shown with this month, and before any statement is imported.
 *
 * Slice 5: **REFUNDS ON THE WAY** — each refund on Waiting for, back in his statement (Close it, Undo) or not yet, and after
 * two weeks a chase to copy (Copy the chase marks it chased; he sends it himself, Navilife sends nothing).
 *
 * Slice 4: **FORECAST AT YOUR PACE** — his average whole month (in, out, left over) and where that leaves him in 6 and 12
 * months; what-ifs (halve one of his three biggest everyday categories, an extra amount a month he types) live on this
 * phone only and go when Money locks.
 *
 * Bank sync: **FROM YOUR BANKS** — his banks fill Money by themselves through Lunch Flow (read-only, on Navilife's server):
 * when they were last fetched and how many accounts, **Refresh** (Refreshing… until the server has been), each account
 * whose bank wants it reconnected in Lunch Flow (lit, with Open Lunch Flow), and Sync them again for bank accounts he
 * removed. A statement of the same account counts once.
 *
 * Locking: the core holds no figures for the screen until [MekaCore.openMoney] after the prompt's yes, and closing the
 * pane (or leaving it) calls [MekaCore.closeMoney].
 *
 * Slice 2: this month also shows **tips from his own numbers** (a habit and what halving it saves, a category well over its
 * 6-month average, a regular payment that went up), each with "Hide tips like this" (Undo; Show them again), and his
 * **regular payments** with their monthly total.
 *
 * Motion: the pane springs up (MekaPane) with the row's title travelling in; the month's lines cross-fade, its sections
 * stagger in 40 ms apart, each bar grows to its share (snaps with reduced motion), a refused line blends to the strong ink
 * with a tick haptic; a save gives a light haptic.
 */
/** Part (4): longer than this after the yes and Money's open went wrong (it says so on the page); not timed. */
private const val MONEY_FEEL_WAIT_MS = 10_000L

@Composable
fun MoneyPane(
    core: MekaCore, onClose: () -> Unit,
    /** Trading's Kestrel card: Review takes him to the request in Needs you, where a yes needs his fingerprint. */
    onNeedsYou: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val haptics = rememberMekaHaptics()
    val reduced = Meka.reducedMotion
    val context = LocalContext.current
    // Taps feel instant: a payment's category, Shared, Always shared or Business shows in the same frame, drawn over
    // the core's view while the write runs (InstantPaymentRules); a refused or failed one puts the payment back.
    val coreView by core.moneyView.collectAsState()
    var payTaps by remember { mutableStateOf(emptyList<PaymentTap>()) }
    val v = remember(coreView, payTaps) { InstantPaymentRules.shown(coreView, payTaps) }
    var account by rememberSaveable { mutableStateOf("") }
    var said by remember { mutableStateOf<MoneySaved?>(null) }
    // Found and fixing week 10, A1: What if I save…'s and Clear my cards' what-ifs as they stand, so each reads the other.
    // Null until the card has been drawn (a lazy list may not have reached it yet): then each starts where its slider does.
    var saveWhatIf by remember { mutableStateOf<Pair<Long, String>?>(null) }
    var clearWhatIf by remember { mutableStateOf<Long?>(null) }
    var busy by remember { mutableStateOf(false) }
    // Money redesign (B), slice 1: the tab shown; Money opens on Spending each time the pane opens.
    var tab by rememberSaveable { mutableStateOf(MoneyTabs.FIRST) }
    // Spending plans (slice 1): the page drawn over Money's Plan tab, behind the same fingerprint.
    var plansOpen by rememberSaveable { mutableStateOf(false) }
    val plans by core.spendPlansView.collectAsState()
    // Meka 2026-11-11: Today's TRADING tile opens Money on its Trading tab (the app's openMoneyTab, cleared once taken).
    val tabApp = context.applicationContext as? os.meka.android.MekaApplication
    val askedTab by remember(tabApp) { tabApp?.openMoneyTab ?: kotlinx.coroutines.flow.MutableStateFlow(null) }.collectAsState()
    LaunchedEffect(askedTab) { askedTab?.let { tab = it; tabApp?.openMoneyTab?.value = null } }
    val has: (MoneySection) -> Boolean = { s -> MoneyTabs.shows(tab, s, v) }
    // Money redesign (B2): the category picked on Spending's ring, and whether all categories / all payments show.
    var focus by rememberSaveable { mutableStateOf<String?>(null) }
    // Needs and wants: Spending's view chips (Categories · Needs vs wants) swap the ring and the rows.
    var needsView by rememberSaveable { mutableStateOf(false) }
    var allCats by rememberSaveable { mutableStateOf(false) }
    var allPays by rememberSaveable { mutableStateOf(false) }
    // Money review: Worth a look's open row, whether all rows show, and the ones put away while the write runs.
    var openLook by rememberSaveable { mutableStateOf<String?>(null) }
    var allLooks by rememberSaveable { mutableStateOf(false) }
    var finedLooks by remember { mutableStateOf(emptySet<String>()) }
    // Money review: the quick sorter (one payee at a time), the payees skipped and the ones picked while the write runs.
    var sorting by rememberSaveable { mutableStateOf(false) }
    var sortSkipped by remember { mutableStateOf(emptySet<String>()) }
    var sortDone by remember { mutableStateOf(emptySet<String>()) }

    val unlock: () -> Unit = {
        FoldBiometric.unlock(context, MoneyRules.UNLOCK_REASON, "Your spending, read-only") { ok ->
            // Speed (4c): the screen fills in the same frame (the last view, or "Opening your money…"); a no is said on the page.
            if (ok) {
                haptics.light()
                // Part (4): the yes to the screen's first content (the last view or "Opening your money…"), aim 300 ms.
                val yes = android.os.SystemClock.uptimeMillis()
                scope.launch {
                    withTimeoutOrNull(MONEY_FEEL_WAIT_MS) { core.moneyView.first { !it.locked } } ?: return@launch
                    withFrameNanos { }
                    core.noteFeel(FeelMoment.SCREEN, android.os.SystemClock.uptimeMillis() - yes, MoneyRules.TITLE)
                }
                scope.launch { runCatching { core.openMoney() } }
            } else { core.moneyUnlockRefused(); haptics.tick() }
        }
    }
    LaunchedEffect(Unit) { if (core.moneyView.value.locked) unlock() }
    // The app going to the background locks it too: back on screen, Open Money asks again.
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_STOP) {
        kotlinx.coroutines.CoroutineScope(Dispatchers.Main.immediate).launch { runCatching { core.closeMoney() } }
    }
    // Leaving the pane locks Money again (on a scope that outlives the pane's, which is cancelled as it goes).
    DisposableEffect(Unit) { onDispose { kotlinx.coroutines.CoroutineScope(Dispatchers.Main.immediate).launch { runCatching { core.closeMoney() } } } }

    val say: (MoneySaved) -> Unit = { r -> if (r.refused) haptics.tick() else haptics.light(); said = r }
    val payTap: (PaymentTap, suspend () -> MoneySaved) -> Unit = { tap, call ->
        payTaps = InstantPaymentRules.add(payTaps, tap)
        scope.launch {
            try {
                val r = runCatching { call() }
                r.exceptionOrNull()?.let { e ->
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    haptics.tick(); said = MoneySaved(InstantPaymentRules.failedLine(tap, e.message), refused = true)
                }
                r.getOrNull()?.let(say)
            } finally {
                payTaps = InstantPaymentRules.forget(payTaps, tap)
            }
        }
    }
    // The payment sheet (Meka 2026-10-26 23:18): the payment it's open on, found again in each view so its chips follow.
    var sheetId by rememberSaveable { mutableStateOf<String?>(null) }
    val sheetRow = sheetId?.let { id ->
        v.month?.txns?.firstOrNull { it.id == id } ?: v.month?.spending?.latest?.firstNotNullOfOrNull { d -> d.rows.firstOrNull { it.id == id } }
    }
    val openSheet: (String) -> Unit = { id -> haptics.tick(); said = null; sheetId = id }
    // Slice 3: one of his own categories' sheet (Accounts → YOUR CATEGORIES), found again in each view.
    var ownSheetId by rememberSaveable { mutableStateOf<String?>(null) }
    val ownRow = ownSheetId?.let { id -> v.ownRows.firstOrNull { it.id == id } }
    // Money review, Bills: the card whose sheet is open (found again in each view; Not a card closes it) and Until payday's.
    var cardSheetId by rememberSaveable { mutableStateOf<String?>(null) }
    val cardRow = cardSheetId?.let { id -> v.cards?.rows?.firstOrNull { it.id == id } }
    var paydaySheet by rememberSaveable { mutableStateOf(false) }
    // Layout rules on Bills: "See all" on the bills card, "2 more" on the refunds, and the refund whose sheet is open
    // (found again in each view; Close it takes it off Waiting for, which closes the sheet).
    var allBills by rememberSaveable { mutableStateOf(false) }
    var allRefunds by rememberSaveable { mutableStateOf(false) }
    var refundSheetId by rememberSaveable { mutableStateOf<String?>(null) }
    val refundOpen = refundSheetId?.let { id -> v.refunds?.rows?.firstOrNull { it.id == id } }
    // Layout rules on Plan: "2 more" on the tips, the tip whose sheet is open (Hide takes it away, which closes the
    // sheet), and the What if… and Set a challenge sheets.
    // Obi's money check: "2 more" on the ideas and the idea whose sheet is open (Remind me and Not for me take it away,
    // which closes the sheet).
    var allIdeas by rememberSaveable { mutableStateOf(false) }
    // Obi's wording: true while Ask Obi to look again is on its way.
    var obiLooking by remember { mutableStateOf(false) }
    var ideaSheetId by rememberSaveable { mutableStateOf<String?>(null) }
    val ideaOpen = MoneyCheck.ideaOf(v.check, ideaSheetId)
    val listState = rememberLazyListState()
    // Whether the pane is in two columns (the open Fold), kept for the idea's step that scrolls to Clear my cards.
    var wideNow by remember { mutableStateOf(false) }
    var whatIfOpen by rememberSaveable { mutableStateOf(false) }
    var setChallengeOpen by rememberSaveable { mutableStateOf(false) }
    // Plan's lower half: the forecast's 6 · 12 months toggle, What if I cut… (in memory only, never stored or synced) and
    // Goals' empty card's Add a £ goal sheet.
    var forecastSpan by rememberSaveable { mutableStateOf(12) }
    var cutPounds by remember { mutableStateOf(0) }
    var addGoalOpen by rememberSaveable { mutableStateOf(false) }
    // An idea's step (from the lead card or its sheet): Set a cap opens Set a challenge; See Clear my cards scrolls to it.
    fun ideaStep(i: MoneyIdea) {
        when (i.actKey) {
            MoneyCheck.ACT_CAP -> setChallengeOpen = true
            MoneyCheck.ACT_CLEAR -> scope.launch { scrollToKey(listState, MoneyColumns.scrollKey("clear-head", wideNow), reduced) }
        }
    }
    // Money review, Accounts: the account whose sheet is open.
    var accountSheetId by rememberSaveable { mutableStateOf<String?>(null) }
    val accountSheet = accountSheetId?.let { id -> MoneyAccountList.sheet(v, id) }
    // Accounts' rest: which MORE row's sheet is open (side hustle, shared costs, or import, export and delete).
    var moreSheet by rememberSaveable { mutableStateOf<MoneyMoreKind?>(null) }
    // Net worth's typed things (Money review, layout rule (e)): the sheet with them and the field to add one.
    // Plan's goals card: the goal whose sheet is open (found again in each view; it closes when the goal goes).
    var goalSheetId by rememberSaveable { mutableStateOf<String?>(null) }
    val goalOpen = goalSheetId?.let { id -> v.goals?.rows?.firstOrNull { it.id == id } }
    var otherSheet by rememberSaveable { mutableStateOf(false) }
    // Trading's layout rule (e): the add-an-address sheet with the field.
    var addressSheet by rememberSaveable { mutableStateOf(false) }
    // Trading's ALERTS as one row (README item 5): the choices open in a sheet.
    var alertsSheet by rememberSaveable { mutableStateOf(false) }
    // Ask Obi (slice 1): the money chat's sheet, its turns while Money is open (never stored), its Try questions and
    // whether an answer is on its way.
    var chatOpen by rememberSaveable { mutableStateOf(false) }
    var chatTurns by remember { mutableStateOf(emptyList<MoneyChatTurn>()) }
    var chatTry by remember { mutableStateOf(emptyList<String>()) }
    var chatWorking by remember { mutableStateOf(false) }
    // Slice 3: the bar's mic opened the sheet, so it starts listening once it's up.
    var chatListen by remember { mutableStateOf(false) }
    // Layout rule (c): the ⓘ sheet open, if any (not saved: it's rebuilt from the view on a tap).
    var info by remember { mutableStateOf<MoneyInfo?>(null) }
    val otherOpen = v.worth?.takeIf { otherSheet }
    val paydayOpen = v.payday?.takeIf { paydaySheet }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val name = account
        scope.launch {
            busy = true
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { s -> s.readBytes().takeIf { it.size <= 8_000_000 }?.decodeToString() }
                }.getOrNull()
            }
            val r = if (text == null) MoneySaved("Couldn't read that file.", refused = true)
            else runCatching { core.importMoneyStatement(name, text) }.getOrNull()
            busy = false
            // Week 8, A15: the file is in, so the name clears and the sheet's lead is Done again.
            if (r != null) account = MoneyDataGold.accountAfter(name, r.refused, account)
            r?.let(say)
        }
    }

    // Trading tracker, slice 8: EXPORT FOR TAX — the server reads the year, then he picks where the CSV goes.
    var exportCsv by remember { mutableStateOf<String?>(null) }
    var exporting by remember { mutableStateOf(false) }
    val saveCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(TradingExportRules.MIME)) { uri: Uri? ->
        val csv = exportCsv
        exportCsv = null
        if (uri == null || csv == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(csv.encodeToByteArray()) } != null }.getOrDefault(false)
            }
            say(if (ok) MoneySaved("Saved the spreadsheet · open it in Sheets or Excel, or send it to your accountant")
                else MoneySaved("Couldn't save the spreadsheet there · try another place", refused = true))
        }
    }
    val export: (String) -> Unit = { key ->
        if (!exporting) scope.launch {
            exporting = true
            said = MoneySaved(TradingExportRules.WORKING)
            val r = runCatching { core.tradingExport(key) }.getOrNull()
            exporting = false
            if (r == null) return@launch
            say(r.said)
            if (r.csv != null && r.fileName != null) { exportCsv = r.csv; runCatching { saveCsv.launch(r.fileName!!) } }
        }
    }
    // Accounts' rest: Export all payments — made on the phone from his own lines, then the same save sheet.
    val exportAll: () -> Unit = {
        if (!exporting) scope.launch {
            val r = runCatching { core.moneyExport() }.getOrNull() ?: return@launch
            say(r.said)
            if (r.csv != null && r.fileName != null) { exportCsv = r.csv; runCatching { saveCsv.launch(r.fileName!!) } }
        }
    }
    // Money slice 13b: YEAR-END EXPORT — made on the phone from his own lines, then the same save sheet.
    val exportBusiness: (String) -> Unit = { key ->
        if (!exporting) scope.launch {
            val r = runCatching { core.moneyBusinessExport(key) }.getOrNull() ?: return@launch
            say(r.said)
            if (r.csv != null && r.fileName != null) { exportCsv = r.csv; runCatching { saveCsv.launch(r.fileName!!) } }
        }
    }

    // Layout rules on Trading (2026-10-28): the tracker as cards under their labels, five positions then See all, and
    // one foot line whose ⓘ says where the figures come from (MoneyTradingLayout).
    var tradingAll by rememberSaveable { mutableStateOf(false) }
    // The equity card's range (1D · 1W · 1M): this device's choice, the month first as the mockup.
    var tradingRange by rememberSaveable { mutableStateOf(TradingEquity.DEFAULT) }
    // Trading's Kestrel card (mockup): what Kestrel asked through the approvals inbox; null until it has asked.
    val kestrel by core.tradingKestrel.collectAsState()
    val tradingItems: MoneyItems.(TradingView) -> Unit = { t ->
        val onAlert: (String, String) -> Unit = { kind, key ->
            scope.launch { runCatching { core.setTradingAlert(kind, key) }.getOrNull()?.let { say(MoneySaved(it)) } }
        }
        // The equity card as the mockup carries its own label, so TRADING · HYPERLIQUID shows only before the first read.
        if (MoneyTradingLayout.showHead(t)) {
            item(key = "trading-head") {
                MoneyLabel(t.head,
                    modifier = Modifier.animateItem().padding(top = MekaSpace.m))
            }
        }
        item(key = "trading") {
            MoneyCard(Modifier.animateItem().appear(rememberAppearance(2)), tag = "money-trading-card") {
                TradingEquityBlock(t, tradingRange, { k -> haptics.tick(); tradingRange = k }) { kind, k -> haptics.tick(); onAlert(kind, k) }
            }
        }
        // The month's four tiles under equity (mockup's 2×2): closed profit, funding, fees, winning trades.
        t.tiles?.let { tl ->
            item(key = "trading-tiles-head") {
                MoneyLabel(tl.head,
                    modifier = Modifier.animateItem().padding(top = MekaSpace.m))
            }
            item(key = "trading-tiles") {
                TradingTilesBlock(tl, Modifier.animateItem().appear(rememberAppearance(2)))
            }
        }
        // Obi's risk line (mockup): the share of what he holds, the nearest liquidation and funding, under equity.
        t.risk?.let { r ->
            item(key = "trading-risk") {
                MoneyCard(Modifier.animateItem().appear(rememberAppearance(2)), tag = "money-trading-risk-card") { TradingRiskBlock(r) }
            }
        }
        if (MoneyTradingLayout.hasPositions(t)) {
            item(key = "trading-positions-head") {
                MoneyLabel(MoneyTradingLayout.POSITIONS_HEAD,
                    modifier = Modifier.animateItem().padding(top = MekaSpace.m))
            }
            item(key = "trading-positions") {
                MoneyCard(Modifier.animateItem().appear(rememberAppearance(3)), tag = "money-positions-card") {
                    TradingPositionsBlock(t, tradingAll) { haptics.tick(); tradingAll = !tradingAll }
                }
            }
        }
        // The Kestrel card (mockup): what's waiting for his OK; Review opens it in Needs you (nothing here trades).
        kestrel?.let { k ->
            item(key = "trading-kestrel-head") {
                MoneyLabel(k.head,
                    modifier = Modifier.animateItem().padding(top = MekaSpace.m))
            }
            item(key = "trading-kestrel") {
                MoneyCard(Modifier.animateItem().appear(rememberAppearance(3)), tag = "money-kestrel-card") {
                    TradingKestrelBlock(k) { haptics.tick(); onNeedsYou() }
                }
            }
        }
        t.curve?.takeIf { MoneyTradingLayout.showCurveCard(t) }?.let { c ->
            item(key = "trading-curve-head") {
                MoneyLabel(c.head,
                    modifier = Modifier.animateItem().padding(top = MekaSpace.m))
            }
            item(key = "trading-curve") {
                MoneyCard(Modifier.animateItem().appear(rememberAppearance(3)), tag = "money-curve-card") { CurveBlock(c) }
            }
        }
        TradingTiles.trades(t)?.let { tr ->
            item(key = "trading-trades-head") {
                MoneyLabel(tr.head,
                    modifier = Modifier.animateItem().padding(top = MekaSpace.m))
            }
            item(key = "trading-trades") {
                MoneyCard(Modifier.animateItem().appear(rememberAppearance(4)), tag = "money-trades-card") { TradesBlock(tr) }
            }
        }
        t.review?.let { r ->
            item(key = "trading-review-head") {
                MoneyLabel(r.head,
                    modifier = Modifier.animateItem().padding(top = MekaSpace.m))
            }
            item(key = "trading-review") {
                MoneyCard(Modifier.animateItem().appear(rememberAppearance(4)), tag = "money-trading-review-card") { ReviewBlock(r) }
            }
        }
        item(key = "trading-addresses-head") {
            MoneyLabel(MoneyTradingLayout.ADDRESSES_HEAD,
                modifier = Modifier.animateItem().padding(top = MekaSpace.m))
        }
        item(key = "trading-addresses") {
            MoneyCard(Modifier.animateItem().appear(rememberAppearance(4)), tag = "money-addresses-card") {
                TradingAddressesBlock(t, TradingGold.addIsGold(t, kestrel),
                    onAdd = { haptics.tick(); said = null; addressSheet = true },
                    onRemove = { id -> scope.launch { runCatching { core.tradingWalletRemove(id) }.getOrNull()?.let(say) } })
            }
        }
        t.alerts?.let { a ->
            item(key = "trading-alerts-head") {
                MoneyLabel(a.head,
                    modifier = Modifier.animateItem().padding(top = MekaSpace.m))
            }
            item(key = "trading-alerts") {
                MoneyCard(Modifier.animateItem().appear(rememberAppearance(4)), tag = "money-trading-alerts-card") {
                    TradingAlertsRowView(TradingTiles.alertsRow(a)) { haptics.tick(); said = null; alertsSheet = true }
                }
            }
        }
        t.export?.let { e ->
            item(key = "trading-export-head") {
                MoneyLabel(e.head,
                    modifier = Modifier.animateItem().padding(top = MekaSpace.m))
            }
            item(key = "trading-export") {
                MoneyCard(Modifier.animateItem().appear(rememberAppearance(4)), tag = "money-trading-export-card") {
                    ExportBlock(e, exporting, export, inCard = true)
                }
            }
        }
        // Layout rule (c): Trading says "read-only · not trading advice" once, at its foot; the tracker's lines behind ⓘ.
        // Walk-through week 5, A15: once the equity card wears its Read-only mark, the foot says only "Not trading advice".
        item(key = "trading-foot") {
            MoneyTabFoot(Modifier.animateItem(), text = MoneyTradingLayout.foot(t)) {
                haptics.tick()
                MoneyTabs.info(MoneyTab.TRADING, v)?.let { info = MoneyInfo(MoneyTabs.INFO_TITLE, if (kestrel != null) it + TradingKestrel.INFO else it) }
            }
        }
    }

    // Money on the open Fold (MoneyColumns, the mockup at Fold size): the list is written once; on a wide pane its body
    // sits in two columns under the full-width title, pills and Ask Obi bar, with the said line and the foot below.
    // Walk-through A17: on a wide pane Trading's, Plan's and Bills' parts go under the other column when theirs is
    // already much longer, so neither half sits empty (the same split as the Mac).
    val flow = remember(tab, v, kestrel != null) { MoneyColumns.flow(tab, v, kestrel != null) }
    val body: MoneyItems.() -> Unit = body@{
        // Money's top as the mockup (MoneyHeader): "Money" with the Updated pill on its right (a tap asks the banks for a
        // sync) and Close; the line under the title only when locked or nothing is in yet.
        item(key = "title") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                // The title keeps its whole width and the pill takes what's left: beside "Updated 17:15" on the cover the
                // title broke inside its word ("Mone / y") as soon as a bank was connected.
                Text(MoneyRules.TITLE, style = MekaType.pageTitle, color = Meka.colors.textPrimary, maxLines = 1, softWrap = false,
                    modifier = Modifier.sharedTitleInPane(SharedMotion.paneKey(MoreItem.MONEY)).appear(rememberAppearance(0)))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                    MoneyHeader.pill(v.bank)?.let { p ->
                        MoneyUpdatedPill(p, Modifier.appear(rememberAppearance(1))) {
                            haptics.tick(); scope.launch { runCatching { core.moneyBankRefresh() }.getOrNull()?.let(say) }
                        }
                    }
                }
                Text("Close", style = MekaType.itemMeta, color = if (TradingGold.CLOSE_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary,
                    modifier = Modifier.semantics { litGold = TradingGold.CLOSE_IS_GOLD }.clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button) { onClose() }.minTouch()
                        .padding(start = MekaSpace.xs))
            }
        }
        if (MoneyHeader.showsSummary(v)) item(key = "summary") {
            Crossfade(v.summary, animationSpec = MekaMotion.appear(reduced), label = "money-summary") { s ->
                Text(s, style = MekaType.body, color = Meka.colors.textSecondary, modifier = Modifier.testTag("money-summary").appear(rememberAppearance(1)))
            }
        }
        // Speed (4c): while the fresh view is built, the last one shows with "bringing it up to date…" under the title.
        v.opening?.takeIf { !v.skeleton }?.let { line ->
            item(key = "opening") {
                Text(moneyShown(line), style = MekaType.caption, color = Meka.colors.textTertiary, modifier = Modifier.animateItem())
            }
        }
        if (v.skeleton) return@body
        if (v.locked) {
            item(key = "unlock") {
                Text(MoneyRules.UNLOCK, style = MekaType.itemMeta, color = Meka.colors.accent,
                    modifier = Modifier.clickable(role = Role.Button) { unlock() }.minTouch().appear(rememberAppearance(2)))
            }
            return@body
        }
        // Money redesign (B), slice 1: Spending · Bills · Plan · Trading · Accounts; only the chosen tab's sections show.
        item(key = "tabs") {
            MoneyTabPills(tab, Modifier.animateItem().padding(top = MekaSpace.xs).appear(rememberAppearance(2))) { t ->
                tab = t
                MoneyTabs.stepOnPick(t, v)?.let { step -> scope.launch { runCatching { core.moneyStep(step) } } }
            }
        }
        // Ask Obi: the bar on every tab opens the money chat.
        item(key = "ask-obi") {
            val openChat: (Boolean) -> Unit = { listen ->
                haptics.tick(); said = null; chatListen = listen; chatOpen = true
                scope.launch { chatTry = runCatching { core.moneyChatSuggestions() }.getOrDefault(emptyList()) }
            }
            MoneyAskBar(Modifier.animateItem().appear(rememberAppearance(2)), micGold = SpendingGold.MIC_IS_GOLD, onMic = { openChat(true) }) { openChat(false) }
        }
        // Walk-through week 9 A8: an empty tab is one card (title, line, and Go to Accounts where that's the way in).
        MoneyTabs.emptyCard(tab, v)?.let { e ->
            item(key = "tab-empty-${tab.name}") {
                MoneyTabEmptyCard(e, Modifier.animateItem().padding(top = MekaSpace.xs).appear(rememberAppearance(3)),
                    onImport = { haptics.tick(); said = null; account = ""; moreSheet = MoneyMoreKind.DATA }) { t ->
                    haptics.tick(); tab = t
                    MoneyTabs.stepOnPick(t, v)?.let { step -> scope.launch { runCatching { core.moneyStep(step) } } }
                }
            }
        }
        // Bank sync: FROM YOUR BANKS (Accounts).
        v.bank?.takeIf { has(MoneySection.BANK) }?.let { b ->
            item(key = "bank-head") {
                MoneyLabel(b.head,
                    modifier = Modifier.animateItem().padding(top = MekaSpace.m))
            }
            // Layout rules on Accounts (a): his banks in one card under their label.
            item(key = "bank") {
                MoneyCard(Modifier.animateItem().appear(rememberAppearance(2)), tag = "money-bank-card") {
                    BankBlock(b, Modifier,
                        onRefresh = { scope.launch { runCatching { core.moneyBankRefresh() }.getOrNull()?.let(say) } },
                        onRestore = { scope.launch { runCatching { core.moneyBankRestore() }.getOrNull()?.let(say) } },
                        onOpen = {
                            haptics.light()
                            runCatching {
                                context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(MoneyBank.LUNCH_FLOW_URL))
                                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
                            }
                        })
                }
            }
        }
        // Trading tracker: TRADING · HYPERLIQUID (whatever month is shown), from his public addresses only; it leads once
        // an address is in, else its set-up block waits below Import (quality gate, MoneyView.tradingFirst).
        v.trading?.takeIf { has(MoneySection.TRADING) }?.let { tradingItems(it) }
        v.month?.let { m ->
            if (has(MoneySection.MONTH)) item(key = "month") {
                // As the mockup: ‹ October 2026 › centred over the ring.
                Row(Modifier.fillMaxWidth().animateItem().padding(top = MekaSpace.xs).appear(rememberAppearance(2)),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Arrow("‹", "Month before", enabled = v.earlier) { scope.launch { runCatching { core.moneyStep(-1) } } }
                    Crossfade(m.label, animationSpec = MekaMotion.appear(reduced), label = "money-month") { l ->
                        Text(l, style = MekaType.metaStrong, color = Meka.colors.textPrimary, textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 120.dp))
                    }
                    Arrow("›", "Month after", enabled = v.later) { scope.launch { runCatching { core.moneyStep(1) } } }
                }
            }
            val sp = m.spending
            // The ring and rows as the view chip has them; payment chips keep their categories' colours ([sp]).
            val ringSp = sp?.let { MoneyNeeds.shown(it, needsView) }
            if (has(MoneySection.MONTH) && sp != null && ringSp != null) {
                item(key = "ring") {
                    Box(Modifier.fillMaxWidth().animateItem().appear(rememberAppearance(3)), contentAlignment = Alignment.Center) {
                        MoneyRing(ringSp, focus) { focus = null }
                    }
                }
                if (sp.tiles.isNotEmpty()) item(key = "tiles") { MoneyTiles(sp.tiles, Modifier.animateItem().appear(rememberAppearance(4))) }
            }
            if (has(MoneySection.MONTH) && sp == null) item(key = "spent") {
                Column(Modifier.animateItem().appear(rememberAppearance(3)), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                    Crossfade(m.spentLine, animationSpec = MekaMotion.appear(reduced), label = "money-spent") { l ->
                        Text(l, style = MekaType.body, color = Meka.colors.textPrimary)
                    }
                    m.vsLine?.let { vs ->
                        val c by animateColorAsState(spendWarning(m.vsLit), MekaMotion.appear(reduced), label = "money-vs")
                        Crossfade(vs, animationSpec = MekaMotion.appear(reduced), label = "money-vs-line") { l ->
                            Text(moneyShown(l), style = MekaType.caption, color = c)
                        }
                    }
                }
            }
            // Slice 17: abroad, or a trip near — the card to use leads this month (lit).
            v.travel?.banner?.takeIf { has(MoneySection.TRAVEL_BANNER) }?.let { b ->
                item(key = "travel-banner") {
                    Crossfade(b, animationSpec = MekaMotion.appear(reduced), label = "money-travel-banner",
                        modifier = Modifier.animateItem().padding(top = MekaSpace.xs).appear(rememberAppearance(3))) { l ->
                        Text(l, style = MekaType.body, color = spendInk(SpendingGold.TRAVEL_IS_GOLD), modifier = Modifier.semantics { litGold = SpendingGold.TRAVEL_IS_GOLD })
                    }
                }
            }
            // Money manager (7): the month in review in plain sentences — the finished month shown, or last month leading
            // this one for its first days.
            // Layout rules (Meka 2026-10-26 22:18): one card of Spent · Came in · Left and two short lines; the sentences
            // and where they came from behind its ⓘ.
            v.review?.takeIf { has(MoneySection.REVIEW) }?.let { rv ->
                item(key = "review-${rv.month}") {
                    MoneyReviewCard(rv, Modifier.animateItem().padding(top = MekaSpace.m).appear(rememberAppearance(3))) {
                        haptics.tick(); info = MoneyInfo(rv.infoTitle, rv.info)
                    }
                }
            }
            // Slice 3: payments worth a second look (this month only), before the tips.
            if (has(MoneySection.ALERTS)) {
                item(key = "alerts-head") {
                    Crossfade(MoneyWatch.head(v.alerts.size), animationSpec = MekaMotion.appear(reduced), label = "money-alerts-head",
                        modifier = Modifier.animateItem().padding(top = MekaSpace.m)) { h ->
                        MoneyLabel(h)
                    }
                }
                // Money review (Meka 2026-10-26 22:12): compact one-line rows (what · amount · ›), three then "2 more ›"; a tap
                // opens one in place with That's fine, a swipe either way is That's fine.
                val looks = MoneyLook.rows(v.alerts).filter { it.id !in finedLooks }
                MoneyLook.shown(looks, allLooks).forEachIndexed { i, r ->
                    item(key = "alert-${r.id}") {
                        MoneyLookRowView(
                            r, open = openLook == r.id, modifier = Modifier.animateItem().appear(rememberAppearance(4 + i)),
                            onToggle = { haptics.tick(); openLook = if (openLook == r.id) null else r.id },
                        ) {
                            // Instant: the row leaves in this frame; a refused or failed write brings it back with the reason.
                            finedLooks = finedLooks + r.id
                            scope.launch {
                                val res = runCatching { core.moneyAlertFine(r.id) }.getOrNull()
                                if (res == null || res.refused) finedLooks = finedLooks - r.id
                                res?.let(say)
                            }
                        }
                    }
                }
                MoneyLook.moreLabel(looks.size, allLooks)?.let { more ->
                    item(key = "alerts-more") {
                        Text(more, style = MekaType.itemMeta, color = spendInk(SpendingGold.LINK_IS_GOLD),
                            modifier = Modifier.animateItem().semantics { litGold = SpendingGold.LINK_IS_GOLD }.clip(RoundedCornerShape(MekaRadius.m))
                                .clickable(role = Role.Button) { haptics.tick(); allLooks = !allLooks }.minTouch().testTag("money-looks-more"))
                    }
                }
            }
            // Money redesign (B3): the Bills tab's card, then the month's bills by date (to come first, paid greyed).
            v.bills?.takeIf { has(MoneySection.BILLS) }?.let { b ->
                item(key = "bills-card") {
                    MoneyBillsCard(b, Modifier.animateItem().padding(top = MekaSpace.m).appear(rememberAppearance(3)))
                }
                // Layout rules (a) and (d): the month's bills in one card, five then "See all N ›"; where they're found from
                // is behind the tab's ⓘ at the foot.
                if (b.rows.isNotEmpty()) item(key = "bills-list") {
                    // Walk-through A17: at the top of the right column it starts level with the card on the left.
                    val level = if (MoneyColumns.billsListLevel(wideNow, flow)) Modifier.padding(top = MekaSpace.m) else Modifier
                    MoneyBillsListCard(MoneyBills.shownRows(b, allBills), MoneyBills.allLabel(b.rows.size, allBills),
                        Modifier.animateItem().then(level).appear(rememberAppearance(4))) { haptics.tick(); allBills = !allBills }
                }
            }
            // Slice 6: payday and what's safe to spend (this month only). Money review (Meka 2026-10-26 22:12): one row on
            // Bills, opening its sheet (since payday, the balance and its field), so no field sits open on the page.
            v.payday?.takeIf { has(MoneySection.PAYDAY) }?.let { p ->
                item(key = "payday-head") {
                    MoneyLabel(p.head,
                        modifier = Modifier.animateItem().padding(top = MekaSpace.m))
                }
                item(key = "payday") {
                    MoneyPaydayRow(MoneyPayday.brief(p), Modifier.animateItem().appear(rememberAppearance(4))) {
                        haptics.tick(); said = null; paydaySheet = true
                    }
                }
            }
            // Slice 7: his cards (this month only). Money review: one card of one-line rows ("Add its due day"), each
            // opening the card's sheet with its details, Paid and the fields; the accounts that could be a card are on Accounts.
            v.cards?.takeIf { has(MoneySection.CARDS) }?.let { cv ->
                item(key = "cards-head") {
                    MoneyLabel(cv.head,
                        modifier = Modifier.animateItem().padding(top = MekaSpace.m))
                }
                item(key = "cards") {
                    MoneyCardsBriefCard(MoneyCards.briefs(cv), Modifier.animateItem().appear(rememberAppearance(5))) { id ->
                        haptics.tick(); said = null; cardSheetId = id
                    }
                }
            }
            // Slice 5: refunds on Waiting for, checked against his statements (this month only).
            v.refunds?.takeIf { has(MoneySection.REFUNDS) }?.let { rf ->
                item(key = "refunds-head") {
                    Crossfade(rf.head, animationSpec = MekaMotion.appear(reduced), label = "money-refunds-head",
                        modifier = Modifier.animateItem().padding(top = MekaSpace.m)) { h ->
                        MoneyLabel(h)
                    }
                }
                // Layout rules (b) and (d): compact rows (what · its state · ›), three then "2 more ›"; a tap opens the
                // refund's sheet with Close it or the chase to copy.
                item(key = "refunds") {
                    MoneyRefundsCard(MoneyRefunds.shown(rf.rows, allRefunds), MoneyRefunds.moreLabel(rf.rows.size, allRefunds),
                        Modifier.animateItem().appear(rememberAppearance(5)),
                        onOpen = { id -> haptics.tick(); said = null; refundSheetId = id },
                        onMore = { haptics.tick(); allRefunds = !allRefunds })
                }
            }
            // Slice 2: tips from his own numbers, then his regular payments (this month only).
            // Layout rules on Plan (a), (b), (d): the tips are one card of one-line rows, three then "2 more ›"; a tap opens
            // the tip's sheet (what it means, Hide tips like this); "Tips hidden" and Show them again sit in the same card.
            // Obi's money check (Plan, mockup): the tips become ideas, each opening a sheet with the payments behind it.
            v.check?.takeIf { has(MoneySection.TIPS) }?.let { c ->
                // README item 6: the label sits inside the brass head card, so no label above it.
                item(key = "check") {
                    MoneyCheckCard(c, allIdeas,
                        Modifier.animateItem().padding(top = MekaSpace.xs).appear(rememberAppearance(4)),
                        onOpen = { id -> haptics.tick(); said = null; ideaSheetId = id },
                        onMore = { haptics.tick(); allIdeas = !allIdeas },
                        onShowAgain = { scope.launch { runCatching { core.moneyIdeasShow() }.getOrNull()?.let(say) } },
                        onAct = { i -> haptics.tick(); ideaStep(i) },
                        onRemind = { id -> haptics.tick(); scope.launch { runCatching { core.moneyIdeaRemind(id) }.getOrNull()?.let(say) } },
                        onNotFor = { id -> haptics.tick(); scope.launch { runCatching { core.moneyIdeaNotFor(id) }.getOrNull()?.let(say) } },
                        looking = obiLooking,
                        onLookAgain = {
                            haptics.tick(); obiLooking = true
                            scope.launch {
                                try { runCatching { core.moneyCheckWords() }.getOrNull()?.let(say) } finally { obiLooking = false }
                            }
                        })
                }
            }
            // Walk-through 2026-12-01 A16: Plan's one gold button, the first of Make it a goal · Use this plan · Start counting.
            val planLead = MoneyPlanLayout.lead(save = v.save != null && has(MoneySection.SAVE), clear = v.clear != null && has(MoneySection.CLEAR))
            // Found and fixing week 10, A1: the two sliders on one page read each other, so neither spends the left-over alone.
            val saveShown = v.save != null && has(MoneySection.SAVE)
            val clearShown = v.clear != null && has(MoneySection.CLEAR)
            val savePlan = v.save?.takeIf { saveShown }?.let { b -> saveWhatIf ?: (b.startPence to MoneySave.view(b.startPence, MoneySave.DEFAULT_MONTHS, 0, b).goalTitle) }
            val clearPlan = v.clear?.takeIf { clearShown }?.let { b -> clearWhatIf ?: b.startPence } ?: 0L
            // Money redesign, Plan (mockup): What if I save… — worked out on this phone as he slides, Make it a goal.
            v.save?.takeIf { has(MoneySection.SAVE) }?.let { b ->
                item(key = "save-head") {
                    MoneyLabel(MoneySave.HEAD,
                        modifier = Modifier.animateItem().padding(top = MekaSpace.m))
                }
                item(key = "save") {
                    MoneySaveCard(b, Modifier.animateItem().appear(rememberAppearance(4)), gold = planLead == MoneyPlanLayout.LEAD_SAVE,
                        cardsPence = clearPlan, onWhatIf = { p, t -> saveWhatIf = p to t },
                        onTick = { haptics.tick() }) { amount, months, rate ->
                        haptics.light()
                        scope.launch { runCatching { core.moneySaveGoal(amount, months, rate) }.getOrNull()?.let(say) }
                    }
                }
            }
            // Money redesign, Plan (mockup): Clear my cards — one amount a month across his cards, worked out here as he slides.
            v.clear?.takeIf { has(MoneySection.CLEAR) }?.let { b ->
                item(key = "clear-head") {
                    MoneyLabel(MoneyClear.HEAD,
                        modifier = Modifier.animateItem().padding(top = MekaSpace.m))
                }
                item(key = "clear") {
                    MoneyClearCard(b, Modifier.animateItem().appear(rememberAppearance(5)), gold = planLead == MoneyPlanLayout.LEAD_CLEAR,
                        savePence = savePlan?.first ?: 0L, saveGoalTitle = savePlan?.second.orEmpty(), onWhatIf = { clearWhatIf = it },
                        onTick = { haptics.tick() }) { pay, order ->
                        scope.launch { runCatching { core.moneyClearGoal(pay, order) }.getOrNull()?.let(say) }
                    }
                }
            }
            // Money redesign, Plan's goals card (mockup): GOALS — each £ goal's progress and pace; a tap opens its sheet.
            v.goals?.takeIf { has(MoneySection.GOALS) }?.let { gv ->
                item(key = "goals-head") {
                    MoneyLabel(gv.head,
                        modifier = Modifier.animateItem().padding(top = MekaSpace.m))
                }
                item(key = "goals") {
                    // Plan's lower half: no £ goal yet → a card with start tiles (Save each month · Clear my cards · Add a £ goal).
                    val empty = MoneyPlanMore.goalsEmpty(gv, hasSave = v.save != null && has(MoneySection.SAVE), hasClear = v.clear != null && has(MoneySection.CLEAR))
                    if (empty != null) {
                        MoneyGoalsEmptyCard(empty, Modifier.animateItem().appear(rememberAppearance(6))) { key ->
                            haptics.tick(); said = null
                            when (key) {
                                MoneyPlanMore.START_SAVE -> scope.launch { scrollToKey(listState, MoneyColumns.scrollKey("save-head", wideNow), reduced) }
                                MoneyPlanMore.START_CLEAR -> scope.launch { scrollToKey(listState, MoneyColumns.scrollKey("clear-head", wideNow), reduced) }
                                else -> addGoalOpen = true
                            }
                        }
                    } else {
                        MoneyGoalsCard(gv, Modifier.animateItem().appear(rememberAppearance(6))) { id -> haptics.tick(); said = null; goalSheetId = id }
                    }
                }
            }
            v.regular?.takeIf { has(MoneySection.REGULAR) }?.let { r ->
                item(key = "regular-head") {
                    Column(Modifier.animateItem().padding(top = MekaSpace.m), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                        MoneyLabel("REGULAR PAYMENTS")
                        Crossfade(r.head, animationSpec = MekaMotion.appear(reduced), label = "money-regular-head") { l ->
                            Text(l, style = MekaType.body, color = Meka.colors.textPrimary)
                        }
                    }
                }
                r.rows.forEach { row ->
                    item(key = "regular-${row.key}") { RegularRow(row, Modifier.animateItem()) }
                }
            }
            // Layout rule (c): Bills says "read-only · not financial advice" once, at its foot; where it's from behind ⓘ.
            if (has(MoneySection.BILLS_FOOT)) item(key = "bills-foot") {
                MoneyTabFoot(Modifier.animateItem()) {
                    haptics.tick(); MoneyTabs.info(MoneyTab.BILLS, v)?.let { info = MoneyInfo(MoneyTabs.INFO_TITLE, it) }
                }
            }
            // Slice 4: the forecast at his pace, with what-ifs on this phone only (this month only).
            v.forecast?.takeIf { has(MoneySection.FORECAST) }?.let { f ->
                item(key = "forecast-head") {
                    MoneyLabel(f.head,
                        modifier = Modifier.animateItem().padding(top = MekaSpace.m))
                }
                f.notReady?.let { n ->
                    // Walk-through 2026-11-22, A22: "A forecast needs two whole months of statements / import a few months…",
                    // breaking at its dot, never "… two whole months / of statements".
                    item(key = "forecast-not-ready") { os.meka.android.designsystem.DotListText(n, style = MekaType.caption,
                        color = Meka.colors.textSecondary, modifier = Modifier.animateItem().testTag("money-forecast-not-ready"), glue = ::moneyShown) }
                }
                // Layout rules on Plan (a), (e): the forecast in one card; the what-ifs behind its What if… row (a sheet).
                if (f.notReady == null) item(key = "forecast") {
                    MoneyCard(Modifier.animateItem().appear(rememberAppearance(4)), tag = "money-forecast-card") {
                        // Plan's lower half: tiles, bars and What if I cut… once there's pay in; the sentences otherwise.
                        val tiles = MoneyPlanMore.forecast(f, forecastSpan, cutPounds)
                        if (tiles != null) {
                            MoneyForecastTilesBlock(tiles, onSpan = { forecastSpan = it }, onCut = { cutPounds = it }, onTick = { haptics.tick() })
                        } else ForecastBlock(f, Modifier)
                        // Week 7 A5: this month so far when it runs ahead of the average month the forecast uses.
                        f.aheadLine?.let { l -> Text(moneyShown(l), style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.testTag("money-forecast-ahead")) }
                        // Spending plans he counts in his forecast, and what they still have to buy.
                        f.plansLine?.let { l -> Text(moneyShown(l), style = MekaType.caption, color = Meka.colors.accent, modifier = Modifier.testTag("money-forecast-plans")) }
                        MoneyLinkRow(MoneyPlanLayout.WHAT_IF_ROW, MoneyPlanLayout.whatIfBrief(f), MoneyPlanLayout.whatIfOn(f), "money-whatif-row") {
                            haptics.tick(); said = null; whatIfOpen = true
                        }
                    }
                }
            }
            // Slice 15: challenges he set himself — no-spend days, fun money for the week, category caps (this month only).
            v.challenges?.takeIf { has(MoneySection.CHALLENGES) }?.let { ch ->
                item(key = "challenges-head") {
                    MoneyLabel(ch.head,
                        modifier = Modifier.animateItem().padding(top = MekaSpace.m))
                }
                // Layout rules on Plan (a), (e): the challenges in one card; fun money and caps are set in a sheet.
                item(key = "challenges") {
                    MoneyCard(Modifier.animateItem().appear(rememberAppearance(4)), tag = "money-challenges-card") {
                        // Plan's lower half, slice 2: No-spend days and Fun money as two tiles, then the caps and Cap a category ›.
                        MoneyChallengeTilesBlock(MoneyPlanMore.challengeTiles(ch),
                            onNoSpend = { on -> haptics.tick(); scope.launch { runCatching { core.moneyNoSpend(on) }.getOrNull()?.let(say) } },
                            onFun = { pounds, chosen ->
                                haptics.tick()
                                scope.launch {
                                    runCatching { if (chosen) core.moneyChallengeRemove(MoneyChallenges.FUN_KEY) else core.moneyFunMoney(MoneyPlanMore.funText(pounds)) }
                                        .getOrNull()?.let(say)
                                }
                            },
                            onCap = { haptics.tick(); said = null; setChallengeOpen = true },
                            gold = planLead == MoneyPlanLayout.LEAD_COUNT)
                        ch.caps.forEach { ChallengeBar(it) { key -> scope.launch { runCatching { core.moneyChallengeRemove(key) }.getOrNull()?.let(say) } } }
                        ch.throughLine?.let { Text(moneyShown(it), style = MekaType.caption, color = Meka.colors.textTertiary) }
                    }
                }
            }
            // Slice 17: PAYING ABROAD — which accounts charged foreign fees, and the one to use (Plan).
            v.travel?.takeIf { has(MoneySection.TRAVEL) }?.let { tv ->
                item(key = "travel-head") {
                    MoneyLabel(if (tv.rows.isNotEmpty()) MoneyPlanMore.ABROAD_HEAD else tv.head,
                        modifier = Modifier.animateItem().padding(top = MekaSpace.m))
                }
                item(key = "travel") {
                    MoneyCard(Modifier.animateItem().appear(rememberAppearance(4)), tag = "money-travel-card") {
                        // Plan's lower half, slice 2: the year's fees as a tile, a bar per account, the payments behind it.
                        val at = MoneyPlanMore.abroadTiles(tv)
                        if (at != null) MoneyAbroadTilesBlock(at, onTick = { haptics.tick() }) else TravelBlock(tv, Modifier)
                    }
                }
            }
            // Layout rule (c): Plan says "read-only · not financial advice" once, at its foot; how each part is worked
            // out behind ⓘ.
            // Spending plans (slice 1, approved design SpendPlan.dc.html): one row opening the page over Money.
            if (tab == MoneyTab.PLAN) item(key = "spend-plans") {
                MoneyCard(Modifier.animateItem().padding(top = MekaSpace.m).appear(rememberAppearance(4)), tag = "money-spend-plans-card") {
                    MoneyLinkRow(os.meka.core.domain.SpendPlanRules.TITLE, plans.rowLine, plans.rowLit, "money-spend-plans-row") {
                        haptics.tick(); said = null; plansOpen = true
                    }
                }
            }
            if (has(MoneySection.PLAN_FOOT)) item(key = "plan-foot") {
                MoneyTabFoot(Modifier.animateItem()) {
                    haptics.tick(); MoneyTabs.info(MoneyTab.PLAN, v)?.let { info = MoneyInfo(MoneyTabs.INFO_TITLE, it) }
                }
            }
            if (has(MoneySection.CATEGORIES) && ringSp != null) {
                item(key = "cats-head") {
                    // As the mockup: Categories · Needs vs wants on the row over the rows, with "All N ›" (MoneyHeader).
                    if (MoneyHeader.chipsInHead(sp)) {
                        Row(Modifier.fillMaxWidth().animateItem().padding(top = MekaSpace.xs), verticalAlignment = Alignment.CenterVertically) {
                            MoneyViewChips(needsView, Modifier.weight(1f).appear(rememberAppearance(3))) { on ->
                                if (on != needsView) { haptics.tick(); needsView = on; focus = null }
                            }
                            MoneySpending.allLabel(ringSp.rows.size, allCats)?.let { l ->
                                // A19: the chips' row is padded xs at its top, so "All N ›" takes the same top
                                // padding and its centre sits on the chips' centre, not xs/2 above it.
                                Text(l, style = MekaType.caption, color = spendInk(SpendingGold.LINK_IS_GOLD),
                                    modifier = Modifier.padding(top = MekaSpace.xs).semantics { litGold = SpendingGold.LINK_IS_GOLD }.testTag("money-cats-all")
                                        .clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button) { allCats = !allCats }.minTouch()
                                        .padding(horizontal = MekaSpace.xs))
                            }
                        }
                    } else {
                        MoneyHeadWithLink("WHERE IT WENT", MoneySpending.allLabel(ringSp.rows.size, allCats), Modifier.animateItem()) { allCats = !allCats }
                    }
                }
                // Layout rule (a): the category rows sit in one card under their label.
                item(key = "spend-card") {
                    MoneyCard(Modifier.animateItem().appear(rememberAppearance(4)), tag = "money-spend-card") {
                        MoneySpending.shownRows(ringSp, allCats).forEach { r ->
                            key(r.key) {
                                MoneySpendRowView(r, picked = focus == r.key) {
                                    haptics.tick(); focus = if (focus == r.key) null else r.key
                                }
                            }
                        }
                    }
                }
            }
            // Money review: "52 payments without a category · Sort them" under the rows opens the quick sorter.
            m.unsorted?.takeIf { has(MoneySection.UNSORTED) }?.let { u ->
                item(key = "unsorted") {
                    MoneyUnsortedRow(u, SpendingGold.sortIsGold(m), Modifier.animateItem().appear(rememberAppearance(5))) {
                        haptics.tick(); said = null; sortSkipped = emptySet(); sortDone = emptySet(); sorting = true
                    }
                }
            }
            if (has(MoneySection.CATEGORIES) && sp == null) {
                item(key = "cats-head") {
                    MoneyLabel("BY CATEGORY",
                        modifier = Modifier.animateItem().padding(top = MekaSpace.m))
                }
                m.categories.forEachIndexed { i, c ->
                    item(key = "cat-${c.key}") { CategoryRow(c, Modifier.animateItem().appear(rememberAppearance(4 + i))) }
                }
            }
            if (has(MoneySection.PAYMENTS) && sp != null && !allPays) {
                item(key = "latest-head") {
                    MoneyHeadWithLink(MoneySpending.LATEST_HEAD, sp.seeAll, Modifier.animateItem()) { allPays = true }
                }
                // Layout rule (a): the latest payments, by day, in one card.
                item(key = "latest-card") {
                    MoneyCard(Modifier.animateItem().appear(rememberAppearance(5)), tag = "money-latest-card") {
                        sp.latest.forEach { d ->
                            key(d.label) {
                                MoneyDayHead(d)
                                d.rows.forEach { t ->
                                    key(t.id) {
                                        TxnRow(t, Modifier, chip = MoneySpending.txnIcon(sp, t.category) to MoneySpending.txnTone(sp, t.category), showDay = false,
                                            onOpen = { openSheet(t.id) })
                                    }
                                }
                            }
                        }
                    }
                }
            }
            if (has(MoneySection.PAYMENTS) && (sp == null || allPays)) {
                if (sp != null) item(key = "latest-only") {
                    MoneyHeadWithLink("ALL PAYMENTS THIS MONTH", MoneySpending.SEE_ALL_CLOSE, Modifier.animateItem()) { allPays = false }
                }
                item(key = "txns-head") {
                    MoneyLabel("PAYMENTS · TAP ONE TO CHANGE ITS CATEGORY",
                        modifier = Modifier.animateItem().padding(top = MekaSpace.m))
                }
                m.receiptsLine?.let { l ->
                    item(key = "txns-receipts") {
                        Text(moneyShown(l), style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.animateItem())
                    }
                }
                m.txns.forEach { t ->
                    item(key = "txn-${t.id}") {
                        TxnRow(t, Modifier.animateItem(), chip = sp?.let { MoneySpending.txnIcon(it, t.category) to MoneySpending.txnTone(it, t.category) },
                            onOpen = { openSheet(t.id) })
                    }
                }
                if (m.more > 0) {
                    item(key = "txns-more") {
                        Text("and ${m.more} more this month", style = MekaType.caption, color = Meka.colors.textTertiary, modifier = Modifier.animateItem())
                    }
                }
            }
            // Layout rule (c): Spending says "read-only · not financial advice" once, here, with where it's from behind ⓘ.
            if (has(MoneySection.SPEND_FOOT)) item(key = "spend-foot") {
                MoneyTabFoot(Modifier.animateItem()) {
                    haptics.tick(); MoneyTabs.info(MoneyTab.SPENDING, v)?.let { info = MoneyInfo(MoneyTabs.INFO_TITLE, it) }
                }
            }
        }
        // Slice 8: net worth (Accounts).
        v.worth?.takeIf { has(MoneySection.WORTH) }?.let { w ->
            // Layout rules on Accounts (a), (c): net worth in one card; where it's from behind the tab's foot ⓘ. Mockup
            // check item 7: the card is the mockup's total card, its label ("Across 6 accounts and trading") inside.
            item(key = "worth") {
                MoneyCard(Modifier.animateItem().padding(top = MekaSpace.m).appear(rememberAppearance(4)), tag = "money-worth-card") {
                    WorthBlock(w, Modifier, onOther = { haptics.tick(); said = null; otherSheet = true })
                }
            }
        }
        // Money review (Meka 2026-10-26 22:12), Accounts: one clean list under net worth, each row opening its sheet.
        if (has(MoneySection.ACCOUNTS)) {
            item(key = "accounts-head") {
                MoneyLabel(MoneyAccountList.HEAD,
                    modifier = Modifier.animateItem().padding(top = MekaSpace.m))
            }
            item(key = "accounts") {
                MoneyAccountsCard(MoneyAccountList.items(v), Modifier.animateItem().appear(rememberAppearance(4))) { row ->
                    haptics.tick()
                    if (row.opens) { said = null; accountSheetId = row.id }
                    else { tab = MoneyTab.TRADING }
                }
            }
        }
        // Slice 18: the year in review — last year, open, in January; this year so far, folded, after. Money review
        // (Meka 2026-10-26 22:12): it lives on Accounts, under net worth, not on Spending.
        v.year?.takeIf { has(MoneySection.YEAR) }?.let { yv ->
            item(key = "year-head") {
                MoneyLabel(yv.head,
                    modifier = Modifier.animateItem().padding(top = MekaSpace.m))
            }
            // Layout rules on Accounts (a), (c): the year in one card; what it covers behind the tab's foot ⓘ.
            item(key = "year") {
                MoneyCard(Modifier.animateItem().appear(rememberAppearance(4)), tag = "money-year-card") {
                    YearBlock(yv, Modifier, onToggle = { haptics.tick() })
                }
            }
        }
        // Slice 3: YOUR CATEGORIES, the ones he made, each opening its sheet (Accounts).
        if (has(MoneySection.OWN_CATEGORIES)) {
            item(key = "own-head") {
                MoneyLabel(MoneyOwnCategories.HEAD,
                    modifier = Modifier.animateItem().padding(top = MekaSpace.m))
            }
            item(key = "own") {
                OwnCategoriesCard(v.ownRows, Modifier.animateItem().appear(rememberAppearance(4))) { id -> haptics.tick(); said = null; ownSheetId = id }
            }
        }
        // Accounts' rest (mockup): Side hustle and tax, Shared with his partner, and Import, export and delete as one card
        // of rows, each opening its sheet; what sat open on the page lives in those sheets now.
        // Nothing imported: Accounts' empty card (at the top of the tab) says it and how, once; Import is the row below.
        if (has(MoneySection.MORE)) {
            item(key = "more-head") {
                MoneyLabel(MoneyMore.HEAD,
                    modifier = Modifier.animateItem().padding(top = MekaSpace.m))
            }
            item(key = "more") {
                MoneyMoreCard(MoneyMore.rows(v), Modifier.animateItem().appear(rememberAppearance(4))) { kind ->
                    haptics.tick(); said = null
                    if (kind == MoneyMoreKind.DATA) account = ""
                    moreSheet = kind
                }
            }
        }
        item(key = "said") {
            val c by animateColorAsState(refusedInk(said?.refused == true), MekaMotion.appear(reduced), label = "money-said")
            Crossfade(said, animationSpec = MekaMotion.appear(reduced), label = "money-said-line") { s ->
                if (s != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                    Text(moneyShown(s.line), style = MekaType.caption, color = c, modifier = Modifier.weight(1f))
                    s.undo?.let { u ->
                        UndoPill(Modifier.semantics { litGold = SpendingGold.LINK_IS_GOLD }, ink = spendInk(SpendingGold.LINK_IS_GOLD)) {
                            scope.launch {
                                runCatching { core.undoMoneyCategory(u) }
                                haptics.light()
                                said = null
                            }
                        }
                    }
                }
            }
        }
        // Layout rule (c): Accounts says "read-only · not financial advice" once, at its foot; where the accounts, banks,
        // net worth and the year come from behind ⓘ.
        if (has(MoneySection.FOOT)) item(key = "foot") {
            MoneyTabFoot(Modifier.animateItem()) {
                haptics.tick(); MoneyTabs.info(MoneyTab.ACCOUNTS, v)?.let { info = MoneyInfo(MoneyTabs.INFO_TITLE, it) }
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val wide = MoneyColumns.wide(maxWidth.value.toInt())
    SideEffect { wideNow = wide }
    LazyColumn(
        Modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(MekaSpace.gutter),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) { moneyList(body, wide, flow) }
    // Spending plans: slides in from the right over Money (the pane's push), and goes when Money locks.
    androidx.compose.animation.AnimatedVisibility(
        visible = plansOpen && !v.locked,
        enter = if (reduced) androidx.compose.animation.fadeIn() else androidx.compose.animation.slideInHorizontally(MekaMotion.expand(false)) { w -> w / 3 } + androidx.compose.animation.fadeIn(),
        exit = if (reduced) androidx.compose.animation.fadeOut() else androidx.compose.animation.slideOutHorizontally(MekaMotion.expand(false)) { w -> w / 3 } + androidx.compose.animation.fadeOut(),
    ) {
        SpendPlansPage(core, onBack = { plansOpen = false })
    }
    PaymentSheet(
        row = sheetRow, order = v.categoryOrder, said = said,
        onCategory = { key -> sheetRow?.let { t -> payTap(InstantPaymentRules.categoryTap(t.id, key)) { core.setMoneyCategory(t.id, key) } } },
        onMark = { mark, on ->
            sheetRow?.let { t ->
                when (mark) {
                    MoneySheetMark.PAYMENT_SHARED -> payTap(InstantPaymentRules.sharedTap(t.id, on)) { core.moneySharedTxn(t.id, on) }
                    MoneySheetMark.PAYEE_SHARED -> payTap(InstantPaymentRules.alwaysTap(t.id, on)) { core.moneySharedMerchant(t.id, on) }
                    MoneySheetMark.SIDE_HUSTLE -> payTap(InstantPaymentRules.businessTap(t.id, on)) { core.moneyBusinessMerchant(t.id, on) }
                    MoneySheetMark.NEED -> payTap(InstantPaymentRules.needTap(t.id, on)) { core.moneyNeedMerchant(t.id, on) }
                }
            }
        },
        onUndo = { u -> scope.launch { runCatching { core.undoMoneyCategory(u) }; haptics.light(); said = null } },
        onClose = { sheetId = null },
        own = v.ownCategories,
        onNewCategory = { name, tone, icon ->
            sheetRow?.let { t -> scope.launch { runCatching { core.addMoneyCategory(name, tone, icon.name, t.id) }.getOrNull()?.let(say) } }
        },
    )
    // Money review: the quick sorter — the payment sheet on one payee at a time; a pick moves the payee and the next
    // comes up in the same frame, Skip leaves one for later, and the last one says All sorted.
    val sortV = v.month?.unsorted
    val sortItem = if (sorting) MoneySorter.current(sortV, sortSkipped, sortDone) else null
    val sortLeft = MoneySorter.left(sortV, sortSkipped, sortDone)
    // The last payee sorted (or skipped): the sorter closes and says so.
    LaunchedEffect(sorting, sortItem == null) {
        if (sorting && sortItem == null) { sorting = false; said = MoneySaved(MoneySorter.doneLine(sortSkipped.count { k -> sortV?.items?.any { it.key == k } == true })) }
    }
    PaymentSheet(
        row = sortItem?.row, order = v.categoryOrder, said = said,
        onCategory = { key ->
            sortItem?.let { it ->
                haptics.light()
                sortDone = sortDone + it.key
                scope.launch {
                    val r = runCatching { core.setMoneyCategory(it.row.id, key) }.getOrNull()
                    if (r == null || r.refused) sortDone = sortDone - it.key
                    r?.let(say)
                }
            }
        },
        onMark = { _, _ -> },
        onUndo = { u -> scope.launch { runCatching { core.undoMoneyCategory(u) }; haptics.light(); said = null; sortDone = emptySet() } },
        onClose = { sorting = false },
        own = v.ownCategories,
        onNewCategory = { name, tone, icon ->
            sortItem?.let { it ->
                sortDone = sortDone + it.key
                scope.launch { runCatching { core.addMoneyCategory(name, tone, icon.name, it.row.id) }.getOrNull()?.let(say) }
            }
        },
        sort = sortItem?.let { MoneySortHead(MoneySorter.head(sortLeft), it.line, MoneySorter.spoken(it, sortLeft)) },
        onSkip = { sortItem?.let { haptics.tick(); sortSkipped = sortSkipped + it.key } },
    )
    OwnCategorySheet(
        row = ownRow, own = v.ownCategories, said = said,
        onSave = { name, tone, icon -> ownRow?.let { o -> scope.launch { runCatching { core.editMoneyCategory(o.id, name, tone, icon.name) }.getOrNull()?.let(say) } } },
        onHide = { on -> ownRow?.let { o -> haptics.tick(); scope.launch { runCatching { core.hideMoneyCategory(o.id, on) }.getOrNull()?.let(say) } } },
        onMerge = { key -> ownRow?.let { o -> ownSheetId = null; scope.launch { runCatching { core.mergeMoneyCategory(o.id, key) }.getOrNull()?.let(say) } } },
        onDelete = { ownRow?.let { o -> ownSheetId = null; scope.launch { runCatching { core.deleteMoneyCategory(o.id) }.getOrNull()?.let(say) } } },
        onUndo = { u -> scope.launch { runCatching { core.undoMoneyCategory(u) }; haptics.light(); said = null } },
        onClose = { ownSheetId = null },
        onCap = { text -> ownRow?.let { o -> haptics.tick(); scope.launch { runCatching { core.capMoneyCategory(o.id, text) }.getOrNull()?.let(say) } } },
        onAsk = { said = null },
    )
    MoneyDetailSheet(cardRow, title = { it.name }, tag = "money-card-sheet", done = MoneyCards.DONE, onClose = { cardSheetId = null },
        doneGold = MoneyBillsGold.DONE_IS_GOLD) { c ->
        CardDetails(c, said,
            onPaid = { scope.launch { runCatching { core.moneyCardPaid(c.id) }.getOrNull()?.let(say) } },
            onField = { field, text -> scope.launch { runCatching { core.moneyCardField(c.id, field, text) }.getOrNull()?.let(say) } },
            onKind = { card, charge ->
                if (!card) cardSheetId = null
                scope.launch { runCatching { core.moneyCardKind(c.id, card, charge) }.getOrNull()?.let(say) }
            })
    }
    // Money review, Accounts: an account's sheet — its balance, It's a card, Side hustle account, Import and Remove.
    MoneyDetailSheet(accountSheet, title = { it.title }, tag = "money-account-sheet", done = MoneyAccountList.DONE, onClose = { accountSheetId = null },
        doneGold = MoneyAccountsGold.SHEET_DONE_IS_GOLD) { a ->
        MoneyAccountDetails(a, busy,
            onBalance = { text -> scope.launch { runCatching { core.moneyBalance(a.id, text) }.getOrNull()?.let(say) } },
            onCard = { on -> haptics.tick(); scope.launch { runCatching { core.moneyCardKind(a.id, on, charge = false) }.getOrNull()?.let(say) } },
            onSideHustle = { on -> haptics.tick(); scope.launch { runCatching { core.moneyBusinessAccount(a.id, on) }.getOrNull()?.let(say) } },
            onImport = {
                account = v.accounts.firstOrNull { it.id == a.id }?.name ?: a.title
                pick.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream"))
            },
            onRemove = {
                accountSheetId = null
                scope.launch { runCatching { core.removeMoneyAccount(a.id) }.getOrNull()?.let(say) }
            },
            onRename = { text -> haptics.tick(); scope.launch { runCatching { core.renameMoneyAccount(a.id, text) }.getOrNull()?.let(say) } })
        SheetSaid(said)
    }
    // Accounts' rest: the MORE card's sheets — the side hustle's tax year, the shared costs, and Import, export and delete
    // (the field and file picker for a statement, Export all payments, and Delete all money data, which asks first).
    val moreOpen = moreSheet?.takeIf { k ->
        when (k) { MoneyMoreKind.SIDE_HUSTLE -> v.business != null; MoneyMoreKind.SHARED_COSTS -> v.shared != null; MoneyMoreKind.DATA -> true }
    }
    MoneyDetailSheet(moreOpen, title = { MoneyMore.title(it, v) }, tag = "money-more-sheet", done = MoneyMore.DONE, onClose = { moreSheet = null },
        // (As it leaves, moreOpen is null: Done keeps the look it had.)
        doneGold = if (moreOpen == null || moreOpen == MoneyMoreKind.DATA) MoneyDataGold.doneIsGold(account, busy) else MoneyMoreGold.DONE_IS_GOLD) { kind ->
        when (kind) {
            MoneyMoreKind.SIDE_HUSTLE -> v.business?.let { b ->
                BusinessBlock(b, Modifier,
                    onSetAside = { key -> haptics.tick(); scope.launch { runCatching { core.moneySetAside(key) }.getOrNull()?.let(say) } },
                    onExport = exportBusiness,
                    onBusinessTxn = { txnId -> haptics.tick(); scope.launch { runCatching { core.moneyBusinessMerchant(txnId, true) }.getOrNull()?.let(say) } },
                    onInfo = { haptics.tick(); info = MoneyInfo(MoneyBusiness.INFO_TITLE, b.info) })
            }
            MoneyMoreKind.SHARED_COSTS -> v.shared?.let { sh ->
                SharedBlock(sh, Modifier,
                    onShare = { key -> haptics.tick(); scope.launch { runCatching { core.moneySharedShare(key) }.getOrNull()?.let(say) } },
                    onAdd = { text -> scope.launch { runCatching { core.moneySharedAdd(text) }.getOrNull()?.let(say) } },
                    onRemove = { id -> scope.launch { runCatching { core.moneySharedRemove(id) }.getOrNull()?.let(say) } },
                    onSettle = { scope.launch { runCatching { core.moneySharedSettle() }.getOrNull()?.let(say) } },
                    onInfo = { haptics.tick(); info = MoneyInfo(MoneyShared.INFO_TITLE, sh.info) })
            }
            MoneyMoreKind.DATA -> MoneyDataDetails(
                account = account, busy = busy,
                canDelete = v.accounts.isNotEmpty() || v.worth?.rows?.any { it.removable } == true,
                connectLater = v.bank == null,
                onAccount = { account = it },
                onPick = {
                    if (account.isBlank()) say(MoneySaved(MoneyRules.NO_ACCOUNT, refused = true))
                    else pick.launch(arrayOf("text/*", "application/csv", "application/vnd.ms-excel", "application/octet-stream"))
                },
                onExport = { haptics.tick(); exportAll() },
                onDeleteAll = {
                    moreSheet = null
                    scope.launch { runCatching { core.deleteAllMoney() }.getOrNull()?.let(say) }
                })
        }
        SheetSaid(said)
    }
    // Plan's goals card: a goal's sheet — where it stands, its pace and which account's balance it follows.
    MoneyDetailSheet(goalOpen, title = { it.title }, tag = "money-goal-sheet", done = MoneyGoals.DONE, onClose = { goalSheetId = null },
        doneGold = MoneyGoalSheetGold.DONE_IS_GOLD) { r ->
        v.goals?.let { gv ->
            MoneyGoalDetails(r, gv) { accountId ->
                haptics.tick()
                scope.launch { runCatching { core.moneyGoalFollow(r.id, accountId) }.getOrNull()?.let(say) }
            }
        }
        SheetSaid(said)
    }
    // Layout rules on Bills: a refund's sheet, its full line and Close it or the chase to copy (he sends it himself).
    MoneyDetailSheet(refundOpen, title = { it.name }, tag = "money-refund-sheet", done = MoneyCards.DONE, onClose = { refundSheetId = null },
        doneGold = MoneyBillsGold.DONE_IS_GOLD) { r ->
        RefundCard(r, Modifier,
            onClose = { scope.launch { runCatching { core.moneyRefundClose(r.id) }.getOrNull()?.let(say) } },
            onCopy = { chase ->
                val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                cm?.setPrimaryClip(android.content.ClipData.newPlainText("Refund chase", chase))
                scope.launch { runCatching { core.moneyRefundChased(r.id) }.getOrNull()?.let(say) }
            })
        v.refunds?.foot?.let { f -> Text(moneyShown(f), style = MekaType.caption, color = Meka.colors.textTertiary) }
        SheetSaid(said)
    }
    // Obi's money check: an idea's sheet — why, the payments behind it, its step, Remind me and Not for me.
    MoneyDetailSheet(ideaOpen, title = { MoneyCheck.SHEET }, tag = "money-idea-sheet", done = MoneyCards.DONE, onClose = { ideaSheetId = null }) { i ->
        MoneyIdeaDetails(i,
            onAct = {
                haptics.tick()
                ideaSheetId = null
                ideaStep(i)
            },
            // The sheet closes with the idea (walk-through A4): left open, Show them again brought it back on top of the page.
            onRemind = { ideaSheetId = null; scope.launch { runCatching { core.moneyIdeaRemind(i.id) }.getOrNull()?.let(say) } },
            onNotFor = { ideaSheetId = null; scope.launch { runCatching { core.moneyIdeaNotFor(i.id) }.getOrNull()?.let(say) } })
        SheetSaid(said)
    }
    // Layout rules on Plan (e): the forecast's what-ifs (cuts, trading at its pace, extra a month) in a sheet.
    MoneyDetailSheet(v.forecast?.takeIf { whatIfOpen && MoneyPlanLayout.hasWhatIf(it) }, title = { MoneyPlanLayout.WHAT_IF_SHEET },
        tag = "money-whatif-sheet", done = MoneyCards.DONE, onClose = { whatIfOpen = false }) { f ->
        WhatIfBlock(f,
            onCut = { key -> haptics.tick(); scope.launch { runCatching { core.moneyForecastCut(key) } } },
            onExtra = { text -> scope.launch { runCatching { core.moneyForecastExtra(text) }.getOrNull()?.let(say) } })
        SheetSaid(said)
    }
    // Plan's lower half: Goals' empty card → Add a £ goal (what for, how much).
    MoneyDetailSheet(v.goals?.takeIf { addGoalOpen }, title = { MoneyPlanMore.ADD_SHEET },
        tag = "money-add-goal-sheet", done = MoneyPlanMore.CANCEL, onClose = { addGoalOpen = false }, quietDone = true) { _ ->
        MoneyAddGoalFields { name, amount ->
            haptics.light()
            scope.launch {
                runCatching { core.moneyAddGoal(name, amount) }.getOrNull()?.let { r -> say(r); if (!r.refused) addGoalOpen = false }
            }
        }
        SheetSaid(said)
    }
    // Layout rules on Plan (e): set fun money for the week or a category cap in a sheet.
    MoneyDetailSheet(v.challenges?.takeIf { setChallengeOpen }, title = { MoneyPlanLayout.SET_CHALLENGE_SHEET },
        tag = "money-set-challenge-sheet", done = MoneyCards.DONE, onClose = { setChallengeOpen = false }) { ch ->
        SetChallengeFields(ch,
            onFun = { text -> scope.launch { runCatching { core.moneyFunMoney(text) }.getOrNull()?.let(say) } },
            onCap = { text -> scope.launch { runCatching { core.moneyCap(text) }.getOrNull()?.let(say) } })
        SheetSaid(said)
    }
    // Layout rule (c): what an ⓘ says (the month in review's sentences, where Spending's numbers came from).
    MoneyDetailSheet(info, title = { it.title }, tag = "money-info-sheet", done = MoneyTabs.INFO_DONE, onClose = { info = null }) { i ->
        MoneyInfoLines(i)
    }
    // Trading's add-an-address sheet (layout rule (e)): the field and the line that it's the public address only.
    MoneyDetailSheet(v.trading?.takeIf { addressSheet }, title = { MoneyTradingLayout.ADD_SHEET }, tag = "money-address-sheet",
        done = MoneyTradingLayout.ADD_DONE, onClose = { addressSheet = false }) { _ ->
        TradingAddressFields(onAdd = { text -> scope.launch { runCatching { core.tradingWalletAdd(text) }.getOrNull()?.let(say) } })
        SheetSaid(said)
    }
    // Trading's ALERTS sheet (README item 5): the sentence and each alert's choices, as the card had them.
    MoneyDetailSheet(v.trading?.alerts?.takeIf { alertsSheet }, title = { TradingTiles.ALERTS_SHEET }, tag = "money-alerts-sheet",
        done = TradingTiles.ALERTS_DONE, onClose = { alertsSheet = false }) { a ->
        AlertsBlock(a) { kind, key ->
            haptics.tick()
            scope.launch { runCatching { core.setTradingAlert(kind, key) }.getOrNull()?.let { say(MoneySaved(it)) } }
        }
        SheetSaid(said)
    }
    // Net worth's typed things: each with Remove (Undo in the said line), and the field to add or update one.
    MoneyDetailSheet(otherOpen, title = { MoneyWorthOther.TITLE }, tag = "money-other-sheet", done = MoneyWorthOther.DONE, onClose = { otherSheet = false },
        doneGold = MoneyMoreGold.DONE_IS_GOLD) { w ->
        WorthOtherDetails(w,
            onAdd = { text -> scope.launch { runCatching { core.moneyWorthAdd(text) }.getOrNull()?.let(say) } },
            onRemove = { id -> haptics.tick(); scope.launch { runCatching { core.moneyWorthRemove(id) }.getOrNull()?.let(say) } })
        SheetSaid(said)
    }
    // Ask Obi: Obi · money, answered on the device; an answer's buttons make the goal, use the cards plan or show Plan.
    MoneyDetailSheet(MoneyChat.HEAD.takeIf { chatOpen }, title = { it }, tag = "money-chat-sheet", done = MoneyChat.DONE, onClose = { chatOpen = false; chatListen = false },
        footLine = MoneyChat.FOOT, doneGold = MoneyChatGold.doneIsGold(chatTurns)) { _ ->
        MoneyChatContent(chatTurns, chatTry, chatWorking, listenNow = chatListen, onListenTaken = { chatListen = false },
            onAsk = { q ->
                if (!chatWorking) {
                    haptics.tick(); said = null; chatWorking = true
                    scope.launch {
                        val t = runCatching { core.moneyChat(q) }.getOrNull()
                        chatWorking = false
                        if (t != null) { if (t.refused) haptics.tick() else haptics.light(); chatTurns = MoneyChat.add(chatTurns, t) }
                    }
                }
            },
            onAction = { a ->
                haptics.tick()
                when (a.kind) {
                    MoneyChat.ACT_GOAL -> scope.launch { runCatching { core.moneyChatGoal(a.amountPence, a.months) }.getOrNull()?.let(say) }
                    MoneyChat.ACT_CLEAR -> scope.launch { runCatching { core.moneyClearGoal(a.amountPence, a.order) }.getOrNull()?.let(say) }
                    else -> {
                        chatOpen = false
                        tab = MoneyTab.PLAN
                        MoneyTabs.stepOnPick(MoneyTab.PLAN, v)?.let { step -> scope.launch { runCatching { core.moneyStep(step) } } }
                    }
                }
            })
        SheetSaid(said)
    }
    MoneyDetailSheet(paydayOpen, title = { it.head.lowercase().replaceFirstChar { ch -> ch.uppercase() } }, tag = "money-payday-sheet",
        done = MoneyPayday.DONE, onClose = { paydaySheet = false }, doneGold = MoneyBillsGold.DONE_IS_GOLD) { p ->
        PaydayBlock(p, Modifier, withRows = MoneyTabs.paydayRows(v)) { text ->
            val id = p.account ?: return@PaydayBlock
            scope.launch { runCatching { core.moneyBalance(id, text) }.getOrNull()?.let(say) }
        }
        SheetSaid(said)
    }
    }
}

/** Spending (week 8, A15, [SpendingGold]): the page's strong ink; gold is for the tab's lead, Sort them. */
@Composable
internal fun spendInk(gold: Boolean) = if (gold) Meka.colors.accent else Meka.colors.textPrimary

/** Spending: over usual or worth a look, in Money's amber as Trading's warnings are, never gold; [quiet] when it isn't. */
@Composable
internal fun spendWarning(lit: Boolean, quiet: androidx.compose.ui.graphics.Color = Meka.colors.textSecondary) =
    when { !lit -> quiet; SpendingGold.WARNING_IS_GOLD -> Meka.colors.accent; else -> Meka.colors.money3 }

/** The More sheets and a cap's bar (week 8, A15, [MoneyMoreGold]): what needs a look in Money's amber, never gold; else [quiet]. */
@Composable
internal fun moreWarning(lit: Boolean, quiet: androidx.compose.ui.graphics.Color = Meka.colors.textSecondary) =
    when { !lit -> quiet; MoneyMoreGold.WARNING_IS_GOLD -> Meka.colors.accent; else -> Meka.colors.money3 }

/** Trading (week 8, A15, [TradingGold]): a gain in the page's strong ink, its "+" says it; gold is for the tab's lead. */
@Composable
private fun gainInk(up: Boolean?) = if (up == true && TradingGold.GAIN_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary

/** Trading: a warning (near liquidation, an address not read) in Money's amber, never gold. */
@Composable
private fun warningInk(lit: Boolean) = when { !lit -> Meka.colors.textSecondary; TradingGold.WARNING_IS_GOLD -> Meka.colors.accent; else -> Meka.colors.money3 }

/** What a Money field answered: a refusal in the strong ink, anything else grey. */
@Composable
internal fun refusedInk(refused: Boolean) = when { !refused -> Meka.colors.textSecondary; TradingGold.REFUSED_IS_GOLD -> Meka.colors.accent; else -> Meka.colors.textPrimary }

/** A sheet's own "said" line (the page's is under the dim): what the last write did, in the strong ink when refused. */
@Composable
private fun SheetSaid(said: MoneySaved?) {
    val reduced = Meka.reducedMotion
    Crossfade(said, animationSpec = MekaMotion.appear(reduced), label = "money-sheet-said") { s ->
        if (s != null) Text(moneyShown(s.line), style = MekaType.caption, color = refusedInk(s.refused),
            modifier = Modifier.testTag("money-sheet-said"))
    }
}

/**
 * Money redesign (B), slice 1 (mockup v4, approved 2026-10-25): the five tabs as pills on one row that scrolls sideways
 * if the screen is narrow. The chosen one is lit (raised fill, strong-ink label) and blends there on the appear spring; a tap
 * gives a tick haptic. Each pill is a tab for a screen reader ("Bills tab, selected") with a 48 dp target.
 */
@Composable
internal fun MoneyTabPills(chosen: MoneyTab, modifier: Modifier = Modifier, onPick: (MoneyTab) -> Unit) {
    val haptics = rememberMekaHaptics()
    val reduced = Meka.reducedMotion
    // As the mockup: the row runs to the screen's edges (past the page's gutter, which it keeps as its own padding), so a
    // pill that doesn't fit slides off the edge instead of being cut inside the margin.
    // Walk-through 2026-11-02, A14: when the row overflows, the pills' padding is nudged so the screen's edge cuts a
    // pill part way (a peek), never right at a pill's end where it read as touching the edge.
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val labelStyle = MekaType.metaStrong
    val density = androidx.compose.ui.platform.LocalDensity.current
    androidx.compose.foundation.layout.BoxWithConstraints(modifier.fillMaxWidth()) {
    val widths = remember(labelStyle, density) {
        MoneyTabs.ALL.map { t -> with(density) { measurer.measure(t.label, labelStyle, maxLines = 1).size.width.toDp().value } }
    }
    val viewport = maxWidth.value + 2 * MekaSpace.gutter.value
    val pad = remember(widths, viewport) {
        TabPeekRules.padding(widths, start = MekaSpace.gutter.value, gap = MekaSpace.xs.value, viewport = viewport, base = MekaSpace.m.value).dp
    }
    // Walk-through 2026-11-08, A25: the row scrolls so the open tab is always whole in view (it opened on Accounts cut
    // to "Ac" at the cover's edge). The first placing jumps there; a later pick glides on the appear spring.
    val scroll = rememberScrollState()
    var placed by remember { mutableStateOf(false) }
    LaunchedEffect(chosen, pad, viewport) {
        val target = with(density) {
            TabPeekRules.scrollTo(widths, MekaSpace.gutter.value, MekaSpace.xs.value, viewport, pad.value,
                MoneyTabs.ALL.indexOf(chosen), scroll.value.toDp().value).dp.roundToPx()
        }
        if (!placed || reduced) scroll.scrollTo(target) else scroll.animateScrollTo(target, MekaMotion.appear(reduced))
        placed = true
    }
    Row(
        Modifier.fillMaxWidth().bleed(MekaSpace.gutter).horizontalScroll(scroll).selectableGroup()
            .padding(horizontal = MekaSpace.gutter),
        horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MoneyTabs.ALL.forEach { t ->
            val lit = t == chosen
            // Week 10 A9 (g04 6, g05 4): the chosen pill is the raised fill with its label in the strong ink, as Lists'
            // tabs, so the tab's own lead is its one gold thing (MoneyTabGold); every label semibold.
            val fill by animateColorAsState(if (lit) (if (MoneyTabGold.TAB_IS_GOLD) Meka.colors.accent.copy(alpha = 0.16f).compositeOver(Meka.colors.surface) else Meka.colors.surfaceRaised) else Meka.colors.surface,
                MekaMotion.appear(reduced), label = "money-tab-${t.name}")
            val strong = MoneyTabGold.tabInk(lit) == os.meka.core.domain.PageInk.STRONG
            val ink by animateColorAsState(if (lit && MoneyTabGold.TAB_IS_GOLD) Meka.colors.accent else if (strong) Meka.colors.textPrimary else Meka.colors.textSecondary,
                MekaMotion.appear(reduced), label = "money-tab-ink-${t.name}")
            // A31: an unchosen pill is the surface on Light's page (1.0:1), so in Light it has a 1 dp edge in the track ink.
            val edge = if (lit) null else LightInk.pillEdge(Meka.colors, Meka.theme.isDark)
            Box(
                Modifier.heightIn(min = MekaSpace.touch)
                    .clip(RoundedCornerShape(MekaRadius.pill))
                    .clickable(role = Role.Tab) { if (!lit) { haptics.tick(); onPick(t) } }
                    .clearAndSetSemantics { contentDescription = MoneyTabs.spoken(t, lit); selected = lit; role = Role.Tab; litGold = lit && MoneyTabGold.TAB_IS_GOLD },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    t.label, style = MekaType.metaStrong, color = ink, maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill))
                        .then(if (edge != null) Modifier.border(1.dp, edge, RoundedCornerShape(MekaRadius.pill)) else Modifier)
                        .background(fill)
                        .padding(horizontal = pad, vertical = MekaSpace.xs),
                )
            }
        }
    }
    }
}

/**
 * Money bugs (A5), Meka 2026-10-24: Import a statement's account chips were one Row, so a third account's chip was
 * squeezed to one letter per line. Now they wrap onto the next line (every account, not the first four), each chip one
 * line, a name too long for the width cut with "…" rather than broken.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun ImportAccountChips(names: List<String>, chosen: String, onPick: (String) -> Unit) {
    androidx.compose.foundation.layout.FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        names.distinct().forEach { name ->
            val on = name == chosen
            Text(name, style = MekaType.caption, color = if (on) Meka.colors.accent else Meka.colors.textSecondary,
                maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.surfaceRaised)
                    .clickable(role = Role.Button) { onPick(name) }.minTouch().padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs))
        }
    }
}

/**
 * Bank sync: what Lunch Flow last gave (lit when something needs him), each account to reconnect, Refresh (Refreshing…
 * while the server hasn't been yet), Open Lunch Flow when lit, and Sync them again for removed bank accounts.
 */
@Composable
private fun BankBlock(b: MoneyBankView, modifier: Modifier, onRefresh: () -> Unit, onRestore: () -> Unit, onOpen: () -> Unit) {
    val reduced = Meka.reducedMotion
    val c by animateColorAsState(accountsWarning(b.lit), MekaMotion.appear(reduced), label = "money-bank-lit")
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        Crossfade(b.line, animationSpec = MekaMotion.appear(reduced), label = "money-bank-line") { l ->
            Text(l, style = MekaType.body, color = c, modifier = Modifier.semantics { litGold = b.lit && MoneyAccountsGold.WARNING_IS_GOLD })
        }
        b.reconnect.forEach { r ->
            Text(moneyShown(r.line), style = MekaType.caption, color = accountsWarning(true),
                modifier = Modifier.semantics { litGold = MoneyAccountsGold.WARNING_IS_GOLD })
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.m)) {
            Crossfade(b.refreshing, animationSpec = MekaMotion.appear(reduced), label = "money-bank-refresh") { busy ->
                Text(if (busy) MoneyBank.REFRESHING else MoneyBank.REFRESH, style = MekaType.itemMeta,
                    color = if (busy) Meka.colors.textTertiary else spendInk(MoneyAccountsGold.LINK_IS_GOLD),
                    modifier = Modifier.semantics { litGold = MoneyAccountsGold.LINK_IS_GOLD }.clickable(role = Role.Button, enabled = !busy) { onRefresh() }.minTouch().testTag("money-bank-refresh"))
            }
            if (b.lit) {
                // Week 8, A15: the tab's one gold thing, while his banks need him.
                val leads = MoneyAccountsGold.openBankIsGold(b)
                Text(MoneyBank.OPEN, style = MekaType.itemMeta, color = spendInk(leads),
                    modifier = Modifier.semantics { litGold = leads }.clickable(role = Role.Button) { onOpen() }.minTouch().testTag("money-bank-open"))
            }
        }
        b.restoreLine?.let { r ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                Text(moneyShown(r), style = MekaType.caption, color = Meka.colors.textTertiary, modifier = Modifier.weight(1f))
                Text(MoneyBank.RESTORE, style = MekaType.caption, color = spendInk(MoneyAccountsGold.LINK_IS_GOLD),
                    modifier = Modifier.semantics { litGold = MoneyAccountsGold.LINK_IS_GOLD }.clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button) { onRestore() }.minTouch().padding(MekaSpace.xs))
            }
        }
    }
}

/**
 * Layout rules on Trading: the equity card — once read, the mockup's card (TradingEquityCardBlock); before that one short
 * line (MoneyTradingLayout.note) and nothing else.
 */
@Composable
private fun TradingEquityBlock(t: TradingView, range: String, onRange: (String) -> Unit, onAlert: (String, String) -> Unit) {
    val reduced = Meka.reducedMotion
    // Once read, the card as the mockup (TradingEquity): label inside, the value, the other currency, the range's line.
    val card = t.equity
    if (card != null) {
        TradingEquityCardBlock(card, range, onRange) { key -> onAlert(TradingCurrencyRules.KIND, key) }
        return
    }
    t.total?.let { total ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = t.spoken },
                verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                Crossfade(total, animationSpec = MekaMotion.appear(reduced), label = "trading-total") { l ->
                    Text(l, style = MekaType.upNextTitle, color = Meka.colors.textPrimary) // type: ok (the trading total, a figure: slice 4)
                }
                t.totalLine?.let { l -> Text(moneyShown(l), style = MekaType.caption, color = Meka.colors.textSecondary) }
            }
            ReadOnlyMark()
        }
    }
    // The walk-through's A4: before figures, one short line; Read-only is said at the foot, and there's no
    // Dollars · Pounds row with nothing to show in either (MoneyTradingLayout.note).
    MoneyTradingLayout.note(t)?.let { l ->
        Crossfade(l, animationSpec = MekaMotion.appear(reduced), label = "trading-note") { n ->
            Text(moneyShown(n), style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.fillMaxWidth().testTag("money-trading-note"))
        }
    }
    t.pnl.forEach { r ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(r.label, style = MekaType.body, color = Meka.colors.textSecondary, modifier = Modifier.weight(1f))
            Crossfade(r.amount, animationSpec = MekaMotion.appear(reduced), label = "trading-pnl-${r.label}") { a ->
                Text(a, style = MekaType.body, color = gainInk(r.up), modifier = Modifier.semantics { litGold = r.up == true && TradingGold.GAIN_IS_GOLD })
            }
        }
    }
}

/**
 * The equity card as the mockup (README item 5): "Hyperliquid · Main 0x…" with the Read-only mark, the value large with
 * "≈ £…" beside it (a tap shows Trading in that currency, both devices), the range's change, its P&L line,
 * the 1D · 1W · 1M chips (the chosen one ringed in the strong ink) and one grey line: all time and when it was read.
 */
@Composable
private fun TradingEquityCardBlock(c: TradingEquityCard, chosen: String, onRange: (String) -> Unit, onSwap: (String) -> Unit) {
    val reduced = Meka.reducedMotion
    val r = TradingEquity.range(c, chosen)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            Text(c.label, style = MekaType.caption, color = Meka.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).testTag("money-trading-label"))
            ReadOnlyMark()
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            Crossfade(c.total, animationSpec = MekaMotion.appear(reduced), label = "trading-total") { l ->
                Text(l, style = MekaType.greeting, color = Meka.colors.textPrimary, maxLines = 1,
                    modifier = Modifier.semantics { contentDescription = c.spoken })
            }
            val other = c.other
            val swap = c.swapKey
            if (other != null && swap != null) {
                Text(other, style = MekaType.body, color = Meka.colors.textSecondary, maxLines = 1,
                    modifier = Modifier.testTag("money-trading-other").padding(bottom = MekaSpace.xxs).clip(RoundedCornerShape(MekaRadius.m))
                        .clickable(role = Role.Button) { onSwap(swap) }
                        .semantics { contentDescription = c.otherSpoken ?: other }
                        .padding(horizontal = MekaSpace.xxs).minTouch())
            }
        }
        r.change?.let { ch ->
            Crossfade(ch, animationSpec = MekaMotion.appear(reduced), label = "trading-change") { l ->
                Text(l, style = MekaType.body, color = if (r.up == true) gainInk(true) else Meka.colors.textSecondary,
                    modifier = Modifier.semantics { litGold = r.up == true && TradingGold.GAIN_IS_GOLD }.testTag("money-trading-change"))
            }
        }
        if (r.points.size >= 2) {
            Crossfade(r.points, animationSpec = MekaMotion.appear(reduced), label = "trading-line") { pts -> WorthLine(pts, dots = false, gold = TradingGold.LINE_IS_GOLD) }
        }
        // Walk-through A11: the chips never sit under nothing; until the line can be drawn, this says when it will.
        TradingEquity.lineHint(r)?.let { h ->
            Text(moneyShown(h), style = MekaType.caption, color = Meka.colors.textTertiary, modifier = Modifier.testTag("money-trading-line-hint"))
        }
        Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            TradingEquity.chips(c, chosen).forEach { ch -> key(ch.key) {
                // Week 8, A15: the chosen range is the raised fill ringed in the strong ink (as MoneyChip's plain look), not gold.
                val raised = Meka.colors.surfaceRaised
                val fill by animateColorAsState(if (ch.on) raised else raised.copy(alpha = 0f), MekaMotion.appear(reduced), label = "trading-range-${ch.key}")
                val ink by animateColorAsState(if (ch.on) Meka.colors.textPrimary else Meka.colors.textSecondary, MekaMotion.appear(reduced), label = "trading-range-ink-${ch.key}")
                val ring by animateColorAsState(if (ch.on) Meka.colors.textPrimary else Meka.colors.hairline, MekaMotion.appear(reduced), label = "trading-range-ring-${ch.key}")
                Box(Modifier.testTag("money-trading-range-${ch.key}").clip(RoundedCornerShape(MekaRadius.pill))
                    .clickable(role = Role.RadioButton) { if (!ch.on) onRange(ch.key) }
                    // Walk-through 2026-12-01 A21: "1W" took taps on its pill's width (about 34 dp); now a whole 48 × 48.
                    .clearAndSetSemantics { contentDescription = ch.spoken; selected = ch.on; role = Role.RadioButton; litGold = TradingGold.CHIP_IS_GOLD }.minTouchSquare(),
                    contentAlignment = Alignment.Center) {
                    Text(ch.label, style = MekaType.captionStrong, color = ink,
                        modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill)).background(fill)
                            .border(1.dp, ring, RoundedCornerShape(MekaRadius.pill))
                            .padding(horizontal = MekaSpace.xs, vertical = MekaSpace.xxs))
                }
            } }
        }
        // A22: the reading line ("All time +$412 · updated 14:02") breaks at its dot, never ending a line on it.
        c.foot?.let { f -> os.meka.android.designsystem.DotListText(f, style = MekaType.caption, color = Meka.colors.textTertiary,
            modifier = Modifier.testTag("money-trading-foot"), glue = ::moneyShown) }
    }
}

/** The mockup's small "Read-only" mark on the equity card: nothing on this tab can trade. */
@Composable
private fun ReadOnlyMark() {
    Text(moneyShown(MoneyTradingLayout.READ_ONLY), style = MekaType.caption, color = Meka.colors.textSecondary,
        modifier = Modifier.clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised)
            .semantics { contentDescription = MoneyTradingLayout.READ_ONLY_SPOKEN }
            .padding(horizontal = MekaSpace.xs, vertical = MekaSpace.xxs).testTag("money-trading-readonly"))
}

/**
 * OPEN POSITIONS as one card: how many and what's not yet taken, then the positions nearest liquidation first (lit within
 * his alert's distance), five, then "See all N ›" (layout rule (d)); the list opens and closes on the expand spring.
 */
@Composable
private fun TradingPositionsBlock(t: TradingView, all: Boolean, onMore: () -> Unit) {
    val reduced = Meka.reducedMotion
    t.unrealisedLine?.let { l -> Text(moneyShown(l), style = MekaType.caption, color = Meka.colors.textSecondary) }
    Column(Modifier.fillMaxWidth().animateContentSize(MekaMotion.expand(reduced)), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        MoneyTradingLayout.positions(t, all).forEach { p -> key(p.id) {
            val c by animateColorAsState(warningInk(p.lit), MekaMotion.appear(reduced), label = "trading-liq-${p.id}")
            Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = p.spoken },
                verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(p.title, style = MekaType.body, color = Meka.colors.textPrimary, modifier = Modifier.weight(1f))
                    Text(p.amount, style = MekaType.body, color = gainInk(p.up), modifier = Modifier.semantics { litGold = p.up == true && TradingGold.GAIN_IS_GOLD })
                }
                if (p.line.isNotEmpty()) Text(moneyShown(p.line), style = MekaType.caption, color = Meka.colors.textSecondary)
                p.liquidationLine?.let { l -> Text(moneyShown(l), style = MekaType.caption, color = c, modifier = Modifier.semantics { litGold = p.lit && TradingGold.WARNING_IS_GOLD }) }
            }
        } }
    }
    MoneyTradingLayout.more(t, all)?.let { m ->
        Text(m, style = MekaType.caption, color = if (TradingGold.MORE_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary,
            modifier = Modifier.semantics { litGold = TradingGold.MORE_IS_GOLD }.clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button, onClick = onMore)
                .minTouch().padding(vertical = MekaSpace.xs).testTag("money-positions-more"))
    }
}

/** Obi's risk line as one card: his small caps label over the line, lit in amber when a position is near liquidation. */
@Composable
private fun TradingRiskBlock(r: TradingRiskView) {
    val reduced = Meka.reducedMotion
    val c by animateColorAsState(warningInk(r.lit), MekaMotion.appear(reduced), label = "trading-risk")
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = r.spoken },
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
        MoneyLabel(r.head)
        Crossfade(r.line, animationSpec = MekaMotion.appear(reduced), label = "trading-risk-line") { l ->
            Text(l, style = MekaType.body, color = c, modifier = Modifier.semantics { litGold = r.lit && TradingGold.WARNING_IS_GOLD }.testTag("money-trading-risk"))
        }
    }
}

/**
 * The Kestrel card: what's waiting for his OK (lit), the newest request and when it expires, today's tally, and
 * Review in Needs you. It only reads: approving stays in Needs you, behind his fingerprint.
 */
@Composable
private fun TradingKestrelBlock(k: TradingKestrelView, onReview: () -> Unit) {
    val reduced = Meka.reducedMotion
    val c by animateColorAsState(when { !k.lit -> Meka.colors.textSecondary; TradingGold.STATUS_IS_GOLD -> Meka.colors.accent; else -> Meka.colors.textPrimary }, MekaMotion.appear(reduced), label = "kestrel-status")
    Column(Modifier.fillMaxWidth().animateContentSize(MekaMotion.expand(reduced)).semantics(mergeDescendants = true) { contentDescription = k.spoken },
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
        Text(k.status, style = MekaType.body, color = c, modifier = Modifier.semantics { litGold = k.lit && TradingGold.STATUS_IS_GOLD }.testTag("money-kestrel-status"))
        k.waitingTitle?.let { Text(it, style = MekaType.body, color = Meka.colors.textPrimary) }
        k.waitingLine?.let { Text(moneyShown(it), style = MekaType.caption, color = Meka.colors.textSecondary) }
        k.tally?.let { Text(moneyShown(it), style = MekaType.caption, color = Meka.colors.textTertiary) }
    }
    k.review?.let { r ->
        // Week 8, A15: the tab's one gold thing while a trade waits for his OK.
        val gold = TradingGold.reviewIsGold(k)
        Text(r + " ›", style = MekaType.caption, color = if (gold) Meka.colors.accent else Meka.colors.textPrimary,
            modifier = Modifier.semantics { litGold = gold }.clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button, onClick = onReview)
                .minTouch().padding(vertical = MekaSpace.xs).testTag("money-kestrel-review"))
    }
}

/**
 * The month's four tiles (mockup's 2×2): label over value in raised tiles, two a row, in the page's ink. Values
 * cross-fade when the trades are read again (MekaMotion.appear honours reduced motion).
 */
@Composable
private fun TradingTilesBlock(v: TradingTilesView, modifier: Modifier = Modifier) {
    val reduced = Meka.reducedMotion
    Column(modifier.fillMaxWidth().testTag("money-trading-tiles"), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        v.tiles.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                row.forEach { t -> key(t.label) {
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(MekaRadius.m)).lightCardEdge(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surface)
                            .semantics(mergeDescendants = true) { contentDescription = "${t.label}, ${t.value}" }
                            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
                        verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
                    ) {
                        Text(t.label, style = MekaType.caption, color = Meka.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Crossfade(t.value, animationSpec = MekaMotion.appear(reduced), label = "trading-tile-${t.label}") { l ->
                            Text(l, style = MekaType.metaStrong, color = gainInk(t.up), maxLines = 1,
                                modifier = Modifier.semantics { litGold = t.up == true && TradingGold.GAIN_IS_GOLD })
                        }
                    }
                } }
            }
        }
    }
}

/** ALERTS as one row (README item 5): how many are on over each one's choice, ›; opens the sheet with the choices. */
@Composable
private fun TradingAlertsRowView(r: TradingAlertsRow, onOpen: () -> Unit) {
    val reduced = Meka.reducedMotion
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(MekaRadius.m))
            .clickable(role = Role.Button, onClick = onOpen)
            .semantics(mergeDescendants = true) { contentDescription = r.spoken }
            .padding(vertical = MekaSpace.xs).testTag("money-alerts-row"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MekaSpace.m),
    ) {
        Column(Modifier.weight(1f)) {
            Crossfade(r.title, animationSpec = MekaMotion.appear(reduced), label = "trading-alerts-title") { l ->
                Text(l, style = MekaType.body, color = Meka.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Crossfade(r.line, animationSpec = MekaMotion.appear(reduced), label = "trading-alerts-row-line") { l ->
                // Walk-through A28: the row's line wraps whole, so "a big order 5× ·" never ends a line on its dot.
                Text(moneyShown(l), style = MekaType.caption, color = Meka.colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Text("›", style = MekaType.body, color = Meka.colors.textTertiary)
    }
}

/** YOUR ADDRESSES as one card: each public address with what was read and Remove, and one row opening the add sheet. */
@Composable
private fun TradingAddressesBlock(t: TradingView, addGold: Boolean, onAdd: () -> Unit, onRemove: (String) -> Unit) {
    t.wallets.forEach { w -> key(w.id) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = w.name + ". " + w.line }) {
                Text(w.name, style = MekaType.body, color = Meka.colors.textPrimary)
                // A22: the address's line ("0x12ab…9f3c · $2,140 · updated 14:02") breaks at a dot, never ending a line on it.
                os.meka.android.designsystem.DotListText(w.line, style = MekaType.caption,
                    color = warningInk(w.lit),
                    modifier = Modifier.testTag("money-address-line-${w.id}"), glue = ::moneyShown)
            }
            RemovePill("Stop following ${w.name}", compact = true) { onRemove(w.id) }
        }
    } }
    TradingAddRowView(MoneyTradingLayout.addRow(t), addGold, onAdd)
}

/** Layout rule (e): "Add an address" (or the first one) over its line, ›, gold only before the first ([TradingGold.addIsGold]); opens the sheet with the field. */
@Composable
private fun TradingAddRowView(r: TradingAddRow, gold: Boolean, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(MekaRadius.m))
            .clickable(role = Role.Button, onClick = onOpen)
            .semantics(mergeDescendants = true) { contentDescription = r.spoken; litGold = gold }
            .padding(vertical = MekaSpace.xs).testTag("money-address-add"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MekaSpace.m),
    ) {
        Column(Modifier.weight(1f)) {
            Text(r.title, style = MekaType.body, color = if (gold) Meka.colors.accent else Meka.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(r.line, style = MekaType.caption, color = Meka.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("›", style = MekaType.body, color = Meka.colors.textTertiary)
    }
}

/** The add-an-address sheet: the field (an address and a name) and the line that it's the public address only. */
@Composable
private fun TradingAddressFields(onAdd: (String) -> Unit) {
    var adding by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        Field(MoneyTradingLayout.ADD_HINT, modifier = Modifier.testTag("money-address-field"), value = adding, onValue = { adding = it }) { adding = ""; onAdd(it) }
        Text(moneyShown(MoneyTradingLayout.ADD_SHEET_LINE), style = MekaType.caption, color = Meka.colors.textTertiary)
    }
}

/**
 * Trading tracker, slice 3: ALERTS — what he's told and when (near liquidation, even in quiet hours; a drop from the
 * month's high; slice 7: a big order and a day's high funding), with a row of choices for each; the chosen one ringed in the strong ink.
 */
@Composable
private fun AlertsBlock(a: TradingAlertsView, onAlert: (String, String) -> Unit) {
    // Layout rules on Trading: the card's label (a.head) sits above the card.
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        // Walk-through week 5, A15: the line says only what the chip rows below can't (they show each choice already).
        Text(TradingTiles.ALERTS_SHEET_LINE, style = MekaType.caption, color = Meka.colors.textSecondary)
        listOf(a.liqLabel to a.liqChips, a.dropLabel to a.dropChips, a.fillLabel to a.fillChips, a.fundingLabel to a.fundingChips)
            .filter { it.second.isNotEmpty() }.forEach { (label, chips) ->
            Text(label, style = MekaType.body, color = Meka.colors.textPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                // Week 8, A15: the chosen one is ringed in the strong ink, so the sheet's Done is its one gold.
                chips.forEach { c -> key(c.kind + c.key) {
                    MoneyChip(c.label, c.on, tag = "trading-alert-${c.kind}-${c.key}", description = c.spoken, gold = TradingGold.CHIP_IS_GOLD) { if (!c.on) onAlert(c.kind, c.key) }
                } }
            }
        }
    }
}

/**
 * Trading tracker, slice 8: EXPORT FOR TAX — a chip per UK tax year; while the server reads the year the chips dim and
 * the line says so, then the system's save sheet asks where the CSV goes.
 */
@Composable
private fun ExportBlock(e: TradingExportView, exporting: Boolean, onExport: (String) -> Unit, inCard: Boolean = false) {
    val reduced = Meka.reducedMotion
    // Layout rules on Trading: in its card the label (e.head) sits above the card; the side hustle's keeps its own.
    Column(Modifier.fillMaxWidth().padding(top = if (inCard) 0.dp else MekaSpace.m), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        if (!inCard) MoneyLabel(e.head)
        Crossfade(if (exporting) TradingExportRules.WORKING else e.line, animationSpec = MekaMotion.appear(reduced), label = "trading-export-line") { l ->
            Text(moneyShown(l), style = MekaType.caption, color = Meka.colors.textSecondary)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            e.chips.forEach { c -> key(c.key) {
                val col by animateColorAsState(when { exporting -> Meka.colors.textTertiary; TradingGold.EXPORT_IS_GOLD -> Meka.colors.accent; else -> Meka.colors.textPrimary }, MekaMotion.appear(reduced), label = "trading-export-${c.key}")
                Text(c.label, style = MekaType.caption, color = col,
                    modifier = Modifier.clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised)
                        .clickable(role = Role.Button, enabled = !exporting) { onExport(c.key) }
                        .semantics { contentDescription = c.spoken; litGold = TradingGold.EXPORT_IS_GOLD }.minTouch()
                        .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs))
            } }
        }
    }
}

/**
 * Trading tracker, slice 4: P&L · LAST 30 DAYS — what the month's P&L comes to, the high and low, and the
 * line day by day ending at Now, drawn once left to right; tap a day for its figure.
 */
@Composable
private fun CurveBlock(c: TradingCurveView) {
    val reduced = Meka.reducedMotion
    // Layout rules on Trading: the label sits above the card; how to read the line is behind the tab's foot ⓘ.
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        Crossfade(c.summary, animationSpec = MekaMotion.appear(reduced), label = "trading-curve-summary") { l ->
            Text(l, style = MekaType.body, color = gainInk(c.up),
                modifier = Modifier.semantics { contentDescription = c.spoken; litGold = c.up == true && TradingGold.GAIN_IS_GOLD })
        }
        c.rangeLine?.let { l -> Text(moneyShown(l), style = MekaType.caption, color = Meka.colors.textSecondary) }
        WorthLine(c.points, dots = false, gold = TradingGold.LINE_IS_GOLD)
    }
}

/**
 * Trading tracker, slice 2: YOUR TRADES · LAST 30 DAYS — trades closed and won, closed P&L, fees, funding and what's left
 * after them, the average win and loss, the best and worst trade, and each coin (biggest result first).
 */
@Composable
private fun TradesBlock(tr: TradingTradesView) {
    val reduced = Meka.reducedMotion
    // Layout rules on Trading: the label sits above the card; how trades are counted is behind the tab's foot ⓘ.
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        tr.empty?.let { e -> Text(moneyShown(e), style = MekaType.caption, color = Meka.colors.textSecondary) }
        tr.summary?.let { s ->
            Crossfade(s, animationSpec = MekaMotion.appear(reduced), label = "trades-summary") { l ->
                Text(l, style = MekaType.body, color = Meka.colors.textPrimary,
                    modifier = Modifier.semantics { contentDescription = tr.spoken })
            }
        }
        tr.lines.forEach { r -> key("trades-${r.label}") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(r.label, style = MekaType.body, color = Meka.colors.textSecondary, modifier = Modifier.weight(1f))
                Crossfade(r.amount, animationSpec = MekaMotion.appear(reduced), label = "trades-line-${r.label}") { a ->
                    Text(a, style = MekaType.body, color = gainInk(r.up), modifier = Modifier.semantics { litGold = r.up == true && TradingGold.GAIN_IS_GOLD })
                }
            }
        } }
        tr.averageLine?.let { l -> Text(moneyShown(l), style = MekaType.caption, color = Meka.colors.textSecondary) }
        tr.bestLine?.let { l -> Text(moneyShown(l), style = MekaType.caption, color = Meka.colors.textSecondary) }
        tr.coins.forEach { c -> key(c.id) {
            Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = c.spoken },
                verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(c.title, style = MekaType.body, color = Meka.colors.textPrimary, modifier = Modifier.weight(1f))
                    Crossfade(c.amount, animationSpec = MekaMotion.appear(reduced), label = "trades-coin-${c.id}") { a ->
                        Text(a, style = MekaType.body, color = gainInk(c.up), modifier = Modifier.semantics { litGold = c.up == true && TradingGold.GAIN_IS_GOLD })
                    }
                }
                Text(moneyShown(c.line), style = MekaType.caption, color = Meka.colors.textSecondary)
            }
        } }
        tr.moreLine?.let { l -> Text(moneyShown(l), style = MekaType.caption, color = Meka.colors.textTertiary) }
    }
}

/** Trading tracker, slice 9: last month in review, plain sentences; a new month's cross-fades in (MekaMotion.appear honours reduced motion). */
@Composable
private fun ReviewBlock(r: TradingReviewView) {
    val reduced = Meka.reducedMotion
    // Layout rules on Trading: the label sits above the card; what the month covers is behind the tab's foot ⓘ.
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = r.spoken },
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(r.summary.substringBefore(" · "), style = MekaType.body, color = Meka.colors.textPrimary, modifier = Modifier.weight(1f))
            r.amount?.let { a ->
                Crossfade(a, animationSpec = MekaMotion.appear(reduced), label = "review-amount") { x ->
                    Text(x, style = MekaType.body, color = gainInk(r.up), modifier = Modifier.semantics { litGold = r.up == true && TradingGold.GAIN_IS_GOLD })
                }
            }
        }
        if (r.sentences.isEmpty()) Text(moneyShown(r.summary), style = MekaType.caption, color = Meka.colors.textSecondary)
        Crossfade(r.sentences, animationSpec = MekaMotion.appear(reduced), label = "review-sentences") { lines ->
            Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                lines.forEach { line -> Text(line, style = MekaType.body, color = Meka.colors.textSecondary) }
            }
        }
    }
}

@Composable
private fun Arrow(glyph: String, spoken: String, enabled: Boolean, onClick: () -> Unit) {
    Text(glyph, style = MekaType.itemTitle, color = if (enabled) spendInk(SpendingGold.ARROW_IS_GOLD) else Meka.colors.textTertiary, // type: ok (a figure or glyph: slice 4)
        modifier = Modifier.clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button, enabled = enabled, onClick = onClick)
            // Walk-through 2026-12-01 A21: a whole 48 × 48 target, never only the glyph and its sides (about 40 dp wide).
            .semantics { contentDescription = spoken; litGold = enabled && SpendingGold.ARROW_IS_GOLD }.minTouchSquare().padding(horizontal = MekaSpace.m))
}

@Composable
private fun CategoryRow(c: MoneyCategoryRow, modifier: Modifier) {
    val reduced = Meka.reducedMotion
    var shown by remember { mutableStateOf(if (reduced) c.share else 0f) }
    LaunchedEffect(c.share) { shown = c.share }
    val share by animateFloatAsState(shown, MekaMotion.appear(reduced), label = "money-bar-${c.key}")
    val bar by animateColorAsState(if (c.over) spendWarning(true) else Meka.colors.textTertiary, MekaMotion.appear(reduced), label = "money-bar-c-${c.key}")
    Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = c.spoken },
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(c.label, style = MekaType.body, color = Meka.colors.textPrimary, modifier = Modifier.weight(1f))
            Text(c.amount, style = MekaType.body, color = Meka.colors.textPrimary)
        }
        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.surfaceRaised)) {
            Box(Modifier.fillMaxWidth(share.coerceIn(0f, 1f)).height(4.dp).clip(RoundedCornerShape(MekaRadius.pill)).background(bar))
        }
        Text(moneyShown(c.line), style = MekaType.caption, color = spendWarning(c.over), modifier = Modifier.semantics { litGold = c.over && SpendingGold.WARNING_IS_GOLD })
    }
}

@Composable
private fun TxnRow(
    t: MoneyTxnRow, modifier: Modifier,
    /** Money redesign (B2): the category's icon chip in its colour this month, and whether the sub-line names the day. */
    chip: Pair<os.meka.core.domain.MoneyIcon, Int>? = null, showDay: Boolean = true,
    /** The payment sheet (Meka 2026-10-26 23:18): a tap opens it ([PaymentSheet]), never a dropdown. */
    onOpen: () -> Unit,
) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button, onClick = onOpen)
            .semantics(mergeDescendants = true) { contentDescription = t.spoken + ". Open to change its category" }
            .minTouch().padding(vertical = MekaSpace.xs).testTag("money-txn-${t.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (chip != null) Arrangement.spacedBy(MekaSpace.m) else Arrangement.Start,
    ) {
        chip?.let { (icon, tone) -> MoneyIconChip(icon, tone) }
        Column(Modifier.weight(1f)) {
            Text(t.merchant, style = if (chip != null) MekaType.taskTitle else MekaType.body, color = Meka.colors.textPrimary)
            // Walk-through 2026-11-15, A15: each part wraps whole ("Groceries · Current / account" left "account" alone);
            // 2026-11-22, A22: and the line breaks at a dot, never ending on one ("Groceries · / Current account").
            os.meka.android.designsystem.DotListText(
                os.meka.core.domain.MoneyPaymentSheet.rowLine(t, showDay), style = MekaType.caption, color = Meka.colors.textSecondary,
                glue = os.meka.core.domain.MoneyPaymentSheet::partsKept,
            )
            // Money at a glance: what the payment was for, from its receipt or order email (the shop's words).
            t.receipt?.let { r -> Text(moneyShown(r), style = MekaType.caption, color = Meka.colors.textSecondary) }
            t.receiptDetail?.let { d -> Text(d, style = MekaType.caption, color = Meka.colors.textTertiary, maxLines = 2) }
        }
        Text(t.amount, style = MekaType.body, color = spendInk(t.moneyIn && SpendingGold.MONEY_IN_IS_GOLD),
            modifier = Modifier.semantics { litGold = t.moneyIn && SpendingGold.MONEY_IN_IS_GOLD })
    }
}

/**
 * Slice 13: SIDE HUSTLE AND TAX — the tax year so far (in, out, profit), the share to put aside with its chips,
 * the trading allowance, the biggest costs, last tax year and the next Self Assessment dates (amber within 30 days). Its
 * sheet's one gold thing is Done (week 8, A15, core [MoneyMoreGold]). Figures cross-fade as they change (MekaMotion.appear honours reduced motion).
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun BusinessBlock(
    b: MoneyBusinessView, modifier: Modifier, onSetAside: (String) -> Unit,
    onExport: (String) -> Unit = {}, onBusinessTxn: (String) -> Unit = {},
    /** Week 9 A12 (g04 14): the foot's ⓘ opens [MoneyBusinessView.info] in the ⓘ sheet. */
    onInfo: () -> Unit = {},
) {
    val reduced = Meka.reducedMotion
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        b.intro?.let { Text(moneyShown(it), style = MekaType.caption, color = Meka.colors.textSecondary) }
        b.profitLine?.let { profit ->
            Column(Modifier.semantics(mergeDescendants = true) { contentDescription = b.spoken }, verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                b.yearLine?.let { Text(moneyShown(it), style = MekaType.caption, color = Meka.colors.textTertiary) }
                Crossfade(profit, animationSpec = MekaMotion.appear(reduced), label = "money-biz-profit") { l ->
                    Text(l, style = MekaType.itemTitle, color = spendInk(b.profitUp && MoneyMoreGold.FIGURE_IS_GOLD), // type: ok (a figure or glyph: slice 4)
                        modifier = Modifier.semantics { litGold = b.profitUp && MoneyMoreGold.FIGURE_IS_GOLD })
                }
                Crossfade(listOfNotNull(b.inLine, b.outLine).joinToString("\n"), animationSpec = MekaMotion.appear(reduced), label = "money-biz-inout") { l ->
                    Text(moneyShown(l), style = MekaType.caption, color = Meka.colors.textSecondary)
                }
            }
            b.setAsideLine?.let { l ->
                Crossfade(l, animationSpec = MekaMotion.appear(reduced), label = "money-biz-aside") { x ->
                    Text(x, style = MekaType.body, color = Meka.colors.textPrimary)
                }
            }
            // The five shares wrap on the cover, so the last never loses its "%".
            androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                b.chips.forEach { c ->
                    key(c.key) {
                        MoneyChip(c.label, c.on, tag = "money-biz-chip-${c.key}", description = "Put aside ${c.label}", gold = MoneyMoreGold.CHIP_IS_GOLD) { if (!c.on) onSetAside(c.key) }
                    }
                }
            }
            b.allowanceLine?.let { Text(moneyShown(it), style = MekaType.caption, color = Meka.colors.textSecondary) }
            // Week 9 A1: pay on a marked account is left out, and says so.
            b.payLine?.let { Text(moneyShown(it), style = MekaType.caption, color = Meka.colors.textSecondary) }
            b.costs.forEach { c ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(c.label, style = MekaType.body, color = Meka.colors.textPrimary)
                        Text(moneyShown(c.line), style = MekaType.caption, color = Meka.colors.textSecondary)
                    }
                    Text(c.amount, style = MekaType.body, color = Meka.colors.textPrimary)
                }
            }
            b.lastYearLine?.let { Text(moneyShown(it), style = MekaType.caption, color = Meka.colors.textSecondary) }
            // Slice 13b: YEAR-END EXPORT — a chip per tax year, then the save sheet.
            b.export?.let { e -> ExportBlock(e, exporting = false, onExport = onExport) }
            b.dates.forEach { d ->
                Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
                    Text(d.line, style = MekaType.body, color = moreWarning(d.lit, Meka.colors.textPrimary),
                        modifier = Modifier.semantics { litGold = d.lit && MoneyMoreGold.WARNING_IS_GOLD })
                    Text(moneyShown(d.title), style = MekaType.caption, color = Meka.colors.textSecondary)
                }
            }
        }
        // Slice 13c: FROM YOUR BUSINESS EMAIL — this tax year's money in his Business mail against the statements.
        b.mail?.let { m -> BusinessMailBlock(m, onBusinessTxn) }
        b.merchantsLine?.let { Text(moneyShown(it), style = MekaType.caption, color = Meka.colors.textSecondary) }
        // Money review, Accounts: "Side hustle account" is a switch in each account's sheet now. Week 9 A12 (g04 14): one
        // short foot line; the not-tax-advice sentences, the export's and the email's are behind its ⓘ.
        Row(Modifier.fillMaxWidth().padding(top = MekaSpace.xs), verticalAlignment = Alignment.CenterVertically) {
            Text(moneyShown(b.foot), style = MekaType.caption, color = Meka.colors.textTertiary, modifier = Modifier.weight(1f).testTag("money-biz-foot"))
            MoneyInfoButton(MoneyBusiness.INFO_SPOKEN, "money-biz-info", onInfo)
        }
    }
}

/**
 * Slice 13c: FROM YOUR BUSINESS EMAIL — each email's money with whether the statements show it (amber when they should by
 * now and don't), its subject as a quote, and a Business chip that counts the matched payment's payer as the side
 * hustle's. Lines cross-fade as a match lands (MekaMotion.appear honours reduced motion).
 */
@Composable
private fun BusinessMailBlock(m: MoneyBusinessMailView, onBusinessTxn: (String) -> Unit) {
    val reduced = Meka.reducedMotion
    Column(Modifier.fillMaxWidth().padding(top = MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        MoneyLabel(m.head)
        Crossfade(m.line, animationSpec = MekaMotion.appear(reduced), label = "money-biz-mail-line") { l ->
            Text(moneyShown(l), style = MekaType.caption, color = Meka.colors.textSecondary)
        }
        m.rows.forEach { r ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = r.spoken }) {
                    Text(r.title, style = MekaType.body, color = Meka.colors.textPrimary)
                    Crossfade(r.line, animationSpec = MekaMotion.appear(reduced), label = "money-biz-mail-${r.id}") { l ->
                        Text(moneyShown(l), style = MekaType.caption, color = moreWarning(r.lit),
                            modifier = Modifier.semantics { litGold = r.lit && MoneyMoreGold.WARNING_IS_GOLD })
                    }
                    r.quote?.let { Text(it, style = MekaType.caption, color = Meka.colors.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
                r.businessTxnId?.let { txn ->
                    Text(MoneyBusinessMail.CHIP, style = MekaType.caption, color = Meka.colors.textSecondary,
                        modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.surfaceRaised)
                            .clickable(role = Role.Button) { onBusinessTxn(txn) }
                            .semantics { contentDescription = MoneyBusinessMail.chipSpoken(r) }
                            .minTouch().padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs))
                }
            }
        }
        m.moreLine?.let { Text(moneyShown(it), style = MekaType.caption, color = Meka.colors.textTertiary) }
        // Week 9 A12: where these lines come from is behind the sheet's ⓘ (MoneyBusiness.info), not a foot here.
    }
}

/** Layout rules on Plan (e): the two challenge fields, only in the Set a challenge sheet. */
@Composable
private fun SetChallengeFields(ch: MoneyChallengesView, onFun: (String) -> Unit, onCap: (String) -> Unit) {
    var funText by rememberSaveable { mutableStateOf("") }
    var capText by rememberSaveable { mutableStateOf("") }
    Field(ch.funHint, value = funText, onValue = { funText = it }) { funText = ""; onFun(it) }
    Field(ch.capHint, value = capText, onValue = { capText = it }) { capText = ""; onCap(it) }
}

/**
 * Slice 17: PAYING ABROAD — the tip (brass when there's a card with no foreign fees, or he's going), then each account:
 * its name and a line, a brass dot by one that charged no foreign fees. Lines cross-fade as they change (reduced motion
 * honoured by MekaMotion.appear).
 */
@Composable
private fun TravelBlock(tv: os.meka.core.domain.MoneyTravelView, modifier: Modifier) {
    val reduced = Meka.reducedMotion
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        tv.tip?.let { t ->
            val c by animateColorAsState(if (tv.tipLit) Meka.colors.accent else Meka.colors.textSecondary, MekaMotion.appear(reduced), label = "money-travel-tip")
            Crossfade(t, animationSpec = MekaMotion.appear(reduced), label = "money-travel-tip-line") { l ->
                Text(l, style = MekaType.body, color = c)
            }
        }
        tv.rows.forEach { r ->
            Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = r.spoken },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                val dot by animateColorAsState(if (r.good) Meka.colors.accent else Meka.colors.surfaceRaised, MekaMotion.appear(reduced), label = "money-travel-dot-${r.id}")
                Box(Modifier.size(8.dp).clip(RoundedCornerShape(MekaRadius.pill)).background(dot))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                    Text(r.name, style = MekaType.body, color = Meka.colors.textPrimary)
                    Crossfade(r.line, animationSpec = MekaMotion.appear(reduced), label = "money-travel-line-${r.id}") { l ->
                        Text(moneyShown(l), style = MekaType.caption, color = Meka.colors.textSecondary)
                    }
                }
            }
        }
    }
}

/**
 * Slice 18: the year in review — the folded line with Open/Fold (open by itself for January's finished year), then what
 * was spent and came in, what was left over (brass when more went out), against the year before, each category with its
 * share as a bar (amber when well up on the year before), the busiest and quietest months and the biggest payment. Unfolds
 * on the expand spring; the bars grow on appear (reduced motion: cross-fades, bars shown at once).
 */
@Composable
private fun YearBlock(yv: os.meka.core.domain.MoneyYearView, modifier: Modifier, onToggle: () -> Unit) {
    val reduced = Meka.reducedMotion
    var open by rememberSaveable(yv.year, yv.unfolded) { mutableStateOf(yv.unfolded) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        // Quality gate slice 13: the head above already says "2026 SO FAR", so the line is the title alone, and the row
        // isn't clipped to a rounded shape (a two-line title on the cover screen lost its first letters to the corners).
        Row(Modifier.fillMaxWidth()
            .clickable(role = Role.Button) { open = !open; onToggle() }
            .semantics(mergeDescendants = true) { contentDescription = if (open) "${yv.spoken}. Fold" else "${yv.folded}. Open" }.minTouch(),
            verticalAlignment = Alignment.CenterVertically) {
            Text(yv.title, style = MekaType.body, color = Meka.colors.textPrimary, modifier = Modifier.weight(1f).padding(end = MekaSpace.xs))
            Crossfade(if (open) "Fold" else "Open", animationSpec = MekaMotion.appear(reduced), label = "money-year-toggle") { l ->
                Text(l, style = MekaType.body, color = spendInk(MoneyAccountsGold.LINK_IS_GOLD), modifier = Modifier.semantics { litGold = MoneyAccountsGold.LINK_IS_GOLD })
            }
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = open,
            enter = if (reduced) androidx.compose.animation.fadeIn(MekaMotion.appear(true))
                else androidx.compose.animation.expandVertically(MekaMotion.expand(false)) + androidx.compose.animation.fadeIn(MekaMotion.appear(false)),
            exit = if (reduced) androidx.compose.animation.fadeOut(MekaMotion.appear(true))
                else androidx.compose.animation.shrinkVertically(MekaMotion.expand(false)) + androidx.compose.animation.fadeOut(MekaMotion.appear(false)),
        ) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                yv.leftLine?.let { Text(it, style = MekaType.body, color = accountsWarning(yv.leftLit),
                    modifier = Modifier.semantics { litGold = yv.leftLit && MoneyAccountsGold.WARNING_IS_GOLD }) }
                yv.vsLine?.let { Text(moneyShown(it), style = MekaType.caption, color = accountsWarning(yv.vsLit),
                    modifier = Modifier.semantics { litGold = yv.vsLit && MoneyAccountsGold.WARNING_IS_GOLD }) }
                yv.categories.forEach { c ->
                    CategoryRow(MoneyCategoryRow(c.key, c.label, c.amount, c.share, c.line, c.lit, c.spoken), Modifier)
                }
                yv.monthsLine?.let { Text(moneyShown(it), style = MekaType.caption, color = Meka.colors.textSecondary) }
                yv.biggest?.let { Text(moneyShown(it), style = MekaType.caption, color = Meka.colors.textSecondary) }
                // Layout rule (c): what the year covers is said behind Accounts' foot ⓘ (MoneyTabs.info).
            }
        }
    }
}

/** Slice 15: one allowance or cap — its title and amount, a bar that grows to its share (amber from 90%), what's left and Remove. */
@Composable
internal fun ChallengeBar(b: MoneyChallengeBar, onRemove: (String) -> Unit) {
    val reduced = Meka.reducedMotion
    var shown by remember { mutableStateOf(if (reduced) b.share else 0f) }
    LaunchedEffect(b.share) { shown = b.share }
    val share by animateFloatAsState(shown, MekaMotion.appear(reduced), label = "money-chal-bar-${b.key}")
    val bar by animateColorAsState(moreWarning(b.lit, Meka.colors.textTertiary), MekaMotion.appear(reduced), label = "money-chal-c-${b.key}")
    Column(Modifier.fillMaxWidth().padding(top = MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
        Row(Modifier.semantics(mergeDescendants = true) { contentDescription = b.spoken }, verticalAlignment = Alignment.CenterVertically) {
            Text(b.title, style = MekaType.body, color = Meka.colors.textPrimary, modifier = Modifier.weight(1f))
            Crossfade(b.amount, animationSpec = MekaMotion.appear(reduced), label = "money-chal-amount-${b.key}") { a ->
                Text(a, style = MekaType.body, color = Meka.colors.textPrimary)
            }
        }
        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.surfaceRaised)) {
            Box(Modifier.fillMaxWidth(share.coerceIn(0f, 1f)).height(4.dp).clip(RoundedCornerShape(MekaRadius.pill)).background(bar))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Crossfade(b.line, animationSpec = MekaMotion.appear(reduced), label = "money-chal-line-${b.key}", modifier = Modifier.weight(1f)) { l ->
                Text(moneyShown(l), style = MekaType.caption, color = moreWarning(b.lit),
                    modifier = Modifier.semantics { litGold = b.lit && MoneyMoreGold.WARNING_IS_GOLD })
            }
            RemovePill("Remove ${b.title}", compact = true) { onRemove(b.key) }
        }
    }
}

/**
 * Slice 14: SHARED WITH <PARTNER> — since when, what each paid, the split with its chips, who owes whom, this month's shared total, what the partner paid (Remove), a field to type it and Settled up. Its
 * sheet's one gold thing is Done (week 8, A15, core [MoneyMoreGold]). Lines cross-fade as they change (MekaMotion.appear honours reduced motion).
 */
@Composable
private fun SharedBlock(
    sh: MoneySharedView, modifier: Modifier, onShare: (String) -> Unit, onAdd: (String) -> Unit, onRemove: (String) -> Unit,
    onSettle: () -> Unit,
    /** Week 9 A12 (g03 13): the foot's ⓘ opens [MoneySharedView.info] in the ⓘ sheet. */
    onInfo: () -> Unit = {},
) {
    val reduced = Meka.reducedMotion
    var adding by rememberSaveable { mutableStateOf("") }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        sh.intro?.let { Text(moneyShown(it), style = MekaType.caption, color = Meka.colors.textSecondary) }
        sh.balanceLine?.let { bal ->
            Column(Modifier.semantics(mergeDescendants = true) { contentDescription = sh.spoken }, verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                sh.sinceLine?.let { Text(moneyShown(it), style = MekaType.caption, color = Meka.colors.textTertiary) }
                Crossfade(bal, animationSpec = MekaMotion.appear(reduced), label = "money-shared-balance") { l ->
                    Text(l, style = MekaType.itemTitle, color = spendInk(sh.balanceLit && MoneyMoreGold.FIGURE_IS_GOLD), // type: ok (a figure or glyph: slice 4)
                        modifier = Modifier.semantics { litGold = sh.balanceLit && MoneyMoreGold.FIGURE_IS_GOLD })
                }
                // Week 10 A11 (g05 5): just settled with nothing since, there are no lines here, so no empty one.
                val paid = listOfNotNull(sh.youLine, sh.partnerLine, sh.splitLine).joinToString("\n")
                if (paid.isNotEmpty()) Crossfade(paid, animationSpec = MekaMotion.appear(reduced), label = "money-shared-lines") { l ->
                    Text(moneyShown(l), style = MekaType.caption, color = Meka.colors.textSecondary)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                sh.chips.forEach { c ->
                    key(c.key) {
                        MoneyChip(c.label, c.on, tag = "money-shared-chip-${c.key}", description = "Your share ${c.label}", gold = MoneyMoreGold.CHIP_IS_GOLD) { if (!c.on) onShare(c.key) }
                    }
                }
            }
            sh.settle?.let { label ->
                SmallPill(label, spendInk(MoneyMoreGold.LINK_IS_GOLD), "$label with ${sh.partner}",
                    Modifier.semantics { litGold = MoneyMoreGold.LINK_IS_GOLD }, onClick = onSettle)
            }
            sh.monthLine?.let { l ->
                Crossfade(l, animationSpec = MekaMotion.appear(reduced), label = "money-shared-month") { x ->
                    Text(moneyShown(x), style = MekaType.caption, color = Meka.colors.textSecondary)
                }
            }
        }
        sh.rows.forEach { r ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = r.spoken }) {
                    Text(r.name, style = MekaType.body, color = Meka.colors.textPrimary)
                    Text(moneyShown(r.line), style = MekaType.caption, color = Meka.colors.textSecondary)
                }
                Text(r.amount, style = MekaType.body, color = Meka.colors.textPrimary)
                RemovePill("Remove ${r.name} from what was paid", Modifier.padding(start = MekaSpace.xs), compact = true) { onRemove(r.id) }
            }
        }
        sh.merchantsLine?.let { Text(moneyShown(it), style = MekaType.caption, color = Meka.colors.textSecondary) }
        Field(sh.hint, value = adding, onValue = { adding = it }) { adding = ""; onAdd(it) }
        // Week 9 A12 (g03 13): one short foot line; how sharing works, never moving money and Settled up are behind its ⓘ.
        Row(Modifier.fillMaxWidth().padding(top = MekaSpace.xs), verticalAlignment = Alignment.CenterVertically) {
            Text(moneyShown(sh.foot), style = MekaType.caption, color = Meka.colors.textTertiary, modifier = Modifier.weight(1f).testTag("money-shared-foot"))
            MoneyInfoButton(MoneyShared.INFO_SPOKEN, "money-shared-info", onInfo)
        }
    }
}

@Composable
private fun RegularRow(r: MoneyRegularRow, modifier: Modifier) {
    Row(modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = r.spoken }.padding(vertical = MekaSpace.xs),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(r.merchant, style = MekaType.body, color = Meka.colors.textPrimary)
            Text(moneyShown(r.line), style = MekaType.caption, color = billsWarning(r.lit),
                modifier = Modifier.semantics { litGold = r.lit && MoneyBillsGold.WARNING_IS_GOLD })
        }
        Text(r.amount, style = MekaType.body, color = Meka.colors.textPrimary)
    }
}

/** Slice 5: one refund — Close it when it's back in his statement, the chase to copy when it's late (he sends it). */
@Composable
private fun RefundCard(r: MoneyRefundRow, modifier: Modifier, onClose: () -> Unit, onCopy: (String) -> Unit) {
    val reduced = Meka.reducedMotion
    val c by animateColorAsState(billsWarning(r.lit), MekaMotion.appear(reduced), label = "money-refund-${r.id}")
    Column(
        modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
    ) {
        Column(Modifier.semantics(mergeDescendants = true) { contentDescription = r.spoken }) {
            if (r.title != r.name) Text(r.title, style = MekaType.body, color = Meka.colors.textPrimary)
            Crossfade(r.line, animationSpec = MekaMotion.appear(reduced), label = "money-refund-line-${r.id}") { l ->
                Text(moneyShown(l), style = MekaType.caption, color = c, modifier = Modifier.semantics { litGold = r.lit && MoneyBillsGold.WARNING_IS_GOLD })
            }
        }
        if (r.state == MoneyRefunds.BACK) {
            Text(MoneyRefunds.CLOSE, style = MekaType.caption, color = spendInk(MoneyBillsGold.LINK_IS_GOLD),
                modifier = Modifier.semantics { litGold = MoneyBillsGold.LINK_IS_GOLD }.clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button, onClick = onClose).minTouch())
        }
        r.chase?.let { chase ->
            Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                Text(moneyShown(chase), style = MekaType.caption, color = Meka.colors.textSecondary)
                Text(MoneyRefunds.COPY, style = MekaType.caption, color = spendInk(MoneyBillsGold.LINK_IS_GOLD),
                    modifier = Modifier.semantics { litGold = MoneyBillsGold.LINK_IS_GOLD }.clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button) { onCopy(chase) }.minTouch())
                Text(moneyShown(MoneyRefunds.NOTE), style = MekaType.caption, color = Meka.colors.textTertiary)
            }
        }
    }
}

/**
 * Slice 7, in the card's sheet (Money review, Meka 2026-10-26 22:12: "collapse to one card row that opens a sheet"): due
 * (amber three days out) with Paid, the statement and minimum, the limit used, 0% ending and fees; then the fields typed off
 * the statement, Charge card and Not a card, and the foot.
 */
@Composable
private fun CardDetails(
    c: MoneyCardRow, said: MoneySaved?, onPaid: () -> Unit, onField: (String, String) -> Unit, onKind: (Boolean, Boolean) -> Unit,
) {
    val reduced = Meka.reducedMotion
    var texts by remember(c.id) { mutableStateOf(mapOf<String, String>()) }
    val dueColor by animateColorAsState(billsWarning(c.dueLit, Meka.colors.textPrimary), MekaMotion.appear(reduced), label = "money-card-due-${c.id}")
    val useColor by animateColorAsState(billsWarning(c.useLit), MekaMotion.appear(reduced), label = "money-card-use-${c.id}")
    val promoColor by animateColorAsState(billsWarning(c.promoLit), MekaMotion.appear(reduced), label = "money-card-promo-${c.id}")
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        Column(Modifier.semantics(mergeDescendants = true) { contentDescription = c.spoken }.testTag("money-card-lines"), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
            Text(moneyShown(c.kindLine), style = MekaType.caption, color = Meka.colors.textTertiary)
            // Week 9 A10 (g03 5): Paid sits at the end of the due line it answers, its 48 dp tap bleeding over and under
            // the line, so the sheet no longer has a 48 dp row of one word with a band under it before the fields.
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                Crossfade(c.dueLine, animationSpec = MekaMotion.appear(reduced), label = "money-card-due-line-${c.id}", modifier = Modifier.weight(1f)) { l ->
                    Text(moneyShown(l), style = MekaType.body, color = dueColor, modifier = Modifier.semantics { litGold = c.dueLit && MoneyBillsGold.WARNING_IS_GOLD }.testTag("money-card-due"))
                }
                if (c.canPay && MoneyCards.PAID_ON_DUE_LINE) {
                    Text(MoneyCards.PAID, style = MekaType.itemMeta, color = spendInk(MoneyBillsGold.LINK_IS_GOLD),
                        modifier = Modifier.minTouchInPlace().clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button, onClick = onPaid)
                            .semantics { contentDescription = "Mark ${c.name}'s payment paid"; litGold = MoneyBillsGold.LINK_IS_GOLD }
                            .wrapContentHeight().padding(horizontal = MekaSpace.xs).testTag("money-card-paid"))
                }
            }
            c.paidLine?.let { p -> Text(moneyShown(p), style = MekaType.caption, color = Meka.colors.textSecondary) }
            c.statementLine?.let { l ->
                Crossfade(l, animationSpec = MekaMotion.appear(reduced), label = "money-card-statement-${c.id}") { t ->
                    Text(moneyShown(t), style = MekaType.caption, color = Meka.colors.textSecondary)
                }
            }
            // Walk-through 2026-12-27 A1 (g04 4): with no statement typed, what its balance owes, as Accounts shows it.
            c.owedLine?.let { l -> Text(moneyShown(l), style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.testTag("money-card-owed")) }
            c.useLine?.let { l ->
                Crossfade(l, animationSpec = MekaMotion.appear(reduced), label = "money-card-use-line-${c.id}") { t ->
                    Text(moneyShown(t), style = MekaType.caption, color = useColor, modifier = Modifier.semantics { litGold = c.useLit && MoneyBillsGold.WARNING_IS_GOLD })
                }
            }
            c.promoLine?.let { l -> Text(moneyShown(l), style = MekaType.caption, color = promoColor, modifier = Modifier.semantics { litGold = c.promoLit && MoneyBillsGold.WARNING_IS_GOLD }) }
            c.feesLine?.let { l -> Text(moneyShown(l), style = MekaType.caption, color = billsWarning(true), modifier = Modifier.semantics { litGold = MoneyBillsGold.WARNING_IS_GOLD }) }
        }
        // Week 9 A10 (g03 5): the said line takes a place in the column only while there is something said, so an empty
        // slot never adds a second gap between the card's lines and its fields.
        AnimatedVisibility(visible = said != null, enter = fadeIn(MekaMotion.appear(reduced)), exit = fadeOut(MekaMotion.appear(reduced))) {
            SheetSaid(said)
        }
        c.fields.forEachIndexed { i, f ->
            // Walk-through 2026-12-13 A7: the core keeps what a field shows to its one line at the cover's width
            // ("0% ends, e.g. 1 Feb 2027", "Statement balance · £640"), so a placeholder never wraps inside its pill.
            val hint = f.shown
            Box(if (i == 0) Modifier.testTag("money-card-first-field") else Modifier) {
                Field(moneyShown(hint), description = hint, value = texts[f.key] ?: "", onValue = { t -> texts = texts + (f.key to t) }, saved = f.saved) { t ->
                    texts = texts - f.key
                    onField(f.key, t)
                }
            }
        }
        // Walk-through A32: Charge card and Not a card are pills (lit while it's a charge card), each drawn inside a whole
        // 48 dp tall target, so they read as the two switches they are rather than loose words under the fields.
        // Walk-through 2026-11-15 A20: drawn at the settings pills' 32 dp (they were ~23 dp), the word centred.
        Row(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            val chargeBg by animateColorAsState(if (c.charge && MoneyBillsGold.SWITCH_IS_GOLD) Meka.colors.accent else Meka.colors.surfaceRaised, MekaMotion.appear(reduced), label = "money-card-charge-bg-${c.id}")
            val chargeFg by animateColorAsState(when { !c.charge -> Meka.colors.textSecondary; MoneyBillsGold.SWITCH_IS_GOLD -> Meka.colors.onAccent; else -> Meka.colors.textPrimary }, MekaMotion.appear(reduced), label = "money-card-charge-fg-${c.id}")
            CardSheetPill(MoneyCards.CHARGE_SWITCH + if (c.charge) " ✓" else "", c.charge, chargeBg, chargeFg,
                Modifier.clickable(role = Role.Switch) { onKind(true, !c.charge) }.testTag("money-card-charge")
                    .semantics { stateDescription = if (c.charge) "On" else "Off"; litGold = c.charge && MoneyBillsGold.SWITCH_IS_GOLD })
            CardSheetPill(MoneyCards.NOT_CARD, false, Meka.colors.surfaceRaised, Meka.colors.textSecondary,
                Modifier.clickable(role = Role.Button) { onKind(false, false) }.testTag("money-card-not-card"))
        }
        Text(moneyShown(MoneyCards.FOOT), style = MekaType.caption, color = Meka.colors.textTertiary)
    }
}

/**
 * Walk-through 2026-11-15 A20: one of the card sheet's two pills, drawn [DonePillSpec.HEIGHT_DP] (32 dp) high like every
 * settings pill inside the whole 48 dp target [tap] makes (its clickable and tag), the word centred. The drawn pill
 * carries `touch-pill` so the shots measure it; an off pill has Light's 1 dp edge, a lit one a ring in the strong ink.
 */
@Composable
private fun CardSheetPill(label: String, lit: Boolean, fill: androidx.compose.ui.graphics.Color, ink: androidx.compose.ui.graphics.Color, tap: Modifier) {
    val edge = when { !lit -> LightInk.pillEdge(Meka.colors, Meka.theme.isDark); MoneyBillsGold.SWITCH_IS_GOLD -> null; else -> Meka.colors.textPrimary }
    Box(
        Modifier.clip(RoundedCornerShape(MekaRadius.pill)).then(tap)
            .sizeIn(minWidth = MekaSpace.touch, minHeight = MekaSpace.touch),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.testTag("touch-pill").height(os.meka.core.domain.DonePillSpec.HEIGHT_DP.dp).clip(RoundedCornerShape(MekaRadius.pill))
                .then(if (edge != null) Modifier.border(1.dp, edge, RoundedCornerShape(MekaRadius.pill)) else Modifier)
                .background(fill).padding(horizontal = MekaSpace.xs),
            contentAlignment = Alignment.Center,
        ) {
            Text(label, style = MekaType.caption, color = ink, maxLines = 1)
        }
    }
}

/** Slice 6: payday, since payday, what's still to go out (each payment), the pay account's balance and safe to spend. */
@Composable
private fun PaydayBlock(p: MoneyPaydayView, modifier: Modifier, withRows: Boolean = true, onBalance: (String) -> Unit) {
    val reduced = Meka.reducedMotion
    var balance by rememberSaveable { mutableStateOf("") }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        // A22: the not-ready line breaks at its dot where it wraps, as the forecast's does.
        p.notReady?.let { n -> os.meka.android.designsystem.DotListText(n, style = MekaType.caption, color = Meka.colors.textSecondary,
            modifier = Modifier.testTag("money-payday-not-ready"), glue = ::moneyShown) }
        p.payLine?.let { l ->
            Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                Crossfade(l, animationSpec = MekaMotion.appear(reduced), label = "money-payday") { t ->
                    Text(t, style = MekaType.body, color = Meka.colors.textPrimary)
                }
                p.fromLine?.let { Text(moneyShown(it), style = MekaType.caption, color = Meka.colors.textSecondary) }
                p.sinceLine?.let { s ->
                    Crossfade(s, animationSpec = MekaMotion.appear(reduced), label = "money-payday-since") { t ->
                        Text(moneyShown(t), style = MekaType.caption, color = Meka.colors.textSecondary)
                    }
                }
            }
        }
        // Money redesign (B3): with the Bills card above, its list holds these rows.
        p.goingOut?.takeIf { withRows }?.let { g ->
            Crossfade(g, animationSpec = MekaMotion.appear(reduced), label = "money-payday-out") { t ->
                Text(moneyShown(t), style = MekaType.caption, color = Meka.colors.textTertiary)
            }
        }
        if (withRows) p.rows.forEach { r ->
            Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = r.spoken }, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(r.title, style = MekaType.body, color = Meka.colors.textPrimary)
                    Text(r.day, style = MekaType.caption, color = Meka.colors.textSecondary)
                }
                Text(r.amount, style = MekaType.body, color = Meka.colors.textPrimary)
            }
        }
        if (withRows && p.more > 0) Text("+ ${p.more} more", style = MekaType.caption, color = Meka.colors.textTertiary)
        p.balanceLine?.let { b ->
            Crossfade(b, animationSpec = MekaMotion.appear(reduced), label = "money-payday-balance") { t ->
                Text(moneyShown(t), style = MekaType.caption, color = Meka.colors.textSecondary)
            }
        }
        if (p.account != null) {
            Field(MoneyPayday.BALANCE_HINT, value = balance, onValue = { balance = it }) { balance = ""; onBalance(it) }
        }
        p.safe?.let { s ->
            val c by animateColorAsState(billsWarning(p.safeLit, Meka.colors.textPrimary), MekaMotion.appear(reduced), label = "money-safe")
            Crossfade(s, animationSpec = MekaMotion.appear(reduced), label = "money-safe-line") { t ->
                Text(t, style = MekaType.body, color = c, modifier = Modifier.semantics { litGold = p.safeLit && MoneyBillsGold.WARNING_IS_GOLD }.testTag("money-payday-safe"))
            }
        }
        Text(moneyShown(p.foot), style = MekaType.caption, color = Meka.colors.textTertiary)
    }
}

@Composable
private fun ForecastBlock(f: MoneyForecastView, modifier: Modifier) {
    val reduced = Meka.reducedMotion
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        f.pace?.let { p ->
            Crossfade(p, animationSpec = MekaMotion.appear(reduced), label = "money-forecast-pace") { l ->
                Text(l, style = MekaType.body, color = Meka.colors.textPrimary)
            }
        }
        f.left?.let { l ->
            val c by animateColorAsState(if (f.leftLit) Meka.colors.accent else Meka.colors.textSecondary, MekaMotion.appear(reduced), label = "money-forecast-left")
            Crossfade(l, animationSpec = MekaMotion.appear(reduced), label = "money-forecast-left-line") { t ->
                Text(moneyShown(t), style = MekaType.caption, color = c)
            }
        }
        f.rows.forEach { r -> ForecastRow(r) }
    }
}

/**
 * Layout rules on Plan (e): the forecast's what-ifs, only in the What if… sheet — the cut chips, trading at the pace it
 * has gone, and the extra-a-month field with what it adds. The horizons on the page move as each is switched.
 */
@Composable
private fun WhatIfBlock(f: MoneyForecastView, onCut: (String) -> Unit, onExtra: (String) -> Unit) {
    var extra by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        f.rows.forEach { r -> ForecastRow(r) }
        // Walk-through 2026-12-20 A5 (g04 1): the cuts were one Row, so a third ("Halve Shopping · +£20 a month") was
        // squeezed to one letter wide on the cover. Each is now its own whole-width row, as trading's already was.
        f.cuts.forEach { c -> CutChip(c, onCut) }
        // Trading tracker, slice 11: trading at the pace it has gone, on its own row, with where the figure comes from.
        f.trading?.let { t -> CutChip(t, onCut) }
        f.tradingLine?.let { l -> Text(moneyShown(l), style = MekaType.caption, color = Meka.colors.textTertiary) }
        Field(MoneyForecast.EXTRA_HINT, value = extra, onValue = { extra = it }) { extra = it; onExtra(it) }
        f.extraLine?.let { e -> Text(moneyShown(e), style = MekaType.caption, color = Meka.colors.accent) }
    }
}

@Composable
private fun CutChip(c: MoneyCutChip, onCut: (String) -> Unit) {
    val reduced = Meka.reducedMotion
    val col by animateColorAsState(if (c.on) Meka.colors.accent else Meka.colors.textSecondary, MekaMotion.appear(reduced), label = "money-cut-${c.key}")
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised)
            .clickable(role = Role.Switch) { onCut(c.key) }.minTouch()
            .semantics(mergeDescendants = true) { contentDescription = c.spoken }.testTag("money-cut-chip")
            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MekaSpace.m),
    ) {
        Text(c.label, style = MekaType.caption, color = col, modifier = Modifier.weight(1f))
        Text(moneyShown(c.line), style = MekaType.caption, color = Meka.colors.textTertiary)
    }
}

@Composable
private fun ForecastRow(r: MoneyForecastRow) {
    val reduced = Meka.reducedMotion
    val c by animateColorAsState(if (r.lit) Meka.colors.accent else Meka.colors.textPrimary, MekaMotion.appear(reduced), label = "money-forecast-${r.label}")
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = r.spoken }, verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(r.label, style = MekaType.body, color = Meka.colors.textPrimary)
            Crossfade(r.line, animationSpec = MekaMotion.appear(reduced), label = "money-forecast-line-${r.label}") { l ->
                Text(moneyShown(l), style = MekaType.caption, color = Meka.colors.textSecondary)
            }
        }
        Crossfade(r.amount, animationSpec = MekaMotion.appear(reduced), label = "money-forecast-amount-${r.label}") { a ->
            Text(a, style = MekaType.body, color = c)
        }
    }
}

/**
 * Slice 8: NET WORTH — since the mockup check's item 7 the mockup's total card: "Across N accounts and trading" over the
 * total (large) and one breakdown line (cash · trading · owed on cards · outside), then the change since last month and
 * the month-by-month line (core MoneyTotal). Money review
 * (layout rule (e)): what he typed outside his accounts is one row ("Outside these accounts", the names, the total, or
 * "Add…"), opening its sheet; the accounts, cards and trading are the list under this card.
 */
@Composable
private fun WorthBlock(w: MoneyWorthView, modifier: Modifier, onOther: () -> Unit) {
    val reduced = Meka.reducedMotion
    val c = MoneyTotal.card(w) ?: return
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        Column(Modifier.semantics(mergeDescendants = true) { contentDescription = c.spoken }.testTag("money-total"),
            verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
            Crossfade(c.head, animationSpec = MekaMotion.appear(reduced), label = "money-total-head") { l ->
                Text(moneyShown(l), style = MekaType.caption, color = Meka.colors.textSecondary)
            }
            c.total?.let { t ->
                Crossfade(t, animationSpec = MekaMotion.appear(reduced), label = "money-worth-total") { l ->
                    Text(l, style = MekaType.greeting, color = Meka.colors.textPrimary, maxLines = 1, modifier = Modifier.testTag("money-total-amount"))
                }
            }
            c.breakdown?.let { l ->
                Crossfade(l, animationSpec = MekaMotion.appear(reduced), label = "money-total-breakdown") { x ->
                    Text(moneyShown(x), style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.testTag("money-total-breakdown"))
                }
            }
            c.empty?.let { e -> Text(moneyShown(e), style = MekaType.caption, color = Meka.colors.textSecondary) }
        }
        w.changeLine?.let { l ->
            Crossfade(l, animationSpec = MekaMotion.appear(reduced), label = "money-worth-change") { x ->
                Text(moneyShown(x), style = MekaType.caption, color = Meka.colors.textTertiary)
            }
        }
        if (w.points.size >= 2) WorthLine(w.points, gold = MoneyAccountsGold.LINE_IS_GOLD)
        w.chartLine?.let { l -> Text(moneyShown(l), style = MekaType.caption, color = Meka.colors.textTertiary) }
        // A22: "… aren't in it yet · add their balances" breaks at its dot, not inside "aren't in it / yet".
        w.missingLine?.let { l -> os.meka.android.designsystem.DotListText(l, style = MekaType.caption, color = Meka.colors.textTertiary,
            modifier = Modifier.testTag("money-worth-missing"), glue = ::moneyShown) }
        MoneyWorthOther.row(w)?.let { r -> WorthOtherRow(r, onOther) }
        // Layout rule (c): how net worth is worked out is said behind Accounts' foot ⓘ (MoneyTabs.info).
    }
}

/** Net worth's one row for what he typed: the title over the names (or what to add), the total (owed in amber) or "Add…", ›. */
@Composable
private fun WorthOtherRow(r: MoneyWorthOtherRow, onOpen: () -> Unit) {
    val reduced = Meka.reducedMotion
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(MekaRadius.m))
            .clickable(role = Role.Button, onClick = onOpen)
            .semantics(mergeDescendants = true) { contentDescription = r.spoken }
            .padding(vertical = MekaSpace.xs).testTag("money-worth-other"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MekaSpace.m),
    ) {
        Column(Modifier.weight(1f)) {
            Text(r.title, style = MekaType.body, color = Meka.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Crossfade(r.line, animationSpec = MekaMotion.appear(reduced), label = "money-worth-other-line") { l ->
                Text(moneyShown(l), style = MekaType.caption, color = Meka.colors.textSecondary, maxLines = 3)
            }
        }
        Crossfade(r.amount ?: MoneyWorthOther.ADD, animationSpec = MekaMotion.appear(reduced), label = "money-worth-other-amount") { a ->
            Text(a, style = if (r.add) MekaType.caption else MekaType.metaStrong,
                color = if (r.add) Meka.colors.textSecondary else owedInk(r.owes), maxLines = 1,
                modifier = Modifier.semantics { litGold = r.owes && MoneyAccountsGold.OWED_IS_GOLD })
        }
        Text("›", style = MekaType.body, color = Meka.colors.textTertiary)
    }
}

/** The typed things' sheet: each with its amount and Remove, then the field (typing a name again updates it). */
@Composable
private fun WorthOtherDetails(w: MoneyWorthView, onAdd: (String) -> Unit, onRemove: (String) -> Unit) {
    var adding by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        val rows = MoneyWorthOther.rows(w)
        rows.forEach { r -> key(r.id) { WorthRow(r, onRemove = { onRemove(r.id) }) } }
        // Week 9, A1 (g04 6): the hint never repeats a thing he has typed.
        Field(MoneyWorthOther.hint(rows), modifier = Modifier.testTag("money-worth-add"), value = adding, onValue = { adding = it }) { adding = ""; onAdd(it) }
        Text(moneyShown(MoneyWorthOther.LINE), style = MekaType.caption, color = Meka.colors.textTertiary)
    }
}

@Composable
private fun WorthRow(r: MoneyWorthRow, onRemove: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = r.spoken }) {
            Text(r.name, style = MekaType.body, color = Meka.colors.textPrimary)
            Text(moneyShown(r.line), style = MekaType.caption, color = Meka.colors.textSecondary)
        }
        if (r.amount.isNotEmpty()) Text(r.amount, style = MekaType.body, color = Meka.colors.textPrimary)
        if (r.removable) {
            RemovePill("Remove ${r.name} from your net worth", Modifier.padding(start = MekaSpace.xs).testTag("money-worth-remove-${r.id}"),
                label = MoneyWorthOther.REMOVE, compact = true, onClick = onRemove)
        }
    }
}

/**
 * Slice 8: the month-by-month line — one 2 dp line, in the strong ink (Trading, net worth) or brass with [gold], with an 8 dp dot on each month (the latest filled), a hairline
 * baseline, drawn left to right once (snaps with reduced motion); tap near a month for its total under the line.
 */
@Composable
private fun WorthLine(points: List<MoneyWorthPoint>, dots: Boolean = true, gold: Boolean) {
    val reduced = Meka.reducedMotion
    val accent = if (gold) Meka.colors.accent else Meka.colors.textPrimary
    val hairline = Meka.colors.hairline
    val surface = Meka.colors.background
    var drawn by remember { mutableStateOf(if (reduced) 1f else 0f) }
    LaunchedEffect(points.size) { drawn = 1f }
    val progress by animateFloatAsState(drawn, MekaMotion.appear(reduced), label = "money-worth-line")
    // A day-by-day line starts with nothing tapped (walk-through A19: Now's figure is already the headline above).
    var tapped by remember(points) { mutableStateOf<Int?>(null) }
    val picked = tapped ?: (points.size - 1)
    Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
        androidx.compose.foundation.Canvas(
            Modifier.fillMaxWidth().height(96.dp)
                .semantics { contentDescription = points.joinToString(", ") { it.said }; litGold = gold }
                .pointerInput(points) {
                    detectTapGestures { o ->
                        val step = if (points.size > 1) size.width / (points.size - 1).toFloat() else 0f
                        tapped = if (step > 0f) (o.x / step).roundToInt().coerceIn(0, points.size - 1) else 0
                    }
                },
        ) {
            val pad = 6.dp.toPx()
            val lo = points.minOf { it.pence }
            val hi = points.maxOf { it.pence }
            val span = (hi - lo).takeIf { it > 0 } ?: 1L
            val step = (size.width - 2 * pad) / (points.size - 1)
            fun at(i: Int) = androidx.compose.ui.geometry.Offset(
                pad + i * step, pad + (size.height - 2 * pad) * (1f - (points[i].pence - lo).toFloat() / span),
            )
            drawLine(hairline, androidx.compose.ui.geometry.Offset(0f, size.height - 1f), androidx.compose.ui.geometry.Offset(size.width, size.height - 1f), 1f)
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(at(0).x, at(0).y)
                for (i in 1 until points.size) lineTo(at(i).x, at(i).y)
            }
            clipRect(right = pad + (size.width - 2 * pad) * progress + pad) {
                drawPath(path, accent, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx(),
                    cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
                points.indices.forEach { i ->
                    val c = at(i)
                    // A day-by-day line (the trading curve) shows only the picked day's dot.
                    if (!dots && i != picked) return@forEach
                    drawCircle(surface, 6.dp.toPx(), c)
                    if (i == picked) drawCircle(accent, 4.dp.toPx(), c)
                    else drawCircle(accent, 4.dp.toPx(), c, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()))
                }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Text(points.first().label, style = MekaType.micro, color = Meka.colors.textTertiary, modifier = Modifier.weight(1f))
            Text(points.last().label, style = MekaType.micro, color = Meka.colors.textTertiary)
        }
        val line = if (dots) points[picked.coerceIn(0, points.size - 1)].said else os.meka.core.domain.TradingEquity.pickedLine(points, tapped)
        Crossfade(line, animationSpec = MekaMotion.appear(reduced), label = "money-worth-picked") { l ->
            Text(moneyShown(l), style = MekaType.caption,
                color = if (!dots && tapped == null) Meka.colors.textTertiary else Meka.colors.textPrimary,
                modifier = Modifier.testTag("money-line-picked"))
        }
    }
}

/** Obi's money check: "See Clear my cards" scrolls Plan until the [key] item shows (a page at a time; at once with reduced motion). */
private suspend fun scrollToKey(state: LazyListState, key: String, reduced: Boolean) {
    repeat(8) {
        if (state.layoutInfo.visibleItemsInfo.any { it.key == key }) {
            val item = state.layoutInfo.visibleItemsInfo.first { it.key == key }
            if (reduced) state.scrollToItem(item.index) else state.animateScrollToItem(item.index)
            return
        }
        val page = (state.layoutInfo.viewportEndOffset - state.layoutInfo.viewportStartOffset) * 0.8f
        if (reduced) state.scrollBy(page) else state.animateScrollBy(page)
    }
}

/** Money's list, written once ([MoneyPane]'s body): straight into the LazyColumn, or gathered for the open Fold's two columns. */
private interface MoneyItems {
    fun item(key: String, content: @Composable MoneyItemScope.() -> Unit)
}

/** What a Money part may ask of where it sits: the list's own placement motion, or none inside a column. */
private interface MoneyItemScope {
    fun Modifier.animateItem(): Modifier
}

private fun LazyItemScope.lazyPlacement(m: Modifier): Modifier = m.animateItem()

private class LazyMoneyItems(private val lazy: LazyListScope) : MoneyItems {
    override fun item(key: String, content: @Composable MoneyItemScope.() -> Unit) {
        lazy.item(key = key) {
            val item = this
            content(object : MoneyItemScope { override fun Modifier.animateItem(): Modifier = item.lazyPlacement(this) })
        }
    }
}

private class MoneyPart(val key: String, val content: @Composable MoneyItemScope.() -> Unit)

private class GatherMoneyItems : MoneyItems {
    val parts = mutableListOf<MoneyPart>()
    override fun item(key: String, content: @Composable MoneyItemScope.() -> Unit) { parts += MoneyPart(key, content) }
}

/** Inside a column the column item moves as one, so a part has no placement motion of its own (it still appears). */
private object StillItems : MoneyItemScope {
    override fun Modifier.animateItem(): Modifier = this
}

/** One column (narrow) or, on a wide pane, the full-width parts, then both columns side by side, then the said line and foot. */
private fun LazyListScope.moneyList(body: MoneyItems.() -> Unit, wide: Boolean, flow: Map<String, MoneyColumn> = emptyMap()) {
    val lazy = LazyMoneyItems(this)
    if (!wide) { lazy.body(); return }
    val parts = GatherMoneyItems().apply { body() }.parts
    val full = parts.filter { MoneyColumns.of(it.key, flow) == MoneyColumn.FULL }
    full.filterNot { MoneyColumns.below(it.key) }.forEach { lazy.item(it.key, it.content) }
    val start = parts.filter { MoneyColumns.of(it.key, flow) == MoneyColumn.START }
    val end = parts.filter { MoneyColumns.of(it.key, flow) == MoneyColumn.END }
    if (start.isNotEmpty() || end.isNotEmpty()) item(key = MoneyColumns.COLUMNS_KEY) {
        Row(Modifier.fillMaxWidth().animateItem().testTag("money-columns"),
            horizontalArrangement = Arrangement.spacedBy(MekaSpace.l), verticalAlignment = Alignment.Top) {
            MoneyColumnOf(start, Modifier.weight(1f).testTag("money-column-start"))
            MoneyColumnOf(end, Modifier.weight(1f).testTag("money-column-end"))
        }
    }
    full.filter { MoneyColumns.below(it.key) }.forEach { lazy.item(it.key, it.content) }
}

@Composable
private fun MoneyColumnOf(parts: List<MoneyPart>, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        parts.forEach { p -> key(p.key) { p.content(StillItems) } }
    }
}

/** Widens a full-width item by [by] on each side (past the list's gutter), for a row that should run to the screen's edges. */
private fun Modifier.bleed(by: androidx.compose.ui.unit.Dp): Modifier = layout { measurable, constraints ->
    val px = by.roundToPx()
    val wide = if (constraints.hasBoundedWidth) constraints.maxWidth + 2 * px else constraints.maxWidth
    val p = measurable.measure(constraints.copy(minWidth = wide, maxWidth = wide))
    val w = if (constraints.hasBoundedWidth) constraints.maxWidth else p.width
    layout(w, p.height) { p.place(-px, 0) }
}

/**
 * A Money line as drawn (walk-through 2026-11-08, A14: Money's "21st", "Dec / 2027", "minute or / two", "for the /
 * month"): dates, numbers, durations and each " · " kept whole, and the last words held together, so no grey line on
 * the folded phone ends on a lone word. Only for words drawn on screen; tests read them back as plain.
 */
internal fun moneyShown(line: String): String = LoneWordGlue.measured(line)
