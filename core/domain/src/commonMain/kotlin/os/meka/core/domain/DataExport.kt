package os.meka.core.domain

import os.meka.core.sync.FieldValue
import os.meka.core.sync.Replica

/** One entity as it stands on this device: the winning value of every field, plus any unresolved choices. */
data class ExportedEntity(
    val type: String,
    val id: String,
    /** Winning value per field, by field name. */
    val fields: Map<String, FieldValue>,
    /** Fields two devices changed differently and nobody has chosen yet: every value still on offer, winner first. */
    val conflicts: Map<String, List<FieldValue>>,
    /** Wall time of the latest change to any field. */
    val updatedAtMs: Long,
)

/** Everything to put in an export file, in a fixed order (types as [DataExport.TYPES], ids sorted). */
data class ExportData(
    val householdId: String,
    val deviceId: String,
    val exportedAtMs: Long,
    val entities: List<ExportedEntity>,
) {
    /** Entities per type, only types that have some, in [DataExport.TYPES] order. */
    val counts: List<Pair<String, Int>>
        get() = DataExport.TYPES.mapNotNull { t -> entities.count { it.type == t }.takeIf { it > 0 }?.let { t to it } }
}

/** What the export holds, for the screen: "312 items" and "214 tasks · 48 calendar events · …". */
data class ExportSummary(val total: Int, val totalLine: String, val partsLine: String)

/**
 * Export everything (build plan M1, non-AI). The export is this device's replica as it stands: every entity Meka's
 * data is made of, with the winning value of each field and, where two devices disagree and nobody has chosen,
 * every value on offer, so nothing is lost. Deleted entities are left out. Headlines are left out too: they are BBC
 * content the server mirrors (ADR-009), not Meka's data. The Vault's documents (names and dates) are part of it.
 */
object DataExport {
    /** Format name and version written into every file; bump the version only when a reader would misread it. */
    const val FORMAT = "meka-os-export"
    const val VERSION = 1

    /** The device word in [intro]. */
    const val PHONE = "phone"
    const val MAC = "Mac"
    /** The export's button with nothing exported yet (shown dimmed while there is nothing to export). */
    const val EXPORT_BUTTON = "Export everything"

    /** What the file holds, behind the ⓘ of Your data and the Vault (week 8, A15); documents are in the file since the Vault landed (quality gate slice 42). */
    fun intro(device: String): String =
        "Export saves everything on this $device as one file you can keep: tasks, steps, lists, renewals, goals, habits, fasts, " +
            "calendar events, documents and settings."

    /**
     * The one line with nothing kept yet, in place of [intro] and the count (walk-through 2026-12-13 A12, g13b 1:
     * "Nothing to export yet" sat under a sentence saying everything, settings too, exports).
     */
    const val EMPTY_LINE = "Nothing to export yet. Once you've added something, it all saves from here as one file you can keep."

    /** Whether the count ("312 items") shows: never with nothing kept, which [YourDataPageRules.lead] says by itself. */
    fun showsCount(summary: ExportSummary): Boolean = summary.total > 0

    /** Whether everything the export holds is the Vault's documents ("6 documents"), which the Vault's own line already counts. */
    fun onlyDocuments(summary: ExportSummary): Boolean {
        val (one, many) = LABELS.getValue(EntityTypes.VAULT_DOC)
        return summary.total > 0 && summary.partsLine.isEmpty() &&
            summary.totalLine == (if (summary.total == 1) "1 $one" else "${summary.total} $many")
    }

    /** What is exported, in file order. Never-renamed wire names (ADR-008). */
    val TYPES: List<String> = EntityTypes.ALL - EntityTypes.HEADLINE

    fun collect(replica: Replica, deviceId: String, nowMs: Long): ExportData {
        val out = mutableListOf<ExportedEntity>()
        for (type in TYPES) {
            for (snap in replica.entities(type)) {
                val conflicts = replica.conflictsFor(type, snap.ref.entityId)
                    .associate { c -> c.key.field to (listOf(c.winning) + c.competing).map { it.value }.distinct() }
                    .filterValues { it.size > 1 }
                out += ExportedEntity(
                    type = type,
                    id = snap.ref.entityId,
                    fields = snap.fields.sortedByKey(),
                    conflicts = conflicts.sortedByKey(),
                    updatedAtMs = snap.updatedHlc.wallMs,
                )
            }
        }
        return ExportData(replica.householdId, deviceId, nowMs, out.sortedWith(compareBy({ TYPES.indexOf(it.type) }, { it.id })))
    }

