package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WakeLineGlueTest {
    private val nbsp = LifeTileRules.GLUE[0]

    /** Greedy wrap at [width] characters: breaks at plain spaces and "\n", never at a no-break space. */
    private fun laidLines(text: String, width: Int): List<String> = text.split(DotBreak.BREAK).flatMap { para ->
        val out = mutableListOf<String>()
        var cur = ""
        for (w in para.trimEnd(' ').split(' ').flatMap { it.chunked(width) }) {
            cur = when {
                cur.isEmpty() -> w
                cur.length + 1 + w.length <= width -> "$cur $w"
                else -> { out += cur; w }
            }
        }
        out += cur
        out
    }

    private fun lines(text: String, width: Int) =
        laidLines(DotBreak.laid(text, { laidLines(it, width).size }, WakeLineGlue::kept), width).map { it.replace(nbsp, ' ') }

    @Test
    fun theSuggestionWrapsBetweenItsPartsNeverTearingTheTimeAway() {
        // g12 4: the cover read "Suggested from Work at / 09:00 · 1 h 20 commute · 1 h to get ready".
        val line = "Suggested from Work at 09:00 · 1 h 20 commute · 1 h to get ready"
        assertEquals(listOf("Suggested from Work at 09:00", "1 h 20 commute · 1 h to get ready"), lines(line, 36))
    }

    @Test
    fun aLineThatFitsReadsAsWritten() {
        val line = "Alarm set · rings in 8 h"
        assertEquals(listOf(line), lines(line, 40))
    }

    @Test
    fun aLongPartKeepsItsTimeWithItsSmallWord() {
        val part = "Suggested from Quarterly planning review at 09:00"
        val kept = WakeLineGlue.kept(part)
        assertTrue(kept.contains("at${nbsp}09:00"), kept)
        lines("$part · 1 h to get ready", 30).forEach { l -> assertTrue(!l.endsWith(" at"), "a line ends on \"at\": $l") }
    }

    @Test
    fun theTimeRangesAreFound() {
        assertEquals(listOf(20..27), WakeLineGlue.timeRanges("Suggested from Work at 09:00"))
    }

    @Test
    fun theKeptLineReadsAsThePlainLine() {
        val line = "Alarm set · Work at 09:00 with the 1 h 20 commute, 1 h to get ready"
        assertEquals(line, DateGlue.plain(WakeLineGlue.kept(line)))
    }
}
