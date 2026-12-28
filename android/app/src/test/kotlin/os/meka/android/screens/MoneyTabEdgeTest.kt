package os.meka.android.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import os.meka.android.ask.MoneyTabPills
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.MekaType
import os.meka.core.domain.MoneyTab
import os.meka.core.domain.MoneyTabs
import os.meka.core.domain.TabPeekRules

/**
 * Walk-through 2026-12-13, A7 (g2a 11): Money opened on Accounts showed the tab strip's left edge cutting Spending to a
 * lone "ng". On the closed Fold, whichever tab is open, the open pill shows whole, the left edge leaves at least half of
 * a cut word ([TabPeekRules.LEFT_WORD_MIN]) and the right edge at least [TabPeekRules.PEEK_MIN] of a cut pill.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class, qualifiers = ScreenShots.COVER)
class MoneyTabEdgeTest {
    @get:Rule
    val compose = createComposeRule()

    private val width = 344f

    private fun check(chosen: MoneyTab) {
        val labels = mutableMapOf<MoneyTab, Float>()
        compose.setContent {
            // The labels' own widths, measured as the strip measures them, so a cut word's share leaves its padding out.
            val measurer = androidx.compose.ui.text.rememberTextMeasurer()
            val density = androidx.compose.ui.platform.LocalDensity.current
            MoneyTabs.ALL.forEach { t ->
                labels[t] = with(density) { measurer.measure(t.label, MekaType.metaStrong, maxLines = 1).size.width.toDp().value }
            }
            MekaTheme {
                // The closed Fold's page: 344 dp wide less the page's 16 dp each side; the row runs to the screen's edges.
                Column(Modifier.width(width.dp).background(Meka.colors.background).padding(horizontal = 16.dp)) {
                    MoneyTabPills(chosen) {}
                }
            }
        }
        compose.waitForIdle()
        val d = compose.density.density
        MoneyTabs.ALL.forEach { t ->
            val n = compose.onNode(hasContentDescription(MoneyTabs.spoken(t, t == chosen)), useUnmergedTree = true).fetchSemanticsNode()
            val left = n.positionInRoot.x / d
            val w = n.size.width / d
            val shown = (minOf(left + w, width) - maxOf(left, 0f)).coerceAtLeast(0f)
            // Week 10 A9 (g04 6, g05 4): no tab is gold, chosen or not; the tab's own lead is its one gold thing.
            if (n.config.getOrNull(os.meka.android.ask.LitGoldKey) != false) fail("$chosen open: ${t.label}'s pill isn't marked as not gold")
            if (t == chosen && shown < w - 0.5f) fail("$chosen open: its pill shows ${"%.1f".format(shown)} of ${"%.1f".format(w)} dp")
            if (shown > 0.5f && shown < w - 0.5f) {
                if (left < 0f) {
                    // Cut at the left, the word's start is gone: at least half of the label shows (its padding doesn't count).
                    val label = labels.getValue(t)
                    val pad = (w - label) / 2
                    val word = ((shown - pad) / label).coerceIn(0f, 1f)
                    if (word < TabPeekRules.LEFT_WORD_MIN) fail("$chosen open: ${t.label} shows ${"%.2f".format(word)} of its word at the left edge")
                } else if (shown / w < TabPeekRules.PEEK_MIN) {
                    fail("$chosen open: ${t.label} is cut to a sliver at the right edge (${"%.1f".format(shown)} of ${"%.1f".format(w)} dp)")
                }
            }
        }
    }

    @Test fun spendingOpen() = check(MoneyTab.SPENDING)
    @Test fun billsOpen() = check(MoneyTab.BILLS)
    @Test fun planOpen() = check(MoneyTab.PLAN)
    @Test fun tradingOpen() = check(MoneyTab.TRADING)
    @Test fun accountsOpen() = check(MoneyTab.ACCOUNTS)
}
