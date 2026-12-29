package os.meka.android.screens

import android.net.Uri
import android.os.Looper
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.core.app.ActivityOptionsCompat
import java.io.ByteArrayOutputStream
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
import androidx.compose.ui.text.AnnotatedString
import os.meka.android.goals.GOAL_ADD_SHEET_TAG
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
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
import os.meka.android.export.EXPORT_CARD_TAG
import os.meka.android.export.YourData
import os.meka.core.domain.DataExport
import os.meka.core.domain.DateGlue
import os.meka.core.domain.DocumentRules
import os.meka.core.domain.DatabaseProtectionRules
import os.meka.core.domain.LifePageRules
import os.meka.core.domain.VaultPage
import os.meka.core.domain.YourDataPageRules
import os.meka.core.domain.LoneWordGlue
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore
import kotlin.random.Random
import kotlin.test.fail

/**
 * The quality gate, slice 42 (build plan: "the rest of Ask's places"): the Vault (documents, the export) and Your data,
 * on the Fold's cover and inner screens with nothing in, one document and a full set, Dark (and the full set in Light).
 * Saved under `vault/` and `your-data/` and read for nonsense, cut lines, words broken in two, dates split across lines,
 * the add field's hint on one line, the Vault's line never saying the same as the empty summary under it, the export's
 * line naming documents (they are in the file), and Export everything never a dead button with nothing to export.
 * Invented data only (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class VaultScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London

    private fun core(): MekaCore = MekaCore(
        householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
        secureRandom = Random(44), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    private companion object { const val SETTLE_MS = 3_000L }

    /** Android's own save screen, answering at once with [saveTo] (nothing picked while it is null). */
    private var saveTo: Uri? = null
    private val saveScreen = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                dispatchResult(requestCode, saveTo)
            }
        }
    }

    private enum class Place(val area: String, val title: String) { VAULT("vault", "Vault"), YOUR_DATA("your-data", "Your data") }

    private enum class Fill { EMPTY, ONE, MANY }

    private suspend fun fill(core: MekaCore, fill: Fill) {
        if (fill == Fill.EMPTY) return
        // Walk-through 2026-12-01 A11: the same documents Trips reads for the next trip (ShotLife).
        val docs = if (fill == Fill.MANY) ShotLife.VAULT_DOCUMENTS else ShotLife.VAULT_DOCUMENTS.take(1)
        docs.forEach { check(!core.addDocument(it).refused) }
    }

    private fun shoot(place: Place, name: String, fill: Fill, theme: ThemeChoice = ThemeChoice.DARK): MekaCore {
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
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides saveScreen) {
                MekaTheme {
                    Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) {
                        when (place) {
                            Place.VAULT -> YourData(core, onClose = {}, vaultLine = DocumentRules.VAULT_LINE)
                            Place.YOUR_DATA -> YourData(core, onClose = {})
                        }
                    }
                }
            }
        }
        compose.mainClock.advanceTimeBy(SETTLE_MS)
        compose.waitForIdle()
        // The export's count comes from the core's own thread (a LaunchedEffect), so wait for it in real time too.
        val summary = runBlocking { core.exportSummary() }
        // Walk-through 2026-12-13 A12 (g13b 1): with nothing kept one line says so, not a count under what exports.
        val exportShows = YourDataPageRules.showsExport(onVault = place == Place.VAULT, summary = summary)
        val lead = YourDataPageRules.lead(summary)?.takeIf { exportShows }?.let { LoneWordGlue.kept(it) }
        // Walk-through 2026-12-20 A8 (g22 9): an empty Vault has no export to wait for; its own line is the page.
        // Walk-through 2026-12-27 A10 (g25 2): that line is the blank Vault's one card's.
        val waitFor = if (!exportShows) LoneWordGlue.kept(VaultPage.BLANK_CARD_LINE) else lead ?: summary.totalLine
        var n = 0
        while (compose.onAllNodes(hasText(waitFor), useUnmergedTree = true).fetchSemanticsNodes().isEmpty() && n++ < 80) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
        }
        compose.mainClock.advanceTimeBy(SETTLE_MS)
        compose.waitForIdle()
        // Shot first, so a failing screen is still in the `fold-screens` artifact to look at.
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path(place.area, name))
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertDatesWhole(compose, name)
        ScreenShots.assertNumbersWhole(compose, name)
        ScreenShots.assertShows(compose, name, place.title)
        // Walk-through 2026-12-01 A21: every pill, row, link and glyph on screen takes a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        lead?.let { ScreenShots.assertShows(compose, name, it) }
        if ("documents" !in DataExport.intro(DataExport.PHONE)) fail("$name: the export's line doesn't name documents")
        val shown = ScreenShots.texts(compose)
        if (shown.any { "when the Vault lands" in DateGlue.plain(it) }) fail("$name: the export still waits on the Vault")
        val countShows = YourDataPageRules.showsCount(onVault = place == Place.VAULT, summary = summary)
        if (countShows) ScreenShots.assertShows(compose, name, summary.totalLine)
        else if (summary.total == 0) { if (shown.any { DateGlue.plain(it) == summary.totalLine || "1 item" == DateGlue.plain(it) }) fail("$name: nothing to export said twice") }
        // Walk-through 2026-12-20 A9 (g22 9): only documents kept: the page's line ("1 document") says it, the export never again.
        else if (shown.count { DateGlue.plain(it) == summary.totalLine } > 1) fail("$name: \"${summary.totalLine}\" said twice")
        // Week 8, A13: what it saves, the count and the button are one card.
        // Walk-through 2026-12-20 A8 (g22 9): never a dimmed button; with nothing kept the Vault leaves the export out.
        if (exportShows) ScreenShots.assertInCard(compose, name, EXPORT_CARD_TAG,
            listOfNotNull(lead, summary.totalLine.takeIf { countShows },
                DataExport.EXPORT_BUTTON.takeIf { YourDataPageRules.showsButton(summary) }))
        val drawn = shown.map { DateGlue.plain(it) }
        if (summary.total == 0) {
            if (DataExport.EXPORT_BUTTON in drawn) fail("$name: Export everything drawn with nothing to export")
            if (!exportShows && (drawn.any { "EXPORT EVERYTHING" in it } || drawn.any { DataExport.EMPTY_LINE.take(20) in it }))
                fail("$name: the empty Vault still shows the export")
        }
        if (place == Place.VAULT) {
            val v = core.documentsView.value
            if (VaultPage.blank(v)) assertBlankCard(name) else ScreenShots.assertShows(compose, name, LoneWordGlue.kept(v.pageLine))
            // Week 5, A17: no open box on the page; "+ Add a document" is a row opening the line's sheet.
            if (editableBoxes().isNotEmpty()) fail("$name: an open input box on the Vault's page")
            assertPageShape(name, blank = VaultPage.blank(v))
            // Week 5, A15: no document is named again by the page's line.
            if (v.rows.size == 1) {
                val title = v.rows.single().title
                if (title in v.pageLine) fail("$name: \"$title\" said again above its card")
                if (v.rows.single().status.startsWith("Expires in")) fail("$name: the card says \"Expires\" twice")
            }
            ScreenShots.assertReadable(compose, name, v.rows.flatMap { listOf(it.title, it.line, it.status) }, mustShow = false)
            ScreenShots.assertNoLoneWords(compose, name, listOf(v.pageLine))
            if (fill == Fill.EMPTY && v.pageLine != DocumentRules.EMPTY_LINE) fail("$name: \"${v.pageLine}\" with no documents")
            if (fill == Fill.EMPTY && !VaultPage.blank(v)) fail("$name: no documents but the Vault isn't blank")
            // Week 6, A17: the page says things in plain words, each once.
            if (shown.any { "SQLCipher" in it || "Keystore" in it }) fail("$name: developer words on the Vault")
            if (shown.count { "in time to renew" in it } > 1) fail("$name: \"in time to renew\" said twice")
            if (fill == Fill.MANY && v.rows.size != 6) fail("$name: ${v.rows.size} rows for six documents")
            if (fill == Fill.MANY && v.rows.none { it.statusLit }) fail("$name: the licence running out next month isn't lit")
            assertGoldOnlyOnAdd(name, atLeast = if (fill == Fill.MANY) 2 else 1)
        } else {
            assertYourDataPage(name, gold = if (summary.total > 0) 1 else 0)
        }
        return core
    }

    /**
     * Week 8, A15: Your data in the shared page shape: no second name over its card, no small print under the button, no
     * + Add, its help behind the title's ⓘ, and [gold] gold things: Export everything, or none with nothing to export.
     */
    private fun assertYourDataPage(name: String, gold: Int) {
        ScreenShots.assertShows(compose, name, VaultPage.CLOSE)
        val shown = ScreenShots.texts(compose).map { DateGlue.plain(it) }
        if ("EXPORT EVERYTHING" in shown) fail("$name: the page names itself twice")
        if (shown.any { LifePageRules.ADD in it }) fail("$name: + Add with nothing to add here")
        val help = listOf(DataExport.intro(DataExport.PHONE), VaultPage.EXPORT_FILE, DatabaseProtectionRules.PHONE_LINE).map { DateGlue.plain(it) }
        help.firstOrNull { h -> shown.any { h in it } }?.let { fail("$name: \"$it\" still on the page") }
        fun lit(v: Boolean) = compose.onAllNodes(SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, v), useUnmergedTree = true)
            .fetchSemanticsNodes().size
        if (lit(true) != gold) fail("$name: ${lit(true)} gold things on Your data, not $gold")
        val button = compose.onAllNodes(hasText(DataExport.EXPORT_BUTTON) or hasText(YourDataPageRules.AGAIN), useUnmergedTree = true)
            .fetchSemanticsNodes().isNotEmpty()
        if (lit(true) + lit(false) < (if (button) 2 else 1)) fail("$name: Close and the export aren't both checked for gold")
    }

    /** Export everything by hand: the file is written where he picked, its line says so, and nothing on the page is gold after. */
    private fun exportByHand(name: String) {
        val uri = Uri.parse("content://shots/navilife-export.json")
        val written = ByteArrayOutputStream()
        Shadows.shadowOf(ApplicationProvider.getApplicationContext<ShotApplication>().contentResolver).registerOutputStream(uri, written)
        saveTo = uri
        compose.onNodeWithText(DataExport.EXPORT_BUTTON).performSemanticsAction(SemanticsActions.OnClick)
        fun saved() = ScreenShots.texts(compose).any { DateGlue.plain(it).startsWith("Saved navilife-export-") }
        until { saved() }
        if (!saved()) fail("$name: nothing says the file was saved")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("your-data", name))
        if (DataExport.FORMAT !in written.toString()) fail("$name: the file picked holds no export")
        ScreenShots.assertShows(compose, name, YourDataPageRules.AGAIN)
        ScreenShots.assertNoBrokenWords(compose, name)
        assertYourDataPage(name, gold = 0)
        assertSavedLineGap(name)
    }

    /** Week 9 A10 (g16 10): the saved line sits 16 dp above Export again, the card's rhythm, not crowding it. */
    private fun assertSavedLineGap(name: String) {
        val saved = compose.onNodeWithTag(os.meka.android.export.EXPORT_SAVED_TAG, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val button = compose.onNodeWithTag(os.meka.android.export.EXPORT_BUTTON_TAG, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val gapDp = with(compose.density) { (button.top - saved.bottom).toDp().value }
        if (gapDp < 16f - 2f) fail("$name: the saved line sits only ${gapDp.toInt()} dp over Export again")
        if (gapDp > 16f + 2f) fail("$name: a ${gapDp.toInt()} dp band sits between the saved line and Export again")
    }

    /** The ⓘ by hand: the whole of the help unfolds under the title, shot open, and folds away again. */
    private fun yourDataHelpByHand(name: String) {
        val info = compose.onAllNodes(hasContentDescription(LifePageRules.INFO_LABEL) and hasClickAction(), useUnmergedTree = true)
        if (info.fetchSemanticsNodes().size != 1) fail("$name: no ⓘ by Your data's title")
        val words = YourDataPageRules.info(DataExport.PHONE, DatabaseProtectionRules.PHONE_LINE)
        fun open() = compose.onAllNodes(ScreenShots.plainText(words), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        info[0].performSemanticsAction(SemanticsActions.OnClick)
        until { open() }
        if (!open()) fail("$name: the ⓘ doesn't unfold the help")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("your-data", name))
        ScreenShots.assertNoBrokenWords(compose, name)
        info[0].performSemanticsAction(SemanticsActions.OnClick)
        until { !open() }
        if (open()) fail("$name: the ⓘ's help stayed open")
    }

    /**
     * Walk-through 2026-12-06 A15 (g12b 5): the Vault in the shared page shape: Close, the title's ⓘ and the one gold
     * + Add in its header, no "+ Add a document" row; no line under the title and no help on the page ("encrypted" said
     * nowhere on it), every word of that in the ⓘ, which a tap opens and closes.
     */
    private fun assertPageShape(name: String, blank: Boolean) {
        ScreenShots.assertShows(compose, name, VaultPage.CLOSE)
        // A blank Vault's one add is its card's Add a document (walk-through 2026-12-27 A10): + Add steps back.
        val golds = compose.onAllNodes(hasTestTag(os.meka.android.ask.LIFE_ADD_GOLD_TAG), useUnmergedTree = true).fetchSemanticsNodes().size
        if (!blank && golds != 1) fail("$name: no gold + Add in the Vault's header")
        if (blank && golds != 0) fail("$name: + Add drawn beside the blank card's ${VaultPage.ADD_FIRST}, two adds")
        val shown = ScreenShots.texts(compose)
        val gone = listOf(DocumentRules.ADD_ROW, DocumentRules.ADD_ANOTHER_ROW, DocumentRules.VAULT_LINE, DocumentRules.NOTE,
            DataExport.intro(DataExport.PHONE), VaultPage.EXPORT_FILE, DatabaseProtectionRules.PHONE_LINE)
        gone.firstOrNull { g -> shown.any { DateGlue.plain(g) in DateGlue.plain(it) } }?.let { fail("$name: \"$it\" still on the page") }
        if (shown.any { "encrypted" in it }) fail("$name: the page says \"encrypted\" outside its ⓘ")
        val info = compose.onAllNodes(hasContentDescription(LifePageRules.INFO_LABEL) and hasClickAction(), useUnmergedTree = true)
        if (info.fetchSemanticsNodes().size != 1) fail("$name: no ⓘ by the Vault's title")
        info[0].performSemanticsAction(SemanticsActions.OnClick)
        until { false }
        val words = VaultPage.info(DataExport.PHONE, DatabaseProtectionRules.PHONE_LINE)
        if (compose.onAllNodes(ScreenShots.plainText(words), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) fail("$name: the ⓘ doesn't unfold the Vault's help")
        info[0].performSemanticsAction(SemanticsActions.OnClick)
        until { false }
        if (compose.onAllNodes(ScreenShots.plainText(words), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) fail("$name: the ⓘ's help stayed open")
    }

    /**
     * Walk-through 2026-12-06 A15 (g12b 3): the Vault drew a gold "+ Add another document" beside a filled gold Export
     * everything, a gold Add a copy and a lit status. Export everything (always there), a lit status and an opened
     * document's copy actions are marked, and none is gold; the add row's label is the one gold.
     */
    private fun assertGoldOnlyOnAdd(name: String, atLeast: Int) {
        compose.waitForIdle()
        val gold = compose.onAllNodes(SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, true), useUnmergedTree = true)
            .fetchSemanticsNodes().size
        if (gold != 0) fail("$name: $gold gold things beside + Add a document")
        val marked = compose.onAllNodes(SemanticsMatcher.keyIsDefined(os.meka.android.ask.LitGoldKey), useUnmergedTree = true)
            .fetchSemanticsNodes().size
        if (marked < atLeast) fail("$name: only $marked things checked for gold (Export everything, a lit status, a copy action)")
    }

    /**
     * Walk-through 2026-12-27 A10 (g25 2): the blank Vault is one raised card, its line and its one button, never
     * "No documents yet." loose under DOCUMENTS with nothing to tap in the body.
     */
    private fun assertBlankCard(name: String) {
        if (compose.onAllNodes(hasTestTag(os.meka.android.ask.LIFE_EMPTY_TAG), useUnmergedTree = true).fetchSemanticsNodes().size != 1) {
            fail("$name: the blank Vault's line isn't in its one raised card")
        }
        ScreenShots.assertShows(compose, name, VaultPage.ADD_FIRST)
        val drawn = ScreenShots.texts(compose).map { DateGlue.plain(it) }
        if ("DOCUMENTS" in drawn) fail("$name: DOCUMENTS over the blank Vault's card")
        if (drawn.count { DocumentRules.EMPTY_LINE in it } != 1) fail("$name: \"${DocumentRules.EMPTY_LINE}\" said more than once")
        if (compose.onAllNodes(hasText(VaultPage.ADD_FIRST) and hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes().size != 1) {
            fail("$name: ${VaultPage.ADD_FIRST} isn't one button")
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
        repeat(30) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
    }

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
     * Works by hand (quality gate (3)): "+ Add a document" opens its sheet; a line Navilife can't read keeps the sheet
     * open saying why; a document typed and Done on the keyboard adds its row and closes the sheet; a tap on the row opens
     * Add a copy and Remove (each a 48 dp touch); Remove takes it off.
     */
    private fun vaultByHand(core: MekaCore) {
        val name = "vault-by-hand"
        assertTouchTargets(name)
        if (sheetOpen()) fail("$name: the add sheet is open before + Add a document is tapped")
        // A date it can't read: the sheet stays open and says why under the line (A11), in it; nothing is added.
        openSheetAndType(name, "Passport 31 Feb 2029")
        addNode()[0].performSemanticsAction(SemanticsActions.OnClick)
        until { false }
        if (!sheetOpen()) fail("$name: a date Navilife couldn't read closed the sheet")
        if (compose.onAllNodes(hasText(LoneWordGlue.kept(DocumentRules.BAD_DATE)), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) {
            fail("$name: the sheet doesn't say \"${DocumentRules.BAD_DATE}\"")
        }
        if (core.documentsView.value.rows.size != 1) fail("$name: a refused line changed the documents")
        compose.onNodeWithTag(GOAL_ADD_SHEET_TAG, useUnmergedTree = true).captureRoboImage(ScreenShots.path(Place.VAULT.area, "cover-dark-add-refused"))
        // A line it reads, and Done on the keyboard: the document is kept and the sheet goes.
        compose.onAllNodes(sheetBox(), useUnmergedTree = true)[0].performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString("Railcard 05/2027")) }
        until { false }
        compose.onAllNodes(sheetBox(), useUnmergedTree = true)[0].performImeAction()
        until { core.documentsView.value.rows.any { "Railcard" in it.title } }
        until { !sheetOpen() }
        if (sheetOpen()) fail("$name: the sheet stayed open once the Railcard was kept")
        val row = core.documentsView.value.rows.firstOrNull { "Railcard" in it.title } ?: fail("$name: Done on the field added no Railcard")
        // CI 2026-11-15 (run 43684548487): the core held the Railcard a frame before the list drew it; wait for the row too.
        until { compose.onAllNodes(hasContentDescription(row.spoken) and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
        ScreenShots.assertShows(compose, name, row.title)
        assertKeptLineInItsCard(name, row.id, row.title)
        // Walk-through 2026-12-01 A11 (g6e 1): the export under the list counts the Railcard too ("2 items"), not the
        // "1 item" it read when the page opened.
        val after = runBlocking { core.exportSummary() }
        if (after.total != 2) fail("$name: the export holds ${after.total} items with two documents kept")
        // Walk-through 2026-12-20 A9 (g22 9): with only documents kept, the page's own line counts both ("2 documents · …")
        // and the export's card no longer says "2 documents" again under it.
        if (YourDataPageRules.showsCount(onVault = true, summary = after)) fail("$name: the Vault's export counts its documents again")
        val twoLine = LoneWordGlue.kept(core.documentsView.value.pageLine)
        if (!core.documentsView.value.pageLine.startsWith("2 documents")) fail("$name: the Vault's line reads \"${core.documentsView.value.pageLine}\" with two kept")
        until { ScreenShots.texts(compose).any { os.meka.core.domain.DotBreak.plain(it) == DateGlue.plain(twoLine) } }
        ScreenShots.assertShows(compose, name, twoLine)
        // Week 10, A7 (g25 1): the line wraps only at its dot, never "… next to run out: / Railcard, May 2027".
        ScreenShots.assertNoDotEndingALine(compose, name, listOf(core.documentsView.value.pageLine))
        assertCountLineAtItsDot(name, core.documentsView.value.pageLine)
        if (ScreenShots.texts(compose).count { DateGlue.plain(it) == after.totalLine } > 1) fail("$name: \"${after.totalLine}\" said twice on the Vault")
        val rowNode = compose.onAllNodes(hasContentDescription(row.spoken) and hasClickAction())
        if (rowNode.fetchSemanticsNodes().isEmpty()) fail("$name: the Railcard row doesn't answer a tap")
        rowNode[0].performSemanticsAction(SemanticsActions.OnClick)
        val remove = hasContentDescription("Remove ${row.title}") and hasClickAction()
        until { compose.onAllNodes(remove).fetchSemanticsNodes().isNotEmpty() }
        if (compose.onAllNodes(remove).fetchSemanticsNodes().isEmpty()) fail("$name: opening the row showed no Remove")
        assertTouchTargets(name)
        // Walk-through 2026-12-06 A15: the opened row's Add a copy is the strong ink, not a second gold.
        assertGoldOnlyOnAdd(name, atLeast = 2)
        // Week 5 A11: the by-hand shot shows what the hand did (the Railcard added and opened on Add a copy and Remove),
        // not the one-document state again.
        ScreenShots.reshootAfterHand(compose, Place.VAULT.area, "cover-dark-by-hand")
        // Week 8, A15: the opened row's actions are pills, never bare small words.
        ScreenShots.assertPills(compose, name, listOf(os.meka.core.domain.VaultFileRules.ADD, "Remove"))
        compose.onAllNodes(remove)[0].performSemanticsAction(SemanticsActions.OnClick)
        until { core.documentsView.value.rows.none { it.id == row.id } }
        if (core.documentsView.value.rows.any { it.id == row.id }) fail("$name: Remove left the Railcard")
    }

    /**
     * Week 10, A7 (g25 1): the page's count line ("2 documents · next to run out: Railcard, May 2027") is one line, or
     * breaks at its dot with "2 documents" alone on the first line; never a break inside "next to run out: …".
     */
    private fun assertCountLineAtItsDot(name: String, line: String) {
        val plain = DateGlue.plain(line)
        if (" · " !in plain) return
        val node = compose.onAllNodes(SemanticsMatcher("count line") { n ->
            n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { os.meka.core.domain.DotBreak.plain(it.text) == plain }
        }, useUnmergedTree = true).fetchSemanticsNodes().firstOrNull() ?: fail("$name: the count line \"$plain\" isn't drawn")
        val layout = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layout)
        val r = layout.single()
        if (r.lineCount == 1) return
        val text = node.config[SemanticsProperties.Text].joinToString("") { it.text }
        val first = DateGlue.plain(text.substring(r.getLineStart(0), r.getLineEnd(0))).trim()
        val lead = plain.substringBefore(" · ")
        if (first != lead) fail("$name: the count line's first line reads \"$first\", not \"$lead\" alone")
    }

    /**
     * Walk-through 2026-12-20 A11 (g22 8): the by-hand shot had "Added Railcard · …" loose between the page's line and
     * the rows. It is the kept document's card's own last line: inside that card's bounds, under its title, and no
     * other card says it.
     */
    private fun assertKeptLineInItsCard(name: String, id: String, title: String) {
        // Walk-through 2026-12-27 A11 (g25 4): the card already says its title and "Expires …", so the kept line is
        // "Added · Navilife reminds you from …", never the title or the expiry again.
        val said = "Added · Navilife reminds you from "
        val kept = compose.onAllNodes(SemanticsMatcher("kept line") { n ->
            n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { DateGlue.plain(os.meka.core.domain.DotBreak.plain(it.text)).startsWith(said) }
        }, useUnmergedTree = true).fetchSemanticsNodes()
        if (kept.size != 1) fail("$name: \"$said…\" shows ${kept.size} times, not once")
        val keptText = kept[0].config[SemanticsProperties.Text].joinToString("") { it.text }
        if (title in keptText || "xpires" in keptText) fail("$name: the kept line \"$keptText\" says the title or expiry again")
        val card = compose.onAllNodes(hasTestTag("${os.meka.android.export.VAULT_DOC_CARD_TAG}-$id"), useUnmergedTree = true)
            .fetchSemanticsNodes().singleOrNull() ?: fail("$name: no card for $title")
        val line = kept[0].boundsInRoot
        val box = card.boundsInRoot
        if (line.top < box.top || line.bottom > box.bottom + 0.5f || line.left < box.left || line.right > box.right + 0.5f) {
            fail("$name: \"$said…\" sits outside its card (line $line, card $box)")
        }
        val titleTop = compose.onAllNodes(hasText(title), useUnmergedTree = true).fetchSemanticsNodes()
            .map { it.boundsInRoot }.firstOrNull { it.top >= box.top && it.bottom <= box.bottom + 0.5f }?.top
            ?: fail("$name: $title's card draws no title")
        if (line.top <= titleTop) fail("$name: \"$said…\" sits above its card's title")
        val expires = compose.onAllNodes(hasText("xpires", substring = true), useUnmergedTree = true).fetchSemanticsNodes()
            .count { it.boundsInRoot.top >= box.top && it.boundsInRoot.bottom <= box.bottom + 0.5f }
        if (expires > 1) fail("$name: $title's card says its expiry $expires times")
    }

    private fun sheetOpen() = compose.onAllNodes(hasTestTag(GOAL_ADD_SHEET_TAG), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun sheetBox() = hasContentDescription(DocumentRules.ADD_SPOKEN) and SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText)

    /** Boxes with text to edit (none on the page, A17). */
    private fun editableBoxes() = compose.onAllNodes(
        SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText), useUnmergedTree = true,
    ).fetchSemanticsNodes()

    private fun addNode() = compose.onAllNodes(hasContentDescription("${DocumentRules.ADD}, ${DocumentRules.addSheet("").title}"), useUnmergedTree = true)

    private fun addLit() = addNode().fetchSemanticsNodes().firstOrNull()?.config?.contains(SemanticsProperties.Disabled) == false

    /** Opens the sheet from "+ Add a document" and types [line] into it; Add is dark until then. */
    private fun openSheetAndType(name: String, line: String) {
        compose.onNodeWithTag(os.meka.android.ask.LIFE_ADD_GOLD_TAG, useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        until { false }
        if (!sheetOpen()) fail("$name: + Add a document opened no sheet")
        if (addLit()) fail("$name: Add is lit with nothing typed")
        val box = compose.onAllNodes(sheetBox(), useUnmergedTree = true)
        if (box.fetchSemanticsNodes().isEmpty()) fail("$name: the sheet has no line to type")
        box[0].performSemanticsAction(SemanticsActions.SetText) { it(AnnotatedString(line)) }
        until { false }
        if (!addLit()) fail("$name: Add stayed dark with a line typed")
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun vaultCoverEmpty() { shoot(Place.VAULT, "cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun vaultCoverOne() { shoot(Place.VAULT, "cover-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun vaultCoverMany() { shoot(Place.VAULT, "cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun vaultCoverManyLight() { shoot(Place.VAULT, "cover-light-many", Fill.MANY, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun vaultByHand() { vaultByHand(shoot(Place.VAULT, "cover-dark-by-hand", Fill.ONE)) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun vaultInnerEmpty() { shoot(Place.VAULT, "inner-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun vaultInnerMany() { shoot(Place.VAULT, "inner-dark-many", Fill.MANY) }

    @Test @Config(qualifiers = ScreenShots.COVER) fun yourDataCoverEmpty() { shoot(Place.YOUR_DATA, "cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun yourDataCoverMany() { shoot(Place.YOUR_DATA, "cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun yourDataCoverManyLight() { shoot(Place.YOUR_DATA, "cover-light-many", Fill.MANY, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun yourDataByHand() {
        shoot(Place.YOUR_DATA, "cover-dark-one", Fill.ONE)
        yourDataHelpByHand("cover-dark-help")
        exportByHand("cover-dark-saved")
    }
    @Test @Config(qualifiers = ScreenShots.INNER) fun yourDataInnerMany() { shoot(Place.YOUR_DATA, "inner-dark-many", Fill.MANY) }
}
