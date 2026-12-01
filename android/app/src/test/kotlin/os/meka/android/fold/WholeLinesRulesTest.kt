package os.meka.android.fold

import androidx.compose.ui.unit.Constraints
import kotlin.test.Test
import kotlin.test.assertEquals

/** Walk-through 2026-12-01 A3: the bedside card shows only the lines that fit whole. */
class WholeLinesRulesTest {
    @Test fun allFitWhenThereIsRoom() = assertEquals(3, WholeLinesRules.fits(listOf(40, 30, 30), 4, 200))
    @Test fun theLastLineGoesRatherThanBeingCut() = assertEquals(2, WholeLinesRules.fits(listOf(40, 30, 30), 4, 100))
    @Test fun exactlyFullKeepsThemAll() = assertEquals(3, WholeLinesRules.fits(listOf(40, 30, 30), 4, 108))
    @Test fun theFirstLineAlwaysShows() = assertEquals(1, WholeLinesRules.fits(listOf(40, 30), 4, 10))
    @Test fun unboundedShowsAll() = assertEquals(2, WholeLinesRules.fits(listOf(40, 30), 4, Constraints.Infinity))
    @Test fun noLines() = assertEquals(0, WholeLinesRules.fits(emptyList(), 4, 100))
}
