package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Walk-through 2026-12-06 A15: Mail keeps one gold, its lead. */
class MailPageGoldTest {
    private fun row(email: String, reconnect: Boolean = false, approve: Boolean = false) = MailAccountRow(
        provider = "google", email = email, label = MailLabel.PERSONAL, title = "Personal · Gmail", line = "Connected",
        needsReconnect = reconnect, labels = listOf(MailLabel.PERSONAL),
        backlog = if (approve) MailBacklogRow("Clean-up", "Archive 3", null, "Nothing moves", ready = true, approveId = "b-$email") else null,
    )

    private val gmail = MailConnect("google", "Connect Gmail", "", gold = true)
    private val outlook = MailConnect("microsoft", "Connect Outlook", "")

    private fun view(vararg rows: MailAccountRow, connects: List<MailConnect> = listOf(gmail.copy(gold = false), outlook)) =
        MailAccountsView("Mail", rows.toList(), if (rows.isEmpty()) "Nothing connected" else null, connects, null)

    @Test
    fun nothingBesideTheLeadIsGold() {
        assertFalse(MailPageGold.anyGoldBesideLead())
    }

    @Test
    fun nothingConnectedLeadsWithTheFirstConnect() {
        val v = view(connects = listOf(gmail, outlook))
        assertEquals(MailPageGold.CONNECT, MailPageGold.leadKind(v))
        assertTrue(MailPageGold.connectIsGold(v, gmail))
        assertFalse(MailPageGold.connectIsGold(v, outlook))
        assertEquals(1, MailPageGold.goldCount(v))
    }

    @Test
    fun theFirstEndedSignInLeadsOverAnApprove() {
        val v = view(row("a", approve = true), row("b", reconnect = true), row("c", reconnect = true))
        assertEquals(MailPageGold.RECONNECT, MailPageGold.leadKind(v))
        assertEquals(1, MailPageGold.leadRow(v))
        assertTrue(MailPageGold.reconnectIsGold(v, 1))
        assertFalse(MailPageGold.reconnectIsGold(v, 2))
        assertFalse(MailPageGold.approveIsGold(v, 0))
        assertFalse(MailPageGold.connectIsGold(v, gmail))
    }

    @Test
    fun anApproveLeadsWhenEverySignInIsFine() {
        val v = view(row("a"), row("b", approve = true))
        assertEquals(MailPageGold.APPROVE, MailPageGold.leadKind(v))
        assertTrue(MailPageGold.approveIsGold(v, 1))
        assertFalse(MailPageGold.approveIsGold(v, 0))
    }

    @Test
    fun aCalmPageHasNoGold() {
        val v = view(row("a"), row("b"))
        assertEquals(MailPageGold.NONE, MailPageGold.leadKind(v))
        assertEquals(-1, MailPageGold.leadRow(v))
        assertEquals(0, MailPageGold.goldCount(v))
    }

    /** Week 9, A7 (g02 5): offline, the page is one card whose Try again is its one gold; the line names no button. */
    @Test
    fun offlineIsOneCardWithTryAgainItsOneGold() {
        assertTrue(MailPageGold.TRY_AGAIN_IS_GOLD)
        assertFalse(MailPageGold.anyGoldBesideLead())
        assertEquals("Try again", MailAccountRules.TRY_AGAIN)
        assertFalse(MailAccountRules.OFFLINE_CARD.contains("try again", ignoreCase = true))
        assertTrue(MailAccountRules.OFFLINE_CARD.contains("still connected"))
    }
}
