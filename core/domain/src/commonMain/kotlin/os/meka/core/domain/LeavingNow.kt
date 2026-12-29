package os.meka.core.domain

import os.meka.core.sync.FieldValue
import os.meka.core.sync.Replica
import os.meka.core.sync.fv

/**
 * "Leaving now" to his wife (build plan, Meka approved 2026-10-10), slice 1. When an office day's work ends, MEKA drafts
 * "Leaving now, home about 18:40" from the journey home and TfL's line status (until the National Rail key, Needs Meka
 * #16) and puts it in one heads-up ([NoticeSource.LEAVING]) with **Send** and **Edit** on the Fold, **Copy** on the Mac.
 *
 * Personal messages stay at "ask me, then send" (autonomy Level 3, hard constraint): nothing is sent unless Meka taps
 * Send, and Send sends exactly the words he was shown — if the draft has moved on since (he tapped more than 10 minutes
 * late, or the trains changed) the notification is updated with the new words and he taps again ([LeavingRules.tap]). Send goes through the
 * messages assistant's way back (a live WhatsApp notification from her, its own Reply action), else WhatsApp's official
 * click-to-chat link with the words filled in, where Meka taps send. No WhatsApp library; nothing leaves the phone
 * except through WhatsApp itself.
 *
 * The ETA: leaving at the end of work (or now, if later), plus the journey home (since the commute slice 4, Work mode's
 * door-to-door commute home, [withCommute]), plus a rough allowance for what TfL says about
 * the route; rounded up to 5 minutes and always "about". A line going bad during the journey-home window offers an
 * updated draft once ("Leaving now, home about 19:00 — South Rail has severe delays, so I'm coming via Riverside").
 *
 * Stored as one `context_mode` entity, id [LeavingRules.ENTITY_ID] (ADR-008 addendum 2026-10-11): `on` (Bool), `to`
 * (the family entry's name), `journeyMin` (Int64). All LWW. On by default. Rule 13 release 2 slice 2 (2026-10-15): with
 * no `to` typed the draft goes to the partner named in About you ([Household]); with neither, no draft is made and the
 * line says to add them. Plain, non-AI rules.
 *
 * When he leaves the work area (Meka's answer to Needs Meka #24, 2026-11-11: "Geofence yes"): with `byArea` on (synced,
 * off until he turns it on) the Fold saves the work spot once ("I'm at work") and Android's own proximity alert tells
 * it when he walks out of it ([WorkAreaState], kept on the phone, never synced or sent). The draft then comes at that
 * moment instead of at the end of work; while the phone knows he's still inside it waits, and with no permission, no
 * spot or nothing noticed it falls back to the end of work ([LeavingRules.start]).
 *
 * Later: live departures once the Darwin key lands.
 */
object LeavingFields {
    const val ON = "on"
    const val TO = "to"
    const val JOURNEY = "journeyMin"
    /** Wait for the phone to notice he left the work area (Bool, off by default). */
    const val BY_AREA = "byArea"
}

/**
 * What the Fold knows about the work area today, kept on the phone only: whether Android is watching it ([armed]) and
 * the last time it noticed him walk in and out. Nothing here is synced, stored by the core or sent anywhere.
 */
data class WorkAreaState(val armed: Boolean, val enteredMs: Long?, val leftMs: Long?) {
    companion object {
        val NONE = WorkAreaState(false, null, null)
    }
}

/** Work mode's line under "When I leave work" on the Fold, and the I'm at work button's words. */
data class WorkAreaLine(val line: String, val action: String?)

data class LeavingSetting(val on: Boolean, val to: String, val journeyMin: Int, val byArea: Boolean = false) {
    companion object {
        /** On, to About you's partner (blank with none), the usual journey. */
        val DEFAULT: LeavingSetting get() = LeavingSetting(true, LeavingRules.defaultTo(), LeavingRules.DEFAULT_JOURNEY)
    }
}

