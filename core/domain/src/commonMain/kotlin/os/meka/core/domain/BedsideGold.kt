package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13, g6 1): the **bedside clock** drew five gold things beside its
 * watch face (‹ Back, the alarm, "Open the brief ›", each story's lettered tile). The face and the orb are the clock's
 * own gold; of the words only the card's link ([linkIsGold]) keeps it, and only when there is something to open and it
 * isn't quiet hours. Everything else is in the page's ink: the set alarm in the strong one, no alarm in the faint one.
 *
 * The whole day sprung up from the face keeps its gold to the ring; its way back is in the strong ink (both apps).
 */
object BedsideGold {
    const val BACK_IS_GOLD = false
    const val ALARM_IS_GOLD = false
    /** The news strip's lettered tiles, ▸ and ‹ ›. Barça's own colour stays. */
    const val NEWS_IS_GOLD = false
    /** "Close" / "‹ Clock" over the whole day's ring, and "‹ Clock" over Talk. */
    const val SHEET_BACK_IS_GOLD = false

    /** "Open the brief ›" / "See tomorrow ›": the clock's one gold line, dimmed with everything else in quiet hours. */
    fun linkIsGold(opens: BedsideOpens?, dim: Boolean): Boolean = opens != null && !dim

    /** Whether anything beside the link is gold: never. */
    fun anyGoldBesideLink(): Boolean = BACK_IS_GOLD || ALARM_IS_GOLD || NEWS_IS_GOLD || SHEET_BACK_IS_GOLD
}
