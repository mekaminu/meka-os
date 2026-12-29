package os.meka.android.ask

import os.meka.android.designsystem.RemovePill
import os.meka.android.designsystem.UndoPill
import os.meka.android.designsystem.lightCardEdge

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import os.meka.android.designsystem.FoldChevron
import os.meka.android.designsystem.LightInk
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MoreButton
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.TickRing
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.minTouchSquare
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.lists.Field
import os.meka.core.domain.TripBesideRules
import os.meka.core.domain.TripGroupDone
import os.meka.core.domain.TripGroupRules
import os.meka.core.domain.TripLeaveSaved
import os.meka.core.domain.TripList
import os.meka.core.domain.TripListAdded
import os.meka.core.domain.TripListCopied
import os.meka.core.domain.TripListGroup
import os.meka.core.domain.TripListRemoved
import os.meka.core.domain.TripListRow
import os.meka.core.domain.TripListRules
import os.meka.core.domain.TripProgress
import os.meka.core.domain.TripPageGold
import os.meka.core.domain.TripRules
import os.meka.core.domain.TripSuggestAdded
import os.meka.core.domain.TripSuggestRules
import os.meka.core.domain.TripSuggestion
import os.meka.core.domain.TripTemplateSaved
import os.meka.core.domain.TripWho
import os.meka.core.facade.MekaCore

