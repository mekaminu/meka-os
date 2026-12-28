package os.meka.android.ask

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.capture.CaptureListener
import os.meka.android.capture.ListeningLine
import os.meka.android.capture.VoiceNoteRecorder
import os.meka.android.lists.Field
import androidx.compose.ui.graphics.compositeOver
import os.meka.core.domain.MoneyChat
import os.meka.core.domain.MoneyChatGold
import os.meka.core.domain.MoneyTabGold
import os.meka.core.domain.MoneyChatAction
import os.meka.core.domain.MoneyChatObi
import os.meka.core.domain.MoneyChatSpoken
import os.meka.core.domain.MoneyChatTurn
import os.meka.core.domain.TalkProblem

/**
 * Money redesign, **Ask Obi** (mockup `docs/design/money/`, v4, approved 2026-10-25), slice 1: the bar under the tabs on
 * every Money tab, and what its sheet holds: the turns (his question on the right, Obi's answer on the left with its
 * buttons, and "Obi's answer · …" under one his AI wrote, slice 2), the "Try" questions from his own numbers, the field and the one foot line. Every word is the core's
 * ([MoneyChat]); answers are worked out on the device.
 *
 * Motion: the sheet rises on the expand spring ([MoneyDetailSheet]); each new turn appears on the appear spring (a fade
 * with reduced motion); the bar and every button press like every control.
 */
/** The Ask Obi bar's drawn words and whether they're cut (read by MoneyChatScreensTest; never spoken). */
val AskBarShown = SemanticsPropertyKey<String>("AskBarShown")
val AskBarCut = SemanticsPropertyKey<Boolean>("AskBarCut")

@Composable
internal fun MoneyAskBar(
    modifier: Modifier = Modifier,
    onMic: () -> Unit = {},
    /** Your team, slice 3: the same bar says "Ask the team…" at the foot of Your team. */
    text: String = MoneyChat.BAR,
    /** A14: shown whole instead of [text] when [text] doesn't fit on one line (null: [text] ends in "…"). */
    short: String? = if (text == MoneyChat.BAR) MoneyChat.BAR_SHORT else null,
    spoken: String = MoneyChat.BAR_SPOKEN,
    micSpoken: String = MoneyChatSpoken.MIC_SPOKEN,
    tag: String = "money-ask-bar",
    micTag: String = "money-ask-mic",
    /** Money's tabs each have their own gold lead, so there the mic is in ink (week 8, A15, core SpendingGold). */
    micGold: Boolean = true,
    onOpen: () -> Unit,
) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.l))
            .border(1.dp, Meka.colors.hairline, RoundedCornerShape(MekaRadius.l))
            .background(Meka.colors.background),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // A14: the words drawn and whether they're cut, for the screen tests (the bar's semantics are its spoken label).
        var useShort by remember(text, short) { mutableStateOf(false) }
        var cut by remember(text, short) { mutableStateOf(false) }
        Row(
            Modifier.weight(1f).testTag(tag)
                .clickable(role = Role.Button, onClick = onOpen)
                .clearAndSetSemantics {
                    contentDescription = spoken; role = Role.Button
                    this[AskBarShown] = if (useShort && short != null) short else text
                    this[AskBarCut] = cut
                }
                .minTouch().padding(start = MekaSpace.m, end = MekaSpace.xs, top = MekaSpace.xs, bottom = MekaSpace.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs),
        ) {
            ObiDot()
            // Walk-through 2026-11-15 A14: on the folded Fold the two questions stopped at "“What" with nothing after it;
            // when the line doesn't fit, the first question is shown whole instead.
            val shown = if (useShort && short != null) short else text
            Text(
                shown, style = MekaType.itemMeta, color = Meka.colors.textSecondary,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                onTextLayout = { r ->
                    val over = r.hasVisualOverflow || r.isLineEllipsized(0)
                    if (!useShort && short != null && over) useShort = true
                    cut = over
                },
            )
        }
        // Slice 3: the mockup's mic: opens Obi · money already listening.
        Box(
            Modifier.testTag(micTag).clip(CircleShape)
                .clickable(role = Role.Button, onClick = onMic)
                .clearAndSetSemantics { contentDescription = micSpoken; role = Role.Button; litGold = micGold }
                // Walk-through 2026-11-02 A8: a full finger-sized round target, not the glyph's width.
                .size(MekaSpace.touch),
            contentAlignment = Alignment.Center,
        ) { MicGlyph(spendInk(micGold)) }
    }
}

