package os.meka.android.lists

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import os.meka.android.designsystem.DotListText
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.RemovePill
import os.meka.android.designsystem.minTouch
import os.meka.android.ask.litGold
import os.meka.android.designsystem.lightCardEdge
import os.meka.core.domain.BillRules
import os.meka.core.domain.ListsGold
import os.meka.core.domain.RenewalBoard
import os.meka.core.domain.RenewalBoardRules
import os.meka.core.domain.RenewalCard
import os.meka.core.domain.RenewalEditKey
import os.meka.core.domain.RenewalItem
import os.meka.core.domain.RenewalRepeat
import os.meka.core.domain.RenewalRules
import os.meka.core.domain.RenewalTab
import os.meka.core.domain.SessionRules
import os.meka.core.facade.MekaCore
import os.meka.android.notify.NotifyChoiceRowView
import os.meka.android.notify.NotifyChoiceSheetView
import androidx.compose.animation.Crossfade

/*
 * Renewals keep their email, slice 2 (Meka 2026-10-28, the "Renewals" mockup approved 22:20): the Renewals list as
 * cards. Three tiles, the tabs Coming up · All · Done (the lit pill cross-fades), and a card per renewal: date tile,
 * name, kind, cost and a "cancel in N days" badge. A tap unfolds it in place (the list's row motion; reduced motion:
 * a cross-fade) into Renews (how far off) · Cancel by · Repeats tiles (its badge folding away), the From the email box and Renewed · Cancelled it · Edit.
 * Edit rises a sheet of rows, each opening its own choices. The disclaimer is said once, at the foot.
 */

/** The tag the screen tests find the board's one line by. */
const val RENEWAL_SUMMARY_TAG = "renewal-summary"

/** The numbers line, the Showing row and the cards for [board]; the suggestion rows and the foot follow ([renewalFoot]). */
internal fun LazyListScope.renewalBoard(
    board: RenewalBoard, open: String?, toggle: (String) -> Unit, setTab: (RenewalTab) -> Unit, core: MekaCore,
    act: (suspend () -> Unit) -> Unit, leave: (suspend () -> Unit) -> Unit, tap: () -> Unit,
) {
    // Walk-through week 5, A17: the Lists page has its own tiles and tabs, so the board's numbers are one line and
    // Coming up · All · Done is a row opening its three choices, not a second tile set and pill bar.
    item(key = "r-board-summary") {
        Crossfade(board.summary, animationSpec = MekaMotion.appear(Meka.reducedMotion), label = "renewal-summary",
            modifier = Modifier.animateItem()) { line ->
            // Found and fixing week 10, A7 (g13 9): laid at its dots, so the cover reads "… · 1 to cancel" over
            // "about £552 a year", never "about / £552 a year".
            DotListText(line, style = MekaType.itemMeta, color = Meka.colors.textSecondary,
                modifier = Modifier.fillMaxWidth().padding(start = LIST_CARD_INSET), textModifier = Modifier.testTag(RENEWAL_SUMMARY_TAG))
        }
    }
    item(key = "r-board-show") {
        var choosing by rememberSaveable { mutableStateOf(false) }
        NotifyChoiceRowView(board.showRow, Modifier.animateItem()) { tap(); choosing = true }
        if (choosing) NotifyChoiceSheetView(
            RenewalBoardRules.showSheet(board.tab),
            onChoose = { name -> RenewalBoardRules.tabNamed(name)?.let(setTab) },
            onClose = { choosing = false },
        )
    }
    board.empty?.let { line ->
        item(key = "r-board-empty") {
            Text(line, style = MekaType.itemMeta, color = Meka.colors.textSecondary, modifier = Modifier.animateItem().padding(vertical = MekaSpace.xs))
        }
    }
    items(board.cards, key = { "r-${board.tab.name}-${it.id}" }) { c ->
        RenewalCardView(c, open == c.id, { toggle(c.id) }, core, act, leave, tap, Modifier.animateItem())
    }
    // Walk-through week 7, A11: Coming up says what it leaves for All, so the two lists read differently.
    board.more?.let { line ->
        item(key = "r-board-more") {
            Text(line, style = MekaType.itemMeta, color = Meka.colors.textSecondary,
                modifier = Modifier.animateItem().fillMaxWidth().padding(start = LIST_CARD_INSET, top = MekaSpace.xs).testTag(RENEWAL_MORE_TAG))
        }
    }
}

