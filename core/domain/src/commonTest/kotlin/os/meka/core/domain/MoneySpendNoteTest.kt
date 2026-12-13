package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class MoneySpendNoteTest {
    private fun note(
        c: MoneyCategory = MoneyCategory.GROCERIES, pounds: Long, avgPounds: Long?, partial: Boolean = false, day: Int = 30,
        usual: String = "usual", own: Boolean = false, n: Int = 3,
    ) = MoneySpendNote.of(c, own, pounds * 100, n, avgPounds?.let { it * 100 }, usual, partial, day, 30)

    @Test
    fun aFinishedMonthComparesWithTheWholeUsualMonth() {
        assertEquals(MoneySpendNote.Note("£20 under usual", MoneyTone.GOOD), note(pounds = 402, avgPounds = 422))
        assertEquals(MoneySpendNote.Note("£110 over usual", MoneyTone.OVER), note(MoneyCategory.TRANSPORT, pounds = 270, avgPounds = 160))
        assertEquals(MoneySpendNote.Note("as usual", MoneyTone.QUIET), note(pounds = 410, avgPounds = 400))
        // £25 over a £400 usual is under the share that counts as over.
        assertEquals("as usual", note(pounds = 425, avgPounds = 400).text)
    }

    @Test
    fun oneMonthBeforeIsNamed() {
        assertEquals("£20 under September", note(pounds = 402, avgPounds = 422, usual = "September").text)
        assertEquals("about the same as September", note(pounds = 400, avgPounds = 400, usual = "September").text)
        // Week 8 A3: a new category says its figure as over, the way the ring's middle counts it.
        assertEquals(MoneySpendNote.Note("£40 over September · none in September", MoneyTone.OVER), note(pounds = 40, avgPounds = 0, usual = "September"))
        assertEquals(MoneySpendNote.Note("£40 over usual · new", MoneyTone.OVER), note(pounds = 40, avgPounds = 0))
        assertEquals(MoneySpendNote.Note("£40 over usual · new this month", MoneyTone.OVER), note(pounds = 40, avgPounds = 0, partial = true, day = 21))
        // A small new one under the threshold stays quiet and counts nothing.
        assertEquals(MoneySpendNote.Note("new this month", MoneyTone.QUIET), note(pounds = 12, avgPounds = 0, partial = true, day = 21))
        assertEquals("none in September", note(pounds = 12, avgPounds = 0, usual = "September").text)
        assertEquals(0L, MoneySpendNote.shownDiff(MoneyCategory.FUEL, false, 1_200, 1, 0, "usual", true, 21, 31))
    }

    @Test
    fun noMonthBeforeKeepsTheCountAndOtherSaysWhatItIs() {
        assertEquals("3 payments", note(pounds = 402, avgPounds = null).text)
        assertEquals("1 payment", note(pounds = 4, avgPounds = null, n = 1).text)
        assertEquals("14 without a category", note(MoneyCategory.OTHER, pounds = 424, avgPounds = 300, n = 14).text)
        // One of his own categories (Other underneath) compares like any other.
        assertEquals("£50 over usual", note(MoneyCategory.OTHER, pounds = 150, avgPounds = 100, own = true).text)
    }

    @Test
    fun thisMonthComparesWithTheUsualPaceByToday() {
        // Day 15 of 30: half of a £400 usual is £200.
        assertEquals("£50 under usual", note(pounds = 150, avgPounds = 400, partial = true, day = 15).text)
        assertEquals("£100 over usual", note(pounds = 300, avgPounds = 400, partial = true, day = 15).text)
        // Too early in the month to say.
        assertEquals("3 payments", note(pounds = 300, avgPounds = 400, partial = true, day = 3).text)
    }

    @Test
    fun billsGoOutInLumpsSoThisMonthOnlySaysOverPastTheWholeMonth() {
        assertEquals("as usual", note(MoneyCategory.BILLS, pounds = 388, avgPounds = 390, partial = true, day = 10).text)
        assertEquals("as usual", note(MoneyCategory.BILLS, pounds = 100, avgPounds = 390, partial = true, day = 10).text)
        assertEquals(MoneyTone.OVER, note(MoneyCategory.BILLS, pounds = 500, avgPounds = 390, partial = true, day = 10).tone)
        // A finished month is under like anything else.
        assertEquals("£290 under usual", note(MoneyCategory.BILLS, pounds = 100, avgPounds = 390).text)
    }

    /** Walk-through 2026-11-15 A4: past a whole usual month, the note says how far past it (Plan's idea's figure). */
    @Test
    fun pastTheWholeUsualMonthSaysHowFarPastIt() {
        // Day 21 of 31 with a £60.25 usual: the pace by today is about £41, but £191.75 is past the whole month.
        val n = MoneySpendNote.of(MoneyCategory.GROCERIES, false, 19_175, 3, 6_025, "usual", true, 21, 31)
        assertEquals(MoneySpendNote.Note("£132 over usual", MoneyTone.OVER), n)
        // Over the pace but not past the whole month: the pace by today, as before.
        assertEquals("£100 over usual", note(pounds = 300, avgPounds = 400, partial = true, day = 15).text)
        // Just past the whole month (under the share that counts as over): still the pace.
        assertEquals("£210 over usual", note(pounds = 410, avgPounds = 400, partial = true, day = 15).text)
    }

    /** Found and fixing week 5, A13: a payment this month that comes round again before payday says when. */
    @Test
    fun aPaymentDueAgainBeforePaydaySaysPaidAndNext() {
        val paid = CivilDate.toEpochDay(2026, 10, 1)
        val next = CivilDate.toEpochDay(2026, 11, 1)
        val quiet = MoneySpendNote.Note("as usual", MoneyTone.QUIET)
        assertEquals(MoneySpendNote.Note("paid Thu 1 Oct · next Sun 1 Nov", MoneyTone.QUIET), MoneySpendNote.dueAgain(quiet, listOf(paid to next)))
        // A note that compares keeps its figure and tone, and adds the next day.
        val over = MoneySpendNote.Note("£30 over usual", MoneyTone.OVER)
        assertEquals(MoneySpendNote.Note("£30 over usual · next Sun 1 Nov", MoneyTone.OVER), MoneySpendNote.dueAgain(over, listOf(paid to next)))
        // Several payees: counted, not each named.
        assertEquals("paid this month · 2 due again", MoneySpendNote.dueAgain(quiet, listOf(paid to next, paid + 2 to next + 2)).text)
        // None: the note as it was.
        assertEquals(quiet, MoneySpendNote.dueAgain(quiet, emptyList()))
    }

    @Test
    fun theRingsMiddleAgreesWithTheRowsWhenABillLandsOnTheFirst() {
        // Week 6 A4: usual £142 council tax, £60 groceries, £20 coffee (£222 a month). By the 21st of 31 the bill is out
        // whole, groceries are £191.75 and coffee £10. A straight pro-rata of £222 is £150, so "£434 over"; the rows say
        // Groceries £132 over and the rest as usual.
        fun c(cat: MoneyCategory, pence: Long, avg: Long?) = MoneySpendNote.PaceCat(cat, own = false, pence = pence, avg = avg)
        val cats = listOf(c(MoneyCategory.BILLS, 14_200, 14_200), c(MoneyCategory.GROCERIES, 19_175, 6_000), c(MoneyCategory.COFFEE, 1_000, 2_000))
        val against = MoneySpendNote.paceAgainst(cats, 21, 31)
        assertEquals(14_200L + 6_000L + 2_000L * 21 / 31, against)
        val spent = cats.sumOf { it.pence }
        val ring = MoneySpending.centre(true, "October", spent, 22_200, "usual", 21, 31, against)
        assertEquals("£128 over usual by the 21st", ring.sub)
        // On the 5th, with only the bill and a shop out, an on-track month isn't hundreds over.
        val early = listOf(c(MoneyCategory.BILLS, 14_200, 14_200), c(MoneyCategory.GROCERIES, 1_500, 6_000), c(MoneyCategory.COFFEE, 320, 2_000))
        val e = MoneySpending.centre(true, "October", early.sumOf { it.pence }, 22_200, "usual", 5, 31, MoneySpendNote.paceAgainst(early, 5, 31))
        assertEquals("about usual by the 5th", e.sub)
        // A bill not yet out isn't "under"; one past its usual month counts its over.
        assertEquals(0L, MoneySpendNote.paceAgainst(listOf(c(MoneyCategory.BILLS, 0, 14_200)), 10, 31))
        assertEquals(14_200L, MoneySpendNote.paceAgainst(listOf(c(MoneyCategory.BILLS, 20_000, 14_200)), 10, 31))
        // Nothing usual, nothing to pace; his own category paces like any other.
        assertEquals(0L, MoneySpendNote.paceAgainst(listOf(c(MoneyCategory.FUN, 5_000, null)), 10, 31))
        assertEquals(3_100L * 10 / 31, MoneySpendNote.paceAgainst(listOf(MoneySpendNote.PaceCat(MoneyCategory.OTHER, true, 500, 3_100)), 10, 31))
    }
    @Test
    fun theRingsMiddleIsTheSumOfWhatTheRowsSay() {
        // Week 7 A5 (g2a 2): the middle adds the rows' own figures, so it never says more than they do.
        fun d(cat: MoneyCategory, pence: Long, avg: Long?, day: Int = 21, own: Boolean = false) =
            MoneySpendNote.shownDiff(cat, own, pence, 3, avg, "usual", true, day, 31)
        // Groceries "£132 over usual" (past its whole month), Transport over its pace, Fuel new, Other unsorted, a bill as usual.
        val groceries = d(MoneyCategory.GROCERIES, 19_175, 6_000)
        assertEquals(13_200L, groceries)
        assertEquals("£132 over usual", MoneySpendNote.of(MoneyCategory.GROCERIES, false, 19_175, 3, 6_000, "usual", true, 21, 31).text)
        assertEquals(5_800L, d(MoneyCategory.FUEL, 5_810, 0))
        // Week 8 A3: and its row says that £58 as over, so the over figures on the rows add up to the middle.
        assertEquals("£58 over usual · new this month", MoneySpendNote.of(MoneyCategory.FUEL, false, 5_810, 1, 0, "usual", true, 21, 31).text)
        assertEquals(0L, d(MoneyCategory.OTHER, 5_019, 4_000))
        assertEquals(0L, d(MoneyCategory.BILLS, 14_200, 14_200))
        // A small over under the threshold says "as usual", so it counts nothing.
        assertEquals("as usual", MoneySpendNote.of(MoneyCategory.COFFEE, false, 1_500, 3, 2_000, "usual", true, 21, 31).text)
        assertEquals(0L, d(MoneyCategory.COFFEE, 1_500, 2_000))
        // An under counts against.
        val under = MoneySpendNote.of(MoneyCategory.TAKEAWAY, false, 0, 0, 9_000, "usual", true, 21, 31)
        assertEquals("£61 under usual", under.text)
        assertEquals(-6_100L, d(MoneyCategory.TAKEAWAY, 0, 9_000))
        val sum = groceries + 5_800L - 6_100L
        val ring = MoneySpending.centre(true, "October", 58_300, 23_400, "usual", 21, 31, rowsDiff = sum)
        assertEquals("£129 over usual by the 21st", ring.sub)
        // Before the rows compare (they show payment counts), neither does the middle: no "£61 over usual by the 5th".
        assertEquals(0L, d(MoneyCategory.GROCERIES, 7_125, 6_000, day = 5))
        val early = MoneySpending.centre(true, "October", 21_600, 23_400, "usual", 5, 31, rowsDiff = 0)
        assertEquals(MoneySpending.TOO_EARLY, early.sub)
        assertEquals(MoneyTone.QUIET, early.tone)
        // A finished month: the rows' sum too.
        assertEquals("£40 under usual", MoneySpending.centre(false, "September", 30_000, 23_400, "usual", 30, 30, rowsDiff = -4_000).sub)
    }
}

