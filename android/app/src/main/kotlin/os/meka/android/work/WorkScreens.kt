package os.meka.android.work

import android.Manifest
import os.meka.android.ask.PageClose
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import os.meka.android.ask.goldAction
import os.meka.android.ask.litGold
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch
import os.meka.android.MekaApplication
import os.meka.android.designsystem.TouchPill
import os.meka.android.designsystem.DonePill
import os.meka.android.designsystem.LightInk
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaHaptics
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.lightCardEdge
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.minTouchInPlace
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.designsystem.sharedTitleInPane
import os.meka.android.goals.GoalAddRowView
import os.meka.android.notify.NotifyChoiceRowView
import os.meka.android.notify.NotifyChoiceSheetView
import os.meka.android.shell.MoreItem
import os.meka.android.shell.SharedMotion
import os.meka.core.domain.AfterWorkDone
import os.meka.core.domain.AfterWorkSummary
import os.meka.core.domain.BlockedCallerRules
import os.meka.core.domain.BlockedCallersView
import os.meka.core.domain.CallAssistantRules
import os.meka.core.domain.CallChoiceRules
import os.meka.core.domain.CallScreeningRules
import os.meka.core.domain.CommuteRules
import os.meka.core.domain.ContactNumbers
import os.meka.core.domain.GroupChatRules
import os.meka.core.domain.HandleForMeRules
import os.meka.core.domain.HeldPreview
import os.meka.core.domain.HeldPreviewRow
import os.meka.core.domain.HeldPreviewRules
import os.meka.core.domain.LeavingRules
import os.meka.core.domain.LocalClock
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.PeopleLists
import os.meka.core.domain.PersonSummary
import os.meka.core.domain.RequestWatchRules
import os.meka.core.domain.WorkPeopleRules
import os.meka.core.domain.ScreenUnknownRules
import os.meka.core.domain.VoiceRecordingRules
import os.meka.core.domain.WorkSchedule
import os.meka.core.facade.MekaCore

internal const val STEP_MINUTES = 15

/** Under "While you're at work" (quality gate slice 37: drawn kept, so no word is left alone on the cover screen). */
internal const val AT_WORK_NOTE =
    "\"Urgent\" or \"emergency\" in a message, or anyone on your always-notify list, alerts you straight away. " +
        "Navilife never replies and never marks anything read. What it holds stays on this phone."

/** Work mode → Call assistant's rows (walk-through week 5, A17), for the screen tests. */
const val CALL_ASSISTANT_TAG = "call-row:assistant"
/** Walk-through 2026-12-06 A15: the hours' one card row and the editor it opens. */
const val WORK_HOURS_ROW_TAG = "work-hours-row"
const val WORK_HOURS_EDITOR_TAG = "work-hours-editor"
const val SCREEN_UNKNOWN_TAG = "call-row:screen-unknown"

/** Which of the call assistant's sheets is open. */
internal enum class CallSheet { ASSISTANT, UNKNOWN }

/** The hours' own switch line, either way. */
internal const val HOURS_ON_LINE = os.meka.core.domain.WorkPageGold.HOURS_ON
internal const val HOURS_OFF_LINE = os.meka.core.domain.WorkPageGold.HOURS_OFF

/** Under the call assistant's switch. */
internal fun callAssistantNote() =
    "At work, family, your always-notify list and anyone who calls twice within 3 minutes ring. Other calls are " +
        "declined, and your network's \"forward when busy\" sends them to ${CallScreeningRules.assistantName()}, " +
        "which takes a message. Declined calls still show as missed calls."

/**
 * Work mode settings (build plan M1): the switch, work hours, notification access, alerts, the two people
 * lists and Messages (the messages assistant's setup). The switch and hours sync with the Mac; the lists and everything held stay on this phone.
 */
