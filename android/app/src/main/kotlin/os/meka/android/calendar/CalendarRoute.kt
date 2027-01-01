package os.meka.android.calendar

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import os.meka.android.ask.litGold
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import os.meka.android.designsystem.DotListLine
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.footFade
import os.meka.android.designsystem.headFade
import os.meka.android.designsystem.minTouch
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import os.meka.core.domain.BoardOpenFoldRules
import os.meka.core.domain.LoneWordGlue
import os.meka.android.designsystem.EasedText
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaPane
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.designsystem.calendarTone
import os.meka.android.today.AllDayLabel
import os.meka.android.today.AllDayMore
import os.meka.android.today.NowLine
import os.meka.android.today.TimeColumn
import os.meka.core.domain.AgendaKind
import os.meka.core.domain.AgendaSection
import os.meka.core.domain.AllDayItem
import os.meka.core.domain.AllDayRules
import os.meka.core.domain.CalendarTone
import os.meka.core.domain.CalendarEvent
import os.meka.core.domain.CalendarView
import os.meka.core.domain.DayPill
import os.meka.core.domain.TimelineKind
import os.meka.core.domain.TimelineRow
import os.meka.core.facade.MekaCore

/**
 * CALENDAR (calendar redesign, slice 2): a week strip (seven day pills with busy dots; swipe for the next week) above
 * the next 30 days grouped by day: "Today", "Tomorrow", "Thu 8 Oct". All-day events are an "All day" group like
 * Today's (one row each, at most 3 then "+2 more"; Fold review 2026-10-08, item 9), each event carries its calendar's
 * colour dot (a key under the summary names them), fixtures are marked in Barça's colour, planned tasks sit among the
 * events, empty stretches fold into one "Nothing planned" line. Tap a day to spring the agenda to it; scrolling the
 * agenda keeps the strip on the week you're looking at. Tapping an event opens its detail (slice 3); "+ Add event"
 * (calendar editing, slice 2b) adds a real event where an account allows editing, and the lines under the summary say
 * how it's going ("Added “Dentist” to Google").
 *
 * Motion (catalogue "Calendar"): the strip slides between weeks; the lit pill's colour blends across with a tick
 * haptic; sections stagger in 40 ms apart; rows glide as the day moves on; the now line's dot breathes. Reduced
 * motion: jumps and week changes happen at once, cross-fades only, a steady dot.
 */
