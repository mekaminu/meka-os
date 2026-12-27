package os.meka.android.screens

import os.meka.core.domain.CivilDate
import os.meka.core.domain.GoalHorizon
import os.meka.core.domain.MoneyCards
import os.meka.core.facade.MekaCore

/**
 * The Money shots' one full month (two accounts, August to October, groceries, eating out, transport, bills, salary, a
 * pension counted in net worth), shared so shots read side by side agree. Walk-through 2026-11-08 A32: Spending's
 * "1 payment without a category" (MoneyScreensTest's month) sat beside the sorter's "SORT YOUR PAYMENTS · 2 LEFT"
 * (MoneySorterScreensTest's own statement); both now open on this month, which has two payees without a category
 * (Hillside Crafts twice, The Garden Shop once): "3 payments without a category" and "2 LEFT". Walk-through 2026-11-15 A13:
 * Accounts' own shots imported shorter statements of their own, so "2026 SO FAR" read three ways (£578.16, £425.17 and
 * £1,050.95 spent) and the card was "Credit card" on one Accounts shot and "Platinum card" on the rest and on Bills and
 * Plan; Accounts' shots open on this month too, and its card is the Platinum Card, marked a card. Walk-through 2026-11-15
 * A13 (g1a 10): Plan's Clear my cards listed a "Rewards card" that no Accounts or Bills shot had; the Rewards Card is now
 * this month's second card everywhere, its statement only a repayment (a transfer, so no spending or income moves).
 * Found and fixing week 5, A5 (g1a 2): the Holiday goal's sheet followed a "Savings" account that only its own shot
 * imported, while every Accounts shot listed three accounts; Savings is now this month's fourth account everywhere, fed by
 * two £200 moves from the current account (transfers on both sides, so no spending or income moves).
 * Invented data (rule 13).
 */
