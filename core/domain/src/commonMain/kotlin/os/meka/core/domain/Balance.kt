package os.meka.core.domain

import os.meka.core.sync.FieldValue
import os.meka.core.sync.Replica
import os.meka.core.sync.fv

/**
 * Balance view (V2, slice 1, 2026-10-19): one Monday–Sunday week's time across work, family, health and himself, against
 * targets he sets. Shown in Review on both apps, for the week Review shows. Non-AI, pure, read only: everything is
 * counted from what Navilife already holds, nothing is inferred from free text beyond whole words in a title.
 *
 * Where the time comes from ([BalanceRules.count]):
 * - **Work**: Work mode's hours on each work day (leave, bank holidays and a "Work off" day don't count), less the
 *   part of a family, health or self event that falls inside them (a dentist at 14:00 isn't work), plus a timed event
 *   outside them whose title says it's work ("Client call", "Interview").
 * - **Family**: a child's club session or fixture ([childOf]), and events naming the family (Week ahead's family words,
 *   About you's names) or a family occasion ("Date night", "Birthday party").
 * - **Health** and **Self**: events whose title says so (gym, run, dentist… / reading, cinema, haircut…), and each day a
 *   habit with such a title was ticked, unless an event in its area that day is the same thing ([BalanceRules.sameThing]:
 *   a "Gym" tick on a day with "Gym class"): as long as its title says, else [HABIT_HEALTH_MIN] for a health habit,
 *   [HABIT_SELF_MIN] for a self one; a habit counted in steps or pages is listed with its ticked days and adds no time.
 *   (Walk-through 2026-12-01 A9: counting Choir as self took a reading tick off Monday, so 5 h 30 + 2 h read "7 h".)
 * In the week in progress only what has happened so far counts. All-day events, the matches he follows and events with
 * no clear area aren't counted (and [BalanceView.uncounted] says how many). Overlapping events in one area count once.
 *
 * Targets: one synced `context_mode` entity [ENTITY_ID] (ADR-008 addendum 2026-10-19), minutes a week per area,
 * last-writer-wins per field; absent = the default ([BalanceArea.defaultMin]; work = his own hours that week).
 *
 * Slice 2 (2026-10-19): each row also carries a four-week trend ([BalanceRules.trendMinutes], [BalanceRules.trend]): the
 * reviewed week and the three before, each counted the same way, with "Last 4 weeks · met in 2 · about 6 h a week".
 *
 * Slice 3 (2026-10-19): the week ahead carries one balance line for the week it shows, counted as planned
 * ([BalanceRules.weekAheadLine], [WeekAheadView.balance]).
 *
 * Slice 4 (2026-10-19): at most one nudge a week ([BalanceRules.nudge], [BalanceRules.notices]): on Thursday at 17:00
 * (after the 12:30 digest, before the 18:00 one and protected evenings), when family, health or his own time is well short of its target even with what's still planned that week, one
 * heads-up names the area most short ("Family time is short this week" · "3 h of 8 h with what's planned · 5 h to find
 * by Sunday"), opening Review. Nothing stored; its Notifications row lowers or silences it.
 *
 * Slice 5 (2026-10-19): "Count as …" ([BalanceView.unclear], [BalanceChoices]): an event with no clear area is listed
 * under the balance with Family, Health, Self, Work and Don't count; his choice is kept by the title's words (so a
 * weekly "Swim club" counts every week, past weeks included) in the synced field [BalanceRules.CHOICES_FIELD] and wins
 * over the word rules. Choices are listed under Targets, each with Forget.
 */
enum class BalanceArea(val label: String, val field: String, val defaultMin: Int?, val choices: List<Int>) {
    WORK("Work", "workMin", null, listOf(35, 40, 45, 50).map { it * 60 }),
    FAMILY("Family", "familyMin", 8 * 60, listOf(4, 6, 8, 10, 14).map { it * 60 }),
    HEALTH("Health", "healthMin", 3 * 60, listOf(2, 3, 4, 5, 7).map { it * 60 }),
    // Not SELF (nightly Mac run 2026-10-25): exported to Objective-C, an entry named SELF became the class method
    // +self, which the runtime calls while making the class, so the Mac app recursed until it crashed on Review.
    YOURSELF("Self", "selfMin", 2 * 60, listOf(1, 2, 3, 5).map { it * 60 }),
    ;

    companion object {
        /** An area by its name; "SELF" (the old name, still sent by older builds) is [YOURSELF]. */
        fun named(name: String): BalanceArea? = entries.firstOrNull { it.name == name } ?: if (name == "SELF") YOURSELF else null
    }
}

/**
 * One week of an area's trend (slice 2): the Monday it starts, "12 Oct", the minutes counted, [pct] of the trend's
 * scale (the biggest week or the target, whichever is more) for its little bar, whether it met its target (work: went
 * over), and whether it's the week in progress (counted so far).
 */
data class BalanceWeek(val weekStart: Long, val label: String, val minutes: Int, val pct: Int, val met: Boolean, val current: Boolean)

/** Slice 4: the week's one nudge, for the area most short of its target as planned. */
data class BalanceNudge(val weekStart: Long, val area: BalanceArea, val title: String, val text: String)

/**
 * Slice 5: an event the week had with no clear area, by its title's [key] (lower-case words): "Swim club", "Thu · 1 h"
 * (or "Tue, Thu · 2 h" when it came more than once), its minutes that week.
 */
data class BalanceUnclear(val key: String, val title: String, val line: String, val minutes: Int)

/** Slice 5: one choice he made: "Swim club" · "Health" ("Not counted"), by [key]. */
data class BalanceChoiceRow(val key: String, val title: String, val label: String)

/**
 * Slice 5: his "Count as …" choices, title key → area (null = don't count). Stored as one Text field,
 * "swim club=h|team lunch=n", newest first, at most [BalanceRules.MAX_CHOICES]; keys are lower-case letters, digits and
 * spaces only, so "|" and "=" never occur in one.
 */
data class BalanceChoices(val map: Map<String, BalanceArea?> = emptyMap(), val titles: Map<String, String> = emptyMap()) {
    /** Whether [key] has a choice, and which ([area] null = don't count). */
    fun has(key: String): Boolean = key in map
    fun area(key: String): BalanceArea? = map[key]

