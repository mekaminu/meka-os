@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package os.meka.android.today

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import os.meka.android.ask.litGold
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import os.meka.android.designsystem.FitChipRow
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.lightCardEdge
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.minTouchSquare
import os.meka.android.designsystem.minTouchInPlace
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.designsystem.wordsTap
import os.meka.android.designsystem.bleedSides
import os.meka.core.domain.NeedsYouChip
import os.meka.core.domain.NeedsYouFilter
import os.meka.core.domain.NeedsYouFyiRow
import os.meka.core.domain.NeedsYouLayoutRules
import os.meka.core.domain.NeedsYouMailRules
import os.meka.core.domain.NeedsYouMailSummary
import os.meka.core.domain.NeedsYouMailTile
import os.meka.core.domain.NeedsYouUnsubQuestion
import os.meka.core.domain.NeedsYouMessageRow
import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import os.meka.android.designsystem.MekaChoreography
import os.meka.android.designsystem.MotionMath
import os.meka.android.designsystem.SwipeBackdrop
import os.meka.android.designsystem.SwipeGlyph
import os.meka.core.domain.NeedsYouOpenRules

/*
 * The approved Needs you look (Meka 2026-11-09 22:33, docs/design/needs-you/needs-you.dc.html), slice 1 on the Fold:
 * the header with its counts and Clear FYI, the filter chips, MESSAGES as one list of rows that open in place to the
 * chat's own card, and FYI as thin rows with a tick. The cards inside keep every tap they had.
 */

/**
 * Walk-through 2026-11-08 A28 (Needs you's hint "for the next ·" and "£10.99 a month ·" ending lines): a wrapping
 * caption line in Needs you drawn with its dates, numbers, counts and durations whole, each " · " held to its words
 * and its last words held together ([os.meka.core.domain.LoneWordGlue.measured]). Names, subjects, messages and
 * tappable words keep their own words.
 */
internal fun needsShown(line: String): String = os.meka.core.domain.LoneWordGlue.measured(line)

internal const val NEEDS_YOU_CHIPS_TAG = "needs-you-chips"

/** One filter chip, for the screen tests: "needs-you-chip-MAIL". */
internal fun needsYouChipTag(filter: NeedsYouFilter) = "needs-you-chip-${filter.name}"
internal const val NEEDS_YOU_HEADER_ACTION_TAG = "needs-you-header-action"
internal const val NEEDS_YOU_ROW_TAG = "needs-you-row"
internal const val NEEDS_YOU_FYI_TAG = "needs-you-fyi"
internal const val NEEDS_YOU_MAIL_TAG = "needs-you-mail"
internal const val NEEDS_YOU_TILE_TAG = "needs-you-mail-tile"
internal const val NEEDS_YOU_SCAMS_TAG = "needs-you-mail-scams"

/**
 * "Needs you" over "2 to decide · 4 to reply · 4 FYI", with Clear FYI on the right while there is FYI; grouped and
 * folding (2026-11-10), the right-hand words are Open all / Close all ([actionLabel]).
 */
@Composable
internal fun NeedsYouHeader(
    subtitle: String, showClear: Boolean, onClear: () -> Unit, modifier: Modifier = Modifier,
    actionLabel: String = NeedsYouLayoutRules.CLEAR_FYI,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Needs you", style = MekaType.pageTitle, color = Meka.colors.textPrimary)
            // Walk-through 2026-12-20 A7 (g01 4): with every box counted the line runs to two on the folded Fold, so it
            // wraps at a dot and drops it ("… 7 FYI ·" ended a line), laid for its own width.
            os.meka.android.designsystem.DotListText(subtitle, MekaType.caption, Meka.colors.textSecondary, Modifier.padding(top = MekaSpace.xxs))
        }
        if (showClear) NeedsYouHeaderAction(actionLabel, onClear)
    }
}

