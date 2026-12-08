package os.meka.android.review

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import os.meka.android.ask.litGold
import os.meka.core.domain.ReviewPageGold
import androidx.compose.ui.unit.dp
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.goals.fold
import os.meka.android.goals.unfold
import os.meka.android.today.SectionLabel
import os.meka.android.notify.NotifyChoiceRowView
import os.meka.android.notify.NotifyChoiceSheetView
import os.meka.core.domain.BalanceArea
import os.meka.core.domain.BalanceCountChoiceRules
import os.meka.core.domain.BalanceRow
import os.meka.core.domain.BalanceRules
import os.meka.core.domain.BalanceTargetChoiceRules
import os.meka.core.domain.BalanceView
import os.meka.core.domain.DurationGlue
import os.meka.core.domain.LoneWordGlue

/** The tag the screen tests find a "Count as" row by. */
const val BALANCE_COUNT_ROW_TAG = "balance-count-row"
const val BALANCE_TARGET_ROW_TAG = "balance-target-row"

/** A grey line as drawn: durations and the last words kept together (quality gate slice 62). */
private fun shown(line: String): String = LoneWordGlue.kept(DurationGlue.kept(line))

/**
 * Balance view in the weekly review (V2, slice 1): the reviewed week's time across Work, Family, Health and Self, each
 * with its bar against his target, a status ("Met" in the accent, "2 h short", "3 h over" for work in strong ink) and
 * what counted; "Targets ›" unfolds a card row per area ("Family" · "8 h a week") opening a sheet of its choices
 * (synced; week 5 A17, they were chips). The sources line says what is counted.
 *
 * Motion (catalogue "Weekly review"): the section staggers in with the review's others; each bar fills on appear and
 * glides to a new target; statuses cross-fade and blend to the accent; Targets unfolds in place (expand spring, the
 * chevron turns, tick haptic); a target's sheet rises over a fading scrim, its lit dot blends, a choice ticks. Reduced motion: cross-fades, bars set.
 *
 * Slice 5: "Count as …": each event with no clear area is listed under the balance as a row opening a sheet (Family,
 * Health, Self, Work, Don't count; week 5 A17, they were chips); a choice counts every event with that title (synced), the row folds away and the line says so with
 * Undo. His choices are listed under Targets, each with Forget.
 */
internal fun LazyListScope.balanceItems(
    balance: BalanceView,
    said: String?,
    index: Int,
    onTarget: (BalanceArea, Int) -> Unit,
    onToggle: () -> Unit,
    countSaid: String? = null,
    onCountAs: (String, String) -> Unit = { _, _ -> },
    onUndoCount: () -> Unit = {},
) {
    if (balance.rows.isEmpty()) return
    item(key = "h-balance") {
        Column(Modifier.padding(top = MekaSpace.l).appear(rememberAppearance(index))) {
            SectionLabel(BalanceRules.TITLE)
            Crossfade(balance.line, animationSpec = MekaMotion.appear(Meka.reducedMotion), label = "balance-line") { l ->
                Text(shown(l), style = MekaType.itemMeta, color = Meka.colors.textSecondary, modifier = Modifier.padding(bottom = MekaSpace.xs))
            }
        }
    }
    items(balance.rows, key = { "bal-" + it.area.name }) { r -> BalanceLine(r, Modifier.appear(rememberAppearance(index))) }
    item(key = "balance-foot") {
        Column(Modifier.padding(top = MekaSpace.xs).appear(rememberAppearance(index)), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
            balance.uncounted?.let { Text(shown(it), style = MekaType.caption, color = Meka.colors.textTertiary) }
            CountAs(balance, countSaid, onCountAs, onUndoCount)
            Text(shown(balance.sources), style = MekaType.caption, color = Meka.colors.textTertiary)
            Targets(balance, said, onTarget, onToggle, onCountAs)
        }
    }
}

