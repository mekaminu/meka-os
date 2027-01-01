package os.meka.android.goals

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.launch
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.lightCardEdge
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.today.SectionLabel
import os.meka.core.domain.GoalItem
import os.meka.core.domain.Task
import os.meka.core.domain.TopPrioritiesView
import os.meka.core.domain.TopPriorityRow
import os.meka.core.domain.TopPriorityRules

/** The tags the screen tests find Top priorities by. */
const val TOP_PRIORITIES_TAG = "top-priorities"
const val TOP_PRIORITIES_ADD_TAG = "top-priorities-add"
const val TOP_PRIORITIES_SAID_TAG = "top-priorities-said"

/** What Top priorities needs from the core (goals with habits, step 6). */
internal class TopPrioritiesActions(
    val load: suspend () -> TopPrioritiesView,
    val candidates: suspend () -> List<Task>,
    /** Each returns the line to say, or throws. */
    val add: suspend (String) -> String,
    val remove: suspend (String) -> String,
    val move: suspend (String, Int) -> String?,
    val link: suspend (String, String?) -> Unit,
    val undo: suspend () -> Boolean,
    /** Today and the goals as shown, so the list reads itself again when a task is done or planned. */
    val key: Any?,
)

/**
 * Goals with habits, step 6: **Top priorities** on Goals. His loose tasks numbered in his order in one card; press and
 * hold a row, then drag, to move it (Move up / Move down in its open row and as screen-reader actions); a tapped row
 * opens Towards a goal (its goals as chips) and Take off the list. "+ Add a priority" opens the pick from his loose
 * tasks. Every change says its line with Undo. Rows glide to their new places (catalogue: replan); a dragged row lifts.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TopPrioritiesSection(goals: List<GoalItem>, actions: TopPrioritiesActions, modifier: Modifier = Modifier) {
    val haptics = rememberMekaHaptics()
    val scope = rememberCoroutineScope()
    var asked by remember { mutableIntStateOf(0) }
    val view by produceState(TopPrioritiesView.EMPTY, actions.key, asked) {
        value = runCatching { actions.load() }.getOrDefault(value)
    }
    var open by remember { mutableStateOf<String?>(null) }
    var picking by remember { mutableStateOf(false) }
    var said by remember { mutableStateOf<String?>(null) }
    var canUndo by remember { mutableStateOf(false) }
    val reduced = Meka.reducedMotion
    fun run(block: suspend () -> String?) {
        scope.launch {
            val r = runCatching { block() }
            if (r.isSuccess) { haptics.light(); r.getOrNull()?.let { said = it; canUndo = true } } else { haptics.reject(); said = r.exceptionOrNull()?.message; canUndo = false }
            asked++
        }
    }
    Column(modifier.fillMaxWidth().testTag(TOP_PRIORITIES_TAG).animateContentSize(MekaMotion.replan(reduced)), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        SectionLabel(TopPriorityRules.LABEL)
        Text(view.line, style = MekaType.itemMeta, color = Meka.colors.textSecondary)
        if (view.rows.isNotEmpty()) {
            var rowHeight by remember { mutableFloatStateOf(0f) }
            var dragging by remember { mutableStateOf<String?>(null) }
            var dragY by remember { mutableFloatStateOf(0f) }
            val rows by rememberUpdatedState(view.rows)
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised)
                    .lightCardEdge(RoundedCornerShape(MekaRadius.m)).padding(vertical = MekaSpace.xxs),
            ) {
                view.rows.forEachIndexed { i, r ->
                    val lifted = dragging == r.id
                    Column(
                        Modifier.fillMaxWidth()
                            .onSizeChanged { if (i == 0) rowHeight = it.height.toFloat() }
                            .graphicsLayer {
                                translationY = if (lifted) dragY else 0f
                                shadowElevation = if (lifted && !reduced) 8f else 0f
                            }
                            .background(if (lifted) Meka.colors.surface else Meka.colors.surfaceRaised)
                            .pointerInput(r.id) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { haptics.tick(); dragging = r.id; dragY = 0f },
                                    onDrag = { c, amount -> c.consume(); dragY += amount.y },
                                    onDragEnd = {
                                        val from = rows.indexOfFirst { it.id == r.id }
                                        val to = TopPriorityRules.dropIndex(from, dragY, rowHeight, rows.size)
                                        dragging = null; dragY = 0f
                                        if (to != from) run { actions.move(r.id, to) }
                                    },
                                    onDragCancel = { dragging = null; dragY = 0f },
                                )
                            }
                            .clickable(role = Role.Button) { haptics.tick(); open = if (open == r.id) null else r.id }
                            .semantics {
                                contentDescription = TopPriorityRules.spoken(r)
                                customActions = listOfNotNull(
                                    CustomAccessibilityAction(TopPriorityRules.MOVE_UP) { run { actions.move(r.id, i - 1) }; true }.takeIf { i > 0 },
                                    CustomAccessibilityAction(TopPriorityRules.MOVE_DOWN) { run { actions.move(r.id, i + 1) }; true }.takeIf { i < view.rows.size - 1 },
                                    CustomAccessibilityAction(TopPriorityRules.TAKE_OFF) { run { actions.remove(r.id) }; true },
                                )
                            }
                            .minTouch().padding(horizontal = MekaSpace.l, vertical = MekaSpace.xs)
                            .testTag("top-priority-${r.id}"),
                    ) {
                        PriorityLine(r)
                        AnimatedVisibility(open == r.id) {
                            RowActions(r, i, view.rows.size, goals,
                                move = { to -> run { actions.move(r.id, to) } },
                                link = { g -> run { actions.link(r.id, g); null } },
                                remove = { open = null; run { actions.remove(r.id) } },
                            )
                        }
                    }
                }
            }
        }
        if (view.canAdd || picking) {
            GoalAddRowView(TopPriorityRules.addRow, Modifier.testTag(TOP_PRIORITIES_ADD_TAG), gold = false) { picking = !picking }
        }
        AnimatedVisibility(picking) {
            val cands by produceState(emptyList<Task>(), picking, asked) { value = runCatching { actions.candidates() }.getOrDefault(emptyList()) }
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised)
                    .lightCardEdge(RoundedCornerShape(MekaRadius.m)).padding(MekaSpace.m),
                verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
            ) {
                Text(TopPriorityRules.ADD_TITLE, style = MekaType.cardTitle, color = Meka.colors.textPrimary)
                if (cands.isEmpty()) Text(TopPriorityRules.ADD_EMPTY, style = MekaType.caption, color = Meka.colors.textSecondary)
                cands.take(8).forEach { t ->
                    Text(
                        t.title, style = MekaType.rowTitle, color = Meka.colors.textPrimary,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.s))
                            .clickable(role = Role.Button) { run { actions.add(t.id) } }
                            .minTouch().padding(vertical = MekaSpace.xs).testTag("top-priority-pick-${t.id}"),
                    )
                }
                Text(TopPriorityRules.CLOSE, style = MekaType.itemMeta, color = Meka.colors.textSecondary,
                    modifier = Modifier.clickable(role = Role.Button) { picking = false }.minTouch())
            }
        }
        said?.let { line ->
            Row(Modifier.fillMaxWidth().testTag(TOP_PRIORITIES_SAID_TAG), verticalAlignment = Alignment.CenterVertically) {
                Text(line, style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.weight(1f))
                if (canUndo) Text(TopPriorityRules.UNDO, style = MekaType.itemMeta, color = Meka.colors.textPrimary,
                    modifier = Modifier.clickable(role = Role.Button) {
                        haptics.tick(); canUndo = false; said = null
                        scope.launch { runCatching { actions.undo() }; asked++ }
                    }.minTouch().padding(horizontal = MekaSpace.xs))
            }
        }
    }
}

/** "1  Email Sam" with "Towards Clear the garage" under it; the first three's number in the strong ink. */
@Composable
internal fun PriorityLine(r: TopPriorityRow) {
    Row(verticalAlignment = Alignment.Top) {
        Text("${r.number}", style = MekaType.itemTitle, color = if (r.onToday) Meka.colors.textPrimary else Meka.colors.textTertiary, // type: ok (a figure)
            modifier = Modifier.widthIn(min = MekaSpace.l))
        Spacer(Modifier.width(MekaSpace.xs))
        Column(Modifier.weight(1f)) {
            Text(r.title, style = MekaType.rowTitle, color = Meka.colors.textPrimary)
            // Coloured tags, slice 4: its goal line, then the task's tag as its pill (fades in when set).
            if (r.goalLine != null || r.tag != null) Row(verticalAlignment = Alignment.CenterVertically) {
                r.goalLine?.let { Text(it, style = MekaType.itemMeta, color = Meka.colors.textSecondary, modifier = Modifier.weight(1f, fill = false)) }
                os.meka.android.today.TaskTagPillSlot(r.tag, Modifier.padding(start = if (r.goalLine != null) MekaSpace.xs else 0.dp))
            }
        }
    }
}

