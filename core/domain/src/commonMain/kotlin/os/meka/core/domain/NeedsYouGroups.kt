package os.meka.core.domain

/**
 * Needs you grouped and folding (APPROVED by Meka 2026-11-10 21:51, `docs/design/needs-you/needs-you-grouped.dc.html`),
 * non-AI and pure: every section is one box with an icon, a title, a count and a one-line peek, tapped to open or close.
 * To decide and Messages start open, the rest closed; Navilife remembers what he left open; Open all / Close all sits at
 * the top; a filter chip opens just its groups; long groups show [PAGE_SIZE] a page with "1–5 of 14" and ‹ ›.
 * Nothing here sends, marks or answers anything: it only says what is open and what a closed box says.
 */
enum class NeedsYouGroup(
    /** The id kept on the device for what he left open. */
    val id: String,
    val title: String,
    val openByDefault: Boolean,
    /** A 24-unit stroke path, drawn the same on the Fold and the Mac (the mockup's icons). */
    val path: String,
) {
    /**
     * School emails first, slice 1b (Meka 2026-11-24): the children's school's emails ([SchoolNeedsRules]), first on
     * the page and open until he closes it.
     */
    SCHOOL("school", "From the school", true, "M2 9l10-5 10 5-10 5zM6 11v5c0 1.7 2.7 3 6 3s6-1.3 6-3v-5M22 9v6"),
    DECIDE("decide", "To decide", true, "M12 8v5M12 16.5v.5M12 3l9 16H3z"),
    MESSAGES("msgs", "Messages", true, "M21 12a8 8 0 0 1-11.6 7.1L4 20l1-4.6A8 8 0 1 1 21 12z"),
    FYI("fyi", "FYI", false, "M12 16v-4M12 8h.01M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18z"),
    CHATS("chats", "Group chats", false, "M17 20v-2a4 4 0 0 0-4-4H7a4 4 0 0 0-4 4v2M10 10a4 4 0 1 0 0-8 4 4 0 0 0 0 8zM21 20v-2a4 4 0 0 0-3-3.9"),
    MAIL("mail", "Mail to answer", false, "M4 6h16v12H4zM4 7l8 6 8-6"),
    /**
     * Walk-through 2026-12-06, A3: the possible scams waiting on him ([MailScamListRules]) had their rows inside the
     * green-bin Mail tidied today box, under a heading that says they were dealt with, while the header, the Mail chip
     * and the foot counted them as waiting. They are their own box now, with a warning icon in the critical ink,
     * between Mail to answer and the renewals.
     */
    SCAMS("scams", MailScamListRules.TITLE, false, "M12 3l8 3v6c0 4.5-3.4 8.2-8 9-4.6-.8-8-4.5-8-9V6zM12 8v4M12 15.5v.5"),
    RENEWALS("renew", "Renewals found in mail", false, "M21 12a9 9 0 1 1-3-6.7L21 8M21 3v5h-5"),
    TIDIED("tidy", "Mail tidied today", false, "M3 6h18M8 6V4h8v2M6 6l1 14h10l1-14"),
}

/** A box's head: its title, the count in its badge, the peek under the title and what a screen reader says. */
data class NeedsYouGroupHead(
    val group: NeedsYouGroup,
    val title: String,
    /** "4"; empty when the group has nothing to count. */
    val count: String,
    /** Closed: what is inside in one line. Open: nothing (the pager at the box's foot says "1–5 of 14"). */
    val peek: String,
    val open: Boolean,
    val spoken: String,
)

/** One page of a long group: rows [from] until [to] of [total]; [label] is "1–5 of 14", empty when one page holds all. */
data class NeedsYouPage(val page: Int, val pages: Int, val from: Int, val to: Int, val total: Int, val label: String) {
    val hasPrev: Boolean get() = page > 0
    val hasNext: Boolean get() = page < pages - 1
    /** A dot per page while there are few enough to read (All tidied mail can run to 30 pages: the label says it then). */
    val showDots: Boolean get() = pages <= MAX_DOTS
    companion object { const val MAX_DOTS = 12 }
    fun <T> of(rows: List<T>): List<T> = rows.subList(from.coerceAtMost(rows.size), to.coerceAtMost(rows.size))
}