    companion object {
        val NONE = BalanceChoices()
        private fun code(a: BalanceArea?): String = when (a) {
            BalanceArea.WORK -> "w"; BalanceArea.FAMILY -> "f"; BalanceArea.HEALTH -> "h"; BalanceArea.YOURSELF -> "s"; null -> "n"
        }
        private fun area(code: String): Pair<Boolean, BalanceArea?> = when (code) {
            "w" -> true to BalanceArea.WORK; "f" -> true to BalanceArea.FAMILY; "h" -> true to BalanceArea.HEALTH
            "s" -> true to BalanceArea.YOURSELF; "n" -> true to null; else -> false to null
        }

        /** Reads the stored text; anything malformed is skipped. Entries keep their order (newest first). */
        fun decode(text: String?): BalanceChoices {
            if (text.isNullOrBlank()) return NONE
            val map = LinkedHashMap<String, BalanceArea?>()
            for (part in text.split('|')) {
                val eq = part.lastIndexOf('=')
                if (eq <= 0) continue
                val key = BalanceRules.key(part.substring(0, eq))
                val (ok, a) = area(part.substring(eq + 1).trim())
                if (!ok || key.isEmpty() || key in map) continue
                map[key] = a
                if (map.size >= BalanceRules.MAX_CHOICES) break
            }
            return BalanceChoices(map)
        }

        fun encode(map: Map<String, BalanceArea?>): String =
            map.entries.take(BalanceRules.MAX_CHOICES).joinToString("|") { (k, a) -> "$k=${code(a)}" }
    }
}

/**
 * One thing that counted: "Football U10s" · "Sat" · 90 min. [ticks] > 0: a habit counted in something other than time
 * ("Walk 10k steps"), listed with the days it was ticked and adding no minutes ([BalanceRules.untimed]).
 */
data class BalanceItem(val area: BalanceArea, val title: String, val day: Long, val minutes: Int, val ticks: Int = 0)

/** Week 8, A15: how a Balance figure reads: a met target (strong ink), work over its hours (amber), else grey. Never gold. */
enum class BalanceTone { MET, OVER, QUIET }

/** One area's row: "Family" · "6 h 30 of 8 h" · "1 h 30 to go"; [pct] of the target for its bar (0–100). */
data class BalanceRow(
    val area: BalanceArea,
    val label: String,
    val minutes: Int,
    val targetMin: Int,
    val pct: Int,
    /** "6 h 30 of 8 h" (work: "36 h of your 37 h 30"). */
    val line: String,
    /** "Met", "1 h 30 to go", "2 h short", "3 h over", "Within your hours"; null with nothing to say. */
    val status: String?,
    /**
     * A target met. Walk-through 2026-12-06 A14 (g3a 4, g3b 11): work over its target was lit too, so one ink meant
     * "over" on Work and "met" on the rows beside it; lit is only ever a good week, and work over has its own ([tone]).
     */
    val lit: Boolean,
    /** Up to [BalanceRules.MAX_ITEMS] of what counted, biggest first: "Football U10s · Sat · 1 h 30". */
    val items: List<String>,
    val moreItems: Int,
    /** The target's chips: minutes a week, the chosen one marked by [targetMin] (work's "Your hours" is [BalanceRules.YOUR_HOURS]). */
    val choices: List<Int>,
    /** The target is the default (not set by him). */
    val defaultTarget: Boolean,
    val spoken: String,
    /** Slice 2: the reviewed week and the [BalanceRules.TREND_WEEKS] - 1 before it, oldest first; empty without a trend. */
    val trend: List<BalanceWeek> = emptyList(),
    /** The target's height on the trend's scale (0–100), for its hairline. */
    val trendTargetPct: Int = 0,
    /** "Last 4 weeks · met in 2 · about 6 h 30 a week" (work: "over in 3"); null when all four are empty. */
    val trendLine: String? = null,
) {
    /** A14: work over its target (the status, the bar and the over weeks in amber, never as a met target). */
    val over: Boolean get() = area == BalanceArea.WORK && targetMin > 0 && minutes > targetMin

    /**
     * Week 8, A15: the ink of the status and the bar. A short area's bar was gold like a met one's, beside Review's one
     * gold button; now a met target is in the strong ink, a short one grey and work over its hours amber. Work within
     * its hours stays grey: its bar fills whether or not anything is met (walk-through 2026-11-22 A18, g4b 10).
     */
    val tone: BalanceTone get() = if (lit) BalanceTone.MET else if (over) BalanceTone.OVER else BalanceTone.QUIET

    /** A15: the ink of [w]'s little bar in the trend, the same three. */
    fun weekTone(w: BalanceWeek): BalanceTone =
        if (weekLit(w)) BalanceTone.MET else if (weekOver(w)) BalanceTone.OVER else BalanceTone.QUIET

    /** A14: [w] of this row's trend is a met week; work's over weeks never are (see [weekOver]). */
    fun weekLit(w: BalanceWeek): Boolean = w.met && area != BalanceArea.WORK

    /** A14: [w] is a week work went over its target, drawn in amber. */
    fun weekOver(w: BalanceWeek): Boolean = w.met && area == BalanceArea.WORK
}

data class BalanceView(
    val weekStart: Long,
    val isCurrent: Boolean,
    val rows: List<BalanceRow>,
    /** "2 of 3 targets met · work 3 h over" ("so far" in the week in progress). */
    val line: String,
    /** Where the time comes from, one line. */
    val sources: String,
    /** "4 events not counted · no clear area" or null. */
    val uncounted: String?,
    /** Slice 5: the events with no clear area, biggest first, at most [BalanceRules.MAX_UNCLEAR], for "Count as …". */
    val unclear: List<BalanceUnclear> = emptyList(),
    /** Slice 5: his choices (newest first), listed under Targets with Forget. */
    val choices: List<BalanceChoiceRow> = emptyList(),
    /** How many events [uncounted] counts (0 with none); [BalanceCountChoiceRules.foot] says it once over the rows. */
    val uncountedEvents: Int = 0,
) {
    companion object {
        val EMPTY = BalanceView(0, true, emptyList(), "", BalanceRules.SOURCES, null)
    }
}

object BalanceFields {
    val ALL: List<String> get() = BalanceArea.entries.map { it.field }
}

