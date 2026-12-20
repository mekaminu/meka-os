package os.meka.core.domain

import os.meka.core.sync.HlcClock
import os.meka.core.sync.InMemoryReplicaStore
import os.meka.core.sync.Replica
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Money redesign, Plan: Obi's money check — ideas from his own payments, Remind me and Not for me. Invented statements only. */
class MoneyCheckTest {
    private val oct16 = CivilDate.toEpochDay(2026, 10, 16)
    private fun d(m: Int, day: Int) = CivilDate.toEpochDay(2026, m, day)
    private fun line(day: Long, pence: Long, merchant: String, c: MoneyCategory) = MoneyLine(day, pence, merchant, c)

    private val interest = listOf(
        line(d(8, 20), -6_500, "AMEX INTEREST", MoneyCategory.FEES),
        line(d(9, 20), -7_000, "AMEX INTEREST", MoneyCategory.FEES),
        line(d(10, 2), -1_200, "LATE PAYMENT CHARGE", MoneyCategory.FEES),
    )
    private val netflix = listOf(d(6, 6), d(7, 6), d(8, 6), d(9, 6)).map { line(it, -1099, "NETFLIX.COM", MoneyCategory.SUBSCRIPTIONS) } +
        line(d(10, 6), -1249, "NETFLIX.COM", MoneyCategory.SUBSCRIPTIONS)
    private val music = listOf(d(8, 3), d(9, 3), d(10, 3)).map { line(it, -1199, "TUNESTREAM", MoneyCategory.SUBSCRIPTIONS) }
    private val coffees = (0 until 12).map { line(oct16 - it, -400, "COSTA COFFEE", MoneyCategory.COFFEE) }

    @Test
    fun cardInterestIsAYearAtThatPaceWithItsPayments() {
        // £147 in the last 90 days → £147 × 365 / 90 = £596.17 → about £600 a year.
        val i = assertNotNull(MoneyCheck.interest(interest, oct16))
        assertEquals("Card interest and fees", i.title)
        assertEquals("~£600/yr", i.figure)
        assertEquals(60_000L, i.savePence)
        assertEquals("£147 in interest and fees in the last 3 months, 3 charges. Clear my cards on this tab shows how to clear what the cards owe.", i.why)
        assertEquals(listOf("Late Payment Charge", "Amex Interest", "Amex Interest"), i.behind.map { it.label })
        assertEquals("£12", i.behind.first().amount)
        assertEquals(MoneyCheck.ACT_CLEAR, i.actKey)
        // Under £10, or older than 90 days: nothing.
        assertNull(MoneyCheck.interest(listOf(line(d(10, 2), -900, "LATE PAYMENT CHARGE", MoneyCategory.FEES)), oct16))
        assertNull(MoneyCheck.interest(interest.map { it.copy(day = it.day - 100) }, oct16))
    }

    @Test
    fun aRiseAHabitAndSubscriptions() {
        val lines = netflix + music + coffees
        val regular = MoneyTips.regular(lines, oct16)
        val rise = MoneyCheck.rises(lines, regular).single()
        assertEquals("Netflix.com went up · ask for a better price", rise.title)
        assertEquals("~£18/yr", rise.figure)
        assertTrue(rise.why.startsWith("£12.49 a month from Tue 6 Oct, up from £10.99."))
        assertEquals(5, rise.behind.size)
        val habit = MoneyCheck.habits(lines, oct16).single()
        // 12 coffees, £48 in 30 days: halving saves £288 a year → about £290.
        assertEquals("Coffee 12× in 30 days", habit.title)
        assertEquals("~£290/yr", habit.figure)
        assertEquals(MoneyCheck.ACT_CAP, habit.actKey)
        // Walk-through A26: twelve behind it, six listed, and the sheet says the rest.
        assertEquals(MoneyCheck.BEHIND_MAX, habit.behind.size)
        // Found and fixing week 8, A3 (g2b 5): the line says what the six not listed came to, so the sheet adds up to £48.
        assertEquals("and 6 more · £24", habit.behindMore)
        assertNull(MoneyCheck.more(coffees.take(MoneyCheck.BEHIND_MAX)), "six are all listed")
        assertNull(rise.behindMore, "five behind it are all listed")
        assertNull(MoneyCheck.more(MoneyCheck.BEHIND_MAX))
        val subs = assertNotNull(MoneyCheck.subs(regular))
        assertEquals("2 subscriptions · still using them all?", subs.title)
        assertEquals("£24.48/mo", subs.figure)
        assertEquals(0L, subs.savePence, "no data says he doesn't use one, so it claims no saving")
        assertTrue(subs.why.contains("£293.76 a year"))
        assertNull(MoneyCheck.subs(MoneyTips.regular(netflix, oct16)), "one subscription is not an idea")
    }

