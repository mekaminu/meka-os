package os.meka.core.domain

import os.meka.core.sync.FieldValue
import os.meka.core.sync.Replica
import os.meka.core.sync.fv

/**
 * Countdowns (V1, approved 2026-11-11, `docs/design/countdowns/Countdowns.dc.html`), slice 1: the days (or, for the
 * children, the sleeps) to a holiday, a birthday, an anniversary or Christmas. The next one sits large with a ring and
 * its number; the rest are two-column cards, soonest first; a tap shows one full screen for the kids.
 *
 * Meka's own countdowns are typed once ("Holiday 13 Feb", "Sports day 3 July 2027", "Bonfire night 5 Nov every year");
 * the birthdays and anniversaries in Gifts, the trips still ahead in Trips and Christmas appear by themselves (an
 * automatic one can be hidden, and shown again). One countdown can be chosen to show on Today. Plain, non-AI rules.
 *
 * One synced `countdown` entity per countdown typed, and one `countdown_setting` holding the choice for Today, Days or
 * Sleeps and the hidden automatic ones (ADR-008 addendum 2026-11-12).
 */
object CountdownFields {
    /** "Holiday", "Sports day" (at most [CountdownRules.MAX_NAME]). */
    const val NAME = "name"
    const val MONTH = "month"
    const val DAY = "day"
    /** The year it falls in; 0 when it comes round every year. */
    const val YEAR = "year"
    const val ADDED_AT = "addedAtMs"
    const val DELETED = ActionableFields.DELETED
}

object CountdownSettingFields {
    /** The one shown on Today ([CountdownRow.key]); "" for none. */
    const val PINNED = "pinnedKey"
    /** True: counted in sleeps (the children's way), else days. */
    const val SLEEPS = "sleeps"
    /** The automatic ones hidden, one key a line. */
    const val HIDDEN = "hiddenKeys"
}

enum class CountdownIcon { STAR, GIFT, CAKE, PLANE, HEART }

/** Where a countdown comes from: typed in Countdowns, a birthday or anniversary in Gifts, a trip, or Christmas. */
/** [SCHOOL]: the boys' next school holiday from School (slice 3). */
enum class CountdownSource { OWN, GIFTS, TRIP, CHRISTMAS, SCHOOL }

/** One typed countdown as stored. */
data class CountdownItem(
    val id: String, val name: String, val month: Int, val day: Int, val year: Int, val addedAtMs: Long,
) {
    val yearly: Boolean get() = year == 0
}

data class CountdownSettings(val pinnedKey: String = "", val sleeps: Boolean = false, val hidden: Set<String> = emptySet()) {
    companion object { val DEFAULT = CountdownSettings() }
}

/** What one typed line says ([CountdownRules.read]); [year] 0 for every year. */
data class CountdownEntry(val name: String, val month: Int, val day: Int, val year: Int)

/**
 * A countdown on the screen: "Christmas" · "Fri 25 Dec" · [number] "43" · [unit] "days" (or "sleeps"; "Today" and
 * "" on the day); [fill] how much of the ring is drawn (0..1, fuller as it gets closer); [extra] a short line under the
 * date ("turns 9", "4 nights"); [canRemove] for one typed here (else it can only be hidden).
 */
data class CountdownRow(
    val key: String,
    val name: String,
    val dateLine: String,
    val days: Long,
    val number: String,
    val unit: String,
    val fill: Double,
    val icon: CountdownIcon,
    val source: CountdownSource,
    val extra: String?,
    val canRemove: Boolean,
    val spoken: String,
    /**
     * The spending plan for it (2026-11-12): "Christmas gifts plan · £185 to go", shown on the Countdowns screen's hero
     * card only (never on Today, the widgets or Obi's lines, so a plan's money stays in the app); null for none.
     */
    val planLine: String? = null,
)

/** A spending plan as Countdowns sees it: its [name], the day it's needed by (-1 for none) and [toGo] "£185 to go". */
data class CountdownPlanLink(val name: String, val byDay: Long, val toGo: String?)

/**
 * The Countdowns screen: [hero] (the one on Today, else the soonest) and the rest as cards, soonest first; [sleeps]
 * the Days · Sleeps switch; [heroOnToday] whether the hero is the one chosen for Today; [hiddenCount] automatic ones
 * hidden (a "Show hidden" offers them back); [tileLine] Ask's Life tile ("Christmas in 43 days").
 */
data class CountdownsView(
    val hero: CountdownRow?,
    val rows: List<CountdownRow>,
    val sleeps: Boolean,
    val heroOnToday: Boolean,
    val hiddenCount: Int,
    val tileLine: LifeTileLine?,
) {
    val isEmpty: Boolean get() = hero == null

    companion object { val EMPTY = CountdownsView(null, emptyList(), sleeps = false, heroOnToday = false, hiddenCount = 0, tileLine = null) }
}

