package os.meka.android.ask

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.RemovePill
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.designsystem.sharedTitleInPane
import os.meka.android.shell.MoreItem
import os.meka.android.shell.SharedMotion
import os.meka.core.domain.CountdownAdded
import os.meka.core.domain.CountdownCardRules
import os.meka.core.domain.CountdownAddRules
import os.meka.core.domain.CountdownIcon
import os.meka.core.domain.CountdownRow
import os.meka.core.domain.CountdownRules
import os.meka.core.domain.CountdownsGold
import os.meka.core.facade.MekaCore
import os.meka.android.designsystem.lightCardEdge

/** The pane's own list, for the hand tests' bounded scrolls. */
const val COUNTDOWNS_LIST_TAG = "countdowns-list"

/** The line under the title saying what the sheet added. */
const val COUNTDOWNS_ADDED_TAG = "countdowns-added"
const val COUNTDOWNS_HERO_TAG = "countdowns-hero"

/**
 * Ask → Life → Countdowns (Countdowns, slice 1; walk-through 2026-12-01 A18: Close, and the title's ⓘ holds the help
 * that sat open as a paragraph at the foot, as on every Life page; the approved design `docs/design/countdowns/Countdowns.dc.html`): the
 * days, or sleeps for the boys, to a holiday, a birthday, an anniversary or Christmas. The one on Today (else the
 * soonest) sits large with a ring and its number; the rest are two-column cards, soonest first. + Add opens the one-line
 * sheet ("Holiday 13 Feb", "… every year"; walk-through week 5, A17: no open box on the page); birthdays in Gifts, trips, the next school holiday and Christmas appear by themselves. A tap shows one full
 * screen (its name, a huge number, twinkling dots) with Show on Today, Remove (or Hide for an automatic one) and Done.
 *
 * Motion: the pane springs up (MekaPane) with the row's title travelling in; the hero, switch and cards stagger in 40 ms
 * apart (cards two to a row); the ⓘ's words unfold on the expand spring (LifePageParts); the ring sweeps from the top to its fill on the replan spring, and the numbers cross-fade
 * when Days · Sleeps flips (the lit half blends across); the add sheet rises over a fading scrim; the full-screen view
 * scale-fades in and its dots twinkle (2.4 s, staggered); Add, Show on Today and the switch give a light haptic (a tick
 * when refused), Remove and Hide a tick. Reduced motion: cross-fades, the ring shown filled, the dots still.
 */