internal object MoneyShotMonth {
    // Walk-through 2026-11-08 A8: three months of the council tax and Streamly, so they're found as regular bills and
    // Spending's "Bills to come" and the Bills tab show the same council tax due 1 Nov (it was £0 and no card).
    const val CURRENT = "Date,Description,Amount\n" +
        "01/08/2026,OAKFIELD COUNCIL TAX,-142.00\n" +
        "03/08/2026,CAFFE NERO,-3.40\n" +
        "05/08/2026,SALARY OAKFIELD LTD,2500.00\n" +
        "05/08/2026,TESCO STORES 2041,-61.30\n" +
        "07/08/2026,WATERSTONES,-16.99\n" +
        "09/08/2026,ARGOS LTD,-27.99\n" +
        "10/08/2026,UBER TRIP,-14.80\n" +
        "12/08/2026,COSTA COFFEE,-3.20\n" +
        "14/08/2026,DOMINOS PIZZA,-21.50\n" +
        "15/08/2026,STREAMLY.COM,-10.99\n" +
        "16/08/2026,JUST EAT,-19.40\n" +
        "19/08/2026,TESCO STORES 2041,-57.80\n" +
        "21/08/2026,VUE CINEMA,-24.60\n" +
        "22/08/2026,TRAINLINE,-36.40\n" +
        "24/08/2026,SUPERDRUG,-9.80\n" +
        "26/08/2026,WHSMITH,-14.50\n" +
        "27/08/2026,BOOTS 1043,-14.60\n" +
        "29/08/2026,RINGGO PARKING,-12.40\n" +
        "01/09/2026,OAKFIELD COUNCIL TAX,-142.00\n" +
        "04/09/2026,TESCO STORES 2041,-62.40\n" +
        "05/09/2026,SALARY OAKFIELD LTD,2500.00\n" +
        "06/09/2026,GAIL'S BAKERY,-4.10\n" +
        "08/09/2026,AMAZON MARKETPLACE,-34.50\n" +
        "10/09/2026,THE WORKS,-15.40\n" +
        "11/09/2026,TESCO STORES 2041,-58.10\n" +
        "13/09/2026,DELIVEROO,-23.10\n" +
        "14/09/2026,BOLT RIDE,-16.20\n" +
        "15/09/2026,STREAMLY.COM,-10.99\n" +
        "17/09/2026,UBER EATS,-22.30\n" +
        "18/09/2026,TFL TRAVEL CH,-38.50\n" +
        "19/09/2026,EVERYMAN CINEMA,-21.90\n" +
        "20/09/2026,ODEON CINEMAS,-16.80\n" +
        "22/09/2026,SPECSAVERS,-9.50\n" +
        "23/09/2026,BOOTS 1043,-11.25\n" +
        "25/09/2026,COSTA COFFEE,-3.20\n" +
        "27/09/2026,ETSY.COM,-19.60\n" +
        "29/09/2026,PAYBYPHONE PARKING,-11.90\n" +
        "01/10/2026,OAKFIELD COUNCIL TAX,-142.00\n" +
        "01/10/2026,TRANSFER TO SAVINGS,-200.00\n" +
        "02/10/2026,TESCO STORES 2041,-71.25\n" +
        "03/10/2026,COSTA COFFEE,-3.20\n" +
        "05/10/2026,SALARY OAKFIELD LTD,2500.00\n" +
        "07/10/2026,PRET A MANGER,-6.85\n" +
        "08/10/2026,HILLSIDE CRAFTS,-12.60\n" +
        "09/10/2026,TESCO STORES 2041,-64.90\n" +
        "12/10/2026,TFL TRAVEL CH,-41.20\n" +
        "12/10/2026,TRANSFER TO SAVINGS,-200.00\n" +
        "14/10/2026,COSTA COFFEE,-3.40\n" +
        "15/10/2026,STREAMLY.COM,-10.99\n" +
        "16/10/2026,SHELL FORECOURT 112,-58.00\n" +
        "17/10/2026,THE GARDEN SHOP OAKFIELD,-24.99\n" +
        "19/10/2026,COSTA COFFEE,-3.40\n" +
        "20/10/2026,HILLSIDE CRAFTS,-12.60\n" +
        "20/10/2026,TESCO STORES 2041,-55.60\n"

    /**
     * [CURRENT] as it stood at the end of [day] (2026), for shots set earlier in the month. Found and fixing week 5, A5
     * (g1a 3): the review shots (5 Oct) imported a statement of their own, so their Coffee read £4.20 beside Obi's £16.85
     * and their September Groceries £116.10; they now read this statement up to their day.
     */
    fun currentTo(day: kotlinx.datetime.LocalDate): String {
        val lines = CURRENT.trimEnd().lines()
        val kept = lines.drop(1).filter { l ->
            val (d, m, y) = l.substringBefore(',').split('/').map { it.toInt() }
            kotlinx.datetime.LocalDate(y, m, d) <= day
        }
        return (listOf(lines.first()) + kept).joinToString("\n", postfix = "\n")
    }

    /**
     * The Platinum card's month. Found and fixing week 9, A1 (g05 1, g04 8): the week abroad (two payments in euros, each
     * with its foreign fee) was imported only by Plan's challenges shots, so their "October so far" read £645 beside the
     * forecast's and goals' £583, and Paying abroad named Mercado Central and Restaurante Sol while Spending's latest
     * payments had neither. It is part of this month now, on every shot that opens on it; the restaurant is on the
     * Sunday, so Spending's five latest payments still reach Monday's Costa (a shot opens it there).
     */
    const val CARD = "Date,Description,Amount\n" +
        "06/10/2026,AMAZON MARKETPLACE,-32.49\n" +
        "13/10/2026,DELIVEROO,-21.80\n" +
        "18/10/2026,CINEWORLD OAKFIELD,-17.50\n" +
        "18/10/2026,RESTAURANTE SOL EUR 46.20,-40.00\n" +
        "18/10/2026,NON-STERLING TRANSACTION FEE,-1.20\n" +
        "20/10/2026,MERCADO CENTRAL 23.10 EUR,-20.00\n" +
        "20/10/2026,NON-STERLING TRANSACTION FEE,-0.60\n"

