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
import os.meka.android.today.NEEDS_YOU_LIST_TAG
import os.meka.android.today.NeedsYouRoute
import os.meka.core.domain.NeedsYouLayoutRules
import os.meka.android.today.NEEDS_YOU_RIGHT_EMPTY_TAG
import os.meka.android.today.NEEDS_YOU_RIGHT_TAG
import os.meka.android.today.NEEDS_YOU_COLUMNS_TAG
import os.meka.android.today.NEEDS_YOU_GROUP_TAG
import os.meka.android.today.NEEDS_YOU_BOX_END_TAG
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.graphics.asAndroidBitmap
import os.meka.core.domain.NeedsYouGroup
import os.meka.core.domain.NeedsYouGroupRules
import androidx.compose.ui.test.hasTestTag
import os.meka.core.domain.BoardFeedRules
import os.meka.core.domain.DecisionCard
import os.meka.core.domain.NeedsYouMeanwhileRules
import os.meka.core.domain.NeedsYouStackRules
import os.meka.core.domain.ObligationKind
import os.meka.core.domain.RenewalRepeat
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore
import kotlin.random.Random
import kotlin.test.fail

/**
 * The quality gate, slice 6 (build plan: "the same shots for every other screen, Needs you next"): the Needs you tab on
 * the Fold's cover screen (the stack alone) and inner screen (the stack beside the task's detail), empty, with one card
 * and with a full stack (two overdue tasks, one due today with no time planned, a renewal due from Lists, and a reminder
 * due tomorrow that stays out of To decide), Dark and Light. Saved under `needs-you/` (the `fold-screens` artifact, then the `screens` branch's
 * docs/screens/fold/needs-you/) and read for nonsense on screen and for card titles cut before they can be read.
 * Invented tasks only (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class NeedsYouScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London
    private val hour = 3_600_000L

    private fun core(): MekaCore = MekaCore(
        householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
        secureRandom = Random(11), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    private companion object { const val SETTLE_MS = 3_000L }

    private enum class Fill { EMPTY, ONE, MANY }

    /** The task cards' titles in each fill (a stack shows its top card, so the others aren't required on screen). */
    private fun titles(fill: Fill): List<String> = when (fill) {
        Fill.EMPTY -> emptyList()
        Fill.ONE -> listOf("Renew the parking permit")
        Fill.MANY -> listOf("Renew the parking permit", "Send the football kit money", "Call the garage about the brakes")
    }

    private fun shoot(name: String, fill: Fill, theme: ThemeChoice = ThemeChoice.DARK): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        val core = core()
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            if (fill != Fill.EMPTY) {
                val permit = core.addTask("Renew the parking permit")
                core.setDue(permit, now - 24 * hour) // yesterday 17:15
            }
            if (fill == Fill.MANY) {
                val kit = core.addTask("Send the football kit money")
                core.setDue(kit, now - 3 * 24 * hour)
                val garage = core.addTask("Call the garage about the brakes")
                core.setDue(garage, now + 2 * hour) // 19:15 today, no time planned
                core.addRenewal("Car insurance", ObligationKind.INSURANCE, core.todayEpochDay(), RenewalRepeat.YEARLY, null, null)
                val passport = core.addTask("Check the passport dates")
                core.setReminder(passport, now + 16 * hour) // 09:15 tomorrow
            }
            core.tick()
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    NeedsYouRoute(core)
                }
            }
        }
        compose.mainClock.advanceTimeBy(SETTLE_MS)
        compose.waitForIdle()
        // Shot first, so a failing screen is still in the `fold-screens` artifact to look at.
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("needs-you", name))
        ScreenShots.assertSensible(compose, name)
        // Walk-through 2026-12-01 A21: every link, pill, tick and pager circle takes a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        ScreenShots.assertReadable(compose, name, titles(fill), mustShow = false)
        ScreenShots.assertShows(compose, name, "Needs you")
        when (fill) {
            // The empty stack says so in words, never just an empty box.
            Fill.EMPTY -> ScreenShots.assertShows(compose, name, NeedsYouStackRules.EMPTY_LINE)
            // The top card is the first overdue task, and says why it's here.
            else -> {
                // The top card as the core orders the stack (the cards behind it draw as the face alone).
                val topTitle = top(core)?.title ?: fail("$name: no card on the stack")
                ScreenShots.assertShows(compose, name, topTitle)
                ScreenShots.assertShows(compose, name, "Overdue")
                // The card hugs its words: its padding (24 dp) and a little more under the title, no empty band.
                ScreenShots.assertHugs(compose, name, NeedsYouStackRules.TOP_CARD_TAG, topTitle, maxGapDp = 32f)
                assertNoPile(name, NeedsYouStackRules.ordered(core.needsYouStack.value, emptyList()).size)
                // Needs you bugs (2026-11-10): the moves are the buttons only, never again as a hint line on the card.
                if (compose.onAllNodes(hasText(" · ← ", substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
                    fail("$name: the card repeats its moves as a hint line")
                }
                ScreenShots.assertShows(compose, name, "↑ Open")
            }
        }
        // Walk-through 2026-12-13 A10 (g1a 7): To decide holds decisions only; the reminder due tomorrow (Coming up) is
        // no longer drawn in its box under the stack.
        if (fill == Fill.MANY) {
            if (shows(hasText(NeedsYouMeanwhileRules.COMING_LABEL.uppercase()))) fail("$name: Coming up is still inside To decide")
            if (shows(hasText("Check the passport dates"))) fail("$name: the reminder due tomorrow is still inside To decide")
        }
        return core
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
     * Walk-through 2026-11-15 A17: To decide's head and its cards were two boxes with the screen showing through the
     * list's gap between them. Open, the box is one surface: a point in the gap under the head (in its left inset, clear
     * of any words) is the head's own colour, not the screen's, and the box's rounded foot is under it, as wide as the head.
     */
    /**
     * Walk-through 2026-12-01 A16 (g2a 5, g2b 4): To decide showed "Go through" and "Done →" both filled gold. It has one
     * gold button: the stack's Done →, the first answer; From your lists' Go through is outlined in gold beside it.
     */
    private fun assertOneGold(name: String) {
        val gold = compose.onAllNodes(hasTestTag(os.meka.android.today.DECIDE_GOLD_TAG), useUnmergedTree = true).fetchSemanticsNodes().size
        if (gold != 1) fail("$name: To decide has $gold gold buttons, not 1")
        val lead = compose.onAllNodes(hasTestTag(os.meka.android.today.NEEDS_YOU_LISTS_LEAD_TAG), useUnmergedTree = true).fetchSemanticsNodes()
        if (lead.isEmpty()) fail("$name: no From your lists row to check")
        val outlined = compose.onAllNodes(hasTestTag(os.meka.android.today.DECIDE_OUTLINED_TAG), useUnmergedTree = true).fetchSemanticsNodes()
        if (outlined.none { o -> lead.any { l -> l.boundsInRoot.contains(o.boundsInRoot.center) } })
            fail("$name: Go through isn't outlined while the stack's Done → waits")
        // Walk-through 2026-12-06 A15 (g1a 2): the old check counted only filled pills, so a gold outline, gold words
        // and the gold "To a day…" passed. Every answer and To a day… is now marked: exactly one is gold.
        val lit = compose.onAllNodes(SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, true), useUnmergedTree = true)
            .fetchSemanticsNodes().size
        if (lit != 1) fail("$name: To decide draws $lit gold things, not the one lead")
        val marked = compose.onAllNodes(SemanticsMatcher.keyIsDefined(os.meka.android.ask.LitGoldKey), useUnmergedTree = true)
            .fetchSemanticsNodes().size
        if (marked < 2) fail("$name: only $marked of To decide's answers checked for gold")
        if (compose.onAllNodes(hasText("Done →"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) fail("$name: no Done → on the stack")
    }

    /**
     * Walk-through 2026-12-01 A20 (g2a 6): the cards behind the top one read as a pile, not a stray shape: each sits
     * inside the top card's sides (narrower, never wider) and shows at most its even lip under it.
     */
    /**
     * Walk-through 2026-12-06 A13 (g1b 3): the pile's lips under the top card still read as a stray rounded shape, so
     * none is drawn: just under the card's foot, its middle is the same colour as just inside its left edge (a card
     * behind, narrower than the top one, would fill the middle and not the edge), and "N more waiting" says the rest.
     */
    private fun assertNoPile(name: String, cards: Int) {
        val dp = compose.density.density
        val top = compose.onAllNodes(hasTestTag(NeedsYouStackRules.TOP_CARD_TAG), useUnmergedTree = true).fetchSemanticsNodes()
            .firstOrNull()?.boundsInRoot ?: fail("$name: no top card")
        val shot = compose.onNodeWithTag("screen").captureToImage().asAndroidBitmap()
        val y = (top.bottom + 4 * dp).toInt().coerceAtMost(shot.height - 1)
        val middle = shot.getPixel(((top.left + top.right) / 2f).toInt(), y)
        val edge = shot.getPixel((top.left + 3 * dp).toInt(), y)
        if (middle != edge) fail("$name: something is drawn under the top card's foot (a pile shape)")
        if (cards > 1 && compose.onAllNodes(hasText(" more waiting", substring = true)).fetchSemanticsNodes().isEmpty())
            fail("$name: the cards behind the top one aren't said (\"N more waiting\")")
    }

    private fun assertDecideOneBox(name: String) = assertOneBox(name, NeedsYouGroup.DECIDE, "decide-box-end")

    /**
     * The same for any open group (A17's leftover, 2026-11-17: Messages, FYI, Group chats and the mail boxes): its head,
     * the gap under it and its rounded foot are one surface. [endKey] is the foot's key in the list.
     */
    private fun assertOneBox(name: String, group: NeedsYouGroup, endKey: String) {
        val title = group.title
        if (group != NeedsYouGroup.DECIDE) {
            compose.onAllNodes(hasTestTag(NEEDS_YOU_LIST_TAG)).onFirst().performScrollToKey("group-${group.id}")
            compose.mainClock.advanceTimeBy(SETTLE_MS)
            compose.waitForIdle()
        }
        val head = compose.onAllNodes(hasTestTag(NEEDS_YOU_GROUP_TAG) and hasContentDescription(title, substring = true),
            useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot ?: fail("$name: no $title box")
        val shot = compose.onNodeWithTag("screen").captureToImage().asAndroidBitmap()
        val dp = compose.density.density
        val x = (head.left + 4 * dp).toInt()
        val inHead = shot.getPixel(x, ((head.top + head.bottom) / 2f).toInt())
        val inGap = shot.getPixel(x, (head.bottom + 4 * dp).toInt())
        val screen = shot.getPixel((head.left / 2f).toInt().coerceAtLeast(0), ((head.top + head.bottom) / 2f).toInt())
        if (inHead == screen) fail("$name: $title's head is the screen's colour, so the check can't tell")
        if (inGap != inHead) fail("$name: the screen shows through between $title's head and what's in it")
        // Walk-through 2026-11-22 A17 (g2a 7): To decide's top card sat on the box's edges, Done → on its border; a card
        // in a box sits 8 dp in from both its sides.
        if (group == NeedsYouGroup.DECIDE) {
            compose.onAllNodes(hasTestTag(NeedsYouStackRules.TOP_CARD_TAG), useUnmergedTree = true).fetchSemanticsNodes()
                .firstOrNull()?.boundsInRoot?.let { card ->
                    val inLeft = (card.left - head.left) / dp
                    val inRight = (head.right - card.right) / dp
                    if (inLeft < 7.5f || inRight < 7.5f)
                        fail("$name: To decide's top card is ${inLeft.toInt()} dp and ${inRight.toInt()} dp in from the box's sides, not 8")
                }
        }
        // The foot may sit below the screen's edge: scroll to it, look, and scroll back for the rest of the test.
        val list = compose.onAllNodes(hasTestTag(NEEDS_YOU_LIST_TAG)).onFirst()
        list.performScrollToKey(endKey)
        compose.mainClock.advanceTimeBy(SETTLE_MS)
        compose.waitForIdle()
        // The foot nearest below this group's head is its own (a later group's foot sits further down).
        val headNow = compose.onAllNodes(hasTestTag(NEEDS_YOU_GROUP_TAG) and hasContentDescription(title, substring = true),
            useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot
        val ends = compose.onAllNodes(hasTestTag(NEEDS_YOU_BOX_END_TAG), useUnmergedTree = true).fetchSemanticsNodes()
            .map { it.boundsInRoot }.filter { headNow == null || it.top > headNow.bottom }.sortedBy { it.top }
        if (ends.isEmpty()) fail("$name: $title's box has no foot")
        val end = ends.first()
        if (kotlin.math.abs(end.left - head.left) > 1f || kotlin.math.abs(end.right - head.right) > 1f)
            fail("$name: $title's foot isn't as wide as its head")
        list.performScrollToIndex(0)
        compose.mainClock.advanceTimeBy(SETTLE_MS)
        compose.waitForIdle()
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
            val list = compose.onNodeWithTag(NEEDS_YOU_LIST_TAG)
            val step = list.fetchSemanticsNode().size.height * 0.6f
            for (dy in List(20) { step } + List(40) { -step }) {
                if (shows(m)) break
                list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, dy) }
                compose.mainClock.advanceTimeBy(1_000)
            }
            turns(500)
        }
        val n = compose.onAllNodes(m)
        if (n.fetchSemanticsNodes().isEmpty()) fail("$name: no $what")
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

    /**
     * Found and fixing, week 10, A10 (g01 5): one overdue task alone in To decide ends the box with its "To a day…" pill,
     * the drawn pill NeedsYouGroupRules.BOX_LAST_GAP_DP over the box's edge (its tap's spare 8 dp made a band of about 32 dp).
     */
    private fun toDayEndsBox(name: String, core: MekaCore) {
        if (core.needsYouStack.value.working.isNotEmpty()) fail("$name: a task being worked on sits under the stack; the check needs it alone")
        val pill = compose.onAllNodes(hasTestTag("touch-pill") and
            androidx.compose.ui.test.hasAnyAncestor(hasTestTag(os.meka.android.today.TEXT_ACTION_PILL_TAG)), useUnmergedTree = true)
            .fetchSemanticsNodes().firstOrNull()?.boundsInRoot ?: fail("$name: no To a day… pill under the card")
        val d = compose.density.density
        val edge = compose.onAllNodes(hasTestTag(NEEDS_YOU_BOX_END_TAG), useUnmergedTree = true).fetchSemanticsNodes()
            .map { it.boundsInRoot }.filter { it.top >= pill.bottom - 1 }.minByOrNull { it.top }?.bottom
            ?: fail("$name: no box edge under To a day…")
        val under = (edge - pill.bottom) / d
        val want = NeedsYouGroupRules.BOX_LAST_GAP_DP
        if (kotlin.math.abs(under - want) > 3) fail("$name: To a day… ends To decide in a band: ${under.toInt()} dp to the box's edge, not $want")
    }

    /** The card on top of the stack as the screen orders it (nothing set aside in these tests). */
    private fun top(core: MekaCore): DecisionCard? = NeedsYouStackRules.ordered(core.needsYouStack.value, emptyList()).firstOrNull()

    private fun inStack(core: MekaCore, id: String) = core.needsYouStack.value.cards.any { it.id == id }

    /** Open's detail is up (its Close shows), then Close takes it away again. */
    private fun openedThenClosed(name: String, title: String) {
        val close = hasText("Close") and hasClickAction()
        until { shows(close) }
        if (!shows(close)) fail("$name: opening \"$title\" showed no detail")
        compose.onAllNodes(close)[0].performSemanticsAction(SemanticsActions.OnClick)
        until { !shows(close) }
        if (shows(close)) fail("$name: Close left \"$title\"'s detail open")
    }

    /**
     * Works by hand, Needs you (the full stack on the cover screen): every button and tick answers a 48 dp touch;
     * ← Tomorrow moves the top card's task to tomorrow and the next card rises; To a day… unfolds its day chips (each a
     * 48 dp touch) and a chip puts the task on that day, off the stack; ↑ Open opens the task's detail and Close shuts
     * it; Done → finishes the task.
     */
    private fun needsYouByHand(core: MekaCore) {
        val name = "needs-you-by-hand"
        assertTouchTargets(name)

        val first = top(core) ?: fail("$name: no card on the stack")
        tap(name, "Tomorrow", hasText(NeedsYouStackRules.buttonLabels(first)[0]))
        until { !inStack(core, first.id) }
        if (inStack(core, first.id)) fail("$name: ← ${first.laterLabel} left \"${first.title}\" on the stack")
        until { compose.onAllNodes(hasText(first.title)).fetchSemanticsNodes().isEmpty() }
        assertTouchTargets(name) // the undo bar's Undo too

        val second = top(core)?.takeIf(BoardFeedRules::canSendToDay) ?: fail("$name: no task card to send to a day")
        // Walk-through 2026-12-20 A14 (g01 10): To a day… is a pill under the card, not bare words.
        if (compose.onAllNodes(hasContentDescription(BoardFeedRules.needsSpoken(second.title)) and hasTestTag(os.meka.android.today.TEXT_ACTION_PILL_TAG))
                .fetchSemanticsNodes().isEmpty()) fail("$name: To a day… is bare words, not a pill")
        tap(name, BoardFeedRules.TO_DAY, hasContentDescription(BoardFeedRules.needsSpoken(second.title)))
        val day = core.needsYouFeedDays().firstOrNull() ?: fail("$name: no days to offer")
        val chip = hasContentDescription("${day.spoken}: ${second.title}")
        until { shows(chip and hasClickAction()) }
        assertTouchTargets(name)
        tap(name, day.label, chip)
        until { !inStack(core, second.id) }
        if (inStack(core, second.id)) fail("$name: the ${day.label} chip left \"${second.title}\" on the stack")

        val third = top(core)?.takeIf { it.taskId != null } ?: fail("$name: no task card left to open")
        tap(name, "Open", hasText(NeedsYouStackRules.buttonLabels(third)[1]))
        openedThenClosed(name, third.title)
        tap(name, "Done", hasText(NeedsYouStackRules.buttonLabels(third)[2]))
        until { !inStack(core, third.id) }
        if (inStack(core, third.id)) fail("$name: ${third.yesLabel} → left \"${third.title}\" on the stack")

        assertTouchTargets(name)
        ScreenShots.reshootAfterHand(compose, "needs-you", "cover-dark-by-hand") // Walk-through 2026-11-08 A20: three cards dealt with
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverEmpty() { shoot("cover-dark-empty", Fill.EMPTY) }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverOne() {
        val core = shoot("cover-dark-one", Fill.ONE)
        toDayEndsBox("cover-dark-one", core)
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverMany() {
        shoot("cover-dark-many", Fill.MANY)
        assertDecideOneBox("cover-dark-many")
        assertOneGold("cover-dark-many")
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverManyLight() { shoot("cover-light-many", Fill.MANY, ThemeChoice.LIGHT) }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverByHand() { needsYouByHand(shoot("cover-dark-by-hand", Fill.MANY)) }

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerEmpty() {
        shoot("inner-dark-empty", Fill.EMPTY)
        val name = "inner-dark-empty"
        if (!shows(hasTestTag(NEEDS_YOU_COLUMNS_TAG))) fail("$name: the open Fold shows one column, not two")
        if (compose.onAllNodes(hasText(NeedsYouStackRules.EMPTY_LINE, substring = true)).fetchSemanticsNodes().isEmpty())
            fail("$name: the left column's empty line isn't drawn")
        // Walk-through 2026-11-22 A15: the empty page said it three ways ("All clear", "Nothing needs you" and the right
        // column's "No FYI or tidied mail right now"); the right column now stays quiet while the whole page is empty.
        if (shows(hasText(NeedsYouLayoutRules.RIGHT_EMPTY))) fail("$name: the empty page still says \"${NeedsYouLayoutRules.RIGHT_EMPTY}\"")
    }

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerOne() { shoot("inner-dark-one", Fill.ONE) }

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerMany() { shoot("inner-dark-many", Fill.MANY) }

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerManyLight() { shoot("inner-light-many", Fill.MANY, ThemeChoice.LIGHT) }

    /**
     * The approved look on the open Fold: two columns while no task is open, To decide (the stack) on the
     * left, FYI and mail on the right (here its quiet line, as nothing is FYI or tidied), never the old empty
     * "Select something" pane; ↑ Open turns it back into the list beside the task's detail.
     */
    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerTwoColumns() {
        val core = shoot("inner-dark-two-columns", Fill.MANY)
        val name = "inner-two-columns"
        if (!shows(hasTestTag(NEEDS_YOU_COLUMNS_TAG))) fail("$name: the open Fold shows one column, not two")
        ScreenShots.assertShows(compose, name, NeedsYouLayoutRules.RIGHT_EMPTY)
        if (shows(hasText("Select something to see it here."))) fail("$name: the empty detail pane still shows")
        val right = compose.onNodeWithTag(NEEDS_YOU_RIGHT_TAG).fetchSemanticsNode().boundsInRoot
        val top = top(core) ?: fail("$name: no card on the stack")
        val card = compose.onAllNodes(hasText(top.title)).fetchSemanticsNodes().firstOrNull() ?: fail("$name: the top card isn't drawn")
        if (card.boundsInRoot.right > right.left + 1f) fail("$name: To decide isn't in the left column")
        val empty = compose.onAllNodes(hasText(NeedsYouLayoutRules.RIGHT_EMPTY)).fetchSemanticsNodes().first()
        if (empty.boundsInRoot.left < right.left - 1f) fail("$name: the right column's line isn't on the right")
        // Week 8, A13: that line is a card as wide as the column, as the left's boxes are, not loose on the page.
        val emptyCard = compose.onAllNodes(hasTestTag(NEEDS_YOU_RIGHT_EMPTY_TAG), useUnmergedTree = true).fetchSemanticsNodes().singleOrNull()
            ?: fail("$name: the right column's line isn't in a card")
        if (emptyCard.boundsInRoot.width < right.width * 0.8f) fail("$name: the right column's card is ${emptyCard.boundsInRoot.width} wide in a ${right.width} column")
        // Week 8, A14: the two columns' first cards start level (the empty card sat 4 dp higher than To decide).
        val decideTop = compose.onAllNodes(hasTestTag(NEEDS_YOU_GROUP_TAG) and hasContentDescription(NeedsYouGroup.DECIDE.title, substring = true),
            useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot?.top ?: fail("$name: no To decide box")
        if (kotlin.math.abs(decideTop - emptyCard.boundsInRoot.top) > 1f)
            fail("$name: the right column's card starts at ${emptyCard.boundsInRoot.top}, To decide at $decideTop")
        tap(name, "Open", hasText(NeedsYouStackRules.buttonLabels(top)[1]))
        until { !shows(hasTestTag(NEEDS_YOU_COLUMNS_TAG)) }
        if (shows(hasTestTag(NEEDS_YOU_COLUMNS_TAG))) fail("$name: opening a task kept the two columns")
        // Walk-through 2026-11-22 A4: the overdue card's sheet said "When Today"; its When row now reads as the card does.
        if (top.kind == os.meka.core.domain.DecisionKind.OVERDUE) {
            if (!shows(hasContentDescription("When, ${top.why}"))) fail("$name: the overdue task's When row doesn't say \"${top.why}\"")
            if (shows(hasContentDescription("When, Today"))) fail("$name: the overdue task's When row still says Today")
        }
        // Walk-through 2026-11-15 A12 ("inner many = two-columns = two-columns-boxed"): the opening shot was byte for byte
        // inner-dark-many, so it is dropped and the state only this test reaches is shot instead: the task open beside
        // the list after ↑ Open.
        // Week 8, A15: one gold on the screen; the card's Done → is it, so the sheet's Done beside it is in ink.
        ScreenShots.assertTaskSheetGold(compose, "inner-dark-task-open", doneIsGold = false)
        ScreenShots.reshootAfterHand(compose, "needs-you", "inner-dark-task-open")
        java.io.File(ScreenShots.path("needs-you", "inner-dark-two-columns")).delete()
    }

    /**
     * Grouped and folding, slice 3: the open Fold's two columns are boxes too. To decide's box sits in the left column,
     * open, with the stack under it; the header's Close all closes every box in both columns (the top card goes) and
     * says Open all, which brings it back. The after-work card is To decide's foot line, never a card in Messages.
     */
    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerTwoColumnsBoxed() {
        val core = shoot("inner-dark-two-columns-boxed", Fill.MANY)
        val name = "inner-two-columns-boxed"
        if (!shows(hasTestTag(NEEDS_YOU_COLUMNS_TAG))) fail("$name: the open Fold shows one column, not two")
        val right = compose.onNodeWithTag(NEEDS_YOU_RIGHT_TAG).fetchSemanticsNode().boundsInRoot
        val heads = compose.onAllNodes(hasTestTag(NEEDS_YOU_GROUP_TAG), useUnmergedTree = true).fetchSemanticsNodes()
        if (heads.isEmpty()) fail("$name: no box heads in the open Fold's columns")
        val decide = compose.onAllNodes(hasTestTag(NEEDS_YOU_GROUP_TAG) and hasContentDescription(NeedsYouGroup.DECIDE.title, substring = true),
            useUnmergedTree = true).fetchSemanticsNodes().firstOrNull() ?: fail("$name: no To decide box")
        if (decide.boundsInRoot.right > right.left + 1f) fail("$name: To decide's box isn't in the left column")
        assertDecideOneBox(name)
        val top = top(core) ?: fail("$name: no card on the stack")
        ScreenShots.assertShows(compose, name, top.title)
        assertTouchTargets(name)
        tap(name, NeedsYouGroupRules.CLOSE_ALL, hasText(NeedsYouGroupRules.CLOSE_ALL))
        until { compose.onAllNodes(hasText(top.title)).fetchSemanticsNodes().isEmpty() }
        if (shows(hasText(top.title))) fail("$name: Close all left To decide open")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("needs-you", "inner-dark-two-columns-closed"))
        // Walk-through 2026-11-15 A12: the opening shot was inner-dark-many again; the closed boxes are what this shows.
        java.io.File(ScreenShots.path("needs-you", "inner-dark-two-columns-boxed")).delete()
        tap(name, NeedsYouGroupRules.OPEN_ALL, hasText(NeedsYouGroupRules.OPEN_ALL))
        until { shows(hasText(top.title)) }
        if (!shows(hasText(top.title))) fail("$name: Open all didn't open To decide again")
    }
}
