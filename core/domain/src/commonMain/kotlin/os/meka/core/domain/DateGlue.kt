package os.meka.core.domain

/**
 * Dates held together on screen (the quality gate's Appointments shots, 2026-10-22: on the cover screen a row read
 * "last went 1 / Mar 2025" and "was due Mon / 12 Oct"). Each date phrase ("Mon 12 Oct", "1 Mar 2025", "Tue 3 Nov
 * 09:30", "Mar 2027") gets no-break spaces inside it, so a line that must wrap moves the whole date down. Non-AI, pure.
 * Only for words drawn on screen: spoken lines and lines compared elsewhere keep plain spaces.
 */
object DateGlue {
    private val MONTHS = Recurrence.MONTH_SHORT.joinToString("|")
    private val DAYS = LocalClock.DAY_SHORT.joinToString("|")

    /** Weekday? day month year? time?, or month year. */
    val DATE = Regex("\\b(?:(?:(?:$DAYS) )?\\d{1,2} (?:$MONTHS)\\b(?: \\d{4})?(?: \\d{1,2}:\\d{2})?|(?:$MONTHS) \\d{4})")

    /** [line] with every date phrase's spaces made no-break ([LifeTileRules.GLUE]). */
    fun kept(line: String): String = DATE.replace(line) { it.value.replace(' ', LifeTileRules.GLUE[0]) }

    /** [line] with the no-break spaces back to plain ones, for what Ask reads out or search lists. */
    fun plain(line: String): String = line.replace(LifeTileRules.GLUE[0], ' ')

    /** The character ranges of the date phrases in [line] (plain or already kept), for a test that checks none wraps. */
    fun ranges(line: String): List<IntRange> = DATE.findAll(plain(line)).map { it.range }.toList()
}

/**
 * Numbers held together on screen (the quality gate's re-shot of slice 23, 2026-10-23: on the cover screen the
 * Emergency card read "Sam two doors down, 07700 / 900123" and Annual leave "Mon 26 – Fri 30 Oct · 5 work / days").
 * A phone number ("07700 900123", "+44 7700 900123"), a count with its unit ("5 work days", "12 days", "3 weeks") and
 * "4 of 5" each get no-break spaces, as do dates ([DateGlue]). Non-AI, pure; only for words drawn on screen.
 */
object PhraseGlue {
    /** A run of digits with single spaces between them, led by 0 or +: a phone number when it holds 10–13 digits. */
    private val PHONE = Regex("(?<![\\d+])(?:\\+|0)\\d+(?: \\d+)+(?!\\d)")
    /** "5 work days", "1 day", "12 nights", "3 weeks", "2 months", "14 mo" (Clear my cards' Debt-free tile, A15), "4 of 5". */
    val COUNT = Regex("\\b\\d+ (?:(?:work |working )?(?:days?|nights?|weeks?|months?|mo|years?|hours?|mins?)|of \\d+)\\b")

    private fun glue(s: String) = s.replace(' ', LifeTileRules.GLUE[0])

    /** [line] with its dates, phone numbers and counts made whole. */
    fun kept(line: String): String {
        val dated = DateGlue.kept(line)
        val phoned = PHONE.replace(dated) { m -> if (m.value.count { it.isDigit() } in 10..13) glue(m.value) else m.value }
        return COUNT.replace(phoned) { glue(it.value) }
    }

    /** The ranges in [line] (plain or kept) that must not wrap: dates, phone numbers and counts, for a screen test. */
    fun ranges(line: String): List<IntRange> {
        val p = DateGlue.plain(line)
        return DateGlue.ranges(p) +
            PHONE.findAll(p).filter { m -> m.value.count { it.isDigit() } in 10..13 }.map { it.range } +
            COUNT.findAll(p).map { it.range }
    }
}

/**
 * Durations held together on screen (the quality gate's Shut down the day shots, slice 47: on the cover screen the wake
 * alarm's line read "Suggested from Work at 09:00 · 1 h 20 / commute"). "1 h 20", "45 min" and "2 h" get no-break
 * spaces, and so does the word they measure when it follows ("1 h 20 commute", "2 h free"), so a line that must wrap
 * takes the whole phrase down. A short joining word after it ("1 h to get ready") stays free. Non-AI, pure; only for
 * words drawn on screen, and only where a screen asks for it (lines compared elsewhere keep plain spaces).
 */
object DurationGlue {
    private val SMALL = setOf("from", "then", "with", "into", "over", "till", "until", "before", "after")

    /** "1 h", "1 h 20", "45 min", "90 mins", with the following word when it's a word of four letters or more. */
    val DURATION = Regex("\\b\\d+ (?:h(?: \\d{1,2}(?! ?(?:h\\b|min|:)))?|mins?)\\b(?: ([a-z]{4,})\\b)?")

    /** "0 h of 8 h", "45 min of 8 h": a share of a time goes down whole (A15 part 2: Week ahead's "0 h / of 8 h"). */
    private val OF_DURATION = Regex("(?<=\\b(?:h|min|mins|\\d))(?: of )(?=\\d+[ \u00A0](?:h|mins?)\\b)")

    /** The longest run a " · " beside a duration may make with the words either side of it. */
    const val DOT_RUN_MAX = 32

    /**
     * [line] with each duration (and the word it measures) made whole, and each " · " beside one held to the words on
     * both sides (CI run 1142: with "1 h 20 commute" one long run, [LoneWordGlue.dotsHeld] couldn't take the dot along,
     * so the cover screen's line ended "Suggested from Work at 09:00 ·").
     */
    fun kept(line: String): String {
        val glued = DURATION.replace(line) { m ->
            val word = m.groupValues[1]
            val keep = if (word.isNotEmpty() && word in SMALL) m.value.removeSuffix(" $word") else m.value
            keep.replace(' ', NBSP) + m.value.substring(keep.length)
        }.let { OF_DURATION.replace(it) { m -> m.value.replace(' ', NBSP) } }
        val tokens = glued.split(' ')
        val out = mutableListOf<String>()
        var i = 0
        while (i < tokens.size) {
            val t = tokens[i]
            val next = tokens.getOrNull(i + 1)
            val prev = out.lastOrNull()
            if (t == "·" && prev != null && next != null && prev.isNotEmpty() && next.isNotEmpty() && next != "·" &&
                (isDuration(prev) || isDuration(next)) && prev.length + next.length + 3 <= DOT_RUN_MAX
            ) {
                out[out.lastIndex] = prev + NBSP + "·" + NBSP + next
                i += 2
                continue
            }
            out += t
            i++
        }
        return out.joinToString(" ")
    }

    private val NBSP = LifeTileRules.GLUE[0]
    private fun isDuration(token: String) = DURATION.containsMatchIn(DateGlue.plain(token))

