package os.meka.core.domain

/**
 * Goals with habits, step 3: **Plan my goals** (Meka 2026-12-29). On Goals he types, pastes or says an outline of his
 * goals; what sits under a goal (indented, or with a dash) belongs to it. Navilife reads it into proposals shown as
 * tickable rows, as Break it down does: goals (with a horizon and any done-by day), the habits under each (Do or Avoid,
 * how often, which list, any last day) and tasks (with any day). Nothing is added until Keep; one Undo takes it all back.
 *
 * Non-AI, pure and on the device: the outline never leaves it. The reading is only ever proposals (ADR-006): every row
 * is shown ticked for him to untick, never written by itself.
 *
 * What it reads (lines, top to bottom; blank lines ignored):
 * - a line with nothing above it at its depth is a **goal** ("Get fitter this year", "Year goal: Get fitter",
 *   "Clear the garage by next Friday", "Read two books (month)"); a heading "Tasks" / "To do" / "Priorities" instead
 *   makes the lines under it loose **tasks**, in his order, and "Habits" / "Avoid" loose habits;
 * - under a goal, a line with how often ("every morning", "daily", "3 times a week", "once a week", "weekdays") or that
 *   keeps something off ("Avoid takeaway", "No phone in bed", "Don't snack", "Stop…") is a **habit**; a heading
 *   "Habits:" / "Avoid:" / "Tasks:" sets what the lines under it are; a line with lines of its own under it, or that
 *   says "goal", is a **goal under it**; anything else is a **task** linked to the goal;
 * - a task may end with its day ("today", "tomorrow", "on Saturday", "by Fri", "by 8 Jan"); a habit with its last day
 *   ("until 31 Jan");
 * - a goal that names a number ("Run 100 km this year", "Save £2,000 by June", "Read 12 books") is proposed with that
 *   number to reach, and a habit under it may run until the goal's number reaches one of its own ("Long run once a week
 *   until 20 km", "until I reach £500", "until the goal is reached"). Under a goal with no number (or another unit)
 *   the words stay in the habit's name, so nothing he wrote is lost.
 */
object GoalPlanRules {
    const val ACTION = "Plan my goals"
    const val ROW_LINE = "Type or paste your goals with their habits and tasks under them · tick what to keep"
    const val HINT = "One goal a line · its habits and tasks on the lines under it, indented or with a dash · say it with the keyboard's mic"
    const val EXAMPLE = "Get fitter this year\n- Stretch every morning\n- Long run once a week\n- Avoid takeaway\nRead two books this month\nClear the garage by next Friday\n- Buy boxes\nTasks\n- Renew the car insurance"
    const val READ = "Read it"
    const val EDIT = "Change the outline"
    const val NOTHING_LINE = "Nothing to plan yet · write a goal on a line, with its habits and tasks on the lines under it"
    const val NOT_NOW = "Not now"
    const val GOALS_LABEL = "Goals"
    const val LOOSE_TASKS_LABEL = "Tasks not under a goal"
    const val LOOSE_HABITS_LABEL = "Habits not under a goal"

    /** At most this much of an outline is read, and at most this many of each proposed. */
    const val MAX_CHARS = 8_000
    const val MAX_LINES = 120
    const val MAX_GOALS = 12
    const val MAX_HABITS = 40
    const val MAX_TASKS = 40
    const val MAX_DEPTH = 3
    const val MAX_TITLE = 120

    /** Goals' row under + New goal. */
    val row = GoalAddRow(ACTION, ROW_LINE)

    /** The sheet: the outline field (its example while empty), the note, Close · Read it, then Keep N. */
    val sheet = GoalAddSheet(
        title = ACTION,
        hint = EXAMPLE,
        spokenHint = "Your goals, one a line, with their habits and tasks on the lines under them",
        note = HINT,
        addLabel = READ,
    )

    /** The sheet's button: Read it while the outline hasn't been read (or changed since), then Keep N. */
    fun buttonLabel(read: Boolean, ticked: Int): String = if (!read) READ else keepLabel(ticked)

    // ---- Reading ----

    private enum class Mode { NONE, GOALS, HABITS, AVOID, TASKS }

    private class Node(val width: Int, val text: String) {
        val children = mutableListOf<Node>()
    }

    /**
     * The proposals for [text] on [today]. [existingGoals] (title → id) are goals he already has: a goal line with the
     * same name adds what's under it to that goal instead of making a second; [existingHabits] and [openTasks] (titles)
     * are never proposed again; [existingNumbers] (title → number to reach in hundredths and its unit) are the numbers
     * of his goals that have one, so a habit under one may run until it reaches a number.
     */
    fun read(
        text: String,
        today: Long,
        existingGoals: Map<String, String> = emptyMap(),
        existingHabits: Collection<String> = emptyList(),
        openTasks: Collection<String> = emptyList(),
        existingNumbers: Map<String, Pair<Long, String>> = emptyMap(),
    ): GoalPlan {
        val roots = tree(text.take(MAX_CHARS))
        val out = Builder(
            today, existingGoals.mapKeys { key(it.key) }, existingHabits.map(::key).toMutableSet(), openTasks.map(::key).toMutableSet(),
            existingNumbers.mapKeys { key(it.key) },
        )
        roots.forEach { out.top(it, Mode.NONE) }
        return GoalPlan(out.rows.toList())
    }

