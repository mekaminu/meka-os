package os.meka.android.work

import os.meka.android.designsystem.lightCardEdge
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import os.meka.android.ask.LifePageHeader
import os.meka.android.ask.litGold
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.SlideSwitch
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.notify.NotifyChoiceRowView
import os.meka.android.notify.NotifyChoiceSheetView
import os.meka.core.domain.CallsChip
import os.meka.core.domain.CallsChoiceRules
import os.meka.core.domain.CallsSettingsRules
import os.meka.core.domain.CallsSettingsView
import os.meka.core.domain.CallsSwitch
import os.meka.core.domain.CallsToggle
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.ObiCallsGold
import os.meka.core.facade.MekaCore

const val OBI_CALLS_TAG = "obi-calls"

/** The AI promise, What callers may know's card's last line (week 9, A11), for the screen tests. */
const val OBI_CALLS_FOOT_TAG = "obi-calls-foot"
const val OBI_CALLS_ENTRY_TAG = "obi-calls-entry"

/**
 * Work mode → Call assistant's "Obi on calls ›" row: the page's name and the live line under it (spend against the
 * cap), cross-fading as it changes. A tap opens [ObiCallsPane].
 */
@Composable
internal fun ObiCallsEntry(line: String, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    val haptics = rememberMekaHaptics()
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).lightCardEdge(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surface)
            .clickable(role = Role.Button) { haptics.tick(); onOpen() }
            .semantics { contentDescription = CallsSettingsRules.ENTRY }
            .testTag(OBI_CALLS_ENTRY_TAG).minTouch().padding(MekaSpace.m),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MekaSpace.m),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
            Text(CallsSettingsRules.ENTRY, style = MekaType.rowTitle, color = Meka.colors.textPrimary)
            Crossfade(line, animationSpec = MekaMotion.appear(Meka.reducedMotion), label = "obi-calls-entry-line") { l ->
                Text(LoneWordGlue.kept(l), style = MekaType.itemMeta, color = Meka.colors.textSecondary)
            }
        }
        Text("›", style = MekaType.body, color = Meka.colors.textTertiary)
    }
}

/**
 * Obi on calls, slice 4 (mockup `docs/design/calls/settings.dc.html`): THIS MONTH with spent, calls and booked against
 * the cap; WHEN SOMEONE CALLS YOU's three switches; WHAT CALLERS MAY KNOW; the fixed BOOKING CALLS limits; RECORDINGS;
 * "Obi always says he's an AI when asked". Everything is synced with the Mac. Walk-through week 5, A17 (no open
 * chip rows): the cap and the recordings are each one card row ("Monthly cap" · "£20") opening Notifications' choice
 * sheet; what callers may know is a switch row per thing ([CallsChoiceRules]). Found and fixing, week 10, A9: every
 * switch that's on is the strong ink, Live conversation's too, so nothing is gold ([ObiCallsGold]); the page's line and the recordings
 * note sit behind the title's ⓘ ([LifePageHeader]). Week 9, A11: the AI promise is What callers may know's card's last
 * line ([CallsSettingsRules.KNOWS_FOOT]), not a loose caption at the page's foot.
 * Motion: sections stagger in 40 ms apart; the spend bar grows from the left to its share; switches slide with a tick
 * haptic; the ⓘ's words unfold on the expand spring; a choice row's sheet rises over a fading scrim (a choice ticks, saves and closes it); lines cross-fade.
 * Reduced motion: cross-fades, the bar drawn at once.
 */
