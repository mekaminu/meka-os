package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: Protected time keeps its help behind the ⓘ and gold to putting tonight back. */
class ProtectedPageTest {
    private val off = ProtectedView.EMPTY
    private val on = ProtectedView(
        evenings = true, fromMin = 19 * 60, weekends = false, summary = "", todayLine = "Protected from 19:00 tonight",
        openAction = ProtectedRules.Lifted.EVENING.action,
    )
    private val lifted = on.copy(openAction = null, openToday = true, undoAction = ProtectedRules.Lifted.EVENING.undo)

    @Test
    fun theInfoSaysTheRuleAndWhatWorkMailDoes() {
        listOf(off, on, on.copy(holdMail = false)).forEach { assertTrue(ProtectedPageRules.info(it).startsWith(ProtectedRules.NOTE)) }
        assertTrue(ProtectedPageRules.info(off).endsWith(ProtectedPageRules.MAIL_LATER))
        assertFalse("07:00" in ProtectedPageRules.info(off))
        assertTrue(ProtectedPageRules.info(on).endsWith(ProtectedMailRules.NOTE))
        // Work mail showing as it comes: nothing says it waits.
        assertEquals(ProtectedRules.NOTE, ProtectedPageRules.info(on.copy(holdMail = false)))
        assertEquals(emptyList(), ScreenSenseRules.problems(listOf(off, on, on.copy(holdMail = false)).map(ProtectedPageRules::info)))
    }

    @Test
    fun onlyProtectingAgainIsGold() {
        assertNull(ProtectedPageRules.action(off))
        assertEquals("Open tonight, just this once", ProtectedPageRules.action(on))
        assertEquals("Protect tonight again", ProtectedPageRules.action(lifted))
        assertFalse(ProtectedPageRules.actionIsGold(off))
        assertFalse(ProtectedPageRules.actionIsGold(on))
        assertTrue(ProtectedPageRules.actionIsGold(lifted))
        assertFalse(ProtectedPageRules.CLOSE_IS_GOLD)
    }

    @Test
    fun groupsSitFurtherApartThanTheRowsInsideOne() {
        // Week 9, A10 (g18 5): one rhythm, groups twice the rows' gap, so 20 px over today's card vs 55 under it can't return.
        assertEquals(16, ProtectedPageRules.GROUP_GAP_DP)
        assertEquals(8, ProtectedPageRules.ROW_GAP_DP)
        assertTrue(ProtectedPageRules.GROUP_GAP_DP > ProtectedPageRules.ROW_GAP_DP)
    }
}