    /** The ranges in [line] (plain or kept) of each duration and its word, for a screen test that checks none wraps. */
    fun ranges(line: String): List<IntRange> = DURATION.findAll(DateGlue.plain(line)).map { m ->
        val word = m.groupValues[1]
        if (word.isNotEmpty() && word in SMALL) m.range.first until m.range.last + 1 - word.length - 1 else m.range
    }.toList()
}

/**
 * No word left alone on a line (the quality gate's Settings shots, slice 25: on the cover screen "When Obi says
 * something out loud on his / own" and "Gmail and Outlook · read, tidied, sent only on / your tap"). The last two
 * words of a line of three or more are joined by a no-break space, so a line that must wrap takes them down together;
 * a "·" or "–" just before them goes too, so no line starts with one. A pair longer than [PAIR_MAX] characters is
 * left free to wrap. Dates, numbers and counts are kept whole as [PhraseGlue] does. Non-AI, pure; only for words
 * drawn on screen (spoken and compared lines keep plain spaces).
 */
object LoneWordGlue {
    const val PAIR_MAX = 22
    private val NBSP = LifeTileRules.GLUE[0]
    private val JOINERS = setOf("·", "–", "-", "—", "→")

    /** The marks held to the word before them, so no line starts with one or holds one alone (A14: Calendars' "→"). */
    private val HELD = setOf("·", "→")

    /** The marks that end a sentence, so the word after one starts the next (A28 slice 5). */
    private val ENDS = setOf('.', '?', '!')

    /**
     * [line] with its dates, numbers and counts whole ([PhraseGlue.kept]), each " · " held to the words beside it
     * ([dotsHeld]: no line starts with "· last push 16:55", Health's re-shot, quality gate slice 30) and its last words
     * held together while that leaves the line somewhere to break.
     */
    fun kept(line: String): String {
        val s = inner(line)
        val starts = wordStarts(s)
        if (starts.size < 3) return s
        val base = starts.size - 2
        var from = base
        // Walk-through 2026-11-15, A15: a date ending the line goes down whole with the word before it ("Card · Imported /
        // Wed 21 Oct" could break inside the held pair, before the date).
        val plain = DateGlue.plain(s)
        DateGlue.DATE.findAll(plain).lastOrNull()?.takeIf { it.range.last == plain.lastIndex }?.let { d ->
            val at = starts.indexOfFirst { it >= d.range.first }
            if (at in 1..from) from = at - 1
        }
        // A15: a short last pair ("or two", "just now") takes the word before it too ("within a minute / or two",
        // "updated / just now"), unless that word is a joiner or a figure.
        if (from == base && from >= 1 && word(s, starts, from).length <= SHORT && word(s, starts, from + 1).length <= SHORT &&
            word(s, starts, from - 1) !in JOINERS && word(s, starts, from - 1).none { it.isDigit() }
        ) from--
        // A15 part 4: a last pair led by "your", "the", "a" or the like takes the word before it too, so the pair never
        // reads as cut off from what leads it (Obi on calls' "Obi can ring businesses after / your tap").
        if (from == base && from >= 1 && word(s, starts, from).lowercase() in DETERMINERS &&
            word(s, starts, from - 1) !in JOINERS && word(s, starts, from - 1).none { it.isDigit() }
        ) from--
        // When the longer hold doesn't fit, the last two words still go down together as before.
        return (if (from != base) held(s, starts, from, freeDot = true) else null) ?: held(s, starts, base, freeDot = false) ?: s
    }

    /** [line] with its dates, numbers, quotes, figures, small leading words and dots held, before its last words' hold. */
    private fun inner(line: String): String = dotsHeld(leadsHeld(figuresHeld(quotesHeld(phrasesHeld(PhraseGlue.kept(line.trimEnd()))))))

    /**
     * Found and fixing week 7, A6 (g6 3): Shut down's "Renew / the car insurance". A two-line title whose last words'
     * hold takes every word but the first leaves that word alone on the top line; laid without that hold (its dates,
     * numbers and small leading words still held), it reads "Renew the car / insurance", the two lines nearer in length.
     * Null when the hold doesn't do that at this width, or the title without it wouldn't keep two words on its top line.
     */
    private fun firstWordFreed(line: String, held: String, lineCount: (String) -> Int): String? {
        if (!holdsAllButFirst(line)) return null
        val first = held.indexOf(' ')
        if (lineCount(held) != 2 || lineCount(held.substring(first + 1)) != 1) return null
        // Found and fixing week 10, A7 (g17 2): "Bins and car dates" at a width where "Bins and car" doesn't fit kept "and
        // car" held too ("Bins / and car dates"); then its small leading words let go as well ("Bins and / car dates").
        val noLeads = dotsHeld(figuresHeld(quotesHeld(phrasesHeld(PhraseGlue.kept(line.trimEnd())))))
        // Found and fixing week 10, A7 (g19 3): freed, "Renewals and promises from mail" could read "Renewals and promises
        // from / mail", its last word alone. Each loose form is tried with its last two words held too, and one that keeps
        // two words on both lines, its top line not ending on a small leading word, is taken first ("Renewals and
        // promises / from mail"; "Renew the car / insurance" stays, never "Renew the / car insurance").
        val tried = listOf(inner(line), noLeads).flatMap { listOfNotNull(it, lastPairHeld(it)) }.distinct()
        fun twoOnTop(loose: String): Boolean {
            val second = loose.indexOf(' ', loose.indexOf(' ') + 1)
            return loose != held && second >= 0 && lineCount(loose.substring(0, second)) == 1 && lineCount(loose) == 2
        }
        val fits = tried.filter(::twoOnTop)
        return fits.firstOrNull { loose ->
            val lines = laidLines(loose, lineCount) ?: return@firstOrNull false
            val topEnd = lines.first().second.trimEnd().split(' ', NBSP).last().lowercase()
            words(lines.last().second) >= 2 && topEnd !in LEADS && topEnd !in ARTICLES && topEnd !in CONJUNCTIONS && topEnd !in DETERMINERS
        } ?: fits.firstOrNull()
    }

    /** [s] with its last plain space held, so its last two words go down together; null when that leaves no plain space. */
    private fun lastPairHeld(s: String): String? {
        val i = s.lastIndexOf(' ')
        if (i <= 0) return null
        val t = s.substring(0, i) + NBSP + s.substring(i + 1)
        return if (t.indexOf(' ') < 0) null else t
    }

