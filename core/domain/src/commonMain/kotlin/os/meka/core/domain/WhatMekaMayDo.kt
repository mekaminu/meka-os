package os.meka.core.domain

import os.meka.core.sync.FieldValue
import os.meka.core.sync.Replica
import os.meka.core.sync.fv

/**
 * "What MEKA may do" (V1, policy engine UI, slice 1): one page (Ask → More → What MEKA may do) that shows, per area,
 * what MEKA does on its own and what it always asks first, with the kill switch on top.
 *
 * - **The kill switch** ("Pause everything MEKA does on its own"): while paused, the policy engine's `killSwitch` is
 *   on, so nothing runs at Level 4 (ADR-006 §1): every earned-trust kind waits for Meka's tap like any card. Earned
 *   trust itself is kept, so Resume puts things back as they were.
 * - **Your lists**: one row per earned-trust kind ([TrustKind]): "Does it for you" with **Ask first** (back to asking,
 *   trust earned again), "Asks first · 3 of 5 yeses in a row", or "Asks first · you said keep asking" with **Let MEKA
 *   offer again**. Nothing here grants trust: that only comes from the offer after five yeses in a row.
 * - **Locked rows**: what no setting can change (ADR-006's hard rules): messages and email are never sent without his
 *   tap, money and trading never move without a fingerprint (and MEKA holds no trading logins), documents are shared
 *   only on his tap with a fingerprint, other people's words never let MEKA do more, and the rest of what Ask and Talk
 *   offer is always a card. The facade's test checks each against the policy engine itself.
 *
 * Stored as one `context_mode` entity, id [AutonomyRules.ENTITY_ID] (ADR-008 addendum 2026-10-10): `paused` (Bool) and
 * `pausedAtMs` (Int64), LWW, so a pause on the Fold holds on the Mac. Absent = not paused. Plain, non-AI rules.
 */
object AutonomyFields {
    const val PAUSED = "paused"
    const val PAUSED_AT = "pausedAtMs"
}

/** The kill switch as stored. */
data class AutonomySetting(val paused: Boolean, val pausedAtMs: Long?)

/** One row: an area or kind, what MEKA does there, and the one thing Meka can do about it (null for locked rows). */
data class AutonomyRow(
    val key: String,
    val title: String,
    val line: String,
    /** True when no setting can change it (ADR-006's hard rules); the apps show a lock. */
    val locked: Boolean,
    /** "Ask first" · "Let Navilife offer again" · "Keep asking" (still earning), or null when locked. */
    val action: String?,
    /** True when MEKA does this on its own right now (the row's mark is lit). */
    val onItsOwn: Boolean,
)

data class AutonomySection(val label: String, val rows: List<AutonomyRow>)

/** What the page shows. */
data class AutonomyView(
    val paused: Boolean,
    /** "MEKA asks before everything it does for you" · "MEKA does 2 things on its own · …" · "Paused since 21:40 · …". */
    val summary: String,
    /** "Pause" or "Resume". */
    val pauseButton: String,
    val sections: List<AutonomySection>,
) {
    /**
     * "What Navilife may do" completeness: Today's line while paused ("Paused since 21:40 · Navilife asks before
     * everything"), shown on both apps with **Resume** beside it; null while not paused.
     */
    val todayLine: String? get() = if (paused) summary else null

    companion object {
        val EMPTY = AutonomyView(false, AutonomyRules.NONE_LINE, AutonomyRules.PAUSE, AutonomyRules.sections(emptyMap(), false))
    }
}

/** Pure rules, unit-tested without a replica. */
object AutonomyRules {
    const val ENTITY_ID = "autonomy"

    const val PAUSE = "Pause"
    const val RESUME = "Resume"
    const val ASK_FIRST = "Ask first"
    const val OFFER_AGAIN = "Let Navilife offer again"
    /**
     * Found and fixing week 9, A14 (g17 5): a kind still earning its yeses had no action, so its card opened nothing
     * and had no ›, beside rows that open. It now opens too: Ask first (in force) or Keep asking (never offer).
     */
    const val KEEP_ASKING = TrustRules.NO

