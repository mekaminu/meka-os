package os.meka.core.domain

import os.meka.core.sync.FieldValue
import os.meka.core.sync.fv

/*
 * Travel mode, bookings from email (2026-12-17; non-AI, pure): **a booking confirmation is offered on the trip it falls
 * on, added on his tap**. The server reads a confirmed flight, train, stay or hire car from an email's sender, subject
 * and kept preview and writes one `mail_find` of kind BOOKING per leg. Slice 2: when those name no day the email is read
 * whole once ([needsWhole], [readWhole]; only the legs are kept, never its text), and a later email saying the booking was
 * cancelled ([cancelled]) takes its offer away. Needs you's mail finds card
 * shows "Flight BA478 · Sat 14 Nov 07:40 · ref ABC123 · for Barcelona" with **Add** (onto the trip's timeline, as if he
 * had typed it; Undo takes it off) and **Not needed**. A booking no trip covers isn't shown, so a day's train ticket to
 * work never asks; it shows by itself once he adds the trip. The one exception is a stay of a night or more in a place
 * Navilife knows ([TripZoneRules.placeOf]): it offers to start the trip ("starts a trip to Lisbon"), with the stay on it.
 *
 * Every word of an email is someone else's (ADR-006): nothing is added without his tap, nothing is booked, paid,
 * cancelled, opened or sent, and no link is taken from the email.
 */

/** One booked leg an email confirms. [place] is a known place a stay is in, else null. */
data class MailBooking(
    val kind: BookingKind, val title: String, val day: Long, val endDay: Long?, val minute: Int?, val ref: String?, val place: String? = null,
)

/**
 * A booking an email says was cancelled: its reference, the days and flight numbers it names, its kind when it says one,
 * and its [words] (in memory only, to match a hotel or a place by name).
 */
data class MailBookingCancel(val ref: String?, val days: Set<Long>, val numbers: Set<String>, val kind: BookingKind?, val words: String)

/** What an email read whole says: the legs it confirms, or the booking it cancels. */
data class MailBookingWhole(val legs: List<MailBooking>, val cancel: MailBookingCancel?)

object MailBookingRules {
    const val KIND_BOOKING = "BOOKING"
    /** How far back the server reads confirmations (as far as it keeps them). */
    const val WINDOW_DAYS = 90
    const val WINDOW_MS = WINDOW_DAYS * 86_400_000L
    /** A day further than this after the email is a misread. */
    const val MAX_DAYS = 400
    /** A stay longer than this doesn't start a trip on its own. */
    const val MAX_NIGHTS = 35

    const val TITLE = "Bookings from your mail"
    const val START_TRIP = "Start trip"
    const val GONE = "That booking's trip isn't in Trips any more"

    private val I = RegexOption.IGNORE_CASE
    private val CONFIRMED = Regex(
        """\b(?:(?:booking|reservation|itinerary|trip|flight|stay|order)\s+(?:is\s+|has\s+been\s+)?confirm(?:ed|ation)|confirmed\s+(?:booking|reservation)|confirmation\s+(?:of|for)\s+your\s+(?:booking|reservation|stay|flight|trip|journey|car)|(?:booking|reservation)\s+(?:reference|ref|number|details)|your\s+(?:e-?tickets?|itinerary|tickets?\s+(?:to|for))|(?:is|you're|you\s+are)\s+(?:all\s+)?(?:confirmed|booked)|thanks?(?:\s+you)?\s+for\s+(?:your\s+)?booking)\b""", I,
    )
    /** Called off, not finished, only a price, or about a trip already had. "Free cancellation" isn't one of these. */
    private val NOT_BOOKED = Regex(
        """\b(?:(?:has|have)\s+(?:now\s+)?been\s+cancell?ed|(?:is|was|booking|reservation|flight|trip)\s+cancell?ed|cancell?ation\s+(?:confirmed|confirmation|of\s+your)|you(?:'ve|\s+have)\s+cancell?ed|not\s+(?:yet\s+)?confirmed|(?:complete|finish|resume)\s+(?:your\s+)?(?:booking|reservation)|awaiting\s+payment|still\s+(?:thinking|interested|looking)|your\s+quote|refund(?:ed)?|how\s+was|rate\s+your|review\s+your|leave\s+a\s+review|thanks?(?:\s+you)?\s+for\s+(?:staying|flying|travelling))\b""", I,
    )

    private val KINDS = listOf(
        BookingKind.CAR to Regex("""\b(?:car\s+(?:hire|rental)|(?:hire|rental)\s+car|hertz|avis|europcar|sixt|enterprise\s+rent|pick-?up\s+(?:date|location))\b""", I),
        BookingKind.FLIGHT to Regex("""\b(?:flights?|airlines?|airways|easyjet|ryanair|jet2|wizz\s?air|vueling|boarding\s+pass)\b""", I),
        BookingKind.TRAIN to Regex("""\b(?:trains?|trainline|railway|rail|eurostar|lner|avanti)\b""", I),
        BookingKind.STAY to Regex("""\b(?:hotels?|hostel|airbnb|booking\.com|premier\s+inn|travelodge|apartments?|villa|check-?\s?in.{1,80}check-?\s?out|\d+\s+nights?|your\s+stay)\b""", I),
    )

