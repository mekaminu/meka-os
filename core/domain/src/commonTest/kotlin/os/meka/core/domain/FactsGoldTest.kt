package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: What Navilife knows keeps its help behind the ⓘ, and one gold thing on the page and in a sheet. */
class FactsGoldTest {
    @Test
    fun onlyAddIsGoldOnThePageAndCopyInAFact() {
        assertTrue(FactsGold.ADD_IS_GOLD && FactsGold.COPY_IS_GOLD)
        val sheet = listOf(FactsGold.CLOSE_IS_GOLD, FactsGold.COPY_IS_GOLD, FactsGold.KEPT_IS_GOLD, FactsGold.OTHER_ACTION_IS_GOLD, FactsGold.WARNING_IS_GOLD)
        assertEquals(1, sheet.count { it })
        assertFalse(FactsGold.CHOICE_IS_GOLD)
    }

    @Test
    fun theInfoHoldsWhatTheFootSaid() {
        listOf("Obi answers from them", "only when a question needs it", "never one kept from the AI", "your own Navilife data only", "turned away", "where they are instead")
            .forEach { assertTrue(it in FactsPageRules.INFO, "the ⓘ doesn't say \"$it\"") }
        assertEquals(emptyList(), ScreenSenseRules.problems(listOf(FactsPageRules.INFO)))
    }
}