    const val PAUSE_TITLE = "Pause everything Navilife does on its own"
    const val PAUSE_LINE = "Everything waits for your tap until you resume. What you've trusted Navilife with is kept."
    const val NONE_LINE = "Navilife asks before everything it does for you"
    const val LISTS_LABEL = "Your lists"
    const val LOCKED_LABEL = "Always asks · can't be changed"
    const val NOTE = "Navilife only offers to do something on its own after you've said yes to five of the same card in a row, " +
        "and only for your own lists. Everything it does on its own shows with Undo and in Activity; undoing one puts " +
        "that kind back to asking."

    const val PAUSED_LINE = "Paused · asks first until you resume"
    const val TRUSTED_LINE = "Does it for you · Undo any one to go back to asking"
    const val DECLINED_LINE = "Asks first · you said keep asking"

    /** The locked rows' keys, in order (the facade's test checks each against the policy engine). */
    const val MESSAGES = "messages"
    const val EMAIL = "email"
    const val MONEY = "money"
    const val TRADING = "trading"
    const val DOCUMENTS = "documents"
    const val OTHERS = "others_words"
    const val THE_REST = "the_rest"

    fun read(fields: Map<String, FieldValue>?): AutonomySetting = AutonomySetting(
        paused = fields?.get(AutonomyFields.PAUSED)?.boolOrNull == true,
        pausedAtMs = (fields?.get(AutonomyFields.PAUSED_AT) as? FieldValue.Int64)?.value?.takeIf { it > 0 },
    )

    /** A kind's line: what MEKA does with it now. */
    fun trustLine(s: TrustState, paused: Boolean): String = when {
        s.trusted && paused -> PAUSED_LINE
        s.trusted -> TRUSTED_LINE
        s.declined -> DECLINED_LINE
        s.streak <= 0 -> "Asks first · offers after ${TrustRules.STREAK} yeses in a row"
        else -> "Asks first · ${s.streak} of ${TrustRules.STREAK} yeses in a row"
    }

    fun trustRow(k: TrustKind, s: TrustState, paused: Boolean) = AutonomyRow(
        key = k.key,
        title = k.label,
        line = trustLine(s, paused),
        locked = false,
        action = when {
            s.trusted -> ASK_FIRST
            s.declined -> OFFER_AGAIN
            else -> KEEP_ASKING
        },
        onItsOwn = s.trusted && !paused,
    )

    /** What no setting changes (ADR-006 §1's hard rules), in words. */
    val LOCKED: List<AutonomyRow> = listOf(
        locked(MESSAGES, "Messages", "Never sent on their own · you tap Send each time, family included"),
        locked(EMAIL, "Email", "Never sent on its own · you approve each reply"),
        locked(MONEY, "Money and payments", "Never on its own · your fingerprint each time"),
        locked(TRADING, "Trading", "Navilife holds no trading logins · approvals only, with your fingerprint"),
        locked(DOCUMENTS, "Sharing documents", "Only on your tap · your fingerprint each time"),
        locked(OTHERS, "Other people's words", "An invitation, a message or a shared link never lets Navilife do more · it asks"),
        locked(THE_REST, "Everything else Ask and Talk offer", "Moving tasks, alarms, fasts, your calendar, leave · always a card you tap"),
    )

    private fun locked(key: String, title: String, line: String) = AutonomyRow(key, title, line, locked = true, action = null, onItsOwn = false)

    fun sections(states: Map<TrustKind, TrustState>, paused: Boolean): List<AutonomySection> = listOf(
        AutonomySection(LISTS_LABEL, TrustKind.entries.map { trustRow(it, states[it] ?: TrustState(), paused) }),
        AutonomySection(LOCKED_LABEL, LOCKED),
    )

    // ---- Inbox autopilot (slice 3b-2) ----

