package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: Fasting's one gold is the ring while a fast runs, else Start fast. */
class FastingGoldTest {
    @Test
    fun exactlyOneOfTheRingAndTheButtonIsGold() {
        listOf(true, false).forEach { fasting ->
            assertEquals(1, listOf(FastingGold.ringIsGold(fasting), FastingGold.mainIsGold(fasting)).count { it })
        }
    }

    @Test
    fun theRingLeadsAFastAndStartFastTheRest() {
        assertTrue(FastingGold.ringIsGold(fasting = true))
        assertTrue(FastingGold.mainIsGold(fasting = false))
    }

    @Test
    fun nothingElseOnThePageIsGold() {
        assertFalse(FastingGold.anyGoldBesideLead())
    }
}
