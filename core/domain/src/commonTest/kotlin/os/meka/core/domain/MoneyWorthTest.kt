package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Money manager, slice 8: net worth — typed things, balances, cards and the month-by-month line. Invented figures only. */
class MoneyWorthTest {
    private val today = CivilDate.toEpochDay(2026, 10, 17)
    private fun d(m: Int, day: Int, y: Int = 2026) = CivilDate.toEpochDay(y, m, day)

    @Test
    fun typedLinesReadAsWhatYouHaveOrOwe() {
        assertEquals(MoneyWorthParse("Pension", false, 4_200_000), MoneyWorth.parse("Pension £42,000"))
        assertEquals(MoneyWorthParse("Savings elsewhere", false, 1_200_000), MoneyWorth.parse("savings elsewhere 12k"))
        assertEquals(MoneyWorthParse("Car", false, 850_000), MoneyWorth.parse("Car 8.5k"))
        assertEquals(MoneyWorthParse("Car loan", true, 320_000), MoneyWorth.parse("Car loan £3,200"))
        assertEquals(MoneyWorthParse("Mortgage", true, 18_000_000), MoneyWorth.parse("Mortgage −£180,000"))
        assertEquals(MoneyWorthParse("Dad", true, 50_000), MoneyWorth.parse("I owe Dad £500"))
        assertEquals(MoneyWorthParse("ISA", false, 520_000), MoneyWorth.parse("ISA: £5.2k"))
        assertEquals(MoneyWorthParse("Watch", true, 30_000), MoneyWorth.parse("Watch -300"))
        assertNull(MoneyWorth.parse("Pension"))
        assertNull(MoneyWorth.parse("£42,000"))
        assertNull(MoneyWorth.parse("Car £0"))
        assertEquals("n-car-loan", MoneyWorth.idFor("Car loan"))
    }

    @Test
    fun aBalanceIsWorkedBackThroughItsStatement() {
        // £1,000 now (17 Oct); £200 spent on 10 Oct, £2,000 paid in on 30 Sep, £150 spent on 20 Sep.
        val a = MoneyWorthAccount("a-current", 100_000, today, listOf(d(10, 10) to -20_000L, d(9, 30) to 200_000L, d(9, 20) to -15_000L))
        assertEquals(100_000, MoneyWorth.balanceOn(a, today))
        assertEquals(120_000, MoneyWorth.balanceOn(a, d(9, 30)))
        assertEquals(-65_000, MoneyWorth.balanceOn(a, d(8, 31)))
        val pts = MoneyWorth.points(listOf(a), flat = 500_000, today = today)
        assertEquals(listOf("Sep", "Oct"), pts.map { it.label })
        assertEquals(listOf(620_000L, 600_000L), pts.map { it.pence })
        assertEquals("End of Sep 2026 · £6,200", pts[0].said)
        assertEquals("Now · £6,000", pts[1].said)
    }

    @Test
    fun theLineStartsWhereEveryAccountIsKnownAndKeepsTwelveMonths() {
        val old = MoneyWorthAccount("a", 0, today, listOf(d(1, 5, 2025) to -100L))
        val newer = MoneyWorthAccount("b", 0, today, listOf(d(8, 3) to -100L))
        assertEquals(listOf("Aug", "Sep", "Oct"), MoneyWorth.points(listOf(old, newer), 0, today).map { it.label })
        assertEquals(12, MoneyWorth.points(listOf(old), 0, today).size)
        assertEquals("Nov", MoneyWorth.points(listOf(old), 0, today).first().label)
    }

