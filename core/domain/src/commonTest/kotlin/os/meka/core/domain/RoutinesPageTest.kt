package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: Routines has the shared page shape, its help behind the ⓘ. */
class RoutinesPageTest {
    private val rules = RoutinesPageRules

    @Test
    fun theInfoHoldsHelpOnlyForWhatThePageShows() {
        val blank = rules.info(yours = false, ideas = false, mac = false)
        assertEquals(2, blank.split("\n\n").size)
        assertTrue("+ Add makes your own" in blank)
        assertFalse("switch pauses" in blank)
        assertFalse("idea from your week" in blank)
        val all = rules.info(yours = true, ideas = true, mac = false)
        assertEquals(4, all.split("\n\n").size)
        assertTrue("switch pauses" in all)
        assertTrue("until you tap Save routine" in all)
    }

    @Test
    fun theRuleIsAlwaysThereAndLast() {
        for (yours in listOf(true, false)) for (ideas in listOf(true, false)) for (mac in listOf(true, false)) {
            assertTrue(rules.info(yours, ideas, mac).endsWith(RoutineRules.RULE_LINE))
        }
    }

    @Test
    fun theMacSaysClick() {
        val mac = rules.info(yours = true, ideas = true, mac = true)
        assertTrue("Click a routine" in mac)
        assertFalse("tap" in mac.lowercase())
    }

    @Test
    fun addStepsBackWhileARunWaits() {
        assertFalse(rules.quietAdd(0))
        assertTrue(rules.quietAdd(1))
    }
}
