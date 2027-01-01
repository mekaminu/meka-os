@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package os.meka.android.today

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.style.TextOverflow
import os.meka.android.designsystem.UndoPill
import os.meka.android.designsystem.wordsTap
import os.meka.android.designsystem.DotListText
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import os.meka.android.designsystem.CountUpText
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.minTouchInPlace
import androidx.compose.foundation.layout.wrapContentHeight
import os.meka.android.designsystem.lightCardEdge
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.core.domain.DailyReceipt
import os.meka.core.domain.DoneRow
import os.meka.core.domain.AlertHoldRules
import os.meka.core.domain.Feeling
import os.meka.core.domain.FeelingOffer
import os.meka.core.domain.FeelingRules
import os.meka.core.domain.FeelingChoiceRules
import os.meka.core.domain.ShutdownCardChoiceRules
import os.meka.core.domain.ShutdownMove
import os.meka.core.domain.ShutdownMoveChoiceRules
import os.meka.android.notify.NotifyChoiceRowView
import os.meka.android.notify.NotifyChoiceSaidRow
import os.meka.android.notify.NotifyChoiceSheetView
import os.meka.core.domain.InstantTaskRules
import os.meka.core.domain.LoneWordGlue
import os.meka.android.designsystem.EasedText
import os.meka.core.domain.ShutdownItem
import os.meka.core.domain.ShutdownRules
import os.meka.core.domain.ShutdownView
import os.meka.core.domain.SomedayKind
import os.meka.core.domain.TaskMove
import os.meka.core.domain.TomorrowRow
import os.meka.core.facade.MekaCore
import os.meka.android.shell.SharedMotion
import os.meka.android.designsystem.sharedTitleInPane

/** How long the "Day shut down" check stays before the pane drops away. */
private const val SHUT_DOWN_HOLD_MS = 700L

/**
 * Evening shutdown (build plan M1): what got done, what's left from today (tick it, carry it to tomorrow, skip a
 * repeating one, or send a one-off to Someday) and tomorrow at a glance, then "Shut down". Synced with the Mac.
 *
 * Motion: sections stagger in; a tick completes like a task (ring, check, light haptic) and the row leaves; carried
 * rows leave the list and land in Tomorrow (rows glide into place); Shut down pops a check with a light haptic and
 * the pane drops away. Reduced motion: cross-fades only.
 */
