package os.meka.android.fold

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.DotListText
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaPane
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.lightCardEdge
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.ask.litGold
import os.meka.android.news.NewsPane
import os.meka.android.news.NewsTickerStrip
import os.meka.android.news.rememberTickerMode
import os.meka.android.today.BriefPane
import os.meka.android.today.DayRingSheet
import os.meka.android.today.WatchFaceDial
import os.meka.android.today.ShutdownPane
import os.meka.core.domain.BedsideGold
import os.meka.core.domain.BedsideOpens
import os.meka.core.domain.BedsideTickerRules
import os.meka.core.domain.BedsideView
import os.meka.core.domain.DayRingPlay
import os.meka.core.domain.WatchFace
import os.meka.core.domain.WatchFaceRules
import os.meka.core.domain.FoldMode
import os.meka.core.domain.FoldModeRules
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.NewsTicker
import os.meka.core.domain.TickerMode
import os.meka.core.domain.TickerRules
import os.meka.core.domain.TalkStartRules
import os.meka.core.facade.MekaCore

/**
 * Fold modes: the bedside clock (build plan M1). Half folded on a table ("Flex mode"), the top half is a large clock
 * with the date and the bottom half the phone's next alarm and one short section for this part of the day (the brief
 * in the morning, what's next in the day, tomorrow in the evening, what today holds after midnight); tapping it opens
 * the brief or the shutdown. In quiet hours the colours quieten and the screen dims right down; the screen stays on
 * only while charging. Opening the Fold flat goes back to the app where it was.
 *
 * Straight under the section's card (walk-through 2026-12-20 A10: no empty band between them), Today's news strip drifts slower and dimmer (news ticker, slice 4; [BedsideTickerRules]): it keeps
 * drifting on the charger and is calm on battery, follows Appearance → News ticker, and fades away in quiet hours; a
 * story springs the News pane up on it (the match opens News itself).
 *
 * Beside the time sits Today's watch face, large (Fold review 2026-10-09 07:26, item 2, slice 2;
 * [FoldModeRules.bedsideRingDp], a heavier rim from [WatchFaceRules.LARGE_MIN_DP]): the gold hour and minute hands,
 * the next 12 hours as arcs on the rim, the sweeping second hand, breathing slower ([DayRingLive.bedsideGlow], 8 s);
 * in quiet hours it quietens with the clock ([WatchFaceRules.bedsideAlpha]) and the second hand, breath and shimmer
 * stop ([WatchFaceRules.liveMode]), the face redrawn once a minute so the hands keep time. Tapping it springs the whole
 * 24-hour Day ring up over the clock ([DayRingSheet], "‹ Clock" or Back drops it away).
 *
 * Talk without tapping the mic (slice 3): beside the alarm line ("Hello, Navilife" slice 2: the Hello orb, where the
 * mic was, breathing and warm while Needs you has cards) springs the Talk pane up over the clock, which greets him by
 * name with what matters now and then listens ([BedsideTalkPane]: Ask's field and orb, the same recogniser and
 * yes-before-anything); "‹ Clock" or Back drops it away. While it is up the screen leaves quiet hours' dimming so the answer can be read.
 *
 * Found and fixing, week 8, A15: the face and the orb are the clock's gold; of the words only the card's link is
 * ([BedsideGold]), and none in quiet hours. ‹ Back, the alarm and the news strip are in the page's ink. Week 10, A9:
 * the face's clock is in the strong ink too, so the gold is the orb and, when there is something to open, the link.
 *
 * Motion: the clock fades up and the lower lines stagger in; the face draws itself in (the quick draw) as the clock
 * appears; changed digits roll up each minute; dimming blends the colours across; the strip fades in and out. Reduced
 * motion: cross-fades, the ring drawn at once and still, the strip a still card with ‹ ›.
 */
@Composable
fun BedsideClock(core: MekaCore, fold: FoldState, onBack: () -> Unit = {}) {
    // The watch face reads the core's clock and zone, like the time beside it (quality gate slice 63: the shots' face
    // showed the test machine's time). On a real phone the shift is nothing.
    val faceClock = remember(core) { os.meka.android.today.FaceClock(core.clockShiftMs()) { core.zoneOffsetMs(it) } }
    androidx.compose.runtime.CompositionLocalProvider(os.meka.android.today.LocalFaceClock provides faceClock) {
        BedsideClockContent(core, fold, onBack)
    }
}

