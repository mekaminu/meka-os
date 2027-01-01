package os.meka.android.today

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import os.meka.android.ask.tagInk
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.minTouch
import os.meka.core.domain.TagFilterChip
import os.meka.core.domain.TagPill
import os.meka.core.domain.TaskTagRules

/** A task row's tag pill, and the filter row's chips (screen tests). */
const val TAG_PILL_TAG = "tag-pill"
fun tagFilterChipTag(tagId: String?): String = "tag-filter-${tagId ?: "all"}"
const val TAG_FILTER_ROW_TAG = "tag-filter-row"

/**
 * Coloured tags, slice 3 (Meka 2027-01-01 10:46: "so I can see them on the Today view after they are added"): the tag
 * on a task row, a 6 dp dot in the tag's colour and its name in caption size on a faint tint of the same colour. It
 * never takes the gold (gold stays for what can be tapped), and it is not a tap of its own: the row opens as before.
 */
@Composable
fun TaskTagPillView(pill: TagPill, modifier: Modifier = Modifier) {
    val reduced = Meka.reducedMotion
    // A recolour blends rather than jumps (catalogue: appear).
    val ink by animateColorAsState(tagInk(pill.colour), MekaMotion.appear(reduced), label = "tag-pill-ink")
    Row(
        modifier.clip(RoundedCornerShape(MekaRadius.pill)).background(ink.copy(alpha = PILL_TINT))
            .padding(horizontal = MekaSpace.xs)
            .semantics(mergeDescendants = true) { contentDescription = "${pill.name} tag" }
            .testTag(TAG_PILL_TAG),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
    ) {
        Box(Modifier.size(6.dp).clip(CircleShape).background(ink))
        Text(pill.name, style = MekaType.caption, color = Meka.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * The pill where a tag may come and go: it fades in when a tag is set and out when it is taken off (catalogue: appear;
 * reduced motion: at once). The last pill is kept while it fades out, so the name doesn't vanish before the pill does.
 */
@Composable
fun TaskTagPillSlot(pill: TagPill?, modifier: Modifier = Modifier) {
    val reduced = Meka.reducedMotion
    val last = remember { arrayOfNulls<TagPill>(1) }
    if (pill != null) last[0] = pill
    AnimatedVisibility(
        visible = pill != null,
        enter = fadeIn(MekaMotion.appear(reduced)),
        exit = fadeOut(MekaMotion.appear(reduced)),
        modifier = modifier,
    ) { (pill ?: last[0])?.let { TaskTagPillView(it) } }
}

/**
 * The filter row over the Day list ("All · Office · Home · …"): each chip a whole 48 dp tap, the lit one wearing the
 * strong ink's edge as the list's other picked chips do (not gold); a tag's chip leads with its dot. Scrolls sideways
 * when his tags don't fit. Light haptic on a pick is the caller's.
 */
@Composable
fun TagFilterRow(chips: List<TagFilterChip>, onPick: (String?) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.horizontalScroll(rememberScrollState()).testTag(TAG_FILTER_ROW_TAG),
        horizontalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        chips.forEach { c -> TagFilterChipView(c) { onPick(c.tagId) } }
    }
}

@Composable
private fun TagFilterChipView(chip: TagFilterChip, onClick: () -> Unit) {
    val reduced = Meka.reducedMotion
    val edge by animateColorAsState(
        if (chip.selected) Meka.colors.textPrimary else Meka.colors.surfaceRaised, MekaMotion.appear(reduced), label = "tag-chip-edge",
    )
    Row(
        Modifier.testTag(tagFilterChipTag(chip.tagId))
            .semantics { contentDescription = TaskTagRules.chipSpoken(chip); selected = chip.selected }
            .clip(RoundedCornerShape(MekaRadius.pill)).clickable(role = Role.Tab) { onClick() }.minTouch()
            .clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.surfaceRaised)
            .border(1.dp, edge, RoundedCornerShape(MekaRadius.pill))
            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
    ) {
        chip.colour?.let { Box(Modifier.size(6.dp).clip(CircleShape).background(tagInk(it))) }
        Text(chip.label, style = MekaType.caption, maxLines = 1,
            color = if (chip.selected) Meka.colors.textPrimary else Meka.colors.textSecondary)
    }
}

/** How strong the pill's tint of its own colour is: faint, so the name reads in the secondary ink on it. */
private const val PILL_TINT = 0.16f
