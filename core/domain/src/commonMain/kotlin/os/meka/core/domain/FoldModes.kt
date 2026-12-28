package os.meka.core.domain

/**
 * Fold modes (build plan M1), non-AI and pure. The Fold reports how it is held; these rules say which mode MEKA shows
 * and, for the half-folded "Flex mode" on a table, what the bedside clock says. The Mac has no hinge, so it only ever
 * gets [FoldMode.UNFOLDED] or [FoldMode.COVER] from its window width (it doesn't use them yet).
 */
enum class FoldPosture {
    /** Fully open (or closed: the cover screen is flat too). */
    FLAT,

    /** Half open with the hinge across the screen, standing on a table like a little laptop ("Flex mode"). */
    TABLETOP,

    /** Half open with the hinge down the middle, held like a book. */
    BOOK,
}

enum class FoldMode {
    /** Closed: the cover screen. */
    COVER,

    /** Open: the big screen. */
    UNFOLDED,

    /** Half folded on a table: the bedside clock on the top half, the alarm and the day on the bottom. */
    BEDSIDE,
}

/** Which part of the day the bedside clock's lower half is about. */
enum class BedsideSection {
    /** After midnight, before the morning brief starts: what today holds. */
    EARLY,

    /** The morning brief is offered and unread. */
    MORNING,

    /** The day: what's next. */
    DAY,

    /** The evening has started: tomorrow at a glance. */
    EVENING,
}

data class BedsideView(
    /** "06:42" */
    val time: String,
    /** "Wednesday 7 October" */
    val dateLabel: String,
    /** "Alarm 06:30 · in 7 h 48", "Alarm Thu 06:30", or "No alarm set". */
    val alarmLine: String,
    val alarmSet: Boolean,
    /** Quiet hours: the clock dims (lower brightness, quieter colours). */
    val dim: Boolean,
    val section: BedsideSection,
    /** "Morning brief" · "Up next" · "Tomorrow · Thu 8 Oct" · "Today · Wed 7 Oct" */
    val heading: String,
    /** At most [FoldModeRules.MAX_LINES] lines, never empty. */
    val lines: List<String>,
    /** Tapping the section opens the brief (morning) or the shutdown (evening); null when there is nothing to open. */
    val opens: BedsideOpens?,
    /**
     * Why the alarm named isn't the phone's own (walk-through week 10 A3, g12 3): "Earlier than your 06:30 · for Gym
     * before work at 07:00" under the alarm line while Navilife's wake alarm comes before the phone's; null otherwise.
     */
    val alarmWhy: String? = null,
)

enum class BedsideOpens { BRIEF, SHUTDOWN }

/**
 * One back line per place (walk-through 2026-11-22 A22, "inconsistent back labels"): every page opened over the
 * bedside clock (the brief, the shutdown, the whole day, Talk, News) goes back with [OVER_CLOCK]; the clock itself
 * leaves for the app with [LEAVE_CLOCK]; a page over the app keeps its [OVER_APP]. The brief and the shutdown said
 * "Close" over the clock while the day and News beside them said "‹ Clock".
 */
object BedsideBackRules {
    const val OVER_CLOCK = "‹ Clock"
    const val LEAVE_CLOCK = "‹ Back"
    const val OVER_APP = BackLabelRules.CLOSE

    /** The back line of a page opened over the clock ([overClock]) or over the app. */
    fun label(overClock: Boolean): String = if (overClock) OVER_CLOCK else OVER_APP
}

/**
 * The app's back lines (walk-through 2026-12-01 A20, "back labels Close / ‹ Back / ‹ Clock / ‹ Today"): a page laid
 * over a tab goes back with [CLOSE], whichever tab it covers (the brief, Tomorrow, Fasting, the train queue, Week
 * ahead, Activity, the day list and News over Today said "‹ Today" while the brief beside them said "Close"); a page
 * opened inside another page names the page it returns to ([inside], "‹ Trips", "‹ Money"); a page over the bedside
 * clock says [BedsideBackRules.OVER_CLOCK]; the clock itself, which is a mode and not a page, leaves with
 * [BedsideBackRules.LEAVE_CLOCK].
 */
object BackLabelRules {
    const val CLOSE = "Close"

    /**
     * Walk-through 2026-12-20 A14 (g06 7, g08 17): the back line of Habits, Fasting and a Study course opened from the
     * Goals page names that page as its title says it, "Goals" ([inside]), not the Ask tile's "Goals and habits".
     */
    const val GOALS = "‹ Goals"

    /** What a screen reader says for [GOALS]. */
    const val GOALS_SPOKEN = "Back to Goals"

    /** The back line of a page opened inside [page]: "‹ Trips". */
    fun inside(page: String): String = "‹ $page"

    /** The back line of a page laid over a tab: always [CLOSE], never the tab's name. */
    fun overTab(): String = CLOSE
}

object FoldModeRules {
    /** The same breakpoint the shell and Today use for two panes. */
    const val WIDE_DP = 600f
    const val MAX_LINES = 3

