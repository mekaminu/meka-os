package os.meka.android.ask

import os.meka.android.designsystem.sheetEdge
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.toSize
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import os.meka.android.designsystem.TouchPill
import os.meka.android.designsystem.lightCardEdge
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.MotionMath
import os.meka.android.designsystem.edgeFades
import os.meka.android.designsystem.minTouch
import os.meka.android.lists.Field
import os.meka.core.domain.MoneyChallenges
import os.meka.core.domain.MoneyIcon
import os.meka.core.domain.MoneyMoreGold
import os.meka.core.domain.MoneyOwnCategories
import os.meka.core.domain.MoneyOwnCategory
import os.meka.core.domain.MoneyOwnRow
import os.meka.core.domain.MoneySaved

/**
 * Money → Accounts → YOUR CATEGORIES (slice 3, Meka 2026-10-26 23:18 (3)): one card listing the categories he made, each
 * with its icon in its colour, name and "2 payees · hidden from the ring"; a tap opens its sheet.
 */
@Composable
internal fun OwnCategoriesCard(rows: List<MoneyOwnRow>, modifier: Modifier = Modifier, onOpen: (String) -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.l)).lightCardEdge(RoundedCornerShape(MekaRadius.l)).background(Meka.colors.surface)
            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs).testTag("money-own-card"),
    ) {
        for (r in rows) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button) { onOpen(r.id) }
                    .semantics(mergeDescendants = true) { contentDescription = r.spoken }
                    .minTouch().padding(vertical = MekaSpace.xs).testTag("money-own-${r.id}"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MekaSpace.m),
            ) {
                MoneyIconChip(r.icon, r.tone)
                Column(Modifier.weight(1f)) {
                    Text(r.name, style = MekaType.body, color = Meka.colors.textPrimary, maxLines = 1)
                    Text(r.line, style = MekaType.caption, color = Meka.colors.textSecondary, maxLines = 1)
                }
                Text("›", style = MekaType.body, color = Meka.colors.textTertiary)
            }
        }
    }
}