@Composable
fun CountdownsPane(core: MekaCore, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val haptics = rememberMekaHaptics()
    val reduced = Meka.reducedMotion
    val v by core.countdownsView.collectAsState()
    var adding by remember { mutableStateOf(false) }
    var infoOpen by remember { mutableStateOf(false) }
    var said by remember { mutableStateOf<CountdownAdded?>(null) }
    var big by remember { mutableStateOf<String?>(null) }
    val saidColor by animateColorAsState(
        if (said?.refused == true) Meka.colors.accent else Meka.colors.textSecondary, MekaMotion.appear(reduced), label = "countdowns-said",
    )
    val all = listOfNotNull(v.hero) + v.rows

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().testTag(COUNTDOWNS_LIST_TAG),
            contentPadding = PaddingValues(MekaSpace.gutter),
            verticalArrangement = Arrangement.spacedBy(MekaSpace.m),
        ) {
            item(key = "close") {
                PageClose(onClose, label = CountdownRules.CLOSE)
            }
            // Walk-through 2026-12-01 A18: the shared Life page header, its ⓘ holding the help that sat open at the foot.
            item(key = "title") {
                LifePageHeader(
                    CountdownRules.TITLE, CountdownRules.INFO, infoOpen,
                    titleModifier = Modifier.sharedTitleInPane(SharedMotion.paneKey(MoreItem.COUNTDOWNS)).appear(rememberAppearance(0)),
                    onInfo = { haptics.tick(); infoOpen = !infoOpen },
                    onAdd = { haptics.light(); adding = true; said = null },
                )
            }
            // What the sheet just added, "Added Holiday" (the tile says its date and days once, A11 g26 11); a refusal stays in the sheet.
            item(key = "added") {
                Crossfade(said, animationSpec = MekaMotion.appear(reduced), label = "countdowns-added") { r ->
                    r?.let { Text(it.page, style = MekaType.caption, color = saidColor, modifier = Modifier.testTag(COUNTDOWNS_ADDED_TAG)) }
                }
            }
            item(key = "units") {
                UnitSwitch(v.sleeps, Modifier.appear(rememberAppearance(1))) { sleeps ->
                    haptics.light()
                    scope.launch { runCatching { core.setCountdownSleeps(sleeps) } }
                }
            }
            v.hero?.let { hero ->
                item(key = "hero") {
                    HeroCard(hero, v.heroOnToday, Modifier.animateItem().appear(rememberAppearance(2))) { haptics.light(); big = hero.key }
                }
            }
            itemsIndexed(v.rows.chunked(2), key = { _, pair -> "countdowns-" + pair.joinToString("+") { it.key } }) { i, pair ->
                // Found and fixing week 10, A7 (g26 7): the pair's names measured for a card's width, so a two-line name
                // gives its neighbour's name two lines too and the pair stands level.
                BoxWithConstraints(Modifier.fillMaxWidth().animateItem().appear(rememberAppearance(3 + i))) {
                    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
                    val density = androidx.compose.ui.platform.LocalDensity.current
                    val nameLines = remember(pair.map { it.name }, constraints.maxWidth) {
                        if (constraints.maxWidth == androidx.compose.ui.unit.Constraints.Infinity) 1 else with(density) {
                            val card = (constraints.maxWidth - MekaSpace.xs.roundToPx()) / 2 - (MekaSpace.m * 2).roundToPx()
                            CountdownCardRules.nameLines(pair.map { r ->
                                measurer.measure(r.name, MekaType.captionStrong, constraints = androidx.compose.ui.unit.Constraints(maxWidth = card.coerceAtLeast(1)), maxLines = 2).lineCount
                            })
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                        pair.forEach { r -> SmallCard(r, Modifier.weight(1f), nameLines) { haptics.light(); big = r.key } }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            if (v.hiddenCount > 0) {
                item(key = "hidden") {
                    Text(
                        "Show hidden · ${v.hiddenCount}", style = MekaType.itemMeta,
                        color = if (CountdownsGold.SHOW_HIDDEN_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary,
                        modifier = Modifier.animateItem().clip(RoundedCornerShape(MekaRadius.m))
                            .semantics { litGold = CountdownsGold.SHOW_HIDDEN_IS_GOLD }
                            .clickable(role = Role.Button) { haptics.light(); scope.launch { runCatching { core.showHiddenCountdowns() } } }
                            .minTouch().padding(vertical = MekaSpace.xs),
                    )
                }
            }
        }

        val shown = all.firstOrNull { it.key == big }
        // Keeps the last one drawn while it fades out.
        var last by remember { mutableStateOf<CountdownRow?>(null) }
        if (shown != null && shown != last) last = shown
        AnimatedVisibility(
            visible = shown != null,
            enter = if (reduced) fadeIn() else fadeIn(MekaMotion.appear(reduced)) + scaleIn(MekaMotion.appear(reduced), initialScale = 0.96f),
            exit = if (reduced) fadeOut() else fadeOut(MekaMotion.appear(reduced)) + scaleOut(MekaMotion.appear(reduced), targetScale = 0.96f),
        ) {
            val r = last ?: return@AnimatedVisibility
            BigCountdown(
                row = r, onToday = v.heroOnToday && v.hero?.key == r.key,
                onShow = {
                    haptics.light(); big = null
                    scope.launch { runCatching { core.showCountdownOnToday(if (v.heroOnToday && v.hero?.key == r.key) "" else r.key) } }
                },
                onRemove = { haptics.tick(); big = null; scope.launch { runCatching { core.removeCountdown(r.key) } } },
                onDone = { big = null },
            )
        }
        if (adding) {
            // Walk-through week 5, A17: + Add opens the one-line sheet, not a box unfolding on the page. A line the core
            // can't read keeps the sheet open with the reason under the field; one it adds closes it and the page says so.
            os.meka.android.goals.CheckedLineSheetView(
                CountdownAddRules.sheet, "", canSave = CountdownAddRules::canAdd, maxLength = CountdownRules.MAX_NAME + 40,
                submit = { typed, done ->
                    scope.launch {
                        val r = runCatching { core.addCountdown(typed) }.getOrNull()
                        when {
                            r == null -> done(null)
                            r.refused -> { haptics.tick(); done(r.line) }
                            else -> { said = r; done(null) }
                        }
                    }
                },
                onClose = { adding = false },
            )
        }
    }
}

@Composable
private fun UnitSwitch(sleeps: Boolean, modifier: Modifier, onChange: (Boolean) -> Unit) {
    val reduced = Meka.reducedMotion
    Row(
        modifier.clip(RoundedCornerShape(MekaRadius.pill)).lightCardEdge(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.surface).padding(MekaSpace.xxs),
        horizontalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
    ) {
        listOf(false to "Days", true to "Sleeps").forEach { (s, label) ->
            val on = s == sleeps
            val bg by animateColorAsState(if (on) Meka.colors.surfaceRaised else Color.Transparent, MekaMotion.appear(reduced), label = "unit-$label")
            val fg by animateColorAsState(if (on) Meka.colors.textPrimary else Meka.colors.textSecondary, MekaMotion.appear(reduced), label = "unit-fg-$label")
            Text(
                label, style = if (on) MekaType.captionStrong else MekaType.caption, color = fg,
                modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill)).background(bg)
                    .clickable(role = Role.Button) { if (!on) onChange(s) }
                    .semantics { contentDescription = "Count in ${label.lowercase()}" + if (on) ", on" else "" }
                    .minTouch().padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
            )
        }
    }
}

/**
 * The ring: a track and the arc from the top, sweeping to [fill] (shown at once with reduced motion). The arc is in the
 * strong ink (walk-through 2026-12-06 A15: + Add is the page's one gold).
 */
@Composable
private fun Ring(fill: Double, modifier: Modifier, stroke: Float) {
    val reduced = Meka.reducedMotion
    var started by remember { mutableStateOf(reduced) }
    val sweep by animateFloatAsState(if (started) fill.toFloat() else 0f, MekaMotion.replan(reduced), label = "countdown-ring")
    androidx.compose.runtime.LaunchedEffect(Unit) { started = true }
    val track = Meka.colors.hairline
    val accent = if (CountdownsGold.RING_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary
    Canvas(modifier.semantics { litGold = CountdownsGold.RING_IS_GOLD }) {
        val inset = stroke / 2
        val arcSize = Size(size.width - stroke, size.height - stroke)
        drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
        if (sweep > 0f) drawArc(accent, -90f, 360f * sweep, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
    }
}

@Composable
private fun HeroCard(row: CountdownRow, onToday: Boolean, modifier: Modifier, onTap: () -> Unit) {
    val reduced = Meka.reducedMotion
    Row(
        // Walk-through 2026-12-06 A15: the raised surface and the light card edge, no gold tint or border.
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .then(
                if (CountdownsGold.HERO_EDGE_IS_GOLD) Modifier.border(1.dp, Meka.colors.accent.copy(alpha = 0.18f), RoundedCornerShape(20.dp))
                    .background(Meka.colors.accent.copy(alpha = 0.06f))
                else Modifier.lightCardEdge(RoundedCornerShape(20.dp)).background(Meka.colors.surfaceRaised),
            )
            .testTag(COUNTDOWNS_HERO_TAG).semantics { litGold = CountdownsGold.HERO_EDGE_IS_GOLD }
            .clickable(role = Role.Button, onClick = onTap)
            .semantics(mergeDescendants = true) { contentDescription = row.spoken + (row.planLine?.let { ". $it" } ?: "") + if (onToday) ". On Today" else "" }
            .padding(MekaSpace.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MekaSpace.m),
    ) {
        Box(Modifier.size(112.dp), contentAlignment = Alignment.Center) {
            Ring(row.fill, Modifier.fillMaxSize(), stroke = 18f)
            Crossfade(row.number to row.unit, animationSpec = MekaMotion.appear(reduced), label = "hero-number") { (n, u) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(n, style = if (n.length > 3) MekaType.greetingCompact else MekaType.greeting, color = Meka.colors.textPrimary, maxLines = 1)
                    if (u.isNotEmpty()) Text(u, style = MekaType.micro, color = Meka.colors.textSecondary)
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
            Text(if (onToday) "NEXT UP · ON TODAY" else "NEXT UP", style = MekaType.sectionLabel,
                color = if (CountdownsGold.NEXT_UP_IS_GOLD) Meka.colors.accent else askQuietInk(),
                modifier = Modifier.semantics { litGold = CountdownsGold.NEXT_UP_IS_GOLD })
            Text(row.name, style = MekaType.nowTitle, color = Meka.colors.textPrimary)
            Text(row.dateLine, style = MekaType.caption, color = Meka.colors.textSecondary)
            row.extra?.let { Text(it, style = MekaType.caption, color = Meka.colors.textTertiary) }
            // Its spending plan ("Christmas gifts plan · £185 to go"), on this screen only.
            row.planLine?.let {
                Text(it, style = MekaType.caption, color = if (CountdownsGold.PLAN_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary,
                    modifier = Modifier.testTag("countdown-plan").semantics { litGold = CountdownsGold.PLAN_IS_GOLD })
            }
        }
    }
}

@Composable
private fun SmallCard(row: CountdownRow, modifier: Modifier, nameLines: Int = 1, onTap: () -> Unit) {
    val reduced = Meka.reducedMotion
    Column(
        modifier.clip(RoundedCornerShape(MekaRadius.m)).lightCardEdge(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surface)
            .clickable(role = Role.Button, onClick = onTap)
            .semantics(mergeDescendants = true) { contentDescription = row.spoken }
            .padding(MekaSpace.m),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)).background(Meka.colors.surfaceRaised), contentAlignment = Alignment.Center) {
                CountdownGlyph(row.icon, Modifier.size(14.dp).semantics { litGold = CountdownsGold.ICON_IS_GOLD })
            }
            Spacer(Modifier.weight(1f))
            Text(row.dateLine, style = MekaType.micro, color = Meka.colors.textTertiary, maxLines = 1)
        }
        Crossfade(row.number to row.unit, animationSpec = MekaMotion.appear(reduced), label = "card-number") { (n, u) ->
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                Text(n, style = if (n.length > 3) MekaType.nowTitle else MekaType.greetingCompact, color = Meka.colors.textPrimary, maxLines = 1)
                if (u.isNotEmpty()) Text(u, style = MekaType.micro, color = Meka.colors.textSecondary, modifier = Modifier.padding(bottom = MekaSpace.xxs))
            }
        }
        CountdownCardName(row.name, nameLines)
    }
}