/**
 * Slice 2b: one email in the Mail to answer box, as the mockup draws it: the sender and when on the first line, the
 * subject under it; [flag] "Possible scam" (critical) on a possible scam. Tapped, Reply · Done · Task · More unfold under it.
 */
data class NeedsYouMailRow(
    val id: String,
    val from: String,
    val time: String,
    val subject: String,
    val flag: String?,
    val spoken: String,
    /** School emails first, slice 2b: a school email's summary card under the subject ([MailNeedsRow.summary]); else empty. */
    val summary: List<SchoolSummaryLine> = emptyList(),
)

/**
 * Slice 4 (the Mac): what each group holds, in plain counts and names, so the Mac builds the same box heads and the same
 * groups as the Fold from one rule ([NeedsYouGroupRules.present], [NeedsYouGroupRules.headOf]). Nothing in it is a
 * message's words beyond the names and lines the heads already show.
 */
data class NeedsYouGroupFacts(
    /** Approvals + requests outside a chat + school / date-night / appointment asks + the stack's cards. */
    val decideCount: Int,
    /** [NeedsYouGroupRules.decidePeekOf]'s line. */
    val decidePeek: String,
    /** [NeedsYouGroupRules.afterWorkFoot], or null. */
    val afterWorkFoot: String?,
    /** The chats waiting on a reply, by title, in their order. */
    val messages: List<String>,
    /** The chats needing nothing, by title. */
    val fyi: List<String>,
    /** Group digests + Discord channels. */
    val chatsCount: Int,
    val chatsPeek: String,
    /** The ten-minute inbox (due or running), the emails that need him or chases. */
    val mailAny: Boolean,
    val mailCount: Int,
    val mailPeek: String,
    /** How many mail rows page in the box (0 while the ten-minute inbox runs). */
    val mailRows: Int,
    /** The renewals read from mail, by name; null when there is no card. */
    val renewals: List<String>?,
    /** Today's tidies, the archived log or the unopened offer. */
    val tidiedAny: Boolean,
    val tidiedCount: Int,
    val tidiedPeek: String,
    /** School emails first, slice 1b: the school's emails waiting ([SchoolNeedsRules.split]) and their peek. */
    val schoolCount: Int,
    val schoolPeek: String,
    /** Walk-through 2026-12-06 A3: the possible scams waiting ([MailScamListRules.card]) and their peek. */
    val scamCount: Int = 0,
    val scamPeek: String = "",
)

object NeedsYouGroupRules {
    const val PAGE_SIZE = 5
    const val OPEN_ALL = "Open all"
    const val CLOSE_ALL = "Close all"
    /** Walk-through 2026-12-01 A20: it said "Nothing here needs a reply", what FYI and its closed peek already say. */
    const val FYI_LEAD = "Tick each one once you've seen it"
    const val CLEAR_ALL = "Clear all"
    const val FYI_PEEK = "No reply needed"
    const val RENEWALS_PEEK = "nothing added until you tap Add"

    /**
     * A card's own title inside a group's box: none, as the box's head already names it (walk-through 2026-11-22, A15:
     * "Renewals found in mail" sat straight over "RENEWALS FROM YOUR MAIL"); a card on its own keeps its title.
     */
    fun cardTitle(title: String, boxed: Boolean): String? = title.takeUnless { boxed }
    const val LISTS_TITLE = "From your lists"
    // Meka 2026-11-18 23:34: the foot hint ("Tap a heading to open or close it · …") was a note on the mockup, not app
    // text, so it is gone from both apps.

    /** The groups open before he has opened or closed any: To decide and Messages. */
    val DEFAULT_OPEN: Set<NeedsYouGroup> = NeedsYouGroup.entries.filter { it.openByDefault }.toSet()

    /** The chip's groups: Decide → From the school and To decide; Reply → Messages; FYI → FYI and Group chats; Mail → the four mail boxes. */
    fun shows(filter: NeedsYouFilter, group: NeedsYouGroup): Boolean = when (filter) {
        NeedsYouFilter.ALL -> true
        // School emails first, slice 1b: the school's box sits with To decide (the same column on the open Fold), so
        // the Decide chip counts and shows both.
        NeedsYouFilter.DECIDE -> group == NeedsYouGroup.DECIDE || group == NeedsYouGroup.SCHOOL
        NeedsYouFilter.REPLY -> group == NeedsYouGroup.MESSAGES
        NeedsYouFilter.FYI -> group == NeedsYouGroup.FYI || group == NeedsYouGroup.CHATS
        NeedsYouFilter.MAIL -> group == NeedsYouGroup.MAIL || group == NeedsYouGroup.SCAMS || group == NeedsYouGroup.RENEWALS ||
            group == NeedsYouGroup.TIDIED
    }

