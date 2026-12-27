package os.meka.android.ask

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.border
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import os.meka.android.designsystem.lightCardEdge
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.minTouch
import os.meka.android.notify.NotifyChoiceRowView
import os.meka.android.notify.NotifyChoiceSheetView
import os.meka.core.domain.EvenRows
import os.meka.core.domain.MoneyPlanChartGold
import os.meka.core.domain.MoneyPlanCardGold
import os.meka.core.domain.MoneySave
import os.meka.core.domain.MoneySaveBase
import os.meka.core.domain.MoneySaveBar

/**
 * Money redesign, Plan (mockup `docs/design/money/`, Plan): **What if I save…** as one card. The slider (£25 steps, a tick
 * haptic per step), the For and Interest rows (each opens a choice sheet), month-by-month bars, the total and the month it's reached, the split line,
 * Obi's line on whether it fits (amber when it doesn't) and Make it a goal. Every word and number is the core's
 * [MoneySave.view], worked out on each change on this device, so dragging never rebuilds the money view; nothing is
 * stored while Money is closed.
 *
 * Motion: the bars grow to their heights on the appear spring when anything changes (snap with reduced motion); the
 * amount, total and Obi's line cross-fade; the choice sheets rise over a scrim (a cross-fade with reduced motion).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MoneySaveCard(
    base: MoneySaveBase, modifier: Modifier = Modifier, gold: Boolean = true,
    /** Week 10 A1: Clear my cards' slider on the same page, so what's spare is after it too (0 when it isn't shown). */
    cardsPence: Long = 0L,
    /** Week 10 A1: this card's what-if as it stands (the amount and its Make it a goal title), for Clear my cards beside it. */
    onWhatIf: (Long, String) -> Unit = { _, _ -> },
    onTick: () -> Unit, onGoal: (Long, Int, Int) -> Unit,
) {
    val reduced = Meka.reducedMotion
    var amount by rememberSaveable { mutableLongStateOf(base.startPence) }
    var months by rememberSaveable { mutableIntStateOf(MoneySave.DEFAULT_MONTHS) }
    var rate by rememberSaveable { mutableIntStateOf(0) }
    var sheet by rememberSaveable { mutableIntStateOf(0) }
    val v = remember(amount, months, rate, base, cardsPence) { MoneySave.view(amount, months, rate, base, cardsPence) }
    LaunchedEffect(v.amountPence, v.goalTitle) { onWhatIf(v.amountPence, v.goalTitle) }
    when (sheet) {
        SHEET_FOR -> NotifyChoiceSheetView(v.forSheet, onChoose = { months = MoneySave.monthsOf(it); onTick() }, onClose = { sheet = 0 })
        SHEET_RATE -> NotifyChoiceSheetView(v.rateSheet, onChoose = { rate = MoneySave.rateOf(it); onTick() }, onClose = { sheet = 0 })
    }
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.l)).lightCardEdge(RoundedCornerShape(MekaRadius.l)).background(Meka.colors.surface)
            .testTag("money-save-card").padding(MekaSpace.m),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Text(v.each, style = MekaType.body, color = Meka.colors.textPrimary, modifier = Modifier.weight(1f))
            Crossfade(v.amount, animationSpec = MekaMotion.appear(reduced), label = "money-save-amount") { a ->
                Text(a, style = MekaType.nowTitle, color = Meka.colors.textPrimary)
            }
        }
        MoneySlider(
            value = (v.amountPence / 100).toFloat(),
            onValueChange = { f ->
                val p = MoneySave.snap((f * 100).toLong())
                if (p != amount) { onTick(); amount = p }
            },
            range = (MoneySave.MIN_PENCE / 100f)..(MoneySave.MAX_PENCE / 100f),
            tag = "money-save-slider", spoken = "Amount to save each month, ${v.amount}",
        )
        // Walk-through 2026-12-01 A19: how long and the rate are two rows inside the card ("For · 6 months ›",
        // "Interest · No interest ›"), each opening a sheet whose choices say what they'd come to; no chip rows.
        NotifyChoiceRowView(v.forRow, Modifier.testTag("money-save-for"), raised = true) { sheet = SHEET_FOR }
        NotifyChoiceRowView(v.rateRow, Modifier.testTag("money-save-rate"), raised = true) { sheet = SHEET_RATE }
        Row(
            Modifier.fillMaxWidth().height(96.dp).padding(top = MekaSpace.xs)
                .semantics(mergeDescendants = true) { contentDescription = v.bars.joinToString(", ") { it.label } },
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
        ) {
            v.bars.forEachIndexed { i, b -> SaveBar(b, i, reduced, Modifier.weight(1f)) }
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            Crossfade(v.total, animationSpec = MekaMotion.appear(reduced), label = "money-save-total") { t ->
                // A15: the total in the strong ink, not gold beside Plan's one gold button.
                Text(t, style = MekaType.greeting, color = planChartInk(MoneyPlanCardGold.SAVE_TOTAL_IS_GOLD),
                    modifier = Modifier.semantics { litGold = MoneyPlanCardGold.SAVE_TOTAL_IS_GOLD }.testTag("money-save-total"))
            }
            Text(moneyShown(v.end), style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.padding(bottom = MekaSpace.xxs))
        }
        if (v.split.isNotEmpty()) Text(moneyShown(v.split), style = MekaType.caption, color = Meka.colors.textTertiary)
        val obiColor by animateColorAsState(if (v.obiLit) Meka.colors.money3 else Meka.colors.textSecondary, MekaMotion.appear(reduced), label = "money-save-obi")
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised).padding(MekaSpace.xs),
            horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs),
        ) {
            Box(
                Modifier.padding(top = MekaSpace.xxs).size(18.dp).clip(CircleShape)
                    .background(Brush.radialGradient(listOf(Meka.colors.accent, Meka.colors.accent.copy(alpha = 0.35f)))),
            )
            Crossfade(v.obi, animationSpec = MekaMotion.appear(reduced), label = "money-save-obi-line", modifier = Modifier.weight(1f)) { o ->
                Text(moneyShown(o), style = MekaType.caption, color = obiColor, modifier = Modifier.testTag("money-save-obi"))
            }
        }
        Text(
            // Walk-through 2026-12-01 A16: Plan's one gold button; outlined in gold when another leads (MoneyPlanLayout.lead).
            // 2026-12-06 A15: when another leads, outlined in the hairline with strong words, not gold.
            MoneySave.MAKE_GOAL, style = MekaType.captionStrong, color = if (gold) Meka.colors.onAccent else planChartInk(MoneyPlanCardGold.OUTLINE_IS_GOLD),
            modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill)).background(if (gold) Meka.colors.accent else Meka.colors.surface)
                .then(if (gold) Modifier else Modifier.border(1.dp, if (MoneyPlanCardGold.OUTLINE_IS_GOLD) Meka.colors.accent else Meka.colors.hairline, RoundedCornerShape(MekaRadius.pill))
                    .semantics { litGold = MoneyPlanCardGold.OUTLINE_IS_GOLD })
                .clickable(role = Role.Button) { onGoal(v.amountPence, months, rate) }
                .semantics { contentDescription = "${MoneySave.MAKE_GOAL}: ${v.goalTitle}"; moneyPlanGold = gold }
                .testTag("money-save-goal")
                .minTouch().padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
        )
        // Layout rule (c): how this is worked out is said once, behind Plan's foot ⓘ (MoneyTabs.info).
    }
}

