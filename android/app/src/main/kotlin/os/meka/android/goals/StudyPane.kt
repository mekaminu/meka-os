package os.meka.android.goals

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import os.meka.android.ask.LifePageHeader
import os.meka.android.ask.LifePageInfo
import os.meka.android.ask.TripPill
import os.meka.android.designsystem.SmallPill
import os.meka.android.designsystem.DotListText
import os.meka.android.designsystem.FoldChevron
import os.meka.android.designsystem.EasedText
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.RemovePill
import os.meka.android.designsystem.TickRing
import os.meka.android.designsystem.UndoPill
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.designsystem.lightCardEdge
import os.meka.android.lists.DayPickerDialog
import os.meka.android.lists.Field
import os.meka.android.today.SectionLabel
import os.meka.core.domain.ChecklistRules
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.StudyAutoRules
import os.meka.core.domain.StudyAdded
import os.meka.core.domain.StudyPlanInput
import os.meka.core.domain.StudyPlanChoiceRules
import os.meka.core.domain.StudyLessonChoiceRules
import os.meka.android.notify.NotifyChoiceRowView
import os.meka.android.notify.NotifyChoiceSheetView
import os.meka.core.domain.StudyPlanView
import os.meka.core.domain.StudyCourseView
import os.meka.core.domain.GoalAddRules
import os.meka.core.domain.StudyDeletedRow
import os.meka.core.domain.StudyLessonRow
import os.meka.core.domain.StudyModule
import os.meka.core.domain.StudyRemoved
import os.meka.core.domain.StudyBesideRules
import os.meka.core.domain.StudyRules
import os.meka.core.domain.StudyScanRules
import os.meka.core.domain.PictureTextRules
import os.meka.android.capture.PictureRead
import os.meka.android.capture.PictureReader
import os.meka.core.domain.StudyView
import os.meka.core.domain.StudyWeekRow
import os.meka.core.domain.StudyWeekRules
import os.meka.core.domain.StudyNudgeRules
import os.meka.core.domain.StudyCheckinRules
import os.meka.core.domain.StudyWeekState
import os.meka.core.domain.GoalsPageGold
import os.meka.core.domain.StudyPageGold
import os.meka.core.domain.StudyPageRules
import os.meka.android.ask.litGold
import os.meka.core.domain.TripRules
import os.meka.core.facade.MekaCore

/**
 * Goals' STUDY section (study plan, slice 1): one row per course (its ring with the percentage, the name, "5 of 24
 * lessons · about 18 h left" and the next lesson), a tap opening [StudyPane]; then the "+ Add course" row, which opens a
 * sheet for the name (walk-through week 5, A17: no open box on the page) and the new course's pane after Add. A course
 * removed in its pane comes back with Undo here for a few seconds.
 */
@Composable
internal fun StudySection(
    view: StudyView,
    modifier: Modifier,
    removed: StudyRemoved?,
    onUndo: (StudyRemoved) -> Unit,
    onAdd: (String) -> Unit,
    onOpen: (String) -> Unit,
) {
    val haptics = rememberMekaHaptics()
    val reduced = Meka.reducedMotion
    var adding by rememberSaveable { mutableStateOf(false) }
    Column(modifier.testTag("study-section"), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        SectionLabel(StudyRules.SECTION)
        for (c in view.courses) {
            CourseRow(c) { haptics.light(); onOpen(c.id) }
        }
        AnimatedVisibility(
            visible = removed != null,
            enter = if (reduced) fadeIn() else fadeIn() + expandVertically(),
            exit = if (reduced) fadeOut() else fadeOut() + shrinkVertically(),
        ) {
            removed?.let { r -> UndoLine(r) { haptics.light(); onUndo(r) } }
        }
        GoalAddRowView(GoalAddRules.courseRow, Modifier.padding(top = MekaSpace.xs).testTag(STUDY_ADD_COURSE_TAG), gold = GoalsPageGold.ADD_ROW_IS_GOLD) { adding = true }
    }
    if (adding) CourseAddSheetView(onAdd = onAdd, onClose = { adding = false })
}

/** The tag the screen tests find Study's "+ Add course" row by. */
const val STUDY_ADD_COURSE_TAG = "study-add-course"

/** A course on Goals: its ring, name, progress line and next lesson, and a chevron. */
@Composable
private fun CourseRow(c: StudyCourseView, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button, onClick = onOpen)
            .semantics(mergeDescendants = true) { contentDescription = "Open ${c.spoken}" }
            .minTouch().padding(vertical = MekaSpace.xs).testTag("study-course-${c.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MekaSpace.m),
    ) {
        CourseRing(c.fraction, "${c.pct}", 40.dp, 4.dp, null, gold = GoalsPageGold.RING_IS_GOLD)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
            Text(c.title, style = MekaType.cardTitle, color = Meka.colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            // A22: "Next: Pivot tables · Module 2: Core skills" breaks at its dot where it wraps, never ending a line on "·".
            DotListText(c.line, style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.testTag("study-line-${c.id}"))
            c.next?.let { DotListText(it, style = MekaType.caption, color = if (c.allDone) Meka.colors.success else Meka.colors.textTertiary, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("study-next-${c.id}")) }
        }
        Text("›", style = MekaType.body, color = studyInk(GoalsPageGold.LINK_IS_GOLD), modifier = Modifier.goldMark(GoalsPageGold.LINK_IS_GOLD))
    }
}

/** A progress ring sweeping to [fraction] from nothing as it appears (glides on later changes), the number inside; [gold] false on Goals. */
@Composable
private fun CourseRing(fraction: Float, label: String, size: Dp, width: Dp, sub: String?, gold: Boolean = true) {
    val reduced = Meka.reducedMotion
    var shown by remember { mutableStateOf(reduced) }
    LaunchedEffect(Unit) { shown = true }
    val fill by animateFloatAsState(if (shown) fraction.coerceIn(0f, 1f) else 0f, MekaMotion.appear(reduced), label = "study-ring")
    // Walk-through 2026-11-15, A21 and week 9 A15 (g06 6): the empty ring's track, seen in Light and Dark (LightInk.ringTrack).
    val track = os.meka.android.designsystem.LightInk.ringTrack(Meka.colors, Meka.theme.isDark)
    val accent = studyInk(gold)
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val stroke = Stroke(width = width.toPx(), cap = StrokeCap.Round)
            val inset = stroke.width / 2
            val arc = Size(this.size.width - stroke.width, this.size.height - stroke.width)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), arc, style = stroke)
            if (fill > 0f) drawArc(accent, -90f, fill * 360f, false, Offset(inset, inset), arc, style = stroke)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = if (sub == null) MekaType.caption else MekaType.nowTitle, color = if (sub == null) Meka.colors.textSecondary else Meka.colors.textPrimary)
            sub?.let { Text(it, style = MekaType.caption, color = Meka.colors.textTertiary) }
        }
    }
}

@Composable
private fun UndoLine(r: StudyRemoved, onUndo: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        os.meka.android.designsystem.ToastText(r.line, style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.weight(1f))
        UndoPill(Modifier.goldMark(StudyPageGold.LINK_IS_GOLD), "Undo: ${r.line}", studyInk(StudyPageGold.LINK_IS_GOLD), onClick = onUndo)
    }
}

