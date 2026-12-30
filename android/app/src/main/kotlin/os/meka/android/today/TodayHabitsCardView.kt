package os.meka.android.today

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.lightCardEdge
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.minTouchSquare
import os.meka.android.goals.HabitKindIcon
import os.meka.core.domain.TodayCard
import os.meka.core.domain.TodayHabitsCard
import os.meka.core.domain.TodayHabitsRow
import os.meka.core.domain.TodayHabitsRules

/** The tags the screen tests find the card by. */
const val TODAY_HABITS_TAG = "today-habits"
const val TODAY_HABITS_UNDO_TAG = "today-habits-undo"
fun todayHabitsKeepTag(id: String) = "today-habits-keep-$id"
fun todayHabitsMissTag(id: String) = "today-habits-miss-$id"
fun todayHabitsListTag(name: String) = "today-habits-list-$name"

/**
 * Goals with habits, step 5: Today's Habits card under Up next (design `docs/design/habits/TodayHabits.dc.html`,
 * approved by Meka 2026-12-30). "Habits" with "2 of 5", See all (opens Habits), a switch between the lists with habits
 * today, a bar of kept (green) and missed (red), then the next three to mark, each with its kind tile, its line, a cross
 * (missed) and a tick (kept or done), and a foot saying how many are left, with Undo for the last mark. A marked row
 * folds away and the next rises in; the bar grows on the complete spring; a finished list folds its rows and its foot
 * turns green. Nothing on it is gold (Today keeps its one gold, the lead). Reduced motion: cross-fades only.
 */
@Composable
internal fun TodayHabitsCardView(
    card: TodayHabitsCard,
    canUndo: Boolean,
    pick: (list: String) -> Unit,
    mark: (row: TodayHabitsRow, kept: Boolean) -> Unit,
    undo: () -> Unit,
    seeAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduced = Meka.reducedMotion
    val colors = Meka.colors
    val shape = RoundedCornerShape(MekaRadius.l)
    Column(
        modifier.fillMaxWidth().clip(shape).background(todayCardFill(TodayCard.HABITS)).lightCardEdge(shape)
            .animateContentSize(MekaMotion.replan(reduced)).testTag(TODAY_HABITS_TAG),
    ) {
        // The head: Habits, "2 of 5" and See all ›.
        Row(
            Modifier.fillMaxWidth().padding(start = MekaSpace.m, end = MekaSpace.xs, top = MekaSpace.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs),
        ) {
            Text(TodayHabitsRules.TITLE, style = MekaType.upNextCardTitle, color = colors.textPrimary, modifier = Modifier.semantics { heading() })
            Text(
                card.count, style = MekaType.captionStrong, color = colors.textSecondary,
                modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill)).background(colors.track)
                    .padding(horizontal = MekaSpace.xs, vertical = MekaSpace.xxs).semantics { contentDescription = card.countLabel },
            )
            Box(Modifier.weight(1f))
            Text(
                TodayHabitsRules.SEE_ALL, style = MekaType.caption, color = colors.textSecondary,
                modifier = Modifier.clip(RoundedCornerShape(MekaRadius.s)).clickable(role = Role.Button) { seeAll() }
                    .minTouch().padding(horizontal = MekaSpace.xs)
                    .semantics { contentDescription = TodayHabitsRules.SEE_ALL_LABEL }.testTag("today-habits-see-all"),
            )
        }
        Column(Modifier.padding(horizontal = MekaSpace.m), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            if (card.showsSwitch) ListSwitch(card, pick)
            KeptBar(card, reduced)
        }
        // The next three to mark: a marked one folds away and the next rises in.
        Column(Modifier.padding(horizontal = MekaSpace.m, vertical = MekaSpace.xxs)) {
            for (r in card.rows) key(r.id) { HabitRow(r, mark) }
        }
        // The foot: what's left (green once finished), and Undo for the last mark.
        Box(Modifier.fillMaxWidth().height(1.dp).background(colors.hairline))
        Row(
            Modifier.fillMaxWidth().padding(start = MekaSpace.m, end = MekaSpace.xs).heightIn(min = MekaSpace.touch),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedContent(
                card.foot, Modifier.weight(1f),
                transitionSpec = { fadeIn(MekaMotion.appear(reduced)) togetherWith fadeOut(MekaMotion.appear(reduced)) },
                label = "habits-foot",
            ) { foot ->
                Text(foot, style = MekaType.caption, color = if (card.finished) colors.success else colors.textSecondary)
            }
            AnimatedVisibility(canUndo, enter = fadeIn(MekaMotion.appear(reduced)), exit = fadeOut(MekaMotion.appear(reduced))) {
                Text(
                    TodayHabitsRules.UNDO, style = MekaType.captionStrong, color = colors.textPrimary,
                    modifier = Modifier.clip(RoundedCornerShape(MekaRadius.s)).clickable(role = Role.Button) { undo() }
                        .minTouch().padding(horizontal = MekaSpace.xs).testTag(TODAY_HABITS_UNDO_TAG),
                )
            }
        }
    }
}

