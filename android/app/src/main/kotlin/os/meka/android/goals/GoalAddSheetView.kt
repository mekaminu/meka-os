package os.meka.android.goals

import os.meka.android.designsystem.sheetEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import os.meka.android.ask.litGold
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.MotionMath
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.designsystem.lightCardEdge
import os.meka.core.domain.GoalAddRow
import os.meka.core.domain.GoalAddRules
import os.meka.core.domain.GoalAddSheet
import os.meka.core.domain.GoalHorizon
import os.meka.core.domain.GoalRules
import os.meka.core.domain.HabitTiming
import os.meka.core.domain.LoneWordGlue

/** The tag the screen tests find Goals' add sheets by. */
const val GOAL_ADD_SHEET_TAG = "goal-add-sheet"

/**
 * Goals' "+ New habit" / "+ New goal" card row (walk-through week 5, A17: no open input boxes on a page): the label in
 * the accent with what it adds under it, one tall target opening its sheet. On the page it draws the cards' edge in
 * Light (walk-through 2026-12-13, A11); [inCard], a row inside an open card, keeps none of its own. [bottomPad] is the
 * row's padding under its words: smaller when the card it sits in carries a line under it (the Train queue's said line).
 */
@Composable
internal fun GoalAddRowView(row: GoalAddRow, modifier: Modifier = Modifier, enabled: Boolean = true, gold: Boolean = true, inCard: Boolean = false, bottomPad: Dp = MekaSpace.m, onOpen: () -> Unit) {
    val haptics = rememberMekaHaptics()
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised)
            .then(if (inCard) Modifier else Modifier.lightCardEdge(RoundedCornerShape(MekaRadius.m)))
            .clickable(enabled = enabled, role = Role.Button) { haptics.light(); onOpen() }
            .semantics { contentDescription = GoalAddRules.rowSpoken(row) }
            .minTouch().padding(start = MekaSpace.l, end = MekaSpace.l, top = MekaSpace.m, bottom = bottomPad),
    ) {
        // A row that can't open yet (Watch with no server) is dimmed, not lit gold.
        // Walk-through 2026-12-06 A15: on a page whose one gold is another button the label reads in the strong ink.
        Text(row.label, style = MekaType.itemTitle,
            color = if (!enabled) Meka.colors.textTertiary else if (gold) Meka.colors.accent else Meka.colors.textPrimary,
            modifier = if (gold) Modifier else Modifier.semantics { litGold = false })
        Text(LoneWordGlue.kept(row.line), style = MekaType.caption, color = Meka.colors.textSecondary)
    }
}

/**
 * A habit's add sheet: the name (with an example), How often and When as chips, the note, Close · Add. Add (or Done on
 * the keyboard) hands [onAdd] the cleaned name and the choices, and the sheet goes; Add stays dark until a name is typed.
 */
@Composable
internal fun HabitAddSheetView(onAdd: (String, Int, HabitTiming) -> Unit, onClose: () -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    var perWeek by rememberSaveable { mutableStateOf(GoalAddRules.DEFAULT_PER_WEEK) }
    var timing by rememberSaveable { mutableStateOf(GoalAddRules.DEFAULT_TIMING) }
    GoalAddSheetFrame(
        GoalAddRules.habitSheet, title, { title = it },
        add = { GoalAddRules.cleaned(title)?.let { onAdd(it, perWeek, timing) } },
        onClose = onClose,
    ) {
        Chips(GoalAddRules.HOW_OFTEN, GoalRules.TARGET_CHOICES.map { it.label to (it.perWeek == perWeek) }) { i -> perWeek = GoalRules.TARGET_CHOICES[i].perWeek }
        Chips(GoalAddRules.WHEN, GoalRules.TIMINGS.map { GoalRules.timingLabel(it) to (it == timing) }) { i -> timing = GoalRules.TIMINGS[i] }
    }
}

