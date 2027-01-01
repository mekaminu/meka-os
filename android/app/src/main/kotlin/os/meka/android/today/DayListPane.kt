package os.meka.android.today

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import os.meka.android.ask.litGold
import os.meka.android.calendar.EventUndoBar
import os.meka.android.calendar.rememberEventUndo
import os.meka.android.designsystem.DotListText
import os.meka.android.designsystem.LocalSharedScope
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaPane
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.areaTone
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.minTouchWideInPlace
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.core.domain.BoardAreaRules
import os.meka.core.domain.DayListRow
import os.meka.core.domain.TaskTagRules
import os.meka.core.domain.DayListRules
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.TaskEstimateRules
import os.meka.core.domain.WeekBoardRules
import os.meka.core.facade.MekaCore
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.animation.animateContentSize
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.testTag
import os.meka.android.goals.Grip
import os.meka.android.goals.GripHandle
import os.meka.core.domain.ChecklistRules
import os.meka.core.domain.StudyRules
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import os.meka.android.ask.MicGlyph
import os.meka.android.capture.CaptureListener
import os.meka.android.capture.VoiceNoteRecorder
import os.meka.core.domain.DayListSpoken
import os.meka.core.domain.TalkProblem
import kotlin.math.roundToInt

/**
 * The Day list (approved 2026-11-08, `docs/design/day-list/Main.dc.html`): one screen for one day where a long list of
 * tasks goes in fast. The day and date, Times on/off and the day's total; a gold bar with "2 of 5 done · ends about
 * 11:15"; slim rows (tick · time · title · area dot and name · length); an add bar that stays open — Enter adds the line
 * and clears for the next, "30m", "9:00" and "#work" are read from the text — with Paste a list and Fit times from 9:00
 * under it. A row's tap opens its sheet: length, area, move to, Edit and Done. The same tasks as the Week board and
 * Today (synced with the Mac).
 *
 * Motion: the pane springs up (MekaPane); rows stagger in, a new one arrives with the list's item motion and the rest
 * glide; the bar fills on the appear spring; the sheet springs up over a dimmed list; the line under the bar
 * cross-fades. Reduced motion: cross-fades only.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DayListPane(
    core: MekaCore, onClose: () -> Unit, closeLabel: String? = os.meka.core.domain.BackLabelRules.CLOSE, forDay: Long? = null,
    /**
     * Inside the folded Week board (`BoardFolded.dc.html`): the day's line ("Mon 9 November · today") in place of the
     * big date, the total as a pill, no Times switch; the add bar's prompt ("Add to Mon · Enter for the next") and the
     * line under the rows. Null: the Day list's own screen.
     */
    inBoard: DayListInBoard? = null,
    /** The list's and the add bar's side inset: the gutter, less in a column of the open Fold's spread. */
    sidePadding: androidx.compose.ui.unit.Dp = MekaSpace.gutter,
    /** A column of the open Fold's spread: a held task can be dragged out to another day's list or pill. */
    across: DayListAcross? = null,
    /** Opened from the app icon's Add tasks (slice 2): the add bar takes the focus and the keyboard as the list opens. */
    readyToType: Boolean = false,
    /** A column of the open Fold's spread: a tapped task's sheet (and Edit's detail) opens over the whole spread. */
    overlays: DayTaskOverlays? = null,
) {
    val board by core.weekBoard.collectAsState()
    // Null: today's list (it follows the board's today past midnight).
    val day = forDay ?: board.todayEpochDay
    var timesOn by rememberSaveable { mutableStateOf(true) }
    // Coloured tags, slice 3: a recolour or rename reaches the rows' pills; the filter row shows one tag's rows.
    val tags by core.taskTags.collectAsState()
    val v = remember(board, day, timesOn, tags) { core.dayList(board, day, timesOn) }
    var tagPick by rememberSaveable { mutableStateOf<String?>(null) }
    val tagFilter = tagPick?.takeIf { p -> tags.any { it.id == p } }
    val filterShown = across == null && tags.isNotEmpty() && v != null && !v.isEmpty
    // Goals with habits, step 5: today's own list (not the board's columns) opens with "From your goals today".
    val goalsShown = os.meka.android.goals.shownGoals(core.goalsView)
    var goalsAsked by remember { mutableStateOf(0) }
    val goalsCard by androidx.compose.runtime.produceState<os.meka.core.domain.GoalsTodayCard?>(null, board, goalsShown, goalsAsked, day, inBoard, across) {
        value = if (inBoard != null || across != null || day != board.todayEpochDay) null
        else runCatching { core.goalsTodayShown(goalsShown.habits) }.getOrNull()
    }
    val scope = rememberCoroutineScope()
    val haptics = rememberMekaHaptics()
    val reduced = Meka.reducedMotion
    val undo = rememberEventUndo()
    // The add bar's height, so the Undo bar rises above it rather than covering the New task field (A11).
    var addBarPx by remember { mutableStateOf(0) }
    var draft by rememberSaveable { mutableStateOf("") }
    var said by remember { mutableStateOf<String?>(null) }
    var sheetId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    LaunchedEffect(readyToType) {
        if (readyToType) { runCatching { focus.requestFocus() }; keyboard?.show() }
    }
    val context = LocalContext.current
    // Drag to reorder (slice 1c): the held row follows the finger by its grip; the open rows it passes make room.
    var dragId by remember { mutableStateOf<String?>(null) }
    var dragDy by remember { mutableFloatStateOf(0f) }
    var rowPx by remember { mutableFloatStateOf(0f) }
    // Dragged out of this column (the spread shows it as a card under the finger): the rows here stop making room.
    var crossing by remember { mutableStateOf(false) }
    val lastAt = remember { arrayOfNulls<androidx.compose.ui.geometry.Offset>(1) }
    val gapPx = with(LocalDensity.current) { MekaSpace.xxs.toPx() }
    fun reorder(id: String, toRow: Int) {
        scope.launch {
            runCatching { core.reorderDayList(day, id, toRow, timesOn) }.getOrNull()
                ?.let { l -> haptics.light(); undo.show(l) { core.undoBoardMove() } }
        }
    }

    fun add(text: String) {
        if (text.isBlank()) return
        draft = ""
        haptics.light()
        scope.launch {
            val added = runCatching { core.addToDayList(text, day) }.getOrNull()
            said = added?.line ?: DayListRules.TYPE_FIRST
        }
    }
    val tick: (String) -> Unit = { id -> scope.launch { runCatching { core.complete(id) } } }

    // Say them: listening stays on — each stretch he says lands as tasks in the order said, then it listens for the
    // next — until he taps Stop or goes quiet. His words show under the bar as he speaks; nothing is recorded or kept.
    var saying by remember { mutableStateOf(false) }
    var heardAny by remember { mutableStateOf(false) }
    val sayDay by rememberUpdatedState(day)
    lateinit var listener: CaptureListener
    listener = remember {
        CaptureListener(
            context, scope,
            onHeard = { words, _, _ ->
                scope.launch {
                    val added = runCatching { core.sayToDayList(words, sayDay) }.getOrNull()
                    if (added != null) { heardAny = true; haptics.light(); said = added.line }
                    else if (!heardAny) said = DayListSpoken.HEARD_NOTHING
                    if (saying) listener.start()
                }
            },
            onNothing = { line ->
                saying = false
                if (line != null) said = line else if (!heardAny) said = DayListSpoken.HEARD_NOTHING
            },
        )
    }
    DisposableEffect(Unit) { onDispose { listener.release() } }
    LaunchedEffect(listener.partial) { if (listener.listening && listener.partial.isNotBlank()) said = "“${listener.partial}”" }
    val startSaying: () -> Unit = { saying = true; heardAny = false; said = DayListSpoken.LISTENING; listener.start() }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startSaying() else said = TalkProblem.NO_PERMISSION.line
    }
    val sayThem: () -> Unit = {
        haptics.tick()
        when {
            saying -> { saying = false; listener.finishNow() }
            !VoiceNoteRecorder.micAllowed(context) -> askMic.launch(Manifest.permission.RECORD_AUDIO)
            else -> startSaying()
        }
    }

    // Week 9 A10 (g07 15): on its own and on the folded board the add bar follows a short list (no band between the
    // hint and the bar) and docks at the foot once the rows fill the page; the spread's columns keep theirs level.
    val place = when {
        across != null -> os.meka.core.domain.DayListPlace.SPREAD
        inBoard != null -> os.meka.core.domain.DayListPlace.FOLDED_BOARD
        else -> os.meka.core.domain.DayListPlace.ALONE
    }
    val barFollows = os.meka.core.domain.DayListFoot.barFollowsList(place)
    var pagePx by remember { mutableStateOf(0) }
    var barTopPx by remember { mutableStateOf(-1) }
    // Week 10 A4 (g08 5): the moved toast sat over Book the MOT, the list's last row, leaving a sliver of it above the
    // bar. While the Undo bar shows, the list ends that much lower, so its last row sits above the bar, never under it.
    var undoPx by remember { mutableStateOf(0) }
    val undoRoom by animateDpAsState(with(LocalDensity.current) { undoPx.toDp() }, MekaMotion.replan(reduced), label = "day-list-undo-room")
    Box(Modifier.fillMaxSize().imePadding().onSizeChanged { pagePx = it.height }) {
        Column(Modifier.fillMaxSize()) {
            // Week 7 A6 (g4a 3): on the open Fold the last row ("Book the MOT") sat sliced under the add bar with no cue;
            // while rows run on below the list's foot, they fade into the page there, so a cut row reads as "more below".
            val listState = rememberLazyListState()
            // Coloured tags, slice 3: with the filter row a full day can just overflow once the Undo bar's room is added
            // under the rows. A list that ended on its last row when the bar came keeps following its foot while the room
            // opens, so that row stays clear above the bar (week 10 A4) rather than sliding under it.
            LaunchedEffect(undoPx > 0) {
                if (undoPx > 0 && !listState.canScrollForward && dragId == null) {
                    snapshotFlow { undoRoom }.collect { listState.scrollBy(100_000f) }
                }
            }
            // Found and fixing week 8, A7 (g4a 5): the fade still read as a sliced row. At rest the list ends on a whole
            // row: anything below the last row that fits is left undrawn, and "↓ 1 more" in the freed room says what a
            // scroll shows. While it scrolls or a row is held, everything draws as before (with the fade).
            val rowsAfter by rememberUpdatedState(v?.tagged(tagFilter)?.rows?.map { it.id }.orEmpty())
            val density = LocalDensity.current
            val cuePx = with(density) { (MekaSpace.xs + DAY_LIST_CUE_DP.dp).roundToPx() }
            val foot by remember {
                derivedStateOf<os.meka.core.domain.DayListFoot.Foot?> {
                    val info = listState.layoutInfo
                    if (listState.isScrollInProgress || !listState.canScrollForward) return@derivedStateOf null
                    val ids = rowsAfter
                    // Item offsets start under the top padding; the clip and the cue are drawn in the list's own frame.
                    val pad = info.beforeContentPadding
                    val spans = info.visibleItemsInfo.map { item ->
                        val key = item.key as? String ?: ""
                        val after = when {
                            key.startsWith("r-") -> ids.indexOf(key.removePrefix("r-")).let { i -> if (i < 0) 0 else ids.size - 1 - i }
                            key == "hint" -> 0
                            key == "calendar-foot" -> 0
                            else -> ids.size
                        }
                        os.meka.core.domain.DayListFoot.Span(pad + item.offset, pad + item.offset + item.size, after)
                    }
                    os.meka.core.domain.DayListFoot.foot(spans, pad + info.viewportEndOffset, cuePx)
                }
            }
            // Week 10 A4 (g08 14): the room an empty day's space fills in the spread, from its top down to the list's
            // foot (over the docked add bar), so the column carries no blank band; 0 until the list is laid out.
            val emptyRoomPx by remember {
                derivedStateOf {
                    val info = listState.layoutInfo
                    val item = info.visibleItemsInfo.firstOrNull { it.key == "empty" } ?: return@derivedStateOf 0
                    (info.viewportEndOffset - info.afterContentPadding - item.offset).coerceAtLeast(0)
                }
            }
            // Week 9 A5 (g07 7): a held task keeps the ending at rest (dragging one across to Thursday sliced Wednesday's
            // 22:00 row); only the held row itself, carried below that ending within its day, opens the list.
            val footNow = dragId?.let { id ->
                val info = listState.layoutInfo
                val item = info.visibleItemsInfo.firstOrNull { it.key == "r-$id" }
                val heldBottom = item?.let { info.beforeContentPadding + it.offset + it.size + dragDy.roundToInt() }
                os.meka.core.domain.DayListFoot.held(foot, heldBottom, crossing)
            } ?: foot.takeIf { dragId == null }
            Box(Modifier.weight(1f, fill = !barFollows).fillMaxWidth()
                .then(if (barFollows) Modifier.animateContentSize(MekaMotion.replan(reduced)) else Modifier)) {
            LazyColumn(
                Modifier.fillMaxWidth().then(if (barFollows) Modifier else Modifier.fillMaxHeight()).testTag(DAY_LIST_LIST_TAG).drawWithContent {
                    val at = footNow?.clipAt
                    if (at == null) drawContent() else clipRect(bottom = at.toFloat()) { this@drawWithContent.drawContent() }
                },
                state = listState,
                contentPadding = PaddingValues(start = sidePadding, end = sidePadding, top = MekaSpace.l,
                    bottom = (if (barFollows) (os.meka.core.domain.DayListFoot.BAR_GAP_DP.dp - MekaSpace.xs) else MekaSpace.l) + undoRoom),
                verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
            ) {
                if (closeLabel != null) item(key = "close") {
                    // Week 9 A15 (g07 10): Close is the strong ink, as on every page; + is the Day list's one gold.
                    os.meka.android.ask.PageClose(onClose, label = closeLabel)
                }
                if (v == null) {
                    item(key = "gone") { Text("This day isn't on the board any more.", style = MekaType.itemMeta, color = Meka.colors.textTertiary) }
                    return@LazyColumn
                }
                if (inBoard != null) item(key = "head") {
                    Row(Modifier.appear(rememberAppearance(0)), verticalAlignment = Alignment.CenterVertically) {
                        Text(inBoard.title, style = MekaType.cardTitle, color = Meka.colors.textPrimary, modifier = Modifier.weight(1f))
                        // A18: an empty day says it once, in its one line under the heading (no "Nothing yet" pill).
                        if (os.meka.core.domain.DayListHints.showsCounts(v)) Text(
                            v.total, style = MekaType.metaStrong,
                            color = if (os.meka.core.domain.DayListGold.TOTAL_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary,
                            modifier = Modifier.clip(RoundedCornerShape(MekaRadius.s))
                                .background(if (os.meka.core.domain.DayListGold.TOTAL_IS_GOLD) Meka.colors.accent.copy(alpha = 0.14f) else Meka.colors.surfaceRaised)
                                .padding(horizontal = MekaSpace.xs, vertical = MekaSpace.xxs),
                        )
                    }
                } else item(key = "head") {
                    Column(Modifier.appear(rememberAppearance(0))) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(v.title.substringBefore(" · "), style = MekaType.greeting, color = Meka.colors.textPrimary, modifier = Modifier.weight(1f))
                            DayChip(if (timesOn) "Times on" else "Times off", selected = timesOn) { haptics.tick(); timesOn = !timesOn }
                            if (os.meka.core.domain.DayListHints.showsCounts(v)) Text(v.total, style = MekaType.metaStrong, color = Meka.colors.textPrimary, modifier = Modifier.padding(start = MekaSpace.xs))
                        }
                        if (v.isToday) Text(v.title.substringAfter(" · "), style = MekaType.itemMeta, color = Meka.colors.textSecondary)
                    }
                }
                // Week 9 A4 (g07 3): the day's events the rows don't name (Inset day, Parents' evening), never cut: under
                // the title, or in the open Fold's narrow columns under the rows, so the tasks keep the top.
                // Week 10 A4 (g08 3): there "↓ 1 more" cut the foot's line off Wednesday, so a narrow column names its
                // all-day events at its top ("All day: Book fair week") and only the timed ones under the rows.
                val calendarAtFoot = inBoard?.narrow == true
                (if (calendarAtFoot) v.calendarTop else v.calendarLine)?.let { cal ->
                    item(key = "calendar") {
                        Text(cal, style = if (calendarAtFoot) MekaType.micro else MekaType.itemMeta, color = Meka.colors.textSecondary,
                            modifier = Modifier.testTag(DAY_LIST_CALENDAR_TAG).animateItem().appear(rememberAppearance(1)))
                    }
                }
                if (os.meka.core.domain.DayListHints.showsCounts(v)) item(key = "bar") { DayProgressBar(v.progress, listOfNotNull(v.doneLine, v.endsLine).joinToString(" · "), Modifier.appear(rememberAppearance(1))) }
                // Goals with habits, step 5: "From your goals today" on today's own Day list, kept or dropped per row.
                goalsCard?.let { gc ->
                    item(key = "goals-today") {
                        GoalsTodayCardView(
                            gc,
                            choose = { keys, keep ->
                                haptics.light()
                                scope.launch {
                                    runCatching { core.chooseGoalsToday(keys, keep) }.getOrNull()?.let { l ->
                                        goalsAsked++
                                        undo.show(l) { core.undoGoalsToday().also { goalsAsked++ } }
                                    }
                                }
                            },
                            tick = { id -> haptics.light(); os.meka.android.goals.HabitTaps.tick(scope, core, id, gc.kept.firstOrNull { it.id == id }?.done != true) },
                            modifier = Modifier.animateItem().appear(rememberAppearance(2)),
                        )
                    }
                }
                // Week 10 A4 (g08 14): in the spread an empty day's line sits in a quiet outlined space down to its docked
                // add bar (it read "Nothing planned yet." over a ~600 px blank band); its timed events go above it.
                val emptyFills = v.isEmpty && os.meka.core.domain.DayListFoot.emptyFillsColumn(place)
                if (emptyFills && calendarAtFoot) v.calendarFoot?.let { cal ->
                    item(key = "calendar-foot") {
                        Text(cal, style = MekaType.micro, color = Meka.colors.textSecondary,
                            modifier = Modifier.padding(top = MekaSpace.xxs).testTag(DAY_LIST_CALENDAR_TAG).animateItem().appear(rememberAppearance(1)))
                    }
                }
                if (v.isEmpty && emptyFills) {
                    item(key = "empty") { DayEmptySpace(emptyRoomPx, Modifier.animateItem().appear(rememberAppearance(2))) }
                } else if (v.isEmpty) {
                    item(key = "empty") {
                        Text(DayListRules.EMPTY, style = MekaType.itemMeta, color = Meka.colors.textTertiary,
                            modifier = Modifier.padding(vertical = MekaSpace.m).animateItem().appear(rememberAppearance(2)))
                    }
                }
                // Coloured tags, slice 3: "All · Office · Home · …" over the rows; a lit tag shows only its rows (and holds
                // drag to reorder, which works on the whole day's order, until All is back).
                if (filterShown) item(key = "tag-filter") {
                    val chips = remember(tags, tagFilter) { core.tagChips(tagFilter) }
                    TagFilterRow(chips, onPick = { id -> haptics.tick(); tagPick = id }, Modifier.animateItem().appear(rememberAppearance(1)))
                }
                val rowsShown = v.tagged(tagFilter).rows
                if (tagFilter != null && rowsShown.isEmpty()) item(key = "tag-none") {
                    Text(TaskTagRules.noneTagged(tags.first { it.id == tagFilter }.name), style = MekaType.itemMeta, color = Meka.colors.textTertiary,
                        modifier = Modifier.padding(vertical = MekaSpace.m).animateItem().appear(rememberAppearance(2)))
                }
                val openRows = v.rows.count { !it.done }
                val dragFrom = v.rows.indexOfFirst { it.id == dragId }
                val dragTo = if (dragFrom < 0 || crossing) dragFrom else ChecklistRules.dropIndex(dragFrom, dragDy, rowPx, openRows)
                itemsIndexed(rowsShown, key = { _, r -> "r-" + r.id }) { i, r ->
                    val held = dragId == r.id
                    val shift = when {
                        dragFrom < 0 || held -> 0f
                        dragFrom < dragTo && i in (dragFrom + 1)..dragTo -> -rowPx
                        dragTo < dragFrom && i in dragTo until dragFrom -> rowPx
                        else -> 0f
                    }
                    val slide = remember { Animatable(0f) }
                    LaunchedEffect(shift, dragId == null) { if (dragId == null) slide.snapTo(0f) else slide.animateTo(shift, MekaMotion.replan(reduced)) }
                    // In the spread a lone task can still be dragged, to another day.
                    val grip = if (tagFilter == null && os.meka.core.domain.DayListHints.hasGrip(v, r, acrossDays = across != null)) Grip(
                        label = StudyRules.gripLabel(r.title),
                        dy = if (held && !crossing) dragDy else 0f, lifted = held,
                        onStart = { haptics.light(); sheetId = null; overlays?.close(); dragDy = 0f; crossing = false; lastAt[0] = null; dragId = r.id },
                        onDrag = { dragDy += it },
                        onEnd = {
                            val moved = across?.onEnd?.invoke(r.id, lastAt[0]) == true
                            if (!moved) {
                                val to = ChecklistRules.dropIndex(i, dragDy, rowPx, openRows)
                                if (to != i && openRows > 1) reorder(r.id, to)
                            }
                            dragId = null; dragDy = 0f; crossing = false; lastAt[0] = null
                        },
                        onAt = across?.let { a -> { p: androidx.compose.ui.geometry.Offset -> lastAt[0] = p; crossing = a.onMove(r.id, r.title, p) } },
                        onUp = DayListRules.stepTo(v, r.id, up = true)?.let { to -> { haptics.tick(); reorder(r.id, to) } },
                        onDown = DayListRules.stepTo(v, r.id, up = false)?.let { to -> { haptics.tick(); reorder(r.id, to) } },
                    ) else null
                    DayListRowView(r, v.timesOn, tick, onOpen = { haptics.tick(); if (overlays != null) overlays.open(day, r.id) else sheetId = r.id }, stacked = inBoard?.narrow == true,
                        modifier = Modifier.then(if (dragId != null) Modifier else Modifier.animateItem()).appear(rememberAppearance(2))
                            .graphicsLayer { translationY = if (held) 0f else slide.value },
                        grip = grip, onMeasured = { if (it > 0f) rowPx = it + gapPx })
                }
                if (calendarAtFoot && !emptyFills) v.calendarFoot?.let { cal ->
                    item(key = "calendar-foot") {
                        Text(cal, style = MekaType.micro, color = Meka.colors.textSecondary,
                            modifier = Modifier.padding(top = MekaSpace.xs).testTag(DAY_LIST_CALENDAR_TAG).animateItem().appear(rememberAppearance(2)))
                    }
                }
                // A18: the hint names a ≡ only when a row has one, and an empty day has none.
                val hint = os.meka.core.domain.DayListHints.hint(v, place).takeIf { tagFilter == null }
                if (hint != null) item(key = "hint") {
                    // Walk-through 2026-11-22, A22: the folded board's "… another day · hold its ≡ / to reorder" breaks at
                    // its dot ("… another day / hold its ≡ to reorder"), never leaving a word or a "·" alone.
                    DotListText(hint, style = MekaType.micro, color = Meka.colors.textTertiary, glue = LoneWordGlue::kept,
                        modifier = Modifier.padding(top = MekaSpace.xs).animateItem().testTag("day-list-hint"))
                }
            }
            val cue = footNow?.takeIf { it.moreRows > 0 }
            val cueAlpha by animateFloatAsState(if (cue != null) 1f else 0f, MekaMotion.appear(reduced), label = "day-list-cue")
            var lastCue by remember { mutableStateOf(cue) }
            if (cue != null) lastCue = cue
            lastCue?.let { c ->
                if (cueAlpha > 0f) Text(
                    os.meka.core.domain.DayListFoot.moreLine(c.moreRows), style = MekaType.micro, color = Meka.colors.textTertiary,
                    modifier = Modifier.padding(start = sidePadding)
                        .offset { androidx.compose.ui.unit.IntOffset(0, c.clipAt + with(density) { MekaSpace.xs.roundToPx() }) }
                        .graphicsLayer { alpha = cueAlpha }
                        .semantics { contentDescription = os.meka.core.domain.DayListFoot.moreSpoken(c.moreRows) }
                        .testTag(DAY_LIST_MORE_TAG),
                )
            }
            val more by animateFloatAsState(if (listState.canScrollForward && footNow == null) 1f else 0f, MekaMotion.appear(reduced), label = "day-list-more")
            if (more > 0f) Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(DAY_LIST_FADE_DP.dp).graphicsLayer { alpha = more }
                    .background(Brush.verticalGradient(listOf(Meka.colors.background.copy(alpha = 0f), Meka.colors.background)))
                    .testTag(DAY_LIST_FADE_TAG),
            )
            }

            // The add bar stays open at the foot, over the keyboard: Enter adds and clears for the next.
            Column(
                Modifier.fillMaxWidth().onSizeChanged { addBarPx = it.height }
                    .onPlaced { barTopPx = it.positionInParent().y.roundToInt() }
                    .testTag(DAY_LIST_ADD_BAR_TAG).background(Meka.colors.background)
                    .padding(horizontal = sidePadding, vertical = MekaSpace.xs),
                verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
            ) {
                AnimatedContent(
                    targetState = said,
                    transitionSpec = { fadeIn(MekaMotion.appear(reduced)) togetherWith fadeOut(MekaMotion.appear(reduced)) },
                    label = "day-list-said",
                ) { line -> if (line != null) Text(LoneWordGlue.kept(line), style = MekaType.caption, color = Meka.colors.textSecondary) }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.surfaceRaised)
                        .padding(start = MekaSpace.l, end = MekaSpace.xxs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Walk-through 2026-12-01 A21: the whole 48 dp of the bar takes a tap on the field, not only its line
                    // of type; the words sit centred where they were (the bar was already 48 tall from the "+").
                    Box(Modifier.weight(1f).heightIn(min = MekaSpace.touch), contentAlignment = Alignment.CenterStart) {
                        if (draft.isEmpty()) Text(inBoard?.placeholder ?: DayListRules.PLACEHOLDER, style = MekaType.body, color = Meka.colors.textTertiary)
                        BasicTextField(
                            value = draft,
                            onValueChange = { next ->
                                // A hardware Enter or a pasted list arrives as new lines: add them at once.
                                if (next.contains('\n')) add(next) else draft = next
                            },
                            singleLine = true,
                            textStyle = MekaType.body.copy(color = Meka.colors.textPrimary),
                            cursorBrush = SolidColor(Meka.colors.accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { add(draft) }),
                            decorationBox = { inner -> Box(contentAlignment = Alignment.CenterStart) { inner() } },
                            modifier = Modifier.fillMaxWidth().heightIn(min = MekaSpace.touch).focusRequester(focus)
                                .semantics { contentDescription = inBoard?.placeholder ?: DayListRules.PLACEHOLDER },
                        )
                    }
                    // Week 10 A9 slice 8 (g08 6): on the open Board only the lead column's + is gold; the others the strong ink.
                    val addGold = os.meka.core.domain.DayListGold.ADD_IS_GOLD && inBoard?.lead != false
                    Text(
                        "+", style = MekaType.itemTitle, color = if (addGold) Meka.colors.onAccent else Meka.colors.background, // type: ok (a glyph)
                        // Walk-through 2026-12-01 A21: a whole 48 dp wide tap (it was the 26 dp disc), bleeding over the
                        // field's free end; the disc is drawn where it was and the field keeps its width.
                        modifier = Modifier.minTouchWideInPlace().clip(RoundedCornerShape(MekaRadius.pill))
                            .clickable(role = Role.Button, onClickLabel = "Add") { add(draft); runCatching { focus.requestFocus() } }
                            .semantics { litGold = addGold }.testTag(DAY_LIST_ADD_TAG)
                            .minTouch().wrapContentWidth(Alignment.End).clip(CircleShape).background(if (addGold) Meka.colors.accent else Meka.colors.textPrimary).padding(horizontal = MekaSpace.xs, vertical = MekaSpace.xxs),
                    )
                }
                // In a narrow column the chips take their short names so all three sit whole on one line and every
                // column's add bar sits level (they slid sideways and cut "Fit times…" to "F"; walk-through A11).
                val short = inBoard?.narrow == true
                FlowRow(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                    SayChip(saying, listener.level, sayThem, short = short)
                    DayChip(if (short) DayListRules.PASTE_SHORT else DayListRules.PASTE, spoken = DayListRules.PASTE.takeIf { short }) {
                        val primary = context.getSystemService(android.content.ClipboardManager::class.java)?.primaryClip
                        val text = primary?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                        if (text.isBlank()) said = DayListRules.COPY_FIRST else add(text)
                    }
                    if (v != null && v.openIds.isNotEmpty()) {
                        // Today fits from now (never before 9:00); another day from 9:00. Read from the list's own clock,
                        // so the chip names the first time the rows show (A18).
                        val from = v.fitFrom
                        DayChip(if (short) DayListRules.FIT_SHORT else DayListRules.fitLabel(from), spoken = DayListRules.fitLabel(from).takeIf { short }) {
                            haptics.tick()
                            scope.launch {
                                val fit = runCatching { core.fitDayList(day, from) }.getOrNull() ?: return@launch
                                undo.show(fit.line) { core.undoFitDayList(fit) }
                            }
                        }
                    }
                }
            }
        }
        // The Undo bar rises just above the add bar wherever it sits (it follows a short list).
        val underBarPx = if (barTopPx >= 0 && pagePx > barTopPx) pagePx - barTopPx else addBarPx
        EventUndoBar(undo, Modifier.align(Alignment.BottomCenter).padding(bottom = with(LocalDensity.current) { underBarPx.toDp() })
            .onSizeChanged { undoPx = it.height }.testTag(DAY_LIST_UNDO_TAG),
            gold = os.meka.core.domain.DayListGold.UNDO_IS_GOLD)

        // A task's sheet springs up over the dimmed list; in a column of the open Fold's spread it springs up over the
        // whole spread instead (the spread draws it), so the sheet and Edit's detail aren't squeezed into one narrow day.
        if (overlays == null) {
            DayTaskOverlay(
                core, board, day, v, sheetId, editingId, undo, tick,
                onSheet = { sheetId = it }, onEditing = { editingId = it },
            )
        }
    }
}

