package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13, g4b 4: "Study's five-line plan paragraph"): a course page's
 * help, all behind the title's ⓘ on both apps. The plan card held the sum of the times picked, what is suggested and
 * Obi's spare sessions in five lines over the Next 7 days that show the same lessons, and the page ended on how to hold
 * and drag. The card now says how the plan stands in a line. Pure; nothing stored.
 */
object StudyPageRules {
    /** What the plan does with a finish date and his times. */
    const val PLAN_HELP = "Pick a finish date and when you can study: Navilife works out the sessions a week and suggests " +
        "lessons for them, in course order. A day you pick for a lesson stays as you set it."

    /** A course with nothing in it yet: its field is open on the page. */
    const val OUTLINE_HELP = "Paste the course outline: its modules and lessons, and how long each takes if it says. " +
        "Then you can plan when to finish."

    /** Changing a lesson or a module by hand, on the Fold and on the Mac. */
    const val HOLD_HELP = "${StudyRules.HOLD_NOTE} ${StudyRules.NOTE}"
    const val HOLD_HELP_MAC = "Right-click a lesson or a module to rename, move or delete it; drag one onto another to " +
        "change the order. ${StudyRules.NOTE}"

    /**
     * The ⓘ's words for [c] with its [plan] as shown: how the plan works, then his own sums (what his times give and what
     * is suggested) while the plan card is on the page, then changing lessons by hand. An empty course says how to fill it.
     */
    fun info(c: StudyCourseView, plan: StudyPlanView, mac: Boolean): String {
        if (c.total == 0) return OUTLINE_HELP
        val planned = !c.allDone
        return listOfNotNull(
            PLAN_HELP.takeIf { planned },
            plan.how.takeIf { planned },
            // A paragraph of its own: after the sum it read "you need 2. 5 lessons suggested…", as 2.5.
            c.suggested?.takeIf { planned }?.let { if (it.endsWith(".")) it else "$it." },
            if (mac) HOLD_HELP_MAC else HOLD_HELP,
        ).joinToString(LifePageRules.PARAGRAPH)
    }
}