/**
 * Goals with habits, step 4: "+ Habit towards this" on a goal's card. New habit's sheet naming the goal, with Do or
 * keep off, How often and Which list as chips; Add makes the habit already counting towards the goal (one commit).
 */
@Composable
internal fun HabitTowardsSheetView(goalTitle: String, onAdd: (String, Boolean, String, Int) -> Unit, onClose: () -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    var avoid by rememberSaveable { mutableStateOf(false) }
    var perWeek by rememberSaveable { mutableStateOf(GoalAddRules.DEFAULT_PER_WEEK) }
    var list by rememberSaveable { mutableStateOf(os.meka.core.domain.GoalTodayRules.DEFAULT_LIST) }
    val R = os.meka.core.domain.GoalTodayRules
    GoalAddSheetFrame(
        R.towardsSheet(goalTitle), title, { title = it },
        add = { GoalAddRules.cleaned(title)?.let { onAdd(it, avoid, list, if (avoid) 7 else perWeek) } },
        onClose = onClose,
    ) {
        Chips(R.KIND, listOf(R.DO to !avoid, R.AVOID to avoid)) { i -> avoid = i == 1 }
        if (!avoid) Chips(GoalAddRules.HOW_OFTEN, GoalRules.TARGET_CHOICES.map { it.label to (it.perWeek == perWeek) }) { i -> perWeek = GoalRules.TARGET_CHOICES[i].perWeek }
        Chips(R.LIST, R.LISTS.map { it to (it == list) }) { i -> list = R.LISTS[i] }
    }
}

/** A goal's add sheet: the name, what done looks like (optional), By when as chips, the note, Close · Add. */
@Composable
internal fun GoalAddSheetView(onAdd: (String, String?, GoalHorizon) -> Unit, onClose: () -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    var target by rememberSaveable { mutableStateOf("") }
    var horizon by rememberSaveable { mutableStateOf(GoalAddRules.DEFAULT_HORIZON) }
    val add = { GoalAddRules.cleaned(title)?.let { onAdd(it, GoalAddRules.cleanedTarget(target), horizon) } }
    GoalAddSheetFrame(GoalAddRules.goalSheet, title, { title = it }, add = { add() }, onClose = onClose) {
        SheetField(GoalAddRules.DONE_LOOKS_LIKE, GoalAddRules.DONE_LOOKS_LIKE, target, { target = it.take(GoalAddRules.MAX_TITLE) }) { if (GoalAddRules.canAdd(title)) add() }
        Chips(GoalAddRules.HORIZON, GoalRules.HORIZONS.map { GoalRules.horizonLabel(it) to (it == horizon) }) { i -> horizon = GoalRules.HORIZONS[i] }
    }
}

/**
 * Study's course sheet (walk-through week 5, A17): the course's name with an example, the note (its outline goes in the
 * course, which opens next), Close · Add; Add stays dark until the name is one a course keeps.
 */
@Composable
internal fun CourseAddSheetView(onAdd: (String) -> Unit, onClose: () -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    GoalAddSheetFrame(
        GoalAddRules.courseSheet, title, { title = it },
        add = { GoalAddRules.courseName(title)?.let(onAdd) },
        onClose = onClose,
        canAdd = GoalAddRules.canAddCourse(title),
    ) { }
}

/**
 * A sheet with just one line to add (walk-through week 5, A17; Review's "+ Add a win"): the line with an example, the
 * note, Close · Add; Add stays dark until [canAdd] says the line is one that's kept. [onAdd] gets the line as typed.
 */
@Composable
internal fun LineAddSheetView(
    sheet: GoalAddSheet, canAdd: (String) -> Boolean, maxLength: Int,
    onAdd: (String) -> Unit, onClose: () -> Unit,
) {
    var line by rememberSaveable { mutableStateOf("") }
    GoalAddSheetFrame(
        sheet, line, { line = it },
        add = { if (canAdd(line)) onAdd(line) },
        onClose = onClose,
        canAdd = canAdd(line),
        maxLength = maxLength,
    ) { }
}

