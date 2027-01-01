@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package os.meka.android.goals

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import os.meka.android.ask.litGold
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import os.meka.android.ask.LifeAddButton
import os.meka.android.ask.LifeEmptyCard
import os.meka.android.ask.MoneyChip
import os.meka.android.notify.NotifyChoiceRowView
import os.meka.android.notify.NotifyChoiceSheetView
import os.meka.android.ask.MoneyDetailSheet
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.SmallPill
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.minTouchSquare
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.designsystem.lightCardEdge
import os.meka.android.lists.Field
import os.meka.android.work.TimeStepper
import os.meka.core.domain.LifePageRules
import os.meka.core.domain.GoalRules
import os.meka.core.domain.HabitBoardGroup
import os.meka.core.domain.HabitBoardRow
import os.meka.core.domain.HabitBoardRules
import os.meka.core.domain.HabitHistory
import os.meka.core.domain.HabitMark
import os.meka.core.domain.HabitSettingChoiceRules
import os.meka.core.domain.HabitShowChoiceRules
import os.meka.core.domain.HabitUntilRules
import os.meka.core.facade.MekaCore

const val HABITS_LIST_TAG = "habits-list"

/** + Add, or + New list (the add sheet with a list of his own to name). */
private data class HabitAdd(val newList: Boolean, val list: String)

/**
 * The Habits screen (approved 2026-11-11 22:19, `docs/design/habits/Habits.dc.html`; slice 1, the Fold): seven days
 * ending today (tap one to mark an earlier day), the day's "3 of 8 done" with a bar and the best streak, list chips
 * (now one Showing row opening a sheet of them, walk-through 2026-12-01 A19), the habits boxed by list, each Do (plus) or Avoid
 * (barred circle) with its streak and the strip's seven dots, and one 44 dp circle cycling done (green tick) → missed
 * (red cross) → clear. A habit's tap unfolds its four weeks, then Reminder, Do or avoid and List as rows each opening a sheet of its choices (week 5 A17, they were chips), and Remove. + Add opens a sheet: name, Do or Avoid,
 * list, days a week. Built from [HabitBoardRules] (core), so the Mac draws the same.
 *
 * Motion: the pane springs up from Goals; the parts stagger in; the day pill blends to brass; the bar grows on the
 * replan spring; the circle pops (spring) as its tick or cross cross-fades in, light haptic for done, tick for missed
 * and clear; a row's settings unfold in place; sheets rise as Money's (a setting's sheet over a fading scrim, its lit dot blending, a tick haptic). Taps show at once (drawn over the core's view
 * until the call returns). Reduced motion: cross-fades, no pop.
 */
