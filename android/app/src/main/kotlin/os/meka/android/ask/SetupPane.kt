package os.meka.android.ask

import os.meka.android.designsystem.lightCardEdge
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.launch
import os.meka.android.MekaApplication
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
import os.meka.android.today.BatteryCare
import os.meka.android.work.MekaCallScreeningService
import os.meka.android.work.WorkAlerts
import os.meka.android.work.openListenerSettings
import os.meka.android.designsystem.DotListText
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.SetupDevice
import os.meka.core.domain.SetupFix
import os.meka.core.domain.SetupGold
import os.meka.core.domain.SetupRules
import os.meka.core.domain.SetupState
import os.meka.core.domain.SetupStep
import os.meka.core.domain.SetupView
import os.meka.android.designsystem.TouchPill
import os.meka.core.facade.MekaCore

/**
 * What only the Fold can tell Setup (Setup checklist, Meka approved 2026-10-09): notifications allowed, the battery
 * exemption, notification access, the call screening role, and the family and request-watch lists (which stay on
 * the phone; only the checklist's words are made from them). Read fresh each time.
 */
object SetupDeviceFacts {
    private const val PREFS = "meka-setup"
    private const val HIDDEN_DAY = "hidden-day"

    fun facts(context: Context): SetupDevice {
        val app = context.applicationContext as? MekaApplication
        val captures = app?.let { runCatching { it.captures }.getOrNull() }
        return SetupDevice(
            mac = false,
            notificationsAllowed = WorkAlerts.canPost(context),
            batteryExempt = BatteryCare.facts(context).exempt,
            notificationAccess = androidx.core.app.NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName),
            callRoleHeld = MekaCallScreeningService.roleHeld(context),
            people = captures?.lists?.value,
            watch = captures?.watch?.value,
        )
    }

    /** Whether MEKA's bedside clock is Android's screen saver (bedside clock, slice 3). */
    fun screenSaver(context: Context): os.meka.core.domain.SetupScreenSaver =
        os.meka.core.domain.SetupScreenSaver(os.meka.android.fold.BedsideDreamService.isMeka(context))

    /** The day Meka said "Not today" to Today's setup card (local epoch day), if any. */
    fun hiddenDay(context: Context): Long? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(HIDDEN_DAY, Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE }

    fun hideToday(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(HIDDEN_DAY, today()).apply()
    }

    fun today(): Long = java.time.LocalDate.now().toEpochDay()
}

/** Does a step's button: the system's screens, or [openPane] for the steps done in a MEKA pane. Then [after]. */
@Composable
fun rememberSetupFixer(openPane: (SetupFix) -> Unit, after: () -> Unit): (SetupStep) -> Unit {
    val context = LocalContext.current
    val haptics = rememberMekaHaptics()
    val askRole = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { after() }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { after() }
    return remember(openPane) {
        { step: SetupStep ->
            haptics.light()
            when (val f = step.fix) {
                SetupFix.CALENDARS, SetupFix.WORK, SetupFix.VOICE, SetupFix.RECOVERY, SetupFix.ABOUT_YOU, SetupFix.MAIL -> f?.let(openPane)
                SetupFix.NOTIFICATION_ACCESS -> openListenerSettings(context)
                SetupFix.SCREEN_SAVER -> os.meka.android.fold.BedsideDreamService.openSettings(context)
                SetupFix.CALL_ROLE -> MekaCallScreeningService.roleRequest(context)?.let { runCatching { askRole.launch(it) } }
                SetupFix.BATTERY -> if (BatteryCare.facts(context).exempt) BatteryCare.openSamsung(context) else BatteryCare.allowInAndroid(context)
                SetupFix.NOTIFICATIONS -> {
                    val asked = Build.VERSION.SDK_INT >= 33 &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    if (asked) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
                    else runCatching {
                        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                    }
                }
                null -> Unit
            }
        }
    }
}

/**
 * Ask → More → Setup (Setup checklist, Meka approved 2026-10-09): every capability MEKA has, section by section, with
 * a tick or the next step and a button where it can be done from here. Checked on open and each time MEKA comes back
 * (after allowing something in Settings); a shimmer until the first answer.
 *
 * Motion: the pane springs up (MekaPane) with the row's title travelling in; the summary cross-fades and blends to the
 * strong ink while something is left; sections and their steps stagger in 40 ms apart; each dot's colour blends and its
 * line cross-fades as a step is done; a button presses in with a light haptic and hands over to the system's screen
 * or MEKA's pane. Reduced motion: cross-fades.
 */