    @Test
    fun aHabitsWhySaysWhereItsPaymentsWereSoTheSumAddsUp() {
        // Found and fixing week 7, A5 (g2a 1, g2b 3): 13 Costa Coffees at £3.40 and one £6.85 Pret A Manger are £51.05;
        // the sheet lists six £3.40s, so the why names the Pret the sum includes.
        val mixed = (0 until 13).map { line(oct16 - it, -340, "COSTA COFFEE", MoneyCategory.COFFEE) } +
            line(oct16 - 9, -685, "PRET A MANGER", MoneyCategory.COFFEE)
        val h = MoneyCheck.habits(mixed, oct16).single()
        assertEquals("Coffee 14× in 30 days", h.title)
        assertEquals("£51.05 in the last 30 days, 13 at Costa Coffee and 1 at Pret A Manger. Halving it is where the yearly saving comes from.", h.why)
        assertTrue(h.spoken.endsWith(h.why))
        assertTrue(h.ruleWhy.startsWith("£51.05 in the last 30 days."), "Obi is given the same sum to reword")
        // Three or more places: the two bought at most, then the rest.
        val three = mixed + listOf(line(oct16 - 2, -300, "CAFFE NERO", MoneyCategory.COFFEE), line(oct16 - 3, -310, "GAIL'S", MoneyCategory.COFFEE))
        assertEquals("13 at Costa Coffee, 1 at Caffe Nero and 2 elsewhere", MoneyCheck.habitPlaces(three))
        assertNull(MoneyCheck.habitPlaces(emptyList()))
    }

    @Test
    fun theCheckSumsTheSavingsBiggestFirstAndPutsAwayWhatHeAsked() {
        val lines = interest + netflix + music + coffees
        val regular = MoneyTips.regular(lines, oct16)
        val v = assertNotNull(MoneyCheck.view(lines, oct16, regular, MoneyIdeaState()))
        assertEquals(listOf("interest", "habit-coffee", "rise-NETFLIX.COM", "subs"), v.ideas.map { it.id })
        // £600 + £290 + £18 (the subscriptions add nothing), so the line says three of the four add to it
        // (walk-through 2026-11-22 A5: "from 3 ideas" was one idea's sum).
        assertEquals("£908 a year", v.total)
        assertEquals("from 3 of 4 ideas", v.from)
        assertNull(v.away)
        // Walk-through 2026-11-15 A16: the habit's yearly saving is its figure, so why doesn't say it a third time; Obi
        // still gets the sentence with the sum to reword, and the spoken line says it once.
        val coffee = v.ideas.first { it.id == "habit-coffee" }
        assertEquals("~£290/yr", coffee.figure)
        assertFalse(coffee.why.contains("£290"))
        assertTrue(coffee.why.endsWith("Halving it is where the yearly saving comes from."))
        assertEquals("£48 in the last 30 days, all at Costa Coffee. Halving it is where the yearly saving comes from.", coffee.why)
        assertTrue(coffee.ruleWhy.endsWith("Halving it saves about £290 a year."))
        assertEquals(1, Regex("£290").findAll(coffee.spoken).count())
        // Not for me on the coffee, Remind me on interest until 30 Oct.
        val away = MoneyIdeaState(notFor = setOf("habit-coffee"), until = mapOf("interest" to oct16 + 14))
        val w = assertNotNull(MoneyCheck.view(lines, oct16, regular, away))
        assertEquals(listOf("rise-NETFLIX.COM", "subs"), w.ideas.map { it.id })
        assertEquals("2 put away", w.away)
        // On the day it comes back it shows again.
        assertEquals(3, MoneyCheck.view(lines, oct16 + 14, regular, away)!!.ideas.size)
        // A kind of tip hidden before counts as put away.
        val hid = MoneyCheck.view(lines, oct16, regular, MoneyIdeaState(), setOf("habit"))!!
        assertTrue(hid.ideas.none { it.kind == "habit" })
        assertEquals("1 put away", hid.away)
        // Nothing found: the empty line.
        val none = MoneyCheck.view(listOf(line(oct16, -500, "TESCO STORES", MoneyCategory.GROCERIES)), oct16, emptyList(), MoneyIdeaState())!!
        assertEquals(MoneyCheck.EMPTY, none.empty)
        // Said once (walk-through A19): no "no ideas just now" over the empty line.
        assertEquals("", none.from)
        assertNull(none.total)
        assertNull(MoneyCheck.view(emptyList(), oct16, emptyList(), MoneyIdeaState()))
    }

