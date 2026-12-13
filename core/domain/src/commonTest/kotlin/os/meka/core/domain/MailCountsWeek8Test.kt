package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/**
 * Found and fixing week 8, A4 (walk-through 2026-12-13): Mail's counts agree. The account card's "need you" leaves the
 * possible scam out as Needs you and Life audit do (g7a 1); the Mail chip reads the header's mail (g1b 1); the third
 * card is "Outlook", not "Outlook · Outlook" (g7a 2); a failing check or an ended sign-in isn't said twice or
 * contradicted by Autopilot's line (g7a 3).
 */
class MailCountsWeek8Test {
    private val now = 20_000L * 86_400_000L + 12 * 3_600_000L
    private val scam = "⚠ Possible scam · sent from mail-x.example, not paypal.example"

    private fun item(id: String, account: String = "Personal", warning: String = "", at: Long = now - 3_600_000L) =
        assertNotNull(MailNeedsRules.read(id, MailNeedsRules.serverFields(account, "PayPal", "x@mail-x.example", "Your account has been limited", null, at, 1, warning = warning)))

    @Test
    fun theCardsNeedYouLeavesItsPossibleScamOutAndSaysItApart() {
        val counts = mapOf("NEEDS_YOU" to 7, "NEWSLETTER" to 3)
        assertEquals("In the inbox · 6 need you · 1 possible scam · 3 newsletters", MailSortRules.summary(counts, 1))
        assertEquals("In the inbox · 7 need you · 3 newsletters", MailSortRules.summary(counts, 0))
        // Never more scams than the server's Needs you holds (an older count), and a scam alone still says itself.
        assertEquals("In the inbox · 1 possible scam", MailSortRules.summary(mapOf("NEEDS_YOU" to 1), 2))
        assertEquals("In the inbox · 2 newsletters", MailSortRules.summary(mapOf("NEWSLETTER" to 2), 1))
    }

    @Test
    fun eachCardCountsOnlyItsOwnShowingScams() {
        fun facts(email: String, label: String, provider: String = MailProviders.GMAIL) =
            MailAccountFacts(provider, email, "ok", now - 60_000L, label, mapOf("NEEDS_YOU" to 7))
        val accounts = listOf(facts("alex@example.com", "PERSONAL"), facts("sam@example.com", "BUSINESS"))
        val view = MailAccountRules.view(accounts, now)
        val items = listOf(
            item("a", warning = scam), item("b"), item("c", account = "Business"),
            item("d", warning = scam).copy(doneAskedAtMs = now - 60_000L),  // Done: no longer showing
            item("e", warning = scam).copy(notScamAtMs = now - 60_000L),  // he said it's real: mail to answer again
        )
        val out = MailAccountRules.withScams(view, accounts, items, now)
        assertEquals("In the inbox · 6 need you · 1 possible scam", out.rows.first { it.label == MailLabel.PERSONAL }.sortedLine)
        assertEquals("In the inbox · 7 need you", out.rows.first { it.label == MailLabel.BUSINESS }.sortedLine)
        assertEquals(view, MailAccountRules.withScams(view, accounts, items.filter { it.id in setOf("b", "c") }, now))
    }

    @Test
    fun theMailChipReadsTheHeadersMail() {
        assertEquals(6, MailScamListRules.mailChip(6, 1))
        assertEquals("Mail 6", NeedsYouLayoutRules.chips(0, 0, 0, MailScamListRules.mailChip(6, 1)).last().label)
        assertEquals("6 mail · 1 possible scam", NeedsYouGroupRules.subtitle(0, 0, 0, 6, 0, 0, 1))
    }

    @Test
    fun outlookIsOneWord() {
        assertEquals("Outlook", MailAccountRules.title(MailLabel.OUTLOOK, MailProviders.OUTLOOK))
        assertEquals("Personal · Gmail", MailAccountRules.title(MailLabel.PERSONAL, MailProviders.GMAIL))
        assertEquals("Business · Outlook", MailAccountRules.title(MailLabel.BUSINESS, MailProviders.OUTLOOK))
    }

    @Test
    fun autopilotNeverContradictsOrRepeatsTheAccountsLine() {
        val on = MailAutopilotSetting(true, null)
        fun facts(email: String, label: String, status: String, provider: String = MailProviders.GMAIL) =
            MailAccountFacts(provider, email, status, now - 3 * 3_600_000L, label)
        val v = MailAccountRules.view(
            listOf(facts("alex@example.com", "PERSONAL", "ok"), facts("sam@example.com", "BUSINESS", "needs_reconnect"),
                facts("kim@example.com", "OUTLOOK", "error", MailProviders.OUTLOOK)),
            now, emptyList(), on, false, emptyList(), LocalCalendar.UTC,
        )
        val outlook = v.rows.first { it.label == MailLabel.OUTLOOK }
        assertEquals("Autopilot · on · nothing tidied today · ${MailAutopilotPanelRules.CHECK_FAILING_TAIL}", outlook.tidyLine)
        val business = v.rows.first { it.label == MailLabel.BUSINESS }
        assertEquals("Sign-in ended · Reconnect to keep Navilife reading it", business.line)
        assertEquals("Autopilot · paused until you reconnect", business.tidyLine)
        assertEquals("Autopilot · on · nothing tidied today · new mail is tidied as it arrives", v.rows.first { it.label == MailLabel.PERSONAL }.tidyLine)
    }
}