@Composable
private fun BalanceLine(r: BalanceRow, modifier: Modifier) {
    val reduced = Meka.reducedMotion
    val fill = remember(r.area) { Animatable(if (reduced) r.pct / 100f else 0f) }
    LaunchedEffect(r.pct) { fill.animateTo(r.pct / 100f, MekaMotion.replan(reduced)) }
    val statusColor by animateColorAsState(
        // Walk-through 2026-12-06 A14 (g3a 4): gold is only a met target; work over its target says so in strong ink.
        when { r.lit -> Meka.colors.accent; r.over -> Meka.colors.textPrimary; else -> Meka.colors.textSecondary },
        MekaMotion.appear(reduced), label = "balance-status",
    )
    // Walk-through 2026-11-22 A18 (g4b 10): work's bar stays neutral within his hours (the core's barLit), as a full
    // gold bar read as met beside "0 of 3 targets met".
    val barColor by animateColorAsState(
        when { r.barLit -> Meka.colors.accent; r.over -> Meka.colors.textPrimary; else -> Meka.colors.textSecondary },
        MekaMotion.themeBlend(reduced), label = "balance-bar",
    )
    Column(modifier.fillMaxWidth().padding(vertical = MekaSpace.xs).semantics(mergeDescendants = true) { contentDescription = r.spoken }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(r.label, style = MekaType.itemTitle, color = Meka.colors.textPrimary, modifier = Modifier.weight(1f))
            r.status?.let { s ->
                Crossfade(s, animationSpec = MekaMotion.appear(reduced), label = "balance-status-text") {
                    Text(it, style = MekaType.itemMeta, color = statusColor)
                }
            }
        }
        // Walk-through 2026-12-06 A14 (g3a 6): Family's and Health's empty tracks were near-white on Light's page.
        Box(Modifier.padding(vertical = MekaSpace.xs).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(MekaRadius.pill)).background(os.meka.android.designsystem.LightInk.barTrack(Meka.colors, Meka.theme.isDark)).testTag("balance-track")) {
            Box(Modifier.fillMaxWidth(fill.value.coerceIn(0f, 1f)).height(6.dp).clip(RoundedCornerShape(MekaRadius.pill)).background(barColor))
        }
        Text(shown(r.line), style = MekaType.itemMeta, color = Meka.colors.textSecondary)
        r.items.forEach { Text(shown(it), style = MekaType.caption, color = Meka.colors.textTertiary) }
        if (r.moreItems > 0) Text("and ${r.moreItems} more", style = MekaType.caption, color = Meka.colors.textTertiary)
        r.trendLine?.let { line ->
            TrendBars(r)
            Crossfade(line, animationSpec = MekaMotion.appear(reduced), label = "balance-trend") {
                Text(shown(it), style = MekaType.caption, color = Meka.colors.textSecondary)
            }
        }
    }
}

internal val TREND_BAR_WIDTH = 18.dp
internal val TREND_BAR_CORNER = 2.dp
internal val TREND_BAR_MIN = 2.dp

/**
 * Slice 2: the last four weeks as four small bars (oldest first), the met ones in the accent (work's over weeks in strong
 * ink, walk-through 2026-12-06 A14: gold never means over), a hairline at
 * the target, each week's Monday under its bar. Bars rise one after another on appear and glide to a new week; reduced
 * motion sets them.
 */
@Composable
private fun TrendBars(r: BalanceRow) {
    val reduced = Meka.reducedMotion
    val barHeight = 24.dp
    Row(Modifier.fillMaxWidth().padding(top = MekaSpace.xs), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        r.trend.forEachIndexed { i, w ->
            val rise = remember(r.area, i) { Animatable(if (reduced) w.pct / 100f else 0f) }
            LaunchedEffect(w.weekStart, w.pct) {
                if (!reduced && rise.value == 0f) kotlinx.coroutines.delay(40L * i)
                rise.animateTo(w.pct / 100f, MekaMotion.replan(reduced))
            }
            val color by animateColorAsState(
                when { r.weekLit(w) -> Meka.colors.accent; r.weekOver(w) -> Meka.colors.textPrimary; else -> Meka.colors.textTertiary },
                MekaMotion.themeBlend(reduced), label = "trend-bar",
            )
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(barHeight), contentAlignment = Alignment.BottomCenter) {
                    Box(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                            .padding(bottom = barHeight * (r.trendTargetPct.coerceAtMost(95) / 100f)).height(1.dp)
                            .background(Meka.colors.textTertiary.copy(alpha = 0.5f)),
                    )
                    // Quality gate slice 64: a slim 18 dp bar with 2 dp corners (as the Mac's); the 10 dp corners on a
                    // half-lane-wide bar drew the short ones as domes. A week with any time keeps a 2 dp sliver.
                    val shown = barHeight * rise.value.coerceIn(0f, 1f)
                    Box(
                        Modifier.testTag("trend-bar").width(TREND_BAR_WIDTH)
                            .height(if (w.pct > 0 && shown > 0.dp) maxOf(shown, TREND_BAR_MIN) else shown)
                            .clip(RoundedCornerShape(topStart = TREND_BAR_CORNER, topEnd = TREND_BAR_CORNER)).background(color),
                    )
                }
                Text(if (w.current) "So far" else w.label, style = MekaType.caption, color = Meka.colors.textTertiary)
            }
        }
    }
}

/**
 * Slice 5: "Count as …" for each event with no clear area. Walk-through week 5, A17: no open chip rows on a page, so
 * each event is one card row ("Swim club" · "Tue, Thu · 2 h" ›) under a caption, opening Notifications' choice sheet of
 * Family, Health, Self, Work and Don't count, each saying what it does to the week. A choice counts it and closes the
 * sheet; the row folds away and the line after it cross-fades in with Undo.
 */