    /**
     * Found and fixing week 8, A7 (g7a 4, g10 6): Working on's "Find someone / to service the boiler", About you's "Handle
     * Morgan's / requests for me". A two-line title whose last words' hold is its whole second line, at least three words
     * and no shorter than the top line, takes too much: laid without that hold (its dates, numbers and small leading words
     * still held) it reads "Find someone to service / the boiler". Taken only when that is still two lines, its top line
     * holds more words and its bottom line keeps two or more, so no word is left alone. A hold shorter than the top line
     * stays ("Obi can ring businesses / after your tap").
     */
    private fun tailFreed(line: String, held: String, lineCount: (String) -> Int): String? {
        if (lineCount(held) != 2) return null
        val cut = held.lastIndexOf(' ')
        if (cut <= 0) return null
        val top = held.substring(0, cut)
        val bottom = held.substring(cut + 1)
        if (lineCount(top) != 1 || lineCount(bottom) != 1) return null
        if (words(bottom) < 3 || bottom.length < top.length) return null
        val loose = inner(line)
        if (loose == held || lineCount(loose) != 2) return null
        val spaces = loose.indices.filter { loose[it] == ' ' }
        val looseCut = spaces.lastOrNull { lineCount(loose.substring(0, it)) == 1 } ?: return null
        val looseTop = loose.substring(0, looseCut)
        val looseBottom = loose.substring(looseCut + 1)
        if (lineCount(looseBottom) != 1 || words(looseBottom) < 2 || words(looseTop) <= words(top)) return null
        return loose
    }

    /** How many words [s] holds, its no-break spaces counted as spaces. */
    private fun words(s: String): Int = s.trim().split(' ', NBSP).count { it.isNotEmpty() }

    /**
     * [s] with its words from [start] on held together (a joiner or a short last sentence before them too); null when too
     * long. With [freeDot] (A15's longer holds only) a dot held to the word after it may let it go to make room.
     */
    private fun held(s: String, starts: List<Int>, start: Int, freeDot: Boolean): String? {
        var from = start
        if (s.substring(starts[from], starts[from + 1]).trim() in JOINERS && from > 0) from--
        // A28 slice 5: a short last sentence goes down whole with its first word ("… balances. Not / financial advice."
        // left "Not" ending the line before), while the three words stay within PAIR_MAX.
        if (from >= 2 && s.substring(starts[from - 2], starts[from - 1]).trimEnd().let { it.isNotEmpty() && it.last() in ENDS } &&
            s.substring(starts[from - 1]).length <= PAIR_MAX
        ) from--
        val tail = s.substring(starts[from])
        if (tail.length > PAIR_MAX) return null
        val held = s.substring(0, starts[from]) + tail.replace(' ', NBSP)
        val run = held.lastIndexOf(' ') + 1
        if (held.length - run <= RUN_MAX) return held
        // A15: a dot held to the word after it lets that word go, so the last words can still go down together
        // ("payments · imported Wed 21 Oct" ends a line on the dot rather than breaking before the date).
        val dot = held.lastIndexOf("$NBSP·$NBSP", starts[from])
        if (!freeDot || dot < run) return null
        val freed = held.substring(0, dot + 2) + " " + held.substring(dot + 3)
        return if (freed.length - (dot + 3) <= RUN_MAX) freed else null
    }

    /**
     * [kept] after [DurationGlue.kept], for a screen whose lines carry durations (found and fixing A10, the Week
     * ahead's balance line "family 6 h of 8 h" leaving "h" alone on a line). A line with no duration reads as [kept].
     * A percentage also takes the word after it (A28: the card sheet's foot ended a line on "before 0%" over "ends ·").
     */
    fun measured(line: String): String = kept(percentsHeld(DurationGlue.kept(line)))

    /**
     * [kept] laid for the width it is drawn at: when a small word held to the next one mid-line ("the design", "with
     * the") costs the line a whole extra line, that hold lets go, so a title wraps where plain words would (walk-through
     * 2026-12-01, A20, g3a 7 / g4a 13: the Brief's and the Agenda's "Quarterly planning with / the design / and
     * engineering leads" left "the design" alone on a short middle line; laid, it reads "Quarterly planning with the /
     * design and engineering leads"). [lineCount] is the text's own measure at that width. The last words' hold, dates,
     * numbers and counts stay whole; a line that fits, or that wraps no longer for its holds, reads as [kept].
     * A title of three lines or more is then [evened], so no middle line is left short.
     */
    fun eased(line: String, lineCount: (String) -> Int): String = evened(easedHolds(line, lineCount), lineCount)

    /**
     * Found and fixing week 10, A7 slice 12 (g03 8): Mail's switch row read "Mark an email read when / I open it", its
     * clause cut after its first word. A title that must wrap and holds a clause led by one of [CLAUSE_LEADS] ("when I
     * open it"), with two words or more either side, breaks just before that word when each side then fits a line of its
     * own: "Mark an email read / when I open it". A title that fits, has no such clause, or whose sides don't each fit a
     * line reads as [eased] lays it. Only the clause's first lead counts. Non-AI, pure; only for words drawn on screen.
     */
    fun clauseEased(line: String, lineCount: (String) -> Int): String {
        val plain = DateGlue.plain(line).trimEnd()
        val at = clauseAt(plain) ?: return eased(line, lineCount)
        if (lineCount(kept(plain)) < 2) return eased(line, lineCount)
        val split = plain.substring(0, at).trimEnd().replace(' ', NBSP) + " " + plain.substring(at).replace(' ', NBSP)
        return if (lineCount(split) == 2) split else eased(line, lineCount)
    }

    /** Small words that lead a clause a title may break before ([clauseEased]). */
    val CLAUSE_LEADS = setOf("when", "while", "until", "if", "before", "after", "once")

    /** Where [plain]'s first clause lead starts, with two words or more before and after it; null when it has none. */
    fun clauseAt(plain: String): Int? {
        val ws = plain.split(' ')
        val k = (2..ws.size - 3).firstOrNull { ws[it].lowercase() in CLAUSE_LEADS } ?: return null
        return ws.take(k).sumOf { it.length + 1 }
    }

    /**
     * Found and fixing week 9, A5 (g07 8): at a width where the title takes three lines held or not, the Agenda still read
     * "Quarterly planning with / the design / and engineering leads", "the design" short between two full lines. A
     * middle line shorter than half the line above it takes that line's last word down with it ("Quarterly planning /
     * with the design / and engineering leads"), while the title keeps its line count, the line above keeps two words or
     * more and the shortest line grows. Only ever holds one more space, so the words, their holds and the last line's
     * words stay as they were. A title of fewer than three lines, or one [lineCount] can't split at its spaces, is
     * unchanged.
     */
    fun evened(laid: String, lineCount: (String) -> Int): String {
        var cur = laid
        val n = lineCount(cur)
        if (n < 3) return cur
        repeat(n) {
            val lines = laidLines(cur, lineCount) ?: return cur
            val k = (1 until lines.lastIndex).firstOrNull { i -> lines[i].second.length * 2 < lines[i - 1].second.length } ?: return cur
            val (prevStart, prev) = lines[k - 1]
            val gap = prevStart + prev.length // the plain space the line above breaks at
            if (gap >= cur.length || cur[gap] != ' ') return cur
            val cut = prev.lastIndexOf(' ')
            if (cut <= 0 || words(prev.substring(0, cut)) < 2) return cur
            val t = cur.substring(0, gap) + NBSP + cur.substring(gap + 1)
            if (lineCount(t) != n) return cur
            val after = laidLines(t, lineCount) ?: return cur
            if (after.minOf { it.second.length } <= lines.minOf { it.second.length }) return cur
            cur = t
        }
        return cur
    }

