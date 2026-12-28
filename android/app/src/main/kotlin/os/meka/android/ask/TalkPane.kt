package os.meka.android.ask

import android.Manifest
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import os.meka.android.designsystem.UndoPill
import os.meka.android.designsystem.lightCardEdge
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.TouchPill
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.designsystem.sharedTitleInPane
import os.meka.android.shell.MoreItem
import os.meka.android.shell.SharedMotion
import os.meka.core.domain.BargeInRules
import os.meka.core.domain.HelloWakeRules
import os.meka.android.designsystem.FilledText
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.TalkCard
import os.meka.core.domain.TalkOnOpenRules
import os.meka.core.domain.TalkPageRules
import os.meka.core.domain.TalkSetupSection
import os.meka.core.domain.TalkStartRules
import os.meka.core.domain.TalkChoiceRules

/**
 * Ask → More → Talk (Talk without tapping the mic, slice 1): how to start talking to MEKA without the mic. The side
 * button: whether MEKA is the phone's digital assistant app (Android's role manager, re-read each time MEKA comes back
 * to the front, so returning from Settings updates it) and the steps to make it so, with "Open default apps"; the
 * headphones and the car (slice 2: opening MEKA with Bluetooth audio or in car mode listens); the Talk widget (slice 2);
 * and the safety line. The words are the core's [TalkStartRules]. Slice 4: "When I open MEKA" ([TalkOnOpenRules.section],
 * kept on this phone, off by default) with Turn on / Turn off; turning it on asks for the microphone if needed. "Talk
 * over MEKA" ([BargeInRules.section], kept on this phone, on by default) after it, with Turn on / Turn off.
 * "Hello, Navilife" slice 3: Say “Hello Navilife” ([HelloWakeRules.section], kept on this phone, off by default) after
 * When I open Navilife; turning it on asks for the microphone if needed; without on-device speech it says so, no switch.
 *
 * Walk-through week 5, A17: each switch (When I open, Say “Hey Obi”, Talk over) is a card row under its label saying
 * what's chosen ("Talk over Navilife" · "On" ›) opening an On · Off sheet ([TalkChoiceRules]), not an open Turn on /
 * Turn off pill; the side button's Open default apps stays a button (an action, not a choice).
 *
 * Found and fixing, week 8, A15: a card per thing he can set ([TalkPageRules.cards]); the other ways to start and the
 * safety line are behind the title's ⓘ, how a switch works is in its own sheet, and Open default apps is the page's one
 * gold thing until the side button is set up.
 *
 * Motion: the pane springs up (MekaPane) with the row's title travelling in; cards stagger in 40 ms apart; the ⓘ's words
 * unfold on the expand spring; Open default apps gives a tick haptic.
 * Reduced motion: cross-fades.
 */
@Composable
fun TalkPane(onClose: () -> Unit) {
    val context = LocalContext.current
    val haptics = rememberMekaHaptics()
    var held by remember { mutableStateOf(isAssistant(context)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) held = isAssistant(context) }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    val samsung = Build.MANUFACTURER.equals("samsung", ignoreCase = true)
    val view = TalkStartRules.setup(mac = false, assistantHeld = held, samsung = samsung)
    var infoOpen by rememberSaveable { mutableStateOf(false) }
    var listenOnOpen by remember { mutableStateOf(TalkAutoListen.listenOnOpen(context)) }
    fun setListen(on: Boolean) {
        TalkAutoListen.setListenOnOpen(context, on)
        listenOnOpen = on
    }
    var talkOver by remember { mutableStateOf(TalkAutoListen.talkOver(context)) }
    var wake by remember { mutableStateOf(TalkAutoListen.helloWake(context)) }
    fun setWake(on: Boolean) {
        TalkAutoListen.setHelloWake(context, on)
        wake = on
    }
    val wakeAvailable = remember { HelloWake.available(context) }
    // Which switch asked for the microphone, so the answer turns on the right one.
    var micFor by remember { mutableStateOf("") }
    // Walk-through week 8, A8 (g9b 3): the switch just changed from its sheet and what it was set to, shown under its
    // row ("Turned off just now" · Undo) until the page closes.
    var changed by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) {
            if (micFor == HelloWakeRules.LABEL) setWake(true) else setListen(true)
            changed = micFor to true
        }
    }
    // "When I open MEKA" sits after the side button (the other way to start without the mic).
    // "Talk over MEKA" follows it (what happens once MEKA is talking).
    val sections = view.sections.toMutableList().apply {
        add(minOf(1, size), TalkOnOpenRules.section(listenOnOpen))
        add(minOf(2, size), HelloWakeRules.section(wake, mac = false, available = wakeAvailable))
        add(minOf(3, size), BargeInRules.section(talkOver))
    }

    // The switch a row opened, by its section's label (walk-through week 5, A17).
    var sheet by remember { mutableStateOf<String?>(null) }
    fun turn(label: String, on: Boolean) {
        when (label) {
            BargeInRules.LABEL -> {
                talkOver = on
                TalkAutoListen.setTalkOver(context, on)
                changed = label to on
            }
            HelloWakeRules.LABEL -> when {
                !on -> { setWake(false); changed = label to false }
                TalkAutoListen.micAllowed(context) -> { setWake(true); changed = label to true }
                else -> { micFor = HelloWakeRules.LABEL; askMic.launch(Manifest.permission.RECORD_AUDIO) }
            }
            TalkOnOpenRules.LABEL -> when {
                !on -> { setListen(false); changed = label to false }
                TalkAutoListen.micAllowed(context) -> { setListen(true); changed = label to true }
                else -> { micFor = TalkOnOpenRules.LABEL; askMic.launch(Manifest.permission.RECORD_AUDIO) }
            }
        }
    }
    sheet?.let { label ->
        val now = sections.firstOrNull { it.label == label }?.let(TalkChoiceRules::isOn) ?: false
        TalkChoiceRules.sheet(label, now, mac = false)?.let { sh ->
            os.meka.android.notify.NotifyChoiceSheetView(sh,
                onChoose = { name -> TalkChoiceRules.named(now, name)?.let { turn(label, it) } }, onClose = { sheet = null })
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(MekaSpace.gutter).testTag("talk-pane"),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        Text("Close", style = MekaType.itemMeta, color = talkInk(TalkPageRules.CLOSE_IS_GOLD),
            modifier = Modifier.clickable(role = Role.Button) { onClose() }.minTouch().semantics { litGold = TalkPageRules.CLOSE_IS_GOLD })
        LifePageHeader(
            view.title, TalkPageRules.info(mac = false, samsungAssistant = held && samsung), infoOpen,
            titleModifier = Modifier.sharedTitleInPane(SharedMotion.paneKey(MoreItem.TALK)).appear(rememberAppearance(0)),
            onInfo = { haptics.tick(); infoOpen = !infoOpen }, onAdd = null,
        )
        TalkPageRules.shown(sections).forEachIndexed { i, s ->
            val justChanged = changed?.takeIf { it.first == s.label }?.second
            TalkSection(s, Modifier.appear(rememberAppearance(i + 1)), onOpen = { haptics.tick(); sheet = s.label },
                changed = justChanged, onUndo = { justChanged?.let { haptics.tick(); turn(s.label, !it); changed = null } }) {
                haptics.tick()
                openDefaultApps(context)
            }
        }
    }
}

