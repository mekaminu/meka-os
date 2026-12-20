package os.meka.core.domain

/**
 * Money: the payment sheet (Meka 2026-10-26 23:18, two screenshots: tapping a payment opened an unthemed white dropdown
 * with near-invisible light text). A tap on a payment now opens the mockup's sheet (docs/design/money, Main.dc.html):
 * the payee and amount, the day and account, category chips (the ones he uses most first, his own choices before the
 * rest, Income and Transfers last), then Need · Shared · Always shared · Side hustle as toggles and Done. Picking a category
 * puts every payment from that payee in it, past and future (the rule [Money.setCategory] already keeps), and says
 * "Moved 14 payments from News ON The to Shopping" with Undo. Both apps draw the sheet from here.
 */
object MoneyPaymentSheet {
    const val CATEGORY_LABEL = "CATEGORY"
    const val MARKS_LABEL = "MARK IT"
    const val DONE = "Done"
    const val SHARED = "Shared"
    const val ALWAYS_SHARED = "Always shared"
    const val SIDE_HUSTLE = "Side hustle"

    /** Categories that aren't spending sit at the end of the chips, whatever their use. */
    private val LAST = setOf(MoneyCategory.INCOME.key, MoneyCategory.TRANSFERS.key)

    /**
     * Every category's key in chip order: the ones he has picked himself for a payee ([taught]) first, then the rest;
     * within each, the most used ([use]: how many of his payments are in it) first, ties in the usual order; Income and
     * Transfers always last.
     */
    fun order(use: Map<String, Int>, taught: Set<String>, own: List<MoneyOwnCategory> = emptyList()): List<String> {
        // His own categories lead, the most used first (then the oldest).
        val mine = own.withIndex().sortedWith(compareByDescending<IndexedValue<MoneyOwnCategory>> { use[it.value.key] ?: 0 }.thenBy { it.index })
            .map { it.value.key }
        val all = MoneyCategory.entries.map { it.key }
        val index = all.withIndex().associate { (i, k) -> k to i }
        val spend = all.filter { it !in LAST }.sortedWith(
            compareBy<String> { it !in taught }
                .thenByDescending { use[it] ?: 0 }
                .thenBy { index[it] ?: 0 },
        )
        return mine + spend + all.filter { it in LAST }
    }

    /** The chips for a payment in [current]: [order] (or the usual order before any view has one), its own one lit. */
    fun chips(order: List<String>, current: String, own: List<MoneyOwnCategory> = emptyList()): List<MoneySheetChip> {
        val byId = own.associateBy { it.id }
        val keys = order.ifEmpty { own.map { it.key } + MoneyCategory.entries.map { it.key } }
        return keys.mapNotNull { k ->
            val mine = MoneyOwnCategories.idOf(k)?.let { byId[it] }
            val label = mine?.name ?: MoneyCategory.of(k)?.label ?: return@mapNotNull null
            val on = k == current
            MoneySheetChip(k, label, on, if (on) "$label, chosen" else "Put it in $label", own = mine)
        }
    }

    /**
     * A payment row's grey line on Spending and Latest: "Mon 26 Oct · Groceries · yours · Current account" ([showDay]
     * false leaves the day out). Both apps draw it through [LoneWordGlue.measured] (walk-through 2026-11-15, A15:
     * "Groceries · Current / account" on the cover).
     */
    fun rowLine(row: MoneyTxnRow, showDay: Boolean = true): String = listOfNotNull(
        row.day.takeIf { showDay && it.isNotBlank() }, row.categoryLabel,
        "yours".takeIf { row.taught }, "Business".takeIf { row.business }, "Shared".takeIf { row.shared },
        row.account.takeIf { it.isNotBlank() },
    ).joinToString(" · ")

    /** The longest part of [rowLine] kept whole on screen ("Current account"); a longer name may wrap inside. */
    const val PART_MAX = 18

