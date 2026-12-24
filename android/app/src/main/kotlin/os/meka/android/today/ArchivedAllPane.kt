package os.meka.android.today

import os.meka.android.ask.litGold
import os.meka.core.domain.TidiedSelectGold
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import os.meka.android.designsystem.FitChipRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.launch
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaPane
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.lists.fold
import os.meka.android.lists.unfold
import os.meka.android.notify.NotifyChoiceRowView
import os.meka.android.notify.NotifyChoiceSheetView
import os.meka.core.domain.ArchivedAllList
import os.meka.core.domain.ArchivedAllRules
import os.meka.core.domain.ArchivedEmailPreview
import os.meka.core.domain.MailTidiedAction
import os.meka.core.domain.MailTidiedBulkRules
import os.meka.core.facade.MekaCore

internal const val ARCHIVED_ALL_KINDS_TAG = "archived-all-kinds"
internal const val ARCHIVED_ALL_SENDERS_TAG = "archived-all-senders"
internal const val ARCHIVED_ALL_SELECT_TAG = "archived-all-select"
internal const val ARCHIVED_ALL_CONFIRM_TAG = "archived-all-confirm"
internal const val ARCHIVED_ALL_BAR_TAG = "archived-all-bar"
/** Each pick tick beside a row while selecting (walk-through 2026-12-13 A10). */
internal const val ARCHIVED_ALL_PICK_TAG = "archived-all-pick"
internal const val ARCHIVED_ALL_PAGER_TAG = "archived-all-pager"

/** Hosts All tidied mail over Needs you (or the command centre): it springs up as a pane and drops away on Close. */
@Composable
internal fun ArchivedAllHost(core: MekaCore, moves: DecisionMoves) {
    MekaPane(visible = moves.archivedAll.value) {
        ArchivedAllPane(core, moves.undoLine, moves.archivedAllKind.value,
            onClose = { moves.archivedAll.value = false; moves.archivedAllKind.value = null })
    }
}

/**
 * "Archived for you" shows which emails, slice 3: **All tidied mail** — every email Navilife tidied in the last 30 days,
 * newest first under its day, filtered by a "Showing" row (the last 30 days or one of today's kinds) and a "From" row
 * (All senders, or one sender), each opening its choice sheet (week 5, A17: they were chip rows cut at the cover's edge). Tap an email: its preview
 * unfolds under it as on the card (Put back, Always keep, Unsubscribe, Undo on the bar).
 *
 * Motion: the pane springs up (MekaPane); the summary cross-fades; a filter row opens its sheet (rising on the appear spring) and the chosen choice's dot blends to the accent with a tick
 * haptic when chosen; days and rows stagger in and move with the list's item motion as the filter changes; a preview
 * unfolds on the expand spring. Reduced motion: cross-fades.
 *
 * Tidied mail, slice 4 (bulk): **Select** turns a tap into picking (the shared tick draws in with a tick haptic; swipes
 * rest while picking), with a bar of "3 selected · Select all · Trash 3 · Put back 2"; on a chosen kind, **Trash all 38
 * promos** unfolds a confirm on the expand spring that says how many and that they go to Trash for 30 days. Each move
 * asks with one Undo on the bar for all of them.
 *
 * Slice 5: five emails a page under their days, with Needs you's pager ("6–10 of 38", the dots, ‹ ›) under them; a
 * page's rows move in with the list's item motion; Select all picks this page's ("Select all on this page") and a pick
 * on another page is kept and counted.
 */
