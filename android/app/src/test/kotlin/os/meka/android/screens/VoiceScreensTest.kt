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
import androidx.compose.ui.test.hasText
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
import os.meka.android.ask.VoiceActions
import os.meka.android.ask.VoiceList
import os.meka.android.ask.VoiceScreen
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.core.domain.CompanionMemoryRules
import os.meka.core.domain.CompanionRules
import os.meka.core.domain.DateGlue
import os.meka.core.domain.DeviceVoice
import os.meka.core.domain.DeviceVoiceRules
import os.meka.core.domain.DeviceVoiceSettings
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.onAllNodesWithTag
import os.meka.core.domain.LiveTalkRules
import os.meka.android.notify.NOTIFY_CHOICE_SHEET_TAG
import os.meka.android.ask.VOICE_CALL_ROW_TAG
import os.meka.android.ask.VOICE_FACE_ROW_TAG
import os.meka.android.ask.VOICE_LIVE_ROW_TAG
import os.meka.android.ask.VOICE_MEMORY_ROW_TAG
import os.meka.android.ask.VOICE_NOTES_CARD_TAG
import os.meka.android.ask.VOICE_SERVER_CARD_TAG
import os.meka.android.ask.VOICE_SLIDERS_CARD_TAG
import os.meka.android.ask.VOICE_SPEED_CARD_TAG
import os.meka.core.domain.VoiceChoiceRules
import os.meka.core.domain.LocalCalendar
import os.meka.core.domain.ServerSpeedRules
import os.meka.core.domain.ServerTurnTiming
import os.meka.core.domain.SpeechRules
import os.meka.core.domain.TurnKind
import os.meka.core.domain.TurnSpeedRules
import os.meka.core.domain.TurnTrace
import os.meka.core.domain.VoicePageRules
import os.meka.core.domain.VoicePickerRules
import kotlin.test.fail

