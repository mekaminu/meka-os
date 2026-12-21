package os.meka.android.ask

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import os.meka.android.designsystem.lightCardEdge
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.MotionMath
import os.meka.android.designsystem.minTouch
import os.meka.core.domain.MoneyBillRow
import os.meka.core.domain.MoneyColumns
import os.meka.core.domain.MoneyAccountsGold
import os.meka.core.domain.MoneyBillsGold
import os.meka.core.domain.MoneyBillsView
import os.meka.core.domain.MoneyCardBrief
import os.meka.core.domain.MoneyPaydayBrief
import os.meka.core.domain.MoneyRefundRow
import os.meka.core.domain.MoneyRefunds

/**
 * Money redesign (B3), the Bills tab in the approved mockup's look (docs/design/money/Main.dc.html, `tab` Bills): one
 * raised card with what's still to go out before payday as the big number, how many bills, a thin bar of the month's
 * bills already paid and the line under it; then each bill of the month by date (a month/day block, the name and what
 * it is, the amount), the ones still to come first and the paid ones greyed. Everything it says is the core's
 * `MoneyBillsView`; this only draws it.
 *
 * The bar is the tab's one gold thing (week 8, A15, core [MoneyBillsGold]); what needs a look is amber, the rest ink.
 *
 * Motion: the card and rows appear with the screen's stagger; the bar grows to its length (snaps with reduced motion);
 * the big number cross-fades when it changes.
 */
@Composable
internal fun MoneyBillsCard(b: MoneyBillsView, modifier: Modifier = Modifier) {
    val reduced = Meka.reducedMotion
    var shown by remember { mutableStateOf(if (reduced) b.paidShare else 0f) }
    LaunchedEffect(b.paidShare) { shown = b.paidShare }
    val bar by animateFloatAsState(shown, MekaMotion.appear(reduced), label = "money-bills-bar")
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised)
            .semantics(mergeDescendants = true) { contentDescription = b.spoken }
            .testTag("money-bills-card")
            .padding(MekaSpace.m),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        Text(moneyShown(b.head), style = MekaType.caption, color = Meka.colors.textSecondary)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            Crossfade(b.amount, animationSpec = MekaMotion.appear(reduced), label = "money-bills-amount") { a ->
                Text(a, style = MekaType.greeting, color = Meka.colors.textPrimary)
            }
            Text(moneyShown(b.count), style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.padding(bottom = MekaSpace.xxs))
        }
        if (b.paidLine != null) {
            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.surface)
                .semantics { litGold = MoneyBillsGold.BAR_IS_GOLD }.testTag("money-bills-bar")) {
                Box(Modifier.fillMaxWidth(bar.coerceIn(0f, 1f)).height(6.dp).clip(RoundedCornerShape(MekaRadius.pill)).background(spendInk(MoneyBillsGold.BAR_IS_GOLD)))
            }
            // Money review item 9: the paid line in the head's secondary grey (as the mockup), was the dim tertiary.
            Text(moneyShown(b.paidLine!!), style = MekaType.caption, color = Meka.colors.textSecondary)
        }
    }
}

/** Bills and its sheets (week 8, A15, [MoneyBillsGold]): what needs a look in Money's amber, never gold; else [quiet]. */
@Composable
internal fun billsWarning(lit: Boolean, quiet: Color = Meka.colors.textSecondary) =
    when { !lit -> quiet; MoneyBillsGold.WARNING_IS_GOLD -> Meka.colors.accent; else -> Meka.colors.money3 }

/** One bill: the month and day stacked in a 44 dp block, the name and what it is, the amount; a paid one greyed. */
@Composable
internal fun MoneyBillRowView(r: MoneyBillRow, modifier: Modifier = Modifier) {
    val sub = when {
        r.paid -> Meka.colors.success
        else -> billsWarning(r.subLit)
    }
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp).semantics(mergeDescendants = true) { contentDescription = r.spoken }
            .padding(vertical = MekaSpace.xxs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MekaSpace.m),
    ) {
        Column(Modifier.width(44.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(r.month, style = MekaType.caption, color = Meka.colors.textTertiary, textAlign = TextAlign.Center)
            Text(r.day, style = MekaType.metaStrong, color = if (r.paid) Meka.colors.textTertiary else Meka.colors.textPrimary, textAlign = TextAlign.Center)
        }
        Column(Modifier.weight(1f)) {
            Text(r.title, style = MekaType.taskTitle, color = if (r.paid) Meka.colors.textSecondary else Meka.colors.textPrimary, maxLines = 1)
            Text(r.sub, style = MekaType.caption, color = sub, maxLines = 1,
                modifier = Modifier.semantics { litGold = !r.paid && r.subLit && MoneyBillsGold.WARNING_IS_GOLD })
        }
        Text(r.amount, style = MekaType.metaStrong, color = if (r.paid) Meka.colors.textTertiary else Meka.colors.textPrimary)
    }
}

