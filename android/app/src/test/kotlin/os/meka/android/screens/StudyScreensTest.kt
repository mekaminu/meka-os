package os.meka.android.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import os.meka.android.notify.NOTIFY_CHOICE_SHEET_TAG
import os.meka.core.domain.LifePageRules
import os.meka.core.domain.StudyPageRules
import os.meka.core.domain.StudyPlanChoiceRules
import os.meka.core.domain.StudyLessonChoiceRules
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import org.junit.Rule
import org.robolectric.Shadows
import android.os.Looper
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.android.goals.LessonSurface
import os.meka.android.goals.LessonSurfaceKey
import os.meka.android.goals.StudyPane
import os.meka.android.goals.STUDY_SAID_CARD_TAG
import androidx.compose.ui.unit.dp
import os.meka.android.shell.ShellDestination
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Study plan, slice 1: a course's page on the Fold's cover and inner screens (Dark, and Light on the cover), read for
 * nonsense and words broken in two, saved under `study/`; and a lesson's tick shows in the next frame. Slice 2a: the
 * plan card with a date and slots picked (cover Dark and Light), and a choice answering in the next frame (week 5 A17:
 * through the plan rows' sheets, never open chips). Study fixes: a
 * long press opens the lesson's sheet and never deletes; Delete asks first; Recently deleted restores. Invented course
 * (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class StudyScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = StudyFixture.NOW // Wed 21 Oct 2026, 10:00 in London, as Board and Calendar (A13)

    private fun core(): MekaCore = MekaCore(
        householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
        secureRandom = Random(43), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    private val outline = StudyFixture.OUTLINE

    private fun filled(theme: ThemeChoice): Pair<MekaCore, String> {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        val core = core()
        context.useCoreForScreens(core)
        val id = runBlocking {
            core.tick()
            val id = checkNotNull(core.addStudyCourse(StudyFixture.TITLE).courseId)
            check(!core.addStudyLessons(id, outline).refused)
            core.studyView.value.course(id)!!.modules.first().lessons.forEach { core.tickStudyLesson(it.id, true) }
            core.tick()
            id
        }
        return core to id
    }

    private fun show(core: MekaCore, id: String) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    StudyPane(core, id, onClose = {}, onRemoved = {})
                }
            }
        }
        compose.mainClock.advanceTimeBy(3_000L)
        compose.waitForIdle()
    }

    private fun shoot(name: String, theme: ThemeChoice = ThemeChoice.DARK) {
        val (core, id) = filled(theme)
        show(core, id)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("study", name))
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertNoBrokenWords(compose, name)
        // Walk-through 2026-12-01 A21: every pill, row, link and glyph on screen takes a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        ScreenShots.assertShows(compose, name, "Data analytics certificate")
        ScreenShots.assertShows(compose, name, "3 of 8 lessons · about 4½ h left")
        // Walk-through 2026-12-20 A14 (g08 17): the back link names the Goals page as its title says it.
        ScreenShots.assertShows(compose, name, os.meka.core.domain.BackLabelRules.GOALS)
        assertNoBandOverFit(name)
        // Slice 2a: YOUR PLAN sits between the header and the lessons, so the modules are further down.
        scrollTo(hasTestTag("study-module-${core.studyView.value.course(id)!!.modules[1].key}"))
        ScreenShots.assertShows(compose, name, "2 · Core skills")
        assertWraps(core, id, name)
        assertOneGold(name)
        // Walk-through 2026-11-08 A13: each module's fold mark is drawn whole, never a bare "⌄".
        kotlin.test.assertTrue(ScreenShots.assertDrawnMarks(compose, name) > 0, "$name: no drawn fold marks")
    }

    /**
     * Week 9 A10 (g08 8): with no finish date, "Pick a finish date to start" follows When you can study at the card's
     * one 16 dp gap; the absent "n sessions a week" line takes no place (it left a 32 dp band).
     */
    private fun assertNoBandOverFit(name: String) {
        val slot = compose.onNodeWithTag("study-plan-rows", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val fit = compose.onNodeWithTag("study-fit", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val gapDp = with(compose.density) { (fit.top - slot.bottom).toDp().value }
        if (gapDp < -1f) kotlin.test.fail("$name: the plan's line overlaps When you can study ($gapDp dp)")
        if (gapDp > 16f + 2f) kotlin.test.fail("$name: a ${gapDp.toInt()} dp band sits over \"Pick a finish date to start\"")
    }

    /** Scrolls the course to [m] with the clock running, then pauses it again for the next-frame checks. */
    private fun scrollTo(m: androidx.compose.ui.test.SemanticsMatcher) {
        compose.mainClock.autoAdvance = true
        compose.onNodeWithTag("study-pane").performScrollToNode(m)
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun courseCoverDark() = shoot("cover-dark-course")
    @Test @Config(qualifiers = ScreenShots.COVER) fun courseCoverLight() = shoot("cover-light-course", ThemeChoice.LIGHT)
    @Test @Config(qualifiers = ScreenShots.INNER) fun courseInnerDark() = shoot("inner-dark-course")

    private val fourWeeks = StudyFixture.TODAY + 28 // Wed 18 Nov 2026

    private fun shootPlan(name: String, theme: ThemeChoice) {
        val (core, id) = filled(theme)
        runBlocking {
            core.setStudyFinish(id, fourWeeks)
            core.setStudySlot(id, "train", true)
            core.setStudySlot(id, "sat", true)
            core.tick()
        }
        show(core, id)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("study", name))
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertNoBrokenWords(compose, name)
        // Walk-through 2026-12-01 A21: every pill, row, link and glyph on screen takes a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        // Walk-through 2026-11-22 A12: "1 h 30 / a week · 5 lesso / ns left" beside "2 sessions a week".
        ScreenShots.assertNoMidWordBreaks(compose, name)
        ScreenShots.assertShows(compose, name, "On track for Wed 18 Nov")
        ScreenShots.assertShows(compose, name, "2 sessions a week")
        // Walk-through 2026-12-20 A3 (g08 1): Pivot tables (1 h), Lookups (50 min) and A small project (1 h) can't fit
        // a 45 min session, so the plan never says "Fits · 2 spare sessions a week" over them.
        ScreenShots.assertShows(compose, name, "3 lessons run past 45 min")
        compose.onAllNodes(ScreenShots.plainText("Fits ·", substring = true), useUnmergedTree = true).assertCountEquals(0)
        // Walk-through 2026-11-22 g4b 5: "2 sessions a week" over lessons suggested for Thu, Fri and Sat; THIS WEEK (to
        // Sunday) holds no more sessions than the plan's two.
        val week = core.studyView.value.course(id)!!.week
        val sunday = StudyFixture.TODAY + (7 - os.meka.core.domain.CivilDate.isoDayOfWeek(StudyFixture.TODAY))
        kotlin.test.assertTrue(week.isNotEmpty(), "$name: no sessions this week")
        val thisWeek = week.filter { it.day <= sunday }.map { it.day }.distinct()
        kotlin.test.assertTrue(thisWeek.size <= 2, "$name: ${thisWeek.size} sessions before Sunday: $thisWeek")
        // Walk-through 2026-11-08 A9: two 45-minute sessions are 1 h 30 a week, not "about 1 h".
        ScreenShots.assertShows(compose, name, "1 h 30 a week · 5 lessons left")
        // Walk-through 2026-11-02 A3: the week's time says it's a week's, and the next lesson names its module in full.
        ScreenShots.assertShows(compose, name, "a week · 5 lessons left")
        ScreenShots.assertShows(compose, name, "Next: Pivot tables · Module 2: Core skills")
        // Walk-through 2026-11-22, A22: the next lesson's line breaks at its dot where it wraps, never ending on one
        // ("Next: Pivot tables · / Module 2: Core skills"); DotListText lays it.
        ScreenShots.assertNoDotEndingALine(compose, name, listOf("Next: Pivot tables · Module 2: Core skills", "1 h 30 a week · 5 lessons left"))
        ScreenShots.assertNoDotStartingALine(compose, name, listOf("Next: Pivot tables · Module 2: Core skills"))
        // Walk-through 2026-11-15 A19 (Study's sums): Pivot tables (1 h) takes a 45 min session on its own, so the
        // suggestion line says it runs past it and what fits every lesson, rather than leaving 4½ h beside 3¾ h.
        core.studyView.value.course(id)!!.suggested?.let { line ->
            kotlin.test.assertTrue("longer than a 45 min session: 1 h sessions fit every lesson." in line, "$name: $line")
        }
        // Week 8, A15: that sentence is behind the title's ⓘ; the card's action says what it is for.
        assertNoHelp(core, id, name)
        assertWraps(core, id, name)
        assertOneGold(name)
    }

    /**
     * Walk-through 2026-12-06 A15: the page's one gold is the next session's button (else "Use … sessions"); the back
     * link, the next lesson, the week's number, the add rows and the links are checked and never gold.
     */
    private fun assertOneGold(name: String) {
        val gold = compose.onAllNodes(SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, true), useUnmergedTree = true).fetchSemanticsNodes().size
        assertTrue(gold <= 1, "$name: $gold things in gold on one Study page")
        val checked = compose.onAllNodes(SemanticsMatcher.keyIsDefined(os.meka.android.ask.LitGoldKey), useUnmergedTree = true).fetchSemanticsNodes().size
        assertTrue(checked >= 2, "$name: only $checked of the back link, the next lesson and the plan checked for gold")
        // Week 9 A15 (g08 6): the course page's big ring is drawn in ink, never gold beside Start.
        val ringTag = hasTestTag(os.meka.android.goals.STUDY_COURSE_RING_TAG)
        val litRing = compose.onAllNodes(ringTag and SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, true), useUnmergedTree = true).fetchSemanticsNodes().size
        assertTrue(litRing == 0, "$name: the course ring is gold")
    }

    /**
     * Walk-through 2026-11-08, A14 (Study's lone "1"): the course's line, its next lesson, the plan's status, figures,
     * fit and Obi's line, and the notes never leave a word alone on a line or start one with a "·".
     */
    private fun assertWraps(core: MekaCore, id: String, name: String) {
        val c = core.studyView.value.course(id)!!
        val p = c.plan
        val lines = listOfNotNull(c.line, c.next, p.status, p.perWeekSub, p.fit, p.obi)
        ScreenShots.assertNoLoneWords(compose, name, lines)
        ScreenShots.assertNoDotStartingALine(compose, name, lines)
    }

    /** Week 8, A15 (g4b 4, "Study's five-line plan paragraph"): none of the page's help is open on it. */
    private fun assertNoHelp(core: MekaCore, id: String, name: String) {
        val c = core.studyView.value.course(id)!!
        val words = listOf(StudyPageRules.PLAN_HELP.substringBefore(':'), "Hold a lesson or module", "suggested for your next", "fit every lesson.") + listOfNotNull(c.plan.how)
        words.forEach { w -> if (shown(w)) kotlin.test.fail("$name: \"$w\" is open on the page; it belongs behind the ⓘ") }
    }

    private fun shown(words: String) =
        compose.onAllNodes(ScreenShots.plainText(words, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /** Week 8, A15: the ⓘ beside the course's name opens the whole help under the ring, his own sums in it, and folds it away. */
    @Test
    @Config(qualifiers = ScreenShots.COVER)
    fun theHelpIsBehindTheTitlesInfoButton() {
        val name = "cover-dark-help"
        val (core, id) = filled(ThemeChoice.DARK)
        runBlocking {
            core.setStudyFinish(id, fourWeeks)
            core.setStudySlot(id, "train", true)
            core.setStudySlot(id, "sat", true)
            core.tick()
        }
        show(core, id)
        assertNoHelp(core, id, name)
        val c = core.studyView.value.course(id)!!
        val help = StudyPageRules.info(c, c.plan, mac = false)
        listOf(c.plan.how!!, c.suggested!!.substringBefore(" · "), StudyPageRules.HOLD_HELP).forEach { assertTrue(it in help, "$name: the ⓘ leaves out \"$it\"") }
        // The tap's write reaches the composition through the main looper, so the looper and the clock run by turns.
        tapSpoken(LifePageRules.INFO_LABEL)
        until { shown(c.plan.how!!) }
        compose.mainClock.advanceTimeBy(1_500L)
        compose.waitForIdle()
        ScreenShots.assertShows(compose, name, c.plan.how!!)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("study", name))
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertNoMidWordBreaks(compose, name)
        ScreenShots.assertNoLoneWords(compose, name, listOf(help))
        ScreenShots.assertNumbersWhole(compose, name)
        assertOneGold(name)
        tapSpoken(LifePageRules.INFO_LABEL)
        until { !shown(c.plan.how!!) }
        assertNoHelp(core, id, name)
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun planCoverDark() = shootPlan("cover-dark-plan", ThemeChoice.DARK)
    @Test @Config(qualifiers = ScreenShots.COVER) fun planCoverLight() = shootPlan("cover-light-plan", ThemeChoice.LIGHT)

    @Test
    @Config(qualifiers = ScreenShots.COVER)
    fun theSessionThatFitsEveryLessonIsOneTapAndTheWeekIsNeverCut() {
        // Walk-through 2026-12-01 A15 (g4b 6): the plan said "1 h sessions fit every lesson" with no way to take it
        // there, and THIS WEEK cut "Welcome and setup + 2 more ·…".
        val (core, id) = filled(ThemeChoice.DARK)
        runBlocking {
            core.setStudyFinish(id, fourWeeks)
            core.setStudySlot(id, "train", true)
            core.setStudySlot(id, "sat", true)
            core.tick()
        }
        show(core, id)
        val name = "cover-dark-plan-fit"
        val c = core.studyView.value.course(id)!!
        assertEquals(60, c.fitsAll, "${c.suggested}")
        // Every row of the week, its lessons and length whole (no "…"), and no word broken where a row wraps.
        scrollTo(hasTestTag("study-week"))
        assertTrue(c.week.isNotEmpty(), "$name: no week rows")
        c.week.forEach { ScreenShots.assertShows(compose, name, it.title) }
        // Walk-through 2026-12-06 A15: the first session to start is the page's one gold; a later Start is not.
        val at = os.meka.core.domain.StudyPageGold.sessionRow(c.week.map { if (it.button == null) null else it.state })
        assertTrue(at >= 0, "$name: no session to start: ${c.week.map { it.state }}")
        val first = c.week[at]
        compose.onNode(hasTestTag("study-week-button-${first.day}") and SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, true), useUnmergedTree = true).assertExists()
        assertOneGold(name)
        ScreenShots.assertNoMidWordBreaks(compose, name)
        scrollTo(hasTestTag("study-fit-all"))
        ScreenShots.assertShows(compose, name, "Use 1 h sessions to fit every lesson")
        ScreenShots.assertTallTarget(compose, name, hasTestTag("study-fit-all"))
        compose.onNodeWithTag("study-fit-all").performClick()
        // The plan's row says 1 h in the next frame; the action folds away.
        compose.mainClock.advanceTimeBy(16L)
        ScreenShots.assertShows(compose, name, StudyPlanChoiceRules.sessionRow(c.planInput.withSession(60)).spoken)
        compose.mainClock.autoAdvance = true
        compose.waitUntil(5_000L) { core.studyView.value.course(id)!!.planInput.sessionMins == 60 }
        compose.waitForIdle()
        compose.onAllNodesWithTag("study-fit-all").assertCountEquals(0)
        val after = core.studyView.value.course(id)!!
        assertEquals(null, after.fitsAll)
        assertTrue(after.suggested?.contains("fit every lesson") != true, "$name: ${after.suggested}")
    }

    @Test
    @Config(qualifiers = ScreenShots.COVER)
    fun besideItsMockupThePlanIsRowsAndTheFieldWaitsBehindTheDashedRow() {
        // Walk-through week 5, A17: the plan's choices are card rows saying what's chosen, never open chip rows (the finish
        // dates sat two to a row as chips); and a course with lessons shows "+ Add lessons" at the foot instead of an open
        // field (Study beside its mockup, 2026-10-30); a tap opens it there.
        val (core, id) = filled(ThemeChoice.DARK)
        show(core, id)
        val input = core.studyView.value.course(id)!!.planInput
        for (row in listOf(StudyPlanChoiceRules.finishRow(input), StudyPlanChoiceRules.sessionRow(input), StudyPlanChoiceRules.slotsRow(input))) {
            compose.onNode(hasContentDescription(row.spoken) and hasClickAction()).assertExists()
        }
        compose.onNode(ScreenShots.plainText("Pick a date")).assertExists()
        compose.onAllNodes(ScreenShots.plainText("18 Nov · 4 wks", substring = true)).assertCountEquals(0)
        compose.onAllNodes(ScreenShots.plainText("Train mornings")).assertCountEquals(0)
        compose.onAllNodesWithTag("study-outline").assertCountEquals(0)
        scrollTo(hasTestTag("study-add-lessons"))
        compose.onNodeWithText(os.meka.core.domain.StudyBesideRules.ADD_ROW).assertExists()
        compose.onNodeWithTag("study-add-lessons").performClick()
        compose.mainClock.advanceTimeBy(1_000L)
        compose.onNodeWithTag("study-outline").assertExists()
        compose.onNodeWithTag("study-from-screenshot").assertExists()
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("study", "cover-dark-add-lessons"))
    }

    /** Week 9 A11 (g08 11): what the course said under LESSONS sits inside its raised card, never loose on the page. */
    private fun assertSaidInCard(name: String, line: String) {
        compose.onNodeWithTag("study-pane").performScrollToNode(hasTestTag(STUDY_SAID_CARD_TAG))
        compose.waitForIdle()
        val text = compose.onNodeWithTag("study-said", useUnmergedTree = true).fetchSemanticsNode()
            .config[SemanticsProperties.Text].joinToString("") { it.text }
        assertEquals(os.meka.core.domain.LoneWordGlue.measured(line), text, "$name: the card says something else")
        val card = compose.onNodeWithTag(STUDY_SAID_CARD_TAG).fetchSemanticsNode().boundsInRoot
        val said = compose.onNodeWithTag("study-said", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val inset = with(compose.density) { 8.dp.toPx() } - 1f
        assertTrue(
            said.left >= card.left + inset && said.top >= card.top + inset && said.right <= card.right - inset && said.bottom <= card.bottom - inset,
            "$name: the said line ($said) isn't inside its card ($card) with 8 dp round it",
        )
    }

    private fun tapSpoken(desc: String) {
        val n = compose.onAllNodes(hasContentDescription(desc) and hasClickAction())
        assertTrue(n.fetchSemanticsNodes().isNotEmpty(), "no \"$desc\" to tap")
        n[0].performSemanticsAction(SemanticsActions.OnClick)
    }

    /** The frame after a tap: the phone's main looper tells Compose of the change before it draws, so run it first. */
    private fun nextFrame() {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        compose.mainClock.advanceTimeByFrame()
    }

    private fun sheetOpen() = compose.onAllNodesWithTag(NOTIFY_CHOICE_SHEET_TAG).fetchSemanticsNodes().isNotEmpty()

    /** A sheet's window comes and goes through the main looper, so the clock alone doesn't raise or drop it. */
    private fun until(done: () -> Boolean) {
        repeat(40) {
            if (done()) return
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
        }
    }

    @Test
    @Config(qualifiers = ScreenShots.COVER)
    fun aPlanChoiceAnswersInTheNextFrame() {
        val (core, id) = filled(ThemeChoice.DARK)
        show(core, id)
        // Finish by opens its sheet; four weeks saves, and the card answers in the next frame.
        var input = core.studyView.value.course(id)!!.planInput
        tapSpoken(StudyPlanChoiceRules.finishRow(input).spoken)
        until { sheetOpen() }
        assertTrue(sheetOpen(), "Finish by didn't open its sheet")
        tapSpoken(StudyPlanChoiceRules.finishSheet(input).choices.single { it.name == fourWeeks.toString() }.spoken)
        compose.mainClock.advanceTimeBy(16L)
        compose.onNode(ScreenShots.plainText("2 sessions a week")).assertExists()
        until { !sheetOpen() }
        assertTrue(!sheetOpen(), "the finish sheet stayed open after a choice")
        input = input.withFinish(fourWeeks)
        compose.onNode(hasContentDescription(StudyPlanChoiceRules.finishRow(input).spoken)).assertExists()
        // When you can study picks several: Sat morning lights in the next frame and the sheet stays open until Done.
        tapSpoken(StudyPlanChoiceRules.slotsRow(input).spoken)
        until { sheetOpen() }
        assertTrue(sheetOpen(), "When you can study didn't open its sheet")
        tapSpoken(StudyPlanChoiceRules.slotsSheet(input).choices.single { it.name == "sat" }.spoken)
        compose.mainClock.advanceTimeBy(16L)
        assertTrue(sheetOpen(), "the times sheet closed after one pick")
        compose.onNode(ScreenShots.plainText("Doesn’t fit", substring = true)).assertExists()
        input = input.withSlot("sat", true)
        val satLit = hasContentDescription(StudyPlanChoiceRules.slotsSheet(input).choices.single { it.name == "sat" }.spoken)
        until { compose.onAllNodes(satLit).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(satLit).assertIsSelected()
        ScreenShots.assertChoiceSheetGold(compose, "study-times-sheet", several = true)
        compose.onNode(hasText("Done") and hasClickAction() and hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG))).performSemanticsAction(SemanticsActions.OnClick)
        until { !sheetOpen() }
        assertTrue(!sheetOpen(), "Done left the times sheet open")
        compose.onNode(hasContentDescription(StudyPlanChoiceRules.slotsRow(input).spoken)).assertExists()
        // The core's writes land after: the view then says the same.
        compose.mainClock.autoAdvance = true
        compose.waitUntil(5_000L) { core.studyView.value.course(id)!!.plan.obi != null }
        assertEquals("Move the date to Wed 2 Dec and it fits the times you picked.", core.studyView.value.course(id)!!.plan.obi)
    }

    @Test
    @Config(qualifiers = ScreenShots.COVER)
    fun aLessonTickShowsInTheNextFrame() {
        val (core, id) = filled(ThemeChoice.DARK)
        show(core, id)
        // Module 2 is the first not yet done, so it is open.
        val pivot = core.studyView.value.course(id)!!.modules[1].lessons.first()
        scrollTo(hasTestTag("study-lesson-${pivot.id}"))
        compose.onNodeWithTag("study-lesson-${pivot.id}").performClick()
        compose.mainClock.advanceTimeBy(16L)
        compose.onNodeWithTag("study-lesson-${pivot.id}")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Done"))
        // The core's write lands after: the view then says the same.
        compose.mainClock.autoAdvance = true
        compose.waitUntil(5_000L) { core.studyView.value.course(id)!!.modules[1].lessons.first().done }
        assertEquals(4, core.studyView.value.course(id)!!.done)
    }

    @Test
    @Config(qualifiers = ScreenShots.COVER)
    fun aLongPressOpensTheSheetAndNeverDeletes() {
        // Study fixes (Meka 2026-10-26 23:21: "when I hold an item it deletes automatically, I just lost an item").
        val (core, id) = filled(ThemeChoice.DARK)
        show(core, id)
        val pivot = core.studyView.value.course(id)!!.modules[1].lessons.first()
        compose.mainClock.autoAdvance = true
        scrollTo(hasTestTag("study-lesson-${pivot.id}"))
        compose.mainClock.autoAdvance = true
        compose.onNodeWithTag("study-lesson-${pivot.id}").performTouchInput { longClick() }
        compose.waitForIdle()
        compose.onNodeWithTag("study-lesson-sheet").assertExists()
        assertEquals(8, core.studyView.value.course(id)!!.total)
        // Walk-through 2026-12-01 A19: Plan for, Name and Module are rows; no open box or chip row in the panel.
        compose.onNodeWithTag("study-lesson-name").assertExists()
        compose.onNodeWithTag("study-lesson-module").assertExists()
        compose.onAllNodes(hasSetTextAction() and hasAnyAncestor(hasTestTag("study-lesson-sheet"))).assertCountEquals(0)
        compose.onNodeWithTag("study-pane").performScrollToNode(hasTestTag("study-lesson-sheet"))
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("study", "cover-dark-lesson-sheet"))
        ScreenShots.assertSensible(compose, "cover-dark-lesson-sheet")
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-lesson-sheet")
        // Delete asks first; only "Delete" in the confirm deletes, and Recently deleted brings it back.
        // The sheet is taller with PLAN FOR on top: bring Delete, then its confirm, into view on the cover screen.
        compose.onNodeWithTag("study-pane").performScrollToNode(hasTestTag("study-lesson-delete"))
        // Walk-through 2026-12-20 A14 (g08 10): Delete says it throws the lesson away (the red word); Mark done doesn't.
        compose.onNodeWithTag("study-lesson-delete", useUnmergedTree = true)
            .assert(SemanticsMatcher.expectValue(os.meka.android.ask.DestructiveKey, true))
        compose.onNodeWithTag("study-lesson-mark", useUnmergedTree = true)
            .assert(SemanticsMatcher.keyNotDefined(os.meka.android.ask.DestructiveKey))
        compose.onNodeWithTag("study-lesson-delete").performClick()
        compose.waitForIdle()
        assertEquals(8, core.studyView.value.course(id)!!.total)
        compose.onNodeWithTag("study-pane").performScrollToNode(hasTestTag("study-lesson-confirm-yes"))
        compose.onNodeWithTag("study-lesson-confirm-yes").performClick()
        compose.waitUntil(5_000L) { core.studyView.value.course(id)!!.total == 7 }
        val deleted = core.studyView.value.course(id)!!.deleted.single()
        assertEquals("Pivot tables", deleted.title)
        compose.onNodeWithTag("study-pane").performScrollToNode(hasTestTag("study-deleted-head"))
        compose.onNodeWithTag("study-deleted-head").performClick()
        compose.onNodeWithTag("study-pane").performScrollToNode(hasTestTag("study-restore-${deleted.id}"))
        compose.onNodeWithTag("study-restore-${deleted.id}").performClick()
        compose.waitUntil(5_000L) { core.studyView.value.course(id)!!.total == 8 }
    }

    @Test
    @Config(qualifiers = ScreenShots.COVER)
    fun planningALessonForTomorrowShowsItsChipInTheNextFrame() {
        // Meka 2026-10-26 23:21: "how do you plan an item for today, tomorrow…"
        val (core, id) = filled(ThemeChoice.DARK)
        show(core, id)
        val pivot = core.studyView.value.course(id)!!.modules[1].lessons.first()
        scrollTo(hasTestTag("study-lesson-${pivot.id}"))
        compose.mainClock.autoAdvance = true
        compose.onNodeWithTag("study-lesson-${pivot.id}").performTouchInput { longClick() }
        compose.waitForIdle()
        // Walk-through 2026-12-01 A19: Plan for is one row opening a sheet, not nine day chips on the page.
        compose.onAllNodesWithTag("study-lesson-plan-Tomorrow").assertCountEquals(0)
        compose.onNodeWithTag("study-pane").performScrollToNode(hasTestTag("study-lesson-plan"))
        compose.onNodeWithTag("study-lesson-plan").performClick()
        until { sheetOpen() }
        assertTrue(sheetOpen(), "Plan for opened no sheet")
        // Each day says where the lesson then shows.
        compose.onNode(ScreenShots.plainText(StudyLessonChoiceRules.TOMORROW_LINE)).assertExists()
        val sheet = StudyLessonChoiceRules.planSheet(pivot.title, null, StudyFixture.TODAY)
        compose.mainClock.autoAdvance = false
        tapSpoken(sheet.choices.single { it.name == (StudyFixture.TODAY + 1).toString() }.spoken)
        nextFrame()
        compose.onNode(hasContentDescription(StudyLessonChoiceRules.planRow(StudyFixture.TODAY + 1, StudyFixture.TODAY).spoken)).assertExists()
        compose.mainClock.autoAdvance = true
        until { !sheetOpen() }
        compose.waitUntil(5_000L) { core.studyView.value.course(id)!!.modules[1].lessons.first().plannedDay == StudyFixture.TODAY + 1 }
        assertEquals("Tomorrow", core.studyView.value.course(id)!!.modules[1].lessons.first().planned)
        assertSaidInCard("cover-dark-lesson-planned", "Planned \u201C${pivot.title}\u201D for tomorrow")
        compose.onNodeWithTag("study-pane").performScrollToNode(hasTestTag("study-lesson-${pivot.id}"))
        compose.waitForIdle()
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("study", "cover-dark-lesson-planned"))
        ScreenShots.assertSensible(compose, "cover-dark-lesson-planned")
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-lesson-planned")
        ScreenShots.assertShows(compose, "cover-dark-lesson-planned", "Tomorrow")
    }

    @Test
    @Config(qualifiers = ScreenShots.COVER)
    fun severalLessonsSelectedArePlannedForADayTogether() {
        // Study fixes (3) slice 3: "Select several" in a lesson's sheet, pick another, then Plan for… → Tomorrow.
        val (core, id) = filled(ThemeChoice.DARK)
        show(core, id)
        val (pivot, charts) = core.studyView.value.course(id)!!.modules[1].lessons
        scrollTo(hasTestTag("study-lesson-${pivot.id}"))
        compose.mainClock.autoAdvance = true
        compose.onNodeWithTag("study-lesson-${pivot.id}").performTouchInput { longClick() }
        compose.waitForIdle()
        // Plan several together is the last choice in Plan for's sheet.
        compose.onNodeWithTag("study-pane").performScrollToNode(hasTestTag("study-lesson-plan"))
        compose.onNodeWithTag("study-lesson-plan").performClick()
        until { sheetOpen() }
        tapSpoken(StudyLessonChoiceRules.planSheet(pivot.title, null, StudyFixture.TODAY).choices.last().spoken)
        until { !sheetOpen() }
        compose.waitForIdle()
        compose.onNodeWithTag("study-select-bar").assertExists()
        compose.onNodeWithTag("study-selected").assertTextEquals("1 lesson selected")
        // While selecting, a tap picks a lesson and never ticks it.
        compose.onNodeWithTag("study-pane").performScrollToNode(hasTestTag("study-lesson-${charts.id}"))
        compose.onNodeWithTag("study-lesson-${charts.id}").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("study-selected").assertTextEquals("2 lessons selected")
        assertEquals(false, core.studyView.value.course(id)!!.modules[1].lessons[1].done)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("study", "cover-dark-lessons-selected"))
        ScreenShots.assertSensible(compose, "cover-dark-lessons-selected")
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-lessons-selected")
        // Walk-through 2026-11-15 A19 (g4b 6): the bar sits under the list, never over a module's card.
        val list = compose.onNodeWithTag("study-pane").fetchSemanticsNode().boundsInRoot
        val bar = compose.onNodeWithTag("study-select-bar").fetchSemanticsNode().boundsInRoot
        assertTrue(bar.top >= list.bottom - 1f, "the selection bar (top ${bar.top}) covers the lessons (list ends ${list.bottom})")
        // A picked lesson's mark is the square box, not the round done ring.
        compose.onAllNodesWithTag("study-select-on", useUnmergedTree = true).assertCountEquals(2)
        // Walk-through 2026-11-22 A18 (g4b 7): a pick carries no tick (a tick only means done), just the inner square;
        // and every lesson row keeps the same surface, picked or not, so the list never switches cards and bare rows.
        compose.onAllNodes(hasTestTag("study-select-on") and hasAnyDescendant(hasText("✓")), useUnmergedTree = true).assertCountEquals(0)
        compose.onAllNodesWithTag("study-select-fill", useUnmergedTree = true).assertCountEquals(2)
        val surfaces = compose.onAllNodes(SemanticsMatcher.keyIsDefined(LessonSurfaceKey)).fetchSemanticsNodes().map { it.config[LessonSurfaceKey] }
        assertTrue(surfaces.size >= 3, "expected the picked and unpicked lessons on screen, saw ${surfaces.size}")
        assertEquals(setOf(LessonSurface.PLAIN), surfaces.toSet(), "picked and unpicked lessons must share one surface")
        // Walk-through 2026-12-01 A19: the bar is one Plan for row, not nine chips.
        compose.onAllNodesWithTag("study-select-plan-Tomorrow").assertCountEquals(0)
        compose.onNodeWithTag("study-select-plan").performClick()
        until { sheetOpen() }
        assertTrue(sheetOpen(), "the bar's Plan for opened no sheet")
        tapSpoken(StudyLessonChoiceRules.selectSheet(2, StudyFixture.TODAY).choices.single { it.name == (StudyFixture.TODAY + 1).toString() }.spoken)
        compose.waitUntil(5_000L) { core.studyView.value.course(id)!!.modules[1].lessons.take(2).all { it.plannedDay == StudyFixture.TODAY + 1 } }
        compose.waitForIdle()
        compose.onNodeWithTag("study-select-bar").assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = ScreenShots.COVER)
    fun aLessonDraggedByItsGripMovesAndAModuleMovesUp() {
        // Study fixes (2): "drag to reorder lessons and modules". Lookups dragged two rows up by its ≡ lands first.
        val (core, id) = filled(ThemeChoice.DARK)
        show(core, id)
        val modules = core.studyView.value.course(id)!!.modules
        val lookups = modules[1].lessons[2]
        scrollTo(hasTestTag("study-lesson-grip-${lookups.id}"))
        compose.mainClock.autoAdvance = true
        compose.onNodeWithTag("study-lesson-grip-${lookups.id}").assertExists()
        val rowH = compose.onNodeWithTag("study-lesson-${lookups.id}").fetchSemanticsNode().size.height.toFloat()
        compose.onNodeWithTag("study-lesson-grip-${lookups.id}").performTouchInput {
            down(center)
            repeat(12) { moveBy(androidx.compose.ui.geometry.Offset(0f, -rowH * 2.2f / 12)) }
            up()
        }
        compose.waitUntil(5_000L) {
            core.studyView.value.course(id)!!.modules[1].lessons.map { it.title } == listOf("Lookups", "Pivot tables", "Charts that say something")
        }
        assertEquals(8, core.studyView.value.course(id)!!.total)
        compose.onNodeWithTag("study-pane").performScrollToNode(hasTestTag("study-lesson-${lookups.id}"))
        compose.waitForIdle()
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("study", "cover-dark-lesson-dragged"))
        ScreenShots.assertSensible(compose, "cover-dark-lesson-dragged")
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-lesson-dragged")
        // A module's grip offers Move up to a screen reader: Putting it together goes before Core skills.
        val last = modules[2]
        compose.onNodeWithTag("study-pane").performScrollToNode(hasTestTag("study-module-grip-${last.key}"))
        val actions = compose.onNodeWithTag("study-module-grip-${last.key}").fetchSemanticsNode()
            .config[androidx.compose.ui.semantics.SemanticsActions.CustomActions]
        compose.runOnIdle { actions.first { it.label == "Move up" }.action() }
        compose.waitUntil(5_000L) {
            core.studyView.value.course(id)!!.modules.map { it.name } == listOf("1 · Foundations", "3 · Putting it together", "2 · Core skills")
        }
    }

    @Test
    @Config(qualifiers = ScreenShots.COVER)
    fun thisWeeksSessionStartsAndIsDoneInTheNextFrame() {
        // Study plan, slice 2b part 2: THIS WEEK with Start and Done (mockup).
        // A course with nothing ticked yet (lessons ticked today already count as today's session).
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, ThemeChoice.DARK)
        val core = core()
        context.useCoreForScreens(core)
        val id = runBlocking {
            core.tick()
            val id = checkNotNull(core.addStudyCourse(StudyFixture.TITLE).courseId)
            check(!core.addStudyLessons(id, outline).refused)
            core.setStudySession(id, 60)
            core.setStudySlot(id, "eve", true) // Mon and Wed evenings
            core.tick()
            id
        }
        val today = core.todayEpochDay()
        show(core, id)
        scrollTo(hasTestTag("study-week-button-$today"))
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("study", "cover-dark-this-week"))
        ScreenShots.assertSensible(compose, "cover-dark-this-week")
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-this-week")
        // Walk-through 2026-12-01 A15 (g4b 5): seven days from a Wednesday hold next Monday, so the card isn't called
        // "This week".
        ScreenShots.assertShows(compose, "cover-dark-this-week", "NEXT 7 DAYS")
        compose.onAllNodes(ScreenShots.plainText("THIS WEEK")).assertCountEquals(0)
        // Walk-through 2026-12-20 A5 (g08 3): "Welcome and / setup · 30 min / Evening · 1 h session" took three lines
        // beside Start; on the cover the name has the row's width and one line, the day, time, length and where the next.
        val week = core.studyView.value.course(id)!!.week
        listOf("Welcome and setup", "Spreadsheets refresher").forEach { ScreenShots.assertLaidOneLine(compose, "cover-dark-this-week", it) }
        week.forEach { ScreenShots.assertShows(compose, "cover-dark-this-week", it.compactSub) }
        ScreenShots.assertShows(compose, "cover-dark-this-week", "Today 20:30 · 30 min · Evening")
        compose.onAllNodes(ScreenShots.plainText("1 h session", substring = true)).assertCountEquals(0)
        // A15 (g4b 9): each row's lesson and place lines are never cut.
        ScreenShots.assertNotEllipsized(compose, "cover-dark-this-week", week.map { os.meka.core.domain.LoneWordGlue.measured(it.title) } + week.map { it.compactSub })
        compose.onNodeWithTag("study-week-button-$today").performClick()
        compose.mainClock.advanceTimeBy(16L)
        compose.onNode(hasContentDescription("Done, tick 1 lessons"), useUnmergedTree = true).assertExists()
        compose.mainClock.autoAdvance = true
        compose.waitUntil(5_000L) { core.studyView.value.course(id)!!.week.first().note != null }
        scrollTo(hasTestTag("study-week-button-$today"))
        compose.onNodeWithTag("study-week-button-$today").performClick()
        compose.mainClock.advanceTimeBy(16L)
        compose.onNode(hasContentDescription("Session done"), useUnmergedTree = true).assertExists()
        compose.mainClock.autoAdvance = true
        compose.waitUntil(5_000L) { core.studyView.value.course(id)!!.done == 1 }
        // CI run 43725591591: the line was on screen but only in the unmerged tree while its row's semantics settled.
        val ticked = ScreenShots.plainText("Ticked \u201CWelcome and setup\u201D")
        compose.waitUntil(5_000L) { compose.onAllNodes(ticked, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    @Config(qualifiers = ScreenShots.COVER)
    fun theNudgeToggleUnderThisWeekAnswersInTheNextFrame() {
        // Study plan, slice 2b rest: "Nudge me 10 minutes before · A card from Obi, not out loud" (mockup's toggle).
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, ThemeChoice.DARK)
        val core = core()
        context.useCoreForScreens(core)
        val id = runBlocking {
            core.tick()
            val id = checkNotNull(core.addStudyCourse(StudyFixture.TITLE).courseId)
            check(!core.addStudyLessons(id, outline).refused)
            core.setStudySession(id, 60)
            core.setStudySlot(id, "eve", true)
            core.tick()
            id
        }
        show(core, id)
        // Found and fixing week 10, A7 (g10 8): with a time chosen, "When you can study" goes over what's chosen rather
        // than read "When you / can study" beside it.
        scrollTo(hasTestTag("study-slot"))
        val slots = os.meka.core.domain.StudyPlanChoiceRules.slotsRow(core.studyView.value.course(id)!!.planInput)
        ScreenShots.assertLaidOneLine(compose, "cover-dark-nudge", slots.title)
        scrollTo(hasTestTag("study-nudge"))
        ScreenShots.assertShows(compose, "cover-dark-nudge", "Nudge me 10 minutes before")
        // A7 (g10 8): the nudge's title never leaves "before" alone on the cover.
        ScreenShots.assertNoLoneWords(compose, "cover-dark-nudge", listOf(os.meka.core.domain.StudyNudgeRules.TOGGLE))
        compose.onNodeWithTag("study-nudge").performClick()
        nextFrame()
        // One frame after the tap: the row says Off and so does its pill's word (no Crossfade a frame behind).
        compose.onNodeWithTag("study-nudge").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Off"))
        compose.onNode(hasText("Off") and hasAnyAncestor(hasTestTag("study-nudge")), useUnmergedTree = true).assertExists()
        compose.onNode(hasText("On") and hasAnyAncestor(hasTestTag("study-nudge")), useUnmergedTree = true).assertDoesNotExist()
        compose.mainClock.autoAdvance = true
        compose.waitUntil(5_000L) { core.studyView.value.course(id)?.nudge == false }
    }

    @Test
    @Config(qualifiers = ScreenShots.COVER)
    fun theSundayCheckInToggleUnderThisWeekAnswersInTheNextFrame() {
        // Study plan, slice 2b rest: "Sunday check-in · How the week went, and next week's sessions" (mockup's toggle).
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, ThemeChoice.DARK)
        val core = core()
        context.useCoreForScreens(core)
        val id = runBlocking {
            core.tick()
            val id = checkNotNull(core.addStudyCourse(StudyFixture.TITLE).courseId)
            check(!core.addStudyLessons(id, outline).refused)
            core.setStudySession(id, 60)
            core.setStudySlot(id, "eve", true)
            core.tick()
            id
        }
        show(core, id)
        scrollTo(hasTestTag("study-checkin"))
        ScreenShots.assertShows(compose, "cover-dark-checkin", "Sunday check-in")
        compose.onNodeWithTag("study-checkin").performClick()
        nextFrame()
        // One frame after the tap: the row says Off and so does its pill's word (no Crossfade a frame behind).
        compose.onNodeWithTag("study-checkin").assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Off"))
        compose.onNode(hasText("Off") and hasAnyAncestor(hasTestTag("study-checkin")), useUnmergedTree = true).assertExists()
        compose.onNode(hasText("On") and hasAnyAncestor(hasTestTag("study-checkin")), useUnmergedTree = true).assertDoesNotExist()
        compose.mainClock.autoAdvance = true
        compose.waitUntil(5_000L) { core.studyView.value.course(id)?.checkin == false }
    }

    @Test
    @Config(qualifiers = ScreenShots.COVER)
    fun fromAScreenshotFillsTheFieldToCheckThenAddLessonsAddsThem() {
        // Study plan, slice 3 part 1: a contents page's words (invented) land in the field as outline lines; nothing is
        // added until Add lessons.
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, ThemeChoice.DARK)
        val core = core()
        context.useCoreForScreens(core)
        val id = runBlocking {
            core.tick()
            val id = checkNotNull(core.addStudyCourse(StudyFixture.TITLE).courseId)
            core.tick()
            id
        }
        val page = "Course content\nSection 1: Getting started 0 / 2 | 14min\n1. Welcome\nPlay\n2min\n2. Installing the tools\n12min\n25% complete"
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    StudyPane(core, id, onClose = {}, onRemoved = {}, readScreenshot = { done -> done(os.meka.android.capture.PictureRead.Words(page)) })
                }
            }
        }
        compose.mainClock.advanceTimeBy(3_000L)
        compose.waitForIdle()
        scrollTo(hasTestTag("study-from-screenshot"))
        compose.onNodeWithTag("study-from-screenshot").performClick()
        compose.mainClock.advanceTimeBy(16L)
        compose.onNodeWithTag("study-outline").assertTextEquals("Section 1: Getting started\n1. Welcome 2 min\n2. Installing the tools 12 min")
        compose.mainClock.advanceTimeBy(1_000L)
        ScreenShots.assertShows(compose, "cover-dark-from-screenshot", "Read 2 lessons in 1 module, all with a time · check them, then Add lessons · the picture isn't kept")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("study", "cover-dark-from-screenshot"))
        assertEquals(0, core.studyView.value.course(id)!!.total)
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("Add lessons", useUnmergedTree = true).performClick()
        compose.waitUntil(5_000L) { core.studyView.value.course(id)?.total == 2 }
        assertEquals("1 · Getting started", core.studyView.value.course(id)!!.modules.single().name)
    }
}
