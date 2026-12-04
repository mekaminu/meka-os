package os.meka.core.domain

/**
 * Walk-through 2026-12-01 A19 (g4b 7: "the lesson panel has 9 day chips, an open Rename field, 3 module chips … the
 * selection bar has 9 Plan for… chips"): a held lesson's panel is rows, each opening a sheet whose choices say what they
 * do, and the selection bar is one row. No open chip row or field stays on the page.
 *
 * - **Plan for · Tomorrow ›** opens [planSheet]: the week (each saying where the lesson then shows), Pick a day…, Not
 *   planned, and Plan several together (which starts selecting with this lesson).
 * - **Name · Pivot tables ›** opens [renameSheet], a one-line sheet starting from the name.
 * - **Module · 2 · Core skills ›** (with more than one module) opens [moduleSheet].
 * - The selection bar's **Plan for · Choose a day ›** opens [selectSheet] for the picked lessons.
 *
 * Choice names are [StudyRules.planChips]' keys (an epoch day, [StudyRules.PICK_KEY], [StudyRules.NOT_PLANNED_KEY]) plus
 * [SELECT_KEY]; module choices are the module's name. Nothing new is stored.
 */
object StudyLessonChoiceRules {
    const val NAME_TITLE = "Name"
    const val MODULE_TITLE = "Module"
    const val SELECT_KEY = "several"
    const val PLAN_NOTE = "A planned lesson shows on Today on its day. Syncs with your other devices."
    const val SELECT_LINE = "Pick more lessons, then choose one day for them all"
    const val PICK_LINE = "Any day up to a year ahead, from the calendar"
    const val NOT_PLANNED_LINE = "Stays in the course, on no day"
    const val TODAY_LINE = "Shows on Today now"
    const val TOMORROW_LINE = "In tonight’s Tomorrow sheet, then on Today"
    const val CHOOSE_DAY = "Choose a day"
    const val PICK_FIRST = "Pick lessons first"
    const val MODULE_NOTE = "It keeps its tick and its planned day."
    const val MODULE_HERE = "It’s in this module now"
    const val MODULE_MOVE = "Moves it to the end of this module"
    const val RENAME_LESSON = "Rename lesson"
    const val RENAME_MODULE = "Rename module"
    const val RENAME_NOTE = "Only the name changes; ticks and planned days stay."
    const val SAVE = "Save"
    const val MAX_NAME = 120

    /** Where a lesson planned for [day] shows: "Shows on Today now", "… Tomorrow sheet …", "Shows on Today on Thursday 29 October". */
    fun dayLine(day: Long, today: Long): String = when {
        day <= today -> TODAY_LINE
        day == today + 1 -> TOMORROW_LINE
        else -> "Shows on Today on ${CivilDate.longLabel(day)}"
    }

    private fun line(key: String, today: Long): String = when (key) {
        StudyRules.PICK_KEY -> PICK_LINE
        StudyRules.NOT_PLANNED_KEY -> NOT_PLANNED_LINE
        else -> key.toLongOrNull()?.let { dayLine(it, today) } ?: ""
    }

    private fun choices(chips: List<StudyChip>, today: Long): List<NotifyChoice> = chips.map { c ->
        val l = line(c.key, today)
        NotifyChoice(c.key, c.label, l, c.on, "${c.label}, $l" + if (c.on) ", chosen" else "")
    }

    /** "Plan for · Tomorrow ›", "Plan for · Not planned ›" (a day gone by reads as where it rolled to). */
    fun planRow(plannedDay: Long?, today: Long): NotifyChoiceRow {
        val value = plannedDay?.let { StudyRules.plannedLabel(maxOf(it, today), today) } ?: StudyRules.NOT_PLANNED
        return NotifyChoiceRow(StudyRules.PLAN_FOR, value, "${StudyRules.PLAN_FOR}, $value. Opens the choices")
    }

    /** The week, Pick a day…, Not planned (once planned) and Plan several together, each saying what it does. */
    fun planSheet(title: String, plannedDay: Long?, today: Long): NotifyChoiceSheet = NotifyChoiceSheet(
        "Plan “$title” for",
        PLAN_NOTE,
        choices(StudyRules.planChips(today, plannedDay), today) +
            NotifyChoice(SELECT_KEY, StudyRules.SELECT, SELECT_LINE, false, "${StudyRules.SELECT}, $SELECT_LINE"),
    )

    /** The selection bar's one row: "Plan for · Choose a day ›", or "Pick lessons first" (dimmed) with none picked. */
    fun selectRow(n: Int): NotifyChoiceRow {
        val value = if (n == 0) PICK_FIRST else CHOOSE_DAY
        return NotifyChoiceRow(StudyRules.PLAN_FOR, value, if (n == 0) "${StudyRules.PLAN_FOR}, $PICK_FIRST" else "Plan ${lessons(n)} for a day. Opens the choices")
    }

    /** The week, Pick a day… and Not planned for [n] picked lessons. */
    fun selectSheet(n: Int, today: Long): NotifyChoiceSheet =
        NotifyChoiceSheet("Plan ${lessons(n)} for", PLAN_NOTE, choices(StudyRules.selectChips(today), today))

    private fun lessons(n: Int) = if (n == 1) "1 lesson" else "$n lessons"

    fun nameRow(name: String): NotifyChoiceRow = NotifyChoiceRow(NAME_TITLE, name, "$NAME_TITLE, $name. Opens a sheet to rename it")

    fun moduleRow(module: String): NotifyChoiceRow = NotifyChoiceRow(MODULE_TITLE, module, "$MODULE_TITLE, $module. Opens the choices to move it")

    /** Every module of the course, the lesson's own lit. */
    fun moduleSheet(title: String, modules: List<String>, current: String): NotifyChoiceSheet = NotifyChoiceSheet(
        "Move “$title” to",
        MODULE_NOTE,
        modules.map { m ->
            val here = m == current
            val l = if (here) MODULE_HERE else MODULE_MOVE
            NotifyChoice(m, m, l, here, "$m, $l" + if (here) ", chosen" else "")
        },
    )

    /** The one-line rename sheet for a lesson (or, with [module], a module) called [name]. */
    fun renameSheet(name: String, module: Boolean = false): GoalAddSheet = GoalAddSheet(
        title = if (module) RENAME_MODULE else RENAME_LESSON,
        hint = name,
        spokenHint = "New name for $name",
        note = RENAME_NOTE,
        addLabel = SAVE,
    )

    /** Save is lit once something with a letter or digit is typed that differs from [name]. */
    fun canRename(name: String, typed: String): Boolean {
        val t = typed.trim()
        return t.any { it.isLetterOrDigit() } && t != name.trim() && t.length <= MAX_NAME
    }
}
