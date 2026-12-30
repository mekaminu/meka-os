package os.meka.android.screens

import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.android.goals.TOP_PRIORITIES_ADD_TAG
import os.meka.android.goals.TopPrioritiesActions
import os.meka.android.goals.TopPrioritiesSection
import os.meka.core.domain.GoalHorizon
import os.meka.core.domain.TopPriorityRules
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore

/**
 * Goals with habits, step 6: Top priorities on Goals, by hand on the Fold. Three loose tasks, two in the list (one
 * towards a goal); "+ Add a priority" opens the pick and a tap adds the third; the list and Today agree on the order.
 * Every button answers a 48 dp touch. Saved under `goals/`. Invented data.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class TopPrioritiesScreensTest {
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val london = TimeZone.of("Europe/London")
    private val now = 1_794_477_600_000L // Thu 12 Nov 2026, 10:00 in London

    private fun until(what: () -> Boolean) {
        var i = 0
        while (!what() && i++ < 80) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
        }
    }

    private fun shows(text: String) = compose.onAllNodes(hasText(text, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun topPrioritiesByHand() {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, ThemeChoice.DARK)
        val core = MekaCore(
            householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
            secureRandom = Random(61), timeZone = { london }, nowMs = { now },
        )
        context.useCoreForScreens(core)
        val (plumber, ink) = runBlocking {
            core.tick()
            val garage = core.addGoal("Clear the garage", null, GoalHorizon.WEEK)
            val boxes = core.addTask("Buy boxes")
            val plumber = core.addTask("Call the plumber")
            val ink = core.addTask("Order printer ink")
            core.setTaskGoal(boxes, garage)
            core.addTopPriority(plumber)
            core.addTopPriority(boxes)
            plumber to ink
        }
        val goals = core.goalsView.value.goals
        val todayKey = core.today.value
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).padding(MekaSpace.gutter).testTag("screen")) {
                    TopPrioritiesSection(
                        goals,
                        TopPrioritiesActions(
                            load = { core.topPriorities() },
                            candidates = { core.topPriorityCandidates() },
                            add = { core.addTopPriority(it) },
                            remove = { core.removeTopPriority(it) },
                            move = { id, to -> core.moveTopPriority(id, to) },
                            link = { id, g -> core.setTaskGoal(id, g) },
                            undo = { core.undoTopPriority() },
                            key = todayKey,
                        ),
                    )
                }
            }
        }
        until { shows("Call the plumber") }
        assertTrue(shows("Towards Clear the garage"), "the goal line isn't shown")
        assertTrue(shows("2 priorities · both lead Today"), "no line under the label")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("goals", "top-priorities-dark"))
        ScreenShots.assertWholeTargets(compose, "top-priorities-dark", everyTap = true)

        compose.onNodeWithTag(TOP_PRIORITIES_ADD_TAG, useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        until { shows(TopPriorityRules.ADD_TITLE) && shows("Order printer ink") }
        compose.onNodeWithTag("top-priority-pick-$ink", useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        until { shows("Added Order printer ink") }
        assertTrue(shows("Added Order printer ink to Top priorities"), "no line after the add")
        val ids = runBlocking { core.topPriorities().rows.map { it.id } }
        assertEquals(listOf(plumber, ids[1], ink), ids)
        assertEquals(ids, core.today.value.topPriorityIds)
    }
}