/**
 * Which day's task has its sheet (or Edit's full detail) open over the open Fold's spread (2026-11-11): the columns
 * hand a tapped task here and the spread draws one sheet across its whole width, not inside a ~270 dp column.
 */
@androidx.compose.runtime.Stable
class DayTaskOverlays {
    var day by mutableStateOf<Long?>(null)
        private set
    var sheetId by mutableStateOf<String?>(null)
    var editingId by mutableStateOf<String?>(null)
    fun open(day: Long, id: String) { this.day = day; editingId = null; sheetId = id }
    fun close() { sheetId = null; editingId = null }
}

/**
 * A day's task sheet and, from its Edit…, the task's full detail: drawn by the Day list itself, or by the open Fold's
 * spread for the column that opened it ([DayTaskOverlays]). [maxSheetWidth] keeps the sheet a readable width on a wide
 * spread (centred at the foot); the detail fills the space it's given.
 */
@Composable
fun DayTaskOverlay(
    core: MekaCore, board: os.meka.core.domain.WeekBoard, day: Long, v: os.meka.core.domain.DayListView?,
    sheetId: String?, editingId: String?,
    undo: os.meka.android.calendar.EventUndo, tick: (String) -> Unit,
    onSheet: (String?) -> Unit, onEditing: (String?) -> Unit,
    maxSheetWidth: androidx.compose.ui.unit.Dp? = null,
) {
    val scope = rememberCoroutineScope()
    val haptics = rememberMekaHaptics()
    val conflicts by core.conflicts.collectAsState()
    val open = v?.rows?.firstOrNull { it.id == sheetId }
    BackHandler(enabled = open != null && editingId == null) { onSheet(null) }
    DayTaskSheet(
        row = open, board = board, day = day, maxWidth = maxSheetWidth,
        onClose = { onSheet(null) },
        onLength = { id, m -> scope.launch { runCatching { core.setEstimate(id, m) }.getOrNull()?.let { l -> undo.show(l) { core.undoEstimate() } } } },
        onArea = { id, a -> scope.launch { runCatching { core.areaOnBoard(id, a) }.getOrNull()?.let { l -> undo.show(l) { core.undoBoardArea() } } } },
        onMoveTo = { id, d -> onSheet(null); scope.launch { runCatching { core.moveOnBoard(id, d, Int.MAX_VALUE) }.getOrNull()?.let { l -> undo.show(l) { core.undoBoardMove() } } } },
        onNextWeek = { id, w -> onSheet(null); scope.launch { runCatching { core.parkOnBoard(id, w, Int.MAX_VALUE) }.getOrNull()?.let { l -> undo.show(l) { core.undoBoardMove() } } } },
        onSomeday = { id -> onSheet(null); scope.launch { runCatching { core.somedayOnBoard(id) }.getOrNull()?.let { l -> undo.show(l) { core.undoBoardMove() } } } },
        onEdit = { id -> onSheet(null); onEditing(id) },
        onDone = { id -> onSheet(null); haptics.light(); tick(id) },
    )

    // Edit opens the task's full detail (when, reminder, repeat, notes, steps, delete), as on Today.
    val editing = board.dayOf(editingId ?: "")?.cards?.firstOrNull { it.id == editingId }?.task
    var shown by remember { mutableStateOf(editing) }
    if (editing != null) shown = editing
    val actions = todayActions(core, scope, { editingId }, { onEditing(it) })
    BackHandler(enabled = editing != null) { onEditing(null) }
    CompositionLocalProvider(LocalSharedScope provides null) {
        MekaPane(visible = editing != null) {
            shown?.let { t -> DetailPane(t, conflicts.filter { it.taskId == t.id }, actions, Modifier.fillMaxSize(), onClose = { onEditing(null) }) }
        }
    }
}

