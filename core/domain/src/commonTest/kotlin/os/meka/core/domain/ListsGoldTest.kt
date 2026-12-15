package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: Lists' one gold is + Add; a sheet over it has its own one. */
class ListsGoldTest {
    @Test
    fun thePageKeepsGoldToAdd() {
        assertTrue(ListsGold.ADD_IS_GOLD)
        assertFalse(ListsGold.anyGoldBesideLead())
    }

    @Test
    fun eachSheetKeepsGoldToItsOwnLead() {
        assertTrue(ListsGold.SHEET_ADD_IS_GOLD)
        assertTrue(ListsGold.EDIT_DONE_IS_GOLD)
        assertFalse(ListsGold.anyGoldBesideSheetLead())
    }
}
