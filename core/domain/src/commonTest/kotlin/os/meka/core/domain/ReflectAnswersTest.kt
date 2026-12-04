package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Walk-through 2026-12-01 A19: the reflect form is rows opening sheets, not three open boxes and chip rows. */
class ReflectAnswersTest {
    private val R = ReflectAnswerRules

    @Test
    fun rowSaysWhatIsWritten() {
        assertEquals("Not written · 4 ideas", R.value("", 4))
        assertEquals("Not written · 1 idea", R.value("  \n ", 1))
        assertEquals("Not written", R.value("", 0))
        assertEquals("Three runs", R.value("Three runs", 2))
        assertEquals("Shipped the relea…", R.value("Shipped the release notes a day early", 0))
        assertTrue(R.value("Shipped the release notes a day early", 0).length <= R.PREVIEW)
        assertEquals("2 lines", R.value("Ran the retro\n\nThree runs", 0))
    }

    @Test
    fun aScreenReaderHearsTheWholeAnswer() {
        val row = R.row(ReflectionRules.WENT_WELL, "Ran the retro\nThree runs", 3)
        assertEquals(ReflectionRules.WENT_WELL, row.title)
        assertEquals("What went well?, Ran the retro, Three runs. Opens a sheet to write it", row.spoken)
        assertEquals("What to drop?, Not written · 2 ideas. Opens a sheet to write it", R.row(ReflectionRules.DROP_PROMPT, "", 2).spoken)
    }

    @Test
    fun theSheetCarriesTheQuestionAndDone() {
        val s = R.sheet(ReflectionRules.MATTERS_THIS_WEEK)
        assertEquals(ReflectionRules.MATTERS_THIS_WEEK, s.title)
        assertEquals(R.HINT, s.hint)
        assertEquals(R.DONE, s.addLabel)
        assertTrue(R.canDone(""))
        assertFalse(R.canDone("x".repeat(ReflectionRules.MAX_FIELD + 1)))
    }

    @Test
    fun anIdeaShowsOnceItIsIn() {
        val idea = "Shipped the release notes a day early"
        assertEquals("+ $idea", R.ideaLabel("", idea))
        val text = ReflectionRules.withHint("", idea)
        assertTrue(R.added(text, idea))
        assertTrue(R.added("shipped the release notes a day early.", idea))
        assertEquals("✓ $idea", R.ideaLabel(text, idea))
        assertEquals("$idea, added", R.ideaSpoken(text, idea))
        assertEquals("Add $idea", R.ideaSpoken("", idea))
    }

    @Test
    fun keepWinsIsARowThatTurnsOver() {
        assertEquals(R.ON, R.keepWinsRow(true).value)
        assertEquals(R.OFF, R.keepWinsRow(false).value)
        assertEquals(ReviewPageGold.KEEP_WINS, R.keepWinsRow(true).title)
        assertTrue(R.keepWinsRow(true).spoken.endsWith("Tap to turn off"))
    }
}