@Composable
fun ShutdownPane(core: MekaCore, onClose: () -> Unit, closeLabel: String = os.meka.core.domain.BedsideBackRules.OVER_APP) {
    val coreView by core.shutdownView.collectAsState()
    // Taps feel instant (InstantTaskRules): a tick, Tomorrow, Skip, Someday or Move the rest shows in the same frame.
    val taps by TaskTaps.taps.collectAsState()
    val v = remember(coreView, taps) { InstantTaskRules.shutdown(coreView, taps) }
    var failed by remember { mutableStateOf<String?>(null) }
    val onFail: (String) -> Unit = { failed = it }
    val scope = rememberCoroutineScope()
    val haptics = rememberMekaHaptics()
    var closing by remember { mutableStateOf(false) }
    var said by remember { mutableStateOf<String?>(null) }
    var doneOpen by remember { mutableStateOf(false) }
    // Ticks reuse Today's complete button, which plays the ring and haptic before calling back.
    val tick: (String) -> Unit = { id -> failed = null; TaskTaps.move(scope, id, TaskMove.DONE, onFail) { core.complete(id) } }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = MekaSpace.gutter, vertical = MekaSpace.l),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        item(key = "close") {
            // "Close" over the app, "‹ Clock" over the bedside clock (BedsideBackRules, A22).
            // Walk-through 2026-12-06 A15: Shut down is the page's one gold; Close reads in the page's ink.
            Text(closeLabel, style = MekaType.itemMeta, color = shutLinkInk(),
                modifier = Modifier.clickable(role = Role.Button) { onClose() }.minTouch().semantics { shutdownGoldInk = ShutdownRules.LINK_IS_GOLD })
        }
        item(key = "title") {
            Column(Modifier.padding(bottom = MekaSpace.l).appear(rememberAppearance(0))) {
                // The title arrives from the shutdown card in Today (Four tabs, slice 3).
                Text("Shut down the day", style = MekaType.greeting, color = Meka.colors.textPrimary,
                    modifier = Modifier.sharedTitleInPane(SharedMotion.paneKey(SharedMotion.SHUTDOWN)))
                if (v.doneCount > 0) {
                    CountUpText(v.doneCount, MekaType.itemMeta, Meka.colors.textSecondary, Modifier.padding(top = MekaSpace.xxs)) { "$it done today" }
                } else {
                    // Found and fixing week 6, A20 (g3b 12): "Nothing ticked off today · some days / are like that" broke
                    // inside its second part; laid at its dot, each part is whole and the dot drops at the break.
                    DotListText(v.doneCountLine, style = MekaType.itemMeta, color = Meka.colors.textSecondary,
                        modifier = Modifier.padding(top = MekaSpace.xxs), glue = LoneWordGlue::partHeld)
                }
            }
        }

        // Done for the day: what got done today, newest first, each with a small check and when it was ticked.
        // Walk-through 2026-11-22, A17 (g3b 10): Done today, Left from today and Tomorrow are each a card ([ShutCard]),
        // not bare text on the page; a card glides to its new height as rows leave or arrive.
        if (v.done.isNotEmpty()) {
            item(key = "done") {
                ShutCard(Modifier.animateItem().appear(rememberAppearance(1))) {
                    SectionLabel("Done today")
                    // Walk-through 2026-12-01, A3: five rows, then See all (a link, not a grey "+ 1 more"); the rest
                    // rise in under them as the card glides taller.
                    ShutdownRules.doneShown(v.done, doneOpen).forEach { r -> key("d-" + r.id) { DoneLine(r, Modifier) } }
                    v.doneMore?.takeIf { !doneOpen }?.let { more ->
                        Text(more, style = MekaType.itemMeta, color = shutLinkInk(),
                            modifier = Modifier.clickable(role = Role.Button) { haptics.light(); doneOpen = true }
                                .minTouch().testTag(SHUTDOWN_DONE_ALL_TAG).semantics { shutdownGoldInk = ShutdownRules.LINK_IS_GOLD })
                    }
                }
            }
        }

        item(key = "left") {
            ShutCard(Modifier.animateItem().appear(rememberAppearance(1))) {
                SectionLabel("Left from today")
                // A move whose write failed: the task is back, and this says why (fades in like any new line).
                failed?.let { line -> Text(LoneWordGlue.kept(line), style = MekaType.itemMeta, color = Meka.colors.critical) }
                if (v.left.isEmpty()) Text("Nothing left from today.", style = MekaType.itemMeta, color = Meka.colors.textTertiary)
                v.left.forEach { item ->
                    key("l-" + item.task.id) {
                        LeftRow(
                            item, tick,
                            move = { m ->
                                haptics.tick(); failed = null
                                when (m) {
                                    ShutdownMove.TOMORROW -> TaskTaps.move(scope, item.task.id, TaskMove.TOMORROW, onFail) { core.carryOver(item.task.id) }
                                    ShutdownMove.SKIP -> TaskTaps.move(scope, item.task.id, TaskMove.SKIP, onFail) { core.skipOccurrence(item.task.id) }
                                    ShutdownMove.SOMEDAY -> TaskTaps.move(scope, item.task.id, TaskMove.SOMEDAY, onFail) { core.moveToSomeday(item.task.id, SomedayKind.IDEA) }
                                }
                            },
                            modifier = Modifier,
                        )
                    }
                }
                if (v.left.size > 1) {
                    ShutdownButton("Move the rest to tomorrow", filled = false, Modifier.padding(top = MekaSpace.xs), outlined = true) {
                        haptics.tick(); failed = null; TaskTaps.carryAll(scope, v, onFail) { core.carryAllToTomorrow() }
                    }
                }
            }
        }

        // Week board, item (11): how he feels; Tired or Stretched offers to lighten tomorrow (his tap, with Undo).
        item(key = "feeling") {
            FeelingSection(core, Modifier.padding(top = MekaSpace.xs).animateItem().appear(rememberAppearance(2)))
        }

        item(key = "tomorrow") {
            ShutCard(Modifier.animateItem().appear(rememberAppearance(2))) {
                TomorrowHeader(v, Modifier)
                v.tomorrow.rows.forEach { r -> key("r-" + r.id) { TomorrowLine(r, Modifier, mark = ShutdownRules.workMark(v.tomorrow, r)) } }
            }
        }

        // The smart wake alarm (Alarms, slice 1): confirm MEKA's suggestion or set your own.
        item(key = "wake") {
            WakeSection(core, Modifier.animateItem().appear(rememberAppearance(3)), under = v.tomorrow, carded = true)
        }

        // On this day (Screenshots and photos, slice 4): a photo from this date in past years, picked on the phone.
        // Never in work hours: only once the evening has started (work's end, else 20:00).
        if (v.evening) item(key = "on-this-day") {
            OnThisDaySection(Modifier.animateItem().appear(rememberAppearance(3)))
        }

        item(key = "shut") {
            Column(Modifier.padding(top = MekaSpace.l).animateItem().appear(rememberAppearance(4)), horizontalAlignment = Alignment.CenterHorizontally) {
                ShutDownCheck(visible = closing || v.doneToday, line = v.doneLine ?: "Day shut down")
                // Only under the check: before it shows, the button follows the section above (slice 48: no empty band).
                if (closing || v.doneToday) Spacer(Modifier.height(MekaSpace.m))
                if (!v.doneToday && !closing) {
                    ShutdownButton(ShutdownRules.SHUT_DOWN, filled = ShutdownRules.gold(ShutdownRules.SHUT_DOWN, v.doneToday)) {
                        closing = true
                        haptics.light()
                        scope.launch {
                            runCatching { core.shutDown() }
                            delay(SHUT_DOWN_HOLD_MS)
                            onClose()
                        }
                    }
                } else {
                    ShutdownButton("Done", filled = false) { onClose() }
                }
            }
        }

        // Done for the day, completeness: the evening card's switch (synced), and what the last tap did.
        item(key = "card-switch") {
            CardSwitch(v, said, Modifier.padding(top = MekaSpace.l).animateItem().appear(rememberAppearance(4))) { on ->
                haptics.tick()
                scope.launch { said = runCatching { core.setShutdownCard(on) }.getOrNull() }
            }
        }
    }
}