/** The words, when home is expected, the delay allowed for and the line problem behind it (null when all is well). */
data class LeavingDraft(val text: String, val etaMs: Long, val delayMin: Int, val level: LineLevel, val reason: String?)

/** What Work mode shows: the switch, who it goes to, the journey, and the line under them. */
data class LeavingView(val on: Boolean, val to: String, val journeyMin: Int, val summary: String, val byArea: Boolean = false) {
    companion object {
        val EMPTY = LeavingRules.view(null)
    }
}

/** What Send on the Fold does with what Meka was shown. */
sealed interface LeavingTap {
    /** Send exactly [text] to [to] (the words on the notification). */
    data class Send(val to: String, val text: String) : LeavingTap
    /** The draft moved on since it was shown: show [notice] (same place, new words) and wait for another tap. */
    data class Changed(val notice: Notice) : LeavingTap
}

/** Non-AI, pure. */
object LeavingRules {
    const val ENTITY_ID = "leaving_now"
    const val DEFAULT_JOURNEY = 70
    val JOURNEY_CHOICES: List<Int> = listOf(50, 60, 70, 80, 90)
    private const val MAX_TO = 40
    /** From the end of work until the journey home is over ([RouteRules.EVENING_AFTER_MS]). */
    const val WINDOW_MS = 90 * 60_000L
    private const val STEP_MIN = 5
    const val KEY_PREFIX = "leaving:"
    /** Shown words stay sendable while they are the draft for leaving at most this long ago. */
    const val STILL_RIGHT_MS = 10 * 60_000L

    const val TITLE = "Leaving now"
    const val NOTE = "When an office day's work ends, Navilife drafts the message from your journey home and the trains. " +
        "Nothing is sent until you tap Send; Edit opens the chat with the words in."

    /** Who the draft goes to when no one is typed: About you's partner; "" with none. */
    fun defaultTo(): String = Household.names.partner.orEmpty()

    /**
     * Work mode's line when there's no one to send it to (walk-through week 8, A6): it says plainly that On drafts
     * nothing yet, in the To row's own words ("No one yet"), and where a name comes from.
     */
    const val NO_ONE = "On · no one yet, so nothing is drafted · choose someone below or add your partner in About you"

    /**
     * The Fold's line over its rows when there's no one to send to (walk-through week 9, A2): the switch row already
     * says "On · no one yet" and the To row "No one yet", so the line says only what that means and where a name comes
     * from, never the state a third time. The Mac keeps [NO_ONE] under its toggle, which has no such rows.
     */
    const val NO_ONE_HINT = "Nothing is drafted yet · choose who it goes to below, or add your partner in About you"

    fun read(fields: Map<String, FieldValue>?): LeavingSetting {
        if (fields == null) return LeavingSetting.DEFAULT
        val to = cleanName(fields[LeavingFields.TO]?.textOrNull) ?: defaultTo()
        val j = fields[LeavingFields.JOURNEY]?.longOrNull?.toInt()?.takeIf { it in 10..240 } ?: DEFAULT_JOURNEY
        return LeavingSetting(fields[LeavingFields.ON]?.boolOrNull ?: true, to, j, fields[LeavingFields.BY_AREA]?.boolOrNull ?: false)
    }

    fun cleanName(raw: String?): String? = raw?.trim()?.takeIf { it.isNotEmpty() && it.length <= MAX_TO && it.none { c -> c == '\n' } }

    fun view(s: LeavingSetting?): LeavingView {
        val set = s ?: LeavingSetting.DEFAULT
        return LeavingView(set.on, set.to, set.journeyMin, summary(set), set.byArea)
    }

    /** "On · a draft to Sam when work ends on office days · about 1 h 20 home" / "Off" / [NO_ONE]. */
    fun summary(s: LeavingSetting): String =
        if (s.on && s.to.isBlank()) NO_ONE
        else if (s.on && s.byArea) "On · a draft to ${s.to} when you leave the work area on office days · about ${CommuteRules.label(s.journeyMin)} home"
        else if (s.on) "On · a draft to ${s.to} when work ends on office days · about ${CommuteRules.label(s.journeyMin)} home"
        else "Off · no draft when work ends"

