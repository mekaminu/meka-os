package os.meka.android.ask

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.foundation.border
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.minTouchInPlace
import os.meka.core.domain.MoneyCheck
import os.meka.core.domain.MoneyCheckGold
import os.meka.core.domain.MoneyCheckWords
import os.meka.core.domain.MoneyCheckView
import os.meka.core.domain.MoneyIdea
import os.meka.core.domain.MoneyPlanCardGold

/**
 * Money's layout rules on Plan (Meka 2026-10-26 22:18: "it's sentences and text, not segmented, boxed, grouped… make it
 * easy on the eye"), after Spending and Bills. Every word is the core's ([MoneyPlanLayout]); this only draws it.
 *
 * Motion: the cards appear with the screen's stagger (the caller's appear); a row's line cross-fades when it changes
 * (MekaMotion.appear honours reduced motion); a row presses like every control and its sheet rises on the expand spring
 * ([MoneyDetailSheet]).
 */

/**
 * OBI'S MONEY CHECK as the mockup (README item 6, 2026-10-28): a **brass-bordered head card** with its label inside, the
 * yearly total large over "from 4 ideas" and "Written by Obi · …" with Ask Obi to look again; then the **lead idea as its
 * own card** (title · figure, why, its step, Remind me, Not for me; a tap on its title opens the payments behind it);
 * then the next ideas as one-line rows in a card (title · figure · ›), "1 more ›", and "2 put away" with Show them again.
 *
 * Motion: the cards appear with the screen's stagger (the caller's appear); the total, the by-line and the lead
 * cross-fade when they change (MekaMotion.appear honours reduced motion); the buttons press like every control.
 */
@Composable
internal fun MoneyCheckCard(
    c: MoneyCheckView, open: Boolean, modifier: Modifier = Modifier,
    onOpen: (String) -> Unit, onMore: () -> Unit, onShowAgain: () -> Unit,
    onAct: (MoneyIdea) -> Unit, onRemind: (String) -> Unit, onNotFor: (String) -> Unit,
    looking: Boolean = false, onLookAgain: (() -> Unit)? = null,
) {
    val reduced = Meka.reducedMotion
    val lead = MoneyCheck.lead(c.ideas)
    val rest = MoneyCheck.rest(c.ideas, open)
    val more = MoneyCheck.more(c.ideas.size, open)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        // Walk-through 2026-12-06 A15: a plain Money card under a grey label (it was brass-bordered under a gold one), so
        // Plan's lead button is the tab's one gold (core MoneyCheckGold).
        MoneyCard(tag = "money-check-card") {
            MoneyLabel(MoneyCheck.HEAD, modifier = Modifier.semantics { litGold = MoneyCheckGold.HEAD_IS_GOLD }.testTag("money-check-head"))
            Row(Modifier.semantics(mergeDescendants = true) { contentDescription = listOfNotNull(c.total, c.from.ifEmpty { null }).joinToString(", ") },
                verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                c.total?.let { t ->
                    Crossfade(t, animationSpec = MekaMotion.appear(reduced), label = "money-check-total") { l ->
                        Text(l, style = MekaType.greeting, color = Meka.colors.textPrimary, modifier = Modifier.testTag("money-check-total"))
                    }
                }
                if (c.from.isNotEmpty()) {
                    Text(moneyShown(c.from), style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.padding(bottom = MekaSpace.xxs))
                }
            }
            c.empty?.let { e -> Text(moneyShown(e), style = MekaType.caption, color = Meka.colors.textSecondary) }
            // Obi's wording: "Written by Obi · Sun 25 Oct" (or that he's reading them) and Ask Obi to look again.
            onLookAgain?.let { look ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                    val line = if (looking) MoneyCheckWords.LOOKING else c.by.orEmpty()
                    Crossfade(line, animationSpec = MekaMotion.appear(reduced), label = "money-check-by", modifier = Modifier.weight(1f)) { l ->
                        Text(moneyShown(l), style = MekaType.caption, color = Meka.colors.textTertiary, modifier = Modifier.testTag("money-check-by"))
                    }
                    if (!looking) {
                        Text(MoneyCheckWords.LOOK_AGAIN, style = MekaType.caption, color = Meka.colors.textPrimary,
                            modifier = Modifier.semantics { litGold = MoneyCheckGold.LINK_IS_GOLD }
                                .clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button, onClick = look)
                                .minTouch().padding(MekaSpace.xs).testTag("money-check-look-again"))
                    }
                }
            }
        }
        lead?.let { i ->
            Crossfade(i, animationSpec = MekaMotion.appear(reduced), label = "money-check-lead") { l ->
                MoneyLeadIdeaCard(l, onOpen = { onOpen(l.id) }, onAct = { onAct(l) }, onRemind = { onRemind(l.id) }, onNotFor = { onNotFor(l.id) })
            }
        }
        if (rest.isNotEmpty() || more != null || c.away != null) {
            MoneyCard(tag = "money-check-rest") {
                rest.forEach { i ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button) { onOpen(i.id) }
                            .semantics(mergeDescendants = true) { contentDescription = i.spoken }
                            .minTouch().padding(vertical = MekaSpace.xxs).testTag("money-idea-${i.id}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(MekaSpace.m),
                    ) {
                        Text(i.title, style = MekaType.body, color = Meka.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f))
                        Text(i.figure, style = MekaType.body, color = checkFigure(i.lit), maxLines = 1,
                            modifier = Modifier.semantics { litGold = MoneyCheckGold.FIGURE_IS_GOLD })
                        Text("›", style = MekaType.body, color = Meka.colors.textTertiary)
                    }
                }
                more?.let { l ->
                    Text(l, style = MekaType.itemMeta, color = Meka.colors.textPrimary,
                        modifier = Modifier.semantics { litGold = MoneyCheckGold.LINK_IS_GOLD }
                            .clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button, onClick = onMore)
                            .minTouch().testTag("money-ideas-more"))
                }
                c.away?.let { h ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                        Crossfade(h, animationSpec = MekaMotion.appear(reduced), label = "money-ideas-away", modifier = Modifier.weight(1f)) { l ->
                            Text(moneyShown(l), style = MekaType.caption, color = Meka.colors.textTertiary)
                        }
                        Text(MoneyCheck.SHOW_AGAIN, style = MekaType.caption, color = Meka.colors.textPrimary,
                            modifier = Modifier.semantics { litGold = MoneyCheckGold.LINK_IS_GOLD }
                                .clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button, onClick = onShowAgain)
                                .minTouch().padding(MekaSpace.xs).testTag("money-ideas-show-again"))
                    }
                }
            }
        }
    }
}

