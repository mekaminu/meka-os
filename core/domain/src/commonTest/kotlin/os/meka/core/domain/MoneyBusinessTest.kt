package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MoneyBusinessTest {
    private val today = CivilDate.toEpochDay(2026, 10, 17)
    private val accounts = listOf(
        MoneyAccount("a-current", "Current account", "csv", null),
        MoneyAccount("a-shop", "Shop account", "csv", null),
    )

    private fun line(account: String, y: Int, m: Int, d: Int, pence: Long, merchant: String, cat: MoneyCategory = MoneyCategory.OTHER) =
        MoneyBusinessLine(account, CivilDate.toEpochDay(y, m, d), pence, merchant, cat)

    @Test
    fun nothingMarkedShowsHowToStart() {
        val v = MoneyBusiness.view(accounts, listOf(line("a-shop", 2026, 5, 1, 50_000, "stripe")), emptySet(), emptyMap(), 20, today)!!
        assertEquals(MoneyBusiness.INTRO, v.intro)
        assertNull(v.profitLine)
        assertEquals(2, v.accounts.size)
        assertFalse(v.accounts.any { it.on })
        assertNull(MoneyBusiness.view(emptyList(), emptyList(), emptySet(), emptyMap(), 20, today))
    }

    @Test
    fun aBusinessAccountCountsThisTaxYearLessTransfersAndSetsAside() {
        val lines = listOf(
            line("a-shop", 2026, 5, 1, 150_000, "stripe", MoneyCategory.INCOME),
            line("a-shop", 2026, 6, 2, -20_000, "canva", MoneyCategory.SUBSCRIPTIONS),
            line("a-shop", 2026, 6, 3, -30_000, "transfer to current", MoneyCategory.TRANSFERS),
            line("a-shop", 2026, 4, 5, 99_900, "stripe", MoneyCategory.INCOME), // last tax year
            line("a-current", 2026, 7, 1, -5_000, "tesco", MoneyCategory.GROCERIES), // personal
        )
        val v = MoneyBusiness.view(accounts, lines, setOf("a-shop"), emptyMap(), 25, today)!!
        assertNull(v.intro)
        assertEquals("2026–27 so far · since Mon 6 Apr", v.yearLine)
        assertEquals("In £1,500 · 1 payment", v.inLine)
        assertEquals("Out £200 · 1 cost", v.outLine)
        assertEquals("Profit £1,300", v.profitLine)
        assertTrue(v.profitUp)
        assertEquals("At 25%, put aside about £325 · your share, not a tax bill", v.setAsideLine)
        assertTrue(v.chips.single { it.on }.key == "25")
        assertEquals("Subscriptions", v.costs.single().label)
        assertEquals("2025–26 · in £999 · out £0 · profit £999", v.lastYearLine)
        assertTrue(v.allowanceLine!!.startsWith("Over HMRC's £1,000 trading allowance"))
        assertTrue(v.accounts.single { it.id == "a-shop" }.on)
    }

    @Test
    fun aMarkedPayerCountsOnAnyAccountAndCanBeKeptOut() {
        val lines = listOf(
            line("a-current", 2026, 8, 1, 40_000, "etsy", MoneyCategory.INCOME),
            line("a-shop", 2026, 8, 2, -10_000, "amazon", MoneyCategory.SHOPPING),
        )
        val v = MoneyBusiness.view(accounts, lines, setOf("a-shop"), mapOf("etsy" to true, "amazon" to false), 20, today)!!
        assertEquals("Profit £400", v.profitLine)
        assertEquals("Out £0 · 0 costs", v.outLine)
        assertTrue(v.allowanceLine!!.startsWith("Under HMRC's £1,000"))
        assertEquals("Marked as business: Etsy", v.merchantsLine)
        val loss = MoneyBusiness.view(accounts, listOf(line("a-shop", 2026, 8, 2, -10_000, "canva")), setOf("a-shop"), emptyMap(), 20, today)!!
        assertEquals("Loss £100", loss.profitLine)
        assertEquals("Nothing to put aside while there's no profit", loss.setAsideLine)
        assertNull(loss.allowanceLine)
    }

    @Test
    fun selfAssessmentDatesAreTheNextThreeLitWithinAMonth() {
        val d = MoneyBusiness.dates(today)
        assertEquals(listOf(CivilDate.toEpochDay(2027, 1, 31), CivilDate.toEpochDay(2027, 7, 31), CivilDate.toEpochDay(2027, 10, 5)), d.map { it.day })
        assertTrue(d[0].title.startsWith("File your 2025–26 return online"))
        assertTrue(d[1].title.contains("2026–27"))
        assertFalse(d[0].lit)
        val jan = MoneyBusiness.dates(CivilDate.toEpochDay(2027, 1, 10))
        assertTrue(jan[0].lit)
        assertEquals("Sun 31 Jan 2027 · in 21 days", jan[0].line)
        assertEquals(CivilDate.toEpochDay(2027, 1, 31), MoneyBusiness.dates(CivilDate.toEpochDay(2027, 1, 31))[0].day)
    }

    @Test
    fun taxYearAndChoices() {
        assertEquals(2026, MoneyBusiness.taxYearOf(CivilDate.toEpochDay(2026, 4, 6)))
        assertEquals(2025, MoneyBusiness.taxYearOf(CivilDate.toEpochDay(2026, 4, 5)))
        assertEquals(30, MoneyBusiness.parseChoice("30%"))
        assertNull(MoneyBusiness.parseChoice("33"))
        assertEquals(MoneyBusiness.DEFAULT_PCT, MoneyBusiness.setAside(null))
        assertEquals(40, MoneyBusiness.setAside(MoneyBusiness.setAsideFields(40, 1L)))
        assertNotNull(MoneyBusiness.view(accounts, emptyList(), setOf("a-gone"), emptyMap(), 20, today)?.intro)
    }

    /** Week 9 A1: the cost rows add up to "Out … · N costs", the categories past the first four in one row. */
    @Test
    fun theCostRowsAddUpToTheOutLine() {
        val cats = listOf(MoneyCategory.SUBSCRIPTIONS, MoneyCategory.SHOPPING, MoneyCategory.TRAVEL, MoneyCategory.BILLS,
            MoneyCategory.FEES, MoneyCategory.HOME)
        val lines = cats.mapIndexed { i, c -> List(i + 1) { j -> line("a-shop", 2026, 6, 1 + j, -(10_000L - i * 1_000), "m$i", c) } }.flatten()
        val v = MoneyBusiness.view(accounts, lines, setOf("a-shop"), emptyMap(), 20, today)!!
        assertEquals("Out £1,400 · 21 costs", v.outLine)
        assertEquals(5, v.costs.size)
        val rest = v.costs.last()
        assertEquals(MoneyBusiness.REST_KEY, rest.key)
        assertEquals("Everything else", rest.label)
        assertEquals("2 more categories · 3 payments", rest.line)
        fun p(s: String) = MoneyCsv.pence(s.removePrefix("£"))!!
        assertEquals(140_000L, v.costs.sumOf { p(it.amount) })
        assertEquals(21, v.costs.sumOf { it.line.substringAfterLast("· ").substringBefore(" payment").substringBefore(" payments").toInt() })
        // One category past four keeps its own name: no "Everything else" for a single row.
        val five = MoneyBusiness.view(accounts, lines.filter { it.category != MoneyCategory.HOME }, setOf("a-shop"), emptyMap(), 20, today)!!
        assertEquals(5, five.costs.size)
        assertTrue(five.costs.none { it.key == MoneyBusiness.REST_KEY })
    }

    /** Week 9 A1: his pay into a marked account isn't side hustle income, unless he marks that payer Business. */
    @Test
    fun payIntoAMarkedAccountIsNotSideHustleIncome() {
        val lines = listOf(
            MoneyBusinessLine("a-current", CivilDate.toEpochDay(2026, 9, 25), 250_000, "oakfield ltd", MoneyCategory.INCOME, "OAKFIELD LTD SALARY"),
            MoneyBusinessLine("a-current", CivilDate.toEpochDay(2026, 9, 28), 12_000, "etsy", MoneyCategory.INCOME, "ETSY PAYOUT"),
            MoneyBusinessLine("a-current", CivilDate.toEpochDay(2026, 9, 29), -2_000, "canva", MoneyCategory.SUBSCRIPTIONS, "CANVA"),
        )
        val v = MoneyBusiness.view(accounts, lines, setOf("a-current"), emptyMap(), 20, today)!!
        assertEquals("In £120 · 1 payment", v.inLine)
        assertEquals("Profit £100", v.profitLine)
        assertTrue(v.allowanceLine!!.startsWith("Under HMRC's £1,000"))
        assertEquals(MoneyBusiness.PAY_KEPT_OUT, v.payLine)
        assertFalse(MoneyBusiness.counts(lines[0], setOf("a-current"), emptyMap()))
        // His own mark wins: marked Business, it counts and the line goes.
        val marked = MoneyBusiness.view(accounts, lines, setOf("a-current"), mapOf("oakfield ltd" to true), 20, today)!!
        assertEquals("In £2,620 · 2 payments", marked.inLine)
        assertNull(marked.payLine)
        // A dedicated account with no pay on it says nothing; money out reading "salary" (paying someone) still counts.
        val shop = MoneyBusiness.view(accounts, listOf(
            MoneyBusinessLine("a-shop", CivilDate.toEpochDay(2026, 9, 1), -30_000, "jo", MoneyCategory.OTHER, "JO SMITH SALARY"),
        ), setOf("a-shop"), emptyMap(), 20, today)!!
        assertNull(shop.payLine)
        assertEquals("Out £300 · 1 cost", shop.outLine)
    }

    /** Week 9 A12 (g04 14): the sheet's help is one short foot line; the sentences are behind its ⓘ, within the page limit. */
    @Test
    fun theSheetsHelpIsAShortFootWithItsSentencesBehindTheInfo() {
        val empty = MoneyBusiness.view(accounts, emptyList(), emptySet(), emptyMap(), 20, today)!!
        assertEquals(MoneyBusiness.FOOT, empty.foot)
        assertEquals(listOf(MoneyBusiness.INFO_LEAD), empty.info)
        val v = MoneyBusiness.view(accounts, listOf(line("a-shop", 2026, 5, 1, 50_000, "stripe", MoneyCategory.INCOME)), setOf("a-shop"), emptyMap(), 20, today)!!
        assertTrue(v.foot.split(" ").size <= 7, "the foot is a sentence again: ${v.foot}")
        assertTrue(v.export!!.line.split(" ").size <= 12, "the export's line is a paragraph again: ${v.export!!.line}")
        assertEquals(listOf(MoneyBusiness.INFO_LEAD, MoneyBusinessExport.INFO), v.info)
        val withMail = MoneyBusiness.info(export = true, mail = true)
        assertEquals(MoneyBusinessMail.FOOT, withMail.last())
        val words = withMail.sumOf { it.split(" ").size }
        assertTrue(words <= LifePageRules.INFO_MAX_WORDS, "the ⓘ runs to $words words")
    }

    /**
     * Found and fixing week 10, A1 (g05 2): with his whole Current account marked, its groceries and bills read as a side
     * hustle loss. On a marked account his pay goes into, everyday costs count only when he marks the payer Business.
     */
    @Test
    fun everydayCostsOnAMarkedAccountHisPayGoesIntoAreNotSideHustleCosts() {
        fun d(m: Int, day: Int) = CivilDate.toEpochDay(2026, m, day)
        val lines = listOf(
            MoneyBusinessLine("a-current", d(9, 25), 250_000, "oakfield ltd", MoneyCategory.INCOME, "OAKFIELD LTD SALARY"),
            MoneyBusinessLine("a-current", d(9, 28), 12_000, "etsy", MoneyCategory.INCOME, "ETSY PAYOUT"),
            MoneyBusinessLine("a-current", d(9, 29), -2_000, "canva", MoneyCategory.SUBSCRIPTIONS, "CANVA"),
            MoneyBusinessLine("a-current", d(10, 2), -8_635, "tesco", MoneyCategory.GROCERIES, "TESCO STORES"),
            MoneyBusinessLine("a-current", d(10, 3), -42_600, "council", MoneyCategory.BILLS, "COUNCIL TAX"),
            MoneyBusinessLine("a-current", d(10, 4), -1_500, "postoffice", MoneyCategory.OTHER, "POST OFFICE"),
        )
        val v = MoneyBusiness.view(accounts, lines, setOf("a-current"), emptyMap(), 20, today)!!
        assertEquals("Out £35 · 2 costs", v.outLine)
        assertEquals("Profit £85", v.profitLine)
        assertEquals(listOf("subscriptions", "other"), v.costs.map { it.key })
        assertEquals(MoneyBusiness.PAY_AND_COSTS_KEPT_OUT, v.payLine)
        assertEquals(setOf("a-current"), MoneyBusiness.payAccounts(lines))
        assertFalse(MoneyBusiness.counts(lines[3], setOf("a-current"), emptyMap(), setOf("a-current")))
        // His own mark wins: a shop marked Business counts on any account.
        val marked = MoneyBusiness.view(accounts, lines, setOf("a-current"), mapOf("tesco" to true), 20, today)!!
        assertEquals("Out £121.35 · 3 costs", marked.outLine)
        // Only pay kept out (no everyday costs on it): the shorter line.
        val noCosts = MoneyBusiness.view(accounts, lines.take(3), setOf("a-current"), emptyMap(), 20, today)!!
        assertEquals(MoneyBusiness.PAY_KEPT_OUT, noCosts.payLine)
        // A side hustle account with no pay on it still counts everything, groceries included.
        val shop = MoneyBusiness.view(accounts, listOf(
            MoneyBusinessLine("a-shop", d(9, 1), 50_000, "stripe", MoneyCategory.INCOME, "STRIPE PAYOUT"),
            MoneyBusinessLine("a-shop", d(9, 2), -3_000, "tesco", MoneyCategory.GROCERIES, "TESCO"),
        ), setOf("a-shop"), emptyMap(), 20, today)!!
        assertEquals("Out £30 · 1 cost", shop.outLine)
        assertNull(shop.payLine)
    }
}
