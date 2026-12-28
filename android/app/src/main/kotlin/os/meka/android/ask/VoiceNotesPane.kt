package os.meka.android.ask

import android.media.MediaPlayer
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.unit.dp
import os.meka.android.designsystem.LightInk
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.launch
import os.meka.android.capture.VoiceNoteStore
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.UndoPill
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.designsystem.sharedTitleInPane
import os.meka.android.shell.MoreItem
import os.meka.android.shell.SharedMotion
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.VoiceNote
import os.meka.core.domain.VoiceNoteGold
import os.meka.core.domain.VoiceNoteRow
import os.meka.core.domain.VoiceNoteRules
import os.meka.core.facade.HandleOutcome
import os.meka.core.facade.MekaCore

/**
 * Ask → Daily → Voice notes (voice notes into actions, slice 1; the Fold only): the notes this phone keeps, newest
 * first — when, how long, the words (three lines; tap for all), ▶ Play / ■ Stop, Keep (past 30 days) or Let it go,
 * Make cards (the words through the AI's tidy-up, when it hasn't answered yet) and Delete with Undo. Everything here
 * stays on the phone; only Make cards sends the words. Slice 2: a tidied note shows the tidy note, "Mentions …", and
 * (opened) his own words under YOUR WORDS. Walk-through 2026-12-01 A18: Close, the title's ⓘ holding what happens to a
 * recording (no paragraph at the foot), and a blank page's line in one raised card.
 *
 * Motion: the pane springs up (MekaPane) with the row's title travelling in; rows stagger in 40 ms apart and leave with
 * the list's item motion; the ⓘ's words unfold on the expand spring (LifePageParts); a note's words unfold on the expand spring; Play's label and the lines cross-fade. Reduced
 * motion: cross-fades.
 */
