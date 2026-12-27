package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DayListFootTest {
    private fun s(top: Int, bottom: Int, after: Int) = DayListFoot.Span(top, bottom, after)

    @Test fun nothingCutDrawsAsItIs() {
        assertNull(DayListFoot.foot(listOf(s(0, 100, 2), s(104, 200, 1), s(204, 300, 0)), viewportEnd = 400, cuePx = 30))
    }

    @Test fun theCutRowIsLeftOutAndTheCueCountsIt() {
        // Wednesday on the open Fold: four rows, the fourth cut by the add bar; room under the third for the cue.
        val foot = DayListFoot.foot(listOf(s(0, 80, 4), s(84, 200, 3), s(204, 320, 2), s(324, 440, 1), s(444, 560, 0)), viewportEnd = 500, cuePx = 30)
        assertEquals(DayListFoot.Foot(clipAt = 440, moreRows = 1), foot)
    }

    @Test fun tooLittleRoomForTheCueGivesUpOneMoreWholeRow() {
        val foot = DayListFoot.foot(listOf(s(0, 100, 3), s(104, 200, 2), s(204, 300, 1), s(304, 400, 0)), viewportEnd = 310, cuePx = 30)
        assertEquals(DayListFoot.Foot(clipAt = 200, moreRows = 2), foot)
    }

    @Test fun onlyTheHintCutNeedsNoCue() {
        // The last row is whole; only the drag hint below it runs past the foot.
        val foot = DayListFoot.foot(listOf(s(0, 100, 1), s(104, 200, 0), s(210, 240, 0)), viewportEnd = 220, cuePx = 30)
        assertEquals(DayListFoot.Foot(clipAt = 200, moreRows = 0), foot)
    }

    @Test fun nothingWholeLeavesTheListAlone() {
        assertNull(DayListFoot.foot(listOf(s(0, 500, 1)), viewportEnd = 300, cuePx = 30))
        assertNull(DayListFoot.foot(listOf(s(0, 290, 1), s(294, 500, 0)), viewportEnd = 300, cuePx = 30))
    }

    @Test fun aHeldTaskKeepsTheListsEndingAtRest() {
        // Week 9 A5 (g07 7): dragging a task across to Thursday left Wednesday's 22:00 row sliced at the foot.
        val rest = DayListFoot.Foot(clipAt = 440, moreRows = 3)
        assertEquals(rest, DayListFoot.held(rest, heldBottom = 200, crossing = false), "a held row above the ending keeps it")
        assertEquals(rest, DayListFoot.held(rest, heldBottom = 600, crossing = true), "a task carried to another day keeps it")
        assertEquals(rest, DayListFoot.held(rest, heldBottom = null, crossing = false), "a held row out of view keeps it")
        assertEquals(rest, DayListFoot.held(rest, heldBottom = 440, crossing = false), "a row ending right on it keeps it")
    }

    @Test fun aHeldRowCarriedBelowTheEndingOpensTheList() {
        val rest = DayListFoot.Foot(clipAt = 440, moreRows = 3)
        assertNull(DayListFoot.held(rest, heldBottom = 441, crossing = false))
        assertNull(DayListFoot.held(null, heldBottom = 100, crossing = true), "a list with nothing cut stays as it is")
    }

    @Test fun theCueReads() {
        assertEquals("↓ 1 more", DayListFoot.moreLine(1))
        assertEquals("↓ 3 more", DayListFoot.moreLine(3))
        assertEquals("1 more task below", DayListFoot.moreSpoken(1))
        assertEquals("2 more tasks below", DayListFoot.moreSpoken(2))
    }

    // Week 9 A10 (g07 15): a short day leaves no band between its hint and the add bar.
    @Test fun aShortListBringsTheAddBarUpUnderIt() {
        assertTrue(DayListFoot.barFollowsList(DayListPlace.ALONE))
        assertTrue(DayListFoot.barFollowsList(DayListPlace.FOLDED_BOARD))
        assertEquals(900, DayListFoot.listHeight(contentPx = 900, roomPx = 1700, follows = true))
    }

    @Test fun aLongListFillsThePageAndTheBarDocks() {
        assertEquals(1700, DayListFoot.listHeight(contentPx = 2600, roomPx = 1700, follows = true))
        assertEquals(0, DayListFoot.listHeight(contentPx = 50, roomPx = -10, follows = true))
    }

    @Test fun theSpreadsColumnsKeepTheirBarsLevel() {
        assertFalse(DayListFoot.barFollowsList(DayListPlace.SPREAD))
        assertEquals(1700, DayListFoot.listHeight(contentPx = 300, roomPx = 1700, follows = false))
    }

    // Week 10 A4 (g08 14): in the spread an empty day's line fills its column down to the docked add bar.
    @Test fun anEmptyDayFillsItsColumnOnlyWhereTheBarStaysDocked() {
        assertTrue(DayListFoot.emptyFillsColumn(DayListPlace.SPREAD))
        assertFalse(DayListFoot.emptyFillsColumn(DayListPlace.ALONE))
        assertFalse(DayListFoot.emptyFillsColumn(DayListPlace.FOLDED_BOARD))
        // Every place where it fills is one where the bar doesn't follow the list.
        DayListPlace.entries.filter { DayListFoot.emptyFillsColumn(it) }.forEach { assertFalse(DayListFoot.barFollowsList(it)) }
        assertTrue(DayListFoot.EMPTY_SPACE_MIN_DP in 48..160)
    }
}
