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
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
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
import os.meka.android.goals.GOAL_ADD_SHEET_TAG
import os.meka.android.review.REVIEW_ADD_WIN_TAG
import os.meka.android.review.ReflectionActions
import os.meka.android.review.Week
import os.meka.android.screens.ShotReviewWeek.Fill
import os.meka.core.domain.CivilDate
import os.meka.core.domain.DateGlue
import os.meka.core.domain.GoalAddRules
import os.meka.core.domain.ReviewDone
import os.meka.core.domain.ReviewGoal
import os.meka.core.domain.ReviewHabit
import os.meka.core.domain.ReviewOpen
import os.meka.core.domain.ReviewRules
import os.meka.core.domain.ReviewTile
import os.meka.core.domain.WeeklyReviewView
import os.meka.core.domain.Win
import os.meka.core.domain.WinRow
import os.meka.core.domain.WinRules
import os.meka.core.domain.WinsView
import kotlin.test.fail

/**
 * The quality gate, slice 61 (build plan: "the rest of Ask's places' shots", Review): Ask → Daily → Review, the weekly
 * review, drawn from invented weeks: this week with nothing done yet, last week reviewed with one of everything, and a
 * full week (twelve done and three more, three habits, two goals, fasts, lists, five still open and two more, three
 * wins and the quarter's, counted north-star numbers), on the Fold's cover and inner screens, Dark (and one in Light).
 * Saved under `review/` and read for nonsense (no lone dash for a number not counted yet), cut lines, broken words,
 * split numbers and dates, a grey line leaving a word alone, and every button answering a 48 dp touch. By hand: ‹ goes
 * back a week, › is off on this week and goes forward on a past one, Done reviewing, a win kept from the "+ Add a win" sheet (no open box on the page), Remove
 * on a win and "This quarter" unfolding.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class ReviewScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private companion object { const val SETTLE_MS = 3_000L }


    /** Mon 19 Oct 2026; "today" is Saturday 24th (ShotReviewWeek, shared with ReviewBalanceReflectScreensTest). */
    private val ws = ShotReviewWeek.ws
    private val today = ShotReviewWeek.today

    private fun week(fill: Fill): WeeklyReviewView = ShotReviewWeek.week(fill)

    private fun winsView(fill: Fill): WinsView = when (fill) {
        Fill.EMPTY -> WinRules.view(emptyList(), ws, today, 10 * 60)
        Fill.ONE -> WinRules.view(ShotReviewWeek.wins(fill), ws - 7, today, 10 * 60)
        Fill.MANY -> WinRules.view(ShotReviewWeek.wins(fill), ws, today, 10 * 60)
    }

    private class Taps {
        val steps = mutableListOf<Int>()
        var reviewed = 0
        val added = mutableListOf<String>()
        val removed = mutableListOf<WinRow>()
        var quarter = 0
    }

    private fun turns(ms: Long = SETTLE_MS) {
        repeat((ms / 100).toInt()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
    }

    private fun onScreen(text: String): Boolean = ScreenShots.texts(compose).any { DateGlue.plain(it).contains(text) }

    private fun draw(theme: ThemeChoice, fill: Fill, taps: Taps = Taps()) {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        compose.mainClock.autoAdvance = false
        val v = week(fill)
        val w = winsView(fill)
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    Week(
                        v, w, null, { taps.steps += it },
                        balance = null, balanceSaid = null, setTarget = { _, _ -> }, toggleTargets = {},
                        countSaid = null, countAs = { _, _ -> }, undoCount = {},
                        reflection = null, reflectSaid = null, removedEntry = null,
                        act = ReflectionActions(save = { _, _, _, _, _ -> }, skip = {}, remove = {}, undoRemove = {}, tick = {}),
                        reviewDone = { taps.reviewed++ },
                        addWin = { taps.added += it },
                        removeWin = { taps.removed += it },
                        toggleQuarter = { taps.quarter++ },
                    )
                }
            }
        }
        turns()
        compose.waitForIdle()
    }

    private fun scrollTo(text: String) {
        // Glued lines (LoneWordGlue) hold their last words with no-break spaces, so match them plain.
        val plain = SemanticsMatcher("shows \"$text\"") { n ->
            n.config.getOrNull(SemanticsProperties.Text)?.any { DateGlue.plain(it.text).contains(text) } == true
        }
        // The clock runs while it scrolls: a lazy list's scroll waits for a frame (as in BriefScreensTest).
        compose.mainClock.autoAdvance = true
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(plain)
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        turns()
    }

    /**
     * Walk-through 2026-12-20 A11 (g06 5, g05 9: Review's rows sat loose on the page): every row on screen of Done, Still
     * open, Ahead and North star sits inside a section card's padded inside, and no two section cards touch.
     */
    private fun assertSectionsInCards(name: String, v: WeeklyReviewView) {
        if (!ReviewRules.SECTIONS_IN_CARDS) fail("$name: Review's sections aren't kept in cards")
        // The card and its padded inside are one layout node, so take whichever tag the tree kept, and the node's bounds.
        val inner = compose.onAllNodes(hasTestTag(os.meka.android.review.REVIEW_SECTION_INSIDE_TAG), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
        val outer = compose.onAllNodes(hasTestTag(os.meka.android.review.REVIEW_SECTION_CARD_TAG), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
        val insides = (inner + outer).distinct()
        val rows = v.done.map { it.title } + v.stillOpen.map { it.title } + v.aheadLines + v.northStar.map { it.label } +
            listOfNotNull(v.northStarPendingLine)
        for (w in rows) {
            val plain = SemanticsMatcher("is \"$w\"") { n ->
                n.config.getOrNull(SemanticsProperties.Text)?.any { DateGlue.plain(it.text) == DateGlue.plain(w) } == true
            }
            compose.onAllNodes(plain, useUnmergedTree = true).fetchSemanticsNodes()
                .filter { it.boundsInRoot.height > 0f && it.boundsInRoot.bottom > 0f }
                .forEach { n ->
                    val b = n.boundsInRoot
                    if (insides.none { c -> b.left >= c.left - 1f && b.right <= c.right + 1f && b.top >= c.top - 1f && b.bottom <= c.bottom + 1f })
                        fail("$name: \"$w\" $b isn't inside a section card (cards: $insides)")
                }
        }
        inner.ifEmpty { outer }.sortedBy { it.top }.zipWithNext()
            .forEach { (a, b) -> if (b.top < a.bottom + compose.density.density) fail("$name: section cards $a and $b touch") }
    }

    /** Every button drawn answers a 48 dp touch (‹ › were 44 dp, a win's Remove ~32 dp). */
    private fun assertTouchTargets(name: String) {
        val small = compose.onAllNodes(hasClickAction() and SemanticsMatcher("is a button") { it.config.getOrNull(SemanticsProperties.Role) == Role.Button })
            .fetchSemanticsNodes()
            .filter { it.size.height / compose.density.density < 47.5f }
            .map { n ->
                val label = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
                    ?: n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: "?"
                "\"$label\" ${(n.size.width / compose.density.density).toInt()}×${(n.size.height / compose.density.density).toInt()} dp"
            }
        if (small.isNotEmpty()) fail("$name: controls under 48 dp to tap:\n" + small.joinToString("\n") { "- $it" })

        // Walk-through 2026-12-01 A21: every link, pencil, arrow and chip on screen takes a whole 48 dp tap, a text link too.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
    }

    /**
     * Found and fixing week 7, A12 (g3a 7): Review gave the car insurance a third due date ("Was due Wed 21 Oct", and
     * "Was due Wed 14 Oct" last week) beside Car's, Life admin's and Lists' Sat 24 Oct. Fails when a review week lists it
     * on any other day, or lists it at all on a week that doesn't hold that day.
     */
    private fun assertCarInsuranceDay(name: String, v: os.meka.core.domain.WeeklyReviewView) {
        val due = ShotReviewWeek.carInsuranceDue
        if (due != os.meka.core.domain.CivilDate.toEpochDay(2026, 10, 24)) fail("$name: the car insurance isn't due Sat 24 Oct like Car's shots")
        val car = v.stillOpen.filter { it.title == ShotLife.CAR_INSURANCE }
        if (car.isNotEmpty() && due !in v.weekStart until v.weekStart + 7) fail("$name: the car insurance is open on a week it wasn't due (${car.map { it.detail }})")
        val want = os.meka.core.domain.ReviewRules.openLine(due, due = true, today = ShotReviewWeek.today)
        car.forEach { if (it.detail != want) fail("$name: the car insurance reads \"${it.detail}\", not \"$want\" (Car's day)") }
    }

    /**
     * Found and fixing week 8, A8 (g3b 3): this week ("many") reads against last week ("one") on the same timeline. Fails
     * when this week's "than the week before" lines don't count from last week's own Done tile and Interruptions total.
     */
    private fun assertWeeksAgree(name: String) {
        val now = week(Fill.MANY)
        val last = week(Fill.ONE)
        if (last.weekStart != now.weekStart - 7) fail("$name: last week's shot isn't the week before this week's")
        // Walk-through 2026-12-20 A6 (g06 11): Review's habits are the ones Habits and Goals keep, ticked as Habits has them.
        val kept = ShotLife.HABITS.map { it.name }.sorted()
        for (w in listOf(now, last)) {
            if (w.habits.map { it.title }.sorted() != kept) fail("$name: Review's habits ${w.habits.map { it.title }} aren't Habits' $kept")
        }
        for ((habit, day, mark) in ShotLife.habitMarks()) {
            val w = if (day >= now.weekStart) now else last
            if (day < w.weekStart || day < ShotLife.HABITS_MADE) continue
            val on = w.habits.first { it.title == habit }.days[(day - w.weekStart).toInt()]
            if (on != (mark == os.meka.core.domain.HabitMark.DONE)) fail("$name: $habit on day $day reads ${if (on) "ticked" else "not ticked"} beside Habits' $mark")
        }
        val lastDone = last.tiles.first { it.label == "Done" }.value
        val nowDone = now.tiles.first { it.label == "Done" }.value
        val want = os.meka.core.domain.ReviewRules.comparedLine(nowDone, lastDone)
        if (now.comparedLine != want) fail("$name: \"${now.comparedLine}\" over last week's Done $lastDone (want \"$want\")")
        val lastInt = last.northStar.first { it.key == os.meka.core.domain.InterruptionRules.KEY }.value?.toInt()
        val nowInt = now.northStar.first { it.key == os.meka.core.domain.InterruptionRules.KEY }.value?.toInt()
        if (lastInt == null || nowInt == null) fail("$name: Interruptions not counted on both weeks")
        val diff = nowInt - lastInt
        val wantInt = when {
            diff > 0 -> "$diff more than the week before"
            diff < 0 -> "${-diff} fewer than the week before"
            else -> "the same as the week before"
        }
        val line = now.northStar.first { it.key == os.meka.core.domain.InterruptionRules.KEY }.line
        if (!line.endsWith(wantInt)) fail("$name: Interruptions read \"$line\" over last week's $lastInt (want \"…$wantInt\")")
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
        val v = week(fill)
        val w = winsView(fill)
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertNumbersWhole(compose, name)
        ScreenShots.assertDatesWhole(compose, name)
        ScreenShots.assertReadable(compose, name, v.done.map { it.title } + v.stillOpen.map { it.title }, mustShow = false)
        val lines = listOfNotNull(v.comparedLine, v.habitsLine, v.fastingLine, v.reviewedLine, w.weekLine, v.northStarPendingLine) +
            v.listsLines + v.aheadLines + v.northStar.map { it.line } + v.goals.map { it.line }
        ScreenShots.assertNoLoneWords(compose, name, lines)
        ScreenShots.assertNoDotStartingALine(compose, name, lines)
        ScreenShots.assertEachOneLine(compose, name, v.stillOpen.map { it.detail } + v.habits.map { it.line } + listOf(v.rangeLabel))
        assertCarInsuranceDay(name, v)
        assertOneGold(name)
        assertWeeksAgree(name)
        assertTouchTargets(name)
        assertSectionsInCards(name, v)
    }

    private fun pane(name: String, fill: Fill, theme: ThemeChoice = ThemeChoice.DARK) {
        val v = week(fill)
        draw(theme, fill)
        // Shot first, so a failing screen is still in the `fold-screens` artifact to look at.
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("review", name))
        if (!onScreen("Review")) fail("$name: no title")
        if (!onScreen(v.title)) fail("$name: the week's title \"${v.title}\" isn't on screen")
        if (!onScreen(v.rangeLabel)) fail("$name: the week's dates \"${v.rangeLabel}\" aren't on screen")
        v.tiles.forEach { if (!onScreen(it.label)) fail("$name: the ${it.label} tile isn't shown") }
        assertLines(name, fill)
        // Further down: the wins, then what's still open, the week ahead and the north star (the lone dash lived here).
        scrollTo("WINS")
        // A11: when the wins were on screen already the scroll does nothing; the opening shot shows them, so no copy is kept.
        val last = if (ScreenShots.shootUnlessSame(compose, "review", "$name-wins", name)) "$name-wins" else name
        assertLines("$name-wins", fill)
        // Walk-through 2026-12-06 A15: "+ Add a win" reads in the strong ink beside the page's one gold.
        if (compose.onAllNodes(hasTestTag(REVIEW_ADD_WIN_TAG), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() &&
            compose.onAllNodes(SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, false), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
        ) fail("$name: + Add a win isn't marked as drawn in the ink")
        // The north star's last line: the rows never counted, said once (A18 g4b 13).
        val pendingLine = v.northStarPendingLine ?: fail("$name: the fixture has no north-star pending line")
        scrollTo(pendingLine.substringBefore(":").substringBefore("."))
        ScreenShots.shootUnlessSame(compose, "review", "$name-north", last)
        assertLines("$name-north", fill)
        if (onScreen("—")) fail("$name: a north-star number not counted yet shows a dash")
        when (fill) {
            Fill.EMPTY -> {
                if (!onScreen("Nothing counted yet")) fail("$name: nothing counted doesn't say so once")
                if (onScreen("Counted once")) fail("$name: an uncounted north-star row is still drawn on its own")
                scrollTo("Done reviewing")
                if (!onScreen("Done reviewing")) fail("$name: no Done reviewing")
            }
            Fill.ONE -> {
                // A11 (2026-12-20): with the sections in cards the page is taller, so on the open Fold the line sits further down.
                scrollTo("Reviewed Sun 18 Oct at 18:42")
                if (!onScreen("Reviewed Sun 18 Oct at 18:42")) fail("$name: a reviewed week doesn't say when")
                // Week 8, A15: a met habit's line is in ink (Brush teeth and No shop coffee met their four days).
                v.habits.firstOrNull { it.met }?.let { scrollTo(it.title); assertOneGold("$name-habits", marked = 1) } ?: fail("$name: no met habit to check")
                // A6 (g06 11): last week lists Habits' eight habits, so North star sits further down the page.
                scrollTo("1 change you kept")
                if (!onScreen("1 change you kept")) fail("$name: a quiet week's one thing handled isn't counted")
                // A18 g4b 14: the finish control keeps its words once done, a check and no longer a button.
                scrollTo(ReviewRules.DONE_REVIEWING_MARK)
                if (!onScreen(ReviewRules.DONE_REVIEWING_MARK)) fail("$name: a reviewed week's finish control lost its words")
                if (compose.onAllNodes(hasText(ReviewRules.DONE_REVIEWING) and hasClickAction()).fetchSemanticsNodes().isNotEmpty()) {
                    fail("$name: Done reviewing offered on a week already reviewed")
                }
                // Walk-through 2026-12-06 A11 (g3b 3): the reviewed mark is a quiet state, never a gold action.
                compose.onNode(hasTestTag("review-reviewed") and SemanticsMatcher.expectValue(os.meka.android.ask.GoldActionKey, false), useUnmergedTree = true).assertExists()
                if (compose.onAllNodes(SemanticsMatcher.expectValue(os.meka.android.ask.GoldActionKey, true), useUnmergedTree = true).fetchSemanticsNodes().any { n ->
                        n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.any { it.text.contains(ReviewRules.DONE_REVIEWING) } == true
                    }) fail("$name: a reviewed week's mark counts as a gold action")
                // The same slots as a busy week's: "1 decision made" under From your lists, never under Fasting.
                scrollTo(ReviewRules.LISTS_TITLE.uppercase())
                if (onScreen(ReviewRules.FASTING_TITLE.uppercase())) fail("$name: a Fasting heading with no fasts")
                scrollTo(ReviewRules.AHEAD_THIS_WEEK.uppercase())
                if (!onScreen(ReviewRules.AHEAD_THIS_WEEK.uppercase())) fail("$name: the week ahead isn't headed Ahead · this week")
            }
            Fill.MANY -> {
                if (!onScreen("Interruptions")) fail("$name: Interruptions isn't listed")
                if (!onScreen("4 changes you kept · 2 calls screened · 6 emails tidied")) fail("$name: Handled doesn't say what it counted")
                if (!onScreen("75%")) fail("$name: the approval rate isn't shown")
                if (!onScreen("about 17 min")) fail("$name: Time returned doesn't follow what was handled")
                scrollTo("and 2 more")
                if (!onScreen("and 2 more")) fail("$name: still open's \"and 2 more\" isn't shown")
                // Walk-through 2026-12-06 A15: the still-open dates read in the ink; Done reviewing is the page's one gold.
                val lit = compose.onAllNodes(SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, true), useUnmergedTree = true).fetchSemanticsNodes().size
                if (lit > 0) fail("$name: $lit still-open dates or lines in gold beside Done reviewing")
                val checked = compose.onAllNodes(SemanticsMatcher.keyIsDefined(os.meka.android.ask.LitGoldKey), useUnmergedTree = true).fetchSemanticsNodes().size
                if (checked == 0) fail("$name: no still-open date checked for gold")
                // Week 8, A15: a met habit's line and a goal's bar are in ink.
                // A6 (g06 11): every habit is a daily one and today is Saturday, so none reads met yet (last week's do).
                v.habits.firstOrNull { it.met }?.let { fail("$name: ${it.title} reads met before its week is out (${it.line})") }
                v.goals.firstOrNull()?.let { scrollTo(it.title); assertOneGold("$name-goals", marked = 1) } ?: fail("$name: no goal to check")
                // A18 g4b 14: fasting and Lists each under their own heading; the week ahead headed as on a quiet week.
                scrollTo(ReviewRules.FASTING_TITLE.uppercase())
                if (!onScreen(ReviewRules.FASTING_TITLE.uppercase())) fail("$name: the fasts have no Fasting heading")
                scrollTo(ReviewRules.LISTS_TITLE.uppercase())
                if (!onScreen(ReviewRules.LISTS_TITLE.uppercase())) fail("$name: what closed in Lists has no From your lists heading")
                if (onScreen("FASTING AND LISTS")) fail("$name: the old shared Fasting and lists heading is back")
                scrollTo(ReviewRules.AHEAD_NEXT_WEEK.uppercase())
                if (!onScreen(ReviewRules.AHEAD_NEXT_WEEK.uppercase())) fail("$name: the week ahead isn't headed Ahead · next week")
            }
        }
    }

    private fun clickNode(matcher: SemanticsMatcher, what: String) {
        val nodes = compose.onAllNodes(matcher and hasClickAction()).fetchSemanticsNodes()
        if (nodes.isEmpty()) fail("$what isn't a button")
        compose.onAllNodes(matcher and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        turns()
    }

    /** Works by hand: ‹ and ›, Done reviewing, keeping a win, Remove and "This quarter". */
    private fun byHand() {
        val name = "review-by-hand"
        val taps = Taps()
        draw(ThemeChoice.DARK, Fill.MANY, taps)
        clickNode(hasContentDescription("Previous week"), "$name: ‹")
        if (taps.steps != listOf(-1)) fail("$name: ‹ didn't step back a week (${taps.steps})")
        if (compose.onAllNodes(hasContentDescription("Next week") and hasClickAction()).fetchSemanticsNodes().isNotEmpty()) {
            fail("$name: › can be tapped on this week")
        }
        // Walk-through week 5, A17: "+ Add a win" is a row opening a sheet; no open box on the page.
        val wins = winsView(Fill.MANY)
        scrollTo(WinRules.ADD_ROW)
        if (openBox(wins.hint)) fail("$name: an open \"${wins.hint}\" box on the page")
        compose.onNodeWithTag(REVIEW_ADD_WIN_TAG, useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        turns(1_000)
        if (!sheetOpen()) fail("$name: + Add a win opened no sheet")
        if (addEnabled(wins.sheet.title)) fail("$name: the win sheet's Add is lit with nothing typed")
        typeInto(wins.sheet.spokenHint, " - ")
        if (addEnabled(wins.sheet.title)) fail("$name: the win sheet's Add is lit for a lone dash")
        val close = compose.onAllNodes(hasText(GoalAddRules.CLOSE) and hasClickAction(), useUnmergedTree = true)
        if (close.fetchSemanticsNodes().isEmpty()) fail("$name: the win sheet has no Close")
        close[0].performSemanticsAction(SemanticsActions.OnClick)
        turns(1_000)
        if (sheetOpen()) fail("$name: Close left the win sheet open")
        if (taps.added.isNotEmpty()) fail("$name: closing the sheet kept a win (${taps.added})")
        compose.onNodeWithTag(REVIEW_ADD_WIN_TAG, useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        turns(1_000)
        typeInto(wins.sheet.spokenHint, "Led the planning session")
        if (!addEnabled(wins.sheet.title)) fail("$name: Add stayed dark with a win typed")
        tapSaid("Add, ${wins.sheet.title}")
        if (taps.added != listOf("Led the planning session")) fail("$name: the sheet didn't keep the win (${taps.added})")
        if (sheetOpen()) fail("$name: the win sheet stayed open after Add")
        clickNode(hasContentDescription("Remove Calm handover with the new starter"), "$name: a win's Remove")
        if (taps.removed.map { it.id } != listOf("w2")) fail("$name: Remove didn't remove that win (${taps.removed.map { it.id }})")
        scrollTo("This quarter")
        if (onScreen("Week of 5 Oct")) fail("$name: the quarter's weeks show before a tap")
        clickNode(hasText("This quarter", substring = true), "$name: This quarter")
        if (taps.quarter != 1 || !onScreen("Week of 5 Oct")) fail("$name: This quarter didn't unfold its weeks")
        scrollTo("Done reviewing")
        clickNode(hasText("Done reviewing"), "$name: Done reviewing")
        if (taps.reviewed != 1) fail("$name: Done reviewing did nothing")
    }

    private fun sheetOpen() = compose.onAllNodes(hasTestTag(GOAL_ADD_SHEET_TAG), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun openBox(spoken: String) = compose.onAllNodes(
        hasContentDescription(spoken) and SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText), useUnmergedTree = true,
    ).fetchSemanticsNodes().isNotEmpty()

    /** The sheet is a dialog, a second root: tap across both by what a screen reader says. */
    private fun tapSaid(said: String) {
        val n = compose.onAllNodes(hasContentDescription(said), useUnmergedTree = true)
        if (n.fetchSemanticsNodes().isEmpty()) fail("Review: nothing to tap says \"$said\"")
        n[0].performSemanticsAction(SemanticsActions.OnClick)
        turns(1_000)
    }

    private fun typeInto(spoken: String, text: String) {
        val f = compose.onAllNodes(hasContentDescription(spoken) and SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText), useUnmergedTree = true)
        if (f.fetchSemanticsNodes().isEmpty()) fail("Review: the sheet has no \"$spoken\" field")
        f[0].performSemanticsAction(SemanticsActions.SetText) { it(androidx.compose.ui.text.AnnotatedString(text)) }
        turns(300)
    }

    private fun addEnabled(sheetTitle: String) = compose.onAllNodes(hasContentDescription("Add, $sheetTitle"), useUnmergedTree = true)
        .fetchSemanticsNodes().firstOrNull()?.config?.contains(SemanticsProperties.Disabled) == false

    /** Works by hand on a past week: › steps forward. */
    private fun byHandPast() {
        val name = "review-by-hand-past"
        val taps = Taps()
        draw(ThemeChoice.DARK, Fill.ONE, taps)
        clickNode(hasContentDescription("Next week"), "$name: ›")
        if (taps.steps != listOf(1)) fail("$name: › didn't step forward a week (${taps.steps})")
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun coverEmpty() { pane("cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverOne() { pane("cover-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverOneLight() { pane("cover-light-one", Fill.ONE, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverMany() { pane("cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun innerOne() { pane("inner-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun innerMany() { pane("inner-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun byHandTest() { byHand() }
    @Test @Config(qualifiers = ScreenShots.COVER) fun byHandPastTest() { byHandPast() }
}
