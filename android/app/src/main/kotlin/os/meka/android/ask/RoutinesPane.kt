package os.meka.android.ask

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlinx.coroutines.launch
import androidx.compose.foundation.border
import os.meka.android.designsystem.EasedText
import os.meka.android.designsystem.LightInk
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.SlideSwitch
import os.meka.core.domain.RoutinesGold
import os.meka.core.domain.RoutinesPageRules
import os.meka.android.designsystem.TouchPill
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.minTouchSquare
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.designsystem.sharedTitleInPane
import os.meka.android.shell.MoreItem
import os.meka.android.shell.SharedMotion
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.RoutineDetail
import os.meka.core.domain.RoutineIdea
import os.meka.core.domain.RoutineIdeas
import os.meka.core.domain.RoutineLogLine
import os.meka.core.domain.RoutineOutcome
import os.meka.core.domain.RoutineRow
import os.meka.core.domain.RoutineRunCard
import os.meka.core.domain.RoutineStepRow
import os.meka.core.domain.RoutineRules
import os.meka.core.domain.RoutineStarterRow
import os.meka.core.facade.MekaCore

/**
 * Ask → Daily → Routines (Routines, slice 1; the approved mockup `docs/design/routines/routines.dc.html`): the title with its ⓘ (the page's help, core
 * [RoutinesPageRules]) and + Add, how many are on, YOUR ROUTINES — each a row with its day tile ("SUN"
 * over "19:00"), its name, its line and a switch (synced) — START WITH ONE, and ideas; the
 * starters not added yet, each with Add. Slice 2: a tap on a routine opens its own page ([RoutinePage]: when it runs,
 * the NEXT · STEPS · LAST RUN tiles, its steps each with its label, which a tap moves on, LAST TIME, the switch and
 * Remove); ‹ Routines or Back returns. Slice 3: Run now on its page starts a run; the Running now card ([RunningCard],
 * on the list and the page) shows the step it's on, with Carry on · Skip this step · Stop, and LAST TIME lists what
 * each step came to. Slice 4: + Add beside the title opens [NewRoutinePage] (said or typed in one sentence, Save adds it
 * switched on and the list says when it first runs). The words are the core's [RoutineRules], the same as the Mac's sheet.
 *
 * Motion: the pane springs up (MekaPane) with the row's title travelling in; cards stagger in 40 ms apart; the list
 * and a routine's page cross-fade; a switch or a label blends to its new colour with a tick haptic, and the list
 * resizes on the expand spring as a card comes or goes (Add, Remove). The Running now card's bar grows on the expand
 * spring as steps go by, with a light haptic on each tap. Reduced motion: cross-fades, no resize spring, the bar jumps.
 */
