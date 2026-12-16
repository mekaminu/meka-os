package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13, g9a 9 and g9b 12: "help sentences on Activity", "gold on
 * Activity; no ⓘ"): Activity opened with "What Navilife did and why.", up to five lines of small print about the AI, the
 * voice and Live, a paragraph over Blocked calls and over Recent calls, and how long things are kept at the foot.
 *
 * All of that is help, so it is behind the title's ⓘ ([info]); the page itself is the week in one line
 * ([ActivityRules.introLine]), Show, the calls and the days. Activity is a page to read: nothing on it waits for him, so
 * **nothing on it is gold** but the ⓘ's ring. Undo, Unblock and a call's own actions are whole pills in ink (the
 * ones that block or delete in the critical colour), Export is a row like Show, and a call's timeline dots are quiet. The Show sheet keeps one gold
 * thing, the dot of what is shown. Both apps draw from here.
 */
object ActivityPageRules {
    /** The ⓘ's first words, and all of them while the log is empty. */
    const val HELP = "What Navilife did and why, newest first: reminders, digests, calendar edits you make here and " +
        "whatever it does for you. Anything that can be taken back has Undo."

    /** The line over how quickly Navilife answers and what it used, in the ⓘ. */
    const val RUNNING = "How it's running:"

    /** Export at the foot: a row like Show's, saying what it saves. */
    val exportRow = ActivityShowRow(ActivityExportRules.LABEL, "Everything, as a spreadsheet", "Export everything in Activity as a spreadsheet")

    /** A call's buttons, Undo and Unblock: never gold. */
    const val ACTION_IS_GOLD = false
    const val CLOSE_IS_GOLD = false
    /** The Show sheet: the name of what is shown is in ink beside its gold dot. */
    const val SHOW_NAME_IS_GOLD = false

    /** The Show sheet's one gold thing: the dot of what is shown. */
    fun showDotIsGold(c: ActivityShowChoice): Boolean = c.lit

    /**
     * Everything the ⓘ says, a paragraph each: what Activity is, what Blocked calls and Recent calls hold while they are
     * on the page, how long things are kept ([kept], null while the log is empty), then what is known of [running] (the AI
     * today, the voice, Live), so none of it sits open on the page.
     */
    fun info(kept: String?, stopped: Boolean, calls: Boolean, running: List<String>): String = buildList {
        add(HELP)
        if (stopped) add("${StoppedCallRules.TITLE}: ${StoppedCallRules.HINT.replaceFirstChar { it.lowercase() }}")
        if (calls) add("${CallLogRules.TITLE}: ${CallLogRules.HINT.replaceFirstChar { it.lowercase() }}.")
        kept?.let { add("$it.") }
        val known = running.filter { it.isNotBlank() }
        if (known.isNotEmpty()) add(RUNNING)
        addAll(known)
    }.joinToString(LifePageRules.PARAGRAPH)
}
