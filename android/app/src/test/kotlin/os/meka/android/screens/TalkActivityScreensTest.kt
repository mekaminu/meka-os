package os.meka.android.screens

import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import os.meka.android.activity.ACTIVITY_SHOW_ROW_TAG
import os.meka.android.activity.ACTIVITY_SHOW_SHEET_TAG
import os.meka.android.activity.ActivityPane
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import os.meka.android.notify.NOTIFY_CHOICE_SHEET_TAG
import os.meka.android.ask.talkRowTag
import os.meka.android.ask.LitGoldKey
import os.meka.android.ask.TALK_CARD_TAG
import os.meka.android.ask.TALK_CHANGED_TAG
import androidx.compose.ui.test.SemanticsMatcher
import os.meka.core.domain.LifePageRules
import os.meka.core.domain.TalkPageRules
import os.meka.core.domain.DateGlue
import os.meka.core.domain.TalkChoiceRules
import os.meka.android.ask.TalkAutoListen
import os.meka.android.ask.TalkPane
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.core.domain.ActivityFilter
import os.meka.core.domain.ActivityRules
import os.meka.core.domain.BargeInRules
import os.meka.core.domain.CallSignals
import os.meka.core.domain.DeviceAlerts
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.Digest
import os.meka.core.domain.NoticeTarget
import os.meka.core.domain.PeopleLists
import os.meka.core.domain.TalkOnOpenRules
import os.meka.core.domain.StoppedCallRules
import os.meka.core.domain.TalkStartRules
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore
import kotlin.random.Random
import kotlin.test.fail

