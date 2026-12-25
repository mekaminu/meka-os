package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FaintMarksTest {
    @Test
    fun darkMovesRingsAndDotsTowardTheTertiaryInkLightKeepsItsOwn() {
        assertEquals(0.25f, FaintMarks.ringTrackToward(dark = true))
        assertEquals(0f, FaintMarks.ringTrackToward(dark = false))
        assertEquals(0.55f, FaintMarks.emptyDotToward(dark = true))
        assertEquals(0.5f, FaintMarks.emptyDotToward(dark = false))
        assertTrue(FaintMarks.emptyDotToward(true) > FaintMarks.ringTrackToward(true), "a small dot needs more than a ring")
    }

    @Test
    fun theWhyLineIsNotTheThirdGrey() = assertFalse(FaintMarks.ACTIVITY_WHY_IS_TERTIARY)

    @Test
    fun contrastIsSymmetricAndOneForTheSameInk() {
        assertEquals(1.0, FaintMarks.contrast(0.2, 0.2))
        assertEquals(FaintMarks.contrast(0.0, 1.0), FaintMarks.contrast(1.0, 0.0))
        assertTrue(kotlin.math.abs(FaintMarks.contrast(0.0, 1.0) - 21.0) < 1e-9)
    }
}
