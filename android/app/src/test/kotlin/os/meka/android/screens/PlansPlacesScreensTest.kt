package os.meka.android.screens

import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.SemanticsNodeInteractionCollection
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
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
import os.meka.android.ask.BINS_LIST_TAG
import os.meka.android.ask.BINS_ROW_SHEET_TAG
import os.meka.android.ask.BinsPane
import os.meka.android.ask.GIFTS_LIST_TAG
import os.meka.android.ask.GIFTS_OCCASION_SHEET_TAG
import os.meka.android.ask.LIFE_ADD_SHEET_TAG
import os.meka.android.ask.GiftsPane
import os.meka.android.ask.READING_LIST_TAG
import os.meka.android.ask.READING_ROW_SHEET_TAG
import os.meka.android.ask.ReadingPane
import os.meka.android.ask.TRIPS_LIST_TAG
import os.meka.android.ask.TripsPane
import os.meka.android.ask.TRIPS_ROW_SHEET_TAG
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.core.domain.DateGlue
import os.meka.core.domain.LifePageRules
import os.meka.core.domain.BinRules
import os.meka.core.domain.BinsGold
import os.meka.core.domain.BinsPageRules
import os.meka.core.domain.BoardFeedRules
import os.meka.core.domain.GiftRules
import os.meka.core.domain.GiftsPageRules
import os.meka.core.domain.ReadingGoalRules
import os.meka.core.domain.ReadingPageRules
import os.meka.core.domain.ReadingRules
import os.meka.core.domain.TripRules
import os.meka.core.domain.TripsPageRules
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore
import kotlin.random.Random
import kotlin.test.fail