    /**
     * The open Fold's column for [group] (slice 3): To decide and Messages on the left; FYI, Group chats and the three
     * mail boxes on the right, so a chip's groups (FYI → FYI and Group chats) open side by side in one column.
     */
    fun side(group: NeedsYouGroup): NeedsYouPart = when (group) {
        NeedsYouGroup.SCHOOL, NeedsYouGroup.DECIDE, NeedsYouGroup.MESSAGES -> NeedsYouPart.LEFT
        NeedsYouGroup.FYI, NeedsYouGroup.CHATS, NeedsYouGroup.MAIL, NeedsYouGroup.SCAMS, NeedsYouGroup.RENEWALS,
        NeedsYouGroup.TIDIED -> NeedsYouPart.RIGHT
    }

    /** Whether [group]'s box draws in [part]: the whole page holds every group, a column only its side's. */
    fun inPart(part: NeedsYouPart, group: NeedsYouGroup): Boolean = part == NeedsYouPart.ALL || side(group) == part

    fun toggle(open: Set<NeedsYouGroup>, group: NeedsYouGroup): Set<NeedsYouGroup> =
        if (group in open) open - group else open + group

    /** Picking a chip other than All opens every group it shows, so its list is there at once (the mockup). */
    fun pick(open: Set<NeedsYouGroup>, filter: NeedsYouFilter): Set<NeedsYouGroup> =
        if (filter == NeedsYouFilter.ALL) open else open + NeedsYouGroup.entries.filter { shows(filter, it) }

    /** "Close all" while any shown group is open, else "Open all". */
    fun allLabel(open: Set<NeedsYouGroup>, shown: List<NeedsYouGroup>): String =
        if (shown.any { it in open }) CLOSE_ALL else OPEN_ALL

    /** Open all opens every shown group; Close all closes them (groups not shown keep their state). */
    fun all(open: Set<NeedsYouGroup>, shown: List<NeedsYouGroup>): Set<NeedsYouGroup> =
        if (shown.any { it in open }) open - shown.toSet() else open + shown

    /**
     * What is kept on the device: the open groups' ids, comma separated ("" = all closed). From the school came later
     * than the others, so a closed one is kept as [SCHOOL_CLOSED]: what an older app saved (no word on it) opens it.
     */
    fun encode(open: Set<NeedsYouGroup>): String =
        (NeedsYouGroup.entries.filter { it in open }.map { it.id } + listOfNotNull(SCHOOL_CLOSED.takeIf { NeedsYouGroup.SCHOOL !in open }))
            .joinToString(",")

    const val SCHOOL_CLOSED = "school-closed"

    /** What he left open; [DEFAULT_OPEN] before he has opened or closed anything (null). Unknown ids are skipped. */
    fun decode(saved: String?): Set<NeedsYouGroup> {
        if (saved == null) return DEFAULT_OPEN
        val ids = saved.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        val school = if (NeedsYouGroup.SCHOOL.id !in ids && SCHOOL_CLOSED !in ids) setOf(NeedsYouGroup.SCHOOL) else emptySet()
        return NeedsYouGroup.entries.filter { it.id in ids }.toSet() + school
    }

    /** The page [page] of [total] rows, [PAGE_SIZE] a page, clamped to the pages there are. */
    fun page(total: Int, page: Int, size: Int = PAGE_SIZE): NeedsYouPage {
        val n = total.coerceAtLeast(0)
        val pages = maxOf(1, (n + size - 1) / size)
        val p = page.coerceIn(0, pages - 1)
        val from = p * size
        val to = minOf(n, from + size)
        val label = if (n > size) "${from + 1}–$to of $n" else ""
        return NeedsYouPage(p, pages, from, to, n, label)
    }

    /** "Alex, Card game testing, Sam, Jo": the first [max] names, "+ 2 more" after them. */
    fun names(names: List<String>, max: Int = 4): String {
        val shown = names.map { it.trim() }.filter { it.isNotEmpty() }
        if (shown.isEmpty()) return ""
        val head = shown.take(max).joinToString(", ")
        return if (shown.size > max) "$head + ${shown.size - max} more" else head
    }

