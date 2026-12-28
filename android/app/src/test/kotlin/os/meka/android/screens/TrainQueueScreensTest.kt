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
import androidx.compose.ui.text.AnnotatedString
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
import os.meka.android.ask.QUEUE_ADD_CARD_TAG
import os.meka.android.ask.QUEUE_ADD_ROW_TAG
import os.meka.android.ask.QUEUE_SAID_TAG
import os.meka.android.ask.TrainQueuePane
import os.meka.android.goals.GOAL_ADD_SHEET_TAG
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.QueueGold
import os.meka.core.domain.QueueRow
import os.meka.core.domain.LifePageRules
import os.meka.core.domain.QueueRules
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore
import kotlin.random.Random
import kotlin.test.fail

/**
 * The quality gate, slice 50 (build plan: "the rest of Ask's places' shots", the Train queue next): Ask → More → Train
 * queue with nothing saved, one article, and a full queue (two articles, one kept to read offline and one that couldn't
 * be, a podcast with its "opens in your podcast app", a long title, one done lately), each on the Fold's cover and
 * inner screens, Dark (and the full one in Light). Saved under `train-queue/` and read for nonsense, cut lines, broken
 * words, split dates, times and numbers, a word left alone or a line starting with a dot, the field's hint on one line,
 * and every button answering a 48 dp touch. By hand: a pasted link is saved at the top; Done moves a row to Done lately,
 * Back brings it back, Remove takes it off; a kept article opens in the reader and its Done files it. Every state keeps
 * one gold thing (week 8, A15). Invented data only (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class TrainQueueScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private var now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London

    private companion object {
        const val SETTLE_MS = 3_000L
        const val LONG_TITLE = "What the new timetable means for every stopping service between Bedford and Brighton this winter"
        /**
         * Found and fixing week 9, A6 (g11 1): the article reads as one, four different paragraphs (it was one sentence
         * printed four times, "(1)" to "(4)").
         */
        val PARAS = listOf(
            "Engineers will work through the weekend to replace the signal cables between the two stations, so trains run later.",
            "The old cables date from the 1970s and fail most often in wet weather, when water gets into the joints.",
            "Until the work is finished, the first train of the day leaves twenty minutes later and the last one ten minutes earlier.",
            "The rail company says the new cables should cut delays on the line by about a third from the spring.",
        )
        val PARA = PARAS.first()
        val HTML = "<html><head><title>Why the trains run late</title></head><body><article>" +
            PARAS.joinToString("") { "<p>$it</p>" } + "</article></body></html>"
    }

    private enum class Fill { EMPTY, ONE, KEPT, MANY }

    private fun core(): MekaCore = MekaCore(
        householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
        secureRandom = Random(50), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    private suspend fun add(core: MekaCore, url: String, title: String?): String {
        now += 60_000
        return core.addToQueue(url, title).id ?: fail("couldn't save $url")
    }

    private suspend fun fill(core: MekaCore, fill: Fill) {
        when (fill) {
            Fill.EMPTY -> Unit
            Fill.ONE -> add(core, "https://www.bbc.co.uk/news/rail-1", "Why the trains run late")
            Fill.KEPT -> {
                val kept = add(core, "https://www.bbc.co.uk/news/rail-1", "Why the trains run late")
                core.queueToFetch()
                if (!core.saveQueuePage(kept, HTML)) fail("the article's words weren't kept")
            }
            Fill.MANY -> {
                val done = add(core, "https://www.theguardian.com/travel/sleeper-trains", "Sleeper trains are back")
                val kept = add(core, "https://www.bbc.co.uk/news/rail-1", "Why the trains run late")
                add(core, "https://open.spotify.com/episode/4abc", "The Rail Podcast: signals explained")
                val online = add(core, "https://www.ft.com/content/timetable", LONG_TITLE)
                core.queueToFetch()
                if (!core.saveQueuePage(kept, HTML)) fail("the article's words weren't kept")
                core.saveQueuePage(online, null) // the fetch failed: online only for now
                now += 60_000
                core.queueDone(done, true)
            }
        }
    }

    /** Runs the main looper and the frames by turns (a tap's change reaches the recomposer through the looper). */
    private fun turns(ms: Long = SETTLE_MS) {
        repeat((ms / 100).toInt()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
    }

    /** Waits (core thread, looper and frames by turns) until [done] holds, then lets the screen settle. */
    private fun until(done: () -> Boolean) {
        repeat(40) {
            if (done()) return@repeat
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
        }
        turns()
    }

    /** Every button drawn answers a 48 dp touch (Done and Remove were ~32 dp). */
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
     * Quality gate slice 51: on the cover screen a row's Done (Back) and Remove sit under its words, never beside them
     * squeezing the title and the podcast's line.
     */
    private fun actionsUnderWords(name: String, rows: List<QueueRow>) {
        rows.forEach { r ->
            val meta = compose.onAllNodes(hasText(LoneWordGlue.kept(r.meta)), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
                ?: return@forEach // below the fold
            val primary = QueueGold.rowAction(r.done)
            listOf(primary, "Remove").forEach { label ->
                val button = compose.onAllNodes(hasText(label), useUnmergedTree = true).fetchSemanticsNodes()
                    .filter { it.boundsInRoot.top >= meta.boundsInRoot.top - 1f }
                    .minByOrNull { it.boundsInRoot.top } ?: fail("$name: no $label for \"${r.title}\"")
                if (button.boundsInRoot.top < meta.boundsInRoot.bottom - 1f) fail("$name: \"${r.title}\"'s $label sits beside its words")
            }
        }
    }

    private fun pane(name: String, fill: Fill, theme: ThemeChoice = ThemeChoice.DARK): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        val core = core()
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            fill(core, fill)
            core.tick()
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) { TrainQueuePane(core, onClose = {}) }
            }
        }
        turns()
        compose.waitForIdle()
        // Shot first, so a failing screen is still in the `fold-screens` artifact to look at.
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("train-queue", name))
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertNoBrokenWords(compose, name)
        // Walk-through 2026-12-01 A21: every pill, row, link and glyph on screen takes a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        ScreenShots.assertDatesWhole(compose, name)
        ScreenShots.assertClocksWhole(compose, name)
        ScreenShots.assertNumbersWhole(compose, name)
        ScreenShots.assertShows(compose, name, "Train queue")
        val v = core.queueView.value
        ScreenShots.assertShows(compose, name, LoneWordGlue.kept(v.summary))
        ScreenShots.assertEachOneLine(compose, name, listOf(QueueRules.addRow.label))
        // Walk-through week 5, A17: no open "Paste a link" box on the page in any state; the "+ Add a link" row is there.
        if (compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
            fail("$name: an open input box is on the page")
        }
        if (compose.onAllNodes(hasTestTag(QUEUE_ADD_ROW_TAG), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) fail("$name: no + Add a link row")
        // Walk-through 2026-12-06 A15: what the Fold keeps offline is behind the title's ⓘ, never open on the page.
        if (ScreenShots.texts(compose).any { it.contains("podcast app") || it.contains("without a signal") }) {
            fail("$name: the queue's help sits open on the page instead of behind its ⓘ")
        }
        if (compose.onAllNodes(hasContentDescription(LifePageRules.INFO_LABEL), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) {
            fail("$name: no ⓘ beside the title")
        }
        val rows = v.waiting + v.done
        val lines = listOf(v.summary) + rows.map { it.title } + rows.map { it.meta } + core.queuePages.value.values + core.queueOnline.value.values
        ScreenShots.assertNoLoneWords(compose, name, lines)
        ScreenShots.assertNoDotStartingALine(compose, name, lines)
        assertTouchTargets(name)
        assertListGold(name)
        if (name.startsWith("cover")) actionsUnderWords(name, rows)
        ScreenShots.assertReadable(compose, name, rows.map { it.title }, mustShow = false)
        when (fill) {
            Fill.EMPTY -> if (v.summary != QueueRules.EMPTY_SUMMARY) fail("$name: the empty queue says \"${v.summary}\"")
            Fill.ONE, Fill.KEPT -> if (v.summary != "1 article for the train") fail("$name: one article reads \"${v.summary}\"")
            Fill.MANY -> {
                if (v.waiting.size != 3 || v.done.size != 1) fail("$name: ${v.waiting.size} waiting, ${v.done.size} done")
                if (core.queuePages.value.size != 1) fail("$name: ${core.queuePages.value.size} articles kept offline")
                if (core.queueOnline.value.size != 1) fail("$name: ${core.queueOnline.value.size} online-only lines")
                ScreenShots.assertShows(compose, name, "WAITING")
                // The podcast's line, the one cut to "…" on the cover screen, reads whole.
                ScreenShots.assertShows(compose, name, LoneWordGlue.kept(v.waiting.first { it.kind == "podcast" }.meta))
                // Week 10, A7 (g13 9): it wraps only between its parts, never "… · opens in your / podcast app".
                val podcastMeta = v.waiting.first { it.kind == "podcast" }.meta
                ScreenShots.assertPartsWhole(compose, name, listOf(podcastMeta))
                ScreenShots.assertNoDotEndingALine(compose, name, listOf(podcastMeta))
                // Week 10, A2 (g13 3): the ft.com headline reads to "…Brighton this winter" on the cover too, never "…".
                val longTitle = (v.waiting + v.done).firstOrNull { it.title == LONG_TITLE }?.title ?: fail("$name: no row for the long headline")
                if (ScreenShots.assertNotEllipsized(compose, name, setOf(longTitle, LoneWordGlue.kept(longTitle))) == 0) {
                    fail("$name: the long headline isn't on screen to check")
                }
            }
        }
        return core
    }

    /** How many things on screen are marked gold ([gold] true) or checked and in ink (false). */
    private fun marked(gold: Boolean) =
        compose.onAllNodes(SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, gold), useUnmergedTree = true).fetchSemanticsNodes()

    /** Found and fixing, week 8, A15: the list's one gold thing is "+ Add a link"; Close and each row's button are in ink. */
    private fun assertListGold(name: String) {
        val gold = marked(true)
        if (gold.size != 1) fail("$name: ${gold.size} gold things, not 1")
        if (gold.single().config.getOrNull(SemanticsProperties.TestTag) != QUEUE_ADD_ROW_TAG) fail("$name: the gold thing isn't + Add a link")
        // Close and every row button drawn are marked too, so an unmarked page can't pass.
        val buttons = listOf("${QueueGold.DONE}: ", "${QueueGold.NOT_DONE}: ").sumOf {
            compose.onAllNodes(hasContentDescription(it, substring = true), useUnmergedTree = true).fetchSemanticsNodes().size
        }
        if (marked(false).size < 1 + buttons) fail("$name: only ${marked(false).size} things checked for gold, with $buttons row buttons")
    }

    /** The reader by hand: the kept article opens in it, its one gold is Done, and Done files it and goes back to the list. */
    private fun readByHand(core: MekaCore) {
        val name = "train-queue-reader"
        val row = core.queueView.value.waiting.single()
        val open = compose.onAllNodes(hasContentDescription("Read ${row.spoken}", substring = true) and hasClickAction())
        until { open.fetchSemanticsNodes().isNotEmpty() }
        if (open.fetchSemanticsNodes().isEmpty()) fail("$name: the kept article doesn't open in the reader")
        open[0].performSemanticsAction(SemanticsActions.OnClick)
        val done = compose.onAllNodes(hasContentDescription("Done: ${row.title}") and hasClickAction())
        until { compose.onAllNodes(hasText(PARA, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("train-queue", "cover-dark-reader"))
        // Week 9 A6 (g11 1): each paragraph of the article is in the reader once, none of them a copy of another.
        PARAS.forEach { para ->
            val n = compose.onAllNodes(hasText(para), useUnmergedTree = true).fetchSemanticsNodes().size
            if (n > 1) fail("$name: \"${para.take(30)}…\" is in the reader $n times")
        }
        if (PARAS.toSet().size != PARAS.size) fail("$name: the article repeats a paragraph")
        ScreenShots.assertShows(compose, name, "‹ Train queue")
        ScreenShots.assertNoBrokenWords(compose, name)
        assertTouchTargets(name)
        val gold = marked(true)
        if (gold.size != 1) fail("$name: ${gold.size} gold things, not 1")
        val said = gold.single().config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
        if (said != "${QueueGold.DONE}: ${row.title}") fail("$name: \"$said\" is gold, not Done")
        if (marked(false).size != 2) fail("$name: the way back and Open online aren't checked for gold")
        done[0].performSemanticsAction(SemanticsActions.OnClick)
        until { core.queueView.value.done.any { it.id == row.id } }
        if (core.queueView.value.done.none { it.id == row.id }) fail("$name: Done left the article waiting")
        ScreenShots.assertShows(compose, name, "DONE LATELY")
        assertListGold(name)
    }

    /**
     * Works by hand: paste a link and press Done on the keyboard: it is saved at the top; Done on a row moves it to
     * Done lately, Back brings it back, Remove takes it off the queue.
     */
    /**
     * Walk-through 2026-12-20 A11 (g11 7: "Saved for the train: Strike dates" loose under the add row): the said line is
     * drawn inside the add card, under + Add a link's words and within the card's edges, not a bare caption on the page.
     */
    private fun assertSaidInAddCard(name: String, expected: String) {
        until { compose.onAllNodes(hasTestTag(QUEUE_SAID_TAG), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        turns(1_000)
        val said = compose.onAllNodes(hasTestTag(QUEUE_SAID_TAG), useUnmergedTree = true).fetchSemanticsNodes().singleOrNull()
            ?: fail("$name: no said line after Save")
        val text = said.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }.orEmpty()
        if (text != LoneWordGlue.kept(expected)) fail("$name: the said line reads \"$text\", not \"$expected\"")
        val card = compose.onAllNodes(hasTestTag(QUEUE_ADD_CARD_TAG), useUnmergedTree = true).fetchSemanticsNodes().single().boundsInRoot
        val row = compose.onAllNodes(hasTestTag(QUEUE_ADD_ROW_TAG), useUnmergedTree = true).fetchSemanticsNodes().single().boundsInRoot
        val line = said.boundsInRoot
        if (!QueueRules.SAID_IN_ADD_CARD) fail("$name: the said line isn't kept in the add card")
        if (line.top < row.bottom - 1f) fail("$name: the said line (top ${line.top}) isn't under the row (bottom ${row.bottom})")
        if (line.left < card.left || line.right > card.right + 1f || line.bottom > card.bottom + 1f || line.top < card.top) {
            fail("$name: the said line $line sits outside the add card $card")
        }
    }

    private fun byHand(core: MekaCore) {
        val name = "train-queue-by-hand"
        now += 60_000 // a minute after the saved article, so the pasted link is the newest
        // Walk-through week 5, A17: + Add a link opens its sheet; Save is dark until there's a link in the words.
        fun sheetOpen() = compose.onAllNodes(hasTestTag(GOAL_ADD_SHEET_TAG), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        val box = hasContentDescription(QueueRules.HINT_SPOKEN) and SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText)
        val save = hasContentDescription("${QueueRules.addSheet.addLabel}, ${QueueRules.addSheet.title}")
        fun saveDark() = compose.onAllNodes(save, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.config?.contains(SemanticsProperties.Disabled) == true
        if (sheetOpen()) fail("$name: the link sheet is open before + Add a link is tapped")
        compose.onNodeWithTag(QUEUE_ADD_ROW_TAG, useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        turns(1_000)
        if (!sheetOpen()) fail("$name: + Add a link opened no sheet")
        if (!saveDark()) fail("$name: Save is lit with nothing typed")
        compose.onAllNodes(box, useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString("just words")) }
        turns(500)
        if (!saveDark()) fail("$name: Save is lit for words with no link")
        val oneLine = compose.onAllNodes(box, useUnmergedTree = true)[0].fetchSemanticsNode().size.height
        compose.onAllNodes(box, useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.SetText) {
            it(AnnotatedString("Strike dates https://www.bbc.co.uk/news/strike-2"))
        }
        turns(500)
        if (saveDark()) fail("$name: Save stayed dark with a link typed")
        // Walk-through week 8, A7 (g6 2: the field read "ttps://www.bbc…"): the words and link wrap from their start,
        // so the field is taller than its one line of "just words" instead of sliding sideways to the cursor.
        val tall = compose.onAllNodes(box, useUnmergedTree = true)[0].fetchSemanticsNode().size.height
        if (tall < oneLine * 1.5f) fail("$name: the pasted link didn't wrap (field $tall px tall, one line $oneLine px)")
        // Walk-through week 9, A5 (g11 6: "…/news/strike" over "-2"): the link wraps at its slashes and dots, never
        // beside a hyphen, so "strike-2" stays whole on one line.
        val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        compose.onAllNodes(box, useUnmergedTree = true)[0].fetchSemanticsNode().config
            .getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        val drawn = layouts.firstOrNull() ?: fail("$name: the link field has no text layout")
        val drawnText = drawn.layoutInput.text.text
        if (drawn.lineCount < 2) fail("$name: the pasted link is on one line, so its wrap isn't checked")
        for (line in 1 until drawn.lineCount) {
            val at = drawn.getLineStart(line)
            val near = listOfNotNull(drawnText.getOrNull(at - 1), drawnText.getOrNull(at))
            if (near.any { it == '-' || it == os.meka.core.domain.LinkWrapRules.HELD_HYPHEN }) {
                fail("$name: the link breaks beside a hyphen: \"${drawnText.substring(drawn.getLineStart(line - 1), at)}\" over \"${drawnText.substring(at)}\"")
            }
        }
        if (!drawnText.contains("strike${os.meka.core.domain.LinkWrapRules.HELD_HYPHEN}2")) fail("$name: the link's hyphen isn't drawn held ($drawnText)")
        compose.onNodeWithTag(GOAL_ADD_SHEET_TAG, useUnmergedTree = true).captureRoboImage(ScreenShots.path("train-queue", "cover-dark-add-link"))
        compose.onAllNodes(save, useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.OnClick)
        until { !sheetOpen() }
        if (sheetOpen()) fail("$name: the link sheet stayed open after Save")
        until { core.queueView.value.waiting.size == 2 }
        val top = core.queueView.value.waiting.firstOrNull() ?: fail("$name: the pasted link wasn't saved")
        if (!top.url.contains("strike-2")) fail("$name: the pasted link isn't at the top (${top.url})")
        assertSaidInAddCard(name, "Saved for the train: ${top.title}")
        // Walk-through week 6, A12: the by-hand shot is the queue the hand just added to: the saved link waits beside
        // the article it started with, and the header counts both (not the link filed under Done lately, "1 article").
        val saved = core.queueView.value
        if (saved.summary != "2 articles for the train") fail("$name: after saving a link the queue reads \"${saved.summary}\"")
        if (saved.done.isNotEmpty()) fail("$name: something is under Done lately before Done was tapped")
        if (saved.waiting.none { it.title == "Why the trains run late" }) fail("$name: the article it started with is no longer waiting")
        ScreenShots.assertShows(compose, name, LoneWordGlue.kept(saved.summary))
        ScreenShots.assertShows(compose, name, "WAITING")
        if (compose.onAllNodes(hasText("DONE LATELY"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
            fail("$name: Done lately shows before anything was done")
        }
        ScreenShots.reshootAfterHand(compose, "train-queue", "cover-dark-by-hand")

        fun tap(description: String) {
            val n = compose.onAllNodes(hasContentDescription(description) and hasClickAction())
            // The core's view can change a frame before the row is drawn (ci run 43557376345): wait for the row itself.
            until { n.fetchSemanticsNodes().isNotEmpty() }
            if (n.fetchSemanticsNodes().isEmpty()) fail("$name: no \"$description\"")
            ScreenShots.assertPill(compose, name, description, hasContentDescription(description)) // Done, Back and Remove (week 8, A15)
            n[0].performSemanticsAction(SemanticsActions.OnClick)
        }
        tap("Done: ${top.title}")
        until { core.queueView.value.done.any { it.id == top.id } }
        if (core.queueView.value.done.none { it.id == top.id }) fail("$name: Done left \"${top.title}\" waiting")
        ScreenShots.assertShows(compose, name, "DONE LATELY")
        assertListGold(name)

        tap("${QueueGold.NOT_DONE}: ${top.title}")
        until { core.queueView.value.waiting.any { it.id == top.id } }
        if (core.queueView.value.waiting.none { it.id == top.id }) fail("$name: Back didn't bring \"${top.title}\" back")

        tap("Remove ${top.title}")
        until { (core.queueView.value.waiting + core.queueView.value.done).none { it.id == top.id } }
        if ((core.queueView.value.waiting + core.queueView.value.done).any { it.id == top.id }) fail("$name: Remove left it")
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun coverEmpty() { pane("cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverOne() { pane("cover-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverMany() { pane("cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverManyLight() { pane("cover-light-many", Fill.MANY, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun innerEmpty() { pane("inner-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun innerMany() { pane("inner-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun byHand() { byHand(pane("cover-dark-by-hand", Fill.ONE)) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun reader() { readByHand(pane("cover-dark-kept", Fill.KEPT)) }
}