@Composable
fun SetupPane(core: MekaCore, onClose: () -> Unit, openPane: (SetupFix) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val view by core.setupView.collectAsState()
    var checking by rememberSaveable { mutableStateOf(false) }
    fun check() = scope.launch {
        checking = true
        try { core.refreshSetup(SetupDeviceFacts.facts(context), SetupDeviceFacts.screenSaver(context)) } finally { checking = false }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { check() }
    val fix = rememberSetupFixer(openPane) { check() }
    SetupList(view, checking, onClose) { fix(it) }
}

/**
 * Setup's page drawn from [view] (quality gate slice 58: split from [SetupPane] so the shots draw it from invented
 * views; [SetupPane] checks the device and the server). The summary and each step's line keep their last words and
 * dots together ([LoneWordGlue]); a step's button is a slim [TouchPill] under its words (it sat beside them, squeezing
 * the line to a word a row on the cover screen, and was a ~30 dp tap).
 *
 * Found and fixing, week 8, A15: one button is gold, the first step this phone can do ([SetupGold.lead]); as it is done
 * the gold blends on to the next. Close, the summary and the dots are in the page's ink.
 */
@Composable
internal fun SetupList(view: SetupView?, checking: Boolean, onClose: () -> Unit, onFix: (SetupStep) -> Unit) {
    val reduced = Meka.reducedMotion
    val v = view
    val summaryColor by animateColorAsState(
        if (v != null && v.toDo > 0) inkOr(SetupGold.SUMMARY_IS_GOLD) else Meka.colors.textSecondary,
        MekaMotion.appear(reduced), label = "setup-summary",
    )

    Column(
        Modifier.fillMaxSize().testTag("setup-pane").verticalScroll(rememberScrollState()).padding(MekaSpace.gutter),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        Text("Close", style = MekaType.itemMeta, color = inkOr(SetupGold.CLOSE_IS_GOLD),
            modifier = Modifier.clickable(role = Role.Button) { onClose() }.semantics { litGold = SetupGold.CLOSE_IS_GOLD }.minTouch())
        Text("Setup", style = MekaType.pageTitle, color = Meka.colors.textPrimary,
            modifier = Modifier.sharedTitleInPane(SharedMotion.paneKey(MoreItem.SETUP)).appear(rememberAppearance(0)))
        Crossfade(v?.summary ?: (if (checking) "Checking…" else ""), animationSpec = MekaMotion.appear(reduced), label = "setup-summary-text") { s ->
            DotListText(s, style = MekaType.body, color = summaryColor, modifier = Modifier.appear(rememberAppearance(0)), glue = LoneWordGlue::kept)
        }
        if (v != null) {
            val lead = SetupGold.lead(v, mac = false)
            var step = 1
            v.sections.forEach { section ->
                Text(section.title.uppercase(), style = MekaType.sectionLabel, color = Meka.colors.textTertiary,
                    modifier = Modifier.padding(top = MekaSpace.m).semantics { heading() }.appear(rememberAppearance(step++)))
                section.steps.forEach { s ->
                    SetupStepView(s, Modifier.appear(rememberAppearance(step++)), gold = s.key == lead) { onFix(s) }
                }
            }
        } else {
            SkeletonRows(8, Modifier.padding(top = MekaSpace.xs))
        }
    }
}

/** The accent where [SetupGold] says gold, else the page's strong ink. */
@Composable
private fun inkOr(gold: Boolean): Color = if (gold) Meka.colors.accent else Meka.colors.textPrimary

@Composable
private fun setupColor(state: SetupState): Color = when (state) {
    SetupState.DONE -> Meka.colors.success
    SetupState.TODO -> inkOr(SetupGold.DOT_IS_GOLD)
    SetupState.ELSEWHERE, SetupState.LATER, SetupState.UNKNOWN -> Meka.colors.textTertiary
}

private fun spoken(state: SetupState) = when (state) {
    SetupState.DONE -> "done"
    SetupState.TODO -> "to do"
    SetupState.ELSEWHERE -> "on the other device"
    SetupState.LATER -> "comes later"
    SetupState.UNKNOWN -> "couldn't check"
}

/** A step's dot, and where its words start past it (the button under them lines up with the words). */
private val DOT = 10.dp
private val WORDS_START = DOT + MekaSpace.xs

@Composable
private fun SetupStepView(step: SetupStep, modifier: Modifier, gold: Boolean, onFix: () -> Unit) {
    val reduced = Meka.reducedMotion
    val dot by animateColorAsState(setupColor(step.state), MekaMotion.appear(reduced), label = "setup-dot")
    val label = step.fixLabel
    val button = SetupRules.hasButton(step) && label != null
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).lightCardEdge(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surface)
            .minTouch().padding(start = MekaSpace.m, end = MekaSpace.m, top = MekaSpace.xs, bottom = if (button) 0.dp else MekaSpace.xs),
    ) {
        Row(
            Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "${step.title}, ${spoken(step.state)}. ${step.line}" },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs),
        ) {
            Box(Modifier.size(DOT).clip(CircleShape).background(dot))
            Column(Modifier.weight(1f)) {
                Text(step.title, style = MekaType.body, color = Meka.colors.textPrimary)
                Crossfade(step.line, animationSpec = MekaMotion.appear(reduced), label = "setup-line") { l ->
                    Text(LoneWordGlue.kept(l), style = MekaType.caption, color = Meka.colors.textSecondary)
                }
            }
        }
        if (button && label != null) {
            // Under the words, lined up with them (past the dot), the 48 dp touch around a 32 dp pill.
            val fill by animateColorAsState(if (gold) Meka.colors.accent else Meka.colors.surfaceRaised, MekaMotion.appear(reduced), label = "setup-fill")
            val ink by animateColorAsState(if (gold) Meka.colors.onAccent else Meka.colors.textPrimary, MekaMotion.appear(reduced), label = "setup-ink")
            TouchPill(label, fill, ink, Modifier.padding(start = WORDS_START).semantics { litGold = gold },
                spoken = "$label · ${step.title}", onClick = onFix)
        }
    }
}

