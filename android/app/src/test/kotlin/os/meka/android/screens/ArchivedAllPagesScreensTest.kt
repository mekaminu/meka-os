package os.meka.android.screens

import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToKey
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
import os.meka.android.notify.NOTIFY_CHOICE_SHEET_TAG
import os.meka.android.today.ARCHIVED_ALL_PAGER_TAG
import os.meka.android.today.ArchivedAllPane
import os.meka.core.domain.ArchivedAllRules
import os.meka.core.domain.EntityTypes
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
 * Tidied mail, slice 5 on the Fold (Meka 2026-11-18 23:34, part (4)): All tidied mail shows five emails a page with
 * Needs you's pager ("1–5 of 8", ‹ ›); Select all on this page picks this page's five, and a pick on another page is kept
 * and counted. Invented senders (rule 13). Saved under `needs-you/`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class ArchivedAllPagesScreensTest {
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
        ops.append(Op("srvpg${k++}", "hh", EntityTypes.MAIL_TIDY, id, f, v, clock.now(), emptyList(), "server"))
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
        // Week 5, A9: the day of tidies every mail shot shares (the tile's 8 promos), with its invented shops, never
        // "Sender 8 · Weekend sale p8" placeholders.
        // Walk-through 2026-12-13, A8: at the same times as the select shot's (the newest 09:00), not half an hour earlier.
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
        // The list is read off the main thread: wait for it (up to 6 s more) rather than fail on a slow CI frame.
        repeat(30) { if (!ScreenShots.texts(compose).any { it.contains("Trash all 8 promos") }) turns(200) }
        return core
    }

    private fun onScreen(text: String) = ScreenShots.texts(compose).any { it.contains(text) }

    /**
     * Scrolls the list straight to the pager's item by its key. Not performScrollToNode: with the clock held and the
     * shops' two-line rows, its scroll-and-look loop never found the pager after Select all (hung ci run 45084901801).
     */
    private fun toPager() {
        compose.onNodeWithTag("archived-all").performScrollToKey("pager")
        turns(600)
        if (compose.onAllNodes(hasTestTag(ARCHIVED_ALL_PAGER_TAG)).fetchSemanticsNodes().isEmpty()) fail("the pager is not on screen")
    }

    private fun toTop() {
        compose.onNodeWithTag("archived-all").performScrollToIndex(0)
        turns(600)
    }

    private val shops = ShotMailTidied.shops.map { it.first }

    /** Every sender whose row is on the page (its "Lantern Books · lanternbooks.example" line, not the chips), top to bottom. */
    private fun senders(): Set<String> {
        toTop()
        val seen = mutableSetOf<String>()
        // A22: the sender line is laid at its dots with no-break spaces, so it's read back as one plain line.
        fun read() = ScreenShots.texts(compose).map { os.meka.core.domain.DotBreak.plain(it) }.forEach { t ->
            shops.forEach { from -> if ("$from · ${ShotMailTidied.domain(from)}" in t) seen += from }
            if (Regex("Sender \\d|Weekend sale p\\d").containsMatchIn(t)) fail("a placeholder sender is on screen: $t")
        }
        read()
        compose.onNodeWithTag("archived-all").performScrollToIndex(7)
        turns(300)
        read()
        toPager()
        read()
        return seen
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun fiveAPageWithThePagerAndSelectAllOnThisPage() {
        open()
        val first = senders()
        if (first != shops.drop(3).toSet()) fail("page one should hold the newest five, held $first")
        toTop()
        if (!onScreen(ShotMailTidied.NEWEST_AT_SATURDAY)) fail("the newest promo isn't at ${ShotMailTidied.NEWEST_AT_SATURDAY}, as on the select shot")
        toPager()
        if (!onScreen("1–5 of 8")) fail("the pager should say 1–5 of 8")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("needs-you", "tidied-pages-cover-dark"))
        // Walk-through 2026-12-01 A21: the pager's ‹ ›, the rows and the links on All tidied mail take a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, "tidied-pages-cover-dark", everyTap = true)
        compose.onNodeWithContentDescription("Next page").performClick()
        turns(1_000)
        toPager()
        if (!onScreen("6–8 of 8")) fail("› should open 6–8 of 8")
        val second = senders()
        if (second != shops.take(3).toSet()) fail("page two should hold the oldest three, held $second")
        toPager()
        compose.onNodeWithContentDescription("Previous page").performClick()
        turns(1_000)
        toTop()
        compose.onNodeWithText("Select").performClick()
        turns(800)
        compose.onNodeWithText("Select all on this page").performClick()
        turns(800)
        listOf("5 selected", "Trash 5", "Clear this page").forEach { if (!onScreen(it)) fail("$it is missing from the bar") }
        ScreenShots.assertWholeTargets(compose, "tidied-pages-select-cover-dark", everyTap = true)
        toPager()
        compose.onNodeWithContentDescription("Next page").performClick()
        turns(1_000)
        toTop()
        compose.onNodeWithText("Select all on this page").performClick()
        turns(800)
        listOf("8 selected", "Trash 8").forEach { if (!onScreen(it)) fail("$it is missing after page two") }
        compose.onNodeWithText("Clear this page").performClick()
        turns(800)
        if (!onScreen("5 selected")) fail("Clear this page should keep page one's five")
    }

    /** Found and fixing week 9, A12 (g02 6): the page's help is behind the title's ⓘ, not a paragraph under the list. */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun theHelpIsBehindTheTitlesINotUnderTheList() {
        open()
        fun helpShown() = ScreenShots.texts(compose).any { "while Put back still works" in it.replace('\u00A0', ' ') }
        toPager()
        if (helpShown()) fail("the help paragraph is still under the list")
        toTop()
        if (helpShown()) fail("the help is open before its ⓘ is tapped")
        compose.onNodeWithContentDescription(os.meka.core.domain.LifePageRules.INFO_LABEL).performClick()
        turns(1_000)
        if (!helpShown()) fail("the ⓘ doesn't unfold the page's help")
        compose.onNodeWithContentDescription(os.meka.core.domain.LifePageRules.INFO_LABEL).performClick()
        turns(1_000)
        if (helpShown()) fail("a second tap on the ⓘ should fold the help away")
    }

    private fun sheetOpen() = compose.onAllNodes(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)).fetchSemanticsNodes().isNotEmpty()

    private fun waitFor(ok: () -> Boolean) { repeat(30) { if (!ok()) turns(200) } }

    private fun has(spoken: String) = compose.onAllNodes(hasContentDescription(spoken)).fetchSemanticsNodes().isNotEmpty()

    /** A sheet line read with plain spaces (the sheet keeps short words with their neighbours). */
    private fun sheetSays(line: String): Boolean {
        val says = SemanticsMatcher("reads \"$line\"") { n ->
            n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }?.replace('\u00A0', ' ') == line
        }
        return compose.onAllNodes(says and hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)), useUnmergedTree = true)
            .fetchSemanticsNodes().isNotEmpty()
    }

    private fun pick(label: String) {
        compose.onAllNodes(hasText(label) and hasClickAction() and hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)))[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        waitFor { !sheetOpen() }
        if (sheetOpen()) fail("choosing $label didn't close the sheet")
        turns(1_000)
    }

    /**
     * Week 5, A17: the kind and sender chip rows ran off the cover's edge ("Newsletter", "S" in "Sender 2 · 1 | S").
     * Now "Showing" · "Promos · 8" › and "From" · "All senders" › rows open their sheets, and a pick filters the list.
     */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun theFiltersAreRowsOpeningTheirSheetsByHand() {
        open()
        toTop()
        val showing = "Showing Promos · 8. Opens the choices"
        if (!has(showing)) fail("no \"$showing\" row")
        if (!has("From All senders. Opens the senders")) fail("no From · All senders row")
        // No open chip of a kind or a sender on the page.
        listOf(ArchivedAllRules.LAST_30, "Newsletters · ", "${shops.first()} · 1").forEach { chip ->
            if (ScreenShots.texts(compose).any { it.startsWith(chip) }) fail("an open \"$chip\" chip is still on the page")
        }
        compose.onNode(hasContentDescription(showing)).performClick()
        waitFor { sheetOpen() }
        if (!sheetOpen()) fail("Showing didn't open its sheet")
        if (!sheetSays("Today's promos")) fail("the kind sheet doesn't say what Promos shows")
        pick(ArchivedAllRules.LAST_30)
        waitFor { has("Showing Last 30 days. Opens the choices") }
        if (!has("Showing Last 30 days. Opens the choices")) fail("the row doesn't say Last 30 days")

        val shop = shops.last()
        compose.onNode(hasContentDescription("From All senders. Opens the senders")).performClick()
        waitFor { sheetOpen() }
        if (!sheetOpen()) fail("From didn't open its sheet")
        if (!sheetSays("1 email tidied in the last 30 days")) fail("the sender sheet doesn't say how many each sent")
        pick(shop)
        waitFor { has("From $shop. Opens the senders") }
        if (!has("From $shop. Opens the senders")) fail("the row doesn't say $shop")
        if (!onScreen("$shop · 1 email tidied in the last 30 days")) fail("the list isn't filtered to $shop")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("needs-you", "tidied-filters-cover-dark"))
    }
}