    /** The outline as a tree: a line sits under the nearest line above it that starts further left (a dash counts). */
    private fun tree(text: String): List<Node> {
        val roots = mutableListOf<Node>()
        val stack = ArrayDeque<Node>()
        text.lines().filter { it.isNotBlank() }.take(MAX_LINES).forEach { raw ->
            var cols = 0
            var i = 0
            while (i < raw.length && (raw[i] == ' ' || raw[i] == '\t')) { cols += if (raw[i] == '\t') 4 else 1; i++ }
            var rest = raw.substring(i)
            val marker = Regex("""^(?:[-*•·–—+]|\d{1,2}[.)]|\[[ xX]?])\s+""").find(rest)
            if (marker != null) rest = rest.substring(marker.value.length)
            val t = rest.trim()
            if (t.isEmpty()) return@forEach
            val node = Node(cols * 2 + (if (marker != null) 1 else 0), t)
            while (stack.isNotEmpty() && stack.last().width >= node.width) stack.removeLast()
            if (stack.isEmpty()) roots += node else stack.last().children += node
            stack.addLast(node)
        }
        return roots
    }

    private class Builder(
        val today: Long,
        val existingGoals: Map<String, String>,
        val habitsSeen: MutableSet<String>,
        val tasksSeen: MutableSet<String>,
        val existingNumbers: Map<String, Pair<Long, String>>,
    ) {
        val rows = mutableListOf<GoalPlanRow>()
        private val goalKeys = mutableMapOf<String, String>()
        private var goals = 0
        private var habits = 0
        private var tasks = 0

        /** A line outside any goal. */
        fun top(n: Node, mode: Mode) {
            val head = heading(n.text)
            if (head != null) { n.children.forEach { top(it, head) }; return }
            when (mode) {
                Mode.TASKS -> { task(n.text, null, 0); flat(n, null, Mode.TASKS, 0) }
                Mode.HABITS, Mode.AVOID -> { habit(n.text, null, 0, mode == Mode.AVOID); flat(n, null, mode, 0) }
                Mode.NONE, Mode.GOALS -> goal(n, null, 0)
            }
        }

        private fun goal(n: Node, parent: GoalPlanRow?, depth: Int) {
            if (goals >= MAX_GOALS) return
            val g = readGoal(n.text, today, parent?.horizon) ?: return
            val k = key(g.title)
            val existing = existingGoals[k]
            // The same goal twice in one outline: what's under the second goes under the first.
            val again = goalKeys[k]?.let { gk -> rows.firstOrNull { it.key == gk } }
            val row = again ?: GoalPlanRow(
                key = "g${rows.size}", kind = GoalPlanKind.GOAL, title = g.title, parentKey = parent?.key, depth = depth,
                meta = goalMeta(g.horizon, g.dueDay, today, existing != null, g.number), horizon = g.horizon, dueDay = g.dueDay,
                existingGoalId = existing,
                targetX100 = if (existing == null) g.number?.first else null, unit = if (existing == null) g.number?.second.orEmpty() else "",
            ).also { rows += it; goalKeys[k] = it.key; if (existing == null) goals++ }
            n.children.forEach { under(it, row, depth + 1, Mode.NONE) }
        }

        /** A line under [goal]: a heading, a goal under it, a habit or a task. */
        private fun under(n: Node, goal: GoalPlanRow, depth: Int, mode: Mode) {
            val head = heading(n.text)
            if (head != null) {
                n.children.forEach { under(it, goal, depth, if (head == Mode.GOALS) Mode.GOALS else head) }
                return
            }
            val d = depth.coerceAtMost(MAX_DEPTH)
            when (mode) {
                Mode.HABITS, Mode.AVOID -> { habit(n.text, goal, d, mode == Mode.AVOID); flat(n, goal, mode, d) }
                Mode.TASKS -> { task(n.text, goal, d); flat(n, goal, Mode.TASKS, d) }
                Mode.GOALS -> goal(n, goal, d)
                Mode.NONE -> when {
                    (n.children.isNotEmpty() || saysGoal(n.text)) && depth < MAX_DEPTH -> goal(n, goal, d)
                    isHabit(n.text) -> { habit(n.text, goal, d, false); flat(n, goal, Mode.NONE, d) }
                    else -> { task(n.text, goal, d); flat(n, goal, Mode.NONE, d) }
                }
            }
        }

        /** Lines under a habit or a task: read as its neighbours, under the same goal. */
        private fun flat(n: Node, goal: GoalPlanRow?, mode: Mode, depth: Int) {
            n.children.forEach { c ->
                if (goal == null) top(c, if (mode == Mode.NONE) Mode.TASKS else mode)
                else under(c, goal, depth, mode)
            }
        }

        private fun habit(text: String, goal: GoalPlanRow?, depth: Int, avoidHeading: Boolean) {
            if (habits >= MAX_HABITS) return
            var h = readHabit(text, today, avoidHeading) ?: return
            var untilX100: Long? = null
            h.until?.let { u ->
                val number = goal?.let(::numberOf)
                val at = when {
                    number == null -> null
                    u.x100 == null -> number.first
                    sameUnit(u.unit, number.second) -> u.x100
                    else -> null
                }
                if (at != null) {
                    untilX100 = at
                    h = h.copy(untilText = GoalMetricRules.format(at, u.unit.ifEmpty { number!!.second }))
                } else {
                    // No number to follow: his words stay in the name.
                    h = h.copy(title = clean("${h.title} ${u.words}")?.takeIf { it.length <= MAX_TITLE } ?: h.title)
                }
            }
            if (!habitsSeen.add(key(h.title))) return
            habits++
            rows += GoalPlanRow(
                key = "h${rows.size}", kind = GoalPlanKind.HABIT, title = h.title, parentKey = goal?.key, depth = depth,
                meta = habitMeta(h, today), avoid = h.avoid, list = h.list, perWeek = h.perWeek, untilDay = h.untilDay,
                untilX100 = untilX100,
            )
        }

        /** The number [goal] will have: its own from the outline, or the one his goal of that name already has. */
        private fun numberOf(goal: GoalPlanRow): Pair<Long, String>? =
            if (goal.existingGoalId != null) existingNumbers[key(goal.title)]
            else goal.targetX100?.let { it to goal.unit }

        private fun task(text: String, goal: GoalPlanRow?, depth: Int) {
            if (tasks >= MAX_TASKS) return
            val t = readTask(text, today) ?: return
            if (!tasksSeen.add(key(t.title))) return
            tasks++
            rows += GoalPlanRow(
                key = "t${rows.size}", kind = GoalPlanKind.TASK, title = t.title, parentKey = goal?.key, depth = depth,
                meta = taskMeta(t.day, today, goal == null), day = t.day,
            )
        }
    }

