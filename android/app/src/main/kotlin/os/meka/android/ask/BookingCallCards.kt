package os.meka.android.ask

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.MotionMath
import os.meka.android.designsystem.TouchPill
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.lightCardEdge
import os.meka.android.designsystem.rememberAppearance
import os.meka.core.domain.BookingCallRow
import os.meka.core.domain.CallRecordingRules
import os.meka.core.domain.BookingCallRules
import os.meka.core.domain.BookingLiveRules
import os.meka.core.domain.BookingNumberRules
import os.meka.core.domain.BookingWordLine
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.WorkingOnGold

/**
 * Obi on calls, slice 2a: one call card under CALLS FOR YOU (mockup `docs/design/calls/booking-call.dc.html`, Call
 * card): the business and its number line, the status (lit while it needs his tap), WHEN · WINDOW · PEOPLE tiles,
 * Party size − / +, OBI MAY SAY and OBI WON'T, the calendar · length · cost foot, why Call now is greyed when it is,
 * the server's result once the call is over, and Call now · Edit · Cancel. The words are the core's
 * [BookingCallRules.rows], the same as the Mac's.
 *
 * Slice 3: while Obi is on the call the card is the live view (the business · a clock that ticks each second, LIVE
 * WORDS with the last lines said, Hang up); once it's over the result card (the business · how long, WHEN · PEOPLE ·
 * NAME tiles, the result, In your calendar with Add to calendar, Read the call).
 *
 * Slice 3b: Take over beside Hang up (shown once his mobile is in About you): Obi tells them he's putting them through
 * and his mobile rings from the assistant's number; press 1 and the call is his.
 *
 * Slice 3c: Listen first in the row (same condition): his mobile rings, press 1 and he hears both sides, muted; the
 * status says when he's listening.
 *
 * Motion: the card resizes on the expand spring when its state changes (reduced motion: no resize); each new live line
 * fades in on the appear curve; the pane staggers it in with the rest.
 *
 * Found and fixing, week 8, A15: a button is gold only when it is the page's [lead] ([WorkingOnGold]); the rest is ink.
 */
