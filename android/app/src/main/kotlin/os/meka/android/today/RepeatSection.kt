package os.meka.android.today

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.semantics.selected
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import os.meka.android.designsystem.TickRing
import os.meka.android.ask.litGold
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.minTouchInPlace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.core.domain.TextAutosave
import os.meka.core.domain.ChecklistItem
import os.meka.core.domain.RepeatChoice
import os.meka.core.domain.Task
import os.meka.core.domain.TaskSheetGold

/**
 * Repeat row in the task detail: shows the rule and expands into the picker (motion: the list unfolds from the row;
 * reduced motion cross-fades). Choosing closes it again.
 */
@Composable
internal fun RepeatSection(task: Task, actions: TodayActions) {
    val reduced = Meka.reducedMotion
    var open by rememberSaveable(task.id) { mutableStateOf(false) }
    var choices by remember(task.id) { mutableStateOf<List<RepeatChoice>>(emptyList()) }
    LaunchedEffect(task.id, task.recurrenceRule, task.occurrenceDay, task.scheduledAtMs, task.dueAtMs, open) {
        if (open) choices = runCatching { actions.repeatChoices(task.id) }.getOrDefault(emptyList())
    }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m))
            .clickable(role = Role.Button) { open = !open }.minTouch().padding(vertical = MekaSpace.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Repeat", style = MekaType.itemTitle, color = Meka.colors.textPrimary)
        Spacer(Modifier.weight(1f))
        // Week 8, A15: in the page's ink, quiet while it doesn't repeat (as Remind me's Off).
        Text(task.repeatLabel ?: "Doesn't repeat", style = MekaType.itemMeta, modifier = Modifier.goldMark(TaskSheetGold.VALUE_IS_GOLD),
            color = if (task.repeatLabel != null) sheetInk(TaskSheetGold.VALUE_IS_GOLD) else Meka.colors.textSecondary)
    }
    AnimatedVisibility(
        visible = open && choices.isNotEmpty(),
        enter = if (reduced) fadeIn(MekaMotion.expand(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false)),
        exit = if (reduced) fadeOut(MekaMotion.expand(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false)),
    ) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised)
                .padding(vertical = MekaSpace.xs),
        ) {
            choices.forEach { c ->
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.RadioButton) { actions.setRepeat(task.id, c.rule); open = false }
                        .minTouch().padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(c.label, style = MekaType.body, color = Meka.colors.textPrimary, modifier = Modifier.weight(1f))
                    if (c.selected) Text("✓", style = MekaType.itemMeta, color = sheetInk(TaskSheetGold.LINK_IS_GOLD))
                }
            }
        }
    }
}

/**
 * Goal: link this task to one of your goals, so finishing it counts towards the goal's progress. Shown only once a
 * goal exists. The lit chip is the current link; "No goal" unlinks.
 */
@Composable
internal fun GoalSection(task: Task, actions: TodayActions) {
    val goals by actions.goals.collectAsState()
    if (goals.goals.isEmpty() && task.goalId == null) return
    SectionLabel("Goal", Modifier.padding(top = MekaSpace.l))
    val options = listOf<Pair<String?, String>>(null to "No goal") + goals.goals.map { it.id to it.title }
    Row(Modifier.sheetCard().testTag(TASK_SHEET_CARD_TAG).horizontalScroll(rememberScrollState()).padding(vertical = MekaSpace.xs), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        options.forEach { (id, label) ->
            val lit = id == task.goalId
            val bg by animateColorAsState(if (lit) sheetChipFill(TaskSheetGold.CHIP_IS_GOLD) else Meka.colors.surfaceRaised, MekaMotion.appear(Meka.reducedMotion), label = "goal-chip")
            Text(
                label, style = MekaType.caption, color = if (lit) sheetChipInk(TaskSheetGold.CHIP_IS_GOLD) else Meka.colors.textPrimary, maxLines = 1,
                // Walk-through 2026-11-22 A21: drawn as before, its tap a whole 48 dp in place.
                modifier = Modifier.minTouchInPlace().clip(RoundedCornerShape(MekaRadius.pill))
                    .semantics { selected = lit; litGold = lit && TaskSheetGold.CHIP_IS_GOLD }
                    .clickable(role = Role.Button) { if (!lit) actions.setGoal(task.id, id) }
                    .wrapContentHeight().clip(RoundedCornerShape(MekaRadius.pill)).background(bg)
                    .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
            )
        }
    }
}

/** The task sheet's Tag row and one of its chips (screen tests). */
internal const val TASK_SHEET_TAG_ROW = "task-sheet-tag-row"
internal fun tagChipTag(id: String?): String = "task-sheet-tag-" + (id ?: "none")

/**
 * Coloured tags, slice 2 (Meka 2027-01-01 10:46): the sheet's Tag row, the same chip row as Goal's: "No tag" then his
 * tags, each with its colour dot; one tag per task for now (said under the chips). A tap sets it with Undo on the
 * screen's bar; the lit chip blends in (appear); reduced motion: the same, quicker.
 */
@Composable
internal fun TagSection(task: Task, actions: TodayActions) {
    val tags by actions.tags.collectAsState()
    if (tags.isEmpty()) return
    val current = actions.tagIdOf(task)
    SectionLabel(os.meka.core.domain.TaskTagRules.ROW_TITLE, Modifier.padding(top = MekaSpace.l))
    Column(Modifier.sheetCard().testTag(TASK_SHEET_CARD_TAG).padding(vertical = MekaSpace.xs)) {
        Row(Modifier.testTag(TASK_SHEET_TAG_ROW).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            val options = listOf<Pair<String?, os.meka.core.domain.TaskTag?>>(null to null) + tags.map { it.id to it }
            options.forEach { (id, tag) ->
                val lit = id == current
                val bg by animateColorAsState(if (lit) sheetChipFill(TaskSheetGold.CHIP_IS_GOLD) else Meka.colors.surfaceRaised, MekaMotion.appear(Meka.reducedMotion), label = "tag-chip")
                Row(
                    Modifier.minTouchInPlace().clip(RoundedCornerShape(MekaRadius.pill))
                        .semantics(mergeDescendants = true) { selected = lit; litGold = lit && TaskSheetGold.CHIP_IS_GOLD }
                        .clickable(role = Role.Button) { if (!lit) actions.setTag(task.id, id) }
                        .testTag(tagChipTag(id))
                        .wrapContentHeight().clip(RoundedCornerShape(MekaRadius.pill)).background(bg)
                        .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (tag != null) {
                        os.meka.android.ask.TagDot(tag.colour, 8.dp)
                        Spacer(Modifier.width(MekaSpace.xxs + 2.dp))
                    }
                    Text(
                        tag?.name ?: os.meka.core.domain.TaskTagRules.NO_TAG, style = MekaType.caption,
                        color = if (lit) sheetChipInk(TaskSheetGold.CHIP_IS_GOLD) else Meka.colors.textPrimary, maxLines = 1,
                    )
                }
            }
        }
        Text(os.meka.core.domain.TaskTagRules.ONE_PER_TASK, style = MekaType.caption, color = Meka.colors.textTertiary,
            modifier = Modifier.padding(top = MekaSpace.xxs))
    }
}
