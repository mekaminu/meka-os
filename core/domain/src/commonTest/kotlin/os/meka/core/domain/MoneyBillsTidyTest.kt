package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Money review (Meka 2026-10-26 22:12), Bills: no form sits open on the page. A card is one row ("Add its due day"
 * until its due day is in) and Until payday is one line, each opening a sheet. Invented cards and amounts (rule 13).
 */
class MoneyBillsTidyTest {
    private val today = CivilDate.toEpochDay(2026, 10, 27)

    private fun row(card: MoneyCard) = MoneyCards.row(card, today, emptyList())

    @Test
    fun aCardWithNothingTypedSaysDueQuestionMarkTapToAdd() {
        val b = MoneyCards.brief(row(MoneyCard("c1", "Platinum Card", MoneyCards.CREDIT)))
        assertEquals("Platinum Card", b.name)
        assertEquals(MoneyCards.ADD_DETAILS, b.line)
        assertNull(b.amount)
        assertFalse(b.lit)
        assertTrue(b.spoken.endsWith("opens its details"))
    }

    @Test
    fun aCardDueSoonWithItsStatementShowsTheDueLineLitAndTheStatementOnTheRight() {
        val b = MoneyCards.brief(row(MoneyCard("c1", "Platinum Card", MoneyCards.CREDIT, statementPence = 64_000, dueDayOfMonth = 29)))
        assertEquals("Due Thu 29 Oct · in 2 days", b.line)
        assertTrue(b.lit)
        assertEquals("−£640", b.amount)
        assertTrue(b.owes)
        assertEquals("Platinum Card, Due Thu 29 Oct · in 2 days, owes £640, opens its details", b.spoken)
    }

    @Test
    fun aDueDayWithoutAStatementAsksForTheStatement() {
        val b = MoneyCards.brief(row(MoneyCard("c1", "Gold Card", MoneyCards.CHARGE, dueDayOfMonth = 15)))
        assertEquals("Due Sun 15 Nov · in 19 days · ${MoneyCards.ADD_STATEMENT}", b.line)
        assertFalse(b.lit)
    }

    @Test
    fun aPaidCardSaysPaidUntilTheNextOneIsDue() {
        val due = CivilDate.toEpochDay(2026, 10, 29)
        val r = row(MoneyCard("c1", "Platinum Card", MoneyCards.CREDIT, statementPence = 0, dueDayOfMonth = 29, paidFor = due))
        assertEquals("Paid for Thu 29 Oct", MoneyCards.brief(r).line)
    }

    @Test
    fun theBriefsKeepTheViewsOrder() {
        val cv = MoneyCards.view(
            listOf(MoneyCard("late", "Late Card", MoneyCards.CREDIT, dueDayOfMonth = 20), MoneyCard("soon", "Soon Card", MoneyCards.CREDIT, dueDayOfMonth = 28)),
            emptyList(), emptyList(), today,
        )
        assertEquals(listOf("soon", "late"), MoneyCards.briefs(cv).map { it.id })
    }

    /**
     * Walk-through 2026-12-20 A1 (g03 4, g04 13): Bills said "£4,200" white while Accounts said "−£4,200" in the owed ink,
     * and a card with only its balance known showed nothing on Bills. Bills now shows what Accounts shows: the statement,
     * else the balance as owed, signed, with [MoneyCardBrief.owes] for the ink.
     */
    @Test
    fun billsShowsWhatACardOwesAsAccountsDoes() {
        val accounts = listOf(
            MoneyAccount("typed", "Platinum Card", "csv", null, balance = MoneyBalance(-420_000, today, typed = true)),
            MoneyAccount("feed", "Rewards Card", MoneyBank.SOURCE, null, balance = MoneyBalance(-180_000, today, typed = false)),
            MoneyAccount("credit", "Spare Card", MoneyBank.SOURCE, null, balance = MoneyBalance(300_000, today, typed = false)),
            MoneyAccount("none", "New Card", "csv", null),
        )
        val cards = listOf(
            MoneyCard("typed", "Platinum Card", MoneyCards.CREDIT, statementPence = 420_000, dueDayOfMonth = 29),
            MoneyCard("feed", "Rewards Card", MoneyCards.CREDIT, dueDayOfMonth = 5),
            MoneyCard("credit", "Spare Card", MoneyCards.CREDIT, dueDayOfMonth = 10),
            MoneyCard("none", "New Card", MoneyCards.CREDIT),
        )
        val b = MoneyCards.briefs(MoneyCards.view(cards, accounts, emptyList(), today)).associateBy { it.id }
        assertEquals("−£4,200", b.getValue("typed").amount)
        assertTrue(b.getValue("typed").owes)
        // No statement typed: the feed balance's owed, as net worth and Accounts count it.
        assertEquals("−£1,800", b.getValue("feed").amount)
        assertTrue(b.getValue("feed").owes)
        assertTrue(b.getValue("feed").spoken.contains("owes £1,800"))
        // Available credit on a feed card is nothing owed, in the plain ink.
        assertEquals("£0", b.getValue("credit").amount)
        assertFalse(b.getValue("credit").owes)
        assertTrue(b.getValue("credit").spoken.contains("nothing owed"))
        assertNull(b.getValue("none").amount)

        // Accounts' figure for each is the same text.
        val worth = MoneyWorth.view(accounts, cards, emptyList(), emptyList(), today)
        for (id in listOf("typed", "feed", "credit")) assertEquals(worth.rows.first { it.id == id }.amount, b.getValue(id).amount, id)
    }

    private fun payday(payLine: String? = "Payday Fri 30 Oct · in 3 days", safe: String? = null, safeLit: Boolean = false, account: String? = "a1", known: Boolean = false) =
        MoneyPaydayView(
            MoneyPayday.HEAD, notReady = if (payLine == null) MoneyPayday.NOT_READY else null, payLine = payLine, fromLine = null,
            sinceLine = "£212 spent since payday", goingOut = null, rows = emptyList(), more = 0, account = account, accountName = "Current",
            balanceLine = null, balanceKnown = known, safe = safe, safeLit = safeLit, foot = MoneyPayday.FOOT,
        )

    @Test
    fun untilPaydayIsOneLineThatAsksForTheBalanceOrSaysWhatIsSafe() {
        assertEquals(MoneyPaydayBrief("Payday Fri 30 Oct · in 3 days", MoneyPayday.ADD_BALANCE, false,
            "Payday Fri 30 Oct · in 3 days, ${MoneyPayday.ADD_BALANCE}, opens Until payday"), MoneyPayday.brief(payday()))
        val safe = MoneyPayday.brief(payday(safe = "Safe to spend until payday · about £86", safeLit = true, known = true))
        assertEquals("Safe to spend until payday · about £86", safe.line)
        assertTrue(safe.lit)
        val none = MoneyPayday.brief(payday(payLine = null, account = null))
        assertEquals(MoneyPayday.NOT_FOUND, none.title)
        assertEquals(MoneyPayday.HOW_FOUND, none.line)
        assertFalse(none.lit)
    }
}
