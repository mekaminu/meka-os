package os.meka.android.today

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.minTouchInPlace
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.core.domain.NeedsYouDecideCard
import os.meka.core.domain.NeedsYouDecideIcon
import os.meka.android.designsystem.lightCardEdge
import os.meka.android.ask.litGold

internal const val NEEDS_YOU_DECIDE_TAG = "needs-you-decide"

/**
 * Whether this To decide answer is the one gold button (walk-through 2026-12-01 A16, `NeedsYouGroupRules.decisionGold`):
 * Needs you's route provides false for every decision after the first, so its yes (a card's Add or Approve, a request's
 * Add, the stack's Done →) is outlined in gold instead of filled. Anywhere else it stays gold.
 */
internal val LocalDecideGold = androidx.compose.runtime.compositionLocalOf { true }

/** A yes pill's tag while it is the gold one, and while it is outlined (the screen tests count them). */
internal const val DECIDE_GOLD_TAG = "decide-gold"
internal const val DECIDE_OUTLINED_TAG = "decide-outlined"

/** Walk-through 2026-12-06 A15: the ink of an answer that isn't To decide's lead (outline and words): the strong ink. */
@Composable
internal fun decideOutlineInk(): Color =
    if (os.meka.core.domain.NeedsYouDecideGold.OUTLINE_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary

/**
 * A TO DECIDE card in the approved look (`docs/design/needs-you/needs-you.dc.html`): a 34 dp icon tile, what it is
 * over who it's from (one line), then Add · Change · No. The taps are the request card's own (light haptic on Add and
 * Change, a tick on No); the card folds away with the list's item motion and the undo bar rises. Nothing is sent.
 */
@Composable
internal fun NeedsYouDecideCardView(card: NeedsYouDecideCard, onChoice: (RequestChoice) -> Unit, modifier: Modifier = Modifier) {
    NeedsYouDecideShell(card, onYes = { onChoice(RequestChoice.ADD) }, onChange = { onChoice(RequestChoice.CHANGE) },
        onNo = { onChoice(RequestChoice.DECLINE) }, modifier = modifier)
}

/**
 * The compact card itself, for any TO DECIDE card (slice 4: school days off, date night and appointments as well as
 * requests): the icon tile, what over the one line under it, an optional [middle] (an appointment's When? field), then
 * the yes · change · no pills and, when the card has any, its quieter [NeedsYouDecideCard.more] row. Yes and change
 * press in with a light haptic, no and the quieter taps with a tick.
 */
/** The decide card's one line, laid at its dot. */
internal const val NEEDS_YOU_DECIDE_WHAT_TAG = "needs-you-decide-what"
internal const val NEEDS_YOU_DECIDE_FROM_TAG = "needs-you-decide-from"

@Composable
internal fun NeedsYouDecideShell(
    card: NeedsYouDecideCard,
    onYes: () -> Unit,
    onNo: () -> Unit,
    modifier: Modifier = Modifier,
    onChange: () -> Unit = {},
    onMore: (Int) -> Unit = {},
    middle: @Composable () -> Unit = {},
) {
    val haptics = rememberMekaHaptics()
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).lightCardEdge(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surface)
            .testTag(NEEDS_YOU_DECIDE_TAG).padding(horizontal = MekaSpace.m, vertical = MekaSpace.m),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        Row(Modifier.semantics(mergeDescendants = true) { contentDescription = card.spoken },
            verticalAlignment = if (card.details.isEmpty()) Alignment.CenterVertically else Alignment.Top) {
            DecideIcon(card.icon)
            Column(Modifier.weight(1f).padding(start = MekaSpace.xs)) {
                // Walk-through 2026-11-22, A22 (g2-needs-00 9): where it wraps it breaks at its dot ("Task: Check the
                // algorithm / Today"), never "Task: Check / the algorithm · Today" with room left on the line.
                os.meka.android.designsystem.DotListText(card.what, style = MekaType.taskTitle, color = Meka.colors.textPrimary,
                    glue = os.meka.core.domain.LoneWordGlue::kept, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag(NEEDS_YOU_DECIDE_WHAT_TAG))
                // The line under it carries the reason to act (an expiry, when he last went, who asked): it wraps
                // to three lines rather than being cut on the folded phone (walk-through 2026-11-15, A14).
                // Found and fixing week 9, A13 (g01 14): "… · Asked 09:12 / · expires tomorrow 09:12" started a line with
                // its dot; it now wraps at a dot and drops it.
                os.meka.android.designsystem.DotListText(card.from, style = MekaType.caption,
                    color = if (card.urgent) Meka.colors.critical else Meka.colors.textSecondary,
                    maxLines = 3, overflow = TextOverflow.Ellipsis, spoken = false, textModifier = Modifier.testTag(NEEDS_YOU_DECIDE_FROM_TAG))
                // An approval's detail lines (what would happen) stay whole, never cut.
                card.details.forEach { Text(needsShown(it), style = MekaType.caption, color = Meka.colors.textSecondary) }
            }
        }
        middle()
        Row(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs), verticalAlignment = Alignment.CenterVertically) {
            DecidePill(card.yesLabel, if (LocalDecideGold.current) DecideTone.FILLED else DecideTone.OUTLINED,
                "${card.yesLabel}: ${card.what}") { haptics.light(); onYes() }
            card.changeLabel?.let { label ->
                DecidePill(label, DecideTone.PLAIN, "$label ${card.what}") { haptics.light(); onChange() }
            }
            DecidePill(card.noLabel, DecideTone.QUIET, "${card.noLabel}: ${card.what}") { haptics.tick(); onNo() }
        }
        if (card.more.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs), verticalAlignment = Alignment.CenterVertically) {
                card.more.forEachIndexed { i, label ->
                    DecidePill(label, DecideTone.QUIET, "$label: ${card.what}") { haptics.tick(); onMore(i) }
                }
            }
        }
        card.note?.let { Text(needsShown(it), style = MekaType.caption, color = Meka.colors.textTertiary) }
    }
}

