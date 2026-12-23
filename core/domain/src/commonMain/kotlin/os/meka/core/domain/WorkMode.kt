package os.meka.core.domain

import os.meka.core.sync.FieldValue
import os.meka.core.sync.Replica
import os.meka.core.sync.fv

/**
 * Work mode (build plan M1): work hours from a schedule plus a manual Work switch. While MEKA is in work mode the
 * Fold quietly holds WhatsApp, SMS and missed calls for the after-work summary ([AfterWorkSummaries]).
 *
 * Stored as one `context_mode` entity with the fixed id [ENTITY_ID], so the switch and the schedule sync between the
 * Fold and the Mac. Each of the two fields is written as one encoded value, so a concurrent edit on two devices can
 * never mix half of one schedule with half of another (plain last-writer-wins per field).
 */
object WorkFields {
    /** "days;start;end;on", e.g. "1,2,3,4,5;540;1050;1". Days are ISO (1 = Monday). Minutes are local minutes of day. */
    const val SCHEDULE = "workSchedule"
    /** "ON|OFF;setAtMs;scheduledWhenSet(0|1)", or Null when following the schedule. */
    const val SWITCH = "workSwitch"
    /** The call assistant's one switch (Bool, last writer wins; absent = off). Added 2026-10-07. */
    const val CALL_ASSISTANT = "callAssistant"
    /**
     * Spam protection's switch (spam calls still ring, slice 1, Meka 2026-10-13: "should be on all the time"): Bool,
     * last writer wins; **absent = on**. Only Work mode → Spam protection → Advanced turns it off, with a warning.
     * Added 2026-10-13.
     */
    const val SPAM_PROTECTION = "spamProtection"
    /**
     * "Screen unknown callers all the time" (Meka 2026-10-22, after a scam caller claiming to be the police rang through
     * outside work hours): Bool, last writer wins; **absent = off**. On, with the call assistant on, numbers nobody knows
     * go to the assistant in the evening and at weekends too ([CallScreeningRules], [ScreenUnknownRules]). Added 2026-10-22.
     */
    const val SCREEN_UNKNOWN_ALWAYS = "screenUnknownAlways"
    /**
     * Work-from-home days (V1, requests slice 4: Add on a "Work from home · Thu 15 Oct" card): local epoch days,
     * comma-separated, ascending, past days dropped on each write. Text, last writer wins. Added 2026-10-09.
     */
    const val HOME_DAYS = "workHomeDays"
    /**
     * How long MEKA's server keeps callers' recordings (call assistant polish 8c, "Keep callers' recordings"): days as
     * Int64, one of [VoiceRecordingRules.KEEP_CHOICES] (0 = don't keep). Last writer wins; absent (or an old 30) = 7. Added 2026-10-10.
     */
    const val RECORDING_DAYS = "callRecordingDays"
    /**
     * Obi on calls, slice 1 ([LiveCallRules], Meka approved 2026-11-07): "Live conversation", Bool, last writer wins;
     * **absent = off**. On, with the call assistant on, callers talk to Obi live instead of the script.
     */
    const val CALL_LIVE = "callLive"
    /** Live calls' monthly cap in pounds (Int64, one of [LiveCallRules.CAP_CHOICES]); absent = £20. */
    const val CALL_LIVE_CAP = "callLiveCapGbp"
    /** What callers may be told ([LiveCallRules.Knows], comma-separated); absent = you're busy, call back, first name. */
    const val CALL_KNOWS = "callKnows"
    /** Obi on calls, slice 4: "Offer a callback slot" on live calls, Bool, last writer wins; **absent = on**. */
    const val CALL_SLOTS = "callSlots"
    /** Obi on calls, slice 4: "Booking calls", Bool, last writer wins; **absent = on**. Off, approved cards wait unrung. */
    const val CALL_BOOKING = "callBooking"
    // The door-to-door commute ([CommuteFields], 2026-10-13) is on this entity too: commuteToWorkMin, commuteHomeMin.
}

/** Local wall-clock position in the week: ISO day of week (1 = Monday … 7 = Sunday) and minute of day (0 … 1439). */
data class LocalClock(val isoDayOfWeek: Int, val minuteOfDay: Int) {
    init {
        require(isoDayOfWeek in 1..7) { "day of week must be 1..7" }
        require(minuteOfDay in 0 until MINUTES_PER_DAY) { "minute of day must be 0..1439" }
    }

    /** "09:00" */
    val hhmm: String get() = formatMinute(minuteOfDay)

    companion object {
        const val MINUTES_PER_DAY = 24 * 60
        fun formatMinute(m: Int): String = "${(m / 60).toString().padStart(2, '0')}:${(m % 60).toString().padStart(2, '0')}"
        val DAY_SHORT = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    }
}

/** One weekday's own hours when they differ from the usual ones (Thursday's short day, 09:00–15:30). */
data class DayHours(val startMinute: Int, val endMinute: Int) {
    init {
        require(startMinute in 0 until LocalClock.MINUTES_PER_DAY && endMinute in 0 until LocalClock.MINUTES_PER_DAY) { "minutes must be 0..1439" }
    }

    val crossesMidnight: Boolean get() = endMinute < startMinute

    /** "09:00–15:30" */
    val label: String get() = "${LocalClock.formatMinute(startMinute)}–${LocalClock.formatMinute(endMinute)}"
}

/** One work day in Work mode's hours editor: "Thu" · "09:00–15:30 · own hours". */
data class WorkDayRow(
    val isoDay: Int,
    val dayShort: String,
    val name: String,
    val startMinute: Int,
    val endMinute: Int,
    /** Its hours differ from the usual ones (lit in the accent). */
    val own: Boolean,
    val line: String,
)

/**
 * Work hours. A shift that ends at or before its start crosses midnight (it belongs to the day it starts on).
 * [enabled] = false means only the manual switch puts MEKA in work mode.
 *
 * [startMinute]–[endMinute] are the usual hours; [dayHours] holds the weekdays whose hours differ (Places item 1,
 * Meka 2026-10-09: "short day Thursday 09:00–15:30"). An override only counts for a day in [days].
 */
