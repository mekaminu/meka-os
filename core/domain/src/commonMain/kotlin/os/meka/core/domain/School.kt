package os.meka.core.domain

import os.meka.core.sync.FieldValue
import os.meka.core.sync.Replica
import os.meka.core.sync.fv

/**
 * School rhythm (build plan V1, Meka approved 2026-10-10), slice 1: Theo's and Finn's school year, entered once by
 * typing one line at a time, and the week-ahead question "the boys are off on the 27th and you're in the office — who's
 * covering?". Plain, non-AI rules; nothing here leaves Meka's own synced data.
 *
 * One synced `school_item` entity per line (ADR-008 addendum 2026-10-10), of three kinds:
 * - [SchoolKind.OFF]: days with no school (term holidays, half term, INSET days, closures): "INSET 27 Oct",
 *   "Half term 26–30 Oct", "Christmas holidays 18 Dec – 4 Jan", "Theo off 3 Nov".
 * - [SchoolKind.DAY]: a one-off date to remember (non-uniform day, a trip, a payment due): "Non-uniform day Fri 13 Nov",
 *   "Finn's trip to the zoo 20 Nov".
 * - [SchoolKind.WEEKLY]: something every school week on one weekday (PE): "Alex PE Tue", "Finn swimming Thursdays".
 *
 * A child named in the line ("Theo", "Finn's") makes it theirs; otherwise it is both boys'. School days are Monday to
 * Friday, not a UK bank holiday and not inside a day off for that child.
 */
object SchoolFields {
    /** [SchoolKind.wire]. */
    const val KIND = "kind"
    const val TITLE = "title"
    /** One child's name ("Theo"), or empty for both. */
    const val WHO = "who"
    /** First day (epoch day); a weekly item's first week. */
    const val START = "startDay"
    /** Last day, inclusive (epoch day); a single day's is its start. */
    const val END = "endDay"
    /** ISO weekday 1..5 of a weekly item; 0 otherwise. */
    const val WEEKDAY = "weekday"
    const val ADDED_AT = "addedAtMs"
    /** The week-ahead question's answer for a day off: [SchoolRules.COVER_HOME] or [SchoolRules.COVER_COVERED]; null while open. */
    const val COVER = "cover"
    /** The days Meka chose to work from home for it (comma-separated epoch days), so the row can say so and Undo can take them back. */
    const val COVER_DAYS = "coverDays"
    const val DELETED = ActionableFields.DELETED
    /** Where a line came from: absent for one he typed, "council:<id>" for a council's holiday ([SchoolTerms]). */
    const val SOURCE = "source"
    /** The day the council's dates were checked against its page (epoch day); absent for typed lines. */
    const val CHECKED = "checkedDay"
}

enum class SchoolKind(val wire: String) {
    OFF("off"), DAY("day"), WEEKLY("weekly");

    companion object { fun of(wire: String?): SchoolKind? = entries.firstOrNull { it.wire == wire } }
}

/** A date or range in typed words ([SchoolRules.findSpan]): none, one that can't be right, or the days and the words left. */
sealed interface SpanFound {
    object None : SpanFound
    object Bad : SpanFound
    data class Days(val startDay: Long, val endDay: Long, val rest: String) : SpanFound
}

/** What one typed line says ([SchoolRules.read]). */
data class SchoolEntry(
    val kind: SchoolKind,
    val title: String,
    /** "Theo", "Finn", or "" for both. */
    val who: String,
    val startDay: Long,
    val endDay: Long,
    /** ISO weekday of a weekly item, else 0. */
    val weekday: Int = 0,
)

/** One stored school item. */
data class SchoolItem(
    val id: String,
    val kind: SchoolKind,
    val title: String,
    val who: String,
    val startDay: Long,
    val endDay: Long,
    val weekday: Int,
    val cover: String?,
    val coverDays: List<Long>,
    val addedAtMs: Long,
    /** [SchoolFields.SOURCE]: null for a line he typed. */
    val source: String? = null,
    val checkedDay: Long? = null,
)

/** A row in the School pane: "INSET day" · "Mon 27 Oct · Theo and Finn" · "You're working from home". */
data class SchoolRow(
    val id: String,
    val title: String,
    val line: String,
    /** A quieter line under it (the cover answer, or a weekly item's next one); null when there's nothing to add. */
    val note: String?,
    /** One sentence for TalkBack / VoiceOver. */
    val spoken: String,
    /** Where it came from, quietly: "Council dates · checked 14 Oct 2026 · check with the school"; null when he typed it. */
    val source: String? = null,
    /** A one-off date's day (epoch day), for its To a day… chips (Week board item (5) part 4); null on other rows. */
    val day: Long? = null,
    /** The first day still to come of a day off or a date (a day off under way: today), for the page shape's "5 days"; null for a weekly row. */
    val startDay: Long? = null,
    /** A day off's last day (epoch day), for the page's "26–30 Oct · Who's covering?"; null on other rows. */
    val endDay: Long? = null,
)

/**
 * The week-ahead question in Needs you: "Theo and Finn are off Mon 27 Oct" · "INSET day · in 5 days" · "You're in the
 * office that day. Who's covering?" with [homeLabel] and [coveredLabel].
 */
data class SchoolCover(
    val id: String,
    val title: String,
    val line: String,
    val question: String,
    /** What [homeLabel] changes: "Mon 27 Oct shows as work from home on both apps". */
    val detail: String,
    /** The office days it falls on (from today), in order: what [homeLabel] makes work-from-home days. */
    val days: List<Long>,
    val homeLabel: String = SchoolRules.HOME_LABEL,
    val coveredLabel: String = SchoolRules.COVERED_LABEL,
    val spoken: String,
    /**
     * Walk-through 2026-12-06, A9: why the day off's other work days need no cover ("leave booked", "from home",
     * "away"), when one reason covers them all; null when there are none or the reasons differ. School's row says it
     * ("Mon 26 only · leave booked 27–30"), so "2 office days to cover" beside a five-day half term adds up.
     */
    val freeReason: String? = null,
    /** The work days in the day off that need no cover, in order (from today). */
    val freeDays: List<Long> = emptyList(),
)

