package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: Your team has the shared page shape, its help behind the ⓘ and one gold thing. */
class TeamPageTest {
    private val rules = TeamPageRules

    @Test
    fun theInfoHoldsHelpOnlyForWhatThePageShows() {
        assertEquals(3, rules.info(waiting = false, mac = false).split("\n\n").size)
        assertFalse(TeamSimplerRules.WAITING in rules.info(waiting = false, mac = false))
        val busy = rules.info(waiting = true, mac = false)
        assertEquals(3, busy.split("\n\n").size)
        assertTrue("Tap a row to go to it" in busy)
    }

    @Test
    fun whatNoHelperDoesIsAlwaysThereAndLast() {
        for (waiting in listOf(true, false)) for (mac in listOf(true, false)) {
            val info = rules.info(waiting, mac)
            assertTrue(info.endsWith(rules.RULE))
            assertTrue(rules.TRADE in info)
            // Week 9 A12 (g17 12): five paragraphs became three short ones, a few lines in all.
            val words = LifePageRules.words(info)
            assertTrue(words <= LifePageRules.INFO_MAX_WORDS, "waiting=$waiting mac=$mac: the ⓘ has $words words")
        }
    }

    @Test
    fun theMacSaysClick() {
        val mac = rules.info(waiting = true, mac = true)
        assertTrue("Click a helper" in mac)
        assertFalse("tap " in mac.lowercase())
    }

    @Test
    fun theHelpNamesEveryHelperThatCanBePaused() {
        val line = rules.info(waiting = false, mac = false).split("\n\n").single { "paused" in it }
        TeamAgent.entries.forEach { assertEquals(it in TeamPauseRules.PAUSABLE, it.title in line, it.title) }
    }

    @Test
    fun aHelpersPageHasAtMostOneGoldThing() {
        for (paused in listOf(true, false)) for (waits in listOf(true, false)) {
            assertFalse(rules.reviewIsGold(waits) && rules.resumeIsGold(paused, waits))
        }
        assertTrue(rules.resumeIsGold(paused = true, waits = false))
        assertFalse(rules.resumeIsGold(paused = false, waits = false), "Pause for today never leads")
    }
}