    // ---- One line ----

    private val TASK_HEADS = setOf("tasks", "task", "to do", "todo", "to-do", "to dos", "todos", "to-dos", "steps", "next steps",
        "priorities", "top priorities", "my priorities", "actions", "jobs", "tasks to prioritise", "tasks to prioritize", "things to do")
    private val HABIT_HEADS = setOf("habits", "habit", "daily habits", "do", "to keep doing", "weekly habits", "routine", "routines",
        "habits to do", "do habits", "good habits")
    private val AVOID_HEADS = setOf("avoid", "avoids", "avoid habits", "habits to avoid", "things to avoid", "don't", "dont",
        "stop", "quit", "bad habits", "to avoid", "keep off")
    private val GOAL_HEADS = setOf("goals", "my goals", "new year goals", "new year's goals", "new years goals", "goals for the year",
        "resolutions", "new year's resolutions", "new year resolutions", "sub goals", "subgoals", "smaller goals")

    /** A heading line ("Tasks", "Avoid:", "Habits -"), or null for an ordinary line. */
    private fun heading(text: String): Mode? {
        val t = text.trim().trimEnd(':', '-', '–', ' ').trim().lowercase().replace('’', '\'')
        return when (t) {
            in TASK_HEADS -> Mode.TASKS
            in HABIT_HEADS -> Mode.HABITS
            in AVOID_HEADS -> Mode.AVOID
            in GOAL_HEADS -> Mode.GOALS
            else -> null
        }
    }

    /** Says "goal" (a goal under a goal), other than in a habit's "until the goal is reached". */
    private fun saysGoal(text: String) = Regex("""(?i)\bgoal\b""").containsMatchIn(UNTIL_REACHED.replace(text.replace('’', '\''), ""))

    private val FREQUENCY = Regex(
        """(?i)\b(every\s*day|everyday|daily|each\s+day|every\s+(morning|night|evening|weekday)|each\s+(morning|night|evening)|weekdays|""" +
            """(once|twice|\d|one|two|three|four|five|six|seven)\s*(x|times?)?\s*(a|per|each|every)\s+week|(\d|one|two|three|four|five|six|seven)\s+days\s+a\s+week|""" +
            """weekly|every\s+week|per\s+week|(?:once|twice|\d+\s*(?:x|times)?)\s+a\s+day\b|\ba\s+day\s*$|nightly|""" +
            """every\s+(monday|tuesday|wednesday|thursday|friday|saturday|sunday)s?)""",
    )
    private val AVOID = Regex("""(?i)^(avoid\b|no\s|don'?t\b|do\s+not\b|stop\b|quit\b|never\b|cut\s+out\b|less\s|zero\s)""")

    /** Says how often, or keeps something off: a habit. */
    fun isHabit(text: String): Boolean = FREQUENCY.containsMatchIn(text) || AVOID.containsMatchIn(text.trim().replace('’', '\''))

    internal class ReadGoal(val title: String, val horizon: GoalHorizon, val dueDay: Long?, val number: Pair<Long, String>? = null)
    internal data class ReadHabit(
        val title: String, val avoid: Boolean, val list: String, val perWeek: Int, val untilDay: Long?,
        /** "until 20 km" / "until the goal is reached", as read; resolved against the goal's number by the builder. */
        val until: UntilNumber? = null,
        /** What the row's line says after "until" once the number is the habit's end ("20 km"). */
        val untilText: String? = null,
    )
    /** A habit's "until <number>": [x100] null for "until the goal is reached"; [words] as he wrote them. */
    internal class UntilNumber(val x100: Long?, val unit: String, val words: String)
    internal class ReadTask(val title: String, val day: Long?)

