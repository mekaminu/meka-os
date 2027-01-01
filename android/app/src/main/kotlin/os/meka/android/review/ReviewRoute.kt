package os.meka.android.review

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.border
import androidx.compose.ui.platform.testTag
import os.meka.android.ask.goldAction
import os.meka.android.ask.litGold
import os.meka.core.domain.ReviewPageGold
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import os.meka.android.designsystem.CountUpText
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.today.SectionLabel
import os.meka.core.domain.BalanceArea
import os.meka.core.domain.BalanceView
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.NorthStarMetric
import os.meka.core.domain.ReviewRules
import os.meka.core.domain.ReviewCard
import os.meka.core.domain.ReviewGoal
import os.meka.core.domain.ReviewHabit
import os.meka.core.domain.ReviewTile
import os.meka.core.domain.ReflectionEntry
import os.meka.core.domain.ReflectionSaved
import os.meka.core.domain.ReflectionView
import os.meka.core.domain.WeeklyReviewView
import os.meka.core.domain.WinAdded
import os.meka.core.domain.WinRow
import os.meka.core.domain.WinsView
import os.meka.core.facade.MekaCore
import os.meka.android.designsystem.LocalPlaceTitleKey
import os.meka.android.designsystem.sharedPlace
import os.meka.android.designsystem.lightCardEdge

/**
 * REVIEW (build plan M1, ADR-013): the weekly review. One Monday–Sunday week looked back on — numbers at the top,
 * what got done, habits, goals, fasts, what closed on your lists, what is still open — then the week ahead and the
 * north-star numbers. ‹ › step between weeks (back twelve). "Done reviewing" is synced to the Mac. Work wins (V1)
 * sit under the numbers: the week's wins, a field to keep one, and this quarter's ([winsItems]).
 *
 * Motion (catalogue "Weekly review"): numbers count up, tiles and sections stagger in 40 ms apart, goal bars fill on
 * appear; stepping weeks slides the week across the way you moved with a tick haptic; Done reviewing pops a check
 * (spring) with a light haptic. Reduced motion: cross-fades, numbers shown straight away.
 */
