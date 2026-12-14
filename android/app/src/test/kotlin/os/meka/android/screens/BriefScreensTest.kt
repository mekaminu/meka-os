package os.meka.android.screens

import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasAnyAncestor
import os.meka.android.notify.NOTIFY_CHOICE_SHEET_TAG
import os.meka.core.domain.BriefLength
import os.meka.core.domain.BriefLengthChoiceRules
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.unit.dp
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
import os.meka.android.today.BriefPane
import os.meka.android.today.BRIEF_TOPICS_ROW_TAG
import os.meka.android.today.BRIEF_AI_INFO_TAG
import os.meka.android.today.BRIEF_AI_LINE_TAG
import os.meka.android.today.BRIEF_END_TAG
import os.meka.android.today.BRIEF_READ_LINE_TAG
import androidx.compose.ui.test.performClick
import os.meka.core.domain.NewsChoiceRules
import os.meka.core.domain.NewsTopics
import os.meka.core.domain.AboutField
import os.meka.core.domain.EntityTypes
import os.meka.core.domain.EventFields
import os.meka.core.domain.HabitTiming
import os.meka.core.domain.HeadlineFields
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.MekaSchema
import os.meka.core.facade.MekaCore
import os.meka.core.sync.FieldValue
import os.meka.core.sync.HlcClock
import os.meka.core.sync.InMemoryReplicaStore
import os.meka.core.sync.InMemoryServerOpStore
import os.meka.core.sync.Op
import os.meka.core.sync.PullRequest
import os.meka.core.sync.PushRequest
import os.meka.core.sync.Replica
import os.meka.core.sync.ReplicaStore
import os.meka.core.sync.SyncService
import os.meka.core.sync.SyncTransport
import os.meka.core.sync.fv
import kotlin.random.Random
import kotlin.test.fail
import os.meka.android.today.BRIEF_SECTION_CARD_TAG