object BalanceRules {
    /**
     * Walk-through 2026-12-01 A9 (g4b 3): "40 h 15 of your 40 h 30" sat over "Your work hours · 39 h 30", the same words
     * for his target and for the part worked inside it. The split names where the time went, not whose hours they are.
     */
    const val INSIDE_HOURS = "Inside your hours"

    /** Walk-through 2026-12-27 A3 (g07 1): Work counted from his hours alone ("40 h 30 · your set hours"). */
    const val SET_HOURS = "your set hours"

    const val ENTITY_ID = "balance_targets"
    const val TITLE = "Balance"
    const val HABIT_HEALTH_MIN = 45
    const val HABIT_SELF_MIN = 30

    /**
     * Walk-through 2026-12-06 A8 (g3a 2): "Stretch for ten minutes · Mon · 45 min" — every health tick counted a flat
     * [HABIT_HEALTH_MIN], so Health read "9 h 30 of 3 h". A habit whose title says how long it takes ("ten minutes",
     * "20 min", "a 10-minute walk", "half an hour", "1 hour", "Walk 30m") counts that long a tick; one that doesn't
     * keeps the flat [HABIT_HEALTH_MIN] / [HABIT_SELF_MIN].
     */
    fun habitMinutes(title: String, area: BalanceArea): Int =
        saidMinutes(title) ?: if (area == BalanceArea.HEALTH) HABIT_HEALTH_MIN else HABIT_SELF_MIN

    /**
     * Walk-through 2026-12-13 A8 (g3a 1): "Walk 10k steps" counted a flat 45 min a tick, so six walks made Health read
     * "7 h 45 of 3 h", and the shot with one week of walks counted none. A habit measured in something other than time
     * (steps, pages, km, laps, reps, glasses…) has no length of its own: it is listed under its area with the days it was
     * ticked ("Walk 10k steps · ticked 6 days") and adds no time. A habit that says how long ([saidMinutes]) still counts.
     */
    fun untimed(title: String): Boolean = saidMinutes(title) == null && (QUANTITY.containsMatchIn(title) || STEPS.containsMatchIn(title))

    private val QUANTITY = Regex(
        """(?i)(?<![\w:])\d[\d,.]*\s?k?\s*(?:steps?|pages?|chapters?|km|kilomet(?:re|er)s?|miles?|laps?|lengths?|reps?|push-?ups?|sit-?ups?|squats?|glasses|litres?|liters?)\b""",
    )
    private val STEPS = Regex("""(?i)\bsteps\b""")

    /** "Walk 10k steps · ticked 6 days" ("ticked Mon" for one day). */
    internal fun ticksLine(title: String, days: List<Long>): String =
        "${title.take(40)} · ticked " +
            if (days.size == 1) LocalClock.DAY_SHORT[CivilDate.isoDayOfWeek(days[0]) - 1] else "${days.size} days"

    private val LENGTH_TOKEN = Regex("""(?<![\w:])(?:(\d{1,2})h(\d{0,2})|(\d{1,3})m)(?![\w:])""")
    private val HYPHEN_UNIT = Regex("""(?i)(\w)-(minutes?|mins?|hours?|hrs?)\b""")

    /** How long a title says it takes, in minutes (1 min to 8 h), or null when it doesn't say. */
    internal fun saidMinutes(title: String): Int? {
        // "10-minute" and "ten-min" read as "10 minute" so the spoken-length reader takes them.
        val spaced = HYPHEN_UNIT.replace(title, "$1 $2")
        val m = LENGTH_TOKEN.find(DayListSpoken.normalise(spaced)) ?: return null
        val min = m.groupValues[3].toIntOrNull()
            ?: ((m.groupValues[1].toIntOrNull() ?: return null) * 60 + (m.groupValues[2].toIntOrNull() ?: 0))
        return min.takeIf { it in 1..8 * 60 }
    }
    const val MAX_ITEMS = 3
    /** Slice 5: the synced field holding his "Count as …" choices, and how many are kept / listed. */
    const val CHOICES_FIELD = "areaTitles"
    const val MAX_CHOICES = 60
    const val MAX_UNCLEAR = 5
    /** The "Count as" chips: the areas, then [DONT_COUNT]. */
    const val DONT_COUNT = "NONE"
    val COUNT_AS: List<Pair<String, String>> = listOf(
        "FAMILY" to "Family", "HEALTH" to "Health", "YOURSELF" to "Self", "WORK" to "Work", DONT_COUNT to "Don't count",
    )
    /** The "Count as" codes in order, and a code's chip label (for the Mac, which can't read [COUNT_AS]'s pairs). */
    fun countAsCodes(): List<String> = COUNT_AS.map { it.first }
    fun countAsLabel(code: String): String = COUNT_AS.firstOrNull { it.first == code }?.second ?: code
    /** Slice 2: how many weeks the trend shows (the reviewed one included). */
    const val TREND_WEEKS = 4
    /** Work's chip for "his own hours" (clears the set target). */
    const val YOUR_HOURS = 0
    /**
     * The one grey line under Balance saying what is counted. Week 9 A12 (walk-through 2026-12-20, g06 3, g05 8): it was a
     * two-sentence paragraph open on the page in every review, repeating the "not counted" line above it; now one short
     * line within [SOURCES_MAX_WORDS], and what isn't counted (all-day events, matches you follow, steps and pages) is in
     * Review's help (Help › Review), where the rest of Balance's how-to already is.
     */
    const val SOURCES = "Counted from your calendar, work hours and ticked habits."
    const val SOURCES_MAX_WORDS = 10

