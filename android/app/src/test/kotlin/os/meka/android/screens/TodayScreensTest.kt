package os.meka.android.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import os.meka.core.domain.DayListRules
import os.meka.core.domain.EveningCardRules
import os.meka.android.today.EVENING_CARD_TAG
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import os.meka.android.designsystem.MekaType
import org.junit.Assert.assertTrue
import os.meka.android.goals.FASTING_TODAY_TAG
import os.meka.core.domain.FastingScreenRules
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.android.fold.NOW_CHIP_TAG
import os.meka.android.fold.NOW_CARD_TAG
import os.meka.android.today.TASK_ROW_TAG
import os.meka.android.today.CAPTURE_BAR_TAG
import os.meka.android.today.TODAY_LIST_TAG
import os.meka.android.today.TODAY_RIGHT_LIST_TAG
import os.meka.android.today.PINNED_HEAD_TAG
import os.meka.android.today.SPLIT_FAST_TAG
import os.meka.android.designsystem.MotionMath
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import os.meka.core.domain.TodayBesideRules
import androidx.compose.ui.semantics.SemanticsProperties
import os.meka.core.domain.DotBreak
import androidx.compose.ui.semantics.getOrNull
import os.meka.android.today.TodayRoute
import os.meka.android.today.DoneFoldLine
import os.meka.core.domain.DoneTodayRules
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import os.meka.core.domain.HabitTiming
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant
import os.meka.core.domain.CommandCentreRules
import os.meka.core.domain.EntityTypes
import os.meka.core.domain.EventFields
import os.meka.core.domain.MekaSchema
import os.meka.core.sync.HlcClock
import os.meka.core.sync.Replica
import os.meka.core.sync.ReplicaStore
import os.meka.core.sync.fv
import kotlin.random.Random