    /** The kind the subject names, else the sender, else the preview; null when none does (a restaurant, a cinema). */
    internal fun kindOf(fromName: String?, fromAddress: String?, subject: String?, preview: String?): BookingKind? {
        val from = listOfNotNull(fromName, fromAddress?.substringAfter('@')).joinToString(" ")
        for (t in listOf(subject, from, preview)) {
            if (t.isNullOrBlank()) continue
            // The earliest word wins within one text ("Your stay … add a flight").
            KINDS.mapNotNull { (k, r) -> r.find(t)?.let { k to it.range.first } }.minByOrNull { it.second }?.let { return it.first }
        }
        return null
    }

    // ---- Days and times ----

    private const val MONTH = "jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sept?(?:ember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?"
    private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
    private val DATE = Regex(
        """\b(?:(\d{1,2})(?:st|nd|rd|th)?[\s-]+(?:of\s+)?($MONTH)\b(?:,?[\s-]+(20\d\d)\b)?|($MONTH)\s+(\d{1,2})(?:st|nd|rd|th)?\b(?:,?\s+(20\d\d)\b)?|(\d{1,2})[/.](\d{1,2})[/.](20\d\d|\d\d)\b|(20\d\d)-(\d\d)-(\d\d)\b)""", I,
    )
    /** Words right before a date that make it the day he booked, not the day he travels. */
    private val BOOKED_ON = Regex("""\b(?:booked|booking\s+date|ordered|order\s+date|purchased|issued|paid|payment\s+date|cancel(?:lation)?(?:\s+\w+){0,3})(?:\s+(?:on|by|date))?\W{0,3}(?:mon|tues?|wed(?:nes)?|thur?s?|fri|sat(?:ur)?|sun)?(?:day)?\W{0,3}$""", I)
    private val CHECK_IN = Regex("""\b(?:check(?:ing)?-?\s?in|arriv(?:al|e|ing)|from)\b""", I)
    private val CHECK_OUT = Regex("""\b(?:check(?:ing)?-?\s?out|depart(?:ure|ing)?|leav(?:e|ing)|drop-?\s?off|return|until|till|to)\b|[–-]""", I)
    private val RETURN = Regex("""\b(?:return(?:ing)?|inbound|coming\s+back)\b""", I)
    private val TIME = Regex("""(?<!\d)(\d{1,2})[:.](\d{2})(?!\d)\s?(am|pm)?\b|(?<!\d)(\d{1,2})\s?(am|pm)\b""", I)

    internal data class Found(val day: Long, val start: Int, val end: Int)

    /** The dates [t] writes out, in order, each on or after [receivedDay] (no year = the next one to come). */
    internal fun dates(t: String, receivedDay: Long): List<Found> = DATE.findAll(t).mapNotNull { m ->
        val g = m.groupValues
        val (d, mo, y) = when {
            g[1].isNotEmpty() -> Triple(g[1].toInt(), monthOf(g[2]), g[3].toIntOrNull())
            g[4].isNotEmpty() -> Triple(g[5].toInt(), monthOf(g[4]), g[6].toIntOrNull())
            g[7].isNotEmpty() -> Triple(g[7].toInt(), g[8].toInt(), g[9].toInt().let { if (it < 100) 2000 + it else it })
            else -> Triple(g[12].toInt(), g[11].toInt(), g[10].toInt())
        }
        if (mo !in 1..12) return@mapNotNull null
        val ry = CivilDate.fromEpochDay(receivedDay).year
        val day = (if (y != null) listOf(y) else listOf(ry, ry + 1)).firstNotNullOfOrNull { year ->
            if (d < 1 || d > CivilDate.lengthOfMonth(year, mo)) null
            else CivilDate.toEpochDay(year, mo, d).takeIf { it >= receivedDay }
        } ?: return@mapNotNull null
        if (day - receivedDay > MAX_DAYS || BOOKED_ON.containsMatchIn(t.substring(0, m.range.first).takeLast(48))) return@mapNotNull null
        Found(day, m.range.first, m.range.last + 1)
    }.toList()

    private fun monthOf(s: String): Int = MONTHS.indexOf(s.lowercase().take(3)) + 1

