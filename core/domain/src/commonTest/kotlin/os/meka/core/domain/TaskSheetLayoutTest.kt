package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** Found and fixing, week 9, A10 (g01 11): the task detail's pills follow its rows, with no dead band between. */
class TaskSheetLayoutTest {
    @Test
    fun aShortTaskLeavesNoBandOverThePills() {
        assertFalse(TaskSheetLayout.ROWS_FILL_PANE)
        assertEquals(240f, TaskSheetLayout.rowsHeight(rowsDp = 240f, roomDp = 440f))
        assertEquals(0f, TaskSheetLayout.bandUnderRows(rowsDp = 240f, roomDp = 440f))
    }

    @Test
    fun aLongTaskScrollsInTheRoomThereIs() {
        assertEquals(440f, TaskSheetLayout.rowsHeight(rowsDp = 900f, roomDp = 440f))
        assertEquals(0f, TaskSheetLayout.bandUnderRows(rowsDp = 900f, roomDp = 440f))
    }

    @Test
    fun rowsNotMeasuredYetTakeTheRoom() {
        assertEquals(440f, TaskSheetLayout.rowsHeight(rowsDp = -1f, roomDp = 440f))
    }
}
