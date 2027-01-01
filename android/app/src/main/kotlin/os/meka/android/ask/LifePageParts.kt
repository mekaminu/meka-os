package os.meka.android.ask

import os.meka.android.designsystem.sheetEdge
import os.meka.android.designsystem.lightCardEdge

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.referentialEqualityPolicy
import androidx.compose.runtime.remember
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.MotionMath
import os.meka.core.domain.AddChoice
import os.meka.core.domain.DotBreak
import os.meka.core.domain.LifePageRules
import os.meka.core.domain.PageCard
import os.meka.core.domain.PageInk
import os.meka.core.domain.PageRow
import os.meka.core.domain.PageTile

/**
 * Every page under Ask in one shape (approved 2026-11-11, `docs/design/look/LifePage.dc.html`): the title with an ⓘ
 * that unfolds what the page does, one gold + Add, three number tiles, then cards of at most five rows. The pieces
 * here draw a [os.meka.core.domain.LifePageView]; each page keeps what its rows and + Add's choices do.
 *
 * Motion: the ⓘ's words unfold on the expand spring; rows arrive with the page's item motion; the sheets' scrim fades
 * and the sheet rises on the expand spring. Reduced motion: cross-fades.
 */
const val LIFE_ADD_SHEET_TAG = "life-add-sheet"

/** The room between a Life page title's last letter and its ⓘ circle (walk-through 2026-11-22 A22). */
internal val LIFE_INFO_SPACE = 6.dp

/**
 * A page title's size (found and fixing, week 8, A7: "Life admin / hour", "Emergency / card" and "What Navilife / knows"
 * took two Display lines once + Add was there). It tries [LifePageRules.titleFits] in order: the title steps down from
 * the page title (28) to the card title (17) on one line, and only a title too long for that takes two lines, from the page size
 * down again. Each try is a real layout in the title's room, so the size drawn is the first that fits.
 */
internal object LifeTitleAutoSize : TextAutoSize {
    private val fits = LifePageRules.titleFits(
        maxSp = MekaType.pageTitle.fontSize.value.toInt(), minSp = MekaType.cardTitle.fontSize.value.toInt(),
    )

    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        for (f in fits) {
            val r = performLayout(constraints, text, f.sp.sp)
            if (r.lineCount <= f.lines && !r.hasVisualOverflow) return f.sp.sp
        }
        return fits.last().sp.sp
    }

    override fun equals(other: Any?): Boolean = other === this
    override fun hashCode(): Int = fits.hashCode()
}

/**
 * The title row: the page's title (with [titleModifier]'s shared motion), the ⓘ and + Add; the ⓘ's words under it.
 * [quietAdd] while + Add can't do its job yet (Family not connected) or another button leads (Calendars' Reconnect): it
 * is outlined. [emptyCardAdds] while the page is
 * blank and its empty card's button is the one add: + Add isn't drawn ([LifePageRules.addShown], walk-through 2026-12-06
 * A15), fading in on the appear timing with the first thing added.
 */
