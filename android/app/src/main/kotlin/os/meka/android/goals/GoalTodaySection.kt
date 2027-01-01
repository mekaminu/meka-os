package os.meka.android.goals

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.core.domain.GoalItem
import os.meka.core.domain.GoalToday
import os.meka.core.domain.GoalTodayHabit
import os.meka.core.domain.GoalTodayRules
import os.meka.core.domain.HabitMark

/** The tags the screen tests find a goal's day by. */
const val GOAL_TODAY_LINE_TAG = "goal-today-line"
const val GOAL_TODAY_ADD_HABIT_TAG = "goal-today-add-habit"

/** What a goal's open card needs for its day (Goals with habits, step 4). */
internal class GoalTodayActions(
    /** Reads the goal's day again; called whenever [key] changes. */
    val load: suspend () -> GoalToday,
    /** The goals view and Today as shown, so a tick or a done task reads the day again. */
    val key: Any?,
    /** Ticks (or unticks) a habit for today, instantly ([HabitTaps]). */
    val tick: (String, Boolean) -> Unit,
    /** Opens "+ Habit towards this". */
    val addHabit: () -> Unit,
)

/**
 * Goals with habits, step 4: inside a goal's open card, what it asks of today. "Today for this goal: 3 habits · 1 task",
 * its habits with the tick (today's mark) and the week's dots as on Goals' habit rows, its open tasks with their day
 * (today's first), and "+ Habit towards this". The line cross-fades as it changes; the dots glide (catalogue: replan).
 */
@Composable
internal fun GoalTodaySection(g: GoalItem, actions: GoalTodayActions) {
    val day by produceState(GoalToday.empty(g.id), g.id, actions.key) {
        value = runCatching { actions.load() }.getOrDefault(value)
    }
    val reduced = Meka.reducedMotion
    Column(
        Modifier.fillMaxWidth().padding(horizontal = MekaSpace.xs).animateContentSize(MekaMotion.replan(reduced)),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        AnimatedContent(
            day.line,
            transitionSpec = { fadeIn(MekaMotion.appear(reduced)) togetherWith fadeOut(MekaMotion.appear(reduced)) },
            label = "goal-today-line",
        ) { line ->
            Text(line, style = MekaType.itemMeta, color = Meka.colors.textPrimary, modifier = Modifier.testTag(GOAL_TODAY_LINE_TAG))
        }
        if (day.habits.isNotEmpty()) {
            Label(GoalTodayRules.HABITS_LABEL)
            day.habits.forEach { h -> HabitLine(h) { actions.tick(h.id, h.today != HabitMark.DONE) } }
        }
        if (day.tasks.isNotEmpty()) {
            Label(GoalTodayRules.TASKS_LABEL)
            day.tasks.forEach { t ->
                Row(
                    Modifier.fillMaxWidth().padding(vertical = MekaSpace.xxs).semantics(mergeDescendants = true) {}
                        .testTag("goal-today-task-${t.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(t.title, style = MekaType.rowTitle, color = Meka.colors.textPrimary, modifier = Modifier.weight(1f, fill = false))
                    // Coloured tags, slice 4: the task's tag as its pill after the title (fades in when set).
                    os.meka.android.today.TaskTagPillSlot(t.tag, Modifier.padding(start = MekaSpace.xs))
                    Spacer(Modifier.weight(1f).widthIn(min = MekaSpace.xs))
                    Text(t.whenLine, style = MekaType.itemMeta, color = if (t.onToday) Meka.colors.textPrimary else Meka.colors.textSecondary)
                }
            }
            day.moreTasks?.let { Text(it, style = MekaType.caption, color = Meka.colors.textTertiary) }
        }
        GoalAddRowView(GoalTodayRules.addHabitRow, Modifier.testTag(GOAL_TODAY_ADD_HABIT_TAG), gold = false, inCard = true) { actions.addHabit() }
    }
}

@Composable
private fun Label(text: String) {
    Text(text.uppercase(), style = MekaType.sectionLabel, color = Meka.colors.textTertiary,
        modifier = Modifier.padding(top = MekaSpace.xs).semantics { heading() })
}

/** A habit under its goal: the tick (today), its name with today's mark, and the week's dots. */
@Composable
private fun HabitLine(h: GoalTodayHabit, tick: () -> Unit) {
    Row(Modifier.fillMaxWidth().testTag("goal-today-habit-${h.id}"), verticalAlignment = Alignment.CenterVertically) {
        TickCircle(h.today == HabitMark.DONE, h.title, tick)
        Spacer(Modifier.width(MekaSpace.xs))
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = h.spoken }) {
            Text(h.title, style = MekaType.rowTitle, color = Meka.colors.textPrimary)
            Text(
                h.markLine, style = MekaType.itemMeta,
                color = when (h.today) {
                    HabitMark.DONE -> Meka.colors.success
                    HabitMark.MISSED -> Meka.colors.critical
                    HabitMark.CLEAR -> Meka.colors.textSecondary
                },
            )
        }
        Spacer(Modifier.width(MekaSpace.xs))
        WeekDots(h.dots, h.spoken, h.id, tag = "goal-today")
    }
}
