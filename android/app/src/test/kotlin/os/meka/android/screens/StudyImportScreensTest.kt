package os.meka.android.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.android.goals.GoalsRoute
import os.meka.android.goals.STUDY_IMPORT_TAG
import os.meka.core.domain.StudyImportRules
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * One-tap course import on the Fold: a course link waiting on Goals shows "Add <course> · … lessons?" at the top
 * (cover Dark and Light, read for nonsense and broken words, saved under `study/`); nothing is written until Add, which
 * makes the course; Cancel puts it away with nothing written. Invented course (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class StudyImportScreensTest {
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = StudyFixture.NOW // Wed 21 Oct 2026, 10:00 in London, as Board and Calendar (A13)

    // Walk-through 2026-11-15 A13: the link imports the same course the course page shows (3 modules, 8 lessons).
    private val link = StudyImportRules.link(StudyFixture.TITLE, StudyFixture.MODULES)

    private fun open(
        theme: ThemeChoice = ThemeChoice.DARK, text: String = link,
        line: String = "Add ${StudyFixture.TITLE} · 3 modules · 8 lessons?",
    ): Pair<ShotApplication, MekaCore> {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        val core = MekaCore(
            householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
            secureRandom = Random(51), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
        )
        context.useCoreForScreens(core)
        runBlocking { core.tick() }
        context.studyImport.value = text
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) { GoalsRoute(core) }
            }
        }
        // Flaked once on CI (run 43618122560): the card took longer than 80 turns (about 2 s) on a busy runner while
        // GoalsRoute asks the core for the offer; it stops as soon as the card shows, so more turns only cost a slow run.
        ScreenShots.awaitShows(compose, "import", line, turns = 320, atLeastMs = 30_000L)
        compose.mainClock.advanceTimeBy(1_000L)
        compose.waitForIdle()
        return context to core
    }

    private fun shoot(name: String, theme: ThemeChoice) {
        open(theme)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("study", name))
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertNoBrokenWords(compose, name)
        // Walk-through 2026-12-01 A21: every pill, row, link and glyph on screen takes a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        ScreenShots.assertShows(compose, name, StudyImportRules.LABEL)
        ScreenShots.assertShows(compose, name, StudyImportRules.NOTE)
        // Week 8, A15: Add is the one gold thing while a course waits; the rest of Goals behind it is in ink.
        ScreenShots.assertGoalsGold(compose, name, importing = true)
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun importCoverDark() = shoot("cover-dark-import", ThemeChoice.DARK)
    @Test @Config(qualifiers = ScreenShots.COVER) fun importCoverLight() = shoot("cover-light-import", ThemeChoice.LIGHT)

    /** Week 8, A15: a link that can't be read has only Close, in ink, so + New habit keeps the page's gold. */
    @Test
    @Config(qualifiers = ScreenShots.COVER)
    fun aLinkThatCantBeReadHasNoGoldInItsCard() {
        val name = "cover-dark-import-unread"
        open(text = "navilife://study/import?v=1", line = StudyImportRules.NOT_READ)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("study", name))
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertShows(compose, name, StudyImportRules.CLOSE)
        ScreenShots.assertGoalsGold(compose, name)
    }

    @Test
    @Config(qualifiers = ScreenShots.COVER)
    fun askingWritesNothingAndAddMakesTheCourse() {
        val (app, core) = open()
        assertTrue(core.studyView.value.courses.isEmpty())
        compose.mainClock.autoAdvance = true
        compose.onNodeWithTag("$STUDY_IMPORT_TAG-add").performClick()
        // The view catches up after the course and each lesson are written, so wait for the whole course.
        compose.waitUntil(10_000L) { runBlocking { core.tick() }; core.studyView.value.courses.singleOrNull()?.total == 8 }
        assertNull(app.studyImport.value)
        val c = core.studyView.value.courses.single()
        assertEquals(StudyFixture.TITLE, c.title)
        assertEquals(8, c.total)
        assertEquals(3, c.modules.size)
    }

    @Test
    @Config(qualifiers = ScreenShots.COVER)
    fun cancelPutsItAwayWithNothingWritten() {
        val (app, core) = open()
        compose.mainClock.autoAdvance = true
        compose.onNodeWithTag("$STUDY_IMPORT_TAG-cancel").performClick()
        compose.waitForIdle()
        assertNull(app.studyImport.value)
        assertTrue(core.studyView.value.courses.isEmpty())
    }
}
