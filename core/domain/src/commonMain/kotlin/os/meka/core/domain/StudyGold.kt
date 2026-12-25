package os.meka.core.domain

/**
 * Walk-through 2026-12-06 A15 (g4b 5): Study drew several gold things at once: the head's "Next: Pivot tables · Module
 * 2: Core skills", "2 sessions a week", "Use 1 h sessions", two gold Start buttons beside a filled gold On pill, and in
 * the lessons "+ Add lesson", "+ Add module", "+ Add lessons" and a gold Cancel. A course page now has one gold: the
 * next session's button in the week card (the session on now, else the first to start); with no session to start,
 * "Use 1 h sessions" when the plan offers it; else nothing. Everything else reads in the strong ink: the next lesson,
 * a behind status, the week's number, a fit to change, a session's "Started" note, the On pills (raised, ringed in the
 * strong ink), the add rows and the page's links (back, Cancel, Done, Restore, Undo).
 */
object StudyPageGold {
    /** What is gold on a course page. */
    enum class Gold { SESSION, FIT, NONE }

    /**
     * The index of the week row whose button is the page's gold: the row on now, else the first with Start; -1 when
     * none. [states] is each row's state as shown (a tap's state over the view's), null for a row with no button.
     */
    fun sessionRow(states: List<StudyWeekState?>): Int {
        val on = states.indexOfFirst { it == StudyWeekState.ON }
        return if (on >= 0) on else states.indexOfFirst { it == StudyWeekState.START }
    }

    /** The page's one gold, given the week's button [states] and whether "Use … sessions" ([fitShown]) is offered. */
    fun gold(states: List<StudyWeekState?>, fitShown: Boolean): Gold = when {
        sessionRow(states) >= 0 -> Gold.SESSION
        fitShown -> Gold.FIT
        else -> Gold.NONE
    }

    /** [sessionRow] by state name ("START", "ON", "DONE"; "" for a row with no button), as the Mac holds them. */
    fun sessionRowNamed(states: List<String>): Int =
        sessionRow(states.map { n -> StudyWeekState.entries.firstOrNull { it.name == n } })

    /** [gold] by state name, as the Mac holds them. */
    fun goldNamed(states: List<String>, fitShown: Boolean): Gold =
        gold(states.map { n -> StudyWeekState.entries.firstOrNull { it.name == n } }, fitShown)

    /** The head's "Next: …" line is never gold ([gold]); once every lesson is done it stays green. */
    const val NEXT_IS_GOLD = false

    /** A behind status ("2 sessions behind") is never gold; on track stays green. */
    const val BEHIND_IS_GOLD = false

    /** The week's number ("2 sessions a week") and a fit that needs a change are never gold. */
    const val PER_WEEK_IS_GOLD = false

    /** A session's "Started 14:05" / "On now" note is never gold beside its button. */
    const val NOTE_IS_GOLD = false

    /** The nudge's and the check-in's On pill is the raised fill ringed in the strong ink, never a gold fill. */
    const val PILL_IS_GOLD = false

    /** "+ Add lesson", "+ Add module", "+ Add lessons" and "+ From a screenshot" are never gold. */
    const val ADD_ROW_IS_GOLD = false

    /** A line turned away (a name not typed, a day too far off) is amber, never gold (week 8, A15). */
    const val WARNING_IS_GOLD = false

    /** The back link, Cancel, Done, Restore and Undo read in the page's ink, never gold. */
    const val LINK_IS_GOLD = false

    /**
     * Found and fixing, week 9, A15 (walk-through 2026-12-20, g08 6, "several gold"): the course page's big progress ring
     * swept in gold beside the week card's gold Start, two golds on one page. The ring says how far along he is; it is
     * not a thing to tap, so it sweeps in the strong ink, as the Goals rows' small rings do ([GoalsPageGold.RING_IS_GOLD]),
     * and the next session's button stays the page's one gold.
     */
    const val RING_IS_GOLD = false

    /** How many gold things a course page draws: the ring (never) and the one lead [gold] picks, if any. */
    fun goldCount(states: List<StudyWeekState?>, fitShown: Boolean): Int =
        (if (RING_IS_GOLD) 1 else 0) + (if (gold(states, fitShown) == Gold.NONE) 0 else 1)
}