    /** "1 approval · 2 requests · 1 from your lists": what waits in To decide, by kind, leaving out what is nothing. */
    fun decidePeek(approvals: Int, requests: Int, asks: Int, fromLists: Int): String = listOfNotNull(
        plural(approvals, "approval", "approvals").takeIf { approvals > 0 },
        plural(requests, "request", "requests").takeIf { requests > 0 },
        plural(asks, "plan to make", "plans to make").takeIf { asks > 0 },
        "$fromLists from your lists".takeIf { fromLists > 0 },
    ).joinToString(" · ")

    /**
     * Slice 2: To decide's peek from what is really in it: "1 approval · 2 tasks · 2 to chase from your lists" (the
     * stack's lists card by its own line, every other stack card a task to decide).
     */
    fun decidePeekOf(approvals: Int, requests: Int, asks: Int, cards: List<DecisionCard>): String {
        val lists = cards.firstOrNull { it.kind == DecisionKind.LISTS }
        val tasks = cards.count { it.kind != DecisionKind.LISTS }
        return listOfNotNull(
            plural(approvals, "approval", "approvals").takeIf { approvals > 0 },
            plural(requests, "request", "requests").takeIf { requests > 0 },
            plural(asks, "plan to make", "plans to make").takeIf { asks > 0 },
            plural(tasks, "task", "tasks").takeIf { tasks > 0 },
            lists?.let { listsPeek(it.why) },
        ).joinToString(" · ")
    }

    /** "2 to chase from your lists" (the peek); "From your lists" when the line says nothing. */
    fun listsPeek(why: String): String = if (why.isBlank()) LISTS_TITLE else "${why.trim()} from your lists"

    /**
     * To decide has one gold button (walk-through 2026-12-01 A16: "Go through" and "Done →" were both filled gold, and
     * two approvals or two requests each had a gold yes). Decisions come before doorways: Go through on the lists row is
     * gold only while nothing else in To decide waits for an answer ([decisions] = approvals, school days off, date
     * night, appointments, requests and the stack's top card), else it is outlined in gold beside them.
     */
    fun listsLeadGold(decisions: Int): Boolean = decisions == 0

    /**
     * Of To decide's decisions, in the box's order (approvals, school days off, date night, appointments, requests,
     * then the stack's top card), only the first one's yes is gold; [before] counts the decisions above this one. The
     * rest are outlined in gold: still the yes, still one tap, just not shouting.
     */
    fun decisionGold(before: Int): Boolean = before == 0

    /**
     * Walk-through 2026-12-13 A10 (g1a 4, g1b 6): the empty state ("Nothing to decide / Still waiting on you: 2 emails to
     * answer · 1 renewal · 1 possible scam to check") sat as a loose sentence under the boxes, saying again what the
     * header and the boxes above it already say. It is drawn only while this column has no box at all ([boxes] = the
     * groups shown in it), where it is the column's whole word; with any box shown it, and the habits and reminders
     * under it, stay off.
     */
    fun clearShown(boxes: Int): Boolean = boxes == 0

    /**
     * Walk-through 2026-12-13 A10 (g1a 7): To decide holds decisions only. Coming up (a reminder due tomorrow, "Check the
     * passport dates") sat inside its box under the stack after a gap, reading as one more thing to decide. It is not
     * drawn in the box: the reminder is on Tomorrow's list, and the empty page still shows Coming up.
     */
    const val DECIDE_HOLDS_COMING_UP = false

    /**
     * Walk-through 2026-12-20 A10 (g01 5): on the Fold, To decide's foot line ("At work until 17:30 · 37 held for later ›")
     * stood in a 48 dp row of its own, so its one caption line sat in a band of about 32 dp over it and 40 dp under it,
     * the widest gap in the box. The line now keeps only its own height (and an 8 dp inset over it) in the box, and its
     * whole 48 dp tap bleeds into the gaps round it, so the gap from the strip or card above to the line and from the
     * line to the box's edge below are both [FOOT_GAP_DP]. The Mac's foot was already even (16 pt each side, a 32 pt
     * click inside the box's 8 pt padding) and is unchanged.
     */
    const val FOOT_TAP_BLEEDS = true

    /** The Fold's even gap over and under To decide's foot line: to the strip or card above it, to the box's edge below. */
    const val FOOT_GAP_DP = 24