/**
 * Drag across days on the open Fold's spread (slice 4b). [onMove] gets the held task and the finger's place on the
 * screen and says whether it has left this column; [onEnd] gets the last place (null if it never moved) and says whether
 * the task went to another day (else it reorders here as before).
 */
class DayListAcross(
    val onMove: (id: String, title: String, at: androidx.compose.ui.geometry.Offset) -> Boolean,
    val onEnd: (id: String, at: androidx.compose.ui.geometry.Offset?) -> Boolean,
)

/** What the Week board (folded or a column of the open spread) puts on a day's list: its line, the add bar's prompt and the line under the rows. */
data class DayListInBoard(
    val title: String, val placeholder: String, val hint: String,
    /** A column of the open Fold's spread: rows stack time · title · area, and the chips stay on one sliding line. */
    val narrow: Boolean = false,
    /** The open Board's lead column (the first across): its + is the one gold (week 10 A9 slice 8, [os.meka.core.domain.DayListGold.addIsGold]). */
    val lead: Boolean = true,
)

/** The bar (the strong ink, week 9 A15) that fills as the day's planned minutes are done, with "2 of 5 done · ends about 11:15" under it. */
@Composable
private fun DayProgressBar(progress: Float, line: String, modifier: Modifier) {
    val reduced = Meka.reducedMotion
    val shown by animateFloatAsState(progress.coerceIn(0f, 1f), MekaMotion.appear(reduced), label = "day-list-bar")
    Column(modifier.fillMaxWidth().padding(top = MekaSpace.xs, bottom = MekaSpace.xs)) {
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.surfaceRaised)) {
            Box(Modifier.fillMaxWidth(shown).height(6.dp).clip(RoundedCornerShape(MekaRadius.pill))
                .background(if (os.meka.core.domain.DayListGold.BAR_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary))
        }
        Text(line, style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.padding(top = MekaSpace.xxs))
    }
}

