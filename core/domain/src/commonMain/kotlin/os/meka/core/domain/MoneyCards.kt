package os.meka.core.domain

import kotlin.math.roundToInt

/**
 * Money manager, slice 7 (2026-10-17): **Cards** (board item 8) on the Money screen's current month, behind his
 * fingerprint like the rest. He says which of his accounts is a card (a credit card, or a charge card paid in full each
 * month) and types what its statement says: the statement balance, the minimum, the day of the month it's due, the
 * limit and when a 0% period ends. Navilife then shows, per card:
 *  - when the payment is due ("Due Fri 23 Oct · in 6 days", lit three days out) with **Paid** (Undo) once he's paid it;
 *  - the statement and minimum with "pay in full to avoid interest" (a charge card: "a charge card is paid in full");
 *  - how much of the limit the statement uses ("32% of your £2,000 limit", lit from 75%);
 *  - the 0% period ending ("0% ends Mon 1 Feb 2027 · in 3 months", lit within 30 days, and once it has ended);
 *  - interest or a late fee charged on the card in its statements over the last two months, lit.
 * A heads-up at 09:00 three days before each payment (until Paid) and 30 and 7 days before a 0% period ends, with no
 * amounts in them (they show on the lock screen; the figures stay in Money). Rules only, no AI; facts on his own
 * numbers, never advice; Navilife never pays anything.
 *
 * Stored as additive LWW fields on `money_account` ([MoneyCardFields], ADR-008 addendum); nothing new is sent anywhere.
 */
object MoneyCardFields {
    /** "credit" or "charge" while the account is a card; Null when it isn't (or after Not a card). */
    const val KIND = "cardKind"
    /** The credit limit in pence. */
    const val LIMIT = "cardLimitPence"
    /** The last statement's balance in pence (what he owes on it). */
    const val STATEMENT = "cardStatementPence"
    /** The statement's minimum payment in pence. */
    const val MINIMUM = "cardMinPence"
    /** The day of the month the payment is due, 1–31 (the month's last day when it has fewer). */
    const val DUE = "cardDueDay"
    /** The epoch day a 0% (promotional) period ends. */
    const val PROMO_END = "cardPromoEndDay"
    /** The epoch day of the due date he marked Paid. */
    const val PAID_FOR = "cardPaidFor"
    /** Plan's Clear my cards: the card's APR (purchase rate) in hundredths of a percent, as he typed it ("24.9%" → 2490). */
    const val APR = "cardAprBp"

    val ALL = listOf(KIND, LIMIT, STATEMENT, MINIMUM, DUE, PROMO_END, PAID_FOR, APR)
}

/** One card as stored: its account [id] and [name], [kind] and what he typed (null where he hasn't). */
data class MoneyCard(
    val id: String, val name: String, val kind: String,
    val limitPence: Long? = null, val statementPence: Long? = null, val minPence: Long? = null,
    val dueDayOfMonth: Int? = null, val promoEndDay: Long? = null, val paidFor: Long? = null,
    /** Clear my cards: the APR he typed, in hundredths of a percent. */
    val aprBp: Int? = null,
) {
    val charge: Boolean get() = kind == MoneyCards.CHARGE
}

/** A typed field on a card ([MoneyCards.FIELDS]): its key, label, hint and what's kept now ([value], blank for nothing). */
data class MoneyCardField(val key: String, val label: String, val hint: String, val value: String) {
    /**
     * Walk-through 2026-12-13 A7 (the card sheet's placeholders wrapped on the cover): what the empty field shows, its
     * [hint] while nothing is saved, else "Statement balance · £640". Kept to [MoneyCards.FIELD_SHOWN_MAX] characters so
     * it stays on the field's one line at the cover's width (the field is a one-line pill).
     */
    val shown: String get() = when {
        value.isEmpty() -> hint
        label.endsWith(" the") -> "$label $value"
        else -> "$label · $value"
    }

    /**
     * Walk-through 2026-12-27 A1 (g04 4): true once a value is saved, so [shown] ("Due on the 23rd") is drawn in the
     * strong ink like the card's other lines, not the placeholders' grey ("Statement balance, e.g. £640").
     */
    val saved: Boolean get() = value.isNotEmpty()
}