/**
 * [line] is the whole sentence ("Added Holiday · Sat 13 Feb · 93 days to go"), for the voice; [page] is what the
 * Countdowns page says over the new tile, which already shows the date and the days to go (walk-through 2026-12-27
 * A11, g26 11): "Added Holiday" / "Updated Holiday" ([CountdownRules.pageLine]). A refusal's [page] is its [line].
 */
data class CountdownAdded(val line: String, val refused: Boolean, val page: String = line)

/**
 * Countdowns' + Add without an open box on the page (walk-through week 5, A17: "open input boxes … on pages"). + Add
 * unfolded a field under the title in place; it now opens the one-line sheet the other pages use ([GoalAddSheet]):
 * "Add a countdown", the example as the field's hint, what to type as its note, Close · Add. Add stays dark until
 * something is typed; a line Navilife can't read keeps the sheet open with the reason under the field (the core's
 * [CountdownAdded.line]); one it adds closes the sheet and the page says what was added. Pure.
 */
object CountdownAddRules {
    const val TITLE = "Add a countdown"
    const val ADD = "Add"
    const val NOTE = "A name and a date, like “Sports day 3 July”. Add “every year” for one on the same date each year, like “Bonfire night 5 Nov every year”."

    val sheet: GoalAddSheet = GoalAddSheet(TITLE, CountdownRules.ADD_HINT, CountdownRules.ADD_DESCRIPTION, NOTE, ADD)

    /** What a screen reader says for the sheet's Add ("Add, Add a countdown"). */
    val addSpoken: String get() = "$ADD, $TITLE"

    /** Add lights once there are words in the field (the core says what's missing from them). */
    fun canAdd(typed: String): Boolean = typed.isNotBlank()
}

object CountdownRules {
    const val TITLE = "Countdowns"
    const val ROW_LINE = "Days to go to holidays, birthdays and Christmas"
    const val MAX_NAME = 40
    const val MAX_OWN = 40
    const val CHRISTMAS_KEY = "christmas"
    /** A countdown further off than this isn't drawn (a typed date years ahead). */
    const val MAX_AHEAD_DAYS = 3 * 366L

    /** One example on one line; TalkBack and VoiceOver read [ADD_DESCRIPTION]. */
    const val ADD_HINT = "Holiday 13 Feb"
    const val ADD_DESCRIPTION = "Add a countdown, for example Holiday 13 Feb, or Bonfire night 5 Nov every year"
    const val NOT_READ = "Navilife couldn't read a date in that. Try “Holiday 13 Feb” or “Sports day 3 July 2027”."
    const val NO_NAME = "Give it a name as well, like “Holiday 13 Feb”."
    const val PASSED = "That date has already passed."
    const val TOO_MANY = "That's as many countdowns as Navilife keeps. Remove one first."
    /**
     * What the title's ⓘ unfolds (walk-through 2026-12-01 A18: Countdowns sat outside the Life page shape, with "‹ Ask"
     * for Close and this help open on the page as a four-line paragraph). Said once, behind the ⓘ, as on every Life page.
     */
    const val INFO = "Days, or sleeps, to what's coming. Birthdays and anniversaries in Gifts, trips, the next school " +
        "holiday and Christmas appear here on their own; + Add puts in your own, with “every year” for one that comes " +
        "round each year. Tap one to show it big."

    /** The page's way back, as on every Life page. */
    const val CLOSE = "Close"

    private val YEARLY_WORDS = setOf("every", "yearly", "annually", "annual", "each")
    private val FILLER = setOf(
        "on", "the", "is", "at", "in", "of", "until", "till", "til", "to", "for", "every", "yearly", "annually", "annual",
        "each", "year", "countdown", "from", "and",
    )
    private val ORDINALS = setOf("st", "nd", "rd", "th")

    private fun monthOf(s: String): Int? {
        val l = s.lowercase()
        if (l.length < 3) return null
        val m = when (l.take(3)) {
            "jan" -> 1; "feb" -> 2; "mar" -> 3; "apr" -> 4; "may" -> 5; "jun" -> 6
            "jul" -> 7; "aug" -> 8; "sep" -> 9; "oct" -> 10; "nov" -> 11; "dec" -> 12
            else -> return null
        }
        val full = CivilDate.MONTH_LONG[m - 1].lowercase()
        return m.takeIf { full.startsWith(l) || l == "sept" }
    }

    /** Words by hand (letters, digits, apostrophes and slashes kept), so Kotlin/Native's regexes can't read them differently. */
    private fun words(text: String): List<String> {
        val out = mutableListOf<String>()
        val sb = StringBuilder()
        for (c in text) {
            if (c.isLetterOrDigit() || c == '\'' || c == '’' || c == '/' || c == '-') sb.append(c) else if (sb.isNotEmpty()) { out += sb.toString(); sb.clear() }
        }
        if (sb.isNotEmpty()) out += sb.toString()
        return out.map { it.trim('-') }.filter { it.isNotEmpty() }
    }