    /**
     * The commute counts everywhere, slice 4: the journey home is Work mode's commute home (door to door, default
     * 1 h 20), not Leaving now's own old number (its `journeyMin` field stays in the data but is no longer read).
     */
    fun withCommute(s: LeavingSetting, commute: CommuteSetting): LeavingSetting = s.copy(journeyMin = commute.homeMin)

    /**
     * The journey home in words: "Journey home: 1 h 20 · your commute home, set under Commute". No longer on Work mode's
     * page (week 10, A11, g15 2: Commute, just above, says it); kept for anything that needs it said.
     */
    fun journeyNote(journeyMin: Int): String = "Journey home: ${CommuteRules.label(journeyMin)} · your commute home, set under Commute"

    fun journeyLabel(min: Int): String = if (min % 60 == 0) "${min / 60} h" else if (min > 60) "${min / 60} h ${min % 60}" else "$min min"

    /**
     * The extra minutes and the words for what TfL says now (nothing without a fresh status or a route in About you):
     * the first line's trouble (less when its fallback runs), then the onward line's.
     */
    fun allowance(lines: LineStatusSnapshot, nowMs: Long): Triple<Int, LineLevel, String?> {
        val r = RouteRules.route() ?: return Triple(0, LineLevel.GOOD, null)
        if (!RouteRules.fresh(lines, nowMs)) return Triple(0, LineLevel.GOOD, null)
        val tl = lines.severityOf(r.firstId)
        val gn = r.fallbackId?.let { lines.severityOf(it) }
        val el = r.onwardId?.let { lines.severityOf(it) }
        val tlLevel = tl?.let(RouteRules::level) ?: LineLevel.GOOD
        val elLevel = el?.let(RouteRules::level) ?: LineLevel.GOOD
        val tlMin = when (tlLevel) {
            LineLevel.GOOD -> 0
            LineLevel.MINOR -> 10
            LineLevel.MAJOR -> if (gn != null && RouteRules.level(gn) == LineLevel.GOOD) 20 else 30
        }
        val elMin = when (elLevel) { LineLevel.GOOD -> 0; LineLevel.MINOR -> 5; LineLevel.MAJOR -> 15 }
        val level = if (tlLevel.ordinal >= elLevel.ordinal) tlLevel else elLevel
        if (level == LineLevel.GOOD) return Triple(0, level, null)
        val first = RouteRules.spoken(r.firstId, r)
        val reason = when {
            tlLevel == LineLevel.MAJOR && gn != null && RouteRules.level(gn) == LineLevel.GOOD ->
                "${phrase(first, tl!!)}, so I'm coming via ${r.fallbackTo ?: RouteRules.spoken(r.fallbackId!!, r)}"
            tlLevel != LineLevel.GOOD && tlLevel.ordinal >= elLevel.ordinal -> phrase(first, tl!!)
            else -> phrase(RouteRules.spoken(r.onwardId!!, r), el!!)
        }
        return Triple(tlMin + elMin, level, reason)
    }

    /** "South Rail has severe delays", "South Rail is suspended", "the Metro line has a part closure". */
    fun phrase(line: String, severity: Int): String {
        val w = RouteRules.words(severity)
        return when (severity) {
            1, 2, 3, 11, 15, 16, 20 -> "$line is $w"
            4, 5, 8 -> "$line has a $w"
            else -> "$line has $w"
        }
    }

    /** Rounds [ms] up to the next 5 minutes (an ETA is always "about"). */
    fun roundUp(ms: Long): Long {
        val step = STEP_MIN * 60_000L
        return (ms + step - 1).floorDiv(step) * step
    }