/** Coming up's "1 more renewal after the next 30 days. Pick All under Showing to see it." under its cards. */
internal const val RENEWAL_MORE_TAG = "renewal-more"

/** The disclaimer, once, at the foot of the list. */
internal fun LazyListScope.renewalFoot() {
    item(key = "r-foot") {
        Text(
            RenewalBoardRules.FOOTER, style = MekaType.caption, color = Meka.colors.textTertiary, textAlign = TextAlign.Center,
            modifier = Modifier.animateItem().fillMaxWidth().padding(top = MekaSpace.m),
        )
    }
}

@Composable
private fun RenewalCardView(
    c: RenewalCard, open: Boolean, toggle: () -> Unit, core: MekaCore,
    act: (suspend () -> Unit) -> Unit, leave: (suspend () -> Unit) -> Unit, tap: () -> Unit, modifier: Modifier,
) {
    var editing by rememberSaveable(c.id) { mutableStateOf(false) }
    val uri = LocalUriHandler.current
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.l)).lightCardEdge(RoundedCornerShape(MekaRadius.l)).background(Meka.colors.surface).testTag("renewal-card-${c.id}")) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = if (open) "Hide" else "Show") { toggle() }
                .semantics(mergeDescendants = true) { contentDescription = c.spoken }
                .padding(MekaSpace.m),
        ) {
            // Found and fixing week 10, A7 (g13 9): beside a long badge under the cost the title broke "Car / insurance"
            // over a wide gap; the badge goes under the sub line when that lets the title take one line.
            val measurer = rememberTextMeasurer()
            val density = LocalDensity.current
            val titleStyle = MekaType.upNextCardTitle
            val badgeUnder = remember(c.title, c.cost, c.badge, constraints.maxWidth) {
                if (constraints.maxWidth == Constraints.Infinity) false else with(density) {
                    fun w(t: String, st: androidx.compose.ui.text.TextStyle) = measurer.measure(t, st, maxLines = 1, softWrap = false).size.width
                    RenewalBoardRules.badgeUnderSub(
                        title = w(c.title, titleStyle),
                        cost = c.cost?.let { w(it, MekaType.metaStrong) } ?: 0,
                        badge = w(c.badge, MekaType.micro) + (MekaSpace.xs * 2).roundToPx(),
                        room = constraints.maxWidth - (48.dp + MekaSpace.m).roundToPx(),
                        gap = MekaSpace.m.roundToPx(),
                    )
                }
            }
            // Found and fixing week 10, A11 (g13 8): open, the tiles say the date and the cancel-by day; the badge folds away.
            val badgeShown = RenewalBoardRules.badgeShown(c, open)
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MekaSpace.m),
            ) {
                Column(
                    Modifier.size(width = 48.dp, height = 52.dp).clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Text(c.month, style = MekaType.micro, color = Meka.colors.textTertiary)
                    Text(c.day, style = MekaType.metaStrong, color = Meka.colors.textPrimary)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                    Text(c.title, style = titleStyle, color = Meka.colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(c.sub, style = MekaType.caption, color = Meka.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (badgeUnder) AnimatedVisibility(badgeShown, enter = unfold(), exit = fold()) { Badge(c.badge, c.warn) }
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                    c.cost?.let { Text(it, style = MekaType.metaStrong, color = Meka.colors.textPrimary, maxLines = 1) }
                    if (!badgeUnder) AnimatedVisibility(badgeShown, enter = unfold(), exit = fold()) { Badge(c.badge, c.warn) }
                }
            }
        }
        AnimatedVisibility(open, enter = unfold(), exit = fold()) {
            Column(
                Modifier.fillMaxWidth().padding(start = MekaSpace.m, end = MekaSpace.m, bottom = MekaSpace.m),
                verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                    c.tiles.forEach { t ->
                        Column(Modifier.weight(1f).clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised).padding(MekaSpace.xs)) {
                            Text(t.label.uppercase(), style = MekaType.micro, color = if (t.warn) Meka.colors.textPrimary else Meka.colors.textTertiary, maxLines = 1)
                            Text(t.value, style = MekaType.metaStrong, color = listInk(t.warn && ListsGold.BADGE_IS_GOLD), maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.semantics { litGold = t.warn && ListsGold.BADGE_IS_GOLD })
                        }
                    }
                }
                c.item.notes?.let { Text(it, style = MekaType.itemMeta, color = Meka.colors.textSecondary) }
                c.item.fromEmail?.let { RenewalEmailBox(c.id, it, core, tap) }
                if (c.closed) {
                    CardButton(RenewalBoardRules.PUT_BACK, primary = true, Modifier.fillMaxWidth()) { leave { core.reopenRenewal(c.id) } }
                } else {
                    c.item.payLink?.let { link ->
                        CardButton(BillRules.payLabel(link), primary = false, Modifier.fillMaxWidth()) { tap(); runCatching { uri.openUri(link) } }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                        CardButton(c.item.doneLabel, primary = true, Modifier.weight(1f)) {
                            if (c.item.repeats == RenewalRepeat.NONE) leave { core.renewalDone(c.id) } else { tap(); act { core.renewalDone(c.id) } }
                        }
                        CardButton(c.item.stopLabel, primary = false, Modifier.weight(1f)) { leave { core.stopRenewal(c.id) } }
                        CardButton(RenewalBoardRules.EDIT, primary = false, Modifier.weight(1f)) { tap(); editing = true }
                    }
                }
            }
        }
    }
    if (editing && !c.closed) RenewalEditSheet(c.item, core, act, onDelete = { editing = false; leave { core.deleteRenewal(c.id) } }) { editing = false }
}