/** A small countdown card's name (found and fixing week 10, A7 slice 8), for the screen tests that check the pair's names. */
internal const val COUNTDOWN_CARD_NAME_TAG = "countdown-card-name"

/**
 * A small countdown card's name, on [lines] lines at least. Found and fixing week 10, A7 (g26 7): on the cover's two
 * columns "Grandma Rose's / birthday" took two lines and made its card taller than the one beside it, whose name took
 * one. The pair's names are measured for the card's width ([CountdownCardRules.nameLines]); when one needs two lines,
 * both cards give their name two, so the pair stands level. The name wraps where plain words would, at the phrase
 * ("Grandma Rose's / birthday"): a person's name is never split from its "'s".
 */
@Composable
private fun CountdownCardName(name: String, lines: Int) {
    Text(name, style = MekaType.captionStrong, color = Meka.colors.textPrimary, maxLines = 2, minLines = lines.coerceIn(1, 2),
        modifier = Modifier.testTag(COUNTDOWN_CARD_NAME_TAG))
}

/** The card's small outline icon, drawn like the Life tiles' (LifeIcon.kt). */
@Composable
private fun CountdownGlyph(icon: CountdownIcon, modifier: Modifier) {
    val c = if (CountdownsGold.ICON_IS_GOLD) Meka.colors.accent else Meka.colors.textSecondary
    Canvas(modifier) {
        val w = size.width
        val s = Stroke(w * 0.12f, cap = StrokeCap.Round)
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(c, Offset(w * x1, w * y1), Offset(w * x2, w * y2), w * 0.12f, StrokeCap.Round)
        when (icon) {
            CountdownIcon.GIFT -> {
                drawRect(c, Offset(w * 0.16f, w * 0.44f), Size(w * 0.68f, w * 0.44f), style = s)
                line(0.1f, 0.44f, 0.9f, 0.44f); line(0.5f, 0.3f, 0.5f, 0.88f)
                drawCircle(c, w * 0.1f, Offset(w * 0.4f, w * 0.26f), style = s); drawCircle(c, w * 0.1f, Offset(w * 0.6f, w * 0.26f), style = s)
            }
            CountdownIcon.CAKE -> {
                drawRect(c, Offset(w * 0.16f, w * 0.5f), Size(w * 0.68f, w * 0.36f), style = s)
                line(0.5f, 0.5f, 0.5f, 0.3f); drawCircle(c, w * 0.05f, Offset(w * 0.5f, w * 0.18f))
            }
            CountdownIcon.PLANE -> {
                line(0.1f, 0.5f, 0.9f, 0.16f); line(0.9f, 0.16f, 0.6f, 0.9f); line(0.6f, 0.9f, 0.46f, 0.56f); line(0.46f, 0.56f, 0.1f, 0.5f)
            }
            CountdownIcon.HEART -> heart(c, s)
            CountdownIcon.STAR -> {
                line(0.5f, 0.1f, 0.5f, 0.9f); line(0.12f, 0.36f, 0.88f, 0.64f); line(0.12f, 0.64f, 0.88f, 0.36f)
            }
        }
    }
}

