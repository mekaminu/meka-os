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
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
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
import os.meka.android.review.ReflectionActions
import os.meka.android.review.Week
import os.meka.android.notify.NOTIFY_CHOICE_SHEET_TAG
import os.meka.android.goals.GOAL_ADD_SHEET_TAG
import os.meka.android.review.BALANCE_BAR_TAG
import os.meka.android.review.BALANCE_COUNT_ROW_TAG
import os.meka.android.review.BALANCE_TARGET_ROW_TAG
import os.meka.core.domain.BalanceArea
import os.meka.core.domain.BalanceTone
import os.meka.core.domain.BalanceCountChoiceRules
import os.meka.core.domain.BalanceChoices
import os.meka.core.domain.BalanceRules
import os.meka.core.domain.BalanceTargetChoiceRules
import os.meka.core.domain.BalanceView
import os.meka.core.domain.ReflectAnswerRules
import os.meka.core.domain.ReflectionChoiceRules
import os.meka.core.domain.CalendarEvent
import os.meka.android.screens.ShotReviewWeek.Fill
import os.meka.core.domain.CivilDate
import os.meka.core.domain.DateGlue
import os.meka.core.domain.GoalHorizon
import os.meka.core.domain.GoalItem
import os.meka.core.domain.HolidayCalendar
import os.meka.core.domain.LocalCalendar
import os.meka.core.domain.Reflection
import os.meka.core.domain.ReflectionRules
import os.meka.core.domain.ReflectionView
import os.meka.core.domain.ReviewDone
import os.meka.core.domain.ReviewHabit
import os.meka.core.domain.ReviewOpen
import os.meka.core.domain.ReviewRules
import os.meka.core.domain.ReviewTile
import os.meka.core.domain.WeeklyReviewView
import os.meka.core.domain.Win
import os.meka.core.domain.WinRules
import os.meka.core.domain.WorkHours
import os.meka.core.domain.WorkSchedule
import kotlin.test.fail

