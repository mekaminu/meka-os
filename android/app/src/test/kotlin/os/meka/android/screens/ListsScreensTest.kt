package os.meka.android.screens

import android.os.Looper
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import kotlin.test.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.android.lists.LISTS_LIST_TAG
import os.meka.android.lists.LIST_ROW_CARD_TAG
import os.meka.android.lists.LIST_TAB_TAG
import os.meka.android.lists.ListTab
import os.meka.android.lists.ListsRoute
import os.meka.android.lists.TabLabelCut
import os.meka.android.lists.TabLabelSize
import os.meka.android.lists.TabLabelRoom
import os.meka.android.lists.TabCountShown
import os.meka.android.lists.TabInkStrong
import os.meka.android.lists.TAB_LABEL_ROOM
import os.meka.core.domain.LifePageRules
import os.meka.core.domain.ListRules
import os.meka.core.domain.RenewalBoardRules
import os.meka.android.notify.NOTIFY_CHOICE_SHEET_TAG
import androidx.compose.ui.test.hasAnyAncestor
import os.meka.core.domain.ObligationKind
import os.meka.core.domain.RenewalRepeat
import os.meka.core.domain.ShoppingRules
import os.meka.core.domain.ListsPageRules
import os.meka.core.domain.PromiseItem
import os.meka.android.ask.LIFE_ADD_GOLD_TAG
import os.meka.android.ask.LIFE_ADD_SHEET_TAG
import os.meka.android.ask.LitGoldKey
import os.meka.core.domain.SomedayKind
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore
import kotlin.random.Random

