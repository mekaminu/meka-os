package os.meka.core.domain

import os.meka.core.sync.EntitySnapshot
import os.meka.core.sync.FieldValue
import os.meka.core.sync.Replica
import os.meka.core.sync.fv

/**
 * Coloured tags on tasks (Meka 2027-01-01 10:46: "tags like office, home, friend, family"). The eight calm colours a
 * tag can have, the same on the Fold and the Mac: each reads at 4.5:1 or more on the dark and the light surfaces, and
 * they differ in lightness as well as hue (so two tags never tell apart by hue alone). Never gold: gold is for what can
 * be tapped. [dark] and [light] are 0xRRGGBB for each theme; the pill's tint is the same colour, faint.
 */
enum class TagColour(val label: String, val dark: Long, val light: Long) {
    VIOLET("Violet", 0x9370EC, 0x7359C6),
    BLUE("Blue", 0x5199E0, 0x2A67A1),
    SLATE("Slate", 0x96A3B3, 0x505E72),
    ROSE("Rose", 0xEE92B2, 0x923558),
    CLAY("Clay", 0xEAAB79, 0x794114),
    TEAL("Teal", 0x86D1CA, 0x15514C),
    GREEN("Green", 0xA6DBB1, 0x1C4B25),
    OLIVE("Olive", 0xD7DEAD, 0x3A3F11),
}

/** One of his tags: [name] ("Office") and its [colour], in his order ([rank], smaller first). */
data class TaskTag(val id: String, val name: String, val colour: TagColour, val rank: Long)

/** A task row's tag pill: the dot's colour and the name beside it ("● Office"). */
data class TagPill(val tagId: String, val name: String, val colour: TagColour)

/** A chip of the Day list's and board's filter row: "All" ([tagId] null) or one tag, [selected] when lit. */
data class TagFilterChip(val tagId: String?, val label: String, val colour: TagColour?, val selected: Boolean)

/** What typing "#office" or "tag office" left: the title without the word, and the tag it named (or null). */
data class TaggedText(val text: String, val tagId: String?)

/** A task tag's fields (additive, Lww: a rename, recolour, move, removal or its Undo, the latest on any device wins). */
object TaskTagFields {
    const val NAME = "name"
    const val COLOUR = "colour"
    const val RANK = "rank"
    /** True once removed; Undo sets it back to false. Not `deleted`, so Undo can bring it back. */
    const val REMOVED = "removed"
}

/**
 * Tags, pure and the same on both apps.
 *
 * - **His list** starts with [DEFAULTS] (Office, Home, Family, Friends). They are never written until he changes one,
 *   so a new Mac can't overwrite the Fold's rename with a fresh "Office": a stored tag's fields lie over its default.
 * - **Areas carry over**: a task he filed under an area before tags (Work, House, Family, Side hustle, Money) shows the
 *   matching tag ([FROM_AREA]); Side hustle and Money appear in the list only once a task is filed there. Navilife's
 *   guessed areas never become tags: a tag is only ever one he set.
 * - **One tag per task** to start ([TaskFields.TAG]: a tag id, or [NONE] once he takes it off).
 * - **Typing one**: "#office" or "tag office" in what he adds names a tag by its name (spaces and dashes aside, case
 *   aside), or by the start of it when only one tag starts that way ("#fam"); the words leave the title ([extract]).
 */
object TaskTagRules {
    /** Stored on a task when he took its tag off (no area carries over after that). */
    const val NONE = "NONE"
    const val RANK_STEP = 1000L
    const val MAX_NAME = 24
    const val MAX_TAGS = 20

    /** The eight colours in the swatches' order (the Mac draws them from this list). */
    val COLOURS: List<TagColour> = TagColour.entries.toList()

    const val SETTINGS_TITLE = "Tags"
    const val ROW_TITLE = "Tag"
    const val NO_TAG = "No tag"
    const val ALL = "All"
    const val ONE_PER_TASK = "One tag per task for now"
    const val NEW_TAG = "New tag"
    /** Settings → Tags' row line and its ⓘ. */
    const val ROW_LINE = "Office, Home, Family · a colour each"
    const val INTRO = "Put one on a task in its Tag row, or type it as you add: \"Call the bank #office\". Tap a tag to rename, recolour, move or delete it."
    const val ADD = "Add"
    const val DELETE = "Delete"
    const val MOVE_UP = "Move up"
    const val MOVE_DOWN = "Move down"
    const val COLOUR = "Colour"
    /** Why an Add or a rename didn't take. */
    const val NAME_TAKEN = "There's a tag with that name already"
    const val LIST_FULL = "That's 20 tags, the most there can be"

