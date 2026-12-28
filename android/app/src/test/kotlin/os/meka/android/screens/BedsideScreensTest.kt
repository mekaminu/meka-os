package os.meka.android.screens

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlarmManager
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.android.fold.BEDSIDE_CARD_TAG
import os.meka.android.fold.BEDSIDE_LINK_TAG
import os.meka.android.fold.BedsideClock
import os.meka.android.fold.BedsideDream
import os.meka.android.fold.FoldState
import os.meka.android.today.WATCH_FACE_TAG
import os.meka.core.domain.BedsideBackRules
import os.meka.core.domain.AboutField
import os.meka.core.domain.BedsideSection
import os.meka.core.domain.EntityTypes
import os.meka.core.domain.FoldModeRules
import os.meka.core.domain.FoldPosture
import os.meka.core.domain.HeadlineFields
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.DateGlue
import os.meka.core.domain.DotBreak
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import os.meka.core.domain.LocalClock
import os.meka.core.domain.WatchFaceRules
import os.meka.core.facade.MekaCore
import os.meka.core.sync.FieldValue
import os.meka.core.sync.HlcClock
import os.meka.core.sync.InMemoryReplicaStore
import os.meka.core.sync.InMemoryServerOpStore
import os.meka.core.sync.Op
import os.meka.core.sync.PullRequest
import os.meka.core.sync.PushRequest
import os.meka.core.sync.ReplicaStore
import os.meka.core.sync.SyncService
import os.meka.core.sync.SyncTransport
import kotlin.random.Random
import kotlin.test.fail