    /**
     * Walk-through 2026-12-20 A10 (g02 13): on the Fold, Mail to answer's pager ("1–5 of 6", the dots, ‹ ›) stood in a
     * 48 dp row for its 32 dp arrows, so under the arrows sat the row's spare 8 dp, the list's 8 dp gap and the box's
     * 16 dp foot: about 32 dp of band under the circles and 40 dp under the words, the widest gap in the box. The
     * arrows now keep only their drawn 32 dp in the layout, their whole 48 dp tap bleeding into the gaps round them, and
     * the row's spare 8 dp moves over it, so the circles sit [MAIL_PAGER_GAP_DP] from the last email over them and from
     * the box's edge under them. The Mac's pager was already tight (28 pt arrows in the box's padding) and is unchanged.
     */
    const val MAIL_PAGER_TAP_BLEEDS = true

    /** The Fold's even gap over and under Mail to answer's pager arrows: to the last email above, to the box's edge below. */
    const val MAIL_PAGER_GAP_DP = 24

    /**
     * Found and fixing, week 10, A10 (walk-through 2026-12-27, g01 5): on the Fold a box whose last thing was a thin mail
     * row (one possible scam, one email to answer), Draft replies' "No drafts ⓘ" or To decide's "To a day…" ended in a
     * band of about 70–90 px: the row's own 8 dp foot or the pill's spare 8 dp of its 48 dp tap, then the list's 8 dp gap
     * and the box's 16 dp foot (and, under "No drafts", 8 dp more over the bar's empty line). That spare 8 dp now
     * bleeds into the gap (the tap stays whole), and the empty line takes no room, so the last words or the last pill
     * sit [BOX_LAST_GAP_DP] above the box's edge, the same as the pager and To decide's foot line. The Mac's boxes pad
     * their last row 8 pt with no 48 dp taps and are unchanged.
     */
    const val BOX_LAST_TAP_BLEEDS = true

    /** The Fold's gap from a box's last words or pill to the box's edge under them (as [MAIL_PAGER_GAP_DP]). */
    const val BOX_LAST_GAP_DP = 24

    /**
     * Whether a boxed mail list's last thin row is the last thing in its box, so its 8 dp foot bleeds ([BOX_LAST_TAP_BLEEDS]):
     * no pager ([pages] 1), no Draft replies bar, no snoozed or held line and no card (Time to chase) under the list.
     */
    fun mailRowEndsBox(pages: Int, draftBar: Boolean, lineUnder: Boolean, cardUnder: Boolean): Boolean =
        BOX_LAST_TAP_BLEEDS && pages <= 1 && !draftBar && !lineUnder && !cardUnder

    /** Whether Draft replies' bar is the last thing in its box (nothing under it but the box's edge), so its pills' spare bleeds. */
    fun draftBarEndsBox(lineUnder: Boolean, cardUnder: Boolean): Boolean = BOX_LAST_TAP_BLEEDS && !lineUnder && !cardUnder

    /**
     * Whether To decide's stack of [shown] cards is the last thing in its box: no "2 more waiting" line, no task being worked on, no
     * reminder and no foot line under it, so "To a day…"'s spare 8 dp bleeds to the box's edge.
     */
    fun stackEndsBox(shown: Int, working: Int, comingUp: Int, footLine: Boolean): Boolean =
        BOX_LAST_TAP_BLEEDS && NeedsYouStackRules.moreLine(shown) == null && working == 0 && comingUp == 0 && !footLine

    /**
     * "2 to chase from your lists": the one row inside To decide that takes the big lists card's place. Found and fixing
     * week 9, A13 (g01 14): as "1 renewal due · from your lists" laid at its dot on the folded phone it read "1 renewal due
     * / From your lists", two lines that looked like a lost dot; it is now one phrase, as the peek says it ([listsPeek]),
     * with "from your lists" held together so it wraps as "1 renewal due / from your lists", never "… due from / your lists".
     */
    fun listsLead(why: String): String =
        if (why.isBlank()) LISTS_TITLE else "${why.trim()} " + LISTS_FROM.replace(' ', LifeTileRules.GLUE[0])

    private const val LISTS_FROM = "from your lists"

