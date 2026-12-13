package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A possible scam isn't mail to answer: it waits under Possible scams to check in the tidied box (Meka 2026-11-18 23:34). */
class MailScamListTest {
    private val now = 20_000L * 86_400_000L + 12 * 3_600_000L
    private val cal = LocalCalendar.UTC
    private val scam = "⚠ Possible scam · sent from mail-x.example, not invest.example"

    private fun item(id: String, from: String = "Invest Co", warning: String = "", at: Long = now - 3_600_000L) =
        assertNotNull(MailNeedsRules.read(id, MailNeedsRules.serverFields("Personal", from, "x@mail-x.example", "Our bank details are changing", null, at, 1, warning = warning)))

    @Test
    fun aPossibleScamLeavesMailToAnswerAndNotAScamBringsItBack() {
        val items = listOf(item("a", warning = scam), item("b", from = "Alex Reed"), item("c", warning = "Log in yourself, not from a link"))
        assertEquals(listOf("b", "c"), MailScamListRules.toAnswer(items).map { it.id })
        val card = assertNotNull(MailNeedsRules.card(MailScamListRules.toAnswer(items), now, cal))
        assertEquals(listOf("b", "c"), card.rows.map { it.id }.sorted())
        assertEquals(2, card.count)
        // Not a scam: back with the mail to answer; its Undo sends it back again.
        assertFalse(MailScamListRules.possibleScam(items[0].copy(notScamAtMs = now)))
        assertTrue(MailScamListRules.possibleScam(items[0].copy(notScamAtMs = now, notScamUndoAtMs = now + 1)))
        val real = items.map { if (it.id == "a") it.copy(notScamAtMs = now) else it }
        assertEquals(real, MailScamListRules.toAnswer(real))
    }

    @Test
    fun underItsFlaggedRowTheWarningSaysOnlyWhy() {
        // Walk-through 2026-12-06 A3: the box's head and the row's red flag already say "Possible scam".
        assertEquals("Sent from mail-x.example, not invest.example", MailScamListRules.whyLine(scam))
        assertEquals("Says Microsoft, sent from formlab.example", MailScamListRules.whyLine("⚠ Possible scam · says Microsoft, sent from formlab.example"))
        assertEquals("Log in yourself, not from a link", MailScamListRules.whyLine("Log in yourself, not from a link"))
        assertEquals("⚠ Possible scam · ", MailScamListRules.whyLine("⚠ Possible scam · "))
    }

    @Test
    fun theScamCardHoldsOnlyTheScamsWithTheirAnswersAndAHeadline() {
        val items = listOf(item("a", warning = scam), item("b", from = "Alex Reed"), item("d", from = "PayPal", warning = scam, at = now - 60_000L))
        val card = assertNotNull(MailScamListRules.card(items, now, cal))
        assertEquals(MailScamListRules.TITLE, card.title)
        assertEquals("2 possible scams to check", card.headline)
        assertEquals(listOf("d", "a"), card.every.map { it.id })
        assertTrue(card.every.all { it.scam })
        assertNull(card.replyLine)
        // Tapped, a scam row opens on Junk it & block · Not a scam · Done, never Task.
        val actions = MailRowActionRules.actions(card.rows.first(), notScam = true)
        assertEquals(listOf(MailRowAction.BIN, MailRowAction.NOT_SCAM, MailRowAction.DONE), actions.shown)
        assertFalse(MailRowAction.TASK in actions.shown + actions.more)
        assertEquals("2 possible scams · PayPal, Invest Co", MailScamListRules.peek(card))
        assertEquals("1 possible scam to check", MailScamListRules.headline(1))
        assertEquals("Possible scam · Invest Co", MailScamListRules.peek(MailScamListRules.card(items.take(2), now, cal)))
        assertNull(MailScamListRules.card(items.filter { it.id == "b" }, now, cal))
        assertNull(MailScamListRules.peek(null))
        // Walk-through 2026-12-06 A3: their own box's peek is the senders; the title already says what they are.
        assertEquals("PayPal, Invest Co", MailScamListRules.boxPeek(card))
        assertNull(MailScamListRules.boxPeek(null))
    }

    @Test
    fun theScamsAreSaidUnderJunkButNeverCountedAsTidied() {
        val tiles = listOf(
            NeedsYouMailTile("84", NeedsYouMailRules.TIDIED, false, TidiedKind.ALL.id),
            NeedsYouMailTile("26", NeedsYouMailRules.NEWSLETTERS, false, TidiedKind.NEWSLETTERS.id),
            NeedsYouMailTile("38", NeedsYouMailRules.PROMOS, false, TidiedKind.PROMOS.id),
            NeedsYouMailTile("20", NeedsYouMailRules.JUNK, true, TidiedKind.JUNK.id, "20 junk and scam emails tidied today. Opens them"),
        )
        val scams = MailScamListRules.card(listOf(item("a", warning = scam)), now, cal)
        val out = MailScamListRules.withScams(tiles, scams)
        // Walk-through 2026-12-01, A6: a scam still to check is never a tidied number.
        assertEquals(listOf("84", "26", "38", "20"), out.map { it.number })
        assertEquals("20 junk and scam emails tidied today. Opens them. 1 possible scam to check, shown below", out[3].spoken)
        assertEquals(tiles, MailScamListRules.withScams(tiles, null))
        assertEquals(84, MailScamListRules.tidiedCount(84, scams))
        assertEquals(84, MailScamListRules.tidiedCount(84, null))
        assertEquals(0, MailScamListRules.tidiedCount(0, scams))
        // Week 8, A4: the chip counts the mail to answer, as the header's "1 mail" and the box do; the scam is its own.
        assertEquals(1, MailScamListRules.mailChip(1, 1))
        assertEquals(0, MailScamListRules.mailChip(0, 1))
        assertEquals("1 possible scam", MailScamListRules.short(1))
        assertEquals("3 possible scams", MailScamListRules.short(3))
    }
}