@Composable
fun RoutinesPane(core: MekaCore, onClose: () -> Unit) {
    val haptics = rememberMekaHaptics()
    val scope = rememberCoroutineScope()
    val reduced = Meka.reducedMotion
    val v by core.routinesView.collectAsState()
    var said by remember { mutableStateOf<String?>(null) }
    // Slice 2: the routine whose page is open (null: the list).
    var open by remember { mutableStateOf<String?>(null) }
    val page = open?.let { v.detail(it) }
    // Slice 4: New routine is open (said or typed in one sentence).
    var making by remember { mutableStateOf(false) }
    var makeSaid by remember { mutableStateOf<String?>(null) }
    // Slice 5: the idea New routine was opened from (its sentence filled in), or null.
    var fromIdea by remember { mutableStateOf<RoutineIdea?>(null) }
    var infoOpen by remember { mutableStateOf(false) }
    // A routine's own page's ⓘ: closed again on the next routine opened.
    var pageInfoOpen by remember(open) { mutableStateOf(false) }
    BackHandler(enabled = page != null || making) { open = null; making = false }
    fun toggle(id: String, on: Boolean) {
        haptics.tick()
        scope.launch { runCatching { core.setRoutineOn(id, on) } }
    }
    fun remove(id: String, name: String) {
        haptics.tick()
        scope.launch {
            val gone = runCatching { core.removeRoutine(id) }.getOrDefault(false)
            said = if (gone) "Removed $name" else RoutineRules.GONE_LINE
            open = null
        }
    }
    // Slice 3: Run now and the Running now card's three taps.
    fun run(id: String, act: suspend MekaCore.(String) -> Boolean) {
        haptics.light()
        scope.launch { runCatching { core.act(id) } }
    }
    val runActions = RunActions(
        carryOn = { run(it) { i -> carryOnRoutine(i) } },
        skip = { run(it) { i -> skipRoutineStep(i) } },
        stop = { run(it) { i -> stopRoutineRun(i) } },
    )
    Crossfade(if (making) NEW_KEY else page?.id, animationSpec = MekaMotion.appear(reduced), label = "routines-page") { shown ->
        val d = shown?.takeIf { it != NEW_KEY }?.let { v.detail(it) }
        if (shown == NEW_KEY) {
            NewRoutinePage(
                onBack = { making = false; makeSaid = null; fromIdea = null },
                said = makeSaid,
                start = fromIdea?.sentence.orEmpty(),
                onSave = { text, modes ->
                    val idea = fromIdea?.takeIf { text.trim() == it.sentence }?.key
                    scope.launch {
                        val r = runCatching { if (idea != null) core.addRoutineFromIdea(text, modes, idea) else core.addRoutineFromSentence(text, modes) }.getOrNull()
                        if (r != null && !r.refused) { said = r.line; makeSaid = null; making = false; fromIdea = null } else { makeSaid = r?.line ?: RoutineRules.GONE_LINE }
                    }
                },
            )
        } else if (d != null) {
            RoutinePage(
                d, runActions, onRunNow = { run(d.id) { i -> runRoutineNow(i) } },
                onBack = { open = null }, onToggle = { toggle(d.id, !d.on) }, onRemove = { remove(d.id, d.name) },
                infoOpen = pageInfoOpen, onInfo = { haptics.tick(); pageInfoOpen = !pageInfoOpen },
                onLabel = { st ->
                    val next = st.nextCode ?: return@RoutinePage
                    haptics.tick()
                    scope.launch { runCatching { core.setRoutineStepMode(d.id, st.index, next) } }
                },
            )
        } else {
            RoutinesList(v, said, runActions, onClose, onOpen = { open = it }, onToggle = ::toggle,
                onNew = { haptics.light(); said = null; makeSaid = null; fromIdea = null; making = true },
                onIdea = { idea -> haptics.light(); said = null; makeSaid = null; fromIdea = idea; making = true },
                onAdd = { key ->
                    haptics.light()
                    scope.launch { said = runCatching { core.addStarterRoutine(key) }.getOrNull()?.line ?: RoutineRules.GONE_LINE }
                }, infoOpen = infoOpen, onInfo = { haptics.tick(); infoOpen = !infoOpen })
        }
    }
}