@Composable
fun WorkPane(core: MekaCore, onClose: () -> Unit) {
    val context = LocalContext.current
    val store = (context.applicationContext as MekaApplication).captures
    val work by core.workMode.collectAsState()
    val lists by store.lists.collectAsState()
    val watch by store.watch.collectAsState()
    val notify by core.notificationSettings.collectAsState()
    val about by core.aboutYouView.collectAsState()
    val leaving by core.leavingView.collectAsState()
    val scope = rememberCoroutineScope()
    val haptics = rememberMekaHaptics()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var listening by remember { mutableStateOf(hasNotificationAccess(context)) }
    var alertsOk by remember { mutableStateOf(WorkAlerts.canPost(context)) }
    var screening by remember { mutableStateOf(MekaCallScreeningService.roleHeld(context)) }
    // Leaving now, "When I leave work": what this phone allows and whether the work spot is saved (kept on the phone).
    var precise by remember { mutableStateOf(os.meka.android.ask.ErrandProximity.precise(context)) }
    var always by remember { mutableStateOf(os.meka.android.ask.ErrandProximity.always(context)) }
    var spotSaved by remember { mutableStateOf(WorkArea.spotSaved(context)) }
    var areaSaid by remember { mutableStateOf<String?>(null) }
    fun rearmArea() {
        precise = os.meka.android.ask.ErrandProximity.precise(context)
        always = os.meka.android.ask.ErrandProximity.always(context)
        spotSaved = WorkArea.spotSaved(context)
        scope.launch { runCatching { WorkArea.arm(context, core) } }
    }
    LaunchedEffect(Unit) {
        // Re-check when Meka comes back from the system settings screen.
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            listening = hasNotificationAccess(context)
            alertsOk = WorkAlerts.canPost(context)
            screening = MekaCallScreeningService.roleHeld(context)
            rearmArea()
        }
    }
    val askAlways = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { rearmArea() }
    val askPrecise = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        rearmArea()
        if (precise && !always) askAlways.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
    }
    val askScreening = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        screening = MekaCallScreeningService.roleHeld(context)
    }
    val askAlerts = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        alertsOk = WorkAlerts.canPost(context)
        if (alertsOk) WorkAlerts.ensureChannel(context)
    }
    var adding by remember { mutableStateOf<ListKind?>(null) }
    // Picks a contact's phone number (no contacts permission: the picker grants this one entry), so the call
    // assistant can recognise their calls; messages are still matched by the name.
    val pickContact = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val kind = adding
        adding = null
        val picked = result.data?.data?.let { u -> PickedContact.read(context, u) }
        val name = picked?.name
        if (kind != null && picked != null && !name.isNullOrEmpty()) store.setLists(kind.add(lists, name).withNumbers(name, picked.numbers))
    }
    fun pick(kind: ListKind) {
        adding = kind
        runCatching { pickContact.launch(Intent(Intent.ACTION_PICK, Phone.CONTENT_URI)) }
    }
    var callsOpen by rememberSaveable { mutableStateOf(false) }
    var callSheet by remember { mutableStateOf<CallSheet?>(null) }
    val schedule = work.schedule
    fun save(s: WorkSchedule) = scope.launch { core.setWorkSchedule(s.days.sorted(), s.startMinute, s.endMinute, s.enabled) }

    // Unfolded, Work mode keeps a phone-like column centred on the page (like Fasting), so the pills and the time
    // steppers don't sit at the far edge of the 829 dp inner screen (quality gate slice 37's finding).
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    Column(
        Modifier.widthIn(max = WORK_COLUMN_MAX).fillMaxHeight().verticalScroll(rememberScrollState())
            .padding(MekaSpace.gutter).testTag("work-pane"),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        // Walk-through 2026-12-06 A15: Close in the page's ink; the switch is the one gold (WorkPageGold.CLOSE_IS_GOLD).
        Text("Close", style = MekaType.itemMeta,
            color = if (os.meka.core.domain.WorkPageGold.CLOSE_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary,
            modifier = Modifier.clickable(role = Role.Button) { onClose() }
                .semantics { litGold = os.meka.core.domain.WorkPageGold.CLOSE_IS_GOLD }.minTouch())
        Text("Work mode", style = MekaType.pageTitle, color = Meka.colors.textPrimary,
            modifier = Modifier.sharedTitleInPane(SharedMotion.paneKey(MoreItem.WORK)).appear(rememberAppearance(0)))
        Text(LoneWordGlue.kept(work.line), style = MekaType.itemMeta, color = Meka.colors.textSecondary, modifier = Modifier.appear(rememberAppearance(0)))

        Column(Modifier.appear(rememberAppearance(1)), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            // Walk-through 2026-12-01 A16: the switch is the page's one gold button (WorkPageGold).
            val switchLabel = os.meka.core.domain.WorkPageGold.switchLabel(work.atWork)
            PillButton(switchLabel, filled = os.meka.core.domain.WorkPageGold.gold(switchLabel)) {
                haptics.tick(); scope.launch { core.setWorkSwitch(!work.atWork) }
            }
            if (work.switchedManually) {
                Text(os.meka.core.domain.WorkPageGold.BACK, style = MekaType.itemMeta, color = Meka.colors.textPrimary,
                    modifier = Modifier.clickable(role = Role.Button) { scope.launch { core.workBackToSchedule() } }
                        .semantics { goldAction = false }.minTouch())
            }
        }

        Spacer(Modifier.height(MekaSpace.m))
        Label("Hours", 2)
        // Walk-through 2026-12-06 A15 (g8 4): the editor folds under one card row saying the hours; a tap opens it in
        // place (expand spring, reduced motion: a cross-fade) and a second tap folds it away.
        var hoursOpen by rememberSaveable { mutableStateOf(os.meka.core.domain.WorkPageGold.HOURS_EDITOR_STARTS_OPEN) }
        NotifyChoiceRowView(os.meka.core.domain.WorkPageGold.hoursRow(schedule, hoursOpen),
            Modifier.appear(rememberAppearance(2)).testTag(WORK_HOURS_ROW_TAG), stacked = true) {
            haptics.tick(); hoursOpen = !hoursOpen
        }
        val reducedHours = Meka.reducedMotion
        AnimatedVisibility(
            hoursOpen,
            enter = if (reducedHours) fadeIn(MekaMotion.appear(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false)),
            exit = if (reducedHours) fadeOut(MekaMotion.appear(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false)),
        ) {
        // Found and fixing week 9, A11 (g13 10): the opened editor is one card under the row (the page's 8 dp gap over
        // it), with the row's 16 dp side padding, so the day rows' › line up under the row's › (`WorkPageGold.HOURS_EDITOR_IN_CARD`).
        val hoursCard = RoundedCornerShape(MekaRadius.m)
        Column(
            Modifier.fillMaxWidth().clip(hoursCard).lightCardEdge(hoursCard).background(Meka.colors.surface)
                .testTag(WORK_HOURS_EDITOR_TAG)
                .padding(horizontal = os.meka.core.domain.WorkPageGold.HOURS_EDITOR_PAD_DP.dp, vertical = MekaSpace.xs),
            verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
        ) {
        // Found and fixing week 10, A2 (g15 1): inside the hours card the cover leaves 280 dp, so seven 44 dp chips cut
        // Sunday to a sliver. The week now shares the card's whole width: each chip takes a seventh (at most 44 dp) and
        // its circle is 4 dp narrower (at most 40), so all seven are whole on the cover and unchanged where there's room.
        BoxWithConstraints(Modifier.fillMaxWidth().testTag(WORK_DAY_CHIPS_TAG)) {
            val chip = minOf(DAY_CHIP_TARGET_WIDTH, maxWidth / 7)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                (1..7).forEach { d ->
                    DayChip(d, d in schedule.days, chip) {
                        val days = if (d in schedule.days) schedule.days - d else schedule.days + d
                        save(schedule.copy(days = days))
                    }
                }
            }
        }
        TimeStepper("Usual start", schedule.startMinute, Modifier, ink = true) { save(schedule.copy(startMinute = it)) }
        TimeStepper("Usual end", schedule.endMinute, Modifier, ink = true) { save(schedule.copy(endMinute = it)) }
        WorkDayHoursSection(schedule, Modifier,
            onSet = { d, a, b -> scope.launch { core.setWorkDayHours(d, a, b) } },
            onClear = { d -> scope.launch { core.clearWorkDayHours(d) } })
        Text(
            LoneWordGlue.kept(if (schedule.enabled) HOURS_ON_LINE else HOURS_OFF_LINE),
            style = MekaType.caption, color = Meka.colors.textPrimary,
            modifier = Modifier.clickable(role = Role.Button) { save(schedule.copy(enabled = !schedule.enabled)) }
                .semantics { goldAction = false }.minTouch(),
        )
        }
        }

        Spacer(Modifier.height(MekaSpace.m))
        // Found and fixing week 9, A12 (g13 8): the commute's paragraphs are behind its label's ⓘ, as Family's are.
        var commuteInfo by rememberSaveable { mutableStateOf(false) }
        if (commuteInfo) WorkInfoSheet(CommuteRules.TITLE, CommuteRules.infoLines()) { commuteInfo = false }
        WorkSectionHead(CommuteRules.TITLE.uppercase(), CommuteRules.INFO_SPOKEN, COMMUTE_INFO_TAG,
            Modifier.appear(rememberAppearance(3))) { commuteInfo = true }
        CommuteSection(
            work.commute, work.commuteDays, Modifier.appear(rememberAppearance(3)),
            onSetDay = { d, to, home -> scope.launch { core.setCommuteDay(d, to, home) } },
            onClearDay = { d -> scope.launch { core.clearCommuteDay(d) } },
        ) { to, home ->
            scope.launch { core.setCommute(to, home) }
        }

        Spacer(Modifier.height(MekaSpace.m))
        Label(LeavingRules.TITLE, 3)
        LeavingNowSection(
            leaving, lists, Modifier.appear(rememberAppearance(3)),
            area = LeavingRules.areaLine(leaving.byArea, precise, always, spotSaved).let { l -> areaSaid?.let { l.copy(line = it) } ?: l },
            onByArea = { on ->
                areaSaid = null
                scope.launch { core.setLeavingByArea(on) }
                if (on && !precise) askPrecise.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                else if (on && !always) askAlways.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            },
            onAreaAction = {
                when {
                    !precise -> askPrecise.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                    !always -> askAlways.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                    spotSaved -> scope.launch {
                        WorkArea.forget(context, core); spotSaved = false; areaSaid = null
                    }
                    else -> {
                        areaSaid = "Finding where you are…"
                        scope.launch {
                            val r = WorkArea.saveHere(context, core)
                            spotSaved = WorkArea.spotSaved(context)
                            areaSaid = r.second
                            if (r.first) haptics.light() else haptics.tick()
                        }
                    }
                }
            },
        ) { on, to, journey ->
            scope.launch { core.setLeavingNow(on, to, journey) }
        }

        Spacer(Modifier.height(MekaSpace.m))
        Label("While you're at work", 3)
        Text(
            LoneWordGlue.kept(
                if (listening) "Navilife is holding WhatsApp, texts and missed calls for after work."
                else "Give Navilife notification access so it can hold WhatsApp, texts and missed calls for after work.",
            ),
            style = MekaType.itemMeta, color = Meka.colors.textSecondary, modifier = Modifier.appear(rememberAppearance(3)),
        )
        if (!listening) {
            PillButton("Allow notification access", filled = false) { openListenerSettings(context) }
            Text(
                "If Android says the setting is restricted: App info → ⋮ → Allow restricted settings, then try again.",
                style = MekaType.caption, color = Meka.colors.textTertiary,
            )
        }
        if (!alertsOk) {
            PillButton("Allow urgent alerts", filled = false) {
                if (Build.VERSION.SDK_INT >= 33) askAlerts.launch(Manifest.permission.POST_NOTIFICATIONS) else openAppNotificationSettings(context)
            }
        }
        Text(
            LoneWordGlue.kept(AT_WORK_NOTE),
            style = MekaType.caption, color = Meka.colors.textTertiary,
        )

        Spacer(Modifier.height(MekaSpace.m))
        Label("Call assistant", 4)
        Crossfade(
            CallScreeningRules.statusLine(work.callAssistant, work.atWork, screening, work.callAssistantPaused, work.screenUnknownAlways),
            animationSpec = MekaMotion.appear(Meka.reducedMotion), label = "call-line",
        ) { line ->
            Text(LoneWordGlue.kept(line), style = MekaType.itemMeta, color = Meka.colors.textSecondary, modifier = Modifier.appear(rememberAppearance(4)))
        }
        // Walk-through week 5, A17: the On/Off pill is a card row ("Call assistant" · "On" ›) opening On · Off.
        NotifyChoiceRowView(CallChoiceRules.assistantRow(work.callAssistant), Modifier.testTag(CALL_ASSISTANT_TAG).appear(rememberAppearance(4))) {
            callSheet = CallSheet.ASSISTANT
        }
        AnimatedVisibility(
            work.callAssistant && !screening,
            enter = if (Meka.reducedMotion) fadeIn(MekaMotion.appear(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false)),
            exit = if (Meka.reducedMotion) fadeOut(MekaMotion.appear(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false)),
        ) {
            PillButton(os.meka.core.domain.WorkPageGold.SCREEN_CALLS, filled = false,
                outlined = os.meka.core.domain.WorkPageGold.outlined(os.meka.core.domain.WorkPageGold.SCREEN_CALLS)) {
                MekaCallScreeningService.roleRequest(context)?.let { runCatching { askScreening.launch(it) } }
            }
        }
        Text(
            LoneWordGlue.kept(callAssistantNote()),
            style = MekaType.caption, color = Meka.colors.textTertiary,
        )
        // The number is About you's (rule 13); without it the line says where to add it.
        Text(LoneWordGlue.kept(CallScreeningRules.testLine()), style = MekaType.caption, color = Meka.colors.textSecondary)
        ScreenUnknownRow(work.screenUnknownAlways, work.callAssistant, Modifier.appear(rememberAppearance(4))) {
            callSheet = CallSheet.UNKNOWN
        }
        when (callSheet) {
            CallSheet.ASSISTANT -> NotifyChoiceSheetView(CallChoiceRules.assistantSheet(work.callAssistant),
                onChoose = { name -> CallChoiceRules.named(work.callAssistant, name)?.let { on -> scope.launch { core.setCallAssistant(on) } } },
                onClose = { callSheet = null })
            CallSheet.UNKNOWN -> NotifyChoiceSheetView(CallChoiceRules.unknownSheet(work.screenUnknownAlways, work.callAssistant),
                onChoose = { name -> CallChoiceRules.named(work.screenUnknownAlways, name)?.let { on -> scope.launch { core.setScreenUnknownAlways(on) } } },
                onClose = { callSheet = null })
            null -> {}
        }
        // WhatsApp calls in Work mode (Meka approved 2026-11-11): decline them at work and send his one at-work message.
        WhatsAppCallsRow(work.callAssistant && !work.callAssistantPaused && screening, Modifier.appear(rememberAppearance(4)))
        // Obi on calls, slice 4: Live conversation, the cap, what callers may know, booking calls and recordings live on
        // their own page; the row says the month's spend.
        ObiCallsEntry(
            os.meka.core.domain.LiveCallRules.line(work.callLive, work.callAssistant, work.callLiveMeter, work.callLiveCapGbp),
            Modifier.padding(top = MekaSpace.xs).appear(rememberAppearance(4)),
        ) { callsOpen = true }
        Spacer(Modifier.height(MekaSpace.m))
        SpamProtectionSection(core, 4)

        Spacer(Modifier.height(MekaSpace.m))
        PeopleSection(ListKind.FAMILY, lists, store::setLists, 5) { pick(ListKind.FAMILY) }
        Spacer(Modifier.height(MekaSpace.m))
        PeopleSection(ListKind.ALWAYS, lists, store::setLists, 6) { pick(ListKind.ALWAYS) }
        Spacer(Modifier.height(MekaSpace.m))
        RequestWatchSection(
            lists, watch, listening, 7, store::setWatch,
            notifiesNow = { notify.notifiesNow(it) },
            setNotifyNow = { name, on -> scope.launch { core.setRequestNotifyNow(name, on) } },
            // Handle their requests for me: his partner's row is About you's switch, anyone else's off until he turns it on.
            handles = { name ->
                if (HandleForMeRules.isPartnerName(name, about.partnerName)) about.partnerWatch && about.partnerHandle
                else notify.handlesFor(name)
            },
            setHandle = { name, on -> scope.launch { core.setRequestHandle(name, on) } },
        )
        Spacer(Modifier.height(MekaSpace.m))
        MessagesSetupSection(core, store, listening, 8)
        Spacer(Modifier.height(MekaSpace.m))
        DiscordSetupSection(core, 9)
        Spacer(Modifier.height(MekaSpace.xl))
    }
    // The page slides in from the right over Work mode (reduced motion: a cross-fade); back or ‹ closes it.
    AnimatedVisibility(
        callsOpen,
        enter = if (Meka.reducedMotion) fadeIn(MekaMotion.appear(true)) else slideInHorizontally(MekaMotion.expand(false)) { it } + fadeIn(MekaMotion.appear(false)),
        exit = if (Meka.reducedMotion) fadeOut(MekaMotion.appear(true)) else slideOutHorizontally(MekaMotion.expand(false)) { it } + fadeOut(MekaMotion.appear(false)),
    ) {
        ObiCallsPane(core) { callsOpen = false }
    }
    }
}