/**
 * Trips → a trip → Lists (trip lists, slice 1; mockup `docs/design/trip/trip-lists.dc.html`): the trip's dates and days
 * to go, two thin bars (Bought n of N, Packed n of N), the three lists as tabs (To buy · To pack · Before we leave), one
 * add field ("buy sun cream" → To buy, "pack 2 chargers" → To pack × 2, else the open tab; the tab follows where it
 * went), Everyone / Me / Kids on To pack, and each list's groups with a count ("1 of 3", "All done"), folding on a tap.
 * A tick shows in the same frame (the core's write runs after; the rule for every tap); ticked items sink to the foot of
 * their group and fade. A long press removes an item, with Undo for a few seconds. Synced with the Mac.
 *
 * Motion: the header and bars stagger in; the bars fill on the appear spring; the tab content cross-fades; rows move
 * with the list's item motion (a tick sinks the row), the ring draws its check (TickRing) and the title fades and
 * strikes; groups fold on the expand spring with the chevron turning; the line under the field cross-fades (refused lit
 * in the accent). Haptics: light on a tick and an add, a tick on a tab, a filter, a fold or a remove. Reduced motion:
 * cross-fades only, the bars set at once.
 *
 * Slice 2d: a tap on the header (or "Add who's going and when you leave" on a new trip) opens who's going (Me, his
 * partner, the kids: chips lit at once, written after) and Leave home at ("06:30"); the dates line then counts the
 * people and the countdown says when he leaves. Walk-through week 5, A17: the two are the header's sheet (the header a
 * card row ending in ›), rising over a fading scrim on the expand spring (a cross-fade when reduced), not an open
 * editor on the page; under the saved time the sheet says what it does rather than the time again.
 *
 * Slice 2e: "Save as a template for next time" at the foot (a dashed outline, as the mockup; "Update the Lisbon template" once
 * saved); a new trip's empty lists offer saved templates first, then the last trip; a long press forgets a template.
 * The offers fold away on the expand spring once one is used; the saved line fades in and out.
 *
 * Slice 3b: **Obi's suggestions** above the add field, one card per tab (the core's [TripSuggestion]): Obi's line, the
 * chips (a tap adds that one), Add all and Not now. Nothing is added without a tap. A tapped chip leaves in the same
 * frame (the card's height follows on the expand spring), the card folds away once empty or put away, and "Added 3
 * things to To pack" fades in with Undo. Light haptic on an add, a tick on Not now. Reduced motion: fades only.
 *
 * Editing slice 4a (Meka 2026-10-26): **the groups are his**. ⋯ on a row (or a long press) opens its sheet: name, how
 * many, whose, the group as chips (New group… makes one) and Remove; ⋯ on a group's head opens Rename, Move up, Move
 * down and Delete group (its things go to Other, with Undo); "+ Group" at the foot adds one. Every change shows in the
 * same frame ([TripGroupEdits], the core's [TripGroupRules.preview]) and is written after. A thing that matched no group
 * offers "Put it in:" chips under the field for a few seconds. Motion: the sheet and the menus open on the expand spring
 * (fades when reduced), rows move to their new group with the list's item motion; haptics: a tick on a menu, light on a
 * change, reject on a refusal.
 *
 * Slice 4b, **drag**: press and hold a thing, then drag it onto another group (a tick when it lifts and on each group it
 * passes, that group's head lit in the accent, light on the drop; it moves in the same frame and is written after);
 * press and hold a group's head and drag it up or down to reorder the groups. Near the list's top or foot the list
 * scrolls. Holding without moving still opens the thing's sheet (or the group's menu). Reduced motion: the lifted row
 * still follows the finger (it is the gesture), the lit head fades instead of easing.
 *
 * Beside its mockup (2026-10-30, [TripBesideRules]): Bought and Packed are two small cards; the chips, buttons and
 * filters are slim pills inside their 48 dp targets; the add field ends on a gold Add; each group is a card (its name in
 * title case, a faint line between rows), drawn piece by piece across the list's items ([tripCard]).
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun TripListsPane(core: MekaCore, tripId: String, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val haptics = rememberMekaHaptics()
    val reduced = Meka.reducedMotion
    val all by core.tripListsView.collectAsState()
    val v = all.firstOrNull { it.tripId == tripId }
    var tab by rememberSaveable { mutableStateOf(TripList.PACK) }
    var who by rememberSaveable { mutableStateOf(TripWho.EVERYONE) }
    var said by remember { mutableStateOf<TripListAdded?>(null) }
    var removed by remember { mutableStateOf<TripListRemoved?>(null) }
    // Slice 2b: what "Start from last trip" copied, with Undo for a few seconds; [copying] hides the card at once.
    var copied by remember { mutableStateOf<TripListCopied?>(null) }
    var copying by remember { mutableStateOf(false) }
    // Slice 2e: what "Save as a template for next time" said, for a few seconds.
    var templateSaid by remember { mutableStateOf<TripTemplateSaved?>(null) }
    // Slice 3b: chips this screen has added or put away, hidden at once until the view agrees; what adding said.
    val suggestGone = remember { mutableStateMapOf<String, Boolean>() }
    var suggestSaid by remember { mutableStateOf<TripSuggestAdded?>(null) }
    LaunchedEffect(suggestSaid) { if (suggestSaid != null) { delay(TripRules.UNDO_MS); suggestSaid = null } }
    // The tap's result in the next frame: what this screen ticked, until the view says the same.
    val pending = remember { mutableStateMapOf<String, Boolean>() }
    val folded = remember { mutableStateMapOf<String, Boolean>() }
    // Editing slice 4a: the overlays drawn before the core's writes come back, the open sheet and group menu, what a group
    // change said (Undo for a deleted group), and the "Put it in:" chips after an add that matched no group.
    val edits = rememberTripGroupEdits()
    // Slice 4b: drag, the list (for scrolling near its edges) and its bounds on screen.
    val drag = remember { TripDrag() }
    val listState = rememberLazyListState()
    var listTop by remember { mutableFloatStateOf(0f) }
    var listBottom by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val slopPx = with(density) { TripGroupRules.DRAG_SLOP_DP.dp.toPx() }
    val edgePx = with(density) { TripGroupRules.EDGE_DP.dp.toPx() }
    LaunchedEffect(drag.active) {
        while (drag.active) {
            val y = drag.fingerY
            val step = when {
                !drag.moved || listBottom <= listTop -> 0f
                y < listTop + edgePx -> -edgePx / 4
                y > listBottom - edgePx -> edgePx / 4
                else -> 0f
            }
            if (step != 0f) drag.scrolled += listState.scrollBy(step)
            delay(16L)
        }
    }
    var sheetFor by remember { mutableStateOf<String?>(null) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    var groupSaid by remember { mutableStateOf<TripGroupDone?>(null) }
    var askFor by remember { mutableStateOf<TripListAdded?>(null) }
    LaunchedEffect(groupSaid) { if (groupSaid != null) { delay(TripRules.UNDO_MS); groupSaid = null } }
    LaunchedEffect(askFor) { if (askFor != null) { delay(TripGroupRules.ASK_MS); askFor = null } }
    // Slice 2d: the who's-going editor, its chips lit at once (until the view agrees), and what the leave time said.
    var editing by rememberSaveable { mutableStateOf(false) }
    val goingPending = remember { mutableStateMapOf<String, Boolean>() }
    var leaveSaid by remember { mutableStateOf<TripLeaveSaved?>(null) }
    LaunchedEffect(v?.going) {
        val shown = v?.going.orEmpty().associate { it.wire to it.on }
        goingPending.keys.toList().forEach { w -> if (shown[w] == goingPending[w]) goingPending.remove(w) }
    }
    BackHandler(onBack = onBack)
    LaunchedEffect(v?.suggestions) {
        val offered = v?.suggestions.orEmpty().flatMap { c -> c.chips.map { it.key } }.toSet()
        suggestGone.keys.toList().forEach { k -> if (k !in offered) suggestGone.remove(k) }
    }
    LaunchedEffect(v) {
        edits.viewChanged()
        val shown = v?.tabs.orEmpty().flatMap { t -> t.groups.flatMap { it.rows } }.associate { it.id to it.done }
        pending.keys.toList().forEach { id -> if (shown[id] == null || shown[id] == pending[id]) pending.remove(id) }
    }
    LaunchedEffect(removed) { if (removed != null) { delay(TripRules.UNDO_MS); removed = null } }
    LaunchedEffect(copied) { if (copied != null) { delay(TripRules.UNDO_MS); copied = null } }
    LaunchedEffect(templateSaid) { if (templateSaid != null) { delay(TripRules.UNDO_MS); templateSaid = null } }
    // Once the view has the copy (no offer any more), the card's own hiding is no longer needed.
    LaunchedEffect(v?.startFrom) { if (v?.startFrom == null) copying = false }
    val tick: (TripListRow, Boolean) -> Unit = { row, done ->
        haptics.light()
        pending[row.id] = done
        scope.launch { if (runCatching { core.tickTripItem(row.id, done) }.isFailure) pending.remove(row.id) }
    }
    val remove: (TripListRow) -> Unit = { row ->
        haptics.tick()
        scope.launch { runCatching { core.removeTripItem(row.id) }.getOrNull()?.let { removed = it } }
    }
    val saidColor by animateColorAsState(
        if (said?.refused == true) tripWarning() else Meka.colors.textSecondary, MekaMotion.appear(reduced), label = "trip-list-said",
    )

    Box(Modifier.fillMaxSize()) {
    LazyColumn(
        Modifier.fillMaxSize().testTag("trip-lists")
            .onGloballyPositioned { val b = it.boundsInRoot(); listTop = b.top; listBottom = b.bottom },
        state = listState,
        contentPadding = PaddingValues(MekaSpace.gutter),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        item(key = "back") {
            // Week 9, A15 (g19 7): the strong ink, as every page's Close ([TripPageGold.CLOSE_IS_GOLD]).
            PageClose(onBack, Modifier.semantics { contentDescription = "Back to Trips" }.testTag(TRIP_BACK_TAG), label = "‹ Trips")
        }
        if (v == null) {
            item(key = "gone") { Text(TripListRules.GONE, style = MekaType.body, color = Meka.colors.textSecondary) }
            return@LazyColumn
        }
        item(key = "head") {
            // A17 (g6a 9): the header is a card row whose › opens who's going and the leave time in a sheet.
            Row(
                Modifier.fillMaxWidth().appear(rememberAppearance(0))
                    // No rounded clip: the countdown sits flush in its bottom-left corner and lost its first glyph
                    // (walk-through 2026-11-02 A1); the press shows across the head.
                    .clickable(role = Role.Button, onClickLabel = TripListRules.EDIT) { haptics.tick(); editing = true }
                    .semantics(mergeDescendants = true) {}
                    .testTag("trip-head"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                    Text(v.title, style = MekaType.nowTitle, color = Meka.colors.textPrimary)
                    Crossfade(v.dates, animationSpec = MekaMotion.appear(reduced), label = "trip-dates") { Text(it, style = MekaType.caption, color = Meka.colors.textSecondary) }
                    Crossfade(v.countdown, animationSpec = MekaMotion.appear(reduced), label = "trip-countdown") {
                        Text(it, style = MekaType.captionStrong, color = if (v.countdownLit) tripInk(TripPageGold.COUNTDOWN_IS_GOLD) else Meka.colors.textSecondary)
                    }
                    if (v.needsSetUp) {
                        // Walk-through 2026-12-01 A16: in the page's ink; the add field's Add is Trip lists' one gold button.
                        Text(TripListRules.SET_UP, style = MekaType.itemMeta, color = Meka.colors.textPrimary,
                            modifier = Modifier.semantics { goldAction = false }.minTouch().testTag("trip-set-up"))
                    }
                }
                Text("›", style = MekaType.body, color = Meka.colors.textTertiary, modifier = Modifier.padding(start = MekaSpace.xs))
            }
        }
        item(key = "bars") {
            Row(Modifier.fillMaxWidth().padding(top = MekaSpace.xs).appear(rememberAppearance(1)), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                ProgressBar(v.bought, Modifier.weight(1f))
                ProgressBar(v.packed, Modifier.weight(1f))
            }
        }
        item(key = "tabs") {
            Row(
                Modifier.fillMaxWidth().padding(top = MekaSpace.xs).clip(RoundedCornerShape(MekaRadius.pill)).lightCardEdge(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.surface)
                    .padding(MekaSpace.xxs).appear(rememberAppearance(2)),
            ) {
                for (t in v.tabs) {
                    val on = t.list == tab
                    val bg by animateColorAsState(if (on) Meka.colors.surfaceRaised else Meka.colors.surface, MekaMotion.appear(reduced), label = "trip-tab")
                    // Walk-through 2026-11-02, A14: "Before we leave" sat against its pill's edge in an equal third; each
                    // tab now takes room by its label's length, so the long one has its margin.
                    Box(
                        Modifier.weight(TripTabWidths.weight(t.label)).clip(RoundedCornerShape(MekaRadius.pill)).background(bg)
                            .clickable(role = Role.Tab) { if (!on) { haptics.tick(); tab = t.list; said = null } }
                            .semantics { contentDescription = t.label + if (t.left > 0) ", ${t.left} to go" else ""; if (on) stateDescription = "Selected" }
                            .minTouch().testTag("trip-tab-${t.list.wire}"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(t.label, style = MekaType.captionStrong, color = if (on) tripInk(TripPageGold.TAB_IS_GOLD) else Meka.colors.textSecondary,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = MekaSpace.xs))
                    }
                }
            }
        }
        item(key = "suggest") {
            val card = v.suggestion(tab)
            val chips = card?.chips.orEmpty().filter { suggestGone[it.key] != true }
            Column(Modifier.animateContentSize(MekaMotion.expand(reduced))) {
                AnimatedVisibility(
                    visible = chips.isNotEmpty(),
                    enter = if (reduced) fadeIn() else fadeIn() + expandVertically(),
                    exit = if (reduced) fadeOut() else fadeOut() + shrinkVertically(),
                ) {
                    if (card != null) SuggestCard(card, chips.map { it.key }.toSet(),
                        onAdd = { keys ->
                            haptics.light()
                            keys.forEach { suggestGone[it] = true }
                            scope.launch {
                                val r = runCatching { core.addTripSuggestions(tripId, card.list, keys.toList()) }.getOrNull()
                                if (r == null || r.refused) { haptics.reject(); keys.forEach { suggestGone.remove(it) } }
                                suggestSaid = r
                            }
                        },
                        onNotNow = { keys ->
                            haptics.tick()
                            keys.forEach { suggestGone[it] = true }
                            scope.launch { if (runCatching { core.dismissTripSuggestions(tripId, keys.toList()) }.isFailure) keys.forEach { suggestGone.remove(it) } }
                        })
                }
                AnimatedVisibility(visible = suggestSaid != null, enter = fadeIn(), exit = fadeOut()) {
                    suggestSaid?.let { r ->
                        Row(Modifier.fillMaxWidth().padding(top = MekaSpace.xs), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                            os.meka.android.designsystem.ToastText(r.line, style = MekaType.caption, color = if (r.refused) tripWarning() else Meka.colors.textSecondary,
                                modifier = Modifier.weight(1f), textModifier = Modifier.testTag("trip-suggest-said"))
                            if (!r.refused) {
                                UndoPill(Modifier.testTag("trip-suggest-undo").semantics { litGold = TripPageGold.UNDO_IS_GOLD }, "Undo: ${r.line}", ink = tripInk(TripPageGold.UNDO_IS_GOLD)) {
                                    haptics.light(); suggestSaid = null
                                    scope.launch { runCatching { core.undoTripListsCopy(r.token) }; suggestGone.clear() }
                                }
                            }
                        }
                    }
                }
            }
        }
        item(key = "field") {
            Column(Modifier.padding(top = MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                TripAddField(v.tab(tab).hint, description = TripListRules.ADD_DESCRIPTION) { text ->
                    scope.launch {
                        val r = runCatching { core.addTripItem(tripId, text, tab) }.getOrNull()
                        if (r?.refused == false) { haptics.light(); tab = r.list } else haptics.reject()
                        said = r
                        askFor = r?.takeIf { it.askGroups.isNotEmpty() && it.id != null }
                    }
                }
                Crossfade(said?.line ?: TripListRules.ADD_NOTE, animationSpec = MekaMotion.appear(reduced), label = "trip-list-added") { line ->
                    Text(line, style = MekaType.caption, color = if (said != null) saidColor else Meka.colors.textTertiary)
                }
                // Editing slice 4a: it matched no group, so the groups to put it in, for a few seconds.
                AnimatedVisibility(
                    visible = askFor != null,
                    enter = if (reduced) fadeIn() else fadeIn() + expandVertically(),
                    exit = if (reduced) fadeOut() else fadeOut() + shrinkVertically(),
                ) {
                    askFor?.let { a ->
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
                            modifier = Modifier.testTag("trip-ask-group")) {
                            Text(TripGroupRules.PUT_IN, style = MekaType.caption, color = Meka.colors.textSecondary)
                            for (name in a.askGroups) TripPill(name, tag = "trip-ask-$name", description = "Put it in $name") {
                                haptics.light(); askFor = null
                                val id = a.id ?: return@TripPill
                                edits.run(scope, { edits.moves[id] = name }) { core.moveTripItem(id, name)?.refused == false }
                            }
                        }
                    }
                }
                AnimatedVisibility(
                    visible = groupSaid != null,
                    enter = if (reduced) fadeIn() else fadeIn() + expandVertically(),
                    exit = if (reduced) fadeOut() else fadeOut() + shrinkVertically(),
                ) {
                    groupSaid?.let { r ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                            os.meka.android.designsystem.ToastText(r.line, style = MekaType.caption, color = if (r.refused) tripWarning() else Meka.colors.textSecondary,
                                modifier = Modifier.weight(1f), textModifier = Modifier.testTag("trip-group-said"))
                            if (r.token.isNotEmpty()) {
                                UndoPill(Modifier.testTag("trip-group-undo").semantics { litGold = TripPageGold.UNDO_IS_GOLD }, "Undo: ${r.line}", ink = tripInk(TripPageGold.UNDO_IS_GOLD)) {
                                    haptics.light(); groupSaid = null
                                    scope.launch { runCatching { core.undoTripGroupDelete(tripId, r.token) } }
                                }
                            }
                        }
                    }
                }
                // Slice 2e: every way to start empty lists: saved templates (newest first), then the last trip.
                for (from in v.startOptions) {
                    AnimatedVisibility(
                        visible = !copying,
                        enter = if (reduced) fadeIn() else fadeIn() + expandVertically(),
                        exit = if (reduced) fadeOut() else fadeOut() + shrinkVertically(),
                    ) {
                        val tpl = from.templateId
                        Column(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).lightCardEdge(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surface)
                                .combinedClickable(
                                    role = Role.Button,
                                    onClick = {
                                        haptics.light(); copying = true
                                        scope.launch {
                                            val r = runCatching {
                                                if (tpl != null) core.startTripFromTemplate(tpl, tripId) else core.copyTripLists(from.sourceTripId, tripId)
                                            }.getOrNull()
                                            copied = r
                                            if (r == null || r.refused) { haptics.reject(); copying = false }
                                        }
                                    },
                                    onLongClick = if (tpl == null) null else ({
                                        haptics.tick()
                                        scope.launch { runCatching { core.forgetTripTemplate(tpl) } }
                                    }),
                                    onLongClickLabel = if (tpl == null) null else TripListRules.FORGET_TEMPLATE,
                                )
                                .semantics(mergeDescendants = true) { contentDescription = from.spoken }
                                .minTouch().padding(MekaSpace.m).testTag(if (tpl == null) "trip-start-from" else "trip-start-template"),
                            verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
                        ) {
                            // Walk-through 2026-12-01 A16: "Start from …" in the page's ink, not a second gold beside Add.
                            Text(from.line, style = MekaType.itemMeta, color = Meka.colors.textPrimary)
                            Text(from.sub, style = MekaType.caption, color = Meka.colors.textSecondary)
                        }
                    }
                }
                AnimatedVisibility(
                    visible = copied != null,
                    enter = if (reduced) fadeIn() else fadeIn() + expandVertically(),
                    exit = if (reduced) fadeOut() else fadeOut() + shrinkVertically(),
                ) {
                    copied?.let { c ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                            os.meka.android.designsystem.ToastText(c.line, style = MekaType.caption, color = if (c.refused) tripWarning() else Meka.colors.textSecondary, modifier = Modifier.weight(1f))
                            if (!c.refused) {
                                UndoPill(Modifier.testTag("trip-copy-undo").semantics { litGold = TripPageGold.UNDO_IS_GOLD }, "Undo: ${c.line}", ink = tripInk(TripPageGold.UNDO_IS_GOLD)) {
                                    haptics.light(); copied = null; copying = false
                                    scope.launch { runCatching { core.undoTripListsCopy(c.token) } }
                                }
                            }
                        }
                    }
                }
                AnimatedVisibility(
                    visible = removed != null,
                    enter = if (reduced) fadeIn() else fadeIn() + expandVertically(),
                    exit = if (reduced) fadeOut() else fadeOut() + shrinkVertically(),
                ) {
                    removed?.let { r ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                            os.meka.android.designsystem.ToastText(r.line, style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.weight(1f))
                            UndoPill(Modifier.semantics { litGold = TripPageGold.UNDO_IS_GOLD }, spoken = "Undo: ${r.line}", ink = tripInk(TripPageGold.UNDO_IS_GOLD)) {
                                haptics.light(); removed = null
                                scope.launch { runCatching { core.undoTripItemRemoval(r.token) } }
                            }
                        }
                    }
                }
            }
        }
        // Week 7 A11: the filters follow who's going (Everyone, Me, his partner by name, Kids), core TripListRules.whoFilters.
        val whoShown = if (who in v.whoFilters) who else TripWho.EVERYONE
        if (tab == TripList.PACK) {
            item(key = "who") {
                Row(Modifier.animateItem(), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                    for (w in v.whoFilters) {
                        val on = w == whoShown
                        // Walk-through 2026-12-01 A16: the picked filter is filled in the page's ink, not gold.
                        Text(
                            v.whoLabel(w), style = MekaType.caption, color = if (on) Meka.colors.background else Meka.colors.textPrimary,
                            modifier = Modifier
                                .clickable(role = Role.Tab) { haptics.tick(); who = w }
                                .semantics { if (on) stateDescription = "Selected"; goldAction = false }
                                .slimPill(if (on) Meka.colors.textPrimary else Meka.colors.surface, edge = !on)
                                .testTag("trip-who-${w.name}"),
                        )
                    }
                }
            }
        }
        val groups = edits.apply(v.groups(tab, whoShown), tab)
        // Every group a thing can go to (the sheet's chips), as drawn now, Other last.
        val allGroups = edits.apply(v.tab(tab).groups, tab).map { it.name }.let { if (TripListRules.ADDED in it) it else it + TripListRules.ADDED }
        val editable = groups.filter { it.editable }.map { it.name }
        val order = groups.map { it.name }
        // Slice 4b: the group under a dragged thing, a tick each time it changes.
        val dragStep: (Float) -> Unit = { dy ->
            drag.offsetY += dy
            if (!drag.moved && kotlin.math.abs(drag.offsetY) > slopPx) {
                drag.moved = true; sheetFor = null; menuFor = null
            }
            if (drag.moved) {
                val t = if (drag.item != null) drag.groupUnder(order) else null
                if (t != null && t != drag.target) { drag.target = t; haptics.tick() }
            }
        }
        val moveGroup: (TripListGroup, Int) -> Unit = { g, delta ->
            val now = edits.apply(v.tab(tab).groups, tab).filter { it.editable }.map { it.name }
            val at = now.indexOf(g.name)
            if (at >= 0 && at + delta in now.indices) {
                haptics.light()
                val next = now.toMutableList().also { val x = it.removeAt(at); it.add(at + delta, x) }
                edits.run(scope, { edits.order = next }) { core.setTripGroupOrder(tripId, tab, next) }
            }
        }
        if (groups.isEmpty()) {
            item(key = "empty-${tab.wire}") {
                Text(v.tab(tab).empty, style = MekaType.caption, color = Meka.colors.textTertiary,
                    modifier = Modifier.animateItem().padding(top = MekaSpace.m))
            }
        }
        for (g in groups) {
            val open = folded[g.key] != true
            // Beside its mockup: the group is one card drawn across its head, menu, rows and sheet.
            val shownRows = if (open) g.rows.sortedBy { pending[it.id] ?: it.done } else emptyList()
            val pieces = TripBesideRules.pieces(open, shownRows.map { it.id }, menuFor == g.key && g.editable, sheetFor)
            item(key = "group-${g.key}") {
                DisposableEffect(g.name) { onDispose { drag.heads.remove(g.name) } }
                var top by remember { mutableFloatStateOf(0f) }
                val dragging = drag.head == g.name && drag.moved
                val lit = drag.item != null && drag.moved && drag.target == g.name && drag.target != drag.from
                val headDrag = if (!g.editable) Modifier else Modifier.tripDraggable(
                    "head-${g.name}",
                    onStart = { y -> haptics.tick(); drag.start(null, g.name, g.name, top + y) },
                    onMove = dragStep,
                    onEnd = { dropped ->
                        if (dropped && drag.moved) {
                            val middles = editable.mapNotNull { n -> drag.heads[n]?.let { n to it.center.y } }.toMap()
                            val next = TripGroupRules.reorder(editable, g.name, middles, drag.fingerY)
                            if (next != editable) {
                                haptics.light()
                                edits.run(scope, { edits.order = next }) { core.setTripGroupOrder(tripId, tab, next) }
                            }
                        }
                        drag.reset()
                    },
                )
                GroupHead(
                    g, open, pending,
                    Modifier.animateItem()
                        .onGloballyPositioned { val b = it.boundsInRoot(); top = b.top; if (!dragging) drag.heads[g.name] = b }
                        .graphicsLayer { if (dragging) { translationY = drag.offsetY + drag.scrolled; shadowElevation = 8f } }
                        .tripCard(TripBesideRules.pieceOf(TripBesideRules.HEAD, pieces))
                        .then(headDrag),
                    lit = lit,
                    onMenu = if (g.editable) ({ haptics.tick(); menuFor = if (menuFor == g.key) null else g.key }) else null,
                ) {
                    haptics.tick(); folded[g.key] = open
                }
            }
            if (menuFor == g.key && g.editable) {
                item(key = "group-menu-${g.key}") {
                    Column(Modifier.animateItem().tripCard(TripBesideRules.pieceOf(TripBesideRules.MENU, pieces))) {
                        TripGroupMenu(
                            g, first = editable.firstOrNull() == g.name, last = editable.lastOrNull() == g.name,
                            onRename = { typed ->
                                val name = TripGroupRules.tidy(typed)
                                if (name == null) { haptics.reject(); return@TripGroupMenu }
                                haptics.light(); menuFor = null
                                edits.run(scope, { edits.renames[g.name] = name }) {
                                    val r = core.renameTripGroup(tripId, tab, g.name, typed)
                                    if (r.refused) { haptics.reject(); groupSaid = r }
                                    !r.refused
                                }
                            },
                            onMove = { moveGroup(g, it) },
                            onDelete = {
                                haptics.light(); menuFor = null
                                edits.run(scope, { edits.deleted[g.name] = true }) {
                                    val r = core.deleteTripGroup(tripId, tab, g.name)
                                    groupSaid = r
                                    !r.refused
                                }
                            },
                        )
                    }
                }
            }
            if (open) {
                // A row ticked here sinks at once (a stable sort keeps the rest in their order).
                for (row in shownRows) {
                    item(key = "item-${row.id}") {
                        var top by remember { mutableFloatStateOf(0f) }
                        val lifted = drag.item == row.id && drag.moved
                        ItemRow(
                            row, pending[row.id] ?: row.done,
                            Modifier.animateItem()
                                .onGloballyPositioned { top = it.positionInRoot().y }
                                .graphicsLayer { if (lifted) { translationY = drag.offsetY + drag.scrolled; shadowElevation = 8f; alpha = 0.92f } }
                                .tripCard(TripBesideRules.pieceOf(row.id, pieces))
                                .tripDraggable(
                                    "item-${row.id}-${g.name}",
                                    onStart = { y -> haptics.tick(); drag.start(row.id, null, g.name, top + y) },
                                    onMove = dragStep,
                                    onEnd = { dropped ->
                                        val to = drag.target
                                        if (dropped && drag.moved && to != null && to != g.name) {
                                            haptics.light()
                                            edits.run(scope, { edits.moves[row.id] = to }) { core.moveTripItem(row.id, to)?.refused == false }
                                        }
                                        drag.reset()
                                    },
                                ),
                            onTick = { tick(row, it) },
                            onOpen = { haptics.tick(); sheetFor = if (sheetFor == row.id) null else row.id },
                        )
                    }
                    if (sheetFor == row.id) {
                        item(key = "sheet-${row.id}") {
                            val qty = row.qty.removePrefix("× ").toIntOrNull() ?: 1
                            Column(Modifier.animateItem().tripCard(TripBesideRules.pieceOf(TripBesideRules.SHEET + row.id, pieces))) {
                                TripItemSheet(
                                    row, tab, g.name, allGroups, qty,
                                    whos = v.whoChoices(row.who).map { it to v.whoLabel(it) },
                                    onName = { typed ->
                                        haptics.light()
                                        val name = typed.trim().replaceFirstChar { it.uppercaseChar() }
                                        edits.run(scope, { edits.rows[row.id] = row.copy(text = name) }) { core.editTripItem(row.id, typed, null, null)?.refused == false }
                                    },
                                    onQty = { n ->
                                        haptics.tick()
                                        edits.run(scope, { edits.rows[row.id] = row.copy(qty = TripListRules.qtyLabel(n)) }) { core.editTripItem(row.id, null, n, null)?.refused == false }
                                    },
                                    onWho = { w ->
                                        haptics.tick()
                                        edits.run(scope, { edits.rows[row.id] = row.copy(sub = v.whoLabel(w), who = w) }) { core.editTripItem(row.id, null, null, w)?.refused == false }
                                    },
                                    onGroup = { typed ->
                                        val name = TripGroupRules.tidy(typed)
                                        if (name == null) { haptics.reject(); return@TripItemSheet }
                                        haptics.light()
                                        edits.run(scope, { edits.moves[row.id] = allGroups.firstOrNull { it.equals(name, ignoreCase = true) } ?: name }) {
                                            core.moveTripItem(row.id, typed)?.refused == false
                                        }
                                    },
                                    onRemove = { sheetFor = null; remove(row) },
                                    onDone = { haptics.tick(); sheetFor = null },
                                )
                            }
                        }
                    }
                }
            }
        }
        // Editing slice 4a: "+ Group" under the groups.
        item(key = "add-group-${tab.wire}") {
            Column(Modifier.animateItem()) {
                TripAddGroup { typed ->
                    val name = TripGroupRules.tidy(typed)
                    if (name == null || allGroups.any { it.equals(name, ignoreCase = true) }) {
                        haptics.reject(); groupSaid = TripGroupDone(if (name == null) TripGroupRules.NOT_READ else TripGroupRules.exists(name), refused = true)
                        return@TripAddGroup
                    }
                    haptics.light()
                    edits.run(scope, { edits.added += name }) {
                        val r = core.addTripGroup(tripId, tab, typed)
                        if (r.refused) groupSaid = r
                        !r.refused
                    }
                }
            }
        }
        // Slice 2e: "Save as a template for next time" (or "Update the Lisbon template"), a dashed button at the foot.
        v.saveTemplate?.let { save ->
            item(key = "save-template") {
                Column(Modifier.animateItem().padding(top = MekaSpace.l), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                    val dash = Meka.colors.hairline
                    Box(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m))
                            .drawBehind {
                                drawRoundRect(
                                    dash, cornerRadius = CornerRadius(MekaRadius.m.toPx()),
                                    style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
                                )
                            }
                            .clickable(role = Role.Button) {
                                scope.launch {
                                    val r = runCatching { core.saveTripTemplate(tripId) }.getOrNull()
                                    if (r?.refused == false) haptics.light() else haptics.reject()
                                    templateSaid = r
                                }
                            }
                            .semantics { contentDescription = save }
                            .minTouch().testTag("trip-save-template"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(save, style = MekaType.itemMeta, color = tripInk(TripPageGold.SAVE_IS_GOLD))
                    }
                    AnimatedVisibility(visible = templateSaid != null, enter = fadeIn(), exit = fadeOut()) {
                        templateSaid?.let { r ->
                            Text(r.line, style = MekaType.caption, color = if (r.refused) tripWarning() else Meka.colors.textSecondary,
                                modifier = Modifier.fillMaxWidth().testTag("trip-template-said"))
                        }
                    }
                }
            }
        }
        // Found and fixing week 9, A12 (g19 10): no footer; "Ticked items stay ticked on the Fold and the Mac" said
        // what syncing always does.
    }
    // Walk-through week 5, A17 (g6a 9): who's going and the leave time were an open chip row and an open box unfolded on
    // the page under the header; they are now the header's sheet, rising over the page (LifeSheet), so the page keeps
    // only the header's own line ("2 people · leave home 06:30 Wednesday").
    LifeSheet(editing && v != null, TripListRules.EDIT, TRIP_GOING_SHEET_TAG, closeIsGold = TripPageGold.SHEET_CLOSE_IS_GOLD, onClose = { editing = false; leaveSaid = null }) {
        if (v != null) Column(Modifier.fillMaxWidth().testTag("trip-going"), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            Text(TripListRules.GOING_LABEL, style = MekaType.sectionLabel, color = Meka.colors.textTertiary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                for (c in v.going) {
                    val on = goingPending[c.wire] ?: c.on
                    // Week 9, A15 (g19 7): a person going is filled in the strong ink, as the picked whose filter, not gold.
                    val goingGold = TripPageGold.GOING_IS_GOLD
                    val bg by animateColorAsState(if (on) tripInk(goingGold) else Meka.colors.surfaceRaised, MekaMotion.appear(reduced), label = "trip-going-chip")
                    Text(
                        c.label, style = MekaType.caption, color = if (on) (if (goingGold) Meka.colors.onAccent else Meka.colors.background) else Meka.colors.textPrimary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill)).background(bg)
                            .clickable(role = Role.Checkbox) {
                                haptics.light()
                                goingPending[c.wire] = !on
                                scope.launch { if (runCatching { core.setTripGoing(tripId, c.wire, !on) }.isFailure) goingPending.remove(c.wire) }
                            }
                            .semantics { contentDescription = c.label; stateDescription = if (on) "Going" else "Not going"; litGold = on && goingGold }
                            .minTouch().padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs).testTag("trip-going-${c.wire}"),
                    )
                }
            }
            Text(TripListRules.LEAVE_LABEL, style = MekaType.sectionLabel, color = Meka.colors.textTertiary, modifier = Modifier.padding(top = MekaSpace.xs))
            // The saved time is the field's own text, drawn like typing, never the hint's grey (walk-through A13).
            var leaveText by remember(tripId, v.leave) { mutableStateOf(v.leave) }
            Field(
                TripListRules.LEAVE_HINT, Modifier.testTag("trip-leave-field"), value = leaveText, onValue = { leaveText = it },
                description = TripListRules.LEAVE_DESCRIPTION, keep = true,
            ) { text ->
                scope.launch {
                    val r = runCatching { core.setTripLeave(tripId, text) }.getOrNull()
                    if (r?.refused == false) haptics.light() else haptics.reject()
                    leaveSaid = r
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                Crossfade(leaveSaid, animationSpec = MekaMotion.appear(reduced), label = "trip-leave-said", modifier = Modifier.weight(1f)) { r ->
                    Text(r?.line ?: TripListRules.leaveCaption(v.leave), style = MekaType.caption,
                        color = if (r?.refused == true) tripWarning() else if (r == null && v.leave.isEmpty()) Meka.colors.textTertiary else Meka.colors.textSecondary,
                        modifier = Modifier.testTag("trip-leave-caption"))
                }
                if (v.leave.isNotEmpty()) {
                    RemovePill("Clear the leave time", label = "Clear", compact = true) {
                        haptics.tick()
                        scope.launch { leaveSaid = runCatching { core.setTripLeave(tripId, "") }.getOrNull() }
                    }
                }
            }
        }
    }
    }
}

/** The tag the screen tests find the header's who's-going sheet by. */
internal const val TRIP_GOING_SHEET_TAG = "trip-going-sheet"

