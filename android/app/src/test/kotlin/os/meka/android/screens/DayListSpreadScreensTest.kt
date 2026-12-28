package os.meka.android.screens

import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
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
import os.meka.android.calendar.DAY_LIST_COLUMN_TAG
import os.meka.android.calendar.DAY_LIST_GHOST_TAG
import os.meka.android.calendar.DAY_LIST_SPREAD_TAG
import os.meka.android.calendar.DayListSpread
import os.meka.android.calendar.SPREAD_SHEET_MAX_DP
import os.meka.android.today.DAY_TASK_SHEET_TAG
import os.meka.android.today.DAY_LIST_MORE_TAG
import os.meka.android.designsystem.MekaSpace
import os.meka.android.today.DAY_LIST_TITLE_TAG
import os.meka.android.today.DAY_LIST_EMPTY_SPACE_TAG
import os.meka.android.today.DAY_LIST_ADD_BAR_TAG
import os.meka.android.today.DAY_LIST_ADD_TAG
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import os.meka.core.domain.DayListBoardRules
import os.meka.core.domain.DayListSpreadRules
import os.meka.core.domain.DayListRules
import os.meka.core.domain.BoardArea
import os.meka.core.domain.BoardAreaRules
import os.meka.core.domain.LoneWordGlue
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore

/**
 * The Week board on the open Fold as Day lists side by side (approved 2026-11-08, `docs/design/day-list/OpenSpread.dc.html`),
 * on the inner screen at 19:10 on a Wednesday: the header "Week 43 · … planned", the 1 · 2 · 3 days switch and the strip,
 * then three Day lists across (Wed · Thu · Fri); 2 days widens them, Sunday's pill brings Sat · Sun (held inside the week),
 * a task's ≡ dragged into Thursday's list lands there, and Enter in Sunday's bar adds to Sunday. Every button answers a 48 dp touch. Dark and Light; saved under `day-list/`
 * beside the mockup. Invented data.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class DayListSpreadScreensTest {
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
            secureRandom = Random(37), timeZone = { london }, nowMs = { now },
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
            core.addToDayList("Study module 6 1h30 21:00", today + 2)
            core.tick()
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    DayListSpread(core, onAgenda = {}, onAddEvent = {}, onPlanWeek = {})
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

    private fun described(text: String) = compose.onAllNodes(
        SemanticsMatcher("described $text") { n -> n.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.contains(text) } == true },
    )

    // Walk-through 2026-12-01 A21: every pill, row, link, chip and glyph on the Day list takes a whole 48 dp tap.
    private fun assertTouchTargets(name: String) = ScreenShots.assertWholeTargets(compose, name, everyTap = true)

    /**
     * Walk-through 2026-11-15 A11: under each column the chips slid sideways and "Fit times from 19:30" was cut to "F".
     * Every button in a column (unclipped, so a chip past the edge counts) ends inside it, and Wednesday's three chips
     * are there by their short names, each telling a screen reader its whole name.
     */
    private fun assertChipsWhole(name: String) {
        val cols = compose.onAllNodesWithTag(DAY_LIST_COLUMN_TAG, useUnmergedTree = true).fetchSemanticsNodes()
        fun walk(n: androidx.compose.ui.semantics.SemanticsNode, out: MutableList<androidx.compose.ui.semantics.SemanticsNode>) {
            if (n.config.getOrNull(SemanticsProperties.Role) == Role.Button) out += n
            n.children.forEach { walk(it, out) }
        }
        cols.forEach { c ->
            val left = c.positionInRoot.x
            val right = left + c.size.width
            val buttons = mutableListOf<androidx.compose.ui.semantics.SemanticsNode>().also { walk(c, it) }
            buttons.forEach { b ->
                val x = b.positionInRoot.x
                if (x < left - 1f || x + b.size.width > right + 1f) {
                    val label = b.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
                        ?: b.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString("") ?: "?"
                    fail("$name: \"$label\" runs past its column's edge")
                }
            }
        }
        assertTrue(described(DayListRules.PASTE).fetchSemanticsNodes().isNotEmpty() && shows(DayListRules.PASTE_SHORT), "$name: no short Paste chip")
        assertTrue(described("Fit times from").fetchSemanticsNodes().isNotEmpty() && shows(DayListRules.FIT_SHORT), "$name: no short Fit times chip")
        assertTrue(!shows(DayListRules.PASTE), "$name: a column's chip says the whole \"${DayListRules.PASTE}\"")
    }

    /** The add bars' + discs marked gold (week 10 A9 slice 8: the lead column's alone). */
    private fun goldPluses() = compose.onAllNodes(
        hasTestTag(DAY_LIST_ADD_TAG) and SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, true), useUnmergedTree = true,
    ).fetchSemanticsNodes().size

    private fun columns() = compose.onAllNodesWithTag(DAY_LIST_COLUMN_TAG).fetchSemanticsNodes().size

    /**
     * Week 7 A6 (g4a 4): "Call the / school ab…" ended in an ellipsis with ~200 px free beside it (the length chip sat
     * there). Every title in the three columns lays out whole (no ellipsis, no overflow) in at most two lines.
     */
    private fun assertTitlesWhole(name: String) {
        val titles = compose.onAllNodesWithTag(DAY_LIST_TITLE_TAG, useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue(titles.isNotEmpty(), "$name: no task titles found")
        titles.forEach { n ->
            val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } ?: "?"
            val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
            val l = layouts.firstOrNull() ?: fail("$name: \"$text\" has no text layout")
            val ellipsized = (0 until l.lineCount).any { l.isLineEllipsized(it) }
            if (ellipsized || l.multiParagraph.didExceedMaxLines) fail(
                "$name: \"$text\" is cut short (${l.lineCount} lines, ellipsized $ellipsized, " +
                    "width ${l.size.width} of ${l.layoutInput.constraints.maxWidth}, node ${n.size.width / compose.density.density} dp)",
            )
            if (l.lineCount > 2) fail("$name: \"$text\" takes ${l.lineCount} lines in its column")
        }
        assertTrue(shows("Call the school about Friday"), "$name: Wednesday's school call isn't there whole")
    }

    /**
     * Week 7 A6 (g4a 3) and week 8 A7 (g4a 5): Wednesday's last row, "Book the MOT" (done), was sliced through its tick
     * by the add bar, and week 7's fade still read as a cut. At rest the column now ends on a whole row: a row that
     * isn't wholly in view is left undrawn and "↓ N more" sits in the freed room, so every row drawn above that line is
     * whole, and nothing that starts above the line runs past it.
     */
    private fun assertNoCutRow(name: String) {
        val wed = compose.onAllNodesWithTag(DAY_LIST_COLUMN_TAG, useUnmergedTree = true).fetchSemanticsNodes().first()
        fun inWed(n: androidx.compose.ui.semantics.SemanticsNode): Boolean {
            var p = n.parent
            while (p != null) { if (p.id == wed.id) return true; p = p.parent }
            return false
        }
        val mot = compose.onAllNodes(hasText("Book the MOT"), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull { inWed(it) }
        val whole = mot != null && mot.positionInRoot.y + mot.size.height <= mot.boundsInRoot.bottom + 1f && mot.boundsInRoot.height > 0f
        if (whole) return
        val cue = compose.onAllNodesWithTag(DAY_LIST_MORE_TAG, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull { inWed(it) }
            ?: fail("$name: Wednesday's last row isn't whole and the column has no \"↓ more\" line")
        val said = cue.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString("").orEmpty()
        assertTrue(said.endsWith("below"), "$name: the more line reads \"$said\"")
        val line = cue.positionInRoot.y
        val gap = MekaSpace.xs.value * compose.density.density
        // Each Wednesday row's tick and title: either wholly above the more line, or starting under the clip (undrawn).
        compose.onAllNodesWithTag(DAY_LIST_TITLE_TAG, useUnmergedTree = true).fetchSemanticsNodes().filter { inWed(it) }.forEach { t ->
            val top = t.positionInRoot.y
            val bottom = top + t.size.height
            if (bottom > line + 1f && top < line - gap - 1f) {
                val text = t.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } ?: "?"
                fail("$name: \"$text\" runs across the column's foot ($top–$bottom, the line at $line)")
            }
        }
    }

    /**
     * Found and fixing week 10, A4 (g08 2): Wednesday showed one task, then "↓ 3 more" over ~350 px of empty column, so
     * Complete feedbacks (the task the sheet edits) and the dragged Call the school weren't on the board. A timed row in a
     * narrow column now carries its area on the time's line, a line shorter, so the edited task is drawn
     * whole above any "↓ more" line (Call the school
     * waits on the Earlier line over the first row, A4's next slice) with no band over the add bar. The message lists where each row and the line sit, so a failure says by how much.
     */
    private fun assertWednesdayTasksShown(name: String) {
        val wed = compose.onAllNodesWithTag(DAY_LIST_COLUMN_TAG, useUnmergedTree = true).fetchSemanticsNodes().first()
        fun inWed(n: androidx.compose.ui.semantics.SemanticsNode): Boolean {
            var p = n.parent
            while (p != null) { if (p.id == wed.id) return true; p = p.parent }
            return false
        }
        val d = compose.density.density
        val line = compose.onAllNodesWithTag(DAY_LIST_MORE_TAG, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull { inWed(it) }?.positionInRoot?.y
        val titles = compose.onAllNodesWithTag(DAY_LIST_TITLE_TAG, useUnmergedTree = true).fetchSemanticsNodes().filter { inWed(it) }
        val where = titles.joinToString("; ") { t ->
            val text = t.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } ?: "?"
            "$text ${(t.positionInRoot.y / d).toInt()}–${((t.positionInRoot.y + t.size.height) / d).toInt()} dp"
        } + "; more line ${line?.let { (it / d).toInt() }} dp; column ${(wed.positionInRoot.y / d).toInt()}–${((wed.positionInRoot.y + wed.size.height) / d).toInt()} dp"
        val want = "Complete feedbacks"
        val t = titles.firstOrNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text.startsWith(want) } == true }
            ?: fail("$name: \"$want\" isn't in Wednesday's column ($where)")
        if (line != null && t.positionInRoot.y + t.size.height > line + 1f) fail("$name: \"$want\" is held back under \"↓ more\" ($where)")
        // No empty band: between the "↓ more" line and Wednesday's add bar there's less room than a stacked row takes.
        val bar = compose.onAllNodesWithTag(os.meka.android.today.DAY_LIST_ADD_BAR_TAG, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull { inWed(it) }
        if (line != null && bar != null && (bar.positionInRoot.y - line) / d > BAND_MAX_DP) {
            fail("$name: ${((bar.positionInRoot.y - line) / d).toInt()} dp of empty column between \"↓ more\" and the add bar ($where)")
        }
    }

    /** The most empty column allowed between "↓ more" and the add bar (a stacked timed row is about 90 dp). */
    private val BAND_MAX_DP = 90f

    private fun run(theme: ThemeChoice, name: String) {
        val core = setUp(theme)
        compose.onNodeWithTag(DAY_LIST_SPREAD_TAG).assertExists()
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("day-list", name))
        val board = core.weekBoard.value
        val week = board.weeks.first { w -> w.days.any { it.isToday } }
        val head = DayListBoardRules.head(week)
        assertTrue(shows(head.month) && shows(head.weekLine), "$name: the header isn't the mockup's (${head.weekLine})")
        assertTrue(shows("1 day") && shows("2 days") && shows("3 days"), "$name: no 1 · 2 · 3 days switch")
        // Week 7 A4: the pill counts the lengths the rows show (the window cleaner has none), the same as the day's total.
        val todayPill = DayListBoardRules.strip(week).first { it.isToday }
        assertTrue(todayPill.spoken.startsWith("Wednesday 21 October, today, ") && !todayPill.spoken.endsWith("nothing planned"), "$name: today's pill reads ${todayPill.spoken}")
        assertEquals(todayPill.length, DayListRules.view(week.days.first { it.isToday }, 0, true).total, "$name: the pill and the day's total disagree")
        assertTrue(described(todayPill.spoken).fetchSemanticsNodes().isNotEmpty(), "$name: today's pill doesn't carry its length")
        // Three days across by default, today first: Wed · Thu · Fri, each its own Day list.
        assertEquals(3, columns(), "$name: not three days across")
        assertTrue(shows("Wed 21 · today") && shows("Thu 22") && shows("Fri 23"), "$name: the three days' headings aren't shown")
        assertTrue(shows("Complete feedbacks") && shows("1 of 4 done") && shows("Study module 6"), "$name: the days' lists aren't side by side")
        assertTrue(shows("Add to Thu · Enter"), "$name: the narrow add bar's prompt doesn't name its day")
        // A narrow column stacks time · title · area, so the title keeps the width (it was squeezed to "C …", ~10 dp; whole it is ~100 dp).
        val title = compose.onAllNodes(hasText("Complete feedbacks"), useUnmergedTree = true).fetchSemanticsNodes().first()
        assertTrue(title.size.width / compose.density.density > 80f, "$name: a task's title is squeezed (${title.size.width / compose.density.density} dp)")
        assertTouchTargets(name)
        // Week 10 A9 slice 8 (g08 6): three across drew three gold +; now the lead column's + is the one gold.
        assertEquals(1, goldPluses(), "$name: not one gold + across the three columns")
        assertChipsWhole(name)
        assertTitlesWhole(name)
        assertNoCutRow(name)
        assertWednesdayTasksShown(name)
        // Found and fixing week 10, A4 (g08 3): Book fair week was on the folded board and not here ("↓ 1 more" cut the
        // foot's line off); a narrow column names its all-day events at its top, above the first task.
        val allDay = compose.onAllNodes(hasText("All day: Book fair week"), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
            ?: fail("$name: Wednesday's column leaves out Book fair week")
        val allDayCol = compose.onAllNodesWithTag(DAY_LIST_COLUMN_TAG, useUnmergedTree = true).fetchSemanticsNodes().first()
        fun inAllDayCol(n: androidx.compose.ui.semantics.SemanticsNode): Boolean {
            var p = n.parent
            while (p != null) { if (p.id == allDayCol.id) return true; p = p.parent }
            return false
        }
        assertTrue(inAllDayCol(allDay), "$name: \"All day: Book fair week\" isn't in Wednesday's column")
        val firstTask = compose.onAllNodesWithTag(DAY_LIST_TITLE_TAG, useUnmergedTree = true).fetchSemanticsNodes().filter(::inAllDayCol).minOf { it.positionInRoot.y }
        assertTrue(allDay.positionInRoot.y < firstTask, "$name: \"All day: Book fair week\" isn't over the first task")
        val restCue = compose.onAllNodesWithTag(DAY_LIST_COLUMN_TAG, useUnmergedTree = true).fetchSemanticsNodes().first().let { col ->
            compose.onAllNodesWithTag(DAY_LIST_MORE_TAG, useUnmergedTree = true).fetchSemanticsNodes().any { n ->
                var p = n.parent; var inCol = false
                while (p != null) { if (p.id == col.id) { inCol = true; break }; p = p.parent }
                inCol
            }
        }
        // Found and fixing week 6, A1 (g4a 1): Thursday is the Calendar's (the gym at 07:00, the school's trip), so no
        // column of the three is empty; each carries at most one drag hint, and there are ≡ to drag.
        assertTrue(shows(ShotLife.GYM) && shows(ShotLife.RING_SCHOOL), "$name: Thursday isn't the Calendar's Thursday")
        // Found and fixing week 7, A1 (g4a 6): the school call has no time ("Any time" on the Calendar), so its pencilled-in
        // start reads "about 16:50", never a bare 16:50 as if booked; the gym's own 07:00 stays bare.
        val thuList = core.weekBoard.value.let { b -> core.dayList(b, b.todayEpochDay + 1, timesOn = true) }!!
        val school = thuList.rows.single { it.title == ShotLife.RING_SCHOOL }
        val gym = thuList.rows.single { it.title == ShotLife.GYM }
        if (school.timeIsSet || school.lineTime?.startsWith(os.meka.core.domain.DayListRow.ABOUT) != true) fail("$name: the school call's start is \"${school.lineTime}\", not \"about …\"")
        if (gym.lineTime != "07:00") fail("$name: the gym's own time reads \"${gym.lineTime}\"")
        assertTrue(shows(school.lineTime!!), "$name: \"${school.lineTime}\" isn't on Thursday's column")
        assertTrue(!shows(DayListRules.EMPTY), "$name: a day with tasks says it has nothing planned")
        val hints = compose.onAllNodes(hasText(LoneWordGlue.kept(DayListSpreadRules.HINT)), useUnmergedTree = true).fetchSemanticsNodes().size
        val grips = compose.onAllNodes(SemanticsMatcher("a ≡") { n ->
            n.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("day-list-grip-") == true
        }, useUnmergedTree = true).fetchSemanticsNodes().size
        assertTrue(hints in 1..3 && grips > 0, "$name: $hints drag hints for 3 columns ($grips ≡)")

        // Drag across days (slice 4b): hold "Call the school"'s ≡ and drag it into Thursday's list: a card follows the
        // finger once it leaves Wednesday, Thursday wears a gold ring, and on letting go the task lands on Thursday.
        val call = board.day(board.todayEpochDay)!!.cards.single { it.title.startsWith("Call the school") }.id
        val grip = compose.onNodeWithTag("day-list-grip-$call", useUnmergedTree = true)
        val from = grip.fetchSemanticsNode().boundsInRoot.center
        val thu = compose.onAllNodesWithTag(DAY_LIST_COLUMN_TAG)[1].fetchSemanticsNode().boundsInRoot.center
        grip.performTouchInput {
            down(center)
            repeat(12) { moveBy(Offset((thu.x - from.x) / 12f, (thu.y - from.y) / 12f)) }
        }
        turns(600)
        assertTrue(compose.onAllNodesWithTag(DAY_LIST_GHOST_TAG).fetchSemanticsNodes().isNotEmpty(), "$name: no card under the finger while dragging across")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("day-list", "$name-drag"))
        // Week 9 A5 (g07 7): while the task is carried across, Wednesday keeps its ending at rest: whole rows and
        // "↓ N more", no row sliced at the column's foot under the fade (it sliced the 22:00 row).
        assertNoCutRow("$name-drag")
        val wedCol = compose.onAllNodesWithTag(DAY_LIST_COLUMN_TAG, useUnmergedTree = true).fetchSemanticsNodes().first()
        // (Only when it ended on one at rest: since week 10 A4 its open tasks may all fit.)
        if (restCue) assertTrue(compose.onAllNodesWithTag(DAY_LIST_MORE_TAG, useUnmergedTree = true).fetchSemanticsNodes().any { n ->
            var p = n.parent; var inWed = false
            while (p != null) { if (p.id == wedCol.id) { inWed = true; break }; p = p.parent }
            inWed
        }, "$name-drag: Wednesday lost its \"↓ more\" line while a task was carried across")
        grip.performTouchInput { up() }
        until { core.weekBoard.value.day(board.todayEpochDay + 1)?.cards?.any { it.id == call } == true }
        assertTrue(core.weekBoard.value.day(board.todayEpochDay + 1)!!.cards.any { it.id == call }, "$name: the dragged task didn't land on Thursday")
        assertTrue(compose.onAllNodesWithTag(DAY_LIST_GHOST_TAG).fetchSemanticsNodes().isEmpty(), "$name: the card stayed after letting go")

        // Two days: the full prompt; a tap on Sunday's pill holds the spread inside the week (Sat · Sun).
        compose.onNode(hasText("2 days") and hasClickAction(), useUnmergedTree = true).performClick()
        // A22 (walk-through 2026-11-22, g4a 18): two across name the days as three do ("Thu 22", not "Thursday 22").
        until { columns() == 2 && shows("Wed 21 · today") }
        assertTrue(shows("Thu 22") && shows("Add to Thu · Enter for the next") && !shows("Thursday 22"),
            "$name: two across name the days differently from three")
        assertEquals(2, columns(), "$name: 2 days didn't show two lists")
        described("Sunday 25 October").fetchSemanticsNodes().ifEmpty { fail("$name: no Sunday pill") }
        described("Sunday 25 October")[0].performSemanticsAction(SemanticsActions.OnClick)
        until { shows("Sat 24") && shows("Sun 25") }
        assertTrue(shows("Sat 24") && shows("Sun 25") && !shows("Complete feedbacks"), "$name: Sunday didn't bring Sat · Sun")
        // A18 (walk-through 2026-11-15, g4a 4): an empty day says so once: no "Nothing yet" pill, no "0 of 0 done" over an
        // empty bar, and no "Drag a task's ≡" with nothing to drag. Saturday and Sunday are empty here (Thursday, empty
        // before week 6's A1, was where this was checked).
        assertTrue(!shows("Nothing yet") && !shows("0 of 0"), "$name: the empty days still say nothing more than once")
        assertEquals(2, compose.onAllNodes(hasText(DayListRules.EMPTY), useUnmergedTree = true).fetchSemanticsNodes().size,
            "$name: each empty day's one line isn't shown once")
        // A15 (walk-through 2026-11-22, g4a 11): the empty line said "Type a task and press Enter, then the next." over
        // the add bar's own "Enter for next"; the how is said once, by the add bar.
        assertTrue(compose.onAllNodes(hasText("press Enter", substring = true), useUnmergedTree = true).fetchSemanticsNodes().isEmpty(),
            "$name: the empty days still repeat the add bar's instruction")
        assertTrue(compose.onAllNodes(hasText(LoneWordGlue.kept(DayListSpreadRules.HINT)), useUnmergedTree = true).fetchSemanticsNodes().isEmpty(),
            "$name: a drag hint over days with nothing to drag")
        // Week 10 A4 (g08 14): "Nothing planned yet." sat over a ~600 px blank band down to the add bar; now each empty
        // day's line sits in an outlined space reaching down to its own add bar, no band left between them.
        val spaces = compose.onAllNodesWithTag(DAY_LIST_EMPTY_SPACE_TAG, useUnmergedTree = true).fetchSemanticsNodes()
        assertEquals(2, spaces.size, "$name-two: each empty day hasn't its outlined space")
        val bars = compose.onAllNodesWithTag(DAY_LIST_ADD_BAR_TAG, useUnmergedTree = true).fetchSemanticsNodes()
        spaces.forEach { sp ->
            val box = sp.boundsInRoot
            val bar = bars.firstOrNull { it.boundsInRoot.center.x in box.left..box.right }
                ?: fail("$name-two: no add bar under an empty day's space")
            val gap = (bar.boundsInRoot.top - box.bottom) / compose.density.density
            assertTrue(gap in -1f..40f, "$name-two: a ${"%.0f".format(gap)} dp band between an empty day's space and its add bar")
            assertTrue(box.height / compose.density.density > 200f, "$name-two: the empty day's space didn't fill its column")
        }
        assertEquals(1, goldPluses(), "$name-two: not one gold + across the two columns")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("day-list", "$name-two"))

        // Each column adds to its own day: Enter in Sunday's bar lands on Sunday.
        val sundayBar = hasSetTextAction() and SemanticsMatcher("Sunday's add bar") { n ->
            n.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.contains("Add to Sun ") } == true
        }
        compose.onNode(sundayBar).performTextInput("Gym 45m")
        compose.onNode(sundayBar).performImeAction()
        val sun = board.todayEpochDay + 4
        until { core.weekBoard.value.day(sun)?.cards?.any { it.title == "Gym" } == true }
        assertEquals(45, core.weekBoard.value.day(sun)!!.cards.single { it.title == "Gym" }.task.estimateMinutes)
    }

    /**
     * A task's sheet opens across the spread, not inside its ~270 dp column (2026-11-11): tap "Complete feedbacks" in
     * Wednesday's list: one sheet, wider than a column and no wider than the cap, centred at the foot; MOVE TO Fri 23
     * there moves it to Friday (the spread's Undo bar says so).
     */
    private fun sheetAcross(theme: ThemeChoice, name: String) {
        val core = setUp(theme)
        val board = core.weekBoard.value
        val column = compose.onAllNodesWithTag(DAY_LIST_COLUMN_TAG)[0].fetchSemanticsNode().size.width / compose.density.density
        compose.onAllNodes(hasText("Complete feedbacks") and hasClickAction()).fetchSemanticsNodes().ifEmpty { fail("$name: the task's row doesn't open") }
        compose.onAllNodes(hasText("Complete feedbacks") and hasClickAction())[0].performClick()
        until { compose.onAllNodesWithTag(DAY_TASK_SHEET_TAG).fetchSemanticsNodes().isNotEmpty() }
        val sheets = compose.onAllNodesWithTag(DAY_TASK_SHEET_TAG).fetchSemanticsNodes()
        assertEquals(1, sheets.size, "$name: not one sheet")
        val width = sheets.single().size.width / compose.density.density
        assertTrue(width > column * 1.5f, "$name: the sheet is squeezed into its column ($width dp, a column is $column dp)")
        assertTrue(width <= SPREAD_SHEET_MAX_DP + 0.5f, "$name: the sheet is wider than the cap ($width dp)")
        val screen = compose.onNodeWithTag("screen").fetchSemanticsNode().boundsInRoot
        val box = sheets.single().boundsInRoot
        assertTrue(kotlin.math.abs(box.center.x - screen.center.x) < 2f, "$name: the sheet isn't centred on the spread")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("day-list", "$name-sheet"))
        assertTouchTargets("$name-sheet")
        val id = board.day(board.todayEpochDay)!!.cards.single { it.title.startsWith("Complete feedbacks") }.id
        compose.onNode(hasText("Fri 23") and hasClickAction() and hasAnyAncestor(hasTestTag(DAY_TASK_SHEET_TAG))).performClick()
        until { core.weekBoard.value.day(board.todayEpochDay + 2)?.cards?.any { it.id == id } == true }
        assertTrue(core.weekBoard.value.day(board.todayEpochDay + 2)!!.cards.any { it.id == id }, "$name: Move to Fri 23 from the sheet didn't move it")
    }

    @Test @Config(qualifiers = ScreenShots.INNER) fun sheetAcrossDark() = sheetAcross(ThemeChoice.DARK, "board-open-dark")
    @Test @Config(qualifiers = ScreenShots.INNER) fun sheetAcrossLight() = sheetAcross(ThemeChoice.LIGHT, "board-open-light")

    @Test @Config(qualifiers = ScreenShots.INNER) fun boardOpenDark() = run(ThemeChoice.DARK, "board-open-dark")
    @Test @Config(qualifiers = ScreenShots.INNER) fun boardOpenLight() = run(ThemeChoice.LIGHT, "board-open-light")
}