@Composable
fun ReviewRoute(core: MekaCore) {
    val v by core.reviewView.collectAsState()
    val wins by core.winsView.collectAsState()
    val reflection by core.reflectionView.collectAsState()
    val balance by core.balanceView.collectAsState()
    // What the last target chip said (Balance view).
    var balanceSaid by remember { mutableStateOf<String?>(null) }
    // Slice 5: what the last "Count as …" tap said (with Undo).
    var countSaid by remember { mutableStateOf<String?>(null) }
    // What the last Save said, for the week it was said in; the journal entry just removed (for Undo).
    var reflectSaid by remember { mutableStateOf<Pair<Long, ReflectionSaved>?>(null) }
    var removedEntry by remember { mutableStateOf<ReflectionEntry?>(null) }
    // What the last Add said, for the week it was said in.
    var said by remember { mutableStateOf<Pair<Long, WinAdded>?>(null) }
    val scope = rememberCoroutineScope()
    val haptics = rememberMekaHaptics()
    val reduced = Meka.reducedMotion
    val step: (Int) -> Unit = { delta ->
        haptics.tick()
        scope.launch { runCatching { core.showReviewWeek(v.offset + delta) } }
    }

    AnimatedContent(
        targetState = v,
        contentKey = { it.weekStart },
        transitionSpec = {
            val dir = if (targetState.weekStart > initialState.weekStart) 1 else -1
            if (reduced) fadeIn(MekaMotion.replan(true)) togetherWith fadeOut(MekaMotion.replan(true))
            else (slideInHorizontally(MekaMotion.replan(false)) { dir * it / 8 } + fadeIn(MekaMotion.appear(false))) togetherWith
                (slideOutHorizontally(MekaMotion.replan(false)) { -dir * it / 8 } + fadeOut(MekaMotion.appear(false)))
        },
        label = "review-week",
        modifier = Modifier.fillMaxSize().background(Meka.colors.background),
    ) { week ->
        val act = ReflectionActions(
            save = { w, d, m, g, keep ->
                scope.launch {
                    val r = runCatching { core.saveReflection(w, d, m, g, keep) }.getOrNull() ?: return@launch
                    reflectSaid = week.weekStart to r
                    if (r.refused) haptics.tick() else haptics.light()
                }
            },
            skip = { on -> scope.launch { runCatching { core.skipReflection(on) } } },
            remove = { e ->
                haptics.tick()
                removedEntry = e
                scope.launch { runCatching { core.removeReflection(e.weekStart, true) } }
            },
            undoRemove = { e ->
                haptics.light()
                removedEntry = null
                scope.launch { runCatching { core.removeReflection(e.weekStart, false) } }
            },
            tick = { haptics.tick() },
            setTime = { minute ->
                haptics.tick()
                scope.launch {
                    val line = runCatching { core.setReviewTime(minute) }.getOrNull() ?: return@launch
                    reflectSaid = week.weekStart to ReflectionSaved(line, false)
                }
            },
        )
        Week(
            week, wins, said?.takeIf { it.first == week.weekStart }?.second, step,
            balance = balance.takeIf { it.weekStart == week.weekStart },
            balanceSaid = balanceSaid,
            setTarget = { area, minutes ->
                haptics.light()
                scope.launch { runCatching { core.setBalanceTarget(area.name, minutes) }.getOrNull()?.let { balanceSaid = it } }
            },
            toggleTargets = { haptics.tick() },
            countSaid = countSaid,
            countAs = { title, area ->
                haptics.light()
                scope.launch { runCatching { core.balanceCountAs(title, area) }.getOrNull()?.let { countSaid = it } }
            },
            undoCount = {
                haptics.tick()
                scope.launch { if (runCatching { core.balanceUndoCountAs() }.getOrDefault(false)) countSaid = null }
            },
            reflection = reflection.takeIf { it.weekStart == week.weekStart },
            reflectSaid = reflectSaid?.takeIf { it.first == week.weekStart }?.second,
            removedEntry = removedEntry,
            act = act,
            reviewDone = {
                haptics.light()
                scope.launch { runCatching { core.reviewDone() } }
            },
            addWin = { typed ->
                scope.launch {
                    val r = runCatching { core.addWin(typed) }.getOrNull() ?: return@launch
                    said = week.weekStart to r
                    if (r.refused) haptics.tick() else haptics.light()
                }
            },
            removeWin = { w ->
                haptics.tick()
                scope.launch { runCatching { core.removeWin(w.id) } }
            },
            toggleQuarter = { haptics.tick() },
        )
    }
}

