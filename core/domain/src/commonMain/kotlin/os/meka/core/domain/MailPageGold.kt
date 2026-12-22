package os.meka.core.domain

/**
 * Walk-through 2026-12-06 A15 (mail finding 7): connected Mail drew gold Close, Review, Undo, Reconnect, Connect Gmail,
 * Connect Outlook (both outlined) and Refresh at once, with gold text links (Show more, Keep, Unsubscribe, Open page,
 * the audit's "In Money" places) and gold state lines besides. Mail now keeps one gold, its lead, top to bottom:
 *  - nothing connected: the filled first Connect ([MailConnect.gold]);
 *  - else the first account whose sign-in ended (or ends today): its Reconnect;
 *  - else the first account whose clean-up plan waits on him: its Approve;
 *  - else nothing on the page is gold: a calm page with nothing to fix.
 * Everything else, the outlined Connects included, reads in the strong ink.
 */
object MailPageGold {
    /** Close at the top: the strong ink. */
    const val CLOSE_IS_GOLD = false

    /** Every Undo (a tidy's, the chase-wait change's, the clean-up's) and Refresh: the strong ink. */
    const val UNDO_IS_GOLD = false
    const val REFRESH_IS_GOLD = false

    /** Week 9, A7 (g02 5): the offline card's Try again, the page's one gold while the accounts can't be read. */
    const val TRY_AGAIN_IS_GOLD = true

    /** Life audit's Review / Hide: the strong ink on its pill. */
    const val REVIEW_IS_GOLD = false

    /** A Connect that isn't the page's lead: outlined, its word and edge in the strong ink. */
    const val OUTLINED_CONNECT_IS_GOLD = false

    /** Text actions inside a card (Show more, Keep, Unsubscribe, Open page, a rule's action): the strong ink. */
    const val LINKS_ARE_GOLD = false

    /** State lines (the replies line, "ends today", a tidy's or sender's outcome, the audit's places): the strong ink. */
    const val STATES_ARE_GOLD = false

    const val NONE = ""
    const val CONNECT = "connect"
    const val RECONNECT = "reconnect"
    const val APPROVE = "approve"

    /** Which kind of thing leads the page ([CONNECT], [RECONNECT], [APPROVE] or [NONE]). */
    fun leadKind(v: MailAccountsView): String = when {
        v.rows.isEmpty() -> if (v.connects.any { it.gold }) CONNECT else NONE
        v.rows.any { it.needsReconnect } -> RECONNECT
        v.rows.any { it.backlog?.approveId != null } -> APPROVE
        else -> NONE
    }

    /** The account row whose Reconnect or Approve leads, or -1 when the lead isn't an account's. */
    fun leadRow(v: MailAccountsView): Int = when (leadKind(v)) {
        RECONNECT -> v.rows.indexOfFirst { it.needsReconnect }
        APPROVE -> v.rows.indexOfFirst { it.backlog?.approveId != null }
        else -> -1
    }

    /** Whether account [row]'s Reconnect is the page's gold. */
    fun reconnectIsGold(v: MailAccountsView, row: Int): Boolean = leadKind(v) == RECONNECT && leadRow(v) == row

    /** Whether account [row]'s Approve is the page's gold. */
    fun approveIsGold(v: MailAccountsView, row: Int): Boolean = leadKind(v) == APPROVE && leadRow(v) == row

    /** Whether [c] is drawn filled gold: only the first Connect with nothing connected. */
    fun connectIsGold(v: MailAccountsView, c: MailConnect): Boolean = leadKind(v) == CONNECT && c.gold

    /** How many gold things the page draws (0 or 1). */
    fun goldCount(v: MailAccountsView): Int = if (leadKind(v) == NONE) 0 else 1

    /** Whether anything beside the lead is gold: never. */
    fun anyGoldBesideLead(): Boolean =
        CLOSE_IS_GOLD || UNDO_IS_GOLD || REFRESH_IS_GOLD || REVIEW_IS_GOLD || OUTLINED_CONNECT_IS_GOLD || LINKS_ARE_GOLD ||
            STATES_ARE_GOLD
}