@Composable
private fun BedsideClockContent(core: MekaCore, fold: FoldState, onBack: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val activity = LocalActivity.current
    var v by remember { mutableStateOf(core.bedside(nextAlarm(context))) }
    var charging by remember { mutableStateOf(isCharging(context)) }
    // "Hello, Navilife" slice 3: Say “Hello Navilife” (kept on this phone, off by default) and the microphone allowed.
    var wakeOn by remember { mutableStateOf(false) }
    LaunchedEffect(core) {
        while (true) {
            charging = isCharging(context)
            wakeOn = os.meka.android.ask.TalkAutoListen.helloWake(context) && os.meka.android.ask.TalkAutoListen.micAllowed(context)
            v = core.bedside(nextAlarm(context))
            // Wake on the minute so the clock turns over on time, and at least every 5 s for the alarm and charger.
            val now = System.currentTimeMillis()
            delay((60_000 - now % 60_000).coerceIn(250, 5_000))
        }
    }
    // The screen stays on at the bedside only while charging; it never holds the screen on battery.
    DisposableEffect(view, charging) {
        view.keepScreenOn = FoldModeRules.keepScreenOn(FoldMode.BEDSIDE, charging)
        onDispose { view.keepScreenOn = false }
    }
    // Quiet hours: as dim as the screen goes; otherwise the phone's own brightness.
    var talkOpen by remember { mutableStateOf(false) }
    // The whole day's 24-hour ring, sprung up by tapping the watch face; it lifts the quiet-hours dimming like Talk.
    var dayOpen by remember { mutableStateOf(false) }
    val dimScreen = v.dim && !talkOpen && !dayOpen
    DisposableEffect(activity, dimScreen) {
        val window = activity?.window
        window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = if (dimScreen) 0.01f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE } }
        onDispose {
            window?.let { w -> w.attributes = w.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE } }
        }
    }

    var open by remember { mutableStateOf<BedsideOpens?>(null) }
    // The bedside news strip (slice 4): Today's ticker, cut short; "" = News itself, an id = that story; null = closed.
    val newsPlace by core.newsPlace.collectAsState()
    val ticker = remember(newsPlace) { BedsideTickerRules.ticker(TickerRules.ticker(newsPlace)) }
    val todayMode = rememberTickerMode()
    var newsOpen by remember { mutableStateOf<String?>(null) }
    var newsShown by remember { mutableStateOf<String?>(null) }
    if (newsOpen != null) newsShown = newsOpen
    BackHandler(enabled = newsOpen != null) { newsOpen = null }
    BackHandler(enabled = talkOpen && newsOpen == null) { talkOpen = false }
    BackHandler(enabled = dayOpen && !talkOpen && newsOpen == null) { dayOpen = false }
    // ‹ Back (bedside clock slice 1): leaves the clock for the app; on a table stand it stays away until the Fold stops standing.
    BackHandler(enabled = !dayOpen && !talkOpen && newsOpen == null && open == null) { onBack() }
    val talkApp = context.applicationContext as? os.meka.android.MekaApplication
    // Speaking up, slice 3: while Obi says a moment on his own, the bedside orb lights as Speaking; a tap stops him.
    val speakFlow = remember(talkApp) { talkApp?.speakUp?.speaking ?: kotlinx.coroutines.flow.MutableStateFlow(false) }
    val speakingUp by speakFlow.collectAsState()
    val density = LocalDensity.current
    var topInWindow by remember { mutableIntStateOf(0) }
    var heightPx by remember { mutableIntStateOf(0) }
    var widthPx by remember { mutableIntStateOf(0) }
    // Today's watch face and Day ring, kept current by the shell's minute tick.
    val today by core.today.collectAsState()
    // "Hello, Navilife" slice 2: the orb's warm halo while Needs you has cards.
    val needsYouStack by core.needsYouStack.collectAsState()
    // "Hello, Navilife" slice 9, the entrance on the stand: a tap on the orb or the phrase heard plays the big entrance
    // from the bedside orb (the calm fade in quiet hours); Talk's pane sits under the stage and does the talking, and
    // the greeting starts as the points re-form. Shrunk back, the clock returns (unless the answer needs Ask's pane).
    var entrance by remember { mutableStateOf(false) }
    var orbAt by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Unspecified) }
    val startHello: () -> Unit = {
        if (talkApp == null) { talkOpen = true } else if (!entrance && !talkOpen) {
            talkApp.talkAnswerCards.value = emptyList(); talkApp.talkNeedsAsk.value = false; talkApp.helloGreeting.value = null
            talkOpen = true; entrance = true
        } else { os.meka.android.ask.helloAtBedside(talkApp); talkOpen = true }
    }
    // Slice 3: on the stand, charging, outside quiet hours and with nothing else up, it listens for "Hello Navilife"
    // on the device; heard, the Talk pane springs up and greets him as a tap on the orb does.
    val wakeListening = os.meka.android.ask.rememberHelloWake(
        os.meka.core.domain.HelloWakeRules.listens(
            on = wakeOn, micAllowed = true, place = open == null && !dayOpen && newsOpen == null,
            talking = talkOpen, charging = charging, quiet = v.dim,
        ),
    ) { startHello() }
    Box(
        Modifier.fillMaxSize().background(Meka.colors.background)
            .onGloballyPositioned { topInWindow = it.positionInWindow().y.toInt(); heightPx = it.size.height; widthPx = it.size.width },
    ) {
        // Split at the hinge (window coordinates), else in half.
        val hinge = fold.hinge
        val splitPx = if (hinge != null && heightPx > 0) (hinge.top - topInWindow).coerceIn(heightPx / 4, heightPx * 3 / 4) else heightPx / 2
        val hingePx = hinge?.height() ?: 0
        val upper = with(density) { splitPx.toDp() }
        val gap = with(density) { hingePx.toDp() }
        Column(Modifier.fillMaxSize()) {
            val ringSize = FoldModeRules.bedsideRingDp(upper.value, with(density) { widthPx.toDp() }.value)?.dp
            ClockHalf(v, today.watchFace.takeIf { today.timeline.dateLabel.isNotEmpty() }, ringSize, onOpenDay = { dayOpen = true }, modifier = Modifier.fillMaxWidth().height(upper).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)))
            Box(Modifier.height(gap))
            // Walk-through 2026-12-20 A10 (g11 11): the news strip sits straight under the card (the day half's own 24 dp
            // foot between them), not at the foot of the half with an empty band over it; what's left is the page's foot.
            // The strip is measured first, so the day half's card still gets only the height left (WholeLines).
            Column(Modifier.fillMaxWidth().weight(1f).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))) {
                DayHalf(
                    v, Modifier.fillMaxWidth().weight(1f, fill = !BedsideTickerRules.FILLS_WHEN_STILL)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                    needsYou = needsYouStack.cards.size,
                    wakeListening = wakeListening,
                    onHello = { if (speakingUp) talkApp?.speakUp?.stop() else startHello() },
                    speaking = speakingUp,
                    onOrbPlaced = { orbAt = it },
                ) {
                    open = it
                }
                BedsideNews(
                    core, ticker, todayMode, v.dim, charging,
                    Modifier.fillMaxWidth().padding(bottom = MekaSpace.l)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                ) { id -> newsOpen = id }
            }
        }
        // ‹ Back, quiet in the clock's corner (in quiet hours the clock's faint ink).
        val backInk by animateColorAsState(
            when { v.dim -> Meka.colors.textTertiary; BedsideGold.BACK_IS_GOLD -> Meka.colors.accent; else -> Meka.colors.textPrimary },
            MekaMotion.themeBlend(Meka.reducedMotion), label = "bedside-back",
        )
        Text(
            os.meka.core.domain.BedsideBackRules.LEAVE_CLOCK, style = MekaType.itemMeta, color = backInk,
            modifier = Modifier.align(Alignment.TopStart)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(MekaSpace.m)
                // The click before minTouch, so the whole 48 dp answers (quality gate slice 63: it was 17 dp).
                .clickable(role = Role.Button, onClickLabel = "Leave the bedside clock") { onBack() }.minTouch()
                .semantics { litGold = BedsideGold.BACK_IS_GOLD },
        )
        MekaPane(visible = open == BedsideOpens.BRIEF) {
            BriefPane(core, onClose = { open = null }, closeLabel = os.meka.core.domain.BedsideBackRules.label(overClock = true))
        }
        MekaPane(visible = open == BedsideOpens.SHUTDOWN) {
            ShutdownPane(core, onClose = { open = null }, closeLabel = os.meka.core.domain.BedsideBackRules.label(overClock = true))
        }
        MekaPane(visible = dayOpen) {
            DayRingSheet(today.dayRing, today.dayTiles, onOpenArc = null, onClose = { dayOpen = false }, backLabel = WatchFaceRules.BEDSIDE_SHEET_BACK)
        }
        MekaPane(visible = talkOpen) { BedsideTalkPane(core, onClose = { talkOpen = false }) }
        MekaPane(visible = newsOpen != null) {
            newsShown?.let { start ->
                key(start) { NewsPane(core, onClose = { newsOpen = null }, backLabel = os.meka.core.domain.BedsideBackRules.OVER_CLOCK, startStoryId = start.ifEmpty { null }) }
            }
        }
        if (entrance && talkApp != null) BedsideHelloStage(
            talkApp, orbAt, needsYouStack.cards.size, calm = os.meka.core.domain.HelloEntrance.standCalm(v.dim, reduced = false),
            onClosed = { keepTalk ->
                entrance = false
                if (!keepTalk) talkOpen = false
            },
            onOpen = { d -> entrance = false; talkOpen = false; onBack(); talkApp.openDestination.value = d },
        )
    }
}