    private val HEALTH = setOf(
        "gym", "run", "running", "jog", "jogging", "workout", "yoga", "pilates", "swim", "swimming", "physio", "physiotherapy",
        "dentist", "doctor", "doctors", "gp", "hospital", "walk", "walking", "hike", "hiking", "cycle", "cycling", "bike", "spin",
        "tennis", "padel", "squash", "badminton", "fitness", "stretch", "stretching", "crossfit", "boxing", "climbing",
        "bouldering", "parkrun", "massage", "sauna", "checkup", "optician", "vaccine", "jab", "weights", "hiit", "steps",
        "exercise", "physical", "therapy", "counselling", "nurse",
    )
    private val HEALTH_PHRASES = listOf("5 a side", "five a side", "check up")
    private val SELF = setOf(
        "read", "reading", "book", "books", "library", "course", "study", "studying", "learning", "learn", "haircut", "barber",
        "hairdresser", "hairdressers", "spa", "cinema", "film", "movie", "theatre", "theater", "concert", "gig", "museum",
        "gallery", "golf", "guitar", "piano", "hobby", "meditate", "meditation", "journal", "journaling", "podcast", "chess",
        "gaming", "pub", "drinks", "friends", "mates", "lads",
    )
    private val SELF_PHRASES = listOf("me time")
    private val FAMILY = setOf(
        "birthday", "party", "anniversary", "playdate", "nativity", "bedtime", "grandma", "grandad", "granny", "nan", "mum",
        "dad", "wife", "husband", "children", "son", "daughter",
    )
    private val FAMILY_PHRASES = listOf("date night", "sports day", "parents evening", "school run", "family day")
    private val WORK = setOf(
        "meeting", "call", "standup", "interview", "deadline", "client", "workshop", "offsite", "conference", "webinar",
        "presentation", "review", "sync", "1on1", "appraisal",
    )
    private val WORK_PHRASES = listOf("1 1", "one to one", "stand up")