@Composable
private fun CountAs(balance: BalanceView, said: String?, onCountAs: (String, String) -> Unit, onUndo: () -> Unit) {
    val reduced = Meka.reducedMotion
    var open by remember { mutableStateOf<String?>(null) }
    Column(Modifier.animateContentSize(MekaMotion.expand(reduced)), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        if (balance.unclear.isNotEmpty()) {
            Text(BalanceCountChoiceRules.CAPTION, style = MekaType.caption, color = Meka.colors.textTertiary)
        }
        balance.unclear.forEachIndexed { i, u ->
            androidx.compose.runtime.key(u.key) {
                NotifyChoiceRowView(
                    BalanceCountChoiceRules.row(u),
                    Modifier.appear(rememberAppearance(i)).testTag(BALANCE_COUNT_ROW_TAG),
                ) { open = u.key }
            }
        }
        Crossfade(said, animationSpec = MekaMotion.appear(reduced), label = "balance-count-said") { l ->
            l?.let {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(shown(it), style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.weight(1f))
                    Text(
                        // Walk-through 2026-12-06 A15: Undo in the strong ink; Review's one gold is Save or Done reviewing.
                        ReviewPageGold.UNDO, style = MekaType.itemMeta, color = if (ReviewPageGold.UNDO_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary,
                        modifier = Modifier.semantics { litGold = ReviewPageGold.UNDO_IS_GOLD }
                            .clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button, onClickLabel = "Undo") { onUndo() }
                            .minTouch().padding(horizontal = MekaSpace.xs, vertical = MekaSpace.xs),
                    )
                }
            }
        }
    }
    val sheetFor = balance.unclear.firstOrNull { it.key == open }
    if (sheetFor != null) {
        NotifyChoiceSheetView(
            BalanceCountChoiceRules.sheet(sheetFor, balance.rows),
            onChoose = { name -> BalanceCountChoiceRules.named(name)?.let { onCountAs(sheetFor.title, it) } },
            onClose = { open = null },
        )
    } else if (open != null) {
        // Counted (the row folded away) or gone with the week: nothing left to choose for.
        LaunchedEffect(open) { open = null }
    }
}

/** "Targets ›": a card row per area opening its sheet (A17), unfolding in place; the line the last tap said under them. */
@Composable
private fun Targets(
    balance: BalanceView,
    said: String?,
    onTarget: (BalanceArea, Int) -> Unit,
    onToggle: () -> Unit,
    onCountAs: (String, String) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    var sheetArea by remember { mutableStateOf<BalanceArea?>(null) }
    val reduced = Meka.reducedMotion
    val turn by animateFloatAsState(if (open) 90f else 0f, if (reduced) MekaMotion.appear<Float>(true) else MekaMotion.expand<Float>(false), label = "balance-chevron")
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m))
                .clickable(role = Role.Button, onClickLabel = if (open) "Hide the targets" else "Show the targets") { onToggle(); open = !open }
                .minTouch().padding(vertical = MekaSpace.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Walk-through 2026-12-01 A16: in the page's ink; Review's one gold button is Save or Done reviewing.
            Text("Targets", style = MekaType.itemMeta, color = Meka.colors.textPrimary, modifier = Modifier.weight(1f))
            Text("›", style = MekaType.itemMeta, color = Meka.colors.textPrimary, modifier = Modifier.rotate(turn))
        }
        AnimatedVisibility(open, enter = unfold(), exit = fold()) {
            Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.m)) {
                // Walk-through week 5, A17: no open chip rows on a page; each area is one card row opening its sheet.
                Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                    balance.rows.forEachIndexed { i, r ->
                        androidx.compose.runtime.key(r.area) {
                            NotifyChoiceRowView(
                                BalanceTargetChoiceRules.row(r),
                                Modifier.appear(rememberAppearance(i)).testTag(BALANCE_TARGET_ROW_TAG),
                            ) { sheetArea = r.area }
                        }
                    }
                }
                // Slice 5: his "Count as …" choices, each with Forget.
                if (balance.choices.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                        Text("Counted as you chose", style = MekaType.caption, color = Meka.colors.textTertiary)
                        balance.choices.forEach { c ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${c.title} · ${c.label}", style = MekaType.itemMeta, color = Meka.colors.textSecondary, modifier = Modifier.weight(1f))
                                Text(
                                    "Forget", style = MekaType.caption, color = Meka.colors.textPrimary,
                                    modifier = Modifier.clip(RoundedCornerShape(MekaRadius.m))
                                        .clickable(role = Role.Button, onClickLabel = "Forget how ${c.title} counts") { onCountAs(c.title, "CLEAR") }
                                        .minTouch().padding(horizontal = MekaSpace.xs, vertical = MekaSpace.xs),
                                )
                            }
                        }
                    }
                }
                Crossfade(said, animationSpec = MekaMotion.appear(reduced), label = "balance-said") { l ->
                    l?.let { Text(shown(it), style = MekaType.caption, color = Meka.colors.textSecondary) }
                }
            }
        }
    }
    val sheetFor = balance.rows.firstOrNull { it.area == sheetArea }
    if (sheetFor != null) {
        NotifyChoiceSheetView(
            BalanceTargetChoiceRules.sheet(sheetFor),
            onChoose = { name -> BalanceTargetChoiceRules.named(sheetFor, name)?.let { onTarget(sheetFor.area, it) } },
            onClose = { sheetArea = null },
        )
    }
}