@Composable
fun VoiceNotesPane(core: MekaCore, onClose: () -> Unit, closeLabel: String = VoiceNoteRules.CLOSE) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberMekaHaptics()
    val reduced = Meka.reducedMotion
    val notes by VoiceNoteStore.notes.collectAsState()
    var playing by remember { mutableStateOf<String?>(null) }
    var player by remember { mutableStateOf<MediaPlayer?>(null) }
    var line by remember { mutableStateOf<String?>(null) }
    var undo by remember { mutableStateOf<VoiceNote?>(null) }
    var open by remember { mutableStateOf<String?>(null) }
    var making by remember { mutableStateOf<String?>(null) }
    var infoOpen by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        VoiceNoteStore.sweep(context, System.currentTimeMillis())
        VoiceNoteStore.load(context)
    }

    fun stopPlaying() {
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        playing = null
        VoiceNoteStore.clearPlayback(context)
    }

    DisposableEffect(Unit) { onDispose { stopPlaying() } }

    fun play(id: String) {
        if (playing == id) { haptics.tick(); stopPlaying(); return }
        stopPlaying()
        haptics.light()
        scope.launch {
            val f = VoiceNoteStore.playable(context, id)
            val p = f?.let { file ->
                runCatching {
                    MediaPlayer().apply {
                        setDataSource(file.path)
                        setOnCompletionListener { stopPlaying() }
                        prepare()
                        start()
                    }
                }.getOrNull()
            }
            if (p == null) { line = VoiceNoteRules.PLAY_FAILED; haptics.reject(); return@launch }
            player = p
            playing = id
        }
    }

    fun makeCards(note: VoiceNote) {
        if (making != null) return
        haptics.light()
        making = note.id
        scope.launch {
            // Slice 2: the words are tidied by the AI, which also pulls out the cards (and ideas for Someday).
            val read = runCatching { core.tidyVoiceNote(note.transcript, core.voiceNoteSubject(note.atMs)) }.getOrNull()
            val out = read?.cards
            val count = when (out) {
                is HandleOutcome.Cards -> { line = out.line + " · in Needs you"; out.cards.size }
                is HandleOutcome.NothingToDo -> { line = out.line; 0 }
                is HandleOutcome.Unavailable -> { line = out.line; null }
                null -> null
            }
            if (count != null || read?.tidy?.isNotEmpty() == true) VoiceNoteStore.update(context, note.id) { n ->
                n.copy(cards = count ?: n.cards, tidy = read?.tidy?.ifEmpty { null } ?: n.tidy, people = read?.people?.ifEmpty { null } ?: n.people)
            }
            making = null
        }
    }

    fun delete(note: VoiceNote) {
        haptics.tick()
        if (playing == note.id) stopPlaying()
        scope.launch {
            val gone = VoiceNoteStore.remove(context, note.id) ?: return@launch
            undo = gone
            line = "Deleted the note from " + core.voiceNoteRows(listOf(gone), onMac = false).first().title.substringBefore(" · ")
        }
    }

    val list = notes.orEmpty()
    // The quality gate (2026-10-23): days and times by the core's clock and zone, as the Mac's sheet already reads them
    // (they were the phone's own default zone and clock).
    val orderedRows = remember(list) { core.voiceNoteRows(list, onMac = false) }
    val rows = remember(orderedRows) { orderedRows.associateBy { it.id } }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(MekaSpace.gutter),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        item(key = "close") {
            // Found and fixing week 10, A9 (g17 1): Close in the strong ink, as on every page, never gold.
            PageClose(onClose, label = closeLabel)
        }
        // Walk-through 2026-12-01 A18: the Life page header, its ⓘ holding what happens to a recording (it sat open
        // at the foot); no + Add, a note being made from Capture or Talk.
        item(key = "title") {
            LifePageHeader(
                VoiceNoteRules.TITLE, VoiceNoteRules.NOTE, infoOpen,
                titleModifier = Modifier.sharedTitleInPane(SharedMotion.paneKey(MoreItem.VOICE_NOTES)).appear(rememberAppearance(0)),
                onInfo = { haptics.tick(); infoOpen = !infoOpen },
                onAdd = null,
            )
        }
        // A blank page says so once, in one raised card; with notes, the count and time recorded.
        item(key = "summary") {
            Crossfade(if (notes == null) null else list.isEmpty(), animationSpec = MekaMotion.appear(reduced), label = "voice-notes-summary") { empty ->
                when (empty) {
                    true -> LifeEmptyNote(VoiceNoteRules.EMPTY_LINE, VoiceNoteRules.EMPTY_HOW, Modifier.appear(rememberAppearance(1)))
                    false -> Text(LoneWordGlue.kept(VoiceNoteRules.summary(list)), style = MekaType.body, color = Meka.colors.textSecondary,
                        modifier = Modifier.appear(rememberAppearance(1)))
                    null -> Unit
                }
            }
        }
        item(key = "line") {
            Crossfade(line, animationSpec = MekaMotion.appear(reduced), label = "voice-notes-line") { l ->
                if (l != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                    Text(LoneWordGlue.kept(l), style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.weight(1f)
                        .semantics { liveRegion = LiveRegionMode.Polite })
                    val u = undo
                    if (u != null) {
                        UndoPill(Modifier.semantics { litGold = VoiceNoteGold.UNDO_IS_GOLD },
                            ink = if (VoiceNoteGold.UNDO_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary) {
                            haptics.tick()
                            scope.launch { VoiceNoteStore.restore(context, u); undo = null; line = "Put back" }
                        }
                    }
                }
            }
        }
        itemsIndexed(list, key = { _, n -> "vn-${n.id}" }) { i, n ->
            val row = rows[n.id] ?: return@itemsIndexed
            NoteRow(
                row, Modifier.animateItem().appear(rememberAppearance(2 + i)),
                expanded = open == n.id,
                playing = playing == n.id,
                canPlay = VoiceNoteStore.hasRecording(context, n.id),
                making = making == n.id,
                makeCardsGold = VoiceNoteGold.makeCardsIsGold(row, orderedRows),
                onExpand = { haptics.tick(); open = if (open == n.id) null else n.id },
                onPlay = { play(n.id) },
                onKeep = {
                    haptics.tick()
                    scope.launch { VoiceNoteStore.update(context, n.id) { it.copy(kept = !it.kept) } }
                },
                onMakeCards = { makeCards(n) },
                onDelete = { delete(n) },
            )
        }
    }
}

internal const val VOICE_NOTE_TITLE_TAG = "voice-note-title"
internal const val VOICE_NOTE_ACTIONS_TAG = "voice-note-actions"
internal const val VOICE_NOTE_CARD_TAG = "voice-note-card"
internal const val VOICE_NOTE_MORE_TAG = "voice-note-more"

/** Walk-through A31: a note's small grey lines: tertiary in Dark, the secondary ink in Light (tertiary is under 4.5:1 there). */
@Composable
private fun quietInk() = LightInk.small(Meka.colors, Meka.theme.isDark)

/**
 * Walk-through A31: a note's card is the surface on Light's off-white page (1.0:1), so in Light it gets a 1 dp edge in
 * the track ink; none in Dark.
 */
@Composable
private fun Modifier.lightEdge(): Modifier {
    val edge = LightInk.pillEdge(Meka.colors, Meka.theme.isDark) ?: return this
    return border(1.dp, edge, RoundedCornerShape(MekaRadius.m))
}