@Composable
private fun RoutinesList(
    v: os.meka.core.domain.RoutinesView, said: String?, actions: RunActions, onClose: () -> Unit, onOpen: (String) -> Unit,
    onToggle: (String, Boolean) -> Unit, onAdd: (String) -> Unit, onNew: () -> Unit,
    onIdea: (RoutineIdea) -> Unit, infoOpen: Boolean, onInfo: () -> Unit,
) {
    val reduced = Meka.reducedMotion
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(MekaSpace.gutter).testTag(ROUTINES_PANE_TAG)
            .let { if (reduced) it else it.animateContentSize(MekaMotion.expand(false)) },
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        // Walk-through 2026-12-06 A15: Close in the strong ink; the list's one gold is its lead.
        Text("Close", style = MekaType.itemMeta, color = (if (RoutinesGold.BACK_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary),
            modifier = Modifier.clickable(role = Role.Button) { onClose() }.semantics { litGold = RoutinesGold.BACK_IS_GOLD }.minTouch())
        // Found and fixing, week 8, A15: the shared page shape: the title, its ⓘ (the rule and the ideas' help stood open
        // on the list) and + Add (it was + New), which opens New routine. With a run going Carry on leads and + Add steps back.
        LifePageHeader(
            RoutinesPageRules.TITLE, RoutinesPageRules.info(yours = v.rows.isNotEmpty(), ideas = v.ideas.isNotEmpty(), mac = false), infoOpen,
            titleModifier = Modifier.sharedTitleInPane(SharedMotion.paneKey(MoreItem.ROUTINES)).appear(rememberAppearance(0)),
            quietAdd = RoutinesPageRules.quietAdd(v.running.size),
            onInfo = onInfo, onAdd = onNew,
        )
        Text(LoneWordGlue.kept(v.summary), style = MekaType.body, color = Meka.colors.textSecondary,
            modifier = Modifier.appear(rememberAppearance(0)).testTag("routines-summary"))
        said?.let {
            Text(LoneWordGlue.kept(it), style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.testTag("routines-said"))
        }
        v.running.forEach { card -> RunningCard(card, actions, Modifier.padding(top = MekaSpace.m).appear(rememberAppearance(1))) }
        if (v.rows.isNotEmpty()) {
            Text(RoutineRules.YOURS.uppercase(), style = MekaType.sectionLabel, color = Meka.colors.textTertiary,
                modifier = Modifier.padding(top = MekaSpace.m).semantics { heading() }.appear(rememberAppearance(1)))
        }
        v.rows.forEachIndexed { i, r ->
            RoutineCard(
                r, Modifier.appear(rememberAppearance(i + 2)),
                onOpen = { onOpen(r.id) }, onToggle = { onToggle(r.id, !r.on) },
            )
        }
        if (v.starters.isNotEmpty()) {
            val base = v.rows.size + 2
            Text(RoutineRules.START_WITH.uppercase(), style = MekaType.sectionLabel, color = Meka.colors.textTertiary,
                modifier = Modifier.padding(top = MekaSpace.m).semantics { heading() }.appear(rememberAppearance(base)))
            v.starters.forEachIndexed { i, s ->
                StarterCard(s, Modifier.appear(rememberAppearance(base + i + 1))) { onAdd(s.key) }
            }
        }
        // Slice 5: the mockup's IDEAS FROM YOUR WEEK, dashed tiles two to a row; a tap opens New routine filled in.
        if (v.ideas.isNotEmpty()) {
            val base = v.rows.size + v.starters.size + 3
            Text(RoutineIdeas.TITLE.uppercase(), style = MekaType.sectionLabel, color = Meka.colors.textTertiary,
                modifier = Modifier.padding(top = MekaSpace.m).semantics { heading() }.appear(rememberAppearance(base)))
            v.ideas.chunked(2).forEachIndexed { row, pair ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).appear(rememberAppearance(base + row + 1)),
                    horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                    pair.forEach { idea -> IdeaTile(idea, Modifier.weight(1f).fillMaxHeight()) { onIdea(idea) } }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** An idea from his week: a dashed tile with its name and why; a tap opens New routine with its sentence. */
@Composable
private fun IdeaTile(idea: RoutineIdea, modifier: Modifier, onClick: () -> Unit) {
    val line = Meka.colors.hairline
    Column(
        modifier.clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = idea.spoken }
            .drawBehind {
                val inset = 0.5.dp.toPx()
                drawRoundRect(
                    line, topLeft = Offset(inset, inset), size = Size(size.width - 2 * inset, size.height - 2 * inset),
                    cornerRadius = CornerRadius(MekaRadius.m.toPx()),
                    style = Stroke(width = 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
                )
            }
            .minTouch().padding(MekaSpace.m).testTag("routine-idea"),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
    ) {
        Text(LoneWordGlue.kept(idea.name), style = MekaType.body, color = Meka.colors.textPrimary)
        Text(LoneWordGlue.kept(idea.why), style = MekaType.caption, color = Meka.colors.textSecondary)
    }
}

/** The pane's own column, for the hand tests. */
const val ROUTINES_PANE_TAG = "routines-pane"

/** The cross-fade's key for New routine (routine ids never start with "+"). */
private const val NEW_KEY = "+new"

/**
 * The day tile's one width: every tile is this wide, so the routines' and the starters' names start in one column
 * (walk-through 2026-11-08 A12: MON–FRI's tile was ~10 dp wider than DAILY's); a longer day ("MON · THU") steps down.
 */
internal val DAY_TILE_WIDTH = 72.dp

/** The day tile: "SUN" over "19:00", on the raised surface, always [DAY_TILE_WIDTH] wide. */
@Composable
private fun DayTile(day: String, time: String, on: Boolean) {
    Column(
        Modifier.width(DAY_TILE_WIDTH).clip(RoundedCornerShape(MekaRadius.s)).lightEdge(MekaRadius.s).background(Meka.colors.surface)
            .padding(horizontal = MekaSpace.xxs, vertical = MekaSpace.xs).testTag("routine-day-tile"),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            // A15: an on routine's day in the strong ink, not gold.
            day, style = MekaType.sectionLabel.copy(color = if (on) (if (RoutinesGold.DAY_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary) else offInk()), maxLines = 1, softWrap = false,
            modifier = Modifier.semantics { litGold = on && RoutinesGold.DAY_IS_GOLD },
            autoSize = TextAutoSize.StepBased(minFontSize = 9.sp, maxFontSize = MekaType.sectionLabel.fontSize, stepSize = 0.5.sp), // type: ok (shrinks to fit, never below 9)
        )
        Text(time, style = MekaType.itemMeta, color = if (on) Meka.colors.textPrimary else offInk(), maxLines = 1)
    }
}

/** A31: a paused routine's words: tertiary in Dark, the secondary ink in Light (tertiary is 3.5:1 on Light's card). */
@Composable
private fun offInk() = LightInk.small(Meka.colors, Meka.theme.isDark)

/**
 * A31: in Light a tile or card filled with the surface sits on a near-same page (1.1:1), so it gets a 1 dp edge in
 * the track ink; none in Dark.
 */
@Composable
private fun Modifier.lightEdge(radius: androidx.compose.ui.unit.Dp): Modifier {
    val edge = LightInk.pillEdge(Meka.colors, Meka.theme.isDark) ?: return this
    return border(1.dp, edge, RoundedCornerShape(radius))
}

/**
 * One of his routines, as the mockup's row: the tile, the name, its steps on one line ("Paused · …" when off) and the
 * switch. Slice 2: a tap on the row opens its page (when it runs next, Remove); the switch is its own 48 dp touch.
 */
@Composable
private fun RoutineCard(r: RoutineRow, modifier: Modifier, onOpen: () -> Unit, onToggle: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).lightEdge(MekaRadius.m).background(Meka.colors.surfaceRaised)
            .clickable(role = Role.Button) { onOpen() }
            .semantics { contentDescription = r.spoken }
            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs).testTag("routine-row"),
        horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DayTile(r.day, r.time, r.on)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
            Text(r.name, style = MekaType.upNextCardTitle, color = if (r.on) Meka.colors.textPrimary else offInk(),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            // Walk-through A12: the steps wrap (up to three lines) before "…" ("What came i…" on one said nothing).
            Text(LoneWordGlue.kept(r.line), style = MekaType.caption, color = Meka.colors.textSecondary, maxLines = 3, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("routine-row-line"))
        }
        RoutineSwitch(r.on, r.switchSpoken, onToggle)
    }
}

