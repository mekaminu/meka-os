package os.meka.android.lists

import os.meka.android.designsystem.DotListText
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import os.meka.android.MekaApplication
import os.meka.android.shell.SearchNav
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import os.meka.android.designsystem.TouchPill
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.lightCardEdge
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.today.SectionLabel
import os.meka.core.domain.DayChoice
import os.meka.core.domain.DecisionItem
import os.meka.core.domain.DecisionStatus
import os.meka.core.domain.DueState
import os.meka.core.domain.ListRules
import os.meka.core.domain.ListsView
import os.meka.core.domain.PromiseItem
import os.meka.core.domain.SomedayKind
import os.meka.core.domain.Task
import os.meka.core.domain.WaitingItem
import os.meka.core.facade.MekaCore
import os.meka.android.designsystem.LocalPlaceTitleKey
import os.meka.android.designsystem.sharedPlace
import os.meka.android.ask.AddChoiceRows
import os.meka.android.ask.LIFE_ADD_SHEET_TAG
import os.meka.android.ask.LifeEmptyCard
import os.meka.android.ask.LifeNumberTiles
import os.meka.android.ask.LifePageHeader
import os.meka.android.ask.LifeSheet
import os.meka.android.ask.litGold
import os.meka.core.domain.ListsGold
import os.meka.core.domain.PageInk
import os.meka.core.domain.ListsPageRules

/** Test tag of each Lists tab, and whether its label is cut at the slot's edges (read by ListsScreensTest). */
const val LIST_TAB_TAG = "list-tab"

/** Test tag of the Lists screen's own list, scrolled in bounded steps by ListsScreensTest (never performScrollToNode). */
const val LISTS_LIST_TAG = "lists-list"
val TabLabelCut = SemanticsPropertyKey<Boolean>("TabLabelCut")
/** Every tab's label size in sp (one size for all), the room left each side of its label in dp, and whether its count is drawn. */
val TabLabelSize = SemanticsPropertyKey<Float>("TabLabelSize")
val TabLabelRoom = SemanticsPropertyKey<Float>("TabLabelRoom")
val TabCountShown = SemanticsPropertyKey<Boolean>("TabCountShown")
/** Whether a tab's label is drawn in the strong ink (only the picked tab's is, week 9 A15). */
val TabInkStrong = SemanticsPropertyKey<Boolean>("TabInkStrong")
/** Walk-through 2026-12-27 A1: a [Field]'s shown hint is a saved value, drawn in the strong ink. */
val FieldSavedInk = SemanticsPropertyKey<Boolean>("FieldSavedInk")
var SemanticsPropertyReceiver.fieldSavedInk by FieldSavedInk

/** The lists, in the order of the tabs; [short] is the label when five don't fit (the closed Fold). */
enum class ListTab(val label: String, val short: String = label) {
    WAITING("Promises", "Promises"), SOMEDAY("Someday"), DECISIONS("Decisions"), RENEWALS("Renewals"), SHOPPING("Shopping");

    /** The core's name for this list ([ListsPageRules.tabFor]). */
    val key: String get() = name.lowercase()
}

/**
 * LISTS (build plan M1): Promises both ways (People, slice 1: what you promised, with a by-day, then what you're
 * waiting for, with chase dates), Someday (kinds), Decisions (review dates) and Renewals (the
 * renewals and bills radar, see RenewalsSection.kt) and Shopping (the shared shopping list, ShoppingSection.kt). One screen with five tabs; the lit tab pill springs across. Tapping a row unfolds its actions in place; "Got it" and "Do it now" make the
 * row leave like a completion (light haptic). Due chases and reviews read in the strong ink ([ListsGold]: + Add is the page's one gold). Nothing is chased,
 * decided or promoted for you. Reduced motion: cross-fades only.
 *
 * In the page shape (every page under Ask in one shape, slice 17, approved 2026-11-11, `LifePage.dc.html`): the title
 * with its ⓘ, one gold + Add whose sheet holds every way in (each list's own form, no open input boxes on the page),
 * and three numbers (promises due or to chase, the next renewal, shopping to buy) above the tabs. An add closes the
 * sheet and shows the tab it landed on. Motion: the ⓘ unfolds and the sheet rises on the expand spring (LifePageParts).
 */
