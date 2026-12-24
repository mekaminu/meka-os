package os.meka.core.domain

/**
 * Found and fixing, week 9, A15 (g05 2): a money goal's sheet wore about four gold things at once: the "up to date with
 * its balance on …" line, the followed account's chip ("Savings ✓"), its tick and the gold Done. Following an account is
 * a state, not a move to make; the sheet keeps one gold thing to tap, Done:
 *  - the line saying which account it follows is the strong ink ([FOLLOWS_LINE_IS_GOLD]);
 *  - the followed account's chip is the strong ink on the raised fill, ringed in the strong ink ([PICKED_CHIP_IS_GOLD]);
 *    the others stay the secondary grey;
 *  - Done is the one gold ([DONE_IS_GOLD]).
 * Shared by the Fold and the Mac. Non-AI, pure, unit-tested.
 */
object MoneyGoalSheetGold {
    const val FOLLOWS_LINE_IS_GOLD = false
    const val PICKED_CHIP_IS_GOLD = false
    const val DONE_IS_GOLD = true

    /** How many gold things a goal's sheet draws for [row]: Done, and nothing else, whatever it follows. */
    fun goldCount(row: MoneyGoalRow): Int =
        (if (row.follows != null && FOLLOWS_LINE_IS_GOLD) 1 else 0) +
            (if (PICKED_CHIP_IS_GOLD) row.choices.count { it.picked } else 0) +
            (if (DONE_IS_GOLD) 1 else 0)
}
