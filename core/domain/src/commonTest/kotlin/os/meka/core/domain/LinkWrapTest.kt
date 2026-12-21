package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Walk-through week 9, A5 (g11 6): Add a link's field broke "…/news/strike" over "-2"; a link's hyphens are held. */
class LinkWrapTest {
    private val held = LinkWrapRules.HELD_HYPHEN

    @Test
    fun aLinksHyphensAreHeldSoItsWordsNeverComeApart() {
        val typed = "Strike dates https://www.bbc.co.uk/news/strike-2"
        val shown = LinkWrapRules.shown(typed)
        assertEquals("Strike dates https://www.bbc.co.uk/news/strike${held}2", shown)
        assertEquals(typed.length, shown.length, "one character for one, so the cursor lines up")
        assertFalse('-' in shown)
    }

    @Test
    fun wordsOutsideTheLinkKeepTheirHyphens() {
        assertEquals("Long-read www.example.com/how${held}to${held}save · a must-see",
            LinkWrapRules.shown("Long-read www.example.com/how-to-save · a must-see"))
        assertEquals("well-known words only", LinkWrapRules.shown("well-known words only"))
    }

    @Test
    fun spacesAndLineBreaksStayAsTyped() {
        assertEquals("a\nhttp://x.io/a${held}b  c-d", LinkWrapRules.shown("a\nhttp://x.io/a-b  c-d"))
        assertEquals("", LinkWrapRules.shown(""))
    }

    @Test
    fun whatReadsAsALink() {
        assertTrue(LinkWrapRules.isLink("https://bbc.co.uk"))
        assertTrue(LinkWrapRules.isLink("WWW.bbc.co.uk"))
        assertFalse(LinkWrapRules.isLink("bbc-news"))
    }
}