/** The "Turned off just now" · Undo line under a switch just changed (walk-through week 8, A8), for the screen tests. */
const val TALK_CHANGED_TAG = "talk-changed"

/** Settings → Talk's cards without a switch (the side button; Hey Obi where it can't listen), for the screen tests. */
const val TALK_CARD_TAG = "talk-card"

/** Settings → Talk's switch rows (walk-through week 5, A17), by section label, for the screen tests. */
fun talkRowTag(label: String): String = "talk-row-" + label.filter { it.isLetter() }.lowercase()

@Composable
internal fun TalkSection(s: TalkSetupSection, modifier: Modifier, onOpen: () -> Unit = {}, changed: Boolean? = null,
                         onUndo: () -> Unit = {}, onAction: () -> Unit) {
    val card = TalkPageRules.card(s)
    val row = card.row
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
        if (row != null) {
            // A switch is one card: its name and On / Off, and under them the one line saying what that means now.
            os.meka.android.notify.NotifyChoiceRowView(row, Modifier.testTag(talkRowTag(s.label)).lightCardEdge(RoundedCornerShape(MekaRadius.m)), raised = true,
                under = { TalkCardLines(card) }, onOpen = onOpen)
            // Walk-through week 8, A8 (g9b 3): a switch just changed says so, with Undo (fades in; a cross-fade under
            // reduced motion, as every appear).
            if (changed != null) {
                Row(Modifier.fillMaxWidth().testTag(TALK_CHANGED_TAG).appear(rememberAppearance(0)),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(TalkChoiceRules.changedLine(changed), style = MekaType.caption, color = Meka.colors.textSecondary,
                        modifier = Modifier.weight(1f))
                    UndoPill(Modifier.semantics { litGold = TalkPageRules.UNDO_IS_GOLD }, ink = talkInk(TalkPageRules.UNDO_IS_GOLD), onClick = onUndo)
                }
            }
        } else {
            val shape = RoundedCornerShape(MekaRadius.m)
            Column(
                Modifier.fillMaxWidth().clip(shape).lightCardEdge(shape).background(Meka.colors.surfaceRaised).testTag(TALK_CARD_TAG)
                    .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
                verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
            ) {
                Text(LoneWordGlue.kept(card.title), style = MekaType.body, color = Meka.colors.textPrimary, modifier = Modifier.semantics { heading() })
                TalkCardLines(card)
                card.action?.let { label ->
                    TouchPill(
                        label, if (TalkPageRules.SET_UP_IS_GOLD) Meka.colors.accent else Meka.colors.surface,
                        if (TalkPageRules.SET_UP_IS_GOLD) Meka.colors.onAccent else Meka.colors.textPrimary,
                        Modifier.testTag("talk-action").semantics { litGold = TalkPageRules.SET_UP_IS_GOLD }, onClick = onAction,
                    )
                }
            }
        }
    }
}

/** A card's words: how it stands, then what's left to do (walk-through week 5, A22: plain words, never link gold). */
@Composable
private fun TalkCardLines(card: TalkCard) {
    // Found and fixing week 10, A7 (g19 9): laid for the card's width, so Off's line no longer breaks at about 60% of
    // it ("…shows Today / and waits for you." held "and" to the words after it); it wraps where plain words would.
    (listOf(card.line) + card.steps).forEach { line ->
        FilledText(line, style = MekaType.caption, color = Meka.colors.textSecondary)
    }
}

/** The accent where [TalkPageRules] says gold, else the page's strong ink. */
@Composable
private fun talkInk(gold: Boolean): Color = if (gold) Meka.colors.accent else Meka.colors.textPrimary

/** MEKA holds Android's assistant role (chosen as the digital assistant app), so the side key's hold reaches it. */
private fun isAssistant(context: Context): Boolean =
    runCatching { context.getSystemService(RoleManager::class.java)?.isRoleHeld(RoleManager.ROLE_ASSISTANT) == true }.getOrDefault(false)

/** Android's default apps screen (the assistant role can't be asked for from an app); else Settings itself. */
private fun openDefaultApps(context: Context) {
    val intent = Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { context.startActivity(intent) }
        .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
}
