package os.meka.android.review

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import os.meka.android.ask.litGold
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.RemovePill
import os.meka.android.designsystem.UndoPill
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.lightCardEdge
import os.meka.android.ask.goldAction
import os.meka.android.goals.GoalAddSheetFrame
import os.meka.android.goals.fold
import os.meka.android.goals.unfold
import os.meka.android.today.SectionLabel
import os.meka.core.domain.ReviewRules
import androidx.compose.ui.unit.dp
import os.meka.core.domain.LoneWordGlue
import os.meka.android.notify.NotifyChoiceRowView
import os.meka.android.notify.NotifyChoiceSheetView
import os.meka.core.domain.ReflectAnswerRules
import os.meka.core.domain.ReflectionChoiceRules
import os.meka.core.domain.ReflectionEntry
import os.meka.core.domain.ReflectionHint
import os.meka.core.domain.ReflectionRules
import os.meka.core.domain.ReflectionSaved
import os.meka.core.domain.ReflectionView
import os.meka.core.domain.ReviewPageGold

/** What the reflection section can do; the route turns each into a core call with its haptic. */
internal class ReflectionActions(
    val save: (wentWell: String, drop: String, matters: String, goalId: String?, keepWins: Boolean) -> Unit,
    val skip: (Boolean) -> Unit,
    val remove: (ReflectionEntry) -> Unit,
    val undoRemove: (ReflectionEntry) -> Unit,
    val tick: () -> Unit,
    /** Slice 3: when on Sunday the review and reflection come (minutes after midnight). */
    val setTime: (Int) -> Unit = {},
    /** Walk-through 2026-12-01 A16: whether the form shows, so "Done reviewing" steps back to an outline while it does. */
    val formShown: (Boolean) -> Unit = {},
)

/**
 * Weekly reflection in the review (V1, slice 1): "Reflect on your week" — what went well, what to drop, one thing
 * that matters next week — each a row opening a sheet with a few lines to write (the keyboard's mic dictates) and ideas
 * from the week's facts a tap adds (walk-through 2026-12-01 A19: not open boxes and chip rows); Save keeps it as the
 * week's dated entry, can keep the went-well lines in Wins and make the one thing's goal one of next week's goals. Open and lit from Sunday 18:00 through Monday; otherwise folded behind
 * "Reflect now". Saved weeks show their three answers with Edit; earlier weeks are in "Your reflections".
 *
 * Motion: the section staggers in with the review's others; the form unfolds/folds on the expand spring (the chevron
 * turns, tick haptic); a question's sheet rises over a fading scrim; the lines cross-fade; Save gives a light haptic and
 * the form folds into the saved answers; the journal unfolds its weeks in place, staggered. Reduced motion: cross-fades.
 */
internal fun LazyListScope.reflectionItems(
    r: ReflectionView,
    said: ReflectionSaved?,
    removed: ReflectionEntry?,
    index: Int,
    act: ReflectionActions,
) {
    item(key = "reflect-" + r.weekStart) {
        ReflectionCard(r, said, Modifier.animateItem().appear(rememberAppearance(index)), act)
    }
    if (r.journal.isNotEmpty() || removed != null) item(key = "reflect-journal") {
        Journal(r, removed, Modifier.animateItem().appear(rememberAppearance(index)), act)
    }
}

