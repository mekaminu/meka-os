package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Week 9 A15 (g02 3): All tidied mail while selecting keeps one gold thing, Put back N. */
class TidiedSelectGoldTest {
    private fun bar(trash: String?, putBack: String?) =
        ArchivedSelectBar("5 selected", "Clear this page", false, trash, putBack, "5 emails selected.")

    @Test
    fun closeDoneAndTheTicksAreNeverGold() {
        assertFalse(TidiedSelectGold.CLOSE_IS_GOLD)
        assertFalse(TidiedSelectGold.DONE_IS_GOLD)
        assertFalse(TidiedSelectGold.TICK_IS_GOLD)
        assertEquals(0, TidiedSelectGold.goldTicks(5))
    }

    @Test
    fun putBackIsTheOneGoldOnceOffered() {
        assertTrue(TidiedSelectGold.PUT_BACK_IS_GOLD)
        assertEquals(1, TidiedSelectGold.goldCount(bar("Trash 5", "Put back 5")))
        // Nothing that can be put back picked (or nothing picked): no gold at all, Trash stays red.
        assertEquals(0, TidiedSelectGold.goldCount(bar("Trash 2", null)))
        assertEquals(0, TidiedSelectGold.goldCount(bar(null, null)))
    }
}