/**
 * Walk-through week 5, A17: the evening card is an "Evening card" · "On" › row opening an On · Off sheet, each saying
 * what it does, not a grey line with a Turn off pill. "Not on annual leave days" sits inside it on leave, and what
 * the last choice did takes its place (cross-fades).
 */
@Composable
private fun CardSwitch(v: ShutdownView, said: String?, modifier: Modifier, onSet: (Boolean) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    // Found and fixing week 8, A13: the line sits inside the row's card, not loose under it.
    NotifyChoiceSaidRow(ShutdownCardChoiceRules.row(v.cardOff), said ?: ShutdownCardChoiceRules.under(v.cardOff, v.onLeave),
        modifier.testTag(SHUTDOWN_CARD_ROW_TAG)) { open = true }
    if (open) NotifyChoiceSheetView(
        ShutdownCardChoiceRules.sheet(v.cardOff),
        onChoose = { name -> ShutdownCardChoiceRules.named(v.cardOff, name)?.let(onSet) },
        onClose = { open = false },
    )
}

/** The tag the screen tests find the evening card's row by. */
internal const val SHUTDOWN_CARD_ROW_TAG = "shutdown-card-row"

/** Done today's See all, for the screen test. */
const val SHUTDOWN_DONE_ALL_TAG = "shutdown-done-all"

/** The tag on each of Shut down's cards (Done today, Left from today, Tomorrow, the wake alarm), for the screen test. */
internal const val SHUTDOWN_SECTION_CARD_TAG = "shutdown-section-card"

/** Words inside a Shut down card start this far in from its edge, as Week ahead's and Lists' cards. */
internal val SHUT_CARD_INSET = MekaSpace.m

/**
 * Walk-through 2026-11-22, A17 (g3b 10): a Shut down card, as Week ahead's are: the surface, the large radius, the
 * Light edge, the words [SHUT_CARD_INSET] in. Its height glides as rows leave or arrive (reduced motion: it snaps).
 */
@Composable
internal fun ShutCard(modifier: Modifier, tag: String = SHUTDOWN_SECTION_CARD_TAG, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(MekaRadius.l)
    Column(
        modifier.fillMaxWidth().clip(shape).lightCardEdge(shape).background(Meka.colors.surface)
            .animateContentSize(MekaMotion.expand(Meka.reducedMotion)).testTag(tag)
            .padding(horizontal = SHUT_CARD_INSET, vertical = MekaSpace.m),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
    ) { content() }
}