    /** The week abroad's market, as its payee starts; the shots sort it as Groceries ([sortAbroad]). */
    const val MARKET = "Mercado Central"

    /** The week abroad's restaurant, as its payee starts; sorted as Eating out ([sortAbroad]). */
    const val RESTAURANT = "Restaurante"

    /** The second card: only last month's repayment, which Money counts as a transfer (neither spent nor in). */
    const val REWARDS = "Date,Description,Amount\n" +
        "15/10/2026,PAYMENT THANK YOU,50.00\n"

    /** The savings account: the current account's two £200 moves in, so a goal on Plan can follow it. */
    const val SAVINGS = "Date,Description,Amount\n" +
        "01/10/2026,TRANSFER FROM CURRENT,200.00\n" +
        "12/10/2026,TRANSFER FROM CURRENT,200.00\n"

    /**
     * Savings' balance, typed on every shot of this month that types balances ([fill]), so the Holiday goal that follows
     * it reads "£800 of £3,000" on Plan's goals card, its sheet and Accounts alike. Found and fixing week 8, A3 (g2b 3):
     * only the goal sheet's shot and Accounts' total typed it, so the sheet said "up to date with its balance on Wed
     * 21 Oct" beside Accounts' shots with no Savings balance and the goals card's "£0 of £3,000".
     */
    const val SAVINGS_BALANCE = "£800"

    /**
     * Walk-through 2026-11-15 A13 (g1b 4): Forecast's OUT / MONTH read £230 on the open Fold's Plan, £280 on Plan's
     * layout shots and £270 on the plan-* shots, each from its own statement. Plan's shots import [CURRENT] (the plan-*
     * shots a statement whose months average the same), so the forecast is August and September averaged.
     * Found and fixing week 8, A3 (g2a 3, g2b 1): August and September held only the council tax, Streamly and a few
     * shops (£153 and £315 out), so the average month read "OUT £230" under October's £583 by the 21st and fed the
     * what-if, Obi's spare and Clear my cards. They are ordinary months now, the everyday shops October has (the card's
     * Amazon, takeaway and cinema bought on the current account, a train, Boots) at other shops' names so nothing looks
     * like a monthly bill: £374 and £401 out, £387 a month shown as £390. October stays as it was: its Groceries and its
     * new Fuel are what put it above an average month, as the ring and Obi's check say.
     * Found and fixing week 10, A1 (g04 1, g06 1): Plan's "OUT / MONTH £390" sat under Spending's "£645 · £190 over
     * usual by the 21st", a usual by the 21st (£455) bigger than the whole average month, because the card's Amazon,
     * takeaway and cinema and October's coffees, trains and shops were well over August's and September's but each
     * under the £20 a row notes, so the ring left them out. August and September now also have the everyday small
     * things a month has (a coffee out, a book or two, a ride and parking, a second takeaway, a film, the chemist), at
     * names no month repeats: £491.67 and £521.74 out, £506.70 a month shown as **£510**, so October's own coffee,
     * shops, trains and takeaways read as usual and its £190 over (Groceries £92, Fuel £58 new, Eating out £40 new) is
     * what it is over an average month (a usual of about £455 by the 21st of a £510 month).
     */
    const val FORECAST_OUT_PENCE = 51_000L

    /**
     * Found and fixing week 5, A5 (g1a 4, 5): what [CURRENT]'s average month leaves over, as Plan rounds it (£2,500 in less
     * £506.70 out, shown as £1,990; it was £2,270 while August and September were thin, £2,110 until week 10's A1). Plan's What if I save said "Once two whole months are in" (its own statement started
     * on 1 Sep) beside an account sheet reading 1 Aug–20 Oct, and Obi's "spare in an average month" read £2,220 (Ask
     * Obi's own July–September) against Plan's £2,270; both now open on this month, so every "spare" is worked from this.
     */
    const val FORECAST_LEFT_PENCE = 199_000L

