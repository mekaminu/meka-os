package os.meka.android.screens

import android.os.Looper
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.AndroidUiDispatcher
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import kotlin.coroutines.ContinuationInterceptor
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/**
 * [ChangeNotices]: with Compose's own notifier waiting on a message an earlier test lost, a tap made with the clock held
 * still redraws nothing (the 17 tap tests that failed at once), and with the test's own notifier it does. No HangWatch
 * here: it would start the notifier before the first half.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = ShotApplication::class)
class ChangeNoticesTest {
    @get:Rule
    val compose = createComposeRule()

    private fun turns() = repeat(30) {
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        compose.mainClock.advanceTimeBy(100)
    }

    private fun tap(): String {
        compose.onNodeWithTag("taps").performSemanticsAction(SemanticsActions.OnClick)
        turns()
        return ScreenShots.texts(compose).single()
    }

    /** Compose's dispatcher, left as a lost message leaves it: sure that one is on its way. */
    private fun withLostMessage(body: () -> Unit) {
        val dispatcher = assertNotNull(AndroidUiDispatcher.Main[ContinuationInterceptor])
        val waiting = dispatcher.javaClass.getDeclaredField("scheduledTrampolineDispatch").apply { isAccessible = true }
        waiting.setBoolean(dispatcher, true)
        try {
            body()
        } finally {
            // Whatever queued behind it runs with the next thing asked of it, so later tests get a working one.
            waiting.setBoolean(dispatcher, false)
            CoroutineScope(AndroidUiDispatcher.Main).launch { }
            Shadows.shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test
    fun aTapRedrawsEvenWhenAnEarlierTestLostComposesMessage() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            var taps by remember { mutableIntStateOf(0) }
            BasicText("Taps $taps", Modifier.testTag("taps").clickable { taps++ })
        }
        turns()
        assertEquals("Taps 1", tap(), "a tap doesn't redraw with Compose's own notifier working")
        withLostMessage {
            assertEquals("Taps 1", tap(), "Compose's lost message no longer stops a tap: ChangeNotices may not be needed")
            val notices = assertNotNull(ChangeNotices.start())
            try {
                assertEquals("Taps 3", tap(), "the test's own notifier didn't tell Compose")
            } finally {
                notices.stop()
            }
        }
        assertEquals("Taps 4", tap(), "Compose's own notifier didn't come back")
    }
}