/**
 * Money review (Meka 2026-10-26 22:12, Bills: "remove the inline forms"): his cards as one card of one-line rows, "Amex
 * Platinum · Due Fri 30 Oct · in 3 days" with the statement on the right (or "Add its due day"), each opening the card's
 * sheet. A lit line (due soon, near the limit, 0% ending, a fee) is amber.
 */
@Composable
internal fun MoneyCardsBriefCard(rows: List<MoneyCardBrief>, modifier: Modifier = Modifier, onOpen: (String) -> Unit) {
    val reduced = Meka.reducedMotion
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.l)).lightCardEdge(RoundedCornerShape(MekaRadius.l)).background(Meka.colors.surface)
            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs).testTag("money-cards-card"),
    ) {
        for (r in rows) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button) { onOpen(r.id) }
                    .semantics(mergeDescendants = true) { contentDescription = r.spoken }
                    .minTouch().padding(vertical = MekaSpace.xs).testTag("money-card-${r.id}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MekaSpace.m),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(r.name, style = MekaType.taskTitle, color = Meka.colors.textPrimary, maxLines = 1)
                    Crossfade(r.line, animationSpec = MekaMotion.appear(reduced), label = "money-card-brief-${r.id}") { l ->
                        Text(l, style = MekaType.caption, color = billsWarning(r.lit), maxLines = 1,
                            modifier = Modifier.semantics { litGold = r.lit && MoneyBillsGold.WARNING_IS_GOLD })
                    }
                }
                // Walk-through 2026-12-20 A1: what it owes, signed and inked as Accounts draws it.
                r.amount?.let { a -> Text(a, style = MekaType.metaStrong, color = owedInk(r.owes),
                    modifier = Modifier.semantics { litGold = r.owes && MoneyAccountsGold.OWED_IS_GOLD }.testTag("money-card-amount-${r.id}")) }
                Text("›", style = MekaType.body, color = Meka.colors.textTertiary)
            }
        }
    }
}

/** Money review, Bills: Until payday as one row in a card (payday over what's safe to spend), opening its sheet. */
@Composable
internal fun MoneyPaydayRow(b: MoneyPaydayBrief, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    val reduced = Meka.reducedMotion
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.l)).lightCardEdge(RoundedCornerShape(MekaRadius.l)).background(Meka.colors.surface)
            .clickable(role = Role.Button, onClick = onOpen)
            .semantics(mergeDescendants = true) { contentDescription = b.spoken }
            .minTouch().padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs).testTag("money-payday-row"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MekaSpace.m),
    ) {
        Column(Modifier.weight(1f)) {
            Crossfade(b.title, animationSpec = MekaMotion.appear(reduced), label = "money-payday-title") { t ->
                Text(t, style = MekaType.body, color = Meka.colors.textPrimary, maxLines = 1)
            }
            b.line?.let { l ->
                Crossfade(l, animationSpec = MekaMotion.appear(reduced), label = "money-payday-brief") { t ->
                    Text(t, style = MekaType.caption, color = billsWarning(b.lit), maxLines = 2,
                        modifier = Modifier.semantics { litGold = b.lit && MoneyBillsGold.WARNING_IS_GOLD })
                }
            }
        }
        Text("›", style = MekaType.body, color = Meka.colors.textTertiary)
    }
}

/**
 * A Bills sheet (a card's details, Until payday): rises from the bottom over a 50 % dim (motion catalogue: Sheets and
 * panes; reduced motion cross-fades), its title on top and a Done pill at the foot; a tap on the dim, Back or Done closes
 * it. It keeps showing the last [item] while it leaves.
 */
