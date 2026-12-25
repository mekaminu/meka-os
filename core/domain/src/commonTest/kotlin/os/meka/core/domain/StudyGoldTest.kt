package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** Walk-through 2026-12-06 A15: a course page has one gold, the next session's button, else "Use … sessions". */
class StudyGoldTest {
    private val start = StudyWeekState.START
    private val on = StudyWeekState.ON
    private val done = StudyWeekState.DONE

    @Test
    fun theFirstSessionToStartIsTheGold() {
        assertEquals(1, StudyPageGold.sessionRow(listOf(done, start, start)))
        assertEquals(StudyPageGold.Gold.SESSION, StudyPageGold.gold(listOf(done, start, start), fitShown = true))
    }

    @Test
    fun aSessionOnNowIsTheGoldOverALaterStart() {
        assertEquals(2, StudyPageGold.sessionRow(listOf(null, start, on, start)))
        assertEquals(2, StudyPageGold.sessionRowNamed(listOf("", "START", "ON", "START")))
        assertEquals(StudyPageGold.Gold.FIT, StudyPageGold.goldNamed(listOf("DONE", ""), fitShown = true))
    }

    @Test
    fun withNoSessionToStartTheFitActionIsTheGoldElseNothing() {
        assertEquals(-1, StudyPageGold.sessionRow(listOf(done, null)))
        assertEquals(StudyPageGold.Gold.FIT, StudyPageGold.gold(listOf(done, null), fitShown = true))
        assertEquals(StudyPageGold.Gold.NONE, StudyPageGold.gold(emptyList(), fitShown = false))
    }

    @Test
    fun nothingElseOnThePageIsGold() {
        assertFalse(StudyPageGold.NEXT_IS_GOLD)
        assertFalse(StudyPageGold.BEHIND_IS_GOLD)
        assertFalse(StudyPageGold.PER_WEEK_IS_GOLD)
        assertFalse(StudyPageGold.NOTE_IS_GOLD)
        assertFalse(StudyPageGold.PILL_IS_GOLD)
        assertFalse(StudyPageGold.ADD_ROW_IS_GOLD)
        assertFalse(StudyPageGold.LINK_IS_GOLD)
    }

    @Test
    fun theCourseRingIsInkSoStartIsThePagesOneGold() {
        // Week 9 A15 (g08 6): the big ring swept gold beside the week card's gold Start.
        assertFalse(StudyPageGold.RING_IS_GOLD)
        assertEquals(1, StudyPageGold.goldCount(listOf(StudyWeekState.START, StudyWeekState.START), fitShown = true))
        assertEquals(1, StudyPageGold.goldCount(listOf(StudyWeekState.DONE), fitShown = true))
        assertEquals(0, StudyPageGold.goldCount(listOf(StudyWeekState.DONE, null), fitShown = false))
    }
}