@Composable
internal fun LifePageHeader(
    title: String, info: String, infoOpen: Boolean, titleModifier: Modifier = Modifier,
    quietAdd: Boolean = false,
    emptyCardAdds: Boolean = false,
    /** False where the title sits beside something (a course's ring): the page draws [LifePageInfo] itself, at its full width. */
    infoHere: Boolean = true,
    /** Room the open help card keeps under itself (Tomorrow's, week 9 A10); it folds away with the card. */
    infoBelow: androidx.compose.ui.unit.Dp = 0.dp,
    onInfo: () -> Unit, onAdd: (() -> Unit)?,
) {
    val reduced = Meka.reducedMotion
    // The title's laid-out lines (BasicText reports them as it measures), so a two-line title's ⓘ can follow its last line
    // rather than the row's end. Held as state the row's measure reads: a new title of the same size is re-measured on its
    // own, without the row, and the new lines must still move the circle.
    val titleLines = remember { mutableStateOf<TextLayoutResult?>(null, referentialEqualityPolicy()) }
    Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // The title and its ⓘ take what + Add leaves (walk-through 2026-11-15 A11: "Emergency card" and "What Navilife
            // knows" pushed + Add to "+ A" or off the closed Fold); a long title steps down on one line, then wraps ([LifeTitleAutoSize]).
            // Walk-through 2026-11-15 A20: the ⓘ is a whole 48 × 48 tap round its drawn 24 dp circle, laid over the room
            // either side of it, so the circle sits where it's drawn; the title steps down to keep its one line.
            Layout(
                content = {
                    BasicText(
                        title, style = MekaType.pageTitle.copy(color = Meka.colors.textPrimary), maxLines = 2,
                        autoSize = LifeTitleAutoSize, // type: ok (steps down to the card title on one line, then wraps)
                        onTextLayout = { titleLines.value = it },
                        modifier = Modifier.then(titleModifier).semantics { heading() },
                    )
                    Box(
                        Modifier.size(MekaSpace.touch).clip(CircleShape).clickable(role = Role.Button, onClick = onInfo)
                            .semantics {
                                contentDescription = LifePageRules.INFO_LABEL
                                stateDescription = if (infoOpen) "Shown" else "Hidden"
                                litGold = LifePageRules.INFO_IS_GOLD
                            }
                            .testTag(LIFE_INFO_TAG),
                        contentAlignment = Alignment.Center,
                    ) {
                        // Week 9 A15 (g16 4): help, not the thing to do, so the quiet inks; + Add keeps the page's one gold.
                        val infoGold = LifePageRules.INFO_IS_GOLD
                        Box(
                            Modifier.size(MekaSpace.l).border(1.dp, if (infoGold) Meka.colors.accent else Meka.colors.textTertiary, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { Text("i", style = MekaType.caption, color = if (infoGold) Meka.colors.accent else Meka.colors.textSecondary) }
                    }
                },
                modifier = Modifier.weight(1f),
            ) { (titleText, infoButton), constraints ->
                // Walk-through 2026-11-22 A22: the drawn circle started right at the title's last letter ("Car", "Bins",
                // "Appointments" read as one with their ⓘ). It sits [LIFE_INFO_SPACE] after the title.
                // Found and fixing, week 8, A7 (Appointments' ⓘ within ~3 dp of + Add): the title's room now leaves the
                // space, the circle and a whole 8 dp gap before + Add, so a title that fills its room steps down
                // ([LifeTitleAutoSize]) rather than squeezing the circle up against + Add; the two never sit closer than 8 dp.
                val drawn = MekaSpace.l.roundToPx()
                val gap = MekaSpace.xs.roundToPx()
                val space = LIFE_INFO_SPACE.roundToPx()
                val i = infoButton.measure(Constraints())
                val bleed = (i.width - drawn) / 2
                val room = if (constraints.hasBoundedWidth) constraints.maxWidth else Constraints.Infinity
                val t = titleText.measure(Constraints(maxWidth = if (room == Constraints.Infinity) room else (room - space - drawn - gap).coerceAtLeast(0)))
                val width = if (constraints.hasBoundedWidth) constraints.maxWidth else t.width + space + drawn + gap
                val lines = titleLines.value?.takeIf { it.lineCount > 1 }
                // Never less than 8 dp between the circle and + Add.
                val lastCircle = width - drawn - gap
                if (lines == null) {
                    // One line: the circle sits [LIFE_INFO_SPACE] after it, never left of the title's end.
                    val height = maxOf(t.height, i.height)
                    val circleAt = minOf(t.width + space, lastCircle).coerceAtLeast(t.width)
                    layout(width, height) {
                        t.place(0, (height - t.height) / 2)
                        i.place(circleAt - bleed, (height - i.height) / 2)
                    }
                } else {
                    // Walk-through 2026-11-22 A22 (Facts, Emergency): a title on two lines is as wide as its room, so the
                    // circle sat out by + Add, away from "knows" and "card". It now follows the last line's end and sits
                    // level with that line.
                    val last = lines.lineCount - 1
                    val lastEnd = kotlin.math.ceil(lines.getLineRight(last)).toInt()
                    val lastMid = ((lines.getLineTop(last) + lines.getLineBottom(last)) / 2f).toInt()
                    val top = (i.height / 2 - lastMid).coerceAtLeast(0)
                    val height = maxOf(top + t.height, top + lastMid + i.height - i.height / 2)
                    val circleAt = minOf(lastEnd + space, lastCircle).coerceAtLeast(lastEnd)
                    layout(width, height) {
                        t.place(0, top)
                        i.place(circleAt - bleed, top + lastMid - i.height / 2)
                    }
                }
            }
            // A page added to from elsewhere (Voice notes, from Capture) has no + Add (walk-through 2026-12-01 A18).
            if (onAdd != null) {
                AnimatedVisibility(
                    LifePageRules.addShown(emptyCardAdds),
                    enter = fadeIn(MekaMotion.appear(reduced)), exit = fadeOut(MekaMotion.appear(reduced)),
                ) { LifeAddButton(quiet = quietAdd, onClick = onAdd) }
            }
        }
        if (infoHere) LifePageInfo(info, infoOpen, if (infoBelow > 0.dp) Modifier.padding(bottom = infoBelow) else Modifier)
    }
}

