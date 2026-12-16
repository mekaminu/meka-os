package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13, g9a 12: "AI settings: gold three-line status; nine-paragraph
 * off state"): while the AI couldn't answer, Settings listed what all eight features do instead, open under a gold line.
 * That list is help, so it is behind an ⓘ on the row ([AiFeatureRules.INFO_TITLE]), as each feature's own line already is.
 *
 * Nothing on the row is gold: a status that needs a look (not answering, most of the budget used) is the calendar's amber
 * and the month's bars are in ink, since neither is something to tap. Both apps draw from here.
 */
object AiGold {
    /** "Not answering · its key stopped working…", "… most of the month's budget used": amber, not gold. */
    const val WARNING_IS_GOLD = false
    /** This month by feature: each feature's share. */
    const val BAR_IS_GOLD = false
}