/** A slim row: tick · time · title · area dot and name · length chip. Tapping the row opens its sheet. */
@Composable
private fun DayListRowView(
    r: DayListRow, timesOn: Boolean, tick: (String) -> Unit, onOpen: () -> Unit, modifier: Modifier,
    grip: Grip? = null, onMeasured: (Float) -> Unit = {},
    /** A narrow column (`OpenSpread.dc.html`): the time over the title and the area under it, so the title has the width. */
    stacked: Boolean = false,
) {
    val reduced = Meka.reducedMotion
    // Drag to reorder: the held row lifts onto the raised surface (scale 1.02 on the approve spring), as in Study.
    val lift by animateFloatAsState(if (grip?.lifted == true && !reduced) 1f else 0f, MekaMotion.approve(reduced), label = "day-list-lift")
    val bg by animateColorAsState(if (grip?.lifted == true) Meka.colors.surfaceRaised else Meka.colors.background, MekaMotion.appear(reduced), label = "day-list-held")
    Column(
        modifier.fillMaxWidth().zIndex(if (grip?.lifted == true) 1f else 0f).onSizeChanged { onMeasured(it.height.toFloat()) }
            .graphicsLayer { translationY = grip?.dy ?: 0f; scaleX = 1f + 0.02f * lift; scaleY = 1f + 0.02f * lift },
    ) {
    // Found and fixing week 6, A14 (g4a 7): a jump in the times (19:45 to 21:30) says what is in the way, in one quiet
    // line above the row it holds back, lined up with the titles. Week 8 A1 (g4a 2): the first row's line also says
    // what was on earlier today, so it may take a third line. Week 9 A4 (g07 2): never cut ("+ 3 more ·…" on the open
    // Fold's narrow column hid the swimming lesson the row waits for); the line is short enough to show whole.
    r.breakBefore?.let { b ->
        Text(
            b, style = MekaType.micro, color = Meka.colors.textTertiary,
            modifier = Modifier.padding(start = MekaSpace.touch, top = MekaSpace.xs, end = MekaSpace.xs).testTag(DAY_LIST_BREAK_TAG),
        )
    }
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(MekaRadius.s)).background(bg).clickable(role = Role.Button, onClickLabel = "Options") { onOpen() }
            .padding(vertical = MekaSpace.xxs).semantics { contentDescription = r.spoken },
        verticalAlignment = if (stacked) Alignment.Top else Alignment.CenterVertically,
    ) {
        if (r.done) Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            val gold = os.meka.core.domain.DayListGold.DONE_TICK_IS_GOLD
            Box(Modifier.size(22.dp).clip(CircleShape).background(if (gold) Meka.colors.accent else Meka.colors.textPrimary)
                .semantics { litGold = gold }, contentAlignment = Alignment.Center) {
                Text("✓", style = MekaType.micro, color = if (gold) Meka.colors.onAccent else Meka.colors.background)
            }
        } else CompleteButton(r.id, r.title, tick, size = 22.dp, settle = true, touch = 48.dp)
        if (stacked) {
            Column(Modifier.weight(1f).padding(end = MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                // Week 7 A1 (g4a 6): a projected start reads "about 16:50" on its own line, never as a booked time.
                // Week 7 A6 (g4a 4): the length chip sat beside the title and squeezed it to "Call the / school ab…" with
                // room to spare; it rides on the time's line (or the area's, when there is no time), so the title has the
                // column's whole width between the tick and the ≡.
                val chipOnTime = r.lineTime != null
                // Found and fixing week 10, A4 (g08 2): a stacked row took four lines (time, title, area, late), so on the
                // open Board Wednesday showed one task over a ~350 px band before "↓ 3 more". The area rides on the
                // time's line too ("19:10 · 30m · ● Work"), so a timed row is a line shorter and the day's tasks fit.
                val areaOnTime = chipOnTime
                // Week 10 A4 (g08 4): a time already gone shows where it runs ("about 19:15"), its 12:00 on the late line.
                r.planTime?.let { t ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                        Text(t, style = MekaType.caption, maxLines = 1, color = if (r.slotIsSet) Meka.colors.textSecondary else Meka.colors.textTertiary)
                        r.length?.let { len -> LengthChip(len, r.lengthGuessed) }
                        if (areaOnTime) r.tag?.let { TaskTagPillView(it, Modifier.weight(1f, fill = false)) }
                        if (areaOnTime && r.tag == null) r.area?.let { a ->
                            Row(Modifier.weight(1f, fill = false), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(7.dp).clip(CircleShape).background(Meka.colors.areaTone(a)))
                                Text(r.areaLabel.orEmpty(), style = MekaType.micro, color = Meka.colors.textSecondary, maxLines = 1,
                                    overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = MekaSpace.xxs))
                            }
                        }
                    }
                }
                Text(
                    r.title, style = MekaType.taskTitle, maxLines = 3, overflow = TextOverflow.Ellipsis,
                    color = if (r.done) Meka.colors.textTertiary else Meka.colors.textPrimary,
                    textDecoration = if (r.done) TextDecoration.LineThrough else null,
                    modifier = Modifier.testTag(DAY_LIST_TITLE_TAG),
                )
                r.late?.let { LateLine(it) }
                val chipBelow = r.length.takeIf { !chipOnTime }
                val tagBelow = r.tag.takeIf { !areaOnTime }
                val areaBelow = r.area.takeIf { !areaOnTime && tagBelow == null }
                if (tagBelow != null || areaBelow != null || chipBelow != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        tagBelow?.let { TaskTagPillView(it, Modifier.padding(end = MekaSpace.xs)) }
                        areaBelow?.let { a ->
                            Box(Modifier.size(7.dp).clip(CircleShape).background(Meka.colors.areaTone(a)))
                            Text(r.areaLabel.orEmpty(), style = MekaType.micro, color = Meka.colors.textSecondary, maxLines = 1,
                                modifier = Modifier.padding(start = MekaSpace.xxs, end = MekaSpace.xs))
                        }
                        chipBelow?.let { len -> LengthChip(len, r.lengthGuessed) }
                    }
                }
            }
            grip?.let { GripHandle(it, "day-list-grip-${r.id}") }
        } else {
            if (timesOn) {
                Text(
                    r.slot ?: "", style = MekaType.caption, maxLines = 1,
                    color = if (r.slotIsSet) Meka.colors.textSecondary else Meka.colors.textTertiary,
                    modifier = Modifier.width(44.dp),
                )
            }
            Column(Modifier.weight(1f).padding(end = MekaSpace.xs)) {
                Text(
                    r.title, style = MekaType.taskTitle, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    color = if (r.done) Meka.colors.textTertiary else Meka.colors.textPrimary,
                    textDecoration = if (r.done) TextDecoration.LineThrough else null,
                )
                r.late?.let { LateLine(it) }
                // Walk-through 2026-12-01 A3 (g4a 3): the area tag beside the title squeezed it to ~53 dp on the cover
                // ("Complet / e feed…"); the area sits under the title (with the time when times are off), so the
                // title has the row's width.
                val time = if (!timesOn) r.time else null
                // Coloured tags, slice 3: the tag he put on it, as a pill, in place of the area dot.
                if (time != null || r.area != null || r.tag != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = MekaSpace.xxs)) {
                        time?.let { Text(it, style = MekaType.micro, color = Meka.colors.textSecondary, maxLines = 1) }
                        r.tag?.let { p ->
                            if (time != null) Spacer(Modifier.width(MekaSpace.xs))
                            TaskTagPillView(p)
                        }
                        if (r.tag == null) r.area?.let { a ->
                            if (time != null) Spacer(Modifier.width(MekaSpace.xs))
                            Box(Modifier.size(7.dp).clip(CircleShape).background(Meka.colors.areaTone(a)))
                            Text(r.areaLabel.orEmpty(), style = MekaType.micro, color = Meka.colors.textSecondary, maxLines = 1,
                                modifier = Modifier.padding(start = MekaSpace.xxs))
                        }
                    }
                }
            }
            r.length?.let { len -> LengthChip(len, r.lengthGuessed) }
            grip?.let { GripHandle(it, "day-list-grip-${r.id}") }
        }
    }
    }
}

