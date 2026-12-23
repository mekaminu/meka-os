package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Found and fixing week 9, A11 slice 5 (g09 5): the open Fold's Anytime tasks are one card, and lengths read in hours. */
class TodayAnytimeCardTest {
    @Test
    fun onTheOpenFoldTheTasksAndTheAddLineAreOneCard() {
        assertTrue(TodayBesideRules.anytimeInCard(split = true))
        assertFalse(TodayBesideRules.anytimeInCard(split = false))
        assertEquals(4, TodayBesideRules.anytimeCardCount(3))
        // Three tasks: the first rounds the top, the add line (row 3) the bottom, so no task row does.
        assertEquals(listOf(CardEdge.FIRST, CardEdge.MIDDLE, CardEdge.MIDDLE), (0 until 3).map { TodayBesideRules.anytimeEdge(it, 3) })
        assertEquals(CardEdge.FIRST, TodayBesideRules.anytimeEdge(0, 1))
    }

    @Test
    fun aLengthFromAnHourReadsInHours() {
        assertEquals(listOf("15 min", "45 min", "1 h", "1 h 30", "2 h", "2 h 05"),
            listOf(15, 45, 60, 90, 120, 125).map(TaskLengthRules::label))
    }
}