@Composable
private fun ReflectionCard(r: ReflectionView, said: ReflectionSaved?, modifier: Modifier, act: ReflectionActions) {
    val reduced = Meka.reducedMotion
    // Open while asking; a saved week shows its answers until Edit; otherwise folded behind "Reflect now".
    var open by rememberSaveable(r.weekStart) { mutableStateOf(r.asking) }
    var editing by rememberSaveable(r.weekStart) { mutableStateOf(false) }
    val formShown = (open || r.asking) && (!r.saved || editing) && !r.skipped
    LaunchedEffect(formShown) { act.formShown(formShown) }
    val titleColor by animateColorAsState(if (r.asking) askingInk() else Meka.colors.textPrimary, MekaMotion.appear(reduced), label = "reflect-title")
    Column(
        modifier.fillMaxWidth().padding(top = MekaSpace.l).clip(RoundedCornerShape(MekaRadius.l)).background(Meka.colors.surface).lightCardEdge(RoundedCornerShape(MekaRadius.l))
            .padding(MekaSpace.m),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        if (ReflectionRules.LABEL_OVER_TITLE) SectionLabel("Reflect")
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m))
                .then(if (!r.saved && !r.skipped && !r.asking) Modifier.clickable(role = Role.Button, onClickLabel = if (open) "Fold the reflection" else "Reflect now") {
                    act.tick(); open = !open
                } else Modifier)
                .minTouch(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(r.title, style = MekaType.rowTitle, color = titleColor, modifier = Modifier.weight(1f))
            if (!r.saved && !r.skipped && !r.asking) {
                val turn by animateFloatAsState(if (open) 90f else 0f, if (reduced) MekaMotion.appear<Float>(true) else MekaMotion.expand<Float>(false), label = "reflect-chevron")
                Text("›", style = MekaType.itemMeta, color = Meka.colors.textPrimary, modifier = Modifier.rotate(turn))
            }
        }
        Crossfade(r.line, animationSpec = MekaMotion.appear(reduced), label = "reflect-line") { l ->
            Text(LoneWordGlue.kept(l), style = MekaType.itemMeta, color = Meka.colors.textSecondary)
        }
        Text(LoneWordGlue.kept(r.facts), style = MekaType.caption, color = Meka.colors.textTertiary)
        // Week board item (8), the Friday review: planned against done on the Board, and what kept slipping.
        if (r.board.planned > 0) {
            Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
                Text(LoneWordGlue.kept(r.board.line), style = MekaType.caption, color = Meka.colors.textSecondary)
                r.board.slippingLine?.let { Text(it, style = MekaType.caption, color = ReviewInk.warning(Meka.colors), modifier = Modifier.semantics { litGold = ReviewPageGold.WARNING_IS_GOLD }) }
            }
        }

        if (r.skipped) {
            TextAction("Reflect now") { act.tick(); act.skip(false); open = true }
        }
        AnimatedVisibility(r.saved && !editing, enter = unfold(), exit = fold()) {
            Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                Answer(r.wentWellPrompt, r.wentWell)
                Answer(r.dropPrompt, r.drop)
                Answer(r.mattersPrompt, r.matters)
                TextAction("Edit") { act.tick(); editing = true }
            }
        }
        AnimatedVisibility(formShown, enter = unfold(), exit = fold()) {
            Form(r, act) { editing = false }
        }
        Crossfade(said?.line, animationSpec = MekaMotion.appear(reduced), label = "reflect-said") { l ->
            l?.let { Text(LoneWordGlue.kept(it), style = MekaType.caption, color = saidInk(said?.refused == true)) }
        }
        WhenRow(r, act)
    }
}

/**
 * Slice 3, as a row since walk-through week 5 (A17): "Comes on Sundays" · "18:00" › opens a sheet of the times, the set
 * one lit, each saying when its heads-up comes and where Later tonight would put it; a tap sets it for the review card,
 * its heads-up and the reflection on both apps, and the sheet closes (it gives its own tick haptic).
 */
@Composable
private fun WhenRow(r: ReflectionView, act: ReflectionActions) {
    var open by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(top = MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        NotifyChoiceRowView(ReflectionChoiceRules.row(r.startMinute), raised = true) { act.tick(); open = true }
        if (open) {
            NotifyChoiceSheetView(ReflectionChoiceRules.sheet(r.startMinute), onChoose = { name ->
                ReflectionChoiceRules.named(r.startMinute, name)?.let { m -> act.setTime(m) }
            }, onClose = { open = false })
        }
    }
}

/** Which question's sheet is open on the form (walk-through 2026-12-01 A19). */
private enum class ReflectAsk { NONE, WENT_WELL, DROP, MATTERS }

/**
 * The form (walk-through 2026-12-01 A19: no open boxes or chip rows on the page): one row per question, each saying what
 * is written ("Not written · 4 ideas", the first words, "2 lines") and opening [AnswerSheet]; Also keep in Wins as a row
 * (On / Off, a tap turns it over); then Save, Review's one gold button, and Skip this week.
 */