    private fun dayNumber(w: String): Int? {
        val l = w.lowercase()
        val digits = l.takeWhile { it.isDigit() }
        if (digits.isEmpty() || digits.length > 2) return null
        if (l.substring(digits.length).let { it.isNotEmpty() && it !in ORDINALS }) return null
        return digits.toInt().takeIf { it in 1..31 }
    }

    private fun lengthOf(month: Int, year: Int): Int = if (year == 0) (if (month == 2) 29 else CivilDate.lengthOfMonth(2001, month)) else CivilDate.lengthOfMonth(year, month)

    /**
     * What one typed line says, or null when there's no day and month in it. "Holiday 13 Feb", "13th February:
     * holiday", "Sports day 3/7/2027", "Bonfire night 5 Nov every year". With no year it's the next time that date
     * comes ([year] filled in) unless "every year" (or yearly, annually) says it repeats ([year] 0). The name may be ""
     * (the caller refuses it).
     */
    fun read(text: String, today: Long): CountdownEntry? {
        val w = words(text.trim())
        if (w.isEmpty()) return null
        val lower = w.map { it.lowercase() }
        val used = BooleanArray(w.size)
        var month = 0
        var day = 0
        var year = 0
        val thisYear = CivilDate.fromEpochDay(today).year
        for (i in w.indices) {
            if ('/' !in w[i]) continue
            val parts = w[i].split('/')
            if (parts.size !in 2..3 || parts.any { p -> p.isEmpty() || !p.all(Char::isDigit) }) return null
            val d = parts[0].toInt()
            val m = parts[1].toInt()
            if (m !in 1..12 || d !in 1..31) return null
            month = m; day = d; used[i] = true
            if (parts.size == 3) year = parts[2].toInt().let { if (parts[2].length == 2) 2000 + it else it }
            break
        }
        if (month == 0) {
            for (i in w.indices) {
                val m = monthOf(w[i]) ?: continue
                val before = if (i > 0 && !used[i - 1]) dayNumber(w[i - 1]) else null
                val after = if (i + 1 < w.size) dayNumber(w[i + 1]) else null
                val d = before ?: after ?: continue
                month = m; day = d; used[i] = true
                if (before != null) used[i - 1] = true else used[i + 1] = true
                break
            }
        }
        if (month == 0) return null
        if (year == 0) {
            for (i in w.indices) {
                if (used[i]) continue
                val y = w[i].takeIf { it.length == 4 && it.all(Char::isDigit) }?.toInt() ?: continue
                if (y in thisYear..thisYear + 5) { year = y; used[i] = true; break }
            }
        }
        val yearly = lower.any { it in YEARLY_WORDS }
        if (year != 0 && year !in thisYear - 1..thisYear + 5) return null
        if (day > lengthOf(month, if (yearly) 0 else year)) return null
        // The name is what's left, with filler trimmed off either end ("Back to school" keeps its "to").
        val left = w.indices.filter { i -> !used[i] && !lower[i].all(Char::isDigit) }.toMutableList()
        while (left.isNotEmpty() && lower[left.first()] in FILLER) left.removeAt(0)
        while (left.isNotEmpty() && lower[left.last()] in FILLER) left.removeAt(left.size - 1)
        val nameWords = left.filter { !(lower[it] in YEARLY_WORDS) }.map { w[it] }
        val name = nameWords.joinToString(" ").take(MAX_NAME).trim().replaceFirstChar { it.uppercase() }
        if (yearly) return CountdownEntry(name, month, day, 0)
        if (year == 0) {
            val thisOne = CivilDate.toEpochDay(thisYear, month, minOf(day, CivilDate.lengthOfMonth(thisYear, month)))
            year = if (thisOne >= today) thisYear else thisYear + 1
            if (day > CivilDate.lengthOfMonth(year, month)) return null
        }
        return CountdownEntry(name, month, day, year)
    }

    /** The day a typed countdown next falls on (today counting); 29 Feb is the 28th in other years. */
    fun next(c: CountdownItem, today: Long): Long {
        if (!c.yearly) return CivilDate.toEpochDay(c.year, c.month, minOf(c.day, CivilDate.lengthOfMonth(c.year, c.month)))
        return yearlyNext(c.month, c.day, today)
    }

    private fun yearlyNext(month: Int, day: Int, today: Long): Long {
        val y = CivilDate.fromEpochDay(today).year
        fun inYear(yy: Int) = CivilDate.toEpochDay(yy, month, minOf(day, CivilDate.lengthOfMonth(yy, month)))
        val d = inYear(y)
        return if (d >= today) d else inYear(y + 1)
    }

    /** The icon a name suggests: Christmas a present, a birthday a cake, an anniversary a heart, a holiday a plane. */
    fun iconFor(name: String): CountdownIcon {
        val l = words(name).map { it.lowercase() }
        return when {
            l.any { it.startsWith("christmas") || it == "xmas" || it == "eid" || it == "diwali" || it == "hanukkah" } -> CountdownIcon.GIFT
            l.any { it.startsWith("birthday") || it == "bday" || it == "party" } -> CountdownIcon.CAKE
            l.any { it.startsWith("anniversary") || it == "wedding" || it.startsWith("valentine") } -> CountdownIcon.HEART
            l.any { it.startsWith("holiday") || it == "trip" || it == "flight" || it == "flights" || it == "vacation" || it == "break" } -> CountdownIcon.PLANE
            else -> CountdownIcon.STAR
        }
    }

