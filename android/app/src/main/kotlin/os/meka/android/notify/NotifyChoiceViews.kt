package os.meka.android.notify

import os.meka.android.designsystem.sheetEdge
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import os.meka.android.ask.litGold
import os.meka.android.designsystem.DotListText
import os.meka.android.designsystem.EasedText
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.lightCardEdge
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.MotionMath
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.core.domain.ChoiceSheetGold
import os.meka.core.domain.NotifyChoice
import os.meka.core.domain.NotifyChoiceRow
import os.meka.core.domain.NotifyChoiceSheet
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.ChoiceRowFit

/** The tags the screen tests find Notifications' choice rows and sheet by. */
const val NOTIFY_CHOICE_ROW_TAG = "notify-choice-row"
const val NOTIFY_CHOICE_SHEET_TAG = "notify-choice-sheet"

/**
 * A Notifications choice row (walk-through week 5, A17: no open chip rows on a page): one card row, the title on the
 * left, what's chosen on the right ("Morning brief" · "Digest"), and ›; a tap opens [NotifyChoiceSheetView].
 * [raised] draws it on the raised surface, for a row inside a card (Habits' open habit). With [enabled] false it is
 * dimmed, without ›, and opens nothing. With [stacked] the value reads under the title (Reflect's questions), so a
 * long title keeps the row's width. With [under] the lines saying what the choice means sit inside the card, under the
 * title (Speaking up, Obi's voice); a tap anywhere on the card opens the sheet.
 */
@Composable
internal fun NotifyChoiceRowView(
    row: NotifyChoiceRow, modifier: Modifier = Modifier, raised: Boolean = false, enabled: Boolean = true, stacked: Boolean = false,
    under: (@Composable () -> Unit)? = null,
    /**
     * Found and fixing week 9, A11 (g18 8): a row of a card that is already drawn (Appearance in its Settings box): no
     * fill, no edge, no clip of its own, the title in the box rows' `itemMeta` weight, so it reads as one of the card's rows.
     */
    flat: Boolean = false,
    /** Room under [under]'s last line inside the card (week 9, A10: the Alerts card ends on a pill with its own tap room). */
    underBottom: Dp = MekaSpace.xxs,
    /**
     * Found and fixing week 10, A7 (g10 8): the title goes over what's chosen only when, beside it, the title would take
     * more lines than it needs on its own ("When you / can study" beside "Train mornings +1" on the cover).
     */
    stackWhenTight: Boolean = false,
    onOpen: () -> Unit,
) {
    // Walk-through 2026-11-22, A22 (g5a 12): in Light a page-level choice row (Autonomy's Pause everything, Notifications'
    // This phone and What goes where rows, and every other page's) was white on the off-white page with no edge; it now
    // draws the cards' 1 dp track edge in Light, none in Dark. A raised row sits inside a card that already has one.
    val shape = RoundedCornerShape(MekaRadius.m)
    val drawn = if (flat) modifier.fillMaxWidth()
    else modifier.fillMaxWidth().clip(shape).then(if (raised) Modifier else Modifier.lightCardEdge(shape))
        .background(if (raised) Meka.colors.surfaceRaised else Meka.colors.surface)
    val card = drawn
        .clickable(enabled = enabled, role = Role.Button, onClick = onOpen)
        .semantics(mergeDescendants = true) { contentDescription = row.spoken }
    if (under == null) {
        NotifyChoiceRowWords(row, card.minTouch().padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs).testTag(NOTIFY_CHOICE_ROW_TAG), enabled, stacked, flat, stackWhenTight)
    } else {
        // Found and fixing week 8, A13: what a choice means sits inside its card, not loose on the page under it. The
        // lines are their own TalkBack stop, so the row still reads as its title and what's chosen.
        Column(card.padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs).testTag(NOTIFY_CHOICE_ROW_TAG)) {
            NotifyChoiceRowWords(row, Modifier.fillMaxWidth().heightIn(min = UNDER_ROW_MIN), enabled, stacked, flat, stackWhenTight)
            Column(
                Modifier.fillMaxWidth().padding(bottom = underBottom).semantics(mergeDescendants = true) {}.testTag(NOTIFY_CHOICE_UNDER_TAG),
                verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
            ) { under() }
        }
    }
}

