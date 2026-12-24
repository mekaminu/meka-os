package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: Kids keeps its help behind the ⓘ and one gold thing on the page and in each sheet. */
class KidsGoldTest {
    private fun fee(id: String, due: Boolean, day: Long) = KidFeeRow(id, id, "£35", due, day, id)
    private val owed = KidMoney(true, "£5", emptyList(), null, null, "Paid £5", 500, lit = true)

    private fun kid(due: Boolean = false, fees: List<KidFeeRow> = emptyList(), money: KidMoney = KidMoney.NONE) =
        KidCard("Alex", "", emptyList(), "Shoes 13", "", due, "", fees, KidsRules.ALL_FIT, money)

    /** How many of a child's card's buttons are gold. */
    private fun gold(k: KidCard): Int =
        listOf(KidsGold.fitIsGold(k), KidsGold.payIsGold(k, moneySheet = false)).count { it } + k.fees.count { KidsGold.feePaidIsGold(k, it.id) }

    @Test
    fun aChildsCardLeadsWithWhatWaits() {
        val fees = listOf(fee("later", true, 12), fee("soon", true, 10), fee("not", false, 5))
        assertEquals(KidsGold.FIT, KidsGold.lead(kid(due = true, fees = fees, money = owed)))
        assertTrue(KidsGold.feePaidIsGold(kid(fees = fees, money = owed), "soon"))
        assertEquals(KidsGold.PAY, KidsGold.lead(kid(fees = listOf(fee("not", false, 5)), money = owed)))
        listOf(kid(due = true, fees = fees, money = owed), kid(fees = fees, money = owed), kid(money = owed)).forEach { assertEquals(1, gold(it)) }
    }

    @Test
    fun nothingWaitingIsAllInk() {
        // Before Sunday the pocket money isn't waiting yet; on its own sheet Paid is still the one thing to tap.
        val early = kid(fees = listOf(fee("not", false, 5)), money = owed.copy(lit = false))
        assertNull(KidsGold.lead(early))
        assertEquals(0, gold(early))
        assertTrue(KidsGold.payIsGold(early, moneySheet = true))
        assertFalse(KidsGold.payIsGold(kid(money = owed.copy(payLabel = null)), moneySheet = true))
    }

    @Test
    fun onlyAddIsGoldOnThePage() {
        assertTrue(KidsGold.ADD_IS_GOLD && KidsGold.FEE_SHEET_PAID_IS_GOLD)
        assertFalse(KidsGold.CLOSE_IS_GOLD || KidsGold.CHOICE_IS_GOLD || KidsGold.WARNING_IS_GOLD || KidsGold.UNDO_IS_GOLD || KidsGold.DOT_IS_GOLD)
    }

    @Test
    fun theInfoHoldsWhatTheFeetSaid() {
        listOf("three months", "counts as checking", "Lists → Renewals", "3 days before", "never pays a fee or moves money")
            .forEach { assertTrue(it in KidsPageRules.INFO, "the ⓘ doesn't say \"$it\"") }
        assertEquals(emptyList(), ScreenSenseRules.problems(listOf(KidsPageRules.INFO)))
    }

    /** Week 9, A12 (g19 10): the ⓘ ran to 12 lines; it is two short paragraphs within the help's limit. */
    @Test
    fun theInfoIsAFewLines() {
        val words = LifePageRules.words(KidsPageRules.INFO)
        assertTrue(words <= LifePageRules.INFO_MAX_WORDS, "$words: ${KidsPageRules.INFO}")
        assertEquals(2, KidsPageRules.INFO.split(LifePageRules.PARAGRAPH).size)
    }
}