@Composable
fun ObiCallsPane(core: MekaCore, onClose: () -> Unit) {
    val work by core.workMode.collectAsState()
    var view by remember { mutableStateOf<CallsSettingsView?>(null) }
    LaunchedEffect(work) { view = core.callsSettings() }
    val scope = rememberCoroutineScope()
    val haptics = rememberMekaHaptics()
    var infoOpen by rememberSaveable { mutableStateOf(false) }
    BackHandler(onBack = onClose)
    val v = view
    Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag(OBI_CALLS_TAG), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = WORK_COLUMN_MAX).fillMaxHeight().verticalScroll(rememberScrollState()).padding(MekaSpace.gutter),
            verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
        ) {
            Text("‹ Work mode", style = MekaType.itemMeta, color = callsInk(ObiCallsGold.BACK_IS_GOLD),
                modifier = Modifier.clickable(role = Role.Button) { onClose() }.minTouch().semantics { litGold = ObiCallsGold.BACK_IS_GOLD })
            LifePageHeader(
                CallsSettingsRules.TITLE, CallsSettingsRules.HELP, infoOpen, titleModifier = Modifier.appear(rememberAppearance(0)),
                onInfo = { haptics.tick(); infoOpen = !infoOpen }, onAdd = null,
            )
            if (v != null) {
            MonthCard(v, Modifier.appear(rememberAppearance(1)))
            var capOpen by remember { mutableStateOf(false) }
            NotifyChoiceRowView(CallsChoiceRules.capRow(v), Modifier.lightCardEdge(RoundedCornerShape(MekaRadius.m)).appear(rememberAppearance(1))) { capOpen = true }
            if (capOpen) {
                NotifyChoiceSheetView(CallsChoiceRules.capSheet(v), onChoose = { name ->
                    // The sheet gives its own tick haptic on a choice.
                    CallsChoiceRules.capNamed(name)?.takeIf { it != v.capGbp }?.let { gbp -> scope.launch { core.setCallLiveCap(gbp) } }
                }, onClose = { capOpen = false })
            }

            Section(CallsSettingsRules.WHEN_CALLS, 2)
            Column(Modifier.appear(rememberAppearance(2)), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                v.toggles.forEach { t ->
                    ToggleRow(t) {
                        scope.launch {
                            when (t.kind) {
                                CallsSwitch.LIVE -> core.setCallLive(!t.on)
                                CallsSwitch.SLOTS -> core.setCallSlots(!t.on)
                                CallsSwitch.BOOKING -> core.setCallBooking(!t.on)
                            }
                        }
                    }
                }
            }

            Section(CallsSettingsRules.KNOWS_TITLE, 3)
            Card(Modifier.appear(rememberAppearance(3))) {
                v.knows.forEach { c -> KnowsRow(c) { scope.launch { core.toggleCallKnows(c.key) } } }
                // Week 9, A11 (g14 8): Never shared, then the AI promise, the card's own last lines (not a loose centred caption).
                CallsSettingsRules.KNOWS_FOOT.forEach { l ->
                    Text(LoneWordGlue.kept(l), style = MekaType.caption, color = Meka.colors.textTertiary,
                        modifier = if (l == CallsSettingsRules.FOOTER) Modifier.testTag(OBI_CALLS_FOOT_TAG) else Modifier)
                }
            }

            Section(CallsSettingsRules.LIMITS_TITLE, 4)
            Column(Modifier.appear(rememberAppearance(4)), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                v.limits.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                        pair.forEach { l -> LimitTile(l.label, l.value, Modifier.weight(1f)) }
                    }
                }
            }

            Section(CallsSettingsRules.RECORDINGS_TITLE, 5)
            var keepOpen by remember { mutableStateOf(false) }
            NotifyChoiceRowView(CallsChoiceRules.keepRow(v), Modifier.lightCardEdge(RoundedCornerShape(MekaRadius.m)).appear(rememberAppearance(5))) { keepOpen = true }
            if (keepOpen) {
                NotifyChoiceSheetView(CallsChoiceRules.keepSheet(v), onChoose = { name ->
                    val now = v.keeps.firstOrNull { it.on }?.key?.toIntOrNull()
                    CallsChoiceRules.keepNamed(name)?.takeIf { it != now }?.let { d -> scope.launch { core.setRecordingDays(d) } }
                }, onClose = { keepOpen = false })
            }

            Spacer(Modifier.height(MekaSpace.xl))
            }
        }
    }
}

/** The accent where [ObiCallsGold] says gold, else the page's strong ink. */
@Composable
private fun callsInk(gold: Boolean): Color = if (gold) Meka.colors.accent else Meka.colors.textPrimary

@Composable
private fun Section(text: String, index: Int) {
    Text(text.uppercase(), style = MekaType.sectionLabel, color = Meka.colors.textTertiary,
        modifier = Modifier.padding(top = MekaSpace.m).appear(rememberAppearance(index)))
}

@Composable
private fun MonthCard(v: CallsSettingsView, modifier: Modifier) {
    val reduced = Meka.reducedMotion
    var shown by remember { mutableStateOf(reduced) }
    LaunchedEffect(Unit) { shown = true }
    val share by animateFloatAsState(if (shown) v.fraction else 0f, MekaMotion.expand(reduced), label = "obi-calls-bar")
    Column(
        modifier.fillMaxWidth().padding(top = MekaSpace.xs).clip(RoundedCornerShape(MekaRadius.m)).lightCardEdge(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surface).padding(MekaSpace.m),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        // A17 (week 6): the header is the section name alone; the cap is said once, by the Monthly cap row below the card.
        Text(CallsSettingsRules.THIS_MONTH.uppercase(), style = MekaType.sectionLabel, color = Meka.colors.textTertiary)
        Row(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            v.tiles.forEach { t -> LimitTile(t.label, t.value, Modifier.weight(1f), raised = true) }
        }
        // Week 8 (g8a 10): the track is the hairline, so the bar still reads as one at £0.
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Meka.colors.hairline)
            .semantics { contentDescription = "${v.tiles.first().value} of £${v.capGbp}"; litGold = ObiCallsGold.BAR_IS_GOLD }) {
            Box(Modifier.fillMaxWidth(share).fillMaxHeight().clip(RoundedCornerShape(4.dp))
                .background(if (v.atCap) Meka.colors.critical else callsInk(ObiCallsGold.BAR_IS_GOLD)))
        }
        Text(LoneWordGlue.kept(CallsSettingsRules.CAP_NOTE), style = MekaType.caption, color = Meka.colors.textTertiary)
    }
}

