package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13, g9b 12: "gold on Team; no ⓘ"): Your team had a bare title, its
 * help open in two places ("tap one for its day" in the Helpers box, what no helper does at the foot) and gold on Close,
 * the needs-you number, the waiting count, every Open ›, every pill of an unfolded row and Back.
 *
 * It now has the shared page shape: the title with its ⓘ ([info]) and no + Add, as nothing is added here. The page's one
 * gold is **Ask the team…**'s mic. On a helper's own page it is its Open (Review before week 10 A11) while something waits on him, else Resume while
 * it's paused, else nothing. Each helper keeps its own colour on its icon. Both apps draw from here.
 */
object TeamPageRules {
    const val TITLE = TeamRules.TITLE

    /** Close and the Mac's "‹ Your team": the strong ink. */
    const val BACK_IS_GOLD = false

    /** The needs-you tile's number (the page's one count of what waits, week 10 A11): the page's ink, as every page's numbers. */
    const val NUMBER_IS_GOLD = false

    /** A waiting row's "Open ›" and an unfolded helper's Open, Pause and Whole day ›: the strong ink. */
    const val ACTION_IS_GOLD = false

    /**
     * Obi's icon (the helpers list and a waiting row's): the strong ink, not gold (week 9 A15, g17 11: Obi's gold icon
     * showed twice beside the mic). The other helpers keep their own colours.
     */
    const val OBI_ICON_IS_GOLD = false

    /** Ask the team…'s mic: the page's lead. */
    const val MIC_IS_GOLD = true

    /** A helper's page: Review leads while something waits on him. */
    fun reviewIsGold(waits: Boolean): Boolean = waits

    /** A helper's page: Resume leads while it's paused, unless Review does; Pause for today never does. */
    fun resumeIsGold(paused: Boolean, waits: Boolean): Boolean = paused && !waits

    /** The last paragraph, always: what no helper ever does by itself. */
    const val RULE = "No helper sends messages, pays or trades by itself."

    /** Where a trade is answered, as the ⓘ says it (the longer [TeamRules.KESTREL_FOOT] is Kestrel's own page's). */
    const val TRADE = "Answer trades in Needs you, with your fingerprint."

    /**
     * What the ⓘ unfolds, three short paragraphs (week 9 A12, g17 12: it was five): what a tap on a helper shows and what
     * the Waiting on you box is (only while it's there, [waiting]); what can be paused and for how long; where a trade
     * is answered, then [RULE]. At most [LifePageRules.INFO_MAX_WORDS] words.
     */
    fun info(waiting: Boolean, mac: Boolean): String {
        val tap = if (mac) "Click" else "Tap"
        return listOf(
            listOfNotNull(
                "$tap a helper for its last three things, or Whole day for its log.",
                "${TeamSimplerRules.WAITING} holds only what needs you. $tap a row to go to it.".takeIf { waiting },
            ).joinToString(" "),
            "Obi, Inbox and Money can be paused till midnight; your reminders still come.",
            "$TRADE $RULE",
        ).joinToString(LifePageRules.PARAGRAPH)
    }
}
