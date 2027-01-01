package os.meka.android.today

import os.meka.android.designsystem.SmallPill
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import os.meka.android.ask.litGold
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.minTouchInPlace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.lists.DayPickerDialog
import os.meka.core.domain.Task
import os.meka.core.domain.TaskSheetGold
import os.meka.core.domain.TaskWhenRules
import os.meka.core.domain.TaskNotesRules

/**
 * When (Fold review 2026-10-08, item 8): the row says "Today · 14:30" and unfolds in place (expand spring; reduced
 * motion cross-fades) into Today · Tomorrow · (a picked day) · Pick a date, then the time: "Add a time", or ‹ 14:30 ›
 * stepping a quarter hour with a tick haptic (the digits cross-fade) and "No time". A time plans the task on that
 * day's timeline; a later day takes it out of Today until then. Chips blend their colour with a tick haptic.
 */
@Composable
internal fun WhenSection(task: Task, actions: TodayActions) {
    val reduced = Meka.reducedMotion
    val haptics = rememberMekaHaptics()
    var open by rememberSaveable(task.id) { mutableStateOf(false) }
    var picking by remember(task.id) { mutableStateOf(false) }
    val v = actions.whenOf(task)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m))
            .clickable(role = Role.Button) { open = !open }.minTouch().padding(vertical = MekaSpace.xs)
            .semantics { contentDescription = "When, ${v.label}" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("When", style = MekaType.rowTitle, color = Meka.colors.textPrimary)
        Spacer(Modifier.weight(1f))
        // Week 8, A15: the value is in the page's ink, red while overdue (as Needs you's card), never gold.
        FadeText(v.label) {
            Text(it, style = MekaType.itemMeta, color = if (v.overdue) Meka.colors.critical else sheetInk(TaskSheetGold.VALUE_IS_GOLD),
                modifier = Modifier.goldMark(TaskSheetGold.VALUE_IS_GOLD))
        }
    }
    AnimatedVisibility(
        visible = open,
        enter = if (reduced) fadeIn(MekaMotion.expand(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false)),
        exit = if (reduced) fadeOut(MekaMotion.expand(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false)),
    ) {
        Column(Modifier.fillMaxWidth().padding(bottom = MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                v.chips.forEach { c ->
                    WhenChip(c.label, c.selected) {
                        if (!c.selected) { haptics.tick(); actions.setWhen(task.id, c.day, v.minute) }
                    }
                }
                WhenChip("Pick a date", false) { picking = true }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                val minute = v.minute
                if (minute == null) {
                    WhenChip("Add a time", false) { haptics.tick(); actions.setWhen(task.id, v.day, v.suggestedMinute) }
                } else {
                    StepText("‹", "15 minutes earlier") { haptics.tick(); actions.setWhen(task.id, v.day, TaskWhenRules.step(minute, -1)) }
                    FadeText(TaskWhenRules.timeLabel(minute)) {
                        Text(it, style = MekaType.itemTitle, color = Meka.colors.textPrimary, modifier = Modifier.padding(horizontal = MekaSpace.xs)) // type: ok (a figure: the time)
                    }
                    StepText("›", "15 minutes later") { haptics.tick(); actions.setWhen(task.id, v.day, TaskWhenRules.step(minute, 1)) }
                    Spacer(Modifier.padding(start = MekaSpace.xs))
                    WhenChip("No time", false) { haptics.tick(); actions.setWhen(task.id, v.day, null) }
                }
            }
        }
    }
    if (picking) {
        DayPickerDialog(
            initialDay = v.day,
            onPick = { day ->
                val today = v.chips.first().day
                if (day >= today) { haptics.tick(); actions.setWhen(task.id, day, v.minute) }
            },
            onDismiss = { picking = false },
        )
    }
}

/**
 * Remind me (Fold review 2026-10-08, item 8): the row says "Off" or when ("Today · 14:15") and unfolds in place like
 * When into the chips still ahead (At 14:30 · 15 min before · 1 h before, or In 1 h · 13:00 · 18:00) and Off. The
 * reminder is a heads-up through the notification governor (quiet hours apply; an exact alarm when allowed) and moves
 * with the task's When. Chips blend their colour with a tick haptic; the label cross-fades.
 */
@Composable
internal fun ReminderSection(task: Task, actions: TodayActions) {
    val reduced = Meka.reducedMotion
    val haptics = rememberMekaHaptics()
    var open by rememberSaveable(task.id) { mutableStateOf(false) }
    val v = actions.reminderOf(task)
    if (v.choices.isEmpty() && !v.isSet) return
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m))
            .clickable(role = Role.Button) { open = !open }.minTouch().padding(vertical = MekaSpace.xs)
            .semantics { contentDescription = "Remind me, ${v.label}" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Remind me", style = MekaType.rowTitle, color = Meka.colors.textPrimary)
        Spacer(Modifier.weight(1f))
        FadeText(v.label) { Text(it, style = MekaType.itemMeta, color = if (v.isSet) sheetInk(TaskSheetGold.VALUE_IS_GOLD) else Meka.colors.textSecondary) }
    }
    AnimatedVisibility(
        visible = open,
        enter = if (reduced) fadeIn(MekaMotion.expand(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false)),
        exit = if (reduced) fadeOut(MekaMotion.expand(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false)),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(bottom = MekaSpace.xs).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs),
        ) {
            v.choices.forEach { c ->
                WhenChip(c.label, c.selected) {
                    haptics.tick()
                    actions.setReminder(task.id, if (c.selected) null else c.atMs)
                }
            }
            if (v.isSet) WhenChip("Off", false) { haptics.tick(); actions.setReminder(task.id, null) }
        }
    }
}

