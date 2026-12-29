package os.meka.core.domain

/**
 * Goals with habits, step 2 (Meka 2026-12-29: "a weekly habit that runs until a number is reached"): a habit may carry
 * an end, a last day ([HabitFields.UNTIL_DAY]) or its goal's number ([HabitFields.UNTIL_X100]). Once it is reached the
 * habit finishes by itself (lifecycle DONE, so it leaves Habits, Today and Goals) and Activity says so in one line
 * ([Goals.finishReachedHabits]); it never just disappears. A last day runs through that day and finishes the day after.
 * Counted, never guessed: no AI.
 */

/** The goal a habit could run towards the number of: its title, number and where it stands. */
data class HabitUntilGoal(val goalTitle: String, val targetX100: Long, val unit: String, val currentX100: Long)

/** What a "Runs until" choice sets: [day] the last day, or [x100] the goal's number; both null for no end. */
data class HabitUntilPick(val day: Long?, val x100: Long?)

/** A habit that just finished by itself, for its Activity line. */
data class HabitFinished(val habitId: String, val title: String, val byNumber: Boolean, val detail: String)

object HabitUntilRules {
    const val HEAD = "Runs until"
    const val NONE = "NONE"
    const val MONTH = "MONTH"
    const val DAYS_30 = "DAYS30"
    const val GOAL = "GOAL"
    /** The end already set when it is none of the other choices (a date picked on another day). */
    const val KEEP = "KEEP"
    const val NO_END = "No end"
    const val NOTE = "When it's reached the habit finishes by itself and Activity says so. The days you ticked stay."
    const val SOURCE = "habits"
    const val WHY = "Why: you set it to run until then"
    const val BY_DATE = "date"
    const val BY_NUMBER = "number"

    /** "Wed 31 Dec", "Get fitter reaches 100 km", or "No end". */
    fun value(untilDay: Long?, untilX100: Long?, goal: HabitUntilGoal?): String = when {
        untilX100 != null && goal != null -> "${goal.goalTitle} reaches ${GoalMetricRules.format(untilX100, goal.unit)}"
        untilDay != null -> CivilDate.shortLabel(untilDay)
        else -> NO_END
    }

    /** "Until Wed 31 Dec", "Until Get fitter reaches 100 km"; null with no end. */
    fun line(untilDay: Long?, untilX100: Long?, goal: HabitUntilGoal?): String? =
        value(untilDay, untilX100, goal).takeIf { it != NO_END }?.let { "Until $it" }

    fun row(r: HabitBoardRow): NotifyChoiceRow {
        val v = value(r.untilDay, r.untilX100, r.untilGoal)
        return NotifyChoiceRow(HEAD, v, "${r.name}, ${HEAD.lowercase()}: $v. Opens its choices")
    }

    /** The last day of [today]'s month. */
    fun monthEnd(today: Long): Long = GoalRules.horizonEnd(GoalHorizon.MONTH, today) ?: today

    /** Thirty days counting today. */
    fun in30(today: Long): Long = today + 29

    /** The goal's number is a choice only while it is still to reach. */
    private fun goalOpen(g: HabitUntilGoal?): Boolean = g != null && g.targetX100 > 0 && g.currentX100 < g.targetX100

    fun sheet(r: HabitBoardRow, today: Long): NotifyChoiceSheet {
        val month = monthEnd(today)
        val days30 = in30(today)
        val noneLine = "Keeps going until you remove it"
        fun dayLine(d: Long) = "Its last day is ${CivilDate.shortLabel(d)}, then it finishes"
        val choices = mutableListOf(NotifyChoice(NONE, NO_END, noneLine, r.untilDay == null && r.untilX100 == null, "$NO_END, $noneLine"))
        val keep = when {
            r.untilX100 != null && r.untilGoal != null && r.untilX100 != r.untilGoal.targetX100 -> true
            r.untilX100 == null && r.untilDay != null && r.untilDay != month && r.untilDay != days30 -> true
            else -> false
        }
        if (keep) {
            val v = value(r.untilDay, r.untilX100, r.untilGoal)
            val l = if (r.untilX100 != null) "Finishes when it's reached" else dayLine(r.untilDay!!)
            choices += NotifyChoice(KEEP, v, l, true, "$v, $l")
        }
        val m = "End of this month"
        choices += NotifyChoice(MONTH, m, dayLine(month), r.untilX100 == null && r.untilDay == month, "$m, ${dayLine(month)}")
        val t = "30 days"
        choices += NotifyChoice(DAYS_30, t, dayLine(days30), r.untilX100 == null && r.untilDay == days30 && days30 != month, "$t, ${dayLine(days30)}")
        val g = r.untilGoal
        if (g != null && (goalOpen(g) || r.untilX100 == g.targetX100)) {
            val label = "${g.goalTitle} reaches ${GoalMetricRules.format(g.targetX100, g.unit)}"
            val l = "Now ${GoalMetricRules.format(g.currentX100, g.unit)}; it finishes when the goal's number gets there"
            choices += NotifyChoice(GOAL, label, l, r.untilX100 == g.targetX100, "$label, $l")
        }
        return NotifyChoiceSheet("${r.name}: ${HEAD.lowercase()}", NOTE, choices)
    }

    /** What a choice sets; null when the name isn't a choice or is already in force (nothing to save). */
    fun named(r: HabitBoardRow, name: String, today: Long): HabitUntilPick? {
        val pick = when (name) {
            NONE -> HabitUntilPick(null, null)
            MONTH -> HabitUntilPick(monthEnd(today), null)
            DAYS_30 -> HabitUntilPick(in30(today), null)
            GOAL -> r.untilGoal?.takeIf { it.targetX100 > 0 }?.let { HabitUntilPick(null, it.targetX100) } ?: return null
            else -> return null
        }
        return if (pick.day == r.untilDay && pick.x100 == r.untilX100) null else pick
    }

    /** The bar's line after a choice: "Runs until Wed 31 Dec", "No end". */
    fun savedLine(pick: HabitUntilPick, goal: HabitUntilGoal?): String =
        line(pick.day, pick.x100, goal)?.let { "Runs ${it.replaceFirstChar { c -> c.lowercase() }}" } ?: NO_END

    // ---- Finishing ----

    /** Finished by date: today is past its last day. */
    fun dateReached(untilDay: Long?, today: Long): Boolean = untilDay != null && today > untilDay

    /** Finished by number: the goal's number has reached the habit's end. */
    fun numberReached(untilX100: Long?, currentX100: Long?): Boolean =
        untilX100 != null && untilX100 > 0 && currentX100 != null && currentX100 >= untilX100

    fun activityId(habitId: String): String = "hf" + ActivityRules.fnv64("habit-finished:$habitId")

    fun summary(title: String): String = "Finished a habit: $title"

    fun dateDetail(untilDay: Long): String = "Its last day was ${CivilDate.shortLabel(untilDay)}"

    fun numberDetail(goalTitle: String, x100: Long, unit: String): String = "$goalTitle reached ${GoalMetricRules.format(x100, unit)}"
}
