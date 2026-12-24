package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13, g4b 4: "Study's five-line plan paragraph"): a course page's
 * help, all behind the title's ⓘ on both apps. The plan card held the sum of the times picked, what is suggested and
 * Obi's spare sessions in five lines over the Next 7 days that show the same lessons, and the page ended on how to hold
 * and drag. The card now says how the plan stands in a line. Pure; nothing stored.
 */
object StudyPageRules {
    /** What the plan does with a finish date and his times (week 9 A12, g08 5: said in one sentence). */
    const val PLAN_HELP = "Navilife suggests lessons for your study times, in course order."

    /** A course with nothing in it yet: its field is open on the page. */
    const val OUTLINE_HELP = "Paste the course outline: its modules and lessons, and how long each takes if it says. " +
        "Then you can plan when to finish."

    /** Changing a lesson or a module by hand, on the Fold and on the Mac. */
    const val HOLD_HELP = "Hold a lesson or module to rename, move or delete it; drag ≡ to reorder."
    const val HOLD_HELP_MAC = "Right-click a lesson or module to rename, move or delete it; drag to reorder."

    /**
     * The ⓘ's words for [c] with its [plan] as shown (week 8, A15: the page's help, behind the title's ⓘ; week 9 A12,
     * g08 5: it ran to four paragraphs). Now two short ones within [LifePageRules.INFO_MAX_WORDS]: how the plan works and
     * what his times give while the plan card is on the page; then what is suggested, without its days (This week's
     * rows) or the sentence on lessons that run past a session (the card's "Use 1 h sessions to fit every lesson" says
     * that), and changing lessons by hand. An empty course says how to fill it.
     */
    fun info(c: StudyCourseView, plan: StudyPlanView, mac: Boolean): String {
        if (c.total == 0) return OUTLINE_HELP
        val planned = !c.allDone
        // The over-run sentence follows the suggestion's line after ". " ([StudyAutoRules.line]), and the days it names
        // are This week's rows: "5 lessons suggested for your next 3 sessions, from your calendar."
        val suggested = c.suggested?.takeIf { planned }?.substringBefore(". ")?.split(" · ")
            ?.let { p -> if (p.size == 3) "${p[0]}, ${p[2]}" else p.joinToString(" · ") }
            ?.let { if (it.endsWith(".")) it else "$it." }
        return listOf(
            listOfNotNull(PLAN_HELP.takeIf { planned }, plan.how.takeIf { planned }),
            listOfNotNull(suggested, if (mac) HOLD_HELP_MAC else HOLD_HELP),
        ).filter { it.isNotEmpty() }.joinToString(LifePageRules.PARAGRAPH) { it.joinToString(" ") }
    }
}