    const val MAIL_LABEL = "Your mail"
    /** The row's key; the apps send it to the facade's `resetTrust` like any row's action, which switches Autopilot. */
    const val MAIL_AUTOPILOT = MailAutopilotRules.ENTITY_ID
    const val MAIL_AUTOPILOT_TITLE = "Inbox autopilot"
    /**
     * Quality gate slice 54: the row's line says it short (the full how-to is Mail's How it works); the old line ran to
     * forty words beside its Turn off, eleven lines on the cover screen.
     */
    const val MAIL_ON_LINE = "Tidies new mail as it arrives, a blocked sender's mail to Trash, Junk checked daily · each with Undo"
    const val MAIL_OFF_LINE = "Off · new mail stays where it lands"

    fun mailRow(mail: MailAutopilotSetting, paused: Boolean) = AutonomyRow(
        key = MAIL_AUTOPILOT,
        title = MAIL_AUTOPILOT_TITLE,
        line = when {
            mail.on && paused -> PAUSED_LINE
            mail.on -> MAIL_ON_LINE
            else -> MAIL_OFF_LINE
        },
        locked = false,
        action = if (mail.on) MailAutopilotPanelRules.TURN_OFF else MailAutopilotPanelRules.TURN_ON,
        onItsOwn = mail.on && !paused,
    )

    /** With Inbox autopilot's row in its own section, between your lists and the locked rows. */
    fun sections(states: Map<TrustKind, TrustState>, paused: Boolean, mail: MailAutopilotSetting): List<AutonomySection> = listOf(
        AutonomySection(LISTS_LABEL, TrustKind.entries.map { trustRow(it, states[it] ?: TrustState(), paused) }),
        AutonomySection(MAIL_LABEL, listOf(mailRow(mail, paused))),
        AutonomySection(LOCKED_LABEL, LOCKED),
    )

    /**
     * Promises, receipts and renewals from email, slice 3: Your mail also holds "Renewals and promises from mail"
     * ([MailFindAutoRules.row]), off until Meka turns it on; its Turn on / Turn off goes to the facade's `resetTrust`.
     */
    fun sections(
        states: Map<TrustKind, TrustState>, paused: Boolean, mail: MailAutopilotSetting, mailFinds: Boolean,
    ): List<AutonomySection> = listOf(
        AutonomySection(LISTS_LABEL, TrustKind.entries.map { trustRow(it, states[it] ?: TrustState(), paused) }),
        AutonomySection(MAIL_LABEL, listOf(mailRow(mail, paused), MailFindAutoRules.row(mailFinds, paused))),
        AutonomySection(LOCKED_LABEL, LOCKED),
    )

    fun summary(states: Map<TrustKind, TrustState>, setting: AutonomySetting, cal: LocalCalendar, nowMs: Long): String {
        val trusted = states.count { it.value.trusted }
        if (setting.paused) {
            val since = setting.pausedAtMs?.let { at ->
                val day = cal.epochDayOf(at)
                val time = LocalClock.formatMinute(cal.minuteOfDay(at))
                if (day == cal.epochDayOf(nowMs)) " since $time" else " since ${CivilDate.shortLabel(day)}"
            }.orEmpty()
            return "Paused$since · Navilife asks before everything"
        }
        return when (trusted) {
            0 -> NONE_LINE
            1 -> "Navilife does 1 thing on its own · each with Undo and in Activity"
            else -> "Navilife does $trusted things on its own · each with Undo and in Activity"
        }
    }

    fun view(states: Map<TrustKind, TrustState>, setting: AutonomySetting, cal: LocalCalendar, nowMs: Long) = AutonomyView(
        paused = setting.paused,
        summary = summary(states, setting, cal, nowMs),
        pauseButton = if (setting.paused) RESUME else PAUSE,
        sections = sections(states, setting.paused),
    )