/** The header's right-hand words (Clear FYI, Open all / Close all), on their own so the open Fold's right column can carry them. */
@Composable
internal fun NeedsYouHeaderAction(label: String, onClick: () -> Unit) {
    Text(
        label, style = MekaType.captionStrong, color = Meka.colors.textSecondary,
        modifier = Modifier.wordsTap(onClick = onClick).minTouch().testTag(NEEDS_YOU_HEADER_ACTION_TAG),
    )
}

/** All · Decide 2 · Reply 4 · FYI 4 · Mail: the chips, the chosen one filled with the strong ink; on a narrow screen the last ones wrap to a second line, never cut to "M". */
@Composable
internal fun NeedsYouChips(chips: List<NeedsYouChip>, chosen: NeedsYouFilter, onPick: (NeedsYouFilter) -> Unit, modifier: Modifier = Modifier) {
    val haptics = rememberMekaHaptics()
    FitChipRow(
        // Walk-through A27 (2026-11-14): the row reaches the screen's edge, its first chip on the page's left edge.
        // A11 (2026-11-15): it no longer slides; a chip that doesn't fit whole starts the next line ("Mail" was an "M").
        // A22 (2026-12-01): the chips give up side padding before they wrap, so "Mail 138" stays on the closed Fold's
        // line, and a row that still wraps never leaves one chip alone under the rest.
        modifier.fillMaxWidth().bleedSides(MekaSpace.gutter).testTag(NEEDS_YOU_CHIPS_TAG)
            .padding(horizontal = MekaSpace.gutter),
    ) {
        chips.forEach { c ->
            val on = c.filter == chosen
            // Walk-through 2026-12-06 A15: the chosen chip is filled with the strong ink, not gold; the page's one gold is a lead.
            val litFill = if (os.meka.core.domain.NeedsYouPageGold.CHIP_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary
            val litInk = if (os.meka.core.domain.NeedsYouPageGold.CHIP_IS_GOLD) Meka.colors.onAccent else Meka.colors.surface
            val bg by animateColorAsState(if (on) litFill else Meka.colors.surface, MekaMotion.themeBlend(Meka.reducedMotion), label = "ny-chip-bg")
            val fg by animateColorAsState(if (on) litInk else Meka.colors.textPrimary, MekaMotion.themeBlend(Meka.reducedMotion), label = "ny-chip-fg")
            // Walk-through 2026-12-01 A21: the 34 dp pill is drawn inside a whole 48 dp tap that bleeds into the gaps above
            // and below it, so the row keeps its height and nothing under it moves.
            Box(
                Modifier.minTouchInPlace().clip(RoundedCornerShape(MekaRadius.pill))
                    .clickable(role = Role.RadioButton) { if (!on) { haptics.light(); onPick(c.filter) } }
                    .semantics { selected = on; litGold = on && os.meka.core.domain.NeedsYouPageGold.CHIP_IS_GOLD }
                    .testTag(needsYouChipTag(c.filter))
                    .wrapContentHeight(Alignment.CenterVertically)
                    .heightIn(min = 34.dp).clip(RoundedCornerShape(MekaRadius.pill)).background(bg)
                        // Walk-through 2026-12-13, A11: an unchosen chip was white on Light's off-white page.
                        .then(if (on) Modifier else Modifier.lightCardEdge(RoundedCornerShape(MekaRadius.pill))),
                contentAlignment = Alignment.Center,
            ) { Text(c.label, style = if (on) MekaType.captionStrong else MekaType.caption, color = fg, maxLines = 1, softWrap = false) }
        }
    }
}

/** A section's quiet label: "MESSAGES · 4". */
@Composable
internal fun NeedsYouHead(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MekaType.sectionLabel, color = Meka.colors.textTertiary, modifier = modifier.padding(top = MekaSpace.xs, bottom = MekaSpace.xxs))
}

/**
 * One person or group: the avatar's letters, the name and time, the one-line gist and the badge; a tap opens the
 * chat's own card under it (expand spring + fade; fades only with reduced motion), a second tap closes it. A swipe right
 * on the row ([onSwipeDone]) washes in the gold Done layer, ticks when armed and lets go as Done (the row springs back as
 * it leaves); TalkBack offers Done as an action instead. Inside an open group's box ([inBox]) the row sits on the box's
 * surface, parted from the one above by the box's hairline, with no card edge of its own: Light drew each row as an
 * outlined card with the old hairlines still between them, Dark plain rows (walk-through 2026-12-06 A13, g1b 5).
 */