/** A row's title in the Day list (screen tests), and the fade at the list's foot while rows run on below it. */
/**
 * Week 10 A4 (g08 14): an empty day in the spread: "Nothing planned yet." in a quiet outlined space that reaches down to
 * the column's docked add bar ([roomPx], at least [os.meka.core.domain.DayListFoot.EMPTY_SPACE_MIN_DP]), the place a
 * task is added or dragged to, never the line over a bare ~600 px band.
 */
@Composable
internal fun DayEmptySpace(roomPx: Int, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val least = os.meka.core.domain.DayListFoot.EMPTY_SPACE_MIN_DP.dp
    val height = with(density) { roomPx.toDp() }.coerceAtLeast(least)
    val edge = Meka.colors.textTertiary.copy(alpha = 0.5f)
    Box(
        modifier.fillMaxWidth().padding(top = MekaSpace.xs).height(height - MekaSpace.xs)
            .drawBehind {
                val r = MekaRadius.m.toPx()
                val inset = 0.5.dp.toPx()
                drawRoundRect(
                    edge, topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
                    size = androidx.compose.ui.geometry.Size(size.width - inset * 2, size.height - inset * 2),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(r - inset, r - inset),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = 1.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
                    ),
                )
            }
            .testTag(DAY_LIST_EMPTY_SPACE_TAG),
        contentAlignment = Alignment.Center,
    ) {
        Text(DayListRules.EMPTY, style = MekaType.itemMeta, color = Meka.colors.textSecondary,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.padding(MekaSpace.m))
    }
}