@Composable
internal fun HabitsPage(core: MekaCore, onClose: () -> Unit, backLabel: String = os.meka.core.domain.BackLabelRules.GOALS) {
    val goals by core.goalsView.collectAsState()
    val scope = rememberCoroutineScope()
    val haptics = rememberMekaHaptics()
    val reduced = Meka.reducedMotion
    var day by rememberSaveable { mutableIntStateOf(HabitBoardRules.DAYS - 1) }
    var list by rememberSaveable { mutableStateOf(HabitBoardRules.ALL) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<String?>(null) }
    var adding by remember { mutableStateOf<HabitAdd?>(null) }
    var toast by remember { mutableStateOf<String?>(null) }
    var pending by remember { mutableStateOf<Map<String, HabitMark>>(emptyMap()) }
    var sheet by remember { mutableStateOf<Pair<String, HabitSheet>?>(null) }
    var showing by remember { mutableStateOf(false) }
    LaunchedEffect(toast) { if (toast != null) { delay(2_200); toast = null } }
    BackHandler(enabled = adding == null) { onClose() }
    val shownView = remember(goals, pending) { HabitBoardRules.shown(goals, pending) }
    val b = remember(shownView, day, list) { core.habitBoard(shownView, day, list) }
    val mark: (HabitBoardRow) -> Unit = { r ->
        val next = r.mark.next()
        val key = HabitBoardRules.key(r.id, b.selectedDay)
        if (next == HabitMark.DONE) haptics.light() else haptics.tick()
        toast = HabitBoardRules.markedLine(next)
        pending = pending + (key to next)
        scope.launch {
            runCatching { core.setHabitMark(r.id, b.selectedDay, next) }
            if (pending[key] == next) pending = pending - key
        }
    }

    Box(Modifier.fillMaxSize().background(Meka.colors.background), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = 600.dp).fillMaxHeight().testTag(HABITS_LIST_TAG),
            contentPadding = PaddingValues(horizontal = MekaSpace.gutter, vertical = MekaSpace.l),
            verticalArrangement = Arrangement.spacedBy(MekaSpace.m),
        ) {
            item(key = "back") {
                // Walk-through 2026-12-06 A15: + Add is the page's one gold; Close reads in the page's ink.
                Text(backLabel, style = MekaType.itemMeta, color = habitInk(HabitBoardRules.LINK_IS_GOLD),
                    modifier = Modifier.clickable(role = Role.Button) { haptics.tick(); onClose() }.minTouch()
                        .semantics { litGold = HabitBoardRules.LINK_IS_GOLD })
            }
            item(key = "title") {
                Row(Modifier.fillMaxWidth().appear(rememberAppearance(0)), verticalAlignment = Alignment.CenterVertically) {
                    Text("Habits", style = MekaType.pageTitle, color = Meka.colors.textPrimary, modifier = Modifier.weight(1f).semantics { heading() })
                    // Walk-through 2026-12-01 A16 / 2026-12-06 A15: on a blank board the empty card's "Add a habit" is the
                    // one add, so + Add isn't drawn beside it; it fades in with the first habit.
                    AnimatedVisibility(
                        LifePageRules.addShown(emptyCardAdds = HabitBoardRules.blank(b)),
                        enter = fadeIn(MekaMotion.appear(Meka.reducedMotion)), exit = fadeOut(MekaMotion.appear(Meka.reducedMotion)),
                    ) {
                        Box(Modifier.testTag("habits-add")) {
                            LifeAddButton(quiet = false) { haptics.light(); adding = HabitAdd(false, defaultList(list)) }
                        }
                    }
                }
            }
            // Walk-through 2026-11-22 A15: a blank board says it once, in one raised card whose button opens the new
            // habit's sheet (as + Add does); no day tiles, summary, chips or hint until the first habit is added.
            if (HabitBoardRules.blank(b)) item(key = "empty") {
                LifeEmptyCard(HabitBoardRules.EMPTY_LINE, HabitBoardRules.ADD_FIRST, Modifier.appear(rememberAppearance(1))) {
                    haptics.light(); adding = HabitAdd(false, defaultList(list))
                }
            }
            if (!HabitBoardRules.blank(b)) item(key = "days") {
                Row(Modifier.fillMaxWidth().appear(rememberAppearance(1)), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                    b.days.forEachIndexed { i, d ->
                        // Walk-through 2026-12-06 A15: the selected day is the raised fill ringed in the strong ink, not
                        // a second gold fill beside + Add; its bar and every day's bar read in the strong ink.
                        val gold = d.selected && HabitBoardRules.DAY_IS_GOLD
                        val fill by animateColorAsState(
                            if (gold) Meka.colors.accent else if (d.selected) Meka.colors.surfaceRaised else Meka.colors.surface,
                            MekaMotion.appear(reduced), label = "habit-day-$i")
                        val ring by animateColorAsState(if (d.selected && !gold) Meka.colors.textPrimary else os.meka.android.designsystem.LightInk.cardEdge(Meka.colors, Meka.theme.isDark) ?: Color.Transparent, MekaMotion.appear(reduced), label = "habit-day-ring-$i")
                        val ink = if (gold) Meka.colors.onAccent else Meka.colors.textPrimary
                        val share by animateFloatAsState(d.pct / 100f, MekaMotion.replan(reduced), label = "habit-day-bar-$i")
                        Column(
                            Modifier.weight(1f).height(62.dp).clip(RoundedCornerShape(MekaRadius.s)).background(fill)
                                .border(1.5.dp, ring, RoundedCornerShape(MekaRadius.s))
                                .clickable(role = Role.Button) { haptics.tick(); day = i; open = null }
                                .semantics(mergeDescendants = true) { contentDescription = d.label; selected = d.selected; litGold = gold }
                                .testTag("habits-day-$i"),
                            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                        ) {
                            Text(d.weekday, style = MekaType.micro, color = ink)
                            Text("${d.dayOfMonth}", style = MekaType.metaStrong, color = ink)
                            // A19: a day with no habits counted keeps the bar's space but draws no empty track.
                            Box(Modifier.padding(top = MekaSpace.xxs).width(22.dp).height(3.dp).clip(RoundedCornerShape(MekaRadius.pill))
                                .background(if (d.showsBar) ink.copy(alpha = 0.2f) else Color.Transparent).testTag("habits-day-bar-$i-${d.showsBar}")) {
                                if (d.showsBar) Box(Modifier.fillMaxHeight().fillMaxWidth(share).background(if (d.selected) ink else habitInk(HabitBoardRules.BAR_IS_GOLD)))
                            }
                        }
                    }
                }
            }
            if (!HabitBoardRules.blank(b)) item(key = "summary") {
                val share by animateFloatAsState(b.pct / 100f, MekaMotion.replan(reduced), label = "habits-bar")
                Column(
                    Modifier.fillMaxWidth().appear(rememberAppearance(2)).clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surface).lightCardEdge(RoundedCornerShape(MekaRadius.m))
                        .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs).testTag("habits-summary"),
                    verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Crossfade(b.doneLine, animationSpec = MekaMotion.appear(reduced), label = "habits-done", modifier = Modifier.weight(1f)) { l ->
                            Text(l, style = MekaType.metaStrong, color = Meka.colors.textPrimary)
                        }
                        b.streakLine?.let { Text(it, style = MekaType.caption, color = Meka.colors.textSecondary) }
                    }
                    // A19: no empty track under "No habits yet"; the bar appears once a habit counts that day.
                    AnimatedVisibility(b.showsBar, enter = fadeIn(MekaMotion.appear(reduced)) + expandVertically(MekaMotion.expand(reduced)),
                        exit = fadeOut(MekaMotion.appear(reduced)) + shrinkVertically(MekaMotion.expand(reduced))) {
                        Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(MekaRadius.pill)).background(os.meka.android.designsystem.LightInk.barTrack(Meka.colors, Meka.theme.isDark)).testTag("habits-summary-bar")) {
                            Box(Modifier.fillMaxHeight().fillMaxWidth(share).clip(RoundedCornerShape(MekaRadius.pill)).background(habitInk(HabitBoardRules.BAR_IS_GOLD))
                                .semantics { litGold = HabitBoardRules.BAR_IS_GOLD })
                        }
                    }
                }
            }
            if (!HabitBoardRules.blank(b)) item(key = "showing") {
                // Walk-through 2026-12-01 A19: no open chip row on the page; which list shows is one card row opening a
                // sheet of the lists, each saying what it shows and how many habits, + New list its last choice.
                NotifyChoiceRowView(HabitShowChoiceRules.row(b), Modifier.appear(rememberAppearance(3)).testTag("habits-showing").lightCardEdge(RoundedCornerShape(MekaRadius.m)), raised = true) {
                    haptics.tick(); showing = true
                }
            }
            items(b.groups, key = { "g-${it.title}" }) { g ->
                GroupCard(
                    g, open, removing, Modifier.animateItem().appear(rememberAppearance(4)),
                    onOpen = { id -> haptics.tick(); removing = null; open = if (open == id) null else id },
                    onMark = mark,
                    onSheet = { id, kind -> haptics.tick(); sheet = id to kind },
                    onRemind = { r, minute ->
                        haptics.tick()
                        toast = HabitBoardRules.reminderLine(minute)
                        scope.launch { runCatching { core.setHabitReminder(r.id, minute) } }
                    },
                    onRemove = { r ->
                        haptics.tick()
                        if (removing != r.id) removing = r.id else {
                            removing = null; open = null
                            scope.launch { runCatching { core.deleteHabit(r.id) } }
                        }
                    },
                )
            }
            if (!b.empty) item(key = "hint") {
                Text(HabitBoardRules.HINT + " · tap a habit to change it", style = MekaType.micro, color = Meka.colors.textTertiary, modifier = Modifier.animateItem())
            }
        }

        // The toast: "Done · nice", "Marked missed".
        AnimatedVisibility(toast != null, enter = unfold(), exit = fold(), modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = MekaSpace.l)) {
            Text(toast.orEmpty(), style = MekaType.caption, color = Meka.colors.textPrimary,
                modifier = Modifier.clip(RoundedCornerShape(MekaRadius.s)).background(Meka.colors.surfaceRaised)
                    .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs).testTag("habits-toast"))
        }

        // A17: the open habit's Reminder, Do or avoid or List sheet; a choice saves as the chip did and closes it.
        val sheetRow = sheet?.let { (id, _) -> b.groups.flatMap { it.rows }.firstOrNull { it.id == id } }
        val sheetKind = sheet?.second
        // The strip's last day is today.
        val untilToday = b.days.lastOrNull()?.day ?: 0L
        if (sheetRow != null && sheetKind != null) {
            val r = sheetRow
            NotifyChoiceSheetView(
                when (sheetKind) {
                    HabitSheet.REMINDER -> HabitSettingChoiceRules.reminderSheet(r)
                    HabitSheet.KIND -> HabitSettingChoiceRules.kindSheet(r)
                    HabitSheet.LIST -> HabitSettingChoiceRules.listSheet(r, b.lists)
                    HabitSheet.UNTIL -> HabitUntilRules.sheet(r, untilToday)
                },
                onChoose = { name ->
                    when (sheetKind) {
                        HabitSheet.REMINDER -> HabitSettingChoiceRules.reminderNamed(r, name)?.let { pick ->
                            toast = HabitBoardRules.reminderLine(pick.minute)
                            scope.launch { runCatching { core.setHabitReminder(r.id, pick.minute) } }
                        }
                        HabitSheet.KIND -> HabitSettingChoiceRules.kindNamed(r, name)?.let { avoid ->
                            scope.launch { runCatching { core.setHabitAvoid(r.id, avoid) } }
                        }
                        HabitSheet.LIST -> HabitSettingChoiceRules.listNamed(r, b.lists, name)?.let { l ->
                            scope.launch { runCatching { core.setHabitList(r.id, l) } }
                        }
                        HabitSheet.UNTIL -> HabitUntilRules.named(r, name, untilToday)?.let { pick ->
                            toast = HabitUntilRules.savedLine(pick, r.untilGoal)
                            scope.launch { runCatching { core.setHabitUntil(r.id, pick.day, pick.x100) } }
                        }
                    }
                },
                onClose = { sheet = null },
            )
        }

        // A19: Showing's sheet; a list shows it (and folds any open habit), + New list opens the new list's add sheet.
        if (showing) {
            NotifyChoiceSheetView(
                HabitShowChoiceRules.sheet(b),
                onChoose = { name ->
                    when (val pick = HabitShowChoiceRules.named(b, name)) {
                        null -> Unit
                        HabitShowChoiceRules.NEW_LIST -> { haptics.light(); adding = HabitAdd(true, "") }
                        else -> { list = pick; open = null }
                    }
                },
                onClose = { showing = false },
            )
        }

        MoneyDetailSheet(adding, title = { if (it.newList) "New list" else "New habit" }, tag = "habits-add-sheet", done = "Close",
            onClose = { adding = null }) { a ->
            var name by rememberSaveable(a) { mutableStateOf("") }
            var avoid by rememberSaveable(a) { mutableStateOf(false) }
            var into by rememberSaveable(a) { mutableStateOf(a.list) }
            var own by rememberSaveable(a) { mutableStateOf("") }
            var perWeek by rememberSaveable(a) { mutableIntStateOf(7) }
            var remind by rememberSaveable(a) { mutableStateOf<Int?>(null) }
            var problem by remember(a) { mutableStateOf<String?>(null) }
            if (a.newList) Field("Name the list, like Weekend or Gym days", value = own, onValue = { own = it }, description = "List name", keep = true) { }
            Field(if (avoid) "Like No biscuits" else "Like Drink water", value = name, onValue = { name = it }, description = "Habit name", keep = true) { }
            Text(HabitBoardRules.KIND_HEAD, style = MekaType.caption, color = Meka.colors.textSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                MoneyChip("Do", on = !avoid, tag = "habits-add-do") { haptics.tick(); avoid = false }
                MoneyChip("Avoid", on = avoid, tag = "habits-add-avoid") { haptics.tick(); avoid = true }
            }
            if (!a.newList) {
                Text(HabitBoardRules.LIST_HEAD, style = MekaType.caption, color = Meka.colors.textSecondary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xxs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                    b.lists.forEach { l -> MoneyChip(l, on = l == into, tag = "habits-add-list-$l") { haptics.tick(); into = l } }
                }
            }
            Text("Days", style = MekaType.caption, color = Meka.colors.textSecondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xxs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                GoalRules.TARGET_CHOICES.forEach { c -> MoneyChip(c.label, on = c.perWeek == perWeek, tag = "habits-add-days-${c.perWeek}") { haptics.tick(); perWeek = c.perWeek } }
            }
            Text(HabitBoardRules.REMINDER_HEAD, style = MekaType.caption, color = Meka.colors.textSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                MoneyChip("Off", on = remind == null, tag = "habits-add-remind-off") { haptics.tick(); remind = null }
                MoneyChip("Every day", on = remind != null, tag = "habits-add-remind-on") {
                    haptics.tick()
                    if (remind == null) remind = HabitBoardRules.defaultReminder(if (a.newList) own else into)
                }
            }
            remind?.let { m -> TimeStepper("Remind me at", m, Modifier.testTag("habits-add-remind-time")) { remind = it } }
            Text("Add habit", style = MekaType.metaStrong, color = Meka.colors.onAccent,
                modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.accent)
                    .clickable(role = Role.Button) {
                        val target = if (a.newList) HabitBoardRules.cleanList(own) else into
                        when {
                            target == null -> { haptics.reject(); problem = "Name the list" }
                            name.isBlank() -> { haptics.reject(); problem = "Name the habit" }
                            else -> scope.launch {
                                val made = runCatching { core.addHabitToList(name, avoid, target, perWeek, remind) }
                                if (made.isSuccess) {
                                    haptics.light(); adding = null; list = if (a.newList) target else list
                                    toast = "Added ${name.trim()}"
                                } else { haptics.reject(); problem = made.exceptionOrNull()?.message ?: "Couldn't add that" }
                            }
                        }
                    }.minTouch().padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs).testTag("habits-add-save"))
            problem?.let { Text(it, style = MekaType.caption, color = Meka.colors.accent) }
        }
    }
}