    /**
     * The draft for leaving at [leaveMs]: "Leaving now, home about 18:40", or with the trains' trouble after a dash:
     * "Leaving now, home about 19:10 — South Rail has severe delays".
     */
    fun draft(s: LeavingSetting, leaveMs: Long, lines: LineStatusSnapshot, nowMs: Long, cal: LocalCalendar): LeavingDraft {
        val (extra, level, reason) = allowance(lines, nowMs)
        val eta = roundUp(leaveMs + (s.journeyMin + extra) * 60_000L)
        val at = LocalClock.formatMinute(cal.minuteOfDay(eta))
        val text = "Leaving now, home about $at" + (reason?.let { " — $it" } ?: "")
        return LeavingDraft(text, eta, extra, level, reason)
    }

    /** A walk out of the work area counts from this long before work ends (not a lunchtime walk). */
    const val EARLY_EXIT_MS = 60 * 60_000L
    /** …and until this long after (a late evening still counts). */
    const val LATE_EXIT_MS = 6 * 60 * 60_000L
    /** Walking in counts as "at work today" from this long before work starts. */
    const val EARLY_ENTRY_MS = 3 * 60 * 60_000L
    /** The work area's radius for Android's proximity alert; a big office and its car park fit inside. */
    const val AREA_RADIUS_M = 300.0
    /** "I'm at work" saves the spot only with a fix at least this sure. */
    const val AREA_MAX_ACCURACY_M = 100.0

    /**
     * When the phone saw him walk out of the work area today, while waiting for it ([LeavingSetting.byArea]) and
     * Android is watching: an exit from an hour before work ends to six hours after, later than any walk back in.
     */
    fun left(s: LeavingSetting, office: OfficeWindow, area: WorkAreaState): Long? {
        if (!s.byArea || !area.armed) return null
        val l = area.leftMs ?: return null
        if (l < office.endMs - EARLY_EXIT_MS || l >= office.endMs + LATE_EXIT_MS) return null
        if (area.enteredMs != null && area.enteredMs > l) return null
        return l
    }

    /** The phone saw him walk in today and not out since: still at work, so the draft waits for him to leave. */
    fun inside(s: LeavingSetting, office: OfficeWindow, area: WorkAreaState): Boolean {
        if (!s.byArea || !area.armed) return false
        val e = area.enteredMs ?: return false
        if (e < office.startMs - EARLY_ENTRY_MS || e >= office.endMs + LATE_EXIT_MS) return false
        return area.leftMs == null || area.leftMs < e
    }

    /**
     * When the draft is due: the moment he walked out of the work area; null while the phone knows he's still inside
     * (until six hours after work ends, then the end of work stands, already over); otherwise (switched off, no
     * permission or spot, or nothing noticed today) the end of work, as before.
     */
    fun start(s: LeavingSetting, office: OfficeWindow, area: WorkAreaState): Long? {
        left(s, office, area)?.let { return it }
        return if (inside(s, office, area)) null else office.endMs
    }

    /** Work mode's line on the Fold for "When I leave work", from what this phone allows and has saved. */
    fun areaLine(byArea: Boolean, precise: Boolean, always: Boolean, spotSaved: Boolean): WorkAreaLine = when {
        !byArea -> WorkAreaLine("Off · the draft comes when work ends", null)
        !precise -> WorkAreaLine("Allow precise location so the phone can notice you leave work", "Allow")
        !always -> WorkAreaLine("Allow location all the time · Android watches the work area with Navilife closed", "Allow")
        !spotSaved -> WorkAreaLine("No work area yet · tap I'm at work when you're there", "I'm at work")
        else -> WorkAreaLine(
            "Watching the work area (${AREA_RADIUS_M.toInt()} m) · if the phone misses you leaving, it comes when work ends",
            "Forget work area",
        )
    }

