package os.meka.android.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import android.os.Looper
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import os.meka.android.ask.CAR_BLUETOOTH_PICKS_TAG
import os.meka.android.ask.CAR_BLUETOOTH_SHEET_TAG
import os.meka.android.ask.CAR_FUEL_SHEET_TAG
import os.meka.android.ask.CAR_LIST_TAG
import os.meka.android.ask.CAR_PARKED_SHEET_TAG
import os.meka.android.ask.LIFE_ADD_SHEET_TAG
import os.meka.android.ask.CarBluetooth
import os.meka.android.ask.CarPane
import os.meka.android.ask.ParkingStore
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.core.domain.LifePageRules
import os.meka.core.domain.DateGlue
import os.meka.core.domain.CarBluetoothRules
import os.meka.core.domain.CarLink
import os.meka.core.domain.CarPageRules
import os.meka.core.domain.CarRules
import os.meka.core.domain.FuelKind
import os.meka.core.domain.ParkedSpot
import os.meka.core.domain.ParkingRules
import os.meka.core.domain.ParkingTimerRules
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore
import kotlin.random.Random
import kotlin.test.fail

/**
 * The quality gate, slice 21 (build plan: "then Car's shots"): Ask → Life → Car on the Fold's cover and inner screens
 * with no car set up, one car (named, registered, parked with a bay, a timer running, its MOT due) and two cars (both
 * parked, the second's bay a long one), Dark (and two cars in Light). Saved under `car/` (the `fold-screens` artifact,
 * then the `screens` branch's docs/screens/fold/car/) and read for nonsense, cut lines, words broken in two and dates
 * split across lines; the summary is the core's, each car has its DATES row and each parked car its card.
 * The parked spots go straight into the phone's own store (no location in a test); fuel and Bluetooth show their
 * "allow" lines (no permission here). Invented data only (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class CarScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    /**
     * Walk-through 2026-11-15 A13: the Car shots share today with Board, Calendar and Today (Wed 21 Oct 2026, 17:15 in
     * London), not the real date (they showed mid-November). The pane and the core read the same fixed [clock] and the
     * same zone (A12: a core clock apart from the pane's showed "Parked 14:44 · 1 h 35 ago" beside "2 h left").
     * [clock] moves back to the parking moment while the timer is set, so the ticket starts when he parked.
     */
    private var clock = NOW

    private var zoneBefore: java.util.TimeZone? = null

    @Before
    fun london() {
        zoneBefore = java.util.TimeZone.getDefault()
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/London"))
        clock = NOW
    }

    @After
    fun zoneBack() {
        zoneBefore?.let { java.util.TimeZone.setDefault(it) }
    }

    private fun core(): MekaCore = MekaCore(
        householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
        secureRandom = Random(41), timeZone = { TimeZone.of(java.util.TimeZone.getDefault().id) }, nowMs = { clock },
    )

    private companion object {
        const val SETTLE_MS = 3_000L
        /** Wed 21 Oct 2026, 17:15 in London: the day every other shot shows. */
        const val NOW = 1_792_599_300_000L
    }

    private enum class Fill { EMPTY, ONE, MANY }

    private suspend fun fill(core: MekaCore, fill: Fill) {
        if (fill == Fill.EMPTY) return
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        val first = CarRules.ENTITY_ID
        // Walk-through 2026-11-22 A13: the same car dates as Life admin's shots (many: its insurance too).
        ShotCar.dates(core, many = fill == Fill.MANY)
        // Parked 25 minutes ago with a 2-hour ticket bought then: "1 h 35 left" on the pane, against the phone's clock.
        // Walk-through A14: one fixed clock, so no seconds pass to round the ticket up to "1 h 36 left" beside "25 min ago".
        clock = NOW
        val at = clock - 25 * 60_000L
        val realNow = clock
        clock = at
        check(core.setParkingTimer(first, "2 h") != null)
        clock = realNow
        val spots = mutableMapOf(first to ParkedSpot(first, 51.5007, -0.1246, 6.0, at, label = "Level 3 · Row F"))
        if (fill == Fill.MANY) {
            val second = core.addCar("the van") ?: fail("no second car")
            check(core.setCarRegistration(second, "XY34 ZZZ"))
            spots[second] = ParkedSpot(second, 51.5033, -0.1196, 12.0, at - 3 * 3_600_000L,
                label = "Oakfield Retail Park, by the garden centre entrance, bay 214")
        }
        ParkingStore.store(context, spots)
    }

    /** How many times the DATES row's tap reached [CarPane]'s onDates. */
    private var datesTapped = 0

    private fun shoot(name: String, fill: Fill, theme: ThemeChoice = ThemeChoice.DARK): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        val core = core()
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            fill(core, fill)
            core.tick()
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    CarPane(core, onClose = {}, onDates = { datesTapped++ }, nowMs = { clock })
                }
            }
        }
        compose.mainClock.advanceTimeBy(SETTLE_MS)
        compose.waitForIdle()
        // Shot first, so a failing screen is still in the `fold-screens` artifact to look at.
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("car", name))
        ScreenShots.assertSensible(compose, name)
        // Week 9 A8 (g21 5): a blank Car page has one add, its card's, as every Life page; + Add steps aside.
        ScreenShots.assertOneGoldAdd(compose, name)
        // Walk-through 2026-12-01 A16: Car many had about nine gold things to tap; + Add is now its one gold action, and
        // All dates, Find my car, See all, Allow and Stop timer are in the page's ink.
        if (fill != Fill.EMPTY) {
            val goldAdd = compose.onAllNodes(androidx.compose.ui.test.hasTestTag(os.meka.android.ask.LIFE_ADD_GOLD_TAG), useUnmergedTree = true).fetchSemanticsNodes().size
            if (goldAdd != 1) fail("$name: $goldAdd gold + Add, not one")
            val goldLinks = compose.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.expectValue(os.meka.android.ask.GoldActionKey, true), useUnmergedTree = true).fetchSemanticsNodes()
            if (goldLinks.isNotEmpty()) fail("$name: ${goldLinks.size} gold links beside + Add")
            val quietLinks = compose.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.expectValue(os.meka.android.ask.GoldActionKey, false), useUnmergedTree = true).fetchSemanticsNodes()
            if (quietLinks.isEmpty()) fail("$name: no card link or Stop timer to check")
        }
        // Week 8, A15: the help is behind the ⓘ, none open on the page; Close is in ink and nothing but + Add is gold.
        assertNoCarHelp(name)
        assertGold(name, null, inInk = listOf(hasText("Close")))
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertDatesWhole(compose, name)
        ScreenShots.assertShows(compose, name, ParkingRules.TITLE)
        // Walk-through 2026-12-01 A21: every pill, row, link and glyph on screen takes a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        val cars = core.carsView.value
        ScreenShots.assertReadable(compose, name, cars.cars.flatMap { listOf(it.title, it.summary) }.filter { it.isNotBlank() }, mustShow = false)
        when (fill) {
            Fill.EMPTY -> {
                // Walk-through 2026-11-22 A15: said once, with one button; no "No dates / added yet" or "Not parked /
                // right now" tiles over their cards' own lines, no See all on an empty Fuel card, no Bluetooth row.
                ScreenShots.assertShows(compose, name, CarPageRules.ADD_FIRST)
                val drawn = ScreenShots.texts(compose).map { DateGlue.plain(it) }
                listOf("added yet", "No dates yet", "Not parked", "right now", "Tap + Add", CarPageRules.FUEL, CarPageRules.BLUETOOTH, LifePageRules.SEE_ALL).forEach { w ->
                    if (drawn.any { it.contains(w) }) fail("$name: \"$w\" on a blank Car page, beside \"${CarPageRules.EMPTY_LINE}\"")
                }
                val said = drawn.count { it.contains("No car dates yet") }
                if (said != 1) fail("$name: \"No car dates yet\" said $said times")
                if (compose.onAllNodes(androidx.compose.ui.test.hasTestTag(os.meka.android.ask.LIFE_TILE_TAG), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
                    fail("$name: number tiles on a blank Car page")
                }
                if (compose.onAllNodes(androidx.compose.ui.test.hasTestTag(os.meka.android.ask.LIFE_EMPTY_TAG), useUnmergedTree = true).fetchSemanticsNodes().size != 1) {
                    fail("$name: the blank Car line isn't in its one raised card")
                }
                if (compose.onAllNodes(hasContentDescription("Add") and hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
                    fail("$name: + Add drawn beside the blank card's ${CarPageRules.ADD_FIRST}, two adds")
                }
                // The card's one button opens + Add's sheet with all three choices; A date still opens the dates.
                compose.onNode(hasText(CarPageRules.ADD_FIRST), useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
                until { compose.onAllNodes(hasTestTag(LIFE_ADD_SHEET_TAG)).fetchSemanticsNodes().isNotEmpty() }
                if (compose.onAllNodes(hasTestTag(LIFE_ADD_SHEET_TAG)).fetchSemanticsNodes().isEmpty()) fail("$name: ${CarPageRules.ADD_FIRST} opened no sheet")
                CarPageRules.ADD_CHOICES.forEach { c ->
                    if (compose.onAllNodes(hasText(c.label)).fetchSemanticsNodes().isEmpty()) fail("$name: ${CarPageRules.ADD_FIRST}'s sheet has no ${c.label}")
                }
                val before = datesTapped
                compose.onAllNodes(hasText(CarPageRules.ADD_CHOICES.first { it.key == CarPageRules.ADD_DATE }.label))[0]
                    .performSemanticsAction(SemanticsActions.OnClick)
                until { datesTapped > before }
                if (datesTapped != before + 1) fail("$name: ${CarPageRules.ADD_FIRST} → A date didn't open the car's dates")
            }
            else -> {
                val spots = ParkingStore.spots(context)
                if (spots.size != (if (fill == Fill.MANY) 2 else 1)) fail("$name: ${spots.size} parked spots kept")
                if (fill == Fill.MANY && cars.cars.size != 2) fail("$name: ${cars.cars.size} cars for two")
                ScreenShots.assertShows(compose, name, "Level 3")
                if (core.parkingTimersView.value.rows.isEmpty()) fail("$name: no parking timer after setting one")
            }
        }
        // The timer's add field: one example on one line (the quality gate's rule for hints); slice 22: each action on
        // one line ("Drove off" broke across two on the cover screen).
        ScreenShots.assertEachOneLine(compose, name, listOf(ParkingTimerRules.HINT, ParkingRules.FIND, ParkingRules.DROVE_OFF,
            ParkingRules.PHOTO, ParkingTimerRules.STOP, ParkingTimerRules.CLEAR))
        // Slice 22: a car's name starts its line capitalised ("The Golf", never "the Golf" heading a card or chip), and
        // a running timer's button says what it does (no "Ended" beside "2 h left").
        val lowerStart = ScreenShots.texts(compose).filter { t -> cars.cars.any { c -> c.title != ParkingRules.heading(c.title) && t.startsWith(c.title) } }
        if (lowerStart.isNotEmpty()) fail("$name starts a line with a lower-case car name: $lowerStart")
        if (fill != Fill.EMPTY) {
            ScreenShots.assertShows(compose, name, ParkingTimerRules.STOP)
            if (ScreenShots.texts(compose).any { it == "Ended" }) fail("$name: an \"Ended\" button beside a running timer")
            // Page shape, Car slice 4: with one car its name is in the Fuel sheet and the Bluetooth card's row (shown
            // once Nearby devices is allowed); with two the Dates rows name each car.
            if (fill == Fill.MANY) ScreenShots.assertShows(compose, name, "The Golf")
        }
        // A13: the car insurance Life admin's many shot gathers is one of the Golf's dates here.
        if (fill == Fill.MANY) {
            val missing = ShotCar.missingFromCar(core, listOf("MOT", ShotCar.INSURANCE))
            if (missing.isNotEmpty()) fail("$name: Car's Dates don't hold $missing, which Life admin's shots show")
        }
        // Walk-through 2026-11-15 A14: the parked rows ended "±…" and the MOT row "Every year from the dat…" on the cover;
        // a row's grey line now takes two lines before any "…", so each reads to its end.
        if (fill == Fill.MANY) {
            val laid = ScreenShots.laidOut(compose)
            val parked = laid.filter { "±" in it.text }
            if (parked.isEmpty()) fail("$name: no parked row's line on screen to check")
            val cut = (parked + laid.filter { "Every year from the date" in it.text }).filter { it.cut }
            if (cut.isNotEmpty()) fail("$name cuts these with …: ${cut.map { it.text }}")
        }
        // Walk-through 2026-11-22 A22 (g6d 8): on the two-car cover a parked row ended a line on "±6" with "m" alone below,
        // and said "Parked 16:50" beside the 16:50 on its right.
        if (fill == Fill.MANY) {
            val orphaned = ScreenShots.wrappedLineEnds(compose) { "±" in it }.filter { Regex("±\\d+$").containsMatchIn(it) }
            if (orphaned.isNotEmpty()) fail("$name leaves a parked row's unit alone on the next line: $orphaned")
            val twice = ScreenShots.texts(compose).map { DateGlue.plain(it) }.filter { "±" in it && Regex("^Parked \\d{2}:\\d{2}").containsMatchIn(it) }
            if (twice.isNotEmpty()) fail("$name says the parked time twice on a row: $twice")
        }
        return core
    }

    /** Waits (core thread, looper and frames by turns) until [done] holds, then lets the screen settle. */
    private fun until(done: () -> Boolean) {
        repeat(40) {
            if (done()) return@repeat
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
        }
        repeat(30) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
    }

    /** Every button drawn answers a 48 dp touch. */
    private fun assertTouchTargets(name: String) {
        val small = compose.onAllNodes(hasClickAction() and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .fetchSemanticsNodes()
            .filter { it.size.height / compose.density.density < 47.5f }
            .map { n ->
                val label = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
                    ?: n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: "?"
                "\"$label\" ${(n.size.height / compose.density.density).toInt()} dp"
            }
        if (small.isNotEmpty()) fail("$name: buttons under 48 dp to tap:\n" + small.joinToString("\n") { "- $it" })
    }

    /**
     * Scrolls the pane's own list until a node matching [m] is composed, then returns the matches (failing with [what]
     * if none). Not performScrollToNode: a lazy list's scroll action animates, and with the test's clock paused the
     * animation never moves, so performScrollToNode kept asking for one more scroll for ever (CI run 1467's HangWatch
     * stack: carByHand hung in it reaching the DATES row once Undo pushed the row below the screen). Here each step
     * asks for 60 % of the list's height, then runs the clock so the animation lands; at most 20 steps down, then 40
     * up (a part above the screen), so it always ends.
     */
    private fun reach(name: String, m: SemanticsMatcher, what: String): SemanticsNodeInteractionCollection {
        fun found() = compose.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
        val list = compose.onNodeWithTag(CAR_LIST_TAG)
        val step = list.fetchSemanticsNode().size.height * 0.6f
        for (dy in List(20) { step } + List(40) { -step }) {
            if (found()) break
            list.performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, dy) }
            compose.mainClock.advanceTimeBy(1_000)
        }
        until { found() }
        val found = compose.onAllNodes(m)
        if (found.fetchSemanticsNodes().isEmpty()) fail("$name: no $what")
        return found
    }

    /**
     * Works by hand (quality gate (3)): with one car parked and a timer running, +15 min moves the timer's end, Stop timer
     * ends it and Undo brings it back; the bay field takes a new bay by the keyboard's Done; Drove off clears the spot and
     * Undo returns it; the DATES row opens the dates; Change fuel unfolds the four fuels and Diesel is kept. Every button
     * on screen answers a 48 dp touch, before and after each part opens.
     */
    private fun carByHand(core: MekaCore) {
        val name = "car-by-hand"
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        val car = CarRules.ENTITY_ID
        val startBay = ParkingStore.spots(context)[car]?.label ?: fail("$name: no bay to start with")
        assertTouchTargets(name)

        // The timer: +15 min, then Stop timer and Undo.
        val before = core.parkingTimersView.value.rows.firstOrNull { it.carId == car }?.timer ?: fail("$name: no timer to start with")
        reach(name, hasText("+15 min") and hasClickAction(), "+15 min chip")[0].performSemanticsAction(SemanticsActions.OnClick)
        until { core.parkingTimersView.value.rows.firstOrNull { it.carId == car }?.timer != before }
        if (core.parkingTimersView.value.rows.firstOrNull { it.carId == car }?.timer == before) fail("$name: +15 min left the timer as it was")
        reach(name, hasContentDescription("Stop timer: ", substring = true) and hasClickAction(), "Stop timer")[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        until { core.parkingTimersView.value.rows.none { it.carId == car } }
        if (core.parkingTimersView.value.rows.any { it.carId == car }) fail("$name: Stop timer left the timer running")
        val undo = hasText("Undo") and hasClickAction()
        assertTouchTargets(name)
        val timerUndo = reach(name, undo, "Undo after Stop timer")[0]
        ScreenShots.assertPill(compose, name, "Undo after Stop timer", undo)
        timerUndo.performSemanticsAction(SemanticsActions.OnClick)
        until { core.parkingTimersView.value.rows.any { it.carId == car } }
        if (core.parkingTimersView.value.rows.none { it.carId == car }) fail("$name: Undo didn't bring the timer back")

        // The parked car's row opens its sheet (the page shape: Find my car, the photo, the bay and Drove off live there).
        reach(name, hasText("Level 3", substring = true) and hasClickAction(), "parked row")[0].performSemanticsAction(SemanticsActions.OnClick)
        until { compose.onAllNodes(hasTestTag(CAR_PARKED_SHEET_TAG)).fetchSemanticsNodes().isNotEmpty() }
        if (compose.onAllNodes(hasTestTag(CAR_PARKED_SHEET_TAG)).fetchSemanticsNodes().isEmpty()) fail("$name: the parked row opened no sheet")
        assertTouchTargets(name)

        // Walk-through 2026-11-08 A19: Find my car, once the arrow shows, says Hide the arrow; Maps is one quiet "Open in
        // Maps" (it was "Walk there in Maps" in gold under a link still saying Find my car); a second tap hides it.
        reach(name, hasContentDescription("${ParkingRules.FIND}: ", substring = true) and hasClickAction(), "Find my car")[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        until { compose.onAllNodes(hasContentDescription("${ParkingRules.HIDE_FIND}: ", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        if (compose.onAllNodes(hasContentDescription("${ParkingRules.HIDE_FIND}: ", substring = true)).fetchSemanticsNodes().isEmpty())
            fail("$name: the open finder's link doesn't say ${ParkingRules.HIDE_FIND}")
        if (compose.onAllNodes(hasContentDescription("${ParkingRules.FIND}: ", substring = true)).fetchSemanticsNodes().isNotEmpty())
            fail("$name: the open finder still says ${ParkingRules.FIND}")
        if (ScreenShots.texts(compose).any { "Walk there" in it }) fail("$name: the finder still says Walk there in Maps")
        val maps = compose.onAllNodes(hasContentDescription("${ParkingRules.MAPS}: ", substring = true)).fetchSemanticsNodes().size
        if (maps != 1) fail("$name: Open in Maps shows $maps times")
        compose.onAllNodes(hasContentDescription("${ParkingRules.HIDE_FIND}: ", substring = true) and hasClickAction())[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        until { compose.onAllNodes(hasContentDescription("${ParkingRules.FIND}: ", substring = true)).fetchSemanticsNodes().isNotEmpty() }
        if (compose.onAllNodes(hasContentDescription("${ParkingRules.FIND}: ", substring = true)).fetchSemanticsNodes().isEmpty())
            fail("$name: Hide the arrow didn't bring Find my car back")

        // The bay: the field holds the saved bay (walk-through 2026-12-20 A2, g21 4: it was empty under its hint), then a
        // new one typed over it and Done on the keyboard.
        val bay = hasContentDescription(ParkingRules.LABEL_HINT) and hasSetTextAction()
        val shown = reach(name, bay, "bay field")[0].fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text
        if (shown != startBay) fail("$name: the bay field shows \"$shown\", not the saved bay \"$startBay\"")
        reach(name, bay, "bay field")[0].performTextReplacement("level 2 row b")
        until { false }
        compose.onAllNodes(bay)[0].performImeAction()
        until { ParkingStore.spots(context)[car]?.label == "Level 2 · Row B" }
        if (ParkingStore.spots(context)[car]?.label != "Level 2 · Row B") fail("$name: Done on the bay field kept \"${ParkingStore.spots(context)[car]?.label}\"")
        ScreenShots.assertShows(compose, name, "Level 2 · Row B")
        // Walk-through 2026-12-13 A8 (g13a 5, "Car by-hand parks on another level"): the bay is tried, then the start's
        // bay is typed back, so the shot's car is parked where One's is and differs only by +15 min and Diesel.
        reach(name, bay, "bay field")[0].performTextReplacement(startBay.lowercase().replace(" · ", " "))
        until { false }
        compose.onAllNodes(bay)[0].performImeAction()
        until { ParkingStore.spots(context)[car]?.label == startBay }
        if (ParkingStore.spots(context)[car]?.label != startBay) fail("$name: typing the bay back kept \"${ParkingStore.spots(context)[car]?.label}\"")

        // Drove off, then Undo.
        reach(name, hasContentDescription("${ParkingRules.DROVE_OFF}: ", substring = true) and hasClickAction(), "Drove off")[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        until { ParkingStore.spots(context)[car] == null }
        if (ParkingStore.spots(context)[car] != null) fail("$name: Drove off kept the spot")
        assertTouchTargets(name)
        val spotUndo = reach(name, undo, "Undo after Drove off")[0]
        ScreenShots.assertPill(compose, name, "Undo after Drove off", undo)
        spotUndo.performSemanticsAction(SemanticsActions.OnClick)
        until { ParkingStore.spots(context)[car] != null }
        if (ParkingStore.spots(context)[car] == null) fail("$name: Undo didn't put the spot back")
        if (ParkingStore.spots(context)[car]?.label != startBay) fail("$name: the shot's car is parked at \"${ParkingStore.spots(context)[car]?.label}\", not One's $startBay")

        // The Dates card's All dates opens the dates.
        val tapsBefore = datesTapped
        reach(name, hasText(CarPageRules.ALL_DATES, substring = true) and hasClickAction(), "All dates")[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        until { datesTapped > tapsBefore }
        if (datesTapped == tapsBefore) fail("$name: the Dates card's All dates opened nothing")

        // + Add opens its sheet with the three choices; A date opens the dates too.
        reach(name, hasContentDescription("Add") and hasClickAction(), "+ Add")[0].performSemanticsAction(SemanticsActions.OnClick)
        until { compose.onAllNodes(hasTestTag(LIFE_ADD_SHEET_TAG)).fetchSemanticsNodes().isNotEmpty() }
        CarPageRules.ADD_CHOICES.forEach { c -> reach(name, hasText(c.label), "+ Add's ${c.label}") }
        assertTouchTargets(name)
        val tapsBeforeAdd = datesTapped
        compose.onAllNodes(hasText(CarPageRules.ADD_CHOICES.first { it.key == CarPageRules.ADD_DATE }.label))[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        until { datesTapped > tapsBeforeAdd }
        if (datesTapped == tapsBeforeAdd) fail("$name: + Add → A date opened nothing")

        // Fuel (page shape, slice 4): the Fuel card's See all opens its sheet; Change unfolds the four, Diesel is kept.
        reach(name, hasText("${CarPageRules.FUEL_MORE} ›") and hasClickAction(), "the Fuel card's See all")[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        until { compose.onAllNodes(hasTestTag(CAR_FUEL_SHEET_TAG)).fetchSemanticsNodes().isNotEmpty() }
        if (compose.onAllNodes(hasTestTag(CAR_FUEL_SHEET_TAG)).fetchSemanticsNodes().isEmpty()) fail("$name: the Fuel card's See all opened no sheet")
        reach(name, hasContentDescription("Change fuel for ", substring = true) and hasClickAction(), "Change fuel")[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        val diesel = hasText(FuelKind.B7.label) and hasClickAction()
        reach(name, diesel, "Diesel choice")
        assertTouchTargets(name)
        compose.onAllNodes(diesel)[0].performSemanticsAction(SemanticsActions.OnClick)
        until { core.carsView.value.cars.first { it.carId == car }.fuel == FuelKind.B7 }
        if (core.carsView.value.cars.first { it.carId == car }.fuel != FuelKind.B7) fail("$name: picking Diesel didn't keep it")
        assertTouchTargets(name)
        ScreenShots.assertShows(compose, name, CarPageRules.FUEL)
        ScreenShots.assertShows(compose, name, "The Golf")
    }

    private fun shown(m: SemanticsMatcher) = compose.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /** Week 8, A15: words only Car's ⓘ says ([CarPageRules.INFO]). */
    private fun assertNoCarHelp(name: String) {
        listOf("10 minutes before it ends", "when it disconnects", "the spot is cleared", "never synced").forEach { w ->
            if (shown(ScreenShots.plainText(w, substring = true))) fail("$name: \"$w\" is open; it belongs behind the ⓘ")
        }
    }

    /** Exactly [gold] is marked gold (none for null), and each of [inInk] is marked as in ink. + Add has its own tag. */
    private fun assertGold(name: String, gold: SemanticsMatcher?, inInk: List<SemanticsMatcher>) {
        fun marked(on: Boolean) = SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, on)
        fun count(m: SemanticsMatcher) = compose.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().size
        val want = if (gold == null) 0 else 1
        if (count(marked(true)) != want) fail("$name: ${count(marked(true))} gold things, not $want")
        if (gold != null && count(marked(true) and gold) != 1) fail("$name: the gold thing isn't ${gold.description}")
        inInk.forEach { if (count(marked(false) and it) == 0) fail("$name: ${it.description} isn't in ink") }
    }

    /**
     * Works by hand (week 8, A15): the ⓘ opens the whole help and folds it away; a parked car's sheet has Find my car as
     * its one gold thing, in ink once the arrow shows; the Fuel sheet's is Allow; a car's Bluetooth sheet opens on the
     * device, not on paragraphs, with Allow its one gold thing; a timer that can't be read is turned away in amber and
     * stays in the field to fix.
     */
    private fun carHelpByHand() {
        val name = "cover-dark-help"
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        Shadows.shadowOf(context).grantPermissions(android.Manifest.permission.BLUETOOTH_CONNECT)
        CarBluetooth.store(context, mapOf(CarRules.ENTITY_ID to CarLink(CarRules.ENTITY_ID, "00:11:22:33:44:55", "Golf Audio")))
        shoot(name, Fill.ONE)
        fun snap(shot: String) = compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("car", shot))
        fun tap(what: String, m: SemanticsMatcher) {
            reach(name, m and hasClickAction(), what)[0].performSemanticsAction(SemanticsActions.OnClick)
        }
        fun openSheet(what: String, m: SemanticsMatcher, tag: String) {
            tap(what, m)
            until { shown(hasTestTag(tag)) }
            if (!shown(hasTestTag(tag))) fail("$name: $what opened no sheet")
        }
        fun closeIt(tag: String) = hasText("Close") and hasAnyAncestor(hasTestTag(tag))
        fun closeSheet(tag: String) {
            tap("the sheet's Close", closeIt(tag))
            until { !shown(hasTestTag(tag)) }
        }
        val info = hasContentDescription(LifePageRules.INFO_LABEL)
        val help = ScreenShots.plainText(CarPageRules.INFO)
        tap("the ⓘ", info)
        until { shown(help) }
        if (!shown(help)) fail("$name: the ⓘ didn't open the help")
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertNoLoneWords(compose, name, listOf(CarPageRules.INFO))
        snap(name)
        tap("the ⓘ", info)
        until { !shown(help) }
        assertNoCarHelp(name)

        // A parked car's sheet: Find my car leads; with the arrow open nothing does until he is close.
        openSheet("the parked row", hasText("Level 3", substring = true), CAR_PARKED_SHEET_TAG)
        val find = hasContentDescription("${ParkingRules.FIND}: ", substring = true)
        val photo = hasContentDescription("${ParkingRules.PHOTO}: ", substring = true)
        snap("cover-dark-parked-sheet")
        assertGold("$name, a parked car's sheet", find, inInk = listOf(photo, closeIt(CAR_PARKED_SHEET_TAG)))
        tap("Find my car", find)
        val hide = hasContentDescription("${ParkingRules.HIDE_FIND}: ", substring = true)
        until { shown(hide) && !shown(find) }
        assertGold("$name, the arrow open", null, inInk = listOf(hide))
        tap("Hide the arrow", hide)
        until { shown(find) && !shown(hide) }
        closeSheet(CAR_PARKED_SHEET_TAG)

        // Fuel: Allow leads while there are no prices.
        openSheet("the Fuel card's See all", hasText("${CarPageRules.FUEL_MORE} ›"), CAR_FUEL_SHEET_TAG)
        assertGold("$name, the Fuel sheet", hasContentDescription("Allow: fuel prices"), inInk = listOf(closeIt(CAR_FUEL_SHEET_TAG)))
        closeSheet(CAR_FUEL_SHEET_TAG)

        // Bluetooth: the device first, no paragraphs; Allow leads while the spot can't be saved without a tap.
        openSheet("the car's Bluetooth row", ScreenShots.plainText("Golf Audio", substring = true), CAR_BLUETOOTH_SHEET_TAG)
        snap("cover-dark-bluetooth-sheet")
        assertNoCarHelp("$name, the Bluetooth sheet")
        assertPicksInCard("$name, the Bluetooth sheet")
        if (!shown(ScreenShots.plainText(CarBluetoothRules.TAP_ON))) fail("$name: the Bluetooth sheet doesn't say what happens when the car switches off")
        assertGold("$name, the Bluetooth sheet", hasText(CarBluetoothRules.ALLOW), inInk = listOf(closeIt(CAR_BLUETOOTH_SHEET_TAG)))
        ScreenShots.assertWholeTargets(compose, "$name, the Bluetooth sheet", everyTap = true)
        closeSheet(CAR_BLUETOOTH_SHEET_TAG)

        // + Add → A parking timer: a line it can't read is turned away, and stays in the field.
        openSheet("+ Add", hasContentDescription("Add"), LIFE_ADD_SHEET_TAG)
        tap("A parking timer", hasText(CarPageRules.ADD_CHOICES.first { it.key == CarPageRules.ADD_TIMER }.label))
        // Walk-through 2026-12-20 A6 (g21 9): at 17:15 the field's example is a time still to come, not "until 15:30".
        val hint = ParkingTimerRules.hint(17 * 60 + 15)
        if (hint != "Paid until 19:30, or 2 h") fail("$name: the timer's example at 17:15 reads \"$hint\"")
        if (shown(hasContentDescription(ParkingTimerRules.HINT))) fail("$name: the timer's example is a time already gone today")
        val field = hasContentDescription(hint) and hasSetTextAction()
        until { shown(field) }
        reach(name, field, "the timer's field")[0].performTextInput("soon")
        until { false }
        compose.onAllNodes(field)[0].performImeAction()
        val refusal = ScreenShots.plainText(ParkingTimerRules.NOT_READ) and hasAnyAncestor(hasTestTag(LIFE_ADD_SHEET_TAG))
        until { shown(refusal) }
        if (!shown(refusal)) fail("$name: a timer with no time wasn't turned away")
        if (!shown(hasText("soon") and hasSetTextAction())) fail("$name: the refused line left the field; it stays to fix")
        // Week 10 A8 (g24 1, 4): the refusal names no time of its own (none gone by 17:15) and doesn't say the example again.
        if (Regex("\\d[.:]\\d\\d|\\dpm").containsMatchIn(ParkingTimerRules.NOT_READ) || hint in ParkingTimerRules.NOT_READ) {
            fail("$name: the refusal reads \"${ParkingTimerRules.NOT_READ}\"")
        }
        snap("cover-dark-add-refused")
        assertNoCarHelp("$name, + Add's sheet")
        assertGold("$name, + Add's sheet", null, inInk = listOf(closeIt(LIFE_ADD_SHEET_TAG)))
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun carHelp() { carHelpByHand() }
    @Test @Config(qualifiers = ScreenShots.COVER) fun carCoverEmpty() { shoot("cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun carCoverOne() {
        val core = shoot("cover-dark-one", Fill.ONE)
        // Walk-through A14: 25 min ago and the 2-hour ticket's time left agree to the minute.
        val line = core.parkingTimersView.value.rows.firstOrNull()?.line ?: fail("no timer row")
        if (!line.endsWith("1 h 35 left")) fail("ticket line reads \"$line\", not 1 h 35 left")
        // Walk-through 2026-11-15 A13: today is Wed 21 Oct as on every other screen, so the MOT 22 days on is in
        // November and no line names a later month (the real date put it in December).
        if (NOW / 86_400_000L != 20_747L) fail("the shots' today isn't Wed 21 Oct 2026")
        val later = ScreenShots.texts(compose).filter { t -> listOf(" Dec", " Jan", " Feb").any { it in t } }
        if (later.isNotEmpty()) fail("cover-dark-one names a month after November: $later")
    }
    @Test @Config(qualifiers = ScreenShots.COVER) fun carCoverMany() { shoot("cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun carCoverManyLight() { shoot("cover-light-many", Fill.MANY, ThemeChoice.LIGHT) }
    // carByHand hung once (CI run 1465's re-run logged "CarScreensTest > carByHand STARTED" and nothing more until the
    // 40-minute limit). Back on 2026-10-30 under HangWatch, scrolling only the pane's list: a hang now fails within
    // minutes with every thread's stack in the log, so it can be found.
    @Test @Config(qualifiers = ScreenShots.COVER) fun carCoverByHand() {
        carByHand(shoot("cover-dark-by-hand", Fill.ONE))
        // Found and fixing week 10, A2 (g24 12): the hand left the list part-scrolled, so the shot cut Close at the top.
        // The page is shot from its top, as he opens it.
        compose.onNodeWithTag(CAR_LIST_TAG).performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, -100_000f) }
        compose.mainClock.advanceTimeBy(1_000)
        // Walk-through A15: the by-hand shot is the screen after the hand's work, not the One shot again.
        ScreenShots.reshootAfterHand(compose, "car", "cover-dark-by-hand")
        val list = compose.onNodeWithTag(CAR_LIST_TAG).fetchSemanticsNode().boundsInRoot
        val close = compose.onAllNodes(hasText("Close") and hasAnyAncestor(hasTestTag(CAR_LIST_TAG)), useUnmergedTree = true)
            .fetchSemanticsNodes().firstOrNull()?.boundsInRoot ?: fail("cover-dark-by-hand: no Close at the page's top")
        if (close.top < list.top) fail("cover-dark-by-hand: Close is cut at the top (${close.top} over the list's ${list.top})")
    }
    @Test @Config(qualifiers = ScreenShots.INNER) fun carInnerEmpty() { shoot("inner-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun carInnerMany() { shoot("inner-dark-many", Fill.MANY) }

    /**
     * Found and fixing, week 9, A11 (g21 3): the Bluetooth sheet's choices are one raised card, the linked device
     * ticked and None last inside it, never a lone "None" under the device line.
     */
    private fun assertPicksInCard(name: String) {
        if (!CarBluetoothRules.PICKS_IN_CARD) fail("$name: the Bluetooth choices aren't kept in a card")
        val card = compose.onAllNodes(hasTestTag(CAR_BLUETOOTH_PICKS_TAG), useUnmergedTree = true).fetchSemanticsNodes()
            .singleOrNull()?.boundsInRoot ?: fail("$name: no card of Bluetooth choices")
        val inside = { label: String ->
            val nodes = compose.onAllNodes(hasText(label) and hasAnyAncestor(hasTestTag(CAR_BLUETOOTH_SHEET_TAG)), useUnmergedTree = true)
                .fetchSemanticsNodes()
            if (nodes.none { n ->
                    val b = n.boundsInRoot
                    b.left >= card.left - 1f && b.right <= card.right + 1f && b.top >= card.top - 1f && b.bottom <= card.bottom + 1f
                }) fail("$name: \"$label\" isn't inside the card of choices $card")
            nodes.size
        }
        if (inside(CarBluetoothRules.NONE) != 1) fail("$name: \"${CarBluetoothRules.NONE}\" shows more than once")
        inside("Golf Audio")
    }
}
