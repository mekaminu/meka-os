package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: Recovery key's help is behind the ⓘ and it keeps one gold thing at a time. */
class RecoveryKeyPageTest {
    private val page = RecoveryKeyPageRules
    private fun pane(state: String?, problem: String? = null) =
        RecoveryKeyRules.pane(state?.let { RecoveryKeyRules.Status(it, createdAtMs = 0, usedAtMs = 0) }, 0, LocalCalendar.UTC, problem)

    @Test
    fun makeIsGoldOnlyWhileNoKeyWorksAndItCanBePressed() {
        assertTrue(page.makeIsGold(pane(RecoveryKeyRules.Status.NONE), saved = false))
        assertTrue(page.makeIsGold(pane(RecoveryKeyRules.Status.USED), saved = false))
        assertFalse(page.makeIsGold(pane(RecoveryKeyRules.Status.READY), saved = false))
        assertFalse(page.makeIsGold(pane(null, RecoveryKeyRules.OFFLINE), saved = false))
        // Not connected, the one button is "Connect this device", gold (week 10 A3).
        assertTrue(page.makeIsGold(pane(null, RecoveryKeyRules.NOT_CONNECTED), saved = false))
        assertFalse(page.makeIsGold(pane(RecoveryKeyRules.Status.NONE), saved = true))
    }

    @Test
    fun onlyAUsedKeysLineWarns() {
        assertTrue(page.lineWarns(pane(RecoveryKeyRules.Status.USED), saved = false))
        assertFalse(page.lineWarns(pane(RecoveryKeyRules.Status.USED), saved = true))
        listOf(RecoveryKeyRules.Status.NONE, RecoveryKeyRules.Status.READY, null).forEach {
            assertFalse(page.lineWarns(pane(it), saved = false), "$it")
        }
        assertFalse(page.WARNING_IS_GOLD)
    }

    @Test
    fun saveIsGoldOnceAllThreeWordsAreTyped() {
        assertFalse(page.saveIsGold(listOf("", "", ""), busy = false))
        assertFalse(page.saveIsGold(listOf("act", "zoo", " "), busy = false))
        assertTrue(page.saveIsGold(listOf("act", "zoo", "art"), busy = false))
        assertFalse(page.saveIsGold(listOf("act", "zoo", "art"), busy = true))
        assertFalse(page.saveIsGold(emptyList(), busy = false))
    }

    @Test
    fun theHelpIsSaidOnceAndTheWarningStaysWithTheWords() {
        listOf("24 words", "away from both", "never keeps the words", "works once").forEach { assertTrue(it in page.INFO, it) }
        // What matters while writing is open over the words, not only behind the ⓘ.
        assertTrue("Don't photograph them" in page.WORDS_NOTE)
        assertTrue("in order" in page.WORDS_NOTE)
        assertFalse("photograph" in page.INFO)
        assertEquals(emptyList(), ScreenSenseRules.problems(listOf(page.INFO, page.WORDS_NOTE)))
    }

    @Test
    fun theWordFieldsAndWhyTheyDontMatchSitInOneCard() {
        // Week 9, A11 (g18 18): the three word fields are one card on the 8/16 rhythm.
        assertTrue(page.FIELDS_IN_CARD)
        assertEquals(16, page.FIELD_CARD_PAD_DP)
        assertEquals(8, page.FIELD_CARD_GAP_DP)
        val labels = listOf("Word 3", "Word 11", "Word 20")
        assertEquals(labels, page.fieldCardLines(labels, null))
        assertEquals(labels + RecoveryKeyRules.NOT_MATCHING, page.fieldCardLines(labels, RecoveryKeyRules.NOT_MATCHING))
    }

    @Test
    fun theWordsAreOnlyGoneOnceTheKeyIsSaved() {
        // Week 9, A2: the check step offers "Show the words again", so the ⓘ never says they can't be shown, full stop.
        assertEquals("Show the words again", page.BACK_TO_WORDS)
        assertTrue("once you've saved the key it can't show them to you again" in page.INFO)
        assertFalse(Regex("never (sees|keeps) the words, so it can't").containsMatchIn(page.INFO))
        val help = HelpIndex.ENTRIES.first { it.id == "recovery-key" }
        assertTrue(help.tips.any { "once you've saved the key" in it }, "${help.tips}")
    }
}