/**
 * One of his categories' sheet: rises from the bottom over a 50 % dim (motion catalogue: Sheets and panes; reduced motion
 * cross-fades). The edit form (name, colour, icon, Save), Hide from the ring, MERGE INTO chips (his others first) and
 * Delete category, which asks first ("Delete Vape? Its 2 payees go to Other."). MONTHLY CAP: a field ("£60") caps it a
 * month, then its bar this month ("£17.50 of £20 · £2.50 left") with Remove cap. Merge and Delete close the sheet; the line
 * with Undo shows on the page. A tap on the dim, Back or Done closes it.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalAnimationApi::class)
@Composable
internal fun OwnCategorySheet(
    row: MoneyOwnRow?, own: List<MoneyOwnCategory>, said: MoneySaved?,
    onSave: (String, Int, MoneyIcon) -> Unit, onHide: (Boolean) -> Unit, onMerge: (String) -> Unit, onDelete: () -> Unit,
    onUndo: (String) -> Unit, onClose: () -> Unit, onCap: (String) -> Unit = {}, onAsk: () -> Unit = {},
) {
    val reduced = Meka.reducedMotion
    val shown = remember { arrayOfNulls<MoneyOwnRow>(1) }
    if (row != null) shown[0] = row
    BackHandler(enabled = row != null, onBack = onClose)
    AnimatedVisibility(visible = row != null, enter = fadeIn(MekaMotion.appear(reduced)), exit = fadeOut(MekaMotion.appear(reduced))) {
        val r = row ?: shown[0] ?: return@AnimatedVisibility
        var asking by rememberSaveable(r.id) { mutableStateOf(false) }
        val draft = rememberCategoryDraft(r.name, r.tone, r.icon)
        // Found and fixing week 7, A6: the line with Undo adds its own height to the sheet rather than taking it from the
        // body, so the Merge chips that showed before a cap still show after it (the bar had squeezed them under its
        // fade, reading as the bar covering them). Where the screen has no room left, the body gives way as before.
        var barPx by remember { mutableIntStateOf(0) }
        val barDp = with(LocalDensity.current) { barPx.toDp() }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = MotionMath.scrimAlpha(1f)))
                    .pointerInput(Unit) { detectTapGestures { onClose() } }
                    .semantics { contentDescription = "Close ${r.name}" }
                    .testTag("money-own-dim"),
            )
            Column(
                // Walk-through A26: a tall sheet stops short of the status bar with a gap, never against the top edge.
                Modifier.statusBarsPadding().padding(top = MekaSpace.xl).widthIn(max = 560.dp).fillMaxWidth()
                    .animateEnterExit(
                        enter = if (reduced) fadeIn(MekaMotion.expand(true)) else slideInVertically(MekaMotion.expand(false)) { it / 3 },
                        exit = if (reduced) fadeOut(MekaMotion.expand(true)) else slideOutVertically(MekaMotion.expand(false)) { it / 3 },
                    )
                    .sheetEdge()
                    .background(Meka.colors.surface)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .heightIn(max = OWN_SHEET_MAX + barDp)
                    .navigationBarsPadding()
                    .testTag("money-own-sheet"),
            ) {
                // Walk-through 2026-11-08, A17: the category's head stays put above the sheet's scrolling body, so a
                // scrolled sheet (the cap field brought into view) never leaves a sliver of it over "Edit category".
                Row(
                    Modifier.fillMaxWidth().padding(start = MekaSpace.m, end = MekaSpace.m, top = MekaSpace.m, bottom = MekaSpace.xs)
                        .semantics(mergeDescendants = true) { heading(); contentDescription = "${r.name}, ${r.line}" }
                        .testTag("money-own-head"),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.m),
                ) {
                    MoneyIconChip(r.icon, r.tone)
                    Column(Modifier.weight(1f)) {
                        Text(r.name, style = MekaType.nowTitle, color = Meka.colors.textPrimary)
                        Text(moneyShown(r.line), style = MekaType.caption, color = Meka.colors.textSecondary)
                    }
                }
                // Whatever scrolls under the head fades out rather than being cut to a hard edge, and while more is below,
                // the body fades into the Cancel · Save foot too (walk-through week 5, A12: the name field's "Treats" showed
                // its lower half under the head, the cap field's hint its top half over the foot, both with a hard edge).
                val body = rememberScrollState()
                // Found and fixing week 8, A7: when a write's line with Undo rises (the cap, Hide), the body's lower edge
                // never cuts a row in two beside it. Once the cap's bar has finished growing, a row the edge cuts (a Merge
                // chips row, Delete, the hint) glides up into full view, so the edge falls in the gap under it; while the
                // bar shows, the body drops its bottom fade, so no half-faded chips sit against the bar (that read as the
                // bar covering them). Reduced motion jumps rather than glides. His own scrolling is never taken over.
                val edge = rememberEdgeSettle(said, body, reduced)
                // Type pass slice 4: after a write the glide leaves the category's name field, and a cap once set, whole in
                // the body (typing the cap had brought its field into view past the name at the approved sizes).
                edge.keep.clear(); edge.keep += "form-name"; if (r.cap != null) edge.keep += "cap"
                // Found and fixing week 9, A5 slice 5 (g03 6): at rest the body ends where a row starts (core BottomWhole),
                // as the payment sheet's does, so a Merge chips row, the cap field or a row of icons waits whole below for a
                // scroll instead of being sliced by Cancel · Save; the body's foot is then crisp, nothing being cut.
                val wholeFootRef = remember { arrayOfNulls<WholeFoot>(1) }
                fun Modifier.piece(key: String) = edge.piece(this, key).onGloballyPositioned { wholeFootRef[0]?.update() }
                val gapPx = with(LocalDensity.current) { MekaSpace.xs.roundToPx() }
                // While a write's line with Undo shows, EdgeSettle keeps the edge off a row instead, and the body keeps all
                // its room (week 7, A6: the bar adds its own height rather than taking the body's).
                val wholeFoot = rememberWholeFoot(edge, body, gapPx, on = said == null)
                wholeFootRef[0] = wholeFoot
                Column(
                    Modifier.weight(1f, fill = false).fillMaxWidth().then(wholeFoot.modifier)
                        .then(edge.viewport(Modifier)).clipToBounds()
                        .edgeFades(scrolled = { body.value > 0 }, more = { said == null && body.value < body.maxValue && !wholeFoot.crisp(body.value) })
                        .verticalScroll(body)
                        .padding(start = MekaSpace.m, end = MekaSpace.m, bottom = MekaSpace.m, top = MekaSpace.xs)
                        .testTag("money-own-body"),
                    verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
                ) {
                    NewCategoryForm(
                        own = own, onCreate = onSave,
                        title = MoneyOwnCategories.EDIT_TITLE,
                        startName = r.name, startTone = r.tone, startIcon = r.icon, draft = draft, lookFolded = true,
                        piece = { k -> piece(k) },
                    )
                    FlowRow(Modifier.padding(top = MekaSpace.xs).piece("hide"), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                        MoneyChip(MoneyOwnCategories.HIDE, on = r.hidden, tag = "money-own-hide", gold = MoneyMoreGold.CHIP_IS_GOLD,
                            description = MoneyOwnCategories.HIDE + if (r.hidden) ", on" else ", off") { onHide(!r.hidden) }
                    }
                    // Money, his categories in caps (2026-10-27): a monthly cap on this one, counting its payees.
                    // Found and fixing week 10, A1 (g05 3): the MONTHLY CAP heading and its field are one piece, so the
                    // body's whole foot never ends on the heading with its field waiting below (it read as a heading with
                    // nothing under it, sitting on Cancel · Save).
                    Column(Modifier.padding(top = MekaSpace.xs).piece("cap"), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                    Text(MoneyChallenges.OWN_CAP_LABEL, style = MekaType.sectionLabel, color = Meka.colors.textTertiary,
                        modifier = Modifier.testTag("money-own-cap-label"))
                    AnimatedContent(
                        r.cap, label = "money-own-cap",
                        transitionSpec = { fadeIn(MekaMotion.expand(reduced)) togetherWith fadeOut(MekaMotion.expand(reduced)) using SizeTransform(clip = false) },
                        contentKey = { it != null },
                    ) { cap ->
                        if (cap != null) Column(Modifier.testTag("money-own-cap")) {
                            ChallengeBar(cap) { onCap("") }
                        } else Field(
                            MoneyChallenges.OWN_CAP_HINT, modifier = Modifier.testTag("money-own-cap-field"),
                            description = "${MoneyChallenges.OWN_CAP_HINT} for ${r.name}",
                        ) { onCap(it) }
                    }
                    }
                    // The same for MERGE INTO: its heading and its hint are one piece.
                    Column(Modifier.padding(top = MekaSpace.xs).piece("merge-head"), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                        Text(MoneyOwnCategories.MERGE_LABEL, style = MekaType.sectionLabel, color = Meka.colors.textTertiary,
                            modifier = Modifier.testTag("money-own-merge-label"))
                        Text(moneyShown(MoneyOwnCategories.MERGE_HINT), style = MekaType.caption, color = Meka.colors.textTertiary)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                        for (t in MoneyOwnCategories.mergeTargets(own, r.id)) {
                            Box(Modifier.piece("merge-${t.key}")) {
                                TripPill(t.label, tag = "money-own-merge-${t.key}", description = "Merge ${r.name} into ${t.label}") { onMerge(t.key) }
                            }
                        }
                    }
                    AnimatedContent(
                        asking, modifier = Modifier.piece("delete"), label = "money-own-delete",
                        transitionSpec = { fadeIn(MekaMotion.expand(reduced)) togetherWith fadeOut(MekaMotion.expand(reduced)) using SizeTransform(clip = false) },
                    ) { ask ->
                        if (!ask) TouchPill(MoneyOwnCategories.DELETE, Meka.colors.surfaceRaised, deleteInk(),
                            Modifier.padding(top = MekaSpace.xs).semantics { litGold = MoneyMoreGold.DELETE_IS_GOLD }.testTag("money-own-delete")) {
                                asking = true
                                if (MoneyOwnCategories.ASK_CLEARS_SAID) onAsk()
                            }
                        // Found and fixing week 9, A11 (g03 7): the question and its two answers are one raised card, the
                        // answers on the sheet's surface inside it, not a loose sentence and pills under the Merge chips.
                        else Column(
                            Modifier.padding(top = MekaSpace.xs).fillMaxWidth()
                                .background(Meka.colors.surfaceRaised, RoundedCornerShape(MekaRadius.l))
                                .padding(MekaSpace.m).testTag(OWN_DELETE_CARD_TAG),
                            verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
                        ) {
                            Text(MoneyOwnCategories.deleteAsk(r.name, r.payees), style = MekaType.body, color = Meka.colors.textPrimary)
                            Row(horizontalArrangement = Arrangement.spacedBy(MekaSpace.m)) {
                                TouchPill(MoneyOwnCategories.DELETE_YES, Meka.colors.surface, deleteInk(),
                                    Modifier.semantics { litGold = MoneyMoreGold.DELETE_IS_GOLD }.testTag("money-own-delete-yes")) { asking = false; onDelete() }
                                TouchPill(MoneyOwnCategories.KEEP, Meka.colors.surface, Meka.colors.textSecondary,
                                    Modifier.testTag("money-own-keep")) { asking = false }
                            }
                        }
                    }
                }
                // Found and fixing week 5, A12: what the last write did ("Treats capped at £10 a month · on both devices
                // Undo") rises as a bar just above Cancel · Save, never inline among the fields mid-sheet; reduced motion
                // fades it. A refused line is lit; the next write replaces it.
                SheetSaidBar(said, reduced, onUndo, "money-own", Modifier.onSizeChanged { barPx = it.height })
                // Walk-through A26: Cancel · Save at the sheet's foot, under everything they finish, and always in view
                // (the body scrolls above them). Save writes the name, colour and icon only when they changed, then closes;
                // Hide, the cap, Merge and Delete act as they are tapped.
                // Week 8, A15: Save is the sheet's one gold thing, while the category has a name.
                val ready = MoneyMoreGold.saveIsGold(draft.name.value)
                // Found and fixing week 9, A11 (g03 7): while Delete asks, Cancel · Save step aside (Keep it is the way
                // back), so the sheet offers two buttons, not four; reduced motion fades them.
                AnimatedVisibility(
                    visible = !asking || MoneyOwnCategories.FOOT_WHILE_ASKING,
                    enter = if (reduced) fadeIn(MekaMotion.expand(true)) else fadeIn(MekaMotion.expand(false)) + expandVertically(MekaMotion.expand(false)),
                    exit = if (reduced) fadeOut(MekaMotion.expand(true)) else fadeOut(MekaMotion.expand(false)) + shrinkVertically(MekaMotion.expand(false)),
                ) {
                Row(
                    Modifier.fillMaxWidth().padding(start = MekaSpace.m, end = MekaSpace.m, top = MekaSpace.xs, bottom = MekaSpace.m)
                        .testTag("money-own-foot"),
                    horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs), verticalAlignment = Alignment.CenterVertically,
                ) {
                    TouchPill(MoneyOwnCategories.CANCEL, Meka.colors.surfaceRaised, Meka.colors.textSecondary,
                        Modifier.testTag("money-own-cancel"), onClick = onClose)
                    Spacer(Modifier.weight(1f))
                    Box(
                        Modifier.clip(RoundedCornerShape(MekaRadius.pill)).background(if (ready) Meka.colors.accent else Meka.colors.surfaceRaised)
                            .clickable(role = Role.Button, enabled = ready) {
                                val name = MoneyOwnCategories.clean(draft.name.value)
                                if (name != null && MoneyOwnCategories.edited(r, name, draft.tone.value, draft.icon.value.name)) {
                                    onSave(name, draft.tone.value, draft.icon.value)
                                }
                                onClose()
                            }
                            .semantics { litGold = ready; if (!ready) stateDescription = MoneyOwnCategories.NO_NAME }
                            .minTouch().padding(horizontal = MekaSpace.l, vertical = MekaSpace.xs).testTag("money-own-save"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(MoneyOwnCategories.SAVE, style = MekaType.metaStrong, color = if (ready) Meka.colors.onAccent else Meka.colors.textTertiary)
                    }
                }
                }
            }
        }
    }
}

/** Delete category's question card (week 9, A11, g03 7). */
internal const val OWN_DELETE_CARD_TAG = "money-own-delete-card"

