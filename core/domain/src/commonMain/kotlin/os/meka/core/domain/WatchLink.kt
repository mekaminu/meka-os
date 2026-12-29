package os.meka.core.domain

import kotlin.random.Random

/**
 * Linking a Galaxy Watch to MEKA (build plan "Galaxy Watch", slice 1; ADR-005 amendment 2026-10-10). The watch is a
 * device of its own (its own hardware key, its own copy of the day, synced through MEKA's server like the Fold and the
 * Mac), so nothing goes through anyone else's service. It joins without the enrolment code: on first open it makes its
 * key and shows an 8-digit code; Meka types the code in Ask → More → Watch on the Fold or the Mac, and the server
 * enrols the watch with the key that asked. Unlink revokes it at once. Pure rules, no AI; the linked watches live on
 * the server, so nothing here is synced except the Activity entries ([ActivityKind.DEVICE]).
 */
data class LinkedWatch(val id: String, val name: String, val linkedAtMs: Long)

/** A row in Watch: "Galaxy Watch" and "Linked today"; Unlink beside it. */
data class LinkedWatchRow(val id: String, val title: String, val line: String)

/**
 * The Watch screen. [summary] says what is linked; [rows] are the linked watches, newest first; [problem] says why the
 * last step didn't work (the rows are the last ones read). What to do on the watch is said once, by the link row
 * ([WatchLinkRules.linkRow]); walk-through week 6, A17 (g3b 8): the card no longer says it again over it.
 */
data class WatchLinkView(
    val summary: String,
    val rows: List<LinkedWatchRow>,
    val problem: String? = null,
)

/** What the watch shows while it waits to be linked: the code in two fours, what to do, and how long is left. */
data class WatchCodeScreen(val title: String, val code: String, val line: String, val left: String, val expired: Boolean)

object WatchLinkRules {
    const val CODE_DIGITS = 8
    const val DEFAULT_NAME = "Galaxy Watch"
    /** No "-": the device id is the HLC node id (`HlcClock`), which refuses one. */
    const val ID_PREFIX = "watch"
    /** How long a code lasts on the server. */
    const val CODE_MINUTES = 10
    const val CODE_MS = CODE_MINUTES * 60_000L

    const val NONE_LINKED = "No watch linked yet"
    const val ONE_DOES = "Your watch shows Up next and takes Done"
    const val MANY_DO = "Your watches show Up next and take Done"
    /** The card never repeats a row: no watch's name and no "linked" once one is linked (week 10, A11). */
    const val CARD_REPEATS_NO_ROW = true

    const val NOT_CONNECTED = "Connect this device to your server first."
    const val NO_KEY = "This device's key isn't registered with Navilife's server yet · try again in a minute"
    const val NO_ROUTE = "Navilife's server can't link watches yet · it arrives with the next deploy"
    const val OFFLINE = "Couldn't reach Navilife's server · try again"
    const val NOT_A_CODE = "The code is 8 digits, as the watch shows it"
    const val WRONG_CODE = "That code doesn't match a watch waiting to link · check the watch and type it again"
    const val TOO_MANY = "Too many wrong codes · wait 10 minutes and try again"
    const val UNLINKED_BEFORE = "That watch was unlinked before · clear Navilife's storage on the watch and open it again"

    /** "1234 5678", "1234-5678" or " 12345678 " → "12345678"; null when it isn't 8 digits. */
    fun normaliseCode(raw: String): String? {
        val digits = raw.filter { it != ' ' && it != '-' && it != ' ' }
        return digits.takeIf { it.length == CODE_DIGITS && it.all { c -> c in '0'..'9' } }
    }

    /** "12345678" → "1234 5678" (how the watch shows it, and how the field formats what was typed). */
    fun showCode(code: String): String =
        if (code.length == CODE_DIGITS) code.take(4) + " " + code.drop(4) else code

    /** A new watch's device id: "watch" and 16 lower-case hex digits ([DeviceLinkCodec.isWatchId] on the server). */
    fun newDeviceId(random: Random = Random.Default): String =
        ID_PREFIX + (1..16).joinToString("") { "0123456789abcdef"[random.nextInt(16)].toString() }

    fun isWatchId(id: String): Boolean = id.startsWith(ID_PREFIX)

    /** "Linked today" · "Linked yesterday" · "Linked Sat 10 Oct". */
    fun line(w: LinkedWatch, nowMs: Long, cal: LocalCalendar): String {
        val label = SearchRules.dayLabel(cal.epochDayOf(w.linkedAtMs), cal.epochDayOf(nowMs))
        return "Linked " + if (label == "Today" || label == "Yesterday") label.lowercase() else label
    }

    fun view(watches: List<LinkedWatch>, nowMs: Long, cal: LocalCalendar, problem: String? = null): WatchLinkView {
        val newest = watches.sortedWith(compareByDescending<LinkedWatch> { it.linkedAtMs }.thenBy { it.id })
        // Walk-through week 10, A11 (g12 5): the rows say which watch is linked and since when, so the card says only
        // what a linked watch does, the same with one watch or several (it read "Galaxy Watch is linked · …" over the
        // "Galaxy Watch · Linked today" row, and "2 watches are linked" dropped what they do).
        val summary = when (newest.size) {
            0 -> NONE_LINKED
            1 -> ONE_DOES
            else -> MANY_DO
        }
        return WatchLinkView(
            summary = summary,
            rows = newest.map { LinkedWatchRow(it.id, it.name, line(it, nowMs, cal)) },
            problem = problem,
        )
    }