/**
 * An idea's figure on Obi's money check (walk-through 2026-12-06 A15): a lit one in the strong ink, an unlit one grey;
 * never gold ([MoneyCheckGold.FIGURE_IS_GOLD]).
 */
@Composable
private fun checkFigure(lit: Boolean): Color = if (lit) Meka.colors.textPrimary else Meka.colors.textSecondary

/**
 * The lead idea as its own card: its title (a tap opens the payments behind it) and figure, why, then its step in the
 * app (when it has one), Remind me and Not for me, as the mockup.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MoneyLeadIdeaCard(i: MoneyIdea, onOpen: () -> Unit, onAct: () -> Unit, onRemind: () -> Unit, onNotFor: () -> Unit) {
    MoneyCard(tag = "money-check-lead") {
        Row(
            // Walk-through 2026-11-15 A4: no rounded clip on the row itself; its corners cut the figure's last letter at
            // the top right and a second line's first letter at the bottom left.
            // Walk-through 2026-12-01 A21: a one-line title took taps on its own line (about 24 dp); the row now takes a
            // whole 48 dp tap in place, bleeding into the card's gaps, so nothing under it moves.
            Modifier.fillMaxWidth().minTouchInPlace().clickable(role = Role.Button, onClick = onOpen)
                .semantics(mergeDescendants = true) { contentDescription = i.spoken }.testTag("money-idea-${i.id}")
                .wrapContentHeight(),
            horizontalArrangement = Arrangement.spacedBy(MekaSpace.m),
        ) {
            Text(i.title, style = MekaType.itemTitle, color = Meka.colors.textPrimary, modifier = Modifier.weight(1f))
            Text(i.figure, style = MekaType.itemTitle, color = checkFigure(i.lit), maxLines = 1,
                modifier = Modifier.semantics { litGold = MoneyCheckGold.FIGURE_IS_GOLD })
        }
        // Walk-through 2026-11-22, A22: why breaks at its dot where it wraps, so its last sentence never sends "in October ·
        // 10 days to go." down whole and leaves "£191.75 so far" ending a line three quarters across (the open Fold).
        os.meka.android.designsystem.DotListText(i.why, style = MekaType.caption, color = Meka.colors.textSecondary,
            modifier = Modifier.testTag("money-lead-why"), glue = ::moneyShown)
        // Walk-through A27: on the cover Not for me wraps under the pills; its word starts on the card's text line (it
        // sat 8 dp in, under nothing), and beside a pill it keeps the pills' own 8 dp gap.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            i.act?.let { a -> IdeaPill(a, Meka.colors.textPrimary, "money-lead-act", onAct) }
            IdeaPill(MoneyCheck.REMIND, Meka.colors.textPrimary, "money-lead-remind", onRemind)
            Box(Modifier.clip(RoundedCornerShape(MekaRadius.pill)).clickable(role = Role.Button, onClick = onNotFor)
                .minTouch().testTag("money-lead-not-for-me"), contentAlignment = Alignment.Center) {
                Text(MoneyCheck.NOT_FOR_ME, style = MekaType.itemMeta, color = Meka.colors.textTertiary,
                    modifier = Modifier.padding(end = MekaSpace.xs).testTag(TAG_NOT_FOR_ME_WORD))
            }
        }
    }
}

/**
 * An idea's sheet: its title and figure, why (two short sentences), THE PAYMENTS BEHIND IT as rows (who · when ·
 * amount), then its step in the app (when it has one), Remind me and Not for me.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MoneyIdeaDetails(i: MoneyIdea, onAct: () -> Unit, onRemind: () -> Unit, onNotFor: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = i.spoken }.testTag("money-idea-head"),
            horizontalArrangement = Arrangement.spacedBy(MekaSpace.m)) {
            Text(i.title, style = MekaType.itemTitle, color = Meka.colors.textPrimary, modifier = Modifier.weight(1f))
            Text(i.figure, style = MekaType.itemTitle, color = checkFigure(i.lit),
                modifier = Modifier.semantics { litGold = MoneyCheckGold.FIGURE_IS_GOLD }.testTag("money-idea-figure"))
        }
        // A28 slice 5: no lone "year."; A22: why breaks at its dot where it wraps ("… so far in October / 10 days to go.").
        os.meka.android.designsystem.DotListText(i.why, style = MekaType.body, color = Meka.colors.textSecondary,
            modifier = Modifier.testTag("money-idea-why"), glue = ::moneyShown)
        if (i.behind.isNotEmpty()) {
            Text(moneyShown(MoneyCheck.BEHIND), style = MekaType.caption, color = Meka.colors.textTertiary, modifier = Modifier.padding(top = MekaSpace.xs))
            // Walk-through A26: the rows sit flush with the heading, so their names start under the title and their amounts
            // end under the figure (they were inset by a card's padding), then "and 6 more" when the list stops short.
            Column(Modifier.fillMaxWidth().testTag("money-idea-behind"), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                i.behind.forEach { p ->
                    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "${p.label}, ${p.date}, ${p.amount}" }
                        .testTag("money-idea-pay"), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(p.label, style = MekaType.body, color = Meka.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(p.date, style = MekaType.caption, color = Meka.colors.textTertiary)
                        }
                        Text(p.amount, style = MekaType.body, color = Meka.colors.textPrimary, modifier = Modifier.testTag("money-idea-pay-amount"))
                    }
                }
                i.behindMore?.let { m -> Text(m, style = MekaType.caption, color = Meka.colors.textTertiary, modifier = Modifier.testTag("money-idea-more")) }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
            modifier = Modifier.padding(top = MekaSpace.xs)) {
            i.act?.let { a -> IdeaPill(a, Meka.colors.textPrimary, "money-idea-act", onAct) }
            IdeaPill(MoneyCheck.REMIND, Meka.colors.textPrimary, "money-idea-remind", onRemind)
            // As the lead card's: a quiet word, its first letter on the line where it starts (walk-through A26, A27).
            Box(Modifier.clip(RoundedCornerShape(MekaRadius.pill)).clickable(role = Role.Button, onClick = onNotFor)
                .minTouch().testTag("money-idea-not-for-me"), contentAlignment = Alignment.Center) {
                Text(MoneyCheck.NOT_FOR_ME, style = MekaType.itemMeta, color = Meka.colors.textTertiary,
                    modifier = Modifier.padding(end = MekaSpace.xs).testTag(TAG_NOT_FOR_ME_WORD))
            }
        }
    }
}

/** The drawn word of an idea's Not for me (the lead card's and the sheet's), for the screen tests' edge checks. */
internal const val TAG_NOT_FOR_ME_WORD = "money-not-for-me-word"

