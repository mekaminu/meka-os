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

    /** Whether anything that is never a lead is gold: never. */
    fun anyGoldBesideLead(): Boolean = CHIP_IS_GOLD || FOOT_IS_GOLD || RENEWAL_ADD_IS_GOLD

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
