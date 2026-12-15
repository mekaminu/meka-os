package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: Speaking up's one gold is Mute's button, the only button on the page. */
class SpeakUpGoldTest {
    private val cal = LocalCalendar.fixedOffset(0)

    @Test
    fun thePageKeepsGoldToMute() {
        assertTrue(SpeakUpGold.MUTE_IS_GOLD)
        assertFalse(SpeakUpGold.anyGoldBesideLead())
    }

    @Test
    fun muteIsTheOnlyButtonMutedOrNot() {
        val now = cal.toEpochMs(20_000, 7 * 60)
        listOf(SpeakUpSettings(), SpeakUpSettings(mutedUntilMs = now + SpeakUpRules.MUTE_MS)).forEach { s ->
            val buttons = SpeakUpRules.view(s, 0, now, cal).sections.filter { !SpeakUpChoiceRules.isChoice(it) && it.action != null }
            assertEquals(listOf(SpeakUpRules.MUTE_LABEL), buttons.map { it.label })
        }
    }
}
