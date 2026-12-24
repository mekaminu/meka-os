package os.meka.core.domain

import kotlin.math.abs

/**
 * Money manager, slice 8 (2026-10-17): **Net worth** (board item 12) on the Money screen, behind his fingerprint like the
 * rest. One total from what Navilife already knows plus what he types:
 *  - each account's balance (a statement's Balance column, or typed; a card counts what its statement says he owes,
 *    else its balance as owed, also for an account only named like a card; one with neither is "balance unknown");
 *  - things outside these accounts he types once and updates when he likes: "Pension £42,000", "Savings elsewhere 12k",
 *    "Car £8,500", "Car loan £3,200" (a loan, mortgage, debt, "owe…" or a minus sign makes it something owed);
 *  - a month-by-month line over up to the last 12 months: each account's balance worked back through its statements
 *    (balance then = balance now less what came in and went out since), with cards and what he typed held at today's
 *    figures, so the line shows how his accounts moved.
 * Accounts with no balance yet aren't counted and say so, with a field to type it. Rules only, no AI; facts on his own
 * numbers, never advice.
 *
 * Trading tracker, slice 5 (2026-10-17): each Hyperliquid account he follows in Money counts too, its account value in
 * pounds at the European Central Bank's reference rate the server reads once a day ([TradingWalletFields.GBP_PER_USD]);
 * held at today's figure on the line, like cards and what he types. Until the rate is in, the row says so and isn't
 * counted.
 *
 * Stored as a new synced entity `money_worth` ([MoneyWorthFields], LWW, ADR-008 addendum, no migration); the history
 * is worked out on the device and never stored.
 */
object MoneyWorthFields {
    const val NAME = "name"
    /** "have" or "owe". */
    const val KIND = "kind"
    /** The value in pence, always positive ([KIND] says which way it counts). */
    const val PENCE = "pence"
    /** The epoch day he last typed it. */
    const val DAY = "day"
}

/** One thing he typed: its [id], [name], whether he [owes] it, its value in [pence] (positive) and the [day] typed. */
data class MoneyWorthItem(val id: String, val name: String, val owes: Boolean, val pence: Long, val day: Long) {
    val signed: Long get() = if (owes) -pence else pence
}

/** What a typed line reads as: the thing's name, whether it's owed and its value. */
data class MoneyWorthParse(val name: String, val owes: Boolean, val pence: Long)

/**
 * One line under NET WORTH. [kind] is [MoneyWorth.ACCOUNT], [MoneyWorth.CARD], [MoneyWorth.TYPED] or [MoneyWorth.TRADING]; [amount] is signed
 * ("£1,840", "−£640"), blank with [needsBalance] for an account with no balance yet; [removable] for a typed one.
 */
data class MoneyWorthRow(
    val id: String, val name: String, val kind: String, val amount: String, val line: String,
    val owes: Boolean, val needsBalance: Boolean, val removable: Boolean, val spoken: String,
    /** Its signed value in pence (0 when not counted); used for the typed things' total. */
    val pence: Long = 0,
)

/** One month on the line: its short [label] ("Oct"), its [pence] and what a tap says ([said]: "End of Sep 2026 · £51,880"). */
data class MoneyWorthPoint(val label: String, val pence: Long, val said: String)

/**
 * The NET WORTH block: [total] (null with nothing counted yet, then [empty] says what to do), [splitLine] ("You have
 * £55,500 · you owe £3,200"), [changeLine] against the month before, the [rows], [missingLine] for accounts without a
 * balance, the [points] to draw (two or more) with [chartLine] under them, the typing [hint] and [foot].
 */
data class MoneyWorthView(
    val head: String, val total: String?, val totalNegative: Boolean, val splitLine: String?, val changeLine: String?,
    val rows: List<MoneyWorthRow>, val missingLine: String?, val points: List<MoneyWorthPoint>, val chartLine: String?,
    val empty: String?, val hint: String, val foot: String, val spoken: String,
    /** What he holds ("You have", pence; trading included) and the trading part of it, for Obi's risk line on Trading. */
    val havePence: Long = 0, val tradingPence: Long = 0,
    /** Accounts' total card (README item 7): the accounts' balances (signed), what the cards owe, what he typed (signed). */
    val cashPence: Long = 0, val cardsOwePence: Long = 0, val typedPence: Long = 0,
    /** How many bank and card accounts there are, and how many trading accounts are counted. */
    val accountCount: Int = 0, val tradingCount: Int = 0,
)

