package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: Emergency card keeps its help behind the ⓘ, and + Add its one gold thing. */
class EmergencyGoldTest {
    @Test
    fun onlyAddIsGold() {
        assertTrue(EmergencyGold.ADD_IS_GOLD)
        val rest = listOf(EmergencyGold.CLOSE_IS_GOLD, EmergencyGold.CHOICE_IS_GOLD, EmergencyGold.REMOVE_IS_GOLD, EmergencyGold.WARNING_IS_GOLD)
        assertEquals(0, rest.count { it })
    }

    @Test
    fun theInfoHoldsWhatTheFootSaid() {
        listOf("your partner", "family page", "can't change it", "who to call", "turned away", "where they're kept instead")
            .forEach { assertTrue(it in EmergencyPageRules.INFO, "the ⓘ doesn't say \"$it\"") }
        assertEquals(emptyList(), ScreenSenseRules.problems(listOf(EmergencyPageRules.INFO)))
    }
}