@Composable
private fun FadeText(target: String, content: @Composable (String) -> Unit) {
    val reduced = Meka.reducedMotion
    AnimatedContent(target, transitionSpec = { fadeIn(MekaMotion.appear(reduced)) togetherWith fadeOut(MekaMotion.appear(reduced)) }, label = "when") {
        content(it)
    }
}

@Composable
private fun WhenChip(label: String, lit: Boolean, onClick: () -> Unit) {
    val bg by animateColorAsState(if (lit) sheetChipFill(TaskSheetGold.CHIP_IS_GOLD) else Meka.colors.surfaceRaised, MekaMotion.appear(Meka.reducedMotion), label = "when-chip")
    Text(
        label, style = MekaType.caption, color = if (lit) sheetChipInk(TaskSheetGold.CHIP_IS_GOLD) else Meka.colors.textPrimary, maxLines = 1,
        // Walk-through 2026-11-22 A21: the chip is drawn as before, its tap a whole 48 dp in place.
        modifier = Modifier.minTouchInPlace().clip(RoundedCornerShape(MekaRadius.pill))
            .semantics { selected = lit; litGold = lit && TaskSheetGold.CHIP_IS_GOLD }
            .clickable(role = Role.Button) { onClick() }
            .wrapContentHeight().clip(RoundedCornerShape(MekaRadius.pill)).background(bg)
            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
    )
}

@Composable
private fun StepText(symbol: String, description: String, onClick: () -> Unit) {
    Text(
        symbol, style = MekaType.itemTitle, color = sheetInk(TaskSheetGold.LINK_IS_GOLD), // type: ok (a glyph)
        modifier = Modifier.minTouchInPlace().clip(RoundedCornerShape(MekaRadius.pill))
            .clickable(role = Role.Button) { onClick() }
            .semantics { contentDescription = description }
            .wrapContentHeight().clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.surfaceRaised)
            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xxs),
    )
}

/**
 * Notes (walk-through 2026-11-22 A17: no open box in the sheet): with no notes, one "+ Add notes" row; with notes,
 * they show whole, each in the sheet's card. A tap on either opens the field in place (expand spring + fade; reduced motion
 * fades), focused, with Done at its foot. Saved a moment after typing stops, on Done and when the detail closes;
 * blank clears them and the row comes back. A change from the other device shows once you aren't typing.
 */