/**
 * Today's setup card (Setup checklist): while something is left, "SET UP NAVILIFE · 3 steps left · Outlook calendar,
 * Calendar editing, Pick a voice" with Open Setup (light haptic; slides to Ask with the Setup pane springing up) and
 * Not today (tick haptic; folds away until tomorrow). Checked on open, the server asked at most every quarter hour.
 * Motion: rises with Today's stagger; the line cross-fades; folds away on the expand spring. Reduced motion: fades.
 */
@Composable
fun SetupTodayCard(core: MekaCore, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = rememberMekaHaptics()
    val view by core.setupView.collectAsState()
    var hidden by remember { mutableLongStateOf(SetupDeviceFacts.hiddenDay(context) ?: Long.MIN_VALUE) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        scope.launch { runCatching { core.refreshSetup(SetupDeviceFacts.facts(context), SetupDeviceFacts.screenSaver(context), force = false) } }
    }
    val reduced = Meka.reducedMotion
    val shown = SetupRules.cardShown(view, hidden.takeIf { it != Long.MIN_VALUE }, SetupDeviceFacts.today())
    AnimatedVisibility(
        shown, modifier.fillMaxWidth(),
        enter = if (reduced) fadeIn(MekaMotion.appear(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false)),
        exit = if (reduced) fadeOut(MekaMotion.appear(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false)),
    ) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).lightCardEdge(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surface)
                .padding(start = MekaSpace.m, top = MekaSpace.m, end = MekaSpace.m, bottom = SETUP_CARD_BOTTOM),
            verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
        ) {
            Text("Set up Navilife".uppercase(), style = MekaType.sectionLabel, color = Meka.colors.textTertiary)
            // Found and fixing week 10, A2 (g11 3): where it wraps it breaks at its dot ("12 steps left / About you, …"),
            // never inside a step's name.
            Crossfade(view?.todayLine.orEmpty(), animationSpec = MekaMotion.appear(reduced), label = "setup-card") { t ->
                os.meka.android.designsystem.DotListText(t, style = MekaType.body, color = Meka.colors.textPrimary,
                    modifier = Modifier.fillMaxWidth().testTag(SETUP_TODAY_LINE_TAG))
            }
            // Walk-through 2026-11-15 A20: Open Setup and Not today are whole 48 dp targets (they were ~36 dp). The row
            // is drawn SETUP_LINKS_LIFT higher and the card's bottom inset is that much smaller, so the words sit where
            // they did and the card keeps its height: the open Fold's Schedule stays above it (innerSchedule).
            Row(Modifier.offset(y = -SETUP_LINKS_LIFT), horizontalArrangement = Arrangement.spacedBy(MekaSpace.m)) {
                // Week 10 A9 slice 5 (g11 4): the strong ink, so Today's one gold to tap is Up next's Done.
                Text("Open Setup", style = MekaType.itemMeta,
                    color = if (os.meka.core.domain.TodayGold.SETUP_OPEN_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary,
                    modifier = Modifier.clickable(role = Role.Button) {
                        haptics.light()
                        (context.applicationContext as? MekaApplication)?.let { app ->
                            app.openSetup.value = true
                            app.openDestination.value = os.meka.android.shell.ShellDestination.ASK
                        }
                    }.minTouch())
                Text("Not today", style = MekaType.itemMeta, color = Meka.colors.textSecondary,
                    modifier = Modifier.clickable(role = Role.Button) {
                        haptics.tick()
                        SetupDeviceFacts.hideToday(context)
                        hidden = SetupDeviceFacts.today()
                    }.minTouch())
            }
        }
    }
}

/** Half the height Open Setup / Not today gained as 48 dp targets (36 → 48): the row is lifted by it ... */
private val SETUP_LINKS_LIFT = 6.dp
/** ... and the card's bottom inset (16) loses the whole 12, so the card is as tall as before. */
private val SETUP_CARD_BOTTOM = 4.dp

/** Today's setup card's line (week 10 A2: laid at its dot where it wraps). */
internal const val SETUP_TODAY_LINE_TAG = "setup-today-line"