/**
 * A choice row whose card also holds a line that comes and goes: what the last choice did, or a standing note (Mail's
 * settings, Shut down's Evening card; found and fixing week 8, A13: it stood loose on the page). The card's height
 * glides as the line arrives (reduced motion: it snaps) and one line cross-fades into the next.
 */
@Composable
internal fun NotifyChoiceSaidRow(row: NotifyChoiceRow, said: String?, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    val reduced = Meka.reducedMotion
    val lines: @Composable () -> Unit = {
        Crossfade(said.orEmpty(), animationSpec = MekaMotion.appear(reduced), label = "choice-said") { line ->
            Text(LoneWordGlue.kept(line), style = MekaType.caption, color = Meka.colors.textSecondary)
        }
    }
    Column(modifier.fillMaxWidth().animateContentSize(MekaMotion.expand(reduced))) {
        NotifyChoiceRowView(row, under = if (said != null) lines else null, onOpen = onOpen)
    }
}

/** A stacked choice row's value line, laid at its dots (week 9, A5), for the screen tests. */
const val NOTIFY_CHOICE_VALUE_TAG = "notify-choice-value"

/** The lines inside a choice row's card, under its title (week 8, A13), for the screen tests. */
const val NOTIFY_CHOICE_UNDER_TAG = "notify-choice-under"

/** A choice row's title line when lines follow it in the card: tight to them, the card itself being the 48 dp tap. */
private val UNDER_ROW_MIN = 32.dp

/** A choice row's words: the title, what's chosen, and ›. */
@Composable
private fun NotifyChoiceRowWords(
    row: NotifyChoiceRow, modifier: Modifier, enabled: Boolean, stacked: Boolean, flat: Boolean = false, stackWhenTight: Boolean = false,
) {
    val titleStyle = if (flat) MekaType.itemMeta else MekaType.body
    if (stackWhenTight && !stacked) {
        BoxWithConstraints(modifier) {
            val measurer = rememberTextMeasurer()
            val density = LocalDensity.current
            val width = constraints.maxWidth
            val tight = remember(row.title, row.value, width, titleStyle, enabled) {
                if (width == Constraints.Infinity) false else {
                    val gap = with(density) { MekaSpace.xs.roundToPx() }
                    val chevron = if (enabled) measurer.measure("›", MekaType.body).size.width + gap else 0
                    val value = measurer.measure(row.value, MekaType.itemMeta, maxLines = 1).size.width + gap
                    fun lines(w: Int) = measurer.measure(LoneWordGlue.kept(row.title), titleStyle,
                        constraints = Constraints(maxWidth = w.coerceAtLeast(1))).lineCount
                    ChoiceRowFit.stacks(beside = lines(width - chevron - value), alone = lines(width - chevron))
                }
            }
            NotifyChoiceRowWords(row, Modifier.fillMaxWidth(), enabled, stacked = tight, flat = flat)
        }
        return
    }
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        if (stacked) {
            // Walk-through 2026-12-06 A6 (g3a 1): a long title beside a long value ("One thing that matters next week"
            // beside "Not written · 4 ideas") was squeezed to a four-line column; stacked, the title has the row's width
            // and what's written reads under it.
            Column(Modifier.weight(1f)) {
                EasedText(row.title, style = titleStyle, color = if (enabled) Meka.colors.textPrimary else Meka.colors.textTertiary, clauses = true)
                // Found and fixing week 9, A5 (g13 2): Work mode's "When you work" read "Mon–Wed, Fri · 09:00–17:30 · Thu
                // 09:0…" on the cover. What's written now wraps at its dots, each part whole and the dot dropped at the
                // break ("Mon–Wed, Fri · 09:00–17:30" over "Thu 09:00–15:30"), never cut with "…".
                // A value with no dot (Reflection's preview, already shortened by its rules) wraps to two lines at most
                // (found and fixing week 10, A2, g07 4: "Shipped the relea…" was cut with half the row empty).
                val valueInk = if (enabled) Meka.colors.textSecondary else Meka.colors.textTertiary
                if (row.value.contains(" · ")) {
                    DotListText(row.value, style = MekaType.itemMeta, color = valueInk,
                        glue = LoneWordGlue::partHeld, spoken = false, textModifier = Modifier.testTag(NOTIFY_CHOICE_VALUE_TAG))
                } else {
                    Text(row.value, style = MekaType.itemMeta, color = valueInk, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag(NOTIFY_CHOICE_VALUE_TAG))
                }
            }
        } else {
            // Found and fixing week 8, A7 (g10 6): the title is laid for its width, so a hold never leaves its first word alone
            // ("Weekends / and bank holidays" reads "Weekends and bank / holidays").
            EasedText(row.title, style = titleStyle, color = if (enabled) Meka.colors.textPrimary else Meka.colors.textTertiary, modifier = Modifier.weight(1f), clauses = true)
            Text(row.value, style = MekaType.itemMeta, color = if (enabled) Meka.colors.textSecondary else Meka.colors.textTertiary, maxLines = 1)
        }
        // A row that can't be chosen now (Family's reminder whose task is off) is dimmed, with no › and no sheet.
        if (enabled) Text("›", style = MekaType.body, color = Meka.colors.textTertiary)
    }
}