@Composable
fun CalendarRoute(core: MekaCore, initialMode: os.meka.core.domain.CalendarMode = os.meka.core.domain.CalendarMode.WEEK) {
    val v by core.calendarView.collectAsState()
    if (v.sections.isEmpty()) {
        Box(Modifier.fillMaxSize().background(Meka.colors.background))
        return
    }
    // Tapping an event or an all-day chip opens its detail over the agenda (slice 3). The last one is kept so it
    // stays visible while the pane leaves.
    var openEvent by remember { mutableStateOf<CalendarEvent?>(null) }
    var shown by remember { mutableStateOf<CalendarEvent?>(null) }
    if (openEvent != null) shown = openEvent
    // Calendar actions: swipe right for a prep task, left to hide from my day; hidden events wait at the day's foot.
    val scope = rememberCoroutineScope()
    val undo = rememberEventUndo()
    val handlers = remember(core, scope, undo) { eventActionHandlers(core, scope, undo) }
    val showAgain: (CalendarEvent) -> Unit = { e -> scope.launch { runCatching { core.showEvent(e.id) } } }
    // Calendar editing (slice 2b): "+ Add event" while an account allows editing; the pane opens on the lit day.
    val editAccounts by core.calendarEditAccounts.collectAsState()
    val editLines by core.calendarEditLines.collectAsState()
    LaunchedEffect(Unit) { runCatching { core.refreshCalendarAccounts() } }
    var addingOn by remember { mutableStateOf<Long?>(null) }
    var taskId by rememberSaveable { mutableStateOf<String?>(null) }
    var addShown by remember { mutableLongStateOf(-1L) }
    addingOn?.let { addShown = it }
    val addHeader = AddHeader(editAccounts.isNotEmpty(), editLines) { day -> addingOn = day }
    // Calendar → Week (Option A, approved 2026-11-10) is the first view, beside Board and Agenda; the choice is kept
    // while the app runs.
    var modeId by rememberSaveable { mutableStateOf(initialMode.id) }
    val mode = os.meka.core.domain.CalendarMode.of(modeId)
    val board = mode == os.meka.core.domain.CalendarMode.BOARD
    val setMode: (os.meka.core.domain.CalendarMode) -> Unit = { modeId = it.id }
    // Week board item (6): Plan your week, from the Board's header.
    var planning by remember { mutableStateOf(false) }
    // Found and fixing, week 8, A9 (g4a 7): the tab's ⓘ, after the title on Week and Agenda, opens its few lines.
    var infoOpen by remember { mutableStateOf(false) }
    // Found and fixing week 9, A8 (g07 9): with no calendar behind the tab, Week and Agenda carry one card whose Connect
    // a calendar opens Calendars here (the tab was a bare "Nothing in your calendars" page with no way in).
    var connecting by remember { mutableStateOf(false) }
    val onConnect: (() -> Unit)? = if (os.meka.core.domain.CalendarNoneRules.shows(v)) ({ connecting = true }) else null
    // Item (6) part 2: "plan my week" said to Obi, or Plan now on Sunday's Needs you card, lands here with the pane up.
    val planApp = androidx.compose.ui.platform.LocalContext.current.applicationContext as? os.meka.android.MekaApplication
    val askedToPlan = planApp?.openPlanWeek?.collectAsState()?.value ?: false
    // Ada plans with you, part 1: Obi drafts the week on the Board as faint cards (Keep all · Change · Start over); a
    // week with nothing to place opens the four steps as before. Change opens them on the spread with the draft's days.
    var planFrom by remember { mutableStateOf<os.meka.core.domain.WeekPlan?>(null) }
    val draftScope = rememberCoroutineScope()
    val draftWeek: () -> Unit = {
        draftScope.launch {
            if (runCatching { core.draftWeek() }.getOrNull() == null) { planFrom = null; planning = true }
        }
    }
    LaunchedEffect(askedToPlan) {
        if (askedToPlan) { setMode(os.meka.core.domain.CalendarMode.BOARD); planApp?.openPlanWeek?.value = false; draftWeek() }
    }
    // Part 1, slice 3: after "I lost the afternoon, re-plan", the Board as it is (the re-plan is already drawn on it).
    val askedForBoard = planApp?.openBoard?.collectAsState()?.value ?: false
    LaunchedEffect(askedForBoard) {
        if (askedForBoard) { setMode(os.meka.core.domain.CalendarMode.BOARD); planApp?.openBoard?.value = false }
    }
    Box(Modifier.fillMaxSize()) {
        if (mode == os.meka.core.domain.CalendarMode.WEEK) {
            CalendarWeekView(
                core, Modifier.fillMaxSize(), onMode = setMode, onEvent = { openEvent = it },
                onAddOn = if (addHeader.canAdd) ({ day -> addingOn = day }) else null,
                onTask = { id -> taskId = id },
                canMove = { e -> core.canMoveEvent(e) },
                onMove = { e, days, minutes ->
                    scope.launch {
                        when (val r = runCatching { core.moveEventBy(e.id, days, minutes) }.getOrNull()) {
                            is os.meka.core.domain.EventEditResult.Made ->
                                undo.show(core.eventEditLine(r.id) ?: "Moving “${e.title}”") { core.undoEventEdit(r.id) }
                            is os.meka.core.domain.EventEditResult.Refused -> undo.show(r.reason, null)
                            null -> undo.show("Couldn't move it · try again", null)
                        }
                    }
                },
                onInfo = { infoOpen = true },
                onConnect = onConnect,
            )
        } else Agenda(
            core, v, handlers, showAgain, addHeader, mode, setMode, undo, onPlanWeek = draftWeek,
            onPlanSteps = { plan -> planFrom = plan; planning = true }, onInfo = { infoOpen = true }, onConnect = onConnect,
        ) { openEvent = it }
        MekaPane(visible = planning) {
            key(planFrom) {
                PlanWeekPane(
                    core, onClose = { planning = false; planFrom = null },
                    onAccepted = { line -> undo.show(line) { core.undoWeekPlan() } }, initial = planFrom,
                )
            }
        }
        MekaPane(visible = openEvent != null) {
            shown?.let { e -> EventDetailPane(core, e, onClose = { openEvent = null }, undo = undo) }
        }
        // Week slice 3: a task chip on the grid opens the task's full detail (when, length, notes, steps, Done), as on Today.
        val boardNow by core.weekBoard.collectAsState()
        val conflicts by core.conflicts.collectAsState()
        val task = boardNow.dayOf(taskId ?: "")?.cards?.firstOrNull { it.id == taskId }?.task
        var taskShown by remember { mutableStateOf(task) }
        if (task != null) taskShown = task
        val taskActions = os.meka.android.today.todayActions(core, scope, { taskId }, { taskId = it })
        androidx.activity.compose.BackHandler(enabled = task != null) { taskId = null }
        androidx.compose.runtime.CompositionLocalProvider(os.meka.android.designsystem.LocalSharedScope provides null) {
            MekaPane(visible = task != null) {
                taskShown?.let { t ->
                    os.meka.android.today.DetailPane(t, conflicts.filter { it.taskId == t.id }, taskActions, Modifier.fillMaxSize(), onClose = { taskId = null })
                }
            }
        }
        MekaPane(visible = addingOn != null) {
            AddEventPane(
                core, addShown,
                onClose = { addingOn = null },
                onAdded = { id ->
                    addingOn = null
                    undo.show(core.eventEditLine(id) ?: "Adding it to your calendar") { core.undoEventEdit(id) }
                },
            )
        }
        androidx.activity.compose.BackHandler(enabled = connecting) { connecting = false }
        androidx.compose.runtime.CompositionLocalProvider(os.meka.android.designsystem.LocalSharedScope provides null) {
            MekaPane(visible = connecting) { os.meka.android.today.CalendarsPane(core, onClose = { connecting = false }) }
        }
        EventUndoBar(undo, Modifier.align(Alignment.BottomCenter))
        CalendarInfoSheet(infoOpen) { infoOpen = false }
    }
}