    /** The time written just after a date ("14 Nov 2026 at 07:40"), else just before it ("07:40, Sat 14 Nov"). */
    private fun timeBy(t: String, f: Found): Int? {
        val after = t.substring(f.end).take(28)
        // Another date first: that time is the other day's.
        val stop = DATE.find(after)?.range?.first ?: after.length
        TIME.findAll(after.take(stop)).firstNotNullOfOrNull(::minuteOf)?.let { return it }
        return TIME.findAll(t.substring(0, f.start).takeLast(16)).lastOrNull()?.let(::minuteOf)
    }

    private fun minuteOf(m: MatchResult): Int? {
        val g = m.groupValues
        val half = (g[3] + g[5]).lowercase()
        var h = (g[1] + g[4]).toInt()
        val min = g[2].toIntOrNull() ?: 0
        if (half.isNotEmpty()) {
            if (h !in 1..12) return null
            h = h % 12 + if (half == "pm") 12 else 0
        }
        return (h * 60 + min).takeIf { h in 0..23 && min in 0..59 }
    }

    // ---- What it's called ----

    private val FLIGHT_NO = Regex("""\b[Ff]light(?:\s+(?:[Nn]o\.?|[Nn]umber))?\s*:?\s*([A-Z]{2,3}|[A-Z]\d|\d[A-Z])\s?0*([1-9]\d{0,3})\b""")
    private val KNOWN_NO = Regex("""\b(BA|FR|EZY|EJU|U2|LS|W6|W9|VY|IB|AF|KL|LH|TP|AZ|EI|EK|QR|TK|VS|AA|UA|DL|LX|SK|BY|TOM)\s?0*([1-9]\d{1,3})\b""")
    private const val NAME = """[A-ZÀ-Þ][\wÀ-ÿ'’&-]*"""
    /** "to Barcelona", "to Manchester Piccadilly". */
    private val TO = Regex("""\bto\s+($NAME(?:\s+$NAME){0,2})""")
    private val HOTEL_FIRST = Regex("""\b((?:Hotel|Hostel|Villa|Hostal|Casa|Premier Inn|Travelodge|Ibis|Novotel|Hilton|Marriott|Holiday Inn)(?:\s+$NAME){0,4})""")
    private val HOTEL_LAST = Regex("""\b((?:$NAME\s+){1,4}(?:Hotel|Hostel|Inn|Apartments?|Resort|Villas?|Suites|Lodge|B&B))\b""")
    private val AT = Regex("""\b(?:[Aa]t|[Ss]tay\s+with)\s+(?:the\s+|The\s+)?($NAME(?:\s+$NAME){0,4})""")
    private val NOT_NAME = setOf("your", "our", "the", "you", "this", "view", "manage", "check", "add", "see", "flight", "booking", "reservation", "confirmed", "confirmation", "thanks", "thank", "we", "make", "book", "ref", "reference", "for", "is", "check-in", "check-out", "checkin", "checkout", "arrival", "departure", "pick-up", "drop-off")

    private fun name(s: String): String? {
        val words = s.split(' ').filter { it.isNotEmpty() }
            .dropWhile { it.lowercase() in NOT_NAME }
            .takeWhile { w -> w.lowercase() !in NOT_NAME && !DATE_WORD.matches(w) }
        return words.joinToString(" ").trim(' ', '-', '&').takeIf { it.length >= 3 && it.any(Char::isLetter) }?.take(40)
    }

    private val DATE_WORD = Regex("""(?:mon|tue|tues|wed|thu|thur|thurs|fri|sat|sun|$MONTH)(?:s?day|nesday|urday)?""", I)

    /** "Hotel Miramar", "The Grange Hotel", else what the stay is "at"; a bare "Hotel" names nothing. */
    private fun stayName(t: String): String? = sequenceOf(HOTEL_FIRST, HOTEL_LAST, AT).flatMap { it.findAll(t) }
        .mapNotNull { name(it.groupValues[1]) }.firstOrNull { it.lowercase() !in BARE_STAY }

    private val BARE_STAY = setOf("hotel", "hostel", "villa", "villas", "hostal", "casa", "inn", "lodge", "resort", "suites", "apartment", "apartments")

    private fun flightNo(t: String): String? = (FLIGHT_NO.find(t) ?: KNOWN_NO.find(t))?.let { it.groupValues[1] + it.groupValues[2] }

    /** The booking reference a "reference / ref / PNR / confirmation number" names: capitals and digits, never a word or a year. */
    private val REF_LEAD = Regex("""\b(?:booking|reservation|confirmation|itinerary|reference|ref|pnr)\b(?:[\s.:#()]+(?:booking|reservation|confirmation|confirmed|reference|ref|number|no|code|id|is|your))*[\s.:#()]*""", I)
    private val REF_TOKEN = Regex("""^([A-Z0-9][A-Z0-9-]{3,15})(?![\w-])""")

    internal fun refIn(t: String): String? = REF_LEAD.findAll(t).firstNotNullOfOrNull { m ->
        refAt(t, m.range.last + 1)
    }

