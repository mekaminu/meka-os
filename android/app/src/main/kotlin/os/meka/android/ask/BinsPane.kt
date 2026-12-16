package os.meka.android.ask

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.designsystem.sharedTitleInPane
import os.meka.android.lists.Field
import os.meka.android.shell.MoreItem
import os.meka.android.shell.SharedMotion
import os.meka.android.work.SettingChip
import os.meka.core.domain.BinAdded
import os.meka.core.domain.BinCouncilRules
import os.meka.core.domain.BinRules
import os.meka.core.domain.BinsGold
import os.meka.core.domain.BinsPageRules
import os.meka.core.domain.LifePageRules
import os.meka.core.domain.LocalClock
import os.meka.core.facade.MekaCore

/** The pane's own list, for the hand tests' bounded scrolls (quality gate (3)). */
const val BINS_LIST_TAG = "bins-list"
const val BINS_ROW_SHEET_TAG = "bins-row-sheet"
const val BINS_ALL_SHEET_TAG = "bins-all-sheet"

/**
 * Ask → Life → Bins in the page shape (every page under Ask in one shape, slice 5; approved 2026-11-11,
 * `docs/design/look/LifePage.dc.html`): the title with its ⓘ, one gold + Add (A bin · A one-off, each a field in the
 * sheet: "Food caddy every Tuesday", "Black bin Tue fortnightly from 13 Oct", "No black bin 29 Dec"; The council's
 * dates opens Android's file picker for the bin calendar (.ics) downloaded from the council's bin-day page, read here,
 * nothing sent), three numbers (the next collection, the bins, the one-offs to come), then Your bins (soonest first,
 * brass for tonight's), One-offs and Reminder and dates. A bin's row opens its sheet (pattern, next collection,
 * Remove); a one-off's its Remove (the collection goes on its usual day again); Reminder its times (17:00 to 21:00,
 * synced so the Mac reminds at the same time); Council's dates Use the council's dates / Use my own days. The evening
 * before, Today says "Black bin and food caddy out tonight" and a heads-up comes at the reminder's time.
 *
 * Motion: the title travels in from Ask's tile (shared title); the header, summary, tiles and cards appear in turn;
 * cards move with the list's item motion; the ⓘ's words unfold and the sheets rise on the expand spring
 * (LifePageParts); the added line cross-fades over the summary (a refused line blends to amber, in the sheet, its words
 * staying in the field to fix); an add gives a light haptic (a tick when refused), Remove and a time a tick. Reduced
 * motion: cross-fades.
 *
 * Week 8, A15 (core [BinsGold]): the help is all behind the title's ⓘ, none open in a sheet. + Add is the page's one gold
 * thing and Use the council's dates the Council's dates sheet's; Close, the reminder's time and Remove are in ink.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BinsPane(core: MekaCore, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val haptics = rememberMekaHaptics()
    val reduced = Meka.reducedMotion
    val v by core.binsView.collectAsState()
    val page = remember(v) { core.binsPage(v) }
    var infoOpen by remember { mutableStateOf(false) }
    var addOpen by remember { mutableStateOf(false) }
    var addChosen by remember { mutableStateOf<String?>(null) }
    var allOpen by remember { mutableStateOf(false) }
    var rowKey by remember { mutableStateOf<String?>(null) }
    var said by remember { mutableStateOf<BinAdded?>(null) }
    // What + Add's field holds (kept after a refusal, to fix).
    var addText by remember { mutableStateOf("") }
    val context = LocalContext.current
    val pickCalendar = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { s ->
                        s.readBytes().takeIf { it.size <= BinCouncilRules.MAX_CHARS * 2 }?.decodeToString()
                    }
                }.getOrNull()
            }
            val r = if (text == null) BinAdded(BinCouncilRules.TOO_BIG, refused = true)
            else runCatching { core.useCouncilBins(text) }.getOrNull()?.let { BinAdded(it.line, it.refused) }
            if (r?.refused == false) haptics.light() else haptics.tick()
            said = r
        }
    }
    fun openCouncilPicker() = pickCalendar.launch(arrayOf("text/calendar", "text/x-vcalendar", "application/ics", "application/octet-stream", "text/plain"))
    val saidColor by animateColorAsState(
        if (said?.refused == true) binsWarning() else Meka.colors.textSecondary, MekaMotion.appear(reduced), label = "bins-said",
    )

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().testTag(BINS_LIST_TAG),
            contentPadding = PaddingValues(MekaSpace.gutter),
            verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
        ) {
            item(key = "close") {
                Text("Close", style = MekaType.itemMeta, color = binsInk(BinsGold.CLOSE_IS_GOLD),
                    modifier = Modifier.clickable(role = Role.Button) { onClose() }.minTouch().semantics { litGold = BinsGold.CLOSE_IS_GOLD })
            }
            item(key = "title") {
                LifePageHeader(
                    page.title, page.info, infoOpen,
                    titleModifier = Modifier.sharedTitleInPane(SharedMotion.paneKey(MoreItem.BINS)).appear(rememberAppearance(0)),
                    emptyCardAdds = BinsPageRules.blank(v),
                    onInfo = { haptics.tick(); infoOpen = !infoOpen },
                    onAdd = { haptics.tick(); addChosen = null; said = null; addOpen = true },
                )
            }
            item(key = "summary") {
                // The last thing done (added, a one-off, the council's dates) cross-fades over the next collection.
                if (BinsPageRules.blank(v)) {
                    // Walk-through 2026-11-22 A15: no bins says it once, in one raised card with its one button.
                    Column(Modifier.appear(rememberAppearance(1)), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                        LifeEmptyCard(BinsPageRules.EMPTY_LINE, BinsPageRules.ADD_FIRST) {
                            haptics.tick(); addChosen = BinsPageRules.ADD_BIN; said = null; addOpen = true
                        }
                        // A council file that couldn't be read, or Use my own days, says so here while no sheet is open.
                        said?.takeIf { !addOpen && rowKey == null }?.let {
                            Text(LifePageRules.shown(it.line), style = MekaType.caption, color = saidColor,
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                        }
                    }
                } else {
                    // Week 7 A15: the tiles are the numbers, said once; only what an add did says itself here.
                    // Week 8, A15: a council file that couldn't be read says so here too (the picker has closed the sheet).
                    val line = said?.takeIf { !addOpen && (!it.refused || rowKey == null) }?.line ?: BinsPageRules.headerLine(v)
                    Crossfade(line, animationSpec = MekaMotion.appear(reduced), label = "bins-summary") { s ->
                        s?.let {
                            Text(LifePageRules.shown(it), style = MekaType.caption, color = saidColor,
                                modifier = Modifier.appear(rememberAppearance(1)).semantics { liveRegion = LiveRegionMode.Polite })
                        }
                    }
                }
            }
            if (page.tiles.isNotEmpty()) {
                item(key = "tiles") { LifeNumberTiles(page.tiles, Modifier.appear(rememberAppearance(2))) }
            }
            page.cards.forEachIndexed { i, c ->
                item(key = "card-${c.key}") {
                    LifePageCard(
                        c, Modifier.animateItem().appear(rememberAppearance(3 + i)),
                        onMore = { haptics.tick(); allOpen = true },
                        onRow = { r -> haptics.tick(); said = null; rowKey = r.key },
                    )
                }
            }
        }
        // + Add: a bin or a one-off typed once, or the council's own calendar file.
        // Closed on a line turned away: the refusal goes with the sheet.
        fun closeAdd() { addOpen = false; if (said?.refused == true) said = null }
        LifeSheet(addOpen, page.addTitle, LIFE_ADD_SHEET_TAG, closeIsGold = BinsGold.CLOSE_IS_GOLD, onClose = { closeAdd() }) {
            AddChoiceRows(page.addChoices, addChosen, chosenIsGold = BinsGold.CHOICE_IS_GOLD) { c ->
                haptics.tick(); said = null
                if (BinsPageRules.takesText(c.key)) addChosen = c.key
                else { addOpen = false; openCouncilPicker() }
            }
            addChosen?.let { choice ->
                Field(BinsPageRules.hint(choice), value = addText, onValue = { addText = it }, description = BinRules.ADD_DESCRIPTION, keep = true) { text ->
                    scope.launch {
                        val r = runCatching { core.addBin(text) }.getOrNull()
                        if (r?.refused == false) { haptics.light(); said = r; addText = ""; addOpen = false }
                        else { haptics.tick(); said = r ?: BinAdded(BinRules.NOT_READ, true) }
                    }
                }
                said?.takeIf { it.refused }?.let { Text(LifePageRules.shown(it.line), style = MekaType.caption, color = saidColor) }
            }
        }
        // See all: every bin, a tap opens its sheet.
        LifeSheet(allOpen, BinsPageRules.YOURS, BINS_ALL_SHEET_TAG, closeIsGold = BinsGold.CLOSE_IS_GOLD, onClose = { allOpen = false }) {
            v.rows.forEach { r ->
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m))
                        .clickable(role = Role.Button) { haptics.tick(); allOpen = false; rowKey = BinsPageRules.binKey(r.id) }
                        .semantics(mergeDescendants = true) { contentDescription = r.spoken }
                        .minTouch().padding(vertical = MekaSpace.xs),
                ) {
                    Text(r.name, style = MekaType.body, color = Meka.colors.textPrimary)
                    Text(r.line, style = MekaType.caption, color = Meka.colors.textSecondary)
                }
            }
        }
        // A row's sheet: a bin, a one-off, the reminder's times or the council's dates.
        val key = rowKey
        val bin = key?.let { BinsPageRules.bin(v, it) }
        val oneOff = key?.let { BinsPageRules.oneOff(v, it) }
        val sheetTitle = when {
            bin != null -> bin.name
            oneOff != null -> oneOff.name
            key == BinsPageRules.KEY_REMIND -> BinsPageRules.REMINDER
            key == BinsPageRules.KEY_COUNCIL -> BinsPageRules.COUNCIL
            else -> BinsPageRules.TITLE
        }
        val sheetOpen = bin != null || oneOff != null || key == BinsPageRules.KEY_REMIND || key == BinsPageRules.KEY_COUNCIL
        LifeSheet(sheetOpen, sheetTitle, BINS_ROW_SHEET_TAG, closeIsGold = BinsGold.CLOSE_IS_GOLD, onClose = { rowKey = null }) {
            when {
                bin != null -> {
                    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = bin.spoken },
                        verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                        Text(bin.line, style = MekaType.caption, color = Meka.colors.textSecondary)
                        bin.note?.let { Text(LifePageRules.shown(it), style = MekaType.body, color = Meka.colors.textPrimary) }
                    }
                    RemoveLink("Remove ${bin.name}") {
                        haptics.tick(); rowKey = null
                        scope.launch { runCatching { core.removeBin(bin.id) } }
                    }
                }
                oneOff != null -> {
                    Text(oneOff.line, style = MekaType.caption, color = Meka.colors.textSecondary)
                    RemoveLink("Remove the one-off for ${oneOff.name}, ${oneOff.line}") {
                        haptics.tick(); rowKey = null
                        scope.launch { runCatching { core.removeBinMove(oneOff.id) } }
                    }
                }
                key == BinsPageRules.KEY_REMIND -> {
                    // Three a row: the closed Fold's width held four and left 21:00 alone (slice 36's shots).
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
                        maxItemsInEachRow = REMIND_PER_ROW) {
                        v.remindChoices.forEach { m ->
                            val label = LocalClock.formatMinute(m)
                            SettingChip(label, m == v.remindMinute, "Bins reminder at $label", gold = BinsGold.PICK_IS_GOLD) {
                                haptics.tick()
                                scope.launch {
                                    runCatching { core.setBinReminder(m) }.getOrNull()?.let { said = BinAdded(it, refused = false) }
                                }
                            }
                        }
                    }
                    Crossfade(v.remindLine, animationSpec = MekaMotion.appear(reduced), label = "bins-remind") { line ->
                        Text(line, style = MekaType.caption, color = Meka.colors.textSecondary)
                    }
                }
                key == BinsPageRules.KEY_COUNCIL -> {
                    // What the bins go by; how it works is behind the page's ⓘ (week 8, A15).
                    Text(LifePageRules.shown(BinsPageRules.councilStatus(v)), style = MekaType.caption, color = Meka.colors.textSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                        BinsPill(BinsPageRules.councilAction(v), "${BinsPageRules.USE_COUNCIL}: pick the bin calendar file from your council", BinsGold.councilIsGold(v)) {
                            haptics.tick(); rowKey = null
                            openCouncilPicker()
                        }
                        if (v.councilLine != null) {
                            BinsPill(BinsPageRules.USE_OWN, "Use the bin days you typed instead of the council's", gold = false) {
                                haptics.tick()
                                scope.launch {
                                    runCatching { core.useTypedBins() }.getOrNull()?.let { said = BinAdded(it.line, it.refused) }
                                }
                            }
                        }
                    }
                    said?.let { Text(LifePageRules.shown(it.line), style = MekaType.caption, color = saidColor) }
                }
            }
        }
    }
}

/** The reminder's times in a row. */
private const val REMIND_PER_ROW = 3