data class WorkSchedule(
    val days: Set<Int>,
    val startMinute: Int,
    val endMinute: Int,
    val enabled: Boolean = true,
    val dayHours: Map<Int, DayHours> = emptyMap(),
) {
    init {
        require(days.all { it in 1..7 }) { "days are ISO 1..7" }
        require(dayHours.keys.all { it in 1..7 }) { "days are ISO 1..7" }
        require(startMinute in 0 until LocalClock.MINUTES_PER_DAY && endMinute in 0 until LocalClock.MINUTES_PER_DAY) { "minutes must be 0..1439" }
    }

    /** The usual hours (the days without their own). */
    val usual: DayHours get() = DayHours(startMinute, endMinute)

    /** [isoDay]'s hours: its own when it has them, else the usual ones (whether or not it is a work day). */
    fun hoursOn(isoDay: Int): DayHours = dayHours[isoDay]?.takeIf { isoDay in days } ?: usual

    fun startOn(isoDay: Int): Int = hoursOn(isoDay).startMinute
    fun endOn(isoDay: Int): Int = hoursOn(isoDay).endMinute
    fun crossesMidnightOn(isoDay: Int): Boolean = hoursOn(isoDay).crossesMidnight

    /** Whether [isoDay] is a work day with a real shift (start ≠ end). */
    fun worksOn(isoDay: Int): Boolean = enabled && isoDay in days && hoursOn(isoDay).let { it.startMinute != it.endMinute }

    /** The usual hours' night-shift test; per day, [crossesMidnightOn]. */
    val crossesMidnight: Boolean get() = endMinute < startMinute

    /** The overrides that actually differ and fall on a work day. */
    val ownHours: Map<Int, DayHours> get() = dayHours.filter { (d, h) -> d in days && h != usual }

    fun isScheduled(c: LocalClock): Boolean {
        if (!enabled || days.isEmpty()) return false
        val today = c.isoDayOfWeek
        if (worksOn(today)) {
            val h = hoursOn(today)
            if (c.minuteOfDay >= h.startMinute && (h.crossesMidnight || c.minuteOfDay < h.endMinute)) return true
        }
        val yesterday = previousDay(today)
        if (worksOn(yesterday)) {
            val h = hoursOn(yesterday)
            if (h.crossesMidnight && c.minuteOfDay < h.endMinute) return true
        }
        return false
    }

    /** Every minute at which some day's shift starts or ends, ascending. */
    val boundaries: List<Int> get() =
        (listOf(startMinute, endMinute) + ownHours.values.flatMap { listOf(it.startMinute, it.endMinute) }).distinct().sorted()

    /** The next local time at which [isScheduled] flips, up to a week ahead; null when it never changes. */
    fun nextChange(c: LocalClock): LocalClock? {
        val now = isScheduled(c)
        val marks = boundaries
        for (offset in 0..7) {
            val day = (c.isoDayOfWeek - 1 + offset) % 7 + 1
            for (m in marks) {
                if (offset == 0 && m <= c.minuteOfDay) continue
                if (offset == 7 && m > c.minuteOfDay) continue
                val candidate = LocalClock(day, m)
                if (isScheduled(candidate) != now) return candidate
            }
        }
        return null
    }

    /**
     * The week's hours, each day said once (walk-through 2026-12-13 A6, g8a 1: "Mon–Thu · 09:00–17:30 · Thu
     * 09:00–15:30" gave Thursday two sets of hours): the usual hours' days first, then each other set of hours with
     * its days, in the order their first day falls. "Mon–Wed, Fri" + "09:00–17:30", "Thu" + "09:00–15:30".
     */
    val dayGroups: List<Pair<String, String>> get() {
        if (!enabled || days.isEmpty()) return emptyList()
        val own = ownHours
        val groups = days.sorted().groupBy { d -> own[d] ?: usual }
        return groups.entries.sortedWith(compareBy({ it.key != usual }, { it.value.first() }))
            .map { (h, ds) -> describeDays(ds.toSet()) to h.label }
    }

    /** "Mon–Fri · 09:00–17:30"; with a short day "Mon–Wed, Fri · 09:00–17:30 · Thu 09:00–15:30"; "No set hours" when disabled. */
    val summary: String get() {
        val groups = dayGroups
        if (groups.isEmpty()) return "No set hours"
        // The first group's days and hours are split by "·" as before; each later group reads "Thu 09:00–15:30".
        return "${groups[0].first} · ${groups[0].second}" + groups.drop(1).joinToString("") { (d, h) -> " · $d $h" }
    }

    /** One line for MEKA's AI and plain text: "Mon–Wed, Fri 09:00–17:30, Thu 09:00–15:30"; "" when there are no set hours. */
    val plainLine: String get() = dayGroups.joinToString(", ") { (d, h) -> "$d $h" }

    /**
     * "days;start;end;on" with no days of their own (as before 2026-10-09); "days;start;end;on;4=540-930,…" with them.
     * A schedule that matches the old default is written with an empty fifth part, so it reads back as chosen rather
     * than as the never-set default ([WorkMode.schedule] treats the bare old default as unset).
     */
    fun encode(): String {
        val base = "${days.sorted().joinToString(",")};$startMinute;$endMinute;${if (enabled) 1 else 0}"
        // Every day's own hours are kept, a day off's too, so turning that day back on brings them back.
        val own = dayHours.filterValues { it != usual }.entries.sortedBy { it.key }.joinToString(",") { (d, h) -> "$d=${h.startMinute}-${h.endMinute}" }
        return if (own.isEmpty() && base != LEGACY_DEFAULT) base else "$base;$own"
    }

    /** Work mode's per-day editor: one row per work day, Monday first. */
    val weekRows: List<WorkDayRow> get() = days.sorted().map { d ->
        val h = hoursOn(d)
        val own = d in ownHours
        WorkDayRow(d, LocalClock.DAY_SHORT[d - 1], DAY_NAMES[d - 1], h.startMinute, h.endMinute, own,
            if (own) "${h.label} · own hours" else "${h.label} · usual")
    }

    /** The same hours with [isoDay] on its own [hours]; the usual hours (or null) drop the day's own. */
    fun withDayHours(isoDay: Int, hours: DayHours?): WorkSchedule {
        require(isoDay in 1..7) { "days are ISO 1..7" }
        val next = if (hours == null || hours == usual) dayHours - isoDay else dayHours + (isoDay to hours)
        return copy(dayHours = next)
    }

    companion object {
        /** Until Meka sets his own hours: weekdays 09:00–17:30, Thursday 09:00–15:30 (Meka, 2026-10-09 12:54). */
        val DEFAULT = WorkSchedule(setOf(1, 2, 3, 4, 5), 9 * 60, 17 * 60 + 30, true, mapOf(4 to DayHours(9 * 60, 15 * 60 + 30)))

        val DAY_NAMES = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

        /** Weekdays 09:00–17:30, every day alike (the default before per-day hours). */
        val WEEKDAYS = WorkSchedule(setOf(1, 2, 3, 4, 5), 9 * 60, 17 * 60 + 30, true)

        /** The default as stored before per-day hours: read as never set, so it becomes [DEFAULT]. */
        const val LEGACY_DEFAULT = "1,2,3,4,5;540;1050;1"

        fun decode(s: String?): WorkSchedule? {
            val parts = s?.split(';') ?: return null
            if (parts.size != 4 && parts.size != 5) return null
            return try {
                val days = if (parts[0].isBlank()) emptySet() else parts[0].split(',').map { it.trim().toInt() }.toSet()
                val own = if (parts.size == 5 && parts[4].isNotBlank()) {
                    parts[4].split(',').associate { entry ->
                        val (d, range) = entry.split('=').also { require(it.size == 2) { "day=start-end" } }
                        val (a, b) = range.split('-').also { require(it.size == 2) { "start-end" } }
                        d.trim().toInt() to DayHours(a.trim().toInt(), b.trim().toInt())
                    }
                } else emptyMap()
                WorkSchedule(days, parts[1].toInt(), parts[2].toInt(), parts[3] == "1", own)
            } catch (e: IllegalArgumentException) { // NumberFormatException is one; so is a failed require
                null
            }
        }

        fun previousDay(isoDay: Int): Int = if (isoDay == 1) 7 else isoDay - 1

        /** "Mon–Fri", "Mon, Wed, Fri", "Every day". Runs of three or more consecutive days collapse to a range. */
        fun describeDays(days: Set<Int>): String {
            if (days.size == 7) return "Every day"
            val sorted = days.sorted()
            val runs = mutableListOf<MutableList<Int>>()
            for (d in sorted) if (runs.isNotEmpty() && runs.last().last() == d - 1) runs.last() += d else runs += mutableListOf(d)
            return runs.joinToString(", ") { r ->
                if (r.size >= 3) "${LocalClock.DAY_SHORT[r.first() - 1]}–${LocalClock.DAY_SHORT[r.last() - 1]}"
                else r.joinToString(", ") { LocalClock.DAY_SHORT[it - 1] }
            }
        }
    }
}