@Composable
fun BookingCallCard(
    r: BookingCallRow, lead: String, modifier: Modifier,
    onPeople: (Int) -> Unit, onCall: () -> Unit, onEdit: () -> Unit, onCancel: () -> Unit,
    onHangUp: () -> Unit = {}, onAddToCalendar: () -> Unit = {}, onRead: () -> Unit = {}, onTakeOver: () -> Unit = {},
    onListen: () -> Unit = {}, onTryAgain: () -> Unit = {}, onUseFound: () -> Unit = {},
    /** Recordings with both voices, slice 2: the call's recording for ▶ Play, fetched when tapped. */
    audio: suspend (String) -> ByteArray? = { null },
) {
    val reduced = Meka.reducedMotion
    fun gold(act: String) = lead == WorkingOnGold.key(r.id, act)
    Column(
        modifier.fillMaxWidth().padding(top = MekaSpace.xs).clip(RoundedCornerShape(MekaRadius.m))
            .background(Meka.colors.surfaceRaised).lightCardEdge(RoundedCornerShape(MekaRadius.m)).padding(MekaSpace.m)
            .let { if (reduced) it else it.animateContentSize(MekaMotion.expand(false)) }
            .semantics(mergeDescendants = false) { contentDescription = r.spoken }
            .testTag("call-card"),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
    ) {
        Text(LoneWordGlue.kept(r.status).uppercase(), style = MekaType.sectionLabel,
            color = if (r.needsYou) Meka.colors.textPrimary else Meka.colors.textTertiary)
        Text(r.business, style = MekaType.itemTitle, color = Meka.colors.textPrimary, modifier = Modifier.semantics { heading() })
        if (r.live) {
            LiveView(r, onHangUp, onTakeOver, onListen)
            return@Column
        }
        if (!r.showBrief) {
            ResultView(r, ::gold, onAddToCalendar, onRead, onTryAgain, audio)
            return@Column
        }
        Text(LoneWordGlue.kept(r.numberLine), style = MekaType.caption,
            color = if (r.numberOk) Meka.colors.textSecondary else Meka.colors.textTertiary, modifier = Modifier.testTag("call-number"))
        // The number looked up: Obi's find goes on the card only by this tap; Call now still comes after.
        if (r.canUseFound) {
            LeadPill(BookingNumberRules.USE, gold(BookingNumberRules.USE), spoken = "${BookingNumberRules.USE}: ${r.business}",
                modifier = Modifier.testTag("call-use-found"), onClick = onUseFound)
        }
        Text(LoneWordGlue.kept(r.what), style = MekaType.body, color = Meka.colors.textSecondary)
        CallTiles(listOf(
            BookingCallRules.WHEN to r.whenTile, BookingCallRules.WINDOW to r.windowTile, BookingCallRules.PEOPLE to r.peopleTile,
        ))
        // Walk-through A30 (2026-11-15): the − / + sit under the PEOPLE tile they change, with no "Party size" line
        // repeating it; TalkBack still says "One fewer person" / "One more person".
        if (r.canChangePeople) {
            val n = r.peopleTile.toIntOrNull() ?: 1
            Row(Modifier.fillMaxWidth().testTag("call-people-steps"), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs, Alignment.End)) {
                LeadPill("−", gold = false, spoken = "One fewer person", modifier = Modifier.testTag("call-less")) {
                    if (n > 1) onPeople(n - 1)
                }
                LeadPill("+", gold = false, spoken = "One more person", modifier = Modifier.testTag("call-more")) {
                    if (n < BookingCallRules.MAX_PEOPLE) onPeople(n + 1)
                }
            }
        }
        r.note?.let { Text(LoneWordGlue.kept("Ask for: $it"), style = MekaType.caption, color = Meka.colors.textSecondary) }
        Text(BookingCallRules.MAY_SAY.uppercase(), style = MekaType.sectionLabel, color = Meka.colors.textTertiary,
            modifier = Modifier.padding(top = MekaSpace.xs))
        r.maySay.forEach { Text("· $it", style = MekaType.caption, color = Meka.colors.textSecondary) }
        Text(BookingCallRules.WONT.uppercase(), style = MekaType.sectionLabel, color = Meka.colors.textTertiary,
            modifier = Modifier.padding(top = MekaSpace.xs))
        r.wont.forEach { Text("· $it", style = MekaType.caption, color = Meka.colors.textSecondary) }
        r.foot?.let {
            Text(LoneWordGlue.kept(it), style = MekaType.caption, color = Meka.colors.textTertiary,
                modifier = Modifier.padding(top = MekaSpace.xs).testTag("call-foot"))
        }
        r.result?.let { Text(LoneWordGlue.kept(it), style = MekaType.body, color = Meka.colors.textPrimary, modifier = Modifier.testTag("call-result")) }
        r.blocked?.let { Text(LoneWordGlue.kept(it), style = MekaType.caption, color = Meka.colors.textPrimary, modifier = Modifier.testTag("call-blocked")) }
        Row(Modifier.fillMaxWidth().padding(top = MekaSpace.xs), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs, Alignment.End),
            verticalAlignment = Alignment.CenterVertically) {
            if (r.canCancel) {
                TouchPill(BookingCallRules.CANCEL, Meka.colors.surface, Meka.colors.textSecondary, spoken = "${BookingCallRules.CANCEL}: ${r.business}", onClick = onCancel)
            }
            if (r.canEdit) {
                LeadPill(BookingCallRules.EDIT, gold(BookingCallRules.EDIT), spoken = "${BookingCallRules.EDIT}: ${r.business}",
                    modifier = Modifier.testTag("call-edit"), onClick = onEdit)
            }
            if (r.canEdit) {
                val lit = gold(BookingCallRules.CALL_NOW)
                TouchPill(
                    BookingCallRules.CALL_NOW,
                    if (lit) Meka.colors.accent else Meka.colors.surface,
                    if (lit) Meka.colors.onAccent else if (r.canCall) Meka.colors.textPrimary else Meka.colors.textTertiary,
                    spoken = "${BookingCallRules.CALL_NOW}: ${r.business}", modifier = Modifier.testTag("call-now").semantics { litGold = lit },
                ) { if (r.canCall) onCall() }
            }
        }
    }
}