/**
 * Goals → Study → a course (study plan, slice 1; mockup `docs/design/study/study-plan.dc.html`): the big ring with the
 * share done, the course's name, "5 of 24 lessons · about 18 h left" and the next lesson; LESSONS with the outline field
 * (paste the course outline: one lesson a line, "Module 2: Core skills" starts a module, "45 min" its length) and each
 * module folding on a tap with its count ("2 of 6", "Done" in green), its lessons in course order. A tick shows in the
 * same frame and moves the ring (the core's write runs after). Study fixes (Meka 2026-10-26 23:21: a long press had
 * deleted a lesson): a long press opens the lesson's sheet under it (rename, move to module, mark done, Delete after a
 * confirm, with Undo) or a module's menu (rename, delete after a confirm); "+ Add lesson" at the foot of each open module
 * and "+ Add module" (its name and first lessons) after the modules; Recently deleted (folded, Restore) under them.
 * Remove course asks first (Undo on Goals). Synced with the Mac.
 *
 * Week 8, A15 (core [StudyPageRules]): the page's help is behind the title's ⓘ, unfolding under the ring on the expand
 * spring (tick haptic; reduced motion: a fade).
 *
 * Motion: the header, ring and lessons stagger in; the ring sweeps round from the top on appear and glides on a tick
 * (appear spring); modules fold on the expand spring with the chevron turning; the ring of a lesson draws its check
 * (TickRing) and the title fades; the line under the field cross-fades (refused in amber). Haptics: light on a
 * tick and an add, a tick on a fold or a remove; sheets and confirms unfold on the expand spring. Reduced motion:
 * cross-fades only, the ring set at once.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun StudyPane(
    core: MekaCore, courseId: String, onClose: () -> Unit, onRemoved: (StudyRemoved) -> Unit,
    /** Week 9 A14: "‹ Goals" from the Goals page; Close when laid over Today. */
    backLabel: String = os.meka.core.domain.BackLabelRules.GOALS,
    /** Slice 3: how "From a screenshot" gets its words; null opens the photo picker and reads on the phone (tests hand words in). */
    readScreenshot: (((PictureRead) -> Unit) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val haptics = rememberMekaHaptics()
    val reduced = Meka.reducedMotion
    val all by core.studyView.collectAsState()
    val c = all.course(courseId)
    var said by remember { mutableStateOf<StudyAdded?>(null) }
    var removed by remember { mutableStateOf<StudyRemoved?>(null) }
    var outline by rememberSaveable(courseId) { mutableStateOf("") }
    var infoOpen by rememberSaveable(courseId) { mutableStateOf(false) }
    // Slice 3: the line a screenshot's read left under the field ("Reading the picture…", "Read 14 lessons…"), until Add.
    var scanned by remember(courseId) { mutableStateOf<String?>(null) }
    // Study beside its mockup: the dashed "+ Add lessons" row at the foot of LESSONS was tapped (the field opens there).
    var addTapped by rememberSaveable(courseId) { mutableStateOf(false) }
    // The tap's result in the next frame: what this screen ticked, until the view says the same.
    val pending = remember { mutableStateMapOf<String, Boolean>() }
    // Plan a lesson for a day: the day picked here (null = not planned), shown at once until the view says the same.
    val plannedTap = remember { mutableStateMapOf<String, Long?>() }
    val today = remember(all) { core.todayEpochDay() }
    // Modules folded or opened by hand; untouched, the first module not yet done is open and the rest folded.
    val opened = remember { mutableStateMapOf<String, Boolean>() }
    // Slice 2a: the plan's chips tapped here, worked out at once until the view says the same.
    var planTap by remember(courseId) { mutableStateOf(PlanTap()) }
    // Study fixes: the lesson whose sheet is open, the module whose menu is open, Recently deleted unfolded, and the
    // Remove course confirm.
    var sheet by remember(courseId) { mutableStateOf<String?>(null) }
    var moduleMenu by remember(courseId) { mutableStateOf<String?>(null) }
    var showDeleted by remember(courseId) { mutableStateOf(false) }
    var confirmCourse by remember(courseId) { mutableStateOf(false) }
    // Study fixes (3) slice 3: the lessons picked under "Select several" (null when not selecting), and the lessons a
    // "Pick a day…" date picker is open for.
    var selecting by remember(courseId) { mutableStateOf<Set<String>?>(null) }
    var pickFor by remember(courseId) { mutableStateOf<List<String>?>(null) }
    // Study fixes (2) rest, drag to reorder (2026-10-28): the lesson or module held by its grip (≡), how far it has
    // moved, a lesson row's height, where each module head on screen starts (root y) and where the held one began;
    // the new order is shown at once (per module, and the modules') until the view says the same.
    var dragLesson by remember(courseId) { mutableStateOf<String?>(null) }
    var dragModule by remember(courseId) { mutableStateOf<String?>(null) }
    var dragDy by remember(courseId) { mutableFloatStateOf(0f) }
    var rowPx by remember { mutableFloatStateOf(0f) }
    val headTops = remember(courseId) { mutableStateMapOf<String, Float>() }
    var dragTop by remember(courseId) { mutableFloatStateOf(0f) }
    val lessonOrder = remember(courseId) { mutableStateMapOf<String, List<String>>() }
    var moduleOrder by remember(courseId) { mutableStateOf<List<String>?>(null) }
    val gapPx = with(LocalDensity.current) { MekaSpace.xs.toPx() }
    // Slice 2b part 2, THIS WEEK: a row's Start or Done tapped here, shown at once (with the lessons it had then) until
    // the view says the same or the row's lessons change; Done's bar line with Undo.
    val weekTap = remember(courseId) { mutableStateMapOf<String, Pair<StudyWeekState, List<String>>>() }
    var sessionDone by remember(courseId) { mutableStateOf<StudyRemoved?>(null) }
    // Slice 2b rest: "Nudge me 10 minutes before" tapped here, shown at once until the view says the same.
    var nudgeTap by remember(courseId) { mutableStateOf<Boolean?>(null) }
    // Slice 2b rest: "Sunday check-in" tapped here, the same way.
    var checkinTap by remember(courseId) { mutableStateOf<Boolean?>(null) }
    BackHandler(onBack = {
        when {
            selecting != null -> selecting = null
            sheet != null || moduleMenu != null -> { sheet = null; moduleMenu = null }
            else -> onClose()
        }
    })
    LaunchedEffect(c) {
        val shown = c?.modules.orEmpty().flatMap { it.lessons }.associate { it.id to it.done }
        pending.keys.toList().forEach { id -> if (shown[id] == null || shown[id] == pending[id]) pending.remove(id) }
        val days = c?.modules.orEmpty().flatMap { it.lessons }.associate { it.id to it.plannedDay }
        plannedTap.keys.toList().forEach { id -> if (id !in days || days[id] == plannedTap[id]) plannedTap.remove(id) }
        c?.planInput?.let { planTap = planTap.settled(it) }
        if (nudgeTap == c?.nudge) nudgeTap = null
        if (checkinTap == c?.checkin) checkinTap = null
        val rows = c?.week.orEmpty().associateBy { it.key }
        weekTap.keys.toList().forEach { k ->
            val r = rows[k]; val t = weekTap[k]
            if (r == null || t == null || r.state == t.first || r.lessonIds != t.second) weekTap.remove(k)
        }
        val viewModules = c?.modules.orEmpty()
        if (moduleOrder == viewModules.map { it.key } || moduleOrder?.toSet() != viewModules.map { it.key }.toSet()) moduleOrder = null
        lessonOrder.keys.toList().forEach { k ->
            val ids = viewModules.firstOrNull { it.key == k }?.lessons?.map { it.id }
            if (ids == null || ids == lessonOrder[k] || ids.toSet() != lessonOrder[k]?.toSet()) lessonOrder.remove(k)
        }
    }
    // The modules as shown: the order dragged here first, until the view catches up.
    val shownModules = c?.modules.orEmpty().let { ms -> StudyOrder.apply(ms, moduleOrder, lessonOrder) }
    val dragFrom = dragLesson?.let { id -> shownModules.firstOrNull { m -> m.lessons.any { it.id == id } } }
    val lessonFrom = dragFrom?.lessons?.indexOfFirst { it.id == dragLesson } ?: -1
    val lessonTo = if (dragFrom == null) -1 else ChecklistRules.dropIndex(lessonFrom, dragDy, rowPx, dragFrom.lessons.size)
    val moduleFrom = dragModule?.let { k -> shownModules.indexOfFirst { it.key == k } } ?: -1
    val moduleTo = if (moduleFrom < 0) -1 else StudyOrder.moduleSlot(shownModules.map { it.key }, dragModule!!, headTops, dragTop + dragDy)
    var lastSlot by remember { mutableIntStateOf(-1) }
    val slot = if (lessonTo >= 0) lessonTo else moduleTo
    LaunchedEffect(slot) { if (slot >= 0 && lastSlot >= 0 && slot != lastSlot) haptics.tick(); lastSlot = slot }
    val placeLesson: (StudyModule, String, Int) -> Unit = { m, id, to ->
        val from = m.lessons.indexOfFirst { it.id == id }
        if (from >= 0 && to in m.lessons.indices && to != from) {
            lessonOrder[m.key] = m.lessons.map { it.id }.toMutableList().apply { add(to, removeAt(from)) }
            scope.launch { if (runCatching { core.placeStudyLesson(id, to) }.getOrNull() != true) lessonOrder.remove(m.key) }
        }
    }
    val placeModule: (StudyModule, Int) -> Unit = { m, to ->
        val keys = shownModules.map { it.key }
        val from = keys.indexOf(m.key)
        if (from >= 0 && to in keys.indices && to != from) {
            moduleOrder = keys.toMutableList().apply { add(to, removeAt(from)) }
            scope.launch { if (runCatching { core.placeStudyModule(courseId, m.name, to) }.getOrNull() != true) moduleOrder = null }
        }
    }
    LaunchedEffect(removed) { if (removed != null) { delay(TripRules.UNDO_MS); removed = null } }
    LaunchedEffect(sessionDone) { if (sessionDone != null) { delay(TripRules.UNDO_MS); sessionDone = null } }
    // Start marks the session on; Done ticks its lessons in the same frame, the core's line and Undo after.
    val onWeek: (StudyWeekRow, StudyWeekState) -> Unit = { row, state ->
        if (state == StudyWeekState.START) {
            haptics.tick()
            weekTap[row.key] = StudyWeekState.ON to row.lessonIds
            scope.launch { if (runCatching { core.startStudySession(row.key) }.isFailure) weekTap.remove(row.key) }
        } else if (state == StudyWeekState.ON) {
            haptics.light()
            weekTap[row.key] = StudyWeekState.DONE to row.lessonIds
            row.lessonIds.forEach { pending[it] = true }
            scope.launch {
                val r = runCatching { core.finishStudySession(row.key) }
                r.getOrNull()?.let { sessionDone = it.takeIf { d -> d.token.isNotEmpty() } }
                if (r.isFailure) { weekTap.remove(row.key); row.lessonIds.forEach { pending.remove(it) } }
            }
        }
    }
    val tick: (StudyLessonRow, Boolean) -> Unit = { row, done ->
        haptics.light()
        pending[row.id] = done
        scope.launch { if (runCatching { core.tickStudyLesson(row.id, done) }.isFailure) pending.remove(row.id) }
    }
    val add: () -> Unit = {
        val text = outline
        if (text.isNotBlank()) scope.launch {
            val r = runCatching { core.addStudyLessons(courseId, text) }.getOrNull()
            if (r?.refused == false) { haptics.light(); outline = "" } else haptics.reject()
            said = r
            scanned = null
        }
    }
    val context = LocalContext.current
    val onRead: (PictureRead) -> Unit = { r ->
        said = null
        when (r) {
            is PictureRead.Words -> {
                val scan = StudyScanRules.scan(r.text)
                if (scan.found) { haptics.light(); outline = StudyScanRules.merge(outline, scan) } else haptics.reject()
                scanned = scan.line
            }
            is PictureRead.NoWords -> { haptics.reject(); scanned = r.line }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) scanned = null
        else scope.launch { onRead(runCatching { PictureReader.read(context, uri) }.getOrElse { PictureRead.NoWords(PictureTextRules.COULD_NOT_OPEN_LINE) }) }
    }
    val fromScreenshot: () -> Unit = {
        haptics.light(); said = null; scanned = PictureTextRules.READING_LINE
        val pick = readScreenshot
        if (pick != null) pick(onRead)
        else runCatching { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
            .onFailure { scanned = PictureTextRules.COULD_NOT_OPEN_LINE }
    }
    val added: (StudyAdded?) -> Unit = { r ->
        if (r?.refused == false) haptics.light() else haptics.reject()
        said = r
    }
    val choose: (PlanTap, suspend () -> Boolean) -> Unit = { next, write ->
        haptics.light()
        val before = planTap
        planTap = next
        scope.launch { if (runCatching { write() }.isFailure) planTap = before }
    }
    var planSheet by remember(courseId) { mutableStateOf<PlanSheet?>(null) }
    // A choice in a plan sheet is its chip's key; it is shown at once ([PlanTap]) and written after, as the chips were.
    val choosePlan: (PlanSheet, StudyPlanInput, String) -> Unit = { open, input, name ->
        when (open) {
            PlanSheet.FINISH -> StudyPlanChoiceRules.finishNamed(name)?.let { day ->
                if (day != input.finishByDay) choose(planTap.copy(finish = day)) { core.setStudyFinish(courseId, day) }
            }
            PlanSheet.SESSION -> StudyPlanChoiceRules.sessionNamed(name)?.let { mins ->
                if (mins != input.sessionMins) choose(planTap.copy(session = mins)) { core.setStudySession(courseId, mins) }
            }
            PlanSheet.SLOTS -> StudyPlanChoiceRules.slotTapped(input, name)?.let { (key, on) ->
                choose(planTap.copy(slots = if (on) input.slots + key else input.slots - key)) { core.setStudySlot(courseId, key, on) }
            }
        }
    }
    // Plan a lesson (or several) for a day: shown at once, the core's line on the bar after; a failed write puts it back.
    val planDay: (List<String>, Long?) -> Unit = { ids, day ->
        if (day != null && !StudyRules.plannable(day, today)) {
            haptics.reject()
            said = StudyAdded(StudyRules.PICK_REFUSED, 0, refused = true)
        } else if (ids.isNotEmpty()) {
            haptics.light()
            ids.forEach { plannedTap[it] = day }
            scope.launch {
                val line = runCatching { if (ids.size == 1) core.planStudyLesson(ids.single(), day) else core.planStudyLessons(ids, day) }
                line.getOrNull()?.let { said = StudyAdded(it, 0, refused = false) }
                if (line.isFailure) ids.forEach { plannedTap.remove(it) }
            }
        }
    }
    val fieldOpen = StudyBesideRules.fieldOpen(c?.total ?: 0, addTapped, outline, scanned != null)
    val saidColor by animateColorAsState(
        if (said?.refused == true) studyWarning() else Meka.colors.textSecondary, MekaMotion.appear(reduced), label = "study-said",
    )

    // Unfolded, the course keeps a phone-like column (the design is drawn at phone width) centred on the page.
    // Walk-through 2026-11-15 A19 (g4b 6): the selection bar rose over the list and hid the foot of a module's card; it
    // now sits under the list in the same column, so the list ends where the bar begins and nothing is covered.
    Box(Modifier.fillMaxSize().background(Meka.colors.background), contentAlignment = Alignment.TopCenter) {
    Column(Modifier.widthIn(max = 600.dp).fillMaxHeight()) {
    LazyColumn(
        Modifier.fillMaxWidth().weight(1f).testTag("study-pane"),
        contentPadding = PaddingValues(start = MekaSpace.gutter, end = MekaSpace.gutter, top = MekaSpace.l, bottom = MekaSpace.l),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        item(key = "back") {
            // Walk-through 2026-12-06 A15: the page's one gold is the next session's button ([StudyPageGold]); the back link
            // reads in the page's ink.
            Text(backLabel, style = MekaType.itemMeta, color = studyInk(StudyPageGold.LINK_IS_GOLD),
                modifier = Modifier.clickable(role = Role.Button) { haptics.tick(); onClose() }.semantics { contentDescription = if (backLabel == os.meka.core.domain.BackLabelRules.GOALS) os.meka.core.domain.BackLabelRules.GOALS_SPOKEN else backLabel }.minTouch().goldMark(StudyPageGold.LINK_IS_GOLD))
        }
        if (c == null) {
            item(key = "gone") { Text(studyShown(StudyRules.GONE), style = MekaType.body, color = Meka.colors.textSecondary) }
            return@LazyColumn
        }
        val lessons = c.modules.flatMap { it.lessons }
        val done = lessons.count { pending[it.id] ?: it.done }
        val plan = if (planTap.isEmpty) c.plan else StudyRules.plan(planTap.applyTo(c.planInput))
        val total = lessons.size
        val pct = if (total == 0) 0 else (done * 100 + total / 2) / total
        item(key = "head") {
            Column(Modifier.fillMaxWidth().appear(rememberAppearance(0))) {
            Row(
                Modifier.fillMaxWidth()
                    .semantics(mergeDescendants = true) { contentDescription = "${c.title}, $pct percent done, ${c.line}" + (c.next?.let { ", $it" } ?: "") },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MekaSpace.l),
            ) {
                // Week 9 A15 (g08 6): the ring says how far along, not a thing to tap: the strong ink; Start keeps the gold.
                Box(Modifier.testTag(STUDY_COURSE_RING_TAG).goldMark(StudyPageGold.RING_IS_GOLD)) {
                    CourseRing(if (total == 0) 0f else done.toFloat() / total, "$pct%", 96.dp, 8.dp, "done", gold = StudyPageGold.RING_IS_GOLD)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                    // Week 8, A15 (g4b 4): the page's help is all behind the title's ⓘ ([StudyPageRules]); the title sits beside
                    // the ring, so the help unfolds under them both.
                    LifePageHeader(c.title, "", infoOpen, infoHere = false, onInfo = { haptics.tick(); infoOpen = !infoOpen }, onAdd = null)
                    DotListText(c.line, style = MekaType.caption, color = Meka.colors.textSecondary)
                    c.next?.let { DotListText(it, style = MekaType.captionStrong, color = if (c.allDone) Meka.colors.success else studyInk(StudyPageGold.NEXT_IS_GOLD), modifier = Modifier.testTag("study-head-next").goldMark(StudyPageGold.NEXT_IS_GOLD && !c.allDone)) }
                    Crossfade(plan.status, animationSpec = MekaMotion.appear(reduced), label = "study-status") { st ->
                        st?.let { Text(studyShown(it), style = MekaType.caption, color = if (plan.behind) studyInk(StudyPageGold.BEHIND_IS_GOLD) else Meka.colors.success, modifier = Modifier.testTag("study-status").goldMark(plan.behind && StudyPageGold.BEHIND_IS_GOLD)) }
                    }
                }
            }
            LifePageInfo(StudyPageRules.info(c, plan, mac = false), infoOpen, Modifier.padding(top = MekaSpace.m))
            }
        }
        if (total > 0 && !c.allDone) item(key = "plan") {
            // Walk-through week 5, A17: the plan's choices are rows opening sheets, not open chip rows.
            val input = if (planTap.isEmpty) c.planInput else planTap.applyTo(c.planInput)
            PlanCard(
                plan, input,
                Modifier.padding(top = MekaSpace.l).appear(rememberAppearance(1)),
                onOpen = { planSheet = it },
                // Walk-through 2026-12-01 A15 (g4b 6): the length the line says fits every lesson is one tap away; it
                // goes the moment the plan is taken there (the tap shows at once, the write after).
                fitsAll = c.fitsAll?.takeIf { it > input.sessionMins },
                onFit = { mins -> choose(planTap.copy(session = mins)) { core.setStudySession(courseId, mins) } },
                // Walk-through 2026-12-06 A15: gold only while no session in the week waits to start.
                fitGold = StudyPageGold.gold(
                    c.week.map { r -> if (r.button == null) null else weekTap[r.key]?.first ?: r.state },
                    fitShown = c.fitsAll?.takeIf { it > input.sessionMins } != null,
                ) == StudyPageGold.Gold.FIT,
            )
        }
        if (c.week.isNotEmpty()) item(key = "week") {
            WeekCard(
                c.week, weekTap, sessionDone, Modifier.padding(top = MekaSpace.l).appear(rememberAppearance(1)), onWeek,
                label = c.weekLabel,
                nudge = nudgeTap ?: c.nudge,
                onNudge = {
                    val on = !(nudgeTap ?: c.nudge)
                    haptics.tick(); nudgeTap = on
                    scope.launch { if (runCatching { core.setStudyNudge(courseId, on) }.getOrNull() == null) nudgeTap = null }
                },
                checkin = checkinTap ?: c.checkin,
                onCheckin = {
                    val on = !(checkinTap ?: c.checkin)
                    haptics.tick(); checkinTap = on
                    scope.launch { if (runCatching { core.setStudyCheckin(courseId, on) }.getOrNull() == null) checkinTap = null }
                },
                onUndo = { r ->
                    haptics.light(); sessionDone = null
                    scope.launch { runCatching { core.undoStudySessionDone(r.token) } }
                },
            )
        }
        item(key = "lessons-label") { SectionLabel("Lessons", Modifier.padding(top = MekaSpace.l).appear(rememberAppearance(1))) }
        // Study beside its mockup: the course's lines ("Added …", "Planned …") and Undo stay under LESSONS; the outline field
        // moved to the foot of the list behind the dashed "+ Add lessons" row (StudyBesideRules.fieldOpen).
        item(key = "field") {
            Column(Modifier.appear(rememberAppearance(1)), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                AnimatedVisibility(said != null && !fieldOpen, enter = unfold(), exit = fold()) {
                    Crossfade(said?.line.orEmpty(), animationSpec = MekaMotion.appear(reduced), label = "study-said-top") { line ->
                        // Week 9 A11 (g08 11): one raised card, not a loose caption under LESSONS (`StudyBesideRules.SAID_IN_CARD`).
                        Box(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised)
                                .lightCardEdge(RoundedCornerShape(MekaRadius.m)).testTag(STUDY_SAID_CARD_TAG)
                                .padding(horizontal = StudyBesideRules.SAID_PAD_H_DP.dp, vertical = StudyBesideRules.SAID_PAD_V_DP.dp),
                        ) {
                            Text(studyShown(line), style = MekaType.caption, color = saidColor, modifier = Modifier.testTag("study-said"))
                        }
                    }
                }
                AnimatedVisibility(
                    visible = removed != null,
                    enter = if (reduced) fadeIn() else fadeIn() + expandVertically(),
                    exit = if (reduced) fadeOut() else fadeOut() + shrinkVertically(),
                ) {
                    removed?.let { r ->
                        UndoLine(r) {
                            haptics.light(); removed = null
                            scope.launch { runCatching { core.undoStudyRemoval(r.token) } }
                        }
                    }
                }
            }
        }
        val firstOpen = shownModules.firstOrNull { m -> m.lessons.any { !(pending[it.id] ?: it.done) } }?.key
        val moduleNames = shownModules.map { it.name }
        val canDrag = selecting == null
        shownModules.forEachIndexed { mi, m ->
            // A held module folds while it's dragged (its lessons travel with it once let go).
            val open = (opened[m.key] ?: (m.key == firstOpen)) && dragModule != m.key
            item(key = "module-${m.key}") {
                val held = dragModule == m.key
                DisposableEffect(m.key) { onDispose { headTops.remove(m.key) } }
                ModuleHead(
                    m, open, pending,
                    Modifier.then(if (held) Modifier else Modifier.animateItem())
                        .onGloballyPositioned { if (dragModule != m.key) headTops[m.key] = it.positionInRoot().y },
                    onToggle = { haptics.tick(); opened[m.key] = !open },
                    onHold = { haptics.tick(); sheet = null; moduleMenu = if (moduleMenu == m.key) null else m.key },
                    grip = if (canDrag && shownModules.size > 1) Grip(
                        label = StudyRules.gripLabel(m.name),
                        dy = if (held) dragDy else 0f, lifted = held,
                        onStart = { haptics.light(); sheet = null; moduleMenu = null; dragTop = headTops[m.key] ?: 0f; dragDy = 0f; dragModule = m.key; lastSlot = mi },
                        onDrag = { dragDy += it },
                        onEnd = {
                            if (moduleTo >= 0 && moduleTo != mi) placeModule(m, moduleTo)
                            dragModule = null; dragDy = 0f
                        },
                        onUp = if (mi > 0) ({ haptics.tick(); placeModule(m, mi - 1) }) else null,
                        onDown = if (mi < shownModules.size - 1) ({ haptics.tick(); placeModule(m, mi + 1) }) else null,
                    ) else null,
                    dropAbove = dragModule != null && !held && StudyOrder.dropsAbove(shownModules.map { it.key }, dragModule!!, moduleTo, m.key),
                )
            }
            if (moduleMenu == m.key) item(key = "module-menu-${m.key}") {
                ModuleMenu(
                    m, Modifier.animateItem(),
                    onRename = { name, said ->
                        scope.launch {
                            val ok = runCatching { core.renameStudyModule(courseId, m.name, name) }.getOrNull() == true
                            if (ok) { haptics.light(); moduleMenu = null } else haptics.reject()
                            said(if (ok) null else StudyRules.NAME_NOT_READ)
                        }
                    },
                    onDelete = {
                        haptics.tick(); moduleMenu = null
                        scope.launch { runCatching { core.removeStudyModule(courseId, m.name) }.getOrNull()?.let { removed = it } }
                    },
                    onDone = { moduleMenu = null },
                )
            }
            if (open) {
                m.lessons.forEachIndexed { li, row ->
                    item(key = "lesson-${row.id}") {
                        val held = dragLesson == row.id
                        // The rows a held lesson passes make room on the replan spring; let go, they sit at once.
                        val shift = when {
                            dragFrom?.key != m.key || held || lessonFrom < 0 -> 0f
                            lessonFrom < lessonTo && li in (lessonFrom + 1)..lessonTo -> -rowPx
                            lessonTo < lessonFrom && li in lessonTo until lessonFrom -> rowPx
                            else -> 0f
                        }
                        val slide = remember { Animatable(0f) }
                        LaunchedEffect(shift, dragLesson == null) { if (dragLesson == null) slide.snapTo(0f) else slide.animateTo(shift, MekaMotion.replan(reduced)) }
                        LessonRow(
                            row, pending[row.id] ?: row.done,
                            if (plannedTap.containsKey(row.id)) plannedTap[row.id]?.let { StudyRules.plannedLabel(it, today) } else row.planned,
                            row.late && !plannedTap.containsKey(row.id),
                            Modifier.then(if (dragLesson != null) Modifier else Modifier.animateItem())
                                .graphicsLayer { translationY = if (held) 0f else slide.value },
                            grip = if (canDrag && m.lessons.size > 1) Grip(
                                label = StudyRules.gripLabel(row.title),
                                dy = if (held) dragDy else 0f, lifted = held,
                                onStart = { haptics.light(); sheet = null; moduleMenu = null; dragDy = 0f; dragLesson = row.id; lastSlot = li },
                                onDrag = { dragDy += it },
                                onEnd = {
                                    val to = ChecklistRules.dropIndex(li, dragDy, rowPx, m.lessons.size)
                                    placeLesson(m, row.id, to)
                                    dragLesson = null; dragDy = 0f
                                },
                                onUp = if (li > 0) ({ haptics.tick(); placeLesson(m, row.id, li - 1) }) else null,
                                onDown = if (li < m.lessons.size - 1) ({ haptics.tick(); placeLesson(m, row.id, li + 1) }) else null,
                            ) else null,
                            onMeasured = { if (it > 0f) rowPx = it + gapPx },
                            onTick = { tick(row, it) },
                            onHold = { haptics.tick(); moduleMenu = null; sheet = if (sheet == row.id) null else row.id },
                            selected = selecting?.let { row.id in it },
                            onSelect = { haptics.tick(); selecting = selecting?.let { if (row.id in it) it - row.id else it + row.id } },
                        )
                    }
                    if (sheet == row.id) item(key = "lesson-sheet-${row.id}") {
                        LessonSheet(
                            row, m.name, moduleNames, pending[row.id] ?: row.done, today,
                            if (plannedTap.containsKey(row.id)) plannedTap[row.id] else row.plannedDay, Modifier.animateItem(),
                            onPlan = { key ->
                                if (key == StudyRules.PICK_KEY) pickFor = listOf(row.id)
                                else planDay(listOf(row.id), key.toLongOrNull())
                            },
                            onSelect = { haptics.tick(); sheet = null; moduleMenu = null; selecting = setOf(row.id) },
                            onName = { name, said ->
                                scope.launch {
                                    val ok = runCatching { core.renameStudyLesson(row.id, name) }.getOrNull() == true
                                    if (ok) haptics.light() else haptics.reject()
                                    said(if (ok) null else StudyRules.NAME_NOT_READ)
                                }
                            },
                            onModule = { to -> sheet = null; opened[StudyRules.moduleKey(courseId, to)] = true; scope.launch { runCatching { core.moveStudyLesson(row.id, to) } } },
                            onTick = { tick(row, it) },
                            onDelete = {
                                haptics.tick(); sheet = null
                                scope.launch { runCatching { core.removeStudyLesson(row.id) }.getOrNull()?.let { removed = it } }
                            },
                            onDone = { sheet = null },
                        )
                    }
                }
                item(key = "add-into-${m.key}") {
                    AddInto(m, Modifier.animateItem()) { text ->
                        scope.launch { added(runCatching { core.addStudyLessonsTo(courseId, m.name, text) }.getOrNull()) }
                    }
                }
            }
        }
        item(key = "add-module") {
            // A held module let go here lands last: the gold line shows above "+ Add module".
            val last = moduleFrom >= 0 && moduleTo == shownModules.size - 1 && moduleTo != moduleFrom
            val line by animateFloatAsState(if (last) 1f else 0f, MekaMotion.appear(reduced), label = "study-module-drop-last")
            val accent = Meka.colors.accent
            AddModule(Modifier.animateItem().padding(top = MekaSpace.xs).drawBehind {
                if (line > 0f) drawLine(accent.copy(alpha = line), Offset(0f, 0f), Offset(size.width, 0f), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            }) { name, text ->
                scope.launch {
                    val r = runCatching { core.addStudyModule(courseId, name, text) }.getOrNull()
                    added(r)
                    r?.refused == false
                }
            }
        }
        item(key = "add-lessons") {
            Column(Modifier.animateItem().padding(top = MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                AnimatedVisibility(!fieldOpen, enter = unfold(), exit = fold()) {
                    AddLessonsRow { haptics.tick(); addTapped = true }
                }
                AnimatedVisibility(fieldOpen, enter = unfold(), exit = fold()) {
                    Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                        OutlineField(outline, { outline = it }, add)
                        ScreenshotAction(fromScreenshot)
                        Crossfade(scanned ?: said?.line ?: StudyRules.ADD_LESSONS_NOTE, animationSpec = MekaMotion.appear(reduced), label = "study-added") { line ->
                            Text(studyShown(line), style = MekaType.caption, color = if (said != null || scanned != null) saidColor else Meka.colors.textTertiary)
                        }
                    }
                }
            }
        }
        if (c.deleted.isNotEmpty()) {
            item(key = "deleted-head") {
                DeletedHead(c.deleted.size, showDeleted, Modifier.animateItem().padding(top = MekaSpace.l)) { haptics.tick(); showDeleted = !showDeleted }
            }
            if (showDeleted) items(c.deleted, key = { "deleted-${it.id}" }) { d ->
                DeletedRow(d, Modifier.animateItem()) {
                    haptics.light()
                    scope.launch { runCatching { core.restoreStudyLesson(d.id) } }
                }
            }
        }
        item(key = "note") {
            Column(Modifier.animateItem().padding(top = MekaSpace.l), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                RemovePill("Remove ${c.title} and its lessons", Modifier.testTag("study-remove-course"), label = "Remove course") {
                    haptics.tick(); confirmCourse = !confirmCourse
                }
                AnimatedVisibility(confirmCourse, enter = unfold(), exit = fold()) {
                    ConfirmRow(StudyRules.confirmRemoveCourse(c.title, c.total), "Remove", "study-remove-course-confirm", onYes = {
                        haptics.tick(); confirmCourse = false
                        scope.launch { runCatching { core.removeStudyCourse(courseId) }.getOrNull()?.let { onRemoved(it); onClose() } }
                    }, onNo = { confirmCourse = false })
                }
            }
        }
    }
    // Study fixes (3) slice 3: the selection bar slides up from the foot while lessons are being picked (A19: under
    // the list, which gives up the room as the bar unfolds).
    AnimatedVisibility(
        visible = selecting != null && c != null,
        enter = if (reduced) fadeIn(MekaMotion.appear(true)) else fadeIn() + expandVertically(expandFrom = Alignment.Top),
        exit = if (reduced) fadeOut(MekaMotion.appear(true)) else fadeOut() + shrinkVertically(shrinkTowards = Alignment.Top),
    ) {
        val picked = selecting.orEmpty()
        SelectBar(
            picked.size, today,
            onChoose = { key ->
                when {
                    picked.isEmpty() -> haptics.reject()
                    key == StudyRules.PICK_KEY -> pickFor = picked.toList()
                    else -> { planDay(picked.toList(), key.toLongOrNull()); selecting = null }
                }
            },
            onCancel = { haptics.tick(); selecting = null },
        )
    }
    }
    }
    pickFor?.let { ids ->
        DayPickerDialog(
            initialDay = today + StudyRules.PLAN_DAYS,
            onPick = { day -> planDay(ids, day); if (StudyRules.plannable(day, today)) selecting = null },
            onDismiss = { pickFor = null },
        )
    }
    // Walk-through week 5, A17: a plan row's sheet. Finish by and Each session save a choice and close; When you can
    // study lights or dims each time and stays open until Done (the sheet gives its own tick haptic).
    val open = planSheet
    if (open != null && c != null) {
        val input = if (planTap.isEmpty) c.planInput else planTap.applyTo(c.planInput)
        val choices = when (open) {
            PlanSheet.FINISH -> StudyPlanChoiceRules.finishSheet(input)
            PlanSheet.SESSION -> StudyPlanChoiceRules.sessionSheet(input)
            PlanSheet.SLOTS -> StudyPlanChoiceRules.slotsSheet(input)
        }
        NotifyChoiceSheetView(choices, onChoose = { name -> choosePlan(open, input, name) }, onClose = { planSheet = null }, several = open == PlanSheet.SLOTS)
    }
}

