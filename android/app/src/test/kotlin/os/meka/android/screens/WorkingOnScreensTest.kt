package os.meka.android.screens

import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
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
import os.meka.android.ask.WorkingOnPane
import os.meka.android.ask.STANDING_ERRANDS_TAG
import os.meka.android.ask.STANDING_ERRAND_ROW_TAG
import os.meka.core.domain.WorkingOnView
import androidx.compose.ui.test.hasAnyAncestor
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.core.domain.BookingCallFields
import os.meka.core.domain.BookingCallRules
import os.meka.core.domain.BookingCallState
import os.meka.core.domain.BookingNumberRules
import os.meka.core.domain.CivilDate
import os.meka.core.domain.DateGlue
import os.meka.core.domain.EntityTypes
import os.meka.core.domain.MekaSchema
import os.meka.core.domain.ObiHeard
import os.meka.core.domain.ObiJobFields
import os.meka.core.domain.ObiJobRules
import os.meka.core.domain.ObiJobState
import os.meka.core.domain.ObiStep
import os.meka.core.domain.ObiStepKind
import os.meka.core.domain.HelpPlace
import os.meka.core.domain.StandingErrand
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.WorkingOnGold
import os.meka.core.domain.WorkingOnRules
import os.meka.core.facade.MekaCore
import os.meka.core.sync.HlcClock
import os.meka.core.sync.InMemoryReplicaStore
import os.meka.core.sync.Replica
import os.meka.core.sync.ReplicaStore
import os.meka.core.sync.fv
import kotlin.random.Random
import kotlin.test.fail

