package os.meka.android.screens

import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.text.TextLayoutResult
import android.os.Looper
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import org.robolectric.Shadows
import os.meka.android.ask.LIFE_TILE_TAG
import os.meka.android.designsystem.MekaSpace
import os.meka.core.domain.BoardFitRules
import os.meka.core.domain.DateGlue
import os.meka.core.domain.DotBreak
import os.meka.core.domain.DurationGlue
import os.meka.core.domain.LifePageRules
import os.meka.core.domain.LifePageView
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.PhraseGlue
import os.meka.core.domain.ScreenSenseRules
import androidx.compose.ui.test.onAllNodesWithTag
import kotlin.test.fail

/**
 * The quality gate's shared pieces (build plan: "a quality gate so Meka stops being the tester"): the Fold's two
 * screens as Robolectric qualifiers, where the images go, and the "no nonsense on screen" read of everything a screen
 * shows (core [ScreenSenseRules]).
 */
object ScreenShots {
    /** The Galaxy Fold's cover screen, ≈ 904 × 2316 px at 420 dpi. */
    const val COVER = "w344dp-h882dp-420dpi"

    /** The Galaxy Fold's inner screen, ≈ 2176 × 1812 px at 420 dpi. */
    const val INNER = "w829dp-h690dp-420dpi"

    /** `build/outputs/roborazzi/<area>/<name>.png` under the app module; CI uploads the folder as `fold-screens`. */
    fun path(area: String, name: String) = "build/outputs/roborazzi/$area/$name.png"

    /** Every piece of text on screen, in tree order (unmerged, so each Text counts once). */
    fun texts(compose: ComposeContentTestRule): List<String> {
        val out = mutableListOf<String>()
        fun walk(n: SemanticsNode) {
            n.config.getOrNull(SemanticsProperties.Text)?.forEach { out += it.text }
            n.config.getOrNull(SemanticsProperties.EditableText)?.let { out += it.text }
            n.config.getOrNull(SemanticsProperties.StateDescription)?.let { out += it }
            n.children.forEach { walk(it) }
        }
        walk(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        return out
    }

    /**
     * Found and fixing, week 8, A15: the task sheet on screen keeps one gold thing, its Done pill ([doneIsGold]; none
     * beside a list that has its own), everything else marked and in ink, and its rows sit in cards.
     */
    fun assertTaskSheetGold(compose: ComposeContentTestRule, name: String, doneIsGold: Boolean = true) {
        fun marked(gold: Boolean) = compose.onAllNodes(
            SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, gold) and hasAnyAncestor(hasTestTag(os.meka.android.today.TASK_SHEET_TAG)),
            useUnmergedTree = true,
        ).fetchSemanticsNodes()
        val gold = marked(true)
        if (gold.size != (if (doneIsGold) 1 else 0)) fail("$name: ${gold.size} gold things on the task sheet")
        gold.forEach {
            if (it.config.getOrNull(SemanticsProperties.TestTag) != os.meka.android.today.TASK_SHEET_DONE_TAG) fail("$name: something beside Done is gold on the task sheet")
        }
        // When, Repeat, + Add notes or the notes, the checklist's add and Start from template at least.
        if (marked(false).size < 4) fail("$name: only ${marked(false).size} things on the task sheet checked for gold")
        val cards = compose.onAllNodes(hasTestTag(os.meka.android.today.TASK_SHEET_CARD_TAG), useUnmergedTree = true).fetchSemanticsNodes().size
        if (cards < 3) fail("$name: $cards cards on the task sheet, not When's, the notes' and the checklist's")
    }

