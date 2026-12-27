package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Found and fixing week 9, A1 (g05 3): "each plan spends the whole £2,110 without the others". What if I save… and
 * Clear my cards each said what was spare from the whole average month, while Christmas's goal needed £180 a month of
 * it; the dated money goals' monthly need now comes off first (never a plan's own goal), on Plan and in Ask Obi.
 */
class MoneyPlansCountGoalsTest {
    private val oct2026 = 2026 * 12 + 9
    private val today = CivilDate.toEpochDay(2026, 10, 21)

    private fun metric(target: Long, current: Long, due: Long?, reached: Boolean = false) = GoalMetric(
        targetX100 = target, unit = "£", currentX100 = current, sinceDay = today - 30, dueDay = due, points = emptyList(),
    ).let { if (reached) it.copy(currentX100 = target) else it }

    @Test
    fun aGoalNeedsWhatItsNoteSaysAMonthAndNothingWithoutADateToCome() {
        // £600, £240 in, due 15 Dec: £360 over 2 months = £180 a month, as its note says.
        val m = metric(60_000, 24_000, CivilDate.toEpochDay(2026, 12, 15))
        assertEquals(18_000, MoneyGoals.perMonth(m, today))
        assertTrue(MoneyGoals.note(m, today).first.startsWith("£180 a month"))
        assertNull(MoneyGoals.perMonth(metric(60_000, 24_000, null), today))
        assertNull(MoneyGoals.perMonth(metric(60_000, 24_000, today - 1), today))
        assertNull(MoneyGoals.perMonth(metric(60_000, 60_000, today + 60), today))
    }

    @Test
    fun theAsideNamesOneGoalOrCountsSeveralAndSkipsThePlansOwn() {
        val one = MoneyGoalsAside.of(listOf(MoneyGoalNeed("Christmas", 18_000)))
        assertEquals(18_000, one.pence)
        assertEquals("£180 a month for Christmas", one.words)
        val two = MoneyGoalsAside.of(listOf(MoneyGoalNeed("Christmas", 18_000), MoneyGoalNeed("Holiday 2027", 20_000)))
        assertEquals("£380 a month for your 2 goals", two.words)
        assertEquals(MoneyGoalsAside.NONE, MoneyGoalsAside.of(listOf(MoneyGoalNeed("Christmas", 18_000))) { it == "Christmas" })
    }

    @Test
    fun savingSaysWhatsSpareAfterTheGoals() {
        val base = MoneySaveBase(211_000, oct2026, 50_000, goals = listOf(MoneyGoalNeed("Christmas", 18_000)))
        val v = MoneySave.view(105_000, 6, 0, base)
        // £2,110 − £180 − £1,050 = £880.
        assertTrue("leaves about £880 spare in an average month after £180 a month for Christmas." in v.obi, v.obi)
        assertEquals(88_000, MoneySave.spareAfter(105_000, 211_000, 18_000))
        // More than the month less the goals: said with both figures, lit.
        val over = MoneySave.view(200_000, 6, 0, base)
        assertTrue(over.obiLit)
        assertTrue("(£2,110 a month, less £180 a month for Christmas)" in over.obi, over.obi)
        // Without goals, as before.
        val plain = MoneySave.view(105_000, 6, 0, base.copy(goals = emptyList()))
        assertTrue(plain.obi.endsWith("leaves about £1,060 spare in an average month."), plain.obi)
    }

    @Test
    fun aSavingMadeAGoalIsntCountedAgainstItself() {
        val base = MoneySaveBase(211_000, oct2026, 50_000)
        val title = MoneySave.view(105_000, 6, 0, base).goalTitle
        val withOwn = MoneySave.view(105_000, 6, 0, base.copy(goals = listOf(MoneyGoalNeed(title, 105_000))))
        assertFalse("after" in withOwn.obi, withOwn.obi)
    }

