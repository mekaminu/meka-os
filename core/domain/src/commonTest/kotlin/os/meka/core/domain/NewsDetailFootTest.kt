package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NewsDetailFootTest {
    @Test fun aHeadlineOnlyStoryLeavesNoBandOverPreviousAndNext() {
        // Title, source line and the grey "sent the headline only" line: about 200 px on a 1,600 px page.
        assertEquals(200, NewsDetailFoot.storyHeight(contentPx = 200, roomPx = 1_400))
    }

    @Test fun aLongStoryFillsTheRoomAndScrolls() {
        assertEquals(1_400, NewsDetailFoot.storyHeight(contentPx = 2_100, roomPx = 1_400))
    }

    @Test fun dockedTheStoryAlwaysTakesTheRoom() {
        assertEquals(1_400, NewsDetailFoot.storyHeight(contentPx = 200, roomPx = 1_400, follows = false))
    }

    @Test fun noRoomNeverGoesNegative() {
        assertEquals(0, NewsDetailFoot.storyHeight(contentPx = 200, roomPx = -10))
    }

    @Test fun theNavFollowsTheStoryAtOneGap() {
        assertTrue(NewsDetailFoot.NAV_FOLLOWS_STORY)
        assertEquals(16, NewsDetailFoot.NAV_GAP_DP)
    }
}