/** Walk-through 2026-12-01 A16: an action drawn in the page's ink, beside Work mode's one gold switch (WorkPageGold). */
internal fun Modifier.inkAction(): Modifier = semantics { goldAction = false }

/** Work mode's widest column, unfolded (Fasting's cap): the rest of the inner screen stays background. */
internal val WORK_COLUMN_MAX = 600.dp

/**
 * "While you were at work": one screen, grouped by person, urgent first then family. Tapping a person opens
 * everything they sent. Done clears MEKA's copy only.
 */
@Composable
fun AfterWorkPane(
    summary: AfterWorkSummary,
    onDone: () -> Unit,
    onClose: () -> Unit,
    blocked: BlockedCallersView = BlockedCallersView.EMPTY,
    onBlock: (PersonSummary) -> Unit = {},
    onReport: (String) -> Unit = {},
    /** A kept voice message's recording (polish 8c), fetched from MEKA's server when Play is pressed. */
    audio: suspend (String) -> ByteArray? = { null },
    /** The "Keep callers' recordings" note ([VoiceRecordingRules.privacy] for the synced choice). */
    privacy: String = VoiceRecordingRules.PRIVACY,
    /** ▶ Play on an urgent alert: this message's caller opens unfolded and it starts playing ([onAutoPlayed] once). */
    autoPlay: String? = null,
    onAutoPlayed: () -> Unit = {},
    /** Done on one card (its pill or a swipe either way): clears only that card, with Undo ([AfterWorkDone]). */
    onDoneOne: (PersonSummary) -> Unit = {},
) {
    val haptics = rememberMekaHaptics()
    var open by rememberSaveable { mutableStateOf<String?>(CallAssistantRules.personWith(summary, autoPlay)?.cardKey) }
    LaunchedEffect(autoPlay) {
        CallAssistantRules.personWith(summary, autoPlay)?.let { open = it.cardKey }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(MekaSpace.gutter),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        PageClose(onClose)
        Text(summary.title, style = MekaType.pageTitle, color = Meka.colors.textPrimary, modifier = Modifier.appear(rememberAppearance(0)))
        // Clear all sits beside the headline (Meka, 2026-10-15 20:28), not at the foot of a long sheet.
        Row(Modifier.fillMaxWidth().appear(rememberAppearance(0)), verticalAlignment = Alignment.CenterVertically) {
            AnimatedContentText(summary.headline, Modifier.weight(1f))
            if (!summary.isEmpty) {
                Text(AfterWorkDone.CLEAR_ALL, style = MekaType.captionStrong, color = Meka.colors.accent,
                    modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill)).clickable(role = Role.Button) { haptics.light(); onDone() }
                        .minTouch().padding(horizontal = MekaSpace.xs))
            }
        }
        if (!summary.isEmpty) Text(AfterWorkDone.SWIPE_HINT, style = MekaType.caption, color = Meka.colors.textTertiary)
        Spacer(Modifier.height(MekaSpace.xs))
        // Email-triage style: people sort into place with a stagger; a card cleared folds away and the rest close up.
        summary.people.forEachIndexed { i, p ->
            // A group chat is one card (Meka, 2026-10-15 20:28), keyed apart from any one-to-one chat with a sender.
            val key = p.cardKey
            androidx.compose.runtime.key(key) {
                SwipeToDone(AfterWorkDone.doneLabel(p), onDone = { onDoneOne(p) }, modifier = Modifier.appear(rememberAppearance(i + 1))) {
                    PersonCard(p, expanded = open == key, Modifier, blocked.has(p.blockNumber), onBlock, onReport, audio, autoPlay, onAutoPlayed,
                        onDone = { haptics.light(); onDoneOne(p) }) {
                        open = if (open == key) null else key
                    }
                }
            }
        }
        Spacer(Modifier.height(MekaSpace.m))
        Text(AfterWorkDone.HINT, style = MekaType.caption, color = Meka.colors.textTertiary)
        if (summary.people.any { p -> p.items.any { it.hasAudio } }) {
            Text(privacy, style = MekaType.caption, color = Meka.colors.textTertiary)
        }
        Spacer(Modifier.height(MekaSpace.xl))
    }
}