    /** How a type reads in the summary, singular and plural. */
    private val LABELS: Map<String, Pair<String, String>> = mapOf(
        EntityTypes.TASK to ("task" to "tasks"),
        EntityTypes.CHECKLIST_ITEM to ("step" to "steps"),
        EntityTypes.EVENT to ("calendar event" to "calendar events"),
        EntityTypes.COMMITMENT to ("waiting for" to "waiting for"),
        EntityTypes.DECISION to ("decision" to "decisions"),
        EntityTypes.OBLIGATION to ("renewal or bill" to "renewals and bills"),
        EntityTypes.GOAL to ("goal" to "goals"),
        EntityTypes.HABIT to ("habit" to "habits"),
        EntityTypes.HABIT_COMPLETION to ("habit tick" to "habit ticks"),
        EntityTypes.FAST to ("fast" to "fasts"),
        EntityTypes.SHOPPING_ITEM to ("shopping item" to "shopping items"),
        EntityTypes.SCHOOL_ITEM to ("school date" to "school dates"),
        EntityTypes.MEAL to ("favourite dinner" to "favourite dinners"),
        EntityTypes.MEAL_DAY to ("planned dinner" to "planned dinners"),
        EntityTypes.EMERGENCY_ENTRY to ("emergency card line" to "emergency card lines"),
        EntityTypes.QUEUE_ITEM to ("link saved for the train" to "links saved for the train"),
        EntityTypes.WIN to ("work win" to "work wins"),
        EntityTypes.REFLECTION to ("weekly reflection" to "weekly reflections"),
        EntityTypes.KID_ADMIN to ("child's sizes" to "children's sizes"),
        EntityTypes.KID_CHORE to ("child's chore" to "children's chores"),
        EntityTypes.KID_CHORE_TICK to ("chore ticked" to "chores ticked"),
        EntityTypes.LEAVE to ("stretch of annual leave" to "stretches of annual leave"),
        EntityTypes.LIFE_FACT to ("fact" to "facts"),
        EntityTypes.ERRAND to ("errand" to "errands"),
        EntityTypes.APPOINTMENT to ("appointment" to "appointments"),
        EntityTypes.CHECKLIST_TEMPLATE to ("checklist template" to "checklist templates"),
        EntityTypes.GOAL_MILESTONE to ("goal milestone" to "goal milestones"),
        EntityTypes.GOAL_ENTRY to ("goal update" to "goal updates"),
        EntityTypes.BIN to ("bin" to "bins"),
        EntityTypes.BIN_MOVE to ("bin one-off" to "bin one-offs"),
        EntityTypes.OCCASION to ("birthday or anniversary" to "birthdays and anniversaries"),
        EntityTypes.GIFT_IDEA to ("gift idea" to "gift ideas"),
        EntityTypes.TRIP to ("trip" to "trips"),
        EntityTypes.TRIP_BOOKING to ("trip booking" to "trip bookings"),
        EntityTypes.TRIP_ITEM to ("trip list item" to "trip list items"),
        EntityTypes.TRIP_TEMPLATE to ("trip list template" to "trip list templates"),
        EntityTypes.STUDY_COURSE to ("study course" to "study courses"),
        EntityTypes.STUDY_LESSON to ("course lesson" to "course lessons"),
        EntityTypes.VAULT_DOC to ("document" to "documents"),
        EntityTypes.AGENT_ACTION to ("activity entry" to "activity entries"),
        EntityTypes.MONEY_ACCOUNT to ("money account" to "money accounts"),
        EntityTypes.MONEY_TXN to ("transaction" to "transactions"),
        EntityTypes.MONEY_RULE to ("money category choice" to "money category choices"),
        EntityTypes.MONEY_TIPS to ("hidden money tip" to "hidden money tips"),
        EntityTypes.MONEY_ALERT to ("money alert put away" to "money alerts put away"),
        EntityTypes.MONEY_WORTH to ("net worth entry" to "net worth entries"),
        EntityTypes.MONEY_SHARED to ("shared payment" to "shared payments"),
        EntityTypes.MONEY_CATEGORY to ("money category of your own" to "money categories of your own"),
        EntityTypes.TRADING_WALLET to ("trading address" to "trading addresses"),
        EntityTypes.READING_ITEM to ("book, podcast or course" to "books, podcasts and courses"),
        EntityTypes.OBI_JOB to ("errand you asked Obi for" to "errands you asked Obi for"),
        EntityTypes.ROUTINE to ("routine" to "routines"),
        EntityTypes.BOOKING_CALL to ("call card" to "call cards"),
        EntityTypes.COUNTDOWN to ("countdown" to "countdowns"),
        EntityTypes.SPEND_PLAN to ("spending plan" to "spending plans"),
        EntityTypes.SPEND_PLAN_ITEM to ("thing on a spending plan" to "things on spending plans"),
        EntityTypes.TASK_TAG to ("task tag" to "task tags"),
    )