/** The plan row whose sheet is open (walk-through week 5, A17). */
internal enum class PlanSheet { FINISH, SESSION, SLOTS }

/**
 * Study fixes (3) slice 3: the bar under the lessons while several are picked: "3 lessons selected" and Cancel, then
 * one row, **Plan for · Choose a day ›** (walk-through 2026-12-01 A19: not nine chips), opening a sheet with the week,
 * Pick a day… and Not planned, each saying where the lessons then show. With nothing picked the row is dimmed and says
 * to pick lessons first. Motion: the sheet rises over a fading scrim (reduced motion: a cross-fade).
 */
@Composable
private fun SelectBar(n: Int, today: Long, onChoose: (String) -> Unit, onCancel: () -> Unit) {
    val reduced = Meka.reducedMotion
    var open by remember { mutableStateOf(false) }
    if (open && n > 0) NotifyChoiceSheetView(StudyLessonChoiceRules.selectSheet(n, today), onChoose = onChoose, onClose = { open = false })
    Column(
        // A19 (g4b 6): the bar is a card (surface, with a hairline edge) under the list.
        Modifier.fillMaxWidth().padding(MekaSpace.m).clip(RoundedCornerShape(MekaRadius.l))
            .background(Meka.colors.surface).border(1.dp, os.meka.android.designsystem.LightInk.barTrack(Meka.colors, Meka.theme.isDark), RoundedCornerShape(MekaRadius.l))
            .padding(MekaSpace.m).testTag("study-select-bar"),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Crossfade(StudyRules.selectedLine(n), animationSpec = MekaMotion.appear(reduced), label = "study-selected", modifier = Modifier.weight(1f)) { line ->
                Text(line, style = MekaType.itemMeta, color = Meka.colors.textPrimary, modifier = Modifier.testTag("study-selected"))
            }
            SmallPill(StudyRules.CANCEL, studyInk(StudyPageGold.LINK_IS_GOLD), "Stop selecting",
                Modifier.goldMark(StudyPageGold.LINK_IS_GOLD).testTag("study-select-cancel"), compact = true, onClick = onCancel)
        }
        NotifyChoiceRowView(StudyLessonChoiceRules.selectRow(n), Modifier.testTag("study-select-plan"), raised = true, enabled = n > 0) { open = true }
    }
}

