package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: Goals has one gold thing, the import card's Add, else + New habit. */
class GoalsPageGoldTest {
    private fun offer(ok: Boolean) = StudyImportOffer(ok, "Line", "Data analytics", 1, 2, again = false, spoken = "Line")

    @Test
    fun exactlyOneOfTheTwoIsEverGold() {
        listOf(null, offer(true), offer(false)).forEach { o ->
            assertEquals(1, listOf(GoalsPageGold.importAddIsGold(o), GoalsPageGold.habitAddIsGold(o)).count { it })
        }
    }

    @Test
    fun aCourseThatCanBeReadTakesTheGold() {
        assertTrue(GoalsPageGold.importAddIsGold(offer(true)))
        assertTrue(GoalsPageGold.habitAddIsGold(null))
        assertTrue(GoalsPageGold.habitAddIsGold(offer(false)))
    }

    @Test
    fun nothingElseOnThePageIsGold() {
        assertFalse(
            GoalsPageGold.REFUSED_IS_GOLD || GoalsPageGold.ADD_ROW_IS_GOLD || GoalsPageGold.LINK_IS_GOLD ||
                GoalsPageGold.LINE_IS_GOLD || GoalsPageGold.RING_IS_GOLD,
        )
    }
}