    private val HORIZON_PREFIX = Regex("""(?i)^(?:(?:my\s+)?(year|yearly|annual|month|monthly|quarter|quarterly|week|weekly|someday|big|main|new\s+year'?s?)\s+)?goal\s*(?:\d{1,2}\s*)?[:\-–—.]\s*""")

    internal fun readGoal(raw: String, today: Long, parent: GoalHorizon?): ReadGoal? {
        var t = raw.trim().replace('’', '\'')
        var horizon: GoalHorizon? = null
        HORIZON_PREFIX.find(t)?.let { m ->
            horizon = horizonWord(m.groupValues[1])
            t = t.substring(m.value.length)
        }
        // A trailing "(month)", "(year goal)", "- by Friday" in brackets.
        Regex("""\s*[(\[]([^)\]]{1,40})[)\]]\s*$""").find(t)?.let { m ->
            val inner = m.groupValues[1].replace(Regex("""(?i)\bgoal\b"""), "").trim()
            val h = horizonWord(inner) ?: horizonPhrase(inner)
            val d = dueIn(inner, today)
            if (h != null || d != null) {
                horizon = horizon ?: h
                t = t.substring(0, m.range.first)
                if (d != null) return finishGoal(t, horizon, d, today, parent)
            }
        }
        var due: Long? = null
        val dueMatch = DUE_SUFFIX.find(t)
        if (dueMatch != null) {
            dueIn(dueMatch.value, today)?.let { due = it; t = t.substring(0, dueMatch.range.first) }
        }
        val hm = HORIZON_SUFFIX.find(t)
        if (hm != null) {
            horizonPhrase(hm.value)?.let { horizon = horizon ?: it; t = t.substring(0, hm.range.first) }
        }
        return finishGoal(t, horizon, due, today, parent)
    }

    private fun finishGoal(text: String, horizon: GoalHorizon?, due: Long?, today: Long, parent: GoalHorizon?): ReadGoal? {
        val title = clean(text) ?: return null
        val h = horizon ?: due?.let { horizonFor(it - today) } ?: parent?.let(::shorter) ?: GoalHorizon.MONTH
        // "Run 100 km", "Save £2,000", "Read 12 books": the number to reach, as Goals' own New goal suggests it.
        val number = GoalMetricRules.suggestFromTitle(title)?.let(GoalMetricRules::parseTarget)
        return ReadGoal(title, h, due, number)
    }

    /** The horizon a goal due [days] from today sits in. */
    fun horizonFor(days: Long): GoalHorizon = when {
        days <= 7 -> GoalHorizon.WEEK
        days <= 31 -> GoalHorizon.MONTH
        days <= 92 -> GoalHorizon.QUARTER
        else -> GoalHorizon.YEAR
    }

    /** A goal under one of [h] is one step shorter by default (a month goal under a year one). */
    fun shorter(h: GoalHorizon): GoalHorizon = when (h) {
        GoalHorizon.YEAR -> GoalHorizon.QUARTER
        GoalHorizon.QUARTER -> GoalHorizon.MONTH
        GoalHorizon.MONTH, GoalHorizon.WEEK -> GoalHorizon.WEEK
        GoalHorizon.SOMEDAY -> GoalHorizon.YEAR
    }

    private fun horizonWord(w: String): GoalHorizon? = when (w.trim().lowercase().replace(Regex("""\s+"""), " ")) {
        "year", "yearly", "annual", "this year", "big", "main", "new year", "new years", "new year's", "2027", "2026", "2028" -> GoalHorizon.YEAR
        "month", "monthly", "this month" -> GoalHorizon.MONTH
        "quarter", "quarterly", "this quarter" -> GoalHorizon.QUARTER
        "week", "weekly", "this week" -> GoalHorizon.WEEK
        "someday", "one day" -> GoalHorizon.SOMEDAY
        else -> null
    }

    private val HORIZON_SUFFIX = Regex(
        """(?i)[\s,\-–—:]*\b(?:this|for\s+the|over\s+the|in\s+the|within\s+the|for\s+this|next|in\s+a|within\s+a|by\s+(?:the\s+)?end\s+of\s+(?:the\s+)?)\s+(?:new\s+)?(year|month|quarter|week)(?:\s+goal)?\s*$|[\s,\-–—:]+(year|month|quarter|week)\s+goal\s*$|""" +
            """[\s,\-–—:]*\b(?:in|for|during|by\s+the\s+end\s+of)\s+(?:20\d\d)\s*$|[\s,\-–—:]*\b(?:someday|one\s+day)\s*$""",
    )

    private fun horizonPhrase(p: String): GoalHorizon? {
        val s = p.lowercase()
        return when {
            Regex("""\byear\b|20\d\d""").containsMatchIn(s) -> GoalHorizon.YEAR
            Regex("""\bquarter\b""").containsMatchIn(s) -> GoalHorizon.QUARTER
            Regex("""\bmonth\b""").containsMatchIn(s) -> GoalHorizon.MONTH
            Regex("""\bweek\b""").containsMatchIn(s) -> GoalHorizon.WEEK
            Regex("""\bsomeday\b|\bone day\b""").containsMatchIn(s) -> GoalHorizon.SOMEDAY
            else -> null
        }
    }

