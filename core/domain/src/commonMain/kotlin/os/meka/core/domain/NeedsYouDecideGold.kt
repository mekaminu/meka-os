package os.meka.core.domain

/**
 * Walk-through 2026-12-06 A15 (g1a 2, g1b 2): To decide kept one *filled* gold answer (`NeedsYouGroupRules.decisionGold`)
 * but drew every other answer outlined in gold with gold words (a second card's Add or Approve, the stack's Done →,
 * From your lists' Go through), a request's Change in gold, the stack's "To a day…" in gold and, on the Booked… sheet,
 * gold day and time chips and a gold Close beside the gold Save. The test counted only filled buttons, so it passed.
 * Each screen now keeps one gold, its lead (the first answer, or Save on the sheet); the rest read in the strong ink.
 */
object NeedsYouDecideGold {
    /** An answer after the first: outlined in the strong ink with its words in the strong ink, not gold. */
    const val OUTLINE_IS_GOLD = false

    /** A request card's Change: its words in the strong ink. */
    const val CHANGE_IS_GOLD = false

    /** The stack's "To a day…" under an overdue or due-today card: the strong ink. */
    const val TO_DAY_IS_GOLD = false

    /** Booked…'s sheet: Close in the strong ink. */
    const val SHEET_CLOSE_IS_GOLD = false

    /** Booked…'s sheet: a chosen day or time chip is filled with the strong ink (its words in the page colour), not gold. */
    const val SHEET_CHIP_IS_GOLD = false

    /** Booked…'s sheet: Save, once a day is chosen, is the sheet's one gold. */
    const val SHEET_SAVE_IS_GOLD = true

    /**
     * Week 9 A15 (g01 3): a task's, an idea's and date night's 34 dp icon tile drew its stroke in gold, so "I'll work
     * from home" (the one gold answer) sat beside a gold moon. An icon is a kind, never a thing to tap: it is never gold.
     */
    const val ICON_IS_GOLD = false

    /** Each icon tile's ink, shared by the Fold and the Mac; never gold ([ICON_IS_GOLD]). */
    fun iconInk(icon: NeedsYouDecideIcon): DecideIconInk = when (icon) {
        NeedsYouDecideIcon.HOME, NeedsYouDecideIcon.SCHOOL -> DecideIconInk.SUCCESS
        NeedsYouDecideIcon.EVENT, NeedsYouDecideIcon.TRIP, NeedsYouDecideIcon.APPOINTMENT, NeedsYouDecideIcon.SHARE,
        NeedsYouDecideIcon.NIGHT -> DecideIconInk.CALENDAR
        NeedsYouDecideIcon.REMINDER, NeedsYouDecideIcon.RENEWAL, NeedsYouDecideIcon.TRADE, NeedsYouDecideIcon.PAYMENT ->
            DecideIconInk.APPROVAL
        NeedsYouDecideIcon.TASK, NeedsYouDecideIcon.IDEA -> DecideIconInk.STRONG
        NeedsYouDecideIcon.REPLY -> DecideIconInk.SECONDARY
    }

    /** Whether anything beside a screen's lead is gold: never. */
    fun anyGoldBesideLead(): Boolean =
        OUTLINE_IS_GOLD || CHANGE_IS_GOLD || TO_DAY_IS_GOLD || SHEET_CLOSE_IS_GOLD || SHEET_CHIP_IS_GOLD || ICON_IS_GOLD

    /** How many of [answers] To decide answers on one screen are gold: only the first, `NeedsYouGroupRules.decisionGold`. */
    fun goldCount(answers: Int): Int = (0 until answers).count { NeedsYouGroupRules.decisionGold(it) }
}

/** A To decide icon tile's ink ([NeedsYouDecideGold.iconInk]): there is no gold one. */
enum class DecideIconInk { SUCCESS, CALENDAR, APPROVAL, STRONG, SECONDARY }