/**
 * Today's news strip under the bedside clock (news ticker, slice 4): slower ([BedsideTickerRules.SPEED_DP_PER_S]) and
 * dimmer in Dark ([BedsideTickerRules.alpha]; whole in Light, A18); always drifting on the charger, calm on battery; Off in Appearance hides it, and
 * it fades away when quiet hours start. [openNews] gets a story's id, or "" for the match (News leads with it).
 */
@Composable
private fun BedsideNews(
    core: MekaCore, ticker: NewsTicker, todayMode: TickerMode, quiet: Boolean, charging: Boolean, modifier: Modifier,
    openNews: (String) -> Unit,
) {
    val reduced = Meka.reducedMotion
    AnimatedVisibility(
        visible = BedsideTickerRules.shown(todayMode, quiet, ticker),
        enter = fadeIn(MekaMotion.themeBlend(reduced)), exit = fadeOut(MekaMotion.themeBlend(reduced)),
        modifier = modifier,
    ) {
        NewsTickerStrip(
            core, ticker, BedsideTickerRules.mode(todayMode, charging), Modifier.alpha(BedsideTickerRules.alpha(Meka.theme.isDark)),
            openStory = { openNews(it) }, openMatch = { openNews("") },
            speedDpPerS = BedsideTickerRules.SPEED_DP_PER_S, stillInset = MekaSpace.gutter, gold = BedsideGold.NEWS_IS_GOLD,
            fillWhenStill = BedsideTickerRules.FILLS_WHEN_STILL,
        )
    }
}

