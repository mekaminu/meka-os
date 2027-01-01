package os.meka.android.ask

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import os.meka.android.designsystem.DotListText
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.lightCardEdge
import androidx.compose.ui.platform.testTag
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.designsystem.sharedTitleInPane
import os.meka.android.shell.MoreItem
import os.meka.android.shell.SharedMotion
import os.meka.android.today.SectionLabel
import os.meka.android.notify.NotifyChoiceRowView
import os.meka.android.notify.NotifyChoiceSheetView
import os.meka.android.designsystem.TickRing
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.WeekAheadDay
import os.meka.core.domain.WeekAheadGold
import os.meka.core.domain.WeekAheadGoals
import os.meka.core.domain.WeekAheadKind
import os.meka.core.domain.WeekAheadLine
import os.meka.core.domain.WeekAheadChoiceRules
import os.meka.core.domain.WeekAheadSettingView
import os.meka.core.domain.WeekAheadRules
import os.meka.core.facade.MekaCore

/**
 * Ask → More → Week ahead (Sunday week ahead, slice 1), and the pane Sunday's 18:00 heads-up and Today's "Your week
 * ahead · …" line open: the coming week day by day — what kind of day (office or from home with the hours, annual
 * leave, a bank holiday), the weather while the forecast reaches it, then events, fixtures, school, date night,
 * appointments and renewals in time order — and FAMILY SYNC, the things that need both Meka and his partner.
 *
 * Slice 2: **▶ Listen** reads the week aloud in MEKA's voice ([MekaSpeaker], the phone's own if the voice can't be
 * reached); Listen on Sunday's heads-up opens the pane already reading ([listenNow]). **Sunday heads-up** at the end:
 * on or off and its time (16:00–20:00, default 18:00), synced with the Mac. Walk-through week 5, A17: one card row
 * ("Sunday heads-up" · "18:00") opening a sheet of Off and the times, not an On pill over a chip row.
 *
 * Goals, properly, item 6: **Goals for the week** — tap up to three of Meka's open goals to make them the week's goals
 * (Today's "This week: …" line and the watch face's goal ring); a fourth waits, dimmed, until one is unpicked. Nothing
 * else here changes anything.
 *
 * Type weight (Meka, 2026-10-06): everything here is context, so the `body` style; a day's label is a section label.
 *
 * Walk-through 2026-11-22, A17 (g3b 10): the status lines, every day, Family sync and Goals for the week are cards
 * ([WeekCard]), not bare text on the page; the heads-up was already a card row.
 *
 * Found and fixing, week 8, A15: "▶ Listen" is the page's one gold thing ([WeekAheadGold]). A line that needs a look says
 * why under it in the calendar's amber; Close, Family sync's dots and a picked goal's tick are in the page's ink.
 *
 * Motion: the pane springs up (MekaPane) with the More row's title travelling in; the summary cross-fades as it changes;
 * the days and the family sync stagger in 40 ms apart (the list's item motion as a day's lines change). Reduced motion:
 * cross-fades. Listen's label cross-fades to "■ Stop" while it reads (light haptic to start, tick to stop); the heads-up's
 * row opens its choice sheet (rises over a fading scrim; a choice ticks, saves and closes it). A goal's tick ring draws its check with a light haptic
 * as it's picked (unpicked: back to the outline with a tick); the line above cross-fades; the goals not picked dim when
 * three are (alpha cross-fade). Reduced motion: no draw, cross-fades.
 */
