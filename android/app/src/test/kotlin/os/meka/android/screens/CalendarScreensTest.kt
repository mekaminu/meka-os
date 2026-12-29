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
import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.test.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.Shadows
import org.robolectric.annotation.GraphicsMode
import os.meka.android.calendar.AGENDA_COLUMN_MAX
import os.meka.android.calendar.AGENDA_COLUMN_TAG
import os.meka.android.calendar.AGENDA_LIST_TAG
import os.meka.android.calendar.CalendarRoute
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.core.domain.EntityTypes
import os.meka.core.domain.EventFields
import os.meka.core.domain.MekaSchema
import os.meka.core.domain.WeekBoardRules
import os.meka.core.facade.MekaCore
import os.meka.core.sync.HlcClock
import os.meka.core.sync.InMemoryReplicaStore
import os.meka.core.sync.Replica
import os.meka.core.sync.ReplicaStore
import os.meka.core.sync.fv
import kotlin.random.Random

/**
 * The quality gate, slice 8 (build plan: "the same shots for every other screen, Calendar's Agenda next"): the Calendar
 * tab's Agenda on the Fold's cover and inner screens, with nothing on, with one event and with a full week (an event
 * running now, one already over, a long title, a place, an all-day day off, a planned task, two calendars), Dark and
 * Light. Saved under `calendar/` (the `fold-screens` artifact, then the `screens` branch's docs/screens/fold/calendar/)
 * and read for nonsense on screen, cut lines and words broken in two. Events are written into the replica as the
 * server's calendar mirror would write them. Invented data only (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class CalendarScreensTest {
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val london = TimeZone.of("Europe/London")
    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London

    private fun at(day: Int, h: Int, m: Int = 0) = LocalDateTime(2026, 10, day, h, m).toInstant(london).toEpochMilliseconds()

    /** UTC midnight of 2026-10-[day], as the mirror writes an all-day event's bounds. */
    private fun utcMidnight(day: Int) = LocalDateTime(2026, 10, day, 0, 0).toInstant(TimeZone.UTC).toEpochMilliseconds()

    private companion object { const val SETTLE_MS = 3_000L }

    private enum class Fill { EMPTY, ONE, MANY }

    private val longTitle = ShotLife.PLANNING.title

    private fun titles(fill: Fill): List<String> = when (fill) {
        Fill.EMPTY -> emptyList()
        Fill.ONE -> listOf("Swimming lesson", ShotLife.HAIRCUT.title)
        Fill.MANY -> listOf("Call with Priya", "Swimming lesson", longTitle)
    }

    /** Writes the events into [store] as the server's calendar mirror does, before the core opens it. */
    private fun seed(store: ReplicaStore, fill: Fill, hand: Boolean = false) {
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
        fun weekEvent(e: ShotLife.WeekEvent) =
            if (e.allDay) event(e.id, e.title, utcMidnight(e.day), utcMidnight(e.day + 1), e.calendar, e.place, allDay = true)
            else event(e.id, e.title, at(e.day, e.startMin / 60, e.startMin % 60), at(e.day, e.endMin / 60, e.endMin % 60), e.calendar, e.place)
        if (fill == Fill.ONE) {
            // Week 10, A8 (g09 2): the same two events as Calendars' "one" shots, so both say "2 events".
            ShotLife.CALENDAR_ONE.forEach(::weekEvent)
            return
        }
        weekEvent(ShotLife.SWIM)
        // The shots' one week (ShotLife, walk-through A8): the planning meeting on Wednesday morning as the brief and the
        // bedside have it (it was on Thursday here), Thursday's parents' evening as the bedside has it.
        // Walk-through 2026-12-06, A1 (g4a 2): Wednesday as Today, the brief and the Day list have it, the book fair all
        // day and the dinner with Grandma Rose too (it ended at the swim here, with "7 events" short by two). Week 8, A1
        // (g4a 6): the same nine as the Calendars shot's Google account ([ShotLife.CALENDAR_WEEK]).
        ShotLife.CALENDAR_WEEK.drop(1).forEach(::weekEvent)
        if (!hand) return
        // Works by hand: four all-day things on Friday, so "+1 more" shows under the first three; the same as Calendars'
        // by-hand shot (week 10, A8 g09 3).
        ShotLife.HAND_FRIDAY.forEach(::weekEvent)
    }

    private fun shoot(
        name: String, fill: Fill, theme: ThemeChoice = ThemeChoice.DARK, hand: Boolean = false,
        mode: os.meka.core.domain.CalendarMode = os.meka.core.domain.CalendarMode.AGENDA,
    ): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        val store = InMemoryReplicaStore()
        seed(store, fill, hand)
        val core = MekaCore(
            householdId = "hh", deviceId = "android", store = store, transport = null,
            secureRandom = Random(13), timeZone = { london }, nowMs = { now },
        )
        context.useCoreForScreens(core)
        // The first-time swipe hint has played, so the Agenda isn't shot with a row mid-nudge (walk-through A11).
        os.meka.android.calendar.SwipeHint.markShown(context)
        runBlocking {
            core.tick()
            // Walk-through 2026-11-22 A1 (g4a 1): the window cleaner sat on Thursday here while Today has it on Wednesday
            // and the Day list's Thursday is ShotLife's; it is Wednesday's at 12:00, and Thursday gets ShotLife's tasks.
            if (fill == Fill.MANY) {
                core.schedule(core.addTask("Pay the window cleaner"), at(21, 12, 0))
                ShotLife.addThursday(core, core.weekBoard.value.todayEpochDay + 1)
            }
            core.tick()
            // Works by hand: one event hidden from my day, so the day's foot has a Show to tap.
            if (hand) {
                // Thursday's parents' evening (Wednesday's planning meeting is over by 17:15, so it isn't a row to hide).
                val hidden = ShotLife.PARENTS_EVENING.title
                val ev = core.calendarView.value.sections.flatMap { it.rows }.firstOrNull { it.title == hidden }?.event
                    ?: fail("$name: no \"$hidden\" to hide")
                core.hideEvent(ev.id)
                // Week 10, A8 (g09 3): the Kids calendar as Calendars' by-hand shot renames it, so the key reads the same.
                val kids = core.calendarsOnToday.value.firstOrNull { it.label == "Kids" } ?: fail("$name: no Kids calendar to rename")
                core.renameCalendar(kids.key, ShotLife.KIDS_RENAMED)
                core.tick()
            }
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    // The Agenda's shots: Week is Calendar's first view since 2026-11-10 (CalendarWeekScreensTest).
                    CalendarRoute(core, initialMode = mode)
                }
            }
        }
        compose.mainClock.advanceTimeBy(SETTLE_MS)
        compose.waitForIdle()
        // Shot first, so a failing screen is still in the `fold-screens` artifact to look at.
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("calendar", name))
        ScreenShots.assertSensible(compose, name)
        if (mode == os.meka.core.domain.CalendarMode.WEEK) return core
        ScreenShots.assertReadable(compose, name, titles(fill), mustShow = false)
        ScreenShots.assertNoBrokenWords(compose, name)
        // Walk-through 2026-12-01 A21: every pill, row, link and glyph on the Agenda takes a whole 48 dp tap.
        // The week strip's eight day cells sit edge to edge across the cover (about 37 wide, 59 tall): together they fill
        // the strip, so a thumb anywhere on it lands on a day. They are the one narrow-but-tall target allowed here.
        val days = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes()
            .mapNotNull { it.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() }
            .filter { d -> WEEKDAYS.any { d.startsWith("$it ") } }.toSet()
        ScreenShots.assertWholeTargets(compose, name, narrowOk = days, everyTap = true)
        // Walk-through 2026-11-15, A15 (g4a 14): the Agenda's "Quarterly planning with the / design and engineering / leads".
        ScreenShots.assertNoLoneWords(compose, name, titles(fill))
        // Walk-through 2026-12-01, A20 (g4a 13): "… with / the design / and engineering leads" broke early.
        ScreenShots.assertNoEarlyBreaks(compose, name, titles(fill))
        // Found and fixing week 9, A5 (g07 8): "… with / the design / and engineering leads" still left a short middle line.
        ScreenShots.assertNoShortMiddleLine(compose, name, titles(fill))
        ScreenShots.assertShows(compose, name, "Calendar")
        ScreenShots.assertShows(compose, name, "Today")
        // Walk-through 2026-11-15 A17 (g4a 18): the open Fold's Agenda was the cover's layout stretched; it is never
        // wider than Goals', Study's and Habits' column and sits centred (folded it is the screen's width).
        val column = compose.onNodeWithTag(AGENDA_COLUMN_TAG).getUnclippedBoundsInRoot()
        val screen = compose.onNodeWithTag("screen").getUnclippedBoundsInRoot()
        if (column.right - column.left > AGENDA_COLUMN_MAX + 1.dp) fail("$name: the Agenda runs ${column.right - column.left} wide")
        if (abs(((column.left - screen.left) - (screen.right - column.right)).value) > 2f) fail("$name: the Agenda isn't centred")
        if (name.startsWith("inner") && screen.right - screen.left <= AGENDA_COLUMN_MAX) fail("$name: the inner shot isn't wider than the column")
        val today = core.calendarView.value.sections.first()
        when (fill) {
            // Nothing on: today says so in words, never a bare heading.
            Fill.EMPTY -> {
                today.emptyLine?.let { ScreenShots.assertShows(compose, name, it) }
                // Found and fixing week 9, A8 (g07 9): no calendar behind the tab, so one card with the way in, and the
                // summary doesn't say it a second time.
                ScreenShots.assertShows(compose, name, os.meka.core.domain.CalendarNoneRules.CONNECT)
                if (shows(hasText(core.calendarView.value.summary))) fail("$name: the summary repeats the no-calendar card")
                // Week 10, A10 (g09 7): Today, Tomorrow and one quiet stretch, not a column of day headings.
                val kinds = core.calendarView.value.sections.map { it.kind }
                if (kinds.size > 3 || kinds.drop(2).any { it != os.meka.core.domain.AgendaKind.FREE }) fail("$name: the empty Agenda has ${kinds.size} sections: $kinds")
            }
            Fill.ONE -> {
                ScreenShots.assertShows(compose, name, "Swimming lesson")
                // Week 10, A8 (g09 2): the count and key Calendars' "one" shots give for the same two events.
                val said = "${ShotLife.CALENDAR_ONE.size} events in the next 30 days"
                if (core.calendarView.value.summary != said) fail("$name: says \"${core.calendarView.value.summary}\", Calendars \"$said\"")
                val key = core.calendarView.value.legend.map { it.label }
                if (key != listOf("Kids", "Personal")) fail("$name: the key is $key, not Kids and Personal")
                if (shows(hasText(os.meka.core.domain.CalendarNoneRules.CONNECT))) fail("$name: a connected calendar still offers Connect")
            }
            Fill.MANY -> {
                ScreenShots.assertShows(compose, name, "Swimming lesson")
                ScreenShots.assertShows(compose, name, "Call with Priya")
                if (name.startsWith("cover")) assertEventRowsTouch(name)
                // Walk-through 2026-12-01, A1 (g4a 1): the Week grid's Thursday has "Ring the school…" (no time); so
                // does the Agenda's, after its timed rows.
                val tomorrow = core.calendarView.value.sections[1].rows.map { it.title }
                if (tomorrow.lastOrNull() != ShotLife.RING_SCHOOL) fail("$name: the Agenda's Thursday is $tomorrow, not ending with \"${ShotLife.RING_SCHOOL}\"")
                // Walk-through 2026-12-01, A2 (g4a 2): the 12:00 window cleaner came after the ended 13:45 Dentist; what's
                // behind him today runs in time order, the task among it, dimmed and "Not done yet".
                val behind = today.ended
                if (behind.none { it.title == ShotLife.WINDOW_CLEANER }) fail("$name: the passed 12:00 task isn't with what has ended: ${behind.map { it.title }}")
                val starts = behind.map { it.time.take(5) }
                if (starts != starts.sorted()) fail("$name: what has ended today isn't in time order: $starts")
                ScreenShots.assertShows(compose, name, os.meka.core.domain.CalendarAgenda.NOT_DONE_YET)
            }
        }
        return core
    }

    /**
     * Works by hand (quality gate (3), first piece; build plan: redo the reverted Agenda slice one piece per push): every
     * event row on screen, even a one-line one with no place, answers a 48 dp touch. Read only, no taps or scrolling.
     */
    private fun assertEventRowsTouch(name: String) {
        val small = listOf("Dentist", "Call with Priya", "Swimming lesson").flatMap { title ->
            compose.onAllNodes(hasClickAction() and hasText(title, substring = true)).fetchSemanticsNodes()
                .filter { it.size.height / compose.density.density < 47.5f }
                .map { "\"$title\" ${(it.size.height / compose.density.density).toInt()} dp" }
        }
        if (small.isNotEmpty()) fail("$name: event rows under 48 dp to tap:\n" + small.joinToString("\n") { "- $it" })
    }


    /** Waits (core thread, looper and frames by turns) until [done] holds, then lets the screen settle. */
    private fun until(done: () -> Boolean) {
        repeat(40) {
            if (done()) return@repeat
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
        }
        repeat(30) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
    }

    private fun shows(m: SemanticsMatcher) = compose.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()

    /** Every button and tab drawn answers a 48 dp touch. */
    private fun assertTouchTargets(name: String) {
        val tappable = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button) or
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
        val small = compose.onAllNodes(hasClickAction() and tappable)
            .fetchSemanticsNodes()
            .filter { it.size.height / compose.density.density < 47.5f }
            .map { n ->
                val label = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
                    ?: n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: "?"
                "\"$label\" ${(n.size.height / compose.density.density).toInt()} dp"
            }
        if (small.isNotEmpty()) fail("$name: buttons under 48 dp to tap:\n" + small.joinToString("\n") { "- $it" })
    }

    /**
     * Scrolls the Agenda's own list (never the week strip) until a node matching [m] is composed, then returns the
     * matches (failing with [what] if none). Not performScrollToNode: with the test's clock paused a lazy list's animated
     * scroll never lands and performScrollToNode asks again for ever (CI run 1467's HangWatch stack, Car; agendaByHand
     * hung the same way in run 1461). Each step asks for 60 % of the list's height and runs the clock; at most 20 steps
     * down, then 40 up, so it always ends.
     */
    private fun reach(name: String, m: SemanticsMatcher, what: String): SemanticsNodeInteractionCollection {
        val list = compose.onNodeWithTag(AGENDA_LIST_TAG)
        val step = list.fetchSemanticsNode().size.height * 0.6f
        for (dy in List(20) { step } + List(40) { -step }) {
            if (shows(m)) break
            list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, dy) }
            compose.mainClock.advanceTimeBy(1_000)
        }
        until { shows(m) }
        if (!shows(m)) fail("$name: no $what")
        return compose.onAllNodes(m)
    }

    /**
     * Works by hand (quality gate (3)): on the Agenda with a full week, a day off with four all-day things and one event
     * hidden from my day, every button and tab answers a 48 dp touch (the Agenda · Board switch included); "+1 more"
     * unfolds the fourth all-day thing; Show brings the hidden event back; a day pill lights its day; an event opens its
     * detail and Close shuts it; Board switches the view. Under HangWatch, and every scroll is bounded.
     */
    private fun agendaByHand(core: MekaCore) {
        val name = "calendar-by-hand"
        // Week 10, A8 (g09 3): the count Calendars' by-hand shot gives for the same events (the hidden one counted and
        // said), and the key with Kids as Calendars renamed it.
        val said = "${ShotLife.CALENDAR_WEEK.size + ShotLife.HAND_FRIDAY.size} events in the next 30 days · 1 hidden"
        if (core.calendarView.value.summary != said) fail("$name: says \"${core.calendarView.value.summary}\", not \"$said\"")
        val key = core.calendarView.value.legend.map { it.label }
        if (ShotLife.KIDS_RENAMED !in key || "Kids" in key) fail("$name: the key is $key, not with Kids renamed ${ShotLife.KIDS_RENAMED}")
        assertTouchTargets(name)

        // "+1 more" under Friday's all-day rows.
        reach(name, hasText("+1 more") and hasClickAction(), "\"+1 more\"")[0].performSemanticsAction(SemanticsActions.OnClick)
        until { !shows(hasText("+1 more")) }
        if (shows(hasText("+1 more"))) fail("$name: \"+1 more\" didn't unfold")
        listOf("Inset day", "Cake sale", "Mufti day", "Bin day").forEach { reach(name, hasText(it), "\"$it\" after +1 more") }
        assertTouchTargets(name)

        // Show on the hidden event. Week 9 A15 (g07 10): it is marked and in ink, never gold; the Calendar's gold is its now mark.
        val show = reach(name, hasText("Show") and hasClickAction(), "Show on the hidden event")
        val inkShow = hasText("Show") and SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, false)
        if (compose.onAllNodes(inkShow, useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) fail("$name: Show isn't marked as ink")
        if (compose.onAllNodes(SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) fail("$name: something marked gold on the Calendar")
        show[0].performSemanticsAction(SemanticsActions.OnClick)
        until { core.calendarView.value.sections.all { it.hidden.isEmpty() } }
        if (core.calendarView.value.sections.any { it.hidden.isNotEmpty() }) fail("$name: Show left the event hidden")

        // A day pill (in the week strip above the list) lights its day.
        val week = core.calendarView.value.weeks.first()
        val day = week.days.firstOrNull { it.sectionId != null && !it.isToday } ?: fail("$name: no other day to tap")
        val pill = hasContentDescription(day.accessibilityLabel) and hasClickAction()
        until { shows(pill) }
        if (!shows(pill)) fail("$name: no pill for ${day.accessibilityLabel}")
        compose.onAllNodes(pill)[0].performSemanticsAction(SemanticsActions.OnClick)
        val lit = pill and SemanticsMatcher.expectValue(SemanticsProperties.Selected, true)
        until { shows(lit) }
        if (!shows(lit)) fail("$name: tapping ${day.accessibilityLabel} didn't light it")

        // An event opens its detail; Close shuts it.
        reach(name, hasText("Swimming lesson") and hasClickAction(), "Swimming lesson to tap")[0].performSemanticsAction(SemanticsActions.OnClick)
        val close = hasText("Close") and hasClickAction()
        until { shows(close) }
        if (!shows(close)) fail("$name: tapping Swimming lesson opened nothing")
        assertTouchTargets(name)
        compose.onAllNodes(close)[0].performSemanticsAction(SemanticsActions.OnClick)
        until { !shows(close) }
        if (shows(close)) fail("$name: Close left the detail open")

        // Board switches the view (the Agenda's own list goes with it).
        val board = hasText(WeekBoardRules.VIEW_BOARD) and hasClickAction()
        until { shows(board) }
        if (!shows(board)) fail("$name: no Board switch")
        compose.onAllNodes(board)[0].performSemanticsAction(SemanticsActions.OnClick)
        val agenda = androidx.compose.ui.test.hasTestTag(AGENDA_LIST_TAG)
        until { !shows(agenda) }
        if (shows(agenda)) fail("$name: Board left the Agenda showing")
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun agendaByHand() { agendaByHand(shoot("cover-dark-by-hand", Fill.MANY, hand = true)) }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverEmpty() { shoot("cover-dark-empty", Fill.EMPTY) }

    /**
     * Found and fixing week 9, A8 (g07 9): with no calendar, Week (the first view) carries the card too, and its
     * Connect a calendar opens Calendars over the tab; shot with the page up.
     */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun weekEmptyConnects() {
        val name = "week-cover-dark-empty"
        shoot(name, Fill.EMPTY, mode = os.meka.core.domain.CalendarMode.WEEK)
        val connect = hasText(os.meka.core.domain.CalendarNoneRules.CONNECT) and hasClickAction()
        until { shows(connect) }
        if (!shows(connect)) fail("$name: no Connect a calendar on the empty Week")
        ScreenShots.assertShows(compose, name, os.meka.core.domain.CalendarsPageRules.EMPTY_LINE)
        compose.onAllNodes(connect)[0].performSemanticsAction(SemanticsActions.OnClick)
        val page = hasText(os.meka.core.domain.CalendarsPageRules.TITLE)
        until { shows(page) }
        if (!shows(page)) fail("$name: Connect a calendar didn't open Calendars")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("calendar", "$name-connect"))
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverOne() { shoot("cover-dark-one", Fill.ONE) }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverMany() { shoot("cover-dark-many", Fill.MANY); assertInfo("cover-dark-info") }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverManyLight() { shoot("cover-light-many", Fill.MANY, ThemeChoice.LIGHT) }

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerEmpty() { shoot("inner-dark-empty", Fill.EMPTY) }

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerOne() { shoot("inner-dark-one", Fill.ONE) }

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerMany() { shoot("inner-dark-many", Fill.MANY) }

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerManyLight() { shoot("inner-light-many", Fill.MANY, ThemeChoice.LIGHT) }

    // ---- Calendar → Week, Option A (approved 2026-11-10): the calm time grid, Calendar's first view ----

    /** A block on the grid: its spoken line is "Swimming lesson, 18:30 to 19:15" (the Agenda isn't on screen). */
    private fun block(title: String) = hasContentDescription("$title, ", substring = true) and hasClickAction()

    private fun assertWeek(name: String, open: Boolean) {
        val grid = androidx.compose.ui.test.hasTestTag(os.meka.android.calendar.WEEK_GRID_TAG)
        until { shows(grid) }
        if (!shows(grid)) fail("$name: no Week grid")
        if (shows(androidx.compose.ui.test.hasTestTag(AGENDA_LIST_TAG))) fail("$name: Week opened on the Agenda")
        ScreenShots.assertShows(compose, name, if (open) "October 2026" else "October")
        ScreenShots.assertShows(compose, name, "Week 43")
        listOf("Week", "Board", "Agenda").forEach { if (!shows(hasText(it) and hasClickAction())) fail("$name: no $it in the switch") }
        // Wednesday's swimming lesson is a block on the grid (18:30, inside 08:00–21:00).
        until { shows(block("Swimming lesson")) }
        if (!shows(block("Swimming lesson"))) fail("$name: no Swimming lesson block")
        assertNoTitleCut(name)
    }

    /**
     * Found and fixing week 10, A2 (g09 1): the grid cut nearly every title on one line ("Book fair we…", "Swimming…",
     * "Call with P…", "Dinner with …"). Each block, task block and strip chip now wraps to the lines it holds and says when
     * it is still cut; these, an hour or 45 minutes long or an all-day chip, are whole. (A half-hour block holds one line,
     * and the longest titles can still end in "…" on their last line: their whole line is spoken and opens on a tap.)
     */
    private fun assertNoTitleCut(name: String) {
        val cut = SemanticsMatcher.expectValue(os.meka.android.calendar.WeekTitleCut, true)
        compose.waitForIdle()
        val cuts = compose.onAllNodes(cut).fetchSemanticsNodes().map {
            it.config.getOrElse(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription) { emptyList() }.joinToString()
        }
        val whole = listOf("Book fair week", "Swimming lesson", "Call with Priya", "Dinner with")
        val still = cuts.filter { c -> whole.any { c.startsWith(it) } }
        if (still.isNotEmpty()) fail("$name: titles still cut on the Week grid: $still")
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun weekCover() {
        shoot("week-cover-dark-many", Fill.MANY, mode = os.meka.core.domain.CalendarMode.WEEK)
        assertWeek("week-cover-dark-many", open = false)
        // Folded: three days from today (Wed, Thu, Fri).
        if (!shows(hasContentDescription("Wednesday 21 October, today", substring = true))) fail("week-cover: today isn't first")
        // The strip's pills (with the mockup's load bars, sized in core CalendarWeekTest) read what each day holds.
        if (!shows(hasContentDescription("Wednesday 21 October, today, ", substring = true))) fail("week-cover: the strip's pill doesn't say what the day holds")
        assertInfo("week-cover-dark-info")
    }

    /**
     * Found and fixing, week 8, A9 (g4a 7): the Calendar tab has an ⓘ (folded, in the grid's corner; open, after the
     * title), a whole 48 dp tap, and it opens "Calendar" over the tab's lines; shot with the sheet up.
     */
    private fun assertInfo(name: String) {
        val info = androidx.compose.ui.test.hasTestTag(os.meka.android.calendar.CALENDAR_INFO_TAG) and
            hasContentDescription(os.meka.core.domain.CalendarTabHelp.SPOKEN)
        until { shows(info) }
        val node = compose.onAllNodes(info).fetchSemanticsNodes().firstOrNull() ?: fail("$name: the Calendar tab has no ⓘ")
        val w = node.boundsInRoot.width / node.layoutInfo.density.density
        if (w < 47.5f) fail("$name: the ⓘ's tap is only ${w} dp wide")
        compose.onAllNodes(info)[0].performSemanticsAction(SemanticsActions.OnClick)
        // The sheet rises on the expand spring (the clock is driven by hand here); its lines end in no-break spaces.
        val lead = "Week is a time grid"
        until { shows(hasText(lead, substring = true)) }
        ScreenShots.assertShows(compose, name, lead)
        // Week 10 A9 slice 7 (g09 5): the sheet's Close is the strong ink, never a second gold over the now mark.
        val inkClose = hasText("Close") and SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, false)
        if (compose.onAllNodes(inkClose, useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) fail("$name: the ⓘ sheet's Close is gold")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("calendar", name))
    }

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun weekInner() {
        val core = shoot("week-inner-dark-many", Fill.MANY, mode = os.meka.core.domain.CalendarMode.WEEK)
        assertWeek("week-inner-dark-many", open = true)
        ScreenShots.assertShows(compose, "week-inner-dark-many", "Booked this week")
        // Thursday's school call has no time: it says where the open Board pencils it in ("about 16:50"), never reading
        // as all day beside the Board's time (walk-through 2026-12-13, A1, g4a 3), and is drawn on the grid at that time,
        // not in the all-day strip (found and fixing week 9, A4, g07 1).
        val thu = core.weekBoard.value.let { b -> core.dayList(b, b.todayEpochDay + 1, timesOn = true) }!!
        val about = thu.rows.single { it.title == ShotLife.RING_SCHOOL }.lineTime
            ?: fail("week-inner-dark-many: the Day list doesn't pencil the school call in")
        if (!shows(androidx.compose.ui.test.hasTestTag(os.meka.android.calendar.WEEK_TASK_BLOCK_TAG) and
                hasContentDescription("Task ${ShotLife.RING_SCHOOL}, pencilled in $about"))) {
            fail("week-inner-dark-many: Thursday's school call isn't on the grid pencilled in $about")
        }
        if (shows(androidx.compose.ui.test.hasTestTag(os.meka.android.calendar.WEEK_CHIP_TAG) and
                hasContentDescription("Task ${ShotLife.RING_SCHOOL}", substring = true))) {
            fail("week-inner-dark-many: Thursday's school call is still in the all-day strip")
        }
        // 7 h of timed events in the week (Wednesday's dinner with Grandma Rose too, walk-through 2026-12-06 A1), Saturday's
        // football training's hour said apart (walk-through 2026-11-15, A10).
        ScreenShots.assertShows(compose, "week-inner-dark-many", "7 h")
        ScreenShots.assertShows(compose, "week-inner-dark-many", "· 1 h at the weekend")
        // Wednesday's 12:00 task sits on the grid at 12:00, not in the all-day strip (walk-through 2026-11-15, A18).
        val onGrid = androidx.compose.ui.test.hasTestTag(os.meka.android.calendar.WEEK_TASK_BLOCK_TAG) and
            hasContentDescription("Task Pay the window cleaner, 12:00 to ", substring = true)
        until { shows(onGrid) }
        if (!shows(onGrid)) fail("week-inner-dark-many: the 12:00 task isn't on the grid")
        if (shows(androidx.compose.ui.test.hasTestTag(os.meka.android.calendar.WEEK_CHIP_TAG) and
                hasContentDescription("Task Pay the window cleaner", substring = true))) {
            fail("week-inner-dark-many: the 12:00 task is still in the all-day strip")
        }
        // Thursday's 07:00 gym sits on the grid at 07:00 too, the grid starting an hour early for it (walk-through
        // 2026-12-01, A14, g4a 5: it was drawn in Thursday's all-day strip because the grid began at 08:00).
        val gym = androidx.compose.ui.test.hasTestTag(os.meka.android.calendar.WEEK_TASK_BLOCK_TAG) and
            hasContentDescription("Task ${ShotLife.GYM}, 07:00 to ", substring = true)
        if (!shows(gym)) fail("week-inner-dark-many: the 07:00 gym isn't on the grid")
        if (shows(androidx.compose.ui.test.hasTestTag(os.meka.android.calendar.WEEK_CHIP_TAG) and
                hasContentDescription("Task ${ShotLife.GYM}", substring = true))) {
            fail("week-inner-dark-many: the 07:00 gym is still in the all-day strip")
        }
        ScreenShots.assertShows(compose, "week-inner-dark-many", "07:00")
        // Clash marks follow the Agenda's rule (walk-through 2026-11-15, A18, g4a 11): at 17:15 the call still running
        // is amber, the morning's Dentist and planning, over, are not; the key names the amber.
        val block = androidx.compose.ui.test.hasTestTag(os.meka.android.calendar.WEEK_BLOCK_TAG)
        if (!shows(block and hasContentDescription("Call with Priya, 17:00 to 17:45, clashes with work", substring = true))) {
            fail("week-inner-dark-many: the running call isn't marked as a clash")
        }
        listOf("Dentist, ", ShotLife.PLANNING.title + ", ").forEach { t ->
            if (!shows(block and hasContentDescription(t, substring = true))) fail("week-inner-dark-many: no $t block")
            if (shows(block and hasContentDescription(t, substring = true) and hasContentDescription("clashes with work", substring = true))) {
                fail("week-inner-dark-many: $t is over but still marked as a clash")
            }
            // Walk-through 2026-12-06, A10 (g4b 1): over, it keeps the quiet dot, said, and the key names it.
            if (!shows(block and hasContentDescription(t, substring = true) and hasContentDescription("was during work", substring = true))) {
                fail("week-inner-dark-many: $t sat inside work hours and says nothing")
            }
        }
        ScreenShots.assertShows(compose, "week-inner-dark-many", "Was during work")
        // The 18:30 lesson clashes with the journey home, not work (walk-through 2026-11-22, A3, g4a 3), so its block says
        // so and the key names both the call's work and the lesson's commute.
        if (!shows(block and hasContentDescription("Swimming lesson, 18:30 to 19:15, before you're home", substring = true))) {
            fail("week-inner-dark-many: the lesson isn't marked as before he's home")
        }
        // Friday's INSET day, an office day, carries the amber: no school while he's at work (walk-through 2026-12-01,
        // A14, g4a 6: it sat in a full work day with nothing said).
        val chip = androidx.compose.ui.test.hasTestTag(os.meka.android.calendar.WEEK_CHIP_TAG)
        if (!shows(chip and hasContentDescription("Inset day, all day, no school while you're at work"))) {
            fail("week-inner-dark-many: Friday's INSET day isn't marked on an office day")
        }
        ScreenShots.assertShows(compose, "week-inner-dark-many", "Clashes with work or the commute")
        // The now line passes behind the running call instead of through its title (walk-through 2026-11-15, A18, g4a 13):
        // it is laid down before the blocks, and the dot says what it passes behind.
        val dot = androidx.compose.ui.test.hasTestTag(os.meka.android.calendar.WEEK_NOW_DOT_TAG)
        if (!shows(dot and hasContentDescription("during Call with Priya", substring = true))) {
            fail("week-inner-dark-many: the now dot doesn't say it passes behind the call")
        }
        val line = androidx.compose.ui.test.hasTestTag(os.meka.android.calendar.WEEK_NOW_LINE_TAG)
        val call = block and hasContentDescription("Call with Priya, ", substring = true)
        val order = compose.onAllNodes(line or call, useUnmergedTree = true).fetchSemanticsNodes()
            .map { if (line.matches(it)) "line" else "call" }
        if (order != listOf("line", "call")) fail("week-inner-dark-many: the now line isn't under the call ($order)")
    }

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun weekInnerLight() {
        shoot("week-inner-light-many", Fill.MANY, ThemeChoice.LIGHT, mode = os.meka.core.domain.CalendarMode.WEEK)
        assertWeek("week-inner-light-many", open = true)
        assertInfo("week-inner-light-info")
    }

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun weekByHand() {
        val name = "week-by-hand"
        shoot(name, Fill.MANY, mode = os.meka.core.domain.CalendarMode.WEEK)
        assertWeek(name, open = true)
        // 7 days shows the weekend too: Saturday's football training.
        compose.onAllNodes(hasText("7 days") and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        until { shows(block("Football training")) }
        if (!shows(block("Football training"))) fail("$name: 7 days didn't show Saturday")
        // Walk-through 2026-11-15 A12 ("calendar week-by-hand = week-inner-dark-many"): the shot was the opening 5-day
        // week; it is taken again on 7 days, with Saturday's football training on the grid.
        ScreenShots.reshootAfterHand(compose, "calendar", name)
        // An event opens its detail; Close shuts it.
        compose.onAllNodes(block("Swimming lesson"))[0].performSemanticsAction(SemanticsActions.OnClick)
        val close = hasText("Close") and hasClickAction()
        until { shows(close) }
        if (!shows(close)) fail("$name: tapping Swimming lesson opened nothing")
        compose.onAllNodes(close)[0].performSemanticsAction(SemanticsActions.OnClick)
        until { !shows(close) }
        // Slice 3: a task chip opens the task's detail (Close shuts it).
        val chip = hasContentDescription("Task Pay the window cleaner", substring = true) and hasClickAction()
        until { shows(chip) }
        if (!shows(chip)) fail("$name: the task chip can't be tapped")
        compose.onAllNodes(chip)[0].performSemanticsAction(SemanticsActions.OnClick)
        until { shows(close) }
        if (!shows(close)) fail("$name: tapping the task chip opened nothing")
        compose.onAllNodes(close)[0].performSemanticsAction(SemanticsActions.OnClick)
        until { !shows(close) }
        // Agenda in the switch opens the Agenda.
        compose.onAllNodes(hasText("Agenda") and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        val agenda = androidx.compose.ui.test.hasTestTag(AGENDA_LIST_TAG)
        until { shows(agenda) }
        if (!shows(agenda)) fail("$name: Agenda didn't open")
    }
}

private val WEEKDAYS = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