/**
 * The school's say on one day (slice 2): Today's header and the brief ("Theo: PE today"), the shutdown's tomorrow
 * ("Tomorrow · Theo: PE kit"). [spoken] is the screen reader's and the read-aloud brief's sentence.
 */
data class SchoolLine(val text: String, val spoken: String)

/** One school thing on a day ([SchoolRules.onDay]): a day off, a one-off date or a weekly thing, and whose it is. */
data class SchoolThing(val id: String, val kind: SchoolKind, val title: String, val who: String)

/** What answering a cover question did, so Undo can take it back. */
data class SchoolCoverDone(val id: String, val line: String, val homeDays: List<Long>)

data class SchoolView(
    /** Days off from today on, soonest first. */
    val off: List<SchoolRow>,
    /** One-off dates from today on, soonest first. */
    val dates: List<SchoolRow>,
    /** Every week, Monday first. */
    val weekly: List<SchoolRow>,
    /** Open week-ahead questions, soonest first. */
    val covers: List<SchoolCover>,
    /** "Next day off: INSET day · Mon 27 Oct", "Nothing off coming up", or the empty line when nothing is entered. */
    val summary: String,
    /** The next day off's title and first day from today (Ask's School tile: "Half term in 14 days"); null when none. */
    val nextOffTitle: String? = null,
    val nextOffDay: Long? = null,
    /** The council card: pick the school's council to fill in its holidays, or what's in and Remove all. */
    val terms: SchoolTermCard? = null,
    /** Where the school's INSET days are, with its website from About you (slice 3); set by the facade. */
    val inset: SchoolInsetLink? = null,
    /**
     * Walk-through 2026-11-22, A7: the office days still to cover over the next [SchoolRules.COVER_TILE_DAYS], across
     * every day off not answered yet (an INSET day a week past the question's lead counts too). Booked leave, home days
     * and trips are not office days ([WorkHours.atOffice]), so it agrees with Annual leave.
     */
    val toCover: Int = 0,
) {
    val isEmpty: Boolean get() = off.isEmpty() && dates.isEmpty() && weekly.isEmpty()

    companion object { val EMPTY = SchoolView(emptyList(), emptyList(), emptyList(), emptyList(), SchoolRules.EMPTY_LINE) }
}

object SchoolRules {
    /** The children's names in age order, from About you (the same children as the football fixtures' age groups). */
    val CHILDREN: List<String> get() = FootballRules.CHILDREN.entries.sortedBy { it.key }.map { it.value }

    const val MAX_TITLE = 60
    /** A day off longer than this is a typing slip, not a holiday (the summer holidays are about six and a half weeks). */
    const val MAX_SPAN_DAYS = 56
    /** How far ahead a date may be (the school year, plus a little). */
    const val MAX_DAYS_AHEAD = 400
    /** The cover question shows from this many days before the first office day off. */
    const val LEAD_DAYS = 7

    const val COVER_HOME = "home"
    const val COVER_COVERED = "covered"
    const val HOME_LABEL = "I'll work from home"
    const val COVERED_LABEL = "Covered"
    const val NO_SCHOOL = "No school"

    const val ADD_HINT = "Add… (INSET 2 Nov, Half term 26–30 Oct, Alex PE Tue)"
    const val EMPTY_LINE = "Nothing entered yet. Type the school's days off once, one line each, and PE days with the weekday."
    const val NOTHING_OFF = "Nothing off coming up"
    const val NOT_READ = "Navilife couldn't read a date in that. Try \"INSET 2 Nov\", \"Half term 26–30 Oct\" or \"Alex PE Tue\"."
    const val SHARED = "Only you see this for now; your partner's family page will show it once the family calendar is settled."

    private val I = setOf(RegexOption.IGNORE_CASE)
    private const val ORD = """(?:st|nd|rd|th)?"""
    private const val MONTH = """(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sep(?:t(?:ember)?)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)"""
    private const val WEEKDAY = """(mon(?:day)?|tue(?:s(?:day)?)?|wed(?:nesday)?|thu(?:r(?:s(?:day)?)?)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?)"""
    private const val LEAD_WD = """(?:$WEEKDAY,?\s+)?"""
    private const val DASH = """\s*(?:-|–|—|to|until|till)\s*"""
    /** "27 Oct", "27th October 2026", "Oct 27", "27/10", "27/10/26", each with an optional weekday before it. */
    private const val DATE = """$LEAD_WD(?:(\d{1,2})$ORD\s+(?:of\s+)?$MONTH(?:\s+(\d{4}))?|$MONTH\s+(\d{1,2})$ORD(?:\s+(\d{4}))?|(\d{1,2})/(\d{1,2})(?:/(\d{4}|\d{2}))?)"""
    private val dateRe = Regex("""(?:^|[^\w/])$DATE(?![\w/])""", I)
    /** "26–30 Oct", "26th to 30th October 2026". */
    private val shortRange = Regex("""(?:^|[^\w/])$LEAD_WD(\d{1,2})$ORD$DASH$LEAD_WD(\d{1,2})$ORD\s+$MONTH(?:\s+(\d{4}))?(?![\w/])""", I)
    private val fullRange = Regex("""(?:^|[^\w/])$DATE$DASH$DATE(?![\w/])""", I)
    private val weekdayRe = Regex("""\b(?:(?:every|on)\s+)?$WEEKDAY(s)?\b""", I)
    private val bothRe = Regex("""\b(both(?:\s+boys)?|the\s+boys|boys|the\s+kids|kids|children)\b""", I)
    private val offRe = Regex("""\b(inset|training\s+day|holidays?|half[\s-]?term|closed|closure|strike|off|break|no\s+school|staff\s+day|bank\s+holiday)\b""", I)
    private val connectorsLead = Regex("""^(?:\s|,|;|:|-|–|—|&|and\b|from\b|on\b)+""", I)
    private val connectorsTail = Regex("""(?:\s|,|;|:|-|–|—|&|\band|\bfrom|\bon|\bevery|\bthe|\bby)+$""", I)

