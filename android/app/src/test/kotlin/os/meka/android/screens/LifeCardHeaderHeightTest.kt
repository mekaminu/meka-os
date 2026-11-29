package os.meka.android.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import os.meka.android.ask.LIFE_CARD_HEADER_TAG
import os.meka.android.ask.LifePageCard
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.core.domain.PageCard
import os.meka.core.domain.PageRow

/**
 * Walk-through 2026-11-22 A22: Dinners' "This week 7 · See all ›" header stood taller than "Shopping 1" and
 * "Favourites 4" on the same page (the link's 48 dp tap set its row's height, the others were only as tall as the
 * title). Every Life card's header is now one 48 dp row, link or not, so its first row starts at the same depth.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class, qualifiers = ScreenShots.COVER)
class LifeCardHeaderHeightTest {
    @get:Rule
    val compose = createComposeRule()

    private fun row(name: String) = PageRow(key = "r:$name", name = name, line = "", whenText = "", lit = false)

    @Test
    fun aCardWithSeeAllAndOneWithoutHaveTheSameHeader() {
        val week = PageCard("week", "This week", 7, listOf(row("Monday pasta")), more = "See all")
        val shop = PageCard("shop", "Shopping", 1, listOf(row("Leeks")), more = null)
        val faves = PageCard("faves", "Favourites", 4, listOf(row("Leek soup")), more = null)
        compose.setContent {
            MekaTheme {
                Column(
                    Modifier.width(344.dp).background(Meka.colors.background).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    listOf(week, shop, faves).forEach { LifePageCard(it, onMore = {}, onRow = {}) }
                }
            }
        }
        compose.waitForIdle()
        val d = compose.density.density
        val headers = compose.onAllNodes(hasTestTag(LIFE_CARD_HEADER_TAG), useUnmergedTree = true).fetchSemanticsNodes()
        assertEquals("three card headers", 3, headers.size)
        val heights = headers.map { it.size.height / d }
        heights.forEach { if (it < 47.5f) fail("a card header is ${it}dp tall, under one 48 dp row: $heights") }
        if (heights.max() - heights.min() > 0.5f) fail("card headers differ in height: $heights")
        // The first row sits the same depth under each card's title.
        fun depth(title: String, first: String): Float {
            val t = compose.onNode(hasText(title), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top
            val r = compose.onNode(hasText(first), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top
            return (r - t) / d
        }
        val depths = listOf(depth("This week", "Monday pasta"), depth("Shopping", "Leeks"), depth("Favourites", "Leek soup"))
        if (depths.max() - depths.min() > 0.5f) fail("first rows sit at different depths under their titles: $depths")
    }
}
