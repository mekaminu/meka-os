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
import androidx.compose.ui.test.performTextClearance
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
import os.meka.android.ask.DATE_NIGHT_EVENING_SHEET_TAG
import os.meka.android.ask.DATE_NIGHT_LIST_TAG
import os.meka.android.ask.DATE_NIGHT_ROW_SHEET_TAG
import os.meka.android.ask.DateNightPane
import os.meka.android.ask.EMERGENCY_LIST_TAG
import os.meka.android.ask.EMERGENCY_CHANGE_FIELD_TAG
import os.meka.android.ask.EMERGENCY_ROW_SHEET_TAG
import os.meka.android.ask.EmergencyPane
import os.meka.android.ask.FACTS_LIST_TAG
import os.meka.android.ask.FACTS_CHANGE_FIELD_TAG
import os.meka.android.ask.FACTS_ROW_SHEET_TAG
import os.meka.android.ask.FactsPane
import os.meka.android.ask.LEAVE_LIST_TAG
import os.meka.android.ask.LEAVE_ROW_SHEET_TAG
import os.meka.android.ask.LEAVE_SHEET_ADD_TAG
import os.meka.android.ask.LIFE_ADD_SHEET_TAG
import os.meka.android.ask.LeavePane
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.core.domain.AddChoice
import os.meka.core.domain.LifePageRules
import os.meka.core.domain.DateGlue
import os.meka.core.domain.DateNightPageRules
import os.meka.core.domain.DateNightRules
import os.meka.core.domain.EmergencyGold
import os.meka.core.domain.EmergencyPageRules
import os.meka.core.domain.EmergencyRules
import os.meka.core.domain.EmergencySection
import os.meka.core.domain.FactRules
import os.meka.core.domain.FactsGold
import os.meka.core.domain.FactsPageRules
import os.meka.core.domain.LeavePageRules
import os.meka.core.domain.LeaveRules
import os.meka.core.domain.LocalClock
import os.meka.core.facade.MekaCore
import os.meka.core.domain.BankHolidayFields
import os.meka.core.domain.BankHolidayStore
import os.meka.core.domain.EntityTypes
import os.meka.core.sync.FieldValue
import os.meka.core.sync.HlcClock
import os.meka.core.sync.InMemoryReplicaStore
import os.meka.core.sync.InMemoryServerOpStore
import os.meka.core.sync.Op
import os.meka.core.sync.PullRequest
import os.meka.core.sync.PushRequest
import os.meka.core.sync.SyncService
import os.meka.core.sync.SyncTransport
import kotlin.random.Random
import kotlin.test.fail

