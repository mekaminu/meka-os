package os.meka.android.screens

import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.android.today.ARCHIVED_ALL_BAR_TAG
import os.meka.android.today.ARCHIVED_ALL_PICK_TAG
import os.meka.android.today.ARCHIVED_ALL_CONFIRM_TAG
import os.meka.android.today.ArchivedAllPane
import os.meka.core.domain.EntityTypes
import os.meka.core.domain.MailTidiedAction
import os.meka.core.domain.TidiedKind
import os.meka.core.facade.MekaCore
import os.meka.core.sync.FieldValue
import os.meka.core.sync.HlcClock
import os.meka.core.sync.InMemoryReplicaStore
import os.meka.core.sync.InMemoryServerOpStore
import os.meka.core.sync.Op
import os.meka.core.sync.PullRequest
import os.meka.core.sync.PushRequest
import os.meka.core.sync.SyncService
import os.meka.core.sync.SyncTransport
import kotlin.random.Random
import kotlin.test.fail

/**
 * Tidied mail, slice 4 on the Fold (Meka 2026-11-18 23:34, part (3)): All tidied mail on today's promos offers
 * **Select** (Select all on this page · "5 selected" · Trash 5 · Put back 5) and **Trash all 8 promos**, whose confirm
 * says how many and that they go to Trash for 30 days; Move 8 to Trash asks all eight with one Undo on the bar. The
 * promos are [ShotMailTidied]'s, the eight the Mail tile counts (week 5, A9). Invented senders (rule 13). Saved under
 * `needs-you/`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class ArchivedAllBulkScreensTest {
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = 1_792_225_800_000L // Sat 17 Oct 2026, 09:30 London
    private val ops = InMemoryServerOpStore()
    private val sync = SyncService(ops)
    private val transport = object : SyncTransport {
        override suspend fun push(request: PushRequest) = sync.push(request)
        override suspend fun pull(request: PullRequest) = sync.pull(request)
    }
    private val clock = HlcClock("server", { now })
    private var k = 0
    private fun serverWrite(id: String, fields: Map<String, FieldValue>) = fields.forEach { (f, v) ->
        ops.append(Op("srvab${k++}", "hh", EntityTypes.MAIL_TIDY, id, f, v, clock.now(), emptyList(), "server"))
    }

    private var said: String? = null

    private fun turns(ms: Long = 2_000L) {
        repeat((ms / 100).toInt()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
    }

    private fun open(): MekaCore {
        ThemeChoice.save(ApplicationProvider.getApplicationContext<ShotApplication>(), ThemeChoice.DARK)
        // Week 5, A9: the day of tidies every mail shot shares, so its promos are the tile's eight.
        serverWrite("mt1", ShotMailTidied.day(now))
        val core = MekaCore(
            householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = transport,
            secureRandom = Random(47), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
        )
        runBlocking { core.syncNow() }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                    ArchivedAllPane(core, { line, _ -> said = line }, startKind = TidiedKind.PROMOS.id, onClose = {})
                }
            }
        }
        turns()
        // The list is read off the main thread: wait for it rather than fail on a slow CI frame. The read runs in real
        // time, not the test's clock, so wait up to 15 s of wall time (ci runs 45028591163 and 45033418457 flaked on
        // the clock-only wait: "Trash all 3 promos is missing").
        val until = System.currentTimeMillis() + 15_000L
        while (!ScreenShots.texts(compose).any { it.contains("Trash all 8 promos") } && System.currentTimeMillis() < until) {
            Thread.sleep(50)
            turns(200)
        }
        return core
    }

    private fun onScreen(text: String) = ScreenShots.texts(compose).any { it.contains(text) }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun selectSeveralAndTrashAllBehindItsConfirm() {
        open()
        if (!onScreen("Trash all 8 promos")) fail("Trash all 8 promos is missing")
        // Walk-through 2026-12-13, A8: the same promos at the same times as the paged shot, the newest at 09:00.
        if (!onScreen(ShotMailTidied.NEWEST_AT_SATURDAY)) fail("the newest promo isn't at ${ShotMailTidied.NEWEST_AT_SATURDAY}")
        compose.onNodeWithText("Select").performClick()
        turns(800)
        if (!onScreen("Tap emails to select them")) fail("the bar should ask to pick emails")
        // Eight promos run to two pages, so Select all picks this page's five (as on the paged shot).
        compose.onNodeWithText("Select all on this page").performClick()
        turns(800)
        listOf("5 selected", "Trash 5", "Put back 5", "Clear this page").forEach { if (!onScreen(it)) fail("$it is missing from the bar") }
        // Walk-through 2026-12-13, A10: each row on the page has its tick beside it (gold with a check once picked).
        val ticks = compose.onAllNodes(hasTestTag(ARCHIVED_ALL_PICK_TAG), useUnmergedTree = true).fetchSemanticsNodes().size
        if (ticks == 0) fail("no tick beside the picked emails")
        // Week 9 A15 (g02 3): about five gold things while selecting (Close, Done, each picked tick, Put back); the page
        // keeps one, Put back 5 (TidiedSelectGold), and Close, Done, Clear this page, Trash 5 and the five ticks say not.
        fun marked(gold: Boolean) = compose.onAllNodes(
            androidx.compose.ui.test.SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, gold), useUnmergedTree = true,
        ).fetchSemanticsNodes()
        val golds = marked(true)
        if (golds.size != os.meka.core.domain.TidiedSelectGold.goldCount(
                os.meka.core.domain.ArchivedSelectBar("5 selected", "Clear this page", false, "Trash 5", "Put back 5", ""),
            )) fail("selecting should keep one gold thing, Put back 5: ${golds.size} gold")
        val goldWords = golds.mapNotNull { it.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.ContentDescription)?.joinToString() }
        if (goldWords != listOf("Put back 5")) fail("the one gold should be Put back 5, not $goldWords")
        if (marked(false).size < 5 + 4) fail("Close, Done, Clear this page, Trash 5 and the five ticks should each say they aren't gold: ${marked(false).size}")
        // Walk-through 2026-12-01, A3: the bar's actions read whole inside its card on the closed Fold ("Put ba" slid
        // off its edge): each one lies wholly inside the bar, and the bar inside the screen.
        val barBox = compose.onNodeWithTag(ARCHIVED_ALL_BAR_TAG, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val screenBox = compose.onNodeWithTag("screen").fetchSemanticsNode().boundsInRoot
        if (barBox.right > screenBox.right + 0.5f) fail("the selection bar runs past the screen: $barBox in $screenBox")
        listOf("Clear this page", "Trash 5", "Put back 5").forEach { label ->
            val b = compose.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            if (b.left < barBox.left - 0.5f || b.right > barBox.right + 0.5f) fail("$label is cut by the bar's edge: $b in $barBox")
        }
        // Walk-through 2026-11-22, A22: each sender line is laid at its dots, so "Oakfield Shoes · oakfield shoes.example ·
        // / Personal" never ends a line on its dot over a lone "Personal".
        if (compose.onAllNodes(hasTestTag("tidied-from"), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
            fail("the sender lines aren't laid at their dots")
        val senders = ScreenShots.texts(compose).map { os.meka.core.domain.DotBreak.plain(it) }.filter { ".example · " in it }
        if (senders.isEmpty()) fail("no sender line on the select shot")
        ScreenShots.assertNoDotEndingALine(compose, "tidied-select-cover-dark", senders)
        ScreenShots.assertNoDotStartingALine(compose, "tidied-select-cover-dark", senders)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("needs-you", "tidied-select-cover-dark"))
        compose.onNodeWithText("Done").performClick()
        turns(800)
        compose.onNodeWithText("Trash all 8 promos").performClick()
        turns(800)
        compose.onNodeWithTag(ARCHIVED_ALL_CONFIRM_TAG, useUnmergedTree = true).assertExists()
        listOf("Move 8 promos to Trash?", "can be put back for 30 days", "Move 8 to Trash", "Cancel")
            .forEach { if (!onScreen(it)) fail("the confirm should say $it") }
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("needs-you", "tidied-trash-all-cover-dark"))
        compose.onNodeWithText("Move 8 to Trash").performClick()
        turns()
        // The move runs off the main thread: wait for the bar's line in real time, as open() waits for the list (ci run
        // 49552277685 and two before it flaked on the clock-only wait: "the bar said null").
        val until = System.currentTimeMillis() + 15_000L
        while ((said == null || !onScreen(MailTidiedAction.TRASH.pending)) && System.currentTimeMillis() < until) {
            Thread.sleep(50)
            turns(200)
        }
        if (said != "Moving 8 promos to Trash at Navilife's next check") fail("the bar said $said")
        if (onScreen("Trash all 8 promos")) fail("Trash all should go once they're asked")
        if (!onScreen(MailTidiedAction.TRASH.pending)) fail("each row should say it's on its way to Trash: ${ScreenShots.texts(compose)}")
    }
}