/**
 * One card on the Money screen: [dueLine] (lit when due within three days and not paid), [statementLine],
 * [useLine] (lit from 75%), [promoLine] (lit within 30 days or ended), [feesLine] (lit), [canPay] while a due date is
 * waiting for Paid, [paidLine] once it's paid, and the [fields] to type.
 */
data class MoneyCardRow(
    val id: String, val name: String, val kindLine: String,
    val dueLine: String, val dueLit: Boolean, val canPay: Boolean, val paidLine: String?,
    val statementLine: String?, val useLine: String?, val useLit: Boolean,
    val promoLine: String?, val promoLit: Boolean, val feesLine: String?,
    val charge: Boolean, val fields: List<MoneyCardField>, val spoken: String,
    /**
     * Walk-through 2026-12-20 A1 (g03 4, g04 13): what the card owes, as Accounts and net worth count it: the statement
     * he typed, else its account's balance as owed ([MoneyCards.owedFromBalance]); null with neither.
     */
    val owedPence: Long? = null,
    /**
     * Walk-through 2026-12-27 A1 (g04 4): with no statement typed, what its account's balance says it owes ("£4,200 owed
     * now · by its balance"), so the sheet agrees with Accounts' −£4,200 instead of leaving the statement blank beside it.
     */
    val owedLine: String? = null,
)

/**
 * Money review (Meka 2026-10-26 22:12, Bills): a card as one row on Bills, "Amex Platinum · Due Fri 30 Oct · in 3 days ·
 * £640", or "Add its due day" before its due day is in; a tap opens the card's sheet (the lines, Paid and the typed
 * fields), so no form ever sits open on the page. [lit] when it's due within three days, near its limit, near the end
 * of 0% or charged a fee; [amount] is what it owes, signed and inked as Accounts draws it ("−£4,200", [owes] in Money's
 * owed ink; walk-through 2026-12-20 A1: Bills said "£4,200" white beside Accounts' orange "−£4,200", and nothing when
 * only the balance was known).
 */
data class MoneyCardBrief(val id: String, val name: String, val line: String, val lit: Boolean, val amount: String?, val spoken: String,
    val owes: Boolean = false)

/** An account he could mark as a card. */
data class MoneyCardOffer(val id: String, val name: String)

/**
 * The CARDS block: [head], each card, the accounts he could mark as one ([offers] under [offerLine]) and [foot].
 * Quality gate slice 13 (2026-10-22): an account whose name says it isn't a card ("Current account", "Savings") is kept
 * in [others], not offered, behind [othersLabel] ("Show 1 more account") in case one is a card after all.
 */
data class MoneyCardsView(
    val head: String, val rows: List<MoneyCardRow>, val offerLine: String?, val offers: List<MoneyCardOffer>, val foot: String,
    val others: List<MoneyCardOffer> = emptyList(), val othersLabel: String? = null,
) {
    /** Whether the block shows at all: a card, or an account that could be one by its name. */
    val shown: Boolean get() = rows.isNotEmpty() || offers.isNotEmpty()
}

/** A card's statement line, for its fees: its day, signed pence and words. */
data class MoneyCardLine(val account: String, val day: Long, val pence: Long, val text: String)

object MoneyCards {
    const val CREDIT = "credit"
    const val CHARGE = "charge"
    const val HEAD = "CARDS"
    /** The longest a card field's [MoneyCardField.shown] may be: one line of the field at the cover's width. */
    const val FIELD_SHOWN_MAX = 29