/** A calm card for Needs you: what's waiting after work, or how much is being held during it. */
@Composable
fun AfterWorkCard(
    core: MekaCore,
    modifier: Modifier = Modifier,
    /** Clear all from the card itself (Meka, 2026-10-15 20:28), with Undo on Needs you's bar. */
    undoLine: (String, (suspend () -> Unit)?) -> Unit = { _, _ -> },
    onOpen: () -> Unit,
) {
    val context = LocalContext.current
    val store = (context.applicationContext as MekaApplication).captures
    val synced by core.afterWork.collectAsState()
    val lists by store.lists.collectAsState()
    val work by core.workMode.collectAsState()
    val cardHaptics = rememberMekaHaptics()
    if (synced.isEmpty) return
    val summary = remember(synced, lists) { synced.withLists(lists, CallerLookup.names(context)) }
    if (work.atWork) {
        val preview = remember(summary, work) { core.heldPreview(summary) }
        HeldPreviewLine(preview, modifier)
        return
    }
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised)
            .clickable(role = Role.Button) { onOpen() }.padding(MekaSpace.m),
    ) {
        // Title with an Open › affordance, then the first two names over the counts (Fold review 2026-10-12 17:56, item 3).
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(summary.title, style = MekaType.cardTitle, color = Meka.colors.textPrimary, modifier = Modifier.weight(1f))
            val app = context.applicationContext as MekaApplication
            Text(AfterWorkDone.CLEAR_ALL, style = MekaType.captionStrong, color = Meka.colors.accent,
                modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill))
                    .clickable(role = Role.Button) { cardHaptics.light(); clearAfterWorkCards(app, summary.people, AfterWorkDone.clearedAll(summary), undoLine) }
                    .minTouch().padding(horizontal = MekaSpace.xs))
            Text(AfterWorkSummary.OPEN_LABEL + " ›", style = MekaType.captionStrong, color = Meka.colors.accent)
        }
        summary.namesLine?.let { Text(it, style = MekaType.body, color = Meka.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        Text(summary.headline, style = MekaType.itemMeta, color = Meka.colors.textSecondary)
        if (summary.urgentPeople > 0) {
            Text("${summary.urgentPeople} urgent", style = MekaType.captionStrong, color = Meka.colors.critical)
        }
    }
}

