package os.meka.android.ask

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.launch
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.SkeletonRows
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.designsystem.sharedTitleInPane
import os.meka.android.shell.MoreItem
import os.meka.android.shell.SharedMotion
import os.meka.core.domain.FamilyLink
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.FamilyPageRules
import os.meka.core.domain.FamilyRules
import os.meka.core.domain.SchoolLeadChoiceRules
import os.meka.core.facade.MekaCore

/**
 * Ask → More → Family (family sharing with his wife, slice 4): make his partner's private link to the shopping list and
 * send it with the phone's share sheet, see whether she has opened it ("Joined Sat 10 Oct · seen today") and turn it off.
 * The links live on MEKA's server; the one just made is held only while this pane is open (it carries the link's secret),
 * never saved.
 *
 * Walk-through 2026-12-01 A18: drawn in the shared Life page shape ([FamilyPageRules]): the title with its ⓘ (what is
 * shared, that nothing else leaves Navilife, what School emails does), one gold + Add whose sheet offers "A link for
 * <partner>" or says in one line why it can't (so no button on the page that can't work), tiles (joined, waiting;
 * week 9 A9: no school steps tile, the School emails rows say On or Off), **Shared with** (a link's row opens a sheet with Turn off) and **School emails** as one card of rows,
 * each opening its On · Off sheet ([SchoolLeadChoiceRules]). The sharing paragraph, the summary over the rows and the
 * School emails line and "what changed" line are gone from the page.
 *
 * Motion: the pane springs up (MekaPane) with the row's title travelling in; a shimmer until the server answers; header,
 * tiles and cards appear in turn; the ⓘ's words unfold and sheets rise on the expand spring (LifePageParts); the "Link
 * made" card unfolds (expand spring) with a light haptic; Turn off gives a tick haptic and the row's line cross-fades to
 * "Turned off". Reduced motion: cross-fades.
 */