    private fun Map<String, FieldValue>.f(field: String): FieldValue = this[field] ?: FieldValue.Null

    fun items(entities: Map<String, Map<String, FieldValue>>): List<CountdownItem> = entities.mapNotNull { (id, s) ->
        if (s.f(CountdownFields.DELETED).boolOrNull == true) return@mapNotNull null
        val name = s.f(CountdownFields.NAME).textOrNull?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
        val month = (s.f(CountdownFields.MONTH).longOrNull ?: return@mapNotNull null).toInt()
        val day = (s.f(CountdownFields.DAY).longOrNull ?: return@mapNotNull null).toInt()
        val year = (s.f(CountdownFields.YEAR).longOrNull ?: 0L).toInt()
        if (month !in 1..12 || day !in 1..lengthOf(month, 0)) return@mapNotNull null
        CountdownItem(id, name.take(MAX_NAME), month, day, year, s.f(CountdownFields.ADDED_AT).longOrNull ?: 0L)
    }.sortedWith(compareBy<CountdownItem> { it.addedAtMs }.thenBy { it.id })

    fun settings(fields: Map<String, FieldValue>?): CountdownSettings {
        if (fields == null) return CountdownSettings.DEFAULT
        return CountdownSettings(
            pinnedKey = fields.f(CountdownSettingFields.PINNED).textOrNull ?: "",
            sleeps = fields.f(CountdownSettingFields.SLEEPS).boolOrNull ?: false,
            hidden = (fields.f(CountdownSettingFields.HIDDEN).textOrNull ?: "").split('\n').filter { it.isNotBlank() }.toSet(),
        )
    }

    fun fields(e: CountdownEntry, nowMs: Long): Map<String, FieldValue> = mapOf(
        CountdownFields.NAME to e.name.fv(),
        CountdownFields.MONTH to e.month.toLong().fv(),
        CountdownFields.DAY to e.day.toLong().fv(),
        CountdownFields.YEAR to e.year.toLong().fv(),
        CountdownFields.ADDED_AT to nowMs.fv(),
        CountdownFields.DELETED to false.fv(),
    )

    fun ownKey(id: String) = "c:$id"
    fun giftKey(id: String) = "g:$id"
    fun tripKey(id: String) = "t:$id"
    fun schoolKey(id: String) = "s:$id"

    /** A day off this long or longer (first to last day) is a holiday the children count down to; an INSET day isn't. */
    const val SCHOOL_HOLIDAY_MIN_DAYS = 3

    /**
     * Countdowns, slice 3: the boys' next school holiday from School, so they can count the sleeps to breaking up.
     * The next day off of at least [SCHOOL_HOLIDAY_MIN_DAYS] days that hasn't started yet (today counts), for both boys
     * if there is one that soon, else one boy's (named under it). Counted to its first day off; [CountdownRow.extra]
     * "breaks up Fri 18 Dec" (the last weekday before it), with "· <name> only" for one boy. Null for none.
     */
    fun nextSchoolHoliday(school: List<SchoolItem>, today: Long): SchoolItem? = school
        .filter { it.kind == SchoolKind.OFF && it.endDay - it.startDay + 1 >= SCHOOL_HOLIDAY_MIN_DAYS && it.startDay >= today && it.startDay - today <= MAX_AHEAD_DAYS }
        .sortedWith(compareBy<SchoolItem> { it.startDay }.thenBy { it.who.isNotEmpty() }.thenBy { it.id })
        .firstOrNull()

    /** The last weekday before [startDay]: "breaks up" (a holiday from Monday breaks up the Friday before). */
    fun breaksUpDay(startDay: Long): Long {
        var d = startDay - 1
        while (CivilDate.isoDayOfWeek(d) > 5) d--
        return d
    }

    private fun schoolExtra(s: SchoolItem, today: Long): String? {
        val up = breaksUpDay(s.startDay)
        val first = if (up >= today) "breaks up ${CivilDate.shortLabel(up)}" else null
        val whose = s.who.takeIf { it.isNotEmpty() }?.let { "$it only" }
        return listOfNotNull(first, whose).joinToString(" · ").ifEmpty { null }
    }

    /** "day"/"days", or "sleep"/"sleeps". */
    fun unitWord(n: Long, sleeps: Boolean): String = when {
        sleeps -> if (n == 1L) "sleep" else "sleeps"
        else -> if (n == 1L) "day" else "days"
    }

    private data class Found(
        val key: String, val name: String, val day: Long, val icon: CountdownIcon,
        val source: CountdownSource, val extra: String?,
    )

