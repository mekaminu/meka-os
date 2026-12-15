package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: the task sheet's one gold thing is Done, and none beside a list that has its own. */
class TaskSheetGoldTest {
    @Test
    fun onlyDoneIsGold() {
        assertTrue(TaskSheetGold.doneIsGold(besideLead = false))
        assertFalse(TaskSheetGold.doneIsGold(besideLead = true))
        assertFalse(TaskSheetGold.anyGoldBesideLead())
    }
}
