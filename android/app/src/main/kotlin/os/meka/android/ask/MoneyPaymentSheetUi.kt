package os.meka.android.ask

import androidx.activity.compose.BackHandler
import os.meka.android.designsystem.TouchPill
import os.meka.android.designsystem.edgeFades
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.geometry.Rect
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.LaunchedEffect
import os.meka.core.domain.BottomWhole
import os.meka.core.domain.TopWhole
import kotlin.math.roundToInt
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import os.meka.android.designsystem.moneyTone
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.lists.Field
import os.meka.core.domain.MoneyIcon
import os.meka.core.domain.MoneyOwnCategories
import os.meka.core.domain.MoneyOwnCategory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.MotionMath
import os.meka.android.designsystem.minTouch
import os.meka.core.domain.MoneyPaymentGold
import os.meka.core.domain.MoneyPaymentSheet
import os.meka.core.domain.MoneySorter
import os.meka.core.domain.MoneySaved
import os.meka.core.domain.MoneySheetMark
import os.meka.core.domain.MoneyTxnRow

/**
 * Money: the payment sheet (Meka 2026-10-26 23:18, replacing the unthemed white dropdown). A tap on a payment raises it
 * from the bottom over a 50 % dim (motion catalogue: Sheets and panes; reduced motion cross-fades): the payee and amount,
 * the day and account, category chips in his order (lit where it is), what a pick does, Shared · Always shared · Side
 * hustle, the last change's line with Undo, and Done. A tap on the dim, Back or Done closes it. The sheet stays open after a
 * pick so the chip lights and the "Moved N payments…" line shows under the chips.
 *
 * The payee stays at the top and Done (with the sorter's Skip, or the New category form's Cancel · Create) at the foot,
 * the last change's line with Undo a bar above them; only the chips between scroll, so Done is always in view.
 *
 * One gold thing (week 8, A15, core [MoneyPaymentGold]): the New category form's Create once it has a name, else Done.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalAnimationApi::class)
@Composable
internal fun PaymentSheet(
    row: MoneyTxnRow?, order: List<String>, said: MoneySaved?,
    onCategory: (String) -> Unit, onMark: (MoneySheetMark, Boolean) -> Unit, onUndo: (String) -> Unit, onClose: () -> Unit,
    own: List<MoneyOwnCategory> = emptyList(),
    onNewCategory: (name: String, tone: Int, icon: MoneyIcon) -> Unit = { _, _, _ -> },
    /** Money review: the quick sorter's heading ("SORT YOUR PAYMENTS · 12 LEFT") and the payee's month; null for one payment. */
    sort: MoneySortHead? = null,
    onSkip: () -> Unit = {},
) {
    val reduced = Meka.reducedMotion
    val shownSort = remember { arrayOfNulls<MoneySortHead>(1) }
    if (row != null) shownSort[0] = sort
    // The last row shown, so the sheet keeps its content while it slides away.
    val shown = remember { arrayOfNulls<MoneyTxnRow>(1) }
    if (row != null) shown[0] = row
    BackHandler(enabled = row != null, onBack = onClose)
    AnimatedVisibility(visible = row != null, enter = fadeIn(MekaMotion.appear(reduced)), exit = fadeOut(MekaMotion.appear(reduced))) {
        val r = row ?: shown[0] ?: return@AnimatedVisibility
        // "+ New category": the form takes the chips' place until Create or Cancel (motion: Expand / collapse).
        var making by rememberSaveable(r.id) { mutableStateOf(false) }
        // The form's name, colour and icon are held here, so Done knows when Create is the one to do next; each time the
        // form opens it starts afresh.
        var forms by rememberSaveable(r.id) { mutableStateOf(0) }
        val draft = key(r.id, forms) { rememberCategoryDraft("", MoneyOwnCategories.nextTone(own), MoneyIcon.DOTS) }
        // The undo bar adds its own height to the sheet rather than taking it from the chips, as on Edit category.
        var barPx by remember { mutableIntStateOf(0) }
        val barDp = with(LocalDensity.current) { barPx.toDp() }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = MotionMath.scrimAlpha(1f)))
                    .pointerInput(Unit) { detectTapGestures { onClose() } }
                    .semantics { contentDescription = "Close the payment" }
                    .testTag("money-sheet-dim"),
            )
            Column(
                Modifier.statusBarsPadding().padding(top = MekaSpace.xl).widthIn(max = 560.dp).fillMaxWidth()
                    .animateEnterExit(
                        enter = if (reduced) fadeIn(MekaMotion.expand(true)) else slideInVertically(MekaMotion.expand(false)) { it / 3 },
                        exit = if (reduced) fadeOut(MekaMotion.expand(true)) else slideOutVertically(MekaMotion.expand(false)) { it / 3 },
                    )
                    .clip(RoundedCornerShape(topStart = MekaRadius.l, topEnd = MekaRadius.l))
                    .background(Meka.colors.surface)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .heightIn(max = PAYMENT_SHEET_MAX + barDp)
                    .navigationBarsPadding()
                    .testTag("money-sheet"),
            ) {
                val so = sort ?: shownSort[0].takeIf { row == null }
                Column(
                    Modifier.fillMaxWidth().padding(start = MekaSpace.m, end = MekaSpace.m, top = MekaSpace.m, bottom = MekaSpace.xs)
                        .testTag("money-sheet-head"),
                    verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
                ) {
                    so?.let { h ->
                        Crossfade(h.head, animationSpec = MekaMotion.appear(reduced), label = "money-sort-head") { t ->
                            Text(t, style = MekaType.sectionLabel, color = Meka.colors.textTertiary, modifier = Modifier.testTag("money-sort-head"))
                        }
                    }
                    // In the sorter the next payee cross-fades in after a pick or Skip.
                    AnimatedContent(
                        r, label = "money-sheet-payee",
                        transitionSpec = { fadeIn(MekaMotion.appear(reduced)) togetherWith fadeOut(MekaMotion.appear(reduced)) using SizeTransform(clip = false) },
                        contentKey = { it.id },
                    ) { p ->
                        Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                            Row(
                                Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
                                    heading(); contentDescription = so?.spoken ?: MoneyPaymentSheet.spoken(p)
                                },
                                verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(MekaSpace.m),
                            ) {
                                Text(p.merchant, style = MekaType.nowTitle, color = Meka.colors.textPrimary, modifier = Modifier.weight(1f))
                                if (so == null) Text(p.amount, style = MekaType.nowTitle, color = spendInk(p.moneyIn && MoneyPaymentGold.MONEY_IN_IS_GOLD),
                                    modifier = Modifier.semantics { litGold = p.moneyIn && MoneyPaymentGold.MONEY_IN_IS_GOLD })
                            }
                            Text(moneyShown(so?.line ?: MoneyPaymentSheet.sub(p)), style = MekaType.caption, color = Meka.colors.textSecondary)
                        }
                    }
                }
                // Only the chips scroll, between the payee and the foot: they fade under the payee once scrolled and into the
                // foot while more is below, and a row the undo bar's edge would cut glides up whole (EdgeSettle).
                val body = rememberScrollState()
                val edge = rememberEdgeSettle(said, body, reduced)
                val wholeFootRef = remember { arrayOfNulls<WholeFoot>(1) }
                fun Modifier.piece(key: String) = edge.piece(this, key).onGloballyPositioned { wholeFootRef[0]?.update() }
                // Found and fixing week 9, A5 (g04 9): at rest the body ends where a row starts (core BottomWhole), so a
                // mark the foot would slice waits whole below for a scroll; the body's foot is then crisp, nothing being cut.
                val gapPx = with(LocalDensity.current) { MekaSpace.xs.roundToPx() }
                // Slice 5 (g03 6): the New category form's rows are pieces too, so with the form open the marks' "Side hustle"
                // row waits whole below Cancel · Create rather than sliced by them.
                val wholeFoot = rememberWholeFoot(edge, body, gapPx, on = true)
                wholeFootRef[0] = wholeFoot
                Column(
                    Modifier.weight(1f, fill = false).fillMaxWidth().then(wholeFoot.modifier).then(edge.viewport(Modifier)).clipToBounds()
                        .edgeFades(scrolled = { body.value > 0 }, more = { said == null && body.value < body.maxValue && !wholeFoot.crisp(body.value) })
                        .verticalScroll(body)
                        .padding(start = MekaSpace.m, end = MekaSpace.m, bottom = MekaSpace.xs)
                        .testTag("money-sheet-body"),
                    verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
                ) {
                    r.receipt?.let { Text(moneyShown(it), style = MekaType.caption, color = Meka.colors.textSecondary) }
                    Text(MoneyPaymentSheet.CATEGORY_LABEL, style = MekaType.sectionLabel, color = Meka.colors.textTertiary,
                        modifier = Modifier.padding(top = MekaSpace.xs))
                    AnimatedContent(
                        making, label = "money-sheet-new",
                        transitionSpec = { fadeIn(MekaMotion.expand(reduced)) togetherWith fadeOut(MekaMotion.expand(reduced)) using SizeTransform(clip = false) },
                    ) { form ->
                        if (form) NewCategoryForm(
                            own = own,
                            onCreate = { name, tone, icon -> making = false; onNewCategory(name, tone, icon) },
                            draft = draft, piece = { k -> piece(k) },
                        ) else Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                                for (c in if (so != null) MoneySorter.chips(order, own) else MoneyPaymentSheet.chips(order, r.category, own)) {
                                    Box(Modifier.piece("cat-${c.key}")) {
                                        TripPill(c.label, on = c.on, tag = "money-sheet-cat-${c.key}", description = c.spoken, gold = MoneyPaymentGold.CHIP_IS_GOLD) { if (!c.on) onCategory(c.key) }
                                    }
                                }
                                if (!r.moneyIn) Box(Modifier.piece("new")) {
                                    TripPill(MoneyOwnCategories.NEW, tag = "money-sheet-new", description = MoneyOwnCategories.NEW_SPOKEN, gold = MoneyPaymentGold.CHIP_IS_GOLD) { forms++; making = true }
                                }
                            }
                            Text(moneyShown(MoneyPaymentSheet.ruleLine(r)), style = MekaType.caption, color = Meka.colors.textTertiary, modifier = Modifier.piece("rule"))
                        }
                    }
                    if (so == null) {
                        Text(MoneyPaymentSheet.MARKS_LABEL, style = MekaType.sectionLabel, color = Meka.colors.textTertiary,
                            modifier = Modifier.padding(top = MekaSpace.xs).piece("marks"))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                            for (t in MoneyPaymentSheet.toggles(r)) {
                                Box(Modifier.piece("mark-${t.mark}")) {
                                    TripPill(t.label, on = t.on, tag = "money-sheet-mark-${t.mark.name.lowercase()}", description = t.spoken, gold = MoneyPaymentGold.CHIP_IS_GOLD) { onMark(t.mark, !t.on) }
                                }
                            }
                        }
                    }
                }
                // What the last pick did, with Undo, rises as a bar above the foot, never below the edge among the chips.
                SheetSaidBar(said, reduced, onUndo, "money-sheet", Modifier.onSizeChanged { barPx = it.height })
                // The New category form's Cancel · Create sit above Done while it is open, so Create is in view however far
                // the colours and icons are scrolled (motion: Expand / collapse; reduced motion fades).
                AnimatedVisibility(
                    visible = making,
                    enter = if (reduced) fadeIn(MekaMotion.expand(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.expand(false)),
                    exit = if (reduced) fadeOut(MekaMotion.expand(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.expand(false)),
                ) {
                    NewCategoryFoot(draft, onCancel = { making = false }) { name, tone, icon ->
                        if (making) { making = false; onNewCategory(name, tone, icon) }
                    }
                }
                // The pill keeps its place and size and blends to an outline while Create leads (as MoneyDetailSheet's Done).
                val doneGold = MoneyPaymentGold.doneIsGold(making, draft.name.value)
                val pill = RoundedCornerShape(MekaRadius.pill)
                val fill by animateColorAsState(if (doneGold) Meka.colors.accent else Meka.colors.surfaceRaised, MekaMotion.appear(reduced), label = "money-sheet-done-fill")
                val ink by animateColorAsState(if (doneGold) Meka.colors.onAccent else Meka.colors.textPrimary, MekaMotion.appear(reduced), label = "money-sheet-done-ink")
                Row(
                    Modifier.fillMaxWidth().padding(start = MekaSpace.m, end = MekaSpace.m, top = MekaSpace.xs, bottom = MekaSpace.m)
                        .testTag("money-sheet-foot"),
                    horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs), verticalAlignment = Alignment.CenterVertically,
                ) {
                    // The sorter: Skip leaves this payee for later (it stays in Other) and the next one comes up.
                    if (so != null) Box(
                        Modifier.weight(1f).clip(pill).background(Meka.colors.surfaceRaised)
                            .clickable(role = Role.Button, onClick = onSkip).minTouch().padding(MekaSpace.xs).testTag("money-sort-skip"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(MoneySorter.SKIP, style = MekaType.metaStrong, color = Meka.colors.textPrimary)
                    }
                    Box(
                        Modifier.weight(1f).clip(pill).background(fill)
                            .then(if (doneGold) Modifier else Modifier.border(1.dp, Meka.colors.hairline, pill))
                            .clickable(role = Role.Button, onClick = onClose).semantics { litGold = doneGold }.minTouch().padding(MekaSpace.xs).testTag("money-sheet-done"),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(MoneyPaymentSheet.DONE, style = MekaType.metaStrong, color = ink)
                    }
                }
            }
        }
    }
}