/** An account's figures for the history: its id, current balance (signed) and day, and its statement lines (day, pence). */
data class MoneyWorthAccount(val id: String, val balance: Long, val day: Long, val lines: List<Pair<Long, Long>>, val name: String = "")

object MoneyWorth {
    const val HEAD = "NET WORTH"
    const val ACCOUNT = "account"
    const val CARD = "card"
    const val TYPED = "typed"
    const val TRADING = "trading"
    const val HINT = "Add what's outside these accounts: Pension £42,000 · Car £8,500 · Car loan £3,200"
    const val EMPTY = "Type what you have and owe outside these accounts (a pension, savings elsewhere, the car, a loan), and each account's balance, to see one total."
    const val FOOT = "Past months work each account's balance back through its statements; cards and what you type stay at today's figures"
    const val FOOT_TRADING = "Past months work each account's balance back through its statements; cards, trading and what you type stay at today's figures · trading in pounds at the European Central Bank's rate"
    const val NO_RATE = "Hyperliquid · counted once today's dollar rate is in"
    const val CHART_ONE = "The line starts once a second month is in your statements."

    /**
     * Found and fixing week 6, A8 (g1a 1): "once a second month is in your statements" sat beside a current account whose
     * statements cover August to October, so Money seemed unsure how many months it had. The line waits for the account
     * whose statements start latest; say when the line shows and which account it waits for: "A month-by-month line shows
     * here from November: Savings' statements start in October." [CHART_ONE] when the account has no name.
     */
    fun chartWaitLine(name: String, firstMonth: Int): String {
        if (name.isBlank()) return CHART_ONE
        val owner = if (name.endsWith("s")) "$name'" else "$name's"
        // Found and fixing week 9, A1 (g03 10, g04 7): "so the line starts in November" sat where no line is drawn yet, so
        // it read as a line gone missing; it says the line shows here from that month, then why.
        return "A month-by-month line shows here from ${CivilDate.MONTH_LONG[(firstMonth + 1) % 12]}: $owner statements start in ${CivilDate.MONTH_LONG[firstMonth % 12]}."
    }
    const val BAD = "Type a name and an amount, e.g. Pension £42,000, Car 8.5k or Car loan £3,200."
    const val NO_NAME = "Say what it is first, e.g. Pension £42,000."
    const val BALANCE_HINT = "Balance now, e.g. £1,240"
    const val MAX_ITEMS = 20
    const val MAX_PENCE = 100_000_000_00L
    const val MONTHS = 12
    /** A card with neither a statement typed nor a balance from the bank. */
    const val UNKNOWN_CARD = "Card · balance unknown · add it"

    /** "Partial · 1 account has no balance yet": net worth leaves out accounts and cards it has no balance for. */
    fun partialLine(missing: Int): String? = when (missing) {
        0 -> null
        1 -> "Partial · 1 account has no balance yet"
        else -> "Partial · $missing accounts have no balance yet"
    }

    /**
     * Found and fixing A4 (walk-through 2026-10-30): with no account or card counted at all (only what he typed outside
     * them, or trading), "Partial" read as if part of them were in. Say none of them is counted yet instead.
     * Walk-through 2026-11-08 A10: "Not counted yet" under the big figure read as if the figure weren't counted; the line
     * now says which accounts are left out of it and what to do. Found and fixing week 6, A20 (g1 8, 11): two sentences, not
     * a " · ": on the cover the dot went with the break and "aren't in it yet / add their balances" read as one.
     */
    fun noneCountedLine(missing: Int): String? = when (missing) {
        0 -> null
        1 -> "Your account isn't in it yet. Add its balance"
        else -> "Your $missing accounts aren't in it yet. Add their balances"
    }

    private fun fmt(p: Long) = MoneyRules.fmt(p)

    /** "£1,840", "−£640". */
    fun signed(p: Long): String = MoneyRules.signedPlain(p)

    /** The id for a typed thing: "n-pension" for "Pension"; null for a name with no letters or digits. */
    fun idFor(name: String): String? = KidsRules.idFor(name)?.let { "n" + it.removePrefix("c") }

