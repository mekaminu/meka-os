package os.meka.android.ask

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.launch
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.SmallPill
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.designsystem.sharedTitleInPane
import os.meka.android.goals.fold
import os.meka.android.goals.unfold
import os.meka.android.lists.Field
import os.meka.android.shell.MoreItem
import os.meka.android.shell.SharedMotion
import os.meka.android.work.LiveReplies
import os.meka.core.domain.FactAdded
import os.meka.core.domain.FactRules
import os.meka.core.domain.FactsGold
import os.meka.core.domain.FactsPageRules
import os.meka.core.facade.MekaCore

/** The pane's own list, for the hand tests' bounded scrolls (quality gate (3)). */
const val FACTS_LIST_TAG = "facts-list"
const val FACTS_ROW_SHEET_TAG = "facts-row-sheet"
/** The fact sheet's field, holding the fact to change in place. */
const val FACTS_CHANGE_FIELD_TAG = "facts-change-field"
const val FACTS_ALL_SHEET_TAG = "facts-all-sheet"

/**
 * Ask → What Navilife knows in the page shape (every page under Ask in one shape, slice 13; approved 2026-11-11,
 * `docs/design/look/LifePage.dc.html`): the title with its ⓘ, one gold + Add (A fact · A fact kept from the AI, each a
 * field: "Car reg: AB12 CDE"), three numbers (how many facts, how many Obi can use, how many kept from the AI), then one
 * card a group (Sizes, Health and care, Car, Home and utilities, Family and school, Other; five rows each, See all for
 * the rest). A fact's row opens its sheet with the fact whole, a field to change it, Copy (the fact alone on the
 * clipboard), Keep from AI / Let Navilife use it and Remove. A line holding a password, PIN or card, bank or ID number
 * is turned away: the line under the field says why in amber, and the words stay to fix.
 *
 * Week 8, A15 (core [FactsGold]): the help is all behind the title's ⓘ, none at the foot of the page. + Add is the page's one
 * gold thing and Copy a fact's sheet's; Close, the kind picked, "Kept from AI", Keep from AI and Remove are in ink.
 *
 * Motion: the title travels in from Ask's tile (shared title); the header, summary, tiles and cards appear in turn;
 * cards move with the list's item motion; the ⓘ's words unfold and the sheets rise on the expand spring
 * (LifePageParts); the answer line cross-fades and blends to amber when refused (tick haptic; an add or a Copy a
 * light haptic); a fact and its "Kept from AI" cross-fade as they change. Reduced motion: cross-fades.
 */