@Composable
fun ListsRoute(core: MekaCore, initialTab: ListTab? = null) {
    val view by core.listsView.collectAsState()
    val cars by core.carsView.collectAsState()
    // Two cars: the car just removed ("id<TAB>title"), for its Undo line.
    var removedCar by rememberSaveable { mutableStateOf<String?>(null) }
    var tab by rememberSaveable { mutableStateOf(initialTab ?: ListTab.WAITING) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    // Renewals keep their email, slice 2: the Renewals tab's Coming up · All · Done.
    var renewalTab by rememberSaveable { mutableStateOf(os.meka.core.domain.RenewalTab.COMING_UP) }
    val scope = rememberCoroutineScope()
    val haptics = rememberMekaHaptics()
    val act: (suspend () -> Unit) -> Unit = { body -> scope.launch { runCatching { body() } } }
    val toggle: (String) -> Unit = { id -> open = if (open == id) null else id }
    val leave: (suspend () -> Unit) -> Unit = { body -> haptics.light(); open = null; act(body) }
    // A search result opened here: switch to its tab and unfold its row.
    val app = LocalContext.current.applicationContext as MekaApplication
    val openItem by app.openItem.collectAsState()
    LaunchedEffect(openItem) {
        val item = openItem ?: return@LaunchedEffect
        val t = SearchNav.listTab(item.target) ?: return@LaunchedEffect
        tab = t; open = item.id
        app.openItem.value = null
    }

    val page = remember(view) { core.listsPage(view) }
    var infoOpen by rememberSaveable { mutableStateOf(false) }
    var addOpen by rememberSaveable { mutableStateOf(false) }
    var addChosen by rememberSaveable { mutableStateOf<String?>(null) }
    // An add from the sheet: close it, show the list it landed on, a light haptic.
    val added: (String, suspend () -> Unit) -> Unit = { choice, body ->
        haptics.light(); addOpen = false; addChosen = null; open = null
        ListTab.entries.firstOrNull { it.key == ListsPageRules.tabFor(choice) }?.let { tab = it }
        act(body)
    }

    Box(Modifier.fillMaxSize()) {
    LazyColumn(
        Modifier.fillMaxSize().background(Meka.colors.background).testTag(LISTS_LIST_TAG),
        contentPadding = PaddingValues(horizontal = MekaSpace.gutter, vertical = MekaSpace.xl),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        item(key = "title") {
            LifePageHeader(
                page.title, page.info, infoOpen,
                titleModifier = Modifier.sharedPlace(LocalPlaceTitleKey.current).appear(rememberAppearance(0)),
                emptyCardAdds = ListsPageRules.showsBlankCard(view),
                onInfo = { haptics.tick(); infoOpen = !infoOpen },
                onAdd = { haptics.tick(); addOpen = true },
            )
        }
        // Walk-through 2026-12-27 A10 (g13 6): every list empty is one raised card under the header, not a line over
        // five tabs with nothing under the lit one. Its one gold button opens + Add's choices; + Add steps back beside it.
        if (ListsPageRules.showsBlankCard(view)) item(key = "blank") {
            LifeEmptyCard(ListsPageRules.BLANK_CARD_LINE, ListsPageRules.ADD_FIRST, Modifier.animateItem().appear(rememberAppearance(1))) {
                haptics.tick(); addChosen = null; addOpen = true
            }
        }
        ListsPageRules.summaryShown(view)?.let { summary -> item(key = "due") {
            Text(
                summary,
                style = MekaType.itemMeta,
                color = if (view.dueLine != null) listInk(ListsGold.DUE_LINE_IS_GOLD) else Meka.colors.textSecondary,
                modifier = Modifier.animateItem().semantics { litGold = view.dueLine != null && ListsGold.DUE_LINE_IS_GOLD }.appear(rememberAppearance(1)),
            )
        } }
        // A blank page says it once, in its card above (walk-through 2026-11-22, A15): no "None" tiles under it.
        if (ListsPageRules.showsTiles(view)) item(key = "tiles") {
            LifeNumberTiles(page.tiles, Modifier.animateItem().padding(vertical = MekaSpace.xs).appear(rememberAppearance(2)))
        }
        if (ListsPageRules.showsTabs(view)) item(key = "tabs") {
            Tabs(tab, view, Modifier.animateItem().padding(bottom = MekaSpace.m).appear(rememberAppearance(3))) { t ->
                if (t != tab) { haptics.tick(); tab = t; open = null }
            }
        }
        if (ListsPageRules.showsTabs(view)) when (tab) {
            ListTab.WAITING -> waiting(view, open, toggle, core, act, leave)
            ListTab.SOMEDAY -> someday(view, open, toggle, core, act, leave)
            ListTab.DECISIONS -> decisions(view, open, toggle, core, act, leave)
            ListTab.RENEWALS -> renewals(
                view.renewals, ListsPageRules.tabEmpty(view, "renewals"), cars, core.todayEpochDay(), open, toggle, core, act, leave, removedCar, { removedCar = it },
                renewalTab, { t -> if (t != renewalTab) { renewalTab = t; open = null } },
            ) { haptics.light() }
            ListTab.SHOPPING -> shopping(view.shopping, ListsPageRules.tabEmpty(view, "shopping"), core, act)
        }
    }
    // + Add: which list, then that list's own form (what each asked for before, now behind + Add).
    LifeSheet(addOpen, page.addTitle, LIFE_ADD_SHEET_TAG, closeIsGold = ListsGold.SHEET_CLOSE_IS_GOLD, onClose = { addOpen = false }) {
        AddChoiceRows(page.addChoices, addChosen, chosenIsGold = ListsGold.SHEET_CHOICE_IS_GOLD) { c -> haptics.tick(); addChosen = c.key }
        addChosen?.let { c -> when (c) {
            ListsPageRules.ADD_PROMISE, ListsPageRules.ADD_WAITING -> AddWaiting(
                promise = c == ListsPageRules.ADD_PROMISE,
                addWaiting = { title, who, days -> added(c) { core.addWaiting(title, who, days) } },
                addPromise = { title, to, days -> added(c) { core.addPromise(title, to, days) } },
            )
            ListsPageRules.ADD_SOMEDAY -> AddSomeday { title, kind -> added(c) { core.addSomeday(title, kind) } }
            ListsPageRules.ADD_DECISION -> AddDecision { s, why, days -> added(c) { core.recordDecision(s, why, days) } }
            ListsPageRules.ADD_RENEWAL -> AddRenewal(core.todayEpochDay()) { n ->
                added(c) { core.addRenewal(n.title, n.kind, n.dueDay, n.repeat, n.cost, n.cancelByDaysBefore) }
            }
            ListsPageRules.ADD_SHOPPING -> AddShopping { text -> added(c) { core.addShopping(text) } }
            else -> Unit
        } }
    }
    }
}

private fun LazyListScope.waiting(
    view: ListsView, open: String?, toggle: (String) -> Unit, core: MekaCore,
    act: (suspend () -> Unit) -> Unit, leave: (suspend () -> Unit) -> Unit,
) {
    if (view.waiting.isEmpty() && view.promised.isEmpty()) {
        ListsPageRules.tabEmpty(view, "waiting")?.let { empty("waiting", it) }
        return
    }
    if (view.promised.isNotEmpty()) {
        item(key = "label-promised") { SectionLabel("You promised", Modifier.animateItem().padding(start = LIST_CARD_INSET, top = MekaSpace.xs)) }
        items(view.promised, key = { "p-${it.id}" }) { p: PromiseItem ->
            ListRow(p.title, p.meta, p.state, open == p.id, { toggle(p.id) }, Modifier.animateItem()) {
                p.notes?.let { Text(it, style = MekaType.body, color = Meka.colors.textSecondary) }
                Actions {
                    Action("Kept") { leave { core.keptPromise(p.id) } }
                    Action("Delete", critical = true) { leave { core.deletePromise(p.id) } }
                }
                Choices("Change the day", ListRules.PROMISE_CHOICES) { days -> act { core.setPromiseBy(p.id, days) } }
            }
        }
    }
    // Walk-through 2026-12-06 A12: with no promise left, the waiting rows still sit under their own heading.
    if (view.waiting.isNotEmpty()) {
        val top = if (view.promised.isEmpty()) MekaSpace.xs else MekaSpace.m
        item(key = "label-waiting") { SectionLabel("Waiting for", Modifier.animateItem().padding(start = LIST_CARD_INSET, top = top)) }
    }
    items(view.waiting, key = { "w-${it.id}" }) { w ->
        ListRow(w.title, w.meta, w.state, open == w.id, { toggle(w.id) }, Modifier.animateItem()) {
            w.notes?.let { Text(it, style = MekaType.body, color = Meka.colors.textSecondary) }
            Actions {
                Action("Chased") { act { core.chased(w.id, ListRules.DEFAULT_CHASE_DAYS) } }
                Action("Got it") { leave { core.received(w.id) } }
                Action("Delete", critical = true) { leave { core.deleteWaiting(w.id) } }
            }
            Choices("Chase", ListRules.CHASE_CHOICES) { days -> act { core.setChase(w.id, days) } }
        }
    }
}

private fun LazyListScope.someday(
    view: ListsView, open: String?, toggle: (String) -> Unit, core: MekaCore,
    act: (suspend () -> Unit) -> Unit, leave: (suspend () -> Unit) -> Unit,
) {
    ListsPageRules.tabEmpty(view, "someday")?.let { empty("someday", it) }
    view.someday.forEach { g ->
        item(key = "g-${g.kind.name}") {
            SectionLabel(g.label, Modifier.animateItem().padding(start = LIST_CARD_INSET, top = MekaSpace.m))
        }
        items(g.items, key = { "s-${it.id}" }) { t: Task ->
            ListRow(t.title, null, DueState.NONE, open == t.id, { toggle(t.id) }, Modifier.animateItem()) {
                t.notes?.let { Text(it, style = MekaType.body, color = Meka.colors.textSecondary) }
                Actions {
                    Action("Do it now") { leave { core.promoteSomeday(t.id) } }
                    Action("Delete", critical = true) { leave { core.delete(t.id) } }
                }
                KindChoices(t.somedayKind ?: SomedayKind.IDEA) { k -> act { core.setSomedayKind(t.id, k) } }
            }
        }
    }
}

private fun LazyListScope.decisions(
    view: ListsView, open: String?, toggle: (String) -> Unit, core: MekaCore,
    act: (suspend () -> Unit) -> Unit, leave: (suspend () -> Unit) -> Unit,
) {
    ListsPageRules.tabEmpty(view, "decisions")?.let { empty("decisions", it) }
    items(view.decisions, key = { "d-${it.id}" }) { d: DecisionItem ->
        ListRow(d.statement, d.meta, d.state, open == d.id, { toggle(d.id) }, Modifier.animateItem()) {
            d.rationale?.let { Text("Why: $it", style = MekaType.body, color = Meka.colors.textSecondary) }
            var replacing by rememberSaveable(d.id) { mutableStateOf(false) }
            Actions {
                if (d.status != DecisionStatus.REVISITING) Action("Revisit") { act { core.revisitDecision(d.id) } }
                Action("Replace…") { replacing = !replacing }
                Action("Delete", critical = true) { leave { core.deleteDecision(d.id) } }
            }
            Choices(if (d.state == DueState.DUE) "Still right · review again" else "Review", ListRules.REVIEW_CHOICES) { days ->
                act { core.keepDecision(d.id, days) }
            }
            AnimatedVisibility(replacing, enter = unfold(), exit = fold()) {
                Field("What did you decide instead?", Modifier.padding(top = MekaSpace.xs)) { s ->
                    replacing = false
                    leave { core.replaceDecision(d.id, s, null, null) }
                }
            }
        }
    }
}

internal fun LazyListScope.empty(key: String, line: String) = item(key = "empty-$key") {
    Text(line, style = MekaType.body, color = Meka.colors.textSecondary, modifier = Modifier.animateItem().padding(horizontal = MekaSpace.xs, vertical = MekaSpace.xs))
}

/**
 * Five tabs on a quiet track; the lit pill springs to the chosen one. Every label is drawn at one size, the largest
 * (caption down to 10 sp) at which the longest one keeps [TAB_LABEL_ROOM] clear of its pill's edges on both sides, so
 * "Decisions" is never smaller than the rest and "Shopping" never touches the pill (walk-through A16). Counts sit
 * beside the labels when there's room; on a narrow slot (the closed Fold) they sit on a small line under the label
 * instead of being dropped. The short labels are used when a slot is narrower than 84 dp.
 */
@Composable
private fun Tabs(current: ListTab, view: ListsView, modifier: Modifier, choose: (ListTab) -> Unit) {
    val tabs = ListTab.entries
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // Works by hand (quality gate): the track and the lit pill look as before (a 40 dp pill inside a 48 dp track), but
    // each tab's touch is the track's full 48 dp height, not the 40 dp pill.
    BoxWithConstraints(modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.pill)).lightCardEdge(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.surface).padding(horizontal = MekaSpace.xxs)) {
        val slot = maxWidth / tabs.size
        val roomForCounts = slot >= 104.dp
        val shortLabels = slot < 84.dp
        // Week 9 A9 (g12 14): no count where a tile above already says the same number ("5 to buy" over "Shopping 5").
        val counts = tabs.associateWith { t -> ListsPageRules.tabCount(view, t.name.lowercase()) }
        fun label(t: ListTab): String = (if (shortLabels) t.short else t.label).let { val c = counts.getValue(t); if (c > 0 && roomForCounts) "$it $c" else it }
        val labelSize = remember(slot, tabs.map { label(it) }, density) {
            val room = with(density) { (slot - TAB_LABEL_ROOM * 2).toPx() }
            tabLabelSize { size -> tabs.maxOf { measurer.measure(label(it), MekaType.caption.copy(fontSize = size), maxLines = 1, softWrap = false).size.width.toFloat() } <= room } // type: ok (one size for every tab, found by measuring)
        }
        val labelStyle = MekaType.caption.copy(fontSize = labelSize, lineHeight = labelSize * 1.2f) // type: ok (caption at the size every tab fits)
        val countStyle = MekaType.micro.copy(fontSize = (labelSize.value - 1f).coerceAtLeast(TAB_MIN_SIZE.value).sp, lineHeight = labelSize * 1.1f) // type: ok (the count line under a tab, a step under its label)
        val x by animateDpAsState(slot * tabs.indexOf(current), MekaMotion.replan(Meka.reducedMotion), label = "lists-pill")
        Box(Modifier.offset(x = x).padding(vertical = MekaSpace.xxs).width(slot).height(40.dp).clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.surfaceRaised))
        Row(Modifier.fillMaxWidth()) {
            tabs.forEach { t ->
                val count = counts.getValue(t)
                val due = when (t) {
                    ListTab.WAITING -> view.chaseDue + view.promisesDue; ListTab.DECISIONS -> view.reviewsDue; ListTab.RENEWALS -> view.renewalsDue; else -> 0
                }
                // Week 9 A15 (g12 13): one ink rule, the picked tab strong and the rest the quiet grey, due or not.
                val ink = ListsGold.tabInk(t == current, due)
                val color by animateColorAsState(
                    if (ink == PageInk.STRONG) Meka.colors.textPrimary else Meka.colors.textSecondary, MekaMotion.appear(Meka.reducedMotion), label = "tab",
                )
                val countUnder = count > 0 && !roomForCounts
                var cut by remember(t) { mutableStateOf(false) }
                var room by remember(t) { mutableStateOf(0f) }
                Box(
                    Modifier.weight(1f).height(MekaSpace.touch).clip(RoundedCornerShape(MekaRadius.pill))
                        .clickable(role = Role.Tab) { choose(t) }
                        .testTag(LIST_TAB_TAG)
                        .clearAndSetSemantics {
                            contentDescription = t.label + (if (due > 0) ", $due due" else "") + ", $count"
                            selected = t == current
                            this[TabLabelCut] = cut
                            this[TabLabelSize] = labelSize.value
                            this[TabLabelRoom] = room
                            this[TabCountShown] = count > 0 && (roomForCounts || countUnder)
                            litGold = due > 0 && ListsGold.TAB_IS_GOLD
                            this[TabInkStrong] = ink == PageInk.STRONG
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        BasicText(
                            label(t), maxLines = 1, softWrap = false,
                            style = labelStyle.copy(color = color),
                            onTextLayout = {
                                cut = it.hasVisualOverflow
                                room = with(density) { ((slot.toPx() - it.size.width) / 2f).toDp().value }
                            },
                        )
                        if (countUnder) BasicText("$count", maxLines = 1, softWrap = false, style = countStyle.copy(color = color))
                    }
                }
            }
        }
    }
}

