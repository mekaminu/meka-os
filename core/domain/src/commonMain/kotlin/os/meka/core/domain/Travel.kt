package os.meka.core.domain

import os.meka.core.sync.EntitySnapshot
import os.meka.core.sync.FieldValue

/**
 * Fields of a `travel_time` (weekend football, slice 2b): the drive from home to one club fixture's ground as MEKA's
 * server last worked it out with traffic (Google Routes API, Needs Meka #19). Written only by the server.
 */
object TravelTimeFields {
    /** The fixture's event id. */
    const val EVENT_ID = "eventId"
    /** The ground's key when it was looked up ([FootballRules.venueKey]); a changed place asks again. */
    const val PLACE_KEY = "placeKey"
    /** Minutes of driving with traffic (Int, 1–[TravelRules.MAX_DRIVE_MIN]). */
    const val DRIVE_MIN = "driveMin"
    /** The departure the drive was worked out for. */
    const val DEPART_AT = "departAtMs"
    /** The kick-off it was worked out for; a moved kick-off asks again. */
    const val KICK_OFF = "kickOffMs"
    /** When the server asked. */
    const val CHECKED_AT = "checkedAtMs"
}

/** One fixture's drive from home as the server last worked it out. */
data class TravelTime(val eventId: String, val placeKey: String, val driveMin: Int, val departAtMs: Long, val checkedAtMs: Long, val kickOffMs: Long = 0L)

/**
 * A Leave by that follows the drive (weekend football, slice 2c): the server's latest [driveMin] for the ground, the
 * travel time Meka took with the offer ([setTravelMin]) and when the server worked the drive out ([checkedAtMs]).
 */
data class DriveFollow(val driveMin: Int, val setTravelMin: Int, val checkedAtMs: Long) {
    /** Minutes earlier than when Meka set it (negative: later). */
    val earlierMin: Int get() = TravelRules.travelMin(driveMin) - setTravelMin
}

/**
 * Weekend football, slice 2b (Meka chose Google's Routes API 2026-10-10, Needs Meka #19): the leave-by from a drive
 * time worked out with traffic. Non-AI, pure, unit-tested; the server decides with it when to ask and the devices
 * turn the answer into the detail's offer ([FootballRules.leaveOffer]).
 *
 * - **Leave by** = kick-off − [MEET_EARLY_MIN] (be there before the warm-up) − the drive − [BUFFER_MIN] to spare;
 *   the event's travel time (the existing Leave by) is therefore drive + 25 minutes ([travelMin]).
 * - **When the server asks** ([isDue]): once a club fixture with a place is in the next [AHEAD_DAYS] days (the first
 *   look), again from 18:00 the evening before, and again [BEFORE_LEAVE_MIN] minutes before leaving (traffic on the
 *   day); also when the place changed or kick-off moved. Never once leaving has gone.
 * - **What is sent:** home's coordinates as the weather knows them (the town, not an address) and the ground's place
 *   as the fixture has it — no names, no title, no notes.
 * - Without the key the feed is [STATUS_OFF]: Setup says "Travel times · add the Google key" and the detail keeps the
 *   ground's remembered time ("as last time").
 */
object TravelRules {
    /** The server's feed id (Calendars lists it as "Travel times"). */
    const val PROVIDER = "travel"
    const val LABEL = "Google Routes · drive times to football"
    /** The feed's status while the server has no Google key. */
    const val STATUS_OFF = "off"
    const val MEET_EARLY_MIN = 15
    const val BUFFER_MIN = 10
    /** The drive assumed for the first look's departure time, before any answer. */
    const val GUESS_DRIVE_MIN = 30
    /** A drive longer than this is not a football trip MEKA trusts (and keeps the travel time under 240). */
    const val MAX_DRIVE_MIN = 180
    const val AHEAD_DAYS = 8
    /** 18:00 the evening before. */
    const val EVENING_MIN = 18 * 60
    const val BEFORE_LEAVE_MIN = 60
    /** At most this many lookups a day (Meka capped Google at 100 a day; MEKA stays well under). */
    const val MAX_PER_DAY = 40
    const val DRIVE = "drive"
    private const val MIN_MS = 60_000L
    /** Waits after a fixture's first, second, … failed lookup ([retryWaitMs]); the last one repeats. */
    private val RETRY_MIN = listOf(30, 60, 180, 360, 720)
    /** Within [RETRY_SOON_MIN] minutes of leaving a failed lookup never waits longer than the first wait. */
    const val RETRY_SOON_MIN = 180

    /** The `travel_time` entity's id for a fixture: the same on every device and the server. */
    fun entityId(eventId: String): String = "tt" + ActivityRules.fnv64("travel:$eventId")

    /** The event's travel time (minutes before kick-off to leave) for a [driveMin] drive. */
    fun travelMin(driveMin: Int): Int = driveMin + MEET_EARLY_MIN + BUFFER_MIN

