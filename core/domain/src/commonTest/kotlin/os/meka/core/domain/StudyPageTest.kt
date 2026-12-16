package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: a course page's help is one ⓘ, and the plan card says how the plan stands in a line. */
class StudyPageTest {
    private val mon = 20_752L // Mon 26 Oct 2026

    private fun course(slots: Set<String> = emptySet(), finish: Long? = null) =
        StudyCourse(id = "c1", title = "Data", addedAtMs = 1L, finishByDay = finish, sessionMins = 45, slots = slots, planFromDay = null, planLeft = null)

    private fun lesson(id: String, mins: Int?, pos: Long, done: Boolean = false, day: Long? = null) =
        StudyLesson(id, "c1", "", "Lesson $id", mins, pos, done, if (done) 1L else null, plannedDay = day, suggested = day != null)

    private fun view(c: StudyCourse, ls: List<StudyLesson>) = StudyRules.view(c, ls, mon)
    private fun paragraphs(v: StudyCourseView, mac: Boolean = false) = StudyPageRules.info(v, v.plan, mac).split(LifePageRules.PARAGRAPH)

    @Test
    fun theHelpIsThePlanHisOwnSumsThenChangingLessonsByHand() {
        val v = view(course(setOf("train", "sat"), mon + 28), listOf(lesson("a", 45, 1, day = mon), lesson("b", 45, 2, day = mon + 1)))
        val p = paragraphs(v)
        assertEquals(4, p.size, p.toString())
        assertEquals(StudyPageRules.PLAN_HELP, p[0])
        assertEquals("Train mornings (3) and Sat morning (1) give 4 sessions a week; you need 1.", p[1])
        // Its own paragraph: run on, "you need 1. 2 lessons suggested…" read as 1.2.
        assertEquals("${v.suggested}.", p[2])
        assertTrue(p[2].startsWith("2 lessons suggested for your next 2 sessions"), p[2])
        assertEquals(StudyPageRules.HOLD_HELP, p[3])
        assertEquals(StudyPageRules.HOLD_HELP_MAC, paragraphs(v, mac = true)[3])
    }

    @Test
    fun itIsTrueToWhatIsOnThePage() {
        val ls = listOf(lesson("a", 45, 1))
        // No date or times yet: no sums. Every lesson done: no plan card, so nothing on planning. Nothing in it: how to fill it.
        assertEquals(listOf(StudyPageRules.PLAN_HELP, StudyPageRules.HOLD_HELP), paragraphs(view(course(), ls)))
        assertEquals(listOf(StudyPageRules.HOLD_HELP), paragraphs(view(course(setOf("sat"), mon + 28), listOf(lesson("a", 45, 1, done = true)))))
        assertEquals(listOf(StudyPageRules.OUTLINE_HELP), paragraphs(view(course(), emptyList())))
    }

    @Test
    fun theCardSaysHowThePlanStandsInOneShortLine() {
        fun input(slots: Set<String>, left: Int, finish: Long? = mon + 7) = StudyPlanInput(
            today = mon, finishByDay = finish, sessionMins = 45, slots = slots, leftLessons = left, leftKnownMins = left * 45,
            leftUnknown = 0, avgKnownMins = 45, planFromDay = null, planLeft = null,
        )
        val plans = listOf(
            input(setOf("train", "sat"), 2) to "Fits · 2 spare sessions a week",
            input(setOf("train", "sat"), 3) to "Fits · 1 spare session a week",
            input(setOf("train", "sat"), 4) to "Fits · no spare sessions",
            input(setOf("sat"), 4) to "Doesn’t fit · room for 1 of the 4",
            input(emptySet(), 4) to StudyRules.PICK_SLOTS,
            input(setOf("sat"), 4, finish = null) to StudyRules.PICK_DATE,
        ).map { (i, line) -> StudyRules.plan(i).also { assertEquals(line, it.fit) } }
        plans.forEach { assertTrue(it.fit!!.length <= 34 && !it.fit!!.endsWith("."), it.fit) }
        // Obi has a line only when something has to change, and then always one.
        assertEquals(listOf(false, false, false, true, false, false), plans.map { it.obi != null })
        assertEquals("Add a time, make sessions longer or move the date.", StudyRules.plan(input(setOf("sat"), 400)).obi)
        assertNull(plans[4].how)
        assertFalse(StudyPageGold.WARNING_IS_GOLD)
    }
}