/** The header's editing bits: the Add event button (when allowed) and the lines about edits on their way. */
private class AddHeader(val canAdd: Boolean, val lines: List<os.meka.core.domain.EditLine>, val onAdd: (Long) -> Unit)

/** One line of the agenda list, flattened so the strip can jump to a section's header. */
private sealed interface Entry {
    val key: String
    val section: AgendaSection

    data class Header(override val section: AgendaSection, val index: Int) : Entry { override val key = "h-" + section.id }
    data class AllDayHead(override val section: AgendaSection) : Entry { override val key = "al-" + section.id }
    data class AllDay(override val section: AgendaSection, val item: AllDayItem) : Entry { override val key = section.id + "/a-" + item.event.id }
    data class AllDayMoreLine(override val section: AgendaSection, val text: String) : Entry { override val key = "am-" + section.id }
    data class Line(override val section: AgendaSection, val row: TimelineRow, val past: Boolean) : Entry {
        override val key = section.id + "/" + row.id
    }
    data class Empty(override val section: AgendaSection, val text: String) : Entry { override val key = "x-" + section.id }
    data class HiddenLabel(override val section: AgendaSection, val text: String) : Entry { override val key = "hl-" + section.id }
    data class Hidden(override val section: AgendaSection, val event: CalendarEvent) : Entry { override val key = section.id + "/hidden-" + event.id }
}

private fun flatten(v: CalendarView, allDayOpen: Set<String>): List<Entry> = buildList {
    v.sections.forEachIndexed { i, s ->
        add(Entry.Header(s, i))
        if (s.allDayItems.isNotEmpty()) {
            val open = s.id in allDayOpen
            add(Entry.AllDayHead(s))
            AllDayRules.shown(s.allDayItems, open).forEach { add(Entry.AllDay(s, it)) }
            AllDayRules.moreLabel(s.allDayItems, open)?.let { add(Entry.AllDayMoreLine(s, it)) }
        }
        s.ended.forEach { add(Entry.Line(s, it, past = true)) }
        s.rows.forEach { add(Entry.Line(s, it, past = false)) }
        s.emptyLine?.let { add(Entry.Empty(s, it)) }
        s.hiddenLabel?.let { label ->
            add(Entry.HiddenLabel(s, label))
            s.hidden.forEach { add(Entry.Hidden(s, it)) }
        }
    }
}

