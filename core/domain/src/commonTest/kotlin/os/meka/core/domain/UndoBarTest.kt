package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class UndoBarTest {
    @Test
    fun theBackdropFadesInAboveTheBarAndIsSolidUnderIt() {
        assertEquals(0f, UndoBarRules.backdropAlpha(0f))
        assertEquals(0.5f, UndoBarRules.backdropAlpha(UndoBarRules.BACKDROP_FADE_DP / 2f))
        assertEquals(1f, UndoBarRules.backdropAlpha(UndoBarRules.BACKDROP_FADE_DP.toFloat()))
        assertEquals(1f, UndoBarRules.backdropAlpha(200f))
        assertEquals(0f, UndoBarRules.backdropAlpha(-4f))
    }

    @Test
    fun theFadeIsAtLeastAMetaLineTall() {
        // A line of the card under the bar (itemMeta, about 18 dp with its gap) dissolves within the fade.
        assertTrue(UndoBarRules.BACKDROP_FADE_DP >= 18)
    }
}

class UndoLineTest {
    private val nb = LifeTileRules.GLUE

    /** A cover line of [width] characters: how many lines [s] takes, words wrapping at plain spaces only. */
    private fun lines(width: Int): (String) -> Int = { s ->
        s.split(DotBreak.BREAK).sumOf { para ->
            var n = 1; var at = 0
            for (w in para.split(' ')) {
                val len = w.length
                at = if (at == 0) len else if (at + 1 + len <= width) at + 1 + len else { n++; len }
            }
            n
        }
    }

    /** The words of each drawn line never split [name]. */
    private fun keepsWhole(laid: String, name: String, width: Int) {
        val drawn = DotBreak.lines(laid).flatMap { para ->
            val out = mutableListOf<String>(); var cur = ""
            for (w in para.split(' ')) cur = if (cur.isEmpty()) w else if (cur.length + 1 + w.length <= width) "$cur $w" else { out += cur; w }
            out + cur
        }
        assertTrue(drawn.any { it.contains(name) }, "\"$name\" split across lines in $drawn")
    }

    @Test
    fun aToastThatFitsReadsExactlyAsWritten() {
        assertEquals("Removed Sun cream", UndoLineRules.laid("Removed Sun cream", lines(34)))
        assertEquals("Done · Pay council tax", UndoLineRules.laid("Done · Pay council tax", lines(34)))
    }

    @Test
    fun theNameAfterRemovedIsHeldUpToFrom() {
        assertEquals("Removed Travel${nb}insurance from To pack", UndoLineRules.named("Removed Travel insurance from To pack"))
        assertEquals("Removed Flight${nb}BA478 from Barcelona", UndoLineRules.named("Removed Flight BA478 from Barcelona"))
        assertEquals("Removed Barcelona and its 3 bookings", UndoLineRules.named("Removed Barcelona and its 3 bookings"))
        assertEquals("Sent to Morgan${nb}Lee", UndoLineRules.named("Sent to Morgan Lee"))
    }

    @Test
    fun aQuotedNameIsHeldWhole() {
        assertEquals("Deleted “Call${nb}the${nb}garage”", UndoLineRules.named("Deleted “Call the garage”"))
        assertEquals("Not done “Book${nb}the${nb}MOT”", UndoLineRules.named("Not done “Book the MOT”"))
    }

    @Test
    fun aLongNameIsLeftFree() {
        val long = "Removed The very long book about everything ever from Up next"
        assertEquals(long, UndoLineRules.named(long))
        assertEquals("Set aside for later", UndoLineRules.named("Set aside for later"))
    }

    @Test
    fun aWrappingToastNeverSplitsItsName() {
        val w = 30
        val laid = UndoLineRules.laid("Removed Travel insurance from Before we leave", lines(w))
        assertEquals("Removed Travel insurance from Before we leave", DotBreak.plain(laid))
        keepsWhole(laid, "Travel insurance", w)
    }

    @Test
    fun aWrappingDotToastBreaksAtItsDot() {
        val w = 30
        val line = "Done · Kids' football registration form"
        val laid = UndoLineRules.laid(line, lines(w))
        assertEquals(line, DotBreak.plain(laid))
        assertEquals("Done", DotBreak.lines(laid).first())
    }

    @Test
    fun theArrivalToastIsShort() {
        assertTrue(ChatShadeRules.arrivalLine("Five-a-side", true).length <= 60)
        assertEquals("Five-a-side · cleared as it comes · every message kept", ChatShadeRules.arrivalLine("Five-a-side", true))
    }
}