/**
 * A goal's words to change (walk-through week 5, A17): What done looks like or Why it matters, opened from its row with
 * the words kept, the note, Close · Save. Save stays dark until the words would change what's kept; blank clears them.
 * [onSave] gets the cleaned words (null clears).
 */
@Composable
internal fun GoalTextSheetView(
    sheet: os.meka.core.domain.GoalAddSheet, saved: String?, maxLength: Int, singleLine: Boolean,
    onSave: (String?) -> Unit, onClose: () -> Unit,
) {
    var typed by rememberSaveable { mutableStateOf(saved ?: "") }
    GoalAddSheetFrame(
        sheet, typed, { typed = it },
        add = { onSave(os.meka.core.domain.GoalTextRules.cleaned(typed, maxLength)) },
        onClose = onClose,
        canAdd = os.meka.core.domain.GoalTextRules.canSave(typed, saved, maxLength),
        maxLength = maxLength,
        singleLine = singleLine,
    ) { }
}

/**
 * A sheet whose line is checked before it goes (walk-through week 5, A17: a number goal's Number to reach and Add to
 * it). It starts with [initial]; Save/Add stays dark until [canSave]; [submit] hands the line on and calls back with what
 * was wrong (the sheet stays open, the words still there, the problem under the field in the critical colour) or null
 * (the sheet closes). Typing clears the problem. Motion: the problem line unfolds (reduced motion: a cross-fade).
 */
@Composable
internal fun CheckedLineSheetView(
    sheet: os.meka.core.domain.GoalAddSheet, initial: String, canSave: (String) -> Boolean, maxLength: Int,
    submit: (String, (String?) -> Unit) -> Unit, onClose: () -> Unit,
) {
    val reduced = Meka.reducedMotion
    var typed by rememberSaveable { mutableStateOf(initial) }
    var problem by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    GoalAddSheetFrame(
        sheet, typed, { typed = it; problem = null },
        add = { busy = true; submit(typed) { p -> busy = false; problem = p; if (p == null) onClose() } },
        onClose = onClose,
        canAdd = !busy && canSave(typed),
        maxLength = maxLength,
        closeOnAdd = false,
    ) {
        val enter = if (reduced) fadeIn(MekaMotion.appear(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false))
        val exit = if (reduced) fadeOut(MekaMotion.appear(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false))
        AnimatedVisibility(problem != null, enter = enter, exit = exit) {
            Text(LoneWordGlue.kept(problem.orEmpty()), style = MekaType.caption, color = Meka.colors.critical,
                modifier = Modifier.testTag("goal-sheet-problem"))
        }
    }
}

/**
 * The sheet all of them share. Motion: rises over a fading scrim (reduced motion: a cross-fade); the scrim, Close or Back
 * closes it; Add closes it at once (light haptic), unless [closeOnAdd] is false (Watch's Link: the caller closes it once
 * the server says yes). [keyboard] picks the field's keyboard (Watch's code: digits).
 */
