package os.meka.backend

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import os.meka.core.domain.VoiceRecordingRules
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient
import software.amazon.awssdk.services.transcribe.TranscribeClient
import software.amazon.awssdk.services.transcribe.model.LanguageCode
import software.amazon.awssdk.services.transcribe.model.MediaFormat
import software.amazon.awssdk.services.transcribe.model.TranscriptionJobStatus
import java.util.UUID

/*
 * Better transcripts for callers' messages (call assistant polish 8d i, Meka 2026-10-09: his test message came back
 * from Twilio as "Of the origin."). Once the caller's recording is kept in MEKA's own bucket (8c), Amazon Transcribe in
 * MEKA's own AWS account (en-GB, batch) transcribes it there: the input is the kept recording, the output goes to the
 * same private bucket under voice/ (MEKA's KMS key), is read once and deleted at once, and the job itself is deleted
 * too. Twilio's words are the fallback when Transcribe fails or hears nothing. The words are display only (ADR-006).
 */

/** Turns a kept recording into words. */
fun interface Transcriber {
    /**
     * The words in the recording at [mediaKey] (a [VoiceRecordingRules.key]); "" when it was heard and nothing was
     * said, null when it couldn't be heard (short messages: the two aren't the same). Blocks.
     */
    fun transcribe(mediaKey: String): String?
}

/** The few Transcribe calls MEKA makes, so the polling and clean-up are testable without AWS. */
interface TranscribeJobs {
    fun start(job: String, mediaUri: String, outputBucket: String, outputKey: String)
    /** The job's state: "IN_PROGRESS", "QUEUED", "COMPLETED" or "FAILED". */
    fun status(job: String): String
    fun delete(job: String)
    /** Why a "FAILED" job failed, in the service's words; null when it doesn't say. */
    fun reason(job: String): String? = null
}

object Transcripts {
    /** A short message is usually done within a minute; past this, Twilio's words stand. */
    const val DEADLINE_MS = 5 * 60_000L
    const val POLL_MS = 4_000L
    const val JOB_PREFIX = "meka-voice-"

    /** Where Transcribe writes its result for the recording at [mediaKey]: beside it, under voice/ (the 30-day backstop). */
    fun outputKey(mediaKey: String): String {
        require(mediaKey.startsWith(VoiceRecordingRules.PREFIX) && mediaKey.endsWith(".mp3"))
        return mediaKey.removeSuffix(".mp3") + ".transcript.json"
    }

    /** The transcript in Transcribe's result JSON (`results.transcripts[0].transcript`); null when absent or blank. */
    fun text(json: String): String? = runCatching {
        val results = Json.parseToJsonElement(json) as JsonObject
        val transcripts = (results["results"] as JsonObject)["transcripts"] as JsonArray
        transcripts.joinToString(" ") { ((it as JsonObject)["transcript"])!!.jsonPrimitive.content }
    }.getOrNull()?.replace(Regex("\\s+"), " ")?.trim()?.takeIf { it.isNotEmpty() }

    /** Whether the result is whole and simply holds no words: the recording was heard and nothing was said. */
    fun silent(json: String): Boolean = text(json) == null && runCatching {
        ((Json.parseToJsonElement(json) as JsonObject)["results"] as JsonObject)["transcripts"] as JsonArray
    }.isSuccess

    private val outcomes = java.util.concurrent.ConcurrentHashMap<String, Int>()

    /** One more recording ended as [outcome]: "words", "silence" or why it couldn't be heard. Never a word of it. */
    fun tally(outcome: String) {
        val key = outcome.replace(Regex("[^A-Za-z0-9 .,:'-]"), " ").trim().take(90)
        if (outcomes.size < 20 || outcomes.containsKey(key)) outcomes.merge(key, 1, Int::plus)
    }

    /** "transcribed since start: 2 words, 9 silence"; null before the first. */
    fun report(): String? = outcomes.toSortedMap().takeIf { it.isNotEmpty() }
        ?.entries?.joinToString(", ", prefix = "transcribed since start: ") { "${it.value} ${it.key}" }