    /**
     * Where What if I save's slider starts on this month, half the average month (£1,000; £1,050 until week 10's A1), and so the amount in Ask Obi's
     * first Try chip. Found and fixing week 9, A6 (g03 11): the bar's mic shot opened on its own statement and offered
     * "What if I save £1,100 …" beside the Ask Obi shots' £1,050; every chat shot now opens on this month.
     */
    const val SAVE_START_PENCE = 100_000L

    /**
     * Walk-through 2026-12-06 A5 (g2b 1): Obi's money check said "2 ideas" on Plan's shots, "Nothing to look at just now"
     * on the plan-forecast and plan-challenges shots (their own statement, with nothing over usual) and "£300 a year from
     * 1 of 3 ideas" on the plan-layout shots (nine more coffees), all beside Spending's "Groceries over usual". Every Plan
     * shot on this month now says the same: Groceries over usual and Fuel new this month (week 9 A1), no yearly sum. The more-coffee shots are a
     * different month and say so in their names.
     */
    const val CHECK_TOTAL = "2 ideas"
    val CHECK_IDEAS = listOf("Groceries over usual", "Fuel new this month")

    /**
     * Groceries' figure on Obi's money check and Spending's row for this month (Tesco on the current account and the
     * week abroad's market on the card). Found and fixing week 10, A1 (g05 1): the more-coffee shots imported the current
     * account alone, so their Groceries read "£72 over" (no market) beside "£92 over" everywhere else.
     */
    const val GROCERIES_OVER = "£92 over"

    /** Fails [name] unless Obi's money check on [core] is this month's ([CHECK_TOTAL], [CHECK_IDEAS]). */
    fun assertCheck(core: MekaCore, name: String) {
        val c = core.moneyView.value.check ?: error("$name: Obi's money check isn't on Plan")
        if (c.empty != null || c.total != CHECK_TOTAL || c.ideas.map { it.title } != CHECK_IDEAS)
            error("$name: Obi's money check says \"${c.total ?: c.empty}\" ${c.ideas.map { it.title }}, not the Money shots' \"$CHECK_TOTAL\" $CHECK_IDEAS")
        val groceries = c.ideas.first { it.title == CHECK_IDEAS.first() }.figure
        if (groceries != GROCERIES_OVER) error("$name: Obi's money check has Groceries \"$groceries\", not the Money shots' \"$GROCERIES_OVER\"")
    }

    /** The biggest payee without a category first: Hillside Crafts (2 × £12.60) over The Garden Shop (£24.99). */
    val UNSORTED = listOf("Hillside Crafts", "The Garden Shop")

    /** The current account's name and the card's, as every Money shot names them (Bills, Plan and Accounts). */
    const val CURRENT_NAME = "Current account"
    const val CARD_NAME = "Platinum Card"
    const val REWARDS_NAME = "Rewards Card"
    const val SAVINGS_NAME = "Savings"

    /** Both cards, as Bills' CARDS, Accounts and Plan's Clear my cards list them. */
    val CARD_NAMES = listOf(CARD_NAME, REWARDS_NAME)

    /**
     * Each card's typed statement balance and APR, the same on every shot that types them. Found and fixing week 5, A5
     * (g1a 2): Plan's Clear my cards typed Platinum £4,200 and Rewards £1,800 while Accounts' total card typed Platinum
     * £300 and left Rewards blank, so "owed on cards £300" sat beside £6,000 to clear. The app reads both from the same
     * typed statement; only the shots disagreed.
     */
    val CARD_STATEMENTS = listOf(Triple(CARD_NAME, "£4,200", "24.9%"), Triple(REWARDS_NAME, "£1,800", "22.9%"))

