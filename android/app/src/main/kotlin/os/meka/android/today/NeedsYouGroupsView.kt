package os.meka.android.today

import os.meka.android.designsystem.bleedBottom
import os.meka.android.ask.litGold

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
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
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import os.meka.android.designsystem.LightInk
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.minTouchInPlace
import os.meka.android.designsystem.minTouchSquare
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.core.domain.NeedsYouGroup
import os.meka.core.domain.NeedsYouGroupHead
import os.meka.core.domain.NeedsYouGroupRules
import os.meka.core.domain.NeedsYouPage

/*
 * Needs you grouped and folding (APPROVED 2026-11-10 21:51, docs/design/needs-you/needs-you-grouped.dc.html), slice 1 on
 * the folded Fold: each section's box head (icon, title, count, one-line peek, the chevron turning as it opens), the lead
 * line with its button at the top of a group, and the pager under a long group.
 */

internal const val NEEDS_YOU_GROUP_TAG = "needs-you-group"
internal const val NEEDS_YOU_PAGER_TAG = "needs-you-pager"
internal const val NEEDS_YOU_FOOT_TAG = "needs-you-foot"
internal const val NEEDS_YOU_LISTS_LEAD_TAG = "needs-you-lists-lead"
internal const val NEEDS_YOU_MAIL_ROW_TAG = "needs-you-mail-row"
internal const val NEEDS_YOU_SCHOOL_SUMMARY_TAG = "needs-you-school-summary"
internal const val NEEDS_YOU_MAIL_LEAD_TAG = "needs-you-mail-lead"
internal const val NEEDS_YOU_FYI_LEAD_TAG = "needs-you-fyi-lead"

/** A group lead's line, laid at its dot. */
internal const val NEEDS_YOU_GROUP_LEAD_LINE_TAG = "needs-you-group-lead-line"
/** School emails first, slice 1b: the From the school box's emails. */
internal const val NEEDS_YOU_SCHOOL_TAG = "needs-you-school"

/** What he left open, kept on this phone (display state only, never synced). */
internal object NeedsYouGroupStore {
    private const val PREFS = "needs_you"
    private const val OPEN_KEY = "open_groups"
    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    /** To decide and Messages before he has opened or closed anything. */
    fun load(context: Context): Set<NeedsYouGroup> = NeedsYouGroupRules.decode(prefs(context).getString(OPEN_KEY, null))
    fun save(context: Context, open: Set<NeedsYouGroup>) { prefs(context).edit().putString(OPEN_KEY, NeedsYouGroupRules.encode(open)).apply() }
}

/** The open groups as state: read once from [NeedsYouGroupStore], written back on every open or close. */
@Composable
internal fun rememberOpenGroups(): MutableState<Set<NeedsYouGroup>> {
    val context = LocalContext.current.applicationContext
    val state = remember(context) { mutableStateOf(NeedsYouGroupStore.load(context)) }
    return remember(state) {
        object : MutableState<Set<NeedsYouGroup>> by state {
            override var value: Set<NeedsYouGroup>
                get() = state.value
                set(v) { state.value = v; NeedsYouGroupStore.save(context, v) }
        }
    }
}

