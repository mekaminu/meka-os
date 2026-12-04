package os.meka.core.domain

/**
 * The Tomorrow sheet's per-task Today · Day after · Edit as one "Move ›" on the task's row opening a sheet (walk-through
 * 2026-12-01 A19: no open chip rows on a page; every one of tomorrow's tasks carried its own sideways row of three
 * pills). The row keeps the task's circle, title and line (a tap on the title still edits it, so Edit needs no pill);
 * "Move ›" on its right opens the sheet, whose two choices each say what they do. A choice moves the task at once, as
 * the chip did, and the sheet closes. The same shape as Shut down's Move ([ShutdownMoveChoiceRules]). Pure.
 */
object TomorrowMoveChoiceRules {
    const val MOVE = "Move"
    const val NOTE = "Or tick it done, or tap its name to change it."

    const val TODAY_LINE = "Brings it to today, at its time while that's still ahead"
    const val DAY_AFTER_LINE = "Puts it on the day after tomorrow, at the same time"

    /** The moves a task of tomorrow's can make, in the order the chips had. */
    val MOVES: List<TaskMove> = listOf(TaskMove.TODAY, TaskMove.DAY_AFTER)

    fun label(m: TaskMove): String = InstantTaskRules.what(m)

    fun line(m: TaskMove): String = when (m) {
        TaskMove.TODAY -> TODAY_LINE
        TaskMove.DAY_AFTER -> DAY_AFTER_LINE
        else -> ""
    }

    /** What a screen reader says for the row's "Move ›": "Move Gym before work. Opens Today or Day after". */
    fun spoken(title: String): String = "$MOVE ${title.trim()}. Opens ${label(TaskMove.TODAY)} or ${label(TaskMove.DAY_AFTER)}"

    /** "Move “Gym before work”": the two moves, none lit (each is an action, not a setting). */
    fun sheet(title: String): NotifyChoiceSheet = NotifyChoiceSheet(
        "$MOVE “${title.trim()}”", NOTE,
        MOVES.map { m -> NotifyChoice(m.name, label(m), line(m), false, "${label(m)}, ${line(m)}") },
    )

    /** True for Today, false for the Day after, null when [name] isn't one of the sheet's choices. */
    fun toToday(name: String): Boolean? = when (name) {
        TaskMove.TODAY.name -> true
        TaskMove.DAY_AFTER.name -> false
        else -> null
    }
}
