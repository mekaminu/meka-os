package os.meka.android.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import kotlin.test.assertEquals
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import os.meka.android.calendar.EventActionHandlers
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.today.AllDayRow
import os.meka.android.today.LocalScheduleCard
import os.meka.core.domain.AllDayItem
import os.meka.core.domain.CalendarEvent

/**
 * Walk-through 2026-11-22 A21 (g4a 13): the quiet "Make it a task" beside an all-day entry that reads like a to-do was
 * its words plus 4 dp, about 24 dp to hit. It now takes a whole 48 dp tap in place inside a 48 dp row (the row's
 * rounded clip would stop a touch past its edge), and a tap just above or below the drawn words still makes the task.
 * Invented words only.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class, qualifiers = ScreenShots.COVER)
class MakeItATaskTargetTest {
    @get:Rule
    val compose = createComposeRule()

    private val event = CalendarEvent(
        id = "e1", title = "Pay the cleaner", startAtMs = 0L, endAtMs = 86_400_000L, allDay = true,
        location = null, provider = "google", account = null, calendarName = "Personal",
    )

    private fun show(card: Boolean, made: MutableList<String>) {
        val handlers = EventActionHandlers(prep = {}, hide = {}, makeTask = { made += it.id })
        compose.setContent {
            MekaTheme {
                CompositionLocalProvider(LocalScheduleCard provides card) {
                    Column(Modifier.width(344.dp).background(Meka.colors.background).padding(16.dp)) {
                        Box(Modifier.testTag("row")) {
                            AllDayRow(AllDayItem(event, line = null, todo = true), handlers = handlers)
                        }
                        Text("Below", Modifier.testTag("below"))
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun check(card: Boolean) {
        val made = mutableListOf<String>()
        show(card, made)
        val name = if (card) "Today's Schedule card" else "the agenda"
        val m = hasText("Make it a task") and hasClickAction()
        ScreenShots.assertTallTarget(compose, "$name Make it a task", m)
        val d = compose.density.density
        val row = compose.onNodeWithTag("row").fetchSemanticsNode()
        // The link's whole target lies inside the row, whose rounded clip would stop a touch past its edge.
        val link = compose.onNode(m).fetchSemanticsNode().boundsInRoot
        if (link.top < row.boundsInRoot.top - 0.5f || link.bottom > row.boundsInRoot.bottom + 0.5f)
            fail("$name: the link's target ($link) runs past its row (${row.boundsInRoot})")
        val node = compose.onNode(m)
        node.performTouchInput { click(Offset(centerX, 2f * d)) }
        compose.waitForIdle()
        assertEquals(listOf("e1"), made, "$name: a tap just above the drawn words didn't make the task")
        node.performTouchInput { click(Offset(centerX, height - 2f * d)) }
        compose.waitForIdle()
        assertEquals(listOf("e1", "e1"), made, "$name: a tap just below the drawn words didn't make the task")
    }

    @Test
    fun inTodaysScheduleCardItIsAWholeTargetInPlace() = check(card = true)

    @Test
    fun inTheAgendaItIsAWholeTargetInPlace() = check(card = false)
}