private const val SHEET_FOR = 1
private const val SHEET_RATE = 2

/**
 * Chips in rows like a FlowRow, but never one left alone on the last row ([EvenRows]: three and one become two and two).
 * The chips keep their own sizes; rows are [gap] apart side to side and stack [rowGap] apart (none by default: each chip
 * is a 48 dp target).
 */
@Composable
internal fun EvenChipRows(gap: Dp, modifier: Modifier = Modifier, rowGap: Dp = 0.dp, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val placeables = measurables.map { it.measure(loose) }
        val g = gap.roundToPx()
        val max = if (constraints.hasBoundedWidth) constraints.maxWidth else Int.MAX_VALUE
        val rows = mutableListOf<List<Placeable>>()
        var at = 0
        for (n in EvenRows.sizes(placeables.map { it.width }, g, max)) { rows += placeables.subList(at, at + n); at += n }
        val width = rows.maxOfOrNull { r -> r.sumOf { it.width } + g * (r.size - 1) }?.coerceAtMost(max) ?: 0
        val rg = rowGap.roundToPx()
        val height = rows.sumOf { r -> r.maxOf { it.height } } + rg * (rows.size - 1).coerceAtLeast(0)
        layout(width.coerceAtLeast(constraints.minWidth), height.coerceAtLeast(constraints.minHeight)) {
            var y = 0
            rows.forEach { r ->
                var x = 0
                r.forEach { p -> p.placeRelative(x, y); x += p.width + g }
                y += r.maxOf { it.height } + rg
            }
        }
    }
}