    const val FOOT = "From what you type off each statement · a reminder 3 days before each payment and before 0% ends · Navilife never pays anything"
    const val OFFER_FIRST = "Is one of these a card? Mark it to keep its due date, minimum and limit here:"
    const val OFFER_MORE = "Another card:"
    const val MARK = "It's a card"
    const val PAID = "Paid"
    /**
     * Week 9 A10 (g03 5): Paid sits at the end of the card's due line (the line it answers), its 48 dp tap bleeding over
     * and under the line, rather than as a 48 dp row of one word with a band under it above the fields.
     */
    const val PAID_ON_DUE_LINE = true
    /** The most the gap between the card's lines and its first field may be (dp): the sheet column's one spacing. */
    const val LINES_TO_FIELDS_DP = 8
    const val NOT_CARD = "Not a card"
    const val CHARGE_SWITCH = "Charge card (paid in full)"
    const val BAD_AMOUNT = "Type an amount, e.g. £640 or £25.50."
    const val BAD_DUE = "Type the day of the month it's due, e.g. 23 or 23rd."
    const val BAD_PROMO = "Type the day 0% ends, e.g. 1 Feb 2027 or 01/02/2027."
    const val BAD_APR = "Type the card's APR, e.g. 24.9%."
    const val NOT_A_CARD = "That account isn't marked as a card."
    const val NO_DUE = "Type the day of the month the payment is due"
    /** A card row before its due day is in (walk-through A4, 2026-10-30: no literal "Due ?" on screen). */
    const val ADD_DETAILS = "Add its due day"
    /** A card row with its due day but no statement yet. */
    const val ADD_STATEMENT = "tap to add the statement"
    /** Accounts: the one-time setup that used to sit under the cards on Bills. */
    const val OFFERS_HEAD = "IS ONE OF THESE A CARD?"
    const val OFFERS_LINE = "Mark it once and its due date, statement and limit show on Bills."
    /** The card sheet's button that closes it. */
    const val DONE = "Done"
    /** A reminder this many days before the due date. */
    const val REMIND_DAYS = 3
    const val NOTICE_MIN = 9 * 60
    const val USE_LIT_PERCENT = 75
    const val PROMO_LIT_DAYS = 30L
    val PROMO_REMIND_DAYS = listOf(30L, 7L)
    const val FEE_LOOK_BACK_DAYS = 62L
    const val MAX_PENCE = 10_000_000_00L

    const val LIMIT = "limit"
    const val STATEMENT = "statement"
    const val MINIMUM = "minimum"
    const val DUE = "due"
    const val PROMO = "promo"
    const val APR = "apr"
    val FIELDS = listOf(STATEMENT, MINIMUM, DUE, LIMIT, PROMO, APR)

    private fun fmt(p: Long) = MoneyRules.fmt(p)

    /**
     * What a card's account balance says he owes (Meka 2026-11-07: his card from the bank feed read +£3,000, its available
     * credit, and Navilife said he owed it). From his bank feed ([MoneyBank.SOURCE], not typed) the sign counts: a negative
     * balance is owed, a positive one is not (it's available credit or money in his favour), so 0. Typed, or from a
     * statement file, the figure is what he owes whichever sign (as before). Null with no balance.
     */
    fun owedFromBalance(a: MoneyAccount): Long? {
        val b = a.balance ?: return null
        return if (fromFeed(a)) (-b.pence).coerceAtLeast(0) else kotlin.math.abs(b.pence)
    }

    /** The money in his favour on a feed card ([owedFromBalance] 0 and the balance positive), else 0. */
    fun creditFromBalance(a: MoneyAccount): Long =
        a.balance?.takeIf { fromFeed(a) }?.pence?.coerceAtLeast(0) ?: 0L

    private fun fromFeed(a: MoneyAccount): Boolean = a.source == MoneyBank.SOURCE && a.balance?.typed == false

    /**
     * The line for a card that owes nothing on its feed balance: "Card · nothing owed · £3,000 available" when the
     * credit looks like a limit (whole £50s), "Card · nothing owed · £12.40 in credit" otherwise, "Card · nothing owed"
     * with none.
     */
    fun nothingOwedLine(creditPence: Long): String = when {
        creditPence <= 0 -> NOTHING_OWED
        creditPence % 5_000 == 0L -> "$NOTHING_OWED · ${fmt(creditPence)} available"
        else -> "$NOTHING_OWED · ${fmt(creditPence)} in credit"
    }

    const val NOTHING_OWED = "Card · nothing owed"

    /** Whether [name] reads like a card ("Credit card", "Amex", "Visa"), so it's offered first. */
    fun looksLikeCard(name: String): Boolean =
        Regex("""\b(card|credit|amex|american express|visa|mastercard|barclaycard|charge)\b""", RegexOption.IGNORE_CASE).containsMatchIn(name)

    /** Whether [name] says it isn't a card ("Current account", "Savings", "Cash ISA", "Joint"), unless it also reads like one. */
    fun looksNotCard(name: String): Boolean = !looksLikeCard(name) &&
        Regex("""\b(current|savings?|saver|isa|joint|pots?|pension|everyday|checking|deposit|instant access|bills account)\b""", RegexOption.IGNORE_CASE).containsMatchIn(name)