/** The week as drawn, from its views (internal for the quality gate's ReviewScreensTest). */
@Composable
internal fun Week(
    v: WeeklyReviewView,
    wins: WinsView,
    said: WinAdded?,
    step: (Int) -> Unit,
    balance: BalanceView?,
    balanceSaid: String?,
    setTarget: (BalanceArea, Int) -> Unit,
    toggleTargets: () -> Unit,
    countSaid: String?,
    countAs: (String, String) -> Unit,
    undoCount: () -> Unit,
    reflection: ReflectionView?,
    reflectSaid: ReflectionSaved?,
    removedEntry: ReflectionEntry?,
    act: ReflectionActions,
    reviewDone: () -> Unit,
    addWin: (String) -> Unit,
    removeWin: (WinRow) -> Unit,
    toggleQuarter: () -> Unit,
) {
    // Walk-through 2026-12-01 A16: while the reflection's form shows, its Save is the page's one gold button and
    // "Done reviewing" steps back to a gold outline.
    var reflecting by remember(v.weekStart) { mutableStateOf(false) }
    val reflectAct = remember(act) {
        ReflectionActions(act.save, act.skip, act.remove, act.undoRemove, act.tick, act.setTime) { reflecting = it; act.formShown(it) }
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = MekaSpace.gutter, vertical = MekaSpace.xl),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        item(key = "title") {
            Column(Modifier.padding(bottom = MekaSpace.m).appear(rememberAppearance(0))) {
                Text("Review", style = MekaType.pageTitle, color = Meka.colors.textPrimary,
                    modifier = Modifier.sharedPlace(LocalPlaceTitleKey.current))
                Row(Modifier.fillMaxWidth().padding(top = MekaSpace.xs), verticalAlignment = Alignment.CenterVertically) {
                    StepButton("‹", "Previous week", v.canGoBack) { step(-1) }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(v.title, style = MekaType.cardTitle, color = Meka.colors.textPrimary)
                        Text(v.rangeLabel, style = MekaType.caption, color = Meka.colors.textSecondary)
                    }
                    StepButton("›", "Next week", v.canGoForward) { step(1) }
                }
            }
        }

        item(key = "tiles") {
            Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.m)) {
                v.tiles.chunked(2).forEachIndexed { row, pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(MekaSpace.m)) {
                        pair.forEachIndexed { i, t -> Tile(t, Modifier.weight(1f).appear(rememberAppearance(1 + row * 2 + i))) }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                v.comparedLine?.let {
                    Text(LoneWordGlue.kept(it), style = MekaType.itemMeta, color = Meka.colors.textSecondary, modifier = Modifier.appear(rememberAppearance(3)))
                }
            }
        }

        // Balance (V2): the week's time across work, family, health and self against his targets.
        balance?.let { balanceItems(it, balanceSaid, 4, setTarget, toggleTargets, countSaid, countAs, undoCount) }

        // Reflect (weekly reflection): what went well, what to drop, the one thing; the journal under it.
        reflection?.let { reflectionItems(it, reflectSaid, removedEntry, 4, reflectAct) }

        // Wins (work wins log): the week's, a field, and this quarter's.
        winsItems(wins, said, 4, addWin, removeWin, toggleQuarter)

        // Walk-through 2026-12-20 A11 (g06 5, g05 9): each section below is its label over one raised card holding all
        // its rows (ReviewRules.SECTIONS_IN_CARDS), not rows loose on the page.
        // Done
        item(key = "h-done") {
            CardSection(ReviewRules.DONE_TITLE, 4) {
                if (v.done.isEmpty()) Note(if (v.isCurrent) "Nothing ticked off yet this week." else "Nothing was ticked off that week.")
                v.done.forEach { d -> Line(d.title, d.dayLabel) }
                if (v.doneMore > 0) Note("and ${v.doneMore} more")
            }
        }

        // Habits
        if (v.habits.isNotEmpty()) item(key = "h-habits") {
            CardSection(ReviewRules.HABITS_TITLE, 5, v.habitsLine) { v.habits.forEach { h -> HabitLine(h, Modifier) } }
        }

        // Goals
        if (v.goals.isNotEmpty()) item(key = "h-goals") {
            CardSection(ReviewRules.GOALS_TITLE, 6) { v.goals.forEach { g -> GoalLine(g, Modifier) } }
        }

        // Fasting, then what closed in Lists, each under its own heading (A18 g4b 14: no "1 decision made" under Fasting).
        listOf(
            Triple("h-fasting", ReviewRules.FASTING_TITLE, listOfNotNull(v.fastingLine)),
            Triple("h-lists", ReviewRules.LISTS_TITLE, v.listsLines),
        ).filter { it.third.isNotEmpty() }.forEach { (key, title, lines) ->
            item(key = key) { CardSection(title, 7) { lines.forEach { MetaLine(it) } } }
        }

        // Still open
        if (v.stillOpen.isNotEmpty()) item(key = "h-open") {
            CardSection(ReviewRules.STILL_OPEN_TITLE, 8) {
                v.stillOpen.forEach { o -> Line(o.title, o.detail, lit = true) }
                if (v.stillOpenMore > 0) Note("and ${v.stillOpenMore} more")
            }
        }

        // Ahead
        v.aheadTitle?.let { title ->
            item(key = "h-ahead") { CardSection(title, 9) { v.aheadLines.forEach { MetaLine(it) } } }
        }

        // North star (ADR-013); the rows never counted yet, said once (walk-through 2026-11-22, A18 g4b 13).
        item(key = "h-north") {
            CardSection(ReviewRules.NORTH_STAR_TITLE, 10) {
                v.northStar.forEach { m -> NorthStarLine(m, Modifier) }
                v.northStarPendingLine?.let { line ->
                    Text(LoneWordGlue.kept(line), style = MekaType.caption, color = Meka.colors.textTertiary,
                        modifier = Modifier.padding(vertical = MekaSpace.xxs))
                }
            }
        }

        item(key = "reviewed") {
            Column(
                Modifier.fillMaxWidth().padding(top = MekaSpace.xl).appear(rememberAppearance(11)),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ReviewedCheck(v.reviewed, gold = ReviewPageGold.checkIsGold(reflecting))
                Spacer(Modifier.height(MekaSpace.xs))
                val line = v.reviewedLine
                if (v.reviewed && line != null) {
                    Text(LoneWordGlue.kept(line), style = MekaType.itemMeta, color = Meka.colors.textSecondary)
                } else {
                    val outlined = ReviewPageGold.outlined(ReviewRules.DONE_REVIEWING, reflecting)
                    val shape = RoundedCornerShape(MekaRadius.pill)
                    // Week 10 A9: the quiet outline (while Save is gold) is the strong ink, never a second gold.
                    val outlineInk = if (ReviewPageGold.OUTLINE_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary
                    Text(
                        ReviewRules.DONE_REVIEWING, style = MekaType.itemTitle, color = if (outlined) outlineInk else Meka.colors.onAccent, // type: ok (a filled button: slice 4)
                        modifier = Modifier.fillMaxWidth()
                            .semantics {
                                goldAction = ReviewPageGold.gold(ReviewRules.DONE_REVIEWING, reflecting)
                                if (outlined) litGold = ReviewPageGold.OUTLINE_IS_GOLD
                            }
                            .testTag("review-done").clip(shape)
                            .background(if (outlined) Meka.colors.background else Meka.colors.accent)
                            .border(1.dp, if (outlined) outlineInk else Meka.colors.accent, shape)
                            .clickable(role = Role.Button) { reviewDone() }.padding(horizontal = MekaSpace.l, vertical = MekaSpace.m),
                    )
                }
            }
        }
    }
}

