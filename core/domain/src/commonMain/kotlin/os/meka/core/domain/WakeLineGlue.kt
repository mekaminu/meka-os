package os.meka.core.domain

/**
 * The wake alarm's line laid for the screen (found and fixing week 10, A7, g12 4: on the cover, Shut down's line read
 * "Suggested from Work at / 09:00 · 1 h 20 commute · 1 h to get ready", the time torn from what it times). Each " · "
 * part is held whole while it is no longer than [LoneWordGlue.PART_MAX], with its dot held to it, so laid at its dots
 * ([DotBreak]) the line wraps between parts and drops the dot there: "Suggested from Work at 09:00 / 1 h 20 commute ·
 * 1 h to get ready". A longer part keeps a time with its small word ("at 09:00", "by 08:30") and otherwise wraps as
 * [LoneWordGlue.measured]. Non-AI, pure; only for words drawn on screen (Ask and spoken lines keep plain spaces).
 */
object WakeLineGlue {
    private val NBSP = LifeTileRules.GLUE[0]

    /** A clock time with the small word that leads it: "at 09:00", "from 18:30", "by 8:15". */
    private val TIME_LED = Regex("\\b(at|from|by|until|till|before|after) (\\d{1,2}:\\d{2})\\b")

    fun kept(line: String): String {
        val parts = DateGlue.plain(line).trimEnd().split(" · ")
        return parts.mapIndexed { i, p ->
            val whole = if (p.length <= LoneWordGlue.PART_MAX) p.replace(' ', NBSP) else LoneWordGlue.measured(timesHeld(p))
            if (i < parts.lastIndex) whole + NBSP + "·" else whole
        }.joinToString(" ")
    }

    /** [part] with each time held to its small word. */
    fun timesHeld(part: String): String = TIME_LED.replace(part) { it.value.replace(' ', NBSP) }

    /** The ranges in [line] (plain or kept) of each time and its small word, for a screen test that checks none wraps. */
    fun timeRanges(line: String): List<IntRange> = TIME_LED.findAll(DateGlue.plain(line)).map { it.range }.toList()
}