/**
 * The clock half: the time and date, with the watch face beside them when the half holds it ([ringSize] non-null). The
 * face draws itself in once as the clock appears (the quick draw; reduced motion: at once), then lives; a tap (tick
 * haptic, the press) opens the whole day ([onOpenDay]).
 */
@Composable
private fun ClockHalf(v: BedsideView, face: WatchFace?, ringSize: Dp?, onOpenDay: () -> Unit, modifier: Modifier) {
    val reduced = Meka.reducedMotion
    val primary by animateColorAsState(if (v.dim) Meka.colors.textTertiary else Meka.colors.textPrimary, MekaMotion.themeBlend(reduced), label = "clock")
    val secondary by animateColorAsState(if (v.dim) Meka.colors.textTertiary else Meka.colors.textSecondary, MekaMotion.themeBlend(reduced), label = "date")
    val ringAlpha by animateFloatAsState(WatchFaceRules.bedsideAlpha(v.dim), MekaMotion.themeBlend(reduced), label = "ringDim")
    var play by remember { mutableStateOf(if (reduced) DayRingPlay.STILL else DayRingPlay.QUICK) }
    Row(modifier, horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        if (face != null && ringSize != null) {
            WatchFaceDial(
                face, play, played = { play = DayRingPlay.STILL },
                modifier = Modifier.graphicsLayer { alpha = ringAlpha },
                size = ringSize, onOpen = onOpenDay, bedside = true, quiet = v.dim,
            )
            Spacer(Modifier.width(MekaSpace.xl))
        }
        Column(verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.appear(rememberAppearance(0)).semantics { contentDescription = "${v.time}, ${v.dateLabel}" }) {
                RollingTime(v.time, primary, reduced)
            }
            Text(v.dateLabel, style = MekaType.itemMeta, color = secondary, modifier = Modifier.appear(rememberAppearance(1)))
        }
    }
}

/** The time with each changed character rolling up on its own, so 06:59 → 07:00 rolls three digits and 07:00 → 07:01 one. */
@Composable
private fun RollingTime(time: String, color: androidx.compose.ui.graphics.Color, reduced: Boolean) {
    val style = MekaType.clock.copy(fontFeatureSettings = "tnum")
    androidx.compose.foundation.layout.Row {
        time.forEachIndexed { i, ch ->
            AnimatedContent(
                targetState = ch,
                transitionSpec = {
                    if (reduced) fadeIn(MekaMotion.appear(true)) togetherWith fadeOut(MekaMotion.appear(true))
                    else (slideInVertically(MekaMotion.replan(false)) { it / 2 } + fadeIn(MekaMotion.appear(false))) togetherWith
                        (slideOutVertically(MekaMotion.replan(false)) { -it / 2 } + fadeOut(MekaMotion.appear(false)))
                },
                label = "digit-$i",
            ) { c -> Text(c.toString(), style = style, color = color, textAlign = TextAlign.Center) }
        }
    }
}