/** Which of an open habit's settings has its sheet up (walk-through week 5, A17). */
internal enum class HabitSheet { REMINDER, KIND, LIST, UNTIL }

/** The list a new habit goes in: the list showing, else All day. */
private fun defaultList(list: String): String = if (list == HabitBoardRules.ALL) HabitBoardRules.ALL_DAY else list

@Composable
private fun GroupCard(
    g: HabitBoardGroup, open: String?, removing: String?, modifier: Modifier,
    onOpen: (String) -> Unit, onMark: (HabitBoardRow) -> Unit,
    onRemind: (HabitBoardRow, Int?) -> Unit, onRemove: (HabitBoardRow) -> Unit, onSheet: (String, HabitSheet) -> Unit,
) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surface).lightCardEdge(RoundedCornerShape(MekaRadius.m))
            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs).testTag("habits-group-${g.title}"),
    ) {
        Row(Modifier.fillMaxWidth().padding(vertical = MekaSpace.xxs), verticalAlignment = Alignment.CenterVertically) {
            Text(g.title, style = MekaType.metaStrong, color = Meka.colors.textPrimary, modifier = Modifier.semantics { heading() })
            Spacer(Modifier.width(MekaSpace.xs))
            if (g.count.isNotEmpty()) Text(g.count, style = MekaType.micro, color = Meka.colors.textSecondary,
                modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.surfaceRaised)
                    .padding(horizontal = MekaSpace.xs, vertical = MekaSpace.xxs))
            Spacer(Modifier.weight(1f))
            if (g.whenLine.isNotEmpty()) Text(g.whenLine, style = MekaType.caption, color = Meka.colors.textSecondary)
        }
        g.rows.forEachIndexed { i, r ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Meka.colors.hairline))
            HabitRow(r, onOpen = { onOpen(r.id) }, onMark = { onMark(r) })
            AnimatedVisibility(open == r.id, enter = unfold(), exit = fold()) {
                Column(Modifier.padding(bottom = MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                    HistoryGrid(r.history, r.avoid, Modifier.testTag("habits-row-history-${r.id}"))
                    // Walk-through week 5, A17: no open chip rows on a page; Reminder, Do or avoid and List are card
                    // rows opening a sheet of their choices; the reminder's time stays under its row while it's on.
                    NotifyChoiceRowView(HabitSettingChoiceRules.reminderRow(r), Modifier.testTag("habits-row-remind-${r.id}"), raised = true) { onSheet(r.id, HabitSheet.REMINDER) }
                    r.remindAt?.let { m -> TimeStepper("Remind me at", m, Modifier.testTag("habits-row-remind-time-${r.id}")) { onRemind(r, it) } }
                    NotifyChoiceRowView(HabitSettingChoiceRules.kindRow(r), Modifier.testTag("habits-row-kind-${r.id}"), raised = true) { onSheet(r.id, HabitSheet.KIND) }
                    NotifyChoiceRowView(HabitSettingChoiceRules.listRow(r), Modifier.testTag("habits-row-list-${r.id}"), raised = true) { onSheet(r.id, HabitSheet.LIST) }
                    // Goals with habits, step 2: a habit may run until a day or its goal's number, then finish by itself.
                    NotifyChoiceRowView(HabitUntilRules.row(r), Modifier.testTag("habits-row-until-${r.id}"), raised = true) { onSheet(r.id, HabitSheet.UNTIL) }
                    val asking = removing == r.id
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                        SmallPill(
                            if (asking) "Tap again" else "Remove habit", if (asking) habitInk(HabitBoardRules.LINK_IS_GOLD) else Meka.colors.textSecondary,
                            if (asking) "Tap again to remove ${r.name} and its days" else "Remove ${r.name}", Modifier.testTag("habits-row-remove-${r.id}"),
                        ) { onRemove(r) }
                        // What the second tap takes, beside the pill (the name can be long, a pill never wraps); it fades in and out.
                        Crossfade(asking, Modifier.weight(1f), MekaMotion.appear(Meka.reducedMotion), label = "habit-remove-ask") { ask ->
                            if (ask) Text("Removes ${r.name} and its days", style = MekaType.caption, color = Meka.colors.textSecondary)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Slice 3: a habit's four weeks, Monday to Sunday under M T W T F S S: a green square done (kept off, for Avoid), red
 * missed, grey not marked, faint before it was added or still to come; today outlined. Then "Done 18 of the last 28
 * days · 2 missed" and "Best run 12 days".
 */
@Composable
private fun HistoryGrid(h: HabitHistory, avoid: Boolean, modifier: Modifier) {
    if (h.weeks.isEmpty()) return
    val green = Meka.colors.success
    val red = Meka.colors.critical
    Column(modifier.fillMaxWidth().padding(vertical = MekaSpace.xxs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
        // A19: the two lines share a row while both fit whole; else "Best run" drops under the done line, which then
        // never wraps early beside it ("Done 7 of 7 days since you / added it").
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(h.doneLine, style = MekaType.caption, color = Meka.colors.textPrimary, modifier = Modifier.testTag("habits-history-done"))
            h.bestLine?.let { Text(it, style = MekaType.caption, color = Meka.colors.textSecondary) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
            HabitBoardRules.HISTORY_HEADS.forEach { d ->
                Text(d, style = MekaType.micro, color = Meka.colors.textTertiary, modifier = Modifier.width(22.dp))
            }
        }
        h.weeks.forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                week.forEach { c ->
                    val fill = when (c.mark) {
                        HabitMark.DONE -> green.copy(alpha = 0.7f)
                        HabitMark.MISSED -> red.copy(alpha = 0.7f)
                        HabitMark.CLEAR -> os.meka.android.designsystem.LightInk.emptyMark(Meka.colors, Meka.theme.isDark)
                        null -> Meka.colors.surfaceRaised.copy(alpha = 0.35f)
                    }
                    Box(
                        Modifier.size(22.dp).clip(RoundedCornerShape(5.dp)).background(fill)
                            .let { if (c.isToday) it.border(1.dp, habitInk(HabitBoardRules.BAR_IS_GOLD), RoundedCornerShape(5.dp)) else it }
                            .semantics { contentDescription = c.label },
                    )
                }
            }
        }
    }
}

@Composable
private fun HabitRow(r: HabitBoardRow, onOpen: () -> Unit, onMark: () -> Unit) {
    val reduced = Meka.reducedMotion
    val green = Meka.colors.success
    val red = Meka.colors.critical
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
        HabitKindIcon(r.avoid)
        Spacer(Modifier.width(MekaSpace.m))
        Column(
            Modifier.weight(1f).clip(RoundedCornerShape(MekaRadius.s)).clickable(role = Role.Button, onClick = onOpen)
                .semantics(mergeDescendants = true) { contentDescription = "${r.name}, ${r.meta}" }
                .padding(vertical = MekaSpace.xs).testTag("habits-row-${r.id}"),
            verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
        ) {
            Text(r.name, style = MekaType.taskTitle, color = Meka.colors.textPrimary)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(r.meta, style = MekaType.micro, color = Meka.colors.textSecondary)
                Spacer(Modifier.width(MekaSpace.xs))
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { // rhythm: ok, the mockup's 3 px gap between the week's dots
                    r.week.forEachIndexed { i, m ->
                        val c = when (m) { HabitMark.DONE -> green; HabitMark.MISSED -> red; HabitMark.CLEAR -> os.meka.android.designsystem.LightInk.emptyDot(Meka.colors, Meka.theme.isDark) } // A14 (2026-12-06): seen in Light
                        // A19 (walk-through 2026-11-15): the picked day's ring sits outside the dot with a 1 dp gap (the
                        // mockup's outline-offset), so a day kept still shows its whole green dot; it was a border laid
                        // over the dot, which read as a grey dot and made a 7 day streak look like 6.
                        val ring = Meka.colors.textTertiary
                        Box(
                            Modifier.size(6.dp)
                                .let { mod ->
                                    if (i != r.selectedIndex) mod else mod.drawBehind {
                                        drawCircle(ring, radius = size.minDimension / 2 + 1.5.dp.toPx(), style = Stroke(1.dp.toPx()))
                                    }
                                }
                                .clip(CircleShape).background(c)
                                .testTag("habits-dot-${r.id}-$i"),
                        )
                    }
                }
            }
        }
        MarkCircle(r.mark, r.markLabel, reduced, onMark, Modifier.testTag("habits-mark-${r.id}"))
    }
}

/**
 * Do: a target (a ring round a dot) on green; Avoid: a barred circle on red. 36 dp, rounded. Walk-through 2026-12-20
 * A14 (g06 9): Do was a green "+", which read as an add button; no tile draws a plus ([HabitBoardRules.kindGlyph]).
 */
@Composable
internal fun HabitKindIcon(avoid: Boolean) {
    val ink = if (avoid) Meka.colors.critical else Meka.colors.success
    val glyph = HabitBoardRules.kindGlyph(avoid)
    Box(Modifier.size(36.dp).clip(RoundedCornerShape(MekaRadius.s)).background(ink.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(16.dp).testTag("habits-kind-${glyph.name.lowercase()}")) {
            val w = 2.dp.toPx()
            val s = size.minDimension
            when (glyph) {
                HabitBoardRules.KindGlyph.BARRED -> {
                    drawCircle(ink, radius = s * 0.4f, style = Stroke(w))
                    drawLine(ink, Offset(s * 0.22f, s * 0.22f), Offset(s * 0.78f, s * 0.78f), w, StrokeCap.Round)
                }
                HabitBoardRules.KindGlyph.TARGET -> {
                    drawCircle(ink, radius = s * 0.4f, style = Stroke(w))
                    drawCircle(ink, radius = s * 0.14f)
                }
            }
        }
    }
}

/** The one 44 dp circle: a grey outline when clear, a green tick when done, a red cross when missed. */
@Composable
private fun MarkCircle(mark: HabitMark, label: String, reduced: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val green = Meka.colors.success
    val red = Meka.colors.critical
    val pop = remember { Animatable(1f) }
    var seen by remember { mutableStateOf(mark) }
    LaunchedEffect(mark) {
        if (mark != seen && mark != HabitMark.CLEAR && !reduced) {
            pop.snapTo(0.7f); pop.animateTo(1f, MekaMotion.complete(false))
        }
        seen = mark
    }
    val fill by animateColorAsState(
        when (mark) { HabitMark.DONE -> green.copy(alpha = 0.2f); HabitMark.MISSED -> red.copy(alpha = 0.2f); HabitMark.CLEAR -> Color.Transparent },
        MekaMotion.appear(reduced), label = "habit-mark-fill",
    )
    Box(
        // Walk-through 2026-12-01 A21: the 44 dp circle sits in a whole 48 × 48 tap (it was 44 wide).
        modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label }.minTouchSquare(),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(44.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }.clip(CircleShape).background(fill)
                // Walk-through 2026-12-06 A15: a clear circle is ringed in the grey, not gold beside + Add.
                .let { if (mark == HabitMark.CLEAR) it.border(1.5.dp, if (HabitBoardRules.RING_IS_GOLD) Meka.colors.accent else Meka.colors.textSecondary, CircleShape) else it }
                .semantics { litGold = mark == HabitMark.CLEAR && HabitBoardRules.RING_IS_GOLD },
            contentAlignment = Alignment.Center,
        ) {
            Crossfade(mark, animationSpec = MekaMotion.appear(reduced), label = "habit-mark") { m ->
                Canvas(Modifier.size(18.dp)) {
                    val w = 2.6.dp.toPx()
                    val s = size.minDimension
                    when (m) {
                        HabitMark.DONE -> {
                            drawLine(green, Offset(s * 0.2f, s * 0.52f), Offset(s * 0.42f, s * 0.72f), w, StrokeCap.Round)
                            drawLine(green, Offset(s * 0.42f, s * 0.72f), Offset(s * 0.8f, s * 0.3f), w, StrokeCap.Round)
                        }
                        HabitMark.MISSED -> {
                            drawLine(red, Offset(s * 0.25f, s * 0.25f), Offset(s * 0.75f, s * 0.75f), w, StrokeCap.Round)
                            drawLine(red, Offset(s * 0.75f, s * 0.25f), Offset(s * 0.25f, s * 0.75f), w, StrokeCap.Round)
                        }
                        HabitMark.CLEAR -> Unit
                    }
                }
            }
        }
    }
}

/** Walk-through 2026-12-06 A15: a Habits mark that is gold only if its rule says so ([HabitBoardRules.gold]); else the strong ink. */
@Composable
private fun habitInk(gold: Boolean) = if (gold) Meka.colors.accent else Meka.colors.textPrimary
