package os.meka.android.designsystem

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import os.meka.android.screens.ScreenShots
import os.meka.android.screens.ShotApplication
import os.meka.core.domain.DotBreak
import os.meka.core.domain.LifeTileRules

/**
 * Found and fixing week 9, A13 (g01 12, g19 17): a toast that fits reads as written; one that wraps on the cover holds
 * the thing it names whole and breaks at its dot.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class, qualifiers = ScreenShots.COVER)
class ToastTextTest {
    @get:Rule
    val compose = createComposeRule()

    private fun drawn(line: String, widthDp: Int): String {
        compose.setContent { MekaTheme { ToastText(line, MekaType.caption, Meka.colors.textSecondary, Modifier.width(widthDp.dp)) } }
        compose.waitForIdle()
        return ScreenShots.texts(compose).first { DotBreak.plain(it) == line }
    }

    @Test
    fun aShortToastReadsAsWritten() {
        assertEquals("Removed Sun cream", drawn("Removed Sun cream", 300))
    }

    @Test
    fun aWrappingRemovedLineHoldsTheNameWhole() {
        val laid = drawn("Removed Travel insurance from Before we leave", 150)
        assertTrue("the name is held: $laid", laid.contains("Travel${LifeTileRules.GLUE}insurance"))
    }

    @Test
    fun aWrappingDotToastBreaksAtItsDot() {
        val laid = drawn("Done · Kids' football registration form", 150)
        assertEquals("Done", DotBreak.lines(laid).first())
    }
}
