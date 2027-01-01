package os.meka.core.domain

/** One habit his goals ask of today, as Obi reads it. */
data class GoalDayHabit(val title: String, val list: String, val goal: String, val avoid: Boolean, val done: Boolean, val missed: Boolean)

/** One goal's next task. */
data class GoalDayTask(val title: String, val goal: String, val whenPart: String)

/** What his goals ask of today: the habits by list, each goal's next task, and the first of his Top priorities. */
data class GoalDay(
    val goals: Int,
    val habits: List<GoalDayHabit>,
    val tasks: List<GoalDayTask>,
    val priorities: List<TopPriorityRow>,
) {
    val toDo: List<GoalDayHabit> get() = habits.filter { !it.done && !it.missed }
    val done: List<GoalDayHabit> get() = habits.filter { it.done }
    val isEmpty: Boolean get() = habits.isEmpty() && tasks.isEmpty() && priorities.isEmpty()
}

/**
 * Goals with habits, step 6 (Meka 2026-12-29: "Obi answers 'what should I do today for my goals?' from the same
 * data"): plain, non-AI rules. The question ([isAbout]) is answered on the device from his goals ([answer]), with Open
 * Goals under it, the same in typed Ask, Talk and the Mac; Live's goals look-up and any wider goal question carry the
 * same picture as lines ([askLines]). The habits are those "From your goals today" suggests (due or behind today,
 * or already ticked), each goal's next task is the one due soonest, and the priorities are the three that lead Today.
 * His own data only, never untrusted.
 */
object GoalDayAskRules {
    const val BUTTON = "Open Goals"
    val link: HelpLink get() = HelpLink("goals", HelpPlace.GOALS, BUTTON)
    const val MAX_HABITS = 8
    const val MAX_TASKS = 4
    /** Most lines [askLines] gives. */
    const val ASK_MAX = 1 + MAX_HABITS + MAX_TASKS + TopPriorityRules.ON_TODAY

    const val NO_GOALS = "You haven't set any goals yet. On Goals, Plan my goals turns an outline into goals, habits and tasks."
    const val NOTHING = "Your goals don't ask anything of today: no habits due and no open tasks."

