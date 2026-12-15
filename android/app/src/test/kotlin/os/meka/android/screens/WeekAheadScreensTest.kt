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
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.hasScrollAction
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
import os.meka.android.ask.WeekAheadPane
import os.meka.android.ask.WEEK_AHEAD_CARD_TAG
import os.meka.android.ask.WEEK_AHEAD_LINE_TAG
import os.meka.android.ask.WEEK_AHEAD_LISTEN_TAG
import os.meka.android.ask.WEEK_AHEAD_MARK_TAG
import os.meka.android.ask.LitGoldKey
import os.meka.android.notify.NOTIFY_CHOICE_ROW_TAG
import os.meka.android.notify.NOTIFY_CHOICE_SHEET_TAG
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.core.domain.AboutField
import os.meka.core.domain.EntityTypes
import os.meka.core.domain.EventFields
import os.meka.core.domain.GoalHorizon
import os.meka.core.domain.DateGlue
import os.meka.core.domain.DotBreak
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.LocalClock
import os.meka.core.domain.WeekAheadChoiceRules
import os.meka.core.domain.WeekAheadRules
import os.meka.core.domain.WeekAheadKind
import os.meka.core.domain.MekaSchema
import os.meka.core.facade.MekaCore
import os.meka.core.sync.HlcClock
import os.meka.core.sync.InMemoryReplicaStore
import os.meka.core.sync.Replica
import os.meka.core.sync.ReplicaStore
import os.meka.core.sync.fv
import kotlin.random.Random
import kotlin.test.fail

