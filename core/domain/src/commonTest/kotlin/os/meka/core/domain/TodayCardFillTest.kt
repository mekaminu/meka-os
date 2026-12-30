package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class TodayCardFillTest {
    @Test
    fun lightTodayHasOneCardFill() {
        // Week 9 A15 (g09 11): the tiles, the fasting card, Up next and This evening are one white in Light.
        assertEquals(1, TodayCardFill.allFills(dark = false))
        TodayCard.entries.forEach { assertEquals(CardFill.SURFACE, TodayCardFill.fill(it, dark = false), it.name) }
    }

    @Test
    fun darkKeepsUpNextRaised() {
        assertEquals(CardFill.RAISED, TodayCardFill.fill(TodayCard.UP_NEXT, dark = true))
        assertEquals(CardFill.RAISED, TodayCardFill.fill(TodayCard.EVENING, dark = true))
        // Goals with habits, step 5: the Habits card under Up next steps up as Up next does.
        assertEquals(CardFill.RAISED, TodayCardFill.fill(TodayCard.HABITS, dark = true))
        assertEquals(CardFill.SURFACE, TodayCardFill.fill(TodayCard.TILE, dark = true))
        assertEquals(CardFill.SURFACE, TodayCardFill.fill(TodayCard.FASTING, dark = true))
    }

    @Test
    fun theCoverShotsCardsAreOneFillInLight() {
        val shot = listOf(TodayCard.TILE, TodayCard.HABIT_CHIP, TodayCard.FASTING, TodayCard.UP_NEXT, TodayCard.EVENING)
        assertEquals(1, TodayCardFill.fills(shot, dark = false))
        assertEquals(2, TodayCardFill.fills(shot, dark = true))
    }
}
