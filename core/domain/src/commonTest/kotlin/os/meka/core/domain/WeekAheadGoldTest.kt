package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: Week ahead's one gold thing is Listen; a line that needs a look says why under it. */
class WeekAheadGoldTest {
    private fun line(text: String, mark: String?) = WeekAheadLine("x", WeekAheadKind.EVENT, "18:30", text, mark != null, text, mark)

    @Test
    fun onlyListenIsGold() {
        assertTrue(WeekAheadGold.LISTEN_IS_GOLD)
        assertFalse(WeekAheadGold.anyGoldBesideLead())
    }

    @Test
    fun theReasonIsItsOwnLine() {
        val swim = line("Swimming lesson · Oakfield Leisure Centre · Before you're home · about 18:50", "Before you're home · about 18:50")
        assertEquals("Swimming lesson · Oakfield Leisure Centre", swim.title)
        assertEquals("Before you're home · about 18:50", swim.markLine)
        val cancel = line("Gym membership · last day to cancel", "last day to cancel")
        assertEquals("Gym membership", cancel.title)
        assertEquals("Last day to cancel", cancel.markLine)
        val plain = line("Dentist · Oakfield Dental", null)
        assertEquals(plain.text, plain.title)
        assertNull(plain.markLine)
    }
}