/**
 * The quality gate, slice 45 (build plan: "the rest of Ask's places", Week ahead next): Ask → More → Week ahead on the
 * Fold's cover and inner screens with nothing on, one event and a full week (office days with a short Thursday, the
 * younger boy's INSET day while at the office, a swimming lesson and football from the Kids calendar, a long meeting
 * at a place, the garden bin, two goals with one picked, the partner named), Dark and Light. Saved under `week-ahead/`
 * and read for nonsense, cut lines, broken words, split dates, times and numbers, a word left alone and a line starting
 * with a dot. By hand: Sunday heads-up's row opens its sheet, Off turns it off and 19:00 back on (A17, week 5); a goal's row picks it for
 * the week ("1 picked · up to 3") and a second tap unpicks it. Events are written as the calendar mirror writes them.
 * Invented data only (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class WeekAheadScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val london = TimeZone.of("Europe/London")
    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London

    private fun at(day: Int, h: Int, m: Int = 0) = LocalDateTime(2026, 10, day, h, m).toInstant(london).toEpochMilliseconds()

    private companion object { const val SETTLE_MS = 3_000L }

    private enum class Fill { EMPTY, ONE, MANY }

    private fun seed(store: ReplicaStore, fill: Fill) {
        if (fill == Fill.EMPTY) return
        var n = 0
        val mirror = Replica("hh", "server", HlcClock("server", { now }), store, MekaSchema) { "seed${n++}" }
        fun event(id: String, title: String, start: Long, end: Long, calendar: String, place: String? = null, allDay: Boolean = false) =
            mirror.commitLocal(EntityTypes.EVENT, id, buildMap {
                put(EventFields.TITLE, title.fv()); put(EventFields.START_AT, start.fv()); put(EventFields.END_AT, end.fv())
                put(EventFields.PROVIDER, "google".fv()); put(EventFields.ACCOUNT, "jordan@example.com".fv())
                put(EventFields.CALENDAR, calendar.fv())
                if (allDay) put(EventFields.ALL_DAY, true.fv())
                place?.let { put(EventFields.LOCATION, it.fv()) }
            })
        fun utcMidnight(day: Int) = LocalDateTime(2026, 10, day, 0, 0).toInstant(TimeZone.UTC).toEpochMilliseconds()
        fun event(e: ShotLife.WeekEvent) =
            if (e.allDay) event(e.id, e.title, utcMidnight(e.day), utcMidnight(e.day + 1), e.calendar, e.place, allDay = true)
            else event(e.id, e.title, at(e.day, e.startMin / 60, e.startMin % 60), at(e.day, e.endMin / 60, e.endMin % 60), e.calendar, e.place)
        // The shots' one week (ShotLife; the walk-through 2026-11-15 A13: the planning meeting was on Thursday here, on
        // Wednesday everywhere else, and Thursday had no parents' evening). The swim first, the "one event" shots' only.
        event(ShotLife.SWIM)
        if (fill != Fill.MANY) return
        ShotLife.WEEK.drop(1).forEach(::event)
        // Walk-through 2026-12-06, A1 (g5 1): Wednesday as Today and the brief have it, the book fair all day and the
        // dinner with Grandma Rose too (the card had four of its six events and the week's count was short).
        listOf(ShotLife.BOOK_FAIR, ShotLife.DINNER).forEach(::event)
        event("ev3", "Dinner with Priya and Jo", at(23, 19, 30), at(23, 22, 0), "Personal")
        event("ev4", "Football training", at(24, 10, 0), at(24, 11, 0), "Kids", place = "Oakfield Rec")
        event("ev5", "Car boot sale", at(25, 8, 0), at(25, 11, 0), "Personal")
    }

    private fun setUp(theme: ThemeChoice, fill: Fill): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        val store = InMemoryReplicaStore()
        seed(store, fill)
        val core = MekaCore(
            householdId = "hh", deviceId = "android", store = store, transport = null,
            secureRandom = Random(45), timeZone = { london }, nowMs = { now },
        )
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            // Week 4's walk-through (A12): empty is an empty week, work mode off too, not the default office days.
            core.setWorkSchedule(listOf(1, 2, 3, 4, 5), 9 * 60, 17 * 60 + 30, fill != Fill.EMPTY)
            // Walk-through 2026-12-01, A17: his partner is named in every filled state, so the family sync says
            // "To sort out with Morgan" in one and many alike.
            if (fill != Fill.EMPTY) core.setAboutYou(AboutField.PARTNER_NAME, "Morgan")
            if (fill == Fill.MANY) {
                core.setWorkDayHours(4, 9 * 60, 15 * 60 + 30)
                // Walk-through 2026-11-22 A1 (g3b 1): Thursday as Tomorrow, the bedside and Shut down have it (ShotLife):
                // the gym and the school call (tasks, which the week ahead doesn't list) and the water bill due.
                ShotLife.addThursday(core, core.todayEpochDay() + 1)
                core.addAboutYouChild("Alex, U7, Oakfield School")
                core.addAboutYouChild("Sam, U10, Oakfield School")
                check(core.addSchool("INSET 23 Oct") != null)
                check(!core.addBin("Garden waste every other Friday from 23 Oct").refused)
                val run = core.addGoal("Run 5k", null, GoalHorizon.MONTH)
                core.addGoal("Learn Spanish", null, GoalHorizon.QUARTER)
                check(core.pickWeekGoal(run, true) != null)
            }
            core.tick()
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) { WeekAheadPane(core, onClose = {}) }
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

    /** Scrolls the pane to [matcher]; the clock runs while it does (a lazy list's scroll waits for a frame). */
    private fun scrollTo(matcher: SemanticsMatcher) {
        compose.mainClock.autoAdvance = true
        compose.onNode(hasScrollAction()).performScrollToNode(matcher)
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
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("week-ahead", name))
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertDatesWhole(compose, name)
        ScreenShots.assertClocksWhole(compose, name)
        ScreenShots.assertNumbersWhole(compose, name)
        // Found and fixing A10: "6 h of 8 h" never leaves an "h" alone on a line.
        ScreenShots.assertDurationsWhole(compose, name)
        // The title is at the top; a shot scrolled to the foot has left it behind.
        if (atTop) ScreenShots.assertShows(compose, name, "Week ahead")
        val v = core.weekAheadView.value
        val setting = core.weekAheadSettingView.value
        val lines = listOfNotNull(v.summary, v.mail, v.protectedLine, v.balance, v.goals.line.takeIf { it.isNotEmpty() }) +
            v.sync.map { WeekAheadRules.syncParts(it).what } + v.days.flatMap { d -> d.lines.flatMap { listOfNotNull(it.title, it.markLine) } + listOfNotNull(d.dayLine, d.weather, d.protectedLine).joinToString(" · ") } +
            v.goals.goals.flatMap { listOf(it.title, it.meta) }
        ScreenShots.assertNoLoneWords(compose, name, lines)
        ScreenShots.assertNoDotStartingALine(compose, name, lines)
        // Walk-through 2026-11-22, A13: the summary and the balance wrap only between their parts, no part ("Alex and Sam
        // off Fri", "family 2 h 45 of 8 h") ever split; 2026-12-01, A20 (g3b 12): laid at their dots, no line ends on one.
        val listed = listOfNotNull(v.summary, v.balance)
        ScreenShots.assertNoDotEndingALine(compose, name, lines)
        ScreenShots.assertPartsWhole(compose, name, listed)
        ScreenShots.assertReadable(compose, name, v.days.flatMap { d -> d.lines.flatMap { listOfNotNull(it.title, it.markLine) } }, mustShow = false)
        // The range under the title reads on one line ("This week · Wed 21 – Sun 25 Oct").
        ScreenShots.assertEachOneLine(compose, name, listOf("${v.title} · ${v.rangeLabel}"))
        assertInCards(name, v)
        assertGold(name)
        // Walk-through week 5, A17: no open chip row for the Sunday heads-up; its times live in the row's sheet.
        (listOf("On", "Off") + setting.choices.map(LocalClock::formatMinute)).forEach { label ->
            if (compose.onAllNodes(hasText(label) and hasClickAction() and !hasTestTag(NOTIFY_CHOICE_ROW_TAG)).fetchSemanticsNodes().isNotEmpty()) {
                fail("$name: a \"$label\" chip on the page; it belongs in the heads-up's sheet")
            }
        }
    }

    /** How many things drawn are marked gold ([gold] true) or checked and in ink (false). */
    private fun marked(gold: Boolean) =
        compose.onAllNodes(SemanticsMatcher.expectValue(LitGoldKey, gold), useUnmergedTree = true).fetchSemanticsNodes()

    /**
     * Found and fixing, week 8, A15: Listen is the page's one gold thing; Close, every event, Family sync's dots and the
     * goals' ticks are marked and in ink (an event that needs a look in amber).
     */
    private fun assertGold(name: String) {
        marked(true).forEach { n ->
            if (n.config.getOrNull(SemanticsProperties.TestTag) != WEEK_AHEAD_LISTEN_TAG) fail("$name: something beside Listen is gold")
        }
        if (marked(true).size > 1) fail("$name: ${marked(true).size} gold things, not one")
        if (marked(false).isEmpty()) fail("$name: nothing checked for gold")
    }

    /** Week 8, A15: the swimming lesson before he's home says so on a line of its own, under the lesson and its place. */
    private fun assertSwimSaysWhy(name: String, v: os.meka.core.domain.WeekAheadView) {
        val swim = v.days.first().lines.first { it.text.startsWith("Swimming lesson") }
        val why = swim.markLine ?: fail("$name: the swimming lesson doesn't say why it needs a look (${swim.text})")
        if (compose.onAllNodesWithTag(WEEK_AHEAD_MARK_TAG, useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) fail("$name: no reason under the swimming lesson")
        ScreenShots.assertShows(compose, name, swim.title)
        ScreenShots.assertShows(compose, name, why)
        if (marked(true).size != 1) fail("$name: ${marked(true).size} gold things at the top, not Listen alone")
    }

    /**
     * Walk-through 2026-11-22, A17 (g3b 10): Week ahead was bare text on the page. Every day's heading, each status line
     * (car, mail, calls, protected time, balance), Family sync and the goals shown is drawn inside a card, its words 16 dp
     * in from the card's edge. Lines not wholly on screen (scrolled away or half off the top) are skipped.
     */
    private fun assertInCards(name: String, v: os.meka.core.domain.WeekAheadView) {
        val cards = compose.onAllNodes(hasTestTag(WEEK_AHEAD_CARD_TAG), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
        if (cards.isEmpty()) fail("$name: nothing on Week ahead is drawn as a card")
        val px = compose.density.density
        val words = v.shownDays.map { it.label.uppercase() } +
            listOfNotNull(v.car, v.mail, v.calls, v.protectedLine).map(LoneWordGlue::measured) +
            listOfNotNull(v.balance) +
            (if (v.sync.isEmpty()) emptyList() else listOf("FAMILY SYNC") + v.sync.map { LoneWordGlue.measured(WeekAheadRules.syncParts(it).what) }) +
            (if (v.goals.goals.isEmpty()) emptyList() else listOf("GOALS FOR THE WEEK") + v.goals.goals.map { it.title })
        // Only words wholly on screen: a card scrolled half off the top is clipped there, its heading above it.
        val screen = compose.onNodeWithTag("screen").fetchSemanticsNode().boundsInRoot
        var seen = 0
        words.forEach { text ->
            // The balance is laid at its dots (A20): matched as it reads back, its breaks as its dots.
            val match = if (text == v.balance) ScreenShots.laidText(text) else hasText(text)
            val word = compose.onAllNodes(match, useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
                .firstOrNull { it.height > 0f && it.top >= screen.top && it.bottom <= screen.bottom } ?: return@forEach
            seen++
            val card = cards.firstOrNull { it.left <= word.left && it.right >= word.right && it.top <= word.top && it.bottom >= word.bottom }
                ?: fail("$name: \"$text\" sits bare on the page, not inside a card")
            val inset = (word.left - card.left) / px
            if (inset < 15f) fail("$name: \"$text\" starts ${inset.toInt()} dp from its card's edge, not 16")
        }
        if (seen == 0) fail("$name: none of Week ahead's days or lines were on screen to check")
    }

    /**
     * Walk-through 2026-11-22, A22 (g3b 12): the cover read "Quarterly planning with the design / and engineering / leads ·
     * Harbour House", breaking early with room left. Each event line is laid at its dot, so where it wraps the place
     * starts its own line ("… engineering leads / Harbour House") and no line ends or starts on the dot.
     */
    private fun assertPlanningLaidAtItsDot(name: String, v: os.meka.core.domain.WeekAheadView) {
        val line = v.days.flatMap { it.lines }.firstOrNull { it.text.startsWith("Quarterly planning") }
            ?: fail("$name: the quarterly planning isn't in the week")
        if (" · " !in line.text) fail("$name: the planning line has no place (\"${line.text}\")")
        fun textOf(n: androidx.compose.ui.semantics.SemanticsNode): String? =
            n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.joinToString("") { it.text }
                ?: n.children.firstNotNullOfOrNull { textOf(it) }
        val laid = compose.onAllNodesWithTag(WEEK_AHEAD_LINE_TAG, useUnmergedTree = true).fetchSemanticsNodes().mapNotNull { textOf(it) }
        if (laid.isEmpty()) fail("$name: the week's lines aren't laid at their dots")
        val planning = laid.firstOrNull { DotBreak.plain(it) == line.text } ?: return // scrolled out of the shot
        // Where it breaks at a dot, the place is a line of its own; where it doesn't, the place fitted beside the title.
        val parts = planning.split(DotBreak.BREAK).map { DateGlue.plain(it).trim() }
        if (parts.size > 1 && parts.last() != line.text.substringAfterLast(" · "))
            fail("$name: the planning line is laid as $parts, not at its dot")
        ScreenShots.assertNoDotEndingALine(compose, name, listOf(line.text))
        ScreenShots.assertNoDotStartingALine(compose, name, listOf(line.text))
    }

    private fun shoot(name: String, fill: Fill, theme: ThemeChoice = ThemeChoice.DARK) {
        val core = setUp(theme, fill)
        val v = core.weekAheadView.value
        if (v.days.map { it.label }.firstOrNull()?.startsWith("Wed") != true) fail("$name: the week starts ${v.days.firstOrNull()?.label}, not today (Wed)")
        check(core, name)
        // Walk-through 2026-12-01, A17 (g3b 7): the family sync asks, in the week's order, under one title.
        if (v.sync.any { !it.endsWith("?") }) fail("$name: a family sync line only repeats the diary (${v.sync})")
        val order = v.sync.map { line -> v.days.indexOfFirst { line.startsWith(it.label.substringBefore(" ·")) } }
        if (order != order.sorted()) fail("$name: the family sync is out of the week's order (${v.sync})")
        if (fill != Fill.EMPTY && WeekAheadRules.syncTitle() != "To sort out with Morgan") fail("$name: the sync says \"${WeekAheadRules.syncTitle()}\"")
        // Walk-through 2026-11-02 A9: the heads-up's On and its times are whole targets.
        ScreenShots.assertWholeTargets(compose, name)
        when (fill) {
            Fill.EMPTY -> {
                // Nothing on, not even work: the summary says it's a quiet week and no day has an office line.
                if (v.summary != WeekAheadRules.QUIET) fail("$name: nothing on, but \"${v.summary}\"")
                v.days.firstOrNull { it.dayLine?.startsWith("Office") == true }?.let { fail("$name: nothing on, but ${it.label} says ${it.dayLine}") }
                ScreenShots.assertShows(compose, name, v.summary)
                // Walk-through 2026-12-13 A12 (g5b 7): not five identical "Nothing in the diary" cards.
                val quiet = compose.onAllNodes(hasText(WeekAheadRules.NOTHING_ON), useUnmergedTree = true).fetchSemanticsNodes().size
                if (quiet != v.shownDays.size || quiet >= v.days.size) fail("$name: \"${WeekAheadRules.NOTHING_ON}\" said $quiet times over ${v.days.size} days")
                // The balance still says what the plan leaves short ("family 0 h of 8 h …"), laid at its dots.
                v.balance?.let { ScreenShots.assertShows(compose, name, it) }
                if (v.sync.isNotEmpty() || v.goals.goals.isNotEmpty()) fail("$name: nothing on, but a family sync or goals")
            }
            Fill.ONE -> {
                if (v.days.first().lines.none { "Swimming lesson" in it.text }) fail("$name: today's swimming lesson isn't on Wednesday")
                assertSwimSaysWhy(name, v)
            }
            Fill.MANY -> {
                if (v.days.size != 5) fail("$name: ${v.days.size} days from Wednesday to Sunday")
                if (v.sync.none { "office" in it }) fail("$name: the INSET day at the office isn't in the family sync (${v.sync})")
                if (v.goals.line != "1 picked · up to 3") fail("$name: the goals say \"${v.goals.line}\"")
                if (v.days.first { it.label.startsWith("Thu") }.dayLine != "Office 09:00–15:30") fail("$name: Thursday's day line ${v.days.first { it.label.startsWith("Thu") }.dayLine}")
                assertSwimSaysWhy(name, v)
                // A13: Thursday has the parents' evening at 18:00, as Tomorrow and the bedside have it.
                val thu = v.days.first { it.label.startsWith("Thu") }.lines
                if (thu.none { it.time == "18:00" && it.text.startsWith("Parents' evening") }) fail("$name: Thursday has no parents' evening at 18:00 ($thu)")
                // Walk-through 2026-12-01, A17: "Due · Water bill due · £32.50" said it twice; the line under the "Due"
                // mark reads "Water bill · £32.50", and the row's spoken line still says it's due.
                val bill = thu.firstOrNull { it.kind == WeekAheadKind.DUE && it.text.startsWith("Water bill") }
                    ?: fail("$name: Thursday has no water bill ($thu)")
                if (Regex("\\bdue\\b", RegexOption.IGNORE_CASE).containsMatchIn(bill.text)) fail("$name: the bill says \"due\" under its Due mark (\"${bill.text}\")")
                if (!bill.spoken.startsWith("Water bill due")) fail("$name: the bill's spoken line is \"${bill.spoken}\"")
                assertPlanningLaidAtItsDot(name, v)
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

    /** The bottom of the full week on the cover screen: the family sync, the goals and the heads-up, read the same way. */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverManyFoot() {
        val name = "cover-dark-many-foot"
        val core = setUp(ThemeChoice.DARK, Fill.MANY)
        // A17: the heads-up is one row saying its time, found by what TalkBack reads.
        val row = WeekAheadChoiceRules.row(core.weekAheadSettingView.value)
        scrollTo(hasContentDescription(row.spoken))
        check(core, name, atTop = false)
        ScreenShots.assertShows(compose, name, "Sunday heads-up")
        ScreenShots.assertShows(compose, name, "18:00")
    }

    // ---- By hand ----

    private fun sheetOpen() = compose.onAllNodesWithTag(NOTIFY_CHOICE_SHEET_TAG).fetchSemanticsNodes().isNotEmpty()

    /** Taps the node TalkBack reads as [desc] (in the sheet's window too). */
    private fun tapSaid(name: String, desc: String) {
        val n = compose.onAllNodes(hasContentDescription(desc) and hasClickAction())
        if (n.fetchSemanticsNodes().isEmpty()) fail("$name: no \"$desc\" to tap")
        n[0].performSemanticsAction(SemanticsActions.OnClick)
        turns()
    }

    /**
     * Walk-through week 5, A17: the Sunday heads-up's row opens its sheet; Off turns it off and closes the sheet (the row
     * says Off), then the row's sheet again and 19:00 turns it back on at 19:00.
     */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun headsUpOffAndOnByHand() {
        val name = "cover-dark-heads-up"
        val core = setUp(ThemeChoice.DARK, Fill.MANY)
        if (!core.weekAheadSettingView.value.on) fail("$name: the heads-up starts off")
        val onRow = WeekAheadChoiceRules.row(core.weekAheadSettingView.value)
        tap(name, "the heads-up's row", hasContentDescription(onRow.spoken))
        until { sheetOpen() }
        if (!sheetOpen()) fail("$name: the heads-up's row didn't open its sheet")
        tapSaid(name, WeekAheadChoiceRules.sheet(core.weekAheadSettingView.value).choices.first { it.name == WeekAheadChoiceRules.OFF }.spoken)
        // The sheet first: while its window is up there are two roots, and reading the screen's words needs one.
        until { !core.weekAheadSettingView.value.on && !sheetOpen() }
        if (core.weekAheadSettingView.value.on) fail("$name: Off left the heads-up on")
        if (sheetOpen()) fail("$name: the sheet stayed open after a choice")
        val offRow = WeekAheadChoiceRules.row(core.weekAheadSettingView.value)
        until { compose.onAllNodes(hasContentDescription(offRow.spoken)).fetchSemanticsNodes().isNotEmpty() }
        scrollTo(hasContentDescription(offRow.spoken))
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("week-ahead", name))
        tap(name, "the heads-up's row (off)", hasContentDescription(offRow.spoken))
        until { sheetOpen() }
        tapSaid(name, WeekAheadChoiceRules.sheet(core.weekAheadSettingView.value).choices.first { it.label == "19:00" }.spoken)
        until { core.weekAheadSettingView.value.let { it.on && it.minute == 19 * 60 } && !sheetOpen() }
        val v = core.weekAheadSettingView.value
        if (!v.on || v.minute != 19 * 60) fail("$name: 19:00 left the heads-up ${if (v.on) "at ${v.timeLabel}" else "off"}")
        until { compose.onAllNodes(hasContentDescription(WeekAheadChoiceRules.row(v).spoken)).fetchSemanticsNodes().isNotEmpty() }
        if (compose.onAllNodes(hasContentDescription(WeekAheadChoiceRules.row(v).spoken)).fetchSemanticsNodes().isEmpty()) fail("$name: the row doesn't say 19:00")
    }

    /** A goal's row picks it for the week and a second tap unpicks it; the line above says so each time. */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun aGoalPicksAndUnpicksByHand() {
        val name = "cover-dark-goal-pick"
        val core = setUp(ThemeChoice.DARK, Fill.MANY)
        val spanish = core.weekAheadView.value.goals.goals.first { it.title == "Learn Spanish" }
        if (spanish.picked) fail("$name: Learn Spanish starts picked")
        tap(name, "Learn Spanish", hasContentDescription(spanish.spoken))
        // Waits for the screen too (2026-11-25: once the shot was taken before the pick drew, byte for byte the foot shot).
        until {
            core.weekAheadView.value.goals.picked == 2 &&
                ScreenShots.texts(compose).any { DateGlue.plain(it).contains("2 picked") }
        }
        if (core.weekAheadView.value.goals.line != "2 picked · up to 3") fail("$name: after a pick \"${core.weekAheadView.value.goals.line}\"")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("week-ahead", name))
        ScreenShots.assertShows(compose, name, LoneWordGlue.measured("2 picked · up to 3"))
        val picked = core.weekAheadView.value.goals.goals.first { it.title == "Learn Spanish" }
        tap(name, "Learn Spanish again", hasContentDescription(picked.spoken))
        until { core.weekAheadView.value.goals.picked == 1 }
        if (core.weekAheadView.value.goals.line != "1 picked · up to 3") fail("$name: after unpicking \"${core.weekAheadView.value.goals.line}\"")
    }
}