/**
 * The quality gate, slice 18 (build plan: "the rest of Ask's places"): Trips, Gifts, Bins and Reading, each on the
 * Fold's cover and inner screens with nothing in, one thing and a full set, Dark (and the full set in Light). Saved
 * under `trips/`, `gifts/`, `bins/` and `reading/` (the `fold-screens` artifact, then the `screens` branch's
 * docs/screens/fold/…) and read for nonsense, cut lines, words broken in two and dates split across lines; each
 * pane's summary line must be the one the core says. Invented data only (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class PlansPlacesScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London

    private fun core(): MekaCore = MekaCore(
        householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
        secureRandom = Random(37), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    private companion object { const val SETTLE_MS = 3_000L }

    private enum class Place(val area: String, val title: String, val listTag: String) {
        TRIPS("trips", "Trips", TRIPS_LIST_TAG), GIFTS("gifts", "Gifts", GIFTS_LIST_TAG), BINS("bins", "Bins", BINS_LIST_TAG),
        READING("reading", ReadingRules.TITLE, READING_LIST_TAG),
    }

    private enum class Fill { EMPTY, ONE, MANY }

    private suspend fun fill(core: MekaCore, place: Place, fill: Fill) {
        if (fill == Fill.EMPTY) return
        when (place) {
            Place.TRIPS -> {
                // Walk-through 2026-12-01 A11 (g6e 2): the Vault's documents, so Trips' travel documents are the ones
                // the Vault lists, never "No documents in the Vault" beside a Vault with passports and a GHIC.
                (if (fill == Fill.MANY) ShotLife.VAULT_DOCUMENTS else ShotLife.VAULT_DOCUMENTS.take(1))
                    .forEach { check(!core.addDocument(it).refused) }
                check(!core.addTrip("Barcelona 14–18 Nov").refused)
                if (fill == Fill.MANY) {
                    check(!core.addTrip("Flight BA478 Sat 14 Nov 07:40 ref ABC123").refused)
                    check(!core.addTrip("Hotel Arts on the seafront with breakfast 14–18 Nov ref HX7781").refused)
                    check(!core.addTrip("Dinner at the tapas bar by the harbour Sun 15 Nov 20:30").refused)
                    check(!core.addTrip("Flight BA479 Wed 18 Nov 18:20 ref ABC123").refused)
                    check(!core.addTrip("Porto 4–7 Dec").refused)
                    // Walk-through A16: the trip Trip lists packs for is on Trips too.
                    check(!core.addTrip(ShotLife.NEXT_TRIP).refused)
                }
            }
            Place.GIFTS -> {
                check(!core.addOccasion(ShotLife.ALEX_BIRTHDAY).refused)
                if (fill == Fill.MANY) {
                    // Walk-through 2026-11-15 A13: the same birthdays People's full set shows, plus the anniversary.
                    ShotLife.BIRTHDAYS.filter { it != ShotLife.ALEX_BIRTHDAY }.forEach { check(!core.addOccasion(it).refused) }
                    check(!core.addOccasion(ShotLife.ANNIVERSARY).refused)
                    val alex = core.giftsView.value.rows.first { it.title.startsWith("Alex") }
                    check(core.addGiftIdea(alex.id, "Football boots, size 13"))
                    check(core.addGiftIdea(alex.id, "A space Lego set with the rocket and launch pad"))
                }
            }
            Place.BINS -> {
                check(!core.addBin("Black bin Tue fortnightly from 13 Oct").refused)
                if (fill == Fill.MANY) {
                    check(!core.addBin("Food caddy every Tuesday").refused)
                    check(!core.addBin("Recycling Tue fortnightly from 20 Oct").refused)
                    check(!core.addBin("Garden waste every other Friday from 23 Oct").refused)
                }
            }
            Place.READING -> {
                check(!core.addReading("reading Atomic Habits by James Clear, 320 pages").refused)
                if (fill == Fill.MANY) {
                    val id = core.readingView.value.onTheGo.single().id
                    check(!core.readingProgress(id, "120").refused)
                    check(!core.addReading("Dune by Frank Herbert, 400 pages").refused)
                    check(!core.addReading("podcast The Rest Is History").refused)
                    check(!core.addReading("The Very Long Book About Everything That Ever Happened in the North by Alexandra Longname-Smith, 900 pages").refused)
                    check(!core.setReadingGoal("12 books").refused)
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
                        Place.TRIPS -> TripsPane(core, onClose = {})
                        Place.GIFTS -> GiftsPane(core, onClose = {})
                        Place.BINS -> BinsPane(core, onClose = {})
                        Place.READING -> ReadingPane(core, onClose = {})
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
        ScreenShots.assertDatesWhole(compose, name)
        ScreenShots.assertShows(compose, name, place.title)
        // Walk-through 2026-12-01 A21: every pill, row, link and glyph on screen takes a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        // Slice 20: each add field's hint is one example on one line, and a trip's time difference stays whole.
        ScreenShots.assertEachOneLine(compose, name, listOf(TripRules.ADD_HINT, TripRules.BOOKING_HINT, GiftRules.ADD_HINT, BinRules.ADD_HINT))
        ScreenShots.assertClocksWhole(compose, name)
        when (place) {
            Place.TRIPS -> {
                val v = core.tripsView.value
                // Week 7 A15: a blank page says its line in its raised card; with trips, no line repeats the tiles.
                if (TripsPageRules.blank(v)) ScreenShots.assertShows(compose, name, v.summary)
                else ScreenShots.assertNotDrawn(compose, name, v.summary, "the first tile said again under the header")
                if (fill == Fill.EMPTY && v.summary != TripRules.EMPTY_LINE) fail("$name: \"${v.summary}\" with no trips")
                if (fill == Fill.MANY && v.rows.size != 3) fail("$name: ${v.rows.size} rows for three trips")
                if (fill == Fill.MANY && v.rows.none { it.name == "Seville" }) fail("$name: Seville, the trip Trip lists packs for, isn't on Trips")
                val nextDocs = v.rows.firstOrNull()?.documents
                if (fill != Fill.EMPTY && (nextDocs == null || nextDocs.isEmpty)) {
                    fail("$name: Trips finds no travel documents while the Vault holds ${core.documentsView.value.rows.size}")
                }
                // The page shape (slice 16): the three numbers, and Your trips' first row (or its empty line).
                val page = core.tripsPage(v)
                if (fill != Fill.EMPTY && page.tiles.any { it.number == "No" && it.label == TripsPageRules.DOCS_NONE }) {
                    fail("$name: the tile says there are no travel documents")
                }
                // Walk-through 2026-12-06 A9 (g10a 2): the documents tile says they last the trip, never "All set",
                // which read as packed beside Trip lists' "Documents 1 of 3".
                if (page.tiles.any { it.number == "All set" }) fail("$name: the documents tile says \"All set\"")
                if (fill == Fill.MANY && page.tiles.none { it.label == TripsPageRules.DOCS_LAST }) {
                    fail("$name: the documents tile doesn't say they last the trip: ${page.tiles.map { it.number + " · " + it.label }}")
                }
                // Walk-through 2026-12-01 A17 (g6e 8): a tile and the empty card under it say "none" once, on the tile.
                if (fill != Fill.EMPTY) {
                    val drawn = ScreenShots.texts(compose).map { DateGlue.plain(it) }
                    listOf("Nothing booked yet", "None in the Vault", "No trips yet").forEach { w ->
                        if (drawn.any { it.contains(w) }) fail("$name: \"$w\" under a tile that says it already")
                    }
                    // Walk-through 2026-12-27 A10 (g21 7): "None booked for Seville" over an empty Booked card; a tile
                    // that says none has no card under it saying only what to tap.
                    if (page.tiles.any { it.number == "None" } && drawn.any { it.contains(TripsPageRules.BOOKED_EMPTY) })
                        fail("$name: an empty Booked card under \"None booked\"")
                    val noneBooked = page.tiles.getOrNull(1)?.number == "None"
                    page.cards.filter { it.rows.isEmpty() && (it.key == TripsPageRules.TRIPS || (it.key == TripsPageRules.BOOKED && noneBooked)) }
                        .forEach { fail("$name: the ${it.title} card is empty under its tile") }
                }
                if (page.tiles.size != (if (fill == Fill.EMPTY) 0 else 3)) fail("$name: ${page.tiles.size} number tiles")
                // Found and fixing week 9, A12 (g19 10): the typed-times note is behind the title's ⓘ, never a footer.
                if (ScreenShots.texts(compose).any { DateGlue.plain(it).contains("Times as on your tickets") })
                    fail("$name: the typed-times note is on the page, not behind the ⓘ")
                ScreenShots.assertLifePageWraps(compose, name, page)
                page.tiles.forEach { ScreenShots.assertShows(compose, name, it.number) }
                page.cards.firstOrNull()?.let { first ->
                    ScreenShots.assertReadable(compose, name, first.rows.flatMap { listOf(it.name, it.line) }, mustShow = false)
                    first.rows.firstOrNull()?.let { ScreenShots.assertShows(compose, name, it.name) }
                }
                if (fill == Fill.EMPTY) {
                    // Walk-through 2026-11-22 A15: said once, with one button; no "No trips coming up" tile, no Your trips
                    // card naming "+ Add", no typed-times note.
                    ScreenShots.assertShows(compose, name, TripsPageRules.ADD_FIRST)
                    val drawn = ScreenShots.texts(compose).map { DateGlue.plain(it) }
                    listOf("coming up", "Tap + Add", "pick “A trip”", "Your trips", "Times as on your tickets", "booked yet").forEach { w ->
                        if (drawn.any { it.contains(w) }) fail("$name: \"$w\" on a blank Trips page, beside \"${TripRules.EMPTY_LINE}\"")
                    }
                    val said = drawn.count { it.contains("No trips yet") }
                    if (said != 1) fail("$name: \"No trips yet\" said $said times")
                    if (compose.onAllNodes(androidx.compose.ui.test.hasTestTag(os.meka.android.ask.LIFE_TILE_TAG), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
                        fail("$name: number tiles on a blank Trips page")
                    }
                    if (compose.onAllNodes(androidx.compose.ui.test.hasTestTag(os.meka.android.ask.LIFE_EMPTY_TAG), useUnmergedTree = true).fetchSemanticsNodes().size != 1) {
                        fail("$name: the blank Trips line isn't in its one raised card")
                    }
                }
            }
            Place.GIFTS -> {
                val v = core.giftsView.value
                ScreenShots.assertReadable(compose, name, v.rows.flatMap { listOf(it.title, it.line) }, mustShow = false)
                // Week 9 A9 (g19 12): a blank page says its line in its raised card; with occasions, the first tile says
                // what's next and no line under the title says it again.
                if (GiftsPageRules.showsSummary(v)) ScreenShots.assertShows(compose, name, v.summary)
                else ScreenShots.assertNotDrawn(compose, name, v.summary, "the first tile said again under the title")
                if (fill == Fill.EMPTY && v.summary != GiftRules.EMPTY_LINE) fail("$name: \"${v.summary}\" with nothing entered")
                if (fill == Fill.MANY && v.rows.size != 5) fail("$name: ${v.rows.size} rows for five occasions")
                // Slice 19: who it is comes before "birthday", never the party's words jumbled into a name.
                if (fill == Fill.MANY && v.rows.none { it.title == "Grandma Rose's birthday" }) fail("$name: Grandma Rose's row reads ${v.rows.map { it.title }}")
                // The page shape (slice 3): the three numbers, and Coming up's first row (or the whole list's when nothing's coming).
                val page = core.giftsPage(v)
                if (page.tiles.size != (if (fill == Fill.EMPTY) 0 else 3)) fail("$name: ${page.tiles.size} number tiles")
                ScreenShots.assertLifePageWraps(compose, name, page)
                // Found and fixing, week 9, A5: Alex's row read "…the rocket and la…"; a row's grey line is never cut with "…".
                ScreenShots.assertNotEllipsized(compose, name, page.cards.flatMap { c -> c.rows.map { it.line } }.filter { it.isNotEmpty() })
                if (fill == Fill.MANY) {
                    val alex = page.cards.last().rows.first { it.name.startsWith("Alex") }.line
                    if (!alex.endsWith("+1 more") || "…" in alex) fail("$name: Alex's row reads \"$alex\"")
                }
                page.tiles.forEach { ScreenShots.assertShows(compose, name, it.number) }
                if (fill == Fill.EMPTY) {
                    // Walk-through 2026-11-22 A15: said once, with one button; no "No …"/"Nothing" tiles, no cards
                    // repeating "+ Add", no "Nothing entered yet".
                    ScreenShots.assertShows(compose, name, GiftsPageRules.ADD_FIRST)
                    val drawn = ScreenShots.texts(compose).map { DateGlue.plain(it) }
                    listOf("Nothing entered", "added yet", "to order yet", "noted yet", "+ Add a birthday", "+ Add puts").forEach { w ->
                        if (drawn.any { it.contains(w) }) fail("$name: \"$w\" on a blank Gifts page, beside \"${GiftRules.EMPTY_LINE}\"")
                    }
                    val said = drawn.count { it.contains("No birthdays or anniversaries yet") }
                    if (said != 1) fail("$name: \"No birthdays or anniversaries yet\" said $said times")
                    if (compose.onAllNodes(androidx.compose.ui.test.hasTestTag(os.meka.android.ask.LIFE_TILE_TAG), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
                        fail("$name: number tiles on a blank Gifts page")
                    }
                    if (compose.onAllNodes(androidx.compose.ui.test.hasTestTag(os.meka.android.ask.LIFE_EMPTY_TAG), useUnmergedTree = true).fetchSemanticsNodes().size != 1) {
                        fail("$name: the blank Gifts line isn't in its one raised card")
                    }
                } else {
                    (page.cards.first().rows.firstOrNull() ?: page.cards[1].rows.firstOrNull())?.let { ScreenShots.assertShows(compose, name, it.name) }
                }
                // Found and fixing, week 5, A6: the second number is the unsorted gifts lit on Coming up, said as two weeks.
                val lit = page.cards.firstOrNull()?.rows?.count { it.lit && it.whenText != GiftsPageRules.SORTED } ?: 0
                if (lit > 0 && page.tiles[1].number != "$lit") fail("$name: \"${page.tiles[1].number} ${page.tiles[1].label}\" over $lit lit on Coming up")
            }
            Place.BINS -> {
                val v = core.binsView.value
                ScreenShots.assertReadable(compose, name, v.rows.flatMap { listOf(it.name, it.line) }, mustShow = false)
                // Week 7 A15: a blank page says its line in its raised card; with bins, no line repeats the first tile.
                if (BinsPageRules.blank(v)) ScreenShots.assertShows(compose, name, BinsPageRules.summary(v))
                else ScreenShots.assertNotDrawn(compose, name, v.summary, "the first tile said again under the header")
                if (fill == Fill.EMPTY && v.summary != BinRules.EMPTY_LINE) fail("$name: \"${v.summary}\" with no bins")
                if (fill == Fill.MANY && v.rows.size != 4) fail("$name: ${v.rows.size} rows for four bins")
                // Slice 19: a start date just gone is this year's, so a Tuesday bin stays a Tuesday bin.
                v.rows.filter { it.name == "Black bin" || it.name == "Recycling" }.forEach { r ->
                    if ("Tuesday" !in r.line) fail("$name: ${r.name} reads \"${r.line}\", typed as a Tuesday")
                }
                // The page shape (slice 5): the three numbers, and Your bins' first row.
                val page = core.binsPage(v)
                if (page.tiles.size != (if (fill == Fill.EMPTY) 0 else 3)) fail("$name: ${page.tiles.size} number tiles")
                ScreenShots.assertLifePageWraps(compose, name, page)
                // Found and fixing week 10, A7 (g25 8): the Reminder row's line goes down as "the evening before", never
                // "… the evening / before" with its last word alone.
                ScreenShots.assertNoLoneWords(compose, name, listOf(os.meka.core.domain.BinsPageRules.remindRowDrawn()))
                page.tiles.forEach { ScreenShots.assertShows(compose, name, it.number) }
                page.cards.firstOrNull()?.rows?.firstOrNull()?.let { ScreenShots.assertShows(compose, name, it.name) }
                // Found and fixing week 10, A10 (g25 6): under "No / one-offs to come" there's no One-offs card saying
                // only what to tap.
                if (v.oneOffs.isEmpty()) ScreenShots.assertNotDrawn(compose, name, BinsPageRules.ONE_OFFS_EMPTY, "an empty One-offs card under the tile saying none")
                if (fill == Fill.EMPTY) {
                    // Walk-through 2026-11-22 A15: said once, with one button; no "Nothing / to put out yet" or
                    // "0 bins on your list" tiles, no Your bins or One-offs card naming "+ Add", no Reminder and dates card.
                    ScreenShots.assertShows(compose, name, BinsPageRules.ADD_FIRST)
                    val drawn = ScreenShots.texts(compose).map { DateGlue.plain(it) }
                    listOf("Nothing entered", "to put out yet", "bins on your list", "Tap + Add", "Your bins", "One-offs", "Reminder and dates").forEach { w ->
                        if (drawn.any { it.contains(w) }) fail("$name: \"$w\" on a blank Bins page, beside \"${BinRules.EMPTY_LINE}\"")
                    }
                    val said = drawn.count { it.contains("No bins yet") }
                    if (said != 1) fail("$name: \"No bins yet\" said $said times")
                    if (compose.onAllNodes(androidx.compose.ui.test.hasTestTag(os.meka.android.ask.LIFE_TILE_TAG), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
                        fail("$name: number tiles on a blank Bins page")
                    }
                    if (compose.onAllNodes(androidx.compose.ui.test.hasTestTag(os.meka.android.ask.LIFE_EMPTY_TAG), useUnmergedTree = true).fetchSemanticsNodes().size != 1) {
                        fail("$name: the blank Bins line isn't in its one raised card")
                    }
                }
                // Found and fixing week 5, A12: no row's line is cut with … ("…pick “The council's da" on every cover).
                ScreenShots.assertNotEllipsized(compose, name, page.cards.flatMap { c -> c.rows.map { it.line } }.filter { it.isNotEmpty() })
                // Week 8, A15: the help is behind the ⓘ, none open on the page; Close is in ink and nothing but + Add is gold.
                assertNoBinsHelp(name)
                assertGold(name, null, inInk = listOf(hasText("Close")))
            }
            Place.READING -> {
                val v = core.readingView.value
                val rows = v.onTheGo + v.upNext
                ScreenShots.assertReadable(compose, name, rows.flatMap { listOf(it.title, it.meta) }, mustShow = false)
                // Week 9 A9 (g19 12): the summary is the page's one sentence only while no list has a row; after that the
                // tiles count alone.
                if (ReadingPageRules.summaryShown(v)) ScreenShots.assertShows(compose, name, v.summary)
                else ScreenShots.assertNotDrawn(compose, name, v.summary, if (ReadingPageRules.blank(v)) "the blank card said again under the title" else "the tiles said again under the title")
                if (fill == Fill.EMPTY && v.summary != ReadingRules.EMPTY_SUMMARY) fail("$name: \"${v.summary}\" with nothing in")
                if (fill == Fill.MANY && rows.size != 4) fail("$name: ${rows.size} rows for four things")
                // Slice 19: next up is the first added. Walk-through 2026-11-15 A16: the month line never repeats the
                // summary's counts ("still going", "next up") and names its month in a sentence.
                if (fill == Fill.MANY) {
                    v.month?.let { month ->
                        if ("still going" in month || "next up" in month || "moved on" in month || !month.startsWith("Finished "))
                            fail("$name: the month line reads \"$month\"")
                    }
                    if (v.upNext.firstOrNull()?.title != "Dune") fail("$name: up next starts ${v.upNext.map { it.title }}")
                }
                // The page shape (slice 6): the three numbers, and On the go's first row (or its empty line).
                val page = core.readingPage(v)
                if (page.tiles.size != (if (ReadingPageRules.blank(v)) 0 else 3)) fail("$name: ${page.tiles.size} number tiles")
                ScreenShots.assertLifePageWraps(compose, name, page)
                page.tiles.forEach { ScreenShots.assertShows(compose, name, it.number) }
                if (ReadingPageRules.blank(v)) ScreenShots.assertBlankLifePage(compose, name, ReadingPageRules.BLANK_LINE, ReadingPageRules.ADD_FIRST, listOf("None", ReadingPageRules.GO_NONE, ReadingPageRules.NEXT_EMPTY, ReadingPageRules.NO_GOAL))
                page.cards.firstOrNull()?.rows?.firstOrNull()?.let { ScreenShots.assertShows(compose, name, it.name) }
                // Walk-through 2026-12-06 A9: On the go's empty line points at Up next only while Up next has something.
                val goEmpty = page.cards.firstOrNull()?.empty.orEmpty()
                if (page.cards.firstOrNull()?.rows?.isEmpty() == true) {
                    ScreenShots.assertShows(compose, name, LifePageRules.shown(goEmpty))
                    if (v.upNext.isEmpty() && "Up next" in goEmpty)
                        fail("$name: On the go points at Up next over \"Nothing up next\"")
                }
                // Walk-through 2026-11-15 A14: the goal's line was cut "… · about 4 a m…" on the cover; it reads to its end.
                v.goal?.line?.let { line ->
                    val shown = ScreenShots.laidOut(compose).filter { it.text == line || DateGlue.plain(it.text) == line }
                    if (shown.any { it.cut }) fail("$name cuts the goal's line \"$line\"")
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

    /**
     * Waits (core thread, looper and frames by turns) until [done] holds, then lets the screen settle for [settle] ms
     * (short where an Undo is about to be tapped: Trips' lasts 6 s).
     */
    private fun until(settle: Long = SETTLE_MS, done: () -> Boolean) {
        repeat(40) {
            if (done()) return@repeat
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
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

    /**
     * Every button and switch drawn answers a 48 dp touch (Bins' Remove and its reminder chips, and Gifts' To a day…
     * chips, were ~32 before this check).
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
     * Works by hand, Trips (the page shape, slice 16): a trip's row opens its sheet with its timeline; × takes a booking
     * off and Undo (in the sheet) puts it back; Remove trip takes the trip and its bookings; a booking's row opens its
     * sheet and Remove takes it; + Add → A trip adds one.
     */
    private fun tripsByHand(core: MekaCore) {
        val name = "trips-by-hand"
        val p = Place.TRIPS
        assertTouchTargets(name)
        val trip = core.tripsView.value.rows.firstOrNull { it.name == "Barcelona" } ?: fail("$name: Barcelona isn't on Trips")
        val line = trip.timeline.flatMap { it.lines }.firstOrNull() ?: fail("$name: Barcelona has no bookings")
        fun bookings() = core.tripsView.value.rows.firstOrNull { it.id == trip.id }?.timeline?.flatMap { it.lines }.orEmpty()
        val remove = hasContentDescription("Remove ${line.text}")
        tap(p, name, "Barcelona", hasText("Barcelona") and !hasAnyAncestor(hasTestTag(TRIPS_ROW_SHEET_TAG)))
        until { shows(remove) }
        if (!shows(remove)) fail("$name: tapping Barcelona didn't open its timeline")
        assertTouchTargets(name)
        tap(p, name, "×", remove)
        until(500) { bookings().none { it.bookingId == line.bookingId } }
        if (bookings().any { it.bookingId == line.bookingId }) fail("$name: × left \"${line.text}\"")
        tap(p, name, "Undo", hasContentDescription("Undo:", substring = true))
        until { bookings().any { it.bookingId == line.bookingId } }
        if (bookings().none { it.bookingId == line.bookingId }) fail("$name: Undo didn't put \"${line.text}\" back")
        tap(p, name, "Remove trip", hasContentDescription("Remove Barcelona and its bookings"))
        until { core.tripsView.value.rows.none { it.id == trip.id } }
        if (core.tripsView.value.rows.any { it.id == trip.id }) fail("$name: Remove trip left Barcelona")
        // Walk-through 2026-11-22 A6: Remove trip's Undo puts Barcelona back, so the shot after + Add shows every trip
        // the many state had plus the one added ("Your trips 4"), not Rome in Barcelona's place.
        tap(p, name, "Undo", hasContentDescription("Undo:", substring = true))
        until { core.tripsView.value.rows.any { it.id == trip.id } }
        if (core.tripsView.value.rows.none { it.id == trip.id }) fail("$name: Undo didn't put Barcelona back")
        val tripsBefore = core.tripsView.value.rows.map { it.name }
        // A booking's own row: the next trip's first booking, opened from Booked and removed from its sheet.
        val v = core.tripsView.value
        val booked = core.tripsPage(v).cards.firstOrNull { it.key == TripsPageRules.BOOKED }?.rows?.firstOrNull()
        if (booked != null) {
            val b = TripsPageRules.booking(v, booked.key) ?: fail("$name: ${booked.name} has no booking behind it")
            fun gone() = core.tripsView.value.rows.none { t -> t.timeline.any { d -> d.lines.any { it.bookingId == b.bookingId } } }
            tap(p, name, booked.name, hasText(booked.name) and !hasAnyAncestor(hasTestTag(TRIPS_ROW_SHEET_TAG)))
            val rm = hasContentDescription("Remove ${b.text}") and hasAnyAncestor(hasTestTag(TRIPS_ROW_SHEET_TAG))
            reach(p, name, rm, "booking's Remove")
            assertTouchTargets(name)
            tap(p, name, "Remove", rm)
            until { gone() }
            if (!gone()) fail("$name: Remove left \"${b.text}\"")
        }
        tap(p, name, "+ Add", hasContentDescription("Add"))
        tap(p, name, "A trip", hasText("A trip"))
        type(p, name, TripsPageRules.spokenHint(TripsPageRules.ADD_TRIP), ShotLife.LATER_TRIP)
        until { core.tripsView.value.rows.any { it.name == "Rome" } }
        if (core.tripsView.value.rows.none { it.name == "Rome" }) fail("$name: Done on the field added no trip")
        val tripsAfter = core.tripsView.value.rows.map { it.name }
        if (tripsAfter.size != tripsBefore.size + 1 || !tripsAfter.containsAll(tripsBefore)) {
            fail("$name: adding Rome should keep $tripsBefore and add one, but Trips shows $tripsAfter")
        }
        reach(p, name, hasText("Rome"), "new trip on screen")
    }

    /**
     * Works by hand, Gifts: a tap on a card's row opens the occasion's sheet; the field adds an idea and × takes one off;
     * To a day… unfolds its day chips (48 dp) and one makes the task, Undo takes it back; Gift sorted marks it and Not
     * sorted yet takes it back; + Add → A birthday adds one, and Remove in its sheet takes off one added by mistake
     * (week 6 A12: never one the page started with).
     * Walk-through week 9, A6 (g19 5): the one by-hand shot swapped Alex's first idea for a bike helmet, marked him sorted
     * and added Jordan at once. Now one change a shot: `cover-dark-gifts-by-hand` (the bike helmet added beside his
     * ideas), the helmet is taken off again with ×, `cover-dark-gifts-by-hand-sorted` (Gift sorted alone), sorted goes
     * back, `cover-dark-gifts-by-hand-added` (Jordan's birthday alone). Each fails on any other change.
     * Walk-through week 10, A8 (g23 2): the first two shots also say what changed under the title, as the third does.
     */
    private fun giftsByHand(core: MekaCore) {
        val name = "gifts-by-hand"
        val p = Place.GIFTS
        assertTouchTargets(name)
        val row = core.giftsView.value.rows.first { it.ideas.isNotEmpty() }
        fun cur() = core.giftsView.value.rows.firstOrNull { it.id == row.id }
        val occasionSheet = hasAnyAncestor(hasTestTag(GIFTS_OCCASION_SHEET_TAG))
        // What the page started with, by occasion, so each shot can be checked to differ by its one change only.
        data class Seen(val ideas: List<String>, val sorted: Boolean)
        fun seen() = core.giftsView.value.rows.associate { it.id to Seen(it.ideas.map { i -> i.text }, it.sorted) }
        val opening = seen()
        fun assertOnly(what: String, expected: (String, Seen?, Seen) -> Boolean) {
            val now = seen()
            val gone = opening.keys - now.keys
            if (gone.isNotEmpty()) fail("$name, $what: the hand took off ${gone.size} occasion(s) the page started with")
            val diff = now.filter { (id, s) -> opening[id] != s }
            if (diff.size != 1) fail("$name, $what: the shot carries ${diff.size} changed occasions, not one")
            val (id, s) = diff.entries.single()
            if (!expected(id, opening[id], s)) fail("$name, $what: the change isn't the one the shot is for: ${opening[id]} → $s")
        }
        fun openRow(title: String, sign: SemanticsMatcher) {
            tap(p, name, title, hasText(title) and !occasionSheet)
            until { shows(sign) }
            if (!shows(sign)) fail("$name: tapping $title didn't open its sheet")
        }
        fun closeSheet() {
            tap(p, name, "the sheet's Close", hasText("Close") and occasionSheet)
            until { !shows(hasTestTag(GIFTS_OCCASION_SHEET_TAG)) }
        }
        val first = row.ideas.firstOrNull() ?: fail("$name: ${row.title} has no ideas")
        // The page shape (slice 3): the occasion's row on a card opens its sheet.
        openRow(row.title, hasContentDescription("Remove the idea ${first.text}"))
        assertTouchTargets(name)
        // Shot 1: a bike helmet joins his ideas; the ones he had stay.
        type(p, name, GiftRules.IDEA_HINT, "A bike helmet")
        until { cur()?.ideas?.any { it.text == "A bike helmet" } == true }
        if (cur()?.ideas?.none { it.text == "A bike helmet" } != false) fail("$name: Done on the idea field added nothing")
        closeSheet()
        assertOnly("the idea's shot") { id, was, s -> id == row.id && was != null && s.sorted == was.sorted && s.ideas == was.ideas + "A bike helmet" }
        // Walk-through 2026-12-27 A8 (g23 2): the shot says what changed, as the added one's "Added …" does.
        reach(p, name, hasText(GiftsPageRules.ideaNoted(row.title, "A bike helmet")), "the idea's line under the title")
        ScreenShots.reshootAfterHand(compose, p.area, "cover-dark-gifts-by-hand")
        // × takes the helmet off again (an idea added by mistake, never one he had), so the next shot is sorted alone.
        val helmet = cur()?.ideas?.firstOrNull { it.text == "A bike helmet" } ?: fail("$name: the helmet isn't on ${row.title}")
        val removeHelmet = hasContentDescription("Remove the idea ${helmet.text}")
        openRow(row.title, removeHelmet)
        tap(p, name, "×", removeHelmet)
        until { cur()?.ideas?.none { it.id == helmet.id } == true }
        if (cur()?.ideas?.any { it.id == helmet.id } != false) fail("$name: × left the idea \"${helmet.text}\"")
        if (cur()?.ideas?.map { it.text } != opening[row.id]?.ideas) fail("$name: × changed ideas other than the helmet")
        val date = row.day ?: fail("$name: ${row.title} has no day for To a day…")
        val day = core.dateFeedDays(date).firstOrNull() ?: fail("$name: no day chips up to ${row.title}")
        val chip = hasContentDescription("${day.spoken}: ${row.title}")
        tap(p, name, BoardFeedRules.TO_DAY, hasContentDescription(BoardFeedRules.dateSpoken(row.title)))
        until { shows(chip) }
        if (!shows(chip)) fail("$name: To a day… didn't unfold its day chips")
        assertTouchTargets(name)
        tap(p, name, day.label, chip)
        val undo = hasText("Undo") and hasClickAction()
        until { shows(undo) }
        if (!shows(undo)) fail("$name: the ${day.label} chip made no task to undo")
        tap(p, name, "Undo", undo)
        until { !shows(undo) }
        if (shows(undo)) fail("$name: Undo stayed after taking the task back")
        // Shot 2: Gift sorted, alone.
        tap(p, name, "Gift sorted", hasText("Gift sorted"))
        until { cur()?.sorted == true }
        if (cur()?.sorted != true) fail("$name: Gift sorted didn't mark ${row.title}")
        reach(p, name, hasText("Not sorted yet"), "Not sorted yet after Gift sorted")
        closeSheet()
        assertOnly("the sorted shot") { id, was, s -> id == row.id && was != null && s.sorted && s.ideas == was.ideas }
        reach(p, name, hasText(GiftsPageRules.sortedLine(row.title, true)), "Gift sorted's line under the title")
        ScreenShots.reshootAfterHand(compose, p.area, "cover-dark-gifts-by-hand-sorted")
        // Not sorted yet takes it back, so the last shot is the added birthday alone.
        openRow(row.title, hasText("Not sorted yet") and occasionSheet)
        tap(p, name, "Not sorted yet", hasText("Not sorted yet") and occasionSheet)
        until { cur()?.sorted == false }
        if (cur()?.sorted != false) fail("$name: Not sorted yet didn't take ${row.title} back")
        closeSheet()
        if (seen() != opening) fail("$name: the page isn't back to how it opened before + Add")
        // Week 6 A12: Remove is tried on a birthday the hand added by mistake, not on the one the page started with, and
        // the hand's last line is a birthday it keeps, so the shot after the hand says "Added …" and gains a row.
        fun addByHand(line: String, who: String) {
            val label = GiftsPageRules.ADD_CHOICES.first { it.key == GiftsPageRules.ADD_BIRTHDAY }.label
            tap(p, name, "+ Add", hasContentDescription("Add"))
            until { shows(hasTestTag(LIFE_ADD_SHEET_TAG)) }
            tap(p, name, label, hasText(label) and hasAnyAncestor(hasTestTag(LIFE_ADD_SHEET_TAG)))
            type(p, name, GiftRules.ADD_DESCRIPTION, line)
            until { core.giftsView.value.rows.any { it.title.contains(who) } }
            if (core.giftsView.value.rows.none { it.title.contains(who) }) fail("$name: + Add → $label added nothing for \"$line\"")
            until { !shows(hasTestTag(LIFE_ADD_SHEET_TAG)) }
        }
        addByHand("Robin's birthday 25 Oct", "Robin")
        val mistake = core.giftsView.value.rows.first { it.title.contains("Robin") }
        tap(p, name, mistake.title, hasText(mistake.title) and !occasionSheet)
        tap(p, name, "Remove", hasContentDescription("Remove ${mistake.title}") and occasionSheet)
        until { core.giftsView.value.rows.none { it.id == mistake.id } }
        if (core.giftsView.value.rows.any { it.id == mistake.id }) fail("$name: Remove left ${mistake.title}")
        until { !shows(hasTestTag(GIFTS_OCCASION_SHEET_TAG)) }
        // Shot 3: Jordan's birthday added, alone.
        addByHand("Jordan's birthday 12 Nov", "Jordan")
        val now = seen()
        val lost = opening.keys - now.keys
        if (lost.isNotEmpty()) fail("$name: the hand took off ${lost.size} occasion(s) the page started with; the shot would read as a swap")
        val added = core.giftsView.value.rows.filter { it.id !in opening.keys }.map { it.title }
        if (added.size != 1 || !added.single().contains("Jordan")) fail("$name, the added shot: added $added, not Jordan's birthday alone")
        if (opening.any { (id, s) -> now[id] != s }) fail("$name, the added shot: an occasion the page started with changed too")
        reach(p, name, hasText("Jordan", substring = true), "the added birthday on the page")
        ScreenShots.reshootAfterHand(compose, p.area, "cover-dark-gifts-by-hand-added")
    }

    /**
     * Works by hand, Bins (the page shape, slice 5): a bin's row opens its sheet and Remove takes it off; + Add → A bin
     * adds it back from the field; the Reminder row's sheet holds the times and a chip moves the evening's heads-up;
     * the Council's dates row's sheet holds the chip that opens the file picker for the council's bin calendar.
     */
    private fun binsByHand(core: MekaCore) {
        val name = "bins-by-hand"
        val p = Place.BINS
        assertTouchTargets(name)
        val caddy = core.binsView.value.rows.firstOrNull { it.name.startsWith("Food") } ?: fail("$name: no food caddy")
        val remove = hasContentDescription("Remove ${caddy.name}")
        tap(p, name, caddy.name, hasText(caddy.name))
        until { shows(remove) }
        if (!shows(remove)) fail("$name: tapping ${caddy.name} didn't open its sheet")
        assertTouchTargets(name)
        tap(p, name, "Remove", remove)
        until { core.binsView.value.rows.none { it.id == caddy.id } }
        if (core.binsView.value.rows.any { it.id == caddy.id }) fail("$name: Remove left ${caddy.name}")
        tap(p, name, "+ Add", hasContentDescription("Add"))
        tap(p, name, "A bin", hasText("A bin"))
        type(p, name, BinRules.ADD_DESCRIPTION, "Food caddy every Tuesday")
        until { core.binsView.value.rows.any { it.name == caddy.name } }
        if (core.binsView.value.rows.none { it.name == caddy.name }) fail("$name: Done on the field added no bin")
        val before = core.binsView.value.remindMinute
        tap(p, name, BinsPageRules.REMINDER, hasText(BinsPageRules.REMINDER))
        val off = hasContentDescription("Bins reminder at", substring = true) and
            SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Off")
        reach(p, name, off, "reminder chip that's off")
        assertTouchTargets(name)
        tap(p, name, "a reminder chip", off)
        until { core.binsView.value.remindMinute != before }
        if (core.binsView.value.remindMinute == before) fail("$name: the reminder chip didn't move the heads-up")
        // Found and fixing week 10, A8 (g25 3): the shot behind the Council's dates sheet showed the heads-up at 17:00
        // while every sibling (many, the reminder sheet) says 19:00. The walk puts it back, so the shot changes one thing.
        val back = os.meka.core.domain.LocalClock.formatMinute(before)
        tap(p, name, "the $back chip", hasContentDescription("Bins reminder at $back"))
        until { core.binsView.value.remindMinute == before }
        if (core.binsView.value.remindMinute != before) fail("$name: the $back chip didn't put the heads-up back")
        tap(p, name, "the sheet's Close", hasText("Close") and hasAnyAncestor(hasTestTag(BINS_ROW_SHEET_TAG)))
        until { !shows(off) }
        // Council dates: the chip that opens the file picker for the council's bin calendar is in its row's sheet.
        tap(p, name, BinsPageRules.COUNCIL, hasText(BinsPageRules.COUNCIL))
        reach(p, name, hasContentDescription("Use the council's dates", substring = true), "Use the council's dates")
        assertTouchTargets(name)
    }

    private fun shown(m: SemanticsMatcher) = compose.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /** Week 8, A15: words only Bins' ⓘ says ([BinsPageRules.info]). */
    private fun assertNoBinsHelp(name: String) {
        listOf("Each bin typed once", "with the same name", "For a Christmas week, add", "on its usual day", "back to its usual day", "bin-day page, then pick").forEach { w ->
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
     * Works by hand (week 8, A15): the ⓘ opens the whole help and folds it away; a bin's sheet is its days and Remove, the
     * reminder's its times, with nothing gold; the Council's dates sheet's one gold thing is Use the council's dates; a
     * line that can't be read is turned away in amber and stays in the field to fix.
     */
    private fun binsHelpByHand(core: MekaCore) {
        val name = "cover-dark-help"
        val p = Place.BINS
        fun snap(shot: String) = compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path(p.area, shot))
        fun closeIt(tag: String) = hasText("Close") and hasAnyAncestor(hasTestTag(tag))
        fun openSheet(what: String, m: SemanticsMatcher, tag: String) {
            tap(p, name, what, m)
            until { shown(hasTestTag(tag)) }
            if (!shown(hasTestTag(tag))) fail("$name: $what opened no sheet")
        }
        fun closeSheet(tag: String) {
            tap(p, name, "the sheet's Close", closeIt(tag))
            until { !shown(hasTestTag(tag)) }
        }
        val words = BinsPageRules.info(core.binsView.value)
        val info = hasContentDescription(LifePageRules.INFO_LABEL)
        val help = ScreenShots.plainText(words)
        tap(p, name, "the ⓘ", info)
        until { shown(help) }
        if (!shown(help)) fail("$name: the ⓘ didn't open the help")
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertNoLoneWords(compose, name, listOf(words))
        ScreenShots.assertDatesWhole(compose, name)
        snap(name)
        tap(p, name, "the ⓘ", info)
        until { !shown(help) }
        assertNoBinsHelp(name)

        val bin = core.binsView.value.rows.first { it.name == "Black bin" }
        openSheet(bin.name, hasText(bin.name), BINS_ROW_SHEET_TAG)
        snap("cover-dark-bin-sheet")
        assertNoBinsHelp("$name, a bin's sheet")
        assertGold("$name, a bin's sheet", null, inInk = listOf(hasContentDescription("Remove ${bin.name}"), closeIt(BINS_ROW_SHEET_TAG)))
        closeSheet(BINS_ROW_SHEET_TAG)

        openSheet("the Reminder row", hasText(BinsPageRules.REMINDER), BINS_ROW_SHEET_TAG)
        snap("cover-dark-reminder-sheet")
        assertGold("$name, the reminder's sheet", null, inInk = listOf(closeIt(BINS_ROW_SHEET_TAG)))
        closeSheet(BINS_ROW_SHEET_TAG)

        openSheet("the Council's dates row", hasText(BinsPageRules.COUNCIL), BINS_ROW_SHEET_TAG)
        // Its shot is the by-hand walk's last, `cover-dark-bins-by-hand`.
        assertNoBinsHelp("$name, the Council's dates sheet")
        if (!shown(ScreenShots.plainText(BinsPageRules.OWN_IN_USE))) fail("$name: the Council's dates sheet doesn't say whose days are in use")
        if (!BinsGold.councilIsGold(core.binsView.value)) fail("$name: no council calendar is in use, so using one leads")
        assertGold("$name, the Council's dates sheet", hasContentDescription(BinsPageRules.USE_COUNCIL, substring = true), inInk = listOf(closeIt(BINS_ROW_SHEET_TAG)))
        ScreenShots.assertWholeTargets(compose, "$name, the Council's dates sheet", everyTap = true)
        closeSheet(BINS_ROW_SHEET_TAG)

        // + Add → A bin: a line it can't read is turned away, and stays in the field.
        openSheet("+ Add", hasContentDescription("Add"), LIFE_ADD_SHEET_TAG)
        // Week 9 A6 (g21 16): "A one-off" gives the ⓘ's own Christmas collection, never a black bin on a day it isn't collected.
        val ex = core.binsView.value.example ?: fail("$name: none of the four bins is collected in Christmas week")
        if (ex.move !in words) fail("$name: the ⓘ doesn't give \"${ex.move}\"")
        if (!shown(ScreenShots.plainText(ex.move, substring = true) and hasAnyAncestor(hasTestTag(LIFE_ADD_SHEET_TAG)))) {
            fail("$name: + Add's \"A one-off\" doesn't give the ⓘ's example \"${ex.move}\"")
        }
        if (shown(ScreenShots.plainText("Black bin Sat 2 Jan", substring = true))) fail("$name: + Add moves a black bin it doesn't collect that week")
        tap(p, name, "A bin", hasText("A bin"))
        type(p, name, BinRules.ADD_DESCRIPTION, "the bins")
        val refusal = ScreenShots.plainText(BinRules.NOT_READ) and hasAnyAncestor(hasTestTag(LIFE_ADD_SHEET_TAG))
        until { shown(refusal) }
        if (!shown(refusal)) fail("$name: a bin with no day wasn't turned away")
        if (!shown(hasText("the bins") and hasSetTextAction())) fail("$name: the refused line left the field; it stays to fix")
        snap("cover-dark-add-refused")
        assertGold("$name, + Add's sheet", null, inInk = listOf(closeIt(LIFE_ADD_SHEET_TAG)))
        closeSheet(LIFE_ADD_SHEET_TAG)
        if (shown(ScreenShots.plainText(BinRules.NOT_READ))) fail("$name: the refusal stayed on the page after its sheet closed")
    }

    /**
     * Works by hand, Reading (the page shape, slice 6): a book's row opens its sheet and how far moves it on, and the
     * sheet's Undo takes it back; in the book on the go's sheet Finished, Undo, Put down and Pick up each move it (the
     * sheet stays on it); Dune's Start puts it on the go and Undo puts it back up next; the long book's sheet Removes it
     * and the page's Undo brings it back; the Reading goal row's sheet sets the year's goal, Clear takes it off and the
     * year's 12 is typed again; + Add → A book, podcast or course adds one up next.
     *
     * Walk-through 2026-12-13 A8 (g11 3): the shot after the walk once showed Atomic Habits at 63% not 38%, the long
     * book gone and no year's goal beside the Many shot. Every move the walk tries is now taken back, so the shot differs
     * from Many only by the book just added and its "Added" line; the end checks that.
     */
    private fun readingByHand(core: MekaCore) {
        val name = "reading-by-hand"
        val p = Place.READING
        assertTouchTargets(name)
        fun v() = core.readingView.value
        val book = v().onTheGo.firstOrNull() ?: fail("$name: nothing on the go")
        val startProgress = book.progress
        val startUpNext = v().upNext.map { it.id }
        val startGoal = v().goalTarget
        val sheet = hasAnyAncestor(hasTestTag(READING_ROW_SHEET_TAG))
        fun closeSheet() {
            tap(p, name, "the sheet's Close", hasText("Close") and sheet)
            until { !shows(hasAnyAncestor(hasTestTag(READING_ROW_SHEET_TAG))) }
        }
        fun undo(line: String) {
            val m = hasContentDescription("Undo: $line", substring = true)
            until { shows(m) }
            if (!shows(m)) fail("$name: \"$line\" didn't offer Undo")
            if (compose.onAllNodes(hasContentDescription("Undo:", substring = true)).fetchSemanticsNodes().size != 1)
                fail("$name: more than one Undo showed after \"$line\"")
            // Week 10 A9 (g22 2): the Undo is the strong ink, so + Add stays the page's one gold thing.
            val gold = compose.onAllNodes(hasContentDescription("Undo:", substring = true), useUnmergedTree = true).fetchSemanticsNodes()
                .mapNotNull { it.config.getOrNull(os.meka.android.ask.LitGoldKey) }
            if (gold != listOf(false)) fail("$name: the Undo after \"$line\" should be the strong ink ($gold)")
            tap(p, name, "Undo", m)
        }
        fun progressOf() = v().onTheGo.firstOrNull { it.id == book.id }?.progress
        tap(p, name, book.title, hasText(book.title))
        type(p, name, ReadingRules.PROGRESS_HINT, "200")
        until { progressOf()?.contains("200") == true }
        if (progressOf()?.contains("200") != true) fail("$name: how far left \"${book.title}\" at ${book.progress}")
        assertTouchTargets(name)
        undo("${book.title} · ") // "Atomic Habits · p 200 of 320"
        until { progressOf() == startProgress }
        if (progressOf() != startProgress) fail("$name: Undo left \"${book.title}\" at ${progressOf()}, not $startProgress")
        tap(p, name, "Finished", hasContentDescription("Finished: ${book.title}"))
        until { v().finished.any { it.id == book.id } }
        if (v().finished.none { it.id == book.id }) fail("$name: Finished didn't finish \"${book.title}\"")
        // The view can show the book finished a frame before the line under it says so; Undo then still belonged to the
        // command before (the flake on ci run 43545220211). Wait for Finished's own Undo and tap that one.
        undo("Finished ${book.title}")
        until { v().onTheGo.any { it.id == book.id } }
        if (v().onTheGo.none { it.id == book.id }) fail("$name: Undo didn't put \"${book.title}\" back on the go")
        tap(p, name, "Put down", hasContentDescription("Put down: ${book.title}"))
        until { v().putDown.any { it.id == book.id } }
        if (v().putDown.none { it.id == book.id }) fail("$name: Put down didn't put \"${book.title}\" down")
        tap(p, name, "Pick up", hasContentDescription("Pick up: ${book.title}"))
        until { v().onTheGo.any { it.id == book.id } }
        if (v().onTheGo.none { it.id == book.id }) fail("$name: Pick up didn't put \"${book.title}\" on the go")
        closeSheet()
        val dune = v().upNext.firstOrNull { it.title == "Dune" } ?: fail("$name: Dune isn't up next")
        tap(p, name, "Dune", hasText("Dune"))
        tap(p, name, "Start", hasContentDescription("Start: Dune"))
        until { v().onTheGo.any { it.id == dune.id } }
        if (v().onTheGo.none { it.id == dune.id }) fail("$name: Start didn't put Dune on the go")
        assertTouchTargets(name)
        undo("On the go: Dune")
        until { v().upNext.any { it.id == dune.id } }
        if (v().upNext.none { it.id == dune.id }) fail("$name: Undo didn't put Dune back up next")
        closeSheet()
        val long = v().upNext.firstOrNull { it.title.startsWith("The Very Long Book") } ?: fail("$name: the long book isn't up next")
        tap(p, name, long.title, hasText(long.title))
        tap(p, name, "Remove", hasContentDescription("Remove ${long.title}"))
        until { (v().onTheGo + v().upNext).none { it.id == long.id } }
        if ((v().onTheGo + v().upNext).any { it.id == long.id }) fail("$name: Remove left \"${long.title}\"")
        until { !shows(sheet) }
        undo("Removed ${long.title}")
        until { v().upNext.any { it.id == long.id } }
        if (v().upNext.none { it.id == long.id }) fail("$name: Undo didn't bring \"${long.title}\" back up next")
        tap(p, name, ReadingPageRules.GOAL, hasText(v().goal?.title ?: ReadingPageRules.NO_GOAL))
        type(p, name, ReadingGoalRules.HINT, "20 books")
        until { v().goalTarget == 20 }
        if (v().goalTarget != 20) fail("$name: the goal field set ${v().goalTarget} books, not 20")
        tap(p, name, "Clear the goal", hasContentDescription("Clear the reading goal"))
        until { v().goalTarget == 0 }
        if (v().goalTarget != 0) fail("$name: Clear left a goal of ${v().goalTarget}")
        type(p, name, ReadingGoalRules.HINT, "$startGoal books")
        until { v().goalTarget == startGoal }
        if (v().goalTarget != startGoal) fail("$name: the goal field set ${v().goalTarget} books, not $startGoal again")
        closeSheet()
        tap(p, name, "+ Add", hasContentDescription("Add"))
        tap(p, name, "A book, podcast or course", hasText("A book, podcast or course"))
        type(p, name, ReadingRules.HINT, "Project Hail Mary by Andy Weir, 480 pages")
        until { v().upNext.any { it.title == "Project Hail Mary" } }
        if (v().upNext.none { it.title == "Project Hail Mary" }) fail("$name: Done on the field added nothing up next")
        // Found and fixing week 10, A7 (g22 6): the cover read "…by Andy / Weir · up next".
        val addedBook = "Added book Project Hail Mary by Andy Weir · up next"
        until { ScreenShots.texts(compose).any { DateGlue.plain(it) == addedBook } }
        ScreenShots.assertShows(compose, name, addedBook)
        ScreenShots.assertSaidWhole(compose, name, listOf(addedBook))
        ScreenShots.assertNoLoneWords(compose, name, listOf(addedBook))
        // The shot that follows differs from Many only by the book just added (g11 3).
        if (progressOf() != startProgress) fail("$name: the walk left \"${book.title}\" at ${progressOf()}")
        val upNext = v().upNext.map { it.id }
        if (upNext.filter { it in startUpNext } != startUpNext || upNext.size != startUpNext.size + 1)
            fail("$name: up next ended as ${v().upNext.map { it.title }}, not Many's and Project Hail Mary")
        if (v().goalTarget != startGoal) fail("$name: the walk left a goal of ${v().goalTarget}, not $startGoal")
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun tripsByHand() {
        tripsByHand(shoot(Place.TRIPS, "cover-dark-trips-by-hand", Fill.MANY))
        ScreenShots.reshootAfterHand(compose, Place.TRIPS.area, "cover-dark-trips-by-hand") // walk-through A15
    }
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun giftsByHand() {
        // Walk-through A15 then week 9 A6: the hand takes its own three shots, one change each.
        giftsByHand(shoot(Place.GIFTS, "cover-dark-gifts-by-hand", Fill.MANY))
    }
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun binsByHand() {
        binsByHand(shoot(Place.BINS, "cover-dark-bins-by-hand", Fill.MANY))
        ScreenShots.reshootAfterHand(compose, Place.BINS.area, "cover-dark-bins-by-hand") // walk-through A15
    }
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun readingByHand() {
        readingByHand(shoot(Place.READING, "cover-dark-reading-by-hand", Fill.MANY))
        ScreenShots.reshootAfterHand(compose, Place.READING.area, "cover-dark-reading-by-hand") // walk-through A15
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun tripsCoverEmpty() { shoot(Place.TRIPS, "cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun tripsCoverOne() { shoot(Place.TRIPS, "cover-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun tripsCoverMany() { shoot(Place.TRIPS, "cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun tripsCoverManyLight() { shoot(Place.TRIPS, "cover-light-many", Fill.MANY, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun tripsInnerEmpty() { shoot(Place.TRIPS, "inner-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun tripsInnerMany() { shoot(Place.TRIPS, "inner-dark-many", Fill.MANY) }

    @Test @Config(qualifiers = ScreenShots.COVER) fun giftsCoverEmpty() { shoot(Place.GIFTS, "cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun giftsCoverOne() { shoot(Place.GIFTS, "cover-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun giftsCoverMany() { shoot(Place.GIFTS, "cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun giftsCoverManyLight() { shoot(Place.GIFTS, "cover-light-many", Fill.MANY, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun giftsInnerEmpty() { shoot(Place.GIFTS, "inner-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun giftsInnerMany() { shoot(Place.GIFTS, "inner-dark-many", Fill.MANY) }

    @Test @Config(qualifiers = ScreenShots.COVER) fun binsHelp() { binsHelpByHand(shoot(Place.BINS, "cover-dark-help", Fill.MANY)) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun binsCoverEmpty() { shoot(Place.BINS, "cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun binsCoverOne() { shoot(Place.BINS, "cover-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun binsCoverMany() { shoot(Place.BINS, "cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun binsCoverManyLight() { shoot(Place.BINS, "cover-light-many", Fill.MANY, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun binsInnerEmpty() { shoot(Place.BINS, "inner-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun binsInnerMany() { shoot(Place.BINS, "inner-dark-many", Fill.MANY) }

    @Test @Config(qualifiers = ScreenShots.COVER) fun readingCoverEmpty() { shoot(Place.READING, "cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun readingCoverOne() { shoot(Place.READING, "cover-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun readingCoverMany() { shoot(Place.READING, "cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun readingCoverManyLight() { shoot(Place.READING, "cover-light-many", Fill.MANY, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun readingInnerEmpty() { shoot(Place.READING, "inner-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun readingInnerMany() { shoot(Place.READING, "inner-dark-many", Fill.MANY) }
}