/**
 * Slice 3b: Obi's card for one tab: a small brass orb and his line, the chips (only [keys] still showing; a tap adds
 * that one), then Add all and Not now.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SuggestCard(card: TripSuggestion, keys: Set<String>, onAdd: (Set<String>) -> Unit, onNotNow: (Set<String>) -> Unit) {
    val accent = Meka.colors.accent
    Column(
        Modifier.fillMaxWidth().padding(top = MekaSpace.xs).clip(RoundedCornerShape(MekaRadius.m))
            // Week 10, A9 (g21 5): the card's edge is the hairline, not a faint gold ring ([TripPageGold.SUGGEST_RING_IS_GOLD]).
            .background(Meka.colors.surface)
            .border(1.dp, if (TripPageGold.SUGGEST_RING_IS_GOLD) accent.copy(alpha = 0.28f) else Meka.colors.hairline, RoundedCornerShape(MekaRadius.m))
            .padding(MekaSpace.m).testTag("trip-suggest-${card.list.wire}"),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs), verticalAlignment = Alignment.Top,
            modifier = Modifier.semantics(mergeDescendants = true) { contentDescription = "${TripSuggestRules.TITLE}. ${card.lead}" }) {
            Box(Modifier.size(18.dp).clip(RoundedCornerShape(MekaRadius.pill))
                .background(Brush.radialGradient(listOf(accent.copy(alpha = 0.95f), accent.copy(alpha = 0.35f)))))
            Text(card.lead, style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.weight(1f))
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            for (c in card.chips) {
                if (c.key !in keys) continue
                Text(
                    // Walk-through 2026-12-01 A16: Obi's chips in the page's ink.
                    c.label, style = MekaType.caption, color = Meka.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clickable(role = Role.Button, onClickLabel = "Add") { onAdd(setOf(c.key)) }
                        .semantics { contentDescription = "Add ${c.spoken}" }
                        .testTag("trip-suggest-chip-${c.key}").slimPill(Meka.colors.surfaceRaised),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            // Walk-through 2026-12-01 A16: Obi's offer is outlined; the add field's Add is the page's one gold fill. Week 9,
            // A15 (g19 7): its ring and words are the strong ink, not gold ([TripPageGold.OUTLINE_IS_GOLD]).
            val outlined = TripPageGold.outlined(TripSuggestRules.ADD_ALL)
            val ring = tripInk(TripPageGold.OUTLINE_IS_GOLD)
            Text(TripSuggestRules.ADD_ALL, style = MekaType.captionStrong, color = if (outlined) ring else Meka.colors.onAccent,
                modifier = Modifier.clickable(role = Role.Button) { onAdd(keys) }
                    .semantics { goldAction = !outlined; litGold = TripPageGold.OUTLINE_IS_GOLD }
                    .testTag("trip-suggest-add-all").outlinedPill(if (outlined) ring else accent, filled = !outlined))
            Text(TripSuggestRules.NOT_NOW, style = MekaType.captionStrong, color = Meka.colors.textPrimary,
                modifier = Modifier.clickable(role = Role.Button) { onNotNow(keys) }
                    .testTag("trip-suggest-not-now").slimPill(Meka.colors.surfaceRaised))
        }
    }
}

/** A small card: "Bought" · "3 of 9" over a thin bar filling to its share (beside its mockup, 2026-10-30). */
@Composable
private fun ProgressBar(p: TripProgress, modifier: Modifier) {
    val reduced = Meka.reducedMotion
    val fill by animateFloatAsState(p.fraction, MekaMotion.appear(reduced), label = "trip-bar")
    Column(
        modifier.clip(RoundedCornerShape(MekaRadius.m)).lightCardEdge(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surface)
            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs)
            .semantics(mergeDescendants = true) { contentDescription = "${p.label}: ${p.line}" },
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        // Walk-through 2026-11-02, A14: "Bought Nothing yet" ran together in a narrow card; a gap keeps the two apart,
        // and the count is one line that never wraps under the label.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            Text(p.label, style = MekaType.caption, color = Meka.colors.textSecondary, maxLines = 1, modifier = Modifier.weight(1f))
            Text(p.line, style = MekaType.caption, color = Meka.colors.textSecondary, maxLines = 1, softWrap = false)
        }
        // A19: "Nothing yet" keeps the track's space (the two cards stay one height) but draws no empty track.
        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(MekaRadius.pill))
            .background(if (p.showsTrack) Meka.colors.hairline else Color.Transparent).testTag("trip-bar-${p.label}-${p.showsTrack}")) {
            if (p.showsTrack) Box(Modifier.fillMaxHeight().fillMaxWidth(fill).clip(RoundedCornerShape(MekaRadius.pill)).background(tripInk(TripPageGold.BAR_IS_GOLD)))
        }
    }
}