    @Test
    fun theWaitingLineNamesTheAccountItWaitsFor() {
        // Found and fixing week 6, A8: never "once a second month is in your statements" beside months of statements.
        assertEquals("A month-by-month line shows here from November: Savings' statements start in October.", MoneyWorth.chartWaitLine("Savings", 2026 * 12 + 9))
        assertEquals("A month-by-month line shows here from January: Joint account's statements start in December.", MoneyWorth.chartWaitLine("Joint account", 2026 * 12 + 11))
        assertEquals(MoneyWorth.CHART_ONE, MoneyWorth.chartWaitLine(" ", 2026 * 12 + 9))
        val accounts = listOf(
            MoneyAccount("a-current", "Current account", "csv", 1L, MoneyBalance(100_000, today, typed = false)),
            MoneyAccount("a-saver", "Savings", "csv", 1L, MoneyBalance(80_000, today, typed = true)),
        )
        val lines = listOf(Triple("a-current", d(8, 3), -1_000L), Triple("a-current", d(10, 3), -1_000L), Triple("a-saver", d(10, 12), 5_000L))
        val v = MoneyWorth.view(accounts, emptyList(), emptyList(), lines, today)
        assertEquals("A month-by-month line shows here from November: Savings' statements start in October.", v.chartLine)
    }

    @Test
    fun theTotalCountsBalancesCardsAndTypedThingsAndSaysWhatIsMissing() {
        val accounts = listOf(
            MoneyAccount("a-current", "Current account", "csv", 1L, MoneyBalance(184_000, d(10, 16), typed = false)),
            MoneyAccount("a-credit", "Credit card", "csv", 1L),
            MoneyAccount("a-saver", "Saver", "csv", 1L),
        )
        val cards = listOf(MoneyCard("a-credit", "Credit card", MoneyCards.CREDIT, statementPence = 64_000))
        val items = listOf(
            MoneyWorthItem("n-pension", "Pension", false, 4_200_000, today),
            MoneyWorthItem("n-car-loan", "Car loan", true, 320_000, d(10, 1)),
        )
        val lines = listOf(Triple("a-current", d(9, 25), -6_000L), Triple("a-current", d(10, 12), -10_000L))
        val v = MoneyWorth.view(accounts, cards, items, lines, today)
        // 1,840 + 42,000 − 640 − 3,200
        assertEquals("£40,000", v.total)
        assertEquals("You have £43,840 · you owe £3,840", v.splitLine)
        assertEquals("Partial · 1 account has no balance yet", v.missingLine)
        assertEquals(listOf("Credit card", "Current account", "Saver", "Pension", "Car loan"), v.rows.map { it.name })
        assertEquals("−£640", v.rows[0].amount)
        assertTrue(v.rows[2].needsBalance)
        assertEquals("−£3,200", v.rows[4].amount)
        assertEquals("Owed · typed 1 Oct 2026", v.rows[4].line)
        assertTrue(v.rows[4].removable)
        // End of Sep: 1,840 + 100 spent since = 1,940.
        assertEquals(listOf(4_010_000L, 4_000_000L), v.points.map { it.pence })
        assertEquals("Down £100 since the end of Sep", v.changeLine)
    }

    @Test
    fun aCardsSpendingMovesTheLineSoTheChangeIsTheMonthsMoney() {
        // Found and fixing week 5, A5 (g1a 6): the card's owed was flat on every point, so "Up … since the end of Sep"
        // left out October's card spending. Now the change is exactly what came in and went out in October.
        val accounts = listOf(
            MoneyAccount("a-current", "Current account", "csv", 1L, MoneyBalance(150_000, today, typed = true)),
            MoneyAccount("a-plat", "Platinum Card", "csv", 1L),
            MoneyAccount("a-rewards", "Rewards Card", "csv", 1L),
        )
        val cards = listOf(
            MoneyCard("a-plat", "Platinum Card", MoneyCards.CREDIT, statementPence = 420_000),
            MoneyCard("a-rewards", "Rewards Card", MoneyCards.CREDIT, statementPence = 180_000),
        )
        val lines = listOf(
            Triple("a-current", d(8, 20), -5_000L), Triple("a-current", d(9, 5), 250_000L), Triple("a-current", d(10, 5), 250_000L),
            Triple("a-current", d(10, 9), -6_490L), Triple("a-current", d(10, 15), -5_000L),
            Triple("a-plat", d(10, 6), -3_249L), Triple("a-plat", d(10, 13), -2_180L),
            Triple("a-rewards", d(10, 15), 5_000L),
        )
        val v = MoneyWorth.view(accounts, cards, emptyList(), lines, today)
        assertEquals("−£4,500", v.total)
        val october = lines.filter { it.second > d(9, 30) }.sumOf { it.third }
        assertEquals(238_081L, october)
        assertEquals("Up £2,380.81 since the end of Sep", v.changeLine)
        assertEquals(v.points[2].pence - v.points[1].pence, october)
        // End of Aug: the current account before September's pay; the cards before their first line.
        assertEquals(listOf(-938_081L, -688_081L, -450_000L), v.points.map { it.pence })
        // The card statements start in October; the line still starts where the current account's does.
        assertEquals(listOf("Aug", "Sep", "Oct"), v.points.map { it.label })
        assertEquals("Cash £1,500 · owed on cards £6,000", MoneyTotal.card(v)!!.breakdown)
    }