/**
 * The New category form in the payment sheet: a name, one of the money palette's seven colours
 * (swatches, the chosen one ringed) and an icon (the money set, drawn in the chosen colour), then the sheet's
 * foot: Create (which also puts this payment's payee in it) or Cancel. A swatch or icon tap ticks; nothing is written until Create.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NewCategoryForm(
    own: List<MoneyOwnCategory>, onCreate: (String, Int, MoneyIcon) -> Unit,
    // Slice 3: the same form edits one of his (Accounts → YOUR CATEGORIES), starting from its name, colour and icon.
    title: String = MoneyOwnCategories.TITLE,
    startName: String = "", startTone: Int = MoneyOwnCategories.nextTone(own), startIcon: MoneyIcon = MoneyIcon.DOTS,
    // The sheet holds the form's choices itself and draws its buttons at its own foot (Cancel · Create, Cancel · Save).
    draft: CategoryDraft = rememberCategoryDraft(startName, startTone, startIcon),
    // Found and fixing week 6, A3: the edit sheet on the cover starts with the colour and icon folded into one row, so the
    // name, the cap and Merge read whole without the body scrolling under its head or into Cancel · Save.
    lookFolded: Boolean = false,
    // Found and fixing week 9, A5 slice 5: the sheet marks the form's rows as pieces, so its whole-foot rule can end the
    // body above a row of swatches or icons rather than across it.
    piece: Modifier.(String) -> Modifier = { this },
) {
    val haptics = rememberMekaHaptics()
    val reduced = Meka.reducedMotion
    var lookOpen by rememberSaveable { mutableStateOf(!lookFolded) }
    var name by draft.name
    var tone by draft.tone
    var icon by draft.icon
    val create = { MoneyOwnCategories.clean(name)?.let { onCreate(it, tone, icon) } }
    Column(Modifier.fillMaxWidth().testTag("money-new-category"), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        Text(title, style = MekaType.metaStrong, color = Meka.colors.textPrimary, modifier = Modifier.semantics { heading() }.piece("form-title"))
        Field(
            MoneyOwnCategories.NAME_HINT, value = name, onValue = { name = it.take(MoneyOwnCategories.MAX_NAME) },
            modifier = Modifier.piece("form-name").testTag("money-new-name"),
        ) { create() }
        if (!lookOpen) Box(Modifier.piece("form-look")) { LookRow(tone, icon) { lookOpen = true; haptics.tick() } }
        // Change opens the colours and icons in place (the sheet's expand; reduced motion fades).
        AnimatedVisibility(
            visible = lookOpen,
            enter = if (reduced) fadeIn(MekaMotion.expand(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.expand(false)),
            exit = fadeOut(MekaMotion.expand(reduced)),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                Text(MoneyOwnCategories.COLOUR_LABEL, style = MekaType.sectionLabel, color = Meka.colors.textTertiary, modifier = Modifier.piece("form-colour-label"))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                    for (t in MoneyOwnCategories.TONES) {
                        val on = t.tone == tone
                        Box(
                            Modifier.piece("form-tone-${t.tone}").size(48.dp).clip(CircleShape).clickable(role = Role.RadioButton) { tone = t.tone; haptics.tick() }
                                .semantics { contentDescription = MoneyOwnCategories.toneSpoken(t, on); selected = on }
                                .testTag("money-new-tone-${t.tone}"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Box(
                                Modifier.size(34.dp).clip(CircleShape).background(Meka.colors.moneyTone(t.tone))
                                    .then(if (on) Modifier.border(2.dp, Meka.colors.textPrimary, CircleShape) else Modifier),
                            )
                        }
                    }
                }
                Text(MoneyOwnCategories.ICON_LABEL, style = MekaType.sectionLabel, color = Meka.colors.textTertiary, modifier = Modifier.piece("form-icon-label"))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                    for (i in MoneyOwnCategories.ICONS) {
                        val on = i == icon
                        Box(
                            Modifier.piece("form-icon-${i.name.lowercase()}").size(48.dp).clip(RoundedCornerShape(MekaRadius.s))
                                .then(if (on) Modifier.border(2.dp, Meka.colors.moneyTone(tone), RoundedCornerShape(MekaRadius.s)) else Modifier)
                                .clickable(role = Role.RadioButton) { icon = i; haptics.tick() }
                                .semantics(mergeDescendants = true) { contentDescription = MoneyOwnCategories.iconSpoken(i, on); selected = on }
                                .testTag("money-new-icon-${i.name.lowercase()}"),
                            contentAlignment = Alignment.Center,
                        ) { MoneyIconChip(i, tone) }
                    }
                }
            }
        }
    }
}

/** The New category form's Cancel · Create at the payment sheet's foot; Create is the gold one once the form has a name. */
@Composable
private fun NewCategoryFoot(draft: CategoryDraft, onCancel: () -> Unit, onCreate: (String, Int, MoneyIcon) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = MekaSpace.m, end = MekaSpace.m, top = MekaSpace.xs).testTag("money-new-foot"),
        horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs), verticalAlignment = Alignment.CenterVertically,
    ) {
        TouchPill(MoneyOwnCategories.CANCEL, Meka.colors.surfaceRaised, Meka.colors.textSecondary,
            Modifier.testTag("money-new-cancel"), onClick = onCancel)
        Spacer(Modifier.weight(1f))
        val ready = MoneyOwnCategories.clean(draft.name.value) != null
        Box(
            Modifier.clip(RoundedCornerShape(MekaRadius.pill)).background(if (ready) Meka.colors.accent else Meka.colors.surfaceRaised)
                .clickable(role = Role.Button, enabled = ready) {
                    MoneyOwnCategories.clean(draft.name.value)?.let { onCreate(it, draft.tone.value, draft.icon.value) }
                }
                .semantics { litGold = ready; if (!ready) stateDescription = MoneyOwnCategories.NO_NAME }
                .minTouch().padding(horizontal = MekaSpace.l, vertical = MekaSpace.xs).testTag("money-new-create"),
            contentAlignment = Alignment.Center,
        ) {
            Text(MoneyOwnCategories.CREATE, style = MekaType.metaStrong, color = if (ready) Meka.colors.onAccent else Meka.colors.textTertiary)
        }
    }
}

