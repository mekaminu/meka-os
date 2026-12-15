package os.meka.android.ask

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.TouchPill
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.designsystem.sharedTitleInPane
import os.meka.android.shell.MoreItem
import os.meka.android.shell.SharedMotion
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.MailAutopilotPanelRules
import os.meka.core.domain.SpeakUpChoiceRules
import os.meka.core.domain.SpeakUpView
import os.meka.core.domain.TalkSetupSection
import os.meka.core.facade.MekaCore
import os.meka.android.designsystem.lightCardEdge

/**
 * Ask → Settings → Speaking up (the JARVIS step, slice 1): a section per moment Obi says out loud on his own, each with
 * Turn on / Turn off; How often (up to 6 a day or 3); Mute for 2 hours / Speak again now. The words are the core's
 * [os.meka.core.domain.SpeakUpRules.view], synced, the same as the Mac's sheet.
 *
 * Walk-through week 5, A17: each moment's switch and How often are a card row under the label saying what's chosen
 * ("Your train" · "On" ›) opening a sheet of its choices ([SpeakUpChoiceRules]), not an open Turn on / Turn off or
 * "Up to 3 a day" pill; Mute for 2 hours / Speak again now stays a button (an action for the next two hours).
 *
 * Walk-through week 6, A17: a choice row is the section's only name (no "YOUR TRAIN" header over "Your train" · "On" ›);
 * Mute keeps its heading ([SpeakUpChoiceRules.heading]). Week 6, A18: Mute's state, line and button sit in one raised
 * card like the rows, not as bare page text.
 *
 * Motion: the pane springs up (MekaPane) with the row's title travelling in; sections stagger in 40 ms apart; a
 * button presses in with a tick haptic and the status line blends to the accent while on. Reduced motion: cross-fades.
 * Quality gate slice 55: the intro said short with How it works opening the rest, and Turn off / Mute drawn as 32 dp pills
 * with their 48 dp touch outside, straight under the words. Quality gate slice 54: the pane's lines keep their last words and dots together ([LoneWordGlue]); the pane is tagged
 * `speak-up-pane` for its shots.
 */
@Composable
fun SpeakUpPane(core: MekaCore, onClose: () -> Unit) {
    val haptics = rememberMekaHaptics()
    val scope = rememberCoroutineScope()
    var view by remember { mutableStateOf<SpeakUpView?>(null) }
    var howOpen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { view = runCatching { core.speakUpView() }.getOrNull() }
    // The choice a row opened, by its section's label (walk-through week 5, A17).
    var sheet by remember { mutableStateOf<String?>(null) }
    sheet?.let { label ->
        val s = view?.sections?.firstOrNull { it.label == label } ?: return@let
        SpeakUpChoiceRules.sheet(s)?.let { sh ->
            os.meka.android.notify.NotifyChoiceSheetView(sh,
                onChoose = { name ->
                    if (SpeakUpChoiceRules.namedOn(s, name) != null || SpeakUpChoiceRules.namedOften(s, name) != null) {
                        scope.launch { view = runCatching { core.speakUpChoose(label, name) }.getOrNull() ?: view }
                    }
                },
                onClose = { sheet = null })
        }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(MekaSpace.gutter).testTag("speak-up-pane"),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        Text("Close", style = MekaType.itemMeta, color = Meka.colors.accent,
            modifier = Modifier.clickable(role = Role.Button) { onClose() }.minTouch())
        Text(MoreItem.SPEAK_UP.label, style = MekaType.greeting, color = Meka.colors.textPrimary,
            modifier = Modifier.sharedTitleInPane(SharedMotion.paneKey(MoreItem.SPEAK_UP)).appear(rememberAppearance(0)))
        val v = view ?: return@Column
        // Quality gate slice 55: the intro said short (the full how-to was ten lines on the cover screen); How it works
        // opens the rest on the expand spring (reduced motion: a fade), and TalkBack reads it whole.
        Column(Modifier.appear(rememberAppearance(0))) {
            Text(LoneWordGlue.kept(v.introShort), style = MekaType.body, color = Meka.colors.textSecondary,
                modifier = Modifier.semantics { contentDescription = v.intro })
            if (MailAutopilotPanelRules.hasMore(v.introShort, v.intro)) {
                val reduced = Meka.reducedMotion
                AnimatedVisibility(
                    howOpen,
                    enter = if (reduced) fadeIn(MekaMotion.appear(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false)),
                    exit = if (reduced) fadeOut(MekaMotion.appear(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false)),
                ) {
                    Text(LoneWordGlue.kept(v.intro), style = MekaType.caption, color = Meka.colors.textTertiary,
                        modifier = Modifier.padding(top = MekaSpace.xs).testTag("speak-up-how"))
                }
                Text(
                    if (howOpen) MailAutopilotPanelRules.HIDE_HOW else MailAutopilotPanelRules.HOW_IT_WORKS,
                    style = MekaType.caption, color = Meka.colors.accent,
                    modifier = Modifier.clickable(role = Role.Button) { howOpen = !howOpen }.minTouch(),
                )
            }
        }
        v.sections.forEachIndexed { i, s ->
            SpeakSection(s, Modifier.appear(rememberAppearance(i + 1)), onOpen = { haptics.tick(); sheet = s.label }) {
                haptics.tick()
                scope.launch { view = runCatching { core.speakUpAction(s.label) }.getOrNull() ?: view }
            }
        }
        Text(LoneWordGlue.kept(v.footer), style = MekaType.caption, color = Meka.colors.textTertiary,
            modifier = Modifier.padding(top = MekaSpace.m).appear(rememberAppearance(v.sections.size + 1)))
    }
}

