package os.meka.core.domain

/**
 * Found and fixing, week 9, A15 (walk-through 2026-12-20, g17 11, "gold on Autonomy, Team"): What Navilife may do drew
 * every row that runs on its own with a gold dot (six on the Many shot) and, while paused, its header line in gold too;
 * gold read as six things to tap on a page whose rows are settings.
 *
 * The page has **no gold**: it is a page of settings, each row opening its sheet. A row that runs on its own has the
 * success green dot, as Your team's Working dot says a helper is at it; a row that asks first keeps its empty ring and
 * a locked row its tertiary dot. While paused the header says so in the strong ink (it was gold) and the kill switch's
 * row says On. Today's paused line keeps its Resume (Today's own one gold, not this page's).
 *
 * Non-AI and pure; the Fold and the Mac both draw from here.
 */
object AutonomyGold {
    /** A row that Navilife does on its own: the success green dot, never gold. */
    const val ON_ITS_OWN_DOT_IS_GOLD = false

    /** The header line while paused: the strong ink (unpaused it stays the secondary grey). */
    const val PAUSED_LINE_IS_GOLD = false

    /** How many gold things the page shows: none, however many rows are lit or whether it is paused. */
    fun goldCount(lit: Int, paused: Boolean): Int =
        (if (ON_ITS_OWN_DOT_IS_GOLD) lit else 0) + (if (paused && PAUSED_LINE_IS_GOLD) 1 else 0)
}