    private fun refAt(t: String, at: Int): String? = REF_TOKEN.find(t.substring(at))?.groupValues?.get(1)?.trimEnd('-')?.takeIf { r ->
        r.length >= 4 && !(r.length == 4 && r.startsWith("20") && r.all(Char::isDigit)) && KNOWN_NO.matchEntire(r) == null &&
            !DATE.containsMatchIn(r) && (r.any(Char::isDigit) || r.length in 5..8) && r.lowercase() !in NOT_NAME
    }

    /** A known place the words are "in" or "to" ("your stay in Lisbon", "Hotel Arts, Barcelona"). */
    private fun placeIn(t: String): String? = IN_PLACE.findAll(t).firstNotNullOfOrNull { m ->
        TripZoneRules.placeOf(m.groupValues[1])?.label?.takeIf { m.groupValues[1].startsWith(it) }
    }
    private val IN_PLACE = Regex("""(?:\b(?:in|to|for)\s+|,\s*)($NAME(?:\s+(?:el\s+)?$NAME){0,2})""")

    // ---- Reading ----

    /**
     * The legs an email received on [receivedDay] confirms (an outward and a return flight are two), or none when its
     * words don't say for sure: it must say it's a confirmed booking (not called off, unfinished, a quote or a review),
     * name what kind it is, and write out a day to come.
     */
    fun read(fromName: String?, fromAddress: String?, subject: String?, preview: String?, receivedDay: Long): List<MailBooking> {
        val texts = texts(subject, preview)
        if (!confirms(texts)) return emptyList()
        val kind = kindOf(fromName, fromAddress, subject, preview) ?: return emptyList()
        val t = texts.joinToString(" | ")
        val days = dates(t, receivedDay)
        if (days.isEmpty()) return emptyList()
        val ref = texts.firstNotNullOfOrNull(::refIn)
        return build(kind, t, days, ref, MailReceiptRules.merchant(fromName, fromAddress))
    }

    private fun texts(vararg t: String?): List<String> = t.mapNotNull { s -> s?.replace(SPACES, " ")?.trim()?.takeIf { it.isNotEmpty() } }
    private val SPACES = Regex("""\s+""")

    private fun confirms(texts: List<String>): Boolean =
        texts.any { CONFIRMED.containsMatchIn(it) } && texts.none { NOT_BOOKED.containsMatchIn(it) }

    private fun build(kind: BookingKind, t: String, days: List<Found>, ref: String?, who: String?): List<MailBooking> =
        if (kind == BookingKind.STAY || kind == BookingKind.CAR) span(kind, t, days, ref, who) else legs(kind, t, days, ref, who)

    // ---- Slice 2: the whole email, when its subject and preview aren't enough ----

    /** Emails read whole per check, at most. */
    const val PER_CHECK = 5

    /**
     * Whether the email is worth reading whole: it confirms a flight, train, stay or hire car without naming a day, or
     * says a booking was cancelled without naming which (no reference and no day).
     */
    fun needsWhole(fromName: String?, fromAddress: String?, subject: String?, preview: String?, receivedDay: Long): Boolean {
        cancelled(fromName, fromAddress, subject, preview, receivedDay)?.let { return it.ref == null && it.days.isEmpty() }
        val texts = texts(subject, preview)
        return confirms(texts) && kindOf(fromName, fromAddress, subject, preview) != null && dates(texts.joinToString(" | "), receivedDay).isEmpty()
    }

    /**
     * What an email [needsWhole] says once its plain words ([body]) are read. An email this long holds other days too (when
     * it was booked, free cancellation, an offer), so only a day beside a travel word of its kind counts ([travelDay]), and
     * the legs are read from the words around the first one. Only days, times, a reference and a name come out of it.
     */
    fun readWhole(fromName: String?, fromAddress: String?, subject: String?, preview: String?, body: String, receivedDay: Long): MailBookingWhole {
        val none = MailBookingWhole(emptyList(), null)
        cancelled(fromName, fromAddress, subject, preview, receivedDay, body)?.let { return MailBookingWhole(emptyList(), it) }
        val texts = texts(subject, preview)
        val kind = kindOf(fromName, fromAddress, subject, preview) ?: return none
        if (!confirms(texts)) return none
        val b = body.lines().map { it.replace(SPACES, " ").trim() }.filter { it.isNotEmpty() }.joinToString(" | ")
        if (saysCancelled(b.take(OPENING), subject = false)) return none
        val all = dates(b, receivedDay)
        val at = all.indexOfFirst { travelDay(kind, b, it) }
        if (at < 0) return none
        val first = all[at]
        // The words just before it (a flight's number, a hotel's name), never another day's.
        val from = maxOf(first.start - BEFORE, DATE.findAll(b.substring(0, first.start)).lastOrNull()?.let { it.range.last + 1 } ?: 0, 0)
        val t = (texts + b.substring(from, minOf(b.length, first.start + AFTER))).joinToString(" | ")
        val days = dates(t, receivedDay).filter { travelDay(kind, t, it) }
        if (days.isEmpty()) return none
        val ref = texts.firstNotNullOfOrNull(::refIn) ?: refInBody(body)
        return MailBookingWhole(build(kind, t, days, ref, MailReceiptRules.merchant(fromName, fromAddress)), null)
    }