@Composable
fun WeekAheadPane(
    core: MekaCore, onClose: () -> Unit, closeLabel: String = "Close",
    listenNow: Boolean = false, onListened: () -> Unit = {},
) {
    val v by core.weekAheadView.collectAsState()
    val setting by core.weekAheadSettingView.collectAsState()
    val reduced = Meka.reducedMotion
    val scope = rememberCoroutineScope()
    val haptics = rememberMekaHaptics()
    val context = LocalContext.current
    val speaker = remember { MekaSpeaker(context, core, scope) }
    DisposableEffect(speaker) { onDispose { speaker.release() } }
    fun listen() = speaker.say(core.weekAheadView.value.spoken, reading = true)
    // Listen on the heads-up: read once the week is in.
    LaunchedEffect(listenNow, v.spoken) {
        if (listenNow && v.spoken.isNotEmpty()) {
            onListened()
            if (!speaker.speaking) listen()
        }
    }
    // Walk-through 2026-12-13 A12 (g5b 7): days in a row with nothing on are one card.
    val days = remember(v) { v.shownDays }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(MekaSpace.gutter),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        item(key = "close") {
            Text(closeLabel, style = MekaType.itemMeta, color = if (WeekAheadGold.CLOSE_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary,
                modifier = Modifier.clickable(role = Role.Button) { onClose() }.minTouch().semantics { litGold = WeekAheadGold.CLOSE_IS_GOLD })
        }
        item(key = "title") {
            Column(Modifier.appear(rememberAppearance(0))) {
                Text("Week ahead", style = MekaType.pageTitle, color = Meka.colors.textPrimary,
                    modifier = Modifier.sharedTitleInPane(SharedMotion.paneKey(MoreItem.WEEK_AHEAD)))
                Text("${v.title} · ${v.rangeLabel}", style = MekaType.caption, color = Meka.colors.textTertiary)
                if (v.spoken.isNotEmpty()) {
                    WeekListenPill(speaker.speaking, Modifier.padding(top = MekaSpace.m)) {
                        if (speaker.speaking) { haptics.tick(); speaker.stop() } else { haptics.light(); listen() }
                    }
                }
            }
        }
        item(key = "summary") {
            Crossfade(v.summary, animationSpec = MekaMotion.appear(reduced), label = "week-ahead-summary") { s ->
                // Walk-through 2026-11-22, A13: wraps only between its parts ("Alex and Sam off Fri" never splits before "Fri");
                // 2026-12-01, A20 (g3b 12): laid at its dots, so where it wraps the dot goes with the break, not at a line's end.
                DotListText(s, style = MekaType.body, color = Meka.colors.textSecondary, glue = LoneWordGlue::partHeld,
                    modifier = Modifier.appear(rememberAppearance(1)))
            }
        }
        // Walk-through 2026-11-22, A17 (g3b 10): the week's status lines (car, mail, calls, protected time, balance) sit in
        // one card under the summary, not as bare grey lines on the page. Each still cross-fades as it changes.
        val status = listOfNotNull(
            v.car?.let { StatusLine("car", LoneWordGlue.measured(it), critical = true) },
            v.mail?.let { StatusLine("mail", LoneWordGlue.measured(it)) },
            v.calls?.let { StatusLine("calls", LoneWordGlue.measured(it)) },
            v.protectedLine?.let { StatusLine("protected", LoneWordGlue.measured(it)) },
            // Found and fixing A10: "6 h of 8 h" kept whole; A13: "family 2 h 45 of 8 h" goes down whole with its label.
            v.balance?.let { StatusLine("balance", it, laid = true) },
        )
        if (status.isNotEmpty()) {
            item(key = "status") {
                WeekCard(Modifier.animateItem().appear(rememberAppearance(1))) {
                    status.forEach { line ->
                        key(line.key) {
                            Crossfade(line.text, animationSpec = MekaMotion.appear(reduced), label = "week-ahead-${line.key}") { t ->
                                val c = if (line.critical) Meka.colors.critical else Meka.colors.textSecondary
                                // A20 (g3b 12): the balance is laid at its dots, its shares whole, no line ending on "·".
                                if (line.laid) DotListText(t, style = MekaType.caption, color = c, glue = LoneWordGlue::partHeld)
                                else Text(t, style = MekaType.caption, color = c)
                            }
                        }
                    }
                }
            }
        }
        itemsIndexed(days, key = { _, d -> "day-${d.epochDay}" }) { i, d ->
            DayBlock(d, Modifier.animateItem().appear(rememberAppearance(2 + i)))
        }
        if (v.sync.isNotEmpty()) {
            item(key = "sync") {
                WeekCard(Modifier.animateItem().appear(rememberAppearance(2 + days.size))) {
                    SectionLabel("Family sync", Modifier.semantics { heading() })
                    Text(WeekAheadRules.syncTitle(), style = MekaType.caption, color = Meka.colors.textTertiary)
                    // A17 (g3b 10): the day and time over what it is, so a line inside the card never ends on its dot.
                    v.sync.forEach { line ->
                        val parts = WeekAheadRules.syncParts(line)
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = MekaSpace.xxs).semantics(mergeDescendants = true) { contentDescription = line },
                            verticalAlignment = Alignment.Top,
                        ) {
                            Box(Modifier.padding(top = MekaSpace.xs).size(6.dp)
                                .background(if (WeekAheadGold.SYNC_DOT_IS_GOLD) Meka.colors.accent else Meka.colors.textTertiary, CircleShape)
                                .semantics { litGold = WeekAheadGold.SYNC_DOT_IS_GOLD })
                            Column(Modifier.padding(start = MekaSpace.xs).weight(1f)) {
                                parts.day?.let { Text(LoneWordGlue.kept(it), style = MekaType.caption, color = Meka.colors.textSecondary) }
                                Text(LoneWordGlue.measured(parts.what), style = MekaType.body, color = Meka.colors.textPrimary)
                            }
                        }
                    }
                }
            }
        }
        if (v.goals.goals.isNotEmpty()) {
            item(key = "goals") {
                GoalsPick(v.goals, Modifier.animateItem().appear(rememberAppearance(3 + days.size))) { id, on ->
                    if (on) haptics.light() else haptics.tick()
                    scope.launch { runCatching { core.pickWeekGoal(id, on) } }
                }
            }
        }
        item(key = "heads-up") {
            HeadsUpSetting(setting, Modifier.animateItem().padding(top = MekaSpace.l).appear(rememberAppearance(4 + days.size))) { on, minute ->
                scope.launch { runCatching { core.setWeekAhead(on, minute) } }
            }
        }
    }
}