@Composable
private fun DayHalf(
    v: BedsideView, modifier: Modifier, needsYou: Int, wakeListening: Boolean, onHello: () -> Unit,
    onOrbPlaced: (androidx.compose.ui.geometry.Offset) -> Unit = {}, speaking: Boolean = false, onOpen: (BedsideOpens) -> Unit,
) {
    val reduced = Meka.reducedMotion
    val haptics = rememberMekaHaptics()
    val text by animateColorAsState(if (v.dim) Meka.colors.textTertiary else Meka.colors.textPrimary, MekaMotion.themeBlend(reduced), label = "day")
    val alarmColor by animateColorAsState(
        when { v.dim || !v.alarmSet -> Meka.colors.textTertiary; BedsideGold.ALARM_IS_GOLD -> Meka.colors.accent; else -> Meka.colors.textPrimary },
        MekaMotion.themeBlend(reduced), label = "alarm",
    )
    Column(modifier.padding(horizontal = MekaSpace.gutter, vertical = MekaSpace.l), verticalArrangement = Arrangement.spacedBy(MekaSpace.m)) {
        Row(Modifier.fillMaxWidth().appear(rememberAppearance(2)), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                Text(LoneWordGlue.kept(v.alarmLine), style = MekaType.itemMeta, color = alarmColor,
                    modifier = Modifier.semantics { litGold = BedsideGold.ALARM_IS_GOLD })
                // Week 10 A3 (g12 3): when the alarm is Navilife's wake alarm, why ("Earlier than your 06:30 · for …").
                v.alarmWhy?.let { DotListText(it, style = MekaType.itemMeta, color = Meka.colors.textTertiary, glue = LoneWordGlue::kept) }
            }
            // "Hello, Navilife" slice 2: the Hello orb where the mic was; a tap greets him, then listens.
            os.meka.android.ask.BedsideHelloOrb(needsYou, onHello, dim = v.dim, onPlaced = onOrbPlaced, speaking = speaking)
        }
        // Slice 3: while it listens for the phrase, a brass dot and the line say so (the visible indicator).
        os.meka.android.ask.HelloWakeLine(wakeListening, Modifier.align(Alignment.End))
        val opens = v.opens
        // Walk-through 2026-11-22 g3b 10: what's next sits in a card (surface, large radius, Light's edge, words 16 dp
        // in), as Shut down's and the Brief's sections, not bare text on black; the whole card is the tap that opens the
        // brief or tomorrow. The 16 dp inset keeps the heading clear of the corner (the A10 cut "U" of "UP NEXT").
        // In quiet hours the card's surface fades with the words, so the stand stays dark at night.
        val shape = RoundedCornerShape(MekaRadius.l)
        val cardAlpha by animateFloatAsState(if (v.dim) 0.4f else 1f, MekaMotion.themeBlend(reduced), label = "bedside-card")
        Column(
            Modifier.fillMaxWidth().appear(rememberAppearance(3))
                .clip(shape).lightCardEdge(shape).background(Meka.colors.surface.copy(alpha = Meka.colors.surface.alpha * cardAlpha))
                .then(if (opens != null) Modifier.clickable(role = Role.Button) { haptics.tick(); onOpen(opens) } else Modifier)
                .testTag(BEDSIDE_CARD_TAG)
                .padding(horizontal = MekaSpace.m, vertical = MekaSpace.m),
            verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
        ) {
            // Walk-through 2026-12-01 A3 (g3b 3): "Open the brief ›" sat under the lines and was cut by the card's foot on
            // the 07:40 stand ("Onen the brief"). It now ends the heading's row, so it is laid first and always whole;
            // the lines take what height is left and show only the lines that fit whole (WholeLines), never half of one.
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    v.heading.uppercase(), style = MekaType.sectionLabel, maxLines = 1,
                    color = if (v.dim) Meka.colors.textTertiary else Meka.colors.textSecondary, modifier = Modifier.weight(1f),
                )
                if (opens != null) {
                    val gold = BedsideGold.linkIsGold(opens, v.dim)
                    Text(
                        if (opens == BedsideOpens.BRIEF) "Open the brief ›" else "See tomorrow ›",
                        style = MekaType.caption, maxLines = 1, softWrap = false,
                        color = if (gold) Meka.colors.accent else Meka.colors.textTertiary,
                        modifier = Modifier.padding(start = MekaSpace.m).testTag(BEDSIDE_LINK_TAG).semantics { litGold = gold },
                    )
                }
            }
            AnimatedContent(
                targetState = v.lines,
                transitionSpec = { fadeIn(MekaMotion.appear(reduced)) togetherWith fadeOut(MekaMotion.appear(reduced)) },
                label = "bedside-lines",
                modifier = Modifier.weight(1f, fill = false),
            ) { lines ->
                WholeLines(gap = MekaSpace.xxs) {
                    // Walk-through 2026-11-22 A22: "First thing 07:00 Gym before / work · 1 event · 2 tasks" and "… · home /
                    // about 16:50" wrapped mid-part; a line that wraps breaks at a dot and drops it.
                    lines.forEachIndexed { i, line ->
                        DotListText(line, style = if (i == 0) MekaType.body else MekaType.itemMeta, color = if (i == 0) text else Meka.colors.textTertiary,
                            glue = FoldModeRules::bedsideLineKept)
                    }
                }
            }
        }
    }
}

