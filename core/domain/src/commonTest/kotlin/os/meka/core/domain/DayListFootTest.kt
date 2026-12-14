package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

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

    @Test fun theCueReads() {
        assertEquals("↓ 1 more", DayListFoot.moreLine(1))
        assertEquals("↓ 3 more", DayListFoot.moreLine(3))
        assertEquals("1 more task below", DayListFoot.moreSpoken(1))
        assertEquals("2 more tasks below", DayListFoot.moreSpoken(2))
    }
}