/**
 * The quality gate, slice 59 (build plan: "the rest of Ask's places' shots", Voice): Ask → Settings → Obi's voice drawn
 * from invented views: not connected yet (nothing to pick but the phone's own voice, no installed English voice), a
 * first look (Obi's voices with Charon lit, Live off with its month, one phone voice, one hello timed) and
 * set up (Orus picked, Live on with no list of its own (one Obi's voice), three kept notes, eight phone voices folded to six,
 * Speed and the server's timings), on the Fold's cover and inner screens, Dark (and the first look in Light). Saved
 * under `voice/` and read for nonsense, cut lines, broken words, split times and numbers, a grey line leaving a word
 * alone or starting a line with a dot, ▶ Sample whole on one line as a slim 32 dp pill inside a 48 dp touch, and every
 * button and chip answering a 48 dp touch. By hand: Sir, a voice, its Sample, "+2 more" and Live's On each do their job.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class VoiceScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London
    private val cal = LocalCalendar.fixedOffset(3_600_000L)

    private companion object {
        const val SETTLE_MS = 3_000L
        const val ONE_MEMORY = "Likes the 07:42 train"
        /** Words only the title's ⓘ says ([VoicePageRules.info]). */
        const val HELP_WORDS = "One voice for Obi"
    }

    private enum class Fill { EMPTY, ONE, MANY }

    private fun phoneVoice(id: String, lang: String = "en-GB", q: Int = 400) = DeviceVoice(id, "", lang, q, "Speech Services by Google")

    private fun screen(fill: Fill): VoiceScreen = when (fill) {
        Fill.EMPTY -> VoiceScreen(
            sir = false, faceOn = ShotLife.FACE_ON, faceReady = false, remembers = true, memoryRows = emptyList(),
            live = LiveTalkRules.view(on = false, voice = null, meterKnown = false, configured = false, level = "ok", spentPence = 0, capPence = 500),
            liveSampleFailed = false,
            view = os.meka.core.domain.OneVoiceRules.view("Charon", null, null, null, mac = false, connected = false),
            deviceVoices = emptyList(), deviceSettings = DeviceVoiceSettings.DEFAULT, showAll = false,
            speed = TurnSpeedRules.view(emptyList(), cal), serverSpeed = null,
        )
        // Walk-through 2026-11-08 A23: "one" shows one thing Obi remembers, not the empty memory.
        // A32: the Face setting is the one Health's shots read (ShotLife.FACE_ON).
        Fill.ONE -> VoiceScreen(
            sir = false, faceOn = ShotLife.FACE_ON, faceReady = true, remembers = true, memoryRows = listOf(ONE_MEMORY),
            live = LiveTalkRules.view(on = false, voice = null, meterKnown = true, configured = true, level = "ok", spentPence = 40, capPence = 500),
            liveSampleFailed = false,
            view = os.meka.core.domain.OneVoiceRules.view("Charon", null, SpeechRules.ON, "Navilife's voice · Charon · 1,240 of 1,000,000 characters in October", mac = false),
            deviceVoices = listOf(phoneVoice("en-gb-x-gba-local")), deviceSettings = DeviceVoiceSettings.DEFAULT, showAll = false,
            speed = TurnSpeedRules.view(listOf(TurnTrace(TurnKind.HELLO, now - 600_000, 520)), cal),
            serverSpeed = ServerSpeedRules.view(emptyList(), now),
        )
        Fill.MANY -> VoiceScreen(
            sir = true, faceOn = ShotLife.FACE_ON, faceReady = true, remembers = true,
            memoryRows = listOf("Likes the 07:42 train", "Training for a 10k in spring", "Prefers short answers in the morning"),
            // One Obi's voice (slice 2): Live has no voice list of its own; the one list below sets it.
            live = LiveTalkRules.view(on = true, voice = "Orus", meterKnown = true, configured = true, level = "ok", spentPence = 210, capPence = 500)
                .copy(voices = emptyList(), showVoices = false),
            liveSampleFailed = false,
            view = os.meka.core.domain.OneVoiceRules.view("Orus", null, SpeechRules.ON, "Navilife's voice · Orus · 84,120 of 1,000,000 characters in October", mac = false)
                .copy(sampleLine = VoicePickerRules.SAMPLE_FROM_BRIEF),
            deviceVoices = listOf(
                phoneVoice("en-gb-x-gba-local", q = 500), phoneVoice("en-gb-x-gbb-local"), phoneVoice("en-gb-x-gbc-local"),
                phoneVoice("en-gb-x-gbd-local"), phoneVoice("en-gb-x-rjs-local"), phoneVoice("en-us-x-iob-local", "en-US"),
                phoneVoice("en-au-x-aua-local", "en-AU"), phoneVoice("en-in-x-ahp-local", "en-IN", 300),
            ),
            deviceSettings = DeviceVoiceSettings("en-gb-x-gbb-local", rate = 1.1f, pitch = 0.95f), showAll = false,
            speed = TurnSpeedRules.view(
                listOf(
                    TurnTrace(TurnKind.HELLO, now - 3_600_000, 480),
                    TurnTrace(TurnKind.TALK, now - 3_000_000, 1_900, toSentMs = 100, toFirstPieceMs = 1_200, toClipMs = 600, clipMs = listOf(500, 0)),
                    TurnTrace(TurnKind.TALK, now - 2_400_000, 1_300, toSentMs = 80, toFirstPieceMs = 800, toClipMs = 420, clipMs = listOf(400)),
                    TurnTrace(TurnKind.HELLO, now - 1_200_000, 650, deviceVoice = true),
                    TurnTrace(TurnKind.TALK, now - 600_000, 1_450, toSentMs = 90, toFirstPieceMs = 900, toClipMs = 460, clipMs = listOf(450, 380)),
                ),
                cal,
            ),
            serverSpeed = ServerSpeedRules.view(
                listOf(
                    ServerTurnTiming(now - 3_000_000, open = false, spoken = true, model = "claude-haiku-4-5", firstTokenMs = 600, firstSentenceMs = 900, clipMs = 1_300, doneMs = 2_100),
                    ServerTurnTiming(now - 2_400_000, open = true, spoken = true, model = "claude-sonnet-4-5", webMs = 700, firstTokenMs = 800, firstSentenceMs = 1_200, clipMs = 1_600, doneMs = 3_400),
                ),
                now,
            ),
        )
    }

    private fun turns(ms: Long = SETTLE_MS) {
        repeat((ms / 100).toInt()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
    }

    private fun onScreen(text: String): Boolean = ScreenShots.texts(compose).any { DateGlue.plain(it).contains(text) }

    /** Every button and chip drawn answers a 48 dp touch (▶ Sample was ~36 dp, the chips ~24 dp). */
    private fun assertTouchTargets(name: String) {
        val roles = setOf(Role.Button, Role.Switch, Role.RadioButton)
        val small = compose.onAllNodes(hasClickAction() and SemanticsMatcher("has a role") { it.config.getOrNull(SemanticsProperties.Role) in roles })
            .fetchSemanticsNodes()
            .filter { it.size.height / compose.density.density < 47.5f }
            .map { n ->
                val label = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
                    ?: n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: "?"
                "\"$label\" ${(n.size.width / compose.density.density).toInt()}×${(n.size.height / compose.density.density).toInt()} dp"
            }
        if (small.isNotEmpty()) fail("$name: controls under 48 dp to tap:\n" + small.joinToString("\n") { "- $it" })
    }

    /** ▶ Sample stays a slim 32 dp pill, the touch around it, inside the pane. */
    private fun assertSamplePills(name: String) {
        val pane = compose.onNodeWithTag("voice-pane").fetchSemanticsNode().boundsInRoot
        compose.onAllNodes(hasTestTag("touch-pill"), useUnmergedTree = true).fetchSemanticsNodes().forEach { n ->
            val h = n.size.height / compose.density.density
            if (h > 34f) fail("$name: a Sample pill is drawn $h dp high")
            val right = n.positionInRoot.x + n.size.width
            if (n.positionInRoot.x < pane.left - 1f || right > pane.right + 1f) fail("$name: a Sample pill sits outside the pane")
        }
    }

    private fun pane(name: String, fill: Fill, theme: ThemeChoice = ThemeChoice.DARK, log: MutableList<String> = mutableListOf(), shot: Boolean = true): VoiceScreen {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        val s = screen(fill)
        val actions = VoiceActions(
            close = { log += "close" }, callSir = { log += "sir:$it" }, setFace = { log += "face:$it" }, remember = { log += "remember:$it" },
            forgetAll = { log += "forget" }, setLive = { log += "live:$it" }, liveVoice = { log += "liveVoice:$it" },
            sampleLive = { log += "sampleLive:$it" }, choose = { log += "choose:${it.id}" }, sample = { log += "sample:${it.id}" },
            chooseDevice = { log += "device:${it.id}" }, sampleDevice = { log += "sampleDevice:${it.id}" }, showAll = { log += "more" },
            saveDevice = { log += "save" }, step = {}, clearSpeed = { log += "clear" },
        )
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    VoiceList(s, playing = { false }, a = actions)
                }
            }
        }
        turns()
        compose.waitForIdle()
        // Shot first, so a failing screen is still in the `fold-screens` artifact to look at.
        // Walk-through 2026-11-08 A20: the by-hand walks only log their taps (the screen is fixed), so they take no shot.
        if (shot) compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("voice", name))
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertNoBrokenWords(compose, name)
        // Walk-through 2026-12-01 A21: every pill, row, link and glyph on screen takes a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        ScreenShots.assertDatesWhole(compose, name)
        ScreenShots.assertClocksWhole(compose, name)
        ScreenShots.assertNumbersWhole(compose, name)
        ScreenShots.assertShows(compose, name, VoicePickerRules.TITLE)
        if (fill == Fill.ONE && !onScreen(ONE_MEMORY)) fail("$name: the one thing Obi remembers doesn't show")
        if (onScreen(HELP_WORDS)) fail("$name: the ⓘ's words are open from the start")
        val v = s.view!!
        val d = DeviceVoiceRules.view(s.deviceVoices!!, s.deviceSettings, mac = false, expanded = s.showAll)
        val lines = listOfNotNull(
            CompanionRules.callLine(sir = s.sir == true), v.statusLine, d.emptyLine, v.usageLine,
        ) + s.live?.let { VoicePageRules.liveLines(it, mac = false) }.orEmpty()
        ScreenShots.assertNoLoneWords(compose, name, lines)
        ScreenShots.assertNoDotStartingALine(compose, name, lines)
        // Walk-through week 5, A17: each on/off pair is one row saying what's chosen; the other choice is only in its sheet.
        val rows = listOfNotNull(
            s.sir?.let { VoiceChoiceRules.callRow(it) }, VoiceChoiceRules.faceRow(s.faceOn),
            s.remembers?.let { VoiceChoiceRules.memoryRow(it) }, s.live?.let { VoiceChoiceRules.liveRow(it.on) },
        )
        rows.forEach { r -> if (compose.onAllNodes(hasContentDescription(r.spoken)).fetchSemanticsNodes().isEmpty()) fail("$name: no \"${r.title}\" row saying ${r.value}") }
        listOf(CompanionRules.CALL_BY_NAME, CompanionRules.CALL_SIR_LABEL, CompanionMemoryRules.ON_LABEL, CompanionMemoryRules.OFF_LABEL)
            .filter { label -> rows.none { it.value == label } }
            .forEach { if (compose.onAllNodes(hasText(it, substring = false)).fetchSemanticsNodes().isNotEmpty()) fail("$name: \"$it\" is still an open chip on the page") }
        // Walk-through 2026-11-22, A22 (g5a 14): the memory line read "… pick up where you / left off · 3 notes" with room
        // left; it's laid at its dot, so where it wraps it reads "… where you left off / 3 notes", no dot ending a line.
        if (s.remembers == true) {
            val memory = CompanionMemoryRules.onLine(s.memoryRows.size)
            fun textOf(n: androidx.compose.ui.semantics.SemanticsNode): String? =
                n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } ?: n.children.firstNotNullOfOrNull { textOf(it) }
            val laid = compose.onAllNodesWithTag(os.meka.android.ask.VOICE_MEMORY_LINE_TAG, useUnmergedTree = true).fetchSemanticsNodes()
                .mapNotNull { textOf(it) }.singleOrNull() ?: fail("$name: the memory line isn't laid at its dot")
            if (os.meka.core.domain.DotBreak.plain(laid) != memory) fail("$name: the memory line reads \"$laid\", not \"$memory\"")
            laid.split(os.meka.core.domain.DotBreak.BREAK).forEach { l ->
                if (os.meka.core.domain.DotBreak.dotEndsLine(l) || DateGlue.plain(l).trimStart().startsWith("·")) fail("$name: the memory line has a line \"$l\" at a dot")
            }
            ScreenShots.assertNoDotEndingALine(compose, name, listOf(memory))
        }
        // Week 8, A13: the lines that say what a choice means, and the kept notes with Forget all, sit inside cards; no
        // heading repeats the row that names it.
        fun inside(tag: String, words: String) {
            val says = SemanticsMatcher("reads \"$words\"") { n ->
                n.config.getOrNull(SemanticsProperties.Text)?.any { DateGlue.plain(it.text) == words } == true
            }
            if (compose.onAllNodes(says and hasAnyAncestor(hasTestTag(tag)), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
                fail("$name: \"$words\" sits outside its card ($tag)")
        }
        s.sir?.let { inside(VOICE_CALL_ROW_TAG, CompanionRules.callLine(it)) }
        s.live?.let { lv -> VoicePageRules.liveLines(lv, mac = false).forEach { inside(VOICE_LIVE_ROW_TAG, it) } }
        // Week 8, A15 (g9a 3, "mostly sentences; no ⓘ"): the help is behind the ⓘ or in Live's sheet, the sliders and
        // Speed are in cards, and the chosen voice's dot is the page's one gold thing.
        (listOfNotNull(VoicePickerRules.INTRO, s.live?.intro, s.live?.sharing, v.help, d.note, v.sampleLine, s.speed?.intro, s.serverSpeed?.intro))
            .forEach { ScreenShots.assertNotDrawn(compose, name, it, "it belongs behind the ⓘ or in a sheet") }
        ScreenShots.assertInCard(compose, name, VOICE_SLIDERS_CARD_TAG, listOf(d.rateLine, d.pitchLine))
        s.speed?.let { sp -> ScreenShots.assertInCard(compose, name, VOICE_SPEED_CARD_TAG, listOfNotNull(sp.title, sp.summary, sp.empty) + sp.rows) }
        s.serverSpeed?.let { sv -> ScreenShots.assertInCard(compose, name, VOICE_SERVER_CARD_TAG, listOfNotNull(sv.title, sv.empty) + sv.lines) }
        assertOneGold(name)
        if (s.remembers == true && s.memoryRows.isNotEmpty()) (s.memoryRows + CompanionMemoryRules.FORGET_ALL).forEach { inside(VOICE_NOTES_CARD_TAG, it) }
        // Walk-through 2026-12-20 A14 (g15 11): Forget all throws the notes away, so it is drawn in the critical red.
        if (s.remembers == true && s.memoryRows.isNotEmpty()) {
            val forget = compose.onNodeWithTag(os.meka.android.ask.VOICE_FORGET_ALL_TAG, useUnmergedTree = true).fetchSemanticsNode()
            if (forget.config.getOrElse(os.meka.android.ask.DestructiveKey) { false } != true) fail("$name: Forget all isn't drawn as destructive")
        }
        rows.forEach { r -> if (ScreenShots.texts(compose).any { DateGlue.plain(it) == r.title.uppercase() }) fail("$name: \"${r.title.uppercase()}\" heads the row that names it") }
        ScreenShots.assertEachOneLine(compose, name, rows.map { it.value } + listOf("▶  Sample"))
        assertSamplePills(name)
        assertTouchTargets(name)
        ScreenShots.assertReadable(compose, name, emptyList(), mustShow = false)
        when (fill) {
            Fill.EMPTY -> {
                if (v.statusLine == null || !onScreen("Until this device is connected")) fail("$name: doesn't say why only the phone's voice is offered")
                if (!onScreen("No English voice is installed")) fail("$name: doesn't say no phone voice is installed")
                if (!onScreen(TurnSpeedRules.EMPTY)) fail("$name: Speed doesn't say nothing's timed yet")
                if (v.choices.any { it.sample && it.id != os.meka.core.domain.MekaVoiceRules.DEVICE }) fail("$name: a server voice offers a sample while not connected")
            }
            Fill.ONE -> {
                // Week 9 A9 (g15 1): the chosen row is its lit dot; "Obi's voice" is the title's alone.
                if (onScreen("· Obi's voice")) fail("$name: a voice row says \"Obi's voice\" again under the page's title")
                if (v.choices.single { it.selected }.id != "Charon") fail("$name: Charon isn't lit as Obi's voice")
                if (!onScreen(ServerSpeedRules.EMPTY)) fail("$name: the server's speed doesn't say it has nothing yet")
            }
            Fill.MANY -> {
                if (!onScreen(os.meka.core.domain.OneVoiceRules.GROUP.uppercase())) fail("$name: Obi's voices have no heading")
                // Week 9 A9 (g15 1): the page says "Obi's voice" once, by its title: not in the heading, not on a row.
                if (onScreen("OBI'S VOICE · ") || onScreen("· Obi's voice")) fail("$name: \"Obi's voice\" is said again under the page's title")
                if (v.choices.single { it.selected }.id != "Orus") fail("$name: Orus isn't lit as the voice he picked")
                if (onScreen(LiveTalkRules.VOICE_TITLE.uppercase())) fail("$name: Live still shows a voice list of its own")
                if (!onScreen("+2 more")) fail("$name: the phone's voices past six aren't folded")
                if (!onScreen("Speed · 1.1× faster")) fail("$name: the speed line doesn't read the setting")
                s.memoryRows.forEach { if (!onScreen(it)) fail("$name: kept note \"$it\" isn't shown") }
            }
        }
        return s
    }

    /** Week 8, A15: one gold thing, the dot of the voice Obi speaks in; every other dot, button and slider is in ink. */
    private fun assertOneGold(name: String) {
        fun gold(value: Boolean) = SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, value)
        val lit = compose.onAllNodes(gold(true), useUnmergedTree = true).fetchSemanticsNodes().size
        if (lit != 1) fail("$name: $lit gold things, not the chosen voice's dot alone")
        val chosen = SemanticsMatcher.expectValue(SemanticsProperties.Selected, true)
        if (compose.onAllNodes(gold(true) and hasAnyAncestor(chosen), useUnmergedTree = true).fetchSemanticsNodes().size != 1)
            fail("$name: the gold thing isn't a chosen voice's dot")
        if (compose.onAllNodes(gold(false) and hasText("Close"), useUnmergedTree = true).fetchSemanticsNodes().size != 1) fail("$name: Close isn't in ink")
        if (compose.onAllNodes(gold(false), useUnmergedTree = true).fetchSemanticsNodes().size < 5) fail("$name: the dots, sliders and buttons aren't checked for gold")
    }

    /** Works by hand (week 8, A15): the ⓘ opens the help and folds it away; Live's sheet says what goes to Google. */
    private fun helpByHand() {
        val name = "cover-dark-help"
        pane(name, Fill.ONE, shot = false)
        fun tapInfo() {
            compose.onAllNodes(hasContentDescription(os.meka.core.domain.LifePageRules.INFO_LABEL) and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
            turns()
        }
        tapInfo()
        if (!onScreen(HELP_WORDS)) fail("$name: the ⓘ didn't open the help")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("voice", name))
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertNoLoneWords(compose, name, listOf(VoicePageRules.info(mac = false)))
        tapInfo()
        if (onScreen(HELP_WORDS)) fail("$name: the ⓘ left the help open")
        compose.onAllNodes(hasTestTag(VOICE_LIVE_ROW_TAG) and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        sheetUntil { sheetOpen() }
        turns()
        if (!ScreenShots.shows(compose, VoiceChoiceRules.LIVE_NOTE)) fail("$name: Live's sheet doesn't say what goes to Google")
        compose.onNodeWithTag(NOTIFY_CHOICE_SHEET_TAG).captureRoboImage(ScreenShots.path("voice", "cover-dark-live-sheet"))
    }

    private fun sheetOpen() = compose.onAllNodesWithTag(NOTIFY_CHOICE_SHEET_TAG).fetchSemanticsNodes().isNotEmpty()

    private fun sheetUntil(done: () -> Boolean) {
        repeat(40) {
            if (done()) return
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
        }
    }

    /** Works by hand: Sir, Orus, Charon's Sample, "+2 more" and Live's On each reach their action. */
    private fun byHand() {
        val name = "voice-by-hand"
        val log = mutableListOf<String>()
        pane("cover-dark-by-hand", Fill.ONE, log = log, shot = false)
        fun tap(what: String, matcher: SemanticsMatcher, expect: String) {
            val n = compose.onAllNodes(matcher and hasClickAction())
            if (n.fetchSemanticsNodes().isEmpty()) fail("$name: no $what to tap")
            n[0].performSemanticsAction(SemanticsActions.OnClick)
            turns(500)
            if (log.lastOrNull() != expect) fail("$name: $what did ${log.lastOrNull()} (wanted $expect)")
        }
        // A choice row opens its sheet; a choice there saves it and closes the sheet (walk-through week 5, A17).
        fun choose(what: String, row: String, label: String, expect: String) {
            val r = compose.onAllNodes(hasTestTag(row) and hasClickAction())
            if (r.fetchSemanticsNodes().isEmpty()) fail("$name: no $what row to tap")
            r[0].performSemanticsAction(SemanticsActions.OnClick)
            sheetUntil { sheetOpen() }
            if (!sheetOpen()) fail("$name: the $what row didn't open its sheet")
            compose.onAllNodes(hasText(label, substring = false) and hasClickAction() and hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)))[0]
                .performSemanticsAction(SemanticsActions.OnClick)
            sheetUntil { !sheetOpen() }
            if (sheetOpen()) fail("$name: choosing $label didn't close the $what sheet")
            if (log.lastOrNull() != expect) fail("$name: $what → $label did ${log.lastOrNull()} (wanted $expect)")
        }
        choose("Obi calls you", VOICE_CALL_ROW_TAG, CompanionRules.CALL_SIR_LABEL, "sir:true")
        tap("Orus", hasText("Orus"), "choose:Orus")
        tap("Charon's Sample", hasContentDescription("Sample · Charon"), "sample:Charon")
        choose("Live", VOICE_LIVE_ROW_TAG, LiveTalkRules.ON_LABEL, "live:true")
        choose("What Obi remembers", VOICE_MEMORY_ROW_TAG, CompanionMemoryRules.OFF_LABEL, "remember:false")
        // The face not in force, whichever the shots' fixture holds (ShotLife.FACE_ON).
        val face = !ShotLife.FACE_ON
        choose("Face", VOICE_FACE_ROW_TAG, if (face) os.meka.core.domain.FaceLook.ON else os.meka.core.domain.FaceLook.OFF, "face:$face")
        tap("Close", hasText("Close"), "close")
        if (log.size != 7) fail("$name: ${log.size} actions for seven choices ($log)")
    }

    private fun byHandMore() {
        val name = "voice-by-hand-more"
        val log = mutableListOf<String>()
        pane("cover-dark-by-hand-more", Fill.MANY, log = log, shot = false)
        val more = compose.onAllNodes(hasText("+2 more") and hasClickAction())
        if (more.fetchSemanticsNodes().isEmpty()) fail("$name: no +2 more to tap")
        more[0].performSemanticsAction(SemanticsActions.OnClick)
        turns(500)
        if (log.lastOrNull() != "more") fail("$name: +2 more did ${log.lastOrNull()}")
        val forget = compose.onAllNodes(hasText(CompanionMemoryRules.FORGET_ALL) and hasClickAction())
        if (forget.fetchSemanticsNodes().isEmpty()) fail("$name: no Forget all with notes kept")
        forget[0].performSemanticsAction(SemanticsActions.OnClick)
        turns(500)
        if (log.lastOrNull() != "forget") fail("$name: Forget all did ${log.lastOrNull()}")
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun coverEmpty() { pane("cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverOne() { pane("cover-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverOneLight() { pane("cover-light-one", Fill.ONE, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverMany() { pane("cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun innerOne() { pane("inner-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun innerMany() { pane("inner-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun help() { helpByHand() }
    @Test @Config(qualifiers = ScreenShots.COVER) fun byHandTest() { byHand() }
    @Test @Config(qualifiers = ScreenShots.COVER) fun byHandMoreTest() { byHandMore() }
}
