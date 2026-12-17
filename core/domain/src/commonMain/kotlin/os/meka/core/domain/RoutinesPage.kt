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
     * changes (only with one that can), what Run now and the switch do, then the rule.
     */
    fun pageInfo(d: RoutineDetail, mac: Boolean): String {
        val tap = if (mac) "Click" else "Tap"
        return listOfNotNull(
            ("$tap a step's label to change it between Just show, Asks you and Obi does it. Obi does it is offered only where " +
                "Navilife already acts by itself.").takeIf { d.steps.any { it.nextCode != null } },
            "${RoutineRules.RUN_NOW} starts it straight away. It also starts by itself at its time while its switch is on.".takeIf { d.steps.isNotEmpty() },
            RoutineRules.RULE_LINE,
        ).joinToString(LifePageRules.PARAGRAPH)
    }

    /** + Add steps back to its outline while a run waits on him, when Carry on is the page's one gold ([RoutinesGold]). */
    fun quietAdd(runsGoing: Int): Boolean = !RoutinesGold.leadIsNew(runsGoing)
}