@Composable
internal fun NeedsYouMessageRowView(
    row: NeedsYouMessageRow, open: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier,
    onSwipeDone: (() -> Unit)? = null, inBox: Boolean = false, content: @Composable () -> Unit,
) {
    val haptics = rememberMekaHaptics()
    val reduced = Meka.reducedMotion
    val shape = RoundedCornerShape(MekaRadius.m)
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val threshold = with(density) { MekaChoreography.swipeArmDistanceDp.dp.toPx() }
    var dx by remember { mutableFloatStateOf(0f) }
    var armed by remember { mutableStateOf(false) }
    val done by rememberUpdatedState(onSwipeDone)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val max = constraints.maxWidth.toFloat().coerceAtLeast(threshold * 1.5f)
        val progress = MotionMath.swipeProgress(with(density) { dx.toDp().value })
        val dragState = rememberDraggableState { delta ->
            dx = (dx + delta).coerceIn(0f, max)
            val now = dx >= threshold
            if (now != armed) { if (now) haptics.tick(); armed = now }
        }
        SwipeBackdrop(
            side = if (dx > 0f) 1 else 0, progress = progress, armed = armed, glyph = SwipeGlyph.CHECK,
            label = NeedsYouOpenRules.DONE, fill = Meka.colors.accent, content = Meka.colors.onAccent,
        )
        Column(
            Modifier.fillMaxWidth().offset { IntOffset(dx.roundToInt(), 0) }
                .clip(shape).then(if (inBox) Modifier else Modifier.lightCardEdge(shape)).background(Meka.colors.surface),
        ) {
            Row(
                Modifier.fillMaxWidth()
                    .then(
                        if (onSwipeDone == null) Modifier else Modifier.draggable(
                            orientation = Orientation.Horizontal,
                            state = dragState,
                            onDragStopped = {
                                val go = armed
                                armed = false
                                if (go) { haptics.light(); done?.invoke() }
                                scope.launch { animate(dx, 0f, animationSpec = MekaMotion.complete(reduced)) { v, _ -> dx = v } }
                            },
                        ),
                    )
                    .clickable(onClickLabel = if (open) "Close" else "Open") { haptics.light(); onToggle() }
                    .semantics(mergeDescendants = true) {
                        contentDescription = row.spoken; stateDescription = if (open) "Open" else "Closed"
                        if (onSwipeDone != null) {
                            customActions = listOf(CustomAccessibilityAction(NeedsYouOpenRules.DONE) { done?.invoke(); true })
                        }
                    }
                    .testTag(NEEDS_YOU_ROW_TAG)
                    .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(Meka.colors.surfaceRaised), contentAlignment = Alignment.Center) {
                    // Week 10 A9 slice 2: initials in the secondary ink; the page's one gold is a lead.
                    Text(row.initials, style = MekaType.captionStrong, maxLines = 1,
                        color = if (os.meka.core.domain.NeedsYouPageGold.INITIALS_ARE_GOLD) Meka.colors.accent else Meka.colors.textSecondary,
                        modifier = Modifier.semantics { litGold = os.meka.core.domain.NeedsYouPageGold.INITIALS_ARE_GOLD })
                }
                Spacer(Modifier.width(MekaSpace.xs))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(row.name, style = MekaType.taskTitle, color = Meka.colors.textPrimary, maxLines = 1,
                            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        Text(row.time, style = MekaType.micro, color = Meka.colors.textTertiary, maxLines = 1,
                            modifier = Modifier.padding(start = MekaSpace.xs))
                    }
                    // Open, the messages under the row say it in full, so the preview steps aside (A7, 2026-11-15).
                    AnimatedVisibility(
                        NeedsYouLayoutRules.showsLine(open),
                        enter = if (reduced) fadeIn(MekaMotion.appear(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false)),
                        exit = if (reduced) fadeOut(MekaMotion.appear(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false)),
                    ) {
                        Text(row.line, style = MekaType.caption, color = Meka.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.width(MekaSpace.xs))
                Text(
                    row.badge, style = MekaType.micro, maxLines = 1,
                    color = if (row.hot) Meka.colors.approval else Meka.colors.textSecondary,
                    modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.surfaceRaised)
                        .padding(horizontal = MekaSpace.xs, vertical = MekaSpace.xxs),
                )
            }
            AnimatedVisibility(
                open,
                enter = if (reduced) fadeIn(MekaMotion.appear(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false)),
                exit = if (reduced) fadeOut(MekaMotion.appear(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false)),
            ) {
                Box(Modifier.fillMaxWidth().padding(start = MekaSpace.xs, end = MekaSpace.xs, bottom = MekaSpace.xs)) { content() }
            }
        }
    }
}