@Composable
internal fun ArchivedAllPane(core: MekaCore, undo: (String, (suspend () -> Unit)?) -> Unit, startKind: String? = null, onClose: () -> Unit) {
    val haptics = rememberMekaHaptics()
    val scope = rememberCoroutineScope()
    val reduced = Meka.reducedMotion
    var sender by rememberSaveable { mutableStateOf<String?>(null) }
    // Meka 2026-11-18 23:34: a Needs you tile opens the list on today's emails of its kind; the chips change it.
    var kind by rememberSaveable(startKind) { mutableStateOf(startKind) }
    var openEmail by rememberSaveable { mutableStateOf<String?>(null) }
    // Slice 4: picking several, and the Trash all confirm.
    var selecting by rememberSaveable { mutableStateOf(false) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    var confirming by rememberSaveable { mutableStateOf(false) }
    // Slice 5: five a page with ‹ ›; a new filter starts on the first page.
    var page by rememberSaveable { mutableStateOf(0) }
    // Week 9, A12: the title's ⓘ, closed until asked.
    var infoOpen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(sender, kind) { selected = emptySet(); confirming = false; page = 0 }
    var list by remember { mutableStateOf<ArchivedAllList?>(null) }
    val tick by core.archivedTick.collectAsState()
    // A read cancelled by the next change (two ticks close together) or one that fails keeps the list shown: it used to
    // set it to null, which left the page blank under its title (ci run 49910076115).
    LaunchedEffect(sender, kind, tick) { runCatching { core.archivedAll(sender, kind) }.onSuccess { list = it } }
    val ask: (ArchivedEmailPreview, MailTidiedAction) -> Unit = { p, action ->
        haptics.light()
        scope.launch {
            val said = runCatching { core.askArchivedEmail(p.batchId, p.key, action.name) }.getOrNull() ?: return@launch
            undo(said) { runCatching { core.undoArchivedEmail(p.batchId, p.key, action.name) } }
        }
    }
    // Tidied mail, slice 3: swipe right = put back, left = Trash, with Undo on the bar.
    val swipe = rememberArchivedSwipe(core, undo)
    val l = list
    val paged = l?.let { ArchivedAllRules.paged(it, page) }
    // Every row of the list (a pick on another page still counts and moves) and this page's.
    val shown = paged?.all.orEmpty()
    val onPage = paged?.rows.orEmpty()
    val bulk: (List<String>, MailTidiedAction) -> Unit = { ids, action ->
        haptics.light()
        scope.launch {
            val said = runCatching { core.askArchivedEmails(ids, action.name, kind) }.getOrNull() ?: return@launch
            undo(said) { runCatching { core.undoArchivedEmails(ids, action.name) } }
        }
        selected = emptySet(); selecting = false; confirming = false
    }
    LazyColumn(
        Modifier.fillMaxSize().testTag("archived-all"),
        contentPadding = PaddingValues(MekaSpace.gutter),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        item(key = "close") {
            // Week 9 A15 (g02 3): Close is the strong ink, never one of the page's gold things (TidiedSelectGold).
            Text(ArchivedAllRules.CLOSE, style = MekaType.itemMeta,
                color = if (TidiedSelectGold.CLOSE_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary,
                modifier = Modifier.clickable(role = Role.Button) { haptics.tick(); onClose() }
                    .semantics { litGold = TidiedSelectGold.CLOSE_IS_GOLD }.minTouch())
        }
        item(key = "title") {
            // Found and fixing week 9, A12 (g02 6): the help was a paragraph under every list; it is the title's ⓘ now.
            os.meka.android.ask.LifePageHeader(
                ArchivedAllRules.TITLE, ArchivedAllRules.INFO, infoOpen,
                titleModifier = Modifier.appear(rememberAppearance(0)),
                onInfo = { haptics.tick(); infoOpen = !infoOpen }, onAdd = null,
            )
        }
        item(key = "summary") {
            Crossfade(l?.summary.orEmpty(), animationSpec = MekaMotion.appear(reduced), label = "archived-all-summary") { s ->
                Text(s, style = MekaType.body, color = Meka.colors.textSecondary,
                    modifier = Modifier.appear(rememberAppearance(1)).semantics { contentDescription = l?.spoken ?: s })
            }
        }
        // Week 5, A17: the kind and sender chip rows ran off the cover's edge; each is a row opening its sheet.
        l?.kindRow?.let { row ->
            item(key = "kinds") {
                var choosing by rememberSaveable { mutableStateOf(false) }
                NotifyChoiceRowView(row, Modifier.animateItem().padding(top = MekaSpace.xs).appear(rememberAppearance(2))
                    .testTag(ARCHIVED_ALL_KINDS_TAG)) { haptics.tick(); choosing = true }
                if (choosing) NotifyChoiceSheetView(
                    ArchivedAllRules.kindSheet(l),
                    onChoose = { name -> kind = ArchivedAllRules.kindNamed(name); sender = null; openEmail = null },
                    onClose = { choosing = false },
                )
            }
        }
        l?.senderRow?.let { row ->
            item(key = "senders") {
                var choosing by rememberSaveable { mutableStateOf(false) }
                NotifyChoiceRowView(row, Modifier.animateItem().padding(bottom = MekaSpace.xs).appear(rememberAppearance(2))
                    .testTag(ARCHIVED_ALL_SENDERS_TAG)) { haptics.tick(); choosing = true }
                if (choosing) NotifyChoiceSheetView(
                    ArchivedAllRules.senderSheet(l),
                    onChoose = { name -> sender = ArchivedAllRules.senderNamed(name); openEmail = null },
                    onClose = { choosing = false },
                )
            }
        }
        if (l != null && (MailTidiedBulkRules.selectable(shown).isNotEmpty() || l.trashAll != null)) {
            item(key = "bulk") {
                Column(Modifier.animateItem().fillMaxWidth().testTag(ARCHIVED_ALL_SELECT_TAG), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                        if (MailTidiedBulkRules.selectable(shown).isNotEmpty()) {
                            val label = if (selecting) MailTidiedBulkRules.DONE else MailTidiedBulkRules.SELECT
                            // Week 9 A15 (g02 3): Done (stop selecting) is the strong ink; Put back N is the one gold.
                            ArchivedPill(label, spoken = if (selecting) "Stop selecting" else "Select several emails", quiet = !selecting,
                                strong = selecting && !TidiedSelectGold.DONE_IS_GOLD, marked = selecting) {
                                haptics.tick(); selecting = !selecting; selected = emptySet(); confirming = false; openEmail = null
                            }
                        }
                        val all = l.trashAll
                        if (all != null && !selecting) {
                            ArchivedPill(all.label, spoken = all.spoken, critical = true) { haptics.tick(); confirming = !confirming }
                        }
                    }
                    AnimatedVisibility(selecting, enter = unfold(), exit = fold()) {
                        val bar = MailTidiedBulkRules.pageBar(shown, onPage, selected)
                        // A10: the actions' 48 dp touch already leaves room under them, so the card's foot adds only a little
                        // (it read as an empty band).
                        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surface)
                            .padding(start = MekaSpace.m, top = MekaSpace.m, end = MekaSpace.m, bottom = MekaSpace.xxs)) {
                            Text(bar.line, style = MekaType.body, color = Meka.colors.textPrimary,
                                modifier = Modifier.semantics { contentDescription = bar.spoken })
                            // Walk-through 2026-12-01, A3: on the closed Fold the third action slid off the card's edge as
                            // "Put ba"; the actions now give up side padding, then wrap, each one whole (FitChipRow).
                            FitChipRow(Modifier.fillMaxWidth().testTag(ARCHIVED_ALL_BAR_TAG)) {
                                ArchivedPill(bar.toggle, spoken = bar.toggle, quiet = true, fitted = true, marked = true) {
                                    haptics.tick(); selected = MailTidiedBulkRules.pageToggled(shown, onPage, selected)
                                }
                                bar.trash?.let { t ->
                                    ArchivedPill(t, spoken = "$t, to Trash", critical = true, fitted = true, marked = true) {
                                        bulk(shown.filter { it.id in selected && it.row.swipe?.left == MailTidiedAction.TRASH }.map { it.id }, MailTidiedAction.TRASH)
                                    }
                                }
                                bar.putBack?.let { b ->
                                    ArchivedPill(b, spoken = b, fitted = true, strong = !TidiedSelectGold.PUT_BACK_IS_GOLD, marked = true) {
                                        bulk(shown.filter { it.id in selected && it.row.swipe?.right == MailTidiedAction.PUT_BACK }.map { it.id }, MailTidiedAction.PUT_BACK)
                                    }
                                }
                            }
                        }
                    }
                    val all = l.trashAll
                    AnimatedVisibility(confirming && all != null && !selecting, enter = unfold(), exit = fold()) {
                        if (all != null) {
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surface)
                                .padding(MekaSpace.m).testTag(ARCHIVED_ALL_CONFIRM_TAG)) {
                                Text(all.confirmTitle, style = MekaType.itemTitle, color = Meka.colors.textPrimary)
                                Text(all.confirmBody, style = MekaType.itemMeta, color = Meka.colors.textSecondary)
                                Row(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                                    ArchivedPill(all.confirmButton, spoken = all.confirmButton, critical = true) { bulk(all.ids, MailTidiedAction.TRASH) }
                                    ArchivedPill(MailTidiedBulkRules.CANCEL, spoken = MailTidiedBulkRules.CANCEL, quiet = true) { haptics.tick(); confirming = false }
                                }
                            }
                        }
                    }
                }
            }
        }
        paged?.days?.forEachIndexed { di, d ->
            item(key = "day-${d.id}") {
                SectionLabel(d.label.uppercase(), Modifier.animateItem().padding(top = MekaSpace.m).appear(rememberAppearance(3 + di)))
            }
            items(d.rows, key = { r -> "row-${r.id}" }) { r ->
                val id = r.id
                Column(Modifier.animateItem().fillMaxWidth()) {
                    // Walk-through 2026-11-22, A22: "Oakfield Shoes · oakfield shoes.example · / Personal" ended a line on its
                    // dot and left "Personal" alone; the line breaks at a dot where it wraps.
                    os.meka.android.designsystem.DotListText("${r.from} · ${r.meta}", style = MekaType.itemMeta, color = Meka.colors.textTertiary,
                        glue = os.meka.core.domain.LoneWordGlue::kept, modifier = Modifier.testTag("tidied-from"))
                    val pickable = selecting && r.row.swipe?.any == true
                    if (pickable) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs), verticalAlignment = Alignment.CenterVertically) {
                            // Walk-through 2026-12-13, A10 (g1b 3): a picked row wears the tick every ticked thing wears, not a
                            // bare gold dot; the row beside it takes the tap and says "Selected".
                            // Week 9 A15 (g02 3): the tick fills with the strong ink, not gold, so five picks aren't five gold things.
                            os.meka.android.designsystem.TickRing(id in selected, Modifier.size(22.dp).testTag(ARCHIVED_ALL_PICK_TAG)
                                .semantics { litGold = TidiedSelectGold.TICK_IS_GOLD && id in selected }, gold = TidiedSelectGold.TICK_IS_GOLD)
                            Column(Modifier.weight(1f)) {
                                ArchivedEmailRowView(r.row, spokenAs = (if (id in selected) "Selected. " else "Not selected. ") + r.spoken.removeSuffix(". Opens its preview")) {
                                    haptics.tick(); selected = if (id in selected) selected - id else selected + id
                                }
                            }
                        }
                    } else {
                        ArchivedEmailRowView(r.row, spokenAs = r.spoken, onSwipe = if (selecting) null else ({ a: MailTidiedAction -> swipe(r.row, a) })) {
                            if (!selecting) { haptics.tick(); openEmail = if (openEmail == id) null else id }
                        }
                    }
                    AnimatedVisibility(openEmail == id && !selecting, enter = unfold(), exit = fold()) {
                        ArchivedEmailPreviewPanel(r.row, tick, core, ask)
                    }
                }
            }
        }
        if (paged != null && paged.page.pages > 1) {
            item(key = "pager") {
                Box(Modifier.animateItem().fillMaxWidth().padding(top = MekaSpace.xs).testTag(ARCHIVED_ALL_PAGER_TAG)) {
                    NeedsYouPager(paged.page, { p -> haptics.tick(); page = p; openEmail = null })
                }
            }
        }
        val tail = if (l == null) emptyList() else listOfNotNull(l.more, l.countsOnly, l.empty?.takeIf { l.days.isEmpty() && l.countsOnly == null })
        tail.forEach { line ->
            item(key = "line-$line") {
                Text(line, style = MekaType.itemMeta, color = Meka.colors.textTertiary,
                    modifier = Modifier.animateItem().padding(top = MekaSpace.m))
            }
        }
    }
}