/**
 * THIS WEEK (slice 2b part 2, mockup): the course's study sessions from today for a week, one row a day: the day and
 * time, the lessons ("Pivot tables + 1 more · 1 h 15"), where ("Train morning"), and Start → Done → a quiet green Done.
 * A tap shows in the same frame ([taps]); the row's fill and the button's colour glide, the lines cross-fade.
 */
@Composable
private fun WeekCard(
    rows: List<StudyWeekRow>, taps: Map<String, Pair<StudyWeekState, List<String>>>, done: StudyRemoved?, modifier: Modifier,
    onTap: (StudyWeekRow, StudyWeekState) -> Unit, onUndo: (StudyRemoved) -> Unit,
    nudge: Boolean = true, onNudge: () -> Unit = {},
    checkin: Boolean = true, onCheckin: () -> Unit = {},
    label: String = StudyWeekRules.LABEL,
) {
    val reduced = Meka.reducedMotion
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.l)).background(Meka.colors.surface).lightCardEdge(RoundedCornerShape(MekaRadius.l))
            .padding(StudyBesideRules.CARD_PAD_DP.dp).testTag("study-week"),
    ) {
        // Walk-through 2026-12-01 A15: "Next 7 days" once the rows run into next week.
        SectionLabel(label)
        // Walk-through 2026-12-06 A15: the page's one gold is the session on now, else the first to start.
        val goldRow = StudyPageGold.sessionRow(rows.map { r -> if (r.button == null) null else taps[r.key]?.first ?: r.state })
        // Walk-through 2026-12-20 A5 (g08 3): on the cover the day column left the name a third of the row.
        BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth < StudyWeekRules.COMPACT_BELOW_DP.dp
        Column {
        rows.forEach { row ->
            val state = taps[row.key]?.first ?: row.state
            val note = if (state == StudyWeekState.ON) row.note ?: "On now" else null
            Row(
                // A15 (g4b 9): "Evening" sat jammed under a two-line row; each row gets a little air above and below.
                Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = MekaSpace.xxs).testTag("study-week-${row.day}")
                    .semantics(mergeDescendants = true) { contentDescription = row.spoken + if (state == StudyWeekState.DONE && row.state != StudyWeekState.DONE) ", done" else "" },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MekaSpace.m),
            ) {
                if (!compact) Column(Modifier.widthIn(min = 52.dp)) {
                    Text(row.dayLabel, style = MekaType.caption, color = Meka.colors.textSecondary)
                    row.time?.let { Text(it, style = MekaType.captionStrong, color = Meka.colors.textPrimary) }
                }
                Column(Modifier.weight(1f)) {
                    DotListText(
                        // Walk-through 2026-11-08 A9: "Welcome and se…" cut the lesson's name; it wraps to a second line.
                        // A15 (g4b 9): held whole, "and setup · 30 min" is wider than this narrow column and broke
                        // mid-word (CI run 44027724729), so the lesson's name wraps as it is.
                        // Walk-through 2026-12-01 A15 (g4b 6): two lines cut "Welcome and setup + 2 more ·…"; the row
                        // grows instead and breaks at its dot ("Charts that say something / 40 min"), never mid-word.
                        // Walk-through 2026-12-20 A5 (g08 3): the length moved down to the place line, so the
                        // lesson's name keeps the first line ("Welcome and setup", not "Welcome and / setup · 30 min").
                        row.title, style = MekaType.body,
                        color = if (row.catchUp) Meka.colors.textTertiary else Meka.colors.textPrimary,
                        spoken = false,
                    )
                    Crossfade(note?.let { if (compact) "${row.dayLabel} · $it" else it } ?: if (compact) row.compactSub else row.sub, animationSpec = MekaMotion.appear(reduced), label = "study-week-where") { line ->
                        // A calendar session's own title after the length wraps at its dots, never cut.
                        DotListText(line, style = MekaType.caption, color = if (note != null) studyInk(StudyPageGold.NOTE_IS_GOLD) else Meka.colors.textSecondary, spoken = false)
                    }
                }
                if (row.button != null) WeekButton(state, row, gold = rows.indexOf(row) == goldRow) { onTap(row, state) }
            }
        }
        }
        }
        AnimatedVisibility(done != null, enter = unfold(), exit = fold()) {
            done?.let { r -> UndoLine(r) { onUndo(r) } }
        }
        NudgeRow(nudge, onNudge)
        NudgeRow(checkin, onCheckin, StudyCheckinRules.TOGGLE, StudyCheckinRules.TOGGLE_SUB, "study-checkin")
    }
}

