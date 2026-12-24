package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: the Train queue's one gold is "+ Add a link"; the reader's is what to do next. */
class QueueGoldTest {
    @Test
    fun theListKeepsGoldToItsAddRow() {
        assertTrue(QueueGold.ADD_ROW_IS_GOLD)
        assertFalse(QueueGold.anyGoldBesideLead())
    }

    @Test
    fun aDoneLatelyRowSaysNotDoneNeverBack() {
        // Found and fixing, week 9, A14 (g11 8): the button that puts a done link back on the list says what it does.
        assertEquals("Done", QueueGold.rowAction(done = false))
        assertEquals("Not done", QueueGold.rowAction(done = true))
        assertEquals("Not done", ErrandRules.rowAction(done = true))
        assertEquals("Done", ErrandRules.rowAction(done = false))
        listOf(QueueGold.rowAction(true), ErrandRules.rowAction(true)).forEach { assertFalse(it.contains("Back")) }
    }

    @Test
    fun theReaderLeadsWithDoneWhileTheArticleWaits() {
        assertEquals(QueueGold.DONE, QueueGold.readerLead(waiting = true, missing = false))
    }

    @Test
    fun theReaderLeadsWithOpenOnlineWhenTheWordsHaveGoneOrItIsDone() {
        assertEquals(ReaderRules.OPEN_ONLINE, QueueGold.readerLead(waiting = true, missing = true))
        assertEquals(ReaderRules.OPEN_ONLINE, QueueGold.readerLead(waiting = false, missing = false))
        assertEquals(ReaderRules.OPEN_ONLINE, QueueGold.readerLead(waiting = false, missing = true))
    }
}
