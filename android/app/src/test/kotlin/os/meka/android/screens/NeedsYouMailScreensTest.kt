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
import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.onFirst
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
import os.meka.android.today.NEEDS_YOU_GROUP_TAG
import os.meka.android.today.NEEDS_YOU_BOX_END_TAG
import os.meka.android.today.NEEDS_YOU_MAIL_LEAD_TAG
import os.meka.android.today.NEEDS_YOU_CHIPS_TAG
import os.meka.android.today.needsYouChipTag
import os.meka.core.domain.NeedsYouFilter
import os.meka.android.today.NEEDS_YOU_HEADER_ACTION_TAG
import os.meka.android.today.NEEDS_YOU_RIGHT_TAG
import os.meka.android.today.NEEDS_YOU_LEFT_EMPTY_TAG
import os.meka.core.domain.NeedsYouLayoutRules
import os.meka.android.today.NeedsYouGroupStore
import os.meka.android.today.NeedsYouRoute
import os.meka.android.today.NEEDS_YOU_MAIL_ROW_TAG
import os.meka.core.domain.NeedsYouStackRules
import os.meka.core.domain.NeedsYouGroupRules
import os.meka.core.domain.NeedsYouGroup
import os.meka.core.domain.CivilDate
import os.meka.core.domain.EntityTypes
import os.meka.core.domain.MailNeedsRules
import os.meka.core.domain.MailBookingRules
import os.meka.core.domain.MailRenewalRules
import os.meka.core.domain.MailRowAction
import os.meka.core.domain.MailRowActionRules
import os.meka.core.domain.MailSendAllRules
import os.meka.core.domain.AiFeature
import os.meka.core.domain.AiFeatureRules
import os.meka.android.today.MAIL_AI_LINE_TAG
import androidx.compose.ui.test.hasText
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
 * The quality gate, works by hand for Needs you's mail cards: "From your mail" (the seven emails of the morning every
 * mail shot shares, ShotMailToAnswer) and "Renewals from your mail" (two renewals the server read) on the Fold's cover screen, Dark and Light.
 * Every pill and button on the cards answers a 48 dp touch (the pills still drawn slim, inside the touch); Done takes
 * its email off the card; ⋯ More unfolds the rest and Snooze takes the other email off till tomorrow; Add puts a
 * renewal on Renewals and Not needed clears the other. The emails and renewals come from a stand-in server held in the
 * test, written as the server writes them. Invented senders and companies only (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class NeedsYouMailScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London

    private companion object { const val SETTLE_MS = 3_000L }

    /** Navilife's server, as far as Needs you asks it: sync only. */
    private class Server(val service: SyncService) : SyncTransport {
        override suspend fun push(request: PushRequest) = service.push(request)
        override suspend fun pull(request: PullRequest) = service.pull(request)
    }

    private val serverOps = InMemoryServerOpStore()
    private val clock = HlcClock("server", { now })
    private var k = 0

    private fun serverWrite(type: String, id: String, fields: Map<String, FieldValue>) = fields.forEach { (f, v) ->
        serverOps.append(Op("srv${k++}", "hh", type, id, f, v, clock.now(), emptyList(), "server"))
    }

    private val received = CivilDate.toEpochDay(2026, 10, 20)

    private fun renewal(message: String, name: String, subject: String, preview: String): String {
        val r = MailRenewalRules.read(name, null, subject, preview, received) ?: fail("no renewal read from \"$subject\"")
        val id = MailRenewalRules.findId("acc1", message, r)
        serverWrite(EntityTypes.MAIL_FIND, id, MailRenewalRules.serverFields(r, "Personal", subject, received, name))
        return id
    }

    private lateinit var lunch: String
    private lateinit var consent: String
    private lateinit var streamly: String
    private lateinit var safeDrive: String

    /** Grouped and folding, slice 2b: on the folded Fold an email is a thin row; a tap unfolds its answers. */
    private var boxed = true

    private fun openRow(name: String, id: String) {
        if (!boxed) return
        reach(name, hasTestTag("$NEEDS_YOU_MAIL_ROW_TAG-$id") and hasClickAction(), "the thin row for $id")[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        turns()
    }

    private fun shoot(name: String, theme: ThemeChoice = ThemeChoice.DARK): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        // Week 7, A2: the mail to answer is the morning every mail shot shares (ShotMailToAnswer), so this page's "6 mail"
        // is that morning less the possible scam (which waits with the tidied mail), not two emails of its own.
        ShotMailToAnswer.serverItems(now).forEach { (id, fields) -> serverWrite(EntityTypes.MAIL_ITEM, id, fields) }
        lunch = MailNeedsRules.itemId("acc1", "answer0")
        consent = MailNeedsRules.itemId("acc1", "answer2")
        streamly = renewal("m3", "Streamly", "Your membership renews soon", "It renews on 3 Nov for £10.99 a month")
        safeDrive = renewal("m4", "Safe Drive", "Your car insurance is due for renewal", "Renewal date: 28/11/2026")
        val core = MekaCore(
            householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = Server(SyncService(serverOps)),
            secureRandom = Random(41), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
        )
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            if (!core.syncNow()) fail("$name: the stand-in server didn't sync")
            core.tick()
        }
        val toAnswer = ShotMailToAnswer.toAnswer
        // The card's count, the figure the header and the Mail chip use (its rows are the newest five, and the school's
        // two linked emails share one row).
        if (core.mailNeeds.value?.count != toAnswer) fail("$name: From your mail counts ${core.mailNeeds.value?.count} emails, not $toAnswer")
        if (core.mailFinds.value?.rows?.size != 2) fail("$name: Renewals from your mail has ${core.mailFinds.value?.rows?.size} rows, not 2")
        // Grouped and folding (2026-11-10): the mail boxes start closed on the folded Fold; this check reads them open.
        NeedsYouGroupStore.save(context, NeedsYouGroup.entries.toSet())
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) { NeedsYouRoute(core) }
            }
        }
        turns()
        compose.waitForIdle()
        // Shot first, so a failing screen is still in the `fold-screens` artifact to look at.
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("needs-you", name))
        ScreenShots.assertSensible(compose, name)
        // Walk-through 2026-12-01 A21: every link, pill, tick and pager circle takes a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        // Walk-through A11 (2026-11-08): no "Draft replies to 2" over the AI's "nothing is drafted" line.
        fun showing(t: String) = compose.onAllNodes(ScreenShots.plainText(t, substring = true), useUnmergedTree = true)
            .fetchSemanticsNodes().isNotEmpty()
        if (showing("nothing is drafted") && showing("Draft replies to")) fail("$name: Draft replies sits over \"nothing is drafted\"")
        // Walk-through 2026-12-06 A15 (g1a 3): the AI's "isn't connected… Nothing is drafted" line is help behind the bar's
        // "No drafts ⓘ", never four open lines at the foot of Mail to answer.
        if (showing("Navilife's AI") || showing("Nothing is drafted")) fail("$name: the AI's line is open on the page, not behind \"No drafts ⓘ\"")
        // Walk-through A22 (2026-11-14): beside Mail to answer and Renewals the empty line never says nothing needs him,
        // and the open Fold's header counts the renewals with the mail.
        if (showing(NeedsYouStackRules.EMPTY_LINE)) fail("$name: \"${NeedsYouStackRules.EMPTY_LINE}\" beside mail to answer and renewals")
        if (name.startsWith("inner") && !showing("$toAnswer mail · 2 renewals in mail")) fail("$name: the header doesn't count the renewals with the mail")
        // Found and fixing week 8, A4 (g1b 1): the Mail chip reads the header's mail figure, not the scam added in ("Mail 7"
        // beside "6 mail" and Mail to answer 6 on the open Fold).
        if (showing("Mail ${toAnswer + 1}")) fail("$name: the Mail chip counts the possible scam as mail to answer")
        assertEdges(name)
        assertMailChromeInInk(name)
        if (name.startsWith("cover")) assertMailOneBox(name)
        assertWrapsWhole(name, core)
        assertRenewalsInRowType(name)
        openRow(name, lunch)
        reach(name, hasContentDescription(spokenDone(core, lunch)), "Done on \"Are you free for lunch on Friday?\"")
        // Needs you bugs (2026-11-10): a mail row is its sender and subject; the body waits until he opens the email.
        if (compose.onAllNodes(androidx.compose.ui.test.hasText("Hello, a line or two", substring = true), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()) fail("$name: a mail row shows the email's body")
        if (compose.onAllNodes(androidx.compose.ui.test.hasText(ShotMailToAnswer.emails[0].subject, substring = true), useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()) fail("$name: a mail row's subject isn't shown")
        return core
    }

    /**
     * Walk-through A28 (2026-11-15): Needs you's hint ("… for the next ·") and the renewals' lines ("£10.99 a month ·")
     * never end or start a line on a dot or leave a word alone, wherever they wrap.
     */
    /**
     * Walk-through 2026-12-06 A13 (g1b 6): on the open Fold "Streamly" and "Renews Tue 3 Nov · £10.99" were clearly larger
     * than the mail rows beside them. In their box a renewal's name is no bigger than a mail row's sender, its line no
     * bigger than the row's subject, and the box's lead no bigger than the ten-minute inbox's.
     */
    private fun assertRenewalsInRowType(name: String) {
        fun size(m: SemanticsMatcher, what: String): Float {
            val n = compose.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull() ?: fail("$name: no $what on screen")
            val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
            return results.firstOrNull()?.layoutInput?.style?.fontSize?.value ?: fail("$name: $what has no text layout")
        }
        val email = ShotMailToAnswer.emails[0]
        val sender = size(ScreenShots.plainText(email.from), "mail row sender \"${email.from}\"")
        val subject = size(ScreenShots.plainText(email.subject), "mail row subject \"${email.subject}\"")
        val lead = size(ScreenShots.plainText("Ten-minute inbox", substring = true), "ten-minute inbox lead")
        val title = hasTestTag("mail-find-title-$streamly")
        reach(name, hasTestTag("mail-find-$streamly"), "Streamly on Renewals from your mail")
        val t = size(title, "Streamly's name")
        if (t > sender) fail("$name: Streamly's name is ${t} sp beside the mail rows' ${sender} sp senders")
        val line = size(ScreenShots.plainText("Renews", substring = true), "Streamly's renewal line")
        if (line > subject) fail("$name: Streamly's line is ${line} sp beside the mail rows' ${subject} sp subjects")
        val head = size(ScreenShots.plainText("to add to Renewals", substring = true), "the Renewals box's lead")
        if (head > lead) fail("$name: the Renewals box's lead is ${head} sp beside the ten-minute inbox's ${lead} sp")
    }

    private fun assertWrapsWhole(name: String, core: MekaCore) {
        val lines = core.mailFinds.value?.rows.orEmpty().map { it.line } +
            core.mailNeeds.value?.rows.orEmpty().map { it.line }
        ScreenShots.assertNoLoneWords(compose, name, lines)
        ScreenShots.assertNoDotEndingALine(compose, name, lines)
        ScreenShots.assertNoDotStartingALine(compose, name, lines)
    }

    /**
     * Walk-through A27 (2026-11-14): a mail row's sender starts on the box's text line (the ten-minute inbox's words),
     * the chips slide to the screen's edge rather than being cut at the gutter, and on the open Fold Close all sits at
     * the page's right edge, not mid-screen at the end of the left column.
     */
    private fun assertEdges(name: String) {
        fun left(text: String) = compose.onAllNodes(ScreenShots.plainText(text, substring = true), useUnmergedTree = true)
            .fetchSemanticsNodes().firstOrNull()?.boundsInRoot ?: fail("$name: no \"$text\" on screen")
        val dp = compose.density.density
        val sender = left(ShotMailToAnswer.emails[0].from).left
        val lead = left("Ten-minute inbox").left
        if (kotlin.math.abs(sender - lead) / dp > 1.5f) {
            fail("$name: the mail row's sender starts ${((sender - lead) / dp).toInt()} dp off the ten-minute inbox's words")
        }
        val screen = compose.onNodeWithTag("screen").fetchSemanticsNode().boundsInRoot
        val chips = compose.onNodeWithTag(NEEDS_YOU_CHIPS_TAG).fetchSemanticsNode().boundsInRoot
        val columns = compose.onAllNodesWithTag(NEEDS_YOU_RIGHT_TAG).fetchSemanticsNodes().isNotEmpty()
        val edge = if (columns) screen.width / 2 else screen.right
        if (chips.right < edge - 1f) fail("$name: the chips stop ${((edge - chips.right) / dp).toInt()} dp short of the edge (cut at the gutter)")
        assertChipLines(name)
        if (columns) {
            val action = compose.onNodeWithTag(NEEDS_YOU_HEADER_ACTION_TAG, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            if (action.right < screen.right - 40f * dp) fail("$name: Close all ends ${((screen.right - action.right) / dp).toInt()} dp from the page's right edge")
            if (action.top > left("Needs you").bottom) fail("$name: Close all isn't level with \"Needs you\"")
        }
    }

    /**
     * Walk-through A22 (2026-12-01): the filter chips stay one line where they fit (the closed Fold's All · Decide ·
     * Reply · FYI · Mail 138 used to leave "Mail" alone on a second row), never leave one chip alone under a fuller
     * line, and each is a whole 48 dp target across.
     */
    private fun assertChipLines(name: String) {
        val dp = compose.density.density
        val bounds = NeedsYouFilter.entries.map { f ->
            compose.onAllNodesWithTag(needsYouChipTag(f), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot
                ?: fail("$name: no ${f.label} chip")
        }
        bounds.zip(NeedsYouFilter.entries).forEach { (b, f) ->
            if (b.width / dp < 47.5f) fail("$name: the ${f.label} chip is ${(b.width / dp).toInt()} dp across, under a 48 dp target")
        }
        val lines = bounds.groupBy { (it.top / dp).toInt() }.toSortedMap().values.map { it.size }
        if (lines.size > 1 && lines.last() == 1) fail("$name: the last chip sits alone on its own row ($lines)")
        val wide = compose.onNodeWithTag("screen").fetchSemanticsNode().boundsInRoot.width / dp
        if (wide < 600f && lines.size > 1) fail("$name: the chips wrap onto ${lines.size} rows on the closed Fold ($lines)")
    }

    /**
     * Walk-through A17's leftover (2026-11-17): Mail to answer is one box like To decide: the gap under its head is the
     * head's own colour, not the screen's, and its rounded foot closes the box as wide as the head.
     */
    /**
     * Found and fixing week 10, A9 slice 2 (g01 1, g02 8): beside Mail's lead, its count, the pager's arrows and any
     * initials are marked as in ink, and nothing but a lead is gold.
     */
    private fun assertMailChromeInInk(name: String) {
        fun marked(on: Boolean) = SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, on)
        val count = compose.onAllNodes(hasText("$toAnswerCount") and marked(false), useUnmergedTree = true).fetchSemanticsNodes()
        if (count.isEmpty()) fail("$name: Mail's count \"$toAnswerCount\" isn't marked as in ink")
        listOf("Previous page", "Next page").forEach { label ->
            if (compose.onAllNodes(hasContentDescription(label) and marked(true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
                fail("$name: the pager's $label is gold")
            }
        }
        val gold = compose.onAllNodes(marked(true), useUnmergedTree = true).fetchSemanticsNodes()
        if (gold.size > 1) fail("$name: ${gold.size} things marked gold, want the one lead at most")
    }

    private val toAnswerCount get() = ShotMailToAnswer.toAnswer

    private fun assertMailOneBox(name: String) {
        val list = compose.onAllNodes(hasTestTag(NEEDS_YOU_LIST_TAG)).onFirst()
        list.performScrollToKey("group-${NeedsYouGroup.MAIL.id}")
        turns()
        fun head() = compose.onAllNodes(hasTestTag(NEEDS_YOU_GROUP_TAG) and hasContentDescription(NeedsYouGroup.MAIL.title, substring = true),
            useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot
        val h = head() ?: fail("$name: no Mail to answer box")
        val shot = compose.onNodeWithTag("screen").captureToImage().asAndroidBitmap()
        val dp = compose.density.density
        val x = (h.left + 4 * dp).toInt()
        val inHead = shot.getPixel(x, ((h.top + h.bottom) / 2f).toInt())
        val inGap = shot.getPixel(x, (h.bottom + 4 * dp).toInt())
        if (inGap != inHead) fail("$name: the screen shows through between Mail to answer's head and what's in it")
        // Walk-through 2026-11-22 A17 (g2a 7): the ten-minute inbox's strip ran to the box's edges, Start on its border.
        compose.onAllNodes(hasTestTag(NEEDS_YOU_MAIL_LEAD_TAG), useUnmergedTree = true).fetchSemanticsNodes()
            .firstOrNull()?.boundsInRoot?.let { lead ->
                if ((lead.left - h.left) / dp < 7.5f || (h.right - lead.right) / dp < 7.5f)
                    fail("$name: the ten-minute inbox's strip isn't 8 dp in from Mail to answer's sides")
            }
        // Walk-through 2026-12-06 A15 (g1a 2): Mail's filled Start sat under To decide's gold answer; the page keeps one gold.
        val lit = compose.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, true),
            useUnmergedTree = true).fetchSemanticsNodes().size
        if (lit > 1) fail("$name: $lit gold things on Needs you around Mail to answer, not one")
        list.performScrollToKey("${NeedsYouGroup.MAIL.id}-box-end")
        turns()
        val top = head()?.bottom ?: Float.NEGATIVE_INFINITY
        val end = compose.onAllNodes(hasTestTag(NEEDS_YOU_BOX_END_TAG), useUnmergedTree = true).fetchSemanticsNodes()
            .map { it.boundsInRoot }.filter { it.top > top }.minByOrNull { it.top } ?: fail("$name: Mail to answer's box has no foot")
        if (kotlin.math.abs(end.left - h.left) > 1f || kotlin.math.abs(end.right - h.right) > 1f)
            fail("$name: Mail to answer's foot isn't as wide as its head")
        list.performScrollToIndex(0)
        turns()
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

    private fun shows(m: SemanticsMatcher) = compose.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()

    /**
     * Scrolls Needs you's own list ([NEEDS_YOU_LIST_TAG]) until a node matching [m] is composed, then returns the
     * matches (failing with [what] if none). Never performScrollToNode (with the clock paused it asks a lazy list's
     * animated scroll for ever): each step asks for 60 % of the list's height and runs the clock; at most 20 steps
     * down, then 40 up, so it always ends.
     */
    private fun reach(name: String, m: SemanticsMatcher, what: String): SemanticsNodeInteractionCollection {
        if (!shows(m)) {
            // On the open Fold the mail sits in the right column's own list.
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
        if (n.fetchSemanticsNodes().isEmpty()) {
            fail("$name: no $what; on screen:\n" + ScreenShots.texts(compose).joinToString("\n") { "- $it" })
        }
        return n
    }

    /** Taps the first node [matcher] finds that answers a tap, scrolling the list to it first. */
    private fun tap(name: String, what: String, matcher: SemanticsMatcher) {
        reach(name, matcher and hasClickAction(), "\"$what\" to tap")[0].performSemanticsAction(SemanticsActions.OnClick)
    }

    /** Every button, checkbox and tab drawn answers a 48 dp touch. */
    private fun assertTouchTargets(name: String) {
        val tappable = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button) or
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox) or
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
        val small = compose.onAllNodes(hasClickAction() and tappable)
            .fetchSemanticsNodes()
            .filter { it.size.height / compose.density.density < 47.5f }
            .map { n ->
                val label = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
                    ?: n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: "?"
                "\"$label\" ${(n.size.height / compose.density.density).toInt()} dp"
            }
        if (small.isNotEmpty()) fail("$name: buttons under 48 dp to tap:\n" + small.joinToString("\n") { "- $it" })
    }

    private fun row(core: MekaCore, id: String) = core.mailNeeds.value?.rows?.firstOrNull { it.id == id }
    private fun spokenDone(core: MekaCore, id: String) =
        MailRowActionRules.spoken(MailRowAction.DONE, row(core, id) ?: fail("no email $id on From your mail"))
    private fun onCard(core: MekaCore, id: String) = row(core, id) != null
    private fun find(core: MekaCore, id: String) = core.mailFinds.value?.rows?.firstOrNull { it.id == id }

    /**
     * Works by hand, Needs you's mail cards: every pill a 48 dp touch; Done on the first email takes it off the card;
     * ⋯ More on the other unfolds Snooze (a 48 dp touch too), and Snooze takes it off till tomorrow; Add puts Streamly
     * on Renewals and Not needed clears Safe Drive.
     */
    private fun mailByHand(core: MekaCore) {
        val name = "needs-you-mail-by-hand"
        assertTouchTargets(name)

        tap(name, MailNeedsRules.DONE, hasContentDescription(spokenDone(core, lunch)))
        // Flaked on CI (run 49727204749): the undo bar stays 5 s, and [until]'s settle and the reshoot spend 4 of them, so a
        // slow core let it go before it was checked. This waits in real time, a frame at a time (2.6 s of the clock at most).
        fun undoBar() = compose.onAllNodesWithTag(os.meka.android.calendar.UNDO_BAR_TAG, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        var waited = 0
        while ((onCard(core, lunch) || !undoBar()) && waited++ < 160) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(25)
            compose.mainClock.advanceTimeBy(16)
        }
        if (onCard(core, lunch)) fail("$name: Done left \"Are you free for lunch on Friday?\" on From your mail")
        // Walk-through 2026-11-15 A12 ("needs-you mail-by-hand = mail"): the shot was cover-dark-mail's opening screen;
        // it is taken again once Done has taken the first email off the card.
        ScreenShots.reshootAfterHand(compose, "needs-you", "cover-dark-mail-by-hand")
        // Walk-through 2026-11-22 A12: "Done · archived at Navilife's next check  Undo" sat over Safe Drive's cut quote,
        // its fragments showing above the bar; the bar's backdrop now covers its gaps.
        if (!ScreenShots.assertUndoBackdrop(compose, name)) fail("$name: no undo bar after Done on \"Are you free for lunch on Friday?\"")

        val other = row(core, consent) ?: fail("$name: \"Year 3 trip to the museum\" left From your mail with Done on the other email")
        openRow(name, consent)
        tap(name, MailRowActionRules.MORE, hasContentDescription(MailRowActionRules.moreSpoken(false, other)))
        val snooze = hasContentDescription(MailRowActionRules.spoken(MailRowAction.SNOOZE, other))
        until { shows(snooze and hasClickAction()) }
        assertTouchTargets(name) // Waiting for, Snooze, Always tidy… under More
        tap(name, MailNeedsRules.SNOOZE, snooze)
        until { !onCard(core, consent) }
        if (onCard(core, consent)) fail("$name: Snooze left \"Year 3 trip to the museum\" on From your mail")

        val add = find(core, streamly) ?: fail("$name: no Streamly on Renewals from your mail")
        tap(name, add.addLabel, hasContentDescription(add.addSpoken))
        until { find(core, streamly) == null }
        if (find(core, streamly) != null) fail("$name: ${add.addLabel} left Streamly on Renewals from your mail")
        // Flaked once on CI (run 43653721578): the find had gone but Lists' view didn't hold the renewal yet.
        fun onRenewals() = core.listsView.value.renewals.let { it.attention + it.upcoming + it.later }
        until { onRenewals().any { it.title == "Streamly" } }
        if (onRenewals().none { it.title == "Streamly" }) fail("$name: ${add.addLabel} didn't put Streamly on Renewals")

        val drop = find(core, safeDrive) ?: fail("$name: no Safe Drive on Renewals from your mail")
        assertTouchTargets(name)
        tap(name, drop.notNeededLabel, hasContentDescription(drop.notNeededSpoken))
        until { find(core, safeDrive) == null }
        if (find(core, safeDrive) != null) fail("$name: ${drop.notNeededLabel} left Safe Drive on Renewals from your mail")
        assertTouchTargets(name)
    }

    /**
     * Walk-through 2026-12-06 A15 (g1a 3): with no AI connected, Mail to answer's bar holds "No drafts ⓘ" where Draft
     * replies would be; a tap unfolds how replies work without it, and a second tap folds it away.
     */
    private fun aiInfoByHand(core: MekaCore) {
        val name = "cover-dark-mail-ai-info"
        val info = hasContentDescription(AiFeatureRules.infoSpoken(AiFeature.DRAFTS)) and hasClickAction()
        fun lineShown() = compose.onAllNodes(hasTestTag(MAIL_AI_LINE_TAG), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        reach(name, info, "\"${MailSendAllRules.aiInfoLabel(true)}\" on Mail to answer")
        if (lineShown()) fail("$name: the AI's line is open before its ⓘ is tapped")
        // Found and fixing, week 10, A10 (g01 5): at the foot of Mail to answer, "No drafts ⓘ" ends the box with no band
        // under it: its drawn pill sits NeedsYouGroupRules.BOX_LAST_GAP_DP over the box's edge (it was about 40 dp).
        val n = core.mailNeeds.value ?: fail("$name: no mail to answer")
        if (core.mailChases.value == null && n.snoozedLine == null && n.heldLine == null) {
            // The box's list starts at Mail to answer, so its pill and the box's edge under it are both laid out.
            val right = compose.onAllNodesWithTag(NEEDS_YOU_RIGHT_TAG).fetchSemanticsNodes().isNotEmpty()
            compose.onAllNodes(hasTestTag(if (right) NEEDS_YOU_RIGHT_TAG else NEEDS_YOU_LIST_TAG)).onFirst().performScrollToKey("mail-needs")
            turns(500)
            val d = compose.density.density
            // Its whole tap, unclipped: the spare under the pill hangs past the list item, which boundsInRoot would cut.
            val tap = compose.onAllNodes(info, useUnmergedTree = true).fetchSemanticsNodes().first()
            val tapBottom = tap.positionInRoot.y + tap.size.height
            // The pill is its words' line and 8 dp over and under them, centred in its 48 dp tap.
            val line = os.meka.android.designsystem.MekaType.itemMeta.lineHeight.value * compose.density.fontScale
            val pillBottom = tapBottom - ((48f - line - 16f) / 2f).coerceAtLeast(0f) * d
            val edge = compose.onAllNodesWithTag(NEEDS_YOU_BOX_END_TAG, useUnmergedTree = true).fetchSemanticsNodes()
                .map { it.boundsInRoot }.filter { it.top >= pillBottom - 1 }.minByOrNull { it.top }?.bottom
                ?: fail("$name: no box edge under \"No drafts ⓘ\"")
            val under = (edge - pillBottom) / d
            val want = NeedsYouGroupRules.BOX_LAST_GAP_DP
            if (kotlin.math.abs(under - want) > 3) fail("$name: \"No drafts ⓘ\" ends Mail to answer in a band: ${under.toInt()} dp to the box's edge, not $want")
        }
        if (shows(hasText(MailSendAllRules.draftLabel(core.mailNeeds.value?.rows?.size ?: 0) ?: "Draft replies to", substring = true)))
            fail("$name: Draft replies sits beside \"No drafts ⓘ\"")
        tap(name, "No drafts ⓘ", info)
        turns()
        if (!lineShown()) fail("$name: tapping \"No drafts ⓘ\" didn't unfold the AI's line")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("needs-you", name))
        if (!shows(hasText("Nothing is drafted", substring = true))) fail("$name: the unfolded line doesn't say nothing is drafted")
        tap(name, "No drafts ⓘ", info)
        turns()
        if (lineShown()) fail("$name: a second tap on \"No drafts ⓘ\" didn't fold the AI's line away")
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverMailAiInfoByHand() { aiInfoByHand(shoot("cover-dark-mail-ai-info")) }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverMail() { shoot("cover-dark-mail") }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverMailLight() { shoot("cover-light-mail", ThemeChoice.LIGHT) }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverMailByHand() { mailByHand(shoot("cover-dark-mail-by-hand")) }

    /**
     * Travel mode, bookings from email: a confirmed flight on the trip he typed sits in its box ("Found in your mail",
     * never "renewals"), counted as "1 to add"; Add puts it on the trip and the box goes.
     */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverMailBooking() {
        val name = "cover-dark-mail-booking"
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, ThemeChoice.DARK)
        val subject = "Your booking confirmation ABC123"
        val b = MailBookingRules.read("Airline", null, subject, "Flight BA478 to Barcelona Sat 14 Nov 2026 07:40", received).singleOrNull()
            ?: fail("$name: no flight read from \"$subject\"")
        val id = MailBookingRules.findId("acc1", b)
        serverWrite(EntityTypes.MAIL_FIND, id, MailBookingRules.serverFields(b, "Personal", subject, received))
        val core = MekaCore(
            householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = Server(SyncService(serverOps)),
            secureRandom = Random(41), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
        )
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            core.addTrip("Barcelona 14–18 Nov")
            if (!core.syncNow()) fail("$name: the stand-in server didn't sync")
            core.tick()
        }
        if (find(core, id) == null) fail("$name: the flight isn't offered on the Barcelona trip")
        NeedsYouGroupStore.save(context, NeedsYouGroup.entries.toSet())
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) { NeedsYouRoute(core) }
            }
        }
        turns()
        compose.waitForIdle()
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("needs-you", name))
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        fun showing(t: String) = compose.onAllNodes(ScreenShots.plainText(t, substring = true), useUnmergedTree = true)
            .fetchSemanticsNodes().isNotEmpty()
        if (!showing(NeedsYouGroupRules.FINDS_TITLE)) fail("$name: the box isn't named \"${NeedsYouGroupRules.FINDS_TITLE}\"")
        if (!showing("1 to add") || showing("1 renewal")) fail("$name: the header counts the flight as a renewal")
        // Week 9 A13 (g01 14): the flight's line wrapped "Sat 14 Nov 07:40 · / ref ABC123 · for Barcelona" and the box's
        // lead "… · nothing goes / on until you tap"; each wraps at a dot and drops it.
        val flight = find(core, id)!!.line
        val dotted = listOf(flight, MailBookingRules.headline(1))
        if (ScreenShots.texts(compose).none { os.meka.core.domain.DotBreak.plain(it).contains(os.meka.core.domain.DateGlue.plain(flight)) }) fail("$name: \"$flight\" isn't on the flight's row")
        ScreenShots.assertNoDotStartingALine(compose, name, dotted)
        ScreenShots.assertNoDotEndingALine(compose, name, dotted)
        tap(name, MailRenewalRules.ADD, hasContentDescription("Add Flight BA478 to Barcelona"))
        until { find(core, id) == null }
        if (find(core, id) != null) fail("$name: Add left the flight in Needs you")
        val lines = core.tripsView.value.rows.singleOrNull()?.timeline?.flatMap { it.lines }.orEmpty()
        if (lines.none { "BA478" in it.text }) fail("$name: the flight isn't on the trip")
    }

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerMail() {
        shoot("inner-dark-mail")
        val name = "inner-mail"
        // Walk-through 2026-12-20 A7 (g01 1): with only mail waiting (the right column) the left column said "Nothing to
        // decide / Still waiting on you: …" loose beside a gold check, saying the header again; it is a card as the right
        // column's empty one, as wide as its column, and the empty page's line and its habits stay off.
        if (compose.onAllNodes(hasText(NeedsYouStackRules.NOTHING_TO_DECIDE)).fetchSemanticsNodes().isNotEmpty())
            fail("$name: \"${NeedsYouStackRules.NOTHING_TO_DECIDE}\" is loose in the left column beside the mail")
        if (compose.onAllNodes(hasText(NeedsYouStackRules.STILL_WAITING, substring = true)).fetchSemanticsNodes().isNotEmpty())
            fail("$name: \"${NeedsYouStackRules.STILL_WAITING} …\" repeats the header")
        val card = compose.onAllNodes(hasTestTag(NEEDS_YOU_LEFT_EMPTY_TAG), useUnmergedTree = true).fetchSemanticsNodes().singleOrNull()
            ?: fail("$name: the empty left column has no \"${NeedsYouLayoutRules.LEFT_EMPTY}\" card")
        val right = compose.onNodeWithTag(NEEDS_YOU_RIGHT_TAG).fetchSemanticsNode().boundsInRoot
        if (card.boundsInRoot.right > right.left + 1f) fail("$name: the left column's card isn't in the left column")
        if (card.boundsInRoot.width < right.width * 0.8f) fail("$name: the left column's card is ${card.boundsInRoot.width} wide beside a ${right.width} column")
    }
}
