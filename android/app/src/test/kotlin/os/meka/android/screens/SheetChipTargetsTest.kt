package os.meka.android.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.goals.Chips
import os.meka.android.today.TodayActions
import os.meka.android.today.WhenSection
import os.meka.core.domain.GoalsView
import os.meka.core.domain.Lifecycle
import os.meka.core.domain.Task
import os.meka.core.domain.TaskWhenView
import os.meka.core.domain.WhenChoice

/**
 * Walk-through 2026-11-22 A21, the sheets: the caption chips in the task sheet's When (Today · Tomorrow · Pick a date,
 * Add a time, ‹ ›, No time), its Goal and Remind me rows, Add event's chips and ‹ ›, Goals' and Habits' setting chips
 * were their words plus 8 dp, about 33 dp to hit. Each now takes a whole 48 dp tap but keeps its drawn chip and its
 * height in the sheet, so nothing under it moves; a tap just outside the drawn chip still acts. Invented words only.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class, qualifiers = ScreenShots.COVER)
class SheetChipTargetsTest {
    @get:Rule
    val compose = createComposeRule()

    private val task = Task(
        id = "t1", title = "Big shop", notes = null, lifecycle = Lifecycle.ACTIVE, dueAtMs = null, scheduledAtMs = null,
        estimateMinutes = null, priority = 0, goalId = null, somedayKind = null, createdAtMs = 0L, completedAtMs = null,
        hasConflict = false, checklist = emptyList(),
    )

    private val set = mutableListOf<Pair<Long, Int?>>()

    private fun actions(minute: Int?) = TodayActions(
        add = {}, complete = {}, select = {}, rename = { _, _ -> }, delete = {}, resolve = { _, _ -> },
        repeatChoices = { emptyList() }, setRepeat = { _, _ -> }, skip = {}, snooze = {},
        addStep = { _, _ -> }, setStepDone = { _, _ -> }, removeStep = {}, moveStep = { _, _, _ -> },
        untickAll = {}, someday = {}, goals = MutableStateFlow(GoalsView.EMPTY), setGoal = { _, _ -> },
        whenOf = {
            TaskWhenView(
                label = if (minute == null) "Today" else "Today · 14:30", day = 100L, minute = minute,
                timeLabel = minute?.let { "14:30" },
                chips = listOf(WhenChoice("Today", 100L, true), WhenChoice("Tomorrow", 101L, false)),
                suggestedMinute = 10 * 60,
            )
        },
        setWhen = { _, day, m -> set += day to m }, setNotes = { _, _ -> },
        reminderOf = { error("not drawn here") }, setReminder = { _, _ -> },
    )

    private fun showWhen(minute: Int?) {
        val a = actions(minute)
        compose.setContent {
            MekaTheme {
                Column(Modifier.width(344.dp).background(Meka.colors.background).padding(16.dp)) {
                    WhenSection(task, a)
                    Text("Below", Modifier.testTag("below"))
                }
            }
        }
        compose.waitForIdle()
        compose.onNode(hasContentDescription("When, ", substring = true) and hasClickAction()).performClick()
        compose.waitForIdle()
    }

    /** The chip matching [m] takes a 48 dp tap; then a tap [fromTop] dp below its top edge, or [fromBottom] dp above its bottom edge. */
    private fun assertInPlace(name: String, m: androidx.compose.ui.test.SemanticsMatcher, fromTop: Float? = null, fromBottom: Float? = null) {
        ScreenShots.assertTallTarget(compose, name, m)
        val d = compose.density.density
        val node = compose.onNode(m)
        fromTop?.let { y -> node.performTouchInput { click(Offset(centerX, y * d)) } }
        fromBottom?.let { y -> node.performTouchInput { click(Offset(centerX, height - y * d)) } }
        compose.waitForIdle()
    }

    @Test
    fun whensDayChipsAndAddATimeAreWholeTargetsInPlace() {
        showWhen(minute = null)
        val name = "When"
        // The day chips sit in a sliding row; a tap just under the drawn Tomorrow (clear of Add a time) still picks it.
        assertInPlace("$name Tomorrow", hasText("Tomorrow") and hasClickAction(), fromBottom = 2f)
        assertEquals(101L to null, set.lastOrNull(), "a tap just under Tomorrow's drawn chip didn't pick Tomorrow")
        assertInPlace("$name Pick a date", hasText("Pick a date") and hasClickAction())
        // Add a time: a tap just above the drawn chip, in the gap under the day chips, adds the suggested time.
        assertInPlace("$name Add a time", hasText("Add a time") and hasClickAction(), fromTop = 2f)
        assertEquals(100L to 10 * 60, set.lastOrNull(), "a tap just above Add a time's drawn chip didn't add a time")
        val chip = compose.onNode(hasText("Add a time") and hasClickAction()).fetchSemanticsNode()
        val below = compose.onNodeWithTag("below").fetchSemanticsNode()
        if (below.boundsInRoot.top < chip.boundsInRoot.top + 30f * compose.density.density)
            fail("$name: Below starts inside Add a time")
    }

    @Test
    fun whensTimeStepsAndNoTimeAreWholeTargets() {
        showWhen(minute = 14 * 60 + 30)
        val name = "When with a time"
        assertInPlace("$name ‹", hasContentDescription("15 minutes earlier") and hasClickAction(), fromTop = 2f)
        assertEquals(100L to 14 * 60 + 15, set.lastOrNull(), "a tap just above ‹ didn't step 15 minutes earlier")
        assertInPlace("$name ›", hasContentDescription("15 minutes later") and hasClickAction(), fromBottom = 2f)
        assertEquals(100L to 14 * 60 + 45, set.lastOrNull(), "a tap just under › didn't step 15 minutes later")
        assertInPlace("$name No time", hasText("No time") and hasClickAction(), fromTop = 2f)
        assertEquals(100L to null, set.lastOrNull(), "a tap just above No time didn't clear the time")
    }

    @Test
    fun goalsSettingChipsAreWholeTargetsInPlace() {
        compose.setContent {
            var picked by remember { mutableStateOf(-1) }
            MekaTheme {
                Column(Modifier.width(344.dp).background(Meka.colors.background).padding(16.dp)) {
                    Box(Modifier.testTag("chips")) {
                        Chips("Every", listOf("Day" to true, "Weekdays" to false, "3 a week" to false)) { picked = it }
                    }
                    Text("Picked · $picked", Modifier.testTag("below"))
                }
            }
        }
        compose.waitForIdle()
        val name = "Goals chips"
        val chips = compose.onNodeWithTag("chips").fetchSemanticsNode()
        val d = compose.density.density
        if (chips.size.height / d >= 60f) fail("$name: the chips take ${chips.size.height / d} dp; they should keep their height")
        assertInPlace(name, hasText("Weekdays") and hasClickAction(), fromBottom = 2f)
        compose.onNodeWithText("Picked · 1").assertExists()
        assertInPlace(name, hasText("3 a week") and hasClickAction(), fromTop = 2f)
        compose.onNodeWithText("Picked · 2").assertExists()
    }
}
