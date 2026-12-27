package os.meka.core.domain

import os.meka.core.sync.FieldValue
import os.meka.core.sync.Replica
import os.meka.core.sync.fv

/**
 * Ada plans with you, part 3 slice 1 (Meka 2026-10-21 19:54: "agents re agentic AI"): **Obi is working on**, the one
 * place that lists what Obi keeps an eye on for him. This slice is the standing errands he runs without being asked,
 * each switchable and synced: the **Renewals watcher** (his radar: four weeks ahead he asks whether to keep it or look
 * around), the **Birthday keeper** (Gifts: a heads-up ten days ahead with the ideas he noted) and the **Follow-up
 * chaser** (Waiting for: when a chase is due). Each is a card with "What I did" and, when there is one, "What I need from
 * you", and a way to the screen that holds it. Rules on the device, no AI, nothing sent, booked or bought: Obi only
 * says; every send stays a card for his tap. Errands he is asked for ("find someone to service the boiler") are the
 * next slices, on the server.
 */
enum class StandingErrand(val code: String, val title: String, val about: String, val place: HelpPlace, val openLabel: String) {
    RENEWALS("renewals", "Renewals watcher", "Your renewals, MOT and subscriptions: a word four weeks ahead", HelpPlace.LISTS, "Open Renewals"),
    BIRTHDAYS("birthdays", "Birthday keeper", "Birthdays and anniversaries: a heads-up ten days ahead with your gift ideas", HelpPlace.GIFTS, "Open Gifts"),
    FOLLOW_UPS("follow_ups", "Follow-up chaser", "Things you're waiting on: a word when it's time to chase", HelpPlace.LISTS, "Open Waiting for"),
    /** Part 3 slice 2: today's mail autopilot, reported here (what was tidied, what waits for his Approve or reply). */
    INBOX("inbox", "Inbox keeper", "Your mail: what Obi tidied today and what needs you", HelpPlace.MAIL, "Open Mail"),
    /** Part 3 slice 2: the children's next seven days from School, their club sessions and fees (Kids → THIS WEEK). */
    SCHOOL("school", "School & clubs", "School dates, kit, club sessions and fees in the next 7 days", HelpPlace.KIDS, "Open Kids"),
    ;

    companion object {
        fun of(code: String?): StandingErrand? = entries.firstOrNull { it.code == code?.trim() }
    }
}

/** One card: what Obi did ([did]) and, when he needs something, what ([need], lit). */
data class WorkingOnCard(
    val errand: StandingErrand,
    val did: String,
    val need: String?,
    /** What a screen reader and Obi say for the card. */
    val spoken: String,
) {
    val title: String get() = errand.title
    val needsYou: Boolean get() = need != null
}

/** A standing errand's switch: on or off, with its line and the button's words. */
data class WorkingOnSwitch(val errand: StandingErrand, val on: Boolean) {
    val line: String get() = if (on) errand.about else "Off · Obi isn't watching this"
    val action: String get() = if (on) WorkingOnRules.TURN_OFF else WorkingOnRules.TURN_ON
}

data class WorkingOnView(
    val cards: List<WorkingOnCard>,
    val switches: List<WorkingOnSwitch>,
    /** "Keeping an eye on 3 things · 2 need you". */
    val summary: String,
    /** Part 3 slice 4: the errands he asked Obi for ([ObiJobRules.rows]), needing him first. */
    val jobs: List<ObiJobRow> = emptyList(),
    /** Obi on calls, slice 2a: CALLS FOR YOU, the call cards ([BookingCallRules.rows]), open ones first. */
    val calls: List<BookingCallRow> = emptyList(),
) {
    val needCount: Int get() = cards.count { it.needsYou } + jobs.count { it.needsYou } + calls.count { it.needsYou }
    val isEmpty: Boolean get() = cards.isEmpty() && jobs.isEmpty() && calls.isEmpty()
    /**
     * Walk-through 2026-12-27 A3 (g14 1: "Nothing asked yet / Try 'find someone to service the boiler'" under the errands
     * while Obi held or had finished a call he asked for, below "1 needs you" or "1 call finished"): the errands' empty
     * card shows only when he has asked Obi for nothing at all, no errand and no call card. A call he asked for through
     * Ask is something asked, so the card goes and the page says one thing.
     */
    val showsNothingAsked: Boolean get() = jobs.isEmpty() && calls.isEmpty()
    /** Errands he asked for that are still open (Stop shows). */
    val openJobs: Int get() = jobs.count { it.canStop }
    /**
     * Found and fixing, week 9, A4 (g12 4: the Follow-up chaser named twice on one screen, its card and then its row in
     * Standing errands): the rows the Standing errands card lists, the errands with no card above. An errand with a card
     * carries its own Turn off on that card ([cardSwitch]), so each errand is named once on the page; when every errand
     * has a card the Standing errands heading and card go.
     */
    val listed: List<WorkingOnSwitch> get() = switches.filter { s -> cards.none { it.errand == s.errand } }
    /** The Turn off a card carries (its errand is on, or it would have no card). */
    fun cardSwitch(c: WorkingOnCard): WorkingOnSwitch = switches.firstOrNull { it.errand == c.errand } ?: WorkingOnSwitch(c.errand, true)

    companion object {
        val EMPTY = WorkingOnView(emptyList(), StandingErrand.entries.map { WorkingOnSwitch(it, true) }, WorkingOnRules.emptyLine(StandingErrand.entries.size))
    }
}