@Composable
internal fun GoalAddSheetFrame(
    sheet: GoalAddSheet, title: String, onTitle: (String) -> Unit,
    add: () -> Unit, onClose: () -> Unit,
    canAdd: Boolean = GoalAddRules.canAdd(title),
    maxLength: Int = GoalAddRules.MAX_TITLE,
    closeOnAdd: Boolean = true,
    keyboard: KeyboardType = KeyboardType.Text,
    /** False for a few lines of words (WhatsApp calls' at-work message): the field wraps and Return is a new line. */
    singleLine: Boolean = true,
    choices: @Composable () -> Unit,
) {
    val reduced = Meka.reducedMotion
    val haptics = rememberMekaHaptics()
    val scope = rememberCoroutineScope()
    val rise = remember { Animatable(0f) }
    LaunchedEffect(Unit) { rise.animateTo(1f, MekaMotion.appear(reduced)) }
    val close: () -> Unit = { scope.launch { rise.animateTo(0f, MekaMotion.expand(reduced)); onClose() } }
    val save: () -> Unit = { if (canAdd) { haptics.light(); add(); if (closeOnAdd) onClose() } }

    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer { alpha = rise.value }
                    .background(Color.Black.copy(alpha = MotionMath.scrimAlpha(1f)))
                    .pointerInput(Unit) { detectTapGestures { close() } }
                    .semantics { contentDescription = "Close ${sheet.title}" },
            )
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth()
                    .graphicsLayer {
                        alpha = rise.value
                        if (!reduced) translationY = (1f - rise.value) * 48.dp.toPx()
                    }
                    .sheetEdge()
                    .background(Meka.colors.surface)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .heightIn(max = 600.dp)
                    .navigationBarsPadding()
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(MekaSpace.m)
                    .testTag(GOAL_ADD_SHEET_TAG),
                verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
            ) {
                Text(sheet.title, style = MekaType.nowTitle, color = Meka.colors.textPrimary, modifier = Modifier.semantics { heading() })
                SheetField(sheet.hint, sheet.spokenHint, title, { onTitle(it.take(maxLength)) }, keyboard, singleLine, sheet.wraps) { save() }
                choices()
                if (sheet.note.isNotBlank()) Text(LoneWordGlue.kept(sheet.note), style = MekaType.caption, color = Meka.colors.textTertiary)
                Row(Modifier.fillMaxWidth().padding(top = MekaSpace.xs), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs),
                    verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.weight(1f))
                    // Found and fixing, week 8, A15: Save or Add, once it can be tapped, is the sheet's one gold thing.
                    Text(GoalAddRules.CLOSE, style = MekaType.metaStrong, color = Meka.colors.textPrimary,
                        modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill)).clickable(role = Role.Button, onClick = close)
                            .minTouch().padding(horizontal = MekaSpace.m))
                    Text(
                        sheet.addLabel, style = MekaType.metaStrong,
                        color = if (canAdd) Meka.colors.onAccent else Meka.colors.textTertiary,
                        modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill))
                            .clickable(role = Role.Button, enabled = canAdd, onClick = save)
                            .semantics { contentDescription = "${sheet.addLabel}, ${sheet.title}" }
                            .minTouch().clip(RoundedCornerShape(MekaRadius.pill))
                            .background(if (canAdd) Meka.colors.accent else Meka.colors.surfaceRaised)
                            .padding(horizontal = MekaSpace.l, vertical = MekaSpace.xs),
                    )
                }
            }
        }
    }
}

/** A one-line field in a raised pill inside a sheet; Done on the keyboard runs [onDone]. */
@Composable
private fun SheetField(
    hint: String, spoken: String, value: String, onValue: (String) -> Unit,
    keyboard: KeyboardType = KeyboardType.Text, singleLine: Boolean = true,
    /** A pasted link: wraps to [GoalAddRules.WRAP_LINES] lines from its start, and the keyboard's Done still saves. */
    wraps: Boolean = false, onDone: () -> Unit,
) {
    val oneLine = singleLine && !wraps
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.surfaceRaised)
            .padding(horizontal = MekaSpace.l, vertical = MekaSpace.m),
    ) {
        if (value.isEmpty()) Text(hint, style = MekaType.body, color = Meka.colors.textTertiary)
        BasicTextField(
            value = value,
            onValueChange = onValue,
            singleLine = oneLine,
            maxLines = if (oneLine) 1 else if (wraps) GoalAddRules.WRAP_LINES else 6,
            textStyle = MekaType.body.copy(color = Meka.colors.textPrimary),
            cursorBrush = SolidColor(Meka.colors.accent),
            keyboardOptions = KeyboardOptions(
                keyboardType = keyboard, imeAction = if (singleLine) ImeAction.Done else ImeAction.Default,
                capitalization = if (keyboard == KeyboardType.Text) KeyboardCapitalization.Sentences else KeyboardCapitalization.None,
            ),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            // Walk-through week 9, A5 (g11 6: "…/news/strike" over "-2"): a link's hyphens are drawn held, one character
            // for one, so it wraps at its slashes and dots, never inside a word; what's typed and saved is unchanged.
            visualTransformation = if (wraps) LinkHeldHyphens else androidx.compose.ui.text.input.VisualTransformation.None,
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = spoken },
        )
    }
}

