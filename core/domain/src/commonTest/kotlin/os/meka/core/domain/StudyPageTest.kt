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
            input(setOf("sat"), 4, finish = null) to StudyRules.PICK_DATE_FIT,
            input(emptySet(), 4, finish = null) to StudyRules.PICK_DATE,
        ).map { (i, line) -> StudyRules.plan(i).also { assertEquals(line, it.fit) } }
        plans.forEach { assertTrue(it.fit!!.length <= 34 && !it.fit!!.endsWith("."), it.fit) }
        // Obi has a line only when something has to change, and then always one.
        assertEquals(listOf(false, false, false, true, false, false, false), plans.map { it.obi != null })
        assertEquals("Add a time, make sessions longer or move the date.", StudyRules.plan(input(setOf("sat"), 400)).obi)
        assertNull(plans[4].how)
        assertFalse(StudyPageGold.WARNING_IS_GOLD)
    }

    @Test
    fun aPlanWithLessonsLongerThanItsSessionNeverSaysFits() {
        // Walk-through 2026-12-20 A3 (g08 1): "Fits · 2 spare sessions a week" over "Each session 45 min" while Pivot
        // tables (1 h), Lookups (50 min) and A small project (1 h) each run past a 45 min session.
        val mins = listOf(60, 40, 50, 60, 45)
        val i = StudyPlanInput(
            today = mon, finishByDay = mon + 28, sessionMins = 45, slots = setOf("train", "sat"), leftLessons = 5,
            leftKnownMins = mins.sum(), leftUnknown = 0, avgKnownMins = 50, planFromDay = null, planLeft = null, leftLessonMins = mins,
        )
        val p = StudyRules.plan(i)
        assertEquals("3 lessons run past 45 min", p.fit)
        assertFalse(p.fits)
        // The page's "Use 1 h sessions to fit every lesson" says what to do, so Obi doesn't say it again.
        assertNull(p.obi)
        assertEquals("1 lesson runs past 45 min", StudyRules.runPastLine(1, 45))
        // At 1 h every lesson fits its session, and the card says so.
        val hour = StudyRules.plan(i.withSession(60))
        assertTrue(hour.fits); assertEquals("Fits · 2 spare sessions a week", hour.fit)
        // A lesson longer than any session: Obi says it runs over.
        assertEquals("Some lessons are longer than any session, so they run over.", StudyRules.plan(i.copy(leftLessonMins = listOf(120))).obi)
        // From a course's own lessons, a lesson that doesn't say counts as the course's average.
        val course = StudyCourse("c1", "Data analytics", 0L, sessionMins = 45, slots = setOf("sat"))
        val ls = listOf(StudyLesson("a", "c1", "1 · A", "A", 60, 1, false, null, null), StudyLesson("b", "c1", "1 · A", "B", null, 2, false, null, null))
        assertEquals(listOf(60, 60), StudyRules.planInput(course, ls, mon).leftLessonMins)
    }
}