    /**
     * The big "From your lists" card leaves the stack while boxed: it is [listsLead]'s row with Go through instead.
     * Returns the lists card (or null) and the cards the stack still shows, in their order.
     */
    fun splitLists(cards: List<DecisionCard>): Pair<DecisionCard?, List<DecisionCard>> {
        val lists = cards.firstOrNull { it.kind == DecisionKind.LISTS }
        return lists to cards.filter { it !== lists }
    }

    /**
     * To decide's foot line, where the "While you were at work" card was: at work, the held line ("At work until 17:30 ·
     * 37 held for later ›", [heldLabel]); after work, "While you were at work · 2 people · 5 messages · 1 urgent ›".
     * Null when nothing is held or waiting. A tap opens the after-work summary; nothing is cleared or marked read.
     */
    fun afterWorkFoot(summary: AfterWorkSummary, heldLabel: String?): String? {
        if (summary.isEmpty) return null
        if (heldLabel != null) return "$heldLabel ›"
        val urgent = summary.urgentPeople.takeIf { it > 0 }?.let { "$it urgent" }
        return listOfNotNull(summary.title, summary.headline, urgent).joinToString(" · ") + " ›"
    }

    /** Slice 2b: Mail to answer's lead line, with Start, while the ten-minute inbox is due and not yet started. */
    const val MAIL_LEAD = "Ten-minute inbox · one at a time"
    const val MAIL_START = "Start"
    const val SCAM_FLAG = "Possible scam"
    /** What a mail row's tap says to a screen reader, open and closed. */
    const val MAIL_OPEN_HINT = "Show Reply, Done, Task and More"
    const val MAIL_CLOSE_HINT = "Hide the answers"

    /** The lead line when the moment is due ([momentDue]) and no session runs ([running]); null otherwise. */
    fun mailLead(momentDue: Boolean, running: Boolean): String? = MAIL_LEAD.takeIf { momentDue && !running }

    /**
     * The thin row for [row]: sender · time over the subject, the body never shown (it opens in the reader). The spoken
     * line keeps the warning first, as the full card does.
     */
    fun mailRow(row: MailNeedsRow): NeedsYouMailRow {
        val flag = SCAM_FLAG.takeIf { row.scam }
        val subject = row.subject.trim().ifEmpty { "(no subject)" }
        val head = listOfNotNull(flag, row.from, subject, row.time.takeIf { it.isNotBlank() }).joinToString(", ")
        val spoken = SchoolBodyRules.spoken(row.summary)?.let { "$head. $it" } ?: head
        return NeedsYouMailRow(row.id, row.from, row.time, subject, flag, spoken, row.summary)
    }

    /**
     * Mail to answer's peek while closed: "Ten-minute inbox · about 2 min each" when it is due (the mockup), then the
     * senders ("Sam, School, Council + 3 more"), then the chases' headline.
     */
    fun mailPeek(momentDue: Boolean, rows: List<MailNeedsRow>, chases: String?): String = listOfNotNull(
        "${MailMomentRules.TITLE} · about ${MailMomentRules.MIN_EACH} min each".takeIf { momentDue },
        names(rows.map { it.from }.distinct(), 3).takeIf { it.isNotEmpty() },
        chases,
    ).joinToString(" · ")

    /** "No reply needed · Alex, Sam, Jo". */
    fun fyiPeek(names: List<String>): String = listOf(FYI_PEEK, names(names, 3)).filter { it.isNotEmpty() }.joinToString(" · ")

    /** "Streamly, Music Plus · nothing added until you tap Add". */
    fun renewalsPeek(names: List<String>): String = listOf(names(names, 3), RENEWALS_PEEK).filter { it.isNotEmpty() }.joinToString(" · ")

    /** The box's name when it holds more than renewals (a flight for a trip, a promise, a refund). */
    const val FINDS_TITLE = "Found in your mail"

    /** [head] of the renewals box, named for what is in it: [FINDS_TITLE] once any of [card]'s rows isn't a renewal. */
    fun named(head: NeedsYouGroupHead, card: MailFindCard?): NeedsYouGroupHead =
        if (head.group != NeedsYouGroup.RENEWALS || (card?.otherRows ?: 0) == 0) head
        else head.copy(title = FINDS_TITLE, spoken = head.spoken.replaceFirst(NeedsYouGroup.RENEWALS.title, FINDS_TITLE))

