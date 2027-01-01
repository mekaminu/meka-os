package os.meka.core.domain

/** "What are my office tasks today?" as read: the [tag] it names and the day it asks about ([tomorrow] or today). */
data class TagAskQuestion(val tag: TaskTag, val tomorrow: Boolean)

/** One row of a tag's answer: the task's title, its own time ("10:00") or null, and whether it is done. */
data class TagAskRow(val title: String, val time: String?, val done: Boolean)

/**
 * Coloured tags, slice 5 (Meka 2027-01-01 10:46: "Obi can answer 'what are my office tasks today?'"). Plain, non-AI
 * rules: the question ([request]) is answered on the device from the Day list's rows for today or tomorrow ([answer]),
 * the same in typed Ask, Talk and on the Mac. Anything wider ("office tasks this week") goes to Obi, whose task lines
 * carry each task's tag ([AskRules.context]). Obi putting a tag on a task he adds is [AskRules.card]'s: a "#office" in
 * add_task's title. His own data only, never untrusted.
 */
object TagAskRules {
    /** Most tasks one answer names; the rest are counted ("and 2 more"). */
    const val MAX_NAMED = 6

    private fun words(q: String): String = q.lowercase()
        .replace('’', '\'')
        .replace(Regex("[^a-z0-9'# ]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    /** A request to change something ("add an office task", "tag it home") is the AI's, not a question. */
    private val CHANGE = Regex("^(add|create|set|make|new|remind|put|move|delete|remove|mark|tick|drop|rename|change|start|stop|tag|plan|schedule)\\b")
    private val TASKS = Regex("\\b(tasks?|to ?dos?|jobs)\\b")
    private val ASKS = Regex("\\b(what|whats|what's|which|show|list|read|any|anything|have|got|how many|tell)\\b")
    /** A day other than today or tomorrow: left to Obi, whose lines carry the tags. */
    private val OTHER_DAY = Regex("\\b(yesterday|week|weekend|month|monday|tuesday|wednesday|thursday|friday|saturday|sunday|next|last|overdue|later)\\b")
    private val TOMORROW = Regex("\\b(tomorrow|tomorrows|tmrw)\\b")

    /** Words he may say for a tag that is named otherwise (the old areas): "work" for Office, "house" for Home. */
    private val ALIASES = mapOf("work" to "office", "house" to "home", "friend" to "friends")

    private fun singular(k: String): String = if (k.length > 3 && k.endsWith("s")) k.dropLast(1) else k

    /** The tag a word (or two words, "side hustle") names exactly, plurals aside; null when none does. */
    private fun named(word: String, tags: List<TaskTag>): TaskTag? {
        val k = TaskTagRules.key(word.removePrefix("#"))
        if (k.length < 2) return null
        tags.firstOrNull { singular(TaskTagRules.key(it.name)) == singular(k) }?.let { return it }
        val alias = ALIASES[k] ?: return null
        return tags.firstOrNull { it.id == alias } ?: tags.firstOrNull { TaskTagRules.key(it.name) == alias }
    }

    /**
     * [q] asks for the tasks one of his [tags] is on, today or tomorrow: "what are my office tasks today?", "any
     * #family tasks tomorrow?", "show my home tasks". Null when it doesn't, names no tag, or asks about another day.
     */
    fun request(q: String, tags: List<TaskTag>): TagAskQuestion? {
        if (tags.isEmpty()) return null
        val t = words(q).removePrefix("hey obi ").removePrefix("obi ").removePrefix("navilife ").removePrefix("please ").trim()
        if (t.isEmpty() || CHANGE.containsMatchIn(t) || !TASKS.containsMatchIn(t) || !ASKS.containsMatchIn(t)) return null
        if (OTHER_DAY.containsMatchIn(t)) return null
        val ws = t.split(' ')
        var tag: TaskTag? = null
        for (i in ws.indices) {
            val two = if (i + 1 < ws.size) named(ws[i] + ws[i + 1], tags) else null
            val hit = two ?: named(ws[i], tags) ?: continue
            if (tag != null && tag.id != hit.id) return null // two tags: Obi's to answer
            tag = hit
        }
        return tag?.let { TagAskQuestion(it, TOMORROW.containsMatchIn(t)) }
    }

    /** The answer's rows from the day's Day list: those showing the tag, in the list's order. */
    fun rows(view: DayListView?, tagId: String): List<TagAskRow> =
        view?.tagged(tagId)?.rows.orEmpty().map { TagAskRow(TaskTitleRules.display(it.title), it.time?.takeIf { _ -> it.timeIsSet }, it.done) }

    /**
     * "3 Office tasks today: Call the bank at 10:00, Send the report and Book the MOT. 1 more is done."
     * "Nothing tagged Office today." · "Both Office tasks today are done."
     */
    fun answer(q: TagAskQuestion, rows: List<TagAskRow>): String {
        val name = q.tag.name
        val day = if (q.tomorrow) "tomorrow" else "today"
        if (rows.isEmpty()) return "Nothing tagged $name $day."
        val open = rows.filter { !it.done }
        val done = rows.size - open.size
        if (open.isEmpty()) return when (done) {
            1 -> "Your one $name task $day is done."
            2 -> "Both $name tasks $day are done."
            else -> "All $done $name tasks $day are done."
        }
        val named = open.take(MAX_NAMED).map { r -> r.title + (r.time?.let { " at $it" } ?: "") }.toMutableList()
        val more = open.size - named.size
        if (more > 0) named += "$more more"
        val list = if (named.size == 1) named[0] else named.dropLast(1).joinToString(", ") + " and " + named.last()
        val head = if (open.size == 1) "One $name task $day" else "${open.size} $name tasks $day"
        val tail = when (done) {
            0 -> ""
            1 -> " 1 more is done."
            else -> " $done more are done."
        }
        return "$head: $list.$tail"
    }

    /**
     * Whether [q] talks about tags: says "tag", "tags" or "tagged", or names one of his [tags] ("add call the bank for
     * the office"). Only then does Ask send [tagsLine], so every other question carries nothing more.
     */
    fun mentionsTag(q: String, tags: List<TaskTag>): Boolean {
        if (tags.isEmpty()) return false
        val ws = words(q).split(' ').filter { it.isNotEmpty() }
        if (ws.any { it == "tag" || it == "tags" || it == "tagged" }) return true
        return ws.indices.any { i -> named(ws[i], tags) != null || (i + 1 < ws.size && named(ws[i] + ws[i + 1], tags) != null) }
    }

    /** Obi's lines: a task's tag as a part of its line ("tag Office"), null for none. */
    fun linePart(task: Task, tags: List<TaskTag>): String? = TaskTagRules.tagOf(task, tags)?.let { "tag ${it.name}" }

    /** The line telling Obi which tags he has and how to put one on a task he adds. */
    fun tagsLine(tags: List<TaskTag>): String? = tags.takeIf { it.isNotEmpty() }?.let { list ->
        "his tags: " + list.joinToString(", ") { it.name } + " (put one on a task he adds with #name in its title)"
    }
}
