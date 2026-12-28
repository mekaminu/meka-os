package os.meka.android.screens

import android.os.Looper
import os.meka.android.ask.AskBarCut
import os.meka.android.ask.AskBarShown
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import os.meka.android.designsystem.MekaSpace
import kotlin.math.abs
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.assertFalse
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
import os.meka.core.domain.MoneyCategory
import os.meka.core.domain.MoneyChat
import os.meka.core.domain.MoneyForecast
import os.meka.core.domain.MoneySave
import os.meka.core.domain.MoneyTab
import os.meka.core.domain.MoneyTabs
import os.meka.core.facade.MekaCore
import os.meka.core.domain.AskContext
import os.meka.core.domain.MoneyChatObi
import os.meka.core.domain.MoneyChatSpoken
import os.meka.core.domain.TalkTurn
import os.meka.core.facade.AiApi
import os.meka.core.facade.AskReply
import os.meka.core.sync.InMemoryReplicaStore
import os.meka.core.sync.InMemoryServerOpStore
import os.meka.core.sync.PullRequest
import os.meka.core.sync.PushRequest
import os.meka.core.sync.SyncService
import os.meka.core.sync.SyncTransport
import os.meka.core.wire.MoneyChatCodec

/**
 * Money redesign, Ask Obi (slice 1): the bar under the tabs on every Money tab opens Obi · money; a Try question is
 * answered on the device with its buttons, and Make it a goal makes the goal (Undo in the sheet's line). Shot on the
 * cover screen and the open Fold in Dark. Invented data (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class MoneyChatScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London

    private companion object {
        const val SETTLE_MS = 3_000L
        val CURRENT = "Date,Description,Amount\n" +
            listOf(7, 8, 9, 10).joinToString("") { m ->
                val mm = m.toString().padStart(2, '0')
                "01/$mm/2026,OAKFIELD COUNCIL TAX,-142.00\n" +
                    "05/$mm/2026,SALARY OAKFIELD LTD,2500.00\n" +
                    "09/$mm/2026,TESCO STORES 2041,-64.90\n" +
                    "15/$mm/2026,STREAMLY.COM,-10.99\n" +
                    // The same months as Plan's shots (walk-through A12), so Ask Obi's what-if and Plan's agree.
                    (if (m < 10) "28/$mm/2026,TESCO STORES 2041,-58.20\n" else "")
            } +
            (1..12).joinToString("") { d -> "${d.toString().padStart(2, '0')}/10/2026,COSTA COFFEE,-4.80\n" }
    }

    /** Slice 2: a server whose AI answers the money chat (sync goes to an in-memory server). */
    private class ObiServer : SyncTransport, AiApi {
        private val sync = SyncService(InMemoryServerOpStore())
        val asked = mutableListOf<MoneyChatCodec.Request>()
        /** Obi's invented answer; [askObiAQuestionTheRulesCantAnswer] builds it from the month Spending shows. */
        var answer = "Yes, a little."
        override suspend fun push(request: PushRequest) = sync.push(request)
        override suspend fun pull(request: PullRequest) = sync.pull(request)
        override suspend fun ask(question: String, context: AskContext, history: List<TalkTurn>, voice: Boolean): AskReply =
            AskReply.Unavailable("off", null)
        override suspend fun moneyChat(request: MoneyChatCodec.Request): MoneyChatCodec.Response {
            asked += request
            return MoneyChatCodec.Response("answered", answer)
        }
    }

    /** [shotMonth]: open on [MoneyShotMonth], the month Spending's shots show, instead of this test's [CURRENT]. */
    private fun open(transport: SyncTransport? = null, shotMonth: Boolean = false): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, ThemeChoice.DARK)
        val core = MekaCore(
            householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = transport,
            secureRandom = Random(43), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
        )
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            core.openMoney()
            if (shotMonth) MoneyShotMonth.fill(core) else check(!core.importMoneyStatement("Current account", CURRENT).refused)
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

    /** Week 9 A15: each drawn node's LitGold whose test tag matches [tag], in order. */
    private fun litGold(tag: (String) -> Boolean): List<Boolean> =
        compose.onAllNodes(SemanticsMatcher("tag") { n -> n.config.getOrNull(SemanticsProperties.TestTag)?.let(tag) == true }, useUnmergedTree = true)
            .fetchSemanticsNodes().mapNotNull { it.config.getOrNull(os.meka.android.ask.LitGoldKey) }

    private fun shows(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun showsText(text: String) = compose.onAllNodes(ScreenShots.plainText(text, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun tap(tag: String) {
        compose.onNodeWithTag(tag, useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }

    /** The core answers off the main thread: tick until [done]. */
    private fun until(core: MekaCore, done: () -> Boolean) {
        repeat(40) { if (!done()) { Thread.sleep(50); runBlocking { core.tick() }; settle() } }
    }

    /** Walk-through 2026-11-02 A8: a mic is a whole 48 dp round target, never a sliver squeezed by the field. */
    private fun assertFullSizeMic(tag: String) {
        val b = compose.onNodeWithTag(tag, useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(b.width >= MekaSpace.touch - 0.5.dp && b.height >= MekaSpace.touch - 0.5.dp,
            "$tag is ${b.width} × ${b.height}, under a ${MekaSpace.touch} target")
        assertTrue(abs((b.width - b.height).value) < 1f, "$tag isn't round: ${b.width} × ${b.height}")
    }

    /** The Ask Obi bar draws [words] (any, when null) and none of them is cut. */
    private fun assertBarWhole(words: String?) {
        settle()
        val c = compose.onAllNodesWithTag("money-ask-bar", useUnmergedTree = true).fetchSemanticsNodes().first().config
        val shown = c.getOrNull(AskBarShown)
        if (words != null) assertEquals(words, shown, "the Ask Obi bar's words")
        assertTrue(shown == MoneyChat.BAR || shown == MoneyChat.BAR_SHORT, "the Ask Obi bar says \"$shown\"")
        assertEquals(false, c.getOrNull(AskBarCut), "the Ask Obi bar's \"$shown\" is cut")
    }

    /** The first Try chip's what-if is at the shared month's slider start, as on Plan's save card and every chat shot. */
    private fun assertTryChipOnShotMonth(shot: String) {
        val chip = compose.onNodeWithTag("money-chat-try-0", useUnmergedTree = true).fetchSemanticsNode()
            .config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }.orEmpty()
        val amount = os.meka.core.domain.MoneyRules.fmt(MoneyShotMonth.SAVE_START_PENCE)
        assertTrue(chip.replace('\u00A0', ' ').contains("What if I save $amount a month"), "$shot: the Try chip isn't the shared month's $amount: $chip")
    }

    private fun pick(tab: MoneyTab) {
        compose.onNodeWithContentDescription(MoneyTabs.spoken(tab, chosen = false), useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun askObiAnswersAWhatIfAndMakesTheGoal() {
        // Found and fixing week 5, A5 (g1a 5): this shot's own July–September left £2,220 a month, so Obi's "spare in an
        // average month" was £50 under Plan's (£2,110 on the shared month); it opens on the shared month too.
        val core = open(shotMonth = true)
        assertTrue(shows("money-ask-bar"), "the Ask Obi bar isn't on Spending")
        // Walk-through 2026-11-15 A14: on the cover the bar stopped at "“What"; it shows its first question whole instead.
        assertBarWhole(MoneyChat.BAR_SHORT)
        pick(MoneyTab.BILLS)
        assertTrue(shows("money-ask-bar"), "the Ask Obi bar isn't on Bills")
        tap("money-ask-bar")
        until(core) { shows("money-chat-try-0") }
        assertTrue(shows("money-chat-sheet"), "the chat's sheet didn't open")
        assertTrue(showsText(MoneyChat.HELLO), "Obi's hello isn't in the chat")
        assertTrue(shows("money-chat-try-0"), "no Try questions")
        assertTryChipOnShotMonth("cover-dark-ask-obi")
        assertFullSizeMic("money-chat-mic")
        // Week 9 A15 (g03 8): before any answer the chat's one gold is Done; the mic at rest is the strong ink.
        assertEquals(listOf(true), litGold { it == "money-chat-sheet-done" }, "Done should be gold before any answer")
        assertEquals(listOf(false), litGold { it == "money-chat-mic" }, "the mic at rest shouldn't be gold")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-ask-obi"))
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-ask-obi")

        fun drawn(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()
            .config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }.orEmpty()
        val question = drawn("money-chat-try-0")
        tap("money-chat-try-0")
        until(core) { shows("money-chat-answer-0") }
        assertTrue(showsText("a month for 6 months adds up to"), "the what-if wasn't answered")
        val base = core.moneyView.value.save ?: fail("no save base")
        val left = base.leftPence ?: fail("the shared month should make a forecast")
        assertEquals(MoneyShotMonth.FORECAST_LEFT_PENCE, MoneyForecast.roundTen(left), "Obi's average month isn't Plan's")
        // Found and fixing week 9, A1 (g05 3): after the month's Christmas goal's £180 a month, as on Plan.
        val aside = os.meka.core.domain.MoneyGoalsAside.of(base.goals)
        val spare = os.meka.core.domain.MoneyRules.fmt(MoneySave.spareAfter(base.startPence, left, aside.pence))
        // The answer glues its words with no-break spaces (no lone words), so it's read as plain text.
        assertTrue(showsText("leaves about $spare spare"), "Obi's spare isn't Plan's $spare: ${drawn("money-chat-answer-0")}")
        // Found and fixing week 4, A16 (and week 5, A15): "not financial advice" is the Money tab's foot only; the answer doesn't say it.
        assertFalse(drawn("money-chat-answer-0").contains("financial advice", ignoreCase = true), "the answer repeats the foot's not financial advice")
        assertTrue(shows("money-chat-act-goal-0"), "no Make it a goal under the answer")
        // Week 9 A15 (g03 8): the answer wore its buttons, the mic and Done in gold; now its first button is the one gold.
        val acts = litGold { it.startsWith("money-chat-act-") }
        assertEquals(1, acts.count { it }, "exactly one of the answer's buttons should be gold: $acts")
        assertEquals(listOf(true), litGold { it == "money-chat-act-goal-0" }, "Make it a goal (the answer's first) should be the gold one")
        assertEquals(listOf(false), litGold { it == "money-chat-sheet-done" }, "Done steps back while the answer offers a button")
        assertEquals(listOf(false), litGold { it == "money-chat-mic" }, "the mic at rest shouldn't be gold")
        // Week 10 A9 (g04 6): his own question's bubble was gold-tinted beside the answer's gold button.
        assertEquals(listOf(false), litGold { it == "money-chat-question-0" }, "his question's bubble shouldn't be gold")
        // Found and fixing week 10, A2 (g04 10): the fourth Try chip ran under the privacy foot; under an answer two stay.
        assertTrue(shows("money-chat-try-${MoneyChat.TRIES_AFTER_ANSWER - 1}"), "under the answer fewer than ${MoneyChat.TRIES_AFTER_ANSWER} Try chips")
        assertFalse(shows("money-chat-try-${MoneyChat.TRIES_AFTER_ANSWER}"), "under the answer more than ${MoneyChat.TRIES_AFTER_ANSWER} Try chips")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-ask-obi-answer"))
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-ask-obi-answer")
        // Walk-through A28 slice 5: "for 6 / months?" and "Not / financial advice." left a word alone or ending a line.
        val lines = listOf(question, drawn("money-chat-answer-0"), MoneyChat.FOOT)
        ScreenShots.assertNoLoneWords(compose, "cover-dark-ask-obi-answer", lines)
        ScreenShots.assertNoDotStartingALine(compose, "cover-dark-ask-obi-answer", lines)
        // Found and fixing week 9, A5 (g03 8): the privacy line was the scrolling turns' last line, cut by Done. It is the
        // sheet's foot now: drawn once, whole on screen, right over Done.
        assertEquals(1, compose.onAllNodes(ScreenShots.plainText(MoneyChat.FOOT.take(24), substring = true), useUnmergedTree = true)
            .fetchSemanticsNodes().size, "the privacy line isn't drawn exactly once")
        val foot = compose.onNodeWithTag("money-chat-sheet-foot", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val doneAt = compose.onNodeWithTag("money-chat-sheet-done", useUnmergedTree = true).getUnclippedBoundsInRoot()
        val screen = compose.onRoot().getUnclippedBoundsInRoot()
        assertTrue(foot.bottom <= doneAt.top + 0.5.dp && foot.top >= screen.top && doneAt.bottom <= screen.bottom,
            "the privacy line isn't whole over Done: line ${foot.top}–${foot.bottom}, Done from ${doneAt.top}, screen to ${screen.bottom}")

        tap("money-chat-act-goal-0")
        until(core) { showsText("Made a goal: Save") }
        assertTrue(showsText("Made a goal: Save"), "Make it a goal didn't make one")
        assertTrue(core.goalsView.value.goals.any { it.title.startsWith("Save £") }, "the goal isn't in Goals")
    }

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun askObiOnTheOpenFold() {
        val core = open(shotMonth = true)
        // A14: with the room, the open Fold keeps both questions; either way nothing is cut.
        assertBarWhole(null)
        tap("money-ask-bar")
        until(core) { shows("money-chat-try-0") }
        tap("money-chat-try-1")
        until(core) { shows("money-chat-answer-0") }
        assertTrue(shows("money-chat-answer-0"), "Can I afford wasn't answered")
        assertFullSizeMic("money-chat-mic")
        // Walk-through 2026-11-15 A17: on the open Fold the sheet floats with a gap under it, never running off the bottom.
        settle()
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        // (Read by its Done, the sheet's last row: the sheet's own tag sits on its scrolling content.)
        val done = compose.onNodeWithTag("money-chat-sheet-done", useUnmergedTree = true).getUnclippedBoundsInRoot()
        assertTrue(root.bottom - done.bottom >= MekaSpace.xl,
            "the Ask Obi sheet runs to the bottom edge on the open Fold (Done's gap ${root.bottom - done.bottom})")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "inner-dark-ask-obi"))
        ScreenShots.assertNoBrokenWords(compose, "inner-dark-ask-obi")
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun askObiAQuestionTheRulesCantAnswer() {
        val server = ObiServer()
        val core = open(server, shotMonth = true)
        // Walk-through 2026-11-08 A32: Obi's answer said "Costa came to £57.60" from this test's own statement while
        // Spending's shots (MoneyShotMonth) showed no such coffee. The answer now quotes the figures Spending draws.
        val cats = core.moneyView.value.month!!.categories
        val coffee = cats.firstOrNull { it.key == MoneyCategory.COFFEE.key }?.amount
        val groceries = cats.firstOrNull { it.key == MoneyCategory.GROCERIES.key }?.amount
        assertTrue(coffee != null && groceries != null, "Spending's month has no coffee or groceries row: ${cats.map { it.label }}")
        server.answer = "Not really: coffee came to $coffee this month, well under groceries at $groceries."
        tap("money-ask-bar")
        until(core) { shows("money-chat-try-0") }
        val field = hasContentDescription(MoneyChat.FIELD) and hasSetTextAction()
        compose.onAllNodes(field, useUnmergedTree = true)[0].performTextInput("Is coffee becoming a habit?")
        settle()
        compose.onAllNodes(field, useUnmergedTree = true)[0].performImeAction()
        until(core) { shows("money-chat-by-0") }
        assertTrue(server.asked.isNotEmpty(), "the question didn't go to Obi")
        assertTrue(shows("money-chat-by-0"), "no \"${MoneyChatObi.BY}\" under Obi's answer")
        assertTrue(showsText("coffee came to $coffee"), "Obi's answer isn't in the chat")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-ask-obi-ai"))
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-ask-obi-ai")
    }

    /**
     * Found and fixing week 5, A5 (g1a 3): Obi's "coffee came to £16.85 … groceries at £191.75" matched no Spending shot,
     * since Coffee is past the five rows Spending shows folded. On the same month, "All N ›" opens every row, and Coffee
     * and Groceries there say exactly what Obi quotes (Coffee holds the three Costas and the Pret), shot beside his answer.
     */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun spendingsEveryRowSaysWhatObiQuotes() {
        val core = open(shotMonth = true)
        val m = core.moneyView.value.month!!
        val rows = m.spending!!.rows
        for (key in listOf(MoneyCategory.COFFEE.key, MoneyCategory.GROCERIES.key)) {
            val obi = m.categories.firstOrNull { it.key == key }?.amount
            val row = rows.firstOrNull { it.key == key }?.amount
            assertTrue(obi != null && obi == row, "Spending's $key row says $row, Obi quotes $obi")
        }
        compose.mainClock.autoAdvance = true
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag("money-spend-card"))
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        settle()
        // "All N ›" (the chips' row, or WHERE IT WENT's head), when the rows are folded; tapped by its words.
        os.meka.core.domain.MoneySpending.allLabel(rows.size, open = false)?.let { all ->
            val link = compose.onAllNodes(ScreenShots.plainText(all), useUnmergedTree = true).fetchSemanticsNodes()
            assertTrue(link.isNotEmpty(), "no \"$all\" over Spending's ${rows.size} rows")
            compose.onAllNodes(ScreenShots.plainText(all), useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.OnClick)
            settle()
        }
        for (key in listOf(MoneyCategory.COFFEE.key, MoneyCategory.GROCERIES.key)) {
            val r = rows.first { it.key == key }
            assertTrue(showsText(r.label) && showsText(r.amount), "Spending's open rows don't show ${r.label} ${r.amount}")
        }
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-all-categories"))
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-all-categories")
        // Found and fixing week 8, A3 (g2a 1, g2b 1): the ring's "£N over usual by the 21st" is the sum of the rows'
        // own "£N over …", "£N under …" and "£N new …" figures (a new category's included, "£58 new this month"), and
        // the rows below the fold are shot too, so the sum can be checked by eye.
        val figure = Regex("^£([0-9,]+) (over|under|new)\\b")
        fun pounds(text: String?): Long? = text?.let { figure.find(it) }?.let { mt ->
            mt.groupValues[1].replace(",", "").toLong() * (if (mt.groupValues[2] == "under") -1 else 1)
        }
        val ring = pounds(m.spending!!.centre.sub)
        assertTrue(ring != null, "the ring's middle says no figure: ${m.spending!!.centre.sub}")
        val sum = rows.sumOf { pounds(it.note) ?: 0L }
        assertEquals(ring, sum, "the ring says ${m.spending!!.centre.sub}, the rows say ${rows.map { it.note }}")
        val fuel = rows.first { it.key == MoneyCategory.FUEL.key }
        assertEquals("£58 new this month", fuel.note)
        compose.mainClock.autoAdvance = true
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(ScreenShots.plainText(rows.last().label))
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        settle()
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-all-categories-rest"))
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-all-categories-rest")
        assertTrue(showsText(fuel.note) || showsText(rows.last().note), "Spending's last rows don't show their notes")
    }

    /**
     * Slice 3: the bar's mic opens Obi · money and starts the mic at once: it is listening ("Listening · …" under the
     * field) or, with no recogniser, says why under the field, which stays for typing.
     */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun theBarsMicOpensTheChatListening() {
        Shadows.shadowOf(ApplicationProvider.getApplicationContext<ShotApplication>()).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        // Found and fixing week 9, A6 (g03 11): this shot opened on the test's own statement, so its Try chip read
        // "What if I save £1,100 …" beside the other Ask Obi shots' £1,050; it opens on the shared month like them.
        val core = open(shotMonth = true)
        assertTrue(shows("money-ask-mic"), "no mic on the Ask Obi bar")
        assertFullSizeMic("money-ask-mic")
        tap("money-ask-mic")
        val started = { shows("money-chat-listening") || shows("money-chat-heard") }
        until(core) { started() }
        assertTrue(shows("money-chat-sheet"), "the mic didn't open the chat")
        assertTrue(shows("money-chat-mic"), "no mic beside the chat's field")
        assertFullSizeMic("money-chat-mic")
        assertTrue(started(), "the mic neither listened nor said why it couldn't")
        assertTryChipOnShotMonth("cover-dark-ask-obi-mic")
        assertTrue(compose.onAllNodes(hasContentDescription(MoneyChatSpoken.MIC_SPOKEN), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(),
            "the mic has no spoken name")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-ask-obi-mic"))
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-ask-obi-mic")
    }
}