    /** "Show 1 more account" / "Show 2 more accounts": the accounts kept back by [looksNotCard]. */
    fun othersLabel(n: Int): String = "Show $n more account" + if (n == 1) "" else "s"

    /** An amount typed for a card ("£640", "640.20"; minus signs dropped): pence, or null. Blank → 0 means cleared. */
    fun parseAmount(text: String): Long? {
        val p = MoneyCsv.pence(text.trim().replace("−", "-")) ?: return null
        val a = kotlin.math.abs(p)
        return if (a > MAX_PENCE) null else a
    }

    /** "24.9%", "24.9", "24.9% APR", "APR 22%": hundredths of a percent (0.1%–99.9%), or null. */
    fun parseApr(text: String): Int? {
        val t = text.replace(Regex("apr", RegexOption.IGNORE_CASE), " ").trim()
        val m = Regex("""^(\d{1,2}(?:[.,]\d{1,2})?)\s*%?$""").find(t) ?: return null
        val v = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
        val bp = (v * 100).roundToInt()
        return bp.takeIf { it in 10..9_990 }
    }

    /** "24.9%", "22%" from hundredths of a percent. */
    fun aprText(bp: Int): String = if (bp % 100 == 0) "${bp / 100}%" else "${bp / 100}.${(bp % 100).toString().padStart(2, '0').trimEnd('0')}%"

    /** "23", "23rd", "the 23rd", "23 each month": 1–31, or null. */
    fun parseDue(text: String): Int? {
        val m = Regex("""^(?:the\s+)?(\d{1,2})(?:st|nd|rd|th)?\b""", RegexOption.IGNORE_CASE).find(text.trim()) ?: return null
        return m.groupValues[1].toInt().takeIf { it in 1..31 }
    }

    /** "1 Feb 2027", "01/02/2027", "2027-02-01" or "Feb 2027" (its 1st): an epoch day after [today] less a year, or null. */
    fun parsePromo(text: String, today: Long): Long? {
        val t = text.trim()
        val day = MoneyCsv.day(t) ?: Regex("""^([A-Za-z]{3})[A-Za-z]*\.?\s+(\d{4})$""").find(t)?.let { m ->
            val mo = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec").indexOf(m.groupValues[1].lowercase()) + 1
            val y = m.groupValues[2].toInt()
            if (mo > 0 && y in 2000..2100) CivilDate.toEpochDay(y, mo, 1) else null
        } ?: return null
        return day.takeIf { it >= today - 366 && it <= today + 366 * 5 }
    }

    /** The due date for [dayOfMonth] in [year]/[month] (the month's last day when it's shorter). */
    private fun dueIn(year: Int, month: Int, dayOfMonth: Int): Long =
        CivilDate.toEpochDay(year, month, minOf(dayOfMonth, CivilDate.lengthOfMonth(year, month)))

    /** The due date on or after [today] (the one after when that's already marked Paid), or null with no due day. */
    fun nextDue(card: MoneyCard, today: Long): Long? {
        val d = card.dueDayOfMonth ?: return null
        val t = CivilDate.fromEpochDay(today)
        var y = t.year
        var m = t.month
        repeat(3) {
            val c = dueIn(y, m, d)
            if (c >= today && (card.paidFor == null || card.paidFor < c)) return c
            if (m == 12) { y++; m = 1 } else m++
        }
        return null
    }

    /** The due date he last marked Paid, if it's this month's (or still ahead), for "Paid for …". */
    private fun paidRecently(card: MoneyCard, today: Long): Long? = card.paidFor?.takeIf { today - it <= 20 }

    private fun inDays(n: Long): String = when (n) {
        0L -> "today"
        1L -> "tomorrow"
        else -> "in $n days"
    }

    /** "in 3 months", "in 5 weeks", "in 12 days". */
    private fun inWhile(n: Long): String = when {
        n < 0 -> "ended"
        n <= 1 -> inDays(n)
        n < 35 -> if (n % 7 == 0L) "in ${n / 7} week${if (n == 7L) "" else "s"}" else "in $n days"
        else -> (n / 30.4).toInt().let { m -> if (m <= 1) "in a month" else "in $m months" }
    }

