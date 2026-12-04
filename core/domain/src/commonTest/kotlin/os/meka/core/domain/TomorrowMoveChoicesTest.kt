package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Walk-through 2026-12-01 A19: the Tomorrow sheet's Today · Day after · Edit chips are one Move › opening a sheet. */
class TomorrowMoveChoicesTest {
    @Test fun theSheetOffersTodayAndTheDayAfterEachSayingWhatItDoes() {
        val sheet = TomorrowMoveChoiceRules.sheet(" Gym before work ")
        assertEquals("Move “Gym before work”", sheet.title)
        assertEquals(listOf("Today", "Day after"), sheet.choices.map { it.label })
        assertEquals(listOf(TomorrowMoveChoiceRules.TODAY_LINE, TomorrowMoveChoiceRules.DAY_AFTER_LINE), sheet.choices.map { it.line })
        assertEquals(listOf(false, false), sheet.choices.map { it.lit })
        assertEquals("Day after, " + TomorrowMoveChoiceRules.DAY_AFTER_LINE, sheet.choices[1].spoken)
    }

    @Test fun theRowsMoveIsSpokenWithWhatItOpens() {
        assertEquals("Move Gym before work. Opens Today or Day after", TomorrowMoveChoiceRules.spoken("Gym before work"))
    }

    @Test fun aChoiceNamesItsDay() {
        assertEquals(true, TomorrowMoveChoiceRules.toToday(TaskMove.TODAY.name))
        assertEquals(false, TomorrowMoveChoiceRules.toToday(TaskMove.DAY_AFTER.name))
        assertNull(TomorrowMoveChoiceRules.toToday("SOMEDAY"))
    }
}