    private const val WEEKDAYS = """mon(?:day)?|tue(?:s|sday)?|wed(?:nesday)?|thu(?:rs|rsday)?|fri(?:day)?|sat(?:urday)?|sun(?:day)?"""
    private const val FULL_WEEKDAYS = """monday|tuesday|wednesday|thursday|friday|saturday|sunday"""
    private const val MONTHS = """jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sep(?:t|tember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?"""
    private const val NUMS = """\d{1,3}|a|an|one|two|three|four|five|six|seven|eight|nine|ten|twelve"""

    /** "by next Friday", "in 7 days", "within a week", "a week away", "by 8 Jan", "by the end of the month", at the end. */
    private val DUE_SUFFIX = Regex(
        """(?i)[\s,\-–—:]*(?:\b(?:by|before|due|done\s+by|for)\s+(?:next\s+|this\s+)?(?:$WEEKDAYS)\b|""" +
            """\b(?:by|before|due|on|done\s+by)\s+(?:the\s+)?\d{1,2}(?:st|nd|rd|th)?\s+(?:of\s+)?(?:$MONTHS)\b|""" +
            """\b(?:by|before|due|on|done\s+by)\s+(?:$MONTHS)\s+\d{1,2}(?:st|nd|rd|th)?\b|""" +
            """\b(?:in|within)\s+(?:$NUMS)\s+(?:days?|weeks?|months?)\b|\b(?:$NUMS)\s+(?:days?|weeks?)\s+away\b|""" +
            """\b(?:by|before)\s+(?:the\s+)?end\s+of\s+(?:the\s+|this\s+)?(?:week|month|year)\b|\bby\s+next\s+week\b|\bby\s+tomorrow\b)\s*$""",
    )

    /** The day a done-by phrase means, from [today]; null when it names none. */
    internal fun dueIn(phrase: String, today: Long): Long? {
        val s = phrase.lowercase().trim().trimStart(',', '-', '–', '—', ':', ' ')
        Regex("""(?:in|within)\s+($NUMS)\s+(days?|weeks?|months?)""").find(s)?.let { m ->
            val n = number(m.groupValues[1]) ?: return null
            return when {
                m.groupValues[2].startsWith("day") -> today + n
                m.groupValues[2].startsWith("week") -> today + 7L * n
                else -> addMonths(today, n)
            }
        }
        Regex("""($NUMS)\s+(days?|weeks?)\s+away""").find(s)?.let { m ->
            val n = number(m.groupValues[1]) ?: return null
            return today + if (m.groupValues[2].startsWith("day")) n.toLong() else 7L * n
        }
        if (Regex("""end\s+of\s+(?:the\s+|this\s+)?week""").containsMatchIn(s)) return nextWeekday(today, 7, allowToday = true)
        if (Regex("""end\s+of\s+(?:the\s+|this\s+)?month""").containsMatchIn(s)) {
            val d = CivilDate.fromEpochDay(today)
            return CivilDate.toEpochDay(d.year, d.month, CivilDate.lengthOfMonth(d.year, d.month))
        }
        if (Regex("""end\s+of\s+(?:the\s+|this\s+)?year""").containsMatchIn(s)) return CivilDate.toEpochDay(CivilDate.fromEpochDay(today).year, 12, 31)
        if (Regex("""\bnext\s+week\b""").containsMatchIn(s)) return today + 7
        if (Regex("""\btomorrow\b""").containsMatchIn(s)) return today + 1
        Regex("""(?:(next)\s+)?\b($WEEKDAYS)\b""").find(s)?.let { m ->
            val wd = weekday(m.groupValues[2]) ?: return null
            val d = nextWeekday(today, wd, allowToday = false)
            // "by next Friday" said on a Monday is the Friday after this one.
            return if (m.groupValues[1].isNotEmpty() && d - today < 7 && CivilDate.isoDayOfWeek(today) < wd) d + 7 else d
        }
        return dateIn(s, today)
    }

    /** "8 Jan", "8th of January", "Jan 8": the next such day from [today]. */
    private fun dateIn(s: String, today: Long): Long? {
        val m1 = Regex("""(\d{1,2})(?:st|nd|rd|th)?\s+(?:of\s+)?($MONTHS)\b""").find(s)
        val m2 = Regex("""\b($MONTHS)\s+(\d{1,2})(?:st|nd|rd|th)?\b""").find(s)
        val (day, mon) = when {
            m1 != null -> m1.groupValues[1].toInt() to month(m1.groupValues[2])
            m2 != null -> m2.groupValues[2].toInt() to month(m2.groupValues[1])
            else -> return null
        }
        if (mon == null) return null
        var y = CivilDate.fromEpochDay(today).year
        if (day < 1 || day > CivilDate.lengthOfMonth(y, mon)) return null
        var d = CivilDate.toEpochDay(y, mon, day)
        if (d < today) { y += 1; if (day > CivilDate.lengthOfMonth(y, mon)) return null; d = CivilDate.toEpochDay(y, mon, day) }
        return d
    }

