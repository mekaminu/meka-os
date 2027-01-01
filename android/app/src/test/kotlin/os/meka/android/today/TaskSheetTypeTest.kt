package os.meka.android.today

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.MekaType
import os.meka.android.screens.ShotApplication
import os.meka.core.domain.GoalsView
import os.meka.core.domain.Lifecycle
import os.meka.core.domain.ReminderChoice
import os.meka.core.domain.Task
import os.meka.core.domain.TaskReminderView
import os.meka.core.domain.TaskWhenView
import os.meka.core.domain.WhenChoice

/**
 * The type pass (Meka 2027-01-01: "some text looks too big for tasks"; docs/reviews/2027-01-type-pass.md): a task
 * sheet's setting rows (When, Remind me, Repeat) were the old 19 sp medium item title, bigger than the task rows they
 * open from, beside small-caps labels for Notes, Checklist, Tag and Goal. They are row titles now, the look's Body
 * step (16 sp regular), with their value in the meta style; the sheet's own title is the look's Title step. Invented
 * words only.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = ShotApplication::class)
class TaskSheetTypeTest {
    @get:Rule
    val compose = createComposeRule()

    private val task = Task(
        id = "t1", title = "Big shop", notes = null, lifecycle = Lifecycle.ACTIVE, dueAtMs = null, scheduledAtMs = null,
        estimateMinutes = null, priority = 0, goalId = null, somedayKind = null, createdAtMs = 0L, completedAtMs = null,
        hasConflict = false, checklist = emptyList(),
    )

    private val actions = TodayActions(
        add = {}, complete = {}, select = {}, rename = { _, _ -> }, delete = {}, resolve = { _, _ -> },
        repeatChoices = { emptyList() }, setRepeat = { _, _ -> }, skip = {}, snooze = {},
        addStep = { _, _ -> }, setStepDone = { _, _ -> }, removeStep = {}, moveStep = { _, _, _ -> },
        untickAll = {}, someday = {}, goals = MutableStateFlow(GoalsView.EMPTY), setGoal = { _, _ -> },
        whenOf = {
            TaskWhenView(
                label = "Today · 14:30", day = 100L, minute = 14 * 60 + 30, timeLabel = "14:30",
                chips = listOf(WhenChoice("Today", 100L, true)), suggestedMinute = 10 * 60,
            )
        },
        setWhen = { _, _, _ -> }, setNotes = { _, _ -> },
        reminderOf = { TaskReminderView(label = "Off", isSet = false, atMs = null, choices = listOf(ReminderChoice("At 14:30", 1L, false))) },
        setReminder = { _, _ -> },
    )

    private fun styleOf(text: String): TextStyle {
        val node = compose.onNode(hasText(text), useUnmergedTree = true).fetchSemanticsNode()
        check(node.config.getOrNull(SemanticsProperties.Text) != null)
        val results = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results.first().layoutInput.style
    }

    @Test
    fun settingRowsAreRowTitlesWithMetaValues() {
        compose.setContent {
            MekaTheme {
                Column {
                    WhenSection(task, actions)
                    ReminderSection(task, actions)
                    RepeatSection(task, actions)
                }
            }
        }
        for (row in listOf("When", "Remind me", "Repeat")) {
            val s = styleOf(row)
            assertEquals("$row's size", MekaType.rowTitle.fontSize, s.fontSize)
            assertEquals("$row's weight", FontWeight(400), s.fontWeight)
        }
        assertEquals(16.sp, MekaType.rowTitle.fontSize)
        // A row's value is the meta step, smaller than its title, never the same size.
        for (value in listOf("Today · 14:30", "Off", "Doesn't repeat")) {
            assertEquals("$value's size", MekaType.itemMeta.fontSize, styleOf(value).fontSize)
        }
    }

    @Test
    fun theRolesKeepTheLooksSteps() {
        // Row title = the look's Body (16, regular); card title = Heading (17, the lightest bold); a task row's title
        // is the same as a row's; a sheet's title (nowTitle) is bigger than a card's title.
        assertEquals(MekaType.taskTitle.fontSize, MekaType.rowTitle.fontSize)
        assertEquals(MekaType.taskTitle.fontWeight, MekaType.rowTitle.fontWeight)
        assertEquals(17.sp, MekaType.cardTitle.fontSize)
        assertEquals(FontWeight(600), MekaType.cardTitle.fontWeight)
        check(MekaType.nowTitle.fontSize.value > MekaType.cardTitle.fontSize.value)
        check(MekaType.cardTitle.fontSize.value > MekaType.rowTitle.fontSize.value)
    }
}
