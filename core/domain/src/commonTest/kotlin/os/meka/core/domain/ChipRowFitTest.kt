package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.math.abs

class ChipRowFitTest {
    // All · Decide 2 · Reply 4 · FYI 4 · Mail 138 at caption size on the closed Fold, roughly.
    private val needsYou = listOf(18f, 52f, 45f, 34f, 56f)

    @Test
    fun aRowWithRoomKeepsItsFullPadding() {
        assertEquals(16f, ChipRowFit.pad(needsYou, 600f, 8f, 16f, 8f))
    }

    @Test
    fun theClosedFoldsRowGivesUpPaddingSoMailStaysOnTheLine() {
        // 205 of words + 32 of gaps in 320 leaves 83: 8.3 a side, so all five chips share the line.
        val pad = ChipRowFit.pad(needsYou, 320f, 8f, 16f, 8f)!!
        assertTrue(abs(pad - 8.3f) < 0.01f, "pad $pad")
        val row = needsYou.sumOf { (it + 2 * pad).toDouble() }.toFloat() + 8f * 4
        assertTrue(abs(row - 320f) < 0.01f, "row $row")
        assertEquals(listOf(5), ChipRowFit.lines(needsYou.map { it + 2 * pad }, 320f, 8f))
    }

    @Test
    fun aShortChipKeepsAWholeTargetAndTheOthersGiveUpTheirPadding() {
        // "All" stays 48 wide and the other four share what's left: 48 + 187 + 32 of gaps leaves 53 in 320, 6.6 a side,
        // under 8, so it wraps; in 340 it leaves 73, 9.125 a side.
        assertNull(ChipRowFit.pad(needsYou, 320f, 8f, 16f, 8f, minChip = 48f))
        val pad = ChipRowFit.pad(needsYou, 340f, 8f, 16f, 8f, minChip = 48f)!!
        assertTrue(abs(pad - 9.125f) < 0.01f, "pad $pad")
        assertEquals(48f, ChipRowFit.width(18f, pad, 48f))
        val row = needsYou.sumOf { ChipRowFit.width(it, pad, 48f).toDouble() }.toFloat() + 32f
        assertTrue(abs(row - 340f) < 0.01f, "row $row")
    }

    @Test
    fun aRowThatCantFitAtTheLeastPaddingWraps() {
        assertNull(ChipRowFit.pad(needsYou, 280f, 8f, 16f, 8f))
    }

    @Test
    fun aLoneLastChipTakesItsNeighbourWithIt() {
        val chips = needsYou.map { it + 16f }
        // Greedy at 280: 34+68+61+50 + 3 gaps = 237, Mail (72) wouldn't fit → [4, 1]; balanced → [3, 2].
        assertEquals(listOf(3, 2), ChipRowFit.lines(chips, 280f, 8f))
    }

    @Test
    fun twoChipsAlreadyOnTheLastLineStayPut() {
        assertEquals(listOf(2, 2), ChipRowFit.lines(listOf(100f, 100f, 100f, 100f), 220f, 8f))
    }

    @Test
    fun aLineOfTwoKeepsItsChipsWhenTheLastIsAlone() {
        // Taking one of two would only leave a different chip alone.
        assertEquals(listOf(2, 1), ChipRowFit.lines(listOf(100f, 100f, 100f), 220f, 8f))
    }

    @Test
    fun aChipWiderThanTheLineSitsAlone() {
        assertEquals(listOf(1, 1), ChipRowFit.lines(listOf(300f, 50f), 200f, 8f))
        assertEquals(emptyList(), ChipRowFit.lines(emptyList(), 200f, 8f))
    }
}