@Composable
internal fun NotesSection(task: Task, actions: TodayActions) {
    val reduced = Meka.reducedMotion
    val haptics = rememberMekaHaptics()
    SectionLabel(TaskNotesRules.LABEL, Modifier.padding(top = MekaSpace.l))
    var text by remember(task.id) { mutableStateOf(task.notes.orEmpty()) }
    var dirty by remember(task.id) { mutableStateOf(false) }
    var editing by remember(task.id) { mutableStateOf(false) }
    // Synced notes arrive when nothing is waiting to be saved here.
    LaunchedEffect(task.notes) { if (!dirty) text = task.notes.orEmpty() }
    val save: () -> Unit = {
        if (dirty) {
            actions.setNotes(task.id, text)
            dirty = false
        }
    }
    LaunchedEffect(text, dirty) {
        if (dirty) { delay(NOTES_SAVE_MS); save() }
    }
    DisposableEffect(task.id) { onDispose { save() } }
    val focus = remember { FocusRequester() }
    LaunchedEffect(editing) { if (editing) runCatching { focus.requestFocus() } }
    AnimatedContent(
        editing,
        transitionSpec = {
            if (reduced) fadeIn(MekaMotion.appear(true)) togetherWith fadeOut(MekaMotion.appear(true))
            else (fadeIn(MekaMotion.appear(false)) + expandVertically(MekaMotion.expand(false))) togetherWith fadeOut(MekaMotion.appear(false))
        },
        label = "notes",
    ) { open ->
        val shown = TaskNotesRules.shown(text)
        when {
            open -> Column(
                Modifier.sheetCard().testTag(TASK_SHEET_CARD_TAG).padding(top = MekaSpace.m),
            ) {
                Box(Modifier.fillMaxWidth()) {
                    if (text.isEmpty()) Text(TaskNotesRules.HINT, style = MekaType.body, color = Meka.colors.textTertiary)
                    BasicTextField(
                        value = text,
                        onValueChange = { text = it; dirty = true },
                        textStyle = MekaType.body.copy(color = Meka.colors.textPrimary),
                        cursorBrush = SolidColor(Meka.colors.accent),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp).focusRequester(focus)
                            .semantics { contentDescription = TaskNotesRules.LABEL },
                    )
                }
                Row(Modifier.fillMaxWidth()) {
                    Spacer(Modifier.weight(1f))
                    Text(
                        TaskNotesRules.DONE, style = MekaType.itemMeta, color = sheetInk(TaskSheetGold.LINK_IS_GOLD),
                        modifier = Modifier.goldMark(TaskSheetGold.LINK_IS_GOLD).clip(RoundedCornerShape(MekaRadius.m))
                            .clickable(role = Role.Button) {
                                haptics.tick()
                                val keep = TaskNotesRules.saved(text).orEmpty()
                                if (keep != text) { text = keep; dirty = true }
                                save(); editing = false
                            }
                            .minTouch().padding(horizontal = MekaSpace.xs),
                    )
                }
            }
            shown != null -> Text(
                shown, style = MekaType.body, color = Meka.colors.textPrimary,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.l))
                    .clickable(role = Role.Button) { haptics.light(); editing = true }
                    .semantics { contentDescription = TaskNotesRules.EDIT_DESCRIPTION }
                    .sheetCard().testTag(TASK_SHEET_CARD_TAG).padding(vertical = MekaSpace.m),
            )
            else -> Text(
                TaskNotesRules.ADD, style = MekaType.body, color = sheetInk(TaskSheetGold.LINK_IS_GOLD),
                modifier = Modifier.fillMaxWidth().goldMark(TaskSheetGold.LINK_IS_GOLD).clip(RoundedCornerShape(MekaRadius.l))
                    .clickable(role = Role.Button) { haptics.light(); editing = true }
                    .sheetCard().testTag(TASK_SHEET_CARD_TAG).minTouch().padding(vertical = MekaSpace.xs),
            )
        }
    }
}

private const val NOTES_SAVE_MS = 800L

/**
 * The detail's actions as pills, like Up next's: Done (the sheet's one gold; outlined beside a list with its own,
 * [doneIsGold]) · Skip (repeating) · Tomorrow · Someday (one-off);
 * Delete is a red-lettered pill under them (week 8, A15), with an undo bar rather than a dialog.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetailActions(task: Task, actions: TodayActions, doneIsGold: Boolean = true) {
    val haptics = rememberMekaHaptics()
    val reduced = Meka.reducedMotion
    val offer = os.meka.core.domain.ChecklistRules.footLine(task)
    Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        // Walk-through 2026-12-20 A5 (g17 1): every item ticked, the foot says so right over Done, its one button, so
        // the offer is never under the bar's fade and never a second Complete. Motion: unfolds on the expand spring
        // with a fade (catalogue "Checklists"); reduced motion fades only.
        AnimatedVisibility(
            visible = offer != null,
            enter = if (reduced) fadeIn(MekaMotion.expand(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false)),
            exit = if (reduced) fadeOut(MekaMotion.expand(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false)),
        ) {
            Text(
                offer ?: os.meka.core.domain.ChecklistRules.COMPLETE_OFFER, style = MekaType.body, color = Meka.colors.textPrimary,
                modifier = Modifier.fillMaxWidth().testTag(TASK_SHEET_OFFER_TAG),
            )
        }
        // The pills wrap rather than running off the edge, so Someday is never cut (walk-through A10).
        FlowRow(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            DetailPill("Done", filled = doneIsGold, Modifier.testTag(TASK_SHEET_DONE_TAG), outlined = !doneIsGold) { haptics.light(); actions.complete(task.id) }
            if (task.isRepeating) DetailPill("Skip", filled = false) { haptics.tick(); actions.skip(task.id) }
            // Not on a task already on tomorrow or later (walk-through 2026-12-01 A13: it would move a further day).
            if (actions.whenOf(task).offersTomorrow) DetailPill("Tomorrow", filled = false) { haptics.tick(); actions.snooze(task.id) }
            if (!task.isRepeating) DetailPill("Someday", filled = false) { haptics.tick(); actions.someday(task.id) }
        }
        SmallPill("Delete", Meka.colors.critical, "Delete") { haptics.tick(); actions.delete(task.id) }
    }
}

@Composable
private fun DetailPill(label: String, filled: Boolean, modifier: Modifier = Modifier, outlined: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(MekaRadius.pill)
    Text(
        label, style = MekaType.caption, maxLines = 1,
        color = if (filled) Meka.colors.onAccent else Meka.colors.textPrimary,
        modifier = modifier.goldMark(filled).clip(shape)
            .background(if (filled) Meka.colors.accent else Meka.colors.surfaceRaised)
            .then(if (outlined) Modifier.border(1.dp, Meka.colors.textPrimary, shape) else Modifier)
            .clickable(role = Role.Button) { onClick() }
            .minTouch().padding(horizontal = MekaSpace.l),
    )
}