/**
 * A manual override. It lasts until the schedule next changes (so "Work on" pressed before a shift simply runs into
 * the shift, and "Work off" on a sick day lasts until the shift would have ended), and never longer than [MAX_MS].
 */
data class WorkSwitch(val on: Boolean, val setAtMs: Long, val scheduledWhenSet: Boolean) {
    fun isActive(scheduledNow: Boolean, nowMs: Long): Boolean =
        scheduledNow == scheduledWhenSet && nowMs >= setAtMs - SKEW_MS && nowMs - setAtMs < MAX_MS

    fun encode(): String = "${if (on) "ON" else "OFF"};$setAtMs;${if (scheduledWhenSet) 1 else 0}"

    companion object {
        const val MAX_MS = 16 * 60 * 60_000L
        /** Another device's clock may be a little ahead. */
        const val SKEW_MS = 5 * 60_000L

        fun decode(s: String?): WorkSwitch? {
            val p = s?.split(';') ?: return null
            if (p.size != 3 || (p[0] != "ON" && p[0] != "OFF")) return null
            val at = p[1].toLongOrNull() ?: return null
            return WorkSwitch(p[0] == "ON", at, p[2] == "1")
        }
    }
}

enum class WorkSource { SCHEDULE, MANUAL }

/** What the apps show: whether MEKA is in work mode, why, and until when. */
data class WorkModeState(
    val atWork: Boolean,
    val source: WorkSource,
    val schedule: WorkSchedule,
    /** When work mode next turns off (at work) or on (off work), from the schedule; null if it never will. */
    val until: LocalClock?,
    /** "At work until 17:30" · "Off work · next shift tomorrow 09:00" · "Off work · Christmas Day · next shift Mon 09:00". */
    val line: String,
    /** Today's bank holiday when it falls on a work day ("Christmas Day"): work mode stays off. */
    val holiday: String? = null,
    /** The call assistant's switch ([CallScreeningRules]): screen calls during work. Off until Meka turns it on. */
    val callAssistant: Boolean = false,
    /** Spam protection ([SpamProtectionRules]): on unless turned off in Advanced; independent of the call assistant. */
    val spamProtection: Boolean = true,
    /** "Screen unknown callers all the time" ([ScreenUnknownRules]): on unless Meka turns it off (the synced value; #46). */
    val screenUnknownAlways: Boolean = false,
    /** How long callers' recordings are kept ([VoiceRecordingRules.keepDays]): 7 or 0 (don't keep). */
    val recordingDays: Int = VoiceRecordingRules.DEFAULT_KEEP_DAYS,
    /** Obi on calls ([LiveCallRules]): "Live conversation", off until Meka turns it on. */
    val callLive: Boolean = false,
    /** Live calls' monthly cap in pounds ([LiveCallRules.capGbp]). */
    val callLiveCapGbp: Int = LiveCallRules.DEFAULT_CAP_GBP,
    /** This month's spend on live calls as the server last wrote it; null before the first one this month. */
    val callLiveMeter: LiveCallRules.Meter? = null,
    /** What callers may be told ([LiveCallRules.knows]). */
    val callKnows: Set<LiveCallRules.Knows> = LiveCallRules.DEFAULT_KNOWS,
    /** "Offer a callback slot" ([CallsSettingsRules]): on unless turned off. */
    val callSlots: Boolean = true,
    /** "Booking calls" ([CallsSettingsRules]): on unless turned off. */
    val callBooking: Boolean = true,
    /** The assistant is paused for want of credit ([CallCreditRules]): calls ring as usual, the Work screen says why. */
    val callAssistantPaused: Boolean = false,
    /** The door-to-door commute each way ([CommuteRules]): counted on office days only. */
    val commute: CommuteSetting = CommuteSetting.DEFAULT,
    /** Work mode's "Just one day" rows ([CommuteRules.dayRows]): the coming week's office days and their times. */
    val commuteDays: List<CommuteDayRow> = emptyList(),
) {
    /** The switch overrides the schedule: offer "Back to schedule". */
    val switchedManually: Boolean get() = source == WorkSource.MANUAL
}

