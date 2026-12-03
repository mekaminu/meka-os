package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WorkPageGoldTest {
    @Test
    fun workModeHasOneGoldButtonTheSwitch() {
        assertEquals("Stop work now", WorkPageGold.switchLabel(atWork = true))
        assertEquals("Start work now", WorkPageGold.switchLabel(atWork = false))
        assertTrue(WorkPageGold.gold(WorkPageGold.switchLabel(true)))
        assertTrue(WorkPageGold.gold(WorkPageGold.switchLabel(false)))
        listOf(WorkPageGold.BACK, WorkPageGold.SAME_AS_USUAL, WorkPageGold.SCREEN_CALLS, WorkPageGold.HOURS_ON, WorkPageGold.HOURS_OFF).forEach {
            assertFalse(WorkPageGold.gold(it), it)
        }
    }

    @Test
    fun letNavilifeScreenCallsIsOutlinedNotASecondFill() {
        assertTrue(WorkPageGold.outlined(WorkPageGold.SCREEN_CALLS))
        assertFalse(WorkPageGold.outlined(WorkPageGold.STOP))
        assertFalse(WorkPageGold.outlined(WorkPageGold.BACK))
    }

    @Test
    fun theLowerSectionsLinksAreInInk() {
        assertEquals(10, WorkPageGold.LOWER_LINKS.toSet().size)
        assertTrue("Open default apps" in WorkPageGold.LOWER_LINKS)
        WorkPageGold.LOWER_LINKS.forEach {
            assertFalse(WorkPageGold.gold(it), it)
            assertFalse(WorkPageGold.outlined(it), it)
        }
    }
}