/**
 * Slice 2b rest (mockup's toggle): "Nudge me 10 minutes before · A card from Obi, not out loud" with an On/Off pill whose
 * fill glides; synced, so the Mac's follows. Also "Sunday check-in · How the week went, and next week's sessions".
 */
@Composable
private fun NudgeRow(
    on: Boolean, onClick: () -> Unit,
    label: String = StudyNudgeRules.TOGGLE, sub: String = StudyNudgeRules.TOGGLE_SUB, tag: String = "study-nudge",
) {
    val reduced = Meka.reducedMotion
    // Walk-through 2026-12-06 A15: On is the raised fill ringed in the strong ink, not a gold fill beside the session's Start.
    val gold = on && StudyPageGold.PILL_IS_GOLD
    val bg by animateColorAsState(if (gold) Meka.colors.accent else Meka.colors.surfaceRaised, MekaMotion.appear(reduced), label = "study-nudge-pill")
    val ring by animateColorAsState(if (on && !gold) Meka.colors.textPrimary else Color.Transparent, MekaMotion.appear(reduced), label = "study-nudge-ring")
    Row(
        Modifier.fillMaxWidth().padding(top = MekaSpace.xs).clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Switch, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "$label. $sub"; stateDescription = if (on) "On" else "Off" }
            .minTouch().padding(vertical = MekaSpace.xxs).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MekaSpace.m),
    ) {
        Column(Modifier.weight(1f)) {
            // Found and fixing week 10, A7 (g10 8): laid for its width, so the cover never reads "Nudge me 10 minutes / before".
            EasedText(label, style = MekaType.body, color = Meka.colors.textPrimary)
            Text(studyShown(sub), style = MekaType.caption, color = Meka.colors.textSecondary)
        }
        // The word changes in the tap's own frame (a Crossfade composed the new word a frame late now and then: the
        // nudge test's flake on ci run 43590269192); the pill's fill and the word's colour glide as before.
        val fg by animateColorAsState(if (gold) Meka.colors.onAccent else if (on) Meka.colors.textPrimary else Meka.colors.textSecondary, MekaMotion.appear(reduced), label = "study-nudge-word")
        Text(if (on) "On" else "Off", style = MekaType.captionStrong, color = fg,
            modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill)).background(bg).border(1.5.dp, ring, RoundedCornerShape(MekaRadius.pill))
                .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs).goldMark(gold))
    }
}

/**
 * Start (accent text on a raised pill), Done while on (filled accent), and Done once ticked (green, does nothing).
 * Walk-through 2026-12-06 A15: only the [gold] row's button (the page's one gold) is in the accent; the others' words are
 * in the strong ink on the raised pill.
 */
@Composable
private fun WeekButton(state: StudyWeekState, row: StudyWeekRow, gold: Boolean, onClick: () -> Unit) {
    val reduced = Meka.reducedMotion
    val bg by animateColorAsState(
        when (state) {
            StudyWeekState.START -> Meka.colors.surfaceRaised
            StudyWeekState.ON -> if (gold) Meka.colors.accent else Meka.colors.surfaceRaised
            StudyWeekState.DONE -> Meka.colors.success.copy(alpha = 0.16f)
        }, MekaMotion.appear(reduced), label = "study-week-button",
    )
    val fg = when (state) {
        StudyWeekState.START -> studyInk(gold)
        StudyWeekState.ON -> if (gold) Meka.colors.onAccent else Meka.colors.textPrimary
        StudyWeekState.DONE -> Meka.colors.success
    }
    val label = if (state == StudyWeekState.START) StudyWeekRules.START else StudyWeekRules.DONE
    Box(
        // Walk-through 2026-12-01 A21: the tap is the whole 48 dp line (it was the 31 dp pill drawn inside it).
        Modifier.clip(RoundedCornerShape(MekaRadius.pill))
            .then(if (state == StudyWeekState.DONE) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick))
            .semantics(mergeDescendants = true) { contentDescription = if (state == StudyWeekState.START) "Start ${row.dayLabel}'s session" else if (state == StudyWeekState.ON) "Done, tick ${row.lessonIds.size} lessons" else "Session done" }
            .goldMark(gold && state != StudyWeekState.DONE).minTouch().testTag("study-week-button-${row.day}"),
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(label, animationSpec = MekaMotion.appear(reduced), label = "study-week-label") { l ->
            Text(l, style = MekaType.captionStrong, color = fg, maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill)).background(bg).padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs))
        }
    }
}

/**
 * The plan's choices tapped on this screen (slice 2a): applied to the view's [StudyPlanInput] so the card answers in
 * the same frame, and dropped one by one as the view catches up.
 */
internal data class PlanTap(val finish: Long? = null, val session: Int? = null, val slots: Set<String>? = null) {
    val isEmpty get() = finish == null && session == null && slots == null

    fun applyTo(i: StudyPlanInput): StudyPlanInput {
        var x = i
        if (finish != null && finish != i.finishByDay) x = x.withFinish(finish)
        if (session != null) x = x.withSession(session)
        if (slots != null) x = x.copy(slots = slots)
        return x
    }

    fun settled(i: StudyPlanInput) = PlanTap(
        finish.takeIf { it != i.finishByDay }, session.takeIf { it != i.sessionMins }, slots.takeIf { it != i.slots },
    )
}

