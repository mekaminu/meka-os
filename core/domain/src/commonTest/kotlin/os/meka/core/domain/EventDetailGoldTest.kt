package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Found and fixing, week 9, A15 (g07 10, the event detail half): Join is the event detail's one gold. */
class EventDetailGoldTest {
    @Test
    fun joinIsTheOneGold() {
        assertTrue(EventDetailGold.JOIN_IS_GOLD)
        assertFalse(EventDetailGold.anyGoldBesideJoin())
        assertEquals(1, EventDetailGold.goldCount(hasJoin = true))
        assertEquals(0, EventDetailGold.goldCount(hasJoin = false))
    }

    @Test
    fun closePillsLinksAndLinesAreInk() {
        assertFalse(EventDetailGold.CLOSE_IS_GOLD)
        assertFalse(EventDetailGold.ACTION_PILLS_ARE_GOLD)
        assertFalse(EventDetailGold.OPEN_LINKS_ARE_GOLD)
        assertFalse(EventDetailGold.STATUS_IS_GOLD)
        assertFalse(EventDetailGold.EDIT_NOTE_IS_GOLD)
        assertFalse(EventDetailGold.ALLOW_ON_TIME_IS_GOLD)
        assertFalse(EventDetailGold.CLASH_MINE_IS_GOLD)
    }

    @Test
    fun agreesWithItsSiblings() {
        // Close is every page's Close; a fixture's line is the Calendar's fixture line.
        assertEquals(PageCloseRules.CLOSE_IS_GOLD, EventDetailGold.CLOSE_IS_GOLD)
        assertEquals(CalendarGold.FIXTURE_LINE_IS_GOLD, EventDetailGold.FIXTURE_LINE_IS_GOLD)
    }
}