    /** Words that say nothing about which countdown a plan is for. */
    private val PLAN_FILLER = setOf("gift", "gifts", "present", "presents", "plan", "plans", "money", "shopping", "spend", "spending", "budget", "fund", "the", "and", "for", "day")

    private fun planWords(name: String): Set<String> = words(name).map { it.lowercase().trimEnd('\'', '’').removeSuffix("'s").removeSuffix("’s") }
        .filter { it.length >= 3 && it !in PLAN_FILLER && !it.all(Char::isDigit) }.toSet()

    /** How long before a countdown a plan's needed-by day may fall and still be for it (gifts bought ahead). */
    const val PLAN_LEAD_DAYS = 31L

    /**
     * The spending plan for a countdown named [name] on [day]: one needed by that very day, else one sharing a word with
     * its name ("Christmas gifts" for Christmas, "Holiday" for Holiday; "gifts", "plan" and the like don't count) whose
     * needed-by day is none or up to [PLAN_LEAD_DAYS] before it. The nearest needed-by day wins. Null for none.
     */
    fun planFor(name: String, day: Long, plans: List<CountdownPlanLink>): CountdownPlanLink? {
        plans.firstOrNull { it.byDay == day }?.let { return it }
        val mine = planWords(name)
        if (mine.isEmpty()) return null
        return plans.filter { p -> (p.byDay < 0 || p.byDay in day - PLAN_LEAD_DAYS..day) && planWords(p.name).any { it in mine } }
            .sortedWith(compareBy<CountdownPlanLink> { if (it.byDay < 0) Long.MAX_VALUE else day - it.byDay }.thenBy { it.name.lowercase() })
            .firstOrNull()
    }

    /** "Christmas gifts plan · £185 to go" ("Holiday plan" with nothing priced yet; no second "plan"). */
    fun planLine(p: CountdownPlanLink): String {
        val n = if (p.name.lowercase().endsWith("plan")) p.name else "${p.name} plan"
        return listOfNotNull(n, p.toGo).joinToString(" · ")
    }

    /** The days one full ring stands for: a year, the same for every countdown. */
    const val RING_DAYS = 365L

    /**
     * How much of the ring is drawn [n] days before (0..1): one scale for every countdown, so the nearer one is always the
     * fuller ring. The walk-through 2026-12-01 A10 (g6a 2): each ring was measured from when its countdown was added, so
     * Half term typed in today at 5 days drew an empty ring while Christmas at 65 days was 82 % gold.
     */
    fun ringFill(n: Long): Double = if (n <= 0L) 1.0 else (1.0 - n.toDouble() / RING_DAYS.toDouble()).coerceIn(0.0, 1.0)

    private fun row(f: Found, today: Long, sleeps: Boolean): CountdownRow {
        val n = f.day - today
        val number = if (n == 0L) "Today" else n.toString()
        val unit = if (n == 0L) "" else unitWord(n, sleeps)
        val fill = ringFill(n)
        val dateLine = CivilDate.shortLabel(f.day) + (CivilDate.fromEpochDay(f.day).year.takeIf { it > CivilDate.fromEpochDay(today).year && n > 300 }?.let { " $it" } ?: "")
        val spokenCount = when (n) {
            0L -> "today"
            else -> "$n ${unitWord(n, sleeps)} to go"
        }
        return CountdownRow(
            key = f.key, name = f.name, dateLine = dateLine, days = n, number = number, unit = unit, fill = fill,
            icon = f.icon, source = f.source, extra = f.extra, canRemove = f.source == CountdownSource.OWN,
            spoken = listOfNotNull(f.name, spokenCount, dateLine, f.extra).joinToString(". "),
        )
    }

    /** Everything counted down to from [today], soonest first (hidden automatic ones left out). */
    private fun found(
        own: List<CountdownItem>, occasions: List<Occasion>, trips: List<TripItem>, settings: CountdownSettings, today: Long,
        school: List<SchoolItem>,
    ): List<Found> {
        val out = mutableListOf<Found>()
        nextSchoolHoliday(school, today)?.let { s ->
            val key = schoolKey(s.id)
            if (key !in settings.hidden) {
                out += Found(key, s.title, s.startDay, iconFor(s.title), CountdownSource.SCHOOL, schoolExtra(s, today))
            }
        }
        for (c in own) {
            val d = next(c, today)
            if (d < today || d - today > MAX_AHEAD_DAYS) continue
            out += Found(ownKey(c.id), c.name, d, iconFor(c.name), CountdownSource.OWN, null)
        }
        for (o in occasions) {
            val key = giftKey(o.id)
            if (key in settings.hidden) continue
            val d = GiftRules.next(o, today)
            out += Found(
                key, GiftRules.title(o), d,
                if (o.kind == OccasionKind.ANNIVERSARY) CountdownIcon.HEART else CountdownIcon.CAKE,
                CountdownSource.GIFTS, GiftRules.age(o, d),
            )
        }
        for (t in trips) {
            val key = tripKey(t.id)
            if (key in settings.hidden || t.startDay < today || t.startDay - today > MAX_AHEAD_DAYS) continue
            val nights = t.endDay - t.startDay
            out += Found(key, t.name, t.startDay, CountdownIcon.PLANE, CountdownSource.TRIP,
                if (nights <= 0) "a day" else if (nights == 1L) "1 night" else "$nights nights")
        }
        if (CHRISTMAS_KEY !in settings.hidden && own.none { it.name.equals("Christmas", ignoreCase = true) || it.name.equals("Christmas day", ignoreCase = true) }) {
            out += Found(CHRISTMAS_KEY, "Christmas", yearlyNext(12, 25, today), CountdownIcon.GIFT, CountdownSource.CHRISTMAS, null)
        }
        return out.sortedWith(compareBy<Found> { it.day }.thenBy { it.name.lowercase() }.thenBy { it.key })
    }

