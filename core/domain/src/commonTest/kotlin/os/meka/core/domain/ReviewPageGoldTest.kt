package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Walk-through 2026-12-01 A16: Review has one gold button at a time. */
class ReviewPageGoldTest {
    private val actions = listOf(ReviewPageGold.SAVE, ReviewRules.DONE_REVIEWING) + ReviewPageGold.INK

    @Test
    fun whileReflectingSaveIsTheOneGoldAndDoneReviewingIsOutlined() {
        assertEquals(listOf(ReviewPageGold.SAVE), actions.filter { ReviewPageGold.gold(it, reflecting = true) })
        assertTrue(ReviewPageGold.outlined(ReviewRules.DONE_REVIEWING, reflecting = true))
        assertFalse(ReviewPageGold.outlined(ReviewPageGold.SAVE, reflecting = true))
    }

    @Test
    fun otherwiseDoneReviewingIsTheOneGoldAndNothingIsOutlined() {
        assertEquals(listOf(ReviewRules.DONE_REVIEWING), actions.filter { ReviewPageGold.gold(it, reflecting = false) })
        assertTrue(actions.none { ReviewPageGold.outlined(it, reflecting = false) })
    }

    @Test
    fun keepInWinsAndTheLinksAreInTheInk() {
        assertTrue(ReviewPageGold.KEEP_WINS in ReviewPageGold.INK)
        for (r in listOf(true, false)) ReviewPageGold.INK.forEach {
            assertFalse(ReviewPageGold.gold(it, r), it)
            assertFalse(ReviewPageGold.outlined(it, r), it)
        }
    }

    /** Walk-through 2026-12-06 A15: the add row, Undo, the open dates and Obi's asking lines sit beside the one gold. */
    @Test
    fun onlyTheFinishButtonIsGold() {
        assertTrue(ReviewPageGold.UNDO in ReviewPageGold.INK)
        assertFalse(ReviewPageGold.ADD_WIN_IS_GOLD)
        assertFalse(ReviewPageGold.UNDO_IS_GOLD)
        assertFalse(ReviewPageGold.OPEN_DATE_IS_GOLD)
        assertFalse(ReviewPageGold.ASKING_IS_GOLD)
    }

    /** Week 8, A15: a met target or habit, a goal's bar and a warning are in ink; the check is gold only without Save. */
    @Test
    fun theWeeksFiguresArentGold() {
        assertFalse(ReviewPageGold.MET_IS_GOLD)
        assertFalse(ReviewPageGold.WARNING_IS_GOLD)
        for (r in listOf(true, false)) assertTrue(ReviewPageGold.checkIsGold(r) != ReviewPageGold.gold(ReviewPageGold.SAVE, r))
    }

    /** Week 10, A9: while Save is gold, "Done reviewing"'s outline is the strong ink, not a second gold. */
    @Test
    fun theQuietDoneReviewingIsntGold() {
        assertTrue(ReviewPageGold.outlined(ReviewRules.DONE_REVIEWING, reflecting = true))
        assertFalse(ReviewPageGold.OUTLINE_IS_GOLD)
    }
}
