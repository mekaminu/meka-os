package os.meka.android.screens

import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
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
import os.meka.android.work.WORK_DAY_CIRCLE_TAG
import os.meka.android.work.AT_WORK_NOTE
import os.meka.android.work.COMMUTE_INFO_TAG
import os.meka.android.work.COMMUTE_TO_WORK_TAG
import os.meka.android.work.CALL_ASSISTANT_TAG
import os.meka.android.work.BLOCK_ADD_ROW_TAG
import os.meka.android.work.SPAM_INFO_TAG
import os.meka.android.work.WATCH_INFO_TAG
import os.meka.android.work.FAMILY_INFO_TAG
import os.meka.android.work.ALWAYS_INFO_TAG
import os.meka.android.work.PERSON_NAME_TAG
import os.meka.android.work.PERSON_ROW_TAG
import os.meka.android.work.PERSON_LINE_TAG
import os.meka.android.work.PERSON_PICK_TAG
import os.meka.android.work.PERSON_REMOVE_TAG
import os.meka.core.domain.WorkPeopleRules
import os.meka.android.work.WORK_INFO_SHEET_TAG
import os.meka.android.work.WORK_INFO_CLOSE_TAG
import os.meka.android.work.WORK_INFO_BODY_TAG
import os.meka.android.work.WATCH_ADD_GROUP_TAG
import os.meka.android.goals.GOAL_ADD_SHEET_TAG
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.text.AnnotatedString
import os.meka.core.domain.BlockedCallerRules
import os.meka.core.domain.RequestWatchRules
import os.meka.android.work.WHATSAPP_CALLS_TAG
import os.meka.android.work.WHATSAPP_MESSAGE_TAG
import os.meka.android.work.LEAVING_TO_TAG
import os.meka.android.work.MESSAGES_MARK_READ_TAG
import os.meka.android.work.DISCORD_CHANNEL_TAG
import os.meka.core.domain.DiscordCaptured
import os.meka.core.domain.DiscordChannel
import os.meka.core.domain.DiscordChoiceRules
import os.meka.core.domain.DiscordRules
import os.meka.android.notify.NOTIFY_CHOICE_SHEET_TAG
import os.meka.android.notify.NOTIFY_CHOICE_VALUE_TAG
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import os.meka.android.work.WORK_HOURS_ROW_TAG
import os.meka.android.work.WORK_HOURS_EDITOR_TAG
import os.meka.android.work.WORK_DAY_CHEVRON_TAG
import os.meka.android.work.HOURS_OFF_LINE
import os.meka.android.work.HOURS_ON_LINE
import os.meka.android.work.WORK_COLUMN_MAX
import os.meka.android.work.WorkPane
import os.meka.android.work.callAssistantNote
import os.meka.core.domain.CallScreeningRules
import os.meka.core.domain.SpamProtectionRules
import os.meka.core.domain.CommuteChoiceRules
import os.meka.core.domain.CallChoiceRules
import os.meka.core.domain.WhatsAppCallRules
import os.meka.core.domain.LeavingChoiceRules
import os.meka.core.domain.LeavingRules
import os.meka.core.domain.MessagesChoiceRules
import os.meka.core.domain.MessagesSetupRules
import os.meka.core.domain.GroupMode
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.PeopleLists
import os.meka.core.domain.ScreenUnknownRules
import os.meka.core.domain.WorkSchedule
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore
import kotlin.random.Random
import kotlin.test.fail