    /**
     * Found and fixing week 9, A5 (g12 5, g10 3, g04 16): [kept] laid for the width a body line is drawn at, so a hold
     * never breaks a line early when the line above has room. Working on's "Done so far: Find fencing / firms near home"
     * (the short last pair took "firms" down), the standing errands' "Your renewals, MOT / and subscriptions: …" and
     * "Cap a category / for the month" (a small leading word held to the next one) left a word's room on the line above.
     * First the short last pair's extra word lets go, then each [LEADS] or [CONJUNCTIONS] hold, from the line's start; each
     * is taken only when the line then lays differently, on no more lines, and its last line keeps two words or more. The
     * determiner's hold ("after / your tap"), articles, "+ Add", dates, numbers, phrases and dots stay as [kept] holds
     * them. A line that fits, or one [lineCount] can't split at its spaces, reads as [kept].
     */
    fun filled(line: String, lineCount: (String) -> Int): String {
        val held = kept(line)
        val n = lineCount(held)
        if (n < 2) return held
        val heldLines = laidLines(held, lineCount) ?: return held
        fun takes(t: String, before: List<Pair<Int, String>>): List<Pair<Int, String>>? {
            if (lineCount(t) > n) return null
            val after = laidLines(t, lineCount) ?: return null
            if (after.map { it.second } == before.map { it.second } || words(after.last().second) < 2) return null
            return after
        }
        var cur = held
        var curLines = heldLines
        // The short last pair's extra word ("firms near home" → "near home"), never a determiner's ("after your tap").
        val base = inner(line)
        val starts = wordStarts(base)
        if (starts.size >= 3) {
            val last = starts.size - 2
            val pairOnly = if (word(base, starts, last).lowercase() in DETERMINERS) null else held(base, starts, last, freeDot = false)
            if (pairOnly != null && pairOnly.length == cur.length && pairOnly != cur) takes(pairOnly, curLines)?.let { cur = pairOnly; curLines = it }
        }
        // Each small leading word held to the next mid-line, from the start.
        val tail = cur.lastIndexOf(' ')
        val noLeads = dotsHeld(figuresHeld(quotesHeld(phrasesHeld(PhraseGlue.kept(line.trimEnd())))))
        if (noLeads.length != cur.length) return cur
        for (i in cur.indices) {
            if (i >= tail || cur[i] != NBSP || noLeads[i] != ' ') continue
            val lead = cur.substring(0, i).substringAfterLast(' ').substringAfterLast(NBSP).lowercase()
            if (lead !in LEADS && lead !in CONJUNCTIONS) continue
            val t = cur.substring(0, i) + " " + cur.substring(i + 1)
            takes(t, curLines)?.let { cur = t; curLines = it }
        }
        return cur
    }

    /**
     * [s] split into the lines [lineCount] lays it on, each with where it starts, found by measuring it up to each plain
     * space (a screen wraps greedily, so a longer start never takes fewer lines). Null when a run wraps inside itself.
     */
    private fun laidLines(s: String, lineCount: (String) -> Int): List<Pair<Int, String>>? {
        val ends = s.indices.filter { s[it] == ' ' } + s.length
        val out = mutableListOf<Pair<Int, String>>()
        var start = 0
        var count = lineCount(s.substring(0, ends[0]))
        if (count != 1) return null
        for (k in 1 until ends.size) {
            val c = lineCount(s.substring(0, ends[k]))
            if (c > count + 1) return null
            if (c > count) {
                out += start to s.substring(start, ends[k - 1])
                start = ends[k - 1] + 1
                count = c
            }
        }
        out += start to s.substring(start)
        return if (out.size == lineCount(s)) out else null
    }

    private fun easedHolds(line: String, lineCount: (String) -> Int): String {
        val held = kept(line)
        val free = PhraseGlue.kept(line.trimEnd())
        if (held.length != free.length) return held
        firstWordFreed(line, held, lineCount)?.let { return it }
        tailFreed(line, held, lineCount)?.let { return it }
        // The last words' hold goes down together whatever the width (its run starts after the last plain space).
        val tail = held.lastIndexOf(' ')
        val leads = held.indices.filter { i -> held[i] == NBSP && i < tail && free[i] == ' ' && leadEnds(held, i) }
        if (leads.isEmpty()) return held
        val chars = held.toCharArray()
        leads.forEach { chars[it] = ' ' }
        val loose = chars.concatToString()
        val goal = lineCount(loose)
        if (lineCount(held) <= goal) return held
        // One hold let go at a time, from the line's start; the first that brings it to the loose lines is kept, else
        // every small word lets go.
        for (i in leads) {
            val t = held.substring(0, i) + " " + held.substring(i + 1)
            if (lineCount(t) <= goal) return t
        }
        return loose
    }

    /**
     * Found and fixing week 8, A7 (g4b 2): [glued] ([plain] as a glue drew it) with its small-word holds let go, one at a
     * time from the end, then all of them: for a dot line whose next part only fits on this part's last line once a hold
     * lets go (Study's "Welcome / and setup / 30 min" reads "Welcome and / setup · 30 min"). Dates, numbers, durations
     * and quotes stay held. Empty when it holds no small word.
     */
    fun leadsLetGo(glued: String, plain: String): List<String> {
        if (glued.length != plain.length) return emptyList()
        val free = PhraseGlue.kept(plain)
        if (free.length != glued.length) return emptyList()
        val leads = glued.indices.filter { i -> glued[i] == NBSP && free[i] == ' ' && leadEnds(glued, i) }
        if (leads.isEmpty()) return emptyList()
        fun let(at: List<Int>) = glued.toCharArray().also { c -> at.forEach { c[it] = ' ' } }.concatToString()
        return (leads.reversed().map { let(listOf(it)) } + let(leads)).distinct()
    }

    /** True when the word ending just before [at] in [s] is a small leading word [leadsHeld] holds to the next ("+" never). */
    private fun leadEnds(s: String, at: Int): Boolean {
        val start = s.lastIndexOfAny(charArrayOf(' ', NBSP), at - 1) + 1
        val w = s.substring(start, at).lowercase()
        return w != "+" && (w in LEADS || w in ARTICLES || w in CONJUNCTIONS)
    }

    /** The longest " · " part [listed] holds whole; a longer one wraps inside itself as [measured] lays it. */
    const val PART_MAX = 28

