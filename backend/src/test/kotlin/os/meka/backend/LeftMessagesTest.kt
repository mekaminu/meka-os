package os.meka.backend

import os.meka.core.domain.CallAssistantRules
import os.meka.core.domain.EntityTypes
import os.meka.core.domain.HeldMessageFields
import os.meka.core.domain.LeftMessageRules
import os.meka.core.domain.VoiceRecordingRules
import os.meka.core.domain.WorkFields
import os.meka.core.domain.WorkMode
import os.meka.core.sync.FieldValue
import os.meka.core.sync.Hlc
import os.meka.core.sync.InMemoryServerOpStore
import os.meka.core.sync.Op
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Short messages (2026-12-17): every message of about seven seconds or less had stayed without words or a recording
 * since October, because the phone service never reported back on them. The server now looks for those itself.
 */
class LeftMessagesTest {
    private val token = "twilio-auth-token-for-tests"
    private val sid = "AC" + "0123456789abcdef".repeat(2)
    private val ops = InMemoryServerOpStore()
    private var nowMs = 1_791_450_000_000L // 2026-10-08 09:00 UTC
    private var seq = 0
    private val store = InMemoryRecordingStore { nowMs }
    private val mp3 = byteArrayOf(0x49, 0x44, 0x33, 4, 0, 0, 0, 0, 0, 1)
    private var heard: String? = "It's Alex, ring me."
    private val transcribed = mutableListOf<String>()

    private val asked = mutableListOf<String>()
    private val deleted = mutableListOf<String>()
    private var list: (String) -> HttpFetched = { json("""{"recordings":[],"next_page_uri":null}""") }
    private var media: () -> HttpFetched = { HttpFetched(200, mp3) }
    private val twilio = TwilioVoice(
        authToken = { token }, accountSid = { sid },
        delete = { url, _ -> deleted += url.substringAfterLast('/').removeSuffix(".json"); 204 },
        get = { url, headers ->
            assertTrue(headers.containsKey("Authorization"))
            if (url.contains("/Recordings.json?")) { asked += url; list(url) } else media()
        },
    )
    private val assistant = CallAssistant(
        ops, FieldReader.scanning(ops), household = { "hh" }, now = { nowMs }, recordings = store,
        transcriber = { key -> transcribed += key; heard }, heldMessages = ::held,
    )

    private fun json(s: String) = HttpFetched(200, s.encodeToByteArray())
    private fun call(n: Int) = "CA" + n.toString().padStart(32, '0')
    private fun rec(n: Int) = "RE" + n.toString().padStart(32, '0')
    private fun id(n: Int) = CallAssistantRules.heldId("twilio", call(n))
    private fun row(n: Int, source: String = "RecordVerb", status: String = "completed") =
        """{"sid":"${rec(n)}","call_sid":"${call(n)}","source":"$source","status":"$status","duration":"5"}"""
    private fun listing(vararg rows: String) { list = { json("""{"recordings":[${rows.joinToString(",")}],"next_page_uri":null}""") } }

    private fun held(hh: String): Map<String, Map<String, FieldValue>> =
        ops.after(hh, 0, 1_000).map { it.op }.filter { it.entityType == EntityTypes.HELD_MESSAGE }
            .groupBy { it.entityId }.mapValues { (_, all) -> all.groupBy { it.field }.mapValues { (_, f) -> f.maxBy { it.hlc }.value } }

    private fun field(n: Int, f: String) = held("hh")[id(n)]?.get(f)

    private fun set(type: String, entity: String, field: String, value: FieldValue) {
        ops.append(Op("t${seq++}", "hh", type, entity, field, value, Hlc(nowMs, seq, "fold"), emptyList(), "fold"))
    }

    private fun message(n: Int, seconds: Int = 5) {
        assistant.handle("twilio", VoiceEvent.Recorded(call(n), "07700 900123", seconds))
    }

    private fun pass(ms: Long) { nowMs += ms }

    @Test
    fun aShortMessageWithNoCallbackGetsItsWordsAndItsRecording() {
        message(1)
        assertFalse(assistant.settleDue())
        assertEquals(0, assistant.settleLeft(twilio))
        assertTrue(asked.isEmpty()) // its callback may still come

        pass(LeftMessageRules.CALLBACK_MS)
        assertTrue(assistant.settleDue())
        listing(row(1))
        assertEquals(1, assistant.settleLeft(twilio))
        assertEquals(listOf("https://api.twilio.com/2010-04-01/Accounts/$sid/Recordings.json?DateCreated%3E=2026-10-08&PageSize=200"), asked)
        assertEquals(FieldValue.Text("It's Alex, ring me."), field(1, HeldMessageFields.TEXT))
        assertEquals(FieldValue.Bool(true), field(1, HeldMessageFields.AUDIO))
        assertEquals(setOf("voice/hh/${id(1)}.mp3"), store.objects.keys)
        assertEquals(listOf(rec(1)), deleted)
        assertEquals("short messages: 1 waiting, 0 to hear again, 1 at the phone service, 1 finished, 1 with words", assistant.leftReport())

        // Finished: nothing is asked or heard again.
        assertEquals(0, assistant.settleLeft(twilio))
        assertFalse(assistant.settleDue())
        assertEquals(1, asked.size)
        assertEquals(1, transcribed.size)
    }

    @Test
    fun aSilentOneSaysNoWordsCameThroughAndCanStillBePlayed() {
        heard = "" // heard, and nothing was said
        message(1)
        pass(LeftMessageRules.CALLBACK_MS)
        listing(row(1))
        assertEquals(1, assistant.settleLeft(twilio))
        assertEquals(FieldValue.Bool(true), field(1, HeldMessageFields.NO_TRANSCRIPT))
        assertEquals(FieldValue.Bool(true), field(1, HeldMessageFields.AUDIO))
        assertEquals(listOf(rec(1)), deleted)
    }