/**
 * The quality gate, slice 63 (build plan: "the rest of Ask's places", Bedside the last): the bedside clock on the Fold's
 * inner screen standing half folded on a table (landscape, the hinge across the middle), at the four parts of the day
 * it reads differently — the morning with the brief unread (07:40), the day with what's next (13:00), the evening with
 * tomorrow (20:30), and quiet hours dimmed (23:30), each with the phone's daily 06:30 alarm (the evening's two with Shut down's earlier wake alarm set too, week 8 A1) — plus nothing on at all, Dark and Light; and the
 * charging screen saver on both screens. Saved under `bedside/` and read for nonsense, cut lines, broken words, split
 * dates, times and numbers, a word left alone and a dot starting a line, with ‹ Back a 48 dp touch. By hand: ‹ Back
 * leaves the clock, the morning's section opens the brief, the evening's opens the shutdown, and the watch face springs
 * up the whole day ("‹ Clock"). The alarm is the phone's own (Robolectric's alarm service); events are written as the
 * calendar mirror writes them, headlines as the server's feed does. Invented data only (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class BedsideScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val london = TimeZone.of("Europe/London")

    /** Wed 21 Oct 2026 in London (or the next day with [day] = 22). */
    private fun at(h: Int, m: Int = 0, day: Int = 21) = LocalDateTime(2026, 10, day, h, m).toInstant(london).toEpochMilliseconds()

    private companion object { const val SETTLE_MS = 3_000L }

    private enum class Scene(val hour: Int, val minute: Int, val section: BedsideSection, val alarm: Boolean) {
        EMPTY(13, 0, BedsideSection.DAY, alarm = false),
        // Walk-through 2026-11-08 A19: the phone's daily 06:30 alarm is set through the whole day, as on a real phone
        // (its 06:30 has gone, so the next is tomorrow's); the morning shot said "No alarm set" beside the evening's 06:30.
        MORNING(7, 40, BedsideSection.MORNING, alarm = true),
        DAY(13, 0, BedsideSection.DAY, alarm = true),
        EVENING(20, 30, BedsideSection.EVENING, alarm = true),
        QUIET(23, 30, BedsideSection.EVENING, alarm = true),
    }

    private var now = 0L
    private val ops = InMemoryServerOpStore()
    private val serverClock = HlcClock("server", { now })
    private var n = 0

    private fun headline(id: String, title: String, topic: String, agoMin: Long, source: String) {
        listOf(
            HeadlineFields.TITLE to FieldValue.Text(title),
            HeadlineFields.URL to FieldValue.Text("https://news.example/$id"),
            HeadlineFields.SOURCE to FieldValue.Text(source),
            HeadlineFields.TOPIC to FieldValue.Text(topic),
            HeadlineFields.PUBLISHED_AT to FieldValue.Int64(now - agoMin * 60_000L),
            HeadlineFields.REMOVED to FieldValue.Bool(false),
        ).forEach { (field, value) ->
            ops.append(Op("srv${n++}", "hh", EntityTypes.HEADLINE, id, field, value, serverClock.now(), emptyList(), "server"))
        }
    }

    /** Navilife's server, as far as the bedside asks it: sync (the headlines its news strip drifts). */
    private inner class Server : SyncTransport {
        val service = SyncService(ops)
        override suspend fun push(request: PushRequest) = service.push(request)
        override suspend fun pull(request: PullRequest) = service.pull(request)
    }

    private fun seed(store: ReplicaStore, scene: Scene) {
        if (scene == Scene.EMPTY) return
        // The shots' one week (ShotLife, walk-through A8), as the brief and the Calendar show it. The dentist at 13:45 is
        // within the hour of the day scene's 13:00, so it is what Up next names (TimelineRules.UP_NEXT_WINDOW_MIN).
        // Found and fixing week 6, A1 (g3a 1): the bedside had Wednesday's four timed events while Today and the brief
        // have the book fair all day and the dinner as well; it is ShotLife's whole Wednesday now, and Thursday's evening.
        ShotLife.seedEvents(store, now, ShotLife.WEDNESDAY + ShotLife.PARENTS_EVENING)
        headline("top-0", "Rail fares to rise less than expected next year", "top", 40, "BBC News")
        headline("world-0", "Leaders meet to agree a new climate fund", "world", 95, "BBC News")
    }

    /** The phone's own next alarm: Thursday 06:30, the daily one (the Clock app's, as AlarmManager reports it). */
    private fun setAlarm(context: Context) {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val show = PendingIntent.getBroadcast(context, 0, Intent("os.meka.test.ALARM"), PendingIntent.FLAG_IMMUTABLE)
        am.setAlarmClock(AlarmManager.AlarmClockInfo(at(6, 30, day = 22), show), show)
    }

    private fun core(scene: Scene, theme: ThemeChoice): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        now = at(scene.hour, scene.minute)
        val store = InMemoryReplicaStore()
        seed(store, scene)
        val core = MekaCore(
            householdId = "hh", deviceId = "android", store = store, transport = if (scene == Scene.EMPTY) null else Server(),
            secureRandom = Random(63), timeZone = { london }, nowMs = { now },
        )
        context.useCoreForScreens(core)
        if (scene.alarm) setAlarm(context)
        runBlocking {
            core.tick()
            if (scene != Scene.EMPTY) {
                core.syncNow()
                core.setWorkSchedule(listOf(1, 2, 3, 4, 5), 9 * 60, 17 * 60 + 30, true)
                core.setAboutYou(AboutField.SHOWN_NAME, "Jordan")
                val today = core.weekBoard.value.todayEpochDay
                // A1 (g3a 1): the bedside's own two tasks ("…football run with Sam", "4 events · 2 tasks") were a third
                // Wednesday; it has the brief's and Today's six (ShotLife), the school reply done once the morning's over.
                if (scene.section == BedsideSection.EVENING) {
                    // Found and fixing week 7, A1 (g6 1): the evening's Shut down said "1 done today" with the MOT and
                    // the window cleaner still to do while Shut down's own shots had them done ("7 done today"); both
                    // stand on ShotLife's Wednesday evening now.
                    ShotLife.addWednesdayEvening(core, today) { now = it }
                    now = at(scene.hour, scene.minute)
                } else {
                    val done = ShotLife.addWednesdayTasks(core, today)[ShotLife.DONE_BY_EVENING]
                    if (scene != Scene.MORNING) done?.let { core.complete(it) }
                }
                core.addWaiting("Quote for the new fence", "Casey", 0)
                // Walk-through 2026-11-15 A13: tomorrow as Tomorrow and Week ahead show it (ShotLife's Thursday), so the
                // evening's "first thing" is the gym at 07:40, never the parents' evening (18:00).
                ShotLife.addThursday(core, today + 1)
                // Found and fixing week 8, A1 (g6 5): Shut down's "many" evening suggests 06:00 for the 07:00 gym while
                // this clock said the phone's 06:30 for the same night. By the evening the wake alarm is set from Shut
                // down's own suggestion, and the clock names it as the sooner alarm.
                if (scene.section == BedsideSection.EVENING) {
                    core.tick()
                    if (!core.useSuggestedWake()) error("Shut down has no wake time to suggest for Thursday")
                }
            }
            core.tick()
        }
        return core
    }

    /** The clock standing half folded: the hinge across the middle of the inner screen (window coordinates). */
    private fun standing(context: Context): FoldState {
        val m = context.resources.displayMetrics
        return FoldState(FoldPosture.TABLETOP, Rect(0, m.heightPixels / 2, m.widthPixels, m.heightPixels / 2))
    }

    private var backs = 0

    private fun setUp(scene: Scene, theme: ThemeChoice = ThemeChoice.DARK): MekaCore {
        val core = core(scene, theme)
        val fold = standing(ApplicationProvider.getApplicationContext())
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    BedsideClock(core, fold, onBack = { backs++ })
                }
            }
        }
        turns()
        return core
    }

    /** Runs the main looper and the frames by turns (a tap reaches the recomposer through it). */
    private fun turns(ms: Long = SETTLE_MS) {
        repeat((ms / 100).toInt()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
    }

    private fun tap(name: String, what: String, matcher: SemanticsMatcher) {
        val nodes = compose.onAllNodes(matcher and hasClickAction())
        if (nodes.fetchSemanticsNodes().isEmpty()) fail("$name: no $what to tap")
        nodes[0].performSemanticsAction(SemanticsActions.OnClick)
        turns()
    }

    private fun readAll(name: String, lines: List<String>) {
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertDatesWhole(compose, name)
        ScreenShots.assertClocksWhole(compose, name)
        ScreenShots.assertNumbersWhole(compose, name)
        ScreenShots.assertNoLoneWords(compose, name, lines)
        ScreenShots.assertNoDotStartingALine(compose, name, lines)
        // Walk-through 2026-11-22 A22: "First thing 07:00 Gym before / work · 1 event · 2 tasks" and "… · home / about
        // 16:50"; a line that wraps breaks at a dot, never mid-part and never on a dot.
        ScreenShots.assertNoDotEndingALine(compose, name, lines)
        lines.filter { " · " in it }.forEach { line -> assertWrapsAtDots(name, line) }
        // Week 10 A7 (g11 4): the work day's phrase wraps only at a comma ("…, home / about 16:50" on the cover).
        ScreenShots.assertClausesWhole(compose, name, lines.filter { os.meka.core.domain.CommuteRules.isDayPhrase(it) })
    }

    /** Week 8 A1 (g6 5): the evening clock names the wake alarm Shut down set from its suggestion, not the phone's 06:30. */
    private fun assertWakeAlarm(name: String, core: MekaCore, alarmLine: String) {
        val w = core.wakeView.value
        val set = w.setMinute ?: fail("$name: the wake alarm isn't set")
        if (set != w.suggestion?.minute) fail("$name: the wake alarm is ${LocalClock.formatMinute(set)}, not Shut down's ${w.suggestion?.minute}")
        if (!alarmLine.startsWith("Alarm ${LocalClock.formatMinute(set)} ")) fail("$name: the clock says \"$alarmLine\" with the wake alarm at ${LocalClock.formatMinute(set)}")
    }

    /**
     * Week 10 A3 (g12 3): the clock said 06:30 by day and 06:00 by evening with nothing saying it moved. While Navilife's
     * wake alarm is the one named, the clock says why under it, with the reason Shut down set it for (the gym), wrapping
     * only at its dots; by day, with only the phone's alarm, it says nothing more.
     */
    private fun assertAlarmWhy(name: String, why: String?, wake: Boolean) {
        val reason = "for ${ShotLife.GYM} at ${LocalClock.formatMinute(ShotLife.GYM_MIN)}"
        val drawn = ScreenShots.texts(compose).map { DotBreak.plain(it) }
        if (!wake) {
            if (why != null) fail("$name: only the phone's alarm, but the clock says why: \"$why\"")
            drawn.firstOrNull { "Earlier than your" in it || it.startsWith("Wake alarm for") }?.let { fail("$name: \"$it\" with no wake alarm set") }
            return
        }
        if (why != "Earlier than your 06:30 · $reason") fail("$name: the wake alarm comes before the phone's 06:30, but the clock's why is \"$why\"")
        val line = drawn.firstOrNull { DateGlue.plain(reason) in DateGlue.plain(it) } ?: fail("$name: nothing under the alarm says it's $reason")
        if (!line.startsWith("Earlier than your") && !line.startsWith("Wake alarm for")) fail("$name: the why reads \"$line\"")
        assertWrapsAtDots(name, line)
    }

    /** A " · " line that takes more than one line breaks only between its parts (A22). */
    private fun assertWrapsAtDots(name: String, line: String) {
        val drawn = ScreenShots.texts(compose).firstOrNull { DotBreak.plain(it) == DateGlue.plain(line) } ?: return
        if (DotBreak.BREAK !in drawn) return
        val parts = DateGlue.plain(line).split(" · ").toSet()
        DotBreak.lines(drawn).forEach { l ->
            l.split(" · ").forEach { if (parts.none { p -> p.equals(it, ignoreCase = true) }) fail("$name: \"$line\" broke inside \"$it\"") }
        }
    }

    private fun shoot(name: String, scene: Scene, theme: ThemeChoice = ThemeChoice.DARK) {
        val core = setUp(scene, theme)
        val v = core.bedside(if (scene.alarm) at(6, 30, day = 22) else null)
        compose.waitForIdle()
        // Shot first, so a failing screen is still in the `fold-screens` artifact to look at.
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("bedside", name))
        if (v.section != scene.section) fail("$name: the clock reads the ${v.section} at ${v.time}, not the ${scene.section}")
        readAll(name, v.lines + v.alarmLine + v.heading + listOfNotNull(v.alarmWhy))
        assertAlarmWhy(name, v.alarmWhy, wake = scene.section == BedsideSection.EVENING)
        // The time is drawn digit by digit (each rolls on its own); its words are the clock's description.
        ScreenShots.assertShows(compose, name, v.time)
        ScreenShots.assertShows(compose, name, v.dateLabel)
        // The lines are drawn with their last words, dots and times kept together (LoneWordGlue).
        ScreenShots.assertShows(compose, name, LoneWordGlue.kept(v.alarmLine))
        ScreenShots.assertShows(compose, name, v.heading.uppercase())
        v.lines.forEach { ScreenShots.assertShows(compose, name, LoneWordGlue.kept(it)) }
        ScreenShots.assertEachOneLine(compose, name, listOf(LoneWordGlue.kept(v.alarmLine), v.dateLabel))
        // ‹ Back is a real button: 48 dp to tap.
        compose.onAllNodes(hasText("‹ Back") and hasClickAction()).fetchSemanticsNodes().firstOrNull()?.let { back ->
            val touchDp = back.boundsInRoot.height / compose.density.density
            if (touchDp < 47.5f) fail("$name: ‹ Back is ${touchDp.toInt()} dp tall to tap (at least 48)")
        } ?: fail("$name: no ‹ Back")
        // Walk-through 2026-12-01 A21: every link, card and glyph on the clock takes a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        // Walk-through 2026-11-22 g3b 10: the heading and its lines sit in one card, words 16 dp in, not bare on black;
        // when the section opens something, the card itself is the tap.
        assertInCard(name, listOf(v.heading.uppercase()) + v.lines.map { LoneWordGlue.kept(it) }, opens = v.opens != null)
        // ‹ Back and the alarm, and by day the strip's two stories (none when empty or in quiet hours).
        assertGold(name, link = v.opens != null && !v.dim, inInk = if (scene == Scene.EMPTY || v.dim) 2 else 4)
        if (scene != Scene.EMPTY && !v.dim) assertNewsUnderCard(name)
        // The watch face beside the time on the inner screen's clock half.
        if (compose.onAllNodes(hasTestTag(WATCH_FACE_TAG), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) {
            fail("$name: no watch face beside the time")
        }
        assertFaceDayInInk(name)
        when (scene) {
            Scene.EMPTY -> {
                if (v.lines != listOf(FoldModeRules.NOTHING_TODAY)) fail("$name: nothing on today, but the clock reads ${v.lines} (not \"Nothing planned today\")")
                if (v.alarmLine != FoldModeRules.NO_ALARM) fail("$name: no alarm, but \"${v.alarmLine}\"")
            }
            Scene.MORNING -> ScreenShots.assertShows(compose, name, "Open the brief ›")
            Scene.DAY -> if (v.lines.none { "Dentist" in it }) fail("$name: the dentist at 13:45 isn't what's next (${v.lines})")
            Scene.EVENING -> {
                ScreenShots.assertShows(compose, name, "See tomorrow ›")
                assertWakeAlarm(name, core, v.alarmLine)
                // A13: tomorrow's first thing is the one Tomorrow leads with ("first 07:00 Gym before work").
                val first = "First thing ${LocalClock.formatMinute(ShotLife.GYM_MIN)} ${ShotLife.GYM}"
                if (v.lines.none { it.startsWith(first) }) fail("$name: tomorrow doesn't start with the gym (${v.lines})")
            }
            Scene.QUIET -> {
                if (!v.dim) fail("$name: 23:30 is in quiet hours, but the clock isn't dimmed")
                assertWakeAlarm(name, core, v.alarmLine)
            }
        }
        // A19: one alarm through the day: every daytime shot with the daily alarm says the same 06:30 (the evening's
        // wake alarm, set in Shut down, comes before it: week 8 A1).
        if (scene.alarm && scene.section != BedsideSection.EVENING && (!v.alarmSet || !v.alarmLine.startsWith("Alarm 06:30"))) {
            fail("$name: the alarm reads \"${v.alarmLine}\"")
        }
    }

    /** How many things on screen are marked gold ([gold] true) or checked and in ink (false). */
    private fun marked(gold: Boolean) =
        compose.onAllNodes(SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, gold), useUnmergedTree = true).fetchSemanticsNodes()

    /**
     * Found and fixing, week 8, A15: of the clock's words only the card's link is gold ([link]), and nothing is in quiet
     * hours or with nothing to open; at least [inInk] others (‹ Back, the alarm, each story) are marked and in ink.
     */
    private fun assertGold(name: String, link: Boolean, inInk: Int) {
        val gold = marked(true)
        if (gold.size != (if (link) 1 else 0)) fail("$name: ${gold.size} gold things, not ${if (link) 1 else 0}")
        if (link && gold.single().config.getOrNull(SemanticsProperties.TestTag) != BEDSIDE_LINK_TAG) fail("$name: the gold thing isn't the card's link")
        if (marked(false).size < inInk) fail("$name: only ${marked(false).size} things checked for gold, not $inInk")
    }

    /**
     * Week 9, A15 (g11 3): the day on the face (arcs, band, goals, habits) is in ink; week 10, A9 (g12 1): its clock
     * (rim, markers, hands, the now glow) too, so the page's gold is the orb and the card's link.
     */
    private fun assertFaceDayInInk(name: String) {
        val face = compose.onAllNodes(hasTestTag(WATCH_FACE_TAG), useUnmergedTree = true).fetchSemanticsNodes()
        if (face.isEmpty()) fail("$name: no watch face to check")
        if (face.any { it.config.getOrNull(os.meka.android.ask.LitGoldKey) != false }) {
            fail("$name: the bedside face draws its clock or its day in the brass, not the strong ink")
        }
    }

    /**
     * Walk-through 2026-12-20 A10 (g11 4, 11): the news strip sits straight under the card, not past an empty band, and
     * its stories (too few to drift) share the strip's width out to the page's gutter instead of filling two thirds.
     */
    private fun assertNewsUnderCard(name: String) {
        val density = compose.density.density
        val card = compose.onAllNodes(hasTestTag(BEDSIDE_CARD_TAG), useUnmergedTree = true).fetchSemanticsNodes().single().boundsInRoot
        val stories = compose.onAllNodes(SemanticsMatcher("a news card") { n ->
            n.config.getOrNull(SemanticsActions.OnClick)?.label.let { it == "Open story" || it == "Open the match" }
        }).fetchSemanticsNodes().map { it.boundsInRoot }
        if (stories.isEmpty()) fail("$name: no news cards under the clock")
        val gap = (stories.minOf { it.top } - card.bottom) / density
        if (gap > 48f) fail("$name: ${gap.toInt()} dp of empty band between the card and the news strip")
        if (gap < 0f) fail("$name: the news strip overlaps the card")
        val screen = compose.onNodeWithTag("screen").fetchSemanticsNode().boundsInRoot
        val right = (screen.right - stories.maxOf { it.right }) / density
        if (stories.size <= 2 && right > 20f) fail("$name: the stories stop ${right.toInt()} dp short of the page's right edge")
    }

    private fun assertInCard(name: String, words: List<String>, opens: Boolean) {
        val nodes = compose.onAllNodes(hasTestTag(BEDSIDE_CARD_TAG), useUnmergedTree = true).fetchSemanticsNodes()
        val card = nodes.singleOrNull()?.boundsInRoot ?: fail("$name: ${nodes.size} cards for what's next, not one")
        words.distinct().forEach { text ->
            // A line laid by DotListText may break at a dot; it is matched as its plain words.
            val word = compose.onAllNodes(SemanticsMatcher("drawn \"$text\"") { n ->
                n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { DotBreak.plain(it.text) == DateGlue.plain(text) }
            }, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot
                ?: fail("$name: \"$text\" isn't on the clock")
            if (word.left < card.left || word.right > card.right || word.top < card.top || word.bottom > card.bottom) {
                fail("$name: \"$text\" sits bare on the page, not inside the card")
            }
            val inset = (word.left - card.left) / compose.density.density
            if (inset < 15f) fail("$name: \"$text\" starts ${inset.toInt()} dp from the card's edge, not 16")
        }
        // Walk-through 2026-12-01 A3 (g3b 3): "Open the brief ›" was cut by the card's foot ("Onen the brief"); the link
        // sits whole inside the card, and so does every line.
        if (opens) {
            val link = compose.onAllNodes(hasTestTag(BEDSIDE_LINK_TAG), useUnmergedTree = true).fetchSemanticsNodes().singleOrNull()?.boundsInRoot
                ?: fail("$name: the card opens something but has no link")
            if (link.top < card.top || link.bottom > card.bottom || link.right > card.right) fail("$name: the card's link is cut by the card ($link in $card)")
        }
        val tappable = compose.onAllNodes(hasTestTag(BEDSIDE_CARD_TAG) and hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        if (tappable != opens) fail("$name: the card ${if (opens) "doesn't open" else "is a tap with nothing to open"}")
    }

    // ---- Shots: the inner screen standing half folded ----

    @Test @Config(qualifiers = ScreenShots.INNER) fun standEmpty() = shoot("stand-dark-empty", Scene.EMPTY)
    @Test @Config(qualifiers = ScreenShots.INNER) fun standMorning() = shoot("stand-dark-morning", Scene.MORNING)
    @Test @Config(qualifiers = ScreenShots.INNER) fun standDay() = shoot("stand-dark-day", Scene.DAY)
    @Test @Config(qualifiers = ScreenShots.INNER) fun standEvening() = shoot("stand-dark-evening", Scene.EVENING)
    @Test @Config(qualifiers = ScreenShots.INNER) fun standQuiet() = shoot("stand-dark-quiet", Scene.QUIET)
    @Test @Config(qualifiers = ScreenShots.INNER) fun standDayLight() = shoot("stand-light-day", Scene.DAY, ThemeChoice.LIGHT)
    @Test @Config(qualifiers = ScreenShots.INNER) fun standEveningLight() = shoot("stand-light-evening", Scene.EVENING, ThemeChoice.LIGHT)

    // ---- Shots: the charging screen saver, on both screens ----

    private fun dream(name: String, scene: Scene, theme: ThemeChoice = ThemeChoice.DARK) {
        val core = core(scene, theme)
        var dimmed: Boolean? = null
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    BedsideDream(core, onDim = { dimmed = it })
                }
            }
        }
        turns()
        compose.waitForIdle()
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("bedside", name))
        val v = core.bedsideDream(if (scene.alarm) at(6, 30, day = 22) else null)
        readAll(name, v.lines + v.alarmLine + v.heading + listOfNotNull(v.alarmWhy))
        // Week 10 A7 (g11 4): the quiet cover carries tomorrow's work phrase, so its comma wrap is checked above.
        if (scene == Scene.QUIET && v.lines.none { os.meka.core.domain.CommuteRules.isDayPhrase(it) }) fail("$name: no work day phrase in ${v.lines}")
        assertAlarmWhy(name, v.alarmWhy, wake = scene.section == BedsideSection.EVENING)
        ScreenShots.assertShows(compose, name, v.dateLabel)
        ScreenShots.assertShows(compose, name, LoneWordGlue.kept(v.alarmLine))
        ScreenShots.assertEachOneLine(compose, name, listOf(LoneWordGlue.kept(v.alarmLine), v.dateLabel))
        if (dimmed != v.dim) fail("$name: the screen saver told the screen dim = $dimmed, but quiet hours say ${v.dim}")
        assertGold(name, link = false, inInk = 1)
        if (compose.onAllNodes(hasTestTag(WATCH_FACE_TAG), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) assertFaceDayInInk(name)
        // Nothing to press on the screen saver: a touch ends it.
        if (compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().isNotEmpty()) fail("$name: the screen saver has something to tap")
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun dreamCoverQuiet() = dream("dream-cover-dark-quiet", Scene.QUIET)
    @Test @Config(qualifiers = ScreenShots.COVER) fun dreamCoverDayLight() = dream("dream-cover-light-day", Scene.DAY, ThemeChoice.LIGHT)
    @Test @Config(qualifiers = ScreenShots.INNER) fun dreamInnerEvening() = dream("dream-inner-dark-evening", Scene.EVENING)

    // ---- By hand ----

    /** ‹ Back leaves the clock for the app. */
    @Test @Config(qualifiers = ScreenShots.INNER)
    fun backLeavesByHand() {
        val name = "stand-dark-back"
        setUp(Scene.DAY)
        tap(name, "‹ Back", hasText("‹ Back"))
        if (backs != 1) fail("$name: ‹ Back didn't leave the clock")
    }

    /** In the morning the section opens the brief over the clock. */
    @Test @Config(qualifiers = ScreenShots.INNER)
    fun morningOpensTheBriefByHand() {
        val name = "stand-dark-brief"
        setUp(Scene.MORNING)
        tap(name, "the morning's section", hasText("Open the brief ›", substring = true))
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("bedside", name))
        ScreenShots.assertShows(compose, name, "Good morning")
        overClockGoesBack(name)
    }

    /** In the evening the section opens the shutdown over the clock. */
    @Test @Config(qualifiers = ScreenShots.INNER)
    fun eveningOpensTheShutdownByHand() {
        val name = "stand-dark-shutdown"
        val core = setUp(Scene.EVENING)
        // A1 (g6 1): the same evening as Shut down's own shots: seven done, the MOT and the window cleaner among them.
        val done = core.shutdownView.value.done.map { it.title }.toSet()
        val want = ShotLife.TICKED_AFTER_WORK + ShotLife.EVENING_EXTRAS + ShotLife.DONE_BY_EVENING
        if (done != want.toSet()) fail("$name: done today is $done, not ShotLife's Wednesday evening ($want)")
        tap(name, "the evening's section", hasText("See tomorrow ›", substring = true))
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("bedside", name))
        if (compose.onAllNodes(hasText("Shut down", substring = true)).fetchSemanticsNodes().isEmpty()) {
            fail("$name: the section's tap didn't open Shut down the day")
        }
        overClockGoesBack(name)
    }

    /**
     * A22's back labels: a page over the clock says "‹ Clock" like the whole day and News (never "Close", the app's
     * pages' word), and it drops back to the clock with its ‹ Back.
     */
    private fun overClockGoesBack(name: String) {
        ScreenShots.assertShows(compose, name, BedsideBackRules.OVER_CLOCK)
        if (compose.onAllNodes(hasText(BedsideBackRules.OVER_APP) and hasClickAction()).fetchSemanticsNodes().isNotEmpty()) {
            fail("$name: the page over the clock says \"Close\"; it goes back with \"${BedsideBackRules.OVER_CLOCK}\"")
        }
        tap(name, BedsideBackRules.OVER_CLOCK, hasText(BedsideBackRules.OVER_CLOCK))
        if (compose.onAllNodes(hasText(BedsideBackRules.OVER_CLOCK)).fetchSemanticsNodes().isNotEmpty()) {
            fail("$name: ${BedsideBackRules.OVER_CLOCK} didn't return to the clock")
        }
        if (backs != 0) fail("$name: ${BedsideBackRules.OVER_CLOCK} left the clock for the app")
    }

    /** The watch face springs the whole day up; ‹ Clock drops it away. */
    @Test @Config(qualifiers = ScreenShots.INNER)
    fun watchFaceOpensTheDayByHand() {
        val name = "stand-dark-day-ring"
        setUp(Scene.DAY)
        tap(name, "the watch face", hasTestTag(WATCH_FACE_TAG))
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("bedside", name))
        ScreenShots.assertShows(compose, name, WatchFaceRules.BEDSIDE_SHEET_BACK)
        // The ring is the sheet's gold: its ‹ Clock is in ink, as the clock's ‹ Back and alarm under it.
        assertGold(name, link = false, inInk = 3)
        tap(name, WatchFaceRules.BEDSIDE_SHEET_BACK, hasText(WatchFaceRules.BEDSIDE_SHEET_BACK))
        if (compose.onAllNodes(hasText(WatchFaceRules.BEDSIDE_SHEET_BACK)).fetchSemanticsNodes().isNotEmpty()) {
            fail("$name: ‹ Clock didn't drop the day away")
        }
    }
}
