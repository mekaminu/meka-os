package os.meka.android.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.android.ask.LitGoldKey
import os.meka.android.goals.FASTING_MAIN_TAG
import os.meka.android.goals.FASTING_RING_TAG
import os.meka.android.goals.FastingPane
import os.meka.android.goals.GoalsRoute
import os.meka.android.goals.HISTORY_ROW_TAG
import os.meka.android.goals.FASTING_STAGES_INFO_TAG
import os.meka.android.goals.FASTING_STAGES_NOTE_TAG
import os.meka.android.goals.STAGE_ROW_TAG
import os.meka.android.notify.NOTIFY_CHOICE_SHEET_TAG
import os.meka.core.domain.FastingBesideRules
import os.meka.core.domain.FastingChoiceRules
import os.meka.core.domain.FastingRules
import os.meka.core.domain.FastingScreenRules
import os.meka.core.domain.LoneWordGlue
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore
import kotlin.random.Random
import kotlin.test.fail

/**
 * Fasting rebuild slice 2 with the quality gate: the Fasting screen (docs/design/fasting/fasting.dc.html) on the Fold's
 * cover and inner screens, with no fast ever, with a fast running 13½ hours and with a full week (four finished
 * fasts, one short, and one running), Dark and Light; saved under `fasting/` and read for nonsense, cut lines and
 * broken words. Then "works by hand": Goals' tile opens it; Start fast becomes End fast; the Started tile, a stage and
 * More options each open what they promise. The screen reads the core's clock, so a running fast shows the test's own
 * times. Invented data only (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class FastingScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London
    private val hourMs = 3_600_000L
    private var clock = now

    private fun core(): MekaCore = MekaCore(
        householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
        secureRandom = Random(23), timeZone = { TimeZone.of("Europe/London") }, nowMs = { clock },
    )

    private companion object {
        const val SETTLE_MS = 3_000L
        const val MAX_SWIPES = 8
    }

    private enum class Fill { EMPTY, ONE, MANY }

    private fun shown(text: String) = compose.onAllNodes(hasText(text, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun settle() {
        compose.mainClock.advanceTimeBy(SETTLE_MS)
        compose.waitForIdle()
    }

    private fun prepared(fill: Fill, theme: ThemeChoice = ThemeChoice.DARK): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        clock = now
        val core = core()
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            if (fill == Fill.MANY) {
                // Four evenings, Fri to Mon, 20:00 → the next day: 16 h 40, 9 h 30 (short), 17 h 10, 16 h 05; This week
                // (Mon–Sun, walk-through 2026-12-06 A9) holds the two ending Mon and Tue, "2 of 2 on goal · 2-day streak".
                // The same four Review's week counts (ShotReviewWeek.FAST_MINUTES): the two ending Mon and Tue are its "Fasts 2".
                ShotReviewWeek.FAST_MINUTES.forEachIndexed { i, minutes ->
                    clock = now - (5 - i) * 24 * hourMs + (20 - 17) * hourMs - 15 * 60_000L // that day's 20:00
                    core.startFast(0)
                    clock += minutes * 60_000L
                    core.endFast()
                }
                clock = now
            }
            // The shots' one fast, 21 h 15 into a 24 h fast from 20:00 yesterday, when the plan's eating window closed
            // (ShotLife; the brief's and Today's too).
            if (fill != Fill.EMPTY) ShotLife.startFast(core, 17 * 60 + 15)
            core.tick()
        }
        return core
    }

    private fun shoot(name: String, fill: Fill, theme: ThemeChoice = ThemeChoice.DARK) {
        stageRowsSeen = 0
        val core = prepared(fill, theme)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    FastingPane(core, onClose = {})
                }
            }
        }
        settle()
        // Shot first, so a failing screen is still in the `fold-screens` artifact to look at.
        val top = File(ScreenShots.path("fasting", name))
        compose.onNodeWithTag("screen").captureRoboImage(top.path)
        // Walk-through A20 ("fasting one = many above the fold"): One and Many run the same fast, and differ only in This
        // week and History; with neither on screen One's top is Many's byte for byte, so only its -below shot is kept.
        val topIsMany = fill == Fill.ONE && !ScreenShots.anyOnScreen(compose, listOf("THIS WEEK", "History", "HISTORY"))
        check(name)
        assertOneGold(name, fasting = fill != Fill.EMPTY)
        ScreenShots.assertShows(compose, name, "Fasting")
        ScreenShots.assertShows(compose, name, "16:8")
        when (fill) {
            Fill.EMPTY -> {
                // No fast: the ring shows the plan's goal and when the next one starts, never a dash; Start fast.
                ScreenShots.assertShows(compose, name, "16 h")
                ScreenShots.assertShows(compose, name, FastingRules.IDLE_RING_CAPTION)
                ScreenShots.assertShows(compose, name, "Next fast from 20:00")
                ScreenShots.assertShows(compose, name, "Start fast")
            }
            else -> {
                // The Started and Goal tiles keep one height (the first shots: the Goal tile's pencil wrapped alone).
                val tiles = compose.onAllNodes(hasTestTag("fasting-edit-tile"), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot.height }
                if (tiles.size != 2 || kotlin.math.abs(tiles[0] - tiles[1]) > 1f) fail("$name: the Started and Goal tiles differ in height ($tiles)")
                ScreenShots.assertShows(compose, name, "21:15")
                ScreenShots.assertShows(compose, name, "2 h 45 to go")
                // Walk-through 2026-12-27 A8 (g10 4): the fast keeps to the plan on the page, from 20:00 to 20:00, never
                // "Started 03:45" under "eating 12:00–20:00".
                ScreenShots.assertShows(compose, name, "Tue 20:00")
                ScreenShots.assertShows(compose, name, "Wed 20:00")
                if (shown("03:45") || shown("19:45")) fail("$name: the fast is off the plan's 20:00")
                ScreenShots.assertShows(compose, name, "End fast")
                ScreenShots.assertShows(compose, name, "Started")
            }
        }
        // Down the screen: the stages, this week and History, each read the same way.
        val last = when (fill) {
            Fill.EMPTY -> FastingScreenRules.BLANK_HOW
            Fill.ONE -> "THIS WEEK"
            Fill.MANY -> "16 h 40"
        }
        var swipes = 0
        while (!shown(last) && swipes < MAX_SWIPES) {
            compose.onNodeWithTag("screen").performTouchInput { swipeUp(startY = bottom * 0.85f, endY = bottom * 0.25f, durationMillis = 400) }
            settle()
            swipes++
            check(name)
            assertOneGold(name, fasting = fill != Fill.EMPTY, scrolled = true)
        }
        ScreenShots.assertShows(compose, name, last)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("fasting", "$name-below"))
        // Walk-through 2026-12-06 A15: the timings caveat is help behind the stages' ⓘ, never on the page, and said once.
        if (shown("Timings are typical")) fail("$name: the stages' timings caveat is on the page, not behind its ⓘ")
        if (shown("Timing varies")) fail("$name: a stage repeats the timings caveat")
        when (fill) {
            // Walk-through 2026-12-27 A10 (g10 3): no fast yet is one raised card, said once, never seven empty rings or
            // a THIS WEEK or HISTORY heading over a help sentence.
            Fill.EMPTY -> {
                ScreenShots.assertShows(compose, name, FastingScreenRules.BLANK_LINE)
                if (compose.onAllNodes(hasTestTag(os.meka.android.ask.LIFE_EMPTY_TAG), useUnmergedTree = true).fetchSemanticsNodes().size != 1) {
                    fail("$name: an empty Fasting page isn't one card")
                }
                if (shown("THIS WEEK") || shown("History")) fail("$name: a heading over nothing on an empty Fasting page")
            }
            // A fast running and none finished: the week's rings, and no History heading over a sentence.
            Fill.ONE -> {
                ScreenShots.assertShows(compose, name, "Wed, fasting now")
                if (shown("History")) fail("$name: a History heading over nothing")
            }
            Fill.MANY -> {
                ScreenShots.assertShows(compose, name, "2 of 2 on goal · 2-day streak")
                ScreenShots.assertShows(compose, name, "short")
                // Each History span on one line, even beside "6½ h short" (the first shots' finding).
                ScreenShots.assertOneLine(compose, name, "→")
            }
        }
        if (stageRowsSeen == 0) fail("$name: no stage row was ever on screen to measure")
        if (topIsMany && swipes > 0) top.delete()
    }

    /** The most stage rows seen measured in one look, over a shot's scroll. */
    private var stageRowsSeen = 0

    /**
     * Beside the mockup (2026-10-30, FastingBesideRules): every closed stage and History row is the 48 dp touch target
     * (at most [FastingBesideRules.ROW_MAX_DP]), and stage rows sit [FastingBesideRules.ROW_GAP_DP] dp apart (they
     * were 64 dp tall, 16 dp apart).
     */
    private fun assertRowsAsTheMockup(name: String) {
        val density = ApplicationProvider.getApplicationContext<ShotApplication>().resources.displayMetrics.density
        for (tag in listOf(STAGE_ROW_TAG, HISTORY_ROW_TAG)) {
            val rows = compose.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
            if (tag == STAGE_ROW_TAG) stageRowsSeen = maxOf(stageRowsSeen, rows.size)
            rows.forEach { r ->
                val dp = r.height / density
                if (dp > FastingBesideRules.ROW_MAX_DP) fail("$name: a $tag is $dp dp tall (at most ${FastingBesideRules.ROW_MAX_DP})")
            }
            // Gaps only between rows wholly on screen (a row cut by the screen's edge reports its visible part).
            rows.filter { it.height / density >= FastingBesideRules.ROW_DP - 1 }.sortedBy { it.top }.zipWithNext { a, b ->
                val gap = (b.top - a.bottom) / density
                if (kotlin.math.abs(gap - FastingBesideRules.ROW_GAP_DP) > 1f) fail("$name: $gap dp between two ${tag}s (the mockup's ${FastingBesideRules.ROW_GAP_DP})")
            }
        }
    }

    /**
     * Found and fixing, week 8, A15: one gold thing (core FastingGold): the ring while a fast runs, else Start fast; the
     * rest marked and in ink. [scrolled]: the lead may be off screen, so none in gold is right too.
     */
    private fun assertOneGold(name: String, fasting: Boolean, scrolled: Boolean = false) {
        fun count(m: SemanticsMatcher) = compose.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().size
        val lit = SemanticsMatcher.expectValue(LitGoldKey, true)
        val lead = hasTestTag(if (fasting) FASTING_RING_TAG else FASTING_MAIN_TAG)
        val want = if (!scrolled || count(lead) > 0) 1 else 0
        if (count(lit) != want) fail("$name: ${count(lit)} gold things on Fasting, not $want")
        if (count(lit and lead) != want) fail("$name: Fasting's gold isn't ${if (fasting) "the ring" else "Start fast"}")
        // The back link, the plan chip, the ring's line, the other of ring and button and More options at least.
        val ink = count(SemanticsMatcher.expectValue(LitGoldKey, false))
        if (ink < (if (scrolled) 1 else 5)) fail("$name: only $ink other things on Fasting checked for gold")
    }

    private fun check(name: String) {
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertReadable(compose, name, FastingScreenRules.STAGES.map { it.name }, mustShow = false)
        ScreenShots.assertNoBrokenWords(compose, name)
        assertRowsAsTheMockup(name)
        // Walk-through 2026-12-01 A21: the ✎ pencils, Remove, Edit and every link take a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverEmpty() = shoot("cover-dark-empty", Fill.EMPTY)

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverOne() = shoot("cover-dark-one", Fill.ONE)

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverMany() = shoot("cover-dark-many", Fill.MANY)

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverManyLight() = shoot("cover-light-many", Fill.MANY, ThemeChoice.LIGHT)

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerEmpty() = shoot("inner-dark-empty", Fill.EMPTY)

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerOne() = shoot("inner-dark-one", Fill.ONE)

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerMany() = shoot("inner-dark-many", Fill.MANY)

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerManyLight() = shoot("inner-light-many", Fill.MANY, ThemeChoice.LIGHT)

    // ---- Works by hand (the quality gate's (3)) ----

    private fun tap(text: String) {
        val nodes = compose.onAllNodes(hasText(text), useUnmergedTree = false)
        // ci run 51259552898: after a fast is discarded on the core's thread, More options can come back a few frames
        // late; wait for the words in real time (up to 8 s on a busy runner, ci run 52541047303) before failing.
        var waited = 0
        while (nodes.fetchSemanticsNodes().isEmpty() && waited < 8_000) {
            Thread.sleep(20)
            waited += 20
            compose.mainClock.advanceTimeBy(16)
            compose.waitForIdle()
        }
        if (nodes.fetchSemanticsNodes().isEmpty()) fail("\"$text\" isn't on screen to tap")
        nodes[0].performClick()
        settle()
    }

    /**
     * A button's command runs on the core's own thread (MekaCore's confined dispatcher), off the paused test clock:
     * wait for it in real time (up to 3 s), then let the screen settle.
     */
    private fun awaitCore(what: String, done: () -> Boolean) {
        var waited = 0
        while (!done() && waited < 3_000) {
            Thread.sleep(20)
            waited += 20
            compose.mainClock.advanceTimeBy(16)
        }
        if (!done()) fail("$what: the core never did it")
        settle()
    }

    // A known flake (CI runs 1477, 1551, 1552): Robolectric sometimes reports Health Connect's service missing here
    // while the Goals screen's Workouts and Sleep sections ask whether Health Connect is there.
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun goalsTileOpensTheScreenAndBackLeavesIt() {
        val core = prepared(Fill.EMPTY)
        compose.mainClock.autoAdvance = false
        compose.setContent { MekaTheme { GoalsRoute(core) } }
        settle()
        // The tile is small: the habits' heading shows on the cover screen without scrolling.
        ScreenShots.assertShows(compose, "goals", "Not fasting")
        ScreenShots.assertShows(compose, "goals", "HABITS")
        compose.onNodeWithTag("fasting-tile").performClick()
        settle()
        ScreenShots.assertShows(compose, "goals", "‹ Goals")
        ScreenShots.assertShows(compose, "goals", "Start fast")
        tap("‹ Goals")
        if (shown("‹ Goals")) fail("the Fasting screen didn't close")
    }

    /** Walk-through week 5, A17: More options' Started earlier and Longer fast are rows opening sheets, not chip rows. */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun moreOptionsRowsOpenTheirSheetsByHand() {
        val core = prepared(Fill.EMPTY)
        compose.mainClock.autoAdvance = false
        compose.setContent { MekaTheme { FastingPane(core, onClose = {}) } }
        settle()
        // Walk-through 2026-11-22 A21: the plan chip's whole 48 dp box takes the tap, not only the drawn chip.
        ScreenShots.assertTallTarget(compose, "Fasting plan chip",
            androidx.compose.ui.test.hasContentDescription("Plan ", substring = true) and androidx.compose.ui.test.hasClickAction())
        tap(FastingScreenRules.MORE_OPTIONS)
        if (shown("30 min ago")) fail("Started earlier's times are open on the page")
        if (shown("36 h")) fail("Longer fast's lengths are open on the page")
        tap(FastingChoiceRules.EARLIER_HEAD)
        compose.onNodeWithTag(NOTIFY_CHOICE_SHEET_TAG).assertExists()
        ScreenShots.assertShows(compose, "earlier", LoneWordGlue.kept("Goal 16 h · 14 h to go"))
        tap("2 h ago")
        awaitCore("Started 2 h ago") { core.fastingView.value.current != null }
        val cur = core.fastingView.value.current!!
        if (cur.extended || cur.targetHours != 16) fail("a fast started earlier isn't on the plan's goal")
        if (shown(LoneWordGlue.kept(FastingChoiceRules.EARLIER_NOTE))) fail("the Started earlier sheet stayed open")
        runBlocking { core.discardFast() }
        // ci run 52541047303: More options was still missing 3 s after the discard; wait for the core's view to drop
        // the fast first, then for the words.
        awaitCore("Discard the fast") { core.fastingView.value.current == null }
        tap(FastingScreenRules.MORE_OPTIONS)
        tap(FastingChoiceRules.LONGER_HEAD)
        compose.onNodeWithTag(NOTIFY_CHOICE_SHEET_TAG).assertExists()
        ScreenShots.assertShows(compose, "longer", LoneWordGlue.kept("Check with your GP first · Starts now · ends in 5 d 00 h"))
        tap("2 days")
        awaitCore("Start a 2-day fast") { core.fastingView.value.current?.extended == true }
        if (core.fastingView.value.current!!.targetHours != 48) fail("2 days didn't start a 48 h fast")
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun startEndTilesStagesAndMoreOptionsAllDoSomething() {
        val core = prepared(Fill.EMPTY)
        compose.mainClock.autoAdvance = false
        compose.setContent { MekaTheme { FastingPane(core, onClose = {}) } }
        settle()
        // More options: a fast started earlier, longer fasts with the GP note first.
        tap(FastingScreenRules.MORE_OPTIONS)
        ScreenShots.assertShows(compose, "more", "Started earlier")
        ScreenShots.assertShows(compose, "more", "check with your GP first")
        assertOneGold("more", fasting = false)
        tap("Close")
        // The plan chip opens a sheet of the plans (walk-through week 5, A17: not an open chip row), each saying its
        // window; choosing 18:6 makes it the plan and closes the sheet.
        tap("16:8")
        compose.onNodeWithTag(NOTIFY_CHOICE_SHEET_TAG).assertExists()
        ScreenShots.assertShows(compose, "plan", LoneWordGlue.kept("Fast 18 h · eat 13:00–19:00"))
        tap("18:6")
        awaitCore("Choose 18:6") { core.fastingView.value.plan.targetHours == 18 }
        if (shown(LoneWordGlue.kept(FastingChoiceRules.PLAN_NOTE))) fail("the plan sheet stayed open")
        // Start fast: the button becomes End fast and the Started and Goal tiles appear.
        compose.onNodeWithTag("fasting-main").performClick()
        awaitCore("Start fast") { core.fastingView.value.current != null }
        ScreenShots.assertShows(compose, "start", "End fast")
        ScreenShots.assertShows(compose, "start", "Goal")
        assertOneGold("start", fasting = true)
        // The Started tile opens its choices.
        compose.onAllNodes(hasText("Started", substring = false), useUnmergedTree = true).fetchSemanticsNodes()
            .ifEmpty { fail("no Started tile") }
        tap("Started")
        ScreenShots.assertShows(compose, "tile", LoneWordGlue.kept(FastingChoiceRules.START_NOTE))
        // Just started: only the moves that keep the start in the past (no +30 min).
        if (shown("+30 min")) fail("the start sheet offers a move into the future")
        val started = core.fastingView.value.current!!.startedAtMs
        tap("−1 h")
        awaitCore("Move the start") { core.fastingView.value.current?.startedAtMs == started - hourMs }
        // The Goal tile opens this fast's goals (the new plan's 18 h lit); 20 h sets it.
        compose.onAllNodes(hasText("Goal", substring = false), useUnmergedTree = true)[0].performClick()
        settle()
        ScreenShots.assertShows(compose, "goal", LoneWordGlue.kept(FastingChoiceRules.GOAL_NOTE))
        tap("20 h")
        awaitCore("Set the goal") { core.fastingView.value.current?.targetHours == 20 }
        if (shown(LoneWordGlue.kept(FastingChoiceRules.GOAL_NOTE))) fail("the goal sheet stayed open")
        // Two hours on, End fast ends it and offers Undo end.
        clock += 2 * hourMs
        compose.onNodeWithTag("fasting-main").performClick()
        awaitCore("End fast") { core.fastingView.value.current == null }
        ScreenShots.assertShows(compose, "end", "Start fast")
        assertOneGold("end", fasting = false)
        ScreenShots.assertShows(compose, "end", FastingScreenRules.UNDO_END)
        // Down to the stages: one opens its words and evidence.
        var swipes = 0
        while (!shown("Switching to fat") && swipes < MAX_SWIPES) {
            compose.onRoot().performTouchInput { swipeUp(startY = bottom * 0.85f, endY = bottom * 0.45f, durationMillis = 400) }
            settle()
            swipes++
        }
        tap("Switching to fat")
        ScreenShots.assertShows(compose, "stage", "As glycogen runs low")
        // The stages' ⓘ unfolds the timings caveat (with the GP line) under the rows, and folds it again.
        compose.onNodeWithTag(FASTING_STAGES_INFO_TAG).performClick()
        settle()
        compose.onNodeWithTag(FASTING_STAGES_NOTE_TAG, useUnmergedTree = true).assertExists()
        ScreenShots.assertShows(compose, "stages-info", "check with your GP first")
        compose.onNodeWithTag(FASTING_STAGES_INFO_TAG).performClick()
        settle()
        compose.onNodeWithTag(FASTING_STAGES_NOTE_TAG, useUnmergedTree = true).assertDoesNotExist()
    }
}