private enum class DecideTone { FILLED, OUTLINED, PLAIN, QUIET }

@Composable
private fun DecidePill(label: String, tone: DecideTone, spoken: String, onClick: () -> Unit) {
    val bg = when (tone) { DecideTone.FILLED -> Meka.colors.accent; DecideTone.PLAIN -> Meka.colors.surfaceRaised; DecideTone.OUTLINED, DecideTone.QUIET -> Color.Transparent }
    // Walk-through 2026-12-06 A15: an answer after the first is outlined in the strong ink, not gold.
    val outline = decideOutlineInk()
    val fg = when (tone) { DecideTone.FILLED -> Meka.colors.onAccent; DecideTone.OUTLINED -> outline; DecideTone.PLAIN -> Meka.colors.textPrimary; DecideTone.QUIET -> Meka.colors.textSecondary }
    val shape = RoundedCornerShape(MekaRadius.pill)
    // Walk-through 2026-12-01 A21: the 36 dp pill is drawn inside a whole 48 dp tap that bleeds into the gaps round it,
    // so the card keeps its height.
    Box(
        Modifier.minTouchInPlace().clip(shape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = spoken }
            .then(when (tone) {
                DecideTone.FILLED -> Modifier.semantics { litGold = true }
                DecideTone.OUTLINED -> Modifier.semantics { litGold = os.meka.core.domain.NeedsYouDecideGold.OUTLINE_IS_GOLD }
                else -> Modifier
            })
            .wrapContentHeight(Alignment.CenterVertically)
            .heightIn(min = 36.dp).clip(shape).background(bg)
            .then(if (tone == DecideTone.OUTLINED) Modifier.border(1.dp, outline, shape) else Modifier)
            .then(when (tone) { DecideTone.FILLED -> Modifier.testTag(DECIDE_GOLD_TAG); DecideTone.OUTLINED -> Modifier.testTag(DECIDE_OUTLINED_TAG); else -> Modifier })
            .padding(horizontal = if (tone == DecideTone.QUIET) MekaSpace.xs else MekaSpace.m),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = if (tone == DecideTone.FILLED || tone == DecideTone.OUTLINED) MekaType.captionStrong else MekaType.caption, color = fg, maxLines = 1) }
}