/**
 * "At work · 3 held for later" (Fold review 2026-10-09, item 5): tapping it unfolds what's held in place — sender ·
 * first line · time, newest first, at most five — with the expand spring and a tick haptic; the chevron turns. A
 * preview only: nothing is marked read or cleared (the after-work summary and its Done are unchanged).
 */
@Composable
internal fun HeldPreviewLine(preview: HeldPreview, modifier: Modifier = Modifier) {
    val haptics = rememberMekaHaptics()
    val reduced = Meka.reducedMotion
    var open by rememberSaveable { mutableStateOf(false) }
    val turn by animateFloatAsState(if (open) 90f else 0f, if (reduced) MekaMotion.appear<Float>(true) else MekaMotion.expand<Float>(false), label = "held-chevron")
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.s))
                .clickable(role = Role.Button, enabled = !preview.isEmpty) { haptics.tick(); open = !open }
                .semantics { contentDescription = preview.label + ". " + if (open) HeldPreviewRules.HIDE_HINT else HeldPreviewRules.SHOW_HINT }
                .minTouch(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs),
        ) {
            Text(preview.label, style = MekaType.caption, color = Meka.colors.textTertiary, modifier = Modifier.weight(1f, fill = false))
            Text("›", style = MekaType.caption, color = Meka.colors.accent, modifier = Modifier.rotate(turn))
        }
        AnimatedVisibility(
            visible = open && !preview.isEmpty,
            enter = if (reduced) fadeIn(MekaMotion.appear(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false)),
            exit = if (reduced) fadeOut() else shrinkVertically(MekaMotion.expand(false)) + fadeOut(),
        ) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised).padding(MekaSpace.m),
                verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
            ) {
                preview.rows.forEachIndexed { i, r -> HeldPreviewRowView(r, Modifier.appear(rememberAppearance(i))) }
                preview.moreLine?.let {
                    Text(it, style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.appear(rememberAppearance(preview.rows.size)))
                }
                Text(preview.caption, style = MekaType.caption, color = Meka.colors.textTertiary)
            }
        }
    }
}

@Composable
private fun HeldPreviewRowView(r: HeldPreviewRow, modifier: Modifier) {
    Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            Text(r.who, style = MekaType.metaStrong, color = Meka.colors.textPrimary, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
            Text("${r.app.label} · ${r.time}", style = MekaType.caption, color = Meka.colors.textTertiary, maxLines = 1)
        }
        Text(r.line, style = MekaType.body, color = if (r.urgent) Meka.colors.critical else Meka.colors.textSecondary, maxLines = 2)
    }
}

/**
 * Hosts the after-work summary (synced, so the Mac shows the same one), so Needs you only passes visibility. Done
 * clears it on both devices and drops this phone's sealed copy.
 */
@Composable
fun AfterWorkHost(onClose: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as MekaApplication
    val store = app.captures
    val synced by app.core.afterWork.collectAsState()
    val lists by store.lists.collectAsState()
    val summary = remember(synced, lists) { synced.withLists(lists, CallerLookup.names(context)) }
    val scope = rememberCoroutineScope()
    val blocked by app.core.blockedCallers.collectAsState()
    val work by app.core.workMode.collectAsState()
    LaunchedEffect(Unit) { app.nudger.dismiss() } // he's reading it: the nudge has done its job
    val autoPlay by app.playVoiceMessage.collectAsState()
    DisposableEffect(Unit) { onDispose { app.playVoiceMessage.value = null } } // an ask for a message gone stays no longer
    val undo = os.meka.android.calendar.rememberEventUndo()
    // Done per card and Clear all (Meka, 2026-10-15 20:28): the cards leave at once, Undo for 5 s, then cleared on
    // both devices (the core waits out the Undo); this phone's sealed copy and a call's notification go with them.
    val clear: (List<PersonSummary>, String) -> Unit = { people, line -> clearAfterWorkCards(app, people, line, undo::show) }
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
    AfterWorkPane(summary, onDone = {
        clear(summary.people, AfterWorkDone.clearedAll(summary))
    }, onDoneOne = { p -> clear(listOf(p), AfterWorkDone.clearedOne(p)) }, onClose = onClose, blocked = blocked,
        onBlock = { p -> scope.launch { runCatching { app.core.blockHeldCaller(p) } } },
        onReport = { number -> reportScamCall(context, number) },
        audio = { id -> app.core.voiceMessageAudio(id) },
        privacy = VoiceRecordingRules.privacy(work.recordingDays),
        autoPlay = autoPlay, onAutoPlayed = { app.playVoiceMessage.value = null })
    os.meka.android.calendar.EventUndoBar(undo, Modifier.align(Alignment.BottomCenter))
    }
}

private val timeFmt = DateTimeFormatter.ofPattern("HH:mm")
private fun time(ms: Long) = timeFmt.format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