/** Delete category (week 8, A15, [MoneyMoreGold]): the critical red, as every Delete on Money. */
@Composable
private fun deleteInk() = if (MoneyMoreGold.DELETE_IS_GOLD) Meka.colors.accent else Meka.colors.critical

/** After the undo bar (or the cap's bar) has grown, a frame or two more before the body settles its lower edge (week 8, A7). */
private const val SETTLE_EXTRA_MS = 80L

/** The Edit category sheet's tallest height without its undo bar; the bar adds its own height on top (week 7, A6). */
private val OWN_SHEET_MAX = 680.dp

/**
 * Keeps a sheet's scrolling body from slicing a row beside the undo bar (week 8, A7): once the bar has risen, a marked
 * [piece] the body's lower edge cuts glides up into full view. Reduced motion jumps; his own scrolling is never taken over.
 */
internal class EdgeSettle {
    val pieces = mutableMapOf<String, Rect>()
    /** Type pass slice 4: the pieces a glide never pushes out of the body once they're whole in it (the sheet's name field). */
    val keep = mutableSetOf<String>()
    var body = Rect.Zero
    /** Found and fixing week 9, A5 slice 5: a piece that leaves the body (the chips while New category's form shows) is forgotten, so a rule never reads where it used to be. */
    fun piece(m: Modifier, key: String): Modifier = m.then(PieceElement(this, key))
    fun viewport(m: Modifier): Modifier = m.onGloballyPositioned { body = Rect(it.positionInRoot(), it.size.toSize()) }
}

