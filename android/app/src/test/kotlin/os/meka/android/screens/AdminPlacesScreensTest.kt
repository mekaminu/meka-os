package os.meka.android.screens

import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import os.meka.android.ask.APPOINTMENTS_LIST_TAG
import os.meka.android.ask.APPOINTMENTS_ROW_SHEET_TAG
import os.meka.android.ask.AppointmentsPane
import os.meka.android.ask.KIDS_LIST_TAG
import os.meka.android.ask.KIDS_SIZE_FIELD_TAG
import os.meka.android.ask.KIDS_ROW_SHEET_TAG
import os.meka.android.ask.KIDS_CHORES_CARD_TAG
import os.meka.android.ask.KidsPane
import os.meka.android.ask.LIFE_ADD_SHEET_TAG
import os.meka.android.ask.SCHOOL_COUNCIL_SHEET_TAG
import os.meka.android.ask.SCHOOL_LIST_TAG
import os.meka.android.ask.SCHOOL_ROW_SHEET_TAG
import os.meka.android.ask.SchoolPane
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.core.domain.DateGlue
import os.meka.core.domain.LifePageRules
import os.meka.core.domain.AppointmentRules
import os.meka.core.domain.AppointmentsPageRules
import os.meka.core.domain.BoardFeedRules
import os.meka.core.domain.KidChoreRules
import os.meka.core.domain.KidFeeRow
import os.meka.core.domain.KidSize
import os.meka.core.domain.KidsGold
import os.meka.core.domain.KidsPageRules
import os.meka.core.domain.KidsRules
import os.meka.core.domain.SchoolPageGold
import os.meka.core.domain.SchoolPageRules
import os.meka.core.domain.SchoolRules
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore
import kotlin.random.Random
import kotlin.test.fail

