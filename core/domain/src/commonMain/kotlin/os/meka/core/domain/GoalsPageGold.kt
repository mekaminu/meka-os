package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13, the Study import): the import card sits at the top of Goals, and
 * its gold Add stood beside a gold Open Habits ›, + New habit, Add Gym, + New goal, + Add course and every ›, behind line
 * and ring on the page. Goals now keeps one gold thing: **the import card's Add** while a course that can be read waits for
 * his yes, else **+ New habit**. A link that can't be read only closes, so + New habit keeps the gold. Everything else on
 * the page reads in the strong ink; green, red and the greys keep their meaning. What an opened goal or habit unfolds is
 * not covered here. The Fold and the Mac both draw from here.
 */
object GoalsPageGold {
    /** The import card's Add: gold whenever it is there, which is only for a course that can be read. */
    fun importAddIsGold(offer: StudyImportOffer?): Boolean = offer?.ok == true

    /**
     * + New habit: the page's gold unless the import card's Add has it. Never name a core function new…, copy… or init…:
     * Kotlin/Native exports those to Swift as doNew…, so the Mac can't find them.
     */
    fun habitAddIsGold(offer: StudyImportOffer?): Boolean = !importAddIsGold(offer)

    /** The import card's line when the link can't be read. */
    const val REFUSED_IS_GOLD = false

    /** + New goal and + Add course. */
    const val ADD_ROW_IS_GOLD = false

    /** Open Habits ›, See all ›, Add Gym, the booking offer, Workouts' and Sleep's buttons and every ›. */
    const val LINK_IS_GOLD = false

    /** "3 habits behind", "Behind · …", a booked week, a goal's next step, a running fast's line, a streak, the reading pace. */
    const val LINE_IS_GOLD = false

    /** The fasting tile's, a goal's and a course's ring, and a habit's week slots. */
    const val RING_IS_GOLD = false
}