    /**
     * With Inbox autopilot (slice 3b-2): its row in its own section. The summary still counts only your lists (Autopilot
     * is on by default and does nothing until a mail account is connected, so it would read as busy on a fresh install).
     */
    fun view(states: Map<TrustKind, TrustState>, setting: AutonomySetting, cal: LocalCalendar, nowMs: Long, mail: MailAutopilotSetting) = AutonomyView(
        paused = setting.paused,
        summary = summary(states, setting, cal, nowMs),
        pauseButton = if (setting.paused) RESUME else PAUSE,
        sections = sections(states, setting.paused, mail),
    )

    /** Slice 3 of the mail finds: with "Renewals and promises from mail" under Your mail (counted in the summary when on). */
    fun view(
        states: Map<TrustKind, TrustState>, setting: AutonomySetting, cal: LocalCalendar, nowMs: Long,
        mail: MailAutopilotSetting, mailFinds: Boolean,
    ): AutonomyView {
        val base = summary(states, setting, cal, nowMs)
        val trusted = states.count { it.value.trusted } + (if (mailFinds) 1 else 0)
        val summary = when {
            setting.paused || !mailFinds -> base
            trusted == 1 -> "Navilife does 1 thing on its own · each with Undo and in Activity"
            else -> "Navilife does $trusted things on its own · each with Undo and in Activity"
        }
        return AutonomyView(
            paused = setting.paused,
            summary = summary,
            pauseButton = if (setting.paused) RESUME else PAUSE,
            sections = sections(states, setting.paused, mail, mailFinds),
        )
    }

    /**
     * "The mic should just add it", slice 1: "Add what you ask for" leads Your lists ([DirectAddRules.row]) — on unless
     * Meka chose Ask first.
     *
     * Found and fixing, week 4, A9: the summary counts the page's **lit rows** ([lit]), so it never says "asks before
     * everything" over Add what you ask for's lit dot ("are added at once") or Inbox autopilot's, and "does 1 thing"
     * never sits over two lit rows. Paused, it is the paused line as before (every row then says it asks first).
     */
    fun view(
        states: Map<TrustKind, TrustState>, setting: AutonomySetting, cal: LocalCalendar, nowMs: Long,
        mail: MailAutopilotSetting, mailFinds: Boolean, direct: DirectAddSetting,
    ): AutonomyView {
        val v = view(states, setting, cal, nowMs, mail, mailFinds)
        val directOn = !direct.askFirst && !setting.paused
        val sections = v.sections.map { s ->
            if (s.label == LISTS_LABEL) {
                s.copy(rows = listOf(DirectAddRules.row(direct, setting.paused)) + s.rows.map { suggestedRow(it, directOn) })
            } else s
        }
        return v.copy(
            summary = if (setting.paused) v.summary else onItsOwnLine(lit(sections)),
            sections = sections,
        )
    }

    /**
     * School emails first, slice 3a: Your mail also holds "School events from the school's emails"
     * ([SchoolAutoRules.row]), on unless Meka turned it off; its Turn on / Turn off goes to the facade's `resetTrust`.
     */
    fun view(
        states: Map<TrustKind, TrustState>, setting: AutonomySetting, cal: LocalCalendar, nowMs: Long,
        mail: MailAutopilotSetting, mailFinds: Boolean, direct: DirectAddSetting, school: Boolean,
    ): AutonomyView {
        val v = view(states, setting, cal, nowMs, mail, mailFinds, direct)
        val sections = v.sections.map { s ->
            if (s.label == MAIL_LABEL) s.copy(rows = s.rows + SchoolAutoRules.row(school, setting.paused)) else s
        }
        return v.copy(
            summary = if (setting.paused) v.summary else onItsOwnLine(lit(sections)),
            sections = sections,
        )
    }