@Composable
private fun LeftRow(
    item: ShutdownItem,
    tick: (String) -> Unit,
    move: (ShutdownMove) -> Unit,
    modifier: Modifier,
) {
    val t = item.task
    // Walk-through week 5, A17: one "Move ›" on the row opening its sheet, not an open Tomorrow · Skip · Someday chip
    // row under every task. The sheet lists only the moves this task can make, each saying what it does.
    var choosing by rememberSaveable(t.id) { mutableStateOf(false) }
    Row(modifier.fillMaxWidth().padding(vertical = MekaSpace.xs), verticalAlignment = Alignment.Top) {
        CompleteButton(t.id, t.title, tick, inPlace = true)
        Spacer(Modifier.width(MekaSpace.m))
        Column(Modifier.weight(1f).padding(top = MekaSpace.xs)) {
            // Quality gate slice 48: task rows use the regular body weight (Fold review 2026-10-08).
            // Walk-through 2026-12-01, A20: "Ring the school about the / trip" wrapped freely; laid for its width, no
            // word is left alone and no held word breaks it early.
            EasedText(t.title, style = MekaType.body, color = Meka.colors.textPrimary)
            item.line?.let { Text(LoneWordGlue.kept(it), style = MekaType.itemMeta, color = if (item.overdue) Meka.colors.critical else Meka.colors.textSecondary) }
        }
        Spacer(Modifier.width(MekaSpace.xs))
        // Found and fixing week 9, A10 (g10 13): Move › stood in a 48 dp row, leaving a ~42 dp band under a one-line
        // title. It keeps its words' height, level with the title (the same 8 dp over it), and its 48 dp tap bleeds
        // over and under it (ShutdownRules.MOVE_TAP_BLEEDS), so the card ends just under its last task.
        val bleeds = ShutdownRules.MOVE_TAP_BLEEDS
        Row(
            Modifier.then(if (bleeds) Modifier.padding(top = MekaSpace.xs).minTouchInPlace() else Modifier)
                .clip(RoundedCornerShape(MekaRadius.pill))
                .clickable(role = Role.Button) { choosing = true }
                .semantics(mergeDescendants = true) { contentDescription = ShutdownMoveChoiceRules.spoken(item) }
                .testTag(SHUTDOWN_MOVE_TAG)
                .then(if (bleeds) Modifier.wrapContentHeight() else Modifier.minTouch())
                .padding(horizontal = MekaSpace.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
        ) {
            Text(ShutdownMoveChoiceRules.MOVE, style = MekaType.itemMeta, color = Meka.colors.textSecondary, maxLines = 1)
            Text("›", style = MekaType.body, color = Meka.colors.textTertiary)
        }
    }
    if (choosing) NotifyChoiceSheetView(
        ShutdownMoveChoiceRules.sheet(item),
        onChoose = { name -> ShutdownMoveChoiceRules.named(item, name)?.let(move) },
        onClose = { choosing = false },
    )
}

/** The tag the screen tests find a left task's Move › by. */
internal const val SHUTDOWN_MOVE_TAG = "shutdown-move"

/**
 * Shut down's tomorrow block (walk-through 2026-11-22 A15, g3a 11): the label ("Tomorrow · Thu 22 Oct") and the counts on
 * one row, then the day's facts in the same card as the Tomorrow sheet ([TomorrowFactsCard]). It was four tight lines in
 * four type sizes with no gaps ("Starts at 07:00 · … / Work … / Due tomorrow · … / 1 event · 2 tasks").
 */
@Composable
internal fun TomorrowHeader(v: ShutdownView, modifier: Modifier, titled: Boolean = false) {
    val p = v.tomorrow
    val reduced = Meka.reducedMotion
    val h = ShutdownRules.heading(p, titled)
    Column(modifier.fillMaxWidth().padding(bottom = MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        // Found and fixing week 6, A20 (g3b 4): on the cover "TOMORROW · THU 22 / OCT" split the date and "No events or
        // tasks yet" ran right up against "22". The label is held whole and the counts sit at the row's end a gap away;
        // when both don't fit, the counts go under the label.
        FlowRow(
            Modifier.fillMaxWidth().testTag("shutdown-tomorrow-head"),
            horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs, Alignment.Start),
            verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
        ) {
            SectionLabel(ShutdownRules.labelHeld(h.label), Modifier.weight(1f, fill = true).align(Alignment.CenterVertically))
            // The counts roll over to their new value as items are carried in.
            AnimatedContent(
                targetState = h.counts,
                transitionSpec = { fadeIn(MekaMotion.appear(reduced)) togetherWith fadeOut(MekaMotion.appear(reduced)) },
                label = "tomorrow-summary",
                modifier = Modifier.align(Alignment.CenterVertically),
            ) { s -> if (s != null) Text(LoneWordGlue.kept(s), style = MekaType.itemMeta, color = Meka.colors.textSecondary, maxLines = 1) }
        }
        TomorrowFactsCard(ShutdownRules.shutdownFacts(p))
    }
}

/** Tomorrow's time column: "09:30" in itemMeta with a little air (was 92 dp, which pushed titles far right). */
internal val TOMORROW_TIME_WIDTH = 64.dp

/** Week 10 A3 (g12 2): the small hollow ring marking one of tomorrow's rows as an open task, for the screen test. */
const val TOMORROW_OPEN_RING_TAG = "tomorrow-open-ring"

/** The tag the screen tests find a tomorrow row's "During work" mark by (week 10, A8). */
const val TOMORROW_WORK_MARK_TAG = "tomorrow-work-mark"
private val TOMORROW_RING = 10.dp
private val TOMORROW_RING_TOP = 6.dp

@Composable
internal fun TomorrowLine(r: TomorrowRow, modifier: Modifier, mark: String? = null) {
    Row(modifier.fillMaxWidth().padding(vertical = MekaSpace.xs), verticalAlignment = Alignment.Top) {
        // Quality gate slice 48: a time column just wide enough for "09:30", and titles in the regular body weight.
        Row(Modifier.width(TOMORROW_TIME_WIDTH), verticalAlignment = Alignment.Top) {
            Text(r.time ?: "", style = MekaType.itemMeta, color = Meka.colors.textSecondary, modifier = Modifier.weight(1f))
            // Found and fixing week 10, A3 (g12 2): tomorrow's tasks were drawn in the done rows' grey, so open tasks
            // looked finished. A task is open: its title is in the strong ink like an event's, with a small hollow ring
            // (an open tick, not one to tap here) at the end of the time column marking it as a task.
            if (!r.isEvent) Box(
                Modifier.padding(top = TOMORROW_RING_TOP, end = MekaSpace.xs).size(TOMORROW_RING)
                    .border(1.5.dp, Meka.colors.textSecondary, CircleShape).testTag(TOMORROW_OPEN_RING_TAG),
            )
        }
        Column(Modifier.weight(1f)) {
            EasedText(r.title, style = MekaType.body, color = Meka.colors.textPrimary)
            // Found and fixing week 10, A8 (g11 6): a task set inside tomorrow's work hours says so, in the clash colour.
            mark?.let { Text(it, style = MekaType.caption, color = Meka.colors.calendar3, modifier = Modifier.testTag(TOMORROW_WORK_MARK_TAG)) }
            r.detail?.let { Text(LoneWordGlue.kept(it), style = MekaType.caption, color = Meka.colors.textTertiary) }
        }
    }
}

/** One thing done today: a small filled check, the title (calm, like an event) and when it was ticked. */
@Composable
private fun DoneLine(r: DoneRow, modifier: Modifier) {
    Row(modifier.fillMaxWidth().padding(vertical = MekaSpace.xs), verticalAlignment = Alignment.CenterVertically) {
        // Walk-through 2026-12-06 A15: a quiet check, not a gold one beside Shut down.
        Text("✓", style = MekaType.captionStrong, color = Meka.colors.textSecondary)
        Spacer(Modifier.width(MekaSpace.xs))
        Text(r.title, style = MekaType.body, color = Meka.colors.textSecondary,
            maxLines = ShutdownRules.DONE_TITLE_LINES, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(MekaSpace.xs))
        Text(r.time, style = MekaType.caption, color = Meka.colors.textTertiary)
    }
}

/** The check that pops when the day is shut down (reduced motion: fades in). */
@Composable
private fun ShutDownCheck(visible: Boolean, line: String) {
    val reduced = Meka.reducedMotion
    AnimatedVisibility(
        visible = visible,
        enter = if (reduced) fadeIn(MekaMotion.appear(true))
        else scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium), initialScale = 0.6f) +
            fadeIn(MekaMotion.appear(false)),
        exit = fadeOut(MekaMotion.appear(reduced)),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            // Walk-through 2026-12-20 A14 (g10 12): a round badge, as tall as it is wide, not a squashed gold oval.
            Box(
                Modifier.testTag(SHUTDOWN_CHECK_TAG).size(SHUTDOWN_CHECK_SIZE).clip(CircleShape).background(Meka.colors.accent),
                contentAlignment = Alignment.Center,
            ) {
                Text("✓", style = MekaType.upNextTitle, color = Meka.colors.onAccent) // type: ok (a glyph)
            }
            Text(LoneWordGlue.kept(line), style = MekaType.itemMeta, color = Meka.colors.textSecondary, modifier = Modifier.padding(top = MekaSpace.xs))
        }
    }
}

