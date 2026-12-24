package os.meka.core.domain

/**
 * Found and fixing week 5, A12 (the snackbar over half-visible text): the undo bar ("Done · archived at Navilife's next
 * check  Undo") floated over a page's list with a gap all round it, so a cut line of the card under it showed in that
 * gap and above the bar. The bar now sits on a backdrop of the page's own colour: solid from the bar's gap down, fading
 * in over [BACKDROP_FADE_DP] above it, so whatever scrolls under it dissolves instead of reading as sliced.
 */
object UndoBarRules {
    /** How tall the fade above the bar's solid backdrop is: about one meta line and its gap. */
    const val BACKDROP_FADE_DP = 24

    /** How opaque the backdrop is [yDp] below its top edge (0 at the top, whole from the end of the fade down). */
    fun backdropAlpha(yDp: Float): Float = (yDp / BACKDROP_FADE_DP).coerceIn(0f, 1f)
}

/**
 * Found and fixing week 9, A13 (g01 12, g19 17): on the cover screen the undo bar's line ("Removed Travel / insurance
 * from To pack", "Done · Pay the / council tax") wrapped mid-name and toasts ran to two or three lines of loose words.
 * A toast that fits one line reads exactly as written; one that wraps is laid at its dots ([DotBreak], each line one
 * part, the dot dropped) with this glue, which holds the thing it names together: a quoted name ("Deleted “Call the
 * garage”"), or the name after "Removed", "Deleted", "Sent to", "Not done", "Added", "Noted" or "Booked" up to "from",
 * "to", "and its", "for" or "on". A name longer than [LONGEST_NAME] is left free (it must wrap anyway). Non-AI, pure; only for
 * words drawn on screen.
 */
object UndoLineRules {
    /** The longest name held whole: under a cover line of the bar (about 34 characters at the bar's size). */
    const val LONGEST_NAME = 28

    private val NBSP = LifeTileRules.GLUE[0]
    private val LEADS = listOf("Removed ", "Deleted ", "Sent to ", "Not done ", "Added ", "Noted ", "Booked ")
    private val STOPS = listOf(" from ", " to ", " and its ", " for ", " on ")
    private val QUOTED = Regex("“([^”]+)”")

    private fun held(s: String) = s.replace(' ', NBSP)

    /** [part] with the name it carries held whole (no-break spaces), or [part] as it is when it names nothing short. */
    fun named(part: String): String {
        if (QUOTED.containsMatchIn(part)) {
            return QUOTED.replace(part) { m -> if (m.groupValues[1].length <= LONGEST_NAME) "“${held(m.groupValues[1])}”" else m.value }
        }
        val lead = LEADS.firstOrNull { part.startsWith(it) } ?: return part
        val rest = part.substring(lead.length)
        val end = STOPS.mapNotNull { s -> rest.indexOf(s).takeIf { it > 0 } }.minOrNull() ?: rest.length
        val name = rest.substring(0, end)
        if (name.length > LONGEST_NAME || ' ' !in name) return part
        return lead + held(name) + rest.substring(end)
    }

    /** The glue a wrapping toast is laid with: its name held ([named]), then the usual holds ([LoneWordGlue.measured]). */
    fun glue(part: String): String = LoneWordGlue.measured(named(part))

    /**
     * The toast as drawn at a width [lineCount] measures: as written when it fits one line, else laid at its dots with
     * [glue] (read back whole with [DotBreak.plain]).
     */
    fun laid(line: String, lineCount: (String) -> Int): String =
        if (lineCount(line) <= 1) line else DotBreak.laid(line, lineCount, ::glue)
}
