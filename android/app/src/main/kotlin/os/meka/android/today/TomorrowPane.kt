package os.meka.android.today

import os.meka.android.calendar.rememberEventUndo
import os.meka.android.calendar.EventUndoBar
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import os.meka.android.designsystem.lightCardEdge
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.LocalSharedScope
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaPane
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.TickSize
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.core.domain.InstantTaskRules
import os.meka.core.domain.LoneWordGlue
import os.meka.android.designsystem.EasedText
import os.meka.core.domain.ShutdownRules
import os.meka.core.domain.ShutdownView
import os.meka.core.domain.TaskMove
import os.meka.core.domain.TomorrowFact
import os.meka.core.domain.TomorrowMoveChoiceRules
import os.meka.android.notify.NotifyChoiceSheetView
import os.meka.android.ask.LifePageHeader
import os.meka.android.ask.litGold
import os.meka.android.goals.LineAddSheetView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import os.meka.core.domain.TomorrowPageRules
import os.meka.core.domain.TomorrowPeek
import os.meka.android.designsystem.DotListText
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import os.meka.core.domain.TomorrowRow
import os.meka.core.facade.MekaCore

/**
 * The Tomorrow peek on Today (Meka 2026-10-26: "I asked the AI to add a task for tomorrow, it did, but on this screen how
 * do I see tomorrow's stuff?"): a slim card from 17:00 (or once the day is shut down), "Tomorrow, Tue 27 Oct: 2 tasks,
 * first 07:40 Gym ›". Tapping opens [TomorrowPane]. The line cross-fades as tomorrow changes (only ever a fade).
 */
@Composable
internal fun TomorrowPeekCard(peek: TomorrowPeek, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val reduced = Meka.reducedMotion
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised)
            .clickable(role = Role.Button) { onOpen() }.minTouch()
            .padding(horizontal = MekaSpace.l, vertical = MekaSpace.xs)
            .semantics { contentDescription = peek.spoken },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedContent(
            targetState = peek.line,
            transitionSpec = { fadeIn(MekaMotion.appear(reduced)) togetherWith fadeOut(MekaMotion.appear(reduced)) },
            label = "tomorrow-peek",
            modifier = Modifier.weight(1f),
        ) { line ->
            // Walk-through 2026-11-22 A22: "… 1 event · / 2 tasks · 1 bill due …" wrapped on a dot; it breaks at one now.
            DotListText(line, style = MekaType.itemMeta, color = Meka.colors.textSecondary, glue = LoneWordGlue::kept, maxLines = 2)
        }
        // Week 8, A15: in ink; Today's one gold is Up next's.
        Text("›", style = MekaType.itemMeta, color = if (TomorrowPageRules.PEEK_IS_GOLD) Meka.colors.accent else Meka.colors.textSecondary,
            modifier = Modifier.padding(start = MekaSpace.xs))
    }
}

/** The Tomorrow sheet's Undo bar, for the hand tests. */
const val TOMORROW_UNDO_TAG = "tomorrow-undo"

/**
 * The Tomorrow sheet, from the peek or the date under the greeting (any time of day): tomorrow's work line, train,
 * weather and school over its events and tasks in time order. A task ticks off (Today's ring and haptic), or moves to
 * **Today** or the **Day after** from its row's Move › sheet (its time kept; today only while it's still ahead). Synced with the Mac.
 *
 * Found and fixing, week 8, A15 (core [TomorrowPageRules]): the shared page shape. The title's ⓘ unfolds the help (tick
 * haptic, the expand spring) and + Add, the page's one gold thing, opens a sheet with one line for a task on tomorrow;
 * what it added goes on the Undo bar.
 *
 * Motion: the pane springs up (MekaPane); the header and rows stagger in; a ticked or moved row leaves in the same
 * frame (taps feel instant) and the rest glide into place; the line saying what moved fades in. Reduced motion:
 * cross-fades only.
 */
