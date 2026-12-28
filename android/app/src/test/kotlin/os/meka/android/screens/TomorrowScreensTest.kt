package os.meka.android.screens

import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.AnnotatedString
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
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
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.android.ask.LIFE_ADD_GOLD_TAG
import os.meka.android.ask.LitGoldKey
import os.meka.android.goals.GOAL_ADD_SHEET_TAG
import os.meka.android.notify.NOTIFY_CHOICE_SHEET_TAG
import os.meka.android.today.TASK_SHEET_META_TAG
import os.meka.android.today.TOMORROW_MOVE_TAG
import os.meka.android.today.TOMORROW_ROW_CARD_TAG
import os.meka.android.today.TomorrowPane
import os.meka.android.today.TomorrowPeekCard
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant
import os.meka.core.domain.DateGlue
import os.meka.core.domain.DotBreak
import os.meka.core.domain.EntityTypes
import os.meka.core.domain.EventFields
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.MekaSchema
import os.meka.core.domain.ShutdownRules
import os.meka.core.domain.TomorrowMoveChoiceRules
import os.meka.core.domain.TomorrowPageRules
import os.meka.core.domain.LifePageRules
import os.meka.core.facade.MekaCore
import os.meka.core.sync.HlcClock
import os.meka.core.sync.InMemoryReplicaStore
import os.meka.core.sync.Replica
import os.meka.core.sync.ReplicaStore
import os.meka.core.sync.fv

