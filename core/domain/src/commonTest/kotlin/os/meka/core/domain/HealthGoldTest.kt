package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Found and fixing, week 10, A9 slice 6 (g16 1): Health keeps one gold fix, and its summary is never gold. */
class HealthGoldTest {
    private fun row(key: String, state: HealthState, label: String = "Fix") =
        HealthRow(key, key, "line", state, HealthFix.SYNC_NOW, label)

    private fun view(critical: Boolean, attention: Int) = HealthView(emptyList(), "", attention, critical, null, 0L)

    @Test
    fun aBrokenRowsFixLeadsElseTheFirst() {
        val rows = listOf(row("notifications", HealthState.WARN, "Turn on"), row("calendar:google:a", HealthState.BAD, "Reconnect"),
            row("battery", HealthState.WARN, "Allow"), row("messages", HealthState.WARN, "Allow"))
        assertEquals("calendar:google:a", HealthGold.leadFixKey(rows))
        assertEquals(1, HealthGold.goldCount(rows))
        assertFalse(HealthGold.fixIsGold(rows[0], rows))
        assertTrue(HealthGold.fixIsGold(rows[1], rows))
        val looks = rows.filter { it.state == HealthState.WARN }
        assertEquals("notifications", HealthGold.leadFixKey(looks))
        assertEquals(1, HealthGold.goldCount(looks))
        assertNull(HealthGold.leadFixKey(emptyList()))
        assertEquals(0, HealthGold.goldCount(emptyList()))
    }

    @Test
    fun theSummaryAndTodaysLineAreNeverGold() {
        assertFalse(HealthGold.SUMMARY_IS_GOLD)
        assertFalse(HealthGold.TODAY_LINE_IS_GOLD)
        assertFalse(HealthGold.TODAY_FIX_IS_GOLD)
        assertNull(HealthGold.summaryInk(view(critical = true, attention = 2)))
        assertEquals(TodayInk.ATTENTION, HealthGold.summaryInk(view(critical = false, attention = 2)))
        assertEquals(TodayInk.LIVE, HealthGold.summaryInk(view(critical = false, attention = 0)))
        assertFalse(TodayInkRules.isGold(HealthGold.summaryInk(view(critical = false, attention = 1))!!))
    }

    @Test
    fun todaysAllClearRingIsInk() {
        assertFalse(TodayGold.CLEAR_RING_IS_GOLD)
        assertFalse(TodayGold.anyGoldBesideLead())
    }
}
