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
}
