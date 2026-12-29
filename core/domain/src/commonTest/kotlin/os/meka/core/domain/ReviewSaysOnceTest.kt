package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Walk-through 2026-12-27 A11 (g07 5): the weekly review says each thing once. */
class ReviewSaysOnceTest {
    private fun unclear(n: Int) = List(n) { BalanceUnclear("k$it", "Event $it", "Mon · 1 h", 60) }

    @Test
    fun balanceSaysItsUncountedEventsOnceOverTheirRows() {
        val v = BalanceView.EMPTY.copy(uncounted = "5 events not counted · no clear area", unclear = unclear(4), uncountedEvents = 5)
        assertEquals("5 events not counted · tap one to say where it goes", BalanceCountChoiceRules.foot(v))
        val one = v.copy(uncounted = "1 event not counted · no clear area", unclear = unclear(1), uncountedEvents = 1)
        assertEquals("1 event not counted · tap one to say where it goes", BalanceCountChoiceRules.foot(one))
        // No rows to tap: the plain line; nothing uncounted: nothing.
        assertEquals("2 events not counted · no clear area", BalanceCountChoiceRules.foot(v.copy(uncounted = "2 events not counted · no clear area", unclear = emptyList(), uncountedEvents = 2)))
        assertNull(BalanceCountChoiceRules.foot(BalanceView.EMPTY))
    }

    @Test
    fun theFastsTileDoesNotRepeatItsNumber() {
        assertEquals("All reached the goal", ReviewRules.fastsMet(2, 2))
        assertEquals("Reached the goal", ReviewRules.fastsMet(1, 1))
        assertEquals("None reached the goal", ReviewRules.fastsMet(3, 0))
        assertEquals("2 reached the goal", ReviewRules.fastsMet(3, 2))
    }

    @Test
    fun emptyWinsLeaveKeptForYourReviewsToTheAddRow() {
        assertFalse(WinRules.NONE_THIS_WEEK.contains("kept for your reviews"))
        assertTrue(WinRules.view(emptyList(), 0, 0, 600).addRow.line.contains("kept for your reviews"))
    }

    @Test
    fun reflectHasNoLabelOverItsTitle() {
        assertFalse(ReflectionRules.LABEL_OVER_TITLE)
        assertTrue(ReflectionRules.TITLE_THIS_WEEK.startsWith("Reflect"))
    }
}