/** Slice 3: the live view: the clock, LIVE WORDS (Obi's name in the strong ink), Listen (3c), Take over (3b) and Hang up. */
@Composable
private fun LiveView(r: BookingCallRow, onHangUp: () -> Unit, onTakeOver: () -> Unit, onListen: () -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(r.id) {
        while (true) { now = System.currentTimeMillis(); kotlinx.coroutines.delay(1_000) }
    }
    Text(BookingLiveRules.liveLine(r.business, r.liveSinceMs, now), style = MekaType.caption, color = Meka.colors.textSecondary,
        modifier = Modifier.testTag("call-clock"))
    Text(BookingLiveRules.LIVE_WORDS.uppercase(), style = MekaType.sectionLabel, color = Meka.colors.textTertiary,
        modifier = Modifier.padding(top = MekaSpace.xs))
    if (r.liveWords.isEmpty()) {
        Text(LoneWordGlue.kept(BookingLiveRules.WAITING_WORDS), style = MekaType.caption, color = Meka.colors.textTertiary)
    }
    Words(r.liveWords, "call-live-words")
    if (r.canHangUp) {
        Row(Modifier.fillMaxWidth().padding(top = MekaSpace.xs), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs, Alignment.End)) {
            if (r.canListen) {
                TouchPill(BookingLiveRules.LISTEN, Meka.colors.surface, Meka.colors.textPrimary, spoken = "${BookingLiveRules.LISTEN}: ${r.business}",
                    modifier = Modifier.testTag("call-listen"), onClick = onListen)
            }
            if (r.canTakeOver) {
                LeadPill(BookingLiveRules.TAKE_OVER, gold = false, spoken = "${BookingLiveRules.TAKE_OVER}: ${r.business}",
                    modifier = Modifier.testTag("call-take-over"), onClick = onTakeOver)
            }
            TouchPill(BookingLiveRules.HANG_UP, Meka.colors.critical, Meka.colors.onAccent, spoken = "${BookingLiveRules.HANG_UP}: ${r.business}",
                modifier = Modifier.testTag("call-hang-up"), onClick = onHangUp)
        }
    }
}

/** The call's lines: who in a small label (Obi in the strong ink), what was said under it. */
@Composable
private fun Words(lines: List<BookingWordLine>, tag: String) {
    Column(Modifier.fillMaxWidth().testTag(tag), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        lines.forEachIndexed { i, l ->
            // Keyed by its place so a line already shown doesn't fade in again when the next one comes.
            androidx.compose.runtime.key(i) {
                Column(Modifier.appear(rememberAppearance(0))) {
                    Text(l.who.uppercase(), style = MekaType.sectionLabel, color = if (l.obi) Meka.colors.textPrimary else Meka.colors.textTertiary)
                    Text(LoneWordGlue.kept(l.text), style = MekaType.body, color = Meka.colors.textPrimary)
                }
            }
        }
    }
}

