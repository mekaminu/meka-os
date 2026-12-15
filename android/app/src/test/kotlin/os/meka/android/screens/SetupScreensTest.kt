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
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import os.meka.android.ask.LitGoldKey
import os.meka.android.ask.SetupList
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.core.domain.AiStatusView
import os.meka.core.domain.CommuteSetting
import os.meka.core.domain.DotBreak
import os.meka.core.domain.HealthAccount
import os.meka.core.domain.PeopleLists
import os.meka.core.domain.RequestWatch
import os.meka.core.domain.ServerHealth
import os.meka.core.domain.SetupDevice
import os.meka.core.domain.SetupFacts
import os.meka.core.domain.SetupGold
import os.meka.core.domain.SetupRecovery
import os.meka.core.domain.SetupRules
import os.meka.core.domain.SetupScreenSaver
import os.meka.core.domain.SetupState
import os.meka.core.domain.SetupStep
import os.meka.core.domain.SetupView
import os.meka.core.domain.SignIn
import os.meka.core.domain.SignInState
import kotlin.test.fail

/**
 * The quality gate, slice 58 (build plan: "the rest of Ask's places' shots", Setup): Ask → More → Setup drawn from
 * invented checks, nothing reachable (every server step "Couldn't check"), a fresh Fold (most steps to do, each with
 * its button) and all set (Google's voices speaking), each on the Fold's cover and inner screens, Dark (and the fresh
 * one in Light). Saved under `setup/` and read for nonsense, cut lines, broken words, split times and numbers, a step's
 * line leaving a word alone or starting a line with a dot, every button whole on one line under its step's words, drawn
 * as a slim 32 dp pill and answering a 48 dp touch. By hand: a step's button hands that step over to be done.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class SetupScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London

    private companion object { const val SETTLE_MS = 3_000L }

    private enum class Fill { EMPTY, ONE, MANY }

    private val ai = AiStatusView("On · £1.20 of £20 this month", lit = false, canAsk = true)

    private fun view(fill: Fill): SetupView = when (fill) {
        // Walk-through 2026-12-13 A8 (g10 5): empty is a fresh Fold not connected yet. The phone reads its own settings
        // (nothing allowed yet), and what only Navilife's server can say waits on connecting; it read "17 couldn't be
        // checked", an outage, from settings the app always reads.
        Fill.EMPTY -> SetupRules.view(
            SetupFacts(
                device = SetupDevice(
                    mac = false, notificationsAllowed = false, batteryExempt = false, notificationAccess = false, callRoleHeld = false,
                    people = PeopleLists(), watch = RequestWatch(),
                ),
                connected = false, server = null, accounts = null, ai = null,
                callAssistantOn = false, voiceMessageSeen = false, voiceChosen = null, nowMs = now,
            ),
            // The app always passes the commute (MEKA's guess until set), so the empty page has it too (walk-through A11).
            SetupRecovery(null), SetupScreenSaver(false), CommuteSetting(80, 80),
        )
        Fill.ONE -> SetupRules.view(
            SetupFacts(
                device = SetupDevice(
                    mac = false, notificationsAllowed = false, batteryExempt = false, notificationAccess = false, callRoleHeld = false,
                    people = PeopleLists(), watch = RequestWatch(),
                ),
                connected = true, server = ServerHealth(ServerHealth.PUSH_ON, calls = true, speech = true, atMs = now, macs = 0),
                accounts = emptyList(), ai = ai, callAssistantOn = false, voiceMessageSeen = false, voiceChosen = null, nowMs = now,
            ),
            SetupRecovery(null), SetupScreenSaver(false), CommuteSetting(80, 80),
        )
        Fill.MANY -> SetupRules.view(
            SetupFacts(
                device = SetupDevice(
                    mac = false, notificationsAllowed = true, batteryExempt = true, notificationAccess = true,
                    callRoleHeld = ShotLife.CALL_SCREENING_WHEN_FULL,
                    people = PeopleLists(family = setOf("Morgan", ShotLife.PARTNER, "Rose"), numbers = mapOf("Morgan" to setOf("+447700900123"), ShotLife.PARTNER to setOf("+447700900124"), "Rose" to setOf("+447700900125"))),
                    watch = RequestWatch(people = setOf("Morgan")),
                ),
                connected = true,
                server = ServerHealth(ServerHealth.PUSH_ON, calls = true, speech = true, atMs = now, macs = 1, speechGoogle = ServerHealth.GOOGLE_ON),
                accounts = listOf(
                    HealthAccount("google", "jordan@example.com", "Personal", "ok", now),
                    // Walk-through 2026-11-22 A8: the same work calendar as Health's full shot, its sign-in expired there.
                    HealthAccount("microsoft", "jordan.work@example.com", "Work", if (ShotLife.WORK_SIGN_IN_EXPIRED_WHEN_FULL) "needs_reconnect" else "ok", now - 2 * 86_400_000L),
                    HealthAccount("weather", "home", "Weather", "ok", now),
                    HealthAccount("travel", "Google Routes · drive times to football", "Travel times", "ok", now),
                ),
                signIns = listOf(SignIn("google", "jordan@example.com", SignInState.OK, null, canEdit = true)),
                ai = ai, callAssistantOn = ShotLife.CALL_ASSISTANT_ON_WHEN_FULL, voiceMessageSeen = true, voiceChosen = "Kore",
                homePlace = "Oakfield", workPlace = "Riverside", nowMs = now,
            ),
            SetupRecovery(null), SetupScreenSaver(true), CommuteSetting(80, 75, chosen = true),
        )
    }

    private fun turns(ms: Long = SETTLE_MS) {
        repeat((ms / 100).toInt()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
    }

    private fun onScreen(text: String): Boolean = ScreenShots.texts(compose).any { DotBreak.plain(it).contains(text) }

    /** Every button drawn answers a 48 dp touch (the steps' buttons were ~30 dp). */
    private fun assertTouchTargets(name: String) {
        val small = compose.onAllNodes(hasClickAction() and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)).fetchSemanticsNodes()
            .filter { it.size.height / compose.density.density < 47.5f }
            .map { n ->
                val label = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
                    ?: n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: "?"
                "\"$label\" ${(n.size.width / compose.density.density).toInt()}×${(n.size.height / compose.density.density).toInt()} dp"
            }
        if (small.isNotEmpty()) fail("$name: buttons under 48 dp to tap:\n" + small.joinToString("\n") { "- $it" })
    }

    /** The drawn pills stay slim (32 dp), the touch around them, never stretched into tall slabs. */
    private fun assertSlimPills(name: String) {
        compose.onAllNodes(hasTestTag("touch-pill")).fetchSemanticsNodes().forEach { n ->
            val h = n.size.height / compose.density.density
            if (h > 34f) fail("$name: a step's button is drawn $h dp high")
        }
    }

    /** Found and fixing, week 8, A15: the one gold thing is the next step's button ([SetupGold.lead]), or nothing. */
    private fun assertOneGold(name: String, v: SetupView) {
        fun marked(gold: Boolean) = compose.onAllNodes(SemanticsMatcher.expectValue(LitGoldKey, gold), useUnmergedTree = true).fetchSemanticsNodes()
        val lead = SetupGold.lead(v, mac = false)?.let { key -> v.steps.first { it.key == key } }
        val gold = marked(true).map { it.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: "?" }
        val expected = listOfNotNull(lead?.let { "${it.fixLabel} · ${it.title}" })
        if (gold != expected) fail("$name: $gold gold, expected $expected")
        // Close and every other button are checked and in ink.
        val others = 1 + v.steps.count(SetupRules::hasButton) - expected.size
        if (marked(false).size != others) fail("$name: ${marked(false).size} things checked in ink, expected $others")
    }

    /** Each button sits under its step's words, inside the pane (it sat beside them, squeezing the line). */
    private fun assertButtonsInView(name: String, steps: List<SetupStep>) {
        val pane = compose.onNodeWithTag("setup-pane").fetchSemanticsNode().boundsInRoot
        steps.filter(SetupRules::hasButton).forEach { s ->
            val nodes = compose.onAllNodes(hasContentDescription("${s.fixLabel} · ${s.title}") and hasClickAction()).fetchSemanticsNodes()
            if (nodes.isEmpty()) fail("$name: \"${s.title}\" has no ${s.fixLabel} button")
            val n = nodes[0]
            val right = n.positionInRoot.x + n.size.width
            if (n.positionInRoot.x < pane.left - 1f || right > pane.right + 1f) fail("$name: ${s.fixLabel} sits outside the pane")
        }
    }

    private fun pane(name: String, fill: Fill, theme: ThemeChoice = ThemeChoice.DARK, fixed: MutableList<SetupStep> = mutableListOf()): SetupView {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        val v = view(fill)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    SetupList(v, checking = false, onClose = {}) { fixed += it }
                }
            }
        }
        turns()
        compose.waitForIdle()
        // Shot first, so a failing screen is still in the `fold-screens` artifact to look at.
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("setup", name))
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertDatesWhole(compose, name)
        ScreenShots.assertClocksWhole(compose, name)
        ScreenShots.assertNumbersWhole(compose, name)
        ScreenShots.assertShows(compose, name, "Setup")
        // Walk-through 2026-12-01 A21: every pill, row, link and glyph on screen takes a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        if (!onScreen(v.summary)) fail("$name: the summary \"${v.summary}\" isn't on screen")
        // The first sections are in view without scrolling; the rest of the page is checked by its lines laid out.
        val lines = listOf(v.summary) + v.steps.map { it.line }
        ScreenShots.assertNoLoneWords(compose, name, lines)
        ScreenShots.assertNoDotStartingALine(compose, name, lines)
        ScreenShots.assertNoDotEndingALine(compose, name, lines)
        val labels = v.steps.filter(SetupRules::hasButton).mapNotNull { it.fixLabel }.toSet()
        ScreenShots.assertEachOneLine(compose, name, labels)
        assertButtonsInView(name, v.steps)
        assertSlimPills(name)
        assertOneGold(name, v)
        assertTouchTargets(name)
        ScreenShots.assertReadable(compose, name, emptyList(), mustShow = false)
        // Walk-through 2026-11-02 A11: the same rows in every state, and the Fold never says "On the Fold" of itself.
        val keys = view(Fill.MANY).steps.map { it.key }
        if (v.steps.map { it.key } != keys) fail("$name: rows ${v.steps.map { it.key }} differ from a set-up Fold's $keys")
        if (onScreen(SetupRules.ON_THE_FOLD)) fail("$name: says \"${SetupRules.ON_THE_FOLD}\" on the Fold")
        when (fill) {
            Fill.EMPTY -> {
                // Walk-through 2026-12-13 A8 (g10 5): not connected yet is never an outage: no "couldn't check" anywhere,
                // the head leads with what's left, and the server's steps wait on connecting.
                if (onScreen("Couldn't check") || v.summary.contains("couldn't")) fail("$name: reads as an outage (${v.summary})")
                if (!v.summary.startsWith("${v.toDo} steps left")) fail("$name: the head doesn't lead with what's left (${v.summary})")
                if (!onScreen(SetupRules.AFTER_CONNECTING)) fail("$name: doesn't say the server's steps wait on connecting")
                if (!onScreen("Connect this device to Navilife's server")) fail("$name: doesn't say to connect")
            }
            Fill.ONE -> {
                if (v.toDo < 8) fail("$name: a fresh Fold has only ${v.toDo} steps to do")
                if (labels.isEmpty()) fail("$name: no buttons")
            }
            Fill.MANY -> {
                // Walk-through 2026-11-22 A8: the one step left on a set-up Fold is the expired work sign-in Health
                // flags too (it read "Connected · Work" beside Health's "sign-in expired").
                val left = v.steps.filter { it.toDo }.map { it.key }
                val expected = if (ShotLife.WORK_SIGN_IN_EXPIRED_WHEN_FULL) listOf("calendar.outlook") else emptyList()
                if (left != expected) fail("$name: $left left on a set-up Fold, expected $expected")
                if (ShotLife.WORK_SIGN_IN_EXPIRED_WHEN_FULL) {
                    if (onScreen("Connected · Work")) fail("$name: says the work calendar is connected while its sign-in expired")
                    if (!onScreen("sign-in expired")) fail("$name: doesn't say the work sign-in expired")
                } else {
                    // Walk-through A32: a row that couldn't be checked makes the head "No steps left", never "All set".
                    val head = if (v.steps.any { it.state == SetupState.UNKNOWN }) "No steps left" else "All set"
                    if (!onScreen(head)) fail("$name: doesn't say \"$head\" (${v.summary})")
                }
                if (!onScreen("Google Chirp 3 HD")) fail("$name: the natural voice doesn't name Google's voices")
            }
        }
        return v
    }

    /** Works by hand: Pick a voice's Choose hands that step over; Battery's Keep Navilife awake its own. */
    private fun byHand() {
        val name = "setup-by-hand"
        val fixed = mutableListOf<SetupStep>()
        val v = pane("cover-dark-by-hand", Fill.ONE, fixed = fixed)
        fun tap(step: SetupStep) {
            val n = compose.onAllNodes(hasContentDescription("${step.fixLabel} · ${step.title}") and hasClickAction())
            if (n.fetchSemanticsNodes().isEmpty()) fail("$name: no ${step.fixLabel} for ${step.title}")
            n[0].performSemanticsAction(SemanticsActions.OnClick)
            turns(500)
        }
        val voice = v.steps.first { it.key == "voice.picked" }
        tap(voice)
        if (fixed.lastOrNull()?.key != voice.key) fail("$name: Choose handed over ${fixed.lastOrNull()?.key}")
        val battery = v.steps.first { it.key == "device.battery" }
        tap(battery)
        if (fixed.lastOrNull()?.key != battery.key) fail("$name: Keep Navilife awake handed over ${fixed.lastOrNull()?.key}")
        if (fixed.size != 2) fail("$name: ${fixed.size} hand-overs for two taps")
        // Walk-through 2026-11-15 A12 ("setup one = by-hand"): each button hands its step to the place that does it, so
        // the page itself never changes under the hand and its shot was One's byte for byte. The page is checked as
        // unchanged and the copy is dropped; One's shot shows it.
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("setup", "cover-dark-by-hand-after"))
        val before = java.io.File(ScreenShots.path("setup", "cover-dark-by-hand"))
        val after = java.io.File(ScreenShots.path("setup", "cover-dark-by-hand-after"))
        if (before.exists() && after.exists() && !before.readBytes().contentEquals(after.readBytes())) {
            fail("$name: the page changed under a hand-over; shoot that state instead of dropping it")
        }
        before.delete()
        after.delete()
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun coverEmpty() { pane("cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverOne() { pane("cover-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverOneLight() { pane("cover-light-one", Fill.ONE, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverMany() { pane("cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun innerOne() { pane("inner-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun innerMany() { pane("inner-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun byHandTest() { byHand() }
}
