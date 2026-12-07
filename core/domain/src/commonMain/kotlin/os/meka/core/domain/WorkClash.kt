package os.meka.core.domain

/** What an event clashes with: work itself, the morning commute ([LEAVING]) or the commute home ([HOME]). */
enum class ClashWith { WORK, LEAVING, HOME }

/**
 * An event during Meka's work hours (Fold review 2026-10-12, bug 4: Wed 14 Oct "Training 16:55–17:55" overlapped
 * "Work until 17:30" and nothing said so), or — on an office day — while he is still on his way there or back (the
 * commute counts everywhere, slice 3: "Training 18:00 — you're home about 18:50 · who's taking?"). Non-AI, pure,
 * built by [WorkClashRules].
 */
data class WorkClash(
    val eventId: String,
    val title: String,
    val startMs: Long,
    /** The event's local start minute (for "16:55" and the spoken "4:55"). */
    val startMinute: Int,
    /** Whose club training or fixture it is ("Alex" for U7s, "Sam" for U10s), when the title or calendar says. */
    val child: String?,
    /** Someone has to take a child (a club fixture, or training or practice): the line asks "who's taking?". */
    val needsCover: Boolean,
    /** "Work", or "Work from home" on a home day. */
    val workTitle: String,
    /** When work ends that day, "17:30". */
    val workUntil: String,
    /** When work ends, as a local minute (for the spoken "half past 5"). */
    val workUntilMinute: Int = 0,
    /** Work, or the commute either side of it on an office day ([CommuteRules.bands]). */
    val against: ClashWith = ClashWith.WORK,
    /** For a commute clash: when he leaves ([ClashWith.LEAVING]) or gets home ([ClashWith.HOME]), as a local minute. */
    val commuteMinute: Int = 0,
    /**
     * A work clash that also runs into the commute either side ([ClashWith.HOME] or [ClashWith.LEAVING]), with
     * [commuteMinute] when he gets home or leaves (walk-through 2026-12-01, A13, g3a 4: "Call with Priya" 17:00–17:45
     * ran past work's 17:30 into the 17:30 commute home and only "Clashes with work until 17:30" was said).
     */
    val alsoCommute: ClashWith? = null,
) {
    private val time: String get() = LocalClock.formatMinute(startMinute)
    private val commuteAt: String get() = LocalClock.formatMinute(commuteMinute)
    /** "you're home about 18:50" · "you leave about 07:40" */
    private val commuteWords: String
        get() = if ((alsoCommute ?: against) == ClashWith.HOME) "you're home about $commuteAt" else "you leave about $commuteAt"
    private val home: Boolean get() = workTitle == WorkHours.HOME_TITLE
    private val awayDay: Boolean get() = workTitle == WorkHours.AWAY_TITLE
    private val whileAt: String get() = when {
        awayDay -> "while you're away"
        home -> "while you're working from home"
        else -> "while you're at work"
    }
    private val question: String get() = if (child == null) "who's taking?" else "who's taking $child?"

    /**
     * The event row's mark, lit in the accent on Today and the Calendar: "Clashes with work · who's taking Alex?" for a
     * child's training or match, "Clashes with work until 17:30" for anything else.
     */
    val mark: String
        get() {
            if (against == ClashWith.WORK && alsoCommute != null) {
                return "Clashes with work and the commute · " + if (needsCover) question else commuteWords.removePrefix("you're ")
            }
            if (against != ClashWith.WORK) {
                return if (needsCover) commuteWords.replaceFirstChar { it.uppercase() } + " · $question"
                else if (against == ClashWith.HOME) "Before you're home · about $commuteAt" else "After you leave · about $commuteAt"
            }
            val what = when {
                awayDay -> "While you're away"
                home -> "Clashes with work from home"
                else -> "Clashes with work"
            }
            return if (needsCover) "$what · $question" else "$what until $workUntil"
        }

    /**
     * The quiet mark once the event is over (walk-through 2026-12-06, A10, g4a 8 / g4b 1): the morning's Dentist and
     * planning sat inside the shaded work hours with no mark at all, so the Agenda and the Week grid read as if only the
     * 17:00 call was noticed. An ended work clash says it in the past, drawn quiet like the past row: "Was during work"
     * · "Was during work from home" · "Was while you were away". A commute clash that's over says nothing (the journey
     * is past too).
     */
    val pastMark: String?
        get() = when {
            against != ClashWith.WORK -> null
            awayDay -> PAST_AWAY
            home -> PAST_HOME
            else -> PAST_WORK
        }

    /**
     * Today's line: "Training at 16:55 while you're at work — who's taking Alex?" · "Dentist at 10:00 while you're at
     * work until 17:30".
     */
    val line: String
        get() = if (against == ClashWith.WORK && alsoCommute != null) {
            val span = if (alsoCommute == ClashWith.HOME) "while you're at work until $workUntil and on your way home"
            else "on your way to work and at work"
            "$title at $time $span — $commuteWords" + (if (needsCover) " · $question" else "")
        }
        else if (against != ClashWith.WORK) "$title at $time — $commuteWords" + (if (needsCover) " · $question" else "")
        else if (needsCover) "$title at $time $whileAt — $question" else "$title at $time $whileAt until $workUntil"

    /**
     * Today's HEADS UP tile (walk-through 2026-12-06, A6, g5 5): the long [line] was cut in the 150 px tile, "Call with
     * Priya at 17:00 while you're…" over "you're home about 18:50". The tile says the event and its time, "Swimming
     * lesson at 18:30", and under it one short reason or the question: "before you're home at 18:50" · "at work until
     * 17:30" · "who's taking Alex?".
     */
    val tileValue: String get() = "$title at $time"

    /** The quieter line under [tileValue]; each fits the tile's two caption lines. */
    val tileLine: String
        get() = when {
            needsCover -> question
            against == ClashWith.WORK && alsoCommute == ClashWith.HOME -> "at work and on your way home"
            against == ClashWith.WORK && alsoCommute == ClashWith.LEAVING -> "on your way to work and at work"
            against == ClashWith.HOME -> "before you're home at $commuteAt"
            against == ClashWith.LEAVING -> "after you leave at $commuteAt"
            awayDay -> "while you're away"
            home -> "working from home until $workUntil"
            else -> "at work until $workUntil"
        }

    /**
     * As the brief says it, with [clock] saying times aloud and [said] the title ("Alex's under-sevens training"):
     * "Heads up: Alex's under-sevens training at 4:55, while you're at work. Who's taking Alex?"
     */
    fun spoken(said: String, clock: (Int) -> String): String {
        if (against == ClashWith.WORK && alsoCommute != null) {
            val first = if (alsoCommute == ClashWith.HOME) "Heads up: $said at ${clock(startMinute)}, while you're at work until ${clock(workUntilMinute)} and on your way home"
            else "Heads up: $said at ${clock(startMinute)}, on your way to work and at work"
            return if (needsCover) "$first. " + question.replaceFirstChar { it.uppercase() } else "$first."
        }
        if (against != ClashWith.WORK) {
            val first = if (against == ClashWith.HOME) "Heads up: $said at ${clock(startMinute)}, before you're home at about ${clock(commuteMinute)}"
            else "Heads up: $said at ${clock(startMinute)}, after you've left for work at about ${clock(commuteMinute)}"
            return if (needsCover) "$first. " + question.replaceFirstChar { it.uppercase() } else "$first."
        }
        val first = "Heads up: $said at ${clock(startMinute)}, $whileAt"
        return if (needsCover) "$first. " + question.replaceFirstChar { it.uppercase() }
        else "$first until ${clock(workUntilMinute)}."
    }

    companion object {
        const val PAST_WORK = "Was during work"
        const val PAST_HOME = "Was during work from home"
        const val PAST_AWAY = "Was while you were away"
    }
}