/** The tag the screen tests find an open ⓘ's help card by (week 9, A10). */
internal const val LIFE_INFO_CARD_TAG = "life-info-card"

/** What a page's ⓘ unfolds: its help on a raised card, on the expand spring (a fade in reduced motion). */
@Composable
internal fun LifePageInfo(info: String, infoOpen: Boolean, modifier: Modifier = Modifier) {
    val reduced = Meka.reducedMotion
    AnimatedVisibility(
        infoOpen,
        enter = if (reduced) fadeIn(MekaMotion.appear(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false)),
        exit = if (reduced) fadeOut(MekaMotion.appear(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false)),
    ) {
        // Found and fixing week 9, A5 (g08 4): the words are laid for the width they are drawn at, a paragraph at a time,
        // so a small word's hold never breaks a line early (Study's "… the sessions a week / and suggests").
        BoxWithConstraints(
            modifier.fillMaxWidth().testTag(LIFE_INFO_CARD_TAG).clip(RoundedCornerShape(MekaRadius.s)).background(Meka.colors.surfaceRaised)
                .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
        ) {
            val measurer = rememberTextMeasurer()
            val width = constraints.maxWidth
            val style = MekaType.caption
            val laid = remember(info, width, style) {
                if (width == Constraints.Infinity) LifePageRules.shown(info)
                else LifePageRules.laid(info) { measurer.measure(it, style, constraints = Constraints(maxWidth = width)).lineCount }
            }
            Text(laid, style = style, color = Meka.colors.textSecondary, modifier = Modifier.fillMaxWidth())
        }
    }
}

/**
 * A page's + Add pill: gold, or outlined in ink when [quiet] (walk-through 2026-12-01 A16: something else on the page
 * already holds the one gold button, so + Add steps back; [LifePageRules.addIsGold], [LifePageRules.QUIET_ADD_IS_GOLD]). The fill and text blend between
 * the two on the appear timing (a cross-fade in reduced motion, the same spec).
 */
@Composable
internal fun LifeAddButton(quiet: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val reduced = Meka.reducedMotion
    val gold = LifePageRules.addIsGold(blank = quiet)
    val fill by animateColorAsState(if (gold) Meka.colors.accent else Color.Transparent, MekaMotion.appear(reduced), label = "life-add-fill")
    val quietInk = if (LifePageRules.QUIET_ADD_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary
    val ink by animateColorAsState(if (gold) Meka.colors.onAccent else quietInk, MekaMotion.appear(reduced), label = "life-add-ink")
    val edge by animateColorAsState(if (gold) Meka.colors.accent else quietInk, MekaMotion.appear(reduced), label = "life-add-edge")
    val shape = RoundedCornerShape(MekaRadius.pill)
    Text(
        LifePageRules.ADD, style = MekaType.metaStrong, color = ink, maxLines = 1, softWrap = false,
        modifier = modifier.clip(shape).clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "Add" }
            .minTouch().clip(shape).background(fill).border(1.dp, edge, shape)
            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs).testTag(if (gold) LIFE_ADD_GOLD_TAG else LIFE_ADD_QUIET_TAG),
    )
}

/** Walk-through 2026-12-01 A16: whether a text action is drawn in gold, for the screen tests' one-gold check. */
internal val GoldActionKey = androidx.compose.ui.semantics.SemanticsPropertyKey<Boolean>("GoldAction")
internal var androidx.compose.ui.semantics.SemanticsPropertyReceiver.goldAction by GoldActionKey

