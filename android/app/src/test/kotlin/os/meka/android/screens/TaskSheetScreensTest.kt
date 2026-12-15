package os.meka.android.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.android.today.DetailPane
import os.meka.android.today.TodayActions
import os.meka.core.domain.ChecklistItem
import os.meka.core.domain.ChecklistRules
import os.meka.core.domain.GoalsView
import os.meka.core.domain.Lifecycle
import os.meka.core.domain.ReminderChoice
import os.meka.core.domain.Task
import os.meka.core.domain.TaskReminderView
import os.meka.core.domain.TaskWhenView
import os.meka.core.domain.WhenChoice

/**
 * Found and fixing, week 8, A15: a full task sheet (a time, a reminder, notes, a part-ticked checklist) keeps gold for
 * Done alone, its rows in cards, at rest and with When and Remind me unfolded; every item ticked, Complete is outlined.
 * Invented words only.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class, qualifiers = ScreenShots.COVER)
class TaskSheetScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private fun task(allTicked: Boolean) = Task(
        id = "t1", title = "Big shop", notes = "Bring the blue bag", lifecycle = Lifecycle.ACTIVE, dueAtMs = null, scheduledAtMs = null,
        estimateMinutes = 45, priority = 0, goalId = null, somedayKind = null, createdAtMs = 0L, completedAtMs = null,
        hasConflict = false,
        checklist = listOf(
            ChecklistItem("i1", "t1", "Eggs", checked = allTicked, position = 1),
            ChecklistItem("i2", "t1", "Bread", checked = allTicked, position = 2),
            ChecklistItem("i3", "t1", "Milk", checked = true, position = 3),
        ),
    )

    private val actions = TodayActions(
        add = {}, complete = {}, select = {}, rename = { _, _ -> }, delete = {}, resolve = { _, _ -> },
        repeatChoices = { emptyList() }, setRepeat = { _, _ -> }, skip = {}, snooze = {},
        addStep = { _, _ -> }, setStepDone = { _, _ -> }, removeStep = {}, moveStep = { _, _, _ -> },
        untickAll = {}, someday = {}, goals = MutableStateFlow(GoalsView.EMPTY), setGoal = { _, _ -> },
        whenOf = {
            TaskWhenView(
                label = "Today · 14:30", day = 100L, minute = 14 * 60 + 30, timeLabel = "14:30",
                chips = listOf(WhenChoice("Today", 100L, true), WhenChoice("Tomorrow", 101L, false)), suggestedMinute = 600,
            )
        },
        setWhen = { _, _, _ -> }, setNotes = { _, _ -> },
        reminderOf = {
            TaskReminderView("Today · 14:15", true, 2L, listOf(ReminderChoice("At 14:30", 1L, false), ReminderChoice("15 min before", 2L, true)))
        },
        setReminder = { _, _ -> },
    )

    private fun show(name: String, theme: ThemeChoice, allTicked: Boolean = false, unfold: Boolean = false) {
        ThemeChoice.save(ApplicationProvider.getApplicationContext<Context>(), theme)
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    DetailPane(task(allTicked), emptyList(), actions, Modifier.fillMaxSize(), onClose = {})
                }
            }
        }
        compose.waitForIdle()
        if (unfold) listOf("When, ", "Remind me, ").forEach {
            compose.onNode(hasContentDescription(it, substring = true) and hasClickAction()).performClick()
            compose.waitForIdle()
        }
        ScreenShots.assertTaskSheetGold(compose, name)
        if (allTicked) ScreenShots.assertShows(compose, name, ChecklistRules.COMPLETE_OFFER)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("task-sheet", name))
        ScreenShots.assertSensible(compose, name)
    }

    @Test fun fullDark() = show("fold-dark-many", ThemeChoice.DARK)
    @Test fun fullLight() = show("fold-light-many", ThemeChoice.LIGHT)
    @Test fun unfoldedDark() = show("fold-dark-unfolded", ThemeChoice.DARK, unfold = true)
    @Test fun allTickedDark() = show("fold-dark-all-ticked", ThemeChoice.DARK, allTicked = true)
}