    /** Trimmed, inner runs of spaces made one. */
    fun tidy(text: String): String = text.trim().replace(Regex("""\s+"""), " ")

    /** "" → "Theo and Finn"; "Theo" → "Theo". */
    fun whoLabel(who: String): String = who.ifEmpty { CHILDREN.joinToString(" and ") }

    /** "Theo and Finn are off", "Theo is off". */
    fun offSubject(who: String): String = if (who.isEmpty()) "${whoLabel(who)} are off" else "$who is off"

    /**
     * What one typed line says, or null when it names no date or weekday MEKA can read (or a weekly or one-off item has
     * no title). [today] decides the year of a date typed without one: the next time it comes round (a day off already
     * under way counts from its end, so "Half term 26–30 Oct" typed on the 28th is this year's).
     */
    fun read(text: String, today: Long): SchoolEntry? {
        var s = tidy(text)
        if (s.isEmpty()) return null
        val named = CHILDREN.filter { Regex("""\b$it(?:'s|’s)?\b""", I).containsMatchIn(s) }
        val who = if (named.size == 1 && !bothRe.containsMatchIn(s)) named.single() else ""
        CHILDREN.forEach { s = s.replace(Regex("""\b$it(?:'s|’s)?\b""", I), " ") }
        s = s.replace(bothRe, " ")

        var start: Long? = null
        var end: Long? = null
        var weekday = 0
        when (val found = findSpan(s, today)) {
            SpanFound.Bad -> return null
            is SpanFound.Days -> { start = found.startDay; end = found.endDay; s = found.rest }
            SpanFound.None -> {
                val w = weekdayRe.find(s) ?: return null
                weekday = weekdayOf(w.groupValues[1])
                if (weekday > 5) return null
                s = s.removeRange(w.range)
            }
        }
        val title = cleanTitle(s)
        if (weekday > 0) {
            if (title.isEmpty()) return null
            return SchoolEntry(SchoolKind.WEEKLY, title, who, today, today, weekday)
        }
        val first = start ?: return null
        val last = end ?: first
        if (first > today + MAX_DAYS_AHEAD) return null
        val off = last > first || title.isEmpty() || offRe.containsMatchIn(title)
        if (!off) return SchoolEntry(SchoolKind.DAY, title, who, first, last)
        return SchoolEntry(SchoolKind.OFF, offTitle(title), who, first, last)
    }

    /** "inset" → "INSET day"; "off" / "day off" / "closed" / "" → "No school"; else the title as typed (first letter up). */
    fun offTitle(title: String): String {
        val t = title.lowercase()
        return when {
            t.isEmpty() || t in setOf("off", "day off", "days off", "no school", "closed", "school closed") -> NO_SCHOOL
            t == "inset" || t == "inset day" || t == "inset days" -> if (t.endsWith("days")) "INSET days" else "INSET day"
            else -> title.replace(Regex("""\binset\b""", I), "INSET")
        }
    }

    /**
     * The first date or range in [s] ("27 Oct", "26–30 Oct", "18 Dec – 4 Jan", "27/10/26"), with the words left over.
     * With no year, the next time it comes round from [today] (a range by its end); a typed year may go back as far as
     * [earliest] (annual leave already taken this leave year). A range that is back to front, over [MAX_SPAN_DAYS] or
     * gone is [SpanFound.Bad], so a line is refused rather than half read. Shared with annual leave ([LeaveRules.read]).
     */
    fun findSpan(s: String, today: Long, earliest: Long = today): SpanFound {
        val short = shortRange.find(s)
        if (short != null) {
            val g = short.groupValues
            val month = monthOf(g[5]) ?: return SpanFound.Bad
            val year = g[6].toIntOrNull()
            val span = rangeDays(g[2].toInt(), month, year, g[4].toInt(), month, year, today, earliest) ?: return SpanFound.Bad
            return SpanFound.Days(span.first, span.second, s.removeRange(short.range))
        }
        val full = fullRange.find(s)
        if (full != null) {
            val a = dateParts(full.groupValues.subList(1, 11)) ?: return SpanFound.Bad
            val b = dateParts(full.groupValues.subList(11, 21)) ?: return SpanFound.Bad
            val span = rangeDays(a.day, a.month, a.year, b.day, b.month, b.year, today, earliest) ?: return SpanFound.Bad
            return SpanFound.Days(span.first, span.second, s.removeRange(full.range))
        }
        val m = dateRe.find(s) ?: return SpanFound.None
        val p = dateParts(m.groupValues.subList(1, 11)) ?: return SpanFound.Bad
        val d = dayOf(p.day, p.month, p.year, today, earliest) ?: return SpanFound.Bad
        return SpanFound.Days(d, d, s.removeRange(m.range))
    }

    /**
     * The first date or range in [s] as [findSpan] finds it, for reading several from one pasted text: the days (null
     * when that one can't be right, so it is skipped rather than ending the read) and [s] with it taken out; null when
     * there is no date left.
     */
    fun findSpanAt(s: String, today: Long): Pair<Pair<Long, Long>?, String>? {
        shortRange.find(s)?.let { m ->
            val g = m.groupValues
            val month = monthOf(g[5])
            val year = g[6].toIntOrNull()
            val span = month?.let { rangeDays(g[2].toInt(), it, year, g[4].toInt(), it, year, today, today) }
            return span to s.replaceRange(m.range, " ")
        }
        fullRange.find(s)?.let { m ->
            val a = dateParts(m.groupValues.subList(1, 11))
            val b = dateParts(m.groupValues.subList(11, 21))
            val span = if (a != null && b != null) rangeDays(a.day, a.month, a.year, b.day, b.month, b.year, today, today) else null
            return span to s.replaceRange(m.range, " ")
        }
        val m = dateRe.find(s) ?: return null
        val day = dateParts(m.groupValues.subList(1, 11))?.let { dayOf(it.day, it.month, it.year, today) }
        return day?.let { it to it } to s.replaceRange(m.range, " ")
    }