    private const val OPENING = 600
    private const val BEFORE = 160
    private const val AFTER = 1_200

    private val TRAVEL_WORDS = mapOf(
        BookingKind.FLIGHT to Regex("""\b(?:depart\w*|outbound|outward|leav(?:e|es|ing)|fly(?:ing)?|flights?|journey|travel(?:ling)?|return(?:ing)?|inbound)\b""", I),
        BookingKind.TRAIN to Regex("""\b(?:depart\w*|outbound|outward|out|leav(?:e|es|ing)|trains?|journey|travel(?:ling)?|return(?:ing)?|inbound)\b""", I),
        BookingKind.STAY to Regex("""\b(?:check(?:ing)?-?\s?(?:in|out)|arriv\w*|depart\w*|stay(?:ing)?|nights?|dates?)\b""", I),
        BookingKind.CAR to Regex("""\b(?:pick(?:ing)?-?\s?up|collect\w*|drop-?\s?off|return\w*|hire|rental)\b""", I),
    )
    /** In the same sentence before a day, these make it something else's: when he booked, pays or may cancel, an offer, a birthday. */
    private val OTHER_DAY = Regex(
        """\b(?:booked|booking\s+date|ordered|order\s+date|purchased?|issued|paid|pay|payments?|due|cancel\w*|refund\w*|amend\w*|chang(?:e|es|ed)|offers?|valid|expir\w*|insurance|deadline|sale|birth|born|updated|opens?)\b""", I,
    )
    private val SENTENCE_END = Regex("""[.!?]\s|\|""")

    /** Whether [f] in [t] is a day of travel for [kind]: a travel word (or a flight number) shortly before it, nothing else's. */
    private fun travelDay(kind: BookingKind, t: String, f: Found): Boolean {
        val before = t.substring(0, f.start).takeLast(80)
        if (OTHER_DAY.containsMatchIn(before.substring(SENTENCE_END.findAll(before).lastOrNull()?.let { it.range.last + 1 } ?: 0))) return false
        return TRAVEL_WORDS[kind]?.containsMatchIn(before) == true || (kind == BookingKind.FLIGHT && KNOWN_NO.containsMatchIn(before))
    }

    /** In a whole email only words that name a reference lead to one ("Your booking" above "LONDON" doesn't). */
    private val BODY_REF_LEAD = Regex("""\b(?:(?:booking|reservation|confirmation|itinerary)\s+(?:reference|ref|number|no|code|id)(?:\s+(?:number|no|code))?|reference(?:\s+(?:number|no|code))?|pnr)\b[\s.:#()]*(?:is\b[\s:]*)?""", I)

    private fun refInBody(body: String): String? {
        val t = body.replace(SPACES, " ")
        return BODY_REF_LEAD.findAll(t).firstNotNullOfOrNull { refAt(t, it.range.last + 1) }
    }

    // ---- Slice 2: cancelled ----

    private const val NOUN = """(?:bookings?|reservations?|flights?|trip|stay|order|itinerary|tickets?|car\s+hire|rental)"""
    private val CANCELLED = Regex(
        """\b(?:$NOUN\s+cancell?ed|you(?:['’]ve|\s+have)?\s+(?:successfully\s+)?cancell?ed\s+(?:your|the)|cancell?ation\s+(?:is\s+)?(?:confirmed|confirmation)|confirmation\s+of\s+(?:your\s+)?cancell?ation)\b""", I,
    )
    private val CANCELLATION_OF = Regex("""^\W*cancell?ation\s+of\s+(?:your\s+)?$NOUN\b""", I)
    /** "If your flight is cancelled", "once your booking has been cancelled": what would happen, not what did. */
    private val IF = Regex("""\b(?:if|when|whenever|unless|until|should|in\s+case|once|whether|any)\b[^.!?|]*$""", I)

    private fun saysCancelled(t: String, subject: Boolean): Boolean =
        (subject && CANCELLATION_OF.containsMatchIn(t)) ||
            (CANCELLED.findAll(t) + WAS_CANCELLED.findAll(t).filter { ofABooking(t.substring(0, it.range.first)) })
                .any { m -> !IF.containsMatchIn(t.substring(0, m.range.last + 1).takeLast(120)) }

