package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Coloured tags, slice 5: Obi hears the tags, tags what he adds with "#office", and "what are my office tasks?" is answered. */
class TaskTagAskTest {
    private val tags = TaskTagRules.DEFAULTS + TaskTag("tgym", "Side hustle", TagColour.VIOLET, 9_000)
    private val hour = 3_600_000L
    private val cal = LocalCalendar.fixedOffset(hour)
    private val thu = CivilDate.toEpochDay(2026, 10, 8)
    private val now = cal.toEpochMs(thu, 10 * 60)

    @Test
    fun aTagQuestionIsReadWithItsDay() {
        assertEquals(TagAskQuestion(tags[0], tomorrow = false), TagAskRules.request("What are my office tasks today?", tags))
        assertEquals(TagAskQuestion(tags[0], tomorrow = false), TagAskRules.request("Obi, what are my work tasks", tags))
        assertEquals(TagAskQuestion(tags[2], tomorrow = true), TagAskRules.request("any #family tasks tomorrow?", tags))
        assertEquals("tgym", TagAskRules.request("show me my side hustle tasks", tags)?.tag?.id)
        assertEquals("friends", TagAskRules.request("what friend jobs have I got", tags)?.tag?.id)
        // Not a question about one tag's tasks today or tomorrow: left to Obi.
        assertNull(TagAskRules.request("add an office task to call the bank", tags))
        assertNull(TagAskRules.request("what are my office tasks this week?", tags))
        assertNull(TagAskRules.request("what are my office and home tasks?", tags))
        assertNull(TagAskRules.request("what's on at the office today?", tags))
        assertNull(TagAskRules.request("what are my tasks today?", tags))
        assertNull(TagAskRules.request("what are my office tasks?", emptyList()))
    }

    @Test
    fun theAnswerNamesTheOpenOnesInOrderAndCountsTheDone() {
        val q = TagAskQuestion(tags[0], tomorrow = false)
        assertEquals("Nothing tagged Office today.", TagAskRules.answer(q, emptyList()))
        assertEquals("Nothing tagged Office tomorrow.", TagAskRules.answer(q.copy(tomorrow = true), emptyList()))
        val rows = listOf(TagAskRow("Call the bank", "10:00", false), TagAskRow("Send the report", null, false), TagAskRow("Book the MOT", null, true))
        assertEquals("2 Office tasks today: Call the bank at 10:00 and Send the report. 1 more is done.", TagAskRules.answer(q, rows))
        assertEquals("One Office task today: Send the report.", TagAskRules.answer(q, rows.subList(1, 2)))
        assertEquals("Your one Office task today is done.", TagAskRules.answer(q, rows.subList(2, 3)))
        assertEquals("Both Office tasks today are done.", TagAskRules.answer(q, List(2) { TagAskRow("x", null, true) }))
        val many = (1..8).map { TagAskRow("Task $it", null, false) }
        assertEquals("8 Office tasks today: Task 1, Task 2, Task 3, Task 4, Task 5, Task 6 and 2 more.", TagAskRules.answer(q, many))
    }

    @Test
    fun obisHashTagPutsTheTagOnTheCardAndATagHeDoesntHaveStaysAsTyped() {
        fun card(title: String) = AskRules.card(AskRawAction("add_task", title = title), AskContext.EMPTY, emptyMap(), now, cal, tags = tags)
        val tagged = assertNotNull(card("Call the bank #office"))
        assertEquals(AskProposal.AddTask("Call the bank", null, null, "office", "Office"), tagged.proposal)
        assertEquals("Add “Call the bank” · Office", tagged.line)
        assertEquals("Added “Call the bank” · Office", AskRules.doneLine(tagged.proposal, thu))
        val plain = assertNotNull(card("Buy #stamps"))
        assertEquals(AskProposal.AddTask("Buy #stamps", null, null), plain.proposal)
        assertNull(card("#office"))
    }

    @Test
    fun obiHearsEachTasksTagAndTheListOnlyWhenTheQuestionTalksOfTags() {
        assertTrue(TagAskRules.mentionsTag("add call the bank for the office", tags))
        assertTrue(TagAskRules.mentionsTag("tag it", tags))
        assertFalse(TagAskRules.mentionsTag("what's the weather?", tags))
        val task = Task(id = "a", title = "Call the bank", notes = null, lifecycle = Lifecycle.ACTIVE, dueAtMs = null, scheduledAtMs = null,
            estimateMinutes = null, priority = 0, goalId = null, somedayKind = null, createdAtMs = 0, completedAtMs = null,
            hasConflict = false, area = null, tag = "office")
        assertEquals("tag Office", TagAskRules.linePart(task, tags))
        assertNull(TagAskRules.linePart(task.copy(tag = TaskTagRules.NONE), tags))
        assertEquals("his tags: Office, Home, Family, Friends, Side hustle (put one on a task he adds with #name in its title)", TagAskRules.tagsLine(tags))
    }
}