/**
 * The quality gate, slice 16 (build plan: "the rest of Ask's places"): the family-admin places, Appointments, Kids
 * and School, each on the Fold's cover and inner screens with nothing in, one thing and a full set, Dark (and the
 * full set in Light). Saved under `appointments/`, `kids/` and `school/` (the `fold-screens` artifact, then the
 * `screens` branch's docs/screens/fold/…) and read for nonsense, cut lines and words broken in two; each pane's
 * summary line must be the one the core says. Appointments' rows must read whole (their first finding: on the cover
 * screen "Every 6 months · last went Sat 12 Apr" was cut to one line). Invented data only (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class AdminPlacesScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London

    private fun core(): MekaCore = MekaCore(
        householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
        secureRandom = Random(31), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    private companion object { const val SETTLE_MS = 3_000L }

    private enum class Place(val area: String, val title: String, val listTag: String) {
        APPOINTMENTS("appointments", "Appointments", APPOINTMENTS_LIST_TAG), KIDS("kids", KidsRules.TITLE, KIDS_LIST_TAG),
        SCHOOL("school", "School", SCHOOL_LIST_TAG),
    }

    private enum class Fill { EMPTY, ONE, MANY }

    private suspend fun children(core: MekaCore, fill: Fill) {
        core.addAboutYouChild("Alex, U7, Oakfield School")
        if (fill == Fill.MANY) core.addAboutYouChild("Sam, U10, Oakfield School")
    }

    private suspend fun fill(core: MekaCore, place: Place, fill: Fill) {
        if (fill == Fill.EMPTY) return
        when (place) {
            Place.APPOINTMENTS -> {
                check(!core.typeAppointment("Dentist every 6 months, last 12 Apr").refused)
                if (fill == Fill.MANY) {
                    check(!core.typeAppointment("Haircut every 6 weeks, last 26 Sep").refused)
                    check(!core.typeAppointment("Optician every 2 years, last March 2025").refused)
                    check(!core.typeAppointment("Hygienist every 6 months, booked Tue 3 Nov 9:30").refused)
                    check(!core.typeAppointment("Orthodontist check for the brace and retainer every 6 weeks, last 30 Sep").refused)
                }
            }
            Place.KIDS -> {
                children(core, fill)
                check(!core.setKidSize("Alex", "shoes", "13").refused)
                if (fill == Fill.MANY) {
                    check(!core.setKidSize("Alex", "tops", "6-7").refused)
                    check(!core.setKidSize("Sam", "shoes", "2").refused)
                    check(!core.addKidFee("Alex", "Football £35 monthly from 1 Nov").refused)
                    check(!core.addKidFee("Sam", "Swimming £60 on the 14th every month").refused)
                    check(!core.setKidPocketMoney("Sam", "£5").refused)
                    check(!core.addKidChore("Sam", "Tidy room £1").refused)
                    // A12: the same half term School has, so Kids' next 7 days isn't "Nothing" the week before it.
                    check(core.addSchool("Half term 26–30 Oct") != null)
                }
            }
            Place.SCHOOL -> {
                children(core, fill)
                // A12: the INSET day is the Monday back, not inside half term.
                check(core.addSchool("INSET 2 Nov") != null)
                if (fill == Fill.MANY) {
                    check(core.addSchool("Half term 26–30 Oct") != null)
                    // Walk-through 2026-11-22, A7: the same leave Annual leave's shots book, so both pages agree.
                    check(core.addLeave("27–30 Oct")?.refused == false)
                    check(core.addSchool("Alex PE Tue") != null)
                    check(core.addSchool("Sam's trip to the science museum with a packed lunch 20 Nov") != null)
                    check(core.addSchool("Trip payment by 14 Nov") != null)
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
                        Place.APPOINTMENTS -> AppointmentsPane(core, onClose = {})
                        Place.KIDS -> KidsPane(core, onClose = {}, onAboutYou = {})
                        Place.SCHOOL -> SchoolPane(core, onClose = {})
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
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertShows(compose, name, place.title)
        // Walk-through 2026-12-01 A21: every pill, row, link and glyph on screen takes a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        when (place) {
            Place.APPOINTMENTS -> {
                val v = core.appointmentsView.value
                // Slice 16's findings: "last went 1 / Mar 2025" and "was due Mon / 12 Oct" never split.
                ScreenShots.assertDatesWhole(compose, name)
                if (fill == Fill.EMPTY && v.summary != AppointmentRules.EMPTY_SUMMARY) fail("$name: \"${v.summary}\" with nothing in")
                // Walk-through 2026-12-20 A9 (g21 15): with tiles drawn they count; the summary no longer repeats them.
                if (fill != Fill.EMPTY && ScreenShots.texts(compose).any { DateGlue.plain(it) == v.summary }) {
                    fail("$name: \"${v.summary}\" under the title repeats the tiles")
                }
                // An overdue row says by how much (g21 15): never a bare "Overdue".
                core.appointmentsPage(v).cards.flatMap { it.rows }.firstOrNull { it.whenText == AppointmentsPageRules.OVERDUE }?.let {
                    fail("$name: ${it.name} says a bare \"${AppointmentsPageRules.OVERDUE}\"")
                }
                // The walk-through 2026-11-08 A8: never "all in hand" over a lit row (due, or asking when he last went).
                if (v.summary.endsWith("all in hand") && v.rows.any { it.lit }) fail("$name: \"${v.summary}\" over a row that needs him")
                if (fill == Fill.MANY && v.rows.size != 5) fail("$name: ${v.rows.size} rows for five")
                // The page shape (slice 10): the three numbers, and To book's first row (or its empty line).
                val page = core.appointmentsPage(v)
                if (page.tiles.size != (if (fill == Fill.EMPTY) 0 else 3)) fail("$name: ${page.tiles.size} number tiles")
                // Walk-through 2026-12-06 A9: the first number counts the "Next 7 days" card under it, never "this week".
                page.tiles.firstOrNull()?.let { t ->
                    if (t.label.contains("this week")) fail("$name: \"${t.number} ${t.label}\" over the Next 7 days card")
                    if (fill != Fill.EMPTY) ScreenShots.assertShows(compose, name, t.label)
                }
                ScreenShots.assertLifePageWraps(compose, name, page)
                page.tiles.forEach { ScreenShots.assertShows(compose, name, it.number) }
                if (page.tiles.isNotEmpty()) assertToBookTileAgrees(name, page)
                page.cards.firstOrNull()?.rows?.firstOrNull()?.let { ScreenShots.assertShows(compose, name, it.name) }
                ScreenShots.assertReadable(compose, name, page.cards.flatMap { c -> c.rows.flatMap { listOf(it.name, it.line) } }, mustShow = false)
                if (fill == Fill.EMPTY) {
                    // Walk-through 2026-11-22 A15: said once, with one button; no "None" tiles, no To book card naming
                    // "+ Add", no typed-line note repeating how to start.
                    ScreenShots.assertShows(compose, name, AppointmentsPageRules.ADD_FIRST)
                    val drawn = ScreenShots.texts(compose).map { DateGlue.plain(it) }
                    listOf("+ Add the dentist", "add the ones you keep up with", "kept up with", "due to book", "When you've booked one", AppointmentsPageRules.TO_BOOK).forEach { w ->
                        if (drawn.any { it == w || (w.length > 10 && it.contains(w)) }) fail("$name: \"$w\" on a blank Appointments page, beside \"${AppointmentsPageRules.EMPTY_SUMMARY}\"")
                    }
                    val said = drawn.count { it.contains("No appointments yet") }
                    if (said != 1) fail("$name: \"No appointments yet\" said $said times")
                    if (compose.onAllNodes(androidx.compose.ui.test.hasTestTag(os.meka.android.ask.LIFE_TILE_TAG), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
                        fail("$name: number tiles on a blank Appointments page")
                    }
                    if (compose.onAllNodes(androidx.compose.ui.test.hasTestTag(os.meka.android.ask.LIFE_EMPTY_TAG), useUnmergedTree = true).fetchSemanticsNodes().size != 1) {
                        fail("$name: the blank Appointments line isn't in its one raised card")
                    }
                }
            }
            Place.KIDS -> {
                val v = core.kidsView.value
                ScreenShots.assertShows(compose, name, v.summary)
                if (fill == Fill.EMPTY) {
                    if (v.summary != KidsRules.NO_CHILDREN) fail("$name: \"${v.summary}\" with no children")
                    // Walk-through 2026-11-22 A15: said once, with one button; no "None"/"No …" tiles, no card, no
                    // "About you ›" link beside a line that already names it, no size note for children not there.
                    ScreenShots.assertShows(compose, name, KidsPageRules.OPEN_ABOUT_YOU)
                    val drawn = ScreenShots.texts(compose).map { DateGlue.plain(it) }
                    listOf("About you ›", "About you first", "needed this week", "needed in 7 days", "kept yet", "Typing a size").forEach { w ->
                        if (drawn.any { it.contains(w) }) fail("$name: \"$w\" on a blank Kids page, beside \"${KidsRules.NO_CHILDREN}\"")
                    }
                    if (drawn.count { it.contains("No children yet") } != 1) fail("$name: \"No children yet\" said ${drawn.count { it.contains("No children yet") }} times")
                    if (compose.onAllNodes(androidx.compose.ui.test.hasTestTag(os.meka.android.ask.LIFE_TILE_TAG), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
                        fail("$name: number tiles on a blank Kids page")
                    }
                }
                // Week 8, A15: the help is behind the ⓘ, none open on the page; Close is in ink.
                assertNoKidsHelp(name)
                assertKidsGold(name, null, inInk = listOf(hasText("Close")))
                if (fill == Fill.MANY && v.kids.size != 2) fail("$name: ${v.kids.size} cards for two children")
                if (fill == Fill.MANY && v.week?.isEmpty != false) fail("$name: Kids' week is empty with half term in it (${v.week?.line})")
                // The page shape (slice 15): the three numbers, and the first card's first row (or its empty line).
                val page = core.kidsPage(v)
                if (page.tiles.size != (if (fill == Fill.EMPTY) 0 else 3)) fail("$name: ${page.tiles.size} number tiles")
                ScreenShots.assertLifePageWraps(compose, name, page)
                page.tiles.forEach { ScreenShots.assertShows(compose, name, it.number) }
                page.cards.firstOrNull()?.rows?.firstOrNull()?.let { ScreenShots.assertShows(compose, name, it.name) }
                ScreenShots.assertReadable(compose, name, page.cards.flatMap { c -> c.rows.flatMap { listOf(it.name, it.line) } }, mustShow = false)
                // Walk-through 2026-11-02 A12: an empty field's hint says "e.g.", and a child with only some sizes kept
                // is never "Sizes checked" as though all were.
                v.kids.forEach { k ->
                    k.sizes.filter { it.value == null }.forEach { r -> if (!r.placeholder.startsWith("e.g. ")) fail("$name: ${r.label}'s hint \"${r.placeholder}\" reads as a size") }
                    val kept = k.sizes.count { it.value != null }
                    if (kept in 1 until k.sizes.size && k.checkedLine.startsWith("Sizes checked")) fail("$name: ${k.name} has $kept of ${k.sizes.size} sizes but says \"${k.checkedLine}\"")
                }
            }
            Place.SCHOOL -> {
                val v = core.schoolView.value
                ScreenShots.assertReadable(compose, name, emptyList(), mustShow = false)
                ScreenShots.assertShows(compose, name, v.summary)
                if (fill == Fill.EMPTY && v.summary != SchoolRules.EMPTY_LINE) fail("$name: \"${v.summary}\" with nothing entered")
                if (fill != Fill.EMPTY && v.isEmpty) fail("$name: nothing kept from what was typed")
                // The page shape (slice 14): the three numbers, and Days off's first row (a blank page has neither).
                val page = core.schoolPage(v)
                if (page.tiles.size != (if (fill == Fill.EMPTY) 0 else 3)) fail("$name: ${page.tiles.size} number tiles")
                // A7: half term's Mon 26 Oct (Tue–Fri are booked leave) and the INSET day the Monday back.
                if (fill == Fill.MANY && page.tiles[1].number != "2") fail("$name: \"${page.tiles[1].number} ${page.tiles[1].label}\", not the 2 days Annual leave leaves open")
                ScreenShots.assertLifePageWraps(compose, name, page)
                page.tiles.forEach { ScreenShots.assertShows(compose, name, it.number) }
                page.cards.firstOrNull()?.rows?.firstOrNull()?.let { ScreenShots.assertShows(compose, name, it.name) }
                // Walk-through 2026-12-06, A9: the half term's row says why only Mon 26 is left to cover.
                if (fill == Fill.MANY) {
                    val half = page.cards.first().rows.firstOrNull { it.name == "Half term" } ?: fail("$name: no half term row")
                    if ("leave booked" !in half.line) fail("$name: half term reads \"${half.line}\" beside ${page.tiles[1].number} office days, not why")
                    ScreenShots.assertShows(compose, name, half.line)
                }
                ScreenShots.assertReadable(compose, name, page.cards.flatMap { c -> c.rows.flatMap { listOf(it.name, it.line) } }, mustShow = false)
                // Week 10 A10 (g21 7): "None · weekly yet" over an empty Every week card; a tile that says none has no
                // empty card under it.
                // The Dates card stays while the middle number counts office days to cover: then no tile says "no dates".
                val datesSaid = v.toCover == 0
                page.cards.filter { it.rows.isEmpty() && it.key != SchoolPageRules.COUNCIL && (it.key != SchoolPageRules.DATES || datesSaid) }
                    .forEach { fail("$name: the ${it.title} card is empty under its tile") }
                ScreenShots.texts(compose).map { DateGlue.plain(it) }.let { drawn ->
                    listOfNotNull(SchoolPageRules.WEEKLY_EMPTY, SchoolPageRules.DATES_EMPTY.takeIf { datesSaid }, SchoolPageRules.OFF_EMPTY).forEach { w ->
                        if (drawn.any { it.contains(w) }) fail("$name: \"$w\" under a tile that says it already")
                    }
                }
                if (fill == Fill.EMPTY) {
                    // Week 8 A12: said once, in one raised card with its one button; no "No …" tiles, no card saying "None coming up".
                    ScreenShots.assertShows(compose, name, SchoolPageRules.ADD_FIRST)
                    val drawn = ScreenShots.texts(compose).map { DateGlue.plain(it) }
                    listOf("coming up", "school dates ahead", "weekly yet", "+ Add", "Every week").forEach { w ->
                        if (drawn.any { it.contains(w) }) fail("$name: \"$w\" on a blank School page")
                    }
                    if (compose.onAllNodes(androidx.compose.ui.test.hasTestTag(os.meka.android.ask.LIFE_EMPTY_TAG), useUnmergedTree = true).fetchSemanticsNodes().size != 1) {
                        fail("$name: the blank School line isn't in its one raised card")
                    }
                }
                // Slice 16's findings: with no council to offer, the council card never asks him to pick one.
                v.terms?.takeIf { it.choices.isEmpty() && it.refresh == null && it.filled == null }?.let { t ->
                    if ("Pick" in t.line) fail("$name: \"${t.line}\" asks him to pick a council with none to pick")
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
        // kidsByHand flaked once on CI (run 43711575516: "performMeasureAndLayout called during measure layout"): the
        // next read or tap came while a layout pass from the core's latest change was still running; finish it first.
        compose.waitForIdle()
    }

    /** Waits (core thread, looper and frames by turns) until [done] holds, then lets the screen settle for [settle] ms. */
    private fun until(settle: Long = SETTLE_MS, done: () -> Boolean) {
        // 120 short turns (it stops as soon as [done] holds): 40 was too few on a busy CI runner.
        repeat(120) {
            if (done()) return@repeat
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
            compose.waitForIdle()
        }
        turns(settle)
    }

    /**
     * Scrolls the pane's own list (bounded: at most 20 steps of 60 % down, then 40 up, never performScrollToNode with
     * the clock paused) until a node matching [m] is composed, then returns the matches, failing with [what] if none.
     */
    private fun reach(place: Place, name: String, m: SemanticsMatcher, what: String): SemanticsNodeInteractionCollection {
        fun found() = compose.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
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
        // kidsByHand flaked once more on CI (run 43889897164: "LayoutNode should be attached to an owner"): the node
        // found was one an exit animation (a sheet folding, a row going) took off the screen before the tap reached it.
        // Finish the frame first, and if the node found has gone by the tap, find it again once on the settled screen.
        compose.waitForIdle()
        val m = matcher and hasClickAction()
        try {
            val node = reach(place, name, m, "\"$what\" to tap")[0]
            if (ScreenShots.isPillAction(what)) ScreenShots.assertPill(compose, name, what, matcher)
            node.performSemanticsAction(SemanticsActions.OnClick)
        } catch (e: IllegalStateException) {
            if (e.message?.contains("attached to an owner") != true) throw e
            turns(500)
            reach(place, name, m, "\"$what\" to tap")[0].performSemanticsAction(SemanticsActions.OnClick)
        }
    }

    /** Types [text] into the field TalkBack reads as [description] and presses Done on the keyboard. */
    private fun type(place: Place, name: String, description: String, text: String, replace: Boolean = false) {
        val field = hasContentDescription(description) and hasSetTextAction()
        val node = reach(place, name, field, "\"$description\" field")[0]
        if (replace) node.performTextReplacement(text) else node.performTextInput(text)
        turns(500)
        compose.onAllNodes(field)[0].performImeAction()
    }

    private fun shows(m: SemanticsMatcher) = compose.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()

    /**
     * Every button drawn answers a 48 dp touch (Appointments' Went and Remove, School's Remove and Fill in were about
     * 30–36 dp before this check).
     */
    private fun assertTouchTargets(name: String) {
        val tappable = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button) or
            SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)
        val small = compose.onAllNodes(hasClickAction() and tappable)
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
     * Works by hand, Appointments (the page shape, slice 10): every button a 48 dp touch; + Add → A common one adds one
     * in a tap, its row opens its sheet, Went notes a visit today and Remove takes it off again; + Add → Something you
     * keep up with adds one from the field; Physio's sheet takes when he last went. The shot afterwards is Many plus
     * Physio, the overdue Dentist untouched (walk-through 2026-12-13 A8).
     */
    private fun appointmentsByHand(core: MekaCore) {
        val name = "appointments-by-hand"
        val p = Place.APPOINTMENTS
        assertTouchTargets(name)
        fun rows() = core.appointmentsView.value.rows
        val sheet = hasAnyAncestor(hasTestTag(APPOINTMENTS_ROW_SHEET_TAG))
        val addSheet = hasAnyAncestor(hasTestTag(LIFE_ADD_SHEET_TAG))
        fun closeSheet() {
            tap(p, name, "the sheet's Close", hasText("Close") and sheet)
            until { !shows(sheet) }
        }
        // Walk-through 2026-12-13 A8: the shot differs from Many only by the one just added, so the overdue Dentist
        // is never tapped: Went and Remove are tried on a common one added for the purpose, which then goes again.
        val dentist = rows().firstOrNull { it.title.startsWith("Dentist") } ?: fail("$name: no dentist")
        val s = core.appointmentsView.value.suggestions.firstOrNull() ?: fail("$name: no common one left to add")
        val before = rows().map { it.id }.toSet()
        tap(p, name, "+ Add", hasContentDescription("Add"))
        until { shows(hasTestTag(LIFE_ADD_SHEET_TAG)) }
        tap(p, name, "A common one", hasText("A common one") and addSheet)
        until { shows(hasContentDescription("Add ${s.title}, ${s.line}")) }
        assertTouchTargets(name)
        tap(p, name, "+ ${s.title}", hasContentDescription("Add ${s.title}, ${s.line}"))
        until { rows().any { it.id !in before } }
        val common = rows().firstOrNull { it.id !in before } ?: fail("$name: + ${s.title} added nothing")
        until { !shows(hasTestTag(LIFE_ADD_SHEET_TAG)) }
        fun cur() = rows().firstOrNull { it.id == common.id }
        tap(p, name, common.title, hasText(common.title) and !sheet)
        val went = hasContentDescription("Went to ${common.title} today") and sheet
        until { shows(went) }
        assertTouchTargets(name)
        tap(p, name, AppointmentRules.WENT_LABEL, went)
        until { cur()?.line != common.line }
        if (cur()?.line == common.line) fail("$name: Went left ${common.title} at \"${common.line}\"")
        tap(p, name, "Remove", hasContentDescription("Remove ${common.title}") and sheet)
        until { cur() == null }
        if (cur() != null) fail("$name: Remove left ${common.title}")
        until { !shows(sheet) }
        tap(p, name, "+ Add", hasContentDescription("Add"))
        until { shows(hasTestTag(LIFE_ADD_SHEET_TAG)) }
        tap(p, name, "Something you keep up with", hasText("Something you keep up with") and addSheet)
        type(p, name, AppointmentRules.HINT, "Physio every 3 months")
        until { rows().any { it.title.startsWith("Physio") } }
        val physio = rows().firstOrNull { it.title.startsWith("Physio") } ?: fail("$name: Done on the field added no appointment")
        until { !shows(hasTestTag(LIFE_ADD_SHEET_TAG)) }
        tap(p, name, physio.title, hasText(physio.title) and !sheet)
        until { shows(hasContentDescription("${AppointmentsPageRules.LAST_WENT} ${physio.title}")) }
        type(p, name, "${AppointmentsPageRules.LAST_WENT} ${physio.title}", "1 Oct")
        until { rows().firstOrNull { it.id == physio.id }?.dueDay != null }
        if (rows().firstOrNull { it.id == physio.id }?.dueDay == null) fail("$name: When did you last go? noted nothing for ${physio.title}")
        closeSheet()
        // Walk-through 2026-11-22 A6: the line under the summary says what was done, never a bare "Next due …".
        val noted = hasText("${physio.title} noted · ", substring = true)
        until { shows(noted) }
        if (!shows(noted)) fail("$name: no \"${physio.title} noted · …\" line after When did you last go?")
        assertTouchTargets(name)
        val dentistNow = rows().firstOrNull { it.id == dentist.id }
        if (dentistNow?.line != dentist.line) fail("$name: the untouched ${dentist.title} reads \"${dentistNow?.line}\", not \"${dentist.line}\"")
        if (rows().map { it.id }.toSet() != before + physio.id) fail("$name: rows other than ${physio.title} changed")
        // Walk-through 2026-11-15 A9: after his taps the first number is still the To book card's count, never "None" over Dentist.
        assertToBookTileAgrees(name, core.appointmentsPage(core.appointmentsView.value))
    }

    /** Appointments' first number counts the To book card's rows (less "Not yet"): "None" only over an empty card. */
    private fun assertToBookTileAgrees(name: String, page: os.meka.core.domain.LifePageView) {
        val card = page.cards.firstOrNull { it.key == AppointmentsPageRules.TO_BOOK } ?: return
        if (card.count > card.rows.size) return
        val toBook = card.rows.count { it.whenText != AppointmentsPageRules.NOT_YET } // put off ones aren't counted
        val want = if (toBook == 0) "None" else "$toBook"
        if (page.tiles.first().number != want) fail("$name: the first number says \"${page.tiles.first().number} ${page.tiles.first().label}\" over To book's $toBook")
    }

    /** Week 8, A15: words only Kids' ⓘ says ([KidsPageRules.INFO]); the feet that used to hold them are gone. */
    private fun assertNoKidsHelp(name: String) {
        listOf("counts as checking", "in Lists → Renewals", "catch up on an earlier one", "never moves money", "never pays", "synced and encrypted", "From School, the club").forEach { w ->
            if (shows(ScreenShots.plainText(w, substring = true))) fail("$name: \"$w\" is open; it belongs behind the ⓘ")
        }
    }

    /** Week 8, A15 ([KidsGold]): [gold] is the one thing that says it's gold (null: nothing does); each of [inInk] says it isn't. */
    private fun assertKidsGold(name: String, gold: SemanticsMatcher?, inInk: List<SemanticsMatcher> = emptyList()) {
        fun marked(on: Boolean) = SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, on)
        fun count(m: SemanticsMatcher) = compose.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().size
        val want = if (gold == null) 0 else 1
        if (count(marked(true)) != want) fail("$name: ${count(marked(true))} gold things, not $want")
        if (gold != null && count(marked(true) and gold) != 1) fail("$name: the gold thing isn't ${gold.description}")
        inInk.forEach { if (count(marked(false) and it) == 0) fail("$name: ${it.description} isn't in ink") }
    }

    /**
     * Works by hand (week 8, A15): the ⓘ opens the whole help and folds it away; Alex's card and a fee's sheet hold none
     * of it, and each has one gold thing at most: nothing waits on Alex's card, so Paid is in ink there; on the fee's own
     * sheet Paid leads; on Sam's chores Paid £… does, his dots in ink.
     */
    private fun kidsHelpByHand() {
        val name = "cover-dark-help"
        val p = Place.KIDS
        val core = shoot(p, name, Fill.MANY)
        val sheet = hasAnyAncestor(hasTestTag(KIDS_ROW_SHEET_TAG))
        val info = hasContentDescription(os.meka.core.domain.LifePageRules.INFO_LABEL)
        val help = ScreenShots.plainText(KidsPageRules.INFO)
        fun closeSheet() {
            tap(p, name, "the sheet's Close", hasText("Close") and sheet)
            until { !shows(hasTestTag(KIDS_ROW_SHEET_TAG)) }
        }
        tap(p, name, "the ⓘ", info)
        until { shows(help) }
        if (!shows(help)) fail("$name: the ⓘ didn't open the help")
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertNoLoneWords(compose, name, listOf(KidsPageRules.INFO))
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path(p.area, name))
        tap(p, name, "the ⓘ", info)
        until { !shows(help) }
        assertNoKidsHelp(name)
        val alex = core.kidsView.value.kids.first { it.name == "Alex" }
        val fee = alex.fees.first()
        if (KidsGold.lead(alex) != null) fail("$name: something waits on Alex's card (${KidsGold.lead(alex)})")
        tap(p, name, "Alex", hasText("Alex") and !sheet)
        until { shows(hasContentDescription("${fee.title} paid")) }
        assertNoKidsHelp(name)
        assertKidsGold("$name, Alex's card", null, inInk = listOf(hasContentDescription("Alex's sizes: ${alex.fitButton}"), hasContentDescription("${fee.title} paid"), hasText("Close") and sheet))
        closeSheet()
        tap(p, name, fee.title, hasText(fee.title) and !sheet)
        until { shows(hasContentDescription("${fee.title} paid")) }
        assertNoKidsHelp(name)
        assertKidsGold("$name, the fee's sheet", hasContentDescription("${fee.title} paid"), inInk = listOf(hasText("Close") and sheet))
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path(p.area, "cover-dark-fee-sheet"))
        // Slice 31: the sheet's heading is the fee's name, said once, and its line wraps at a dot, never inside its date.
        val named = compose.onAllNodes(hasText(fee.title) and sheet, useUnmergedTree = true).fetchSemanticsNodes().size
        if (named != 1) fail("$name, the fee's sheet: \"${fee.title}\" said $named times")
        ScreenShots.assertDatesWhole(compose, "$name, the fee's sheet")
        closeSheet()
        val row = core.kidsPage().cards.first { it.key == KidsPageRules.MONEY }.rows.first { it.name == "Sam" }
        tap(p, name, "Sam's chores", hasText("Sam") and ScreenShots.laidText(row.line) and !sheet)
        val chore = core.kidsView.value.kids.first { it.name == "Sam" }.money.chores.first()
        val today = chore.days.first { it.today }
        until { shows(hasContentDescription("${chore.title}, ${today.spoken}")) }
        tap(p, name, today.letter, hasContentDescription("${chore.title}, ${today.spoken}"))
        until { core.kidsView.value.kids.first { it.name == "Sam" }.money.chores.first().days.first { it.today }.done }
        val pay = core.kidsView.value.kids.first { it.name == "Sam" }.money.payLabel ?: fail("$name: nothing to mark paid for Sam")
        // The core has the tick before the sheet is drawn again: wait for the new amount, or the old one is still up.
        until { shows(hasContentDescription("$pay to Sam for this week")) }
        assertNoKidsHelp(name)
        assertKidsGold("$name, Sam's chores", hasContentDescription("$pay to Sam for this week"), inInk = listOf(hasTestTag("kid-chore-dot"), hasText("Close") and sheet))
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path(p.area, "cover-dark-chores-sheet"))
        // Slice 31: the week's sum wraps at a dot, so "1 chore done" stays whole.
        ScreenShots.assertNumbersWhole(compose, "$name, Sam's chores")
        val samMoney = core.kidsView.value.kids.first { it.name == "Sam" }.money
        samMoney.weekShownLine?.let { week -> if (!shows(ScreenShots.laidText(week))) fail("$name: Sam's chores don't show \"$week\"") }
        // Found and fixing, week 10, A11 (g22 5): the dots say the week's count, so no line says it again ("1 this week",
        // "1 chore done"), and the tick isn't said as a loose "… · done today" under the add field.
        listOf(Regex("""(?<![£.\d])\d+ this week"""), Regex("""\d+ chores? done"""), Regex(""" · done today""")).forEach { said ->
            val n = compose.onAllNodes(SemanticsMatcher("says $said") { node ->
                node.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.any { said.containsMatchIn(it.text) } == true
            }, useUnmergedTree = true).fetchSemanticsNodes().size
            if (n > 0) fail("$name: Sam's chores still say \"$said\" ($n)")
        }
        // Found and fixing, week 9, A11 (g19 9): the chores, the week's sum and Paid sit in one raised card; the field
        // that adds a chore is under it, not in it.
        // Measured by bounds, as Review's section cards are.
        val cards = compose.onAllNodes(hasTestTag(KIDS_CHORES_CARD_TAG), useUnmergedTree = true).fetchSemanticsNodes()
        if (cards.size != 1) fail("$name: Sam's chores aren't in one card (${cards.size})")
        val card = cards.single().boundsInRoot
        fun within(what: String, m: SemanticsMatcher) {
            val b = compose.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot ?: fail("$name: no $what")
            if (b.left < card.left - 1 || b.right > card.right + 1 || b.top < card.top - 1 || b.bottom > card.bottom + 1) fail("$name: $what sits outside the chores card ($b, card $card)")
        }
        // The ticked dot is said anew ("…, done"), so it is read again from the core.
        val ticked = core.kidsView.value.kids.first { it.name == "Sam" }.money.chores.first().days.first { it.today }
        within("chore dot", hasContentDescription("${chore.title}, ${ticked.spoken}"))
        within("Paid", hasContentDescription("$pay to Sam for this week"))
        val field = compose.onAllNodes(hasContentDescription(KidChoreRules.CHORE_HINT), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot
            ?: fail("$name: no add-a-chore field")
        if (field.top < card.bottom - 1) fail("$name: the add-a-chore field isn't under the chores card ($field, card $card)")
    }

    /**
     * Works by hand, Kids (the page shape, slice 15): every button a 48 dp touch; Alex's row opens his card: All still
     * fit says so, Clear takes a size off and Undo puts it back, a size field keeps what's typed (and slice 16's finding:
     * each size field's hint fits its pill on one line); a fee's row opens its sheet: Paid moves it on and Undo back;
     * + Add → A club fee adds one ("Alex: …"), and with two children a line that doesn't say whose is turned away; Remove
     * takes off a fee added by mistake (week 6 A12: never one the page started with); Sam's chores row opens his chores and pocket money: a day dot ticks (drawn 36 dp, round), Paid
     * notes the week and Undo takes it back, Remove and Undo, the chore field adds one, the pocket money field keeps a
     * new amount.
     * Walk-through week 9, A6 (g19 8): the one shot after the hand carried Alex's shoes, Tennis, Sam's ticked chore, Feed
     * the cat and £5 going to £6 a week at once, so the £6 read as a change nothing on screen had made. Now one change a
     * shot, each read off the page's rows: `cover-dark-kids-by-hand` (Alex's shoes alone, then put back),
     * `cover-dark-kids-by-hand-fee` (Tennis added alone, then removed), `cover-dark-kids-by-hand-chore` (today's tick on
     * Sam's chore alone, then unticked; Feed the cat is added and removed with no shot) and `cover-dark-kids-by-hand-pocket`
     * (Sam's pocket money £5 → £6 alone). Each fails if the page carries any other change.
     */
    private fun kidsByHand(core: MekaCore) {
        val name = "kids-by-hand"
        val p = Place.KIDS
        assertTouchTargets(name)
        fun kid(n: String) = core.kidsView.value.kids.firstOrNull { it.name == n } ?: fail("$name: no card for $n")
        val undo = hasText("Undo") and hasClickAction()
        val sheet = hasAnyAncestor(hasTestTag(KIDS_ROW_SHEET_TAG))
        val addSheet = hasAnyAncestor(hasTestTag(LIFE_ADD_SHEET_TAG))
        fun closeSheet() {
            tap(p, name, "the sheet's Close", hasText("Close") and sheet)
            until { !shows(hasTestTag(KIDS_ROW_SHEET_TAG)) }
        }
        // What the page's cards show, row by row, so each shot can be checked to differ by its one change only.
        fun seen() = core.kidsPage().cards.flatMap { it.rows }.associate { it.key to listOf(it.name, it.line, it.whenText) }
        val opening = seen()
        fun assertOnly(what: String, ok: (key: String, row: List<String>) -> Boolean) {
            val now = seen()
            val gone = opening.keys - now.keys
            if (gone.isNotEmpty()) fail("$name, $what: the page lost $gone")
            val diff = now.filter { (k, r) -> opening[k] != r }
            if (diff.isEmpty()) fail("$name, $what: the page shows no change")
            diff.forEach { (k, r) -> if (!ok(k, r)) fail("$name, $what: the shot also carries $k: ${opening[k]} → $r") }
        }
        fun assertBack(what: String) {
            until { seen() == opening }
            if (seen() != opening) fail("$name: the page isn't back to how it opened after $what: ${seen().filter { (k, r) -> opening[k] != r }}")
        }
        // Alex's card.
        tap(p, name, "Alex", hasText("Alex") and !sheet)
        val fitSays = kid("Alex").fitButton
        until { shows(hasContentDescription("Alex's sizes: $fitSays")) }
        assertTouchTargets(name)
        ScreenShots.assertEachOneLine(compose, name, KidSize.entries.map { "e.g. ${it.hint}" }.toSet())
        // Walk-through 2026-11-08 A15: with only some sizes kept the button says so, and every size field is one width
        // (a filled one keeps Clear in a place every row has).
        if (kid("Alex").sizes.any { it.value == null } && fitSays == KidsRules.ALL_FIT) fail("$name: All still fit with sizes not kept")
        val widths = kid("Alex").sizes.map { r ->
            compose.onNode(hasTestTag("$KIDS_SIZE_FIELD_TAG:${r.size}"), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.width
        }
        if (widths.maxOrNull()!! - widths.minOrNull()!! > 1f) fail("$name: Alex's size fields differ in width: $widths")
        tap(p, name, fitSays, hasContentDescription("Alex's sizes: $fitSays"))
        val fit = hasText(KidsRules.fitLine("Alex"))
        until { shows(fit) }
        if (!shows(fit)) fail("$name: All still fit didn't say so")
        val shoes = kid("Alex").sizes.firstOrNull { it.value == "13" } ?: fail("$name: Alex's size 13 isn't kept")
        fun shoesNow() = kid("Alex").sizes.first { it.size == shoes.size }.value
        tap(p, name, "Clear", hasContentDescription("Clear Alex's ${shoes.label.lowercase()} size"))
        until { shoesNow() == null }
        if (shoesNow() != null) fail("$name: Clear left Alex's ${shoes.label} at ${shoesNow()}")
        tap(p, name, "Undo", undo and sheet)
        until { shoesNow() == "13" }
        if (shoesNow() != "13") fail("$name: Undo didn't put Alex's ${shoes.label} back (${shoesNow()})")
        // Week 6 A12: the field test edits a size Alex already has (his shoes go up to a 1) rather than filling an empty
        // one, so his row on the page still names the sizes it started with; a third size pushed "Tops 6–7" off its end.
        val keptBefore = kid("Alex").sizes.count { it.value != null }
        val shoeField = "Alex's ${shoes.label.lowercase()} size, for example ${shoes.hint}"
        type(p, name, shoeField, "1", replace = true)
        until { shoesNow() == "1" }
        if (shoesNow() != "1") fail("$name: Done on Alex's ${shoes.label} field kept ${shoesNow()}")
        if (kid("Alex").sizes.count { it.value != null } != keptBefore) fail("$name: editing a size changed how many Alex has kept")
        closeSheet()
        // Shot 1: Alex's shoes alone.
        assertOnly("the sizes shot") { k, _ -> k == KidsPageRules.kidKey("Alex") }
        ScreenShots.reshootAfterHand(compose, p.area, "cover-dark-kids-by-hand")
        // His shoes go back to 13, so the next shot is the fee alone.
        tap(p, name, "Alex", hasText("Alex") and !sheet)
        until { shows(hasContentDescription("Alex's sizes: ${kid("Alex").fitButton}")) }
        type(p, name, shoeField, "13", replace = true)
        until { shoesNow() == "13" }
        closeSheet()
        assertBack("Alex's shoes went back to 13")
        // A club fee's sheet.
        val fee = kid("Alex").fees.firstOrNull() ?: fail("$name: no fee for Alex")
        fun feeNow() = kid("Alex").fees.firstOrNull { it.id == fee.id }
        tap(p, name, fee.title, hasText(fee.title) and !sheet)
        until { shows(hasContentDescription("${fee.title} paid")) }
        assertTouchTargets(name)
        tap(p, name, "Paid", hasContentDescription("${fee.title} paid") and sheet)
        until { feeNow()?.dueDay != fee.dueDay }
        if (feeNow()?.dueDay == fee.dueDay) fail("$name: Paid didn't move ${fee.title} on")
        tap(p, name, "Undo", undo and sheet)
        until { feeNow()?.dueDay == fee.dueDay }
        if (feeNow()?.dueDay != fee.dueDay) fail("$name: Undo didn't put ${fee.title} back")
        closeSheet()
        // + Add → A club fee: whose it is first; without it, with two children, it's turned away.
        fun fees() = core.kidsView.value.kids.sumOf { it.fees.size }
        val feesBefore = fees()
        val choice = KidsPageRules.ADD_FEE
        val label = KidsPageRules.ADD_CHOICES.first { it.key == choice }.label
        tap(p, name, "+ Add", hasContentDescription("Add"))
        until { shows(hasTestTag(LIFE_ADD_SHEET_TAG)) }
        tap(p, name, label, hasText(label) and addSheet)
        until { shows(hasContentDescription(KidsPageRules.spokenHint(choice)) and hasSetTextAction()) }
        type(p, name, KidsPageRules.spokenHint(choice), "Tennis £20 monthly from 5 Nov")
        val whose = hasText(KidsPageRules.whoseFirst(core.kidsView.value.kids.map { it.name }))
        until { shows(whose) }
        if (!shows(whose) || fees() != feesBefore) fail("$name: a fee that doesn't say whose wasn't turned away")
        type(p, name, KidsPageRules.spokenHint(choice), "Alex: Tennis £20 monthly from 5 Nov", replace = true)
        until { fees() > feesBefore }
        if (fees() <= feesBefore) fail("$name: + Add → $label added nothing")
        until { !shows(hasTestTag(LIFE_ADD_SHEET_TAG)) }
        // Week 6 A12: Remove is tried on a fee the hand added by mistake, not on Football.
        val feesKept = core.kidsView.value.kids.flatMap { k -> k.fees.map { it.id } }.toSet()
        tap(p, name, "+ Add", hasContentDescription("Add"))
        until { shows(hasTestTag(LIFE_ADD_SHEET_TAG)) }
        tap(p, name, label, hasText(label) and addSheet)
        until { shows(hasContentDescription(KidsPageRules.spokenHint(choice)) and hasSetTextAction()) }
        type(p, name, KidsPageRules.spokenHint(choice), "Alex: Judo £12 monthly from 12 Nov")
        until { kid("Alex").fees.any { it.title.contains("Judo") } }
        val judo = kid("Alex").fees.firstOrNull { it.title.contains("Judo") } ?: fail("$name: + Add → $label added no Judo")
        until { !shows(hasTestTag(LIFE_ADD_SHEET_TAG)) }
        fun removeFee(f: KidFeeRow) {
            tap(p, name, f.title, hasText(f.title) and !sheet)
            until { shows(hasContentDescription("Remove ${f.title}") and sheet) }
            tap(p, name, "Remove", hasContentDescription("Remove ${f.title}") and sheet)
            until { kid("Alex").fees.none { it.id == f.id } }
            if (kid("Alex").fees.any { it.id == f.id }) fail("$name: Remove left ${f.title}")
            closeSheet()
        }
        removeFee(judo)
        val feesLost = feesKept - core.kidsView.value.kids.flatMap { k -> k.fees.map { it.id } }.toSet()
        if (feesLost.isNotEmpty() || feeNow() == null) fail("$name: the hand took off a fee the page started with; the shot would read as a swap")
        // Shot 2: Tennis added alone (its row, and any line naming it).
        val tennis = kid("Alex").fees.firstOrNull { it.title.contains("Tennis") } ?: fail("$name: no Tennis on Alex's card")
        assertOnly("the fee shot") { k, r -> k !in opening && r.any { it.contains("Tennis") } }
        ScreenShots.reshootAfterHand(compose, p.area, "cover-dark-kids-by-hand-fee")
        // Tennis comes off again, so the next shot is Sam's chore alone.
        removeFee(tennis)
        assertBack("Tennis was removed")
        // Sam's chores and pocket money.
        fun openSam() {
            val moneyRow = core.kidsPage().cards.first { it.key == KidsPageRules.MONEY }.rows.firstOrNull { it.name == "Sam" }
                ?: fail("$name: no chores row for Sam")
            tap(p, name, "Sam's chores", hasText("Sam") and ScreenShots.laidText(moneyRow.line) and !sheet)
        }
        openSam()
        val chore = kid("Sam").money.chores.firstOrNull() ?: fail("$name: no chore for Sam")
        fun choreNow() = kid("Sam").money.chores.firstOrNull { it.id == chore.id }
        fun todayNow() = choreNow()?.days?.firstOrNull { it.today } ?: fail("$name: no today dot on ${chore.title}")
        val today = todayNow()
        until { shows(hasContentDescription("${chore.title}, ${today.spoken}")) }
        assertTouchTargets(name)
        // Walk-through 2026-11-08 A13: a chore's day dots are drawn 36 dp on the cover (they were 32), round.
        val d = compose.density.density
        val dots = compose.onAllNodes(hasTestTag("kid-chore-dot"), useUnmergedTree = true).fetchSemanticsNodes()
        if (dots.isEmpty()) fail("$name: no chore day dots on screen")
        dots.forEach { n ->
            val w = n.size.width / d
            val h = n.size.height / d
            if (w < 35.5f || kotlin.math.abs(w - h) > 0.5f) fail("$name: a chore dot is ${w.toInt()} × ${h.toInt()} dp")
        }
        tap(p, name, today.letter, hasContentDescription("${chore.title}, ${today.spoken}"))
        until { todayNow().done }
        if (!todayNow().done) fail("$name: today's dot didn't tick ${chore.title}")
        val pay = kid("Sam").money.payLabel ?: fail("$name: nothing to mark paid for Sam")
        val paidBefore = kid("Sam").money.paidLine
        tap(p, name, pay, hasContentDescription("$pay to Sam for this week"))
        until { kid("Sam").money.paidLine != paidBefore }
        if (kid("Sam").money.paidLine == paidBefore) fail("$name: $pay noted nothing")
        tap(p, name, "Undo", undo and sheet)
        until { kid("Sam").money.paidLine == paidBefore }
        if (kid("Sam").money.paidLine != paidBefore) fail("$name: Undo didn't take back $pay")
        tap(p, name, "Remove", hasContentDescription("Remove ${chore.title}"))
        until { choreNow() == null }
        if (choreNow() != null) fail("$name: Remove left ${chore.title}")
        tap(p, name, "Undo", undo and sheet)
        until { choreNow() != null }
        if (choreNow() == null) fail("$name: Undo didn't bring ${chore.title} back")
        closeSheet()
        // Shot 3: today's tick alone, on Sam's row. Walk-through 2026-11-15 A10: the row adds up to the "to pay" beside
        // it ("£5 + £1 for chores" by "£6 to pay"), never "£5 a week" by "£6 to pay".
        val samMoney = KidsPageRules.moneyKey("Sam")
        assertOnly("the chore shot") { k, _ -> k == samMoney }
        fun assertSamAddsUp(what: String) {
            val m = kid("Sam").money
            val row = core.kidsPage().cards.first { it.key == KidsPageRules.MONEY }.rows.first { it.name == "Sam" }
            if (m.earnedPence > 0 && !row.line.contains("${KidChoreRules.fmt(m.earnedPence)} for chores"))
                fail("$name, $what: Sam's row says \"${row.line}\" beside \"${row.whenText}\"")
            until { shows(ScreenShots.laidText(row.line) and !sheet) }
            if (!shows(ScreenShots.laidText(row.line) and !sheet)) fail("$name, $what: Sam's row doesn't show \"${row.line}\"")
        }
        assertSamAddsUp("the chore shot")
        ScreenShots.reshootAfterHand(compose, p.area, "cover-dark-kids-by-hand-chore")
        // Today's dot unticks; the chore field adds one and Remove takes it off again (one added by mistake), so the last
        // shot is the pocket money alone.
        openSam()
        until { shows(hasContentDescription("${chore.title}, ${todayNow().spoken}")) }
        tap(p, name, today.letter, hasContentDescription("${chore.title}, ${todayNow().spoken}"))
        until { !todayNow().done }
        if (todayNow().done) fail("$name: a second tap on today's dot didn't untick ${chore.title}")
        fun chores() = core.kidsView.value.kids.flatMap { it.money.chores }
        type(p, name, KidChoreRules.CHORE_HINT, "Feed the cat")
        until { chores().any { it.title == "Feed the cat" } }
        val cat = chores().firstOrNull { it.title == "Feed the cat" } ?: fail("$name: Done on the chore field added nothing")
        tap(p, name, "Remove", hasContentDescription("Remove ${cat.title}"))
        until { chores().none { it.id == cat.id } }
        if (chores().any { it.id == cat.id }) fail("$name: Remove left ${cat.title}")
        assertBack("today's dot was unticked and Feed the cat removed")
        // Shot 4: Sam's pocket money £5 → £6 a week, alone.
        val pocket = kid("Sam").money.pocketValue
        type(p, name, KidChoreRules.POCKET_HINT, "£6", replace = true)
        until { kid("Sam").money.pocketValue != pocket }
        if (kid("Sam").money.pocketValue == pocket) fail("$name: the pocket money field kept $pocket")
        closeSheet()
        assertTouchTargets(name)
        assertOnly("the pocket money shot") { k, r -> k == samMoney && r.any { it.contains("£6") } }
        assertSamAddsUp("the pocket money shot")
        ScreenShots.reshootAfterHand(compose, p.area, "cover-dark-kids-by-hand-pocket")
    }

    /**
     * Works by hand, School (the page shape, slice 14): every button a 48 dp touch; a council's row opens the council
     * card, Fill in and Undo; + Add → A day off adds one from the field, its row opens its sheet and Remove takes it off;
     * + Add → Every week adds one from the field; + Add → The school's INSET days adds a day off; a date's sheet unfolds
     * To a day…, a chip makes the task and Undo takes it back. Walk-through 2026-12-06 A12: Remove is tried on a day off
     * the hand added for it, never on what the page started with, so the shot after the hand still has Many's half term
     * beside the new weekly and INSET day, not a swap that matches neither Many nor One. Walk-through 2026-12-13 A8:
     * the INSET day falls on an office day inside the next two weeks, so "office days to cover" goes 2 → 3 with it.
     * Walk-through 2026-12-27 A8 (g21 3): the shot carried the weekly PE as well as the INSET day ("1 → 2 every week"
     * beside one new day off, no line saying so). As Kids and Emergency, one change a shot: the weekly thing has its own
     * shot, `cover-dark-school-by-hand-weekly`, and is taken off again, so `cover-dark-school-by-hand` is the INSET day
     * alone; each is checked to differ from the page as it opened by its one change.
     */
    private fun schoolByHand(core: MekaCore) {
        val name = "school-by-hand"
        val p = Place.SCHOOL
        assertTouchTargets(name)
        fun v() = core.schoolView.value
        val undo = hasText("Undo") and hasClickAction()
        val sheet = hasAnyAncestor(hasTestTag(SCHOOL_ROW_SHEET_TAG))
        val addSheet = hasAnyAncestor(hasTestTag(LIFE_ADD_SHEET_TAG))
        val council = hasAnyAncestor(hasTestTag(SCHOOL_COUNCIL_SHEET_TAG))
        v().terms?.choices?.firstOrNull()?.let { c ->
            tap(p, name, c.name, hasText(c.name) and !council)
            until { shows(hasContentDescription("Fill in ${c.name}'s holidays")) }
            // Week 9, A15 (g19 7): the council card keeps one gold, the first council's Fill in, not one per council.
            val gold = compose.onAllNodes(SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, true) and council, useUnmergedTree = true)
                .fetchSemanticsNodes().size
            val want = v().terms?.let { os.meka.core.domain.SchoolPageGold.councilGold(it) } ?: 0
            if (gold != want || want > 1) fail("$name: the council card draws $gold gold things, not $want (at most one)")
            tap(p, name, "Fill in", hasContentDescription("Fill in ${c.name}'s holidays"))
            until { v().terms?.filled != null }
            if (v().terms?.filled == null) fail("$name: Fill in didn't fill ${c.name}'s holidays")
            tap(p, name, "Undo", undo and council)
            until { v().terms?.filled == null }
            if (v().terms?.filled != null) fail("$name: Undo left ${c.name}'s holidays in")
            tap(p, name, "the council's Close", hasText("Close") and council)
            until { !shows(hasTestTag(SCHOOL_COUNCIL_SHEET_TAG)) }
        }
        // What the page shows, tile by tile, card by card and row by row, so each shot can be checked to differ from the
        // page as it opened by its one change only.
        fun seen(): Map<String, String> = buildMap {
            put("summary", v().summary)
            val page = core.schoolPage(v())
            page.tiles.forEachIndexed { i, t -> put("tile:$i", "${t.number} ${t.label}") }
            page.cards.forEach { c ->
                put("card:${c.key}", "${c.title} · ${c.count} · ${c.more} · ${c.empty}")
                c.rows.forEach { r -> put("${c.key}/${r.key}", "${r.name} · ${r.line} · ${r.whenText}") }
            }
        }
        val opening = seen()
        fun assertOnly(what: String, ok: (key: String) -> Boolean) {
            val now = seen()
            val gone = opening.keys - now.keys
            if (gone.isNotEmpty()) fail("$name, $what: the page lost $gone")
            val diff = now.filter { (k, r) -> opening[k] != r }
            if (diff.isEmpty()) fail("$name, $what: the page shows no change")
            diff.forEach { (k, r) -> if (!ok(k)) fail("$name, $what: the shot also carries $k: ${opening[k]} → $r") }
        }
        fun assertBack(what: String) {
            until { seen() == opening }
            if (seen() != opening) fail("$name: the page isn't back to how it opened after $what: ${seen().filter { (k, r) -> opening[k] != r }}")
        }
        val startedWith = v().off.map { it.id }.toSet()
        if (v().off.none { it.title.startsWith("Half term") }) fail("$name: no half term to start from")
        fun add(choice: String, typed: String, grew: () -> Int) {
            val before = grew()
            tap(p, name, "+ Add", hasContentDescription("Add"))
            until { shows(hasTestTag(LIFE_ADD_SHEET_TAG)) }
            val label = SchoolPageRules.ADD_CHOICES.first { it.key == choice }.label
            tap(p, name, label, hasText(label) and addSheet)
            until { shows(hasContentDescription(SchoolPageRules.spokenHint(choice)) and hasSetTextAction()) }
            type(p, name, SchoolPageRules.spokenHint(choice), typed)
            until { grew() > before }
            if (grew() <= before) fail("$name: + Add → $label added nothing from \"$typed\"")
            until { !shows(hasTestTag(LIFE_ADD_SHEET_TAG)) }
        }
        add(SchoolPageRules.ADD_OFF, "Staff training day 11 Dec") { v().off.size }
        val spare = v().off.firstOrNull { it.id !in startedWith } ?: fail("$name: + Add → A day off added no row to remove")
        tap(p, name, spare.title, hasText(spare.title) and !sheet)
        until { shows(hasContentDescription("Remove ${spare.title}")) }
        assertTouchTargets(name)
        tap(p, name, "Remove", hasContentDescription("Remove ${spare.title}") and sheet)
        until { v().off.none { it.id == spare.id } }
        if (v().off.any { it.id == spare.id }) fail("$name: Remove left ${spare.title}")
        until { !shows(hasTestTag(SCHOOL_ROW_SHEET_TAG)) }
        assertBack("the day off came off again")
        // Shot 1: the weekly thing alone (the Every week card and its tile, 1 → 2 every week).
        val weeklyBefore = v().weekly.map { it.id }.toSet()
        add(SchoolPageRules.ADD_WEEKLY, "Sam PE Thu") { v().weekly.size }
        val weeklyTile = "tile:${core.schoolPage(v()).tiles.lastIndex}"
        assertOnly("the weekly shot") { k -> k == weeklyTile || k == "card:${SchoolPageRules.WEEKLY}" || k.startsWith("${SchoolPageRules.WEEKLY}/") }
        ScreenShots.reshootAfterHand(compose, p.area, "cover-dark-school-by-hand-weekly")
        // It comes off again (straight from the core: "Sam PE Thu" and Many's "Alex PE Tue" can share a row name, and
        // the hand's Remove is tried on the day off above), so the next shot is the INSET day alone.
        val added = v().weekly.filter { it.id !in weeklyBefore }
        if (added.size != 1) fail("$name: + Add → Every week added ${added.size} rows, not one")
        runBlocking { core.removeSchool(added.single().id) }
        assertBack("the weekly thing came off again")
        // Walk-through 2026-12-13, A8 (g11 6): the middle number counts office days to cover over the next two weeks,
        // so the INSET day the hand adds falls inside them (Wed 4 Nov, an office day) and the number goes up by it; a
        // day added in December left "2 office days to cover" unchanged beside a third day off, which read as a miss.
        val coverBefore = v().toCover
        add(SchoolPageRules.ADD_INSET, "4 Nov 2026") { v().off.size }
        if (v().toCover != coverBefore + 1) fail("$name: an INSET day on an office day inside two weeks took \"office days to cover\" from $coverBefore to ${v().toCover}")
        val coverTile = core.schoolPage(v()).tiles[1]
        if (coverTile.number != "${coverBefore + 1}") fail("$name: the tile reads \"${coverTile.number} ${coverTile.label}\" after the INSET day, not ${coverBefore + 1}")
        // Shot 2 (the main one, taken after this walk): the INSET day alone, its row and the office days to cover.
        assertOnly("the INSET day shot") { k -> k == "tile:1" || k == "card:${SchoolPageRules.OFF}" || k.startsWith("${SchoolPageRules.OFF}/") }
        assertTouchTargets(name)
        val row = v().dates.firstOrNull { it.day != null } ?: fail("$name: no dated row for To a day…")
        val day = core.dateFeedDays(row.day!!).firstOrNull() ?: fail("$name: no day chips up to ${row.title}")
        val chip = hasContentDescription("${day.spoken}: ${row.title}")
        tap(p, name, row.title, hasText(row.title) and !sheet)
        until { shows(hasContentDescription(BoardFeedRules.dateSpoken(row.title))) }
        // Week 10, A9 (g21 5): the date's sheet keeps one gold: its Close is the strong ink, and To a day… is gold only
        // while no cover question is asked.
        val lit = SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, true)
        compose.onNode(hasText("Close") and sheet and SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, false), useUnmergedTree = true).assertExists()
        val litInSheet = compose.onAllNodes(lit and sheet, useUnmergedTree = true).fetchSemanticsNodes().size
        if (litInSheet > 1) fail("$name: ${row.title}'s sheet draws $litInSheet gold things, not one")
        val asks = SchoolPageRules.cover(v(), "item:${row.id}") != null
        compose.onNode(hasContentDescription(BoardFeedRules.dateSpoken(row.title)) and SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, SchoolPageGold.toDayGold(asks)), useUnmergedTree = true).assertExists()
        tap(p, name, BoardFeedRules.TO_DAY, hasContentDescription(BoardFeedRules.dateSpoken(row.title)))
        until { shows(chip) }
        if (!shows(chip)) fail("$name: To a day… didn't unfold its day chips")
        assertTouchTargets(name)
        tap(p, name, day.label, chip)
        until { shows(undo) }
        if (!shows(undo)) fail("$name: the ${day.label} chip made no task to undo")
        tap(p, name, "Undo", undo)
        until { !shows(undo) }
        if (shows(undo)) fail("$name: Undo stayed after taking the task back")
        val lost = startedWith - v().off.map { it.id }.toSet()
        if (lost.isNotEmpty()) fail("$name: the hand took off ${lost.size} day(s) off the page started with; the shot would read as a swap")
        if (v().off.none { it.title.startsWith("Half term") }) fail("$name: half term went from the page")
        assertOnly("the INSET day shot, after To a day…") { k -> k == "tile:1" || k == "card:${SchoolPageRules.OFF}" || k.startsWith("${SchoolPageRules.OFF}/") }
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun appointmentsByHand() {
        appointmentsByHand(shoot(Place.APPOINTMENTS, "cover-dark-appointments-by-hand", Fill.MANY))
        ScreenShots.reshootAfterHand(compose, Place.APPOINTMENTS.area, "cover-dark-appointments-by-hand") // walk-through A15
    }
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun kidsByHand() {
        // Walk-through A15 then week 9 A6: the hand takes its own four shots, one change each.
        kidsByHand(shoot(Place.KIDS, "cover-dark-kids-by-hand", Fill.MANY))
    }
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun schoolByHand() {
        schoolByHand(shoot(Place.SCHOOL, "cover-dark-school-by-hand", Fill.MANY))
        ScreenShots.reshootAfterHand(compose, Place.SCHOOL.area, "cover-dark-school-by-hand") // walk-through A15
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun appointmentsCoverEmpty() { shoot(Place.APPOINTMENTS, "cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun appointmentsCoverOne() { shoot(Place.APPOINTMENTS, "cover-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun appointmentsCoverMany() { shoot(Place.APPOINTMENTS, "cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun appointmentsCoverManyLight() { shoot(Place.APPOINTMENTS, "cover-light-many", Fill.MANY, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun appointmentsInnerEmpty() { shoot(Place.APPOINTMENTS, "inner-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun appointmentsInnerMany() { shoot(Place.APPOINTMENTS, "inner-dark-many", Fill.MANY) }

    @Test @Config(qualifiers = ScreenShots.COVER) fun kidsHelp() { kidsHelpByHand() }
    @Test @Config(qualifiers = ScreenShots.COVER) fun kidsCoverEmpty() { shoot(Place.KIDS, "cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun kidsCoverOne() { shoot(Place.KIDS, "cover-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun kidsCoverMany() { shoot(Place.KIDS, "cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun kidsCoverManyLight() { shoot(Place.KIDS, "cover-light-many", Fill.MANY, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun kidsInnerEmpty() { shoot(Place.KIDS, "inner-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun kidsInnerMany() { shoot(Place.KIDS, "inner-dark-many", Fill.MANY) }

    @Test @Config(qualifiers = ScreenShots.COVER) fun schoolCoverEmpty() { shoot(Place.SCHOOL, "cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun schoolCoverOne() { shoot(Place.SCHOOL, "cover-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun schoolCoverMany() { shoot(Place.SCHOOL, "cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun schoolCoverManyLight() { shoot(Place.SCHOOL, "cover-light-many", Fill.MANY, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun schoolInnerEmpty() { shoot(Place.SCHOOL, "inner-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun schoolInnerMany() { shoot(Place.SCHOOL, "inner-dark-many", Fill.MANY) }
}
