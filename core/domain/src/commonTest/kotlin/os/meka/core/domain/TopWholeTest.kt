package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Found and fixing week 9, A5 (g09 1, 2): a column at rest settles on a whole item, never on a dead band. */
class TopWholeTest {
    private fun s(top: Int, bottom: Int) = TopWhole.Span(top, bottom)
    private val far = Int.MAX_VALUE

    @Test fun nothingCutIsWholeAndNothingMoves() {
        // A whole item starting inside what was the fade's band is drawn, crisp: no band is left empty above it.
        val r = TopWhole.settle(listOf(s(-90, -8), s(0, 120), s(128, 300)), 0, 8, 300, far)
        assertEquals(TopWhole.Settle.WHOLE, r)
        assertTrue(r.whole)
        assertEquals(TopWhole.Settle.WHOLE, TopWhole.settle(listOf(s(20, 110), s(118, 300)), 0, 8, 300, far))
    }

    @Test fun aRowMostlyInViewGlidesWholeIntoView() {
        // The Schedule's 09:00 row cut 20 px at the top: it comes back whole rather than leaving 70 px for the next.
        assertEquals(TopWhole.Settle(-20), TopWhole.settle(listOf(s(-20, 60), s(68, 200)), 0, 8, 300, far))
    }

    @Test fun aRowMostlyGoneGlidesOutAndTheNextLandsOnTheLine() {
        // The ghost "Navilife health" line: 50 of its 60 px already gone; the Setup card under it lands on the line.
        assertEquals(TopWhole.Settle(18), TopWhole.settle(listOf(s(-50, 10), s(18, 400)), 0, 8, 300, far))
    }

    @Test fun underAPinnedLabelTheLineIsTheLabelsFoot() {
        // The label (40 px with its gap) is pinned; the row it cuts at 40 comes in whole under it.
        assertEquals(TopWhole.Settle(-10), TopWhole.settle(listOf(s(-50, 26), s(30, 120), s(124, 200)), 40, 4, 300, far))
    }

    @Test fun atItsEndTheListNeverRevealsUpwardsAndGainsRoomInstead() {
        // Scrolled to its end, revealing would push the list's last item back under the foot: it moves on instead, with
        // room added under the end for what it can't scroll.
        assertEquals(TopWhole.Settle(68, tail = 68), TopWhole.settle(listOf(s(-20, 60), s(68, 200)), 0, 8, 300, 0))
        assertEquals(TopWhole.Settle(18, tail = 8), TopWhole.settle(listOf(s(-50, 10), s(18, 200)), 0, 8, 300, 10))
        // Near its end but able to scroll on, the nearer way still wins.
        assertEquals(TopWhole.Settle(-20), TopWhole.settle(listOf(s(-20, 60), s(68, 200)), 0, 8, 300, 20))
        // With room enough it simply scrolls on.
        assertEquals(TopWhole.Settle(68), TopWhole.settle(listOf(s(-200, 60), s(68, 200)), 0, 8, 300, 500))
    }

    @Test fun aTallCardBeingReadStaysUnderTheFade() {
        // Cut 400 px in and 300 px still to go: neither way is within a third of the column; it stays as it is.
        assertEquals(TopWhole.Settle.KEEP, TopWhole.settle(listOf(s(-400, 300), s(308, 500)), 0, 8, 300, far))
        assertTrue(!TopWhole.Settle.KEEP.whole)
    }
}