    /** "41 tidied · 12 newsletters · 24 promos · 5 junk & scams" from the tiles. */
    fun tidiedPeek(tiles: List<NeedsYouMailTile>): String {
        // Week 4, A7: the peek adds up like the tiles: what the three parts leave out (receipts, rescues) is "· 1 other".
        val other = (tiles.firstOrNull()?.number?.toIntOrNull() ?: 0) - tiles.drop(1).sumOf { it.number.toIntOrNull() ?: 0 }
        return (tiles.map { "${it.number} ${it.label}" } + listOfNotNull(other.takeIf { it > 0 && tiles.size == 4 }?.let { "$it other" }))
            .joinToString(" · ")
    }

    /**
     * The head of [group]: [count] (0 shows no number) and the [peek] while closed; open, nothing beside the title.
     * Walk-through 2026-12-01 A20 (g2-needs-00 4): the page line ("1–5 of 7") was in the head and again in the pager at
     * the box's foot; the pager says it once now, and the head only speaks it ([page]) for the screen reader.
     */
    fun head(group: NeedsYouGroup, count: Int, peek: String, open: Boolean, page: NeedsYouPage? = null): NeedsYouGroupHead {
        val shownPeek = if (open) "" else peek
        val countText = if (count > 0) count.toString() else ""
        val spoken = buildString {
            append(group.title)
            if (count > 0) append(", $count")
            append(". ")
            append(if (open) "Open" else "Closed")
            if (!open && peek.isNotBlank()) append(". $peek")
            if (open && page != null && page.label.isNotEmpty()) append(". Showing ${page.label}")
            append('.')
        }
        return NeedsYouGroupHead(group, group.title, countText, shownPeek, open, spoken)
    }

    /**
     * Slice 4: every group with something in it, in the page's order, that [filter]'s chip shows. To decide shows while
     * it holds a decision or the after-work foot line.
     */
    fun present(facts: NeedsYouGroupFacts, filter: NeedsYouFilter): List<NeedsYouGroup> = buildList {
        if (facts.decideCount > 0 || facts.afterWorkFoot != null) add(NeedsYouGroup.DECIDE)
        if (facts.messages.isNotEmpty()) add(NeedsYouGroup.MESSAGES)
        if (facts.fyi.isNotEmpty()) add(NeedsYouGroup.FYI)
        if (facts.chatsCount > 0) add(NeedsYouGroup.CHATS)
        if (facts.mailAny) add(NeedsYouGroup.MAIL)
        if (facts.scamCount > 0) add(NeedsYouGroup.SCAMS)
        if (facts.renewals != null) add(NeedsYouGroup.RENEWALS)
        if (facts.tidiedAny) add(NeedsYouGroup.TIDIED)
    }.let { if (facts.schoolCount > 0) listOf(NeedsYouGroup.SCHOOL) + it else it }.filter { shows(filter, it) }

    /**
     * Slice 4: [group]'s head from [facts], as the Fold draws it: Messages, FYI and Mail to answer show their page line
     * while open and longer than a page ([msgPage], [fyiPage], [mailPage]); To decide's peek falls back to the after-work
     * line when it holds nothing else.
     */
    fun headOf(
        group: NeedsYouGroup,
        facts: NeedsYouGroupFacts,
        open: Set<NeedsYouGroup>,
        msgPage: Int,
        fyiPage: Int,
        mailPage: Int,
    ): NeedsYouGroupHead {
        val isOpen = group in open
        return when (group) {
            NeedsYouGroup.SCHOOL -> head(group, facts.schoolCount, facts.schoolPeek, isOpen)
            NeedsYouGroup.DECIDE -> head(group, facts.decideCount,
                facts.decidePeek.ifEmpty { facts.afterWorkFoot?.removeSuffix(" ›").orEmpty() }, isOpen)
            NeedsYouGroup.MESSAGES -> head(group, facts.messages.size, names(facts.messages), isOpen, page(facts.messages.size, msgPage))
            NeedsYouGroup.FYI -> head(group, facts.fyi.size, fyiPeek(facts.fyi), isOpen, page(facts.fyi.size, fyiPage))
            NeedsYouGroup.CHATS -> head(group, facts.chatsCount, facts.chatsPeek, isOpen)
            NeedsYouGroup.MAIL -> head(group, facts.mailCount, facts.mailPeek, isOpen,
                page(facts.mailRows, mailPage).takeIf { facts.mailRows > 0 })
            NeedsYouGroup.SCAMS -> head(group, facts.scamCount, facts.scamPeek, isOpen)
            NeedsYouGroup.RENEWALS -> head(group, facts.renewals?.size ?: 0, renewalsPeek(facts.renewals.orEmpty()), isOpen)
            NeedsYouGroup.TIDIED -> head(group, facts.tidiedCount, facts.tidiedPeek, isOpen)
        }
    }