const val DAY_LIST_EMPTY_SPACE_TAG = "day-list-empty-space"
const val DAY_LIST_TITLE_TAG = "day-list-title"
const val DAY_LIST_FADE_TAG = "day-list-fade"

/** How tall the fade at the Day list's foot is, dp: about half a slim row. */
const val DAY_LIST_FADE_DP = 28

/** The "↓ 1 more" line under a Day list that ends on a whole row (week 8 A7): its tag and the room its line takes. */
const val DAY_LIST_MORE_TAG = "day-list-more"
/** The Day list's rows and its add bar, for the check that a short list leaves no band over the bar (week 9 A10). */
const val DAY_LIST_LIST_TAG = "day-list-list"
const val DAY_LIST_ADD_BAR_TAG = "day-list-add-bar"
const val DAY_LIST_CUE_DP = 16

/** What a jump in the Day list's times says is in the way ([DayListRow.breakBefore]). */
const val DAY_LIST_BREAK_TAG = "day-list-break"

/** A row whose own time has already gone today ([DayListRow.late]): "Was 12:00 · time passed". */
const val DAY_LIST_LATE_TAG = "day-list-late"

/** Week 9 A4 (g07 3): the line under the day's title naming its calendar events the rows don't ("On the calendar: …"). */
const val DAY_LIST_CALENDAR_TAG = "day-list-calendar"