    /**
     * Half folded with the hinge across is the bedside clock, whatever the width; otherwise the width decides
     * (a book-held Fold is still the big screen).
     */
    fun mode(widthDp: Float, posture: FoldPosture): FoldMode = when {
        posture == FoldPosture.TABLETOP -> FoldMode.BEDSIDE
        widthDp >= WIDE_DP -> FoldMode.UNFOLDED
        else -> FoldMode.COVER
    }

    /** The bedside clock keeps the screen on only while the phone is charging (on the nightstand), never on battery. */
    fun keepScreenOn(mode: FoldMode, charging: Boolean): Boolean = mode == FoldMode.BEDSIDE && charging

    /**
     * "Alarm 06:30 · in 7 h 48" within a day, "Alarm Thu 06:30" further off, "No alarm set" without one (or one that
     * has already gone off). [nextAlarmMs] is the phone's own next alarm; MEKA's alarms join it with the Alarms item.
     */
    fun alarmLine(nowMs: Long, nextAlarmMs: Long?, cal: LocalCalendar): String {
        if (nextAlarmMs == null || nextAlarmMs <= nowMs) return NO_ALARM
        val at = LocalClock.formatMinute(cal.minuteOfDay(nextAlarmMs))
        val minutes = ((nextAlarmMs - nowMs + 59_999) / 60_000).toInt() // round up: 30 s away is "in 1 min"
        if (minutes > 24 * 60) {
            val day = LocalClock.DAY_SHORT[CivilDate.isoDayOfWeek(cal.epochDayOf(nextAlarmMs)) - 1]
            return "Alarm $day $at"
        }
        return "Alarm $at · in ${inWords(minutes)}"
    }

    /**
     * The alarm the bedside clock names: the sooner of the phone's own next alarm ([phoneMs]) and Navilife's next
     * ([ownMs]: the wake alarm Shut down sets, or a quick alarm), leaving out one that has already gone off. Walk-through
     * week 8 A1 (g6 5): Shut down set 06:00 for the gym while the clock said the phone's 06:30 for the same night.
     */
    fun soonestAlarm(nowMs: Long, phoneMs: Long?, ownMs: Long?): Long? = listOfNotNull(phoneMs, ownMs).filter { it > nowMs }.minOrNull()

    /**
     * Walk-through week 10 A3 (g12 3): by day the clock said the phone's 06:30, by evening the 06:00 wake alarm Shut
     * down set for the gym, and nothing said it moved. While the alarm named is Navilife's wake alarm ([own]: not
     * snoozed, still to come, no later than the phone's own [phoneMs]), the clock says why under it: "Wake alarm for
     * Gym before work at 07:00" (its note), or "Navilife's wake alarm" with none; and when the phone's own alarm is
     * known to ring after it the same morning (within [SAME_MORNING_MS]), "Earlier than your 06:30 · for Gym before
     * work at 07:00". On a phone the platform's next alarm is usually Navilife's own once it is set, so the first form
     * is the common one. Null otherwise (a quick alarm or a timer, a snoozed one, or the phone's own comes first).
     */
    fun alarmWhy(nowMs: Long, phoneMs: Long?, own: AlarmRing?, cal: LocalCalendar): String? {
        own ?: return null
        if (own.kind != AlarmKind.WAKE || own.snoozed || own.ringAtMs <= nowMs) return null
        val later = phoneMs?.takeIf { it > nowMs }?.minus(own.ringAtMs)
        if (later != null && later < -SAME_MINUTE_MS) return null // the phone's own rings first: it's the one named
        val reason = own.line.trim().takeIf { it.isNotEmpty() && it != AlarmRules.GOOD_MORNING }
        if (phoneMs != null && later != null && later >= SAME_MINUTE_MS && later <= SAME_MORNING_MS) {
            val earlier = "Earlier than your ${LocalClock.formatMinute(cal.minuteOfDay(phoneMs))}"
            return if (reason == null) earlier else "$earlier · for $reason"
        }
        return if (reason == null) OWN_WAKE else "Wake alarm for $reason"
    }

    const val OWN_WAKE = "Navilife's wake alarm"
    private const val SAME_MINUTE_MS = 60_000L

    /** The phone's alarm counts as the same morning's when it rings within this of the wake alarm. */
    const val SAME_MORNING_MS = 6L * 60 * 60 * 1000

    /** "45 min", "7 h", "7 h 48". */
    fun inWords(minutes: Int): String = when {
        minutes < 60 -> "$minutes min"
        minutes % 60 == 0 -> "${minutes / 60} h"
        else -> "${minutes / 60} h ${minutes % 60}"
    }

