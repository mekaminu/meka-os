package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Found and fixing week 9, A5 (g04 9): a sheet's scrolling chips end at rest on a whole row, never one sliced by its foot. */
class BottomWholeTest {
    private fun s(top: Int, bottom: Int) = TopWhole.Span(top, bottom)

    /** The payment sheet's marks: a label, then Need · Shared · Always shared on one row and Side hustle on the next. */
    private val marks = listOf(s(0, 120), s(128, 176), s(184, 232), s(184, 232), s(184, 232), s(240, 288))

    @Test fun nothingCutKeepsTheRoom() {
        assertNull(BottomWhole.cap(marks, 300, 8))
        // A row ending exactly on the edge is whole.
        assertNull(BottomWhole.cap(marks, 288, 8))
    }

    @Test fun theFourthMarkSlicedByTheFootWaitsWholeBelow() {
        // Side hustle's row (240–288) would be cut at 270: the body ends half a gap under the row above it.
        assertEquals(236, BottomWhole.cap(marks, 270, 8))
    }

    @Test fun piecesOfOneRowAreCutTogether() {
        // The edge at 200 cuts the three marks of one row: the body ends under the label's row, never mid-row.
        assertEquals(180, BottomWhole.cap(marks, 200, 8))
    }

    @Test fun neverGivesUpMoreThanAThird() {
        // One tall piece across the edge (a long form) is read in place; ending above it would empty the body.
        assertNull(BottomWhole.cap(listOf(s(0, 40), s(48, 900)), 300, 8))
        assertNull(BottomWhole.cap(listOf(s(0, 900)), 300, 8))
    }

    @Test fun noRoomNoCap() {
        assertNull(BottomWhole.cap(marks, 0, 8))
        assertNull(BottomWhole.cap(emptyList(), 300, 8))
    }
}
