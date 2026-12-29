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
import androidx.compose.ui.test.hasAnyAncestor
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
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.android.notify.NOTIFY_CHOICE_ROW_TAG
import os.meka.android.notify.NOTIFY_CHOICE_SHEET_TAG
import os.meka.android.notify.NOTIFY_CHOICE_UNDER_TAG
import os.meka.android.notify.NotificationsPane
import os.meka.core.domain.DateGlue
import os.meka.core.domain.DeviceAlerts
import os.meka.core.domain.NoticeSource
import os.meka.core.domain.NoticeTier
import os.meka.core.domain.NotificationSettings
import os.meka.core.domain.NotificationsPageRules
import os.meka.core.domain.LifePageRules
import os.meka.core.domain.NotifyRules
import os.meka.core.domain.CallChoiceRules
import os.meka.core.domain.NotifyQuietChoiceRules
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore
import kotlin.random.Random
import kotlin.test.fail

/**
 * The quality gate, slice 57 (build plan: "the rest of Ask's places' shots", Notifications): Ask → More →
 * Notifications with nothing set (no quiet hours, no digests), as it comes (quiet 22:00–07:00, both digests) and set
 * up (quiet hours on at the same 22:00–07:00, three kinds of notice lowered), each on the Fold's cover and inner screens, Dark (and the
 * set-up one in Light). Saved under `notifications/` and read for nonsense, cut lines, broken words, split times and
 * numbers, the pane's lines leaving a word alone or starting a line with a dot, every chip whole on one line and inside
 * the pane (they used to scroll off the cover screen's edge), and every chip, switch and − / + answering a 48 dp touch.
 * By hand: quiet hours on, Until 15 minutes later, the midday digest off, a kind of notice moved to Digest from its
 * row's sheet, and This phone to Digests only and back (walk-through week 5, A17: rows opening sheets, no open chips).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class NotificationsScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London

    private companion object {
        const val SETTLE_MS = 3_000L
        /** Words only the title's ⓘ says ([NotificationsPageRules.info]). */
        const val HELP_WORDS = "On a kind's row"
    }

    private enum class Fill { EMPTY, ONE, MANY }

    private fun core(): MekaCore = MekaCore(
        householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
        secureRandom = Random(57), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    private suspend fun fill(core: MekaCore, fill: Fill) {
        when (fill) {
            // Walk-through 2026-12-27 A8 (g16 11): quiet hours read three ways across the siblings (21:30–06:45 on many,
            // 22:00–07:00 as it comes, 22:00–07:15 by hand). They are 22:00–07:00 in every shot that shows them: many keeps
            // them, and by hand starts from them off at 22:00–06:45, so its one + lands on 22:00–07:00.
            Fill.EMPTY -> {
                core.setQuietHours(false, 22 * 60, 6 * 60 + 45)
                core.setDigest(NotificationSettings.MIDDAY, false)
                core.setDigest(NotificationSettings.EVENING, false)
            }
            // Walk-through 2026-11-08 A23: one and many each have things waiting for the evening digest, so the line under
            // the title says what the state holds ("1 thing so far", "3 things so far" or more); both used to read "nothing yet".
            Fill.ONE -> core.addPromise("Send Jo the photos", ShotLife.sender("Jo"), 0)
            Fill.MANY -> {
                core.addPromise("Send Jo the photos", ShotLife.sender("Jo"), 0)
                core.addWaiting("Quote for the boiler", "Riley", 0)
                core.addPromise("Return the drill", ShotLife.sender("Kim"), 0)
                core.setQuietHours(true, 22 * 60, 7 * 60)
                core.setNoticeTier(NoticeSource.BRIEF, NoticeTier.DIGEST)
                core.setNoticeTier(NoticeSource.WEEKLY_REVIEW, NoticeTier.SILENT)
                core.setNoticeTier(NoticeSource.BINS, NoticeTier.DIGEST)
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

    /** [text] is on screen as the pane draws it (glued words read plain). */
    private fun onScreen(text: String): Boolean = ScreenShots.texts(compose).any { DateGlue.plain(it).contains(text) }

    /** Every button, chip and switch drawn answers a 48 dp touch (the chips were ~32 dp, the switch rows ~36). */
    private fun assertTouchTargets(name: String) {
        val roles = listOf(Role.Button, Role.RadioButton, Role.Switch)
        val small = roles.flatMap { role ->
            compose.onAllNodes(hasClickAction() and SemanticsMatcher.expectValue(SemanticsProperties.Role, role)).fetchSemanticsNodes()
        }
            .filter { it.size.height / compose.density.density < 47.5f }
            .map { n ->
                val label = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
                    ?: n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: "?"
                "\"$label\" ${(n.size.width / compose.density.density).toInt()}×${(n.size.height / compose.density.density).toInt()} dp"
            }
        if (small.isNotEmpty()) fail("$name: buttons under 48 dp to tap:\n" + small.joinToString("\n") { "- $it" })
    }

    /** Every chip drawn sits inside the pane's width (they wrap; on the cover screen they scrolled off the edge). */
    private fun assertChipsInView(name: String, labels: Set<String>) {
        val pane = compose.onNodeWithTag("notifications-pane").fetchSemanticsNode().boundsInRoot
        labels.forEach { label ->
            compose.onAllNodes(hasText(label) and hasClickAction()).fetchSemanticsNodes().forEach { n ->
                val right = n.positionInRoot.x + n.size.width
                if (n.positionInRoot.x < pane.left - 1f || right > pane.right + 1f) {
                    fail("$name: \"$label\" sits outside the pane (${n.positionInRoot.x / compose.density.density}–${right / compose.density.density} dp)")
                }
            }
        }
    }

    private fun pane(name: String, fill: Fill, theme: ThemeChoice = ThemeChoice.DARK, allowed: Boolean = false): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        // Walk-through week 6, A13: one shot with notifications allowed, so Send a test is seen where it can work.
        if (allowed) org.robolectric.Shadows.shadowOf(context).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        ThemeChoice.save(context, theme)
        context.governor.setDevice(DeviceAlerts.ALL)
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
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) { NotificationsPane(core, onClose = {}) }
            }
        }
        turns()
        compose.waitForIdle()
        // Shot first, so a failing screen is still in the `fold-screens` artifact to look at.
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("notifications", name))
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertDatesWhole(compose, name)
        ScreenShots.assertClocksWhole(compose, name)
        ScreenShots.assertNumbersWhole(compose, name)
        ScreenShots.assertShows(compose, name, "Notifications")
        // Walk-through 2026-12-01 A21: every pill, row, link and glyph on screen takes a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        val p = core.notificationPreview.value
        val s = core.notificationSettings.value
        val lines = listOfNotNull(NotifyQuietChoiceRules.pageLine(p), p.digestLine)
        lines.forEach { if (!onScreen(it)) fail("$name: \"$it\" isn't on screen") }
        // Week 8, A15 ("three versions of the same rule"): the rule is said once, behind the ⓘ.
        listOf(p.explainLine, NotificationsPageRules.DIGEST_IS, NotificationsPageRules.kinds(s.digestsOn), HELP_WORDS)
            .forEach { if (onScreen(it)) fail("$name: \"$it\" is open on the page; it belongs behind the ⓘ") }
        // Week 10, A11 (g16 6): blocked, the Alerts card is its line and Allow with no row; allowed, the row's card.
        val alertsCardTag = if (allowed) NOTIFY_CHOICE_UNDER_TAG else os.meka.android.notify.NOTIFY_BLOCKED_CARD_TAG
        ScreenShots.assertInCard(compose, name, alertsCardTag, listOf(if (allowed) "Send a test" else "Allow notifications"))
        if (!allowed && onScreen(NotifyRules.NOT_ALLOWED)) fail("$name: \"${NotifyRules.NOT_ALLOWED}\" says blocked again over the card's line and Allow")
        assertGold(name, allowed)
        // Walk-through week 6, A17 (g5b 5): the quiet hours are said once, by their row: not under the title (only while
        // they hold, "Quiet until …"), not by a heading over the row, not by open From / Until steppers under it.
        if (!p.quietNow && onScreen(p.quietLine)) fail("$name: \"${p.quietLine}\" under the title repeats the quiet hours' row")
        if (ScreenShots.texts(compose).any { it.trim() == "QUIET HOURS" }) fail("$name: a QUIET HOURS heading repeats the row's title")
        assertNoDeadBand(name, canPostNow(), s)
        if (compose.onAllNodes(hasContentDescription("Until 15 minutes later")).fetchSemanticsNodes().isNotEmpty())
            fail("$name: quiet hours' From / Until are open on the page; they belong in the row's sheet")
        if (onScreen(NotifyRules.quietNote(s.digestsOn))) fail("$name: what quiet hours hold back is said under the row as well as in the sheet")
        // Found and fixing week 5 (A8): the page agrees with Health and with itself.
        val ctx = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>()
        val canPost = os.meka.android.work.WorkAlerts.canPost(ctx)
        if (canPost != allowed) fail("$name: notifications allowed is $canPost, the shot meant $allowed")
        NotificationsPageRules.offCardLine(canPost, false, mac = false)?.let {
            if (!onScreen(it)) fail("$name: notifications are off for Navilife (Health says nothing can reach you) but the page doesn't say so")
            // Week 9, A11 (g14 3): said once, as the Alerts card's line between its row and Allow, not loose in red.
            ScreenShots.assertInCard(compose, name, alertsCardTag, listOf(it))
            assertOffLineAboveAllow(name)
        }
        listOf(NotifyRules.phoneOffLine(false, false), NotifyRules.phoneOffLine(true, true)).forEach {
            if (it != null && onScreen(it)) fail("$name: the old loose sentence \"$it\" is still on the page")
        }
        // Walk-through week 6, A13 (g5b 1): blocked, Allow is the one gold action and This phone doesn't read as if
        // everything arrives; allowed, Send a test is there and Allow isn't.
        val testDrawn = compose.onAllNodes(androidx.compose.ui.test.hasText("Send a test")).fetchSemanticsNodes().isNotEmpty()
        val allowDrawn = compose.onAllNodes(androidx.compose.ui.test.hasText("Allow notifications")).fetchSemanticsNodes().isNotEmpty()
        if (!canPost && testDrawn) fail("$name: \"Send a test\" offered while nothing can reach this phone")
        if (!canPost && !allowDrawn) fail("$name: nothing can reach this phone, but there's no Allow notifications")
        if (canPost && (!testDrawn || allowDrawn)) fail("$name: allowed, but Send a test is ${if (testDrawn) "there" else "missing"} and Allow ${if (allowDrawn) "is still there" else "is gone"}")
        if (!s.quiet.enabled && p.explainLine.contains("quiet hours")) fail("$name: \"${p.explainLine}\" over No quiet hours")
        if (s.quiet.enabled && p.explainLine.contains("always come at once") && p.explainLine.contains("Decisions and urgent"))
            fail("$name: \"${p.explainLine}\" says decisions always come at once, but quiet hours hold them")
        if (s.quiet.enabled && !s.digestsOn && onScreen("wait for the next digest")) fail("$name: quiet hours promise the next digest with both digests off")
        ScreenShots.assertNoLoneWords(compose, name, lines)
        ScreenShots.assertNoDotStartingALine(compose, name, lines)
        val chips = DeviceAlerts.entries.map { it.label }.toSet() + NoticeSource.CHOICES.map { it.label }
        ScreenShots.assertEachOneLine(compose, name, chips)
        assertChipsInView(name, chips)
        assertTouchTargets(name)
        // Walk-through week 5, A17: no open chip row on the page; This phone and every kind of notice are a row saying
        // what's chosen.
        val radios = compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)).fetchSemanticsNodes()
        if (radios.isNotEmpty()) fail("$name: ${radios.size} open choice chips on the page; they belong in a sheet")
        val rows = compose.onAllNodesWithTag(NOTIFY_CHOICE_ROW_TAG).fetchSemanticsNodes()
        // Quiet hours and the two digests too: no switch rows left on the page.
        val alertsRows = if (NotificationsPageRules.alertsRowShown(canPost, false)) 1 else 0
        if (rows.size != alertsRows + 3 + NoticeSource.ADJUSTABLE.size) fail("$name: ${rows.size} choice rows, not ${if (alertsRows == 1) "This phone, " else ""}quiet hours, two digests and ${NoticeSource.ADJUSTABLE.size} kinds")
        val switches = compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)).fetchSemanticsNodes()
        if (switches.isNotEmpty()) fail("$name: ${switches.size} open switches on the page; they belong in a sheet")
        val onOff = listOf(NotifyQuietChoiceRules.quietRow(s.quiet.enabled, s.quiet.summary)) +
            listOf(NotificationSettings.MIDDAY, NotificationSettings.EVENING).map { NotifyQuietChoiceRules.digestRow(it, s.hasDigest(it)) }
        (listOfNotNull(NotifyRules.deviceRow(DeviceAlerts.ALL, allowed = canPost).takeIf { alertsRows == 1 }) + onOff + NoticeSource.ADJUSTABLE.map { NotifyRules.tierRow(s, it) }).forEach { r ->
            if (compose.onAllNodes(hasContentDescription(r.spoken) and hasClickAction()).fetchSemanticsNodes().isEmpty())
                fail("$name: no row reading \"${r.title} · ${r.value}\"")
        }
        ScreenShots.assertReadable(compose, name, emptyList(), mustShow = false)
        when (fill) {
            Fill.EMPTY -> {
                if (s.quiet.enabled || s.digestMinutes.isNotEmpty()) fail("$name: something is set ($s)")
                if (!onScreen("No digests")) fail("$name: doesn't say there are no digests")
            }
            Fill.ONE -> {
                if (!onScreen("22:00–07:00")) fail("$name: the quiet hours' row doesn't say 22:00–07:00")
                if (!onScreen("Next digest 18:00 · 1 thing so far")) fail("$name: the digest line reads \"${p.digestLine}\"")
            }
            Fill.MANY -> {
                if (!onScreen("22:00–07:00")) fail("$name: quiet hours don't read 22:00–07:00, as the other shots do")
                if (onScreen("On · 22:00–07:00")) fail("$name: the quiet hours row says On beside its own On pill")
                if (s.tierFor(NoticeSource.WEEKLY_REVIEW) != NoticeTier.SILENT) fail("$name: the weekly review wasn't lowered ($s)")
                if (!p.digestLine.endsWith("things so far") || !onScreen(p.digestLine)) fail("$name: the digest line reads \"${p.digestLine}\", not the things waiting")
            }
        }
        return core
    }

    /** Week 9, A11 (g14 3): the Alerts card reads row, why, fix: the off line sits above Allow notifications. */
    private fun assertOffLineAboveAllow(name: String) {
        val line = compose.onAllNodesWithTag(os.meka.android.notify.NOTIFY_OFF_LINE_TAG, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
            ?: fail("$name: no off line in the Alerts card")
        val allow = compose.onAllNodes(androidx.compose.ui.test.hasText("Allow notifications"), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
            ?: return
        if (line.boundsInRoot.bottom > allow.boundsInRoot.top + 0.5f) fail("$name: why nothing arrives sits under Allow notifications, not above it")
    }

    private fun canPostNow(): Boolean =
        os.meka.android.work.WorkAlerts.canPost(ApplicationProvider.getApplicationContext<android.content.Context>())

    /**
     * Week 9, A10 (g14 4): no unlabelled band between the Alerts card and quiet hours' card (the section label sits in
     * it), and a pill ending the Alerts card has the card's side padding under it, not 20 dp.
     */
    private fun assertNoDeadBand(name: String, allowed: Boolean, s: NotificationSettings) {
        val d = compose.density.density
        val alerts = NotifyRules.deviceRow(DeviceAlerts.ALL, allowed = allowed)
        val quiet = NotifyQuietChoiceRules.quietRow(s.quiet.enabled, s.quiet.summary)
        val cardTag = if (allowed) NOTIFY_CHOICE_UNDER_TAG else os.meka.android.notify.NOTIFY_BLOCKED_CARD_TAG
        val card = (if (allowed) compose.onAllNodes(hasContentDescription(alerts.spoken) and hasClickAction()).fetchSemanticsNodes().firstOrNull()
            else compose.onAllNodesWithTag(cardTag).fetchSemanticsNodes().firstOrNull())
            ?: fail("$name: no Alerts card")
        val quietCard = compose.onAllNodes(hasContentDescription(quiet.spoken) and hasClickAction()).fetchSemanticsNodes().firstOrNull()
            ?: fail("$name: no quiet hours card")
        val label = compose.onAllNodes(hasText(NotificationsPageRules.TIMING_LABEL.uppercase()), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
            ?: fail("$name: no \"${NotificationsPageRules.TIMING_LABEL.uppercase()}\" label over quiet hours")
        if (label.boundsInRoot.top < card.boundsInRoot.bottom || label.boundsInRoot.bottom > quietCard.boundsInRoot.top)
            fail("$name: the section label isn't in the gap between the Alerts card and quiet hours' card")
        val pills = compose.onAllNodes(hasTestTag("touch-pill") and hasAnyAncestor(hasTestTag(cardTag)), useUnmergedTree = true)
            .fetchSemanticsNodes()
        val last = pills.maxByOrNull { it.boundsInRoot.bottom } ?: return
        if (os.meka.android.notify.NotifyTester.run.value != null) return // what a test came to ends the card on a line
        val under = (card.boundsInRoot.bottom - last.boundsInRoot.bottom) / d
        if (kotlin.math.abs(under - NotificationsPageRules.CARD_PAD_DP) > 1.5f)
            fail("$name: ${"%.1f".format(under)} dp under the Alerts card's last pill, not its ${NotificationsPageRules.CARD_PAD_DP} dp side padding")
    }

    /** Week 8, A15: Allow notifications is the one gold thing while the system blocks Navilife, else nothing; Close and Send a test are in ink. */
    private fun assertGold(name: String, allowed: Boolean) {
        fun marked(gold: Boolean, m: SemanticsMatcher? = null): Int {
            val lit = SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, gold)
            return compose.onAllNodes(if (m == null) lit else lit and m, useUnmergedTree = true).fetchSemanticsNodes().size
        }
        val want = if (allowed) 0 else 1
        if (marked(true) != want) fail("$name: ${marked(true)} gold things, not $want")
        if (marked(true, androidx.compose.ui.test.hasAnyDescendant(hasText("Allow notifications"))) != want) fail("$name: the gold thing isn't Allow notifications")
        if (marked(false, hasText("Close")) != 1) fail("$name: Close isn't in ink")
        if (allowed && marked(false, androidx.compose.ui.test.hasAnyDescendant(hasText("Send a test"))) != 1) fail("$name: Send a test isn't in ink")
    }

    /** Works by hand (week 8, A15): the ⓘ opens the help, true to the settings, and folds it away. */
    private fun helpByHand() {
        val name = "cover-dark-help"
        val core = pane(name, Fill.ONE)
        fun tapInfo() {
            compose.onAllNodes(hasContentDescription(LifePageRules.INFO_LABEL) and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
            turns()
        }
        val info = NotificationsPageRules.info(core.notificationSettings.value, mac = false)
        tapInfo()
        if (!onScreen(info)) fail("$name: the ⓘ didn't open the help")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("notifications", name))
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertNoLoneWords(compose, name, listOf(info))
        tapInfo()
        if (onScreen(HELP_WORDS)) fail("$name: the ⓘ left the help open")
    }

    /**
     * Works by hand: quiet hours on; Until 15 minutes later; the midday digest off; Morning brief moved to Digest.
     * Walk-through week 9, A6 (g14 14): one change a shot, `cover-dark-by-hand` (quiet hours) and `cover-dark-by-hand-digest`.
     */
    private fun byHand(core: MekaCore) {
        val name = "notifications-by-hand"
        fun tap(desc: String) {
            val n = compose.onAllNodes(hasContentDescription(desc) and hasClickAction())
            if (n.fetchSemanticsNodes().isEmpty()) fail("$name: no \"$desc\" to tap")
            n[0].performSemanticsAction(SemanticsActions.OnClick)
        }
        // The page's text is read only once a sheet has closed (an open sheet is a second root).
        fun sheetClosed() = compose.onAllNodesWithTag(NOTIFY_CHOICE_SHEET_TAG).fetchSemanticsNodes().isEmpty()
        // Walk-through week 5, A17: quiet hours' row opens On · Off. Week 6, A17 (g5b 5): On saves it and the sheet stays
        // open with From and Until in it; Until 15 minutes later there, then Close, and the row says the new times.
        val q = core.notificationSettings.value.quiet
        tap(NotifyQuietChoiceRules.quietRow(q.enabled, q.summary).spoken)
        until { compose.onAllNodesWithTag(NOTIFY_CHOICE_SHEET_TAG).fetchSemanticsNodes().isNotEmpty() }
        if (compose.onAllNodesWithTag(NOTIFY_CHOICE_SHEET_TAG).fetchSemanticsNodes().isEmpty()) fail("$name: quiet hours' row didn't open its sheet")
        tap(NotifyQuietChoiceRules.quietSheet(q.enabled, core.notificationSettings.value.digestsOn).choices.first { it.name == CallChoiceRules.ON }.spoken)
        until { core.notificationSettings.value.quiet.enabled && compose.onAllNodesWithTag("notify-quiet-times").fetchSemanticsNodes().isNotEmpty() }
        if (!core.notificationSettings.value.quiet.enabled) fail("$name: On left quiet hours off")
        if (sheetClosed()) fail("$name: On closed quiet hours' sheet before From and Until could be set")
        val inSheet = hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG))
        if (compose.onAllNodes(hasContentDescription("Until 15 minutes later") and inSheet).fetchSemanticsNodes().isEmpty())
            fail("$name: quiet hours on didn't unfold From and Until in the sheet")
        compose.onNodeWithTag(NOTIFY_CHOICE_SHEET_TAG).captureRoboImage(ScreenShots.path("notifications", "cover-dark-quiet-sheet"))
        ScreenShots.assertChoiceSheetGold(compose, "cover-dark-quiet-sheet")

        tap("Until 15 minutes later")
        until { core.notificationSettings.value.quiet.endMinute == 7 * 60 }
        if (core.notificationSettings.value.quiet.endMinute != 7 * 60) fail("$name: + left Until at ${core.notificationSettings.value.quiet.endMinute}")
        compose.onAllNodes(hasText("Close") and hasClickAction() and inSheet)[0].performSemanticsAction(SemanticsActions.OnClick)
        until { sheetClosed() && onScreen("22:00–07:00") }
        if (!sheetClosed()) fail("$name: Close left quiet hours' sheet open")
        if (!onScreen("22:00–07:00")) fail("$name: the quiet hours' row doesn't say the new time, 22:00–07:00 as the other shots")

        // Digests are off in this fill: turn the midday one on, then off again.
        fun midday(on: Boolean) {
            val now = core.notificationSettings.value.hasDigest(NotificationSettings.MIDDAY)
            tap(NotifyQuietChoiceRules.digestRow(NotificationSettings.MIDDAY, now).spoken)
            until { compose.onAllNodesWithTag(NOTIFY_CHOICE_SHEET_TAG).fetchSemanticsNodes().isNotEmpty() }
            if (compose.onAllNodesWithTag(NOTIFY_CHOICE_SHEET_TAG).fetchSemanticsNodes().isEmpty()) fail("$name: the midday digest's row didn't open its sheet")
            val pick = if (on) CallChoiceRules.ON else CallChoiceRules.OFF
            tap(NotifyQuietChoiceRules.digestSheet(NotificationSettings.MIDDAY, now).choices.first { it.name == pick }.spoken)
        }
        midday(on = true)
        until { sheetClosed() && core.notificationSettings.value.hasDigest(NotificationSettings.MIDDAY) && onScreen("Next digest") }
        if (!core.notificationSettings.value.hasDigest(NotificationSettings.MIDDAY)) fail("$name: the midday digest didn't come on")
        midday(on = false)
        until { sheetClosed() && !core.notificationSettings.value.hasDigest(NotificationSettings.MIDDAY) && onScreen("No digests") }
        if (core.notificationSettings.value.hasDigest(NotificationSettings.MIDDAY)) fail("$name: the midday digest didn't go off")
        // Walk-through week 9, A6 (g14 14): the one by-hand shot carried two changes (quiet hours and a kind in Digest).
        // The first shot is quiet hours set alone (the midday digest went on and off again); then quiet hours go back
        // off, so the Digest shot shows that one change only.
        if (core.notificationSettings.value.tierFor(NoticeSource.ADJUSTABLE.first()) == NoticeTier.DIGEST)
            fail("$name: the first kind is already in Digest before its row was tapped")
        ScreenShots.reshootAfterHand(compose, "notifications", "cover-dark-by-hand")
        val set = core.notificationSettings.value.quiet
        tap(NotifyQuietChoiceRules.quietRow(set.enabled, set.summary).spoken)
        until { !sheetClosed() }
        if (sheetClosed()) fail("$name: quiet hours' row didn't open its sheet the second time")
        tap(NotifyQuietChoiceRules.quietSheet(set.enabled, core.notificationSettings.value.digestsOn).choices.first { it.name == CallChoiceRules.OFF }.spoken)
        until { !core.notificationSettings.value.quiet.enabled }
        if (!sheetClosed()) {
            val close = compose.onAllNodes(hasText("Close") and hasClickAction() and inSheet)
            if (close.fetchSemanticsNodes().isNotEmpty()) close[0].performSemanticsAction(SemanticsActions.OnClick)
        }
        until { sheetClosed() }
        if (core.notificationSettings.value.quiet.enabled) fail("$name: Off left quiet hours on")
        if (!sheetClosed()) fail("$name: quiet hours' sheet stayed open after Off")

        // The first kind listed: its row opens the sheet, Digest saves it and closes the sheet (A17: no open chips).
        val first = NoticeSource.ADJUSTABLE.first()
        tap(NotifyRules.tierRow(core.notificationSettings.value, first).spoken)
        until { compose.onAllNodesWithTag(NOTIFY_CHOICE_SHEET_TAG).fetchSemanticsNodes().isNotEmpty() }
        if (compose.onAllNodesWithTag(NOTIFY_CHOICE_SHEET_TAG).fetchSemanticsNodes().isEmpty()) fail("$name: ${first.label}'s row didn't open its sheet")
        val digest = NotifyRules.tierSheet(core.notificationSettings.value, first).choices.first { it.name == NoticeTier.DIGEST.name }
        tap(digest.spoken)
        until {
            core.notificationSettings.value.tierFor(first) == NoticeTier.DIGEST &&
                compose.onAllNodesWithTag(NOTIFY_CHOICE_SHEET_TAG).fetchSemanticsNodes().isEmpty()
        }
        if (core.notificationSettings.value.tierFor(first) != NoticeTier.DIGEST) fail("$name: Digest left ${first.label} at ${core.notificationSettings.value.tierFor(first)}")
        if (compose.onAllNodesWithTag(NOTIFY_CHOICE_SHEET_TAG).fetchSemanticsNodes().isNotEmpty()) fail("$name: the sheet stayed open after a choice")
        // Walk-through week 8, A6 (g8b 2): both digests are off here, so a Digest kind says it stays in the app.
        if (!onScreen(NotifyRules.DIGEST_OFF)) fail("$name: ${first.label}'s row doesn't say ${NotifyRules.DIGEST_OFF} with both digests off")
        if (core.notificationSettings.value.quiet.enabled) fail("$name: the Digest shot carries quiet hours too")
        ScreenShots.reshootAfterHand(compose, "notifications", "cover-dark-by-hand-digest")

        // This phone: Digests only from its sheet, then back to Everything.
        val governor = ApplicationProvider.getApplicationContext<ShotApplication>().governor
        val canPost = os.meka.android.work.WorkAlerts.canPost(ApplicationProvider.getApplicationContext<ShotApplication>())
        tap(NotifyRules.deviceRow(DeviceAlerts.ALL, allowed = canPost).spoken)
        until { compose.onAllNodesWithTag(NOTIFY_CHOICE_SHEET_TAG).fetchSemanticsNodes().isNotEmpty() }
        tap(NotifyRules.deviceSheet(DeviceAlerts.ALL, "This phone").choices.first { it.name == DeviceAlerts.DIGESTS.name }.spoken)
        until { governor.device.value == DeviceAlerts.DIGESTS && compose.onAllNodesWithTag(NOTIFY_CHOICE_SHEET_TAG).fetchSemanticsNodes().isEmpty() }
        if (governor.device.value != DeviceAlerts.DIGESTS) fail("$name: This phone's sheet left it at ${governor.device.value}")
        tap(NotifyRules.deviceRow(DeviceAlerts.DIGESTS, allowed = canPost).spoken)
        until { compose.onAllNodesWithTag(NOTIFY_CHOICE_SHEET_TAG).fetchSemanticsNodes().isNotEmpty() }
        tap(NotifyRules.deviceSheet(DeviceAlerts.DIGESTS, "This phone").choices.first { it.name == DeviceAlerts.ALL.name }.spoken)
        until { governor.device.value == DeviceAlerts.ALL && compose.onAllNodesWithTag(NOTIFY_CHOICE_SHEET_TAG).fetchSemanticsNodes().isEmpty() }
        if (governor.device.value != DeviceAlerts.ALL) fail("$name: Everything didn't come back")
        // Week 9 A6: This phone went to Digests only and back, so the page is the Digest shot's again (no third shot).
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun coverEmpty() { pane("cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverOne() { pane("cover-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverMany() { pane("cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverManyAllowed() { pane("cover-dark-many-allowed", Fill.MANY, allowed = true) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverManyLight() {
        val core = pane("cover-light-many", Fill.MANY, ThemeChoice.LIGHT)
        // Week 8, A15: the sheet in Light too, quiet hours on with their times: the chosen dot is its one gold thing.
        val q = core.notificationSettings.value.quiet
        compose.onAllNodes(hasContentDescription(NotifyQuietChoiceRules.quietRow(q.enabled, q.summary).spoken) and hasClickAction())[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        until { compose.onAllNodesWithTag("notify-quiet-times").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag(NOTIFY_CHOICE_SHEET_TAG).captureRoboImage(ScreenShots.path("notifications", "cover-light-quiet-sheet"))
        ScreenShots.assertChoiceSheetGold(compose, "cover-light-quiet-sheet")
    }
    @Test @Config(qualifiers = ScreenShots.INNER) fun innerEmpty() { pane("inner-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun innerMany() { pane("inner-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun help() { helpByHand() }
    @Test @Config(qualifiers = ScreenShots.COVER) fun byHand() { byHand(pane("cover-dark-by-hand", Fill.EMPTY, allowed = true)) }
}