object WorkModeRules {
    /**
     * [epochDay] is today's local date. With it, a shift that starts on a bank holiday in [holidays] doesn't count
     * (a night shift belongs to the day it starts on), and "next shift" skips holidays. Without it, only the weekly
     * schedule counts.
     */
    fun state(
        schedule: WorkSchedule, switch: WorkSwitch?, clock: LocalClock, nowMs: Long,
        epochDay: Long? = null, holidays: HolidayCalendar = HolidayCalendar.NONE,
    ): WorkModeState {
        if (epochDay == null) return weeklyState(schedule, switch, clock, nowMs)
        val minute = clock.minuteOfDay
        val scheduled = scheduledOn(schedule, holidays, epochDay, minute)
        val active = switch?.takeIf { it.isActive(scheduled, nowMs) }
        val atWork = active?.on ?: scheduled
        val change = datedChange(schedule, holidays, epochDay, minute, atWork)
        val whenText = change?.let { (d, m) -> describeDated(d, m, epochDay, minute) }
        val holiday = holidays.title(epochDay)?.takeIf { !atWork && schedule.worksOn(clock.isoDayOfWeek) }
        val line = when {
            atWork && whenText != null -> "At work until $whenText"
            atWork -> "At work"
            else -> listOfNotNull("Off work", holiday, whenText?.let { "next shift $it" }).joinToString(" · ")
        }
        val until = change?.let { (d, m) -> LocalClock(CivilDate.isoDayOfWeek(d), m) }
        return WorkModeState(atWork, if (active != null) WorkSource.MANUAL else WorkSource.SCHEDULE, schedule, until, line, holiday)
    }

    /** Whether the schedule has MEKA at work at [minute] on [epochDay], bank holidays off. */
    fun scheduledOn(schedule: WorkSchedule, holidays: HolidayCalendar, epochDay: Long, minute: Int): Boolean {
        val iso = CivilDate.isoDayOfWeek(epochDay)
        if (!schedule.isScheduled(LocalClock(iso, minute))) return false
        // Inside today's own shift, it is today's; otherwise it is last night's shift running on.
        val todays = schedule.worksOn(iso) && minute >= schedule.startOn(iso) &&
            (schedule.crossesMidnightOn(iso) || minute < schedule.endOn(iso))
        val shiftDay = if (todays) epochDay else epochDay - 1
        return !holidays.isHoliday(shiftDay)
    }

    /** A work day: the schedule has a shift starting that day and it isn't a bank holiday. */
    fun isWorkDay(schedule: WorkSchedule, holidays: HolidayCalendar, epochDay: Long): Boolean =
        schedule.worksOn(CivilDate.isoDayOfWeek(epochDay)) && !holidays.isHoliday(epochDay)

    /** The next (day, minute) at which [scheduledOn] differs from [atWork], up to five weeks ahead (a run of holidays). */
    private fun datedChange(schedule: WorkSchedule, holidays: HolidayCalendar, day: Long, minute: Int, atWork: Boolean): Pair<Long, Int>? {
        if (!schedule.enabled || (1..7).none { schedule.worksOn(it) }) return null
        val boundaries = schedule.boundaries
        for (offset in 0..35) {
            val d = day + offset
            for (m in boundaries) {
                if (offset == 0 && m <= minute) continue
                if (scheduledOn(schedule, holidays, d, m) != atWork) return d to m
            }
        }
        return null
    }

    /** "17:30" today, "tomorrow 09:00", "Mon 09:00" within the week, else "Mon 4 Jan 09:00". */
    fun describeDated(day: Long, minute: Int, today: Long, nowMinute: Int): String {
        val hhmm = LocalClock.formatMinute(minute)
        return when (val ahead = day - today) {
            0L -> if (minute > nowMinute) hhmm else "${LocalClock.DAY_SHORT[CivilDate.isoDayOfWeek(day) - 1]} $hhmm"
            1L -> "tomorrow $hhmm"
            in 2L..6L -> "${LocalClock.DAY_SHORT[CivilDate.isoDayOfWeek(day) - 1]} $hhmm"
            else -> "${CivilDate.shortLabel(day)} $hhmm"
        }
    }

    private fun weeklyState(schedule: WorkSchedule, switch: WorkSwitch?, clock: LocalClock, nowMs: Long): WorkModeState {
        val scheduled = schedule.isScheduled(clock)
        val active = switch?.takeIf { it.isActive(scheduled, nowMs) }
        val atWork = active?.on ?: scheduled
        val until = effectiveChange(schedule, clock, atWork)
        val whenText = until?.let { describe(it, clock) }
        val line = when {
            atWork && whenText != null -> "At work until $whenText"
            atWork -> "At work"
            whenText != null -> "Off work · next shift $whenText"
            else -> "Off work"
        }
        return WorkModeState(atWork, if (active != null) WorkSource.MANUAL else WorkSource.SCHEDULE, schedule, until, line)
    }

    /**
     * The next time the effective state differs from [atWork]. An active switch expires at the schedule's next change,
     * after which the schedule decides, so this walks schedule changes until the state actually flips.
     */
    private fun effectiveChange(schedule: WorkSchedule, from: LocalClock, atWork: Boolean): LocalClock? {
        var c = from
        repeat(3) {
            val next = schedule.nextChange(c) ?: return null
            if (schedule.isScheduled(next) != atWork) return next
            c = next
        }
        return null
    }

    /** "17:30" today, "tomorrow 09:00", else "Mon 09:00". */
    fun describe(at: LocalClock, now: LocalClock): String = when (at.isoDayOfWeek) {
        now.isoDayOfWeek -> if (at.minuteOfDay > now.minuteOfDay) at.hhmm else "${LocalClock.DAY_SHORT[at.isoDayOfWeek - 1]} ${at.hhmm}"
        now.isoDayOfWeek % 7 + 1 -> "tomorrow ${at.hhmm}"
        else -> "${LocalClock.DAY_SHORT[at.isoDayOfWeek - 1]} ${at.hhmm}"
    }
}

/** One stretch of work on a day, clipped to that day: "09:00–17:30". */
data class WorkBlock(
    val startMs: Long,
    val endMs: Long,
    val startMinute: Int,
    val endMinute: Int,
    /** "Work", or "Work from home" on a home day ([WorkHours.homeDays]). */
    val title: String = WorkHours.TITLE,
) {
    /** "09:00–17:30" (the shift's own times, even when a night shift is clipped at midnight). */
    val label: String get() = "${LocalClock.formatMinute(startMinute)}–${LocalClock.formatMinute(endMinute)}"
}

/**
 * Work hours as Today and the Calendar tab show them (Fold review 2026-10-08: Today said "10 h free" and Calendar
 * "Nothing planned" on a work day). Non-AI, pure, unit-tested.
 *
 * - A work day is one the schedule has a shift starting on, bank holidays excluded ([WorkModeRules.isWorkDay]).
 * - [offDay] is the day a manual "Work off" is in force during the shift (a sick day): that day's block goes.
 * - A night shift shows on the day it starts (until midnight) and its tail on the next morning.
 * - Work isn't an event: Today shows it as a quiet block and counts free time outside it; the Calendar tab says
 *   "Work 09:00–17:30" on each work day.
 */
