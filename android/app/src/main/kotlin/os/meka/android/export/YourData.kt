package os.meka.android.export

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.lightCardEdge
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.SkeletonRows
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.core.domain.DataExport
import os.meka.core.domain.DatabaseProtectionRules
import os.meka.core.domain.ExportSummary
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.VaultPage
import os.meka.core.domain.YourDataPageRules
import os.meka.android.ask.LifePageHeader
import os.meka.android.ask.litGold
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import os.meka.core.facade.DataExportFile
import os.meka.core.facade.MekaCore
import os.meka.android.designsystem.LocalPlaceTitleKey
import os.meka.android.designsystem.sharedPlace
import os.meka.android.shell.SharedMotion
import os.meka.android.shell.MoreItem
import os.meka.android.designsystem.sharedTitleInPane

/** Where an export is: nothing yet, building the file, waiting on the save picker, saved, or failed. */
private sealed interface ExportPhase {
    data object Idle : ExportPhase
    data object Preparing : ExportPhase
    data class Saved(val line: String) : ExportPhase
    data class Failed(val message: String) : ExportPhase
}

/**
 * Your data (build plan M1, export and backup): everything on this phone as one JSON file, saved wherever Meka picks
 * (Downloads, Drive, a USB stick) with Android's own save screen. MEKA writes only to the file chosen there and sends
 * nothing anywhere. Shown in a pane from Today's header and as the Vault screen on the open Fold.
 *
 * Found and fixing, week 8, A15 (core [YourDataPageRules]): in the shared page shape, its help behind the title's ⓘ (tick
 * haptic, the expand spring), the page one card; Export everything is its one gold thing until the file is saved.
 *
 * Motion: sections stagger in; a shimmer runs while the file is built; the check pops (spring) with a light haptic
 * once it's saved. Reduced motion: cross-fades.
 */
