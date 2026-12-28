@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package os.meka.android.ask

import os.meka.android.designsystem.DotListLine
import os.meka.android.designsystem.lightCardEdge
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.SkeletonRows
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.designsystem.sharedTitleInPane
import os.meka.android.shell.MoreItem
import os.meka.android.shell.SharedMotion
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.RecoveryKeyDraft
import os.meka.core.domain.RecoveryKeyPageRules
import os.meka.core.domain.RecoveryKeyRules
import os.meka.core.domain.RecoveryKeyView
import os.meka.core.facade.MekaCore

/**
 * Ask → Settings → Recovery key (Recovery key, slice 2; ADR-005 amendment 2026-10-12): whether the household has a key
 * ("Made today on the Fold · …"), and Make: the 24 words in six rows of four, "I've written them down", then three of
 * them typed back from the paper before the key's verifier (never the words) is saved and the old key stops working.
 * While the words or the confirmation are on screen the window is FLAG_SECURE (no screenshots, blank in Recents). The
 * words live only in this composition: never saved state, never stored or synced.
 *
 * Motion: the pane springs up (MekaPane) with the row's title travelling in; a shimmer until the server answers; the
 * status line cross-fades, amber once a key is used up; Make gives a light haptic and the
 * status cross-fades into the words, which fade in row by row (the stagger, 40 ms apart); "I've written them down"
 * cross-fades to the three fields; Save gives a light haptic once saved and the words cross-fade back to the status
 * ("Saved · keep the paper somewhere safe"); words that don't match or a problem unfold in amber (expand spring)
 * with a tick haptic; the title's ⓘ unfolds the help on the expand spring. Reduced motion: cross-fades, no stagger.
 *
 * Found and fixing, week 8, A15 ([RecoveryKeyPageRules]): the help is behind the ⓘ, the status, its button and a problem
 * are one card, and one thing at a time is gold: Make, "I've written them down", then Save.
 */