data class WorkHours(
    val schedule: WorkSchedule,
    val holidays: HolidayCalendar = HolidayCalendar.NONE,
    val offDay: Long? = null,
    /** Days Meka works from home (Add on a request card): the work band reads "Work from home". */
    val homeDays: Set<Long> = emptySet(),
    /**
     * Booked annual leave ([Leave], V1): days off like a bank holiday — no work band, not an office day — while
     * [holidays] stays the bank holidays alone (the school's days still follow those).
     */
    val leaveDays: Set<Long> = emptySet(),
    /** The door-to-door commute ([CommuteRules.toWorkOn]): only counted on an office day. */
    val commute: CommuteSetting = CommuteSetting.DEFAULT,
    /**
     * Travel mode completeness (2026-10-18): the days he's away on a trip ([TripRules.awayDays]), each with the trip's
     * name. A work day while away is never an office day (no commute, trains or leave-by); its band reads [AWAY_TITLE].
     */
    val away: Map<Long, String> = emptyMap(),
) {
    fun isWorkDay(epochDay: Long): Boolean =
        epochDay != offDay && epochDay !in leaveDays && WorkModeRules.isWorkDay(schedule, holidays, epochDay)

    /** An office day: a work day that isn't from home and isn't on a trip (the commute, the trains, who's with the boys). */
    fun atOffice(epochDay: Long): Boolean = isWorkDay(epochDay) && epochDay !in homeDays && epochDay !in away

    /** "Work while away" on a trip day, "Work from home" on a home day, else "Work". */
    fun title(epochDay: Long): String = when (epochDay) {
        in away -> AWAY_TITLE
        in homeDays -> HOME_TITLE
        else -> TITLE
    }

    /** "Work 09:00–17:30" (or "Work from home 09:00–17:30") on a work day; null otherwise. */
    fun line(epochDay: Long): String? =
        if (isWorkDay(epochDay)) "${title(epochDay)} ${hoursOn(epochDay).label}" else null

    /** [epochDay]'s hours (its weekday's own, else the usual ones). */
    fun hoursOn(epochDay: Long): DayHours = schedule.hoursOn(CivilDate.isoDayOfWeek(epochDay))

    /** The work on [epochDay] (its window from [calendar]), in time order: at most a night shift's tail and a shift. */
    fun blocks(epochDay: Long, calendar: LocalCalendar): List<WorkBlock> = buildList {
        val dayStart = calendar.toEpochMs(epochDay, 0)
        val dayEnd = calendar.toEpochMs(epochDay + 1, 0)
        val last = hoursOn(epochDay - 1)
        if (last.crossesMidnight && last.endMinute > 0 && isWorkDay(epochDay - 1)) {
            add(WorkBlock(dayStart, calendar.toEpochMs(epochDay, last.endMinute), last.startMinute, last.endMinute, title(epochDay - 1)))
        }
        if (isWorkDay(epochDay)) {
            val h = hoursOn(epochDay)
            val end = if (h.crossesMidnight) dayEnd else calendar.toEpochMs(epochDay, h.endMinute)
            add(WorkBlock(calendar.toEpochMs(epochDay, h.startMinute), end, h.startMinute, h.endMinute, title(epochDay)))
        }
    }

    companion object {
        const val TITLE = "Work"
        const val HOME_TITLE = "Work from home"
        const val AWAY_TITLE = "Work while away"

        /**
         * From the work-mode state: an active manual "Work off" during today's shift takes today's block away;
         * [homeDays] read "Work from home".
         */
        fun of(
            state: WorkModeState, holidays: HolidayCalendar, todayEpochDay: Long, homeDays: Set<Long> = emptySet(),
            leaveDays: Set<Long> = emptySet(), away: Map<Long, String> = emptyMap(),
        ): WorkHours = WorkHours(
            state.schedule, holidays, offDay = todayEpochDay.takeIf { state.switchedManually && !state.atWork },
            homeDays = homeDays, leaveDays = leaveDays, commute = state.commute, away = away,
        )

        /** [WorkFields.HOME_DAYS] read: unreadable entries skipped. */
        fun decodeHomeDays(s: String?): Set<Long> =
            s?.split(',')?.mapNotNull { it.trim().toLongOrNull() }?.toSet().orEmpty()

        fun encodeHomeDays(days: Set<Long>): String = days.sorted().joinToString(",")
    }
}

