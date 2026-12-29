package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import os.meka.core.domain.TripBesideRules.Piece

class TripBesideTest {
    @Test
    fun aFoldedGroupIsOneWholeCard() {
        val p = TripBesideRules.pieces(open = false, rowIds = listOf("a", "b"), menuOpen = false, sheetFor = null)
        assertEquals(listOf(TripBesideRules.HEAD), p)
        val head = TripBesideRules.pieceOf(TripBesideRules.HEAD, p)
        assertEquals(Piece.ONLY, head)
        assertTrue(head.roundTop && head.roundBottom)
        assertFalse(head.lineOnTop)
    }

    @Test
    fun anOpenGroupRoundsItsHeadAndItsLastRow() {
        val p = TripBesideRules.pieces(open = true, rowIds = listOf("a", "b", "c"), menuOpen = false, sheetFor = null)
        assertEquals(Piece.FIRST, TripBesideRules.pieceOf(TripBesideRules.HEAD, p))
        assertEquals(Piece.MIDDLE, TripBesideRules.pieceOf("a", p))
        assertEquals(Piece.MIDDLE, TripBesideRules.pieceOf("b", p))
        assertEquals(Piece.LAST, TripBesideRules.pieceOf("c", p))
        assertTrue(Piece.MIDDLE.lineOnTop && Piece.LAST.lineOnTop)
        assertFalse(Piece.FIRST.roundBottom)
        assertFalse(Piece.LAST.roundTop)
    }

    @Test
    fun anOpenSheetUnderTheLastRowTakesTheCardsFoot() {
        val p = TripBesideRules.pieces(open = true, rowIds = listOf("a", "b"), menuOpen = true, sheetFor = "b")
        assertEquals(listOf(TripBesideRules.HEAD, TripBesideRules.MENU, "a", "b", TripBesideRules.SHEET + "b"), p)
        assertEquals(Piece.MIDDLE, TripBesideRules.pieceOf("b", p))
        assertEquals(Piece.LAST, TripBesideRules.pieceOf(TripBesideRules.SHEET + "b", p))
        assertEquals(Piece.MIDDLE, TripBesideRules.pieceOf(TripBesideRules.MENU, p))
    }

    @Test
    fun anEmptyOpenGroupIsItsHeadAlone() {
        val p = TripBesideRules.pieces(open = true, rowIds = emptyList(), menuOpen = false, sheetFor = null)
        assertEquals(Piece.ONLY, TripBesideRules.pieceOf(TripBesideRules.HEAD, p))
        assertEquals(Piece.ONLY, TripBesideRules.pieceOf("gone", p))
    }

    @Test
    fun aSlimPillStillSitsInsideATouchTarget() {
        assertTrue(TripBesideRules.PILL_DP < 48)
        assertEquals(0, TripBesideRules.CARD_PAD_DP % 8)
    }

    @Test
    fun tripListsHasOneGoldButtonTheAddFieldsAddAndAddAllIsOutlined() {
        assertTrue(TripPageGold.gold(TripBesideRules.ADD))
        assertFalse(TripPageGold.outlined(TripBesideRules.ADD))
        assertTrue(TripPageGold.outlined(TripSuggestRules.ADD_ALL))
        assertFalse(TripPageGold.gold(TripSuggestRules.ADD_ALL))
        assertTrue("Everyone" in TripPageGold.INK && TripListRules.SET_UP in TripPageGold.INK)
        TripPageGold.INK.forEach {
            assertFalse(TripPageGold.gold(it), it)
            assertFalse(TripPageGold.outlined(it), it)
        }
    }

    @Test
    fun tripListsKeepOneGoldTheAddFieldsAdd() {
        // Week 9, A15 (g19 7): ‹ Trips, the countdown, the tab, the bars, Add all's ring, Save, Undo, a picked person
        // and a refused line were gold beside Add.
        assertEquals(0, TripPageGold.goldBesideAdd())
        assertFalse(TripPageGold.CLOSE_IS_GOLD)
        assertFalse(TripPageGold.OUTLINE_IS_GOLD)
        assertFalse(TripPageGold.WARNING_IS_GOLD)
        assertTrue(TripPageGold.gold(TripBesideRules.ADD))
    }

    /** Week 10, A9 (g21 5): Obi's card's edge and the going sheet's Close aren't gold; his orb stays his brass mark. */
    @Test
    fun obisCardAndTheGoingSheetArentGold() {
        assertFalse(TripPageGold.SUGGEST_RING_IS_GOLD)
        assertFalse(TripPageGold.SHEET_CLOSE_IS_GOLD)
        assertTrue(TripPageGold.ORB_IS_BRASS)
        assertEquals(0, TripPageGold.goldBesideAdd())
    }
}