@Composable
internal fun <T : Any> MoneyDetailSheet(
    item: T?, title: (T) -> String, tag: String, done: String, onClose: () -> Unit,
    // Walk-through A26: a sheet whose own gold button finishes it (Add goal) closes with a quiet text button instead, so
    // the foot never shows two identical gold buttons.
    quietDone: Boolean = false,
    // Week 8, A15: a sheet with its own lead while something is typed (Import, export and delete) says whether Done is the
    // gold one now; the pill keeps its place and size and blends between the two. Null: always gold, and says nothing.
    doneGold: Boolean? = null,
    // Found and fixing week 9, A5 (g03 8): a line that belongs with Done (Ask Obi's privacy line) sits fixed in the foot,
    // over Done, never at the end of the scrolling body where Done's edge cut it.
    footLine: String? = null,
    content: @Composable ColumnScope.(T) -> Unit,
) {
    val reduced = Meka.reducedMotion
    val shown = remember { arrayOfNulls<Any>(1) }
    if (item != null) shown[0] = item
    BackHandler(enabled = item != null, onBack = onClose)
    AnimatedVisibility(visible = item != null, enter = fadeIn(MekaMotion.appear(reduced)), exit = fadeOut(MekaMotion.appear(reduced))) {
        @Suppress("UNCHECKED_CAST")
        val it = item ?: (shown[0] as T?) ?: return@AnimatedVisibility
        val name = title(it)
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            // Walk-through 2026-11-15 A17: on the open Fold (Money's wide layout) the sheet floats, every corner round,
            // with the same gap under it as above, so it never runs off the bottom edge with the page showing beside it.
            val floats = MoneyColumns.wide(maxWidth.value.toInt())
            val shape = if (floats) RoundedCornerShape(MekaRadius.l)
                else RoundedCornerShape(topStart = MekaRadius.l, topEnd = MekaRadius.l)
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = MotionMath.scrimAlpha(1f)))
                    .pointerInput(Unit) { detectTapGestures { onClose() } }
                    .semantics { contentDescription = "Close $name" }
                    .testTag("$tag-dim"),
            )
            Column(
                // Walk-through A26: a tall sheet stops short of the status bar with a gap, never against the top edge.
                Modifier.statusBarsPadding().padding(top = MekaSpace.xl).widthIn(max = 560.dp).fillMaxWidth()
                    .animateEnterExit(
                        enter = if (reduced) fadeIn(MekaMotion.expand(true)) else slideInVertically(MekaMotion.expand(false)) { h -> h / 3 },
                        exit = if (reduced) fadeOut(MekaMotion.expand(true)) else slideOutVertically(MekaMotion.expand(false)) { h -> h / 3 },
                    )
                    .then(if (floats) Modifier.navigationBarsPadding().padding(bottom = MekaSpace.xl) else Modifier)
                    .clip(shape)
                    .background(Meka.colors.surface)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .heightIn(max = 680.dp)
                    .then(if (floats) Modifier else Modifier.navigationBarsPadding())
                    .testTag(tag),
            ) {
                // Walk-through 2026-12-13 A7 (the card sheet's heading crowded its form and its Done was cut at the foot):
                // the heading stays at the top and Done at the foot, and only the form between them scrolls, so a long
                // sheet (a card's six fields) always shows what it is and how to finish it.
                Text(name, style = MekaType.nowTitle, color = Meka.colors.textPrimary,
                    modifier = Modifier.padding(start = MekaSpace.m, end = MekaSpace.m, top = MekaSpace.m, bottom = MekaSpace.xs)
                        .semantics { heading() }.testTag("$tag-title"))
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
                        .padding(horizontal = MekaSpace.m).testTag("$tag-body"),
                    verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
                ) {
                    content(it)
                }
                footLine?.let { l ->
                    Text(moneyShown(l), style = MekaType.caption, color = Meka.colors.textTertiary,
                        modifier = Modifier.padding(start = MekaSpace.m, end = MekaSpace.m, top = MekaSpace.xs).fillMaxWidth().testTag("$tag-foot"))
                }
                if (quietDone) Box(
                    Modifier.padding(start = MekaSpace.m, end = MekaSpace.m, top = MekaSpace.xxs, bottom = MekaSpace.xs).fillMaxWidth()
                        .clip(RoundedCornerShape(MekaRadius.pill))
                        .clickable(role = Role.Button, onClick = onClose).minTouch().padding(MekaSpace.xs).testTag("$tag-done"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(done, style = MekaType.itemMeta, color = Meka.colors.textSecondary)
                } else {
                    val gold = doneGold != false
                    val pill = RoundedCornerShape(MekaRadius.pill)
                    val fill by animateColorAsState(if (gold) Meka.colors.accent else Meka.colors.surfaceRaised, MekaMotion.appear(reduced), label = "$tag-done-fill")
                    val ink by animateColorAsState(if (gold) Meka.colors.onAccent else Meka.colors.textPrimary, MekaMotion.appear(reduced), label = "$tag-done-ink")
                    Box(
                        Modifier.padding(start = MekaSpace.m, end = MekaSpace.m, top = MekaSpace.xs, bottom = MekaSpace.m).fillMaxWidth()
                            .clip(pill).background(fill).then(if (gold) Modifier else Modifier.border(1.dp, Meka.colors.hairline, pill))
                            .clickable(role = Role.Button, onClick = onClose)
                            .then(if (doneGold == null) Modifier else Modifier.semantics { litGold = doneGold })
                            .minTouch().padding(MekaSpace.xs).testTag("$tag-done"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(done, style = MekaType.metaStrong, color = ink)
                    }
                }
            }
        }
    }
}