/** Clear space kept between a tab's label and its pill's edge, on each side. */
internal val TAB_LABEL_ROOM = 6.dp
private val TAB_MIN_SIZE = 10.sp // type: ok (the smallest a tab label goes)

/** The largest label size, caption down to 10 sp in half steps, at which [fits]; 10 sp when none does. */
internal fun tabLabelSize(fits: (TextUnit) -> Boolean): TextUnit {
    var size = MekaType.caption.fontSize.value
    while (size > TAB_MIN_SIZE.value) {
        if (fits(size.sp)) return size.sp
        size -= 0.5f
    }
    return TAB_MIN_SIZE
}

/** Each row's card, for the screen tests (walk-through 2026-11-22 A17: rows are cards, not bare text). */
const val LIST_ROW_CARD_TAG = "list-row-card"

/** Inside a row's card the words start this far in, as in Renewals' cards; the headings over the cards start there too. */
internal val LIST_CARD_INSET = MekaSpace.m

/**
 * A list row, drawn as a card: title and meta; tapping unfolds [details] in place (reduced motion: cross-fade). When the meta changes
 * (a new chase date, a renewal rolling on) the new line slides up into place.
 */
@Composable
internal fun ListRow(
    title: String, meta: String?, state: DueState, expanded: Boolean, onToggle: () -> Unit, modifier: Modifier,
    metaGlue: ((String) -> String)? = null,
    details: @Composable () -> Unit,
) {
    // Walk-through 2026-11-22 A17: every row is its own card, as Renewals' are (Promises, Shopping, Home upkeep, Car and
    // Money dates floated on the page). The card stays on the surface when opened, so its raised chips still show.
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.l)).lightCardEdge(RoundedCornerShape(MekaRadius.l)).background(Meka.colors.surface).testTag(LIST_ROW_CARD_TAG)) {
        Column(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = if (expanded) "Hide actions" else "Show actions") { onToggle() }
                .minTouch().padding(horizontal = LIST_CARD_INSET, vertical = MekaSpace.xs),
        ) {
            Text(title, style = MekaType.itemTitle, color = Meka.colors.textPrimary)
            meta?.let { m ->
                val reduced = Meka.reducedMotion
                AnimatedContent(m, transitionSpec = { metaRoll(reduced) }, label = "row-meta") { line ->
                    val ink = if (state == DueState.DUE) listInk(ListsGold.ROW_DUE_IS_GOLD) else Meka.colors.textSecondary
                    val lit = Modifier.semantics { litGold = state == DueState.DUE && ListsGold.ROW_DUE_IS_GOLD }
                    // Found and fixing week 10, A7 (g13 9): a " · " meta given its glue is laid at its dots, so Money dates'
                    // cover reads "Tax, ISA, contracts and pension / Dates only", never "… · dates / only".
                    if (metaGlue != null) DotListText(line, style = MekaType.itemMeta, color = ink, glue = metaGlue, textModifier = lit)
                    else Text(line, style = MekaType.itemMeta, color = ink, modifier = lit)
                }
            }
        }
        AnimatedVisibility(expanded, enter = unfold(), exit = fold()) {
            Column(
                Modifier.fillMaxWidth().padding(start = LIST_CARD_INSET, end = LIST_CARD_INSET, bottom = MekaSpace.m),
                verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
            ) { details() }
        }
    }
}