/**
 * YOUR PLAN (slice 2a, mockup): Finish by, Each session and When you can study, each one card row saying what's chosen
 * that opens its sheet (walk-through week 5, A17: they were open chip rows); then "4 sessions a week" in
 * the strong ink with "2 h 24 a week · 19 lessons left", how the plan stands in one line ("Fits · 2 spare sessions a week"
 * in green) and, only when it doesn't fit, Obi's line saying what to change. A choice shows in the same frame (the row's value and the lines cross-fade).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlanCard(
    plan: StudyPlanView, input: StudyPlanInput, modifier: Modifier, onOpen: (PlanSheet) -> Unit,
    fitsAll: Int? = null, onFit: (Int) -> Unit = {}, fitGold: Boolean = false,
) {
    val reduced = Meka.reducedMotion
    Column(modifier.fillMaxWidth().testTag("study-plan"), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        Column(
            // Study beside its mockup: 16 dp inside (was 24); on the closed Fold the dates drop their weekday, two to a row.
            Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.l)).background(Meka.colors.surface).lightCardEdge(RoundedCornerShape(MekaRadius.l)).padding(StudyBesideRules.CARD_PAD_DP.dp),
            verticalArrangement = Arrangement.spacedBy(MekaSpace.m),
        ) {
            SectionLabel(StudyRules.PLAN)
            Column(Modifier.testTag("study-plan-rows"), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                // Week 9, A10 (g08 8): the rows are raised inside the card, so in Dark they read as rows, not as words
                // indented 16 dp from YOUR PLAN and the line under them on the card's own ink.
                NotifyChoiceRowView(StudyPlanChoiceRules.finishRow(input), Modifier.testTag("study-end"), raised = true, stackWhenTight = true) { onOpen(PlanSheet.FINISH) }
                NotifyChoiceRowView(StudyPlanChoiceRules.sessionRow(input), Modifier.testTag("study-len"), raised = true, stackWhenTight = true) { onOpen(PlanSheet.SESSION) }
                NotifyChoiceRowView(StudyPlanChoiceRules.slotsRow(input), Modifier.testTag("study-slot"), raised = true, stackWhenTight = true) { onOpen(PlanSheet.SLOTS) }
            }
            // Week 9, A10 (g08 8): with no finish date there is no "n sessions a week", and the empty line took a place in
            // the card's 16 dp rhythm, so "Pick a finish date to start" sat under a 32 dp band; now it takes none until shown.
            // While it folds away the line holds its last words (a plain holder, no state written while composing).
            val held = remember { arrayOf(plan.perWeek to plan.perWeekSub) }
            if (plan.perWeek != null) held[0] = plan.perWeek to plan.perWeekSub
            AnimatedVisibility(plan.perWeek != null, enter = unfold(), exit = fold()) {
            Crossfade(held[0], animationSpec = MekaMotion.appear(reduced), label = "study-per-week") { (big, sub) ->
                // Walk-through 2026-11-22 A12: beside "2 sessions a week" on the closed Fold the side line had ~100 dp, so its
                // held "5 lessons left" broke mid-word ("5 lesso / ns left"); in a flow row it goes under, whole, when it doesn't fit.
                if (big != null) FlowRow(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                    Text(big, style = MekaType.nowTitle, color = studyInk(StudyPageGold.PER_WEEK_IS_GOLD), modifier = Modifier.align(Alignment.Bottom).testTag("study-per-week").goldMark(StudyPageGold.PER_WEEK_IS_GOLD))
                    sub?.let { Text(studyShown(it), style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.align(Alignment.Bottom).padding(bottom = MekaSpace.xxs).testTag("study-per-week-sub")) }
                }
            }
            }
            Crossfade(plan.fit, animationSpec = MekaMotion.appear(reduced), label = "study-fit") { fit ->
                fit?.let { Text(studyShown(it), style = MekaType.caption, color = if (plan.fits) Meka.colors.success else if (plan.perWeek == null) Meka.colors.textTertiary else studyInk(StudyPageGold.PER_WEEK_IS_GOLD), modifier = Modifier.testTag("study-fit")) }
            }
            // Week 8, A15: what is suggested is the week card's rows under this one, and the page's ⓘ.
            // Walk-through 2026-12-01 A15 (g4b 6): "1 h sessions fit every lesson" now takes him there: a quiet accent
            // action (the card keeps no gold button), gone once the plan's sessions are that long.
            AnimatedVisibility(fitsAll != null, enter = unfold(), exit = fold()) {
                // While it folds away the plan is already at that length, so the label holds still.
                val last = fitsAll ?: input.sessionMins
                val label = StudyAutoRules.useLabel(last)
                // Walk-through 2026-12-06 A15: gold only while no session waits to start ([StudyPageGold.gold]).
                SmallPill(label, studyInk(fitGold), label, Modifier.goldMark(fitGold).testTag("study-fit-all"), compact = true) { onFit(last) }
            }
        }
        AnimatedVisibility(plan.obi != null, enter = unfold(), exit = fold()) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised).lightCardEdge(RoundedCornerShape(MekaRadius.m))
                    .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs).testTag("study-obi"),
                horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs),
            ) {
                val accent = Meka.colors.accent
                Box(Modifier.padding(top = MekaSpace.xxs).size(16.dp).clip(RoundedCornerShape(MekaRadius.pill))
                    .background(Brush.radialGradient(listOf(accent.copy(alpha = 0.9f), accent.copy(alpha = 0.45f)))))
                Crossfade(plan.obi.orEmpty(), animationSpec = MekaMotion.appear(reduced), label = "study-obi") { line ->
                    Text(studyShown(line), style = MekaType.caption, color = Meka.colors.textSecondary)
                }
            }
        }
    }
}

/**
 * Slice 3: "From a screenshot" under the outline field: a quiet accent line that opens the photo picker; the picture is
 * read on the phone and its lessons land in the field to check before Add lessons.
 */
@Composable
private fun ScreenshotAction(onClick: () -> Unit) {
    SmallPill(
        "+ " + StudyScanRules.ACTION, studyInk(StudyPageGold.ADD_ROW_IS_GOLD), StudyScanRules.ACTION_DESCRIPTION,
        Modifier.goldMark(StudyPageGold.ADD_ROW_IS_GOLD).testTag("study-from-screenshot"), compact = true, onClick = onClick,
    )
}

/** A multi-line field for an outline (a paste keeps its lines); Add appears once something is typed. */
@Composable
private fun OutlineField(
    value: String, onValue: (String) -> Unit, onAdd: () -> Unit,
    hint: String = StudyRules.ADD_LESSONS_HINT, description: String = StudyRules.ADD_LESSONS_DESCRIPTION,
    action: String = "Add lessons", tag: String = "study-outline", always: Boolean = false,
) {
    Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.l)).background(Meka.colors.surfaceRaised)
                .padding(horizontal = MekaSpace.l, vertical = MekaSpace.m),
        ) {
            if (value.isEmpty()) Text(hint, style = MekaType.body, color = Meka.colors.textTertiary)
            BasicTextField(
                value = value,
                onValueChange = onValue,
                textStyle = MekaType.body.copy(color = Meka.colors.textPrimary),
                cursorBrush = SolidColor(Meka.colors.accent),
                maxLines = 8,
                modifier = Modifier.fillMaxWidth().heightIn(min = 24.dp)
                    .semantics { contentDescription = description }.testTag(tag),
            )
        }
        AnimatedVisibility(always || value.isNotBlank(), enter = unfold(), exit = fold()) {
            Action(action) { onAdd() }
        }
    }
}

/** A module's head: its name, its count ("2 of 6", "Done" in green) and a chevron; a tap folds it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ModuleHead(
    m: StudyModule, open: Boolean, pending: Map<String, Boolean>, modifier: Modifier, onToggle: () -> Unit, onHold: () -> Unit,
    grip: Grip? = null, dropAbove: Boolean = false,
) {
    val reduced = Meka.reducedMotion
    val done = m.lessons.count { pending[it.id] ?: it.done }
    val count = StudyRules.moduleCount(done, m.lessons.size)
    val allDone = done == m.lessons.size
    val lift by animateFloatAsState(if (grip?.lifted == true && !reduced) 1f else 0f, MekaMotion.approve(reduced), label = "study-module-lift")
    // Where a held module will land: a 2 dp gold line above this head (fades in and out).
    val line by animateFloatAsState(if (dropAbove) 1f else 0f, MekaMotion.appear(reduced), label = "study-module-drop")
    val accent = Meka.colors.accent
    Row(
        modifier.fillMaxWidth().zIndex(if (grip?.lifted == true) 1f else 0f).padding(top = MekaSpace.xs)
            .drawBehind {
                if (line > 0f) drawLine(accent.copy(alpha = line), Offset(0f, -MekaSpace.xs.toPx() / 2), Offset(size.width, -MekaSpace.xs.toPx() / 2), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            }
            .graphicsLayer { translationY = grip?.dy ?: 0f; scaleX = 1f + 0.02f * lift; scaleY = 1f + 0.02f * lift }
            .clip(RoundedCornerShape(MekaRadius.m)).background(if (grip?.lifted == true) Meka.colors.surfaceRaised else Meka.colors.surface).lightCardEdge(RoundedCornerShape(MekaRadius.m))
            .combinedClickable(role = Role.Button, onClick = onToggle, onLongClick = onHold, onLongClickLabel = "Rename or delete the module")
            .semantics(mergeDescendants = true) { contentDescription = "${m.name}, $count, " + if (open) "tap to fold" else "tap to open" }
            .minTouch().padding(start = MekaSpace.m, end = if (grip != null) 0.dp else MekaSpace.m, top = MekaSpace.xs, bottom = MekaSpace.xs).testTag("study-module-${m.key}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        Text(m.name, style = MekaType.taskTitle, color = Meka.colors.textPrimary, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(count, style = MekaType.caption, color = if (allDone) Meka.colors.success else Meka.colors.textTertiary)
        FoldChevron(open, Meka.colors.textSecondary)
        grip?.let { GripHandle(it, "study-module-grip-${m.key}") }
    }
}

/** One lesson: the ring (22 dp in a 48 dp target), its name (faded once ticked) and how long it takes. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LessonRow(
    row: StudyLessonRow, done: Boolean, planned: String?, late: Boolean, modifier: Modifier,
    grip: Grip? = null, onMeasured: (Float) -> Unit = {},
    onTick: (Boolean) -> Unit, onHold: () -> Unit,
    selected: Boolean? = null, onSelect: () -> Unit = {},
) {
    val reduced = Meka.reducedMotion
    val fade by animateFloatAsState(if (done) 0.5f else 1f, MekaMotion.appear(reduced), label = "study-lesson-fade")
    // Study fixes (3) slice 3: while selecting, a tap (or a hold) picks the lesson instead of ticking it.
    // Walk-through 2026-11-22 A18 (g4b 7): a picked row used to light onto the raised card while the others stayed bare,
    // so the list switched between cards and bare rows; every row now keeps its surface and a pick gets an accent edge.
    val surface = lessonSurface(grip?.lifted == true)
    val bg by animateColorAsState(if (surface == LessonSurface.RAISED) Meka.colors.surfaceRaised else Meka.colors.background, MekaMotion.appear(reduced), label = "study-lesson-lift-bg")
    val edge by animateColorAsState(if (selected == true) Meka.colors.accent else Color.Transparent, MekaMotion.appear(reduced), label = "study-lesson-selected")
    // Drag to reorder: the held row lifts onto the raised surface (scale 1.02 on the approve spring) and follows the finger.
    val lift by animateFloatAsState(if (grip?.lifted == true && !reduced) 1f else 0f, MekaMotion.approve(reduced), label = "study-lesson-lift")
    Row(
        modifier.fillMaxWidth().zIndex(if (grip?.lifted == true) 1f else 0f).onSizeChanged { onMeasured(it.height.toFloat()) }
            .graphicsLayer { translationY = grip?.dy ?: 0f; scaleX = 1f + 0.02f * lift; scaleY = 1f + 0.02f * lift }
            .clip(RoundedCornerShape(MekaRadius.m)).background(bg).border(1.5.dp, edge, RoundedCornerShape(MekaRadius.m))
            .combinedClickable(
                role = Role.Checkbox,
                onClick = { if (selected != null) onSelect() else onTick(!done) },
                onLongClick = { if (selected != null) onSelect() else onHold() },
                onLongClickLabel = if (selected != null) null else "Rename, move, plan or delete",
            )
            .semantics(mergeDescendants = true) {
                contentDescription = row.spoken.removeSuffix(", done")
                stateDescription = when (selected) { null -> if (done) "Done" else "Not done"; true -> "Selected"; false -> "Not selected" }
                this[LessonSurfaceKey] = surface
            }
            .minTouch().padding(start = MekaSpace.m).testTag("study-lesson-${row.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        if (selected != null) SelectDot(selected) else TickRing(done, Modifier.size(22.dp))
        Text(row.title, style = MekaType.taskTitle, color = Meka.colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).alpha(fade))
        // Plan a lesson for a day: its date chip ("Today", "Tomorrow", "Thu 29 Oct"; in the accent once it rolled over).
        AnimatedVisibility(planned != null && !done, enter = fadeIn(MekaMotion.appear(reduced)), exit = fadeOut(MekaMotion.appear(reduced))) {
            // Slice 2b: a suggestion ("Tomorrow · suggested") is quieter: no fill, the tertiary text.
            val soft = row.suggested && planned == row.planned
            Text(planned.orEmpty(), style = MekaType.caption, color = if (late) studyWarning() else if (soft) Meka.colors.textTertiary else Meka.colors.textSecondary, maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill)).background(if (soft) Color.Transparent else Meka.colors.surfaceRaised)
                    .padding(horizontal = MekaSpace.xs, vertical = MekaSpace.xxs).testTag("study-lesson-planned"))
        }
        if (row.mins.isNotEmpty()) Text(row.mins, style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.alpha(fade).padding(end = if (grip != null) 0.dp else MekaSpace.xs))
        grip?.let { GripHandle(it, "study-lesson-grip-${row.id}") }
    }
}

/**
 * Drag to reorder (Study fixes (2) rest, 2026-10-28): a lesson's or module's grip. [dy] is how far the held one has
 * moved; [onUp] / [onDown] are the same moves without a drag (the grip's accessibility actions), null at an end.
 */
