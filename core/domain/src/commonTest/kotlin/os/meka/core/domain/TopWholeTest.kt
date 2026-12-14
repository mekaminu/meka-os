package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TopWholeTest {
    private fun s(top: Int, bottom: Int) = TopWhole.Span(top, bottom)
    private fun p(top: Int, bottom: Int, inSection: Boolean = false, first: Boolean = false) = PinnedHead.Span(top, bottom, inSection, first)

    @Test fun aCardAcrossTheFadesLowerEdgeIsLeftUndrawn() {
        // The ghost half-card: its top in the band (0–56), its bottom crisp below it.
        assertEquals(TopWhole.Clip(110), TopWhole.clipAt(listOf(s(20, 110), s(118, 300), s(308, 400)), 0, 56, 200))
    }

    @Test fun aStubInTheBandGoesAndTheNextWholeCardStays() {
        assertEquals(TopWhole.Clip(30), TopWhole.clipAt(listOf(s(-60, 30), s(60, 200)), 0, 56, 200))
    }

    @Test fun everythingTouchingTheBandGoes() {
        assertEquals(TopWhole.Clip(90), TopWhole.clipAt(listOf(s(-40, 10), s(18, 90), s(98, 220)), 0, 56, 200))
    }

    @Test fun nothingInTheBandDrawsAsItIs() {
        assertNull(TopWhole.clipAt(listOf(s(-80, -8), s(60, 200)), 0, 56, 200))
    }

    @Test fun aTallCardStartingInTheBandStaysWholeAndCrisp() {
        // What's above it goes; the fade is off so its top isn't dissolved.
        assertEquals(TopWhole.Clip(40, fade = false), TopWhole.clipAt(listOf(s(-20, 32), s(40, 400)), 0, 56, 200))
    }

    @Test fun aTallCardAlreadyCutAtTheTopKeepsTheFade() {
        assertNull(TopWhole.clipAt(listOf(s(-10, 400)), 0, 56, 200))
    }

    @Test fun theBandStartsUnderAPinnedLabel() {
        // The Schedule's label (40 px with its gap) is pinned; its rows under it go to the first one below the band.
        val spans = listOf(p(-50, 30, inSection = true, first = true), p(34, 120, inSection = true), p(124, 200, inSection = true), p(204, 300))
        assertEquals(TopWhole.Rest(0, TopWhole.Clip(120)), TopWhole.rest(spans, 40, 56, 900))
    }

    @Test fun theLabelGoesIfNoneOfItsRowsAreLeft() {
        // Giving up the band would leave the pinned label over Also today; the label goes and the band is the column's top.
        val spans = listOf(p(-50, 60, inSection = true), p(64, 140), p(148, 400))
        assertEquals(TopWhole.Rest(null, TopWhole.Clip(60)), TopWhole.rest(spans, 40, 56, 900))
    }

    @Test fun theRowCarryingTheLabelIsNeverGivenUp() {
        // Scrolled a little: the Schedule's first row, with its label, still whole in the band; nothing is cleared.
        val spans = listOf(p(-30, 10), p(18, 120, inSection = true, first = true), p(124, 200, inSection = true))
        assertEquals(TopWhole.Rest(null, null), TopWhole.rest(spans, 40, 56, 900))
    }

    @Test fun withNoSectionTheBandIsTheColumnsTop() {
        assertEquals(TopWhole.Rest(null, TopWhole.Clip(110)), TopWhole.rest(listOf(p(20, 110), p(118, 300)), 40, 56, 900))
    }

    @Test fun aThirdOfTheColumnIsTheMostLeftEmpty() {
        assertEquals(TopWhole.Rest(null, TopWhole.Clip(290)), TopWhole.rest(listOf(p(20, 290)), 40, 56, 900))
        assertEquals(TopWhole.Rest(null, TopWhole.Clip(20, fade = false)), TopWhole.rest(listOf(p(20, 310)), 40, 56, 900))
        assertEquals(TopWhole.Rest(null, null), TopWhole.rest(listOf(p(-5, 310)), 40, 56, 900))
    }
}
