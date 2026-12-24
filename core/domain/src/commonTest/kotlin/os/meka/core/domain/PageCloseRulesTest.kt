package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** Found and fixing, week 9, A15: a page's Close is one ink everywhere, never gold. */
class PageCloseRulesTest {
    @Test
    fun closeIsNeverGold() {
        assertFalse(PageCloseRules.CLOSE_IS_GOLD)
        assertEquals("Close", PageCloseRules.LABEL)
    }

    @Test
    fun theSiblingPagesAgree() {
        // Pages that kept their own flag must say the same as the shared rule.
        val siblings = listOf(
            KidsGold.CLOSE_IS_GOLD, FactsGold.CLOSE_IS_GOLD, EmergencyGold.CLOSE_IS_GOLD, WorkPageGold.CLOSE_IS_GOLD,
            ProtectedPageRules.CLOSE_IS_GOLD, NotificationsPageRules.CLOSE_IS_GOLD, RecoveryKeyPageRules.CLOSE_IS_GOLD,
            TradingGold.CLOSE_IS_GOLD, MailPageGold.CLOSE_IS_GOLD, QueueGold.CLOSE_IS_GOLD, VoicePageRules.CLOSE_IS_GOLD,
        )
        siblings.forEachIndexed { i, gold -> assertEquals(PageCloseRules.CLOSE_IS_GOLD, gold, "sibling $i draws Close gold") }
    }

    @Test
    fun everyPageTheWalkThroughFoundIsListedOnce() {
        listOf("Settings", "About you", "Health", "Family", "Appointments", "Trips", "School", "Reading", "People",
            "Life admin", "Gifts").forEach { assertEquals(1, PageCloseRules.WAS_GOLD.count { p -> p == it }, it) }
    }
}
