package os.meka.core.domain

/**
 * The one way a length of time reads on a screen (walk-through 2026-11-22, g4a 18: the Day list said "1h 30m" and
 * "15m", Study "1 h" and "40 min", the Calendar "5.5 h"). Under an hour "40 min"; whole hours "2 h"; otherwise
 * "1 h 30", "1 h 05", as Study, the week ahead and the event sheet already wrote it.
 */
object DurationLabel {
    fun of(minutes: Int): String {
        val m = minutes.coerceAtLeast(0)
        val h = m / 60
        val r = m % 60
        return when {
            h == 0 -> "$r min"
            r == 0 -> "$h h"
            else -> "$h h ${r.toString().padStart(2, '0')}"
        }
    }

    private val HOURS = Regex("(\\d+) h(?: (\\d{2}))?(?!\\w)")
    private val MINUTES = Regex("(\\d+) min(?!\\w)")

    /** Screen readers: every length in [text] in words, "1 h 30 planned, 15 min free" → "1 hour 30 minutes planned, 15 minutes free". */
    fun spokenIn(text: String): String = text
        .replace(HOURS) { m ->
            val h = m.groupValues[1]
            val r = m.groupValues[2].toIntOrNull() ?: 0
            "$h hour${if (h == "1") "" else "s"}" + if (r > 0) " $r minute${if (r == 1) "" else "s"}" else ""
        }
        .replace(MINUTES) { m -> "${m.groupValues[1]} minute${if (m.groupValues[1] == "1") "" else "s"}" }
}