private fun metaRoll(reduced: Boolean): ContentTransform =
    if (reduced) fadeIn(MekaMotion.appear(true)) togetherWith fadeOut(MekaMotion.appear(true))
    else (slideInVertically(MekaMotion.replan(false)) { it / 2 } + fadeIn(MekaMotion.appear(false))) togetherWith
        (slideOutVertically(MekaMotion.replan(false)) { -it / 2 } + fadeOut(MekaMotion.appear(false)))

@Composable
internal fun unfold() = if (Meka.reducedMotion) fadeIn(MekaMotion.expand(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false))

@Composable
internal fun fold() = if (Meka.reducedMotion) fadeOut(MekaMotion.expand(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false))

@Composable
internal fun Actions(content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) { content() }
}

/** The accent where [ListsGold] says gold, else the page's strong ink. */
@Composable
internal fun listInk(gold: Boolean): androidx.compose.ui.graphics.Color = if (gold) Meka.colors.accent else Meka.colors.textPrimary

/**
 * A row's or a sheet's action, a drawn pill and never a bare word (week 8, A15): in the page's ink, or filled [gold] when
 * it leads its sheet (+ Add's Add). [compact] beside a row's words; [fill] the surface's on a raised card.
 */
@Composable
internal fun Action(
    label: String, critical: Boolean = false, gold: Boolean = ListsGold.ROW_ACTION_IS_GOLD, compact: Boolean = false,
    fill: androidx.compose.ui.graphics.Color = Meka.colors.surfaceRaised, onClick: () -> Unit,
) {
    val lead = gold && !critical
    TouchPill(
        label, if (lead) Meka.colors.accent else fill,
        if (critical) Meka.colors.critical else if (lead) Meka.colors.onAccent else listInk(false),
        Modifier.semantics { litGold = lead }, pad = if (compact) MekaSpace.xs else MekaSpace.m,
        style = if (compact) MekaType.caption else MekaType.itemMeta, onClick = onClick,
    )
}

