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
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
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
import os.meka.android.ask.LitGoldKey
import os.meka.android.ask.PROTECTED_TODAY_TAG
import os.meka.android.ask.ProtectedTimePane
import os.meka.android.notify.NOTIFY_CHOICE_ROW_TAG
import os.meka.android.notify.NOTIFY_CHOICE_SHEET_TAG
import os.meka.android.notify.NOTIFY_CHOICE_UNDER_TAG
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.core.domain.EntityTypes
import os.meka.core.domain.LifePageRules
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.MailNeedsRules
import os.meka.core.domain.ProtectedChoiceRules
import os.meka.core.domain.ProtectedMailRules
import os.meka.core.domain.ProtectedPageRules
import os.meka.core.domain.ProtectedRules
import os.meka.core.facade.MekaCore
import os.meka.core.sync.HlcClock
import os.meka.core.sync.InMemoryReplicaStore
import os.meka.core.sync.InMemoryServerOpStore
import os.meka.core.sync.Op
import os.meka.core.sync.PullRequest
import os.meka.core.sync.PushRequest
import os.meka.core.sync.SyncService
import os.meka.core.sync.SyncTransport
import kotlin.random.Random
import kotlin.test.fail

/**
 * The quality gate, slice 49 (build plan: "the rest of Ask's places' shots", Protected time first): Ask → More →
 * Protected time off, with evenings from 19:00, and with evenings and weekends protected and tonight lifted just this
 * once, each on the Fold's cover and inner screens, Dark (and the full one in Light). Saved under `protected/` and read
 * for nonsense, cut lines, broken words, split dates, times and numbers, the pane's own lines leaving a word alone or
 * starting a line with a dot, each choice row's value on one line, and every
 * button answering a 48 dp touch. Walk-through week 5, A17: no open chip rows; each choice is a row opening a sheet. By
 * hand: Evenings from → 19:30 moves the evening and closes the sheet; Work mail → Shows as it comes and back; Open tonight, just this once lifts tonight and says
 * so, and Undo puts it back. Week 8, A15: the help is behind the title's ⓘ, today's line and its button are one card, the
 * held mail's line is in Work mail's, and only "Protect tonight again" is gold. Invented data only (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class ProtectedTimeScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private var now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London

    private companion object {
        const val SETTLE_MS = 3_000L
        const val HOUR = 3_600_000L
        /** Words only the title's ⓘ says ([ProtectedPageRules.info]). */
        const val HELP_WORDS = "never put a task into"
        const val MAIL_HELP_WORDS = "Security alerts"
    }

    /** HELD: evenings from 19:00, three hours later (20:15), with a business email waiting. */
    private enum class Fill { EMPTY, ONE, MANY, HELD }

    private class Server(val service: SyncService) : SyncTransport {
        override suspend fun push(request: PushRequest) = service.push(request)
        override suspend fun pull(request: PullRequest) = service.pull(request)
    }

    private val serverOps = InMemoryServerOpStore()

    private fun businessEmail() {
        val clock = HlcClock("server", { now })
        val fields = MailNeedsRules.serverFields("Business", "Sam Taylor", null, "Invoice question", "Hello", now - HOUR, 1)
        fields.entries.forEachIndexed { i, (f, v) ->
            serverOps.append(Op("srv$i", "hh", EntityTypes.MAIL_ITEM, MailNeedsRules.itemId("acc1", "m1"), f, v, clock.now(), emptyList(), "server"))
        }
    }

    private fun core(): MekaCore = MekaCore(
        householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = Server(SyncService(serverOps)),
        secureRandom = Random(49), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    private suspend fun fill(core: MekaCore, fill: Fill) {
        when (fill) {
            Fill.EMPTY -> Unit
            Fill.ONE -> core.setProtectedTime(true, 19 * 60, false)
            Fill.MANY -> {
                core.setProtectedTime(true, 19 * 60, true)
                core.setProtectedOpenToday(true)
            }
            Fill.HELD -> {
                businessEmail()
                core.setProtectedTime(true, 19 * 60, false)
                core.syncNow()
            }
        }
    }

    /** Runs the main looper and the frames by turns (a tap's change reaches the recomposer through the looper). */
    private fun turns(ms: Long = SETTLE_MS) {
        repeat((ms / 100).toInt()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
    }

    /** Waits (core thread, looper and frames by turns) until [done] holds, then lets the screen settle. */
    private fun until(done: () -> Boolean) {
        repeat(40) {
            if (done()) return@repeat
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
        }
        turns()
    }

    /**
     * [text] is on screen (as the pane draws it). The hand test waits for the words as well as the core's state: the
     * pane's line comes back from the core thread a moment after the state changes, so waiting on the state alone
     * raced it (CI run 1153).
     */
    private fun onScreen(text: String): Boolean = ScreenShots.texts(compose).any { it.contains(text) }

    /**
     * Week 9, A10 (g18 5: 8 dp over today's card, 24 dp under it): the summary, today's card (when shown) and the choice
     * rows sit [ProtectedPageRules.GROUP_GAP_DP] apart, the rows [ProtectedPageRules.ROW_GAP_DP] apart.
     */
    private fun assertEvenGaps(name: String, v: os.meka.core.domain.ProtectedView, spoken: List<String>) {
        val d = compose.density.density
        val summary = compose.onAllNodes(ScreenShots.plainText(LoneWordGlue.kept(v.summary)), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
            ?: fail("$name: no summary line")
        val today = compose.onAllNodesWithTag(PROTECTED_TODAY_TAG).fetchSemanticsNodes().firstOrNull()
        if ((today != null) != (v.todayLine != null)) fail("$name: today's card is ${if (today == null) "missing" else "shown with no line"}")
        val rows = spoken.map { s ->
            compose.onAllNodes(hasContentDescription(s) and hasClickAction()).fetchSemanticsNodes().firstOrNull()?.boundsInRoot
                ?: fail("$name: no row \"$s\"")
        }
        val tops = listOfNotNull(summary.boundsInRoot, today?.boundsInRoot) + rows.first()
        fun check(what: String, gap: Float, want: Int) {
            if (kotlin.math.abs(gap / d - want) > 1.5f) fail("$name: ${"%.1f".format(gap / d)} dp $what, not $want dp")
        }
        tops.zipWithNext().forEachIndexed { i, (a, b) ->
            check(if (i == 0) "under the summary" else "under today's card", b.top - a.bottom, ProtectedPageRules.GROUP_GAP_DP)
        }
        rows.zipWithNext().forEach { (a, b) -> check("between choice rows", b.top - a.bottom, ProtectedPageRules.ROW_GAP_DP) }
    }

    /** Every button drawn answers a 48 dp touch (the chips were ~32 dp). */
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

    private fun pane(name: String, fill: Fill, theme: ThemeChoice = ThemeChoice.DARK, shoot: Boolean = true): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        if (fill == Fill.HELD) now += 3 * HOUR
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
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) { ProtectedTimePane(core, onClose = {}) }
            }
        }
        turns()
        compose.waitForIdle()
        // Shot first, so a failing screen is still in the `fold-screens` artifact to look at.
        if (shoot) compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("protected", name))
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertNoBrokenWords(compose, name)
        // Walk-through 2026-12-01 A21: every pill, row, link and glyph on screen takes a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        ScreenShots.assertDatesWhole(compose, name)
        ScreenShots.assertClocksWhole(compose, name)
        ScreenShots.assertNumbersWhole(compose, name)
        ScreenShots.assertShows(compose, name, "Protected time")
        val v = core.protectedView.value
        val lines = listOfNotNull(v.summary, v.todayLine, v.mailLine)
        ScreenShots.assertShows(compose, name, LoneWordGlue.kept(v.summary))
        ScreenShots.assertNoLoneWords(compose, name, lines)
        ScreenShots.assertNoDotStartingALine(compose, name, lines)
        // Walk-through week 5, A17: no open chip row on the page; Evenings from, Weekends and (while on) Work mail are
        // each one row saying what's chosen.
        val radios = compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)).fetchSemanticsNodes()
        if (radios.isNotEmpty()) fail("$name: ${radios.size} open choice chips on the page; they belong in a sheet")
        val chips = listOf("Off") + ProtectedRules.FROM_CHOICES.map(ProtectedRules::fromChip) + listOf("Open", "Protected")
        chips.forEach { label ->
            if (compose.onAllNodes(hasText(label) and hasClickAction() and !hasTestTag(NOTIFY_CHOICE_ROW_TAG)).fetchSemanticsNodes().isNotEmpty()) fail("$name: a \"$label\" chip on the page")
        }
        val rows = listOfNotNull(ProtectedChoiceRules.eveningsRow(v), ProtectedChoiceRules.weekendsRow(v), if (v.on) ProtectedChoiceRules.mailRow(v) else null)
        val drawn = compose.onAllNodesWithTag(NOTIFY_CHOICE_ROW_TAG).fetchSemanticsNodes().size
        if (drawn != rows.size) fail("$name: $drawn choice rows, not ${rows.size}")
        rows.forEach { r ->
            if (compose.onAllNodes(hasContentDescription(r.spoken) and hasClickAction()).fetchSemanticsNodes().isEmpty())
                fail("$name: no row reading \"${r.title} · ${r.value}\"")
        }
        ScreenShots.assertEachOneLine(compose, name, rows.map { it.value })
        assertTouchTargets(name)
        assertEvenGaps(name, v, rows.map { it.spoken })
        // Week 8, A15: no help open on the page; today's line and its button are one card, the held mail's line is in
        // Work mail's card; one gold thing at most.
        listOf(HELP_WORDS, MAIL_HELP_WORDS).forEach { if (helpShown(it)) fail("$name: \"$it\" is open on the page; it belongs behind the ⓘ") }
        ScreenShots.assertInCard(compose, name, PROTECTED_TODAY_TAG, listOfNotNull(v.todayLine?.let(LoneWordGlue::kept), ProtectedPageRules.action(v)))
        ScreenShots.assertInCard(compose, name, NOTIFY_CHOICE_UNDER_TAG, listOfNotNull(v.mailLine?.let(LoneWordGlue::kept)))
        assertGold(name, "Protect tonight again".takeIf { fill == Fill.MANY }, quiet = "Open tonight, just this once".takeIf { v.openAction != null })
        ScreenShots.assertReadable(compose, name, emptyList(), mustShow = false)
        when (fill) {
            Fill.EMPTY -> {
                if (v.on) fail("$name: protected time is on with nothing set ($v)")
                ScreenShots.assertShows(compose, name, LoneWordGlue.kept(ProtectedRules.OFF_LINE))
            }
            Fill.ONE -> {
                if (v.todayLine != ProtectedRules.TONIGHT_LINE) fail("$name: today's line reads \"${v.todayLine}\"")
                // Week 5 A8: the button is a verb, not a status reading as the opposite of today's line.
                ScreenShots.assertShows(compose, name, "Open tonight, just this once")
                if (onScreen("Not protected tonight")) fail("$name: \"Not protected tonight\" sits under \"${v.todayLine}\"")
                ScreenShots.assertShows(compose, name, ProtectedMailRules.ON)
                ScreenShots.assertShows(compose, name, "19:00")
                // Week 9 A9 (g18 4): "19:00" is said once, by the Evenings from row, not by the header and today's card too.
                val times = ScreenShots.texts(compose).count { it.contains("19:00") }
                if (times != 1) fail("$name: \"19:00\" is said $times times")
            }
            Fill.MANY -> {
                if (!v.openToday) fail("$name: tonight isn't lifted ($v)")
                ScreenShots.assertShows(compose, name, "Protect tonight again")
                ScreenShots.assertShows(compose, name, LoneWordGlue.kept(ProtectedRules.Lifted.EVENING.line))
                // Week 10 A3 (g21 4): the Work mail row agrees with tonight's card, never "Waits till morning" under it.
                if (v.holdMail) ScreenShots.assertShows(compose, name, ProtectedChoiceRules.OPEN_TONIGHT)
                if (onScreen(ProtectedMailRules.ON)) fail("$name: \"${ProtectedMailRules.ON}\" sits under tonight's open card")
            }
            Fill.HELD -> {
                if (v.mailLine != "Held now · 1 business email till tomorrow 07:00") fail("$name: the held mail's line reads \"${v.mailLine}\"")
            }
        }
        return core
    }

    private fun helpShown(words: String) =
        compose.onAllNodes(ScreenShots.plainText(words, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /** Week 8, A15 ([ProtectedPageRules]): [gold] is the page's one gold thing (null: nothing is); Close and [quiet] are in ink. */
    private fun assertGold(name: String, gold: String?, quiet: String? = null) {
        fun marked(on: Boolean, m: SemanticsMatcher? = null): Int {
            val lit = SemanticsMatcher.expectValue(LitGoldKey, on)
            return compose.onAllNodes(if (m == null) lit else lit and m, useUnmergedTree = true).fetchSemanticsNodes().size
        }
        val want = if (gold == null) 0 else 1
        if (marked(true) != want) fail("$name: ${marked(true)} gold things, not $want")
        if (gold != null && marked(true, hasAnyDescendant(hasText(gold))) != 1) fail("$name: the gold thing isn't \"$gold\"")
        if (quiet != null && marked(false, hasAnyDescendant(hasText(quiet))) != 1) fail("$name: \"$quiet\" isn't in ink")
        if (marked(false, hasText("Close")) != 1) fail("$name: Close isn't in ink")
    }

    /** Works by hand (week 8, A15): the ⓘ opens the help, true to the settings, and folds it away. */
    private fun helpByHand() {
        val name = "cover-dark-help"
        val core = pane(name, Fill.ONE, shoot = false)
        fun tapInfo() {
            compose.onAllNodes(hasContentDescription(LifePageRules.INFO_LABEL) and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
            turns()
        }
        val info = ProtectedPageRules.info(core.protectedView.value)
        tapInfo()
        if (!helpShown(info)) fail("$name: the ⓘ didn't open the help")
        if (!helpShown(MAIL_HELP_WORDS)) fail("$name: the help doesn't say which mail waits")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("protected", name))
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertClocksWhole(compose, name)
        ScreenShots.assertNoLoneWords(compose, name, listOf(info))
        tapInfo()
        if (helpShown(HELP_WORDS)) fail("$name: the ⓘ left the help open")
    }

    /**
     * Works by hand: 19:30 moves the evening (the summary follows); Open tonight, just this once lifts tonight and says
     * what changed; Protect tonight again puts it back. Walk-through week 9, A6 (g18 2): the one by-hand shot carried two
     * changes at once (19:30 and tonight opened); each change now has its own shot, the evening put back before tonight
     * is opened, so every shot differs from the page it came from by one tap.
     */
    private fun byHand(core: MekaCore) {
        val name = "protected-by-hand"
        fun tap(desc: String) {
            val n = compose.onAllNodes(hasContentDescription(desc) and hasClickAction())
            if (n.fetchSemanticsNodes().isEmpty()) fail("$name: no \"$desc\" to tap")
            n[0].performSemanticsAction(SemanticsActions.OnClick)
        }
        fun sheetOpen() = compose.onAllNodesWithTag(NOTIFY_CHOICE_SHEET_TAG).fetchSemanticsNodes().isNotEmpty()
        val start = core.protectedView.value.fromMin
        if (start == 19 * 60 + 30) fail("$name: the fixture's evening already starts at 19:30, so the tap changes nothing")

        // A17: Evenings from opens its sheet; 19:30 saves and closes it.
        tap(ProtectedChoiceRules.eveningsRow(core.protectedView.value).spoken)
        until { sheetOpen() }
        if (!sheetOpen()) fail("$name: Evenings from didn't open its sheet")
        tap(ProtectedChoiceRules.eveningsSheet(core.protectedView.value).choices.first { it.label == "19:30" }.spoken)
        // The sheet first: while its window is up there are two roots, and reading the screen's words needs one.
        // Week 9 A9: the Evenings from row says the new time (the header no longer names it).
        until { core.protectedView.value.fromMin == 19 * 60 + 30 && !sheetOpen() && onScreen("19:30") }
        if (core.protectedView.value.fromMin != 19 * 60 + 30) fail("$name: 19:30 left the evening at ${core.protectedView.value.fromMin}")
        if (sheetOpen()) fail("$name: the sheet stayed open after a choice")

        // Work mail: Shows as it comes, then back to Waits till morning.
        tap(ProtectedChoiceRules.mailRow(core.protectedView.value).spoken)
        until { sheetOpen() }
        tap(ProtectedChoiceRules.mailSheet(core.protectedView.value).choices.first { it.name == ProtectedChoiceRules.SHOW }.spoken)
        until { !core.protectedView.value.holdMail && !sheetOpen() }
        if (core.protectedView.value.holdMail) fail("$name: Shows as it comes left work mail held")
        tap(ProtectedChoiceRules.mailRow(core.protectedView.value).spoken)
        until { sheetOpen() }
        tap(ProtectedChoiceRules.mailSheet(core.protectedView.value).choices.first { it.name == ProtectedChoiceRules.HOLD }.spoken)
        until { core.protectedView.value.holdMail && !sheetOpen() }
        if (!core.protectedView.value.holdMail) fail("$name: Waits till morning didn't come back")
        ScreenShots.assertShows(compose, name, "19:30")
        if (core.protectedView.value.openToday) fail("$name: tonight is open before Open tonight was tapped")
        // Week 9 A6 (g18 2): the first shot is the evening moved to 19:30 alone (the mail row went there and back).
        turns()
        compose.waitForIdle()
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("protected", name))

        // The evening back where it was, so tonight's shot shows that one change only.
        tap(ProtectedChoiceRules.eveningsRow(core.protectedView.value).spoken)
        until { sheetOpen() }
        tap(ProtectedChoiceRules.eveningsSheet(core.protectedView.value).choices.first { it.name == start.toString() }.spoken)
        until { core.protectedView.value.fromMin == start && !sheetOpen() && onScreen(ProtectedRules.fromChip(start)) }
        if (core.protectedView.value.fromMin != start) fail("$name: the evening didn't go back to its first time")

        val lift = compose.onAllNodes(hasText("Open tonight, just this once") and hasClickAction())
        if (lift.fetchSemanticsNodes().isEmpty()) fail("$name: no Open tonight, just this once")
        lift[0].performSemanticsAction(SemanticsActions.OnClick)
        val done = LoneWordGlue.kept(ProtectedRules.Lifted.EVENING.line)
        until { core.protectedView.value.openToday && onScreen(done) }
        if (!core.protectedView.value.openToday) fail("$name: Open tonight left tonight protected")
        ScreenShots.assertShows(compose, name, done)
        // Week 9 A2: the header names tonight while it is opened, never "nothing is planned into them" over it.
        val header = core.protectedView.value.summary
        if (!header.endsWith(", except tonight")) fail("$name: the header still says \"$header\" with tonight opened")
        ScreenShots.assertShows(compose, name, LoneWordGlue.kept(header))
        assertGold(name, "Protect tonight again")
        // Week 5 A11: a by-hand shot shows what the tap did, not the one state again; week 9 A6: one tap a shot.
        if (core.protectedView.value.fromMin != start) fail("$name: tonight's shot carries a moved evening too")
        turns()
        compose.waitForIdle()
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("protected", "$name-tonight"))

        val undo = compose.onAllNodes(hasText("Protect tonight again") and hasClickAction())
        if (undo.fetchSemanticsNodes().isEmpty()) fail("$name: no Undo once tonight is lifted")
        undo[0].performSemanticsAction(SemanticsActions.OnClick)
        until { !core.protectedView.value.openToday && onScreen("Open tonight, just this once") }
        if (core.protectedView.value.openToday) fail("$name: Undo left tonight lifted")
        if (core.protectedView.value.summary.contains("except")) fail("$name: the header kept \"except tonight\" after Undo")
        ScreenShots.assertShows(compose, name, "Open tonight, just this once")
        assertGold(name, null, quiet = "Open tonight, just this once")
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun coverEmpty() { pane("cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverOne() { pane("cover-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverMany() { pane("cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverManyLight() { pane("cover-light-many", Fill.MANY, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverHeld() { pane("cover-dark-held", Fill.HELD) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun help() { helpByHand() }
    @Test @Config(qualifiers = ScreenShots.INNER) fun innerEmpty() { pane("inner-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun innerMany() { pane("inner-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun byHand() { byHand(pane("cover-dark-by-hand", Fill.ONE, shoot = false)) }
}
