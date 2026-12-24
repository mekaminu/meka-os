package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Week 9 A15 (g03 8): Ask Obi's money chat keeps one gold thing to tap. */
class MoneyChatGoldTest {
    private val goal = MoneyChatAction(MoneyChat.ACT_GOAL, "Make it a goal", 30000, 6)
    private val plan = MoneyChatAction(MoneyChat.ACT_PLAN, "Show the numbers")
    private fun turn(vararg a: MoneyChatAction) = MoneyChatTurn("q", "a", a.toList())

    @Test
    fun beforeAnyAnswerDoneIsTheOneGold() {
        assertTrue(MoneyChatGold.doneIsGold(emptyList()))
        assertEquals(1, MoneyChatGold.goldCount(emptyList()))
    }

    @Test
    fun theLatestAnswersFirstButtonIsTheOneGold() {
        val turns = listOf(turn(goal, plan), turn(goal, plan))
        assertFalse(MoneyChatGold.actionIsGold(turns, 0, 0), "an earlier answer's button isn't gold")
        assertTrue(MoneyChatGold.actionIsGold(turns, 1, 0))
        assertFalse(MoneyChatGold.actionIsGold(turns, 1, 1), "the answer's second button is ink")
        assertFalse(MoneyChatGold.doneIsGold(turns), "Done steps back while an answer offers a button")
        assertEquals(1, MoneyChatGold.goldCount(turns, refusedShown = true))
        // The Mac's shape-only form agrees.
        assertTrue(MoneyChatGold.actionIsGoldAt(1, 0, turnCount = 2, lastOffers = true))
        assertFalse(MoneyChatGold.actionIsGoldAt(0, 0, turnCount = 2, lastOffers = true))
        assertFalse(MoneyChatGold.actionIsGoldAt(1, 0, turnCount = 2, lastOffers = false))
        assertFalse(MoneyChatGold.doneIsGoldWhen(lastOffers = true))
        assertTrue(MoneyChatGold.doneIsGoldWhen(lastOffers = false))
    }

    @Test
    fun anAnswerWithNoButtonsGivesDoneBackItsGold() {
        val turns = listOf(turn(goal), turn())
        assertFalse(MoneyChatGold.actionIsGold(turns, 0, 0))
        assertTrue(MoneyChatGold.doneIsGold(turns))
        assertEquals(1, MoneyChatGold.goldCount(turns))
        assertFalse(MoneyChatGold.MIC_IS_GOLD)
        assertFalse(MoneyChatGold.REFUSED_IS_GOLD)
    }
}