/** Slice 3: the result card: how long, the tiles, the result line, the calendar row and Read the call. */
@Composable
private fun ResultView(
    r: BookingCallRow, gold: (String) -> Boolean, onAddToCalendar: () -> Unit, onRead: () -> Unit, onTryAgain: () -> Unit,
    audio: suspend (String) -> ByteArray? = { null },
) {
    r.lengthOnCard?.let { Text(LoneWordGlue.kept(it), style = MekaType.caption, color = Meka.colors.textSecondary) }
    if (r.resultTiles.isNotEmpty()) {
        CallTiles(r.resultTiles.map { it.label to it.value })
    }
    r.resultOnCard?.let {
        Text(LoneWordGlue.kept(it), style = MekaType.body, color = Meka.colors.textPrimary,
            modifier = Modifier.padding(top = MekaSpace.xs).testTag("call-result"))
    }
    r.calendarLine?.let { line ->
        Row(Modifier.fillMaxWidth().padding(top = MekaSpace.xs).clip(RoundedCornerShape(MekaRadius.s)).background(Meka.colors.surface)
            .padding(MekaSpace.xs), verticalAlignment = Alignment.CenterVertically) {
            Text(LoneWordGlue.kept(line), style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.weight(1f))
            when {
                r.addedToCalendar -> Text(BookingLiveRules.ADDED, style = MekaType.caption, color = Meka.colors.success,
                    modifier = Modifier.testTag("call-added"))
                r.canAddToCalendar -> LeadPill(BookingLiveRules.ADD_TO_CALENDAR, gold(BookingLiveRules.ADD_TO_CALENDAR),
                    spoken = "${BookingLiveRules.ADD_TO_CALENDAR}: ${r.business}", modifier = Modifier.testTag("call-add-calendar"), onClick = onAddToCalendar)
            }
        }
    }
    // Recordings with both voices, slice 2: the whole call, Obi and them, played from memory (the voice message player).
    if (r.canPlay) {
        Column(Modifier.fillMaxWidth().padding(top = MekaSpace.xs).testTag("call-recording")) {
            Text(CallRecordingRules.BOOKING_LABEL.uppercase(), style = MekaType.sectionLabel, color = Meka.colors.textTertiary)
            os.meka.android.work.VoiceMessagePlayer(
                r.id, audio, spokenWhat = CallRecordingRules.BOOKING_SPOKEN, ink = Meka.colors.textPrimary,
                // Slice 3: who's speaking along the words, when the call's words carry their times.
                speakingAt = if (r.transcriptAtMs.isEmpty()) null else { ms -> CallRecordingRules.speaking(r.transcript, r.transcriptAtMs, ms) },
            )
            Text(LoneWordGlue.kept(CallRecordingRules.BOOKING_FOOT), style = MekaType.caption, color = Meka.colors.textTertiary)
        }
    }
    r.calledBackLine?.let {
        Text(LoneWordGlue.kept(it), style = MekaType.caption, color = Meka.colors.textPrimary,
            modifier = Modifier.padding(top = MekaSpace.xs).testTag("call-called-back"))
    }
    r.triedAgainLine?.let {
        Text(LoneWordGlue.kept(it), style = MekaType.caption, color = Meka.colors.textTertiary,
            modifier = Modifier.padding(top = MekaSpace.xs).testTag("call-tried-again"))
    }
    if (r.canRead || r.canTryAgain) {
        // Try again sits last, gold when it is the page's lead: the one thing to act on when a call wasn't booked.
        Row(Modifier.fillMaxWidth().padding(top = MekaSpace.xs), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs, Alignment.End)) {
            if (r.canRead) {
                LeadPill(BookingLiveRules.READ, gold = false, spoken = "${BookingLiveRules.READ}: ${r.business}",
                    modifier = Modifier.testTag("call-read"), onClick = onRead)
            }
            if (r.canTryAgain) {
                LeadPill(BookingCallRules.TRY_AGAIN, gold(BookingCallRules.TRY_AGAIN), spoken = "${BookingCallRules.TRY_AGAIN}: ${r.business}",
                    modifier = Modifier.testTag("call-try-again"), onClick = onTryAgain)
            }
        }
    }
}