    private val FEE = Regex("""\b(interest|late (?:payment )?fee|late payment|over ?limit fee|default fee|returned payment fee)\b""", RegexOption.IGNORE_CASE)

    private fun fieldsOf(c: MoneyCard): List<MoneyCardField> = listOf(
        MoneyCardField(STATEMENT, "Statement balance", "Statement balance, e.g. £640", c.statementPence?.let(::fmt).orEmpty()),
        MoneyCardField(MINIMUM, "Minimum payment", "Minimum payment, e.g. £25", c.minPence?.let(::fmt).orEmpty()),
        MoneyCardField(DUE, "Due on the", "Due on the… e.g. 23rd", c.dueDayOfMonth?.let { ordinal(it) }.orEmpty()),
        MoneyCardField(LIMIT, "Credit limit", if (c.charge) "Spending limit (if any)" else "Credit limit, e.g. £2,000", c.limitPence?.let(::fmt).orEmpty()),
        MoneyCardField(PROMO, "0% ends", "0% ends, e.g. 1 Feb 2027", c.promoEndDay?.let { MoneyRules.dayMonth(it) }.orEmpty()),
    ) + if (c.charge) emptyList() else listOf(
        MoneyCardField(APR, "APR", "APR, e.g. 24.9%", c.aprBp?.let(::aprText).orEmpty()),
    )

    fun ordinal(n: Int): String = "$n" + when {
        n % 100 in 11..13 -> "th"
        n % 10 == 1 -> "st"
        n % 10 == 2 -> "nd"
        n % 10 == 3 -> "rd"
        else -> "th"
    }

    fun row(c: MoneyCard, today: Long, lines: List<MoneyCardLine>): MoneyCardRow = row(c, today, lines, null)

    /** [row] with what its account's balance says it owes ([owedFromBalance]), used when no statement is typed. */
    fun row(c: MoneyCard, today: Long, lines: List<MoneyCardLine>, balanceOwed: Long?): MoneyCardRow {
        val due = nextDue(c, today)
        val paid = paidRecently(c, today)
        val nothingOwed = c.statementPence == 0L
        val dueLine = when {
            c.dueDayOfMonth == null -> NO_DUE
            due == null -> "Due on the ${ordinal(c.dueDayOfMonth)} of each month"
            else -> "Due ${CivilDate.shortLabel(due)} · ${inDays(due - today)}"
        }
        val dueLit = due != null && !nothingOwed && due - today <= REMIND_DAYS
        val paidLine = paid?.let { "Paid for ${CivilDate.shortLabel(it)}" }
        val st = c.statementPence
        val statementLine = when {
            st == null -> null
            st == 0L -> "Statement £0 · nothing to pay"
            else -> "Statement ${fmt(st)}" + (c.minPence?.takeIf { !c.charge && it > 0 }?.let { " · minimum ${fmt(it)}" } ?: "") +
                if (c.charge) " · a charge card is paid in full" else " · pay in full to avoid interest"
        }
        val lim = c.limitPence?.takeIf { it > 0 }
        val pct = if (lim != null && st != null) ((st * 100.0) / lim).roundToInt() else null
        val useLine = when {
            lim == null -> null
            pct == null -> "Limit ${fmt(lim)}"
            else -> "$pct% of your ${fmt(lim)} limit"
        }
        val useLit = pct != null && pct >= USE_LIT_PERCENT
        val pe = c.promoEndDay
        val promoLine = pe?.let { if (it < today) "0% ended ${MoneyRules.dayMonth(it)} · anything still owed now costs interest"
            else "0% ends ${CivilDate.shortLabel(it)}${if (CivilDate.fromEpochDay(it).year != CivilDate.fromEpochDay(today).year) " ${CivilDate.fromEpochDay(it).year}" else ""} · ${inWhile(it - today)}" }
        val promoLit = pe != null && pe - today <= PROMO_LIT_DAYS
        val fees = lines.filter { it.account == c.id && it.pence < 0 && today - it.day in 0..FEE_LOOK_BACK_DAYS && FEE.containsMatchIn(it.text) }
            .sortedByDescending { it.day }
        val feesLine = if (fees.isEmpty()) null else fees.take(3).joinToString(" · ") { f ->
            val what = if (Regex("interest", RegexOption.IGNORE_CASE).containsMatchIn(f.text)) "Interest" else "Late fee"
            "$what ${fmt(-f.pence)} charged ${CivilDate.shortLabel(f.day)}"
        } + (if (fees.size > 3) " · and ${fees.size - 3} more" else "")
        val kindLine = if (c.charge) "Charge card" else "Credit card"
        val owedLine = owedNowLine(c.statementPence, balanceOwed)
        val spoken = listOfNotNull(c.name, kindLine, dueLine, paidLine, statementLine ?: owedLine, useLine, promoLine, feesLine).joinToString(", ")
        return MoneyCardRow(
            c.id, c.name, kindLine, dueLine, dueLit, canPay = due != null && !nothingOwed, paidLine = paidLine,
            statementLine = statementLine, useLine = useLine, useLit = useLit, promoLine = promoLine, promoLit = promoLit,
            feesLine = feesLine, charge = c.charge, fields = fieldsOf(c), spoken = spoken,
            owedPence = c.statementPence ?: balanceOwed, owedLine = owedLine,
        )
    }

