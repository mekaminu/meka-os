package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: Routines has the shared page shape, its help behind the ⓘ. */
class RoutinesPageTest {
    private val rules = RoutinesPageRules

    @Test
    fun theInfoHoldsHelpOnlyForWhatThePageShows() {
        val blank = rules.info(yours = false, ideas = false, mac = false)
        assertEquals(2, blank.split("\n\n").size)
        assertTrue("+ Add makes your own" in blank)
        assertFalse("switch pauses" in blank)
        assertFalse("idea from your week" in blank)
        val all = rules.info(yours = true, ideas = true, mac = false)
        assertEquals(4, all.split("\n\n").size)
        assertTrue("switch pauses" in all)
        assertTrue("until you tap Save routine" in all)
    }

    @Test
    fun theRuleIsAlwaysThereAndLast() {
        for (yours in listOf(true, false)) for (ideas in listOf(true, false)) for (mac in listOf(true, false)) {
            assertTrue(rules.info(yours, ideas, mac).endsWith(RoutineRules.RULE_LINE))
        }
    }

    @Test
    fun theMacSaysClick() {
        val mac = rules.info(yours = true, ideas = true, mac = true)
        assertTrue("Click a routine" in mac)
        assertFalse("tap" in mac.lowercase())
    }

    @Test
    fun aRoutinesOwnPageHoldsItsStepsHelp() {
        val step = RoutineStep("Show my bills", RoutinePlace.MONEY, RoutineStepMode.SHOW)
        val r = RoutineItem("r1", "Payday check", RoutineSchedule(setOf(7), 19 * 60), listOf(step), "", true, null, 0L)
        val d = RoutineRules.detail(r, today = 20_000, nowMinute = 600)
        val fold = rules.pageInfo(d, mac = false)
        assertEquals(2, fold.split("\n\n").size)
        assertTrue(fold.startsWith("Tap a step's label"))
        assertFalse(RoutineRules.RULE_LINE in fold, "the rule lives behind the list's ⓘ (walk-through 2026-12-20 A12)")
        assertFalse("tap" in rules.pageInfo(d, mac = true).lowercase())
        assertEquals(RoutineRules.RULE_LINE, rules.pageInfo(d.copy(steps = emptyList()), mac = false), "no steps, nothing to change or run")
    }

    /** Walk-through 2026-12-20 A12 (g15 2): the rule was said four times across Routines; each screen says it once at most. */
    @Test
    fun eachRoutinesScreenSaysTheRuleOnceAtMost() {
        for (yours in listOf(true, false)) for (ideas in listOf(true, false)) {
            assertEquals(1, rules.ruleSaid(listOf(rules.info(yours, ideas, mac = false))), "the list's ⓘ says it")
        }
        val step = RoutineStep("Show my bills", RoutinePlace.MONEY, RoutineStepMode.SHOW)
        val r = RoutineItem("r1", "Payday check", RoutineSchedule(setOf(7), 19 * 60), listOf(step), "", true, null, 0L)
        val d = RoutineRules.detail(r, today = 20_000, nowMinute = 600)
        assertEquals(0, rules.ruleSaid(listOf(rules.pageInfo(d, mac = false))), "a routine's page leaves it to the list")
        // New routine: the note never says it; the left-out line does, only when a step was refused.
        val plain = RoutineSentence.draft(RoutineSentence.HINT)
        assertNull(plain.leftOut)
        assertEquals(0, rules.ruleSaid(listOf(RoutineSentence.FOOT, RoutineSentence.NOTE, plain.leftOut, plain.problem)))
        val refused = RoutineSentence.draft(RoutineSentence.HINT + ", and text Sam I'm home")
        assertEquals(1, rules.ruleSaid(listOf(RoutineSentence.FOOT, RoutineSentence.NOTE, refused.leftOut, refused.problem)))
        val only = RoutineSentence.draft("every Sunday at 7pm text Sam I'm home")
        assertEquals(1, rules.ruleSaid(listOf(RoutineSentence.FOOT, RoutineSentence.NOTE, only.leftOut, only.problem)),
            "nothing left to save: one line says why")
    }

    @Test
    fun addStepsBackWhileARunWaits() {
        assertFalse(rules.quietAdd(0))
        assertTrue(rules.quietAdd(1))
    }

    @Test
    fun theRunningCardNamesItsRoutineOnlyOnTheList() {
        // Walk-through 2026-12-27 A11 (g17 5): "Sunday reset" under RUNNING NOW, right below the page title "Sunday reset".
        assertFalse(rules.RUN_CARD_NAMED_ON_ITS_PAGE)
        assertFalse(rules.runCardNamed(onItsPage = true))
        assertTrue(rules.runCardNamed(onItsPage = false))
    }
}