    /** The automatic ones that are hidden and would still show (so "Show hidden" only appears when it brings something back). */
    private fun hiddenCount(occasions: List<Occasion>, trips: List<TripItem>, settings: CountdownSettings, today: Long, school: List<SchoolItem>): Int =
        settings.hidden.count { k ->
            when {
                k == CHRISTMAS_KEY -> true
                k.startsWith("g:") -> occasions.any { giftKey(it.id) == k }
                k.startsWith("t:") -> trips.any { tripKey(it.id) == k && it.startDay >= today }
                k.startsWith("s:") -> nextSchoolHoliday(school, today)?.let { schoolKey(it.id) == k } == true
                else -> false
            }
        }

    /** The screen from what's typed, Gifts, Trips and School, the settings and [today]. */
    fun view(
        own: List<CountdownItem>, occasions: List<Occasion>, trips: List<TripItem>, settings: CountdownSettings, today: Long,
        school: List<SchoolItem> = emptyList(),
        plans: List<CountdownPlanLink> = emptyList(),
    ): CountdownsView {
        // Each plan sits under one countdown at most: the soonest it fits.
        val claimed = mutableSetOf<String>()
        val all = found(own, occasions, trips, settings, today, school).map { f ->
            val r = row(f, today, settings.sleeps)
            val p = planFor(f.name, f.day, plans.filter { it.name !in claimed }) ?: return@map r
            claimed += p.name
            r.copy(planLine = planLine(p))
        }
        val hidden = hiddenCount(occasions, trips, settings, today, school)
        if (all.isEmpty()) return CountdownsView.EMPTY.copy(sleeps = settings.sleeps, hiddenCount = hidden)
        val pinned = all.firstOrNull { it.key == settings.pinnedKey }
        val hero = pinned ?: all.first()
        // Ask's Countdowns tile sits beside the Trips, Gifts and School tiles, which already count their own days down
        // (the walk-through 2026-11-08, A32: Trips and Countdowns both said "Seville in 7 days"), so unless he put one on
        // Today the tile names the soonest of his own countdowns and Christmas, and a trip, birthday or school holiday
        // only when there's nothing else.
        val tileRow = pinned ?: all.firstOrNull { it.source == CountdownSource.OWN || it.source == CountdownSource.CHRISTMAS } ?: hero
        return CountdownsView(
            hero = hero, rows = all.filter { it.key != hero.key }, sleeps = settings.sleeps, heroOnToday = pinned != null,
            hiddenCount = hidden, tileLine = tileLine(tileRow, settings.sleeps),
        )
    }

    /** Ask's Life tile: "Christmas in 43 days", "Holiday tomorrow", "Christmas today" (lit on the day). */
    fun tileLine(r: CountdownRow, sleeps: Boolean): LifeTileLine = when (r.days) {
        0L -> LifeTileLine("${r.name} today", lit = true)
        1L -> LifeTileLine(if (sleeps) "${r.name} · 1 sleep" else "${r.name} tomorrow", lit = false)
        else -> LifeTileLine("${r.name} in ${r.days} ${unitWord(r.days, sleeps)}", lit = false)
    }

    /** What a tap on the Today tile does, said after it. */
    const val OPENS = "Opens Countdowns."

    /**
     * Countdowns, slice 2: the one he chose with Show on Today as an Also today tile: "Christmas" · "43 days to go ·
     * Fri 25 Dec" ("43 sleeps to go" with Sleeps on; "tomorrow" or "1 sleep to go" the day before; "today", lit, on the
     * day; a birthday's "turns 9" after the date). Null when none is chosen (the soonest only leads the Countdowns
     * screen; Today shows a countdown only when he asked for it) or the chosen one has passed.
     */
    fun alsoTile(v: CountdownsView): AlsoTile? {
        val h = v.hero?.takeIf { v.heroOnToday } ?: return null
        val count = when {
            h.days == 0L -> "today"
            h.days == 1L && !v.sleeps -> "tomorrow"
            else -> "${h.days} ${unitWord(h.days, v.sleeps)} to go"
        }
        val line = listOfNotNull(count, h.dateLine.takeIf { h.days != 0L }, h.extra).joinToString(" · ")
        val spoken = "Countdown: ${h.name}, " + (if (h.days == 0L) "today" else "$count, ${h.dateLine}") +
            (h.extra?.let { ", $it" } ?: "") + ". $OPENS"
        return AlsoTile(AlsoKind.COUNTDOWN, AlsoTodayRules.key(AlsoKind.COUNTDOWN), h.name, line, spoken, lit = h.days == 0L, targetId = h.key)
    }

