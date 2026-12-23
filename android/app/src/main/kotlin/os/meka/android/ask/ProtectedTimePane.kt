package os.meka.android.ask

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.TouchPill
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.lightCardEdge
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.designsystem.sharedTitleInPane
import os.meka.android.lists.fold
import os.meka.android.lists.unfold
import os.meka.android.notify.NotifyChoiceRowView
import os.meka.android.notify.NotifyChoiceSaidRow
import os.meka.android.notify.NotifyChoiceSheetView
import os.meka.android.shell.MoreItem
import os.meka.android.shell.SharedMotion
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.ProtectedChoiceRules
import os.meka.core.domain.ProtectedPageRules
import os.meka.core.domain.ProtectedView
import os.meka.core.facade.MekaCore

/**
 * Ask → More → Protected time (protected time, slice 1): evenings from a chosen time (Off · 18:00 … 20:00) and
 * weekends with bank holidays (Open · Protected). Plan my day and Move to later never put a task into protected time;
 * habits, booked sessions and date night are left as they are. The line about today ("Today is protected · tasks wait
 * for Mon 12 Oct" / "Protected from 19:00 tonight") unfolds once something is protected.
 *
 * Motion: the pane springs up (MekaPane) with the row's title travelling in; the summary and today's line cross-fade;
 * the sections stagger in 40 ms apart; a chip's colour blends as it is chosen (tick haptic); today's line unfolds on
 * the expand spring. Reduced motion: cross-fades.
 *
 * Slice 3: WORK MAIL (Waits till morning · Shows as it comes) unfolds once something is protected, with "Held now ·
 * 2 business emails till tomorrow 07:00" cross-fading in while some wait.
 *
 * Slice 4: under today's line, "Open tonight, just this once" (or "… today" on a protected whole day) lifts today's
 * protected time just this once; it cross-fades to "Protect tonight again" as today's line says what changed (week 5 A8:
 * verbs, so the button never reads as a status opposite today's line). Tick haptic; reduced motion: cross-fades.
 *
 * Walk-through week 5, A17: no open chip rows. Evenings from, Weekends and bank holidays and Work mail are each one card
 * row saying what's chosen ("Evenings from" · "19:00") that opens a sheet of the choices with what each does, the
 * chosen one lit (Notifications' [NotifyChoiceSheetView]: rises over a fading scrim, a tick haptic on a choice, which
 * saves and closes it; reduced motion: a cross-fade).
 *
 * Quality gate slice 49 (before A17): the chips wrapped onto a second line instead of scrolling sideways (on the cover screen the
 * evening's From 19:30 and From 20:00 sat off the edge), each answers a 48 dp touch with its pill drawn as before, and
 * the pane's lines keep their last words and dots together ([LoneWordGlue]).
 *
 * Found and fixing, week 8, A15 ([ProtectedPageRules]): the two open paragraphs are behind the title's ⓘ (its words
 * unfold on the expand spring, tick haptic); today's line and its button are one card, the held mail's line sits in Work
 * mail's card, and only "Protect tonight again" is gold, its fill blending in as tonight is opened.
 *
 * Found and fixing, week 9, A10 (g18 5: 8 dp over today's card, 24 dp under it): one rhythm, set by
 * [ProtectedPageRules]. The list has no spacing of its own (a folded-away item would still take one), so each item
 * carries the gap above it: the summary, today's card and the first choice row sit 16 dp below what's above them, with
 * or without today's card; Weekends and Work mail 8 dp below the row above.
 */
