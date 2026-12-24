package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Walk-through 2026-12-20 A14 (g01 10): Needs you's "To a day…" and "Not today" are pills, not bare words. */
class TextActionShapeTest {
    @Test
    fun toADayAndNotTodayArePills() {
        assertTrue(TextActionShape.isPill(BoardFeedRules.TO_DAY))
        assertTrue(TextActionShape.isPill(MailMomentRules.NOT_TODAY))
        assertEquals("To a day…", BoardFeedRules.TO_DAY)
        assertEquals("Not today", MailMomentRules.NOT_TODAY)
    }

    @Test
    fun otherWordsAreLeftAloneAndNoPillIsGold() {
        assertFalse(TextActionShape.isPill("Start"))
        assertFalse(TextActionShape.PILL_IS_GOLD)
        // The stack's To a day… was already out of gold (week 7 A15); the pill keeps it so.
        assertFalse(NeedsYouDecideGold.TO_DAY_IS_GOLD)
    }

    @Test
    fun theChecklistsAndTeamsBareWordsArePillsToo() {
        // Walk-through 2026-12-20 A14 (g17 14).
        assertTrue(TextActionShape.isPill(ShopModeRules.OPEN))
        assertTrue(TextActionShape.isPill(ChecklistRules.UNTICK_ALL))
        assertTrue(TextActionShape.isPill(TeamSimplerRules.WHOLE_DAY))
        assertEquals("Shop mode", ShopModeRules.OPEN)
        assertEquals("Untick all", ChecklistRules.UNTICK_ALL)
        assertEquals("Whole day", TeamSimplerRules.WHOLE_DAY)
        // The task sheet's links stay out of gold; its lead is the foot's Done.
        assertFalse(TaskSheetGold.LINK_IS_GOLD)
    }

    @Test
    fun aButtonThatThrowsSomethingAwayIsRed() {
        // Walk-through 2026-12-20 A14 (g08 10, g15 11).
        assertTrue(TextActionShape.isDestructive(StudyRules.DELETE))
        assertTrue(TextActionShape.isDestructive(StudyRules.DELETE_MODULE))
        assertTrue(TextActionShape.isDestructive(CompanionMemoryRules.FORGET_ALL))
        assertFalse(TextActionShape.isDestructive(StudyRules.MARK_DONE))
        assertFalse(TextActionShape.isDestructive(StudyRules.DONE))
        assertEquals("Forget all", CompanionMemoryRules.FORGET_ALL)
    }
}
