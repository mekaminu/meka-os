package os.meka.android.screens

import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import os.meka.android.ask.LIFE_EMPTY_TAG
import os.meka.android.ask.VOICE_NOTE_ACTIONS_TAG
import os.meka.android.ask.VOICE_NOTE_MORE_TAG
import os.meka.android.ask.VOICE_NOTE_TITLE_TAG
import os.meka.android.ask.VoiceNotesPane
import os.meka.android.capture.VoiceNoteStore
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.core.domain.DateGlue
import os.meka.core.domain.LifePageRules
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.VoiceNote
import os.meka.core.domain.VoiceNoteRules
import os.meka.core.domain.VoiceNoteWords
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore
import kotlin.random.Random
import kotlin.test.fail

/**
 * The quality gate, slice 56 (build plan: "the rest of Ask's places' shots", Voice notes): Ask → Daily → Voice notes
 * with no notes, one note not yet read for cards, and five (one tidied with the people it mentions and two cards
 * offered, one kept, one where nothing was heard, one with nothing to add, one long ramble), each on the Fold's cover
 * and inner screens, Dark (and the full one in Light). Saved under `voice-notes/` and read for nonsense, cut lines,
 * broken words, split dates, times and numbers, the pane's own lines leaving a word alone or starting a line with a dot,
 * each row's buttons on one line, every button answering a 48 dp touch, and every row's day and time by the core's
 * clock and zone (they were the phone's own). By hand: a row opens to say how long it's kept, Keep keeps it, Delete
 * deletes it with Undo, and Undo puts it back. The notes are held in memory (Robolectric has no Keystore); invented
 * words only (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class VoiceNotesScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London

    private companion object {
        const val SETTLE_MS = 3_000L
        const val MIN = 60_000L
        const val HOUR = 60 * MIN
        const val DAY = 24 * HOUR
    }

    private enum class Fill { EMPTY, ONE, MANY }

    private fun core(): MekaCore = MekaCore(
        householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
        secureRandom = Random(56), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    private fun notes(fill: Fill): List<VoiceNote> = when (fill) {
        Fill.EMPTY -> emptyList()
        Fill.ONE -> listOf(
            VoiceNote(
                "vn-one", now - 3 * HOUR - 13 * MIN, 83_000L, VoiceNoteWords.HEARD,
                "Remember to book the boiler service for Friday and ask Sam about the school trip money",
            ),
        )
        Fill.MANY -> listOf(
            VoiceNote(
                "vn-tidy", now - 35 * MIN, 48_000L, VoiceNoteWords.HEARD,
                "Right so the boiler needs booking for Friday and I need to ask Sam about the trip money before Monday",
                cards = 2, tidy = "Book the boiler service for Friday. Ask Sam about the trip money before Monday.",
                people = listOf("Sam"),
            ),
            VoiceNote(
                "vn-kept", now - DAY - 9 * HOUR, 125_000L, VoiceNoteWords.HEARD,
                "Ideas for the garden: move the raised beds to the sunny side, find out what the shed base costs, and " +
                    "plant the bulbs before it gets cold. Also think about a water butt by the back door and ask Casey " +
                    "whether the old fence panels can go to the tip on Saturday morning.",
                kept = true,
            ),
            VoiceNote("vn-quiet", now - 2 * DAY + 4 * HOUR + 15 * MIN, 12_000L, VoiceNoteWords.NOTHING, ""),
            VoiceNote(
                "vn-none", now - 6 * DAY - 5 * HOUR - 15 * MIN, 30_000L, VoiceNoteWords.HEARD,
                "Just testing whether this thing works", cards = 0,
            ),
            VoiceNote("vn-failed", now - 9 * DAY, 40_000L, VoiceNoteWords.FAILED, ""),
        )
    }

    /** Runs the main looper and the frames by turns (a tap's change reaches the recomposer through the looper). */
    private fun turns(ms: Long = SETTLE_MS) {
        repeat((ms / 100).toInt()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
    }

    /** Waits (the store's thread, looper and frames by turns) until [done] holds, then lets the screen settle. */
    private fun until(done: () -> Boolean) {
        repeat(40) {
            if (done()) return@repeat
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
        }
        turns()
    }

    /** [text] is on screen as the pane draws it (glued words read plain). */
    private fun onScreen(text: String): Boolean = ScreenShots.texts(compose).any { DateGlue.plain(it).contains(text) }

    /** Every button drawn answers a 48 dp touch. */
    private fun assertTouchTargets(name: String) {
        val small = compose.onAllNodes(hasClickAction() and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .fetchSemanticsNodes()
            .filter { it.size.height / compose.density.density < 47.5f }
            .map { n ->
                val label = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
                    ?: n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString() ?: "?"
                "\"$label\" ${(n.size.height / compose.density.density).toInt()} dp"
            }
        if (small.isNotEmpty()) fail("$name: buttons under 48 dp to tap:\n" + small.joinToString("\n") { "- $it" })
    }

    /**
     * Week 3's walk-through (A27): a note's first button word starts under the note's words (its 8 dp of padding bleeds
     * into the card's inset), not about 8 dp right of them.
     */
    private fun assertActionsUnderWords(name: String) {
        val titles = compose.onAllNodes(hasTestTag(VOICE_NOTE_TITLE_TAG), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
        val rows = compose.onAllNodes(hasTestTag(VOICE_NOTE_ACTIONS_TAG), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
        if (titles.size != rows.size) fail("$name: ${titles.size} notes but ${rows.size} button rows")
        val d = compose.density.density
        titles.zip(rows).forEach { (t, r) ->
            // A row scrolled past the page's foot is clipped to nothing at the list's edge, so its left is the list's,
            // not its own (week 10, A2: "Show all" under the garden note pushed the last note's buttons out of view).
            if (r.width <= 0f || r.height <= 0f) return@forEach
            val word = r.left + MekaSpace.xs.value * d
            if (kotlin.math.abs(word - t.left) > d) {
                fail("$name: a note's buttons start ${((word - t.left) / d).toInt()} dp off its words")
            }
        }
    }

    private fun pane(name: String, fill: Fill, theme: ThemeChoice = ThemeChoice.DARK): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        val core = core()
        context.useCoreForScreens(core)
        val notes = notes(fill)
        VoiceNoteStore.holdInMemoryForScreens(notes)
        runBlocking { core.tick() }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) { VoiceNotesPane(core, onClose = {}) }
            }
        }
        turns()
        compose.waitForIdle()
        // Shot first, so a failing screen is still in the `fold-screens` artifact to look at.
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("voice-notes", name))
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertNoBrokenWords(compose, name)
        // Walk-through 2026-12-01 A21: every pill, row, link and glyph on screen takes a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        ScreenShots.assertDatesWhole(compose, name)
        ScreenShots.assertClocksWhole(compose, name)
        ScreenShots.assertNumbersWhole(compose, name)
        ScreenShots.assertShows(compose, name, VoiceNoteRules.TITLE)
        val summary = if (notes.isEmpty()) null else VoiceNoteRules.summary(notes)
        if (summary != null && !onScreen(summary)) fail("$name: the summary \"$summary\" isn't on screen")
        assertPageShape(name, empty = notes.isEmpty())
        val rows = core.voiceNoteRows(notes, onMac = false)
        val lines = listOfNotNull(summary, VoiceNoteRules.EMPTY_HOW.takeIf { notes.isEmpty() }) + rows.flatMap { listOfNotNull(it.peopleLine, it.cardsLine) }
        ScreenShots.assertNoLoneWords(compose, name, lines)
        ScreenShots.assertNoDotStartingALine(compose, name, lines)
        ScreenShots.assertEachOneLine(compose, name, listOf("✦ " + VoiceNoteRules.MAKE_CARDS, VoiceNoteRules.KEEP, "Kept", VoiceNoteRules.DELETE))
        assertTouchTargets(name)
        assertActionsUnderWords(name)
        assertOneGold(name, rows)
        ScreenShots.assertReadable(compose, name, emptyList(), mustShow = false)
        // Each row's day and time by the core's clock and zone (17:15 in London on Wed 21 Oct), never the phone's.
        val titles = when (fill) {
            Fill.EMPTY -> emptyList()
            Fill.ONE -> listOf("Today 14:02 · 1:23")
            Fill.MANY -> listOf("Today 16:40 · 0:48", "Yesterday 08:15 · 2:05")
        }
        titles.forEach { t ->
            if (rows.none { it.title == t }) fail("$name: no row titled \"$t\" (rows: ${rows.map { it.title }})")
            if (!onScreen(t)) fail("$name: \"$t\" isn't on screen")
        }
        when (fill) {
            Fill.EMPTY -> if (rows.isNotEmpty()) fail("$name: rows with no notes ($rows)")
            Fill.ONE -> ScreenShots.assertShows(compose, name, VoiceNoteRules.MAKE_CARDS)
            Fill.MANY -> {
                if (!onScreen("Mentions Sam")) fail("$name: the tidied note doesn't say who it mentions")
                if (!onScreen("2 cards offered")) fail("$name: the tidied note doesn't say its cards")
                if (!onScreen("Book the boiler service for Friday.")) fail("$name: the tidied note doesn't show the tidy note")
            }
        }
        return core
    }

    /**
     * Walk-through 2026-12-01 A18: in the Life page shape: Close, one ⓘ by the title with what happens to a recording
     * behind it (not open at the foot); a blank page says so once, in one raised card holding its line and how to
     * make a note, with no sentence on the bare page.
     */
    private fun assertPageShape(name: String, empty: Boolean) {
        if (compose.onAllNodes(hasText(VoiceNoteRules.CLOSE) and hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) fail("$name: no Close")
        val i = compose.onAllNodes(hasContentDescription(LifePageRules.INFO_LABEL), useUnmergedTree = true).fetchSemanticsNodes()
        if (i.size != 1) fail("$name: ${i.size} ⓘ by the title")
        if (i[0].config.getOrNull(SemanticsProperties.StateDescription) != "Hidden") fail("$name: the ⓘ's words are open before it's tapped")
        if (onScreen("Recordings stay")) fail("$name: what happens to a recording is open on the page")
        if (compose.onAllNodes(hasText(LifePageRules.ADD), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) fail("$name: + Add on a page added to from Capture")
        val card = compose.onAllNodes(hasTestTag(LIFE_EMPTY_TAG), useUnmergedTree = true).fetchSemanticsNodes()
        if (!empty) {
            if (card.isNotEmpty()) fail("$name: the empty card shows beside notes")
            return
        }
        if (card.size != 1) fail("$name: ${card.size} empty cards")
        val box = card[0].boundsInRoot
        listOf(VoiceNoteRules.EMPTY_LINE, "take a voice note").forEach { t ->
            val n = compose.onAllNodes(SemanticsMatcher("shows \"$t\"") { node ->
                node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { DateGlue.plain(it.text).contains(t) }
            }, useUnmergedTree = true).fetchSemanticsNodes()
            if (n.isEmpty()) fail("$name: \"$t\" isn't on screen")
            if (n.none { box.contains(it.boundsInRoot.center) }) fail("$name: \"$t\" sits outside the empty card")
        }
        if (onScreen("No voice notes yet ·")) fail("$name: the old one-line header is still on the page")
    }

    /**
     * Found and fixing week 10, A9 (g17 1): the page has one gold thing at most, Make cards on the first note that offers
     * it; Close, Play, Keep/Kept, Delete and Undo are in ink.
     */
    private fun assertOneGold(name: String, rows: List<os.meka.core.domain.VoiceNoteRow>) {
        fun marked(on: Boolean) = SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, on)
        val gold = compose.onAllNodes(marked(true), useUnmergedTree = true).fetchSemanticsNodes()
        if (gold.size > 1) fail("$name: ${gold.size} gold things, want one at most")
        val lead = rows.firstOrNull { it.canMakeCards }
        gold.forEach { n ->
            val said = n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString()
            if (lead == null || said != "Make cards from the note of " + lead.title) fail("$name: \"$said\" is gold; only the first note's Make cards may be")
        }
        if (compose.onAllNodes(hasText(VoiceNoteRules.CLOSE) and marked(false), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) {
            fail("$name: Close isn't marked as in ink")
        }
        listOf("Play ", "Delete the note of ").forEach { w ->
            if (compose.onAllNodes(hasContentDescription(w, substring = true) and marked(true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
                fail("$name: a \"${w.trim()}\" button is gold")
            }
        }
    }

    /** Works by hand: a row opens to say how long it's kept; Keep keeps it; Delete deletes it with Undo; Undo puts it back. */
    /** How many "Show all" / "Show less" cues are drawn. */
    private fun moreCues(label: String): Int = compose.onAllNodes(hasTestTag(VOICE_NOTE_MORE_TAG) and hasText(label), useUnmergedTree = true)
        .fetchSemanticsNodes().size

    /**
     * Found and fixing week 10, A2 (g17 6): the cover cut the garden note at "…and plant the b…" with no sign there was
     * more. A note cut at three lines says "Show all" under it, a tap opens the whole note with "Show less", and the open
     * Fold, where it fits, says neither.
     */
    private fun showAll(core: MekaCore, cover: Boolean) {
        val name = if (cover) "voice-notes-cover-show-all" else "voice-notes-inner-show-all"
        val garden = core.voiceNoteRows(VoiceNoteStore.notes.value.orEmpty(), onMac = false).first { it.title == "Yesterday 08:15 · 2:05" }
        if (!cover) {
            if (moreCues(VoiceNoteRules.SHOW_ALL) != 0) fail("$name: \"Show all\" under a note that fits")
            return
        }
        if (moreCues(VoiceNoteRules.SHOW_ALL) != 1) fail("$name: ${moreCues(VoiceNoteRules.SHOW_ALL)} \"Show all\" cues, want one, under the garden note")
        val open = compose.onAllNodes(hasContentDescription(garden.title + ". ", substring = true) and hasClickAction())
        if (open.fetchSemanticsNodes().isEmpty()) fail("$name: the garden note can't be opened")
        open[0].performSemanticsAction(SemanticsActions.OnClick)
        until { moreCues(VoiceNoteRules.SHOW_LESS) == 1 }
        if (moreCues(VoiceNoteRules.SHOW_LESS) != 1) fail("$name: the open note doesn't offer \"Show less\"")
        if (ScreenShots.assertNotEllipsized(compose, name, setOf(LoneWordGlue.kept(garden.text))) == 0) fail("$name: the garden note isn't drawn to check")
    }

    private fun byHand(core: MekaCore) {
        val name = "voice-notes-by-hand"
        // A18: the ⓘ unfolds what happens to a recording and folds it away again.
        val info = hasContentDescription(LifePageRules.INFO_LABEL)
        compose.onAllNodes(info, useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.OnClick)
        until { onScreen("Recordings stay") }
        if (!onScreen("Recordings stay")) fail("$name: the ⓘ didn't open")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("voice-notes", "cover-dark-info"))
        compose.onAllNodes(info, useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.OnClick)
        until { !onScreen("Recordings stay") }
        if (onScreen("Recordings stay")) fail("$name: the ⓘ didn't close")
        val row = core.voiceNoteRows(VoiceNoteStore.notes.value.orEmpty(), onMac = false).single()
        val open = compose.onAllNodes(hasContentDescription(row.title + ". ", substring = true) and hasClickAction())
        if (open.fetchSemanticsNodes().isEmpty()) fail("$name: the row can't be opened")
        open[0].performSemanticsAction(SemanticsActions.OnClick)
        until { onScreen(row.keepLine) }
        if (!onScreen(row.keepLine)) fail("$name: opening the row didn't say \"${row.keepLine}\"")

        val keep = compose.onAllNodes(hasText(VoiceNoteRules.KEEP) and hasClickAction())
        if (keep.fetchSemanticsNodes().isEmpty()) fail("$name: no Keep")
        keep[0].performSemanticsAction(SemanticsActions.OnClick)
        until { VoiceNoteStore.notes.value?.singleOrNull()?.kept == true && onScreen("Kept · Navilife won't delete it") }
        if (VoiceNoteStore.notes.value?.singleOrNull()?.kept != true) fail("$name: Keep didn't keep the note")
        if (!onScreen("Kept · Navilife won't delete it")) fail("$name: a kept note doesn't say so")
        assertOneGold("$name-kept", core.voiceNoteRows(VoiceNoteStore.notes.value.orEmpty(), onMac = false))
        if (compose.onAllNodes(hasText("Kept") and SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, false), useUnmergedTree = true)
                .fetchSemanticsNodes().isEmpty()) fail("$name: Kept isn't in ink")

        val delete = compose.onAllNodes(hasText(VoiceNoteRules.DELETE) and hasClickAction())
        if (delete.fetchSemanticsNodes().isEmpty()) fail("$name: no Delete")
        delete[0].performSemanticsAction(SemanticsActions.OnClick)
        val deleted = "Deleted the note from Today 14:02"
        until { VoiceNoteStore.notes.value.orEmpty().isEmpty() && onScreen(deleted) }
        if (VoiceNoteStore.notes.value.orEmpty().isNotEmpty()) fail("$name: Delete left the note")
        if (!onScreen(deleted)) fail("$name: Delete didn't say \"$deleted\"")

        val undo = compose.onAllNodes(hasText("Undo") and hasClickAction())
        if (undo.fetchSemanticsNodes().isEmpty()) fail("$name: no Undo once a note is deleted")
        if (compose.onAllNodes(hasText("Undo") and SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, false))
                .fetchSemanticsNodes().isEmpty()) fail("$name: Undo isn't in ink")
        undo[0].performSemanticsAction(SemanticsActions.OnClick)
        until { VoiceNoteStore.notes.value.orEmpty().size == 1 && onScreen("Put back") }
        if (VoiceNoteStore.notes.value.orEmpty().size != 1) fail("$name: Undo didn't put the note back")
        if (!onScreen(row.title)) fail("$name: the note put back isn't on screen")
        ScreenShots.reshootAfterHand(compose, "voice-notes", "cover-dark-by-hand") // Walk-through 2026-11-08 A20: kept, then put back
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun coverEmpty() { pane("cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverOne() { pane("cover-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverMany() { showAll(pane("cover-dark-many", Fill.MANY), cover = true) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverManyLight() { pane("cover-light-many", Fill.MANY, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun innerEmpty() { pane("inner-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun innerMany() { showAll(pane("inner-dark-many", Fill.MANY), cover = false) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun byHand() { byHand(pane("cover-dark-by-hand", Fill.ONE)) }
}
