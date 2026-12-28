package os.meka.core.domain

/** Which group's lead button is Needs you's one gold, top to bottom (walk-through 2026-12-06 A15). */
enum class NeedsYouPageLead { DECIDE, FYI, MAIL }

/**
 * Walk-through 2026-12-06 A15 (g1a 2, g1b 2): outside To decide, Needs you still drew gold beside its lead: the chosen
 * filter chip filled in gold, To decide's "At work until 17:30 · 37 held for later ›" in gold words, FYI's filled
 * Clear all once that group opened under To decide's gold answer, Mail's filled Start, and a gold Add on every renewal.
 * The page now keeps one gold, the first open group's lead, top to bottom: To decide's (its first answer, or Go
 * through), else FYI's Clear all, else Mail's Start; a lead below it is outlined in the strong ink. The chosen chip is
 * filled with the strong ink (its words in the page colour), the held-for-later line and a renewal's Add read in the
 * strong ink.
 */
object NeedsYouPageGold {
    /** The chosen filter chip: filled with the strong ink, not gold. */
    const val CHIP_IS_GOLD = false

    /** To decide's foot, "… · 37 held for later ›": the strong ink. */
    const val FOOT_IS_GOLD = false

    /** A renewal read from mail: its Add in the strong ink (Not needed and Wait stay quiet). */
    const val RENEWAL_ADD_IS_GOLD = false

    /**
     * Week 10 A9 slice 2 (walk-through 2026-12-27, g01 1, g02 8): beside Mail's gold Start the box drew four more gold
     * things: its envelope tile and its "6" count (the other groups' counts are blue, red or grey), the current page's
     * bar and the live ›, a chat's initials, and Undo on the bar. Mail's tile and count now read in the strong ink, the
     * pager's bar and arrows in the strong ink, initials in the secondary ink, and Needs you's Undo in the strong ink.
     */
    const val MAIL_GROUP_INK_IS_GOLD = false

    /** The pager under a long group: the current page's bar and a live ‹ › in the strong ink. */
    const val PAGER_IS_GOLD = false

    /** A chat's or sender's initials in their circle: the secondary ink. */
    const val INITIALS_ARE_GOLD = false

    /** Undo on Needs you's bar: the strong ink. */
    const val UNDO_IS_GOLD = false

    /**
     * Week 10 A9 slice 3 (walk-through 2026-12-27, g02 8): an opened chat's Reply was filled gold beside the page's lead
     * (Start, Go through or Clear all). A row's answers are never a lead, as on a mail row ([MailRowActionRules]): Reply
     * is the strong ink in the strong weight on its pill, first of Reply · Done · Later · Task; the rest stay plain.
     * The Mac's Undo on Needs you reads in the strong ink too ([UNDO_IS_GOLD]), as the Fold's already does.
     */
    const val CHAT_REPLY_IS_GOLD = false

    /** Whether anything that is never a lead is gold: never. */
    fun anyGoldBesideLead(): Boolean = CHIP_IS_GOLD || FOOT_IS_GOLD || RENEWAL_ADD_IS_GOLD ||
        MAIL_GROUP_INK_IS_GOLD || PAGER_IS_GOLD || INITIALS_ARE_GOLD || UNDO_IS_GOLD || CHAT_REPLY_IS_GOLD

    /**
     * The one lead that is gold: the first open group, top to bottom, that has one. [decideLeads] when To decide is open
     * with something to answer or go through, [fyiLeads] when FYI is open with chats to clear, [mailLeads] when Mail to
     * answer is open with the ten-minute inbox due. Null when none is open.
     */
    fun lead(decideLeads: Boolean, fyiLeads: Boolean, mailLeads: Boolean): NeedsYouPageLead? = when {
        decideLeads -> NeedsYouPageLead.DECIDE
        fyiLeads -> NeedsYouPageLead.FYI
        mailLeads -> NeedsYouPageLead.MAIL
        else -> null
    }

    /** Whether [group]'s lead is the page's gold, given [lead]. */
    fun isGold(lead: NeedsYouPageLead?, group: NeedsYouPageLead): Boolean = lead == group
}