/** An open row: Move up · Move down, Towards a goal (its goals as chips, No goal), Take off the list. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RowActions(r: TopPriorityRow, i: Int, size: Int, goals: List<GoalItem>, move: (Int) -> Unit, link: (String?) -> Unit, remove: () -> Unit) {
    Column(Modifier.padding(top = MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            if (i > 0) Chip(TopPriorityRules.MOVE_UP, false) { move(i - 1) }
            if (i < size - 1) Chip(TopPriorityRules.MOVE_DOWN, false) { move(i + 1) }
            Chip(TopPriorityRules.TAKE_OFF, false, remove)
        }
        if (goals.isNotEmpty()) {
            Text(TopPriorityRules.LINK_GOAL, style = MekaType.caption, color = Meka.colors.textTertiary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                Chip(TopPriorityRules.NO_GOAL, r.goalId == null) { link(null) }
                goals.forEach { g -> Chip(g.title, r.goalId == g.id) { link(g.id) } }
            }
        }
    }
}

@Composable
private fun Chip(label: String, on: Boolean, onTap: () -> Unit) {
    Text(
        label, style = MekaType.itemMeta, color = if (on) Meka.colors.background else Meka.colors.textPrimary,
        modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill)).background(if (on) Meka.colors.textPrimary else Meka.colors.surface)
            .clickable(role = Role.Button, onClick = onTap).minTouch().padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
    )
}
