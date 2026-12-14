package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TabPeekTest {
    // Money's five tabs at the cover screen's size, roughly: Spending, Bills, Plan, Trading, Accounts.
    private val labels = listOf(62f, 30f, 30f, 52f, 62f)

    @Test
    fun aRowThatFitsKeepsItsPadding() {
        assertEquals(16f, TabPeekRules.padding(labels, start = 16f, gap = 8f, viewport = 900f, base = 16f))
    }

    @Test
    fun aPillEndingAtTheEdgeIsNudgedIntoAPeek() {
        // At 16 dp, Trading's pill ends at 16 + 94 + 8 + 62 + 8 + 62 + 8 + 84 = 342: right at a 344 dp screen's edge.
        assertFalse(TabPeekRules.peeks(labels, 16f, 8f, 344f, 16f))
        val p = TabPeekRules.padding(labels, start = 16f, gap = 8f, viewport = 344f, base = 16f)
        assertTrue(p in TabPeekRules.MIN_PAD..TabPeekRules.MAX_PAD)
        assertTrue(TabPeekRules.peeks(labels, 16f, 8f, 344f, p), "padding $p should leave a peek")
    }

    @Test
    fun theNearestPaddingToTheBaseWins() {
        val p = TabPeekRules.padding(labels, start = 16f, gap = 8f, viewport = 344f, base = 16f)
        val others = generateSequence(TabPeekRules.MIN_PAD) { it + 0.5f }.takeWhile { it <= TabPeekRules.MAX_PAD }
            .filter { TabPeekRules.peeks(labels, 16f, 8f, 344f, it) }
        assertTrue(others.all { kotlin.math.abs(it - 16f) >= kotlin.math.abs(p - 16f) })
    }

    @Test
    fun theEdgeInAGapOrASliverIsNotAPeek() {
        assertFalse(TabPeekRules.peeks(listOf(50f, 50f), 0f, 20f, 60f, 0f))
        assertFalse(TabPeekRules.peeks(listOf(50f, 50f), 0f, 20f, 75f, 0f)) // a sliver
        assertTrue(TabPeekRules.peeks(listOf(50f, 50f), 0f, 20f, 95f, 0f))
    }

    @Test
    fun theChosenPillIsScrolledWhollyIntoView() {
        // A25: Accounts (the last pill) on a 344 dp screen at 16 dp padding: the content is 16 + 94+8+62+8+62+8+84+8+94 + 16
        // = 460 wide, so the row scrolls to its end (460 − 344 = 116) and Accounts shows whole with 16 dp clear.
        assertEquals(116f, TabPeekRules.scrollTo(labels, 16f, 8f, 344f, 16f, chosen = 4))
        // Spending, the first, needs no scroll; one already in view keeps the row where it is.
        assertEquals(0f, TabPeekRules.scrollTo(labels, 16f, 8f, 344f, 16f, chosen = 0))
        assertEquals(40f, TabPeekRules.scrollTo(labels, 16f, 8f, 344f, 16f, chosen = 2, current = 40f))
        // Back to Spending from the end scrolls back to the start.
        assertEquals(0f, TabPeekRules.scrollTo(labels, 16f, 8f, 344f, 16f, chosen = 0, current = 116f))
        // Trading (ends at 342) needs 342 + 16 − 344 = 14 to clear the edge, but that leaves 8 dp of Accounts' 94 at the
        // right edge (A7), so the row goes on to the nearest offset showing 0.35 of its pill (the threshold and its margin):
        // 350 + 32.9 − 344 = 38.9, in half-dp steps 39.
        assertEquals(39f, TabPeekRules.scrollTo(labels, 16f, 8f, 344f, 16f, chosen = 3))
    }

    @Test
    fun aRowThatFitsNeverScrolls() {
        assertEquals(0f, TabPeekRules.scrollTo(labels, 16f, 8f, 900f, 16f, chosen = 4))
        assertEquals(0f, TabPeekRules.scrollTo(labels, 16f, 8f, 344f, 16f, chosen = 9))
    }

    // Money's five labels as the closed Fold's shots measure them (15 sp semibold).
    private val cover = listOf(60.6f, 25.8f, 28.2f, 48.8f, 61.1f)

    /** What each edge shows with [chosen] open: the left edge's share of its cut word, the right edge's share of its pill. */
    private fun edges(pad: Float, s: Float): Pair<Float?, Float?> {
        var x = 16f
        var left: Float? = null
        var right: Float? = null
        for (w in cover) {
            val pill = w + 2 * pad
            val l = x - s
            if (l < 0f && l + pill > 0f) left = ((l + pill - pad) / w).coerceIn(0f, 1f)
            if (l < 344f && l + pill > 344f) right = (344f - l) / pill
            x += pill + 8f
        }
        return left to right
    }

    @Test
    fun openOnAccountsTheLeftEdgeNeverLeavesALoneNg() {
        // A7 (g2a 11): at 13 dp (the old choice) the row's end left 28 dp of Spending's 87 dp pill: "ng".
        assertTrue(TabPeekRules.peeks(cover, 16f, 8f, 344f, 13f))
        assertFalse(TabPeekRules.leftClean(cover, 16f, 8f, 344f, 13f))
        val p = TabPeekRules.padding(cover, start = 16f, gap = 8f, viewport = 344f, base = 16f)
        assertTrue(TabPeekRules.peeks(cover, 16f, 8f, 344f, p), "padding $p should still peek at the right")
        assertTrue(TabPeekRules.leftClean(cover, 16f, 8f, 344f, p), "padding $p should leave a whole half word at the left")
    }

    @Test
    fun whicheverTabIsOpenBothEdgesReadAsPeeks() {
        val p = TabPeekRules.padding(cover, start = 16f, gap = 8f, viewport = 344f, base = 16f)
        var s = 0f
        // Opened on each tab, and walked back from the end one tab at a time.
        val order = (0..4).map { it to 0f } + listOf(3, 2, 1, 0).map { it to -1f }
        for ((tab, from) in order) {
            s = TabPeekRules.scrollTo(cover, 16f, 8f, 344f, p, tab, if (from < 0f) s else from)
            val (left, right) = edges(p, s)
            // Clear of the thresholds by the margin, so a pixel's rounding on the screen can't make a sliver.
            assertTrue(left == null || left >= TabPeekRules.LEFT_WORD_MIN + TabPeekRules.EDGE_MARGIN, "tab $tab: the left edge shows $left of a word")
            assertTrue(right == null || right >= TabPeekRules.PEEK_MIN + TabPeekRules.EDGE_MARGIN, "tab $tab: the right edge shows $right of a pill")
            // The open pill is whole, with the row's 16 dp clear of each edge.
            var x = 16f
            for (i in 0 until tab) x += cover[i] + 2 * p + 8f
            assertTrue(x - s >= 16f - 0.01f && x + cover[tab] + 2 * p - s <= 344f - 16f + 0.01f, "tab $tab isn't whole at $s")
        }
    }
}