/** Settings → Speaking up's choice rows (walk-through week 5, A17), by section label, for the screen tests. */
/** Settings → Speaking up's Mute card (walk-through week 6, A18), for the screen tests. */
const val SPEAK_MUTE_CARD_TAG = "speak-mute-card"

fun speakRowTag(label: String): String = "speak-row-" + label.filter { it.isLetter() }.lowercase()

@Composable
internal fun SpeakSection(s: TalkSetupSection, modifier: Modifier, onOpen: () -> Unit, onAction: () -> Unit) {
    // Week 8, A13: a choice's lines are in its card, so the cards sit the page's own step apart; Mute keeps its gap.
    Column(
        modifier.fillMaxWidth().padding(top = if (SpeakUpChoiceRules.isChoice(s)) 0.dp else MekaSpace.m),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
    ) {
        // Walk-through week 6, A17: a choice's row names it, so only Mute has a heading (never "YOUR TRAIN" over "Your train").
        SpeakUpChoiceRules.heading(s)?.let { h ->
            Text(h.uppercase(), style = MekaType.sectionLabel, color = Meka.colors.textTertiary, modifier = Modifier.semantics { heading() })
        }
        // A choice is a row saying what's chosen, opening its sheet (walk-through week 5, A17).
        val row = SpeakUpChoiceRules.row(s)
        if (row != null) {
            os.meka.android.notify.NotifyChoiceRowView(row, Modifier.testTag(speakRowTag(s.label)).lightCardEdge(RoundedCornerShape(MekaRadius.m)), raised = true,
                under = if (s.steps.isEmpty()) null else ({
                    s.steps.forEach { step -> Text(LoneWordGlue.kept(step), style = MekaType.caption, color = Meka.colors.textSecondary) }
                }),
                onOpen = onOpen)
        } else {
            // Walk-through week 6, A18: Mute is a card like the rows above it (its state, what it means and its one
            // button inside), not bare page text under its heading.
            val shape = RoundedCornerShape(MekaRadius.m)
            Column(
                Modifier.fillMaxWidth().clip(shape).lightCardEdge(shape).background(Meka.colors.surfaceRaised).testTag(SPEAK_MUTE_CARD_TAG)
                    .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
                verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
            ) {
                // Walk-through week 5, A22: an "On" line is plain words, never link gold.
                Text(LoneWordGlue.kept(s.status), style = MekaType.body, color = Meka.colors.textPrimary)
                s.steps.forEach { step -> Text(LoneWordGlue.kept(step), style = MekaType.caption, color = Meka.colors.textSecondary) }
                // Quality gate slice 55: drawn 32 dp with its 48 dp touch outside, straight under the words (no extra gap);
                // on the raised card the pill takes the page's surface so it still reads as a button.
                s.action?.let { label ->
                    TouchPill(label, Meka.colors.surface, Meka.colors.accent, spoken = "$label: ${s.label}", onClick = onAction)
                }
            }
        }
    }
}
