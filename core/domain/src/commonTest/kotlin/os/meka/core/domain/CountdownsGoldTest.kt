package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Walk-through 2026-12-06 A15: Countdowns keeps gold to + Add, and its full-screen view to Done. */
class CountdownsGoldTest {
    @Test
    fun onlyTheLeadIsGold() {
        assertFalse(CountdownsGold.anyGoldBesideLead())
        assertTrue(CountdownsGold.DONE_IS_GOLD)
    }
}
