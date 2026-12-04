package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Walk-through 2026-12-01 A19: Study's lesson panel and selection bar are rows opening sheets, not chip rows and a field. */
class StudyLessonChoicesTest {
    private val today = CivilDate.toEpochDay(2026, 10, 21) // a Wednesday

    @Test
    fun planRowSaysWhereTheLessonIs() {
        assertEquals("Not planned", StudyLessonChoiceRules.planRow(null, today).value)
        assertEquals("Tomorrow", StudyLessonChoiceRules.planRow(today + 1, today).value)
        // A day gone by reads as where it rolled to.
        assertEquals("Today", StudyLessonChoiceRules.planRow(today - 2, today).value)
        assertEquals("Plan for, Tomorrow. Opens the choices", StudyLessonChoiceRules.planRow(today + 1, today).spoken)
    }

    @Test
    fun planSheetSaysWhatEachDayDoes() {
        val s = StudyLessonChoiceRules.planSheet("Pivot tables", today + 1, today)
        assertEquals("Plan “Pivot tables” for", s.title)
        val byKey = s.choices.associateBy { it.name }
        assertEquals("Shows on Today now", byKey[today.toString()]!!.line)
        assertTrue(byKey[(today + 1).toString()]!!.lit)
        assertEquals(StudyLessonChoiceRules.TOMORROW_LINE, byKey[(today + 1).toString()]!!.line)
        assertEquals("Shows on Today on Friday 23 October", byKey[(today + 2).toString()]!!.line)
        assertEquals(StudyLessonChoiceRules.PICK_LINE, byKey[StudyRules.PICK_KEY]!!.line)
        assertEquals(StudyLessonChoiceRules.NOT_PLANNED_LINE, byKey[StudyRules.NOT_PLANNED_KEY]!!.line)
        assertEquals(StudyLessonChoiceRules.SELECT_KEY, s.choices.last().name)
        assertEquals(1, s.choices.count { it.lit })
        // Not planned is offered only once it is planned.
        assertFalse(StudyLessonChoiceRules.planSheet("Pivot tables", null, today).choices.any { it.name == StudyRules.NOT_PLANNED_KEY })
    }

    @Test
    fun selectionBarIsOneRowAndItsSheetHasNoSeveral() {
        assertEquals("Pick lessons first", StudyLessonChoiceRules.selectRow(0).value)
        assertEquals("Choose a day", StudyLessonChoiceRules.selectRow(3).value)
        val s = StudyLessonChoiceRules.selectSheet(3, today)
        assertEquals("Plan 3 lessons for", s.title)
        assertEquals("Plan 1 lesson for", StudyLessonChoiceRules.selectSheet(1, today).title)
        assertFalse(s.choices.any { it.name == StudyLessonChoiceRules.SELECT_KEY })
        assertTrue(s.choices.any { it.name == StudyRules.NOT_PLANNED_KEY })
        assertTrue(s.choices.none { it.lit })
    }

    @Test
    fun moduleSheetLightsItsOwnAndRenameNeedsANewName() {
        val s = StudyLessonChoiceRules.moduleSheet("Pivot tables", listOf("1 · Basics", "2 · Core skills"), "2 · Core skills")
        assertEquals(listOf(false, true), s.choices.map { it.lit })
        assertEquals(StudyLessonChoiceRules.MODULE_MOVE, s.choices[0].line)
        assertEquals("2 · Core skills", StudyLessonChoiceRules.moduleRow("2 · Core skills").value)
        assertEquals("Rename lesson", StudyLessonChoiceRules.renameSheet("Pivot tables").title)
        assertEquals("Rename module", StudyLessonChoiceRules.renameSheet("Basics", module = true).title)
        assertFalse(StudyLessonChoiceRules.canRename("Pivot tables", " Pivot tables "))
        assertFalse(StudyLessonChoiceRules.canRename("Pivot tables", "  "))
        assertTrue(StudyLessonChoiceRules.canRename("Pivot tables", "Pivot tables 2"))
    }
}
