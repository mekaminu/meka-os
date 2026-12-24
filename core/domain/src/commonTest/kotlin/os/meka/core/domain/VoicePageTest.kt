package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: Obi's voice keeps one gold thing and its help behind the ⓘ or in Live's sheet. */
class VoicePageTest {
    private fun live(on: Boolean) =
        LiveTalkRules.view(on = on, voice = null, meterKnown = true, configured = true, level = "ok", spentPence = 40, capPence = 500)

    @Test
    fun theInfoHoldsWhatThePageSaidInSentences() {
        val fold = VoicePageRules.info(mac = false)
        listOf("One voice for Obi", "today's brief", "This phone's own voices", "on this phone only", "never what you said", "Speech Services by Google")
            .forEach { assertTrue(it in fold, it) }
        val mac = VoicePageRules.info(mac = true)
        listOf("One voice for Obi", "This Mac's own voices", "Spoken Content").forEach { assertTrue(it in mac, it) }
        assertFalse("phone" in mac)
        assertEquals(emptyList(), ScreenSenseRules.problems(listOf(fold, mac)))
    }

    /** Week 9 A12 (g15 3): the ⓘ ran to 13 lines and Live's sheet to seven; each is now a few. */
    @Test
    fun theHelpIsAFewLinesNotAPage() {
        listOf(false, true).forEach { mac ->
            val words = LifePageRules.words(VoicePageRules.info(mac))
            assertTrue(words <= LifePageRules.INFO_MAX_WORDS, "mac=$mac: the ⓘ has $words words")
        }
        val note = VoiceChoiceRules.liveSheet(false).note
        assertTrue(LifePageRules.words(note) <= LifePageRules.NOTE_MAX_WORDS, "Live's sheet note has ${LifePageRules.words(note)} words")
        // Still says what goes and what never does.
        listOf("your voice", "Google", "money only while it's unlocked", "never your life").forEach { assertTrue(it in note, it) }
        assertEquals(2, LifePageRules.words("▶\u00A0Sample → it"))
    }

    @Test
    fun livesCardSaysHowItStandsAndNotItsRowAgain() {
        val off = VoicePageRules.liveLines(live(false), mac = false)
        assertEquals("Obi answers as he does now", off.first())
        assertEquals(2, off.size) // and the month so far
        assertEquals(listOf(live(true).line), VoicePageRules.liveLines(live(true), mac = false))
    }

    @Test
    fun whatGoesToGoogleIsSaidWhereLiveIsTurnedOn() {
        val sheet = VoiceChoiceRules.liveSheet(false)
        assertTrue(LiveModeRules.SHARING in sheet.note)
        assertFalse("the line under the row" in sheet.note)
        // The Mac's menu has no room for a note, so its card says it, on and off.
        listOf(true, false).forEach { assertEquals(LiveModeRules.SHARING, VoicePageRules.liveLines(live(it), mac = true).last()) }
    }

    @Test
    fun onlyTheChosenVoicesDotIsGold() {
        assertTrue(VoicePageRules.CHOSEN_DOT_IS_GOLD)
        listOf(
            VoicePageRules.CLOSE_IS_GOLD, VoicePageRules.DEVICE_DOT_IS_GOLD, VoicePageRules.SAMPLE_IS_GOLD, VoicePageRules.MORE_IS_GOLD,
            VoicePageRules.SLIDERS_ARE_GOLD, VoicePageRules.CLEAR_IS_GOLD, VoicePageRules.WARNING_IS_GOLD,
        ).forEach { assertFalse(it) }
    }
}