/**
 * The quality gate, slice 3 (build plan: "the same shots for every other screen, Today next"): Today drawn on the Fold's
 * cover screen (one column, the now card) and inner screen (the command centre: Today beside Needs you and Coming up),
 * empty, with one task and with a full day, Dark and Light. Saved under `today/` (the `fold-screens` artifact, then the
 * `screens` branch's docs/screens/fold/today/), and read for nonsense on screen ([ScreenShots.assertSensible]) and for
 * task titles cut before they can be read ([ScreenShots.assertReadable]). Invented tasks only (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class TodayScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London

    private val london = TimeZone.of("Europe/London")

    private fun at(day: Int, h: Int, m: Int = 0) = LocalDateTime(2026, 10, day, h, m).toInstant(london).toEpochMilliseconds()

    private fun utcMidnight(day: Int) = LocalDateTime(2026, 10, day, 0, 0).toInstant(TimeZone.UTC).toEpochMilliseconds()

    /**
     * Walk-through 2026-11-02, A16's last piece: the open Fold's Coming up said "Nothing planned in the next 30 days" beside
     * the Calendar's week of events. The full day's shots carry the Calendar screen's coming days (the same invented events,
     * written as the server's calendar mirror does), and nothing on today, so Today's own timeline is unchanged.
     */
    private fun seedComingDays(store: ReplicaStore) {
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
        // Walk-through 2026-11-22 A1 (g3a 1): Thursday's 10:00 planning meeting here made "Plan tomorrow" a different
        // day from Tomorrow's and the bedside's; Thursday is ShotLife's now ([seedThursday]), the planning on Wednesday.
        event("ev5", COMING_TITLES[0], utcMidnight(23), utcMidnight(24), "Kids", allDay = true)
        event("ev6", COMING_TITLES[1], at(24, 10, 0), at(24, 11, 0), "Kids", place = "Oakfield Rec")
    }

    /**
     * Walk-through 2026-11-22 A1: Thursday as Tomorrow, the bedside, Shut down and Week ahead show it (ShotLife): the
     * parents' evening at 18:00, written as the calendar mirror does; [ShotLife.addThursday] adds its tasks and bill.
     */
    private fun seedThursday(store: ReplicaStore) {
        var n = 0
        val mirror = Replica("hh", "server", HlcClock("server", { now }), store, MekaSchema) { "thu${n++}" }
        val e = ShotLife.PARENTS_EVENING
        mirror.commitLocal(EntityTypes.EVENT, e.id, buildMap {
            put(EventFields.TITLE, e.title.fv())
            put(EventFields.START_AT, at(e.day, e.startMin / 60, e.startMin % 60).fv())
            put(EventFields.END_AT, at(e.day, e.endMin / 60, e.endMin % 60).fv())
            put(EventFields.PROVIDER, "google".fv()); put(EventFields.ACCOUNT, "jordan@example.com".fv())
            put(EventFields.CALENDAR, e.calendar.fv())
        })
    }

    /**
     * Today regression 3's re-shoot (Meka 2026-11-11 06:40: "don't like the oval outline and also the black box"): a day
     * whose Schedule card holds every kind of row: an all-day event, the earlier fold (the planning meeting and the
     * dentist in work hours, clashes), work as one dim line, the commute home, two evening events from two calendars,
     * Wed 21 Oct at 17:15. Walk-through 2026-11-22 A2: it is ShotLife's Wednesday, the brief's ([seedWednesday]).
     */
    private fun seedSchedule(store: ReplicaStore) = seedWednesday(store)

    /**
     * Walk-through 2026-11-22 A2 (g3a 2): the brief's Wednesday had the planning meeting, the dentist, the call and the
     * swimming lesson while Today's had a "Training" at Oakfield Rec at 18:30 and none of the others. Both seed
     * [ShotLife.WEDNESDAY], written as the calendar mirror does.
     */
    private fun seedWednesday(store: ReplicaStore, events: List<ShotLife.WeekEvent> = ShotLife.WEDNESDAY) {
        var n = 0
        val mirror = Replica("hh", "server", HlcClock("server", { now }), store, MekaSchema) { "wed${n++}" }
        events.forEach { e ->
            mirror.commitLocal(EntityTypes.EVENT, e.id, buildMap {
                put(EventFields.TITLE, e.title.fv())
                if (e.allDay) {
                    put(EventFields.START_AT, utcMidnight(e.day).fv()); put(EventFields.END_AT, utcMidnight(e.day + 1).fv())
                    put(EventFields.ALL_DAY, true.fv())
                } else {
                    put(EventFields.START_AT, at(e.day, e.startMin / 60, e.startMin % 60).fv())
                    put(EventFields.END_AT, at(e.day, e.endMin / 60, e.endMin % 60).fv())
                }
                put(EventFields.PROVIDER, "google".fv()); put(EventFields.ACCOUNT, "jordan@example.com".fv())
                put(EventFields.CALENDAR, e.calendar.fv())
                e.place?.let { put(EventFields.LOCATION, it.fv()) }
            })
        }
    }

    private fun core(store: ReplicaStore = InMemoryReplicaStore()): MekaCore = MekaCore(
        householdId = "hh", deviceId = "android", store = store, transport = null,
        secureRandom = Random(11), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    private companion object {
        const val SETTLE_MS = 3_000L
        /** A two-line title adds ~22 dp to the mockup's ~122 dp card. */
        const val UP_NEXT_MAX_DP = 150f
        /** The setup card's label as drawn (SetupTodayCard). */
        const val SETUP_LABEL = "SET UP NAVILIFE"
        /** Titles that may take two lines on the cover screen, so their rows are taller by right. */
        val LONG_TITLES = listOf("Plan Saturday's football run with Alex")
        /** The Calendar screen's coming days (its ev4–ev6), seeded into the full day's shots. */
        val COMING_TITLES = listOf("Inset day", "Football training")
        /** Week 9 A5: the most space from a settled column's top to its first line (an item's own padding, not a band). */
        const val SETTLED_BAND_MAX_DP = 48f
        /** A long Up next title, about the ten words of an email subject (invented). */
        const val LONG_TITLE = "Our new office details for the spring term and the updated parking arrangements"
        /** The Schedule card's day ([seedSchedule]). */
        val SCHEDULE_TITLES = listOf(ShotLife.BOOK_FAIR.title, ShotLife.DENTIST.title, ShotLife.SWIM.title, ShotLife.DINNER.title)
    }

    /** The tallest Up next / now card on screen in dp, or null when there is none. */
    private fun upNextCardHeightDp(): Float? {
        val density = ApplicationProvider.getApplicationContext<ShotApplication>().resources.displayMetrics.density
        return compose.onAllNodesWithTag(NOW_CARD_TAG, useUnmergedTree = true).fetchSemanticsNodes()
            .maxOfOrNull { it.boundsInRoot.height / density }
    }

    /**
     * Found and fixing week 9, A15 (g09 11): light Today drew Up next and This evening in the raised grey beside the white
     * tiles and fasting card, three fills on one face. In Light each of those cards is the white surface (core
     * TodayCardFill): a point just inside each card's left edge, clear of its 1 dp edge and its words, is the surface.
     */
    private fun assertLightCardsOneFill(name: String) {
        val density = ApplicationProvider.getApplicationContext<ShotApplication>().resources.displayMetrics.density
        val shot = compose.onNodeWithTag("screen").captureToImage().asAndroidBitmap()
        val white = os.meka.android.designsystem.MekaLightColors.surface.toArgb()
        val cards = (compose.onAllNodesWithTag(NOW_CARD_TAG, useUnmergedTree = true).fetchSemanticsNodes() +
            compose.onAllNodesWithTag(EVENING_CARD_TAG, useUnmergedTree = true).fetchSemanticsNodes()).map { it.boundsInRoot }
        cards.filter { it.top >= 0f && it.bottom <= shot.height && it.height > 24f * density }.forEach { r ->
            val x = (r.left + 6f * density).toInt()
            val y = ((r.top + r.bottom) / 2f).toInt()
            val px = shot.getPixel(x, y)
            if (px != white) fail("$name: a Today card at y=${r.top.toInt()} is filled #${Integer.toHexString(px)}, not Light's white surface")
        }
    }

    private enum class Fill(val fasting: Boolean = false) { EMPTY, ONE, MANY(true), FASTING(true), SCHEDULE, LONG }

    /** Today's open tasks in each fill (the done one and yesterday's are checked for nonsense, not for their cut). */
    private fun titles(fill: Fill): List<String> = when (fill) {
        Fill.EMPTY -> emptyList()
        Fill.ONE, Fill.FASTING -> listOf("Book the MOT")
        Fill.MANY -> ShotLife.WEDNESDAY_TASKS.filter { it.dayOffset == 0 && it.title != ShotLife.DONE_BY_EVENING }.map { it.title }
        Fill.SCHEDULE -> emptyList()
        // Up next's long title ends in an ellipsis on purpose (two lines at most): its size is checked, not its cut.
        Fill.LONG -> emptyList()
    }

    private fun shoot(name: String, fill: Fill, theme: ThemeChoice = ThemeChoice.DARK) {
        val core = show(fill, theme)
        // Shot first, so a failing screen is still in the `fold-screens` artifact to look at.
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("today", name))
        ScreenShots.assertSensible(compose, name)
        // Walk-through 2026-12-01 A21: every link, pill and tick on Today takes a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        ScreenShots.assertReadable(compose, name, titles(fill), mustShow = false)
        // The re-shot's findings (2026-10-22): Up next's chips on one row, and the greeting by the core's clock (17:15).
        ScreenShots.assertOneRow(compose, name, NOW_CHIP_TAG)
        // Calmer Today, slice 2 (the approved mockup): the Up next card at about half its old height (was ~185 dp with
        // a one-line title; the mockup's is ~122 dp), so it takes ~15% of the folded screen, not ~30%.
        upNextCardHeightDp()?.let { if (it > UP_NEXT_MAX_DP) fail("$name: the Up next card is $it dp tall (at most $UP_NEXT_MAX_DP)") }
        // Beside the calmer mockup (2026-10-29): a task row with a one-line title is the 48 dp target, its line under
        // it fitting inside (they were 60 dp, the tick padded 8 dp above and below).
        assertRowsCompact(name)
        ScreenShots.assertShows(compose, name, "Good afternoon")
        if (theme == ThemeChoice.LIGHT) assertLightCardsOneFill(name)
        // Found and fixing week 9, A9 (g09 6): at 17:15 the call with Priya is on and a task is up next; the card said
        // "On now: Call with Priya until 17:45" as a loose line over the Schedule that lists the call as on now. Today
        // leaves it to the Schedule (the menu bar and the watch keep it).
        val onNow = core.coverNow().thenLine?.takeIf { it.startsWith(os.meka.core.domain.CoverNowRules.ON_NOW) }
        if (onNow != null) {
            if (compose.onAllNodes(hasText(os.meka.core.domain.CoverNowRules.ON_NOW.trim(), substring = true), useUnmergedTree = true)
                    .fetchSemanticsNodes().isNotEmpty()) fail("$name: Today says \"$onNow\" under its card as well as in the Schedule")
            val running = core.today.value.timeline.rows.filter { it.running && it.kind == os.meka.core.domain.TimelineKind.EVENT }
            if (running.isEmpty()) fail("$name: \"$onNow\" was left out but the Schedule has no event on now")
        }
        // The re-shot after that (2026-10-22): the greeting on one line beside the watch face, on both screens.
        ScreenShots.assertOneLine(compose, name, "Good afternoon")
        // Found and fixing week 8, A1 (g5a 7): the brief's "many" morning has the shots' one fast (from 20:00 the evening
        // before, a 24 h fast; walk-through 2026-12-27 A8, g10 4: no longer from 03:45 on a 20:00 plan) and Today's
        // "many" afternoon is the same Wednesday, so both fasting and many show the live card.
        if (fill.fasting) {
            // The live card reads like the design: the stage, when it ends, End; and the strip has no second fast tile.
            ScreenShots.assertShows(compose, name, "Ketones rising")
            // The first shots (c3582a9): on the cover screen the stage wrapped "Switching to / fat"; it reads on one line.
            ScreenShots.assertOneLine(compose, name, "Ketones rising")
            ScreenShots.assertShows(compose, name, "2 h 45 to go · 20:00")
            ScreenShots.assertOneLine(compose, name, "2 h 45 to go")
            ScreenShots.assertShows(compose, name, "FASTING")
            if (shownText("goal 16 h")) fail("$name: the strip still has a fast tile beside the card")
            // Walk-through week 4, A6: on the open Fold the capped header crushed the card to a ~30 dp strip under Up
            // next. Split, it leads the left column: whole (the 76 dp ring and its padding) and above Up next's chips.
            compose.onAllNodesWithTag(SPLIT_FAST_TAG, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.let { card ->
                val d = ApplicationProvider.getApplicationContext<ShotApplication>().resources.displayMetrics.density
                val tall = card.boundsInRoot.height / d
                if (tall < 76f) fail("$name: the fasting card is $tall dp tall on the open Fold (at least 76)")
                compose.onAllNodesWithTag(NOW_CHIP_TAG, useUnmergedTree = true).fetchSemanticsNodes().forEach { chip ->
                    if (chip.boundsInRoot.top < card.boundsInRoot.bottom - 0.5f) fail("$name: Up next's chips sit over the fasting card")
                }
            } ?: run {
                if (compose.onAllNodesWithTag(TODAY_RIGHT_LIST_TAG).fetchSemanticsNodes().isNotEmpty()) {
                    fail("$name: the open Fold's fasting card isn't at the head of the left column")
                }
            }
        } else if (compose.onAllNodesWithTag(FASTING_TODAY_TAG).fetchSemanticsNodes().isNotEmpty()) {
            fail("$name: a Fasting card with no fast running")
        }
        check(core.fastingView.value.current != null == fill.fasting)
        if (name.startsWith("inner") && fill != Fill.EMPTY) assertDayLeadsInner(name, timeline = fill == Fill.ONE)
        if (fill == Fill.MANY) {
            // A16: the full day has the Calendar's coming days, so Coming up never says there's nothing ahead.
            val ahead = CommandCentreRules.comingUp(core.calendarView.value, CommandCentreRules.DAYS_SHARED, CommandCentreRules.LINES_SHARED)
            if (ahead.days.isEmpty()) fail("$name: Coming up has no days though the Calendar has events this week")
        }
        if (name.startsWith("inner")) assertTwoColumnsInner(name, scheduled = core.today.value.timeline.head != null)
    }

    /**
     * The Today rebuild, slice 2c (approved 2026-11-08 22:58): on the open Fold Today is two columns under the header,
     * so the day fits on one screen: Now in the left list, SCHEDULE heading the right one, beside it and starting above
     * the capture bar before any scroll; the old Coming up column beside Today is gone.
     */
    private fun assertTwoColumnsInner(name: String, scheduled: Boolean) {
        val density = ApplicationProvider.getApplicationContext<ShotApplication>().resources.displayMetrics.density
        val bar = compose.onNodeWithTag(CAPTURE_BAR_TAG, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val clearBy = bar.top - MotionMath.FOOT_FADE_DP * density
        val left = compose.onNodeWithTag(TODAY_LIST_TAG).fetchSemanticsNode("$name: no left list").boundsInRoot
        val right = compose.onNodeWithTag(TODAY_RIGHT_LIST_TAG).fetchSemanticsNode("$name: no right list on the open Fold").boundsInRoot
        if (right.left < left.right - 0.5f) fail("$name: the two lists overlap")
        val w = (left.width + right.width)
        if (left.width < w * 0.4f || right.width < w * 0.4f) fail("$name: the columns aren't about even (${left.width / density} | ${right.width / density} dp)")
        if (scheduled) {
            val schedule = compose.onAllNodes(hasText(EveningCardRules.SCHEDULE.uppercase(), substring = true), useUnmergedTree = true)
                .fetchSemanticsNodes().filter { it.boundsInRoot.center.x > right.left }
            if (schedule.isEmpty()) fail("$name: SCHEDULE isn't in the right column")
            if (schedule.minOf { it.boundsInRoot.top } > clearBy + 0.5f) fail("$name: the schedule starts under the capture bar")
        }
        if (shownText(CommandCentreRules.NOTHING_AHEAD)) fail("$name: the old Coming up column is still beside Today")
    }

    /**
     * Walk-through 2026-11-02, A5 (and 30 Oct's A3): the many and fasting shots stop mid-list, so the last Anytime row
     * and Up next's buttons looked to sit under the capture field. Scrolled to its end, Today's list shows its last
     * task row, every task row and Up next's buttons end above the capture bar and clear of the list's foot fade, and
     * the shot shows it.
     */
    private fun shootEnd(name: String, fill: Fill, lastTitle: String) {
        val core = show(fill)
        compose.onNodeWithTag(TODAY_LIST_TAG).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 100_000f) }
        // Slice 2c: on the open Fold the right list (Schedule, Also today, News) scrolls on its own; both go to their end.
        compose.onAllNodesWithTag(TODAY_RIGHT_LIST_TAG).fetchSemanticsNodes().forEach { _ ->
            compose.onNodeWithTag(TODAY_RIGHT_LIST_TAG).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 100_000f) }
        }
        settle()
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("today", name))
        ScreenShots.assertSensible(compose, name)
        // Walk-through 2026-12-01 A21: every link, pill and tick on Today takes a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        // Found and fixing week 5, A12: on the open Fold each column, scrolled to its end, dissolves what slid under the
        // header's habit chips instead of slicing it ("Fix the gate latch", Up next's buttons, 09:00 Work).
        if (compose.onAllNodesWithTag(TODAY_RIGHT_LIST_TAG).fetchSemanticsNodes().isNotEmpty()) {
            // Found and fixing week 9, A5 (g09 1, 2): at rest a scrolled column settles on a whole item (core TopWhole.settle):
            // nothing sliced at its top and no empty band under it; where a column keeps its fade (a tall card being read),
            // the fade's checks below hold as before.
            listOf(TODAY_LIST_TAG, TODAY_RIGHT_LIST_TAG).forEach { tag ->
                if (assertSettledWhole(name, tag)) return@forEach
                if (tag == TODAY_LIST_TAG) assertTrue("$name: the left column never scrolled, so nothing was checked",
                    ScreenShots.assertTopDissolves(compose, name, tag))
                else ScreenShots.assertTopDissolves(compose, name, tag, pinnedTag = PINNED_HEAD_TAG)
                // Slice 44: the eased fade leaves no dim stub ("60 min") in the first 24 dp of a column at rest.
                ScreenShots.assertTopDissolves(compose, name, tag, bandDp = 24f, maxDiff = 64,
                    pinnedTag = PINNED_HEAD_TAG.takeIf { tag == TODAY_RIGHT_LIST_TAG })
            }
        }
        val density = ApplicationProvider.getApplicationContext<ShotApplication>().resources.displayMetrics.density
        val bar = compose.onNodeWithTag(CAPTURE_BAR_TAG, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val clearBy = bar.top - MotionMath.FOOT_FADE_DP * density
        val rows = compose.onAllNodesWithTag(TASK_ROW_TAG, useUnmergedTree = true).fetchSemanticsNodes() +
            compose.onAllNodesWithTag(NOW_CHIP_TAG, useUnmergedTree = true).fetchSemanticsNodes()
        // The Today rebuild, slice 2a: the day's tasks sit under Now and the schedule under them, so the list's end may
        // hold no task row; any that is there clears the bar.
        // Today's own column only (on the open Fold Needs you and Coming up sit beside it, with no capture bar under them).
        // Found and fixing week 6, A1: only rows the list places. A row scrolled out can stay composed but unplaced,
        // keeping in the semantics tree the place it last had ("Fix the gate latch" at 753–801 dp both at rest and with
        // the list at its end, placed=false; a probe in ci runs 46612130715 and 46614221747), and is never drawn there.
        rows.filter { it.layoutInfo.isPlaced }
            .filter { it.boundsInRoot.bottom > 0f && it.boundsInRoot.center.x in bar.left..bar.right }.forEach { node ->
            if (node.boundsInRoot.bottom > clearBy + 0.5f) {
                // Found and fixing week 6, A1: the failure names the row, so a cut found on CI can be read without the shot.
                val words = (node.config.getOrNull(SemanticsProperties.Text).orEmpty() +
                    node.children.flatMap { c -> c.config.getOrNull(SemanticsProperties.Text).orEmpty() }).joinToString(" ") { it.text }
                // Found and fixing week 6, A1: and where the list stood (its scroll against its end, its foot, the last
                // things in it), so a cut found on CI says whether the list stopped short or its end is too low.
                val list = compose.onNodeWithTag(TODAY_LIST_TAG).fetchSemanticsNode()
                val range = list.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)
                val tail = compose.onAllNodes(hasText("", substring = true), useUnmergedTree = true).fetchSemanticsNodes()
                    .filter { it.boundsInRoot.bottom > clearBy - 160f * density && it.boundsInRoot.top < list.boundsInRoot.bottom }
                    .joinToString("; ") { n -> "${n.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString(" ") { it.text }}@" +
                        "${(n.boundsInRoot.top / density).toInt()}-${(n.boundsInRoot.bottom / density).toInt()}" }
                fail("$name: a row (\"$words\") ends at ${node.boundsInRoot.bottom / density} dp, under the capture bar's fade (${clearBy / density} dp); " +
                    "list foot ${list.boundsInRoot.bottom / density} dp, scroll ${range?.value?.invoke()} of ${range?.maxValue?.invoke()}, tail: $tail")
            }
        }
        // The last of Today's tasks is still in the list, reached by scrolling to it.
        scrollUntilShown(lastTitle, -400f)
        ScreenShots.assertShows(compose, name, lastTitle)
        assertAnytimeCard(name, core.today.value.let { d -> d.timeline.anytime.filter { it.id != d.upNext?.id }.map { os.meka.core.domain.TaskTitleRules.display(it.title) } })
    }

    /**
     * Found and fixing week 9, A11 slice 5 (g09 5): on the open Fold Today's Anytime tasks and "+ Add tasks for today"
     * sat loose on the page beside the Schedule's card. Each is now a row of one raised card (the Schedule's segments,
     * [os.meka.core.domain.TodayBesideRules.anytimeInCard]); the folded cover keeps the mockup's open list.
     */
    private fun assertAnytimeCard(name: String, anytime: List<String>) {
        val inner = name.startsWith("inner")
        fun words(n: androidx.compose.ui.semantics.SemanticsNode) = (n.config.getOrNull(SemanticsProperties.Text).orEmpty() +
            n.children.flatMap { c -> c.config.getOrNull(SemanticsProperties.Text).orEmpty() }).joinToString(" ") { it.text }
        fun carded(n: androidx.compose.ui.semantics.SemanticsNode) = n.config.getOrNull(os.meka.android.today.ScheduleSegmentKey) == true
        // Each open task's title as the row draws it, placed on screen, and the task row it sits in (a grandchild of it).
        val rowNodes = compose.onAllNodesWithTag(TASK_ROW_TAG, useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }
        val rows = anytime.flatMap { t ->
            compose.onAllNodes(hasText(t, substring = true), useUnmergedTree = true).fetchSemanticsNodes().filter { it.layoutInfo.isPlaced }
                .mapNotNull { title -> rowNodes.firstOrNull { it.boundsInRoot.contains(title.boundsInRoot.center) } }
        }.distinctBy { it.id }
        // The fasting day's one task is Up next's, so it has no Anytime row; the full day has several.
        if (rows.isEmpty() && anytime.isNotEmpty() && inner) fail("$name: no Anytime task row to check")
        rows.forEach { if (carded(it) != inner) fail("$name: the task \"${words(it)}\" is ${if (inner) "loose beside the Schedule's card" else "in a card on the cover"}") }
        if (rows.isEmpty()) return
        val add = compose.onAllNodes(hasText(EveningCardRules.ADD_LINE), useUnmergedTree = true).fetchSemanticsNodes()
        if (add.isEmpty()) fail("$name: no \"${EveningCardRules.ADD_LINE}\" line")
        add.forEach { if (carded(it) != inner) fail("$name: \"${EveningCardRules.ADD_LINE}\" is ${if (inner) "a loose line under the tasks" else "in a card on the cover"}") }
    }

    /**
     * Walk-through 2026-11-08, A1 (third week): on the open Fold the setup card and health line pushed Up next's buttons
     * and the TODAY · AT WORK timeline under the capture bar before any scroll. They now head the Needs you column, so
     * unscrolled, Up next's buttons (and with one task, the timeline's work row) end above the bar's fade, and the setup
     * card is not in Today's column.
     */
    private fun assertDayLeadsInner(name: String, timeline: Boolean) {
        val density = ApplicationProvider.getApplicationContext<ShotApplication>().resources.displayMetrics.density
        val bar = compose.onNodeWithTag(CAPTURE_BAR_TAG, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val clearBy = bar.top - MotionMath.FOOT_FADE_DP * density
        // Slice 2c: Today's left list (Now, This evening, Today's tasks); the right one holds the schedule and the setup card.
        val left = compose.onNodeWithTag(TODAY_LIST_TAG).fetchSemanticsNode().boundsInRoot
        fun inToday(n: androidx.compose.ui.semantics.SemanticsNode) = n.boundsInRoot.center.x in left.left..left.right
        val chips = compose.onAllNodesWithTag(NOW_CHIP_TAG, useUnmergedTree = true).fetchSemanticsNodes().filter(::inToday)
        if (chips.isEmpty()) fail("$name: Up next's buttons aren't in Today's column")
        chips.forEach { n ->
            if (n.boundsInRoot.bottom > clearBy + 0.5f) {
                fail("$name: Up next's button ends at ${n.boundsInRoot.bottom / density} dp, under the capture bar's fade (${clearBy / density} dp)")
            }
        }
        if (timeline) {
            // The Today rebuild, slice 2a: Today's own tasks follow Now (and the evening card), above the schedule.
            // What follows Now (the evening card, or Today's tasks or their Day list way in) starts above the bar.
            val next = (compose.onAllNodesWithTag(EVENING_CARD_TAG, useUnmergedTree = true).fetchSemanticsNodes() +
                compose.onAllNodes(hasText("TODAY · ", substring = true) or hasText(DayListRules.EMPTY_LINK, substring = true), useUnmergedTree = true)
                    .fetchSemanticsNodes()).filter(::inToday)
            if (next.isEmpty()) fail("$name: nothing follows Now in Today's column")
            if (next.minOf { it.boundsInRoot.top } > clearBy + 0.5f) fail("$name: what follows Now starts under the capture bar")
        }
        compose.onAllNodes(hasText(SETUP_LABEL), useUnmergedTree = true).fetchSemanticsNodes().forEach { n ->
            if (inToday(n)) fail("$name: the setup card is in Today's column, not beside it")
        }
    }

    /** Every task row whose title fits one line is at most [TodayBesideRules.ROW_WITH_LINE_MAX_DP] dp tall. */
    private fun assertRowsCompact(name: String) {
        val density = ApplicationProvider.getApplicationContext<ShotApplication>().resources.displayMetrics.density
        compose.onAllNodesWithTag(TASK_ROW_TAG, useUnmergedTree = true).fetchSemanticsNodes().forEach { node ->
            val words = node.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }
                ?: node.children.flatMap { c -> c.config.getOrNull(SemanticsProperties.Text).orEmpty() }.joinToString(" ") { it.text }
            if (LONG_TITLES.any { words.contains(it) }) return@forEach
            val dp = node.boundsInRoot.height / density
            if (dp > TodayBesideRules.ROW_WITH_LINE_MAX_DP) fail("$name: the task row \"$words\" is $dp dp tall (at most ${TodayBesideRules.ROW_WITH_LINE_MAX_DP})")
        }
    }

    private fun shownText(text: String) =
        compose.onAllNodes(hasText(text, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /**
     * [events] false keeps the full day's tasks without Wednesday's events, for the one check that counts the now
     * line's "n more anytime tasks" (with the call on at 17:15 the now line is the call's, not a count).
     */
    private fun show(fill: Fill, theme: ThemeChoice = ThemeChoice.DARK, events: Boolean = true): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        val store = InMemoryReplicaStore()
        if (fill == Fill.MANY) seedComingDays(store)
        // Found and fixing week 6, A1 (g3a 1): the full day was task-only, so Today "many" at 17:15 showed only work and
        // the commute while the brief's Wednesday had six events with the call with Priya on now. It is the brief's
        // whole Wednesday now: ShotLife's events and its six tasks.
        if (fill == Fill.MANY && events) seedWednesday(store)
        if (fill == Fill.SCHEDULE) seedSchedule(store)
        // Found and fixing week 7, A1 (g5 7): the brief's "one" day was the swimming lesson and Today's "one" the MOT, two
        // different Wednesdays. Both are the same quiet day now: the MOT to book and the swimming lesson at 18:30.
        if (fill == Fill.ONE || fill == Fill.LONG) seedWednesday(store, listOf(ShotLife.SWIM))
        // Found and fixing week 6, A1 (g3a 5): the empty day's Plan tomorrow read "Thu 22 Oct · nothing planned yet" while
        // every other state, Tomorrow and the bedside give Thursday's 07:00 gym. Today being empty says nothing about
        // tomorrow: every fill has ShotLife's Thursday.
        seedThursday(store)
        val core = core(store)
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            val today = core.weekBoard.value.todayEpochDay
            ShotLife.addThursday(core, today + 1)
            when (fill) {
                Fill.EMPTY -> Unit
                Fill.ONE -> core.addOnBoardSized("Book the MOT", today, 30)
                Fill.LONG -> core.addOnBoardSized(LONG_TITLE, today, 30)
                // Fasting rebuild slice 4: the shots' one fast, 21 h 15 into its 24 h from 20:00 yesterday, Today's live card.
                Fill.FASTING -> {
                    core.addOnBoardSized("Book the MOT", today, 30)
                    ShotLife.startFast(core, 17 * 60 + 15)
                }
                Fill.MANY -> {
                    // Walk-through 2026-11-22 A2: the brief's six tasks (ShotLife), the school reply done by now.
                    val done = ShotLife.addWednesdayTasks(core, today)[ShotLife.DONE_BY_EVENING]
                    core.addHabit("Read 20 pages", 5, HabitTiming.EVENING, 20, null)
                    // Walk-through A16: the same three habits Goals has (Stretch done this morning), not one.
                    core.setHabitDone(core.addHabit("Stretch", 7, HabitTiming.MORNING, 10, null), true)
                    core.addHabit("Run", 3, HabitTiming.EVENING, 40, null)
                    done?.let { core.complete(it) }
                    // Found and fixing week 8, A1 (g5a 7): the brief's "many" day runs the shots' one fast from 20:00 the evening
                    // before; Today's is the same Wednesday at 17:15, so it runs too (21 h 15 in, ends 20:00, as the fasting state's).
                    ShotLife.startFast(core, 17 * 60 + 15)
                }
                // An office day, 09:00–17:30 Mon–Fri: Work's one dim line and the commute home. Walk-through 2026-12-01,
                // A13 (g3a 4): this state set 50 min each way ("Home about 18:20", not even one of the commute's
                // choices) while every other state and the Calendar say "Home about 18:50"; it sets the same 80 min.
                Fill.SCHEDULE -> {
                    core.setWorkSchedule(listOf(1, 2, 3, 4, 5), 9 * 60, 17 * 60 + 30, true)
                    core.setCommute(os.meka.core.domain.CommuteRules.DEFAULT_MIN, os.meka.core.domain.CommuteRules.DEFAULT_MIN)
                }
            }
            core.tick()
        }
        // The clock is driven by hand so the breathing orb and the Day ring (infinite animations) can't keep it busy.
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    TodayRoute(core)
                }
            }
        }
        compose.mainClock.advanceTimeBy(SETTLE_MS)
        compose.waitForIdle()
        return core
    }

    /**
     * Today regression 3's re-shoot, for the beside check with `TodayNew.dc.html` (docs/screens/today/): the Schedule
     * card with every kind of row, on the closed Fold (scrolled to it) and the open one (the right column), Dark and
     * Light. One card, no outline round Work, no black block behind an event: every event row sits on the card's own
     * surface, and Work and the commute are one line each.
     */
    private fun shootSchedule(name: String, theme: ThemeChoice = ThemeChoice.DARK) {
        val core = show(Fill.SCHEDULE, theme)
        val label = hasText(EveningCardRules.SCHEDULE.uppercase(), substring = true)
        if (name.startsWith("cover")) {
            compose.onNodeWithTag(TODAY_LIST_TAG).performScrollToNode(label)
            // A15 slice 49: the evening card's step lines may take two lines, so the last event can sit just below.
            settle()
            // (performScrollToNode to the event hung this test on CI run 44027724729; small steps as the many shot does.)
            repeat(8) {
                if (compose.onAllNodes(ScreenShots.plainText(SCHEDULE_TITLES[3], substring = true), useUnmergedTree = true).fetchSemanticsNodes()
                        .any { it.boundsInRoot.bottom <= compose.onRoot().fetchSemanticsNode().boundsInRoot.bottom }) return@repeat
                compose.onNodeWithTag(TODAY_LIST_TAG).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 120f) }
                settle()
            }
        }
        // Found and fixing week 9, A5 (g09 2): the open Fold's shot named "schedule" was scrolled to bring in the late
        // dinner and lost the card's head (its all-day row and "2 earlier") under an empty band. It is shot unscrolled, the
        // Schedule whole from its label; the dinner is reached by scrolling after the checks below.
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("today", name))
        ScreenShots.assertSensible(compose, name)
        // Walk-through 2026-12-01 A21: every link, pill and tick on Today takes a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        if (core.today.value.timeline.head == null) fail("$name: the day has no schedule")
        if (name.startsWith("inner")) assertScheduleHeadKept(name)
        // Walk-through week 4, A13: the setup card said "11 steps left" here and "12" on every other Today shot. Not a
        // fixture slip: this day has his commute set (Work's 50 minutes each way), so Setup's Commute step is ticked and
        // one fewer is left. The card's count is Setup's own, and the one step it moved is the commute.
        core.setupView.value?.let { view ->
            val commute = view.steps.firstOrNull { it.key == os.meka.core.domain.SetupRules.COMMUTE_KEY }
                ?: return fail("$name: Setup has no Commute step")
            if (commute.state != os.meka.core.domain.SetupState.DONE) fail("$name: the commute is set but Setup's step is ${commute.state}")
            view.todayLine?.let { line ->
                // Week 10 A2 (g11 3): the line is laid at its dot where it wraps, so it is read back in plain words.
                val said = compose.onAllNodes(hasText("", substring = true), useUnmergedTree = true).fetchSemanticsNodes().any { n ->
                    val words = n.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString("") { it.text } + "\u0000" +
                        n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString("")
                    DotBreak.plain(words).contains(line)
                }
                if (!said && name.startsWith("inner")) fail("$name: the setup card doesn't say Setup's own count (\"$line\")")
                if (name.startsWith("inner")) assertSetupLineBreaksAtItsDot(name, line)
            }
        }
        ScreenShots.assertShows(compose, name, SCHEDULE_TITLES[2])
        // Walk-through 2026-12-01, A13 (g3a 4): the commute home is the same "Home about 18:50" as every other Today
        // state, and the call running from work into it says both, not only "Clashes with work until 17:30".
        val rowsNow = core.today.value.timeline.rows
        val home = rowsNow.firstOrNull { it.kind == os.meka.core.domain.TimelineKind.COMMUTE && it.id == "c-home" }
        if (home != null && home.detail != "Home about 18:50") fail("$name: the commute home reads \"${home.detail}\", not every other state's \"Home about 18:50\"")
        // ShotLife's call is 17:00–17:45, past work's 17:30.
        val call = rowsNow.firstOrNull { it.event?.id == ShotLife.CALL.id }
        if (call != null && call.clash != null && !call.clash!!.contains("commute")) fail("$name: ${call.title} runs into the commute home but says only \"${call.clash}\"")
        // Walk-through 2026-11-15, A15 part 2: the Schedule's label never ends a line on "·" nor leaves "2 EVENTS" alone.
        val schedLabel = os.meka.core.domain.LoneWordGlue.kept(EveningCardRules.scheduleLabel(core.today.value.timeline.sectionLabel)).uppercase()
        ScreenShots.assertNoDotEndingALine(compose, name, listOf(schedLabel))
        ScreenShots.assertNoLoneWords(compose, name, listOf(schedLabel))
        // Walk-through 2026-11-22, A22 (g3b 9): the cover's label read "… AT WORK UNTIL / 17:30 · 2 EVENTS". Where it wraps,
        // every line ends at one of its dots (dropped), never inside a part.
        assertScheduleLabelWrapsAtDots(name, schedLabel)
        // The open Fold's right column lays out what fits its screen; the late dinner is under it there.
        if (name.startsWith("cover")) ScreenShots.assertShows(compose, name, SCHEDULE_TITLES[3])
        // Walk-through week 4, A6 (3): on the open Fold the health line and setup card headed the right column and the
        // shot named "schedule" stopped at 17:15. The Schedule leads the column; they sit under it.
        if (name.startsWith("inner")) {
            val sched = compose.onAllNodes(label, useUnmergedTree = true).fetchSemanticsNodes().minOfOrNull { it.boundsInRoot.top }
                ?: return fail("$name: no SCHEDULE label")
            compose.onAllNodesWithTag(os.meka.android.today.SIDE_HOUSEKEEPING_TAG, useUnmergedTree = true).fetchSemanticsNodes()
                .forEach { if (it.boundsInRoot.top < sched) fail("$name: Health and Setup sit above the Schedule") }
            // Week 9 A5 (g09 2): unscrolled, the card's head is on screen: its all-day row and the earlier line.
            ScreenShots.assertShows(compose, name, SCHEDULE_TITLES[0])
            if (compose.onNodeWithTag(TODAY_RIGHT_LIST_TAG).fetchSemanticsNode().config
                    .getOrNull(SemanticsProperties.VerticalScrollAxisRange)?.value?.invoke()?.let { it > 0.5f } == true)
                fail("$name: the right column is scrolled, so the Schedule's head isn't shown")
        }
        val lines = compose.onAllNodesWithTag(os.meka.android.today.SCHEDULE_BACKGROUND_TAG, useUnmergedTree = true).fetchSemanticsNodes()
        if (lines.isEmpty()) fail("$name: Work isn't one dim line in the Schedule card")
        // The re-shoot's finding: the list's 8 dp item gap showed the screen's black between the card's rows. Between two
        // rows the card's surface carries on: a point in the gap (clear of the hairline) isn't the screen's background.
        val shot = compose.onNodeWithTag("screen").captureToImage().asAndroidBitmap()
        val pinnedBottom = compose.onAllNodesWithTag(PINNED_HEAD_TAG, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
            ?.let { it.boundsInRoot.bottom + 8f * ApplicationProvider.getApplicationContext<ShotApplication>().resources.displayMetrics.density } ?: 0f
        val rows = compose.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(os.meka.android.today.ScheduleSegmentKey), useUnmergedTree = true).fetchSemanticsNodes()
            // Week 8 A7 (g5a 2): rows passing under the open Fold's pinned label are cleared there, not shown.
            .map { it.boundsInRoot }.filter { it.top >= pinnedBottom && it.bottom <= shot.height }.sortedBy { it.top }
        if (rows.size < 3) fail("$name: only ${rows.size} Schedule rows on screen")
        // Week 8 A7 (g5a 4): at rest a scrolled column leaves its fade's band undrawn (core TopWhole); the rows drawn start
        // below it, so the gaps are read between those.
        val bandEnd = if (name.startsWith("inner")) {
            val list = compose.onNodeWithTag(TODAY_RIGHT_LIST_TAG).fetchSemanticsNode()
            list.config.getOrNull(os.meka.android.today.TopWholeLineKey)?.let { list.boundsInRoot.top + it } ?: 0f
        } else 0f
        rows.filter { it.top >= bandEnd }.zipWithNext().filter { (a, b) -> b.top - a.bottom >= 4f && kotlin.math.abs(a.left - b.left) < 1f }.forEach { (a, b) ->
            val y = (a.bottom + (b.top - a.bottom) / 4f).toInt()
            val inGap = shot.getPixel((a.left + 4f).toInt(), y)
            val screen = shot.getPixel(2, y)
            if (inGap == screen) fail("$name: the screen's background shows between two Schedule rows at y=$y px")
        }
        if (name.startsWith("inner")) {
            // Week 9 A5: the late dinner is in the column, reached by scrolling it (each stop settling on a whole item).
            repeat(10) {
                if (shownText(SCHEDULE_TITLES[3])) return@repeat
                compose.onNodeWithTag(TODAY_RIGHT_LIST_TAG).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 200f) }
                settle()
            }
            ScreenShots.assertShows(compose, name, SCHEDULE_TITLES[3])
            assertSettledWhole(name, TODAY_RIGHT_LIST_TAG)
            // Walk-through 2026-11-22 A2: ShotLife's Wednesday is a longer schedule, so the setup card under it is reached
            // by scrolling the right column (last, so the checks above saw the schedule as shot).
            // Week 9 A5: small steps (scrolling to the node hung here), each settling on a whole item, until the card's label
            // and its buttons are both placed on screen.
            fun setupShown(): Boolean {
                val screen = compose.onRoot().fetchSemanticsNode().boundsInRoot
                fun placed(m: androidx.compose.ui.test.SemanticsMatcher) = compose.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes()
                    .any { it.layoutInfo.isPlaced && it.boundsInRoot.height > 0f && it.boundsInRoot.bottom <= screen.bottom }
                return placed(hasText(SETUP_LABEL)) && placed(hasText("Not today"))
            }
            repeat(12) {
                if (setupShown()) return@repeat
                compose.onNodeWithTag(TODAY_RIGHT_LIST_TAG).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, 200f) }
                settle()
            }
            // Walk-through 2026-11-15 A20: the setup card's Open Setup and Not today are whole 48 dp targets, drawn inside
            // the card (the row is lifted into the card's old bottom inset, so the card keeps its height).
            listOf("Open Setup", "Not today").forEach { link ->
                val m = hasText(link) and androidx.compose.ui.test.hasClickAction()
                ScreenShots.assertTallTarget(compose, name, m)
                // Week 9 A5: only what the column places (a settled column's glides can leave a copy composed but unplaced).
                val target = compose.onAllNodes(m).fetchSemanticsNodes().firstOrNull { it.layoutInfo.isPlaced }?.boundsInRoot
                    ?: return fail("$name: no $link placed")
                val words = compose.onAllNodes(hasText(SETUP_LABEL), useUnmergedTree = true).fetchSemanticsNodes()
                    .filter { it.layoutInfo.isPlaced && it.boundsInRoot.top <= target.top }.maxByOrNull { it.boundsInRoot.top }?.boundsInRoot
                    ?: return fail("$name: no setup card label over $link")
                if (target.top < words.bottom) fail("$name: $link's target (top ${target.top}) reaches over the card's label (bottom ${words.bottom})")
            }
        }
    }

    /**
     * Found and fixing week 8, A7 (g5a 2): scrolled to the late dinner, the open Fold's right column once showed a
     * headless card, its label and first rows faded away. Wherever the list's own label has gone above the column's top,
     * the label is pinned there, whole (the rows under it are cleared, core PinnedHead).
     */
    private fun assertScheduleHeadKept(name: String) {
        val column = compose.onNodeWithTag(TODAY_RIGHT_LIST_TAG).fetchSemanticsNode().boundsInRoot
        val label = EveningCardRules.SCHEDULE.uppercase()
        val own = compose.onAllNodes(hasText(label, substring = true), useUnmergedTree = true).fetchSemanticsNodes()
            .filter { it.boundsInRoot.left >= column.left - 0.5f }
        val kept = own.any { it.boundsInRoot.top >= column.top - 0.5f }
        val pinned = compose.onAllNodesWithTag(PINNED_HEAD_TAG, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
        if (kept) return
        if (pinned == null) return fail("$name: the Schedule's label scrolled away and nothing is pinned in its place")
        val head = pinned.boundsInRoot
        if (head.top < column.top - 0.5f) fail("$name: the pinned Schedule label is cut at the column's top")
    }

    /**
     * Found and fixing week 9, A5 (g09 1, 2): a column at rest that settled (core TopWhole.settle) starts on a whole item
     * right at its line (the column's top, or under the pinned label): no line of text is sliced by it, and no empty band
     * sits between it and the first line drawn (the open Fold's end shots had a Setup card's worth of black there, and a
     * ghost "Navilife health" line in the fade). False when the column didn't settle (unscrolled, or a tall card kept
     * under the fade), so the fade's own checks apply.
     */
    private fun assertSettledWhole(name: String, tag: String): Boolean {
        val node = compose.onNodeWithTag(tag).fetchSemanticsNode()
        val line = node.config.getOrNull(os.meka.android.today.TopWholeLineKey) ?: return false
        val density = ApplicationProvider.getApplicationContext<ShotApplication>().resources.displayMetrics.density
        val b = node.boundsInRoot
        val y = b.top + line
        val texts = compose.onAllNodes(hasText("", substring = true), useUnmergedTree = true).fetchSemanticsNodes()
            .filter { it.layoutInfo.isPlaced && it.boundsInRoot.center.x in b.left..b.right && it.boundsInRoot.bottom > b.top && it.boundsInRoot.top < b.bottom }
        fun words(n: androidx.compose.ui.semantics.SemanticsNode) = n.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString(" ") { it.text }
        texts.filter { it.boundsInRoot.top < y - 1f && it.boundsInRoot.bottom > y + 1f }
            .forEach { fail("$name: $tag at rest slices \"${words(it)}\" at its top") }
        val first = texts.filter { it.boundsInRoot.top >= y - 1f }.minByOrNull { it.boundsInRoot.top }
            ?: return true.also { fail("$name: $tag at rest shows nothing under its top") }
        val band = (first.boundsInRoot.top - y) / density
        if (band > SETTLED_BAND_MAX_DP) fail("$name: $tag at rest leaves $band dp empty above \"${words(first)}\"")
        return true
    }

    /**
     * Found and fixing week 10, A2 (g11 3): the setup card read "12 steps left · About you, Call assistant, Call" over a
     * lone "screening…". Past three steps it counts the rest ("+ 9 more"), and where it wraps it breaks at its dot.
     */
    private fun assertSetupLineBreaksAtItsDot(name: String, line: String) {
        if (line.contains("…")) fail("$name: the setup card's line ends in \"…\" (\"$line\")")
        val node = compose.onAllNodes(hasText("", substring = true), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull { n ->
            DotBreak.plain(n.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString("") { it.text }).contains(line.substringAfter(" · "))
        } ?: return fail("$name: no setup card line")
        val text = node.config[SemanticsProperties.Text].joinToString("") { it.text }
        val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        val r = results.firstOrNull() ?: return fail("$name: no layout for the setup card's line")
        val head = line.substringBefore(" · ")
        if (r.lineCount < 2) return
        val first = os.meka.core.domain.DateGlue.plain(text.substring(r.getLineStart(0), r.getLineEnd(0))).trim()
        if (first != head) fail("$name: the setup card's line wraps inside its steps (\"$first\"), not at its dot")
    }

    private fun assertScheduleLabelWrapsAtDots(name: String, label: String) {
        if (compose.onAllNodesWithTag("section-label", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
            return fail("$name: the SCHEDULE label isn't laid by its dots")
        val node = compose.onAllNodes(ScreenShots.laidText(label), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
            ?: return fail("$name: no SCHEDULE label")
        val text = node.config[SemanticsProperties.Text].joinToString("") { it.text }
        val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        val r = results.firstOrNull() ?: return fail("$name: no layout for the SCHEDULE label")
        val parts = DotBreak.plain(label).split(" · ")
        for (line in 0 until r.lineCount - 1) {
            val words = os.meka.core.domain.DateGlue.plain(text.substring(r.getLineStart(line), r.getLineEnd(line))).trim()
            if (DotBreak.dotEndsLine(words)) fail("$name: the SCHEDULE label ends a line on a dot (\"$words\")")
            if (parts.none { words.endsWith(it) }) fail("$name: the SCHEDULE label breaks inside a part (\"$words\")")
        }
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverSchedule() = shootSchedule("cover-dark-schedule")

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverScheduleLight() = shootSchedule("cover-light-schedule", ThemeChoice.LIGHT)

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerSchedule() = shootSchedule("inner-dark-schedule")

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverEmpty() = shoot("cover-dark-empty", Fill.EMPTY)

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverOne() = shoot("cover-dark-one", Fill.ONE)

    /**
     * Text pass follow-up (Meka 2027-01-02 21:20, a ten-word email subject up next on the folded Fold): Up next's title is
     * the card step (17 sp semibold, as every card title on Today), two lines at most then an ellipsis, and nothing on
     * Today is larger but the greeting.
     */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverLongTitle() {
        shoot("cover-dark-long", Fill.LONG)
        val node = compose.onAllNodes(hasText(LONG_TITLE), useUnmergedTree = true).fetchSemanticsNodes()
            .firstOrNull { it.config.getOrNull(SemanticsActions.GetTextLayoutResult) != null }
            ?: throw AssertionError("cover-dark-long: Up next doesn't show the long title")
        val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        val layout = results.first()
        assertEquals("Up next's title size", MekaType.cardTitle.fontSize, layout.layoutInput.style.fontSize)
        if (layout.lineCount > 2) fail("cover-dark-long: Up next's title runs to ${layout.lineCount} lines (two at most)")
        // Every text on screen but the greeting (and a figure or glyph) is at the card step or under it.
        compose.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
            .fetchSemanticsNodes().forEach { n ->
                val r = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
                n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(r)
                val style = r.firstOrNull()?.layoutInput?.style ?: return@forEach
                val words = r.first().layoutInput.text.text
                if (style.fontSize.value > MekaType.cardTitle.fontSize.value && !words.startsWith("Good ") && words.any { it.isLetter() }) {
                    fail("cover-dark-long: \"$words\" is ${style.fontSize} on Today, above the card step")
                }
            }
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverMany() = shoot("cover-dark-many", Fill.MANY)

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverManyLight() = shoot("cover-light-many", Fill.MANY, ThemeChoice.LIGHT)

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerEmpty() = shoot("inner-dark-empty", Fill.EMPTY)

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerOne() = shoot("inner-dark-one", Fill.ONE)

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerMany() = shoot("inner-dark-many", Fill.MANY)

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerManyLight() = shoot("inner-light-many", Fill.MANY, ThemeChoice.LIGHT)

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverFasting() = shoot("cover-dark-fasting", Fill.FASTING)

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverFastingLight() = shoot("cover-light-fasting", Fill.FASTING, ThemeChoice.LIGHT)

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerFasting() = shoot("inner-dark-fasting", Fill.FASTING)

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverManyEnd() = shootEnd("cover-dark-many-end", Fill.MANY, "Plan Saturday's football run with Alex")

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerManyEnd() {
        shootEnd("inner-dark-many-end", Fill.MANY, "Plan Saturday's football run with Alex")
        assertLeftHeadPinned("inner-dark-many-end")
    }

    /**
     * Found and fixing week 10, A2 (g11 1): scrolled to its end, the open Fold's left column settled on a row inside the
     * tasks card, which showed with no label and a flat top under the habit chips. The card's label is pinned at the
     * column's top while its rows are in view (as the Schedule's on the right), and nothing sits sliced under it.
     */
    private fun assertLeftHeadPinned(name: String) {
        val column = compose.onNodeWithTag(TODAY_LIST_TAG).fetchSemanticsNode().boundsInRoot
        val heads = compose.onAllNodesWithTag(os.meka.android.today.PINNED_LEFT_HEAD_TAG, useUnmergedTree = true).fetchSemanticsNodes()
        val rows = compose.onAllNodesWithTag(TASK_ROW_TAG, useUnmergedTree = true).fetchSemanticsNodes()
            .filter { it.layoutInfo.isPlaced && it.boundsInRoot.center.x in column.left..column.right && it.boundsInRoot.bottom > column.top }
        if (rows.isEmpty()) return
        val head = heads.firstOrNull() ?: return fail("$name: the tasks card's rows show under the column's top with no label pinned over them")
        val b = head.boundsInRoot
        if (kotlin.math.abs(b.top - column.top) > 1f) fail("$name: the pinned tasks label sits ${b.top - column.top} px below the column's top")
        // A row wholly inside the label's cleared band isn't drawn; one reaching below it must start under the label.
        rows.filter { it.boundsInRoot.bottom > b.bottom + 1f }
            .forEach { r -> if (r.boundsInRoot.top < b.bottom - 1f) fail("$name: a task row starts under the pinned tasks label") }
    }

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerFastingEnd() = shootEnd("inner-dark-fasting-end", Fill.FASTING, "Book the MOT")

    /**
     * Walk-through 2026-11-02, A5: the now line said "5 anytime tasks" over "ANYTIME TODAY · 4". Up next is one of
     * them, so the line counts the others, the same number as the section over its rows.
     */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun theNowLineCountsWhatAnytimeTodayLists() {
        val core = show(Fill.MANY, events = false)
        val today = core.today.value
        val listed = today.timeline.anytime.size
        // Found and fixing week 6, A1 (g3a 1): Up next is the brief's Focus's Up next, whatever the ids.
        if (today.upNext?.title != ShotLife.UP_NEXT) fail("many: Up next is \"${today.upNext?.title}\", the brief's is \"${ShotLife.UP_NEXT}\"")
        // The Today rebuild, slice 2a: the head counts what's left ("TODAY · 5 LEFT · 4h"), the now line the same tasks.
        // Goals with habits, step 5: the Habits card under Up next pushes the head below the fold of the cover screen.
        val head = EveningCardRules.head(today.timeline.anytime, today.doneToday, today.upNext).label.uppercase()
        scrollUntilShown(head, 400f)
        ScreenShots.assertShows(compose, "many", head)
        scrollUntilShown("$listed more anytime task", 400f)
        ScreenShots.assertShows(compose, "many", "$listed more anytime task")
    }

    /**
     * Walk-through 2026-11-22 A2 (g3a 2): Today's Schedule had none of the brief's events (the planning meeting, the
     * dentist, the call, the swimming lesson) but a "Training" in the swim's 18:30 slot, and its full day's tasks
     * weren't the brief's. Both seed ShotLife's Wednesday: every event is on the Schedule shot's timeline (all day,
     * earlier or still to come) and every task is the full shot's, open or done.
     */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun theFullDayIsTheBriefsWednesday() = briefsWednesdayOn(Fill.SCHEDULE)

    /** Found and fixing week 6, A1 (g3a 1): the full shot ("many") has the brief's events too, the call on now. */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun theFullShotHasTheBriefsEvents() = briefsWednesdayOn(Fill.MANY)

    private fun briefsWednesdayOn(fill: Fill) {
        val name = fill.name.lowercase()
        val t = show(fill).today.value.timeline
        val shown = t.allDay.map { it.title } + t.earlier.map { it.title } + t.rows.map { it.title }
        val missing = ShotLife.WEDNESDAY.map { it.title }.filter { it !in shown }
        if (missing.isNotEmpty()) fail("$name: the brief's Wednesday has $missing, Today's timeline doesn't ($shown)")
        if (shown.any { it == "Training" }) fail("$name: a Training the brief never mentions")
    }

    /** A2 too: the full shot's tasks are the brief's six ([ShotLife.WEDNESDAY_TASKS]), open or done. */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun theFullDaysTasksAreTheBriefs() {
        val today = show(Fill.MANY).today.value
        val tasks = (listOfNotNull(today.upNext) + today.yourDay + today.doneToday + today.needsYou.map { it.task } +
            today.fromYesterday.map { it.task }).map { it.title }.toSet()
        val noTask = ShotLife.WEDNESDAY_TASKS.map { it.title }.filter { it !in tasks }
        if (noTask.isNotEmpty()) fail("many: the brief's tasks $noTask aren't on Today ($tasks)")
    }

    /** The Today rebuild, slice 2a: at 17:15 one evening card sits under Now (shut down, plan tomorrow), not three. */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun theEveningIsOneCardUnderNow() {
        show(Fill.ONE)
        if (compose.onAllNodesWithTag(EVENING_CARD_TAG).fetchSemanticsNodes().isEmpty()) fail("evening: no evening card at 17:15")
        ScreenShots.assertShows(compose, "evening", EveningCardRules.LABEL.uppercase())
        ScreenShots.assertShows(compose, "evening", EveningCardRules.SHUT_DOWN)
        ScreenShots.assertShows(compose, "evening", EveningCardRules.PLAN_TOMORROW)
        // Walk-through 2026-11-22 A1: Plan tomorrow read "nothing planned yet" (or the 10:00 planning meeting) while Tomorrow
        // and the bedside start Thursday with the gym at 07:00. It is the same Thursday (ShotLife).
        ScreenShots.assertShows(compose, "evening", "first 07:00")
        // Walk-through 2026-11-22 A22: the cover's Plan tomorrow read "Thu 22 Oct · nothing / planned yet"; its line breaks
        // at a dot where it wraps, never on one.
        val planLine = ScreenShots.texts(compose).map { os.meka.core.domain.DotBreak.plain(it) }.first { "first 07:00" in it && " · " in it }
        ScreenShots.assertNoDotEndingALine(compose, "evening", listOf(planLine))
        ScreenShots.assertNoDotStartingALine(compose, "evening", listOf(planLine))
        ScreenShots.assertNoLoneWords(compose, "evening", listOf(planLine))
        // Walk-through 2026-11-15, A15 (g3a 15): "Plan tomorrow · Thu 22 Oct · 1 event · first 1…" was cut on the cover;
        // each step's line wraps whole instead.
        ScreenShots.assertNothingCutUnder(compose, "evening", EVENING_CARD_TAG)
    }

    /**
     * Found and fixing week 6, A1 (g3a 5): the empty day said Thursday had nothing planned (every other state: the gym at
     * 07:00), and its now line read "Nothing else planned after 18:50" right above "17:30 Commute home".
     */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun theEmptyDaysTomorrowIsThursdayToo() {
        val core = show(Fill.EMPTY)
        // Found and fixing week 10, A7 (g11 8): the now line never reads "Only the commute home left / today".
        ScreenShots.assertNoLoneWords(compose, "empty", listOf(os.meka.core.domain.TimelineRules.ONLY_COMMUTE_LEFT))
        scrollUntilShown(EveningCardRules.PLAN_TOMORROW, 400f)
        ScreenShots.assertShows(compose, "empty", "first 07:00")
        if (shownText("nothing planned yet")) fail("empty: Plan tomorrow says Thursday has nothing planned")
        if (shownText(os.meka.core.domain.TimelineRules.NOTHING_ELSE_AFTER)) fail("empty: the now line names a time above the commute home")
        val now = core.today.value.timeline.rows.firstOrNull { it.kind == os.meka.core.domain.TimelineKind.NOW }?.detail
        if (core.today.value.timeline.rows.any { it.id == "c-home" } && now != os.meka.core.domain.TimelineRules.ONLY_COMMUTE_LEFT) {
            fail("empty: with only the commute home ahead the now line read \"$now\"")
        }
    }

    /**
     * Found and fixing week 8, A1 (g5a 3): the quiet day's NEXT tile said "18:30 · Swimming lesson" at 17:15 while its
     * timeline's next row was "17:30 Commute home", and the empty and fasting days said the commute. The tile names
     * whichever comes first on the timeline, here the commute home before the swim.
     */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun theQuietDaysNextTileIsTheCommuteBeforeTheSwim() {
        val core = show(Fill.ONE)
        val rows = core.today.value.timeline.rows
        val home = rows.firstOrNull { it.id == "c-home" }
        if (home == null) { fail("one: no commute home on the timeline"); return }
        val swim = rows.indexOfFirst { it.kind == os.meka.core.domain.TimelineKind.EVENT }
        if (swim in 0 until rows.indexOf(home)) fail("one: the fixture's swim comes before the commute home")
        val node = compose.onNodeWithTag("header-tile-next", useUnmergedTree = true).fetchSemanticsNode("one: no NEXT tile")
        val said = node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")
        val want = "Next: ${home.title} at ${home.time.substringBefore("–").trim()}."
        if (said != want) fail("one: the NEXT tile said \"$said\", the timeline's next row is \"$want\"")
    }

    /** The Today rebuild, slice 2b: TASKS · NEXT · MAIL under the greeting, with what the core says (no mail counted yet: two). */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun theHeaderTilesSayTheDayAtAGlance() {
        val core = show(Fill.MANY)
        val today = core.today.value
        if (compose.onAllNodesWithTag(os.meka.android.today.HEADER_TILES_TAG).fetchSemanticsNodes().isEmpty()) fail("tiles: no header tiles")
        val tiles = os.meka.core.domain.TodayHeaderRules.tilesFor(today)
        tiles.forEach { t ->
            val node = compose.onNodeWithTag("header-tile-${t.kind.name.lowercase()}", useUnmergedTree = true).fetchSemanticsNode("tiles: no ${t.kind} tile")
            val said = node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")
            if (said != t.spoken) fail("tiles: ${t.kind} said \"$said\", wanted \"${t.spoken}\"")
        }
    }

    /**
     * Walk-through 2026-11-15, A5: one task as Up next read "TASKS 0 · nothing planned" beside Shut down's "1 left"; many
     * read "1 of 5 done today" and "TODAY · 4 LEFT" beside "5 left". The tile counts what Shut down counts, and the
     * list's head says its rows are the ones after Up next.
     */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun oneTasksCountsAgreeWithShutDown() = countsAgreeWithShutDown(Fill.ONE)

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun manyTasksCountsAgreeWithShutDown() = countsAgreeWithShutDown(Fill.MANY)

    private fun countsAgreeWithShutDown(fill: Fill) {
        run {
            val core = show(fill)
            val today = core.today.value
            val left = core.shutdownView.value.left.size
            val tile = os.meka.core.domain.TodayHeaderRules.tilesFor(today).first()
            val all = left + today.doneToday.size
            if (tile.value != "${today.doneToday.size} of $all") fail("${fill.name}: TASKS says \"${tile.value}\" beside Shut down's $left left")
            val node = compose.onNodeWithTag("header-tile-tasks", useUnmergedTree = true).fetchSemanticsNode("${fill.name}: no tasks tile")
            val said = node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")
            if (said != tile.spoken) fail("${fill.name}: TASKS said \"$said\", wanted \"${tile.spoken}\"")
            if (fill == Fill.MANY) {
                val rows = today.timeline.anytime
                val head = EveningCardRules.head(rows, today.doneToday, today.upNext).label
                if (today.upNext != null && rows.none { it.id == today.upNext?.id } && !head.contains("${rows.size} more")) {
                    fail("many: head \"$head\" doesn't say its ${rows.size} rows come after Up next")
                }
                if (rows.size + 1 != left) fail("many: Up next and ${rows.size} rows, but Shut down says $left left")
            }
        }
    }

    /** The Today rebuild, slice 2b-2: a renewal due soon is a named tile under ALSO TODAY with its cancel-by day, not a bare figure. */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun alsoTodayNamesTheRenewal() {
        val core = show(Fill.ONE)
        runBlocking {
            val day = core.weekBoard.value.todayEpochDay
            core.addRenewal("Streaming app", os.meka.core.domain.ObligationKind.SUBSCRIPTION, day + 3, os.meka.core.domain.RenewalRepeat.MONTHLY, null, 2)
            core.tick()
        }
        settle()
        val tile = core.today.value.alsoToday.firstOrNull { it.kind == os.meka.core.domain.AlsoKind.RENEWAL }
            ?: throw AssertionError("also: no renewal tile in the core's Today")
        // (ShotLife's Thursday brings the water bill due tomorrow too, walk-through 2026-11-22 A1: either is a named tile.)
        if (tile.value !in listOf("Streaming app", ShotLife.WATER_BILL)) fail("also: renewal tile says \"${tile.value}\"")
        // Walk-through 2026-12-27, A8 (g11 5): the water bill is "Bill due" on Tomorrow, so it is a bill here too, never "renews".
        val wantKey = if (tile.value == ShotLife.WATER_BILL) os.meka.core.domain.AlsoTodayRules.BILL_DUE else "RENEWAL"
        if (tile.key != wantKey) fail("also: ${tile.value}'s tile is labelled \"${tile.key}\"")
        if (tile.value == ShotLife.WATER_BILL && tile.line.contains("renews")) fail("also: the water bill \"${tile.line}\"")
        scrollUntilShown(os.meka.core.domain.AlsoTodayRules.LABEL, 400f)
        ScreenShots.assertShows(compose, "also", os.meka.core.domain.AlsoTodayRules.LABEL)
        val node = compose.onNodeWithTag("also-tile-renewal", useUnmergedTree = true).fetchSemanticsNode("also: no renewal tile")
        val said = node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")
        if (said != tile.spoken) fail("also: renewal said \"$said\", wanted \"${tile.spoken}\"")
    }

    /** Works by hand (quality gate 3): the card opens the Fasting screen and back leaves it; End ends the fast with Undo. */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun fastingCardOpensTheScreenAndEndEndsTheFast() {
        val core = show(Fill.FASTING)
        compose.onNodeWithTag(FASTING_TODAY_TAG).performClick()
        settle()
        // A20 (2026-12-01): a page over Today closes with "Close", like the brief, never "‹ Today".
        ScreenShots.assertShows(compose, "card", os.meka.core.domain.BackLabelRules.CLOSE)
        if (shownText("‹ Today")) fail("the Fasting screen still says ‹ Today")
        ScreenShots.assertShows(compose, "card", "End fast")
        compose.onAllNodes(hasText(os.meka.core.domain.BackLabelRules.CLOSE) and hasClickAction(), useUnmergedTree = false)[0].performClick()
        settle()
        if (shownText("End fast")) fail("the Fasting screen didn't close")
        compose.onNodeWithTag("$FASTING_TODAY_TAG-end").performClick()
        awaitCore("End") { core.fastingView.value.current == null }
        if (compose.onAllNodesWithTag(FASTING_TODAY_TAG).fetchSemanticsNodes().isNotEmpty()) fail("the card stayed after End")
        ScreenShots.assertShows(compose, "end", FastingScreenRules.TODAY_ENDED)
        // Undo on the bar brings the same fast back, and its card.
        compose.onAllNodes(hasText("Undo"), useUnmergedTree = false)[0].performClick()
        awaitCore("Undo") { core.fastingView.value.current != null }
        if (compose.onAllNodesWithTag(FASTING_TODAY_TAG).fetchSemanticsNodes().isEmpty()) fail("Undo didn't bring the card back")
    }

    /**
     * Calmer Today, slice 1, works by hand (quality gate 3): Done today is folded by default into "1 done today ›"; a tap
     * opens it for the day ("· hide", written to the core so the Mac follows) and a second tap folds it again.
     */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun doneTodayFoldOpensAndClosesByHand() {
        val core = core()
        runBlocking {
            val id = core.addTask("Reply to Oakfield School")
            core.complete(id)
            core.tick()
        }
        compose.setContent {
            MekaTheme {
                val scope = rememberCoroutineScope()
                val choice by core.doneTodayChoice.collectAsState()
                val today by core.today.collectAsState()
                val line = DoneTodayRules.foldLine(today.doneToday, choice) ?: "no line"
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    DoneFoldLine(line, DoneTodayRules.foldLabel(today.doneToday, choice),
                        { scope.launch { core.setDoneTodayOpen(!choice.openToday) } },
                        Modifier.testTag("done-fold"))
                }
            }
        }
        compose.waitForIdle()
        ScreenShots.assertShows(compose, "folded", "1 done today ›")
        compose.onNodeWithTag("done-fold").performClick()
        awaitCore("Open") { core.doneTodayChoice.value.openToday }
        ScreenShots.assertShows(compose, "opened", "1 done today · hide")
        compose.onNodeWithTag("done-fold").performClick()
        awaitCore("Close") { !core.doneTodayChoice.value.openToday }
        ScreenShots.assertShows(compose, "closed", "1 done today ›")
    }

    /** The Today rebuild, slice 2b-2b: the daily receipt is one quiet grey line that says the detail and opens Activity. */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun theReceiptIsOneQuietLine() {
        val receipt = os.meka.core.domain.DailyReceipt("Navilife handled 63 things today", "52 changes · 9 reminders · 2 digests", 63)
        var opened = 0
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    os.meka.android.today.DailyReceiptLine(receipt, { opened++ })
                }
            }
        }
        compose.waitForIdle()
        val node = compose.onNodeWithTag(os.meka.android.today.DAILY_RECEIPT_TAG, useUnmergedTree = true).fetchSemanticsNode("receipt: no line")
        val said = node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")
        if (said != receipt.spoken) fail("receipt said \"$said\", wanted \"${receipt.spoken}\"")
        if (shownText("Navilife handled 63 things today")) fail("receipt: the old line still shows")
        compose.onNodeWithTag(os.meka.android.today.DAILY_RECEIPT_TAG).performClick()
        compose.waitForIdle()
        if (opened != 1) fail("receipt: a tap didn't open Activity")
    }

    /**
     * The Today rebuild, slice 2b-2b-2: meeting prep and a day stacking up are Also today tiles; a tap on the prep tile
     * unfolds who's coming under the row and a second tap folds it; the stacking-up tile's fix is tapped from its detail.
     */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun prepAndStackingUpUnfoldUnderTheRow() {
        val prep = os.meka.core.domain.MeetingPrep(
            eventId = "e1", startAtMs = 0L, headline = "Prep · Quote review at 14:00 · in 12 min",
            whoLine = "With Riley Hughes and Kim Green", people = emptyList(), lines = listOf("Riley Hughes · Last email Tue 13:02"),
            spoken = "Prep. Quote review at 14:00. In 12 min.",
        )
        val fix = os.meka.core.domain.PressureFix("t1", "Gym", 20_402L, "Move “Gym” to Sat", earlier = false)
        val pressure = os.meka.core.domain.DayPressure(20_401L, "Tomorrow", evening = false, items = emptyList(),
            line = "Tomorrow is stacking up: Trip form, Council tax and Gym", short = "s", spoken = "Tomorrow is stacking up.", fixes = listOf(fix))
        val tiles = os.meka.core.domain.AlsoTodayRules.withHeader(emptyList(), null, null, prep = prep, pressure = pressure)
        val fixed = mutableListOf<String>()
        compose.setContent {
            MekaTheme {
                var unfolded by remember { mutableStateOf<os.meka.core.domain.AlsoKind?>(null) }
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    os.meka.android.today.AlsoTodayRow(
                        tiles, onOpen = { t -> unfolded = if (unfolded == t.kind) null else t.kind }, opens = { true },
                        unfolded = unfolded,
                        detail = { k ->
                            when (k) {
                                os.meka.core.domain.AlsoKind.PREP -> os.meka.android.today.PrepDetail(prep)
                                os.meka.core.domain.AlsoKind.PRESSURE -> os.meka.android.today.PressureDetail(pressure) { fixed += it.taskId }
                                else -> Unit
                            }
                        },
                    )
                }
            }
        }
        compose.waitForIdle()
        ScreenShots.assertShows(compose, "also", "Quote review at 14:00")
        ScreenShots.assertShows(compose, "also", "Tomorrow")
        if (shownText("Riley Hughes · Last email Tue 13:02")) fail("prep: detail showed before a tap")
        compose.onNodeWithTag("also-tile-prep").performClick()
        compose.waitForIdle()
        ScreenShots.assertShows(compose, "prep", "Riley Hughes · Last email Tue 13:02")
        compose.onNodeWithTag("also-tile-prep").performClick()
        compose.waitForIdle()
        if (compose.onAllNodesWithTag(os.meka.android.today.ALSO_DETAIL_TAG).fetchSemanticsNodes().isNotEmpty()) fail("prep: a second tap didn't fold it")
        compose.onNodeWithTag("also-tile-pressure").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("also-fix-t1").performClick()
        compose.waitForIdle()
        if (fixed != listOf("t1")) fail("pressure: the fix wasn't tapped ($fixed)")
    }

    /** Meka 2026-11-11 07:30: the Trains tile stays in Also today and its tap unfolds the train details. */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun theTrainsTileUnfoldsTheTrainDetails() {
        val line = os.meka.core.domain.RouteLine("South Rail · 07:12 on time · 07:24 5 min late", lit = true, spoken = "Trains: South Rail")
        val row = { t: String, st: String, bad: Boolean -> os.meka.core.domain.TrainDetailRow(t, st, "platform 3", "arrives 07:41", bad) }
        val detail = os.meka.core.domain.TrainDetail(
            title = "South Rail · Oakfield to Oakfield Junction", status = "minor delays", leaveBy = "Leave by 07:02 for the 07:12",
            rows = listOf(row("07:12", "on time", false), row("07:24", "5 min late", true)), noTrains = null,
            change = "Change at Oakfield Junction for Metro line · good service", fallback = "Or North Rail to Riverside · good service",
            fallbackRows = emptyList(), checked = "Live · checked 07:05", lit = true, spoken = "South Rail.",
        )
        val tiles = os.meka.core.domain.AlsoTodayRules.withHeader(emptyList(), line, null)
        compose.setContent {
            MekaTheme {
                var unfolded by remember { mutableStateOf<os.meka.core.domain.AlsoKind?>(null) }
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    os.meka.android.today.AlsoTodayRow(
                        tiles, onOpen = { t -> unfolded = if (unfolded == t.kind) null else t.kind }, opens = { true },
                        unfolded = unfolded,
                        detail = { k -> if (k == os.meka.core.domain.AlsoKind.TRAINS) os.meka.android.today.TrainsDetail(detail) },
                    )
                }
            }
        }
        compose.waitForIdle()
        if (compose.onAllNodesWithTag(os.meka.android.today.TRAINS_DETAIL_TAG).fetchSemanticsNodes().isNotEmpty()) fail("trains: details showed before a tap")
        compose.onNodeWithTag("also-tile-trains").performClick()
        compose.waitForIdle()
        if (compose.onAllNodesWithTag(os.meka.android.today.TRAINS_DETAIL_TAG).fetchSemanticsNodes().isEmpty()) fail("trains: the tap didn't unfold the details")
        ScreenShots.assertShows(compose, "trains", "Change at Oakfield Junction for Metro line · good service")
        compose.onNodeWithTag("also-tile-trains").performClick()
        compose.waitForIdle()
        if (compose.onAllNodesWithTag(os.meka.android.today.ALSO_DETAIL_TAG).fetchSemanticsNodes().isNotEmpty()) fail("trains: a second tap didn't fold it")
    }

    /** Meka 2026-11-11: no Also today tile is a dead end; the PARCELS tile unfolds every parcel (core ParcelRules.detail). */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun theParcelsTileUnfoldsTheParcels() {
        val today = 20_400L
        val parcels = listOf(
            os.meka.core.domain.Parcel("a", "Mail", os.meka.core.domain.ParcelState.OUT_FOR_DELIVERY, today, "10:15–11:15", "Evri", "Shop One", 0L),
            os.meka.core.domain.Parcel("b", "Mail", os.meka.core.domain.ParcelState.COMING, today - 1, null, "DPD", "Shop Two", 0L),
        )
        val line = os.meka.core.domain.ParcelRules.todayLine(parcels, today)!!
        val detail = os.meka.core.domain.ParcelRules.detail(parcels, today)!!
        val tiles = listOf(os.meka.core.domain.AlsoTodayRules.split(os.meka.core.domain.AlsoKind.PARCELS, line.text, line.spoken, line.lit))
        compose.setContent {
            MekaTheme {
                var unfolded by remember { mutableStateOf<os.meka.core.domain.AlsoKind?>(null) }
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    os.meka.android.today.AlsoTodayRow(
                        tiles, onOpen = { t -> unfolded = if (unfolded == t.kind) null else t.kind }, opens = { true },
                        unfolded = unfolded,
                        detail = { k -> if (k == os.meka.core.domain.AlsoKind.PARCELS) os.meka.android.today.ParcelsDetail(detail) },
                    )
                }
            }
        }
        compose.waitForIdle()
        if (compose.onAllNodesWithTag(os.meka.android.today.PARCELS_DETAIL_TAG).fetchSemanticsNodes().isNotEmpty()) fail("parcels: details showed before a tap")
        compose.onNodeWithTag("also-tile-parcels").performClick()
        compose.waitForIdle()
        if (compose.onAllNodesWithTag(os.meka.android.today.PARCELS_DETAIL_TAG).fetchSemanticsNodes().isEmpty()) fail("parcels: the tap didn't unfold them")
        ScreenShots.assertShows(compose, "parcels", "Due yesterday · not delivered yet")
    }

    /**
     * Week 9 A13 (walk-through 2026-12-20, g09 7): a clash mark too long for its row wrapped as "Clashes with work and the
     * commute / · home about 18:50". On Today and the Calendar's agenda it wraps at its dot and drops it.
     */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun aClashMarkWrapsAtItsDot() {
        val mark = "Clashes with work and the commute · home about 18:50"
        val event = os.meka.core.domain.TimelineRow("e-1", os.meka.core.domain.TimelineKind.EVENT, "17:00–17:45", "Call with Priya", "Phone",
            null, null, false, 0, clash = mark)
        compose.setContent {
            MekaTheme {
                androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    androidx.compose.foundation.layout.Box(Modifier.width(230.dp)) { os.meka.android.today.TimelineEventRow(event, past = false) }
                }
            }
        }
        compose.waitForIdle()
        ScreenShots.assertShows(compose, "clash-mark", mark)
        ScreenShots.assertNoDotStartingALine(compose, "clash-mark", listOf(mark))
        ScreenShots.assertNoDotEndingALine(compose, "clash-mark", listOf(mark))
        val laid = compose.onAllNodes(ScreenShots.laidText(mark), useUnmergedTree = true).fetchSemanticsNodes()
        if (laid.none { n -> n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text).orEmpty().any { it.text.contains(os.meka.core.domain.DotBreak.BREAK) } })
            fail("clash-mark: \"$mark\" isn't laid at its dot in a narrow row")
    }

    /**
     * Today regression 3 (Meka 2026-11-11 06:40: "don't like the oval outline and also the black box"): inside the
     * Schedule card work and the commute are one dim line ("Work · Now · until 17:30"), not the outlined band; outside the
     * card (the Calendar) the band stays.
     */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun theScheduleCardsWorkRowIsOneDimLine() {
        val tag = os.meka.android.today.SCHEDULE_BACKGROUND_TAG
        val work = os.meka.core.domain.TimelineRow("w-540", os.meka.core.domain.TimelineKind.WORK, "09:00–17:30", "Work", "Now · until 17:30", null, null, true, 0)
        val commute = os.meka.core.domain.TimelineRow("c-home", os.meka.core.domain.TimelineKind.COMMUTE, "17:30", "Commute home", "Home about 18:50", null, null, false, 0)
        val event = os.meka.core.domain.TimelineRow("e-1", os.meka.core.domain.TimelineKind.EVENT, "18:00–19:00", "Training", "Oakfield Park", null, null, false, 0)
        var card by mutableStateOf(true)
        compose.setContent {
            MekaTheme {
                androidx.compose.runtime.CompositionLocalProvider(os.meka.android.today.LocalScheduleCard provides card) {
                    androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                        os.meka.android.today.WorkTimelineRow(work)
                        os.meka.android.today.TimelineEventRow(event, past = false)
                        os.meka.android.today.CommuteTimelineRow(commute)
                    }
                }
            }
        }
        compose.waitForIdle()
        if (compose.onAllNodesWithTag(tag).fetchSemanticsNodes().size != 2) fail("schedule: work and the commute aren't one line each in the card")
        ScreenShots.assertShows(compose, "schedule-card-rows", "Work · Now · until 17:30")
        card = false
        compose.waitForIdle()
        if (compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()) fail("schedule: the Calendar lost its work band")
    }

    /**
     * Meka 2026-11-09 08:09 (b, f): the Sunday study check-in is Also today's STUDY WEEK tile, which unfolds the
     * check-in under the row (Looks good folds it away); Monday's review is a REVIEW tile that opens Review.
     */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun studyWeekAndReviewAreTiles() {
        val c = os.meka.core.domain.StudyCheckin(
            key = os.meka.core.domain.StudyCheckinRules.key(20_400L), headline = os.meka.core.domain.StudyCheckinRules.HEADLINE,
            sub = "Mon 2 Nov – Sun 8 Nov", obi = "Pick when you can study next week.", spoken = "Your study week.",
            rows = listOf(os.meka.core.domain.StudyCheckinRow("c1", "Data analytics", "This week · nothing ticked", null, false,
                "Next week · no sessions yet · pick when you can study", "Data analytics.")),
        )
        val review = os.meka.core.domain.ReviewCard(offered = true, weekStart = 20_393L, offset = -1, reviewed = false,
            title = "Review last week", line = "12 done · 2 still open")
        val tiles = os.meka.core.domain.AlsoTodayRules.withHeader(emptyList(), null, null, checkin = c, review = review)
        var seen = 0
        var reviewed = 0
        compose.setContent {
            MekaTheme {
                var unfolded by remember { mutableStateOf<os.meka.core.domain.AlsoKind?>(null) }
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    os.meka.android.today.AlsoTodayRow(
                        tiles, opens = { true },
                        onOpen = { t ->
                            if (t.kind == os.meka.core.domain.AlsoKind.REVIEW) reviewed++
                            else unfolded = if (unfolded == t.kind) null else t.kind
                        },
                        unfolded = unfolded,
                        detail = { k ->
                            if (k == os.meka.core.domain.AlsoKind.STUDY_WEEK) {
                                os.meka.android.today.StudyCheckinCard(c, Modifier, onLooksGood = { seen++; unfolded = null }, onChange = {})
                            }
                        },
                    )
                }
            }
        }
        compose.waitForIdle()
        ScreenShots.assertShows(compose, "also", "0 of 1 course")
        ScreenShots.assertShows(compose, "also", "Review last week")
        if (shownText("Data analytics")) fail("study week: the check-in showed before a tap")
        compose.onNodeWithTag("also-tile-study_week").performClick()
        compose.waitForIdle()
        ScreenShots.assertShows(compose, "checkin", "Data analytics")
        compose.onNodeWithTag("today-study-checkin-ok").performClick()
        compose.waitForIdle()
        if (seen != 1) fail("study week: Looks good wasn't tapped")
        if (compose.onAllNodesWithTag(os.meka.android.today.ALSO_DETAIL_TAG).fetchSemanticsNodes().isNotEmpty()) fail("study week: Looks good didn't fold it")
        compose.onNodeWithTag("also-tile-review").performClick()
        compose.waitForIdle()
        if (reviewed != 1) fail("review: a tap didn't open Review")
    }

    /**
     * Meka 2026-11-09 08:09 (a): Search and Plan my day leave the header's gold links for one ⋯ beside the weather chip,
     * which opens them as a menu.
     */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun searchAndPlanMyDayAreUnderTheHeadersMore() {
        var searched = 0
        var planned = 0
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    os.meka.android.today.HeaderMoreMenu(openSearch = { searched++ }, openPlan = { planned++ })
                }
            }
        }
        compose.waitForIdle()
        if (shownText("Plan my day")) fail("more: the menu showed before a tap")
        compose.onNodeWithTag(os.meka.android.today.HEADER_MORE_TAG).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("${os.meka.android.today.HEADER_MORE_TAG}-plan").performClick()
        compose.waitForIdle()
        if (planned != 1) fail("more: Plan my day wasn't opened")
        compose.onNodeWithTag(os.meka.android.today.HEADER_MORE_TAG).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("${os.meka.android.today.HEADER_MORE_TAG}-search").performClick()
        compose.waitForIdle()
        if (searched != 1) fail("more: Search wasn't opened")
    }

    /**
     * Meka 2026-11-09 19:16: the app closed when he tapped "Day list ›" on Today in the evening. Today on the Fold
     * (folded and open), with the evening card up and tasks under it: Day list › opens the Day list without a crash, and
     * so does "+ Add tasks for today".
     */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun dayListOpensFromTodayFolded() = opensDayList()

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun dayListOpensFromTodayOpen() = opensDayList()

    private fun opensDayList() {
        show(Fill.MANY)
        val link = os.meka.core.domain.DayListRules.LINK
        scrollUntilShown(link, 400f)
        val taps = compose.onAllNodes(hasText(link, substring = true) and hasClickAction(), useUnmergedTree = true)
        if (taps.fetchSemanticsNodes().isEmpty()) fail("Today: no Day list › to tap")
        taps[0].performSemanticsAction(SemanticsActions.OnClick)
        repeat(5) { settle() }
        if (!shownText(os.meka.core.domain.DayListRules.PASTE)) fail("Day list ›: the Day list didn't open")
    }

    /**
     * After Navilife closes on its own, the next open shows "Navilife closed unexpectedly at …" with "Copy what went
     * wrong": a tap puts the error on the clipboard and clears the note; Dismiss clears it too.
     */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun aCrashLeavesALineToCopy() {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        os.meka.android.today.CrashNote.write(context, "main", IllegalArgumentException("Key \"r-t1\" was already used"), System.currentTimeMillis())
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    os.meka.android.today.CrashNoteLine()
                }
            }
        }
        compose.waitForIdle()
        if (!shownText("Navilife closed unexpectedly at")) fail("crash: no line")
        compose.onNodeWithTag("${os.meka.android.today.CRASH_NOTE_TAG}-copy").performClick()
        compose.waitForIdle()
        val clip = context.getSystemService(android.content.ClipboardManager::class.java).primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        if (!clip.contains("was already used") || !clip.contains("IllegalArgumentException")) fail("crash: the copy was \"$clip\"")
        if (os.meka.android.today.CrashNote.read(context) != null) fail("crash: Copy didn't clear the note")
        if (!shownText(os.meka.android.today.CrashNote.COPIED)) fail("crash: Copy didn't say it copied")
        compose.onNodeWithTag("${os.meka.android.today.CRASH_NOTE_TAG}-dismiss").performClick()
        compose.waitForIdle()
        if (shownText("Navilife closed unexpectedly")) fail("crash: Dismiss didn't fold the line away")
    }

    /** Scrolls Today's list by [stepPx] at a time (the clock driven by hand: the orb's animations never idle) until [text] shows. */
    private fun scrollUntilShown(text: String, stepPx: Float) {
        repeat(40) {
            if (shownText(text)) return
            compose.onNodeWithTag(TODAY_LIST_TAG).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, stepPx) }
            settle()
        }
    }

    private fun settle() {
        compose.mainClock.advanceTimeBy(SETTLE_MS)
        compose.waitForIdle()
    }

    /** A command runs on the core's own thread, off the paused test clock: wait for it in real time (up to 3 s). */
    private fun awaitCore(what: String, done: () -> Boolean) {
        var waited = 0
        while (!done() && waited < 3_000) {
            Thread.sleep(20)
            waited += 20
            compose.mainClock.advanceTimeBy(16)
        }
        if (!done()) fail("$what: the core never did it")
        settle()
    }
}