@Composable
private fun NoteRow(
    row: VoiceNoteRow,
    modifier: Modifier,
    expanded: Boolean,
    playing: Boolean,
    canPlay: Boolean,
    making: Boolean,
    makeCardsGold: Boolean,
    onExpand: () -> Unit,
    onPlay: () -> Unit,
    onKeep: () -> Unit,
    onMakeCards: () -> Unit,
    onDelete: () -> Unit,
) {
    val reduced = Meka.reducedMotion
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).lightEdge().background(Meka.colors.surface)
            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs).testTag(VOICE_NOTE_CARD_TAG),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
    ) {
        Column(
            // No rounded clip here (walk-through 2026-10-30, A1): the words sit flush with this area's edges, so a 16 dp
            // corner cut the first letter of the top line ("ιoday") and of the bottom one; the card's own clip shapes it.
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onExpand)
                .semantics(mergeDescendants = true) { contentDescription = row.title + ". " + row.text }
                // A note with no words is two short lines (~39 dp): the row still answers a 48 dp touch (quality gate).
                .minTouch(),
            verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
        ) {
            Text(row.title, style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.testTag(VOICE_NOTE_TITLE_TAG))
            // Found and fixing week 10, A2 (g17 6): a note cut at three lines says so ("Show all" under it, "Show less"
            // once open); the whole row is still the tap, so the cue needs no target of its own.
            var cut by remember(row.text) { mutableStateOf(false) }
            Text(
                LoneWordGlue.kept(row.text), style = MekaType.body, color = if (row.heard) Meka.colors.textPrimary else Meka.colors.textSecondary,
                maxLines = if (expanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis,
                onTextLayout = { if (!expanded) cut = it.hasVisualOverflow },
            )
            if (cut) {
                Text(VoiceNoteRules.moreLabel(expanded), style = MekaType.caption, color = Meka.colors.textSecondary,
                    modifier = Modifier.testTag(VOICE_NOTE_MORE_TAG))
            }
            row.peopleLine?.let { Text(LoneWordGlue.kept(it), style = MekaType.caption, color = Meka.colors.textSecondary) }
            row.cardsLine?.let { Text(LoneWordGlue.kept(it), style = MekaType.caption, color = quietInk()) }
        }
        AnimatedVisibility(
            expanded,
            enter = if (reduced) fadeIn(MekaMotion.appear(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false)),
            exit = if (reduced) fadeOut(MekaMotion.appear(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false)),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                // Slice 2: when the row shows the tidy note, his own words are kept under it.
                row.words?.let { w ->
                    Text(VoiceNoteRules.WORDS_LABEL, style = MekaType.caption, color = quietInk())
                    Text(w, style = MekaType.body, color = Meka.colors.textSecondary)
                }
                Text(LoneWordGlue.kept(row.keepLine), style = MekaType.caption, color = if (row.kept && VoiceNoteGold.KEPT_IS_GOLD) Meka.colors.accent else quietInk())
            }
        }
        // Week 3's walk-through (A27): each button keeps its 8 dp of padding inside its touch area, so the row bleeds
        // that much into the card's inset and the first button's word starts under the note's words, not 8 dp right of them.
        Row(Modifier.offset(x = -MekaSpace.xs).testTag(VOICE_NOTE_ACTIONS_TAG), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            if (canPlay) {
                Crossfade(playing, animationSpec = MekaMotion.appear(reduced), label = "voice-note-play") { p ->
                    Action(if (p) VoiceNoteRules.STOP_PLAYING else VoiceNoteRules.PLAY, accent = VoiceNoteGold.PLAY_IS_GOLD, spoken = (if (p) "Stop " else "Play ") + row.title, onClick = onPlay)
                }
            }
            if (row.canMakeCards) {
                Action(if (making) "Reading it…" else "✦ " + VoiceNoteRules.MAKE_CARDS, accent = makeCardsGold, spoken = "Make cards from the note of " + row.title, onClick = onMakeCards)
            }
            Action(if (row.kept) "Kept" else VoiceNoteRules.KEEP, accent = row.kept && VoiceNoteGold.KEPT_IS_GOLD,
                spoken = if (row.kept) VoiceNoteRules.UNKEEP else "Keep this note past 30 days", onClick = onKeep)
            Action(VoiceNoteRules.DELETE, accent = false, spoken = "Delete the note of " + row.title, onClick = onDelete)
        }
    }
}

/** One of a note's buttons: the accent for the page's one gold Make cards ([VoiceNoteGold]), else secondary ink (never the
 * tertiary grey of a caption, which read as switched off; walk-through 2026-11-02, A14). Marked for the one-gold check. */
@Composable
private fun Action(label: String, accent: Boolean, spoken: String, onClick: () -> Unit) {
    Text(
        label, style = MekaType.caption, color = if (accent) Meka.colors.accent else Meka.colors.textSecondary,
        modifier = Modifier.clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = spoken; litGold = accent }
            .minTouch().padding(horizontal = MekaSpace.xs),
    )
}