    private val OWE = Regex("""\b(loan|loans|mortgage|debt|debts|owe|owed|owing|finance|overdraft|borrowed|credit card|pcp|hp)\b""", RegexOption.IGNORE_CASE)
    private val AMOUNT = Regex("""([−\-–]?)\s*£?\s*(\d[\d,]*(?:\.\d{1,2})?)\s*([km])?\b""", RegexOption.IGNORE_CASE)

    /**
     * A typed line: "Pension £42,000", "Savings elsewhere 12k", "Car £8,500", "Car loan £3,200", "Owe Dad £500",
     * "Mortgage −£180,000", "ISA: £5.2k". The last amount is the value; the words without it are the name ("owe"
     * dropped from its start); a minus sign or owing words make it owed. Null when there's no name or amount.
     */
    fun parse(text: String): MoneyWorthParse? {
        val t = text.trim().replace(Regex("\\s+"), " ")
        if (t.isEmpty()) return null
        val m = AMOUNT.findAll(t).lastOrNull() ?: return null
        val number = m.groupValues[2].replace(",", "").toDoubleOrNull() ?: return null
        val mult = when (m.groupValues[3].lowercase()) { "k" -> 1_000.0; "m" -> 1_000_000.0; else -> 1.0 }
        val pence = kotlin.math.round(number * mult * 100).toLong()
        if (pence <= 0 || pence > MAX_PENCE) return null
        val minus = m.groupValues[1].isNotEmpty()
        val name = (t.substring(0, m.range.first) + " " + t.substring(m.range.last + 1))
            .replace(Regex("""\b(i\s+)?(owe|owed)\b\s*""", RegexOption.IGNORE_CASE)) { if (it.range.first == 0) "" else it.value }
            .replace(Regex("""\b(worth|is|of|about|at)\s*$""", RegexOption.IGNORE_CASE), "")
            .trim().trim(':', '-', '–', '·', '=', ',').trim().replace(Regex("\\s+"), " ").take(40)
        if (name.none { it.isLetterOrDigit() }) return null
        return MoneyWorthParse(name.replaceFirstChar { it.titlecase() }, minus || OWE.containsMatchIn(t), pence)
    }

    fun savedSaid(p: MoneyWorthParse, updated: Boolean): String =
        (if (updated) "${p.name} is now " else "Added ${p.name} · ") + (if (p.owes) "${fmt(p.pence)} owed" else fmt(p.pence)) + " · counted in your net worth"

    fun removedSaid(name: String): String = "Removed $name from your net worth"

    /** The balance on [end]: [a]'s balance less what came in and went out after [end] up to its balance's day. */
    fun balanceOn(a: MoneyWorthAccount, end: Long): Long =
        if (end >= a.day) a.balance else a.balance - a.lines.filter { it.first > end && it.first <= a.day }.sumOf { it.second }

    /**
     * The month-by-month points: from the latest first statement month among [accounts] (so every account is known on
     * every point), at most [MONTHS] months, to [today]'s month; each month ends on its last day (today for this month).
     * [flat] (typed things, trading and cards without statement lines) is added to every point. Empty with no accounts
     * to work back.
     *
     * Found and fixing week 5, A5 (g1a 6): a card's owed was added flat to every point, so October's card spending never
     * moved the line and "Up … since the end of Sep" was more than October's money in less its spending. [cards] (each
     * card as an account whose balance is minus what it owes now, with its statement lines) are worked back the same way;
     * they don't hold the line's start back (a card's statement often starts later), and before its first line a card
     * counts what it owed then.
     */
    fun points(
        accounts: List<MoneyWorthAccount>, flat: Long, today: Long, cards: List<MoneyWorthAccount> = emptyList(),
    ): List<MoneyWorthPoint> {
        val known = accounts.filter { it.lines.isNotEmpty() }
        if (known.isEmpty()) return emptyList()
        val thisMonth = MoneyRules.monthOf(today)
        val start = maxOf(thisMonth - (MONTHS - 1), known.maxOf { a -> MoneyRules.monthOf(a.lines.minOf { it.first }) })
        return (start..thisMonth).map { m ->
            val y = m / 12
            val mo = m % 12 + 1
            val end = minOf(CivilDate.toEpochDay(y, mo, CivilDate.lengthOfMonth(y, mo)), today)
            val total = flat + known.sumOf { balanceOn(it, end) } + accounts.filter { it.lines.isEmpty() }.sumOf { it.balance } +
                cards.sumOf { balanceOn(it, end) }
            val short = Recurrence.MONTH_SHORT[mo - 1]
            MoneyWorthPoint(short, total, (if (m == thisMonth) "Now" else "End of $short $y") + " · ${signed(total)}")
        }
    }