/** Gold for the one thing that leads, else the strong ink. */
@Composable
private fun binsInk(gold: Boolean): Color = if (gold) Meka.colors.accent else Meka.colors.textPrimary

/** A line or a calendar file that couldn't be read: amber. */
@Composable
private fun binsWarning(): Color = if (BinsGold.WARNING_IS_GOLD) Meka.colors.accent else Meka.colors.calendar3

/** One of the Council's dates sheet's actions: filled in gold where it leads, else a raised pill in ink. */
@Composable
private fun BinsPill(label: String, spoken: String, gold: Boolean, onClick: () -> Unit) {
    Text(
        label, style = MekaType.itemMeta, color = if (gold) Meka.colors.onAccent else Meka.colors.textPrimary, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = spoken; litGold = gold }
            .minTouch()
            .clip(RoundedCornerShape(MekaRadius.pill)).background(if (gold) Meka.colors.accent else Meka.colors.surfaceRaised)
            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
    )
}

@Composable
private fun RemoveLink(label: String, onRemove: () -> Unit) {
    Text(
        "Remove", style = MekaType.caption, color = Meka.colors.textSecondary,
        modifier = Modifier.clip(RoundedCornerShape(MekaRadius.m))
            .clickable(role = Role.Button, onClick = onRemove)
            .semantics { contentDescription = label; litGold = BinsGold.REMOVE_IS_GOLD }
            // Works by hand (quality gate (3)): a 48 dp touch, the word starting where the lines above it do.
            .minTouch().padding(end = MekaSpace.xs + MekaSpace.xs),
    )
}
