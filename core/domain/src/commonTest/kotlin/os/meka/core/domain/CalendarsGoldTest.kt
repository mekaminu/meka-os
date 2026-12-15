package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: Calendars' one gold is the first ended sign-in's Reconnect, else its add. */
class CalendarsGoldTest {
    /** The gold things for accounts whose sign-in has [ended] or not, down the page. */
    private fun gold(ended: List<Boolean>): List<String> = buildList {
        if (!CalendarsPageRules.emptyCardAdds(ended.size) && CalendarsGold.addIsGold(ended.count { it })) add("add")
        if (CalendarsPageRules.emptyCardAdds(ended.size)) add("connect")
        ended.forEachIndexed { i, e -> if (e && CalendarsGold.reconnectIsGold(ended.take(i).count { it })) add("reconnect $i") }
    }

    @Test
    fun oneGoldThingWhateverIsConnected() {
        assertEquals(listOf("connect"), gold(emptyList()))
        assertEquals(listOf("add"), gold(listOf(false)))
        assertEquals(listOf("add"), gold(listOf(false, false, false)))
        assertEquals(listOf("reconnect 1"), gold(listOf(false, true, false)))
        assertEquals(listOf("reconnect 0"), gold(listOf(true, false, true)))
    }

    @Test
    fun nothingElseIsGold() = assertFalse(CalendarsGold.anyGoldBesideLead())

    /** A + Add that has stepped back is an outline in ink, so the page really has one gold thing. */
    @Test
    fun aQuietAddIsInInk() {
        assertFalse(LifePageRules.QUIET_ADD_IS_GOLD)
        assertTrue(LifePageRules.addIsGold(blank = false))
    }
}