    /**
     * Found and fixing, week 8, A15: the open choice sheet keeps one gold thing (core ChoiceSheetGold): the chosen
     * choice's dot, or Done where [several] may be ticked; with nothing chosen, none. Every dot and the button are checked.
     */
    fun assertChoiceSheetGold(compose: ComposeContentTestRule, name: String, several: Boolean = false) {
        val inSheet = hasAnyAncestor(hasTestTag(os.meka.android.notify.NOTIFY_CHOICE_SHEET_TAG))
        fun count(m: SemanticsMatcher) = compose.onAllNodes(m and inSheet, useUnmergedTree = true).fetchSemanticsNodes().size
        fun marked(gold: Boolean) = SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, gold)
        val chosen = SemanticsMatcher.expectValue(SemanticsProperties.Selected, true)
        val rows = count(SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected))
        if (rows == 0) fail("$name: no choices in the sheet")
        val want = if (several || count(chosen) == 1) 1 else 0
        val gold = count(marked(true))
        if (gold != want) fail("$name: $gold gold things in the choice sheet, not $want")
        val right = if (several) count(marked(true) and hasText("Done")) else count(marked(true) and hasAnyAncestor(chosen))
        if (right != want) fail("$name: the sheet's gold isn't ${if (several) "Done" else "the chosen choice's dot"}")
        if (count(marked(false)) != rows + 1 - want) fail("$name: ${count(marked(false))} of the sheet's $rows dots and its button checked and in ink")
    }

    /**
     * Found and fixing, week 8, A15: Goals keeps one gold thing (core GoalsPageGold): the import card's Add with [importing],
     * else + New habit. [scrolled]: a page whose + New habit may be off screen, so none in gold is right too.
     */
    fun assertGoalsGold(compose: ComposeContentTestRule, name: String, importing: Boolean = false, scrolled: Boolean = false) {
        fun count(m: SemanticsMatcher) = compose.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().size
        val marked = SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, true)
        val habitTag = hasTestTag(os.meka.android.goals.GOALS_ADD_HABIT_TAG)
        val gold = count(marked)
        val want = if (importing || !scrolled || count(habitTag) > 0) 1 else 0
        if (gold != want) fail("$name: $gold gold things on Goals, not $want")
        val right = if (importing) count(marked and hasAnyDescendant(hasTestTag("${os.meka.android.goals.STUDY_IMPORT_TAG}-add"))) else count(marked and habitTag)
        if (right != want) fail("$name: Goals' gold isn't ${if (importing) "the import card's Add" else "+ New habit"}")
        if (count(SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, false)) == 0) fail("$name: nothing else on Goals was checked for gold")
    }

    /** Week 8, A15 (core MoneyBillsGold): nothing on Money's Bills says it's gold but the paid bar; at least [inInk] things say they're not. */
    fun assertBillsGold(compose: ComposeContentTestRule, name: String, inInk: Int = 0) {
        fun marked(gold: Boolean) = compose.onAllNodes(SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, gold), useUnmergedTree = true).fetchSemanticsNodes()
        val beside = marked(true).map { it.config.getOrNull(SemanticsProperties.TestTag) ?: "unnamed" }.filter { it != "money-bills-bar" }
        if (beside.isNotEmpty()) fail("$name: gold on Bills beside the paid bar: $beside")
        if (marked(false).size < inInk) fail("$name: only ${marked(false).size} things on Bills checked for gold, not $inInk")
    }

    /** Week 8, A15 (core MoneyBillsGold): Done is the one gold thing on a Bills sheet ([sheet]); at least [inInk] other things on it say they're not. */
    fun assertBillsSheetGold(compose: ComposeContentTestRule, name: String, sheet: String, inInk: Int = 0) {
        fun marked(gold: Boolean) = compose.onAllNodes(
            SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, gold) and hasAnyAncestor(hasTestTag(sheet)), useUnmergedTree = true,
        ).fetchSemanticsNodes()
        val gold = marked(true).map { it.config.getOrNull(SemanticsProperties.TestTag) ?: "unnamed" }
        if (gold != listOf("$sheet-done")) fail("$name: gold on the sheet is $gold, not Done alone")
        if (marked(false).size < inInk) fail("$name: only ${marked(false).size} things beside Done checked for gold, not $inInk")
    }

    /**
     * Week 8, A15 (core MoneyPaymentGold): a payment's sheet, or the sorter, keeps one gold thing: Done, or the New category
     * form's Create ([createLeads]) once it has a name; at least [inInk] other things on it say they're not.
     */
    fun assertPaymentSheetGold(compose: ComposeContentTestRule, name: String, inInk: Int, createLeads: Boolean = false) {
        fun marked(gold: Boolean) = compose.onAllNodes(
            SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, gold) and hasAnyAncestor(hasTestTag("money-sheet")), useUnmergedTree = true,
        ).fetchSemanticsNodes().map { it.config.getOrNull(SemanticsProperties.TestTag) ?: "unnamed" }
        val want = if (createLeads) "money-new-create" else "money-sheet-done"
        if (marked(true) != listOf(want)) fail("$name: gold on the payment sheet is ${marked(true)}, not $want alone")
        if (marked(false).size < inInk) fail("$name: only ${marked(false)} on the payment sheet checked for gold, not $inInk")
    }

    /**
     * Week 8, A15: a payment's sheet, and the sorter, keep their foot in view however long the chips are: each of [foot]
     * is drawn whole on the screen, inside the sheet and under the scrolling chips, and the payee's head sits above them.
     */
    fun assertPaymentFootInView(compose: ComposeContentTestRule, name: String, vararg foot: String) {
        fun box(tag: String): Pair<Float, Float> {
            val n = compose.onNode(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNode()
            return n.positionInRoot.y to n.positionInRoot.y + n.size.height
        }
        val screen = box("screen")
        val sheet = box("money-sheet")
        val head = box("money-sheet-head")
        val body = compose.onNode(hasTestTag("money-sheet-body"), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        if (sheet.first < screen.first + 16f) fail("$name: the sheet $sheet sits against the top of the screen $screen")
        if (head.first < sheet.first || body.top < head.second - 1f) fail("$name: the chips ${body.top} scroll over the payee $head")
        for (tag in foot) {
            val (top, bottom) = box(tag)
            if (bottom <= top || bottom > minOf(sheet.second, screen.second) + 1f) fail("$name: $tag ($top to $bottom) runs off the sheet $sheet on $screen")
            if (top < body.bottom - 1f) fail("$name: $tag ($top) sits among the chips, which end at ${body.bottom}")
        }
    }

    /** Whether a blank page's empty card (with its one button) is on screen. */
    fun emptyCardShown(compose: ComposeContentTestRule): Boolean {
        fun count(tag: String) = compose.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().size
        return count(os.meka.android.ask.LIFE_EMPTY_TAG) + count(os.meka.android.ask.KIDS_EMPTY_TAG) > 0
    }

    /**
     * Walk-through 2026-12-01 A16, one gold action per screen, and 2026-12-06 A15, one add: while a page's empty card
     * (with its one gold button) is shown, + Add isn't drawn at all; otherwise + Add is the gold pill. [addKept] for a
     * page whose empty card's button does only part of + Add's job (Car's opens the dates; + Add also parks): + Add
     * stays beside it, outlined, never gold.
     */
    fun assertOneGoldAdd(compose: ComposeContentTestRule, name: String, addKept: Boolean = false) {
        fun count(tag: String) = compose.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().size
        val empty = emptyCardShown(compose)
        val gold = count(os.meka.android.ask.LIFE_ADD_GOLD_TAG)
        val quiet = count(os.meka.android.ask.LIFE_ADD_QUIET_TAG)
        if (empty && gold > 0) fail("$name: a gold + Add beside the empty card's gold button")
        if (empty && !addKept && quiet > 0) fail("$name: + Add drawn beside the empty card's button, two adds")
        if (!empty && quiet > 0) fail("$name: + Add is outlined though no empty card holds the gold action")
        // Walk-through 2026-12-06 A15: + Add is the page's one gold; no tile number, row day or card link beside it is gold.
        val litGold = compose.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, true), useUnmergedTree = true).fetchSemanticsNodes().size
        if (litGold > 0) fail("$name: $litGold tile numbers or row days in gold beside + Add")
        val goldLinks = compose.onAllNodes(hasTestTag(os.meka.android.ask.LIFE_CARD_MORE_TAG) and
            androidx.compose.ui.test.SemanticsMatcher.expectValue(os.meka.android.ask.GoldActionKey, true), useUnmergedTree = true).fetchSemanticsNodes().size
        if (goldLinks > 0) fail("$name: $goldLinks gold card links beside + Add")
        val marked = compose.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(os.meka.android.ask.LitGoldKey), useUnmergedTree = true).fetchSemanticsNodes().size
        val tiles = count(os.meka.android.ask.LIFE_TILE_TAG)
        if (tiles > 0 && marked < tiles) fail("$name: $tiles tiles but only $marked tile numbers or row days checked for gold")
    }

    /**
     * Found and fixing, week 9, A15 (g16 4): a Life page's ⓘ is help, drawn in the quiet inks and marked not gold, so it
     * never stands beside + Add as a second gold.
     */
    fun assertInfoInInk(compose: ComposeContentTestRule, name: String) {
        val infos = compose.onAllNodes(hasTestTag(os.meka.android.ask.LIFE_INFO_TAG), useUnmergedTree = true).fetchSemanticsNodes()
        if (infos.isEmpty()) fail("$name: no ⓘ in the header")
        infos.forEach { n ->
            val gold = n.config.getOrNull(os.meka.android.ask.LitGoldKey) ?: fail("$name: the ⓘ isn't checked for gold")
            if (gold) fail("$name: the ⓘ is drawn in gold beside + Add")
        }
    }

    /** Fails the test, naming each one, when the screen shows something a person would read as broken. */
    fun assertSensible(compose: ComposeContentTestRule, name: String) {
        val problems = ScreenSenseRules.problems(texts(compose))
        if (problems.isNotEmpty()) fail("$name shows nonsense:\n" + ScreenSenseRules.report(problems))
    }

    /** One piece of text as laid out: [cut] when it ends in "…", [wholeLines] the characters on its lines before that. */
    data class Laid(val text: String, val cut: Boolean, val wholeLines: Int)

    /** Every piece of text on screen as laid out (unmerged, each Text once). */
    fun laidOut(compose: ComposeContentTestRule): List<Laid> {
        val out = mutableListOf<Laid>()
        fun walk(n: SemanticsNode) {
            val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
            val action = n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
            if (text != null && action != null) {
                val results = mutableListOf<TextLayoutResult>()
                action(results)
                results.firstOrNull()?.let { r ->
                    val cutLine = (0 until r.lineCount).firstOrNull { r.isLineEllipsized(it) }
                    out += Laid(text, cutLine != null, if (cutLine == null) text.length else r.getLineStart(cutLine))
                }
            }
            n.children.forEach { walk(it) }
        }
        walk(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        return out
    }

    /** The bottom (px) of every piece of text on screen, for a test that checks the gap under what's above. */
    fun laidOutBounds(compose: ComposeContentTestRule): List<Float> {
        val out = mutableListOf<Float>()
        fun walk(n: SemanticsNode) {
            if (n.config.getOrNull(SemanticsProperties.Text) != null) out += n.boundsInRoot.bottom
            n.children.forEach { walk(it) }
        }
        walk(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        return out
    }

    /**
     * The quality gate's "cut to a word or two" (2026-10-22, the Week board's first shots): fails, naming each one, when
     * one of [titles] is cut before it can be read ([BoardFitRules.titleReadable]) or any short line (a header, a
     * capacity or free-time line, up to [BoardFitRules.WHOLE_TITLE] characters) ends in "…". [mustShow] false for a
     * scrolling list (Today), where a title below the fold isn't drawn yet: only the titles on screen are checked.
     */
    fun assertReadable(compose: ComposeContentTestRule, name: String, titles: List<String>, mustShow: Boolean = true) {
        val laid = laidOut(compose)
        val problems = buildList {
            titles.forEach { t ->
                val shown = laid.filter { it.text == t || DateGlue.plain(it.text) == t || DotBreak.plain(it.text) == DateGlue.plain(t) }
                if (shown.isEmpty() && mustShow) add("\"$t\" isn't on screen")
                shown.filterNot { BoardFitRules.titleReadable(t, it.cut, it.wholeLines) }
                    .forEach { add("\"$t\" is cut after ${it.wholeLines} characters") }
            }
            laid.filter { it.cut && it.text !in titles && it.text.length <= BoardFitRules.WHOLE_TITLE }
                .forEach { add("\"${it.text}\" is cut short") }
        }
        if (problems.isNotEmpty()) fail("$name has words cut off:\n" + problems.joinToString("\n") { "- $it" })
    }

    /**
     * The quality gate's "lanes line up" (Week board slice 9, 2026-10-22: Sat and Sun started their cards a line higher
     * than Thu and Fri): fails when the tops of [texts] (one per lane, e.g. each lane's first card) differ by more than
     * a pixel.
     */
    fun assertLevel(compose: ComposeContentTestRule, name: String, texts: List<String>) {
        val tops = texts.associateWith { t ->
            compose.onAllNodes(hasText(t), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot?.top
                ?: fail("$name: \"$t\" isn't on screen")
        }
        val highest = tops.values.min()
        val off = tops.filterValues { it - highest > 1f }
        if (off.isNotEmpty()) fail("$name: the lanes' first cards don't line up:\n" + tops.entries.joinToString("\n") { "- \"${it.key}\" at ${it.value} px" })
    }

    /**
     * The same "lanes line up", measured by the card that holds each of [texts] (the node tagged [tag] around it) rather
     * than the text itself: the Week board's planner cards (Option B, slice 1) put a time and duration line above some
     * titles and not others, so the cards' tops are what must be level.
     */
    fun assertLevelBy(compose: ComposeContentTestRule, name: String, texts: List<String>, tag: String) {
        val cards = mutableListOf<SemanticsNode>()
        fun walk(n: SemanticsNode) {
            if (n.config.getOrNull(SemanticsProperties.TestTag) == tag) cards += n
            n.children.forEach { walk(it) }
        }
        walk(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        fun holds(n: SemanticsNode, t: String): Boolean =
            n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } == t || n.children.any { holds(it, t) }
        val tops = texts.associateWith { t ->
            cards.firstOrNull { holds(it, t) }?.boundsInRoot?.top ?: fail("$name: no card holds \"$t\"")
        }
        val highest = tops.values.min()
        val off = tops.filterValues { it - highest > 1f }
        if (off.isNotEmpty()) fail("$name: the lanes' first cards don't line up:\n" + tops.entries.joinToString("\n") { "- \"${it.key}\" at ${it.value} px" })
    }

    /**
     * The quality gate's "one row" (Today's re-shot, 2026-10-22: on the cover screen Up next's Open wrapped alone under
     * Done and Tomorrow): fails when the nodes tagged [tag] don't all start at the same height.
     */
    fun assertOneRow(compose: ComposeContentTestRule, name: String, tag: String) {
        val tops = compose.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot.top }
        if (tops.isEmpty()) return
        val highest = tops.min()
        if (tops.any { it - highest > 1f }) fail("$name: the $tag row wraps (tops ${tops.joinToString()} px)")
    }

    /** Fails unless [text] is on screen (as words or as what TalkBack reads), e.g. the greeting for the core's time. */
    /** True when a node's text or description contains [text] (merged or not). */
    fun shows(compose: ComposeContentTestRule, text: String): Boolean =
        compose.onAllNodes(hasText(text, substring = true) or hasContentDescription(text, substring = true) or plainText(text, substring = true), useUnmergedTree = true)
            .fetchSemanticsNodes().isNotEmpty()

    /**
     * Waits, by turns, until [text] is on screen, then asserts it (the flaky screen tests, 2026-10-26–30: the core had
     * changed but the screen hadn't caught up yet). Each turn runs the main looper, gives the core's own thread a little
     * real time and moves the frame clock on; it stops as soon as the text shows, and fails after [turns] turns.
     * Never a skip: a screen that never shows the text still fails.
     */
    fun awaitShows(compose: ComposeContentTestRule, name: String, text: String, turns: Int = 80, atLeastMs: Long = 0L) {
        // [atLeastMs]: keep waiting for at least this much real time even once the turns are used (StudyImportScreensTest
        // flaked again after 320 turns on a busy runner, ci run 43789768255: the core's thread hadn't answered yet).
        val start = System.currentTimeMillis()
        var i = 0
        while (!shows(compose, text) && (i++ < turns || System.currentTimeMillis() - start < atLeastMs)) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(25)
            compose.mainClock.advanceTimeBy(100)
        }
        assertShows(compose, name, text)
    }

    /**
     * Found and fixing, week 9, A15 (core PageCloseRules): the page's top Close is drawn, checked for gold, and in ink;
     * no Close on screen is gold.
     */
    fun assertCloseInInk(compose: ComposeContentTestRule, name: String) {
        fun closes(gold: Boolean) = compose.onAllNodes(
            hasText(os.meka.core.domain.PageCloseRules.LABEL) and SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, gold),
            useUnmergedTree = true,
        ).fetchSemanticsNodes().size
        if (closes(true) > 0) fail("$name: Close is drawn gold")
        if (closes(false) == 0) fail("$name: Close isn't checked for gold (not drawn through PageClose)")
    }

    fun assertShows(compose: ComposeContentTestRule, name: String, text: String) {
        val found = compose.onAllNodes(hasText(text, substring = true) or hasContentDescription(text, substring = true), useUnmergedTree = true)
            .fetchSemanticsNodes()
        // A line drawn with no-break spaces (LoneWordGlue, DateGlue) reads the same: the words are compared as plain.
        // A " · " line drawn by DotListText may break at a dot (DotBreak): it is read back as one plain line.
        if (found.isEmpty() && texts(compose).none { DotBreak.plain(it).contains(DateGlue.plain(text)) }) fail("$name: \"$text\" isn't on screen")
    }

    /** Like [assertOneLine] for a line drawn glued or broken at its dots: found by its plain words ([laidText]). */
    fun assertLaidOneLine(compose: ComposeContentTestRule, name: String, text: String) {
        val nodes = compose.onAllNodes(laidText(text), useUnmergedTree = true).fetchSemanticsNodes()
        if (nodes.isEmpty()) fail("$name: \"$text\" isn't on screen")
        nodes.forEach { n ->
            val results = mutableListOf<TextLayoutResult>()
            n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
            val lines = results.firstOrNull()?.lineCount ?: return@forEach
            if (lines != 1) fail("$name: \"$text\" takes $lines lines")
        }
    }

    /** Fails when a line reading exactly [text] (as plain words) is drawn: [why] says what it would repeat. */
    fun assertNotDrawn(compose: ComposeContentTestRule, name: String, text: String, why: String) {
        val plain = DateGlue.plain(text)
        if (texts(compose).any { DotBreak.plain(it) == plain || DateGlue.plain(it) == plain }) fail("$name: \"$text\" drawn, $why")
    }

    /**
     * Found and fixing, week 10, A10 (g22 4): a blank Life page says it once, in its one raised card ([line]) with its
     * one button ([button]); no number tiles, no "+ Add" beside it, and none of [never] (the tiles' and cards' own
     * empty words) drawn anywhere.
     */
    fun assertBlankLifePage(compose: ComposeContentTestRule, name: String, line: String, button: String, never: Collection<String>) {
        assertShows(compose, name, button)
        val drawn = texts(compose).map { DateGlue.plain(it) }
        val start = DateGlue.plain(line).take(20)
        val said = drawn.count { it.contains(start) }
        if (said != 1) fail("$name: \"$start…\" said $said times on a blank page")
        if (drawn.any { it == os.meka.core.domain.LifePageRules.ADD }) fail("$name: + Add beside the blank card's own button")
        never.forEach { w -> if (drawn.any { it == DateGlue.plain(w) }) fail("$name: \"$w\" on a blank page, beside its card") }
        if (compose.onAllNodes(hasTestTag(LIFE_TILE_TAG), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) fail("$name: number tiles on a blank page")
        if (compose.onAllNodes(hasTestTag(os.meka.android.ask.LIFE_EMPTY_TAG), useUnmergedTree = true).fetchSemanticsNodes().size != 1) fail("$name: not one blank card")
    }

    /** Found and fixing week 8, A13: each of [words] (plain) sits inside a card tagged [card], never loose on the page. */
    fun assertInCard(compose: ComposeContentTestRule, name: String, card: String, words: Collection<String>) {
        words.forEach { w ->
            if (compose.onAllNodes(laidText(w) and hasAnyAncestor(hasTestTag(card)), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
                fail("$name: \"$w\" isn't inside its card ($card)")
        }
    }

    /** A node whose text, read back as one plain line (a dot-laid line's breaks as its dots), is [text]'s plain words. */
    fun laidText(text: String): SemanticsMatcher =
        SemanticsMatcher("laid text \"$text\"") { n ->
            n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { DotBreak.plain(it.text) == DotBreak.plain(text) }
        }

    /** A node whose text, read as plain words (no-break spaces as spaces), is [text] (or holds it, with [substring]). */
    fun plainText(text: String, substring: Boolean = false): SemanticsMatcher =
        SemanticsMatcher("plain text \"$text\"") { n ->
            n.config.getOrNull(SemanticsProperties.Text).orEmpty().any {
                val t = DateGlue.plain(it.text)
                if (substring) t.contains(DateGlue.plain(text)) else t == DateGlue.plain(text)
            }
        }

    /**
     * Fails unless the text containing [text] is laid out on one line (Today's re-shot, 2026-10-22: "Good afternoon"
     * wrapped to two lines beside the cover screen's watch face).
     */
    fun assertOneLine(compose: ComposeContentTestRule, name: String, text: String) {
        val nodes = compose.onAllNodes(hasText(text, substring = true), useUnmergedTree = true).fetchSemanticsNodes()
        if (nodes.isEmpty()) fail("$name: \"$text\" isn't on screen")
        nodes.forEach { n ->
            val results = mutableListOf<TextLayoutResult>()
            n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
            val lines = results.firstOrNull()?.lineCount ?: return@forEach
            if (lines != 1) fail("$name: \"$text\" takes $lines lines")
        }
    }

    /**
     * The quality gate's "a box hugs its words" (Needs you's re-shot, 2026-10-22: on the cover screen the top card kept
     * a tall empty band under its hint line): fails when the node tagged [tag] reaches more than [maxGapDp] below the
     * bottom of [lastText] inside it (its padding and a little more). [tap]: [lastText] is a pill, measured by its whole
     * tap rather than by the word drawn inside it.
     */
    fun assertHugs(compose: ComposeContentTestRule, name: String, tag: String, lastText: String, maxGapDp: Float, tap: Boolean = false) {
        val box = compose.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot
            ?: fail("$name: nothing tagged $tag")
        val words = if (tap) compose.onAllNodes(hasText(lastText, substring = true) and hasClickAction())
            else compose.onAllNodes(hasText(lastText, substring = true), useUnmergedTree = true)
        val bottom = words.fetchSemanticsNodes()
            .map { it.boundsInRoot }
            .filter { it.top >= box.top - 1f && it.bottom <= box.bottom + 1f }
            .maxOfOrNull { it.bottom } ?: fail("$name: \"$lastText\" isn't inside $tag")
        val gapDp = (box.bottom - bottom) / compose.density.density
        if (gapDp > maxGapDp) fail("$name: $tag has ${gapDp.toInt()} dp of empty space under \"$lastText\" (at most ${maxGapDp.toInt()} dp)")
    }

    /**
     * The quality gate's "no word broken in two" (Ask's shots, 2026-10-22: a tile's name may wrap to two lines, which
     * must never split one word such as "Appointments" across them): fails when a one-word text takes more than a line.
     */
    fun assertNoBrokenWords(compose: ComposeContentTestRule, name: String) {
        val broken = mutableListOf<String>()
        fun walk(n: SemanticsNode) {
            val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
            val action = n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
            if (text != null && action != null && text.isNotBlank() && text.trim().none { it.isWhitespace() }) {
                val results = mutableListOf<TextLayoutResult>()
                action(results)
                if ((results.firstOrNull()?.lineCount ?: 1) > 1) broken += text
            }
            n.children.forEach { walk(it) }
        }
        walk(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        if (broken.isNotEmpty()) fail("$name breaks a word across lines:\n" + broken.joinToString("\n") { "- \"$it\"" })
    }

    /**
     * Walk-through 2026-11-22 A12 ("5 lesso / ns left"): fails, naming each line, when any text on screen breaks a line
     * between two letters or digits, i.e. inside a word, in a text with spaces too ([assertNoBrokenWords] covers one-word
     * texts only). A held run (no-break spaces) too long for its room is what does this.
     */
    fun assertNoMidWordBreaks(compose: ComposeContentTestRule, name: String) {
        val broken = mutableListOf<String>()
        fun walk(n: SemanticsNode) {
            val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
            val action = n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
            if (text != null && action != null && text.isNotBlank()) {
                val results = mutableListOf<TextLayoutResult>()
                action(results)
                val layout = results.firstOrNull()
                if (layout != null && layout.layoutInput.text.text == text) {
                    for (line in 0 until layout.lineCount - 1) {
                        val e = layout.getLineEnd(line)
                        if (e in 1 until text.length && text[e - 1].isLetterOrDigit() && text[e].isLetterOrDigit()) {
                            broken += text.substring(0, e) + " / " + text.substring(e)
                        }
                    }
                }
            }
            n.children.forEach { walk(it) }
        }
        walk(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        if (broken.isNotEmpty()) fail("$name breaks a word mid-way:\n" + broken.joinToString("\n") { "- \"$it\"" })
    }

    /**
     * Walk-through 2026-11-22 A12 (Money's donut): "£91 over September by the 21st" was wider than the ring's hole, so its
     * "£" and "t" sat on the ring. Fails unless every drawn line inside the ring tagged [tag] has all four corners inside
     * the hole ([MoneySpending.ringHole] of [MoneySpending.RING_DP]). Does nothing when the shot has no ring.
     */
    fun assertInsideRing(compose: ComposeContentTestRule, name: String, tag: String = "money-ring"): Int {
        val rings = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes()
        val out = mutableListOf<String>()
        var lines = 0
        for (ring in rings) {
            val cx = ring.positionInRoot.x + ring.size.width / 2f
            val cy = ring.positionInRoot.y + ring.size.height / 2f
            val hole = ring.size.width / 2f * (os.meka.core.domain.MoneySpending.ringHole / (os.meka.core.domain.MoneySpending.RING_DP / 2)).toFloat()
            fun walk(n: SemanticsNode) {
                val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
                val action = n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
                if (text != null && action != null && text.isNotBlank()) {
                    val results = mutableListOf<TextLayoutResult>()
                    action(results)
                    val layout = results.firstOrNull()
                    if (layout != null) for (i in 0 until layout.lineCount) {
                        if (layout.getLineEnd(i, visibleEnd = true) <= layout.getLineStart(i)) continue
                        lines++
                        val x0 = n.positionInRoot.x + layout.getLineLeft(i)
                        val x1 = n.positionInRoot.x + layout.getLineRight(i)
                        val y0 = n.positionInRoot.y + layout.getLineTop(i)
                        val y1 = n.positionInRoot.y + layout.getLineBottom(i)
                        val far = listOf(x0 to y0, x1 to y0, x0 to y1, x1 to y1).maxOf { (x, y) -> kotlin.math.hypot(x - cx, y - cy) }
                        if (far > hole) out += "\"${text.substring(layout.getLineStart(i), layout.getLineEnd(i, visibleEnd = true))}\" reaches ${"%.0f".format(far - hole)}px onto the ring"
                    }
                }
                n.children.forEach { walk(it) }
            }
            ring.children.forEach { walk(it) }
        }
        if (out.isNotEmpty()) fail("$name: the ring's middle is wider than its hole:\n" + out.joinToString("\n") { "- $it" })
        return lines
    }

    /**
     * The quality gate's "an icon on its name's first line" (Ask's re-shot, 2026-10-22: the Goals tile's icon sat centred
     * beside its two-line name "Goals and / habits"): fails unless the icon tagged [tag] just left of [text] has its
     * middle within the text's first line.
     */
    fun assertIconOnFirstLine(compose: ComposeContentTestRule, name: String, tag: String, text: String) {
        val node = compose.onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
            ?: fail("$name: \"$text\" isn't on screen")
        val t = node.boundsInRoot
        val results = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        val firstLineBottom = t.top + (results.firstOrNull()?.getLineBottom(0) ?: t.height)
        val icon = compose.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
            .filter { it.right <= t.left + 1f && it.bottom >= t.top && it.top <= t.bottom }
            .maxByOrNull { it.right } ?: fail("$name: no $tag beside \"$text\"")
        val middle = (icon.top + icon.bottom) / 2
        if (middle < t.top - 1f || middle > firstLineBottom + 1f) {
            fail("$name: the icon beside \"$text\" sits at $middle px, outside its first line (${t.top}–$firstLineBottom px)")
        }
    }

    /**
     * The quality gate's "a date stays whole" (Appointments' shots, 2026-10-22: on the cover screen a row read "last
     * went 1 / Mar 2025"): fails, naming each one, when a line break falls inside a date phrase ([DateGlue.ranges]).
     */
    fun assertDatesWhole(compose: ComposeContentTestRule, name: String) =
        assertPhrasesWhole(compose, name, "a date") { DateGlue.ranges(it) }

    /**
     * A phone number, a count with its unit and "4 of 5" stay whole (the re-shot of slice 23: "07700 / 900123",
     * "5 work / days"), with dates ([PhraseGlue.ranges]).
     */
    fun assertNumbersWhole(compose: ComposeContentTestRule, name: String) =
        assertPhrasesWhole(compose, name, "a number") { PhraseGlue.ranges(it) }

    /**
     * A duration and the word it measures stay whole (Shut down's shots, slice 47: the wake line read "1 h 20 /
     * commute"), [DurationGlue.ranges]. Only for screens that draw their lines through [DurationGlue].
     */
    fun assertDurationsWhole(compose: ComposeContentTestRule, name: String) =
        assertPhrasesWhole(compose, name, "a duration") { DurationGlue.ranges(it) }

    /** Trips' clocks phrase ("1 h ahead of UK time"), on one line wherever it wraps (quality gate slice 20). */
    private val CLOCKS = Regex("\\d+ (?:h|min)(?: \\d+)? (?:ahead of|behind) UK time")

    fun assertClocksWhole(compose: ComposeContentTestRule, name: String) =
        assertPhrasesWhole(compose, name, "a time difference") { t -> CLOCKS.findAll(DateGlue.plain(t)).map { it.range }.toList() }

    /**
     * Walk-through 2026-11-22, A13: each of [texts] (matched whole) wraps only between its " · " parts, never inside one
     * no longer than [LoneWordGlue.PART_MAX] (Week ahead's "Alex and Sam off / Fri · 8 events" read as 8 events on Friday).
     */
    fun assertPartsWhole(compose: ComposeContentTestRule, name: String, texts: Collection<String>) {
        // A line laid at its dots (DotListText) is read back as one plain line; its breaks stand for its dots.
        val wanted = texts.map { DotBreak.plain(it) }.toSet()
        if (wanted.isEmpty()) return
        assertPhrasesWhole(compose, name, "a part of its line") { t -> if (DotBreak.plain(t) in wanted) LoneWordGlue.partRanges(t) else emptyList() }
    }

    /**
     * Week 10 A7 (g11 4): each of [texts] (matched whole) that [ClauseGlue] holds wraps only at a comma, never inside a
     * clause (the bedside cover's "…, home / about 16:50").
     */
    fun assertClausesWhole(compose: ComposeContentTestRule, name: String, texts: Collection<String>) {
        val wanted = texts.map { DateGlue.plain(it) }.toSet()
        if (wanted.isEmpty()) return
        assertPhrasesWhole(compose, name, "a clause of its line") { t -> if (DateGlue.plain(t) in wanted) os.meka.core.domain.ClauseGlue.ranges(t) else emptyList() }
    }

    /**
     * Week 10 A7 (g22 6): each of [texts] (matched whole), a line saying what a tap did, wraps only outside what it added
     * and whose it is (LoneWordGlue.saidKept: never "…Lend the / ladder" or "…by Andy / Weir").
     */
    fun assertSaidWhole(compose: ComposeContentTestRule, name: String, texts: Collection<String>) {
        val wanted = texts.map { DateGlue.plain(it) }.toSet()
        if (wanted.isEmpty()) return
        assertPhrasesWhole(compose, name, "what its line added") { t -> if (DateGlue.plain(t) in wanted) LoneWordGlue.saidRanges(t) else emptyList() }
    }

    /**
     * Week 10 A7 slice 12 (g03 8, g20 11): each of [phrases], wherever a text on screen holds it (read as plain words), is
     * drawn on one line: "Mark an email read" and "when I open it" never "…read when / I open it"; "Used Mon 19 Oct to
     * connect the Mac" never "…connect / the Mac". With [mustShow], fails when none of them is on screen.
     */
    fun assertWholeOnALine(compose: ComposeContentTestRule, name: String, phrases: Collection<String>, mustShow: Boolean = true) {
        var seen = false
        assertPhrasesWhole(compose, name, "a phrase that should stay on one line") { t ->
            val plain = DateGlue.plain(t)
            phrases.mapNotNull { p -> plain.indexOf(p).takeIf { it >= 0 }?.let { at -> seen = true; at until at + p.length } }
        }
        if (mustShow && !seen) fail("$name: none of ${phrases.joinToString { "\"$it\"" }} is on screen")
    }

    private fun assertPhrasesWhole(compose: ComposeContentTestRule, name: String, what: String, ranges: (String) -> List<IntRange>) {
        val split = mutableListOf<String>()
        fun walk(n: SemanticsNode) {
            val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
            val action = n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
            if (text != null && action != null) {
                val results = mutableListOf<TextLayoutResult>()
                action(results)
                // The phrases are looked for on one line too (type pass slice 4: at 16 sp a title that broke at its
                // clause now fits whole), so a phrase on screen counts as seen however many lines hold it.
                val found = ranges(text)
                results.firstOrNull()?.takeIf { it.lineCount > 1 }?.let { r ->
                    found.filter { r.getLineForOffset(it.first) != r.getLineForOffset(it.last) }
                        .forEach { split += "\"${text.substring(it.first, it.last + 1)}\" in \"$text\"" }
                }
            }
            n.children.forEach { walk(it) }
        }
        walk(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        if (split.isNotEmpty()) fail("$name splits $what across lines:\n" + split.joinToString("\n") { "- $it" })
    }

    /**
     * Fails when one of [texts] (matched whole) is drawn cut: wider than its room, or its last line ending before the
     * text does (walk-through 2026-11-08, A3: the review's "£2,125.91" drawn as "£2,125."). Ones not on screen are skipped.
     */
    fun assertNotCut(compose: ComposeContentTestRule, name: String, texts: Collection<String>) {
        val cut = mutableListOf<String>()
        fun walk(n: SemanticsNode) {
            val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
            val action = n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
            if (text != null && text in texts && action != null) {
                val results = mutableListOf<TextLayoutResult>()
                action(results)
                results.firstOrNull()?.let { r ->
                    if (r.didOverflowWidth || r.getLineEnd(r.lineCount - 1, visibleEnd = true) < text.trimEnd().length) cut += text
                }
            }
            n.children.forEach { walk(it) }
        }
        walk(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        if (cut.isNotEmpty()) fail("$name draws these cut:\n" + cut.joinToString("\n") { "- \"$it\"" })
    }

    /**
     * Walk-through 2026-11-15 A14: fails when any text inside a node tagged [tag] (every decide card, the mail card) is
     * drawn cut, as the cover's decide cards cut "expires i…", "Dentist · … · Las…" and "Put back fro…" with room below.
     */
    fun assertNothingCutUnder(compose: ComposeContentTestRule, name: String, tag: String) {
        val texts = mutableSetOf<String>()
        fun collect(n: SemanticsNode) {
            n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }?.let { texts += it }
            n.children.forEach { collect(it) }
        }
        fun walk(n: SemanticsNode) {
            if (n.config.getOrNull(SemanticsProperties.TestTag) == tag) collect(n) else n.children.forEach { walk(it) }
        }
        walk(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        if (texts.isEmpty()) fail("$name: nothing under $tag")
        // Only a last line drawn with an ellipsis: [assertNotCut]'s width and visible-end reads flagged every one-line title
        // and pill in these cards under Robolectric while they were drawn whole (slice 36's first CI run).
        val cut = mutableListOf<String>()
        fun check(n: SemanticsNode) {
            val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
            val action = n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
            if (text != null && text in texts && action != null) {
                val results = mutableListOf<TextLayoutResult>()
                action(results)
                results.firstOrNull()?.let { r ->
                    val last = r.lineCount - 1
                    if (r.isLineEllipsized(last)) cut += "$text (${r.lineCount} lines, ends at ${r.getLineEnd(last, visibleEnd = true)} of ${text.length})"
                }
            }
            n.children.forEach { check(it) }
        }
        check(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        if (cut.isNotEmpty()) fail("$name draws these cut:\n" + cut.joinToString("\n") { "- $it" })
    }

    /**
     * Walk-through 2026-11-15 A14: fails when one of [texts] (matched whole) is drawn with its last line ellipsized, as
     * Facts' boiler and the Emergency card's loft line were cut on the open Fold with most of the row empty. Returns how
     * many of [texts] were on screen, so a caller can insist one was checked.
     */
    fun assertNotEllipsized(compose: ComposeContentTestRule, name: String, texts: Collection<String>): Int {
        val cut = mutableListOf<String>()
        var seen = 0
        fun walk(n: SemanticsNode) {
            val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
            val action = n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
            if (text != null && text in texts && action != null) {
                val results = mutableListOf<TextLayoutResult>()
                action(results)
                results.firstOrNull()?.let { r ->
                    seen++
                    if (r.isLineEllipsized(r.lineCount - 1)) cut += text
                }
            }
            n.children.forEach { walk(it) }
        }
        walk(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        if (cut.isNotEmpty()) fail("$name cuts these with \u2026:\n" + cut.joinToString("\n") { "- \"$it\"" })
        return seen
    }

    /**
     * Fails when one of [texts] (matched whole) is drawn in less room than its natural one-line width. For a pill whose
     * text node is measured for its intrinsics as well as laid out (A6's "Other" chip on a Board card), the text layout
     * [assertNotCut] reads can be the intrinsic pass's, not the drawn one; the node's laid-out width is what's drawn.
     */
    fun assertDrawnWhole(compose: ComposeContentTestRule, name: String, texts: Collection<String>) {
        val cut = mutableListOf<String>()
        fun walk(n: SemanticsNode) {
            val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
            val action = n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
            if (text != null && text in texts && action != null) {
                val results = mutableListOf<TextLayoutResult>()
                action(results)
                results.firstOrNull()?.let { r ->
                    val natural = kotlin.math.ceil(r.multiParagraph.intrinsics.maxIntrinsicWidth).toInt()
                    if (n.size.width + 1 < natural) cut += "$text (${n.size.width} px for $natural)"
                }
            }
            n.children.forEach { walk(it) }
        }
        walk(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        if (cut.isNotEmpty()) fail("$name draws these in too little room:\n" + cut.joinToString("\n") { "- $it" })
    }

    /**
     * Walk-through 2026-11-15 A11: fails when one of [texts] (matched whole, e.g. a chip's word) is laid out but sliced
     * sideways by a parent's edge (a sliding chip row cutting "Mail" to "M", "Football España" to "Football E") or slid
     * wholly out of sight. Nodes scrolled out of view vertically are skipped.
     */
    fun assertNotSliced(compose: ComposeContentTestRule, name: String, texts: Collection<String>) {
        val sliced = mutableListOf<String>()
        fun walk(n: SemanticsNode) {
            val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
            if (text != null && text in texts && n.size.width > 0) {
                val seen = n.boundsInRoot
                val tall = seen.bottom - seen.top
                if (tall > 0f && seen.right - seen.left < n.size.width - 1f) {
                    sliced += "$text (${(seen.right - seen.left).toInt().coerceAtLeast(0)} of ${n.size.width} px shown)"
                }
            }
            n.children.forEach { walk(it) }
        }
        walk(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        if (sliced.isNotEmpty()) fail("$name cuts these at an edge:\n" + sliced.joinToString("\n") { "- $it" })
    }

    /** Fails when one of [texts] (matched whole, e.g. a field's hint) takes more than a line; ones not on screen are skipped. */
    fun assertEachOneLine(compose: ComposeContentTestRule, name: String, texts: Collection<String>) {
        val wrapped = texts.filter { t ->
            compose.onAllNodes(hasText(t), useUnmergedTree = true).fetchSemanticsNodes().any { n ->
                val results = mutableListOf<TextLayoutResult>()
                n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
                (results.firstOrNull()?.lineCount ?: 1) > 1
            }
        }
        if (wrapped.isNotEmpty()) fail("$name wraps what should be one line:\n" + wrapped.joinToString("\n") { "- \"$it\"" })
    }

    /**
     * Walk-through 2026-11-15, A15 (g4a 14): fails when the chips of one row group wrap and the last sits alone on its
     * row ("No estimate", "21 Dec · 8 wks", "Select several"). The chips are the nodes tagged with [tagPrefix], or the
     * nodes whose text is one of [labels]; returns how many were on screen.
     */
    fun assertNoChipAlone(
        compose: ComposeContentTestRule, name: String, tagPrefix: String? = null, labels: Collection<String> = emptyList(), underTag: String? = null,
    ): Int {
        val tops = mutableListOf<Pair<Int, Int>>() // top, left
        fun walk(n: SemanticsNode) {
            val tag = n.config.getOrNull(SemanticsProperties.TestTag)
            val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
            val hit = (tagPrefix != null && tag != null && tag.startsWith(tagPrefix)) || (text != null && DateGlue.plain(text) in labels)
            if (hit && n.size.width > 0) tops += n.boundsInRoot.top.toInt() to n.boundsInRoot.left.toInt()
            else n.children.forEach { walk(it) }
        }
        walk(if (underTag != null) compose.onNodeWithTag(underTag, useUnmergedTree = true).fetchSemanticsNode() else compose.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        val rows = tops.groupBy { it.first }.toSortedMap()
        if (rows.size > 1 && rows.values.last().size == 1) {
            fail("$name: the last chip sits alone on its row (rows ${rows.values.map { it.size }})")
        }
        return tops.size
    }

    /**
     * The quality gate's "no word left alone" (Settings' shots, slice 25: "…out loud on her / own"): fails, naming
     * each, when one of [texts] (plain words; drawn plain or kept) wraps and its last line holds a single word.
     */
    fun assertNoLoneWords(compose: ComposeContentTestRule, name: String, texts: Collection<String>) {
        val wanted = texts.map { DotBreak.plain(it) }.toSet()
        val alone = mutableListOf<String>()
        fun walk(n: SemanticsNode) {
            val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
            val action = n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
            if (text != null && action != null && DotBreak.plain(text) in wanted) {
                val results = mutableListOf<TextLayoutResult>()
                action(results)
                results.firstOrNull()?.takeIf { it.lineCount > 1 }?.let { r ->
                    val last = r.lineCount - 1
                    val words = text.substring(r.getLineStart(last), r.getLineEnd(last))
                    // Found and fixing week 7, A6: a title held whole but for its first word, on two lines, keeps two words
                    // on top ("Renew the car / insurance") rather than leave the first alone (LoneWordGlue.eased).
                    val freed = r.lineCount == 2 && LoneWordGlue.holdsAllButFirst(DateGlue.plain(text))
                    if (LoneWordGlue.alone(words) && !freed) alone += "\"${words.trim()}\" alone under \"${DateGlue.plain(text)}\""
                }
            }
            n.children.forEach { walk(it) }
        }
        walk(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        if (alone.isNotEmpty()) fail("$name leaves a word alone on a line:\n" + alone.joinToString("\n") { "- $it" })
    }

    /**
     * Found and fixing week 9, A5 (g07 8): fails, naming each, when one of [texts] drawn on three lines or more has a
     * middle line shorter than half the line above it ("Quarterly planning with / the design / and engineering leads").
     */
    fun assertNoShortMiddleLine(compose: ComposeContentTestRule, name: String, texts: Collection<String>) {
        val wanted = texts.map { DotBreak.plain(it) }.toSet()
        val short = mutableListOf<String>()
        fun walk(n: SemanticsNode) {
            val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
            val action = n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
            if (text != null && action != null && DotBreak.plain(text) in wanted) {
                val results = mutableListOf<TextLayoutResult>()
                action(results)
                results.firstOrNull()?.takeIf { it.lineCount >= 3 }?.let { r ->
                    val s = r.layoutInput.text.text
                    val ls = (0 until r.lineCount).map { s.substring(r.getLineStart(it), r.getLineEnd(it)).trim() }
                    for (i in 1 until ls.lastIndex) if (ls[i].length * 2 < ls[i - 1].length) {
                        short += "\"${DateGlue.plain(ls[i])}\" short under \"${DateGlue.plain(ls[i - 1])}\" in \"${DateGlue.plain(text)}\""
                    }
                }
            }
            n.children.forEach { walk(it) }
        }
        walk(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        if (short.isNotEmpty()) fail("$name leaves a short middle line:\n" + short.joinToString("\n") { "- $it" })
    }

    /**
     * Walk-through 2026-12-01, A20 (g3a 7, g4a 13): fails, naming each, when one of [texts] takes more lines than its
     * plain words would at the same width and style, so a small word held to the next one broke it early ("Quarterly
     * planning with / the design / and engineering leads").
     */
    fun assertNoEarlyBreaks(compose: ComposeContentTestRule, name: String, texts: Collection<String>) {
        val wanted = texts.map { DotBreak.plain(it) }.toSet()
        val early = mutableListOf<String>()
        fun walk(n: SemanticsNode) {
            val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
            val action = n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
            if (text != null && action != null && DotBreak.plain(text) in wanted) {
                val results = mutableListOf<TextLayoutResult>()
                action(results)
                results.firstOrNull()?.takeIf { it.lineCount > 1 }?.let { r ->
                    val input = r.layoutInput
                    val free = androidx.compose.ui.text.TextMeasurer(input.fontFamilyResolver, input.density, input.layoutDirection)
                        .measure(PhraseGlue.kept(DateGlue.plain(text)), input.style, constraints = input.constraints).lineCount
                    if (r.lineCount > free) early += "\"${DateGlue.plain(text)}\" takes ${r.lineCount} lines where its words take $free"
                }
            }
            n.children.forEach { walk(it) }
        }
        walk(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        if (early.isNotEmpty()) fail("$name breaks a line early:\n" + early.joinToString("\n") { "- $it" })
    }

    /**
     * Found and fixing week 7, A6 (g6 3): Shut down's "Renew" alone over "the car insurance". Fails, naming each, when one
     * of [texts] of three words or more takes two lines with a single word on its top line (core LoneWordGlue.eased).
     */
    fun assertNoLoneFirstWord(compose: ComposeContentTestRule, name: String, texts: Collection<String>) {
        val wanted = texts.map { DotBreak.plain(it) }.filter { it.split(' ').size >= 3 }.toSet()
        val alone = mutableListOf<String>()
        fun walk(n: SemanticsNode) {
            val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
            val action = n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
            if (text != null && action != null && DotBreak.plain(text) in wanted) {
                val results = mutableListOf<TextLayoutResult>()
                action(results)
                results.firstOrNull()?.takeIf { it.lineCount == 2 }?.let { r ->
                    val top = r.layoutInput.text.text.substring(0, r.getLineEnd(0)).trim()
                    if (top.none { it == ' ' || it == '\u00A0' }) alone += "\"${DateGlue.plain(text)}\" reads \"$top\" alone on its top line"
                }
            }
            n.children.forEach { walk(it) }
        }
        walk(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        if (alone.isNotEmpty()) fail("$name leaves a title's first word alone:\n" + alone.joinToString("\n") { "- $it" })
    }

    /**
     * The quality gate's "a dot stays with the words before it" (Health's re-shot, slice 30: a line starting
     * "· last push 16:55"): fails, naming each, when one of [texts] lays out a line that starts with "·".
     */
    fun assertNoDotStartingALine(compose: ComposeContentTestRule, name: String, texts: Collection<String>) {
        val wanted = texts.map { DotBreak.plain(it) }.toSet()
        val bad = mutableListOf<String>()
        fun walk(n: SemanticsNode) {
            val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
            val action = n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
            if (text != null && action != null && DotBreak.plain(text) in wanted) {
                val results = mutableListOf<TextLayoutResult>()
                action(results)
                results.firstOrNull()?.takeIf { it.lineCount > 1 }?.let { r ->
                    for (line in 0 until r.lineCount) {
                        val words = text.substring(r.getLineStart(line), r.getLineEnd(line))
                        if (LoneWordGlue.dotStartsLine(words)) bad += "\"${DateGlue.plain(words).trim()}\" in \"${DateGlue.plain(text)}\""
                    }
                }
            }
            n.children.forEach { walk(it) }
        }
        walk(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        if (bad.isNotEmpty()) fail("$name starts a line with a dot:\n" + bad.joinToString("\n") { "- $it" })
    }

    /**
     * Walk-through 2026-11-08, A14 ("4 days ·", "Oct", "from AI" alone on the cover screen): on a page under Ask, no card's
     * empty line leaves a word alone or ends or starts a line on a "·", and no tile's label starts a line with a "·".
     */
    fun assertLifePageWraps(compose: ComposeContentTestRule, name: String, page: LifePageView) {
        val empties = page.cards.mapNotNull { it.empty }
        assertNoLoneWords(compose, name, empties)
        assertNoDotEndingALine(compose, name, empties)
        assertNoDotStartingALine(compose, name, empties + page.tiles.map { it.label })
        // Walk-through 2026-11-22, A22: each row's grey line is laid at its dots, so where it wraps no line ends or
        // starts on "·" (Leave's "Mon 21 Dec – Fri 1 Jan · / 7 work days").
        val rowLines = page.cards.flatMap { c -> c.rows.map { it.line } }.filter { it.isNotEmpty() }
        assertNoDotEndingALine(compose, name, rowLines)
        assertNoDotStartingALine(compose, name, rowLines)
        assertTilesOneHeight(compose, name)
        assertHeaderWhole(compose, name)
    }

    /**
     * Walk-through 2026-11-15 A11: a page's title never pushes its gold + Add off the closed Fold ("Emergency card"
     * left "+ A" over the ⓘ; "What Navilife knows" left no + Add at all). + Add sits inside the screen, its pill as
     * wide as its words plus their padding. (The words' own text layout can be the intrinsic pass's, which reads as cut
     * even when drawn whole, so the pill's laid-out width is what's checked.) Pages without the header pass.
     */
    fun assertHeaderWhole(compose: ComposeContentTestRule, name: String) {
        val add = compose.onAllNodes(androidx.compose.ui.test.hasText(LifePageRules.ADD), useUnmergedTree = true).fetchSemanticsNodes()
        if (add.isEmpty()) {
            // Walk-through 2026-12-06 A15: a blank page's empty card holds its one add, so + Add isn't drawn then.
            if (compose.onAllNodes(androidx.compose.ui.test.hasContentDescription(LifePageRules.INFO_LABEL)).fetchSemanticsNodes().isNotEmpty() &&
                !emptyCardShown(compose)) {
                fail("$name: the page's header has no ${LifePageRules.ADD}")
            }
            return
        }
        // Walk-through 2026-11-15 A20: the title's ⓘ is a whole 48 × 48 target (laid out at its circle's width).
        if (compose.onAllNodes(androidx.compose.ui.test.hasContentDescription(LifePageRules.INFO_LABEL)).fetchSemanticsNodes().isNotEmpty()) {
            assertTallTarget(compose, name, androidx.compose.ui.test.hasContentDescription(LifePageRules.INFO_LABEL), square = true)
        }
        val width = compose.onRoot(useUnmergedTree = true).fetchSemanticsNode().size.width
        val padding = with(compose.density) { (MekaSpace.m * 2).toPx() }
        add.forEach { n ->
            if (n.positionInRoot.x < 0f || n.positionInRoot.x + n.size.width > width + 1) fail("$name: ${LifePageRules.ADD} runs off the screen")
            val results = mutableListOf<TextLayoutResult>()
            n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
            val natural = results.firstOrNull()?.multiParagraph?.intrinsics?.maxIntrinsicWidth ?: return@forEach
            if (n.size.width + 1 < natural + padding) fail("$name: ${LifePageRules.ADD} drawn in ${n.size.width} px for ${(natural + padding).toInt()}")
        }
    }

    /**
     * Walk-through 2026-11-08 A19: a page's number tiles share one height, so a one-line label's tile ("7 days / to
     * Seville") is never shorter than its two-line neighbours. Pages without the tiles pass.
     */
    fun assertTilesOneHeight(compose: ComposeContentTestRule, name: String) {
        val heights = compose.onAllNodesWithTag(LIFE_TILE_TAG, useUnmergedTree = true)
            .fetchSemanticsNodes().map { it.boundsInRoot.height }
        if (heights.size < 2) return
        if (heights.max() - heights.min() > 1f) fail("$name: the number tiles aren't one height: ${heights.map { it.toInt() }} px")
    }

    /**
     * Walk-through 2026-11-08 A27: a time stepper's + (tagged "[prefix]-step-more-…-glyph") ends on the column's edge,
     * where the On / Off pills and the full-width button ([edgeText], e.g. "Send a test") end; it ended ~16 dp short,
     * centred in its 48 dp target. Unclipped positions, so rows below the fold count. Fails if no stepper is drawn.
     */
    fun assertSteppersEndOnTheEdge(compose: ComposeContentTestRule, name: String, prefix: String, edgeText: String) {
        fun right(n: SemanticsNode) = n.positionInRoot.x + n.size.width
        val glyphs = compose.onAllNodes(SemanticsMatcher("$prefix stepper +") { n ->
            n.config.getOrNull(SemanticsProperties.TestTag)?.let { it.startsWith("$prefix-step-more-") && it.endsWith("-glyph") } == true
        }, useUnmergedTree = true).fetchSemanticsNodes()
        if (glyphs.isEmpty()) fail("$name: no time stepper drawn")
        val edgeNode = compose.onAllNodes(androidx.compose.ui.test.hasText(edgeText)).fetchSemanticsNodes().firstOrNull()
            ?: fail("$name: \"$edgeText\" isn't drawn to measure the edge by")
        val edge = right(edgeNode)
        val pills = compose.onAllNodesWithTag("switch-pill", useUnmergedTree = true).fetchSemanticsNodes()
        val slack = 2f * compose.density.density
        (glyphs + pills.filter { kotlin.math.abs(edge - right(it)) <= 24f * compose.density.density }).forEach { g ->
            val short = (edge - right(g)) / compose.density.density
            if (kotlin.math.abs(edge - right(g)) > slack) fail("$name: a stepper's + or a switch ends ${short.toInt()} dp short of the column's edge")
        }
    }

    /**
     * Quality gate slice 36: none of [texts], where drawn on more than one line, has a line ending on a "·" (a line laid by
     * [DotBreak], walk-through 2026-11-22 A22, matches its text by [DotBreak.plain]).
     */
    /** Every line but the last of each wrapped text on screen that [pick] chooses, plain (for a screen test of line ends). */
    fun wrappedLineEnds(compose: ComposeContentTestRule, pick: (String) -> Boolean): List<String> {
        val out = mutableListOf<String>()
        fun walk(n: SemanticsNode) {
            val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
            val action = n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
            if (text != null && action != null && pick(DateGlue.plain(text))) {
                val results = mutableListOf<TextLayoutResult>()
                action(results)
                results.firstOrNull()?.takeIf { it.lineCount > 1 }?.let { r ->
                    for (line in 0 until r.lineCount - 1) out += DateGlue.plain(text.substring(r.getLineStart(line), r.getLineEnd(line))).trim()
                }
            }
            n.children.forEach { walk(it) }
        }
        walk(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        return out
    }

    fun assertNoDotEndingALine(compose: ComposeContentTestRule, name: String, texts: Collection<String>) {
        val wanted = texts.map { DotBreak.plain(it) }.toSet()
        if (wanted.isEmpty()) return
        val bad = mutableListOf<String>()
        fun walk(n: SemanticsNode) {
            val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
            val action = n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
            if (text != null && action != null && DotBreak.plain(text) in wanted) {
                val results = mutableListOf<TextLayoutResult>()
                action(results)
                results.firstOrNull()?.takeIf { it.lineCount > 1 }?.let { r ->
                    for (line in 0 until r.lineCount - 1) {
                        val words = DateGlue.plain(text.substring(r.getLineStart(line), r.getLineEnd(line))).trim()
                        if (words.endsWith("·")) bad += "\"$words\" in \"${DateGlue.plain(text)}\""
                    }
                }
            }
            n.children.forEach { walk(it) }
        }
        walk(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        if (bad.isNotEmpty()) fail("$name ends a line with a dot:\n" + bad.joinToString("\n") { "- $it" })
    }

    /**
     * The quality gate's "no first letter shaved by a rounded corner" (walk-through 2026-11-02 A1: Trip lists' "2 days to
     * go" lost its "2" to the head's `clip(RoundedCornerShape(..))`, whose text sat flush in its bottom-left corner; the
     * voice notes' "ιoday" and Money's year row before it): fails when the text containing [text] reaches into a rounded
     * corner of a clip on any of its ancestors, i.e. part of its box lies outside that corner's arc.
     */
    /**
     * Walk-through 2026-11-02, A14: the text [text] sits inside the node tagged [tag] with at least [minDp] either side
     * ("Before we leave" against its tab pill's edge).
     */
    fun assertInset(compose: ComposeContentTestRule, name: String, text: String, tag: String, minDp: Float) {
        val box = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val label = compose.onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes()
            .map { it.boundsInRoot }.firstOrNull { box.contains(it.center) } ?: fail("$name: \"$text\" isn't inside $tag")
        val d = compose.density.density
        val left = (label.left - box.left) / d
        val right = (box.right - label.right) / d
        if (left < minDp || right < minDp) fail("$name: \"$text\" sits ${"%.1f".format(minOf(left, right))} dp from its edge in $tag (want $minDp)")
    }

    fun assertNotCornerClipped(compose: ComposeContentTestRule, name: String, text: String) {
        val nodes = compose.onAllNodes(hasText(text, substring = true), useUnmergedTree = true).fetchSemanticsNodes()
        if (nodes.isEmpty()) fail("$name: \"$text\" isn't on screen")
        nodes.forEach { n ->
            val box = n.boundsInRoot
            var info: androidx.compose.ui.layout.LayoutInfo? = n.layoutInfo
            while (info != null) {
                for (m in info.getModifierInfo()) {
                    val shape = roundedClip(m.modifier) ?: continue
                    if (!m.coordinates.isAttached) continue
                    val clip = m.coordinates.boundsInRoot()
                    val size = androidx.compose.ui.geometry.Size(clip.width, clip.height)
                    val d = compose.density
                    val tl = shape.topStart.toPx(size, d); val tr = shape.topEnd.toPx(size, d)
                    val bl = shape.bottomStart.toPx(size, d); val br = shape.bottomEnd.toPx(size, d)
                    fun outside(cx: Float, cy: Float, r: Float, x: Float, y: Float): Boolean {
                        val dx = x - cx; val dy = y - cy
                        return dx * dx + dy * dy > (r + 0.5f) * (r + 0.5f)
                    }
                    val cut = listOf(
                        box.left < clip.left + tl && box.top < clip.top + tl && outside(clip.left + tl, clip.top + tl, tl, maxOf(box.left, clip.left), maxOf(box.top, clip.top)),
                        box.right > clip.right - tr && box.top < clip.top + tr && outside(clip.right - tr, clip.top + tr, tr, minOf(box.right, clip.right), maxOf(box.top, clip.top)),
                        box.left < clip.left + bl && box.bottom > clip.bottom - bl && outside(clip.left + bl, clip.bottom - bl, bl, maxOf(box.left, clip.left), minOf(box.bottom, clip.bottom)),
                        box.right > clip.right - br && box.bottom > clip.bottom - br && outside(clip.right - br, clip.bottom - br, br, minOf(box.right, clip.right), minOf(box.bottom, clip.bottom)),
                    )
                    if (cut.any { it }) fail("$name: \"$text\" sits in a rounded clip's corner, so its edge is shaved")
                }
                info = info.parentInfo
            }
        }
    }

    /** The rounded shape of a `clip(RoundedCornerShape(..))` (a graphics layer with clip on), else null. */
    private fun roundedClip(modifier: androidx.compose.ui.Modifier): androidx.compose.foundation.shape.CornerBasedShape? {
        if (!modifier.javaClass.name.contains("GraphicsLayer")) return null
        fun field(n: String): Any? = runCatching {
            modifier.javaClass.getDeclaredField(n).also { it.isAccessible = true }.get(modifier)
        }.getOrNull()
        if (field("clip") != true) return null
        return field("shape") as? androidx.compose.foundation.shape.CornerBasedShape
    }

    /**
     * Walk-through 2026-11-15 A20: the first node matching [m] (merged tree) takes the tap on at least 48 dp of height
     * (48 × 48 when [square]), not only its drawn pill: `minTouch()` goes after `clickable`, never before it.
     */
    fun assertTallTarget(compose: ComposeContentTestRule, name: String, m: androidx.compose.ui.test.SemanticsMatcher, square: Boolean = false) {
        val d = compose.density.density
        val n = compose.onAllNodes(m).fetchSemanticsNodes().firstOrNull() ?: fail("$name: no ${m.description} on screen")
        if (n.size.height / d < 47.5f || (square && n.size.width / d < 47.5f))
            fail("$name: ${m.description} takes taps on ${(n.size.width / d).toInt()} × ${(n.size.height / d).toInt()} dp, under 48")
    }

    /** Walk-through A32: the glyph button tagged [tag] (Money's ⓘ) is a whole 48 × 48 target, not as wide as its glyph. */
    fun assertSquareTarget(compose: ComposeContentTestRule, name: String, tag: String) {
        val d = compose.density.density
        val n = compose.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
            ?: fail("$name: no $tag on screen")
        if (n.size.width / d < 47.5f || n.size.height / d < 47.5f)
            fail("$name: $tag is ${(n.size.width / d).toInt()} × ${(n.size.height / d).toInt()} dp, not 48 × 48")
    }

    /**
     * Walk-through 2026-11-02 A9: every button, switch and checkbox on screen is at least 48 dp tall, a glyph's button
     * ("⋯") 48 × 48 (not as wide as its glyph), and every drawn On/Off pill and setting chip is at least 30 dp tall.
     * Only what is laid out inside the screen counts (a row scrolled half off isn't measured). [alsoRoles] adds roles
     * the page's chips use (walk-through 2026-12-01 A21: Money's tabs and range chips are Tab and RadioButton).
     * [everyTap] measures every clickable on screen, a text link given no role included (A21: Mail's "Keep", "Close").
     */
    fun assertWholeTargets(compose: ComposeContentTestRule, name: String, narrowOk: Set<String> = emptySet(),
        alsoRoles: Set<androidx.compose.ui.semantics.Role> = emptySet(), everyTap: Boolean = false) {
        val d = compose.density.density
        val roles = setOf(androidx.compose.ui.semantics.Role.Button, androidx.compose.ui.semantics.Role.Switch,
            androidx.compose.ui.semantics.Role.Checkbox) + alsoRoles
        val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot
        // A node with no size isn't drawn (a row folding away, a lazy item not yet laid out), so it is no target.
        fun inside(n: SemanticsNode) = n.size.width > 0 && n.size.height > 0 &&
            n.boundsInRoot.let { it.top >= screen.top && it.bottom <= screen.bottom }
        val small = compose.onAllNodes(androidx.compose.ui.test.hasClickAction()).fetchSemanticsNodes()
            .filter { (everyTap || it.config.getOrNull(SemanticsProperties.Role) in roles) && inside(it) }
            .filter { n ->
                // A glyph's button ("⋯", "‹", "+") must be 48 wide too; a worded one is as wide as its words.
                val drawn = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }.orEmpty().trim()
                // [narrowOk]: spoken labels of glyph targets allowed under 48 wide (still 48 tall), e.g. Work's day circles.
                val spoken = n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString().orEmpty()
                n.size.height / d < 47.5f || (drawn.length <= 2 && spoken !in narrowOk && n.size.width / d < 47.5f)
            }
            .map { n ->
                val label = n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
                    ?: n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } ?: "?"
                "\"$label\" ${(n.size.width / d).toInt()} × ${(n.size.height / d).toInt()} dp"
            }
        if (small.isNotEmpty()) fail("$name: targets under 48 dp:\n" + small.joinToString("\n") { "- $it" })
        val flat = listOf("switch-pill", "setting-chip", "touch-pill").flatMap { tag ->
            compose.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes()
                .filter { inside(it) && it.size.height / d < 30f }
                .map { "$tag ${(it.size.height / d).toInt()} dp tall" }
        }
        if (flat.isNotEmpty()) fail("$name: pills drawn too small:\n" + flat.joinToString("\n") { "- $it" })
    }

    /**
     * Found and fixing, week 8, A15: each of [labels] on the page is a drawn pill (`touch-pill`) inside its tap, never a
     * bare word that is itself the button.
     */
    fun assertPills(compose: ComposeContentTestRule, name: String, labels: List<String>) {
        labels.forEach { l ->
            val pill = hasTestTag("touch-pill") and (hasText(l) or hasAnyDescendant(hasText(l)))
            if (compose.onAllNodes(pill, useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) fail("$name: \"$l\" isn't a pill")
            if (compose.onAllNodes(hasText(l) and hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
                fail("$name: \"$l\" is a bare word to tap")
            }
        }
    }

    /** The quiet actions every page draws as pills (week 8, A15): a hand's tap on one checks [assertPill] first. */
    fun isPillAction(what: String) = what.startsWith("Remove") || what == "Undo" || what == "×"

    /** A page's Remove or Undo found by [button] is a drawn pill inside its tap (week 8, A15), just before a hand taps it. */
    fun assertPill(compose: ComposeContentTestRule, name: String, what: String, button: SemanticsMatcher) {
        // By node id, so a button found by its word ("Undo", merged up from the pill's label) is found like one by its description.
        val ids = compose.onAllNodes(button and hasClickAction()).fetchSemanticsNodes().map { it.id }.toSet()
        fun inButton(n: SemanticsNode) = generateSequence(n.parent) { it.parent }.any { it.id in ids }
        val pills = compose.onAllNodes(hasTestTag("touch-pill"), useUnmergedTree = true).fetchSemanticsNodes()
        if (pills.none { inButton(it) }) fail("$name: \"$what\" is a bare word to tap, not a pill")
        // Slice 47's shots: a fact's third pill ran out of line and read "Remov".
        val label = SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult)
        compose.onAllNodes(label, useUnmergedTree = true).fetchSemanticsNodes().filter { inButton(it) }.forEach { n ->
            val laid = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            n.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult)?.action?.invoke(laid)
            // One line always: the word needs its whole width (hasVisualOverflow also says yes to words that fit here).
            if (laid.any { it.multiParagraph.intrinsics.maxIntrinsicWidth > n.size.width + 1f }) fail("$name: \"$what\" is cut short: its pill has no room")
        }
    }

    /**
     * Walk-through 2026-11-08 A13: no bare glyph stands in for a fold mark or a ⋯ button ("⌄", "˅", "^", "⋯" as a
     * line's whole text), and the drawn marks that replace them are whole: each `fold-chevron` at least
     * [os.meka.android.designsystem.FoldMarkSpec.CHEVRON_DP] and each `more-disc` at least
     * [os.meka.android.designsystem.FoldMarkSpec.MORE_DISC_DP]. Returns how many drawn marks were on screen.
     */
    fun assertDrawnMarks(compose: ComposeContentTestRule, name: String): Int {
        val d = compose.density.density
        val bare = setOf("⌄", "˅", "^", "⌃", "⋯")
        val glyphs = compose.onAllNodes(androidx.compose.ui.test.hasText("", substring = true), useUnmergedTree = true)
            .fetchSemanticsNodes()
            .mapNotNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }?.trim() }
            .filter { it in bare }
        if (glyphs.isNotEmpty()) fail("$name: bare glyphs on screen: ${glyphs.joinToString()}")
        val spec = os.meka.android.designsystem.FoldMarkSpec
        var count = 0
        val small = listOf("fold-chevron" to spec.CHEVRON_DP, "more-disc" to spec.MORE_DISC_DP).flatMap { (tag, min) ->
            compose.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes()
                .also { count += it.size }
                .filter { it.size.height / d < min - 0.5f || it.size.width / d < min - 0.5f }
                .map { "$tag ${(it.size.width / d).toInt()} × ${(it.size.height / d).toInt()} dp" }
        }
        if (small.isNotEmpty()) fail("$name: marks drawn too small:\n" + small.joinToString("\n") { "- $it" })
        return count
    }

    /**
     * Walk-through A15 (2026-11-02): each by-hand state's shot was taken as the screen opened, so it was byte for byte
     * another state's shot and nothing the hand did was ever looked at. Call this at the end of a by-hand walk: it lets
     * the screen settle, shoots it again over the opening shot, and fails if the picture didn't change or matches
     * another shot of the same area.
     */
    fun reshootAfterHand(compose: ComposeContentTestRule, area: String, name: String, settleMs: Long = 1_000) {
        val file = File(path(area, name))
        val opening = file.takeIf { it.exists() }?.readBytes()
        repeat((settleMs / 100).toInt().coerceAtLeast(1)) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
        compose.waitForIdle()
        compose.onNodeWithTag("screen").captureRoboImage(file.path)
        assertNotACopy(name, file, opening, "the opening shot")
        assertNoTestWords(compose, name)
    }

    /**
     * Walk-through 2026-11-22 A14 ("Test Who to call / by hand", "Added Test Key accounts to Key accounts"): words a
     * test typed for itself, never a line he would. Each pattern is one a test once left on screen; the app's own
     * "Test it: ring …" and "Test the smoke and CO alarms" start lower case after "Test", so they pass.
     */
    val TEST_WORDS: List<Regex> = listOf(
        Regex("""\bTest [A-Z]"""), Regex(""": by hand\b"""), Regex("""(?i)\blorem ipsum\b"""),
        Regex("""\bSender \d+\b"""), Regex("""\bTODO\b"""), Regex("""(?i)\bfoo(bar)?\b"""),
    )

    /** The words on screen that read as a test's own ([TEST_WORDS]), for a test to fail on. */
    fun testWordsOn(compose: ComposeContentTestRule): List<String> {
        val found = mutableListOf<String>()
        fun walk(n: SemanticsNode) {
            val texts = (n.config.getOrNull(SemanticsProperties.Text)?.map { it.text } ?: emptyList()) +
                listOfNotNull(n.config.getOrNull(SemanticsProperties.EditableText)?.text)
            texts.filter { t -> TEST_WORDS.any { it.containsMatchIn(t) } }.forEach { found += it }
            n.children.forEach { walk(it) }
        }
        walk(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        return found.distinct()
    }

    fun assertNoTestWords(compose: ComposeContentTestRule, name: String) {
        val found = testWordsOn(compose)
        if (found.isNotEmpty()) fail("$name shows a test's own words, not a line he'd type:\n" + found.joinToString("\n") { "- \"$it\"" })
    }

    /**
     * Walk-through 2026-11-08 A20: true when the node tagged [tag] already sits wholly on screen, so a shot taken after
     * "scrolling to it" would be byte for byte the shot before (the scroll has nothing to do). A test then takes no shot of
     * its own for that state: the earlier shot already shows it.
     */
    fun wholeOnScreen(compose: ComposeContentTestRule, tag: String): Boolean {
        val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot
        return compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes()
            .any { it.boundsInRoot.top >= screen.top && it.boundsInRoot.bottom <= screen.bottom }
    }

    /**
     * Walk-through 2026-11-08 A20 ("one = many above the fold"): true when any piece of [texts] is at least partly on
     * screen. A one-thing state whose only difference from the many-things state sits lower down (Mail's accounts below
     * its switches, Fasting's week below the ring) draws the same top as the many state when none of them is: its top
     * shot is then a copy, so the test keeps only its `-below` shot (when the page fits, there is no -below and the top stays).
     * Text is read as plain words (no-break spaces as spaces).
     */
    fun anyOnScreen(compose: ComposeContentTestRule, texts: List<String>): Boolean {
        val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot
        return texts.any { t ->
            compose.onAllNodes(plainText(t, substring = true) or hasContentDescription(t, substring = true), useUnmergedTree = true).fetchSemanticsNodes()
                .any { it.boundsInRoot.bottom > screen.top && it.boundsInRoot.top < screen.bottom && it.boundsInRoot.height > 0f }
        }
    }

    /**
     * Walk-through A15: a screen longer than the Fold's showed only its top, so a state whose difference sits lower
     * down (Mail's second and third accounts, AI's last rows) shot the same as another. Swipes [tag]'s node (default the
     * whole screen) up until the node showing [lastText] is wholly on screen, then shoots `<name>-below`; [settle] runs
     * the screen's own clock after each swipe. Fails if [lastText] never comes on screen, or the shot repeats another
     * of the area. Nothing is shot when it was on screen from the start (the opening shot already shows it).
     */
    fun shootBelow(compose: ComposeContentTestRule, area: String, name: String, lastText: String, settle: () -> Unit,
                   tag: String = "screen", maxSwipes: Int = 16): Boolean {
        val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot
        // Found and fixing week 10, A7: a line laid for its width (FilledText) holds its words differently from the kept
        // text, so its plain words count too.
        fun onScreen() = compose.onAllNodes(hasText(lastText, substring = true) or hasContentDescription(lastText, substring = true) or
            plainText(lastText, substring = true), useUnmergedTree = true).fetchSemanticsNodes().any {
                // boundsInRoot is clipped: a node just under the list's edge reads as a zero-height line on the edge
                // (the connected Settings' Play the opening, 2026-11-22), which isn't on screen.
                it.boundsInRoot.top >= screen.top && it.boundsInRoot.bottom <= screen.bottom && it.boundsInRoot.height > 0f
            }
        var swipes = 0
        while (!onScreen() && swipes < maxSwipes) {
            compose.onNodeWithTag(tag).performTouchInput { swipeUp(startY = bottom * 0.85f, endY = bottom * 0.25f, durationMillis = 400) }
            settle()
            swipes++
        }
        if (!onScreen()) fail("$name: \"$lastText\" never came on screen after $swipes swipes")
        if (swipes == 0) return false
        val file = File(path(area, "$name-below"))
        compose.onNodeWithTag("screen").captureRoboImage(file.path)
        assertNotACopy("$name-below", file, null, null)
        return true
    }

    /**
     * Walk-through 2026-11-22 A11 (Review's wins, balance-foot and reflect): shoots `<area>/<name>` after a scroll, but keeps
     * it only when it differs from [after]'s shot (an earlier shot of the same pane). When the scroll had nothing to do
     * (the part was already on screen), the picture is byte for byte [after]'s, which already shows that part, so the copy
     * is removed and false returned; the caller's checks on the screen still run.
     */
    fun shootUnlessSame(compose: ComposeContentTestRule, area: String, name: String, after: String): Boolean {
        val file = File(path(area, name))
        compose.onNodeWithTag("screen").captureRoboImage(file.path)
        val earlier = File(path(area, after))
        if (file.exists() && earlier.exists() && earlier.readBytes().contentEquals(file.readBytes())) {
            file.delete()
            return false
        }
        return true
    }

    /** Where the first node matching [matcher] starts on screen, or null when it isn't composed (a lazy row off screen). */
    fun topOf(compose: ComposeContentTestRule, matcher: SemanticsMatcher): Float? =
        compose.onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot?.top

    /**
     * Found and fixing week 5, A11's last pairs (Calendars' on-today, Money's accounts list): shoots `<area>/<name>` only
     * when a scroll moved [matcher]'s node ([before] is where it started, null when it wasn't composed yet). When the
     * part was already on screen the scroll does nothing and the picture is byte for byte the shot taken before it, so
     * no copy is kept (a stale one is removed) and false returned; the caller's checks on the screen still run. Unlike
     * [shootUnlessSame] it doesn't depend on another test's file being there first.
     */
    fun shootIfScrolled(compose: ComposeContentTestRule, area: String, name: String, matcher: SemanticsMatcher, before: Float?): Boolean {
        val file = File(path(area, name))
        val after = topOf(compose, matcher)
        if (before != null && after != null && kotlin.math.abs(after - before) < 1f) {
            file.delete()
            return false
        }
        compose.onNodeWithTag("screen").captureRoboImage(file.path)
        return true
    }

    /**
     * Found and fixing week 5, A12 (Edit category): a scroll area tagged [tag] between a fixed head and a fixed foot
     * draws nothing hard-cut at either edge. Once scrolled, its first pixel row is the sheet's own background right
     * across (whatever passed under the head faded out, never half a "Treats"), and while more is below, so is its last
     * row (never the top half of the cap field's hint over Cancel · Save). The background is read at the area's left
     * padding. Returns which edges were checked ("top", "foot"), so a caller can insist on the one its shot shows.
     */
    fun assertEdgesSoft(compose: ComposeContentTestRule, name: String, tag: String, tolerance: Int = 14): Set<String> {
        val node = compose.onNodeWithTag(tag).fetchSemanticsNode()
        val range = node.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) ?: fail("$name: $tag doesn't scroll")
        val value = range.value()
        val max = range.maxValue()
        val shot = compose.onNodeWithTag("screen").captureToImage().asAndroidBitmap()
        val b = node.boundsInRoot
        val left = b.left.toInt().coerceAtLeast(0)
        val right = b.right.toInt().coerceAtMost(shot.width)
        fun hard(y: Int): String? {
            if (y < 0 || y >= shot.height) return null
            val bg = shot.getPixel(left + 1, y)
            for (x in left until right) {
                val p = shot.getPixel(x, y)
                val d = maxOf(kotlin.math.abs(android.graphics.Color.red(p) - android.graphics.Color.red(bg)),
                    kotlin.math.abs(android.graphics.Color.green(p) - android.graphics.Color.green(bg)),
                    kotlin.math.abs(android.graphics.Color.blue(p) - android.graphics.Color.blue(bg)))
                if (d > tolerance) return "x $x differs from the background by $d"
            }
            return null
        }
        val checked = mutableSetOf<String>()
        if (value > 0.5f) {
            checked += "top"
            hard(b.top.toInt() + 1)?.let { fail("$name: $tag is cut hard under its head ($it)") }
        }
        if (value < max - 0.5f) {
            checked += "foot"
            hard(b.bottom.toInt() - 2)?.let { fail("$name: $tag is cut hard over its foot ($it)") }
        }
        return checked
    }

    /**
     * Found and fixing week 5, A12 (Today on the open Fold): once the list tagged [tag] has scrolled, nothing in its
     * first [bandDp] under the header reads at more than half strength, so a row that slid under the habit chips
     * dissolves instead of showing half a title ("Fix the gate latch") or Up next's cut buttons. Each pixel row in the
     * band is compared with the background read at the list's left padding. Returns false when the list hadn't scrolled
     * (nothing to check).
     * Found and fixing week 8, A7 (g5a 2): a section label pinned at the list's top ([pinnedTag], drawn whole on purpose,
     * core PinnedHead) is the column's head, not a sliced row; the band is read from under it.
     */
    fun assertTopDissolves(compose: ComposeContentTestRule, name: String, tag: String, bandDp: Float = 20f, maxDiff: Int = 128,
                           pinnedTag: String? = null): Boolean {
        val node = compose.onNodeWithTag(tag).fetchSemanticsNode()
        val range = node.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) ?: fail("$name: $tag doesn't scroll")
        if (range.value() <= 0.5f) return false
        val shot = compose.onNodeWithTag("screen").captureToImage().asAndroidBitmap()
        val density = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>().resources.displayMetrics.density
        val b = node.boundsInRoot
        val left = b.left.toInt().coerceAtLeast(0)
        val right = b.right.toInt().coerceAtMost(shot.width)
        val pinned = pinnedTag?.let { t -> compose.onAllNodesWithTag(t, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot }
        val from = pinned?.bottom?.coerceAtLeast(b.top) ?: b.top
        val top = from.toInt().coerceAtLeast(0)
        val end = (from + bandDp * density).toInt().coerceAtMost(shot.height)
        for (y in top until end) {
            val bg = shot.getPixel(left + 1, y)
            for (x in left until right) {
                val p = shot.getPixel(x, y)
                val d = maxOf(kotlin.math.abs(android.graphics.Color.red(p) - android.graphics.Color.red(bg)),
                    kotlin.math.abs(android.graphics.Color.green(p) - android.graphics.Color.green(bg)),
                    kotlin.math.abs(android.graphics.Color.blue(p) - android.graphics.Color.blue(bg)))
                if (d > maxDiff) {
                    fail("$name: $tag shows a sliced row ${(y - b.top) / density} dp under the header (x $x differs from the background by $d)")
                }
            }
        }
        return true
    }

    /**
     * Found and fixing week 5, A12 (the snackbar over half-visible text): while the undo bar shows, the 16 dp gap between
     * its fade and the raised bar, and the gaps either side of the bar, are the page's colour alone, so no fragment of a
     * card cut under the bar shows there. Each pixel is compared with the backdrop read at the gap's left end. Returns
     * false when no undo bar is up (nothing to check).
     */
    fun assertUndoBackdrop(compose: ComposeContentTestRule, name: String, maxDiff: Int = 24): Boolean {
        val nodes = compose.onAllNodesWithTag(os.meka.android.calendar.UNDO_BAR_TAG, useUnmergedTree = true).fetchSemanticsNodes()
        val node = nodes.firstOrNull() ?: return false
        val shot = compose.onNodeWithTag("screen").captureToImage().asAndroidBitmap()
        val density = androidx.test.core.app.ApplicationProvider.getApplicationContext<android.content.Context>().resources.displayMetrics.density
        val b = node.boundsInRoot
        val left = b.left.toInt().coerceAtLeast(0)
        val right = b.right.toInt().coerceAtMost(shot.width)
        val gapTop = (b.top + os.meka.core.domain.UndoBarRules.BACKDROP_FADE_DP * density).toInt().coerceAtLeast(0)
        val gapEnd = (gapTop + 14 * density).toInt().coerceAtMost(shot.height)
        val bg = shot.getPixel(left + 1, gapTop)
        fun differs(p: Int) = maxOf(kotlin.math.abs(android.graphics.Color.red(p) - android.graphics.Color.red(bg)),
            kotlin.math.abs(android.graphics.Color.green(p) - android.graphics.Color.green(bg)),
            kotlin.math.abs(android.graphics.Color.blue(p) - android.graphics.Color.blue(bg)))
        for (y in gapTop until gapEnd) for (x in left until right) {
            val d = differs(shot.getPixel(x, y))
            if (d > maxDiff) fail("$name: something shows in the gap above the undo bar, ${(y - b.top) / density} dp into its backdrop (x $x differs by $d)")
        }
        // The side gaps, the bar's own height (inside the 16 dp at each end, outside the raised bar's rounded corners).
        val sideEnd = (b.bottom - 16 * density).toInt().coerceAtMost(shot.height)
        val sides = listOf(left until (left + 14 * density).toInt(), (right - 14 * density).toInt() until right)
        for (y in gapEnd until sideEnd) for (xs in sides) for (x in xs) {
            val d = differs(shot.getPixel(x, y))
            if (d > maxDiff) fail("$name: something shows beside the undo bar (x $x, ${(y - b.top) / density} dp, differs by $d)")
        }
        return true
    }

    private fun assertNotACopy(name: String, file: File, opening: ByteArray?, openingName: String?) {
        if (!file.exists()) return
        val shot = file.readBytes()
        if (opening != null && opening.contentEquals(shot)) fail("$name: the shot is byte for byte $openingName; nothing the hand did shows")
        file.parentFile?.listFiles { f -> f.extension == "png" && f.name != file.name }
            ?.firstOrNull { runCatching { it.readBytes() }.getOrNull()?.contentEquals(shot) == true }
            ?.let { fail("$name: the shot is byte for byte ${it.name}, so this state goes unreviewed") }
    }
}
