package os.meka.android.news

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import os.meka.android.designsystem.LocalReducedMotion
import os.meka.android.designsystem.MekaTheme
import os.meka.android.screens.ShotApplication
import os.meka.core.domain.NewsItem
import os.meka.core.domain.NewsTicker
import os.meka.core.domain.TickerMode
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore
import kotlin.random.Random

/**
 * Walk-through 2026-12-01 A21: the still ticker's ‹ and › (reduced motion, the bedside clock) are whole 48 × 48 taps,
 * not the glyph with 16 dp each side (about 39 wide). Invented headlines only (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = ShotApplication::class)
class NewsTickerTargetsTest {
    @get:Rule
    val compose = createComposeRule()

    private fun core() = MekaCore(
        householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
        secureRandom = Random(3), timeZone = { TimeZone.of("Europe/London") }, nowMs = { 0L },
    )

    private fun story(id: String, title: String) = NewsItem(id, title, null, "BBC News", "top", "BBC News · 49 min ago", null, 0L)

    @Test
    fun theStillTickersArrowsAreWholeTaps() {
        val ticker = NewsTicker(null, listOf(story("s1", "Markets steady ahead of a rate decision"), story("s2", "Weekend weather: cold and clear")))
        val core = core()
        compose.setContent {
            MekaTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    Box(Modifier.width(400.dp)) {
                        NewsTickerStrip(core, ticker, TickerMode.CALM, openStory = {}, openMatch = {})
                    }
                }
            }
        }
        compose.waitForIdle()
        val d = compose.density.density
        listOf("Previous headline", "Next headline").forEach { label ->
            val hit = SemanticsMatcher("taps as \"$label\"") { it.config.getOrNull(SemanticsActions.OnClick)?.label == label }
            val node = compose.onAllNodes(hit).fetchSemanticsNodes().singleOrNull() ?: throw AssertionError("no $label")
            val w = node.size.width / d
            val h = node.size.height / d
            assertTrue("$label is ${w.toInt()} × ${h.toInt()} dp (at least 48 × 48)", w >= 47.5f && h >= 47.5f)
        }
    }
}