/**
 * Read the call: the whole call in words, Obi's lines and theirs, with how long it's kept. Motion: the scrim fades
 * and the sheet rises on the expand spring; reduced motion cross-fades.
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
fun BookingCallWordsSheet(row: BookingCallRow?, onClose: () -> Unit) {
    val reduced = Meka.reducedMotion
    BackHandler(enabled = row != null, onBack = onClose)
    AnimatedVisibility(visible = row != null, enter = fadeIn(MekaMotion.appear(reduced)), exit = fadeOut(MekaMotion.appear(reduced))) {
        val r = row ?: return@AnimatedVisibility
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = MotionMath.scrimAlpha(1f)))
                    .pointerInput(Unit) { detectTapGestures { onClose() } }
                    .semantics { contentDescription = "Close ${BookingLiveRules.READ_TITLE}" },
            )
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth()
                    .animateEnterExit(
                        enter = if (reduced) fadeIn(MekaMotion.expand(true)) else slideInVertically(MekaMotion.expand(false)) { it / 3 },
                        exit = if (reduced) fadeOut(MekaMotion.expand(true)) else slideOutVertically(MekaMotion.expand(false)) { it / 3 },
                    )
                    .clip(RoundedCornerShape(topStart = MekaRadius.l, topEnd = MekaRadius.l))
                    .background(Meka.colors.surface)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .heightIn(max = 620.dp)
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(MekaSpace.m)
                    .testTag("call-words-sheet"),
                verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
            ) {
                Text(BookingLiveRules.READ_TITLE, style = MekaType.nowTitle, color = Meka.colors.textPrimary, modifier = Modifier.semantics { heading() })
                Text(listOfNotNull(r.lengthLine ?: r.business, r.result).joinToString(" · ").let { LoneWordGlue.kept(it) },
                    style = MekaType.caption, color = Meka.colors.textSecondary)
                Words(r.transcript, "call-transcript")
                Text(LoneWordGlue.kept(BookingLiveRules.READ_FOOT), style = MekaType.caption, color = Meka.colors.textTertiary,
                    modifier = Modifier.padding(top = MekaSpace.xs))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TouchPill(BookingLiveRules.CLOSE, Meka.colors.surfaceRaised, Meka.colors.textPrimary, onClick = onClose)
                }
            }
        }
    }
}

/**
 * A card's tiles in one row, one size (walk-through A30, 2026-11-15): every figure is drawn at the largest step from
 * body down to 10 sp at which all of them fit their tile on one line ("19:00–20:00" never split at the dash), so
 * WINDOW's figure is never smaller than WHEN's and PEOPLE's and the three tiles stand the same height.
 */
@Composable
private fun CallTiles(tiles: List<Pair<String, String>>) {
    if (tiles.isEmpty()) return
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = MekaSpace.xs)) {
        val gap = MekaSpace.xs
        val inner = with(density) { ((maxWidth - gap * (tiles.size - 1)) / tiles.size - MekaSpace.xs * 2).toPx() }
        val body = MekaType.body
        val size = remember(tiles, inner, body) {
            TileSizing.shared(body.fontSize.value, MIN_TILE_SP, TILE_STEP_SP) { f ->
                tiles.maxOf { (_, v) -> measurer.measure(v, body.copy(fontSize = f.sp), maxLines = 1, softWrap = false).size.width.toFloat() } <= inner // type: ok
            }
        }
        val style = body.copy(fontSize = size.sp, lineHeight = body.lineHeight, color = Meka.colors.textPrimary) // type: ok (one size for the row)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
            tiles.forEach { (label, value) ->
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(MekaRadius.s)).background(Meka.colors.surface).padding(MekaSpace.xs)
                        .testTag("call-tile"),
                    verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
                ) {
                    Text(label.uppercase(), style = MekaType.sectionLabel, color = Meka.colors.textTertiary, maxLines = 1)
                    BasicText(value, style = style, maxLines = 1, softWrap = false, modifier = Modifier.testTag("call-tile-value"))
                }
            }
        }
    }
}

private const val MIN_TILE_SP = 10f
private const val TILE_STEP_SP = 0.5f

/** The one size a row of tiles is drawn at: the largest step from [max] down to [min] at which [fits]; [min] if none. */
internal object TileSizing {
    fun shared(max: Float, min: Float, step: Float, fits: (Float) -> Boolean): Float {
        var s = max
        while (s > min) {
            if (fits(s)) return s
            s -= step
        }
        return min
    }
}

