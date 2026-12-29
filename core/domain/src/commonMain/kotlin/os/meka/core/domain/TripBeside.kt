package os.meka.core.domain

/**
 * Trip lists beside the approved mockup (docs/design/trip/trip-lists.dc.html; the Sat 31 Oct "screenshot checks against
 * every mockup", 2026-10-30): what the side-by-side render of CI's cover shot showed, shared by the Fold and the Mac so
 * the two can't drift.
 *
 * - Bought and Packed were loose text over bars; in the mockup each is a small card ("Bought" left, "1 of 9" right in
 *   the secondary grey, the bar under them). Money's layout rule (a): nothing floats as loose text.
 * - Obi's chips, Add all · Not now and the Everyone · Me · Kids filters were drawn 48 dp tall (the touch target painted
 *   in full); in the mockup they're slim pills. The pill is now drawn [PILL_DP] high inside the same 48 dp target.
 * - The add field had no button; the mockup's field ends on a gold Add inside it ([ADD]).
 * - Each group was a caps label over loose rows; in the mockup a group is a card: its name in title case, the count
 *   and the chevron on the head, a faint line between the rows. The Fold draws a group as several list items, so each
 *   item knows which piece of the card it is ([piece]): the head rounds the top, the last row the bottom.
 */
object TripBesideRules {
    /** A slim pill's drawn height in dp (inside its 48 dp touch target). */
    const val PILL_DP = 32

    /** Inside a group's card and the Bought / Packed cards, either side, in dp. */
    const val CARD_PAD_DP = 16

    /** The add field's button. */
    const val ADD = "Add"
    const val ADD_DESCRIPTION = "Add it to the list"

    /** Which piece of a group's card a list item is. */
    enum class Piece {
        /** The whole card: a folded or empty group's head. */
        ONLY,

        /** The head of an open group: rounded at the top. */
        FIRST,

        /** A row between: square, with a faint line on top. */
        MIDDLE,

        /** The last row: rounded at the bottom, a faint line on top. */
        LAST;

        val roundTop: Boolean get() = this == ONLY || this == FIRST
        val roundBottom: Boolean get() = this == ONLY || this == LAST
        val lineOnTop: Boolean get() = this == MIDDLE || this == LAST
    }

    /** The piece for the [index]th of [count] items making up one group's card. */
    fun piece(index: Int, count: Int): Piece = when {
        count <= 1 -> Piece.ONLY
        index <= 0 -> Piece.FIRST
        index >= count - 1 -> Piece.LAST
        else -> Piece.MIDDLE
    }

    /**
     * The items one group's card is made of, in order: its head, the group's menu when open under it, then (when the
     * group is open) each row by id, each followed by its sheet when that row's sheet is open ("sheet:<id>").
     */
    fun pieces(open: Boolean, rowIds: List<String>, menuOpen: Boolean, sheetFor: String?): List<String> = buildList {
        add(HEAD)
        if (menuOpen) add(MENU)
        if (open) for (id in rowIds) {
            add(id)
            if (sheetFor == id) add(SHEET + id)
        }
    }

    const val HEAD = "head"
    const val MENU = "menu"
    const val SHEET = "sheet:"

    /** The piece of the card [key] is, among [pieces]; ONLY when it isn't one of them. */
    fun pieceOf(key: String, pieces: List<String>): Piece {
        val at = pieces.indexOf(key)
        return if (at < 0) Piece.ONLY else piece(at, pieces.size)
    }
}

/**
 * Walk-through 2026-12-01 A16 (g6 5): Trip lists had three gold fills on one screen (the add field's Add, Obi's Add all
 * and the picked Everyone filter) plus gold links ("Add who's going and when you leave", "Start from …") and gold
 * suggestion chips. Now the page's one gold button is the add field's [TripBesideRules.ADD]; Obi's Add all is outlined
 * in gold (an offer, still one tap); the picked whose filter is filled in the page's ink; the set-up and start-from
 * links and Obi's chips are written in the page's ink. Week 9 (below) took the rest of the gold off: the countdown, Undo,
 * the tab, the bars and Add all's ring are the strong ink now. Shared by the Fold and the Mac.
 */
