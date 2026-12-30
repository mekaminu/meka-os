package os.meka.android.screens

import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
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
import os.meka.android.today.NEEDS_YOU_LIST_TAG
import os.meka.android.today.NEEDS_YOU_MAIL_ROW_TAG
import os.meka.android.today.NEEDS_YOU_RIGHT_TAG
import os.meka.android.today.NEEDS_YOU_SCAMS_TAG
import os.meka.android.today.NeedsYouGroupStore
import os.meka.android.today.NeedsYouRoute
import os.meka.core.domain.EntityTypes
import os.meka.core.domain.MailNeedsRules
import os.meka.core.domain.MailNotScamRules
import os.meka.core.domain.MailScamListRules
import os.meka.core.domain.NeedsYouStackRules
import os.meka.core.domain.MailScamTrashRules
import os.meka.core.domain.MailSenderRuleRules
import os.meka.core.domain.NeedsYouGroup
import os.meka.core.domain.NeedsYouGroupRules
import os.meka.core.facade.MekaCore
import os.meka.core.sync.FieldValue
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
 * The quality gate for "a possible scam isn't mail to answer" (Meka 2026-11-18 23:34, Needs you screenshot): one real
 * email and one possible scam from a stand-in server; on the folded Fold the scam isn't under Mail to answer but in its
 * own Possible scams to check box (walk-through 2026-12-06 A3: never inside Mail tidied today); tapped, it opens on Junk it & block and Not a scam, never Task;
 * Not a scam sends it to Mail to answer. Dark and Light. Invented senders only (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class NeedsYouScamScreensTest {
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London
    private val hour = 3_600_000L

    private class Server(val service: SyncService) : SyncTransport {
        override suspend fun push(request: PushRequest) = service.push(request)
        override suspend fun pull(request: PullRequest) = service.pull(request)
    }

    private val serverOps = InMemoryServerOpStore()
    private val clock = HlcClock("server", { now })
    private var k = 0

    private fun serverWrite(id: String, fields: Map<String, FieldValue>) = fields.forEach { (f, v) ->
        serverOps.append(Op("srv${k++}", "hh", EntityTypes.MAIL_ITEM, id, f, v, clock.now(), emptyList(), "server"))
    }

    private fun email(message: String, from: String, subject: String, agoMs: Long, warning: String = ""): String {
        val id = MailNeedsRules.itemId("acc1", message)
        serverWrite(id, MailNeedsRules.serverFields("Personal", ShotLife.sender(from), "x@mail-x.example", subject, null, now - agoMs, 1, warning = warning))
        return id
    }

    private fun turns(ms: Long = 3_000L) {
        repeat((ms / 100).toInt()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
    }

    private fun until(done: () -> Boolean) {
        repeat(40) {
            if (done()) return@repeat
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
        }
        turns()
    }

    private fun shows(m: SemanticsMatcher) = compose.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()

    private fun reach(name: String, m: SemanticsMatcher, what: String): SemanticsNodeInteractionCollection {
        if (!shows(m)) {
            val right = compose.onAllNodesWithTag(NEEDS_YOU_RIGHT_TAG).fetchSemanticsNodes().isNotEmpty()
            val list = compose.onNodeWithTag(if (right) NEEDS_YOU_RIGHT_TAG else NEEDS_YOU_LIST_TAG)
            val step = list.fetchSemanticsNode().size.height * 0.6f
            for (dy in List(20) { step } + List(40) { -step }) {
                if (shows(m)) break
                list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, dy) }
                compose.mainClock.advanceTimeBy(1_000)
            }
            turns(500)
        }
        val n = compose.onAllNodes(m)
        if (n.fetchSemanticsNodes().isEmpty()) fail("$name: no $what; on screen:\n" + ScreenShots.texts(compose).joinToString("\n") { "- $it" })
        return n
    }

    private fun onScreen(text: String) = shows(ScreenShots.plainText(text, substring = true))

    private fun shoot(name: String, theme: ThemeChoice, byHand: Boolean, trash: Boolean = false) {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        val real = email("m1", "Chris Taylor", "Football on Saturday", hour)
        val scam = email("m2", "Invest Co", "Our bank account details are changing", 2 * hour,
            warning = "⚠ Possible scam · sent from mail-x.example, not invest.example")
        val core = MekaCore(
            householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = Server(SyncService(serverOps)),
            secureRandom = Random(43), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
        )
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            if (!core.syncNow()) fail("$name: the stand-in server didn't sync")
            core.tick()
        }
        if (core.mailNeeds.value?.rows?.map { it.id } != listOf(real)) fail("$name: Mail to answer holds ${core.mailNeeds.value?.rows?.map { it.from }}")
        if (core.mailScams.value?.rows?.map { it.id } != listOf(scam)) fail("$name: the possible scam isn't under Possible scams to check")
        NeedsYouGroupStore.save(context, NeedsYouGroup.entries.toSet())
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) { NeedsYouRoute(core) }
            }
        }
        turns()
        compose.waitForIdle()
        reach(name, hasTestTag(NEEDS_YOU_SCAMS_TAG), "Possible scams to check")
        // Walk-through 2026-11-22 A11: scams, scams-by-hand and scams-trash were one picture. Only the plain shot is
        // taken here; the by-hand shot is the opened scam with its three answers, the trash shot what Move to Trash did.
        if (!byHand) shot(name)
        ScreenShots.assertSensible(compose, name)
        // Walk-through 2026-12-06 A3: the scam is its own box, titled by its head, and with nothing tidied today there
        // is no Mail tidied today box at all (it was drawn only to hold the scam). The boxed scam has no label or lead
        // spelling out its buttons.
        if (!onScreen(MailScamListRules.TITLE)) fail("$name: no \"${MailScamListRules.TITLE}\" box")
        if (onScreen(NeedsYouGroup.TIDIED.title)) fail("$name: the possible scam still brings a ${NeedsYouGroup.TIDIED.title} box")
        if (onScreen(MailScamListRules.headline(1).uppercase())) fail("$name: the boxed scam still has its own label")
        if (onScreen(MailScamListRules.LEAD.substringBefore(" ·"))) fail("$name: the boxed scam still spells out its buttons")
        // Walk-through 2026-11-22 A9: never "Approvals, replies and decisions land here" beside a scam and mail to answer.
        // Week 8, A10 (g1a 4): nor "Nothing to decide / Still waiting on you: …" loose under the boxes, repeating the header.
        if (onScreen(NeedsYouStackRules.EMPTY_CAPTION.substringBefore(" land"))) fail("$name: the empty state still says ${NeedsYouStackRules.EMPTY_CAPTION}")
        if (onScreen(NeedsYouStackRules.STILL_WAITING)) fail("$name: \"${NeedsYouStackRules.STILL_WAITING} …\" is loose under the boxes")
        if (onScreen(NeedsYouStackRules.NOTHING_TO_DECIDE)) fail("$name: \"${NeedsYouStackRules.NOTHING_TO_DECIDE}\" is loose under the boxes")
        // Walk-through 2026-12-01 A6: the scam is counted where it waits (the header's own "1 possible scam"), never as
        // tidied. Week 8, A4 (g1b 1): the Mail chip counts the mail to answer, the header's "1 mail", never the scam too.
        if (!onScreen("1 mail · 1 possible scam")) fail("$name: the header leaves the possible scam out")
        if (!onScreen("Mail 1") || onScreen("Mail 2")) fail("$name: the Mail chip doesn't read the header's 1 mail")
        // Found and fixing, week 10, A10 (g01 5): the one scam row ends its box with no band under it: its subject sits
        // NeedsYouGroupRules.BOX_LAST_GAP_DP over the box's edge (it was about 32 dp). One email to answer is the same row.
        if (!byHand) lastRowEndsBox(name, "Our bank account details are changing")
        if (!byHand) return
        reach(name, hasTestTag("$NEEDS_YOU_MAIL_ROW_TAG-$scam") and hasClickAction(), "the possible scam's row")[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        turns()
        if (!onScreen(MailSenderRuleRules.BIN)) fail("$name: the possible scam doesn't open on ${MailSenderRuleRules.BIN}")
        // Scam email never a task, slice 3: a plain Move to Trash (no block) beside it.
        if (!onScreen(MailScamTrashRules.TRASH)) fail("$name: the possible scam doesn't offer ${MailScamTrashRules.TRASH}")
        if (!onScreen(MailNotScamRules.NOT_SCAM)) fail("$name: the possible scam doesn't offer ${MailNotScamRules.NOT_SCAM}")
        // Walk-through 2026-12-06 A3 (g1a 5): opened, it says only why (the head and the row's flag already say
        // "Possible scam"), and its lines start on the thin row's text line, not 16 dp left of it.
        if (onScreen("⚠ ${NeedsYouGroupRules.SCAM_FLAG}")) fail("$name: the opened scam still says ${NeedsYouGroupRules.SCAM_FLAG} a third time")
        if (!onScreen("Sent from mail-x.example, not invest.example")) fail("$name: the opened scam doesn't say why")
        val rowLeft = compose.onNodeWithTag("$NEEDS_YOU_MAIL_ROW_TAG-$scam").fetchSemanticsNode().boundsInRoot.left
        val whyLeft = compose.onNodeWithTag("mail-warning-$scam", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.left
        val textEdge = rowLeft + 16f * compose.density.density
        if (kotlin.math.abs(whyLeft - textEdge) > 2f) fail("$name: the opened scam's why starts at $whyLeft, not on the row's text line at $textEdge")
        if (!trash) shot(name)
        if (trash) {
            reach(name, ScreenShots.plainText(MailScamTrashRules.TRASH) and hasClickAction(), "Move to Trash")[0]
                .performSemanticsAction(SemanticsActions.OnClick)
            // The shot shows the bar's line with Undo and no scam row left to check, taken while the bar (5 s) is up.
            val said = MailScamTrashRules.line("Invest Co")
            for (i in 0 until 40) {
                if (core.mailScams.value == null && ScreenShots.shows(compose, said)) break
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                Thread.sleep(50)
                compose.mainClock.advanceTimeBy(100)
            }
            if (core.mailScams.value != null) fail("$name: Move to Trash left it under Possible scams to check")
            if (core.mailNeeds.value?.rows?.map { it.id } != listOf(real)) fail("$name: Move to Trash sent it to Mail to answer")
            turns(600)
            ScreenShots.assertShows(compose, name, said)
            // Walk-through 2026-12-27 A11 (g01 10): the bar's line doesn't say Undo; only its button does.
            if (said.contains("Undo")) fail("$name: the Trash bar's line says Undo as well as its button")
            if (onScreen(MailScamListRules.TITLE)) fail("$name: \"${MailScamListRules.TITLE}\" still shows after Move to Trash")
            shot(name, settleMs = 0L)
            return
        }
        reach(name, ScreenShots.plainText(MailNotScamRules.NOT_SCAM) and hasClickAction(), "Not a scam")[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        until { core.mailScams.value == null }
        if (core.mailScams.value != null) fail("$name: Not a scam left it under Possible scams to check")
        if (core.mailNeeds.value?.rows?.map { it.id }?.toSet() != setOf(real, scam)) fail("$name: Not a scam didn't send it to Mail to answer")
    }

    /** The thin row whose subject is [subject] is its box's last thing, its words [NeedsYouGroupRules.BOX_LAST_GAP_DP] over the box's edge. */
    private fun lastRowEndsBox(name: String, subject: String) {
        val d = compose.density.density
        val line = compose.onAllNodes(androidx.compose.ui.test.hasText(subject), useUnmergedTree = true).fetchSemanticsNodes()
            // The lowest: a head's peek may name it too, over the row.
            .maxByOrNull { it.boundsInRoot.bottom }?.boundsInRoot ?: fail("$name: no \"$subject\" row")
        val edge = compose.onAllNodesWithTag(os.meka.android.today.NEEDS_YOU_BOX_END_TAG, useUnmergedTree = true).fetchSemanticsNodes()
            .map { it.boundsInRoot }.filter { it.top >= line.bottom - 1 }.minByOrNull { it.top }?.bottom
            ?: fail("$name: no box edge under \"$subject\"")
        val under = (edge - line.bottom) / d
        val want = NeedsYouGroupRules.BOX_LAST_GAP_DP
        if (kotlin.math.abs(under - want) > 3) fail("$name: \"$subject\" ends its box in a band: ${under.toInt()} dp to the box's edge, not $want")
    }

    private fun shot(name: String, settleMs: Long = 3_000L) {
        if (settleMs > 0) turns(settleMs)
        compose.waitForIdle()
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("needs-you", name))
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverScams() { shoot("cover-dark-scams", ThemeChoice.DARK, byHand = false) }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverScamsLight() { shoot("cover-light-scams", ThemeChoice.LIGHT, byHand = false) }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverScamsByHand() { shoot("cover-dark-scams-by-hand", ThemeChoice.DARK, byHand = true) }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverScamMovedToTrash() { shoot("cover-dark-scams-trash", ThemeChoice.DARK, byHand = true, trash = true) }
}