/**
 * The Tomorrow peek and sheet (Meka 2026-10-26: "I asked the AI to add a task for tomorrow, it did, but on this screen how
 * do I see tomorrow's stuff?"), on the Fold at 19:10 on a Wednesday with ShotLife's Thursday (two tasks, one at 07:00, a bill
 * and the parents' evening at 18:00): the peek
 * card says what's on and the sheet lists both; **Today** moves one to today in the same frame and says so; the tick
 * ring completes the other. Every button answers a 48 dp touch. Dark and Light; saved under `tomorrow/`. Invented data.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class TomorrowScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private companion object { const val PEEK_TAG = "tomorrow-peek" }

    private val london = TimeZone.of("Europe/London")
    private val wednesday = 1_792_606_200_000L // Wed 21 Oct 2026, 19:10 in London
    /**
     * Found and fixing week 10, A8 (g11 6): the by-hand shots' empty tomorrow sat on the same Wed 21 Oct as Today's "Plan
     * tomorrow · 1 event · 2 tasks", and added the MOT Wednesday's list had already ticked. They run on the next
     * Monday evening instead (Mon 26 Oct, 19:10 GMT after the clocks go back), whose Tuesday ShotLife leaves empty, and add
     * a call to the garage; the header says "Tue 27 Oct", so no sibling claims the same day.
     */
    private val monday = 1_793_041_800_000L
    private var now = wednesday

    private fun setUp(theme: ThemeChoice, empty: Boolean = false): Pair<MekaCore, Pair<String, String>> {
        now = if (empty) monday else wednesday
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        val store = InMemoryReplicaStore()
        if (!empty) seed(store)
        val core = MekaCore(
            householdId = "hh", deviceId = "android", store = store, transport = null,
            secureRandom = Random(27), timeZone = { london }, nowMs = { now },
        )
        context.useCoreForScreens(core)
        val ids = runBlocking {
            core.tick()
            // Walk-through 2026-11-15 A13: the Thursday the bedside and Week ahead show (ShotLife), the gym at 07:00
            // first, the school call, the water bill due (Tomorrow on Today, slice 2) and the parents' evening at 18:00.
            val made = if (empty) "" to "" else ShotLife.addThursday(core, core.todayEpochDay() + 1)
            core.tick()
            made
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    // Walk-through 2026-11-08 A7: the peek as Today draws it, from the live view (read once, it kept
                    // "2 tasks" after a move and the old title over an edit).
                    val peek by core.shutdownView.collectAsState()
                    // Walk-through 2026-11-15 A22: the peek is Today's card and the sheet covers Today when it opens
                    // (MekaPane), so they're never on screen together; the shot drew the peek as a banner over the
                    // sheet, which said the header twice and left a ~70 dp gap above "‹ Today". Each is drawn alone.
                    if (onSheet) {
                        TomorrowPane(core, onClose = {})
                    } else Column {
                        // Walk-through 2026-11-08 A19: inside Today's gutter and top space, as Today's list holds it
                        // (the shot drew it against the screen's top and side edges).
                        peek.peek?.let {
                            TomorrowPeekCard(
                                it, onOpen = {},
                                Modifier.padding(start = MekaSpace.gutter, end = MekaSpace.gutter, top = MekaSpace.xl, bottom = MekaSpace.l)
                                    .testTag(PEEK_TAG),
                            )
                        }
                    }
                }
            }
        }
        turns()
        return core to ids
    }

    /** ShotLife's week, written as the calendar mirror writes it (only Thursday's parents' evening is tomorrow's). */
    private fun seed(store: ReplicaStore) {
        var k = 0
        val mirror = Replica("hh", "server", HlcClock("server", { now }), store, MekaSchema) { "seed${k++}" }
        ShotLife.WEEK.forEach { e ->
            mirror.commitLocal(EntityTypes.EVENT, e.id, buildMap {
                put(EventFields.TITLE, e.title.fv())
                put(EventFields.START_AT, at(e.day, e.startMin).fv())
                put(EventFields.END_AT, at(e.day, e.endMin).fv())
                put(EventFields.PROVIDER, "google".fv()); put(EventFields.ACCOUNT, "jordan@example.com".fv())
                put(EventFields.CALENDAR, e.calendar.fv())
                e.place?.let { put(EventFields.LOCATION, it.fv()) }
            })
        }
    }

    private fun at(day: Int, minute: Int) =
        LocalDateTime(2026, 10, day, minute / 60, minute % 60).toInstant(london).toEpochMilliseconds()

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

    /** A " · " line as drawn by DotListText (it may break at a dot), read back plain. */
    private fun showsLine(line: String) = ScreenShots.texts(compose).any { DotBreak.plain(it) == DateGlue.plain(line) }

    /** Walk-through 2026-12-01 A19: [title]'s Move › opens its sheet, which says what Today does; Today moves it. */
    private fun moveToToday(name: String, title: String) {
        fun sheetOpen() = compose.onAllNodes(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)).fetchSemanticsNodes().isNotEmpty()
        val move = compose.onAllNodes(hasContentDescription(TomorrowMoveChoiceRules.spoken(title)) and hasClickAction())
        if (move.fetchSemanticsNodes().isEmpty()) fail("$name: no Move on “$title”")
        move[0].performSemanticsAction(SemanticsActions.OnClick)
        until { sheetOpen() }
        if (!sheetOpen()) fail("$name: Move didn't open its sheet")
        val says = SemanticsMatcher("reads \"${TomorrowMoveChoiceRules.TODAY_LINE}\"") { n ->
            n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }?.replace('\u00A0', ' ') == TomorrowMoveChoiceRules.TODAY_LINE
        }
        if (compose.onAllNodes(says and hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
            fail("$name: the sheet doesn't say what Today does")
        compose.onAllNodes(hasText("Today", substring = false) and hasClickAction() and hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)))[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        until { !sheetOpen() }
    }

    // Rows' titles are laid with no-break spaces since A20 (2026-12-01), so they're found by their plain words.
    private fun shows(text: String) = compose.onAllNodes(hasText(text, substring = true) or ScreenShots.plainText(text, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun assertTouchTargets(name: String) {
        val small = compose.onAllNodes(hasClickAction() and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .fetchSemanticsNodes()
            .filter { it.size.height / compose.density.density < 47.5f }
            .map { n -> (n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } ?: "?") + " ${(n.size.height / compose.density.density).toInt()} dp" }
        if (small.isNotEmpty()) fail("$name: buttons under 48 dp to tap:\n" + small.joinToString("\n") { "- $it" })
        // Walk-through 2026-11-15 A20: each task's tick circle (a checkbox, so the check above missed it) is a whole
        // 48 × 48 target too; it was ~27 dp.
        val dp = compose.density.density
        val ticks = compose.onAllNodes(hasClickAction() and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))
            .fetchSemanticsNodes()
        if (ticks.isEmpty()) fail("$name: no tick circles on tomorrow's tasks")
        val smallTicks = ticks.filter { it.size.height / dp < 47.5f || it.size.width / dp < 47.5f }
            .map { n -> (n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString("") ?: "?") +
                " ${(n.size.width / dp).toInt()} × ${(n.size.height / dp).toInt()} dp" }
        if (smallTicks.isNotEmpty()) fail("$name: tick circles under 48 dp to tap:\n" + smallTicks.joinToString("\n") { "- $it" })
    }

    /** Today's peek card ([onSheet] false) or the Tomorrow sheet that covers Today (true). */
    private var onSheet by mutableStateOf(false)

    private fun page(sheet: Boolean) {
        onSheet = sheet
        turns()
    }

    private fun run(theme: ThemeChoice, name: String) {
        val (core, ids) = setUp(theme)
        val (gym, school) = ids
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("tomorrow", "$name-peek"))
        val peek = assertNotNull(core.shutdownView.value.peek)
        assertTrue(peek.line.endsWith("1 event, 2 tasks and 1 bill due, first 07:00 Gym before work"), peek.line)
        // Lines are drawn through LoneWordGlue (the last words held together), so look for them as drawn.
        assertTrue(showsLine(peek.line), "$name: the peek isn't shown")
        // Walk-through 2026-11-22 A22: the peek wrapped as "… 1 event · / 2 tasks · …"; it breaks at a dot and drops it.
        ScreenShots.assertNoDotEndingALine(compose, "$name-peek", listOf(peek.line))
        ScreenShots.assertNoDotStartingALine(compose, "$name-peek", listOf(peek.line))
        // A19: the peek stands clear of the screen's edges (Today's gutter at the sides, its top space above).
        val screen = compose.onNodeWithTag("screen").fetchSemanticsNode().boundsInRoot
        val card = compose.onNodeWithTag(PEEK_TAG).fetchSemanticsNode().boundsInRoot
        val dp = compose.density.density
        assertTrue((card.top - screen.top) / dp >= 31.5f, "$name: the peek sits ${((card.top - screen.top) / dp).toInt()} dp under the top edge")
        assertTrue((card.left - screen.left) / dp >= 15.5f && (screen.right - card.right) / dp >= 15.5f,
            "$name: the peek runs into the side edges")

        // The sheet on its own, as it covers Today: its header is said once and "Close" sits at its top
        // (A20, 2026-12-01: every page over Today closes with the brief's word, never "‹ Today").
        page(sheet = true)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("tomorrow", name))
        // Walk-through 2026-12-01 A21: Close, the rows and their Today pills take a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        assertTrue(!showsLine(peek.line), "$name: the peek's line is drawn over the sheet")
        assertPageShape(name)
        assertTrue(!shows("‹ Today"), "$name: the sheet still says ‹ Today")
        val close = compose.onAllNodes(hasText(os.meka.core.domain.BackLabelRules.CLOSE) and hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue(close.isNotEmpty(), "$name: no Close on the sheet")
        val gap = (close.minOf { it.boundsInRoot.top } - screen.top) / dp
        assertTrue(gap <= 40f, "$name: Close sits $gap dp under the top edge (a gap above it)")
        assertTrue(shows("Gym before work") && shows("Ring the school about the trip"), "$name: tomorrow's tasks aren't listed")
        // Walk-through 2026-12-01, A20: "Ring the school about the / trip" wrapped freely; no title leaves a word alone now,
        // or breaks before its plain words would.
        val titles = core.shutdownView.value.tomorrow.rows.map { it.title }
        ScreenShots.assertNoLoneWords(compose, name, titles)
        ScreenShots.assertNoEarlyBreaks(compose, name, titles)
        // A13: Thursday's parents' evening is in the evening, as the bedside and Week ahead show it, after the gym.
        val rows = core.shutdownView.value.tomorrow.rows
        val evening = rows.firstOrNull { it.title == ShotLife.PARENTS_EVENING.title } ?: fail("$name: no parents' evening tomorrow ($rows)")
        assertEquals("18:00", evening.time, "$name: the parents' evening's time")
        assertTrue(rows.indexOfFirst { it.title == ShotLife.GYM } < rows.indexOf(evening), "$name: the gym isn't before the evening")
        // A22: the gym is before he leaves at 07:40, so its row carries no "After you leave" mark.
        val gymRow = rows.first { it.title == ShotLife.GYM }
        assertTrue(gymRow.detail?.contains("After you leave") != true, "$name: the gym clashes with leaving (${gymRow.detail})")
        // Walk-through 2026-11-22 A15: the day's facts are one card in one style, and none says "tomorrow" under the
        // title ("Due tomorrow · Water bill £32.50" did); the counts share the date's row.
        assertTrue(showsLine("Bill due · Water bill £32.50") && !shows("Due tomorrow"), "$name: tomorrow's bill isn't shown once")
        val facts = compose.onAllNodes(SemanticsMatcher("fact") { it.config.getOrNull(SemanticsProperties.TestTag) == "tomorrow-fact" }, useUnmergedTree = true)
            .fetchSemanticsNodes()
        // Week 6, A20 (g3b 12): each fact is laid at its dots, so it is compared as plain words.
        val factTexts = facts.map { n -> DotBreak.plain(n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } ?: "") }
        assertEquals(ShutdownRules.shutdownFacts(core.shutdownView.value.tomorrow).map { it.text }, factTexts, "$name: the card's facts")
        assertTrue(factTexts.size >= 2 && factTexts.none { it.contains("tomorrow", ignoreCase = true) }, "$name: $factTexts")
        val factCard = compose.onNodeWithTag("tomorrow-facts", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        facts.forEach { assertTrue(it.boundsInRoot.top >= factCard.top && it.boundsInRoot.bottom <= factCard.bottom + 0.5f, "$name: a fact sits outside the card") }
        val counts = compose.onAllNodes(hasText(LoneWordGlue.kept("1 event · 2 tasks")), useUnmergedTree = true).fetchSemanticsNodes()
        val date = compose.onAllNodes(hasText("THU 22 OCT"), useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue(counts.size == 1 && date.size == 1, "$name: the date and counts aren't each shown once")
        assertTrue(kotlin.math.abs(counts[0].boundsInRoot.center.y - date[0].boundsInRoot.center.y) < 12f * dp,
            "$name: the counts aren't on the date's row")
        assertTrue(counts[0].boundsInRoot.bottom <= factCard.top, "$name: the counts sit inside the card")
        // Walk-through 2026-11-15 A16: under the "Tomorrow" title the header says the day, the first time and the counts
        // once each: "THU 22 OCT", the first thing, "1 event · 2 tasks" (no "first at 07:00" again).
        assertTrue(shows("THU 22 OCT") && !shows("TOMORROW · THU 22 OCT"), "$name: the date is said with Tomorrow again")
        // Walk-through 2026-12-20 A9 (g10 8): the gym is said once, by its own 07:00 row; the facts card no longer leads
        // with "Starts at 07:00 · Gym before work" above it.
        assertTrue(!shows("Starts at 07:00") && !shows("Tomorrow starts at"), "$name: the card says the first thing above its row")
        val gyms = compose.onAllNodes(hasText(ShotLife.GYM, substring = true) or ScreenShots.plainText(ShotLife.GYM, substring = true), useUnmergedTree = true)
            .fetchSemanticsNodes().filter { n -> n.config.getOrNull(SemanticsProperties.Text)?.isNotEmpty() == true }
        assertEquals(1, gyms.size, "$name: the gym is said ${gyms.size} times")
        assertTrue(shows(LoneWordGlue.kept("1 event · 2 tasks")) && !shows("first at 07:00"), "$name: the counts say the first time again")
        // Week 8, A13: every event and task is a card, as wide as the facts card, its words starting level with the facts'.
        ScreenShots.assertInCard(compose, name, TOMORROW_ROW_CARD_TAG, titles)
        val rowCards = compose.onAllNodes(hasTestTag(TOMORROW_ROW_CARD_TAG), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
        assertEquals(titles.size, rowCards.size, "$name: not one card a row")
        rowCards.forEach { assertTrue(kotlin.math.abs(it.left - factCard.left) < 1f && kotlin.math.abs(it.right - factCard.right) < 1f, "$name: a row's card isn't the facts card's width") }
        val eveningTime = compose.onAllNodes(hasText("18:00"), useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot.left
        assertTrue(kotlin.math.abs(eveningTime - facts.first().boundsInRoot.left) < 1f, "$name: the facts aren't inset as the rows are")
        assertTouchTargets(name)

        // Walk-through 2026-12-01 A19: no open Today · Day after · Edit chip row under each task; each task's row has one
        // Move › opening a sheet. Today on the school task: it leaves tomorrow and the sheet says where it went.
        assertTrue(!shows("Day after") && compose.onAllNodes(hasText("Edit") and hasClickAction(), useUnmergedTree = true)
            .fetchSemanticsNodes().isEmpty(), "$name: the chip row under each task is still open")
        val moves = compose.onAllNodes(hasTestTag(TOMORROW_MOVE_TAG), useUnmergedTree = true).fetchSemanticsNodes()
        assertEquals(2, moves.size, "$name: not one Move on each of tomorrow's tasks")
        moveToToday(name, "Ring the school about the trip")
        until { core.shutdownView.value.tomorrow.rows.none { it.id == "t-$school" } }
        assertTrue(core.shutdownView.value.left.any { it.task.id == school })
        // Walk-through 2026-11-22: the moved line is the Undo bar's, with an Undo that puts the task back on tomorrow.
        val moved = "Moved “Ring the school about the trip” to Today"
        until { shows(moved) }
        assertTrue(shows(moved), "$name: the move isn't said")
        assertTrue(compose.onAllNodes(hasText("Undo") and hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(),
            "$name: the moved line has no Undo")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("tomorrow", "$name-moved"))
        compose.onAllNodes(hasText("Undo") and hasClickAction(), useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.OnClick)
        until { core.shutdownView.value.tomorrow.rows.any { it.id == "t-$school" } }
        assertTrue(core.shutdownView.value.tomorrow.rows.any { it.id == "t-$school" }, "$name: Undo didn't put the task back on tomorrow")
        assertTrue(core.shutdownView.value.left.none { it.task.id == school }, "$name: after Undo the task is still left from today")
        until { shows(LoneWordGlue.kept("1 event · 2 tasks")) }
        assertTrue(shows(LoneWordGlue.kept("1 event · 2 tasks")), "$name: after Undo the sheet doesn't count it again")
        // And Today again, for the rest of the walk.
        moveToToday(name, "Ring the school about the trip")
        until { core.shutdownView.value.tomorrow.rows.none { it.id == "t-$school" } }
        assertEquals(listOf("t-$gym"), core.shutdownView.value.tomorrow.rows.filter { !it.isEvent }.map { it.id })
        val afterMove = assertNotNull(core.shutdownView.value.peek).line
        assertTrue(afterMove.contains("1 task ") && !afterMove.contains("1 task ·") && !afterMove.contains("2 tasks"), afterMove)
        assertTrue(!shows("2 tasks"), "$name: the sheet still counts the moved task")
        // Back on Today, the peek counts it too.
        page(sheet = false)
        until { showsLine(afterMove) }
        assertTrue(showsLine(afterMove) && !shows("2 tasks"), "$name: the peek still counts the moved task")
        page(sheet = true)

        // Tomorrow on Today, slice 3: Edit opens the task's full detail over the sheet; an edit shows in it at once,
        // and once the task is no longer tomorrow's (done here) the detail closes.
        // The sheet closes with "Close" too since A20 slice 85, so the detail is its second Close.
        fun closes() = compose.onAllNodes(hasText("Close"), useUnmergedTree = true).fetchSemanticsNodes().size
        val sheetCloses = closes()
        assertTrue(compose.onAllNodes(hasText("Someday") and hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes().isEmpty(),
            "$name: a detail is open before Edit")
        // A tap on the task's name opens it (Edit is the row's click label, not a pill of its own).
        compose.onAllNodes(ScreenShots.plainText("Gym before work") and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        until { closes() > sheetCloses }
        assertTrue(closes() > sheetCloses, "$name: Edit didn't open the task")
        // Walk-through 2026-12-01 A13: the shot is the gym it was opened on (it showed the rename below, which read as
        // Edit opening another task), and a task already on tomorrow has no Tomorrow pill beside Done and Someday.
        assertTrue(shows("Gym before work"), "$name: Edit opened another task")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("tomorrow", "$name-edit"))
        ScreenShots.assertWholeTargets(compose, "$name-edit", everyTap = true)
        ScreenShots.assertTaskSheetGold(compose, "$name-edit")
        val pillRow = compose.onAllNodes(hasText("Someday") and hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue(pillRow.isNotEmpty(), "$name: no Someday on the detail")
        val tomorrowPills = compose.onAllNodes(hasText("Tomorrow") and hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes()
            .filter { kotlin.math.abs(it.boundsInRoot.center.y - pillRow[0].boundsInRoot.center.y) < 8f * dp }
        assertTrue(tomorrowPills.isEmpty(), "$name: the detail offers Tomorrow on a task already on tomorrow")
        runBlocking { core.rename(gym, "Gym, legs day") }
        until { shows("Gym, legs day") }
        assertTrue(shows("Gym, legs day"), "$name: the edit isn't shown")
        // A7: the row behind the detail says the new name too, never the old one beside it.
        until { !shows("Gym before work") }
        assertTrue(!shows("Gym before work"), "$name: the old name is still shown beside the edited detail")
        // Walk-through 2026-11-02 A4: the line under the title is When's own time on the core's clock (it drew 06:40,
        // the phone's zone, while When said 07:40; the gym is at 07:00 since A22), and on the cover screen the Repeat row stands whole above the pills.
        assertTrue(!shows("06:00"), "$name: a time under the title disagrees with When")
        assertTrue(compose.onAllNodes(hasContentDescription("07:00", substring = true) and hasContentDescription("When", substring = true),
            useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(), "$name: When doesn't say the gym's 07:00")
        // Walk-through 2026-12-20 A9 (g10 16): the line under the title no longer says the time again; When says it.
        val titleLine = compose.onAllNodes(hasTestTag(TASK_SHEET_META_TAG), useUnmergedTree = true).fetchSemanticsNodes()
            .flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty().map { t -> t.text } }
        assertTrue(titleLine.none { it.contains("07:00") || it.contains("↻") }, "$name: the title's line repeats When or Repeat ($titleLine)")
        val repeat = compose.onAllNodes(hasText("Repeat"), useUnmergedTree = true).fetchSemanticsNodes()
        val done = compose.onAllNodes(hasText("Done") and hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue(repeat.isNotEmpty() && done.isNotEmpty(), "$name: no Repeat row or Done pill on the detail")
        assertTrue(repeat.first().boundsInRoot.bottom <= done.minOf { it.boundsInRoot.top },
            "$name: the Repeat row sits under the pills")
        // Walk-through A10: the detail's pills wrap rather than running off the right edge (Someday was cut).
        val screenRight = compose.onNodeWithTag("screen").fetchSemanticsNode().boundsInRoot.right
        val someday = compose.onAllNodes(hasText("Someday") and hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue(someday.isNotEmpty(), "$name: no Someday on the detail")
        someday.forEach { assertTrue(it.boundsInRoot.right <= screenRight + 0.5f, "$name: Someday is cut at the right edge") }
        runBlocking { core.complete(gym) }
        until { closes() <= sheetCloses }
        assertTrue(closes() <= sheetCloses, "$name: the detail stayed open after the task left tomorrow")
    }

    /** Week 8, A15: the shared page shape: the ⓘ by the title, its help folded away, and + Add the page's one gold thing. */
    private fun assertPageShape(name: String) {
        fun count(m: SemanticsMatcher) = compose.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().size
        assertEquals(1, count(info), "$name: no ⓘ by the title")
        assertEquals(1, count(hasTestTag(LIFE_ADD_GOLD_TAG)), "$name: not one gold + Add")
        assertEquals(0, count(SemanticsMatcher.expectValue(LitGoldKey, true)), "$name: something beside + Add is gold")
        assertEquals(2, count(SemanticsMatcher.expectValue(LitGoldKey, false)), "$name: Close and the ⓘ (week 9 A15) aren't checked for gold")
        assertTrue(!helpOpen(), "$name: the help is open on the page")
    }

    private val info = hasContentDescription(LifePageRules.INFO_LABEL) and hasClickAction()

    private fun helpOpen() = compose.onAllNodes(ScreenShots.plainText(TomorrowPageRules.info(mac = false)), useUnmergedTree = true)
        .fetchSemanticsNodes().isNotEmpty()

    /** Week 8, A15: an empty tomorrow, its ⓘ, then + Add by hand: the task lands on tomorrow and Undo takes it away. */
    private fun addByHand(name: String) {
        val (core, _) = setUp(ThemeChoice.DARK, empty = true)
        page(sheet = true)
        until { shows(TomorrowPageRules.EMPTY) }
        assertTrue(shows(TomorrowPageRules.EMPTY), "$name: an empty tomorrow says nothing")
        assertPageShape(name)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("tomorrow", "$name-empty"))
        compose.onAllNodes(info, useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.OnClick)
        until { helpOpen() }
        assertTrue(helpOpen(), "$name: the ⓘ doesn't unfold the help")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("tomorrow", "$name-help"))
        ScreenShots.assertNoBrokenWords(compose, name)
        assertHelpGap(name)
        compose.onAllNodes(info, useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.OnClick)
        until { !helpOpen() }
        assertTrue(!helpOpen(), "$name: the help stayed open")

        val sheet = TomorrowPageRules.addSheet
        val field = hasContentDescription(sheet.spokenHint) and SemanticsMatcher.keyIsDefined(SemanticsActions.SetText)
        val add = hasContentDescription("${sheet.addLabel}, ${sheet.title}") and hasClickAction()
        fun sheetOpen() = compose.onAllNodes(hasTestTag(GOAL_ADD_SHEET_TAG), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        fun addDark() = compose.onAllNodes(add, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.config?.contains(SemanticsProperties.Disabled) == true
        compose.onNodeWithTag(LIFE_ADD_GOLD_TAG, useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        until { sheetOpen() }
        assertTrue(sheetOpen(), "$name: + Add opened no sheet")
        assertTrue(addDark(), "$name: Add is lit with nothing typed")
        compose.onAllNodes(field, useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString("Call the garage 14:00 30m")) }
        until { !addDark() }
        assertTrue(!addDark(), "$name: Add stayed dark with a task typed")
        compose.onNodeWithTag(GOAL_ADD_SHEET_TAG, useUnmergedTree = true).captureRoboImage(ScreenShots.path("tomorrow", "$name-add"))
        compose.onAllNodes(add, useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.OnClick)
        until { !sheetOpen() }
        assertTrue(!sheetOpen(), "$name: the sheet stayed open after Add")
        until { shows("Added “Call the garage”") && core.shutdownView.value.tomorrow.rows.isNotEmpty() && shows("14:00") }
        val row = core.shutdownView.value.tomorrow.rows.single()
        assertEquals("Call the garage" to "14:00", row.title to row.time, "$name: the task added")
        assertTrue(shows("Added “Call the garage”"), "$name: nothing says what was added")
        // Walk-through 2026-12-20 A2 (g10 1): on a work day the 14:00 task never reads as when the day starts.
        val tomorrow = core.shutdownView.value.tomorrow
        val said = ShutdownRules.facts(tomorrow).map { it.text }
        assertTrue(tomorrow.workLine?.startsWith("Work ") == true, "$name: Tue 27 Oct isn't a work day (${tomorrow.workLine})")
        assertTrue(said.none { it.startsWith("Starts at 14:00") }, "$name: the card says the day starts at the 14:00 call ($said)")
        // Found and fixing week 10, A8 (g11 6): the 14:00 call sits inside work hours, and its row says so.
        assertEquals(ShutdownRules.DURING_WORK, ShutdownRules.workMark(tomorrow, row), "$name: the 14:00 call isn't inside work hours")
        until { shows("14:00 · ${ShutdownRules.DURING_WORK}") }
        assertTrue(shows("14:00 · ${ShutdownRules.DURING_WORK}"), "$name: the row doesn't say the call is during work")
        assertEquals(1, compose.onAllNodes(hasTestTag(os.meka.android.today.TOMORROW_WORK_MARK_TAG), useUnmergedTree = true)
            .fetchSemanticsNodes().size, "$name: not one During work mark")
        assertAddedGold(name)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("tomorrow", "$name-added"))
        compose.onAllNodes(hasText("Undo") and hasClickAction(), useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.OnClick)
        until { core.shutdownView.value.tomorrow.rows.isEmpty() && shows(TomorrowPageRules.EMPTY) }
        assertTrue(core.shutdownView.value.tomorrow.rows.isEmpty(), "$name: Undo left the added task on tomorrow")
    }

    /**
     * Week 9 A15 (g10 6, "Tomorrow three gold"): with the Undo bar up after an add, + Add is still the one gold thing;
     * Undo is marked and in ink beside it, with Close and the ⓘ.
     */
    private fun assertAddedGold(name: String) {
        fun count(m: SemanticsMatcher) = compose.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().size
        assertEquals(1, count(hasTestTag(LIFE_ADD_GOLD_TAG)), "$name-added: not one gold + Add")
        assertEquals(0, count(SemanticsMatcher.expectValue(LitGoldKey, true)), "$name-added: something beside + Add is gold")
        assertEquals(1, count(hasText("Undo") and SemanticsMatcher.expectValue(LitGoldKey, false)), "$name-added: Undo isn't checked and in ink")
    }

    /** Week 9 A10 (g10 7): the open help card sits 16 dp over the date's label row, not stuck to it. */
    private fun assertHelpGap(name: String) {
        val card = compose.onNodeWithTag(os.meka.android.ask.LIFE_INFO_CARD_TAG, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val date = compose.onNodeWithTag(os.meka.android.today.TOMORROW_DATE_ROW_TAG, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val gapDp = with(compose.density) { (date.top - card.bottom).toDp().value }
        val want = TomorrowPageRules.HELP_GAP_DP.toFloat()
        if (gapDp < want - 2f) fail("$name: the help card sits only ${gapDp.toInt()} dp over the date")
        if (gapDp > want + 2f) fail("$name: a ${gapDp.toInt()} dp band sits between the help card and the date")
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun tomorrowAddByHand() = addByHand("cover-dark")

    // On the Fold's cover screen (walk-through A4: the shots were Robolectric's default 320 × 470).
    @Test @Config(qualifiers = ScreenShots.COVER) fun tomorrowDark() = run(ThemeChoice.DARK, "fold-dark")
    @Test @Config(qualifiers = ScreenShots.COVER) fun tomorrowLight() = run(ThemeChoice.LIGHT, "fold-light")
}