@Composable
private fun Agenda(
    core: MekaCore, v: CalendarView, handlers: EventActionHandlers, showAgain: (CalendarEvent) -> Unit, add: AddHeader,
    mode: os.meka.core.domain.CalendarMode, onMode: (os.meka.core.domain.CalendarMode) -> Unit, undo: EventUndo, onPlanWeek: () -> Unit,
    onPlanSteps: (os.meka.core.domain.WeekPlan?) -> Unit, onInfo: () -> Unit, onConnect: (() -> Unit)?, onEvent: (CalendarEvent) -> Unit,
) {
    val reduced = Meka.reducedMotion
    val haptics = rememberMekaHaptics()
    val scope = rememberCoroutineScope()
    // Days whose "+2 more" was tapped show all their all-day rows (they spring in with the list's item motion).
    var allDayOpen by remember { mutableStateOf(emptySet<String>()) }
    val entries = remember(v, allDayOpen) { flatten(v, allDayOpen) }
    val headerIndex = remember(entries) { entries.withIndex().filter { it.value is Entry.Header }.associate { it.value.section.id to it.index } }
    val list = rememberLazyListState()
    val pager = rememberPagerState(pageCount = { v.weeks.size })
    // The day the strip lights: the one tapped, else the first section on screen.
    var tapped by rememberSaveable { mutableLongStateOf(Long.MIN_VALUE) }
    val onScreen by remember(entries) { derivedStateOf { entries.getOrNull(list.firstVisibleItemIndex)?.section?.firstDay ?: v.todayEpochDay } }
    // A tapped day inside a free stretch stays lit while that stretch is on screen.
    val lit = if (tapped in sectionDays(v, onScreen)) tapped else onScreen

    // Scrolling the agenda keeps the strip on the week being looked at (unless a finger is on the strip).
    LaunchedEffect(v.weekIndexOf(onScreen)) {
        val week = v.weekIndexOf(onScreen)
        if (!pager.isScrollInProgress && pager.currentPage != week) {
            if (reduced) pager.scrollToPage(week) else pager.animateScrollToPage(week)
        }
    }

    val jump: (DayPill) -> Unit = { d ->
        val index = d.sectionId?.let { headerIndex[it] }
        if (index != null) {
            haptics.tick()
            tapped = d.epochDay
            scope.launch { if (reduced) list.scrollToItem(index) else list.springScrollTo(index) }
        }
    }

    // Week board by hand, slice 3: folded on the Board, a compact header so the board starts high: "Calendar" with
    // Agenda · Board on one row, the summary and the calendars' key left to the Agenda.
    // The alignment list (1): on the open Fold too, the Board's own header row is the only one ("Calendar" and the
    // Agenda · Board switch above it left a big gap); Agenda view and New event are in its ⋯.
    val board = mode == os.meka.core.domain.CalendarMode.BOARD
    val onBoard: (Boolean) -> Unit = { b -> onMode(if (b) os.meka.core.domain.CalendarMode.BOARD else os.meka.core.domain.CalendarMode.AGENDA) }
    if (board) Column(Modifier.fillMaxSize().background(Meka.colors.background)) {
            // The folded Week board mockup (approved 2026-10-27): no second "Calendar" header; the Board's own row is the
            // only one, and Agenda view and New event are in its ⋯ menu.
            EditLines(add.lines, Modifier.padding(horizontal = MekaSpace.gutter).padding(top = MekaSpace.xs))
            // The Week board as Day lists (approved 2026-11-08; Meka 2026-11-09 22:27): folded, the day strip over the
            // chosen day's Day list (BoardFolded.dc.html); open, the spread of 1 · 2 · 3 Day lists (OpenSpread.dc.html).
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                // The open Fold: Day lists side by side, 1 · 2 · 3 days (OpenSpread.dc.html, slice 4).
                if (os.meka.core.domain.BoardFoldRules.wide(maxWidth.value)) DayListSpread(
                    core, Modifier.fillMaxSize(),
                    onAgenda = { onBoard(false) },
                    onAddEvent = if (add.canAdd) ({ add.onAdd(lit) }) else null,
                    onPlanWeek = onPlanWeek,
                    onWeek = { onMode(os.meka.core.domain.CalendarMode.WEEK) },
                ) else DayListBoard(
                    core, Modifier.fillMaxSize(),
                    onAgenda = { onBoard(false) },
                    onWeek = { onMode(os.meka.core.domain.CalendarMode.WEEK) },
                    onAddEvent = if (add.canAdd) ({ add.onAdd(lit) }) else null,
                    onPlanWeek = onPlanWeek,
                )
            }
    } else Box(Modifier.fillMaxSize().background(Meka.colors.background), contentAlignment = Alignment.TopCenter) {
    // Walk-through 2026-11-15 A17 (g4a 18): on the open Fold the Agenda was the cover's layout stretched, the Work and
    // commute lines ~1,000 px right of the day names and the lit day pill ~250 px wide. It now sits in the same centred
    // 600 dp column as Goals, Study and Habits; folded it fills the width as before.
    Column(Modifier.widthIn(max = AGENDA_COLUMN_MAX).fillMaxHeight().testTag(AGENDA_COLUMN_TAG)) {
        Column(Modifier.padding(start = MekaSpace.gutter, end = MekaSpace.gutter, top = MekaSpace.xl)) {
            Row(Modifier.fillMaxWidth().appear(rememberAppearance(0)), verticalAlignment = Alignment.CenterVertically) {
                Text("Calendar", style = MekaType.pageTitle, color = Meka.colors.textPrimary, modifier = Modifier.semantics { heading() })
                CalendarInfoButton(onInfo, Modifier.padding(start = CALENDAR_INFO_SPACE))
                Spacer(Modifier.weight(1f))
                if (add.canAdd) AddEventButton(onClick = { add.onAdd(lit) })
            }
            // Option B match: the Board has no "25 events in the next 30 days" line and no colour key (the Agenda keeps them).
            v.summaryShown?.let { Text(it, style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.padding(top = MekaSpace.xxs).appear(rememberAppearance(1))) }
            onConnect?.let { NoCalendarCard(Modifier.appear(rememberAppearance(1)), it) }
            EditLines(add.lines, Modifier.padding(top = MekaSpace.xxs).appear(rememberAppearance(1)))
            if (v.legend.isNotEmpty()) CalendarKey(v.legend, Modifier.padding(top = MekaSpace.xs).appear(rememberAppearance(1)))
            // The switch's 48 dp touch reaches 8 dp above and below its drawn track, so the gaps around it are 8 dp
            // less and the track sits where it did.
            // Week · Board · Agenda (Calendar → Week, 2026-11-10); the 48 dp touch keeps the gaps as they were.
            CalendarModeSwitch(mode, Modifier.appear(rememberAppearance(1)), onMode)
            Spacer(Modifier.height(MekaSpace.xs))
            WeekTitle(v, pager.currentPage, Modifier.appear(rememberAppearance(2)))
        }
        HorizontalPager(
            state = pager,
            contentPadding = PaddingValues(horizontal = MekaSpace.gutter - MekaSpace.xxs),
            modifier = Modifier.fillMaxWidth().appear(rememberAppearance(2)),
        ) { page ->
            Row(Modifier.fillMaxWidth()) {
                v.weeks[page].days.forEach { d -> Pill(d, d.epochDay == lit, Modifier.weight(1f)) { jump(d) } }
            }
        }
        Box(Modifier.fillMaxWidth().padding(top = MekaSpace.xs).height(1.dp).background(Meka.colors.hairline))
        AgendaList(v, entries, list, handlers, showAgain, onEvent) { id -> allDayOpen = allDayOpen + id }
    }
    }
}

