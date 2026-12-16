package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13, g2a 8): **a payment's sheet, its New category form and the
 * sorter** drew the chosen category, every mark switched on, money in, a refused line and Undo in gold over a gold Done,
 * and the form's Create was a second gold button above it. Now the sheet has one gold thing, the one to do next: Create
 * once the new category has a name ([createIsGold]), else Done ([doneIsGold]).
 *
 * The chosen category and the marks switched on are the raised fill ringed in the strong ink, as Money's other chips; the
 * rest is in ink. Both apps draw from here.
 */
object MoneyPaymentGold {
    /** The category it's in, and Shared, Always shared, Side hustle or Need when on. */
    const val CHIP_IS_GOLD = false
    /** Money in's "+£2,450.00": the strong ink, the "+" says it, as on Spending's rows. */
    const val MONEY_IN_IS_GOLD = false
    /** Undo beside "Moved 2 payments from …". */
    const val LINK_IS_GOLD = false

    /** The form's Create: the lead once the form is open ([making]) and [name] can be kept. */
    fun createIsGold(making: Boolean, name: String): Boolean = making && MoneyOwnCategories.clean(name) != null

    /** Done, on the sheet and the sorter: the lead whenever Create isn't. */
    fun doneIsGold(making: Boolean, name: String): Boolean = !createIsGold(making, name)

    /** Whether anything but the lead is gold: never. */
    fun anyGoldBesideLead(): Boolean = CHIP_IS_GOLD || MONEY_IN_IS_GOLD || LINK_IS_GOLD
}