/** Marks a Life page's tile number or row day as drawn in gold (true) or not, for the screen tests (walk-through 2026-12-06 A15). */
internal val LitGoldKey = androidx.compose.ui.semantics.SemanticsPropertyKey<Boolean>("LitGold")
internal var androidx.compose.ui.semantics.SemanticsPropertyReceiver.litGold by LitGoldKey

/**
 * Found and fixing, week 9, A15 (g18 10, g16 5, g15 9, g14 6, g21 1, g19 7): a page's top Close, in the one strong ink on
 * every page ([os.meka.core.domain.PageCloseRules]), never gold; marked for the screen tests' one-gold checks.
 */
@Composable
internal fun PageClose(onClose: () -> Unit, modifier: Modifier = Modifier, label: String = os.meka.core.domain.PageCloseRules.LABEL) {
    val gold = os.meka.core.domain.PageCloseRules.CLOSE_IS_GOLD
    Text(label, style = MekaType.itemMeta, color = if (gold) Meka.colors.accent else Meka.colors.textPrimary,
        modifier = modifier.clickable(role = Role.Button) { onClose() }.semantics { litGold = gold }.minTouch())
}

/** Walk-through 2026-12-20 A14 (g08 10, g15 11): a button drawn in the critical red because it throws something away. */
internal val DestructiveKey = androidx.compose.ui.semantics.SemanticsPropertyKey<Boolean>("Destructive")
internal var androidx.compose.ui.semantics.SemanticsPropertyReceiver.destructive by DestructiveKey

/** A Life page header's ⓘ (week 9 A15: drawn in the quiet inks, never gold). */
internal const val LIFE_INFO_TAG = "life-info"

/** + Add's tag while it is the gold action, and while it has stepped back for an empty card's button. */
internal const val LIFE_ADD_GOLD_TAG = "life-add-gold"
internal const val LIFE_ADD_QUIET_TAG = "life-add-quiet"

/** Each number tile's tag (the screen tests check the three share one height). */
internal const val LIFE_TILE_TAG = "life-page-tile"
internal const val LIFE_CARD_HEADER_TAG = "life-card-header"
internal const val LIFE_CARD_TITLE_TAG = "life-card-title"
internal const val LIFE_CARD_MORE_TAG = "life-card-more"

/** Each row's grey line on a Life page card, laid at its dots (A22). */
internal const val LIFE_ROW_LINE_TAG = "life-row-line"

/**
 * The three number tiles in a row: the number in the strong ink over its words (in the strong ink when lit, else the
 * quiet grey; walk-through 2026-12-06 A15: + Add is the page's one gold, so a lit number is no longer brass). The row is as tall as its tallest
 * tile and every tile fills it, so a one-line label's tile is never shorter than its neighbours (walk-through
 * 2026-11-08 A19: "7 days / to Seville" sat short beside two-line "None booked for Seville").
 */
