package os.meka.android.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import androidx.compose.ui.text.AnnotatedString
import os.meka.core.domain.TripListRules
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import os.meka.android.ask.TRIP_GOING_SHEET_TAG
import os.meka.android.ask.TripListsPane
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.core.domain.TripGroupRules
import os.meka.core.domain.TripList
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Trip lists, slice 1: a trip's To pack on the Fold's cover and inner screens (Dark, and Light on the cover), read for
 * nonsense and words broken in two, saved under `trip-lists/`; a tick shows in the next frame; and (slice 2b) an empty
 * trip starts from the last trip's lists. Invented data (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class TripListsScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    /**
     * Walk-through 2026-11-15 A13: the same day as Trips and the rest of the shots (Wed 21 Oct 2026, 17:15 in London),
     * so Seville is "7 days to go" here as Trips' "in 7 days" (it said "2 days to go" on Mon 26 Oct).
     */
    private val now = 1_792_599_300_000L

    private fun core(): MekaCore = MekaCore(
        householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
        secureRandom = Random(41), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    private fun filled(theme: ThemeChoice): Pair<MekaCore, String> {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        val core = core()
        context.useCoreForScreens(core)
        val tripId = runBlocking {
            core.tick()
            // Walk-through 2026-12-20 A4 (g19 3): the Vault's documents, as Trips reads them, so To pack's Documents
            // says the same count as Trips' travel documents ("1 of 4" sat beside Trips' "3" with nothing joining them).
            ShotLife.VAULT_DOCUMENTS.forEach { check(!core.addDocument(it).refused) }
            check(!core.addTrip(ShotLife.NEXT_TRIP).refused)
            val id = core.tripsView.value.rows.single().id
            // Week 10, A8 (g21 2): To pack's Documents are the Vault's three for the trip, as Trips lists them (his and
            // Alex's passports, his one GHIC), never "Passports × 4", "GHIC cards × 4" and boarding passes beside them.
            listOf(
                "passports × 2", "GHIC card", "t-shirts × 5 for me", "kids outfits × 10",
                "jumpers × 4", "toothbrushes and paste", "phone chargers × 3", "kids tablets × 2", "buy sun cream",
                "buy EU plug adapters × 2", "before we leave: put the bins out",
            ).forEach { check(!core.addTripItem(id, it, TripList.PACK).refused) }
            val pass = core.tripListsView.value.single().tab(TripList.PACK).groups.first().rows.first().id
            core.tickTripItem(pass, true)
            core.tick()
            val docs = core.tripListsView.value.single().tab(TripList.PACK).groups.first { it.name == TripListRules.DOCUMENTS_GROUP }
            assertEquals("3 in the Vault for this trip · all last the trip", docs.note, "To pack's Documents doesn't say Trips' count")
            assertEquals(setOf("Passports" to "× 2", "GHIC card" to ""), docs.rows.map { it.text to it.qty }.toSet(), "To pack's Documents aren't Trips' documents")
            id
        }
        return core to tripId
    }

    /** Slice 3b: Not now on every card (more can surface after each), so the rows sit where the older tests expect. */
    private fun putAwaySuggestions(core: MekaCore, tripId: String) = runBlocking {
        repeat(6) {
            val keys = core.tripListsView.value.single { it.tripId == tripId }.suggestions.flatMap { c -> c.chips.map { it.key } }
            if (keys.isNotEmpty()) core.dismissTripSuggestions(tripId, keys)
        }
        core.tick()
    }

    private fun show(core: MekaCore, tripId: String) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    TripListsPane(core, tripId, onBack = {})
                }
            }
        }
        compose.mainClock.advanceTimeBy(3_000L)
        compose.waitForIdle()
    }

    private fun shoot(name: String, theme: ThemeChoice = ThemeChoice.DARK) {
        val (core, tripId) = filled(theme)
        show(core, tripId)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("trip-lists", name))
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertShows(compose, name, "Seville trip")
        ScreenShots.assertShows(compose, name, "7 days to go")
        ScreenShots.assertNotCornerClipped(compose, name, "7 days to go")
        // Week 10, A2 (g21 1): on the cover Documents' note wraps, and the head's words must not sit in a rounded corner.
        ScreenShots.assertNotCornerClipped(compose, name, "Documents")
        ScreenShots.assertNotCornerClipped(compose, name, "3 in the Vault for this trip")
        // A19: lists with things on them keep their tracks.
        compose.onNodeWithTag("trip-bar-Packed-true", useUnmergedTree = true).assertExists()
        // Walk-through 2026-11-02 A9: each "⋯" is a whole 48 × 48 target, not as wide as its glyph.
        ScreenShots.assertWholeTargets(compose, name)
        // Walk-through 2026-11-08 A13: the groups' fold marks and every ⋯ are drawn, not bare glyphs.
        assertTrue(ScreenShots.assertDrawnMarks(compose, name) > 0, "$name: no drawn fold marks or ⋯ buttons")
        // Walk-through 2026-12-01 A16: the add field's Add is Trip lists' one gold button; Obi's Add all is outlined and
        // the picked whose filter is filled in ink.
        val gold = compose.onAllNodes(SemanticsMatcher.expectValue(os.meka.android.ask.GoldActionKey, true), useUnmergedTree = true).fetchSemanticsNodes()
        assertEquals(1, gold.size, "$name: ${gold.size} gold buttons, not one")
        compose.onNode(hasTestTag("trip-add") and SemanticsMatcher.expectValue(os.meka.android.ask.GoldActionKey, true), useUnmergedTree = true).assertExists()
        compose.onNode(hasTestTag("trip-who-EVERYONE") and SemanticsMatcher.expectValue(os.meka.android.ask.GoldActionKey, false), useUnmergedTree = true).assertExists()
        if (compose.onAllNodesWithTag("trip-suggest-add-all", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
            compose.onNode(hasTestTag("trip-suggest-add-all") and SemanticsMatcher.expectValue(os.meka.android.ask.GoldActionKey, false), useUnmergedTree = true).assertExists()
            // Week 9, A15 (g19 7): its ring is the strong ink, not gold.
            compose.onNode(hasTestTag("trip-suggest-add-all") and SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, false), useUnmergedTree = true).assertExists()
        }
        // Week 9, A15 (g19 7): "‹ Trips" is checked and in ink, and nothing else is lit gold beside Add.
        compose.onNode(hasTestTag(os.meka.android.ask.TRIP_BACK_TAG) and SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, false), useUnmergedTree = true).assertExists()
        val lit = compose.onAllNodes(SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, true), useUnmergedTree = true).fetchSemanticsNodes()
        assertEquals(0, lit.size, "$name: ${lit.size} lit gold beside Add")
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun packCoverDark() = shoot("cover-dark-pack")
    @Test @Config(qualifiers = ScreenShots.COVER) fun packCoverLight() = shoot("cover-light-pack", ThemeChoice.LIGHT)
    @Test @Config(qualifiers = ScreenShots.INNER) fun packInnerDark() = shoot("inner-dark-pack")

    @Test
    @Config(qualifiers = ScreenShots.COVER)
    fun aTickShowsInTheNextFrame() {
        val (core, tripId) = filled(ThemeChoice.DARK)
        putAwaySuggestions(core, tripId)
        show(core, tripId)
        val ghic = core.tripListsView.value.single().tab(TripList.PACK).groups.first().rows.first { it.text == "GHIC card" }
        compose.onNodeWithTag("trip-item-${ghic.id}").performClick()
        compose.mainClock.advanceTimeBy(16L)
        compose.onNodeWithTag("trip-item-${ghic.id}")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Ticked"))
        // The core's write lands after: the view then says the same.
        compose.mainClock.autoAdvance = true
        compose.waitUntil(5_000L) {
            core.tripListsView.value.single().tab(TripList.PACK).groups.first().rows.first { it.id == ghic.id }.done
        }
        // Documents is the passports (ticked in the fixture) and the GHIC card, so nothing is left to tick in it.
        assertEquals(0, core.tripListsView.value.single().tab(TripList.PACK).groups.first().rows.count { !it.done })
    }

    /** Editing slice 4a: a short To pack (Documents: Passports, Boarding passes; Clothes: T-shirts), so it all fits. */
    private fun small(): Pair<MekaCore, String> {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, ThemeChoice.DARK)
        val core = core()
        context.useCoreForScreens(core)
        val tripId = runBlocking {
            core.tick()
            check(!core.addTrip(ShotLife.NEXT_TRIP).refused)
            val id = core.tripsView.value.rows.single().id
            listOf("passports", "boarding passes", "t-shirts").forEach { check(!core.addTripItem(id, it, TripList.PACK).refused) }
            core.tick()
            id
        }
        putAwaySuggestions(core, tripId)
        return core to tripId
    }

    /** Scrolls to [m] with the clock running (a paused clock can't scroll a lazy list), then pauses it again. */
    private fun scrollTo(m: SemanticsMatcher) {
        compose.mainClock.autoAdvance = true
        compose.onNodeWithTag("trip-lists").performScrollToNode(m)
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    private fun scrollTo(tag: String) = scrollTo(hasTestTag(tag))

    @Test
    @Config(qualifiers = ScreenShots.INNER)
    fun aThingMovesToAnotherGroupInTheNextFrame() {
        // Editing slice 4a: ⋯ on a row opens its sheet; a group chip moves it there at once, then the core agrees.
        val (core, tripId) = small()
        show(core, tripId)
        val boarding = core.tripListsView.value.single().tab(TripList.PACK).groups.first().rows.first { it.text == "Boarding passes" }
        scrollTo("trip-item-more-${boarding.id}")
        compose.onNodeWithTag("trip-item-more-${boarding.id}").performClick()
        compose.mainClock.advanceTimeBy(500L)
        scrollTo("trip-item-group-Clothes")
        compose.onNodeWithTag("trip-item-group-Clothes").performClick()
        compose.mainClock.advanceTimeBy(16L)
        // The sheet (now under Clothes) shows Clothes as its group.
        scrollTo("trip-item-group-Clothes")
        compose.onNodeWithTag("trip-item-group-Clothes")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Selected"))
        compose.mainClock.autoAdvance = true
        compose.waitUntil(5_000L) {
            core.tripListsView.value.single().tab(TripList.PACK).groups.first { it.name == "Clothes" }.rows.any { it.id == boarding.id }
        }
    }

    @Test
    @Config(qualifiers = ScreenShots.COVER)
    fun theFieldsAddButtonAddsWhatWasTyped() {
        // Beside its mockup (2026-10-30): the add field ends on a gold Add; a tap adds what's typed and clears the field.
        val (core, tripId) = small()
        show(core, tripId)
        val field = hasSetTextAction() and hasContentDescription(TripListRules.ADD_DESCRIPTION)
        compose.mainClock.autoAdvance = true
        compose.onNode(field).performTextInput("pack 2 chargers")
        compose.waitForIdle()
        compose.onNodeWithTag("trip-add").performClick()
        compose.waitUntil(5_000L) {
            core.tripListsView.value.single { it.tripId == tripId }.tab(TripList.PACK).groups.flatMap { it.rows }
                .any { it.text.contains("charger", ignoreCase = true) }
        }
        compose.onNode(field).assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("")))
    }

    @Test
    @Config(qualifiers = ScreenShots.INNER)
    fun aGroupIsRenamedFromItsMenu() {
        val (core, tripId) = small()
        show(core, tripId)
        scrollTo("trip-group-more-Clothes")
        compose.onNodeWithTag("trip-group-more-Clothes").performClick()
        compose.mainClock.advanceTimeBy(500L)
        scrollTo("trip-group-rename")
        compose.onNodeWithTag("trip-group-rename").performClick()
        compose.mainClock.advanceTimeBy(500L)
        val field = hasSetTextAction() and hasContentDescription(TripGroupRules.RENAME_HINT)
        scrollTo(field)
        // The field must recompose with the text before Done reads it, so the clock runs here.
        compose.mainClock.autoAdvance = true
        compose.onNode(field).performTextInput("Outfits")
        compose.waitForIdle()
        compose.onNode(field).performImeAction()
        compose.waitForIdle()
        scrollTo("trip-group-more-Outfits")
        compose.onNodeWithTag("trip-group-more-Outfits").assertExists()
        compose.mainClock.autoAdvance = true
        compose.waitUntil(5_000L) {
            core.tripListsView.value.single().tab(TripList.PACK).groups.any { it.name == "Outfits" }
        }
    }

    @Test
    @Config(qualifiers = ScreenShots.COVER)
    fun anEmptyTripStartsFromTheLastTripsLists() {
        val (core, sevilleId) = filled(ThemeChoice.DARK)
        val rome = runBlocking {
            check(!core.addTrip(ShotLife.LATER_TRIP).refused)
            core.tick()
            core.tripsView.value.rows.first { it.id != sevilleId }.id
        }
        show(core, rome)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("trip-lists", "cover-dark-start-from"))
        ScreenShots.assertSensible(compose, "cover-dark-start-from")
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-start-from")
        ScreenShots.assertShows(compose, "cover-dark-start-from", "Start from Seville trip")
        // A19 (walk-through 2026-11-08): "Nothing yet" draws no empty track; the cards keep one height.
        compose.onNodeWithTag("trip-bar-Bought-false", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("trip-bar-Packed-false", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("trip-start-from").performClick()
        compose.mainClock.autoAdvance = true
        compose.waitUntil(5_000L) { core.tripListsView.value.single { it.tripId == rome }.packed.total == 8 }
        // Copied unticked (Seville's passports were ticked), and the offer has gone.
        assertEquals(null, core.tripListsView.value.single { it.tripId == rome }.startFrom)
        assertEquals(0, core.tripListsView.value.single { it.tripId == rome }.packed.done)
        assertEquals("1 of 8", core.tripListsView.value.single { it.tripId == sevilleId }.packed.line)
    }

    @Test
    @Config(qualifiers = ScreenShots.COVER)
    fun anEmptyTripStartsFromASavedTemplate() {
        val (core, sevilleId) = filled(ThemeChoice.DARK)
        assertEquals("Save as a template for next time", core.tripListsView.value.single().saveTemplate)
        val rome = runBlocking {
            check(!core.saveTripTemplate(sevilleId).refused)
            check(!core.addTrip(ShotLife.LATER_TRIP).refused)
            core.tick()
            core.tripsView.value.rows.first { it.id != sevilleId }.id
        }
        show(core, rome)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("trip-lists", "cover-dark-start-template"))
        ScreenShots.assertSensible(compose, "cover-dark-start-template")
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-start-template")
        ScreenShots.assertShows(compose, "cover-dark-start-template", "Start from your Seville template")
        compose.onNodeWithTag("trip-start-template").performClick()
        compose.mainClock.autoAdvance = true
        compose.waitUntil(5_000L) { core.tripListsView.value.single { it.tripId == rome }.packed.total == 8 }
        assertEquals(0, core.tripListsView.value.single { it.tripId == rome }.packed.done)
    }

    @Test
    @Config(qualifiers = ScreenShots.COVER)
    fun whosGoingAndTheLeaveTimeShowInTheHeader() {
        val (core, tripId) = filled(ThemeChoice.DARK)
        runBlocking {
            check(core.setTripGoing(tripId, "me", true))
            check(core.setTripGoing(tripId, "partner", true))
            check(!core.setTripLeave(tripId, "6.30am").refused)
            core.tick()
        }
        show(core, tripId)
        compose.mainClock.advanceTimeBy(1_000L)
        compose.waitForIdle()
        val name = "cover-dark-going"
        // The page says who's going and the leave time once, in the header; no open chip row or box on it (A17, g6a 9).
        ScreenShots.assertShows(compose, name, "2 people")
        ScreenShots.assertShows(compose, name, "leave home 06:30 Wednesday")
        ScreenShots.assertNotCornerClipped(compose, name, "leave home 06:30 Wednesday")
        compose.onAllNodesWithTag("trip-going").assertCountEquals(0)
        // Week 7 A11 (g10a 3): his partner is going, so To pack has her filter (Kids stays: the kids' outfits are packed).
        compose.onNodeWithTag("trip-who-PARTNER", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("trip-who-KIDS", useUnmergedTree = true).assertExists()
        compose.onAllNodes(hasSetTextAction() and hasContentDescription(TripListRules.LEAVE_DESCRIPTION)).assertCountEquals(0)
        // Walk-through A14: "Before we leave" has its margin inside its tab, not against the pill's edge.
        ScreenShots.assertInset(compose, name, TripList.LEAVE.label, "trip-tab-${TripList.LEAVE.wire}", minDp = 8f)
        // The header's › opens the sheet.
        compose.onNodeWithTag("trip-head").performClick()
        compose.mainClock.advanceTimeBy(1_000L)
        compose.waitForIdle()
        compose.onNodeWithTag(TRIP_GOING_SHEET_TAG).assertExists()
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("trip-lists", name))
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertShows(compose, name, "WHO'S GOING")
        // Week 10, A9 (g21 5): the sheet's Close is the strong ink, not a gold beside the page's Add.
        compose.onNode(hasText("Close") and SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, false), useUnmergedTree = true).assertExists()
        // Walk-through A13: the saved time is the field's own text (not the hint's grey), and no example under it;
        // g6a 9: nor the time again under it.
        compose.onNode(hasSetTextAction() and hasContentDescription(TripListRules.LEAVE_DESCRIPTION)).assert(hasText("06:30"))
        compose.onNodeWithTag("trip-leave-caption", useUnmergedTree = true).assert(hasText(TripListRules.LEAVE_SAVED))
        compose.onAllNodes(hasText("for example", substring = true)).assertCountEquals(0)
        // A chip lights in the next frame; the core's write lands after.
        compose.onNodeWithTag("trip-going-kids").performClick()
        compose.mainClock.advanceTimeBy(16L)
        compose.onNodeWithTag("trip-going-kids")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Going"))
        compose.mainClock.autoAdvance = true
        compose.waitUntil(5_000L) { core.tripListsView.value.single().going.last().on }
        // The sheet stays open while he picks; Close takes it away.
        compose.onNodeWithTag(TRIP_GOING_SHEET_TAG).assertExists()
        compose.onNodeWithText("Close").performClick()
        compose.waitUntil(5_000L) { compose.onAllNodesWithTag(TRIP_GOING_SHEET_TAG).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    @Config(qualifiers = ScreenShots.COVER)
    fun aJobsReminderShowsOnItsRow() {
        val (core, tripId) = filled(ThemeChoice.DARK)
        runBlocking {
            check(!core.addTripItem(tripId, "before we leave: charge everything at 9pm", TripList.PACK).refused)
            core.tick()
        }
        putAwaySuggestions(core, tripId)
        show(core, tripId)
        compose.onNodeWithTag("trip-tab-leave").performClick()
        compose.mainClock.advanceTimeBy(1_000L)
        compose.waitForIdle()
        val name = "cover-dark-leave"
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertShows(compose, name, "Charge everything")
        ScreenShots.assertShows(compose, name, "Remind Tue 21:00")
    }

    @Test
    @Config(qualifiers = ScreenShots.COVER)
    fun obisSuggestionLeavesInTheNextFrameAndLandsOnTheList() {
        val (core, tripId) = filled(ThemeChoice.DARK)
        show(core, tripId)
        val name = "cover-dark-suggest"
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("trip-lists", name))
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertNoBrokenWords(compose, name)
        // Walk-through week 9 A2 (g19 2): travel insurance is no longer a thing to pack (it's on Before we leave).
        val first = core.tripListsView.value.single().suggestions.first { it.list == TripList.PACK }.chips.first()
        ScreenShots.assertShows(compose, name, first.label)
        ScreenShots.assertShows(compose, name, "Add all")
        compose.onNodeWithTag("trip-suggest-chip-pack:insurance").assertDoesNotExist()
        compose.onNodeWithTag("trip-suggest-chip-${first.key}").performClick()
        compose.mainClock.advanceTimeBy(16L)
        compose.onNodeWithTag("trip-suggest-chip-${first.key}").assertDoesNotExist()
        compose.mainClock.autoAdvance = true
        compose.waitUntil(5_000L) {
            core.tripListsView.value.single().tab(TripList.PACK).groups.flatMap { it.rows }.any { it.text == first.entry.text }
        }
        // Walk-through A15: the suggest shot was the pack shot again; it's the screen once the chip has landed.
        ScreenShots.reshootAfterHand(compose, "trip-lists", name)
    }
}
