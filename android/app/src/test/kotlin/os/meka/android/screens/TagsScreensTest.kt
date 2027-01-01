package os.meka.android.screens

import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import os.meka.android.ask.TAG_EDITOR_TAG
import os.meka.android.ask.TagsPane
import os.meka.android.ask.tagRowTag
import os.meka.android.ask.tagSwatchTag
import os.meka.android.calendar.EventUndo
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.android.today.TagSection
import os.meka.android.today.TodayActions
import os.meka.core.domain.GoalsView
import os.meka.core.domain.Lifecycle
import os.meka.core.domain.TagColour
import os.meka.core.domain.Task
import os.meka.core.domain.TaskTag
import os.meka.core.domain.TaskTagRules
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.fail

/**
 * Coloured tags on tasks, slice 2 (Meka 2027-01-01 10:46): Ask → Settings → Tags (his four to start, and a full page
 * with two of his own and one recoloured), on the Fold's cover screen in Dark and Light and on the open Fold; by hand,
 * a tag opens in place, a colour swatch recolours it, Move down moves it, Delete takes it away with Undo on the bar; and
 * the task sheet's Tag row ("No tag" then each tag) sets a tag. Saved under `tags/`. Invented names only (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class TagsScreensTest {
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = 1_798_800_000_000L // Fri 1 Jan 2027

    private fun core(): MekaCore = MekaCore(
        householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
        secureRandom = Random(71), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    private fun turns(ms: Long = 2_000L) {
        repeat((ms / 100).toInt()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
    }

    private fun until(what: String, done: () -> Boolean) {
        repeat(80) {
            if (done()) { turns(); return }
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
        }
        if (!done()) fail("never: $what")
        turns()
    }

    private fun shows(text: String): Boolean = ScreenShots.texts(compose).any { it.contains(text) }

    private fun pane(name: String, theme: ThemeChoice, full: Boolean, undo: EventUndo? = null, shoot: Boolean = true): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        val core = core()
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            if (full) {
                core.addTaskTag("Gym", null)
                core.addTaskTag("Side project", TagColour.OLIVE)
                core.recolourTaskTag("friends", TagColour.SLATE)
            }
            core.tick()
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) { TagsPane(core, undo, onClose = {}) }
            }
        }
        until("the tags drawn") { shows("Office") && shows("Friends") && (!full || shows("Side project")) }
        // By hand starts from the same page as cover-dark-start, so only its later states are shot (no copies).
        if (shoot) compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("tags", name))
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertShows(compose, name, TaskTagRules.SETTINGS_TITLE)
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        ScreenShots.assertReadable(compose, name, emptyList(), mustShow = false)
        // His four to start, in order, each a row saying its name and colour.
        val rows = listOf("office", "home", "family", "friends").map { id ->
            compose.onNode(hasTestTag(tagRowTag(id))).fetchSemanticsNode()
        }
        if (rows.zipWithNext().any { (a, b) -> a.boundsInRoot.top >= b.boundsInRoot.top }) fail("$name: the tags aren't in his order")
        return core
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun tagsCoverDark() { pane("cover-dark-start", ThemeChoice.DARK, full = false) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun tagsCoverFull() { pane("cover-dark-full", ThemeChoice.DARK, full = true) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun tagsCoverLight() { pane("cover-light-full", ThemeChoice.LIGHT, full = true) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun tagsInnerDark() { pane("inner-dark-full", ThemeChoice.DARK, full = true) }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun tagsByHand() {
        val undo = EventUndo()
        val core = pane("cover-dark-by-hand", ThemeChoice.DARK, full = false, undo = undo, shoot = false)
        // A tap opens Office in place: its name, the eight colours, Move down and Delete.
        compose.onNode(hasTestTag(tagRowTag("office"))).performClick()
        until("Office's editor") { compose.onAllNodes(hasTestTag(TAG_EDITOR_TAG)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("tags", "cover-dark-by-hand-open"))
        ScreenShots.assertWholeTargets(compose, "by hand open", everyTap = true)
        if (compose.onAllNodes(hasText(TaskTagRules.MOVE_UP)).fetchSemanticsNodes().isNotEmpty()) fail("the first tag offers Move up")
        // A swatch recolours it.
        compose.onNode(hasTestTag(tagSwatchTag(TagColour.VIOLET))).performClick()
        until("Office turned violet") { core.taskTags.value.first { it.id == "office" }.colour == TagColour.VIOLET }
        // Move down puts it after Home.
        compose.onNode(hasText(TaskTagRules.MOVE_DOWN) and hasClickAction()).performClick()
        until("Office moved down") { core.taskTags.value.map { it.id }.take(2) == listOf("home", "office") }
        // Delete takes it off the list, with Undo on the bar; Undo brings it back.
        compose.onNode(hasContentDescription("${TaskTagRules.DELETE} the Office tag") and hasClickAction()).performClick()
        until("Office deleted") { core.taskTags.value.none { it.id == "office" } && undo.offer != null }
        assertEquals(TaskTagRules.removedLine("Office"), undo.offer?.message)
        runBlocking { undo.offer?.undo?.invoke() }
        runBlocking { core.tick() }
        until("Office back") { core.taskTags.value.any { it.id == "office" } }
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun theTaskSheetsTagRowSetsATag() {
        val tags = listOf(
            TaskTag("office", "Office", TagColour.BLUE, 1000), TaskTag("home", "Home", TagColour.TEAL, 2000),
        )
        var current by mutableStateOf<String?>(null)
        val set = mutableListOf<String?>()
        val task = Task(
            id = "t1", title = "Call the bank", notes = null, lifecycle = Lifecycle.ACTIVE, dueAtMs = null, scheduledAtMs = null,
            estimateMinutes = null, priority = 0, goalId = null, somedayKind = null, createdAtMs = 0L, completedAtMs = null,
            hasConflict = false, checklist = emptyList(),
        )
        val actions = TodayActions(
            add = {}, complete = {}, select = {}, rename = { _, _ -> }, delete = {}, resolve = { _, _ -> },
            repeatChoices = { emptyList() }, setRepeat = { _, _ -> }, skip = {}, snooze = {},
            addStep = { _, _ -> }, setStepDone = { _, _ -> }, removeStep = {}, moveStep = { _, _, _ -> },
            untickAll = {}, someday = {}, goals = MutableStateFlow(GoalsView.EMPTY), setGoal = { _, _ -> },
            tags = MutableStateFlow(tags), tagIdOf = { current }, setTag = { _, id -> set += id; current = id },
            whenOf = { error("not drawn here") }, setWhen = { _, _, _ -> }, setNotes = { _, _ -> },
            reminderOf = { error("not drawn here") }, setReminder = { _, _ -> },
        )
        compose.setContent {
            MekaTheme {
                Column(Modifier.width(344.dp).background(Meka.colors.background).padding(16.dp).testTag("screen")) { TagSection(task, actions) }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("tags", "sheet-tag-row"))
        ScreenShots.assertShows(compose, "sheet", TaskTagRules.NO_TAG)
        ScreenShots.assertShows(compose, "sheet", TaskTagRules.ONE_PER_TASK)
        ScreenShots.assertWholeTargets(compose, "sheet", everyTap = true)
        compose.onNode(hasText("Office") and hasClickAction()).performClick()
        compose.waitForIdle()
        assertEquals(listOf<String?>("office"), set)
        // "No tag" takes it off again.
        compose.onNode(hasText(TaskTagRules.NO_TAG) and hasClickAction()).performClick()
        compose.waitForIdle()
        assertNull(set.last())
    }

    /**
     * Slice 3: a task row on Today shows its tag as a pill after its line (Office, and Home recoloured), a row with
     * no tag shows none, in Dark and Light on the cover screen.
     */
    private fun todayRows(name: String, theme: ThemeChoice) {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        val tags = listOf(TaskTag("office", "Office", TagColour.BLUE, 1000), TaskTag("home", "Home", TagColour.CLAY, 2000))
        fun task(id: String, title: String, tag: String?) = Task(
            id = id, title = title, notes = null, lifecycle = Lifecycle.ACTIVE, dueAtMs = null, scheduledAtMs = null,
            estimateMinutes = 30, priority = 0, goalId = null, somedayKind = null, createdAtMs = 0L, completedAtMs = null,
            hasConflict = false, checklist = emptyList(), tag = tag,
        )
        val rows = listOf(task("t1", "Send the quarterly figures", "office"), task("t2", "Fix the gate latch", "home"), task("t3", "Water the plants", null))
        val actions = TodayActions(
            add = {}, complete = {}, select = {}, rename = { _, _ -> }, delete = {}, resolve = { _, _ -> },
            repeatChoices = { emptyList() }, setRepeat = { _, _ -> }, skip = {}, snooze = {},
            addStep = { _, _ -> }, setStepDone = { _, _ -> }, removeStep = {}, moveStep = { _, _, _ -> },
            untickAll = {}, someday = {}, goals = MutableStateFlow(GoalsView.EMPTY), setGoal = { _, _ -> },
            tags = MutableStateFlow(tags), tagIdOf = { it.tag }, setTag = { _, _ -> },
            whenOf = { error("not drawn here") }, setWhen = { _, _, _ -> }, setNotes = { _, _ -> },
            reminderOf = { error("not drawn here") }, setReminder = { _, _ -> },
        )
        compose.setContent {
            MekaTheme {
                Column(Modifier.width(344.dp).background(Meka.colors.background).padding(16.dp).testTag("screen")) {
                    rows.forEachIndexed { i, t -> os.meka.android.today.TaskRow(t, actions, time = "${9 + i}:00".padStart(5, '0'), timelineLine = "30 min") }
                }
            }
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("tags", name))
        ScreenShots.assertShows(compose, name, "Office")
        ScreenShots.assertShows(compose, name, "Home")
        ScreenShots.assertNoBrokenWords(compose, name)
        assertEquals(2, compose.onAllNodes(hasTestTag(os.meka.android.today.TAG_PILL_TAG)).fetchSemanticsNodes().size, "$name: pills")
        compose.onNode(hasContentDescription("Office tag")).assertExists()
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun todayRowsDark() { todayRows("today-rows-dark", ThemeChoice.DARK) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun todayRowsLight() { todayRows("today-rows-light", ThemeChoice.LIGHT) }

    /**
     * Slice 3: the Day list's rows wear their tags, the filter row "All · Office · Home · …" sits over them, and
     * picking Office leaves only the office task; All brings every row back. Folded and open.
     */
    private fun dayListFilter(name: String) {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, ThemeChoice.DARK)
        val core = core()
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            val day = core.weekBoard.value.todayEpochDay
            core.addToDayList("Send the quarterly figures 30m #office\nFix the gate latch 15m #home\nWater the plants 10m", day)
            core.tick()
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) { os.meka.android.today.DayListPane(core, onClose = {}) }
            }
        }
        until("the rows drawn") { shows("Send the quarterly figures") && shows("Water the plants") }
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("tags", "$name-all"))
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        compose.onNode(hasTestTag(os.meka.android.today.TAG_FILTER_ROW_TAG)).assertExists()
        compose.onNode(hasTestTag(os.meka.android.today.tagFilterChipTag("office"))).performClick()
        until("only the office task") { shows("Send the quarterly figures") && !shows("Water the plants") && !shows("Fix the gate latch") }
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("tags", "$name-office"))
        // A tag with nothing on the day says so.
        compose.onNode(hasTestTag(os.meka.android.today.tagFilterChipTag("friends"))).performClick()
        until("nothing tagged Friends") { shows(TaskTagRules.noneTagged("Friends")) }
        compose.onNode(hasTestTag(os.meka.android.today.tagFilterChipTag(null))).performClick()
        until("every row back") { shows("Water the plants") && shows("Fix the gate latch") }
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun dayListFilterCover() { dayListFilter("day-list-cover") }
    @Test @Config(qualifiers = ScreenShots.INNER) fun dayListFilterInner() { dayListFilter("day-list-inner") }

    /**
     * Slice 4: the Calendar's week grid draws a tagged task with its tag's dot (no room for the name) and says the tag;
     * a task with no tag says none. Folded and open, Dark.
     */
    private fun weekDots(name: String) {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, ThemeChoice.DARK)
        val core = core()
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            val day = core.weekBoard.value.todayEpochDay
            core.addToDayList("Send the quarterly figures 30m #office\nWater the plants 10m", day)
            core.tick()
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    os.meka.android.calendar.CalendarWeekView(core, onMode = {}, onEvent = {}, onAddOn = null)
                }
            }
        }
        val office = hasContentDescription("Task Send the quarterly figures, Office tag", substring = true)
        until("the office task on the grid with its tag") { compose.onAllNodes(office).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("tags", name))
        ScreenShots.assertSensible(compose, name)
        if (compose.onAllNodes(hasContentDescription("Task Water the plants, ", substring = true)).fetchSemanticsNodes()
                .any { n -> n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription).orEmpty().any { it.contains(" tag") } }) {
            fail("$name: the untagged task says a tag")
        }
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun weekDotsCover() { weekDots("week-cover") }
    @Test @Config(qualifiers = ScreenShots.INNER) fun weekDotsInner() { weekDots("week-inner") }
}