@Composable
fun ProtectedTimePane(core: MekaCore, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val haptics = rememberMekaHaptics()
    val reduced = Meka.reducedMotion
    val v by core.protectedView.collectAsState()

    var infoOpen by rememberSaveable { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<Sheet?>(null) }

    fun setOpen(open: Boolean) {
        haptics.tick()
        scope.launch { runCatching { core.setProtectedOpenToday(open) } }
    }

    LazyColumn(
        Modifier.fillMaxSize().testTag("protected-pane"),
        contentPadding = PaddingValues(MekaSpace.gutter),
    ) {
        item(key = "close") {
            Text("Close", style = MekaType.itemMeta, color = if (ProtectedPageRules.CLOSE_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary,
                modifier = Modifier.clickable(role = Role.Button) { onClose() }.minTouch().semantics { litGold = ProtectedPageRules.CLOSE_IS_GOLD })
        }
        item(key = "title") {
            Column(Modifier.padding(top = MekaSpace.xs)) { LifePageHeader(
                ProtectedPageRules.TITLE, ProtectedPageRules.info(v), infoOpen,
                titleModifier = Modifier.sharedTitleInPane(SharedMotion.paneKey(MoreItem.PROTECTED)).appear(rememberAppearance(0)),
                onInfo = { haptics.tick(); infoOpen = !infoOpen }, onAdd = null,
            ) }
        }
        item(key = "summary") {
            Crossfade(v.summary, animationSpec = MekaMotion.appear(reduced), label = "protected-summary") { s ->
                Text(LoneWordGlue.kept(s), style = MekaType.body, color = Meka.colors.textSecondary, modifier = Modifier.padding(top = MekaSpace.xs).appear(rememberAppearance(1)))
            }
        }
        item(key = "today") {
            AnimatedVisibility(v.todayLine != null, enter = unfold(), exit = fold()) { TodayCard(v, Modifier.padding(top = GROUP_GAP)) { setOpen(!v.openToday) } }
        }
        // Walk-through week 5, A17: the evening, weekend and work-mail choices are rows opening a sheet, not chip rows.
        item(key = "evenings") {
            Column(Modifier.padding(top = GROUP_GAP).appear(rememberAppearance(2)), verticalArrangement = Arrangement.spacedBy(ROW_GAP)) {
                NotifyChoiceRowView(ProtectedChoiceRules.eveningsRow(v)) { sheet = Sheet.EVENINGS }
                NotifyChoiceRowView(ProtectedChoiceRules.weekendsRow(v)) { sheet = Sheet.WEEKENDS }
            }
        }
        item(key = "mail") {
            // Slice 3: work mail waits until morning (only while something is protected).
            AnimatedVisibility(v.on, enter = unfold(), exit = fold()) {
                // "Held now · …" sits in the row's card (week 8, A15); the card's height glides as it comes and goes.
                NotifyChoiceSaidRow(ProtectedChoiceRules.mailRow(v), v.mailLine, Modifier.padding(top = ROW_GAP)) { sheet = Sheet.MAIL }
            }
        }
    }

    sheet?.let { open ->
        val choices = when (open) {
            Sheet.EVENINGS -> ProtectedChoiceRules.eveningsSheet(v)
            Sheet.WEEKENDS -> ProtectedChoiceRules.weekendsSheet(v)
            Sheet.MAIL -> ProtectedChoiceRules.mailSheet(v)
        }
        NotifyChoiceSheetView(choices, onChoose = { name ->
            // The sheet gives its own tick haptic on a choice.
            when (open) {
                Sheet.EVENINGS -> ProtectedChoiceRules.eveningNamed(name, v.fromMin)?.let { (on, from) ->
                    scope.launch { runCatching { core.setProtectedTime(on, from, v.weekends) } }
                }
                Sheet.WEEKENDS -> ProtectedChoiceRules.weekendNamed(name)?.let { w ->
                    scope.launch { runCatching { core.setProtectedTime(v.evenings, v.fromMin, w) } }
                }
                Sheet.MAIL -> ProtectedChoiceRules.mailNamed(name)?.let { hold ->
                    scope.launch { runCatching { core.setProtectedMail(hold) } }
                }
            }
        }, onClose = { sheet = null })
    }
}

/** Protected time's card about today, for the screen tests. */
const val PROTECTED_TODAY_TAG = "protected-today"

/** How today stands, and the button that opens it just this once or protects it again (slice 4; one card since week 8, A15). */
@Composable
private fun TodayCard(v: ProtectedView, modifier: Modifier = Modifier, onToggle: () -> Unit) {
    val reduced = Meka.reducedMotion
    // The last words stay while the card folds away.
    var line by remember { mutableStateOf(v.todayLine.orEmpty()) }
    var action by remember { mutableStateOf(ProtectedPageRules.action(v)) }
    LaunchedEffect(v) { v.todayLine?.let { line = it; action = ProtectedPageRules.action(v) } }
    val gold = ProtectedPageRules.actionIsGold(v)
    val fill by animateColorAsState(if (gold) Meka.colors.accent else Meka.colors.surface, MekaMotion.appear(reduced), label = "protected-action-fill")
    val ink by animateColorAsState(if (gold) Meka.colors.onAccent else Meka.colors.textPrimary, MekaMotion.appear(reduced), label = "protected-action-ink")
    val shape = RoundedCornerShape(MekaRadius.m)
    Column(
        modifier.fillMaxWidth().clip(shape).lightCardEdge(shape).background(Meka.colors.surfaceRaised)
            .testTag(PROTECTED_TODAY_TAG).padding(MekaSpace.m),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        Crossfade(v.todayLine ?: line, animationSpec = MekaMotion.appear(reduced), label = "protected-today") {
            Text(LoneWordGlue.kept(it), style = MekaType.body, color = Meka.colors.textPrimary)
        }
        (ProtectedPageRules.action(v) ?: action)?.let { label ->
            TouchPill(label, fill, ink, Modifier.semantics { litGold = gold }, onClick = onToggle)
        }
    }
}

private enum class Sheet { EVENINGS, WEEKENDS, MAIL }

/** Week 9, A10: the gap between the page's groups, and between the choice rows inside theirs. */
private val GROUP_GAP = ProtectedPageRules.GROUP_GAP_DP.dp
private val ROW_GAP = ProtectedPageRules.ROW_GAP_DP.dp
