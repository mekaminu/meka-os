package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Found and fixing, week 9, A15 slice 3: the whole-email reader is gold only while it waits on his yes. */
class MailReaderGoldTest {
    private val answers = listOf(MailRowAction.REPLY, MailRowAction.DONE, MailRowAction.TASK)

    @Test
    fun closeShowImagesAndAnswersAreNeverGold() {
        assertFalse(MailReaderGold.CLOSE_IS_GOLD)
        assertFalse(MailReaderGold.SHOW_IMAGES_IS_GOLD)
        MailRowAction.entries.forEach { assertTrue(MailReaderGold.answerInk(it) != MailAnswerInk.GOLD, "$it is gold in the reader") }
        assertEquals(0, MailReaderGold.goldCount(answers, imagesOffered = true, linkAsked = false, attachmentAsked = false))
    }

    @Test
    fun answersFollowTheOpenedRowsInks() {
        assertEquals(MailAnswerInk.STRONG, MailReaderGold.answerInk(MailRowAction.REPLY))
        assertEquals(MailAnswerInk.STRONG, MailReaderGold.answerInk(MailRowAction.NOT_SCAM))
        assertEquals(MailAnswerInk.CRITICAL, MailReaderGold.answerInk(MailRowAction.BIN))
        assertEquals(MailAnswerInk.CRITICAL, MailReaderGold.answerInk(MailRowAction.TRASH))
        MailRowAction.entries.forEach {
            assertEquals(MailReaderGold.answerInk(it), MailReaderGold.answerInkNamed(MailRowActionRules.critical(it)), "$it")
        }
    }

    @Test
    fun aConfirmationIsTheOneGold() {
        assertTrue(MailReaderGold.CONFIRM_IS_GOLD)
        assertEquals(1, MailReaderGold.goldCount(answers, imagesOffered = true, linkAsked = true, attachmentAsked = false))
        assertEquals(1, MailReaderGold.goldCount(answers, imagesOffered = false, linkAsked = false, attachmentAsked = true))
        val scam = listOf(MailRowAction.BIN, MailRowAction.TRASH, MailRowAction.NOT_SCAM, MailRowAction.DONE)
        assertEquals(0, MailReaderGold.goldCount(scam, imagesOffered = false, linkAsked = false, attachmentAsked = false))
    }
}
