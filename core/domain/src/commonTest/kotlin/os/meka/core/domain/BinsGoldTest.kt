package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: Bins keeps its help behind the ⓘ, and one gold thing at a time. */
class BinsGoldTest {
    private val own = BinsView.EMPTY
    private val council = own.copy(councilLine = "Council dates · read Mon 2 Nov · to Fri 5 Feb", helpLine = BinRules.COUNCIL_IN_USE)

    @Test
    fun addLeadsThePageAndOnlyTheCouncilsSheetHasSomethingThatLeads() {
        assertTrue(BinsGold.ADD_IS_GOLD)
        val rest = listOf(BinsGold.CLOSE_IS_GOLD, BinsGold.CHOICE_IS_GOLD, BinsGold.PICK_IS_GOLD, BinsGold.REMOVE_IS_GOLD, BinsGold.WARNING_IS_GOLD)
        assertEquals(0, rest.count { it })
        assertTrue(BinsGold.councilIsGold(own))
        assertFalse(BinsGold.councilIsGold(council))
        assertEquals("Use the council's dates", BinsPageRules.councilAction(own))
        assertEquals("Pick a newer calendar", BinsPageRules.councilAction(council))
        assertEquals(BinsPageRules.OWN_IN_USE, BinsPageRules.councilStatus(own))
        assertEquals(council.councilLine, BinsPageRules.councilStatus(council))
    }

    @Test
    fun theInfoHoldsWhatTheSheetsSaid() {
        val info = BinsPageRules.info(own)
        listOf("evening before", "add it again with the same name", "Christmas week", ".ics", "back to its usual day", "nothing is sent")
            .forEach { assertTrue(it in info, "the ⓘ doesn't say \"$it\"") }
        val used = BinsPageRules.info(council)
        assertTrue("follow your council's calendar" in used && "the days you typed" in used)
        assertEquals(emptyList(), ScreenSenseRules.problems(listOf(info, used)))
        // Said once.
        assertEquals(1, Regex("nothing is sent").findAll(used).count())
    }

    @Test
    fun everyParagraphKeepsItsLastWordsTogether() {
        // Car's ⓘ left "cleared." alone at the end of its second paragraph: only the very end of the text was held.
        val nb = LifeTileRules.GLUE
        val shown = LifePageRules.shown(CarPageRules.INFO)
        assertEquals(CarPageRules.INFO, shown.replace(nb, " "))
        shown.split(LifePageRules.PARAGRAPH).forEach { p -> assertTrue(nb in p.substringAfterLast(' '), p) }
        // One paragraph reads as before.
        assertEquals(LoneWordGlue.measured(BinsPageRules.INFO), LifePageRules.shown(BinsPageRules.INFO))
        // The parking timer's refusal (week 10 A8): no clock time of its own, so none already gone, and not the
        // field's example again.
        assertFalse(Regex("\\d[.:]\\d\\d|\\dpm").containsMatchIn(ParkingTimerRules.NOT_READ), ParkingTimerRules.NOT_READ)
        assertFalse(ParkingTimerRules.hint(17 * 60 + 15) in ParkingTimerRules.NOT_READ)
    }
}