@Composable
private fun LimitTile(label: String, value: String, modifier: Modifier, raised: Boolean = false) {
    // A limit's tile is a card of its own on the page, so it has the page's edge in Light (as every card).
    val edge = if (raised) Modifier else Modifier.lightCardEdge(RoundedCornerShape(MekaRadius.s))
    Column(
        modifier.clip(RoundedCornerShape(MekaRadius.s)).then(edge).background(if (raised) Meka.colors.surfaceRaised else Meka.colors.surface).padding(MekaSpace.xs),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
    ) {
        Text(label.uppercase(), style = MekaType.sectionLabel, color = Meka.colors.textTertiary, maxLines = 1)
        Crossfade(value, animationSpec = MekaMotion.appear(Meka.reducedMotion), label = "obi-calls-tile") { t ->
            Text(t, style = MekaType.upNextCardTitle, color = Meka.colors.textPrimary)
        }
    }
}

/** A section's card (the mockup's): the surface, rounded, 16 dp inside, its lines 8 dp apart. */
@Composable
private fun Card(modifier: Modifier, content: @Composable () -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).lightCardEdge(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surface).padding(MekaSpace.m),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) { content() }
}

/** One thing callers may know: its name and what Obi may say, with a switch; the whole row toggles it. */
@Composable
private fun KnowsRow(c: CallsChip, onToggle: () -> Unit) {
    val haptics = rememberMekaHaptics()
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.s))
            .clickable(role = Role.Switch) { haptics.tick(); onToggle() }
            .semantics { contentDescription = CallsChoiceRules.knowsSpoken(c); selected = c.on }
            .minTouch().padding(vertical = MekaSpace.xxs),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
    ) {
        SwitchHead(c.label) {
            SlideSwitch(c.on, Modifier.semantics { litGold = ObiCallsGold.KNOWS_IS_GOLD }, lit = callsInk(ObiCallsGold.KNOWS_IS_GOLD))
        }
        Text(LoneWordGlue.kept(CallsChoiceRules.knowsLine(c.key)), style = MekaType.caption, color = Meka.colors.textTertiary)
    }
}

/**
 * Found and fixing week 10, A7 (g15 6): a switch row's name with its switch at the right, on one line. The lines under
 * it take the row's whole width, so on the cover "Obi talks naturally instead of the script" is one line, not wrapped
 * early beside the switch ("Obi talks naturally instead / of the script").
 */
@Composable
private fun SwitchHead(title: String, switch: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.m)) {
        Text(title, style = MekaType.rowTitle, color = Meka.colors.textPrimary, modifier = Modifier.weight(1f))
        switch()
    }
}

@Composable
private fun ToggleRow(t: CallsToggle, onToggle: () -> Unit) {
    val reduced = Meka.reducedMotion
    val haptics = rememberMekaHaptics()
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).lightCardEdge(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surface)
            .clickable(role = Role.Switch) { haptics.tick(); onToggle() }
            .semantics { contentDescription = t.title; selected = t.on }
            .minTouch().padding(MekaSpace.m),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
    ) {
        SwitchHead(t.title) {
            // While it's off the switch is the hairline whatever its ink; the ink asked for is the one it has when on.
            SlideSwitch(
                t.on, Modifier.semantics { litGold = ObiCallsGold.switchIsGold(t.kind, t.on) },
                lit = callsInk(ObiCallsGold.switchIsGold(t.kind, true)),
            )
        }
        Text(LoneWordGlue.kept(t.sub), style = MekaType.caption, color = Meka.colors.textTertiary)
        Crossfade(t.line, animationSpec = MekaMotion.appear(reduced), label = "obi-calls-switch-line") { l ->
            if (l != null) Text(LoneWordGlue.kept(l), style = MekaType.caption, color = Meka.colors.textSecondary)
        }
    }
}