/** A chip on Lists and in its sheets: the chosen one filled in the strong ink ([ListsGold.CHIP_IS_GOLD]). */
@Composable
internal fun ListChip(label: String, lit: Boolean, onClick: () -> Unit) {
    val gold = ListsGold.CHIP_IS_GOLD
    Box(Modifier.semantics { litGold = lit && gold }) {
        Chip(
            label, lit, litFill = listInk(gold), litInk = if (gold) Meka.colors.onAccent else Meka.colors.background,
            onClick = onClick,
        )
    }
}

/** A label and a scrolling row of date presets. */
@Composable
private fun Choices(label: String, choices: List<DayChoice>, choose: (Int?) -> Unit) {
    Column {
        Text(label, style = MekaType.caption, color = Meka.colors.textTertiary)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = MekaSpace.xxs), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            choices.forEach { c -> ListChip(c.label, false) { choose(c.days) } }
        }
    }
}

@Composable
private fun KindChoices(current: SomedayKind, choose: (SomedayKind) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        ListRules.SOMEDAY_KINDS.forEach { k -> ListChip(ListRules.kindLabel(k), k == current) { choose(k) } }
    }
}

@Composable
internal fun Chip(
    label: String, lit: Boolean,
    /** The chosen chip's fill and words: gold by default; a page whose one gold is elsewhere passes the strong ink (A15). */
    litFill: androidx.compose.ui.graphics.Color = Meka.colors.accent, litInk: androidx.compose.ui.graphics.Color = Meka.colors.onAccent,
    onClick: () -> Unit,
) {
    val bg by animateColorAsState(if (lit) litFill else Meka.colors.surfaceRaised, MekaMotion.appear(Meka.reducedMotion), label = "chip")
    // Works by hand (quality gate): a slim pill drawn inside its 48 dp touch target (the touch is outside the drawn
    // pill, as TouchPill), so a chip row stays light and every chip answers a finger.
    Text(
        label, style = MekaType.caption, color = if (lit) litInk else Meka.colors.textPrimary, maxLines = 1,
        modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill))
            .semantics { selected = lit }
            .clickable(role = Role.Button) { onClick() }
            .minTouch()
            .clip(RoundedCornerShape(MekaRadius.pill)).background(bg)
            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
    )
}