    @Test
    fun clearingTheCardsLeavesWhatsSpareAfterTheGoalsButNotItsOwnGoal() {
        val cards = listOf(MoneyClearCard("p", "Platinum Card", 420_000, 2_290, false))
        val base = MoneyClearBase(cards, 211_000, oct2026, 15_000, 150_000, 50_000,
            goals = listOf(MoneyGoalNeed("Christmas", 18_000), MoneyGoalNeed("${MoneyClear.GOAL_PREFIX}Mar 2027", 50_000)))
        val v = MoneyClear.view(50_000, MoneyClear.BY_RATE, base)
        // £2,110 − £180 − £500 = £1,430 (the cards' own goal isn't counted).
        assertTrue("leaving about £1,430 after £180 a month for Christmas." in v.obi, v.obi)
        val tight = MoneyClear.view(150_000, MoneyClear.BY_RATE, base.copy(leftPence = 160_000))
        assertTrue(tight.obiLit)
        assertTrue("less £180 a month for Christmas" in tight.obi, tight.obi)
    }

    private fun goal(title: String, due: Long?, done: Boolean = false) = GoalItem(
        id = title, title = title, target = null, horizon = GoalHorizon.YEAR, progressPct = 0, counted = false,
        tasksDone = 0, tasksTotal = 0, habitCount = 0, done = done, meta = "", hasConflict = false, dueDay = due,
    )

