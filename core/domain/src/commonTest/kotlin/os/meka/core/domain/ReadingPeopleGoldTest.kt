package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReadingPeopleGoldTest {
    @Test fun addIsTheOneGoldAfterAnAdd() {
        assertTrue(ReadingPeopleGold.ADD_IS_GOLD)
        assertFalse(ReadingPeopleGold.UNDO_IS_GOLD)
        assertEquals(1, ReadingPeopleGold.goldAfterAdd(undoShown = true))
        assertEquals(1, ReadingPeopleGold.goldAfterAdd(undoShown = false))
    }
}