    /** [MoneyCardRow.owedLine]: only while no statement is typed and its balance says what it owes. */
    fun owedNowLine(statementPence: Long?, balanceOwed: Long?): String? = when {
        statementPence != null || balanceOwed == null -> null
        balanceOwed == 0L -> "Nothing owed now · by its balance"
        else -> "${fmt(balanceOwed)} owed now · by its balance"
    }

    /**
     * The CARDS block: each card (soonest due first), then the other accounts he could mark (card-like names first);
     * accounts named as current or savings accounts wait behind [MoneyCardsView.othersLabel].
     */
    fun view(cards: List<MoneyCard>, accounts: List<MoneyAccount>, lines: List<MoneyCardLine>, today: Long): MoneyCardsView {
        val ids = cards.map { it.id }.toSet()
        val byId = accounts.associateBy { it.id }
        val rows = cards.sortedWith(compareBy({ nextDue(it, today) ?: Long.MAX_VALUE }, { it.name.lowercase() }))
            .map { c -> row(c, today, lines, byId[c.id]?.let(::owedFromBalance)) }
        val (others, offers) = accounts.filter { it.id !in ids }
            .sortedWith(compareBy({ !looksLikeCard(it.name) }, { it.name.lowercase() }))
            .map { MoneyCardOffer(it.id, it.name) }
            .partition { looksNotCard(it.name) }
        val offerLine = if (offers.isEmpty()) null else if (rows.isEmpty()) OFFER_FIRST else OFFER_MORE
        return MoneyCardsView(HEAD, rows, offerLine, offers, FOOT, others, others.takeIf { it.isNotEmpty() }?.let { othersLabel(it.size) })
    }

    /** The card's one row on Bills ([MoneyCardBrief]): due, or paid, or what to add; the statement on the right. */
    fun brief(c: MoneyCardRow): MoneyCardBrief {
        val owed = c.owedPence
        val amount = owed?.let { MoneyRules.signedPlain(-it) }
        val line = when {
            c.dueLine == NO_DUE -> ADD_DETAILS
            c.paidLine != null && !c.canPay -> c.paidLine
            c.statementLine == null -> "${c.dueLine} · $ADD_STATEMENT"
            else -> c.dueLine
        }
        val lit = c.dueLit || c.useLit || c.promoLit || c.feesLine != null
        val said = owed?.let { if (it == 0L) "nothing owed" else "owes ${fmt(it)}" }
        val spoken = listOfNotNull(c.name, line, said).joinToString(", ") + ", opens its details"
        return MoneyCardBrief(c.id, c.name, line, lit, amount, spoken, owes = (owed ?: 0L) > 0)
    }

    /** Every card's row on Bills, soonest due first (the view's order). */
    fun briefs(cv: MoneyCardsView): List<MoneyCardBrief> = cv.rows.map(::brief)

    fun markedSaid(name: String): String = "$name is a card · type what its statement says"
    fun unmarkedSaid(name: String): String = "$name is no longer a card here · its transactions stay"
    fun paidSaid(name: String, due: Long): String = "$name marked paid for ${CivilDate.shortLabel(due)} · no reminder until the next one"
    fun kindSaid(name: String, charge: Boolean): String = if (charge) "$name is a charge card · paid in full each month" else "$name is a credit card"