@Composable
fun TomorrowPane(core: MekaCore, onClose: () -> Unit, closeLabel: String = os.meka.core.domain.BackLabelRules.CLOSE) {
    val v by core.shutdownView.collectAsState()
    val conflicts by core.conflicts.collectAsState()
    // Tomorrow on Today, slice 3: the task open for editing (its full detail over the sheet), while it's still tomorrow's.
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    val taps by TaskTaps.taps.collectAsState()
    val rows = remember(v, taps) { InstantTaskRules.tomorrow(v.tomorrow.rows, taps) }
    val scope = rememberCoroutineScope()
    val haptics = rememberMekaHaptics()
    val reduced = Meka.reducedMotion
    val undo = rememberEventUndo()
    var failed by remember { mutableStateOf<String?>(null) }
    var infoOpen by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    val onFail: (String) -> Unit = { failed = it }
    val tick: (String) -> Unit = { id -> failed = null; undo.clear(); TaskTaps.move(scope, id, TaskMove.DONE, onFail) { core.complete(id) } }
    fun move(id: String, toToday: Boolean) {
        haptics.tick(); failed = null
        // Walk-through 2026-11-22: the moved line is the Undo bar's ("Moved “Gym” to Today · Undo"), not a bare line.
        TaskTaps.move(scope, id, if (toToday) TaskMove.TODAY else TaskMove.DAY_AFTER, onFail) {
            val line = core.moveTomorrowTask(id, toToday)
            undo.show(line) { core.undoTomorrowMove() }
        }
    }

    Box(Modifier.fillMaxSize()) {
        // A swipe right goes back to Today, like the swipe left that brought it (Meka 2026-10-26).
        LazyColumn(
            Modifier.fillMaxSize().swipePages(toTomorrow = false) { haptics.tick(); onClose() },
            contentPadding = PaddingValues(horizontal = MekaSpace.gutter, vertical = MekaSpace.l),
            verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
        ) {
            item(key = "close") {
                Text(closeLabel, style = MekaType.itemMeta,
                    color = if (TomorrowPageRules.CLOSE_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary,
                    modifier = Modifier.clickable(role = Role.Button) { onClose() }
                        .semantics { litGold = TomorrowPageRules.CLOSE_IS_GOLD }.minTouch())
            }
            item(key = "title") {
                LifePageHeader(
                    TomorrowPageRules.TITLE, TomorrowPageRules.info(mac = false), infoOpen,
                    titleModifier = Modifier.appear(rememberAppearance(0)),
                    // Week 9 A10 (g10 7): open, the help card sits 16 dp over the date's label row, not stuck to it.
                    infoBelow = TomorrowPageRules.HELP_EXTRA_DP.dp,
                    onInfo = { haptics.tick(); infoOpen = !infoOpen },
                    onAdd = { haptics.light(); adding = true },
                )
            }
            item(key = "header") { TomorrowSheetHeader(v, Modifier.appear(rememberAppearance(1))) }
            item(key = "said") {
                AnimatedContent(
                    targetState = failed,
                    transitionSpec = { fadeIn(MekaMotion.appear(reduced)) togetherWith fadeOut(MekaMotion.appear(reduced)) },
                    label = "tomorrow-said",
                ) { line ->
                    if (line != null) Text(LoneWordGlue.kept(line), style = MekaType.itemMeta,
                        color = if (line == failed) Meka.colors.critical else Meka.colors.textSecondary)
                }
            }
            if (rows.isEmpty() && v.tomorrow.bills == null && v.tomorrow.study == null) {
                item(key = "empty") {
                    Text(TomorrowPageRules.EMPTY, style = MekaType.itemMeta, color = Meka.colors.textTertiary,
                        modifier = Modifier.animateItem().appear(rememberAppearance(2)).tomorrowRowCard().padding(vertical = MekaSpace.m))
                }
            }
            items(rows, key = { "r-" + it.id }) { r ->
                val id = ShutdownRules.taskIdOf(r)
                // Found and fixing week 8, A13 (g5b 5): each event and task is a card, not loose on the page.
                if (id == null) TomorrowLine(r, Modifier.animateItem().appear(rememberAppearance(2)).tomorrowRowCard().padding(vertical = MekaSpace.xs))
                else TomorrowTaskRow(r, ShutdownRules.workMark(v.tomorrow, r), id, tick, onToday = { move(id, true) }, onDayAfter = { move(id, false) },
                    onEdit = { haptics.light(); editingId = id },
                    modifier = Modifier.animateItem().appear(rememberAppearance(2)).tomorrowRowCard())
            }
        }

        // The task's detail springs up over the sheet: title, when, reminder, repeat, notes, checklist, as on Today. Moved
        // to another day, done or deleted, it's no longer tomorrow's and the detail closes (the sheet's row has gone too).
        val editing = ShutdownRules.taskOf(v.tomorrow, editingId)
        var shown by remember { mutableStateOf(editing) }
        if (editing != null) shown = editing
        val actions = todayActions(core, scope, { editingId }, { editingId = it })
        BackHandler(enabled = editing != null) { editingId = null }
        // Titles don't travel from here: the same task isn't a row on Today underneath.
        CompositionLocalProvider(LocalSharedScope provides null) {
            MekaPane(visible = editing != null) {
                shown?.let { t ->
                    DetailPane(t, conflicts.filter { it.taskId == t.id }, actions, Modifier.fillMaxSize(), onClose = { editingId = null })
                }
            }
        }
        if (adding) LineAddSheetView(
            TomorrowPageRules.addSheet, canAdd = TomorrowPageRules::canAdd, maxLength = TomorrowPageRules.MAX_LENGTH,
            onAdd = { typed ->
                failed = null
                scope.launch {
                    try {
                        core.addForTomorrow(typed)?.let { line -> undo.show(line) { core.undoTomorrowMove() } }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        failed = TomorrowPageRules.failedLine(typed)
                    }
                }
            },
            onClose = { adding = false },
        )
        // Week 9 A15 (g10 6): Undo in ink beside the gold + Add.
        EventUndoBar(undo, Modifier.align(Alignment.BottomCenter).testTag(TOMORROW_UNDO_TAG), gold = TomorrowPageRules.UNDO_IS_GOLD)
    }
}

/** The tag the screen tests find the date's label row by, under the help card (week 9, A10). */
internal const val TOMORROW_DATE_ROW_TAG = "tomorrow-date-row"

/** The tag the screen tests find the Tomorrow sheet's row cards by (week 8, A13). */
internal const val TOMORROW_ROW_CARD_TAG = "tomorrow-row-card"

/** One of the Tomorrow sheet's rows as a card: the facts card's width and 16 dp inset, Light's edge. */
@Composable
private fun Modifier.tomorrowRowCard(): Modifier {
    val shape = RoundedCornerShape(MekaRadius.m)
    return fillMaxWidth().clip(shape).lightCardEdge(shape).background(Meka.colors.surface).testTag(TOMORROW_ROW_CARD_TAG)
        .padding(horizontal = MekaSpace.m)
}

/**
 * Walk-through 2026-11-22 A15: the sheet's header under its "Tomorrow" title. The date and the counts share one label row
 * ("THU 22 OCT" · "1 event · 2 tasks"), and the rest of the day is one card of facts in one style
 * ([ShutdownRules.shutdownFacts]): the first thing (when it isn't one of the rows below), work, the first train, weather, school, bills, study; lit ones in amber.
 * It was four sentence lines in four sizes and greys with no card, and said "Due tomorrow" under the title.
 */
@Composable
private fun TomorrowSheetHeader(v: ShutdownView, modifier: Modifier) {
    val p = v.tomorrow
    val reduced = Meka.reducedMotion
    val h = ShutdownRules.heading(p, titled = true)
    // Walk-through 2026-12-20 A9 (g10 8): the first thing is one of the rows below, so the card doesn't say it again.
    val facts = ShutdownRules.shutdownFacts(p)
    Column(modifier.fillMaxWidth().padding(bottom = MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        Row(Modifier.fillMaxWidth().testTag(TOMORROW_DATE_ROW_TAG), verticalAlignment = Alignment.CenterVertically) {
            SectionLabel(h.label, Modifier.weight(1f))
            // The counts roll over to their new value as tasks move.
            AnimatedContent(
                targetState = h.counts,
                transitionSpec = { fadeIn(MekaMotion.appear(reduced)) togetherWith fadeOut(MekaMotion.appear(reduced)) },
                label = "tomorrow-counts",
            ) { s -> if (s != null) Text(LoneWordGlue.kept(s), style = MekaType.itemMeta, color = Meka.colors.textSecondary, maxLines = 1) }
        }
        TomorrowFactsCard(facts)
    }
}

/**
 * Tomorrow's facts ([ShutdownRules.facts]) in one raised card, one style, lit ones in amber (week 8, A15); nothing when there are
 * none. Shared by the Tomorrow sheet and Shut down's tomorrow block (walk-through 2026-11-22 A15).
 */
@Composable
internal fun TomorrowFactsCard(facts: List<TomorrowFact>, modifier: Modifier = Modifier) {
    if (facts.isEmpty()) return
    val shape = RoundedCornerShape(MekaRadius.m)
    Column(
        modifier.fillMaxWidth().clip(shape).lightCardEdge(shape).background(Meka.colors.surfaceRaised)
            // Week 8, A13: inset as the row cards under it are (it was 8 dp further in than everything else).
            .testTag("tomorrow-facts").padding(MekaSpace.m),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
    ) {
        facts.forEach { f ->
            // Found and fixing week 6, A20 (g3b 12): a fact that wraps breaks at a dot and drops it, each part whole, so
            // the work line never reads "Work 09:00–15:30 · leave / 07:40 · home about 16:50".
            DotListText(
                f.text, style = MekaType.itemMeta,
                color = when {
                    !f.lit -> Meka.colors.textSecondary
                    TomorrowPageRules.WARNING_IS_GOLD -> Meka.colors.accent
                    else -> Meka.colors.calendar3
                },
                glue = LoneWordGlue::partHeld,
                spoken = f.spoken == null,
                textModifier = Modifier.testTag("tomorrow-fact").then(
                    f.spoken?.let { said -> Modifier.semantics { contentDescription = said } } ?: Modifier,
                ),
            )
        }
    }
}

/**
 * Swipe across Today to page to Tomorrow ([toTomorrow], a left swipe) and back on the Tomorrow sheet (a right swipe),
 * by [ShutdownRules.swipePages]: a deliberate drag or a quick flick, never a sideways nudge while scrolling. Rows that
 * swipe themselves (an event's hide/prep) take their own drags first.
 */
internal fun Modifier.swipePages(toTomorrow: Boolean, onPage: () -> Unit): Modifier = composed {
    val page by rememberUpdatedState(onPage)
    pointerInput(toTomorrow) {
        val tracker = VelocityTracker()
        var total = 0f
        detectHorizontalDragGestures(
            onDragStart = { tracker.resetTracking(); total = 0f },
            onDragEnd = {
                val velocity = tracker.calculateVelocity().x / density
                if (ShutdownRules.swipePages(total / density, velocity, size.width / density, toTomorrow)) page()
                total = 0f
            },
            onDragCancel = { total = 0f },
        ) { change, dx -> tracker.addPosition(change.uptimeMillis, change.position); total += dx }
    }
}

/** One of tomorrow's tasks: the tick ring, its time and title (tap to edit), and Move › opening Today · Day after. */
@Composable
private fun TomorrowTaskRow(
    r: TomorrowRow, mark: String?, id: String, tick: (String) -> Unit, onToday: () -> Unit, onDayAfter: () -> Unit, onEdit: () -> Unit,
    modifier: Modifier,
) {
    // Walk-through 2026-12-01 A19: one "Move ›" on the row opening its sheet, not an open Today · Day after · Edit chip
    // row under every task (a tap on the title already edits it). The sheet's two choices each say what they do.
    var choosing by rememberSaveable(id) { mutableStateOf(false) }
    Row(modifier.fillMaxWidth().padding(vertical = MekaSpace.xs), verticalAlignment = Alignment.Top) {
        // Walk-through 2026-11-15 A20: the tick was a bare 28 dp circle (~27 dp to hit). Now Today's 22 dp circle inside a
        // whole 48 dp target that bleeds into the row's start, so the circle keeps its line and the title sits the
        // target's inset after it (no spacer).
        CompleteButton(id, r.title, tick, size = TickSize.DRAWN, touch = MekaSpace.touch, bleed = true)
        // Tap the title (or its time) to edit the task (Tomorrow on Today, slice 3).
        Column(Modifier.weight(1f).clickable(role = Role.Button, onClickLabel = "Edit") { onEdit() }.minTouch()) {
            // Task rows use the regular body weight (Fold review 2026-10-08).
            // Walk-through 2026-12-01, A20: a long title lets no word stand alone and never breaks early.
            EasedText(r.title, style = MekaType.body, color = Meka.colors.textPrimary)
            // Found and fixing week 10, A8 (g11 6): a task set inside tomorrow's work hours says so after its time, in the
            // clash colour ("14:00 · During work"); Shut down's facts leave the first thing out once it is a row.
            val meta = LoneWordGlue.kept(listOfNotNull(r.time, mark, r.detail).joinToString(" · "))
            if (meta.isNotEmpty()) {
                val clash = Meka.colors.calendar3
                val at = mark?.let { meta.indexOf(it.substringBefore(' ')) } ?: -1
                Text(
                    buildAnnotatedString {
                        append(meta)
                        if (at >= 0) addStyle(SpanStyle(color = clash), at, minOf(meta.length, at + mark!!.length))
                    },
                    style = MekaType.itemMeta, color = Meka.colors.textSecondary,
                    modifier = if (mark != null) Modifier.testTag(TOMORROW_WORK_MARK_TAG) else Modifier,
                )
            }
        }
        Spacer(Modifier.width(MekaSpace.xs))
        Row(
            Modifier.clip(RoundedCornerShape(MekaRadius.pill))
                .clickable(role = Role.Button) { choosing = true }
                .semantics(mergeDescendants = true) { contentDescription = TomorrowMoveChoiceRules.spoken(r.title) }
                .minTouch().padding(horizontal = MekaSpace.xs)
                .testTag(TOMORROW_MOVE_TAG),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
        ) {
            Text(TomorrowMoveChoiceRules.MOVE, style = MekaType.itemMeta, color = Meka.colors.textSecondary, maxLines = 1)
            Text("›", style = MekaType.body, color = Meka.colors.textTertiary)
        }
    }
    if (choosing) NotifyChoiceSheetView(
        TomorrowMoveChoiceRules.sheet(r.title),
        onChoose = { name -> TomorrowMoveChoiceRules.toToday(name)?.let { if (it) onToday() else onDayAfter() } },
        onClose = { choosing = false },
    )
}

/** The tag the screen tests find a task's Move › on the Tomorrow sheet by. */
internal const val TOMORROW_MOVE_TAG = "tomorrow-move"
