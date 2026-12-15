package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Walk-through 2026-12-06 A15: Routines keeps one gold per screen. */
class RoutinesGoldTest {
    @Test
    fun onlyTheLeadIsGold() {
        assertFalse(RoutinesGold.anyGoldBesideLead())
        assertTrue(RoutinesGold.CARRY_ON_IS_GOLD)
        assertTrue(RoutinesGold.RUN_NOW_IS_GOLD)
    }

    @Test
    fun newLeadsOnlyWhileNothingRuns() {
        assertTrue(RoutinesGold.leadIsNew(0))
        assertFalse(RoutinesGold.leadIsNew(1))
        assertFalse(RoutinesGold.leadIsNew(2))
    }

    /** Week 8, A15: New routine leads with the mic until what he said can be saved, then with Save. */
    @Test
    fun newRoutineLeadsWithTheMicUntilItCanBeSaved() {
        fun saveLeads(text: String, listening: Boolean = false) = RoutinesGold.saveLeads(RoutineSentence.draft(text).canSave, listening)
        assertFalse(saveLeads(""))
        assertFalse(saveLeads("plan next week")) // no day or time yet
        assertTrue(saveLeads(RoutineSentence.HINT))
        assertFalse(saveLeads(RoutineSentence.HINT, listening = true)) // still speaking
    }
}