    fun fieldSaid(name: String, field: String, value: String?): String {
        val label = when (field) {
            STATEMENT -> "statement balance"
            MINIMUM -> "minimum payment"
            DUE -> "due day"
            LIMIT -> "limit"
            APR -> "APR"
            else -> "0% end"
        }
        return if (value == null) "$name's $label cleared" else "$name's $label is $value"
    }

    /**
     * The heads-ups: three days before each payment until Paid, and 30 and 7 days before a 0% period ends. No amounts.
     * Bills due, completeness: a radar bill that is this card's payment ([BillRules.cardFor], among [bills]) has no
     * reminder of its own; its Pay link, when he saved one, comes on this one.
     */
    fun notices(cards: List<MoneyCard>, nowMs: Long, cal: LocalCalendar, bills: List<RenewalItem> = emptyList()): List<Notice> {
        val today = cal.epochDayOf(nowMs)
        val out = mutableListOf<Notice>()
        for (c in cards) {
            val due = nextDue(c, today)
            if (due != null && c.statementPence != 0L && due - today in 0..REMIND_DAYS.toLong()) {
                val left = due - today
                val inWords = when (left) { 0L -> "Today"; 1L -> "Tomorrow"; else -> "In $left days" }
                val dayWord = when (left) { 0L -> "today"; 1L -> "tomorrow"; else -> CivilDate.shortLabel(due) }
                val link = bills.firstOrNull { it.payLink != null && BillRules.cardFor(it, listOf(c), today) != null }?.payLink
                out += Notice(
                    key = "card:${c.id}:due:$due", source = NoticeSource.CARDS, tier = NoticeTier.HEADS_UP,
                    title = "${c.name} payment due $dayWord",
                    text = "$inWords · " + (if (c.charge) "a charge card is paid in full" else "pay in full to avoid interest") +
                        (if (link != null) " · Pay opens ${BillRules.site(link)}" else "") +
                        " · the amounts are in Money · mark it Paid there",
                    atMs = cal.toEpochMs(due - REMIND_DAYS, NOTICE_MIN), target = NoticeTarget.MONEY,
                    expiresAtMs = cal.toEpochMs(due + 1, 0),
                    actions = if (link != null) listOf(NoticeAction.PAY) else emptyList(),
                    link = link,
                )
            }
            val pe = c.promoEndDay
            if (pe != null && pe >= today) {
                for ((i, n) in PROMO_REMIND_DAYS.withIndex()) {
                    val at = pe - n
                    val next = PROMO_REMIND_DAYS.getOrNull(i + 1)?.let { pe - it } ?: (pe + 1)
                    if (today < at || today >= next) continue
                    out += Notice(
                        key = "card:${c.id}:promo:$pe:$n", source = NoticeSource.CARDS, tier = NoticeTier.HEADS_UP,
                        title = "0% on ${c.name} ends ${CivilDate.shortLabel(pe)}",
                        text = "${if (n == 7L) "In a week" else "In a month"} · anything still owed then starts costing interest",
                        atMs = cal.toEpochMs(at, NOTICE_MIN), target = NoticeTarget.MONEY, expiresAtMs = cal.toEpochMs(next, 0),
                    )
                }
            }
        }
        return out
    }

    /** Ask's Money tile while a card's payment is due within three days and not paid (no amounts): "Amex due Fri 23 Oct". */
    fun tileLine(cards: List<MoneyCard>, today: Long): LifeTileLine? = cards
        .mapNotNull { c -> nextDue(c, today)?.takeIf { c.statementPence != 0L && it - today in 0..REMIND_DAYS.toLong() }?.let { c to it } }
        .minByOrNull { it.second }
        ?.let { (c, d) -> LifeTileLine("${c.name} due ${if (d == today) "today" else CivilDate.shortLabel(d)}", true) }

    /** Payday's "still to go out": each card due before payday with its statement (not yet Paid). */
    fun bills(cards: List<MoneyCard>, today: Long): List<MoneyBill> = cards.mapNotNull { c ->
        val d = nextDue(c, today) ?: return@mapNotNull null
        val p = c.statementPence?.takeIf { it > 0 } ?: return@mapNotNull null
        MoneyBill(c.name, d, p)
    }
}
