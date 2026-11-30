package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class DurationLabelTest {
    /** Walk-through 2026-11-22 (g4a 18): the Day list, Study and the Calendar each wrote a length their own way. */
    @Test
    fun everyLengthReadsTheSameWay() {
        assertEquals("15 min", DurationLabel.of(15))
        assertEquals("1 h", DurationLabel.of(60))
        assertEquals("1 h 30", DurationLabel.of(90))
        assertEquals("1 h 05", DurationLabel.of(65))
        assertEquals("0 min", DurationLabel.of(-5))
    }

    @Test
    fun theDayListStudyAndTheCalendarAgree() {
        val ninety = DurationLabel.of(90)
        assertEquals(ninety, TaskEstimateRules.label(90))
        assertEquals(ninety, StudyRules.minsLabel(90))
        assertEquals(ninety, BoardPlannerRules.hours(90))
        assertEquals(ninety, CalendarWeekRules.hoursLabel(90))
        assertEquals("40 min", StudyRules.minsLabel(40))
        assertEquals("40 min", TaskEstimateRules.label(40))
    }

    @Test
    fun screenReadersHearLengthsInWords() {
        assertEquals("1 hour 30 minutes planned, 15 minutes free", DurationLabel.spokenIn("1 h 30 planned, 15 min free"))
        assertEquals("4 hours 5 minutes, 3 hours", DurationLabel.spokenIn("4 h 05, 3 h"))
        assertEquals("3 hours planned, 12 hours free, 1 task without a time", BoardCapacity(180, 720, 1).spoken)
    }
}