    /**
     * Found and fixing week 10, A3 (g19 1): with Add what you ask for lit ("put … on the shopping" added at once), Add a
     * task's and Add to shopping's "Asks first · …" read as the opposite. Those rows only ever cover what Obi suggests
     * from another question, so while the direct row is lit their asking lines say so: "What Obi suggests asks first ·
     * offers after 5 yeses in a row". Trusted rows, Tick off and Keep a win are as before.
     */
    const val SUGGESTS_LEAD = "What Obi suggests asks first"
    private val SUGGESTED_KINDS = setOf(TrustKind.ADD_TASK.key, TrustKind.ADD_SHOPPING.key)

    fun suggestedRow(row: AutonomyRow, directOn: Boolean): AutonomyRow =
        if (directOn && row.key in SUGGESTED_KINDS && row.line.startsWith("Asks first")) {
            row.copy(line = suggested(row.line))
        } else row

    /** "Asks first · you said keep asking" → "What Obi suggests asks first · you said keep asking". */
    fun suggested(line: String): String = SUGGESTS_LEAD + line.removePrefix("Asks first")

    /** How many rows are lit (Navilife does them on its own right now). */
    fun lit(sections: List<AutonomySection>): Int = sections.sumOf { s -> s.rows.count { it.onItsOwn } }

    /** The summary for [n] lit rows while not paused. */
    fun onItsOwnLine(n: Int): String = when (n) {
        0 -> NONE_LINE
        1 -> "Navilife does 1 thing on its own · each with Undo and in Activity"
        else -> "Navilife does $n things on its own · each with Undo and in Activity"
    }

    /**
     * Quality gate slice 54: below 420 dp (the cover screen) a row's button (Pause, Ask first, Turn off …) sits under its
     * words, lined up with them, instead of squeezing them beside it; the same width as Mail's and Calendars'.
     */
    fun actionUnder(widthDp: Float): Boolean = MailAutopilotPanelRules.stacked(widthDp)

    /** The undo bar's line after Pause / Resume. */
    fun pausedLine(paused: Boolean): String =
        if (paused) "Paused · Navilife asks before everything" else "Resumed · Navilife does what you've trusted it with again"

    /**
     * Found and fixing, week 5, A15: the line shown under the header after the last tap, or null when it would only
     * repeat the header ("Paused · Navilife asks before everything" under "Paused since 17:15 · Navilife asks before
     * everything"). A line that says something new (Resumed, a row's reset) still shows.
     */
    fun answerUnder(said: String?, summary: String): String? {
        if (said.isNullOrBlank()) return null
        fun tail(s: String) = s.substringAfter(" · ", s).trim().trimEnd('.')
        return if (tail(said) == tail(summary) || said.trim() == summary.trim()) null else said
    }

    /** The undo bar's line after a row's action, or null when [k]'s row offers none. */
    fun resetLine(k: TrustKind, before: TrustState): String? = when {
        before.trusted -> "Navilife will ask before it ${k.plural.replaceFirst(" ", "s ")} again."
        before.declined -> "Navilife may offer again after ${TrustRules.STREAK} yeses in a row."
        else -> null
    }

    /** What choosing Keep asking on a kind still earning its yeses says (A14, g17 5). */
    fun keptAskingLine(k: TrustKind): String = TrustRules.answerLine(k, yes = false)
}

/** The kill switch on a replica: one synced setting, so a pause on either device holds on both. */
class Autonomy(private val replica: Replica, private val nowMs: () -> Long) {
    fun setting(): AutonomySetting = AutonomyRules.read(replica.entity(EntityTypes.CONTEXT_MODE, AutonomyRules.ENTITY_ID)?.fields)

    fun paused(): Boolean = setting().paused

    /** Pauses or resumes. False (nothing written) when it already is. */
    fun setPaused(paused: Boolean): Boolean {
        if (setting().paused == paused) return false
        replica.commitLocal(
            EntityTypes.CONTEXT_MODE, AutonomyRules.ENTITY_ID,
            mapOf(
                AutonomyFields.PAUSED to paused.fv(),
                AutonomyFields.PAUSED_AT to (if (paused) nowMs() else 0L).fv(),
            ),
        )
        return true
    }
}