    private fun addMonths(today: Long, n: Int): Long {
        val d = CivilDate.fromEpochDay(today)
        val total = d.month - 1 + n
        val y = d.year + total / 12
        val m = total % 12 + 1
        return CivilDate.toEpochDay(y, m, minOf(d.day, CivilDate.lengthOfMonth(y, m)))
    }

    private fun nextWeekday(today: Long, iso: Int, allowToday: Boolean): Long {
        var diff = (iso - CivilDate.isoDayOfWeek(today)).mod(7).toLong()
        if (diff == 0L && !allowToday) diff = 7
        return today + diff
    }

    private fun weekday(w: String): Int? = when (w.take(3).lowercase()) {
        "mon" -> 1; "tue" -> 2; "wed" -> 3; "thu" -> 4; "fri" -> 5; "sat" -> 6; "sun" -> 7; else -> null
    }

    private fun month(w: String): Int? = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
        .indexOf(w.take(3).lowercase()).takeIf { it >= 0 }?.plus(1)

    private fun number(w: String): Int? = w.toIntOrNull() ?: when (w.lowercase()) {
        "a", "an", "one" -> 1; "two" -> 2; "three" -> 3; "four" -> 4; "five" -> 5; "six" -> 6; "seven" -> 7
        "eight" -> 8; "nine" -> 9; "ten" -> 10; "twelve" -> 12; else -> null
    }

    private val UNTIL_SUFFIX = Regex(
        """(?i)[\s,\-–—:]*\b(?:until|till|til|up\s+to)\s+(?:the\s+)?(?:\d{1,2}(?:st|nd|rd|th)?\s+(?:of\s+)?(?:$MONTHS)|(?:$MONTHS)\s+\d{1,2}(?:st|nd|rd|th)?|end\s+of\s+(?:the\s+|this\s+)?(?:week|month|year)|(?:next\s+)?(?:$WEEKDAYS))\b\s*$""",
    )
    private val TIMES = Regex("""(?i)\b(once|twice|\d|one|two|three|four|five|six|seven)\s*(?:x|times?)?\s*(?:a|per|each|every)\s+week\b|\b(\d|one|two|three|four|five|six|seven)\s+days\s+a\s+week\b""")

    /** "until 20 km", "till I reach £500", "until I've done 50 sessions", "until it's 12 books", "until the goal is reached". */
    private val UNTIL_NUMBER = Regex(
        """(?i)[\s,\-–—:]*\b(?:until|till|til)\s+(?:(?:i\s+(?:reach|hit|get\s+to|have\s+done|'ve\s+done)|i've\s+(?:done|run|read|saved)|i\s+have\s+(?:run|read|saved)|reaching|it\s+reaches|it'?s|it\s+is|the\s+goal\s+reaches|the\s+total\s+is)\s+)?([£${'$'}€]?\s?\d[\d,]*(?:\.\d{1,2})?\s?[kK]?(?:\s+(?!(?:is|reached|done|hit)\b)[A-Za-z]{1,20})?)(?:\s+(?:is\s+)?(?:reached|done|hit))?\s*${'$'}""",
    )
    private val UNTIL_REACHED = Regex(
        """(?i)[\s,\-–—:]*\b(?:until|till|til)\s+(?:(?:the|my|this)\s+goal(?:'s|\s+is)?\s+(?:is\s+)?(?:reached|done|hit|met)|(?:it's|it\s+is)\s+(?:reached|done)|i\s+(?:reach|hit)\s+(?:it|the\s+goal|my\s+goal))\s*${'$'}""",
    )

    internal fun readHabit(raw: String, today: Long, avoidHeading: Boolean): ReadHabit? {
        var t = raw.trim().replace('’', '\'')
        var until: Long? = null
        var untilNumber: UntilNumber? = null
        UNTIL_SUFFIX.find(t)?.let { m -> dueIn(m.value.replace(Regex("""(?i)\b(until|till|til|up\s+to)\b"""), ""), today - 1)?.let { until = it; t = t.substring(0, m.range.first) } }
        if (until == null) {
            val n = UNTIL_NUMBER.find(t)
            val target = n?.let { GoalMetricRules.parseTarget(it.groupValues[1].replace(Regex("""([£${'$'}€])\s"""), "$1")) }
            if (n != null && target != null) {
                untilNumber = UntilNumber(target.first, target.second, n.value.trim().trimStart(',', '-', '–', '—', ':').trim())
                t = t.substring(0, n.range.first)
            } else UNTIL_REACHED.find(t)?.let { m ->
                untilNumber = UntilNumber(null, "", m.value.trim().trimStart(',', '-', '–', '—', ':').trim())
                t = t.substring(0, m.range.first)
            }
        }
        val low = t.lowercase()
        val perWeek = when {
            Regex("""\b(weekdays|every\s+weekday)\b""").containsMatchIn(low) -> 5
            TIMES.containsMatchIn(low) -> TIMES.find(low)!!.let { m ->
                val w = m.groupValues[1].ifEmpty { m.groupValues[2] }
                when (w) { "once" -> 1; "twice" -> 2; else -> number(w) ?: 7 }
            }
            Regex("""\b(weekly|every\s+week|once\s+weekly)\b""").containsMatchIn(low) -> 1
            Regex("""\bevery\s+(monday|tuesday|wednesday|thursday|friday|saturday|sunday)s?\b""").containsMatchIn(low) -> 1
            else -> 7
        }.coerceIn(1, 7)
        val list = when {
            Regex("""\b(morning|mornings|am|before\s+work|wake|waking|breakfast)\b""").containsMatchIn(low) -> HabitBoardRules.MORNING
            Regex("""\b(night|nights|evening|evenings|bed|bedtime|pm|after\s+dinner|nightly)\b""").containsMatchIn(low) -> HabitBoardRules.NIGHT
            else -> HabitBoardRules.ALL_DAY
        }
        // How often and when come off the name: "Stretch every morning" is Stretch, in Morning, every day.
        t = t.replace(Regex("""(?i)[\s,\-–—:]*\b(every\s*day|everyday|daily|each\s+day|every\s+(morning|night|evening|weekday)|each\s+(morning|night|evening)|in\s+the\s+(morning|evening)|at\s+night|weekdays|nightly|every\s+week|weekly|once\s+weekly|per\s+week)\b"""), "")
        t = t.replace(TIMES, "")
        t = t.replace(Regex("""\s{2,}"""), " ").trim().trimEnd(',', '-', '–', '—', ':', ';').trim()
        var avoid = avoidHeading
        Regex("""(?i)^avoid\b\s*[:\-–—]?\s*""").find(t)?.let { m -> avoid = true; t = "No " + t.substring(m.value.length) }
        if (AVOID.containsMatchIn(t)) avoid = true
        val title = clean(t) ?: return null
        return ReadHabit(if (title.equals("No", true)) return null else title, avoid, list, perWeek, until, untilNumber)
    }