    /** Walk-through 2026-11-15, A3: ideas that save no yearly sum (over usual) still give the card a big line. */
    @Test fun theHeadIsNeverJustFromTwoIdeas() {
        assertEquals("2 ideas", MoneyCheck.headline(0, 2))
        assertEquals(MoneyCheck.NO_SUM, MoneyCheck.fromLine(0, 2))
        assertEquals("1 idea", MoneyCheck.headline(0, 1))
        assertEquals("£350 a year", MoneyCheck.headline(35_000, 1))
        assertEquals("from 1 idea", MoneyCheck.fromLine(35_000, 1))
        // Walk-through 2026-11-22 A5: one idea's sum over three ideas says so; all of them adding reads as before.
        assertEquals("from 1 of 3 ideas", MoneyCheck.fromLine(30_000, 3, 1))
        assertEquals("from 3 ideas", MoneyCheck.fromLine(30_000, 3, 3))
        assertEquals(MoneyCheck.NO_SUM, MoneyCheck.fromLine(0, 3, 0))
        assertNull(MoneyCheck.headline(0, 0))
        assertEquals("", MoneyCheck.fromLine(0, 0))
        // Groceries well over its usual this month, nothing else: one idea with no sum, and the head says so.
        val months = (1..6).flatMap { m -> (0..3).map { w -> line(oct16 - 30L * m - 7L * w, -1_000, "TESCO STORES", MoneyCategory.GROCERIES) } }
        val now = (0..5).map { line(oct16 - it, -4_000, "TESCO STORES", MoneyCategory.GROCERIES) }
        val v = MoneyCheck.view(months + now, oct16, emptyList(), MoneyIdeaState())!!
        assertTrue(v.ideas.isNotEmpty() && v.ideas.all { it.savePence == 0L }, "the fixture should make only ideas without a sum: ${v.ideas.map { it.id }}")
        assertEquals("${v.ideas.size} idea${if (v.ideas.size == 1) "" else "s"}", v.total)
        assertEquals(MoneyCheck.NO_SUM, v.from)
        assertNull(v.empty)
    }

    /** Walk-through 2026-11-15 A4: Plan's over idea gives Spending's figure and names the one usual month behind it. */
    @Test fun overIdeaSaysSpendingsFigureAndItsUsual() {
        // August and September (a £60.25 usual: none, then £120.50), and £191.75 by Wed 21 Oct, as the Money shots.
        val oct21 = d(10, 21)
        val ls = listOf(line(d(8, 1), -14_200, "COUNCIL TAX", MoneyCategory.BILLS),
            line(d(9, 4), -6_240, "TESCO STORES", MoneyCategory.GROCERIES), line(d(9, 11), -5_810, "TESCO STORES", MoneyCategory.GROCERIES),
            line(d(10, 2), -7_125, "TESCO STORES", MoneyCategory.GROCERIES), line(d(10, 9), -6_490, "TESCO STORES", MoneyCategory.GROCERIES),
            line(d(10, 20), -5_560, "TESCO STORES", MoneyCategory.GROCERIES))
        val o = MoneyCheck.over(ls, oct21).single()
        assertEquals("Groceries over usual", o.title)
        assertEquals("£132 over", o.figure)
        assertEquals("Groceries £132 over usual this month. Usual is your 2-month average, about £60 a month. £191.75 so far in October, 10 days to go.", o.why)
        // Spending's note on the same figures says the same.
        assertEquals("£132 over usual", MoneySpendNote.of(MoneyCategory.GROCERIES, false, 19_175, 3, 6_025, "usual", true, 21, 31).text)
    }