/** The synced switches: absent means on. */
data class WorkingOnSetting(val off: Set<StandingErrand> = emptySet()) {
    fun isOn(e: StandingErrand): Boolean = e !in off
}

object WorkingOnRules {
    const val ENTITY_ID = "standing_errands"
    const val TITLE = "Obi is working on"
    const val ROW_LINE = "Renewals, birthdays, follow-ups, mail and school he keeps an eye on"
    /**
     * The page's help, behind the title's ⓘ (found and fixing, week 8, A15: it was three paragraphs open on the page,
     * one under the title, one over the errands and one over the calls). The one place the page says he never sends,
     * books or buys (walk-through 2026-11-22 A15: the sheet, the errands and the drafts don't).
     */
    const val HELP = "Obi works on each errand you ask for step by step and keeps an eye on the standing ones. He comes back when he " +
        "needs you, and never sends, books or buys anything without your tap. On calls: " + BookingCallRules.INTRO
    /**
     * Walk-through 2026-11-15 A8: with errands on and nothing yet for them, the head says they're on ("3 standing
     * errands on · nothing for them to watch yet · …") rather than "Nothing to keep an eye on yet" over their Turn off.
     */
    fun emptyLine(on: Int): String =
        if (on <= 0) ALL_OFF_LINE
        else "${plural(on, "standing errand")} on · nothing for them to watch yet"
    const val ALL_OFF_LINE = "Every standing errand is off · turn one on below"
    const val SWITCHES = "Standing errands"
    const val TURN_OFF = "Turn off"
    const val TURN_ON = "Turn on"
    /** The heading over the standing errands' cards, under the errands he asked for (part 3 slice 4). */
    const val WATCHING = "What Obi keeps an eye on"
    const val DID = "What I did"
    const val NEED = "What I need from you"

    /** A renewal comes up this many days ahead (the board: "reminds 4 weeks ahead"). */
    const val RENEWAL_AHEAD = 28L
    /** A birthday comes up this many days ahead (the board: "a heads-up 10 days ahead"). */
    const val BIRTHDAY_AHEAD = 10L
    /** Ask's lines: a head and up to two per errand. */
    /** At most this many errands he asked for go in Ask's lines (part 3 slice 4). */
    const val ASK_JOBS = 5
    const val ASK_MAX = 1 + 5 * 2 + ASK_JOBS

    private const val OFF = "off"

    fun read(fields: Map<String, FieldValue>?): WorkingOnSetting =
        WorkingOnSetting(StandingErrand.entries.filter { fields?.get(it.code)?.textOrNull == OFF }.toSet())

    private fun plural(n: Int, one: String, many: String = one + "s") = "${SpeechRules.grouped(n.toLong())} ${if (n == 1) one else many}"
    private fun tidy(s: String) = s.replace(Regex("""\s+"""), " ").trim()