/** Found and fixing week 9, A8 (g07 9): the tab with no calendar behind it says so once, with the way in. */
@Composable
internal fun NoCalendarCard(modifier: Modifier, onConnect: () -> Unit) =
    os.meka.android.ask.LifeEmptyCard(os.meka.core.domain.CalendarNoneRules.LINE, os.meka.core.domain.CalendarNoneRules.CONNECT, modifier.testTag(NO_CALENDAR_TAG), onConnect)

internal const val NO_CALENDAR_TAG = "no-calendar"

/** The Agenda's column (its width is checked on the open Fold). */
internal const val AGENDA_COLUMN_TAG = "agenda-column"

/** The Agenda's column on a wide screen: the same 600 dp as Goals, Study and Habits. */
internal val AGENDA_COLUMN_MAX = 600.dp

/**
 * Springs the agenda to the item at [index] (the expand spring): from close by it glides the whole way; from far away
 * it first jumps to a few rows short of the day so the last stretch still springs into place.
 */
private suspend fun LazyListState.springScrollTo(index: Int) {
    if (layoutInfo.visibleItemsInfo.none { it.index == index }) {
        val near = if (index > firstVisibleItemIndex) index - 3 else index + 3
        scrollToItem(near.coerceIn(0, (layoutInfo.totalItemsCount - 1).coerceAtLeast(0)))
    }
    val target = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
    if (target == null) animateScrollToItem(index) else animateScrollBy(target.offset.toFloat(), MekaMotion.expand(false))
}

/** The key under the summary: each calendar's dot and name ("● Kids  ● Personal  ● Fixtures"), wrapping. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CalendarKey(legend: List<CalendarTone>, modifier: Modifier) {
    FlowRow(
        modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "Calendars: " + legend.joinToString(", ") { it.label } },
        horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
    ) {
        legend.forEach { c ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                CalendarDot(c.tone)
                Spacer(Modifier.width(MekaSpace.xxs))
                Text(c.label, style = MekaType.caption, color = Meka.colors.textTertiary)
            }
        }
    }
}

/** A calendar's small colour dot. */
@Composable
private fun CalendarDot(tone: Int, modifier: Modifier = Modifier) {
    Box(modifier.size(7.dp).clip(CircleShape).background(Meka.colors.calendarTone(tone)))
}

/** The days a section covers, for keeping a tapped day lit inside a free stretch. */
private fun sectionDays(v: CalendarView, firstDay: Long): LongRange =
    v.sections.firstOrNull { it.firstDay == firstDay }?.let { it.firstDay..it.lastDay } ?: LongRange.EMPTY

@Composable
private fun WeekTitle(v: CalendarView, page: Int, modifier: Modifier) {
    val week = v.weeks.getOrNull(page) ?: return
    val reduced = Meka.reducedMotion
    AnimatedContent(
        targetState = week,
        contentKey = { it.startEpochDay },
        transitionSpec = { fadeIn(MekaMotion.appear(reduced)) togetherWith fadeOut(MekaMotion.appear(reduced)) },
        label = "week-title",
        modifier = modifier,
    ) { w ->
        Row(Modifier.fillMaxWidth().padding(bottom = MekaSpace.xs), verticalAlignment = Alignment.Bottom) {
            Text(w.title, style = MekaType.cardTitle, color = Meka.colors.textPrimary)
            if (w.title != w.range) {
                Spacer(Modifier.width(MekaSpace.xs))
                Text(w.range, style = MekaType.caption, color = Meka.colors.textTertiary)
            }
        }
    }
}