/**
 * The mockup's switch: a 44 × 26 track (the strong ink when on, A15; the hairline when off) with a round knob that slides on the
 * expand spring (jumps under reduced motion); its own 48 dp touch.
 */
@Composable
private fun RoutineSwitch(on: Boolean, spoken: String, onToggle: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(MekaRadius.pill)).clickable(role = Role.Switch) { onToggle() }
            .semantics { contentDescription = spoken; selected = on }
            // Walk-through 2026-12-01 A21: the 44 dp switch takes a whole 48 × 48 tap, not only 48 tall.
            .minTouchSquare().testTag("routine-switch").semantics { litGold = on && RoutinesGold.SWITCH_IS_GOLD },
        contentAlignment = Alignment.Center,
    ) { SlideSwitch(on, lit = (if (RoutinesGold.SWITCH_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary)) }
}

/**
 * A routine's own page (slice 2): ‹ Routines, its name with its ⓘ ([RoutinesPageRules.pageInfo]) and when it runs, the NEXT · STEPS · LAST RUN tiles, STEPS
 * with each step's number, title, place and label (a tap moves the label on), LAST TIME, the
 * switch and Remove.
 */
@Composable
private fun RoutinePage(
    d: RoutineDetail, actions: RunActions, onRunNow: () -> Unit,
    onBack: () -> Unit, onToggle: () -> Unit, onRemove: () -> Unit, infoOpen: Boolean, onInfo: () -> Unit, onLabel: (RoutineStepRow) -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(MekaSpace.gutter).testTag("routine-page"),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        Text("‹ ${RoutineRules.BACK}", style = MekaType.itemMeta, color = (if (RoutinesGold.BACK_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary),
            modifier = Modifier.clickable(role = Role.Button) { onBack() }.minTouch().semantics { litGold = RoutinesGold.BACK_IS_GOLD }.semantics { contentDescription = "Back to ${RoutineRules.BACK}" })
        Column {
            Row(Modifier.fillMaxWidth().appear(rememberAppearance(0)), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    // Week 8, A15: the page's help is behind the title's ⓘ; the switch sits beside them, so it unfolds under both.
                    LifePageHeader(LoneWordGlue.kept(d.name), "", infoOpen, infoHere = false, onInfo = onInfo, onAdd = null)
                    Text(LoneWordGlue.kept(d.whenLine), style = MekaType.body, color = Meka.colors.textSecondary)
                }
                RoutineSwitch(d.on, if (d.on) "Pause ${d.name}" else "Switch on ${d.name}", onToggle)
            }
            LifePageInfo(RoutinesPageRules.pageInfo(d, mac = false), infoOpen, Modifier.padding(top = MekaSpace.xs))
        }
        Row(Modifier.fillMaxWidth().padding(top = MekaSpace.xs).appear(rememberAppearance(1)), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            PageTile(RoutineRules.NEXT_TILE, d.next, Modifier.weight(1f))
            PageTile(RoutineRules.STEPS_TILE, d.stepCount, Modifier.weight(1f))
            PageTile(RoutineRules.LAST_TILE, d.lastRun, Modifier.weight(1f))
        }
        // Walk-through 2026-12-27 A11 (g17 5): the card here doesn't name the routine again under the page's title.
        d.running?.let {
            RunningCard(it, actions, Modifier.padding(top = MekaSpace.xs).appear(rememberAppearance(1)), named = RoutinesPageRules.runCardNamed(onItsPage = true))
        }
        d.runNow?.let { label ->
            Row(Modifier.fillMaxWidth().padding(top = MekaSpace.xs).appear(rememberAppearance(1))) {
                TouchPill(label, Meka.colors.accent, Meka.colors.onAccent, spoken = "$label: ${d.name}", onClick = onRunNow,
                    modifier = Modifier.semantics { litGold = RoutinesGold.RUN_NOW_IS_GOLD })
            }
        }
        Text(RoutineRules.STEPS_LABEL.uppercase(), style = MekaType.sectionLabel, color = Meka.colors.textTertiary,
            modifier = Modifier.padding(top = MekaSpace.m).semantics { heading() }.appear(rememberAppearance(2)))
        d.steps.forEachIndexed { i, st -> StepRow(st, Modifier.appear(rememberAppearance(i + 3))) { onLabel(st) } }
        if (d.showsLastTime) { // walk-through 2026-12-20 A9: never run, the LAST RUN tile's "Not yet" says it once
            Text(RoutineRules.LAST_TIME.uppercase(), style = MekaType.sectionLabel, color = Meka.colors.textTertiary,
                modifier = Modifier.padding(top = MekaSpace.m).semantics { heading() }.appear(rememberAppearance(d.steps.size + 4)))
        }
        // Walk-through 2026-12-20 A11 (g15 4): LAST TIME's line and what each step came to are one raised card, not
        // loose lines on the page (RoutinesPageRules.LAST_TIME_IN_CARD); the tag is the card's padded inside.
        if (RoutinesPageRules.lastCardShows(d)) {
            Column(
                Modifier.fillMaxWidth().appear(rememberAppearance(d.steps.size + 4))
                    .clip(RoundedCornerShape(MekaRadius.m)).lightEdge(MekaRadius.m).background(Meka.colors.surfaceRaised)
                    .padding(RoutinesPageRules.LAST_CARD_PAD_DP.dp).testTag(ROUTINE_LAST_INSIDE_TAG),
                verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
            ) {
                // Walk-through 2026-12-27 A11 (g17 4): only a run with no step to list has a line; else its rows say it.
                if (d.history.isNotEmpty()) {
                    Text(LoneWordGlue.kept(d.history), style = MekaType.body, color = Meka.colors.textSecondary,
                        modifier = Modifier.testTag("routine-history"))
                }
                d.lastSteps.forEach { LastStepRow(it, Modifier) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = MekaSpace.m), horizontalArrangement = Arrangement.End) {
            TouchPill(RoutineRules.REMOVE, Meka.colors.surfaceRaised, Meka.colors.textSecondary, spoken = "${RoutineRules.REMOVE} ${d.name}", onClick = onRemove)
        }
    }
}

