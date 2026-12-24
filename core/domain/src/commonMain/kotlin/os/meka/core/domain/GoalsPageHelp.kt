package os.meka.core.domain

/**
 * Found and fixing, week 9, A12 (walk-through 2026-12-20, g06 4: "Goals' help in three places"): the empty page carried a
 * three-line sentence under the title, a three-line caption under Add Gym and a three-line paragraph over + New goal. Each
 * is now one short line at most [LINE_MAX_WORDS], and the goals paragraph is gone: + New goal's own line says what a goal
 * is, and its sheet's note says linking counts it. The Fold and the Mac both read from here.
 */
object GoalsPageHelp {
    /** A line of help on the page, about one line on the closed Fold. */
    const val LINE_MAX_WORDS = 10

    /** Under the title while there is no habit to count yet ([GoalsView.pageLine] is null). */
    const val NO_HABITS_LINE = "Navilife counts the habits you add here."

    /** Under Add Gym. */
    const val GYM_LINE = "Three evening hours a week, booked around your calendar."

    /** Under "Let Navilife book <habit>" for a gym habit made by hand. */
    const val BOOK_OFFER_LINE = "Keeps its streak; sessions booked around your calendar."

    /** The goals section with no goal: nothing but + New goal (its line and sheet carry the help). */
    const val GOALS_EMPTY_HAS_LINE = false
}