/**
 * Found and fixing week 9, A2 (g07 5): the 12:00 window cleaner at 19:10 runs 19:15–19:45 in the plan; one quiet line
 * under its title says so, so the call landing at 19:45 isn't a jump nothing explains. Week 10 A4 (g08 4): the row's
 * time shows the 19:15 and this line its gone 12:00 ("Was 12:00 · time passed").
 */
@Composable
private fun LateLine(text: String) {
    Text(
        text, style = MekaType.micro, color = Meka.colors.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(top = MekaSpace.xxs).testTag(DAY_LIST_LATE_TAG),
    )
}

/** A row's length ("30m"), faint while it's only a guess. */
@Composable
private fun LengthChip(len: String, guessed: Boolean) {
    Text(
        len, style = MekaType.micro, maxLines = 1,
        color = if (guessed) Meka.colors.textTertiary else Meka.colors.textPrimary,
        modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.surfaceRaised)
            .padding(horizontal = MekaSpace.xs, vertical = MekaSpace.xxs),
    )
}

/** A chip: Times on, Paste a list, Fit times, and the sheet's choices; [selected] wears the strong ink's edge (week 9 A15). */
@Composable
private fun DayChip(label: String, selected: Boolean = false, spoken: String? = null, onClick: () -> Unit) {
    Text(
        label, style = MekaType.caption, maxLines = 1,
        color = if (selected) Meka.colors.textPrimary else Meka.colors.textSecondary,
        modifier = Modifier.then(if (spoken != null) Modifier.semantics { contentDescription = spoken } else Modifier)
            .clip(RoundedCornerShape(MekaRadius.pill)).clickable(role = Role.Button) { onClick() }.minTouch()
            .clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.surfaceRaised)
            .then(if (selected) Modifier.border(1.dp, chipEdge(), RoundedCornerShape(MekaRadius.pill)) else Modifier)
            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
    )
}

/**
 * Say them: the mic and its name; while listening it reads Stop on the accent edge and the mic breathes with his voice
 * (scale on the level, none with reduced motion).
 */
