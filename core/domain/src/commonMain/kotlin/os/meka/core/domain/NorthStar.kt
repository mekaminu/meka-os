package os.meka.core.domain

import os.meka.core.sync.Replica

/**
 * The north-star rows the review can count from what is already synced (ADR-013; found and fixing week 5, A18 g4b 13:
 * "North Star mostly says nothing"). Counts only, never text:
 * - **Handled without you**: changes Navilife made on its own that you kept (the activity log's `CHANGED` entries
 *   not undone), calls spam protection stopped (`SCREENED`) and emails the inbox autopilot tidied (`mail_tidy`
 *   batches not put back), each in the week it happened;
 * - **Approval rate**: requests answered in the approvals inbox that week, approved ÷ answered;
 * - **Time returned**: an estimate from what was handled (ADR-013: per kind, shown as an estimate, never precise).
 *
 * A row Navilife has never been able to count is not drawn as its own empty line any more: [split] gathers those into
 * one short line under the section, so an empty week says it once instead of six times.
 */
object NorthStarRules {
    const val HANDLED = "handled"
    const val APPROVAL = "approval"
    const val NOT_RELEVANT = "false-positive"
    const val TIME = "time"

    /** ADR-013's estimate table (minutes saved per thing): a change 2, a screened call 3, a tidied email half a minute. */
    const val MIN_PER_CHANGE = 2
    const val MIN_PER_CALL = 3
    const val SECONDS_PER_EMAIL = 30

    data class Handled(val changes: Int, val calls: Int, val emails: Int) {
        val total: Int get() = changes + calls + emails
        /** Whole minutes, rounded down. */
        val minutes: Int get() = changes * MIN_PER_CHANGE + calls * MIN_PER_CALL + emails * SECONDS_PER_EMAIL / 60
    }

    /**
     * "Handled without you" for the week starting [weekStart]; [since] is the local day of the first thing Navilife
     * ever handled (null: nothing yet). "12" with "4 changes you kept · 2 calls screened · 6 emails tidied".
     */
    fun handled(weekStart: Long, since: Long?, week: Handled, thisWeek: Boolean = true): NorthStarMetric {
        val label = "Handled without you"
        if (since == null) return pending(HANDLED)
        if (since > weekStart + 6) return NorthStarMetric(HANDLED, label, null, "Counted from ${CivilDate.shortLabel(since)}")
        val parts = listOfNotNull(
            week.changes.takeIf { it > 0 }?.let { if (it == 1) "1 change you kept" else "$it changes you kept" },
            week.calls.takeIf { it > 0 }?.let { ShutdownRules.count(it, "call") + " screened" },
            week.emails.takeIf { it > 0 }?.let { ShutdownRules.count(it, "email") + " tidied" },
        ).ifEmpty { listOf("Nothing done for you ${weekWord(thisWeek)}") }
        val counting = if (since > weekStart) listOf("counting since ${CivilDate.shortLabel(since)}") else emptyList()
        return NorthStarMetric(HANDLED, label, week.total.toString(), (parts + counting).joinToString(" · "))
    }

    /**
     * "Time returned" from [handled]'s week: "about 24 min" with how it is estimated; nothing handled this week says so.
     * Before anything was ever handled it stays pending.
     */
    fun time(weekStart: Long, since: Long?, week: Handled, thisWeek: Boolean = true): NorthStarMetric {
        val label = "Time returned"
        if (since == null) return pending(TIME)
        if (since > weekStart + 6) return NorthStarMetric(TIME, label, null, "Counted from ${CivilDate.shortLabel(since)}")
        val m = week.minutes
        if (m <= 0) return NorthStarMetric(TIME, label, null, "None ${weekWord(thisWeek)}: nothing was handled for you")
        val each = listOfNotNull(
            "$MIN_PER_CHANGE min a change".takeIf { week.changes > 0 },
            "$MIN_PER_CALL min a call".takeIf { week.calls > 0 },
            "$SECONDS_PER_EMAIL s an email".takeIf { week.emails > 0 },
        ).joinToString(", ")
        return NorthStarMetric(TIME, label, "about ${minutesLabel(m)}", "An estimate: $each")
    }

    /**
     * "this week" while the review shows the week still running, "that week" on a past one (found and fixing week 8,
     * A6 g3b 2: last week's view said "No requests to answer this week").
     */
    fun weekWord(thisWeek: Boolean): String = if (thisWeek) "this week" else "that week"

    /** 24 → "24 min", 60 → "1 h", 70 → "1 h 10". */
    fun minutesLabel(m: Int): String = when {
        m < 60 -> "$m min"
        m % 60 == 0 -> "${m / 60} h"
        else -> "${m / 60} h ${m % 60}"
    }