    /** Words left after the date: connectors trimmed, at most [MAX_TITLE], first letter up. */
    fun cleanTitle(rest: String): String {
        var t = tidy(rest)
        repeat(3) { t = t.replace(connectorsLead, "").replace(connectorsTail, "").trim() }
        t = tidy(t).take(MAX_TITLE).trim()
        return t.replaceFirstChar { it.uppercase() }
    }

    private data class Parts(val day: Int, val month: Int, val year: Int?)

    /** The ten groups of [DATE]: weekday, d, month, y, month, d, y, d, m, y. */
    private fun dateParts(g: List<String>): Parts? = when {
        g[1].isNotEmpty() -> monthOf(g[2])?.let { Parts(g[1].toInt(), it, g[3].toIntOrNull()) }
        g[5].isNotEmpty() -> monthOf(g[4])?.let { Parts(g[5].toInt(), it, g[6].toIntOrNull()) }
        g[7].isNotEmpty() -> Parts(g[7].toInt(), g[8].toInt(), g[9].toIntOrNull()?.let { if (it < 100) 2000 + it else it })
        else -> null
    }

    private fun valid(day: Int, month: Int, year: Int) =
        month in 1..12 && day in 1..CivilDate.lengthOfMonth(year, month)

    /** A single date: with no year, the next time it comes round (today counts); a typed year back to [earliest]. */
    private fun dayOf(day: Int, month: Int, year: Int?, today: Long, earliest: Long = today): Long? {
        val thisYear = CivilDate.fromEpochDay(today).year
        if (year != null) return if (valid(day, month, year)) CivilDate.toEpochDay(year, month, day).takeIf { it >= earliest } else null
        for (y in thisYear..thisYear + 1) {
            if (!valid(day, month, y)) continue
            val d = CivilDate.toEpochDay(y, month, day)
            if (d >= today) return d
        }
        return null
    }

    /**
     * A range: with no years, the next time its end comes round, its start in the same year unless it falls later in
     * the year than the end ("18 Dec – 4 Jan"). At most [MAX_SPAN_DAYS] long and not over yet.
     */
    private fun rangeDays(d1: Int, m1: Int, y1: Int?, d2: Int, m2: Int, y2: Int?, today: Long, earliest: Long = today): Pair<Long, Long>? {
        val endDay = dayOf(d2, m2, y2 ?: y1, today, earliest) ?: return null
        val endYear = CivilDate.fromEpochDay(endDay).year
        val startYear = y1 ?: if (m1 > m2 || (m1 == m2 && d1 > d2)) endYear - 1 else endYear
        if (!valid(d1, m1, startYear)) return null
        val startDay = CivilDate.toEpochDay(startYear, m1, d1)
        if (endDay < startDay || endDay - startDay >= MAX_SPAN_DAYS) return null
        return startDay to endDay
    }

    private fun monthOf(s: String): Int? = when (s.lowercase().take(3)) {
        "jan" -> 1; "feb" -> 2; "mar" -> 3; "apr" -> 4; "may" -> 5; "jun" -> 6
        "jul" -> 7; "aug" -> 8; "sep" -> 9; "oct" -> 10; "nov" -> 11; "dec" -> 12
        else -> null
    }

    private fun weekdayOf(s: String): Int = when (s.lowercase().take(3)) {
        "mon" -> 1; "tue" -> 2; "wed" -> 3; "thu" -> 4; "fri" -> 5; "sat" -> 6
        else -> 7
    }

    // ---- Reading the stored items ----

    private fun Map<String, FieldValue>.f(field: String): FieldValue = this[field] ?: FieldValue.Null

    /** The live items from each entity's fields (id → fields); unreadable ones are skipped. */
    fun items(entities: Map<String, Map<String, FieldValue>>): List<SchoolItem> = entities.mapNotNull { (id, s) ->
        if (s.f(SchoolFields.DELETED).boolOrNull == true) return@mapNotNull null
        val kind = SchoolKind.of(s.f(SchoolFields.KIND).textOrNull) ?: return@mapNotNull null
        val title = s.f(SchoolFields.TITLE).textOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val start = s.f(SchoolFields.START).longOrNull ?: return@mapNotNull null
        val end = s.f(SchoolFields.END).longOrNull ?: start
        val weekday = (s.f(SchoolFields.WEEKDAY).longOrNull ?: 0L).toInt()
        if (kind == SchoolKind.WEEKLY && weekday !in 1..5) return@mapNotNull null
        SchoolItem(
            id, kind, title, s.f(SchoolFields.WHO).textOrNull.orEmpty(), start, maxOf(start, end), weekday,
            s.f(SchoolFields.COVER).textOrNull?.takeIf { it == COVER_HOME || it == COVER_COVERED },
            WorkHours.decodeHomeDays(s.f(SchoolFields.COVER_DAYS).textOrNull).sorted(),
            s.f(SchoolFields.ADDED_AT).longOrNull ?: 0L,
            s.f(SchoolFields.SOURCE).textOrNull?.takeIf { it.isNotBlank() },
            s.f(SchoolFields.CHECKED).longOrNull,
        )
    }

    /** What adding [e] writes. */
    fun fields(e: SchoolEntry, nowMs: Long): Map<String, FieldValue> = mapOf(
        SchoolFields.KIND to e.kind.wire.fv(),
        SchoolFields.TITLE to e.title.fv(),
        SchoolFields.WHO to e.who.fv(),
        SchoolFields.START to e.startDay.fv(),
        SchoolFields.END to e.endDay.fv(),
        SchoolFields.WEEKDAY to e.weekday.toLong().fv(),
        SchoolFields.ADDED_AT to nowMs.fv(),
    )