    /** The Renewals watcher's card: null when the radar is empty. */
    fun renewals(v: RenewalsView, today: Long): WorkingOnCard? {
        val all = v.all
        if (all.isEmpty()) return null
        val first = all.minWith(compareBy<RenewalItem> { it.dueDay }.thenBy { it.title.lowercase() })
        fun says(i: RenewalItem) = "${tidy(i.title)} ${if (i.dueDay < today) "was due" else RenewalRules.verb(i.kind)} ${RenewalRules.dayWord(i.dueDay, today)}"
        // What needs him: one in Needs you first (overdue, cancel-by), else the soonest within four weeks.
        val soon = v.attention.firstOrNull() ?: all.filter { it.dueDay <= today + RENEWAL_AHEAD }.minByOrNull { it.dueDay }
        // Walk-through 2026-11-08 A29 (said twice): when the need line names the next renewal, the did line stops at the
        // count, so "Home insurance renews Thu 5 Nov" isn't under both What I did and What I need from you.
        val did = "Watching ${plural(all.size, "renewal")}" + if (soon?.id == first.id) "" else " · next: ${says(first)}"
        val need = soon?.let { i ->
            val cancel = i.cancelByDay?.takeIf { it >= today && i.dueDay >= today }
            when {
                i.dueDay < today -> "${says(i)} · mark it done, or move the date?"
                cancel != null -> "${says(i)} · cancel by ${RenewalRules.dayWord(cancel, today)} if you're not keeping it"
                else -> "${says(i)} · keep it, or look around first?"
            }
        }
        return card(StandingErrand.RENEWALS, did, need)
    }

    /** The Birthday keeper's card: null when Gifts is empty. */
    fun birthdays(v: GiftsView, today: Long): WorkingOnCard? {
        if (v.rows.isEmpty()) return null
        val soon = v.rows.filter { r -> !r.sorted && r.day != null && r.day - today in 0..BIRTHDAY_AHEAD }
        val first = soon.firstOrNull()
        if (first == null) {
            val next = v.rows.first()
            val did = "Keeping ${plural(v.rows.size, "birthday or anniversary", "birthdays and anniversaries")} · next: ${tidy(next.title)}, ${next.line}"
            return card(StandingErrand.BIRTHDAYS, did, null)
        }
        val ideas = if (first.ideas.isEmpty()) "no gift ideas yet" else "${plural(first.ideas.size, "gift idea")} noted"
        val more = (soon.size - 1).takeIf { it > 0 }?.let { " · and $it more soon" }.orEmpty()
        val did = "${tidy(first.title)} · ${first.line} · $ideas$more"
        val note = first.note.replaceFirstChar { it.lowercase() }
        val need = when {
            first.day == today -> "It's today · send your wishes"
            first.ideas.isEmpty() -> "Pick a gift · $note"
            else -> "Choose from your ideas · $note"
        }
        return card(StandingErrand.BIRTHDAYS, did, need)
    }

    /** The Follow-up chaser's card: null when nothing is in Waiting for. */
    fun followUps(waiting: List<WaitingItem>, today: Long): WorkingOnCard? {
        if (waiting.isEmpty()) return null
        val due = waiting.filter { it.state == DueState.DUE }
        val nextChase = waiting.mapNotNull { it.chaseDay }.filter { it > today }.minOrNull()
        // Walk-through 2026-11-08 A28 (the chaser card wrapping early): with a chase due the need line says it, so the did
        // line stops at the count ("· 2 to chase now" said it twice and held "to chase now" down a line), and the need line
        // leads with who to chase ("Chase Casey: The drill back"), short enough to sit on one line of the cover screen.
        val tail = when {
            due.isNotEmpty() -> ""
            nextChase != null -> " · next chase ${RenewalRules.dayWord(nextChase, today)}"
            else -> " · no chase dates set"
        }
        val did = "Waiting on ${plural(waiting.size, "thing")} for you$tail"
        val need = due.firstOrNull()?.let { w ->
            val who = w.who?.let { tidy(it) }?.takeIf { it.isNotEmpty() }
            (if (who != null) "Chase $who: ${tidy(w.title)}" else "Chase: ${tidy(w.title)}") +
                ((due.size - 1).takeIf { it > 0 }?.let { " · and $it more" }.orEmpty())
        }
        return card(StandingErrand.FOLLOW_UPS, did, need)
    }

