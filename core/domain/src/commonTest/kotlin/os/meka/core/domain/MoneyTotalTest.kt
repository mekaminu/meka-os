package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Money's mockup check, item 7: Accounts' total card — "Across N accounts and trading", the total, one breakdown line. */
class MoneyTotalTest {
    private val today = CivilDate.toEpochDay(2026, 10, 28)

    private fun wallet(id: String, equity: Long, rate: Long) = TradingWallet(
        id, "0x" + "cd34".repeat(10), "Main", TradingTracker.OK, 1L, 1L, equity, null, null, null, null, null, emptyList(),
        gbpPerUsdMicros = rate, fxDay = today,
    )

    @Test
    fun theCardSaysAcrossHowManyAndBreaksTheTotalDownAsTheMockup() {
        // The mockup's figures: cash 1,204 + 4,100 + 620; two cards owing 4,200 and 1,800 (+ 686 on a third);
        // trading $8,140 at £0.80 = £6,512.
        val accounts = listOf(
            MoneyAccount("a-cur", "Current account", "bank", 1L, MoneyBalance(120_400, today, typed = false)),
            MoneyAccount("a-sav", "Savings", "bank", 1L, MoneyBalance(410_000, today, typed = false)),
            MoneyAccount("a-biz", "Business", "bank", 1L, MoneyBalance(62_000, today, typed = false)),
            MoneyAccount("a-c1", "Card 09", "bank", 1L),
            MoneyAccount("a-c2", "Card 01", "bank", 1L),
            MoneyAccount("a-c3", "Card 77", "bank", 1L),
        )
        val cards = listOf(
            MoneyCard("a-c1", "Card 09", MoneyCards.CREDIT, statementPence = 420_000),
            MoneyCard("a-c2", "Card 01", MoneyCards.CREDIT, statementPence = 180_000),
            MoneyCard("a-c3", "Card 77", MoneyCards.CREDIT, statementPence = 68_600),
        )
        val w = MoneyWorth.view(accounts, cards, emptyList(), emptyList(), today, listOf(wallet("w1", 814_000, 800_000)))
        val c = MoneyTotal.card(w)!!
        assertEquals("Across 6 accounts and trading", c.head)
        assertEquals("£5,750", c.total)
        assertEquals("Cash £5,924 · trading £6,512 · owed on cards £6,686", c.breakdown)
        assertNull(c.empty)
        assertTrue(c.spoken.startsWith("Total £5,750, across 6 accounts and trading."), c.spoken)
    }

    @Test
    fun whatHeTypedIsInTheBreakdownAndPartsWithNothingStayOut() {
        val accounts = listOf(MoneyAccount("a-cur", "Current account", "csv", 1L, MoneyBalance(-5_000, today, typed = true)))
        val items = listOf(
            MoneyWorthItem("n-pension", "Pension", false, 4_200_000, today),
            MoneyWorthItem("n-car-loan", "Car loan", true, 320_000, today),
        )
        val c = MoneyTotal.card(MoneyWorth.view(accounts, emptyList(), items, emptyList(), today))!!
        // Found and fixing week 9, A1: the head names what he typed outside too, as the total counts it.
        assertEquals("Across 1 account and 2 things outside", c.head)
        assertEquals("£38,750", c.total)
        assertEquals("Cash −£50 · outside £38,800", c.breakdown)
    }

    @Test
    fun beforeAnythingIsCountedItSaysWhatToDoInOneLine() {
        val c = MoneyTotal.card(MoneyWorth.view(listOf(MoneyAccount("a", "Current account", "csv", 1L)), emptyList(), emptyList(), emptyList(), today))!!
        assertNull(c.total)
        assertNull(c.breakdown)
        assertEquals(MoneyTotal.EMPTY, c.empty)
        assertEquals("Across 1 account", c.head)
        // Found and fixing week 4, A16: said once, not again as "Partial · 1 account has no balance yet" under it.
        assertNull(MoneyWorth.view(listOf(MoneyAccount("a", "Current account", "csv", 1L)), emptyList(), emptyList(), emptyList(), today).missingLine)
        // No account at all: it doesn't speak of "each account's balance".
        val none = MoneyTotal.card(MoneyWorth.view(emptyList(), emptyList(), emptyList(), emptyList(), today))!!
        assertEquals(MoneyTotal.NONE, none.head)
        assertEquals(MoneyTotal.NO_ACCOUNTS, none.empty)
        assertTrue("each account" !in none.spoken, none.spoken)
        assertNull(MoneyTotal.card(null))
        assertEquals("Across trading", MoneyTotal.head(0, 1))
        assertEquals(MoneyTotal.NONE, MoneyTotal.head(0, 0))
    }