@Composable
internal fun ShutdownChip(label: String, onClick: () -> Unit) {
    Text(
        label, style = MekaType.caption, color = Meka.colors.textPrimary, maxLines = 1,
        // Quality gate slice 47: the chip answers a 48 dp touch; the pill itself stays its drawn size.
        modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill)).clickable(role = Role.Button) { onClick() }.minTouch()
            .clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.surfaceRaised)
            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
    )
}

/** Walk-through 2026-12-01 A16: whether a Shut down button is drawn filled gold, for the screen tests. */
internal val ShutdownGoldKey = SemanticsPropertyKey<Boolean>("ShutdownGold")
internal var SemanticsPropertyReceiver.shutdownGold by ShutdownGoldKey

/**
 * Walk-through 2026-12-06 A15: whether a control on Shut down is drawn in gold in any way (fill, outline or words), for
 * the screen tests; only Shut down itself may be.
 */
internal val ShutdownGoldInkKey = SemanticsPropertyKey<Boolean>("ShutdownGoldInk")
internal var SemanticsPropertyReceiver.shutdownGoldInk by ShutdownGoldInkKey

/** A link on Shut down (Close, See all, Undo, Resume): the page's ink ([ShutdownRules.LINK_IS_GOLD]). */
@Composable
internal fun shutLinkInk() = if (ShutdownRules.LINK_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary

/** An outlined control on Shut down: its border and words ([ShutdownRules.OUTLINE_IS_GOLD]), the hairline and strong ink. */
@Composable
internal fun shutOutline() = if (ShutdownRules.OUTLINE_IS_GOLD) Meka.colors.accent else Meka.colors.hairline

@Composable
internal fun shutOutlineWords() = if (ShutdownRules.OUTLINE_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary

/**
 * Walk-through 2026-12-01 A16 / 2026-12-06 A15: filled gold only for the page's one gold button ([ShutdownRules.gold],
 * Shut down); Move the rest to tomorrow is outlined in the hairline with its words in the strong ink, and Done after the
 * day is shut down is strong words on the raised fill. Nothing but Shut down is gold.
 */
@Composable
private fun ShutdownButton(label: String, filled: Boolean, modifier: Modifier = Modifier, outlined: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(MekaRadius.pill)
    Text(
        label, style = MekaType.itemTitle, color = if (filled) Meka.colors.onAccent else shutOutlineWords(), // type: ok (a button's label; buttons are slice 4)
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth().clip(shape)
            .background(if (filled) Meka.colors.accent else if (outlined) Meka.colors.surface else Meka.colors.surfaceRaised)
            .then(if (outlined && !filled) Modifier.border(1.dp, shutOutline(), shape) else Modifier)
            .clickable(role = Role.Button) { onClick() }
            .semantics { shutdownGold = filled; shutdownGoldInk = filled || ShutdownRules.OUTLINE_IS_GOLD }
            .padding(horizontal = MekaSpace.l, vertical = MekaSpace.m),
    )
}

/** Walk-through 2026-12-01 A16 / 2026-12-06 A15: an offer on Shut down (Lighten tomorrow) outlined in the hairline, never gold. */
@Composable
internal fun OutlinedQuietChip(label: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(MekaRadius.pill)
    Text(
        label, style = MekaType.caption, color = shutOutlineWords(), maxLines = 1,
        modifier = Modifier.clip(shape).clickable(role = Role.Button) { onClick() }.minTouch()
            .clip(shape).background(Meka.colors.surface).border(1.dp, shutOutline(), shape)
            .semantics { shutdownGold = false; shutdownGoldInk = ShutdownRules.OUTLINE_IS_GOLD }
            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
    )
}

/**
 * The evening card in Today: "Shut down the day" with what's left and tomorrow in one line. It rises in when the
 * evening starts (the list animates new items in) and goes once the day is shut down.
 */
@Composable
internal fun ShutdownCard(
    v: ShutdownView, onOpen: () -> Unit, modifier: Modifier = Modifier, titleModifier: Modifier = Modifier, onLater: (() -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.l)).background(Meka.colors.surfaceRaised)
            .clickable(role = Role.Button) { onOpen() }.padding(MekaSpace.l),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Shut down the day", style = MekaType.cardTitle, color = Meka.colors.textPrimary, modifier = titleModifier)
            Text(v.cardLine, style = MekaType.itemMeta, color = Meka.colors.textSecondary, modifier = Modifier.padding(top = MekaSpace.xxs))
        }
        // Done for the day, completeness: Later puts the card (and its heads-up) off an hour, never past 23:00.
        if (onLater != null && v.laterOffered) {
            Text(
                ShutdownRules.LATER_LABEL, style = MekaType.itemMeta, color = Meka.colors.accent,
                modifier = Modifier.padding(start = MekaSpace.m).clip(RoundedCornerShape(MekaRadius.pill))
                    .clickable(role = Role.Button) { onLater() }.minTouch().padding(horizontal = MekaSpace.xs),
            )
        }
    }
}

