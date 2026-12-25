package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: Tomorrow in the shared page shape, + Add its one gold thing. */
class TomorrowPageTest {
    @Test fun addIsTheOnlyGold() {
        assertTrue(TomorrowPageRules.ADD_IS_GOLD)
        assertFalse(TomorrowPageRules.CLOSE_IS_GOLD || TomorrowPageRules.WARNING_IS_GOLD || TomorrowPageRules.PEEK_IS_GOLD)
        // Week 9 A15 (g10 6): the Undo bar's Undo is in ink beside + Add.
        assertFalse(TomorrowPageRules.UNDO_IS_GOLD)
    }

    @Test fun addWaitsForATask() {
        assertFalse(TomorrowPageRules.canAdd(""))
        assertFalse(TomorrowPageRules.canAdd("  "))
        assertFalse(TomorrowPageRules.canAdd("30m"), "a length alone is no task")
        assertTrue(TomorrowPageRules.canAdd("Book the MOT"))
        // The sheet's own example adds what it shows.
        val example = DayListRules.parse(TomorrowPageRules.addSheet.hint)!!
        assertEquals("Book the MOT", example.title)
        assertEquals(14 * 60, example.startMinute)
        assertEquals(30, example.minutes)
    }

    @Test fun theLineSaysWhatWasAdded() {
        assertEquals("Added “Book the MOT” · 30 min", TomorrowPageRules.addedLine("Book the MOT 14:00 30m"))
        assertNull(TomorrowPageRules.addedLine(" "))
    }

    @Test fun theInfoSaysHowOnEachDevice() {
        val fold = TomorrowPageRules.info(mac = false)
        val mac = TomorrowPageRules.info(mac = true)
        assertTrue("tap its name" in fold && "Swipe right" in fold)
        assertTrue("click its name" in mac && "tap " !in mac && "Swipe" !in mac)
        assertEquals(2, fold.split(LifePageRules.PARAGRAPH).size)
    }

    /** Week 9 A10 (g10 7): the open help card sits on the 16 dp group rhythm over the date, folded it adds nothing. */
    @Test fun theOpenHelpSitsAGroupGapOverTheDate() {
        assertEquals(16, TomorrowPageRules.PAGE_GAP_DP + TomorrowPageRules.HELP_EXTRA_DP)
        assertEquals(TomorrowPageRules.HELP_GAP_DP, TomorrowPageRules.PAGE_GAP_DP + TomorrowPageRules.helpExtraDp(infoOpen = true))
        assertEquals(0, TomorrowPageRules.helpExtraDp(infoOpen = false))
    }
}