/**
 * Found and fixing week 9, A5 (g04 9): the payment sheet's scrolling body at rest ends where a row of chips starts
 * (core [BottomWhole]), so its foot never slices a chip behind Done. [modifier] holds the body to [capPx] once the pieces
 * are laid out; [crisp] says the body's foot cuts nothing, so its "more below" fade is left off.
 */
internal class WholeFoot(private val edge: EdgeSettle, private val scroll: ScrollState, private val gapPx: Int) {
    var on by mutableStateOf(true)
    var capPx by mutableStateOf<Int?>(null)
        private set
    private var roomPx = 0

    val modifier: Modifier = Modifier.layout { m, c ->
        roomPx = if (c.hasBoundedHeight) c.maxHeight else 0
        val cap = capPx
        val p = m.measure(if (cap != null && cap < c.maxHeight) c.copy(maxHeight = cap) else c)
        layout(p.width, p.height) { p.place(0, 0) }
    }

    /** At rest, unscrolled, the foot cuts nothing. */
    fun crisp(scrolled: Int): Boolean = capPx != null && scrolled == 0

    /** Reads the laid-out pieces from the body's top, as if unscrolled, and sets the cap (null when nothing is cut). */
    fun update() {
        val top = edge.body.top
        if (!on || roomPx <= 0 || edge.body == Rect.Zero) { if (capPx != null) capPx = null; return }
        val spans = edge.pieces.values.map {
            TopWhole.Span((it.top - top).roundToInt() + scroll.value, (it.bottom - top).roundToInt() + scroll.value)
        }
        val next = BottomWhole.cap(spans, roomPx, gapPx)
        if (next != capPx) capPx = next
    }
}

