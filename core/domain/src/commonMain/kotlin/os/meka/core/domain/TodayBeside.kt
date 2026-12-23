package os.meka.core.domain

/**
 * Today beside its approved calmer mockup (docs/design/today/today-calmer.dc.html; quality gate (2), the design check,
 * 2026-10-29): what the side-by-side render showed, shared by the Fold and the Mac so the two can't drift.
 *
 * - The mockup counts the open tasks in the section label ("ANYTIME TODAY · 4").
 * - A task row is the 48 dp touch target and no taller (the Fold's were 60 dp: the 44 dp tick plus 8 dp above and
 *   below, then the list's 8 dp gap), with a hairline between rows.
 * - Up next's quiet pills (Break it down, Tomorrow, Open) sit a step lighter than the card, not darker.
 */
object TodayBesideRules {
    /** The label over Today's tasks with no time: "Anytime today · 4", or just "Anytime today" with none open. */
    fun anytimeLabel(openCount: Int): String = if (openCount > 0) "$ANYTIME · $openCount" else ANYTIME

    /** A hairline under every Anytime row but the last (the mockup's 1 px rule between rows). */
    fun dividerAfter(index: Int, count: Int): Boolean = index in 0 until count - 1

    /** A task row's height in dp with a one-line title: the touch target, nothing added. */
    const val ROW_DP = 48

    /** The quality gate's allowance over [ROW_DP] for a one-line title with its meta line under it. */
    const val ROW_WITH_LINE_MAX_DP = 52

    const val ANYTIME = "Anytime today"

    /**
     * Found and fixing week 9, A11 slice 5 (g09 5): on the open Fold the Anytime tasks sat loose on the page beside the
     * Schedule's card, with "+ Add tasks for today" a bare line under them. Now they are one raised card, drawn row by
     * row as the Schedule's ([ScheduleCardRules.edge]): each task a row, a hairline between, and the add line the card's
     * last row. Only beside the Schedule ([split]); the folded cover keeps the calmer mockup's open list.
     */
    fun anytimeInCard(split: Boolean): Boolean = split

    /** How many rows the Anytime card holds: the tasks and the add line under them. */
    fun anytimeCardCount(tasks: Int): Int = tasks + 1

    /** Which corners task [index] of [tasks] rounds; the add line is row [tasks], the card's last. */
    fun anytimeEdge(index: Int, tasks: Int): CardEdge = ScheduleCardRules.edge(index, anytimeCardCount(tasks))
}

/**
 * A task's length as Today, the Schedule and the agenda say it (found and fixing week 9, A11 slice 5, g09 5: "120 min"
 * under a task read as a sum to do): under an hour in minutes, from an hour in hours: "45 min", "1 h", "1 h 30", "2 h".
 */
object TaskLengthRules {
    fun label(minutes: Int): String = when {
        minutes < 60 -> "$minutes min"
        minutes % 60 == 0 -> "${minutes / 60} h"
        else -> "${minutes / 60} h ${(minutes % 60).toString().padStart(2, '0')}"
    }
}
