package os.meka.android.search

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.MekaType
import os.meka.android.screens.ShotApplication
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore
import kotlin.random.Random

/**
 * The type pass, slice 5c part 2 (docs/reviews/2027-01-type-pass.md): Search named itself at 34 sp like the old
 * greeting and its matches were 19 sp medium. Now the page's name is `pageTitle` as every page under Ask, and a match
 * is a row, `rowTitle`.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = ShotApplication::class)
class SearchTypeTest {
    @get:Rule
    val compose = createComposeRule()

    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London

    private fun core() = MekaCore(
        householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
        secureRandom = Random(17), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    private fun styleOf(text: String): TextStyle {
        val node = compose.onNode(hasText(text), useUnmergedTree = true).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results.first().layoutInput.style
    }

    private fun assertRole(what: String, role: TextStyle, s: TextStyle) {
        assertEquals("$what's size", role.fontSize, s.fontSize)
        assertEquals("$what's weight", role.fontWeight, s.fontWeight)
    }

    @Test
    fun searchNamesItselfWithThePageTitleAndItsMatchesAreRows() {
        val core = core()
        runBlocking { core.addTask("Water the plants") }
        compose.setContent {
            MekaTheme { Box(Modifier.fillMaxSize()) { SearchPane(core, onClose = {}, openItem = {}, initialQuery = "plants") } }
        }
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText("Water the plants"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        assertRole("Search's title", MekaType.pageTitle, styleOf("Search"))
        assertRole("A match", MekaType.rowTitle, styleOf("Water the plants"))
    }
}