/**
 * A Notifications choice sheet: its title, one row per choice with what it does, the chosen one lit, and a note on
 * what the choice touches. A tap on a choice saves it and closes the sheet; Close, the scrim or Back closes it as it was.
 *
 * With [several] (Study's When you can study, walk-through week 5 A17) a tap lights or dims its choice and the sheet
 * stays open; its button reads Done. With [chooseLit] (the commute's lit guess, which a pick keeps as his own) a tap on
 * the lit choice is passed on too; the caller's rules decide whether it changes anything.
 *
 * With [keepOpen] true for a choice (quiet hours' On, walk-through week 6 A17) a tap saves it and the sheet stays open;
 * [extra] draws under the choices (quiet hours' From and Until), so what the choice unfolds is set in the sheet.
 *
 * Found and fixing, week 8, A15: one gold thing per sheet, the chosen choice's dot, or Done with [several]
 * ([ChoiceSheetGold]); the names, Close and the other dots are in ink.
 *
 * Motion: rises over a fading scrim (reduced motion: a cross-fade); the lit dot blends its colour; a choice gives a
 * tick haptic.
 */
@Composable
internal fun NotifyChoiceSheetView(
    sheet: NotifyChoiceSheet, onChoose: (String) -> Unit, onClose: () -> Unit, several: Boolean = false, chooseLit: Boolean = false,
    keepOpen: (String) -> Boolean = { false }, extra: @Composable () -> Unit = {},
) {
    val reduced = Meka.reducedMotion
    val haptics = rememberMekaHaptics()
    val scope = rememberCoroutineScope()
    val rise = remember { Animatable(0f) }
    LaunchedEffect(Unit) { rise.animateTo(1f, MekaMotion.appear(reduced)) }
    val close: () -> Unit = { scope.launch { rise.animateTo(0f, MekaMotion.expand(reduced)); onClose() } }

    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer { alpha = rise.value }
                    .background(Color.Black.copy(alpha = MotionMath.scrimAlpha(1f)))
                    .pointerInput(Unit) { detectTapGestures { close() } }
                    .semantics { contentDescription = "Close ${sheet.title}" },
            )
            // Week 9, A14: the sheet's Close or Done is pinned under the choices, outside their scroll, so a long sheet
            // (News' and the brief's Topics) always shows its way out ([ChoiceSheetGold.BUTTON_PINNED]).
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth()
                    .graphicsLayer {
                        alpha = rise.value
                        if (!reduced) translationY = (1f - rise.value) * 48.dp.toPx()
                    }
                    .sheetEdge()
                    .background(Meka.colors.surface)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .heightIn(max = 560.dp)
                    .navigationBarsPadding()
                    .testTag(NOTIFY_CHOICE_SHEET_TAG),
            ) {
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
                        .padding(start = MekaSpace.m, end = MekaSpace.m, top = MekaSpace.m),
                    verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
                ) {
                    Text(LoneWordGlue.kept(sheet.title), style = MekaType.nowTitle, color = Meka.colors.textPrimary, modifier = Modifier.semantics { heading() })
                    sheet.choices.forEach { c ->
                        ChoiceRow(c, several, ChoiceSheetGold.dotIsGold(sheet, c, several)) {
                            if (several) { haptics.tick(); onChoose(c.name) }
                            else {
                                if (!c.lit || chooseLit) { haptics.tick(); onChoose(c.name) }
                                if (!keepOpen(c.name)) close()
                            }
                        }
                    }
                    extra()
                    Text(LoneWordGlue.kept(sheet.note), style = MekaType.caption, color = Meka.colors.textTertiary)
                }
                Row(
                    Modifier.fillMaxWidth().testTag(NOTIFY_CHOICE_BUTTON_ROW_TAG)
                        .padding(start = MekaSpace.m, end = MekaSpace.m, top = MekaSpace.xs, bottom = MekaSpace.m),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Spacer(Modifier.weight(1f))
                    Text(if (several) "Done" else "Close", style = MekaType.metaStrong, color = sheetInk(ChoiceSheetGold.buttonIsGold(several)),
                        modifier = Modifier.semantics { litGold = ChoiceSheetGold.buttonIsGold(several) }.clip(RoundedCornerShape(MekaRadius.pill)).clickable(role = Role.Button, onClick = close)
                            .minTouch().padding(horizontal = MekaSpace.m))
                }
            }
        }
    }
}