private class PieceElement(val edge: EdgeSettle, val key: String) : ModifierNodeElement<PieceNode>() {
    override fun create() = PieceNode(edge, key)
    override fun update(node: PieceNode) {
        if (node.edge !== edge || node.key != key) node.edge.pieces.remove(node.key)
        node.edge = edge; node.key = key
    }
    override fun equals(other: Any?) = other is PieceElement && other.edge === edge && other.key == key
    override fun hashCode() = 31 * System.identityHashCode(edge) + key.hashCode()
}

private class PieceNode(var edge: EdgeSettle, var key: String) : Modifier.Node(), GlobalPositionAwareModifierNode {
    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        edge.pieces[key] = Rect(coordinates.positionInRoot(), coordinates.size.toSize())
    }
    override fun onDetach() { edge.pieces.remove(key) }
}

/** An [EdgeSettle] for the body scrolled by [scroll], which settles each time [said] brings a line. */
@Composable
internal fun rememberEdgeSettle(said: MoneySaved?, scroll: ScrollState, reduced: Boolean): EdgeSettle {
    val edge = remember { EdgeSettle() }
    val gapPx = with(LocalDensity.current) { MekaSpace.xs.toPx() } / 2f
    LaunchedEffect(said) {
        if (said == null) return@LaunchedEffect
        delay(MekaMotion.expandDurationMs.toLong() + SETTLE_EXTRA_MS)
        // Week 9, A5 slice 6: both edges settle, so the glide never leaves a row half under the sheet's head.
        val by = MotionMath.settleEdges(edge.body.top, edge.body.bottom, edge.pieces.values.map { it.top to it.bottom }, gapPx,
            (scroll.maxValue - scroll.value).toFloat(), scroll.value.toFloat(),
            keep = edge.pieces.filterKeys { it in edge.keep }.values.map { it.top to it.bottom })
        if (by != 0f) { if (reduced) scroll.scrollBy(by) else scroll.animateScrollBy(by) }
    }
    return edge
}