/**
 * The bedside card's lines laid top down, keeping only the lines that fit the height given whole (walk-through
 * 2026-12-01 A3): on a short stand the last line goes, never half of it. The first line always shows.
 */
@Composable
private fun WholeLines(gap: Dp, content: @Composable () -> Unit) {
    Layout(content) { measurables, constraints ->
        val gapPx = gap.roundToPx()
        val placeables = measurables.map { it.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)) }
        val shown = WholeLinesRules.fits(placeables.map { it.height }, gapPx, constraints.maxHeight)
        val height = placeables.take(shown).sumOf { it.height } + gapPx * (shown - 1).coerceAtLeast(0)
        val width = placeables.take(shown).maxOfOrNull { it.width } ?: 0
        layout(width.coerceIn(constraints.minWidth, constraints.maxWidth), height.coerceIn(constraints.minHeight, constraints.maxHeight)) {
            var y = 0
            placeables.take(shown).forEach { p -> p.placeRelative(0, y); y += p.height + gapPx }
        }
    }
}

/** How many of the lines (their heights, top down, [gap] apart) fit [max] whole; the first always counts. */
internal object WholeLinesRules {
    fun fits(heights: List<Int>, gap: Int, max: Int): Int {
        if (heights.isEmpty()) return 0
        var used = heights[0]
        var n = 1
        for (h in heights.drop(1)) {
            if (max != Constraints.Infinity && used + gap + h > max) break
            used += gap + h; n++
        }
        return n
    }
}

/** "Open the brief ›" / "See tomorrow ›" on the bedside card's heading row; the screen tests find it by this. */
const val BEDSIDE_LINK_TAG = "bedside-link"

/** The card holding the bedside's heading and lines (walk-through 2026-11-22 g3b 10); the screen tests find it by this. */
const val BEDSIDE_CARD_TAG = "bedside-card"

/**
 * "Hello, Navilife" slice 9: the entrance's stage over the bedside clock, fed by Talk's state as the shell's is: it flies
 * up from the bedside orb at [orbAt], greets ([MekaApplication.talkNow] = HELLO) as the points re-form, the cards rise
 * round it, and a swipe down / Back / "thanks" shrinks it back into the orb. [onClosed] says whether Talk's pane stays
 * up (an answer only Ask draws); a greeting card leaves the clock for its screen ([onOpen]). Motion: [os.meka.android.ask.HelloStage].
 */