@Composable
internal fun rememberWholeFoot(edge: EdgeSettle, scroll: ScrollState, gapPx: Int, on: Boolean): WholeFoot {
    val foot = remember(edge, scroll, gapPx) { WholeFoot(edge, scroll, gapPx) }
    foot.on = on
    LaunchedEffect(on) { foot.update() }
    return foot
}

/** The payment sheet's tallest height without its undo bar; the screen's own height still holds it short of the status bar. */
private val PAYMENT_SHEET_MAX = 760.dp

/** The folded "Colour and icon" row: its label, the chosen swatch and icon, then Change (48 dp, one tap opens the pickers). */
@Composable
private fun LookRow(tone: Int, icon: MoneyIcon, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button, onClick = onOpen)
            .semantics(mergeDescendants = true) { contentDescription = MoneyOwnCategories.lookSpoken(tone, icon) }
            .minTouch().padding(vertical = MekaSpace.xs).testTag("money-new-look"),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.m),
    ) {
        Text(MoneyOwnCategories.LOOK_LABEL, style = MekaType.body, color = Meka.colors.textPrimary, modifier = Modifier.weight(1f))
        Box(Modifier.size(24.dp).clip(CircleShape).background(Meka.colors.moneyTone(tone)))
        MoneyIconChip(icon, tone)
        Text(MoneyOwnCategories.LOOK_CHANGE, style = MekaType.itemMeta, color = spendInk(os.meka.core.domain.MoneyMoreGold.LINK_IS_GOLD),
            modifier = Modifier.semantics { litGold = os.meka.core.domain.MoneyMoreGold.LINK_IS_GOLD })
    }
}

/** The category form's name, colour and icon as he picks them, kept across a rotation; the edit sheet's Save reads them. */
internal class CategoryDraft(val name: MutableState<String>, val tone: MutableState<Int>, val icon: MutableState<MoneyIcon>)

@Composable
internal fun rememberCategoryDraft(startName: String, startTone: Int, startIcon: MoneyIcon): CategoryDraft {
    val name = rememberSaveable(startName) { mutableStateOf(startName) }
    val tone = rememberSaveable(startTone) { mutableStateOf(startTone) }
    val icon = rememberSaveable(startIcon) { mutableStateOf(startIcon) }
    return remember(name, tone, icon) { CategoryDraft(name, tone, icon) }
}

/** The quick sorter's heading over the payment sheet: [head] ("SORT YOUR PAYMENTS · 12 LEFT"), the payee's [line] and [spoken]. */
internal data class MoneySortHead(val head: String, val line: String, val spoken: String)