    @Test
    fun aCardsBalanceIsOwedNeverMoneyYouHave() {
        // Money's wrong numbers (2): a bank card that isn't marked as one still counts as a card; a marked card with
        // nothing typed uses its balance; one with neither is unknown and the total partial. Meka 2026-11-07: from the
        // bank feed only a negative card balance is owed; a positive one (+£3,000, its available credit) owes nothing.
        val accounts = listOf(
            MoneyAccount("a-current", "Oakbank current", "bank", 1L, MoneyBalance(500_000, today, typed = false)),
            MoneyAccount("a-premier", "Oakbank Premier Card", "bank", 1L, MoneyBalance(300_000, today, typed = false)),
            MoneyAccount("a-plat", "Amex Platinum", "bank", 1L, MoneyBalance(-120_000, today, typed = false)),
            MoneyAccount("a-gold", "Amex Gold", "bank", 1L),
        )
        val cards = listOf(MoneyCard("a-plat", "Amex Platinum", MoneyCards.CHARGE), MoneyCard("a-gold", "Amex Gold", MoneyCards.CREDIT))
        val v = MoneyWorth.view(accounts, cards, emptyList(), emptyList(), today)
        // 5,000 − 1,200: the Premier card's +£3,000 is not owed
        assertEquals("£3,800", v.total)
        assertEquals("You have £5,000 · you owe £1,200", v.splitLine)
        assertEquals(120_000L, v.cardsOwePence)
        val premier = v.rows.single { it.id == "a-premier" }
        assertEquals(MoneyWorth.CARD, premier.kind)
        assertEquals("£0", premier.amount)
        assertFalse(premier.owes)
        assertEquals("Card · nothing owed · £3,000 available", premier.line)
        assertEquals("Oakbank Premier Card, card, nothing owed", premier.spoken)
        assertEquals("−£1,200", v.rows.single { it.id == "a-plat" }.amount)
        assertEquals("Card · its balance, owed", v.rows.single { it.id == "a-plat" }.line)
        val gold = v.rows.single { it.id == "a-gold" }
        assertEquals(MoneyWorth.UNKNOWN_CARD, gold.line)
        assertEquals("", gold.amount)
        assertEquals("Partial · 1 account has no balance yet", v.missingLine)
        // An unmarked card with no balance can have one typed.
        val bare = MoneyWorth.view(listOf(MoneyAccount("a-premier", "Oakbank Premier Card", "bank", 1L)), emptyList(), emptyList(), emptyList(), today)
        assertTrue(bare.rows.single().needsBalance)
        // A16: with nothing counted the total card's "Add each account's balance…" says it; no "Partial" under it.
        assertNull(bare.missingLine)
    }

    @Test
    fun withNothingCountedItSaysWhatToDo() {
        val v = MoneyWorth.view(listOf(MoneyAccount("a", "Current account", "csv", 1L)), emptyList(), emptyList(), emptyList(), today)
        assertNull(v.total)
        assertEquals(MoneyWorth.EMPTY, v.empty)
        assertTrue(v.points.isEmpty())
    }

    private fun wallet(id: String, label: String, equity: Long?, rate: Long?, day: Long? = today) = TradingWallet(
        id, "0x" + "ab12".repeat(10), label, TradingTracker.OK, 1L, 1L, equity, null, null, null, null, null, emptyList(),
        gbpPerUsdMicros = rate, fxDay = day,
    )