    /** Found and fixing week 9, A1 (g04 12, g05 4): nothing in the usual months is new, never "over" a usual of £0. */
    @Test fun aNewCategoryIsNewOnPlanAndSpendingNotOverAUsualOfNothing() {
        val oct21 = d(10, 21)
        val ls = listOf(line(d(8, 1), -14_200, "COUNCIL TAX", MoneyCategory.BILLS), line(d(9, 1), -14_200, "COUNCIL TAX", MoneyCategory.BILLS),
            line(d(10, 14), -5_810, "SHELL", MoneyCategory.FUEL))
        val o = MoneyCheck.over(ls, oct21).single()
        assertEquals("Fuel new this month", o.title)
        assertEquals("£58 new", o.figure)
        assertEquals("Fuel is new this month: nothing in your 2-month average. £58.10 so far in October, 10 days to go.", o.why)
        assertTrue("over" !in o.why && "£0" !in o.why, o.why)
        assertEquals("£58 new this month", MoneySpendNote.of(MoneyCategory.FUEL, false, 5_810, 1, 0, "usual", true, 21, 31).text)
        // Plan's older tip says the same.
        assertEquals("Fuel new this month", MoneyTips.over(ls, oct21).single { it.id == "over-fuel" }.title)
    }

    @Test
    fun threeShowThenMore() {
        assertEquals("2 more ›", MoneyCheck.more(5, open = false))
        assertEquals(MoneyRefunds.FEWER, MoneyCheck.more(5, open = true))
        assertNull(MoneyCheck.more(3, open = false))
        // The mockup's lead: the first (biggest) idea as its own card, the next two as rows, the rest behind "2 more ›".
        val lines = interest + netflix + music + coffees
        val ideas = MoneyCheck.view(lines, oct16, MoneyTips.regular(lines, oct16), MoneyIdeaState())!!.ideas
        assertEquals("interest", MoneyCheck.lead(ideas)?.id)
        assertEquals(listOf("habit-coffee", "rise-NETFLIX.COM"), MoneyCheck.rest(ideas, open = false).map { it.id })
        assertEquals(listOf("habit-coffee", "rise-NETFLIX.COM", "subs"), MoneyCheck.rest(ideas, open = true).map { it.id })
        assertEquals("1 more ›", MoneyCheck.more(ideas.size, open = false))
        assertNull(MoneyCheck.lead(emptyList()))
        assertTrue(MoneyCheck.rest(ideas.take(1), open = false).isEmpty())
        assertTrue(MoneyCheck.validId("rise-NETFLIX.COM"))
        assertFalse(MoneyCheck.validId(""))
        assertFalse(MoneyCheck.validId("x|y"))
    }

    @Test
    fun remindAndNotForMeSyncWithUndoAndShowThemAgain() {
        var clockMs = 1L
        var opN = 0
        val replica = Replica("hh", "android", HlcClock("android", { clockMs++ }), InMemoryReplicaStore(), MekaSchema) { "op" + opN++ }
        val money = Money(replica) { 1L }
        val csv = "Date,Description,Amount\n15/09/2026,TESCO STORES,-10.00\n" + (0 until 10).joinToString("") { i ->
            val day = CivilDate.fromEpochDay(oct16 - i)
            "${day.day}/${day.month}/2026,COSTA COFFEE,-4.00\n"
        }
        assertFalse(money.import("Current account", csv).refused)
        fun view() = MoneyRules.view(money.accounts(), money.txns(), money.rules(), oct16, LocalCalendar.UTC, 0, money.hiddenTips(),
            ideaState = money.ideaState()).check!!
        assertEquals(listOf("habit-coffee"), view().ideas.map { it.id })
        val r = money.ideaRemind("habit-coffee", oct16)
        assertEquals("Obi brings it back on Fri 30 Oct", r.line)
        assertTrue(view().ideas.isEmpty())
        assertEquals("1 put away", view().away)
        assertTrue(money.hiddenTips().isEmpty(), "an idea is not a hidden kind of tip")
        assertTrue(money.undoCategory(r.undo!!))
        assertEquals(1, view().ideas.size)
        val n = money.ideaNotFor("habit-coffee")
        assertEquals(MoneyCheck.NOT_FOR_SAID, n.line)
        assertTrue(view().ideas.isEmpty())
        // Show them again brings back ideas and hidden kinds alike.
        money.hideTips("over")
        money.showIdeas()
        assertEquals(1, view().ideas.size)
        assertTrue(money.hiddenTips().isEmpty())
        assertTrue(money.ideaNotFor("bad|id").refused)
        // A month back shows no check (it's about now).
        assertNull(MoneyRules.view(money.accounts(), money.txns(), money.rules(), oct16, LocalCalendar.UTC, 1).check)
    }
}
