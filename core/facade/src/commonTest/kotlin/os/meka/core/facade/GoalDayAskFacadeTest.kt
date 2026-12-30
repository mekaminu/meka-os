package os.meka.core.facade

import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import os.meka.core.domain.AskOutcome
import os.meka.core.domain.GoalDayAskRules
import os.meka.core.domain.GoalHorizon
import os.meka.core.domain.HabitBoardRules
import os.meka.core.domain.HelpPlace
import os.meka.core.domain.ObiArea
import os.meka.core.sync.InMemoryReplicaStore
import os.meka.core.sync.InMemoryServerOpStore
import os.meka.core.sync.SyncService
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * Goals with habits, step 6: Obi answers "what should I do today for my goals?" on the device from his goals, their
 * habits, each goal's next task and his Top priorities, with Open Goals under it; the Mac answers the same, and Live's
 * goals look-up carries the same picture. Invented goals only.
 */
class GoalDayAskFacadeTest {
    private var now = 1_798_538_400_000L // Tue 29 Dec 2026, 10:00 in London

    private val ops = InMemoryServerOpStore()

    private fun core(device: String) = MekaCore(
        householdId = "hh", deviceId = device, store = InMemoryReplicaStore(),
        transport = os.meka.core.testing.FaultyTransport(SyncService(ops)),
        secureRandom = Random(device.hashCode()), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    private suspend fun answerOf(c: MekaCore, q: String): os.meka.core.domain.AskAnswer {
        val out = c.askMeka(q)
        assertIs<AskOutcome.Answered>(out, "“$q” wasn't answered on the device")
        return out.answer
    }

    @Test
    fun withNoGoalsObiSaysHowToStart() = runTest {
        val fold = core("android")
        fold.tick()
        val a = answerOf(fold, "What should I do today for my goals?")
        assertEquals(GoalDayAskRules.NO_GOALS, a.text)
        assertEquals(HelpPlace.GOALS, a.help?.place)
    }

    @Test
    fun theDayFromHisGoalsHabitsTasksAndPriorities() = runTest {
        val fold = core("android")
        val mac = core("mac")
        fold.tick()
        val fit = fold.addGoal("Get fitter", null, GoalHorizon.YEAR)
        fold.addHabitTowards(fit, "Stretch", avoid = false, list = HabitBoardRules.MORNING, perWeek = 7)
        val walk = fold.addHabitTowards(fit, "Walk after lunch", avoid = false, list = HabitBoardRules.ALL_DAY, perWeek = 7)
        fold.addHabitTowards(fit, "Snacking", avoid = true, list = HabitBoardRules.ALL_DAY, perWeek = 7)
        val books = fold.addGoal("Read two books", null, GoalHorizon.MONTH)
        val ch1 = fold.addTask("Chapter 1")
        val ch2 = fold.addTask("Chapter 2")
        fold.setTaskGoal(ch1, books)
        fold.setTaskGoal(ch2, books)
        val today = fold.goalsView.value.today
        fold.setWhen(ch1, today + 3, null)
        fold.setWhen(ch2, today + 5, null)
        val email = fold.addTask("Email Sam")
        val bike = fold.addTask("Fix the bike")
        fold.addTopPriority(email)
        fold.addTopPriority(bike)
        fold.setHabitDone(walk, true)
        fold.tick()

        val a = answerOf(fold, "what should I do today for my goals?")
        assertEquals(HelpPlace.GOALS, a.help?.place)
        assertEquals(GoalDayAskRules.BUTTON, a.help?.button)
        assertTrue(a.cards.isEmpty())
        val t = a.text
        assertTrue(t.startsWith("For your goals today."), t)
        assertTrue("Morning: Stretch." in t, t)
        assertTrue("All day: keep off Snacking." in t, t)
        // Each goal's next task is the one due soonest, not the later one.
        assertTrue("Next: Chapter 1 for Read two books, due " in t && "Chapter 2" !in t, t)
        assertTrue("Your top priorities: 1, Email Sam; 2, Fix the bike." in t, t)
        assertTrue("Already done: Walk after lunch." in t, t)
        assertTrue(t.endsWith("Start with Stretch."), t)

        // The same question in other words, and Top priorities on their own.
        assertEquals(t, answerOf(fold, "What do my goals need me to do today").text)
        assertEquals(t, answerOf(fold, "what are my top priorities?").text)

        // The Mac answers the same once synced.
        fold.syncNow(); mac.syncNow(); mac.tick()
        assertEquals(t, answerOf(mac, "What should I focus on today for my goals?").text)

        // Live's goals look-up carries the day's lines under the goals.
        val live = fold.liveNavilife(ObiArea.GOALS.key, "what should I do today for my goals")
        assertTrue("Today for your goals · 2 habits to do · 1 done · 1 next task · 2 top priorities" in live, live)
        assertTrue("Habit “Snacking” · All day · towards “Get fitter” · Avoid · keep off" in live, live)
        assertTrue("Top priority 1 “Email Sam”" in live, live)
    }

    @Test
    fun onlyQuestionsAboutTodaysGoalsAreTaken() {
        listOf(
            "What should I do today for my goals?",
            "what should i work on for my goals",
            "Which habits do I need to do today?",
            "What are my top priorities?",
            "top priorities",
            "Obi, what's left today for my goals?",
        ).forEach { assertTrue(GoalDayAskRules.isAbout(it), it) }
        listOf(
            "How are my goals?",
            "Add a goal to run 5k today",
            "What's on today?",
            "Remind me to do my goals today",
            "What should I have for dinner today?",
        ).forEach { assertFalse(GoalDayAskRules.isAbout(it), it) }
    }
}