    /** When to leave for [e] with a [driveMin] drive. */
    fun leaveMs(e: CalendarEvent, driveMin: Int, cal: LocalCalendar): Long =
        FootballRules.kickOffMs(e, cal) - travelMin(driveMin) * MIN_MS

    /** A drive the server can keep: whole minutes, rounded up, 1–[MAX_DRIVE_MIN]; null otherwise. */
    fun driveMin(seconds: Long): Int? {
        if (seconds < 0) return null
        val min = ((seconds + 59) / 60).toInt().coerceAtLeast(1)
        return min.takeIf { it <= MAX_DRIVE_MIN }
    }

    /** A stored lookup; null when incomplete. */
    fun read(s: EntitySnapshot): TravelTime? = read(s.ref.entityId, s.fields)

    fun read(entityId: String, fields: Map<String, FieldValue>): TravelTime? {
        val event = fields[TravelTimeFields.EVENT_ID]?.textOrNull ?: return null
        if (entityId != entityId(event)) return null
        val key = fields[TravelTimeFields.PLACE_KEY]?.textOrNull ?: return null
        val drive = fields[TravelTimeFields.DRIVE_MIN]?.longOrNull?.toInt()?.takeIf { it in 1..MAX_DRIVE_MIN } ?: return null
        return TravelTime(event, key, drive, fields[TravelTimeFields.DEPART_AT]?.longOrNull ?: 0L, fields[TravelTimeFields.CHECKED_AT]?.longOrNull ?: 0L,
            fields[TravelTimeFields.KICK_OFF]?.longOrNull ?: 0L)
    }

    /** The fields the server writes for an answer. */
    fun fields(l: Lookup, driveMin: Int, nowMs: Long): Map<String, FieldValue> = linkedMapOf(
        TravelTimeFields.EVENT_ID to FieldValue.Text(l.eventId),
        TravelTimeFields.PLACE_KEY to FieldValue.Text(l.placeKey),
        TravelTimeFields.DRIVE_MIN to FieldValue.Int64(driveMin.toLong()),
        TravelTimeFields.DEPART_AT to FieldValue.Int64(l.departAtMs),
        TravelTimeFields.KICK_OFF to FieldValue.Int64(l.kickOffMs),
        TravelTimeFields.CHECKED_AT to FieldValue.Int64(nowMs),
    )

    /** One lookup to make: [place] is all that leaves MEKA about the fixture, [departAtMs] the planned departure. */
    data class Lookup(val eventId: String, val place: String, val placeKey: String, val departAtMs: Long, val kickOffMs: Long)

    /** A club fixture MEKA works a drive out for: timed, with a place, not hidden, not on its way to Google. */
    fun eligible(e: CalendarEvent, hidden: Set<String>, clubs: List<String> = FootballRules.CLUBS): Boolean =
        !e.allDay && FootballRules.isClubFixture(e, clubs) && e.id !in hidden && FootballRules.venueKey(LeaveAlarmRules.place(e)) != null

    /**
     * Whether the server should ask about [e] now, given what it [known]. Only for an [eligible] fixture starting
     * within [AHEAD_DAYS] whose leaving is still ahead.
     */
    fun isDue(e: CalendarEvent, known: TravelTime?, nowMs: Long, cal: LocalCalendar): Boolean {
        if (e.startAtMs <= nowMs || e.startAtMs > nowMs + AHEAD_DAYS * CivilDate.DAY_MS) return false
        val key = FootballRules.venueKey(LeaveAlarmRules.place(e)) ?: return false
        if (known == null || known.placeKey != key) return leaveMs(e, known?.driveMin ?: GUESS_DRIVE_MIN, cal) > nowMs
        val leave = leaveMs(e, known.driveMin, cal)
        if (leave <= nowMs) return false
        if (known.kickOffMs != FootballRules.kickOffMs(e, cal)) return true
        val beforeLeave = leave - BEFORE_LEAVE_MIN * MIN_MS
        if (nowMs >= beforeLeave) return known.checkedAtMs < beforeLeave
        val evening = cal.toEpochMs(FootballRules.matchDay(e, cal) - 1, EVENING_MIN)
        return nowMs >= evening && known.checkedAtMs < evening
    }

    /** The lookups due now, soonest kick-off first. */
    fun due(
        events: List<CalendarEvent>, hidden: Set<String>, known: Map<String, TravelTime>, nowMs: Long, cal: LocalCalendar,
        clubs: List<String> = FootballRules.CLUBS,
    ): List<Lookup> =
        events.asSequence()
            .filter { eligible(it, hidden, clubs) && isDue(it, known[it.id], nowMs, cal) }
            .sortedBy { it.startAtMs }
            .map { e ->
                val place = LeaveAlarmRules.place(e)!!
                val drive = known[e.id]?.driveMin ?: GUESS_DRIVE_MIN
                Lookup(e.id, place.take(MAX_PLACE), FootballRules.venueKey(place)!!, leaveMs(e, drive, cal), FootballRules.kickOffMs(e, cal))
            }.toList()