    @Test
    fun aMessagePastItsDaysIsHeardForItsWordsAndNotKept() {
        message(1)
        message(2)
        pass(VoiceRecordingRules.KEEP_MS + 1)
        listing(row(1))
        assertEquals(2, assistant.settleLeft(twilio))
        assertEquals(FieldValue.Text("It's Alex, ring me."), field(1, HeldMessageFields.TEXT))
        assertNull(field(1, HeldMessageFields.AUDIO))
        assertTrue(store.objects.isEmpty())
        assertEquals(listOf(rec(1)), deleted)
        // The service has none for the second: there are no words to come.
        assertEquals(FieldValue.Bool(true), field(2, HeldMessageFields.NO_TRANSCRIPT))
    }

    @Test
    fun aFailedTranscriptionIsNotSilenceItIsHeardAgainWhileTheServiceHoldsIt() {
        heard = null // Transcribe failed
        message(1)
        pass(VoiceRecordingRules.KEEP_MS + 1)
        listing(row(1))
        assertEquals(1, assistant.settleLeft(twilio))
        assertEquals(FieldValue.Bool(true), field(1, HeldMessageFields.NO_TRANSCRIPT))
        assertTrue(deleted.isEmpty())

        heard = "It's Alex, ring me."
        assertEquals(1, assistant.settleLeft(twilio))
        assertEquals(FieldValue.Text("It's Alex, ring me."), field(1, HeldMessageFields.TEXT))
        assertEquals("short messages: 0 waiting, 1 to hear again, 1 at the phone service, 1 finished, 1 with words", assistant.leftReport())
        assertEquals(listOf(rec(1)), deleted)
        assertEquals(2, transcribed.size)
    }

    @Test
    fun aSilentOldOneIsDeletedFromTheServiceAndNotHeardTwice() {
        heard = ""
        message(1)
        pass(VoiceRecordingRules.KEEP_MS + 1)
        listing(row(1))
        assertEquals(1, assistant.settleLeft(twilio))
        assertEquals(listOf(rec(1)), deleted)
        listing()
        assertEquals(0, assistant.settleLeft(twilio))
        assertEquals(1, transcribed.size)
    }

    @Test
    fun nothingIsDecidedWhileTheServiceCantBeAskedOrTheRecordingCantBeFetched() {
        message(1)
        pass(2 * LeftMessageRules.LOST_MS)
        list = { HttpFetched(500, ByteArray(0)) }
        assertEquals(0, assistant.settleLeft(twilio))
        assertEquals("short messages: 1 waiting, the phone service couldn't be asked", assistant.leftReport())
        listing(row(1))
        media = { HttpFetched(503, ByteArray(0)) }
        assertEquals(0, assistant.settleLeft(twilio))
        assertTrue(assistant.leftReport()!!.endsWith(", 1 couldn't be fetched"))
        listing(row(1, status = "processing"))
        assertEquals(0, assistant.settleLeft(twilio))
        assertNull(field(1, HeldMessageFields.NO_TRANSCRIPT))
        assertTrue(deleted.isEmpty())

        listing(row(1))
        media = { HttpFetched(200, mp3) }
        assertEquals(1, assistant.settleLeft(twilio))
        assertEquals(listOf(rec(1)), deleted)
    }

    @Test
    fun aMissingRecordingIsGivenAnHour() {
        message(1)
        pass(LeftMessageRules.CALLBACK_MS)
        assertEquals(0, assistant.settleLeft(twilio))
        assertNull(field(1, HeldMessageFields.NO_TRANSCRIPT))
        pass(LeftMessageRules.LOST_MS)
        assertEquals(1, assistant.settleLeft(twilio))
        assertEquals(FieldValue.Bool(true), field(1, HeldMessageFields.NO_TRANSCRIPT))
    }

    @Test
    fun dontKeepHoldsItOnlyToHearItAndADeletedRecordingIsNeverHeard() {
        set(EntityTypes.CONTEXT_MODE, WorkMode.ENTITY_ID, WorkFields.RECORDING_DAYS, FieldValue.Int64(0))
        message(1)
        message(2)
        set(EntityTypes.HELD_MESSAGE, id(2), HeldMessageFields.RECORDING_DELETED, FieldValue.Bool(true))
        pass(LeftMessageRules.CALLBACK_MS)
        listing(row(1), row(2))
        assertEquals(2, assistant.settleLeft(twilio))
        assertEquals(listOf("voice/hh/${id(1)}.mp3"), transcribed)
        assertNull(field(1, HeldMessageFields.AUDIO))
        assertTrue(store.objects.isEmpty())
        assertEquals(setOf(rec(1), rec(2)), deleted.toSet())
    }

    @Test
    fun theListIsReadPageByPageAndOnlyCallersMessagesOnThisAccountCount() {
        list = { url ->
            when {
                url.endsWith("&PageSize=200") -> json("""{"recordings":[${row(1)},${row(2, source = "StartCallRecordingAPI")}],"next_page_uri":"/2010-04-01/Accounts/$sid/Recordings.json?Page=1"}""")
                else -> json("""{"recordings":[${row(3, status = "processing")}],"next_page_uri":"https://elsewhere.example/Recordings.json?x"}""")
            }
        }
        assertEquals(listOf(LeftRecording(call(1), rec(1), true), LeftRecording(call(3), rec(3), false)), twilio.leftRecordings(nowMs))
        assertEquals(2, asked.size)
        assertNull(TwilioVoice(authToken = { token }, get = { _, _ -> json("{}") }).leftRecordings(nowMs))
        list = { json("not json") }
        assertNull(twilio.leftRecordings(nowMs))
    }
}
