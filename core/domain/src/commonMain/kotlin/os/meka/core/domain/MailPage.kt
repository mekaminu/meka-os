package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13, g7a 12: "Mail opens with a help paragraph; no ⓘ"): the Mail
 * page's help, all behind the title's ⓘ on both apps. It opened on four lines of it on the closed Fold, the empty card
 * told him to tap the two buttons under it, and Chase waits with nobody on it held another four lines. The page now
 * starts with what stands and what he can set. Pure; nothing stored.
 */
object MailPageRules {
    /**
     * Connecting, and what an account's Label is for (walk-through week 10, A5, g03 4: "Personal, or Business, the work mail
     * Protected time can hold till morning." read as a garbled list).
     */
    const val ACCOUNTS_HELP = "Connect Gmail or Outlook once for each account you use. Give each account a Label: Personal " +
        "or Business. Protected time can hold Business mail till morning."

    /**
     * The ⓘ's words: what Navilife does with mail and never does, the accounts, then, once Autopilot runs (so Chase waits
     * is on the page), when a chase is offered. [view] is null while the accounts load or can't be read.
     */
    fun info(view: MailAccountsView?): String =
        listOfNotNull(MailAccountRules.HEADER, ACCOUNTS_HELP, FollowUpWaitsRules.HELP.takeIf { view?.autopilot != null })
            .joinToString(LifePageRules.PARAGRAPH)
}
