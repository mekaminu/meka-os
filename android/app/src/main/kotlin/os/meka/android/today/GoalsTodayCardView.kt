package os.meka.android.today

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.SmallPill
import os.meka.android.goals.TickCircle
import os.meka.core.domain.GoalsTodayCard
import os.meka.core.domain.GoalsTodayRow
import os.meka.core.domain.GoalsTodayRules

/** The tags the screen tests find the card by. */
const val GOALS_TODAY_TAG = "goals-today"
const val GOALS_TODAY_KEEP_ALL_TAG = "goals-today-keep-all"

/**
 * Goals with habits, step 5: "From your goals today" at the top of today's Day list. The habits his goals ask of today
 * under their list's name (Morning, All day, Night time), then "Next for each goal"; each row has Keep and Drop, the
 * head has Keep all. Kept habits stay below with their tick until marked. Rows leave with the list's item motion and
 * the card resizes on the replan spring; the line cross-fades. Reduced motion: cross-fades only.
 */
@Composable
internal fun GoalsTodayCardView(
    card: GoalsTodayCard,
    choose: (keys: List<String>, keep: Boolean) -> Unit,
    tick: (habitId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val reduced = Meka.reducedMotion
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised)
            .padding(MekaSpace.m).animateContentSize(MekaMotion.replan(reduced)).testTag(GOALS_TODAY_TAG),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(card.title, style = MekaType.cardTitle, color = Meka.colors.textPrimary, modifier = Modifier.semantics { heading() })
                AnimatedContent(
                    card.line,
                    transitionSpec = { fadeIn(MekaMotion.appear(reduced)) togetherWith fadeOut(MekaMotion.appear(reduced)) },
                    label = "goals-today-line",
                ) { line -> Text(line, style = MekaType.itemMeta, color = Meka.colors.textSecondary) }
            }
            if (card.open.size > 1) SmallPill(
                GoalsTodayRules.KEEP_ALL, Meka.colors.textPrimary, "Keep all ${card.open.size} for today",
                Modifier.testTag(GOALS_TODAY_KEEP_ALL_TAG), fill = Meka.colors.surface,
            ) { choose(card.keys, true) }
        }
        var section: String? = null
        card.open.forEach { r ->
            if (r.section != section) {
                section = r.section
                Text(r.section.uppercase(), style = MekaType.sectionLabel, color = Meka.colors.textTertiary,
                    modifier = Modifier.padding(top = MekaSpace.xs).semantics { heading() })
            }
            OpenRow(r, choose)
        }
        if (card.kept.isNotEmpty()) {
            Text("KEPT FOR TODAY", style = MekaType.sectionLabel, color = Meka.colors.textTertiary,
                modifier = Modifier.padding(top = MekaSpace.xs).semantics { heading() })
            card.kept.forEach { r ->
                Row(Modifier.fillMaxWidth().testTag("goals-today-kept-${r.id}"), verticalAlignment = Alignment.CenterVertically) {
                    TickCircle(r.done, r.title) { tick(r.id) }
                    Spacer(Modifier.width(MekaSpace.xs))
                    Column(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = r.spoken }) {
                        Text(r.title, style = MekaType.body, color = Meka.colors.textPrimary)
                        Text(r.detail, style = MekaType.itemMeta, color = if (r.missed) Meka.colors.critical else Meka.colors.textSecondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun OpenRow(r: GoalsTodayRow, choose: (List<String>, Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().testTag("goals-today-row-${r.id}"), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = r.spoken }) {
            Text(r.title, style = MekaType.body, color = Meka.colors.textPrimary)
            Text(r.detail, style = MekaType.itemMeta, color = Meka.colors.textSecondary)
        }
        Spacer(Modifier.width(MekaSpace.xs))
        SmallPill(GoalsTodayRules.DROP, Meka.colors.textSecondary, "Drop ${r.title} for today", compact = true, fill = Meka.colors.surface) {
            choose(listOf(r.key), false)
        }
        SmallPill(GoalsTodayRules.KEEP, Meka.colors.textPrimary, "Keep ${r.title} for today", Modifier.testTag("goals-today-keep-${r.id}"),
            compact = true, fill = Meka.colors.surface) { choose(listOf(r.key), true) }
    }
}
