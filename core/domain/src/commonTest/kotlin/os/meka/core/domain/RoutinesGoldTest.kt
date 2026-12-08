package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Walk-through 2026-12-06 A15: Routines keeps one gold per screen. */
class RoutinesGoldTest {
    @Test
    fun onlyTheLeadIsGold() {
        assertFalse(RoutinesGold.anyGoldBesideLead())
        assertTrue(RoutinesGold.CARRY_ON_IS_GOLD)
        assertTrue(RoutinesGold.RUN_NOW_IS_GOLD)
    }

    @Test
    fun newLeadsOnlyWhileNothingRuns() {
        assertTrue(RoutinesGold.leadIsNew(0))
        assertFalse(RoutinesGold.leadIsNew(1))
        assertFalse(RoutinesGold.leadIsNew(2))
    }
}
