package os.meka.android.notify

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import os.meka.android.MekaApplication
import os.meka.android.ask.LifePageHeader
import os.meka.android.ask.litGold
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.lightCardEdge
import os.meka.android.designsystem.TouchPill
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.work.WorkAlerts
import os.meka.core.domain.DeviceAlerts
import os.meka.core.domain.LocalClock
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.NoticeSource
import os.meka.core.domain.NotificationSettings
import os.meka.core.domain.NotificationsPageRules
import os.meka.core.domain.NotifyQuietChoiceRules
import os.meka.core.domain.NotifyRules
import os.meka.core.domain.NotifyTestRules
import os.meka.core.facade.MekaCore
import os.meka.android.shell.SharedMotion
import os.meka.android.shell.MoreItem
import os.meka.android.designsystem.sharedTitleInPane

private const val STEP_MINUTES = 15

/**
 * Notification settings (governor v1): what this phone posts, quiet hours, the two digests, and which tier each kind
 * of notice uses. Quiet hours, digests and tiers sync with the Mac; "This phone" is this phone's own.
 *
 * Motion: sections stagger in; "This phone" and each kind of notice are a row whose sheet rises over a scrim, its lit
 * dot blending across (walk-through week 5, A17: they were open chip rows); the quiet-hour times unfold in quiet hours'
 * sheet when On is chosen there (week 6, A17: they were open on the page under a heading repeating the row); the
 * "what happens next" lines cross-fade as settings change. Reduced motion: cross-fades only.
 *
 * Found and fixing, week 8, A15 ([NotificationsPageRules]): the rule the page said in three paragraphs is behind the
 * title's ⓘ (its words unfold on the expand spring, tick haptic); Allow, Send a test and what the test came to sit in the
 * Alerts card, Allow being the page's one gold thing.
 *
 * Quality gate slice 57: the chips wrap onto new lines instead of scrolling off the cover screen's edge; every chip,
 * switch row and − / + answers a 48 dp touch; the pane's lines keep their last words and dots together ([LoneWordGlue]).
 */