@Composable
internal fun LifeNumberTiles(tiles: List<PageTile>, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        tiles.forEach { t ->
            Column(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(MekaRadius.s)).askLightEdge(RoundedCornerShape(MekaRadius.s))
                    .background(Meka.colors.surface).testTag(LIFE_TILE_TAG)
                    .semantics(mergeDescendants = true) {}
                    .padding(MekaSpace.xs),
            ) {
                // One line, whole ("Not parked", "Level 3 · Row F"), stepping down on the closed Fold's narrow tiles.
                BasicText(
                    t.number, style = MekaType.metaStrong.copy(color = Meka.colors.textPrimary),
                    maxLines = 1, softWrap = false, modifier = Modifier.semantics { litGold = false },
                    autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = MekaType.metaStrong.fontSize, stepSize = 0.5.sp), // type: ok (shrinks to fit, never below 10)
                )
                Text(LifePageRules.tileLabel(t.label), style = MekaType.caption,
                    color = if (LifePageRules.tileWords(t) == PageInk.STRONG) Meka.colors.textPrimary else askQuietInk(),
                    maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/**
 * One card: its title and count, the link at the top right in the page's ink ([PageCard.more], "See all", "Find my
 * car"; walk-through 2026-12-06 A15: + Add is the page's one gold), then at most five rows (name, grey line, the day or
 * time on the right, in the strong ink when lit), or the card's empty line.
 */
@Composable
internal fun LifePageCard(card: PageCard, modifier: Modifier = Modifier, onMore: () -> Unit, onRow: (PageRow) -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).lightCardEdge(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surface)
            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
    ) {
        // Walk-through 2026-11-22 A22 (Dinners' taller header): every card's header row is one 48 dp line, link or not, so
        // "This week 7 · See all ›" (its link a whole 48 dp tap) sits at the same height as "Shopping 1" and "Favourites 4".
        Row(Modifier.fillMaxWidth().heightIn(min = MekaSpace.touch).testTag(LIFE_CARD_HEADER_TAG), verticalAlignment = Alignment.CenterVertically) {
            // Walk-through 2026-12-06 A6 (g11a 1): the link is measured first and keeps its whole width; a long title
            // ("Birthdays and anniversaries 6") wraps in what is left instead of squeezing "See all ›" to a lone gold "S".
            LifeCardTitle(card.title, card.count.takeIf { card.showsCount }, Modifier.weight(1f))
            card.more?.let { m ->
                // Walk-through 2026-12-01 A16 / 2026-12-06 A15: + Add is the page's one gold action, so the link is in its ink.
                val gold = LifePageRules.LINK_IS_GOLD
                Text("$m ›", style = MekaType.caption, color = if (gold) Meka.colors.accent else Meka.colors.textPrimary, maxLines = 1, softWrap = false,
                    modifier = Modifier.padding(start = MekaSpace.xs).testTag(LIFE_CARD_MORE_TAG)
                        .clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button, onClick = onMore)
                        .semantics { goldAction = gold }
                        .minTouch().padding(horizontal = MekaSpace.xs))
            }
        }
        if (card.rows.isEmpty()) {
            card.empty?.let {
                Text(LifePageRules.shown(it), style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.padding(vertical = MekaSpace.xs))
            }
        }
        card.rows.forEach { r ->
            Box(Modifier.fillMaxWidth().height(1.dp).background(Meka.colors.hairline))
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button) { onRow(r) }
                    .semantics(mergeDescendants = true) {}
                    .minTouch().padding(vertical = MekaSpace.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    // A row's name is matched as typed (search, the tests), so it wraps freely; the empty line and tiles are held.
                    // Two lines, so a long title (a book's) is read before it's cut (the quality gate's "cut after 0 characters").
                    Text(r.name, style = MekaType.rowTitle, color = Meka.colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (r.line.isNotEmpty()) {
                        // Two lines too: a long fact or emergency line comes whole from the core and is cut by the row's width,
                        // read for a line before any "…" (walk-through 2026-11-15, A14).
                        // Walk-through 2026-11-22, A22: where it wraps it breaks at a dot and drops it, each part keeping its
                        // page's glue ("Mon 21 Dec – Fri 1 Jan / 7 work days", not "… Fri 1 Jan · / 7 work days").
                        os.meka.android.designsystem.DotListLine(r.line, style = MekaType.itemMeta, color = Meka.colors.textSecondary,
                            modifier = Modifier.testTag(LIFE_ROW_LINE_TAG), glue = { DotBreak.partAsDrawn(r.line, it) },
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (r.whenText.isNotEmpty()) {
                    // A lit day (due within a week) reads in the strong ink, semibold, not gold (walk-through 2026-12-06 A15).
                    val strong = LifePageRules.rowDay(r) == PageInk.STRONG
                    Text(r.whenText, style = if (strong) MekaType.metaStrong else MekaType.itemMeta,
                        color = if (strong) Meka.colors.textPrimary else Meka.colors.textSecondary,
                        maxLines = 1, softWrap = false, modifier = Modifier.padding(start = MekaSpace.xs).semantics { litGold = false })
                }
            }
        }
        // Why the card may be out of date (week 9 A11: Family's "Connect this device…" sat loose on the page): the card's
        // own last line, grey, as nothing in it fixes it; it unfolds on the expand spring (reduced motion: a fade).
        val reducedFoot = Meka.reducedMotion
        AnimatedVisibility(
            card.foot != null,
            enter = if (reducedFoot) fadeIn(MekaMotion.appear(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false)),
            exit = if (reducedFoot) fadeOut(MekaMotion.appear(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false)),
        ) {
            Text(os.meka.core.domain.LoneWordGlue.kept(card.foot.orEmpty()), style = MekaType.caption, color = Meka.colors.textSecondary,
                modifier = Modifier.padding(vertical = MekaSpace.xs).testTag(LIFE_CARD_FOOT_TAG))
        }
    }
}

/**
 * A card's title with its count chip riding at the end of the title's last line (found and fixing week 10, A7, g23 7:
 * beside "See all ›" on the cover, "Birthdays and / anniversaries" wrapped with its "6" floating between the two lines).
 * The title takes the whole width it is given; where its last line leaves no room for the chip it is laid a chip
 * narrower, so the chip still follows its last word ("Birthdays and / anniversaries 6"). One line reads as before.
 */
@Composable
private fun LifeCardTitle(title: String, count: Int?, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val style = androidx.compose.material3.LocalTextStyle.current.merge(MekaType.cardTitle)
    Layout(
        content = {
            Text(title, style = MekaType.cardTitle, color = Meka.colors.textPrimary,
                modifier = Modifier.testTag(LIFE_CARD_TITLE_TAG).semantics { heading() })
            if (count != null) Text(
                "$count", style = MekaType.caption, color = Meka.colors.textSecondary, maxLines = 1, softWrap = false,
                modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill))
                    .background(Meka.colors.surfaceRaised).padding(horizontal = MekaSpace.xs),
            )
        },
        modifier = modifier,
    ) { ms, c ->
        val gap = MekaSpace.xs.roundToPx()
        val chip = ms.getOrNull(1)?.measure(Constraints())
        val chipW = chip?.let { it.width + gap } ?: 0
        val avail = c.maxWidth
        fun laidAt(w: Int): TextLayoutResult =
            measurer.measure(title, style, constraints = if (w == Constraints.Infinity) Constraints() else Constraints(maxWidth = w))
        val full = laidAt(avail)
        val fits = avail == Constraints.Infinity ||
            kotlin.math.ceil(full.getLineRight(full.lineCount - 1)).toInt() + chipW <= avail
        val width = if (fits) avail else (avail - chipW).coerceAtLeast(1)
        val laid = if (fits) full else laidAt(width)
        val t = ms[0].measure(if (width == Constraints.Infinity) Constraints() else Constraints(maxWidth = width))
        val last = laid.lineCount - 1
        val chipX = kotlin.math.ceil(laid.getLineRight(last)).toInt() + gap
        val mid = ((laid.getLineTop(last) + laid.getLineBottom(last)) / 2f).toInt()
        val chipY = chip?.let { mid - it.height / 2 } ?: 0
        val right = maxOf(t.width, chip?.let { chipX + it.width } ?: 0)
        val top = minOf(0, chipY)
        val bottom = maxOf(t.height, chip?.let { chipY + it.height } ?: 0)
        layout(right.coerceIn(c.minWidth, c.maxWidth), (bottom - top).coerceIn(c.minHeight, c.maxHeight)) {
            t.place(0, -top)
            chip?.place(chipX, chipY - top)
        }
    }
}