/** The tag on each of Week ahead's cards (the status card, every day, Family sync, Goals for the week), for the screen test. */
internal const val WEEK_AHEAD_CARD_TAG = "week-ahead-card"

/** A day's event line and its day line, each laid at its dot (walk-through 2026-11-22, A22). */
internal const val WEEK_AHEAD_LINE_TAG = "week-ahead-line"
internal const val WEEK_AHEAD_DAY_META_TAG = "week-ahead-day-meta"

/** Listen's words, the page's one gold thing, and the amber line under an event saying why it needs a look (week 8, A15). */
internal const val WEEK_AHEAD_LISTEN_TAG = "week-ahead-listen"
internal const val WEEK_AHEAD_MARK_TAG = "week-ahead-mark"

/** Words inside a Week ahead card start this far in from its edge, as Lists' row cards. */
internal val WEEK_CARD_INSET = MekaSpace.m

private data class StatusLine(val key: String, val text: String, val critical: Boolean = false, val laid: Boolean = false)

/**
 * Walk-through 2026-11-22, A17 (g3b 10): a Week ahead card, as Lists' rows are: the surface, the large radius, the
 * Light edge, the words [WEEK_CARD_INSET] in. Every day, the status lines, Family sync and the goals are one each, so
 * the page no longer reads as bare text floating on it.
 */
@Composable
private fun WeekCard(modifier: Modifier, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(MekaRadius.l)
    Column(
        modifier.fillMaxWidth().clip(shape).lightCardEdge(shape).background(Meka.colors.surface).testTag(WEEK_AHEAD_CARD_TAG)
            .padding(horizontal = WEEK_CARD_INSET, vertical = MekaSpace.m),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
    ) { content() }
}

/** Goals for the week: tap a goal to pick it (up to three); the rest dim once three are picked. */
@Composable
private fun GoalsPick(g: WeekAheadGoals, modifier: Modifier, onPick: (String, Boolean) -> Unit) {
    val reduced = Meka.reducedMotion
    WeekCard(modifier) {
        SectionLabel("Goals for the week", Modifier.semantics { heading() })
        Crossfade(g.line, animationSpec = MekaMotion.appear(reduced), label = "week-goals-line") { line ->
            Text(LoneWordGlue.measured(line), style = MekaType.caption, color = Meka.colors.textTertiary)
        }
        g.goals.forEach { goal ->
            val enabled = goal.picked || !g.full
            val dim by androidx.compose.animation.core.animateFloatAsState(
                if (enabled) 1f else 0.45f, MekaMotion.appear(reduced), label = "week-goal-dim",
            )
            Row(
                Modifier.fillMaxWidth()
                    .graphicsLayer { alpha = dim }
                    .clickable(enabled = enabled, role = Role.Checkbox, onClickLabel = if (goal.picked) "Unpick" else "Pick for the week") {
                        onPick(goal.goalId, !goal.picked)
                    }
                    .minTouch()
                    .semantics(mergeDescendants = true) {
                        contentDescription = goal.spoken
                        stateDescription = if (goal.picked) "Picked" else "Not picked"
                    }
                    .padding(vertical = MekaSpace.xxs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TickRing(goal.picked, Modifier.size(24.dp).clip(CircleShape).semantics { litGold = goal.picked && WeekAheadGold.PICK_IS_GOLD },
                    gold = WeekAheadGold.PICK_IS_GOLD)
                Column(Modifier.padding(start = MekaSpace.m).weight(1f)) {
                    Text(goal.title, style = MekaType.body, color = Meka.colors.textPrimary)
                    Text(LoneWordGlue.measured(goal.meta), style = MekaType.caption, color = Meka.colors.textTertiary)
                }
            }
        }
    }
}

/** "▶ Listen" / "■ Stop", the brief's pill: the label cross-fades as it changes. */
@Composable
private fun WeekListenPill(speaking: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.surfaceRaised)
            .semantics { stateDescription = if (speaking) "Reading the week aloud" else "" }
            .clickable(role = Role.Button, onClickLabel = if (speaking) "Stop reading" else "Read the week aloud") { onClick() }
            .minTouch()
            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
        contentAlignment = Alignment.Center,
    ) {
        Crossfade(targetState = speaking, animationSpec = MekaMotion.appear(Meka.reducedMotion), label = "week-listen") { on ->
            Text(if (on) "■  Stop" else "▶  Listen", style = MekaType.itemMeta,
                color = if (WeekAheadGold.LISTEN_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary,
                modifier = Modifier.testTag(WEEK_AHEAD_LISTEN_TAG).semantics { litGold = WeekAheadGold.LISTEN_IS_GOLD })
        }
    }
}