    private val WAS_CANCELLED = Regex("""\s(?:is|are|was|were|has|have)\s+(?:now\s+)?(?:been\s+)?(?:successfully\s+|now\s+)?cancell?ed\b""", I)
    private val NOUN_LAST = Regex("""\b$NOUN$""", I)

    /**
     * Whether [before] ends with a booking word and at most four more words of the same sentence ("flight on 14 November
     * 2026" … has been cancelled). By hand, not a counted lazy group in [CANCELLED]: Kotlin/Native most likely missed the
     * second booking word of an email that way (nightly Mac run, 2026-12-17; the JVM read it).
     */
    private fun ofABooking(before: String): Boolean {
        var rest = before.trimEnd()
        repeat(5) {
            if (NOUN_LAST.containsMatchIn(rest)) return true
            val word = rest.substringAfterLast(' ')
            if (word.length == rest.length || word.any { it == '.' || it == '!' || it == '?' }) return false
            rest = rest.substring(0, rest.length - word.length).trimEnd()
        }
        return false
    }

    /** The booking the subject or preview says was cancelled ([body] only adds which one), or null when neither says so. */
    fun cancelled(fromName: String?, fromAddress: String?, subject: String?, preview: String?, receivedDay: Long, body: String? = null): MailBookingCancel? {
        if (texts(subject).none { saysCancelled(it, subject = true) } && texts(preview).none { saysCancelled(it, subject = false) }) return null
        val head = texts(subject, preview)
        val words = (head + texts(body)).joinToString(" | ")
        return MailBookingCancel(
            ref = head.firstNotNullOfOrNull { refIn(it) ?: cancelledRef(it) } ?: body?.let(::refInBody),
            days = dates(words, receivedDay).map { it.day }.toSet(),
            numbers = flightNos(words), kind = kindOf(fromName, fromAddress, subject, preview),
            words = listOfNotNull(words, fromName, fromAddress?.substringAfter('@')).joinToString(" | ").lowercase(),
        )
    }

    /** "Booking cancelled: ABC123". */
    private val CANCELLED_LEAD = Regex("""\bcancell?ed[\s.:#()–-]*""", I)
    private fun cancelledRef(t: String): String? = CANCELLED_LEAD.findAll(t).firstNotNullOfOrNull { refAt(t, it.range.last + 1) }

    private fun flightNos(t: String): Set<String> = (FLIGHT_NO.findAll(t) + KNOWN_NO.findAll(t)).map { it.groupValues[1] + it.groupValues[2] }.toSet()

    private val TITLE_NO = Regex("""^Flight ([A-Z0-9]{2,3}\d{1,4})$""")
    /** What a title says before the name that tells one booking from another ("Train to Leeds" is told by "Leeds"). */
    private val TITLE_LEAD = Regex("""^(?:(?:Flight|Train)(?:\s+home)?(?:\s+(?:to|from|with))?|Stay(?:\s+(?:in|booked\s+with))?|Car\s+hire(?:\s+with)?)(?:\s+|$)""")

    /**
     * Whether [c] cancels the booking [f] offers. The same reference does, except a flight whose number isn't among the
     * ones it names (one leg of two). With no reference on one side it must be the same kind, name it (the flight's
     * number, the hotel, the place or the company) and its day; a hotel named with no day at all is enough. Two different
     * references never match, so a cancelled booking never hides the one made in its place.
     */
    fun cancels(c: MailBookingCancel, f: MailFind): Boolean {
        if (f.kind != KIND_BOOKING) return false
        val title = f.what ?: return false
        val number = TITLE_NO.find(title)?.groupValues?.get(1)
        if (number != null && c.numbers.isNotEmpty() && number !in c.numbers) return false
        val a = c.ref?.let(::plainRef)
        val b = f.ref?.let(::plainRef)
        if (a != null && b != null) return a == b
        if (c.kind?.wire != f.bookingKind) return false
        val name = title.replace(TITLE_LEAD, "").trim().lowercase()
        val named = if (number != null) number in c.numbers else name.isNotEmpty() && name in c.words
        if (!named) return false
        return f.renewDay in c.days || (c.days.isEmpty() && f.bookingKind == BookingKind.STAY.wire)
    }

    private fun plainRef(r: String): String = r.uppercase().filter(Char::isLetterOrDigit)

    /** [MailFindFields.ANSWERED_WHY] on a booking a later email cancelled: it isn't offered any more. */
    const val ANSWERED_CANCELLED = "cancelled"

    /** Written by the server when an email received at [atMs] cancelled the booking; [confirmedAgain] takes it off. */
    fun cancelledFields(atMs: Long): Map<String, FieldValue> =
        mapOf(MailFindFields.ANSWERED_AT to atMs.fv(), MailFindFields.ANSWERED_WHY to ANSWERED_CANCELLED.fv())
    fun confirmedAgain(): Map<String, FieldValue> =
        mapOf(MailFindFields.ANSWERED_AT to FieldValue.Null, MailFindFields.ANSWERED_WHY to FieldValue.Null)

