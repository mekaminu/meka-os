package os.meka.core.facade

import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import os.meka.core.domain.CaptureOutcome
import os.meka.core.domain.TagColour
import os.meka.core.sync.InMemoryReplicaStore
import os.meka.core.sync.InMemoryServerOpStore
import os.meka.core.sync.SyncService
import os.meka.core.testing.FaultyTransport
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Coloured tags on tasks, slice 1 (Meka 2027-01-01): add a tag, put tags on tasks by typing and from the sheet, filter
 * by one, delete one and undo, and the Mac sees the same tags.
 */
class TaskTagsFacadeTest {
    private var now = 1_791_476_100_000L // Thu 8 Oct 2026, 17:15 in London
    private val service = SyncService(InMemoryServerOpStore())

    private fun core(device: String) = MekaCore(
        householdId = "hh", deviceId = device, store = InMemoryReplicaStore(), transport = FaultyTransport(service),
        secureRandom = Random(device.hashCode()), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    @Test
    fun addTagFilterDeleteAndTheMacSeesIt() = runTest {
        val fold = core("android"); val mac = core("mac")
        fold.tick()
        assertEquals(listOf("Office", "Home", "Family", "Friends"), fold.taskTags.value.map { it.name })

        // Add one, a name already there is refused.
        val gym = fold.addTaskTag("Gym", TagColour.OLIVE)!!
        assertNull(fold.addTaskTag(" office ", null))
        assertNull(fold.addTaskTag("  ", null))
        assertEquals("Gym", fold.taskTags.value.last().name)

        // Tag while adding: Today's capture and the Day list's add bar.
        val typed = fold.captureTyped("Call the bank #office") as CaptureOutcome.TaskAdded
        now += 1_000L
        val day = fold.weekBoard.value.todayEpochDay
        val added = fold.addToDayList("Leg day 1h tag gym\nPick up Sam #fam", day)!!
        val all = fold.allTasksForTest()
        val bank = all.first { it.id == typed.taskId }
        assertEquals("Call the bank", bank.title)
        assertEquals("Office", fold.tagPill(bank)?.name)
        val leg = all.first { it.id == added.ids[0] }
        assertEquals("Leg day", leg.title)
        assertEquals(TagColour.OLIVE, fold.tagPill(leg)?.colour)
        assertEquals("Family", fold.tagPill(all.first { it.id == added.ids[1] })?.name)

        // The task sheet's Tag row, and its Undo.
        assertEquals("“Call the bank” · Home", fold.setTaskTag(bank.id, "home"))
        assertEquals("Home", fold.tagPill(fold.allTasksForTest().first { it.id == bank.id })?.name)
        fold.undoTaskTag()
        assertEquals("Office", fold.tagPill(fold.allTasksForTest().first { it.id == bank.id })?.name)

        // Filter: only the office task.
        val ids = fold.allTasksForTest().map { it.id }
        assertEquals(listOf(bank.id), fold.taskIdsTagged(ids, "office"))
        assertEquals(ids, fold.taskIdsTagged(ids, null))
        assertTrue(fold.tagChips("office").first { it.tagId == "office" }.selected)

        // Rename, recolour and move, then the Mac sees the same list.
        assertTrue(fold.renameTaskTag("office", "Work"))
        assertTrue(fold.recolourTaskTag("office", TagColour.SLATE))
        assertTrue(fold.moveTaskTag(gym, 0))
        fold.syncNow(); mac.syncNow()
        assertEquals(listOf("Gym", "Work", "Home", "Family", "Friends"), mac.taskTags.value.map { it.name })
        assertEquals(TagColour.SLATE, mac.taskTags.value[1].colour)
        assertEquals("Work", mac.tagPill(mac.allTasksForTest().first { it.id == bank.id })?.name)

        // Delete with Undo: the tag leaves its tasks, and comes back with them.
        assertEquals("Removed the Gym tag", mac.removeTaskTag(gym))
        assertNull(mac.tagPill(mac.allTasksForTest().first { it.id == leg.id }))
        assertEquals(emptyList(), mac.taskIdsTagged(ids, gym))
        mac.restoreTaskTag(gym)
        assertNotNull(mac.tagPill(mac.allTasksForTest().first { it.id == leg.id }))
        mac.removeTaskTag(gym)
        mac.syncNow(); fold.syncNow()
        assertEquals(listOf("Work", "Home", "Family", "Friends"), fold.taskTags.value.map { it.name })

        // Taking a tag off shows none, even for a task whose area used to give it one.
        fold.setTaskTag(bank.id, null)
        assertNull(fold.tagPill(fold.allTasksForTest().first { it.id == bank.id }))
    }

    @Test
    fun theDayListShowsEachRowsTagAndFiltersByOne() = runTest {
        val fold = core("android")
        fold.tick()
        val day = fold.weekBoard.value.todayEpochDay
        val added = fold.addToDayList("Call the bank #office\nPick up Sam #family\nWater the plants", day)!!
        now += 1_000L
        fold.tick()
        val v = fold.dayList(fold.weekBoard.value, day, timesOn = true)!!
        val byId = v.rows.associateBy { it.id }
        assertEquals("Office", byId.getValue(added.ids[0]).tag?.name)
        assertEquals("Family", byId.getValue(added.ids[1]).tag?.name)
        assertNull(byId.getValue(added.ids[2]).tag)
        assertTrue(byId.getValue(added.ids[0]).spoken.contains("Office tag"))

        // The filter row: Office keeps only the office row; All keeps every row; the day's total stays the whole day's.
        val office = v.tagged("office")
        assertEquals(listOf(added.ids[0]), office.rows.map { it.id })
        assertEquals(v.total, office.total)
        assertEquals(v.rows, v.tagged(null).rows)
        assertTrue(v.tagged("friends").isEmpty)
        assertEquals("Nothing tagged Friends on this day", os.meka.core.domain.TaskTagRules.noneTagged("Friends"))
        assertEquals("Show Office tasks, showing",
            os.meka.core.domain.TaskTagRules.chipSpoken(fold.tagChips("office").first { it.tagId == "office" }))
        assertEquals("Show all tasks", os.meka.core.domain.TaskTagRules.chipSpoken(fold.tagChips("office").first()))

        // A recolour reaches the row's pill.
        fold.recolourTaskTag("office", TagColour.TEAL)
        val again = fold.dayList(fold.weekBoard.value, day, timesOn = true)!!
        assertEquals(TagColour.TEAL, again.rows.first { it.id == added.ids[0] }.tag?.colour)
    }

    @Test
    fun goalsTopPrioritiesAndTheCalendarShowTheTag() = runTest {
        val fold = core("android")
        fold.tick()
        // Goals: a goal's task and a Top priority carry their tag's pill.
        val goal = fold.addGoal("Get fitter", null, os.meka.core.domain.GoalHorizon.YEAR)
        val gym = (fold.captureTyped("Book a gym induction #home") as CaptureOutcome.TaskAdded).taskId
        fold.setTaskGoal(gym, goal)
        val loose = (fold.captureTyped("Sort the loft #family") as CaptureOutcome.TaskAdded).taskId
        now += 1_000L
        fold.tick()
        assertEquals("Home", fold.goalToday(goal).tasks.first { it.id == gym }.tag?.name)
        fold.addTopPriority(loose)
        val row = fold.topPriorities().rows.first { it.id == loose }
        assertEquals("Family", row.tag?.name)
        fold.setTaskTag(loose, null)
        assertNull(fold.topPriorities().rows.first { it.id == loose }.tag)

        // The Calendar's week: a tagged task's chip or block carries the tag (a dot) and says it.
        val day = fold.weekBoard.value.todayEpochDay
        val added = fold.addToDayList("Call the bank #office\nWater the plants", day)!!
        now += 1_000L
        fold.tick()
        val grid = fold.calendarWeek(fold.weekBoard.value, day, 1)
        val chip = grid.days[0].chips.firstOrNull { it.taskId == added.ids[0] }
        val block = grid.days[0].taskBlocks.firstOrNull { it.taskId == added.ids[0] }
        val tag = chip?.tag ?: block?.tag
        assertEquals(fold.taskTags.value.first { it.id == "office" }.colour, tag?.colour)
        assertTrue((chip?.spoken ?: block!!.spoken).contains("Office tag"))
        val plain = grid.days[0].chips.firstOrNull { it.taskId == added.ids[1] }?.tag
            ?: grid.days[0].taskBlocks.firstOrNull { it.taskId == added.ids[1] }?.tag
        assertNull(plain)
    }

    @Test
    fun aChipSaysItsTagAfterItsTitle() {
        val pill = os.meka.core.domain.TagPill("office", "Office", TagColour.values().first())
        val r = os.meka.core.domain.CalendarWeekRules
        assertEquals("Task Ring Sam, Office tag", r.chipSpoken("Task Ring Sam", "Ring Sam", pill))
        assertEquals("Task Ring Sam, then Alex, Office tag, at 09:00", r.chipSpoken("Task Ring Sam, then Alex, at 09:00", "Ring Sam, then Alex", pill))
    }
}