    /**
     * The NET WORTH block from his [accounts] (balances), [cards] (what each statement says he owes), [items] he typed
     * and every account's statement [lines] (account, day, pence), on [today].
     */
    fun view(
        accounts: List<MoneyAccount>, cards: List<MoneyCard>, items: List<MoneyWorthItem>,
        lines: List<Triple<String, Long, Long>>, today: Long, trading: List<TradingWallet> = emptyList(),
    ): MoneyWorthView {
        val cardById = cards.associateBy { it.id }
        val byAccount = lines.groupBy({ it.first }, { it.second to it.third })
        val rows = mutableListOf<MoneyWorthRow>()
        val history = mutableListOf<MoneyWorthAccount>()
        val cardHistory = mutableListOf<MoneyWorthAccount>()
        var flat = 0L
        var missing = 0
        var cardsOwe = 0L
        for (a in accounts.sortedBy { it.name.lowercase() }) {
            val card = cardById[a.id]
            // Money's wrong numbers (2): a card's balance is what he owes, marked as a card or only named like one
            // ("Premier Card"); a statement he typed wins, then the account's balance as owed: from his bank feed only
            // a negative balance is owed, a positive one is available credit (Meka 2026-11-07), typed either sign.
            if (card != null || (MoneyCards.looksLikeCard(a.name) && !MoneyCards.looksNotCard(a.name))) {
                val owed = card?.statementPence ?: MoneyCards.owedFromBalance(a)
                if (owed == null) {
                    missing++
                    rows += MoneyWorthRow(a.id, a.name, CARD, "", UNKNOWN_CARD, owes = true,
                        needsBalance = card == null, removable = false, spoken = "${a.name}, card, balance unknown")
                } else {
                    val cardLines = byAccount[a.id].orEmpty()
                    // A typed statement is what he owes now; a bank feed's balance owes as of its own day.
                    if (cardLines.isEmpty()) flat -= owed
                    else cardHistory += MoneyWorthAccount(a.id, -owed, if (card?.statementPence != null) today else a.balance?.day ?: today, cardLines)
                    cardsOwe += owed
                    val from = if (card?.statementPence != null) "what its statement says you owe" else "its balance, owed"
                    val credit = if (card?.statementPence == null) MoneyCards.creditFromBalance(a) else 0L
                    rows += MoneyWorthRow(a.id, a.name, CARD, signed(-owed), if (owed == 0L) MoneyCards.nothingOwedLine(credit) else "Card · $from",
                        owes = owed > 0, needsBalance = false, removable = false,
                        spoken = if (owed == 0L) "${a.name}, card, nothing owed" else "${a.name}, card, owes ${fmt(owed)}")
                }
                continue
            }
            val b = a.balance
            if (b == null) {
                missing++
                rows += MoneyWorthRow(a.id, a.name, ACCOUNT, "", "No balance yet · type it to count it", owes = false,
                    needsBalance = true, removable = false, spoken = "${a.name}, no balance yet")
            } else {
                history += MoneyWorthAccount(a.id, b.pence, b.day, byAccount[a.id].orEmpty(), a.name)
                val asOf = if (b.day == today) "today" else CivilDate.shortLabel(b.day)
                rows += MoneyWorthRow(a.id, a.name, ACCOUNT, signed(b.pence), "Balance · ${if (b.typed) "typed" else "from your statement"} · $asOf",
                    owes = b.pence < 0, needsBalance = false, removable = false, spoken = "${a.name}, balance ${signed(b.pence)}")
            }
        }
        for (i in items.sortedWith(compareBy({ it.owes }, { -it.pence }))) {
            flat += i.signed
            rows += MoneyWorthRow(i.id, i.name, TYPED, signed(i.signed),
                (if (i.owes) "Owed" else "You have") + " · typed ${if (i.day == today) "today" else MoneyRules.dayMonth(i.day)}",
                owes = i.owes, needsBalance = false, removable = true,
                spoken = "${i.name}, ${if (i.owes) "owed ${fmt(i.pence)}" else fmt(i.pence)}", pence = i.signed)
        }
        // Slice 5 of the trading tracker: each Hyperliquid account read so far, in pounds at the ECB's rate.
        var tradingPence = 0L
        for (w in trading.filter { it.equityCents != null }) {
            val p = w.equityPence
            val usd = TradingTracker.usd(w.equityCents!!)
            if (p == null) {
                rows += MoneyWorthRow(w.id, w.label, TRADING, "", "$usd · " + NO_RATE.removePrefix("Hyperliquid · "), owes = false,
                    needsBalance = false, removable = false, spoken = "${w.label}, Hyperliquid, $usd, not counted until the dollar rate is in")
                continue
            }
            tradingPence += p
            flat += p
            val rateDay = w.fxDay?.let { if (it == today) "today's rate" else "the rate of ${CivilDate.shortLabel(it)}" } ?: "the latest rate"
            rows += MoneyWorthRow(w.id, w.label, TRADING, signed(p),
                "Hyperliquid · $usd at ${TradingTracker.rateLine(w.gbpPerUsdMicros!!)} · $rateDay",
                owes = p < 0, needsBalance = false, removable = false, spoken = "${w.label}, Hyperliquid, ${signed(p)}")
        }
        val counted = history.isNotEmpty() || rows.any { it.amount.isNotEmpty() }
        val have = history.filter { it.balance > 0 }.sumOf { it.balance } + items.filter { !it.owes }.sumOf { it.pence } + tradingPence.coerceAtLeast(0)
        val owe = -history.filter { it.balance < 0 }.sumOf { it.balance } + items.filter { it.owes }.sumOf { it.pence } - tradingPence.coerceAtMost(0) + cardsOwe
        val total = have - owe
        val points = points(history, flat, today, cardHistory)
        val change = if (points.size >= 2) {
            val d = points.last().pence - points[points.size - 2].pence
            val before = points[points.size - 2].label
            when {
                abs(d) < 100 -> "About the same as the end of $before"
                d > 0 -> "Up ${fmt(d)} since the end of $before"
                else -> "Down ${fmt(-d)} since the end of $before"
            }
        } else null
        val anyAccountCounted = rows.any { (it.kind == ACCOUNT || it.kind == CARD) && it.amount.isNotEmpty() }
        // Found and fixing week 4, A16: before anything is counted the total card already says to add each balance, so
        // "Partial · 2 accounts have no balance yet" under it said the same twice; it shows once something is counted.
        val missingLine = when {
            !counted -> null
            !anyAccountCounted -> noneCountedLine(missing)
            else -> partialLine(missing)
        }
        val split = if (counted) "You have ${fmt(have)} · you owe ${fmt(owe)}" else null
        val chartLine = when {
            !counted -> null
            points.size >= 2 -> "${points.first().label} – ${points.last().label} · tap a month for its total"
            history.isNotEmpty() -> history.filter { it.lines.isNotEmpty() }
                .maxByOrNull { a -> MoneyRules.monthOf(a.lines.minOf { it.first }) }
                ?.let { a -> chartWaitLine(a.name, MoneyRules.monthOf(a.lines.minOf { it.first })) } ?: CHART_ONE
            else -> null
        }
        val spoken = if (counted) "Net worth ${signed(total)}. ${split.orEmpty()}. ${change.orEmpty()}" else EMPTY
        return MoneyWorthView(
            HEAD, if (counted) signed(total) else null, total < 0, split, change, rows, missingLine,
            if (points.size >= 2) points else emptyList(), chartLine, if (counted) null else EMPTY, HINT,
            if (tradingPence != 0L) FOOT_TRADING else FOOT, spoken, have, tradingPence.coerceAtLeast(0),
            cashPence = history.sumOf { it.balance }, cardsOwePence = cardsOwe, typedPence = items.sumOf { it.signed },
            accountCount = accounts.size, tradingCount = rows.count { it.kind == TRADING && it.amount.isNotEmpty() },
        )
    }
}

