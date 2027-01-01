package os.meka.core.domain

import os.meka.core.sync.FieldValue
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TaskTagsTest {
    private fun task(title: String = "Call Alex", area: String? = null, tag: String? = null) = Task(
        id = title, title = title, notes = null, lifecycle = Lifecycle.ACTIVE, dueAtMs = null, scheduledAtMs = null,
        estimateMinutes = null, priority = 0, goalId = null, somedayKind = null, createdAtMs = 0, completedAtMs = null,
        hasConflict = false, area = area, tag = tag,
    )

    private fun lum(rgb: Long): Double {
        fun ch(v: Long): Double { val c = v / 255.0; return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * ch(rgb shr 16 and 0xFF) + 0.7152 * ch(rgb shr 8 and 0xFF) + 0.0722 * ch(rgb and 0xFF)
    }
    private fun contrast(a: Long, b: Long): Double { val x = lum(a); val y = lum(b); return (max(x, y) + 0.05) / (min(x, y) + 0.05) }

    private fun hue(rgb: Long): Double {
        val r = (rgb shr 16 and 0xFF) / 255.0; val g = (rgb shr 8 and 0xFF) / 255.0; val b = (rgb and 0xFF) / 255.0
        val mx = max(r, max(g, b)); val mn = min(r, min(g, b)); val d = mx - mn
        if (d == 0.0) return -1.0
        val h = when (mx) { r -> ((g - b) / d).mod(6.0); g -> (b - r) / d + 2; else -> (r - g) / d + 4 } * 60
        return h
    }

    @Test
    fun theEightColoursReadOnBothThemesDifferInLightnessAndAreNeverGold() {
        assertEquals(8, TagColour.entries.size)
        val darkSurfaces = listOf(0x000000L, 0x0E0E10L, 0x17171AL)
        val lightSurfaces = listOf(0xFAFAF7L, 0xFFFFFFL, 0xF2F1ECL)
        for (c in TagColour.entries) {
            darkSurfaces.forEach { assertTrue(contrast(c.dark, it) >= 4.5, "${c.label} on dark") }
            lightSurfaces.forEach { assertTrue(contrast(c.light, it) >= 4.5, "${c.label} on light") }
            for (rgb in listOf(c.dark, c.light)) {
                val h = hue(rgb)
                assertFalse(h in 35.0..55.0, "${c.label} is too near gold")
            }
        }
        for (a in TagColour.entries) for (b in TagColour.entries) if (a != b) {
            assertTrue(contrast(a.dark, b.dark) >= 1.08, "${a.label} and ${b.label} too alike in lightness (dark)")
            assertTrue(contrast(a.light, b.light) >= 1.08, "${a.label} and ${b.label} too alike in lightness (light)")
        }
    }

    @Test
    fun startsWithTheFourAndStoredFieldsLieOverThem() {
        assertEquals(listOf("Office", "Home", "Family", "Friends"), TaskTagRules.list(emptyMap()).map { it.name })
        val stored = mapOf(
            "office" to mapOf(TaskTagFields.NAME to FieldValue.Text("Work"), TaskTagFields.RANK to FieldValue.Int64(9000)),
            "friends" to mapOf(TaskTagFields.REMOVED to FieldValue.Bool(true)),
            "tx" to mapOf(TaskTagFields.NAME to FieldValue.Text("Gym"), TaskTagFields.COLOUR to FieldValue.Text("OLIVE"), TaskTagFields.RANK to FieldValue.Int64(5000)),
        )
        val tags = TaskTagRules.list(stored)
        assertEquals(listOf("Home", "Family", "Gym", "Work"), tags.map { it.name })
        assertEquals(TagColour.BLUE, tags.last().colour)
        assertEquals(TagColour.OLIVE, tags[2].colour)
    }

    @Test
    fun areasHeSetCarryOverButGuessesNeverDo() {
        val tasks = listOf(task("Boiler quote", area = "HOUSE"), task("Invoice Sam", area = "SIDE_HUSTLE"), task("Team meeting"))
        val tags = TaskTagRules.list(emptyMap(), TaskTagRules.areasUsed(tasks))
        assertEquals(listOf("Office", "Home", "Family", "Friends", "Side hustle"), tags.map { it.name })
        assertEquals("Home", TaskTagRules.tagOf(tasks[0], tags)?.name)
        assertEquals("Side hustle", TaskTagRules.pill(tasks[1], tags)?.name)
        // "Team meeting" is only guessed as Work: no tag.
        assertNull(TaskTagRules.tagOf(tasks[2], tags))
        // A tag he set wins over the area; NONE takes both off.
        assertEquals("Family", TaskTagRules.tagOf(task(area = "HOUSE", tag = "family"), tags)?.name)
        assertNull(TaskTagRules.tagOf(task(area = "HOUSE", tag = TaskTagRules.NONE), tags))
        // A removed tag shows on nothing.
        assertNull(TaskTagRules.tagOf(task(tag = "gone"), tags))
        assertEquals(listOf("Boiler quote"), TaskTagRules.filter(tasks, tags, "home").map { it.title })
        assertEquals(3, TaskTagRules.filter(tasks, tags, null).size)
    }

    @Test
    fun typingATagReadsItOutOfTheTitle() {
        val tags = TaskTagRules.list(mapOf("sh" to mapOf(TaskTagFields.NAME to FieldValue.Text("Side hustle"))))
        assertEquals(TaggedText("Call the bank", "office"), TaskTagRules.extract("Call the bank #office", tags))
        assertEquals(TaggedText("Call the bank", "office"), TaskTagRules.extract("#Office Call the bank", tags))
        assertEquals(TaggedText("Book the party", "family"), TaskTagRules.extract("Book the party tag family", tags))
        assertEquals(TaggedText("Send quote", "sh"), TaskTagRules.extract("Send quote tag side hustle", tags))
        assertEquals(TaggedText("Send quote", "sh"), TaskTagRules.extract("Send quote #sidehustle", tags))
        // "#fam" starts only Family; "#f" is too short; "#fr" is Friends.
        assertEquals("family", TaskTagRules.extract("Party #fam", tags).tagId)
        assertEquals(TaggedText("Party #f", null), TaskTagRules.extract("Party #f", tags))
        assertEquals("friends", TaskTagRules.extract("Drinks #fr", tags).tagId)
        // A word naming no tag stays as typed; "price tag" alone is not a tag.
        assertEquals(TaggedText("Fix #3 on the list", null), TaskTagRules.extract("Fix #3 on the list", tags))
        assertEquals(TaggedText("Check the price tag", null), TaskTagRules.extract("Check the price tag", tags))
        assertEquals(TaggedText("Buy price tag gun", null), TaskTagRules.extract("Buy price tag gun", tags))
    }

    @Test
    fun theDayListReadsTagsBeforeAreas() {
        val tags = TaskTagRules.DEFAULTS
        assertEquals(DayListEntry("Call Sam", 30, null, null, "home"), DayListRules.parse("Call Sam 30m #home", tags))
        // No tag named "work": the old area word still works (and shows Office through it).
        assertEquals(DayListEntry("Feedbacks", null, null, BoardArea.WORK, null), DayListRules.parse("Feedbacks #work", tags))
        assertEquals(listOf("office", "friends"), DayListRules.pasted("- A #office\n- B tag friends", tags).map { it.tagId })
    }

    @Test
    fun namesOrderAndChips() {
        val tags = TaskTagRules.DEFAULTS
        assertNull(TaskTagRules.cleanName("   "))
        assertEquals("Kids club", TaskTagRules.cleanName("  Kids   club \n"))
        assertTrue(TaskTagRules.taken("office", tags))
        assertFalse(TaskTagRules.taken("Office", tags, exceptId = "office"))
        assertEquals(TagColour.VIOLET, TaskTagRules.nextColour(tags))
        val ranks = TaskTagRules.reorder(tags, "friends", 0)!!
        assertEquals(listOf("friends", "office", "home", "family"), ranks.entries.sortedBy { it.value }.map { it.key })
        assertNull(TaskTagRules.reorder(tags, "office", 0))
        val chips = TaskTagRules.chips(tags, "home")
        assertEquals(listOf("All", "Office", "Home", "Family", "Friends"), chips.map { it.label })
        assertEquals(listOf(false, false, true, false, false), chips.map { it.selected })
        assertTrue(TaskTagRules.chips(tags, "gone")[0].selected)
        assertEquals("“Call the bank” · Office", TaskTagRules.line("Call the bank", tags[0]))
        assertEquals("“Call the bank” · no tag", TaskTagRules.line("Call the bank", null))
        assertTrue(abs(TaskTagRules.RANK_STEP) > 0)
    }
}
