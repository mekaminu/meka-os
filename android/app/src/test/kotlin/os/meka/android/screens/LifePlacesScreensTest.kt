package os.meka.android.screens

import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import os.meka.android.ask.ERRANDS_LIST_TAG
import os.meka.android.ask.ERRANDS_ROW_SHEET_TAG
import os.meka.android.ask.ErrandsPane
import os.meka.android.ask.MEALS_ALL_SHEET_TAG
import os.meka.android.ask.MEALS_LIST_TAG
import os.meka.android.ask.MEALS_ROW_SHEET_TAG
import os.meka.android.ask.MealsPane
import os.meka.android.ask.LIFE_ADD_SHEET_TAG
import os.meka.android.ask.PEOPLE_LIST_TAG
import os.meka.android.ask.PEOPLE_PERSON_SHEET_TAG
import os.meka.android.ask.PeoplePane
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.core.domain.LifePageRules
import os.meka.core.domain.ErrandRules
import os.meka.core.domain.ErrandsPageRules
import os.meka.core.domain.MealRules
import os.meka.core.domain.MealsGold
import os.meka.core.domain.MealsPageRules
import os.meka.core.domain.PeoplePageRules
import os.meka.core.domain.PeopleRules
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore
import kotlin.random.Random
import kotlin.test.fail