    /** The Group chats peek: the digests' group names, then Discord's headline. */
    fun chatsPeek(groups: List<String>, discord: String?): String =
        listOf(names(groups, 3), discord.orEmpty().trim()).filter { it.isNotEmpty() }.joinToString(" · ")

    /** "1 to decide · 4 to reply · 5 FYI · 14 mail", leaving out what is nothing; "All clear" when all are. */
    fun subtitle(decide: Int, reply: Int, fyi: Int, mail: Int): String = subtitle(decide, reply, fyi, mail, 0)

    /**
     * With the renewals found in mail counted too (walk-through A22, 2026-11-14: "2 mail" over Mail to answer 2 and
     * Renewals 2): "2 mail · 2 renewals in mail".
     */
    fun subtitle(decide: Int, reply: Int, fyi: Int, mail: Int, renewals: Int): String = subtitle(decide, reply, fyi, mail, renewals, 0)

    /** School emails first, slice 1b: the school's emails lead, "1 from the school · 2 to decide · 3 mail". */
    fun subtitle(decide: Int, reply: Int, fyi: Int, mail: Int, renewals: Int, school: Int): String =
        subtitle(decide, reply, fyi, mail, renewals, school, 0)

    /**
     * With the possible scams waiting too (walk-through 2026-12-01, A6: the header said "1 mail" while the foot said
     * "1 email to answer · 1 possible scam to check"): "1 mail · 1 possible scam", in the foot's order.
     */
    fun subtitle(decide: Int, reply: Int, fyi: Int, mail: Int, renewals: Int, school: Int, scams: Int): String =
        subtitle(decide, reply, fyi, mail, renewals, school, scams, 0)

    /**
     * With what else his mail offers to add ([others]: a booking, a promise, a refund): "2 mail · 1 renewal in mail · 1 to add".
     * Found and fixing week 10, A3 (g02 4): the renewals counted here are the ones in the "Renewals found in mail" box, so
     * they say "in mail"; a renewal due from his lists is already counted in "to decide" ("1 renewal due from your lists"),
     * and "1 to decide · 2 renewals" read as three renewals or as the lists' one counted twice.
     */
    fun subtitle(decide: Int, reply: Int, fyi: Int, mail: Int, renewals: Int, school: Int, scams: Int, others: Int): String =
        SchoolNeedsRules.withSchool(subtitleBase(decide, reply, fyi, mail, renewals, scams, others), school)

    private fun subtitleBase(decide: Int, reply: Int, fyi: Int, mail: Int, renewals: Int, scams: Int, others: Int): String {
        val base = NeedsYouLayoutRules.subtitle(decide, reply, fyi)
        val more = listOfNotNull("$mail mail".takeIf { mail > 0 }, plural(renewals, "renewal in mail", "renewals in mail").takeIf { renewals > 0 },
            "$others to add".takeIf { others > 0 }, MailScamListRules.short(scams).takeIf { scams > 0 })
        if (more.isEmpty()) return base
        return (if (base == NeedsYouLayoutRules.ALL_CLEAR) more else listOf(base) + more).joinToString(" · ")
    }

    private fun plural(n: Int, one: String, many: String) = "$n ${if (n == 1) one else many}"
}

/**
 * Walk-through 2026-12-06 A13 (g1b 4): an email opened under its thin row in the Mail to answer box. The thin row already
 * says who, when and the subject, so the open email adds only its own lines (a note, an account-security or scam warning,
 * a meeting it asks for or the time they picked, a reply that didn't send, what they want); with none of them, the
 * answers sit straight under the subject and "Read the whole email ›" under the answers, with no empty block between.
 */
object MailThinRowRules {
    /** True when the open email has a line of its own to show above its answers. */
    fun hasLines(row: MailNeedsRow): Boolean =
        row.note != null || row.security != null || row.warning != null || row.asksToMeet || row.pickedLine != null ||
            row.notice != null || row.wants != null
}
