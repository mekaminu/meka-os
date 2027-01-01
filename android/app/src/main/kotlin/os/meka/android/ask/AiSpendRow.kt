package os.meka.android.ask

import os.meka.android.designsystem.lightCardEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.FoldChevron
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.minTouchSquare
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.shell.MoreItem
import os.meka.core.domain.AiFallbackLine
import os.meka.core.domain.AiFeatureRules
import os.meka.core.domain.AiGold
import os.meka.core.domain.AiSpendLine
import os.meka.core.domain.AiStatusView
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.MoneyTabs

/**
 * Settings → Navilife's AI (AI layer completeness slice 2): the status line as before ("On · $2.05 of $20 this month",
 * or "Not answering · its key stopped working · …" in amber), and once the server has metered something this month a tap unfolds
 * "This month by feature" with a row per kind of use ("Talk · 40 calls · $1.20") and a thin bar in ink for its share.
 * The rows stagger in under the heading and each bar grows from the left; the drawn chevron turns up as it opens. Reduced motion: the rows
 * appear at once and the bars are drawn full. Its grey lines keep their last words and dots together ([LoneWordGlue],
 * quality gate slice 60). While the AI can't answer (slice 3) an ⓘ on the row unfolds what each AI feature does
 * instead on a raised card ("While it's off · Morning brief · read from your day as it is…"), fading in (week 8, A15, core
 * [AiGold]: it was nine paragraphs, always open).
 *
 * [inBox]: walk-through 2026-11-22 A12 ("the Navilife's AI card overlaps the Obi card"): as a row inside Settings' Obi
 * box it is one more row under the box's hairline, like its neighbours, with no edge of its own; its own rounded edge
 * sat on the box's last divider and ran into the box's sides in Light. Standing alone it keeps its card edge.
 */
/** The whole row (its line, fallbacks and month), and its tappable line, for the screen tests. */
internal const val AI_SPEND_TAG = "ai-spend"
internal const val AI_ROW_TAG = "ai-row"
internal const val AI_INFO_TAG = "ai-info"

