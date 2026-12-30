package os.meka.android.screens

import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import kotlinx.coroutines.launch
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
import os.meka.android.today.TODAY_HABITS_UNDO_TAG
import os.meka.android.today.TodayHabitsCardView
import os.meka.android.today.todayHabitsKeepTag
import os.meka.android.today.todayHabitsListTag
import os.meka.android.today.todayHabitsMissTag
import os.meka.core.domain.HabitBoardRules
import os.meka.core.domain.HabitMark
import os.meka.core.domain.TodayHabitsRules
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore

/**
 * Goals with habits, step 5: Today's Habits card (approved 2026-12-30), by hand on the Fold. Five night time habits
 * and one morning one: the card shows night time's next three with "2 more after these"; a tick and a cross leave
 * the rows and fill the bar; Undo takes the cross back; Morning switches the list. Every button answers a 48 dp
 * touch. Saved under `today/`. Invented habits only.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class TodayHabitsScreensTest {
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

    private fun tap(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)

    @Test
    fun habitsOnTodayByHand() {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, ThemeChoice.DARK)
        val core = MekaCore(
            householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
            secureRandom = Random(62), timeZone = { london }, nowMs = { now },
        )
        context.useCoreForScreens(core)
        val ids = runBlocking {
            core.tick()
            val read = core.addHabitToList("Read 10 pages", false, HabitBoardRules.NIGHT)
            val phone = core.addHabitToList("Phone away by 10", true, HabitBoardRules.NIGHT)
            core.addHabitToList("Tidy the desk", false, HabitBoardRules.NIGHT)
            core.addHabitToList("Water the plants", false, HabitBoardRules.NIGHT)
            core.addHabitToList("Write tomorrow’s top 3", false, HabitBoardRules.NIGHT)
            core.addHabitToList("Stretch", false, HabitBoardRules.MORNING)
            listOf(read, phone)
        }
        val (read, phone) = ids
        val night = 21 * 60
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                val goals by core.goalsView.collectAsState()
                var list by remember { mutableStateOf<String?>(null) }
                var last by remember { mutableStateOf<String?>(null) }
                val scope = rememberCoroutineScope()
                val card = TodayHabitsRules.card(goals, night, list)
                Box(Modifier.fillMaxSize().background(Meka.colors.background).padding(MekaSpace.gutter).testTag("screen")) {
                    if (card != null) TodayHabitsCardView(
                        card, canUndo = last != null,
                        pick = { list = it; last = null },
                        mark = { r, kept ->
                            last = r.id
                            scope.launch { core.setHabitMark(r.id, card.day, if (kept) HabitMark.DONE else HabitMark.MISSED) }
                        },
                        undo = { last?.let { id -> scope.launch { core.setHabitMark(id, card.day, HabitMark.CLEAR) } }; last = null },
                        seeAll = {},
                    )
                }
            }
        }
        until { shows("Read 10 pages") }
        assertTrue(shows("0 of 5"), "no count")
        assertTrue(shows("2 more after these"), "no foot")
        assertTrue(shows("Phone away by 10"), "the Avoid habit isn't among the first three")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("today", "habits-card-dark"))
        ScreenShots.assertWholeTargets(compose, "habits-card-dark", everyTap = true)

        tap(todayHabitsKeepTag(read))
        until { shows("1 of 5") }
        tap(todayHabitsMissTag(phone))
        until { shows("2 of 5") }
        assertTrue(shows("Last 3 for night time"), "the foot didn't count down")
        val marks = core.goalsView.value.habits.associate { it.id to it.recent.last() }
        assertEquals(HabitMark.DONE, marks[read])
        assertEquals(HabitMark.MISSED, marks[phone])
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("today", "habits-card-marked-dark"))

        tap(TODAY_HABITS_UNDO_TAG)
        until { shows("1 of 5") }
        assertEquals(HabitMark.CLEAR, core.goalsView.value.habits.first { it.id == phone }.recent.last())

        tap(todayHabitsListTag(HabitBoardRules.MORNING))
        until { shows("Stretch") }
        assertTrue(shows("Last one for morning"), "Morning's foot isn't shown")
    }
}