    /** Whether [who]'s off on [day] ("" asks for either boy being off counts only when both are). */
    private fun offOn(items: List<SchoolItem>, day: Long, who: String): Boolean = items.any {
        it.kind == SchoolKind.OFF && day in it.startDay..it.endDay && (it.who.isEmpty() || it.who == who)
    }

    /**
     * A school day for [who] ("" for both): Monday to Friday, not a bank holiday and not a day off for them. For both,
     * a day off for one boy still leaves the other at school, so it is a school day.
     */
    fun isSchoolDay(items: List<SchoolItem>, day: Long, who: String, holidays: HolidayCalendar): Boolean {
        if (CivilDate.isoDayOfWeek(day) > 5 || holidays.isHoliday(day)) return false
        if (who.isEmpty()) return CHILDREN.any { !offOn(items, day, it) }
        return !offOn(items, day, who)
    }

    /** A weekly item's next school day from [today] on (within a term's length), or null. */
    fun nextWeekly(item: SchoolItem, items: List<SchoolItem>, today: Long, holidays: HolidayCalendar): Long? {
        var d = today + (item.weekday - CivilDate.isoDayOfWeek(today)).mod(7)
        repeat(12) {
            if (isSchoolDay(items, d, item.who, holidays)) return d
            d += 7
        }
        return null
    }

    /** "Today", "Tomorrow", else "Mon 27 Oct". */
    private fun dayWord(day: Long, today: Long): String = when (day) {
        today -> "Today"
        today + 1 -> "Tomorrow"
        else -> CivilDate.shortLabel(day)
    }

    /** "Mon 27 Oct", "Mon 26 – Fri 30 Oct", "Fri 18 Dec – Mon 4 Jan". */
    fun spanLabel(first: Long, last: Long): String = CalendarAgenda.spanLabel(first, last)

    /** "today", "tomorrow", "in 5 days". */
    private fun inDays(day: Long, today: Long): String = when (val n = day - today) {
        0L -> "today"
        1L -> "tomorrow"
        else -> "in $n days"
    }

    private fun coverNote(item: SchoolItem): String? = when (item.cover) {
        COVER_HOME -> if (item.coverDays.isEmpty()) "You're working from home" else
            "You're working from home ${item.coverDays.joinToString(", ") { CivilDate.shortLabel(it) }}"
        COVER_COVERED -> "Covered"
        else -> null
    }

    /**
     * The School pane and the week-ahead questions. [hours] says which days Meka works and which he works from home
     * (its holidays are the bank holidays).
     */
    fun view(items: List<SchoolItem>, today: Long, hours: WorkHours, known: Set<String> = emptySet()): SchoolView {
        val off = items.filter { it.kind == SchoolKind.OFF && it.endDay >= today }
            .sortedWith(compareBy<SchoolItem> { it.startDay }.thenBy { it.addedAtMs }.thenBy { it.id })
        val dates = items.filter { it.kind == SchoolKind.DAY && it.startDay >= today }
            .sortedWith(compareBy<SchoolItem> { it.startDay }.thenBy { it.addedAtMs }.thenBy { it.id })
        val weekly = items.filter { it.kind == SchoolKind.WEEKLY }
            .sortedWith(compareBy<SchoolItem> { it.weekday }.thenBy { it.addedAtMs }.thenBy { it.id })
        val offRows = off.map { o ->
            val line = "${spanLabel(o.startDay, o.endDay)} · ${whoLabel(o.who)}"
            val note = coverNote(o)
            val source = SchoolTerms.sourceLine(o)
            SchoolRow(o.id, o.title, line, note, listOfNotNull(o.title, line, note, source).joinToString(". "), source, startDay = maxOf(o.startDay, today), endDay = o.endDay)
        }
        val dateRows = dates.map { d ->
            val line = "${dayWord(d.startDay, today)} · ${whoLabel(d.who)}"
            val note = reminderNote(d, today)
            val source = SchoolTerms.sourceLine(d)
            SchoolRow(d.id, d.title, line, note, listOfNotNull(d.title, line, note, source).joinToString(". "), source, day = d.startDay, startDay = d.startDay)
        }
        val weeklyRows = weekly.map { w ->
            val line = "Every ${CivilDate.DAY_LONG[w.weekday - 1]} · ${whoLabel(w.who)}"
            val note = nextWeekly(w, items, today, hours.holidays)?.let { "Next: ${dayWord(it, today)}" }
            // School logistics from email, slice 3: a weekly day added from the school's email says so.
            val source = SchoolTerms.sourceLine(w)
            SchoolRow(w.id, w.title, line, note, listOfNotNull(w.title, line, note, source).joinToString(". "), source)
        }
        val summary = when {
            items.isEmpty() -> EMPTY_LINE
            off.isEmpty() -> NOTHING_OFF
            else -> off.first().let { "Next day off: ${it.title} · ${spanLabel(maxOf(it.startDay, today), it.endDay)}" }
        }
        val firstOff = off.firstOrNull()
        return SchoolView(
            offRows, dateRows, weeklyRows, covers(off, today, hours), summary,
            firstOff?.title, firstOff?.let { maxOf(it.startDay, today) },
            SchoolTerms.card(items, today, known),
            toCover = toCover(off, today, hours),
        )
    }

    /** School's middle number looks this far ahead (two weeks) for office days to cover. */
    const val COVER_TILE_DAYS = 14

    /** The office days still to cover over the next [COVER_TILE_DAYS] across every day off not answered yet. */
    fun toCover(items: List<SchoolItem>, today: Long, hours: WorkHours): Int =
        items.filter { it.kind == SchoolKind.OFF && it.cover == null && it.endDay >= today }
            .flatMap { o -> (maxOf(o.startDay, today)..minOf(o.endDay, today + COVER_TILE_DAYS)).filter { hours.atOffice(it) } }
            .distinct().size