/** A group's head: its name, its count ("1 of 3", "All done" in green) and a chevron; a tap folds it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GroupHead(
    g: TripListGroup, open: Boolean, pending: Map<String, Boolean>, modifier: Modifier, lit: Boolean = false,
    onMenu: (() -> Unit)? = null, onToggle: () -> Unit,
) {
    val reduced = Meka.reducedMotion
    val done = g.rows.count { pending[it.id] ?: it.done }
    val allDone = g.rows.isNotEmpty() && done == g.rows.size
    val count = if (g.rows.isEmpty()) TripGroupRules.EMPTY else if (allDone) "All done" else "$done of ${g.rows.size}"
    // Slice 4b: the drop target under a dragged thing.
    val glow by animateColorAsState(if (lit) Meka.colors.accent.copy(alpha = 0.18f) else Meka.colors.accent.copy(alpha = 0f), MekaMotion.appear(reduced), label = "trip-group-lit")
    Row(
        // Week 10, A2 (g21 1): no rounded clip here. On the cover Documents' note wraps to two lines, so the head grows past
        // its 48 dp and its words sat flush in the clip's corners: "Documents" lost its top and "all" its first letter.
        // The drop glow keeps its rounded shape as a background instead.
        modifier.fillMaxWidth().background(glow, RoundedCornerShape(MekaRadius.m))
            .combinedClickable(role = Role.Button, onClick = onToggle, onLongClick = onMenu, onLongClickLabel = if (onMenu != null) "Change the group" else null)
            .semantics(mergeDescendants = true) {
                contentDescription = "${g.name}, $count, " + (if (g.note.isNotEmpty()) "${g.note}, " else "") + if (open) "tap to fold" else "tap to open"
                if (lit) stateDescription = "Drop here"
            }
            .minTouch(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        // Walk-through 2026-12-20 A4: To pack's Documents says the Vault's count for the trip under its name, as Trips does.
        Column(Modifier.weight(1f)) {
            Text(g.name, style = MekaType.metaStrong, color = Meka.colors.textPrimary)
            if (g.note.isNotEmpty()) {
                Text(g.note, style = MekaType.caption, color = Meka.colors.textTertiary, modifier = Modifier.testTag("trip-group-note-${g.name}"))
            }
        }
        Text(count, style = MekaType.caption, color = if (allDone) Meka.colors.success else Meka.colors.textSecondary)
        FoldChevron(open, Meka.colors.textSecondary)
        if (onMenu != null) {
            MoreButton("Change the group ${g.name}", Meka.colors.textSecondary, "trip-group-more-${g.name}", onClick = onMenu)
        }
    }
}

/** One item: the ring (22 dp in a 48 dp target), its name (struck and faded once ticked), whose, and "× 5". */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ItemRow(row: TripListRow, done: Boolean, modifier: Modifier, onTick: (Boolean) -> Unit, onOpen: () -> Unit) {
    val reduced = Meka.reducedMotion
    val fade by animateFloatAsState(if (done) 0.5f else 1f, MekaMotion.appear(reduced), label = "trip-item-fade")
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m))
            .combinedClickable(role = Role.Checkbox, onClick = { onTick(!done) }, onLongClick = onOpen, onLongClickLabel = "Change")
            .semantics(mergeDescendants = true) {
                contentDescription = row.spoken.removeSuffix(", ticked")
                stateDescription = if (done) "Ticked" else "Not ticked"
            }
            .minTouch().testTag("trip-item-${row.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        TickRing(done, Modifier.size(22.dp))
        Column(Modifier.weight(1f).alpha(fade)) {
            Text(row.text, style = MekaType.taskTitle, color = Meka.colors.textPrimary,
                textDecoration = if (done) TextDecoration.LineThrough else null, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (row.sub.isNotEmpty()) Text(row.sub, style = MekaType.caption, color = Meka.colors.textTertiary)
        }
        if (row.qty.isNotEmpty()) Text(row.qty, style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.alpha(fade))
        MoreButton("Change ${row.text}", Meka.colors.textSecondary, "trip-item-more-${row.id}", onClick = onOpen)
    }
}

