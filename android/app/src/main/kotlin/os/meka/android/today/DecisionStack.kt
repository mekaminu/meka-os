package os.meka.android.today

import os.meka.android.designsystem.containerOrigin
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.MotionMath
import os.meka.android.designsystem.SwipeActionIcon
import os.meka.android.designsystem.SwipeGlyph
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.lists.fold
import os.meka.android.lists.unfold
import os.meka.core.domain.BoardFeedRules
import os.meka.core.domain.DecisionCard
import os.meka.core.domain.FeedDay
import os.meka.core.domain.DecisionEffect
import os.meka.core.domain.DecisionMove
import os.meka.core.domain.NeedsYouStackRules
import kotlin.math.abs

/**
 * Needs you as a swipeable stack (four tabs, slice 2). The top card follows the finger: right = yes/do, left = later,
 * up = open. Past the threshold its label pops with a tick haptic; letting go does it with a light haptic. Done,
 * Tomorrow and Later fly the card off the way it went and the next one rises; Open and Choose spring it back and open
 * the task (or Lists). Two cards peek out behind. Buttons under the card and screen-reader actions do the same.
 * Reduced motion: no tilt or flight; the card fades out and the next one is there.
 */
@Composable
fun DecisionStackView(
    cards: List<DecisionCard>,
    onMove: (DecisionCard, DecisionMove) -> Unit,
    modifier: Modifier = Modifier,
    /** Week board item (5) part 3: the days To a day… offers under an overdue or due-today card (tomorrow on). */
    toDays: () -> List<FeedDay> = { emptyList() },
    /** A day chip tapped under the top card: its task goes to that day of the Board; Undo on the bar. */
    onToDay: (DecisionCard, Long) -> Unit = { _, _ -> },
) {
    // Cards already done or snoozed stay hidden until the core drops them (a frame or two), so they don't flash back.
    var gone by remember { mutableStateOf(emptySet<String>()) }
    val ids = cards.map { it.id }.toSet()
    LaunchedEffect(ids) { gone = gone.intersect(ids) }
    // If the core never drops one (the change failed), it comes back rather than staying hidden.
    LaunchedEffect(gone) { if (gone.isNotEmpty()) { delay(2_000); gone = emptySet() } }
    val shown = cards.filter { it.id !in gone }
    val top = shown.firstOrNull() ?: return

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MekaSpace.m)) {
        // The top card hugs its words (the gate's Needs you re-shot: a fixed 196 dp left a tall empty band under a short
        // card); the cards behind take its height so the pile stays even.
        var topHeightPx by remember { mutableIntStateOf(0) }
        val density = LocalDensity.current
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            val widthPx = constraints.maxWidth.toFloat()
            // The cards behind (walk-through 2026-12-01 A20): the top card's height, narrower and a lip lower per step
            // back and dimmer, so each shows one even lip under the card and the pile reads as a pile, not a stray shape.
            val behind = shown.drop(1).take(NeedsYouStackRules.PILE_BEHIND)
            behind.reversed().forEachIndexed { i, card ->
                val depth = behind.size - i
                key(card.id) {
                    val inset by animateFloatAsState(NeedsYouStackRules.pileInsetDp(depth).toFloat(), MekaMotion.approve(Meka.reducedMotion), label = "stack-inset")
                    val lift by animateFloatAsState(NeedsYouStackRules.pileDropDp(depth).toFloat(), MekaMotion.approve(Meka.reducedMotion), label = "stack-lift")
                    DecisionCardFace(
                        card, armed = null, progress = 0f,
                        // Only the pile's look: the top card hides their words, which would only be clipped to its height
                        // (a longer title in the open Fold's narrower column), so they draw as the card's face alone.
                        faceOnly = true,
                        modifier = Modifier
                            .padding(horizontal = inset.dp)
                            .then(if (topHeightPx > 0) Modifier.height(with(density) { topHeightPx.toDp() }) else Modifier)
                            .graphicsLayer {
                                translationY = lift.dp.toPx()
                                alpha = NeedsYouStackRules.pileAlpha(depth)
                            }
                            .testTag(NeedsYouStackRules.BEHIND_CARD_TAG),
                    )
                }
            }
            key(top.id) {
                TopCard(top, widthPx, onMove = { move, flies ->
                    if (flies && top.effect(move) != DecisionEffect.SET_ASIDE) gone = gone + top.id
                    onMove(top, move)
                }, toDays = toDays, onToDay = { day -> gone = gone + top.id; onToDay(top, day) },
                    onFaceHeight = { topHeightPx = it })
            }
        }
        NeedsYouStackRules.moreLine(shown.size)?.let {
            Text(it, style = MekaType.itemMeta, color = Meka.colors.textSecondary, modifier = Modifier.padding(horizontal = MekaSpace.xs))
        }
    }
}