    /** A failure's name for the report: the service's own error code, else the exception's class. */
    fun failure(e: Throwable): String =
        (e as? software.amazon.awssdk.awscore.exception.AwsServiceException)?.awsErrorDetails()?.errorCode() ?: e::class.simpleName ?: "error"
}

/**
 * Amazon Transcribe on MEKA's own bucket: starts a job on the kept recording, waits for it (at most
 * [Transcripts.DEADLINE_MS]), reads the result through [store] and then deletes the result and the job, whatever
 * happened. Nothing leaves MEKA's AWS account.
 */
class BatchTranscriber(
    private val jobs: TranscribeJobs,
    private val bucket: String,
    private val store: RecordingStore,
    private val now: () -> Long = System::currentTimeMillis,
    private val sleep: (Long) -> Unit = Thread::sleep,
    private val newJobName: () -> String = { Transcripts.JOB_PREFIX + UUID.randomUUID() },
    /** How each recording ended ([Transcripts.tally]), so silence and a failure can be told apart in the deploy report. */
    private val outcome: (String) -> Unit = Transcripts::tally,
) : Transcriber {
    override fun transcribe(mediaKey: String): String? {
        val outKey = Transcripts.outputKey(mediaKey)
        val job = newJobName()
        var started = false
        try {
            jobs.start(job, "s3://$bucket/$mediaKey", bucket, outKey)
            started = true
            val deadline = now() + Transcripts.DEADLINE_MS
            while (true) {
                when (jobs.status(job)) {
                    "COMPLETED" -> break
                    "FAILED" -> {
                        outcome("job failed: " + (runCatching { jobs.reason(job) }.getOrNull() ?: "no reason given"))
                        return null
                    }
                }
                if (now() >= deadline) {
                    outcome("timed out")
                    return null
                }
                sleep(Transcripts.POLL_MS)
            }
            val json = store.get(outKey)?.decodeToString()
            val words = json?.let(Transcripts::text)
            val silent = words == null && json != null && Transcripts.silent(json)
            outcome(if (words != null) "words" else if (silent) "silence" else if (json == null) "no result file" else "unreadable result")
            return words ?: "".takeIf { silent }
        } catch (e: Exception) {
            outcome((if (started) "stopped: " else "not started: ") + Transcripts.failure(e))
            throw e
        } finally {
            // Read once, then gone: the words live on only in the summary.
            runCatching { store.delete(outKey) }
            if (started) runCatching { jobs.delete(job) }
        }
    }
}

/** The AWS side of [TranscribeJobs]: en-GB, MP3, output encrypted with MEKA's KMS key when one is given. */
class AwsTranscribeJobs(private val kmsKeyId: String?) : TranscribeJobs {
    private val client = TranscribeClient.builder().httpClient(UrlConnectionHttpClient.create()).build()

    override fun start(job: String, mediaUri: String, outputBucket: String, outputKey: String) {
        client.startTranscriptionJob { r ->
            r.transcriptionJobName(job)
                .languageCode(LanguageCode.EN_GB)
                .mediaFormat(MediaFormat.MP3)
                .media { it.mediaFileUri(mediaUri) }
                .outputBucketName(outputBucket)
                .outputKey(outputKey)
            kmsKeyId?.let { r.outputEncryptionKMSKeyId(it) }
        }
    }

    override fun status(job: String): String =
        client.getTranscriptionJob { it.transcriptionJobName(job) }.transcriptionJob().transcriptionJobStatus().let {
            if (it == TranscriptionJobStatus.UNKNOWN_TO_SDK_VERSION) "IN_PROGRESS" else it.toString()
        }

    override fun reason(job: String): String? =
        client.getTranscriptionJob { it.transcriptionJobName(job) }.transcriptionJob().failureReason()

    override fun delete(job: String) {
        client.deleteTranscriptionJob { it.transcriptionJobName(job) }
    }
}