@Composable
internal fun AiSpendRow(ai: AiStatusView?, modifier: Modifier = Modifier, inBox: Boolean = false) {
    val reduced = Meka.reducedMotion
    val haptics = rememberMekaHaptics()
    var open by remember { mutableStateOf(false) }
    val canOpen = ai?.spend?.isNotEmpty() == true
    val fallbacks = ai?.fallbacks.orEmpty()
    var infoOpen by remember { mutableStateOf(false) }
    val line = ai?.line ?: "Checking…"
    val lineColor by animateColorAsState(
        if (ai?.lit != true) Meka.colors.textSecondary
        else if (AiGold.WARNING_IS_GOLD) Meka.colors.accent else Meka.colors.calendar3, MekaMotion.appear(reduced), label = "ai-line",
    )
    Column(
        modifier.testTag(AI_SPEND_TAG).fillMaxWidth()
            .clip(RoundedCornerShape(MekaRadius.m))
            .then(if (inBox) Modifier else Modifier.lightCardEdge(RoundedCornerShape(MekaRadius.m)))
            .background(Meka.colors.surface)
            .animateContentSize(MekaMotion.expand(reduced)),
    ) {
        Row(
            Modifier.testTag(AI_ROW_TAG).fillMaxWidth()
                .then(if (canOpen) Modifier.clickable(role = Role.Button) { haptics.tick(); open = !open } else Modifier)
                .semantics { if (canOpen) stateDescription = if (open) "expanded" else "collapsed" }
                .minTouch().padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(MoreItem.AI.label, style = MekaType.rowTitle, color = Meka.colors.textPrimary)
                AnimatedContent(
                    targetState = line,
                    transitionSpec = { fadeIn(MekaMotion.appear(reduced)) togetherWith fadeOut(MekaMotion.appear(reduced)) },
                    label = "ai-row-line",
                ) { l -> Text(LoneWordGlue.kept(l), style = MekaType.itemMeta, color = lineColor, maxLines = 3) }
            }
            // Week 8, A15 (g9a 12): what each feature does without the AI is help, behind an ⓘ (there only while it can't answer).
            AnimatedVisibility(fallbacks.isNotEmpty(), enter = fadeIn(MekaMotion.appear(reduced)), exit = fadeOut(MekaMotion.appear(reduced))) {
                Text(
                    MoneyTabs.INFO, style = MekaType.body, color = Meka.colors.textTertiary,
                    modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill))
                        .clickable(role = Role.Button) { haptics.tick(); infoOpen = !infoOpen }
                        .semantics {
                            contentDescription = AiFeatureRules.INFO_TITLE
                            stateDescription = if (infoOpen) "Shown" else "Hidden"
                        }
                        .minTouchSquare().testTag(AI_INFO_TAG),
                )
            }
            // The drawn fold chevron every folding box uses (A19): down while shut, up once open, never a bare glyph.
            if (canOpen) FoldChevron(open, Meka.colors.textSecondary, Modifier.padding(start = MekaSpace.xs))
        }
        // AI layer completeness slice 3: while it can't answer, what each AI feature does instead, once the ⓘ is tapped.
        AnimatedVisibility(infoOpen && fallbacks.isNotEmpty(), enter = fadeIn(MekaMotion.appear(reduced)), exit = fadeOut(MekaMotion.appear(reduced))) {
            Column(
                Modifier.padding(start = MekaSpace.m, end = MekaSpace.m, bottom = MekaSpace.m).fillMaxWidth()
                    .clip(RoundedCornerShape(MekaRadius.s)).background(Meka.colors.surfaceRaised)
                    .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
                verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
            ) {
                ai?.fallbackHeading?.let { Text(LoneWordGlue.kept(it), style = MekaType.caption, color = Meka.colors.textSecondary) }
                fallbacks.forEach { f -> FallbackLine(f) }
            }
        }
        if (open && ai != null && canOpen) {
            Column(
                Modifier.padding(start = MekaSpace.m, end = MekaSpace.m, bottom = MekaSpace.m),
                verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
            ) {
                ai.spendHeading?.let { Text(LoneWordGlue.kept(it), style = MekaType.caption, color = Meka.colors.textSecondary) }
                ai.spend.forEachIndexed { i, s -> SpendLine(s, i, reduced) }
            }
        }
    }
}

@Composable
private fun FallbackLine(f: AiFallbackLine) {
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Text(f.label, style = MekaType.caption, color = Meka.colors.textPrimary)
        Text(LoneWordGlue.kept(f.detail), style = MekaType.caption, color = Meka.colors.textSecondary)
    }
}

@Composable
private fun SpendLine(s: AiSpendLine, index: Int, reduced: Boolean) {
    var shown by remember { mutableStateOf(reduced) }
    LaunchedEffect(Unit) { if (!reduced) { kotlinx.coroutines.delay(40L * index); shown = true } }
    val alpha by animateFloatAsState(if (shown) 1f else 0f, MekaMotion.appear(reduced), label = "ai-spend-in")
    val grow by animateFloatAsState(if (shown) s.share.coerceIn(0.02f, 1f) else 0f, MekaMotion.expand(reduced), label = "ai-spend-bar")
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(s.label, style = MekaType.caption, color = Meka.colors.textPrimary.copy(alpha = alpha), modifier = Modifier.weight(1f))
            Text(s.detail, style = MekaType.caption, color = Meka.colors.textSecondary.copy(alpha = alpha))
        }
        Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(MekaRadius.s)).background(Meka.colors.surfaceRaised)) {
            Box(Modifier.fillMaxWidth(grow).height(3.dp).clip(RoundedCornerShape(MekaRadius.s)).background((if (AiGold.BAR_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary).copy(alpha = alpha)))
        }
    }
}