    /**
     * Part 3 slice 2, the **Inbox keeper**: today's mail autopilot, reported here. What he did: the new mail tidied
     * today and this week (not the clean-up, not Junk, not undone) and how many accounts Navilife reads. What it needs:
     * a clean-up, Mark read or Empty Junk waiting for his Approve, else the emails the server sorted as needing him
     * (counts only: senders and subjects are untrusted and stay on their card), else the accounts Navilife can't read.
     * Null while no mail is connected and nothing was ever tidied.
     */
    fun inbox(
        tidies: List<MailTidyBatch>,
        backlogs: List<MailBacklog>,
        accounts: List<MailAccountFacts>?,
        needs: MailNeedsCard?,
        nowMs: Long,
        cal: LocalCalendar,
    ): WorkingOnCard? {
        val mail = accounts.orEmpty().filter { MailProviders.isMail(it.provider) }
        val fresh = tidies.filter { !it.backlog && !it.junk && it.undoneAtMs == null }
        if (mail.isEmpty() && fresh.isEmpty() && backlogs.isEmpty() && needs == null) return null
        val today = cal.epochDayOf(nowMs)
        val todayN = fresh.filter { cal.epochDayOf(it.atMs) == today }.sumOf { it.count }
        val weekN = fresh.filter { today - cal.epochDayOf(it.atMs) in 0L..6L }.sumOf { it.count }
        val tidied = when {
            todayN > 0 -> "Tidied ${plural(todayN, "email")} today" + if (weekN > todayN) " · ${SpeechRules.grouped(weekN.toLong())} this week" else ""
            weekN > 0 -> "Nothing to tidy yet today · ${plural(weekN, "email")} this week"
            else -> "Nothing tidied yet"
        }
        val read = mail.count { !MailHealthRules.unreadable(it, nowMs) }
        val reading = if (mail.isEmpty()) "" else " · reading $read of ${plural(mail.size, "account")}"
        val approve = MailBacklogRules.cards(backlogs, false, nowMs).size
        val unreadable = MailHealthRules.unreadableNames(mail, nowMs)
        val need = when {
            approve > 0 -> "${plural(approve, "mail clean-up")} ${if (approve == 1) "waits" else "wait"} for your Approve in Needs you"
            needs != null && needs.rows.isNotEmpty() -> "${needs.headline} · in Needs you"
            unreadable != null -> "I can't read $unreadable yet · Mail says why"
            else -> null
        }
        return card(StandingErrand.INBOX, tidied + reading, need)
    }

    /** Within this many days a school date to pay, sign or send back needs him (Kids' THIS WEEK is 7 days). */
    const val SCHOOL_AHEAD = 7L

    /**
     * Part 3 slice 2, **School & clubs**: the children's next seven days as Kids → THIS WEEK has them (School's days
     * off, dates and weekly kit, their club sessions, their fees), with the first thing named. What it needs: a
     * week-ahead cover question ("off Mon 27 Oct · who's covering?") first, else a school date to pay, sign or send
     * back within the week. All his own typed lines or his calendar's; a club session's title is the calendar's words,
     * so it is never quoted here. Null with no children in About you.
     */
    fun school(week: KidWeek?, covers: List<SchoolCover>, items: List<SchoolItem>, today: Long): WorkingOnCard? {
        if (week == null && covers.isEmpty()) return null
        val first = week?.days?.firstOrNull()?.let { d -> d.items.firstOrNull { !it.fromCalendar }?.let { "${d.label}, ${tidy(it.text)}" } }
        val did = when {
            week == null || week.isEmpty -> "Nothing for the children in the next 7 days"
            first != null -> "${week.line} · next: $first"
            else -> week.line
        }
        val cover = covers.firstOrNull()
        val due = items.filter { it.kind == SchoolKind.DAY && it.startDay in today..today + SCHOOL_AHEAD && SchoolRules.isDue(it.title) }
            .minWithOrNull(compareBy<SchoolItem> { it.startDay }.thenBy { it.addedAtMs })
        val need = when {
            cover != null -> "${tidy(cover.title)} · ${tidy(cover.question)}"
            due != null -> (if (due.who.isEmpty()) "" else "${due.who}: ") + "${tidy(due.title)} ${RenewalRules.dayWord(due.startDay, today)} · pay, sign or send it back by then"
            else -> null
        }
        return card(StandingErrand.SCHOOL, did, need)
    }