    /**
     * A summary line made of " · " parts, each part held whole while it is no longer than [PART_MAX] and its dot held to it,
     * so the line only wraps between parts (walk-through 2026-11-22, A13: Week ahead's cover read "3 office days · Alex and
     * Sam off / Fri · 8 events", as if Friday had 8 events, and "Balance with what's planned · family / 2 h 45 of 8 h").
     * A line with no dot reads as [measured].
     */
    fun listed(line: String): String {
        val parts = DateGlue.plain(line).trimEnd().split(" · ")
        if (parts.size < 2) return measured(line)
        return parts.mapIndexed { i, p ->
            val whole = if (p.length <= PART_MAX) p.replace(' ', NBSP) else measured(p)
            if (i < parts.lastIndex) whole + NBSP + "·" else whole
        }.joinToString(" ")
    }

    /**
     * The glue for a summary line laid by [DotBreak.laid] (walk-through 2026-12-01, A20 (g3b 12): [listed] kept each part
     * whole but let the line wrap after its dot, so Week ahead read "3 office days · Alex and Sam off Fri ·" over "8 events
     * · 1 due"): the whole line reads as [listed]; a part on its own (no dot) is held whole while it is no longer than
     * [PART_MAX], so laid at its dots each line holds whole parts and a break drops the dot.
     */
    fun partHeld(line: String): String {
        val p = DateGlue.plain(line).trimEnd()
        if (p.contains(" · ")) return listed(line)
        return if (p.length <= PART_MAX) p.replace(' ', NBSP) else measured(line)
    }

    /**
     * The ranges in [line] (plain, [listed], or laid by [DotBreak] with [partHeld]) of each part held whole, for a screen
     * test that checks none wraps. A laid line's breaks stand for its dots.
     */
    fun partRanges(line: String): List<IntRange> {
        val p = DateGlue.plain(line)
        if (!p.contains(" · ") && !p.contains(DotBreak.BREAK)) return emptyList()
        val out = mutableListOf<IntRange>()
        var at = 0
        for (m in PART_SEP.findAll(p) + sequenceOf(null)) {
            val end = m?.range?.first ?: p.length
            if (end - at in 1..PART_MAX) out += at until end
            at = (m?.range?.last ?: p.length) + 1
        }
        return out
    }

    private val PART_SEP = Regex(" · | ?\n")

    /**
     * Found and fixing week 10, A7 (g22 6): a line saying what a tap just did read "Added your promise to Jordan: Lend
     * the / ladder" and "Added book Project Hail Mary by Andy / Weir · up next" on the cover. The thing named after its
     * ": " (up to a " · ") goes down whole while it is no longer than [PART_MAX], and an author's or sender's name after
     * "by" or "from" goes down whole with that word, so the line reads "Added your promise to Jordan: / Lend the ladder"
     * and "Added book Project Hail Mary / by Andy Weir · up next". The rest is [kept] as before.
     */
    fun saidKept(line: String): String = kept(saidHeld(DateGlue.plain(line).trimEnd()))

    /** The ranges in [line] (plain or [saidKept]) that [saidKept] holds whole, for a screen test that checks none wraps. */
    fun saidRanges(line: String): List<IntRange> {
        val p = DateGlue.plain(line).trimEnd()
        return listOfNotNull(saidThing(p)) + NAMED.findAll(p).map { it.range }.toList()
    }

    /** "by Andy Weir", "from Alex": a capitalised name of up to three words led by "by" or "from". */
    private val NAMED = Regex("\\b(?:by|from) \\p{Lu}[\\p{L}'’.-]*(?: \\p{Lu}[\\p{L}'’.-]*){0,2}")

    /** The thing named after a line's first ": " up to its first " · ", when it is of two words or more and fits [PART_MAX]. */
    private fun saidThing(p: String): IntRange? {
        val colon = p.indexOf(": ")
        if (colon <= 0) return null
        val start = colon + 2
        val end = p.indexOf(" · ", start).let { if (it < 0) p.length else it }
        val what = p.substring(start, end)
        return if (what.contains(' ') && what.length <= PART_MAX) start until end else null
    }

    private fun saidHeld(p: String): String {
        val chars = p.toCharArray()
        (listOfNotNull(saidThing(p)) + NAMED.findAll(p).map { it.range }).forEach { r ->
            for (i in r) if (chars[i] == ' ') chars[i] = NBSP
        }
        return chars.concatToString()
    }

    /** "0% ends", "10% higher": a percentage and the word after it never part ("10% · a drop" stays free). */
    private val PERCENT = Regex("(?<=\\d%) (?=[A-Za-z])")

    /** [s] with each percentage held to the word after it. */
    fun percentsHeld(s: String): String = PERCENT.replace(s, NBSP.toString())

    /** The longest run a held dot may make with the word after it (beyond it, a line may end on the dot instead). */
    const val DOT_RUN_MAX = 20

    /**
     * The longest run one word, its dot and the next word may make when no other dot is in or after the run (A28, walk-through
     * 2026-11-08: at [DOT_RUN_MAX] Health's "can't see notifications · messages" ended a line on the dot); also the
     * longest run a small leading word makes with the word after it.
     */
    const val PAIR_RUN_MAX = 26

    /** Small words that lead into the word after them, so none ends a line ("Obi found … on" / "rosaskitchen.example"). */
    private val LEADS = setOf("on", "at", "by", "to", "in", "of", "for", "via")

    /**
     * Words that lead a noun, held to it mid-line like [LEADS] (walk-through 2026-11-15, A15 part 7: Gifts' empty line split
     * "+ Add a / birthday", Voice notes' "hold the / 🎙", the board's hint "hold its / ≡"); "+" leads its action ("+ / Add"
     * never). "her", "this" and "that" stay free: they often end a clause ("tell her", "do that").
     */
    private val ARTICLES = setOf("the", "a", "an", "your", "my", "his", "its", "their", "our", "+")

    /**
     * "and" leads the word after it too (walk-through 2026-11-15, A15, g4b 9: Study's THIS WEEK read "Welcome and / setup ·
     * 30 min"; g4a 14: the Agenda's "… with the / design and engineering / leads").
     */
    private val CONJUNCTIONS = setOf("and", "&")

    /**
     * [s] with each small leading word ([LEADS], and [ARTICLES]) held to the word after it while that run stays within [PAIR_RUN_MAX]
     * (A28: "Obi found … on" ended the call card's line). Not before a joiner, just after a dot or at the end.
     */
    fun leadsHeld(s: String): String {
        val tokens = s.split(' ')
        val runs = mutableListOf<String>()
        var i = 0
        while (i < tokens.size) {
            val t = tokens[i]
            val next = tokens.getOrNull(i + 1)
            val lead = t.lowercase().let { w -> listOf(LEADS, ARTICLES, CONJUNCTIONS).any { w in it || w.substringAfterLast(NBSP) in it } }
            // Just after a dot the word stays free, for the dot to take (CI: "Sun 25 Oct · in 4 days" ended on the dot).
            val afterDot = tokens.getOrNull(i - 1) in HELD && t != "+"  // "· + Add": the dot takes "+ Add" whole
            if (lead && !afterDot && next != null && next.isNotEmpty() && next !in JOINERS && t.length + 1 + next.length <= PAIR_RUN_MAX) {
                runs += t + NBSP + next
                i += 2
            } else {
                runs += t
                i++
            }
        }
        return runs.joinToString(" ")
    }