object TripPageGold {
    /** Whether the action labelled [label] is the page's one filled gold button. */
    fun gold(label: String): Boolean = label == TripBesideRules.ADD

    /** Whether [label] is outlined (Obi's offer beside the one gold button), not filled; its ring is [OUTLINE_IS_GOLD]. */
    fun outlined(label: String): Boolean = label == TripSuggestRules.ADD_ALL

    /** The links and pills written or filled in the page's ink: none is [gold] or [outlined]. */
    val INK: List<String> = listOf(TripListRules.SET_UP, TripSuggestRules.NOT_NOW) + TripWho.entries.map { it.label }

    /*
     * Found and fixing, week 9, A15 (walk-through 2026-12-20, g19 7, "gold inconsistent"): beside the one gold Add, the
     * page still drew "‹ Trips", the lit countdown, the picked tab's name, both progress bars, Obi's outlined Add all,
     * "Save as a template", "+ Group", every Undo, a picked person in the who's-going sheet and each refused line in gold. Add stays
     * the page's one gold; the rest below is the strong ink, and a refused line the calendar's amber (as Kids and Study).
     * Obi's small orb on his offer stays brass (Obi's mark, as on Today), and a group lit while a row is dragged over it
     * stays brass while held (as the Day list's landing ring).
     */

    /** "‹ Trips", the page's way back: the strong ink, as every page's Close. */
    const val CLOSE_IS_GOLD = false
    /** "7 days to go" when the trip is soon: the strong ink (it says soon; it isn't a button). */
    const val COUNTDOWN_IS_GOLD = false
    /** The picked tab's name, on its raised pill. */
    const val TAB_IS_GOLD = false
    /** Bought's and Packed's bars. */
    const val BAR_IS_GOLD = false
    /** The ring round Obi's [outlined] Add all, and its words. */
    const val OUTLINE_IS_GOLD = false
    /** "Save as a template" and the template picker's chosen row. */
    const val SAVE_IS_GOLD = false
    /** Undo after a change, and a moved or copied row's Undo. */
    const val UNDO_IS_GOLD = false
    /** A person ticked as going in the header's sheet: filled in the strong ink. */
    const val GOING_IS_GOLD = false
    /** "+ Group" under a tab's groups, as Study's add rows. */
    const val ADD_GROUP_IS_GOLD = false
    /** A refused line (a leave time not read, a template with nothing to save): amber, never gold. */
    const val WARNING_IS_GOLD = false

    /*
     * Found and fixing, week 10, A9 (walk-through 2026-12-27, g21 5): Obi's suggestion card was still ringed in gold
     * (a faint brass edge round the whole card) and the who's-going sheet ended on a gold Close (Done on the Mac), so the
     * pack and going shots showed two or three gold things beside Add. The card's edge is the page's hairline and the
     * sheet's Close the strong ink. Obi's small orb on the card stays brass: it is his mark (as on Today), not an action.
     */

    /** The edge round Obi's suggestion card: the hairline, as every card's. */
    const val SUGGEST_RING_IS_GOLD = false
    /** Close (Done on the Mac) on the header's who's-going sheet: the strong ink, as every page's Close. */
    const val SHEET_CLOSE_IS_GOLD = false
    /** Obi's small orb on his suggestion card: his mark, brass on every page; not counted as a gold action. */
    const val ORB_IS_BRASS = true

    /** How many gold things the page draws besides the add field's [TripBesideRules.ADD]. */
    fun goldBesideAdd(): Int = listOf(
        CLOSE_IS_GOLD, COUNTDOWN_IS_GOLD, TAB_IS_GOLD, BAR_IS_GOLD, OUTLINE_IS_GOLD, SAVE_IS_GOLD, UNDO_IS_GOLD,
        GOING_IS_GOLD, ADD_GROUP_IS_GOLD, WARNING_IS_GOLD, SUGGEST_RING_IS_GOLD, SHEET_CLOSE_IS_GOLD,
    ).count { it }
}