    /**
     * The line under the code field: a wrong code is said only while the field still holds a code, so it never sits
     * under an empty field (walk-through A11); every other problem shows as it is.
     */
    fun problemShown(problem: String?, typed: String): String? =
        if (problem == WRONG_CODE && typed.isBlank()) null else problem

    /** The problem said on the page under the link row: not a wrong code (the sheet says it), not "not connected" (the dimmed row says it). */
    fun pageProblem(problem: String?): String? = problemShown(problem, "")?.takeIf { it != NOT_CONNECTED }

    // ---- linking from a sheet (walk-through week 5, A17: no open input boxes on a page) ----

    const val LINK_ROW = "+ Link a watch"
    const val LINK_ANOTHER_ROW = "+ Link another watch"
    const val CODE_SPOKEN = "Code from the watch"
    const val LINK = "Link"

    /**
     * Where the code comes from, said once on the page: under the link row (walk-through week 6, A17, g3b 8: the card's
     * help line said it over the row as well, naming "+ Link a watch" when the row read "+ Link another watch", and the
     * sheet said it a third time).
     */
    const val LINK_LINE = "Open Navilife on the watch for its $CODE_DIGITS-digit code"

    /**
     * Watch's card row where the open code field was: "+ Link a watch" (or "+ Link another watch" once one is linked)
     * with where the code comes from under it; it opens [linkSheet].
     */
    fun linkRow(linked: Int, problem: String? = null): GoalAddRow = GoalAddRow(
        if (linked > 0) LINK_ANOTHER_ROW else LINK_ROW,
        if (canOpenLink(problem)) LINK_LINE else LINK_WAITS,
    )

    /**
     * Walk-through week 6, A13 (g3b 9): with this device not connected to the server, no code can be checked, so the
     * link row is dimmed and not tappable, and says what to do instead of a lit "+ Link a watch" over a red line.
     */
    const val LINK_WAITS = "Connect this device to Navilife's server on Today first"

    /** Whether the link row opens its sheet: not while this device isn't connected to the server. */
    fun canOpenLink(problem: String?): Boolean = problem != NOT_CONNECTED

    /**
     * The sheet: the code with an example, where the watch shows it, Close · Link. Unlike an add sheet it stays open
     * while the server checks the code, closing once the watch is linked and saying a refusal inside it.
     */
    val linkSheet = GoalAddSheet(
        title = "Link a watch",
        hint = "1234 5678",
        spokenHint = CODE_SPOKEN,
        // Only what the row didn't say: how long a code lasts (A17, g3b 8: not where to find it a third time).
        note = "A code lasts $CODE_MINUTES minutes; the watch shows a new one when it runs out.",
        addLabel = LINK,
    )

    /** What the code field keeps of what was typed: digits and spaces, at most "1234 5678"'s nine characters. */
    fun typedCode(raw: String): String = raw.filter { it in '0'..'9' || it == ' ' }.take(CODE_DIGITS + 1)

    /** Link lights once something is typed (a short code is answered with [NOT_A_CODE], as the field's Link was). */
    fun canLink(typed: String, busy: Boolean): Boolean = !busy && typed.isNotBlank()

    /** The server's refusal (`code` · `wait` · `revoked`) in words. */
    fun refusal(reason: String?): String = when (reason) {
        "wait" -> TOO_MANY
        "revoked" -> UNLINKED_BEFORE
        else -> WRONG_CODE
    }

    // ---- the watch's own screen while it waits (slice 2 draws it) ----

    /** "Link to MEKA", "1234 5678", "On your phone: Ask → More → Watch", "9 min left" (or expired: tap for a new code). */
    fun codeScreen(code: String, expiresAtMs: Long, nowMs: Long): WatchCodeScreen {
        val leftMs = expiresAtMs - nowMs
        val expired = leftMs <= 0
        val minutes = ((leftMs + 59_999) / 60_000).coerceAtLeast(0)
        return WatchCodeScreen(
            title = "Link to Navilife",
            code = showCode(code),
            line = if (expired) "That code ran out" else "On your phone: Ask → More → Watch",
            left = when {
                expired -> "Tap for a new code"
                minutes <= 1 -> "Less than a minute left"
                else -> "$minutes min left"
            },
            expired = expired,
        )
    }

    // ---- Activity (ActivityKind.DEVICE): ids from the watch and the time, so both devices write the same entry once ----

    fun linkedId(deviceId: String): String = "d" + ActivityRules.fnv64("device:linked:$deviceId")
    fun unlinkedId(deviceId: String): String = "d" + ActivityRules.fnv64("device:unlinked:$deviceId")

    fun linkedSummary(name: String) = "Linked $name"
    fun unlinkedSummary(name: String) = "Unlinked $name"
    const val WHY_YOU = "You did this in Watch"
}
