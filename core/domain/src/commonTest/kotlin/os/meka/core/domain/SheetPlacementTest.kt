package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Walk-through week 9, A5: a capped bottom sheet on the open Fold floats whole instead of running off the screen. */
class SheetPlacementTest {
    @Test
    fun onTheCoverTheSheetIsTheWindowsWidthAndMeetsItsFoot() {
        assertFalse(SheetPlacement.floats(344))
        assertEquals(0, SheetPlacement.footGapDp(344))
    }

    @Test
    fun onTheOpenFoldTheCappedSheetFloatsWithAGapUnderIt() {
        assertTrue(SheetPlacement.floats(841))
        assertEquals(SheetPlacement.FOOT_GAP_DP, SheetPlacement.footGapDp(841))
    }

    @Test
    fun itFloatsOnlyOnceTheresAGutterEachSide() {
        val edge = SheetPlacement.MAX_WIDTH_DP + 2 * SheetPlacement.GUTTER_DP
        assertFalse(SheetPlacement.floats(edge - 1))
        assertTrue(SheetPlacement.floats(edge))
    }
}