/** The top card with its drag, fly-off and the three buttons under it. */
@Composable
private fun TopCard(
    card: DecisionCard, widthPx: Float, onMove: (DecisionMove, Boolean) -> Unit,
    toDays: () -> List<FeedDay> = { emptyList() }, onToDay: (Long) -> Unit = {},
    onFaceHeight: (Int) -> Unit = {},
) {
    val reduced = Meka.reducedMotion
    val haptics = rememberMekaHaptics()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val thresholdX = with(density) { 110.dp.toPx() }
    val thresholdY = with(density) { 100.dp.toPx() }
    val dx = remember { Animatable(0f) }
    val dy = remember { Animatable(0f) }
    val fade = remember { Animatable(1f) }
    var armed by remember { mutableStateOf<DecisionMove?>(null) }
    var busy by remember { mutableIntStateOf(0) }
    // Where the finger has taken the card; the Animatables follow it (their snaps run a frame later).
    val target = remember { FloatArray(2) }

    fun armedFor(x: Float, y: Float): DecisionMove? = when {
        -y >= thresholdY && -y > abs(x) -> DecisionMove.OPEN
        x >= thresholdX -> DecisionMove.YES
        x <= -thresholdX -> DecisionMove.LATER
        else -> null
    }

    /** Does [move]: flies the card off (or fades it) when it leaves the stack, else springs it back first. */
    fun perform(move: DecisionMove) {
        if (busy > 0) return
        busy++
        haptics.light()
        val effect = card.effect(move)
        val leaves = effect == DecisionEffect.COMPLETE_TASK || effect == DecisionEffect.SNOOZE_TASK || effect == DecisionEffect.SET_ASIDE ||
            effect == DecisionEffect.APPROVE_BACKLOG || effect == DecisionEffect.ALLOW_DEVICE || effect == DecisionEffect.REFUSE_DEVICE
        scope.launch {
            if (leaves) {
                if (reduced) {
                    fade.animateTo(0f, tween(120))
                } else {
                    val toX = when (move) { DecisionMove.YES -> widthPx * 1.4f; DecisionMove.LATER -> -widthPx * 1.4f; else -> dx.value }
                    launch { dy.animateTo(dy.value + 40f, tween(220)) }
                    dx.animateTo(toX, tween(220))
                }
                onMove(move, true)
                // A card set aside comes round again at the back; it starts from the middle next time.
                target[0] = 0f; target[1] = 0f
                dx.snapTo(0f); dy.snapTo(0f); fade.snapTo(1f)
            } else {
                target[0] = 0f; target[1] = 0f
                launch { dy.animateTo(0f, MekaMotion.complete(reduced)) }
                dx.animateTo(0f, MekaMotion.complete(reduced))
                onMove(move, false)
            }
            armed = null
            busy--
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        val x = dx.value
        val y = dy.value
        val progress = (maxOf(abs(x) / thresholdX, -y / thresholdY)).coerceIn(0f, 1f)
        DecisionCardFace(
            card, armed = armed ?: preview(x, y), progress = progress,
            modifier = Modifier
                // Open grows the task's detail out of the card (closed Fold).
                .then(card.taskId?.let { Modifier.containerOrigin(it) } ?: Modifier)
                .onSizeChanged { onFaceHeight(it.height) }
                .testTag(NeedsYouStackRules.TOP_CARD_TAG)
                .graphicsLayer {
                    translationX = x
                    translationY = y
                    rotationZ = if (reduced) 0f else (x / widthPx.coerceAtLeast(1f)) * 12f
                    alpha = fade.value
                }
                .semantics {
                    customActions = listOf(
                        CustomAccessibilityAction(card.yesLabel) { perform(DecisionMove.YES); true },
                        CustomAccessibilityAction(card.laterLabel) { perform(DecisionMove.LATER); true },
                        CustomAccessibilityAction(card.openLabel) { perform(DecisionMove.OPEN); true },
                    )
                }
                .pointerInput(card.id) {
                    detectDragGestures(
                        onDragStart = { target[0] = dx.value; target[1] = dy.value },
                        onDragEnd = {
                            val move = armed
                            if (move != null) perform(move) else scope.launch {
                                target[0] = 0f; target[1] = 0f
                                launch { dy.animateTo(0f, MekaMotion.complete(reduced)) }
                                dx.animateTo(0f, MekaMotion.complete(reduced))
                            }
                        },
                        onDragCancel = {
                            armed = null
                            target[0] = 0f; target[1] = 0f
                            scope.launch { launch { dy.animateTo(0f, MekaMotion.complete(reduced)) }; dx.animateTo(0f, MekaMotion.complete(reduced)) }
                        },
                    ) { change, drag ->
                        if (busy > 0) return@detectDragGestures
                        change.consume()
                        val nx = target[0] + drag.x
                        val ny = (target[1] + drag.y).coerceAtMost(thresholdY * 0.3f)
                        target[0] = nx; target[1] = ny
                        scope.launch { dx.snapTo(nx); dy.snapTo(ny) }
                        val now = armedFor(nx, ny)
                        if (now != armed) {
                            if (now != null) haptics.tick()
                            armed = now
                        }
                    }
                },
        )
        Row(Modifier.fillMaxWidth().padding(top = MekaSpace.m), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            // Shared by their words, so "← Tomorrow" isn't cut on the cover screen (the gate's Needs you shots).
            val labels = NeedsYouStackRules.buttonLabels(card)
            val weights = NeedsYouStackRules.buttonWeights(labels)
            StackButton(labels[0], primary = false, Modifier.weight(weights[0])) { perform(DecisionMove.LATER) }
            StackButton(labels[1], primary = false, Modifier.weight(weights[1])) { perform(DecisionMove.OPEN) }
            StackButton(labels[2], primary = true, Modifier.weight(weights[2])) { perform(DecisionMove.YES) }
        }
        if (BoardFeedRules.canSendToDay(card)) CardToDay(card, toDays) { day ->
            // The card fades as it leaves for that day (reduced motion: at once); the next one rises.
            scope.launch {
                if (!reduced) fade.animateTo(0f, tween(160))
                onToDay(day)
                fade.snapTo(1f)
            }
        }
    }
}

/**
 * Week board item (5) part 3: **To a day…** under an overdue or due-today card unfolds "Which day?" and the chips from
 * tomorrow (expand spring; reduced motion: cross-fade); a tap puts the task on that day of the Board, its due date kept.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CardToDay(card: DecisionCard, toDays: () -> List<FeedDay>, onToDay: (Long) -> Unit) {
    val haptics = rememberMekaHaptics()
    var choosing by rememberSaveable(card.id) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
        Text(
            BoardFeedRules.TO_DAY, style = MekaType.itemMeta, color = Meka.colors.accent,
            modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                .clickable(role = Role.Button) { haptics.tick(); choosing = !choosing }
                .padding(horizontal = MekaSpace.xs).wrapContentHeight(Alignment.CenterVertically)
                .semantics { contentDescription = BoardFeedRules.needsSpoken(card.title) },
        )
        AnimatedVisibility(choosing, enter = unfold(), exit = fold()) {
            Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                Text(BoardFeedRules.PICK, style = MekaType.itemMeta, color = Meka.colors.textTertiary, modifier = Modifier.padding(horizontal = MekaSpace.xs))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                    toDays().forEach { d ->
                        MailNeedsPill(d.label, spoken = "${d.spoken}: ${card.title}", touch = true, onClick = { haptics.medium(); choosing = false; onToDay(d.day) })
                    }
                }
            }
        }
    }
}

/** Which move the card is leaning towards (shown faintly before it's armed). */
private fun preview(x: Float, y: Float): DecisionMove? = when {
    -y > abs(x) && y < 0f -> DecisionMove.OPEN
    x > 0f -> DecisionMove.YES
    x < 0f -> DecisionMove.LATER
    else -> null
}

/**
 * One card: why (lit when urgent), the title, the hint. As it leans to a move the card takes on that move's colour
 * (the accent for Done, grey for Tomorrow/Later and Open; [MotionMath.swipeWash]) and the move's chip fades in with
 * its icon growing; at the threshold the chip pops and the icon pops further (catalogue "Swipe actions").
 */
@Composable
private fun DecisionCardFace(card: DecisionCard, armed: DecisionMove?, progress: Float, modifier: Modifier = Modifier, faceOnly: Boolean = false) {
    val reduced = Meka.reducedMotion
    val leanColor = when (armed) {
        DecisionMove.YES -> Meka.colors.accent
        DecisionMove.LATER -> Meka.colors.textSecondary
        DecisionMove.OPEN -> Meka.colors.textPrimary
        null -> Meka.colors.surfaceRaised
    }
    val face = lerp(Meka.colors.surfaceRaised, leanColor, if (armed == null) 0f else MotionMath.swipeWash(progress))
    Box(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.l))
            .background(face).padding(MekaSpace.l),
    ) {
        if (!faceOnly) Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            Text(card.why, style = MekaType.itemMeta, color = if (card.urgent) Meka.colors.critical else Meka.colors.accent)
            Text(card.title, style = MekaType.upNextTitle, color = Meka.colors.textPrimary, maxLines = 3, overflow = TextOverflow.Ellipsis)
            // The moves are the buttons under the card; no hint line repeating them (Needs you bugs, 2026-11-10).
        }
        if (armed != null && progress > 0f) {
            val pop by animateFloatAsState(if (progress >= 1f && !reduced) 1.15f else 1f, MekaMotion.approve(reduced), label = "stack-pop")
            val yes = armed == DecisionMove.YES
            val ink = if (yes) Meka.colors.onAccent else Meka.colors.textPrimary
            Row(
                horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(
                        when (armed) {
                            DecisionMove.YES -> Alignment.TopEnd
                            DecisionMove.LATER -> Alignment.TopStart
                            DecisionMove.OPEN -> Alignment.BottomCenter
                        },
                    )
                    .graphicsLayer { alpha = progress; scaleX = pop; scaleY = pop }
                    .clip(RoundedCornerShape(MekaRadius.m))
                    .background(if (yes) Meka.colors.accent else Meka.colors.background)
                    .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
            ) {
                SwipeActionIcon(
                    when (armed) {
                        DecisionMove.YES -> SwipeGlyph.CHECK
                        DecisionMove.LATER -> SwipeGlyph.LATER
                        DecisionMove.OPEN -> SwipeGlyph.OPEN
                    },
                    ink, progress, armed = progress >= 1f,
                )
                Text(card.label(armed), style = MekaType.itemTitle, color = ink)
            }
        }
    }
}

@Composable
private fun StackButton(label: String, primary: Boolean, modifier: Modifier, onClick: () -> Unit) {
    // Walk-through 2026-12-01 A16: under another of To decide's answers the stack's Done → is outlined in gold, not filled.
    val outlined = primary && !LocalDecideGold.current
    val gold = primary && !outlined
    Text(
        label,
        style = MekaType.itemMeta,
        color = when { gold -> Meka.colors.onAccent; outlined -> Meka.colors.accent; else -> Meka.colors.textPrimary },
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = TextAlign.Center,
        modifier = modifier.clip(RoundedCornerShape(MekaRadius.m))
            .background(when { gold -> Meka.colors.accent; outlined -> Color.Transparent; else -> Meka.colors.surfaceRaised })
            .then(if (outlined) Modifier.border(1.dp, Meka.colors.accent, RoundedCornerShape(MekaRadius.m)) else Modifier)
            .then(if (gold) Modifier.testTag(DECIDE_GOLD_TAG) else if (outlined) Modifier.testTag(DECIDE_OUTLINED_TAG) else Modifier)
            .clickable(role = Role.Button, onClick = onClick)
            .minTouch().padding(horizontal = MekaSpace.xs),
    )
}