    /** What "I'm at work" says: saved, or why not (no fix, or one too unsure). */
    fun areaSaved(accuracyM: Double?): Pair<Boolean, String> = when {
        accuracyM == null -> false to "Couldn't find where you are · try again by a window or outside"
        accuracyM > AREA_MAX_ACCURACY_M -> false to "Not sure enough where you are (±${accuracyM.toInt()} m) · try again outside"
        else -> true to "Work area saved · the draft comes when you leave it"
    }

    /** Under the switch: what is and isn't noticed. */
    const val AREA_PRIVACY = "Only leaving the work area is noticed. The spot stays on this phone; nothing about where you go is kept or sent."

    fun key(day: Long, level: LineLevel): String = "$KEY_PREFIX$day:${level.name.lowercase()}"
    fun postId(day: Long): String = "$KEY_PREFIX$day"
    fun isKey(key: String): Boolean = key.startsWith(KEY_PREFIX)

    private fun dayOf(key: String): Long? = key.removePrefix(KEY_PREFIX).substringBefore(':').toLongOrNull()

    /**
     * Today's heads-up on an office day, due when work ends and stale once the journey home is over. One per day and
     * line level, all in one place: a line going bad on the way offers the updated draft once; going good again after
     * starting good doesn't buzz again. Its text is the draft itself, word for word what Send sends.
     */
    fun notices(
        s: LeavingSetting, office: OfficeWindow?, lines: LineStatusSnapshot, nowMs: Long, cal: LocalCalendar,
        area: WorkAreaState = WorkAreaState.NONE,
    ): List<Notice> {
        if (!s.on || office == null || s.to.isBlank()) return emptyList()
        val start = start(s, office, area) ?: return emptyList()
        val until = start + WINDOW_MS
        if (nowMs >= until) return emptyList()
        val d = draft(s, maxOf(nowMs, start), lines, nowMs, cal)
        val day = cal.epochDayOf(office.endMs)
        val walked = left(s, office, area) != null
        return listOf(
            Notice(
                key = key(day, d.level), source = NoticeSource.LEAVING, tier = NoticeTier.HEADS_UP,
                title = when {
                    d.level != LineLevel.GOOD -> "Trains delayed · tell ${s.to}?"
                    walked -> "You've left work · tell ${s.to}?"
                    else -> "Tell ${s.to} you're leaving?"
                },
                text = d.text, atMs = start, target = NoticeTarget.TODAY, expiresAtMs = until,
                actions = listOf(NoticeAction.SEND_MESSAGE, NoticeAction.EDIT_MESSAGE, NoticeAction.COPY_MESSAGE),
                postAs = postId(day),
            ),
        )
    }

    /**
     * Send (or Edit) tapped on notice [key] that showed [shown]: [LeavingTap.Send] with exactly those words while they
     * are still today's draft; [LeavingTap.Changed] with the new notice when the draft moved on (the words are never
     * swapped behind Meka's back); null when it no longer applies (another day, after the journey home, switched off).
     * Edit opens the chat with the words for Meka to change, so it never needs the check: [edit] skips it.
     */
    fun tap(
        key: String, shown: String, s: LeavingSetting, office: OfficeWindow?, lines: LineStatusSnapshot, nowMs: Long, cal: LocalCalendar,
        edit: Boolean = false, area: WorkAreaState = WorkAreaState.NONE,
    ): LeavingTap? {
        if (!isKey(key) || office == null || !s.on || s.to.isBlank()) return null
        if (dayOf(key) != cal.epochDayOf(office.endMs)) return null
        val now = notices(s, office, lines, nowMs, cal, area).firstOrNull() ?: return null
        if (edit || now.text == shown) return LeavingTap.Send(s.to, shown)
        val start = now.atMs
        // Still right if it is the draft for leaving up to [STILL_RIGHT_MS] ago (the ETA steps every 5 minutes).
        val stillRight = (0..STILL_RIGHT_MS step 5 * 60_000L).any { back ->
            draft(s, maxOf(start, nowMs - back), lines, nowMs, cal).text == shown
        }
        return if (stillRight) LeavingTap.Send(s.to, shown) else LeavingTap.Changed(now)
    }