    /**
     * Found and fixing week 10, A1 (g06 1, g04 1): Save each month said "£880 spare" while a Clear my cards plan he'd
     * used paid the cards £500 a month out of the same left-over. A "Clear my cards by …" goal now needs the least a
     * month that clears the cards by its month, and What if I save… counts it as "the cards".
     */
    @Test
    fun aClearMyCardsGoalNeedsWhatClearsTheCardsByItsMonth() {
        val cards = listOf(MoneyClearCard("p", "Platinum Card", 420_000, 2_490, false), MoneyClearCard("r", "Rewards Card", 180_000, 2_290, false))
        val base = MoneyClearBase(cards, 211_000, oct2026, 15_000, 150_000, 50_000)
        val run = MoneyClear.run(cards, 50_000, MoneyClear.BY_RATE, oct2026)
        val due = oct2026 + run.months!!
        val pay = MoneyClear.payToClearBy(base, due)!!
        // £500 a month clears it by then, so the least that does is at most £500, and £25 less doesn't.
        assertTrue(pay <= 50_000, "$pay")
        assertTrue(MoneyClear.run(cards, pay, MoneyClear.BY_RATE, oct2026).months!! <= run.months!!)
        assertTrue(MoneyClear.run(cards, pay - MoneyClear.STEP_PENCE, MoneyClear.BY_RATE, oct2026).months!! > run.months!!)
        assertNull(MoneyClear.payToClearBy(base, oct2026))

        val dueDay = CivilDate.toEpochDay(due / 12, due % 12 + 1, 28)
        val title = "${MoneyClear.GOAL_PREFIX}${Recurrence.MONTH_SHORT[due % 12]} ${due / 12}"
        val needs = MoneyClear.goalNeeds(
            listOf(goal(title, dueDay), goal("Christmas", dueDay), goal("${MoneyClear.GOAL_PREFIX}Jan 2026", today - 300),
                goal("${MoneyClear.GOAL_PREFIX}Done", dueDay, done = true)),
            base, today,
        )
        assertEquals(listOf(MoneyGoalNeed(title, pay, MoneyClear.NEED_LABEL)), needs)
        assertEquals(emptyList(), MoneyClear.goalNeeds(listOf(goal(title, dueDay)), null, today))

        // What if I save… now leaves room for the cards; Clear my cards still skips its own goal.
        val save = MoneySaveBase(211_000, oct2026, 50_000, goals = listOf(MoneyGoalNeed("Christmas", 18_000)) + needs)
        val v = MoneySave.view(50_000, 6, 0, save)
        val spare = MoneyRules.fmt(211_000 - 18_000 - pay - 50_000)
        assertTrue("leaves about $spare spare in an average month after ${MoneyRules.fmt(18_000 + pay)} a month for your 2 goals." in v.obi, v.obi)
        val alone = MoneySave.view(50_000, 6, 0, save.copy(goals = needs))
        assertTrue("after ${MoneyRules.fmt(pay)} a month for the cards." in alone.obi, alone.obi)
        val clear = MoneyClear.view(50_000, MoneyClear.BY_RATE, base.copy(goals = needs))
        assertFalse("after" in clear.obi, clear.obi)
    }
    /**
     * Found and fixing week 10, A1 (g06 1, g04 1): Save each month said "£1,050 … leaves about £880 spare" while Clear my
     * cards beside it said "£500 … leaving about £1,430", each from the whole left-over. On Plan each now reads the
     * other's slider as it stands, unless that plan is already a goal and counted.
     */
    @Test
    fun theTwoSlidersOnPlanReadEachOther() {
        val cards = listOf(MoneyClearCard("p", "Platinum Card", 420_000, 2_490, false), MoneyClearCard("r", "Rewards Card", 180_000, 2_290, false))
        val christmas = MoneyGoalNeed("Christmas", 18_000)
        val save = MoneySaveBase(211_000, oct2026, 50_000, goals = listOf(christmas))
        val clear = MoneyClearBase(cards, 211_000, oct2026, 15_000, 150_000, 50_000, goals = listOf(christmas))

        // Save £1,050 beside £500 on the cards: £2,110 less £180, £500 and £1,050 leaves £380.
        val s = MoneySave.view(105_000, 6, 0, save, 50_000)
        assertTrue("after £680 a month for Christmas and the cards" in s.obi, s.obi)
        assertTrue("about £380" in s.obi, s.obi)
        // Clear my cards at £500 beside saving £1,050: the same £380 left.
        val c = MoneyClear.view(50_000, MoneyClear.BY_RATE, clear, 105_000, s.goalTitle)
        assertTrue("leaving about £380 after £1,230 a month for Christmas and saving." in c.obi, c.obi)

        // Nothing beside it: as before.
        assertEquals(MoneySave.view(105_000, 6, 0, save).obi, MoneySave.view(105_000, 6, 0, save, 0).obi)
        assertEquals(MoneyClear.view(50_000, MoneyClear.BY_RATE, clear).obi, MoneyClear.view(50_000, MoneyClear.BY_RATE, clear, 0, "").obi)
        // With no goals the other plan is named alone.
        val alone = MoneySave.view(105_000, 6, 0, save.copy(goals = emptyList()), 50_000)
        assertTrue("after £500 a month for the cards." in alone.obi, alone.obi)

        // A Clear my cards plan he's used is already among the save goals: its slider isn't counted a second time.
        val used = save.copy(goals = listOf(christmas, MoneyGoalNeed("${MoneyClear.GOAL_PREFIX}Mar 2027", 45_000, MoneyClear.NEED_LABEL)))
        assertEquals(MoneySave.view(105_000, 6, 0, used).obi, MoneySave.view(105_000, 6, 0, used, 50_000).obi)
        // A saving he made a goal is already among the cards' goals: not counted twice either.
        val made = clear.copy(goals = listOf(christmas, MoneyGoalNeed(s.goalTitle, 105_000)))
        assertEquals(MoneyClear.view(50_000, MoneyClear.BY_RATE, made).obi, MoneyClear.view(50_000, MoneyClear.BY_RATE, made, 105_000, s.goalTitle).obi)

        // Together more than the month: each says so.
        val over = MoneySave.view(150_000, 6, 0, save, 50_000)
        assertTrue(over.obiLit)
        assertTrue("less £680 a month for Christmas and the cards" in over.obi, over.obi)
    }
}
