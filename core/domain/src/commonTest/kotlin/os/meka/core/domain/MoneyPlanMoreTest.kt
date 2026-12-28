package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Plan's lower half, slice 1: Goals' start tiles and the forecast as tiles and bars. Invented statements only. */
class MoneyPlanMoreTest {
    private val oct16 = CivilDate.toEpochDay(2026, 10, 16)
    private fun d(m: Int, day: Int) = CivilDate.toEpochDay(2026, m, day)
    private fun line(day: Long, pence: Long, merchant: String, c: MoneyCategory) = MoneyLine(day, pence, merchant, c)

    /** Jul–Sep: £2,500 in, £2,060 out a month (as MoneyForecastTest), so £440 left over. */
    private fun months(vararg ms: Int) = ms.flatMap { m ->
        listOf(
            line(d(m, 1), 250_000, "SALARY OAKFIELD", MoneyCategory.INCOME),
            line(d(m, 2), -160_000, "RENT", MoneyCategory.BILLS),
            line(d(m, 10), -30_000, "NANDOS", MoneyCategory.EATING_OUT),
            line(d(m, 12), -15_000, "TESCO STORES", MoneyCategory.GROCERIES),
            line(d(m, 28), -1_000, "COSTA COFFEE", MoneyCategory.COFFEE),
        )
    }

    @Test
    fun tilesBarsAndHorizons() {
        val f = MoneyForecast.view(months(7, 8, 9), oct16)!!
        val t = MoneyPlanMore.forecast(f, 12, 0)!!
        assertEquals(listOf("£2,500", "£2,060", "£440"), t.tiles.map { it.value })
        assertTrue(t.tiles[2].lit)
        assertEquals(12, t.bars.size)
        assertEquals("Nov", t.bars.first().month)
        assertEquals("Oct", t.bars.last().month)
        assertEquals(listOf(5, 11), t.bars.withIndex().filter { it.value.key }.map { it.index })
        assertEquals("+£2.6k", t.bars[5].tag)
        assertEquals("+£5.3k", t.bars[11].tag)
        assertEquals(1f, t.bars[11].share)
        assertEquals(listOf("LEFT BY APR 2027", "LEFT BY OCT 2027"), t.by.map { it.label })
        assertTrue(t.by.first().spoken.startsWith("Left over by Apr 2027, "), t.by.first().spoken)
        assertEquals(listOf("+£2,640", "+£5,280"), t.by.map { it.value })
        assertEquals(MoneyPlanMore.CUT_NONE, t.cutLabel)
        assertEquals(MoneyPlanMore.CUT_HINT, t.cutNote)
        // Six months: six bars, the tallest the 6th.
        val six = MoneyPlanMore.forecast(f, 6, 0)!!
        assertEquals(6, six.bars.size)
        assertEquals(1f, six.bars.last().share)
    }

    @Test
    fun twelveMonthNamesNeverTouch() {
        // Walk-through A32: twelve names side by side ran into each other on the cover screen ("Apr" into "May").
        val f = MoneyForecast.view(months(7, 8, 9), oct16)!!
        val t = MoneyPlanMore.forecast(f, 12, 0)!!
        assertEquals(listOf("Dec", "Feb", "Apr", "Jun", "Aug", "Oct"), t.bars.filter { it.labelled }.map { it.month })
        assertTrue(t.bars.filter { it.key }.all { it.labelled }, "the 6th and 12th keep their names")
        assertTrue(t.bars.zipWithNext().none { (a, b) -> a.labelled && b.labelled }, "two names side by side")
        // Six months have room for every name.
        assertTrue(MoneyPlanMore.forecast(f, 6, 0)!!.bars.all { it.labelled })
    }

    @Test
    fun theSliderAndWhatIfsMoveEverything() {
        val f = MoneyForecast.view(months(7, 8, 9), oct16, MoneyWhatIf(extraPence = 10_000))!!
        val t = MoneyPlanMore.forecast(f, 12, 160)!!
        // £160 snaps to £150; £440 + £100 extra + £150 = £690 a month.
        assertEquals(15_000L, t.cutPence)
        assertEquals("£690", t.tiles[2].value)
        assertEquals("+£8,280", t.by[1].value)
        assertEquals("£150 a month", t.cutLabel)
        assertEquals("That adds £1,800 by Oct 2027", t.cutNote)
        assertEquals(60_000L, MoneyPlanMore.cutPence(9_999))
    }