/** The group's colour pair (icon tile and badge), as the mockup's. */
@Composable
private fun groupInk(group: NeedsYouGroup): Color = when (group) {
    NeedsYouGroup.SCHOOL -> Meka.colors.calendar4
    NeedsYouGroup.DECIDE -> Meka.colors.approval
    NeedsYouGroup.MESSAGES -> Meka.colors.calendar1
    NeedsYouGroup.FYI, NeedsYouGroup.CHATS -> Meka.colors.textSecondary
    // Week 10 A9 slice 2: Mail's tile and count in the strong ink; the page's one gold is a lead (NeedsYouPageGold).
    NeedsYouGroup.MAIL -> if (os.meka.core.domain.NeedsYouPageGold.MAIL_GROUP_INK_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary
    NeedsYouGroup.SCAMS -> Meka.colors.critical
    NeedsYouGroup.RENEWALS -> Meka.colors.approval
    NeedsYouGroup.TIDIED -> Meka.colors.success
}

/**
 * A group's head: the icon tile, the title with its count, the peek under it and the chevron, which turns half a turn on
 * the expand spring as the group opens (at once with reduced motion). A tap (light haptic) opens or closes it; the rows
 * under it arrive with the list's item motion. The head's bottom corners square off while open, so the box reads as one
 * with what it holds.
 */
@Composable
internal fun NeedsYouGroupHeadView(head: NeedsYouGroupHead, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    val haptics = rememberMekaHaptics()
    val reduced = Meka.reducedMotion
    val turn by animateFloatAsState(if (head.open) 180f else 0f, MekaMotion.expand(reduced), label = "ny-group-chev")
    val foot by animateDpAsState(if (head.open) 0.dp else MekaRadius.m, MekaMotion.expand(reduced), label = "ny-group-corner")
    val ink = groupInk(head.group)
    val chevInk = Meka.colors.textSecondary
    // A21 part 5: in Light the box's top (and, while closed, its sides and foot) carries the 1 dp track-ink edge.
    val edge = LightInk.cardEdge(Meka.colors, Meka.theme.isDark)
    val open = head.open
    Row(
        modifier.fillMaxWidth()
            .clip(RoundedCornerShape(topStart = MekaRadius.m, topEnd = MekaRadius.m, bottomStart = foot.coerceAtLeast(0.dp), bottomEnd = foot.coerceAtLeast(0.dp)))
            .background(Meka.colors.surface)
            .drawWithContent {
                drawContent()
                edge?.let { boxOutline(it, MekaRadius.m, foot, closedTop = true, closedBottom = !open, extendUp = false) }
            }
            .clickable(role = Role.Button, onClickLabel = if (head.open) "Close" else "Open") { haptics.light(); onToggle() }
            .semantics(mergeDescendants = true) {
                contentDescription = head.spoken; stateDescription = if (head.open) "Open" else "Closed"
            }
            .testTag(NEEDS_YOU_GROUP_TAG)
            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GroupIcon(head.group, ink)
        Spacer(Modifier.width(MekaSpace.xs))
        Column(Modifier.weight(1f).animateContentSize(MekaMotion.expand(reduced))) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(head.title, style = MekaType.metaStrong, color = Meka.colors.textPrimary, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (head.count.isNotEmpty()) {
                    Text(
                        head.count, style = MekaType.captionStrong, color = ink, maxLines = 1,
                        modifier = Modifier.padding(start = MekaSpace.xs).clip(RoundedCornerShape(MekaRadius.pill))
                            .background(Meka.colors.surfaceRaised).padding(horizontal = MekaSpace.xs)
                            .then(if (head.group == NeedsYouGroup.MAIL) Modifier.semantics {
                                litGold = os.meka.core.domain.NeedsYouPageGold.MAIL_GROUP_INK_IS_GOLD
                            } else Modifier),
                    )
                }
            }
            if (head.peek.isNotEmpty()) {
                Text(head.peek, style = MekaType.micro, color = Meka.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = MekaSpace.xxs))
            }
        }
        Spacer(Modifier.width(MekaSpace.xs))
        Canvas(Modifier.size(18.dp).rotate(turn).clearAndSetSemantics { }) {
            val s = size.width / 24f
            scale(s, s, pivot = Offset.Zero) {
                drawPath(chevron, chevInk, style = Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

private val chevron = PathParser().parsePathString("M6 9l6 6 6-6").toPath()

@Composable
private fun GroupIcon(group: NeedsYouGroup, ink: Color) {
    val path = remember(group) { PathParser().parsePathString(group.path).toPath() }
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

/** A quiet answer drawn as a small pill instead of bare words (walk-through 2026-12-20 A14: To a day…, Not today). */
internal const val TEXT_ACTION_PILL_TAG = "text-action-pill"

/** How far the lead's gold pill keeps from the strip's right edge (week 7 A13). */
internal val NEEDS_YOU_LEAD_END = MekaSpace.m

/** The quiet line at the top of a group with its button: "Tick each one once you've seen it" · Clear all. */
@Composable
internal fun NeedsYouGroupLead(
    line: String, button: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    /** A quiet second answer before the gold one (the ten-minute inbox's Not today), or null. */
    second: String? = null, onSecond: () -> Unit = {},
    /** False while it is not the page's one gold (`NeedsYouGroupRules.listsLeadGold`, `NeedsYouPageGold`): outlined in the strong ink. */
    gold: Boolean = true,
    /** True for a lead whose pill the screen test checks for gold (A15): From your lists, FYI's Clear all, Mail's Start. */
    markGold: Boolean = false,
) {
    val haptics = rememberMekaHaptics()
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.s)).background(Meka.colors.surfaceRaised)
            // Walk-through 2026-12-06 A13 (g1b 4): the gold pill sat 4 dp from the strip's right edge against 16 dp of
            // words' inset on its left; it now keeps the same 16 dp, so the strip reads balanced inside its box.
            .padding(start = MekaSpace.m, end = NEEDS_YOU_LEAD_END),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Walk-through 2026-11-22, A22 (g2-needs-00 9): the lead breaks at its dot ("Ten-minute inbox / one at a time",
        // "1 renewal due / from your lists"), never "Ten-minute / inbox · one at a time".
        os.meka.android.designsystem.DotListText(line, style = MekaType.caption, color = Meka.colors.textSecondary, glue = ::needsShown,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).testTag(NEEDS_YOU_GROUP_LEAD_LINE_TAG))
        if (second != null) {
            if (os.meka.core.domain.TextActionShape.isPill(second)) {
                // Walk-through 2026-12-20 A14 (g01 10): Not today is a compact pill on the page's fill (the strip is the
                // raised one), in the secondary grey, so it reads as a button and not a caption beside Start.
                os.meka.android.designsystem.SmallPill(
                    second, Meka.colors.textSecondary, spoken = second, compact = true, fill = Meka.colors.surface,
                    modifier = Modifier.testTag(TEXT_ACTION_PILL_TAG),
                ) { haptics.tick(); onSecond() }
            } else {
                Box(
                    Modifier.clip(RoundedCornerShape(MekaRadius.pill)).clickable(role = Role.Button) { haptics.tick(); onSecond() }
                        .minTouch().padding(horizontal = MekaSpace.xs),
                    contentAlignment = Alignment.Center,
                ) { Text(second, style = MekaType.caption, color = Meka.colors.textSecondary, maxLines = 1) }
            }
        }
        // The mockup's 32 dp gold pill, inside a whole 48 dp tap (slice 2a: Go through failed the touch check at 32).
        Box(
            Modifier.padding(start = MekaSpace.xs).clip(RoundedCornerShape(MekaRadius.pill))
                .clickable(role = Role.Button) { haptics.light(); onClick() }.minTouch(),
            contentAlignment = Alignment.Center,
        ) {
            val pill = RoundedCornerShape(MekaRadius.pill)
            val outline = decideOutlineInk()
            Box(
                // Walk-through 2026-12-06 A15: while To decide holds an answer, Go through is outlined in the strong ink.
                Modifier.heightIn(min = 32.dp).clip(pill).background(if (gold) Meka.colors.accent else Color.Transparent)
                    .then(if (gold) Modifier else Modifier.border(1.dp, outline, pill).testTag(DECIDE_OUTLINED_TAG))
                    .then(if (markGold) Modifier.semantics { litGold = gold || os.meka.core.domain.NeedsYouDecideGold.OUTLINE_IS_GOLD } else Modifier)
                    .padding(horizontal = MekaSpace.m),
                contentAlignment = Alignment.Center,
            ) { Text(button, style = MekaType.captionStrong, color = if (gold) Meka.colors.onAccent else outline, maxLines = 1) }
        }
    }
}

/**
 * A group's foot line (slice 2; the strong ink since A15): To decide's "At work until 17:30 · 37 held for later ›", where the "While you were
 * at work" card was. A full 48 dp tap with a light haptic opens the after-work summary; nothing is cleared or marked read.
 */
@Composable
internal fun NeedsYouGroupFoot(line: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val haptics = rememberMekaHaptics()
    // Walk-through 2026-12-20 A10 (g01 5): the line keeps its own height (and an 8 dp inset over it) in the box and its
    // 48 dp tap bleeds evenly into the gaps over and under it, so no band of its own sits round it: 24 dp from the strip
    // above to the line and from the line to the box's edge (NeedsYouGroupRules.FOOT_TAP_BLEEDS, FOOT_GAP_DP).
    val bleeds = os.meka.core.domain.NeedsYouGroupRules.FOOT_TAP_BLEEDS
    val tap = if (bleeds) Modifier.padding(top = MekaSpace.xs).minTouchInPlace() else Modifier.heightIn(min = 48.dp)
    Box(
        modifier.fillMaxWidth().then(tap).testTag(NEEDS_YOU_FOOT_TAG).clip(RoundedCornerShape(MekaRadius.s))
            .clickable(role = Role.Button) { haptics.light(); onClick() }
            .wrapContentHeight()
            .padding(horizontal = MekaSpace.xxs),
        contentAlignment = Alignment.CenterStart,
    ) {
        // Walk-through 2026-12-06 A15: the held-for-later line reads in the strong ink; the page's one gold is a lead.
        Text(needsShown(line), style = MekaType.caption,
            color = if (os.meka.core.domain.NeedsYouPageGold.FOOT_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { litGold = os.meka.core.domain.NeedsYouPageGold.FOOT_IS_GOLD })
    }
}

/**
 * Under a long group: "1–5 of 14", a dot per page (the current one a wider gold bar, gliding on the expand spring) and
 * ‹ › (tick haptic; dimmed at either end).
 */
@Composable
internal fun NeedsYouPager(
    page: NeedsYouPage, onPage: (Int) -> Unit, modifier: Modifier = Modifier,
    /**
     * Walk-through 2026-12-20 A10 (g02 13): the arrows keep only their drawn 32 dp in the layout and their 48 dp tap
     * bleeds over and under it (Mail to answer's box, NeedsYouGroupRules.MAIL_PAGER_TAP_BLEEDS), so no band sits under them.
     */
    bleed: Boolean = false,
) {
    val haptics = rememberMekaHaptics()
    val reduced = Meka.reducedMotion
    Row(
        modifier.fillMaxWidth().testTag(NEEDS_YOU_PAGER_TAG).padding(start = MekaSpace.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(page.label, style = MekaType.micro, color = Meka.colors.textSecondary, modifier = Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xxs), verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.clearAndSetSemantics { }) {
            if (page.showDots) repeat(page.pages) { i ->
                val w by animateDpAsState(if (i == page.page) 14.dp else 5.dp, MekaMotion.expand(reduced), label = "ny-dot")
                Box(Modifier.width(w).height(5.dp).clip(CircleShape)
                    .background(if (i == page.page) pagerInk() else Meka.colors.hairline))
            }
        }
        Spacer(Modifier.width(MekaSpace.xs))
        PagerArrow("‹", "Previous page", page.hasPrev, bleed) { haptics.tick(); onPage(page.page - 1) }
        PagerArrow("›", "Next page", page.hasNext, bleed) { haptics.tick(); onPage(page.page + 1) }
    }
}

/** Week 10 A9 slice 2: the pager's current bar and live arrows in the strong ink, never gold (NeedsYouPageGold). */
@Composable
private fun pagerInk(): Color =
    if (os.meka.core.domain.NeedsYouPageGold.PAGER_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary

@Composable
private fun PagerArrow(glyph: String, label: String, on: Boolean, bleed: Boolean = false, onClick: () -> Unit) {
    // A bleeding arrow is 48 dp wide (the two taps stay side by side) and 32 dp tall in the layout, its tap 48 × 48.
    val size = if (bleed) Modifier.width(MekaSpace.touch).minTouchInPlace() else Modifier
    Box(
        size.clip(CircleShape).clickable(enabled = on, role = Role.Button, onClickLabel = label) { onClick() }
            .semantics { contentDescription = label }.then(if (bleed) Modifier else Modifier.minTouchSquare()),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(Meka.colors.surfaceRaised), contentAlignment = Alignment.Center) {
            Text(glyph, style = MekaType.metaStrong, color = if (on) pagerInk() else Meka.colors.textTertiary,
                modifier = Modifier.semantics { litGold = on && os.meka.core.domain.NeedsYouPageGold.PAGER_IS_GOLD })
        }
    }
}

/**
 * Slice 2b: one email in the Mail to answer box: the sender and when on the first line, the subject under it (a possible
 * scam says so first, in the critical colour), on a hairline, a 52 dp tap (tick haptic) that opens or closes Reply · Done ·
 * Task · More under it.
 */
@Composable
internal fun NeedsYouMailRowView(
    row: os.meka.core.domain.NeedsYouMailRow, open: Boolean,
    /**
     * Found and fixing, week 10, A10 (g01 5): the row is its box's last thing, so its 8 dp foot hangs into the list's gap
     * (the tap stays whole) and the box's edge sits [os.meka.core.domain.NeedsYouGroupRules.BOX_LAST_GAP_DP] under its words.
     */
    bleed: Boolean = false,
    onTap: () -> Unit,
) {
    val haptics = rememberMekaHaptics()
    Column(Modifier.fillMaxWidth().then(if (bleed) Modifier.bleedBottom(NEEDS_YOU_ROW_FOOT) else Modifier)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(Meka.colors.hairline))
        Column(
            Modifier.fillMaxWidth().heightIn(min = 52.dp).clip(RoundedCornerShape(MekaRadius.s))
                .clickable(role = Role.Button, onClickLabel = if (open) os.meka.core.domain.NeedsYouGroupRules.MAIL_CLOSE_HINT else os.meka.core.domain.NeedsYouGroupRules.MAIL_OPEN_HINT) {
                    haptics.tick(); onTap()
                }
                .semantics(mergeDescendants = true) { contentDescription = row.spoken; stateDescription = if (open) "Open" else "Closed" }
                .testTag("$NEEDS_YOU_MAIL_ROW_TAG-${row.id}")
                // Walk-through A27 (2026-11-14): the sender and subject start on the box's text line (the lead's words
                // and the head's padding), not 12 dp left of it.
                .padding(vertical = MekaSpace.xs, horizontal = MekaSpace.m),
            verticalArrangement = Arrangement.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                row.flag?.let {
                    Text(it, style = MekaType.micro, color = Meka.colors.critical, maxLines = 1, modifier = Modifier.padding(end = MekaSpace.xs))
                }
                Text(row.from, style = MekaType.captionStrong, color = Meka.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false))
                if (row.time.isNotBlank()) {
                    Text(row.time, style = MekaType.micro, color = Meka.colors.textTertiary, maxLines = 1, modifier = Modifier.padding(start = MekaSpace.xs))
                }
            }
            Text(row.subject, style = MekaType.caption, color = Meka.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            // School emails first, slice 2b: the school email's summary card, so what it says is read without opening it
            // (the whole email is a tap away, under the answers). It fades in when the read lands (reduced motion: fade).
            AnimatedVisibility(row.summary.isNotEmpty(), enter = fadeIn(MekaMotion.appear(Meka.reducedMotion)), exit = fadeOut(MekaMotion.appear(Meka.reducedMotion))) {
                SchoolSummaryCard(row.summary, Modifier.padding(top = MekaSpace.xs).testTag("$NEEDS_YOU_SCHOOL_SUMMARY_TAG-${row.id}"), thin = true)
            }
        }
    }
}
