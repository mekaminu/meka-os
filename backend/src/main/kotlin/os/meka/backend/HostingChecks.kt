package os.meka.backend

import os.meka.core.wire.NotifyDiagnosticsCodec

/**
 * Hosting cost cut, step 3 (the switch's fuller checks): what the server's own report says about the parts a move
 * could break, read through the public address with the publisher's signed request. Three checks:
 *  - `sync`: a signed request reached the app and its database answered (the report itself is that proof).
 *  - `mail`: the mail-and-calendars loop finished a turn within [MAIL_FRESH_MIN] minutes (a fresh server's first turn
 *    starts 30 s after start, then every 5 min), so mail is being polled from this server. Each account's own state is
 *    only described: an account that needed reconnecting before the move isn't the move's fault.
 *  - `speech`: Navilife's voice probe (one short clip in the Google voice) worked.
 * Each is `ok`, `off` (not set up on this server) or `fail`. `tools/hosting-check.py` adds the call service's webhook
 * and Live socket and compares a switch's checks with the ones taken before it. Counts and states only, never an
 * address or a name.
 */
object HostingChecks {
    enum class State { OK, OFF, FAIL }

    data class Check(val name: String, val state: State, val detail: String)

    const val MAIL_FRESH_MIN = 10L

    private val mailTurn = Regex("mail and calendars (\\d+) (s|min|h) ago")

    fun checks(l: NotifyDiagnosticsCodec.Latest?, error: String?): List<Check> {
        if (l == null) {
            val why = "couldn't read the server's report (${error?.take(120) ?: "no answer"})"
            return listOf(Check("sync", State.FAIL, why), Check("mail", State.FAIL, why), Check("speech", State.FAIL, why))
        }
        return listOf(Check("sync", State.OK, "a signed request through the public address reached the app and its database"), mail(l), speech(l.voice))
    }

    fun mail(l: NotifyDiagnosticsCodec.Latest): Check {
        val loops = l.loops ?: return Check("mail", State.OFF, "the server doesn't report its background loops")
        val accounts = l.mail.orEmpty()
        val flagged = accounts.count { e -> e.detail.contains(" · error") || e.detail.contains(" · needs_reconnect") }
        val about = when {
            accounts.isEmpty() -> "no mail account connected"
            flagged == 0 -> "${accounts.size} account${if (accounts.size == 1) "" else "s"}, none flagged"
            else -> "${accounts.size} accounts, $flagged flagged (as before the move, see Mail autopilot)"
        }
        val turn = mailTurn.find(loops)
        return when {
            turn != null -> {
                val n = turn.groupValues[1].toLong()
                val fresh = when (turn.groupValues[2]) { "s" -> true; "min" -> n <= MAIL_FRESH_MIN; else -> false }
                Check("mail", if (fresh) State.OK else State.FAIL, "the mail poll's last turn ended ${n} ${turn.groupValues[2]} ago · $about")
            }
            "mail and calendars ${LoopBoard.RUNNING}" in loops -> Check("mail", State.FAIL, "the mail poll is stuck: ${loops.substringAfter("mail and calendars ").substringBefore(" · ")}")
            "mail and calendars on its first turn" in loops -> Check("mail", State.FAIL, "the mail poll hasn't finished its first turn yet · $about")
            else -> Check("mail", State.OFF, "no mail poll on this server ($about)")
        }
    }

    /**
     * The Google voice's probe (made on each read) decides; the Gemini voice's probe is once a day and kept in the
     * database, so a failure there says nothing about this server: it is named, not judged.
     */
    fun speech(line: String?): Check {
        if (line == null) return Check("speech", State.OFF, "the server doesn't report Navilife's voice")
        val google = line.substringBefore(GEMINI)
        val gemini = line.substringAfter(GEMINI, "").takeIf { it.isNotEmpty() }
        val geminiNote = when {
            gemini == null -> ""
            "probe clip failed" in gemini -> " · the Gemini voice's daily probe failed (${gemini.substringAfter("probe clip failed").substringBefore(" · ").trim().removeSurrounding("(", ")").take(80)})"
            "probe skipped" in gemini -> " · the Gemini voice's daily probe was skipped"
            else -> " · the Gemini voice's daily probe made a clip"
        }
        return if (google.startsWith("Google voice on") && "probe clip failed" !in google && "probe clip skipped" !in google) {
            Check("speech", State.OK, "the Google voice's probe made a clip$geminiNote")
        } else {
            Check("speech", State.FAIL, google.take(160) + geminiNote)
        }
    }

    private const val GEMINI = " · Gemini voice"

    /** Whether waiting longer can't change the answer: the mail poll has had its turn (or has none to have). */
    fun settled(l: NotifyDiagnosticsCodec.Latest?): Boolean = l != null && mail(l).state != State.FAIL

    /** `hosting <name> <ok|off|fail> <detail>`, one per check, read by tools/hosting-check.py. */
    fun lines(checks: List<Check>): List<String> =
        checks.map { "hosting ${it.name} ${it.state.name.lowercase()} ${it.detail.replace('\n', ' ')}" }
}