private fun DrawScope.heart(c: Color, s: Stroke) {
    val w = size.width
    val p = androidx.compose.ui.graphics.Path().apply {
        moveTo(w * 0.5f, w * 0.86f)
        cubicTo(w * 0.1f, w * 0.6f, w * 0.06f, w * 0.3f, w * 0.28f, w * 0.2f)
        cubicTo(w * 0.4f, w * 0.15f, w * 0.48f, w * 0.24f, w * 0.5f, w * 0.32f)
        cubicTo(w * 0.52f, w * 0.24f, w * 0.6f, w * 0.15f, w * 0.72f, w * 0.2f)
        cubicTo(w * 0.94f, w * 0.3f, w * 0.9f, w * 0.6f, w * 0.5f, w * 0.86f)
    }
    drawPath(p, c, style = s)
}

/** Where the twinkling dots sit, as fractions of the screen (the design's eight). */
private val STARS = listOf(0.12f to 0.14f, 0.78f to 0.09f, 0.30f to 0.30f, 0.88f to 0.36f, 0.08f to 0.62f, 0.70f to 0.70f, 0.22f to 0.86f, 0.90f to 0.88f)

@Composable
private fun BigCountdown(row: CountdownRow, onToday: Boolean, onShow: () -> Unit, onRemove: () -> Unit, onDone: () -> Unit) {
    val reduced = Meka.reducedMotion
    val twinkle = rememberInfiniteTransition(label = "countdown-stars")
    BoxWithConstraints(
        Modifier.fillMaxSize().background(Meka.colors.background)
            // Taps on the backdrop don't fall through to the list behind.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
    ) {
        STARS.forEachIndexed { i, (x, y) ->
            val a = if (reduced) 0.6f else twinkle.animateFloat(
                0.25f, 1f, infiniteRepeatable(tween(1_200, delayMillis = 0), RepeatMode.Reverse, initialStartOffset = androidx.compose.animation.core.StartOffset(i * 300)),
                label = "star-$i",
            ).value
            Box(Modifier.offset(maxWidth * x, maxHeight * y).size(4.dp).alpha(a).clip(RoundedCornerShape(2.dp)).background(Meka.colors.accent))
        }
        Column(
            Modifier.fillMaxSize().padding(MekaSpace.l)
                .semantics(mergeDescendants = true) { contentDescription = row.spoken },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(MekaSpace.xs, Alignment.CenterVertically),
        ) {
            Text(row.name.uppercase(), style = MekaType.sectionLabel,
                color = if (CountdownsGold.BIG_NAME_IS_GOLD) Meka.colors.accent else Meka.colors.textSecondary, textAlign = TextAlign.Center)
            // The approved design's kid-sized number, read across the room; "Today" on the day sits smaller.
            val bigStyle = if (row.number.length > 3) MekaType.clock else MekaType.clock.copy(fontSize = 140.sp, fontWeight = FontWeight.Bold, lineHeight = 150.sp) // type: ok, the design's huge number
            Text(row.number, style = bigStyle, color = Meka.colors.textPrimary, maxLines = 1)
            if (row.unit.isNotEmpty()) Text("${row.unit} to go", style = MekaType.nowTitle, color = Meka.colors.textPrimary)
            Text(row.dateLine + (row.extra?.let { " · $it" } ?: ""), style = MekaType.caption, color = Meka.colors.textSecondary)
            Row(Modifier.padding(top = MekaSpace.m), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                Text(
                    if (onToday) "Take off Today" else "Show on Today", style = MekaType.itemMeta,
                    color = if (CountdownsGold.SHOW_ON_TODAY_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary,
                    modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.surface)
                        .clickable(role = Role.Button, onClick = onShow).minTouch().padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
                )
                Text(
                    "Done", style = MekaType.metaStrong, color = Meka.colors.onAccent,
                    modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.accent)
                        .clickable(role = Role.Button, onClick = onDone).minTouch().padding(horizontal = MekaSpace.l, vertical = MekaSpace.xs),
                )
            }
            RemovePill((if (row.canRemove) "Remove " else "Hide ") + row.name, label = if (row.canRemove) "Remove" else "Hide",
                fill = Meka.colors.surface, onClick = onRemove)
        }
    }
}