/**
 * Sunday heads-up (walk-through week 5, A17: no open chip rows): one card row saying what's chosen ("Sunday heads-up" ·
 * "18:00", or · "Off") that opens Notifications' choice sheet (Off, then the times, each with what it does, the one in
 * use lit; a choice saves and closes it). Synced; the Mac's sheet shows one menu.
 */
@Composable
private fun HeadsUpSetting(s: WeekAheadSettingView, modifier: Modifier, onSet: (Boolean, Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    NotifyChoiceRowView(WeekAheadChoiceRules.row(s), modifier) { open = true }
    if (open) {
        NotifyChoiceSheetView(WeekAheadChoiceRules.sheet(s), onChoose = { name ->
            // The sheet gives its own tick haptic on a choice.
            WeekAheadChoiceRules.named(name, s.minute)?.let { onSet(it.on, it.minute) }
        }, onClose = { open = false })
    }
}

@Composable
private fun DayBlock(d: WeekAheadDay, modifier: Modifier) {
    WeekCard(modifier) {
        SectionLabel(d.label, Modifier.semantics { heading() })
        // Protected time, slice 5: "Protected all day" / "Protected from 19:00" beside the day's hours.
        val meta = listOfNotNull(d.dayLine, d.weather, d.protectedLine).joinToString(" · ")
        // Walk-through 2026-11-22, A22 (g3b 12): the day's line and each event's break at a dot where they wrap.
        if (meta.isNotEmpty()) DotListText(meta, style = MekaType.caption, color = Meka.colors.textSecondary,
            modifier = Modifier.testTag(WEEK_AHEAD_DAY_META_TAG))
        if (WeekAheadRules.nothingOn(d)) {
            Text(WeekAheadRules.NOTHING_ON, style = MekaType.caption, color = Meka.colors.textTertiary)
        }
        d.lines.forEach { WeekLine(it) }
        if (d.more > 0) Text("and ${d.more} more", style = MekaType.caption, color = Meka.colors.textTertiary)
    }
}

@Composable
private fun WeekLine(l: WeekAheadLine) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = MekaSpace.xxs).semantics(mergeDescendants = true) { contentDescription = l.spoken },
        verticalAlignment = Alignment.Top,
    ) {
        Text(l.time ?: mark(l.kind), style = MekaType.caption, color = Meka.colors.textTertiary, modifier = Modifier.width(56.dp))
        // Walk-through 2026-11-22, A22 (g3b 12): "Quarterly planning with the design / and engineering / leads · Harbour
        // House" broke early with room left; laid at its dot it reads "… engineering leads / Harbour House". The row says
        // the whole line ([WeekAheadLine.spoken]), so the text adds nothing of its own for screen readers.
        // Week 8, A15: what needs a look is the calendar's amber, never gold; with a reason of its own only the reason is.
        val warning = if (WeekAheadGold.WARNING_IS_GOLD) Meka.colors.accent else Meka.colors.calendar3
        val mark = l.markLine
        Column(Modifier.weight(1f)) {
            DotListText(l.title, style = MekaType.body, color = if (l.lit && mark == null) warning else Meka.colors.textPrimary, spoken = false,
                modifier = Modifier.fillMaxWidth().testTag(WEEK_AHEAD_LINE_TAG).semantics { litGold = l.lit && mark == null && WeekAheadGold.WARNING_IS_GOLD })
            if (mark != null) DotListText(mark, style = MekaType.caption, color = warning, spoken = false,
                modifier = Modifier.fillMaxWidth().testTag(WEEK_AHEAD_MARK_TAG).semantics { litGold = WeekAheadGold.WARNING_IS_GOLD })
        }
    }
}

/** The lead mark for a line with no time: school, money due, bins, birthdays and gifts, trips, email, parcels, the rest a dot. */
private fun mark(kind: WeekAheadKind): String = when (kind) {
    WeekAheadKind.SCHOOL -> "School"
    WeekAheadKind.DUE -> "Due"
    WeekAheadKind.BINS -> "Bins"
    WeekAheadKind.OCCASION -> "Gift"
    WeekAheadKind.TRIP -> "Trip"
    WeekAheadKind.MAIL -> "Email"
    WeekAheadKind.PARCEL -> "Parcel"
    else -> "·"
}
