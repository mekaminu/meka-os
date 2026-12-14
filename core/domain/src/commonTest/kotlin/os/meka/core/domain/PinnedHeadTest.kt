package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PinnedHeadTest {
    private fun s(top: Int, bottom: Int, inSection: Boolean = true, first: Boolean = false) = PinnedHead.Span(top, bottom, inSection, first)

    @Test fun atRestTheListsOwnLabelShows() {
        assertNull(PinnedHead.headTop(listOf(s(0, 120, first = true), s(124, 200), s(204, 280)), 40))
    }

    @Test fun scrolledPastTheFirstRowPinsTheLabelAtTheTop() {
        val spans = listOf(s(-30, 90, first = true), s(94, 170), s(174, 250))
        assertEquals(0, PinnedHead.headTop(spans, 40))
        assertEquals(40, PinnedHead.fadeStart(0, 40))
    }

    @Test fun theFirstRowOutOfViewStillPins() {
        assertEquals(0, PinnedHead.headTop(listOf(s(-20, 60), s(64, 140), s(144, 200, inSection = false)), 40))
    }

    @Test fun theLabelGoesWholeWhenTheSectionsEndIsShorterThanIt() {
        assertEquals(0, PinnedHead.headTop(listOf(s(-60, 40), s(44, 300, inSection = false)), 40))
        // Never a sliver of the label riding up under the header (the open Fold's end shot).
        assertNull(PinnedHead.headTop(listOf(s(-60, 25), s(29, 300, inSection = false)), 40))
    }

    @Test fun noSectionRowInViewPinsNothing() {
        assertNull(PinnedHead.headTop(listOf(s(-10, -2), s(2, 300, inSection = false)), 40))
        assertNull(PinnedHead.headTop(listOf(s(0, 300, inSection = false)), 40))
        assertEquals(0, PinnedHead.fadeStart(null, 40))
    }
}
