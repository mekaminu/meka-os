package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13, page shape on **Tomorrow**): the page from Today's Tomorrow card
 * had a bare title, no ⓘ and no way to add to the day it shows (he had to go to the Day list, or ask Obi), and its gold
 * was Close and any fact that needs a look.
 *
 * It now takes the shared page shape: the title with its ⓘ ([info]) and **+ Add, its one gold thing**, opening a sheet
 * with one line ([addSheet]) that puts a task on tomorrow, its time, length and area read from the words as the Day list
 * reads them ([DayListRules.parse]). Close is in ink, and a fact that needs a look (a first train that often runs late,
 * school kit, a last day to cancel, a lesson carried over) is amber, as on Week ahead; Shut down's tomorrow card is the
 * same card. Both apps draw from here.
 */
object TomorrowPageRules {
    const val TITLE = "Tomorrow"
    const val EMPTY = "Nothing planned for tomorrow yet."

    const val ADD_IS_GOLD = true
    const val CLOSE_IS_GOLD = false
    /** A lit fact ([TomorrowFact.lit]): amber, a warning and not the thing to tap. */
    const val WARNING_IS_GOLD = false
    /** The › on Today's Tomorrow card: Today's one gold is Up next's. */
    const val PEEK_IS_GOLD = false
    /**
     * Found and fixing, week 9, A15 (g10 6, "Tomorrow three gold"): the Undo bar's Undo, after an add or a move, was gold
     * beside the gold + Add. It is the strong ink, as Undo is on Car, Kids, Meals and Talk, so + Add stays the one gold.
     */
    const val UNDO_IS_GOLD = false

    /** What + Add opens: one line, the note, Close · Add. */
    val addSheet: GoalAddSheet = GoalAddSheet(
        title = "Add to tomorrow",
        hint = "Book the MOT 14:00 30m",
        spokenHint = "A task for tomorrow",
        note = "A time like 14:00 or a length like 30m is read from the words. Leave them out for any time.",
        addLabel = GoalAddRules.ADD,
    )

    const val MAX_LENGTH = QuickCapture.MAX_TITLE

    /**
     * Found and fixing, week 9, A10 (g10 7): the ⓘ's help card sat one 8 dp page gap over the date's label row, so it
     * read as stuck to "THU 24 DEC" (about 6 dp of air once the label's line was drawn). Open, it now sits [HELP_GAP_DP]
     * over the label row, the page's group rhythm; folded away, the title keeps its usual 8 dp to the label.
     */
    const val HELP_GAP_DP = 16
    /** The page's own spacing between its parts (the Fold's list, the Mac's stack). */
    const val PAGE_GAP_DP = 8

    /** What the open help card keeps under itself so it sits [HELP_GAP_DP] over the date; it folds away with the card. */
    const val HELP_EXTRA_DP = HELP_GAP_DP - PAGE_GAP_DP

    /** The same room where it can't fold with the card (the Mac's stack): nothing while the help is folded away. */
    fun helpExtraDp(infoOpen: Boolean): Int = if (infoOpen) HELP_EXTRA_DP else 0

    /** Add stays dark until the line leaves a task once its time, length and area are read out ("30m" alone isn't one). */
    fun canAdd(text: String): Boolean = DayListRules.parse(text) != null

    /** "Added “Book the MOT” · 30m", on the bar with Undo. */
    fun addedLine(text: String): String? = DayListRules.pasted(text).takeIf { it.isNotEmpty() }?.let { DayListRules.addedLine(it) }

    /** An add that didn't go through, with his words so they aren't lost. */
    fun failedLine(text: String): String = "Couldn't add “${text.trim()}”. Try again."

    /** What the ⓘ says, a paragraph each: what the page holds, then what a row does ([mac]: by click, with no swipe). */
    fun info(mac: Boolean): String = listOf(
        "Everything on tomorrow, in time order. The card on top has the first thing, work, the first train, the weather, " +
            "school, bills and study; what needs a look is in amber.",
        if (mac) "Tick a task when it's done, click its name to change it, or use Move for today or the day after."
        else "Tick a task when it's done, tap its name to change it, or tap Move for today or the day after. " +
            "Swipe right to go back to Today.",
    ).joinToString(LifePageRules.PARAGRAPH)
}