    /**
     * Whether [name] (a WhatsApp sender or a Family entry, "Sam Lane") is the person the draft goes to ([to],
     * "Sam"): the same name, or the same first name.
     */
    fun samePerson(to: String, name: String): Boolean {
        val a = People.key(to)
        val b = People.key(name)
        if (a.isEmpty() || b.isEmpty()) return false
        return a == b || a.substringBefore(' ') == b.substringBefore(' ')
    }

    /** The Family entry [to] means, from [names] (an exact match first). */
    fun familyEntry(to: String, names: Collection<String>): String? =
        names.firstOrNull { People.key(it) == People.key(to) } ?: names.firstOrNull { samePerson(to, it) }

    /** The quiet note after Send: "Sent to Sam" · the words. */
    fun sentTitle(to: String) = "Sent to $to"
    const val OPENED_LINE = "Opened the chat with the words in · tap send in WhatsApp"

    /**
     * WhatsApp's official click-to-chat link for [number] with [text] filled in: "https://wa.me/447700900123?text=…".
     * A UK number written 07… becomes 447…; null when it can't be a phone number.
     */
    fun waLink(number: String?, text: String): String? {
        val raw = number?.trim() ?: return null
        val digits = raw.filter { it.isDigit() }
        val intl = when {
            raw.startsWith("+") -> digits
            digits.startsWith("00") -> digits.drop(2)
            digits.startsWith("0") -> "44" + digits.drop(1)
            else -> digits
        }
        if (intl.length !in 8..15 || intl.startsWith("0")) return null
        return "https://wa.me/$intl?text=" + percentEncode(text)
    }

    /** RFC 3986 percent-encoding of UTF-8 (unreserved characters kept), no platform library needed. */
    fun percentEncode(s: String): String {
        val hex = "0123456789ABCDEF"
        val out = StringBuilder()
        for (b in s.encodeToByteArray()) {
            val c = b.toInt() and 0xFF
            val ch = c.toChar()
            if (c < 0x80 && (ch.isLetterOrDigit() || ch == '-' || ch == '.' || ch == '_' || ch == '~')) out.append(ch)
            else out.append('%').append(hex[c shr 4]).append(hex[c and 0x0F])
        }
        return out.toString()
    }
}

/** The setting, synced. */
class LeavingNow(private val replica: Replica) {
    fun setting(): LeavingSetting = LeavingRules.read(replica.entity(EntityTypes.CONTEXT_MODE, LeavingRules.ENTITY_ID)?.fields)

    /**
     * False (nothing written) when the name is unusable, the journey is out of range, or nothing changes. A blank [to]
     * writes only the switch and the journey, so the draft keeps following About you's partner.
     */
    fun set(on: Boolean, to: String, journeyMin: Int): Boolean {
        val name = LeavingRules.cleanName(to)
        if (name == null && to.isNotBlank()) return false
        if (journeyMin !in 10..240) return false
        val next = LeavingSetting(on, name ?: setting().to, journeyMin, setting().byArea)
        if (replica.entity(EntityTypes.CONTEXT_MODE, LeavingRules.ENTITY_ID) != null && setting() == next) return false
        val fields = buildMap {
            put(LeavingFields.ON, on.fv())
            if (name != null) put(LeavingFields.TO, name.fv())
            put(LeavingFields.JOURNEY, journeyMin.toLong().fv())
        }
        replica.commitLocal(EntityTypes.CONTEXT_MODE, LeavingRules.ENTITY_ID, fields)
        return true
    }

    /** "When I leave work": wait for the phone to notice he left the work area. False when nothing changes. */
    fun setByArea(on: Boolean): Boolean {
        if (setting().byArea == on) return false
        replica.commitLocal(EntityTypes.CONTEXT_MODE, LeavingRules.ENTITY_ID, mapOf(LeavingFields.BY_AREA to on.fv()))
        return true
    }
}
