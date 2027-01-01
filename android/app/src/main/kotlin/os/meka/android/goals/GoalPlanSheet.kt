package os.meka.android.goals

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.TickRing
import os.meka.android.designsystem.UndoPill
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.core.domain.GoalPlan
import os.meka.core.domain.GoalPlanRow
import os.meka.core.domain.GoalPlanRules
import os.meka.core.facade.GoalPlanKept

/** The tags the screen tests find Plan my goals by. */
const val GOALS_PLAN_TAG = "goals-plan"
const val GOAL_PLAN_ROW_TAG = "goal-plan-row-"
const val GOAL_PLAN_KEPT_TAG = "goal-plan-kept"

/**
 * Goals with habits, step 3: **Plan my goals**. The add sheet all of Goals' sheets share, its field a few lines tall
 * for an outline (typed, pasted, or said with the keyboard's mic); Read it reads it on the device, and the proposals
 * unfold under the field as Break it down's tickable rows (every row ticked; an indented row sits under its goal;
 * unticking a goal unticks what's under it). Changing the outline folds them away until it's read again. Keep N adds
 * the ticked rows and closes the sheet; [onKept] shows "Added … · Undo" on Goals. Motion: the proposals unfold
 * (reduced motion: a cross-fade); each tick ring draws its check; light haptic on ticks and Keep.
 */
@Composable
internal fun GoalPlanSheetView(
    read: suspend (String) -> GoalPlan,
    keep: suspend (GoalPlan, List<String>) -> GoalPlanKept?,
    onKept: (GoalPlanKept) -> Unit,
    onClose: () -> Unit,
) {
    val reduced = Meka.reducedMotion
    val haptics = rememberMekaHaptics()
    val scope = rememberCoroutineScope()
    var outline by rememberSaveable { mutableStateOf("") }
    var plan by remember { mutableStateOf<GoalPlan?>(null) }
    var ticked by remember { mutableStateOf(emptySet<String>()) }
    var busy by remember { mutableStateOf(false) }
    val shown = plan
    val canAdd = !busy && if (shown == null || shown.isEmpty) outline.isNotBlank() else ticked.isNotEmpty()
    GoalAddSheetFrame(
        GoalPlanRules.sheet.copy(addLabel = GoalPlanRules.buttonLabel(shown != null && !shown.isEmpty, ticked.size)),
        outline, { outline = it; plan = null; ticked = emptySet() },
        add = {
            busy = true
            scope.launch {
                val p = plan
                if (p == null || p.isEmpty) {
                    val r = runCatching { read(outline) }.getOrNull()
                    plan = r
                    ticked = r?.let(GoalPlanRules::allKeys).orEmpty()
                    busy = false
                } else {
                    val kept = keep(p, ticked.toList())
                    busy = false
                    if (kept != null) { onKept(kept); onClose() } else haptics.tick()
                }
            }
        },
        onClose = onClose,
        canAdd = canAdd,
        maxLength = GoalPlanRules.MAX_CHARS,
        closeOnAdd = false,
        singleLine = false,
    ) {
        val enter = if (reduced) fadeIn(MekaMotion.appear(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false))
        val exit = if (reduced) fadeOut(MekaMotion.appear(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false))
        AnimatedVisibility(shown != null, enter = enter, exit = exit) {
            val p = shown ?: return@AnimatedVisibility
            Column(Modifier.padding(top = MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                if (p.isEmpty) {
                    Text(GoalPlanRules.NOTHING_LINE, style = MekaType.caption, color = Meka.colors.textSecondary)
                } else {
                    Text(GoalPlanRules.readyLine(p), style = MekaType.caption, color = Meka.colors.textSecondary)
                    var label: String? = null
                    p.rows.forEach { r ->
                        val section = when {
                            r.parentKey != null -> null
                            r.isGoal -> GoalPlanRules.GOALS_LABEL
                            r.isTask -> GoalPlanRules.LOOSE_TASKS_LABEL
                            else -> GoalPlanRules.LOOSE_HABITS_LABEL
                        }
                        if (section != null && section != label) {
                            label = section
                            Text(section, style = MekaType.caption, color = Meka.colors.textTertiary, modifier = Modifier.padding(top = MekaSpace.xs))
                        }
                        PlanRow(r, r.key in ticked) { haptics.light(); ticked = GoalPlanRules.toggle(p, ticked, r.key) }
                    }
                }
            }
        }
    }
}

/** One proposal: an empty tick ring he taps (the ring draws its check), its words and what it is, indented under its goal. */
@Composable
private fun PlanRow(r: GoalPlanRow, on: Boolean, toggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = (r.depth * 24).dp).clip(RoundedCornerShape(MekaRadius.s))
            .clickable(role = Role.Checkbox) { toggle() }
            .semantics { contentDescription = (if (on) "Don't keep " else "Keep ") + r.title + ", " + r.meta }
            .testTag(GOAL_PLAN_ROW_TAG + r.key).minTouch(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TickRing(on, Modifier.size(24.dp).clip(CircleShape))
        Spacer(Modifier.width(MekaSpace.m))
        Column(Modifier.weight(1f)) {
            Text(r.title, style = if (r.isGoal) MekaType.cardTitle else MekaType.rowTitle, color = Meka.colors.textPrimary)
            Text(r.meta, style = MekaType.caption, color = Meka.colors.textSecondary)
        }
    }
}

/** "Added 3 goals, 7 habits and 8 tasks · Undo" under Plan my goals after Keep. */
@Composable
internal fun GoalPlanKeptLine(kept: GoalPlanKept, modifier: Modifier, undo: () -> Unit) {
    Row(modifier.fillMaxWidth().testTag(GOAL_PLAN_KEPT_TAG), verticalAlignment = Alignment.CenterVertically) {
        Text(kept.line, style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.weight(1f))
        UndoPill(spoken = "Undo: ${kept.line}", ink = goalsInk(false)) { undo() }
    }
}