/**
 * Edit the call card: who to ring, their number (checked on Call now) and anything Obi should ask for. Motion: the
 * scrim fades and the sheet rises on the expand spring; reduced motion cross-fades.
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
fun BookingCallEditSheet(row: BookingCallRow?, onClose: () -> Unit, onSave: (business: String, number: String, note: String) -> Unit) {
    val reduced = Meka.reducedMotion
    BackHandler(enabled = row != null, onBack = onClose)
    AnimatedVisibility(visible = row != null, enter = fadeIn(MekaMotion.appear(reduced)), exit = fadeOut(MekaMotion.appear(reduced))) {
        val r = row ?: return@AnimatedVisibility
        var business by remember(r.id) { mutableStateOf(r.business) }
        var number by remember(r.id) { mutableStateOf(if (r.numberOk) r.numberLine.substringBefore(" · ") else "") }
        var note by remember(r.id) { mutableStateOf(r.note.orEmpty()) }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = MotionMath.scrimAlpha(1f)))
                    .pointerInput(Unit) { detectTapGestures { onClose() } }
                    .semantics { contentDescription = "Close ${BookingCallRules.EDIT_TITLE}" },
            )
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth()
                    .animateEnterExit(
                        enter = if (reduced) fadeIn(MekaMotion.expand(true)) else slideInVertically(MekaMotion.expand(false)) { it / 3 },
                        exit = if (reduced) fadeOut(MekaMotion.expand(true)) else slideOutVertically(MekaMotion.expand(false)) { it / 3 },
                    )
                    .clip(RoundedCornerShape(topStart = MekaRadius.l, topEnd = MekaRadius.l))
                    .background(Meka.colors.surface)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .heightIn(max = 560.dp)
                    .navigationBarsPadding().imePadding()
                    .padding(MekaSpace.m)
                    .testTag("call-edit-sheet"),
                verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
            ) {
                Text(BookingCallRules.EDIT_TITLE, style = MekaType.nowTitle, color = Meka.colors.textPrimary, modifier = Modifier.semantics { heading() })
                Field(BookingCallRules.EDIT_BUSINESS, business, "", KeyboardType.Text, BookingCallRules.MAX_BUSINESS, "call-edit-business") { business = it }
                Field(BookingCallRules.EDIT_NUMBER, number, "01234 567890", KeyboardType.Phone, 24, "call-edit-number") { number = it }
                Field(BookingCallRules.EDIT_NOTE, note, BookingCallRules.EDIT_NOTE_HINT, KeyboardType.Text, BookingCallRules.MAX_NOTE, "call-edit-note") { note = it }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically) {
                    TouchPill(BookingCallRules.CANCEL, Meka.colors.surfaceRaised, Meka.colors.textSecondary, onClick = onClose)
                    TouchPill(BookingCallRules.SAVE, Meka.colors.accent, Meka.colors.onAccent, modifier = Modifier.testTag("call-edit-save")) {
                        onSave(business, number, note)
                    }
                }
            }
        }
    }
}

@Composable
private fun Field(label: String, value: String, hint: String, type: KeyboardType, max: Int, tag: String, onChange: (String) -> Unit) {
    Text(label, style = MekaType.caption, color = Meka.colors.textSecondary)
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised)
            .padding(horizontal = MekaSpace.l, vertical = MekaSpace.m),
    ) {
        if (value.isEmpty() && hint.isNotEmpty()) Text(hint, style = MekaType.body, color = Meka.colors.textTertiary)
        BasicTextField(
            value = value,
            onValueChange = { onChange(it.take(max)) },
            singleLine = true,
            textStyle = MekaType.body.copy(color = Meka.colors.textPrimary),
            cursorBrush = SolidColor(Meka.colors.accent),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, keyboardType = type, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = label }.testTag(tag),
        )
    }
}