/**
 * The quality gate, slice 23 (build plan: "the rest of Ask's places"): Date night, Annual leave, Emergency card and
 * What Navilife knows, each on the Fold's cover and inner screens with nothing in, one thing and a full set, Dark (and
 * the full set in Light). Saved under `date-night/`, `leave/`, `emergency/` and `facts/` (the `fold-screens` artifact,
 * then the `screens` branch's docs/screens/fold/…) and read for nonsense, cut lines, words broken in two, dates and
 * times split across lines, and each add field's hint on one line; each pane's summary must be the one the core says.
 * Invented data only (rule 13): the numbers are Ofcom's drama range.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class KeptPlacesScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London

    /** Navilife's server, as far as these pages ask it: sync only (the bank holidays it mirrors from GOV.UK). */
    private class Server(val service: SyncService) : SyncTransport {
        override suspend fun push(request: PushRequest) = service.push(request)
        override suspend fun pull(request: PullRequest) = service.pull(request)
    }

    /**
     * Walk-through 2026-11-08, A19: with no bank holidays the Christmas holidays (21 Dec – 1 Jan) read as 10 work days.
     * The server's list, as GOV.UK has it, so they read 7 as they do on his phone.
     */
    private fun server(): Server {
        val ops = InMemoryServerOpStore()
        val clock = HlcClock("server", { now })
        ops.append(Op("srvbh", "hh", EntityTypes.CONTEXT_MODE, BankHolidayStore.ENTITY_ID, BankHolidayFields.DATES,
            FieldValue.Text(BANK_HOLIDAYS), clock.now(), emptyList(), "server"))
        return Server(SyncService(ops))
    }

    private fun core(): MekaCore = MekaCore(
        householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = server(),
        secureRandom = Random(43), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    private companion object {
        const val SETTLE_MS = 3_000L
        const val BANK_HOLIDAYS = "2026-12-25=Christmas Day;2026-12-28=Boxing Day (substitute day);2027-01-01=New Year’s Day;" +
            "2027-03-26=Good Friday;2027-03-29=Easter Monday;2027-05-03=Early May bank holiday;2027-05-31=Spring bank holiday"
    }

    private enum class Place(val area: String, val title: String, val listTag: String) {
        DATE_NIGHT("date-night", "Date night", DATE_NIGHT_LIST_TAG), LEAVE("leave", "Annual leave", LEAVE_LIST_TAG),
        EMERGENCY("emergency", "Emergency card", EMERGENCY_LIST_TAG), FACTS("facts", "What Navilife knows", FACTS_LIST_TAG),
    }

    private enum class Fill { EMPTY, ONE, MANY }

    private suspend fun fill(core: MekaCore, place: Place, fill: Fill) {
        if (fill == Fill.EMPTY) return
        when (place) {
            Place.DATE_NIGHT -> {
                val friday = 5
                check(core.setDateNight(friday, 19 * 60, DateNightRules.firstNight(friday, core.todayEpochDay())) != null)
                // Walk-through 2026-12-06 A12 (g12a 1): "one" and "many" were the same four Fridays, only one skipped
                // night apart, and "one" showed one of nothing. One is now one night booked; many is the first night
                // skipped and the two after it booked, so the tiles, the rows and their rights all differ.
                val nights = core.dateNightView.value.nights
                if (fill == Fill.ONE) {
                    check(core.bookDateNight(nights.first().day, true) != null)
                } else {
                    if (nights.size < 4) fail("${nights.size} nights coming up, not four")
                    check(core.skipDateNight(nights[0].day, true) != null)
                    check(core.bookDateNight(nights[1].day, true) != null)
                    check(core.bookDateNight(nights[2].day, true) != null)
                }
            }
            Place.LEAVE -> {
                check(core.addLeave("27–30 Oct")?.refused == false)
                if (fill == Fill.MANY) {
                    check(core.addLeave("Spain 18 Dec – 4 Jan")?.refused == false)
                    check(core.addLeave("Fri 13 Nov")?.refused == false)
                    check(core.addLeave("Long weekend at the cottage in the Lake District 5–8 Feb")?.refused == false)
                    check(core.addLeave("2–3 Jul")?.refused == false)
                    check(core.addSchool("Half term 26–30 Oct") != null)
                    check(core.addSchool("Christmas holidays 21 Dec – 1 Jan") != null)
                    // Walk-through 2026-11-22, A7: School's INSET day the Monday back is a holiday here too.
                    check(core.addSchool("INSET 2 Nov") != null)
                }
            }
            Place.EMERGENCY -> {
                check(!core.addEmergency(EmergencySection.CALL.key, ShotLife.GP).refused)
                if (fill == Fill.MANY) {
                    check(!core.addEmergency(EmergencySection.CALL.key, "Alex's school office: 01632 960456").refused)
                    check(!core.addEmergency(EmergencySection.CALL.key, "Neighbour with the spare key: Pat two doors down, 07700 900123").refused)
                    check(!core.addEmergency(EmergencySection.DOCUMENTS.key, "Passports: study desk, top drawer").refused)
                    check(!core.addEmergency(EmergencySection.DOCUMENTS.key, "Wills and the deeds to the house: the grey box file in the loft above the landing").refused)
                    check(!core.addEmergency(EmergencySection.ACCOUNTS.key, "Home insurance: Oakfield Mutual").refused)
                    check(!core.addEmergency(EmergencySection.ACCOUNTS.key, "Energy: Oakfield Energy").refused)
                }
            }
            Place.FACTS -> {
                check(!core.addFact("Car reg: AB12 CDE").refused)
                if (fill == Fill.MANY) {
                    check(!core.addFact(ShotLife.GP).refused)
                    check(!core.addFact("Alex's shoe size: 13").refused)
                    check(!core.addFact("Energy supplier: Oakfield Energy").refused)
                    check(!core.addFact("Boiler: Oakfield Combi 30, serviced every autumn by the plumber on the high street").refused)
                    check(!core.addFact("Wi-Fi name: Oakfield-Home-5G").refused)
                    val kept = core.factsView.value.groups.flatMap { it.rows }.first { it.label.startsWith("Wi-Fi") }
                    check(core.setFactAi(kept.id, use = false))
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
            check(core.syncNow()) { "the bank holidays didn't sync" }
            core.tick()
            fill(core, place, fill)
            core.tick()
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    when (place) {
                        Place.DATE_NIGHT -> DateNightPane(core, onClose = {})
                        Place.LEAVE -> LeavePane(core, onClose = {})
                        Place.EMERGENCY -> EmergencyPane(core, onClose = {})
                        Place.FACTS -> FactsPane(core, onClose = {})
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
        ScreenShots.assertClocksWhole(compose, name)
        ScreenShots.assertNumbersWhole(compose, name)
        ScreenShots.assertShows(compose, name, place.title)
        // Walk-through 2026-12-01 A21: every pill, row, link and glyph on screen takes a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        // Each add field's hint is one example on one line (the quality gate's rule for hints, slice 20), and each
        // row's buttons keep their words whole.
        ScreenShots.assertEachOneLine(compose, name, listOf(LeaveRules.ADD_HINT, FactRules.HINT, FactRules.COPY_BUTTON,
            FactRules.KEEP_BUTTON, FactRules.USE_BUTTON, DateNightRules.SKIP_LABEL, DateNightRules.KEEP_LABEL, "Remove") +
            EmergencySection.entries.flatMap { listOf(it.hint, it.moreHint) })
        when (place) {
            Place.DATE_NIGHT -> {
                val v = core.dateNightView.value
                val page = core.dateNightPage(v)
                if (fill == Fill.EMPTY) {
                    // Walk-through 2026-11-22 A15: off says it once, in one raised card with its one button; no "Off /
                    // date night", "None / to book" or "Not set / the evening" tiles, no Coming up card, no note.
                    ScreenShots.assertShows(compose, name, DateNightPageRules.ADD_FIRST)
                    val drawn = ScreenShots.texts(compose).map { DateGlue.plain(it) }
                    listOf("to book", "Not set", "date night", DateNightPageRules.COMING_UP, "Off ·", "Off.", "tap + Add", "Skip one and that evening").forEach { w ->
                        if (drawn.any { it.contains(w) }) fail("$name: \"$w\" on a blank Date night page, beside \"${DateNightPageRules.EMPTY_LINE}\"")
                    }
                    val said = drawn.count { it.contains("Date night is off") }
                    if (said != 1) fail("$name: \"Date night is off\" said $said times")
                    if (compose.onAllNodes(androidx.compose.ui.test.hasTestTag(os.meka.android.ask.LIFE_TILE_TAG), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
                        fail("$name: number tiles on a blank Date night page")
                    }
                    if (compose.onAllNodes(androidx.compose.ui.test.hasTestTag(os.meka.android.ask.LIFE_EMPTY_TAG), useUnmergedTree = true).fetchSemanticsNodes().size != 1) {
                        fail("$name: the blank Date night line isn't in its one raised card")
                    }
                    if (v.on) fail("$name: date night on with nothing chosen")
                    compose.onNode(hasText(DateNightPageRules.ADD_FIRST), useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
                    until { shows(hasTestTag(DATE_NIGHT_EVENING_SHEET_TAG)) }
                    if (!shows(hasTestTag(DATE_NIGHT_EVENING_SHEET_TAG))) fail("$name: ${DateNightPageRules.ADD_FIRST} didn't open the evening's chooser")
                    return core
                }
                // Week 8, A15 ([DateNightGold]): + Add is the page's one gold thing.
                assertGold(name, null, inInk = listOf(hasText("Close")))
                // Week 9 A9 (g21 7): no summary under the title; "every other Friday" is said once, by the third tile.
                if (ScreenShots.texts(compose).any { it.contains(v.summaryShown) }) fail("$name: the summary \"${v.summaryShown}\" is back over the tiles")
                val everyOther = ScreenShots.texts(compose).count { it.contains("every other ", ignoreCase = true) }
                if (everyOther != 1) fail("$name: \"every other …\" drawn $everyOther times")
                // The page shape (slice 11): the three numbers, and Coming up's first row.
                if (page.tiles.size != 3) fail("$name: ${page.tiles.size} number tiles")
                ScreenShots.assertLifePageWraps(compose, name, page)
                page.tiles.forEach { ScreenShots.assertShows(compose, name, it.number) }
                page.cards.first().rows.firstOrNull()?.let { ScreenShots.assertShows(compose, name, it.name) }
                ScreenShots.assertReadable(compose, name, page.cards.flatMap { c -> c.rows.flatMap { listOf(it.name, it.line) } }, mustShow = false)
                if (fill != Fill.EMPTY && v.nights.isEmpty()) fail("$name: no nights coming up once it's on")
                if (fill == Fill.MANY && v.nights.none { it.skipped }) fail("$name: the skipped night isn't skipped")
                // A12: one shows one of something, many shows more, so the two shots can't pass for each other.
                val booked = v.nights.count { it.booked }
                if (fill == Fill.ONE && (booked != 1 || v.nights.any { it.skipped })) fail("$name: $booked booked for one, skipped ${v.nights.count { it.skipped }}")
                if (fill == Fill.MANY && booked < 2) fail("$name: $booked booked for many")
                val drawnRights = ScreenShots.texts(compose).map { DateGlue.plain(it) }
                val shownBooked = drawnRights.count { it == DateNightPageRules.BOOKED }
                if (shownBooked < (if (fill == Fill.ONE) 1 else 2)) fail("$name: $shownBooked \"${DateNightPageRules.BOOKED}\" drawn for $booked booked nights")
            }
            Place.LEAVE -> {
                val v = core.leaveView.value
                // Week 9 A9 (g22 2): the header's line is the days booked alone; a blank page's is its raised card's.
                ScreenShots.assertShows(compose, name, LeavePageRules.headerLine(v) ?: v.summary)
                // The page shape (slice 9): the three numbers, and Booked's first row (or its empty line).
                val page = core.leavePage(v)
                if (page.tiles.size != (if (fill == Fill.EMPTY) 0 else 3)) fail("$name: ${page.tiles.size} number tiles")
                ScreenShots.assertLifePageWraps(compose, name, page)
                // Week 8, A15: the help is behind the ⓘ, none open on the page; Close is in ink.
                assertNoLeaveHelp(name)
                assertGold(name, null, inInk = listOf(hasText("Close")))
                page.tiles.forEach { ScreenShots.assertShows(compose, name, it.number) }
                page.cards.first().rows.firstOrNull()?.let { ScreenShots.assertShows(compose, name, it.name) }
                // Walk-through 2026-12-06 A9: a booked row's right never gives a second day count beside its length.
                page.cards.flatMap { it.rows }.filter { it.key.startsWith("leave:") }.forEach { r ->
                    if (Regex("""\d+ days?""").matches(r.whenText)) fail("$name: ${r.name} reads \"${r.whenText}\" beside \"${r.line}\"")
                }
                ScreenShots.assertReadable(compose, name, page.cards.flatMap { c -> c.rows.flatMap { listOf(it.name, it.line) } }, mustShow = false)
                if (fill == Fill.EMPTY) {
                    // Week 8 A12: said once, in one raised card with its one button; no "No …" tiles and no second add.
                    ScreenShots.assertShows(compose, name, LeavePageRules.ADD_FIRST)
                    val drawn = ScreenShots.texts(compose).map { DateGlue.plain(it) }
                    listOf("leave to come", "to book", "+ Add", "Booked").forEach { w ->
                        if (drawn.any { it.contains(w) }) fail("$name: \"$w\" on a blank Annual leave page")
                    }
                    if (compose.onAllNodes(androidx.compose.ui.test.hasTestTag(os.meka.android.ask.LIFE_EMPTY_TAG), useUnmergedTree = true).fetchSemanticsNodes().size != 1) {
                        fail("$name: the blank Annual leave line isn't in its one raised card")
                    }
                }
                if (fill == Fill.EMPTY && v.summary != LeaveRules.EMPTY_LINE) fail("$name: \"${v.summary}\" with nothing booked")
                // Week 9 A9 (g22 2): the header says the days booked; the days left (or over) are the first tile's alone.
                LeavePageRules.headerLine(v)?.let { h ->
                    ScreenShots.assertShows(compose, name, h)
                    if (page.tiles.isNotEmpty()) ScreenShots.assertNotDrawn(compose, name, v.summary, "the days left said over the tile again")
                    // Week 10 A11 (g26 4): the header is the leave year alone; no "13 of 25 days booked", no "· 13 to come".
                    if (h != v.yearLine) ScreenShots.assertNotDrawn(compose, name, v.yearLine, "the days to come said over the cards again")
                    val booked = "${v.daysBooked} of ${v.allowance} days booked"
                    if (ScreenShots.texts(compose).any { DateGlue.plain(it).contains(booked) }) fail("$name: \"$booked\" over the tiles again")
                }
                if (fill == Fill.MANY && v.booked.size + v.taken.size != 5) fail("$name: ${v.booked.size + v.taken.size} rows for five stretches")
                if (fill == Fill.MANY && v.holidays.isEmpty()) fail("$name: no school holidays after typing two")
                // A19: the Christmas holidays leave out Christmas Day, Boxing Day's substitute and New Year's Day.
                if (fill == Fill.MANY) {
                    val christmas = v.holidays.firstOrNull { "Christmas" in it.title } ?: fail("$name: no Christmas holidays row")
                    if ("7 work days" !in christmas.line) fail("$name: the Christmas holidays read \"${christmas.line}\", not 7 work days")
                    // Walk-through 2026-11-15 A10: Booked and Taken add up to the headline's days; next year's leave
                    // (Feb, Jul) has its own card, and Spain says the days this year counts.
                    val today = core.todayEpochDay()
                    val thisYear = LeavePageRules.allRows(v, LeavePageRules.BOOKED, today) + LeavePageRules.allRows(v, LeavePageRules.TAKEN, today)
                    val sum = thisYear.sumOf { r -> Regex("(\\d+)[  ]days?").findAll(r.line).lastOrNull()?.groupValues?.get(1)?.toInt() ?: 0 }
                    if (sum != v.daysBooked) fail("$name: Booked and Taken add up to $sum days under ${v.daysBooked} booked")
                    if (page.cards.none { it.key == LeavePageRules.NEXT_YEAR }) fail("$name: no Next leave year card for Feb and Jul")
                }
            }
            Place.EMERGENCY -> {
                val v = core.emergencyView.value
                // Week 7 A15: a blank card says its line in its raised card; with lines, no "7 lines" over the tiles.
                if (fill == Fill.EMPTY) ScreenShots.assertShows(compose, name, LifePageRules.shown(EmergencyPageRules.summary(v)))
                else ScreenShots.assertNotDrawn(compose, name, v.summary, "the tiles' count said again under the header")
                // The page shape (slice 12): the three numbers, and Who to call's first row.
                val page = core.emergencyPage(v)
                // Week 8, A15: the help is behind the ⓘ, none open on the page; Close is in ink.
                assertNoEmergencyHelp(name)
                assertGold(name, null, inInk = listOf(hasText("Close")))
                if (page.tiles.size != (if (fill == Fill.EMPTY) 0 else 3)) fail("$name: ${page.tiles.size} number tiles")
                ScreenShots.assertLifePageWraps(compose, name, page)
                page.tiles.forEach { ScreenShots.assertShows(compose, name, it.number) }
                page.cards.firstOrNull()?.rows?.firstOrNull()?.let { ScreenShots.assertShows(compose, name, it.name) }
                ScreenShots.assertReadable(compose, name, page.cards.flatMap { c -> c.rows.flatMap { listOf(it.name, it.line) } }, mustShow = false)
                if (fill == Fill.EMPTY) {
                    // Walk-through 2026-12-01 A17: said once, with one button; no "Empty." summary, no "None" tiles, no
                    // three cards naming "+ Add".
                    ScreenShots.assertShows(compose, name, EmergencyPageRules.ADD_FIRST)
                    // Week 9, A8 (g20 10): the line asks for the one thing its button adds.
                    ScreenShots.assertShows(compose, name, EmergencyPageRules.EMPTY_ASK)
                    val drawn = ScreenShots.texts(compose).map { os.meka.core.domain.DateGlue.plain(it) }
                    listOf("Empty.", "Add who to call, where", "Tap + Add", "to call yet", "placed yet", "key accounts yet", "Who to call", "Key accounts").forEach { w ->
                        if (drawn.any { it.contains(w) }) fail("$name: \"$w\" on a blank emergency card, beside \"${EmergencyPageRules.EMPTY_LINE}\"")
                    }
                    val said = drawn.count { it.contains("Nothing here yet") }
                    if (said != 1) fail("$name: \"Nothing here yet\" said $said times")
                    if (compose.onAllNodes(androidx.compose.ui.test.hasTestTag(os.meka.android.ask.LIFE_TILE_TAG), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
                        fail("$name: number tiles on a blank emergency card")
                    }
                    if (compose.onAllNodes(androidx.compose.ui.test.hasTestTag(os.meka.android.ask.LIFE_EMPTY_TAG), useUnmergedTree = true).fetchSemanticsNodes().size != 1) {
                        fail("$name: the blank emergency line isn't in its one raised card")
                    }
                }
                if (fill == Fill.ONE) {
                    // Week 9, A8 (g20 3): an empty part is said by its tile; its card says only how to fill it.
                    val drawn = ScreenShots.texts(compose).map { os.meka.core.domain.DateGlue.plain(it) }
                    EmergencyPageRules.EMPTY_SAID_BY_TILE.forEach { w ->
                        if (drawn.any { it.contains(w) }) fail("$name: \"$w\" on an empty part's card under its tile")
                    }
                }
                if (fill == Fill.EMPTY && v.summary != EmergencyRules.EMPTY_SUMMARY) fail("$name: \"${v.summary}\" with nothing on the card")
                if (fill == Fill.MANY && v.count != 7) fail("$name: ${v.count} lines for seven")
                // A part's example never names a line it already holds (walk-through 2026-11-02, A14).
                v.groups.forEach { g ->
                    val example = EmergencyRules.read(g.hint)?.title
                    if (g.rows.any { it.title == example }) fail("$name: ${g.label}'s hint \"${g.hint}\" repeats a line")
                }
                // A14 (walk-through 2026-11-15): a line is cut by the row's width, not a count of characters, so the open
                // Fold shows "the grey box file in the loft above the landing" whole; Who to call keeps the number.
                if (fill == Fill.MANY) {
                    val lines = page.cards.flatMap { c -> c.rows.map { it.line } }
                    if (lines.any { it.endsWith("…") }) fail("$name: a line cut by a count of characters: $lines")
                    val neighbour = page.cards.first().rows.firstOrNull { it.name.startsWith("Neighbour") } ?: fail("$name: no neighbour row")
                    if ("07700 900123" !in DateGlue.plain(neighbour.line)) fail("$name: the neighbour's line \"${neighbour.line}\" has no number")
                    if (name.startsWith("inner") && ScreenShots.assertNotEllipsized(compose, name, lines) == 0) fail("$name: no line was on screen to check")
                }
            }
            Place.FACTS -> {
                val v = core.factsView.value
                // Week 7 A15: a blank page says its line in its raised card; with facts, no line repeats the tiles.
                if (fill == Fill.EMPTY) ScreenShots.assertShows(compose, name, FactsPageRules.summary(v))
                else ScreenShots.assertNotDrawn(compose, name, v.summary, "the tiles' numbers said again under the header")
                // The page shape (slice 13): the three numbers, and the first group's first row.
                val page = core.factsPage(v)
                // Week 8, A15: the help is behind the ⓘ, none open on the page; Close is in ink.
                assertNoFactsHelp(name)
                assertGold(name, null, inInk = listOf(hasText("Close")))
                if (page.tiles.size != (if (fill == Fill.EMPTY) 0 else 3)) fail("$name: ${page.tiles.size} number tiles")
                ScreenShots.assertLifePageWraps(compose, name, page)
                page.tiles.forEach { ScreenShots.assertShows(compose, name, it.number) }
                page.cards.firstOrNull()?.rows?.firstOrNull()?.let { ScreenShots.assertShows(compose, name, it.name) }
                ScreenShots.assertReadable(compose, name, page.cards.flatMap { c -> c.rows.flatMap { listOf(it.name, it.line) } }, mustShow = false)
                if (fill == Fill.EMPTY) {
                    // Walk-through 2026-11-22 A15: said once, with one button; no "None" tiles, no Your facts card naming
                    // "+ Add", no stored-only note.
                    ScreenShots.assertShows(compose, name, FactsPageRules.ADD_FIRST)
                    val drawn = ScreenShots.texts(compose).map { os.meka.core.domain.DateGlue.plain(it) }
                    listOf("Nothing yet", "+ Add puts", "Your facts", "facts yet", "facts Obi can use", "Stored in your own Navilife data only").forEach { w ->
                        if (drawn.any { it.contains(w) }) fail("$name: \"$w\" on a blank facts page, beside \"${FactsPageRules.EMPTY_LINE}\"")
                    }
                    val said = drawn.count { it.contains("Nothing here yet") }
                    if (said != 1) fail("$name: \"Nothing here yet\" said $said times")
                    if (compose.onAllNodes(androidx.compose.ui.test.hasTestTag(os.meka.android.ask.LIFE_TILE_TAG), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
                        fail("$name: number tiles on a blank facts page")
                    }
                    if (compose.onAllNodes(androidx.compose.ui.test.hasTestTag(os.meka.android.ask.LIFE_EMPTY_TAG), useUnmergedTree = true).fetchSemanticsNodes().size != 1) {
                        fail("$name: the blank facts line isn't in its one raised card")
                    }
                }
                if (fill == Fill.EMPTY && v.summary != FactRules.EMPTY_SUMMARY) fail("$name: \"${v.summary}\" with nothing in")
                if (fill == Fill.MANY && v.count != 6) fail("$name: ${v.count} facts for six")
                // A13 (walk-through 2026-11-22): "kept" means one thing here, kept from the AI; "7 facts kept" (stored) sat
                // beside "2 kept from AI" and a row's bare "Kept". Every number, the summary and each row's tag say it whole.
                val words = page.tiles.map { it.label } + v.summary.split(" · ") + page.cards.flatMap { c -> c.rows.map { it.whenText } }
                words.filter { Regex("\\bkept\\b", RegexOption.IGNORE_CASE).containsMatchIn(it) && !it.contains("kept from AI", ignoreCase = true) }
                    .takeIf { it.isNotEmpty() }?.let { fail("$name: \"kept\" that doesn't mean kept from the AI: $it") }
                if (fill == Fill.MANY && v.groups.flatMap { it.rows }.none { it.keptFromAi }) fail("$name: no fact kept from the AI to check")
                ScreenShots.assertReadable(compose, name, page.cards.flatMap { c -> c.rows.map { it.whenText } }.filter { it.isNotEmpty() }, mustShow = false)
                // A14 (walk-through 2026-11-15): the boiler's fact is cut by the row's width, so the open Fold shows it whole.
                if (fill == Fill.MANY) {
                    val lines = page.cards.flatMap { c -> c.rows.map { it.line } }
                    if (lines.any { it.endsWith("…") }) fail("$name: a fact cut by a count of characters: $lines")
                    if (name.startsWith("inner") && ScreenShots.assertNotEllipsized(compose, name, lines) == 0) fail("$name: no fact was on screen to check")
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

    /** Waits (core thread, looper and frames by turns) until [done] holds, then lets the screen settle for [settle] ms. */
    private fun until(settle: Long = SETTLE_MS, done: () -> Boolean) {
        repeat(40) {
            if (done()) return@repeat
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
            // Let the composition catch up each turn so [done] reads what the page now shows (ci run 50991328424).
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
        // ci run 50991328424 ("no \"Bin day\" to tap" right after a reshoot): a row the core just added can be composed
        // a few frames late; give it up to 2 s where it is before scrolling looks for it.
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

    /** The edit field inside [tag] (a Facts or Emergency row sheet's). */
    private fun changeField(tag: String) = hasSetTextAction() and hasAnyAncestor(hasTestTag(tag))

    /** Walk-through 2026-12-20 A2 (g20 1): a row sheet's field opens holding what's kept, to change in place. */
    private fun assertFieldHolds(name: String, tag: String, value: String) {
        val nodes = compose.onAllNodes(changeField(tag)).fetchSemanticsNodes()
        if (nodes.isEmpty()) fail("$name: the sheet has no field")
        val held = nodes[0].config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()
        if (held != value) fail("$name: the sheet's field holds \"$held\", not \"$value\"")
    }

    /** Changes a row sheet's field from [was] to [text] and taps its Save ([saveSpoken]), which shows only once it differs. */
    private fun change(place: Place, name: String, tag: String, was: String, saveSpoken: String, text: String) {
        assertFieldHolds(name, tag, was)
        if (shows(hasContentDescription(saveSpoken))) fail("$name: Save shows before anything changed")
        reach(place, name, changeField(tag), "the sheet's field")[0].performTextClearance()
        compose.onAllNodes(changeField(tag))[0].performTextInput(text)
        turns(500)
        until { shows(hasContentDescription(saveSpoken)) }
        tap(place, name, "Save", hasContentDescription(saveSpoken))
    }

    /**
     * Every button drawn answers a 48 dp touch (Date night's Skip this one / Keep it, Leave's Book, − / + and Remove,
     * and the Emergency card's Remove were 30–40 dp before this check).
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
     * Works by hand, Date night (the page shape, slice 11): every button a 48 dp touch; a night's row opens its sheet,
     * Mark as booked books it and Mark as not booked takes that back, Skip this one skips it and Keep it keeps it again; + Add → The
     * evening's sheet moves the start with a time chip, the evening with a weekday chip, the first night with the other
     * First night chip, and Turn off turns it off.
     */
    private fun dateNightByHand(core: MekaCore) {
        val name = "date-night-by-hand"
        val p = Place.DATE_NIGHT
        assertTouchTargets(name)
        fun v() = core.dateNightView.value
        val rowSheet = hasAnyAncestor(hasTestTag(DATE_NIGHT_ROW_SHEET_TAG))
        val evening = hasAnyAncestor(hasTestTag(DATE_NIGHT_EVENING_SHEET_TAG))
        fun closeSheet(sheet: SemanticsMatcher) {
            tap(p, name, "the sheet's Close", hasText("Close") and sheet)
            until { !shows(sheet) }
        }
        val night = v().nights.firstOrNull { !it.skipped && !it.booked } ?: fail("$name: no kept night still to book")
        fun cur() = v().nights.firstOrNull { it.day == night.day }
        tap(p, name, night.label, hasText(night.label) and !rowSheet)
        until { shows(hasContentDescription("Skip ${night.label}")) }
        assertTouchTargets(name)
        // Week 8, A15: Mark as booked leads a night's sheet until it's booked; Skip this one and Close are in ink.
        // Week 9, A2: the line says it isn't booked yet, never a "Booked" pill on an unbooked night.
        until { shows(hasText(DateNightPageRules.sheetLine(night)) and rowSheet) }
        val close = hasText("Close") and rowSheet
        assertGold("$name, a night's sheet", hasContentDescription("${DateNightPageRules.MARK_BOOKED}, ${night.label}"),
            inInk = listOf(hasContentDescription("Skip ${night.label}"), close))
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path(p.area, "cover-dark-night-sheet"))
        tap(p, name, DateNightPageRules.MARK_BOOKED, hasContentDescription("${DateNightPageRules.MARK_BOOKED}, ${night.label}"))
        until { cur()?.booked == true }
        if (cur()?.booked != true) fail("$name: Mark as booked didn't book ${night.label}")
        until { shows(hasContentDescription("${DateNightPageRules.UNMARK_BOOKED}, ${night.label}")) }
        assertGold("$name, a booked night's sheet", null, inInk = listOf(hasContentDescription("Skip ${night.label}"), close))
        tap(p, name, DateNightPageRules.UNMARK_BOOKED, hasContentDescription("${DateNightPageRules.UNMARK_BOOKED}, ${night.label}"))
        until { cur()?.booked == false }
        if (cur()?.booked != false) fail("$name: Mark as not booked left ${night.label} booked")
        tap(p, name, DateNightRules.SKIP_LABEL, hasContentDescription("Skip ${night.label}"))
        until { cur()?.skipped == true }
        if (cur()?.skipped != true) fail("$name: Skip this one didn't skip ${night.label}")
        tap(p, name, DateNightRules.KEEP_LABEL, hasContentDescription("Keep ${night.label}"))
        until { cur()?.skipped == false }
        if (cur()?.skipped != false) fail("$name: Keep it didn't keep ${night.label}")
        closeSheet(rowSheet)
        tap(p, name, "+ Add", hasContentDescription("Add"))
        until { shows(hasTestTag(DATE_NIGHT_EVENING_SHEET_TAG)) }
        assertTouchTargets(name)
        // Each pick saves as it's tapped, so nothing in the evening's sheet leads (week 8, A15: it had four gold things).
        assertGold("$name, the evening's sheet", null, inInk = listOf(hasText(DateNightRules.OFF_LABEL) and evening, hasText("Close") and evening))
        val time = DateNightRules.START_CHOICES.first { it != v().startMin }
        tap(p, name, LocalClock.formatMinute(time), hasText(LocalClock.formatMinute(time)) and evening)
        until { v().startMin == time }
        if (v().startMin != time) fail("$name: the ${LocalClock.formatMinute(time)} chip left the start at ${v().startMin}")
        val weekday = if (v().weekday == 6) 4 else 6
        tap(p, name, DateNightRules.WEEKDAY_CHOICES[weekday - 1], hasText(DateNightRules.WEEKDAY_CHOICES[weekday - 1]) and evening)
        until { v().weekday == weekday && v().on }
        if (v().weekday != weekday || !v().on) fail("$name: the ${DateNightRules.WEEKDAY_CHOICES[weekday - 1]} chip didn't move the evening")
        val other = v().starts.firstOrNull { !it.chosen }
        if (other != null) {
            tap(p, name, other.label, hasText(other.label) and evening)
            until { v().starts.firstOrNull { it.label == other.label }?.chosen == true }
            if (v().starts.firstOrNull { it.label == other.label }?.chosen != true) fail("$name: First night ${other.label} wasn't chosen")
        }
        // Walk-through 2026-11-15 A12 ("date-night by-hand = empty"): shot after Turn off, the page read as a fresh
        // install's. It is shot here instead, the evening's sheet open on the start, weekday and first night just moved.
        ScreenShots.reshootAfterHand(compose, p.area, "cover-dark-date-night-by-hand")
        tap(p, name, DateNightRules.OFF_LABEL, hasText(DateNightRules.OFF_LABEL) and evening)
        until { !v().on }
        if (v().on) fail("$name: Turn off left date night on")
    }

    /**
     * Works by hand, Annual leave (the page shape, slice 9): every button a 48 dp touch; a school holiday's row opens
     * its sheet and Book books its work days; Spain's row opens its sheet and Remove takes it off; + Add → A stretch of
     * leave adds one; the Allowance row's sheet moves the days a year and the leave year's start with − / +.
     */
    private fun leaveByHand(core: MekaCore) {
        val name = "leave-by-hand"
        val p = Place.LEAVE
        assertTouchTargets(name)
        fun v() = core.leaveView.value
        val sheet = hasAnyAncestor(hasTestTag(LEAVE_ROW_SHEET_TAG))
        fun closeSheet() {
            tap(p, name, "the sheet's Close", hasText("Close") and sheet)
            until { !shows(sheet) }
        }
        val holiday = v().holidays.firstOrNull { it.bookLabel != null } ?: fail("$name: no school holiday to book")
        tap(p, name, holiday.title, hasText(holiday.title) and !sheet)
        val book = hasContentDescription("${holiday.bookLabel} for ${holiday.title}") and sheet
        until { shows(book) }
        assertTouchTargets(name)
        tap(p, name, holiday.bookLabel!!, book)
        until { v().holidays.firstOrNull { it.id == holiday.id }?.bookLabel != holiday.bookLabel }
        if (v().holidays.firstOrNull { it.id == holiday.id }?.bookLabel == holiday.bookLabel) fail("$name: ${holiday.bookLabel} booked nothing for ${holiday.title}")
        closeSheet()
        val row = v().booked.firstOrNull { it.title == "Spain" } ?: fail("$name: Spain isn't booked")
        tap(p, name, row.title, hasText(row.title) and !sheet)
        until { shows(hasContentDescription("Remove ${row.title}")) }
        tap(p, name, "Remove", hasContentDescription("Remove ${row.title}"))
        until { v().booked.none { it.id == row.id } }
        if (v().booked.any { it.id == row.id }) fail("$name: Remove left ${row.title}")
        // A7: with Spain gone nothing is booked over Christmas, so it never reads "Part booked".
        v().holidays.filter { it.note == "Not booked" }.forEach { h ->
            if (LeavePageRules.holidayWhen(h) == "Part booked") fail("$name: ${h.title} reads Part booked with none booked")
        }
        until { !shows(sheet) }
        // Walk-through 2026-12-13 A8 (g13b 3, "Leave by-hand: Christmas loses its status"): Remove is tried, then Spain
        // is typed back through + Add, so the shot's Christmas holidays keep Many's status and the shot differs from
        // Many only by the holiday just booked and the day just added.
        val christmasBefore = v().holidays.firstOrNull { "Christmas" in it.title }?.let { LeavePageRules.holidayWhen(it) }
        val spainCount = v().booked.size + v().taken.size
        tap(p, name, "+ Add", hasContentDescription("Add"))
        until { shows(hasTestTag(LIFE_ADD_SHEET_TAG)) }
        type(p, name, LeaveRules.ADD_DESCRIPTION, "Spain 18 Dec – 4 Jan")
        until { v().booked.any { it.title == "Spain" } }
        if (v().booked.none { it.title == "Spain" }) fail("$name: typing Spain back booked nothing")
        if (v().booked.size + v().taken.size != spainCount + 1) fail("$name: typing Spain back added ${v().booked.size + v().taken.size - spainCount} rows")
        until { !shows(hasTestTag(LIFE_ADD_SHEET_TAG)) }
        val christmasAfter = v().holidays.firstOrNull { "Christmas" in it.title }?.let { LeavePageRules.holidayWhen(it) }
        if (christmasAfter.isNullOrEmpty()) fail("$name: with Spain back the Christmas holidays have no status (before: \"$christmasBefore\")")
        val count = v().booked.size + v().taken.size
        tap(p, name, "+ Add", hasContentDescription("Add"))
        until { shows(hasTestTag(LIFE_ADD_SHEET_TAG)) }
        type(p, name, LeaveRules.ADD_DESCRIPTION, "Mon 16 Nov")
        until { v().booked.size + v().taken.size > count }
        if (v().booked.size + v().taken.size <= count) fail("$name: Done on the field added no leave")
        until { !shows(hasTestTag(LIFE_ADD_SHEET_TAG)) }
        val days = v().allowance
        tap(p, name, LeavePageRules.ALLOWANCE, hasText("${LeaveRules.daysWord(days)} a year") and !sheet)
        until { shows(hasContentDescription("${LeavePageRules.DAYS_A_YEAR}: more")) }
        assertTouchTargets(name)
        // Walk-through 2026-12-20 A9 (g22 4): the steppers say the days and the start once; no sentence repeats them.
        if (shows(hasText(v().allowanceLine) and sheet)) fail("$name: Allowance's sheet repeats its steppers as \"${v().allowanceLine}\"")
        // A19: both steppers' − (and +) sit at the same x, whatever their values' widths.
        listOf("fewer", "more").forEach { side ->
            val xs = listOf(LeavePageRules.DAYS_A_YEAR, LeavePageRules.YEAR_STARTS).map { label ->
                compose.onNode(hasContentDescription("$label: $side")).fetchSemanticsNode().boundsInRoot.left
            }
            if (kotlin.math.abs(xs[0] - xs[1]) > 1f) fail("$name: the steppers' $side buttons don't line up (${xs[0]} vs ${xs[1]})")
        }
        tap(p, name, "+", hasContentDescription("${LeavePageRules.DAYS_A_YEAR}: more"))
        until { v().allowance == days + 1 }
        if (v().allowance != days + 1) fail("$name: + left the allowance at ${v().allowance}")
        tap(p, name, "−", hasContentDescription("${LeavePageRules.DAYS_A_YEAR}: fewer"))
        until { v().allowance == days }
        if (v().allowance != days) fail("$name: − left the allowance at ${v().allowance}")
        val month = v().yearStartMonth
        tap(p, name, "+", hasContentDescription("${LeavePageRules.YEAR_STARTS}: more"))
        until { v().yearStartMonth != month }
        if (v().yearStartMonth == month) fail("$name: + didn't move the leave year's start")
        tap(p, name, "−", hasContentDescription("${LeavePageRules.YEAR_STARTS}: fewer"))
        until { v().yearStartMonth == month }
        if (v().yearStartMonth != month) fail("$name: − didn't put the leave year's start back")
        closeSheet()
    }

    /**
     * Works by hand, Emergency card (the page shape, slice 12): every button a 48 dp touch; a line's row opens its
     * sheet and its field changes the details; + Add → each part adds a line to that part, and a PIN is turned away
     * with the words kept; a line added by mistake opens its sheet and Remove takes it off.
     * Week 6 A12: the hand no longer removes a line the card started with, so the shot after it only gains lines
     * (the school office keeps its place with its new number) instead of swapping the school office for the Dentist.
     * Walk-through week 10, A8 (g23 1): the one by-hand shot carried four changes (the school office's number, the
     * Dentist, Birth certificates and Breakdown cover; tiles 3/2/2 → 4/3/3). Now one change a shot, as Facts:
     * `cover-dark-emergency-by-hand` (the new number), the number goes back, `cover-dark-emergency-by-hand-added`
     * (the Dentist), Remove takes the Dentist off again, Birth certificates are added and removed (no shot), then
     * `cover-dark-emergency-by-hand-account` (Breakdown cover, after a PIN is turned away).
     */
    private fun emergencyByHand(core: MekaCore) {
        val name = "emergency-by-hand"
        val p = Place.EMERGENCY
        assertTouchTargets(name)
        fun v() = core.emergencyView.value
        fun rows() = v().groups.flatMap { it.rows }
        fun count(section: EmergencySection) = v().groups.firstOrNull { it.section == section.key }?.rows?.size ?: 0
        val sheet = hasAnyAncestor(hasTestTag(EMERGENCY_ROW_SHEET_TAG))
        fun closeSheet() {
            if (shows(hasText("Close") and sheet)) tap(p, name, "the sheet's Close", hasText("Close") and sheet)
            until { !shows(sheet) }
        }
        val opening = rows().associate { it.id to (it.title to EmergencyPageRules.fieldValue(it)) }
        val startedWith = opening.keys
        // Each shot differs from the opening card by the one change it is named for.
        fun assertOnly(what: String, title: String) {
            val gone = startedWith - rows().map { it.id }.toSet()
            if (gone.isNotEmpty()) fail("$name, $what: the hand took off ${gone.size} line(s) the card started with; the shot would read as a swap")
            val diff = rows().filter { r -> opening[r.id] != (r.title to EmergencyPageRules.fieldValue(r)) }.map { it.title }
            if (diff.size != 1 || !diff.single().startsWith(title)) fail("$name, $what: the shot carries $diff, not one change")
        }
        val call = v().groups.first { it.section == EmergencySection.CALL.key }.rows.firstOrNull() ?: fail("$name: no one to call")
        fun openRow(title: String) {
            tap(p, name, title, hasText(title) and !sheet)
            until { shows(hasContentDescription("Remove $title")) }
        }
        openRow(call.title)
        assertTouchTargets(name)
        // A new number for the same office, the kind of change he'd make (not a doctor's details on the school's line).
        change(p, name, EMERGENCY_CHANGE_FIELD_TAG, EmergencyPageRules.fieldValue(call), "${EmergencyPageRules.SAVE} ${call.title}", "01632 960457")
        until { rows().firstOrNull { it.id == call.id }?.detail == "01632 960457" }
        if (rows().firstOrNull { it.id == call.id }?.detail != "01632 960457") fail("$name: the sheet's field didn't change ${call.title}")
        closeSheet()
        assertOnly("the new number's shot", call.title)
        ScreenShots.reshootAfterHand(compose, p.area, "cover-dark-emergency-by-hand")
        // The number goes back, so the next shot is the Dentist alone.
        val changed = rows().first { it.id == call.id }
        openRow(changed.title)
        change(p, name, EMERGENCY_CHANGE_FIELD_TAG, EmergencyPageRules.fieldValue(changed), "${EmergencyPageRules.SAVE} ${call.title}", EmergencyPageRules.fieldValue(call))
        fun backAgain() = rows().firstOrNull { it.id == call.id }?.let { EmergencyPageRules.fieldValue(it) } == EmergencyPageRules.fieldValue(call)
        until { backAgain() }
        if (!backAgain()) fail("$name: ${call.title}'s number didn't go back to ${call.detail}")
        closeSheet()
        fun add(section: EmergencySection, line: String) {
            val i = EmergencySection.entries.indexOf(section)
            val before = count(section)
            tap(p, name, "+ Add", hasContentDescription("Add"))
            until { shows(hasTestTag(LIFE_ADD_SHEET_TAG)) }
            val choice = EmergencyPageRules.ADD_CHOICES[i]
            tap(p, name, choice.label, hasText(choice.label) and hasAnyAncestor(hasTestTag(LIFE_ADD_SHEET_TAG)))
            until { shows(hasContentDescription(EmergencyPageRules.spokenHint(choice.key)) and hasSetTextAction()) }
            if (section == EmergencySection.ACCOUNTS) {
                type(p, name, EmergencyPageRules.spokenHint(choice.key), "Bank PIN: 4821")
                until { shows(hasText(EmergencyRules.REFUSED_NUMBER)) || shows(hasText(EmergencyRules.REFUSED_SECRET)) }
                if (!shows(hasText(EmergencyRules.REFUSED_NUMBER)) && !shows(hasText(EmergencyRules.REFUSED_SECRET))) fail("$name: a PIN wasn't turned away")
                if (count(section) != before) fail("$name: a PIN went on the card")
                compose.onAllNodes(hasContentDescription(EmergencyPageRules.spokenHint(choice.key)) and hasSetTextAction())[0].performTextClearance()
                turns(300)
            }
            type(p, name, EmergencyPageRules.spokenHint(choice.key), line)
            until { count(section) > before }
            if (count(section) <= before) fail("$name: + Add → ${choice.label} added nothing")
            until { !shows(hasTestTag(LIFE_ADD_SHEET_TAG)) }
        }
        fun remove(prefix: String) {
            val row = rows().firstOrNull { it.title.startsWith(prefix) } ?: fail("$name: $prefix isn't on the card")
            openRow(row.title)
            tap(p, name, "Remove", hasContentDescription("Remove ${row.title}"))
            until { rows().none { it.id == row.id } }
            if (rows().any { it.id == row.id }) fail("$name: Remove left ${row.title}")
            closeSheet()
        }
        // Lines he'd type, not test strings (walk-through 2026-11-22 A14: "Test Who to call / by hand" sat in the shot).
        add(EmergencySection.CALL, "Dentist: Bright Smile, 01632 960555")
        assertOnly("the Dentist's shot", "Dentist")
        ScreenShots.reshootAfterHand(compose, p.area, "cover-dark-emergency-by-hand-added")
        // Remove, on the line just added, so the next shot doesn't carry it too.
        remove("Dentist")
        // A11 (walk-through 2026-12-01): not "Wills" a second time; the card already has them in the loft.
        add(EmergencySection.DOCUMENTS, "Birth certificates: filing cabinet, green folder")
        assertOnly("Birth certificates", "Birth certificates")
        remove("Birth certificates")
        add(EmergencySection.ACCOUNTS, "Breakdown cover: Roadside Plus")
        assertOnly("Breakdown cover's shot", "Breakdown cover")
        ScreenShots.reshootAfterHand(compose, p.area, "cover-dark-emergency-by-hand-account")
        assertTouchTargets(name)
    }

    /**
     * Works by hand, What Navilife knows: Copy says what it copied; Keep from AI and Let MEKA use it flip a fact; the
     * sheet's field changes it; the field adds one; Remove takes off a fact the hand added by mistake.
     * Week 6 A12: the hand no longer removes the car's reg, so the shot after it keeps the Car card and only gains
     * Spare key and Bin day instead of swapping the Car card for them.
     * Walk-through week 9, A6 (g20 12): the one by-hand shot carried three changes (the reg, Bin day and Spare key).
     * Now one change a shot: `cover-dark-facts-by-hand` (the reg), the reg goes back, `cover-dark-facts-by-hand-added`
     * (Bin day), Bin day is removed again, `cover-dark-facts-by-hand-kept` (Spare key kept from the AI).
     */
    private fun factsByHand(core: MekaCore) {
        val name = "facts-by-hand"
        val p = Place.FACTS
        assertTouchTargets(name)
        fun rows() = core.factsView.value.groups.flatMap { it.rows }
        val sheet = hasAnyAncestor(hasTestTag(FACTS_ROW_SHEET_TAG))
        fun closeSheet() {
            if (shows(hasText("Close") and sheet)) tap(p, name, "the sheet's Close", hasText("Close") and sheet)
            until { !shows(sheet) }
        }
        val startedWith = rows().map { it.id }.toSet()
        val startValues = rows().associate { it.id to it.value }
        val car = rows().firstOrNull { it.label.startsWith("Car reg") } ?: fail("$name: no car reg")
        fun cur() = rows().firstOrNull { it.id == car.id }
        // The fact's row opens its sheet: Copy, Keep from AI, the field and Remove are all in there.
        tap(p, name, car.label, hasText(car.label) and !sheet)
        until { shows(hasContentDescription("Remove ${car.label}")) }
        assertTouchTargets(name)
        tap(p, name, FactRules.COPY_BUTTON, hasContentDescription(car.copySpoken))
        val copied = hasText(FactRules.copiedLine(car))
        until { shows(copied) }
        if (!shows(copied)) fail("$name: Copy didn't say \"${FactRules.copiedLine(car)}\"")
        tap(p, name, car.aiButton, hasContentDescription("${car.aiButton}: ${car.label}"))
        until { cur()?.keptFromAi != car.keptFromAi }
        if (cur()?.keptFromAi == car.keptFromAi) fail("$name: ${car.aiButton} didn't change ${car.label}")
        val back = cur() ?: fail("$name: ${car.label} went")
        tap(p, name, back.aiButton, hasContentDescription("${back.aiButton}: ${back.label}"))
        until { cur()?.keptFromAi == car.keptFromAi }
        if (cur()?.keptFromAi != car.keptFromAi) fail("$name: ${back.aiButton} didn't put ${car.label} back")
        change(p, name, FACTS_CHANGE_FIELD_TAG, FactsPageRules.fieldValue(cur() ?: car), "${FactsPageRules.SAVE} ${car.label}", "XY99 ZZZ")
        until { cur()?.value == "XY99 ZZZ" }
        if (cur()?.value != "XY99 ZZZ") fail("$name: the sheet's field didn't change ${car.label}")
        closeSheet()
        // The values the page started with, by fact, so each shot can be checked to differ by its one change only.
        val opening = startValues
        fun changed() = rows().filter { r -> opening[r.id] != r.value }.map { it.label }
        fun assertOnly(what: String, labels: Set<String>) {
            val gone = startedWith - rows().map { it.id }.toSet()
            if (gone.isNotEmpty()) fail("$name, $what: the hand took off ${gone.size} fact(s) the page started with")
            val diff = changed().toSet()
            if (diff.size != 1 || diff.none { d -> labels.any { d.startsWith(it) } }) fail("$name, $what: the shot carries $diff, not one change")
        }
        assertOnly("the reg's shot", setOf(car.label))
        ScreenShots.reshootAfterHand(compose, p.area, "cover-dark-facts-by-hand")
        // The reg goes back, so the next shot is Bin day alone.
        tap(p, name, car.label, hasText(car.label) and !sheet)
        until { shows(hasContentDescription("Remove ${car.label}")) }
        change(p, name, FACTS_CHANGE_FIELD_TAG, "XY99 ZZZ", "${FactsPageRules.SAVE} ${car.label}", FactsPageRules.fieldValue(car))
        until { cur()?.value == car.value }
        if (cur()?.value != car.value) fail("$name: the reg didn't go back to ${car.value}")
        closeSheet()
        fun add(choice: AddChoice, line: String, refuseFirst: Boolean) {
            val before = rows().size
            tap(p, name, "+ Add", hasContentDescription("Add"))
            until { shows(hasTestTag(LIFE_ADD_SHEET_TAG)) }
            tap(p, name, choice.label, hasText(choice.label) and hasAnyAncestor(hasTestTag(LIFE_ADD_SHEET_TAG)))
            until { shows(hasContentDescription(FactsPageRules.spokenHint(choice.key)) and hasSetTextAction()) }
            if (refuseFirst) {
                type(p, name, FactsPageRules.spokenHint(choice.key), "Savings card: 4929 1234 5678 9012")
                until { shows(hasText(FactRules.REFUSED_BANK)) }
                if (!shows(hasText(FactRules.REFUSED_BANK))) fail("$name: a card number wasn't turned away")
                if (rows().size != before) fail("$name: a card number went on the page")
                compose.onAllNodes(hasContentDescription(FactsPageRules.spokenHint(choice.key)) and hasSetTextAction())[0].performTextClearance()
                turns(300)
            }
            type(p, name, FactsPageRules.spokenHint(choice.key), line)
            until { rows().size > before }
            if (rows().size <= before) fail("$name: + Add → ${choice.label} added nothing")
            until { !shows(hasTestTag(LIFE_ADD_SHEET_TAG)) }
        }
        // + Add → A fact: Bin day (a card number is turned away first), its own shot, then Remove takes it off again.
        val factChoice = FactsPageRules.ADD_CHOICES.first { it.key == FactsPageRules.ADD_FACT }
        add(factChoice, "Bin day: Thursday, black and green take turns", refuseFirst = true)
        val bin = rows().firstOrNull { it.label.startsWith("Bin day") } ?: fail("$name: Bin day isn't on the page")
        if (rows().size != startedWith.size + 1) fail("$name, Bin day's shot: ${rows().size - startedWith.size} facts added, not one")
        if (changed().isNotEmpty() && changed().any { !it.startsWith("Bin day") }) fail("$name, Bin day's shot: also carries ${changed()}")
        ScreenShots.reshootAfterHand(compose, p.area, "cover-dark-facts-by-hand-added")
        tap(p, name, bin.label, hasText(bin.label) and !sheet)
        until { shows(hasContentDescription("Remove ${bin.label}")) }
        tap(p, name, "Remove", hasContentDescription("Remove ${bin.label}"))
        until { rows().none { it.id == bin.id } }
        if (rows().any { it.id == bin.id }) fail("$name: Remove left ${bin.label}")
        closeSheet()
        // + Add → A fact kept from the AI: Spare key, the last shot, the one change on the opening page.
        val keptChoice = FactsPageRules.ADD_CHOICES.first { FactsPageRules.keepsFromAi(it.key) }
        add(keptChoice, "Spare key: in the shed, under the blue pot", refuseFirst = false)
        if (rows().none { it.label == "Spare key" && it.keptFromAi }) fail("$name: + Add → ${keptChoice.label} didn't keep it from the AI")
        val gone = startedWith - rows().map { it.id }.toSet()
        if (gone.isNotEmpty()) fail("$name: the hand took off ${gone.size} fact(s) the page started with; the shot would read as a swap")
        val added = rows().filter { it.id !in startedWith }.map { it.label }
        if (added != listOf("Spare key")) fail("$name, Spare key's shot: added $added, not Spare key alone")
        if (changed().any { it != "Spare key" }) fail("$name, Spare key's shot: also carries ${changed()}")
        ScreenShots.reshootAfterHand(compose, p.area, "cover-dark-facts-by-hand-kept")
        assertTouchTargets(name)
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun dateNightByHand() {
        dateNightByHand(shoot(Place.DATE_NIGHT, "cover-dark-date-night-by-hand", Fill.MANY)) // reshot inside (A15, A12)
    }
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun leaveByHand() {
        leaveByHand(shoot(Place.LEAVE, "cover-dark-leave-by-hand", Fill.MANY))
        ScreenShots.reshootAfterHand(compose, Place.LEAVE.area, "cover-dark-leave-by-hand") // walk-through A15
    }
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun emergencyByHand() {
        // Walk-through A15 then week 10 A8: the hand takes its own three shots, one change each.
        emergencyByHand(shoot(Place.EMERGENCY, "cover-dark-emergency-by-hand", Fill.MANY))
    }
    /** Week 8, A15: words only Annual leave's ⓘ says ([LeavePageRules.INFO]); the page's foot that said them is gone. */
    private fun assertNoLeaveHelp(name: String) {
        listOf("a day off on both apps", "no work band", "Nothing is sent anywhere").forEach { w ->
            if (shows(ScreenShots.plainText(w, substring = true))) fail("$name: \"$w\" is open; it belongs behind the ⓘ")
        }
    }

    /**
     * Works by hand (week 8, A15): the ⓘ opens the whole help, its quote never broken, and folds it away; a school
     * holiday's sheet has Book as its one gold thing; a stretch's and Allowance's have none; a line with no date is turned
     * away in amber and stays to fix.
     */
    private fun leaveHelpByHand() {
        val name = "cover-dark-help"
        val p = Place.LEAVE
        val core = shoot(p, name, Fill.MANY)
        fun v() = core.leaveView.value
        fun snap(shot: String) = compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path(p.area, shot))
        val sheet = hasAnyAncestor(hasTestTag(LEAVE_ROW_SHEET_TAG))
        val addSheet = hasAnyAncestor(hasTestTag(LIFE_ADD_SHEET_TAG))
        val closeIt = hasText("Close") and sheet
        fun closeSheet() {
            tap(p, name, "the sheet's Close", closeIt)
            until { !shows(sheet) }
        }
        val info = hasContentDescription(LifePageRules.INFO_LABEL)
        val help = ScreenShots.plainText(LeavePageRules.INFO)
        tap(p, name, "the ⓘ", info)
        until { shows(help) }
        if (!shows(help)) fail("$name: the ⓘ didn't open the help")
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertNoLoneWords(compose, name, listOf(LeavePageRules.INFO))
        // Walk-through 2026-11-22, A22: no laid line of the help opens a quote it doesn't close.
        compose.onAllNodes(help, useUnmergedTree = true).fetchSemanticsNodes().forEach { n ->
            val results = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
            n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
            val r = results.firstOrNull() ?: return@forEach
            val text = r.layoutInput.text.text
            (0 until r.lineCount).map { text.substring(r.getLineStart(it), r.getLineEnd(it)) }.forEach { l ->
                if (l.count { it == '“' } != l.count { it == '”' }) fail("$name: the help breaks inside its quote: \"${DateGlue.plain(l).trim()}\"")
            }
        }
        snap(name)
        tap(p, name, "the ⓘ", info)
        until { !shows(help) }
        assertNoLeaveHelp(name)
        // A school holiday: Book leads.
        val holiday = v().holidays.firstOrNull { it.bookLabel != null } ?: fail("$name: no school holiday to book")
        tap(p, name, holiday.title, hasText(holiday.title) and !sheet)
        val book = hasContentDescription("${holiday.bookLabel} for ${holiday.title}") and sheet
        until { shows(book) }
        snap("cover-dark-holiday-sheet")
        assertGold("$name, a holiday's sheet", book, inInk = listOf(closeIt))
        closeSheet()
        // A stretch: its days and Remove, nothing gold.
        tap(p, name, "Spain", hasText("Spain") and !sheet)
        until { shows(hasContentDescription("Remove Spain")) }
        snap("cover-dark-stretch-sheet")
        assertGold("$name, a stretch's sheet", null, inInk = listOf(hasContentDescription("Remove Spain"), closeIt))
        closeSheet()
        // Allowance: the steppers in ink.
        tap(p, name, LeavePageRules.ALLOWANCE, hasText("${LeaveRules.daysWord(v().allowance)} a year") and !sheet)
        val more = hasContentDescription("${LeavePageRules.DAYS_A_YEAR}: more")
        until { shows(more) }
        snap("cover-dark-allowance-sheet")
        assertGold("$name, Allowance's sheet", null, inInk = listOf(more, hasContentDescription("${LeavePageRules.YEAR_STARTS}: fewer"), closeIt))
        closeSheet()
        // + Add: a line with no date is turned away, and stays in the field.
        tap(p, name, "+ Add", hasContentDescription("Add"))
        until { shows(hasTestTag(LIFE_ADD_SHEET_TAG)) }
        val typed = "Somewhere sunny"
        type(p, name, LeaveRules.ADD_DESCRIPTION, typed)
        until { shows(hasText(LeaveRules.NOT_READ) and addSheet) }
        if (!shows(hasText(LeaveRules.NOT_READ) and addSheet)) fail("$name: leave with no date wasn't turned away")
        if (!shows(hasText(typed) and hasSetTextAction())) fail("$name: the refused line left the field; it stays to fix")
        // Week 9, A8 (g22 1): the refused sheet has an Add to tap the fixed words in with, its one gold thing.
        val add = hasTestTag(LEAVE_SHEET_ADD_TAG) and addSheet
        if (!shows(add)) fail("$name: the refused sheet has no Add to try the fixed words")
        snap("cover-dark-add-refused")
        assertGold("$name, + Add's sheet", add, inInk = listOf(hasText("Close") and addSheet))
        val count = v().booked.size + v().taken.size
        compose.onAllNodes(hasText(typed) and hasSetTextAction())[0].performTextInput(" Mon 16 Nov")
        turns(500)
        tap(p, name, LeavePageRules.ADD_BUTTON, add)
        until { v().booked.size + v().taken.size > count }
        if (v().booked.size + v().taken.size <= count) fail("$name: the sheet's Add booked nothing once the words were fixed")
        until { !shows(hasTestTag(LIFE_ADD_SHEET_TAG)) }
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun leaveHelp() { leaveHelpByHand() }

    /** Week 8, A15: words only the Emergency card's ⓘ says ([EmergencyPageRules.INFO]); the page's foot that said them is gone. */
    private fun assertNoEmergencyHelp(name: String) {
        listOf("family page", "turned away", "card or account numbers").forEach { w ->
            if (shows(ScreenShots.plainText(w, substring = true))) fail("$name: \"$w\" is open; it belongs behind the ⓘ")
        }
    }

    /**
     * Works by hand (week 8, A15): the ⓘ opens the whole help and folds it away; someone to call opens their sheet, where
     * nothing is gold; + Add's sheet, a part picked and a PIN turned away, has no gold either (the refusal is amber).
     */
    private fun emergencyHelpByHand() {
        val name = "cover-dark-help"
        val p = Place.EMERGENCY
        val core = shoot(p, name, Fill.MANY)
        val sheet = hasAnyAncestor(hasTestTag(EMERGENCY_ROW_SHEET_TAG))
        val addSheet = hasAnyAncestor(hasTestTag(LIFE_ADD_SHEET_TAG))
        val info = hasContentDescription(LifePageRules.INFO_LABEL)
        val help = ScreenShots.plainText(EmergencyPageRules.INFO)
        tap(p, name, "the ⓘ", info)
        until { shows(help) }
        if (!shows(help)) fail("$name: the ⓘ didn't open the help")
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertNoLoneWords(compose, name, listOf(EmergencyPageRules.INFO))
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path(p.area, name))
        tap(p, name, "the ⓘ", info)
        until { !shows(help) }
        assertNoEmergencyHelp(name)
        val gp = core.emergencyView.value.groups.first { it.section == EmergencySection.CALL.key }.rows.first()
        tap(p, name, gp.title, hasText(gp.title) and !sheet)
        until { shows(hasContentDescription("Remove ${gp.title}")) }
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path(p.area, "cover-dark-line-sheet"))
        // Walk-through 2026-12-20 A2 (g20 1): the field holds the line's details, not an empty field under a phone-number
        // example, and no Save shows until they're changed.
        assertFieldHolds(name, EMERGENCY_CHANGE_FIELD_TAG, EmergencyPageRules.fieldValue(gp))
        if (shows(hasContentDescription("${EmergencyPageRules.SAVE} ${gp.title}"))) fail("$name: Save shows before anything changed")
        assertGold("$name, a line's sheet", null, inInk = listOf(hasContentDescription("Remove ${gp.title}"), hasText("Close") and sheet))
        tap(p, name, "the sheet's Close", hasText("Close") and sheet)
        until { !shows(sheet) }
        tap(p, name, "+ Add", hasContentDescription("Add"))
        until { shows(hasTestTag(LIFE_ADD_SHEET_TAG)) }
        val choice = EmergencyPageRules.ADD_CHOICES.last()
        tap(p, name, choice.label, hasText(choice.label) and addSheet)
        until { shows(hasContentDescription(EmergencyPageRules.spokenHint(choice.key)) and hasSetTextAction()) }
        type(p, name, EmergencyPageRules.spokenHint(choice.key), "Bank PIN: 4821")
        until { shows(hasText(EmergencyRules.REFUSED_SECRET)) }
        if (!shows(hasText(EmergencyRules.REFUSED_SECRET))) fail("$name: a PIN wasn't turned away")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path(p.area, "cover-dark-add-refused"))
        assertGold("$name, + Add's sheet", null, inInk = listOf(hasText("Close") and addSheet))
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun emergencyHelp() { emergencyHelpByHand() }

    /** Week 8, A15: words only What Navilife knows' ⓘ says ([FactsPageRules.INFO]); the page's foot that said them is gone. */
    private fun assertNoFactsHelp(name: String) {
        listOf("in your own Navilife data only", "only when a question needs it", "bank or ID numbers").forEach { w ->
            if (shows(ScreenShots.plainText(w, substring = true))) fail("$name: \"$w\" is open; it belongs behind the ⓘ")
        }
    }

    /** Week 8, A15 ([FactsGold], [EmergencyGold]): [gold] is the one thing that says it's gold (null: nothing does); each of [inInk] says it isn't. */
    private fun assertGold(name: String, gold: SemanticsMatcher?, inInk: List<SemanticsMatcher>) {
        fun marked(on: Boolean) = SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, on)
        fun count(m: SemanticsMatcher) = compose.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().size
        val want = if (gold == null) 0 else 1
        if (count(marked(true)) != want) fail("$name: ${count(marked(true))} gold things, not $want")
        if (gold != null && count(marked(true) and gold) != 1) fail("$name: the gold thing isn't ${gold.description}")
        inInk.forEach { if (count(marked(false) and it) == 0) fail("$name: ${it.description} isn't in ink") }
    }

    /**
     * Works by hand (week 8, A15): the ⓘ opens the whole help and folds it away; a fact kept from the AI opens its sheet,
     * where Copy is the one gold thing and "Kept from AI", its other actions and Close are in ink.
     */
    private fun factsHelpByHand() {
        val name = "cover-dark-help"
        val p = Place.FACTS
        val core = shoot(p, name, Fill.MANY)
        val sheet = hasAnyAncestor(hasTestTag(FACTS_ROW_SHEET_TAG))
        val info = hasContentDescription(LifePageRules.INFO_LABEL)
        val help = ScreenShots.plainText(FactsPageRules.INFO)
        tap(p, name, "the ⓘ", info)
        until { shows(help) }
        if (!shows(help)) fail("$name: the ⓘ didn't open the help")
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertNoLoneWords(compose, name, listOf(FactsPageRules.INFO))
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path(p.area, name))
        tap(p, name, "the ⓘ", info)
        until { !shows(help) }
        assertNoFactsHelp(name)
        val kept = core.factsView.value.groups.flatMap { it.rows }.first { it.keptFromAi }
        tap(p, name, kept.label, hasText(kept.label) and !sheet)
        until { shows(hasContentDescription(kept.copySpoken)) }
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path(p.area, "cover-dark-fact-sheet"))
        assertNoFactsHelp(name)
        listOf(kept.copySpoken, "${kept.aiButton}: ${kept.label}", "Remove ${kept.label}").forEach {
            ScreenShots.assertPill(compose, "$name, a fact's sheet", it, hasContentDescription(it))
        }
        assertGold("$name, a fact's sheet", hasContentDescription(kept.copySpoken).takeIf { FactsGold.COPY_IS_GOLD }, inInk = listOf(
            hasText(FactRules.KEPT_LINE) and sheet, hasContentDescription("${kept.aiButton}: ${kept.label}"),
            hasContentDescription("Remove ${kept.label}"), hasText("Close") and sheet,
        ))
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun factsHelp() { factsHelpByHand() }
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun factsByHand() {
        // Walk-through A15 then week 9 A6: the hand takes its own three shots, one change each.
        factsByHand(shoot(Place.FACTS, "cover-dark-facts-by-hand", Fill.MANY))
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun dateNightCoverEmpty() { shoot(Place.DATE_NIGHT, "cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun dateNightCoverOne() { shoot(Place.DATE_NIGHT, "cover-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun dateNightCoverMany() { shoot(Place.DATE_NIGHT, "cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun dateNightCoverManyLight() { shoot(Place.DATE_NIGHT, "cover-light-many", Fill.MANY, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun dateNightInnerEmpty() { shoot(Place.DATE_NIGHT, "inner-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun dateNightInnerMany() { shoot(Place.DATE_NIGHT, "inner-dark-many", Fill.MANY) }

    @Test @Config(qualifiers = ScreenShots.COVER) fun leaveCoverEmpty() { shoot(Place.LEAVE, "cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun leaveCoverOne() { shoot(Place.LEAVE, "cover-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun leaveCoverMany() { shoot(Place.LEAVE, "cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun leaveCoverManyLight() { shoot(Place.LEAVE, "cover-light-many", Fill.MANY, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun leaveInnerEmpty() { shoot(Place.LEAVE, "inner-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun leaveInnerMany() { shoot(Place.LEAVE, "inner-dark-many", Fill.MANY) }

    @Test @Config(qualifiers = ScreenShots.COVER) fun emergencyCoverEmpty() { shoot(Place.EMERGENCY, "cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun emergencyCoverOne() { shoot(Place.EMERGENCY, "cover-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun emergencyCoverMany() { shoot(Place.EMERGENCY, "cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun emergencyCoverManyLight() { shoot(Place.EMERGENCY, "cover-light-many", Fill.MANY, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun emergencyInnerEmpty() { shoot(Place.EMERGENCY, "inner-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun emergencyInnerMany() { shoot(Place.EMERGENCY, "inner-dark-many", Fill.MANY) }

    @Test @Config(qualifiers = ScreenShots.COVER) fun factsCoverEmpty() { shoot(Place.FACTS, "cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun factsCoverOne() { shoot(Place.FACTS, "cover-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun factsCoverMany() { shoot(Place.FACTS, "cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun factsCoverManyLight() { shoot(Place.FACTS, "cover-light-many", Fill.MANY, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun factsInnerEmpty() { shoot(Place.FACTS, "inner-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun factsInnerMany() { shoot(Place.FACTS, "inner-dark-many", Fill.MANY) }
}