/**
 * Tomorrow at a glance in Today once the evening starts and the shutdown card isn't showing: the quiet "Day shut down
 * at 18:42" line (if done) over "Tomorrow: first thing 09:00 Standup · 3 events". The glance cross-fades as tomorrow
 * changes (both with and without reduced motion: it is only ever a fade). Tapping opens the shutdown pane.
 */
@Composable
internal fun TomorrowGlance(doneLine: String?, glance: String?, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val reduced = Meka.reducedMotion
    Column(
        // Walk-through 2026-12-01 A21: a whole 48 dp tap even when only "Day shut down at …" shows, laid as before.
        modifier.fillMaxWidth().minTouchInPlace().clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button) { onOpen() }
            .wrapContentHeight(Alignment.CenterVertically)
            .padding(vertical = MekaSpace.xxs),
    ) {
        doneLine?.let { Text(it, style = MekaType.caption, color = Meka.colors.textTertiary) }
        if (glance != null) {
            AnimatedContent(
                targetState = glance,
                transitionSpec = { fadeIn(MekaMotion.appear(reduced)) togetherWith fadeOut(MekaMotion.appear(reduced)) },
                label = "tomorrow-glance",
            ) { g -> DotListText(g, style = MekaType.itemMeta, color = Meka.colors.textSecondary, maxLines = 2) }
        }
    }
}