/** The row under a choice sheet's choices holding Close or Done, outside their scroll (week 9, A14). */
internal const val NOTIFY_CHOICE_BUTTON_ROW_TAG = "notify-choice-button-row"
/** A choice's mark: the filled dot while chosen, an open ring in the third grey while not (week 9, A14). */
internal const val NOTIFY_CHOICE_DOT_TAG = "notify-choice-dot"
internal const val NOTIFY_CHOICE_RING_TAG = "notify-choice-ring"
/** A choice row that adds ("+ New list"), a button that draws no mark (week 9, A14, g06 8). */
internal const val NOTIFY_CHOICE_ADD_TAG = "notify-choice-add"

/** The accent where [ChoiceSheetGold] says gold, else the sheet's strong ink. */
@Composable
private fun sheetInk(gold: Boolean): Color = if (gold) Meka.colors.accent else Meka.colors.textPrimary

@Composable
private fun ChoiceRow(c: NotifyChoice, several: Boolean, gold: Boolean, onTap: () -> Unit) {
    val dot by animateColorAsState(if (c.lit) sheetInk(gold) else Color.Transparent, MekaMotion.appear(Meka.reducedMotion), label = "notify-choice-dot")
    // Week 9, A14 (g06 8): an add ("+ New list") is a button in the sheet, not one of the radio's choices: no mark.
    val mark = ChoiceSheetGold.hasMark(c)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised)
            .clickable(role = if (!mark) Role.Button else if (several) Role.Checkbox else Role.RadioButton, onClick = onTap)
            .semantics(mergeDescendants = true) { contentDescription = c.spoken; if (mark) selected = c.lit }
            .then(if (mark) Modifier else Modifier.testTag(NOTIFY_CHOICE_ADD_TAG))
            .minTouch().padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MekaSpace.m),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
            Text(c.label, style = if (mark) MekaType.body else MekaType.metaStrong, color = sheetInk(c.lit && ChoiceSheetGold.NAME_IS_GOLD))
            Text(LoneWordGlue.kept(c.line), style = MekaType.caption, color = Meka.colors.textTertiary)
        }
        // Week 9, A14: an unchosen choice is an open ring in the third grey, not a hairline dot that all but vanished
        // (the Live voice's radio, the Topics sheets' unticked rows); the chosen one fills ([ChoiceSheetGold.UNCHOSEN_IS_RING]).
        if (mark) {
            val ring by animateColorAsState(if (c.lit) sheetInk(gold) else Meka.colors.textTertiary, MekaMotion.appear(Meka.reducedMotion), label = "notify-choice-ring")
            Box(
                Modifier.size(ChoiceSheetGold.MARK_DP.dp).clip(CircleShape).background(dot)
                    .border(ChoiceSheetGold.RING_DP.dp, ring, CircleShape)
                    .testTag(if (c.lit) NOTIFY_CHOICE_DOT_TAG else NOTIFY_CHOICE_RING_TAG)
                    .semantics { litGold = gold },
            )
        }
    }
}
