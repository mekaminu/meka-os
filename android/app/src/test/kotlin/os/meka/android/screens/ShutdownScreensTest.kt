package os.meka.android.screens

import androidx.compose.ui.semantics.SemanticsPropertyKey
import os.meka.android.today.ShutdownGoldKey
import os.meka.android.today.ShutdownGoldInkKey
import os.meka.android.today.WakeGoldKey
import os.meka.core.domain.FeelingRules
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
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
import os.meka.android.notify.NOTIFY_CHOICE_SHEET_TAG
import os.meka.android.notify.NOTIFY_CHOICE_UNDER_TAG
import os.meka.android.today.ShutdownPane
import os.meka.android.today.SHUTDOWN_CHECK_TAG
import os.meka.core.domain.AlarmRules
import os.meka.core.domain.LocalClock
import os.meka.core.domain.EntityTypes
import os.meka.core.domain.EventFields
import os.meka.core.domain.Feeling
import os.meka.core.domain.FeelingChoiceRules
import os.meka.core.domain.ShutdownCardChoiceRules
import os.meka.core.domain.ShutdownMoveChoiceRules
import os.meka.android.today.ON_THIS_DAY_CARD_TAG
import os.meka.android.today.SHUTDOWN_FEELING_CARD_TAG
import os.meka.android.today.SHUTDOWN_MOVE_TAG
import os.meka.android.today.SHUTDOWN_SECTION_CARD_TAG
import os.meka.core.domain.MekaSchema
import os.meka.core.domain.OnThisDayRules
import os.meka.core.domain.ShutdownRules
import os.meka.core.domain.DotBreak
import os.meka.core.domain.WakeBufferChoiceRules
import os.meka.core.facade.MekaCore
import os.meka.core.sync.HlcClock
import os.meka.core.sync.InMemoryReplicaStore
import os.meka.core.sync.Replica
import os.meka.core.sync.ReplicaStore
import os.meka.core.sync.fv
import kotlin.random.Random
import kotlin.test.fail