    /**
     * The week-ahead questions: each day off not answered yet that falls on office days (work days that aren't
     * work-from-home days) from today on, shown from [LEAD_DAYS] before the first of them.
     */
    fun covers(items: List<SchoolItem>, today: Long, hours: WorkHours): List<SchoolCover> =
        items.filter { it.kind == SchoolKind.OFF && it.cover == null && it.endDay >= today }
            .mapNotNull { o ->
                val days = (maxOf(o.startDay, today)..o.endDay).filter { hours.atOffice(it) }
                val first = days.firstOrNull() ?: return@mapNotNull null
                if (first - today > LEAD_DAYS) return@mapNotNull null
                val title = "${offSubject(o.who)} ${spanLabel(o.startDay, o.endDay)}"
                val line = "${o.title} · ${inDays(first, today)}"
                val question = when {
                    days.size == 1 && o.startDay == o.endDay -> "You're in the office that day. Who's covering?"
                    days.size == 1 -> "You're in the office on ${CivilDate.shortLabel(first)}. Who's covering?"
                    days.size <= 3 -> "You're in the office on ${listWords(days.map { LocalClock.DAY_SHORT[CivilDate.isoDayOfWeek(it) - 1] })}. Who's covering?"
                    else -> "You're in the office on ${days.size} of those days. Who's covering?"
                }
                val detail = if (days.size == 1) "${CivilDate.shortLabel(first)} shows as work from home on both apps"
                else "Those ${days.size} days show as work from home on both apps"
                val free = (maxOf(o.startDay, today)..o.endDay).filter { WorkModeRules.isWorkDay(hours.schedule, hours.holidays, it) && !hours.atOffice(it) }
                val reason = free.map { freeReason(it, hours) }.distinct().singleOrNull()
                SchoolCover(o.id, title, line, question, detail, days, spoken = "$title. $line. $question",
                    freeReason = reason, freeDays = if (reason == null) emptyList() else free)
            }

    const val FREE_LEAVE = "leave booked"
    const val FREE_HOME = "from home"
    const val FREE_AWAY = "away"
    const val FREE_OFF = "off work"

    /** Why a work day isn't an office day: booked leave, a trip, a home day, or a "Work off" day. */
    private fun freeReason(day: Long, hours: WorkHours): String = when (day) {
        in hours.leaveDays -> FREE_LEAVE
        in hours.away -> FREE_AWAY
        in hours.homeDays -> FREE_HOME
        else -> FREE_OFF
    }

    private fun listWords(words: List<String>): String =
        if (words.size <= 1) words.joinToString() else words.dropLast(1).joinToString(", ") + " and " + words.last()

    /** The undo bar's line after answering: "Working from home Mon 27 Oct" · "Covered · INSET day". */
    fun coverLine(cover: SchoolCover, home: Boolean, item: String): String =
        if (home) "Working from home ${cover.days.joinToString(", ") { CivilDate.shortLabel(it) }}" else "$COVERED_LABEL · $item"

    // ---- Slice 2: the school day on Today, in the brief and the evening before ----

    /** Weekly things that need something packed the evening before: "PE" → "PE kit", "Swimming" → "Swimming kit". */
    private val kitRe = Regex("""\b(pe|games|sports?|swim(?:ming)?|football|gym(?:nastics)?|dance|forest\s+school)\b""", I)

    /**
     * What the school says about [day]: days off on a weekday that isn't a bank holiday (the holiday says it already),
     * one-off dates on that day, then weekly things on that weekday when it is a school day for that boy. In that order,
     * each in the order entered.
     */
    fun onDay(items: List<SchoolItem>, day: Long, holidays: HolidayCalendar): List<SchoolThing> {
        val ordered = items.sortedWith(compareBy<SchoolItem> { it.addedAtMs }.thenBy { it.id })
        val weekday = CivilDate.isoDayOfWeek(day)
        val off = if (weekday > 5 || holidays.isHoliday(day)) emptyList()
        else ordered.filter { it.kind == SchoolKind.OFF && day in it.startDay..it.endDay }
        val dates = ordered.filter { it.kind == SchoolKind.DAY && day in it.startDay..it.endDay }
        val weekly = ordered.filter { it.kind == SchoolKind.WEEKLY && it.weekday == weekday && day >= it.startDay && isSchoolDay(items, day, it.who, holidays) }
        return (off + dates + weekly).map { SchoolThing(it.id, it.kind, it.title, it.who) }
    }

    /** "Theo: PE", "INSET day" (both boys' things carry no name); the evening before, a PE day reads "Theo: PE kit". */
    fun thingText(t: SchoolThing, kit: Boolean = false): String {
        val title = if (kit && t.kind == SchoolKind.WEEKLY && kitRe.containsMatchIn(t.title) && !t.title.endsWith(" kit", ignoreCase = true)) "${t.title} kit" else t.title
        return if (t.who.isEmpty()) title else "${t.who}: $title"
    }

    /** "Theo has PE", "Theo is off", "INSET day, no school", "Non-uniform day". */
    fun spokenThing(t: SchoolThing): String = when {
        t.kind == SchoolKind.OFF && t.who.isNotEmpty() -> "${t.who} is off" + if (t.title == NO_SCHOOL) "" else ", ${t.title}"
        t.kind == SchoolKind.OFF -> if (t.title == NO_SCHOOL) "no school" else "${t.title}, no school"
        t.who.isNotEmpty() -> "${t.who} has ${t.title}"
        else -> t.title
    }

    /** Today's header and the brief: "Theo: PE today", "INSET day · Finn: Swimming today"; null when the school says nothing. */
    fun todayLine(items: List<SchoolItem>, today: Long, holidays: HolidayCalendar): SchoolLine? {
        val things = onDay(items, today, holidays).takeIf { it.isNotEmpty() } ?: return null
        return SchoolLine(things.joinToString(" · ") { thingText(it) } + " today", "School today: " + listWords(things.map(::spokenThing)) + ".")
    }