    private fun span(kind: BookingKind, t: String, days: List<Found>, ref: String?, who: String?): List<MailBooking> {
        // "Check-in Sat 14 Nov … Check-out Wed 18 Nov"; "14 – 18 Nov" names its first day by the number alone.
        val first = days.firstOrNull { CHECK_IN.containsMatchIn(t.substring(0, it.start).takeLast(24)) } ?: days.first()
        val bare = BARE_FROM.find(t.substring(0, first.start).takeLast(24))?.groupValues?.get(1)?.toIntOrNull()
        val start: Long
        val end: Long?
        if (bare != null && bare in 1 until CivilDate.fromEpochDay(first.day).day) {
            start = first.day - (CivilDate.fromEpochDay(first.day).day - bare)
            end = first.day
        } else {
            start = first.day
            end = days.firstOrNull { it.start > first.start && it.day > first.day && 
                (CHECK_OUT.containsMatchIn(t.substring(first.end, it.start)) || OUT_HEAD.containsMatchIn(t.substring(0, first.start).takeLast(40))) }?.day
        }
        val place = placeIn(t)
        val title = when (kind) {
            BookingKind.CAR -> "Car hire" + (who?.let { " with $it" } ?: "")
            else -> stayName(t)?.takeIf { it != place }
                ?: place?.let { "Stay in $it" } ?: ("Stay" + (who?.let { " booked with $it" } ?: ""))
        }
        return listOf(MailBooking(kind, title.take(TripRules.MAX_TITLE), start, end, null, ref, place.takeIf { kind == BookingKind.STAY }))
    }

    /** "Check-in Checkout Sat 14 Nov Wed 18 Nov": both headings, then both days. */
    private val OUT_HEAD = Regex("""\b(?:check-?\s?out|drop-?\s?off)\b""", I)

    /** "14 – " or "14-" right before the date it runs to. */
    private val BARE_FROM = Regex("""(?<!\d)(\d{1,2})(?:st|nd|rd|th)?\s*(?:[–-]|to|until)\s*(?:(?:mon|tue|wed|thu|fri|sat|sun)[a-z]*\s+)?$""", I)

    private fun legs(kind: BookingKind, t: String, days: List<Found>, ref: String?, who: String?): List<MailBooking> {
        val out = days.first()
        val backWord = RETURN.findAll(t).firstOrNull { r -> r.range.first >= out.end }
        val back = backWord?.let { r -> days.firstOrNull { it.start > r.range.first && it.day >= out.day } }
        val head = if (backWord == null) t else t.substring(0, backWord.range.first)
        val tail = backWord?.let { t.substring(it.range.first) }
        val to = TO.findAll(head).firstNotNullOfOrNull { name(it.groupValues[1]) }
        val label = kind.label
        val number = if (kind == BookingKind.FLIGHT) flightNo(head) else null
        val first = MailBooking(
            kind, (number?.let { "$label $it" } ?: to?.let { "$label to $it" } ?: (label + (who?.let { " with $it" } ?: ""))).take(TripRules.MAX_TITLE),
            out.day, null, timeBy(t, out), ref,
        )
        if (back == null || tail == null) return listOf(first)
        val home = (if (kind == BookingKind.FLIGHT) flightNo(tail) else null)?.let { "$label $it" }
            ?: ("$label home" + (to?.let { " from $it" } ?: ""))
        return listOf(first, MailBooking(kind, home.take(TripRules.MAX_TITLE), back.day, null, timeBy(t, back), ref))
    }

    // ---- The find ----

    /** One find per account and leg, so a reminder of the same booking lands on the same one. */
    fun findId(accountId: String, b: MailBooking): String =
        "mf" + ActivityRules.fnv64("mailbooking:$accountId:${b.kind.wire}:${b.day}:${b.ref ?: b.title.lowercase()}" + (if (b.ref != null && b.kind == BookingKind.FLIGHT) ":${b.title.lowercase()}" else ""))

    /** The find's fields, written once by the server. */
    fun serverFields(b: MailBooking, account: String, subject: String?, receivedDay: Long): Map<String, FieldValue> = linkedMapOf(
        MailFindFields.KIND to KIND_BOOKING.fv(),
        MailFindFields.ACCOUNT to account.fv(),
        MailFindFields.WHAT to b.title.fv(),
        MailFindFields.DAY to b.day.fv(),
        MailFindFields.END_DAY to (b.endDay?.fv() ?: FieldValue.Null),
        MailFindFields.START_MINUTE to (b.minute?.toLong()?.fv() ?: FieldValue.Null),
        MailFindFields.BOOKING_KIND to b.kind.wire.fv(),
        MailFindFields.REF to (b.ref?.fv() ?: FieldValue.Null),
        MailFindFields.PLACE to (b.place?.fv() ?: FieldValue.Null),
        MailFindFields.RECEIVED_DAY to receivedDay.fv(),
        MailFindFields.SUBJECT to (subject?.trim()?.take(MailRenewalRules.MAX_SUBJECT)?.takeIf { it.isNotEmpty() }?.fv() ?: FieldValue.Null),
        MailFindFields.TRUST to Trust.UNTRUSTED_EXTERNAL.name.fv(),
    )