@Composable
internal fun PersonCard(
    p: PersonSummary,
    expanded: Boolean,
    modifier: Modifier,
    isBlocked: Boolean,
    onBlock: (PersonSummary) -> Unit,
    onReport: (String) -> Unit,
    audio: suspend (String) -> ByteArray?,
    autoPlay: String?,
    onAutoPlayed: () -> Unit,
    onDone: () -> Unit,
    onTap: () -> Unit,
) {
    val reduced = Meka.reducedMotion
    val haptics = rememberMekaHaptics()
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised)
            .clickable(role = Role.Button) { onTap() }.padding(MekaSpace.m),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
    ) {
        // Done at the far right edge, in the same place on every card (Meka, 2026-10-20 17:33): the name, its
        // labels and the time keep the rest of the row, so a long name never moves it.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                    Text(p.personName, style = MekaType.rowTitle, color = Meka.colors.textPrimary, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (p.urgent) Text("Urgent", style = MekaType.captionStrong, color = Meka.colors.critical)
                    if (p.isFamily) Text("Family", style = MekaType.caption, color = Meka.colors.accent)
                    if (p.mentioned) Text(GroupChatRules.MENTIONED, style = MekaType.captionStrong, color = Meka.colors.accent)
                    Text(time(p.latestAtMs), style = MekaType.caption, color = Meka.colors.textTertiary)
                }
                Text("${p.line} · ${p.apps.joinToString(", ") { it.label }}", style = MekaType.caption, color = Meka.colors.textSecondary)
                if (!expanded) p.latestText?.let { Text(it, style = MekaType.itemMeta, color = Meka.colors.textSecondary, maxLines = 2) }
            }
            // Its own Done (Meka, 2026-10-15 20:28): clears just this card, Undo on the bar.
            DonePill(AfterWorkDone.doneLabel(p), label = AfterWorkDone.DONE, tag = "after-work-done-${p.cardKey}", onDone = onDone)
        }
        AnimatedVisibility(
            expanded,
            enter = if (reduced) fadeIn(MekaMotion.appear(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false)),
            exit = if (reduced) fadeOut(MekaMotion.appear(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false)),
        ) {
            Column(Modifier.padding(top = MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                p.shownItems.forEach { item ->
                    Row(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                        Text(time(item.atMs), style = MekaType.caption, color = Meka.colors.textTertiary, modifier = Modifier.width(44.dp))
                        val body = item.displayLine
                        Column(Modifier.weight(1f)) {
                            // In a group's card each line names who wrote it.
                            p.itemLabel(item)?.let { Text(it, style = MekaType.captionStrong, color = Meka.colors.textSecondary) }
                            Text(body, style = MekaType.itemMeta, color = Meka.colors.textPrimary)
                            if (item.hasAudio) {
                                VoiceMessagePlayer(item.id, audio, autoStart = item.id == autoPlay, onAutoStarted = onAutoPlayed)
                            }
                            // Obi on calls: Remind me on a call back he agreed with a live caller.
                            CallbackRemindChip(item)
                            // WhatsApp calls in Work mode: Call back opens the caller's WhatsApp chat.
                            WhatsAppCallBackChip(item)
                        }
                    }
                }
                p.blockNumber?.let { number -> BlockAndReport(number, isBlocked, haptics, onBlock = { onBlock(p) }, onReport = { onReport(number) }) }
            }
        }
    }
}

/** The tags the screen tests find the Family and Always notify ⓘs by. */
const val FAMILY_INFO_TAG = "family-info"
const val ALWAYS_INFO_TAG = "always-info"

/** The tags (plus the person's name) the screen tests find a Family or Always notify row's name, Pick another and Remove by. */
const val PERSON_ROW_TAG = "work-person-row-"
const val PERSON_LINE_TAG = "work-person-line-"
const val PERSON_NAME_TAG = "work-person-"
const val PERSON_PICK_TAG = "work-person-pick-"
const val PERSON_REMOVE_TAG = "work-person-remove-"

private enum class ListKind(val title: String, val hint: String, val spoken: String, val infoTag: String) {
    FAMILY(WorkPeopleRules.FAMILY_TITLE, WorkPeopleRules.FAMILY_INFO, WorkPeopleRules.FAMILY_SPOKEN, FAMILY_INFO_TAG),
    ALWAYS(WorkPeopleRules.ALWAYS_TITLE, WorkPeopleRules.ALWAYS_INFO, WorkPeopleRules.ALWAYS_SPOKEN, ALWAYS_INFO_TAG);

    fun names(l: PeopleLists) = if (this == FAMILY) l.family else l.alwaysNotify
    fun add(l: PeopleLists, name: String) = if (this == FAMILY) l.copy(family = l.family + name) else l.copy(alwaysNotify = l.alwaysNotify + name)
    fun remove(l: PeopleLists, name: String) = if (this == FAMILY) l.copy(family = l.family - name) else l.copy(alwaysNotify = l.alwaysNotify - name)
}

@Composable
private fun PeopleSection(kind: ListKind, lists: PeopleLists, set: (PeopleLists) -> Unit, index: Int, onAdd: () -> Unit) {
    // Walk-through 2026-12-01 A18: what the list does is said behind the label's ⓘ, not in a sentence under it.
    var info by rememberSaveable { mutableStateOf(false) }
    if (info) WorkInfoSheet(kind.title, listOf(kind.hint)) { info = false }
    Column(Modifier.fillMaxWidth()) {
    WorkSectionHead(kind.title.uppercase(), kind.spoken, kind.infoTag, Modifier.appear(rememberAppearance(index))) { info = true }
    // Found and fixing week 9, A10 (g13 11): the rows were children of the page's column, so its 8 dp spacing stood
    // between every row as well as each 48 dp tap's own band, and a no-number row was ~85 dp with Remove floating
    // between its lines. Now the section is one column with no spacing of its own; every row is its name line (at
    // least 20 dp, Remove level with the name) and any no-number lines, with 14 dp over and under (a one-line row is
    // 48 dp), and Remove's and Pick another's 48 dp taps bleed into that padding (WorkPeopleRules.TAPS_BLEED).
    val pad = WorkPeopleRules.NAME_PAD_DP.dp
    kind.names(lists).sortedBy { it.lowercase() }.forEach { name ->
        val key = kind.name + "-" + name
        Column(Modifier.fillMaxWidth().testTag(PERSON_ROW_TAG + key).padding(vertical = pad).appear(rememberAppearance(index))) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = (WorkPeopleRules.ROW_DP - 2 * WorkPeopleRules.NAME_PAD_DP).dp).testTag(PERSON_LINE_TAG + key),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(name, style = MekaType.itemMeta, color = Meka.colors.textPrimary, modifier = Modifier.weight(1f).testTag(PERSON_NAME_TAG + key))
                Text(os.meka.core.domain.WorkPageGold.REMOVE, style = MekaType.caption, color = Meka.colors.textPrimary,
                    modifier = Modifier.minTouchInPlace().inkAction()
                        .clickable(role = Role.Button) { set(kind.remove(lists, name)) }
                        .wrapContentHeight().padding(horizontal = MekaSpace.xs).testTag(PERSON_REMOVE_TAG + key))
            }
            if (!lists.hasNumber(name)) {
                // Call assistant polish 7: a contact with no number can't be recognised when they call.
                Text(ContactNumbers.NO_NUMBER, style = MekaType.caption, color = Meka.colors.critical)
                Text(os.meka.core.domain.WorkPageGold.PICK_ANOTHER, style = MekaType.caption, color = Meka.colors.textPrimary,
                    modifier = Modifier.minTouchInPlace().inkAction().clickable(role = Role.Button) { onAdd() }
                        .wrapContentHeight().testTag(PERSON_PICK_TAG + key))
            }
        }
    }
    // Walk-through week 5, A17: a card row, not a bare link.
    GoalAddRowView(RequestWatchRules.addToListRow, Modifier.padding(top = MekaSpace.xs).appear(rememberAppearance(index)),
        gold = os.meka.core.domain.WorkPageGold.ADD_ROW_IS_GOLD) { onAdd() }
    }
}

