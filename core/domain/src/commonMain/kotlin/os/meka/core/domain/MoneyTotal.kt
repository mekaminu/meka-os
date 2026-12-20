package os.meka.core.domain

/**
 * Money's mockup check, README item 7 (2026-10-28; mockup `docs/design/money/`, tab Accounts): Accounts opens on one
 * total card as the design draws it — "Across 6 accounts and trading" over the total, large, and one breakdown line
 * ("Cash £5,924 · trading £6,512 · owed on cards £6,686") — in place of the NET WORTH label and its "You have … · you owe
 * …" and set-up sentences. The month-by-month line, the change since last month, "Partial · …" and the Outside these
 * accounts row stay in the same card under it (his features the mockup predates).
 *
 * Built from the [MoneyWorthView] both apps already have, so the Fold and the Mac say the same. Words only; nothing new
 * is stored and no figure is worked out here that net worth doesn't already count.
 */
data class MoneyTotalCard(
    /** "Across 6 accounts and trading", "Across 1 account", "Your money". */
    val head: String,
    /** "£5,750", "−£640"; null while nothing is counted yet (then [empty] says what to do, in a line). */
    val total: String?,
    val negative: Boolean,
    /** "Cash £5,924 · trading £6,512 · owed on cards £6,686 · outside £38,800"; null with nothing counted. */
    val breakdown: String?,
    /** "Add each account's balance to see one total" before anything is counted. */
    val empty: String?,
    val spoken: String,
)

object MoneyTotal {
    const val EMPTY = "Add each account's balance to see one total"
    const val NONE = "Your money"

    /**
     * Found and fixing week 4, A16: with no account at all, "Add each account's balance" spoke about accounts that
     * don't exist; it says what fills the card instead.
     */
    const val NO_ACCOUNTS = "Import a statement or connect your banks, and one total shows here"

    /** "Across 6 accounts and trading", "Across 1 account", "Across trading" (only trading followed). */
    fun head(accounts: Int, trading: Int): String = when {
        accounts == 0 && trading == 0 -> NONE
        accounts == 0 -> "Across trading"
        else -> "Across $accounts account${if (accounts == 1) "" else "s"}" + if (trading > 0) " and trading" else ""
    }

    /**
     * Found and fixing week 9, A1 (g03 16, g04 7): "Across 3 accounts £36,800" counted the £42,000 pension shown under
     * "Outside these accounts" too, so the head named fewer things than the figure held. What he typed outside them is
     * named with the accounts: "Across 3 accounts and 1 thing outside", "Across 3 accounts, trading and 2 things outside".
     */
    fun head(accounts: Int, trading: Int, outside: Int): String {
        if (outside <= 0) return head(accounts, trading)
        val things = "$outside thing${if (outside == 1) "" else "s"} outside"
        val parts = buildList {
            if (accounts > 0) add("$accounts account${if (accounts == 1) "" else "s"}")
            if (trading > 0) add("trading")
        }
        if (parts.isEmpty()) return OUTSIDE_ONLY
        return "Across " + parts.joinToString(", ") + " and " + things
    }

    /**
     * Shown over the total when only what he typed outside his accounts is counted (walk-through A4, 2026-10-30).
     * Walk-through 2026-11-08 A10: it said "Outside these accounts", the same words as the row under it, so the label
     * showed twice and the big figure read as if it were the outside row's own; now the head says what the figure is.
     */
    const val OUTSIDE_ONLY = "Counted so far"

    /**
     * Found and fixing A4 (walk-through 2026-10-30): the head counts only the accounts and cards in the total. With no
     * balance on either account and only a typed pension, it read "Across 2 accounts £42,000"; now "Outside these
     * accounts", and before anything is counted it still says how many accounts there are to fill in.
     */
    fun headFor(w: MoneyWorthView): String {
        if (w.total == null) return head(w.accountCount, w.tradingCount)
        val counted = w.rows.count { (it.kind == MoneyWorth.ACCOUNT || it.kind == MoneyWorth.CARD) && it.amount.isNotEmpty() }
        val typed = w.rows.count { it.kind == MoneyWorth.TYPED }
        if (counted == 0 && w.tradingCount == 0 && typed > 0) return OUTSIDE_ONLY
        return head(counted, w.tradingCount, typed)
    }

    /**
     * The breakdown's parts in the mockup's order; a part shows only when there's something in it. A breakdown of one
     * part only repeats the total ("Outside £42,000" under £42,000, then again on the Outside row), so it's left out.
     */
    fun breakdown(w: MoneyWorthView): String? {
        if (w.total == null) return null
        val parts = mutableListOf<String>()
        val accounts = w.rows.any { it.kind == MoneyWorth.ACCOUNT && it.amount.isNotEmpty() }
        if (accounts) parts += "Cash ${MoneyWorth.signed(w.cashPence)}"
        if (w.tradingCount > 0) parts += "trading ${MoneyWorth.signed(w.tradingPence)}"
        if (w.rows.any { it.kind == MoneyWorth.CARD && it.amount.isNotEmpty() }) parts += "owed on cards ${MoneyRules.fmt(w.cardsOwePence)}"
        if (w.rows.any { it.kind == MoneyWorth.TYPED }) parts += "outside ${MoneyWorth.signed(w.typedPence)}"
        if (parts.size < 2) return null
        return parts.joinToString(" · ").replaceFirstChar { it.uppercase() }
    }

    /** The line while nothing is counted: [EMPTY] with accounts to fill in, [NO_ACCOUNTS] with none. */
    fun emptyLine(w: MoneyWorthView): String = if (w.accountCount == 0 && w.tradingCount == 0) NO_ACCOUNTS else EMPTY

    /** The card; null before Money has a net worth block at all. */
    fun card(w: MoneyWorthView?): MoneyTotalCard? {
        w ?: return null
        val head = headFor(w)
        val line = breakdown(w)
        val spoken = if (w.total != null) {
            "Total ${w.total}, ${head.replaceFirstChar { it.lowercase() }}." + (line?.let { " $it." } ?: "") + (w.missingLine?.let { " $it." } ?: "")
        } else "$head. ${emptyLine(w)}."
        return MoneyTotalCard(head, w.total, w.totalNegative, line, if (w.total == null) emptyLine(w) else null, spoken)
    }
}
