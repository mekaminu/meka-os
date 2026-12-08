package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Walk-through 2026-12-06 A15: Plan's charts and tiles read in the page's ink, so its lead button is its one gold. */
class MoneyPlanChartGoldTest {
    @Test
    fun plansChartsAndTilesAreNotGold() {
        assertFalse(MoneyPlanChartGold.SLIDER_IS_GOLD)
        assertFalse(MoneyPlanChartGold.BAR_IS_GOLD)
        assertFalse(MoneyPlanChartGold.TILE_IS_GOLD)
        assertFalse(MoneyPlanChartGold.CUT_IS_GOLD)
        assertFalse(MoneyPlanChartGold.COUNT_IS_GOLD)
        assertFalse(MoneyPlanChartGold.FUN_BAR_IS_GOLD)
        assertFalse(MoneyPlanChartGold.SET_IS_GOLD)
        assertFalse(MoneyPlanChartGold.anyGold())
    }

    @Test
    fun aGoodDayKeepsItsGoldAndTheLeadStaysTheOneGoldButton() {
        assertTrue(MoneyPlanChartGold.GOOD_DAY_IS_GOLD)
        assertEquals(MoneyPlanLayout.LEAD_SAVE, MoneyPlanLayout.lead(save = true, clear = true))
    }
}
