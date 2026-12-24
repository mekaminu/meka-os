package os.meka.core.domain

import os.meka.core.sync.FieldValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Junk fix slice 3: every answer looks tappable (the rest under ⋯ More) and a link he emailed himself is a note to self. */
class MailRowActionsTest {
    private val cal = LocalCalendar.UTC
    private val now = 20_000L * 86_400_000L + 12 * 3_600_000L

    private fun item(
        id: String = "mi1", subject: String = "Invoice 42", preview: String = "Here is the invoice", warning: String = "",
        unsub: Boolean = false, note: String = "", from: String = "Sam Taylor",
    ) = assertNotNull(MailNeedsRules.read(id, MailNeedsRules.serverFields("Personal", from, "x@example.com", subject, preview, now - 60_000, 1,
        warning = warning, canUnsubscribe = unsub, note = note)))

    private fun row(i: MailItem) = MailNeedsRules.card(listOf(i), now, cal)!!.rows.single()

    @Test
    fun replyDoneAndTaskShowAndTheRestWaitUnderMore() {
        val a = MailRowActionRules.actions(row(item(unsub = true)))
        assertEquals(listOf(MailRowAction.REPLY, MailRowAction.DONE, MailRowAction.TASK), a.shown)
        assertEquals(listOf(MailRowAction.WAITING, MailRowAction.SNOOZE, MailRowAction.UNSUBSCRIBE, MailRowAction.ALWAYS_TIDY, MailRowAction.BLOCK), a.more)
        // A surface that offers no tidy, block or unsubscribe leaves them out.
        assertEquals(listOf(MailRowAction.WAITING, MailRowAction.SNOOZE), MailRowActionRules.actions(row(item(unsub = true)), tidy = false, block = false, unsubscribe = false).more)
        assertEquals("⋯ More", MailRowActionRules.MORE)
    }

    @Test
    fun aPossibleScamShowsBinAndBlockInTheCriticalColour() {
        val r = row(item(warning = "⚠ Possible scam · sent from mail-x.example, not paypal.com"))
        val a = MailRowActionRules.actions(r, notScam = true)
        // Phishing in the body, slice 4: Junk it & block and Not a scam lead, Done stays; Reply waits under More. A possible
        // scam never becomes a task (2026-11-19): no Task, To a day or Waiting for anywhere on its row.
        assertEquals(listOf(MailRowAction.BIN, MailRowAction.NOT_SCAM, MailRowAction.DONE), a.shown)
        assertEquals(listOf(MailRowAction.REPLY, MailRowAction.SNOOZE), a.more.take(2))
        val withDays = MailRowActionRules.actions(r, toDay = true, notScam = true)
        assertTrue((withDays.shown + withDays.more).none { it == MailRowAction.TASK || it == MailRowAction.TO_DAY || it == MailRowAction.WAITING })
        val noBlock = MailRowActionRules.actions(r, block = false, toDay = true)
        assertTrue((noBlock.shown + noBlock.more).none { it == MailRowAction.TASK || it == MailRowAction.TO_DAY || it == MailRowAction.WAITING })
        assertFalse(MailRowAction.BLOCK in a.more)
        assertFalse(MailRowAction.ALWAYS_TIDY in a.more)
        assertEquals("Junk it & block", MailRowActionRules.label(MailRowAction.BIN, r))
        assertEquals("Not a scam", MailRowActionRules.label(MailRowAction.NOT_SCAM, r))
        // A surface without Not a scam leaves it out.
        assertEquals(listOf(MailRowAction.BIN, MailRowAction.DONE), MailRowActionRules.actions(r).shown)
        assertEquals(MailSenderRuleRules.BIN, MailRowActionRules.label(MailRowAction.BIN, r))
        assertTrue(MailRowActionRules.critical(MailRowAction.BIN))
        // Move to Trash (slice 3 of Scam email never a task) wears it too, as on a tidied email.
        assertTrue(MailRowAction.entries.filter { it != MailRowAction.BIN && it != MailRowAction.TRASH }.none(MailRowActionRules::critical))
    }

    @Test
    fun findsTheLinkAndItsSite() {
        assertEquals("https://www.example.com/a?b=1", MailNoteRules.url("Look", "see https://www.example.com/a?b=1, later"))
        assertEquals("example.com", MailNoteRules.site("https://www.example.com/a?b=1"))
        assertEquals("news.example.co.uk", MailNoteRules.site("www.news.example.co.uk/x"))
        assertNull(MailNoteRules.url("Buy milk", "and bread"))
        // A link the preview cut isn't whole, but its site still makes a note.
        assertNull(MailNoteRules.url(null, "read https://example.com/a-very-long-pa…"))
        assertEquals("example.com", MailNoteRules.noteSite(MailSortReason.OWN, null, "read https://example.com/a-very-long-pa…"))
        // Only his own emails make notes.
        assertEquals("", MailNoteRules.noteSite(MailSortReason.PERSON, "https://example.com", null))
        assertEquals("", MailNoteRules.noteSite(MailSortReason.OWN, "Buy milk", "and bread"))
    }

