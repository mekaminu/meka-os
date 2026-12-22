package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: Mail's help is one ⓘ, said once, and none of it stays on the page. */
class MailPageTest {
    private val now = 1_792_599_300_000L
    private val empty = MailAccountRules.view(emptyList(), now)
    private val connected = empty.copy(autopilot = MailAutopilotPanelRules.panel(MailAutopilotSetting(on = true, changedAtMs = null), paused = false))

    @Test
    fun theHelpSaysWhatItDoesThenTheAccountsThenChasesOnceTheyShow() {
        val before = MailPageRules.info(empty).split(LifePageRules.PARAGRAPH)
        assertEquals(listOf(MailAccountRules.HEADER, MailPageRules.ACCOUNTS_HELP), before)
        assertEquals(before, MailPageRules.info(null).split(LifePageRules.PARAGRAPH))
        assertEquals(before + FollowUpWaitsRules.HELP, MailPageRules.info(connected).split(LifePageRules.PARAGRAPH))
    }

    @Test
    fun itNamesWhatIsOnThePage() {
        empty.connects.forEach { assertTrue(it.label.removePrefix("Connect ") in MailPageRules.ACCOUNTS_HELP, it.label) }
        MailLabelChoiceRules.PURPOSES.forEach { assertTrue(it.label in MailPageRules.ACCOUNTS_HELP, it.label) }
        // Week 9, A7 (g02 9): Outlook is named only as a mail service to connect, never as what an account is for.
        assertTrue("Business or Outlook" !in MailPageRules.ACCOUNTS_HELP && "Personal, Business or Outlook" !in MailPageRules.ACCOUNTS_HELP)
    }

    @Test
    fun theLinesLeftOnThePageAreShort() {
        listOf(MailAccountRules.EMPTY, FollowUpWaitsRules.EMPTY_LINE).forEach {
            assertTrue(it.length <= 32, it)
            assertFalse(it.endsWith("."), it)
            assertFalse(it in MailPageRules.info(connected), it)
        }
    }
}