/** LAST TIME's card's padded inside (walk-through 2026-12-20 A11; one tag a node, so only the inside is tagged) and a step's number ring, for the screen tests. */
const val ROUTINE_LAST_INSIDE_TAG = "routine-last-inside"
const val ROUTINE_STEP_RING_TAG = "routine-step-ring"

/** A tile on a routine's page: "NEXT" over "Sun 8 Nov". */
@Composable
private fun PageTile(label: String, value: String, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(MekaRadius.m)).lightEdge(MekaRadius.m).background(Meka.colors.surfaceRaised).padding(MekaSpace.xs)
            .semantics(mergeDescendants = true) { contentDescription = "$label: $value" },
    ) {
        Text(label.uppercase(), style = MekaType.sectionLabel, color = offInk(), maxLines = 1)
        Text(os.meka.core.domain.DateGlue.kept(value), style = MekaType.itemMeta, color = Meka.colors.textPrimary)
    }
}

/** One step: its number in a ring, its title and place, and its label as a pill (a tap moves it on). */
@Composable
private fun StepRow(st: RoutineStepRow, modifier: Modifier, onLabel: () -> Unit) {
    val ink by animateColorAsState(
        when (st.mode) {
            os.meka.core.domain.RoutineStepMode.SHOW -> Meka.colors.textSecondary
            os.meka.core.domain.RoutineStepMode.ASK -> (if (RoutinesGold.ASKS_YOU_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary)
            os.meka.core.domain.RoutineStepMode.DOES -> Meka.colors.textPrimary
        },
        MekaMotion.appear(Meka.reducedMotion), label = "routine-step-label",
    )
    // Walk-through 2026-12-20 A11 (g15 4): each step is its own raised card, as New routine's (RoutinesPageRules.STEPS_IN_CARDS),
    // its ring and label pill on the page's surface inside it; the tag is the whole card.
    Row(
        modifier.fillMaxWidth().testTag("routine-step").clip(RoundedCornerShape(MekaRadius.m)).lightEdge(MekaRadius.m)
            .background(Meka.colors.surfaceRaised)
            .padding(horizontal = RoutinesPageRules.STEP_CARD_PAD_DP.dp, vertical = MekaSpace.xs),
        horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(28.dp).clip(CircleShape).background(Meka.colors.surface).testTag(ROUTINE_STEP_RING_TAG), contentAlignment = Alignment.Center) {
            Text(st.number, style = MekaType.caption, color = Meka.colors.textSecondary)
        }
        Column(Modifier.weight(1f)) {
            // Week 10, A7 (g17 2): eased for its width, so "Bins and car dates" never leaves "Bins" alone on a line.
            EasedText(st.title, style = MekaType.body, color = Meka.colors.textPrimary)
            Text(st.place, style = MekaType.caption, color = Meka.colors.textTertiary)
        }
        if (st.nextBadge != null) {
            TouchPill(st.badge, Meka.colors.surface, ink, spoken = st.spoken, onClick = onLabel,
                modifier = Modifier.semantics { litGold = st.mode == os.meka.core.domain.RoutineStepMode.ASK && RoutinesGold.ASKS_YOU_IS_GOLD })
        } else {
            Text(st.badge, style = MekaType.caption, color = ink, modifier = Modifier.semantics {
                contentDescription = st.spoken; litGold = st.mode == os.meka.core.domain.RoutineStepMode.ASK && RoutinesGold.ASKS_YOU_IS_GOLD
            })
        }
    }
}