    /**
     * Each card's typed due day, typed with [CARD_STATEMENTS]. Found and fixing week 10, A1 (g04 5): Plan's cards had an
     * APR and a clear-by date while Accounts' and Bills' same cards asked to "Add its due day", as if nothing was typed off
     * the statements. Both days are more than three days from the shots' 21 Oct, so nothing is lit as due soon.
     */
    val CARD_DUE = mapOf(CARD_NAME to "5th", REWARDS_NAME to "12th")

    /** What [CARD_STATEMENTS] add up to owed, as Accounts' total card shows it. */
    const val OWED_ON_CARDS = "£6,000"

    /** Types [CARD_STATEMENTS] and [CARD_DUE] into both cards' sheets (after [fill]). */
    suspend fun typeCardStatements(core: MekaCore) {
        for ((name, owed, apr) in CARD_STATEMENTS) {
            val card = core.moneyView.value.accounts.firstOrNull { it.name == name } ?: error("no $name")
            check(!core.moneyCardField(card.id, MoneyCards.STATEMENT, owed).refused)
            check(!core.moneyCardField(card.id, MoneyCards.APR, apr).refused)
            check(!core.moneyCardField(card.id, MoneyCards.DUE, CARD_DUE.getValue(name)).refused)
        }
        core.tick()
    }

    /**
     * Imports the month into [core] (Money already open), the savings account with it, and marks both cards cards; [pension] adds the £42,000 pension
     * net worth counts (Accounts' shots that start from an empty total leave it out). Both cards' statements are typed
     * ([CARD_STATEMENTS]) unless [cards] is false. Found and fixing week 8, A3 (g2b 2): Clear my cards showed Platinum
     * £4,200 and Rewards £1,800 while Accounts' and Bills' shots of the same month asked to "Add balance" for both, so
     * every shot of this month now owes the same on its cards. Savings' balance ([SAVINGS_BALANCE]) is typed with them
     * (week 8, A3, g2b 3), so a goal following Savings reads the same £800 everywhere. [goals] adds the month's two money
     * goals ([addGoals]; week 9, A1). [current] is the current account's statement: this month's own, or (the
     * more-coffee shots, week 10 A1) this month with extra rows, so every other account, card and goal stays the same.
     */
    suspend fun fill(core: MekaCore, pension: Boolean = true, cards: Boolean = true, goals: Boolean = true, current: String = CURRENT) {
        check(!core.importMoneyStatement(CURRENT_NAME, current).refused)
        sortStreaming(core)
        check(!core.importMoneyStatement(CARD_NAME, CARD).refused)
        sortAbroad(core)
        val card = core.moneyView.value.accounts.firstOrNull { it.name == CARD_NAME } ?: error("no card account")
        check(!core.moneyCardKind(card.id, card = true, charge = false).refused)
        addRewards(core)
        check(!core.importMoneyStatement(SAVINGS_NAME, SAVINGS).refused)
        if (pension) check(!core.moneyWorthAdd("Pension £42,000").refused)
        core.tick()
        if (cards) {
            typeCardStatements(core)
            typeSavingsBalance(core)
        }
        if (goals) addGoals(core)
    }

    /** The money goals every shot of this month has ([addGoals]): Christmas, dated, and the Holiday that follows Savings. */
    const val CHRISTMAS = "Christmas"
    const val HOLIDAY = "Holiday 2027"

    /** What Christmas still needs a month to reach £600 by 15 Dec from its £240, as What if I save… and Clear my cards say it. */
    const val CHRISTMAS_ASIDE = "£180 a month for Christmas"