    /**
     * Phrases that read as one and go down whole (walk-through 2026-11-15, A15 part 3: Needs you's hint ended a line on
     * "‹ ›" over "for the next ·", now "‹ › for more", which goes down with its dot; the inbox lead read "one / at a time";
     * part 5: Setup's head read "… 1 / couldn't be checked", and a figure before a phrase takes it whole; part 8: Voice's
     * memory line read "pick up where you left / off · 3 notes"). Week 6, A20 (g3b 12): a screen's name goes down whole,
     * so Watch's "it shows Up / next and takes Done" reads "it shows / Up next and takes Done".
     */
    private val PHRASES = listOf("‹ › for more", "one at a time", "couldn't be checked", "left off", "Up next")

    /** The longest quoted phrase [quotesHeld] keeps whole; a longer quote wraps inside itself. */
    const val QUOTE_MAX = 26

    /** A phrase in curly quotes and the mark just after it (“Annual leave · no work”.). */
    private val QUOTED = Regex("“[^“”]+”[.,;:!?]?")

    /**
     * [s] with each short quoted phrase ([QUOTED], within [QUOTE_MAX]) held whole, so a line never breaks inside the words
     * it quotes (walk-through 2026-11-22, A22, g6-lifeb-00: Leave's foot read "the brief says “Annual / leave · no work”").
     */
    fun quotesHeld(s: String): String = QUOTED.replace(s) { m -> if (m.value.length <= QUOTE_MAX) m.value.replace(' ', NBSP) else m.value }

    /** [s] with each of [PHRASES] held whole; a line that is only the phrase (a label "Up next") is left as it is. */
    fun phrasesHeld(s: String): String =
        if (s.trim() in PHRASES) s else PHRASES.fold(s) { acc, p -> acc.replace(p, p.replace(' ', NBSP)) }

    /**
     * A figure on its own: "2", "£10.99", "45%", "1,200" (a time like "17:30" isn't one: it reads whole alone), or one
     * opening a bracket ("(1 digest)", A15 part 8: Activity's week line could break "(1 / digest)").
     */
    private val FIGURE = Regex("^\\(?[£$€−-]?\\d[\\d,.]*%?$")

    /** A currency sign on its own, held to the word after it like a figure (week 10 A7, g06 5: "Add a £ / goal"). */
    private val CURRENCY = setOf("£", "$", "€")

    /**
     * "Module 2: Core", "Lesson 3: Pivot": a numbered part and the first word of its name, held whole (walk-through
     * 2026-11-15, A15, g4b 9: Study's next line read "Next: Pivot tables · Module 2: / Core skills").
     */
    private val NUMBERED = Regex("\\b(?:Module|Lesson|Unit|Part|Chapter|Session|Step|Week) \\d+:? [^ ·–—→]+((?: [^ ·–—→]+)*)(?= [·–—→]|$)")

    /**
     * [s] with each numbered part ([NUMBERED]) held to its name: the whole name while that stays within [PAIR_MAX]
     * ("Module 2: Core skills"), else the label and the name's first word ("Module 2: Core").
     */
    private fun numberedHeld(s: String): String = NUMBERED.replace(s) { m ->
        if (m.value.length <= PAIR_MAX) m.value.replace(' ', NBSP)
        else m.value.split(' ').let { w -> w.take(3).joinToString(NBSP.toString()) + w.drop(3).joinToString("") { " $it" } }
    }

    /** "a month", "per week": the period a price or count is for, held to it ("£10.99 a / month", A15). */
    private val PERIOD = Regex("\\b(?:a|an|per|each|every) (?:day|night|week|fortnight|month|year)\\b")

    /**
     * [s] with each figure on its own held to the word after it, and a period ("a month") made whole, while that run stays
     * within [PAIR_RUN_MAX] (walk-through 2026-11-15, A15 part 2: "· 2 / EVENTS", "1 / bill due", "· 5 / lessons left",
     * "Say nothing for 6 / seconds", "This week: 1 / reminder", "£10.99 a / month"). Not before a joiner.
     */
    fun figuresHeld(s: String): String {
        // The period is held on its own, not to the figure: "£10.99 · a month · Subscription" as one run was too long for
        // the last words to go down together (CI run 43988773613, Needs you's mail card left "Subscription" alone).
        val tokens = numberedHeld(PERIOD.replace(s) { it.value.replace(' ', NBSP) }).split(' ')
        val runs = mutableListOf<String>()
        var i = 0
        while (i < tokens.size) {
            val t = tokens[i]
            val next = tokens.getOrNull(i + 1)
            if ((FIGURE.matches(t) || t in CURRENCY) && next != null && next.isNotEmpty() && next !in JOINERS && next.first() !in JOINERS.map { it[0] } &&
                !PERIOD.containsMatchIn(next.replace(NBSP, ' ')) &&
                t.length + 1 + next.length <= PAIR_RUN_MAX
            ) {
                runs += t + NBSP + next
                i += 2
            } else {
                runs += t
                i++
            }
        }
        return runs.joinToString(" ")
    }

    /** The longest unbreakable run the last words may make once held (a longer one would break mid-word). */
    const val RUN_MAX = 28

    /**
     * [s] with every spaced "·" (and "→", A14) held to the word before it, so no line starts with one, and to the word after it too
     * while that run stays within [DOT_RUN_MAX] ("expired · sign"), so a line ends on a dot only beside long words
     * ("jordan@example.com ·").
     */
    fun dotsHeld(s: String): String {
        val tokens = s.split(' ')
        val runs = mutableListOf<String>()
        var i = 0
        while (i < tokens.size) {
            val t = tokens[i]
            if (t in HELD && runs.isNotEmpty() && runs.last().isNotEmpty()) {
                runs[runs.lastIndex] = runs.last() + NBSP + t
                val next = tokens.getOrNull(i + 1)
                // The longer pair only when it starts no chain: the word after it isn't followed by another dot.
                val lone = runs.last().split(NBSP).count { it in HELD } == 1 && tokens.getOrNull(i + 2) !in HELD
                val max = if (lone) PAIR_RUN_MAX else DOT_RUN_MAX
                if (next != null && next.isNotEmpty() && next !in HELD && runs.last().length + 1 + next.length <= max) {
                    runs[runs.lastIndex] = runs.last() + NBSP + next
                    i += 2
                    continue
                }
            } else {
                runs += t
            }
            i++
        }
        return runs.joinToString(" ")
    }