/** A card's foot line ([PageCard.foot]), for the screen tests. */
const val LIFE_CARD_FOOT_TAG = "life-card-foot"

/**
 * A sheet over the page ([open]): the scrim fades and the sheet rises on the expand spring (reduced motion: a
 * cross-fade); a tap on the scrim or Back closes it. [tag] names the sheet for the screen tests. [closeIsGold] false on a
 * page whose sheet keeps gold for its own lead (week 8 A15, Lists).
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
internal fun LifeSheet(open: Boolean, title: String, tag: String, onClose: () -> Unit, closeIsGold: Boolean = true, content: @Composable ColumnScope.() -> Unit) {
    val reduced = Meka.reducedMotion
    BackHandler(enabled = open, onBack = onClose)
    AnimatedVisibility(visible = open, enter = fadeIn(MekaMotion.appear(reduced)), exit = fadeOut(MekaMotion.appear(reduced))) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = MotionMath.scrimAlpha(1f)))
                    .pointerInput(Unit) { detectTapGestures { onClose() } }
                    .semantics { contentDescription = "Close $title" },
            )
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth()
                    .animateEnterExit(
                        enter = if (reduced) fadeIn(MekaMotion.expand(true)) else slideInVertically(MekaMotion.expand(false)) { it / 3 },
                        exit = if (reduced) fadeOut(MekaMotion.expand(true)) else slideOutVertically(MekaMotion.expand(false)) { it / 3 },
                    )
                    .sheetEdge()
                    .background(Meka.colors.surface)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .heightIn(max = 620.dp)
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(MekaSpace.m)
                    .testTag(tag),
                verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
            ) {
                Text(title, style = MekaType.nowTitle, color = Meka.colors.textPrimary, modifier = Modifier.semantics { heading() })
                content()
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Text("Close", style = MekaType.metaStrong, color = if (closeIsGold) Meka.colors.accent else Meka.colors.textPrimary,
                        modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill)).clickable(role = Role.Button, onClick = onClose)
                            .then(if (closeIsGold) Modifier else Modifier.semantics { litGold = false })
                            .minTouch().padding(horizontal = MekaSpace.m))
                }
            }
        }
    }
}

/** + Add's choices as rows (label over its hint); [chosen] is lit, in the strong ink on its raised row where not [chosenIsGold]. */
@Composable
internal fun AddChoiceRows(choices: List<AddChoice>, chosen: String?, chosenIsGold: Boolean = true, onChoose: (AddChoice) -> Unit) {
    choices.forEach { c ->
        val lit = c.key == chosen
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m))
                .background(if (lit) Meka.colors.surfaceRaised else Meka.colors.surface)
                .clickable(role = Role.Button) { onChoose(c) }
                .semantics(mergeDescendants = true) {}
                .minTouch().padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
        ) {
            Text(c.label, style = MekaType.rowTitle, color = if (lit && chosenIsGold) Meka.colors.accent else Meka.colors.textPrimary)
            Text(LifePageRules.shown(c.hint), style = MekaType.itemMeta, color = Meka.colors.textSecondary)
        }
    }
}