/**
 * Which of a day's events fall inside work hours. An event clashes when it is timed and overlaps a [WorkBlock] of its
 * day; all-day things, the fixtures feed (watching Barça isn't a clash) and Outlook (the work calendar's own
 * meetings) never do. A club fixture or training names the child from its age group in the title or, failing that,
 * the calendar's name ("OFC U7s" → Alex, "U10s" → Sam, [FootballRules.CHILDREN]).
 *
 * The commute counts everywhere, slice 3: with the day's [CommuteBand]s (office days only), an event that doesn't
 * overlap work but starts before he's home (overlaps the commute home) or after he's left (the morning commute) clashes
 * too. Work wins when an event overlaps both, and the clash says it runs into the commute too ([WorkClash.alsoCommute]).
 */
object WorkClashRules {
    /** Words that make an event something a child is taken to. */
    private val COVER_WORDS = setOf("TRAINING", "PRACTICE")

    fun clash(
        e: CalendarEvent, blocks: List<WorkBlock>, calendar: LocalCalendar, children: Map<String, String> = emptyMap(),
        commute: List<CommuteBand> = emptyList(),
    ): WorkClash? {
        if (e.allDay || e.isFixture || e.provider == "microsoft") return null
        val end = maxOf(e.endAtMs, e.startAtMs + 1)
        val w = blocks.firstOrNull { it.endMs > it.startMs && e.startAtMs < it.endMs && end > it.startMs }
        val overlapping = commute.firstOrNull { it.endMs > it.startMs && e.startAtMs < it.endMs && end > it.startMs }
        val band = if (w != null) null else overlapping
        if (w == null && band == null) return null
        // Work wins, but an event running from work into the journey says so (walk-through 2026-12-01, A13, g3a 4).
        val also = if (w == null) null else overlapping
        val words = e.title.split(Regex("[^A-Za-z0-9]+")).map { it.uppercase() }
        val club = FootballRules.isClubFixture(e)
        val cover = club || words.any { it in COVER_WORDS }
        // The age group in the title or calendar, else whom Meka set for the series ([ClubChildRules]).
        val child = if (!cover) null else ClubChildRules.child(e, children, calendar)
        return WorkClash(
            eventId = e.id, title = e.title.trim(), startMs = e.startAtMs,
            startMinute = calendar.minuteOfDay(e.startAtMs), child = child, needsCover = cover,
            workTitle = w?.title ?: WorkHours.TITLE,
            workUntil = LocalClock.formatMinute(w?.endMinute ?: 0), workUntilMinute = w?.endMinute ?: 0,
            against = when {
                band == null -> ClashWith.WORK
                band.toWork -> ClashWith.LEAVING
                else -> ClashWith.HOME
            },
            // When he leaves (the morning band's start) or gets home (the evening band's end).
            commuteMinute = when {
                band != null -> if (band.toWork) band.startMinute else band.endMinute
                also != null -> if (also.toWork) also.startMinute else also.endMinute
                else -> 0
            },
            alsoCommute = also?.let { if (it.toWork) ClashWith.LEAVING else ClashWith.HOME },
        )
    }

    /**
     * The row's mark for [clash]: its [WorkClash.mark] while the event is ahead or on, and once it is over only the quiet
     * past-tense [WorkClash.pastMark] (the quality gate's Calendar re-shot, 2026-10-22: the morning's Dentist, dimmed as
     * past, still said "Clashes with work until 17:30" at 17:15; walk-through 2026-12-06, A10: with no mark at all it
     * read as missed). Today and the Agenda draw a past row's mark in the quiet ink.
     */
    fun markWhileAhead(clash: WorkClash?, endMs: Long, nowMs: Long): String? =
        if (clash == null) null else if (endMs > nowMs) clash.mark else clash.pastMark

    /** Every clash among [events] with [blocks], in start order. */
    fun clashes(
        events: List<CalendarEvent>, blocks: List<WorkBlock>, calendar: LocalCalendar, children: Map<String, String> = emptyMap(),
        commute: List<CommuteBand> = emptyList(),
    ): List<WorkClash> =
        if (blocks.isEmpty() && commute.isEmpty()) emptyList()
        else events.mapNotNull { clash(it, blocks, calendar, children, commute) }.distinctBy { it.eventId }.sortedWith(compareBy({ it.startMs }, { it.title }))
}