@Composable
fun YourData(core: MekaCore, modifier: Modifier = Modifier, onClose: (() -> Unit)? = null, vaultLine: String? = null) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberMekaHaptics()
    var summary by remember { mutableStateOf<ExportSummary?>(null) }
    var phase by remember { mutableStateOf<ExportPhase>(ExportPhase.Idle) }
    // The file waiting for the save screen to come back (kept in memory only).
    var pending by remember { mutableStateOf<DataExportFile?>(null) }
    // Walk-through 2026-12-01 A11 (g6e 1): read again whenever the Vault's documents change, so a document added on
    // the Vault page above counts here at once ("2 items"), not the "1 item" read when the page opened.
    val documents by core.documentsView.collectAsState()
    LaunchedEffect(documents.rows.size, documents.summary) { summary = runCatching { core.exportSummary() }.getOrNull() ?: summary }

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        val file = pending
        pending = null
        if (uri == null || file == null) { phase = ExportPhase.Idle; return@rememberLauncherForActivityResult }
        scope.launch {
            phase = runCatching {
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(file.json.encodeToByteArray()) }
                        ?: error("no stream")
                }
                ExportPhase.Saved(YourDataPageRules.savedLine(file.fileName))
            }.getOrElse { ExportPhase.Failed("Couldn't save the file there. Try another place.") }
            if (phase is ExportPhase.Saved) haptics.light()
        }
    }

    fun export() {
        phase = ExportPhase.Preparing
        scope.launch {
            val file = runCatching { core.exportAll() }.getOrNull()
            if (file == null) { phase = ExportPhase.Failed("Couldn't put the export together. Try again."); return@launch }
            summary = file.summary
            pending = file
            runCatching { save.launch(file.fileName) }.onFailure {
                pending = null
                phase = ExportPhase.Failed("This phone has no app to save files with.")
            }
        }
    }

    val reduced = Meka.reducedMotion
    val onVault = vaultLine != null
    var infoOpen by remember { mutableStateOf(false) }
    var adding by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(MekaSpace.gutter),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        if (onClose != null) {
            Text(VaultPage.CLOSE, style = MekaType.itemMeta, color = exportInk(YourDataPageRules.CLOSE_IS_GOLD),
                modifier = Modifier.clickable(role = Role.Button) { onClose() }
                    .semantics { litGold = YourDataPageRules.CLOSE_IS_GOLD }.minTouch())
        }
        // Over Ask the title arrives from its More row; as the Vault it arrives across the shell from Ask's Vault row.
        val titleMotion = Modifier.sharedTitleInPane(SharedMotion.paneKey(MoreItem.YOUR_DATA)).sharedPlace(LocalPlaceTitleKey.current)
            .appear(rememberAppearance(0))
        if (onVault) {
            val docs by core.documentsView.collectAsState()
            // Walk-through 2026-12-06 A15 (g12b 5): the Vault in the shared page shape, its ⓘ holding what the line under
            // the title and the help on the page said ([VaultPage.info]), + Add the one gold, opening the document sheet.
            LifePageHeader(
                VaultPage.TITLE, VaultPage.info(DataExport.PHONE, DatabaseProtectionRules.PHONE_LINE), infoOpen, titleModifier = titleMotion,
                // Walk-through 2026-12-27 A10 (g25 2): a blank Vault's card holds the one gold Add a document; + Add steps back.
                emptyCardAdds = VaultPage.blank(docs),
                onInfo = { haptics.tick(); infoOpen = !infoOpen },
                onAdd = { haptics.light(); adding = true },
            )
            // The Vault (V2, slice 1): the documents and when they run out, above the export.
            VaultDocuments(core, firstIndex = 1, adding = adding, onAdding = { adding = it })
        } else {
            LifePageHeader(
                YourDataPageRules.TITLE, YourDataPageRules.info(DataExport.PHONE, DatabaseProtectionRules.PHONE_LINE), infoOpen,
                titleModifier = titleMotion, onInfo = { haptics.tick(); infoOpen = !infoOpen }, onAdd = null,
            )
        }

        // Walk-through 2026-12-20 A8 (g22 9): on the Vault with nothing kept the export steps aside; "No documents yet."
        // and + Add are the page.
        if (YourDataPageRules.showsExport(onVault, summary)) {
            if (YourDataPageRules.showsLabel(onVault)) {
                Spacer(Modifier.height(MekaSpace.m))
                Text("EXPORT EVERYTHING", style = MekaType.sectionLabel, color = Meka.colors.textTertiary, modifier = Modifier.appear(rememberAppearance(1)))
            }
            // Found and fixing week 8, A13 (g13b 1): the count and the button are one card, not loose on the page; A15: what it
            // saves and where to keep it are behind the title's ⓘ.
            val card = RoundedCornerShape(MekaRadius.m)
            Column(
                Modifier.fillMaxWidth().appear(rememberAppearance(1)).clip(card).lightCardEdge(card).background(Meka.colors.surface)
                    .testTag(EXPORT_CARD_TAG).padding(MekaSpace.m),
                verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
            ) {
                YourDataPageRules.lead(summary)?.let {
                    Text(LoneWordGlue.kept(it), style = MekaType.body, color = Meka.colors.textSecondary)
                }
                val s = summary
                val gold = YourDataPageRules.exportIsGold(onVault, s?.total ?: 1, saved = phase is ExportPhase.Saved)
                if (s == null) SkeletonRows(count = 1, rowHeight = 36.dp)
                else if (YourDataPageRules.showsCount(onVault, s)) Column {
                    Text(s.totalLine, style = MekaType.cardTitle, color = Meka.colors.textPrimary)
                    if (s.partsLine.isNotEmpty()) Text(LoneWordGlue.kept(s.partsLine), style = MekaType.itemMeta, color = Meka.colors.textSecondary)
                }
                Column(Modifier.fillMaxWidth().padding(top = MekaSpace.xs), horizontalAlignment = Alignment.CenterHorizontally) {
                    SavedCheck(phase as? ExportPhase.Saved)
                    Crossfade(phase, animationSpec = MekaMotion.appear(reduced), label = "export-phase") { p ->
                        when (p) {
                            ExportPhase.Preparing -> SkeletonRows(count = 1, rowHeight = 52.dp)
                            is ExportPhase.Failed -> Column {
                                Text(p.message, style = MekaType.itemMeta, color = exportWarning(), modifier = Modifier.padding(bottom = MekaSpace.xs))
                                ExportButton(YourDataPageRules.TRY_AGAIN, gold) { export() }
                            }
                            is ExportPhase.Saved -> ExportButton(YourDataPageRules.AGAIN, gold = false) { export() }
                            // Walk-through 2026-12-20 A8 (g22 9): with nothing to export there is no button, the line says so alone.
                            ExportPhase.Idle -> { if (YourDataPageRules.showsButton(summary)) ExportButton(DataExport.EXPORT_BUTTON, gold) { export() } }
                        }
                    }
                }
            }
        }
    }
}

