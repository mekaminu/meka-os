package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13: help in sentences on Kids): the page closed with a paragraph
 * and each row's sheet with another, and beside the gold + Add its Close, every Paid, All still fit, Undo, a ticked
 * chore's dots, today's ring, what is due and a refused line were gold too. The help is behind the title's ⓘ
 * ([KidsPageRules.INFO]) and the page keeps gold for **+ Add**.
 *
 * A sheet over the page has at most one gold thing. A child's card: what waits for him, his sizes' check first, then the
 * soonest club fee that is due, then Sunday's pocket money ([lead]), else nothing. A fee's own sheet: Paid. A child's
 * chores and pocket money: Paid £8, while there is some to pay. What is due and a refused line are the calendar's amber;
 * the rest is in ink. Both apps draw from here.
 */
object KidsGold {
    const val ADD_IS_GOLD = true
    const val CLOSE_IS_GOLD = false
    /** The kind picked in + Add's sheet. */
    const val CHOICE_IS_GOLD = false
    /** A due check or fee, pocket money still to pay on Sunday, a refused line: amber, not gold. */
    const val WARNING_IS_GOLD = false
    const val UNDO_IS_GOLD = false
    /** A ticked day and the ring round today. */
    const val DOT_IS_GOLD = false

    /** A fee's own sheet: its Paid. */
    const val FEE_SHEET_PAID_IS_GOLD = true

    const val FIT = "fit"
    const val PAY = "pay"

    /** The gold button on a child's card: [FIT], a fee's id behind "fee:", [PAY], or null while nothing waits for him. */
    fun lead(kid: KidCard): String? = when {
        kid.due -> FIT
        kid.fees.any { it.due } -> KidsPageRules.feeKey(kid.fees.filter { it.due }.minBy { it.dueDay }.id)
        kid.money.lit && kid.money.payLabel != null -> PAY
        else -> null
    }

    fun fitIsGold(kid: KidCard): Boolean = lead(kid) == FIT

    fun feePaidIsGold(kid: KidCard, feeId: String): Boolean = lead(kid) == KidsPageRules.feeKey(feeId)

    /** Paid £8, on the child's card or ([moneySheet]) in the sheet of their chores and pocket money alone. */
    fun payIsGold(kid: KidCard, moneySheet: Boolean): Boolean =
        if (moneySheet) kid.money.payLabel != null else lead(kid) == PAY
}