/**
 * The quality gate, slice 37 (build plan: "the remaining screens' shots", Work mode next): Ask → More → Work mode with
 * nothing set (Navilife's default hours, empty lists, also shot below the fold), one set of hours (Mon–Fri, a commute, one family member) and a full set (four work days with Thursday
 * short, at work, the call assistant on and screening unknown callers all the time, Leaving now on, a blocked number,
 * two family members (one without a number) and one always-notify), each on the Fold's cover and inner screens, Dark
 * (and the full one in Light). Saved under `work/` and read for nonsense, cut lines, broken words, split dates, times
 * and numbers, and Work mode's own lines leaving a word alone or starting a line with a dot. By hand: Stop work now
 * stops work and offers Back to my hours; a day's chip adds that day to the hours; the commute's To work row opens its
 * sheet and a time there sets it.
 * Invented data only (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class WorkScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London

    private companion object { const val SETTLE_MS = 3_000L }

    private enum class Fill { EMPTY, ONE, MANY }

    private fun core(): MekaCore = MekaCore(
        householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
        secureRandom = Random(37), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    private suspend fun fill(core: MekaCore, fill: Fill): PeopleLists {
        if (fill == Fill.EMPTY) return PeopleLists()
        if (fill == Fill.ONE) {
            core.setWorkSchedule(listOf(1, 2, 3, 4, 5), 9 * 60, 17 * 60 + 30, true)
            core.setCommute(60, 60)
            return PeopleLists(family = setOf("Morgan")).withNumbers("Morgan", listOf("07700 900123"))
        }
        core.setWorkSchedule(listOf(1, 2, 3, 4), 9 * 60, 17 * 60 + 30, true)
        core.setWorkDayHours(4, 9 * 60, 15 * 60 + 30)
        core.setCallAssistant(true)
        core.setScreenUnknownAlways(true)
        core.setCommute(75, 80)
        core.setLeavingNow(true, "Morgan", 45)
        check(core.blockCaller("01632 960691", "Scam call claiming to be the police"))
        return PeopleLists(family = setOf("Morgan", "Rose Okonkwo-Lee"), alwaysNotify = setOf("Riley"))
            .withNumbers("Morgan", listOf("07700 900123"))
            .withNumbers("Riley", listOf("07700 900456"))
    }

    /** Runs the main looper and the frames by turns (a tap's change reaches the recomposer through the looper). */
    private fun turns(ms: Long = SETTLE_MS) {
        repeat((ms / 100).toInt()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
    }

    private fun work(name: String, fill: Fill, theme: ThemeChoice = ThemeChoice.DARK): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        val core = core()
        context.useCoreForScreens(core)
        val lists = runBlocking {
            core.tick()
            fill(core, fill).also { core.tick() }
        }
        // The lists stay on the phone, sealed with the device's keystore, which Robolectric hasn't got: the list is
        // set before the save that can't seal it.
        runCatching { context.captures.setLists(lists) }
        // Messages' people and groups (walk-through week 5, A17): a group switched to Ignore and a person kept from the
        // AI show whether or not they wrote lately (the save can't seal here, the choice still stands).
        if (fill == Fill.MANY) {
            runCatching { context.captures.setGroupMode("Football parents", GroupMode.IGNORE) }
            runCatching { context.captures.setNeverToAi("Riley", true) }
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) { WorkPane(core, onClose = {}) }
            }
        }
        turns()
        compose.waitForIdle()
        // Shot first, so a failing screen is still in the `fold-screens` artifact to look at.
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("work", name))
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertDatesWhole(compose, name)
        ScreenShots.assertClocksWhole(compose, name)
        ScreenShots.assertNumbersWhole(compose, name)
        ScreenShots.assertShows(compose, name, "Work mode")
        val w = core.workMode.value
        // The call line as the Fold draws it whether Android has let Navilife screen calls or not.
        val callLine = listOf(true, false).map {
            CallScreeningRules.statusLine(w.callAssistant, w.atWork, it, w.callAssistantPaused, w.screenUnknownAlways)
        }
        // Work mode's own lines.
        val lines = listOf(
            w.line, AT_WORK_NOTE, callAssistantNote(), CallScreeningRules.testLine(),
            ScreenUnknownRules.line(w.screenUnknownAlways, w.callAssistant), ScreenUnknownRules.TRADE_OFF,
            if (w.schedule.enabled) HOURS_ON_LINE else HOURS_OFF_LINE,
        )
        ScreenShots.assertShows(compose, name, LoneWordGlue.kept(w.line))
        assertHoursValueWhole(name, w.schedule)
        ScreenShots.assertNoLoneWords(compose, name, lines + callLine)
        ScreenShots.assertNoDotStartingALine(compose, name, lines + callLine)
        ScreenShots.assertEachOneLine(compose, name, listOf("Stop work now", "Start work now"))
        ScreenShots.assertReadable(compose, name, emptyList(), mustShow = false)
        // Walk-through A32: every tappable line, row and pill is a whole 48 dp tall target (Back to my hours, the hours
        // line, a day's row, Add from contacts, Remove, …); the day circles are 44 wide so the week fits the cover.
        ScreenShots.assertWholeTargets(compose, name, narrowOk = os.meka.core.domain.LocalClock.DAY_SHORT.toSet())
        // Walk-through 2026-12-01 A16: the switch is Work mode's one filled gold button; the hours line (and Back to my
        // hours, Let Navilife screen calls when shown) are not.
        val gold = compose.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.expectValue(os.meka.android.ask.GoldActionKey, true), useUnmergedTree = true)
            .fetchSemanticsNodes()
        if (gold.size != 1) fail("$name: ${gold.size} filled gold buttons on Work mode, not one (the switch)")
        val quiet = compose.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.expectValue(os.meka.android.ask.GoldActionKey, false), useUnmergedTree = true)
            .fetchSemanticsNodes()
        if (quiet.isEmpty()) fail("$name: no hours line in the page's ink")
        // A16's rest: the lower sections' links are in the page's ink too (Open default apps, Keep someone else from the AI).
        for (link in listOf(CallScreeningRules.OPEN_DEFAULT_APPS, os.meka.core.domain.WorkPageGold.KEEP_FROM_AI)) {
            val inInk = compose.onAllNodes(
                androidx.compose.ui.test.hasText(link) and androidx.compose.ui.test.SemanticsMatcher.expectValue(os.meka.android.ask.GoldActionKey, false),
            ).fetchSemanticsNodes()
            if (inInk.isEmpty()) fail("$name: \"$link\" isn't drawn in the page's ink")
        }
        // Walk-through 2026-12-06 A15: the switch is the only gold; Close, + Block a number and each + Add from contacts
        // are marked in the page's ink (LitGoldKey false), and nothing on the page is marked gold.
        for (label in listOf("Close", os.meka.core.domain.BlockedCallerRules.ADD_ROW, os.meka.core.domain.RequestWatchRules.ADD_PERSON_ROW)) {
            val inInk = compose.onAllNodes(
                androidx.compose.ui.test.hasText(label) and androidx.compose.ui.test.SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, false),
                useUnmergedTree = true,
            ).fetchSemanticsNodes()
            if (inInk.isEmpty()) fail("$name: \"$label\" isn't drawn in the page's ink beside the switch")
        }
        val lit = compose.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, true), useUnmergedTree = true)
            .fetchSemanticsNodes()
        if (lit.isNotEmpty()) fail("$name: ${lit.size} things marked gold beside the switch")
        // Unfolded, the column keeps to Fasting's 600 dp, centred, so Stop work now and the steppers don't sit at the far edge.
        val pane = compose.onNodeWithTag("work-pane").fetchSemanticsNode().boundsInRoot
        val screen = compose.onNodeWithTag("screen").fetchSemanticsNode().boundsInRoot
        val density = compose.density.density
        val paneDp = pane.width / density
        if (paneDp > WORK_COLUMN_MAX.value + 0.5f) fail("$name: Work mode's column is ${paneDp.toInt()} dp wide (max ${WORK_COLUMN_MAX.value.toInt()})")
        val leftGap = pane.left - screen.left
        val rightGap = screen.right - pane.right
        if (kotlin.math.abs(leftGap - rightGap) > density * 2) fail("$name: Work mode's column isn't centred (${leftGap / density} dp left, ${rightGap / density} dp right)")
        // Walk-through week 5, A17: the commute's directions are card rows saying the time in use ("To work" · "1 h 20",
        // "Not set" while it's the guess), not chip rows (A32's "one lit" now lives in the sheet, CommuteChoicesTest).
        val c = w.commute
        for (toWork in listOf(true, false)) {
            val r = CommuteChoiceRules.row(c, toWork)
            if (compose.onAllNodes(hasContentDescription(r.spoken)).fetchSemanticsNodes().isEmpty()) fail("$name: no commute \"${r.title}\" row saying ${r.value}")
        }
        // Found and fixing week 10, A11 (g15 3): no line over the rows saying their times again, and no made-up
        // "About 1 h 20" as a value while nothing is set.
        if (compose.onAllNodes(hasText(os.meka.core.domain.CommuteRules.summary(c)), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
            fail("$name: Commute still has a line over its rows (\"${os.meka.core.domain.CommuteRules.summary(c)}\")")
        }
        if (compose.onAllNodes(hasText("About ${os.meka.core.domain.CommuteRules.label(c.toWorkMin)}"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
            fail("$name: Commute shows a made-up \"About ${os.meka.core.domain.CommuteRules.label(c.toWorkMin)}\" as a value")
        }
        if (compose.onAllNodes(hasContentDescription("Commute to work:", substring = true)).fetchSemanticsNodes().isNotEmpty()) {
            fail("$name: the commute still has a chip row")
        }
        // Walk-through 2026-12-20 A9 (g13 5): "Just one day" is said once, by its row, with no caption over it.
        val oneDay = compose.onAllNodes(hasText(os.meka.core.domain.CommuteRules.ONE_DAY_TITLE), useUnmergedTree = true).fetchSemanticsNodes().size
        if (oneDay > 1) fail("$name: \"${os.meka.core.domain.CommuteRules.ONE_DAY_TITLE}\" said $oneDay times (a caption over its row)")
        // Walk-through week 5, A17: the call assistant's pill and Screen unknown callers' switch are card rows saying On/Off.
        for (r in listOf(CallChoiceRules.assistantRow(w.callAssistant), CallChoiceRules.unknownRow(w.screenUnknownAlways))) {
            if (compose.onAllNodes(hasContentDescription(r.spoken)).fetchSemanticsNodes().isEmpty()) fail("$name: no call assistant \"${r.title}\" row saying ${r.value}")
        }
        if (compose.onAllNodes(hasText("Turn the call assistant", substring = true)).fetchSemanticsNodes().isNotEmpty()) {
            fail("$name: the call assistant still has its Turn on / off pill")
        }
        // Walk-through week 5, A17: Spam protection's "Number to block" box is a "+ Block a number" row opening its sheet.
        if (compose.onAllNodes(hasContentDescription(BlockedCallerRules.ADD_SPOKEN) and SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText),
                useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) fail("$name: Spam protection still has an open Number to block box")
        if (compose.onAllNodes(hasTestTag(BLOCK_ADD_ROW_TAG) and hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) {
            fail("$name: no + Block a number row")
        }
        // Walk-through 2026-12-01 A18: Spam protection's explanations sit behind its ⓘ, not as paragraphs on the page,
        // and Recognise callers is a card row, not a three-line gold sentence.
        if (compose.onAllNodes(hasContentDescription(SpamProtectionRules.INFO_SPOKEN) and hasClickAction() and hasTestTag(SPAM_INFO_TAG),
                useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) fail("$name: Spam protection has no ⓘ")
        for (line in SpamProtectionRules.infoLines(fold = true) + CallScreeningRules.ONE_SCREENER_TITLE) {
            if (compose.onAllNodes(hasText(LoneWordGlue.kept(line)) or hasText(line), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
                fail("$name: \"${line.take(40)}…\" is still on the page, not behind Spam protection's ⓘ")
            }
        }
        if (compose.onAllNodes(hasText("Recognise callers · ", substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
            fail("$name: Recognise callers is still a sentence")
        }
        // Walk-through 2026-12-01 A18: Family's and Always notify's notes and Watch for requests' paragraphs sit behind
        // ⓘs by their labels, not on the page.
        for ((spoken, tag) in listOf(WorkPeopleRules.FAMILY_SPOKEN to FAMILY_INFO_TAG, WorkPeopleRules.ALWAYS_SPOKEN to ALWAYS_INFO_TAG,
                RequestWatchRules.INFO_SPOKEN to WATCH_INFO_TAG, os.meka.core.domain.CommuteRules.INFO_SPOKEN to COMMUTE_INFO_TAG)) {
            if (compose.onAllNodes(hasContentDescription(spoken) and hasClickAction() and hasTestTag(tag), useUnmergedTree = true)
                    .fetchSemanticsNodes().isEmpty()) fail("$name: no ⓘ \"$spoken\"")
        }
        // Found and fixing week 9, A12 (g13 8): the commute's paragraphs are behind its ⓘ too.
        for (line in RequestWatchRules.infoLines() + WorkPeopleRules.FAMILY_INFO + WorkPeopleRules.ALWAYS_INFO +
                os.meka.core.domain.CommuteRules.infoLines() + os.meka.core.domain.CommuteRules.NOTE) {
            if (compose.onAllNodes(hasText(LoneWordGlue.kept(line)) or hasText(line), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
                fail("$name: \"${line.take(40)}…\" is still on the page, not behind its ⓘ")
            }
        }
        assertPeopleRhythm(name, lists)
        // Walk-through week 5, A17: WhatsApp calls' switch is a card row saying On/Off.
        val waOn = ApplicationProvider.getApplicationContext<ShotApplication>().whatsAppCalls.settings.value.on
        if (compose.onAllNodes(hasContentDescription(CallChoiceRules.whatsAppRow(waOn).spoken)).fetchSemanticsNodes().isEmpty()) {
            fail("$name: no WhatsApp calls row saying ${CallChoiceRules.whatsAppRow(waOn).value}")
        }
        if (compose.onAllNodes(hasContentDescription(WhatsAppCallRules.SWITCH)).fetchSemanticsNodes().isNotEmpty()) fail("$name: WhatsApp calls still has a switch")
        // Walk-through 2026-12-06 A15 (g8 2): WhatsApp calls' small print is said in its On · Off sheet, not on the page.
        if (compose.onAllNodes(hasText("never to groups", substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
            fail("$name: WhatsApp calls' small print is still on the page, not in its sheet")
        }
        if (compose.onAllNodes(hasContentDescription(WhatsAppCallRules.MESSAGE_LABEL) and SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText),
                useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) fail("$name: WhatsApp calls still has an open message box")
        if (compose.onAllNodes(hasTestTag(WHATSAPP_MESSAGE_TAG) and hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) {
            fail("$name: no Your at-work message row")
        }
        // Walk-through week 5, A17: Leaving now's On/Off pill, To chips and When chips are card rows saying what's chosen.
        val lv = core.leavingView.value
        val leavingRows = listOf(LeavingChoiceRules.switchRow(lv)) +
            if (lv.on) listOf(LeavingChoiceRules.toRow(lv, lists), LeavingChoiceRules.whenRow(lv)) else emptyList()
        for (r in leavingRows) {
            if (compose.onAllNodes(hasContentDescription(r.spoken)).fetchSemanticsNodes().isEmpty()) fail("$name: no Leaving now \"${r.title}\" row saying ${r.value}")
        }
        // Walk-through week 9, A2 + found and fixing week 10, A11 (g15 2): Leaving now is said once, by its rows: no
        // summary over them, no "no one yet" a third time and no "Journey home" footnote (Commute says it, above).
        LeavingChoiceRules.line(lv, lists)?.let { l ->
            if (compose.onAllNodes(hasText(l)).fetchSemanticsNodes().isEmpty()) fail("$name: no Leaving now line \"$l\"")
        }
        for (said in listOf(LeavingRules.NO_ONE, LeavingRules.NO_ONE_HINT, lv.summary, LeavingRules.journeyNote(lv.journeyMin))) {
            if (compose.onAllNodes(hasText(said), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) fail("$name: Leaving now still says \"$said\" beside its rows")
        }
        if (compose.onAllNodes(hasContentDescription("Send to ", substring = true)).fetchSemanticsNodes().isNotEmpty()) {
            fail("$name: Leaving now still has a row of name chips")
        }
        // Walk-through week 5, A17: Messages' Mark read pill, people's and groups' pills and mode chips are card rows.
        val captures = ApplicationProvider.getApplicationContext<ShotApplication>().captures
        val ts = captures.triageSettings.value
        val ml = MessagesSetupRules.rows(captures.items.value + captures.digest.value, ts, System.currentTimeMillis())
        val messageRows = listOf(MessagesChoiceRules.markReadRow(ts.markReadOnDone)) + ml.people.map(MessagesChoiceRules::personRow) +
            ml.groups.flatMap { listOf(MessagesChoiceRules.groupRow(it), MessagesChoiceRules.groupAiRow(it)) }
        for (r in messageRows) {
            if (compose.onAllNodes(hasContentDescription(r.spoken)).fetchSemanticsNodes().isEmpty()) fail("$name: no Messages \"${r.title}\" row saying ${r.value}")
        }
        if (fill == Fill.MANY && (ml.people.none { it.name == "Riley" && it.private } || ml.groups.none { it.mode == GroupMode.IGNORE })) {
            fail("$name: Messages doesn't list Riley kept from the AI and the ignored group (${ml})")
        }
        if (compose.onAllNodes(hasContentDescription(" · kept from Navilife's AI", substring = true) or hasContentDescription(" · back to Navilife's AI", substring = true))
                .fetchSemanticsNodes().isNotEmpty()) fail("$name: Messages still has a Keep from AI pill")
        if (compose.onAllNodes(hasContentDescription(": Digest", substring = true)).fetchSemanticsNodes().isNotEmpty()) {
            fail("$name: Messages still has a group's chip row")
        }
        // Opened before any scroll (shootBelow), so the row and Start / Stop work now are on screen without scrolling.
        openHours(name, core)
        when (fill) {
            Fill.EMPTY -> {
                ScreenShots.assertShows(compose, name, "Add from contacts")
                // Walk-through 2026-11-08 A23: a fresh Fold comes with Navilife's own hours (WorkSchedule.DEFAULT, so at
                // work at 17:15 on a Wednesday), so the top of the empty page reads like a set-up one; what's empty is
                // further down (nobody on the lists, the call assistant off). The empty state is shot there too.
                if (w.schedule != WorkSchedule.DEFAULT) fail("$name: a fresh Fold's hours aren't Navilife's default (${w.schedule})")
                if (w.callAssistant) fail("$name: the call assistant is on with nothing set")
                ScreenShots.shootBelow(compose, "work", name, "Add from contacts", settle = { turns(1_000) })
            }
            Fill.ONE -> {
                if (!w.atWork) fail("$name: not at work at 17:15 on a Wednesday inside 09:00–17:30 (${w.line})")
                ScreenShots.assertShows(compose, name, "Stop work now")
                ScreenShots.assertShows(compose, name, "Morgan")
            }
            Fill.MANY -> {
                if (!w.callAssistant || !w.screenUnknownAlways) fail("$name: the call assistant isn't on and screening ($w)")
                ScreenShots.assertShows(compose, name, LoneWordGlue.kept(ScreenUnknownRules.line(true, true)))
                ScreenShots.assertShows(compose, name, "Rose Okonkwo-Lee")
                ScreenShots.assertShows(compose, name, "Riley")
            }
        }
        return core
    }

    /**
     * Found and fixing week 9, A5 (g13 2): "When you work" read "Mon–Wed, Fri · 09:00–17:30 · Thu 09:0…" on the cover.
     * The hours row's value is drawn whole: never cut with "…", and every drawn line holds only whole " · " parts.
     */
    private fun assertHoursValueWhole(name: String, schedule: os.meka.core.domain.WorkSchedule) {
        val value = os.meka.core.domain.WorkPageGold.hoursRow(schedule).value
        val parts = value.split(" · ").toSet()
        var seen = 0
        fun walk(n: androidx.compose.ui.semantics.SemanticsNode) {
            val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
            if (n.config.getOrNull(SemanticsProperties.TestTag) == NOTIFY_CHOICE_VALUE_TAG && text != null &&
                os.meka.core.domain.DotBreak.plain(text) == value
            ) {
                seen++
                val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
                n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
                val r = results.firstOrNull() ?: fail("$name: the hours value has no layout")
                if (r.isLineEllipsized(r.lineCount - 1)) fail("$name: the hours value \"$value\" is cut with \u2026")
                for (line in 0 until r.lineCount) {
                    val drawn = os.meka.core.domain.DateGlue.plain(text.substring(r.getLineStart(line), r.getLineEnd(line))).trim()
                    for (piece in drawn.split(" · ").map { it.trim().trimEnd('·').trim() }.filter { it.isNotEmpty() }) {
                        if (parts.none { it.equals(piece, ignoreCase = true) }) {
                            fail("$name: the hours value breaks inside a part: \"$piece\" on a line of \"$value\"")
                        }
                    }
                }
            }
            n.children.forEach { walk(it) }
        }
        walk(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        if (seen == 0) fail("$name: no hours value \"$value\" drawn on its own line")
    }

    /**
     * Walk-through 2026-12-06 A15 (g8 4): the hours editor is closed on the page, under one card row saying the hours
     * (`WorkPageGold.hoursRow`); a tap opens it in place, shot open, with its steppers whole and on the column's edge.
     */
    private fun openHours(name: String, core: MekaCore) {
        val w = core.workMode.value
        val row = os.meka.core.domain.WorkPageGold.hoursRow(w.schedule)
        val rowNodes = compose.onAllNodes(hasTestTag(WORK_HOURS_ROW_TAG) and hasClickAction())
        if (rowNodes.fetchSemanticsNodes().isEmpty()) fail("$name: no hours row")
        if (compose.onAllNodes(hasContentDescription(row.spoken)).fetchSemanticsNodes().isEmpty()) fail("$name: the hours row doesn't say ${row.value}")
        if (compose.onAllNodes(hasTestTag(WORK_HOURS_EDITOR_TAG)).fetchSemanticsNodes().isNotEmpty() ||
            compose.onAllNodes(hasText("Usual start")).fetchSemanticsNodes().isNotEmpty() ||
            compose.onAllNodes(hasText("EACH DAY")).fetchSemanticsNodes().isNotEmpty()
        ) fail("$name: the hours editor is open on the page before a tap")
        rowNodes[0].performSemanticsAction(SemanticsActions.OnClick)
        turns(1_000)
        if (compose.onAllNodes(hasTestTag(WORK_HOURS_EDITOR_TAG)).fetchSemanticsNodes().isEmpty()) fail("$name: tapping the hours row didn't open the editor")
        if (compose.onAllNodes(hasContentDescription(os.meka.core.domain.WorkPageGold.hoursRow(w.schedule, open = true).spoken)).fetchSemanticsNodes().isEmpty()) {
            fail("$name: the open hours row doesn't say it closes them")
        }
        // The by-hand run starts as One does; its open hours draw as the empty page's do (both Navilife's usual hours on
        // the part shown). Found and fixing week 9, A5 slice 9: with the hours row's value on two lines, One's open hours
        // are the empty page's picture too (the commute line that told them apart is below the shot), so the open hours
        // are shot for the empty and many states.
        if (!name.endsWith("by-hand") && !name.endsWith("-one")) compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("work", "$name-hours"))
        ScreenShots.assertShows(compose, "$name-hours", "Usual start")
        ScreenShots.assertEachOneLine(compose, "$name-hours", listOf("Usual start", "Usual end"))
        ScreenShots.assertWholeTargets(compose, "$name-hours", narrowOk = os.meka.core.domain.LocalClock.DAY_SHORT.toSet())
        // Walk-through A27 kept inside the card (week 9 A11): the hours' + ends on the editor card's inner edge.
        assertHoursInCard("$name-hours", w.schedule)
        assertWeekWhole("$name-hours")
    }

    /**
     * Found and fixing week 10, A2 (g15 1): on the cover the seventh day chip (Sunday) was cut to a sliver. Every day's
     * circle is drawn whole inside the hours card, at least 32 dp across, and all seven are the same size.
     */
    private fun assertWeekWhole(name: String) {
        val d = compose.density.density
        val card = compose.onAllNodes(hasTestTag(WORK_HOURS_EDITOR_TAG), useUnmergedTree = true).fetchSemanticsNodes().singleOrNull()
            ?: fail("$name: the opened hours aren't one card")
        val left = card.positionInRoot.x
        val right = left + card.size.width
        val sizes = (1..7).map { day ->
            val c = compose.onAllNodes(hasTestTag("$WORK_DAY_CIRCLE_TAG-$day"), useUnmergedTree = true).fetchSemanticsNodes().singleOrNull()
                ?: fail("$name: no circle for day $day")
            val l = c.positionInRoot.x
            val r = l + c.size.width
            if (l < left - 0.5f || r > right + 0.5f) {
                fail("$name: day $day's circle (${(l / d).toInt()}–${(r / d).toInt()} dp) runs out of the hours card (${(left / d).toInt()}–${(right / d).toInt()} dp)")
            }
            c.size.width
        }
        if (sizes.distinct().size != 1) fail("$name: the day circles aren't one size ($sizes px)")
        if (sizes.first() / d < 32f) fail("$name: the day circles are ${(sizes.first() / d).toInt()} dp, under 32")
    }

    /**
     * Found and fixing week 9, A11 (g13 10): the opened hours editor is one card under the hours row, as wide as it,
     * [os.meka.core.domain.WorkPageGold.HOURS_EDITOR_GAP_DP] under it; Usual start and EACH DAY are inside it, never
     * bare on the page; each stepper's + ends [os.meka.core.domain.WorkPageGold.HOURS_EDITOR_PAD_DP] inside the card's
     * right edge; and each day row's › ends where the hours row's › does.
     */
    private fun assertHoursInCard(name: String, schedule: os.meka.core.domain.WorkSchedule) {
        val d = compose.density.density
        val slack = 2f * d
        val row = compose.onAllNodes(hasTestTag(WORK_HOURS_ROW_TAG), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
            ?: fail("$name: no hours row")
        val card = compose.onAllNodes(hasTestTag(WORK_HOURS_EDITOR_TAG), useUnmergedTree = true).fetchSemanticsNodes().singleOrNull()
            ?: fail("$name: the opened hours aren't one card")
        val rowBox = row.boundsInRoot
        val cardLeft = card.positionInRoot.x
        val cardRight = cardLeft + card.size.width
        val cardTop = card.positionInRoot.y
        if (kotlin.math.abs(cardLeft - rowBox.left) > slack || kotlin.math.abs(cardRight - rowBox.right) > slack) {
            fail("$name: the hours card (${(cardLeft / d).toInt()}–${(cardRight / d).toInt()} dp) isn't as wide as the row (${(rowBox.left / d).toInt()}–${(rowBox.right / d).toInt()} dp)")
        }
        val gap = (cardTop - rowBox.bottom) / d
        if (kotlin.math.abs(gap - os.meka.core.domain.WorkPageGold.HOURS_EDITOR_GAP_DP) > 2f) fail("$name: the hours card sits ${gap.toInt()} dp under the row")
        val inside = buildList { add("Usual start"); add("Usual end"); if (schedule.enabled && schedule.days.isNotEmpty()) add("EACH DAY") }
        inside.forEach { t ->
            val all = compose.onAllNodes(hasText(t), useUnmergedTree = true).fetchSemanticsNodes().size
            val inCard = compose.onAllNodes(hasText(t) and hasAnyAncestor(hasTestTag(WORK_HOURS_EDITOR_TAG)), useUnmergedTree = true).fetchSemanticsNodes().size
            if (all == 0 || inCard != all) fail("$name: \"$t\" is bare on the page, not inside the hours card ($inCard of $all)")
        }
        val inner = cardRight - os.meka.core.domain.WorkPageGold.HOURS_EDITOR_PAD_DP * d
        val glyphs = compose.onAllNodes(SemanticsMatcher("work stepper +") { n ->
            n.config.getOrNull(SemanticsProperties.TestTag)?.let { it.startsWith("work-step-more-") && it.endsWith("-glyph") } == true
        }, useUnmergedTree = true).fetchSemanticsNodes()
        if (glyphs.isEmpty()) fail("$name: no time stepper drawn")
        glyphs.forEach { g ->
            val r = g.positionInRoot.x + g.size.width
            if (kotlin.math.abs(inner - r) > slack) fail("$name: a stepper's + ends ${((inner - r) / d).toInt()} dp from the card's inner edge")
        }
        val rowChevron = compose.onAllNodes(hasText("›") and hasAnyAncestor(hasTestTag(WORK_HOURS_ROW_TAG)), useUnmergedTree = true)
            .fetchSemanticsNodes().firstOrNull() ?: fail("$name: the hours row has no ›")
        val edge = rowChevron.positionInRoot.x + rowChevron.size.width
        val days = compose.onAllNodes(hasTestTag(WORK_DAY_CHEVRON_TAG), useUnmergedTree = true).fetchSemanticsNodes()
        if (schedule.enabled && schedule.days.isNotEmpty() && days.isEmpty()) fail("$name: no day row › drawn")
        days.forEach { c ->
            // No day is open here, so each › is unrotated at its row's end.
            val r = c.positionInRoot.x + c.size.width
            if (kotlin.math.abs(edge - r) > slack) fail("$name: a day's › ends ${((edge - r) / d).toInt()} dp from the hours row's ›")
        }
    }

    /**
     * Walk-through 2026-12-20 A10 (g13 11): Family's and Always notify's rows share one rhythm. The rows touch (no page
     * spacing between them); a one-line row is [WorkPeopleRules.ROW_DP] tall with its name line
     * [WorkPeopleRules.NAME_PAD_DP] from its top; each Remove (a whole 48 dp tap) sits level with its name; and a
     * no-number row is only its two extra lines taller, with no band from Pick another's 48 dp tap.
     */
    private fun assertPeopleRhythm(name: String, lists: PeopleLists) {
        val d = compose.density.density
        val captionLine = with(compose.density) { os.meka.android.designsystem.MekaType.caption.lineHeight.toPx() } / d
        // Unclipped: the lists sit below the fold, where boundsInRoot is clipped to nothing.
        fun bounds(tag: String) = compose.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
            ?.let { androidx.compose.ui.geometry.Rect(it.positionInRoot, androidx.compose.ui.geometry.Size(it.size.width.toFloat(), it.size.height.toFloat())) }
        fun near(a: Float, b: Float) = kotlin.math.abs(a - b) <= 1.5f
        for ((kind, people) in listOf("FAMILY" to lists.family, "ALWAYS" to lists.alwaysNotify)) {
            var above: androidx.compose.ui.geometry.Rect? = null
            for (person in people.sortedBy { it.lowercase() }) {
                val key = "$kind-$person"
                val row = bounds(PERSON_ROW_TAG + key) ?: fail("$name: no $kind row for $person")
                val line = bounds(PERSON_LINE_TAG + key) ?: fail("$name: no name line for $person")
                val nameBox = bounds(PERSON_NAME_TAG + key) ?: fail("$name: no name for $person")
                val remove = bounds(PERSON_REMOVE_TAG + key) ?: fail("$name: no Remove for $person")
                if (remove.height / d < 47.5f) fail("$name: $person's Remove is ${remove.height / d} dp to tap, not 48")
                val off = kotlin.math.abs(remove.center.y - nameBox.center.y) / d
                if (off > 1.5f) fail("$name: $person's Remove sits ${"%.1f".format(off)} dp off the name's line")
                if (!near((line.top - row.top) / d, WorkPeopleRules.NAME_PAD_DP.toFloat())) {
                    fail("$name: $person's name line is ${"%.1f".format((line.top - row.top) / d)} dp from the row's top, not ${WorkPeopleRules.NAME_PAD_DP}")
                }
                above?.let { if (!near((row.top - it.bottom) / d, 0f)) fail("$name: ${"%.1f".format((row.top - it.bottom) / d)} dp between rows over $person, not 0") }
                val pick = bounds(PERSON_PICK_TAG + key)
                if (lists.hasNumber(person) != (pick == null)) fail("$name: $person's Pick another is ${if (pick == null) "missing" else "shown with a number"}")
                val h = row.height / d
                if (pick == null && !near(h, WorkPeopleRules.ROW_DP.toFloat())) fail("$name: $person's row is ${"%.1f".format(h)} dp, not ${WorkPeopleRules.ROW_DP}")
                // A no-number row: its two caption lines added, give or take a line's rounding, never a 48 dp tap's band.
                if (pick != null && h > WorkPeopleRules.ROW_DP + 2 * captionLine + 4f) fail("$name: $person's no-number row is ${"%.1f".format(h)} dp, a band under Pick another")
                above = row
            }
        }
    }

    /** Works by hand: Stop work now stops work (Back to my hours appears); Saturday's chip adds Saturday to the hours. */
    private fun byHand(core: MekaCore) {
        val stop = compose.onAllNodes(hasText("Stop work now") and hasClickAction())
        if (stop.fetchSemanticsNodes().isEmpty()) fail("Work: no Stop work now at work")
        stop[0].performSemanticsAction(SemanticsActions.OnClick)
        var i = 0
        while (core.workMode.value.atWork && i++ < 40) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
        }
        turns()
        if (core.workMode.value.atWork) fail("Work: Stop work now left work on")
        ScreenShots.awaitShows(compose, "work-by-hand", "Start work now")
        ScreenShots.assertShows(compose, "work-by-hand", "Back to my hours")
        val sat = compose.onAllNodes(hasContentDescription("Sat") and hasClickAction())
        if (sat.fetchSemanticsNodes().isEmpty()) fail("Work: no Saturday chip")
        sat[0].performSemanticsAction(SemanticsActions.OnClick)
        repeat(40) {
            if (6 in core.workMode.value.schedule.days) return@repeat
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
        }
        if (6 !in core.workMode.value.schedule.days) fail("Work: Saturday's chip didn't add Saturday (${core.workMode.value.schedule.days})")
        // Walk-through week 5, A17: the commute's To work row opens its sheet; 1 h 30 there sets it and closes the sheet.
        fun sheetOpen() = compose.onAllNodes(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)).fetchSemanticsNodes().isNotEmpty()
        val toWork = compose.onAllNodes(hasTestTag(COMMUTE_TO_WORK_TAG) and hasClickAction())
        if (toWork.fetchSemanticsNodes().isEmpty()) fail("Work: no commute To work row")
        toWork[0].performSemanticsAction(SemanticsActions.OnClick)
        turns(1_000)
        if (!sheetOpen()) fail("Work: the commute's To work row didn't open its sheet")
        compose.onAllNodes(hasText("1 h 30", substring = false) and hasClickAction() and hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)))[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        repeat(40) {
            if (core.workMode.value.commute.toWorkMin == 90) return@repeat
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
        }
        turns(1_000)
        if (core.workMode.value.commute.toWorkMin != 90) fail("Work: 1 h 30 in the To work sheet didn't set the commute (${core.workMode.value.commute})")
        if (sheetOpen()) fail("Work: choosing 1 h 30 didn't close the commute's sheet")
        // Week 10, A11: the To work row says the new time itself (no line over the rows says "1 h 30 there · …").
        ScreenShots.awaitShows(compose, "work-by-hand", "1 h 30")
        if (ScreenShots.shows(compose, "1 h 30 there · 1 h home")) fail("work-by-hand: Commute still has a line over its rows")
        // Walk-through week 5, A17: Leaving now's To row opens the names; Morgan there sends the draft to Morgan.
        val leavingTo = compose.onAllNodes(hasTestTag(LEAVING_TO_TAG) and hasClickAction())
        if (leavingTo.fetchSemanticsNodes().isEmpty()) fail("Work: no Leaving now To row")
        leavingTo[0].performSemanticsAction(SemanticsActions.OnClick)
        turns(1_000)
        if (!sheetOpen()) fail("Work: Leaving now's To row didn't open its sheet")
        compose.onAllNodes(hasText("Morgan", substring = false) and hasClickAction() and hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)))[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        repeat(40) {
            if (core.leavingView.value.to == "Morgan") return@repeat
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
        }
        turns(1_000)
        if (core.leavingView.value.to != "Morgan") fail("Work: Morgan in Leaving now's To sheet didn't set who it goes to (${core.leavingView.value})")
        if (sheetOpen()) fail("Work: choosing Morgan didn't close Leaving now's sheet")
        // Walk-through week 5, A17: Messages' Mark read row opens On · Off; On there marks chats read on Done.
        val captures = ApplicationProvider.getApplicationContext<ShotApplication>().captures
        val markRead = compose.onAllNodes(hasTestTag(MESSAGES_MARK_READ_TAG) and hasClickAction())
        if (markRead.fetchSemanticsNodes().isEmpty()) fail("Work: no Messages Mark read row")
        markRead[0].performSemanticsAction(SemanticsActions.OnClick)
        turns(1_000)
        if (!sheetOpen()) fail("Work: Messages' Mark read row didn't open its sheet")
        compose.onAllNodes(hasText("On", substring = false) and hasClickAction() and hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)))[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        repeat(40) {
            if (captures.triageSettings.value.markReadOnDone) return@repeat
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
        }
        turns(1_000)
        if (!captures.triageSettings.value.markReadOnDone) fail("Work: On in Mark read's sheet didn't switch it on")
        if (sheetOpen()) fail("Work: choosing On didn't close Mark read's sheet")
        if (compose.onAllNodes(hasContentDescription(MessagesChoiceRules.markReadRow(true).spoken)).fetchSemanticsNodes().isEmpty()) {
            fail("Work: Mark read's row doesn't say On after choosing it")
        }
        // Walk-through week 5, A17: Discord's channels and alerts are rows opening sheets. A channel Discord notified about
        // is a row ("#signals · Example Traders" · "Not followed"); Following in its sheet follows it, and then a post
        // from Robin there makes a Posting lately row whose Alerts at once puts Robin on the list.
        fun await(what: () -> Boolean) {
            repeat(40) {
                if (what()) return@repeat
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                Thread.sleep(50)
                compose.mainClock.advanceTimeBy(100)
            }
            turns(1_000)
        }
        fun pick(label: String) = compose.onAllNodes(hasText(label, substring = false) and hasClickAction() and hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)))[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        val signals = DiscordChannel(DiscordRules.key("Example Traders", "signals"), "Example Traders", "signals")
        runBlocking { core.noteDiscord(listOf(DiscordCaptured(signals, ShotLife.sender("Casey"), "Morning all", now - 60_000))) }
        await { core.discordWatch.value.rows.isNotEmpty() }
        val channelRow = core.discordWatch.value.rows.firstOrNull() ?: fail("Work: Discord didn't list the channel it was told about")
        if (compose.onAllNodes(hasContentDescription(DiscordChoiceRules.channelRow(channelRow).spoken)).fetchSemanticsNodes().isEmpty()) {
            fail("Work: no Discord row for ${channelRow.label} saying Not followed")
        }
        if (compose.onAllNodes(hasContentDescription("Follow ${channelRow.label}")).fetchSemanticsNodes().isNotEmpty()) fail("Work: Discord still has a Follow pill")
        compose.onAllNodes(hasTestTag(DISCORD_CHANNEL_TAG) and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        turns(1_000)
        if (!sheetOpen()) fail("Work: Discord's channel row didn't open its sheet")
        pick(DiscordChoiceRules.FOLLOWING_LABEL)
        await { core.discordWatch.value.rows.firstOrNull()?.watched == true }
        if (core.discordWatch.value.rows.firstOrNull()?.watched != true) fail("Work: Following in the channel's sheet didn't follow it (${core.discordWatch.value})")
        if (sheetOpen()) fail("Work: choosing Following didn't close the channel's sheet")
        runBlocking { core.noteDiscord(listOf(DiscordCaptured(signals, ShotLife.sender("Robin"), "Entry at the open", now - 30_000))) }
        await { "Robin" in core.discordWatch.value.suggestedPeople }
        val robinRow = DiscordChoiceRules.alertRow("Robin", person = true, alerting = false)
        val robin = compose.onAllNodes(hasContentDescription(robinRow.spoken) and hasClickAction())
        if (robin.fetchSemanticsNodes().isEmpty()) fail("Work: no Posting lately row for Robin (${core.discordWatch.value.suggestedPeople})")
        robin[0].performSemanticsAction(SemanticsActions.OnClick)
        turns(1_000)
        if (!sheetOpen()) fail("Work: Robin's row didn't open its sheet")
        pick(DiscordChoiceRules.ALERT_LABEL)
        await { "Robin" in core.discordWatch.value.people }
        if ("Robin" !in core.discordWatch.value.people) fail("Work: Alerts at once in Robin's sheet didn't put Robin on the list (${core.discordWatch.value})")
        if (compose.onAllNodes(hasContentDescription(DiscordChoiceRules.alertRow("Robin", person = true, alerting = true).spoken)).fetchSemanticsNodes().isEmpty()) {
            fail("Work: Robin's row doesn't say Alerts at once after choosing it")
        }
        // Walk-through week 5, A17: the call assistant's row opens On · Off; the other one there switches it, and back.
        for (step in 0..1) {
            val was = core.workMode.value.callAssistant
            val assistant = compose.onAllNodes(hasTestTag(CALL_ASSISTANT_TAG) and hasClickAction())
            if (assistant.fetchSemanticsNodes().isEmpty()) fail("Work: no call assistant row")
            assistant[0].performSemanticsAction(SemanticsActions.OnClick)
            turns(1_000)
            if (!sheetOpen()) fail("Work: the call assistant's row didn't open its sheet")
            pick(if (was) CallChoiceRules.OFF_LABEL else CallChoiceRules.ON_LABEL)
            await { core.workMode.value.callAssistant != was }
            if (core.workMode.value.callAssistant == was) fail("Work: ${if (was) "Off" else "On"} in the call assistant's sheet didn't switch it (step $step)")
            if (sheetOpen()) fail("Work: choosing in the call assistant's sheet didn't close it")
            if (compose.onAllNodes(hasContentDescription(CallChoiceRules.assistantRow(!was).spoken)).fetchSemanticsNodes().isEmpty()) {
                fail("Work: the call assistant's row doesn't say what was chosen")
            }
        }
        // Walk-through week 5, A17: WhatsApp calls' row opens On · Off; On turns it on (his yes), Off back off again.
        val wa = ApplicationProvider.getApplicationContext<ShotApplication>().whatsAppCalls
        for (step in 0..1) {
            val was = wa.settings.value.on
            val row = compose.onAllNodes(hasTestTag(WHATSAPP_CALLS_TAG) and hasClickAction())
            if (row.fetchSemanticsNodes().isEmpty()) fail("Work: no WhatsApp calls row")
            row[0].performSemanticsAction(SemanticsActions.OnClick)
            turns(1_000)
            if (!sheetOpen()) fail("Work: WhatsApp calls' row didn't open its sheet")
            pick(if (was) CallChoiceRules.OFF_LABEL else CallChoiceRules.ON_LABEL)
            await { wa.settings.value.on != was }
            if (wa.settings.value.on == was) fail("Work: ${if (was) "Off" else "On"} in WhatsApp calls' sheet didn't switch it (step $step)")
            if (sheetOpen()) fail("Work: choosing in WhatsApp calls' sheet didn't close it")
            if (compose.onAllNodes(hasContentDescription(CallChoiceRules.whatsAppRow(!was).spoken)).fetchSemanticsNodes().isEmpty()) {
                fail("Work: WhatsApp calls' row doesn't say what was chosen")
            }
        }
        // Walk-through week 5, A17: WhatsApp calls' message is a "Your at-work message" row opening its sheet; Save
        // stays dark until the words change, then keeps them, closes the sheet and the row shows the new message.
        fun messageSheetOpen() = compose.onAllNodes(hasTestTag(GOAL_ADD_SHEET_TAG), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        val messageBox = hasContentDescription(WhatsAppCallRules.MESSAGE_LABEL) and SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText)
        val saveButton = hasContentDescription("${WhatsAppCallRules.messageSheet.addLabel}, ${WhatsAppCallRules.messageSheet.title}")
        if (messageSheetOpen()) fail("Work: the message sheet is open before its row is tapped")
        compose.onNodeWithTag(WHATSAPP_MESSAGE_TAG, useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        turns(1_000)
        if (!messageSheetOpen()) fail("Work: Your at-work message opened no sheet")
        if (compose.onAllNodes(saveButton, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.config?.contains(SemanticsProperties.Disabled) != true) {
            fail("Work: Save is lit before the message is changed")
        }
        val newMessage = "At work until 5, I'll call you back after."
        compose.onAllNodes(messageBox, useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString(newMessage)) }
        turns(500)
        compose.onAllNodes(saveButton, useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.OnClick)
        await { wa.settings.value.message == newMessage && !messageSheetOpen() }
        if (wa.settings.value.message != newMessage) fail("Work: Save in the message sheet didn't keep the message (${wa.settings.value.message})")
        if (messageSheetOpen()) fail("Work: the message sheet stayed open after Save")
        if (compose.onAllNodes(hasText(LoneWordGlue.kept(newMessage)), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) {
            fail("Work: the message row doesn't show the saved message")
        }
        wa.setMessage("")
        turns(500)
        // Walk-through 2026-12-01 A18: Spam protection's ⓘ opens a sheet saying what it blocks first and how to switch
        // back to another caller-ID app; Close puts it away.
        fun infoOpen() = compose.onAllNodes(hasTestTag(WORK_INFO_SHEET_TAG), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        if (infoOpen()) fail("Work: an ⓘ sheet is open before the ⓘ is tapped")
        compose.onNodeWithTag(SPAM_INFO_TAG, useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        turns(1_000)
        if (!infoOpen()) fail("Work: Spam protection's ⓘ opened no sheet")
        for (line in listOf(SpamProtectionRules.HINT, CallScreeningRules.ONE_SCREENER_LINES.last())) {
            if (compose.onAllNodes(hasText(LoneWordGlue.kept(line)) and hasAnyAncestor(hasTestTag(WORK_INFO_SHEET_TAG)), useUnmergedTree = true)
                    .fetchSemanticsNodes().isEmpty()) fail("Work: Spam protection's ⓘ doesn't say \"${line.take(40)}…\"")
        }
        // Walk-through 2026-12-06 A6 (g8 3): the sheet ran off the bottom with no Close in sight. Close sits beside the
        // title inside the sheet's own bounds, the lead is the short one, and the last line is reached by scrolling.
        run {
            val sheet = compose.onNodeWithTag(WORK_INFO_SHEET_TAG, useUnmergedTree = true).fetchSemanticsNode().boundsInWindow
            val closeBox = compose.onNodeWithTag(WORK_INFO_CLOSE_TAG, useUnmergedTree = true).fetchSemanticsNode().boundsInWindow
            if (closeBox.top < sheet.top || closeBox.bottom > sheet.bottom || closeBox.height <= 0f) {
                fail("Work: Spam protection's ⓘ draws its Close outside the sheet ($closeBox in $sheet)")
            }
            val lead = compose.onAllNodes(hasText(LoneWordGlue.kept(SpamProtectionRules.HINT)) and hasAnyAncestor(hasTestTag(WORK_INFO_SHEET_TAG)),
                useUnmergedTree = true).fetchSemanticsNodes()
            if (lead.isEmpty() || lead[0].boundsInWindow.top < closeBox.bottom - 1f) fail("Work: Spam protection's ⓘ lead isn't under its title and Close")
            val last = hasText(LoneWordGlue.kept(SpamProtectionRules.RECOGNISE_INFO)) and hasAnyAncestor(hasTestTag(WORK_INFO_BODY_TAG))
            if (compose.onAllNodes(last, useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) fail("Work: Spam protection's ⓘ lost Recognise callers")
        }
        compose.onNodeWithTag(WORK_INFO_SHEET_TAG, useUnmergedTree = true).captureRoboImage(ScreenShots.path("work", "inner-dark-spam-info"))
        compose.onAllNodes(hasText("Close") and hasClickAction() and hasAnyAncestor(hasTestTag(WORK_INFO_SHEET_TAG)), useUnmergedTree = true)[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        turns(1_000)
        if (infoOpen()) fail("Work: Close left Spam protection's ⓘ sheet open")
        // Walk-through 2026-12-01 A18: Watch for requests' ⓘ says what a request becomes first and the limits last.
        compose.onNodeWithTag(WATCH_INFO_TAG, useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        turns(1_000)
        if (!infoOpen()) fail("Work: Watch for requests' ⓘ opened no sheet")
        for (line in listOf(RequestWatchRules.HINT, RequestWatchRules.LIMITS)) {
            if (compose.onAllNodes(hasText(LoneWordGlue.kept(line)) and hasAnyAncestor(hasTestTag(WORK_INFO_SHEET_TAG)), useUnmergedTree = true)
                    .fetchSemanticsNodes().isEmpty()) fail("Work: Watch for requests' ⓘ doesn't say \"${line.take(40)}…\"")
        }
        compose.onNodeWithTag(WORK_INFO_SHEET_TAG, useUnmergedTree = true).captureRoboImage(ScreenShots.path("work", "inner-dark-watch-info"))
        compose.onAllNodes(hasText("Close") and hasClickAction() and hasAnyAncestor(hasTestTag(WORK_INFO_SHEET_TAG)), useUnmergedTree = true)[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        turns(1_000)
        if (infoOpen()) fail("Work: Close left Watch for requests' ⓘ sheet open")
        // Found and fixing week 9, A12 (g13 8): the Commute label's ⓘ says door to door on office days first and the
        // one-day change last.
        compose.onNodeWithTag(COMMUTE_INFO_TAG, useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        turns(1_000)
        if (!infoOpen()) fail("Work: the Commute ⓘ opened no sheet")
        for (line in os.meka.core.domain.CommuteRules.infoLines()) {
            if (compose.onAllNodes((hasText(LoneWordGlue.kept(line)) or hasText(line)) and hasAnyAncestor(hasTestTag(WORK_INFO_SHEET_TAG)), useUnmergedTree = true)
                    .fetchSemanticsNodes().isEmpty()) fail("Work: the Commute ⓘ doesn't say \"${line.take(40)}…\"")
        }
        compose.onNodeWithTag(WORK_INFO_SHEET_TAG, useUnmergedTree = true).captureRoboImage(ScreenShots.path("work", "inner-dark-commute-info"))
        compose.onAllNodes(hasText("Close") and hasClickAction() and hasAnyAncestor(hasTestTag(WORK_INFO_SHEET_TAG)), useUnmergedTree = true)[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        turns(1_000)
        if (infoOpen()) fail("Work: Close left the Commute ⓘ sheet open")
        // Family's ⓘ says what the list does.
        compose.onNodeWithTag(FAMILY_INFO_TAG, useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        turns(1_000)
        if (compose.onAllNodes(hasText(LoneWordGlue.kept(WorkPeopleRules.FAMILY_INFO)) and hasAnyAncestor(hasTestTag(WORK_INFO_SHEET_TAG)), useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()) fail("Work: Family's ⓘ doesn't say what the list does")
        compose.onAllNodes(hasText("Close") and hasClickAction() and hasAnyAncestor(hasTestTag(WORK_INFO_SHEET_TAG)), useUnmergedTree = true)[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        turns(1_000)
        if (infoOpen()) fail("Work: Close left Family's ⓘ sheet open")
        // Walk-through week 5, A17: + Block a number opens its sheet; something that isn't a number keeps it open saying
        // why, under the number, with nothing blocked; a real number and Block put it on the list and close the sheet.
        fun blockSheetOpen() = compose.onAllNodes(hasTestTag(GOAL_ADD_SHEET_TAG), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        val blockBox = hasContentDescription(BlockedCallerRules.ADD_SPOKEN) and SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText)
        val blockButton = hasContentDescription("${BlockedCallerRules.addSheet.addLabel}, ${BlockedCallerRules.addSheet.title}")
        if (blockSheetOpen()) fail("Work: the block sheet is open before + Block a number is tapped")
        val blockedBefore = core.blockedCallers.value.rows.size
        compose.onNodeWithTag(BLOCK_ADD_ROW_TAG, useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        turns(1_000)
        if (!blockSheetOpen()) fail("Work: + Block a number opened no sheet")
        if (compose.onAllNodes(blockButton, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.config?.contains(SemanticsProperties.Disabled) != true) {
            fail("Work: Block is lit with nothing typed")
        }
        compose.onAllNodes(blockBox, useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString("call me")) }
        turns(500)
        compose.onAllNodes(blockButton, useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.OnClick)
        await { compose.onAllNodes(hasText(LoneWordGlue.kept(BlockedCallerRules.NOT_A_NUMBER)), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        if (!blockSheetOpen()) fail("Work: something that isn't a number closed the block sheet")
        if (compose.onAllNodes(hasText(LoneWordGlue.kept(BlockedCallerRules.NOT_A_NUMBER)), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) {
            fail("Work: the block sheet doesn't say \"${BlockedCallerRules.NOT_A_NUMBER}\"")
        }
        if (core.blockedCallers.value.rows.size != blockedBefore) fail("Work: a refused number changed the block list")
        // Walk-through week 7, A11: Block goes quiet under its refusal and lights again once the number changes.
        if (compose.onAllNodes(blockButton, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.config?.contains(SemanticsProperties.Disabled) != true) {
            fail("Work: Block stays lit under \"${BlockedCallerRules.NOT_A_NUMBER}\"")
        }
        compose.onNodeWithTag(GOAL_ADD_SHEET_TAG, useUnmergedTree = true).captureRoboImage(ScreenShots.path("work", "inner-dark-block-refused"))
        // Walk-through week 9, A5: on the open Fold the capped sheet floats whole, a gap under it, not a card whose
        // bottom runs off the screen; and its note says what blocking does in the row's own words.
        run {
            val sheet = compose.onNodeWithTag(GOAL_ADD_SHEET_TAG, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val window = compose.onAllNodes(hasContentDescription("Close ${BlockedCallerRules.addSheet.title}"), useUnmergedTree = true)
                .fetchSemanticsNodes().first().boundsInRoot
            val density = compose.onNodeWithTag(GOAL_ADD_SHEET_TAG, useUnmergedTree = true).fetchSemanticsNode().layoutInfo.density.density
            val gapDp = (window.bottom - sheet.bottom) / density
            if (gapDp < os.meka.core.domain.SheetPlacement.FOOT_GAP_DP - 1) {
                fail("Work: the block sheet runs to the open Fold's foot (${gapDp} dp under it), it should float whole")
            }
            if (compose.onAllNodes(hasText(LoneWordGlue.kept(BlockedCallerRules.addSheet.note)) and hasAnyAncestor(hasTestTag(GOAL_ADD_SHEET_TAG)),
                    useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) fail("Work: the block sheet doesn't say \"${BlockedCallerRules.addSheet.note}\"")
        }
        compose.onAllNodes(blockBox, useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString(BlockedCallerRules.ADD_EXAMPLE)) }
        turns(500)
        if (compose.onAllNodes(blockButton, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.config?.contains(SemanticsProperties.Disabled) == true) {
            fail("Work: Block stayed dark once the number was changed")
        }
        compose.onAllNodes(blockButton, useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.OnClick)
        await { core.blockedCallers.value.rows.size > blockedBefore && !blockSheetOpen() }
        if (core.blockedCallers.value.rows.none { it.number == BlockedCallerRules.ADD_EXAMPLE }) {
            fail("Work: Block in the sheet didn't block ${BlockedCallerRules.ADD_EXAMPLE} (${core.blockedCallers.value.rows})")
        }
        if (blockSheetOpen()) fail("Work: the block sheet stayed open once the number was blocked")
        // Walk-through week 5, A17: Watch for requests' "+ Add a group chat" opens a sheet, not an open box on the page;
        // Add stays dark with nothing typed, a group already watched keeps the sheet open saying so, a new one is added
        // and the sheet goes.
        if (compose.onAllNodes(hasContentDescription(RequestWatchRules.GROUP_SPOKEN) and SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText),
                useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) fail("Work: a group name box is open on the page")
        fun groupSheetOpen() = compose.onAllNodes(hasTestTag(GOAL_ADD_SHEET_TAG), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        val groupBox = hasContentDescription(RequestWatchRules.GROUP_SPOKEN) and SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText)
        val addGroup = hasContentDescription("${RequestWatchRules.groupSheet.addLabel}, ${RequestWatchRules.groupSheet.title}")
        // The store seals with the Android Keystore, which Robolectric hasn't: the value is set before the save fails.
        runCatching { captures.setWatch(captures.watch.value.copy(groups = setOf("Book club"))) }
        turns(500)
        compose.onNodeWithTag(WATCH_ADD_GROUP_TAG, useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        turns(1_000)
        if (!groupSheetOpen()) fail("Work: + Add a group chat opened no sheet")
        if (compose.onAllNodes(addGroup, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.config?.contains(SemanticsProperties.Disabled) != true) {
            fail("Work: the group sheet's Add is lit with nothing typed")
        }
        compose.onAllNodes(groupBox, useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString("book club")) }
        turns(500)
        compose.onAllNodes(addGroup, useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.OnClick)
        await { compose.onAllNodes(hasText(LoneWordGlue.kept(RequestWatchRules.ALREADY_WATCHED)), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        if (!groupSheetOpen()) fail("Work: a group already watched closed the sheet")
        if (captures.watch.value.groups != setOf("Book club")) fail("Work: a group already watched changed the list (${captures.watch.value.groups})")
        compose.onAllNodes(groupBox, useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString(RequestWatchRules.GROUP_EXAMPLE)) }
        turns(500)
        compose.onAllNodes(addGroup, useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.OnClick)
        await { RequestWatchRules.GROUP_EXAMPLE in captures.watch.value.groups && !groupSheetOpen() }
        if (RequestWatchRules.GROUP_EXAMPLE !in captures.watch.value.groups) fail("Work: Add in the group sheet didn't watch ${RequestWatchRules.GROUP_EXAMPLE}")
        if (groupSheetOpen()) fail("Work: the group sheet stayed open once the group was added")
        runCatching { captures.setWatch(captures.watch.value.copy(groups = emptySet())) }
        turns(500)
        // Walk-through 2026-11-15 A12 ("work inner by-hand = inner empty"): the shot was the opening screen, at work on
        // Navilife's hours like the empty page; it is taken again after the hand: work stopped (Start work now, Back to
        // my hours) and Saturday lit.
        ScreenShots.reshootAfterHand(compose, "work", "inner-dark-by-hand")
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun coverEmpty() { work("cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverOne() { work("cover-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverMany() { work("cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverManyLight() { work("cover-light-many", Fill.MANY, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun innerEmpty() { work("inner-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun innerMany() { work("inner-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun byHand() { byHand(work("inner-dark-by-hand", Fill.ONE)) }
}