    private val DAY_SUFFIX = Regex(
        """(?i)[\s,\-–—:]*\b(?:(?:by|before|on|due|this|next)\s+(?:$WEEKDAYS)|$FULL_WEEKDAYS|(?:(?:by|before|on|due)\s+)?(?:today|tonight|tomorrow|(?:the\s+)?\d{1,2}(?:st|nd|rd|th)?\s+(?:of\s+)?(?:$MONTHS)|(?:$MONTHS)\s+\d{1,2}(?:st|nd|rd|th)?))\b\.?\s*$""",
    )

    internal fun readTask(raw: String, today: Long): ReadTask? {
        var t = raw.trim().replace('’', '\'')
        var day: Long? = null
        DAY_SUFFIX.find(t)?.let { m ->
            val s = m.value.lowercase()
            val d = when {
                Regex("""\btoday\b|\btonight\b""").containsMatchIn(s) -> today
                else -> dueIn(s.replace(Regex("""\b(by|before|on|due|this)\b"""), ""), today)
            }
            // A bare weekday only counts when the line has words before it ("Call the plumber Friday").
            if (d != null && m.range.first > 0) { day = d; t = t.substring(0, m.range.first) }
        }
        val title = clean(t) ?: return null
        return ReadTask(title, day)
    }

    /** A proposal's words: spaces collapsed, a trailing full stop off, the first letter capitalised; null when empty, too long or a link. */
    fun clean(raw: String?): String? {
        var t = raw?.replace(Regex("""\s+"""), " ")?.trim() ?: return null
        t = t.trim('"', '“', '”', ' ').trimEnd(',', ';', ':', '-', '–', '—', ' ')
        while (t.endsWith(".")) t = t.dropLast(1).trimEnd()
        if (t.isEmpty() || t.length > MAX_TITLE) return null
        if (Regex("""(?i)https?://|www\.""").containsMatchIn(t)) return null
        return t.replaceFirstChar { it.uppercaseChar() }
    }

    private fun key(s: String) = s.trim().trimEnd('.').replace(Regex("""\s+"""), " ").lowercase()

    // ---- What the rows say ----

    /** The same unit: "km" and "km", "books" and "book", either one left blank. */
    internal fun sameUnit(a: String, b: String): Boolean {
        if (a.isEmpty() || b.isEmpty()) return true
        fun one(u: String) = u.lowercase().let { if (it.length > 3 && it.endsWith("s") && !it.endsWith("ss")) it.dropLast(1) else it }
        return one(a) == one(b)
    }

    fun goalMeta(h: GoalHorizon, dueDay: Long?, today: Long, existing: Boolean, number: Pair<Long, String>? = null): String {
        if (existing) return "Already a goal · what's under it is added to it"
        val kind = when (h) {
            GoalHorizon.WEEK -> "Week goal"
            GoalHorizon.MONTH -> "Month goal"
            GoalHorizon.QUARTER -> "Quarter goal"
            GoalHorizon.YEAR -> "Year goal"
            GoalHorizon.SOMEDAY -> "Someday goal"
        }
        return listOfNotNull(
            kind, number?.let { "to reach ${GoalMetricRules.format(it.first, it.second)}" }, dueDay?.let { "by ${dayWord(it, today)}" },
        ).joinToString(" · ")
    }

    internal fun habitMeta(h: ReadHabit, today: Long): String = buildList {
        add(if (h.avoid) "Avoid" else "Habit")
        add(h.list)
        add(howOften(h.perWeek))
        h.untilDay?.let { add("until ${dayWord(it, today)}") }
        h.untilText?.let { add("until the goal reaches $it") }
    }.joinToString(" · ")