/**
 * The quality gate, slice 10 (build plan: "the same shots for every other screen, Lists next"): the Lists screen on the
 * Fold's cover and inner screens. Promises with nothing on, one promise and a full set ([ShotLife.OWED], the set People's
 * shots read too: three promises, four things waited for, one due to chase today, one with a long title), Dark and Light; then Shopping and Renewals with a full
 * list. Saved under `lists/` (the `fold-screens` artifact, then the `screens` branch's docs/screens/fold/lists/) and read
 * for nonsense on screen, cut lines, words broken in two, and the five tabs' labels cut at their slots' edges (the
 * cover screen gives each about 61 dp). Invented data only (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class ListsScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London

    private fun core(): MekaCore = MekaCore(
        householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
        secureRandom = Random(19), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    private companion object {
        const val SETTLE_MS = 3_000L
    }

    private enum class Fill { EMPTY, ONE, MANY }

    /** The fixture's renewals as one line: Car insurance (3 days, cancel by 1 before) and £10.99 a month (12 days). */
    private val RENEWALS_LINE = "2 in the next 30 days · 1 to cancel · about £552 a year"

    private fun showing(tab: String) = "Showing ${tab.lowercase()}. Opens the choices"

    private fun titles(tab: ListTab, fill: Fill): List<String> = when {
        fill == Fill.EMPTY -> emptyList()
        tab == ListTab.SHOPPING -> listOf("Milk", "Bread", "Washing-up liquid", "Bananas", "Coffee beans")
        tab == ListTab.RENEWALS -> ShotLife.RENEWAL_TITLES
        fill == Fill.ONE -> listOf(ShotLife.OWED.first().title)
        else -> ShotLife.OWED.map { it.title }
    }

    private fun shoot(name: String, tab: ListTab, fill: Fill, theme: ThemeChoice = ThemeChoice.DARK): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        val core = core()
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            // Week 6 A11 (g6d 2): the same promises and waiting-fors People's shots read.
            if (fill != Fill.EMPTY) ShotLife.addOwed(core, full = fill == Fill.MANY)
            if (fill == Fill.MANY) {
                core.addSomeday("Weekend in the Lakes", SomedayKind.TRIP)
                core.recordDecision("Keep the old car one more year", "It passed its MOT", 90)
                // Week 6 A11: the same car insurance as Life admin's and Car's shots (Sat 24 Oct, ShotCar), not Mon 26
                // Oct (Home insurance's day there); cancel by the day before, so still "cancel in 2 days". Week 9 A4:
                // from ShotLife, so Working on's Renewals watcher watches the same three.
                ShotLife.addRenewals(core)
                core.addShopping("Milk, Bread, Washing-up liquid, Bananas, Coffee beans")
            }
            core.tick()
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    ListsRoute(core, initialTab = tab)
                }
            }
        }
        compose.mainClock.advanceTimeBy(SETTLE_MS)
        compose.waitForIdle()
        // Shot first, so a failing screen is still in the `fold-screens` artifact to look at.
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("lists", name))
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertReadable(compose, name, titles(tab, fill), mustShow = false)
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertShows(compose, name, "Lists")
        if (fill != Fill.EMPTY) assertTabsWhole(name)
        assertOneGold(name, blank = fill == Fill.EMPTY)
        if (tab == ListTab.WAITING && fill == Fill.MANY) assertRowsUnderHeadings(name)
        if (fill != Fill.EMPTY && tab != ListTab.RENEWALS) assertRowsInCards(name, titles(tab, fill))
        // Week 10 A11 (g13 5): no "Nothing to chase…" sentence over tiles that say it, and the tiles are numbers.
        if (fill != Fill.EMPTY) listOf(ListsPageRules.NOTHING_DUE, "promise either way", "promises either way", "No dates", "to renew yet").forEach { said ->
            if (compose.onAllNodes(hasText(said, substring = true)).fetchSemanticsNodes().isNotEmpty()) fail("$name: Lists still says \"$said\" over its tiles")
        }
        when {
            // Nothing on any list: one line says so and how to start, said once (walk-through 2026-11-22, A15): no
            // "None" tiles, no tab instruction, no "Nothing to chase" under it.
            fill == Fill.EMPTY -> {
                // Week 10 A10 (g13 6): one raised card says it and how to start, with no tab row over nothing.
                ScreenShots.assertShows(compose, name, ListsPageRules.BLANK_CARD_LINE)
                ScreenShots.assertShows(compose, name, ListsPageRules.ADD_FIRST)
                val card = compose.onAllNodes(hasTestTag(os.meka.android.ask.LIFE_EMPTY_TAG), useUnmergedTree = true).fetchSemanticsNodes().size
                if (card != 1) fail("$name: $card blank-page cards, not one")
                val tabs = compose.onAllNodes(hasTestTag(LIST_TAB_TAG), useUnmergedTree = true).fetchSemanticsNodes().size
                if (tabs != 0) fail("$name: $tabs Lists tabs over an empty page")
                listOf(ListsPageRules.BLANK_LINE, "Nothing promised either way", "promised or awaited", "to renew yet", "Nothing to buy", "Nothing to chase").forEach { said ->
                    val n = compose.onAllNodes(hasText(said, substring = true)).fetchSemanticsNodes().size
                    if (n > 0) fail("$name: the blank page says \"$said\" beside its one line")
                }
            }
            tab == ListTab.SHOPPING -> {
                ScreenShots.assertShows(compose, name, "Milk")
                // Week 9 A9 (g12 14): "5 to buy" was said three times: the tile, "Shopping 5" and the line over the list.
                // The tile alone says it now.
                val toBuy = compose.onAllNodes(hasText("to buy", substring = true), useUnmergedTree = true).fetchSemanticsNodes().size
                if (toBuy != 1) fail("$name: \"to buy\" said $toBuy times, not once by its tile")
                val shoppingTab = compose.onAllNodes(hasTestTag(LIST_TAB_TAG) and hasContentDescription(ListTab.SHOPPING.label, substring = true), useUnmergedTree = true)
                    .fetchSemanticsNodes().single()
                if (shoppingTab.config.getOrElse(TabCountShown) { false }) fail("$name: the Shopping tab counts what its tile above already counts")
            }
            tab == ListTab.RENEWALS -> {
                ScreenShots.assertShows(compose, name, "Car insurance")
                // Renewals keep their email, slice 2: the approved cards and a lit cancel-by badge. Walk-through week 5,
                // A17: under the page's own tiles and tabs, the board's numbers are one line and Coming up · All · Done
                // a Showing row, not a second tile set and pill bar.
                ScreenShots.assertShows(compose, name, RENEWALS_LINE)
                ScreenShots.assertShows(compose, name, "cancel in 2 days")
                // Found and fixing week 10, A7 (g13 9): the numbers wrap only at a dot ("about £552 a year" whole), and
                // Car insurance's title is one line, its badge under the sub line where beside the cost it would wrap it.
                ScreenShots.assertPartsWhole(compose, name, listOf(RENEWALS_LINE))
                ScreenShots.assertNoDotEndingALine(compose, name, listOf(RENEWALS_LINE))
                ScreenShots.assertEachOneLine(compose, name, listOf("Car insurance"))
                // Week 10, A7 (g13 9): Money dates' line is laid at its dots, never "… · dates / only" (checked where drawn).
                val moneyLine = os.meka.core.domain.MoneyDateRules.view(emptyList(), 0).summary
                ScreenShots.assertPartsWhole(compose, name, listOf(moneyLine))
                ScreenShots.assertNoDotEndingALine(compose, name, listOf(moneyLine))
                if (compose.onAllNodes(hasContentDescription(showing("Coming up"))).fetchSemanticsNodes().isEmpty()) fail("$name: no Showing · Coming up row")
                listOf("NEXT 30 DAYS", "TO CANCEL", "A YEAR", "All").forEach { said ->
                    if (compose.onAllNodes(hasText(said)).fetchSemanticsNodes().isNotEmpty()) fail("$name: Renewals still draws \"$said\" under the page's tiles")
                }
                // Walk-through week 7, A11 (g7 3): Coming up is the summary's 30 days, so Boiler service (40 days) waits on
                // All and the list says so; Coming up and All no longer draw the same cards.
                if (compose.onAllNodes(hasText("Boiler service")).fetchSemanticsNodes().isNotEmpty()) fail("$name: Coming up shows Boiler service in 40 days under \"2 in the next 30 days\"")
                ScreenShots.assertShows(compose, name, "1 more renewal after the next 30 days. Pick All under Showing to see it.")
            }
            else -> {
                ScreenShots.assertShows(compose, name, "Send Jo the photos")
                if (fill == Fill.MANY) {
                    // Something to chase today: the tiles count it (week 10 A11, g13 5), so the line under the title
                    // says only what they don't, and never repeats "promise due", "to chase" or "to cancel or keep".
                    val v = core.listsView.value
                    if (v.dueLine == null) fail("$name: a chase due today but nothing due")
                    ListsPageRules.summaryShown(v)?.let { ScreenShots.assertShows(compose, name, it) }
                    listOf("promise due", "promises due", "1 to chase", "to cancel or keep", "Nothing to chase").forEach { said ->
                        if (compose.onAllNodes(hasText(said, substring = true)).fetchSemanticsNodes().isNotEmpty()) fail("$name: the line over the tiles says \"$said\" again")
                    }
                    ScreenShots.assertShows(compose, name, "due or to chase")
                    ScreenShots.assertShows(compose, name, "YOU PROMISED") // section labels draw upper case
                    ScreenShots.assertShows(compose, name, "WAITING FOR")
                }
            }
        }
        return core
    }

    /** Runs the main looper and the frames by turns (a tap's change reaches the recomposer through the looper). */
    private fun turns(ms: Long = SETTLE_MS) {
        repeat((ms / 100).toInt()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
    }

    /** Waits (core thread, looper and frames by turns) until [done] holds, then lets the screen settle. */
    private fun until(done: () -> Boolean) {
        repeat(40) {
            if (done()) return@repeat
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
        }
        turns()
    }

    /**
     * Scrolls the screen's own list until a node matching [m] is composed, then returns the matches (failing with [what]
     * if none). Not performScrollToNode: with the test's clock paused a lazy list's animated scroll never lands, so it
     * asked for one more scroll for ever (CI runs 1461–1467: the hang behind the reverted Lists tab slice). Each step asks
     * for 60 % of the list's height, then runs the clock; at most 20 steps down, then 40 up, so it always ends.
     */
    private fun reach(name: String, m: SemanticsMatcher, what: String): SemanticsNodeInteractionCollection {
        fun found() = compose.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
        if (!found()) {
            val list = compose.onNodeWithTag(LISTS_LIST_TAG)
            val step = list.fetchSemanticsNode().size.height * 0.6f
            for (dy in List(20) { step } + List(40) { -step }) {
                if (found()) break
                list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, dy) }
                compose.mainClock.advanceTimeBy(1_000)
            }
            turns(500)
        }
        val n = compose.onAllNodes(m)
        if (n.fetchSemanticsNodes().isEmpty()) fail("$name: no $what")
        return n
    }

    /** Taps the first node [matcher] finds that answers a tap, scrolling the list to it first. */
    private fun tap(name: String, what: String, matcher: SemanticsMatcher) {
        val node = reach(name, matcher and hasClickAction(), "\"$what\" to tap")[0]
        if (ScreenShots.isPillAction(what) || what == "Clear" || what == "Kept") ScreenShots.assertPill(compose, name, what, matcher)
        node.performSemanticsAction(SemanticsActions.OnClick)
    }

    /** The page shape: + Add opens its sheet, then [key]'s choice shows that list's form (no open fields on the page). */
    private fun addChoice(name: String, key: String) {
        tap(name, "+ Add", hasContentDescription("Add"))
        until { compose.onAllNodes(hasTestTag(LIFE_ADD_SHEET_TAG)).fetchSemanticsNodes().isNotEmpty() }
        val c = ListsPageRules.ADD_CHOICES.first { it.key == key }
        tap(name, c.label, hasText(LifePageRules.shown(c.hint)))
        turns(500)
    }

    /** Types [text] into the field TalkBack reads as [hint] and presses Done on the keyboard. */
    private fun type(name: String, hint: String, text: String) {
        val field = hasContentDescription(hint) and hasSetTextAction()
        reach(name, field, "\"$hint\" field")[0].performTextInput(text)
        turns(500)
        if (hint != ShoppingRules.ADD_HINT) assertSheetGold(name) // shopping's field adds on Done, with no button
        compose.onAllNodes(field)[0].performImeAction()
    }

    /**
     * Every button and tab drawn answers a 48 dp touch (an opened row's Kept and Delete, the chips, shopping's Remove were
     * ~30 dp; the five tabs 40 dp).
     */
    private fun assertTouchTargets(name: String) {
        val tappable = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button) or
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)
        val small = compose.onAllNodes(hasClickAction() and tappable)
            .fetchSemanticsNodes()
            .filter { it.size.height / compose.density.density < 47.5f }
            .map { n ->
                val label = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
                    ?: n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: "?"
                "\"$label\" ${(n.size.height / compose.density.density).toInt()} dp"
            }
        if (small.isNotEmpty()) fail("$name: buttons under 48 dp to tap:\n" + small.joinToString("\n") { "- $it" })
        // Walk-through 2026-12-01 A21: every Remove, Change, See all, chip and link on screen takes a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
    }

    /**
     * Works by hand, Promises: + Add adds a promise and something waited for; a tap on a promise opens its actions (each
     * a 48 dp touch); a date chip moves its day; Kept takes it off. Walk-through 2026-12-06 A12: Kept is tried on a
     * promise the hand added for it, never on what the list started with, so the shots after the hand add to One's
     * "Send Jo the photos", not a swap under the same counts.
     * Walk-through week 9, A6 (g12 16): the one shot after the hand carried the new promise with its day moved and a
     * WAITING FOR heading over a new wait at once, and read as the list's data swapped. Now one change a shot, each read
     * off the list's rows: `cover-dark-promises-by-hand` is "Return Sam's ladder" added (its day moved by the chip) alone;
     * Kept then takes it off again, so `cover-dark-promises-by-hand-waiting` is the refund waited for alone. Each fails if
     * the list carries any other change.
     */
    private fun promisesByHand(core: MekaCore) {
        val name = "lists-promises-by-hand"
        fun promised() = core.listsView.value.promised
        fun waiting() = core.listsView.value.waiting
        val startedWith = promised().map { it.id }.toSet()
        if (startedWith.isEmpty()) fail("$name: no promise to start from")
        // What the list shows, row by row, so each shot can be checked to differ by its one change only.
        fun seen() = promised().associate { "p-${it.id}" to listOf(it.title, it.meta, it.state.toString()) } +
            waiting().associate { "w-${it.id}" to listOf(it.title, it.meta, it.state.toString()) }
        val opening = seen()
        fun assertOnly(what: String, ok: (key: String, row: List<String>) -> Boolean) {
            val now = seen()
            val gone = opening.keys - now.keys
            if (gone.isNotEmpty()) fail("$name, $what: the list lost $gone; the shot would read as a swap")
            val diff = now.filter { (k, r) -> opening[k] != r }
            if (diff.isEmpty()) fail("$name, $what: the list shows no change")
            diff.forEach { (k, r) -> if (!ok(k, r)) fail("$name, $what: the shot also carries $k: ${opening[k]} → $r") }
        }
        fun opened() = compose.onAllNodes(hasText("Kept") and hasClickAction()).fetchSemanticsNodes().isNotEmpty()
        fun addPromise(title: String): PromiseItem {
            addChoice(name, ListsPageRules.ADD_PROMISE)
            type(name, "I promised to…", title)
            until { promised().any { it.title == title } }
            return promised().firstOrNull { it.title == title } ?: fail("$name: Done on the field didn't add \"$title\"")
        }
        val p = addPromise("Return Sam's ladder")
        tap(name, p.title, hasText(p.title))
        until { opened() }
        ScreenShots.assertShows(compose, name, "Delete")
        ScreenShots.assertPills(compose, name, listOf("Kept", "Delete"))
        if (marked(true).isNotEmpty()) fail("$name: ${marked(true).size} gold things on an opened promise beside + Add")
        assertTouchTargets(name)
        val meta = p.meta
        tap(name, "Change the day: Today", hasText(ListRules.PROMISE_CHOICES.first().label))
        until { promised().firstOrNull { it.id == p.id }?.meta != meta }
        if (promised().firstOrNull { it.id == p.id }?.meta == meta) fail("$name: the day chip didn't move the promise's day ($meta)")
        // The promise closes again, so the shot is the list, not an opened row.
        tap(name, p.title, hasText(p.title))
        until { !opened() }
        if (opened()) fail("$name: a second tap on \"${p.title}\" didn't close it")
        // Shot 1: the new promise alone.
        assertOnly("the promise shot") { k, r -> k !in opening && r.first() == p.title }
        turns(500)
        listOf("Send Jo the photos", p.title).forEach { ScreenShots.assertShows(compose, name, it) }
        if (compose.onAllNodes(hasText("Waiting for", ignoreCase = true)).fetchSemanticsNodes().isNotEmpty()) fail("$name: the promise shot shows a WAITING FOR heading")
        // Walk-through 2026-11-15 A12 ("lists one = promises-by-hand"): the shot was One's opening screen; it is taken
        // again after the hand, with One's promise still there beside what the hand added.
        ScreenShots.reshootAfterHand(compose, "lists", "cover-dark-promises-by-hand")
        // Kept takes the new promise off again, so the next shot is the wait alone.
        tap(name, p.title, hasText(p.title))
        until { opened() }
        tap(name, "Kept", hasText("Kept"))
        until { promised().none { it.id == p.id } }
        if (promised().any { it.id == p.id }) fail("$name: Kept left \"${p.title}\" on the list")
        until { seen() == opening }
        if (seen() != opening) fail("$name: the list isn't back to how it opened after Kept: ${seen().filter { (k, r) -> opening[k] != r }}")
        addChoice(name, ListsPageRules.ADD_WAITING)
        type(name, "Waiting for…", "Refund from the shoe shop")
        until { waiting().any { it.title == "Refund from the shoe shop" } }
        if (waiting().none { it.title == "Refund from the shoe shop" }) fail("$name: Done on the field added nothing")
        // Shot 2: the wait alone, under its own heading.
        assertOnly("the waiting shot") { k, r -> k !in opening && r.first() == "Refund from the shoe shop" }
        turns(500)
        listOf("Send Jo the photos", "WAITING FOR", "Refund from the shoe shop").forEach { ScreenShots.assertShows(compose, name, it) }
        if (compose.onAllNodes(hasText(p.title)).fetchSemanticsNodes().isNotEmpty()) fail("$name: the waiting shot still shows \"${p.title}\"")
        ScreenShots.reshootAfterHand(compose, "lists", "cover-dark-promises-by-hand-waiting")
    }

    /**
     * Works by hand, Shopping: every button a 48 dp touch; the field adds things at once, the ring ticks a thing into
     * Got, Clear empties Got and Remove takes a thing off. Week 6 A12: the ring, Clear and Remove are tried on things the
     * hand added by mistake, never on what the list started with, so the shot after the hand reads "7 to buy" with eggs
     * and butter beside Milk and Bread, not Milk and Bread swapped for them under the same 5.
     */
    private fun shoppingByHand(core: MekaCore) {
        val name = "lists-shopping-by-hand"
        assertTouchTargets(name)
        fun toBuy() = core.listsView.value.shopping.toBuy
        val startedWith = toBuy().map { it.id }.toSet()
        addChoice(name, ListsPageRules.ADD_SHOPPING)
        type(name, ShoppingRules.ADD_HINT, "eggs, butter, crisps, foil")
        until { toBuy().size >= startedWith.size + 4 }
        val titles = toBuy().map { it.title.lowercase() }
        if (listOf("eggs", "butter", "crisps", "foil").any { it !in titles }) fail("$name: the field didn't add all four ($titles)")
        turns(500)
        val crisps = toBuy().first { it.title.equals("crisps", ignoreCase = true) }
        tap(name, "Got ${crisps.title}", hasContentDescription("Got ${crisps.title}"))
        until { core.listsView.value.shopping.got.any { it.id == crisps.id } }
        if (core.listsView.value.shopping.got.none { it.id == crisps.id }) fail("$name: the ring didn't tick ${crisps.title}")
        tap(name, "Clear", hasText("Clear"))
        until { core.listsView.value.shopping.got.isEmpty() }
        if (core.listsView.value.shopping.got.isNotEmpty()) fail("$name: Clear left ${core.listsView.value.shopping.got.map { it.title }}")
        val foil = toBuy().first { it.title.equals("foil", ignoreCase = true) }
        tap(name, "Remove ${foil.title}", hasContentDescription("Remove ${foil.title}"))
        until { toBuy().none { it.id == foil.id } }
        if (toBuy().any { it.id == foil.id }) fail("$name: Remove left ${foil.title}")
        val lost = startedWith - toBuy().map { it.id }.toSet()
        if (lost.isNotEmpty()) fail("$name: the hand took off ${lost.size} thing(s) the list started with; the shot would read as a swap")
        if (toBuy().size != startedWith.size + 2) fail("$name: ${toBuy().size} to buy after the hand, not ${startedWith.size + 2}")
        // Walk-through 2026-11-15 A12 ("shopping = shopping-by-hand"): the shot is taken again after the hand, with eggs
        // and butter added beside everything the list started with.
        ScreenShots.reshootAfterHand(compose, "lists", "cover-dark-shopping-by-hand")
        tabsByHand(name)
    }

    /**
     * Works by hand, Renewals (walk-through week 5, A17): the Showing row opens its sheet of three; Done there closes
     * it, the row says Done and the closed list's line shows; All brings every renewal back, Boiler service with its
     * repeat under it.
     */
    private fun renewalsByHand(core: MekaCore) {
        val name = "lists-renewals-by-hand"
        fun sheetOpen() = compose.onAllNodes(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)).fetchSemanticsNodes().isNotEmpty()
        fun choose(from: String, choice: String) {
            tap(name, "Showing · $from", hasContentDescription(showing(from)))
            until { sheetOpen() }
            if (!sheetOpen()) fail("$name: the Showing row didn't open its sheet")
            ScreenShots.assertShows(compose, name, RenewalBoardRules.SHOW_TITLE)
            compose.onAllNodes(hasText(choice, substring = false) and hasClickAction() and hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)))[0]
                .performSemanticsAction(SemanticsActions.OnClick)
            until { !sheetOpen() && compose.onAllNodes(hasContentDescription(showing(choice))).fetchSemanticsNodes().isNotEmpty() }
            if (sheetOpen()) fail("$name: choosing $choice didn't close the sheet")
            if (compose.onAllNodes(hasContentDescription(showing(choice))).fetchSemanticsNodes().isEmpty()) fail("$name: the row doesn't say $choice")
        }
        // Week 8 A15: a renewal opened in place has no gold of its own; its first button is filled in the strong ink.
        val insurance = hasContentDescription("Car insurance", substring = true)
        val edit = hasTestTag("renewal-button-${RenewalBoardRules.EDIT}")
        tap(name, "Car insurance", insurance)
        until { compose.onAllNodes(edit).fetchSemanticsNodes().isNotEmpty() }
        if (compose.onAllNodes(edit).fetchSemanticsNodes().isEmpty()) fail("$name: a tap didn't open Car insurance")
        // Week 10, A11 (g13 8): open, the card says its date once: the OCT tile's day, "In 3 days" under Renews and the
        // cancel-by day, with no "cancel in 2 days" badge beside them.
        val badge = hasText("cancel in 2 days")
        until { compose.onAllNodes(badge, useUnmergedTree = true).fetchSemanticsNodes().isEmpty() }
        if (compose.onAllNodes(badge, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) fail("$name: the open card still says cancel in 2 days beside Cancel by")
        if (compose.onAllNodes(hasText("In 3 days"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) fail("$name: the open card's Renews tile doesn't say In 3 days")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("lists", "cover-dark-renewal-open"))
        if (marked(true).isNotEmpty()) fail("$name: ${marked(true).size} gold things on an opened renewal beside + Add")
        assertTouchTargets(name)
        tap(name, "Car insurance", insurance)
        until { compose.onAllNodes(edit).fetchSemanticsNodes().isEmpty() }
        choose("Coming up", "Done")
        reach(name, hasText("Nothing renewed off the list", substring = true), "Done tab's line")
        if (compose.onAllNodes(hasText("Car insurance")).fetchSemanticsNodes().isNotEmpty()) fail("$name: Done still shows Car insurance")
        choose("Done", "All")
        reach(name, hasText("Boiler service"), "Boiler service on All")
        reach(name, hasText("Every year"), "Boiler service's repeat under it")
        // "Boiler service / Boiler service" said nothing: its repeat under it instead.
        if (compose.onAllNodes(hasText("Boiler service")).fetchSemanticsNodes().size > 1) fail("$name: Boiler service says its name twice")
        if (compose.onAllNodes(hasText("Pick All under Showing", substring = true)).fetchSemanticsNodes().isNotEmpty()) fail("$name: All still points at All")
        ScreenShots.reshootAfterHand(compose, "lists", "cover-dark-renewals-by-hand")
    }

    /** The tabs by hand: a tap on Promises lights it and its promise shows; a tap on Shopping brings the list back. */
    private fun tabsByHand(name: String) {
        fun tab(t: ListTab) = hasTestTag(LIST_TAB_TAG) and hasContentDescription(t.label, substring = true) and hasClickAction()
        fun lit(t: ListTab) = tab(t) and SemanticsMatcher.expectValue(SemanticsProperties.Selected, true)
        reach(name, tab(ListTab.WAITING), "Promises tab")[0].performSemanticsAction(SemanticsActions.OnClick)
        until { compose.onAllNodes(lit(ListTab.WAITING)).fetchSemanticsNodes().isNotEmpty() }
        if (compose.onAllNodes(lit(ListTab.WAITING)).fetchSemanticsNodes().isEmpty()) fail("$name: tapping Promises didn't light it")
        reach(name, hasText("Send Jo the photos"), "promise on Promises")
        assertTouchTargets(name)
        reach(name, tab(ListTab.SHOPPING), "Shopping tab")[0].performSemanticsAction(SemanticsActions.OnClick)
        until { compose.onAllNodes(lit(ListTab.SHOPPING)).fetchSemanticsNodes().isNotEmpty() }
        if (compose.onAllNodes(lit(ListTab.SHOPPING)).fetchSemanticsNodes().isEmpty()) fail("$name: tapping Shopping didn't light it")
        reach(name, hasText("Coffee beans", substring = true), "Coffee beans back on Shopping")
    }

    /** Walk-through A16: a heading ("You promised") starts where its rows' titles start, not ~8 dp left of them. */
    private fun assertRowsUnderHeadings(name: String) {
        fun left(text: String) = compose.onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot?.left
        val heading = left("YOU PROMISED") ?: fail("$name: no You promised heading")
        val row = left("Send Jo the photos") ?: fail("$name: no promise row")
        val px = compose.density.density
        if (kotlin.math.abs(heading - row) > 1.5f * px) fail("$name: You promised starts ${(row - heading) / px} dp from its rows' titles")
    }

    /**
     * Walk-through 2026-11-22 A17: Promises' and Shopping's rows floated on the page as bare text while Renewals used
     * cards. Each row shown is drawn inside its own card, the words 16 dp in from the card's edge.
     */
    private fun assertRowsInCards(name: String, rows: List<String>) {
        val cards = compose.onAllNodes(hasTestTag(LIST_ROW_CARD_TAG), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
        if (cards.isEmpty()) fail("$name: no row drawn as a card")
        val px = compose.density.density
        rows.forEach { title ->
            val word = compose.onAllNodes(hasText(title), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot ?: return@forEach
            val card = cards.firstOrNull { it.left <= word.left && it.right >= word.right && it.top <= word.top && it.bottom >= word.bottom }
                ?: fail("$name: \"$title\" isn't inside a card")
            val inset = (word.left - card.left) / px
            if (inset < 15f) fail("$name: \"$title\" starts ${inset.toInt()} dp from its card's edge, not 16")
        }
    }

    private fun marked(gold: Boolean, within: String? = null) = compose.onAllNodes(
        SemanticsMatcher.expectValue(LitGoldKey, gold).let { if (within == null) it else it and hasAnyAncestor(hasTestTag(within)) },
        useUnmergedTree = true,
    ).fetchSemanticsNodes()

    /**
     * Found and fixing, week 8, A15: + Add is the page's one gold thing ([os.meka.core.domain.ListsGold]); the due line,
     * the five tabs, the due rows, Renewals' badges, Shop mode and an opened row's actions are checked and in ink.
     */
    private fun assertOneGold(name: String, blank: Boolean = false) {
        val adds = compose.onAllNodes(hasTestTag(LIFE_ADD_GOLD_TAG), useUnmergedTree = true).fetchSemanticsNodes().size
        // A blank page's one gold is its card's Add to a list (week 10 A10): + Add steps back beside it.
        if (adds != (if (blank) 0 else 1)) fail("$name: $adds gold + Add")
        ScreenShots.assertOneGoldAdd(compose, name)
        if (blank) return
        if (marked(false).size < ListTab.entries.size + 1) fail("$name: only ${marked(false).size} things on Lists checked for gold")
    }

    /** + Add's sheet with something typed: the form's Add is its one gold thing; the choice, the chips and Close are in ink. */
    private fun assertSheetGold(name: String) {
        // A pill's word is inside its tap (week 8, A15), so the node's own words or its label's.
        fun words(n: androidx.compose.ui.semantics.SemanticsNode): String =
            n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { t -> t.text } ?: n.children.joinToString("") { words(it) }
        val gold = marked(true, LIFE_ADD_SHEET_TAG).map { words(it).ifEmpty { "?" } }
        if (gold != listOf("Add")) fail("$name: gold on + Add's sheet: $gold, not its Add alone")
        if (marked(false, LIFE_ADD_SHEET_TAG).size < 3) fail("$name: + Add's chips and Close aren't checked for gold")
    }

    /** All five tabs, each label whole inside its slot (TabLabelCut, set from the label's own layout). */
    private fun assertTabsWhole(name: String) {
        val tabs = compose.onAllNodes(hasTestTag(LIST_TAB_TAG), useUnmergedTree = true).fetchSemanticsNodes()
        if (tabs.size != ListTab.entries.size) fail("$name: ${tabs.size} Lists tabs on screen, not ${ListTab.entries.size}")
        val cut = tabs.filter { it.config.getOrElse(TabLabelCut) { false } }
        if (cut.isNotEmpty()) fail("$name: Lists tab labels cut at the slot's edges: " + cut.joinToString { it.config.toString() })
        // Walk-through A16: one label size for every tab, each label clear of its pill's edges, and no count dropped.
        val sizes = tabs.map { it.config.getOrElse(TabLabelSize) { -1f } }.distinct()
        if (sizes.size != 1) fail("$name: Lists tabs drawn at different sizes: $sizes")
        val tight = tabs.filter { it.config.getOrElse(TabLabelRoom) { 0f } < TAB_LABEL_ROOM.value - 0.5f }
        if (tight.isNotEmpty()) fail("$name: Lists tab labels against the pill's edge: " + tight.joinToString { "${it.config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() }} (${it.config.getOrElse(TabLabelRoom) { 0f }} dp)" })
        val dropped = tabs.filter {
            val d = it.config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() }.joinToString()
            !d.endsWith(", 0") && !it.config.getOrElse(TabCountShown) { false }
        }
        if (dropped.isNotEmpty()) fail("$name: Lists tabs whose count isn't shown: " + dropped.joinToString { it.config.toString() })
        // Week 9 A15 (g12 13): one ink rule for the tabs: only the picked tab is the strong ink, a tab with something due
        // reads like the rest (it drew the strong ink too, so two tabs looked picked).
        val strong = tabs.filter { it.config.getOrElse(TabInkStrong) { false } }
        val picked = tabs.filter { it.config.getOrElse(SemanticsProperties.Selected) { false } }
        if (strong.size != 1 || strong != picked) fail("$name: ${strong.size} Lists tabs in the strong ink, not just the picked one: " + strong.joinToString { it.config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() }.joinToString() })
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverEmpty() { shoot("cover-dark-empty", ListTab.WAITING, Fill.EMPTY) }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverOne() { shoot("cover-dark-one", ListTab.WAITING, Fill.ONE) }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverMany() { shoot("cover-dark-many", ListTab.WAITING, Fill.MANY) }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverManyLight() { shoot("cover-light-many", ListTab.WAITING, Fill.MANY, ThemeChoice.LIGHT) }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverShopping() { shoot("cover-dark-shopping", ListTab.SHOPPING, Fill.MANY) }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun coverRenewals() { shoot("cover-dark-renewals", ListTab.RENEWALS, Fill.MANY) }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun renewalsByHand() { renewalsByHand(shoot("cover-dark-renewals-by-hand", ListTab.RENEWALS, Fill.MANY)) }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun promisesByHand() { promisesByHand(shoot("cover-dark-promises-by-hand", ListTab.WAITING, Fill.ONE)) }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun shoppingByHand() { shoppingByHand(shoot("cover-dark-shopping-by-hand", ListTab.SHOPPING, Fill.MANY)) }

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerEmpty() { shoot("inner-dark-empty", ListTab.WAITING, Fill.EMPTY) }

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerOne() { shoot("inner-dark-one", ListTab.WAITING, Fill.ONE) }

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerMany() { shoot("inner-dark-many", ListTab.WAITING, Fill.MANY) }

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerManyLight() { shoot("inner-light-many", ListTab.WAITING, Fill.MANY, ThemeChoice.LIGHT) }

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerShopping() { shoot("inner-dark-shopping", ListTab.SHOPPING, Fill.MANY) }

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun innerRenewals() { shoot("inner-dark-renewals", ListTab.RENEWALS, Fill.MANY) }
}