    /**
     * Adds the month's two money goals (after [fill]'s accounts): Christmas, £240 of £600 by Tue 15 Dec, and Holiday 2027,
     * £3,000 with no date, following Savings. Found and fixing week 9, A1 (g05 2): only the goals card's shots had them,
     * so its sheet said "Holiday 2027 £800 of £3,000" while every other Plan shot of the same month said "No money goals
     * yet", and What if I save… and Clear my cards spent the whole left over without Christmas's £180 a month. The one
     * shot of Plan with no goal ([fill] with goals = false) is the empty card's own, named so.
     */
    suspend fun addGoals(core: MekaCore) {
        val christmas = core.addGoal(CHRISTMAS, null, GoalHorizon.YEAR)
        check(core.setGoalNumber(christmas, "£600"))
        core.setGoalDue(christmas, CivilDate.toEpochDay(2026, 12, 15))
        check(core.addGoalUpdate(christmas, "+240") != null)
        val holiday = core.addGoal(HOLIDAY, null, GoalHorizon.YEAR)
        check(core.setGoalNumber(holiday, "£3,000"))
        val savings = core.moneyView.value.accounts.firstOrNull { it.name == SAVINGS_NAME } ?: error("no $SAVINGS_NAME")
        check(!core.moneyGoalFollow(holiday, savings.id).refused)
        core.tick()
    }

    /** The id of the month's goal named [title] (after [addGoals]). */
    fun goalId(core: MekaCore, title: String): String =
        core.moneyView.value.goals?.rows?.firstOrNull { it.title == title }?.id ?: error("no money goal $title")

    /** Types [SAVINGS_BALANCE] as Savings' balance (after [fill]). */
    suspend fun typeSavingsBalance(core: MekaCore) {
        val savings = core.moneyView.value.accounts.firstOrNull { it.name == SAVINGS_NAME } ?: error("no $SAVINGS_NAME")
        check(!core.moneyBalance(savings.id, SAVINGS_BALANCE).refused)
        core.tick()
    }

    /** Imports [REWARDS] as [REWARDS_NAME] and marks it a card (for shots that import their own current account). */
    suspend fun addRewards(core: MekaCore) {
        check(!core.importMoneyStatement(REWARDS_NAME, REWARDS).refused)
        core.tick()
        val card = core.moneyView.value.accounts.firstOrNull { it.name == REWARDS_NAME } ?: error("no rewards card account")
        check(!core.moneyCardKind(card.id, card = true, charge = false).refused)
        core.tick()
    }

    /**
     * Found and fixing week 8, A8 (g2a 6): this month named a real brand ("Netflix.com") while Bills' own shots and the
     * money chat's say "Streamly.com"; every shot now pays the invented Streamly. A real streaming brand is a
     * Subscription by its words, an invented one isn't, so the shots sort it once as he would (a rule for the payee, past
     * and future), keeping Spending's Subscriptions and the "payments without a category" counts as they were. Call it
     * after importing [CURRENT] (or [currentTo]); it finds a Streamly payment in the month shown or the one before.
     */
    suspend fun sortStreaming(core: MekaCore) {
        core.tick()
        fun streamly() = core.moneyView.value.month?.txns.orEmpty().firstOrNull { it.merchant == STREAMING }
        var row = streamly()
        if (row == null) {
            core.moneyStep(-1)
            core.tick()
            row = streamly()
            core.moneyStep(1)
            core.tick()
        }
        check(!core.setMoneyCategory((row ?: error("no $STREAMING payment to sort")).id, "subscriptions").refused)
        core.tick()
    }

    /**
     * Sorts the week abroad's market ([MARKET]) as Groceries and its restaurant ([RESTAURANT]) as Eating out once, as he
     * would, so the month's "payments without a category" stay Hillside Crafts and The Garden Shop ([UNSORTED]): names
     * in Spanish have no shop words ("Restaurante" isn't "restaurant").
     */
    suspend fun sortAbroad(core: MekaCore) {
        for ((payee, category) in listOf(MARKET to "groceries", RESTAURANT to "eating_out")) {
            core.tick()
            val row = core.moneyView.value.month?.txns.orEmpty().firstOrNull { it.merchant.startsWith(payee, ignoreCase = true) }
                ?: error("no $payee payment to sort")
            check(!core.setMoneyCategory(row.id, category).refused)
        }
        core.tick()
    }

    /** The invented streaming service every Money shot pays monthly, as the payee reads. */
    const val STREAMING = "Streamly.com"
}
