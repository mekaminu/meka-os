package os.meka.core.domain

/**
 * Found and fixing, week 9, A15 (walk-through 2026-12-20, g18 10, g16 5, g15 9, g14 6, g21 1, g19 7): a page's Close at
 * its top-left was gold on Settings, About you, Health, Family, Appointments, Trips, School, Reading, People, Life admin,
 * Gifts, Errands, Watch, Autonomy, Search and Plan, and in the strong ink on their siblings (Kids, Facts, Car, Voice,
 * Work mode…). Close is the way out, not the thing to do next, so it is never the page's gold: every page and sheet draws
 * it in the one strong ink, and gold stays for the page's own lead (its + Add, Save or switch).
 *
 * The Fold draws every page's top Close through one view that reads [CLOSE_IS_GOLD]; the Mac's pages are sidebar
 * screens with no Close, and its sheets' Close buttons are system buttons in the text ink, never tinted gold.
 */
object PageCloseRules {
    const val LABEL = "Close"

    /** A page's or sheet's Close is never gold. */
    const val CLOSE_IS_GOLD = false

    /** The pages the walk-through found with a gold Close, kept here so the screen tests can open each one. */
    val WAS_GOLD = listOf(
        "Settings", "About you", "Health", "Family", "Appointments", "Trips", "School", "Reading", "People", "Life admin",
        "Gifts", "Errands", "Watch", "Autonomy", "Search", "Plan", "Countdowns",
    )
}