/**
 * The quality gate, slice 46 (build plan: "the rest of Ask's places", Brief next): the morning brief on the Fold's
 * cover and inner screens at 07:40 on a Wednesday with nothing on, one event and a full morning (an office day, an
 * overdue task and three for today, a long meeting at a place, something to chase today, a habit, a fast running,
 * headlines from three topics, one with no link), Dark and Light, plus the full morning's foot on the cover screen.
 * Saved under `brief/` and read for nonsense, cut lines, broken words, split dates, times and numbers, a word left
 * alone and a dot starting or ending a line. By hand: Topics opens the topic chips and a chip turns a topic on, Done
 * folds them away; a length chip picks Short; a task's circle completes it; Got it marks the brief read and leaves
 * Done. Events are written as the calendar mirror writes them, headlines as the server's feed does. Invented data
 * only (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class BriefScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val london = TimeZone.of("Europe/London")
    private val now = 1_792_564_800_000L // Wed 21 Oct 2026, 07:40 in London

    private fun at(h: Int, m: Int = 0) = LocalDateTime(2026, 10, 21, h, m).toInstant(london).toEpochMilliseconds()

    private companion object { const val SETTLE_MS = 3_000L }

    private enum class Fill { EMPTY, ONE, MANY }

    private val longTitle = ShotLife.PLANNING.title

    /** Midnight UTC on 2026-10-[day], as the calendar mirror writes an all-day event's start and end. */
    private fun utcMidnight(day: Int) = LocalDateTime(2026, 10, day, 0, 0).toInstant(TimeZone.UTC).toEpochMilliseconds()

    /** [minute] minutes after midnight on 2026-10-[day] in London. */
    private fun atDay(day: Int, minute: Int) = LocalDateTime(2026, 10, day, minute / 60, minute % 60).toInstant(london).toEpochMilliseconds()

    private val ops = InMemoryServerOpStore()
    private val serverClock = HlcClock("server", { now })
    private var n = 0

    private fun headline(id: String, title: String, topic: String, agoMin: Long, source: String, url: String? = "https://news.example/$id") {
        listOfNotNull(
            HeadlineFields.TITLE to FieldValue.Text(title),
            url?.let { HeadlineFields.URL to FieldValue.Text(it) },
            HeadlineFields.SOURCE to FieldValue.Text(source),
            HeadlineFields.TOPIC to FieldValue.Text(topic),
            HeadlineFields.PUBLISHED_AT to FieldValue.Int64(now - agoMin * 60_000L),
            HeadlineFields.REMOVED to FieldValue.Bool(false),
        ).forEach { (field, value) ->
            ops.append(Op("srv${n++}", "hh", EntityTypes.HEADLINE, id, field, value, serverClock.now(), emptyList(), "server"))
        }
    }

    /** Navilife's server, as far as the brief asks it: sync (the headlines it mirrors). */
    private inner class Server : SyncTransport {
        val service = SyncService(ops)
        override suspend fun push(request: PushRequest) = service.push(request)
        override suspend fun pull(request: PullRequest) = service.pull(request)
    }

    private fun seed(store: ReplicaStore, fill: Fill) {
        if (fill == Fill.EMPTY) return
        var k = 0
        val mirror = Replica("hh", "server", HlcClock("server", { now }), store, MekaSchema) { "seed${k++}" }
        fun event(e: ShotLife.WeekEvent) =
            mirror.commitLocal(EntityTypes.EVENT, e.id, buildMap {
                put(EventFields.TITLE, e.title.fv())
                if (e.allDay) {
                    put(EventFields.START_AT, utcMidnight(e.day).fv()); put(EventFields.END_AT, utcMidnight(e.day + 1).fv())
                    put(EventFields.ALL_DAY, true.fv())
                } else {
                    put(EventFields.START_AT, atDay(e.day, e.startMin).fv()); put(EventFields.END_AT, atDay(e.day, e.endMin).fv())
                }
                put(EventFields.PROVIDER, "google".fv()); put(EventFields.ACCOUNT, "jordan@example.com".fv())
                put(EventFields.CALENDAR, e.calendar.fv())
                e.place?.let { put(EventFields.LOCATION, it.fv()) }
            })
        event(ShotLife.SWIM)
        if (fill != Fill.MANY) return
        // The shots' one week (ShotLife, walk-through A8): the Calendar and the bedside show these same events.
        ShotLife.WEEK.drop(1).forEach(::event)
        // Walk-through 2026-11-22 A2: Today's Wednesday has the book fair and the late dinner too; so does the brief's.
        (ShotLife.WEDNESDAY - ShotLife.WEEK.toSet()).forEach(::event)
        headline("top-0", "Rail fares to rise less than expected next year", "top", 40, "BBC News")
        headline("world-0", "Leaders meet to agree a new climate fund", "world", 95, "BBC News")
        headline("ai-0", "A new open model tops the coding charts", "ai", 150, "The Verge")
        // Some feeds send the headline only, with no link: it isn't a button.
        headline("top-1", "Storm warning for the coast this weekend", "top", 200, "BBC News", url = null)
    }

    private fun setUp(theme: ThemeChoice, fill: Fill): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        val store = InMemoryReplicaStore()
        seed(store, fill)
        val core = MekaCore(
            householdId = "hh", deviceId = "android", store = store, transport = if (fill == Fill.MANY) Server() else null,
            secureRandom = Random(46), timeZone = { london }, nowMs = { now },
        )
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            if (fill == Fill.MANY) {
                core.syncNow()
                core.setWorkSchedule(listOf(1, 2, 3, 4, 5), 9 * 60, 17 * 60 + 30, true)
                core.setAboutYou(AboutField.SHOWN_NAME, "Jordan")
                val today = core.weekBoard.value.todayEpochDay
                // Walk-through 2026-11-22 A2: Today's six tasks (ShotLife), the football run "with Alex" as Today has it
                // and the window cleaner that Today's "1 of 6" counts; the school reply is still open at 07:40.
                ShotLife.addWednesdayTasks(core, today)
                core.addWaiting("Quote for the new fence", "Casey", 0)
                core.addHabit("Read 20 pages", 5, HabitTiming.EVENING, 20, null)
                core.startFast(ShotLife.fastMinutesAt(7 * 60 + 40)) // the shots' one fast, from 03:45 (Fasting's too)
            }
            // Found and fixing week 7, A1 (g5 7): the "one" brief is Today's "one" day: the swimming lesson and the MOT to book.
            if (fill == Fill.ONE) core.addOnBoardSized(ShotLife.ONE_TASK, core.weekBoard.value.todayEpochDay, 30)
            core.tick()
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) { BriefPane(core, onClose = {}) }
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

    /**
     * Scrolls the pane to [matcher]; the clock runs while it does (a lazy list's scroll waits for a frame). The pane is
     * the one lazy list (its chip rows scroll sideways too, so it's found by its scroll-to-index action).
     */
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

    private fun check(core: MekaCore, name: String, atTop: Boolean = true) {
        compose.waitForIdle()
        // Shot first, so a failing screen is still in the `fold-screens` artifact to look at.
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("brief", name))
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertNoBrokenWords(compose, name)
        // Walk-through 2026-12-01 A21: every pill, row, link and glyph on screen takes a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        ScreenShots.assertDatesWhole(compose, name)
        ScreenShots.assertClocksWhole(compose, name)
        ScreenShots.assertNumbersWhole(compose, name)
        if (atTop) assertGoldOnlyOnGotIt(name, atLeastMarked = 2)
        // Walk-through 2026-12-06 A15 (g5 11, g7 12): how the brief is read without the AI is help behind Listen's ⓘ,
        // never two open sentences on the page.
        if (compose.onAllNodes(hasText("Navilife's AI", substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
            fail("$name: the AI line is open on the page, not behind Listen's ⓘ")
        val v = core.briefView.value
        // The greeting by the core's clock (07:40), at the top; a shot scrolled to the foot has left it behind.
        if (atTop) ScreenShots.assertShows(compose, name, "Good morning")
        val lines = listOfNotNull(
            listOfNotNull(v.dateLabel, v.workLine).joinToString(" · "), v.protectedLine, v.weatherLine, v.school?.text,
            v.focusMore, v.needsYouLine, v.daySummary, v.planLine, v.pressureLine, v.waitingHead, v.habitsShown, v.fastingShown,
            "“${v.oneLiner}”",
        ) + v.asks.map { it.line } + v.waiting.map { it.meta } + v.headlines.map { it.meta } + v.attention.mapNotNull { it.detail } +
            // Walk-through 2026-11-15, A15 (g3a 15): the Focus task's "…football run with / Sam" and headlines ending on a
            // lone "fund" or "weekend": titles and captions go down whole too.
            (v.focusLines + v.dayLines).flatMap { listOfNotNull(it.title, it.caption) } + v.headlines.map { it.title } +
            v.attention.map { it.title } + v.waiting.map { it.title }
        ScreenShots.assertNoLoneWords(compose, name, lines)
        // Walk-through 2026-12-01, A20 (g3a 7): the cover's "Quarterly planning with / the design / and engineering leads".
        ScreenShots.assertNoEarlyBreaks(compose, name, (v.focusLines + v.dayLines).map { it.title })
        ScreenShots.assertNoDotStartingALine(compose, name, lines)
        ScreenShots.assertNoDotEndingALine(compose, name, lines)
        ScreenShots.assertReadable(compose, name, v.dayLines.map { it.title } + v.headlines.map { it.title }, mustShow = false)
        assertInCards(name, v)
        // Topics is a real row: 48 dp to tap, like News's.
        compose.onAllNodes(hasTestTag(BRIEF_TOPICS_ROW_TAG)).fetchSemanticsNodes().firstOrNull()?.let { topics ->
            val touchDp = topics.boundsInRoot.height / compose.density.density
            if (touchDp < 47.5f) fail("$name: Topics is ${touchDp.toInt()} dp tall to tap (at least 48)")
        }
    }

    /**
     * Walk-through 2026-11-22, A17 (g3b 10): the Brief was plain stacked text on black. Its sections' headings, rows and
     * lines are each drawn inside a card, the words at least 16 dp in from its edge. Words scrolled away are skipped.
     */
    private fun assertInCards(name: String, v: os.meka.core.domain.MorningBriefView) {
        val cards = compose.onAllNodes(hasTestTag(BRIEF_SECTION_CARD_TAG), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
        if (cards.isEmpty()) fail("$name: nothing on the Brief is drawn as a card")
        val words = listOf("TODAY", "HEADLINES") +
            (if (v.waiting.isEmpty()) emptyList() else listOf("WAITING ON")) +
            (if (v.attention.isEmpty()) emptyList() else listOf("ON YOUR LISTS")) +
            (v.focusLines + v.dayLines).map { LoneWordGlue.kept(it.title) } + v.headlines.map { LoneWordGlue.kept(it.title) } +
            v.waiting.map { LoneWordGlue.kept(it.title) } + v.attention.map { LoneWordGlue.kept(it.title) } + LoneWordGlue.kept(v.daySummary)
        var seen = 0
        words.distinct().forEach { text ->
            val word = compose.onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot ?: return@forEach
            if (word.height <= 0f) return@forEach
            seen++
            val card = cards.firstOrNull { it.left <= word.left && it.right >= word.right && it.top <= word.top && it.bottom >= word.bottom }
                ?: fail("$name: \"$text\" sits bare on the page, not inside a card")
            val inset = (word.left - card.left) / compose.density.density
            if (inset < 15f) fail("$name: \"$text\" starts ${inset.toInt()} dp from its card's edge, not 16")
        }
        if (seen == 0) fail("$name: none of the Brief's sections were on screen to check")
    }

    private fun shoot(name: String, fill: Fill, theme: ThemeChoice = ThemeChoice.DARK) {
        val core = setUp(theme, fill)
        val v = core.briefView.value
        if (!v.dateLabel.startsWith("Wed")) fail("$name: the brief is for \"${v.dateLabel}\", not today (Wed)")
        check(core, name)
        when (fill) {
            Fill.EMPTY -> {
                // Nothing on: the day says so, never "0 events".
                if (v.dayLines.isNotEmpty()) fail("$name: nothing on, but ${v.dayLines.size} rows in Today")
                ScreenShots.assertShows(compose, name, LoneWordGlue.kept(v.daySummary))
            }
            Fill.ONE -> {
                if (v.dayLines.none { it.title == "Swimming lesson" }) fail("$name: the swimming lesson isn't in Today (${v.dayLines.map { it.title }})")
                ScreenShots.assertShows(compose, name, "Swimming lesson")
                if ((v.focusLines + v.dayLines).none { it.title == ShotLife.ONE_TASK }) fail("$name: Today's one task \"${ShotLife.ONE_TASK}\" isn't in the brief")
            }
            Fill.MANY -> {
                if (v.workLine == null) fail("$name: an office Wednesday, but no work line")
                if (v.headlines.size != 4) fail("$name: ${v.headlines.size} headlines, not the four from Top stories, World and AI (chosen by default)")
                if (v.fastingLine == null) fail("$name: a fast is running, but the brief doesn't say so")
                if (v.waitingLine == null) fail("$name: a chase today, but nothing waiting")
                // Walk-through 2026-11-08 A8: a Focus task isn't drawn again under Today, and the habit line says habit.
                val focus = v.focusLines.mapNotNull { it.taskId }.toSet()
                if (focus.isEmpty()) fail("$name: an overdue task and three for today, but no Focus")
                v.dayLines.firstOrNull { it.taskId in focus }?.let { fail("$name: \"${it.title}\" is in Focus and again under Today") }
                // Found and fixing week 6, A1 (g3a 1): the Focus's Up next is Today's Up next, whatever the ids.
                val up = v.focusLines.firstOrNull { it.caption?.startsWith("Up next") == true }?.title
                if (up != ShotLife.UP_NEXT) fail("$name: the Focus's Up next is \"$up\", Today's is \"${ShotLife.UP_NEXT}\"")
                if (v.habitsLine?.contains("habit") != true) fail("$name: the habits line \"${v.habitsLine}\" doesn't say habit, so it reads as tasks")
                assertIsTodaysWednesday(name, v)
                assertSaidOnce(name, v)
            }
        }
    }

    /**
     * Walk-through 2026-11-22 A15 on the Brief: "Waiting on 1 thing · 1 to chase today" over the one row that says
     * "chase today", "4 planned · about 3h 30m" under "4 events · 4 tasks", and "You · 1 habit to do today" over the
     * fast, as if fasting were the habit. Each is now said once, under its own label.
     */
    private fun assertSaidOnce(name: String, v: os.meka.core.domain.MorningBriefView) {
        fun drawn(text: String) = compose.onAllNodes(hasText(text, substring = true), useUnmergedTree = true).fetchSemanticsNodes().size
        v.waitingLine?.let { if (drawn(it) > 0) fail("$name: \"$it\" is said again under the WAITING ON label") }
        if (v.chaseDue <= v.waiting.count { it.state == os.meka.core.domain.DueState.DUE } && v.waitingHead != null)
            fail("$name: \"${v.waitingHead}\" counts chases the rows already say")
        v.planLine?.let { if (Regex("\\d+ planned").containsMatchIn(it)) fail("$name: \"$it\" counts the tasks again under \"${v.daySummary}\"") }
        if (drawn("Fasting · ") > 0) fail("$name: the fast says \"Fasting\" again under its FASTING label")
        if (drawn("habit to do") > 0 || drawn("habits to do") > 0) fail("$name: the habits line says habit again under its HABITS label")
    }

    /**
     * Walk-through 2026-11-22 A2 (g3a 2): the brief had four events Today's Wednesday didn't, "…football run with Sam"
     * where Today has "with Alex", and four tasks beside Today's six. The brief's day is ShotLife's Wednesday, the one
     * Today's full shots seed: every event and every task, by title, and the counts say so.
     */
    private fun assertIsTodaysWednesday(name: String, v: os.meka.core.domain.MorningBriefView) {
        val titles = v.day.map { it.title }
        val missing = ShotLife.WEDNESDAY.map { it.title }.filter { it !in titles } +
            ShotLife.WEDNESDAY_TASKS.map { it.title }.filter { it !in titles }
        if (missing.isNotEmpty()) fail("$name: Today's Wednesday has $missing, the brief doesn't (it has $titles)")
        if (v.taskCount != ShotLife.WEDNESDAY_TASKS.size) fail("$name: the brief counts ${v.taskCount} tasks, Today's day has ${ShotLife.WEDNESDAY_TASKS.size}")
        if (v.eventCount != ShotLife.WEDNESDAY.size) fail("$name: the brief counts ${v.eventCount} events, Today's day has ${ShotLife.WEDNESDAY.size}")
        // Found and fixing week 7, A9 (g5 6): the unsized Focus beside the 120-min football run said "+ 5 smaller ones".
        v.focusMore?.let {
            if ("smaller" in it) fail("$name: \"$it\" calls the football run (120 min) smaller than an unsized Focus")
        }
    }

    // ---- Shots ----

    @Test @Config(qualifiers = ScreenShots.COVER) fun coverEmpty() = shoot("cover-dark-empty", Fill.EMPTY)
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverOne() = shoot("cover-dark-one", Fill.ONE)
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverMany() = shoot("cover-dark-many", Fill.MANY)
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverManyLight() = shoot("cover-light-many", Fill.MANY, ThemeChoice.LIGHT)
    @Test @Config(qualifiers = ScreenShots.INNER) fun innerEmpty() = shoot("inner-dark-empty", Fill.EMPTY)
    @Test @Config(qualifiers = ScreenShots.INNER) fun innerMany() = shoot("inner-dark-many", Fill.MANY)

    /** The foot of the full morning on the cover screen: the headlines, the one-liner and Got it, read the same way. */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverManyFoot() {
        val name = "cover-dark-many-foot"
        val core = setUp(ThemeChoice.DARK, Fill.MANY)
        scrollTo(hasText("Got it"))
        check(core, name, atTop = false)
        ScreenShots.assertShows(compose, name, "Got it")
    }

    // ---- By hand ----

    /**
     * Walk-through week 5, A17: Topics is one "Topics" · "Barça, AI +2" row, not a Topics/Done toggle over a wall of
     * chips; it opens a sheet of ticks that stays open while he picks and Done closes it. Week 6, A11: the shot adds one
     * topic (UK, then off again) rather than taking Barça away, so the sheet keeps every topic the row names lit and the
     * row behind it names the one added. Week 7, A9 (g5 2): the shot was taken after the UK tick, so its sheet lit five
     * while every other Brief shot's row read "Barça, AI +2" (four), read as the row undercounting; the core's row was
     * right. The shot is now the sheet as it opens, its lit dots exactly the topics the row counts, and the test checks
     * they agree before the tick and again after it.
     */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun topicsOpenPickAndCloseByHand() {
        val name = "cover-dark-topics"
        val core = setUp(ThemeChoice.DARK, Fill.MANY)
        fun topics() = core.briefView.value.newsTopics
        val before = topics().filter { it.chosen }.map { it.id }
        val added = topics().first { it.id == "uk" }
        if (added.chosen) fail("$name: UK chosen before the tick")
        fun uk() = topics().first { it.id == "uk" }.chosen
        val row = NewsChoiceRules.topicsRow(topics())
        scrollTo(hasContentDescription(row.spoken))
        // No open chip of a topic left on the page, chosen or not.
        val unchosen = topics().first { !it.chosen }.label
        if (compose.onAllNodes(hasText(unchosen) and hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
            fail("$name: the \"$unchosen\" topic is an open chip on the page")
        fun sheetOpen() = compose.onAllNodes(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)).fetchSemanticsNodes().isNotEmpty()
        fun tick(label: String) = compose.onAllNodes(hasText(label) and hasClickAction() and hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)))[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        tap(name, "Topics row", hasContentDescription(row.spoken))
        until { sheetOpen() }
        if (!sheetOpen()) fail("$name: the Topics row opened no sheet")
        // The sheet lights exactly what the row counts: its two names plus "+N".
        fun litInSheet() = compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Selected, true) and hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)))
            .fetchSemanticsNodes().size
        fun rowCount(value: String) = value.split(" +").let { parts -> parts[0].split(", ").size + (parts.getOrNull(1)?.toInt() ?: 0) }
        if (litInSheet() != rowCount(row.value)) fail("$name: the sheet lights ${litInSheet()} topics but the row \"${row.value}\" counts ${rowCount(row.value)}")
        compose.waitForIdle()
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("brief", name))
        tick(added.label)
        until { uk() }
        if (!uk()) fail("$name: ticking UK didn't choose it")
        if (!sheetOpen()) fail("$name: a tick closed the Topics sheet (several may be picked)")
        // Every topic chosen before is still chosen, and the row now names one more.
        val now = topics().filter { it.chosen }.map { it.id }
        if (now != NewsTopics.ALL.map { it.id }.filter { it in before + "uk" }) fail("$name: the tick changed more than UK: $before → $now")
        val ticked = NewsChoiceRules.topicsRow(topics())
        until { litInSheet() == rowCount(ticked.value) }
        if (litInSheet() != rowCount(ticked.value)) fail("$name: after the tick the sheet lights ${litInSheet()} but the row \"${ticked.value}\" counts ${rowCount(ticked.value)}")
        tick(added.label)
        until { !uk() }
        if (uk()) fail("$name: a second tick left UK chosen")
        compose.onAllNodes(hasText("Done") and hasClickAction() and hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)))[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        until { !sheetOpen() }
        if (sheetOpen()) fail("$name: Done left the Topics sheet open")
        val after = NewsChoiceRules.topicsRow(core.briefView.value.newsTopics)
        if (compose.onAllNodes(hasContentDescription(after.spoken) and hasClickAction()).fetchSemanticsNodes().isEmpty())
            fail("$name: no \"${after.title}\" · \"${after.value}\" row after Done")
    }

    /**
     * Walk-through week 5, A17: the brief's length is a "Length" · "Standard" row opening its sheet, not an open chip
     * row; the sheet says what Short says, and picking it closes the sheet and the row says Short.
     */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun theLengthRowPicksByHand() {
        val name = "cover-dark-length"
        val core = setUp(ThemeChoice.DARK, Fill.MANY)
        if (core.briefView.value.lengths.first { it.id == "short" }.chosen) fail("$name: Short starts chosen")
        val row = BriefLengthChoiceRules.row(core.briefView.value.lengths)
        scrollTo(hasContentDescription(row.spoken))
        // No open chip of a length on the page.
        listOf("Short", "Full").forEach { l ->
            if (compose.onAllNodes(hasText(l), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) fail("$name: an open \"$l\" chip is still on the page")
        }
        fun sheetOpen() = compose.onAllNodes(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)).fetchSemanticsNodes().isNotEmpty()
        tap(name, "Length", hasContentDescription(row.spoken))
        until { sheetOpen() }
        if (!sheetOpen()) fail("$name: the row didn't open its sheet")
        val line = BriefLengthChoiceRules.line(BriefLength.SHORT)
        // The sheet keeps short words with their neighbours (no-break spaces), so read it with plain spaces.
        val says = SemanticsMatcher("reads \"$line\"") { n ->
            n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }?.replace('\u00A0', ' ') == line
        }
        if (compose.onAllNodes(says and hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
            fail("$name: the sheet doesn't say \"$line\" for Short")
        compose.onAllNodes(hasText("Short") and hasClickAction() and hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)))[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        until { !sheetOpen() && core.briefView.value.lengths.first { it.id == "short" }.chosen }
        if (sheetOpen()) fail("$name: choosing Short didn't close the sheet")
        if (!core.briefView.value.lengths.first { it.id == "short" }.chosen) fail("$name: choosing Short didn't pick it")
        val after = BriefLengthChoiceRules.row(core.briefView.value.lengths)
        if (compose.onAllNodes(hasContentDescription(after.spoken)).fetchSemanticsNodes().isEmpty()) fail("$name: the row doesn't say Short")
    }

    /** A task's circle in Today completes it, and the row leaves. */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun aTaskTicksByHand() {
        val name = "cover-dark-tick"
        val core = setUp(ThemeChoice.DARK, Fill.MANY)
        fun shown() = core.briefView.value.let { it.focusLines + it.dayLines }.filter { it.title == "Fix the gate latch" }
        if (shown().isEmpty()) fail("$name: Fix the gate latch isn't in Focus or Today")
        tap(name, "Fix the gate latch's circle", hasContentDescription("Complete Fix the gate latch"))
        until { shown().isEmpty() }
        if (shown().isNotEmpty()) fail("$name: the ticked task is still in the brief")
    }

    /**
     * Walk-through 2026-12-06 A15: with no AI connected, an ⓘ sits beside Listen; tapping it unfolds how the brief is
     * read instead, and tapping again folds it away.
     */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun theAiLineUnfoldsFromListensInfoByHand() {
        val name = "cover-dark-ai-info"
        setUp(ThemeChoice.DARK, Fill.ONE)
        until { compose.onAllNodes(hasTestTag(BRIEF_AI_INFO_TAG)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag(BRIEF_AI_LINE_TAG, useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag(BRIEF_AI_INFO_TAG).performClick()
        turns()
        compose.onNodeWithTag(BRIEF_AI_LINE_TAG, useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("brief", name))
        ScreenShots.assertShows(compose, name, "read from your day as it is")
        compose.onNodeWithTag(BRIEF_AI_INFO_TAG).performClick()
        turns()
        compose.onNodeWithTag(BRIEF_AI_LINE_TAG, useUnmergedTree = true).assertDoesNotExist()
    }

    /** Got it marks the brief read; the check shows and Done is left to close it. */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun gotItMarksReadByHand() {
        val name = "cover-dark-got-it"
        val core = setUp(ThemeChoice.DARK, Fill.ONE)
        if (core.briefView.value.seenToday) fail("$name: the brief starts read")
        tap(name, "Got it", hasText("Got it"))
        until { core.briefView.value.seenToday }
        if (!core.briefView.value.seenToday) fail("$name: Got it didn't mark the brief read")
        // The shot waits for the page to show it read (Done in place of Got it, the check over it) and brings that into
        // view: once it was taken first and was byte for byte the unread cover-dark-one (ci run 45898873718).
        until { compose.onAllNodes(hasText("Done") and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
        // Walk-through 2026-12-13 A7 (g5a 6): the shot scrolls to the page's end, so Done is seen whole with its gap
        // under it, never cut at the screen's edge.
        scrollTo(hasTestTag(BRIEF_END_TAG))
        turns()
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("brief", name))
        ScreenShots.assertShows(compose, name, "Done")
        // One "✓ Read for today" line over Done, not a second ✓ pill that reads as another button.
        compose.onNodeWithTag(BRIEF_READ_LINE_TAG, useUnmergedTree = true).assertExists()
        val ticks = compose.onAllNodes(hasText("✓"), useUnmergedTree = true).fetchSemanticsNodes().size
        if (ticks != 1) fail("$name: $ticks ✓ marks at the foot, want 1")
        val screen = compose.onNodeWithTag("screen").fetchSemanticsNode().boundsInRoot
        val done = compose.onAllNodes(hasText("Done") and hasClickAction()).fetchSemanticsNodes().first().boundsInRoot
        val gap = with(compose.density) { 16.dp.toPx() }
        if (done.bottom > screen.bottom - gap) fail("$name: Done ends ${screen.bottom - done.bottom}px from the screen's edge, want at least 16 dp")
        // Walk-through 2026-12-06 A15: once read, the ✓ is the one gold; Done is quiet.
        assertGoldOnlyOnGotIt(name, atLeastMarked = 1)
    }

    /**
     * Walk-through 2026-12-06 A15 (g5 8): the Brief had a gold Close, a gold Listen and the filled gold Got it. Only Got
     * it may be marked gold; Close, Listen and the read brief's Done are marked in the strong ink.
     */
    private fun assertGoldOnlyOnGotIt(name: String, atLeastMarked: Int) {
        val gold = compose.onAllNodes(SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, true), useUnmergedTree = true).fetchSemanticsNodes()
        val notGotIt = gold.filter { n -> n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } != "Got it" }
        if (notGotIt.isNotEmpty()) fail("$name: ${notGotIt.size} gold things beside Got it")
        val marked = compose.onAllNodes(SemanticsMatcher.keyIsDefined(os.meka.android.ask.LitGoldKey), useUnmergedTree = true).fetchSemanticsNodes().size
        if (marked < atLeastMarked) fail("$name: only $marked of Close, Listen and Done checked for gold")
    }
}