/**
 * One month's bar, growing to its share of the last month's total; the last one solid, the rest faint, in the strong ink
 * (walk-through 2026-12-06 A15: they were gold beside Plan's one gold button).
 */
@Composable
private fun SaveBar(b: MoneySaveBar, i: Int, reduced: Boolean, modifier: Modifier) {
    val h by animateFloatAsState(b.share.toFloat().coerceIn(0.04f, 1f), MekaMotion.appear(reduced), label = "money-save-bar-$i")
    Box(
        modifier.fillMaxHeight(h).clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
            .background(planChartInk(MoneyPlanCardGold.SAVE_TOTAL_IS_GOLD).let { if (b.last) it else it.copy(alpha = 0.28f) })
            .semantics { litGold = MoneyPlanCardGold.SAVE_TOTAL_IS_GOLD },
    )
}

/**
 * The mockup's slider (README item 6): a thin 4 dp track, the strong ink up to the value (brass until A15), and a round 20 dp knob, inside the
 * slider's own 48 dp drag area. The knob follows the finger with no animation of its own (direct manipulation).
 *
 * Walk-through A32 (2026-11-14): the track runs edge to edge of the card's content, like the text and bars above it.
 * Material's slider insets its track by half the knob each side (it stopped ~10 dp short), so the slider is laid out
 * that much wider and the knob's half overhangs into the card's padding at either end.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MoneySlider(value: Float, onValueChange: (Float) -> Unit, range: ClosedFloatingPointRange<Float>, tag: String, spoken: String) {
    // Walk-through 2026-12-06 A15: the knob and filled track in the strong ink, not gold beside Plan's one gold button.
    val accent = if (MoneyPlanChartGold.SLIDER_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary
    val rail = Meka.colors.surfaceRaised
    Slider(
        value = value, onValueChange = onValueChange, valueRange = range,
        modifier = Modifier.fillMaxWidth().overhang(SLIDER_KNOB / 2).testTag(tag).semantics { contentDescription = spoken; litGold = MoneyPlanChartGold.SLIDER_IS_GOLD },
        thumb = { Box(Modifier.size(SLIDER_KNOB).clip(CircleShape).background(accent)) },
        track = { st ->
            val span = (st.valueRange.endInclusive - st.valueRange.start).takeIf { it > 0f } ?: 1f
            val frac = ((st.value - st.valueRange.start) / span).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(rail).testTag("$tag-track")) {
                Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(accent))
            }
        },
    )
}

private val SLIDER_KNOB = 20.dp

/** Lays the content out [each] wider on both sides than the room it is given, centred, so it overhangs both edges. */
private fun Modifier.overhang(each: Dp): Modifier = layout { m, c ->
    val extra = each.roundToPx() * 2
    val p = m.measure(if (c.hasBoundedWidth) c.copy(minWidth = c.minWidth + extra, maxWidth = c.maxWidth + extra) else c)
    val w = if (c.hasBoundedWidth) p.width - extra else p.width
    layout(w, p.height) { p.place(if (c.hasBoundedWidth) -extra / 2 else 0, 0) }
}
