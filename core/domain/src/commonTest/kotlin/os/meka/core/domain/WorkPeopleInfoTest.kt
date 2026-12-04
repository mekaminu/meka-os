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
}
