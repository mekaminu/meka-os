package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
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

    @Test
    fun onlyThePickedTabReadsInTheStrongInk() {
        // Week 9 A15 (g12 13): a tab with something due reads like the others, not like the picked one.
        assertEquals(PageInk.STRONG, ListsGold.tabInk(selected = true, due = 0))
        assertEquals(PageInk.STRONG, ListsGold.tabInk(selected = true, due = 2))
        assertEquals(PageInk.QUIET, ListsGold.tabInk(selected = false, due = 2))
        assertEquals(PageInk.QUIET, ListsGold.tabInk(selected = false, due = 0))
        assertEquals(1, ListsGold.strongTabs(selected = 4, dues = listOf(2, 0, 1, 1, 0)))
        assertEquals(1, ListsGold.strongTabs(selected = 0, dues = listOf(2, 0, 1, 1, 0)))
    }
}