/**
 * A one-line field in a raised pill; Done submits and clears ([keep]: submits and keeps what's typed, for a field
 * that shows a saved value). [description] is what TalkBack reads (the hint unless given).
 */
@Composable
internal fun Field(
    hint: String, modifier: Modifier = Modifier, value: String? = null, onValue: ((String) -> Unit)? = null,
    description: String = hint, keep: Boolean = false, tag: String? = null,
    trailing: (@Composable () -> Unit)? = null, saved: Boolean = false, onDone: (String) -> Unit,
) {
    var own by rememberSaveable(hint) { mutableStateOf("") }
    val text = value ?: own
    val set: (String) -> Unit = onValue ?: { own = it }
    // [trailing] (e.g. Kids' Clear) sits inside the pill's end, so a field with it is as wide as one without.
    Box(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.surfaceRaised)
            .then(if (tag != null) Modifier.testTag(tag) else Modifier),
    ) {
      Box(Modifier.fillMaxWidth().padding(
          start = MekaSpace.l, top = MekaSpace.m, bottom = MekaSpace.m,
          end = if (trailing != null) FIELD_TRAILING_ROOM else MekaSpace.l,
      )) {
        // Walk-through 2026-12-27 A1 (g04 4): a [saved] value shown in the hint's place ("Due on the 23rd") is drawn in the
        // strong ink, so it never reads as grey as a placeholder ("Statement balance, e.g. £640").
        if (text.isEmpty()) Text(hint, style = MekaType.body, color = if (saved) Meka.colors.textPrimary else Meka.colors.textTertiary,
            modifier = Modifier.semantics { fieldSavedInk = saved })
        BasicTextField(
            value = text,
            onValueChange = set,
            singleLine = true,
            textStyle = MekaType.body.copy(color = Meka.colors.textPrimary),
            cursorBrush = SolidColor(Meka.colors.accent),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (text.isNotBlank()) { onDone(text); if (!keep) set("") } }),
            modifier = Modifier.fillMaxWidth().semantics { contentDescription = description },
        )
      }
      if (trailing != null) Box(Modifier.align(Alignment.CenterEnd).padding(end = MekaSpace.xs)) { trailing() }
    }
}