    /**
     * "Approval rate": [approved] of [answered] requests answered in the week; [since] the day of the first answer ever.
     * "75%" with "3 of 4 requests approved".
     */
    fun approval(weekStart: Long, since: Long?, approved: Int, answered: Int, thisWeek: Boolean = true): NorthStarMetric {
        val label = "Approval rate"
        if (since == null) return pending(APPROVAL)
        if (since > weekStart + 6) return NorthStarMetric(APPROVAL, label, null, "Counted from ${CivilDate.shortLabel(since)}")
        if (answered <= 0) return NorthStarMetric(APPROVAL, label, null, "No requests answered ${weekWord(thisWeek)}")
        val pct = (approved * 100 + answered / 2) / answered
        val what = if (answered == 1) "request" else "requests"
        return NorthStarMetric(APPROVAL, label, "$pct%", "$approved of $answered $what approved")
    }

    private fun pending(key: String): NorthStarMetric = ReviewRules.NORTH_STAR_PENDING.first { it.key == key }

    /** A row Navilife has never counted: exactly its pending entry. */
    fun isPending(m: NorthStarMetric): Boolean = m in ReviewRules.NORTH_STAR_PENDING

    /** The rows to draw and, for the rows never counted, one line naming them; null when every row is counted. */
    data class Split(val rows: List<NorthStarMetric>, val pendingLine: String?)

    /**
     * The not-counted rows named as a list in words, the last joined with "and": "prevented misses and suggestions you
     * dismissed" (found and fixing week 8, A6 g3a 3: "prevented misses, not relevant" read as a broken sentence).
     */
    fun names(all: List<String>): String = when (all.size) {
        0 -> ""
        1 -> all[0]
        else -> all.dropLast(1).joinToString(", ") + " and " + all.last()
    }

    fun split(all: List<NorthStarMetric>): Split {
        val (pending, rows) = all.partition(::isPending)
        val line = when {
            pending.isEmpty() -> null
            rows.isEmpty() -> "Nothing counted yet. These start the first time Navilife acts, reminds or asks for you."
            else -> "Not counted yet: " + names(pending.map { it.label.replaceFirstChar(Char::lowercase) })
        }
        return Split(rows, line)
    }
}

/** Reads what [NorthStarRules] counts from the replica. */
class NorthStarCounts(private val replica: Replica, private val calendar: LocalCalendar = LocalCalendar.UTC) {
    private data class Done(val atMs: Long, val change: Int, val call: Int, val emails: Int)

    private fun handledItems(): List<Done> {
        val log = replica.entities(EntityTypes.AGENT_ACTION).filter { !it.deleted }.mapNotNull { s ->
            val at = s[ActivityFields.AT].longOrNull ?: return@mapNotNull null
            when (s[ActivityFields.KIND].textOrNull) {
                ActivityKind.CHANGED.name -> if (s[ActivityFields.UNDONE_AT].longOrNull == null) Done(at, 1, 0, 0) else null
                ActivityKind.SCREENED.name -> Done(at, 0, 1, 0)
                else -> null
            }
        }
        val tidies = replica.entities(EntityTypes.MAIL_TIDY).filter { !it.deleted }.mapNotNull { s ->
            if (s[MailTidyBatchFields.UNDONE_AT].longOrNull != null) return@mapNotNull null
            val at = s[MailTidyBatchFields.AT].longOrNull ?: return@mapNotNull null
            val n = s[MailTidyBatchFields.COUNT].longOrNull?.toInt() ?: 0
            if (n <= 0) null else Done(at, 0, 0, n)
        }
        return log + tidies
    }

    /** Handled without you and Time returned for the week starting [weekStart]. */
    fun handledAndTime(weekStart: Long, thisWeek: Boolean = true): Pair<NorthStarMetric, NorthStarMetric> {
        val items = handledItems()
        val since = items.minOfOrNull { it.atMs }?.let(calendar::epochDayOf)
        val start = calendar.toEpochMs(weekStart, 0)
        val end = calendar.toEpochMs(weekStart + 7, 0)
        val inWeek = items.filter { it.atMs in start until end }
        val week = NorthStarRules.Handled(inWeek.sumOf { it.change }, inWeek.sumOf { it.call }, inWeek.sumOf { it.emails })
        return NorthStarRules.handled(weekStart, since, week, thisWeek) to NorthStarRules.time(weekStart, since, week, thisWeek)
    }

    /** Approval rate for the week starting [weekStart], from the approvals answered (declined beats approved). */
    fun approval(weekStart: Long, thisWeek: Boolean = true): NorthStarMetric {
        val answers = replica.entities(EntityTypes.APPROVAL).filter { !it.deleted }.mapNotNull { s ->
            val at = s[ApprovalFields.DECIDED_AT].longOrNull ?: return@mapNotNull null
            val declined = s[ApprovalFields.DECLINED].boolOrNull == true
            val approved = !declined && s[ApprovalFields.APPROVED].boolOrNull == true
            if (!declined && !approved) null else at to approved
        }
        val since = answers.minOfOrNull { it.first }?.let(calendar::epochDayOf)
        val start = calendar.toEpochMs(weekStart, 0)
        val end = calendar.toEpochMs(weekStart + 7, 0)
        val inWeek = answers.filter { it.first in start until end }
        return NorthStarRules.approval(weekStart, since, inWeek.count { it.second }, inWeek.size, thisWeek)
    }
}