internal const val NEEDS_YOU_OPEN_TAG = "needs-you-open"

/** The open row's lines and taps sit under the name, past the 38 dp avatar and its gap, as the mockup sets them. */
private val AvatarSize = 38.dp
private val OpenIndent = AvatarSize + MekaSpace.xs

/**
 * A chat's row opened (the approved look): its messages as plain lines indented under the name, then Reply (strong ink) ·
 * Done · Later · Task. Reply shows the chat's own card under them ([reply]: its drafted reply, Send and the rest, all
 * still his tap) and turns to Hide reply; the card unfolds on the expand spring (a fade with reduced motion).
 */
@Composable
internal fun NeedsYouOpenView(
    lines: List<String>, spoken: String, onDone: () -> Unit, onLater: () -> Unit, onTask: () -> Unit,
    modifier: Modifier = Modifier, reply: @Composable () -> Unit,
) {
    val haptics = rememberMekaHaptics()
    val reduced = Meka.reducedMotion
    var replying by rememberSaveable { mutableStateOf(false) }
    Column(modifier.fillMaxWidth().testTag(NEEDS_YOU_OPEN_TAG), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        // Under the name, past the avatar (38 dp + the gap), as the mockup sets them.
        Column(
            Modifier.fillMaxWidth().padding(start = OpenIndent, end = MekaSpace.xs)
                .semantics(mergeDescendants = true) { contentDescription = spoken },
            verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
        ) {
            lines.forEach { Text(it, style = MekaType.caption, color = Meka.colors.textPrimary) }
        }
        // A11 (2026-11-15): Reply · Done · Later · Task wrap inside the card instead of sliding Task flat against its edge.
        FlowRow(
            Modifier.fillMaxWidth().padding(start = OpenIndent),
            horizontalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
            verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
        ) {
            // Week 10 A9 slice 3: Reply in the strong ink, never gold beside the page's lead (NeedsYouPageGold).
            NeedsYouPill(
                if (replying) NeedsYouOpenRules.SHOW_LESS else NeedsYouOpenRules.REPLY,
                gold = os.meka.core.domain.NeedsYouPageGold.CHAT_REPLY_IS_GOLD, strong = true,
            ) { haptics.light(); replying = !replying }
            NeedsYouPill(NeedsYouOpenRules.DONE) { haptics.light(); onDone() }
            NeedsYouPill(NeedsYouOpenRules.LATER) { haptics.light(); onLater() }
            NeedsYouPill(NeedsYouOpenRules.TASK) { haptics.light(); onTask() }
        }
        AnimatedVisibility(
            replying,
            enter = if (reduced) fadeIn(MekaMotion.appear(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false)),
            exit = if (reduced) fadeOut(MekaMotion.appear(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false)),
        ) { reply() }
    }
}

