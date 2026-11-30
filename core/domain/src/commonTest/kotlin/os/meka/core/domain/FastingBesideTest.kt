package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FastingBesideTest {
    @Test
    fun goalOnRowRoundsToTheNearestHalfHour() {
        assertEquals("6½ h short", FastingBesideRules.goalOnRow("6 h 30 short"))
        assertEquals("12 h short", FastingBesideRules.goalOnRow("12 h 05 short"))
        assertEquals("6 h short", FastingBesideRules.goalOnRow("6 h 14 short"))
        assertEquals("6½ h short", FastingBesideRules.goalOnRow("6 h 15 short"))
        assertEquals("7 h short", FastingBesideRules.goalOnRow("6 h 45 short"))
        assertEquals("6 h short", FastingBesideRules.goalOnRow("6 h short"))
        assertEquals("40 min short", FastingBesideRules.goalOnRow("40 min short"))
        assertEquals("on goal", FastingBesideRules.goalOnRow("on goal"))
    }

    @Test
    fun goalOnRowFromTheScreensOwnWords() {
        val goal = FastingScreenRules.goalWord(plannedMs = 16 * 3_600_000L, actualMs = (9 * 60 + 30) * 60_000L)
        assertEquals("6 h 30 short", goal)
        // The row adds up: 9 h 30 of a 16 h goal is 6½ h short (walk-through 2026-11-02 A14).
        assertEquals("6½ h short", FastingBesideRules.goalOnRow(goal))
    }

    @Test
    fun spokenSaysTheGoalInFull() {
        val row = FastingHistoryRow("f1", "Sat 17 → Sun 18", "9 h 30", "6 h 30 short", onGoal = false)
        assertEquals("Sat 17 to Sun 18, 9 hours 30 minutes, 6 hours 30 minutes short", FastingBesideRules.spoken(row))
    }

    @Test
    fun theMockupsSizes() {
        assertEquals(28, FastingBesideRules.TITLE_SP)
        assertEquals(46, FastingBesideRules.TIME_SP)
        assertEquals(48, FastingBesideRules.ROW_DP)
        assertTrue(FastingBesideRules.ROW_MAX_DP in FastingBesideRules.ROW_DP..FastingBesideRules.ROW_DP + 4)
        assertEquals(0, FastingBesideRules.ROW_GAP_DP % 8)
    }
}