@Composable
fun RecoveryKeyPane(
    core: MekaCore, onClose: () -> Unit,
    /** Not connected: "Connect this device" takes him to Today's connect card (week 10 A3, g20 1). */
    onConnect: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val haptics = rememberMekaHaptics()
    val reduced = Meka.reducedMotion
    val view by core.recoveryKeyView.collectAsState()
    var draft by remember { mutableStateOf<RecoveryKeyDraft?>(null) }
    var confirming by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    var infoOpen by rememberSaveable { mutableStateOf(false) }
    val answers = remember { mutableStateListOf("", "", "") }
    LaunchedEffect(Unit) { runCatching { core.refreshRecoveryKey() } }
    SecureWhile(draft != null)

    fun close() { draft = null; confirming = false; answers.indices.forEach { answers[it] = "" }; onClose() }

    fun save() {
        val d = draft ?: return
        if (busy) return
        busy = true
        scope.launch {
            try {
                if (core.saveRecoveryKey(d, answers.toList())) {
                    haptics.light(); saved = true; draft = null; confirming = false
                    answers.indices.forEach { answers[it] = "" }
                } else haptics.tick()
            } finally { busy = false }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(MekaSpace.gutter),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        Text("Close", style = MekaType.itemMeta, color = if (RecoveryKeyPageRules.CLOSE_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary,
            modifier = Modifier.clickable(role = Role.Button) { close() }.minTouch().semantics { litGold = RecoveryKeyPageRules.CLOSE_IS_GOLD })
        LifePageHeader(
            RecoveryKeyPageRules.TITLE, RecoveryKeyPageRules.INFO, infoOpen,
            titleModifier = Modifier.sharedTitleInPane(SharedMotion.paneKey(MoreItem.RECOVERY)).appear(rememberAppearance(0)),
            onInfo = { haptics.tick(); infoOpen = !infoOpen }, onAdd = null,
        )
        val stage = when { draft == null -> 0; !confirming -> 1; else -> 2 }
        AnimatedContent(
            stage, label = "recovery-stage",
            transitionSpec = { fadeIn(MekaMotion.appear(reduced)) togetherWith fadeOut(MekaMotion.appear(reduced)) },
        ) { s ->
            val d = draft
            when {
                s == 0 || d == null -> StatusSection(view, saved, busy) {
                    if (view?.connectFirst == true) { haptics.light(); close(); onConnect(); return@StatusSection }
                    haptics.light(); saved = false; confirming = false
                    answers.indices.forEach { answers[it] = "" }
                    draft = core.makeRecoveryKey()
                }
                s == 1 -> WordsSection(d, view?.warning, onWritten = { haptics.light(); confirming = true }, onCancel = { haptics.tick(); draft = null })
                else -> ConfirmSection(d, answers, busy, view?.pageProblem, onSave = { save() }, onBack = { haptics.tick(); confirming = false })
            }
        }
    }
}

/** A problem, unfolding in amber; null folds it away. Said once: not connected is the status line's (week 8 A6, g10 2). */
@Composable
private fun ProblemLine(problem: String?) {
    val reduced = Meka.reducedMotion
    // The last words stay while the line folds away.
    var last by remember { mutableStateOf(problem.orEmpty()) }
    LaunchedEffect(problem) { if (problem != null) last = problem }
    AnimatedVisibility(
        problem != null,
        enter = if (reduced) fadeIn(MekaMotion.appear(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false)),
        exit = if (reduced) fadeOut(MekaMotion.appear(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false)),
    ) {
        Text(LoneWordGlue.kept(problem ?: last), style = MekaType.caption, color = recoveryWarning())
    }
}

/** Amber, as Obi's voice's and Calendars' warnings. */
@Composable
private fun recoveryWarning(): Color = if (RecoveryKeyPageRules.WARNING_IS_GOLD) Meka.colors.accent else Meka.colors.calendar3

/** Settings → Recovery key's status card, for the screen tests. */
const val RECOVERY_CARD_TAG = "recovery-card"
/** The check step's card of three word fields (week 9 A11, g18 18), for the screen tests. */
const val RECOVERY_FIELDS_CARD_TAG = "recovery-fields-card"

@Composable
private fun StatusSection(view: RecoveryKeyView?, saved: Boolean, busy: Boolean, onMake: () -> Unit) {
    val reduced = Meka.reducedMotion
    if (view == null) {
        SkeletonRows(1, Modifier.padding(top = MekaSpace.xs))
        return
    }
    val shape = RoundedCornerShape(MekaRadius.m)
    Column(
        Modifier.fillMaxWidth().appear(rememberAppearance(1)).clip(shape).lightCardEdge(shape).background(Meka.colors.surfaceRaised)
            .testTag(RECOVERY_CARD_TAG).padding(MekaSpace.m),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        val line = if (saved) RecoveryKeyRules.SAVED else view.line
        val color = animateColorAsState(
            if (RecoveryKeyPageRules.lineWarns(view, saved)) recoveryWarning() else Meka.colors.textPrimary, MekaMotion.appear(reduced), label = "recovery-line-ink",
        ).value
        Crossfade(line, animationSpec = MekaMotion.appear(reduced), label = "recovery-line") { l ->
            // Found and fixing week 10, A7 slice 12 (g20 11): the status wraps at its dot, each part whole, so the cover
            // reads "Used Mon 19 Oct to connect the Mac / It no longer works, so make a new one", never "…connect / the Mac".
            DotListLine(l, style = MekaType.body, color = color)
        }
        ProblemLine(view.pageProblem)
        // Greyed while Make can't work (not connected, or the server hasn't answered); the replace warning shows with
        // the new words, where it matters, not on the page (walk-through week 8 A6, g10 2–3).
        Pill(view.action, enabled = RecoveryKeyPageRules.buttonEnabled(view, busy), gold = RecoveryKeyPageRules.makeIsGold(view, saved), fill = Meka.colors.surface, onClick = onMake)
    }
}

@Composable
private fun WordsSection(draft: RecoveryKeyDraft, warning: String?, onWritten: () -> Unit, onCancel: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        Text("Your 24 words", style = MekaType.itemTitle, color = Meka.colors.textPrimary)
        Text(LoneWordGlue.kept(RecoveryKeyPageRules.WORDS_NOTE), style = MekaType.caption, color = Meka.colors.textSecondary)
        warning?.let { Text(LoneWordGlue.kept(it), style = MekaType.caption, color = Meka.colors.textSecondary) }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).lightCardEdge(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised).padding(MekaSpace.m),
            verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
        ) {
            // Four to a row where each word reads whole, two on the cover screen (RecoveryKeyRules.columnsFor).
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val rows = draft.rowsIn(RecoveryKeyRules.columnsFor(maxWidth.value, MekaSpace.xs.value))
                Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                    rows.forEachIndexed { i, row ->
                        // Each row fades in after the last (the stagger); reduced motion: all at once.
                        Row(Modifier.fillMaxWidth().appear(rememberAppearance(i + 1)), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                            row.forEach { w ->
                                Text(w, style = MekaType.body, color = Meka.colors.textPrimary, modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            Pill(RecoveryKeyRules.WRITE_DOWN, enabled = true, gold = RecoveryKeyPageRules.WRITTEN_IS_GOLD, modifier = Modifier.appear(rememberAppearance(draft.rows.size + 1)), onClick = onWritten)
            Pill(RecoveryKeyPageRules.NOT_NOW, enabled = true, gold = RecoveryKeyPageRules.BACK_IS_GOLD, onClick = onCancel)
        }
    }
}

@Composable
private fun ConfirmSection(
    draft: RecoveryKeyDraft, answers: MutableList<String>, busy: Boolean, problem: String?, onSave: () -> Unit, onBack: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        Text(RecoveryKeyRules.CONFIRM, style = MekaType.itemTitle, color = Meka.colors.textPrimary)
        // Week 9, A11 (g18 18; RecoveryKeyPageRules.FIELDS_IN_CARD): the labels and fields are one raised card, each field
        // on the page's surface inside it, and why the words don't match is its last line, over the buttons.
        val cardShape = RoundedCornerShape(MekaRadius.m)
        Column(
            Modifier.fillMaxWidth().clip(cardShape).lightCardEdge(cardShape).background(Meka.colors.surfaceRaised)
                .testTag(RECOVERY_FIELDS_CARD_TAG).padding(RecoveryKeyPageRules.FIELD_CARD_PAD_DP.dp),
            verticalArrangement = Arrangement.spacedBy(RecoveryKeyPageRules.FIELD_CARD_GAP_DP.dp),
        ) {
        draft.confirmLabels.forEachIndexed { i, label ->
            Column(Modifier.appear(rememberAppearance(i + 1))) {
                Text(label, style = MekaType.caption, color = Meka.colors.textTertiary)
                BasicTextField(
                    value = answers[i],
                    onValueChange = { answers[i] = it.take(12) },
                    singleLine = true,
                    enabled = !busy,
                    textStyle = MekaType.body.copy(color = Meka.colors.textPrimary),
                    cursorBrush = SolidColor(Meka.colors.accent),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password, capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false, imeAction = if (i == answers.lastIndex) ImeAction.Done else ImeAction.Next,
                    ),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onSave() }),
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.s)).background(Meka.colors.surface)
                        .semantics { contentDescription = label },
                    // The room round the words is inside the field, so a tap anywhere on its box types there (it was the
                    // 19 dp line of type).
                    decorationBox = { field -> Box(Modifier.padding(MekaSpace.m)) { field() } },
                )
            }
        }
        // The card's last line, over the buttons, so the keyboard doesn't hide why Save said no.
        ProblemLine(problem)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            val ready = RecoveryKeyPageRules.saveIsGold(answers, busy)
            Pill(if (busy) "Saving…" else "Save", enabled = ready, gold = ready, onClick = onSave)
            Pill(RecoveryKeyPageRules.BACK_TO_WORDS, enabled = !busy, gold = RecoveryKeyPageRules.BACK_IS_GOLD, onClick = onBack)
        }
    }
}

/** Filled gold where [RecoveryKeyPageRules] says so, else a quiet pill in ink ([fill]: the page's card tone, or the page's on a card). */
@Composable
private fun Pill(label: String, enabled: Boolean, gold: Boolean, modifier: Modifier = Modifier, fill: Color = Meka.colors.surfaceRaised, onClick: () -> Unit) {
    val reduced = Meka.reducedMotion
    val back by animateColorAsState(if (gold) Meka.colors.accent else fill, MekaMotion.appear(reduced), label = "recovery-pill")
    Box(
        modifier.clip(RoundedCornerShape(MekaRadius.pill)).lightCardEdge(RoundedCornerShape(MekaRadius.pill)).background(back)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).semantics { litGold = gold }
            .minTouch().padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MekaType.itemMeta, color = if (gold) Meka.colors.onAccent else if (enabled) Meka.colors.textPrimary else Meka.colors.textTertiary)
    }
}

/** No screenshots or Recents preview while [secure] (the words are on screen). */
@Composable
internal fun SecureWhile(secure: Boolean) {
    val activity = LocalContext.current.findActivity()
    DisposableEffect(activity, secure) {
        if (secure) activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (secure) activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