internal class Grip(
    val label: String, val dy: Float, val lifted: Boolean,
    val onStart: () -> Unit, val onDrag: (Float) -> Unit, val onEnd: () -> Unit,
    val onUp: (() -> Unit)?, val onDown: (() -> Unit)?,
    /**
     * Drag across (the open Fold's Week board, slice 4b): when set the grip follows the finger both ways and reports
     * where it is on the screen (window coordinates); [onDrag] still gets the vertical part for reordering.
     */
    val onAt: ((Offset) -> Unit)? = null,
)

/** The ≡ handle (48 dp): drag it up or down; a screen reader offers Move up and Move down. */
@Composable
internal fun GripHandle(grip: Grip, tag: String) {
    // The gesture outlives recompositions: always call the newest callbacks.
    val start by rememberUpdatedState(grip.onStart)
    val drag by rememberUpdatedState(grip.onDrag)
    val end by rememberUpdatedState(grip.onEnd)
    val at by rememberUpdatedState(grip.onAt)
    val across = grip.onAt != null
    // Where the grip is on the screen, kept without recomposing (it moves with the held row).
    val place = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val muted = if (grip.lifted) Meka.colors.accent else Meka.colors.textTertiary
    Canvas(
        Modifier.size(48.dp)
            // Its own node (not merged into the row's), so a screen reader reaches the grip and its moves.
            .semantics(mergeDescendants = true) {
                contentDescription = grip.label
                customActions = listOfNotNull(
                    grip.onUp?.let { up -> CustomAccessibilityAction(StudyRules.MOVE_UP) { up(); true } },
                    grip.onDown?.let { down -> CustomAccessibilityAction(StudyRules.MOVE_DOWN) { down(); true } },
                )
            }
            // A tap or a hold on the grip does nothing (never ticks the lesson or opens its sheet).
            .pointerInput(tag) { detectTapGestures(onLongPress = {}) {} }
            .onGloballyPositioned { place[0] = it }
            .pointerInput(tag, across) {
                fun report(local: Offset) { place[0]?.takeIf { it.isAttached }?.let { c -> at?.invoke(c.localToWindow(local)) } }
                if (across) detectDragGestures(
                    onDragStart = { o -> start(); report(o) },
                    onDragEnd = { end() },
                    onDragCancel = { end() },
                    onDrag = { change, d -> change.consume(); drag(d.y); report(change.position) },
                ) else detectVerticalDragGestures(
                    onDragStart = { start() },
                    onDragEnd = { end() },
                    onDragCancel = { end() },
                    onVerticalDrag = { change, d -> change.consume(); drag(d) },
                )
            }
            .testTag(tag),
    ) {
        val w = 16.dp.toPx(); val x0 = (size.width - w) / 2; val gap = 5.dp.toPx()
        for (k in -1..1) {
            val y = size.height / 2 + k * gap
            drawLine(muted, Offset(x0, y), Offset(x0 + w, y), strokeWidth = 1.5.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

/** Drag to reorder: the order dragged on this screen laid over the view's, and where a held module would land. */
internal object StudyOrder {
    /** [ms] with the modules in [moduleOrder] (when given) and each module's lessons in [lessonOrder]'s order. */
    fun apply(ms: List<StudyModule>, moduleOrder: List<String>?, lessonOrder: Map<String, List<String>>): List<StudyModule> {
        val sorted = moduleOrder?.let { o -> ms.sortedBy { m -> o.indexOf(m.key).let { if (it < 0) Int.MAX_VALUE else it } } } ?: ms
        return sorted.map { m ->
            lessonOrder[m.key]?.let { o -> m.copy(lessons = m.lessons.sortedBy { r -> o.indexOf(r.id).let { if (it < 0) Int.MAX_VALUE else it } }) } ?: m
        }
    }

    /**
     * The place among the other modules for the held module [held] whose head's top is now at [top]: the number of
     * other heads that start above it ([tops], root y; a head off screen counts as above when it was above before).
     */
    fun moduleSlot(keys: List<String>, held: String, tops: Map<String, Float>, top: Float): Int {
        val from = keys.indexOf(held)
        return keys.withIndex().count { (i, k) -> k != held && (tops[k]?.let { it < top } ?: (i < from)) }
    }

    /** Whether the gold line shows above [key]'s head: it's the head the held module would land before. */
    fun dropsAbove(keys: List<String>, held: String, slot: Int, key: String): Boolean {
        val from = keys.indexOf(held)
        if (slot < 0 || slot == from) return false
        val others = keys.filter { it != held }
        return others.getOrNull(slot) == key
    }
}

/**
 * A selection mark in place of the tick ring while selecting: an outlined square box, with a smaller accent square
 * inside once picked. A19 (g4b 6): it was a round gold tick, the same as a done lesson's, so picked lessons read as
 * done; 2026-11-22 A18 (g4b 7): the square still carried the same gold ✓ under "0 of 3", so a pick has no tick at all:
 * a tick only ever means done.
 */
@Composable
private fun SelectDot(on: Boolean) {
    val inner by animateFloatAsState(if (on) 1f else 0f, MekaMotion.appear(Meka.reducedMotion), label = "study-select-dot")
    val box = RoundedCornerShape(SELECT_BOX_RADIUS)
    Box(
        Modifier.size(22.dp).clip(box)
            .border(1.5.dp, if (on) Meka.colors.accent else Meka.colors.textTertiary, box)
            .testTag(if (on) "study-select-on" else "study-select-off"),
        contentAlignment = Alignment.Center,
    ) {
        if (inner > 0f) Box(Modifier.size(12.dp).graphicsLayer { scaleX = inner; scaleY = inner; alpha = inner }
            .clip(RoundedCornerShape(SELECT_BOX_RADIUS / 2)).background(Meka.colors.accent).testTag("study-select-fill"))
    }
}

/** A lesson row's surface: the raised card only while held for a drag; picking a lesson never changes it (A18, g4b 7). */
internal enum class LessonSurface { PLAIN, RAISED }

internal fun lessonSurface(lifted: Boolean): LessonSurface = if (lifted) LessonSurface.RAISED else LessonSurface.PLAIN

/** The row's surface in its semantics, so the screen tests can check every row in a selection keeps the same one. */
internal val LessonSurfaceKey = SemanticsPropertyKey<LessonSurface>("LessonSurface")

/** A19: the selection box's corner, square enough never to be read as the round done ring. */
internal val SELECT_BOX_RADIUS = 5.dp

/** "Delete “Welcome”?" with [yes] (in the critical colour) and Cancel: nothing is deleted without it. */
@Composable
private fun ConfirmRow(question: String, yes: String, tag: String, onYes: () -> Unit, onNo: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised)
            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xxs).testTag(tag),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        Text(studyShown(question), style = MekaType.caption, color = Meka.colors.textPrimary, modifier = Modifier.weight(1f))
        SmallPill(yes, Meka.colors.critical, "$yes: $question", Modifier.testTag("$tag-yes"), compact = true, fill = Meka.colors.surface, onClick = onYes)
        SmallPill(StudyRules.CANCEL, studyInk(StudyPageGold.LINK_IS_GOLD), StudyRules.CANCEL,
            Modifier.goldMark(StudyPageGold.LINK_IS_GOLD).testTag("$tag-no"), compact = true, fill = Meka.colors.surface, onClick = onNo)
    }
}

/**
 * Study fixes: a lesson's sheet (a long press), under its row. Walk-through 2026-12-01 A19 (g4b 7): rows, each opening
 * a sheet whose choices say what they do, not nine day chips, an open Rename box and module chips on the page:
 * **Plan for · Tomorrow ›** (the week, Pick a day…, Not planned and Plan several together), **Name · Pivot tables ›**
 * (a one-line sheet starting from the name) and, with more than one module, **Module · 2 · Core skills ›**; then Mark
 * done / not done and Delete, which asks first (then Undo, and Recently deleted). Motion: each sheet rises over a fading
 * scrim (reduced motion: a cross-fade); a planned day shows on the row in the next frame.
 */
@Composable
private fun LessonSheet(
    row: StudyLessonRow, module: String, modules: List<String>, done: Boolean, today: Long, plannedDay: Long?, modifier: Modifier,
    onPlan: (String) -> Unit, onSelect: () -> Unit, onName: (String, (String?) -> Unit) -> Unit, onModule: (String) -> Unit,
    onTick: (Boolean) -> Unit, onDelete: () -> Unit, onDone: () -> Unit,
) {
    var confirming by remember(row.id) { mutableStateOf(false) }
    var open by remember(row.id) { mutableStateOf(LessonChoice.NONE) }
    when (open) {
        LessonChoice.PLAN -> NotifyChoiceSheetView(
            StudyLessonChoiceRules.planSheet(row.title, plannedDay, today),
            onChoose = { key -> if (key == StudyLessonChoiceRules.SELECT_KEY) onSelect() else onPlan(key) },
            onClose = { open = LessonChoice.NONE },
        )
        LessonChoice.NAME -> CheckedLineSheetView(
            StudyLessonChoiceRules.renameSheet(row.title), initial = row.title,
            canSave = { StudyLessonChoiceRules.canRename(row.title, it) }, maxLength = StudyLessonChoiceRules.MAX_NAME,
            submit = onName, onClose = { open = LessonChoice.NONE },
        )
        LessonChoice.MODULE -> NotifyChoiceSheetView(
            StudyLessonChoiceRules.moduleSheet(row.title, modules, module),
            onChoose = onModule, onClose = { open = LessonChoice.NONE },
        )
        LessonChoice.NONE -> Unit
    }
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surface).lightCardEdge(RoundedCornerShape(MekaRadius.m))
            .padding(MekaSpace.m).testTag("study-lesson-sheet"),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        // Plan a lesson for a day: it then shows on Today and in the Tomorrow sheet.
        NotifyChoiceRowView(StudyLessonChoiceRules.planRow(plannedDay, today), Modifier.testTag("study-lesson-plan"), raised = true) { open = LessonChoice.PLAN }
        NotifyChoiceRowView(StudyLessonChoiceRules.nameRow(row.title), Modifier.testTag("study-lesson-name"), raised = true) { open = LessonChoice.NAME }
        if (modules.size > 1) {
            NotifyChoiceRowView(StudyLessonChoiceRules.moduleRow(module), Modifier.testTag("study-lesson-module"), raised = true) { open = LessonChoice.MODULE }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            TripPill(if (done) StudyRules.MARK_UNDONE else StudyRules.MARK_DONE, tag = "study-lesson-mark") { onTick(!done) }
            TripPill(StudyRules.DELETE, on = confirming, tag = "study-lesson-delete", description = "Delete ${row.title}",
                danger = os.meka.core.domain.TextActionShape.isDestructive(StudyRules.DELETE)) { confirming = !confirming }
            Spacer(Modifier.weight(1f))
            SmallPill(StudyRules.DONE, studyInk(StudyPageGold.LINK_IS_GOLD), StudyRules.DONE,
                Modifier.goldMark(StudyPageGold.LINK_IS_GOLD).testTag("study-lesson-done"), compact = true, onClick = onDone)
        }
        AnimatedVisibility(confirming, enter = unfold(), exit = fold()) {
            ConfirmRow(StudyRules.confirmDelete(row.title), StudyRules.DELETE, "study-lesson-confirm", onYes = onDelete, onNo = { confirming = false })
        }
    }
}

