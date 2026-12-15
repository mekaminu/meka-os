package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: Obi on calls' one gold is Live conversation's switch while it's on. */
class ObiCallsGoldTest {
    @Test
    fun onlyLiveConversationsSwitchIsGold() {
        assertEquals(listOf(CallsSwitch.LIVE), CallsSwitch.entries.filter { ObiCallsGold.switchIsGold(it, on = true) })
        assertTrue(CallsSwitch.entries.none { ObiCallsGold.switchIsGold(it, on = false) })
        assertFalse(ObiCallsGold.anyGoldBesideLead())
    }

    /** The ⓘ says what the page is for and, in full, what is kept of a call. */
    @Test
    fun theHelpKeepsWhatHappensToRecordings() {
        assertTrue(CallsSettingsRules.HELP.startsWith("How Obi talks to callers and makes bookings."))
        assertTrue(CallsSettingsRules.HELP.endsWith(CallsSettingsRules.RECORDINGS_NOTE))
    }
}