    @Test
    fun hyperliquidAccountsCountInPoundsAtTheEcbRate() {
        assertEquals(79_123L, TradingTracker.pence(100_000, 791_234))
        assertEquals("£0.79 to the dollar", TradingTracker.rateLine(791_234))
        assertEquals("£1.00 to the dollar", TradingTracker.rateLine(999_999))
        assertTrue(!TradingTracker.rateOk(5_000_000))
        val items = listOf(MoneyWorthItem("n-pension", "Pension", false, 1_000_000, today))
        // $2,000.00 at £0.75 = £1,500; a second account not read with a rate yet isn't counted.
        val v = MoneyWorth.view(emptyList(), emptyList(), items, emptyList(), today,
            listOf(wallet("w1", "Main", 200_000, 750_000), wallet("w2", "Bot", 50_000, null), wallet("w3", "New", null, null)))
        assertEquals("£11,500", v.total)
        assertEquals("You have £11,500 · you owe £0", v.splitLine)
        val main = v.rows.single { it.id == "w1" }
        assertEquals(MoneyWorth.TRADING, main.kind)
        assertEquals("£1,500", main.amount)
        assertEquals("Hyperliquid · $2,000.00 at £0.75 to the dollar · today's rate", main.line)
        val bot = v.rows.single { it.id == "w2" }
        assertEquals("", bot.amount)
        assertEquals("$500.00 · counted once today's dollar rate is in", bot.line)
        assertTrue(v.rows.none { it.id == "w3" })
        assertEquals(MoneyWorth.FOOT_TRADING, v.foot)
        // Trading alone is enough for a total; an older rate says its day.
        val alone = MoneyWorth.view(emptyList(), emptyList(), emptyList(), emptyList(), today, listOf(wallet("w1", "Main", 200_000, 750_000, d(10, 16))))
        assertEquals("£1,500", alone.total)
        assertTrue(alone.rows.single().line.endsWith("the rate of Fri 16 Oct"), alone.rows.single().line)
    }

    @Test
    fun whatHeTypedIsOneRowOnTheCardAndAListInItsSheet() {
        // Money review, layout rule (e): the typed things and the field leave the card for a sheet.
        val none = MoneyWorth.view(emptyList(), emptyList(), emptyList(), emptyList(), today)
        val add = MoneyWorthOther.row(none)!!
        assertTrue(add.add)
        assertNull(add.amount)
        assertEquals(MoneyWorthOther.ADD_LINE, add.line)
        assertTrue(MoneyWorthOther.rows(none).isEmpty())
        assertNull(MoneyWorthOther.row(null))
        val items = listOf(
            MoneyWorthItem("n-pension", "Pension", false, 4_200_000, today),
            MoneyWorthItem("n-car", "Car", false, 850_000, today),
            MoneyWorthItem("n-car-loan", "Car loan", true, 320_000, today),
            MoneyWorthItem("n-boat", "Boat", false, 100_000, today),
            MoneyWorthItem("n-dad", "Dad", true, 50_000, today),
        )
        // With an account balance counted too (otherwise the typed things are the whole total: see the next test).
        val current = listOf(MoneyAccount("a-current", "Current account", "csv", 1L, MoneyBalance(184_000, today, typed = false)))
        val w = MoneyWorth.view(current, emptyList(), items, emptyList(), today)
        val r = MoneyWorthOther.row(w)!!
        assertTrue(!r.add)
        assertEquals("£47,800", r.amount)
        assertEquals("Pension · Car · Boat + 2 more", r.line)
        assertTrue(r.spoken.startsWith("Outside these accounts, £47,800"))
        assertEquals(listOf("Pension", "Car", "Boat", "Car loan", "Dad"), MoneyWorthOther.rows(w).map { it.name })
        assertTrue(MoneyWorthOther.rows(w).all { it.removable })
        val owed = MoneyWorthOther.row(MoneyWorth.view(current, emptyList(), listOf(items[2]), emptyList(), today))!!
        assertEquals("−£3,200", owed.amount)
        assertTrue(owed.owes)
        assertEquals("Car loan", owed.line)
        assertTrue(owed.spoken.contains("owed £3,200"))
    }

