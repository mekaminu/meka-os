package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Walk-through 2026-12-01 A18: Work mode's people notes and Watch for requests' paragraphs live behind ⓘs. */
class WorkPeopleInfoTest {
    @Test fun watchForRequestsInfoHoldsEveryParagraph() {
        val lines = RequestWatchRules.infoLines()
        assertEquals(RequestWatchRules.HINT, lines.first())
        assertEquals(RequestWatchRules.LIMITS, lines.last())
        assertTrue(lines.containsAll(listOf(RequestWatchRules.NOTIFY_HINT, HandleForMeRules.PERSON_HINT, RequestWatchRules.GROUPS_HINT)))
        assertEquals(5, lines.toSet().size)
        assertTrue(RequestWatchRules.INFO_SPOKEN.startsWith("About"))
    }

    @Test fun peopleListsSayWhatTheyDoBehindTheirInfo() {
        assertTrue("after work" in WorkPeopleRules.FAMILY_INFO)
        assertTrue("straight away" in WorkPeopleRules.ALWAYS_INFO)
        assertTrue(WorkPeopleRules.FAMILY_SPOKEN != WorkPeopleRules.ALWAYS_SPOKEN)
    }

    /** Walk-through 2026-12-20 A10 (g13 11): every person's row has one rhythm, its taps bleeding, not standing. */
    @Test fun peopleRowsShareOneRhythm() {
        assertTrue(WorkPeopleRules.TAPS_BLEED)
        assertTrue(WorkPeopleRules.ROWS_FLUSH)
        // A one-line row is the 48 dp tap tall, its name line (the 20 dp of an itemMeta line) centred in the padding.
        assertEquals(20, WorkPeopleRules.NAME_LINE_DP)
        assertEquals(WorkPeopleRules.ROW_DP, WorkPeopleRules.NAME_PAD_DP * 2 + WorkPeopleRules.NAME_LINE_DP)
    }
}
