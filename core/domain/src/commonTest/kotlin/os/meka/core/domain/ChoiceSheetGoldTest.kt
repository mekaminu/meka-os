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

    @Test
    fun anAddIsAButtonNotOneOfTheRadiosChoices() {
        // Week 9, A14 (g06 8): a "+ " choice (Habits' + New list) adds rather than picks: no mark, never gold.
        val s = NotifyChoiceSheet("Show on Habits", "Note", listOf(
            NotifyChoice("All", "All lists", "Every habit", true, "All lists"),
            NotifyChoice(HabitShowChoiceRules.NEW_LIST, HabitShowChoiceRules.NEW_LIST_LABEL, "Name a list", false, "New list"),
        ))
        assertEquals(listOf(true, false), s.choices.map { ChoiceSheetGold.hasMark(it) })
        assertTrue(ChoiceSheetGold.isAdd(s.choices.last()))
        assertFalse(ChoiceSheetGold.dotIsGold(s, s.choices.last(), several = false))
        assertTrue(sheet(true, false).choices.all { ChoiceSheetGold.hasMark(it) }, "an ordinary choice lost its mark")
    }
}
