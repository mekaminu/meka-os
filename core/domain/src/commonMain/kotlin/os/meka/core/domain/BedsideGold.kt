package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13, g6 1): the **bedside clock** drew five gold things beside its
 * watch face (‹ Back, the alarm, "Open the brief ›", each story's lettered tile). The face and the orb are the clock's
 * own gold; of the words only the card's link ([linkIsGold]) keeps it, and only when there is something to open and it
 * isn't quiet hours. Everything else is in the page's ink: the set alarm in the strong one, no alarm in the faint one.
 *
 * The whole day sprung up from the face keeps its gold to the ring; its way back is in the strong ink (both apps).
 *
 * Found and fixing, week 9, A15 (walk-through 2026-12-20, g11 3: "Bedside three gold; ring all gold"): the stand's face
 * drew its whole ring in the brass, the clock and the day on it alike, so with the orb and the link the clock read as
 * all gold. The face's brass is now the clock only, its rim, markers, hands and the glow on what's on now (the now
 * mark, as Today's header clock: [TodayGold.CLOCK_IS_NOW_MARK]); the day it carries (the next 12 hours' arcs, the work
 * band, this week's goal arcs and the habit dots) is drawn in the strong ink at the same strengths
 * ([faceDayIsGold] false on the bedside, the stand and the screen saver). Today's own header face is unchanged.
 *
 * Found and fixing, week 10, A9 (walk-through 2026-12-27, g12 1: "three gold things in the evening and morning: the
 * all-gold clock, the link and the orb; the day and empty states still two"): the clock itself now leaves the brass
 * too. On the bedside, the stand and the screen saver its rim, glow, markers, hands, second hand, cap and the glow on
 * what's on now are drawn in the strong ink at the same strengths ([faceClockIsGold] false), so the page's gold is the
 * card's link when there is something to open (the one gold thing to tap, as Today's Up next Done) and Obi's orb, his
 * resting face as on Today ([TodayGold.ORB_IS_OBI]); by day, empty or in quiet hours, the orb alone. Today's header
 * face keeps its brass.
 */
object BedsideGold {
    const val BACK_IS_GOLD = false
    const val ALARM_IS_GOLD = false
    /** The news strip's lettered tiles, ▸ and ‹ ›. Barça's own colour stays. */
    const val NEWS_IS_GOLD = false
    /** "Close" / "‹ Clock" over the whole day's ring, and "‹ Clock" over Talk. */
    const val SHEET_BACK_IS_GOLD = false

    /** The bedside face's day (arcs, work band, goal arcs, habit dots): never gold; the brass is the clock's. */
    const val FACE_DAY_IS_GOLD = false

    /** The bedside face's clock (rim, glow, markers, hands, second hand, cap, the now glow): never gold. */
    const val FACE_CLOCK_IS_GOLD = false

    /** Obi's orb at the bedside: his resting face, in the brass as everywhere. */
    const val ORB_IS_OBI = true

    /** Whether a watch face draws its clock in the brass: Today's does, the bedside clock's doesn't. */
    fun faceClockIsGold(bedside: Boolean): Boolean = !bedside || FACE_CLOCK_IS_GOLD

    /** Whether a watch face draws the day it carries in the brass: Today's does, the bedside clock's doesn't. */
    fun faceDayIsGold(bedside: Boolean): Boolean = !bedside || FACE_DAY_IS_GOLD

    /** "Open the brief ›" / "See tomorrow ›": the clock's one gold line, dimmed with everything else in quiet hours. */
    fun linkIsGold(opens: BedsideOpens?, dim: Boolean): Boolean = opens != null && !dim

    /** Whether anything beside the link is gold: never. */
    fun anyGoldBesideLink(): Boolean = BACK_IS_GOLD || ALARM_IS_GOLD || NEWS_IS_GOLD || SHEET_BACK_IS_GOLD || FACE_DAY_IS_GOLD ||
        FACE_CLOCK_IS_GOLD

    /** How many gold things the clock shows: the orb, and the link when there is something to open out of quiet hours. */
    fun goldCount(opens: BedsideOpens?, dim: Boolean): Int =
        listOf(ORB_IS_OBI, linkIsGold(opens, dim)).count { it } +
            listOf(BACK_IS_GOLD, ALARM_IS_GOLD, NEWS_IS_GOLD, FACE_DAY_IS_GOLD, FACE_CLOCK_IS_GOLD).count { it }
}