/** Reads and writes the synced work-mode entity. */
class WorkMode(
    private val replica: Replica,
    /** The mirrored bank holidays ([BankHolidayStore]); none until the server has sent them. */
    private val holidays: () -> HolidayCalendar = { HolidayCalendar.NONE },
    /** Booked annual leave ([Leave.days]): days off for work mode, like a bank holiday ("Off work · Annual leave"). */
    private val leave: () -> Set<Long> = { emptySet() },
    /** The days away on a trip ([TripRules.awayDays]): never office days. */
    private val away: () -> Map<Long, String> = { emptyMap() },
    private val nowMs: () -> Long,
) {
    /** The bank holidays with booked leave laid over, for deciding whether Meka is at work. */
    private fun workHolidays(): HolidayCalendar = LeaveRules.withLeave(holidays(), leaveDays())

    /** Booked annual leave days. */
    fun leaveDays(): Set<Long> = leave()

    /** The stored schedule; the default when never set (or stored as the old default, before per-day hours). */
    fun schedule(): WorkSchedule {
        val stored = replica.entity(EntityTypes.CONTEXT_MODE, ENTITY_ID)?.get(WorkFields.SCHEDULE)?.textOrNull
        if (stored == WorkSchedule.LEGACY_DEFAULT) return WorkSchedule.DEFAULT
        return WorkSchedule.decode(stored) ?: WorkSchedule.DEFAULT
    }

    fun currentSwitch(): WorkSwitch? = WorkSwitch.decode(replica.entity(EntityTypes.CONTEXT_MODE, ENTITY_ID)?.get(WorkFields.SWITCH)?.textOrNull)

    /** [epochDay] is today's local date; with it, bank holidays are days off. */
    fun state(clock: LocalClock, epochDay: Long? = null): WorkModeState {
        val base = WorkModeRules.state(schedule(), currentSwitch(), clock, nowMs(), epochDay, workHolidays())
            .copy(callAssistant = callAssistant(), spamProtection = spamProtection(), screenUnknownAlways = screenUnknownAlways(), recordingDays = recordingDays(), commute = commute(),
                callLive = callLive(), callLiveCapGbp = callLiveCapGbp(), callLiveMeter = callLiveMeter(),
                callKnows = callKnows(), callSlots = callSlots(), callBooking = callBooking())
        if (epochDay == null) return base
        val hours = WorkHours.of(base, holidays(), epochDay, homeDays(epochDay), leaveDays(), away())
        return base.copy(commuteDays = CommuteRules.dayRows(hours, epochDay))
    }

    /** Work hours for Today and the Calendar tab, with today's manual "Work off" (a sick day) taken into account. */
    fun hours(clock: LocalClock, epochDay: Long): WorkHours =
        WorkHours.of(state(clock, epochDay), holidays(), epochDay, homeDays(epochDay), leaveDays(), away())

    private fun storedHomeDays(): Set<Long> =
        WorkHours.decodeHomeDays(replica.entity(EntityTypes.CONTEXT_MODE, ENTITY_ID)?.get(WorkFields.HOME_DAYS)?.textOrNull)

    /** Work-from-home days (synced, last writer wins) from [today] on (all of them when null). */
    fun homeDays(today: Long? = null): Set<Long> = storedHomeDays().filter { today == null || it >= today }.toSet()

    /**
     * Marks [epochDay] as a work-from-home day ([on]) or a usual one; days before [today] are dropped as it writes.
     * Returns whether anything changed.
     */
    fun setHomeDay(epochDay: Long, on: Boolean, today: Long): Boolean {
        val stored = storedHomeDays()
        val kept = stored.filter { it >= today }.toSet()
        val next = if (on) kept + epochDay else kept - epochDay
        if (next == stored) return false
        replica.commitLocal(EntityTypes.CONTEXT_MODE, ENTITY_ID, mapOf(WorkFields.HOME_DAYS to WorkHours.encodeHomeDays(next).fv()))
        return (epochDay in stored) != on
    }

    fun callAssistant(): Boolean = replica.entity(EntityTypes.CONTEXT_MODE, ENTITY_ID)?.get(WorkFields.CALL_ASSISTANT)?.boolOrNull == true

    /** The call assistant's one switch, synced (either app can turn it off). */
    fun setCallAssistant(on: Boolean) {
        if (callAssistant() == on && replica.entity(EntityTypes.CONTEXT_MODE, ENTITY_ID)?.get(WorkFields.CALL_ASSISTANT) != null) return
        replica.commitLocal(EntityTypes.CONTEXT_MODE, ENTITY_ID, mapOf(WorkFields.CALL_ASSISTANT to on.fv()))
    }

    /** Spam protection's switch (synced); absent reads as on. */
    fun spamProtection(): Boolean = replica.entity(EntityTypes.CONTEXT_MODE, ENTITY_ID)?.get(WorkFields.SPAM_PROTECTION)?.boolOrNull != false

    /** Turns spam protection on or off (Advanced only), synced; false when nothing changed. */
    fun setSpamProtection(on: Boolean): Boolean {
        if (spamProtection() == on) return false
        replica.commitLocal(EntityTypes.CONTEXT_MODE, ENTITY_ID, mapOf(WorkFields.SPAM_PROTECTION to on.fv()))
        return true
    }

    /**
     * "Screen unknown callers all the time" (synced); absent reads as on (Meka 2026-11-11, Needs Meka #46: "Yes"), so it
     * is on for him on every device until he turns it off, and an explicit off stays off.
     */
    fun screenUnknownAlways(): Boolean =
        replica.entity(EntityTypes.CONTEXT_MODE, ENTITY_ID)?.get(WorkFields.SCREEN_UNKNOWN_ALWAYS)?.boolOrNull != false

    /** Turns "Screen unknown callers all the time" on or off, synced; false when nothing changed. */
    fun setScreenUnknownAlways(on: Boolean): Boolean {
        if (screenUnknownAlways() == on) return false
        replica.commitLocal(EntityTypes.CONTEXT_MODE, ENTITY_ID, mapOf(WorkFields.SCREEN_UNKNOWN_ALWAYS to on.fv()))
        return true
    }

    /** How long callers' recordings are kept, in days (synced; [VoiceRecordingRules.keepDays]). */
    fun recordingDays(): Int =
        VoiceRecordingRules.keepDays(replica.entity(EntityTypes.CONTEXT_MODE, ENTITY_ID)?.get(WorkFields.RECORDING_DAYS)?.longOrNull)

    /** "Live conversation" on calls ([LiveCallRules]), synced; absent reads as off. */
    fun callLive(): Boolean = replica.entity(EntityTypes.CONTEXT_MODE, ENTITY_ID)?.get(WorkFields.CALL_LIVE)?.boolOrNull == true

    /** Turns "Live conversation" on or off, synced; false when nothing changed. */
    fun setCallLive(on: Boolean): Boolean {
        if (callLive() == on) return false
        replica.commitLocal(EntityTypes.CONTEXT_MODE, ENTITY_ID, mapOf(WorkFields.CALL_LIVE to on.fv()))
        return true
    }

    /** Live calls' monthly cap in pounds (synced; [LiveCallRules.capGbp]). */
    fun callLiveCapGbp(): Int = LiveCallRules.capGbp(replica.entity(EntityTypes.CONTEXT_MODE, ENTITY_ID)?.get(WorkFields.CALL_LIVE_CAP)?.longOrNull)

    /** Sets the monthly cap (one of [LiveCallRules.CAP_CHOICES]), synced; false for another amount or no change. */
    fun setCallLiveCapGbp(gbp: Int): Boolean {
        if (gbp !in LiveCallRules.CAP_CHOICES) return false
        val stored = replica.entity(EntityTypes.CONTEXT_MODE, ENTITY_ID)?.get(WorkFields.CALL_LIVE_CAP)
        if (stored != null && callLiveCapGbp() == gbp) return false
        replica.commitLocal(EntityTypes.CONTEXT_MODE, ENTITY_ID, mapOf(WorkFields.CALL_LIVE_CAP to gbp.toLong().fv()))
        return true
    }

    /** What callers may be told ([LiveCallRules.knows]); absent reads as the defaults. */
    fun callKnows(): Set<LiveCallRules.Knows> =
        LiveCallRules.knows(replica.entity(EntityTypes.CONTEXT_MODE, ENTITY_ID)?.get(WorkFields.CALL_KNOWS)?.textOrNull)

    /** Writes what callers may be told, synced as one value; false when nothing changed. */
    fun setCallKnows(knows: Set<LiveCallRules.Knows>): Boolean {
        val stored = replica.entity(EntityTypes.CONTEXT_MODE, ENTITY_ID)?.get(WorkFields.CALL_KNOWS)?.textOrNull
        val next = LiveCallRules.encodeKnows(knows)
        if (stored == next || (stored == null && knows == LiveCallRules.DEFAULT_KNOWS)) return false
        replica.commitLocal(EntityTypes.CONTEXT_MODE, ENTITY_ID, mapOf(WorkFields.CALL_KNOWS to next.fv()))
        return true
    }

    /** "Offer a callback slot", synced; absent reads as on. */
    fun callSlots(): Boolean = replica.entity(EntityTypes.CONTEXT_MODE, ENTITY_ID)?.get(WorkFields.CALL_SLOTS)?.boolOrNull != false

    fun setCallSlots(on: Boolean): Boolean {
        if (callSlots() == on) return false
        replica.commitLocal(EntityTypes.CONTEXT_MODE, ENTITY_ID, mapOf(WorkFields.CALL_SLOTS to on.fv()))
        return true
    }

    /** "Booking calls", synced; absent reads as on. */
    fun callBooking(): Boolean = replica.entity(EntityTypes.CONTEXT_MODE, ENTITY_ID)?.get(WorkFields.CALL_BOOKING)?.boolOrNull != false

    fun setCallBooking(on: Boolean): Boolean {
        if (callBooking() == on) return false
        replica.commitLocal(EntityTypes.CONTEXT_MODE, ENTITY_ID, mapOf(WorkFields.CALL_BOOKING to on.fv()))
        return true
    }

    /** This month's live-call spend as the server wrote it ([LiveCallRules.METER_ID]); null before the first call this month. */
    fun callLiveMeter(): LiveCallRules.Meter? {
        val e = replica.entity(EntityTypes.CONTEXT_MODE, LiveCallRules.METER_ID) ?: return null
        return LiveCallRules.meter(e[LiveCallRules.METER_MONTH]?.textOrNull, e[LiveCallRules.METER_PENCE]?.longOrNull, e[LiveCallRules.METER_CALLS]?.longOrNull, LiveCallRules.month(nowMs()))
    }

    /** "Keep callers' recordings": one of [VoiceRecordingRules.KEEP_CHOICES]. Returns whether anything changed. */
    fun setRecordingDays(days: Int): Boolean {
        require(days in VoiceRecordingRules.KEEP_CHOICES) { "keep 7 days, or 0 for don't keep" }
        val stored = replica.entity(EntityTypes.CONTEXT_MODE, ENTITY_ID)?.get(WorkFields.RECORDING_DAYS)
        if (stored != null && recordingDays() == days) return false
        replica.commitLocal(EntityTypes.CONTEXT_MODE, ENTITY_ID, mapOf(WorkFields.RECORDING_DAYS to days.toLong().fv()))
        return true
    }

    /** The door-to-door commute each way (synced; the default until either app sets it). */
    fun commute(): CommuteSetting = CommuteRules.read(replica.entity(EntityTypes.CONTEXT_MODE, ENTITY_ID)?.fields)

    /** Sets both directions; false (nothing written) for a time outside 10 min–4 h in fives, or no change. */
    fun setCommute(toWorkMin: Int, homeMin: Int): Boolean {
        if (!CommuteRules.valid(toWorkMin) || !CommuteRules.valid(homeMin)) return false
        val now = commute()
        if (now.chosen && now.toWorkMin == toWorkMin && now.homeMin == homeMin) return false
        replica.commitLocal(
            EntityTypes.CONTEXT_MODE, ENTITY_ID,
            mapOf(CommuteFields.TO_WORK to toWorkMin.toLong().fv(), CommuteFields.HOME to homeMin.toLong().fv()),
        )
        return true
    }

    /**
     * Slice 6: [epochDay]'s own commute times ("Just one day"); null (or the usual times) puts the day back to the
     * usual ones. Days before [today] are dropped as it writes. False for a time outside 10 min–4 h in fives, a day
     * before [today], or no change.
     */
    fun setCommuteDay(epochDay: Long, toWorkMin: Int?, homeMin: Int?, today: Long): Boolean {
        if (epochDay < today) return false
        if (toWorkMin != null && !CommuteRules.valid(toWorkMin)) return false
        if (homeMin != null && !CommuteRules.valid(homeMin)) return false
        val now = commute()
        val next = CommuteRules.withDay(now.days, now, epochDay, toWorkMin, homeMin, today)
        val changed = now.dayOn(epochDay) != next.firstOrNull { it.epochDay == epochDay }
        if (next == now.days) return false
        replica.commitLocal(EntityTypes.CONTEXT_MODE, ENTITY_ID, mapOf(CommuteFields.DAYS to CommuteRules.encodeDays(next).fv()))
        return changed
    }

    fun setSchedule(s: WorkSchedule) {
        val stored = replica.entity(EntityTypes.CONTEXT_MODE, ENTITY_ID)?.get(WorkFields.SCHEDULE)?.textOrNull
        if (stored != null && stored == s.encode()) return
        replica.commitLocal(EntityTypes.CONTEXT_MODE, ENTITY_ID, mapOf(WorkFields.SCHEDULE to s.encode().fv()))
    }

    /** The Work switch. Choosing what the schedule already says just returns to the schedule. */
    fun setSwitch(on: Boolean, clock: LocalClock, epochDay: Long? = null) {
        val scheduled = if (epochDay == null) schedule().isScheduled(clock)
        else WorkModeRules.scheduledOn(schedule(), workHolidays(), epochDay, clock.minuteOfDay)
        if (on == scheduled) { backToSchedule(); return }
        replica.commitLocal(
            EntityTypes.CONTEXT_MODE, ENTITY_ID,
            mapOf(WorkFields.SWITCH to WorkSwitch(on, nowMs(), scheduled).encode().fv()),
        )
    }

    fun backToSchedule() {
        if (replica.entity(EntityTypes.CONTEXT_MODE, ENTITY_ID)?.get(WorkFields.SWITCH) is FieldValue.Text) {
            replica.commitLocal(EntityTypes.CONTEXT_MODE, ENTITY_ID, mapOf(WorkFields.SWITCH to FieldValue.Null))
        }
    }

    companion object {
        const val ENTITY_ID = "work"
    }
}