/**
 * The quality gate for Ask → Daily → Obi is working on (Ada plans with you, part 3 slice 1): nothing to watch, one
 * chase due, and all three standing errands needing him, on the Fold's cover and inner screens, Dark (and the full one
 * in Light). Saved under `working-on/` and read for nonsense, cut lines, broken words, split dates and numbers, lone
 * words and stray dots, and every button answering a 48 dp touch. By hand: a card's button opens its place; Turn off
 * takes the card away and Turn on brings it back. Invented data only (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class WorkingOnScreensTest {
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London

    private companion object {
        const val SETTLE_MS = 3_000L
        /** A chaser's need this long or shorter ("Chase Casey: Quote for the fence") sits on one line of the cover. */
        const val ONE_LINE_NEED = 40
    }

    private enum class Fill { EMPTY, ONE, MANY, ERRANDS, CALL, FOUND, REDRAFTED }

    private var opened: HelpPlace? = null

    private fun core(store: ReplicaStore = InMemoryReplicaStore()): MekaCore = MekaCore(
        householdId = "hh", deviceId = "android", store = store, transport = null,
        secureRandom = Random(61), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    private fun turns(ms: Long = SETTLE_MS) {
        repeat((ms / 100).toInt()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
    }

    private fun until(done: () -> Boolean) {
        repeat(60) {
            if (done()) return@repeat
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
        }
        turns()
    }

    private fun onScreen(text: String): Boolean = ScreenShots.texts(compose).any { DateGlue.plain(it).contains(text) }
    private fun timesOnScreen(text: String): Int = ScreenShots.texts(compose).count { DateGlue.plain(it).contains(text) }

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

    /**
     * Walk-through A30 (2026-11-15): a call card's tiles stand one height with their figures at one size, and the
     * − / + sit under the PEOPLE tile with no "Party size" line repeating it.
     */
    private fun assertCallTiles(name: String) {
        val tiles = compose.onAllNodes(hasTestTag("call-tile"), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
        if (tiles.size != 3) fail("$name: ${tiles.size} call tiles, not 3")
        if (tiles.maxOf { it.height } - tiles.minOf { it.height } > 1f) fail("$name: the tiles stand different heights: ${tiles.map { it.height }}")
        if (tiles.maxOf { it.width } - tiles.minOf { it.width } > 1f) fail("$name: the tiles are different widths: ${tiles.map { it.width }}")
        val values = compose.onAllNodes(hasTestTag("call-tile-value"), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot.height }
        if (values.size != 3 || values.maxOf { it } - values.minOf { it } > 1f) fail("$name: the tiles' figures aren't one size: $values")
        // Exactly the old label: OBI MAY SAY's "Party size and time" stays.
        if (ScreenShots.texts(compose).any { DateGlue.plain(it).trim() == BookingCallRules.PARTY }) fail("$name: \"${BookingCallRules.PARTY}\" repeats the PEOPLE tile")
        val people = tiles.maxBy { it.left }
        val steps = listOf("call-less", "call-more").map { tag ->
            compose.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().singleOrNull()?.boundsInRoot
                ?: fail("$name: no $tag")
        }
        if (steps.any { it.top < people.bottom }) fail("$name: − / + aren't under the tiles")
        // The pair's middle sits under the PEOPLE tile (a pill's 48 dp touch area may reach a little past its edge).
        val middle = (steps.minOf { it.left } + steps.maxOf { it.right }) / 2
        if (middle !in people.left..people.right) fail("$name: − / + aren't under the PEOPLE tile (${steps} vs $people)")
    }

    /**
     * Week 3's walk-through (A19): a card's buttons start under its words (the card's own padding in from its left
     * edge), like the call card's Play, not pushed to the right edge.
     */
    private fun assertActionsStart(name: String, cardTag: String, pillTag: String) {
        // Whole, not cut at the screen's foot: a card half on screen still holds the button laid out below it.
        fun whole(tag: String) = compose.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes()
            .map { Rect(it.positionInRoot, Size(it.size.width.toFloat(), it.size.height.toFloat())) }
        val cards = whole(cardTag)
        val pills = whole(pillTag)
        if (pills.isEmpty()) fail("$name: no $pillTag to measure")
        val pad = MekaSpace.m.value * compose.density.density
        pills.forEach { b ->
            val card = cards.firstOrNull { it.left <= b.left && it.right >= b.right && it.top <= b.top && it.bottom >= b.bottom }
                ?: fail("$name: a $pillTag outside any $cardTag")
            val inset = b.left - card.left
            if (inset > pad + compose.density.density) {
                fail("$name: $pillTag starts ${(inset / compose.density.density).toInt()} dp in from its card's edge, not under its words (${MekaSpace.m.value.toInt()} dp)")
            }
        }
    }

    private suspend fun fill(core: MekaCore, fill: Fill) {
        when (fill) {
            Fill.EMPTY, Fill.ERRANDS, Fill.CALL, Fill.FOUND, Fill.REDRAFTED -> Unit
            Fill.ONE -> core.addWaiting(ShotLife.CHASED.title, ShotLife.CHASED.who, 0)
            Fill.MANY -> {
                // Week 9's walk-through (A4, g12 1, 2): Lists' own renewals and waiting-fors, so the watcher and the
                // chaser say what Lists says (the car insurance first, Taylor Whitfield to chase today).
                ShotLife.addRenewals(core)
                core.addOccasion(ShotLife.SAM_BIRTHDAY)
                ShotLife.addWaitingFors(core)
            }
        }
    }

    /**
     * Part 3 slice 4: two errands as the server leaves them (written here as Navilife's server would): one that needs
     * him, with what Obi found, his question and a draft; one still working through its steps. Invented data only.
     */
    private fun seedErrands(store: ReplicaStore) {
        var k = 0
        val server = Replica("hh", "server", HlcClock("server", { now }), store, MekaSchema) { "seed${k++}" }
        server.commitLocal(EntityTypes.OBI_JOB, "job-boiler", mapOf(
            ObiJobFields.ASK to "Find someone to service the boiler".fv(), ObiJobFields.ASKED_AT to (now - 3_600_000L).fv(),
            ObiJobFields.STATE to ObiJobState.NEEDS_YOU.code.fv(),
            ObiJobFields.STEPS to ObiJobRules.encodeSteps(listOf(
                ObiStep(ObiStepKind.SEARCH, "Find boiler engineers near home", "Gas Safe boiler service", true),
                ObiStep(ObiStepKind.WORK, "Compare what they charge", done = true),
                ObiStep(ObiStepKind.DRAFT, "Draft a booking request", done = true),
            )).fv(),
            ObiJobFields.FOUND to "Two Gas Safe engineers nearby offer a yearly service from £85; Oakfield Heating has slots next week.".fv(),
            ObiJobFields.NEED to "Which morning next week suits you for the engineer?".fv(),
            ObiJobFields.DRAFT to "Hello, I'd like to book a yearly boiler service next week, ideally a morning. Could you let me know what you have? Thanks, Jordan".fv(),
            ObiJobFields.DID_AT to (now - 600_000L).fv(),
        ))
        server.commitLocal(EntityTypes.OBI_JOB, "job-fence", mapOf(
            ObiJobFields.ASK to "Get three quotes for the fence".fv(), ObiJobFields.ASKED_AT to (now - 1_800_000L).fv(),
            ObiJobFields.STATE to ObiJobState.WORKING.code.fv(),
            ObiJobFields.STEPS to ObiJobRules.encodeSteps(listOf(
                ObiStep(ObiStepKind.SEARCH, "Find fencing firms near home", "fence installers", true),
                ObiStep(ObiStepKind.WORK, "Note what each one charges"),
            )).fv(),
            ObiJobFields.DID_AT to (now - 300_000L).fv(),
        ))
    }

    /**
     * Week 5's walk-through (A10): the boiler errand after Obi took "Tuesday morning" and wrote the new draft with it,
     * as Navilife's server leaves it. Invented data only.
     */
    private fun seedRedrafted(store: ReplicaStore) {
        var k = 0
        val server = Replica("hh", "server", HlcClock("server", { now }), store, MekaSchema) { "seed${k++}" }
        server.commitLocal(EntityTypes.OBI_JOB, "job-boiler", mapOf(
            ObiJobFields.ASK to "Find someone to service the boiler".fv(), ObiJobFields.ASKED_AT to (now - 3_600_000L).fv(),
            ObiJobFields.STATE to ObiJobState.NEEDS_YOU.code.fv(),
            ObiJobFields.STEPS to ObiJobRules.encodeSteps(listOf(
                ObiStep(ObiStepKind.SEARCH, "Find boiler engineers near home", "Gas Safe boiler service", true),
                ObiStep(ObiStepKind.WORK, "Compare what they charge", done = true),
                ObiStep(ObiStepKind.DRAFT, "Draft a booking request", done = true),
                ObiStep(ObiStepKind.DRAFT, ObiJobRules.REDRAFT_TITLE, done = true),
            )).fv(),
            ObiJobFields.FOUND to "Two Gas Safe engineers nearby offer a yearly service from £85; Oakfield Heating has slots next week.".fv(),
            ObiJobFields.NEED to "Send it to Oakfield Heating when you're ready, or tell me what to change".fv(),
            ObiJobFields.DRAFT to "Hello, I'd like to book a yearly boiler service next Tuesday morning. Could you let me know what time you could come? Thanks, Jordan".fv(),
            ObiJobFields.ANSWER to "Tuesday morning".fv(), ObiJobFields.ANSWERED_AT to (now - 900_000L).fv(),
            ObiJobFields.ANSWER_TAKEN to (now - 840_000L).fv(),
            ObiJobFields.HEARD to ObiJobRules.encodeHeard(listOf(ObiHeard("Which morning next week suits you for the engineer?", "Tuesday morning"))).fv(),
            ObiJobFields.DID_AT to (now - 600_000L).fv(),
        ))
        // Week 6's walk-through (A13): the fence errand is still at work, as it was when he answered, so the count
        // doesn't drop from 2 to 1 with no word.
        server.commitLocal(EntityTypes.OBI_JOB, "job-fence", mapOf(
            ObiJobFields.ASK to "Get three quotes for the fence".fv(), ObiJobFields.ASKED_AT to (now - 1_800_000L).fv(),
            ObiJobFields.STATE to ObiJobState.WORKING.code.fv(),
            ObiJobFields.STEPS to ObiJobRules.encodeSteps(listOf(
                ObiStep(ObiStepKind.SEARCH, "Find fencing firms near home", "fence installers", true),
                ObiStep(ObiStepKind.WORK, "Note what each one charges"),
            )).fv(),
            ObiJobFields.DID_AT to (now - 300_000L).fv(),
        ))
    }

    /**
     * Try again: a booking call that wasn't booked, as the server leaves it (written here as Navilife's server would):
     * Rosa's Kitchen full at 19:00 on Saturday, with what they offered (walk-through 2026-12-13 A6: one clock). Invented data only.
     */
    private fun seedNotBooked(store: ReplicaStore) {
        var k = 0
        val server = Replica("hh", "server", HlcClock("server", { now }), store, MekaSchema) { "seed${k++}" }
        server.commitLocal(EntityTypes.BOOKING_CALL, "call-rosa", mapOf(
            BookingCallFields.BUSINESS to "Rosa's Kitchen".fv(), BookingCallFields.NUMBER to "+441234567890".fv(),
            BookingCallFields.WHAT to "Table for 4".fv(), BookingCallFields.DAY to CivilDate.toEpochDay(2026, 10, 24).fv(),
            BookingCallFields.FROM to (19L * 60).fv(), BookingCallFields.TO to (20L * 60).fv(), BookingCallFields.PEOPLE to 4L.fv(),
            BookingCallFields.STATE to BookingCallState.NOT_BOOKED.code.fv(), BookingCallFields.ASKED_AT to (now - 7_200_000L).fv(),
            BookingCallFields.APPROVED_AT to (now - 7_000_000L).fv(), BookingCallFields.CALLED_AT to (now - 3_700_000L).fv(),
            BookingCallFields.ENDED_AT to (now - 3_600_000L).fv(), BookingCallFields.SECONDS to 95L.fv(),
            BookingCallFields.RESULT to "Not booked · they're full at 19:00 on Saturday · they offered 21:00".fv(),
            // Recordings with both voices, slice 2: the server kept the call's recording.
            BookingCallFields.AUDIO to true.fv(),
        ))
    }

    /** The number looked up: a draft card with no number of its own and the number Obi found for it (the server's fields). */
    private fun seedFound(store: ReplicaStore) {
        var k = 0
        val server = Replica("hh", "server", HlcClock("server", { now }), store, MekaSchema) { "seed${k++}" }
        server.commitLocal(EntityTypes.BOOKING_CALL, "call-oak", mapOf(
            BookingCallFields.BUSINESS to "Oakfield Barbers".fv(), BookingCallFields.WHAT to "Two haircuts".fv(),
            BookingCallFields.DAY to (CivilDate.toEpochDay(2026, 10, 24) + 1).fv(), BookingCallFields.PEOPLE to 2L.fv(),
            BookingCallFields.FROM to (10L * 60).fv(), BookingCallFields.TO to (12L * 60).fv(),
            BookingCallFields.STATE to BookingCallState.DRAFT.code.fv(), BookingCallFields.ASKED_AT to (now - 120_000L).fv(),
            BookingCallFields.LOOKUP to BookingNumberRules.FOUND.fv(), BookingCallFields.LOOKED_UP_FOR to "Oakfield Barbers".fv(),
            BookingCallFields.FOUND_NUMBER to "+441632960111".fv(), BookingCallFields.FOUND_FROM to "oakfieldbarbers.example".fv(),
        ))
    }

    private fun pane(name: String, fill: Fill, theme: ThemeChoice = ThemeChoice.DARK, shot: Boolean = true): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        val store = InMemoryReplicaStore()
        if (fill == Fill.ERRANDS) seedErrands(store)
        if (fill == Fill.CALL) seedNotBooked(store)
        if (fill == Fill.FOUND) seedFound(store)
        if (fill == Fill.REDRAFTED) seedRedrafted(store)
        val core = core(store)
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            fill(core, fill)
            core.tick()
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    WorkingOnPane(core, onClose = {}, onOpen = { opened = it })
                }
            }
        }
        val v = runBlocking { core.workingOnView() }
        until { onScreen(WorkingOnRules.TITLE) && (v.listed.isEmpty() || onScreen(WorkingOnRules.SWITCHES.uppercase())) }
        compose.waitForIdle()
        // Walk-through 2026-11-08 A20: a by-hand walk whose opening is another test's shot takes none of its own.
        if (shot) compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("working-on", name))
        val lines = listOf(v.summary, ObiJobRules.EMPTY_LINE, ObiJobRules.EMPTY_HOW, ObiJobRules.DRAFT_FOOT) +
            v.cards.flatMap { listOfNotNull(it.did, it.need) } + v.jobs.flatMap { listOfNotNull(it.title, it.status, it.did, it.need) } +
            v.listed.map { it.line } + v.calls.flatMap { listOfNotNull(it.status, it.resultOnCard, it.lengthOnCard, it.triedAgainLine) } +
            (if (v.calls.any { it.canPlay }) listOf(os.meka.core.domain.CallRecordingRules.BOOKING_FOOT) else emptyList())
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertNoBrokenWords(compose, name)
        // Walk-through 2026-12-01 A21: every pill, row, link and glyph on screen takes a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        ScreenShots.assertDatesWhole(compose, name)
        ScreenShots.assertClocksWhole(compose, name)
        ScreenShots.assertNumbersWhole(compose, name)
        ScreenShots.assertShows(compose, name, WorkingOnRules.TITLE)
        ScreenShots.assertNoLoneWords(compose, name, lines)
        ScreenShots.assertNoDotStartingALine(compose, name, lines)
        ScreenShots.assertNoDotEndingALine(compose, name, lines)
        assertTouchTargets(name)
        assertStandingErrandsCard(name, v)
        assertOneGold(name, v)
        assertQuietEdged(name, theme)
        assertNothingAskedOnlyWhenNothingIs(name, v)
        // Found and fixing, week 8, A15: the help waits behind the title's ⓘ, never open on the page.
        listOf("keeps an eye on the standing ones", "never sends", "Nothing rings until").forEach {
            if (onScreen(it)) fail("$name: the page's help (\"$it\") is open on the page")
        }
        // Walk-through 2026-11-08 A28: the chaser card wrapped ~140 px early; its did and need lines now sit on one line each.
        // Week 9 (A4): a need naming a long waiting-for (Lists' Taylor sign-off) may wrap at a word; a short one never.
        v.cards.firstOrNull { it.errand == StandingErrand.FOLLOW_UPS }?.let { c ->
            val oneLine = listOfNotNull(c.did, c.need?.takeIf { it.length <= ONE_LINE_NEED })
            ScreenShots.assertEachOneLine(compose, name, oneLine.map { LoneWordGlue.kept(it) })
        }
        // Week 7's walk-through (A12, g7 4): never chase as owed to him what the shared shots say he promised (the drill).
        v.cards.firstOrNull { it.errand == StandingErrand.FOLLOW_UPS }?.need?.let { need ->
            val chased = need.substringAfter(": ").substringBefore(" · ")
            if (ShotLife.isPromised(chased)) fail("$name: \"$chased\" is chased here but promised on Lists")
        }
        // Walk-through 2026-11-08 A29: nothing said twice on the pane (the promise, the answer, a renewal, a call's name).
        // Week 5 (A15): nor that Navilife never sends, in any words.
        listOf("never sends, books or buys", "never send", "Obi has your answer").forEach { said ->
            val n = timesOnScreen(said)
            if (n > 1) fail("$name: \"$said\" is said $n times")
        }
        v.cards.forEach { c ->
            val need = c.need ?: return@forEach
            val named = need.substringBefore(" · ")
            if (named.length > 12 && c.did.contains(named)) fail("$name: \"$named\" is under both What I did and What I need from you")
        }
        ScreenShots.assertReadable(compose, name, emptyList(), mustShow = false)
        val cards = compose.onAllNodes(hasTestTag("working-on-card"), useUnmergedTree = true).fetchSemanticsNodes().size
        when (fill) {
            Fill.EMPTY -> {
                if (v.summary != WorkingOnRules.emptyLine(v.switches.count { it.on })) fail("$name: the summary reads \"${v.summary}\"")
                if (cards != 0) fail("$name: $cards cards with nothing to watch")
                // Walk-through 2026-11-15 A8: never "Nothing to keep an eye on yet" over errands that are on.
                if (onScreen("Nothing to keep an eye on yet")) fail("$name: the head says nothing is watched over errands that are on")
                if (!onScreen("standing errands on")) fail("$name: the head doesn't say its errands are on")
            }
            Fill.ONE -> {
                if (cards != 1) fail("$name: $cards cards, not 1")
                if (!onScreen("Chase Casey: ${ShotLife.CHASED.title}")) fail("$name: the chase isn't said")
            }
            Fill.ERRANDS -> {
                val jobs = compose.onAllNodes(hasTestTag("errand-card"), useUnmergedTree = true).fetchSemanticsNodes().size
                if (jobs != 2) fail("$name: $jobs errand cards, not 2")
                if (v.summary != "On 2 errands for you · 1 needs you") fail("$name: the summary reads \"${v.summary}\"")
                if (!onScreen("Which morning next week suits you")) fail("$name: the question isn't shown")
                if (!onScreen(ObiJobRules.DRAFT_LABEL.uppercase())) fail("$name: no draft box")
                if (!onScreen("Working · step 2 of 2")) fail("$name: the fence's status isn't shown")
                assertActionsStart(name, "errand-card", "errand-answer")
            }
            Fill.REDRAFTED -> {
                val jobs = compose.onAllNodes(hasTestTag("errand-card"), useUnmergedTree = true).fetchSemanticsNodes().size
                // Week 6's walk-through (A13): the fence errand is still at work beside the redrafted boiler.
                if (jobs != 2) fail("$name: $jobs errand cards, not 2")
                if (v.summary != "On 2 errands for you · 1 needs you") fail("$name: the summary reads \"${v.summary}\"")
                if (compose.onAllNodes(hasTestTag("errand-draft"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) fail("$name: no new draft")
            }
            Fill.CALL -> {
                val r = v.calls.singleOrNull() ?: fail("$name: ${v.calls.size} call cards, not 1")
                if (!r.canTryAgain) fail("$name: a not-booked call can't be tried again")
                if (!r.canPlay) fail("$name: the kept recording isn't offered")
                if (compose.onAllNodes(hasTestTag("call-recording"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) fail("$name: no Listen to the call")
                if (!onScreen(os.meka.core.domain.CallRecordingRules.BOOKING_LABEL.uppercase())) fail("$name: the recording's label isn't shown")
                if (compose.onAllNodes(hasTestTag("call-try-again"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) fail("$name: no Try again")
                if (!onScreen("they offered 21:00")) fail("$name: the result isn't shown")
                // Week 3's walk-through (A22): no "Nothing to keep an eye on yet" over the finished call's card.
                // Week 5's walk-through (A13): never "nothing needs you" over a not-booked call he can try again.
                if (v.summary != "1 call finished · not booked · try again if you like") fail("$name: the summary reads \"${v.summary}\"")
                if (onScreen("nothing needs you")) fail("$name: \"nothing needs you\" over a not-booked call's Try again")
                if (onScreen("Nothing to keep an eye on yet")) fail("$name: the empty line shows over a call card")
            }
            Fill.FOUND -> {
                val r = v.calls.singleOrNull() ?: fail("$name: ${v.calls.size} call cards, not 1")
                if (!r.canUseFound || r.canCall) fail("$name: the found number isn't offered, or Call now is open before his tap")
                if (compose.onAllNodes(hasTestTag("call-use-found"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) fail("$name: no Use this number")
                if (!onScreen("Obi found 01632 960111")) fail("$name: the found number isn't shown")
                // Walk-through A28 (2026-11-15): "Obi found … · on" ended a line; "on <site>" now reads with the number.
                ScreenShots.assertNoDotEndingALine(compose, name, listOf(r.numberLine))
                ScreenShots.assertNoDotStartingALine(compose, name, listOf(r.numberLine))
                // Week 3's walk-through (A5): the head agrees with the card that says it needs his tap.
                if (!r.needsYou || r.status != BookingCallRules.NEEDS_TAP) fail("$name: the card doesn't wait on him: $r")
                if ("nothing needs you" in v.summary || onScreen("nothing needs you")) fail("$name: \"nothing needs you\" over a card needing his tap: ${v.summary}")
                assertCallTiles(name)
            }
            Fill.MANY -> {
                if (cards != 3) fail("$name: $cards cards, not 3")
                // A22: Sam's birthday is ShotLife's 3 Nov, 13 days out, so it is watched but doesn't need him yet.
                if (v.summary != "Keeping an eye on 3 things · 2 need you") fail("$name: the summary reads \"${v.summary}\"")
                if (!onScreen(WorkingOnRules.NEED.uppercase())) fail("$name: no WHAT I NEED FROM YOU")
                // Week 9's walk-through (A4, g12 1, 2): the same renewals and the same chase as Lists' shots.
                val renewals = v.cards.firstOrNull { it.errand == StandingErrand.RENEWALS } ?: fail("$name: no Renewals watcher")
                if (!renewals.did.startsWith("Watching ${ShotLife.RENEWAL_TITLES.size} renewals")) fail("$name: the watcher reads \"${renewals.did}\"")
                if (renewals.need?.startsWith(ShotLife.RENEWAL_TITLES.first()) != true) fail("$name: the watcher's need is \"${renewals.need}\", not Lists' first renewal")
                val dueToday = ShotLife.OWED.single { !it.promised && it.inDays == 0 }
                val chase = v.cards.firstOrNull { it.errand == StandingErrand.FOLLOW_UPS }?.need
                if (chase?.startsWith("Chase ${dueToday.who}: ") != true) fail("$name: the chaser says \"$chase\", not Lists' ${dueToday.who} due today")
                if (onScreen("Home insurance")) fail("$name: Home insurance is watched, which Lists doesn't list")
                assertActionsStart(name, "working-on-card", "working-on-open")
                // Walk-through 2026-11-22, A22: the empty errands line and each need are laid at their dots, so where they
                // wrap no line ends or starts on "·" ("Home insurance renews Thu 5 Nov / keep it, or look around first?").
                if (compose.onAllNodes(hasTestTag("working-on-need"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
                    fail("$name: the needs aren't laid at their dots")
                assertEmptyInCard(name)
                // A22: what each standing card did is laid at its dots too ("… Sun 25 Oct / in 4 days", never "in / 4 days").
                if (compose.onAllNodes(hasTestTag("working-on-did"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
                    fail("$name: what each card did isn't laid at its dots")
                val lines = v.cards.mapNotNull { it.need } + v.cards.map { it.did }
                ScreenShots.assertNoDotEndingALine(compose, name, lines)
                ScreenShots.assertNoDotStartingALine(compose, name, lines)
            }
        }
        return core
    }

    /**
     * Walk-through 2026-12-20 A11 (g12 6: "Nothing asked yet / Try…" loose under the ask pill): with no errand asked, both
     * lines are drawn inside one raised card (the tagged node is the card's padded inside), not as bare captions on the page.
     */
    private fun assertEmptyInCard(name: String) {
        if (!ObiJobRules.EMPTY_IN_CARD) fail("$name: the empty errands lines aren't kept in a card")
        val card = compose.onAllNodes(hasTestTag(os.meka.android.ask.ERRAND_EMPTY_TAG), useUnmergedTree = true).fetchSemanticsNodes()
            .singleOrNull()?.boundsInRoot ?: fail("$name: no empty errands card")
        for (words in listOf(ObiJobRules.EMPTY_LINE, ObiJobRules.EMPTY_HOW)) {
            val node = compose.onAllNodes(hasText(os.meka.core.domain.LoneWordGlue.kept(words)), useUnmergedTree = true)
                .fetchSemanticsNodes().singleOrNull() ?: fail("$name: \"$words\" isn't on screen once")
            val b = node.boundsInRoot
            if (b.left < card.left - 1f || b.right > card.right + 1f || b.top < card.top - 1f || b.bottom > card.bottom + 1f)
                fail("$name: \"$words\" $b isn't inside the empty errands card $card")
        }
    }

    /**
     * Walk-through 2026-12-27 A3 (g14 1): "Nothing asked yet" shows only when no errand and no call card is on the page,
     * never over a call Obi holds or has finished.
     */
    private fun assertNothingAskedOnlyWhenNothingIs(name: String, v: WorkingOnView) {
        val shown = compose.onAllNodes(hasTestTag(os.meka.android.ask.ERRAND_EMPTY_TAG), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        if (v.calls.isNotEmpty() && v.showsNothingAsked) fail("$name: the core says nothing was asked beside ${v.calls.size} call cards")
        if (shown && !v.showsNothingAsked) fail("$name: \"${ObiJobRules.EMPTY_LINE}\" shows beside ${v.jobs.size} errands and ${v.calls.size} calls")
        if (!shown && v.showsNothingAsked) fail("$name: nothing asked, but no empty errands card")
    }

    /**
     * Found and fixing, week 8, A15 (g7b 1): one gold button on the page, the one the core says leads; the head, the
     * needs, Close and every other button are in the page's ink.
     */
    private fun assertOneGold(name: String, v: WorkingOnView) {
        val gold = compose.onAllNodes(SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, true), useUnmergedTree = true).fetchSemanticsNodes()
        if (gold.size != 1) fail("$name: ${gold.size} gold things, not 1")
        val said = gold.single().config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
        val act = WorkingOnGold.lead(v).substringAfter("|")
        if (said == null) {
            if (WorkingOnGold.lead(v) != WorkingOnGold.ASK) fail("$name: the ask row is gold, not \"$act\"")
        } else if (!said.startsWith(act)) fail("$name: \"$said\" is gold, not \"$act\"")
        // Close, the head and each standing errand's switch are marked too, so an unmarked page can't pass.
        val marked = compose.onAllNodes(SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, false), useUnmergedTree = true).fetchSemanticsNodes().size
        if (marked < 2 + v.listed.size + v.cards.size) fail("$name: only $marked things checked for gold")
    }

    /**
     * Week 9 A15 (g12 9: the light "Ask Obi for an errand" chip at ~1.05:1): in Light every button that isn't gold, the
     * ask chip included, is drawn with the 1 dp track edge; in Dark none is, and the gold one never is.
     */
    private fun assertQuietEdged(name: String, theme: ThemeChoice) {
        val pills = compose.onAllNodes(SemanticsMatcher.keyIsDefined(os.meka.android.ask.PillEdgedKey), useUnmergedTree = true).fetchSemanticsNodes()
        if (pills.isEmpty()) fail("$name: no Working on button checked for its edge")
        for (p in pills) {
            val gold = p.config.getOrNull(os.meka.android.ask.LitGoldKey) == true
            val edged = p.config[os.meka.android.ask.PillEdgedKey]
            val want = !gold && theme == ThemeChoice.LIGHT
            if (edged != want) fail("$name: a ${if (gold) "gold" else "quiet"} button is ${if (edged) "" else "not "}edged in $theme")
        }
        val ask = compose.onAllNodes(hasTestTag("errand-ask"), useUnmergedTree = true).fetchSemanticsNodes().single()
        if (ask.config.getOrNull(os.meka.android.ask.PillEdgedKey) == null) fail("$name: the ask chip isn't checked for its edge")
    }

    /** The ⓘ by hand: the page's help unfolds under the title, says the promise once, and folds away again. */
    private fun openHelpByHand() {
        val name = "working-on-help"
        fun tapInfo() {
            compose.onNode(hasContentDescription(os.meka.core.domain.LifePageRules.INFO_LABEL) and hasClickAction())
                .performSemanticsAction(SemanticsActions.OnClick)
        }
        tapInfo()
        until { onScreen("never sends, books or buys") }
        if (timesOnScreen("never sends, books or buys") != 1) fail("$name: the help doesn't say the promise once")
        if (!onScreen("Nothing rings until you tap Call now")) fail("$name: the help leaves the calls out")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("working-on", "cover-dark-help"))
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertNoLoneWords(compose, name, listOf(WorkingOnRules.HELP))
        tapInfo()
        until { !onScreen("never sends, books or buys") }
        if (onScreen("never sends, books or buys")) fail("$name: the help doesn't fold away")
    }

    /**
     * Walk-through 2026-12-01 A18 (g5c 7): the standing errands are rows in one card, not a title, a sentence and a pill
     * each bare on the page: one card, a row per errand, and every Turn off / Turn on inside it.
     */
    private fun assertStandingErrandsCard(name: String, v: WorkingOnView) {
        // Found and fixing, week 9, A4 (g12 4): an errand with a card is named once, its Turn off on its card, never
        // again as a row in Standing errands; the card lists only the rest.
        for (c in v.cards) {
            if (timesOnScreen(c.title) != 1) fail("$name: \"${c.title}\" is named ${timesOnScreen(c.title)} times")
            if (compose.onAllNodes(hasContentDescription("${WorkingOnRules.TURN_OFF}: ${c.title}") and hasClickAction() and
                    hasAnyAncestor(hasTestTag("working-on-card")), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
                fail("$name: ${c.title}'s card has no Turn off")
        }
        val cardsOf = compose.onAllNodes(hasTestTag(STANDING_ERRANDS_TAG), useUnmergedTree = true).fetchSemanticsNodes().size
        if (v.listed.isEmpty()) {
            if (cardsOf != 0) fail("$name: a standing errands card with every errand on a card above")
            return
        }
        if (cardsOf != 1) fail("$name: the standing errands aren't one card")
        val rows = compose.onAllNodes(hasTestTag(STANDING_ERRAND_ROW_TAG) and hasAnyAncestor(hasTestTag(STANDING_ERRANDS_TAG)), useUnmergedTree = true)
            .fetchSemanticsNodes().size
        if (rows != v.listed.size) fail("$name: $rows standing errand rows in the card, not ${v.listed.size}")
        for (s in v.listed) {
            if (compose.onAllNodes(hasContentDescription("${s.action}: ${s.errand.title}") and hasClickAction() and
                    hasAnyAncestor(hasTestTag(STANDING_ERRANDS_TAG)), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
                fail("$name: ${s.errand.title}'s ${s.action} isn't in the standing errands' card")
        }
    }

    /** Try again by hand: a new card for the same brief, waiting for Call now; the old one says it was tried again. */
    private fun tryAgainByHand(core: MekaCore) {
        val name = "working-on-try-again"
        val n = compose.onAllNodes(hasContentDescription("${BookingCallRules.TRY_AGAIN}: Rosa's Kitchen") and hasClickAction())
        if (n.fetchSemanticsNodes().isEmpty()) fail("$name: no Try again")
        n[0].performSemanticsAction(SemanticsActions.OnClick)
        fun calls() = runBlocking { core.workingOnView() }.calls
        until { calls().size == 2 && onScreen(BookingCallRules.TRIED_AGAIN) }
        val rows = calls()
        if (rows.size != 2) fail("$name: ${rows.size} call cards after Try again, not 2")
        val fresh = rows.first()
        if (!fresh.canCall || fresh.business != "Rosa's Kitchen" || fresh.peopleTile != "4") fail("$name: the new card isn't the same brief: $fresh")
        if (rows.last().canTryAgain || rows.last().triedAgainLine == null) fail("$name: the old card can still be tried again")
        // Walk-through 2026-11-15 A8: they were full at 7 and offered 21:00, so the new card asks for 21:00, not the full slot.
        if (fresh.windowTile != "21:00–22:00") fail("$name: the new card asks for ${fresh.windowTile}, not the 21:00 they offered")
        if (!onScreen(BookingCallRules.TRIED_AGAIN)) fail("$name: Try again didn't say so")
        assertOneGold(name, runBlocking { core.workingOnView() })
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("working-on", "cover-dark-tried-again"))
        ScreenShots.assertNoBrokenWords(compose, name)
    }

    /** Use this number by hand: the found number becomes the card's, Call now opens, nothing rings by itself. */
    private fun useFoundByHand(core: MekaCore) {
        val name = "working-on-use-found"
        val n = compose.onAllNodes(hasContentDescription("${BookingNumberRules.USE}: Oakfield Barbers") and hasClickAction())
        if (n.fetchSemanticsNodes().isEmpty()) fail("$name: no Use this number")
        n[0].performSemanticsAction(SemanticsActions.OnClick)
        fun calls() = runBlocking { core.workingOnView() }.calls
        until { calls().singleOrNull()?.canCall == true && onScreen(BookingNumberRules.USED) }
        val r = calls().single()
        if (!r.canCall || r.canUseFound) fail("$name: Call now isn't open after Use this number: $r")
        if (r.numberLine != "01632 960111 · Obi found it") fail("$name: the number line reads \"${r.numberLine}\"")
        if (r.status != BookingCallRules.NEEDS_TAP) fail("$name: the card moved on by itself: ${r.status}")
        assertOneGold(name, runBlocking { core.workingOnView() })
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("working-on", "cover-dark-used-found"))
        ScreenShots.assertNoBrokenWords(compose, name)
    }

    /** Works by hand: Open Waiting for opens Lists; Turn off takes the chaser's card away, Turn on brings it back. */
    private fun byHand(core: MekaCore) {
        val name = "working-on-by-hand"
        fun tap(description: String) {
            val n = compose.onAllNodes(hasContentDescription(description) and hasClickAction())
            if (n.fetchSemanticsNodes().isEmpty()) fail("$name: no \"$description\"")
            n[0].performSemanticsAction(SemanticsActions.OnClick)
        }
        val chaser = StandingErrand.FOLLOW_UPS
        tap("${chaser.openLabel}: ${chaser.title}")
        until { opened != null }
        if (opened != HelpPlace.LISTS) fail("$name: ${chaser.openLabel} opened $opened, not Lists")
        fun cardShown() = runBlocking { core.workingOnView() }.cards.any { it.errand == chaser } &&
            compose.onAllNodes(hasTestTag("working-on-card"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        tap("Turn off: ${chaser.title}")
        until { !cardShown() }
        if (cardShown()) fail("$name: Turn off left the chaser's card")
        tap("Turn on: ${chaser.title}")
        until { cardShown() }
        if (!cardShown()) fail("$name: Turn on didn't bring the card back")
    }

    /**
     * Part 3 slice 4 by hand: Ask Obi for an errand opens the sheet, typing and Ask Obi adds the errand's card ("Obi is
     * on it"); Copy puts the draft on the clipboard ("Copied"); Stop on the new one says it is stopped.
     */
    private fun errandsByHand(core: MekaCore) {
        val name = "working-on-errands-by-hand"
        fun tapTag(tag: String) {
            val n = compose.onAllNodes(hasTestTag(tag) and hasClickAction(), useUnmergedTree = true)
            if (n.fetchSemanticsNodes().isEmpty()) fail("$name: no \"$tag\"")
            n[0].performSemanticsAction(SemanticsActions.OnClick)
        }
        fun tap(description: String) {
            val n = compose.onAllNodes(hasContentDescription(description) and hasClickAction())
            if (n.fetchSemanticsNodes().isEmpty()) fail("$name: no \"$description\"")
            n[0].performSemanticsAction(SemanticsActions.OnClick)
        }
        tapTag("errand-ask")
        until { onScreen(ObiJobRules.SHEET_TITLE) }
        if (!onScreen(ObiJobRules.SHEET_TITLE)) fail("$name: the ask sheet didn't open")
        compose.onNodeWithTag("errand-field", useUnmergedTree = true).performTextInput("plan half term")
        turns(500)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("working-on", "cover-dark-ask-sheet"))
        tapTag("errand-go")
        until { runBlocking { core.workingOnView() }.jobs.any { it.title == "Plan half term" } && onScreen("Obi is on it") }
        if (runBlocking { core.workingOnView() }.jobs.none { it.title == "Plan half term" }) fail("$name: Ask Obi didn't add the errand")
        until { compose.onAllNodes(hasTestTag("errand-card"), useUnmergedTree = true).fetchSemanticsNodes().size == 3 }
        tap("${ObiJobRules.COPY} the draft: Find someone to service the boiler")
        until { onScreen("Copied") }
        if (!onScreen("Copied")) fail("$name: Copy didn't say so")
        tap("${ObiJobRules.STOP}: Plan half term")
        until { runBlocking { core.workingOnView() }.jobs.first { it.title == "Plan half term" }.status == "Stopped" }
        if (runBlocking { core.workingOnView() }.jobs.first { it.title == "Plan half term" }.status != "Stopped") fail("$name: Stop didn't stop it")
        until { onScreen("Stopped") }
        if (!onScreen(ObiJobRules.STOPPED_LINE.substringBefore(" ·"))) fail("$name: no stopped line")
        // Part 3 slice 5: Answer opens a sheet with Obi's question; Tell Obi records it and the card says Obi has it.
        tap("${ObiJobRules.ANSWER}: Find someone to service the boiler")
        until { onScreen(ObiJobRules.ANSWER_TITLE) }
        if (!onScreen("Which morning next week suits you")) fail("$name: the answer sheet doesn't show Obi's question")
        compose.onNodeWithTag("answer-field", useUnmergedTree = true).performTextInput("tuesday morning")
        turns(500)
        tapTag("answer-go")
        fun boiler() = runBlocking { core.workingOnView() }.jobs.first { it.title == "Find someone to service the boiler" }
        until { boiler().status == ObiJobRules.ANSWER_STATUS && onScreen("Obi has your answer") }
        if (boiler().youSaid != "Tuesday morning") fail("$name: the answer wasn't kept")
        if (boiler().canAnswer) fail("$name: it can be answered twice")
        until { compose.onAllNodes(hasTestTag("errand-you-said"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        if (compose.onAllNodes(hasTestTag("errand-you-said"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) fail("$name: no YOU SAID")
        // Week 3's walk-through (A24): the old draft ("next week") isn't offered to copy while Obi puts the answer in.
        if (!onScreen(ObiJobRules.REDRAFTING)) fail("$name: the draft doesn't say Obi is putting the answer in")
        // Week 5's walk-through (A10): the old draft's words aren't shown under his answer, as if it were ignored.
        if (onScreen("ideally a morning")) fail("$name: the old draft is still shown under his answer")
        if (compose.onAllNodes(hasContentDescription("${ObiJobRules.COPY} the draft: Find someone to service the boiler") and hasClickAction())
                .fetchSemanticsNodes().isNotEmpty()) fail("$name: the old draft can still be copied")
        // Week 6's walk-through (A17): the card's status is the one line saying Obi has the answer: no "Thanks · Obi
        // will carry on" under the ask row, and the draft's foot doesn't say "with your answer" again.
        turns(500)
        if (compose.onAllNodes(hasTestTag("errand-said"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
            fail("$name: a line under the ask row says again that Obi has the answer")
        if (onScreen("carry on in a minute")) fail("$name: \"carry on in a minute\" is still said")
        val has = timesOnScreen("your answer")
        if (has != 1) fail("$name: \"your answer\" is said $has times")
        // Week 9's walk-through (A4, g12 3): the stopped half-term errand keeps its card, so the head counts it.
        val head = runBlocking { core.workingOnView() }.summary
        if (head != "On 2 errands for you · 1 stopped · nothing needs you") fail("$name: the head reads \"$head\" over three cards")
        if (!onScreen(head)) fail("$name: the head isn't shown")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("working-on", "cover-dark-answered"))
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun coverErrands() { pane("cover-dark-errands", Fill.ERRANDS) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverErrandsLight() { pane("cover-light-errands", Fill.ERRANDS, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun innerErrands() { pane("inner-dark-errands", Fill.ERRANDS) }
    /**
     * Week 10 A8 (g14 3): the answer sheet is shot over the errands page as its siblings show it, the head reading
     * "On 2 errands for you · 1 needs you", not over the by-hand run's stopped half-term errand ("· 1 stopped ·").
     */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun answerSheet() {
        val name = "cover-dark-answer-sheet"
        val core = pane(name, Fill.ERRANDS, shot = false)
        val head = runBlocking { core.workingOnView() }.summary
        if (head != "On 2 errands for you · 1 needs you") fail("$name: the head reads \"$head\" under the sheet, not as cover-dark-errands")
        val answer = compose.onAllNodes(hasContentDescription("${ObiJobRules.ANSWER}: Find someone to service the boiler") and hasClickAction())
        if (answer.fetchSemanticsNodes().isEmpty()) fail("$name: no Answer")
        answer[0].performSemanticsAction(SemanticsActions.OnClick)
        until { onScreen(ObiJobRules.ANSWER_TITLE) }
        if (!onScreen("Which morning next week suits you")) fail("$name: the answer sheet doesn't show Obi's question")
        compose.onNodeWithTag("answer-field", useUnmergedTree = true).performTextInput("tuesday morning")
        turns(500)
        if (runBlocking { core.workingOnView() }.summary != head) fail("$name: opening the sheet changed the head")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("working-on", name))
    }
    @Test @Config(qualifiers = ScreenShots.COVER) fun errandsByHand() { errandsByHand(pane("cover-dark-errands-by-hand", Fill.ERRANDS, shot = false)) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverRedrafted() {
        pane("cover-dark-redrafted", Fill.REDRAFTED)
        val name = "working-on-redrafted"
        // Week 5's walk-through (A10): the new draft carries his answer, with Copy back, and no "new draft coming" line.
        if (!onScreen("next Tuesday morning")) fail("$name: the new draft doesn't carry his answer")
        if (onScreen(ObiJobRules.REDRAFTING)) fail("$name: it still says a new draft is coming")
        if (compose.onAllNodes(hasContentDescription("${ObiJobRules.COPY} the draft: Find someone to service the boiler") and hasClickAction())
                .fetchSemanticsNodes().isEmpty()) fail("$name: the new draft can't be copied")
        // Week 6's walk-through (A13): the fence errand is still there, and Copy (what Obi asks for) leads, gold, before Answer.
        if (!onScreen("Get three quotes for the fence")) fail("$name: the fence errand went with no word")
        if (!onScreen("On 2 errands")) fail("$name: the errand count changed from the answered state")
        val copy = compose.onAllNodes(hasTestTag("errand-copy"), useUnmergedTree = true).fetchSemanticsNodes()
        val answer = compose.onAllNodes(hasTestTag("errand-answer"), useUnmergedTree = true).fetchSemanticsNodes()
        if (copy.size != 1 || answer.size != 1) fail("$name: Copy ${copy.size}, Answer ${answer.size}")
        if (copy[0].boundsInRoot.left >= answer[0].boundsInRoot.left) fail("$name: Copy doesn't lead the card's buttons")
    }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverNotBooked() { pane("cover-dark-not-booked", Fill.CALL) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverNotBookedLight() { pane("cover-light-not-booked", Fill.CALL, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun innerNotBooked() { pane("inner-dark-not-booked", Fill.CALL) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun tryAgainByHand() { tryAgainByHand(pane("cover-dark-try-again", Fill.CALL, shot = false)) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverFound() { pane("cover-dark-found", Fill.FOUND) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverFoundLight() { pane("cover-light-found", Fill.FOUND, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun useFoundByHand() { useFoundByHand(pane("cover-dark-use-found", Fill.FOUND, shot = false)) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverEmpty() { pane("cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun helpByHand() { pane("cover-dark-help-by-hand", Fill.ERRANDS, shot = false); openHelpByHand() }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverOne() { pane("cover-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverMany() { pane("cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverManyLight() { pane("cover-light-many", Fill.MANY, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun innerMany() { pane("inner-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun byHand() { byHand(pane("cover-dark-by-hand", Fill.ONE, shot = false)) }
}
