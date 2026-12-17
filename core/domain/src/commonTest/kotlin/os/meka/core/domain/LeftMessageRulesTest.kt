package os.meka.core.domain

import os.meka.core.sync.FieldValue
import kotlin.test.Test
import kotlin.test.assertEquals

/** Short messages: which of the assistant's messages are still waiting for their words. */
class LeftMessageRulesTest {
    private val now = 1_800_000_000_000L
    private val minute = 60_000L

    private fun message(ageMs: Long, vararg more: Pair<String, FieldValue>) = mapOf(
        HeldMessageFields.KIND to FieldValue.Text(CaptureKind.VOICE_MESSAGE.name),
        HeldMessageFields.APP to FieldValue.Text(CaptureApp.PHONE.name),
        HeldMessageFields.AT to FieldValue.Int64(now - ageMs),
    ) + more

    @Test
    fun onlyAMessageWithNeitherWordsNorNoneIsWaitingNewestFirst() {
        val yes = FieldValue.Bool(true)
        val held = mapOf(
            "old" to message(10 * 24 * 60 * minute),
            "new" to message(5 * minute),
            "words" to message(5 * minute, HeldMessageFields.TEXT to FieldValue.Text("Ring me back")),
            "none" to message(5 * minute, HeldMessageFields.NO_TRANSCRIPT to yes),
            "blankedByDone" to message(5 * minute, HeldMessageFields.CLEARED to yes, HeldMessageFields.TEXT to FieldValue.Null),
            "keptOnDone" to message(6 * minute, HeldMessageFields.CLEARED to yes, HeldMessageFields.KEPT_ON_DONE to yes),
            "chat" to (message(5 * minute) + (HeldMessageFields.KIND to FieldValue.Text(CaptureKind.MESSAGE.name))),
        )
        assertEquals(listOf("new", "keptOnDone", "old"), LeftMessageRules.waiting(held, now).keys.toList())
        assertEquals(listOf("none"), LeftMessageRules.unheard(held, now).keys.toList())
    }

    @Test
    fun itsCallbackGetsAFewMinutesFirstAndAMonthIsTheLimit() {
        val held = mapOf(
            "early" to message(LeftMessageRules.CALLBACK_MS - 1), "due" to message(LeftMessageRules.CALLBACK_MS),
            "last" to message(LeftMessageRules.LOOK_BACK_MS), "past" to message(LeftMessageRules.LOOK_BACK_MS + 1),
        )
        assertEquals(setOf("due", "last"), LeftMessageRules.waiting(held, now).keys)
    }
}
