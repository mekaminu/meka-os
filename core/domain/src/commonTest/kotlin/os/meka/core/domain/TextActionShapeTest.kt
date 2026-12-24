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
}