@Composable
private fun NeedsYouPill(label: String, gold: Boolean = false, strong: Boolean = false, onClick: () -> Unit) {
    // Walk-through 2026-12-01 A21: the 34 dp pill inside a whole 48 dp tap that bleeds into the gaps round it, so the
    // open row keeps its height.
    Box(
        Modifier.minTouchInPlace().clip(RoundedCornerShape(MekaRadius.pill))
            .clickable(role = Role.Button, onClick = onClick)
            .wrapContentHeight(Alignment.CenterVertically)
            .heightIn(min = 34.dp).clip(RoundedCornerShape(MekaRadius.pill))
            .background(if (gold) Meka.colors.accent else Meka.colors.surfaceRaised)
            .padding(horizontal = MekaSpace.m)
            .semantics { litGold = gold },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = if (gold || strong) MekaType.captionStrong else MekaType.caption,
            color = if (gold) Meka.colors.onAccent else Meka.colors.textPrimary, maxLines = 1)
    }
}

/** An FYI row drawn as its own card, for the screen tests (walk-through 2026-11-22 A17, g2a 16). */
internal const val NEEDS_YOU_FYI_CARD_TAG = "needs-you-fyi-card"

/**
 * A chat needing nothing: who, what, and a ✓ that clears it (Done, with Undo on the bar). Inside a group's box the row
 * sits on the box's surface; on a page of cards ([card], the command centre) it is its own card like the message rows
 * above it, the words 16 dp in (walk-through 2026-11-22 A17: "Casey · Thanked you…" floated loose under the cards).
 */
@Composable
internal fun NeedsYouFyiRowView(row: NeedsYouFyiRow, onSeen: () -> Unit, modifier: Modifier = Modifier, card: Boolean = false) {
    val haptics = rememberMekaHaptics()
    val shape = RoundedCornerShape(MekaRadius.m)
    // The card is its own layout around the row, so its tag's bounds are the card's edge, not the row's padded inside.
    val outer = if (card) {
        modifier.fillMaxWidth().clip(shape).background(Meka.colors.surface).lightCardEdge(shape).testTag(NEEDS_YOU_FYI_CARD_TAG)
    } else modifier.fillMaxWidth()
    val inset = if (card) Modifier.padding(start = MekaSpace.m, end = MekaSpace.xxs) else Modifier.padding(start = MekaSpace.xxs)
    Box(outer) {
        Row(
            Modifier.fillMaxWidth().then(inset).semantics(mergeDescendants = true) { contentDescription = row.spoken }.testTag(NEEDS_YOU_FYI_TAG),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(row.who, style = MekaType.captionStrong, color = Meka.colors.textPrimary, maxLines = 1,
                modifier = Modifier.padding(end = MekaSpace.xs))
            Text(row.what, style = MekaType.caption, color = Meka.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f))
            Box(
                Modifier.clip(CircleShape).clickable(onClickLabel = NeedsYouLayoutRules.SEEN) { haptics.light(); onSeen() }.minTouchSquare(),
                contentAlignment = Alignment.Center,
            ) { Text("✓", style = MekaType.captionStrong, color = Meka.colors.textTertiary) }
        }
    }
}

/** The tile's sign that it opens something. */
internal const val NEEDS_YOU_TILE_CHEVRON = "›"

/** Below this a tile's label can't hold "newsletters" whole, so the four tiles go two by two. */
internal val MAIL_TILE_MIN_WIDTH = 76.dp

/**
 * MAIL NAVILIFE TIDIED TODAY (slice 2): four number tiles (tidied · newsletters · promos · junk & scams), the one
 * unsubscribe question with Unsubscribe and Keep (the next sender cross-fades in; Undo on the bar), and the quiet foot
 * with See all ›, which opens All tidied mail where every tidy keeps its Put back.
 */