/** "in 12 days", or a cancel-by close in the strong ink (A15: it was gold on a gold tint). */
@Composable
private fun Badge(text: String, warn: Boolean) {
    val gold = warn && ListsGold.BADGE_IS_GOLD
    Text(
        text, style = MekaType.micro, color = if (warn) listInk(gold) else Meka.colors.textSecondary, maxLines = 1,
        modifier = Modifier.semantics { litGold = gold }.clip(RoundedCornerShape(MekaRadius.pill))
            .background(if (gold) Meka.colors.accent.copy(alpha = 0.16f) else Meka.colors.surfaceRaised)
            .padding(horizontal = MekaSpace.xs, vertical = MekaSpace.xxs),
    )
}

/** A card's button: its first ([primary]) filled in the strong ink, or in [gold] when it leads its sheet (Edit's Done). */
@Composable
private fun CardButton(label: String, primary: Boolean, modifier: Modifier, gold: Boolean = ListsGold.CARD_BUTTON_IS_GOLD, onClick: () -> Unit) {
    val ink = if (!primary) Meka.colors.textPrimary else if (gold) Meka.colors.onAccent else Meka.colors.background
    Text(
        label, style = MekaType.captionStrong, color = ink,
        textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis,
        modifier = modifier.clip(RoundedCornerShape(MekaRadius.m)).background(if (primary) listInk(gold) else Meka.colors.surfaceRaised)
            .clickable(role = Role.Button, onClick = onClick).semantics { litGold = primary && gold }.minTouch().padding(horizontal = MekaSpace.xs, vertical = MekaSpace.xs)
            .testTag("renewal-button-$label"),
    )
}

/**
 * Edit: a sheet that rises from the foot (spring; reduced motion: no rise) with a row per setting, each showing what it
 * is now; a tap opens that row's chips (or the date picker, or a field) in place. Done closes it; Delete takes it off
 * the radar.
 */
