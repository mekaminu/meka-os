package os.meka.core.domain

/**
 * Routines in the shared page shape (found and fixing, week 8, A15: "+ New" where every other page says + Add, no ⓘ, and
 * the rule and the ideas' help standing open on the list): the title, an ⓘ holding the page's help, and **+ Add**, which
 * opens New routine. The list keeps its routines, starters and ideas, and the one line of how many are on. Pure.
 */
object RoutinesPageRules {
    const val TITLE = RoutineRules.TITLE

    /**
     * What the ⓘ unfolds, a paragraph each and only for what the page shows: what a routine is and how to make one, what
     * a tap on one does ([yours]), the ideas ([ideas]), then the rule (a routine never sends, pays, books or trades).
     */
    fun info(yours: Boolean, ideas: Boolean, mac: Boolean): String {
        val tap = if (mac) "Click" else "Tap"
        return listOfNotNull(
            "A routine is a job Obi repeats for you on the days you choose. + Add makes your own from one sentence, said or typed.",
            "$tap a routine for its steps, when it runs next and how it went last time. Its switch pauses it.".takeIf { yours },
            "$tap an idea from your week to see it in New routine first. Nothing is saved until you ${tap.lowercase()} ${RoutineSentence.SAVE}.".takeIf { ideas },
            RoutineRules.RULE_LINE,
        ).joinToString("\n\n")
    }

    /**
     * What a routine's own page's ⓘ unfolds (its note on the labels stood open under the steps): how a step's label
     * changes (only with one that can) and what Run now and the switch do. Walk-through 2026-12-20 A12 (g15 2: the rule
     * was said four times across Routines): the rule lives behind the list's ⓘ ([info]); here it is said only when the
     * page has nothing else to explain (no steps), so the ⓘ is never empty.
     */
    fun pageInfo(d: RoutineDetail, mac: Boolean): String {
        val tap = if (mac) "Click" else "Tap"
        return listOfNotNull(
            ("$tap a step's label to change it between Just show, Asks you and Obi does it. Obi does it is offered only where " +
                "Navilife already acts by itself.").takeIf { d.steps.any { it.nextCode != null } },
            "${RoutineRules.RUN_NOW} starts it straight away. It also starts by itself at its time while its switch is on.".takeIf { d.steps.isNotEmpty() },
        ).ifEmpty { listOf(RoutineRules.RULE_LINE) }.joinToString(LifePageRules.PARAGRAPH)
    }

    /**
     * Walk-through 2026-12-20 A12 (g15 2): how many times one Routines screen says the rule (never sends, pays, books or
     * trades), counting every line it can show at once. Each screen says it at most once.
     */
    fun ruleSaid(lines: List<String?>): Int = lines.filterNotNull().count { ruleWords.containsMatchIn(it) }

    private val ruleWords = Regex("""\bnever (send|sends|offered)\b""", RegexOption.IGNORE_CASE)

    /**
     * Walk-through 2026-12-20 A11 (g15 4: the routine page's steps and LAST TIME rows sat loose on the page while New
     * routine draws its steps as cards): each step on a routine's own page is its own raised card, as New routine's are
     * (number ring and label pill on the page's surface inside it), and LAST TIME's line and what each step came to sit
     * together in one raised card under the LAST TIME label.
     */
    const val STEPS_IN_CARDS = true
    const val LAST_TIME_IN_CARD = true

    /** The step card's side padding (dp), New routine's; LAST TIME's card is padded [LAST_CARD_PAD_DP] all round. */
    const val STEP_CARD_PAD_DP = 16
    const val LAST_CARD_PAD_DP = 16

    /** LAST TIME's card shows once there's a line to say or a step to list ([RoutineDetail.showsLastTime]). */
    fun lastCardShows(d: RoutineDetail): Boolean = d.showsLastTime || d.lastSteps.isNotEmpty()

    /**
     * Walk-through 2026-12-27 A11 (g17 5): on a routine's own page the Running now card doesn't name the routine again
     * under RUNNING NOW, right below the page's title; on the Routines list, where several can run, it does.
     */
    const val RUN_CARD_NAMED_ON_ITS_PAGE = false

    /** Whether a Running now card names its routine: on the list, yes; on the routine's own page, no. */
    fun runCardNamed(onItsPage: Boolean): Boolean = !onItsPage || RUN_CARD_NAMED_ON_ITS_PAGE

    /** + Add steps back to its outline while a run waits on him, when Carry on is the page's one gold ([RoutinesGold]). */
    fun quietAdd(runsGoing: Int): Boolean = !RoutinesGold.leadIsNew(runsGoing)
}
