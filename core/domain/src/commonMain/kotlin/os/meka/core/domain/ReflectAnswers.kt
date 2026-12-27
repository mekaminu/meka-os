package os.meka.core.domain

/**
 * Walk-through 2026-12-01 A19 (g4c 9: "the reflect form shows three open 'A line or two…' fields, each with a suggestion
 * chip row under it"): the form is three rows, one per question, each saying what is written ("Not written · 4 ideas",
 * the first words, or "2 lines") and opening a sheet with the field and the week's ideas, one a line; Also keep in Wins
 * is a row too (On / Off). Nothing is kept until the form's Save; the sheet's Done only carries the words back.
 */
object ReflectAnswerRules {
    const val NOT_WRITTEN = "Not written"
    const val HINT = "A line or two…"
    const val DONE = "Done"
    const val IDEAS = "IDEAS FROM YOUR WEEK"
    const val NOTE = "Kept when you tap Save on the reflection. An idea goes in as its own line."
    const val ON = "On"
    const val OFF = "Off"
    const val KEEP_WINS_ON = "What went well also goes in this week's Wins"
    const val KEEP_WINS_OFF = "Only the reflection keeps what went well"
    /**
     * How much of a one-line answer the row shows before "…". Found and fixing week 10, A2 (g07 4): the answer reads under
     * its question with the row's whole width and up to two lines, so 18 characters ("Shipped the relea…" with half the
     * row empty) became 60, cut at a word.
     */
    const val PREVIEW = 60

    private fun lines(text: String): List<String> = text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }

    /** What a question's row shows on its right: "Not written · 4 ideas", "Shipped the release notes a day early", "2 lines". */
    fun value(text: String, ideas: Int): String {
        val ls = lines(text)
        return when {
            ls.isEmpty() -> if (ideas > 0) "$NOT_WRITTEN · ${ShutdownRules.count(ideas, "idea")}" else NOT_WRITTEN
            ls.size > 1 -> "${ls.size} lines"
            ls[0].length <= PREVIEW -> ls[0]
            else -> cutAtWord(ls[0]) + "…"
        }
    }

    /** The first [PREVIEW] − 1 characters, ending on a whole word when one ends in the second half. */
    private fun cutAtWord(line: String): String {
        val head = line.take(PREVIEW - 1)
        val space = head.lastIndexOf(' ')
        val cut = if (line.getOrNull(PREVIEW - 1) != ' ' && space >= PREVIEW / 2) head.take(space) else head
        return cut.trimEnd().trimEnd(',', ';', ':', '·', '-', '–').trimEnd()
    }

    /** A question's row: the question on the left, [value] on the right; a screen reader hears the whole answer. */
    fun row(prompt: String, text: String, ideas: Int): NotifyChoiceRow {
        val ls = lines(text)
        val heard = if (ls.isEmpty()) value(text, ideas) else ls.joinToString(", ")
        return NotifyChoiceRow(prompt, value(text, ideas), "$prompt, $heard. Opens a sheet to write it")
    }

    /** The sheet a question's row opens: the question as its title, the field, the note, Close · Done. */
    fun sheet(prompt: String): GoalAddSheet = GoalAddSheet(
        title = prompt,
        hint = HINT,
        spokenHint = prompt,
        note = NOTE,
        addLabel = DONE,
    )

    /** Whether [idea] is already one of [text]'s lines (the same words, case and punctuation aside). */
    fun added(text: String, idea: String): Boolean = lines(text).any { WinRules.key(it) == WinRules.key(idea) }

    /** "+ Shipped the release notes a day early", or "✓ …" once it is in. */
    fun ideaLabel(text: String, idea: String): String = (if (added(text, idea)) "✓ " else "+ ") + idea

    fun ideaSpoken(text: String, idea: String): String = if (added(text, idea)) "$idea, added" else "Add $idea"

    /** Done is lit while the words fit; blank clears the answer. */
    fun canDone(typed: String): Boolean = typed.length <= ReflectionRules.MAX_FIELD

    /** Also keep in Wins as a row: "On" / "Off"; a tap turns it over. */
    fun keepWinsRow(on: Boolean): NotifyChoiceRow = NotifyChoiceRow(
        ReviewPageGold.KEEP_WINS,
        if (on) ON else OFF,
        "${ReviewPageGold.KEEP_WINS}, ${if (on) ON else OFF}. ${if (on) KEEP_WINS_ON else KEEP_WINS_OFF}. Tap to turn ${if (on) "off" else "on"}",
    )
}
