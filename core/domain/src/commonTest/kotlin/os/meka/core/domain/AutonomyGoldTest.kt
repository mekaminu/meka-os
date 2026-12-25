package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** Found and fixing, week 9, A15 (g17 11): What Navilife may do has no gold; Your team's Obi icon isn't gold. */
class AutonomyGoldTest {
    @Test
    fun litRowsAndThePausedLineAreNotGold() {
        assertFalse(AutonomyGold.ON_ITS_OWN_DOT_IS_GOLD)
        assertFalse(AutonomyGold.PAUSED_LINE_IS_GOLD)
        assertEquals(0, AutonomyGold.goldCount(lit = 6, paused = false))
        assertEquals(0, AutonomyGold.goldCount(lit = 0, paused = true))
    }

    @Test
    fun teamKeepsTheMicAsItsOneGold() {
        assertFalse(TeamPageRules.OBI_ICON_IS_GOLD)
        assertFalse(TeamPageRules.BACK_IS_GOLD)
        assertFalse(TeamPageRules.NUMBER_IS_GOLD)
        assertFalse(TeamPageRules.ACTION_IS_GOLD)
        assertEquals(true, TeamPageRules.MIC_IS_GOLD)
    }
}