/**
 * NET WORTH's one row for what he typed ("Outside these accounts" over "Pension · Car · Car loan", the total on the right,
 * or "Add…" with nothing typed yet). [add] when the right side is an action word, not a figure: nothing typed yet
 * ([amount] null, drawn as "Add…"), or [MoneyWorthOther.CHANGE] when the typed things are all the total counts.
 */
data class MoneyWorthOtherRow(val title: String, val line: String, val amount: String?, val add: Boolean, val owes: Boolean, val spoken: String)

/**
 * Money review (Meka 2026-10-26 22:12, layout rule (e): "inputs never sit open on the page"), Accounts: the things he
 * typed into net worth (a pension, savings elsewhere, the car, a loan) and the field to add one leave the NET WORTH card
 * for a sheet. The card keeps one row ([row]); the sheet ([rows], [HINT], [LINE]) lists each typed thing with Remove
 * (Undo, as before) and the field (typing a name again updates it). Words only; nothing new is stored.
 */
object MoneyWorthOther {
    const val TITLE = "Outside these accounts"
    const val ADD = "Add…"
    /** The row's right side when what he typed is the whole total (walk-through 2026-11-02 A14). */
    const val CHANGE = "Change"
    const val ADD_LINE = "A pension, savings elsewhere, the car or a loan"
    /**
     * Found and fixing week 9, A12 (g04 14): the sheet's line was a sentence and a half ("… with a new amount to update it ·
     * counted at today's figure on the line"); the second half is already said behind Accounts' ⓘ ([MoneyWorth.FOOT]), so
     * the sheet keeps one short line saying what typing again does.
     */
    const val LINE = "Type one again to update it"
    const val HINT = "Pension £42,000 · Car £8,500 · Car loan £3,200"
    /** The field's hint once every example is already typed. */
    const val HINT_OTHER = "A name and an amount, e.g. ISA £5,000"
    /** The hint's examples, in the order they're offered; Savings elsewhere stands in for one already typed. */
    private val EXAMPLES = listOf("Pension" to "£42,000", "Car" to "£8,500", "Car loan" to "£3,200", "Savings elsewhere" to "£12,000")
    const val DONE = "Done"
    const val REMOVE = "Remove"
    /** Names shown on the row before "+ N more". */
    const val NAMES = 3