@Composable
private fun Form(r: ReflectionView, act: ReflectionActions, onSaved: () -> Unit) {
    var wentWell by rememberSaveable(r.weekStart) { mutableStateOf(r.wentWell) }
    var drop by rememberSaveable(r.weekStart) { mutableStateOf(r.drop) }
    var matters by rememberSaveable(r.weekStart) { mutableStateOf(r.matters) }
    var goalId by rememberSaveable(r.weekStart) { mutableStateOf<String?>(null) }
    var keepWins by rememberSaveable(r.weekStart) { mutableStateOf(true) }
    var asking by rememberSaveable(r.weekStart) { mutableStateOf(ReflectAsk.NONE) }
    when (asking) {
        ReflectAsk.WENT_WELL -> AnswerSheet(r.wentWellPrompt, wentWell, r.wentWellHints, act, { t, _ -> wentWell = t }) { asking = ReflectAsk.NONE }
        ReflectAsk.DROP -> AnswerSheet(r.dropPrompt, drop, r.dropHints, act, { t, _ -> drop = t }) { asking = ReflectAsk.NONE }
        ReflectAsk.MATTERS -> AnswerSheet(r.mattersPrompt, matters, r.mattersHints, act, { t, g -> matters = t; if (g != null) goalId = g }) { asking = ReflectAsk.NONE }
        ReflectAsk.NONE -> Unit
    }
    Column(Modifier.padding(top = MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        NotifyChoiceRowView(ReflectAnswerRules.row(r.wentWellPrompt, wentWell, r.wentWellHints.size), Modifier.testTag("reflect-went-well"), raised = true, stacked = true) {
            act.tick(); asking = ReflectAsk.WENT_WELL
        }
        NotifyChoiceRowView(ReflectAnswerRules.row(r.dropPrompt, drop, r.dropHints.size), Modifier.testTag("reflect-drop"), raised = true, stacked = true) {
            act.tick(); asking = ReflectAsk.DROP
        }
        NotifyChoiceRowView(ReflectAnswerRules.row(r.mattersPrompt, matters, r.mattersHints.size), Modifier.testTag("reflect-matters"), raised = true, stacked = true) {
            act.tick(); asking = ReflectAsk.MATTERS
        }
        // Walk-through 2026-12-01 A16/A19: in the page's ink, a row like the others, never a second gold button.
        NotifyChoiceRowView(
            ReflectAnswerRules.keepWinsRow(keepWins),
            Modifier.testTag("reflect-keep-wins").semantics { goldAction = false; selected = keepWins },
            raised = true,
        ) { act.tick(); keepWins = !keepWins }
        Row(Modifier.padding(top = MekaSpace.xs), horizontalArrangement = Arrangement.spacedBy(MekaSpace.m), verticalAlignment = Alignment.CenterVertically) {
            Text(
                ReviewPageGold.SAVE, style = MekaType.itemTitle, color = Meka.colors.onAccent, // type: ok (a filled button: slice 4)
                // Quality gate slice 62: a 48 dp touch around the same pill. Walk-through 2026-12-01 A16: Review's one
                // gold button while the form shows.
                modifier = Modifier.semantics { goldAction = ReviewPageGold.gold(ReviewPageGold.SAVE, reflecting = true) }
                    .testTag("reflect-save").clip(RoundedCornerShape(MekaRadius.pill))
                    .clickable(role = Role.Button) {
                        act.save(wentWell, drop, matters, goalId, keepWins)
                        if (wentWell.isNotBlank() || drop.isNotBlank() || matters.isNotBlank()) onSaved()
                    }
                    .minTouch()
                    .clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.accent)
                    .padding(horizontal = MekaSpace.l, vertical = MekaSpace.xs),
            )
            if (!r.saved) TextAction("Skip this week") { act.tick(); act.skip(true) }
        }
    }
}

/**
 * A question's sheet (walk-through 2026-12-01 A19): the question, a few lines to write (the keyboard's mic dictates),
 * IDEAS FROM YOUR WEEK one a row (a tap puts it in as its own line, then it reads "✓" and is dimmed), the note, Close ·
 * Done. Done carries the words (and, for the one thing, the picked idea's goal) back to the form; Save keeps them.
 * Motion: rises over a fading scrim (reduced motion: a cross-fade); an added idea cross-fades its colour, tick haptic.
 */
@Composable
private fun AnswerSheet(
    prompt: String, text: String, hints: List<ReflectionHint>, act: ReflectionActions,
    onDone: (String, String?) -> Unit, onClose: () -> Unit,
) {
    var typed by rememberSaveable(prompt) { mutableStateOf(text) }
    var goal by rememberSaveable(prompt) { mutableStateOf<String?>(null) }
    GoalAddSheetFrame(
        ReflectAnswerRules.sheet(prompt), typed, { typed = it },
        add = { onDone(typed, goal) },
        onClose = onClose,
        canAdd = ReflectAnswerRules.canDone(typed),
        maxLength = ReflectionRules.MAX_FIELD,
        singleLine = false,
    ) {
        if (hints.isNotEmpty()) {
            Text(ReflectAnswerRules.IDEAS, style = MekaType.sectionLabel, color = Meka.colors.textTertiary, modifier = Modifier.padding(top = MekaSpace.xs))
            hints.forEach { h -> IdeaRow(typed, h) { act.tick(); typed = ReflectionRules.withHint(typed, h.text); if (h.goalId != null) goal = h.goalId } }
        }
    }
}

