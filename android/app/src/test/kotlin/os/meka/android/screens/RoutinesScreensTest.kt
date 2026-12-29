package os.meka.android.screens

import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.hasText
import os.meka.core.domain.RoutinesPageRules
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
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
import os.meka.android.ask.LIFE_ADD_GOLD_TAG
import os.meka.android.ask.LIFE_ADD_QUIET_TAG
import os.meka.android.ask.NEW_ROUTINE_TAG
import os.meka.android.ask.RoutinesPane
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.core.domain.DateGlue
import os.meka.core.domain.RoutineOutcome
import os.meka.core.domain.RoutineIdeas
import os.meka.core.domain.LifePageRules
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.RoutineRules
import os.meka.core.domain.RoutineSentence
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore
import kotlin.random.Random
import kotlin.test.fail

/**
 * The quality gate for Ask → Daily → Routines (slice 1): no routines yet (the four starters) and three added with one
 * paused, on the Fold's cover and inner screens, Dark (and Light). Saved under `routines/` and read for nonsense, cut
 * lines, broken words, split dates and clocks, lone words and stray dots, and every button answering a 48 dp touch.
 * By hand: Add puts a starter under YOUR ROUTINES, the switch pauses and resumes it, its card opens its page (shot and
 * read the same way) where a label tap moves the label on, ‹ Routines comes back, and Remove takes it away and offers
 * the starter again. Invented data only (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class RoutinesScreensTest {
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London

    private companion object {
        const val SETTLE_MS = 3_000L

        /** Words of the page's help, which show only while the ⓘ is open. */
        val HELP = listOf("never sends a message", "Nothing is saved until", "Its switch pauses it")
    }

    private enum class Fill { EMPTY, MANY }

    private fun core(): MekaCore = MekaCore(
        householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
        secureRandom = Random(67), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    private fun turns(ms: Long = SETTLE_MS) {
        repeat((ms / 100).toInt()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
    }

    private fun until(done: () -> Boolean) {
        // 120 short turns (it stops as soon as [done] holds): 60 was too few on a busy CI runner.
        repeat(120) {
            if (done()) return@repeat
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
        }
        turns()
    }

    private fun onScreen(text: String): Boolean = ScreenShots.texts(compose).any { DateGlue.plain(it).contains(text) }

    private fun assertTouchTargets(name: String) {
        val small = compose.onAllNodes(hasClickAction() and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .fetchSemanticsNodes()
            .filter { it.size.height / compose.density.density < 47.5f }
            .map { n ->
                val label = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
                    ?: n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: "?"
                "\"$label\" ${(n.size.height / compose.density.density).toInt()} dp"
            }
        if (small.isNotEmpty()) fail("$name: buttons under 48 dp to tap:\n" + small.joinToString("\n") { "- $it" })
    }

    private fun count(tag: String) = compose.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().size

    private fun pane(name: String, fill: Fill, theme: ThemeChoice = ThemeChoice.DARK, shot: Boolean = true): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        val core = core()
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            if (fill == Fill.MANY) {
                core.addStarterRoutine("sunday-reset")
                core.addStarterRoutine("study-night")
                val payday = core.addStarterRoutine("payday-check")?.id
                if (payday != null) core.setRoutineOn(payday, false)
            }
            core.tick()
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    RoutinesPane(core, onClose = {})
                }
            }
        }
        val v = core.routinesView.value
        until { onScreen(RoutineRules.TITLE) && (fill == Fill.EMPTY || onScreen(RoutineRules.YOURS.uppercase())) }
        compose.waitForIdle()
        // Walk-through 2026-11-08 A20: a by-hand walk opens on the empty screen, so its shot is taken where the hand has changed it.
        if (shot) compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("routines", name))
        val lines = listOf(v.summary) + v.rows.flatMap { listOf(it.name, it.line) } +
            v.starters.flatMap { listOf(it.name, it.line) }
        // Walk-through A29: a starter's time is on its tile only, not said again as "Weekdays at 07:00".
        v.starters.forEach { if (onScreen(it.whenLine)) fail("$name: ${it.name}'s time is on the tile and again as \"${it.whenLine}\"") }
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertDatesWhole(compose, name)
        ScreenShots.assertClocksWhole(compose, name)
        ScreenShots.assertNumbersWhole(compose, name)
        ScreenShots.assertShows(compose, name, RoutineRules.TITLE)
        // Walk-through 2026-12-01 A21: every pill, row, link and glyph on screen takes a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        ScreenShots.assertNoLoneWords(compose, name, lines)
        ScreenShots.assertNoDotStartingALine(compose, name, lines)
        ScreenShots.assertNoDotEndingALine(compose, name, lines)
        assertTouchTargets(name)
        assertOneGold(name, atLeastMarked = 2)
        ScreenShots.assertReadable(compose, name, emptyList(), mustShow = false)
        // Walk-through 2026-11-08 A12: every day tile one width (MON–FRI's no wider than DAILY's), so the names start
        // in one column, and no row's steps or tile's day drawn cut ("What came i…").
        val tiles = compose.onAllNodes(hasTestTag("routine-day-tile"), useUnmergedTree = true).fetchSemanticsNodes()
            .map { it.size.width }.distinct()
        if (tiles.size > 1) fail("$name: the day tiles differ in width: $tiles px")
        // Checked on the closed Fold, where the steps wrap; on the open Fold each fits one line, but the check read a
        // layout narrower than the one drawn (CI run 43071636494; the published inner shot shows them whole), as A6's did.
        if (name.startsWith("cover")) {
            ScreenShots.assertNotCut(compose, name, v.rows.map { LoneWordGlue.kept(it.line) } + v.rows.map { it.day } + v.starters.map { it.day })
        }
        // Week 8, A15: the page's help (the rule, the ideas' note) stands behind the ⓘ, and + Add is its gold.
        HELP.filter { onScreen(it) }.takeIf { it.isNotEmpty() }?.let { fail("$name: help stands open on the list: $it") }
        if (count(LIFE_ADD_GOLD_TAG) != 1) fail("$name: + Add isn't the page's gold")
        when (fill) {
            Fill.EMPTY -> {
                if (v.summary != RoutineRules.EMPTY_LINE) fail("$name: the summary reads \"${v.summary}\"")
                if (count("routine-row") != 0) fail("$name: rows with no routines")
                if (count("routine-starter") != 3) fail("$name: ${count("routine-starter")} starters, not 3")
                // Walk-through 2026-12-20 A4 (g16 8): the Morning brief comes by itself, so it isn't offered as a routine.
                if (onScreen("Morning brief")) fail("$name: Morning brief is offered as a routine beside the brief that already comes")
            }
            Fill.MANY -> {
                if (v.summary != "2 on · 1 paused") fail("$name: the summary reads \"${v.summary}\"")
                if (count("routine-row") != 3) fail("$name: ${count("routine-row")} rows, not 3")
                // The design check (2026-11-07): the mockup's rows carry no next run or Remove (both on the page).
                if (onScreen("Next: tonight")) fail("$name: a row still says its next run")
                if (!onScreen("Paused · ")) fail("$name: the paused routine isn't marked")
            }
        }
        return core
    }

    /**
     * Walk-through 2026-12-06 A15 (g9 6): Routines drew + New (now + Add), the switches, the starters' Adds, the day labels, "Asks
     * you" and the running card's marks all gold. Each screen now has exactly one gold thing, its lead (+ Add, Run now,
     * or Carry on while a run waits); the rest are marked and drawn in the strong ink.
     */
    private fun assertOneGold(name: String, atLeastMarked: Int) {
        compose.waitForIdle()
        val gold = compose.onAllNodes(SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, true), useUnmergedTree = true)
            .fetchSemanticsNodes().size + count(LIFE_ADD_GOLD_TAG)
        if (gold != 1) fail("$name: $gold gold things, not the one lead")
        val marked = compose.onAllNodes(SemanticsMatcher.keyIsDefined(os.meka.android.ask.LitGoldKey), useUnmergedTree = true)
            .fetchSemanticsNodes().size
        if (marked < atLeastMarked) fail("$name: only $marked things checked for gold")
    }

    /** New routine's one gold is [lead] (the mic, or Save routine). */
    private fun assertNewGold(name: String, lead: String, atLeastMarked: Int) {
        assertOneGold(name, atLeastMarked)
        val lit = SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, true)
        if (compose.onAllNodes(lit and hasTestTag(lead), useUnmergedTree = true).fetchSemanticsNodes().size != 1) fail("$name: the gold isn't $lead")
    }

    /** By hand: Add a starter, pause it with its switch and switch it back on, then Remove it from its page. */
    /**
     * Walk-through 2026-12-20 A11 (g15 4: the page's steps loose beside New routine's cards): every step is its own card,
     * its number ring a card's padding in from the card's edge (it sat on the page's edge), the cards apart.
     */
    private fun assertStepsInCards(name: String) {
        if (!RoutinesPageRules.STEPS_IN_CARDS) fail("$name: the steps aren't kept in cards")
        val cards = compose.onAllNodes(hasTestTag("routine-step"), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
        val rings = compose.onAllNodes(hasTestTag(os.meka.android.ask.ROUTINE_STEP_RING_TAG), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
        if (cards.isEmpty() || cards.size != rings.size) fail("$name: ${cards.size} step cards, ${rings.size} rings")
        val pad = RoutinesPageRules.STEP_CARD_PAD_DP * compose.density.density
        cards.zip(rings).forEachIndexed { i, (card, ring) ->
            val inset = ring.left - card.left
            if (inset < pad - compose.density.density || inset > pad + compose.density.density) {
                fail("$name: step ${i + 1}'s ring sits ${(inset / compose.density.density).toInt()} dp in from its card, not ${RoutinesPageRules.STEP_CARD_PAD_DP}")
            }
            if (ring.top < card.top || ring.bottom > card.bottom + 1f) fail("$name: step ${i + 1}'s ring $ring isn't inside its card $card")
        }
        cards.zipWithNext().forEach { (a, b) -> if (b.top < a.bottom + compose.density.density) fail("$name: step cards $a and $b touch") }
    }

    /** A11 (g15 4): LAST TIME's line and every step's outcome sit inside its one card's padded inside. */
    private fun assertLastTimeInCard(name: String, words: List<String>) {
        if (!RoutinesPageRules.LAST_TIME_IN_CARD) fail("$name: LAST TIME isn't kept in a card")
        val inside = compose.onAllNodes(hasTestTag(os.meka.android.ask.ROUTINE_LAST_INSIDE_TAG), useUnmergedTree = true).fetchSemanticsNodes()
            .singleOrNull()?.boundsInRoot ?: fail("$name: no LAST TIME card")
        for (w in words) {
            val node = compose.onAllNodes(hasText(os.meka.core.domain.LoneWordGlue.kept(w), substring = true), useUnmergedTree = true)
                .fetchSemanticsNodes().lastOrNull() ?: fail("$name: \"$w\" isn't on screen")
            val b = node.boundsInRoot
            if (b.left < inside.left - 1f || b.right > inside.right + 1f || b.top < inside.top - 1f || b.bottom > inside.bottom + 1f)
                fail("$name: \"$w\" $b isn't inside LAST TIME's card $inside")
        }
    }

    private fun byHand(core: MekaCore) {
        val name = "routines-by-hand"
        fun tap(description: String) {
            val n = compose.onAllNodes(hasContentDescription(description) and hasClickAction())
            // byHand flaked once on CI (run 43983911999): the core had moved on but the card's next step wasn't drawn yet.
            if (n.fetchSemanticsNodes().isEmpty()) until { n.fetchSemanticsNodes().isNotEmpty() }
            if (n.fetchSemanticsNodes().isEmpty()) fail("$name: no \"$description\"")
            n[0].performSemanticsAction(SemanticsActions.OnClick)
        }
        fun sunday() = core.routinesView.value.rows.firstOrNull { it.name == "Sunday reset" }
        tap("${RoutineRules.ADD} Sunday reset")
        until { sunday() != null && count("routine-row") == 1 }
        if (sunday() == null) fail("$name: Add didn't add Sunday reset")
        if (!onScreen("Added Sunday reset")) fail("$name: Add didn't say so")
        // Walk-through 2026-11-15 A8: the shot is the routine just added, switched on ("1 on"), not "All paused" under
        // "Added Sunday reset", which read as if a new routine starts paused.
        if (core.routinesView.value.summary != "1 on" || sunday()?.on != true) fail("$name: Sunday reset wasn't added switched on")
        ScreenShots.reshootAfterHand(compose, "routines", "cover-dark-by-hand") // A20: Sunday reset added, on
        tap("Pause Sunday reset")
        until { sunday()?.on == false }
        if (sunday()?.on != false) fail("$name: the switch didn't pause it")
        tap("Switch on Sunday reset")
        until { sunday()?.on == true }
        if (sunday()?.on != true) fail("$name: the switch didn't switch it back on")
        // Slice 2: the card opens the routine's page; a tap on a step's label moves it on; ‹ Routines comes back.
        compose.onAllNodes(hasTestTag("routine-row") and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        until { count("routine-step") == 4 }
        if (count("routine-step") != 4) fail("$name: the page doesn't show Sunday reset's 4 steps")
        val d = core.routinesView.value.detail(sunday()!!.id)!!
        val lines = listOf(d.name, d.whenLine) + listOfNotNull(d.history.takeIf { it.isNotEmpty() }) + d.steps.map { it.title }
        tap(d.steps[0].spoken)
        until { core.routinesView.value.detail(d.id)?.steps?.first()?.badge == "Asks you" }
        if (core.routinesView.value.detail(d.id)?.steps?.first()?.badge != "Asks you") fail("$name: the label didn't move on")
        // Walk-through 2026-12-06 A12 (g9 2): the page's shot was taken before the label's tap, so step 1 read "Just
        // show" there and "Asks you" on the running and last-time shots of the same routine. The page is now shot after
        // the tap, showing the mode the run then uses, and the drawn row must say so too.
        val asked = core.routinesView.value.detail(d.id)!!.steps.first()
        until { compose.onAllNodes(hasContentDescription(asked.spoken)).fetchSemanticsNodes().isNotEmpty() }
        if (compose.onAllNodes(hasContentDescription(asked.spoken)).fetchSemanticsNodes().isEmpty()) {
            fail("$name: the page's step 1 doesn't show Asks you after the tap")
        }
        ScreenShots.reshootAfterHand(compose, "routines", "cover-dark-page")
        ScreenShots.assertSensible(compose, "$name-page")
        ScreenShots.assertNoBrokenWords(compose, "$name-page")
        ScreenShots.assertDatesWhole(compose, "$name-page")
        ScreenShots.assertNoLoneWords(compose, "$name-page", lines)
        ScreenShots.assertNoDotStartingALine(compose, "$name-page", lines)
        ScreenShots.assertNoDotEndingALine(compose, "$name-page", lines)
        assertTouchTargets("$name-page")
        assertOneGold("$name-page", atLeastMarked = 4)
        assertStepsInCards("$name-page")
        if (count(os.meka.android.ask.ROUTINE_LAST_INSIDE_TAG) != 0) fail("$name-page: a LAST TIME card on a routine that never ran")
        // Week 8, A15: the page's help stands behind its ⓘ, which unfolds it and folds it away again.
        val pageHelp = listOf("to change it between", "starts it straight away")
        pageHelp.filter { onScreen(it) }.takeIf { it.isNotEmpty() }?.let { fail("$name-page: help stands open: $it") }
        tap(LifePageRules.INFO_LABEL)
        until { pageHelp.all { onScreen(it) } }
        pageHelp.filterNot { onScreen(it) }.takeIf { it.isNotEmpty() }?.let { fail("$name-page: the ⓘ leaves out $it") }
        // Walk-through 2026-12-20 A12 (g15 2): the rule is the list's ⓘ's, not said again on a routine's page.
        if (onScreen("never sends a message")) fail("$name-page: the ⓘ repeats the list's rule")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("routines", "cover-dark-page-info"))
        ScreenShots.assertNoBrokenWords(compose, "$name-page-info")
        assertTouchTargets("$name-page-info")
        assertOneGold("$name-page-info", atLeastMarked = 4)
        tap(LifePageRules.INFO_LABEL)
        until { pageHelp.none { onScreen(it) } }
        pageHelp.filter { onScreen(it) }.takeIf { it.isNotEmpty() }?.let { fail("$name-page: the ⓘ folded leaves $it open") }
        // Slice 3: Run now shows the Running now card; Carry on, Carry on (Tidy the inbox is Inbox autopilot's, so it
        // goes by), Skip this step, and Last time says what each step came to.
        fun page() = core.routinesView.value.detail(d.id)
        tap("${RoutineRules.RUN_NOW}: ${d.name}")
        until { page()?.running != null && count("routine-running") == 1 }
        if (count("routine-running") != 1) fail("$name: Run now didn't show the Running now card")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("routines", "cover-dark-running"))
        val c = page()!!.running!!
        val runLines = listOf(c.stepTitle, "${c.progress} · ${c.place} · ${c.state}")
        ScreenShots.assertSensible(compose, "$name-running")
        ScreenShots.assertNoBrokenWords(compose, "$name-running")
        ScreenShots.assertNoLoneWords(compose, "$name-running", runLines)
        ScreenShots.assertNoDotEndingALine(compose, "$name-running", runLines)
        assertTouchTargets("$name-running")
        assertOneGold("$name-running", atLeastMarked = 4)
        // Week 8, A15: Stop is a pill like Carry on and Skip this step, the three on one line inside the card.
        val runPills = listOf(RoutineRules.CARRY_ON, RoutineRules.SKIP_STEP, RoutineRules.STOP)
        ScreenShots.assertPills(compose, "$name-running", runPills)
        ScreenShots.assertEachOneLine(compose, "$name-running", runPills)
        if (!onScreen(RoutineRules.WAITING)) fail("$name: an Asks you step doesn't say it's waiting on you")
        if (page()!!.steps.first().badge != asked.badge) fail("$name: the run's step 1 isn't the mode the page shows")
        // Walk-through 2026-11-15 A8: LAST TIME never says it hasn't run while its first run is going.
        if (onScreen("It hasn't run yet")) fail("$name: LAST TIME says it hasn't run beside Running now")
        // Walk-through 2026-12-27 A11 (g17 4): nor "Its first run is going now…" under LAST RUN's "First run": no LAST
        // TIME at all while the first run goes; (g17 5) the card doesn't name the routine again under the page's title.
        if (page()?.history != "") fail("$name: LAST TIME reads \"${page()?.history}\"")
        if (onScreen(RoutineRules.LAST_TIME.uppercase()) || count(os.meka.android.ask.ROUTINE_LAST_INSIDE_TAG) != 0) {
            fail("$name: a LAST TIME beside its first run")
        }
        val runCard = compose.onAllNodes(hasTestTag("routine-running"), useUnmergedTree = true).fetchSemanticsNodes().single().boundsInRoot
        val namedInCard = compose.onAllNodes(hasText(os.meka.core.domain.LoneWordGlue.kept(c.name)), useUnmergedTree = true)
            .fetchSemanticsNodes().any { runCard.contains(it.boundsInRoot.center) }
        if (namedInCard) fail("$name: the Running now card names ${c.name} again under the page's title")
        // Walk-through A12: the bar shows the step it's on, and LAST RUN beside Running now isn't "Not yet"; walk-through
        // 2026-11-22 A6: nor "Now", as no run has finished: it says First run.
        if (c.fraction <= 0f) fail("$name: step 1's bar is empty")
        if (!onScreen(RoutineRules.FIRST_RUN_TILE) || onScreen(RoutineRules.NOT_YET) || ScreenShots.texts(compose).any { DateGlue.plain(it) == "Now" }) {
            fail("$name: LAST RUN doesn't say First run while its first run goes")
        }
        tap("${RoutineRules.CARRY_ON}: ${c.stepTitle}")
        until { page()?.running?.progress == "Step 2 of 4" }
        tap("${RoutineRules.CARRY_ON}: ${page()!!.running!!.stepTitle}")
        until { page()?.running?.progress == "Step 4 of 4" }
        if (page()?.running?.progress != "Step 4 of 4") fail("$name: the run didn't let Inbox autopilot's step go by")
        tap("${RoutineRules.SKIP_STEP}: ${page()!!.running!!.stepTitle}")
        until { page()?.running == null && count("routine-running") == 0 }
        if (count("routine-running") != 0) fail("$name: the card stayed after the last step")
        if (page()?.lastSteps?.map { it.outcome } != listOf(RoutineOutcome.DONE, RoutineOutcome.DONE, RoutineOutcome.LEFT, RoutineOutcome.SKIPPED)) {
            fail("$name: the run's steps came to ${page()?.lastSteps?.map { it.outcome }}")
        }
        // Walk-through 2026-12-27 A11 (g17 4): the rows say how the run went, under LAST RUN's "Today …"; no sentence
        // counts them again ("Today at 20:05 · 2 done, 1 left to autopilot, 1 skipped").
        if (onScreen("1 left to autopilot") || onScreen("1 skipped") || onScreen(" done,")) fail("$name: Last time counts its rows again")
        if (!onScreen(RoutineRules.LAST_TIME.uppercase())) fail("$name: no LAST TIME over the run's rows")
        if (!onScreen(RoutineOutcome.LEFT.label)) fail("$name: Last time doesn't list the steps")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("routines", "cover-dark-last-time"))
        assertOneGold("$name-last-time", atLeastMarked = 4)
        assertStepsInCards("$name-last-time")
        assertLastTimeInCard("$name-last-time", page()!!.lastSteps.map { it.title })
        tap("Back to ${RoutineRules.BACK}")
        until { count("routine-page") == 0 && count("routine-row") == 1 }
        if (count("routine-page") != 0) fail("$name: ‹ Routines left the page open")
        if (compose.onAllNodes(hasContentDescription("${RoutineRules.REMOVE} Sunday reset")).fetchSemanticsNodes().isNotEmpty()) {
            fail("$name: Remove is still on the list's row")
        }
        compose.onAllNodes(hasTestTag("routine-row") and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        until { count("routine-step") == 4 }
        tap("${RoutineRules.REMOVE} Sunday reset")
        until { sunday() == null && count("routine-starter") == 3 }
        if (sunday() != null) fail("$name: Remove left it")
        if (count("routine-starter") != 3) fail("$name: the starter isn't offered again")
    }

    /**
     * Slice 4 by hand: + Add opens New routine; the mockup's sentence typed becomes WHEN Sundays 19:00 and four steps
     * (shot and read); a part that would text someone is left out and named; a tap on Plan next week's label moves it
     * on; Save routine adds it switched on and the list says when it first runs.
     */
    private fun newRoutine(core: MekaCore, light: Boolean = false) {
        val name = if (light) "routines-new-light" else "routines-new"
        fun tap(description: String) {
            val n = compose.onAllNodes(hasContentDescription(description) and hasClickAction())
            // byHand flaked once on CI (run 43983911999): the core had moved on but the card's next step wasn't drawn yet.
            if (n.fetchSemanticsNodes().isEmpty()) until { n.fetchSemanticsNodes().isNotEmpty() }
            if (n.fetchSemanticsNodes().isEmpty()) fail("$name: no \"$description\"")
            n[0].performSemanticsAction(SemanticsActions.OnClick)
        }
        tap("Add")
        until { count(NEW_ROUTINE_TAG) == 1 }
        if (count(NEW_ROUTINE_TAG) != 1) fail("$name: + Add didn't open New routine")
        // Week 8, A15: one gold thing: the mic while there is nothing to save, then Save routine.
        assertNewGold("$name-empty", "new-routine-mic", atLeastMarked = 2)
        if (!light) compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("routines", "cover-dark-new-empty"))
        val field = compose.onNodeWithTag("new-routine-field")
        field.performTextInput("plan next week")
        until { count("new-routine-problem") == 1 }
        assertNewGold("$name-no-day", "new-routine-mic", atLeastMarked = 4)
        field.performTextClearance()
        field.performTextInput(RoutineSentence.HINT + ", and text ${ShotLife.PARTNER} I'm home")
        until { count("new-routine-step") == 4 }
        if (count("new-routine-step") != 4) fail("$name: ${count("new-routine-step")} steps, not 4")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("routines", if (light) "cover-light-new" else "cover-dark-new"))
        // Back, the mic, Save, the four labels and what was left out.
        assertNewGold(name, "new-routine-save", atLeastMarked = 8)
        val d = RoutineSentence.draft(RoutineSentence.HINT + ", and text ${ShotLife.PARTNER} I'm home")
        val lines = listOfNotNull(RoutineSentence.FOOT, RoutineSentence.NOTE, d.leftOut, d.whenTile) + d.steps.map { it.title }
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertClocksWhole(compose, name)
        ScreenShots.assertNoLoneWords(compose, name, lines)
        ScreenShots.assertNoDotStartingALine(compose, name, lines)
        ScreenShots.assertNoDotEndingALine(compose, name, lines)
        assertTouchTargets(name)
        if (!onScreen("Sundays 19:00")) fail("$name: WHEN doesn't say Sundays 19:00")
        if (count("new-routine-left-out") != 1 || !onScreen("Left out: Text ${ShotLife.PARTNER}")) fail("$name: the text to ${ShotLife.PARTNER} isn't named as left out")
        if (light) return
        tap(d.steps[1].spoken)
        until { onScreen("Just show") && compose.onAllNodes(hasContentDescription(d.steps[1].spoken)).fetchSemanticsNodes().isEmpty() }
        tap("${RoutineSentence.SAVE}: ${d.name}, ${d.whenTile}, 4 steps")
        until { core.routinesView.value.rows.isNotEmpty() && count(NEW_ROUTINE_TAG) == 0 }
        val row = core.routinesView.value.rows.singleOrNull() ?: fail("$name: Save didn't add it")
        if (row.name != "Sunday evening") fail("$name: saved as \"${row.name}\"")
        val page = core.routinesView.value.detail(row.id)!!
        if (page.steps[1].badge != "Just show") fail("$name: the label he chose wasn't kept (${page.steps[1].badge})")
        if (page.steps.any { it.title.contains(ShotLife.PARTNER) }) fail("$name: a step that texts someone was saved")
        if (!onScreen("Saved Sunday evening · first run")) fail("$name: the list doesn't say it was saved")
        // Walk-through 2026-11-15 A8: Sunday evening is Sunday reset in his words, so START WITH ONE doesn't offer it again.
        until { count("routine-starter") == 2 }
        if (count("routine-starter") != 2 || core.routinesView.value.starters.any { it.key == "sunday-reset" }) {
            fail("$name: Sunday reset is still offered beside the Sunday evening just saved")
        }
        // Walk-through 2026-11-22 A12: the saved routine's line is short, like its siblings, never cut with ….
        if (row.line != "Bills, plan next week, tidy inbox, bins") fail("$name: its line reads \"${row.line}\"")
        ScreenShots.assertNotEllipsized(compose, name, core.routinesView.value.rows.map { it.line })
        ScreenShots.reshootAfterHand(compose, "routines", "cover-dark-new-list") // A20: the list with the routine just saved
    }

    /**
     * Slice 5: IDEAS FROM YOUR WEEK. With a bin collected on Tuesdays, Bin night shows as a dashed tile saying why; a tap
     * opens New routine with its sentence filled in (WHEN Mondays and its step), Save routine adds it, and the idea goes.
     */
    @Test @Config(qualifiers = ScreenShots.COVER) fun ideas() {
        val name = "routines-ideas"
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, ThemeChoice.DARK)
        val core = core()
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            check(!core.addBin("Black bin every Tuesday").refused)
            core.tick()
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) { RoutinesPane(core, onClose = {}) }
            }
        }
        until { onScreen(RoutineIdeas.TITLE.uppercase()) }
        val idea = core.routinesView.value.ideas.singleOrNull() ?: fail("$name: ${core.routinesView.value.ideas.size} ideas, not 1")
        if (idea.name != "Bin night") fail("$name: the idea is \"${idea.name}\"")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("routines", "cover-dark-ideas"))
        val lines = listOf(idea.name, idea.why)
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertNoLoneWords(compose, name, lines)
        ScreenShots.assertNoDotStartingALine(compose, name, lines)
        ScreenShots.assertNoDotEndingALine(compose, name, lines)
        assertTouchTargets(name)
        if (count("routine-idea") != 1 || !onScreen("Bins go out on Tuesdays")) fail("$name: Bin night's tile doesn't say why")
        compose.onAllNodes(hasContentDescription(idea.spoken) and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        until { count(NEW_ROUTINE_TAG) == 1 && onScreen("Mondays") }
        if (!onScreen("Mondays")) fail("$name: New routine didn't open with Bin night's sentence")
        val d = RoutineSentence.draft(idea.sentence)
        compose.onAllNodes(hasContentDescription("${RoutineSentence.SAVE}: ${d.name}, ${d.whenTile}, 1 step") and hasClickAction())
            .fetchSemanticsNodes().ifEmpty { fail("$name: no Save routine for Bin night") }
        compose.onAllNodes(hasContentDescription("${RoutineSentence.SAVE}: ${d.name}, ${d.whenTile}, 1 step") and hasClickAction())[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        until { core.routinesView.value.rows.isNotEmpty() && count(NEW_ROUTINE_TAG) == 0 }
        val v = core.routinesView.value
        if (v.rows.singleOrNull()?.name != "Bin night") fail("$name: saved as ${v.rows.map { it.name }}")
        if (v.ideas.isNotEmpty()) fail("$name: Bin night is still offered after it was saved")
    }

    /** Week 8, A15 by hand: the ⓘ unfolds the page's help, the rule last, and folds it away again. */
    private fun infoByHand(name: String) {
        pane(name, Fill.MANY, shot = false)
        val info = hasContentDescription(LifePageRules.INFO_LABEL) and hasClickAction()
        val help = HELP - "Nothing is saved until" // no ideas on this page, so nothing about them
        compose.onAllNodes(info)[0].performSemanticsAction(SemanticsActions.OnClick)
        until { help.all { onScreen(it) } }
        help.filterNot { onScreen(it) }.takeIf { it.isNotEmpty() }?.let { fail("$name: the ⓘ leaves out $it") }
        if (onScreen("Nothing is saved until")) fail("$name: the ⓘ explains ideas the page doesn't show")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("routines", name))
        ScreenShots.assertNoBrokenWords(compose, name)
        assertTouchTargets(name)
        assertOneGold(name, atLeastMarked = 2)
        compose.onAllNodes(info)[0].performSemanticsAction(SemanticsActions.OnClick)
        until { help.none { onScreen(it) } }
        help.filter { onScreen(it) }.takeIf { it.isNotEmpty() }?.let { fail("$name: the ⓘ folded leaves $it open") }
    }

    /** Week 8, A15: while a run waits on him Carry on is the list's one gold and + Add steps back to its outline. */
    private fun runningList(name: String) {
        val core = pane(name, Fill.MANY, shot = false)
        val id = core.routinesView.value.rows.first { it.name == "Sunday reset" }.id
        // Its first step asks him, so the run waits on the list rather than going by.
        val first = core.routinesView.value.detail(id)!!.steps.first()
        runBlocking {
            core.setRoutineStepMode(id, first.index, first.nextCode!!)
            core.runRoutineNow(id)
        }
        until { count("routine-running") == 1 && count(LIFE_ADD_QUIET_TAG) == 1 }
        if (count("routine-running") != 1) fail("$name: no Running now card on the list")
        if (count(LIFE_ADD_QUIET_TAG) != 1 || count(LIFE_ADD_GOLD_TAG) != 0) fail("$name: + Add didn't step back for Carry on")
        assertOneGold(name, atLeastMarked = 4)
        assertTouchTargets(name)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("routines", name))
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun infoByHand() { infoByHand("cover-dark-many-info") }
    @Test @Config(qualifiers = ScreenShots.COVER) fun runningList() { runningList("cover-dark-list-running") }
    @Test @Config(qualifiers = ScreenShots.COVER) fun newRoutine() { newRoutine(pane("cover-dark-new-list", Fill.EMPTY, shot = false)) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun newRoutineLight() {
        newRoutine(pane("cover-light-new", Fill.EMPTY, ThemeChoice.LIGHT, shot = false), light = true)
    }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverEmpty() { pane("cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverMany() { pane("cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverManyLight() { pane("cover-light-many", Fill.MANY, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun innerMany() { pane("inner-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun byHand() { byHand(pane("cover-dark-by-hand", Fill.EMPTY, shot = false)) }
}