@Composable
private fun Label(text: String, index: Int) {
    Text(text.uppercase(), style = MekaType.sectionLabel, color = Meka.colors.textTertiary, modifier = Modifier.appear(rememberAppearance(index)))
}

@Composable
private fun DayChip(isoDay: Int, on: Boolean, width: androidx.compose.ui.unit.Dp, onToggle: () -> Unit) {
    val reduced = Meka.reducedMotion
    // Walk-through 2026-12-01 A16: a work day is picked in ink (the text colour), not gold, so the switch stays the one gold.
    val bg by animateColorAsState(if (on) Meka.colors.textPrimary else Meka.colors.surfaceRaised, MekaMotion.appear(reduced), label = "day-bg")
    val fg by animateColorAsState(if (on) Meka.colors.background else Meka.colors.textSecondary, MekaMotion.appear(reduced), label = "day-fg")
    val name = LocalClock.DAY_SHORT[isoDay - 1]
    // A31: an off day is surfaceRaised on Light's page (1.1:1), so in Light it has a 1 dp edge in the track ink.
    val edge = if (on) null else LightInk.pillEdge(Meka.colors, Meka.theme.isDark)
    // Walk-through A32: the 40 dp circle is drawn inside a 44 × 48 dp target (the circle was the target); the row has
    // no gaps, so the circles keep their 4 dp apart and all seven fit the cover screen.
    Box(
        Modifier.size(width = width, height = MekaSpace.touch).clip(RoundedCornerShape(MekaRadius.pill))
            .clickable(role = Role.Checkbox) { onToggle() }
            .semantics { contentDescription = name; selected = on },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(minOf(40.dp, width - DAY_CHIP_GAP)).testTag("$WORK_DAY_CIRCLE_TAG-$isoDay").clip(RoundedCornerShape(MekaRadius.pill))
                .then(if (edge != null) Modifier.border(1.dp, edge, RoundedCornerShape(MekaRadius.pill)) else Modifier)
                .background(bg),
            contentAlignment = Alignment.Center,
        ) { Text(name.take(1), style = MekaType.captionStrong, color = fg) }
    }
}

/** A work day's circle is at most 40 dp; its target at most 44 dp wide (and 48 tall), a seventh of the row where narrower. */
internal val DAY_CHIP_TARGET_WIDTH = 44.dp

/** The space between two day circles: each circle is this much narrower than its target. */
internal val DAY_CHIP_GAP = 4.dp

/** The hours editor's row of seven day chips, and each day's circle (suffixed "-1" … "-7"). */
internal const val WORK_DAY_CHIPS_TAG = "work-day-chips"
internal const val WORK_DAY_CIRCLE_TAG = "work-day-circle"

@Composable
internal fun TimeStepper(label: String, minute: Int, modifier: Modifier, ink: Boolean = false, onChange: (Int) -> Unit) {
    val day = LocalClock.MINUTES_PER_DAY
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MekaType.itemMeta, color = Meka.colors.textSecondary, modifier = Modifier.weight(1f))
        os.meka.android.designsystem.StepGlyph(os.meka.android.designsystem.StepGlyphSpec.LESS, "$label 15 minutes earlier", atEnd = false,
            tag = "work-step-less-$label", ink = ink) { onChange((minute - STEP_MINUTES + day) % day) }
        Text(LocalClock.formatMinute(minute), style = MekaType.itemTitle, color = Meka.colors.textPrimary) // type: ok, a stepper's figure (slice 4)
        os.meka.android.designsystem.StepGlyph(os.meka.android.designsystem.StepGlyphSpec.MORE, "$label 15 minutes later", atEnd = true,
            tag = "work-step-more-$label", ink = ink) { onChange((minute + STEP_MINUTES) % day) }
    }
}

@Composable
private fun PillButton(label: String, filled: Boolean, outlined: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(MekaRadius.pill)
    // Walk-through 2026-12-06 A15: beside the one gold switch an unfilled pill's words are in the page's ink and its
    // outline is the hairline (WorkPageGold.OUTLINE_IS_GOLD).
    val inkGold = os.meka.core.domain.WorkPageGold.OUTLINE_IS_GOLD
    Text(
        label, style = MekaType.itemTitle, // type: ok, a filled button (slice 4)
        color = if (filled) Meka.colors.onAccent else if (inkGold) Meka.colors.accent else Meka.colors.textPrimary,
        modifier = Modifier.fillMaxWidth().clip(shape)
            .background(if (filled) Meka.colors.accent else if (outlined) Meka.colors.surface else Meka.colors.surfaceRaised)
            // Walk-through 2026-12-01 A16: an offer beside the one gold switch is outlined in gold, not a second fill.
            .then(if (outlined && !filled) Modifier.border(1.dp, if (inkGold) Meka.colors.accent else Meka.colors.hairline, shape) else Modifier)
            .clickable(role = Role.Button) { onClick() }
            .semantics { goldAction = filled }
            .padding(horizontal = MekaSpace.l, vertical = MekaSpace.m),
    )
}

private fun hasNotificationAccess(context: Context) =
    NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

internal fun openListenerSettings(context: Context) {
    val detail = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
        .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ComponentName(context, WorkCaptureService::class.java).flattenToString())
    runCatching { context.startActivity(detail) }
        .recoverCatching { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
}

private fun openAppNotificationSettings(context: Context) {
    runCatching {
        context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    }
}

/**
 * A contact picked from the phone's picker (call assistant polish 7): the entry's name and number, plus every other
 * number the contact has when Meka let MEKA read contacts (the picker alone grants only the one entry). Read on the
 * phone only.
 */
private class PickedContact(val name: String?, val numbers: List<String?>) {
    companion object {
        fun read(context: Context, uri: android.net.Uri): PickedContact? = runCatching {
            val first = context.contentResolver.query(
                uri, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER, Phone.NORMALIZED_NUMBER, Phone.CONTACT_ID), null, null, null,
            )?.use { c ->
                if (!c.moveToFirst()) null
                else Triple(c.getString(0)?.trim(), listOf(c.getString(2), c.getString(1)), c.getLong(3))
            } ?: return@runCatching null
            val (name, numbers, contactId) = first
            val all = if (context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                runCatching {
                    context.contentResolver.query(
                        Phone.CONTENT_URI, arrayOf(Phone.NORMALIZED_NUMBER, Phone.NUMBER), "${Phone.CONTACT_ID} = ?", arrayOf(contactId.toString()), null,
                    )?.use { c -> buildList { while (c.moveToNext()) add(c.getString(0) ?: c.getString(1)) } }
                }.getOrNull().orEmpty()
            } else emptyList()
            PickedContact(name, numbers + all)
        }.getOrNull()
    }
}

