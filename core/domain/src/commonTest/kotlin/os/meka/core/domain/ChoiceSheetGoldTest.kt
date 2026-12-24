package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: a choice sheet has one gold thing at most. */
class ChoiceSheetGoldTest {
    private fun sheet(vararg lit: Boolean) =
        NotifyChoiceSheet("Title", "Note", lit.mapIndexed { i, on -> NotifyChoice("$i", "Choice $i", "What it does", on, "Choice $i") })

    private fun gold(s: NotifyChoiceSheet, several: Boolean): List<String> =
        s.choices.filter { ChoiceSheetGold.dotIsGold(s, it, several) }.map { it.name } +
            listOfNotNull("button".takeIf { ChoiceSheetGold.buttonIsGold(several) })

    @Test
    fun theChosenDotIsTheOneGoldThing() {
        assertEquals(listOf("1"), gold(sheet(false, true, false), several = false))
        assertEquals(listOf(CallChoiceRules.ON), gold(NotifyQuietChoiceRules.quietSheet(true, true), several = false))
    }

    @Test
    fun whereSeveralMayBeTickedOnlyDoneIsGold() {
        assertEquals(listOf("button"), gold(sheet(true, true, false), several = true))
        assertEquals(listOf("button"), gold(sheet(false, false), several = true))
    }

    @Test
    fun nothingChosenLeavesNothingGold() {
        assertEquals(emptyList(), gold(sheet(false, false), several = false))
        assertFalse(ChoiceSheetGold.NAME_IS_GOLD || ChoiceSheetGold.STEPS_ARE_GOLD)
    }

    @Test
    fun theWayOutIsPinnedAndAnUnchosenChoiceIsARing() {
        // Week 9, A14: Close or Done outside the choices' scroll; an unchosen choice an open ring that shows.
        assertTrue(ChoiceSheetGold.BUTTON_PINNED && ChoiceSheetGold.UNCHOSEN_IS_RING)
        assertTrue(ChoiceSheetGold.RING_DP in 1..3 && ChoiceSheetGold.MARK_DP >= 12, "a ring too faint or a mark too small to read")
    }
}