    /**
     * [rowLine] (or any one of its parts) as drawn: each part kept whole (its date, or an account name up to
     * [PART_MAX]). Both apps lay the line through DotListText with this as its glue, so where it wraps it breaks at a
     * dot and drops it (walk-through 2026-11-22, A22: "Groceries · / Current account" ended a line on the dot).
     */
    fun partsKept(line: String): String = line.split(" · ").joinToString(" · ") { p ->
        val kept = PhraseGlue.kept(p)
        if (p.length <= PART_MAX) kept.replace(" ", LifeTileRules.GLUE) else kept
    }

    /** Under the payee: "Mon 26 Oct · HSBC current". */
    fun sub(row: MoneyTxnRow): String = listOf(row.day, row.account).filter { it.isNotBlank() }.joinToString(" · ")

    /** Under the chips: what picking one does. */
    fun ruleLine(row: MoneyTxnRow): String =
        if (row.taught) "${row.merchant} is always ${row.categoryLabel} · pick another to move every payment from them"
        else "Picking one moves every payment from ${row.merchant}, past and future"

    /** Need (this payee), Shared (this payment), Always shared (every payment to this payee) and Side hustle (this payee). */
    fun toggles(row: MoneyTxnRow): List<MoneySheetToggle> = listOfNotNull(
        // Needs and wants: money in has no need to mark.
        if (row.moneyIn) null else MoneySheetToggle(MoneySheetMark.NEED, MoneyNeeds.NEED, row.need, MoneyNeeds.spoken(row.merchant, row.need)),
        MoneySheetToggle(MoneySheetMark.PAYMENT_SHARED, SHARED, row.shared, if (row.shared) "Shared, on" else "Mark it shared"),
        MoneySheetToggle(MoneySheetMark.PAYEE_SHARED, ALWAYS_SHARED, row.sharedAlways,
            if (row.sharedAlways) "Always shared, on" else "Share every payment to ${row.merchant}"),
        MoneySheetToggle(MoneySheetMark.SIDE_HUSTLE, SIDE_HUSTLE, row.business,
            if (row.business) "Side hustle, on" else "Count ${row.merchant} as the side hustle's"),
    )

    /** The sheet's spoken heading. */
    fun spoken(row: MoneyTxnRow): String = "${row.merchant}, ${row.amount}, ${sub(row)}, ${row.categoryLabel}"

    /** The line after a pick: "Moved 14 payments from News ON The to Shopping", or "Costa Coffee is Eating out from now on". */
    fun movedLine(merchant: String, category: MoneyCategory, count: Int): String = movedLine(merchant, category.label, count)

    /**
     * As above for any category's [label], his own included. With [thisMonth] (how many of the [count] are this month's)
     * the line adds ", 3 this month" when they aren't all, as the category's figures are this month's.
     */
    fun movedLine(merchant: String, label: String, count: Int): String = movedLine(merchant, label, count, null)

    /** As above, saying how many of them are this month's when not all ([thisMonth]; null says nothing). */
    fun movedLine(merchant: String, label: String, count: Int, thisMonth: Int?): String =
        if (count > 1) "Moved $count payments from $merchant to $label" + thisMonthPart(count, thisMonth) else "$merchant is $label from now on"

    /** ", 3 this month" or ", none this month" when only some of [count] payments are this month's; else nothing. */
    fun thisMonthPart(count: Int, thisMonth: Int?): String = when {
        thisMonth == null || thisMonth >= count -> ""
        thisMonth <= 0 -> ", none this month"
        else -> ", $thisMonth this month"
    }
}

/** One category chip on the payment sheet. */
data class MoneySheetChip(
    val key: String, val label: String, val on: Boolean, val spoken: String,
    /** One of his own categories: the chip shows its icon in its colour. */
    val own: MoneyOwnCategory? = null,
)

/** What a toggle on the payment sheet marks. */
enum class MoneySheetMark { PAYMENT_SHARED, PAYEE_SHARED, SIDE_HUSTLE, NEED }

/** One toggle on the payment sheet. */
data class MoneySheetToggle(val mark: MoneySheetMark, val label: String, val on: Boolean, val spoken: String)