    /**
     * The bedside clock: the time and date, the alarm, and one short section for this part of the day, read from the
     * views MEKA already has (nothing new is stored). Morning: the brief while it is unread. Evening (from the end of
     * work, else 18:00, until midnight): tomorrow at a glance. After midnight until the brief starts: what today
     * holds. Otherwise: what's next.
     */
    fun bedside(
        nowMs: Long,
        cal: LocalCalendar,
        nextAlarmMs: Long?,
        quiet: QuietHours,
        today: Today,
        brief: MorningBriefView,
        shutdown: ShutdownView,
        alarmWhy: String? = null,
    ): BedsideView {
        val minute = cal.minuteOfDay(nowMs)
        val day = cal.epochDayOf(nowMs)
        val alarm = alarmLine(nowMs, nextAlarmMs, cal)
        val section = when {
            brief.offered -> BedsideSection.MORNING
            shutdown.evening -> BedsideSection.EVENING
            minute < brief.startMinute -> BedsideSection.EARLY
            else -> BedsideSection.DAY
        }
        val shortDay = CivilDate.shortLabel(day)
        val (heading, lines, opens) = when (section) {
            BedsideSection.MORNING -> Triple(
                "Morning brief",
                listOfNotNull(brief.daySummary, brief.weatherLine, brief.school?.text, CommuteRules.dayPhrase(brief.workLine), brief.waitingLine, brief.fastingLine),
                BedsideOpens.BRIEF,
            )
            BedsideSection.EVENING -> Triple(
                shutdown.tomorrow.label,
                listOfNotNull(shutdown.tomorrow.glance.removePrefix(GLANCE_PREFIX).replaceFirstChar { it.uppercase() }, shutdown.tomorrow.weatherLine, shutdown.tomorrow.school?.text?.removePrefix(SCHOOL_TOMORROW_PREFIX), CommuteRules.dayPhrase(shutdown.tomorrow.workLine)),
                BedsideOpens.SHUTDOWN,
            )
            BedsideSection.EARLY -> Triple(
                "Today · $shortDay",
                listOfNotNull(brief.daySummary, brief.weatherLine, brief.school?.text, CommuteRules.dayPhrase(brief.workLine)),
                null,
            )
            BedsideSection.DAY -> {
                val next = buildList {
                    today.timeline.nextEvent?.let { add(it.line) }
                    today.upNext?.let { add("Next: ${it.title}") }
                }
                Triple("Up next", next.ifEmpty { listOf(nothingLine(today)) }, null)
            }
        }
        return BedsideView(
            time = LocalClock.formatMinute(minute),
            dateLabel = CivilDate.longLabel(day),
            alarmLine = alarm,
            alarmSet = alarm != NO_ALARM,
            dim = quiet.isQuiet(minute),
            section = section,
            heading = heading,
            lines = lines.filter { it.isNotBlank() }.distinct().take(MAX_LINES).ifEmpty { listOf(if (section == BedsideSection.EVENING) NOTHING_NEXT else nothingLine(today)) },
            opens = opens,
            alarmWhy = alarmWhy?.takeIf { alarm != NO_ALARM },
        )
    }

    /**
     * The Day ring beside the bedside clock (Living Today, slice 5): larger than Today's, about four fifths of the clock
     * half's height, between [BEDSIDE_RING_MIN_DP] and [BEDSIDE_RING_MAX_DP]. Null (no ring, the clock alone) when the
     * half is too short or too narrow to hold the ring beside the time.
     */
    fun bedsideRingDp(halfHeightDp: Float, widthDp: Float): Float? {
        if (widthDp < BEDSIDE_RING_MIN_WIDTH_DP) return null
        val size = halfHeightDp * 0.8f
        if (size < BEDSIDE_RING_MIN_DP) return null
        return size.coerceAtMost(BEDSIDE_RING_MAX_DP)
    }

    const val BEDSIDE_RING_MIN_DP = 150f
    const val BEDSIDE_RING_MAX_DP = 260f
    const val BEDSIDE_RING_MIN_WIDTH_DP = 600f

    /**
     * What the clock's Up next says with nothing still to come (walk-through week 9 A2, g11 13): "Nothing else planned
     * today" only once something was on today (an event, a task done or still open); a day with nothing at all says
     * "Nothing planned today", not "else" over an empty day. The timeline's now line and free gaps don't count.
     */
    fun nothingLine(today: Today): String {
        val anything = today.events.isNotEmpty() || today.doneToday.isNotEmpty() || today.yourDay.isNotEmpty() ||
            today.upNext != null || (today.timeline.earlier + today.timeline.rows).any { it.task != null || it.event != null || it.session != null } ||
            today.timeline.allDay.isNotEmpty() || today.timeline.anytime.isNotEmpty()
        return if (anything) NOTHING_NEXT else NOTHING_TODAY
    }

    /**
     * Found and fixing week 10, A7 (g11 4): a bedside section line laid for the screen. The work day's phrase wraps only
     * at its commas, each clause whole ([ClauseGlue]), so the charging screen saver's cover reads "Work 07:30–16:00,
     * leave 06:40, / home about 16:50", never "…, home / about 16:50"; every other line as [LoneWordGlue.kept].
     */
    fun bedsideLineKept(line: String): String =
        if (CommuteRules.isDayPhrase(line)) ClauseGlue.kept(line) else LoneWordGlue.kept(line)

    const val NO_ALARM = "No alarm set"
    const val NOTHING_NEXT = "Nothing else planned today"
    const val NOTHING_TODAY = "Nothing planned today"
    private const val GLANCE_PREFIX = "Tomorrow: "
    private const val SCHOOL_TOMORROW_PREFIX = "Tomorrow · "
}