    /** Lower-case words of [text] (letters and digits), read by hand so Kotlin/Native's regexes can't differ. */
    fun words(text: String): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        for (c in text.lowercase()) {
            if (c in 'a'..'z' || c in '0'..'9') sb.append(c) else if (sb.isNotEmpty()) { out += sb.toString(); sb.clear() }
        }
        if (sb.isNotEmpty()) out += sb.toString()
        return out
    }

    /** Slice 5: a title's key for "Count as …": its lower-case words joined by spaces, at most 60 characters. */
    fun key(title: String): String = words(title).joinToString(" ").take(60).trim()

    /** "Swim club" from the key "swim club". */
    fun keyTitle(key: String): String = key.replaceFirstChar { it.uppercaseChar() }

    private fun has(text: String, set: Set<String>, phrases: List<String>): Boolean {
        val ws = words(text)
        if (ws.any { it in set }) return true
        val joined = " " + ws.joinToString(" ") + " "
        return phrases.any { joined.contains(" $it ") }
    }

    /** Words too common to say a habit and an event are the same thing. */
    private val SAME_STOP = setOf(
        "the", "and", "for", "with", "ten", "five", "minutes", "mins", "min", "day", "daily", "morning", "night", "evening",
        "before", "after", "bedtime", "every", "time", "some", "your", "my", "our", "from", "into", "out",
    )

    /**
     * Whether a habit ticked and an event the same day are the same thing, so the tick isn't counted on top: they share a
     * word of three letters or more ("Gym" and "Gym class", "Read 20 pages" and "Reading group", "Run" and "Parkrun").
     */
    fun sameThing(habit: String, event: String): Boolean {
        val hs = words(habit).filter { it.length >= 3 && it !in SAME_STOP }
        val es = words(event).filter { it.length >= 3 && it !in SAME_STOP }
        return hs.any { h -> es.any { e -> e.contains(h) || h.contains(e) } }
    }

    /** The area a habit's title names (health or self only), or null. */
    fun habitArea(title: String): BalanceArea? = when {
        has(title, HEALTH, HEALTH_PHRASES) -> BalanceArea.HEALTH
        has(title, SELF, SELF_PHRASES) -> BalanceArea.YOURSELF
        else -> null
    }

    /**
     * The area a timed event counts for: a child's session or a family event first, then health, self, and work words;
     * null for no clear area. [childOf] says whose club session or fixture it is.
     */
    fun area(e: CalendarEvent, childOf: (CalendarEvent) -> String?): BalanceArea? {
        val text = listOfNotNull(e.title, e.calendarTitle, e.calendarName).joinToString(" · ")
        return when {
            childOf(e) != null -> BalanceArea.FAMILY
            WeekAheadRules.isFamilyEvent(e) || has(text, FAMILY, FAMILY_PHRASES) -> BalanceArea.FAMILY
            has(e.title, HEALTH, HEALTH_PHRASES) -> BalanceArea.HEALTH
            has(e.title, SELF, SELF_PHRASES) -> BalanceArea.YOURSELF
            has(e.title, WORK, WORK_PHRASES) -> BalanceArea.WORK
            else -> null
        }
    }

    /** "6 h 30", "8 h", "45 min", "0 h". */
    fun hours(min: Int): String = when {
        min <= 0 -> "0 h"
        min < 60 -> "$min min"
        min % 60 == 0 -> "${min / 60} h"
        else -> "${min / 60} h ${(min % 60).toString().padStart(2, '0')}"
    }

    private fun spokenHours(min: Int): String = when {
        min <= 0 -> "no time"
        min < 60 -> "$min minutes"
        min % 60 == 0 -> if (min == 60) "1 hour" else "${min / 60} hours"
        else -> (if (min / 60 == 1) "1 hour" else "${min / 60} hours") + " ${min % 60}"
    }

    /** Minutes covered by [spans] (start, end) after merging overlaps. */
    fun covered(spans: List<Pair<Long, Long>>): Long {
        var total = 0L
        var curStart = Long.MIN_VALUE
        var curEnd = Long.MIN_VALUE
        for ((s, e) in spans.filter { it.second > it.first }.sortedBy { it.first }) {
            if (s > curEnd) {
                if (curEnd > curStart) total += curEnd - curStart
                curStart = s; curEnd = e
            } else if (e > curEnd) curEnd = e
        }
        if (curEnd > curStart) total += curEnd - curStart
        return total / 60_000L
    }

    private fun overlap(a: Pair<Long, Long>, b: Pair<Long, Long>): Pair<Long, Long>? {
        val s = maxOf(a.first, b.first)
        val e = minOf(a.second, b.second)
        return if (e > s) s to e else null
    }

    /** The stored targets: area → minutes a week; an area absent (or 0 for work) uses its default. */
    fun targets(fields: Map<String, FieldValue>?): Map<BalanceArea, Int> = BalanceArea.entries.mapNotNull { a ->
        fields?.get(a.field)?.longOrNull?.toInt()?.takeIf { it in 30..100 * 60 }?.let { a to it }
    }.toMap()

    /** His own hours in the week starting [weekStart]: each work day's scheduled length. */
    fun scheduledMin(work: WorkHours, weekStart: Long): Int = (0..6).sumOf { i ->
        val day = weekStart + i
        if (!work.isWorkDay(day)) 0 else {
            val h = work.hoursOn(day)
            val len = h.endMinute - h.startMinute
            if (len > 0) len else len + LocalClock.MINUTES_PER_DAY
        }
    }

    /**
     * The week starting [weekStart] (a Monday) counted: what each area had, and the items that counted. [habits] are the
     * review's habits for that week (title, ticked Monday..Sunday).
     */
    fun count(
        weekStart: Long,
        nowMs: Long,
        cal: LocalCalendar,
        work: WorkHours,
        events: List<CalendarEvent>,
        habits: List<Pair<String, List<Boolean>>>,
        childOf: (CalendarEvent) -> String?,
        chosen: BalanceChoices = BalanceChoices.NONE,
    ): Pair<Map<BalanceArea, Int>, Pair<List<BalanceItem>, Int>> {
        val startMs = cal.toEpochMs(weekStart, 0)
        val endMs = minOf(cal.toEpochMs(weekStart + 7, 0), nowMs)
        if (endMs <= startMs) return BalanceArea.entries.associateWith { 0 } to (emptyList<BalanceItem>() to 0)
        val spans = BalanceArea.entries.associateWith { mutableListOf<Pair<Long, Long>>() }
        val items = mutableListOf<BalanceItem>()
        // What each area counted from the calendar on each day, so a habit tick that is the same thing isn't added twice.
        val areaDays = BalanceArea.entries.associateWith { mutableMapOf<Long, MutableList<String>>() }
        var uncounted = 0
        // Work blocks so far this week.
        val blocks = (0..6).flatMap { i -> work.blocks(weekStart + i, cal) }
            .mapNotNull { b -> overlap(b.startMs to b.endMs, startMs to endMs) }
        val nonWorkInBlocks = mutableListOf<Pair<Long, Long>>()
        for (e in events) {
            if (e.allDay || e.isFixture || e.endAtMs <= e.startAtMs) continue
            val span = overlap(e.startAtMs to e.endAtMs, startMs to endMs) ?: continue
            val k = if (chosen.map.isEmpty()) "" else key(e.title)
            val area = if (k.isNotEmpty() && chosen.has(k)) (chosen.area(k) ?: continue) else area(e, childOf)
            if (area == null) { uncounted++; continue }
            val inBlocks = blocks.mapNotNull { overlap(it, span) }
            if (area == BalanceArea.WORK) {
                // Work words inside his hours are already counted by the hours; only the part outside them is added.
                val outside = ((span.second - span.first) / 60_000L - covered(inBlocks)).toInt()
                if (outside <= 0) continue
                spans.getValue(area) += span
                items += BalanceItem(area, e.title.trim(), cal.epochDayOf(span.first), outside)
                continue
            }
            nonWorkInBlocks += inBlocks
            spans.getValue(area) += span
            areaDays.getValue(area).getOrPut(cal.epochDayOf(span.first)) { mutableListOf() } += e.title
            items += BalanceItem(area, e.title.trim(), cal.epochDayOf(span.first), ((span.second - span.first) / 60_000L).toInt())
        }
        val minutes = mutableMapOf<BalanceArea, Int>()
        val blockMin = covered(blocks).toInt()
        val outsideWork = covered(spans.getValue(BalanceArea.WORK)) - covered(spans.getValue(BalanceArea.WORK).flatMap { s -> blocks.mapNotNull { overlap(it, s) } })
        minutes[BalanceArea.WORK] = (blockMin - covered(nonWorkInBlocks).toInt() + outsideWork.toInt()).coerceAtLeast(0)
        for (a in listOf(BalanceArea.FAMILY, BalanceArea.HEALTH, BalanceArea.YOURSELF)) minutes[a] = covered(spans.getValue(a)).toInt()
        // Habits ticked, each on its own, unless that day's events in their area already hold the same thing.
        val today = cal.epochDayOf(nowMs)
        for ((title, days) in habits) {
            val area = habitArea(title) ?: continue
            val each = habitMinutes(title, area)
            val noTime = untimed(title)
            val ticked = mutableListOf<Long>()
            days.forEachIndexed { i, on ->
                val day = weekStart + i
                if (!on || day > today) return@forEachIndexed
                if (areaDays.getValue(area)[day].orEmpty().any { sameThing(title, it) }) return@forEachIndexed
                if (noTime) { ticked += day; return@forEachIndexed }
                minutes[area] = minutes.getValue(area) + each
                items += BalanceItem(area, title.trim(), day, each)
            }
            if (ticked.isNotEmpty()) items += BalanceItem(area, title.trim(), ticked.first(), 0, ticked.size)
        }
        // Walk-through 2026-11-22 A18 (g4b 10): "Your work hours · 40 h 30" under "40 h 30 of your 40 h 30" said it
        // twice; the hours are listed only beside work done outside them, where they show how the total splits.
        if (blockMin > 0 && items.any { it.area == BalanceArea.WORK }) {
            items += BalanceItem(BalanceArea.WORK, INSIDE_HOURS, -1, minutes.getValue(BalanceArea.WORK) - outsideWork.toInt())
        }
        return minutes to (items to uncounted)
    }

    /**
     * Slice 5: the week's timed events with no clear area (and no choice of his), grouped by title key, biggest first:
     * "Swim club" · "Tue, Thu · 2 h". Counted like [count]: only up to [nowMs], all-day events and fixtures left out.
     */
    fun unclear(
        weekStart: Long,
        nowMs: Long,
        cal: LocalCalendar,
        events: List<CalendarEvent>,
        childOf: (CalendarEvent) -> String?,
        chosen: BalanceChoices = BalanceChoices.NONE,
    ): List<BalanceUnclear> {
        val startMs = cal.toEpochMs(weekStart, 0)
        val endMs = minOf(cal.toEpochMs(weekStart + 7, 0), nowMs)
        if (endMs <= startMs) return emptyList()
        data class Acc(val title: String, val days: MutableSet<Long> = linkedSetOf(), var spans: MutableList<Pair<Long, Long>> = mutableListOf())
        val byKey = LinkedHashMap<String, Acc>()
        for (e in events.sortedBy { it.startAtMs }) {
            if (e.allDay || e.isFixture || e.endAtMs <= e.startAtMs) continue
            val span = overlap(e.startAtMs to e.endAtMs, startMs to endMs) ?: continue
            val k = key(e.title)
            if (k.isEmpty() || chosen.has(k) || area(e, childOf) != null) continue
            val acc = byKey.getOrPut(k) { Acc(e.title.trim().take(40)) }
            acc.days += cal.epochDayOf(span.first)
            acc.spans += span
        }
        return byKey.map { (k, a) ->
            val min = covered(a.spans).toInt()
            val days = a.days.sorted().joinToString(", ") { LocalClock.DAY_SHORT[CivilDate.isoDayOfWeek(it) - 1] }
            // Walk-through 2026-11-22 A13: "5 events not counted" over four rows read wrong while Choir's "Mon, Thu"
            // was two of them; a title seen more than once says how many it is.
            val times = a.spans.size.takeIf { it > 1 }?.let { "$it events · " }.orEmpty()
            BalanceUnclear(k, a.title, "$times$days · ${hours(min)}", min)
        }.sortedWith(compareByDescending<BalanceUnclear> { it.minutes }.thenBy { it.key })
    }

    /** Slice 5: his choices as rows for Targets: "Swim club" · "Health" / "Not counted". */
    fun choiceRows(chosen: BalanceChoices): List<BalanceChoiceRow> = chosen.map.map { (k, a) ->
        BalanceChoiceRow(k, chosen.titles[k] ?: keyTitle(k), a?.label ?: "Not counted")
    }

    /** Slice 5: the line after a "Count as …" tap ([area] null = don't count; [forgot] = Forget). */
    fun countAsLine(title: String, area: BalanceArea?, forgot: Boolean): String = when {
        forgot -> "“$title” is back to no clear area · on both devices"
        area == null -> "“$title” won't be counted · on both devices"
        else -> "“$title” counts as ${area.label.lowercase()} from now on · on both devices"
    }

    private fun itemLine(i: BalanceItem): String =
        if (i.ticks > 0) ticksLine(i.title, if (i.ticks == 1) listOf(i.day) else List(i.ticks) { i.day })
        else if (i.day < 0) "${i.title} · ${hours(i.minutes)}"
        else "${i.title.take(40)} · ${LocalClock.DAY_SHORT[CivilDate.isoDayOfWeek(i.day) - 1]} · ${hours(i.minutes)}"

    /** The review's balance for the week starting [weekStart]. */
    fun view(
        weekStart: Long,
        nowMs: Long,
        cal: LocalCalendar,
        work: WorkHours,
        events: List<CalendarEvent>,
        habits: List<Pair<String, List<Boolean>>>,
        targets: Map<BalanceArea, Int>,
        childOf: (CalendarEvent) -> String? = { null },
        trendWeeks: List<Pair<Long, Map<BalanceArea, Int>>> = emptyList(),
        chosen: BalanceChoices = BalanceChoices.NONE,
    ): BalanceView {
        val today = cal.epochDayOf(nowMs)
        val isCurrent = today >= weekStart && today < weekStart + 7
        val (minutes, counted) = count(weekStart, nowMs, cal, work, events, habits, childOf, chosen)
        val (items, uncounted) = counted
        val ownHours = scheduledMin(work, weekStart)
        val rows = BalanceArea.entries.map { a ->
            val set = targets[a]
            val target = set ?: a.defaultMin ?: ownHours
            val n = minutes.getValue(a)
            val pct = if (target <= 0) (if (n > 0) 100 else 0) else (n * 100 / target).coerceIn(0, 100)
            // Walk-through 2026-12-27 A3 (g07 1): an empty week read "40 h 30 of your 40 h 30 · Within your hours so far"
            // beside 0 tasks, as if a full week had been worked. With nothing worked outside them, Work is only his set
            // hours, and the line says so once: "40 h 30 · your set hours" ("… so far" mid-week), with no status under it.
            val hoursOnly = a == BalanceArea.WORK && set == null && target > 0 && n <= target && items.none { it.area == a }
            val (status, lit) = when {
                hoursOnly -> null to false
                a == BalanceArea.WORK && target > 0 && n > target -> "${hours(n - target)} over" to false
                a == BalanceArea.WORK -> (if (target == 0) null else if (isCurrent) "Within your hours so far" else "Within your hours") to false
                n >= target -> "Met" to true
                isCurrent -> "${hours(target - n)} to go" to false
                else -> "${hours(target - n)} short" to false
            }
            val line = when {
                hoursOnly -> "${hours(n)} · $SET_HOURS" + if (isCurrent && n < target) " so far" else ""
                a == BalanceArea.WORK && set == null -> if (target == 0) "${hours(n)} · no work hours that week" else "${hours(n)} of your ${hours(target)}"
                else -> "${hours(n)} of ${hours(target)}"
            }
            val mine = items.filter { it.area == a }.sortedWith(compareByDescending<BalanceItem> { it.minutes }.thenBy { it.day }.thenBy { it.title })
            val choices = if (a == BalanceArea.WORK) listOf(YOUR_HOURS) + a.choices else a.choices
            val (weeks, targetPct, trendLine) = trend(
                a, trendWeeks.map { (ws, m) -> ws to (if (ws == weekStart) n else m[a] ?: 0) },
                { ws -> set ?: a.defaultMin ?: scheduledMin(work, ws) }, today,
            )
            BalanceRow(
                a, a.label, n, target, pct, line, status, lit,
                mine.take(MAX_ITEMS).map(::itemLine), (mine.size - MAX_ITEMS).coerceAtLeast(0),
                choices, set == null,
                (if (hoursOnly) "${a.label}: ${spokenHours(n)}, $SET_HOURS" else "${a.label}: ${spokenHours(n)} of ${spokenHours(target)}") +
                    (status?.let { ", ${it.lowercase()}" } ?: "") +
                    (trendLine?.let { ". $it" } ?: ""),
                weeks, targetPct, trendLine,
            )
        }
        val others = rows.filter { it.area != BalanceArea.WORK }
        val met = others.count { it.minutes >= it.targetMin }
        val workRow = rows.first { it.area == BalanceArea.WORK }
        val line = listOfNotNull(
            "$met of ${others.size} targets met" + if (isCurrent) " so far" else "",
            workRow.status?.takeIf { workRow.over }?.let { "work $it" },
        ).joinToString(" · ")
        val notCounted = uncounted.takeIf { it > 0 }?.let { ShutdownRules.count(it, "event") + " not counted · no clear area" }
        val unclear = unclear(weekStart, nowMs, cal, events, childOf, chosen).take(MAX_UNCLEAR)
        return BalanceView(weekStart, isCurrent, rows, line, SOURCES, notCounted, unclear, choiceRows(chosen), uncounted)
    }

    /**
     * Slice 2: each area's minutes in the [TREND_WEEKS] weeks ending with the one starting [weekStart], oldest first.
     * [habitsFor] gives a week's habits (title, ticked Monday..Sunday) like the review's.
     */
    fun trendMinutes(
        weekStart: Long,
        nowMs: Long,
        cal: LocalCalendar,
        work: WorkHours,
        events: List<CalendarEvent>,
        habitsFor: (Long) -> List<Pair<String, List<Boolean>>>,
        childOf: (CalendarEvent) -> String?,
        chosen: BalanceChoices = BalanceChoices.NONE,
    ): List<Pair<Long, Map<BalanceArea, Int>>> = (TREND_WEEKS - 1 downTo 0).map { back ->
        val ws = weekStart - 7L * back
        ws to count(ws, nowMs, cal, work, events, habitsFor(ws), childOf, chosen).first
    }

    /** "12 Oct" for the week starting [weekStart]. */
    fun weekLabel(weekStart: Long): String {
        val d = CivilDate.fromEpochDay(weekStart)
        return "${d.day} ${Recurrence.MONTH_SHORT[d.month - 1]}"
    }

    /**
     * Slice 2: one area's trend from [weeks] (each week's start and minutes) against [targetOf] (a week's target), with
     * [today] for the week in progress. The line averages the finished weeks only.
     */
    fun trend(area: BalanceArea, weeks: List<Pair<Long, Int>>, targetOf: (Long) -> Int, today: Long): Triple<List<BalanceWeek>, Int, String?> {
        if (weeks.isEmpty()) return Triple(emptyList(), 0, null)
        val targetNow = targetOf(weeks.last().first)
        val scale = maxOf(weeks.maxOf { it.second }, targetNow, 1)
        val out = weeks.map { (ws, n) ->
            val t = targetOf(ws)
            val current = today >= ws && today < ws + 7
            val met = if (area == BalanceArea.WORK) t > 0 && n > t else t > 0 && n >= t
            BalanceWeek(ws, weekLabel(ws), n, (n * 100 / scale).coerceIn(0, 100), met, current)
        }
        if (out.all { it.minutes == 0 }) return Triple(out, (targetNow * 100 / scale).coerceIn(0, 100), null)
        val finished = out.filterNot { it.current }
        val metCount = out.count { it.met }
        val avg = finished.takeIf { it.isNotEmpty() }?.let { f -> (f.sumOf { it.minutes } / f.size / 15) * 15 }
        val line = listOfNotNull(
            "Last ${out.size} weeks",
            if (area == BalanceArea.WORK) (if (metCount == 0) "never over" else "over in $metCount")
            else (if (metCount == 0) "not met yet" else "met in $metCount"),
            avg?.let { "about ${hours(it)} a week" },
        ).joinToString(" · ")
        return Triple(out, (targetNow * 100 / scale).coerceIn(0, 100), line)
    }

    /**
     * Slice 3 (2026-10-19): the week ahead's balance line for the week starting [weekStart], counted as planned: the
     * whole week's events and work hours (not only what has happened), and the habits already ticked in it. Names each
     * area short of its target and work over its hours: "Balance as planned · Family 6 h of 8 h · Health 0 h of 3 h ·
     * Work 2 h over"; with each met: "Balance as planned · Every target met · Work within your hours". Every part starts
     * with a capital, so a line that wraps at one dot and not another never mixes the two (week 8, A14's leftover). [next] says
     * whether it's next week (from Saturday) or the rest of this one. Null when nothing at all is planned or counted.
     */
    fun weekAheadLine(
        weekStart: Long,
        next: Boolean,
        cal: LocalCalendar,
        work: WorkHours,
        events: List<CalendarEvent>,
        habits: List<Pair<String, List<Boolean>>>,
        targets: Map<BalanceArea, Int>,
        childOf: (CalendarEvent) -> String? = { null },
        chosen: BalanceChoices = BalanceChoices.NONE,
    ): String? {
        val endMs = cal.toEpochMs(weekStart + 7, 0)
        val minutes = count(weekStart, endMs, cal, work, events, habits, childOf, chosen).first
        if (minutes.values.all { it <= 0 }) return null
        val parts = mutableListOf<String>()
        for (a in listOf(BalanceArea.FAMILY, BalanceArea.HEALTH, BalanceArea.YOURSELF)) {
            val target = targets[a] ?: a.defaultMin ?: continue
            val n = minutes.getValue(a)
            if (n < target) parts += "${a.label} ${hours(n)} of ${hours(target)}"
        }
        val workTarget = targets[BalanceArea.WORK] ?: scheduledMin(work, weekStart)
        val workN = minutes.getValue(BalanceArea.WORK)
        val workOver = (workTarget > 0 && workN > workTarget).takeIf { it }?.let { "Work ${hours(workN - workTarget)} over" }
        val head = if (next) "Balance as planned" else "Balance with what's planned"
        return if (parts.isEmpty()) {
            listOfNotNull(head, "Every target met", workOver ?: "Work within your hours".takeIf { workTarget > 0 }).joinToString(" · ")
        } else (listOf(head) + parts + listOfNotNull(workOver)).joinToString(" · ")
    }

    /** Slice 4: the nudge's day (Thursday, 0 = Monday) and time, and how short an area must be to be named. */
    const val NUDGE_DAY = 3
    const val NUDGE_MIN = 17 * 60
    const val NUDGE_SHORT_MIN = 60
    /** Named only when what's planned reaches less than this share of the target (%). */
    const val NUDGE_BELOW_PCT = 75
    const val NOTICE_PREFIX = "balance:"

    private fun nudgeName(a: BalanceArea): String = when (a) {
        BalanceArea.FAMILY -> "Family time"
        BalanceArea.HEALTH -> "Time for your health"
        BalanceArea.YOURSELF -> "Time for yourself"
        BalanceArea.WORK -> "Work"
    }

    /**
     * Slice 4: the week starting [weekStart] counted as planned (its whole calendar and work hours, the habits ticked so
     * far, like [weekAheadLine]); the area of family, health and self most short of its target, when it's at least
     * [NUDGE_SHORT_MIN] short and under [NUDGE_BELOW_PCT]% of it, else null. Work is never nudged.
     */
    fun nudge(
        weekStart: Long,
        cal: LocalCalendar,
        work: WorkHours,
        events: List<CalendarEvent>,
        habits: List<Pair<String, List<Boolean>>>,
        targets: Map<BalanceArea, Int>,
        childOf: (CalendarEvent) -> String? = { null },
        chosen: BalanceChoices = BalanceChoices.NONE,
    ): BalanceNudge? {
        val endMs = cal.toEpochMs(weekStart + 7, 0)
        val minutes = count(weekStart, endMs, cal, work, events, habits, childOf, chosen).first
        val short = listOf(BalanceArea.FAMILY, BalanceArea.HEALTH, BalanceArea.YOURSELF).mapNotNull { a ->
            val target = targets[a] ?: a.defaultMin ?: return@mapNotNull null
            val n = minutes.getValue(a)
            if (target <= 0 || target - n < NUDGE_SHORT_MIN || n * 100 >= target * NUDGE_BELOW_PCT) null
            else Triple(a, n, target)
        }.sortedWith(compareByDescending<Triple<BalanceArea, Int, Int>> { (it.third - it.second) * 1000L / it.third }
            .thenByDescending { it.third - it.second }.thenBy { it.first.ordinal })
        val (area, n, target) = short.firstOrNull() ?: return null
        val others = short.drop(1).map { it.first.label.lowercase() }
        val text = listOfNotNull(
            "${hours(n)} of ${hours(target)} with what's planned",
            "${hours(target - n)} to find by Sunday",
            others.takeIf { it.isNotEmpty() }?.let { it.joinToString(" and ") + " short too" },
        ).joinToString(" · ")
        return BalanceNudge(weekStart, area, "${nudgeName(area)} is short this week", text)
    }

    /**
     * Slice 4: the nudge's heads-up ([NoticeSource.BALANCE]) through the governor like every notice: Thursday at
     * [NUDGE_MIN], one key a week so it posts at most once, standing until Friday ends, opening Review. The rules re-run
     * each evaluation, so a week that catches up before Thursday evening sends nothing.
     */
    fun notices(nudge: BalanceNudge?, nowMs: Long, cal: LocalCalendar): List<Notice> {
        nudge ?: return emptyList()
        val thursday = nudge.weekStart + NUDGE_DAY
        if (cal.epochDayOf(nowMs) > thursday + 1) return emptyList()
        return listOf(Notice(
            key = "$NOTICE_PREFIX${nudge.weekStart}", source = NoticeSource.BALANCE, tier = NoticeTier.HEADS_UP,
            title = nudge.title, text = nudge.text,
            atMs = cal.toEpochMs(thursday, NUDGE_MIN), target = NoticeTarget.REVIEW,
            expiresAtMs = cal.toEpochMs(thursday + 2, 0),
        ))
    }

    /** The line after setting a target: "Family: 10 h a week · on both devices". */
    fun setLine(area: BalanceArea, minutes: Int?): String =
        if (minutes == null) "${area.label}: ${if (area == BalanceArea.WORK) "your own hours" else hours(area.defaultMin ?: 0) + " a week"} · on both devices"
        else "${area.label}: ${hours(minutes)} a week · on both devices"
}