    /** The typed things, owned first then owed, biggest first (as [MoneyWorth.view] orders them). */
    fun rows(w: MoneyWorthView?): List<MoneyWorthRow> = w?.rows.orEmpty().filter { it.kind == MoneyWorth.TYPED }

    /**
     * Found and fixing week 9, A1 (g04 6): the sheet's field said "Pension £42,000 · …" right under the £42,000 pension he
     * had typed, so the example read as a second, real line. The hint leaves out an example whose name he has typed
     * (Savings elsewhere takes its place), at most three; [HINT_OTHER] once every example is typed.
     */
    fun hint(rows: List<MoneyWorthRow>): String {
        val typed = rows.filter { it.kind == MoneyWorth.TYPED }.map { it.name.trim().lowercase() }.toSet()
        val left = EXAMPLES.filter { it.first.lowercase() !in typed }.take(NAMES)
        return if (left.isEmpty()) HINT_OTHER else left.joinToString(" · ") { "${it.first} ${it.second}" }
    }

    /** "Pension · Car · Car loan", "Pension · Car · Boat + 2 more". */
    fun names(rows: List<MoneyWorthRow>): String {
        val shown = rows.take(NAMES).joinToString(" · ") { it.name }
        return if (rows.size > NAMES) "$shown + ${rows.size - NAMES} more" else shown
    }

    /** The card's row; null before net worth has a block at all. */
    fun row(w: MoneyWorthView?): MoneyWorthOtherRow? {
        w ?: return null
        val rows = rows(w)
        if (rows.isEmpty()) return MoneyWorthOtherRow(TITLE, ADD_LINE, null, add = true, owes = false,
            spoken = "$TITLE. $ADD_LINE. Add one")
        val sum = rows.sumOf { it.pence }
        val amount = MoneyWorth.signed(sum)
        val line = names(rows)
        // Walk-through A14 (2026-10-30 and 2026-11-02): with no account balance yet, the total card already reads
        // "Outside these accounts £42,000"; the row saying £42,000 again was the same figure twice. It says Change.
        if (MoneyTotal.headFor(w) == MoneyTotal.OUTSIDE_ONLY) return MoneyWorthOtherRow(TITLE, line, CHANGE, add = true,
            owes = false, spoken = "$TITLE: $line, the total above. Change opens its sheet")
        return MoneyWorthOtherRow(TITLE, line, amount, add = false, owes = sum < 0,
            spoken = "$TITLE, ${if (sum < 0) "owed ${MoneyRules.fmt(-sum)}" else amount}. $line. Opens its sheet")
    }
}