    /** True when a laid-out line (plain or kept) starts with a "·", for a screen test. */
    fun dotStartsLine(laidLine: String): Boolean = laidLine.trim { it.isWhitespace() || it == NBSP }.let { l -> HELD.any { l.startsWith(it) } }

    /** The longest word of a "short last pair" ([kept], A15: "or two", "just now"). */
    const val SHORT = 4

    /**
     * Words that lead the last word as a pair ("your tap", "the month"), which then takes the word before it ([kept]);
     * "its" too (walk-through 2026-11-15, g7 7: Dinners' empty line read "+ Add one with its / ingredients").
     */
    private val DETERMINERS = setOf("your", "my", "his", "her", "its", "their", "our", "the", "a", "an", "this", "that")

    /** The [i]th word of [s] given its [starts], without the spaces around it. */
    private fun word(s: String, starts: List<Int>, i: Int): String =
        s.substring(starts[i], starts.getOrNull(i + 1) ?: s.length).trim { it.isSpace() }

    /** The index where each word of [s] starts (words split on plain and no-break spaces). */
    private fun wordStarts(s: String): List<Int> =
        s.indices.filter { i -> !s[i].isSpace() && (i == 0 || s[i - 1].isSpace()) }

    private fun Char.isSpace() = this == ' ' || this == NBSP

    /**
     * True when [line]'s last words' hold takes every word but its first (three words or more: "Renew the car insurance"),
     * so laid on two lines it would leave the first word alone; [eased] lets that hold go and the last word may then sit
     * alone instead (found and fixing week 7, A6), which a screen test allows for such a line on two lines.
     */
    fun holdsAllButFirst(line: String): Boolean {
        val held = kept(line)
        val first = held.indexOf(' ')
        return first > 0 && held.indexOf(' ', first + 1) < 0 && wordStarts(held).size >= 3
    }

    /** True when [lastLine] (one laid-out line's words, plain or kept) is a single word left alone, for a screen test. */
    fun alone(lastLine: String): Boolean = lastLine.trim().let { it.isNotEmpty() && it.none { c -> c.isSpace() } }
}



/**
 * A short value made of ", " clauses, laid so it wraps only at a comma (walk-through 2026-12-01, A3, g2a 1: the school
 * card's When row read "Sat 24 Oct, 12:00–1 / 6:00": [LoneWordGlue] held "Oct, 12:00–16:00" to the date, so the whole
 * value was one run wider than its column and broke inside the time). Each clause no longer than [PART_MAX] is held
 * whole, so "Sat 24 Oct," and "12:00–16:00" each go down whole. A value with no comma, or with a longer clause, reads as
 * [LoneWordGlue.measured] lays it. Non-AI, pure; only for words drawn on screen.
 */
object ClauseGlue {
    const val PART_MAX = 22
    private val NBSP = LifeTileRules.GLUE[0]

    fun kept(line: String): String {
        val plain = DateGlue.plain(line).trimEnd()
        val parts = plain.split(", ")
        if (parts.size < 2 || parts.any { it.isEmpty() || it.length > PART_MAX }) return LoneWordGlue.measured(plain)
        return parts.mapIndexed { i, p -> p.replace(' ', NBSP) + if (i < parts.lastIndex) "," else "" }.joinToString(" ")
    }

    /** The ranges in [line] (plain or kept) of each clause [kept] holds whole, for a screen test that checks none wraps. */
    fun ranges(line: String): List<IntRange> {
        val p = DateGlue.plain(line).trimEnd()
        val parts = p.split(", ")
        if (parts.size < 2 || parts.any { it.isEmpty() || it.length > PART_MAX }) return emptyList()
        var at = 0
        return parts.map { part -> (at until at + part.length).also { at += part.length + 2 } }
    }
}

/**
 * Chips laid in rows with none left alone (walk-through 2026-11-08, A28 slice 5: What if I save…'s month chips put
 * "3 months · 6 months · 12 months" on one row on the cover screen and "24 months" alone under them). Non-AI, pure.
 */
object EvenRows {
    /**
     * How many chips go on each row, given each chip's [widths], the [gap] between them and the row's [max] width: one
     * row when all fit; otherwise as many rows as wrapping needs, with the chips shared out evenly (the earlier rows
     * taking any extra) when every row then fits, else plain wrapping.
     */
    fun sizes(widths: List<Int>, gap: Int, max: Int): List<Int> {
        if (widths.isEmpty()) return emptyList()
        val wrapped = mutableListOf<Int>()
        var used = 0
        var count = 0
        for (w in widths) {
            if (count > 0 && used + gap + w > max) { wrapped += count; used = 0; count = 0 }
            used += if (count == 0) w else gap + w
            count++
        }
        wrapped += count
        if (wrapped.size == 1 || wrapped.last() > 1) return wrapped
        val rows = wrapped.size
        val base = widths.size / rows
        val extra = widths.size % rows
        val even = List(rows) { r -> base + if (r < extra) 1 else 0 }
        var at = 0
        for (n in even) {
            val row = widths.subList(at, at + n)
            if (row.sum() + gap * (n - 1) > max) return wrapped
            at += n
        }
        return even
    }
}

/**
 * A " · " summary line that wraps at a dot and drops it (walk-through 2026-11-22, A22: Setup's head read "14 steps left ·
 * 4 done · 6 come later ·" over "1 couldn't be checked", and Activity's "1 reminder (1 digest) ·" over "1 change.": held
 * dots kept a line from starting with one, so the wrapped line ended on one instead). Laid with the screen's own
 * measure ([lineCount]: how many lines a text takes at the width it's drawn), the parts go on a line while they fit;
 * where one doesn't, the line breaks there with no dot at either end. A part of one word never goes down alone: the part
 * before it goes with it. A part that starts a line starts it with a capital ([raised]). A line that fits whole, or has no
 * dot, reads as [glue] makes it. Non-AI, pure.
 */
object DotBreak {
    const val BREAK = "\n"
    /** The longest last part ([laid]) that may join a wrapped part's last line by letting a small-word hold go. */
    const val SHORT_LAST = 10
    private val NBSP = LifeTileRules.GLUE[0]

    fun laid(line: String, lineCount: (String) -> Int, glue: (String) -> String = LoneWordGlue::measured): String =
        raised(atDots(line, lineCount, glue), lineCount)

    /** What a raised line's break is written as: the space hangs unseen at the line's end and lets [plain] undo the capital. */
    private const val RAISED = " $BREAK"
    private val RAISED_AT = Regex(" $BREAK(.)")
    private val PLAIN_WORD = Regex("[a-z][a-z'’-]*[,:;!?]?")
    private val ADDRESS = Regex("[a-z0-9]\\.[a-z]")