    /** Summary order: what Meka made first, then the rest as "settings". */
    private val SUMMARY_ORDER = listOf(
        EntityTypes.TASK, EntityTypes.CHECKLIST_ITEM, EntityTypes.EVENT, EntityTypes.COMMITMENT, EntityTypes.DECISION,
        EntityTypes.OBLIGATION, EntityTypes.GOAL, EntityTypes.HABIT, EntityTypes.HABIT_COMPLETION, EntityTypes.FAST,
        EntityTypes.SHOPPING_ITEM, EntityTypes.SCHOOL_ITEM, EntityTypes.MEAL, EntityTypes.MEAL_DAY, EntityTypes.EMERGENCY_ENTRY, EntityTypes.WIN, EntityTypes.REFLECTION, EntityTypes.KID_ADMIN, EntityTypes.KID_CHORE, EntityTypes.KID_CHORE_TICK, EntityTypes.QUEUE_ITEM, EntityTypes.LEAVE, EntityTypes.LIFE_FACT, EntityTypes.ERRAND, EntityTypes.APPOINTMENT, EntityTypes.CHECKLIST_TEMPLATE, EntityTypes.GOAL_MILESTONE, EntityTypes.GOAL_ENTRY, EntityTypes.BIN, EntityTypes.BIN_MOVE, EntityTypes.OCCASION, EntityTypes.GIFT_IDEA, EntityTypes.TRIP, EntityTypes.TRIP_BOOKING, EntityTypes.TRIP_ITEM, EntityTypes.TRIP_TEMPLATE, EntityTypes.STUDY_COURSE, EntityTypes.STUDY_LESSON, EntityTypes.VAULT_DOC, EntityTypes.AGENT_ACTION,
        EntityTypes.MONEY_ACCOUNT, EntityTypes.MONEY_TXN, EntityTypes.MONEY_RULE, EntityTypes.MONEY_TIPS, EntityTypes.MONEY_ALERT, EntityTypes.MONEY_WORTH, EntityTypes.MONEY_SHARED, EntityTypes.MONEY_CATEGORY,
        EntityTypes.TRADING_WALLET, EntityTypes.READING_ITEM, EntityTypes.OBI_JOB, EntityTypes.ROUTINE, EntityTypes.BOOKING_CALL, EntityTypes.COUNTDOWN, EntityTypes.SPEND_PLAN, EntityTypes.SPEND_PLAN_ITEM,
        EntityTypes.TASK_TAG,
    )

    fun summary(data: ExportData): ExportSummary {
        val counts = data.counts.toMap()
        val total = counts.values.sum()
        val parts = SUMMARY_ORDER.mapNotNull { t ->
            val n = counts[t] ?: return@mapNotNull null
            val (one, many) = LABELS.getValue(t)
            "$n ${if (n == 1) one else many}"
        }
        val other = counts.filterKeys { it !in SUMMARY_ORDER }.values.sum()
        val all = if (other > 0) parts + "$other ${if (other == 1) "setting" else "settings"}" else parts
        // Walk-through 2026-12-20 A9 (g16 9, g22 9): with one kind kept, "6 documents" is the count, not "6 items" over it.
        if (all.size == 1) return ExportSummary(total = total, totalLine = all.single(), partsLine = "")
        return ExportSummary(
            total = total,
            totalLine = when (total) { 0 -> "Nothing to export yet"; 1 -> "1 item"; else -> "$total items" },
            partsLine = all.joinToString(" · "),
        )
    }

    /**
     * "navilife-export-2026-10-07.json" for the local day of [nowMs] (walk-through week 10, A5, g18 1: it was saved under the
     * old codename, "meka-export-…").
     */
    fun fileName(nowMs: Long, calendar: LocalCalendar): String {
        val d = CivilDate.fromEpochDay(calendar.epochDayOf(nowMs))
        return "navilife-export-${d.year}-${d.month.pad()}-${d.day.pad()}.json"
    }

    private fun <V> Map<String, V>.sortedByKey(): Map<String, V> = entries.sortedBy { it.key }.associate { it.key to it.value }

    private fun Int.pad() = toString().padStart(2, '0')
}