/**
 * Beside its mockup: one piece of a group's card. The card's colour is drawn behind the item, running through half the
 * list's gap above and below so the pieces join into one card; the head rounds the top, the last piece the bottom, and
 * every row but the head has a faint line on top. The card's top gap and its inside (16 dp either side) come here too.
 */
internal fun Modifier.tripCard(piece: TripBesideRules.Piece): Modifier = composed {
    val fill = Meka.colors.surface
    val line = Meka.colors.hairline
    // Walk-through 2026-11-22, A22 (finding 13): the card is the surface on Light's off-white page, so in Light each
    // piece draws its slice of the cards' 1 dp track edge (none in Dark), through the same rect as its fill.
    val edgeInk = LightInk.cardEdge(Meka.colors, Meka.theme.isDark)
    val radius = MekaRadius.m
    val inset = TripBesideRules.CARD_PAD_DP.dp
    val half = MekaSpace.xs / 2
    this
        .padding(top = if (piece.roundTop) MekaSpace.xs else 0.dp)
        .drawBehind {
            val r = radius.toPx()
            val top = if (piece.roundTop) 0f else -half.toPx()
            val bottom = if (piece.roundBottom) size.height else size.height + half.toPx()
            val shape = RoundRect(
                Rect(0f, top, size.width, bottom),
                topLeft = if (piece.roundTop) CornerRadius(r) else CornerRadius.Zero,
                topRight = if (piece.roundTop) CornerRadius(r) else CornerRadius.Zero,
                bottomRight = if (piece.roundBottom) CornerRadius(r) else CornerRadius.Zero,
                bottomLeft = if (piece.roundBottom) CornerRadius(r) else CornerRadius.Zero,
            )
            drawPath(Path().apply { addRoundRect(shape) }, fill)
            if (edgeInk != null) {
                drawPath(tripEdgePath(size.width, top, bottom, r, piece.roundTop, piece.roundBottom, 1.dp.toPx()), edgeInk, style = Stroke(1.dp.toPx()))
            }
            if (piece.lineOnTop) {
                val y = top
                drawLine(line, Offset(inset.toPx(), y), Offset(size.width - inset.toPx(), y), strokeWidth = 1.dp.toPx())
            }
        }
        .padding(horizontal = MekaSpace.m)
        .padding(bottom = if (piece.roundBottom) MekaSpace.xxs else 0.dp)
}

