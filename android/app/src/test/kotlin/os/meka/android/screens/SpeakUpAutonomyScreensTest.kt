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
import androidx.compose.ui.text.TextLayoutResult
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
import os.meka.android.ask.AutonomyPane
import os.meka.android.ask.LitGoldKey
import os.meka.android.ask.SpeakUpPane
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.core.domain.AutonomyChoiceRules
import os.meka.core.domain.CallChoiceRules
import os.meka.core.domain.AutonomyGold
import os.meka.core.domain.AutonomyRules
import os.meka.core.domain.DateGlue
import os.meka.core.domain.DirectAddRules
import os.meka.core.domain.DonePillSpec
import os.meka.core.domain.LifePageRules
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.MailAutopilotPanelRules
import os.meka.core.domain.MailFindAutoRules
import os.meka.core.domain.GovernorResult
import os.meka.core.domain.GovernorState
import os.meka.core.domain.Notice
import os.meka.core.domain.NoticePrecision
import os.meka.core.domain.NoticeSource
import os.meka.core.domain.NoticeTarget
import os.meka.core.domain.NoticeTier
import os.meka.core.domain.SchoolAutoRules
import os.meka.core.domain.SpeakPlace
import os.meka.core.domain.SpeakMoment
import os.meka.core.domain.SpeakOften
import os.meka.core.domain.SpeakUpChoiceRules
import os.meka.core.domain.SpeakUpRules
import os.meka.android.ask.SPEAK_MUTE_CARD_TAG
import os.meka.android.ask.SPEAK_MUTE_FOOT_TAG
import os.meka.android.ask.speakRowTag
import os.meka.android.notify.NOTIFY_CHOICE_SHEET_TAG
import androidx.compose.ui.test.hasAnyAncestor
import os.meka.core.domain.TrustKind
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore
import kotlin.random.Random
import kotlin.test.fail