/**
 * Daily receipt in Today's evening: "MEKA handled 12 things today" over its biggest parts ("5 reminders · 3 calls
 * stopped · 2 digests"), quiet like the glance, with the accent "Activity ›". The count cross-fades as it changes (only
 * ever a fade, so reduced motion is the same). Tapping opens Activity over Today.
 */
@Composable
internal fun DailyReceiptLine(r: DailyReceipt, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    // The Today rebuild, slice 2b-2b: one quiet grey line, "Navilife sorted 63 things for you today · Activity ›"
    // (mockup TodayNew.dc.html): no gold (it isn't something to act on), the detail is still heard; a new count fades in.
    val reduced = Meka.reducedMotion
    Row(
        // Walk-through 2026-12-01 A21: the grey line takes a whole 48 dp tap but keeps its height at Today's foot.
        modifier.fillMaxWidth().testTag(DAILY_RECEIPT_TAG).minTouchInPlace().wordsTap(onClickLabel = "Open Activity") { onOpen() }
            .clearAndSetSemantics { contentDescription = r.spoken; role = Role.Button },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedContent(
            targetState = r.sortedLine,
            transitionSpec = { fadeIn(MekaMotion.appear(reduced)) togetherWith fadeOut(MekaMotion.appear(reduced)) },
            label = "daily-receipt",
            modifier = Modifier.weight(1f, fill = false),
        ) { line ->
            Text(line, style = MekaType.caption, color = Meka.colors.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(" · Activity ›", style = MekaType.caption, color = Meka.colors.textTertiary, maxLines = 1)
    }
}

internal const val DAILY_RECEIPT_TAG = "today-receipt"
/** The round check that says the day is shut down (week 9, A14), for the screen tests. */
internal const val SHUTDOWN_CHECK_TAG = "shutdown-check"
internal val SHUTDOWN_CHECK_SIZE = 52.dp
internal const val SHUTDOWN_FEELING_ROW_TAG = "shutdown-feeling-row"
/** How are you feeling?'s offer, held line or what a tap did, in its card (week 8, A13), for the screen tests. */
internal const val SHUTDOWN_FEELING_CARD_TAG = "shutdown-feeling-card"

/**
 * "How are you feeling?" (Week board, item (11)): Good · Tired · Stretched, kept on this phone only for a week. Tired
 * and Stretched offer to lighten tomorrow (two tasks to lighter days, one Undo) and Stretched names one that could wait
 * on Someday. Motion: the picked chip's fill cross-fades to the accent; the offer unfolds under the chips (reduced
 * motion: fades only); what a tap did replaces it with Undo.
 */
@Composable
private fun FeelingSection(core: MekaCore, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val haptics = rememberMekaHaptics()
    val reduced = Meka.reducedMotion
    var picked by remember { mutableStateOf<Feeling?>(null) }
    var offer by remember { mutableStateOf<FeelingOffer?>(null) }
    var did by remember { mutableStateOf<String?>(null) }
    var undo by remember { mutableStateOf<(suspend () -> Unit)?>(null) }
    // Part 2: while Stretched holds the alerts that can wait, the pane says so with Resume.
    var held by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        held = runCatching { core.alertHoldLine() }.getOrNull()
        val f = runCatching { core.feelingToday() }.getOrNull() ?: return@LaunchedEffect
        picked = f
        offer = runCatching { core.feelingOffer(f) }.getOrNull()
    }
    Column(modifier.fillMaxWidth()) {
        // Walk-through week 5, A17: a "How are you feeling?" · "Not said" row opening its sheet, not an open chip row;
        // each feeling in the sheet says what it offers for tomorrow. Nothing moves on a pick: the offer waits below.
        var choosing by rememberSaveable { mutableStateOf(false) }
        NotifyChoiceRowView(FeelingChoiceRules.row(picked), Modifier.testTag(SHUTDOWN_FEELING_ROW_TAG)) {
            haptics.tick(); choosing = true
        }
        if (choosing) NotifyChoiceSheetView(
            FeelingChoiceRules.sheet(picked),
            onChoose = { name ->
                FeelingChoiceRules.named(picked, name)?.let { f ->
                    picked = f; did = null; undo = null
                    scope.launch { offer = runCatching { core.setFeeling(f) }.getOrNull() }
                }
            },
            onClose = { choosing = false },
        )
        AnimatedVisibility(
            visible = offer != null && did == null,
            enter = if (reduced) fadeIn(MekaMotion.appear(true)) else fadeIn(MekaMotion.appear(false)) + expandVertically(),
            exit = if (reduced) fadeOut(MekaMotion.appear(true)) else fadeOut(MekaMotion.appear(false)) + shrinkVertically(),
        ) {
            val o = offer
            // Found and fixing week 8, A13: the offer, the held line and what a tap did are each a card like the page's
            // others, not loose words between them.
            if (o != null) ShutCard(Modifier.padding(top = MekaSpace.xs), SHUTDOWN_FEELING_CARD_TAG) {
                Text(LoneWordGlue.kept(o.line), style = MekaType.itemMeta, color = Meka.colors.textPrimary)
                o.holdLine?.let { Text(LoneWordGlue.kept(it), style = MekaType.itemMeta, color = Meka.colors.textSecondary) }
                Text(LoneWordGlue.kept(FeelingRules.pickedLine(o.feeling)), style = MekaType.caption, color = Meka.colors.textTertiary)
                Row(
                    Modifier.horizontalScroll(rememberScrollState()).padding(top = MekaSpace.xs),
                    horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs),
                ) {
                    o.lightenLabel?.let { label ->
                        OutlinedQuietChip(label) {
                            haptics.light()
                            scope.launch {
                                val line = runCatching { core.lightenTomorrow(o.feeling) }.getOrNull() ?: return@launch
                                did = line; undo = { core.undoLighten() }
                            }
                        }
                    }
                    val drop = o.drop
                    if (drop != null) o.dropLabel?.let { label ->
                        ShutdownChip(label) {
                            haptics.tick()
                            scope.launch {
                                val line = runCatching { core.somedayOnBoard(drop.taskId) }.getOrNull() ?: return@launch
                                did = line; undo = { core.undoBoardMove() }
                            }
                        }
                    }
                    o.holdLabel?.let { label ->
                        ShutdownChip(label) {
                            haptics.tick()
                            scope.launch {
                                val line = runCatching { core.holdAlerts() }.getOrNull() ?: return@launch
                                did = line; undo = { core.resumeAlerts() }
                            }
                        }
                    }
                    if (o.lightenLabel != null || o.drop != null || o.holdLabel != null) ShutdownChip(FeelingRules.LEAVE) { offer = null }
                }
            }
        }
        AnimatedVisibility(
            visible = held != null && did == null,
            enter = fadeIn(MekaMotion.appear(reduced)),
            exit = fadeOut(MekaMotion.appear(reduced)),
        ) {
            val line = held
            if (line != null) ShutCard(Modifier.padding(top = MekaSpace.xs), SHUTDOWN_FEELING_CARD_TAG) { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(LoneWordGlue.kept(line), style = MekaType.itemMeta, color = Meka.colors.textSecondary, modifier = Modifier.weight(1f))
                Text(
                    AlertHoldRules.RESUME, style = MekaType.itemMeta, color = shutLinkInk(),
                    modifier = Modifier.padding(start = MekaSpace.xs).clip(RoundedCornerShape(MekaRadius.pill))
                        .semantics { shutdownGoldInk = ShutdownRules.LINK_IS_GOLD }
                        .clickable(role = Role.Button) {
                            haptics.tick()
                            scope.launch {
                                runCatching { core.resumeAlerts() }
                                held = null
                                picked?.let { f -> offer = runCatching { core.feelingOffer(f) }.getOrNull() }
                            }
                        }.minTouch().padding(horizontal = MekaSpace.xs),
                )
            } }
        }
        AnimatedContent(
            targetState = did,
            transitionSpec = { fadeIn(MekaMotion.appear(reduced)) togetherWith fadeOut(MekaMotion.appear(reduced)) },
            label = "feeling-did",
        ) { line ->
            if (line != null) ShutCard(Modifier.padding(top = MekaSpace.xs), SHUTDOWN_FEELING_CARD_TAG) { Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(LoneWordGlue.kept(line), style = MekaType.itemMeta, color = Meka.colors.textSecondary, modifier = Modifier.weight(1f))
                undo?.let { u ->
                    UndoPill(Modifier.padding(start = MekaSpace.xs).semantics { shutdownGoldInk = ShutdownRules.LINK_IS_GOLD }, ink = shutLinkInk()) {
                        haptics.tick()
                        scope.launch {
                            runCatching { u() }
                            did = null; undo = null
                            picked?.let { f -> offer = runCatching { core.feelingOffer(f) }.getOrNull() }
                            held = runCatching { core.alertHoldLine() }.getOrNull()
                        }
                    }
                }
            } }
        }
    }
}