/** Room at a field's end for its trailing button: a 48 dp target plus its 8 dp inset. */
private val FIELD_TRAILING_ROOM = 56.dp

/**
 * Add to Promises (+ Add's Something I promised / Something I'm waiting for): what, then (once typing) who and when —
 * a chase date for waiting, a by-day for a promise.
 */
@Composable
private fun AddWaiting(promise: Boolean, addWaiting: (String, String?, Int?) -> Unit, addPromise: (String, String?, Int?) -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    var who by rememberSaveable { mutableStateOf("") }
    var chase by rememberSaveable { mutableStateOf<Int?>(ListRules.DEFAULT_CHASE_DAYS) }
    var byDays by rememberSaveable { mutableStateOf<Int?>(null) }
    val submit = {
        if (title.isNotBlank()) {
            if (promise) addPromise(title, who.ifBlank { null }, byDays) else addWaiting(title, who.ifBlank { null }, chase)
            title = ""; who = ""; chase = ListRules.DEFAULT_CHASE_DAYS; byDays = null
        }
    }
    Column(Modifier.padding(top = MekaSpace.l), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        Field(if (promise) "I promised to…" else "Waiting for…", value = title, onValue = { title = it }) { submit() }
        AnimatedVisibility(title.isNotBlank(), enter = unfold(), exit = fold()) {
            Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                Field(if (promise) "To whom (optional)" else "From whom (optional)", value = who, onValue = { who = it }) { submit() }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                    if (promise) {
                        ListRules.PROMISE_CHOICES.forEach { c -> ListChip(c.label, byDays == c.days) { byDays = c.days } }
                    } else {
                        ListRules.CHASE_CHOICES.forEach { c -> ListChip(if (c.days == null) c.label else "Chase ${c.label.lowercase()}", chase == c.days) { chase = c.days } }
                    }
                }
                Action("Add", gold = ListsGold.SHEET_ADD_IS_GOLD) { submit() }
            }
        }
    }
}

