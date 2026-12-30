package os.meka.core.domain

/** The cards on Today's face, for [TodayCardFill]. */
enum class TodayCard { TILE, HABIT_CHIP, FASTING, UP_NEXT, NEXT_EVENT, EVENING, MOTION, MAIL_MOMENT, HABITS }

/** A card's fill: the theme's surface (white in Light) or its raised surface (the step-up grey). */
enum class CardFill { SURFACE, RAISED }

/**
 * Found and fixing, week 9, A15 (walk-through 2026-12-20, g09 11): light Today drew three fills at once: the off-white
 * page, white for the header tiles, the habit chips and the fasting card, and the raised grey for Up next, the next
 * event, This evening, the motion card and the mail moment, so the face read as a patchwork. In Light every card on
 * Today is now the one white surface on the page, each with its 1 dp edge (the look's card edge), so there are two
 * fills: the page and the cards.
 *
 * Dark keeps its approved look: Up next and the cards under it step up to the raised surface, which is how a card is
 * told from the near-black page there. Non-AI and pure; the Fold and the Mac both draw from here.
 */
object TodayCardFill {
    /** In Light, every Today card is the surface (was: Up next and its siblings the raised grey). */
    const val LIGHT_CARDS_ARE_ONE_FILL = true

    private val RAISED_IN_DARK = setOf(TodayCard.UP_NEXT, TodayCard.NEXT_EVENT, TodayCard.EVENING, TodayCard.MOTION, TodayCard.MAIL_MOMENT, TodayCard.HABITS)

    /** The fill [card] draws in the theme ([dark]). */
    fun fill(card: TodayCard, dark: Boolean): CardFill =
        if (card in RAISED_IN_DARK && (dark || !LIGHT_CARDS_ARE_ONE_FILL)) CardFill.RAISED else CardFill.SURFACE

    /** How many different card fills Today shows with [cards] on it: one in Light. */
    fun fills(cards: List<TodayCard>, dark: Boolean): Int = cards.map { fill(it, dark) }.distinct().size

    /** [fills] for every card Today can show. */
    fun allFills(dark: Boolean): Int = fills(TodayCard.entries.toList(), dark)
}