/**
 * Block · Report to 7726 under a held message from someone nobody knows (call assistant polish 8b b, e). Block presses
 * in with a light haptic and the row's line cross-fades to "Blocked · their calls won't ring"; Report gives a tick
 * haptic and hands over to Messages with the text to 7726 filled in (Meka sends it). Reduced motion: cross-fades.
 */
@Composable
private fun BlockAndReport(number: String, isBlocked: Boolean, haptics: MekaHaptics, onBlock: () -> Unit, onReport: () -> Unit) {
    Column(Modifier.padding(top = MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            Crossfade(isBlocked, animationSpec = MekaMotion.appear(Meka.reducedMotion), label = "held-block") { done ->
                if (done) Text(BlockedCallerRules.BLOCKED_LINE, style = MekaType.caption, color = Meka.colors.textSecondary,
                    modifier = Modifier.padding(vertical = MekaSpace.xs))
                else TouchPill(BlockedCallerRules.BLOCK_LABEL, Meka.colors.surface, Meka.colors.critical,
                    spoken = "Block ${BlockedCallerRules.display(number)}") { haptics.light(); onBlock() }
            }
            TouchPill(BlockedCallerRules.REPORT_LABEL, Meka.colors.surface, Meka.colors.accent) { haptics.tick(); onReport() }
        }
        Text(BlockedCallerRules.REPORT_HINT, style = MekaType.caption, color = Meka.colors.textTertiary)
    }
}

/** Opens Messages with "Call 01632960691" to 7726; Meka presses send. Nothing is sent by MEKA. */
internal fun reportScamCall(context: Context, number: String) {
    val text = BlockedCallerRules.reportText(number) ?: return
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + BlockedCallerRules.REPORT_TO))
        .putExtra("sms_body", text).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
}

/**
 * "Screen unknown callers all the time" (Meka 2026-10-22): a switch row under the call assistant; the On/Off pill
 * fills gold on the appear spring and the line under it cross-fades. Needs the call assistant on to do anything.
 */
@Composable
internal fun LiveCallRow(
    on: Boolean, assistantOn: Boolean, meter: os.meka.core.domain.LiveCallRules.Meter?, capGbp: Int,
    modifier: Modifier = Modifier, onToggle: () -> Unit,
) {
    // Obi on calls, slice 1 (Meka approved 2026-11-07): callers talk to Obi live; the line says the month's spend.
    val rules = os.meka.core.domain.LiveCallRules
    val reduced = Meka.reducedMotion
    val fill by animateColorAsState(if (on) Meka.colors.accent else Meka.colors.hairline, MekaMotion.appear(reduced), label = "call-live")
    Column(modifier.fillMaxWidth().padding(top = MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Switch) { onToggle() }
                .semantics { contentDescription = rules.TITLE; selected = on }
                .minTouch().padding(vertical = MekaSpace.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(rules.TITLE, style = MekaType.itemMeta, color = Meka.colors.textPrimary, modifier = Modifier.weight(1f))
            os.meka.android.designsystem.SwitchPill(on, fill)
        }
        Crossfade(rules.line(on, assistantOn, meter, capGbp), animationSpec = MekaMotion.appear(reduced), label = "call-live-line") { line ->
            Text(LoneWordGlue.kept(line), style = MekaType.caption, color = Meka.colors.textSecondary)
        }
        Text(LoneWordGlue.kept(rules.NOTE), style = MekaType.caption, color = Meka.colors.textTertiary)
    }
}

/**
 * "Screen unknown callers all the time" (Meka 2026-10-22) under the call assistant: its row opens On · Off, the line under
 * it cross-fades and the trade-off is said once. Needs the call assistant on to do anything.
 */
@Composable
internal fun ScreenUnknownRow(on: Boolean, assistantOn: Boolean, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    val reduced = Meka.reducedMotion
    Column(modifier.fillMaxWidth().padding(top = MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
        // Walk-through week 5, A17: the switch is a card row ("Screen unknown callers" · "Off" ›) opening On · Off.
        NotifyChoiceRowView(CallChoiceRules.unknownRow(on), Modifier.testTag(SCREEN_UNKNOWN_TAG), onOpen = onOpen)
        Crossfade(ScreenUnknownRules.line(on, assistantOn), animationSpec = MekaMotion.appear(reduced), label = "screen-unknown-line") { line ->
            Text(LoneWordGlue.kept(line), style = MekaType.caption, color = Meka.colors.textSecondary)
        }
        Text(LoneWordGlue.kept(ScreenUnknownRules.TRADE_OFF), style = MekaType.caption, color = Meka.colors.textTertiary)
    }
}

/**
 * Obi on calls: **Remind me** under a call assistant message with a call back agreed: one task "Call back <who>" at that
 * time with a reminder 10 minutes before (synced, one per message); then "Reminder set · …", no longer tappable.
 */
@Composable
internal fun CallbackRemindChip(item: os.meka.core.domain.CapturedItem) {
    val core = (LocalContext.current.applicationContext as MekaApplication).core
    val scope = rememberCoroutineScope()
    val haptics = rememberMekaHaptics()
    var chip by remember(item.id, item.callbackAtMs) { mutableStateOf<os.meka.core.domain.CallbackChip?>(null) }
    LaunchedEffect(item.id, item.callbackAtMs) { chip = runCatching { core.callbackChip(item) }.getOrNull() }
    val c = chip ?: return
    Text(
        c.label, style = MekaType.captionStrong, color = if (c.done) Meka.colors.textSecondary else Meka.colors.accent,
        modifier = Modifier.testTag("callback-remind-${item.id}").clip(RoundedCornerShape(MekaRadius.pill))
            .then(if (c.done) Modifier else Modifier.clickable(role = Role.Button) {
                haptics.light()
                // Instant taps: the chip says it's set at once; the core's line replaces it.
                chip = os.meka.core.domain.CallbackChip(os.meka.core.domain.CallbackReminderRules.SET_PREFIX, done = true)
                scope.launch { chip = os.meka.core.domain.CallbackChip(runCatching { core.remindCallback(item) }.getOrDefault(os.meka.core.domain.CallbackReminderRules.GONE), done = true) }
            })
            .minTouch().padding(vertical = MekaSpace.xxs),
    )
}