@Composable
private fun BedsideHelloStage(
    app: os.meka.android.MekaApplication,
    orbAt: androidx.compose.ui.geometry.Offset,
    needsYou: Int,
    calm: Boolean,
    onClosed: (keepTalk: Boolean) -> Unit,
    onOpen: (os.meka.android.shell.ShellDestination) -> Unit,
) {
    val phase by app.talkPhase.collectAsState()
    val said by app.talkSaid.collectAsState()
    val heard by app.talkHeard.collectAsState()
    val level by app.talkLevel.collectAsState()
    val greeting by app.helloGreeting.collectAsState()
    val answerCards by app.talkAnswerCards.collectAsState()
    val cardsDone by app.talkCardsDone.collectAsState()
    val needsAsk by app.talkNeedsAsk.collectAsState()
    val problem by app.talkProblem.collectAsState()
    os.meka.android.ask.HelloStage(
        os.meka.core.domain.EntranceKind.BIG, orbAt, phase, level, heard, said, needsYou,
        cards = os.meka.android.ask.StageCards(greeting, answerCards, cardsDone, needsAsk),
        onGreet = { os.meka.android.ask.helloAtBedside(app) },
        onStop = { app.talkStopNow.value = true },
        onClosed = { onClosed(os.meka.core.domain.HelloEntrance.standKeepsTalk(app.talkNeedsAsk.value)) },
        // Meka 2026-10-24 14:34: it says why it can't listen instead of closing; a tap tries again.
        problem = problem,
        onRetry = { app.talkListenNow.value = true },
        onOpenSettings = { os.meka.android.ask.StageCloseLog.openMicSettings(app) },
        onWhy = { os.meka.android.ask.StageCloseLog.record(app, it) },
        onOpen = { open ->
            onOpen(
                when (open) {
                    os.meka.core.domain.HelloOpen.NEEDS_YOU -> os.meka.android.shell.ShellDestination.NEEDS_YOU
                    os.meka.core.domain.HelloOpen.CALENDAR -> os.meka.android.shell.ShellDestination.CALENDAR
                    os.meka.core.domain.HelloOpen.COMMUTE, os.meka.core.domain.HelloOpen.TODAY -> os.meka.android.shell.ShellDestination.TODAY
                },
            )
        },
        onCard = { app.talkCardTap.value = it },
        fromSize = os.meka.core.domain.HelloOrb.BEDSIDE_SIZE,
        calm = calm,
    )
}

/**
 * The Talk pane over the bedside clock (Talk without tapping the mic, slice 3): "‹ Clock", the title, and Ask's field
 * with the orb, which starts listening as it appears (the mic set [MekaApplication.talkNow]); answers and their cards
 * show under it as on Ask, with the undo bar at the foot. Motion: MekaPane's spring; the orb as on Ask.
 */
@Composable
private fun BedsideTalkPane(core: MekaCore, onClose: () -> Unit) {
    val undo = os.meka.android.calendar.rememberEventUndo()
    Box(Modifier.fillMaxSize().background(Meka.colors.background)) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.safeDrawing).padding(MekaSpace.gutter),
            verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
        ) {
            Text(TalkStartRules.BEDSIDE_BACK, style = MekaType.itemMeta, color = if (BedsideGold.SHEET_BACK_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary,
                modifier = Modifier.clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button) { onClose() }.minTouch()
                    .semantics { litGold = BedsideGold.SHEET_BACK_IS_GOLD })
            Text(TalkStartRules.BEDSIDE_TITLE, style = MekaType.greeting, color = Meka.colors.textPrimary, modifier = Modifier.appear(rememberAppearance(0)))
            // Search isn't reachable at the bedside: when asking can't work, the field's tap just closes the pane.
            os.meka.android.ask.AskMekaSection(core, undo, openSearch = { _, _ -> onClose() }, modifier = Modifier.appear(rememberAppearance(1)), matches = false)
        }
        os.meka.android.calendar.EventUndoBar(undo, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing), backdrop = null)
    }
}

/** The phone's own next alarm (the Clock app's), if one is set. MEKA's own alarms join it with the Alarms item. */
private fun nextAlarm(context: Context): Long? =
    (context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager)?.nextAlarmClock?.triggerTime