    @Test
    fun aNoteToSelfOffersSaveAsTaskAndIsntCountedAsNeedingHim() {
        val note = item(id = "mi2", subject = "https://example.com/article", preview = "", note = "example.com", from = "Alex Doe")
        val r = MailNeedsRules.card(listOf(note), now, cal)!!.rows.single()
        assertEquals("Note to self · a link to example.com", r.note)
        assertFalse(r.canBlock)
        assertFalse(r.canUnsubscribe)
        val a = MailRowActionRules.actions(r)
        assertEquals(listOf(MailRowAction.TASK, MailRowAction.DONE), a.shown)
        assertEquals(listOf(MailRowAction.SNOOZE), a.more)
        assertEquals("Save as task", MailRowActionRules.label(MailRowAction.TASK, r))
        assertTrue(r.spoken.startsWith("Note to self"))
        // The headline counts the notes apart.
        assertEquals("1 note to self", MailNeedsRules.card(listOf(note), now, cal)!!.headline)
        assertEquals("1 email needs you · 1 note to self", MailNeedsRules.card(listOf(note, item()), now, cal)!!.headline)
        assertEquals("2 emails need you", MailNeedsRules.card(listOf(item(), item(id = "mi3")), now, cal)!!.headline)
        // The task: named after the site when the subject is only the link, the whole link in its notes.
        assertEquals("Look at example.com", MailNeedsRules.taskTitle(note))
        assertTrue(MailNeedsRules.taskNotes(note, cal).startsWith("Link you emailed yourself: https://example.com/article · Personal"))
        val titled = item(id = "mi4", subject = "Fwd: Recipe for Sunday", preview = "https://example.com/recipe", note = "example.com")
        assertEquals("Recipe for Sunday", MailNeedsRules.taskTitle(titled))
        // Ordinary emails keep the ordinary task.
        assertEquals("Invoice 42", MailNeedsRules.taskTitle(item()))
        assertTrue(MailNeedsRules.taskNotes(item(), cal).startsWith("Email from Sam Taylor"))
    }

    @Test
    fun theNoteIsWrittenOnlyWhenThereIsOne() {
        val f = MailNeedsRules.serverFields("Personal", "Me", "me@example.com", "x", "", now, 1, note = "example.com")
        assertEquals(FieldValue.Text("example.com"), f[MailItemFields.NOTE])
        assertFalse(MailItemFields.NOTE in MailNeedsRules.serverFields("Personal", "Me", "me@example.com", "x", "", now, 1))
    }

    /** Found and fixing, week 9, A15 (g01 2, g02 2): an opened row's answers, ⋯ More and the read line are never gold. */
    @Test
    fun anOpenedRowsAnswersAreInkNotGold() {
        val plain = MailRowActionRules.actions(row(item(unsub = true)))
        (plain.shown + plain.more).forEach { a ->
            val want = if (a == MailRowAction.BIN || a == MailRowAction.TRASH) MailAnswerInk.CRITICAL else MailAnswerInk.STRONG
            assertEquals(want, MailRowActionRules.ink(a), "$a")
        }
        assertEquals(MailAnswerInk.CRITICAL, MailRowActionRules.ink(MailRowAction.BIN))
        assertEquals(MailAnswerInk.CRITICAL, MailRowActionRules.ink(MailRowAction.TRASH))
        assertEquals(0, MailRowActionRules.goldOnOpenRow(plain.shown, more = true, readLine = true))
        assertTrue(MailRowActionRules.MORE_IS_QUIET && MailRowActionRules.READ_WHOLE_IS_QUIET)
        assertFalse(MailRowActionRules.ANSWER_IS_GOLD)
        // Every answer the scam row offers too (Not a scam, Done, Reply, Snooze, Unsubscribe) is ink or critical.
        MailRowAction.entries.forEach { assertTrue(MailRowActionRules.ink(it) != MailAnswerInk.GOLD, "$it") }
    }

    /** Found and fixing, week 9, A15 slice 2 (g01 2, g02 2): an opened row's note, caution, chip and meeting lines are never gold. */
    @Test
    fun anOpenedRowsInfoLinesAreNeverGold() {
        val base = row(item(unsub = true))
        val full = base.copy(
            note = "example.com/link", warning = "Log in yourself, not from the email", business = true, asksToMeet = true,
            wants = "Asks if you can come on Saturday", linkedLine = "+ 2 linked · same thread",
        )
        assertEquals(
            listOf(MailInfoLine.NOTE, MailInfoLine.CAUTION, MailInfoLine.BUSINESS, MailInfoLine.ASKS_TO_MEET, MailInfoLine.WANTS, MailInfoLine.LINKED),
            MailRowActionRules.infoLines(full, head = true),
        )
        // Under a thin row the Business chip isn't drawn; a picked time takes "Asks to meet"'s place.
        val picked = full.copy(pickedLine = "Sam picked Tue 13:00–14:00")
        assertFalse(MailInfoLine.BUSINESS in MailRowActionRules.infoLines(picked, head = false))
        assertTrue(MailInfoLine.PICKED in MailRowActionRules.infoLines(picked, head = false))
        assertFalse(MailInfoLine.ASKS_TO_MEET in MailRowActionRules.infoLines(picked, head = false))
        // A scam's line is critical, drawn by its own rule, so it isn't one of these.
        assertFalse(MailInfoLine.CAUTION in MailRowActionRules.infoLines(full.copy(scam = true), head = true))
        assertEquals(0, MailRowActionRules.goldInfoLines(full, head = true))
        assertEquals(0, MailRowActionRules.goldInfoLines(picked, head = false))
        assertEquals(MailAnswerInk.STRONG, MailRowActionRules.infoInk(MailInfoLine.CAUTION))
        MailInfoLine.entries.filter { it != MailInfoLine.CAUTION }.forEach { assertEquals(MailAnswerInk.QUIET, MailRowActionRules.infoInk(it), "$it") }
        assertFalse(MailRowActionRules.INFO_IS_GOLD)
        assertTrue(MailRowActionRules.infoLines(base, head = false).isEmpty())
    }
}
