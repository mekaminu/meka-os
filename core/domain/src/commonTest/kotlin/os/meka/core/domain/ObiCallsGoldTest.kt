package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Week 8 A15, then week 10 A9 (g15 7): Obi on calls' switches share one look when on, the strong ink; nothing is gold. */
class ObiCallsGoldTest {
    @Test
    fun everySwitchIsTheStrongInkWhenOn() {
        assertTrue(CallsSwitch.entries.none { ObiCallsGold.switchIsGold(it, on = true) })
        assertTrue(CallsSwitch.entries.none { ObiCallsGold.switchIsGold(it, on = false) })
        assertFalse(ObiCallsGold.LIVE_IS_GOLD)
        assertFalse(ObiCallsGold.anyGoldBesideLead())
        assertEquals(0, ObiCallsGold.goldCount(liveOn = true))
        assertEquals(0, ObiCallsGold.goldCount(liveOn = false))
    }

    /** The ⓘ says what the page is for and, in full, what is kept of a call. */
    @Test
    fun theHelpKeepsWhatHappensToRecordings() {
        assertTrue(CallsSettingsRules.HELP.startsWith("How Obi talks to callers and makes bookings."))
        assertTrue(CallsSettingsRules.HELP.endsWith(CallsSettingsRules.RECORDINGS_NOTE))
    }
}