/** A day pill: the letter, the date (accent for today), up to three busy dots. Lit with a soft fill. */
@Composable
private fun Pill(d: DayPill, lit: Boolean, modifier: Modifier, onTap: () -> Unit) {
    val fill by animateColorAsState(if (lit) Meka.colors.surfaceRaised else Meka.colors.background, MekaMotion.appear(Meka.reducedMotion), label = "pill-fill")
    val numberColor = when {
        d.isToday -> Meka.colors.accent
        d.inRange -> Meka.colors.textPrimary
        else -> Meka.colors.textTertiary
    }
    Column(
        modifier
            .padding(horizontal = MekaSpace.xxs)
            .clip(RoundedCornerShape(MekaRadius.pill))
            .background(fill)
            .then(if (d.sectionId != null) Modifier.clickable(role = Role.Tab) { onTap() } else Modifier)
            .alpha(if (d.inRange) 1f else 0.5f)
            .padding(vertical = MekaSpace.xs)
            .clearAndSetSemantics { contentDescription = d.accessibilityLabel; selected = lit },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(d.letter, style = MekaType.caption, color = Meka.colors.textTertiary)
        Text(d.number, style = MekaType.itemTitle, color = numberColor, textAlign = TextAlign.Center) // type: ok (a day's number: slice 4's figure style)
        Row(Modifier.height(6.dp).padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) { // rhythm: ok (the dot pips under a day number)
            // Week 9 A15 (g07 10): today's number is the now mark; its busy dots are grey, as every day's.
            repeat(d.dots) { Box(Modifier.size(4.dp).clip(CircleShape).background(if (d.isToday && os.meka.core.domain.CalendarGold.TODAY_DOTS_ARE_GOLD) Meka.colors.accent else Meka.colors.textSecondary)) }
        }
    }
}

@Composable
private fun AgendaList(
    v: CalendarView, entries: List<Entry>, list: LazyListState, handlers: EventActionHandlers, showAgain: (CalendarEvent) -> Unit,
    onEvent: (CalendarEvent) -> Unit, openAllDay: (String) -> Unit,
) {
    val density = LocalDensity.current.density
    // Read as a yes/no so scrolling recomposes the list only when the head fade turns on or off.
    val scrolled by remember(list, density) {
        derivedStateOf {
            BoardOpenFoldRules.headFade(if (list.firstVisibleItemIndex > 0) Float.MAX_VALUE else list.firstVisibleItemScrollOffset / density)
        }
    }
    LazyColumn(
        state = list,
        contentPadding = PaddingValues(start = MekaSpace.gutter, end = MekaSpace.gutter, top = MekaSpace.xs, bottom = MekaSpace.xl),
        // The foot fades into the tabs rather than cutting a row in half; the xl bottom padding clears the fade.
        // The alignment list (8): once scrolled, rows passing under the week strip's divider fade out, never half-cut.
        modifier = Modifier.fillMaxSize().footFade()
            .headFade(scrolled).testTag(AGENDA_LIST_TAG),
    ) {
        items(entries, key = { it.key }) { e ->
            // Sections stagger in 40 ms apart on first show; later rows just glide.
            val stagger = (e as? Entry.Header)?.index ?: -1
            val appearance = rememberAppearance(3 + stagger.coerceIn(0, 7), play = stagger in 0..7)
            val m = Modifier.animateItem().appear(appearance)
            when (e) {
                is Entry.Header -> SectionHeader(e.section, m)
                // The "All day" group as Today shows it: the label once, one row each, "+2 more" unfolds the rest.
                is Entry.AllDayHead -> AllDayLabel(e.section.allDayLabel, m.padding(start = os.meka.android.today.TIME_COLUMN))
                is Entry.AllDay -> AgendaAllDayRow(e.item, v.toneOf(e.item.event), m) { onEvent(e.item.event) }
                is Entry.AllDayMoreLine -> AllDayMore(e.text, { openAllDay(e.section.id) }, m, touch = true)
                is Entry.Empty -> Text(
                    e.text, style = MekaType.caption, color = Meka.colors.textTertiary,
                    modifier = m.padding(start = os.meka.android.today.TIME_COLUMN, bottom = MekaSpace.xs),
                )
                is Entry.HiddenLabel -> Text(
                    e.text, style = MekaType.caption, color = Meka.colors.textTertiary,
                    modifier = m.padding(start = os.meka.android.today.TIME_COLUMN, top = MekaSpace.xs),
                )
                is Entry.Hidden -> HiddenRow(e.event, m, { onEvent(e.event) }) { showAgain(e.event) }
                is Entry.Line -> when (e.row.kind) {
                    TimelineKind.EVENT -> {
                        val tone = e.row.event?.let { v.toneOf(it) }
                        if (e.past) EventRow(e.row, true, tone, m.opensEvent(e.row.event, onEvent))
                        else SwipeableEvent(e.row.event, handlers, m, onOpen = onEvent) { sm -> EventRow(e.row, false, tone, sm) }
                    }
                    TimelineKind.TASK -> TaskRow(e.row, m, e.past)
                    TimelineKind.NOW -> NowLine(e.row, m)
                    TimelineKind.GAP -> Unit // the agenda has no gaps; Today shows free time
                    TimelineKind.SESSION -> Unit // booked sessions live on Today (and Goals), not in the agenda
                    TimelineKind.WORK -> Unit // the day's heading says "Work 09:00–17:30" instead
                    TimelineKind.COMMUTE -> Unit // the heading's commute line says it instead
                }
            }
        }
    }
}