/**
 * The quality gate, slice 27 (build plan: "Talk's and Activity's shots"): Ask → More → Talk (as it comes, and with
 * When I open Navilife on and Talk over off) and Activity (nothing yet, one thing done for you, and a full day: things
 * Obi added with Undo, a shopping add, reminders and a digest that reached you, a scam number blocked twice), each on
 * the Fold's cover and inner screens, Dark (and the full one in Light). Saved under `talk/` and `activity/` and read for
 * nonsense, cut lines, broken words, split dates, times and numbers, and lines leaving a word alone. "Works by hand":
 * Talk over's Turn off changes its line (slice 28), Activity's filter chip narrows the days and Undo takes a change back.
 * Slice 28: "add book the boiler service on friday" is a task on Friday (not Reading's), and the blocked number's two
 * calls, a minute apart, read "Rang twice · both stopped" on its card (week 9, A2).
 * Invented data only (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class TalkActivityScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val start = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London
    /** The fixture's clock: the full day's calls come a minute apart, as real ones do. */
    private var now = start

    private fun core(): MekaCore = MekaCore(
        householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
        secureRandom = Random(53), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    private companion object {
        const val SETTLE_MS = 3_000L
        /** Words only Talk's ⓘ says ([TalkPageRules.FOLD_INFO]). */
        const val HELP_WORDS = "bedside clock listen too"
        /** Words only Activity's ⓘ says on a full day ([os.meka.core.domain.ActivityPageRules.info]). */
        val ACTIVITY_HELP = listOf("What Navilife did and why", "don't ring or notify", "Kept in your data")
    }

    private enum class Fill { EMPTY, ONE, MANY }

    private fun settle(area: String, name: String) {
        compose.mainClock.advanceTimeBy(SETTLE_MS)
        compose.waitForIdle()
        // Shot first, so a failing screen is still in the `fold-screens` artifact to look at.
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path(area, name))
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertDatesWhole(compose, name)
        ScreenShots.assertClocksWhole(compose, name)
        ScreenShots.assertNumbersWhole(compose, name)
    }

    // ---- Talk ----

    private fun talk(name: String, listenOnOpen: Boolean = false, talkOver: Boolean = true, theme: ThemeChoice = ThemeChoice.DARK) {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        context.useCoreForScreens(core())
        TalkAutoListen.setListenOnOpen(context, listenOnOpen)
        TalkAutoListen.setTalkOver(context, talkOver)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) { TalkPane(onClose = {}) }
            }
        }
        settle("talk", name)
        val view = TalkStartRules.setup(mac = false, assistantHeld = false, samsung = false)
        ScreenShots.assertShows(compose, name, view.title)
        val sections = view.sections + TalkOnOpenRules.section(listenOnOpen) + BargeInRules.section(talkOver)
        val cards = TalkPageRules.cards(sections)
        ScreenShots.assertReadable(compose, name, cards.flatMap { listOf(it.line) + it.steps }, mustShow = false)
        // Walk-through week 5, A17: each switch is a row saying what's chosen (On / Off), no open Turn on / Turn off pill.
        val rows = cards.mapNotNull { it.row }
        if (rows.size < 2) fail("$name: only ${rows.size} switch rows")
        rows.forEach { r -> if (compose.onAllNodes(hasContentDescription(r.spoken)).fetchSemanticsNodes().isEmpty()) fail("$name: no \"${r.title}\" row saying ${r.value}") }
        listOf(TalkOnOpenRules.TURN_ON, TalkOnOpenRules.TURN_OFF).forEach {
            if (compose.onAllNodes(hasText(it, substring = false)).fetchSemanticsNodes().isNotEmpty()) fail("$name: \"$it\" is still an open pill on the page")
        }
        ScreenShots.assertEachOneLine(compose, name, cards.mapNotNull { it.action } + cards.map { it.title })
        ScreenShots.assertNoLoneWords(compose, name, cards.flatMap { listOf(it.line) + it.steps })
        // Found and fixing week 8, A15 (g9b 12, "a wall of paragraphs"): each switch's one line is inside its card, the side
        // button's setup in its own, and nothing else is on the page: the ways to start and the safety line are behind the
        // ⓘ, how a switch works in its sheet.
        cards.filter { it.row != null }.forEach { ScreenShots.assertInCard(compose, name, talkRowTag(it.title), listOf(it.line)) }
        val side = cards.first()
        ScreenShots.assertInCard(compose, name, TALK_CARD_TAG, listOf(side.title, side.line) + side.steps)
        val help = sections.filter { s -> cards.none { it.title == s.label } }.flatMap { listOf(it.label.uppercase(), it.status) + it.steps } +
            cards.mapNotNull { TalkPageRules.how(it.title, mac = false) } + view.intro + TalkOnOpenRules.CHIME + TalkOnOpenRules.NOTIFICATION_NEVER
        help.forEach { ScreenShots.assertNotDrawn(compose, name, it, "it belongs behind the ⓘ or in a sheet") }
        if (ScreenShots.texts(compose).any { HELP_WORDS in DateGlue.plain(it) }) fail("$name: the ⓘ's words are open from the start")
        assertOneTalkGold(name)
    }

    /** Found and fixing week 8, A15: Open default apps is Talk's one gold thing until the side button is set up; Close is in ink. */
    private fun assertOneTalkGold(name: String, inInk: Int = 2) { // Close and the quiet ⓘ (week 9 A15)
        fun marked(gold: Boolean) = compose.onAllNodes(SemanticsMatcher.expectValue(LitGoldKey, gold), useUnmergedTree = true).fetchSemanticsNodes().size
        if (marked(true) != 1) fail("$name: ${marked(true)} gold things, not Open default apps alone")
        if (compose.onAllNodes(hasTestTag("talk-action") and SemanticsMatcher.expectValue(LitGoldKey, true), useUnmergedTree = true).fetchSemanticsNodes().size != 1)
            fail("$name: the gold thing isn't Open default apps")
        if (marked(false) != inInk) fail("$name: ${marked(false)} things checked in ink, not $inInk")
    }

    private fun talkTurns() = repeat((SETTLE_MS / 100).toInt()) {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        compose.mainClock.advanceTimeBy(100)
    }

    /** Works by hand (week 8, A15): the ⓘ opens the help and folds it away; When I open's sheet says how it listens. */
    private fun talkHelpByHand(name: String) {
        fun tapInfo() {
            compose.onNode(hasContentDescription(LifePageRules.INFO_LABEL) and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
            talkTurns()
        }
        fun open() = ScreenShots.texts(compose).any { HELP_WORDS in DateGlue.plain(it) }
        tapInfo()
        if (!open()) fail("$name: the ⓘ didn't open the help")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("talk", name))
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertNoLoneWords(compose, name, listOf(TalkPageRules.info(mac = false)))
        tapInfo()
        if (open()) fail("$name: the ⓘ left the help open")
        compose.onAllNodes(hasTestTag(talkRowTag(TalkOnOpenRules.LABEL)) and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        talkTurns()
        val note = TalkChoiceRules.note(TalkOnOpenRules.LABEL, mac = false)
        if (!ScreenShots.shows(compose, note)) fail("$name: the sheet doesn't say how it works: \"$note\"")
        compose.onNodeWithTag(NOTIFY_CHOICE_SHEET_TAG).captureRoboImage(ScreenShots.path("talk", "cover-dark-open-sheet"))
        ScreenShots.assertChoiceSheetGold(compose, name)
    }

    /**
     * Works by hand (slice 28): Talk over's Turn off is a live button, and its line says Off once tapped. Slice 27's
     * version scrolled to the button first and the paused test clock never went idle (CI run 1103); the tap is now the
     * button's own click action, which needs no scroll, and the main looper and the clock are moved on by hand.
     */
    private fun talkOverByHand() {
        val off = BargeInRules.section(false)
        fun turns() = talkTurns()
        val offLine = TalkPageRules.card(off).line
        fun sheetOpen() = compose.onAllNodesWithTag(NOTIFY_CHOICE_SHEET_TAG).fetchSemanticsNodes().isNotEmpty()
        // Walk-through week 5, A17: Talk over's row opens its On · Off sheet; Off there turns it off and closes it. The tap
        // is the row's own click action, which needs no scroll (slice 27's scroll never went idle on the paused clock).
        val row = compose.onAllNodes(hasTestTag(talkRowTag(BargeInRules.LABEL)) and hasClickAction())
        if (row.fetchSemanticsNodes().isEmpty()) fail("Talk: no ${BargeInRules.LABEL} row")
        row[0].performSemanticsAction(SemanticsActions.OnClick)
        turns()
        if (!sheetOpen()) fail("Talk: the ${BargeInRules.LABEL} row didn't open its sheet")
        compose.onAllNodes(hasText(TalkChoiceRules.OFF_LABEL, substring = false) and hasClickAction() and hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)))[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        turns()
        if (sheetOpen()) fail("Talk: choosing Off didn't close the sheet")
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        if (TalkAutoListen.talkOver(context)) fail("Talk: Off didn't turn Talk over off")
        ScreenShots.awaitShows(compose, "talk-by-hand", LoneWordGlue.kept(offLine))
        if (compose.onAllNodes(hasContentDescription(TalkChoiceRules.row(off)!!.spoken)).fetchSemanticsNodes().isEmpty()) {
            fail("Talk: the row doesn't say Off after choosing Off")
        }
        // Walk-through week 8, A8 (g9b 3): the by-hand shot read as another state of the page (On → Off with no trace of a
        // tap); the row now says what the hand did, "Turned off just now", with a whole-tap Undo.
        ScreenShots.assertShows(compose, "talk-by-hand", TalkChoiceRules.changedLine(false))
        if (compose.onAllNodesWithTag(TALK_CHANGED_TAG).fetchSemanticsNodes().size != 1) fail("Talk: the changed line shows other than once")
        ScreenShots.assertTallTarget(compose, "talk-by-hand", hasText(TalkChoiceRules.UNDO_LABEL) and hasClickAction())
        assertOneTalkGold("talk-by-hand", inInk = 3) // Close, Undo and the ⓘ
        // Walk-through 2026-11-15 A12 ("talk by-hand = default"): Talk over sits at the foot of the pane, so the opening
        // shot (the default page) never showed it turned off. Swipe down to its Off and shoot that as `-below`, dropping
        // the top copy; when it was on screen already, shoot the top again instead.
        val shot = "cover-dark-by-hand"
        val below = ScreenShots.shootBelow(compose, "talk", shot, LoneWordGlue.kept(offLine), settle = {
            repeat(10) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                compose.mainClock.advanceTimeBy(100)
            }
        })
        if (below) java.io.File(ScreenShots.path("talk", shot)).delete() else ScreenShots.reshootAfterHand(compose, "talk", shot)
        // Undo puts Talk over back on and the line goes (after the shot, so the shot keeps the hand's change).
        compose.onAllNodes(hasText(TalkChoiceRules.UNDO_LABEL, substring = false) and hasClickAction())[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        turns()
        if (!TalkAutoListen.talkOver(context)) fail("Talk: Undo didn't turn Talk over back on")
        if (compose.onAllNodesWithTag(TALK_CHANGED_TAG).fetchSemanticsNodes().isNotEmpty()) fail("Talk: the changed line stayed after Undo")
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun talkCover() = talk("cover-dark")
    /**
     * Walk-through week 9, A6 (g17 2): this shot was "cover-dark-changed", both switches flipped at once and no Undo, so it
     * read as a hand's change that couldn't be taken back. It is a saved choice, not a tap: one switch (When I open), named
     * for what it shows, and no "just now" line or Undo, which only a tap on the page earns (the by-hand shot's Talk over).
     */
    @Test @Config(qualifiers = ScreenShots.COVER) fun talkCoverListensOnOpen() {
        talk("cover-dark-listens-on-open", listenOnOpen = true)
        if (compose.onAllNodesWithTag(TALK_CHANGED_TAG).fetchSemanticsNodes().isNotEmpty()) fail("Talk: a saved choice shows a \"just now\" line")
        val rows = listOf(TalkOnOpenRules.section(true), BargeInRules.section(true)).mapNotNull { TalkChoiceRules.row(it) }
        rows.forEach { r -> if (compose.onAllNodes(hasContentDescription(r.spoken)).fetchSemanticsNodes().isEmpty()) fail("Talk: no row saying \"${r.spoken}\"") }
    }
    @Test @Config(qualifiers = ScreenShots.COVER) fun talkCoverLight() = talk("cover-light", theme = ThemeChoice.LIGHT)
    @Test @Config(qualifiers = ScreenShots.INNER) fun talkInner() = talk("inner-dark")
    @Test @Config(qualifiers = ScreenShots.COVER) fun talkByHand() { talk("cover-dark-by-hand"); talkOverByHand() }

    @Test @Config(qualifiers = ScreenShots.COVER) fun talkHelp() { talk("cover-dark-help"); talkHelpByHand("cover-dark-help") }

    // ---- Activity ----

    private suspend fun fill(core: MekaCore, fill: Fill) {
        if (fill == Fill.EMPTY) return
        core.askMeka("add call the garage tomorrow")
        if (fill != Fill.MANY) return
        core.askMeka("add milk and eggs to the shopping")
        core.askMeka("add book the boiler service on friday")
        val result = core.governNotifications(null, DeviceAlerts.ALL)
        core.notificationsPostedKeys(result, result.post.map { it.key } + MekaCore.DIGEST_KEY)
        core.digestPosted(Digest("Evening digest · 2 things", "2 to chase", listOf("a", "b"), 2, "Evening digest", NoticeTarget.LISTS))
        check(core.blockCaller("01632 960691", "Scam call claiming to be the police"))
        core.screenIncomingCall("+441632960691", PeopleLists(), emptyList(), CallSignals.NONE)
        now += 60_000
        core.screenIncomingCall("+441632960691", PeopleLists(), emptyList(), CallSignals.NONE)
    }

    private fun activity(name: String, fill: Fill, theme: ThemeChoice = ThemeChoice.DARK): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        now = start
        val core = core()
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            fill(core, fill)
            core.tick()
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) { ActivityPane(core, onClose = {}) }
            }
        }
        settle("activity", name)
        val v = core.activityView.value
        ScreenShots.assertShows(compose, name, "Activity")
        // Walk-through 2026-12-01 A21: every pill, row, link and glyph on screen takes a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        val rows = v.days.flatMap { it.rows }
        when (fill) {
            Fill.EMPTY -> {
                if (!v.isEmpty) fail("$name: ${rows.size} rows with nothing done")
                ScreenShots.assertShows(compose, name, v.emptyLine)
                ScreenShots.assertShows(compose, name, ActivityRules.EMPTY_HOW)
            }
            Fill.ONE -> if (rows.size != 1) fail("$name: ${rows.size} rows for one thing done: $rows")
            Fill.MANY -> {
                if (rows.size < 5) fail("$name: only ${rows.size} rows for a full day: $rows")
                if (rows.none { it.canUndo }) fail("$name: nothing Obi did can be undone")
                val stopped = core.blockedCallers.value.stopped
                if (stopped.singleOrNull()?.count != 2L) fail("$name: the blocked number's two calls aren't counted as two: $stopped")
                // Slice 28: "add book the boiler service on friday" is Friday's task, never a book on Reading.
                if (rows.none { it.summary.contains("“Book the boiler service”") && it.summary.contains("Fri") }) {
                    fail("$name: the boiler service isn't Friday's task: ${rows.map { it.summary }}")
                }
                // Walk-through week 6, A17: the two calls are counted once, on the number's card; the line under the
                // title leaves them to Blocked calls, and its line counts the number only.
                ScreenShots.assertShows(compose, name, ActivityRules.weekLineWithoutStopped(v.weekLine))
                val counted = ScreenShots.texts(compose).count { DateGlue.plain(it).contains("calls stopped") }
                if (counted != 0) fail("$name: the stopped calls are counted $counted more times than on the card")
                // Week 9, A2: "2 calls stopped" on the one row read as two calls with one shown; the card says the one
                // number rang twice and both were stopped.
                if (ScreenShots.texts(compose).none { DateGlue.plain(it).contains("Rang twice · both stopped") }) {
                    fail("$name: the blocked number's card doesn't say it rang twice")
                }
                ScreenShots.assertShows(compose, name, "1 number in the last 30 days")
                // Found and fixing week 10, A6 (g18 5): "Added / “Book the boiler service” · / Fri 23 Oct" ended a line on
                // its dot; every row's and the number card's lines wrap at their dots and drop the dot there.
                ScreenShots.assertNoDotEndingALine(compose, name,
                    rows.flatMap { listOfNotNull(it.summary, it.detail, it.why) } + stopped.flatMap { listOf(it.line, it.why) })
                // Walk-through 2026-11-15 A20: Undo and Unblock were bare text links about 24 dp tall to hit.
                ScreenShots.assertTallTarget(compose, name, hasText("Undo") and hasClickAction())
                ScreenShots.assertTallTarget(compose, name, hasText(StoppedCallRules.UNBLOCK_LABEL) and hasClickAction())
            }
        }
        ScreenShots.assertReadable(compose, name, rows.flatMap { listOfNotNull(it.summary, it.detail, it.why) }, mustShow = false)
        ScreenShots.assertEachOneLine(compose, name, rows.map { it.time })
        // Walk-through week 5, A17: no open chip row on the page; with more than one kind, one Show row says what's shown.
        val filterChips = ActivityRules.filters(v).filter { it.filter != ActivityFilter.ALL }
        val chipOnPage = filterChips.filter { c -> compose.onAllNodes(hasText(c.label) and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
        if (chipOnPage.isNotEmpty()) fail("$name: open filter chips on the page: ${chipOnPage.map { it.label }}")
        val show = ActivityRules.showRow(v, ActivityFilter.ALL)
        val showRows = compose.onAllNodes(hasTestTag(ACTIVITY_SHOW_ROW_TAG)).fetchSemanticsNodes().size
        if ((show != null) != (showRows == 1)) fail("$name: Show row $showRows on screen for $show")
        if (show != null) {
            ScreenShots.assertShows(compose, name, show.value)
            ScreenShots.assertTallTarget(compose, name, hasTestTag(ACTIVITY_SHOW_ROW_TAG))
        }
        ScreenShots.assertNoLoneWords(compose, name, rows.flatMap { listOfNotNull(it.summary, it.why) })
        // Walk-through A28: the line under the title ("1 / reminder"), the stopped calls' line ("stopped.") and the kept
        // line (a lone "log.") wrap whole, and none starts with a dot.
        val lines = listOfNotNull(
            ActivityRules.introLine(v, core.blockedCallers.value.stopped.isNotEmpty()).takeIf { it.isNotEmpty() },
            core.blockedCallers.value.stoppedLine,
        )
        ScreenShots.assertNoLoneWords(compose, name, lines)
        ScreenShots.assertNoDotStartingALine(compose, name, lines)
        ScreenShots.assertNoDotEndingALine(compose, name, lines)
        // Week 9, A13: the week's counts are a sentence ("3 reminders (1 digest), 3 changes and …"), never joined by dots.
        if (v.weekLine.contains(" · ")) fail("$name: the week's line still joins its counts with dots: ${v.weekLine}")
        // Week 8, A15: the help, how long things are kept and what the two call lists hold wait behind the ⓘ, and nothing
        // on the page is gold; Close, each Undo and each Unblock are marked, so an unmarked page can't pass.
        for (w in ACTIVITY_HELP) if (ScreenShots.texts(compose).any { DateGlue.plain(it).contains(w) }) fail("$name: help sits open on the page: \"$w\"")
        assertNoActivityGold(name, atLeastMarked = if (fill == Fill.EMPTY) 1 else 2)
        return core
    }

    private fun assertNoActivityGold(name: String, atLeastMarked: Int, gold: Int = 0) {
        fun count(lit: Boolean) = compose.onAllNodes(
            androidx.compose.ui.test.SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, lit), useUnmergedTree = true,
        ).fetchSemanticsNodes().size
        if (count(true) != gold) fail("$name: ${count(true)} gold things on Activity, not $gold")
        if (count(false) < atLeastMarked) fail("$name: only ${count(false)} things checked for gold")
    }

    /** The ⓘ by hand: every part of the help unfolds under the title, wrapped whole, and folds away again. */
    private fun activityHelpByHand(name: String) {
        fun tapInfo() {
            compose.onNode(androidx.compose.ui.test.hasContentDescription(os.meka.core.domain.LifePageRules.INFO_LABEL) and hasClickAction())
                .performSemanticsAction(SemanticsActions.OnClick)
            repeat(10) { compose.mainClock.advanceTimeBy(SETTLE_MS / 5); compose.waitForIdle() }
        }
        fun shows(words: String) = ScreenShots.texts(compose).any { DateGlue.plain(it).contains(words) }
        tapInfo()
        for (w in ACTIVITY_HELP) if (!shows(w)) fail("$name: the ⓘ doesn't say \"$w\"")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("activity", name))
        ScreenShots.assertNoBrokenWords(compose, name)
        tapInfo()
        for (w in ACTIVITY_HELP) if (shows(w)) fail("$name: \"$w\" stayed after the ⓘ was tapped again")
    }

    /** Works by hand: Show → Reminders narrows the days to its kind, and Undo takes a change back. */
    private fun activityByHand(core: MekaCore) {
        val v = core.activityView.value
        val chips = ActivityRules.filters(v)
        val reminders = chips.firstOrNull { it.filter == ActivityFilter.REMINDERS } ?: fail("Activity: no Reminders chip in $chips")
        val doneForYou = v.days.flatMap { it.rows }.filter { it.canUndo }
        if (doneForYou.isEmpty()) fail("Activity: nothing to undo")
        // A17: the Show row opens its sheet; Reminders there shows it and closes the sheet.
        compose.onNode(hasTestTag(ACTIVITY_SHOW_ROW_TAG)).performClick()
        compose.mainClock.advanceTimeBy(SETTLE_MS)
        compose.waitForIdle()
        val sheet = ActivityRules.showSheet(v, ActivityFilter.ALL) ?: fail("Activity: no Show sheet for $chips")
        if (compose.onAllNodes(hasTestTag(ACTIVITY_SHOW_SHEET_TAG)).fetchSemanticsNodes().isEmpty()) fail("Activity: Show didn't open its sheet")
        sheet.choices.forEach { c -> ScreenShots.assertShows(compose, "cover-dark-by-hand", c.label) }
        // Week 8, A15: the sheet's one gold thing is the dot of what is shown.
        assertNoActivityGold("cover-dark-by-hand", atLeastMarked = sheet.choices.size, gold = 1)
        compose.onAllNodes(hasText(reminders.filter.label) and hasClickAction())[0].performClick()
        repeat(10) { compose.mainClock.advanceTimeBy(SETTLE_MS); compose.waitForIdle() }
        if (compose.onAllNodes(hasTestTag(ACTIVITY_SHOW_SHEET_TAG)).fetchSemanticsNodes().isNotEmpty()) fail("Activity: the Show sheet stayed open after a choice")
        ScreenShots.assertShows(compose, "cover-dark-by-hand", ActivityRules.showRow(v, ActivityFilter.REMINDERS)!!.value)
        // Week 10, A6: a row's summary is laid at its dots, so it is read back as its plain line.
        val drawn = ScreenShots.texts(compose).map { os.meka.core.domain.DotBreak.plain(it) }.toSet()
        val still = doneForYou.filter { r -> DateGlue.plain(r.summary) in drawn }
        if (still.isNotEmpty()) fail("Activity: Reminders still shows ${still.map { it.summary }}")
        compose.onNode(hasTestTag(ACTIVITY_SHOW_ROW_TAG)).performClick()
        compose.mainClock.advanceTimeBy(SETTLE_MS)
        compose.waitForIdle()
        compose.onAllNodes(hasText(ActivityFilter.ALL.label) and hasClickAction())[0].performClick()
        repeat(10) { compose.mainClock.advanceTimeBy(SETTLE_MS); compose.waitForIdle() }
        val undos = compose.onAllNodes(hasText("Undo") and hasClickAction()).fetchSemanticsNodes().size
        if (undos == 0) fail("Activity: no Undo on screen")
        // Walk-through 2026-11-15 A20: with Undo a whole 48 dp target, performScrollTo looped for ever trying to bring it
        // wholly into view (CI 2026-11-18, three times); the tap is sent as the button's own click action, which is what
        // a tap on it does and needs no scrolling.
        compose.onAllNodes(hasText("Undo") and hasClickAction())[0]
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        // The undo runs on the core's own thread; give it real time, then let the screen catch up.
        repeat(20) {
            if (core.activityView.value.days.flatMap { it.rows }.count { it.canUndo } < doneForYou.size) return@repeat
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
        }
        compose.mainClock.advanceTimeBy(SETTLE_MS)
        compose.waitForIdle()
        val left = core.activityView.value.days.flatMap { it.rows }.count { it.canUndo }
        if (left >= doneForYou.size) fail("Activity: Undo didn't take anything back ($left of ${doneForYou.size} still undoable)")
        ScreenShots.reshootAfterHand(compose, "activity", "cover-dark-by-hand") // Walk-through 2026-11-08 A20: after the Undo
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun activityCoverEmpty() { activity("cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun activityCoverOne() { activity("cover-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun activityCoverMany() { activity("cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun activityCoverManyLight() { activity("cover-light-many", Fill.MANY, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun activityInnerEmpty() { activity("inner-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun activityInnerMany() { activity("inner-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun activityHelp() { activity("cover-dark-help", Fill.MANY); activityHelpByHand("cover-dark-help") }
    @Test @Config(qualifiers = ScreenShots.COVER) fun activityByHand() { activityByHand(activity("cover-dark-by-hand", Fill.MANY)) }
}