/** A small pill (the mockup's 13 px buttons) drawn inside a 48 dp target. */
@Composable
private fun IdeaPill(label: String, color: Color, tag: String, onClick: () -> Unit) {
    // Walk-through 2026-12-06 A15: an idea's step and Remind me are both in the strong ink, never gold.
    Box(Modifier.clip(RoundedCornerShape(MekaRadius.pill)).clickable(role = Role.Button, onClick = onClick).minTouch()
        .semantics { litGold = MoneyCheckGold.ACT_IS_GOLD }.testTag(tag),
        contentAlignment = Alignment.Center) {
        Text(label, style = MekaType.itemMeta, color = color,
            modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.surfaceRaised)
                .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs))
    }
}

/**
 * A small choice chip (What if I save's months and rates; the mockup's 13 px chips): the drawn pill is the text plus
 * 8 dp, the tap target still 48 dp; the chosen one fills with the accent (the appear tween, snapped with reduced motion).
 * With [gold] false (walk-through 2026-12-06 A15, Plan's Clear my cards order) the chosen one is the raised fill ringed
 * in the strong ink with strong words, so the page's lead button stays its one gold; the chip says so for the checks.
 */
@Composable
internal fun MoneyChip(label: String, on: Boolean, tag: String, description: String = label, gold: Boolean = true, onClick: () -> Unit) {
    val reduced = Meka.reducedMotion
    // Walk-through 2026-12-13 A3: with [gold] false only the chosen chip is filled; the other is clear, hairline-ringed,
    // in the secondary words, so a filled chip never reads as chosen when it isn't.
    val clearOff = !gold && !on && !MoneyPlanCardGold.ORDER_CHIP_UNCHOSEN_IS_FILLED
    val fill by animateColorAsState(when { on && gold -> Meka.colors.accent; clearOff -> Meka.colors.surfaceRaised.copy(alpha = 0f); else -> Meka.colors.surfaceRaised }, MekaMotion.appear(reduced), label = "$tag-fill")
    val ink by animateColorAsState(when { on && gold -> Meka.colors.onAccent; clearOff -> Meka.colors.textSecondary; else -> Meka.colors.textPrimary }, MekaMotion.appear(reduced), label = "$tag-ink")
    val ring by animateColorAsState(when { on && !gold -> Meka.colors.textPrimary; clearOff -> Meka.colors.hairline; else -> Meka.colors.textPrimary.copy(alpha = 0f) }, MekaMotion.appear(reduced), label = "$tag-ring")
    Box(Modifier.testTag(tag).clip(RoundedCornerShape(MekaRadius.pill)).clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = description; if (on) stateDescription = "Selected" }
        .then(if (gold) Modifier else Modifier.semantics { litGold = false }).minTouch(),
        contentAlignment = Alignment.Center) {
        Text(label, style = MekaType.caption, color = ink, maxLines = 1,
            modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill)).background(fill)
                .then(if (gold) Modifier else Modifier.border(1.dp, ring, RoundedCornerShape(MekaRadius.pill)))
                .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs))
    }
}

/**
 * One row inside a Plan card that opens a sheet (What if…, Set a challenge): its name over a short line (in the accent
 * when [lit]) and a chevron. Layout rule (e): fields live in the sheet, never open on the page.
 */
@Composable
internal fun MoneyLinkRow(title: String, line: String, lit: Boolean, tag: String, onOpen: () -> Unit) {
    val reduced = Meka.reducedMotion
    Row(
        Modifier.fillMaxWidth().padding(top = MekaSpace.xs).clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button, onClick = onOpen)
            .semantics(mergeDescendants = true) { contentDescription = "$title, $line" }
            .minTouch().padding(vertical = MekaSpace.xxs).testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(MekaSpace.m),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MekaType.body, color = Meka.colors.textPrimary, maxLines = 1)
            Crossfade(line, animationSpec = MekaMotion.appear(reduced), label = "$tag-line") { l ->
                Text(l, style = MekaType.caption, color = if (lit) Meka.colors.accent else Meka.colors.textSecondary, maxLines = 1)
            }
        }
        Text("›", style = MekaType.body, color = Meka.colors.textTertiary)
    }
}
