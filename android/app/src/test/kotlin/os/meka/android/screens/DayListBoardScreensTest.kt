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
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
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
import kotlin.test.assertFalse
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
import os.meka.android.calendar.DAY_LIST_BOARD_TAG
import os.meka.android.calendar.DAY_LIST_STRIP_TAG
import os.meka.android.calendar.DayListBoard
import os.meka.core.domain.DayListBoardRules
import os.meka.core.domain.DayListRules
import os.meka.core.domain.BoardArea
import os.meka.core.domain.BoardAreaRules
import os.meka.core.domain.LoneWordGlue
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore

/**
 * The Week board folded as Day lists (approved 2026-11-08, `docs/design/day-list/BoardFolded.dc.html`), on the Fold's
 * cover screen at 19:10 on a Wednesday: the header "Week 43 · … planned", the strip with each day's planned length,
 * today's list under it; tapping Friday's pill brings Friday's list ("Add to Fri"), and Enter there adds to Friday.
 * Every button answers a 48 dp touch. Dark and Light; saved under `day-list/` beside the mockup. Invented data.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class DayListBoardScreensTest {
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
            householdId = "hh", deviceId = "android", // Week 9 A4 (g07 3): the Calendar's whole week (Thursday's parents' evening, Friday's inset day), not Wednesday's alone.
            store = InMemoryReplicaStore().also { ShotLife.seedEvents(it, now, ShotLife.CALENDAR_WEEK) }, transport = null,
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
                    DayListBoard(core, onAgenda = {}, onAddEvent = {}, onPlanWeek = {})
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

    // Walk-through 2026-12-01 A21: every pill, row, link, chip and glyph on the Day list takes a whole 48 dp tap. The
    // strip's seven day pills (64 tall, about 41 wide on the cover) sit 4 dp apart and fill the strip, so a thumb anywhere
    // on it lands on a day: they are the one narrow-but-tall target allowed here, like the Agenda's week strip.
    private fun assertTouchTargets(name: String) {
        val pills = compose.onAllNodes(hasClickAction() and hasAnyAncestor(hasTestTag(DAY_LIST_STRIP_TAG))).fetchSemanticsNodes()
            .mapNotNull { it.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() }.toSet()
        assertEquals(7, pills.size, "$name: the strip doesn't hold the week's seven days")
        ScreenShots.assertWholeTargets(compose, name, narrowOk = pills, everyTap = true)
    }

    private fun run(theme: ThemeChoice, name: String) {
        val core = setUp(theme)
        compose.onNodeWithTag(DAY_LIST_BOARD_TAG).assertExists()
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("day-list", name))
        val board = core.weekBoard.value
        val week = board.weeks.first { w -> w.days.any { it.isToday } }
        val head = DayListBoardRules.head(week)
        assertTrue(shows(head.month) && shows(head.foldedLine), "$name: the header isn't the mockup's (${head.foldedLine})")
        // The week alone beside the month, never a total cut in half (walk-through 2026-11-15, A10).
        assertTrue(head.weekLine.startsWith(head.foldedLine), "$name: folded ${head.foldedLine} vs open ${head.weekLine}")
        assertFalse(shows("${head.foldedLine} ·"), "$name: the folded header still carries a total")
        // Week 7 A4: the pill counts the lengths the rows show (the window cleaner has none), the same as the day's total.
        val todayPill = DayListBoardRules.strip(week).first { it.isToday }
        assertTrue(todayPill.spoken.startsWith("Wednesday 21 October, today, ") && !todayPill.spoken.endsWith("nothing planned"), "$name: today's pill reads ${todayPill.spoken}")
        assertEquals(todayPill.length, DayListRules.view(week.days.first { it.isToday }, 0, true).total, "$name: the pill and the day's total disagree")
        assertTrue(described(todayPill.spoken).fetchSemanticsNodes().isNotEmpty(), "$name: today's pill doesn't carry its length")
        assertTrue(shows("Wed 21 October · today"), "$name: the day's line isn't shown")
        assertTrue(shows("Complete feedbacks") && shows("1 of 4 done"), "$name: today's list isn't under the strip")
        assertTrue(shows("Add to Wed"), "$name: the add bar doesn't name the day")
        // Week 9 A4 (g07 3): the Board names the day's all-day Book fair week, as the Calendar does.
        val wedLine = DayListRules.view(week.days.first { it.isToday }, 0, true).calendarLine
        assertTrue(wedLine != null && "Book fair week all day" in wedLine, "$name: Wednesday's events line reads $wedLine")
        assertTrue(shows("Book fair week all day"), "$name: the Board leaves out Book fair week")
        val friPill = DayListBoardRules.strip(week)[4]
        assertTrue(shows(friPill.length), "$name: Friday's pill doesn't show its length (${friPill.length})")
        assertTouchTargets(name)
        // Walk-through 2026-11-22, A22 (g3b 13): the folded board's hint "… another day · hold its ≡ / to reorder" is laid
        // at its dot, so where it wraps it reads "… another day / hold its ≡ to reorder", no "·" or lone word at an end.
        val hints = listOf(os.meka.core.domain.DayListBoardRules.HINT, os.meka.core.domain.DayListHints.TAP_ONLY)
        assertTrue(compose.onAllNodes(hasTestTag("day-list-hint"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(),
            "$name: the hint isn't laid at its dots")
        ScreenShots.assertNoDotEndingALine(compose, name, hints)
        ScreenShots.assertNoDotStartingALine(compose, name, hints)
        ScreenShots.assertNoLoneWords(compose, name, hints)

        // Week 9 A4 (g07 3): Thursday's list names the parents' evening (over its rows or under its title).
        described("Thursday 22 October")[0].performSemanticsAction(SemanticsActions.OnClick)
        until { shows("Thu 22 October") }
        assertTrue(shows("Parents' evening at Oakfield School"), "$name: Thursday's list leaves out the parents' evening")
        // A pill's tap brings that day's list; Enter there adds to that day.
        described("Friday 23 October").fetchSemanticsNodes().ifEmpty { fail("$name: no Friday pill") }
        described("Friday 23 October")[0].performSemanticsAction(SemanticsActions.OnClick)
        until { shows("Fri 23 October") && shows("Study module 6") }
        assertTrue(shows("Fri 23 October") && shows("Study module 6") && shows("Add to Fri"), "$name: Friday's list didn't come into view")
        assertTrue(!shows("Complete feedbacks"), "$name: today's rows stayed")
        assertTrue(shows("On the calendar: Inset day all day"), "$name: Friday's list leaves out the inset day")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("day-list", "$name-friday"))
        compose.onNode(hasSetTextAction()).performTextInput("Gym 45m")
        compose.onNode(hasSetTextAction()).performImeAction()
        val fri = board.todayEpochDay + 2
        // Flaked once on CI (run 43991182474): the card was there before its 45m estimate (a write of its own) landed;
        // wait for both.
        until { core.weekBoard.value.day(fri)?.cards?.any { it.title == "Gym" && it.task.estimateMinutes != null } == true }
        assertEquals(45, core.weekBoard.value.day(fri)!!.cards.single { it.title == "Gym" }.task.estimateMinutes)
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun boardFoldedDark() = run(ThemeChoice.DARK, "board-folded-dark")
    @Test @Config(qualifiers = ScreenShots.COVER) fun boardFoldedLight() = run(ThemeChoice.LIGHT, "board-folded-light")
}
