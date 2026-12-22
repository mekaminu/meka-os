package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: Annual leave keeps its help behind the ⓘ, and one gold thing at a time. */
class LeaveGoldTest {
    @Test
    fun addLeadsThePageAndBookAHolidaysSheet() {
        assertTrue(LeaveGold.ADD_IS_GOLD && LeaveGold.BOOK_IS_GOLD && LeaveGold.SHEET_ADD_IS_GOLD)
        val rest = listOf(
            LeaveGold.CLOSE_IS_GOLD, LeaveGold.CHOICE_IS_GOLD, LeaveGold.STEPPER_IS_GOLD,
            LeaveGold.REMOVE_IS_GOLD, LeaveGold.WARNING_IS_GOLD,
        )
        assertEquals(0, rest.count { it })
    }

    @Test
    fun theInfoHoldsWhatTheFootSaid() {
        listOf("only work days count", "a day off on both apps", "no work band", "no commute", "“annual leave · no work”", "nothing is sent")
            .forEach { assertTrue(it in LeavePageRules.INFO.lowercase(), "the ⓘ doesn't say \"$it\"") }
        assertEquals(emptyList(), ScreenSenseRules.problems(listOf(LeavePageRules.INFO)))
    }
}
