package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Walk-through 2026-12-06 A15: the Brief keeps gold to Got it (or the ✓ once read). */
class BriefGoldTest {
    @Test
    fun onlyGotItIsGold() {
        assertFalse(BriefGold.CLOSE_IS_GOLD)
        assertFalse(BriefGold.LISTEN_IS_GOLD)
        assertFalse(BriefGold.DONE_IS_GOLD)
        assertTrue(BriefGold.GOT_IT_IS_GOLD)
        assertFalse(BriefGold.anyGoldBesideLead())
    }
}