/**
 * "Today" with "Tuesday 6 October" beside it; a free stretch is one quiet line. On a work day the heading carries a
 * quiet label pinned to the right edge, a thin bar and "Work 09:00–17:30" (Fold review 2026-10-12, polish 5: the Work
 * row under every day read as an event), lit "Work until 17:30" while at work; it cross-fades as it changes.
 * Fold review 17:56, item 4: the label sat at a different x on every day (the heading's subtitle and the spacer
 * shared the free width), so the heading now takes the width and the label ends on the same column every day,
 * in the smaller `micro` type and dimmer than the heading's subtitle.
 */
@Composable
private fun SectionHeader(s: AgendaSection, modifier: Modifier) {
    val free = s.kind == AgendaKind.FREE
    Column(modifier.fillMaxWidth().padding(top = if (free) MekaSpace.xs else MekaSpace.l, bottom = MekaSpace.xs)) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.Bottom) {
            Text(
                s.title, style = if (free) MekaType.rowTitle else MekaType.cardTitle,
                color = if (free) Meka.colors.textTertiary else Meka.colors.textPrimary,
            )
            s.subtitle?.let {
                Spacer(Modifier.width(MekaSpace.xs))
                // The quality gate's Agenda shots (2026-10-22): on the cover screen "Thursday 22 October" beside the
                // Work label was cut; a date that doesn't fit is said short ("Thu 22 Oct", core subtitleShort).
                var short by remember(s.id, it) { mutableStateOf(false) }
                Text(
                    if (short) s.subtitleShort ?: it else it, style = MekaType.caption, color = Meka.colors.textTertiary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    onTextLayout = { r -> if (r.hasVisualOverflow && !short && s.subtitleShort != it) short = true },
                )
            }
        }
        s.workLabel?.let { work ->
            Spacer(Modifier.width(MekaSpace.xs))
            Crossfade(work to s.workRunning, animationSpec = MekaMotion.appear(Meka.reducedMotion), label = "work-label") { (label, on) ->
                // Week 9 A15 (g07 10): at work the label is the strong ink, not gold.
                val tint = if (on) (if (os.meka.core.domain.CalendarGold.WORK_LABEL_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary) else Meka.colors.textTertiary.copy(alpha = WORK_LABEL_DIM)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics(mergeDescendants = true) {}) {
                    Box(Modifier.width(2.dp).height(8.dp).clip(RoundedCornerShape(1.dp)).background(tint))
                    Spacer(Modifier.width(MekaSpace.xxs))
                    Text(label, style = MekaType.micro, color = tint, maxLines = 1)
                }
            }
        }
    }
    // The commute on an office day (the commute counts everywhere, slice 2): a quiet line under the heading, pinned
    // to the same trailing column as the Work label, "Leave 07:40 · home about 18:50"; it cross-fades as it changes.
    s.commuteLine?.let { line ->
        Crossfade(line, Modifier.align(Alignment.End), animationSpec = MekaMotion.appear(Meka.reducedMotion), label = "commute-line") { l ->
            Text(l, style = MekaType.micro, color = Meka.colors.textTertiary.copy(alpha = WORK_LABEL_DIM), maxLines = 1,
                modifier = Modifier.padding(top = MekaSpace.xxs))
        }
    }
    }
}

/** The Work label off work hours sits a step below the subtitle's tertiary text (Fold review 17:56, item 4). */
private const val WORK_LABEL_DIM = 0.75f

/**
 * An event: context, so the regular body weight, after its calendar's colour dot (dimmed once it has ended). Fixtures
 * are marked in the strong ink (week 9 A15).
 */