    private fun card(e: StandingErrand, did: String, need: String?) =
        WorkingOnCard(e, did, need, listOfNotNull(e.title, did, need?.let { "Needs you: $it" }).joinToString(". "))

    /** The pane: the errands that are on and have something, those needing him first; every switch underneath. */
    fun view(
        setting: WorkingOnSetting, renewals: RenewalsView, gifts: GiftsView, waiting: List<WaitingItem>, today: Long,
        inbox: WorkingOnCard? = null, school: WorkingOnCard? = null, jobs: List<ObiJobRow> = emptyList(),
        calls: List<BookingCallRow> = emptyList(),
    ): WorkingOnView {
        val cards = StandingErrand.entries.filter { setting.isOn(it) }.mapNotNull { e ->
            when (e) {
                StandingErrand.RENEWALS -> renewals(renewals, today)
                StandingErrand.BIRTHDAYS -> birthdays(gifts, today)
                StandingErrand.FOLLOW_UPS -> followUps(waiting, today)
                StandingErrand.INBOX -> inbox
                StandingErrand.SCHOOL -> school
            }
        }.sortedBy { if (it.needsYou) 0 else 1 }
        val switches = StandingErrand.entries.map { WorkingOnSwitch(it, setting.isOn(it)) }
        val need = cards.count { it.needsYou } + jobs.count { it.needsYou } + calls.count { it.needsYou }
        // Obi on calls, slice 2a: open call cards are counted after the errands.
        val openCalls = calls.count { it.canCancel }
        val callsPart = if (openCalls > 0) " · ${plural(openCalls, "call card")}" else ""
        val open = jobs.count { it.canStop }
        // Week 5's walk-through (A13, 2026-11-23): a call that wasn't booked but can be tried again (they offered
        // another time) leaves him a choice, so the head says "not booked", never "nothing needs you" over Try again.
        val notBooked = calls.count { it.canTryAgain && !it.needsYou }
        // Week 9's walk-through (A4, g12 3): a stopped or finished errand keeps its card, so the head counts it too;
        // "On 2 errands for you" over three cards read as one missing. "On 2 errands for you · 1 stopped · …".
        val ended = jobs.filter { !it.canStop }
        val stopped = ended.count { it.status == STOPPED_STATUS }
        val endedWords = listOfNotNull(
            (ended.size - stopped).takeIf { it > 0 }?.let { "$it done" },
            stopped.takeIf { it > 0 }?.let { "$it stopped" },
        )
        val endedPart = endedWords.joinToString("") { " · $it" }
        val needs = when {
            need > 0 -> " · $need need${if (need == 1) "s" else ""} you"
            notBooked > 0 -> " · ${plural(notBooked, "call")} not booked"
            else -> " · nothing needs you"
        }
        // Walk-through A22 (2026-11-14): a finished call's card (not booked, Try again) still shows, so the head never
        // says there's nothing to keep an eye on over it.
        val summary = when {
            switches.none { it.on } && open == 0 && calls.isEmpty() && ended.isEmpty() -> ALL_OFF_LINE
            cards.isEmpty() && open == 0 && calls.isEmpty() && ended.isEmpty() -> emptyLine(switches.count { it.on })
            cards.isEmpty() && open == 0 && calls.isEmpty() -> "${endedHead(ended.size, endedWords)}$needs"
            cards.isEmpty() && open == 0 && openCalls == 0 && need == 0 && notBooked == calls.size ->
                "${plural(calls.size, "call")} finished · not booked · ${BookingCallRules.TRY_AGAIN_HINT}"
            cards.isEmpty() && open == 0 && openCalls == 0 -> "${plural(calls.size, "call")} finished$needs"
            cards.isEmpty() && open == 0 -> "Holding ${plural(openCalls, "call card")} for you$needs"
            cards.isEmpty() -> "On ${plural(open, "errand")} for you$endedPart$callsPart$needs"
            open == 0 && ended.isNotEmpty() ->
                "Keeping an eye on ${plural(cards.size, "thing")} · ${endedHead(ended.size, endedWords)}$callsPart$needs"
            open == 0 -> "Keeping an eye on ${plural(cards.size, "thing")}$callsPart$needs"
            else -> "Keeping an eye on ${plural(cards.size, "thing")} · on ${plural(open, "errand")}$endedPart$callsPart$needs"
        }
        return WorkingOnView(cards, switches, summary, jobs, calls)
    }