/**
 * A blank Life page's one line and its one button, in one raised card (walk-through 2026-11-22 A15: an empty page
 * says what to do once, not in its header, its tiles and each card). The page shows no tiles or cards under it.
 */
@Composable
internal fun LifeEmptyCard(line: String, button: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(MekaRadius.m)
    Column(
        modifier.fillMaxWidth().padding(top = MekaSpace.xs).clip(shape).lightCardEdge(shape)
            .background(Meka.colors.surfaceRaised).padding(MekaSpace.m).testTag(LIFE_EMPTY_TAG),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        Text(os.meka.core.domain.LoneWordGlue.kept(line), style = MekaType.itemMeta, color = Meka.colors.textSecondary)
        Text(
            button, style = MekaType.itemTitle, color = Meka.colors.onAccent, // type: ok (a filled button; buttons move off itemTitle in slice 4)
            modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.accent)
                .clickable(role = Role.Button) { onClick() }.minTouch()
                .padding(horizontal = MekaSpace.l, vertical = MekaSpace.xs),
        )
    }
}

/**
 * A blank page that is added to from elsewhere (Voice notes, from Capture or Talk): its one line and how to add one,
 * in one raised card with no button (walk-through 2026-12-01 A18: Voice notes said it in sentences on the bare page).
 */
@Composable
internal fun LifeEmptyNote(line: String, how: String, modifier: Modifier = Modifier, tag: String = LIFE_EMPTY_TAG) {
    val shape = RoundedCornerShape(MekaRadius.m)
    Column(
        modifier.fillMaxWidth().padding(top = MekaSpace.xs).clip(shape).lightCardEdge(shape)
            .background(Meka.colors.surfaceRaised).padding(MekaSpace.m).testTag(tag),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
    ) {
        Text(os.meka.core.domain.LoneWordGlue.kept(line), style = MekaType.body, color = Meka.colors.textPrimary)
        Text(os.meka.core.domain.LoneWordGlue.kept(how), style = MekaType.itemMeta, color = Meka.colors.textSecondary)
    }
}

internal const val LIFE_EMPTY_TAG = "life-empty"
