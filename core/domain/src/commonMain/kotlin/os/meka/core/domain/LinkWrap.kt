package os.meka.core.domain

/**
 * How a pasted link is drawn where it wraps (walk-through week 9, A5, g11 6: Add a link's field read
 * "…/news/strike" over "-2"). Android breaks a link before its hyphens as well as at its slashes and dots, so a slug's
 * words ("strike-2", "how-to-save") came apart with a hyphen starting the next line. Inside a link each hyphen is drawn
 * as a non-breaking hyphen, one character for one, so the field's cursor and selection still line up and only what is
 * drawn changes: a link wraps at its slashes and dots, never inside a word. What is typed and kept is never changed.
 */
object LinkWrapRules {
    /** U+2011, drawn as a hyphen; no line may break on either side of it. */
    const val HELD_HYPHEN: Char = '\u2011'

    /** True for a run of text with no spaces that reads as a link (a scheme's "://", or starting "www."). */
    fun isLink(word: String): Boolean = "://" in word || word.startsWith("www.", ignoreCase = true)

    /** [text] as drawn: every hyphen inside a link held; other words, spaces and line breaks as typed. Same length. */
    fun shown(text: String): String {
        if ('-' !in text) return text
        val out = StringBuilder(text.length)
        var start = 0
        while (start < text.length) {
            if (text[start].isWhitespace()) { out.append(text[start]); start++; continue }
            var end = start
            while (end < text.length && !text[end].isWhitespace()) end++
            val word = text.substring(start, end)
            out.append(if (isLink(word)) word.replace('-', HELD_HYPHEN) else word)
            start = end
        }
        return out.toString()
    }
}
