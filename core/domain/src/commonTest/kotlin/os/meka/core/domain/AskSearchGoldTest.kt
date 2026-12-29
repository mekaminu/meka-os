package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class AskSearchGoldTest {
    @Test fun theChosenTabIsTheStrongInkNotGold() {
        assertFalse(AskSearchGold.TAB_IS_GOLD)
        assertEquals(PageInk.STRONG, AskSearchGold.tabInk(true))
        assertEquals(PageInk.QUIET, AskSearchGold.tabInk(false))
        AskHubRules.TABS.forEach { assertEquals(1, AskSearchGold.strongTabs(it)) }
    }

    @Test fun seeAllIsTheOneGoldWhileSearching() {
        assertEquals(1, AskSearchGold.goldWhileSearching(seeAll = true))
        assertEquals(0, AskSearchGold.goldWhileSearching(seeAll = false))
    }
}