    @Test
    fun theHeadNamesEverythingTheTotalCounts() {
        // Found and fixing week 9, A1 (g03 16, g04 7): "Across 3 accounts £36,800" held the £42,000 pension shown under
        // "Outside these accounts" as well.
        assertEquals("Across 3 accounts and 1 thing outside", MoneyTotal.head(3, 0, 1))
        assertEquals("Across 3 accounts, trading and 2 things outside", MoneyTotal.head(3, 1, 2))
        assertEquals("Across trading and 1 thing outside", MoneyTotal.head(0, 1, 1))
        assertEquals(MoneyTotal.OUTSIDE_ONLY, MoneyTotal.head(0, 0, 1))
        assertEquals("Across 3 accounts", MoneyTotal.head(3, 0, 0))
        val accounts = listOf(
            MoneyAccount("a-cur", "Current account", "csv", 1L, MoneyBalance(124_000, today, typed = true)),
            MoneyAccount("a-sav", "Savings", "csv", 1L, MoneyBalance(80_000, today, typed = true)),
            MoneyAccount("a-c1", "Card 09", "bank", 1L),
        )
        val cards = listOf(MoneyCard("a-c1", "Card 09", MoneyCards.CREDIT, statementPence = 420_000))
        val items = listOf(MoneyWorthItem("n-pension", "Pension", false, 4_200_000, today))
        val c = MoneyTotal.card(MoneyWorth.view(accounts, cards, items, emptyList(), today))!!
        assertEquals("Across 3 accounts and 1 thing outside", c.head)
        assertEquals("£39,840", c.total)
        assertEquals("Cash £2,040 · owed on cards £4,200 · outside £42,000", c.breakdown)
        assertTrue(c.spoken.startsWith("Total £39,840, across 3 accounts and 1 thing outside."), c.spoken)
    }

    @Test
    fun withNoBalanceInOnlyWhatHeTypedOutsideLeadsAndNothingSaysPartial() {
        // Walk-through A4: two accounts with no balance and a typed pension read "Across 2 accounts £42,000",
        // "Outside £42,000" twice and "Partial" with nothing counted.
        val accounts = listOf(
            MoneyAccount("a-cur", "Current account", "csv", 1L),
            MoneyAccount("a-sav", "Savings", "csv", 1L),
        )
        val items = listOf(MoneyWorthItem("n-pension", "Pension", false, 4_200_000, today))
        val w = MoneyWorth.view(accounts, emptyList(), items, emptyList(), today)
        val c = MoneyTotal.card(w)!!
        assertEquals(MoneyTotal.OUTSIDE_ONLY, c.head)
        assertEquals("£42,000", c.total)
        assertNull(c.breakdown)
        assertEquals("Your 2 accounts aren't in it yet. Add their balances", w.missingLine)
        // Walk-through 2026-11-08 A10: the card's head is not the outside row's title, so the label shows once and the
        // big figure isn't read as the outside row's own.
        assertEquals("Counted so far", c.head)
        assertNotEquals(MoneyWorthOther.row(w)!!.title, c.head)
        assertEquals("Your account isn't in it yet. Add its balance", MoneyWorth.noneCountedLine(1))
        // One balance in: the head counts only it, the breakdown has two parts, and Partial is true again.
        val one = MoneyWorth.view(listOf(accounts[0].copy(balance = MoneyBalance(100_000, today, typed = true)), accounts[1]),
            emptyList(), items, emptyList(), today)
        val c1 = MoneyTotal.card(one)!!
        assertEquals("Across 1 account and 1 thing outside", c1.head)
        assertEquals("Cash £1,000 · outside £42,000", c1.breakdown)
        assertEquals("Partial · 1 account has no balance yet", one.missingLine)
        // Cash alone: no breakdown repeating the total.
        val cash = MoneyWorth.view(listOf(accounts[0].copy(balance = MoneyBalance(100_000, today, typed = true))),
            emptyList(), emptyList(), emptyList(), today)
        assertNull(MoneyTotal.card(cash)!!.breakdown)
    }
}