    /** The row's spoken line: "Office tag, blue, 2 of 4". */
    fun spoken(tag: TaskTag, index: Int, count: Int): String = "${tag.name} tag, ${tag.colour.label.lowercase()}, ${index + 1} of $count"

    val DEFAULTS: List<TaskTag> = listOf(
        TaskTag("office", "Office", TagColour.BLUE, 1 * RANK_STEP),
        TaskTag("home", "Home", TagColour.TEAL, 2 * RANK_STEP),
        TaskTag("family", "Family", TagColour.CLAY, 3 * RANK_STEP),
        TaskTag("friends", "Friends", TagColour.ROSE, 4 * RANK_STEP),
    )

    /** The two areas with no default tag, shown as tags once a task is filed there. */
    private val AREA_EXTRAS: Map<BoardArea, TaskTag> = mapOf(
        BoardArea.SIDE_HUSTLE to TaskTag("side-hustle", "Side hustle", TagColour.VIOLET, 5 * RANK_STEP),
        BoardArea.MONEY to TaskTag("money", "Money", TagColour.GREEN, 6 * RANK_STEP),
    )

    /** The tag an area he set becomes. */
    val FROM_AREA: Map<BoardArea, String> = mapOf(
        BoardArea.WORK to "office",
        BoardArea.HOUSE to "home",
        BoardArea.FAMILY to "family",
        BoardArea.SIDE_HUSTLE to "side-hustle",
        BoardArea.MONEY to "money",
    )

    private fun base(id: String): TaskTag? = DEFAULTS.firstOrNull { it.id == id } ?: AREA_EXTRAS.values.firstOrNull { it.id == id }

    /**
     * His tags in order: the defaults (and Side hustle / Money when [areasUsed] holds them) with what he stored lying
     * over them, then the tags he made; removed ones left out.
     */
    fun list(stored: Map<String, Map<String, FieldValue>>, areasUsed: Set<BoardArea> = emptySet()): List<TaskTag> {
        val ids = LinkedHashSet<String>()
        DEFAULTS.forEach { ids += it.id }
        AREA_EXTRAS.forEach { (area, tag) -> if (area in areasUsed) ids += tag.id }
        ids += stored.keys
        return ids.mapNotNull { id -> read(id, stored[id]) }.sortedWith(compareBy({ it.rank }, { it.name.lowercase() }))
    }

    /** One tag from its stored fields over its default; null when removed or never named. */
    fun read(id: String, fields: Map<String, FieldValue>?): TaskTag? {
        if (fields?.get(TaskTagFields.REMOVED)?.boolOrNull == true) return null
        val b = base(id)
        val name = fields?.get(TaskTagFields.NAME)?.textOrNull ?: b?.name ?: return null
        val colour = fields?.get(TaskTagFields.COLOUR)?.textOrNull?.let { c -> TagColour.entries.firstOrNull { it.name == c } }
            ?: b?.colour ?: TagColour.SLATE
        val rank = fields?.get(TaskTagFields.RANK)?.longOrNull ?: b?.rank ?: Long.MAX_VALUE / 2
        return TaskTag(id, name, colour, rank)
    }

    /** The areas his tasks have stored (not guessed), so Side hustle and Money show up as tags when used. */
    fun areasUsed(tasks: List<Task>): Set<BoardArea> =
        tasks.mapNotNullTo(HashSet()) { t -> if (t.tag == null) BoardAreaRules.stored(t.area) else null }

    /** The tag a task shows: the one he set, none once taken off, else the tag of the area he set; null for none. */
    fun tagIdOf(task: Task, tags: List<TaskTag>): String? {
        val id = when (val raw = task.tag) {
            NONE -> return null
            null -> BoardAreaRules.stored(task.area)?.let { FROM_AREA[it] } ?: return null
            else -> raw
        }
        return id.takeIf { i -> tags.any { it.id == i } }
    }

    fun tagOf(task: Task, tags: List<TaskTag>): TaskTag? = tagIdOf(task, tags)?.let { id -> tags.first { it.id == id } }