    /**
     * Found and fixing week 8, A14: with its dot gone, "Home insurance renews Thu 5 Nov / keep it, or look around first?"
     * read as one sentence missing its mark. A part that starts a line starts it with a capital, "… Thu 5 Nov / Keep it, or
     * look around first?", so each line reads as its own. Left alone: a line that itself starts small, a word that isn't
     * plain small letters ("iPhone", "1 due") and a web address; and when the capital would cost a line.
     */
    private fun raised(laid: String, lineCount: (String) -> Int): String {
        if (!laid.contains(BREAK) || laid.first().isLowerCase()) return laid
        val lines = laid.split(BREAK)
        val out = lines.drop(1).fold(lines[0]) { done, l ->
            val part = l.substringBefore("$NBSP·")
            if (PLAIN_WORD.matches(l.split(' ', NBSP).first()) && !ADDRESS.containsMatchIn(part)) done + RAISED + l.replaceFirstChar { it.uppercaseChar() }
            else done + BREAK + l
        }
        return if (lineCount(out) > lineCount(laid)) laid else out
    }

    private fun atDots(line: String, lineCount: (String) -> Int, glue: (String) -> String): String {
        val whole = glue(line)
        val parts = DateGlue.plain(line).trimEnd().split(" · ").filter { it.isNotEmpty() }
        if (lineCount(whole) <= 1) return whole
        if (parts.size < 2) return eased(line, whole, lineCount)
        val lines = mutableListOf(mutableListOf(parts[0]))
        // A line's first part drawn with a small-word hold let go, so the part after it fits on its last line (A7, g4b 2).
        val firsts = mutableMapOf<Int, String>()
        fun drawn(ls: List<List<String>>, own: Map<Int, String> = firsts) = ls.withIndex().joinToString(BREAK) { (i, l) ->
            l.withIndex().joinToString("$NBSP·$NBSP") { (j, part) -> own[i]?.takeIf { j == 0 } ?: glue(part) }
        }
        for (p in parts.drop(1)) {
            val before = lineCount(drawn(lines))
            val trial = lines.map { it.toMutableList() }.also { it.last() += p }
            if (lineCount(drawn(trial)) == before) {
                lines.last() += p
                continue
            }
            // Found and fixing week 8, A7 (g4b 2): Study's "Welcome / and setup / 30 min" beside "Spreadsheets / refresher ·
            // 45 min": a part alone on its line that wraps lets a small-word hold go when that puts the next part on its
            // last line with no extra line ("Welcome and / setup · 30 min"), so a row's length sits where its sibling's does.
            // Only a short last part (a length, a count): a place or a line of words still starts its own line.
            val at = lines.lastIndex
            val alone = lines[at].singleOrNull()
            val short = p.length <= SHORT_LAST && p == parts.last()
            val freed = if (!short || alone == null || firsts.containsKey(at) || lineCount(glue(alone)) < 2) null
            else LoneWordGlue.leadsLetGo(glue(alone), alone).firstOrNull { f -> lineCount(drawn(trial, firsts + (at to f))) == before }
            if (freed != null) {
                lines.last() += p
                firsts[at] = freed
            } else {
                lines += mutableListOf(p)
            }
        }
        // A one-word part alone on the last line takes the part before it down with it.
        val last = lines.last()
        if (lines.size > 1 && last.size == 1 && last[0].none { it == ' ' } && lines[lines.size - 2].size > 1) {
            last.add(0, lines[lines.size - 2].removeAt(lines[lines.size - 2].lastIndex))
        }
        // Found and fixing week 8, A7 (g5b 1): a part alone on its line that wraps is laid for its width as a title is, so
        // Week ahead's "Quarterly planning with / the design / and engineering leads" reads "Quarterly planning with the /
        // design and engineering leads".
        return lines.withIndex().joinToString(BREAK) { (i, l) ->
            if (l.size == 1) eased(l[0], glue(l[0]), lineCount)
            else l.withIndex().joinToString("$NBSP·$NBSP") { (j, part) -> firsts[i]?.takeIf { j == 0 } ?: glue(part) }
        }
    }

    /**
     * [glued] ([part] as the glue draws it) laid by [LoneWordGlue.eased] when the glue draws it exactly as
     * [LoneWordGlue.kept] does and it wraps; a part the glue holds otherwise (whole, or with its durations) stays as drawn.
     */
    private fun eased(part: String, glued: String, lineCount: (String) -> Int): String =
        if (lineCount(glued) > 1 && glued == LoneWordGlue.kept(part)) LoneWordGlue.eased(part, lineCount) else glued

    /**
     * [laid], unless laying it at its dots takes more than [maxLines] lines where the whole line fits in them: then the
     * line as [glue] makes it, so a dot break never cuts what was whole (A22: Car's "The Golf · Every year from the date
     * on the last certificate" fits two lines whole but three laid, and a row's line keeps two).
     */
    fun laidWithin(line: String, lineCount: (String) -> Int, glue: (String) -> String, maxLines: Int): String {
        val laid = laid(line, lineCount, glue)
        if (!laid.contains(BREAK) || lineCount(laid) <= maxLines) return laid
        val whole = glue(line)
        return if (lineCount(whole) <= maxLines) whole else laid
    }

    /** [laid] read back as one plain line, for search, speech and a screen test that compares it with its line. */
    fun plain(laid: String): String =
        RAISED_AT.replace(DateGlue.plain(laid)) { " · " + it.groupValues[1].lowercase() }.replace(BREAK, " · ")

    /** [laid]'s lines as the reader sees them, in plain spaces, for a screen test. */
    fun lines(laid: String): List<String> = DateGlue.plain(laid).split(BREAK).map { it.trimEnd() }

    /**
     * A glue for [laid] that keeps [line]'s own no-break spaces (walk-through 2026-11-22, A22: a Life page row's grey
     * line comes glued by its page, dates, counts and lone words, so Leave's Christmas row read "Mon 21 Dec – Fri 1 Jan · /
     * 7 work days"): [part] (plain or kept) comes back exactly as [line] draws it, so a line that fits reads as before and
     * a wrapped one keeps each part's glue. Glue only swaps a space for a no-break space, so a part sits at the same
     * place in [line] as in its plain words. A part that isn't in [line] is held by [PhraseGlue].
     */
    fun partAsDrawn(line: String, part: String): String {
        val p = DateGlue.plain(part)
        val at = if (p.isEmpty()) -1 else DateGlue.plain(line).indexOf(p)
        return if (at >= 0) line.substring(at, at + p.length) else PhraseGlue.kept(part)
    }

    /** True when a laid-out line (plain or kept) ends on a "·", for a screen test. */
    fun dotEndsLine(laidLine: String): Boolean = laidLine.trimEnd { it.isWhitespace() || it == NBSP }.endsWith("·")
}