@Composable
private fun RenewalEditSheet(item: RenewalItem, core: MekaCore, act: (suspend () -> Unit) -> Unit, onDelete: () -> Unit, onClose: () -> Unit) {
    val reduced = Meka.reducedMotion
    val rise = remember { Animatable(if (reduced) 0f else 1f) }
    LaunchedEffect(Unit) { rise.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = 500f)) }
    var row by rememberSaveable(item.id) { mutableStateOf<RenewalEditKey?>(null) }
    var picking by rememberSaveable(item.id) { mutableStateOf(false) }
    var costError by rememberSaveable(item.id) { mutableStateOf<String?>(null) }
    var badLink by rememberSaveable(item.id) { mutableStateOf(false) }
    // The newest copy of the item, so each row says what it is now after a change.
    val lists by core.listsView.collectAsState()
    val now = lists.renewals.all.firstOrNull { it.id == item.id } ?: item
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val scrimTaps = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(Meka.colors.background.copy(alpha = 0.6f)).clickable(interactionSource = scrimTaps, indication = null, onClickLabel = "Close") { onClose() })
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(max = 640.dp)
                    .graphicsLayer { translationY = rise.value * size.height }
                    .clip(RoundedCornerShape(topStart = MekaRadius.l, topEnd = MekaRadius.l))
                    .background(Meka.colors.surface)
                    // A tap on the sheet itself stays on it (only the scrim closes it).
                    .pointerInput(Unit) { awaitEachGesture { awaitFirstDown(requireUnconsumed = false) } }
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = MekaSpace.gutter, vertical = MekaSpace.m)
                    .testTag("renewal-edit-sheet"),
                verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
            ) {
                Text("${RenewalBoardRules.EDIT} ${now.title}", style = MekaType.itemTitle, color = Meka.colors.textPrimary)
                core.renewalEditRows(now).forEach { r ->
                    Column {
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised)
                                .clickable(role = Role.Button) {
                                    if (r.key == RenewalEditKey.DUE) picking = true else row = if (row == r.key) null else r.key
                                }
                                .minTouch().padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs)
                                .testTag("renewal-edit-${r.key.name}"),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(r.label, style = MekaType.itemMeta, color = Meka.colors.textSecondary, modifier = Modifier.weight(1f))
                            Text("${r.value} ›", style = MekaType.metaStrong, color = Meka.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        AnimatedVisibility(row == r.key, enter = unfold(), exit = fold()) {
                            Column(Modifier.padding(top = MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                                when (r.key) {
                                    RenewalEditKey.REPEATS -> ChipLine { RenewalRules.REPEATS.forEach { rp -> ListChip(RenewalRules.repeatLabel(rp), now.repeats == rp) { act { core.setRenewalRepeat(now.id, rp) } } } }
                                    RenewalEditKey.REMIND -> ChipLine { RenewalRules.LEAD_CHOICES.forEach { c -> ListChip(c.label, c.days == now.leadDays) { c.days?.let { d -> act { core.setRenewalLead(now.id, d) } } } } }
                                    RenewalEditKey.CANCEL_BY -> ChipLine {
                                        val current = now.cancelByDay?.let { (now.dueDay - it).toInt() }
                                        RenewalRules.CANCEL_CHOICES.forEach { c -> ListChip(c.label, c.days == current) { act { core.setRenewalCancelBy(now.id, c.days) } } }
                                    }
                                    RenewalEditKey.KIND -> ChipLine { RenewalRules.KINDS.forEach { k -> ListChip(RenewalRules.kindLabel(k), k == now.kind) { act { core.setRenewalKind(now.id, k) } } } }
                                    RenewalEditKey.COST -> {
                                        Field("Cost, e.g. 9.99") { text ->
                                            costError = RenewalRules.costError(text)
                                            if (costError == null) act { core.setRenewalCost(now.id, text) }
                                        }
                                        costError?.let { Text(it, style = MekaType.caption, color = Meka.colors.critical) }
                                    }
                                    RenewalEditKey.PAY_LINK -> {
                                        Field("Pay link, e.g. octopus.energy") { text ->
                                            act { badLink = !core.setRenewalPayLink(now.id, text.take(SessionRules.MAX_LINK)) }
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(BillRules.linkLine(now, badLink), style = MekaType.caption, color = if (badLink) Meka.colors.critical else Meka.colors.textTertiary, modifier = Modifier.weight(1f))
                                            if (now.payLink != null) RemovePill("Remove the pay link", compact = true) { badLink = false; act { core.setRenewalPayLink(now.id, "") } }
                                        }
                                    }
                                    RenewalEditKey.DUE -> Unit
                                }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = MekaSpace.xs), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                    CardButton(RenewalBoardRules.SAVE, primary = true, Modifier.weight(1f), gold = ListsGold.EDIT_DONE_IS_GOLD) { onClose() }
                    Text(
                        RenewalBoardRules.DELETE, style = MekaType.captionStrong, color = Meka.colors.critical, textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised).clickable(role = Role.Button) { onDelete() }
                            .minTouch().padding(vertical = MekaSpace.xs).testTag("renewal-edit-delete"),
                    )
                }
            }
        }
    }
    if (picking) DayPickerDialog(now.dueDay, onPick = { d -> act { core.setRenewalDue(now.id, d) } }, onDismiss = { picking = false })
}

@Composable
private fun ChipLine(chips: @Composable () -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) { chips() }
}