    /**
     * How long to leave a fixture alone after [fails] failed lookups in a row (2026-12-17: one ground Google couldn't
     * place was asked again on every loop until the day's [MAX_PER_DAY] lookups were gone, so no other fixture got its
     * drive). Half an hour, then longer up to twelve hours; close to leaving ([leaveInMs]) never more than half an hour.
     */
    fun retryWaitMs(fails: Int, leaveInMs: Long): Long {
        if (fails <= 0) return 0L
        val wait = if (leaveInMs <= RETRY_SOON_MIN * MIN_MS) RETRY_MIN.first() else RETRY_MIN[(fails - 1).coerceAtMost(RETRY_MIN.size - 1)]
        return wait * MIN_MS
    }

    /** The longest place sent (a calendar's location can carry a whole address; more is never needed). */
    const val MAX_PLACE = 200

    /** The drive [e] has from the server, while it is for the fixture's current place; null otherwise. */
    fun current(e: CalendarEvent, routes: Map<String, TravelTime>): TravelTime? {
        val key = FootballRules.venueKey(LeaveAlarmRules.place(e)) ?: return null
        return routes[e.id]?.takeIf { it.placeKey == key }
    }

    // ---- Slice 2c: Leave by follows the traffic ----

    /** A Leave by moved at least this much earlier by traffic gets a heads-up ([trafficNotices]). */
    const val EARLIER_NOTICE_MIN = 10

    /**
     * The Leave bys that follow the server's drive now. One taken from the "· 25 min drive" offer keeps the ground's
     * key on the fixture's mark ([EventMarkFields.TRAVEL_DRIVE_KEY]); a later answer for the same ground moves it, so
     * the alarm, the heads-up and the detail's line all follow the traffic. It stops following when:
     * - Meka picks a travel time himself (the key is cleared) or turns Leave by off;
     * - the place changed (the answer is for another ground: the time he set stays until the new place is asked);
     * - the answer came after the leaving time he set ([TravelTime.kickOffMs] less [set]) — by then he has gone, or the
     *   alarm has rung, and nothing should move under him.
     * [set] is each event's travel time as stored, [keys] the drive keys, [routes] the server's answers.
     */
    fun follow(set: Map<String, Int>, keys: Map<String, String>, routes: Map<String, TravelTime>): Map<String, DriveFollow> =
        keys.mapNotNull { (id, key) ->
            val travel = set[id] ?: return@mapNotNull null
            val r = routes[id]?.takeIf { it.placeKey == key && it.kickOffMs > 0 } ?: return@mapNotNull null
            if (r.checkedAtMs >= r.kickOffMs - travel * MIN_MS) return@mapNotNull null
            id to DriveFollow(r.driveMin, travel, r.checkedAtMs)
        }.toMap()

    /** "Leave by 08:45 · 35 min drive" for a Leave by that follows the drive. */
    fun leaveLine(e: CalendarEvent, d: DriveFollow, cal: LocalCalendar): String =
        "Leave by ${LocalClock.formatMinute(cal.minuteOfDay(e.startAtMs - travelMin(d.driveMin) * MIN_MS))} · ${driveLabel(d.driveMin)}"

    /**
     * "Leave 15 min earlier for WTFC U7s v Eastfield" · "Traffic · leave by 08:45 · 40 min drive": a heads-up once traffic
     * has moved a followed Leave by [EARLIER_NOTICE_MIN] minutes or more earlier than Meka set it, from the answer's time
     * until the new leaving time (never later). A later leaving time just moves quietly. Hidden and started events
     * don't notify.
     */
    fun trafficNotices(events: List<CalendarEvent>, marks: EventMarks, nowMs: Long, cal: LocalCalendar): List<Notice> {
        if (marks.drives.isEmpty()) return emptyList()
        return events.mapNotNull { e ->
            val d = marks.drives[e.id] ?: return@mapNotNull null
            if (e.allDay || e.startAtMs <= nowMs || marks.isHidden(e.id) || d.earlierMin < EARLIER_NOTICE_MIN) return@mapNotNull null
            val travel = travelMin(d.driveMin)
            val leave = e.startAtMs - travel * MIN_MS
            if (leave <= d.checkedAtMs) return@mapNotNull null
            Notice(
                key = "event:${e.id}:${e.startAtMs}:traffic:$travel", source = NoticeSource.EVENT_REMINDER, tier = NoticeTier.HEADS_UP,
                title = "Leave ${d.earlierMin} min earlier for ${e.title.trim().take(60)}",
                text = "Traffic · " + leaveLine(e, d, cal).replaceFirstChar { it.lowercase() },
                atMs = d.checkedAtMs, target = NoticeTarget.TODAY, expiresAtMs = leave, precision = NoticePrecision.CLOCK,
            )
        }
    }

    /** "25 min drive" · "1 h 10 min drive". */
    fun driveLabel(driveMin: Int): String = when {
        driveMin < 60 -> "$driveMin min $DRIVE"
        driveMin % 60 == 0 -> "${driveMin / 60} h $DRIVE"
        else -> "${driveMin / 60} h ${driveMin % 60} min $DRIVE"
    }
}