/** Which of a lesson's sheets is open (walk-through 2026-12-01 A19). */
private enum class LessonChoice { NONE, PLAN, NAME, MODULE }

/**
 * Study fixes: a module's menu (a long press on its head): **Name · 2 · Core skills ›** (walk-through 2026-12-01 A19: a
 * one-line sheet starting from its name, not an open box on the page) and Delete module, asked first.
 */
@Composable
private fun ModuleMenu(m: StudyModule, modifier: Modifier, onRename: (String, (String?) -> Unit) -> Unit, onDelete: () -> Unit, onDone: () -> Unit) {
    var confirming by remember(m.key) { mutableStateOf(false) }
    var naming by remember(m.key) { mutableStateOf(false) }
    if (naming) CheckedLineSheetView(
        StudyLessonChoiceRules.renameSheet(m.name, module = true), initial = m.name,
        canSave = { StudyLessonChoiceRules.canRename(m.name, it) }, maxLength = StudyLessonChoiceRules.MAX_NAME,
        submit = onRename, onClose = { naming = false },
    )
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surface).lightCardEdge(RoundedCornerShape(MekaRadius.m))
            .padding(MekaSpace.m).testTag("study-module-menu"),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        NotifyChoiceRowView(StudyLessonChoiceRules.nameRow(m.name), Modifier.testTag("study-module-name"), raised = true) { naming = true }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            TripPill(StudyRules.DELETE_MODULE, on = confirming, tag = "study-module-delete", description = "Delete ${m.name}",
                danger = os.meka.core.domain.TextActionShape.isDestructive(StudyRules.DELETE_MODULE)) { confirming = !confirming }
            Spacer(Modifier.weight(1f))
            SmallPill(StudyRules.DONE, studyInk(StudyPageGold.LINK_IS_GOLD), StudyRules.DONE,
                Modifier.goldMark(StudyPageGold.LINK_IS_GOLD).testTag("study-module-done"), compact = true, onClick = onDone)
        }
        AnimatedVisibility(confirming, enter = unfold(), exit = fold()) {
            ConfirmRow(StudyRules.confirmDeleteModule(m.name, m.lessons.size), StudyRules.DELETE, "study-module-confirm", onYes = onDelete, onNo = { confirming = false })
        }
    }
}

/** Study fixes: "+ Add lesson" at the foot of an open module: a field (one lesson, or paste several lines) that adds into it. */
@Composable
private fun AddInto(m: StudyModule, modifier: Modifier, onAdd: (String) -> Unit) {
    var open by rememberSaveable(m.key) { mutableStateOf(false) }
    var text by rememberSaveable(m.key) { mutableStateOf("") }
    Column(modifier.padding(start = MekaSpace.m), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        SmallPill(StudyRules.ADD_LESSON, studyInk(StudyPageGold.ADD_ROW_IS_GOLD), "Add a lesson to ${m.name}",
            Modifier.goldMark(StudyPageGold.ADD_ROW_IS_GOLD).testTag("study-add-into-${m.key}"), compact = true) { open = !open }
        AnimatedVisibility(open, enter = unfold(), exit = fold()) {
            OutlineField(
                text, { text = it }, { if (text.isNotBlank()) { onAdd(text); text = ""; open = false } },
                hint = StudyRules.ADD_LESSON_HINT, description = "Add lessons to ${m.name}", action = "Add to ${m.name}",
                tag = "study-add-into-field-${m.key}",
            )
        }
    }
}

/**
 * Study beside its mockup: the dashed "+ Add lessons · paste the course outline" row closing LESSONS (the mockup's,
 * 1 dp dashed in the hairline colour, the app's 16 dp corners, the words centred; walk-through 2026-12-06 A15: in the
 * strong ink, not gold beside the next session's button); a tap opens the outline field.
 */
@Composable
private fun AddLessonsRow(onClick: () -> Unit) {
    val line = Meka.colors.hairline
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = StudyBesideRules.ADD_ROW_DESCRIPTION }.goldMark(StudyPageGold.ADD_ROW_IS_GOLD)
            .drawBehind {
                val inset = 0.5.dp.toPx()
                drawRoundRect(
                    line, topLeft = Offset(inset, inset), size = Size(size.width - 2 * inset, size.height - 2 * inset),
                    cornerRadius = CornerRadius(MekaRadius.m.toPx()),
                    style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
                )
            }
            .minTouch().padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs).testTag("study-add-lessons"),
        contentAlignment = Alignment.Center,
    ) {
        Text(StudyBesideRules.ADD_ROW, style = MekaType.caption, color = studyInk(StudyPageGold.ADD_ROW_IS_GOLD), maxLines = 2)
    }
}

/** Study fixes: "+ Add module" after the modules: its name, then its first lessons; [onAdd] says whether it was added. */
@Composable
private fun AddModule(modifier: Modifier, onAdd: (String, String) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var text by rememberSaveable { mutableStateOf("") }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        SmallPill(StudyRules.ADD_MODULE, studyInk(StudyPageGold.ADD_ROW_IS_GOLD), "Add a module",
            Modifier.goldMark(StudyPageGold.ADD_ROW_IS_GOLD).testTag("study-add-module"), compact = true) { open = !open }
        AnimatedVisibility(open, enter = unfold(), exit = fold()) {
            Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                Field(StudyRules.ADD_MODULE_HINT, value = name, onValue = { name = it }, modifier = Modifier.testTag("study-add-module-name")) { }
                OutlineField(
                    text, { text = it }, {
                        if (name.isNotBlank() && text.isNotBlank()) { onAdd(name, text); name = ""; text = ""; open = false }
                    },
                    hint = StudyRules.ADD_MODULE_LESSONS_HINT, description = StudyRules.ADD_MODULE_LESSONS_HINT, action = "Add module",
                    tag = "study-add-module-lessons",
                )
            }
        }
    }
}

/** Study fixes: Recently deleted, folded: "Recently deleted · 2" and a chevron. */
@Composable
private fun DeletedHead(n: Int, open: Boolean, modifier: Modifier, onToggle: () -> Unit) {
    val reduced = Meka.reducedMotion
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button, onClick = onToggle)
            .semantics(mergeDescendants = true) { contentDescription = "${StudyRules.RECENT_LABEL}, $n, " + if (open) "tap to fold" else "tap to open" }
            .minTouch().padding(horizontal = MekaSpace.xs).testTag("study-deleted-head"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        Text("${StudyRules.RECENT_LABEL} · $n", style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.weight(1f))
        FoldChevron(open, Meka.colors.textSecondary)
    }
}

/** One deleted lesson: its name, "From 1 · Foundations" and Restore. */
@Composable
private fun DeletedRow(d: StudyDeletedRow, modifier: Modifier, onRestore: () -> Unit) {
    Row(
        modifier.fillMaxWidth().padding(start = MekaSpace.m).testTag("study-deleted-${d.id}"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        Column(Modifier.weight(1f)) {
            Text(d.title, style = MekaType.body, color = Meka.colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(studyShown(d.line), style = MekaType.caption, color = Meka.colors.textTertiary)
        }
        SmallPill(StudyRules.RESTORE, studyInk(StudyPageGold.LINK_IS_GOLD), "Restore ${d.title}",
            Modifier.goldMark(StudyPageGold.LINK_IS_GOLD).testTag("study-restore-${d.id}"), compact = true, onClick = onRestore)
    }
}

/**
 * Walk-through 2026-11-08, A14 (Study's lone "1" on the cover screen): a line Study draws where it may wrap (a course's
 * line, the plan's figures and fit, Obi's line, what was added, the notes) keeps its numbers, durations, dates and dots
 * whole and its last words together. Names (a course's, a lesson's, a module's) stay as typed.
 */
private fun studyShown(line: String): String = LoneWordGlue.measured(line)

/** Walk-through 2026-12-06 A15: a Study mark is gold only if its rule says so ([StudyPageGold]); else the strong ink. */
@Composable
private fun studyInk(gold: Boolean): Color = if (gold) Meka.colors.accent else Meka.colors.textPrimary

/** Week 8, A15: a line turned away, and a lesson carried over from an earlier day, in amber. */
@Composable
private fun studyWarning(): Color = if (StudyPageGold.WARNING_IS_GOLD) Meka.colors.accent else Meka.colors.calendar3

/** Marks a node checked for gold, so the screen tests can count the page's golds. */
private fun Modifier.goldMark(gold: Boolean): Modifier = this.semantics { litGold = gold }

/** The course page's big progress ring (week 9 A15, g08 6: drawn in ink, never gold). */
const val STUDY_COURSE_RING_TAG = "study-course-ring"

/** Week 9 A11 (g08 11): the raised card holding what the course last said under LESSONS. */
const val STUDY_SAID_CARD_TAG = "study-said-card"