/** The balance targets on a replica. */
class BalanceTargets(private val replica: Replica) {
    fun targets(): Map<BalanceArea, Int> = BalanceRules.targets(replica.entity(EntityTypes.CONTEXT_MODE, BalanceRules.ENTITY_ID)?.fields)

    /** Slice 5: the stored text of his "Count as …" choices (null when none). */
    fun choicesText(): String? = replica.entity(EntityTypes.CONTEXT_MODE, BalanceRules.ENTITY_ID)?.fields
        ?.get(BalanceRules.CHOICES_FIELD)?.textOrNull

    /** Slice 5: his "Count as …" choices. */
    fun choices(): BalanceChoices = BalanceChoices.decode(choicesText())

    /**
     * Slice 5: "Count as …": the events titled like [title] count as [area] ([BalanceRules.DONT_COUNT] = never counted;
     * "CLEAR" forgets the choice). Returns the line to show, or null when nothing changed.
     */
    fun countAs(title: String, area: String): String? {
        val key = BalanceRules.key(title)
        if (key.isEmpty()) return null
        val forget = area == "CLEAR"
        val a = BalanceArea.named(area)
        if (!forget && a == null && area != BalanceRules.DONT_COUNT) return null
        val now = choices().map
        if (forget && key !in now) return null
        if (!forget && key in now && now[key] == a) return null
        val next = LinkedHashMap<String, BalanceArea?>()
        if (!forget) next[key] = a
        for ((k, v) in now) if (k != key) next[k] = v
        writeChoices(BalanceChoices.encode(next))
        return BalanceRules.countAsLine(BalanceRules.keyTitle(key), a, forget)
    }

    /** Slice 5: puts the stored text back as it was (Undo). */
    fun writeChoices(text: String?) {
        replica.commitLocal(
            EntityTypes.CONTEXT_MODE, BalanceRules.ENTITY_ID,
            mapOf(BalanceRules.CHOICES_FIELD to (if (text.isNullOrEmpty()) FieldValue.Null else text.fv())),
        )
    }

    /**
     * Sets [area]'s target to [minutes] a week ([BalanceRules.YOUR_HOURS] or the area's default clears it); returns the
     * line to show, or null when it was already that (nothing written) or [minutes] isn't one of the area's choices.
     */
    fun set(area: BalanceArea, minutes: Int): String? {
        val clear = minutes == BalanceRules.YOUR_HOURS || minutes == area.defaultMin
        if (!clear && minutes !in area.choices) return null
        val now = targets()[area]
        if (clear && now == null) return null
        if (!clear && now == minutes) return null
        replica.commitLocal(
            EntityTypes.CONTEXT_MODE, BalanceRules.ENTITY_ID,
            mapOf(area.field to (if (clear) FieldValue.Null else minutes.toLong().fv())),
        )
        return BalanceRules.setLine(area, if (clear) null else minutes)
    }
}