@Composable
private fun DecideIcon(icon: NeedsYouDecideIcon) {
    val ink = when (icon) {
        NeedsYouDecideIcon.HOME -> Meka.colors.success
        NeedsYouDecideIcon.TASK, NeedsYouDecideIcon.IDEA -> Meka.colors.accent
        NeedsYouDecideIcon.EVENT, NeedsYouDecideIcon.TRIP -> Meka.colors.calendar1
        NeedsYouDecideIcon.REMINDER, NeedsYouDecideIcon.RENEWAL -> Meka.colors.approval
        NeedsYouDecideIcon.REPLY -> Meka.colors.textSecondary
        NeedsYouDecideIcon.SCHOOL -> Meka.colors.success
        NeedsYouDecideIcon.NIGHT -> Meka.colors.accent
        NeedsYouDecideIcon.APPOINTMENT -> Meka.colors.calendar1
        NeedsYouDecideIcon.TRADE, NeedsYouDecideIcon.PAYMENT -> Meka.colors.approval
        NeedsYouDecideIcon.SHARE -> Meka.colors.calendar1
    }
    val path = remember(icon) { PathParser().parsePathString(icon.path).toPath() }
    Box(
        Modifier.size(34.dp).clip(RoundedCornerShape(MekaRadius.s)).background(Meka.colors.surfaceRaised).clearAndSetSemantics { },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(16.dp)) {
            scale(size.width / 24f, size.height / 24f, pivot = Offset.Zero) {
                drawPath(path, ink, style = Stroke(1.8f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

internal const val DONE_FOR_YOU_TAG = "done-for-you"
internal const val DONE_FOR_YOU_DRAFT_TAG = "done-for-you-draft"
internal const val DONE_FOR_YOU_SUGGESTION_TAG = "done-for-you-suggestion"

/**
 * "Handle her requests for me" (2026-11-11): one Done for you row at the top of Needs you — the gold DONE FOR YOU label,
 * what was done, who asked and when, then Undo · Change · Clear. Undo and Change press in with a light haptic, Clear a
 * tick. Nothing here sends anything. Slice 3: the drafted reply to her (and for a work-from-home day the note to his
 * manager) are pills that copy the words to the clipboard, with "Copied · paste it and send it yourself" under them;
 * he sends them himself.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DoneForYouRow(
    row: os.meka.core.domain.DoneForYou,
    onUndo: () -> Unit,
    onChange: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    onUntick: (String) -> Unit = {},
) {
    val haptics = rememberMekaHaptics()
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).lightCardEdge(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surface)
            .animateContentSize(MekaMotion.expand(Meka.reducedMotion))
            .testTag(DONE_FOR_YOU_TAG).padding(horizontal = MekaSpace.m, vertical = MekaSpace.m),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        Column(Modifier.semantics(mergeDescendants = true) { contentDescription = row.spoken }) {
            Text(os.meka.core.domain.HandleForMeRules.HEAD.uppercase(), style = MekaType.sectionLabel, color = Meka.colors.accent)
            Text(needsShown(row.line), style = MekaType.body, color = Meka.colors.textPrimary)
            Text(row.from, style = MekaType.caption, color = Meka.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs), verticalAlignment = Alignment.CenterVertically) {
            DecidePill(row.undoLabel, DecideTone.PLAIN, "${row.undoLabel}: ${row.line}") { haptics.light(); onUndo() }
            row.changeLabel?.let { label -> DecidePill(label, DecideTone.PLAIN, "$label: ${row.line}") { haptics.light(); onChange() } }
            DecidePill(os.meka.core.domain.HandleForMeRules.CLEAR, DecideTone.QUIET, "${os.meka.core.domain.HandleForMeRules.CLEAR}: ${row.line}") { haptics.tick(); onClear() }
        }
        // Obi's suggested steps for a new kind of request: each is on his list; a tap takes it off (instant: hidden this frame).
        if (row.suggestions.isNotEmpty()) {
            var gone by remember(row.id) { mutableStateOf(emptySet<String>()) }
            val shown = row.suggestions.filter { it.taskId !in gone }
            if (shown.isNotEmpty()) {
                Text(os.meka.core.domain.HandleForMeRules.SUGGESTED_HEAD, style = MekaType.caption, color = Meka.colors.textSecondary)
                FlowRow(
                    Modifier.testTag(DONE_FOR_YOU_SUGGESTION_TAG),
                    horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs),
                    verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
                ) {
                    shown.forEach { s ->
                        DecidePill("✓ ${s.title}", DecideTone.PLAIN, s.spoken) {
                            haptics.tick()
                            gone = gone + s.taskId
                            onUntick(s.taskId)
                        }
                    }
                }
            }
        }
        if (row.drafts.isNotEmpty()) {
            val context = LocalContext.current
            var copied by remember(row.id) { mutableStateOf(false) }
            FlowRow(
                Modifier.testTag(DONE_FOR_YOU_DRAFT_TAG),
                horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs),
                verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
            ) {
                row.drafts.forEach { d ->
                    DecidePill(d.label, DecideTone.PLAIN, d.spoken) {
                        haptics.tick()
                        os.meka.android.work.LiveReplies.copyText(context, d.text, label = "Navilife draft")
                        copied = true
                    }
                }
            }
            if (copied) Text(os.meka.core.domain.HandleForMeRules.COPIED, style = MekaType.caption, color = Meka.colors.textSecondary)
        }
    }
}