    @Test
    fun theSheetsHintNeverRepeatsWhatHeTyped() {
        // Found and fixing week 9, A1 (g04 6): "Pension £42,000 · …" sat under the £42,000 pension he had typed.
        fun hintWith(vararg names: String) = MoneyWorthOther.hint(MoneyWorthOther.rows(MoneyWorth.view(emptyList(), emptyList(),
            names.mapIndexed { i, n -> MoneyWorthItem("n-$i", n, n.contains("loan"), 100_000, today) }, emptyList(), today)))
        assertEquals(MoneyWorthOther.HINT, hintWith())
        assertEquals("Car £8,500 · Car loan £3,200 · Savings elsewhere £12,000", hintWith("Pension"))
        assertEquals("Pension £42,000 · Savings elsewhere £12,000", hintWith("car", "Car loan"))
        assertEquals(MoneyWorthOther.HINT_OTHER, hintWith("Pension", "Car", "Car loan", "Savings elsewhere"))
    }

    @Test
    fun aTypedTotalIsShownOnceWhenItIsAllThereIs() {
        // Walk-through A14: only a typed pension counted → the card's head says "Outside these accounts £42,000", so
        // the row names what's in it and says Change instead of repeating £42,000.
        val pension = listOf(MoneyWorthItem("n-pension", "Pension", false, 4_200_000, today))
        val w = MoneyWorth.view(emptyList(), emptyList(), pension, emptyList(), today)
        assertEquals("£42,000", w.total)
        assertEquals(MoneyTotal.OUTSIDE_ONLY, MoneyTotal.card(w)!!.head)
        val r = MoneyWorthOther.row(w)!!
        assertEquals(MoneyWorthOther.CHANGE, r.amount)
        assertTrue(r.add)
        assertEquals("Pension", r.line)
        assertTrue(!r.spoken.contains("£42,000"), r.spoken)
    }
    /** Week 9 A12 (g04 14): the typed things' sheet has one short line; "today's figures" is said behind Accounts' ⓘ. */
    @Test
    fun theTypedThingsSheetSaysOneShortLine() {
        assertTrue(MoneyWorthOther.LINE.split(" ").size <= 7, "the sheet's line is a sentence again: ${MoneyWorthOther.LINE}")
        assertTrue(" · " !in MoneyWorthOther.LINE, MoneyWorthOther.LINE)
        assertTrue("what you type stay at today's figures" in MoneyWorth.FOOT, MoneyWorth.FOOT)
        assertTrue("what you type stay at today's figures" in MoneyWorth.FOOT_TRADING, MoneyWorth.FOOT_TRADING)
    }

    @Test
    fun aFeedCardInCreditOwesNothingButTypedOrStatementFiguresStayOwed() {
        val feedOwing = MoneyAccount("c1", "Visa", "bank", 1L, MoneyBalance(-120_000, today, typed = false))
        val feedRefund = MoneyAccount("c2", "Visa", "bank", 1L, MoneyBalance(1_240, today, typed = false))
        val typed = MoneyAccount("c3", "Visa", "bank", 1L, MoneyBalance(64_000, today, typed = true))
        val file = MoneyAccount("c4", "Visa", "csv", 1L, MoneyBalance(64_000, today, typed = false))
        assertEquals(120_000L, MoneyCards.owedFromBalance(feedOwing))
        assertEquals(0L, MoneyCards.owedFromBalance(feedRefund))
        assertEquals(1_240L, MoneyCards.creditFromBalance(feedRefund))
        assertEquals("Card · nothing owed · £12.40 in credit", MoneyCards.nothingOwedLine(1_240))
        assertEquals(MoneyCards.NOTHING_OWED, MoneyCards.nothingOwedLine(0))
        assertEquals(64_000L, MoneyCards.owedFromBalance(typed))
        assertEquals(0L, MoneyCards.creditFromBalance(typed))
        assertEquals(64_000L, MoneyCards.owedFromBalance(file))
        assertNull(MoneyCards.owedFromBalance(MoneyAccount("c5", "Visa", "bank", 1L)))
        // A statement typed for the card still wins over the feed's sign.
        val v = MoneyWorth.view(listOf(feedRefund), listOf(MoneyCard("c2", "Visa", MoneyCards.CREDIT, statementPence = 45_000)), emptyList(), emptyList(), today)
        assertEquals("−£450", v.rows.single().amount)
    }
}
