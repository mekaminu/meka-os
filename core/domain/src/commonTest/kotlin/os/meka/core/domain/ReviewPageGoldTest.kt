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
}
