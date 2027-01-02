package os.meka.backend

import os.meka.backend.HostingChecks.State
import os.meka.core.wire.NotifyDiagnosticsCodec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Hosting cost cut, step 3: the switch's fuller checks read from the server's own report. */
class HostingChecksTest {
    private fun latest(loops: String? = "bank 1 min ago · mail and calendars 3 min ago", voice: String? = "Google voice on · probe clip 4 KB", mail: List<NotifyDiagnosticsCodec.Entry>? = null) =
        NotifyDiagnosticsCodec.Latest(null, loops = loops, voice = voice, mail = mail)

    private fun states(l: NotifyDiagnosticsCodec.Latest?, error: String? = null) =
        HostingChecks.checks(l, error).associate { it.name to it.state }

    @Test
    fun aHealthyServerPassesEveryCheck() {
        assertEquals(mapOf("sync" to State.OK, "mail" to State.OK, "speech" to State.OK), states(latest()))
        assertTrue(HostingChecks.settled(latest()))
    }

    @Test
    fun noReportFailsEverything() {
        val c = HostingChecks.checks(null, "502 Bad Gateway")
        assertTrue(c.all { it.state == State.FAIL })
        assertTrue(c.first().detail.contains("502"))
        assertFalse(HostingChecks.settled(null))
    }

    @Test
    fun theMailPollMustHaveTurnedRecently() {
        assertEquals(State.OK, HostingChecks.mail(latest(loops = "mail and calendars 40 s ago")).state)
        assertEquals(State.OK, HostingChecks.mail(latest(loops = "mail and calendars 10 min ago")).state)
        assertEquals(State.FAIL, HostingChecks.mail(latest(loops = "mail and calendars 11 min ago")).state)
        assertEquals(State.FAIL, HostingChecks.mail(latest(loops = "mail and calendars 2 h ago")).state)
        val stuck = HostingChecks.mail(latest(loops = "bank 1 min ago · mail and calendars ${LoopBoard.RUNNING} 12 min (Integrations.syncAll:570)"))
        assertEquals(State.FAIL, stuck.state)
        assertTrue(stuck.detail.contains("12 min"))
        // A fresh server: keep waiting while the first turn runs.
        val first = latest(loops = "bank on its first turn · mail and calendars on its first turn")
        assertEquals(State.FAIL, HostingChecks.mail(first).state)
        assertFalse(HostingChecks.settled(first))
        // A server with no mail poll at all has nothing to wait for.
        assertEquals(State.OFF, HostingChecks.mail(latest(loops = "bank 1 min ago")).state)
        assertTrue(HostingChecks.settled(latest(loops = "bank 1 min ago")))
        assertEquals(State.OFF, HostingChecks.mail(latest(loops = null)).state)
    }

    @Test
    fun accountsAreDescribedNotJudged() {
        val mail = listOf(
            NotifyDiagnosticsCodec.Entry(0, "Personal", "Personal Gmail · ok · checked 07:00"),
            NotifyDiagnosticsCodec.Entry(0, "Work", "Work Outlook · needs_reconnect · checked never"),
        )
        val c = HostingChecks.mail(latest(mail = mail))
        assertEquals(State.OK, c.state)
        assertTrue(c.detail.contains("2 accounts, 1 flagged"))
        assertFalse(c.detail.contains("Personal"))
    }

    @Test
    fun theVoiceProbeMustMakeAClip() {
        assertEquals(State.OK, HostingChecks.speech("Google voice on · probe clip 4 KB").state)
        assertEquals(State.FAIL, HostingChecks.speech("Google voice on · probe clip failed (403)").state)
        assertEquals(State.FAIL, HostingChecks.speech("off · the Google secret holds no key").state)
        assertEquals(State.OFF, HostingChecks.speech(null).state)
        assertEquals(State.FAIL, HostingChecks.speech("Google voice on · 60 voices · probe clip skipped · past the free tier's limit · Polly 8 voices").state)
    }

    /** The first deploy's report (2027-01-02): the Google probe worked, the Gemini voice's once-a-day probe hadn't. */
    @Test
    fun theGeminiVoicesDailyProbeIsNamedNotJudged() {
        val line = "Google voice on · 60 Chirp 3 HD voices (30 British) · probe clip 7 KB in 333 ms · 2k of 1M characters in 2027-01 · Polly 8 voices" +
            " · Gemini voice (gemini-tts): probe clip failed (429 quota) · checked 06:00 UTC, once a day"
        val c = HostingChecks.speech(line)
        assertEquals(State.OK, c.state)
        assertTrue(c.detail.contains("Gemini voice's daily probe failed (429 quota)"), c.detail)
        val fine = HostingChecks.speech("Google voice on · probe clip 7 KB · Polly 8 voices · Gemini voice on · probe clip in Charon 20 KB · checked 06:00 UTC, once a day")
        assertEquals(State.OK, fine.state)
        assertTrue(fine.detail.endsWith("the Gemini voice's daily probe made a clip"))
        assertEquals(State.FAIL, HostingChecks.speech("Google voice on · probe clip failed (IOException: x) · Polly 8 voices · Gemini voice on · probe clip in Charon 20 KB").state)
    }

    @Test
    fun linesAreOnePerCheckForTheTool() {
        val lines = HostingChecks.lines(HostingChecks.checks(latest(), null))
        assertEquals(listOf("sync", "mail", "speech"), lines.map { it.split(' ')[1] })
        assertTrue(lines.all { it.startsWith("hosting ") && it.split(' ')[2] in setOf("ok", "off", "fail") })
    }
}
