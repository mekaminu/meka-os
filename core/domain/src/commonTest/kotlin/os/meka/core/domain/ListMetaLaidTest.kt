package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Found and fixing week 10, A7 (g13 9): Lists' Money dates line and the train queue's podcast line are laid at their dots
 * with [LoneWordGlue.partHeld], so the cover never reads "… · dates / only" or "… · opens in your / podcast app".
 */
class ListMetaLaidTest {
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
        laidLines(DotBreak.laid(text, { laidLines(it, width).size }, LoneWordGlue::partHeld), width).map { it.replace(nbsp, ' ') }

    @Test
    fun moneyDatesSummaryNeverLeavesOnlyAlone() {
        val summary = MoneyDateRules.view(emptyList(), 20_000).summary
        assertEquals("Tax, ISA, contracts and pension · dates only", summary)
        val laid = lines(summary, 38)
        assertEquals(listOf("Tax, ISA, contracts and pension", "Dates only"), laid)
        assertEquals(summary, DotBreak.plain(DotBreak.laid(summary, { laidLines(it, 38).size }, LoneWordGlue::partHeld)))
    }

    @Test
    fun thePodcastLineWrapsBetweenItsParts() {
        val item = QueueItem("p1", "https://open.spotify.com/episode/abc", "The commute show", QueueKind.PODCAST, "open.spotify.com", 1L, 0L)
        val meta = QueueRules.row(item).meta
        assertEquals("open.spotify.com · Podcast · opens in your podcast app", meta)
        val laid = lines(meta, 40)
        assertEquals(listOf("open.spotify.com · Podcast", "opens in your podcast app"), laid)
        laid.forEach { l -> assertTrue(!l.endsWith("your") && l != "podcast app", "split inside a part: $laid") }
    }

    @Test
    fun aLineThatFitsReadsWhole() {
        assertEquals(listOf("bbc.co.uk · Article"), lines("bbc.co.uk · Article", 40))
    }
}
