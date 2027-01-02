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
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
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
import os.meka.android.ask.OWN_DELETE_CARD_TAG
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.core.domain.MoneyOwnCategories
import os.meka.core.domain.MoneyTab
import os.meka.core.domain.MoneyTabs
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore

/**
 * The payment sheet (Meka 2026-10-26 23:18: a tap on a payment opened an unthemed white dropdown). A tap now raises the
 * dark sheet with the payee, category chips and the toggles; a chip moves every payment from that payee and the line
 * says so under the chips with Undo; Done closes it. Shot on the cover screen in Dark and Light, on [MoneyShotMonth]'s
 * shared month. Invented data (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class MoneyPaymentSheetScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London

    private companion object {
        const val SETTLE_MS = 3_000L
        /** The month's weekly shop, as its payee reads (several payments, Groceries). */
        const val TESCO = "Tesco Stores"
        /** The New category form's name, swatches, icons and folded look row (week 9, A5 slice 5). */
        val NEW_FORM = arrayOf("money-new-name", "money-new-look", "money-new-tone-", "money-new-icon-")
        /** Everything the Edit category sheet's body draws that a tap or a reader needs whole. */
        val OWN_SHEET = NEW_FORM + arrayOf("money-own-hide", "money-own-cap-field", "money-own-cap", "money-own-merge-", "money-own-delete")
    }

    private fun open(theme: ThemeChoice): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        val core = MekaCore(
            householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
            secureRandom = Random(23), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
        )
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            core.openMoney()
            // Found and fixing week 5, A5 (g1b 4): these shots imported a statement of their own (Corner Stores, one Costa
            // at £3.40), so their Coffee and Other read £3.40 and £126.85 beside Spending's and Obi's month; they now open
            // on the Money shots' shared month.
            MoneyShotMonth.fill(core)
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) { MoneyPane(core, onClose = {}) }
            }
        }
        compose.mainClock.advanceTimeBy(SETTLE_MS)
        compose.waitForIdle()
        return core
    }

    /** Lets the main looper run between frames (a tap's state change recomposes from there), as BriefScreensTest does. */
    private fun settle() {
        repeat((SETTLE_MS / 100).toInt()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(100)
    }

    /** Taps the newest payment, or the newest from [merchant], in Spending's latest payments; its id. */
    private fun tapNewest(core: MekaCore, merchant: String? = null): String {
        val rows = core.moneyView.value.month?.spending?.latest.orEmpty().flatMap { it.rows }
        val row = (if (merchant == null) rows.firstOrNull() else rows.firstOrNull { it.merchant == merchant } ?: rows.firstOrNull { it.merchant.startsWith(merchant) }) ?: fail("no latest payment from $merchant")
        val tag = "money-txn-${row.id}"
        // A lazy list's scroll waits for a frame, so the clock runs while it scrolls (as BriefScreensTest does).
        compose.mainClock.autoAdvance = true
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag(tag))
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        settle()
        compose.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.OnClick)
        settle()
        return row.id
    }

    private fun shows(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /**
     * Waits, by short turns, for a node tagged [tag], then asserts it (flaky on CI 2026-11-16/17: the core's view had
     * the write but the sheet hadn't drawn its line or chip yet). Stops as soon as it shows; still fails when it never does.
     */
    private fun awaitTag(tag: String, why: String) {
        var i = 0
        while (!shows(tag) && i++ < 160) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(25)
            compose.mainClock.advanceTimeBy(100)
        }
        compose.waitForIdle()
        assertTrue(shows(tag), why)
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun aTapOpensTheSheetAndAChipMovesEveryPaymentFromThePayee() {
        val core = open(ThemeChoice.DARK)
        // Week 9, A1: the month's newest payments are now the week abroad's (one each), so the shot opens Tesco Stores,
        // the payee the walk-through read (every payment from it moves together).
        val id = tapNewest(core, TESCO)
        val payee = core.moneyView.value.month!!.txns.first { it.id == id }.merchant
        val before = core.moneyView.value.month!!.txns.first { it.id == id }.category
        val fromPayee = core.moneyView.value.month!!.txns.count { it.merchant == payee }
        assertTrue(fromPayee > 1, "the newest payee has one payment, so the shot can't show every payment moving")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-payment-sheet"))
        assertTrue(shows("money-sheet"), "the payment sheet didn't open")
        assertTrue(shows("money-sheet-cat-groceries"), "no Groceries chip")
        assertTrue(shows("money-sheet-mark-payment_shared"), "no Shared toggle")
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-payment-sheet")
        // Week 8, A15: Done is the one gold thing; the amount, every category, New category and the marks are in ink.
        ScreenShots.assertPaymentSheetGold(compose, "cover-dark-payment-sheet", inInk = 10)
        ScreenShots.assertPaymentFootInView(compose, "cover-dark-payment-sheet", "money-sheet-done")
        assertPaymentChipsNotCut("cover-dark-payment-sheet")
        compose.onNodeWithTag("money-sheet-cat-fun", useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        settle()
        // The write runs on the core's own thread; wait for it to land in the view.
        var i = 0
        fun movedAll(): Boolean {
            val txns = core.moneyView.value.month?.txns ?: return false
            val merchant = txns.firstOrNull { it.id == id }?.takeIf { it.category == "fun" }?.merchant ?: return false
            return txns.count { it.merchant == merchant && it.category == "fun" } == fromPayee
        }
        while (!movedAll() && i++ < 160) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
        }
        settle()
        val moved = core.moneyView.value.month?.txns?.first { it.id == id } ?: fail("the payment went")
        assertEquals("fun", moved.category)
        // Every payment from the payee moved, not only the one tapped.
        assertEquals(fromPayee, core.moneyView.value.month!!.txns.count { it.merchant == moved.merchant && it.category == "fun" })
        awaitTag("money-sheet-said", "no line after the pick")
        awaitTag("money-sheet-undo", "no Undo after the pick")
        ScreenShots.assertPaymentSheetGold(compose, "a payment moved, with Undo", inInk = 10)
        // What the pick did, with Undo, is a bar above Done, not a line below the edge among the chips.
        ScreenShots.assertPaymentFootInView(compose, "a payment moved, with Undo", "money-sheet-said-bar", "money-sheet-undo", "money-sheet-done")
        // Found and fixing week 9, A1 (g03 3): the marked shot was taken after this pick, so it read as marking Tesco
        // Stores Shared changing its category to Going out and fun. Undo puts every payment back first, so the marked
        // shot shows one change: Shared on, the payment still in its own category.
        tap("money-sheet-undo")
        waitFor(core) { core.moneyView.value.month?.txns?.count { it.merchant == moved.merchant && it.category == before } == fromPayee }
        // A mark switched on is ringed in ink, as the picked category is.
        tap("money-sheet-mark-payment_shared")
        waitFor(core) { core.moneyView.value.month?.txns?.firstOrNull { it.id == id }?.shared == true }
        assertEquals(before, core.moneyView.value.month!!.txns.first { it.id == id }.category, "marking a payment Shared changed its category")
        ScreenShots.assertPaymentSheetGold(compose, "a payment shared", inInk = 10)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-payment-sheet-marked"))
        ScreenShots.assertPaymentFootInView(compose, "cover-dark-payment-sheet-marked", "money-sheet-done")
        compose.onNodeWithTag("money-sheet-done", useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        settle()
        if (shows("money-sheet")) fail("Done didn't close the sheet")
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun theSheetInLight() {
        val core = open(ThemeChoice.LIGHT)
        tapNewest(core, TESCO)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-light-payment-sheet"))
        assertTrue(shows("money-sheet"), "the payment sheet didn't open")
        ScreenShots.assertNoBrokenWords(compose, "cover-light-payment-sheet")
        ScreenShots.assertPaymentSheetGold(compose, "cover-light-payment-sheet", inInk = 10)
        ScreenShots.assertPaymentFootInView(compose, "cover-light-payment-sheet", "money-sheet-done")
        // Found and fixing week 9, A5 (g04 9): the fourth mark sat sliced behind Done; at rest no chip is cut by the foot.
        assertPaymentChipsNotCut("cover-light-payment-sheet")
    }

    /**
     * Found and fixing week 9, A5 (g04 9): every category chip, New category and mark on the payment sheet is drawn wholly
     * inside its scrolling body or wholly beyond its edges, never sliced by the body's foot over Done.
     */
    private fun assertPaymentChipsNotCut(shot: String) =
        assertNoneCutByBody(shot, "money-sheet-body", "money-sheet-cat-", "money-sheet-mark-", "money-sheet-new")

    /**
     * Found and fixing week 9, A5 (g04 9, g03 6): every node whose tag starts with one of [prefixes] (a whole tag ends
     * with no "-") is drawn wholly inside the sheet's scrolling [bodyTag] or wholly beyond its edges, never sliced by it.
     */
    private fun assertNoneCutByBody(shot: String, bodyTag: String, vararg prefixes: String) {
        val body = compose.onNodeWithTag(bodyTag).fetchSemanticsNode().boundsInRoot
        val chip = SemanticsMatcher("a sheet's chip or field") {
            val t = it.config.getOrNull(SemanticsProperties.TestTag) ?: return@SemanticsMatcher false
            prefixes.any { p -> if (p.endsWith("-")) t.startsWith(p) else t == p }
        }
        val nodes = compose.onAllNodes(chip, useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue(nodes.size >= 4, "$shot: the sheet's chips weren't found")
        for (n in nodes) {
            val top = n.positionInRoot.y
            val bottom = top + n.size.height
            val inside = top >= body.top - 1f && bottom <= body.bottom + 1f
            val beyond = bottom <= body.top + 1f || top >= body.bottom - 1f
            assertTrue(inside || beyond,
                "$shot: the body's foot cuts ${n.config.getOrNull(SemanticsProperties.TestTag)} (top $top, bottom $bottom) in $body")
        }
    }

    private fun tap(tag: String) {
        compose.onNodeWithTag(tag, useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }

    /** His own categories (Meka 2026-10-26 23:18, "a Vape category"): + New category, name, colour, icon, Create. */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun aNewCategoryOfHisOwnTakesThePayee() {
        val core = open(ThemeChoice.DARK)
        // Walk-through 2026-11-15, A13: Treats is made from Costa Coffee, as in the category's own shots (its sheet's
        // "1 payee · … of £10"); it was made from Corner Stores' −£55.60 here.
        val id = tapNewest(core, "Costa Coffee")
        assertTrue(shows("money-sheet-new"), "no + New category chip")
        tap("money-sheet-new")
        assertTrue(shows("money-new-category"), "the New category form didn't open")
        // Week 8, A15: Done leads until the category has a name, then Create does and Done is outlined.
        ScreenShots.assertPaymentSheetGold(compose, "the New category form without a name", inInk = 1)
        compose.onNode(hasSetTextAction() and hasAnyAncestor(hasTestTag("money-new-name")), useUnmergedTree = true).performTextInput("Treats")
        settle()
        tap("money-new-tone-3")
        tap("money-new-icon-cup")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-new-category"))
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-new-category")
        ScreenShots.assertPaymentSheetGold(compose, "cover-dark-new-category", inInk = 1, createLeads = true)
        ScreenShots.assertPaymentFootInView(compose, "cover-dark-new-category", "money-new-cancel", "money-new-create", "money-sheet-done")
        // Found and fixing week 9, A5 slice 5 (g03 6): with the form open, "Side hustle" sat sliced by Cancel · Create.
        assertNoneCutByBody("cover-dark-new-category", "money-sheet-body", *NEW_FORM, "money-sheet-mark-")
        tap("money-new-create")
        var i = 0
        while (core.moneyView.value.month?.txns?.firstOrNull { it.id == id }?.categoryLabel != "Treats" && i++ < 160) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
        }
        settle()
        val v = core.moneyView.value
        val own = v.ownCategories.singleOrNull() ?: fail("the category wasn't made")
        assertEquals("Treats", own.name)
        assertEquals(3, own.tone)
        assertEquals("Treats", v.month!!.txns.first { it.id == id }.categoryLabel)
        // The form closed and the chips are back with his category lit.
        if (shows("money-new-category")) fail("the form stayed open after Create")
        awaitTag("money-sheet-cat-${own.key}", "no chip for his new category")
        awaitTag("money-sheet-undo", "no Undo after making it")
        ScreenShots.assertPaymentSheetGold(compose, "cover-dark-new-category-made", inInk = 10)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-new-category-made"))
    }

    private fun waitFor(core: MekaCore, done: () -> Boolean) {
        var i = 0
        while (!done() && i++ < 80) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
        }
        settle()
    }

    /** Week 8, A15: Save is the Edit category sheet's one gold thing; at least [inInk] other things on it say they're not. */
    private fun assertOwnSheetGold(name: String, inInk: Int, gold: List<String> = listOf("money-own-save")) {
        fun marked(gold: Boolean) = compose.onAllNodes(
            SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, gold).and(hasAnyAncestor(hasTestTag("money-own-sheet"))), useUnmergedTree = true,
        ).fetchSemanticsNodes()
        assertEquals(gold, marked(true).map { it.config.getOrNull(SemanticsProperties.TestTag) ?: "unnamed" }, "$name: gold on the sheet")
        assertTrue(marked(false).size >= inInk, "$name: only ${marked(false).size} things beside Save checked for gold, not $inInk")
    }

    /** Slice 3: Accounts → YOUR CATEGORIES; a tap opens the category's sheet: edit, hide from the ring, merge, delete. */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun hisCategoriesAreManagedFromAccounts() {
        val core = open(ThemeChoice.DARK)
        val costa = core.moneyView.value.month!!.txns.first { it.merchant == "Costa Coffee" }
        runBlocking { check(!core.addMoneyCategory("Treats", 3, "CUP", costa.id).refused) }
        settle()
        compose.onNodeWithContentDescription(MoneyTabs.spoken(MoneyTab.ACCOUNTS, false)).performSemanticsAction(SemanticsActions.OnClick)
        settle()
        val own = core.moneyView.value.ownRows.single()
        compose.mainClock.autoAdvance = true
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("money-own-card"))
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        settle()
        assertTrue(shows("money-own-${own.id}"), "no row for his category on Accounts")
        tap("money-own-${own.id}")
        assertTrue(shows("money-own-sheet"), "the category's sheet didn't open")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-own-category"))
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-own-category")
        assertOwnSheetGold("cover-dark-own-category", inInk = 3)
        // Found and fixing week 6, A3 (A12 still): with the colour and icon folded into one row, the name and the cap field
        // are whole between the head and Cancel · Save on the cover, never half a "Treats" or a hint cut by the foot.
        assertWholeInBody("money-new-name", "cover-dark-own-category")
        assertWholeInBody("money-own-cap-field", "cover-dark-own-category")
        assertWholeInBody("money-new-look", "cover-dark-own-category")
        // Found and fixing week 9, A5 slice 5 (g03 6): at rest no Merge chip, field or pill is sliced by Cancel · Save.
        assertNoneCutByBody("cover-dark-own-category", "money-own-body", *OWN_SHEET)
        if (shows("money-new-tone-0")) fail("the colours show before Change, so the sheet is as tall as before")
        // Walk-through A26: Cancel · Save sit at the sheet's foot, below Hide from the ring and the cap (never between the
        // form and them), the form draws no buttons of its own, and the sheet stops short of the screen's top edge.
        if (shows("money-new-create") || shows("money-new-cancel")) fail("the edit form still has its own Cancel / Save mid-sheet")
        val sheet = compose.onNodeWithTag("money-own-sheet").fetchSemanticsNode().boundsInRoot
        val hide = compose.onNodeWithTag("money-own-hide", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val foot = compose.onNodeWithTag("money-own-foot").fetchSemanticsNode().boundsInRoot
        assertTrue(foot.top >= hide.bottom, "Cancel / Save sit above Hide from the ring: foot $foot, hide $hide")
        assertTrue(foot.bottom <= sheet.bottom + 1f, "Cancel / Save run off the sheet: foot $foot in $sheet")
        assertTrue(sheet.top >= 16f, "the sheet sits against the screen's top edge: $sheet")
        tap("money-own-hide")
        waitFor(core) { core.moneyView.value.ownRows.firstOrNull()?.hidden == true }
        assertTrue(core.moneyView.value.ownRows.single().hidden, "Hide from the ring didn't land")
        // Flaky on CI 2026-12-20 (run 50608857793): the core had the hide but the sheet's Undo bar hadn't drawn, so one
        // fewer thing was counted; wait for the bar before counting.
        awaitTag("money-own-undo", "no Undo after Hide from the ring")
        assertOwnSheetGold("hidden from the ring", inInk = 4)
        tap("money-own-delete")
        assertTrue(shows("money-own-delete-yes"), "Delete didn't ask first")
        // Found and fixing week 9, A11 (g03 7): the question and its Delete · Keep it are one card; Cancel · Save step
        // aside while it asks and Hide's old line with Undo goes, so two buttons show, not four and a stale toast.
        assertTrue(shows(OWN_DELETE_CARD_TAG), "Delete's question isn't in a card")
        val card = compose.onNodeWithTag(OWN_DELETE_CARD_TAG, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        for (t in listOf("money-own-delete-yes", "money-own-keep")) {
            val b = compose.onNodeWithTag(t, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertTrue(b.top >= card.top && b.bottom <= card.bottom + 1f, "$t sits outside Delete's card: $b in $card")
        }
        for (t in listOf("money-own-cancel", "money-own-save", "money-own-undo")) if (shows(t)) fail("$t still shows while Delete asks")
        assertOwnSheetGold("cover-dark-own-category-delete", inInk = 3, gold = emptyList())
        compose.mainClock.autoAdvance = true
        compose.onNodeWithTag("money-own-delete-yes", useUnmergedTree = true).performScrollTo()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        settle()
        assertWholeInBody("money-own-delete-yes", "cover-dark-own-category-delete")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-own-category-delete"))
        tap("money-own-delete-yes")
        waitFor(core) { core.moneyView.value.ownRows.isEmpty() }
        assertTrue(core.moneyView.value.ownRows.isEmpty(), "the category wasn't deleted")
        assertEquals("Other", core.moneyView.value.month!!.txns.first { it.id == costa.id }.categoryLabel)
        if (shows("money-own-sheet")) fail("the sheet stayed open after Delete")
    }

    /** Walk-through A26: the sheet's Save renames it and closes; Save with nothing changed only closes, Cancel keeps the old name. */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun saveAtTheFootRenamesAndCloses() {
        val core = open(ThemeChoice.DARK)
        val costa = core.moneyView.value.month!!.txns.first { it.merchant == "Costa Coffee" }
        runBlocking { check(!core.addMoneyCategory("Treats", 3, "CUP", costa.id).refused) }
        settle()
        compose.onNodeWithContentDescription(MoneyTabs.spoken(MoneyTab.ACCOUNTS, false)).performSemanticsAction(SemanticsActions.OnClick)
        settle()
        val own = core.moneyView.value.ownRows.single()
        compose.mainClock.autoAdvance = true
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("money-own-card"))
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        settle()
        tap("money-own-${own.id}")
        val name = hasSetTextAction() and hasAnyAncestor(hasTestTag("money-new-name"))
        compose.onNode(name, useUnmergedTree = true).performTextReplacement("Snacks")
        settle()
        tap("money-own-cancel")
        if (shows("money-own-sheet")) fail("Cancel didn't close the sheet")
        assertEquals("Treats", core.moneyView.value.ownRows.single().name, "Cancel saved the new name")
        tap("money-own-${own.id}")
        tap("money-own-save")
        if (shows("money-own-sheet")) fail("Save with nothing changed didn't close the sheet")
        assertEquals("Treats", core.moneyView.value.ownRows.single().name)
        tap("money-own-${own.id}")
        compose.onNode(name, useUnmergedTree = true).performTextReplacement("Snacks")
        settle()
        tap("money-own-save")
        waitFor(core) { core.moneyView.value.ownRows.firstOrNull()?.name != "Treats" }
        if (shows("money-own-sheet")) fail("Save didn't close the sheet")
        assertEquals("Snacks", core.moneyView.value.ownRows.single().name, "Save didn't rename it")
    }

    /**
     * His categories in caps: MONTHLY CAP in the category's sheet; "£15" caps it and its bar shows this month against it
     * (the shared month's October Costas: £3.20, £3.40 and £3.40).
     */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun aMonthlyCapOnHisCategory() {
        val core = open(ThemeChoice.DARK)
        val costa = core.moneyView.value.month!!.txns.first { it.merchant == "Costa Coffee" }
        runBlocking { check(!core.addMoneyCategory("Treats", 3, "CUP", costa.id).refused) }
        settle()
        compose.onNodeWithContentDescription(MoneyTabs.spoken(MoneyTab.ACCOUNTS, false)).performSemanticsAction(SemanticsActions.OnClick)
        settle()
        val own = core.moneyView.value.ownRows.single()
        compose.mainClock.autoAdvance = true
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("money-own-card"))
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        settle()
        tap("money-own-${own.id}")
        assertTrue(shows("money-own-cap-field"), "no MONTHLY CAP field in the category's sheet")
        // Found and fixing week 7, A6: the line with Undo adds its own height to the sheet instead of taking it from the
        // body, which had squeezed the Merge chips under its fade (reading as the bar covering them).
        val bodyBefore = compose.onNodeWithTag("money-own-body").fetchSemanticsNode().boundsInRoot
        assertTrue(mergeChipsWholeInBody().isNotEmpty(), "no Merge chip shows whole in the sheet before the cap")
        val field = hasSetTextAction() and hasAnyAncestor(hasTestTag("money-own-cap-field"))
        compose.onNode(field, useUnmergedTree = true).performTextInput("£15")
        // The field's Done reads what was typed from the last composition, so let it recompose first.
        settle()
        compose.onNode(field, useUnmergedTree = true).performImeAction()
        waitFor(core) { core.moneyView.value.ownRows.firstOrNull()?.cap != null }
        settle()
        val cap = core.moneyView.value.ownRows.single().cap ?: fail("the cap didn't land")
        assertEquals("£10 of £15", cap.amount)
        assertTrue(shows("money-own-cap"), "the cap's bar didn't show in the sheet")
        assertOwnSheetGold("cover-dark-own-category-cap", inInk = 5)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-own-category-cap"))
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-own-category-cap")
        // Walk-through 2026-11-08, A17: with the sheet scrolled to the cap, the category's head is still whole at the
        // sheet's top (not a sliver of it over "Edit category"), and the scrolling body starts below it.
        val sheet = compose.onNodeWithTag("money-own-sheet").fetchSemanticsNode().boundsInRoot
        val head = compose.onNodeWithTag("money-own-head", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val body = compose.onNodeWithTag("money-own-body").fetchSemanticsNode().boundsInRoot
        assertTrue(head.top >= sheet.top && head.height > 0f, "the category's head isn't whole at the sheet's top: $head in $sheet")
        assertTrue(body.top >= head.bottom - 1f, "the sheet's body scrolls over its head: body $body, head $head")
        // Found and fixing week 6, A3 (A12 still): after the cap lands, its name field, its bar and its line all read whole:
        // nothing has scrolled under the head and the bar isn't hidden behind the line with Undo.
        assertWholeInBody("money-new-name", "cover-dark-own-category-cap")
        assertWholeInBody("money-own-cap", "cover-dark-own-category-cap")
        val bodyAfter = compose.onNodeWithTag("money-own-body").fetchSemanticsNode().boundsInRoot
        assertTrue(bodyAfter.height >= bodyBefore.height - 1f,
            "the line with Undo took its room from the sheet's body: ${bodyBefore.height} px before, ${bodyAfter.height} px after")
        assertTrue(mergeChipsWholeInBody().isNotEmpty(), "no Merge chip shows whole in the sheet once the line with Undo shows")
        // Found and fixing week 8, A7: with the line with Undo up, the body's lower edge cuts no row beside it: every Merge
        // chip and Delete is drawn wholly inside the body or wholly beyond it (measured unclipped, so a chip sliced by the
        // edge fails), and the cap's bar is drawn whole above them.
        val targets = MoneyOwnCategories.mergeTargets(core.moneyView.value.ownCategories, own.id).map { "money-own-merge-${it.key}" }
        for (tag in targets + "money-own-delete") assertNotCutByBody(tag, "cover-dark-own-category-cap")
        assertDrawnWholeInBody("money-own-cap", "cover-dark-own-category-cap")
        // Found and fixing week 5, A12: the cap's line with Undo is a bar above Cancel · Save, not a line mid-sheet.
        val bar = compose.onNodeWithTag("money-own-said-bar").fetchSemanticsNode().boundsInRoot
        val foot = compose.onNodeWithTag("money-own-foot").fetchSemanticsNode().boundsInRoot
        assertTrue(bar.top >= body.bottom - 1f && bar.bottom <= foot.top + 1f,
            "the cap's line isn't a bar between the body and Cancel · Save: bar $bar, body $body, foot $foot")
        val line = compose.onNodeWithTag("money-own-said", useUnmergedTree = true).fetchSemanticsNode()
            .config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }.orEmpty().replace('\u00A0', ' ').replace("\u2060", "")
        assertTrue(line.startsWith("Treats capped at £15"), "the bar says \"$line\"")
        tap("money-own-undo")
        waitFor(core) { core.moneyView.value.ownRows.firstOrNull()?.cap == null }
        assertTrue(!shows("money-own-said-bar"), "the bar stayed after Undo")
    }

    /** Needs and wants: the sheet's Need toggle marks the payee; Spending's "Needs vs wants" chip splits the month in two. */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun theNeedToggleAndTheNeedsView() {
        val core = open(ThemeChoice.DARK)
        // Walk-through 2026-11-15, A13: the Need toggle is tried on a grocery payment, so the Needs vs wants shot isn't
        // uncategorised money filed as a Need (the toggle had made Other a need). The shared month's Tesco is Groceries.
        val tesco = core.moneyView.value.month!!.txns.first { it.merchant.startsWith("Tesco") }
        assertEquals("groceries", tesco.category, "the shared month's Tesco isn't Groceries")
        val id = tapNewest(core, tesco.merchant)
        assertTrue(shows("money-sheet-mark-need"), "no Need toggle")
        val was = core.moneyView.value.month!!.txns.first { it.id == id }.need
        tap("money-sheet-mark-need")
        waitFor(core) { core.moneyView.value.month?.txns?.firstOrNull { it.id == id }?.needMarked == true }
        val now = core.moneyView.value.month!!.txns.first { it.id == id }
        assertEquals(!was, now.need, "Need didn't flip")
        assertTrue(now.needMarked)
        assertTrue(shows("money-sheet-undo"), "no Undo after Need")
        // Undo puts Groceries back as a need, so the view shows the month as it is: groceries a need, the coffee a want.
        tap("money-sheet-undo")
        waitFor(core) { core.moneyView.value.month?.txns?.firstOrNull { it.id == id }?.need == was }
        assertEquals(was, core.moneyView.value.month!!.txns.first { it.id == id }.need, "Undo didn't put Need back")
        tap("money-sheet-done")
        compose.mainClock.autoAdvance = true
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("money-view-needs"))
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        settle()
        assertTrue(shows("money-view-needs"), "no Needs vs wants chip on Spending")
        // A19: "All N ›" beside the chips sits on their centre line (it was xs/2 above it).
        if (shows("money-cats-all")) {
            fun mid(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.center.y
            val off = kotlin.math.abs(mid("money-cats-all") - mid("money-view-needs"))
            assertTrue(off <= 1.5f, "\"All\" is ${off}px off the chips' centre line")
        }
        tap("money-view-needs")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-needs-wants"))
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-needs-wants")
        // Walk-through 2026-11-22 A12: "£91 over September by the 21st" sat on the ring here.
        ScreenShots.assertInsideRing(compose, "cover-dark-needs-wants")
        // A15: "2 payments without a / category" and "Income · Current / account" left a word alone on the cover.
        val m15 = core.moneyView.value.month!!
        val lines15 = listOfNotNull(m15.unsorted?.line) + m15.txns.flatMap { listOf(os.meka.core.domain.MoneyPaymentSheet.rowLine(it), os.meka.core.domain.MoneyPaymentSheet.rowLine(it, showDay = false)) }
        ScreenShots.assertNoLoneWords(compose, "cover-dark-needs-wants", lines15)
        // Walk-through 2026-11-22, A22: "Groceries · / Current account" ended a line on the dot; it breaks at one now.
        ScreenShots.assertNoDotEndingALine(compose, "cover-dark-needs-wants", lines15)
        compose.mainClock.autoAdvance = true
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasContentDescription("Wants, ", substring = true))
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        settle()
        assertTrue(compose.onAllNodes(hasContentDescription("Needs, ", substring = true)).fetchSemanticsNodes().isNotEmpty(), "no Needs row")
        val needs = core.moneyView.value.month!!.spending!!.needs!!.rows
        assertTrue(needs.first { it.key == "needs" }.note.contains("Groceries"), "Groceries isn't under Needs: $needs")
        assertTrue(needs.none { it.note.contains("Other") && it.key == "needs" }, "uncategorised money is under Needs: $needs")
        tap("money-view-categories")
    }

    /** [tag] lies wholly inside the Edit category sheet's visible body: not under its head, not under the bar or the foot. */
    /** The Edit category sheet's Merge chips that show whole inside its scrolling body, by test tag. */
    private fun mergeChipsWholeInBody(): Set<String> {
        val body = compose.onNodeWithTag("money-own-body").fetchSemanticsNode().boundsInRoot
        val chip = SemanticsMatcher("a Merge chip") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("money-own-merge-") == true }
        return compose.onAllNodes(chip, useUnmergedTree = true).fetchSemanticsNodes()
            .filter { it.boundsInRoot.height > 0f && it.boundsInRoot.top >= body.top - 1f && it.boundsInRoot.bottom <= body.bottom + 1f }
            .mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }.toSet()
    }

    /** [tag]'s whole, unclipped box lies inside the sheet's body: nothing of it cut by the body's edges (week 8, A7). */
    private fun assertDrawnWholeInBody(tag: String, shot: String) {
        val body = compose.onNodeWithTag("money-own-body").fetchSemanticsNode().boundsInRoot
        val node = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()
        val top = node.positionInRoot.y
        val bottom = top + node.size.height
        assertTrue(node.size.height > 0 && top >= body.top - 1f && bottom <= body.bottom + 1f,
            "$shot: $tag (top $top, bottom $bottom) isn't drawn whole in the sheet's body $body")
    }

    /** [tag] is drawn wholly inside the sheet's body or wholly beyond its edges, never sliced by one (week 8, A7). */
    private fun assertNotCutByBody(tag: String, shot: String) {
        val body = compose.onNodeWithTag("money-own-body").fetchSemanticsNode().boundsInRoot
        val node = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()
        val top = node.positionInRoot.y
        val bottom = top + node.size.height
        val inside = top >= body.top - 1f && bottom <= body.bottom + 1f
        val beyond = bottom <= body.top + 1f || top >= body.bottom - 1f
        assertTrue(inside || beyond, "$shot: the body's edge cuts $tag (top $top, bottom $bottom) in $body")
    }

    /** Found and fixing week 10, A1 (g05 3): when [heading] shows in the sheet's body, [under] (what it heads) shows whole there too. */
    private fun assertHeadingNotAlone(shot: String, heading: String, under: String) {
        val body = compose.onNodeWithTag("money-own-body").fetchSemanticsNode().boundsInRoot
        val h = compose.onNodeWithTag(heading, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val u = compose.onNodeWithTag(under, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val headingIn = h.bottom > body.top + 1f && h.top < body.bottom - 1f
        if (headingIn) assertTrue(u.top >= body.top - 1f && u.bottom <= body.bottom + 1f,
            "$shot: $heading shows at ${h.top}..${h.bottom} but $under ($u) isn't whole in the body $body")
    }

    private fun assertWholeInBody(tag: String, shot: String) {
        val body = compose.onNodeWithTag("money-own-body").fetchSemanticsNode().boundsInRoot
        val n = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()
        val node = n.boundsInRoot
        // Where it really is, unclipped, and where the sheet's other pieces sit, so a failure says which way it went.
        fun at(t: String) = compose.onAllNodesWithTag(t, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
            ?.let { "$t at ${it.positionInRoot.y}+${it.size.height}" } ?: "$t absent"
        assertTrue(node.top >= body.top - 1f && node.bottom <= body.bottom + 1f,
            "$shot: $tag $node isn't whole in the sheet's body $body; " +
                listOf(tag, "money-own-head", "money-own-cap-label", "money-own-cap", "money-own-hide", "money-own-merge-label").joinToString { at(it) })
    }

    /** Found and fixing week 6, A3: Change on the folded "Colour and icon" row opens the colours and icons; a pick ticks. */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun theColourAndIconOpenFromTheirRow() {
        val core = open(ThemeChoice.DARK)
        val costa = core.moneyView.value.month!!.txns.first { it.merchant == "Costa Coffee" }
        runBlocking { check(!core.addMoneyCategory("Treats", 3, "CUP", costa.id).refused) }
        settle()
        compose.onNodeWithContentDescription(MoneyTabs.spoken(MoneyTab.ACCOUNTS, false)).performSemanticsAction(SemanticsActions.OnClick)
        settle()
        val own = core.moneyView.value.ownRows.single()
        compose.mainClock.autoAdvance = true
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("money-own-card"))
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        settle()
        tap("money-own-${own.id}")
        assertEquals(MoneyOwnCategories.lookSpoken(own.tone, own.icon),
            compose.onNodeWithTag("money-new-look").fetchSemanticsNode().config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString())
        tap("money-new-look")
        if (shows("money-new-look")) fail("the row stayed after Change")
        assertTrue(shows("money-new-tone-0") && shows("money-new-icon-cup"), "Change didn't open the colours and icons")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-own-category-look"))
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-own-category-look")
        // Slice 5 (g03 6): the opened colours and icons push the cap field down; it waits whole below, never cut by the foot.
        assertNoneCutByBody("cover-dark-own-category-look", "money-own-body", *OWN_SHEET)
        // Week 10, A1 (g05 3): MONTHLY CAP sat on Cancel · Save with its field waiting below; a heading in view has its field.
        assertHeadingNotAlone("cover-dark-own-category-look", "money-own-cap-label", "money-own-cap-field")
        tap("money-new-tone-0")
        tap("money-own-save")
        waitFor(core) { core.moneyView.value.ownRows.firstOrNull()?.tone == 0 }
        assertEquals(0, core.moneyView.value.ownRows.single().tone, "the colour picked after Change didn't save")
    }

}