@Composable
internal fun NeedsYouMailCard(
    summary: NeedsYouMailSummary, onUnsubscribe: (NeedsYouUnsubQuestion) -> Unit, onKeep: (NeedsYouUnsubQuestion) -> Unit,
    onSeeAll: () -> Unit, modifier: Modifier = Modifier, onTile: (NeedsYouMailTile) -> Unit = { onSeeAll() },
) {
    val haptics = rememberMekaHaptics()
    val reduced = Meka.reducedMotion
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).lightCardEdge(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surface)
            .padding(MekaSpace.m).testTag(NEEDS_YOU_MAIL_TAG),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        if (summary.tiles.isNotEmpty()) {
            // Week 4, A7 ("newslett / ers"): a quarter of the cover screen is too narrow for "newsletters" whole, so
            // there the tiles sit two by two; a word never breaks across lines.
            // Meka 2026-11-18 23:34 ("Can't do anything with tidied emails"): each tile is a button (a chevron, the
            // press ripple) opening All tidied mail on today's emails of its kind; each says its own number aloud.
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val perRow = if ((maxWidth - MekaSpace.xs * 3) / 4 < MAIL_TILE_MIN_WIDTH) 2 else 4
                Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                    summary.tiles.chunked(perRow).forEach { row ->
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                            row.forEach { t ->
                                Column(
                                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(MekaRadius.s)).background(Meka.colors.surfaceRaised)
                                        .clickable(role = Role.Button) { haptics.tick(); onTile(t) }
                                        .semantics(mergeDescendants = true) { contentDescription = t.spoken }
                                        .padding(MekaSpace.xs).testTag(NEEDS_YOU_TILE_TAG),
                                ) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Text(t.number, style = MekaType.upNextCardTitle, maxLines = 1, modifier = Modifier.weight(1f),
                                            color = if (t.warn) Meka.colors.critical else Meka.colors.textPrimary)
                                        Text(NEEDS_YOU_TILE_CHEVRON, style = MekaType.captionStrong, color = Meka.colors.textTertiary, maxLines = 1)
                                    }
                                    Text(t.label, style = MekaType.micro, color = Meka.colors.textTertiary, maxLines = 2)
                                }
                            }
                        }
                    }
                }
            }
            // What the three parts leave out, so the tiles add up ("Also 1 receipt or order").
            summary.rest?.let {
                Text(needsShown(it), style = MekaType.micro, color = Meka.colors.textTertiary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        summary.question?.let { first ->
            AnimatedContent(
                first, label = "ny-unsub",
                transitionSpec = { fadeIn(MekaMotion.appear(reduced)) togetherWith fadeOut(MekaMotion.appear(reduced)) },
                contentKey = { it.senderId },
            ) { q ->
                // The question over its line, Keep and Unsubscribe under it on the right: on the cover screen a sender's
                // name beside the buttons would be cut to a few letters.
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.s)).background(Meka.colors.surfaceRaised)
                        .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
                ) {
                    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = q.spoken }) {
                        Text(q.question, style = MekaType.taskTitle, color = Meka.colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(needsShown(listOfNotNull(q.line, q.more).joinToString(" · ")), style = MekaType.micro, color = Meka.colors.textTertiary,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Row(Modifier.fillMaxWidth().padding(top = MekaSpace.xxs), horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        NeedsYouMailRules.KEEP, style = MekaType.caption, color = Meka.colors.textSecondary,
                        modifier = Modifier.padding(start = MekaSpace.xs).minTouch().wordsTap { haptics.light(); onKeep(q) },
                    )
                    // Walk-through 2026-12-01 A21: the 32 dp gold pill inside a whole 48 dp tap, as tall as Keep beside it.
                    Box(
                        Modifier.padding(start = MekaSpace.xxs).clip(RoundedCornerShape(MekaRadius.pill))
                            .clickable(role = Role.Button) { haptics.light(); onUnsubscribe(q) }.minTouch()
                            .heightIn(min = 32.dp).clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.accent)
                            .padding(horizontal = MekaSpace.m),
                        contentAlignment = Alignment.Center,
                    ) { Text(NeedsYouMailRules.UNSUBSCRIBE, style = MekaType.captionStrong, color = Meka.colors.onAccent, maxLines = 1) }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(summary.foot, style = MekaType.micro, color = Meka.colors.textTertiary, maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f))
            Text(
                NeedsYouMailRules.SEE_ALL, style = MekaType.captionStrong, color = Meka.colors.accent,
                modifier = Modifier.padding(start = MekaSpace.xs).minTouch().wordsTap { haptics.tick(); onSeeAll() },
            )
        }
    }
}