    /**
     * Walk-through 2026-12-27 A11 (g26 11): the page's line over the new tile says only what happened, "Added Holiday"
     * or "Updated Holiday"; the tile under it says the date, the days to go and every year, so they are said once.
     */
    const val ADDED_SAID_ONCE = true

    fun pageLine(c: CountdownItem, replaced: Boolean): String = "${if (replaced) "Updated" else "Added"} ${c.name}"

    /** "Added Holiday · Sat 13 Feb · 93 days to go", "… · every year". */
    fun addedLine(c: CountdownItem, today: Long, replaced: Boolean): String {
        val d = next(c, today)
        val n = d - today
        return listOfNotNull(
            "${if (replaced) "Updated" else "Added"} ${c.name}",
            CivilDate.shortLabel(d),
            if (n == 0L) "today" else "$n ${unitWord(n, false)} to go",
            if (c.yearly) "every year" else null,
        ).joinToString(" · ")
    }
}

/**
 * Countdowns, Obi reads them (2026-11-12): Ask's and Live's lines for [ObiArea.COUNTDOWNS], so "how many sleeps till
 * Christmas?" or "when's the holiday?" has an answer. With a question about a countdown (a countdown word, "how many
 * days/sleeps till", or one of their names) every one, soonest first: "Holiday · Sat 13 Feb · in 93 days · typed ·
 * on Today"; otherwise the one counts line (none while only the built-in Christmas is there). His own names and Navilife's own words, never untrusted.
 */
object CountdownAskRules {
    /** Countdowns described one a line. */
    const val ASK_ROWS = 10
    const val ASK_MAX = 1 + ASK_ROWS

    private val WORDS = Regex("""\b(count ?downs?|sleeps?|how many (more )?(days|weeks|sleeps)|how long (until|till|til|to|before)|days? (until|till|til|to go)|(until|till|til) (christmas|xmas))\b""")

    /** Whether [q] is about a countdown: a countdown word, or one of their [names] (four letters or more). */
    fun asked(q: String, names: List<String> = emptyList()): Boolean {
        val l = q.lowercase()
        if (WORDS.containsMatchIn(l)) return true
        return names.any { n -> n.trim().length >= 4 && Regex("""\b${Regex.escape(n.trim().lowercase())}\b""").containsMatchIn(l) }
    }

    /** Every name shown in [v] (for [asked]). */
    fun names(v: CountdownsView): List<String> = (listOfNotNull(v.hero) + v.rows).map { it.name }

    private fun whence(r: CountdownRow): String = when {
        r.days == 0L -> "today"
        r.days == 1L -> "tomorrow"
        else -> "in ${r.days} days"
    }

    private fun source(s: CountdownSource): String = when (s) {
        CountdownSource.OWN -> "typed"
        CountdownSource.GIFTS -> "from Gifts"
        CountdownSource.TRIP -> "a trip"
        CountdownSource.CHRISTMAS -> "Christmas"
        CountdownSource.SCHOOL -> "school holiday"
    }

    /**
     * "Countdowns · 4 · on Today: Christmas in 43 days" ("the soonest: …" when none is chosen; "· counted in sleeps (a
     * sleep a day)" with Sleeps on), then, when [full], each one soonest first. Empty with none, and not [full] with only
     * the built-in Christmas.
     */
    fun askLines(v: CountdownsView, full: Boolean): List<String> {
        val hero = v.hero ?: return emptyList()
        val all = (listOf(hero) + v.rows).sortedWith(compareBy<CountdownRow> { it.days }.thenBy { it.name.lowercase() })
        // Christmas alone, built in and not chosen for Today, isn't worth a line on every question.
        if (!full && !v.heroOnToday && all.all { it.source == CountdownSource.CHRISTMAS }) return emptyList()
        val lead = CountdownRules.tileLine(hero, sleeps = false).text
        val head = listOfNotNull(
            "Countdowns · ${all.size}",
            (if (v.heroOnToday) "on Today: " else "the soonest: ") + lead,
            if (v.sleeps) "counted in sleeps (a sleep a day)" else null,
        ).joinToString(" · ")
        if (!full) return listOf(head)
        return listOf(head) + all.take(ASK_ROWS).map { r ->
            listOfNotNull(
                r.name, r.dateLine, whence(r), source(r.source).takeIf { r.source != CountdownSource.CHRISTMAS }, r.extra,
                if (v.heroOnToday && r.key == hero.key) "on Today" else null,
            ).joinToString(" · ")
        }
    }
}