    /** The evening before, in the shutdown's tomorrow: "Tomorrow · Theo: PE kit · Non-uniform day"; null when nothing. */
    fun tomorrowLine(items: List<SchoolItem>, today: Long, holidays: HolidayCalendar): SchoolLine? {
        val things = onDay(items, today + 1, holidays).takeIf { it.isNotEmpty() } ?: return null
        val spoken = things.map { t ->
            val kit = thingText(t, kit = true)
            if (kit != thingText(t)) "${t.who.ifEmpty { "the boys" }} ${if (t.who.isEmpty()) "need" else "needs"} ${kit.substringAfter(": ")}" else spokenThing(t)
        }
        return SchoolLine("Tomorrow · " + things.joinToString(" · ") { thingText(it, kit = true) }, "School tomorrow: " + listWords(spoken) + ".")
    }

    // ---- Slice 2b: Ask and Talk know the school year ----

    /** Lines sent with a question at most: [ASK_OFF] days off, [ASK_DATES] dates and [ASK_WEEKLY] weekly things. */
    const val ASK_OFF = 4
    const val ASK_DATES = 2
    const val ASK_WEEKLY = 2

    /**
     * The school year as MEKA describes it to the model (Ask's `school` lines), so "when's half term?", "are the boys
     * off on Monday?" and "when's Theo's PE?" can be answered: days off still to come or under way (soonest first, with
     * Meka's cover answer), one-off dates from today on, and weekly things with their next school day. Meka's own typed
     * lines, so never untrusted. Empty when nothing is entered.
     */
    fun askLines(items: List<SchoolItem>, today: Long, holidays: HolidayCalendar): List<String> {
        val off = items.filter { it.kind == SchoolKind.OFF && it.endDay >= today }
            .sortedWith(compareBy<SchoolItem> { it.startDay }.thenBy { it.addedAtMs }.thenBy { it.id }).take(ASK_OFF)
            .map { o ->
                val cover = when (o.cover) {
                    COVER_HOME -> "Meka working from home"
                    COVER_COVERED -> "covered"
                    else -> null
                }
                val council = SchoolTerms.councilOf(o.source)?.let { "council's date, the school may differ" }
                listOfNotNull("Day off", o.title, spanLabel(o.startDay, o.endDay), whoLabel(o.who), cover, council).joinToString(" · ")
            }
        val dates = items.filter { it.kind == SchoolKind.DAY && it.startDay >= today }
            .sortedWith(compareBy<SchoolItem> { it.startDay }.thenBy { it.addedAtMs }.thenBy { it.id }).take(ASK_DATES)
            .map { d -> "School date · ${d.title} · ${CivilDate.shortLabel(d.startDay)} · ${whoLabel(d.who)}" }
        val weekly = items.filter { it.kind == SchoolKind.WEEKLY }
            .sortedWith(compareBy<SchoolItem> { it.weekday }.thenBy { it.addedAtMs }.thenBy { it.id }).take(ASK_WEEKLY)
            .map { w ->
                val next = nextWeekly(w, items, today, holidays)?.let { "next ${CivilDate.shortLabel(it)}" }
                listOfNotNull("Every ${CivilDate.DAY_LONG[w.weekday - 1]}", w.title, whoLabel(w.who), next).joinToString(" · ")
            }
        return off + dates + weekly
    }

    // ---- Slice 2b(ii): heads-ups for the cover question and the school's dates ----

    /** The cover question's heads-up goes out at 09:00 on the day it starts showing ([LEAD_DAYS] before). */
    const val COVER_NOTICE_MIN = 9 * 60
    /** Something to pay, sign or send back: a heads-up at 09:00 this many days before its date. */
    const val DUE_LEAD_DAYS = 2
    const val DUE_NOTICE_MIN = 9 * 60
    /** Any other one-off date (a trip, a non-uniform day): a heads-up the evening before at 19:00, gone by 08:00. */
    const val EVE_NOTICE_MIN = 19 * 60
    const val EVE_STALE_MIN = 8 * 60

    /** A one-off date that is a deadline rather than a day out: "Trip payment", "Consent form", "Reply slip". */
    private val dueRe = Regex("""(£|\b(?:pay|payment|paid|money|cost|fee|form|consent|slip|reply|return|deadline|due|sign|order)\b)""", I)

    /** Whether a one-off date is something to pay, sign or send back by then. */
    fun isDue(title: String): Boolean = dueRe.containsMatchIn(title)

    /** When a one-off date's heads-up goes out (local day and minute), for the notice and the row's note. */
    private fun dateNoticeAt(d: SchoolItem): Pair<Long, Int> =
        if (isDue(d.title)) (d.startDay - DUE_LEAD_DAYS) to DUE_NOTICE_MIN else (d.startDay - 1) to EVE_NOTICE_MIN

    /** The Dates row's note: "Reminder Wed 18 Nov, 09:00" · "Reminder the evening before"; null once it has gone out. */
    fun reminderNote(d: SchoolItem, today: Long): String? {
        if (d.kind != SchoolKind.DAY) return null
        val (day, _) = dateNoticeAt(d)
        return when {
            day < today -> null
            !isDue(d.title) -> "Reminder the evening before"
            else -> "Reminder ${CivilDate.shortLabel(day)}, ${LocalClock.formatMinute(DUE_NOTICE_MIN)}"
        }
    }