/**
* The quality gate, slice 47 (build plan: "the rest of Ask's places", Shutdown next): Shut down the day on the Fold's
 * cover and inner screens at 19:10 on a Wednesday (work ended 17:30) with nothing done or left, one done and one left,
 * and a full evening (seven done, so "+ 1 more"; an overdue task, one planned for 14:00, one that repeats every day and
 * a long one; tomorrow an office day with a standup, a long meeting at a place and a task), Dark and Light, plus the full
 * evening's foot on the cover screen. Saved under `shutdown/` and read for nonsense, cut lines, broken words, split
 * dates, times and numbers, a word left alone, a dot starting or ending a line, and every button's touch at least
 * 48 dp. By hand: a left task's Tomorrow carries it to tomorrow; its circle completes it; Tired is kept as today's
 * feeling; the evening card's Turn off turns it off; Shut down shuts the day down. Events are written as the calendar
 * mirror writes them. Invented data only (rule 13). Slice 48 adds the shots' findings as checks: rows in the regular
 * body weight, a left task's chips right under its words, tomorrow's titles close to their times, the wake line's
 * durations whole, On this day's offer on one line, and Shut down's label centred with no empty band above it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class ShutdownScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val london = TimeZone.of("Europe/London")
    private val now = 1_792_606_200_000L // Wed 21 Oct 2026, 19:10 in London

    /** The core's clock: [now], except while the day's tasks are ticked off through the day (walk-through A12). */
    private var clock = now

    private fun at(day: Int, h: Int, m: Int = 0) = LocalDateTime(2026, 10, day, h, m).toInstant(london).toEpochMilliseconds()

    private companion object { const val SETTLE_MS = 3_000L }

    private enum class Fill { EMPTY, ONE, MANY }

    private fun seed(store: ReplicaStore, fill: Fill) {
        if (fill != Fill.MANY) return
        var k = 0
        val mirror = Replica("hh", "server", HlcClock("server", { now }), store, MekaSchema) { "seed${k++}" }
        fun event(id: String, title: String, start: Long, end: Long, place: String? = null) =
            mirror.commitLocal(EntityTypes.EVENT, id, buildMap {
                put(EventFields.TITLE, title.fv()); put(EventFields.START_AT, start.fv()); put(EventFields.END_AT, end.fv())
                put(EventFields.PROVIDER, "google".fv()); put(EventFields.ACCOUNT, "jordan@example.com".fv())
                put(EventFields.CALENDAR, "Personal".fv())
                place?.let { put(EventFields.LOCATION, it.fv()) }
            })
        // Walk-through 2026-11-22 A1 (g3b 1): tomorrow here was a standup at 09:30 and the planning meeting at 11:00, a
        // third Thursday beside Tomorrow's and the bedside's. It is ShotLife's Thursday: the parents' evening at 18:00.
        val e = ShotLife.PARENTS_EVENING
        event(e.id, e.title, at(e.day, e.startMin / 60, e.startMin % 60), at(e.day, e.endMin / 60, e.endMin % 60), e.place)
    }

    /** The theme's strong ink, read in the composition (week 10 A3: tomorrow's open tasks are drawn in it). */
    private var strongInk: androidx.compose.ui.graphics.Color = androidx.compose.ui.graphics.Color.Unspecified

    private fun setUp(theme: ThemeChoice, fill: Fill): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        val store = InMemoryReplicaStore()
        seed(store, fill)
        clock = now
        val core = MekaCore(
            householdId = "hh", deviceId = "android", store = store, transport = null,
            secureRandom = Random(47), timeZone = { london }, nowMs = { clock },
        )
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            when (fill) {
                Fill.EMPTY -> Unit
                Fill.ONE -> {
                    core.complete(core.addTask("Book the MOT"))
                    core.addTask("Fix the gate latch")
                }
                Fill.MANY -> {
                    core.setWorkSchedule(listOf(1, 2, 3, 4, 5), 9 * 60, 17 * 60 + 30, true)
                    // Found and fixing week 7, A1 (g6 1): ShotLife's Wednesday evening, the same one the bedside's own Shut
                    // down has: the school reply and six more ticked through the afternoon and evening, the rest still open.
                    ShotLife.addWednesdayEvening(core, core.weekBoard.value.todayEpochDay) { clock = it }
                    clock = now
                    // ShotLife's Thursday: the gym at 07:00 first, the school call and the water bill due.
                    ShotLife.addThursday(core, core.weekBoard.value.todayEpochDay + 1)
                }
            }
            core.tick()
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                strongInk = Meka.colors.textPrimary
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) { ShutdownPane(core, onClose = {}) }
            }
        }
        turns()
        return core
    }

    /** Runs the main looper and the frames by turns (a tap reaches the recomposer through it). */
    private fun turns(ms: Long = SETTLE_MS) {
        repeat((ms / 100).toInt()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
    }

    /** Waits (real time too: the core finishes on its own thread) until [what] holds. */
    private fun until(what: () -> Boolean) {
        var i = 0
        while (!what() && i++ < 80) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
        }
        turns(1_000)
    }

    /** Scrolls the pane (its one lazy list; the chip rows scroll sideways too) to [matcher], the clock running. */
    private fun scrollTo(matcher: SemanticsMatcher) {
        compose.mainClock.autoAdvance = true
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(matcher)
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        turns(1_000)
    }

    private fun tap(name: String, what: String, matcher: SemanticsMatcher) {
        scrollTo(matcher)
        val nodes = compose.onAllNodes(matcher and hasClickAction())
        if (nodes.fetchSemanticsNodes().isEmpty()) fail("$name: no $what to tap")
        nodes[0].performSemanticsAction(SemanticsActions.OnClick)
        turns()
    }

    /** Every button drawn answers a 48 dp touch (the chips under a left task and the wake alarm's were ~32 dp). */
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

    private fun check(core: MekaCore, name: String, atTop: Boolean = true) {
        compose.waitForIdle()
        // Shot first, so a failing screen is still in the `fold-screens` artifact to look at.
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("shutdown", name))
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertNoBrokenWords(compose, name)
        // Walk-through 2026-12-01 A21: every pill, row, link and glyph on screen takes a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        ScreenShots.assertDatesWhole(compose, name)
        ScreenShots.assertClocksWhole(compose, name)
        ScreenShots.assertNumbersWhole(compose, name)
        ScreenShots.assertDurationsWhole(compose, name)
        if (atTop) ScreenShots.assertShows(compose, name, "Shut down the day")
        val v = core.shutdownView.value
        val p = v.tomorrow
        val w = core.wakeView.value
        val h = ShutdownRules.heading(p, titled = false)
        // Walk-through 2026-12-01 A7: the suggested wake time comes before tomorrow's first thing (06:40 sat over a 07:00 gym).
        val firstMin = p.first?.time?.takeIf { it.length == 5 && it[2] == ':' }?.let { it.take(2).toInt() * 60 + it.drop(3).toInt() }
        if (firstMin != null && w.suggestion != null && w.suggestion!!.minute + w.bufferMin > firstMin)
            fail("$name: the wake alarm suggests ${LocalClock.formatMinute(w.suggestion!!.minute)} with tomorrow starting at ${p.first?.time}")
        val lines = listOfNotNull(
            v.doneCountLine, ShutdownCardChoiceRules.under(v.cardOff, v.onLeave), h.first, p.workLine, h.counts, p.weatherLine,
            p.train?.text, p.school?.text, w.line, OnThisDayRules.OFFER_LINE,
        ) + v.left.mapNotNull { it.line } + p.rows.mapNotNull { it.detail }
        ScreenShots.assertNoLoneWords(compose, name, lines)
        // Found and fixing week 10, A7 (g12 4): the wake alarm's line wraps only between its parts, never "Suggested from
        // Work at / 09:00 · …".
        ScreenShots.assertPartsWhole(compose, name, listOf(w.line))
        // Walk-through 2026-12-01, A20: the rows' titles wrapped freely ("Ring the school about the / trip"); laid for their
        // width now, no title leaves a word alone or takes more lines than its plain words.
        val titles = v.left.map { it.task.title } + p.rows.map { it.title }
        ScreenShots.assertNoLoneWords(compose, name, titles)
        ScreenShots.assertNoEarlyBreaks(compose, name, titles)
        ScreenShots.assertNoLoneFirstWord(compose, name, titles)
        ScreenShots.assertNoDotStartingALine(compose, name, lines)
        ScreenShots.assertNoDotEndingALine(compose, name, lines)
        ScreenShots.assertReadable(compose, name, v.left.map { it.task.title } + p.rows.map { it.title }, mustShow = false)
        assertTouchTargets(name)
        assertRegularWeight(name, v.left.map { it.task.title } + p.rows.map { it.title })
        // Scrolled to the foot, the Left card may have left the lazy list (its Moves are checked at the top).
        assertChipsFollowTheirTask(name, if (atTop) v.left.size else 0)
        assertTomorrowTimesClose(name, p.rows.filter { it.time != null }.map { it.title })
        assertTomorrowTasksOpen(name, p.rows)
        assertShutDownButton(name)
        assertOneGold(name, v.doneToday)
        assertInCards(name, v)
        if (compose.onAllNodes(hasText(OnThisDayRules.OFFER), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
            ScreenShots.assertOneLine(compose, name, OnThisDayRules.OFFER)
            assertInside(name, ON_THIS_DAY_CARD_TAG, listOf(OnThisDayRules.OFFER, OnThisDayRules.OFFER_LINE, OnThisDayRules.TURN_ON, OnThisDayRules.NOT_NOW))
        }
    }

    private fun layout(n: SemanticsNode): TextLayoutResult? {
        val results = mutableListOf<TextLayoutResult>()
        n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results.firstOrNull()
    }

    private fun textNodes(text: String) = compose.onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes()
    private fun dp(px: Float) = px / compose.density.density

    /** Task and tomorrow rows use the regular body weight (Fold review 2026-10-08); slice 47's shots had them bold. */
    private fun assertRegularWeight(name: String, titles: List<String>) {
        val bold = titles.distinct().flatMap { t -> textNodes(t).mapNotNull { n ->
            val w = layout(n)?.layoutInput?.style?.fontWeight ?: return@mapNotNull null
            if (w.weight > FontWeight.Normal.weight) "\"$t\" weight ${w.weight}" else null
        } }
        if (bold.isNotEmpty()) fail("$name: rows drawn heavier than body:\n" + bold.joinToString("\n") { "- $it" })
    }

    /**
     * Walk-through week 5, A17: each left task has one Move › on its own row, not an open Tomorrow · Skip · Someday chip
     * row under its words; the Move sits beside its task's title.
     */
    private fun assertChipsFollowTheirTask(name: String, left: Int) {
        listOf("Skip", "Someday").forEach { l ->
            if (compose.onAllNodes(hasText(l, substring = false) and hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
                fail("$name: an open \"$l\" chip is still on the page")
        }
        if (left == 0) return
        val moves = compose.onAllNodes(hasTestTag(SHUTDOWN_MOVE_TAG)).fetchSemanticsNodes()
        if (moves.isEmpty()) fail("$name: no Move › beside the tasks left from today")
        moves.forEach { m ->
            val spoken = m.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString().orEmpty()
            val title = spoken.removePrefix("Move ").substringBefore(". Opens")
            val t = textNodes(title).firstOrNull() ?: return@forEach
            if (m.boundsInRoot.bottom < t.boundsInRoot.top || m.boundsInRoot.top > t.boundsInRoot.bottom)
                fail("$name: \"$title\"'s Move › isn't on its row")
        }
    }

    /**
     * Walk-through 2026-11-22, A17 (g3b 10): Shut down was bare text on the page. Done today, Left from today, Tomorrow
     * and the wake alarm are each drawn inside a card: their headings, the done and left titles and tomorrow's rows sit
     * in one, the words 16 dp in from its edge. Words scrolled away are skipped.
     */
    private fun assertInCards(name: String, v: os.meka.core.domain.ShutdownView) {
        val cards = compose.onAllNodes(hasTestTag(SHUTDOWN_SECTION_CARD_TAG), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
        if (cards.isEmpty()) fail("$name: nothing on Shut down is drawn as a card")
        val words = listOf("LEFT FROM TODAY", "WAKE ALARM") + (if (v.done.isEmpty()) emptyList() else listOf("DONE TODAY")) +
            v.done.map { it.title } + v.left.map { it.task.title } + v.tomorrow.rows.map { it.title } +
            (if (v.left.isEmpty()) listOf("Nothing left from today.") else emptyList())
        var seen = 0
        words.distinct().forEach { text ->
            val word = textNodes(text).firstOrNull()?.boundsInRoot ?: return@forEach
            if (word.height <= 0f) return@forEach
            seen++
            val card = cards.firstOrNull { it.left <= word.left && it.right >= word.right && it.top <= word.top && it.bottom >= word.bottom }
                ?: fail("$name: \"$text\" sits bare on the page, not inside a card")
            val inset = dp(word.left - card.left)
            if (inset < 15f) fail("$name: \"$text\" starts ${inset.toInt()} dp from its card's edge, not 16")
        }
        if (seen == 0) fail("$name: none of Shut down's sections were on screen to check")
    }

    /**
     * Found and fixing week 9, A10 (g10 13): one task left from today stood in a 48 dp row for its Move ›, leaving about
     * 42 dp of band under its one-line title. The card now ends [ShutdownRules.LEFT_FOOT_GAP_DP] under the title, about
     * the gap from the card's label down to it.
     */
    private fun assertNoBandUnderLeft(name: String, title: String) {
        if (!ShutdownRules.MOVE_TAP_BLEEDS) fail("$name: Move › takes a 48 dp row again")
        // The title is laid glued (no-break spaces), so it's found by its plain words.
        val t = compose.onAllNodes(ScreenShots.plainText(title, substring = true), useUnmergedTree = true).fetchSemanticsNodes()
            .firstOrNull()?.boundsInRoot ?: fail("$name: \"$title\" isn't on screen")
        val label = textNodes("LEFT FROM TODAY").firstOrNull()?.boundsInRoot ?: fail("$name: no Left from today label")
        val card = compose.onAllNodes(hasTestTag(SHUTDOWN_SECTION_CARD_TAG), useUnmergedTree = true).fetchSemanticsNodes()
            .map { it.boundsInRoot }.firstOrNull { it.top <= t.top && it.bottom >= t.bottom }
            ?: fail("$name: \"$title\" isn't in a card")
        val under = dp(card.bottom - t.bottom)
        val over = dp(t.top - label.bottom)
        if (under > ShutdownRules.LEFT_FOOT_GAP_DP + 4)
            fail("$name: ${under.toInt()} dp of band under \"$title\" to its card's edge (want about ${ShutdownRules.LEFT_FOOT_GAP_DP})")
        if (under - over > 8f) fail("$name: ${under.toInt()} dp under \"$title\" but ${over.toInt()} dp over it")
        val move = compose.onAllNodes(hasTestTag(SHUTDOWN_MOVE_TAG)).fetchSemanticsNodes().firstOrNull()
            ?: fail("$name: no Move › on the row")
        if (dp(move.size.height.toFloat()) < 47.5f) fail("$name: Move › takes ${dp(move.size.height.toFloat()).toInt()} dp to tap, not 48")
    }

    /** Found and fixing week 8, A13: each of [words] sits inside the card tagged [card], never loose on the page. */
    private fun assertInside(name: String, card: String, words: List<String>) {
        val cards = compose.onAllNodes(hasTestTag(card), useUnmergedTree = true).fetchSemanticsNodes()
        if (cards.size != 1) fail("$name: ${cards.size} \"$card\" cards, not one")
        words.forEach { w ->
            val says = SemanticsMatcher("reads \"$w\"") { n ->
                n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }?.replace('\u00A0', ' ') == w
            }
            if (compose.onAllNodes(says and hasAnyAncestor(hasTestTag(card)), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
                fail("$name: \"$w\" isn't inside its card")
        }
    }

    /**
     * Found and fixing week 10, A3 (g12 2): tomorrow's tasks ("Gym before work", "Ring the school about the trip") were in
     * the done rows' grey, so open tasks looked finished. Every one of tomorrow's titles is in the strong ink, and each
     * task, not an event, has its small hollow ring on its row, just left of its title.
     */
    private fun assertTomorrowTasksOpen(name: String, rows: List<os.meka.core.domain.TomorrowRow>) {
        val rings = compose.onAllNodes(hasTestTag(os.meka.android.today.TOMORROW_OPEN_RING_TAG), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
        var seen = 0
        rows.forEach { r ->
            val title = textNodes(r.title).firstOrNull { it.boundsInRoot.height > 0f } ?: return@forEach
            val ink = layout(title)?.layoutInput?.style?.color
            if (ink != null && ink != strongInk) fail("$name: tomorrow's \"${r.title}\" is drawn in $ink, not the strong ink, so it reads as done")
            val t = title.boundsInRoot
            val ring = rings.firstOrNull { it.right <= t.left + 1f && it.top >= t.top - 4f && it.bottom <= t.bottom + 4f && t.left - it.right < 24f * compose.density.density }
            if (!r.isEvent && ring == null) fail("$name: tomorrow's task \"${r.title}\" has no open ring beside it")
            if (r.isEvent && ring != null) fail("$name: tomorrow's event \"${r.title}\" is marked as a task")
            seen++
        }
        if (rows.any { !it.isEvent } && seen > 0 && rings.isEmpty()) fail("$name: tomorrow has tasks but no open ring is drawn")
    }

    /** Tomorrow's titles start close to their times (slice 47: a 92 dp column pushed them far right). */
    private fun assertTomorrowTimesClose(name: String, titles: List<String>) {
        titles.forEach { t ->
            val title = textNodes(t).firstOrNull() ?: return@forEach
            val row = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
                .filter { it.boundsInRoot.right <= title.boundsInRoot.left && it.boundsInRoot.top in (title.boundsInRoot.top - 4f)..(title.boundsInRoot.top + 4f) }
                .maxByOrNull { it.boundsInRoot.right } ?: return@forEach
            val time = layout(row) ?: return@forEach
            val gap = dp(title.boundsInRoot.left - (row.boundsInRoot.left + time.getLineRight(0)))
            if (gap > 32f) fail("$name: \"$t\" starts ${gap.toInt()} dp after its time (at most 32)")
        }
    }

    /** Shut down's label is centred in its button, which follows the section above without a tall empty band. */
    /**
     * Walk-through 2026-12-01 A16: Shut down the day showed four gold buttons. Now Shut down is the one filled gold
     * button (none once the day is shut down); Set alarm, Lighten tomorrow and Move the rest are outlined.
     */
    private fun assertOneGold(name: String, doneToday: Boolean) {
        fun gold(key: SemanticsPropertyKey<Boolean>) =
            compose.onAllNodes(SemanticsMatcher.expectValue(key, true), useUnmergedTree = true).fetchSemanticsNodes()
        val filled = gold(ShutdownGoldKey) + gold(WakeGoldKey)
        val labels = filled.map { n -> n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } }
        if (filled.size > 1) fail("$name: ${filled.size} gold buttons on Shut down ($labels)")
        if (labels.any { it != ShutdownRules.SHUT_DOWN }) fail("$name: the gold button is $labels, not Shut down")
        if (doneToday && filled.isNotEmpty()) fail("$name: the day is shut down, but $labels is still gold")
        val outlined = compose.onAllNodes(SemanticsMatcher.expectValue(WakeGoldKey, false) and hasText("Set alarm"), useUnmergedTree = true).fetchSemanticsNodes()
        if (textNodes("Set alarm").isNotEmpty() && outlined.isEmpty()) fail("$name: Set alarm isn't outlined")
        // Walk-through 2026-12-06 A15: a gold outline or gold words still read as gold; only Shut down is gold at all.
        val inked = gold(ShutdownGoldInkKey)
        val inkedLabels = inked.map { n -> n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } }
        if (inkedLabels.any { it != ShutdownRules.SHUT_DOWN }) fail("$name: drawn in gold beside Shut down: $inkedLabels")
        val quiet = compose.onAllNodes(SemanticsMatcher.expectValue(ShutdownGoldInkKey, false), useUnmergedTree = true).fetchSemanticsNodes()
        if (textNodes("Close").isNotEmpty() && quiet.isEmpty()) fail("$name: Close isn't marked in the page's ink")
    }

    private fun assertShutDownButton(name: String) {
        val button = textNodes("Shut down").firstOrNull() ?: return
        val l = layout(button) ?: return
        val left = l.getLineLeft(0)
        // Measured inside the text's own layout: the node also holds the button's padding (CI run 1143: 88 vs 136 dp).
        val right = l.size.width - l.getLineRight(0)
        if (kotlin.math.abs(left - right) > 4f) fail("$name: Shut down's label isn't centred (${dp(left).toInt()} dp left, ${dp(right).toInt()} dp right)")
        val notNow = compose.onAllNodes(hasTestTag(ON_THIS_DAY_CARD_TAG), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull() ?: return
        // The label's node is the whole button (its padding included).
        val band = dp(button.boundsInRoot.top - notNow.boundsInRoot.bottom)
        // 24 dp above the item plus the list's 8 dp between items: 32 (slice 47 drew 64).
        if (band > 33f) fail("$name: ${band.toInt()} dp of empty band above Shut down (at most 32)")
    }

    private fun shoot(name: String, fill: Fill, theme: ThemeChoice = ThemeChoice.DARK) {
        val core = setUp(theme, fill)
        val v = core.shutdownView.value
        // With work hours (the full evening) the evening started at 17:30; without, it waits for 20:00.
        if (fill == Fill.MANY && !v.evening) fail("$name: 19:10 after work, but the evening hasn't started")
        check(core, name)
        when (fill) {
            Fill.EMPTY -> {
                if (v.left.isNotEmpty() || v.done.isNotEmpty()) fail("$name: nothing done or left, but ${v.done.size} done and ${v.left.size} left")
                ScreenShots.assertShows(compose, name, "Nothing left from today.")
            }
            Fill.ONE -> {
                if (v.done.map { it.title } != listOf("Book the MOT")) fail("$name: done today is ${v.done.map { it.title }}")
                if (v.left.map { it.task.title } != listOf("Fix the gate latch")) fail("$name: left is ${v.left.map { it.task.title }}")
                ScreenShots.assertShows(compose, name, "Book the MOT")
                ScreenShots.assertShows(compose, name, "Fix the gate latch")
                assertNoBandUnderLeft(name, "Fix the gate latch")
            }
            Fill.MANY -> {
                if (v.done.size != 7 || v.doneMore != "See all 7") fail("$name: ${v.done.size} done with \"${v.doneMore}\" (seven done)")
                // Walk-through 2026-12-01, A3: five rows, then See all as a link; never "+ 1 more".
                ScreenShots.assertShows(compose, name, "See all 7")
                if (textNodes("+ 1 more").isNotEmpty()) fail("$name: still says \"+ 1 more\"")
                if (textNodes(v.done.last().title).isNotEmpty()) fail("$name: the oldest of seven done rows shows before See all")
                if (v.left.none { it.overdue && it.line == "Overdue" }) fail("$name: the car insurance isn't overdue (${v.left.map { it.line }})")
                if (v.left.none { it.canSkip }) fail("$name: the recycling repeats, but it can't be skipped")
                if (v.left.none { it.task.title == ShotLife.LONG_TASK && it.line == "Planned 14:00" }) fail("$name: the swimming kit isn't \"Planned 14:00\" (${v.left.map { it.line }})")
                // A1 (g6 1): the bedside's Shut down on the same evening has the same day (ShotLife's Wednesday evening).
                val done = v.done.map { it.title }.toSet()
                val want = ShotLife.TICKED_AFTER_WORK + ShotLife.EVENING_EXTRAS + ShotLife.DONE_BY_EVENING
                if (done != want.toSet()) fail("$name: done today is $done, not ShotLife's Wednesday evening ($want)")
                if (v.tomorrow.workLine == null) fail("$name: tomorrow is an office Thursday, but no work line")
                if (v.firstLine?.contains("07:00") != true) fail("$name: tomorrow starts with the gym at 07:00, but the line is \"${v.firstLine}\"")
                val rows = v.tomorrow.rows.map { it.title }
                if (ShotLife.GYM !in rows || ShotLife.RING_SCHOOL !in rows) fail("$name: tomorrow isn't ShotLife's Thursday ($rows)")
                if (rows.none { it == ShotLife.PARENTS_EVENING.title }) fail("$name: no parents' evening tomorrow ($rows)")
            }
        }
    }

    // ---- Shots ----

    @Test @Config(qualifiers = ScreenShots.COVER) fun coverEmpty() = shoot("cover-dark-empty", Fill.EMPTY)
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverOne() = shoot("cover-dark-one", Fill.ONE)
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverMany() = shoot("cover-dark-many", Fill.MANY)
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverManyLight() = shoot("cover-light-many", Fill.MANY, ThemeChoice.LIGHT)
    @Test @Config(qualifiers = ScreenShots.INNER) fun innerEmpty() = shoot("inner-dark-empty", Fill.EMPTY)
    @Test @Config(qualifiers = ScreenShots.INNER) fun innerMany() = shoot("inner-dark-many", Fill.MANY)

    /** The foot of the full evening on the cover screen: the wake alarm, On this day, Shut down and the card's switch. */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverManyFoot() {
        val name = "cover-dark-many-foot"
        val core = setUp(ThemeChoice.DARK, Fill.MANY)
        scrollTo(hasText("Shut down"))
        check(core, name, atTop = false)
        ScreenShots.assertShows(compose, name, "WAKE ALARM")
        // A15 (g3a 11): the tomorrow block above already says "Tomorrow · Thu 22 Oct"; the wake alarm doesn't again.
        val said = core.wakeView.value.dayLabel
        if (compose.onAllNodes(hasTestTag("wake-day"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() || textNodes(said).isNotEmpty())
            fail("$name: \"$said\" is said again under WAKE ALARM")
    }

    /**
     * Walk-through 2026-11-22 A15 (g3a 11): Shut down's tomorrow block was four tight lines in four type sizes ("Starts at
     * 07:00 · … / Work … / Due tomorrow · Water bill £32.50 / 1 event · 2 tasks"). Now the label and the counts share one
     * row and the facts sit in the Tomorrow sheet's one card, the core's facts in its order, none saying tomorrow.
     */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun tomorrowBlockIsOneCardOfFacts() {
        val name = "cover-dark-many-tomorrow"
        val core = setUp(ThemeChoice.DARK, Fill.MANY)
        val p = core.shutdownView.value.tomorrow
        val want = ShutdownRules.shutdownFacts(p).map { it.text }
        if (want.size < 2) fail("$name: the full evening's Thursday has only ${want.size} facts ($want)")
        // Walk-through 2026-12-01 A17 (g3b 11): the first thing is one of the rows listed under the card, so the card
        // doesn't also say "Starts at 07:00 · Gym before work".
        val first = p.first ?: fail("$name: the full evening's Thursday has no first thing")
        if (want.any { it.startsWith("Starts at") }) fail("$name: the card says the first thing above its own row ($want)")
        scrollTo(hasTestTag("tomorrow-facts"))
        val card = compose.onAllNodes(hasTestTag("tomorrow-facts"), useUnmergedTree = true).fetchSemanticsNodes().singleOrNull()
            ?: fail("$name: no one card of tomorrow's facts")
        val drawn = compose.onAllNodes(hasTestTag("tomorrow-fact"), useUnmergedTree = true).fetchSemanticsNodes()
        val texts = drawn.map { n -> DotBreak.plain(n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }.orEmpty()) }
        if (texts != want) fail("$name: the card reads $texts, the core's facts are $want")
        // The card says the first thing once, as its row (the wake alarm below may name it as what the alarm is for).
        val firstSaid = compose.onAllNodes(SemanticsMatcher("says \"${first.title}\"") { n ->
            val t = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }?.replace('\u00A0', ' ')
            t == first.title || (t != null && t.startsWith("Starts at") && t.contains(first.title))
        }, useUnmergedTree = true).fetchSemanticsNodes().size
        if (firstSaid != 1) fail("$name: \"${first.title}\" is shown $firstSaid times in the tomorrow card")
        drawn.forEach { n ->
            val r = n.boundsInRoot
            if (r.top < card.boundsInRoot.top || r.bottom > card.boundsInRoot.bottom) fail("$name: a fact sits outside the card")
        }
        texts.forEach { if (it.contains("tomorrow", ignoreCase = true)) fail("$name: \"$it\" says tomorrow under the Tomorrow label") }
        if (compose.onAllNodes(hasText("Due tomorrow", substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) fail("$name: \"Due tomorrow\" is still drawn")
        // The label and the counts on the one row above the card.
        val head = ShutdownRules.heading(p, titled = false)
        val row = compose.onNodeWithTag("shutdown-tomorrow-head", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        if (row.bottom > card.boundsInRoot.top + 1f) fail("$name: the label row isn't above the card")
        listOfNotNull(head.label.uppercase(), head.counts).forEach { t ->
            val nodes = compose.onAllNodes(SemanticsMatcher("reads \"$t\"") { n ->
                n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }?.replace('\u00A0', ' ') == t
            }, useUnmergedTree = true).fetchSemanticsNodes()
            val n = nodes.singleOrNull() ?: fail("$name: \"$t\" shown ${nodes.size} times")
            val b = n.boundsInRoot
            if (b.top < row.top - 1f || b.bottom > row.bottom + 1f) fail("$name: \"$t\" isn't on the label row")
        }
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("shutdown", name))
    }

    // ---- By hand ----

    /** A left task's Tomorrow carries it: it leaves Left from today and shows in Tomorrow. */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun tomorrowCarriesItByHand() {
        val name = "cover-dark-carry"
        val core = setUp(ThemeChoice.DARK, Fill.ONE)
        // Walk-through week 5, A17: the move is one Move › on the task's row opening its sheet, not an open chip.
        val item = core.shutdownView.value.left.first { it.task.title == "Fix the gate latch" }
        fun sheetOpen() = compose.onAllNodes(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)).fetchSemanticsNodes().isNotEmpty()
        tap(name, "the gate latch's Move", hasContentDescription(ShutdownMoveChoiceRules.spoken(item)))
        until { sheetOpen() }
        if (!sheetOpen()) fail("$name: Move didn't open its sheet")
        val says = SemanticsMatcher("reads \"${ShutdownMoveChoiceRules.TOMORROW_LINE}\"") { n ->
            n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }?.replace('\u00A0', ' ') == ShutdownMoveChoiceRules.TOMORROW_LINE
        }
        if (compose.onAllNodes(says and hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
            fail("$name: the sheet doesn't say what Tomorrow does")
        compose.onAllNodes(hasText("Tomorrow", substring = false) and hasClickAction() and hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)))[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        until { !sheetOpen() && core.shutdownView.value.left.isEmpty() }
        val v = core.shutdownView.value
        if (v.left.isNotEmpty()) fail("$name: Tomorrow left the gate latch in Left from today")
        if (v.tomorrow.rows.none { it.title == "Fix the gate latch" }) fail("$name: the gate latch isn't in Tomorrow (${v.tomorrow.rows.map { it.title }})")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("shutdown", name))
        ScreenShots.assertShows(compose, name, "Nothing left from today.")
    }

    /** A left task's circle completes it; it joins Done today. */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun aTaskTicksByHand() {
        val name = "cover-dark-tick"
        val core = setUp(ThemeChoice.DARK, Fill.ONE)
        tap(name, "the gate latch's circle", hasContentDescription("Complete Fix the gate latch"))
        until { core.shutdownView.value.done.any { it.title == "Fix the gate latch" } }
        val v = core.shutdownView.value
        if (v.left.isNotEmpty()) fail("$name: the ticked task is still left (${v.left.map { it.task.title }})")
        if (v.done.none { it.title == "Fix the gate latch" }) fail("$name: the ticked task isn't in Done today")
    }

    /** Walk-through 2026-12-01, A3: Done today lists five, then See all 7 opens the other two and goes. */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun doneSeeAllByHand() {
        val name = "cover-dark-done-all"
        setUp(ThemeChoice.DARK, Fill.MANY)
        tap(name, "Done today's See all", hasTestTag(os.meka.android.today.SHUTDOWN_DONE_ALL_TAG))
        until { textNodes("Order new bins").isNotEmpty() }
        if (textNodes("See all 7").isNotEmpty()) fail("$name: See all is still there once every row shows")
    }

    /** Tired, picked in the feeling row's sheet, is kept as today's feeling and the row says it. */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun aFeelingPicksByHand() {
        val name = "cover-dark-feeling"
        val core = setUp(ThemeChoice.DARK, Fill.MANY)
        // Walk-through week 5, A17: the feeling is a row opening its sheet, not an open Good · Tired · Stretched row.
        val row = FeelingChoiceRules.row(null)
        scrollTo(hasContentDescription(row.spoken))
        listOf("Good", "Tired", "Stretched").forEach { l ->
            if (compose.onAllNodes(hasText(l), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) fail("$name: an open \"$l\" chip is still on the page")
        }
        fun sheetOpen() = compose.onAllNodes(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)).fetchSemanticsNodes().isNotEmpty()
        tap(name, "How are you feeling?", hasContentDescription(row.spoken))
        until { sheetOpen() }
        if (!sheetOpen()) fail("$name: the row didn't open its sheet")
        val line = FeelingChoiceRules.line(Feeling.TIRED)
        // The sheet keeps short words with their neighbours (no-break spaces), so read it with plain spaces.
        val says = SemanticsMatcher("reads \"$line\"") { n ->
            n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }?.replace('\u00A0', ' ') == line
        }
        if (compose.onAllNodes(says and hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
            fail("$name: the sheet doesn't say \"$line\" for Tired")
        compose.onAllNodes(hasText("Tired") and hasClickAction() and hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)))[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        until { !sheetOpen() && runBlocking { core.feelingToday() } == Feeling.TIRED }
        if (sheetOpen()) fail("$name: choosing Tired didn't close the sheet")
        if (runBlocking { core.feelingToday() } != Feeling.TIRED) fail("$name: choosing Tired didn't keep it")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("shutdown", name))
        if (compose.onAllNodes(hasContentDescription(FeelingChoiceRules.row(Feeling.TIRED).spoken)).fetchSemanticsNodes().isEmpty())
            fail("$name: the row doesn't say Tired")
        // Walk-through 2026-12-01 A16: Lighten tomorrow is outlined in gold, never a second gold fill beside Shut down.
        val offered = runBlocking { core.feelingOffer(Feeling.TIRED) }.lightenLabel != null
        if (offered) until { textNodes(FeelingRules.LIGHTEN).isNotEmpty() }
        if (offered && compose.onAllNodes(hasText(FeelingRules.LIGHTEN) and SemanticsMatcher.expectValue(ShutdownGoldKey, false), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
            fail("$name: Lighten tomorrow isn't outlined")
        if (offered) assertInside(name, SHUTDOWN_FEELING_CARD_TAG, listOf(FeelingRules.LIGHTEN, FeelingRules.LEAVE, FeelingRules.pickedLine(Feeling.TIRED)))
        assertOneGold(name, core.shutdownView.value.doneToday)
    }

    /**
     * Walk-through week 5, A17: the evening card is an "Evening card" · "On" › row opening an On · Off sheet, not a grey
     * line with a Turn off pill. Off through the sheet turns the card off, closes the sheet and the row says Off; On
     * through it again brings the card back.
     */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun theCardTurnsOffByHand() {
        val name = "cover-dark-card-off"
        val core = setUp(ThemeChoice.DARK, Fill.ONE)
        if (core.shutdownView.value.cardOff) fail("$name: the card starts off")
        listOf("Turn off", "Turn on").forEach { l ->
            // On this day's own Turn on sits in its card (week 8, A13).
            if (compose.onAllNodes(hasText(l) and !hasAnyAncestor(hasTestTag(ON_THIS_DAY_CARD_TAG)), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) fail("$name: a \"$l\" pill is still on the page")
        }
        fun sheetOpen() = compose.onAllNodes(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)).fetchSemanticsNodes().isNotEmpty()
        fun choose(label: String, off: Boolean) {
            val row = ShutdownCardChoiceRules.row(!off)
            scrollTo(hasContentDescription(row.spoken))
            tap(name, "Evening card", hasContentDescription(row.spoken))
            until { sheetOpen() }
            if (!sheetOpen()) fail("$name: the Evening card row didn't open its sheet")
            val line = if (off) ShutdownCardChoiceRules.OFF_LINE else ShutdownCardChoiceRules.ON_LINE
            val says = SemanticsMatcher("reads \"$line\"") { n ->
                n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }?.replace('\u00A0', ' ') == line
            }
            if (compose.onAllNodes(says and hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
                fail("$name: the sheet doesn't say \"$line\" for $label")
            compose.onAllNodes(hasText(label) and hasClickAction() and hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)))[0]
                .performSemanticsAction(SemanticsActions.OnClick)
            until { !sheetOpen() && core.shutdownView.value.cardOff == off }
            if (sheetOpen()) fail("$name: choosing $label didn't close the sheet")
            if (core.shutdownView.value.cardOff != off) fail("$name: choosing $label didn't set the card")
        }
        choose("Off", off = true)
        val offRow = ShutdownCardChoiceRules.row(off = true)
        scrollTo(hasContentDescription(offRow.spoken))
        if (compose.onAllNodes(hasContentDescription(offRow.spoken)).fetchSemanticsNodes().isEmpty()) fail("$name: the row doesn't say Off")
        // Found and fixing week 8, A13: what Off did sits inside the Evening card's own card, not loose under it.
        val did = ShutdownRules.cardSaid(false)
        until { compose.onAllNodes(ScreenShots.laidText(did), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        ScreenShots.assertInCard(compose, name, NOTIFY_CHOICE_UNDER_TAG, listOf(did))
        turns(1_000)
        scrollTo(hasContentDescription(offRow.spoken))
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("shutdown", name))
        choose("On", off = false)
    }

    /**
     * Walk-through 2026-11-22 A17 (g3a 5): "Time to get ready" was an open chip row whose fifth chip ran off the cover's
     * right edge. Now it is one card row ("Time to get ready" · "1 h" ›) opening a sheet of the buffers, each saying the
     * time it would suggest; a pick keeps the buffer and closes the sheet, and the row says it.
     */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun getReadyIsARowByHand() {
        val name = "cover-dark-get-ready"
        val core = setUp(ThemeChoice.DARK, Fill.MANY)
        val w = core.wakeView.value
        val row = WakeBufferChoiceRules.row(w)
        scrollTo(hasContentDescription(row.spoken))
        if (compose.onAllNodes(hasContentDescription(row.spoken)).fetchSemanticsNodes().isEmpty()) fail("$name: no \"${row.spoken}\" row")
        // No open chip of a buffer on the page.
        w.bufferChoices.filter { it != w.bufferMin }.forEach { b ->
            if (textNodes(AlarmRules.duration(b)).isNotEmpty()) fail("$name: an open \"${AlarmRules.duration(b)}\" chip is still on the page")
        }
        val pick = w.bufferChoices.first { it != w.bufferMin }
        fun sheetOpen() = compose.onAllNodes(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)).fetchSemanticsNodes().isNotEmpty()
        tap(name, "Time to get ready", hasContentDescription(row.spoken))
        until { sheetOpen() }
        if (!sheetOpen()) fail("$name: the row didn't open its sheet")
        val line = WakeBufferChoiceRules.line(w, pick)
        // The sheet keeps short words with their neighbours (no-break spaces), so read it with plain spaces.
        val says = SemanticsMatcher("reads \"$line\"") { n ->
            n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }?.replace('\u00A0', ' ') == line
        }
        if (compose.onAllNodes(says and hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
            fail("$name: the sheet doesn't say \"$line\" for ${AlarmRules.duration(pick)}")
        compose.onAllNodes(hasText(AlarmRules.duration(pick)) and hasClickAction() and hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)))[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        until { !sheetOpen() && core.wakeView.value.bufferMin == pick }
        if (sheetOpen()) fail("$name: choosing ${AlarmRules.duration(pick)} didn't close the sheet")
        if (core.wakeView.value.bufferMin != pick) fail("$name: the buffer is ${core.wakeView.value.bufferMin} min, not $pick")
        val after = WakeBufferChoiceRules.row(core.wakeView.value)
        if (compose.onAllNodes(hasContentDescription(after.spoken)).fetchSemanticsNodes().isEmpty()) fail("$name: the row doesn't say ${after.value}")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("shutdown", name))
    }

    /** Shut down calls it a day: the day is shut down on every device and the check says so. */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun shutDownByHand() {
        val name = "cover-dark-shut-down"
        val core = setUp(ThemeChoice.DARK, Fill.ONE)
        if (core.shutdownView.value.doneToday) fail("$name: the day starts shut down")
        tap(name, "Shut down", hasText("Shut down"))
        until { core.shutdownView.value.doneToday }
        if (!core.shutdownView.value.doneToday) fail("$name: Shut down didn't shut the day down")
        ScreenShots.awaitShows(compose, name, "Day shut down")
        // Walk-through 2026-12-20 A14 (g10 12): the check is a round badge, never a squashed oval.
        val check = compose.onNodeWithTag(SHUTDOWN_CHECK_TAG).fetchSemanticsNode().boundsInRoot
        if (kotlin.math.abs(check.width - check.height) > 1f) fail("$name: the shut-down check is ${check.width} x ${check.height}, not round")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("shutdown", name))
    }
}