/** Plugged in (or full on the charger). Reads the sticky battery broadcast; registers nothing. */
private fun isCharging(context: Context): Boolean {
    val status: Intent = ContextCompat.registerReceiver(context, null, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        ?: return false
    return status.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
}

/**
 * The bedside clock as the charging screen saver (bedside clock, slice 3; [BedsideDreamService]): the watch face and
 * the time with the date, then the next alarm and this part of the day's lines, centred, with nothing to press (a
 * touch ends the screen saver). It refreshes Today each minute itself (the app's shell may not be running), dims in
 * quiet hours ([onDim] drops the screen to its dimmest) and drifts a few dp every couple of minutes
 * ([os.meka.core.domain.BedsideDreamRules.shift]) so a screen on all night doesn't mark.
 *
 * Motion: the clock fades up and the lines stagger in as on the bedside clock; the face draws itself in once; changed
 * digits roll up; dimming blends the colours across; the drift glides slowly. Reduced motion: cross-fades, the face
 * drawn at once and still, the drift a jump.
 */
@Composable
fun BedsideDream(core: MekaCore, onDim: (Boolean) -> Unit) {
    val faceClock = remember(core) { os.meka.android.today.FaceClock(core.clockShiftMs()) { core.zoneOffsetMs(it) } }
    androidx.compose.runtime.CompositionLocalProvider(os.meka.android.today.LocalFaceClock provides faceClock) {
        BedsideDreamContent(core, onDim)
    }
}

@Composable
private fun BedsideDreamContent(core: MekaCore, onDim: (Boolean) -> Unit) {
    val context = LocalContext.current
    var v by remember { mutableStateOf(core.bedsideDream(nextAlarm(context))) }
    LaunchedEffect(core) {
        while (true) {
            runCatching { core.tick() }
            v = core.bedsideDream(nextAlarm(context))
            val now = System.currentTimeMillis()
            delay((60_000 - now % 60_000).coerceIn(250, 5_000))
        }
    }
    LaunchedEffect(v.dim) { onDim(v.dim) }
    val today by core.today.collectAsState()
    val reduced = Meka.reducedMotion
    val drift = androidx.compose.animation.core.tween<Dp>(if (reduced) 0 else 4_000)
    val dx by androidx.compose.animation.core.animateDpAsState(v.shiftXDp.dp, drift, label = "driftX")
    val dy by androidx.compose.animation.core.animateDpAsState(v.shiftYDp.dp, drift, label = "driftY")
    val primary by animateColorAsState(if (v.dim) Meka.colors.textTertiary else Meka.colors.textPrimary, MekaMotion.themeBlend(reduced), label = "dreamClock")
    val secondary by animateColorAsState(if (v.dim) Meka.colors.textTertiary else Meka.colors.textSecondary, MekaMotion.themeBlend(reduced), label = "dreamDate")
    val alarmColor by animateColorAsState(
        when { v.dim || !v.alarmSet -> Meka.colors.textTertiary; BedsideGold.ALARM_IS_GOLD -> Meka.colors.accent; else -> Meka.colors.textPrimary },
        MekaMotion.themeBlend(reduced), label = "dreamAlarm",
    )
    val ringAlpha by animateFloatAsState(WatchFaceRules.bedsideAlpha(v.dim), MekaMotion.themeBlend(reduced), label = "dreamRing")
    var play by remember { mutableStateOf(if (reduced) DayRingPlay.STILL else DayRingPlay.QUICK) }
    androidx.compose.foundation.layout.BoxWithConstraints(
        Modifier.fillMaxSize().background(Meka.colors.background).windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.Center,
    ) {
        val ring = FoldModeRules.bedsideRingDp(maxHeight.value * 0.55f, maxWidth.value)?.dp
        val face = today.watchFace.takeIf { today.timeline.dateLabel.isNotEmpty() }
        Column(
            Modifier.offset(dx, dy).padding(MekaSpace.gutter),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(MekaSpace.l),
        ) {
            Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                if (face != null && ring != null) {
                    WatchFaceDial(
                        face, play, played = { play = DayRingPlay.STILL },
                        modifier = Modifier.graphicsLayer { alpha = ringAlpha },
                        size = ring, onOpen = null, bedside = true, quiet = v.dim,
                    )
                    Spacer(Modifier.width(MekaSpace.xl))
                }
                Column(verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.appear(rememberAppearance(0)).semantics { contentDescription = "${v.time}, ${v.dateLabel}" }) {
                        RollingTime(v.time, primary, reduced)
                    }
                    Text(v.dateLabel, style = MekaType.itemMeta, color = secondary, modifier = Modifier.appear(rememberAppearance(1)))
                }
            }
            Column(
                Modifier.appear(rememberAppearance(2)),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
            ) {
                Text(LoneWordGlue.kept(v.alarmLine), style = MekaType.itemMeta, color = alarmColor, modifier = Modifier.semantics { litGold = BedsideGold.ALARM_IS_GOLD })
                // Week 10 A3 (g12 3): why the wake alarm isn't the phone's own, under it.
                v.alarmWhy?.let { DotListText(it, style = MekaType.itemMeta, color = Meka.colors.textTertiary, glue = LoneWordGlue::kept, textAlign = TextAlign.Center) }
                Spacer(Modifier.height(MekaSpace.xs))
                Text(v.heading.uppercase(), style = MekaType.sectionLabel, color = secondary)
                AnimatedContent(
                    targetState = v.lines,
                    transitionSpec = { fadeIn(MekaMotion.appear(reduced)) togetherWith fadeOut(MekaMotion.appear(reduced)) },
                    label = "dream-lines",
                ) { lines ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                        lines.forEachIndexed { i, line ->
                            DotListText(
                                line, style = if (i == 0) MekaType.body else MekaType.itemMeta,
                                color = if (i == 0) primary else Meka.colors.textTertiary, glue = FoldModeRules::bedsideLineKept, textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }
}