    fun howOften(perWeek: Int): String = when (perWeek) {
        7 -> "every day"
        5 -> "5 days a week"
        1 -> "once a week"
        2 -> "twice a week"
        else -> "$perWeek days a week"
    }

    fun taskMeta(day: Long?, today: Long, loose: Boolean): String =
        listOfNotNull("Task", day?.let { dayWord(it, today) }, if (loose) "not under a goal" else null).joinToString(" · ")

    private fun dayWord(day: Long, today: Long): String = when (day) {
        today -> "today"
        today + 1 -> "tomorrow"
        else -> CivilDate.shortLabel(day)
    }

    // ---- Ticking ----

    /** Every row starts ticked: it's his own outline; he unticks what he doesn't want. */
    fun allKeys(plan: GoalPlan): Set<String> = plan.rows.map { it.key }.toSet()

    /**
     * Ticks or unticks [key]: unticking a goal unticks everything under it (a habit can't go towards a goal not made);
     * ticking something under a goal ticks the goals above it.
     */
    fun toggle(plan: GoalPlan, ticked: Set<String>, key: String): Set<String> {
        val byKey = plan.rows.associateBy { it.key }
        if (key !in byKey) return ticked
        return if (key in ticked) {
            val gone = mutableSetOf(key)
            var grew = true
            while (grew) {
                grew = false
                plan.rows.forEach { r -> if (r.parentKey in gone && gone.add(r.key)) grew = true }
            }
            ticked - gone
        } else {
            val add = mutableSetOf(key)
            var at = byKey[key]?.parentKey
            while (at != null && add.add(at)) at = byKey[at]?.parentKey
            ticked + add
        }
    }

    /** "Keep 14" on the button; "Tick what to keep" while nothing is ticked. */
    fun keepLabel(ticked: Int): String = if (ticked <= 0) "Tick what to keep" else "Keep $ticked"

    /** "2 goals, 7 habits and 5 tasks to choose from". */
    fun readyLine(plan: GoalPlan): String = counts(plan.newGoals, plan.habits, plan.tasks) + " to choose from"

    /** "Added 2 goals, 7 habits and 5 tasks" after Keep. */
    fun keptLine(goals: Int, habits: Int, tasks: Int): String =
        if (goals + habits + tasks == 0) "Nothing added" else "Added " + counts(goals, habits, tasks)

    private fun counts(goals: Int, habits: Int, tasks: Int): String {
        val parts = listOfNotNull(
            plural(goals, "goal"), plural(habits, "habit"), plural(tasks, "task"),
        )
        return when (parts.size) {
            0 -> "Nothing"
            1 -> parts[0]
            else -> parts.dropLast(1).joinToString(", ") + " and " + parts.last()
        }
    }

    private fun plural(n: Int, word: String) = if (n <= 0) null else "$n ${if (n == 1) word else word + "s"}"
}

enum class GoalPlanKind { GOAL, HABIT, TASK }

/**
 * One proposed row of Plan my goals, in the outline's order. [parentKey] is the goal it sits under (null at the top),
 * [depth] how far it is indented on the sheet. A goal row carries [horizon], [dueDay] and, when he already has a goal of
 * that name, [existingGoalId]; a habit row [avoid], [list], [perWeek] and [untilDay]; a task row its [day].
 */
data class GoalPlanRow(
    val key: String,
    val kind: GoalPlanKind,
    val title: String,
    val parentKey: String?,
    val depth: Int,
    val meta: String,
    val horizon: GoalHorizon = GoalHorizon.MONTH,
    val dueDay: Long? = null,
    val existingGoalId: String? = null,
    val avoid: Boolean = false,
    val list: String = HabitBoardRules.ALL_DAY,
    val perWeek: Int = 7,
    val untilDay: Long? = null,
    val day: Long? = null,
    /** A new goal's number to reach (hundredths) and unit, read from its name; null for none. */
    val targetX100: Long? = null,
    val unit: String = "",
    /** A habit that runs until its goal's number reaches this (hundredths); null for none. */
    val untilX100: Long? = null,
) {
    /** The goal's number as Goals' settings write it ("100 km", "£2,000"), for [Goals.setMetric]; null for none. */
    val targetText: String? get() = targetX100?.let { GoalMetricRules.format(it, unit) }
    val isGoal: Boolean get() = kind == GoalPlanKind.GOAL
    val isHabit: Boolean get() = kind == GoalPlanKind.HABIT
    val isTask: Boolean get() = kind == GoalPlanKind.TASK
    /** For Swift: [dueDay], [untilDay] and [day] with -1 for none. */
    val dueDayOrNeg: Long get() = dueDay ?: -1
    val dayOrNeg: Long get() = day ?: -1
}

/** What Plan my goals proposes; nothing of it exists until he keeps it. */
data class GoalPlan(val rows: List<GoalPlanRow>) {
    val isEmpty: Boolean get() = rows.none { it.isHabit || it.isTask || (it.isGoal && it.existingGoalId == null) }
    val newGoals: Int get() = rows.count { it.isGoal && it.existingGoalId == null }
    val habits: Int get() = rows.count { it.isHabit }
    val tasks: Int get() = rows.count { it.isTask }
}