@Composable
private fun EventRow(r: TimelineRow, past: Boolean, tone: Int?, modifier: Modifier) {
    val fixture = r.event?.isFixture == true
    // Works by hand (quality gate): a one-line event (no place, Google's calendar) was 37 dp to tap; every row is at
    // least the 48 dp touch, its lines centred in it.
    Row(modifier.fillMaxWidth().minTouch().padding(vertical = MekaSpace.xs), verticalAlignment = Alignment.Top) {
        TimeColumn(r.time, past)
        DotColumn(tone, past)
        Column(Modifier.weight(1f)) {
            // Walk-through 2026-11-15, A15 (g4a 14): "Quarterly planning with the / design and engineering / leads" on the
            // cover's Agenda; titles and their lines go down whole.
            // Walk-through 2026-12-01, A20 (g4a 13): "… with / the design / and engineering leads" broke early; laid for
            // its width, a held small word lets go rather than cost the title a line.
            EasedText(r.title, style = MekaType.eventTitle, color = if (past) Meka.colors.textTertiary else Meka.colors.textPrimary)
            val line = listOfNotNull(if (r.running) "Now" else null, r.detail).joinToString(" · ")
            if (line.isNotEmpty()) {
                Text(
                    LoneWordGlue.kept(line), style = MekaType.caption,
                    // Week 9 A15 (g07 10): "Now · …" and a fixture's line are the strong ink; the Calendar's gold is its now mark.
                    color = if (!past && (r.running || fixture)) Meka.colors.textPrimary else Meka.colors.textTertiary,
                )
            }
            // During work (Fold review 2026-10-12, bug 4): "Clashes with work · who's taking Theo?" in the accent.
            // Week 9 A13 (g09 7): wraps at its dot and drops it, never "… the commute / · home about 18:50".
            // Week 9 A15 (g07 10): in the clash colour, the Week grid's amber dot and outline, not gold.
            r.clash?.let { DotListLine(it, style = MekaType.caption, color = if (past) Meka.colors.textTertiary else Meka.colors.calendar3, glue = LoneWordGlue::kept) }
        }
    }
}

/** The dot beside a title, centred on its first line; nothing (but the same width) without a calendar. */
@Composable
private fun DotColumn(tone: Int?, past: Boolean = false) {
    // The event title's first line (eventTitle: 16 sp at 1.3, about 21 dp; Calmer Today, slice 3).
    Box(Modifier.width(MekaSpace.m).height(21.dp), contentAlignment = Alignment.CenterStart) {
        if (tone != null) CalendarDot(tone, Modifier.alpha(if (past) 0.5f else 1f))
    }
}

/**
 * One all-day entry in the agenda, as Today's "All day" row (the title in the event weight in the title column, its
 * calendar under it only when calendars are mixed), with its calendar's dot. Tapping opens the detail; the agenda only
 * shows, so the to-do pill and the long-press menu stay on Today.
 */
@Composable
private fun AgendaAllDayRow(item: AllDayItem, tone: Int, modifier: Modifier, onOpen: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button) { onOpen() }
            .minTouch().padding(vertical = MekaSpace.xs),
        verticalAlignment = Alignment.Top,
    ) {
        Spacer(Modifier.width(os.meka.android.today.TIME_COLUMN))
        DotColumn(tone)
        Column(Modifier.weight(1f)) {
            EasedText(item.event.title, style = MekaType.eventTitle, color = Meka.colors.textPrimary)
            item.line?.let { Text(LoneWordGlue.kept(it), style = MekaType.caption, color = Meka.colors.textTertiary) }
        }
    }
}

/** An event hidden from my day: dimmed, with Show to bring it back. */
@Composable
private fun HiddenRow(event: CalendarEvent, modifier: Modifier, onOpen: () -> Unit, onShow: () -> Unit) {
    val haptics = rememberMekaHaptics()
    // Works by hand (quality gate): the title and Show each answer a 48 dp touch (they were about 26 dp).
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(os.meka.android.today.TIME_COLUMN))
        Text(
            event.title, style = MekaType.caption, color = Meka.colors.textTertiary,
            modifier = Modifier.weight(1f).clickable(role = Role.Button) { onOpen() }.minTouch(),
        )
        Text(
            // Week 9 A15 (g07 10): Show is the strong ink, as Undo is; marked for the screen tests.
            "Show", style = MekaType.itemMeta, color = Meka.colors.textPrimary,
            modifier = Modifier.clickable(role = Role.Button) { haptics.light(); onShow() }
                .semantics { litGold = os.meka.core.domain.CalendarGold.SHOW_IS_GOLD }
                .minTouch().padding(start = MekaSpace.m),
        )
    }
}

/**
 * A planned task in Today's task-row style (`taskTitle`, Calmer Today). Shown only; it's ticked in Today. One whose
 * time has passed today ([past], "Not done yet") sits among what has ended, dimmed with them (walk-through 2026-12-01,
 * A2), its title a step quieter but still readable, as it still needs doing.
 */
@Composable
private fun TaskRow(r: TimelineRow, modifier: Modifier, past: Boolean = false) {
    Row(modifier.fillMaxWidth().padding(vertical = MekaSpace.xs), verticalAlignment = Alignment.Top) {
        TimeColumn(r.time, past = past)
        DotColumn(null)
        Column(Modifier.weight(1f)) {
            Text(LoneWordGlue.kept(r.title), style = MekaType.taskTitle, color = if (past) Meka.colors.textSecondary else Meka.colors.textPrimary)
            r.detail?.let { Text(LoneWordGlue.kept(it), style = MekaType.caption, color = Meka.colors.textTertiary) }
        }
    }
}

/** The Agenda's own list, so the screens tests scroll it (and not the week strip) in bounded steps. */
internal const val AGENDA_LIST_TAG = "agenda-list"