    /** [ObiJobRules]' status for a stopped errand. */
    private const val STOPPED_STATUS = "Stopped"

    /** "1 errand stopped", "2 errands done", "2 errands · 1 done, 1 stopped" (week 9's walk-through, A4). */
    private fun endedHead(n: Int, words: List<String>): String =
        if (words.size == 1) "${plural(n, "errand")} ${words.single().substringAfter(' ')}"
        else "${plural(n, "errand")} · ${words.joinToString(", ")}"

    /** Ask → Daily's row: "2 need you" (lit), "Watching 3 things", "All off"; null (the fixed words) with nothing to watch. */
    fun dailyLine(v: WorkingOnView): DailyLine? = when {
        v.switches.none { it.on } && v.openJobs == 0 && v.needCount == 0 -> DailyLine("All off", false)
        v.needCount > 0 -> DailyLine("${v.needCount} need${if (v.needCount == 1) "s" else ""} you", true)
        v.cards.isNotEmpty() -> DailyLine("Watching ${plural(v.cards.size, "thing")}", false)
        v.openJobs > 0 -> DailyLine("On ${plural(v.openJobs, "errand")}", false)
        else -> null
    }

    private val ASKED = Regex(
        """\b(what are you (working on|doing|up to|keeping an eye on)|what('re| are) you (working on|watching)|working on for me|""" +
            """standing errands?|keeping an eye on|what (did|have) you (find|found)|errands? (i|you) asked( you)? for|renewals watcher|birthday keeper|follow-?up chaser|what's obi (doing|working on))\b""",
    )

    /** Whether [q] asks what Obi is working on (then every line goes, else the head alone). */
    fun asked(q: String): Boolean = ASKED.containsMatchIn(q.lowercase())

    /**
     * Ask's `working_on` lines: "Obi is working on · 3 standing errands on · 2 need you", then per errand "Renewals
     * watcher · Watching 6 renewals · next: … · needs you: …" and "Birthday keeper · off". Nothing at all while there is
     * nothing to watch and every errand is on; the head alone when not [full].
     */
    fun askLines(v: WorkingOnView, full: Boolean): List<String> {
        val off = v.switches.filter { !it.on }
        if (v.cards.isEmpty() && off.isEmpty() && v.jobs.isEmpty()) return emptyList()
        val on = v.switches.count { it.on }
        val head = "$TITLE · ${plural(on, "standing errand")} on" +
            (if (v.jobs.isNotEmpty()) " · ${plural(v.openJobs, "errand")} he asked for open" else "") +
            if (v.cards.isEmpty() && v.jobs.isEmpty()) " · nothing to watch yet" else if (v.needCount > 0) " · ${v.needCount} need${if (v.needCount == 1) "s" else ""} you" else " · nothing needs you"
        if (!full) return listOf(head)
        val lines = ObiJobRules.askLines(v.jobs, ASK_JOBS) +
            v.cards.map { c -> listOfNotNull(c.title, c.did, c.need?.let { "needs you: $it" }).joinToString(" · ") } +
            off.map { "${it.errand.title} · off" }
        return (listOf(head) + lines).take(ASK_MAX)
    }

    /**
     * Whether [askLines] (full) carry what Obi found on the web for an errand (what he found, the question, a draft):
     * other people's words, so the question's cards pass the gate as untrusted ones do (ADR-006).
     */
    fun fromWeb(v: WorkingOnView, full: Boolean): Boolean =
        full && v.jobs.take(ASK_JOBS).any { it.found || it.need != null || it.draft != null }
}

/** The switches, synced (one entity, id [WorkingOnRules.ENTITY_ID]). */
class WorkingOnSettings(private val replica: Replica) {
    fun setting(): WorkingOnSetting = WorkingOnRules.read(replica.entity(EntityTypes.CONTEXT_MODE, WorkingOnRules.ENTITY_ID)?.fields)

    /** False (nothing written) when it's already so. */
    fun set(e: StandingErrand, on: Boolean): Boolean {
        if (setting().isOn(e) == on) return false
        replica.commitLocal(EntityTypes.CONTEXT_MODE, WorkingOnRules.ENTITY_ID, mapOf(e.code to (if (on) "on" else "off").fv()))
        return true
    }
}