@Composable
private fun StepButton(label: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(MekaSpace.touch).clip(CircleShape)
            .then(if (enabled) Modifier.clickable(role = Role.Button, onClickLabel = description) { onClick() } else Modifier)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        // Walk-through 2026-12-01 A16: the week's ‹ › in the page's ink, not gold.
        Text(label, style = MekaType.upNextTitle, color = if (enabled) Meka.colors.textPrimary else Meka.colors.hairline) // type: ok (a glyph: the week's ‹ ›)
    }
}

@Composable
private fun Tile(t: ReviewTile, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(MekaRadius.l)).background(Meka.colors.surfaceRaised).lightCardEdge(RoundedCornerShape(MekaRadius.l)).padding(MekaSpace.m)
            .semantics(mergeDescendants = true) {},
    ) {
        Text(t.label, style = MekaType.caption, color = Meka.colors.textTertiary)
        CountUpText(t.value, MekaType.greeting, Meka.colors.textPrimary) // type: ok (a figure: slice 4's figure style)
        t.detail?.let { Text(it, style = MekaType.caption, color = Meka.colors.textSecondary, maxLines = 2) }
    }
}

/** Review's section cards (walk-through 2026-12-20 A11) and their padded insides, for the screen tests. */
const val REVIEW_SECTION_CARD_TAG = "review-section-card"
const val REVIEW_SECTION_INSIDE_TAG = "review-section-inside"