/** A starter not added yet: the tile (its days and time), its name and line, and Add (walk-through A29: the when line repeated the tile). */
@Composable
private fun StarterCard(s: RoutineStarterRow, modifier: Modifier, onAdd: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).lightEdge(MekaRadius.m).background(Meka.colors.surfaceRaised)
            .padding(MekaSpace.m).semantics(mergeDescendants = false) { contentDescription = s.spoken }.testTag("routine-starter"),
        horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DayTile(s.day, s.time, on = false)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
            Text(LoneWordGlue.kept(s.name), style = MekaType.body, color = Meka.colors.textPrimary)
            Text(LoneWordGlue.kept(s.line), style = MekaType.caption, color = Meka.colors.textSecondary)
        }
        // A15: Add's word in the strong ink; the list's one gold is + Add.
        TouchPill(RoutineRules.ADD, Meka.colors.surface, (if (RoutinesGold.ADD_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary), spoken = "${RoutineRules.ADD} ${s.name}", onClick = onAdd,
            modifier = Modifier.semantics { litGold = RoutinesGold.ADD_IS_GOLD })
    }
}

/** The Running now card's three taps, by routine id. */
private class RunActions(val carryOn: (String) -> Unit, val skip: (String) -> Unit, val stop: (String) -> Unit)