/**
 * The quality gate, slice 54 (build plan: "the rest of Ask's places' shots", Speak up and Autonomy next): Ask → Settings
 * → Speaking up (as it comes, muted, and the same mute with the reply moment on and two lines said) and Ask → More → What
 * Navilife may do (nothing trusted, one kind trusted, and a full page: two kinds trusted, one "keep asking", renewals
 * from mail on), each on the Fold's cover and inner screens, Dark (and the full ones in Light). Saved under `speak-up/`
 * and `autonomy/` and read for nonsense, cut lines, broken words, split dates, times and numbers, the panes' lines
 * leaving a word alone or a dot starting or ending a line, and every button answering a 48 dp touch; on the cover
 * screen each What Navilife may do button sits under its words. By hand: Speaking up's Turn off, How often and Mute;
 * What Navilife may do's Pause / Resume, Ask first and Inbox autopilot's Turn off. Invented data only (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class SpeakUpAutonomyScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London

    private companion object {
        const val SETTLE_MS = 3_000L
        /** Words only Speaking up's how-to says ([SpeakUpRules.INTRO]). */
        const val SPEAK_HELP_WORDS = "lights the orb"
        /** The two invented alerts Obi has said aloud on the full ("many") page. */
        val SAID_TODAY = listOf("trainlive:shot-1" to "your 16:12 is cancelled", "trainlive:shot-2" to "your 16:42 is 10 minutes late")
    }

    private enum class Fill { EMPTY, ONE, MANY }

    private fun core(): MekaCore = MekaCore(
        householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
        secureRandom = Random(54), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    /** Runs the main looper and the frames by turns (a tap's change reaches the recomposer through the looper). */
    private fun turns(ms: Long = SETTLE_MS) {
        repeat((ms / 100).toInt()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
    }

    /** Waits (core thread, looper and frames by turns) until [done] holds, then lets the screen settle. */
    private fun until(done: () -> Boolean) {
        repeat(60) {
            if (done()) return@repeat
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
        }
        turns()
    }

    /** [text] is on screen, read as plain words (the panes keep their last words together with no-break spaces). */
    private fun onScreen(text: String): Boolean = ScreenShots.texts(compose).any { DateGlue.plain(it).contains(text) }

    /** Every button drawn answers a 48 dp touch. */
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
     * Quality gate slice 55: every settings pill is drawn at most [DonePillSpec.MAX_DRAWN_HEIGHT_DP] high (its 48 dp
     * touch outside it), and with [maxGapDp] each sits close under the words above it, no tall gap.
     */
    private fun assertSlimPills(name: String, maxGapDp: Float? = null) {
        val d = compose.density.density
        val pills = compose.onAllNodes(hasTestTag("touch-pill"), useUnmergedTree = true).fetchSemanticsNodes()
        if (pills.isEmpty()) fail("$name: no pill drawn")
        val tall = pills.filter { it.size.height / d > DonePillSpec.MAX_DRAWN_HEIGHT_DP + 0.5f }
        if (tall.isNotEmpty()) fail("$name: pills drawn ${tall.map { (it.size.height / d).toInt() }} dp high, not ~32 dp")
        if (maxGapDp == null) return
        val words = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
            .fetchSemanticsNodes()
        pills.forEach { p ->
            val above = words.filter { it.boundsInRoot.bottom <= p.boundsInRoot.top + 0.5f }.maxOfOrNull { it.boundsInRoot.bottom }
                ?: return@forEach
            val gap = (p.boundsInRoot.top - above) / d
            if (gap > maxGapDp) fail("$name: a pill sits ${gap.toInt()} dp under the words above it (at most ${maxGapDp.toInt()})")
        }
    }

    private fun checks(name: String, area: String, title: String, lines: List<String>) {
        // Shot first, so a failing screen is still in the `fold-screens` artifact to look at.
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path(area, name))
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertDatesWhole(compose, name)
        ScreenShots.assertClocksWhole(compose, name)
        ScreenShots.assertNumbersWhole(compose, name)
        ScreenShots.assertShows(compose, name, title)
        // Walk-through 2026-12-01 A21: every pill, row, link and glyph on screen takes a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        ScreenShots.assertNoLoneWords(compose, name, lines)
        ScreenShots.assertNoDotStartingALine(compose, name, lines)
        ScreenShots.assertNoDotEndingALine(compose, name, lines)
        assertTouchTargets(name)
        ScreenShots.assertReadable(compose, name, emptyList(), mustShow = false)
    }

    private fun setUp(theme: ThemeChoice, fill: suspend (MekaCore) -> Unit): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        val core = core()
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            fill(core)
            core.tick()
        }
        compose.mainClock.autoAdvance = false
        return core
    }

    // ---- Speaking up ----

    private suspend fun fillSpeak(core: MekaCore, fill: Fill) {
        when (fill) {
            Fill.EMPTY -> Unit
            Fill.ONE -> core.speakUpAction(SpeakUpRules.MUTE_LABEL)
            Fill.MANY -> {
                // Found and fixing, week 10, A8 (g15 12): the full page builds on One (the same mute) and Empty (the
                // same Tomorrow and How often) and adds only the reply moment and two lines said; it used to turn
                // Tomorrow off and How often to 3 a day too, so the siblings swapped settings. How often's change has
                // its own by-hand shot (`cover-dark-by-hand-often`).
                core.speakUpAction(SpeakMoment.REPLY.label)
                // Walk-through week 9, A6 (g14 13): the full page read "Said today: 0 of 3", as if Obi never spoke. Obi
                // has said two things today (two invented train alerts, in his earbuds) before the mute.
                SAID_TODAY.forEach { (key, title) ->
                    val notice = Notice(
                        key = key, source = NoticeSource.TRAINS, tier = NoticeTier.HEADS_UP, title = title, text = "",
                        atMs = now, target = NoticeTarget.TODAY, speak = SpeakMoment.TRAIN, spoken = "$title.",
                    )
                    val said = core.speakUp(GovernorResult(listOf(notice), null, GovernorState(), null, NoticePrecision.SOFT),
                        listOf(key), SpeakPlace.PRIVATE, onCall = false, talking = false)
                    if (said == null) fail("many: Obi didn't say \"$title\"")
                }
                core.speakUpAction(SpeakUpRules.MUTE_LABEL)
            }
        }
    }

    /** The full page's lines said today: two of How often's up to 6, the same How often as Empty and One. */
    private val manySaid = "Said today: ${SAID_TODAY.size} of ${SpeakOften.MORE.perDay}"

    private fun speak(name: String, fill: Fill, theme: ThemeChoice = ThemeChoice.DARK): MekaCore {
        val core = setUp(theme) { fillSpeak(it, fill) }
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) { SpeakUpPane(core, onClose = {}) }
            }
        }
        val v = runBlocking { core.speakUpView() }
        val firstRow = SpeakUpChoiceRules.row(v.sections.first())!!.spoken
        until { compose.onAllNodes(hasContentDescription(firstRow)).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
        val lines = listOf(v.footer) + v.sections.flatMap { it.steps + it.status }
        checks(name, "speak-up", SpeakUpRules.TITLE, lines)
        ScreenShots.assertShows(compose, name, LoneWordGlue.kept(v.footer))
        // Found and fixing, week 9, A11 (g14 7): the Activity line is the Mute card's last line, drawn once, under its button.
        val footInCard = compose.onAllNodes(
            hasTestTag(SPEAK_MUTE_FOOT_TAG) and hasAnyAncestor(hasTestTag(SPEAK_MUTE_CARD_TAG)), useUnmergedTree = true,
        ).fetchSemanticsNodes()
        if (footInCard.size != 1) fail("$name: the Activity line isn't inside the Mute card")
        val footAnywhere = compose.onAllNodes(hasText(LoneWordGlue.kept(v.footer)), useUnmergedTree = true).fetchSemanticsNodes()
        if (footAnywhere.size != 1) fail("$name: the Activity line is drawn ${footAnywhere.size} times")
        val muteButton = compose.onAllNodes(hasText(v.sections.last().action!!), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
            ?: fail("$name: no Mute button")
        if (footInCard.single().boundsInRoot.top < muteButton.boundsInRoot.bottom - 1f) fail("$name: the Activity line isn't under Mute's button")
        // Week 8, A15: the how-to is behind the title's ⓘ, with no open intro or How it works; slim pills close under the words.
        if (onScreen(SPEAK_HELP_WORDS)) fail("$name: the how-to shows before the ⓘ is tapped")
        if (onScreen(MailAutopilotPanelRules.HOW_IT_WORKS)) fail("$name: How it works is still on the page")
        assertOneSpeakGold(name, v.sections.last().action!!)
        assertSlimPills(name, maxGapDp = 16f)
        // Walk-through week 5, A17: each moment and How often is a row saying what's chosen; only Mute keeps a pill.
        val rows = v.sections.mapNotNull { SpeakUpChoiceRules.row(it) }
        if (rows.size != SpeakMoment.entries.size + 1) fail("$name: ${rows.size} choice rows")
        rows.forEach { r ->
            if (compose.onAllNodes(hasContentDescription(r.spoken)).fetchSemanticsNodes().isEmpty()) fail("$name: no \"${r.title}\" row saying ${r.value}")
        }
        (listOf(SpeakUpRules.TURN_ON, SpeakUpRules.TURN_OFF) + SpeakOften.entries.map { it.label }).forEach { word ->
            if (compose.onAllNodes(hasTestTag("touch-pill") and hasText(word, substring = false), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
                fail("$name: \"$word\" is still an open pill on the page")
            }
        }
        // Walk-through week 6, A17: each setting's name is said once, by its row, with no "YOUR TRAIN" header over it.
        v.sections.filter { SpeakUpChoiceRules.isChoice(it) }.forEach { s ->
            if (ScreenShots.texts(compose).any { DateGlue.plain(it) == s.label.uppercase() }) fail("$name: \"${s.label.uppercase()}\" heads the row that names it")
        }
        // Week 8, A13: what each choice means sits inside its card, not loose on the page under it.
        v.sections.filter { SpeakUpChoiceRules.isChoice(it) }.forEach { s ->
            s.steps.forEach { step ->
                val says = SemanticsMatcher("reads \"$step\"") { n ->
                    n.config.getOrNull(SemanticsProperties.Text)?.any { DateGlue.plain(it.text) == step } == true
                }
                if (compose.onAllNodes(says and hasAnyAncestor(hasTestTag(speakRowTag(s.label))), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) {
                    fail("$name: \"$step\" sits outside the ${s.label} card")
                }
            }
        }
        val mute = v.sections.last()
        when (fill) {
            Fill.EMPTY -> {
                if (mute.lit) fail("$name: muted with nothing set")
                if (v.sections.first().status != "On") fail("$name: urgent from family isn't on to start (${v.sections.first()})")
            }
            Fill.ONE -> {
                if (mute.status != "Muted till 19:15") fail("$name: the mute reads \"${mute.status}\", not till 19:15")
                ScreenShots.assertShows(compose, name, SpeakUpRules.UNMUTE_ACTION)
                assertMuteInCard(name, mute.status)
            }
            Fill.MANY -> {
                val reply = v.sections.first { it.label == SpeakMoment.REPLY.label }
                if (reply.status != "On") fail("$name: the reply moment isn't on")
                val often = v.sections.first { it.label == SpeakUpRules.OFTEN_LABEL }
                if (often.status != SpeakOften.MORE.label) fail("$name: How often reads \"${often.status}\", not Empty's and One's")
                val tomorrow = v.sections.first { it.label == SpeakMoment.PRESSURE.label }
                if (tomorrow.status != "On") fail("$name: ${SpeakMoment.PRESSURE.label} reads \"${tomorrow.status}\", not Empty's and One's On")
                if (mute.status != "Muted till 19:15") fail("$name: the mute reads \"${mute.status}\", not One's till 19:15")
                if (!onScreen(manySaid)) fail("$name: \"$manySaid\" isn't on screen")
                if (onScreen("Said today: 0 of")) fail("$name: the full page says nothing was said today")
            }
        }
        shootWhatDiffers(name, fill, theme)
        return core
    }

    /**
     * Walk-through 2026-11-15 A12 ("speak-up empty = one = many = by-hand"): the cover shows Urgent and the first few
     * moments only, so One's mute and Many's reply moment, How often and mute sat below the shot. One swipes down to its
     * mute's gold button ("Speak again now", under "Muted till 19:15"), Many to How often's "Said today: 2 of 6", each shot as `<name>-below`; when none of what
     * differs was on the opening screen, the top (a copy of Empty's) is dropped in Dark (Light has no Empty to copy).
     */
    private fun shootWhatDiffers(name: String, fill: Fill, theme: ThemeChoice) {
        val (last, differs) = when (fill) {
            Fill.EMPTY -> return
            Fill.ONE -> SpeakUpRules.UNMUTE_ACTION to listOf("Muted till 19:15", SpeakUpRules.UNMUTE_ACTION)
            Fill.MANY -> manySaid to listOf(manySaid, "Muted till 19:15", SpeakMoment.REPLY.label)
        }
        val topIsCopy = theme == ThemeChoice.DARK && !ScreenShots.anyOnScreen(compose, differs)
        // The pane keeps each line's last words together (no-break spaces), so the swipe looks for the words as drawn;
        // a button's label ([TouchPill]) is drawn plain.
        val drawn = if (fill == Fill.ONE) last else LoneWordGlue.kept(last)
        val below = ScreenShots.shootBelow(compose, "speak-up", name, drawn, settle = { turns(1_000) })
        if (topIsCopy && below) java.io.File(ScreenShots.path("speak-up", name)).delete()
    }

    /**
     * Walk-through week 6, A18: Mute's state and its button sit inside one card ([SPEAK_MUTE_CARD_TAG]), like the rows
     * above it, never as bare page text.
     */
    private fun assertMuteInCard(name: String, status: String) {
        val inCard = hasAnyAncestor(hasTestTag(SPEAK_MUTE_CARD_TAG))
        if (compose.onAllNodes(hasTestTag(SPEAK_MUTE_CARD_TAG), useUnmergedTree = true).fetchSemanticsNodes().size != 1) {
            fail("$name: Mute isn't one card")
        }
        if (compose.onAllNodes(hasText(LoneWordGlue.kept(status), substring = false) and inCard, useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) {
            fail("$name: \"$status\" sits outside Mute's card")
        }
        if (compose.onAllNodes(hasTestTag("touch-pill") and inCard, useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) {
            fail("$name: Mute's button sits outside its card")
        }
    }

    /**
     * Found and fixing, week 8, A15 (g8a 3, g8b 6): Mute's button is the page's one gold thing
     * ([os.meka.core.domain.SpeakUpGold]); Close and Mute's state are checked and in ink.
     */
    private fun assertOneSpeakGold(name: String, action: String) {
        fun marked(gold: Boolean) = compose.onAllNodes(SemanticsMatcher.expectValue(LitGoldKey, gold), useUnmergedTree = true).fetchSemanticsNodes()
        val gold = marked(true).map { it.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: "?" }
        if (gold != listOf("$action: ${SpeakUpRules.MUTE_LABEL}")) fail("$name: gold on $gold, not $action alone")
        if (marked(false).size != 3) fail("$name: ${marked(false).size} things checked for gold, not Close, Mute's state and the ⓘ (week 9 A15)")
    }

    /** Works by hand: the ⓘ opens the how-to and folds it away; Urgent's row → Off turns it off; How often's row → Up to 3 a day; Mute mutes for 2 hours and Speak again now ends it. */
    private fun speakByHand(core: MekaCore) {
        val name = "speak-up-by-hand"
        fun tap(description: String) {
            val n = compose.onAllNodes(hasContentDescription(description) and hasClickAction())
            if (n.fetchSemanticsNodes().isEmpty()) fail("$name: no \"$description\"")
            n[0].performSemanticsAction(SemanticsActions.OnClick)
        }
        fun tapInfo() = compose.onNode(hasContentDescription(LifePageRules.INFO_LABEL) and hasClickAction())
            .performSemanticsAction(SemanticsActions.OnClick)
        tapInfo()
        until { onScreen(SPEAK_HELP_WORDS) }
        if (!onScreen(SPEAK_HELP_WORDS)) fail("$name: the ⓘ didn't open the how-to")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("speak-up", "cover-dark-help"))
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertNoLoneWords(compose, name, listOf(SpeakUpRules.INTRO))
        tapInfo()
        until { !onScreen(SPEAK_HELP_WORDS) }
        if (onScreen(SPEAK_HELP_WORDS)) fail("$name: the ⓘ left the how-to open")

        // Walk-through week 5, A17: a row opens its sheet; a choice there saves it and closes the sheet.
        fun sheetOpen() = compose.onAllNodes(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)).fetchSemanticsNodes().isNotEmpty()
        fun choose(label: String, choice: String) {
            val row = compose.onAllNodes(hasTestTag(speakRowTag(label)) and hasClickAction())
            if (row.fetchSemanticsNodes().isEmpty()) fail("$name: no $label row")
            row[0].performSemanticsAction(SemanticsActions.OnClick)
            until { sheetOpen() }
            if (!sheetOpen()) fail("$name: the $label row didn't open its sheet")
            compose.onAllNodes(hasText(choice, substring = false) and hasClickAction() and hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)))[0]
                .performSemanticsAction(SemanticsActions.OnClick)
            until { !sheetOpen() }
            if (sheetOpen()) fail("$name: choosing $choice didn't close the $label sheet")
        }
        val urgentWas = runBlocking { core.speakUpView() }.sections.first().status
        if (urgentWas != SpeakUpChoiceRules.ON_LABEL) fail("$name: Urgent starts \"$urgentWas\", so Off changes nothing")
        val oftenWas = runBlocking { core.speakUpView() }.sections.first { it.label == SpeakUpRules.OFTEN_LABEL }.status
        choose(SpeakMoment.URGENT.label, SpeakUpChoiceRules.OFF_LABEL)
        until { runBlocking { core.speakUpView() }.sections.first().status == "Off" }
        if (runBlocking { core.speakUpView() }.sections.first().status != "Off") fail("$name: Off left urgent from family on")
        until { compose.onAllNodes(hasContentDescription("${SpeakMoment.URGENT.label}, Off. Opens the choices")).fetchSemanticsNodes().isNotEmpty() }
        if (compose.onAllNodes(hasContentDescription("${SpeakMoment.URGENT.label}, Off. Opens the choices")).fetchSemanticsNodes().isEmpty()) {
            fail("$name: the ${SpeakMoment.URGENT.label} row doesn't say Off after choosing Off")
        }

        // Walk-through week 9, A6 (g14 14): the one by-hand shot carried Urgent off and How often changed. The first shot
        // is Urgent off alone; Urgent then goes back on, so How often's shot shows that one change only.
        ScreenShots.reshootAfterHand(compose, "speak-up", "cover-dark-by-hand")
        choose(SpeakMoment.URGENT.label, SpeakUpChoiceRules.ON_LABEL)
        until { runBlocking { core.speakUpView() }.sections.first().status == SpeakUpChoiceRules.ON_LABEL }
        if (runBlocking { core.speakUpView() }.sections.first().status != SpeakUpChoiceRules.ON_LABEL) fail("$name: On didn't bring urgent from family back")

        choose(SpeakUpRules.OFTEN_LABEL, SpeakOften.LESS.label)
        until { onScreen("Said today: 0 of 3") }
        if (!onScreen("Said today: 0 of 3")) fail("$name: How often didn't change to up to 3 a day")

        tap("${SpeakUpRules.MUTE_ACTION}: ${SpeakUpRules.MUTE_LABEL}")
        until { onScreen("Muted till 19:15") }
        if (!onScreen("Muted till 19:15")) fail("$name: Mute for 2 hours didn't say till 19:15")
        assertMuteInCard(name, "Muted till 19:15")
        tap("${SpeakUpRules.UNMUTE_ACTION}: ${SpeakUpRules.MUTE_LABEL}")
        until { onScreen("Not muted") }
        if (!onScreen("Not muted")) fail("$name: Speak again now left it muted")
        // Mute went on and off again, so the page differs from the opening by How often alone.
        if (runBlocking { core.speakUpView() }.sections.first().status != SpeakUpChoiceRules.ON_LABEL) fail("$name: How often's shot carries Urgent off too")
        if (oftenWas == runBlocking { core.speakUpView() }.sections.first { it.label == SpeakUpRules.OFTEN_LABEL }.status) fail("$name: How often reads as it started")
        ScreenShots.reshootAfterHand(compose, "speak-up", "cover-dark-by-hand-often")
    }

    // ---- What Navilife may do ----

    private suspend fun fillAutonomy(core: MekaCore, fill: Fill) {
        when (fill) {
            // Found and fixing, week 9, A6 (g17 16): "empty" read "Navilife does 3 things on its own" (a fresh install's
            // three defaults, which One and Many already show). Empty is now the page with nothing on its own: Add what
            // you ask for back to Ask first, Inbox autopilot and the school's dates turned off, each through its row's action.
            Fill.EMPTY -> {
                core.resetTrust(DirectAddRules.ENTITY_ID)
                core.resetTrust(AutonomyRules.MAIL_AUTOPILOT)
                core.resetTrust(SchoolAutoRules.ENTITY_ID)
            }
            Fill.ONE -> core.answerTrustOffer(TrustKind.ADD_TASK.key, yes = true)
            Fill.MANY -> {
                core.answerTrustOffer(TrustKind.ADD_TASK.key, yes = true)
                core.answerTrustOffer(TrustKind.ADD_SHOPPING.key, yes = true)
                core.answerTrustOffer(TrustKind.ADD_WIN.key, yes = false)
                core.resetTrust(MailFindAutoRules.ENTITY_ID)
            }
        }
    }

    private fun autonomy(name: String, fill: Fill, cover: Boolean, theme: ThemeChoice = ThemeChoice.DARK): MekaCore {
        val core = setUp(theme) { fillAutonomy(it, fill) }
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) { AutonomyPane(core, onClose = {}) }
            }
        }
        turns()
        compose.waitForIdle()
        val v = core.autonomyView.value
        val rows = v.sections.flatMap { it.rows }
        val lines = listOf(v.summary, AutonomyRules.PAUSE_TITLE, AutonomyRules.PAUSE_LINE, AutonomyRules.NOTE) +
            rows.map { it.line } + rows.map { it.title }
        checks(name, "autonomy", "What Navilife may do", lines)
        // Found and fixing week 10, A7 (g19 3): a row's title never ends on a word alone, even freed from its first word
        // ("Renewals and promises from / mail" on the cover).
        assertNoLoneLastWord(name, rows.map { it.title })
        // Walk-through week 5, A17: no pill on the page; the kill switch and each row that can change are rows opening sheets.
        if (compose.onAllNodes(hasTestTag("touch-pill"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) fail("$name: a pill is still on the page")
        ScreenShots.assertShows(compose, name, LoneWordGlue.kept(v.summary))
        if (compose.onAllNodes(hasContentDescription(AutonomyChoiceRules.pauseRow(v.paused).spoken) and hasClickAction()).fetchSemanticsNodes().isEmpty()) {
            fail("$name: the kill switch isn't a row saying ${AutonomyChoiceRules.pauseRow(v.paused).value}")
        }
        // Found and fixing week 9, A14 (g17 5): every row that isn't locked opens (a counting row had no › and opened nothing).
        rows.filter { !it.locked && !AutonomyChoiceRules.opens(it) }.forEach { fail("$name: \"${it.title}\" opens nothing and isn't locked") }
        rows.filter { AutonomyChoiceRules.opens(it) }.forEach { r ->
            if (compose.onAllNodes(hasContentDescription(AutonomyChoiceRules.spoken(r)) and hasClickAction()).fetchSemanticsNodes().isEmpty()) {
                fail("$name: \"${r.title}\" doesn't open its choices")
            }
        }
        // A9: the header counts the lit dots, never "asks before everything" over Add what you ask for's lit row.
        val lit = AutonomyRules.lit(v.sections)
        // Found and fixing week 9, A15 (g17 11): no gold on the page; every lit row's dot is checked and green.
        val dots = compose.onAllNodes(SemanticsMatcher.keyIsDefined(LitGoldKey) and hasTestTag("autonomy-dot"), useUnmergedTree = true).fetchSemanticsNodes()
        if (dots.size != rows.size) fail("$name: ${dots.size} dots checked for gold, not ${rows.size}")
        val gold = compose.onAllNodes(SemanticsMatcher.expectValue(LitGoldKey, true), useUnmergedTree = true).fetchSemanticsNodes().size
        if (gold != AutonomyGold.goldCount(lit, v.paused)) fail("$name: $gold gold things, not none")
        if (!v.paused && v.summary != AutonomyRules.onItsOwnLine(lit)) fail("$name: the summary \"${v.summary}\" over $lit lit rows")
        when (fill) {
            Fill.EMPTY -> {
                if (v.paused) fail("$name: paused with nothing set")
                if (lit != 0) fail("$name: $lit lit rows on the page with everything sent back to asking")
                if (v.summary != AutonomyRules.NONE_LINE) fail("$name: the summary reads \"${v.summary}\" with nothing on its own")
                ScreenShots.assertShows(compose, name, LoneWordGlue.kept(AutonomyRules.MAIL_OFF_LINE))
            }
            Fill.ONE -> {
                if (!v.summary.startsWith("Navilife does 4 things")) fail("$name: the summary reads \"${v.summary}\"")
                ScreenShots.assertShows(compose, name, LoneWordGlue.kept(AutonomyRules.TRUSTED_LINE))
                // Week 10 A3 (g19 1): Add what you ask for is lit, so Add to shopping never says a bare "Asks first".
                val shopping = rows.first { it.key == TrustKind.ADD_SHOPPING.key }.line
                if (!shopping.startsWith(AutonomyRules.SUGGESTS_LEAD)) fail("$name: Add to shopping reads \"$shopping\" under Add what you ask for")
                ScreenShots.assertShows(compose, name, LoneWordGlue.kept(shopping))
            }
            Fill.MANY -> {
                if (!v.summary.startsWith("Navilife does 6 things")) fail("$name: the summary reads \"${v.summary}\"")
                ScreenShots.assertShows(compose, name, LoneWordGlue.kept(AutonomyRules.DECLINED_LINE))
            }
        }
        return core
    }

    /** Fails when a drawn line reading one of [titles] wraps with a single word on its last line. */
    private fun assertNoLoneLastWord(name: String, titles: List<String>) {
        val wanted = titles.map { DateGlue.plain(it) }.toSet()
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes().forEach { n ->
            val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } ?: return@forEach
            if (DateGlue.plain(text) !in wanted) return@forEach
            val results = mutableListOf<TextLayoutResult>()
            n.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
            val r = results.firstOrNull() ?: return@forEach
            if (r.lineCount < 2) return@forEach
            val last = text.substring(r.getLineStart(r.lineCount - 1), r.getLineEnd(r.lineCount - 1))
            if (LoneWordGlue.alone(last)) fail("$name: \"${last.trim()}\" alone on the last line of \"${DateGlue.plain(text)}\"")
        }
    }

    /**
     * Works by hand (walk-through week 5, A17): the kill switch's row → On pauses (→ Off resumes); Add a task's row →
     * Ask first sends it back to asking, each through its sheet, which closes on the choice.
     */
    private fun autonomyByHand(core: MekaCore) {
        val name = "autonomy-by-hand"
        fun sheetOpen() = compose.onAllNodes(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)).fetchSemanticsNodes().isNotEmpty()
        fun choose(row: String, choice: String) {
            val n = compose.onAllNodes(hasContentDescription(row) and hasClickAction())
            if (n.fetchSemanticsNodes().isEmpty()) fail("$name: no row \"$row\"")
            n[0].performSemanticsAction(SemanticsActions.OnClick)
            until { sheetOpen() }
            if (!sheetOpen()) fail("$name: \"$row\" didn't open its sheet")
            compose.onAllNodes(hasText(choice, substring = false) and hasClickAction() and hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)))[0]
                .performSemanticsAction(SemanticsActions.OnClick)
            until { !sheetOpen() }
            if (sheetOpen()) fail("$name: choosing $choice didn't close the sheet")
        }
        choose(AutonomyChoiceRules.pauseRow(false).spoken, CallChoiceRules.ON_LABEL)
        until { core.autonomyView.value.paused && onScreen("Paused since 17:15") }
        if (!core.autonomyView.value.paused) fail("$name: On left Navilife running")
        if (!onScreen("Paused since 17:15")) fail("$name: the summary doesn't say paused since 17:15")
        // Found and fixing, week 5, A15: the header is said once, never "Paused · Navilife asks before everything" again under it.
        val asks = ScreenShots.texts(compose).count { DateGlue.plain(it).contains("asks before everything") }
        if (asks != 1) fail("$name: \"asks before everything\" shows $asks times while paused")
        // Walk-through 2026-11-15 A12 ("autonomy by-hand = one"): the shot was One's opening screen; it is taken again
        // while paused, the one state no other shot shows (Ask first at the end returns it to a fresh install's page).
        ScreenShots.reshootAfterHand(compose, "autonomy", "cover-dark-by-hand")
        choose(AutonomyChoiceRules.pauseRow(true).spoken, CallChoiceRules.OFF_LABEL)
        until { !core.autonomyView.value.paused }
        if (core.autonomyView.value.paused) fail("$name: Off left it paused")

        // Add a task's row → Ask first.
        val addTask = core.autonomyView.value.sections.flatMap { it.rows }.first { it.key == TrustKind.ADD_TASK.key }
        choose(AutonomyChoiceRules.spoken(addTask), AutonomyRules.ASK_FIRST)
        until { core.autonomyView.value.summary == AutonomyRules.onItsOwnLine(3) }
        if (core.autonomyView.value.summary != AutonomyRules.onItsOwnLine(3)) fail("$name: Ask first left a kind trusted (${core.autonomyView.value.summary})")

        // A14 (g17 5): back to counting, Add a task's row still opens; Keep asking turns down the offer for it.
        val counting = core.autonomyView.value.sections.flatMap { it.rows }.first { it.key == TrustKind.ADD_TASK.key }
        if (counting.action != AutonomyRules.KEEP_ASKING) fail("$name: a counting row offers ${counting.action}")
        choose(AutonomyChoiceRules.spoken(counting), AutonomyChoiceRules.KEEP_ASKING)
        fun addTaskLine() = core.autonomyView.value.sections.flatMap { it.rows }.first { it.key == TrustKind.ADD_TASK.key }.line
        // Week 10 A3 (g19 1): Add what you ask for is lit, so Add a task's line says it covers what Obi suggests.
        val declined = AutonomyRules.suggested(AutonomyRules.DECLINED_LINE)
        until { addTaskLine() == declined }
        if (addTaskLine() != declined) fail("$name: Keep asking left \"${addTaskLine()}\"")
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun speakCoverEmpty() { speak("cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun speakCoverOne() { speak("cover-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun speakCoverMany() { speak("cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun speakCoverManyLight() { speak("cover-light-many", Fill.MANY, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun speakInnerMany() { speak("inner-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun speakByHand() { speakByHand(speak("cover-dark-by-hand", Fill.EMPTY)) }

    @Test @Config(qualifiers = ScreenShots.COVER) fun autonomyCoverEmpty() { autonomy("cover-dark-empty", Fill.EMPTY, cover = true) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun autonomyCoverOne() { autonomy("cover-dark-one", Fill.ONE, cover = true) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun autonomyCoverMany() { autonomy("cover-dark-many", Fill.MANY, cover = true) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun autonomyCoverManyLight() { autonomy("cover-light-many", Fill.MANY, cover = true, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun autonomyInnerMany() { autonomy("inner-dark-many", Fill.MANY, cover = false) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun autonomyByHand() { autonomyByHand(autonomy("cover-dark-by-hand", Fill.ONE, cover = true)) }
}