    private fun words(q: String): String = q.lowercase()
        .replace('’', '\'')
        .replace(Regex("[^a-z0-9' ]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    /** A request to change something ("add a goal for today", "remind me…") is the AI's, not a question. */
    private val CHANGE = Regex("^(add|create|set|make|new|remind|put|move|delete|remove|mark|tick|drop|rename|change|start|stop|link)\\b")
    private val TODAY = Regex("\\b(today|todays|this morning|this afternoon|this evening|tonight|right now|now|for the day)\\b")
    private val DO = Regex("\\b(do|doing|work on|focus|plan|next|should|need|have to|got to|left|on)\\b")
    private val PRIORITIES = listOf(
        Regex("^(what|whats|what's|what are|what is|which are|tell me|read me|list) (are )?(my |the )?(top )?priorit(y|ies)( for)?( today| now)?$"),
        Regex("^(my |the )?top priorit(y|ies)( today| now)?$"),
        Regex("^what('s| is| are)? my top (\\d|one|three|3) ?(priorities|tasks)?( today)?$"),
    )
    private val HABITS = Regex("\\b(habit|habits)\\b")

    /** [q] asks what his goals (or his Top priorities, or today's habits) ask of today. */
    fun isAbout(q: String): Boolean {
        val t = words(q).removePrefix("hey obi ").removePrefix("obi ").removePrefix("navilife ").removePrefix("please ").trim()
        if (t.isEmpty() || CHANGE.containsMatchIn(t)) return false
        if (PRIORITIES.any { it.matches(t) }) return true
        val goals = Regex("\\bgoals?\\b").containsMatchIn(t)
        if ((goals || HABITS.containsMatchIn(t)) && TODAY.containsMatchIn(t) && DO.containsMatchIn(t)) return true
        return goals && Regex("\\b(what|which) should i (do|work on|focus on)\\b").containsMatchIn(t)
    }

    /**
     * The picture for [today]: [goals] and [habits] from the goals view (open goals), [tasks] all tasks, [dayOf]
     * a time's local day. A goal's next task that is already one of the priorities is left to the priorities.
     */
    fun day(goals: List<GoalItem>, habits: List<HabitItem>, tasks: List<Task>, today: Long, dayOf: (Long) -> Long): GoalDay {
        val open = goals.filter { !it.done }
        val title = open.associate { it.id to it.title.trim() }
        fun order(h: HabitItem): Int = HabitBoardRules.listName(h).let { n ->
            HabitBoardRules.DEFAULT_LISTS.indexOf(n).let { if (it < 0) HabitBoardRules.DEFAULT_LISTS.size else it }
        }
        val dayHabits = habits
            .filter { h -> h.goalId != null && h.goalId in title && GoalTodayRules.onToday(h) }
            .sortedWith(compareBy<HabitItem> { order(it) }.thenBy { HabitBoardRules.listName(it) }.thenBy { it.avoid }
                .thenBy { it.createdDay }.thenBy { it.title.lowercase() }.thenBy { it.id })
            .map { h ->
                val last = h.dots.lastOrNull() ?: HabitMark.CLEAR
                GoalDayHabit(h.title.trim(), HabitBoardRules.listName(h), title[h.goalId].orEmpty(), h.avoid, h.doneToday,
                    !h.doneToday && last == HabitMark.MISSED)
            }
        val priorities = TopPriorityRules.view(tasks, title, today, dayOf = dayOf).rows.take(TopPriorityRules.ON_TODAY)
        val topIds = priorities.map { it.id }.toSet()
        val next = open.mapNotNull { g ->
            val t = GoalsTodayRules.nextTask(tasks.filter { it.goalId == g.id }, dayOf) ?: return@mapNotNull null
            if (t.id in topIds) return@mapNotNull null
            val d = GoalsTodayRules.taskDay(t, dayOf)
            (d ?: Long.MAX_VALUE) to GoalDayTask(t.title.trim(), g.title.trim(), GoalsTodayRules.whenPart(d, today).let { if (d == today) "due today" else it })
        }.sortedWith(compareBy<Pair<Long, GoalDayTask>> { it.first }.thenBy { it.second.title.lowercase() }).map { it.second }
        return GoalDay(open.size, dayHabits.take(MAX_HABITS), next.take(MAX_TASKS), priorities)
    }

    /**
     * The lines Obi reads: "Today for your goals · 3 habits to do · 1 done · 2 next tasks · 3 top priorities", then
     * "Habit “Stretch” · Morning · towards “Get fitter” · to do" (an Avoid habit "keep off"), "Next task “Book physio” ·
     * for “Get fitter” · due Sat 2 Jan", "Top priority 1 “Email Sam” · towards “Get fitter”". Nothing without goals or priorities.
     */
    fun askLines(d: GoalDay): List<String> {
        if (d.goals == 0 && d.priorities.isEmpty()) return emptyList()
        fun n(k: Int, w: String) = "$k $w${if (k == 1) "" else "s"}"
        val head = listOf("Today for your goals", n(d.toDo.size, "habit") + " to do") +
            listOfNotNull(
                d.done.size.takeIf { it > 0 }?.let { "$it done" },
                d.habits.count { it.missed }.takeIf { it > 0 }?.let { "$it missed" },
                n(d.tasks.size, "next task"),
                d.priorities.size.takeIf { it > 0 }?.let { if (it == 1) "1 top priority" else "$it top priorities" },
            )
        return listOf(head.joinToString(" · ")) +
            d.habits.map { h ->
                val state = when { h.done -> if (h.avoid) "kept off today" else "done today"; h.missed -> "missed today"; h.avoid -> "keep off"; else -> "to do" }
                "Habit “${h.title}” · ${h.list} · towards “${h.goal}”" + (if (h.avoid) " · Avoid" else "") + " · $state"
            } +
            d.tasks.map { "Next task “${it.title}” · for “${it.goal}” · ${it.whenPart}" } +
            d.priorities.map { p -> "Top priority ${p.number} “${p.title.trim()}”" + (p.goalLine?.let { " · ${it.replaceFirstChar { c -> c.lowercase() }}" } ?: "") }
    }

    private fun join(xs: List<String>): String = when (xs.size) {
        0 -> ""
        1 -> xs[0]
        else -> xs.dropLast(1).joinToString(", ") + " and " + xs.last()
    }

    /**
     * The answer, spoken or read: "For your goals today. Morning: Stretch. All day: keep off Snacking. Night time: Read
     * 10 pages. Next: Book physio for Get fitter, due Sat 2 Jan. Your top priorities: 1, Email Sam; 2, Fix the bike.
     * Start with Stretch." Done habits are named once ("Already done: Walk"); missed ones are left out.
     */
    fun answer(d: GoalDay): String {
        if (d.goals == 0 && d.priorities.isEmpty()) return NO_GOALS
        val parts = mutableListOf<String>()
        val toDo = d.toDo
        if (toDo.isNotEmpty() || d.tasks.isNotEmpty() || d.priorities.isNotEmpty()) parts += "For your goals today."
        toDo.groupBy { it.list }.forEach { (list, hs) ->
            parts += "$list: " + join(hs.map { if (it.avoid) "keep off ${it.title}" else it.title }) + "."
        }
        if (d.tasks.isNotEmpty()) {
            parts += "Next: " + d.tasks.joinToString("; ") { "${it.title} for ${it.goal}, ${it.whenPart}" } + "."
        }
        if (d.priorities.isNotEmpty()) {
            parts += (if (d.priorities.size == 1) "Your top priority: " else "Your top priorities: ") +
                d.priorities.joinToString("; ") { "${it.number}, ${it.title.trim()}" } + "."
        }
        val done = d.done.map { it.title }
        if (done.isNotEmpty()) parts += "Already done: ${join(done)}."
        if (toDo.isEmpty() && d.tasks.isEmpty() && d.priorities.isEmpty()) {
            return if (done.isNotEmpty()) "Your goals' habits are done for today: ${join(done)}. Nothing else waits." else NOTHING
        }
        val first = toDo.firstOrNull { !it.avoid }?.title ?: d.priorities.firstOrNull()?.title?.trim() ?: d.tasks.firstOrNull()?.title
        if (first != null) parts += "Start with $first."
        return parts.joinToString(" ")
    }
}