@Composable
private fun IdeaRow(typed: String, h: ReflectionHint, onAdd: () -> Unit) {
    val added = ReflectAnswerRules.added(typed, h.text)
    val ink by animateColorAsState(if (added) Meka.colors.textTertiary else Meka.colors.textPrimary, MekaMotion.appear(Meka.reducedMotion), label = "reflect-idea")
    Text(
        ReflectAnswerRules.ideaLabel(typed, h.text), style = MekaType.body, color = ink,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m))
            .clickable(enabled = !added, role = Role.Button, onClick = onAdd)
            .semantics { contentDescription = ReflectAnswerRules.ideaSpoken(typed, h.text); selected = added }
            .minTouch().background(Meka.colors.surfaceRaised)
            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs)
            .testTag("reflect-hint"),
    )
}

@Composable
private fun Answer(label: String, text: String) {
    val shown = ReflectionRules.answerShown(text)
    if (shown.isEmpty()) return
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
        Text(label, style = MekaType.caption, color = Meka.colors.textTertiary)
        Text(shown, style = MekaType.body, color = Meka.colors.textPrimary)
    }
}

@Composable
private fun TextAction(label: String, onClick: () -> Unit) {
    // Walk-through 2026-12-01 A16: Reflect now, Edit and Skip this week in the page's ink; Undo stays a gold link.
    Text(
        label, style = MekaType.itemMeta, color = if (label in ReviewPageGold.INK) Meka.colors.textPrimary else Meka.colors.accent,
        modifier = Modifier.clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button, onClick = onClick)
            .minTouch().padding(vertical = MekaSpace.xs),
    )
}

/** The reflections' card (walk-through 2026-12-20 A11), for the screen tests. */
const val REVIEW_JOURNAL_CARD_TAG = "review-journal-card"

/** "Your reflections · 4 weeks", unfolding earlier weeks (newest first) in place, each with Remove (and Undo). */
@Composable
private fun Journal(r: ReflectionView, removed: ReflectionEntry?, modifier: Modifier, act: ReflectionActions) {
    var open by rememberSaveable { mutableStateOf(false) }
    val reduced = Meka.reducedMotion
    // Open, the › turns to point up (^), as the other folding cards' chevrons do; closed it points right.
    val turn by animateFloatAsState(if (open) -90f else 0f, if (reduced) MekaMotion.appear<Float>(true) else MekaMotion.expand<Float>(false), label = "journal-chevron")
    // Walk-through 2026-12-20 A11 (g05 9): "Your reflections" and its weeks are one raised card (ReviewRules.JOURNAL_IN_CARD),
    // not a loose row under the reflection; the tag is the card.
    val card = RoundedCornerShape(MekaRadius.l)
    Column(
        modifier.fillMaxWidth().padding(top = MekaSpace.m).testTag(REVIEW_JOURNAL_CARD_TAG).clip(card)
            .background(Meka.colors.surfaceRaised).lightCardEdge(card)
            .padding(horizontal = ReviewRules.SECTION_CARD_PAD_DP.dp, vertical = MekaSpace.xs),
    ) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m))
                .clickable(role = Role.Button, onClickLabel = if (open) "Hide your reflections" else "Show your reflections") { act.tick(); open = !open }
                .minTouch().padding(vertical = MekaSpace.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(r.journalTitle, style = MekaType.itemMeta, color = Meka.colors.textPrimary, modifier = Modifier.weight(1f))
            Text("›", style = MekaType.itemMeta, color = Meka.colors.textPrimary, modifier = Modifier.rotate(turn))
        }
        removed?.let { e ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Removed ${e.label}", style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.weight(1f))
                UndoPill(spoken = "Undo: Removed ${e.label}", fill = Meka.colors.surface, ink = if ("Undo" in ReviewPageGold.INK) Meka.colors.textPrimary else Meka.colors.accent) { act.undoRemove(e) }
            }
        }
        AnimatedVisibility(open, enter = unfold(), exit = fold()) {
            Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.m)) {
                r.journal.forEachIndexed { i, e ->
                    Column(
                        Modifier.appear(rememberAppearance(i)).fillMaxWidth().padding(top = MekaSpace.xs),
                        verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(e.label, style = MekaType.caption, color = Meka.colors.textTertiary, modifier = Modifier.weight(1f))
                            RemovePill("Remove ${e.label}'s reflection", compact = true, fill = Meka.colors.surface) { act.remove(e) }
                        }
                        // A19: each question keeps a gap above it, so its label sits with its own answer.
                        Column(
                            Modifier.semantics(mergeDescendants = true) { contentDescription = e.spoken },
                            verticalArrangement = Arrangement.spacedBy(MekaSpace.m),
                        ) {
                            Answer(ReflectionRules.WENT_WELL, e.wentWell)
                            Answer(ReflectionRules.DROP_PROMPT, e.drop)
                            Answer(ReflectionRules.ONE_THING, e.matters)
                        }
                    }
                }
            }
        }
    }
}
