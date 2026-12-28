package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class MoneyTabGoldTest {
    @Test
    fun theChosenTabIsTheStrongInkNotGold() {
        assertFalse(MoneyTabGold.TAB_IS_GOLD)
        assertEquals(PageInk.STRONG, MoneyTabGold.tabInk(chosen = true))
        assertEquals(PageInk.QUIET, MoneyTabGold.tabInk(chosen = false))
        MoneyTabs.ALL.forEach { assertEquals(1, MoneyTabGold.strongTabs(it), "${it.label} chosen") }
    }

    @Test
    fun theChatsQuestionIsNotGoldSoTheChatKeepsOneGoldThing() {
        assertFalse(MoneyTabGold.QUESTION_IS_GOLD)
        assertEquals(0, MoneyTabGold.goldBesideLead())
        // Before any answer, Done is the chat's one gold thing; the question adds none.
        assertEquals(1, MoneyChatGold.goldCount(emptyList()) + MoneyTabGold.goldBesideLead())
    }
}