@Composable
fun NotificationsPane(core: MekaCore, onClose: () -> Unit) {
    val context = LocalContext.current
    val governor = (context.applicationContext as MekaApplication).governor
    val settings by core.notificationSettings.collectAsState()
    val preview by core.notificationPreview.collectAsState()
    val device by governor.device.collectAsState()
    val scope = rememberCoroutineScope()
    val haptics = rememberMekaHaptics()
    var infoOpen by rememberSaveable { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var allowed by remember { mutableStateOf(WorkAlerts.canPost(context)) }
    LaunchedEffect(Unit) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { allowed = WorkAlerts.canPost(context) }
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = WorkAlerts.canPost(context) }
    val quiet = settings.quiet
    fun saveQuiet(enabled: Boolean = quiet.enabled, start: Int = quiet.startMinute, end: Int = quiet.endMinute) =
        scope.launch { core.setQuietHours(enabled, start, end) }

    Column(
        Modifier.fillMaxSize().testTag("notifications-pane").verticalScroll(rememberScrollState()).padding(MekaSpace.gutter),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        Text("Close", style = MekaType.itemMeta, color = if (NotificationsPageRules.CLOSE_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary,
            modifier = Modifier.clickable(role = Role.Button) { onClose() }.minTouch().semantics { litGold = NotificationsPageRules.CLOSE_IS_GOLD })
        // Week 8, A15: the rule the page said three times is said once, behind the title's ⓘ.
        LifePageHeader(
            NotificationsPageRules.TITLE, NotificationsPageRules.info(settings, mac = false), infoOpen,
            titleModifier = Modifier.sharedTitleInPane(SharedMotion.paneKey(MoreItem.NOTIFICATIONS)).appear(rememberAppearance(0)),
            // Week 9, A12 (g14 10): the open help keeps 16 dp over the lines under it, not the page's 8.
            infoBelow = NotificationsPageRules.HELP_EXTRA_DP.dp,
            onInfo = { haptics.tick(); infoOpen = !infoOpen }, onAdd = null,
        )
        Column(Modifier.appear(rememberAppearance(0))) {
            // Walk-through week 6, A17 (g5b 5): the quiet hours' row says their times; up here only "Quiet until 06:45".
            val quietLine = NotifyQuietChoiceRules.pageLine(preview)
            AnimatedVisibility(
                quietLine != null,
                enter = if (Meka.reducedMotion) fadeIn() else expandVertically() + fadeIn(),
                exit = if (Meka.reducedMotion) fadeOut() else shrinkVertically() + fadeOut(),
            ) {
                Text(LoneWordGlue.kept(quietLine ?: preview.quietLine), style = MekaType.itemMeta, color = Meka.colors.textSecondary)
            }
            Crossfade(preview.digestLine, animationSpec = MekaMotion.appear(Meka.reducedMotion), label = "digest-line") {
                Text(LoneWordGlue.kept(it), style = MekaType.itemMeta, color = Meka.colors.textSecondary)
            }
        }

        // Found and fixing week 5 (A8): say plainly when nothing can reach this phone, as Health does. Week 9, A11 (g14 3):
        // it is the Alerts card's own line between its row and Allow, in the card's ink, not a loose red sentence up here.
        val offLine = NotificationsPageRules.offCardLine(allowed, device == DeviceAlerts.OFF, mac = false)

        Spacer(Modifier.height(MekaSpace.m))
        Label("This phone", 1)
        // Walk-through week 5, A17: no open chip rows on a page; one row says what's chosen and opens the choices.
        var sheetFor by rememberSaveable { mutableStateOf<String?>(null) }
        // Send a test (slice 2): a local notification and a push through MEKA's server, each with what came of it.
        val testRun by NotifyTester.run.collectAsState()
        var nowMs by remember { mutableStateOf(System.currentTimeMillis()) }
        val testView = testRun?.let { NotifyTestRules.view(it, nowMs) }
        LaunchedEffect(testRun, testView?.done) {
            while (testRun != null && testView?.done == false) { delay(1_000); nowMs = System.currentTimeMillis() }
        }
        // Walk-through week 6, A13 (g5b 1): Send a test only when a test can arrive, so Allow is the one gold action while
        // the system blocks Navilife and nothing is offered under "posts nothing here".
        val canTest = NotifyRules.canSendTest(allowed, device == DeviceAlerts.OFF)
        val canAllow = !allowed && device != DeviceAlerts.OFF
        // Week 8, A15: what to do about this phone's alerts, and what a test came to, sit in the Alerts card; Allow is the
        // page's one gold thing, Send a test is in ink.
        val under: @Composable () -> Unit = {
            offLine?.let {
                Text(LoneWordGlue.kept(it), style = MekaType.itemMeta,
                    color = if (NotificationsPageRules.OFF_IS_RED) Meka.colors.critical else Meka.colors.textSecondary,
                    modifier = Modifier.testTag(NOTIFY_OFF_LINE_TAG))
            }
            if (canAllow) CardPill("Allow notifications", NotificationsPageRules.ALLOW_IS_GOLD) {
                if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
                else runCatching {
                    context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
                }
            }
            if (canTest) CardPill(if (testRun == null || testView?.done == true) "Send a test" else "Sending a test…", NotificationsPageRules.TEST_IS_GOLD) {
                if (testRun == null || testView?.done == true) {
                    haptics.tick(); nowMs = System.currentTimeMillis()
                    NotifyTester.start(context.applicationContext as MekaApplication)
                }
            }
            AnimatedVisibility(
                canTest && testView != null,
                enter = if (Meka.reducedMotion) fadeIn() else expandVertically() + fadeIn(),
                exit = if (Meka.reducedMotion) fadeOut() else shrinkVertically() + fadeOut(),
            ) {
                Column {
                    testView?.let { v ->
                        Crossfade(v.localLine, animationSpec = MekaMotion.appear(Meka.reducedMotion), label = "test-local") {
                            Text(LoneWordGlue.kept(it), style = MekaType.itemMeta, color = testColor(v.localOk))
                        }
                        Crossfade(v.pushLine, animationSpec = MekaMotion.appear(Meka.reducedMotion), label = "test-push") {
                            Text(LoneWordGlue.kept(it), style = MekaType.itemMeta, color = testColor(v.pushOk))
                        }
                        v.hint?.let { Text(LoneWordGlue.kept(it), style = MekaType.caption, color = Meka.colors.textTertiary) }
                    }
                }
            }
        }
        // Week 9, A10 (g14 4): ending on a pill, the card keeps its side padding under it (the pill's 48 dp tap already
        // holds 8 dp of its room); what a test came to ends on a line, which keeps the lines' own 4 dp.
        val linesLast = (canTest && testView != null) || (!canAllow && !canTest && offLine != null)
        // Week 10, A11 (g16 6): while Android blocks Navilife, "blocked" was the row's "Not allowed yet ›", the line and
        // Allow; the card is now the line and Allow alone, and the Alerts row comes back once notifications are allowed.
        if (NotificationsPageRules.alertsRowShown(allowed, device == DeviceAlerts.OFF)) {
            NotifyChoiceRowView(
                NotifyRules.deviceRow(device, allowed = allowed), Modifier.appear(rememberAppearance(1)),
                under = under.takeIf { canAllow || canTest || offLine != null },
                underBottom = if (linesLast) MekaSpace.xxs else PILL_LAST_BOTTOM,
            ) { sheetFor = DEVICE_SHEET }
        } else {
            val shape = RoundedCornerShape(MekaRadius.m)
            Column(
                Modifier.appear(rememberAppearance(1)).fillMaxWidth().clip(shape).lightCardEdge(shape)
                    .background(Meka.colors.surface).testTag(NOTIFY_BLOCKED_CARD_TAG)
                    // the row card's own xs, which this card has none of, over the pill's room
                    .padding(start = MekaSpace.m, end = MekaSpace.m, top = MekaSpace.m, bottom = PILL_LAST_BOTTOM + MekaSpace.xs),
                verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
            ) { under() }
        }

        Spacer(Modifier.height(MekaSpace.m))
        // Week 9, A10 (g14 4): quiet hours share the digests' section, so no unlabelled band sits on either side of them.
        Label(NotificationsPageRules.TIMING_LABEL, 2)
        // Walk-through week 5, A17: the switch is a card row ("Quiet hours" · "22:00–07:00" ›) opening On · Off.
        // Week 6, A17 (g5b 5): no heading repeating the row's title, and From / Until live in the row's sheet.
        NotifyChoiceRowView(NotifyQuietChoiceRules.quietRow(quiet.enabled, quiet.summary), Modifier.appear(rememberAppearance(2))) { sheetFor = QUIET_SHEET }
        listOf(NotificationSettings.MIDDAY, NotificationSettings.EVENING).forEach { minute ->
            // Walk-through week 5, A17: each digest's switch is a card row ("Midday · 12:30" · "On" ›) opening On · Off.
            NotifyChoiceRowView(NotifyQuietChoiceRules.digestRow(minute, settings.hasDigest(minute)), Modifier.appear(rememberAppearance(3))) {
                sheetFor = DIGEST_SHEET + minute
            }
        }

        Spacer(Modifier.height(MekaSpace.m))
        Label("What goes where", 4)
        Column(Modifier.appear(rememberAppearance(4)), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
            NoticeSource.ADJUSTABLE.forEach { source -> // approvals always reach you (ADR-006), so they aren't listed
                NotifyChoiceRowView(NotifyRules.tierRow(settings, source)) { sheetFor = source.name }
            }
        }
        Spacer(Modifier.height(MekaSpace.xl))

        when (val open = sheetFor) {
            null -> Unit
            QUIET_SHEET -> NotifyChoiceSheetView(
                NotifyQuietChoiceRules.quietSheet(quiet.enabled, settings.digestsOn),
                onChoose = { name -> NotifyQuietChoiceRules.named(quiet.enabled, name)?.let { on -> saveQuiet(enabled = on) } },
                onClose = { sheetFor = null },
                keepOpen = NotifyQuietChoiceRules::keepsSheetOpen,
            ) {
                // From and Until unfold under On once it's chosen, in the sheet (they were open on the page).
                AnimatedVisibility(
                    quiet.enabled,
                    enter = if (Meka.reducedMotion) fadeIn() else expandVertically() + fadeIn(),
                    exit = if (Meka.reducedMotion) fadeOut() else shrinkVertically() + fadeOut(),
                ) {
                    Column(Modifier.testTag("notify-quiet-times")) {
                        TimeStepper("From", quiet.startMinute) { saveQuiet(start = it) }
                        TimeStepper("Until", quiet.endMinute) { saveQuiet(end = it) }
                    }
                }
            }
            DIGEST_SHEET + NotificationSettings.MIDDAY, DIGEST_SHEET + NotificationSettings.EVENING -> {
                val minute = open.removePrefix(DIGEST_SHEET).toInt()
                val on = settings.hasDigest(minute)
                NotifyChoiceSheetView(
                    NotifyQuietChoiceRules.digestSheet(minute, on),
                    onChoose = { name -> NotifyQuietChoiceRules.named(on, name)?.let { next -> scope.launch { core.setDigest(minute, next) } } },
                    onClose = { sheetFor = null },
                )
            }
            DEVICE_SHEET -> NotifyChoiceSheetView(
                NotifyRules.deviceSheet(device, DEVICE_TITLE),
                onChoose = { name -> NotifyRules.deviceNamed(name)?.let { governor.setDevice(it) } },
                onClose = { sheetFor = null },
            )
            else -> NoticeSource.entries.firstOrNull { it.name == open }?.let { source ->
                NotifyChoiceSheetView(
                    NotifyRules.tierSheet(settings, source),
                    onChoose = { name -> NotifyRules.tierNamed(name)?.let { t -> scope.launch { core.setNoticeTier(source, t) } } },
                    onClose = { sheetFor = null },
                )
            } ?: run { sheetFor = null }
        }
    }
}

private const val DEVICE_TITLE = "This phone"

/** Why nothing reaches this phone, inside the Alerts card (week 9, A11, g14 3), for the screen tests. */
const val NOTIFY_OFF_LINE_TAG = "notify-off-line"

/** The Alerts card while Android blocks Navilife: its line and Allow, no row (week 10, A11). */
const val NOTIFY_BLOCKED_CARD_TAG = "notify-blocked-card"

/** The Alerts card's padding under a last pill: [NotificationsPageRules.CARD_PAD_DP] less the card's 8 dp and the pill's own 8 dp of tap. */
private val PILL_LAST_BOTTOM = (NotificationsPageRules.CARD_PAD_DP.dp - MekaSpace.xs - (MekaSpace.touch - os.meka.core.domain.DonePillSpec.HEIGHT_DP.dp) / 2)
    .coerceAtLeast(0.dp)
private const val DEVICE_SHEET = "device"
private const val QUIET_SHEET = "quiet"
private const val DIGEST_SHEET = "digest-"

@Composable
private fun testColor(ok: Boolean?) = when (ok) {
    true -> Meka.colors.textPrimary
    false -> Meka.colors.critical
    null -> Meka.colors.textSecondary
}

@Composable
private fun Label(text: String, index: Int) {
    Text(text.uppercase(), style = MekaType.sectionLabel, color = Meka.colors.textTertiary, modifier = Modifier.appear(rememberAppearance(index)))
}

@Composable
private fun TimeStepper(label: String, minute: Int, onChange: (Int) -> Unit) {
    val day = LocalClock.MINUTES_PER_DAY
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MekaType.itemMeta, color = Meka.colors.textSecondary, modifier = Modifier.weight(1f))
        os.meka.android.designsystem.StepGlyph(os.meka.android.designsystem.StepGlyphSpec.LESS, "$label 15 minutes earlier", atEnd = false,
            tag = "notify-step-less-$label", ink = !os.meka.core.domain.ChoiceSheetGold.STEPS_ARE_GOLD) { onChange((minute - STEP_MINUTES + day) % day) }
        Text(LocalClock.formatMinute(minute), style = MekaType.itemTitle, color = Meka.colors.textPrimary) // type: ok (a figure: the stepper's time, slice 4)
        os.meka.android.designsystem.StepGlyph(os.meka.android.designsystem.StepGlyphSpec.MORE, "$label 15 minutes later", atEnd = true,
            tag = "notify-step-more-$label", ink = !os.meka.core.domain.ChoiceSheetGold.STEPS_ARE_GOLD) { onChange((minute + STEP_MINUTES) % day) }
    }
}

/** A button inside the Alerts card: filled gold where the page's rules say so, else a quiet pill in ink. */
@Composable
private fun CardPill(label: String, gold: Boolean, onClick: () -> Unit) {
    TouchPill(
        label, if (gold) Meka.colors.accent else Meka.colors.surfaceRaised, if (gold) Meka.colors.onAccent else Meka.colors.textPrimary,
        Modifier.semantics { litGold = gold }, onClick = onClick,
    )
}