@Composable
private fun AddSomeday(add: (String, SomedayKind) -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf(SomedayKind.IDEA) }
    val submit = { if (title.isNotBlank()) { add(title, kind); title = "" } }
    Column(Modifier.padding(top = MekaSpace.l), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        Field("Someday…", value = title, onValue = { title = it }) { submit() }
        AnimatedVisibility(title.isNotBlank(), enter = unfold(), exit = fold()) {
            Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                KindChoices(kind) { kind = it }
                Action("Add", gold = ListsGold.SHEET_ADD_IS_GOLD) { submit() }
            }
        }
    }
}

@Composable
private fun AddDecision(add: (String, String?, Int?) -> Unit) {
    var statement by rememberSaveable { mutableStateOf("") }
    var why by rememberSaveable { mutableStateOf("") }
    var review by rememberSaveable { mutableStateOf<Int?>(null) }
    val submit = { if (statement.isNotBlank()) { add(statement, why.ifBlank { null }, review); statement = ""; why = ""; review = null } }
    Column(Modifier.padding(top = MekaSpace.l).widthIn(max = 720.dp), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        Field("I decided…", value = statement, onValue = { statement = it }) { submit() }
        AnimatedVisibility(statement.isNotBlank(), enter = unfold(), exit = fold()) {
            Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                Field("Why (optional)", value = why, onValue = { why = it }) { submit() }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                    ListRules.REVIEW_CHOICES.forEach { c -> ListChip(if (c.days == null) c.label else "Review ${c.label.lowercase()}", review == c.days) { review = c.days } }
                }
                Action("Add", gold = ListsGold.SHEET_ADD_IS_GOLD) { submit() }
            }
        }
    }
}