/** The mockup's line mic (24-unit box): the capsule, the cradle and the stand, stroked in [color]. */
@Composable
internal fun MicGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier.size(18.dp)) {
        val u = size.width / 24f
        val stroke = Stroke(width = 2f * u, cap = StrokeCap.Round)
        drawRoundRect(color, topLeft = Offset(9f * u, 3f * u), size = Size(6f * u, 12f * u), cornerRadius = CornerRadius(3f * u), style = stroke)
        drawArc(color, startAngle = 0f, sweepAngle = 180f, useCenter = false, topLeft = Offset(5f * u, 4f * u), size = Size(14f * u, 14f * u), style = stroke)
        drawLine(color, Offset(12f * u, 18f * u), Offset(12f * u, 21f * u), strokeWidth = 2f * u, cap = StrokeCap.Round)
    }
}

/** Obi's small gold orb (the mockup's dot beside "Ask Obi" and the sheet's title). */
@Composable
private fun ObiDot() {
    val a = Meka.colors.accent
    Box(Modifier.size(MekaSpace.l).clip(CircleShape).background(Brush.radialGradient(listOf(a, a.copy(alpha = 0.45f)))))
}

/** The sheet's insides: the turns (or Obi's hello), the Try chips and the field; the privacy line is the sheet's foot. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MoneyChatContent(
    turns: List<MoneyChatTurn>, suggestions: List<String>, working: Boolean,
    onAsk: (String) -> Unit, onAction: (MoneyChatAction) -> Unit,
    listenNow: Boolean = false, onListenTaken: () -> Unit = {},
) {
    var typed by rememberSaveable { mutableStateOf("") }
    // Slice 3: the 🎙 listens in the sheet as Capture does (his words in the field as he speaks; 0.6 s after his last
    // word they're tidied and asked). Nothing is recorded or kept.
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var problem by remember { mutableStateOf<String?>(null) }
    val ask by rememberUpdatedState(onAsk)
    val listener = remember {
        CaptureListener(
            context, scope,
            onHeard = { words, _, _ ->
                val q = MoneyChatSpoken.question(words)
                if (q == null) problem = MoneyChatSpoken.NOTHING else { typed = ""; ask(q) }
            },
            onNothing = { line -> typed = ""; problem = line ?: MoneyChatSpoken.NOTHING },
        )
    }
    DisposableEffect(Unit) { onDispose { listener.release() } }
    LaunchedEffect(listener.partial) { if (listener.listening && listener.partial.isNotBlank()) typed = listener.partial }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) { problem = null; listener.start() } else problem = TalkProblem.NO_PERMISSION.line
    }
    val listen: () -> Unit = {
        when {
            listener.listening -> listener.finishNow()
            working -> {}
            !VoiceNoteRecorder.micAllowed(context) -> askMic.launch(Manifest.permission.RECORD_AUDIO)
            else -> { problem = null; typed = ""; listener.start() }
        }
    }
    LaunchedEffect(listenNow) { if (listenNow) { onListenTaken(); listen() } }
    Column(Modifier.fillMaxWidth().testTag("money-chat"), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        if (turns.isEmpty()) Bubble(MoneyChat.HELLO, mine = false, Modifier.appear(rememberAppearance(1)))
        turns.forEachIndexed { i, t ->
            key(i, t.question) {
                Column(Modifier.fillMaxWidth().appear(rememberAppearance(0)), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                    Bubble(t.question, mine = true, Modifier.align(Alignment.End).testTag("money-chat-question-$i"))
                    Bubble(t.text, mine = false, Modifier.testTag("money-chat-answer-$i"))
                    if (t.byObi) {
                        Text(moneyShown(MoneyChatObi.BY), style = MekaType.caption, color = Meka.colors.textTertiary,
                            modifier = Modifier.padding(start = MekaSpace.xs).testTag("money-chat-by-$i"))
                    }
                    if (t.actions.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                            // Week 9 A15 (g03 8): only the latest answer's first button is gold; the rest are the strong ink.
                            t.actions.forEachIndexed { j, a ->
                                ActionPill(a.label, "money-chat-act-${a.kind}-$i", gold = MoneyChatGold.actionIsGold(turns, i, j)) { onAction(a) }
                            }
                        }
                    }
                }
            }
        }
        if (working) {
            Text(moneyShown(MoneyChat.WORKING), style = MekaType.caption, color = Meka.colors.textTertiary,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        // The Try chips leave out a question already asked (walk-through A19).
        val tries = MoneyChat.tries(suggestions, turns)
        if (tries.isNotEmpty()) {
            Text(moneyShown(MoneyChat.TRY), style = MekaType.caption, color = Meka.colors.textTertiary, modifier = Modifier.padding(top = MekaSpace.xs))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                tries.forEachIndexed { i, q ->
                    Text(q, style = MekaType.caption, color = Meka.colors.textPrimary,
                        modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.surfaceRaised)
                            .clickable(role = Role.Button) { onAsk(q) }.minTouch()
                            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs).testTag("money-chat-try-$i"))
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            Field(MoneyChat.FIELD, modifier = Modifier.weight(1f).testTag("money-chat-field"), value = typed, onValue = { typed = it }) { q ->
                typed = ""; onAsk(q)
            }
            val on = listener.listening
            Box(
                // Walk-through 2026-11-02 A8: the mic was only minTouch's height, so its width was the 18 dp glyph and the
                // circle a ~17 dp sliver against the field. Now a 48 dp circle that never gives way to the field.
                Modifier.testTag("money-chat-mic").size(MekaSpace.touch).clip(CircleShape)
                    .background(if (on) Meka.colors.accent else Meka.colors.surfaceRaised)
                    .clickable(role = Role.Button, onClick = listen)
                    .clearAndSetSemantics {
                        contentDescription = if (on) MoneyChatSpoken.MIC_DONE else MoneyChatSpoken.MIC_SPOKEN; role = Role.Button
                        litGold = on || MoneyChatGold.MIC_IS_GOLD
                    },
                contentAlignment = Alignment.Center,
            ) {
                // Week 9 A15 (g03 8): the mic at rest is the strong ink; it fills gold only while it listens.
                MicGlyph(if (on) Meka.colors.onAccent else if (MoneyChatGold.MIC_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary)
            }
        }
        if (listener.listening) {
            Box(Modifier.testTag("money-chat-listening")) { ListeningLine(listener.engine, listener.resting, listener.level, Meka.reducedMotion) }
        }
        problem?.takeIf { !listener.listening }?.let { p ->
            Text(moneyShown(p), style = MekaType.caption, color = Meka.colors.textSecondary,
                modifier = Modifier.testTag("money-chat-heard").semantics { liveRegion = LiveRegionMode.Polite })
        }
        // Found and fixing week 9, A5 (g03 8): the privacy line (MoneyChat.FOOT) is the sheet's foot line over Done, not the
        // end of these scrolling turns, where Done's edge cut it.
    }
}

@Composable
private fun Bubble(text: String, mine: Boolean, modifier: Modifier = Modifier) {
    val shape = if (mine) RoundedCornerShape(MekaRadius.l, MekaRadius.l, MekaSpace.xxs, MekaRadius.l)
    else RoundedCornerShape(MekaRadius.l, MekaRadius.l, MekaRadius.l, MekaSpace.xxs)
    // Walk-through A28 slice 5: his question and Obi's answer wrap whole ("for 6 / months?" left a word alone).
    Text(
        moneyShown(text), style = MekaType.body, color = Meka.colors.textPrimary,
        modifier = modifier.widthIn(max = 480.dp).clip(shape)
            // Week 10 A9 (g04 6): his question on a quiet strong-ink tint, not gold, so the chat keeps MoneyChatGold's one.
            .semantics { if (mine) litGold = MoneyTabGold.QUESTION_IS_GOLD }
            .background(if (mine) (if (MoneyTabGold.QUESTION_IS_GOLD) Meka.colors.accent.copy(alpha = 0.16f) else Meka.colors.textPrimary.copy(alpha = 0.10f).compositeOver(Meka.colors.surface)) else Meka.colors.surfaceRaised)
            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
    )
}

@Composable
private fun ActionPill(label: String, tag: String, gold: Boolean, onClick: () -> Unit) {
    Text(label, style = MekaType.metaStrong, color = if (gold) Meka.colors.accent else Meka.colors.textPrimary,
        modifier = Modifier.semantics { litGold = gold }.clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.surfaceRaised)
            .clickable(role = Role.Button, onClick = onClick).minTouch()
            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs).testTag(tag))
}