    /** The pill a task row shows, or null for none. */
    fun pill(task: Task, tags: List<TaskTag>): TagPill? = tagOf(task, tags)?.let { TagPill(it.id, it.name, it.colour) }

    /** The tasks showing [tagId]; every one for null ("All"). */
    fun filter(tasks: List<Task>, tags: List<TaskTag>, tagId: String?): List<Task> =
        if (tagId == null) tasks else tasks.filter { tagIdOf(it, tags) == tagId }

    /** The filter row: "All", then each tag, the chosen one lit ("All" when [selected] is gone or null). */
    fun chips(tags: List<TaskTag>, selected: String?): List<TagFilterChip> {
        val sel = selected?.takeIf { s -> tags.any { it.id == s } }
        return listOf(TagFilterChip(null, ALL, null, sel == null)) + tags.map { TagFilterChip(it.id, it.name, it.colour, it.id == sel) }
    }

    /** A name cleaned for storing: one line, single spaces, at most [MAX_NAME]; null when empty. */
    fun cleanName(name: String): String? =
        name.replace('\n', ' ').split(' ').filter { it.isNotBlank() }.joinToString(" ").take(MAX_NAME).trim().ifEmpty { null }

    /** The key a name is matched by: letters and digits only, lower case ("Side hustle" → "sidehustle"). */
    fun key(name: String): String = name.lowercase().filter { it.isLetterOrDigit() }

    /** Whether [name] is already one of [tags] (other than [exceptId]). */
    fun taken(name: String, tags: List<TaskTag>, exceptId: String? = null): Boolean =
        tags.any { it.id != exceptId && key(it.name) == key(name) }

    /** The tag [word] names: its whole name, else the only tag starting with it (two letters at least); else null. */
    fun match(word: String, tags: List<TaskTag>): TaskTag? {
        val k = key(word)
        if (k.isEmpty()) return null
        tags.firstOrNull { key(it.name) == k }?.let { return it }
        if (k.length < 2) return null
        return tags.filter { key(it.name).startsWith(k) }.singleOrNull()
    }

    /** A colour for a new tag: the first not yet used, else the one used least. */
    fun nextColour(tags: List<TaskTag>): TagColour {
        val used = tags.groupingBy { it.colour }.eachCount()
        return TagColour.entries.firstOrNull { it !in used } ?: TagColour.entries.minByOrNull { used[it] ?: 0 }!!
    }

    /**
     * Reads "#office" (anywhere) or "tag office" / "tag: office" (a known tag after the word "tag") out of [text]: the
     * last one that names a tag wins; every word that named a tag leaves the text. Words naming no tag stay as typed.
     */
    fun extract(text: String, tags: List<TaskTag>): TaggedText {
        if (tags.isEmpty()) return TaggedText(text, null)
        val words = text.split(' ').toMutableList()
        var found: String? = null
        var i = 0
        while (i < words.size) {
            val w = words[i]
            if (w.length > 1 && w[0] == '#' && w[1].isLetter()) {
                val hit = match(w.substring(1).trimEnd(',', '.', ';', '!', '?'), tags)
                if (hit != null) { found = hit.id; words.removeAt(i); continue }
            } else if (w.lowercase().trimEnd(':') == "tag" && i + 1 < words.size) {
                // "tag side hustle": try the two words after it first, then one.
                val two = if (i + 2 < words.size) match(words[i + 1] + words[i + 2], tags)?.takeIf { key(it.name) == key(words[i + 1] + words[i + 2]) } else null
                val hit = two ?: match(words[i + 1].trimEnd(',', '.', ';', '!', '?'), tags)
                if (hit != null) {
                    found = hit.id
                    repeat(if (two != null) 3 else 2) { words.removeAt(i) }
                    continue
                }
            }
            i++
        }
        if (found == null) return TaggedText(text, null)
        return TaggedText(words.filter { it.isNotEmpty() }.joinToString(" ").trim().trim(',', ';', '·', '-').trim(), found)
    }

    /** The ranks after moving [id] to place [to] in [tags] (id → rank, every tag renumbered [RANK_STEP] apart). */
    fun reorder(tags: List<TaskTag>, id: String, to: Int): Map<String, Long>? {
        val from = tags.indexOfFirst { it.id == id }
        if (from < 0) return null
        val list = tags.toMutableList()
        val t = list.removeAt(from)
        list.add(to.coerceIn(0, list.size), t)
        if (list == tags) return null
        return list.mapIndexed { i, tag -> tag.id to (i + 1) * RANK_STEP }.toMap()
    }