/** Draws a pasted link with [os.meka.core.domain.LinkWrapRules.shown]: same length, so the offsets map one to one. */
private val LinkHeldHyphens = androidx.compose.ui.text.input.VisualTransformation { typed ->
    androidx.compose.ui.text.input.TransformedText(
        androidx.compose.ui.text.AnnotatedString(os.meka.core.domain.LinkWrapRules.shown(typed.text)),
        androidx.compose.ui.text.input.OffsetMapping.Identity,
    )
}

/** The tag of a task row in Link a task's sheet; the task's id follows. */
const val GOAL_LINK_TASK_TAG = "goal-link-task-"

/**
 * An open goal's Link a task sheet (walk-through week 5, A17): a field narrowing the list by a few words, your open tasks
 * not on this goal shown at once (one on another goal says so), a line when nothing is offered, Close · Link. Tapping a
 * task picks it (lit, light haptic); Link stays dark until a task still offered is picked and hands [onLink] its id.
 * Motion: the picked row's accent fill fades in (the sheet rises as the others do; reduced motion: a cross-fade).
 */
@Composable
internal fun GoalLinkSheetView(
    goalId: String, goalTitles: Map<String, String>,
    candidates: suspend (String) -> List<os.meka.core.domain.Task>,
    onLink: (String) -> Unit, onClose: () -> Unit,
) {
    val R = os.meka.core.domain.GoalLinkRules
    val haptics = rememberMekaHaptics()
    var query by rememberSaveable { mutableStateOf("") }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    var found by remember { mutableStateOf<List<os.meka.core.domain.Task>?>(null) }
    LaunchedEffect(query) { found = runCatching { candidates(query) }.getOrDefault(emptyList()) }
    val offered = found.orEmpty()
    GoalAddSheetFrame(
        R.sheet, query, { query = it },
        add = { picked?.takeIf { R.canLink(it, offered) }?.let(onLink) },
        onClose = onClose,
        canAdd = R.canLink(picked, offered),
        maxLength = GoalAddRules.MAX_TITLE,
    ) {
        val list = found
        if (list != null && list.isEmpty()) {
            Text(LoneWordGlue.kept(R.emptyLine(query)), style = MekaType.caption, color = Meka.colors.textSecondary,
                modifier = Modifier.testTag("goal-link-empty"))
        }
        list?.forEach { t ->
            val lit = t.id == picked
            val line = R.taskLine(t, goalId, goalTitles)
            val bg by androidx.compose.animation.animateColorAsState(
                if (lit) Meka.colors.accent else Meka.colors.surfaceRaised, MekaMotion.appear(Meka.reducedMotion), label = "link-task",
            )
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(bg)
                    .clickable(role = Role.Button) { haptics.light(); picked = t.id }
                    .semantics { contentDescription = R.spoken(t, line, lit) }
                    .testTag(GOAL_LINK_TASK_TAG + t.id)
                    .minTouch().padding(horizontal = MekaSpace.l, vertical = MekaSpace.m),
            ) {
                Text(t.title, style = MekaType.body, color = if (lit) Meka.colors.onAccent else Meka.colors.textPrimary, maxLines = 2)
                line?.let { Text(LoneWordGlue.kept(it), style = MekaType.caption, color = if (lit) Meka.colors.onAccent else Meka.colors.textSecondary) }
            }
        }
    }
}