    @Test
    fun moreOutThanInWearsTheAlarm() {
        val lines = months(8, 9) + listOf(line(d(8, 15), -80_000, "CURRYS", MoneyCategory.SHOPPING), line(d(9, 15), -80_000, "CURRYS", MoneyCategory.SHOPPING))
        val t = MoneyPlanMore.forecast(MoneyForecast.view(lines, oct16)!!, 12, 0)!!
        assertEquals("−£360", t.tiles[2].value)
        assertTrue(t.tiles[2].alarm)
        assertFalse(t.tiles[2].lit)
        assertTrue(t.bars.all { it.below })
        assertEquals("−£2,160", t.by[0].value)
    }

    @Test
    fun notReadyOrNoPayKeepsTheSentences() {
        assertNull(MoneyPlanMore.forecast(MoneyForecast.view(months(9), oct16)!!, 12, 0))
        val noPay = months(7, 8, 9).filter { it.category != MoneyCategory.INCOME }
        assertNull(MoneyPlanMore.forecast(MoneyForecast.view(noPay, oct16)!!, 12, 0))
    }

    @Test
    fun shortTags() {
        assertEquals("+£950", MoneyPlanMore.short(95_000))
        assertEquals("+£6.3k", MoneyPlanMore.short(630_000))
        assertEquals("+£12k", MoneyPlanMore.short(1_200_000))
        assertEquals("−£1.2k", MoneyPlanMore.short(-120_000))
        assertEquals("+£125k", MoneyPlanMore.short(12_500_000))
    }

    @Test
    fun goalStartTiles() {
        val none = MoneyGoalsView(MoneyGoals.HEAD, emptyList(), MoneyGoals.EMPTY, MoneyGoals.FOOT)
        val e = MoneyPlanMore.goalsEmpty(none, hasSave = true, hasClear = true)!!
        assertEquals(listOf("Save each month", "Clear my cards", "Add a £ goal"), e.tiles.map { it.name })
        assertEquals(listOf("Add a £ goal"), MoneyPlanMore.goalsEmpty(none, hasSave = false, hasClear = false)!!.tiles.map { it.name })
        // Week 10 A7 (g06 5): drawn, the £ is held to its word and "a" to both, so the tile reads "Add / a £ goal".
        val nb = LifeTileRules.GLUE[0]
        assertEquals("Add a$nb£${nb}goal", e.tiles.last().shown)
        assertEquals("Clear my${nb}cards", e.tiles[1].shown)
        val one = none.copy(rows = listOf(MoneyGoalRow("g", "Holiday", "£0 of £600", 0, null, emptyList(), "Holiday")))
        assertNull(MoneyPlanMore.goalsEmpty(one, true, true))
        assertNull(MoneyPlanMore.goalsEmpty(null, true, true))
    }

    @Test
    fun aNewGoal() {
        assertEquals(MoneyPlanMore.NewGoal("Holiday", "£2,000"), MoneyPlanMore.newGoal("  Holiday ", "£2,000").getOrNull())
        assertEquals("£1,500", MoneyPlanMore.newGoal("Car", "1.5k").getOrNull()?.target)
        assertEquals(MoneyPlanMore.ADD_BAD_AMOUNT, MoneyPlanMore.newGoal("Car", "lots").exceptionOrNull()?.message)
        assertEquals(MoneyPlanMore.ADD_BAD_AMOUNT, MoneyPlanMore.newGoal("Car", "0").exceptionOrNull()?.message)
        assertEquals(MoneyPlanMore.ADD_NO_NAME, MoneyPlanMore.newGoal(" ", "£200").exceptionOrNull()?.message)
        assertEquals("Holiday · £2,000 added to Goals", MoneyPlanMore.addedSaid(MoneyPlanMore.NewGoal("Holiday", "£2,000")))
    }