@Composable
private fun SayChip(on: Boolean, level: Float, onClick: () -> Unit, short: Boolean = false) {
    val reduced = Meka.reducedMotion
    val breathe by animateFloatAsState(if (on && !reduced) 1f + 0.25f * level.coerceIn(0f, 1f) else 1f, MekaMotion.appear(reduced), label = "day-say-breathe")
    Row(
        Modifier.testTagSay().clip(RoundedCornerShape(MekaRadius.pill))
            .clickable(role = Role.Button, onClickLabel = if (on) DayListSpoken.STOP else DayListSpoken.SAY) { onClick() }.minTouch()
            .clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.surfaceRaised)
            .then(if (on) Modifier.border(1.dp, chipEdge(), RoundedCornerShape(MekaRadius.pill)) else Modifier)
            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs)
            .semantics { contentDescription = if (on) "${DayListSpoken.STOP} listening" else DayListSpoken.SAY },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
    ) {
        // Week 9 A15 (g07 10): the mic is the strong ink at rest, gold only while it listens.
        val micGold = os.meka.core.domain.DayListGold.micIsGold(listening = on)
        MicGlyph(if (micGold) Meka.colors.accent else Meka.colors.textPrimary,
            Modifier.graphicsLayer { scaleX = breathe; scaleY = breathe }.semantics { litGold = micGold })
        Text(if (on) DayListSpoken.STOP else if (short) DayListRules.SAY_SHORT else DayListSpoken.SAY, style = MekaType.caption, maxLines = 1,
            color = if (on) Meka.colors.textPrimary else Meka.colors.textSecondary)
    }
}

/** A picked chip's edge: the strong ink (week 9 A15, [os.meka.core.domain.DayListGold.CHIP_EDGE_IS_GOLD]). */
@Composable
private fun chipEdge(): androidx.compose.ui.graphics.Color =
    if (os.meka.core.domain.DayListGold.CHIP_EDGE_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary

/** The add bar's gold +, the Day list's one gold thing to tap (week 9 A15), for screen tests. */
const val DAY_LIST_ADD_TAG = "day-list-add"

private fun Modifier.testTagSay(): Modifier = this.then(Modifier.testTag(DAY_LIST_SAY_TAG))

/** The Day list's Undo bar, for screen tests (it sits above the add bar, never over it). */
const val DAY_LIST_UNDO_TAG = "day-list-undo"

/** The Say them chip, for screen tests. */
const val DAY_LIST_SAY_TAG = "day-list-say"

/** A day's task sheet, for screen tests (its width on the open Fold's spread). */
const val DAY_TASK_SHEET_TAG = "day-task-sheet"

/**
 * A task's sheet (the approved `Sheet.dc.html`, slice 1): LENGTH 15m · 30m · 1h · 2h, AREA, MOVE TO Tomorrow · the
 * week's days · Next week · Someday, then Edit (the full detail: time, repeat, notes, delete) and Done. Every change
 * offers Undo on the bar.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayTaskSheet(
    row: DayListRow?, board: os.meka.core.domain.WeekBoard, day: Long,
    maxWidth: androidx.compose.ui.unit.Dp? = null,
    onClose: () -> Unit,
    onLength: (String, Int?) -> Unit,
    onArea: (String, os.meka.core.domain.BoardArea?) -> Unit,
    onMoveTo: (String, Long) -> Unit,
    onNextWeek: (String, Long) -> Unit,
    onSomeday: (String) -> Unit,
    onEdit: (String) -> Unit,
    onDone: (String) -> Unit,
) {
    val reduced = Meka.reducedMotion
    var shown by remember { mutableStateOf(row) }
    if (row != null) shown = row
    val dim by animateFloatAsState(if (row != null) 0.5f else 0f, MekaMotion.appear(reduced), label = "day-sheet-dim")
    if (dim > 0f) {
        Box(Modifier.fillMaxSize().background(Meka.colors.background.copy(alpha = dim))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClose() })
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(
            visible = row != null,
            enter = if (reduced) fadeIn(MekaMotion.appear(true)) else slideInVertically(spring(dampingRatio = 0.85f, stiffness = 500f)) { it },
            exit = if (reduced) fadeOut(MekaMotion.appear(true)) else slideOutVertically(spring(dampingRatio = 1f, stiffness = 700f)) { it },
        ) {
            val r = shown ?: return@AnimatedVisibility
            val card = r.card
            val shape = RoundedCornerShape(topStart = MekaRadius.l, topEnd = MekaRadius.l)
            Column(
                Modifier.then(if (maxWidth != null) Modifier.widthIn(max = maxWidth) else Modifier).fillMaxWidth()
                    .testTag(DAY_TASK_SHEET_TAG)
                    .clip(shape).background(Meka.colors.surface).border(1.dp, Meka.colors.hairline, shape)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .padding(horizontal = MekaSpace.gutter, vertical = MekaSpace.m),
                verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
            ) {
                Box(Modifier.align(Alignment.CenterHorizontally).width(MekaSpace.xl).height(4.dp).clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.hairline))
                Text(r.title, style = MekaType.nowTitle, color = Meka.colors.textPrimary, maxLines = 3)
                if (!r.done) {
                    // Walk-through 2026-11-15, A15 (g4a 14): "No estimate" sat alone on a second row; the chips share out.
                    SheetLabel("LENGTH")
                    os.meka.android.ask.EvenChipRows(MekaSpace.xs) {
                        card.estimateChoices.forEach { c -> DayChip(TaskEstimateRules.label(c.minutes), selected = c.selected) { if (!c.selected) onLength(r.id, c.minutes) } }
                        if (card.task.estimateMinutes != null) DayChip(TaskEstimateRules.CLEAR) { onLength(r.id, null) }
                    }
                    SheetLabel(BoardAreaRules.MENU_TITLE)
                    os.meka.android.ask.EvenChipRows(MekaSpace.xs) {
                        BoardAreaRules.choices(card).forEach { c ->
                            DayChip(c.label.removePrefix("✓ "), selected = c.selected) { if (!c.selected) onArea(r.id, c.area) }
                        }
                    }
                    SheetLabel("MOVE TO")
                    os.meka.android.ask.EvenChipRows(MekaSpace.xs) {
                        (board.todayEpochDay until board.todayEpochDay + 7).filter { it != day }.forEach { d ->
                            val label = when (d) {
                                board.todayEpochDay -> "Today"
                                board.todayEpochDay + 1 -> "Tomorrow"
                                else -> board.day(d)?.let { "${it.weekday} ${it.number}" }
                            }
                            if (label != null) DayChip(label) { onMoveTo(r.id, d) }
                        }
                        if (!card.task.isRepeating) {
                            board.weeks.getOrNull(1)?.startEpochDay?.let { w -> DayChip("Next week") { onNextWeek(r.id, w) } }
                            DayChip(WeekBoardRules.TO_SOMEDAY) { onSomeday(r.id) }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = MekaSpace.xs), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                    DayChip("Edit…") { onEdit(r.id) }
                    Spacer(Modifier.weight(1f))
                    if (!r.done) DayChip("Done", selected = true) { onDone(r.id) }
                    DayChip("Close") { onClose() }
                }
            }
        }
    }
}

@Composable
private fun SheetLabel(text: String) {
    Text(text, style = MekaType.sectionLabel, color = Meka.colors.textTertiary, modifier = Modifier.padding(top = MekaSpace.xs))
}