/**
 * Walk-through 2026-12-01 A16: Work mode had several gold things at once: the filled Stop work now, five gold day
 * circles, gold − and + on every time, a gold "own hours" line and chevron on each day, the gold "Using these hours"
 * link, Back to my hours, Same as usual, and a second filled gold Let Navilife screen calls. Now the page's one gold
 * action is the switch ([START] or [STOP]); every other action keeps its tap but is drawn in the page's ink, the work
 * days are picked in ink (filled in the text colour, not gold) and Let Navilife screen calls is outlined in gold.
 */
object WorkPageGold {
    const val START = "Start work now"
    const val STOP = "Stop work now"
    const val BACK = "Back to my hours"
    const val SAME_AS_USUAL = "Same as usual"
    const val SCREEN_CALLS = "Let Navilife screen calls"
    const val HOURS_ON = "Using these hours · tap to use the switch only"
    const val HOURS_OFF = "Switch only · tap to use these hours"

    /** The switch's label for [atWork]. */
    fun switchLabel(atWork: Boolean): String = if (atWork) STOP else START

    /** Whether the action labelled [label] is the page's one filled gold button. */
    fun gold(label: String): Boolean = label == START || label == STOP

    /** Whether [label] is outlined (an offer that waits on a setup step), not filled; the outline is the hairline ([OUTLINE_IS_GOLD]). */
    fun outlined(label: String): Boolean = label == SCREEN_CALLS