    /** The booking [f] adds, on the trip [tripId]. */
    fun entry(f: MailFind, tripId: String): BookingEntry = BookingEntry(
        tripId, BookingKind.of(f.bookingKind), (f.what ?: "Booking").take(TripRules.MAX_TITLE), f.renewDay,
        f.endDay?.takeIf { it > f.renewDay }, f.startMinute, f.ref?.take(TripRules.MAX_REF),
    )

    /** The trip [f] falls on (not over yet), or null. */
    fun tripOf(f: MailFind, trips: List<TripItem>, today: Long): TripItem? = TripRules.tripFor(TripRules.open(trips, today), f.renewDay)

    /** Whether the trip has this booking already, typed or added: the same title, reference and time, or that day's stay or car. */
    fun already(trip: TripItem, e: BookingEntry): Boolean = trip.bookings.any { b ->
        b.day == e.day && (
            b.title.equals(e.title, ignoreCase = true) ||
                (b.kind == e.kind && (b.kind == BookingKind.STAY || b.kind == BookingKind.CAR)) ||
                (b.kind == e.kind && b.ref != null && b.ref.equals(e.ref, ignoreCase = true) && (b.minute == e.minute || b.minute == null || e.minute == null))
            )
    }

    /** The trip a stay in a known place would start when no trip covers it; null for anything else. */
    fun newTrip(f: MailFind): TripEntry? {
        val end = f.endDay ?: return null
        val place = f.place?.takeIf { f.bookingKind == BookingKind.STAY.wire } ?: return null
        return TripEntry(place.take(TripRules.MAX_NAME), f.renewDay, end).takeIf { end > f.renewDay && end - f.renewDay <= MAX_NIGHTS }
    }

    /** Whether [f] is a booking to offer: not answered, not cancelled by a later email, not over, and on a trip that hasn't got it (or one it can start). */
    fun showable(f: MailFind, trips: List<TripItem>, today: Long): Boolean {
        if (f.kind != KIND_BOOKING || f.state != MailFindState.OPEN || f.answeredAtMs != null || (f.endDay ?: f.renewDay) < today) return false
        val trip = tripOf(f, trips, today) ?: return newTrip(f) != null
        return !already(trip, entry(f, trip.id))
    }

    /** One booking per find and one trip per find, so Add on both apps lands on the same ones. */
    fun bookingId(findId: String): String = "mb" + ActivityRules.fnv64("mailbookingadd:$findId")
    fun tripId(findId: String): String = "mt" + ActivityRules.fnv64("mailbookingtrip:$findId")

    fun row(f: MailFind, trips: List<TripItem>, today: Long): MailFindRow {
        val trip = tripOf(f, trips, today)
        val e = entry(f, trip?.id ?: "")
        // "Sat 14 Nov 07:40 · ref ABC123", as the trip's own line says it.
        val details = TripRules.bookingLine(e, "").removePrefix(" · ").removePrefix(e.title).removePrefix(" · ")
            .replace(" · ref ", " · ref\u00A0") // the reference never leaves "ref" at a line's end
        val line = details + " · " + (trip?.let { "for ${it.name}" } ?: "starts a trip to ${newTrip(f)?.name ?: "there"}")
        val title = e.title
        return MailFindRow(
            id = f.id, title = title, line = line, from = MailRenewalRules.fromLine(f), business = f.account == MailLabel.BUSINESS.label,
            spoken = "$title. ${DateGlue.plain(line)}. From your ${f.account} mail.",
            addSpoken = trip?.let { "Add $title to ${it.name}" } ?: "Start a trip to ${newTrip(f)?.name ?: "there"} with $title",
            notNeededSpoken = "$title isn't needed on Trips",
            addLabel = if (trip != null) MailRenewalRules.ADD else START_TRIP,
        )
    }

    /** Alone on the card: "2 bookings for your trips · nothing goes on until you tap". */
    fun headline(n: Int): String = (if (n == 1) "1 booking for your trips" else "$n bookings for your trips") + " · nothing goes on until you tap"

    /** The bar's line after Add: "Added to Barcelona · Flight BA478 · Sat 14 Nov 07:40 · ref ABC123". */
    fun addedLine(e: BookingEntry, tripName: String, started: Boolean): String =
        (if (started) "Started a trip · " else "Added to ") + TripRules.bookingLine(e, tripName)
}