/**
 * The quality gate, slice 14 (build plan: "the rest of Ask's places' shots"): three of Ask → Life's everyday places,
 * People, Errands and Dinners, each on the Fold's cover and inner screens with nothing in, one thing and a full set,
 * Dark (and the full set in Light). Saved under `people/`, `errands/` and `dinners/` (the `fold-screens` artifact,
 * then the `screens` branch's docs/screens/fold/…) and read for nonsense, cut lines and words broken in two; each
 * pane's summary line must be the one the core says. Invented data only (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class LifePlacesScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London

    private fun core(): MekaCore = MekaCore(
        householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
        secureRandom = Random(29), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    private companion object { const val SETTLE_MS = 3_000L }

    private enum class Place(val area: String, val title: String, val listTag: String) {
        PEOPLE("people", "People", PEOPLE_LIST_TAG), ERRANDS("errands", "Errands", ERRANDS_LIST_TAG),
        DINNERS("dinners", "Dinners", MEALS_LIST_TAG),
    }

    private enum class Fill { EMPTY, ONE, MANY }

    private suspend fun fill(core: MekaCore, place: Place, fill: Fill) {
        if (fill == Fill.EMPTY) return
        when (place) {
            Place.PEOPLE -> {
                // Week 6 A11 (g6d 2): the same promises and waiting-fors Lists' shots keep.
                ShotLife.addOwed(core, full = fill == Fill.MANY)
                if (fill == Fill.MANY) {
                    // Walk-through 2026-11-15 A13: the same birthdays Gifts' full set keeps.
                    ShotLife.BIRTHDAYS.forEach { check(!core.addOccasion(it).refused) }
                }
            }
            Place.ERRANDS -> {
                check(!core.addErrand("Post office: return the parcel").refused)
                if (fill == Fill.MANY) {
                    check(!core.addErrand("Post office: buy first-class stamps").refused)
                    check(!core.addErrand("Hardware shop: picture hooks, sandpaper, a spare key for the shed").refused)
                    check(!core.addErrand("Pharmacy: collect the order").refused)
                }
            }
            Place.DINNERS -> {
                check(core.addMeal("Chilli: mince, kidney beans, rice, onion") != null)
                if (fill == Fill.MANY) {
                    check(core.addMeal("Fish pie: cod, prawns, potatoes, milk, leeks") != null)
                    check(core.addMeal("Chicken and vegetable stir fry with noodles: chicken, peppers, noodles, soy sauce") != null)
                    check(core.addMeal("Pasta bake: pasta, passata, cheddar") != null)
                    core.tick()
                    val meals = core.mealsView.value.favourites
                    val today = core.todayEpochDay()
                    meals.take(3).forEachIndexed { i, m -> core.planMeal(today + i, m.id) }
                    core.addShopping("Rice")
                }
            }
        }
    }

    private fun shoot(place: Place, name: String, fill: Fill, theme: ThemeChoice = ThemeChoice.DARK): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        val core = core()
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            fill(core, place, fill)
            core.tick()
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    when (place) {
                        Place.PEOPLE -> PeoplePane(core, onClose = {})
                        Place.ERRANDS -> ErrandsPane(core, onClose = {})
                        Place.DINNERS -> MealsPane(core, onClose = {})
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(SETTLE_MS)
        compose.waitForIdle()
        // Shot first, so a failing screen is still in the `fold-screens` artifact to look at.
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path(place.area, name))
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertOneGoldAdd(compose, name)
        ScreenShots.assertReadable(compose, name, emptyList(), mustShow = false)
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertShows(compose, name, place.title)
        // Walk-through 2026-12-01 A21: every pill, row, link and glyph on screen takes a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        when (place) {
            Place.PEOPLE -> {
                val v = core.peopleView.value
                // Week 7 A15: with anyone in, the tiles are the numbers; no line under the header says them again.
                // Week 10 A10 (g22 4): with no one yet the blank card says it, so nothing goes under the header either.
                ScreenShots.assertNotDrawn(compose, name, v.summary, if (v.rows.isEmpty()) "the blank card said again under the header" else "the tiles' numbers said again under the header")
                if (fill == Fill.EMPTY && v.summary != PeopleRules.EMPTY_LINE) fail("$name: \"${v.summary}\" with nobody in")
                if (fill != Fill.EMPTY && v.rows.isEmpty()) fail("$name: no person shown with a promise in")
                // The page shape (slice 2): the three numbers, and Coming up's first row (or Everyone's when nothing's coming).
                val page = core.peoplePage(v)
                if (page.tiles.size != (if (PeoplePageRules.blank(v)) 0 else 3)) fail("$name: ${page.tiles.size} number tiles")
                ScreenShots.assertLifePageWraps(compose, name, page)
                page.tiles.forEach { ScreenShots.assertShows(compose, name, it.number) }
                page.cards.flatMap { it.rows }.firstOrNull()?.let { ScreenShots.assertShows(compose, name, it.name) }
                if (fill == Fill.EMPTY) ScreenShots.assertBlankLifePage(compose, name, PeoplePageRules.BLANK_LINE, PeoplePageRules.ADD_FIRST, listOf("No birthdays", PeoplePageRules.COMING_EMPTY, PeoplePageRules.EVERYONE_EMPTY, PeoplePageRules.COMING_UP))
                // The walk-through 2026-11-08 A8: a row due to chase says so in the head's words.
                val chase = v.rows.sumOf { r -> r.waiting.count { it.due } }
                if (chase > 0 && v.rows.none { it.owedLine?.contains("to chase") == true }) fail("$name: \"$chase to chase\" in the head but no row says it")
                // Week 7 A9 (g10b 1): a Coming up row whose only due thing is a chase says "chase", never "due".
                page.cards.firstOrNull()?.rows.orEmpty().forEach { row ->
                    val r = PeoplePageRules.person(v, row.key) ?: return@forEach
                    if (r.promised.none { it.due } && r.waiting.any { it.due } && row.whenText != PeoplePageRules.CHASE)
                        fail("$name: ${r.name}'s chase reads \"${row.whenText}\"")
                }
                // Week 6 A11 (g6d 2): People's "due or to chase" is Lists' over the same promises (none due is owed by
                // nobody), and every person Lists names for something owed is on People.
                if (fill != Fill.EMPTY) {
                    val lists = core.listsView.value
                    val listsDue = lists.promisesDue + lists.chaseDue
                    val peopleDue = v.rows.sumOf { r -> r.promised.count { it.due } + r.waiting.count { it.due } }
                    if (peopleDue != listsDue) fail("$name: People has $peopleDue due or to chase, Lists $listsDue")
                    val named = ShotLife.OWED.take(if (fill == Fill.MANY) ShotLife.OWED.size else 1).mapNotNull { it.who }.toSet()
                    named.filter { who -> v.rows.none { it.name == who } }.takeIf { it.isNotEmpty() }?.let { fail("$name: $it owed on Lists but not on People") }
                }
            }
            Place.ERRANDS -> {
                val v = core.errandsView.value
                // Week 7 A15: a blank page says its line in its raised card; with errands, no line repeats the tiles.
                if (fill == Fill.EMPTY) ScreenShots.assertShows(compose, name, ErrandsPageRules.summary(v))
                else ScreenShots.assertNotDrawn(compose, name, v.summary, "the tiles' numbers said again under the header")
                if (fill == Fill.EMPTY && v.summary != ErrandRules.EMPTY_SUMMARY) fail("$name: \"${v.summary}\" with nothing in")
                if (fill == Fill.MANY && v.places.size != 3) fail("$name: ${v.places.size} places for three")
                // Slice 15: every row reads as a sentence ("Buy first-class stamps", not lower case).
                // (The inner screen is short: rows below it aren't composed, so the first is checked on screen and
                // nothing on screen may read as a typed lower-case title.)
                val rows = v.places.flatMap { it.rows }
                // The page shape (slice 7): the three numbers, and Waiting's first place (or its empty line).
                val page = core.errandsPage(v)
                if (page.tiles.size != (if (fill == Fill.EMPTY) 0 else 3)) fail("$name: ${page.tiles.size} number tiles")
                ScreenShots.assertLifePageWraps(compose, name, page)
                // Found and fixing week 10, A7 (g26 7): a place's line never leaves its last word alone ("Return the /
                // parcel" on the cover).
                ScreenShots.assertNoLoneWords(compose, name, page.cards.firstOrNull()?.rows.orEmpty().map { it.line }.filter { it.isNotEmpty() })
                page.tiles.forEach { ScreenShots.assertShows(compose, name, it.number) }
                page.cards.firstOrNull()?.rows?.firstOrNull()?.let { ScreenShots.assertShows(compose, name, it.name) }
                // Found and fixing, week 5, A6: Waiting's pill counts the errands the first number does, not the places.
                page.cards.firstOrNull()?.let { waiting ->
                    if (waiting.showsCount && "${waiting.count}" != page.tiles.first().number) fail("$name: Waiting ${waiting.count} beside \"${page.tiles.first().number} ${page.tiles.first().label}\"")
                }
                // Walk-through 2026-12-06 A15: no Done lately card saying only what "None done this week" says.
                if (v.done.isEmpty()) ScreenShots.assertNotDrawn(compose, name, ErrandsPageRules.DONE_EMPTY, "an empty Done lately card under \"None done this week\"")
                if (fill == Fill.EMPTY) {
                    // Walk-through 2026-11-22 A15: said once, with one button; no "None" tiles, no Waiting card naming
                    // "+ Add", no colon note.
                    ScreenShots.assertShows(compose, name, ErrandsPageRules.ADD_FIRST)
                    val drawn = ScreenShots.texts(compose).map { os.meka.core.domain.DateGlue.plain(it) }
                    listOf("No errands waiting", "Tap + Add", "errands waiting", "Done lately", "Near-me reminders", "a colon").forEach { w ->
                        if (drawn.any { it.contains(w) }) fail("$name: \"$w\" on a blank Errands page, beside \"${ErrandsPageRules.EMPTY_LINE}\"")
                    }
                    val said = drawn.count { it.contains("No errands yet") }
                    if (said != 1) fail("$name: \"No errands yet\" said $said times")
                    if (compose.onAllNodes(androidx.compose.ui.test.hasTestTag(os.meka.android.ask.LIFE_TILE_TAG), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
                        fail("$name: number tiles on a blank Errands page")
                    }
                    if (compose.onAllNodes(androidx.compose.ui.test.hasTestTag(os.meka.android.ask.LIFE_EMPTY_TAG), useUnmergedTree = true).fetchSemanticsNodes().size != 1) {
                        fail("$name: the blank Errands line isn't in its one raised card")
                    }
                }
                // Walk-through 2026-11-22 A15: the near-me card said its name and "Off" twice each.
                ScreenShots.texts(compose).map { os.meka.core.domain.DateGlue.plain(it) }.let { drawn ->
                    val named = drawn.count { it.contains(ErrandsPageRules.NEAR) }
                    if (named > 1) fail("$name: \"${ErrandsPageRules.NEAR}\" said $named times")
                    drawn.firstOrNull { it.startsWith("Off ·") || it.startsWith("On ·") }?.let { fail("$name: \"$it\" beside the row's own On/Off") }
                }
                rows.forEach { r -> if (r.shown.first().isLowerCase()) fail("$name: \"${r.shown}\" starts lower case") }
                val raw = rows.map { it.title }.filter { it.first().isLowerCase() }.toSet()
                ScreenShots.texts(compose).firstOrNull { it in raw }?.let { fail("$name: \"$it\" reads lower case") }
            }
            Place.DINNERS -> {
                val v = core.mealsView.value
                // Week 7 A15: a blank page says its line in its raised card; with favourites, no line repeats the tiles.
                if (fill == Fill.EMPTY) ScreenShots.assertShows(compose, name, MealsPageRules.summary(v))
                else ScreenShots.assertNotDrawn(compose, name, MealsPageRules.summary(v), "the tiles' numbers said again under the header")
                if (fill == Fill.EMPTY) ScreenShots.assertShows(compose, name, MealsPageRules.EMPTY_SUMMARY)
                // Slice 15: tonight's dinner is said once (its row and its favourite's say it alone).
                v.week.firstOrNull()?.title?.let { t ->
                    ScreenShots.texts(compose).firstOrNull { it != t && it.contains(t) }
                        ?.let { fail("$name: tonight's \"$t\" is said again in \"$it\"") }
                }
                // The page shape (slice 8): the three numbers, and This week's first row (or its empty line).
                val page = core.mealsPage(v)
                // Week 8, A15: the help is behind the ⓘ, none open on the page; Close is in ink.
                assertNoDinnersHelp(name)
                assertGold(name, null, inInk = listOf(hasText("Close")))
                if (page.tiles.size != (if (fill == Fill.EMPTY) 0 else 3)) fail("$name: ${page.tiles.size} number tiles")
                ScreenShots.assertLifePageWraps(compose, name, page)
                page.tiles.forEach { ScreenShots.assertShows(compose, name, it.number) }
                if (fill == Fill.EMPTY) {
                    // Walk-through 2026-11-22 A15: said once, with one button; no "None" tiles, no This week or
                    // Favourites card naming "+ Add", no "to start".
                    ScreenShots.assertShows(compose, name, MealsPageRules.ADD_FIRST)
                    val drawn = ScreenShots.texts(compose).map { os.meka.core.domain.DateGlue.plain(it) }
                    listOf("to start", "once you have a favourite", "Tap + Add", "to add to shopping", "dinners planned", MealsPageRules.NONE_PLANNED, MealsPageRules.WEEK, MealsPageRules.FAVOURITES).forEach { w ->
                        if (drawn.any { it == w || (w.length > 10 && it.contains(w)) }) fail("$name: \"$w\" on a blank Dinners page, beside \"${MealsPageRules.EMPTY_SUMMARY}\"")
                    }
                    val said = drawn.count { it.contains("No favourite dinners yet") }
                    if (said != 1) fail("$name: \"No favourite dinners yet\" said $said times")
                    if (compose.onAllNodes(androidx.compose.ui.test.hasTestTag(os.meka.android.ask.LIFE_TILE_TAG), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
                        fail("$name: number tiles on a blank Dinners page")
                    }
                    if (compose.onAllNodes(androidx.compose.ui.test.hasTestTag(os.meka.android.ask.LIFE_EMPTY_TAG), useUnmergedTree = true).fetchSemanticsNodes().size != 1) {
                        fail("$name: the blank Dinners line isn't in its one raised card")
                    }
                } else {
                    page.cards.first().rows.firstOrNull()?.let { ScreenShots.assertShows(compose, name, it.name) }
                }
                if (fill == Fill.MANY && v.week.count { it.mealId != null } != 3) fail("$name: the week doesn't hold its three dinners")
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
        // 120 short turns (it stops as soon as [done] holds): 40 was too few on a busy CI runner.
        repeat(120) {
            if (done()) return@repeat
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
            // ci run 51715639601: a change from the core's thread could sit unapplied until the next idle; let the
            // composition catch up each turn so [done] reads what the page now shows.
            compose.waitForIdle()
        }
        turns()
    }

    /**
     * Scrolls the pane's own list (bounded: at most 20 steps of 60 % down, then 40 up, never performScrollToNode with
     * the clock paused) until a node matching [m] is composed, then returns the matches, failing with [what] if none.
     */
    private fun reach(place: Place, name: String, m: SemanticsMatcher, what: String): SemanticsNodeInteractionCollection {
        fun found() = compose.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
        // ci runs 51096762897 and 51226653927: a card that follows the core's change (Done lately after Done) can be
        // composed a few frames late; give it up to 2 s where it is before scrolling looks for it.
        repeat(20) {
            if (found()) return@repeat
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
            compose.waitForIdle()
        }
        if (!found()) {
            val list = compose.onNodeWithTag(place.listTag)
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

    private fun tap(place: Place, name: String, what: String, matcher: SemanticsMatcher) {
        val node = reach(place, name, matcher and hasClickAction(), "\"$what\" to tap")[0]
        if (ScreenShots.isPillAction(what)) ScreenShots.assertPill(compose, name, what, matcher)
        node.performSemanticsAction(SemanticsActions.OnClick)
    }

    /** Types [text] into the field TalkBack reads as [hint] and presses Done on the keyboard. */
    private fun type(place: Place, name: String, hint: String, text: String) {
        val field = hasContentDescription(hint) and hasSetTextAction()
        reach(place, name, field, "\"$hint\" field")[0].performTextInput(text)
        turns(500)
        compose.onAllNodes(field)[0].performImeAction()
    }

    private fun shows(m: SemanticsMatcher) = compose.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()

    /** Every button drawn answers a 48 dp touch (Errands' Done and Remove, Dinners' Remove and near-me's pill were ~30). */
    private fun assertTouchTargets(name: String) {
        val small = compose.onAllNodes(hasClickAction() and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .fetchSemanticsNodes()
            .filter { it.size.height / compose.density.density < 47.5f }
            .map { n ->
                val label = n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
                    ?: n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } ?: "?"
                "\"$label\" ${(n.size.height / compose.density.density).toInt()} dp"
            }
        if (small.isNotEmpty()) fail("$name: buttons under 48 dp to tap:\n" + small.joinToString("\n") { "- $it" })
    }

    /**
     * Works by hand, People (the page shape, slice 2): a tap on a person's row opens their sheet with what's owed either
     * way; each Kept is a 48 dp touch and takes its promise off, and the page says which with Undo, which gives it back
     * (week 8 A8); Close folds the sheet; + Add → Something I promised adds a typed "Jordan: lend the ladder" to Lists →
     * Promises under Jordan.
     */
    private fun peopleByHand(core: MekaCore) {
        val name = "people-by-hand"
        val p = Place.PEOPLE
        assertTouchTargets(name)
        val casey = core.peopleView.value.rows.firstOrNull { it.name == "Casey" } ?: fail("$name: Casey isn't on People")
        val promise = casey.promised.firstOrNull() ?: fail("$name: nothing promised to Casey")
        val kept = hasContentDescription("Kept: ${promise.title}")
        tap(p, name, "Casey", hasText("Casey"))
        until { shows(kept) }
        if (!shows(kept)) fail("$name: tapping Casey didn't open their sheet")
        if (!shows(hasTestTag(PEOPLE_PERSON_SHEET_TAG))) fail("$name: Casey's sheet isn't up")
        ScreenShots.assertShows(compose, name, "WAITING FOR")
        assertTouchTargets(name)
        tap(p, name, "Kept", kept)
        until { core.peopleView.value.rows.first { it.key == casey.key }.promised.none { it.id == promise.id } }
        if (core.peopleView.value.rows.first { it.key == casey.key }.promised.any { it.id == promise.id }) {
            fail("$name: Kept left \"${promise.title}\" on Casey")
        }
        if (core.listsView.value.promised.any { it.id == promise.id }) fail("$name: Kept on People didn't keep it on Lists")
        val now = core.peopleView.value.rows.first { it.key == casey.key }
        val other = now.promised.firstOrNull() ?: fail("$name: Casey's other promise went too")
        until { shows(hasContentDescription("Kept: ${other.title}")) }
        compose.onAllNodes(hasText("Close") and hasClickAction() and hasAnyAncestor(hasTestTag(PEOPLE_PERSON_SHEET_TAG)))[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        until { !shows(hasContentDescription("Kept: ${other.title}")) }
        if (shows(hasContentDescription("Kept: ${other.title}"))) fail("$name: Close didn't fold Casey's sheet")
        // Week 8 A8: the by-hand shot dropped Casey's due promise with no trace. Kept now says which promise left, with
        // Undo; Undo opens it again, so the shot differs from Many only by what the last tap added.
        ScreenShots.assertShows(compose, name, PeoplePageRules.keptLine("Casey", promise.title))
        val undoKept = hasText("Undo") and hasClickAction()
        if (!shows(undoKept)) fail("$name: Kept has no Undo")
        tap(p, name, "Undo", undoKept)
        until { core.peopleView.value.rows.first { it.key == casey.key }.promised.any { it.id == promise.id } }
        if (core.peopleView.value.rows.first { it.key == casey.key }.promised.none { it.id == promise.id }) {
            fail("$name: Undo didn't give \"${promise.title}\" back to Casey")
        }
        if (core.listsView.value.promised.none { it.id == promise.id }) fail("$name: Undo on People didn't reopen it on Lists")
        // + Add → Something I promised: typed "who: what" lands in Promises under that person.
        tap(p, name, "+ Add", hasContentDescription("Add"))
        until { shows(hasTestTag(LIFE_ADD_SHEET_TAG)) }
        val choice = PeoplePageRules.ADD_CHOICES.first { it.key == PeoplePageRules.ADD_PROMISE }
        tap(p, name, choice.label, hasText(choice.label))
        type(p, name, PeoplePageRules.hint(PeoplePageRules.ADD_PROMISE), "Jordan: lend the ladder")
        until { core.listsView.value.promised.any { it.title == "Lend the ladder" } }
        val added = core.listsView.value.promised.firstOrNull { it.title == "Lend the ladder" } ?: fail("$name: + Add didn't add the promise")
        if (added.to != "Jordan") fail("$name: the promise went to \"${added.to}\", not Jordan")
        until { !shows(hasTestTag(LIFE_ADD_SHEET_TAG)) }
        ScreenShots.assertShows(compose, name, "Added your promise to Jordan: Lend the ladder")
        // Found and fixing week 10, A7 (g22 6): the cover read "…Lend the / ladder".
        ScreenShots.assertSaidWhole(compose, name, listOf("Added your promise to Jordan: Lend the ladder"))
        ScreenShots.assertNoLoneWords(compose, name, listOf("Added your promise to Jordan: Lend the ladder"))
        // Walk-through 2026-11-22 A6: the added line has Undo, as Reading's does; week 7 A15: no summary line repeats the
        // tiles over it.
        ScreenShots.assertNotDrawn(compose, name, core.peopleView.value.summary, "the tiles' numbers said again under the header")
        val undo = hasText("Undo") and hasClickAction()
        if (!shows(undo)) fail("$name: the added promise has no Undo")
        // Week 10 A9 (g22 2): + Add is the one gold thing; the added line's Undo is the strong ink.
        if (compose.onAllNodes(SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, false), useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()) fail("$name: the added line's Undo doesn't say it isn't gold")
        if (compose.onAllNodes(SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, true), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()) fail("$name: the added line's Undo is gold beside + Add")
        tap(p, name, "Undo", undo)
        until { core.listsView.value.promised.none { it.title == "Lend the ladder" } }
        if (core.listsView.value.promised.any { it.title == "Lend the ladder" }) fail("$name: Undo left Jordan's promise")
        tap(p, name, "+ Add", hasContentDescription("Add"))
        until { shows(hasTestTag(LIFE_ADD_SHEET_TAG)) }
        tap(p, name, choice.label, hasText(choice.label))
        type(p, name, PeoplePageRules.hint(PeoplePageRules.ADD_PROMISE), "Jordan: lend the ladder")
        until { core.listsView.value.promised.any { it.title == "Lend the ladder" } }
        until { !shows(hasTestTag(LIFE_ADD_SHEET_TAG)) }
        ScreenShots.reshootAfterHand(compose, p.area, "cover-dark-people-by-hand") // Walk-through 2026-11-08 A20: the promise just added
    }

    /**
     * Works by hand, Errands (the page shape, slice 7): every button a 48 dp touch; a place's row opens its sheet and
     * Done there ticks an errand off; its row under Done lately opens a sheet whose Back returns it; + Add → Things to
     * do at a place adds a typed line at its place; Remove in its place's sheet takes off a line added by mistake.
     */
    private fun errandsByHand(core: MekaCore) {
        val name = "errands-by-hand"
        val p = Place.ERRANDS
        assertTouchTargets(name)
        val sheet = hasAnyAncestor(hasTestTag(ERRANDS_ROW_SHEET_TAG))
        fun closeSheet() {
            tap(p, name, "the sheet's Close", hasText("Close") and sheet)
            until { !shows(sheet) }
        }
        val firstPlace = core.errandsView.value.places.first()
        val first = firstPlace.rows.first()
        tap(p, name, firstPlace.place, hasText(firstPlace.place))
        until { shows(hasContentDescription("Done: ${first.shown}")) }
        assertTouchTargets(name)
        tap(p, name, "Done", hasContentDescription("Done: ${first.shown}"))
        until { core.errandsView.value.done.any { it.id == first.id } }
        if (core.errandsView.value.done.none { it.id == first.id }) fail("$name: Done didn't tick \"${first.shown}\"")
        closeSheet()
        reach(p, name, hasText(ErrandsPageRules.DONE), "Done lately card")
        tap(p, name, first.shown, hasText(first.shown) and !sheet)
        until { shows(hasContentDescription("${ErrandRules.NOT_DONE}: ${first.shown}")) }
        if (shows(hasContentDescription("Back: ${first.shown}"))) fail("$name: a done errand's button still says Back")
        tap(p, name, ErrandRules.NOT_DONE, hasContentDescription("${ErrandRules.NOT_DONE}: ${first.shown}"))
        until { core.errandsView.value.done.none { it.id == first.id } }
        if (core.errandsView.value.done.any { it.id == first.id }) fail("$name: Not done left \"${first.shown}\" in Done lately")
        closeSheet()
        val startedWith = core.errandsView.value.places.flatMap { it.rows }.map { it.id }.toSet()
        fun addByHand(line: String, word: String) {
            tap(p, name, "+ Add", hasContentDescription("Add"))
            until { shows(hasTestTag(LIFE_ADD_SHEET_TAG)) }
            type(p, name, ErrandRules.HINT, line)
            until { core.errandsView.value.places.any { g -> g.rows.any { it.title.contains(word) } } }
            if (core.errandsView.value.places.none { g -> g.rows.any { it.title.contains(word) } }) fail("$name: Done on the field added nothing")
            until { !shows(hasTestTag(LIFE_ADD_SHEET_TAG)) }
        }
        addByHand("Butcher: sausages for Saturday", "sausages")
        reach(p, name, hasText("Butcher"), "the new place on the page")
        // Week 6 A12: Remove is tried on a line the hand added by mistake, not on the pharmacy's order the page started
        // with, so the shot after the hand gains the Butcher ("7 errands at 4 places") instead of swapping the
        // Pharmacy for it under the same "6 errands at 3 places".
        addByHand("Butcher: lamb chops", "lamb chops")
        val butcher = core.errandsView.value.places.first { g -> g.rows.any { it.title.contains("lamb chops") } }
        val chops = butcher.rows.first { it.title.contains("lamb chops") }
        tap(p, name, butcher.place, hasText(butcher.place))
        tap(p, name, "Remove", hasContentDescription("Remove ${chops.shown}"))
        until { core.errandsView.value.places.flatMap { it.rows }.none { it.id == chops.id } }
        if (core.errandsView.value.places.flatMap { it.rows }.any { it.id == chops.id }) fail("$name: Remove left \"${chops.shown}\"")
        closeSheet()
        val lost = startedWith - core.errandsView.value.places.flatMap { it.rows }.map { it.id }.toSet()
        if (lost.isNotEmpty()) fail("$name: the hand took off ${lost.size} errand(s) the page started with; the shot would read as a swap")
        // Week 7 A7: the last add's "At Butcher: lamb chops" stayed under the summary after Remove took the chops off.
        until { !shows(hasText("lamb chops", substring = true)) }
        if (shows(hasText("lamb chops", substring = true))) fail("$name: the page still names the removed lamb chops")
        // Walk-through 2026-11-15 A12 ("errands by-hand = many"): the shot was Many's opening screen; now it shows the
        // page after the hand, the Butcher's new errand on it beside everything the page started with.
        ScreenShots.reshootAfterHand(compose, p.area, "cover-dark-errands-by-hand")
    }

    /**
     * Works by hand, Dinners (the page shape, slice 8): every button a 48 dp touch; an unplanned day's row opens its
     * sheet of favourites (48 dp chips) and one plans it; Shopping's sheet puts the week's ingredients on the list and
     * Undo takes them back; a favourite's sheet has Remove; + Add → A favourite dinner adds one (its hint on one line).
     * Walk-through week 10, A8 (g24 10): the one by-hand shot carried two changes behind one "Added Leek soup" (a day
     * planned with Pasta bake, 3 → 4 of 7 and 12 → 15 to buy, and Leek soup). Now one change a shot, as Emergency:
     * `cover-dark-dinners-by-hand-planned` (the day planned), the day is unplanned again from Pasta bake's own sheet,
     * then `cover-dark-dinners-by-hand` (Leek soup added, under its "Added Leek soup"), the week as it opened.
     */
    private fun dinnersByHand(core: MekaCore) {
        val name = "dinners-by-hand"
        val p = Place.DINNERS
        assertTouchTargets(name)
        val sheet = hasAnyAncestor(hasTestTag(MEALS_ROW_SHEET_TAG))
        fun closeSheet() {
            tap(p, name, "the sheet's Close", hasText("Close") and sheet)
            until { !shows(sheet) }
        }
        val day = core.mealsView.value.week.first { it.mealId == null }
        val fav = core.mealsView.value.favourites.last()
        // Each shot differs from the page as it opened by the one change it is named for.
        val openingWeek = core.mealsView.value.week.associate { it.day to it.mealId }
        val openingFavs = core.mealsView.value.favourites.map { it.id }
        fun weekChanged() = core.mealsView.value.week.filter { openingWeek[it.day] != it.mealId }.map { it.label }
        // Walk-through 2026-12-13 A12 (g12 3): the days with no dinner are one row; it opens the whole week to pick from.
        val grouped = MealsPageRules.weekRows(core.mealsView.value).firstOrNull { it.key == MealsPageRules.KEY_DAYS }
            ?: fail("$name: the days with no dinner aren't one row")
        tap(p, name, grouped.name, hasText(grouped.name) and !sheet)
        val inWeek = hasAnyAncestor(hasTestTag(MEALS_ALL_SHEET_TAG))
        val dayRow = hasText(day.label, substring = true) and hasClickAction() and inWeek
        until { shows(dayRow) }
        if (!shows(dayRow)) fail("$name: \"${grouped.name}\" didn't open the whole week")
        compose.onAllNodes(dayRow)[0].performSemanticsAction(SemanticsActions.OnClick)
        val chip = hasText(fav.title) and hasClickAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected) and sheet
        until { shows(chip) }
        if (!shows(chip)) fail("$name: tapping ${day.label} didn't open the favourites")
        assertTouchTargets(name)
        compose.onAllNodes(chip)[0].performSemanticsAction(SemanticsActions.OnClick)
        until { core.mealsView.value.week.first { it.day == day.day }.mealId == fav.id }
        if (core.mealsView.value.week.first { it.day == day.day }.mealId != fav.id) fail("$name: the chip didn't plan ${fav.title}")
        until { !shows(sheet) }
        val label = MealsPageRules.shopButton(core.mealsView.value) ?: fail("$name: no Add to shopping with four dinners planned")
        val before = core.listsView.value.shopping.toBuy.size
        tap(p, name, "Shopping", hasText(MealsPageRules.SHOP_ROW) and !sheet)
        until { shows(hasText(label) and sheet) }
        // Week 9, A9 (g20 6): the sheet names the ingredients and doesn't say the row's line again.
        val rowLine = core.mealsView.value.shoppingLine
        if (shows(hasText(rowLine) and sheet)) fail("$name: Shopping's sheet says \"$rowLine\" again, as its row does")
        val firstIngredient = core.mealsView.value.toAdd.first()
        if (!shows(hasText(firstIngredient, substring = true, ignoreCase = true) and sheet)) fail("$name: Shopping's sheet doesn't name $firstIngredient")
        tap(p, name, label, hasText(label) and sheet)
        until { core.listsView.value.shopping.toBuy.size > before }
        if (core.listsView.value.shopping.toBuy.size <= before) fail("$name: \"$label\" added nothing to shopping")
        // Flaked on CI (runs 43820151613, 44004496934): the list had the items but the sheet hadn't drawn Undo yet.
        until { shows(hasText("Undo") and hasClickAction() and sheet) }
        tap(p, name, "Undo", hasText("Undo") and sheet)
        until { core.listsView.value.shopping.toBuy.size == before }
        if (core.listsView.value.shopping.toBuy.size != before) fail("$name: Undo left ${core.listsView.value.shopping.toBuy.size - before} on shopping")
        closeSheet()
        val planned = weekChanged()
        if (planned != listOf(day.label)) fail("$name, the planned shot: the week changed on $planned, not ${day.label} alone")
        if (core.mealsView.value.favourites.map { it.id } != openingFavs) fail("$name, the planned shot: the favourites changed too")
        ScreenShots.reshootAfterHand(compose, p.area, "cover-dark-dinners-by-hand-planned")
        // The day goes back to no dinner, from the favourite's own sheet (its day chip again), so the next shot is
        // Leek soup alone.
        val favNow = core.mealsView.value.favourites.first { it.id == fav.id }
        tap(p, name, favNow.title, ScreenShots.laidText(favNow.line) and !sheet)
        val dayChip = hasText(day.label) and hasClickAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected) and sheet
        until { shows(dayChip) }
        if (!shows(dayChip)) fail("$name: ${favNow.title}'s sheet has no ${day.label} to plan it for")
        compose.onAllNodes(dayChip)[0].performSemanticsAction(SemanticsActions.OnClick)
        until { core.mealsView.value.week.first { it.day == day.day }.mealId == null }
        if (core.mealsView.value.week.first { it.day == day.day }.mealId != null) fail("$name: ${day.label} kept ${favNow.title} after its chip was tapped again")
        closeSheet()
        // A favourite's row (found by its ingredients: the week's rows say how many) opens its sheet with Remove.
        val gone = core.mealsView.value.favourites.first { it.title.startsWith("Pasta") }
        tap(p, name, gone.title, ScreenShots.laidText(gone.line) and !sheet)
        until { shows(hasContentDescription("Remove ${gone.title}")) }
        tap(p, name, "Remove", hasContentDescription("Remove ${gone.title}"))
        // Walk-through 2026-11-22 A6 ("Added Leek soup" with no 5th favourite): Remove says what went and Undo brings
        // it back, so the shot after + Add shows the many state's favourites plus Leek soup. One wait only: Undo
        // folds away after MealRules.UNDO_MS, and each wait settles for SETTLE_MS.
        val undo = hasContentDescription("Undo: ${MealRules.removedLine(gone.title)}")
        until { shows(undo) && !shows(sheet) }
        if (core.mealsView.value.favourites.any { it.id == gone.id }) fail("$name: Remove left ${gone.title}")
        if (!shows(undo)) fail("$name: Remove didn't offer Undo for ${gone.title}")
        tap(p, name, "Undo", undo)
        until { core.mealsView.value.favourites.any { it.id == gone.id } }
        if (core.mealsView.value.favourites.none { it.id == gone.id }) fail("$name: Undo didn't put ${gone.title} back")
        val favsBefore = core.mealsView.value.favourites.map { it.id }
        tap(p, name, "+ Add", hasContentDescription("Add"))
        until { shows(hasTestTag(LIFE_ADD_SHEET_TAG)) }
        compose.onAllNodes(hasText(MealRules.ADD_HINT, substring = false), useUnmergedTree = true).fetchSemanticsNodes().forEach { n ->
            val results = mutableListOf<TextLayoutResult>()
            n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
            val lines = results.firstOrNull()?.lineCount ?: 1
            if (lines != 1) fail("$name: the add field's hint takes $lines lines")
        }
        type(p, name, MealRules.ADD_HINT, "Leek soup: leeks, potatoes, stock")
        until { core.mealsView.value.favourites.any { it.title.startsWith("Leek soup") } }
        if (core.mealsView.value.favourites.none { it.title.startsWith("Leek soup") }) fail("$name: Done on the field added no favourite")
        val favsAfter = core.mealsView.value.favourites.map { it.id }
        if (favsAfter.size != favsBefore.size + 1 || !favsAfter.containsAll(favsBefore)) {
            fail("$name: adding Leek soup should keep ${favsBefore.size} favourites and add one, but there are ${favsAfter.size}")
        }
        until { !shows(hasTestTag(LIFE_ADD_SHEET_TAG)) }
        val moved = weekChanged()
        if (moved.isNotEmpty()) fail("$name, Leek soup's shot: the week changed on $moved too")
        // Walk-through 2026-11-15 A12 ("dinners by-hand = many"): the shot was Many's opening screen; now it shows the
        // page after the hand, Leek soup added (Pasta's Remove undone) with the week as it opened (week 10 A8).
        ScreenShots.reshootAfterHand(compose, p.area, "cover-dark-dinners-by-hand")
    }

    /** Week 8, A15: words only Dinners' ⓘ says ([MealsPageRules.INFO]); the page's foot that said them is gone. */
    private fun assertNoDinnersHelp(name: String) {
        listOf("family page", "shopping list you share", "a day at a time").forEach { w ->
            if (shows(ScreenShots.plainText(w, substring = true))) fail("$name: \"$w\" is open; it belongs behind the ⓘ")
        }
    }

    /** Week 8, A15 ([MealsGold]): [gold] is the one thing that says it's gold (null: nothing does); each of [inInk] says it isn't. */
    private fun assertGold(name: String, gold: SemanticsMatcher?, inInk: List<SemanticsMatcher>) {
        fun marked(on: Boolean) = SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, on)
        fun count(m: SemanticsMatcher) = compose.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().size
        val want = if (gold == null) 0 else 1
        if (count(marked(true)) != want) fail("$name: ${count(marked(true))} gold things, not $want")
        if (gold != null && count(marked(true) and gold) != 1) fail("$name: the gold thing isn't ${gold.description}")
        inInk.forEach { if (count(marked(false) and it) == 0) fail("$name: ${it.description} isn't in ink") }
    }

    /**
     * Works by hand (week 8, A15): the ⓘ opens the whole help and folds it away; tonight's sheet and a favourite's have
     * nothing gold; Shopping's has its one button; a line with no name is turned away in amber and stays to fix.
     */
    private fun dinnersHelpByHand() {
        val name = "cover-dark-help"
        val p = Place.DINNERS
        val core = shoot(p, name, Fill.MANY)
        val sheet = hasAnyAncestor(hasTestTag(MEALS_ROW_SHEET_TAG))
        val addSheet = hasAnyAncestor(hasTestTag(LIFE_ADD_SHEET_TAG))
        val closeSheet = hasText("Close") and sheet
        val info = hasContentDescription(LifePageRules.INFO_LABEL)
        val help = ScreenShots.plainText(MealsPageRules.INFO)
        tap(p, name, "the ⓘ", info)
        until { shows(help) }
        if (!shows(help)) fail("$name: the ⓘ didn't open the help")
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertNoLoneWords(compose, name, listOf(MealsPageRules.INFO))
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path(p.area, name))
        tap(p, name, "the ⓘ", info)
        until { !shows(help) }
        assertNoDinnersHelp(name)
        // Tonight: the dinner picked is lit, in ink.
        val v = core.mealsView.value
        val tonight = v.week.first()
        tap(p, name, "Tonight", hasText(tonight.label, substring = true) and hasClickAction() and !sheet)
        val picked = hasText(tonight.title!!) and SemanticsMatcher.expectValue(SemanticsProperties.Selected, true) and sheet
        until { shows(picked) }
        if (!shows(picked)) fail("$name: tonight's sheet doesn't light ${tonight.title}")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path(p.area, "cover-dark-day-sheet"))
        assertGold("$name, tonight's sheet", null, inInk = listOf(closeSheet))
        // Slice 33's shot: a long dinner's name pushed the other favourites off the right edge; every pick is drawn whole.
        val screen = compose.onNodeWithTag("screen").fetchSemanticsNode().boundsInRoot
        v.favourites.forEach { f ->
            val chip = compose.onAllNodes(hasText(f.title) and hasClickAction() and sheet).fetchSemanticsNodes().singleOrNull()
                ?: fail("$name: no pick for ${f.title} on tonight's sheet")
            // The bounds on screen are cut at its edge, so a pick that runs off is narrower there than laid out.
            if (chip.boundsInRoot.width < chip.size.width - 1 || chip.boundsInRoot.right > screen.right) fail("$name: ${f.title} runs off the edge of tonight's sheet")
        }
        tap(p, name, "the sheet's Close", closeSheet)
        until { !shows(sheet) }
        // Shopping: its button is the one gold thing.
        val label = MealsPageRules.shopButton(v) ?: fail("$name: nothing to add with three dinners planned")
        // Week 10, A11 (g24 6): the count to add is the tile's alone, not the row's or the button's again.
        val counted = v.shoppingLabel ?: fail("$name: no count to add with three dinners planned")
        if (shows(hasText(counted, substring = true))) fail("$name: the page says \"$counted\" over its \"${v.toAdd.size} / to add to shopping\" tile")
        tap(p, name, "Shopping", hasText(MealsPageRules.SHOP_ROW) and !sheet)
        until { shows(hasText(label) and sheet) }
        if (shows(hasText(counted, substring = true) and sheet)) fail("$name: Shopping's sheet says \"$counted\" again")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path(p.area, "cover-dark-shopping-sheet"))
        assertGold("$name, Shopping's sheet", (hasText(label) and sheet).takeIf { MealsGold.SHOP_IS_GOLD }, inInk = listOf(closeSheet))
        tap(p, name, "the sheet's Close", closeSheet)
        until { !shows(sheet) }
        // A favourite: its days and Remove, nothing gold.
        val fav = v.favourites.first { it.title.startsWith("Pasta") }
        tap(p, name, fav.title, ScreenShots.laidText(fav.line) and !sheet)
        until { shows(hasContentDescription("Remove ${fav.title}")) }
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path(p.area, "cover-dark-favourite-sheet"))
        assertGold("$name, a favourite's sheet", null, inInk = listOf(hasContentDescription("Remove ${fav.title}"), closeSheet))
        tap(p, name, "the sheet's Close", closeSheet)
        until { !shows(sheet) }
        // + Add: a line with no name is turned away, and stays in the field.
        tap(p, name, "+ Add", hasContentDescription("Add"))
        until { shows(hasTestTag(LIFE_ADD_SHEET_TAG)) }
        val typed = ": mince, beans"
        type(p, name, MealRules.ADD_HINT, typed)
        until { shows(hasText(MealRules.NOT_READ) and addSheet) }
        if (!shows(hasText(MealRules.NOT_READ) and addSheet)) fail("$name: a dinner with no name wasn't turned away")
        if (!shows(hasText(typed) and hasSetTextAction())) fail("$name: the refused line left the field; it stays to fix")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path(p.area, "cover-dark-add-refused"))
        assertGold("$name, + Add's sheet", null, inInk = listOf(hasText("Close") and addSheet))
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun dinnersHelp() { dinnersHelpByHand() }

    @Test @Config(qualifiers = ScreenShots.COVER) fun peopleCoverEmpty() { shoot(Place.PEOPLE, "cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun peopleCoverOne() { shoot(Place.PEOPLE, "cover-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun peopleCoverMany() { shoot(Place.PEOPLE, "cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun peopleCoverManyLight() { shoot(Place.PEOPLE, "cover-light-many", Fill.MANY, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun peopleInnerEmpty() { shoot(Place.PEOPLE, "inner-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun peopleInnerMany() { shoot(Place.PEOPLE, "inner-dark-many", Fill.MANY) }

    @Test @Config(qualifiers = ScreenShots.COVER) fun errandsCoverEmpty() { shoot(Place.ERRANDS, "cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun errandsCoverOne() { shoot(Place.ERRANDS, "cover-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun errandsCoverMany() { shoot(Place.ERRANDS, "cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun errandsCoverManyLight() { shoot(Place.ERRANDS, "cover-light-many", Fill.MANY, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun errandsInnerEmpty() { shoot(Place.ERRANDS, "inner-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun errandsInnerMany() { shoot(Place.ERRANDS, "inner-dark-many", Fill.MANY) }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun peopleByHand() { peopleByHand(shoot(Place.PEOPLE, "cover-dark-people-by-hand", Fill.MANY)) }
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun errandsByHand() { errandsByHand(shoot(Place.ERRANDS, "cover-dark-errands-by-hand", Fill.MANY)) }
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun dinnersByHand() { dinnersByHand(shoot(Place.DINNERS, "cover-dark-dinners-by-hand", Fill.MANY)) }

    @Test @Config(qualifiers = ScreenShots.COVER) fun dinnersCoverEmpty() { shoot(Place.DINNERS, "cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun dinnersCoverOne() { shoot(Place.DINNERS, "cover-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun dinnersCoverMany() { shoot(Place.DINNERS, "cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun dinnersCoverManyLight() { shoot(Place.DINNERS, "cover-light-many", Fill.MANY, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun dinnersInnerEmpty() { shoot(Place.DINNERS, "inner-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun dinnersInnerMany() { shoot(Place.DINNERS, "inner-dark-many", Fill.MANY) }
}
