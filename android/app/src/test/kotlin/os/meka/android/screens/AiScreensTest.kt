package os.meka.android.screens

import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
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
import os.meka.android.ask.AiSpendRow
import os.meka.android.ask.AI_INFO_TAG
import os.meka.android.ask.AI_ROW_TAG
import os.meka.android.ask.AI_SPEND_TAG
import os.meka.android.ask.SettingsBoxCard
import os.meka.android.ask.SettingsClose
import os.meka.android.ask.SettingsTitle
import androidx.compose.foundation.layout.Arrangement
import os.meka.android.shell.MoreItem
import os.meka.core.domain.SettingsBox
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.core.domain.AiFeature
import os.meka.core.domain.AiMonthUse
import os.meka.core.domain.AiSpendRules
import os.meka.core.domain.AiStatusView
import os.meka.core.domain.AskRules
import os.meka.core.domain.DateGlue
import kotlin.test.fail

/**
 * The quality gate, slice 60 (build plan: "the rest of Ask's places' shots", AI): Ask → Settings → Navilife's AI drawn
 * from invented statuses: not connected (the row and what each AI feature does until it is), on with this month's
 * spend unfolded by feature, and Anthropic refusing the key (the long lit line, eight fallbacks and seven spend rows
 * unfolded), on the Fold's cover and inner screens, Dark (and On in Light). Saved under `ai/` and read for nonsense,
 * cut lines, broken words, split numbers, a grey line leaving a word alone or starting a line with a dot, and each
 * spend row's label and cost on one line. By hand: a tap on the row unfolds the month by feature and a second folds
 * it; a row with nothing metered isn't a button.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class AiScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private companion object {
        const val SETTLE_MS = 3_000L

        /** Walk-through A19 (g5a 5): the server's day rate, £0.79 a dollar, so the AI's spend is in pounds like Live's. */
        const val RATE = 790_000L
    }

    private enum class Fill { EMPTY, ONE, MANY }

    private val month = listOf(
        AiMonthUse("ask.talk", 120, 120), AiMonthUse("mail.triage", 340, 85), AiMonthUse("voice.polly", 412, 31),
        AiMonthUse("ask", 18, 9), AiMonthUse("ask.brief", 23, 14), AiMonthUse("extract.message", 96, 22),
        AiMonthUse("extract.callscam", 4, 0), AiMonthUse("handle.share", 1, 1),
    )

    /**
     * Found and fixing week 5, A19 (g5a 6): Many's month split only $2.82 of $18.30 by feature, so one long bar said
     * "Not split by feature $15.48". A busy month's features now carry most of it, the rest a small last row ($1.94).
     */
    private val monthMany = listOf(
        AiMonthUse("ask.talk", 620, 620), AiMonthUse("mail.triage", 1_640, 410), AiMonthUse("voice.polly", 2_400, 180),
        AiMonthUse("ask", 280, 140), AiMonthUse("ask.brief", 266, 160), AiMonthUse("extract.message", 391, 90),
        AiMonthUse("extract.callscam", 300, 30), AiMonthUse("handle.share", 6, 6),
    )

    /**
     * Found and fixing week 7, A12 (g9 3): One said "Talk 120 calls · 95p", Many "Talk 120 calls · £4.90", the same
     * calls at five times the price. A busier month is more calls at the same price each, so Many's counts grow with
     * its cost; this fails a feature whose price per call differs between the two shots by more than half again.
     */
    @Test fun oneAndManyPriceACallAlike() {
        month.filter { it.cents > 0 }.forEach { one ->
            val many = monthMany.single { it.feature == one.feature }
            val ratio = (many.cents.toDouble() / many.calls) / (one.cents.toDouble() / one.calls)
            if (ratio !in (2.0 / 3)..1.5) fail("${one.feature}: One prices a call at ${one.cents}/${one.calls}¢, Many at ${many.cents}/${many.calls}¢")
        }
    }

    private fun status(fill: Fill): AiStatusView = when (fill) {
        Fill.EMPTY -> AskRules.STATUS_NOT_CONNECTED
        Fill.ONE -> AskRules.statusView("on", null, spentCents = 205, budgetCents = 2_000, level = "ok", month = month.take(2), keyRefused = false, gbpPerUsdMicros = RATE)
        Fill.MANY -> AskRules.statusView("on", null, spentCents = 1_830, budgetCents = 2_000, level = "alert", month = monthMany, keyRefused = true, gbpPerUsdMicros = RATE)
    }

    private fun turns(ms: Long = SETTLE_MS) {
        repeat((ms / 100).toInt()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
    }

    private fun onScreen(text: String): Boolean = ScreenShots.texts(compose).any { DateGlue.plain(it).contains(text) }

    /** The AI row's own line: a button only when there's spend to unfold (the Obi box's header is a button too). */
    private fun rowIsButton(): Boolean =
        compose.onAllNodes(hasTestTag(AI_ROW_TAG) and hasClickAction()).fetchSemanticsNodes().isNotEmpty()

    private fun tapRow() {
        if (!rowIsButton()) fail("the AI row isn't a button with spend to show")
        compose.onNodeWithTag(AI_ROW_TAG).performSemanticsAction(SemanticsActions.OnClick)
        turns()
    }

    private fun infoShows(): Boolean = compose.onAllNodes(hasTestTag(AI_INFO_TAG)).fetchSemanticsNodes().isNotEmpty()

    private fun tapInfo() {
        compose.onNodeWithTag(AI_INFO_TAG).performSemanticsAction(SemanticsActions.OnClick)
        turns()
    }

    private fun draw(theme: ThemeChoice, ai: AiStatusView) {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    // Walk-through A15: the row scrolls as it does in Settings, so Many's last rows can be shot.
                    // Found and fixing week 5, A19 (g5a 9): drawn alone, the row read as a page with no title or Close.
                    // It is a row in Settings' Obi box, so it is shot there, under the box's title, as Ask draws it.
                    // Found and fixing week 6, A18 (g5a 2): under the Settings page's own Close and title, as the
                    // page draws them, so the shot isn't a bare Obi box with no title or way back.
                    Column(Modifier.verticalScroll(rememberScrollState()).padding(MekaSpace.gutter),
                        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                        SettingsClose {}
                        SettingsTitle()
                        SettingsBoxCard(SettingsBox.OBI, listOf(MoreItem.AI), open = true, onToggle = {}) {
                            AiSpendRow(ai, inBox = true)
                        }
                    }
                }
            }
        }
        turns()
        compose.waitForIdle()
    }

    private fun pane(name: String, fill: Fill, theme: ThemeChoice = ThemeChoice.DARK) {
        val ai = status(fill)
        draw(theme, ai)
        if (ai.spend.isNotEmpty()) tapRow()
        // Week 8, A15 (g9a 12): what still works is help, closed behind the row's ⓘ, which is there only while it can't answer.
        if (infoShows() != ai.fallbacks.isNotEmpty()) fail("$name: the ⓘ shows ${infoShows()} with ${ai.fallbacks.size} fallbacks")
        if (ai.fallbacks.isNotEmpty()) {
            if (onScreen(ai.fallbackHeading!!) || onScreen(ai.fallbacks.first().detail)) fail("$name: what still works is open before the ⓘ is tapped")
            compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("ai", "$name-closed"))
            tapInfo()
        }
        // Shot first, so a failing screen is still in the `fold-screens` artifact to look at.
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("ai", name))
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertNoBrokenWords(compose, name)
        // Walk-through 2026-12-01 A21: every pill, row, link and glyph on screen takes a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        ScreenShots.assertNumbersWhole(compose, name)
        if (!onScreen("Navilife's AI")) fail("$name: the row has no title")
        if (!onScreen(SettingsBox.OBI.title)) fail("$name: the row isn't shown in its Settings box")
        // Week 6, A18 (g5a 2): the page's way back and title are on screen, and no developer steps.
        if (!onScreen("Close") || !onScreen(MoreItem.SETTINGS.label)) fail("$name: no Close or Settings title over the row")
        listOf("Secrets Manager", "Console").forEach { if (onScreen(it)) fail("$name: developer text \"$it\" on the page") }
        if (!onScreen(ai.line)) fail("$name: its line \"${ai.line}\" isn't on screen")
        // Walk-through A19 (g5a 5): one currency for the AI, pounds, as Obi's voice Live says its month.
        if (ScreenShots.texts(compose).any { '$' in it }) fail("$name: an amount is still in dollars")
        val lines = listOfNotNull(ai.line, ai.fallbackHeading, ai.spendHeading) + ai.fallbacks.map { it.detail }
        ScreenShots.assertNoLoneWords(compose, name, lines)
        ScreenShots.assertNoDotStartingALine(compose, name, lines)
        ScreenShots.assertEachOneLine(compose, name, ai.spend.map { it.detail } + ai.spend.map { it.label } + ai.fallbacks.map { it.label })
        ScreenShots.assertReadable(compose, name, emptyList(), mustShow = false)
        // Walk-through A19: the open card's mark is the drawn fold chevron (up once open), never a turned "›".
        // Week 9, A14 (g15 8): the Obi box's own mark is the same drawn chevron, never a turned caption "›" (a tiny "˅").
        val marks = ScreenShots.assertDrawnMarks(compose, name)
        if (ai.spend.isNotEmpty() && marks != 2) fail("$name: the Obi box and the open card should each draw one fold chevron, found $marks")
        if (ai.spend.isEmpty() && marks != 1) fail("$name: only the Obi box should draw a chevron (nothing to unfold in the row), found $marks")
        if (ScreenShots.texts(compose).any { it.trim() == "›" }) fail("$name: a bare › glyph still stands in for a fold mark")
        val bare = compose.onAllNodes(hasText("›", substring = true) and hasAnyAncestor(hasTestTag(AI_SPEND_TAG)), useUnmergedTree = true)
        if (bare.fetchSemanticsNodes().isNotEmpty()) fail("$name: a bare › glyph is still drawn in the AI row")
        when (fill) {
            Fill.EMPTY -> {
                if (!onScreen("Until then")) fail("$name: doesn't say what works until it's connected")
                // Found and fixing week 4, A16: "this device is connected" is said once, in the line above.
                val said = ScreenShots.texts(compose).count { "this device is connected" in DateGlue.plain(it) }
                if (said != 1) fail("$name: \"this device is connected\" is said $said times")
                AiFeature.entries.forEach { if (!onScreen(it.label)) fail("$name: ${it.label}'s fallback isn't listed") }
                if (rowIsButton()) fail("$name: the row is a button with nothing to unfold")
            }
            Fill.ONE -> {
                if (!onScreen("On · £1.62 of £15.80 this month")) fail("$name: the line doesn't read the month's spend in pounds")
                if (!onScreen("This month by feature")) fail("$name: the month by feature doesn't open")
                // Found and fixing week 4, A16: the line above says £1.62; the heading doesn't say it again.
                if (onScreen("£1.62 in all")) fail("$name: the month's spend is said twice")
                if (!onScreen("Talk")) fail("$name: Talk's row isn't shown")
                if (onScreen("While it's off")) fail("$name: fallbacks listed while the AI answers")
            }
            Fill.MANY -> {
                if (!onScreen("its key stopped working")) fail("$name: the refused key isn't said")
                // Week 6, A18 (g5a 2): the month keeps its cap when the line over it doesn't say it.
                if (!onScreen("£14.46 of £15.80")) fail("$name: the month's spend lost its cap")
                if (!onScreen("Until it answers again")) fail("$name: what still works isn't headed")
                AiSpendRules.lines(monthMany, 1_830, RATE).forEach { if (!onScreen(it.detail)) fail("$name: \"${it.label} · ${it.detail}\" isn't shown") }
                if (!onScreen("2,400 clips")) fail("$name: Voice isn't counted in clips")
                // Walk-through A5: the rows add up to "$18.30 in all", the rest on its own row.
                val unsplit = AiSpendRules.lines(monthMany, 1_830, RATE).last()
                if (unsplit.label != AiSpendRules.UNSPLIT || !onScreen(AiSpendRules.UNSPLIT) || !onScreen(unsplit.detail)) fail("$name: the spend not split by feature isn't its own row")
                if (onScreen("\$15.48")) fail("$name: most of the month is still not split by feature")
                // Walk-through A15: Many's shot stopped above its last row; the end of the list gets its own shot.
                val last = ai.spend.lastOrNull()?.label ?: ai.fallbacks.last().label
                ScreenShots.shootBelow(compose, "ai", name, last, settle = { turns(1_000) })
            }
        }
    }

    /** Works by hand: the row unfolds the month by feature, says so to TalkBack, and folds it again. */
    private fun byHand() {
        val name = "ai-by-hand"
        draw(ThemeChoice.DARK, status(Fill.ONE))
        if (onScreen("This month by feature")) fail("$name: the month by feature is open before a tap")
        tapRow()
        if (!onScreen("This month by feature")) fail("$name: a tap didn't unfold the month by feature")
        val state = compose.onNodeWithTag(AI_ROW_TAG).fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription)
        if (state != "expanded") fail("$name: TalkBack hears \"$state\" once open")
        tapRow()
        if (onScreen("This month by feature")) fail("$name: a second tap didn't fold it")
    }

    /** Works by hand (week 8, A15): the ⓘ opens what still works, says so to TalkBack, and folds it away. */
    private fun infoByHand() {
        val name = "ai-info-by-hand"
        val ai = status(Fill.EMPTY)
        draw(ThemeChoice.DARK, ai)
        fun state() = compose.onNodeWithTag(AI_INFO_TAG).fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription)
        if (state() != "Hidden") fail("$name: TalkBack hears \"${state()}\" while closed")
        tapInfo()
        if (state() != "Shown" || !onScreen(ai.fallbackHeading!!)) fail("$name: the ⓘ didn't open what still works")
        tapInfo()
        if (state() != "Hidden" || onScreen(ai.fallbackHeading!!)) fail("$name: a second tap didn't fold it")
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun coverEmpty() { pane("cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverOne() { pane("cover-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverOneLight() { pane("cover-light-one", Fill.ONE, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverMany() { pane("cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun innerOne() { pane("inner-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun innerMany() { pane("inner-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun byHandTest() { byHand() }
    @Test @Config(qualifiers = ScreenShots.COVER) fun infoByHandTest() { infoByHand() }
}