/**
 * The quality gate, slice 62 (build plan: "the rest of Ask's places' shots", Review's Balance and Reflect): the weekly
 * review's Balance section (each area's bar against its target, what counted, the four-week trend, "Count as …" for
 * events with no clear area, Targets) and its Reflect card (the three questions with their suggestions, the saved
 * answers, the journal), drawn from invented weeks: this week with nothing counted yet, last week with one of each and
 * its reflection saved, and a full week (every area, a set target, the trend, four events to count, a choice of his,
 * the reflection asked for with suggestions, three earlier weeks in the journal), on the Fold's cover and inner screens,
 * Dark (and one in Light). Saved under `review/` and read for nonsense, cut lines, broken words, split numbers, dates
 * and durations, a grey line leaving a word alone or starting with a dot, and every button answering a 48 dp touch. By
 * hand: Targets opens and a target's row opens its sheet and a choice sets it, a "Count as" row opens its sheet and a choice counts an event, Undo, Reflect now opens the
 * questions, a suggestion fills its field, Save keeps the three, Skip this week, the journal opens and Remove, and
 * Comes on Sundays opens its sheet of times and one sets it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class ReviewBalanceReflectScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private companion object { const val SETTLE_MS = 3_000L }


    private val cal = LocalCalendar.fixedOffset(3_600_000L)
    private val work = WorkHours(WorkSchedule.DEFAULT, HolidayCalendar.NONE)

    /** Mon 19 Oct 2026; "now" is Saturday 24th at 14:00. */
    private val ws = ShotReviewWeek.ws
    private val today = ShotReviewWeek.today
    private val nowMin = 14 * 60
    private val nowMs = cal.toEpochMs(today, nowMin)

    private fun at(day: Long, h: Int, m: Int = 0) = cal.toEpochMs(day, h * 60 + m)
    private var n = 0
    private fun ev(title: String, day: Long, h: Int, m: Int, endH: Int, endM: Int = 0) =
        CalendarEvent("e${n++}", title, at(day, h, m), at(day, endH, endM), false, null, "google", "jordan@example.com", "Personal")

    /** The same week Review's own shots show (ShotReviewWeek, walk-through 2026-11-22 A6: Reflect's "2 still open" sat over 7). */
    private fun week(fill: Fill): WeeklyReviewView = ShotReviewWeek.week(fill)

    private fun events(fill: Fill): List<CalendarEvent> = when (fill) {
        Fill.EMPTY -> emptyList()
        Fill.ONE -> {
            val m = ws - 7
            listOf(
                ev("Date night", m + 4, 19, 0, 21, 30),
                ev("Gym", m + 1, 7, 0, 8),
                ev("Cinema", m + 5, 15, 0, 17, 30),
                ev("Choir", m + 3, 19, 0, 20, 30),
            )
        }
        Fill.MANY -> listOf(
            ev("Gym", ws, 7, 0, 8),
            ev("Choir", ws, 19, 0, 20),
            ev("Volunteering at the community food bank", ws + 1, 18, 30, 20),
            ev("Guitar lesson", ws + 1, 20, 30, 21, 30),
            ev("Dentist", ws + 2, 14, 0, 15),
            ev("Pick up parcel", ws + 2, 12, 0, 12, 30),
            ev("Quiz night", ws + 2, 21, 0, 22, 30),
            ev("Choir", ws + 3, 19, 0, 20),
            ev("Client call", ws + 3, 18, 0, 18, 45),
            ev("Cinema", ws + 3, 20, 30, 22, 30),
            ev("Date night", ws + 4, 19, 0, 22),
            ev("Parkrun", ws + 5, 9, 0, 9, 45),
            ev("Sam's birthday party", ws + 5, 10, 30, 12, 30),
            ev("Allotment", ws + 5, 12, 45, 13, 45),
        )
    }

    /** The week's habits as the review lists them, so Balance and Reflect count the same ones. */
    private val habits = ShotReviewWeek.week(Fill.MANY).habits.map { it.title to it.days }

    /** [counted]: a title just counted by hand ("Choir" as Self), so the list under its line no longer offers it (A13). */
    private fun balance(fill: Fill, counted: Pair<String, BalanceArea>? = null): BalanceView = when (fill) {
        // Week 10, A8 (g07 7): the empty week read Family against the default 8 h beside the others' 10 h; a target is
        // his setting, not the week's, so every week reads [TARGETS].
        Fill.EMPTY -> BalanceRules.view(ws, nowMs, cal, work, emptyList(), emptyList(), TARGETS)
        // Walk-through 2026-12-13 A8 (g3a 1): One's review habits are Balance's too, so both count the same ticks.
        // Walk-through 2026-12-20 A6 (g05 12): last week read Family against 8 h beside this week's 10 h; a target is
        // his setting, not the week's, so both weeks read [TARGETS].
        Fill.ONE -> BalanceRules.view(
            ws - 7, nowMs, cal, work, events(Fill.ONE), ShotReviewWeek.week(Fill.ONE).habits.map { it.title to it.days }, TARGETS,
        )
        Fill.MANY -> {
            // A6 (g05 12): the trend's last week said Health met while last week's own shot said short; it is last
            // week's own figures now ([lastWeekMinutes]).
            val trend = listOf(
                ws - 21 to mapOf(BalanceArea.WORK to 41 * 60, BalanceArea.FAMILY to 7 * 60, BalanceArea.HEALTH to 4 * 60, BalanceArea.YOURSELF to 90),
                ws - 14 to mapOf(BalanceArea.WORK to 44 * 60, BalanceArea.FAMILY to 11 * 60, BalanceArea.HEALTH to 2 * 60, BalanceArea.YOURSELF to 3 * 60),
                ws - 7 to lastWeekMinutes(),
                ws to emptyMap(),
            )
            val mine = counted?.let { (t, a) -> BalanceRules.key(t) to (a to t) }
            val chosen = BalanceChoices(
                listOfNotNull(mine?.let { it.first to it.second.first }).toMap() + mapOf("quiz night" to BalanceArea.YOURSELF),
                listOfNotNull(mine?.let { it.first to it.second.second }).toMap() + mapOf("quiz night" to "Quiz night"),
            )
            BalanceRules.view(ws, nowMs, cal, work, events(Fill.MANY), habits, TARGETS, trendWeeks = trend, chosen = chosen)
        }
    }

    /** His targets, the same on every week's shot: Family 10 h (the rest their defaults). */
    private val TARGETS = mapOf(BalanceArea.FAMILY to 10 * 60)

    /** Last week's minutes per area as its own Balance shot ("one") counts them. */
    private fun lastWeekMinutes(): Map<BalanceArea, Int> = balance(Fill.ONE).rows.associate { it.area to it.minutes }

    private fun goal(id: String, title: String, weekOf: Long? = null) = GoalItem(
        id = id, title = title, target = null, horizon = GoalHorizon.MONTH, progressPct = 0, counted = true,
        tasksDone = 0, tasksTotal = 0, habitCount = 0, done = false, meta = "", hasConflict = false, weekOf = weekOf,
    )

    // Walk-through 2026-12-06 A11 (g3b 3): saved at 18:30, before the one week's "Reviewed … at 18:42", so the shot
    // doesn't read as a reflection written after the week was marked reviewed.
    private fun saved(week: Long, wentWell: String, drop: String, matters: String) =
        Reflection(week, wentWell, drop, matters, false, at(week + 6, 18, 30))

    /**
     * The week's wins, kept on its Friday: the same list feeds Wins and the reflection's facts, so "2 wins" never sits over
     * WINS "Nothing yet" (walk-through 2026-11-15, A9).
     */
    private fun wins(fill: Fill): List<Win> = ShotReviewWeek.wins(fill)

    private fun winsView(fill: Fill) = WinRules.view(wins(fill), week(fill).weekStart, today, nowMin)

    /**
     * The week of 12 Oct's saved reflection, the same in every fill that has it: One shows it on its own week and Many
     * keeps it under "Your reflections" (walk-through 2026-12-06 A12, g3a 11: Many's journal had another week of 12 Oct).
     */
    private val lastWeeks = saved(ws - 7, "Got the boiler booked\nWalked most days", "Late-night emails", "Run 5k without stopping")

    /** [asked]: MANY's week is "reflect on my week" said to Talk (the form open); false leaves it folded behind Reflect now. */
    private fun reflection(fill: Fill, asked: Boolean = true): ReflectionView = when (fill) {
        Fill.EMPTY -> ReflectionRules.view(week(fill), emptyList(), emptyList(), emptyList(), today, nowMin, cal)
        Fill.ONE -> ReflectionRules.view(
            week(fill), listOf(lastWeeks),
            winsView(fill).week.map { it.text }, emptyList(), today, nowMin, cal,
        )
        Fill.MANY -> ReflectionRules.view(
            week(fill),
            listOf(
                lastWeeks,
                saved(ws - 14, "Ran the team retro\nThree runs", "", "Book the half-term swimming lessons"),
                saved(ws - 21, "", "Scrolling after midnight", ""),
            ),
            winsView(fill).week.map { it.text },
            listOf(goal("g1", "Run 5k without stopping", weekOf = ws + 7), goal("g2", "Clear the garage")),
            today, nowMin, cal, requestedWeek = ws.takeIf { asked },
        )
    }

    private class Taps {
        val targets = mutableListOf<Pair<BalanceArea, Int>>()
        var toggled = 0
        val counted = mutableListOf<Pair<String, String>>()
        var undone = 0
        val saved = mutableListOf<List<String>>()
        val skipped = mutableListOf<Boolean>()
        val removed = mutableListOf<Long>()
        val times = mutableListOf<Int>()
    }

    private fun turns(ms: Long = SETTLE_MS) {
        repeat((ms / 100).toInt()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
    }

    /** The sheet is its own window (a second root), so its words are read from its nodes, not the screen's root. */
    private fun inSheet(text: String, tag: String = NOTIFY_CHOICE_SHEET_TAG): Boolean {
        val shows = SemanticsMatcher("shows \"$text\"") { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { DateGlue.plain(it.text).contains(text) } == true
        }
        return compose.onAllNodes(shows and hasAnyAncestor(hasTestTag(tag)), useUnmergedTree = true)
            .fetchSemanticsNodes().isNotEmpty()
    }

    private fun sheetOpen() = compose.onAllNodesWithTag(NOTIFY_CHOICE_SHEET_TAG).fetchSemanticsNodes().isNotEmpty()

    private fun answerOpen() = compose.onAllNodesWithTag(GOAL_ADD_SHEET_TAG).fetchSemanticsNodes().isNotEmpty()

    /** A sheet's window comes and goes through the main looper, so the clock alone doesn't raise or drop it. */
    private fun until(done: () -> Boolean) {
        repeat(40) {
            if (done()) return
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
        }
    }

    private fun onScreen(text: String): Boolean = ScreenShots.texts(compose).any { DateGlue.plain(it).contains(text) }

    private fun draw(
        theme: ThemeChoice, fill: Fill, taps: Taps = Taps(), countSaid: String? = null, asked: Boolean = true,
        counted: Pair<String, BalanceArea>? = null,
    ) {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        compose.mainClock.autoAdvance = false
        val v = week(fill)
        val w = winsView(fill)
        val b = balance(fill, counted)
        val r = reflection(fill, asked)
        // A9: the facts' wins are the Wins card's wins, one count on one screen.
        val factWins = Regex("(\\d+) wins?").find(r.facts)?.groupValues?.get(1)?.toInt() ?: 0
        if (factWins != w.week.size) fail("$fill: the reflection says ${r.facts} but Wins holds ${w.week.size} (${w.weekLine})")
        // Walk-through 2026-11-22 A6: "2 still open" over a list of five and two more; one count for the list it heads.
        val factOpen = Regex("(\\d+) still open").find(r.facts)?.groupValues?.get(1)?.toInt() ?: 0
        if (factOpen != v.stillOpen.size + v.stillOpenMore) fail("$fill: the reflection says ${r.facts} but still open lists ${v.stillOpen.size} and ${v.stillOpenMore} more")
        // ...and an earlier week's "went well" never repeats a win kept in another week.
        val winWeek = ShotReviewWeek.wins.associate { it.text to (it.day - Math.floorMod(it.day - ws, 7L)) }
        r.journal.forEach { j ->
            winWeek.forEach { (text, week) ->
                if (week != j.weekStart && j.wentWell.contains(text)) fail("$fill: \"$text\" is a win of another week but went well in ${j.label}")
            }
        }
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    Week(
                        v, w, null, {},
                        balance = b, balanceSaid = null,
                        setTarget = { a, m -> taps.targets += a to m }, toggleTargets = { taps.toggled++ },
                        countSaid = countSaid, countAs = { t, a -> taps.counted += t to a }, undoCount = { taps.undone++ },
                        reflection = r, reflectSaid = null, removedEntry = null,
                        act = ReflectionActions(
                            save = { a, d, m, _, _ -> taps.saved.add(listOf(a, d, m)) },
                            skip = { taps.skipped += it }, remove = { taps.removed += it.weekStart }, undoRemove = {}, tick = {},
                            setTime = { taps.times += it },
                        ),
                        reviewDone = {}, addWin = {}, removeWin = {}, toggleQuarter = {},
                    )
                }
            }
        }
        turns()
        compose.waitForIdle()
    }

    private fun scrollTo(text: String) {
        val plain = SemanticsMatcher("shows \"$text\"") { node ->
            node.config.getOrNull(SemanticsProperties.Text)?.any { DateGlue.plain(it.text).contains(text) } == true
        }
        // The clock runs while it scrolls: a lazy list's scroll waits for a frame (as in BriefScreensTest).
        compose.mainClock.autoAdvance = true
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(plain)
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        turns()
    }

    /** Every button and chip drawn answers a 48 dp touch. */
    private fun assertTouchTargets(name: String) {
        val tappable = SemanticsMatcher("is a button or a choice") {
            val role = it.config.getOrNull(SemanticsProperties.Role)
            role == Role.Button || role == Role.RadioButton
        }
        val small = compose.onAllNodes(hasClickAction() and tappable)
            .fetchSemanticsNodes()
            .filter { it.size.height / compose.density.density < 47.5f }
            .map { node ->
                val label = node.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
                    ?: node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: "?"
                "\"$label\" ${(node.size.width / compose.density.density).toInt()}×${(node.size.height / compose.density.density).toInt()} dp"
            }
        if (small.isNotEmpty()) fail("$name: controls under 48 dp to tap:\n" + small.joinToString("\n") { "- $it" })

        // Walk-through 2026-12-01 A21: every link, pencil, arrow and chip on screen takes a whole 48 dp tap, a text link too.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
    }

    /** Quality gate slice 64: the trend's bars are slim 18 dp bars, and a week with any time shows at least a sliver. */
    private fun assertTrendBars(name: String) {
        val d = compose.density.density
        val bars = compose.onAllNodesWithTag("trend-bar", useUnmergedTree = true).fetchSemanticsNodes()
        if (bars.isEmpty()) return
        val wide = bars.filter { it.size.width / d > 18.5f }
        if (wide.isNotEmpty()) fail("$name: trend bars drawn wider than 18 dp (${wide.map { (it.size.width / d).toInt() }})")
        val slivers = bars.filter { it.size.height > 0 && it.size.height / d < 1.5f }
        if (slivers.isNotEmpty()) fail("$name: a trend bar under 2 dp tall (${slivers.map { it.size.height / d }})")
    }

    /**
     * Found and fixing, week 8, A15 (core ReviewPageGold): the finish button (or the reflection's Save) is Review's one
     * gold thing, so no target, habit, goal's bar or warning is; at least [marked] of them on screen are checked.
     */
    private fun assertOneGold(name: String, marked: Int = 0) {
        fun count(m: SemanticsMatcher) = compose.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().size
        val lit = count(SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, true))
        if (lit > 0) fail("$name: $lit things in gold beside Review's one button")
        val buttons = count(SemanticsMatcher.expectValue(os.meka.android.ask.GoldActionKey, true))
        if (buttons > 1) fail("$name: $buttons gold buttons on Review, not one")
        val ink = count(SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, false))
        if (ink < marked) fail("$name: only $ink things on Review checked for gold, not $marked")
    }

    private fun assertLines(name: String, fill: Fill) {
        val b = balance(fill)
        val r = reflection(fill)
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertNumbersWhole(compose, name)
        ScreenShots.assertDatesWhole(compose, name)
        ScreenShots.assertDurationsWhole(compose, name)
        val lines = listOfNotNull(b.line, b.sources, BalanceCountChoiceRules.foot(b), r.line, r.facts) +
            b.rows.map { it.line } + b.rows.flatMap { it.items } + b.rows.mapNotNull { it.trendLine }
        ScreenShots.assertNoLoneWords(compose, name, lines)
        ScreenShots.assertNoDotStartingALine(compose, name, lines)
        ScreenShots.assertNoDotEndingALine(compose, name, lines)
        // An event to count reads its days and hours on one line beside its title; a row's status on one line.
        ScreenShots.assertEachOneLine(compose, name, b.unclear.map { it.line } + b.rows.mapNotNull { it.status })
        assertTouchTargets(name)
        assertTrendBars(name)
    }

    private fun shoot(name: String) = compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("review", name))

    private fun pane(name: String, fill: Fill, theme: ThemeChoice = ThemeChoice.DARK) {
        val b = balance(fill)
        // Week 4's walk-through (A12): MANY's Reflect shot is the card folded behind Reflect now, its form shot the tap's result.
        val r = reflection(fill, asked = fill != Fill.MANY)
        draw(theme, fill, asked = fill != Fill.MANY)
        scrollTo("BALANCE")
        // Shot first, so a failing screen is still in the `fold-screens` artifact to look at.
        shoot("$name-balance")
        if (!onScreen(b.line)) fail("$name: the balance's line \"${b.line}\" isn't on screen")
        // Week 10, A8 (g07 7): each area's target is the same on every week's shot (Family 10 h on empty, one and many).
        Fill.entries.filter { it != fill }.forEach { other ->
            b.rows.forEach { r ->
                val o = balance(other).rows.firstOrNull { it.area == r.area } ?: return@forEach
                if (o.targetMin != r.targetMin) fail("$name: ${r.label}'s target ${r.targetMin} min differs from the ${other.name.lowercase()} week's ${o.targetMin}")
            }
        }
        assertLines("$name-balance", fill)
        // Walk-through 2026-11-22 A18 (g4b 10): within his hours work's line is said once, and its bar isn't a met one's.
        val workRow = b.rows.first { it.area == BalanceArea.WORK }
        if (workRow.items.none { !it.startsWith(BalanceRules.INSIDE_HOURS) } && onScreen(BalanceRules.INSIDE_HOURS)) {
            fail("$name: \"${BalanceRules.INSIDE_HOURS}\" repeats work's line \"${workRow.line}\"")
        }
        // Walk-through 2026-12-01 A9 (g4b 3): "Your work hours" is never the split's name under "… of your 40 h 30".
        if (onScreen("Your work hours")) fail("$name: \"Your work hours\" names the split under \"${workRow.line}\"")
        // Week 8, A15 (g3a 5): a bar reads as its status does: met, work over or short, and nothing here is gold.
        b.rows.forEach { r ->
            val want = when { r.status == "Met" -> BalanceTone.MET; r.over -> BalanceTone.OVER; else -> BalanceTone.QUIET }
            if (r.tone != want) fail("$name: ${r.label}'s \"${r.status}\" reads as ${r.tone}, not $want")
        }
        assertOneGold("$name-balance", marked = 1)
        if (compose.onAllNodesWithTag(BALANCE_BAR_TAG, useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) fail("$name: no balance bar checked for gold")
        // Walk-through 2026-12-06 A14 (g3a 4): met is only ever a good week, so no work status or week is.
        if (workRow.lit) fail("$name: work's \"${workRow.status}\" reads as met")
        if (workRow.trend.any { workRow.weekLit(it) }) fail("$name: a work week reads as met in the trend")
        // Walk-through 2026-12-13 A8 (g3a 1): a habit counted in pages is in its area as its ticked days, never a time.
        val self = b.rows.first { it.area == BalanceArea.YOURSELF }
        if (self.items.any { it.startsWith("Read 20 pages") && !it.contains("ticked") }) fail("$name: a page habit counts time: ${self.items}")
        // A6 (g05 12): every week reads the same Family target, and the trend's last week is last week's own figures.
        if (fill != Fill.EMPTY && b.rows.first { it.area == BalanceArea.FAMILY }.targetMin != TARGETS.getValue(BalanceArea.FAMILY)) {
            fail("$name: Family's target isn't his ${TARGETS.getValue(BalanceArea.FAMILY) / 60} h")
        }
        b.rows.forEach { r -> if (r.trend.any { r.weekLit(it) && r.weekOver(it) }) fail("$name: ${r.label} draws a week both met and over") }
        scrollTo("Targets")
        // A11: a part already on screen shoots the same picture as the shot before it, which shows it; no copy is kept.
        var last = "$name-balance"
        if (ScreenShots.shootUnlessSame(compose, "review", "$name-balance-foot", last)) last = "$name-balance-foot"
        assertLines("$name-balance-foot", fill)
        assertOneGold("$name-balance-foot")
        if (fill == Fill.MANY) {
            if (b.unclear.size < 3) fail("$name: the fixture should have events to count (${b.unclear.map { it.title }})")
            val foot = BalanceCountChoiceRules.foot(b) ?: fail("$name: no not-counted line over the events to count")
            if (!onScreen(foot)) fail("$name: no \"$foot\" over the Count as rows")
            // Walk-through 2026-12-27 A11 (g07 5): the count and the tap hint are one line, not two saying it twice.
            b.uncounted?.let { if (onScreen(it)) fail("$name: \"$it\" still sits over \"$foot\"") }
            if (onScreen(BalanceCountChoiceRules.CAPTION)) fail("$name: \"${BalanceCountChoiceRules.CAPTION}\" repeats the count")
            // Walk-through week 5, A17: one row per event opening a sheet, no open chip row on the page.
            val rows = compose.onAllNodesWithTag(BALANCE_COUNT_ROW_TAG).fetchSemanticsNodes().size
            if (rows != b.unclear.size) fail("$name: ${b.unclear.size} events to count but $rows rows")
            if (onScreen("Don't count")) fail("$name: Count as's chips are still open on the page")
        }
        scrollTo(r.title)
        ScreenShots.shootUnlessSame(compose, "review", "$name-reflect", last)
        if (!onScreen(r.title)) fail("$name: the reflection's title \"${r.title}\" isn't on screen")
        // Walk-through 2026-12-27 A11 (g07 5): no REFLECT label over "Reflect on your week".
        if (ScreenShots.texts(compose).any { it.trim().equals("Reflect", ignoreCase = true) }) fail("$name: a Reflect label sits over \"${r.title}\"")
        assertLines("$name-reflect", fill)
        assertOneGold("$name-reflect")
        when (fill) {
            Fill.EMPTY -> {
                if (onScreen(r.wentWellPrompt)) fail("$name: the questions show on a Saturday before Reflect now")
                if (!onScreen(ReflectionRules.QUIET_WEEK)) fail("$name: a week with nothing counted doesn't say so")
            }
            Fill.ONE -> {
                if (!onScreen("Late-night emails")) fail("$name: the saved answers aren't shown")
                if (!onScreen("Edit")) fail("$name: a saved reflection has no Edit")
            }
            Fill.MANY -> {
                if (onScreen(r.wentWellPrompt)) fail("$name: the questions show before Reflect now is tapped")
                clickNode(hasText(r.title), "$name: Reflect now")
                if (!onScreen(r.wentWellPrompt)) fail("$name: Reflect now didn't open the questions")
                // Walk-through 2026-12-01 A19: each question is a row saying how many ideas wait, no open box or chips.
                if (!onScreen(ReflectAnswerRules.value("", r.wentWellHints.size))) fail("$name: went well's row doesn't say its ideas wait")
                if (onScreen(ReflectAnswerRules.HINT)) fail("$name: an open \"${ReflectAnswerRules.HINT}\" box is on the page")
                if (compose.onAllNodesWithTag("reflect-hint", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) fail("$name: suggestion chips are open on the page")
                // Walk-through 2026-12-06 A6 (g3a 1): a question was squeezed by "Not written · 4 ideas" into a
                // four-line column ("One thing / that / matters next / week"); stacked over its value it keeps the row.
                assertQuestionsWhole(name, r)
                scrollTo("Save")
                shoot("$name-reflect-form")
                assertLines("$name-reflect-form", fill)
                // Walk-through 2026-12-01 A16: with the form open, Save is Review's one gold button; Also keep in Wins
                // is filled in ink and Done reviewing (if composed) is an outline.
                val gold = compose.onAllNodes(SemanticsMatcher.expectValue(os.meka.android.ask.GoldActionKey, true), useUnmergedTree = true).fetchSemanticsNodes()
                if (gold.size != 1) fail("$name: ${gold.size} gold buttons with the reflection open, not one")
                compose.onNode(hasTestTag("reflect-save") and SemanticsMatcher.expectValue(os.meka.android.ask.GoldActionKey, true), useUnmergedTree = true).assertExists()
                compose.onNode(hasTestTag("reflect-keep-wins") and SemanticsMatcher.expectValue(os.meka.android.ask.GoldActionKey, false), useUnmergedTree = true).assertExists()
                // Week 10 A9 (g07 2): Done reviewing's quiet outline under the open form is the strong ink, not gold.
                scrollTo("Done reviewing")
                val done = compose.onAllNodes(hasTestTag("review-done"), useUnmergedTree = true).fetchSemanticsNodes()
                if (done.any { it.config.getOrNull(os.meka.android.ask.LitGoldKey) != false })
                    fail("$name: Done reviewing's outline under the open reflection isn't checked as the strong ink")
                if (compose.onAllNodes(SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
                    fail("$name: something drawn in gold beside the open reflection's Save")
                scrollTo(r.journalTitle)
                shoot("$name-journal")
                assertLines("$name-journal", fill)
                // Walk-through 2026-12-20 A11 (g05 9): "Your reflections" sits inside its own raised card.
                val card = compose.onAllNodes(hasTestTag(os.meka.android.review.REVIEW_JOURNAL_CARD_TAG), useUnmergedTree = true)
                    .fetchSemanticsNodes().singleOrNull()?.boundsInRoot ?: fail("$name: no reflections card")
                val title = compose.onAllNodes(plainText(r.journalTitle), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot
                    ?: fail("$name: \"${r.journalTitle}\" isn't on screen")
                if (title.left < card.left + 8f || title.right > card.right || title.top < card.top || title.bottom > card.bottom)
                    fail("$name: \"${r.journalTitle}\" $title isn't inside its card $card")
            }
        }
    }

    private fun assertQuestionsWhole(name: String, r: os.meka.core.domain.ReflectionView) {
        listOf(r.wentWellPrompt to r.wentWellHints.size, r.dropPrompt to r.dropHints.size, r.mattersPrompt to r.mattersHints.size).forEach { (q, ideas) ->
            scrollTo(q)
            val node = compose.onAllNodes(plainText(q), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
                ?: fail("$name: the question \"$q\" isn't on screen")
            val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
            val lines = layouts.firstOrNull()?.lineCount ?: 0
            if (lines > 2) fail("$name: \"$q\" wraps to $lines lines beside what's written")
            val value = ReflectAnswerRules.value("", ideas)
            val under = compose.onAllNodes(plainText(value), useUnmergedTree = true).fetchSemanticsNodes()
                .any { it.boundsInRoot.top >= node.boundsInRoot.bottom - 1f }
            if (!under) fail("$name: \"$value\" doesn't read under \"$q\"")
        }
    }

    private fun plainText(text: String) = SemanticsMatcher("reads \"$text\"") { node ->
        node.config.getOrNull(SemanticsProperties.Text)?.any { DateGlue.plain(it.text) == text } == true
    }

    private fun clickNode(matcher: SemanticsMatcher, what: String) {
        val nodes = compose.onAllNodes(matcher and hasClickAction()).fetchSemanticsNodes()
        if (nodes.isEmpty()) fail("$what isn't a button")
        compose.onAllNodes(matcher and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        turns()
    }

    /** Works by hand: Targets and a target's row and sheet, a "Count as" row and its sheet, Undo, the questions, Save, the journal, Change. */
    private fun byHand() {
        val name = "review-balance-by-hand"
        val taps = Taps()
        // Walk-through 2026-11-22 A13: the shot said "Choir counts as self" over Choir still listed as not counted.
        val choir = "Choir" to BalanceArea.YOURSELF
        draw(ThemeChoice.DARK, Fill.MANY, taps, countSaid = BalanceRules.countAsLine(choir.first, choir.second, false), counted = choir)
        val counted = balance(Fill.MANY, choir)
        if (counted.unclear.any { it.title == choir.first }) fail("$name: Choir is counted as Self but still listed under not counted")
        if ((counted.uncounted ?: "") == (balance(Fill.MANY).uncounted ?: "")) fail("$name: the not-counted line didn't drop Choir (${counted.uncounted})")
        // Walk-through 2026-12-01 A9 (g4b 1): Self went 5 h 30 → 7 h, not 7 h 30, when Choir's 2 h joined it.
        val choirMin = balance(Fill.MANY).unclear.first { it.title == choir.first }.minutes
        val selfBefore = balance(Fill.MANY).rows.first { it.area == BalanceArea.YOURSELF }.minutes
        val selfAfter = counted.rows.first { it.area == BalanceArea.YOURSELF }.minutes
        if (selfAfter != selfBefore + choirMin) fail("$name: Self went $selfBefore → $selfAfter min, not up by Choir's $choirMin")
        scrollTo("Targets")
        // The fixture's Family target is set (10 h), so its row reads "10 h a week".
        val family = counted.rows.first { it.area == BalanceArea.FAMILY }
        val familyValue = BalanceTargetChoiceRules.value(family)
        fun targetRows() = compose.onAllNodesWithTag(BALANCE_TARGET_ROW_TAG).fetchSemanticsNodes().size
        if (targetRows() != 0) fail("$name: the targets show before a tap")
        clickNode(hasText("Targets"), "$name: Targets")
        if (taps.toggled != 1 || targetRows() == 0) fail("$name: Targets didn't open the targets")
        shoot("cover-dark-many-targets")
        assertLines("$name-targets", Fill.MANY)
        // Walk-through week 5, A17: one card row per area opening its sheet, no open chip row on the page.
        if (targetRows() != counted.rows.size) fail("$name: ${counted.rows.size} areas but ${targetRows()} target rows")
        if (onScreen("Family · a week")) fail("$name: the targets' chips are still open on the page")
        val familyRow = hasTestTag(BALANCE_TARGET_ROW_TAG) and hasContentDescription(BalanceTargetChoiceRules.row(family).spoken)
        if (compose.onAllNodes(familyRow).fetchSemanticsNodes().isEmpty()) fail("$name: no Family row reading \"$familyValue\"")
        compose.onAllNodes(familyRow)[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        until { sheetOpen() }
        if (!sheetOpen()) fail("$name: Family's target row didn't open its sheet")
        val targetSheet = BalanceTargetChoiceRules.sheet(family)
        if (!inSheet(targetSheet.title)) fail("$name: the sheet isn't Family's target")
        if (!inSheet(targetSheet.choices.last().line)) fail("$name: 14 h doesn't say what it means (${targetSheet.choices.last().line})")
        compose.onAllNodes(hasText("14 h") and hasClickAction() and hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)))[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        until { !sheetOpen() }
        if (taps.targets != listOf(BalanceArea.FAMILY to 14 * 60)) fail("$name: Family's sheet didn't set the target (${taps.targets})")
        if (sheetOpen()) fail("$name: a target choice didn't close the sheet")
        if (!onScreen("Quiz night · Self")) fail("$name: his choice isn't listed under Targets")
        scrollTo(BalanceCountChoiceRules.foot(counted) ?: fail("$name: no not-counted line"))
        val first = counted.unclear.first()
        if (onScreen("Don't count")) fail("$name: Count as's chips are open on the page")
        compose.onAllNodesWithTag(BALANCE_COUNT_ROW_TAG)[0].performSemanticsAction(SemanticsActions.OnClick)
        until { sheetOpen() }
        if (!sheetOpen()) fail("$name: the Count as row didn't open its sheet")
        val sheet = BalanceCountChoiceRules.sheet(first, counted.rows)
        if (!inSheet(sheet.title)) fail("$name: the sheet isn't about \"${first.title}\"")
        if (!inSheet(sheet.choices[1].line)) fail("$name: Health doesn't say what it does to the week (${sheet.choices[1].line})")
        compose.onAllNodes(hasText("Health") and hasClickAction() and hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)))[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        until { !sheetOpen() }
        if (taps.counted.firstOrNull() != (first.title to "HEALTH")) fail("$name: Count as didn't count \"${first.title}\" (${taps.counted})")
        if (sheetOpen()) fail("$name: a choice didn't close the sheet")
        scrollTo("Undo")
        clickNode(hasText("Undo"), "$name: Undo")
        if (taps.undone != 1) fail("$name: Undo did nothing")

        // Walk-through 2026-12-01 A19: a question's row opens its sheet; an idea goes in as a line; Done carries it back.
        scrollTo(ReflectionRules.WENT_WELL)
        compose.onNodeWithTag("reflect-went-well").performSemanticsAction(SemanticsActions.OnClick)
        until { answerOpen() }
        if (!answerOpen()) fail("$name: What went well's row didn't open its sheet")
        if (!inSheet(ReflectAnswerRules.IDEAS, GOAL_ADD_SHEET_TAG)) fail("$name: the sheet doesn't offer the week's ideas")
        clickNode(hasText("+ Shipped the release notes a day early") and hasAnyAncestor(hasTestTag(GOAL_ADD_SHEET_TAG)), "$name: a went-well idea")
        turns()
        if (!inSheet("✓ Shipped the release notes a day early", GOAL_ADD_SHEET_TAG)) fail("$name: the idea didn't go into the answer")
        clickNode(hasText(ReflectAnswerRules.DONE) and hasAnyAncestor(hasTestTag(GOAL_ADD_SHEET_TAG)), "$name: Done")
        until { !answerOpen() }
        if (answerOpen()) fail("$name: Done didn't close the sheet")
        if (!onScreen(ReflectAnswerRules.value("Shipped the release notes a day early", 0))) fail("$name: the row doesn't show what went well")
        // Week 10, A2 (g07 4): the answer reads whole under its question, never "Shipped the relea…" with half the row empty.
        if (ScreenShots.assertNotEllipsized(compose, name, setOf("Shipped the release notes a day early")) == 0) {
            fail("$name: What went well's answer isn't drawn to check")
        }
        compose.onNodeWithTag("reflect-drop").performSemanticsAction(SemanticsActions.OnClick)
        until { answerOpen() }
        compose.mainClock.autoAdvance = true
        compose.onNode(hasContentDescription(ReflectionRules.DROP_PROMPT) and hasSetTextAction()).performTextInput("Late-night emails")
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        clickNode(hasText(ReflectAnswerRules.DONE) and hasAnyAncestor(hasTestTag(GOAL_ADD_SHEET_TAG)), "$name: Done")
        until { !answerOpen() }
        turns()
        scrollTo("Save")
        clickNode(hasText("Save"), "$name: Save")
        if (taps.saved.singleOrNull() != listOf("Shipped the release notes a day early", "Late-night emails", "")) {
            fail("$name: Save didn't keep the answers (${taps.saved})")
        }
        scrollTo("Skip this week")
        clickNode(hasText("Skip this week"), "$name: Skip this week")
        if (taps.skipped != listOf(true)) fail("$name: Skip this week did nothing (${taps.skipped})")

        val journal = reflection(Fill.MANY).journalTitle
        scrollTo(journal)
        if (onScreen("Week of 5 Oct")) fail("$name: the journal's weeks show before a tap")
        clickNode(hasText(journal), "$name: $journal")
        if (!onScreen("Week of 5 Oct")) fail("$name: the journal didn't open")
        // Walk-through 2026-11-15 A19: the week's two went-well lines are a list under their question, so "Three runs"
        // never reads as an answer with its question missing.
        if (!onScreen("• Ran the team retro") || !onScreen("• Three runs")) {
            fail("$name: a two-line answer isn't shown as a list")
        }
        // Walk-through 2026-12-06 A12 (g3a 11): the week of 12 Oct reads as One saved it, not another week's answers.
        if (!onScreen("• Walked most days") || onScreen("Saying yes to every meeting")) {
            fail("$name: the journal's week of 12 Oct isn't the reflection One saved")
        }
        shoot("cover-dark-many-journal-open")
        assertLines("$name-journal-open", Fill.MANY)
        clickNode(hasContentDescription("Remove Week of 5 Oct's reflection"), "$name: Remove")
        if (taps.removed != listOf(ws - 14)) fail("$name: Remove didn't remove that week (${taps.removed})")

        // Walk-through week 5, A17: when it comes is one row opening a sheet, not Change unfolding open time chips.
        val start = reflection(Fill.MANY).startMinute
        scrollTo(ReflectionChoiceRules.HEAD)
        if (compose.onAllNodes(hasText("16:00") and hasClickAction()).fetchSemanticsNodes().isNotEmpty()) fail("$name: the times are open on the page")
        clickNode(hasContentDescription(ReflectionChoiceRules.row(start).spoken), "$name: ${ReflectionChoiceRules.HEAD}")
        until { sheetOpen() }
        if (!sheetOpen()) fail("$name: the Comes on Sundays row didn't open its sheet")
        if (!inSheet(ReflectionChoiceRules.TITLE)) fail("$name: the sheet isn't when the review comes")
        if (!inSheet(ReflectionChoiceRules.line(19 * 60))) fail("$name: 19:00 doesn't say what it does")
        compose.onAllNodes(hasText("19:00") and hasClickAction() and hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)))[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        until { !sheetOpen() }
        if (taps.times != listOf(19 * 60)) fail("$name: a time didn't set when it comes (${taps.times})")
        if (sheetOpen()) fail("$name: a time didn't close the sheet")
    }

    /** Works by hand on a week not asked for: Reflect now opens the questions. */
    private fun byHandFolded() {
        val name = "review-reflect-by-hand"
        draw(ThemeChoice.DARK, Fill.EMPTY)
        scrollTo(ReflectionRules.TITLE_THIS_WEEK)
        clickNode(hasText(ReflectionRules.TITLE_THIS_WEEK), "$name: Reflect now")
        if (!onScreen(ReflectionRules.WENT_WELL)) fail("$name: Reflect now didn't open the questions")
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun coverEmpty() { pane("cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverOne() { pane("cover-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverOneLight() { pane("cover-light-one", Fill.ONE, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverMany() { pane("cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun innerOne() { pane("inner-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun innerMany() { pane("inner-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun byHandTest() { byHand() }
    @Test @Config(qualifiers = ScreenShots.COVER) fun byHandFoldedTest() { byHandFolded() }
}