/** A Money sheet's undo bar (Edit category, a payment, the sorter; its parts tagged from [tag]): the last write's line and Undo on a raised bar above the foot (rises; reduced motion fades). */
@Composable
internal fun SheetSaidBar(said: MoneySaved?, reduced: Boolean, onUndo: (String) -> Unit, tag: String, modifier: Modifier = Modifier) {
    val last = remember { arrayOfNulls<MoneySaved>(1) }
    if (said != null) last[0] = said
    AnimatedVisibility(
        visible = said != null, modifier = modifier,
        enter = if (reduced) fadeIn(MekaMotion.appear(true)) else slideInVertically(MekaMotion.appear(false)) { it } + fadeIn(MekaMotion.appear(false)),
        exit = if (reduced) fadeOut(MekaMotion.appear(true)) else slideOutVertically(MekaMotion.appear(false)) { it } + fadeOut(MekaMotion.appear(false)),
    ) {
        val s = said ?: last[0] ?: return@AnimatedVisibility
        Row(
            Modifier.fillMaxWidth().padding(horizontal = MekaSpace.m).clip(RoundedCornerShape(MekaRadius.l))
                .background(Meka.colors.surfaceRaised).minTouch().padding(horizontal = MekaSpace.m).testTag("$tag-said-bar"),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs),
        ) {
            Text(moneyShown(s.line), style = MekaType.caption, color = if (s.refused) refusedInk(true) else Meka.colors.textPrimary,
                modifier = Modifier.weight(1f).padding(vertical = MekaSpace.xs).testTag("$tag-said"))
            s.undo?.let { u ->
                Text("Undo", style = MekaType.itemMeta, color = spendInk(MoneyMoreGold.LINK_IS_GOLD),
                    modifier = Modifier.semantics { litGold = MoneyMoreGold.LINK_IS_GOLD }.clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button) { onUndo(u) }
                        .minTouch().padding(MekaSpace.xs).testTag("$tag-undo"))
            }
        }
    }
}