/**
 * The Running now card (slice 3, the mockup's): RUNNING NOW · the routine, "Step 2 of 4" with a bar, the step it's on
 * and its place, "Waiting on you" (an Asks you step) or "Have a look" (Just show), then Carry on · Skip this step · Stop.
 */
@Composable
private fun RunningCard(c: RoutineRunCard, actions: RunActions, modifier: Modifier, named: Boolean = RoutinesPageRules.runCardNamed(onItsPage = false)) {
    val reduced = Meka.reducedMotion
    val fill by animateFloatAsState(c.fraction, MekaMotion.expand(reduced), label = "routine-run-bar")
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).lightEdge(MekaRadius.m).background(Meka.colors.surfaceRaised)
            .padding(MekaSpace.m).testTag("routine-running"),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        Column(Modifier.semantics(mergeDescendants = true) { contentDescription = c.spoken }) {
            // A15: RUNNING NOW, the waiting line and the bar in the strong ink; Carry on is the one gold.
            Text(RoutineRules.RUNNING_NOW.uppercase(), style = MekaType.sectionLabel, color = (if (RoutinesGold.RUN_MARKS_ARE_GOLD) Meka.colors.accent else Meka.colors.textPrimary),
                modifier = Modifier.semantics { litGold = RoutinesGold.RUN_MARKS_ARE_GOLD })
            if (named) Text(LoneWordGlue.kept(c.name), style = MekaType.itemMeta, color = Meka.colors.textSecondary)
            Text(LoneWordGlue.kept(c.stepTitle), style = MekaType.itemTitle, color = Meka.colors.textPrimary)
            Text("${c.progress} · ${c.place} · ${c.state}", style = MekaType.caption,
                color = if (c.waitingOnYou) (if (RoutinesGold.RUN_MARKS_ARE_GOLD) Meka.colors.accent else Meka.colors.textPrimary) else Meka.colors.textTertiary)
        }
        Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.hairline)) {
            Box(Modifier.fillMaxWidth(fill.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(MekaRadius.pill)).background((if (RoutinesGold.RUN_MARKS_ARE_GOLD) Meka.colors.accent else Meka.colors.textPrimary)))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs), verticalAlignment = Alignment.CenterVertically) {
            TouchPill(RoutineRules.CARRY_ON, Meka.colors.accent, Meka.colors.onAccent, spoken = "${RoutineRules.CARRY_ON}: ${c.stepTitle}",
                modifier = Modifier.semantics { litGold = RoutinesGold.CARRY_ON_IS_GOLD }) { actions.carryOn(c.id) }
            TouchPill(RoutineRules.SKIP_STEP, Meka.colors.surface, Meka.colors.textSecondary, spoken = "${RoutineRules.SKIP_STEP}: ${c.stepTitle}") { actions.skip(c.id) }
            // Week 8, A15: Stop is a pill like the two beside it, at the card's end; the three fit the cover on one line.
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                TouchPill(RoutineRules.STOP, Meka.colors.surface, Meka.colors.textSecondary, spoken = "${RoutineRules.STOP} ${c.name}",
                    pad = MekaSpace.xs) { actions.stop(c.id) }
            }
        }
    }
}

/** One of LAST TIME's steps: its title and what it came to. */
@Composable
private fun LastStepRow(l: RoutineLogLine, modifier: Modifier) {
    Row(modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        Text(LoneWordGlue.kept(l.title), style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.weight(1f))
        Text(l.outcome.label, style = MekaType.caption,
            color = when (l.outcome) {
                RoutineOutcome.SKIPPED, RoutineOutcome.NOT_REACHED -> Meka.colors.textTertiary
                else -> Meka.colors.textPrimary
            })
    }
}