/** Morning · All day · Night time (and his own lists with habits today): the shown one raised. */
@Composable
private fun ListSwitch(card: TodayHabitsCard, pick: (String) -> Unit) {
    val colors = Meka.colors
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.pill)).background(colors.track).padding(MekaSpace.xxs),
        horizontalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        for (l in card.lists) {
            Box(
                Modifier.weight(1f).heightIn(min = MekaSpace.touch).clip(RoundedCornerShape(MekaRadius.pill))
                    .background(if (l.selected) colors.surfaceRaised else Color.Transparent)
                    .clickable(role = Role.Tab) { if (!l.selected) pick(l.name) }
                    .semantics { selected = l.selected }.testTag(todayHabitsListTag(l.name)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    l.name, style = if (l.selected) MekaType.captionStrong else MekaType.caption,
                    color = if (l.selected) colors.textPrimary else colors.textSecondary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** The 4 dp bar: kept in green, then missed in red, on the track; each share grows on the complete spring. */
@Composable
private fun KeptBar(card: TodayHabitsCard, reduced: Boolean) {
    val colors = Meka.colors
    val kept by animateFloatAsState(card.keptShare, MekaMotion.complete(reduced), label = "habits-kept")
    val missed by animateFloatAsState(card.missedShare, MekaMotion.complete(reduced), label = "habits-missed")
    Canvas(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(colors.track)) {
        val k = size.width * kept.coerceIn(0f, 1f)
        val m = size.width * missed.coerceIn(0f, 1f - kept.coerceIn(0f, 1f))
        if (k > 0f) drawRect(colors.success, size = size.copy(width = k))
        if (m > 0f) drawRect(colors.critical, topLeft = Offset(k, 0f), size = size.copy(width = m))
    }
}

@Composable
private fun HabitRow(r: TodayHabitsRow, mark: (TodayHabitsRow, Boolean) -> Unit) {
    val colors = Meka.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = 58.dp).testTag("today-habits-row-${r.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        HabitKindIcon(r.avoid)
        Column(Modifier.weight(1f)) {
            Text(r.name, style = MekaType.taskTitle, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(r.meta, style = MekaType.caption, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        MarkButton(r.missLabel, colors.critical, kept = false, Modifier.testTag(todayHabitsMissTag(r.id))) { mark(r, false) }
        MarkButton(r.keepLabel, colors.success, kept = true, Modifier.testTag(todayHabitsKeepTag(r.id))) { mark(r, true) }
    }
}

/** A 44 dp ringed circle with a cross (missed) or a tick (kept), drawn in [ink]. */
@Composable
private fun MarkButton(label: String, ink: Color, kept: Boolean, modifier: Modifier, onClick: () -> Unit) {
    // The 44 dp circle sits in a whole 48 × 48 tap, as Habits' circle does.
    Box(
        modifier.clip(CircleShape).clickable(role = Role.Button) { onClick() }
            .semantics { contentDescription = label }.minTouchSquare(),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).border(1.5.dp, ink.copy(alpha = 0.6f), CircleShape), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(17.dp)) {
                val w = 2.4.dp.toPx()
                val s = size.minDimension
                if (kept) {
                    drawLine(ink, Offset(s * 0.2f, s * 0.52f), Offset(s * 0.42f, s * 0.72f), w, StrokeCap.Round)
                    drawLine(ink, Offset(s * 0.42f, s * 0.72f), Offset(s * 0.8f, s * 0.3f), w, StrokeCap.Round)
                } else {
                    drawLine(ink, Offset(s * 0.25f, s * 0.25f), Offset(s * 0.75f, s * 0.75f), w, StrokeCap.Round)
                    drawLine(ink, Offset(s * 0.75f, s * 0.25f), Offset(s * 0.25f, s * 0.75f), w, StrokeCap.Round)
                }
            }
        }
    }
}