/** A section: its label over one raised card with all its rows ([ReviewRules.SECTIONS_IN_CARDS]); [line] opens the card. */
@Composable
private fun CardSection(label: String, index: Int, line: String? = null, rows: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(MekaRadius.l)
    Column(Modifier.fillMaxWidth().padding(top = MekaSpace.l).appear(rememberAppearance(index))) {
        SectionLabel(label)
        Column(
            Modifier.padding(top = MekaSpace.xxs).fillMaxWidth().testTag(REVIEW_SECTION_CARD_TAG).clip(shape)
                .background(Meka.colors.surfaceRaised).lightCardEdge(shape)
                .padding(ReviewRules.SECTION_CARD_PAD_DP.dp).testTag(REVIEW_SECTION_INSIDE_TAG),
        ) {
            line?.let { Text(LoneWordGlue.kept(it), style = MekaType.itemMeta, color = Meka.colors.textSecondary, modifier = Modifier.padding(bottom = MekaSpace.xs)) }
            rows()
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(LoneWordGlue.kept(text), style = MekaType.itemMeta, color = Meka.colors.textTertiary, modifier = Modifier.padding(vertical = MekaSpace.xxs))
}

@Composable
private fun MetaLine(text: String) {
    Text(LoneWordGlue.kept(text), style = MekaType.itemMeta, color = Meka.colors.textSecondary, modifier = Modifier.padding(vertical = MekaSpace.xxs))
}

@Composable
private fun Line(title: String, detail: String, lit: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = MekaSpace.xxs).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MekaType.body, color = Meka.colors.textPrimary, modifier = Modifier.weight(1f))
        // Walk-through 2026-12-06 A15: a still-open row's date reads in the strong ink, not gold beside Done reviewing.
        Text(detail, style = MekaType.caption,
            color = if (!lit) Meka.colors.textTertiary else if (ReviewPageGold.OPEN_DATE_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary,
            modifier = Modifier.padding(start = MekaSpace.xs).semantics { litGold = lit && ReviewPageGold.OPEN_DATE_IS_GOLD })
    }
}

/** A habit: its name, "5 of 7 · met", and the week's days as dots (filled where ticked), in ink (week 8, A15). */
@Composable
private fun HabitLine(h: ReviewHabit, modifier: Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = MekaSpace.xs).semantics(mergeDescendants = true) {}) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(h.title, style = MekaType.rowTitle, color = Meka.colors.textPrimary, modifier = Modifier.weight(1f))
            Text(h.line, style = MekaType.itemMeta, color = if (h.met) ReviewInk.met(Meka.colors) else Meka.colors.textSecondary,
                modifier = Modifier.semantics { litGold = h.met && ReviewPageGold.MET_IS_GOLD })
        }
        Row(Modifier.padding(top = MekaSpace.xxs).clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            h.days.forEach { on ->
                Box(Modifier.size(10.dp).clip(CircleShape).background(if (on) ReviewInk.met(Meka.colors) else os.meka.android.designsystem.LightInk.emptyDot(Meka.colors, Meka.theme.isDark)).testTag("review-day-dot"))
            }
        }
    }
}

/** A goal with its bar, which fills on appear. */
@Composable
private fun GoalLine(g: ReviewGoal, modifier: Modifier) {
    val reduced = Meka.reducedMotion
    val fill = remember(g.id) { Animatable(if (reduced) g.progressPct / 100f else 0f) }
    LaunchedEffect(g.progressPct) { fill.animateTo(g.progressPct / 100f, MekaMotion.replan(reduced)) }
    Column(modifier.fillMaxWidth().padding(vertical = MekaSpace.xs).semantics(mergeDescendants = true) {}) {
        Text(g.title, style = MekaType.rowTitle, color = Meka.colors.textPrimary)
        // Walk-through 2026-12-06 A14: the empty track in the bars' ink, seen in Light.
        Box(Modifier.padding(vertical = MekaSpace.xs).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(MekaRadius.pill)).background(os.meka.android.designsystem.LightInk.barTrack(Meka.colors, Meka.theme.isDark)).testTag("review-goal-track")) {
            Box(Modifier.fillMaxWidth(fill.value.coerceIn(0f, 1f)).height(6.dp).clip(RoundedCornerShape(MekaRadius.pill)).background(ReviewInk.met(Meka.colors))
                .semantics { litGold = ReviewPageGold.MET_IS_GOLD })
        }
        Text(LoneWordGlue.kept(g.line), style = MekaType.itemMeta, color = Meka.colors.textTertiary)
    }
}

