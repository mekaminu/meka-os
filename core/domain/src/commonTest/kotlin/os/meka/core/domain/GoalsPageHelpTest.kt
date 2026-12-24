package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GoalsPageHelpTest {
    /** Week 9 A12 (g06 4): each line of help on Goals is one short line, and the goals paragraph is gone. */
    @Test
    fun goalsHelpIsShortLinesNotParagraphs() {
        for (line in listOf(GoalsPageHelp.NO_HABITS_LINE, GoalsPageHelp.GYM_LINE, GoalsPageHelp.BOOK_OFFER_LINE)) {
            assertTrue(LifePageRules.words(line) <= GoalsPageHelp.LINE_MAX_WORDS, line)
            assertTrue(line.endsWith("."), line)
            assertFalse(line.contains(". "), "one sentence: $line")
        }
        assertFalse(GoalsPageHelp.GOALS_EMPTY_HAS_LINE)
        // The goal sheet's note still says linking counts it, so dropping the page's paragraph loses nothing.
        assertTrue(GoalAddRules.goalSheet.note.contains("counts itself"))
        assertTrue(SessionRules.BOOK_OFFER_CAPTION == GoalsPageHelp.BOOK_OFFER_LINE)
    }
}
