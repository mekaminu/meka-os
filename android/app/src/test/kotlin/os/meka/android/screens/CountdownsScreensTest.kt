package os.meka.android.screens

import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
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
import os.meka.android.ask.COUNTDOWNS_ADDED_TAG
import os.meka.android.ask.LIFE_ADD_GOLD_TAG
import os.meka.android.ask.CountdownsPane
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.android.goals.GOAL_ADD_SHEET_TAG
import os.meka.core.domain.CountdownAddRules
import os.meka.core.domain.CountdownRules
import os.meka.core.domain.LifePageRules
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore
import kotlin.random.Random
import kotlin.test.fail

/**
 * Walk-through week 5, A17 (open input boxes on pages): Ask → Life → Countdowns with only Christmas and with two typed
 * ones beside the shared life's birthdays, trip and half term (walk-through 2026-12-01 A10), on the Fold's cover screen in Dark and Light. No open input box sits on the page in any state; + Add opens the
 * one-line sheet. By hand: Add is dark until something is typed; a line with no date keeps the sheet open with the reason
 * under the field; one with a date closes it, and the page says what was added. Invented data only (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class CountdownsScreensTest {
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private var now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London

    private enum class Fill { CHRISTMAS, MANY }

    private fun core(): MekaCore = MekaCore(
        householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
        secureRandom = Random(70), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    private fun turns(ms: Long = 3_000L) {
        repeat((ms / 100).toInt()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
    }

    private fun until(done: () -> Boolean) {
        repeat(40) {
            if (done()) return@repeat
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
        }
        turns()
    }

    private fun noOpenBox(name: String) {
        if (compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
            fail("$name: an open input box is on the page")
        }
    }

    private fun pane(name: String, fill: Fill, theme: ThemeChoice = ThemeChoice.DARK): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        val core = core()
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            if (fill == Fill.MANY) {
                listOf("Holiday 13 Feb", "Sports day 3 July 2027").forEach { line ->
                    val r = core.addCountdown(line)
                    if (r.refused) fail("$name: couldn't add \"$line\": ${r.line}")
                }
                // Walk-through 2026-12-01 A10 (g6a 1): the page promises birthdays, trips and the next school holiday on
                // their own, so a full set has the shared life's (Gifts' birthdays, Trips' Seville, School's half term).
                ShotLife.BIRTHDAYS.forEach { if (core.addOccasion(it).refused) fail("$name: couldn't add \"$it\"") }
                if (core.addTrip(ShotLife.NEXT_TRIP).refused) fail("$name: couldn't add ${ShotLife.NEXT_TRIP}")
                if (core.addSchool("Half term 26–30 Oct") == null) fail("$name: couldn't add half term")
            }
            core.tick()
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) { CountdownsPane(core, onClose = {}) }
            }
        }
        turns()
        compose.waitForIdle()
        if (fill == Fill.MANY) {
            // A10: Next up is the soonest of everything (Priya's birthday on Sat 24 Oct), then half term, Seville, … and
            // the nearer one is always the fuller ring (g6a 2: Christmas at 65 days was gold while half term was empty).
            val v = core.countdownsView.value
            val all = listOfNotNull(v.hero) + v.rows
            if (v.hero?.name != "${ShotLife.PARTNER}'s birthday") fail("$name: Next up is ${v.hero?.name}, not the soonest (${ShotLife.PARTNER}'s birthday)")
            if (all.map { it.days } != all.map { it.days }.sorted()) fail("$name: not soonest first: ${all.map { it.name }}")
            listOf("Half term", "Seville", "Christmas").forEach { n -> if (all.none { it.name.startsWith(n) }) fail("$name: no $n in ${all.map { it.name }}") }
            if (all.map { it.fill } != all.map { it.fill }.sortedDescending()) fail("$name: a further one has the fuller ring: ${all.map { it.name to it.fill }}")
        }
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("countdowns", name))
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertShows(compose, name, CountdownRules.TITLE)
        // Walk-through 2026-12-01 A21: every pill, row, link and glyph on screen takes a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        noOpenBox(name)
        // Found and fixing week 10, A7 (g26 7): "Grandma Rose's / birthday" made its card taller than the one beside it;
        // two names side by side are given the same lines, so the pair stands level.
        val names = compose.onAllNodes(hasTestTag(os.meka.android.ask.COUNTDOWN_CARD_NAME_TAG), useUnmergedTree = true).fetchSemanticsNodes()
        names.groupBy { (it.boundsInRoot.top / 4f).toInt() }.values.filter { it.size == 2 }.forEach { pair ->
            val (a, b) = pair
            if (kotlin.math.abs(a.boundsInRoot.height - b.boundsInRoot.height) > 1f) fail(
                "$name: the pair's names stand at different heights: ${pair.map { it.config.getOrNull(SemanticsProperties.Text)?.joinToString() to it.boundsInRoot.height }}")
        }
        if (compose.onAllNodes(hasTestTag(LIFE_ADD_GOLD_TAG), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) fail("$name: no + Add")
        // Walk-through 2026-12-01 A18: in the Life page shape: Close (not "‹ Ask"), an ⓘ by the title, its help hidden
        // behind it rather than a paragraph at the foot.
        if (compose.onAllNodes(hasText(CountdownRules.CLOSE) and hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) fail("$name: no Close")
        if (compose.onAllNodes(hasText("‹ Ask"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) fail("$name: still goes back with ‹ Ask")
        val info = hasContentDescription(LifePageRules.INFO_LABEL)
        val i = compose.onAllNodes(info, useUnmergedTree = true).fetchSemanticsNodes()
        if (i.size != 1) fail("$name: ${i.size} ⓘ by the title")
        if (i[0].config.getOrNull(SemanticsProperties.StateDescription) != "Hidden") fail("$name: the ⓘ's words are open before it's tapped")
        if (compose.onAllNodes(hasText("on their own", substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) fail("$name: the help is open on the page")
        assertGoldOnlyOnAdd(name)
        return core
    }

    /**
     * Walk-through 2026-12-06 A15 (g12b 3): Countdowns drew a gold NEXT UP, a gold ring, a gold-edged hero card and gold
     * icons beside + Add. Each of them is now marked and none is gold; the hero is always there to check.
     */
    private fun assertGoldOnlyOnAdd(name: String) {
        compose.waitForIdle()
        val gold = compose.onAllNodes(SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, true), useUnmergedTree = true)
            .fetchSemanticsNodes().size
        if (gold != 0) fail("$name: $gold gold things beside + Add")
        val marked = compose.onAllNodes(SemanticsMatcher.keyIsDefined(os.meka.android.ask.LitGoldKey), useUnmergedTree = true)
            .fetchSemanticsNodes().size
        if (marked < 3) fail("$name: only $marked things checked for gold (the hero card, its NEXT UP and its ring)")
    }

    private fun byHand(core: MekaCore) {
        val name = "countdowns-by-hand"
        fun sheetOpen() = compose.onAllNodes(hasTestTag(GOAL_ADD_SHEET_TAG), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        val box = hasContentDescription(CountdownRules.ADD_DESCRIPTION) and SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText)
        val add = hasContentDescription(CountdownAddRules.addSpoken)
        fun addDark() = compose.onAllNodes(add, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.config?.contains(SemanticsProperties.Disabled) == true
        fun type(text: String) {
            compose.onAllNodes(box, useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString(text)) }
            turns(500)
        }
        // A18: the ⓘ unfolds the help and folds it away again.
        compose.onAllNodes(hasContentDescription(LifePageRules.INFO_LABEL), useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.OnClick)
        turns(1_000)
        if (compose.onAllNodes(hasContentDescription(LifePageRules.INFO_LABEL), useUnmergedTree = true).fetchSemanticsNodes()[0].config.getOrNull(SemanticsProperties.StateDescription) != "Shown") {
            fail("$name: the ⓘ didn't open")
        }
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("countdowns", "cover-dark-info"))
        compose.onAllNodes(hasContentDescription(LifePageRules.INFO_LABEL), useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.OnClick)
        turns(1_000)
        if (sheetOpen()) fail("$name: the add sheet is open before + Add is tapped")
        compose.onNodeWithTag(LIFE_ADD_GOLD_TAG, useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        turns(1_000)
        if (!sheetOpen()) fail("$name: + Add opened no sheet")
        if (!addDark()) fail("$name: Add is lit with nothing typed")
        // No date: the sheet stays open and says why under the field.
        type("Sports day")
        if (addDark()) fail("$name: Add stayed dark with words typed")
        compose.onAllNodes(add, useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.OnClick)
        until { compose.onAllNodes(hasTestTag("goal-sheet-problem"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        if (!sheetOpen()) fail("$name: a line with no date closed the sheet")
        if (compose.onAllNodes(hasTestTag("goal-sheet-problem"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) {
            fail("$name: a line with no date said nothing in the sheet")
        }
        compose.onNodeWithTag(GOAL_ADD_SHEET_TAG, useUnmergedTree = true).captureRoboImage(ScreenShots.path("countdowns", "cover-dark-add-refused"))
        // With a date: added, the sheet closes and the page says what was added. (A10: not half term, which School
        // already puts here on its own.)
        type("Holiday 13 Feb")
        compose.onAllNodes(add, useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.OnClick)
        until { !sheetOpen() }
        if (sheetOpen()) fail("$name: the add sheet stayed open after a countdown was added")
        until { core.countdownsView.value.let { v -> (listOfNotNull(v.hero) + v.rows).any { it.name == "Holiday" } } }
        val v = core.countdownsView.value
        if ((listOfNotNull(v.hero) + v.rows).none { it.name == "Holiday" }) fail("$name: Holiday wasn't added")
        if (compose.onAllNodes(hasTestTag(COUNTDOWNS_ADDED_TAG), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) {
            fail("$name: the page didn't say what was added")
        }
        // A11 (g26 11): the line says only "Added Holiday"; the tile under it says the date and days, once.
        val saidText = compose.onAllNodes(hasTestTag(COUNTDOWNS_ADDED_TAG), useUnmergedTree = true).fetchSemanticsNodes()[0]
            .config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
        if (saidText != "Added Holiday") fail("$name: the added line says \"$saidText\", not just \"Added Holiday\"")
        noOpenBox(name)
        // A10 (g6a 2): typed in today at 115 days, its ring is a third drawn, not empty.
        val holiday = (listOfNotNull(v.hero) + v.rows).first { it.name == "Holiday" }
        if (holiday.fill <= 0.2) fail("$name: Holiday at ${holiday.days} days draws ${holiday.fill} of its ring")
        ScreenShots.reshootAfterHand(compose, "countdowns", "cover-dark-by-hand")
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun coverChristmas() { pane("cover-dark-christmas", Fill.CHRISTMAS) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverMany() { pane("cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverManyLight() { pane("cover-light-many", Fill.MANY, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun byHand() { byHand(pane("cover-dark-by-hand", Fill.CHRISTMAS)) }
}