@Composable
fun FactsPane(core: MekaCore, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val haptics = rememberMekaHaptics()
    val reduced = Meka.reducedMotion
    val context = LocalContext.current
    val v by core.factsView.collectAsState()
    val page = remember(v) { core.factsPage(v) }
    var said by remember { mutableStateOf<FactAdded?>(null) }
    var infoOpen by remember { mutableStateOf(false) }
    var addOpen by remember { mutableStateOf(false) }
    var addChosen by remember { mutableStateOf<String?>(null) }
    // What + Add's field holds (kept after a refusal, to fix); the row sheet's field holds its own.
    var addText by remember { mutableStateOf("") }
    var allCard by remember { mutableStateOf<String?>(null) }
    var rowKey by remember { mutableStateOf<String?>(null) }
    val saidColor by animateColorAsState(
        if (said?.refused == true) factsWarning() else Meka.colors.textSecondary, MekaMotion.appear(reduced), label = "facts-said",
    )
    fun add(text: String, keptFromAi: Boolean, onDone: () -> Unit) {
        scope.launch {
            val r = runCatching { if (keptFromAi) core.addFactKept(text) else core.addFact(text) }.getOrNull() ?: return@launch
            said = r
            if (r.refused) haptics.tick() else { haptics.light(); onDone() }
        }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().testTag(FACTS_LIST_TAG),
            contentPadding = PaddingValues(MekaSpace.gutter),
            verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
        ) {
            item(key = "close") {
                Text("Close", style = MekaType.itemMeta, color = factsInk(FactsGold.CLOSE_IS_GOLD),
                    modifier = Modifier.clickable(role = Role.Button) { onClose() }.minTouch().semantics { litGold = FactsGold.CLOSE_IS_GOLD })
            }
            item(key = "title") {
                LifePageHeader(
                    page.title, page.info, infoOpen,
                    titleModifier = Modifier.sharedTitleInPane(SharedMotion.paneKey(MoreItem.FACTS)).appear(rememberAppearance(0)),
                    emptyCardAdds = FactsPageRules.blank(v),
                    onInfo = { haptics.tick(); infoOpen = !infoOpen },
                    onAdd = { haptics.tick(); said = null; addOpen = true },
                )
            }
            item(key = "summary") {
                Column(Modifier.appear(rememberAppearance(1)), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                    if (FactsPageRules.blank(v)) {
                        // Walk-through 2026-11-22 A15: no facts says it once, in one raised card with its one button.
                        LifeEmptyCard(FactsPageRules.EMPTY_LINE, FactsPageRules.ADD_FIRST) {
                            haptics.tick(); addChosen = FactsPageRules.ADD_FACT; said = null; addOpen = true
                        }
                    } else {
                        // Week 7 A15: the tiles are the numbers, said once; no line repeats them here.
                        Crossfade(FactsPageRules.headerLine(v), animationSpec = MekaMotion.appear(reduced), label = "facts-summary") { s ->
                            s?.let { Text(it, style = MekaType.caption, color = Meka.colors.textSecondary) }
                        }
                    }
                    // What the last add, change or Copy said, while no sheet is open.
                    val line = if (addOpen || rowKey != null) null else said?.line
                    Crossfade(line, animationSpec = MekaMotion.appear(reduced), label = "facts-line") { l ->
                        l?.let { Text(it, style = MekaType.caption, color = saidColor) }
                    }
                }
            }
            if (FactsPageRules.showsTiles(v)) {
                item(key = "tiles") { LifeNumberTiles(page.tiles, Modifier.appear(rememberAppearance(2))) }
            }
            page.cards.forEachIndexed { i, c ->
                item(key = "card-${c.key}") {
                    LifePageCard(
                        c, Modifier.animateItem().appear(rememberAppearance(3 + i)),
                        onMore = { haptics.tick(); allCard = c.key },
                        onRow = { r -> haptics.tick(); said = null; rowKey = r.key },
                    )
                }
            }
        }
        // + Add: a fact, or one kept from the AI, then one typed line.
        LifeSheet(addOpen, page.addTitle, LIFE_ADD_SHEET_TAG, closeIsGold = FactsGold.CLOSE_IS_GOLD, onClose = { addOpen = false }) {
            AddChoiceRows(page.addChoices, addChosen, chosenIsGold = FactsGold.CHOICE_IS_GOLD) { c -> haptics.tick(); said = null; addChosen = c.key }
            addChosen?.let { choice ->
                Field(
                    FactsPageRules.hint(choice), value = addText, onValue = { addText = it },
                    description = FactsPageRules.spokenHint(choice), keep = true,
                ) { typed -> add(typed, FactsPageRules.keepsFromAi(choice)) { addText = ""; addOpen = false } }
                said?.takeIf { it.refused }?.let { Text(it.line, style = MekaType.caption, color = saidColor) }
            }
        }
        // See all: every fact of one group; a tap opens its sheet.
        val all = allCard
        val allTitle = page.cards.firstOrNull { it.key == all }?.title ?: FactsPageRules.TITLE
        LifeSheet(all != null, allTitle, FACTS_ALL_SHEET_TAG, closeIsGold = FactsGold.CLOSE_IS_GOLD, onClose = { allCard = null }) {
            if (all != null) FactsPageRules.allRows(v, all).forEach { r ->
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m))
                        .clickable(role = Role.Button) { haptics.tick(); allCard = null; said = null; rowKey = r.key }
                        .semantics(mergeDescendants = true) {}
                        .minTouch().padding(vertical = MekaSpace.xs),
                ) {
                    Text(r.name, style = MekaType.body, color = Meka.colors.textPrimary)
                    Text(r.line, style = MekaType.caption, color = Meka.colors.textSecondary)
                }
            }
        }
        // A fact's sheet: its group and the fact whole, a field to change it, Copy, Keep from AI, Remove.
        val openKey = rowKey
        val row = openKey?.let { FactsPageRules.fact(v, it) }
        LifeSheet(openKey != null, row?.label ?: FactsPageRules.TITLE, FACTS_ROW_SHEET_TAG, closeIsGold = FactsGold.CLOSE_IS_GOLD, onClose = { rowKey = null }) {
            if (row == null) {
                if (openKey != null) Text(FactsPageRules.GONE, style = MekaType.caption, color = Meka.colors.textSecondary)
            } else {
                Text(FactsPageRules.groupLabel(row), style = MekaType.caption, color = Meka.colors.textTertiary)
                Crossfade(row.aiLine, animationSpec = MekaMotion.appear(reduced), label = "fact-ai") { l ->
                    l?.let {
                        Text(it, style = MekaType.caption, color = if (FactsGold.KEPT_IS_GOLD) Meka.colors.accent else Meka.colors.textSecondary,
                            modifier = Modifier.semantics { litGold = FactsGold.KEPT_IS_GOLD })
                    }
                }
                // Walk-through 2026-12-20 A2 (g20 1): the field holds the fact itself to change in place (it was the fact as
                // text over an empty field hinting the car's reg), and Save shows while what's typed differs from it.
                var changeText by remember(row.id, row.value) { mutableStateOf(FactsPageRules.fieldValue(row)) }
                val save = { FactsPageRules.changeText(row, changeText)?.let { text -> add(text, keptFromAi = false) {} } }
                Field(FactsPageRules.changeHint(row), value = changeText, onValue = { changeText = it }, keep = true,
                    tag = FACTS_CHANGE_FIELD_TAG) { save() }
                AnimatedVisibility(FactsPageRules.canSave(row, changeText), enter = unfold(), exit = fold()) {
                    SheetWord(FactsPageRules.SAVE, FactsGold.SAVE_IS_GOLD, "${FactsPageRules.SAVE} ${row.label}") { haptics.light(); save() }
                }
                Crossfade(said?.line, animationSpec = MekaMotion.appear(reduced), label = "fact-row-said") { l ->
                    l?.let { Text(it, style = MekaType.caption, color = saidColor) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                    SheetWord(FactRules.COPY_BUTTON, FactsGold.COPY_IS_GOLD, row.copySpoken) {
                        haptics.light()
                        LiveReplies.copyText(context, row.copyText, label = "Navilife fact")
                        said = FactAdded(FactRules.copiedLine(row), refused = false)
                    }
                    SheetWord(row.aiButton, FactsGold.OTHER_ACTION_IS_GOLD, "${row.aiButton}: ${row.label}") {
                        haptics.tick()
                        scope.launch { runCatching { core.setFactAi(row.id, use = row.keptFromAi) } }
                    }
                    SheetWord("Remove", FactsGold.OTHER_ACTION_IS_GOLD, "Remove ${row.label}") {
                        haptics.tick()
                        rowKey = null
                        scope.launch { runCatching { core.removeFact(row.id) } }
                    }
                }
            }
        }
    }
}

/** Gold for the one thing that leads, else the strong ink ([FactsGold]). */
@Composable
private fun factsInk(gold: Boolean): Color = if (gold) Meka.colors.accent else Meka.colors.textPrimary

/** A line that was turned away: amber. */
@Composable
private fun factsWarning(): Color = if (FactsGold.WARNING_IS_GOLD) Meka.colors.accent else Meka.colors.calendar3

/** One action in a fact's sheet (Copy · Keep from AI · Remove): a slim pill in its 48 dp touch (week 8, A15); filled gold where it leads, else the secondary grey. */
@Composable
private fun SheetWord(label: String, gold: Boolean, spoken: String, onClick: () -> Unit) {
    SmallPill(label, if (gold) Meka.colors.onAccent else Meka.colors.textSecondary, spoken, Modifier.semantics { litGold = gold },
        compact = true, // three on a line: at the full size "Let Navilife use it" cut the cover's Remove to "Remov"
        fill = if (gold) Meka.colors.accent else Meka.colors.surfaceRaised, onClick = onClick)
}
