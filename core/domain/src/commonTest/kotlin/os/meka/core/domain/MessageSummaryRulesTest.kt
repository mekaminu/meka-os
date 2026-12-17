package os.meka.core.domain

import os.meka.core.sync.FieldValue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Voice messages with words but no one-line summary (2026-12-17): which are read again, and what a summary may show. */
class MessageSummaryRulesTest {
    private val now = 1_791_450_000_000L
    private val hour = 60 * 60_000L

    private fun held(agoMs: Long, text: String? = "Hi it's Alex about the parcel", vararg extra: Pair<String, FieldValue>) = buildMap {
        put(HeldMessageFields.KIND, FieldValue.Text(CaptureKind.VOICE_MESSAGE.name))
        put(HeldMessageFields.APP, FieldValue.Text(CaptureApp.PHONE.name))
        put(HeldMessageFields.AT, FieldValue.Int64(now - agoMs))
        text?.let { put(HeldMessageFields.TEXT, FieldValue.Text(it)) }
        putAll(extra)
    }

    @Test
    fun onlyMessagesWithWordsAndNoSummaryAreReadAgainNewestFirst() {
        val on = FieldValue.Bool(true)
        val found = MessageSummaryRules.missing(
            mapOf(
                "old" to held(20 * 24 * hour),
                "new" to held(hour, "Ring me back please", HeldMessageFields.INTRO to FieldValue.Text("Sam from the garage")),
                "same" to held(2 * hour, "It's Sam calling", HeldMessageFields.INTRO to FieldValue.Text("It's Sam calling")),
                "has one" to held(hour, "Ring me back please", HeldMessageFields.SUMMARY to FieldValue.Text("Ring back")),
                "no words" to held(hour, null),
                "robocall" to held(hour, "1 1 6"),
                "just taken" to held(60_000),
                "too old" to held(31L * 24 * hour),
                "words gone" to held(hour, "Ring me back please", HeldMessageFields.CLEARED to on),
                "done, kept" to held(3 * hour, "Ring me back please", HeldMessageFields.CLEARED to on, HeldMessageFields.KEPT_ON_DONE to on),
                "a text" to held(hour) + (HeldMessageFields.KIND to FieldValue.Text(CaptureKind.MESSAGE.name)),
            ),
            now,
        )
        assertEquals(listOf("new", "same", "done, kept", "old"), found.keys.toList())
        assertEquals("Sam from the garage. Ring me back please", found["new"])
        assertEquals("It's Sam calling", found["same"])
        assertFalse(MessageSummaryRules.worthOne("Of the."))
        assertTrue(MessageSummaryRules.worthOne("Of the garage"))
    }

    @Test
    fun aPhoneNumberIsLeftOutOfASummaryNotTheWholeSummary() {
        assertEquals("Dentist confirming Thursday 3pm", CallNoticeRules.withoutNumbers("Dentist confirming Thursday 3pm"))
        assertEquals("Garage: car ready, call back", CallNoticeRules.withoutNumbers("Garage: car ready, call back on 07700 900123"))
        assertEquals("Call back", CallNoticeRules.withoutNumbers("Call back on +44 (0)1632 960-001."))
        assertEquals("Ring Sam, car ready", CallNoticeRules.withoutNumbers("Ring Sam 01632960001, car ready"))
        assertNull(CallNoticeRules.withoutNumbers("07700 900123"))
        assertNull(CallNoticeRules.withoutNumbers("Ring 07700 900123"))
        // Short numbers are the message's own.
        assertEquals("Order 12345 arrives 14 October 2026", CallNoticeRules.withoutNumbers("Order 12345 arrives 14 October 2026"))
    }

    @Test
    fun theReportSaysWhyThereIsNoSummary() {
        val e = AssistantCallReportRules.entries(mapOf("h1" to held(hour)), summaryWhy = { "the AI is off".takeIf { _ -> it == "h1" } }).single()
        assertTrue(AssistantCallReportRules.line(e).endsWith(" · no AI summary (the AI is off)"), AssistantCallReportRules.line(e))
        val done = AssistantCallReportRules.entries(mapOf("h1" to held(hour, "Ring me back please", HeldMessageFields.SUMMARY to FieldValue.Text("Ring back"))), summaryWhy = { "x" }).single()
        assertTrue(AssistantCallReportRules.line(done).endsWith(" · AI summary 9 chars"))
    }
}