/** What Meka asked Ask or Talk about the pause switch ([AutonomyAskRules.request]). */
enum class AutonomyAsk { PAUSE, RESUME, STATUS }

/**
 * "What Navilife may do" completeness: the pause switch by voice and in Ask's field — "pause Navilife", "stop doing
 * things on your own", "resume Navilife", "is Navilife paused?" — answered and done on the device by rules, no AI and
 * no card: it is his own direct request about Navilife itself, and pausing only ever takes autonomy away (resuming puts
 * back exactly what he had trusted it with; nothing new is granted). Words that merely contain "pause" or "stop" (the
 * music, a timer, the talking) are not it. Plain, non-AI rules.
 */
object AutonomyAskRules {
    const val BUTTON = "Open What Navilife may do"
    val link: HelpLink get() = HelpLink("autonomy", HelpPlace.AUTONOMY, BUTTON)

    /** Words that make "pause" / "resume" about Navilife acting on its own, not a song or a timer. */
    private val ABOUT = listOf(
        "navilife", "everything", "on your own", "on its own", "by yourself", "by itself", "automatically",
        "automatic", "for me without asking", "without asking", "the kill switch", "autonomy",
    )

    private fun words(q: String): String = q.lowercase()
        .replace('’', '\'')
        .replace(Regex("[^a-z0-9' ]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    private fun clean(w: String): String = w
        .removePrefix("please ").removePrefix("hey navilife ").removePrefix("navilife ")
        .removeSuffix(" please").trim()

    fun request(q: String): AutonomyAsk? {
        val w = words(q)
        val t = clean(w)
        if (t.isEmpty() || t.length > 80) return null
        if (Regex("\\b(music|song|timer|podcast|video|alarm|radio|playback|reading|talking|speaking|fast)\\b").containsMatchIn(t)) return null
        // "Navilife, pause." names Navilife before the word.
        val about = ABOUT.any { w.contains(it) }
        // "is Navilife paused?", "are you paused?", "am I paused"
        if (Regex("^(is|are|am) .*\\bpaused\\b").containsMatchIn(t) && (about || t.startsWith("are you"))) return AutonomyAsk.STATUS
        if (t == "resume" || t == "unpause" || t == "un pause") return AutonomyAsk.RESUME
        if (Regex("^(resume|unpause|un pause|restart|carry on|start doing things|go back to doing things)\\b").containsMatchIn(t) && about) return AutonomyAsk.RESUME
        if (Regex("^(pause|hold off|stop doing things|stop doing anything|don't do anything|do not do anything|stop acting)\\b").containsMatchIn(t) && about) return AutonomyAsk.PAUSE
        if (Regex("^(stop|pause)\\b").containsMatchIn(t) && Regex("\\b(on your own|by yourself|automatically|without asking)\\b").containsMatchIn(t)) return AutonomyAsk.PAUSE
        if (Regex("^ask (me )?(first )?before (doing )?(everything|anything)\\b").containsMatchIn(t)) return AutonomyAsk.PAUSE
        return null
    }

    /**
     * The answer after the facade has acted: [changed] is false when it already was as asked; [view] is the page as
     * it now stands.
     */
    fun answer(ask: AutonomyAsk, changed: Boolean, view: AutonomyView): String = when (ask) {
        AutonomyAsk.PAUSE ->
            if (changed) "Paused · Navilife asks before everything until you resume. Say “resume Navilife” or tap Resume on Today."
            else view.summary.substringBefore(" · ").removePrefix("Paused").trim().let { since ->
                "Navilife is already paused${if (since.isEmpty()) "" else " $since"} · it asks before everything."
            }
        AutonomyAsk.RESUME ->
            if (changed) "Resumed · ${view.summary}."
            else "Navilife isn't paused · ${view.summary}."
        AutonomyAsk.STATUS ->
            if (view.paused) "Yes · ${view.summary}. Say “resume Navilife” to carry on."
            else "No · ${view.summary}."
    }
}