/** The tag the screen tests find Export everything's card by (week 8, A13). */
const val EXPORT_CARD_TAG = "export-card"

/** The tags the screen tests measure the saved line's gap to Export again by (week 9, A10). */
const val EXPORT_SAVED_TAG = "export-saved"
const val EXPORT_BUTTON_TAG = "export-button"

/** The check that pops once the file is saved, with its name (reduced motion: fades in). */
@Composable
private fun SavedCheck(saved: ExportPhase.Saved?) {
    val reduced = Meka.reducedMotion
    AnimatedVisibility(
        visible = saved != null,
        enter = if (reduced) fadeIn(MekaMotion.appear(true))
        else scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium), initialScale = 0.6f) +
            fadeIn(MekaMotion.appear(false)),
        exit = fadeOut(MekaMotion.appear(reduced)),
    ) {
        // A quiet ✓ beside the file's name, never a filled gold pill that reads as a second button (week 8, A15).
        // Week 9 A10 (g16 10): the line sits on the card's 16 dp rhythm above Export again (it was 8 dp, crowding the button).
        Row(
            Modifier.fillMaxWidth().padding(bottom = MekaSpace.m).testTag(EXPORT_SAVED_TAG)
                .semantics { litGold = YourDataPageRules.SAVED_IS_GOLD },
            horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs),
        ) {
            Text("✓", style = MekaType.itemMeta, color = exportInk(YourDataPageRules.SAVED_IS_GOLD))
            saved?.let { Text(LoneWordGlue.kept(it.line), style = MekaType.itemMeta, color = Meka.colors.textPrimary) }
        }
    }
}

/** Your data's inks (week 8, A15): the strong ink for whatever isn't its one gold thing. */
@Composable
private fun exportInk(gold: Boolean): Color = if (gold) Meka.colors.accent else Meka.colors.textPrimary

/** An export that couldn't be put together or saved: amber. */
@Composable
private fun exportWarning(): Color = if (YourDataPageRules.WARNING_IS_GOLD) Meka.colors.accent else Meka.colors.calendar3

/**
 * Export everything's button: filled gold on Your data while it is the one thing to do
 * ([YourDataPageRules.exportIsGold]); on the Vault, once the file is saved and with nothing to export it is outlined in
 * the hairline with its words in ink.
 */
@Composable
private fun ExportButton(label: String, gold: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(MekaRadius.pill)
    Row(
        Modifier.fillMaxWidth().testTag(EXPORT_BUTTON_TAG).clip(shape)
            .background(if (gold) Meka.colors.accent else Color.Transparent)
            .then(if (gold) Modifier else Modifier.border(1.dp, Meka.colors.hairline, shape))
            .clickable(enabled = enabled, role = Role.Button) { onClick() }
            .semantics { litGold = gold }
            .padding(horizontal = MekaSpace.l, vertical = MekaSpace.m),
        horizontalArrangement = Arrangement.Center,
    ) {
        Text(label, style = MekaType.itemTitle, color = when { // type: ok (a filled button: slice 4)
            gold -> Meka.colors.onAccent
            !enabled -> Meka.colors.textTertiary
            else -> Meka.colors.textPrimary
        })
    }
}