    /** The undo bar's line after a removal: "Removed the Office tag". */
    fun removedLine(name: String): String = "Removed the $name tag"

    /** The filter row's lit tag with no rows on the day: "Nothing tagged Office on this day". */
    fun noneTagged(name: String): String = "Nothing tagged $name on this day"

    /** The filter row's words to a screen reader: "Show Office tasks", "Show all tasks". */
    fun chipSpoken(chip: TagFilterChip): String =
        (if (chip.tagId == null) "Show all tasks" else "Show ${chip.label} tasks") + if (chip.selected) ", showing" else ""

    /** The undo bar's line after tagging: "“Call the bank” · Office", "“Call the bank” · no tag". */
    fun line(title: String, tag: TaskTag?): String = "“${TaskTitleRules.display(title)}” · " + (tag?.name ?: NO_TAG.lowercase())
}

/** His tags on the replica: read, add, rename, recolour, move, remove and its Undo. */
class TaskTags(private val replica: Replica, private val ids: () -> String) {
    private fun stored(): Map<String, Map<String, FieldValue>> =
        replica.entities(EntityTypes.TASK_TAG).associate { s: EntitySnapshot -> s.ref.entityId to s.fields }

    fun all(tasks: List<Task>): List<TaskTag> = TaskTagRules.list(stored(), TaskTagRules.areasUsed(tasks))

    /** Adds a tag last in the list; its id, or null when the name is empty, taken or the list is full. */
    fun add(name: String, colour: TagColour?, tasks: List<Task>): String? {
        val clean = TaskTagRules.cleanName(name) ?: return null
        val now = all(tasks)
        if (now.size >= TaskTagRules.MAX_TAGS || TaskTagRules.taken(clean, now)) return null
        val id = "t" + ids()
        val rank = (now.maxOfOrNull { it.rank } ?: 0L) + TaskTagRules.RANK_STEP
        replica.commitLocal(EntityTypes.TASK_TAG, id, mapOf(
            TaskTagFields.NAME to clean.fv(),
            TaskTagFields.COLOUR to (colour ?: TaskTagRules.nextColour(now)).name.fv(),
            TaskTagFields.RANK to rank.fv(),
            TaskTagFields.REMOVED to false.fv(),
        ))
        return id
    }

    /** Renames a tag; false when the name is empty or another tag has it. */
    fun rename(id: String, name: String, tasks: List<Task>): Boolean {
        val clean = TaskTagRules.cleanName(name) ?: return false
        val now = all(tasks)
        val tag = now.firstOrNull { it.id == id } ?: return false
        if (TaskTagRules.taken(clean, now, exceptId = id)) return false
        if (tag.name != clean) replica.commitLocal(EntityTypes.TASK_TAG, id, mapOf(TaskTagFields.NAME to clean.fv()))
        return true
    }

    fun recolour(id: String, colour: TagColour, tasks: List<Task>): Boolean {
        val tag = all(tasks).firstOrNull { it.id == id } ?: return false
        if (tag.colour != colour) replica.commitLocal(EntityTypes.TASK_TAG, id, mapOf(TaskTagFields.COLOUR to colour.name.fv()))
        return true
    }

    fun move(id: String, to: Int, tasks: List<Task>): Boolean {
        val ranks = TaskTagRules.reorder(all(tasks), id, to) ?: return false
        ranks.forEach { (tagId, rank) -> replica.commitLocal(EntityTypes.TASK_TAG, tagId, mapOf(TaskTagFields.RANK to rank.fv())) }
        return true
    }

    /** Removes a tag: it leaves the list and every task showing it shows none. Its name for the undo bar, or null. */
    fun remove(id: String, tasks: List<Task>): String? {
        val tag = all(tasks).firstOrNull { it.id == id } ?: return null
        replica.commitLocal(EntityTypes.TASK_TAG, id, mapOf(TaskTagFields.REMOVED to true.fv()))
        return tag.name
    }

    /** Undo of [remove]: the tag comes back, with its tasks. */
    fun restore(id: String) {
        replica.commitLocal(EntityTypes.TASK_TAG, id, mapOf(TaskTagFields.REMOVED to false.fv()))
    }
}