    /**
     * The school's heads-ups (source [NoticeSource.SCHOOL]), through the governor like every other notice, so quiet
     * hours and the digests apply:
     * - each open week-ahead question ([covers]) at 09:00 on the day it first shows, standing until the first office day
     *   off begins: "Theo and Finn are off Mon 27 Oct" · "You're in the office that day. Who's covering?" (Needs you);
     * - a one-off date that is something to pay, sign or send back ([isDue]) at 09:00 [DUE_LEAD_DAYS] days before,
     *   standing until the day is over: "Due Fri 20 Nov · Finn: Trip payment";
     * - any other one-off date (a trip, a non-uniform day) the evening before at 19:00, gone by 08:00 on the day:
     *   "Tomorrow · Finn: Trip to the zoo".
     * One posted once per key; nothing for days off (Today's header says those) or weekly things (the shutdown's
     * tomorrow says "Theo: PE kit").
     */
    fun notices(items: List<SchoolItem>, covers: List<SchoolCover>, nowMs: Long, cal: LocalCalendar): List<Notice> {
        val today = cal.epochDayOf(nowMs)
        val out = mutableListOf<Notice>()
        for (c in covers) {
            val first = c.days.firstOrNull() ?: continue
            out += Notice(
                key = "school:${c.id}:cover", source = NoticeSource.SCHOOL, tier = NoticeTier.HEADS_UP,
                title = c.title, text = c.question,
                atMs = cal.toEpochMs(first - LEAD_DAYS, COVER_NOTICE_MIN), target = NoticeTarget.NEEDS_YOU,
                expiresAtMs = cal.toEpochMs(first, 0),
            )
        }
        val dates = items.filter { it.kind == SchoolKind.DAY && it.startDay >= today }
            .sortedWith(compareBy<SchoolItem> { it.startDay }.thenBy { it.addedAtMs }.thenBy { it.id })
        for (d in dates) {
            val thing = thingText(SchoolThing(d.id, d.kind, d.title, d.who))
            val (day, minute) = dateNoticeAt(d)
            out += if (isDue(d.title)) Notice(
                key = "school:${d.id}:due:${d.startDay}", source = NoticeSource.SCHOOL, tier = NoticeTier.HEADS_UP,
                title = "Due ${dayWord(d.startDay, today).let { if (it == "Today" || it == "Tomorrow") it.lowercase() else it }} · $thing",
                text = "School · ${whoLabel(d.who)}",
                atMs = cal.toEpochMs(day, minute), target = NoticeTarget.TODAY,
                expiresAtMs = cal.toEpochMs(d.startDay + 1, 0),
            ) else Notice(
                key = "school:${d.id}:eve:${d.startDay}", source = NoticeSource.SCHOOL, tier = NoticeTier.HEADS_UP,
                title = "Tomorrow · $thing", text = "School · ${CivilDate.shortLabel(d.startDay)} · ${whoLabel(d.who)}",
                atMs = cal.toEpochMs(day, minute), target = NoticeTarget.TODAY,
                expiresAtMs = cal.toEpochMs(d.startDay, EVE_STALE_MIN),
            )
        }
        return out
    }

    /** The line after adding: "Added INSET day · Mon 27 Oct", "Added PE · every Tuesday · Theo". */
    fun addedLine(e: SchoolEntry): String = when (e.kind) {
        SchoolKind.WEEKLY -> "Added ${e.title} · every ${CivilDate.DAY_LONG[e.weekday - 1]} · ${whoLabel(e.who)}"
        else -> "Added ${e.title} · ${spanLabel(e.startDay, e.endDay)} · ${whoLabel(e.who)}"
    }
}

/** The school items on a replica. */
class School(
    private val replica: Replica,
    private val newId: () -> String,
    private val nowMs: () -> Long,
    private val calendar: LocalCalendar = LocalCalendar.UTC,
) {
    fun items(): List<SchoolItem> =
        SchoolRules.items(replica.entities(EntityTypes.SCHOOL_ITEM).associate { it.ref.entityId to it.fields })

    fun view(hours: WorkHours): SchoolView =
        SchoolRules.view(items(), calendar.epochDayOf(nowMs()), hours, known())

    /** Every school item id ever written, removed ones too (so a council holiday he removed isn't offered as new). */
    fun known(): Set<String> = replica.entities(EntityTypes.SCHOOL_ITEM, includeDeleted = true).map { it.ref.entityId }.toSet()

    /** Adds what [text] says ([SchoolRules.read]); null when MEKA couldn't read it (nothing is written). */
    fun add(text: String): Pair<String, SchoolEntry>? {
        val e = SchoolRules.read(text, calendar.epochDayOf(nowMs())) ?: return null
        val id = newId()
        replica.commitLocal(EntityTypes.SCHOOL_ITEM, id, SchoolRules.fields(e, nowMs()))
        return id to e
    }

    /** Removes [id] for good (entered by mistake); false when it isn't there. */
    fun remove(id: String): Boolean {
        live(id) ?: return false
        replica.commitLocal(EntityTypes.SCHOOL_ITEM, id, mapOf(SchoolFields.DELETED to true.fv()))
        return true
    }

    /**
     * Answers a day off's cover question: [home] records the office [days] Meka will work from home (the caller marks
     * them in work mode), else "Covered". False when it isn't there.
     */
    fun answer(id: String, home: Boolean, days: List<Long>): Boolean {
        live(id) ?: return false
        replica.commitLocal(EntityTypes.SCHOOL_ITEM, id, mapOf(
            SchoolFields.COVER to (if (home) SchoolRules.COVER_HOME else SchoolRules.COVER_COVERED).fv(),
            SchoolFields.COVER_DAYS to (if (home) WorkHours.encodeHomeDays(days.toSet()).fv() else FieldValue.Null),
        ))
        return true
    }

    /** Undo: the question is open again. */
    fun reopen(id: String): Boolean {
        live(id) ?: return false
        replica.commitLocal(EntityTypes.SCHOOL_ITEM, id, mapOf(SchoolFields.COVER to FieldValue.Null, SchoolFields.COVER_DAYS to FieldValue.Null))
        return true
    }

    private fun live(id: String) =
        replica.entity(EntityTypes.SCHOOL_ITEM, id)?.takeIf { it[SchoolFields.DELETED].boolOrNull != true }
}