/**
 * The Light edge's slice for one Trip lists card piece (see [tripCard]): a stroke [w] wide drawn on its middle, inside
 * the piece's fill from [top] to [bottom]; the sides run its whole height, the top rounds when [roundTop], the bottom
 * when [roundBottom], so the pieces' slices join into one card's edge.
 */
internal fun tripEdgePath(width: Float, top: Float, bottom: Float, radius: Float, roundTop: Boolean, roundBottom: Boolean, w: Float): Path {
    val h = w / 2f
    val rr = (radius - h).coerceAtLeast(0f)
    val right = width - h
    val t = top + h
    val b = bottom - h
    return Path().apply {
        if (roundTop) {
            moveTo(h, t + rr)
            arcTo(Rect(h, t, h + 2 * rr, t + 2 * rr), 180f, 90f, false)
            lineTo(right - rr, t)
            arcTo(Rect(right - 2 * rr, t, right, t + 2 * rr), 270f, 90f, false)
        } else {
            moveTo(right, top)
        }
        lineTo(right, if (roundBottom) b - rr else bottom)
        if (roundBottom) {
            arcTo(Rect(right - 2 * rr, b - 2 * rr, right, b), 0f, 90f, false)
            lineTo(h + rr, b)
            arcTo(Rect(h, b - 2 * rr, h + 2 * rr, b), 90f, 90f, false)
        } else {
            moveTo(h, bottom)
        }
        lineTo(h, if (roundTop) t + rr else top)
    }
}

