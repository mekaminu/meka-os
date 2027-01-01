package os.meka.android.screens

import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail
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
import os.meka.android.today.DayListPane
import os.meka.android.today.DAY_LIST_ADD_BAR_TAG
import os.meka.android.designsystem.MekaSpace
import os.meka.android.today.DAY_LIST_UNDO_TAG
import os.meka.android.today.DAY_TASK_SHEET_TAG
import os.meka.core.domain.BoardArea
import os.meka.core.domain.BoardAreaRules
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.DayListFoot
import os.meka.core.domain.DayListRow
import os.meka.core.domain.DayListRules
import os.meka.core.domain.TaskEstimateRules
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore

/**
 * The Day list, slice 1 (approved 2026-11-08), on the Fold's cover screen at 19:10 on a Wednesday with three tasks typed
 * in: the header's total and "1 of 4 done", the rows with their lengths and areas; typing "Pay the nursery 15m #money"
 * and pressing Enter adds it (Money, 15m) and clears the bar; a row's tap opens its sheet, where 1h sets the length.
 * Every button answers a 48 dp touch. Dark and Light; saved under `day-list/`. Invented data.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class DayListScreensTest {
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val london = TimeZone.of("Europe/London")
    private val now = 1_792_606_200_000L // Wed 21 Oct 2026, 19:10 in London

    private fun setUp(theme: ThemeChoice): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        val core = MekaCore(
            householdId = "hh", deviceId = "android", store = InMemoryReplicaStore().also { ShotLife.seedEvents(it, now) }, transport = null,
            secureRandom = Random(31), timeZone = { london }, nowMs = { now },
        )
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            val today = core.todayEpochDay()
            core.addToDayList("Complete feedbacks 30m #work", today)
            core.addToDayList("Call the school about Friday 15m #family", today)
            val mot = core.addToDayList("Book the MOT 15m", today)!!.ids.single()
            core.complete(mot)
            // Found and fixing week 6, A1 (g4a 1): the Calendar's Wednesday has the window cleaner at 12:00 and its
            // Thursday the gym and the school's trip; the Day list's days are the same.
            ShotLife.addWindowCleaner(core)
            ShotLife.addThursday(core, today + 1)
            core.tick()
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    DayListPane(core, onClose = {})
                }
            }
        }
        turns()
        return core
    }

    private fun turns(ms: Long = 3_000L) {
        repeat((ms / 100).toInt()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
    }

    private fun until(what: () -> Boolean) {
        var i = 0
        while (!what() && i++ < 80) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
        }
        turns(1_000)
    }

    private fun shows(text: String) = compose.onAllNodes(hasText(text, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    // Walk-through 2026-12-01 A21: every pill, row, link, chip and glyph on the Day list takes a whole 48 dp tap.
    private fun assertTouchTargets(name: String) = ScreenShots.assertWholeTargets(compose, name, everyTap = true)

    private fun assertWordsWhole(name: String) {
        ScreenShots.assertNoMidWordBreaks(compose, name)
        ScreenShots.assertReadable(compose, name, titles = ROW_TITLES, mustShow = false)
    }

    /**
     * Found and fixing week 9, A10 (g07 15): a short day left a ~200 px empty band between the hint and the add bar docked
     * at the foot. The bar now follows the list: its top is [DayListFoot.BAR_GAP_DP] under the hint's last line.
     */
    private fun assertNoBandOverAddBar(name: String) {
        val hint = compose.onNodeWithTag("day-list-hint", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val bar = compose.onNodeWithTag(DAY_LIST_ADD_BAR_TAG, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val gapDp = with(compose.density) { (bar.top - hint.bottom).toDp().value }
        assertTrue(gapDp >= 0f, "$name: the add bar overlaps the hint ($gapDp dp)")
        assertTrue(gapDp <= DayListFoot.BAR_GAP_DP + 2f, "$name: a ${gapDp.toInt()} dp band sits between the hint and the add bar")
    }

    /**
     * Week 9 A15 (g07 10, "many gold things"): the add bar's + is the Day list's one gold thing; the done row's check is
     * marked and in ink, and so is Undo while the bar is up; Close and the chips aren't gold either.
     */
    private fun assertOneGold(name: String, undo: Boolean = false) {
        fun count(m: SemanticsMatcher) = compose.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().size
        val gold = SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, true)
        val ink = SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, false)
        assertEquals(1, count(gold), "$name: not one gold thing")
        assertEquals(1, count(gold and androidx.compose.ui.test.hasTestTag(os.meka.android.today.DAY_LIST_ADD_TAG)), "$name: the one gold isn't +")
        assertTrue(count(ink) >= 2, "$name: the done check and Say them's mic aren't checked and in ink")
        if (undo) assertEquals(1, count(hasText("Undo") and ink), "$name: Undo isn't checked and in ink")
    }

    private val ROW_TITLES = listOf("Complete feedbacks", "Call the school about Friday", "Book the MOT", ShotLife.WINDOW_CLEANER)

    private fun run(theme: ThemeChoice, name: String) {
        val core = setUp(theme)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("day-list", name))
        assertTrue(shows("Complete feedbacks") && shows("Call the school about Friday") && shows("Book the MOT"), "$name: the rows aren't listed")
        assertTrue(shows("1 of 4 done"), "$name: the done line isn't shown")
        assertTrue(shows("1 h"), "$name: the day's total isn't shown")
        // Coloured tags, slice 3: "#work" and "#family" became his Office and Family tags, drawn as pills on the rows.
        assertTrue(compose.onAllNodes(androidx.compose.ui.test.hasTestTag(os.meka.android.today.TAG_PILL_TAG)).fetchSemanticsNodes().size >= 2, "$name: the tags aren't shown")
        assertTrue(shows("Paste a list") && shows("Fit times from"), "$name: Paste a list or Fit times is missing")
        // A18: Fit times starts where the rows do (it read the wall clock and offered 19:30). Walk-through 2026-11-22 A3:
        // at 19:10 the swimming lesson runs to 19:15, so the list starts after it rather than on top of it.
        assertTrue(shows("Fit times from 19:15") && shows("19:15"), "$name: Fit times doesn't start after the swimming lesson")
        assertTrue(!shows("19:10"), "$name: a task sits on top of the swimming lesson (18:30–19:15)")
        assertTrue(shows("Say them"), "$name: Say them is missing")
        assertOneGold(name)
        assertTouchTargets(name)
        assertNoBandOverAddBar(name)
        // Walk-through 2026-12-01 A3 (g4a 3): "Complet / e feed…" and "Call the / schoo…" on the cover: no title breaks
        // inside a word, and each reads whole (a short one) or at least its first words (a long one).
        assertWordsWhole(name)

        // Week 7 A4 (g4a 1): the total adds only the lengths the rows show (the window cleaner has none), so it isn't
        // "1 h 30" over 1 h on screen, and the 15 min add moves it.
        val before = core.dayList(core.weekBoard.value, core.weekBoard.value.todayEpochDay, timesOn = true)!!
        assertEquals(TaskEstimateRules.label(before.rows.sumOf { it.card.let(DayListRules::shownMinutesOf) ?: 0 }), before.total, "$name: the total counts a length no row shows")
        assertTrue(shows(before.total), "$name: the day's total isn't drawn")

        // Rapid add: Enter adds the line with its length and area, and the bar clears for the next.
        compose.onNode(hasSetTextAction()).performTextInput("Pay the nursery 15m #money")
        compose.onNode(hasSetTextAction()).performImeAction()
        // The line is drawn through LoneWordGlue (the last words held together), so look for it as drawn.
        val addedLine = LoneWordGlue.kept("Added “Pay the nursery” · 15 min")
        until { shows(addedLine) }
        assertTrue(shows(addedLine), "$name: the add isn't said")
        val day = core.weekBoard.value.day(core.weekBoard.value.todayEpochDay)!!
        val added = day.cards.single { it.title == "Pay the nursery" }
        assertEquals(15, added.task.estimateMinutes)
        assertEquals(BoardAreaRules.raw(BoardArea.MONEY), added.task.area)
        assertTrue(shows("2 of 5 done").not() && shows("1 of 5 done"), "$name: the header didn't count the new task")
        val after = core.dayList(core.weekBoard.value, core.weekBoard.value.todayEpochDay, timesOn = true)!!
        assertTrue(after.total != before.total, "$name: adding 15 min left the total at ${after.total}")
        // Found and fixing week 8, A2 (g4a 1): "1 h" became "1 h 30" for a 15 min add, because the window cleaner took a
        // 15 min guess from the word "pay", and Complete feedbacks and Call the school moved with no word. The total moves
        // by exactly the 15 min, the window cleaner still shows no length, and no row already there changes its time.
        val shownBefore = before.rows.sumOf { it.card.let(DayListRules::shownMinutesOf) ?: 0 }
        assertEquals(TaskEstimateRules.label(shownBefore + 15), after.total, "$name: a 15 min add moved the total by more")
        assertEquals(null, after.rows.single { it.title == ShotLife.WINDOW_CLEANER }.length, "$name: the window cleaner took a guess from the add")
        val timesBefore = before.rows.associate { it.id to it.time }
        assertEquals(timesBefore, after.rows.filter { it.id in timesBefore }.associate { it.id to it.time }, "$name: rows moved with no word")
        until { shows(after.total) }
        assertTrue(shows(after.total), "$name: the new total ${after.total} isn't drawn")
        // Found and fixing week 6, A14 (g4a 7): the times jumped from 19:45 to 21:30 with nothing said; the row after the
        // jump now names the dinner that is in the way, and only that row does.
        val view = core.dayList(core.weekBoard.value, core.weekBoard.value.todayEpochDay, timesOn = true)!!
        val breaks = view.rows.mapNotNull { it.breakBefore }
        // Found and fixing week 8, A1 (g4a 2): the first row also says what was on earlier (the call with Priya among it) and
        // the swimming lesson it waits for, so "Fit times from 19:15" is explained; after it, only the dinner.
        val opening = view.rows.first().breakBefore
        assertTrue(opening != null && opening.startsWith("Earlier:") && "Swimming lesson 18:30–19:15" in opening, "$name: the first row doesn't say what was on: $opening")
        // Found and fixing week 9, A4 (g07 2): the call with Priya that just ended is named (it hid behind the commute's
        // "+ 3 more"), and the line is over the row that runs first, after the lesson: the gone 12:00 window cleaner
        // sits where it runs in the plan ("now about 19:15"), so its line and the swimming lesson's agree.
        assertTrue("Call with Priya" in opening && DayListRules.TO_WORK !in opening, "$name: the earlier line hides the call: $opening")
        assertEquals("${DayListRow.ABOUT}19:15", view.rows.first().planTime, "$name: the earlier line isn't over the row that runs after the lesson")
        val planned = view.rows.filter { !it.done }.mapNotNull { it.planTime?.substringAfterLast(' ') }
        assertEquals(planned.sorted(), planned, "$name: the open rows don't read as the day runs")
        until { shows(opening) }
        assertTrue(shows(opening), "$name: the first row's line isn't drawn: $opening")
        assertEquals(listOf("Dinner with Grandma Rose 20:00–21:30"), breaks.drop(1), "$name: the jump to 21:30 isn't explained")
        until { shows(breaks.last()) }
        assertTrue(shows(breaks.last()), "$name: the dinner's line isn't drawn above the row after it")
        assertTrue(shows("Swimming lesson 18:30–19:15"), "$name: the first row's line isn't drawn")
        // Found and fixing week 9, A2 (g07 5): the 12:00 window cleaner, gone by now, says where it runs in the plan.
        val cleaner = view.rows.single { it.title == ShotLife.WINDOW_CLEANER }
        val late = cleaner.late ?: fail("$name: the window cleaner's gone 12:00 doesn't say where it runs now")
        assertEquals("${DayListRow.LATE_WAS}12:00${DayListRow.LATE_PASSED}", late, "$name: $late")
        // Week 10 A4 (g08 4): the row under "Earlier: … · Swimming lesson 18:30–19:15" shows where it runs, not 12:00.
        assertEquals("19:15", view.rows.first().slot, "$name: the first row's time column still reads ${view.rows.first().slot}")
        until { shows(late) }
        assertTrue(shows(late), "$name: the window cleaner's \"$late\" isn't drawn")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("day-list", "$name-added"))
        assertWordsWhole("$name-added")

        // A row's tap opens its sheet; 1h sets the length.
        compose.onAllNodes(hasText("Complete feedbacks", substring = true) and hasClickAction(), useUnmergedTree = false)
            .fetchSemanticsNodes().ifEmpty { fail("$name: the row can't be tapped") }
        compose.onAllNodes(hasText("Complete feedbacks", substring = true) and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        until { shows("LENGTH") && shows("MOVE TO") }
        assertTrue(shows("LENGTH") && shows("MOVE TO") && shows("Tomorrow"), "$name: the sheet didn't open")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("day-list", "$name-sheet"))
        // Walk-through 2026-11-15, A15 (g4a 14): "No estimate" sat alone on a second row; the length chips share out.
        val lengths = TaskEstimateRules.CHOICES.map { TaskEstimateRules.label(it) } + TaskEstimateRules.CLEAR
        assertTrue(ScreenShots.assertNoChipAlone(compose, "$name-sheet", labels = lengths, underTag = DAY_TASK_SHEET_TAG) >= 4, "$name-sheet: no length chips")
        compose.onAllNodes(hasText("1 h") and hasClickAction(), useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.OnClick)
        val id = day.cards.single { it.title == "Complete feedbacks" }.id
        until { core.weekBoard.value.day(day.epochDay)?.cards?.single { it.id == id }?.task?.estimateMinutes == 60 }
        assertEquals(60, core.weekBoard.value.day(day.epochDay)!!.cards.single { it.id == id }.task.estimateMinutes)
    }

    /**
     * Drag to reorder (slice 1c): each open row has a ≡ grip a screen reader can move; Move down on the first row's
     * grip puts it second on the board (Today, the board and Fit times follow), and the done row has no grip.
     */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun dragGripsReorderTheDay() {
        val core = setUp(ThemeChoice.DARK)
        // The window cleaner, timed at 12:00 (A1), stays where its time puts it; the two typed rows swap.
        val rows = core.dayList(core.weekBoard.value, core.weekBoard.value.todayEpochDay, timesOn = true)!!.rows
            .filter { it.title != ShotLife.WINDOW_CLEANER && it.title != "Book the MOT" }
        val (first, second) = rows[0].title to rows[1].title
        val grip = compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Drag to reorder $first")), useUnmergedTree = true)
        grip.assertExists()
        compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Drag to reorder Book the MOT")), useUnmergedTree = true)
            .fetchSemanticsNodes().let { assertTrue(it.isEmpty(), "the done row has a grip") }
        val down = grip.fetchSemanticsNode().config[SemanticsActions.CustomActions].single { it.label == "Move down" }
        compose.runOnIdle { down.action() }
        fun open() = core.weekBoard.value.day(core.weekBoard.value.todayEpochDay)!!.openCards.map { it.title }
        fun pair() = open().filter { it == first || it == second }
        // Flaked on CI (run 50134254673): the Undo bar stays 5 s of the test's clock and comes once the core has answered,
        // so [until] could look before it came or step past it on a slow machine. This waits in real time for both, a frame
        // of the clock at a time, then lets the bar settle.
        var waited = 0
        while ((pair() != listOf(second, first) || !shows("Undo")) && waited++ < 160) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(25)
            compose.mainClock.advanceTimeBy(16)
        }
        turns(1_000)
        assertEquals(listOf(second, first), pair())
        // Walk-through 2026-11-15 A11: the Undo bar sat over the New task field; it rises above the add bar instead.
        assertTrue(shows("Undo"), "no Undo after the move")
        val bar = compose.onNodeWithTag(DAY_LIST_UNDO_TAG, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val field = compose.onNode(hasSetTextAction()).fetchSemanticsNode().boundsInRoot
        assertTrue(bar.height > 0f, "the Undo bar isn't shown after the move")
        assertTrue(bar.bottom <= field.top + 1f, "the Undo bar covers the New task field (${bar.bottom} over ${field.top})")
        // Week 9 A10: the add bar follows the short list, and the Undo bar still rises just above it (not at the page's foot).
        val lift = with(compose.density) { (field.top - bar.bottom).toDp().value }
        assertTrue(lift <= MekaSpace.xxl.value, "the Undo bar floats $lift dp above the New task field")
        // Week 10 A4 (g08 5): the toast covered Book the MOT, the last row, leaving a sliver of it above the bar. While
        // the bar shows the list ends that much lower, so every row (and its fade-in backdrop) sits clear above it.
        val undoTop = compose.onNodeWithTag(DAY_LIST_UNDO_TAG, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top
        val lastRows = compose.onAllNodes(hasText("Book the MOT"), useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue(lastRows.isNotEmpty(), "Book the MOT isn't drawn after the move")
        lastRows.forEach { n ->
            assertTrue(n.boundsInRoot.bottom <= undoTop + 1f, "the Undo bar covers Book the MOT (${n.boundsInRoot.bottom} under ${undoTop})")
        }
        assertOneGold("fold-dark-moved", undo = true)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("day-list", "fold-dark-moved"))
    }

    /**
     * Goals with habits, step 5, by hand: today's Day list opens with "From your goals today": the goal's morning habit
     * and the other goal's next task (due in three days). Keep on the task moves it onto today's list; Drop on the
     * habit takes it off the card for today. Dark, saved as `day-list/goals-today-dark`. Invented goals.
     */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun goalsTodayByHand() {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, ThemeChoice.DARK)
        val core = MekaCore(
            householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
            secureRandom = Random(33), timeZone = { london }, nowMs = { now },
        )
        context.useCoreForScreens(core)
        val chapter = runBlocking {
            core.tick()
            val today = core.todayEpochDay()
            val year = core.addGoal("Get fitter", null, os.meka.core.domain.GoalHorizon.YEAR)
            core.addHabitTowards(year, "Stretch", avoid = false, list = os.meka.core.domain.HabitBoardRules.MORNING, perWeek = 7)
            val books = core.addGoal("Read two books", null, os.meka.core.domain.GoalHorizon.MONTH)
            val ch = core.addTask("Chapter 1")
            core.setTaskGoal(ch, books)
            core.setWhen(ch, today + 3, null)
            core.tick()
            ch
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) { DayListPane(core, onClose = {}) }
            }
        }
        until { shows(os.meka.core.domain.GoalsTodayRules.TITLE) }
        assertTrue(shows("Stretch") && shows("Chapter 1"), "From your goals today: the habit and the task aren't listed")
        assertTrue(shows("1 habit and 1 task to plan"), "From your goals today: no line")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("day-list", "goals-today-dark"))
        assertTouchTargets("goals-today-dark")
        compose.onNodeWithTag("goals-today-keep-$chapter", useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        until { core.dayList(core.weekBoard.value, core.todayEpochDay(), timesOn = false)!!.rows.any { it.id == chapter } }
        if (core.dayList(core.weekBoard.value, core.todayEpochDay(), timesOn = false)!!.rows.none { it.id == chapter }) fail("Keep didn't move the task to today")
        compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Drop Stretch for today")), useUnmergedTree = true)[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        until { !shows(os.meka.core.domain.GoalsTodayRules.TITLE) }
        if (shows(os.meka.core.domain.GoalsTodayRules.TITLE)) fail("the card stayed after every row was chosen")
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun dayListDark() = run(ThemeChoice.DARK, "fold-dark")
    @Test @Config(qualifiers = ScreenShots.COVER) fun dayListLight() = run(ThemeChoice.LIGHT, "fold-light")
}