@Composable
fun FamilyPane(core: MekaCore, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberMekaHaptics()
    val reduced = Meka.reducedMotion
    val view by core.familyView.collectAsState()
    var busy by remember { mutableStateOf(false) }
    // The link just made: shown once, while the pane is open, and never saved (it carries the secret).
    var made by remember { mutableStateOf<FamilyLink?>(null) }
    LaunchedEffect(Unit) { runCatching { core.refreshFamily() } }
    val v = view
    val lead by core.schoolLeadView.collectAsState()
    val page = remember(v, lead) { FamilyPageRules.page(v, lead) }
    var infoOpen by remember { mutableStateOf(false) }
    var addOpen by remember { mutableStateOf(false) }
    var allOpen by remember { mutableStateOf(false) }
    // The link row whose sheet is open (its row key), and the School emails switch whose sheet is open (by switch key).
    var rowKey by remember { mutableStateOf<String?>(null) }
    var leadSheet by remember { mutableStateOf<String?>(null) }

    fun openRow(key: String) {
        val switch = FamilyPageRules.leadOf(key)
        if (switch != null) {
            // A switch that can't be chosen says why on its row; it opens nothing.
            if (lead.rows.firstOrNull { it.key == switch }?.enabled == true) { haptics.tick(); leadSheet = switch }
        } else { haptics.tick(); rowKey = key }
    }

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(MekaSpace.gutter),
            verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
        ) {
            Text("Close", style = MekaType.itemMeta, color = Meka.colors.accent,
                modifier = Modifier.clickable(role = Role.Button) { onClose() }.minTouch())
            LifePageHeader(
                page.title, page.info, infoOpen,
                titleModifier = Modifier.sharedTitleInPane(SharedMotion.paneKey(MoreItem.FAMILY)).appear(rememberAppearance(0)),
                // Gold only while its sheet can make a link (walk-through 2026-12-06 A11); outlined, it still says why.
                quietAdd = FamilyPageRules.quietAdd(v),
                onInfo = { haptics.tick(); infoOpen = !infoOpen },
                onAdd = { haptics.tick(); addOpen = true },
            )
            // Why the server couldn't be read (the rows are the last ones read): grey, not gold, as nothing here fixes it.
            val problem = v?.problem
            AnimatedVisibility(
                problem != null,
                enter = if (reduced) fadeIn(MekaMotion.appear(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false)),
                exit = if (reduced) fadeOut(MekaMotion.appear(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false)),
            ) {
                Text(LoneWordGlue.kept(problem.orEmpty()), style = MekaType.caption, color = Meka.colors.textSecondary,
                    modifier = Modifier.testTag(FAMILY_PROBLEM_TAG))
            }
            AnimatedVisibility(
                made != null,
                enter = if (reduced) fadeIn(MekaMotion.appear(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false)),
                exit = if (reduced) fadeOut(MekaMotion.appear(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false)),
            ) {
                val link = made
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surface)
                        .padding(MekaSpace.m),
                    verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
                ) {
                    Text("Link made for ${link?.name.orEmpty()}", style = MekaType.body, color = Meka.colors.textPrimary)
                    Text(LoneWordGlue.kept(FamilyRules.NOTE), style = MekaType.caption, color = Meka.colors.textSecondary)
                    PillButton(FamilyPageRules.SHARE_AGAIN, enabled = link != null) {
                        haptics.light()
                        link?.let { shareFamilyLink(context, it) }
                    }
                }
            }
            if (v == null) {
                SkeletonRows(2, Modifier.padding(top = MekaSpace.xs))
            } else {
                if (page.tiles.isNotEmpty()) LifeNumberTiles(page.tiles, Modifier.appear(rememberAppearance(1)))
                page.cards.forEachIndexed { i, c ->
                    LifePageCard(
                        c, Modifier.testTag(familyCardTag(c.key)).appear(rememberAppearance(2 + i)),
                        onMore = { haptics.tick(); allOpen = true },
                        onRow = { r -> openRow(r.key) },
                    )
                    if (c.key == FamilyPageRules.SCHOOL_KEY) FamilyPageRules.schoolNote(lead)?.let {
                        Text(LoneWordGlue.kept(it), style = MekaType.caption, color = Meka.colors.textTertiary)
                    }
                }
            }
        }
        // + Add: the partner's link, or one line saying why it can't be made now.
        LifeSheet(addOpen, page.addTitle, LIFE_ADD_SHEET_TAG, onClose = { addOpen = false }) {
            FamilyPageRules.addNote(v)?.let {
                Text(LoneWordGlue.kept(it), style = MekaType.caption, color = Meka.colors.textSecondary)
            }
            AddChoiceRows(page.addChoices, chosen = null) { _ ->
                val name = v?.inviteName ?: return@AddChoiceRows
                if (busy) return@AddChoiceRows
                haptics.light()
                busy = true
                scope.launch {
                    try {
                        val link = core.inviteFamily(name)
                        if (link != null) { made = link; addOpen = false; shareFamilyLink(context, link) }
                    } finally { busy = false }
                }
            }
        }
        // See all: every link (more than five).
        LifeSheet(allOpen, FamilyPageRules.LINKS_TITLE, FAMILY_ALL_SHEET_TAG, onClose = { allOpen = false }) {
            v?.rows.orEmpty().forEach { r ->
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m))
                        .clickable(role = Role.Button) { allOpen = false; openRow(FamilyPageRules.rowKey(r.id)) }
                        .semantics(mergeDescendants = true) {}
                        .minTouch().padding(vertical = MekaSpace.xs),
                ) {
                    Text(r.title, style = MekaType.body, color = Meka.colors.textPrimary)
                    Text(LoneWordGlue.kept(r.line), style = MekaType.caption, color = Meka.colors.textSecondary)
                }
            }
        }
        // A link's sheet: where it stands, and Turn off while it's on.
        val openKey = rowKey
        val row = openKey?.let { FamilyPageRules.link(v, it) }
        LifeSheet(openKey != null, row?.title ?: FamilyPageRules.LINKS_TITLE, FAMILY_ROW_SHEET_TAG, onClose = { rowKey = null }) {
            if (row == null) {
                if (openKey != null) Text(FamilyPageRules.GONE, style = MekaType.caption, color = Meka.colors.textSecondary)
            } else {
                Crossfade(row.line, animationSpec = MekaMotion.appear(reduced), label = "family-row-line") { l ->
                    Text(LoneWordGlue.kept(l), style = MekaType.body, color = Meka.colors.textPrimary)
                }
                if (made?.id == row.id) {
                    PillButton(FamilyPageRules.SHARE_AGAIN, enabled = true) { haptics.light(); made?.let { shareFamilyLink(context, it) } }
                }
                if (row.canTurnOff) {
                    Text(
                        FamilyPageRules.TURN_OFF, style = MekaType.metaStrong, color = Meka.colors.critical,
                        modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill))
                            .clickable(enabled = !busy, role = Role.Button) {
                                haptics.tick()
                                busy = true
                                val id = row.id
                                scope.launch {
                                    try {
                                        if (core.turnOffFamily(id) && made?.id == id) made = null
                                    } finally { busy = false }
                                }
                            }
                            .semantics { contentDescription = "Turn off ${row.title}'s link" }
                            .minTouch().padding(horizontal = MekaSpace.m).testTag(FAMILY_TURN_OFF_TAG),
                    )
                }
            }
        }
        leadSheet?.let { key ->
            val now = lead.rows.firstOrNull { it.key == key }?.on ?: false
            SchoolLeadChoiceRules.sheet(key, now, mac = false)?.let { sh ->
                os.meka.android.notify.NotifyChoiceSheetView(sh,
                    onChoose = { name ->
                        SchoolLeadChoiceRules.named(now, name)?.let { on ->
                            scope.launch { runCatching { core.setSchoolLead(key, on) } }
                        }
                    },
                    onClose = { leadSheet = null })
            }
        }
    }
}

/** Family's cards (Shared with, School emails), by key, for the screen tests. */
fun familyCardTag(key: String): String = "family-card:$key"
const val FAMILY_ROW_SHEET_TAG = "family-row-sheet"
const val FAMILY_ALL_SHEET_TAG = "family-all-sheet"
const val FAMILY_TURN_OFF_TAG = "family-turn-off"
const val FAMILY_PROBLEM_TAG = "family-problem"

/** Family → School emails' switch rows (walk-through week 5, A17), by key, for the screen tests. */
fun schoolLeadRowTag(key: String): String = "school-lead:$key"

@Composable
private fun PillButton(label: String, enabled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.surfaceRaised)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .minTouch().padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
    ) {
        // In the page's ink: + Add is the page's one gold action (walk-through 2026-12-01 A16).
        Text(label, style = MekaType.itemMeta, color = Meka.colors.textPrimary)
    }
}

/** The phone's share sheet with the link and a line for her; MEKA itself is left out (it would file the link as a task). */
fun shareFamilyLink(context: Context, link: FamilyLink) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, link.shareText)
    }
    val chooser = Intent.createChooser(send, "Send ${link.name} the shopping list").apply {
        putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(context, os.meka.android.capture.CaptureActivity::class.java)))
        if (context !is android.app.Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(chooser) }
}
