package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: Dinners keeps its help behind the ⓘ, and one gold thing at a time. */
class MealsGoldTest {
    @Test
    fun addLeadsThePageAndShoppingItsOwnSheet() {
        assertTrue(MealsGold.ADD_IS_GOLD && MealsGold.SHOP_IS_GOLD)
        val rest = listOf(
            MealsGold.CLOSE_IS_GOLD, MealsGold.CHOICE_IS_GOLD, MealsGold.UNDO_IS_GOLD,
            MealsGold.REMOVE_IS_GOLD, MealsGold.WARNING_IS_GOLD,
        )
        assertEquals(0, rest.count { it })
    }

    @Test
    fun theInfoHoldsWhatTheFootSaid() {
        listOf("typed once", "in one tap", "your partner", "family page", "can add favourites", "shopping list you share", "nothing else is sent")
            .forEach { assertTrue(it in MealsPageRules.INFO.lowercase(), "the ⓘ doesn't say \"$it\"") }
        assertEquals(emptyList(), ScreenSenseRules.problems(listOf(MealsPageRules.INFO)))
    }

    /** What the by-hand check types to be turned away: no name before the colon. */
    @Test
    fun aLineWithNoNameIsTurnedAway() {
        assertNull(MealRules.read(": mince, beans"))
    }
}