/**
 * Layout rules on Bills (Meka 2026-10-26 22:18: "it's sentences and text, not segmented, boxed, grouped"): the month's
 * bills as one card of rows (still to come first, paid greyed), five then "See all N ›" (Fewer folds them again).
 */
@Composable
internal fun MoneyBillsListCard(rows: List<MoneyBillRow>, more: String?, modifier: Modifier = Modifier, onMore: () -> Unit) {
    MoneyCard(modifier, tag = "money-bills-list") {
        rows.forEach { r -> MoneyBillRowView(r) }
        more?.let { l ->
            Text(l, style = MekaType.itemMeta, color = spendInk(MoneyBillsGold.LINK_IS_GOLD),
                modifier = Modifier.semantics { litGold = MoneyBillsGold.LINK_IS_GOLD }.clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button, onClick = onMore)
                    .minTouch().testTag("money-bills-more"))
        }
    }
}

/**
 * Layout rules on Bills: refunds on the way as compact one-line rows in one card (what · its state · ›), a late one's
 * state in amber; three then "2 more ›". A tap opens the refund's sheet (Close it, or the chase to copy).
 */
@Composable
internal fun MoneyRefundsCard(
    rows: List<MoneyRefundRow>, more: String?, modifier: Modifier = Modifier, onOpen: (String) -> Unit, onMore: () -> Unit,
) {
    val reduced = Meka.reducedMotion
    MoneyCard(modifier, tag = "money-refunds-card") {
        rows.forEach { r ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button) { onOpen(r.id) }
                    .semantics(mergeDescendants = true) { contentDescription = r.spoken }
                    .minTouch().padding(vertical = MekaSpace.xxs).testTag("money-refund-${r.id}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MekaSpace.m),
            ) {
                // Money review item 9: the state sits under the name (as the cards' and bills' rows), so every state starts
                // at the same left edge instead of floating in a middle column whose start moved with each name.
                Column(Modifier.weight(1f)) {
                    Text(r.name, style = MekaType.taskTitle, color = Meka.colors.textPrimary, maxLines = 2)
                    Crossfade(r.brief, animationSpec = MekaMotion.appear(reduced), label = "money-refund-brief-${r.id}") { b ->
                        Text(b, style = MekaType.caption, maxLines = 1, modifier = Modifier.semantics { litGold = r.lit && MoneyBillsGold.WARNING_IS_GOLD }.testTag("money-refund-brief-${r.id}"),
                            color = when {
                                r.lit -> billsWarning(true)
                                r.state == MoneyRefunds.BACK -> Meka.colors.success
                                else -> Meka.colors.textSecondary
                            })
                    }
                }
                Text("›", style = MekaType.body, color = Meka.colors.textTertiary)
            }
        }
        more?.let { l ->
            Text(l, style = MekaType.itemMeta, color = spendInk(MoneyBillsGold.LINK_IS_GOLD),
                modifier = Modifier.semantics { litGold = MoneyBillsGold.LINK_IS_GOLD }.clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button, onClick = onMore)
                    .minTouch().testTag("money-refunds-more"))
        }
    }
}