    // ---- Slice 2 ----

    private val sat17 = CivilDate.toEpochDay(2026, 10, 17)
    private fun cl(m: Int, day: Int, pence: Long, c: MoneyCategory) = MoneyChallengeLine(d(m, day), pence, c)

    @Test
    fun noSpendWeekDotsAndFunMoneyPot() {
        val lines = listOf(
            cl(10, 1, -500, MoneyCategory.COFFEE),
            cl(10, 12, -1_000, MoneyCategory.TAKEAWAY), // Monday: spent
            cl(10, 14, -3_500, MoneyCategory.EATING_OUT), // Wednesday: spent
            cl(10, 15, -100, MoneyCategory.SUBSCRIPTIONS), // Thursday: a subscription doesn't count
        )
        val v = MoneyChallenges.view(lines, MoneyChallengeSetting(noSpend = true, funPence = 6_000), sat17)!!
        // Statements reach Thu 15th, so Fri–Sun aren't counted yet.
        assertEquals(listOf(0, 1, 0, 1, 2, 2, 2), v.noSpend!!.week)
        val t = MoneyPlanMore.challengeTiles(v)
        assertTrue(t.noSpend.on)
        assertEquals("2", t.noSpend.count)
        assertEquals(MoneyPlanMore.STOP_COUNTING, t.noSpend.button)
        assertEquals("Tuesday, no spending", t.noSpend.dotAt(1).spoken)
        // Fun money: £45 spent of £60 this week → £15 left, a quarter of the pot.
        assertTrue(t.funMoney.hasPot)
        assertEquals("£15", t.funMoney.value)
        // Week 10 A1 (g06 4): the line under it says that's what's left, so a full bar doesn't read as spent.
        assertEquals("left of £60", t.funMoney.of)
        assertEquals(0.25f, t.funMoney.share)
        assertEquals(listOf(false, true, false), t.funMoney.chips.map { it.chosen })
        assertEquals(MoneyPlanMore.CAP_ROW, t.capRow)
        // Week 10 A7 (g06 5): short enough for one line on the cover; a screen reader still hears the month.
        assertTrue(MoneyPlanMore.CAP_ROW.length <= 16 && MoneyPlanMore.FUN_PICK.length <= 16)
        assertTrue("for the month" in MoneyPlanMore.CAP_ROW_SPOKEN)
        // Over the pot.
        val over = MoneyPlanMore.challengeTiles(MoneyChallenges.view(lines, MoneyChallengeSetting(funPence = 4_000), sat17)!!)
        assertEquals("£5 over", over.funMoney.value)
        assertEquals("over £40 this week", over.funMoney.of)
        assertTrue(over.funMoney.over)
        assertEquals(0f, over.funMoney.share)
        assertEquals(MoneyPlanMore.START_COUNTING, over.noSpend.button)
        assertTrue(over.noSpend.dots.all { it.state == MoneyNoSpendView.WEEK_NOT_YET })
        // Nothing set: Not set, the chips to pick one.
        val none = MoneyPlanMore.challengeTiles(MoneyChallenges.view(lines, MoneyChallengeSetting(), sat17)!!)
        assertFalse(none.funMoney.hasPot)
        assertEquals(MoneyPlanMore.FUN_NOT_SET, none.funMoney.value)
        assertEquals("0", none.noSpend.count)
    }

    private val names = mapOf("a-card" to "Credit card", "a-travel" to "Travel card")
    private fun tl(acc: String, m: Int, day: Int, pence: Long, text: String, c: MoneyCategory) = MoneyTravelLine(acc, d(m, day), pence, text, c)
    private val trip = listOf(
        tl("a-card", 7, 20, -10_000, "RESTAURANTE SOL EUR 116.20", MoneyCategory.EATING_OUT),
        tl("a-card", 7, 20, -299, "NON-STERLING TRANSACTION FEE", MoneyCategory.FEES),
        tl("a-card", 7, 21, -5_000, "MERCADO 58.10 EUR", MoneyCategory.GROCERIES),
        tl("a-card", 7, 22, -150, "Non-sterling transaction fee", MoneyCategory.FEES),
        tl("a-travel", 7, 22, -4_000, "TAPAS BAR €46.50", MoneyCategory.EATING_OUT),
    )

