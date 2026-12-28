package os.meka.android.today

import androidx.compose.foundation.layout.Column
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaColors
import os.meka.android.designsystem.MekaTheme
import os.meka.android.goals.FastingTodayCardView
import os.meka.android.screens.ShotApplication
import os.meka.core.domain.BatteryCareStatus
import os.meka.core.domain.BatteryCareView
import os.meka.core.domain.FastingTodayCard
import os.meka.core.domain.HabitChip

/**
 * Found and fixing, week 9, A15 (walk-through 2026-12-20, g09 4): Today's face keeps one gold thing to tap (Up next's
 * Done). The fasting card's line and End, the battery line and its "Keep … awake", and a behind habit's name are not
 * drawn in the accent. Invented titles (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = ShotApplication::class)
class TodayGoldTest {
    @get:Rule
    val compose = createComposeRule()

    private fun colourOf(text: String): Color {
        val node = compose.onNode(os.meka.android.screens.ScreenShots.plainText(text, substring = true), useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results.first().layoutInput.style.color
    }

    @Test
    fun theFastingCardBatteryLineAndHabitsAreNotGold() {
        lateinit var colors: MekaColors
        val card = FastingTodayCard(fastId = "f-1", label = "Fasting", time = "13:30", stage = "Switching to fat",
            line = "2 h 30 to go · 19:45", fraction = 0.8f, spoken = "Fasting 13:30")
        val battery = BatteryCareView(status = BatteryCareStatus.NOT_EXEMPT, line = "Android may pause Navilife · Keep Navilife awake",
            critical = false, steps = emptyList(), allowInAndroid = false, openSamsung = false, gap = null)
        val chips = listOf(
            HabitChip(id = "h-1", title = "Read 20 pages", done = false, behind = true, tickLabel = "Tick Read 20 pages for today"),
            HabitChip(id = "h-2", title = "Stretch", done = true, behind = false, tickLabel = "Untick Stretch for today"),
        )
        compose.setContent {
            MekaTheme {
                colors = Meka.colors
                Column {
                    BatteryCareLine(battery, onDismiss = {})
                    HabitChipsRow(chips, play = false, tick = {})
                    FastingTodayCardView(card, open = {}, end = {})
                }
            }
        }
        compose.waitForIdle()
        assertEquals(colors.textSecondary, colourOf("2 h 30 to go"))
        assertEquals(colors.textPrimary, colourOf("End"))
        assertEquals(colors.textSecondary, colourOf("Keep Navilife awake"))
        assertEquals(colors.calendar3, colourOf("Read 20 pages"))
        assertEquals(colors.textSecondary, colourOf("Stretch"))
        listOf("2 h 30 to go", "End", "Keep Navilife awake", "Read 20 pages", "Stretch").forEach {
            assertNotEquals("$it is gold", colors.accent, colourOf(it))
        }
    }

    /** Week 10 A9 slice 5 (g11 4): the tasks heading's "Day list ›" and the "2 done today" line are not gold. */
    @Test
    fun theDayListLinkAndTheDoneLineAreNotGold() {
        lateinit var colors: MekaColors
        compose.setContent {
            MekaTheme {
                colors = Meka.colors
                Column {
                    Headed("Today · 2 left", link = DAY_LIST_LINK, progress = 0.5f) { }
                    DoneFoldLine("2 done today", "2 done today", toggle = {})
                }
            }
        }
        compose.waitForIdle()
        assertEquals(colors.textPrimary, colourOf(DAY_LIST_LINK))
        assertNotEquals("Day list › is gold", colors.accent, colourOf(DAY_LIST_LINK))
        assertEquals(colors.textSecondary, colourOf("2 done today"))
    }
}
