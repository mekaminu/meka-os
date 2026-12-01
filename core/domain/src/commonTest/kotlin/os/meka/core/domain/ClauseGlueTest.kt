package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class ClauseGlueTest {
    private val nb = LifeTileRules.GLUE

    @Test fun aDateAndATimeEachGoDownWhole() {
        // Walk-through 2026-12-01, A3: "Sat 24 Oct, 12:00–1 / 6:00" — it may now break only at the comma.
        val kept = ClauseGlue.kept("Sat 24 Oct, 12:00–16:00")
        assertEquals("Sat${nb}24${nb}Oct, 12:00–16:00", kept)
        assertEquals(1, kept.count { it == ' ' })
        assertEquals("Sat 24 Oct, 12:00–16:00", DateGlue.plain(kept))
    }

    @Test fun threeClausesBreakOnlyAtTheirCommas() {
        assertEquals("Fri${nb}6${nb}Nov, 09:00, the${nb}school${nb}hall", ClauseGlue.kept("Fri 6 Nov, 09:00, the school hall"))
    }

    @Test fun noCommaOrALongClauseReadsAsMeasured() {
        for (v in listOf("the school hall", "Bring cakes for the cake stall; no parking at school",
            "Bring cakes for the cake stall and some plates, no parking")) {
            assertEquals(LoneWordGlue.measured(v), ClauseGlue.kept(v))
        }
    }

    @Test fun rangesAreEachClause() {
        val line = "Sat 24 Oct, 12:00–16:00"
        assertEquals(listOf(0..9, 12..22), ClauseGlue.ranges(line))
        assertEquals(listOf(0..9, 12..22), ClauseGlue.ranges(ClauseGlue.kept(line)))
        assertEquals(emptyList(), ClauseGlue.ranges("the school hall"))
    }
}
