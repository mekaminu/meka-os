package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: the bedside clock's one gold line is its card's link, and none in quiet hours. */
class BedsideGoldTest {
    @Test
    fun onlyTheLinkIsGold() {
        assertFalse(BedsideGold.anyGoldBesideLink())
        assertTrue(BedsideGold.linkIsGold(BedsideOpens.BRIEF, dim = false))
        assertTrue(BedsideGold.linkIsGold(BedsideOpens.SHUTDOWN, dim = false))
    }

    @Test
    fun nothingIsGoldInQuietHoursOrWithNothingToOpen() {
        assertFalse(BedsideGold.linkIsGold(BedsideOpens.SHUTDOWN, dim = true))
        assertFalse(BedsideGold.linkIsGold(null, dim = false))
    }

    /** Week 9, A15 (g11 3): the bedside face's day is in ink, its clock brass; Today's header face keeps its brass day. */
    @Test
    fun theBedsideFacesDayIsInInk() {
        assertFalse(BedsideGold.FACE_DAY_IS_GOLD)
        assertFalse(BedsideGold.faceDayIsGold(bedside = true))
        assertTrue(BedsideGold.faceDayIsGold(bedside = false))
        assertTrue(TodayGold.CLOCK_IS_NOW_MARK)
    }

    /** Week 10, A9 (g12 1): the bedside face's clock is in ink too; the gold is the orb, and the link when it opens. */
    @Test
    fun theBedsideClockIsInInkSoTheOrbAndTheLinkAreTheGold() {
        assertFalse(BedsideGold.FACE_CLOCK_IS_GOLD)
        assertFalse(BedsideGold.faceClockIsGold(bedside = true))
        assertTrue(BedsideGold.faceClockIsGold(bedside = false))
        kotlin.test.assertEquals(2, BedsideGold.goldCount(BedsideOpens.BRIEF, dim = false))
        kotlin.test.assertEquals(2, BedsideGold.goldCount(BedsideOpens.SHUTDOWN, dim = false))
        kotlin.test.assertEquals(1, BedsideGold.goldCount(null, dim = false))
        kotlin.test.assertEquals(1, BedsideGold.goldCount(BedsideOpens.SHUTDOWN, dim = true))
    }
}
