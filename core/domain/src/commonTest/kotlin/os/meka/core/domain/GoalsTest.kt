package os.meka.core.domain

import os.meka.core.testing.Device
import os.meka.core.testing.SyncWorld
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GoalsTest {
    private val world = SyncWorld()
    private val dayMs = CivilDate.DAY_MS
    private var n = 0
    private fun ids(): String = "G${n++}"
    private fun goals(d: Device) = Goals(d.replica, ::ids, { world.clock.nowMs })

    private val d = world.device("android")
    private val g = goals(d)

    init {
        // Start every test on a Monday at 08:00 UTC.
        val today = world.clock.nowMs.floorDiv(dayMs)
        val toMonday = (8 - CivilDate.isoDayOfWeek(today)) % 7
        world.clock.nowMs = (today + toMonday) * dayMs + 8 * 3_600_000L
    }

    private fun today() = world.clock.nowMs.floorDiv(dayMs)
    private fun nextDay() = world.clock.advance(dayMs)
    private fun habit(id: String) = g.habits().single { it.id == id }

    // ---- Pace rules ----

    @Test
    fun goalsListsFiveHabitsThenSeeAllKeepingAnOpenOneFurtherDown() {
        // Walk-through 2026-11-22 g4b 15: HABITS ran to 8 rows with the last cut and no See all.
        val ids = (1..8).map { g.addHabit("Habit $it", perWeek = 3) }
        val v = g.view(d.tasks.all())
        assertEquals(8, v.habits.size)
        assertEquals(v.habits.take(5), v.shownHabits())
        assertEquals("See all 8 habits ›", v.habitsSeeAll())
        // The open one (a search result, a just-added habit) stays on the page under the five.
        val last = v.habits.last().id
        assertEquals(v.habits.take(5) + v.habits.last(), v.shownHabits(open = last))
        assertEquals("See all 8 habits ›", v.habitsSeeAll(open = last))
        // An open one already in the five adds nothing.
        assertEquals(5, v.shownHabits(open = v.habits.first().id).size)
        // Five or fewer: every habit, no See all.
        ids.drop(5).forEach { g.deleteHabit(it) }
        val five = g.view(d.tasks.all())
        assertEquals(five.habits, five.shownHabits())
        assertNull(five.habitsSeeAll())
        // Six with the sixth open: every habit is listed, so no See all.
        g.addHabit("Habit 6", perWeek = 3)
        val six = g.view(d.tasks.all())
        assertEquals(six.habits, six.shownHabits(open = six.habits.last().id))
        assertNull(six.habitsSeeAll(open = six.habits.last().id))
        assertEquals("See all 6 habits ›", six.habitsSeeAll())
    }

    @Test
    fun aDailyHabitIsDueEachDayAndBehindOnceADayIsMissed() {
        val h = g.addHabit("Stretch", perWeek = 7)
        assertEquals(HabitPace.DUE, habit(h).pace)
        assertEquals("To do today", habit(h).meta)
        // Walk-through 2026-11-08 A8: the line names habits, so it never reads as a task count beside "4 tasks".
        assertEquals("1 habit to do today", g.view(d.tasks.all()).paceLine)
        // Walk-through 2026-11-15 A9: an open habit not due today is counted beside it, so two open circles aren't "1".
        val run = g.addHabit("Run", perWeek = 3)
        assertEquals(HabitPace.ON_TRACK, habit(run).pace)
        assertEquals("1 habit to do today · 1 more this week", g.view(d.tasks.all()).paceLine)
        // Walk-through 2026-12-20 A4: never "1 to do today" over two open circles on Habits; the page says Habits' count.
        assertEquals("0 of 2 done today", g.view(d.tasks.all()).pageLine)
        g.setHabitDone(h, true)
        // Nothing due today: the week's open one alone isn't a to-do.
        assertEquals("All habits on track", g.view(d.tasks.all()).paceLine)
        g.deleteHabit(run)
        assertEquals(HabitPace.DONE_TODAY, habit(h).pace)
        nextDay()
        assertEquals(HabitPace.DUE, habit(h).pace)
        nextDay() // Tuesday missed
        assertEquals(HabitPace.BEHIND, habit(h).pace)
        assertEquals("Behind · 1 of 7 this week", habit(h).meta)
    }

    @Test
    fun threeAWeekIsOnTrackWhileTheWeekCanStillBeMetAndDueOnlyWhenItIsTight() {
        // Fold review 2026-10-09 13:45, item 1: days off are never misses for an N-a-week habit.
        val target = 3
        val monday = today()
        assertEquals(HabitPace.ON_TRACK, GoalRules.pace(target, 0, false, monday, monday))
        assertEquals(HabitPace.ON_TRACK, GoalRules.pace(target, 0, false, monday + 2, monday)) // Wed, none yet: 3 left, 5 days
        assertEquals(HabitPace.ON_TRACK, GoalRules.pace(target, 1, false, monday + 3, monday)) // Thu: 2 left, 4 days
        assertEquals(HabitPace.DUE, GoalRules.pace(target, 1, false, monday + 4, monday)) // Fri: 2 left, 3 days
        assertEquals(HabitPace.DUE, GoalRules.pace(target, 0, false, monday + 4, monday)) // Fri: 3 left, 3 days
        assertEquals(HabitPace.BEHIND, GoalRules.pace(target, 0, false, monday + 5, monday)) // Sat: 3 left, 2 days
        assertEquals(HabitPace.WEEK_MET, GoalRules.pace(target, 3, false, monday + 4, monday))
        assertEquals(HabitPace.DONE_TODAY, GoalRules.pace(target, 1, true, monday + 6, monday))
    }

    @Test
    fun twiceAWeekSaysHowManyAreLeftOnlyOnceTheWeekIsTight() {
        val h = g.addHabit("Gym", perWeek = 2)
        assertEquals("0 of 2 this week", habit(h).meta)
        assertTrue(habit(h).weekly)
        assertEquals("0/2", habit(h).countLabel)
        g.setHabitDone(h, true)
        assertEquals("Done today · 1 of 2 this week", habit(h).meta)
        assertEquals(1, habit(h).slotsFilled)
        repeat(5) { nextDay() } // Saturday: 1 left, Sat + Sun to go
        assertEquals(HabitPace.DUE, habit(h).pace)
        assertEquals("1 left · 2 days to go", habit(h).meta)
        assertEquals("1/2", habit(h).countLabel)
        nextDay() // Sunday
        assertEquals("1 left · 1 day to go", habit(h).meta)
        g.setHabitDone(h, true)
        nextDay() // Monday: a fresh week, nothing missed
        assertEquals(HabitPace.ON_TRACK, habit(h).pace)
        assertEquals("0 of 2 this week", habit(h).meta)
        assertEquals(1, habit(h).streak) // last week met; this one still open
    }

    @Test
    fun aWeeklyHabitAddedMidweekIsNeverBehindForTheDaysBeforeItExisted() {
        repeat(4) { nextDay() } // Friday
        val h = g.addHabit("Swim", perWeek = 3)
        val item = habit(h)
        assertEquals(2, item.weekTarget) // ceil(3 × 3/7)
        assertEquals(HabitPace.DUE, item.pace) // 2 left, Fri–Sun
        assertEquals("2 left · 3 days to go", item.meta)
        assertNull(g.habits().single().takeIf { it.pace == HabitPace.BEHIND })
    }

    @Test
    fun aDailyHabitKeepsItsStripAndHasNoCount() {
        val h = g.addHabit("Stretch", perWeek = 7)
        assertFalse(habit(h).weekly)
        assertNull(habit(h).countLabel)
    }

    @Test
    fun aHabitAddedMidweekCountsThisWeekProRata() {
        nextDay(); nextDay(); nextDay() // Thursday
        val h = g.addHabit("Run", perWeek = 7)
        val item = habit(h)
        assertEquals(4, item.weekTarget) // Thu–Sun
        assertEquals(HabitPace.DUE, item.pace) // not behind for Mon–Wed before it existed
        assertEquals(2, GoalRules.weekTarget(3, today(), today())) // 3 a week from Thursday: ceil(3 × 4/7)
    }

    // ---- Streaks ----

    @Test
    fun dailyStreakCountsDaysInARowAndSurvivesUntilTodayIsMissed() {
        val h = g.addHabit("Read", perWeek = 7)
        repeat(4) { g.setHabitDone(h, true); nextDay() }
        // Today (5th day) still open: the streak of 4 stands.
        assertEquals(4, habit(h).streak)
        assertEquals("4-day streak", habit(h).streakLine)
        nextDay()
        assertEquals(0, habit(h).streak)
        assertNull(habit(h).streakLine)
    }

    @Test
    fun weeklyStreakCountsWeeksThatMetTheTarget() {
        val h = g.addHabit("Swim", perWeek = 2)
        // Week 1: Mon + Wed. Week 2: Tue + Thu. Week 3 (now): Mon only so far.
        g.setHabitDone(h, true); nextDay(); nextDay(); g.setHabitDone(h, true)
        repeat(6) { nextDay() } // Tuesday of week 2
        g.setHabitDone(h, true); nextDay(); nextDay(); g.setHabitDone(h, true)
        repeat(4) { nextDay() } // Monday of week 3
        g.setHabitDone(h, true)
        val item = habit(h)
        assertEquals(2, item.streak)
        assertEquals("week", item.streakUnit)
        assertEquals(listOf(true, false, false, false, false, false, false), item.week)
        g.setHabitDone(h, true, today() - 1) // a late tick for yesterday (Sunday) counts in week 2
        assertEquals(2, habit(h).streak)
    }

    @Test
    fun untickAndFutureDays() {
        val h = g.addHabit("Floss")
        g.setHabitDone(h, true)
        g.setHabitDone(h, false)
        assertFalse(habit(h).doneToday)
        assertFailsWith<ValidationException> { g.setHabitDone(h, true, today() + 1) }
        assertFailsWith<ValidationException> { g.addHabit("Too often", perWeek = 8) }
        assertFailsWith<ValidationException> { g.addHabit("   ") }
    }

    // ---- Sync ----

    @Test
    fun tickingTheSameDayOnTwoOfflineDevicesEndsWithOneTick() {
        val mac = world.device("mac")
        val mg = goals(mac)
        val h = g.addHabit("Meditate")
        d.sync(); mac.sync()
        d.goOffline(); mac.goOffline()
        g.setHabitDone(h, true)
        mg.setHabitDone(h, true)
        d.goOnline(); mac.goOnline()
        d.syncWithRetry(); mac.syncWithRetry(); d.syncWithRetry()
        assertEquals(1, habit(h).doneThisWeek)
        assertEquals(1, mg.habits().single().doneThisWeek)
        assertEquals(1, d.replica.entities(EntityTypes.HABIT_COMPLETION).size)
    }

    // ---- Goals ----

    @Test
    fun goalProgressIsSetByHandUntilSomethingIsLinked() {
        val goal = g.addGoal("Half marathon", target = "Under 2 hours", horizon = GoalHorizon.QUARTER)
        g.setGoalProgress(goal, 40)
        var item = g.view(d.tasks.all()).goals.single()
        assertEquals(40, item.progressPct)
        assertFalse(item.counted)
        assertEquals("This quarter · set by hand", item.meta)

        val run = g.addHabit("Run", perWeek = 2, goalId = goal)
        val t1 = d.tasks.create(NewTask("Buy shoes"))
        val t2 = d.tasks.create(NewTask("Book race"))
        g.setTaskGoal(t1, goal); g.setTaskGoal(t2, goal)
        d.tasks.complete(t1)
        g.setHabitDone(run, true)
        item = g.view(d.tasks.all()).goals.single()
        assertTrue(item.counted)
        // Tasks 1/2 done (1.0 + 0.0), habit 1 of 2 this week (0.5): (1 + 0 + 0.5) / 3 = 50 %.
        assertEquals(50, item.progressPct)
        assertEquals("This quarter · 1 of 2 tasks · 1 habit", item.meta)
    }

    @Test
    fun finishedGoalsLeaveTheListAndDeletingAGoalUnlinksItsHabits() {
        val a = g.addGoal("Learn Spanish", horizon = GoalHorizon.YEAR)
        val b = g.addGoal("Clear the loft", horizon = GoalHorizon.WEEK)
        assertEquals(listOf(b, a), g.view(d.tasks.all()).goals.map { it.id })
        g.finishGoal(b)
        val v = g.view(d.tasks.all())
        assertEquals(listOf(a), v.goals.map { it.id })
        assertEquals(1, v.finishedGoals)
        val h = g.addHabit("Duolingo", goalId = a)
        g.deleteGoal(a)
        assertNull(habit(h).goalId)
        assertTrue(g.view(d.tasks.all()).goals.isEmpty())
    }

    @Test
    fun viewOrdersBehindFirstAndSaysSoInOneLine() {
        val ok = g.addHabit("Walk", perWeek = 7)
        g.setHabitDone(ok, true)
        val late = g.addHabit("Journal", perWeek = 7)
        nextDay()
        g.setHabitDone(ok, true)
        val v = g.view(d.tasks.all())
        assertEquals(listOf(late, ok), v.habits.map { it.id })
        assertEquals("1 habit behind", v.paceLine)
        // Walk-through 2026-12-20 A4: the Goals page leads with Habits' own count, then how many are behind.
        assertEquals("1 of 2 done today", HabitBoardRules.board(v).doneLine)
        assertEquals("1 of 2 done today · 1 behind", v.pageLine)
        g.setHabitDone(late, true)
        assertEquals("All 2 done today", g.view(d.tasks.all()).pageLine)
        g.setHabitDone(late, false)
        assertEquals(listOf(PlannerHabit(late, "Journal", 15, HabitTiming.ANYTIME, behind = true)), g.plannerHabits())
    }

    // ---- Planner makes room ----

    @Test
    fun plannerMakesRoomForHabitsInTheirPartOfTheDayBeforeTasks() {
        val hour = 3_600_000L
        val day = DayWindow(0, 24 * hour)
        val task = Task("t", "Report", null, Lifecycle.ACTIVE, null, null, 60, 0, null, null, 0, null, false)
        val plan = DayPlanner.plan(
            tasks = listOf(task), events = emptyList(), nowMs = 8 * hour, day = day,
            habits = listOf(
                PlannerHabit("gym", "Gym", 45, HabitTiming.EVENING, behind = false),
                PlannerHabit("read", "Read", 20, HabitTiming.ANYTIME, behind = true),
            ),
        )
        // Behind first: Read at 09:00 (20 min → 09:30 aligned). Gym in the evening window: 17:00. Report after Read.
        assertEquals(listOf("read" to 9 * hour, "gym" to 17 * hour), plan.habits.map { it.habitId to it.startMs })
        assertEquals(9 * hour + 30 * 60_000L, plan.placements.single().startMs)
        assertFalse(plan.isBlank)
    }

    @Test
    fun aHabitWithNoRoomIsReportedNotSqueezed() {
        val hour = 3_600_000L
        val plan = DayPlanner.plan(
            emptyList(), emptyList(), nowMs = 20 * hour + 50 * 60_000L, day = DayWindow(0, 24 * hour),
            habits = listOf(PlannerHabit("gym", "Gym", 30, HabitTiming.MORNING, behind = true)),
        )
        assertTrue(plan.habits.isEmpty())
        assertEquals(listOf("gym"), plan.habitsUnplaced.map { it.id })
    }
}
