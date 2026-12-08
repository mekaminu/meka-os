package os.meka.core.domain

/**
 * Walk-through 2026-12-06 A15 (g2a 8, g2b 4): Money's Plan drew gold all over Obi's money check, above the tab's one gold
 * button ([MoneyPlanLayout.lead]): the brass-bordered head card, its "OBI'S MONEY CHECK" label, "Ask Obi to look again",
 * each idea's lit figure ("£132 over", "£58 over"), the idea's step ("Set a cap"), "1 more ›" and "Show them again".
 * Obi's money check now reads in the page's ink: the head is a plain Money card under a grey label, a lit figure is the
 * strong ink (an unlit one stays grey, so the difference still shows), the idea's step is a pill in the strong ink like
 * Remind me, and the card's links are in the page's ink. Plan's one gold stays its lead button.
 */
object MoneyCheckGold {
    /** The head card is a plain Money card, never brass-bordered or brass-tinted. */
    const val CARD_IS_GOLD = false

    /** "OBI'S MONEY CHECK" is a grey label like every other card's, never gold. */
    const val HEAD_IS_GOLD = false

    /** An idea's lit figure ("£132 over", "£300 a year") is the strong ink; an unlit one stays grey. Never gold. */
    const val FIGURE_IS_GOLD = false

    /** An idea's step ("Set a cap") is a pill in the strong ink beside Remind me, never gold. */
    const val ACT_IS_GOLD = false

    /** "Ask Obi to look again", "1 more ›" and "Show them again" read in the page's ink, never gold. */
    const val LINK_IS_GOLD = false

    /** Whether anything on Obi's money check is gold: never, so Plan's lead button is its one gold. */
    fun anyGold(): Boolean = CARD_IS_GOLD || HEAD_IS_GOLD || FIGURE_IS_GOLD || ACT_IS_GOLD || LINK_IS_GOLD
}