    /** Walk-through 2026-11-22 A13 (g1b 8): a fee row names the payee, never the payment's category ("Other"). */
    @Test
    fun aFeeRowNamesWhoWasPaidAbroad() {
        assertEquals("Restaurante Sol", MoneyTravel.payee("RESTAURANTE SOL EUR 46.20"))
        assertEquals("Mercado Central", MoneyTravel.payee("MERCADO CENTRAL 23.10 EUR"))
        assertEquals("Tapas Bar", MoneyTravel.payee("TAPAS BAR €46.50"))
        assertEquals("Cafe Roma", MoneyTravel.payee("CARD PAYMENT TO CAFE ROMA USD 12,50"))
        val other = listOf(
            tl("a-card", 10, 19, -4_000, "RESTAURANTE SOL EUR 46.20", MoneyCategory.OTHER),
            tl("a-card", 10, 19, -120, "NON-STERLING TRANSACTION FEE", MoneyCategory.FEES),
        )
        val t = MoneyPlanMore.abroadTiles(MoneyTravel.view(other, names, d(10, 21))!!)!!
        assertEquals("Restaurante Sol · Mon 19 Oct", t.paymentAt(0).what)
    }

    @Test
    fun payingAbroadAsAFeesTileBarsAndThePaymentsBehindIt() {
        val tv = MoneyTravel.view(trip, names, sat17)!!
        assertEquals(449L, tv.feesPence)
        // Newest fee first, each with the payment it came with.
        assertEquals(listOf("Mercado" to 150L, "Restaurante Sol" to 299L), tv.fees.map { it.what to it.pence })
        val t = MoneyPlanMore.abroadTiles(tv)!!
        assertEquals(MoneyPlanMore.ABROAD_HEAD, t.head)
        assertEquals("£4.49", t.fees)
        assertTrue(t.lit)
        assertEquals("Could be £0 paying with Travel card, as it charged no fees abroad", t.line)
        assertEquals(listOf("Travel card", "Credit card"), t.bars.map { it.name })
        assertEquals(MoneyPlanMore.NO_FEES, t.barAt(0).amount)
        assertTrue(t.barAt(0).good)
        assertEquals("£4.49", t.barAt(1).amount)
        assertEquals(1f, t.barAt(1).share)
        assertEquals("about 3% of £150 · 2 payments abroad", t.barAt(1).sub)
        assertEquals("1 payment abroad · £40", t.barAt(0).sub)
        assertEquals("Mercado · Wed 22 Jul", t.paymentAt(0).what)
        assertEquals("£1.50 fee", t.paymentAt(0).fee)
        assertNull(t.more)
        // No fees at all.
        val clean = MoneyPlanMore.abroadTiles(MoneyTravel.view(trip.filter { it.account == "a-travel" }, names, sat17)!!)!!
        assertEquals("£0", clean.fees)
        assertFalse(clean.lit)
        assertTrue(clean.payments.isEmpty())
    }

    @Test
    fun aCountedPlanLowersTheBarsAndTheByTiles() {
        val nov = 2026 * 12 + 10
        val f = MoneyForecast.view(months(7, 8, 9), oct16, planned = listOf(MoneyPlanned("Holiday", mapOf(nov + 2 to 300_000L))))!!
        val t = MoneyPlanMore.forecast(f, 12, 0)!!
        // £440 a month; £3,000 in January: by Apr £2,640 − £3,000 = −£360, by Oct +£2,280.
        assertEquals(listOf("−£360", "+£2,280"), t.by.map { it.value })
        assertTrue(t.by[0].alarm)
        assertFalse(t.by[1].alarm)
        // January's £3,000 is gone by the bar after it (Feb): below the line; December's bar isn't.
        assertTrue(t.bars[3].below)
        assertFalse(t.bars[2].below)
        // The tiles of the average month don't move.
        assertEquals(listOf("£2,500", "£2,060", "£440"), t.tiles.map { it.value })
    }
}