/** The countdowns typed on a replica, and the Countdowns setting. */
class Countdowns(
    private val replica: Replica,
    private val newId: () -> String,
    private val nowMs: () -> Long,
    private val calendar: LocalCalendar = LocalCalendar.UTC,
) {
    private fun today() = calendar.epochDayOf(nowMs())

    fun items(): List<CountdownItem> = CountdownRules.items(replica.entities(EntityTypes.COUNTDOWN).associate { it.ref.entityId to it.fields })

    fun settings(): CountdownSettings = CountdownRules.settings(replica.entity(EntityTypes.COUNTDOWN_SETTING, SETTING_ID)?.fields)

    /** Adds (or, for the same name, updates) what [text] says; refused with a reason when it can't. */
    fun add(text: String): CountdownAdded {
        val today = today()
        val e = CountdownRules.read(text, today) ?: return CountdownAdded(CountdownRules.NOT_READ, refused = true)
        if (e.name.isEmpty()) return CountdownAdded(CountdownRules.NO_NAME, refused = true)
        val items = items()
        val existing = items.firstOrNull { it.name.equals(e.name, ignoreCase = true) }
        if (existing == null && items.size >= CountdownRules.MAX_OWN) return CountdownAdded(CountdownRules.TOO_MANY, refused = true)
        if (e.year != 0 && CivilDate.toEpochDay(e.year, e.month, minOf(e.day, CivilDate.lengthOfMonth(e.year, e.month))) < today) {
            return CountdownAdded(CountdownRules.PASSED, refused = true)
        }
        val id = existing?.id ?: newId()
        var fields = CountdownRules.fields(e, nowMs())
        if (existing != null) fields = fields - CountdownFields.ADDED_AT
        replica.commitLocal(EntityTypes.COUNTDOWN, id, fields)
        val saved = items().first { it.id == id }
        val replaced = existing != null
        return CountdownAdded(CountdownRules.addedLine(saved, today, replaced), refused = false, page = CountdownRules.pageLine(saved, replaced))
    }

    /**
     * Removes one typed here for good, or hides an automatic one (a birthday, a trip, Christmas); false when [key]
     * names nothing. Either way it stops being the one on Today.
     */
    fun remove(key: String): Boolean {
        val s = settings()
        val unpin = if (s.pinnedKey == key) mapOf(CountdownSettingFields.PINNED to "".fv()) else emptyMap()
        if (key.startsWith("c:")) {
            val id = key.removePrefix("c:")
            if (items().none { it.id == id }) return false
            replica.commitLocal(EntityTypes.COUNTDOWN, id, mapOf(CountdownFields.DELETED to true.fv()))
            if (unpin.isNotEmpty()) replica.commitLocal(EntityTypes.COUNTDOWN_SETTING, SETTING_ID, unpin)
            return true
        }
        if (key != CountdownRules.CHRISTMAS_KEY && !key.startsWith("g:") && !key.startsWith("t:") && !key.startsWith("s:")) return false
        if (key in s.hidden) return false
        replica.commitLocal(EntityTypes.COUNTDOWN_SETTING, SETTING_ID, unpin + mapOf(
            CountdownSettingFields.HIDDEN to (s.hidden + key).sorted().joinToString("\n").fv(),
        ))
        return true
    }

    /** Shows every hidden automatic countdown again; false when none was hidden. */
    fun showHidden(): Boolean {
        if (settings().hidden.isEmpty()) return false
        replica.commitLocal(EntityTypes.COUNTDOWN_SETTING, SETTING_ID, mapOf(CountdownSettingFields.HIDDEN to "".fv()))
        return true
    }

    /** Makes [key] the one on Today ("" for none). */
    fun pin(key: String): Boolean {
        if (settings().pinnedKey == key) return false
        replica.commitLocal(EntityTypes.COUNTDOWN_SETTING, SETTING_ID, mapOf(CountdownSettingFields.PINNED to key.fv()))
        return true
    }

    /** Counts in sleeps (true) or days. */
    fun setSleeps(sleeps: Boolean): Boolean {
        if (settings().sleeps == sleeps) return false
        replica.commitLocal(EntityTypes.COUNTDOWN_SETTING, SETTING_ID, mapOf(CountdownSettingFields.SLEEPS to sleeps.fv()))
        return true
    }

    companion object { const val SETTING_ID = "countdowns" }
}

/**
 * Countdowns' small cards stand two to a row. Found and fixing week 10, A7 (g26 7): "Grandma Rose's / birthday" took two
 * lines on the cover and made its card taller than the one beside it. Non-AI, pure.
 */
object CountdownCardRules {
    /** The most lines a small card's name takes. */
    const val NAME_MAX_LINES = 2

    /**
     * The lines every name in a row of cards is given: the most any of them needs at the card's width ([lineCounts], each
     * measured at up to [NAME_MAX_LINES]), so a two-line name gives its neighbour two too and the row stands level; one
     * for an empty row.
     */
    fun nameLines(lineCounts: List<Int>): Int = (lineCounts.maxOrNull() ?: 1).coerceIn(1, NAME_MAX_LINES)
}