@Composable
private fun NorthStarLine(m: NorthStarMetric, modifier: Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = MekaSpace.xxs).semantics(mergeDescendants = true) {}) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(m.label, style = MekaType.body, color = Meka.colors.textPrimary, modifier = Modifier.weight(1f))
            val n = m.value?.toIntOrNull()
            if (n != null) CountUpText(n, MekaType.itemMeta, Meka.colors.textSecondary) // e.g. Interruptions
            // Not counted yet: its line says when; no lone dash (quality gate slice 61).
            else m.value?.let { Text(it, style = MekaType.itemMeta, color = Meka.colors.textSecondary) }
        }
        Text(LoneWordGlue.kept(m.line), style = MekaType.caption, color = Meka.colors.textTertiary)
    }
}

/** The check that pops when the week is reviewed (reduced motion: fades in). */
@Composable
private fun ReviewedCheck(visible: Boolean, gold: Boolean) {
    val reduced = Meka.reducedMotion
    AnimatedVisibility(
        visible = visible,
        enter = if (reduced) fadeIn(MekaMotion.appear(true))
        else scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium), initialScale = 0.6f) +
            fadeIn(MekaMotion.appear(false)),
        exit = fadeOut(MekaMotion.appear(reduced)),
    ) {
        // Walk-through 2026-12-06 A11 (g3b 3): a reviewed week shows its state, not the call to action again. The mark
        // was a filled gold pill that read as a live "Done reviewing" button; it is now words in ink with a gold check,
        // no fill and no edge, like the Mac's, and never counts as the page's gold action.
        // Week 8, A15: the check is gold only while the reflection's Save isn't showing.
        val accent = if (gold) Meka.colors.accent else Meka.colors.textPrimary
        val ink = Meka.colors.textPrimary
        val check = ReviewRules.DONE_REVIEWING_MARK.substringBefore(' ')
        val words = ReviewRules.DONE_REVIEWING_MARK.removePrefix(check)
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = accent)) { append(check) }
                append(words)
            },
            style = MekaType.itemTitle, color = ink, // type: ok (the reviewed mark stands where the filled button was: slice 4)
            modifier = Modifier.semantics { goldAction = false }.testTag("review-reviewed")
                .padding(horizontal = MekaSpace.l, vertical = MekaSpace.xs),
        )
    }
}

/**
 * The weekly review's card in Today: "Review your week" with the week in one line. It rises in at 18:00 on Sunday
 * and stays through Monday until that week is reviewed on either device; tapping it opens Review on that week.
 */
@Composable
internal fun ReviewCardTile(
    card: ReviewCard, onOpen: () -> Unit, onLater: (() -> Unit)? = null, modifier: Modifier = Modifier, titleModifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.l)).background(Meka.colors.surfaceRaised).lightCardEdge(RoundedCornerShape(MekaRadius.l))
            .clickable(role = Role.Button) { onOpen() }.padding(MekaSpace.l),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(card.title, style = MekaType.cardTitle, color = Meka.colors.textPrimary, modifier = titleModifier)
            Text(card.line, style = MekaType.itemMeta, color = Meka.colors.textSecondary, modifier = Modifier.padding(top = MekaSpace.xxs))
        }
        // Weekly reflection, slice 4: Sunday only; the card leaves (its own exit) and the heads-up comes back two hours on.
        if (onLater != null && card.laterOffered) {
            Text(
                ReviewRules.LATER_LABEL, style = MekaType.itemMeta, color = Meka.colors.accent,
                modifier = Modifier.padding(start = MekaSpace.m).clip(RoundedCornerShape(MekaRadius.pill))
                    .clickable(role = Role.Button) { onLater() }.heightIn(min = MekaSpace.touch).padding(horizontal = MekaSpace.xs).wrapContentHeight(),
            )
        }
    }
}