    // A16's rest (Work mode's lower sections): every link below the hours is in the page's ink too, and a lit
    // person pill ("Straight away", "Handle for me") or a changed day's commute line is filled or written in ink.
    const val UNBLOCK = "Unblock"
    const val SPAM_ON = "Turn spam protection on"
    const val KEEP_ON = "Keep it on"
    const val WHATSAPP_SETTINGS = "WhatsApp settings"
    const val OPEN_WHATSAPP = "Open WhatsApp's notification settings"
    const val KEEP_FROM_AI = "Keep someone else from the AI"
    const val OPEN_DISCORD = "Open Discord's notification settings"
    const val PICK_ANOTHER = "Pick another entry"
    const val REMOVE = "Remove"

    // Walk-through 2026-12-06 A15 (g8 1): four gold things on the page, the filled switch plus "+ Block a number" and
    // Family's and Always notify's "+ Add from contacts" in gold. The page's add rows (those two, "+ Add a group chat"
    // and WhatsApp calls' message row) read in the strong ink; Close is in ink; an outlined offer (Let Navilife screen
    // calls, Allow notification access, Allow urgent alerts) is outlined in the hairline with words in ink.
    /** Whether Work mode's add rows read gold (never: the switch is the one gold). */
    const val ADD_ROW_IS_GOLD = false
    /** Whether Work mode's Close reads gold. */
    const val CLOSE_IS_GOLD = false
    /** Whether an [outlined] offer's border and words are gold. */
    const val OUTLINE_IS_GOLD = false

    // Walk-through 2026-12-06 A15 (g8 4): the hours editor (the day pills, Usual start and end, EACH DAY and the hours
    // line) was always open on the page. It now folds under one card row saying the hours, opened in place by a tap.
    /** Whether the hours editor is open when the page opens (never: nothing is open until tapped). */
    const val HOURS_EDITOR_STARTS_OPEN = false
    /**
     * Found and fixing, week 9, A11 (g13 10): opened, the editor's day pills, Usual start and end, EACH DAY's rows and
     * the hours line stood bare on the page under the card row, and each day's › sat at the page's edge, 16 dp right of
     * the row's ›. The opened editor is one card of its own under the row, [HOURS_EDITOR_GAP_DP] below it, with the
     * row's [HOURS_EDITOR_PAD_DP] side padding, so every › in the hours shares one edge.
     */
    const val HOURS_EDITOR_IN_CARD = true
    /** The opened editor card's side padding: the hours row's own, so the day rows' › line up under the row's ›. */
    const val HOURS_EDITOR_PAD_DP = 16
    /** The gap between the hours row and its opened editor card: the page's 8 dp rhythm. */
    const val HOURS_EDITOR_GAP_DP = 8

    const val HOURS_ROW_TITLE = "When you work"
    const val HOURS_SWITCH_ONLY = "Switch only"

    /** The closed hours row: "When you work" · "Mon–Fri · 09:00–17:30 · Thu 09:00–15:30" ("Switch only" when off). */
    fun hoursRow(s: WorkSchedule, open: Boolean = false): NotifyChoiceRow {
        val value = if (!s.enabled) HOURS_SWITCH_ONLY else s.summary
        return NotifyChoiceRow(HOURS_ROW_TITLE, value, "$HOURS_ROW_TITLE, $value. ${if (open) "Closes" else "Opens"} the hours")
    }

    /** The lower sections' links, each drawn in the page's ink (none is [gold] or [outlined]). */
    val LOWER_LINKS: List<String> = listOf(
        UNBLOCK, CallScreeningRules.OPEN_DEFAULT_APPS, SPAM_ON, KEEP_ON, WHATSAPP_SETTINGS, OPEN_WHATSAPP,
        KEEP_FROM_AI, OPEN_DISCORD, PICK_ANOTHER, REMOVE,
    )
}

/**
 * Work mode's two people lists on the Fold (walk-through 2026-12-01 A18, g6e 3): Family and Always notify each said
 * what the list does in a sentence under the label; the sentence now sits behind an ⓘ by the label, the page keeps
 * the names, Remove and "+ Add from contacts".
 */
object WorkPeopleRules {
    const val FAMILY_TITLE = "Family"
    const val FAMILY_INFO = "Shown first after work. Their calls ring while the call assistant screens."
    const val FAMILY_SPOKEN = "About the Family list"
    const val ALWAYS_TITLE = "Always notify"
    const val ALWAYS_INFO = "Messages and missed calls from these people alert you straight away, and their calls ring."
    const val ALWAYS_SPOKEN = "About Always notify"

    /**
     * Walk-through 2026-12-20 A10 (g13 11): on the Fold the rows of Family and Always notify were children of Work
     * mode's page column, so its 8 dp spacing stood between every row on top of each Remove's 48 dp tap, and a person
     * with no number stood its name, the red line and a 48 dp Pick another in a column with Remove centred against all
     * three: a ~85 dp row with a band under Pick another and Remove floating between lines. Now each list is one
     * column with no spacing of its own ([ROWS_FLUSH]); a row is its name line (at least [NAME_LINE_DP], Remove level
     * with the name) and any no-number lines, with [NAME_PAD_DP] over and under, so a one-line row is [ROW_DP]; and
     * Remove's and Pick another's 48 dp taps bleed into that padding instead of standing in the row. The Mac has no
     * Family or Always notify lists.
     */
    const val ROW_DP = 48

    /** The padding over a row's name line and under its last line. */
    const val NAME_PAD_DP = 14

    /** A row's name line, the name and Remove level on it: what's left of the 48 dp row inside its padding. */
    const val NAME_LINE_DP = ROW_DP - 2 * NAME_PAD_DP

    /** The rows touch: no page spacing between them, only each row's own padding. */
    const val ROWS_FLUSH = true

    /** Remove and Pick another keep their words' height in the row; their 48 dp taps bleed over and under. */
    const val TAPS_BLEED = true
}