/** Beside its mockup: a slim pill ([TripBesideRules.PILL_DP] drawn) centred in its 48 dp touch target. Put it last. */
internal fun Modifier.slimPill(color: Color, edge: Boolean = false): Modifier = composed {
    val shape = RoundedCornerShape(MekaRadius.pill)
    minTouch().clip(shape).background(color).let { if (edge) it.lightCardEdge(shape) else it }
        .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs)
}

/** Walk-through 2026-12-01 A16: a slim pill outlined in [color] (or filled with it when [filled]). */
private fun Modifier.outlinedPill(color: Color, filled: Boolean): Modifier = composed {
    val shape = RoundedCornerShape(MekaRadius.pill)
    minTouch().clip(shape).background(if (filled) color else Meka.colors.surface).border(1.dp, color, shape)
        .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs)
}

/** Beside its mockup: the add field as one pill ending on a gold Add (Done on the keyboard adds too). */
@Composable
private fun TripAddField(hint: String, description: String, onDone: (String) -> Unit) {
    var text by rememberSaveable(hint) { mutableStateOf("") }
    val submit = { if (text.isNotBlank()) { onDone(text); text = "" } }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.pill)).lightCardEdge(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.surface)
            .padding(start = MekaSpace.m, end = MekaSpace.xxs).testTag("trip-add-field"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        Box(Modifier.weight(1f)) {
            if (text.isEmpty()) Text(hint, style = MekaType.itemMeta, color = Meka.colors.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                textStyle = MekaType.itemMeta.copy(color = Meka.colors.textPrimary),
                cursorBrush = SolidColor(Meka.colors.accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = description },
            )
        }
        Text(
            TripBesideRules.ADD, style = MekaType.captionStrong, color = Meka.colors.onAccent,
            modifier = Modifier.clickable(role = Role.Button) { submit() }
                .semantics { contentDescription = TripBesideRules.ADD_DESCRIPTION; goldAction = TripPageGold.gold(TripBesideRules.ADD) }
                .testTag("trip-add").slimPill(Meka.colors.accent),
        )
    }
}

/** The trip's tab row: each tab's share of the row, its label's length plus a margin's worth (walk-through A14). */
internal object TripTabWidths {
    /** A margin's worth of characters either side, so short labels still get a fair pill. */
    const val PAD = 6f
    fun weight(label: String): Float = label.length + PAD
}

/** Week 9, A15 (g19 7): the accent where [TripPageGold] says gold, else the page's strong ink. */
@Composable
private fun tripInk(gold: Boolean): Color = if (gold) Meka.colors.accent else Meka.colors.textPrimary

/** A refused line: the calendar's amber ([TripPageGold.WARNING_IS_GOLD]), as Kids' and Study's. */
@Composable
private fun tripWarning(): Color = if (TripPageGold.WARNING_IS_GOLD) Meka.colors.accent else Meka.colors.calendar3

/** The tag the screen tests find "‹ Trips" by. */
internal const val TRIP_BACK_TAG = "trip-back"
