package os.meka.android.screens

import androidx.compose.ui.test.assertIsEnabled
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import os.meka.android.ask.FamilyPane
import os.meka.android.ask.FAMILY_TURN_OFF_TAG
import os.meka.android.ask.FAMILY_CONNECT_TAG
import os.meka.core.domain.DeviceJoinRules
import os.meka.android.ask.LIFE_ADD_GOLD_TAG
import os.meka.android.ask.LIFE_ADD_QUIET_TAG
import os.meka.android.ask.LIFE_TILE_TAG
import os.meka.android.ask.familyCardTag
import os.meka.android.ask.LIFE_CARD_FOOT_TAG
import os.meka.core.domain.FamilyPageRules
import os.meka.core.domain.LifePageRules
import os.meka.android.notify.NOTIFY_CHOICE_SHEET_TAG
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.hasAnyDescendant
import os.meka.android.ask.LitGoldKey
import os.meka.android.ask.RECOVERY_CARD_TAG
import os.meka.android.ask.RECOVERY_FIELDS_CARD_TAG
import os.meka.android.ask.RecoveryKeyPane
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.core.domain.AboutField
import os.meka.core.domain.FamilyRules
import os.meka.core.domain.Household
import os.meka.core.domain.HouseholdNames
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.RecoveryKeyPageRules
import os.meka.core.domain.RecoveryKeyRules
import os.meka.core.domain.SchoolLeadChoiceRules
import os.meka.core.domain.SchoolLeadRules
import os.meka.core.facade.FamilyApi
import os.meka.core.facade.MekaCore
import os.meka.core.facade.RecoveryApi
import os.meka.core.sync.InMemoryReplicaStore
import os.meka.core.sync.InMemoryServerOpStore
import os.meka.core.sync.PullRequest
import os.meka.core.sync.PushRequest
import os.meka.core.sync.SyncService
import os.meka.core.sync.SyncTransport
import os.meka.core.wire.FamilyCodec
import os.meka.core.wire.RecoveryCodec
import kotlin.random.Random
import kotlin.test.fail

/**
 * The quality gate, slice 39 (build plan: "Family's and Recovery's shots"): Ask → More → Family (not connected, no
 * partner named, a partner with a link waiting, and a full set: the partner joined and seen today, a second link
 * waiting, one turned off) and Ask → Settings → Recovery key (not connected, not made yet, made on the Fold, and used
 * to connect a Mac), each on the Fold's cover and inner screens, Dark (and the full ones in Light). Saved under
 * `family/` and `recovery/` and read for nonsense, cut lines, broken words, split dates, times and numbers, a word left
 * alone and a line starting with a dot. By hand: Make a link for the partner shows "Link made"; Turn off turns a link
 * off; Make a recovery key shows the 24 words in six rows of four (each word on one line), "I've written them down"
 * asks for three of them, and typing them saves the key (only its verifier reaches the server). Both talk to a
 * stand-in server held in the test. Invented data only (rule 13); the key's words come from a seeded test random.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class FamilyRecoveryScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London
    private val hour = 3_600_000L
    private val day = 24 * hour

    private companion object {
        const val SETTLE_MS = 3_000L
        /** Words only Recovery key's ⓘ says ([RecoveryKeyPageRules.INFO]). */
        const val HELP_WORDS = "away from both"
    }

    private enum class Fill { EMPTY, ONE, MANY }

    @After
    fun noHousehold() { Household.set(HouseholdNames.EMPTY) }

    /** Navilife's server, as far as these two screens ask it: sync, the family links and the recovery key. */
    private inner class Server : SyncTransport, FamilyApi, RecoveryApi {
        val service = SyncService(InMemoryServerOpStore())
        val invites = mutableListOf<FamilyCodec.Invite>()
        var status = RecoveryCodec.Status(RecoveryCodec.NONE)
        var verifier: String? = null
        override suspend fun push(request: PushRequest) = service.push(request)
        override suspend fun pull(request: PullRequest) = service.pull(request)
        override suspend fun familyInvites(): List<FamilyCodec.Invite> = invites.toList()
        override suspend fun createFamilyInvite(name: String): Pair<FamilyCodec.Made, String> {
            val id = "fam" + (invites.size + 1).toString().padStart(20, '0')
            invites.add(0, FamilyCodec.Invite(id, name.lowercase(), "waiting", now))
            return FamilyCodec.Made(id, name.lowercase(), "/family#" + "a".repeat(64)) to "https://navilife.example/family#" + "a".repeat(64)
        }
        override suspend fun revokeFamilyInvite(id: String): Boolean {
            val i = invites.indexOfFirst { it.id == id }
            if (i < 0) return false
            invites[i] = invites[i].copy(state = "revoked")
            return true
        }
        override suspend fun recoveryStatus() = status
        override suspend fun setRecoveryKey(verifier: String): RecoveryCodec.Status {
            this.verifier = verifier
            status = RecoveryCodec.Status(RecoveryCodec.READY, now, "Fold")
            return status
        }
    }

    private fun core(server: Server?): MekaCore = MekaCore(
        householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = server,
        secureRandom = Random(39), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
    )

    private fun setUp(theme: ThemeChoice, server: Server?, partner: String? = null): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        val core = core(server)
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            partner?.let { check(!core.setAboutYou(AboutField.PARTNER_NAME, it).refused) }
            core.tick()
        }
        return core
    }

    private fun show(content: @androidx.compose.runtime.Composable () -> Unit) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) { content() }
            }
        }
    }

    /** Runs the main looper and the frames by turns (a screen's own read and a tap reach the recomposer through it). */
    private fun turns(ms: Long = SETTLE_MS) {
        repeat((ms / 100).toInt()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
    }

    private fun until(what: String, done: () -> Boolean) {
        var n = 0
        while (!done() && n++ < 60) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
        }
        if (!done()) fail(what)
        turns(1_000)
    }

    /** Waits (real time too: the core finishes on its own thread before the screen's state changes) until [text] is drawn. */
    private fun untilShows(name: String, text: String) {
        fun drawn() = compose.onAllNodes(hasText(text, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        var n = 0
        while (!drawn() && n++ < 80) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
        }
        turns(1_000)
        ScreenShots.assertShows(compose, name, text)
    }

    private fun settle(area: String, name: String) {
        turns()
        compose.waitForIdle()
        // Shot first, so a failing screen is still in the `fold-screens` artifact to look at.
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path(area, name))
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertDatesWhole(compose, name)
        ScreenShots.assertClocksWhole(compose, name)
        ScreenShots.assertNumbersWhole(compose, name)
        // Walk-through 2026-12-01 A21: every pill, row, link and glyph on Family and Recovery key takes a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
    }

    // ---- Family ----

    private fun family(name: String, fill: Fill, connected: Boolean = true, theme: ThemeChoice = ThemeChoice.DARK): MekaCore {
        val server = if (connected) Server() else null
        val partner = if (fill == Fill.EMPTY) null else "Morgan"
        when (fill) {
            Fill.EMPTY -> Unit
            Fill.ONE -> server?.invites?.add(FamilyCodec.Invite("fam00000000000000000001", "morgan", "waiting", now - 2 * hour))
            Fill.MANY -> server?.invites?.addAll(listOf(
                FamilyCodec.Invite("fam00000000000000000003", "riley", "waiting", now - day),
                FamilyCodec.Invite("fam00000000000000000002", "morgan", "joined", now - 11 * day, now - 11 * day + hour, now - hour),
                FamilyCodec.Invite("fam00000000000000000001", "mary jane", "revoked", now - 20 * day, now - 20 * day + hour, now - 15 * day),
            ))
        }
        val core = setUp(theme, server, partner)
        runBlocking { core.refreshFamily() }
        show { FamilyPane(core, onClose = {}) }
        settle("family", name)
        ScreenShots.assertCloseInInk(compose, name)
        val v = core.familyView.value ?: fail("$name: Family never read the server")
        ScreenShots.assertShows(compose, name, "Family")
        ScreenShots.assertEachOneLine(compose, name, v.rows.map { it.title })
        val lines = v.rows.map { it.line } + listOfNotNull(v.problem)
        ScreenShots.assertNoLoneWords(compose, name, lines)
        ScreenShots.assertNoDotStartingALine(compose, name, lines)
        ScreenShots.assertReadable(compose, name, v.rows.map { it.title }, mustShow = false)
        pageShape(name, v)
        // Walk-through 2026-12-06 A11: + Add is the gold pill only while its sheet can make a link; otherwise outlined.
        val wantGold = !FamilyPageRules.quietAdd(v)
        ScreenShots.assertInfoInInk(compose, name)
        fun tagged(tag: String) = compose.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        if (FamilyPageRules.showsAdd(v) && (tagged(LIFE_ADD_GOLD_TAG) != wantGold || tagged(LIFE_ADD_QUIET_TAG) == wantGold)) {
            fail("$name: + Add drawn ${if (wantGold) "outlined" else "gold"} while it ${if (wantGold) "can" else "can't"} make a link")
        }
        when {
            !connected -> {
                if (v.problem != FamilyRules.NOT_CONNECTED) fail("$name: not connected, but the problem says \"${v.problem}\"")
                if (wantGold) fail("$name: not connected, but + Add can make a link")
                // Found and fixing, week 9, A11 (g16 3): the problem is the Shared with card's own last line, never loose.
                val inCard = compose.onAllNodes(
                    hasTestTag(LIFE_CARD_FOOT_TAG) and hasAnyAncestor(hasTestTag(familyCardTag(FamilyPageRules.LINKS_KEY))),
                    useUnmergedTree = true,
                ).fetchSemanticsNodes()
                val foot = LoneWordGlue.kept(FamilyPageRules.NOT_CONNECTED_FOOT)
                if (inCard.none { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == foot } }) {
                    fail("$name: not connected, but the line saying so isn't inside Shared with")
                }
                val anywhere = compose.onAllNodes(hasText(foot), useUnmergedTree = true).fetchSemanticsNodes()
                if (anywhere.size != inCard.size) fail("$name: \"${FamilyPageRules.NOT_CONNECTED_FOOT}\" also sits outside Shared with")
                // Week 10 A3 (g18 4): one way on, "Connect this device", which can be pressed.
                compose.onNode(hasTestTag(FAMILY_CONNECT_TAG) and hasClickAction(), useUnmergedTree = true).assertIsEnabled()
                ScreenShots.assertShows(compose, name, DeviceJoinRules.CONNECT_DEVICE)
                ScreenShots.assertShows(compose, name, FamilyPageRules.NOT_SHARED)
                if (compose.onAllNodes(hasText("+ Add makes", substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
                    fail("$name: not connected, but Shared with still says + Add makes a link")
                }
            }
            fill == Fill.EMPTY -> {
                if (v.summary != FamilyRules.NO_PARTNER || v.canInvite) fail("$name: no partner named, but $v")
            }
            fill == Fill.ONE -> {
                if (v.rows.size != 1 || v.canInvite) fail("$name: one link waiting, but $v")
                ScreenShots.assertShows(compose, name, LoneWordGlue.kept("Waiting · link made today"))
            }
            fill == Fill.MANY -> {
                if (v.rows.size != 3) fail("$name: ${v.rows.size} rows for three links")
                ScreenShots.assertShows(compose, name, LoneWordGlue.kept("Joined Sat 10 Oct · seen today"))
                ScreenShots.assertShows(compose, name, "Turned off")
                ScreenShots.assertShows(compose, name, "Mary Jane")
            }
        }
        return core
    }

    /**
     * Walk-through 2026-12-01 A18: Family is in the Life page shape: the ⓘ and + Add, its tiles, Shared with and School
     * emails as cards; the sharing note isn't a paragraph on the page, no summary repeats the rows, and no button on the
     * page makes a link or turns one off (+ Add's sheet and each link's sheet do).
     */
    private fun pageShape(name: String, v: os.meka.core.domain.FamilyView) {
        if (compose.onAllNodes(hasContentDescription(LifePageRules.INFO_LABEL)).fetchSemanticsNodes().isEmpty()) fail("$name: no ⓘ")
        // Week 10 A3 (g18 4): + Add only once this device is connected; before, "Connect this device" under Shared with.
        val adds = compose.onAllNodes(hasContentDescription("Add") and hasClickAction()).fetchSemanticsNodes().size
        if (FamilyPageRules.showsAdd(v) && adds == 0) fail("$name: no + Add")
        if (!FamilyPageRules.showsAdd(v) && adds != 0) fail("$name: not connected, but + Add is on the page")
        val tiles = compose.onAllNodes(hasTestTag(LIFE_TILE_TAG), useUnmergedTree = true).fetchSemanticsNodes().size
        // Week 8 A12: only what there is to count, never "None joined / None waiting".
        val want = FamilyPageRules.tiles(v, SchoolLeadRules.view(os.meka.core.domain.SchoolLead(), autoOn = true))
        if (tiles != want.size) fail("$name: $tiles tiles, not ${want.size}")
        if (want.any { it.number == "None" || it.number == "No" }) fail("$name: a tile counts nothing ($want)")
        listOf(FamilyPageRules.LINKS_KEY, FamilyPageRules.SCHOOL_KEY).forEach { k ->
            if (compose.onAllNodes(hasTestTag(familyCardTag(k)), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) fail("$name: no $k card")
        }
        listOf(FamilyRules.SHARED, v.summary, SchoolLeadRules.ON_LINE, "Turn off", "Make a link").forEach { t ->
            if (compose.onAllNodes(hasText(t.take(24), substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
                fail("$name: \"${t.take(40)}\" is on the page")
            }
        }
    }

    /**
     * Works by hand: with Morgan named and no link yet, + Add → "A link for Morgan" shows "Link made for Morgan"; Morgan's
     * row opens its sheet, whose Turn off turns it off.
     */
    private fun familyByHand() {
        val server = Server()
        val core = setUp(ThemeChoice.DARK, server, "Morgan")
        show { FamilyPane(core, onClose = {}) }
        until("Family by hand: the screen never read the server") { core.familyView.value != null }
        compose.onAllNodes(hasContentDescription("Add") and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        turns()
        val make = compose.onAllNodes(hasText("A link for Morgan", substring = true) and hasClickAction())
        if (make.fetchSemanticsNodes().isEmpty()) fail("Family: + Add offers no link for Morgan with Morgan named")
        make[0].performSemanticsAction(SemanticsActions.OnClick)
        until("Family: Make a link made no link (${server.invites})") { server.invites.isNotEmpty() }
        untilShows("family-by-hand", "Link made for Morgan")
        ScreenShots.assertShows(compose, "family-by-hand", LoneWordGlue.kept("Waiting · link made today"))
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("family", "inner-dark-made"))
        val morgan = compose.onAllNodes(hasText("Morgan") and hasClickAction() and hasAnyAncestor(hasTestTag(familyCardTag(FamilyPageRules.LINKS_KEY))))
        if (morgan.fetchSemanticsNodes().isEmpty()) fail("Family: no row for Morgan's new link")
        morgan[0].performSemanticsAction(SemanticsActions.OnClick)
        turns()
        val off = compose.onAllNodes(hasTestTag(FAMILY_TURN_OFF_TAG) and hasClickAction())
        if (off.fetchSemanticsNodes().isEmpty()) fail("Family: the new link's sheet has no Turn off")
        off[0].performSemanticsAction(SemanticsActions.OnClick)
        until("Family: Turn off left the link on (${server.invites})") { server.invites.first().state == "revoked" }
        untilShows("family-by-hand", "Turned off")
    }

    /**
     * Walk-through week 5, A17: School emails' switches are card rows saying what's chosen, no open On/Off pill. Task on
     * the day's row opens its On · Off sheet; Off there turns it off and closes it, and the reminder that rides on it is
     * dimmed with its reason under it.
     */
    private fun schoolLeadByHand() {
        val core = setUp(ThemeChoice.DARK, Server(), "Morgan")
        show { FamilyPane(core, onClose = {}) }
        turns()
        val name = "family-school-lead-by-hand"
        val lead = core.schoolLeadView.value
        fun rowOf(title: String) = compose.onAllNodes(hasText(title) and hasClickAction() and hasAnyAncestor(hasTestTag(familyCardTag(FamilyPageRules.SCHOOL_KEY))))
        lead.rows.forEach { r ->
            if (rowOf(r.title).fetchSemanticsNodes().isEmpty()) fail("$name: no \"${r.title}\" row on the School emails card")
        }
        fun sheetOpen() = compose.onAllNodes(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)).fetchSemanticsNodes().isNotEmpty()
        val row = rowOf("Task on the day")
        if (row.fetchSemanticsNodes().isEmpty()) fail("$name: no Task on the day row")
        row[0].performSemanticsAction(SemanticsActions.OnClick)
        turns()
        if (!sheetOpen()) fail("$name: Task on the day's row didn't open its sheet")
        compose.onAllNodes(hasText(SchoolLeadChoiceRules.OFF_LABEL, substring = false) and hasClickAction() and hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)))[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        until("$name: Off didn't turn Task on the day off") { core.schoolLeadView.value.rows.first { it.key == SchoolLeadRules.DAY_TASK }.on.not() }
        if (sheetOpen()) fail("$name: choosing Off didn't close the sheet")
        val early = core.schoolLeadView.value.rows.first { it.key == SchoolLeadRules.EARLY }
        if (SchoolLeadChoiceRules.reason(early) == null) fail("$name: the reminder can still be chosen with its task off")
        untilShows(name, "Needs")
        // Week 9 A14 (g16 14): a switch's value says it opens its choices ("Off ›"); the reminder riding on it keeps a bare Off.
        untilShows(name, "Off ›")
        rowOf(early.title)[0].performSemanticsAction(SemanticsActions.OnClick)
        turns()
        if (sheetOpen()) fail("$name: the reminder whose task is off still opens a sheet")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("family", "inner-dark-school-lead-off"))
        // Week 9 A15 (g16 4): Morgan named with no link, + Add is the filled gold and the page's only gold; the ⓘ is quiet.
        if (compose.onAllNodes(hasTestTag(LIFE_ADD_GOLD_TAG), useUnmergedTree = true).fetchSemanticsNodes().size != 1) fail("$name: + Add isn't the gold")
        ScreenShots.assertInfoInInk(compose, name)
    }

    // ---- Recovery key ----

    private fun recovery(name: String, fill: Fill, connected: Boolean = true, theme: ThemeChoice = ThemeChoice.DARK): MekaCore {
        val server = if (connected) Server() else null
        when (fill) {
            Fill.EMPTY -> Unit
            Fill.ONE -> server?.status = RecoveryCodec.Status(RecoveryCodec.READY, now - 11 * day, "Fold")
            Fill.MANY -> server?.status = RecoveryCodec.Status(RecoveryCodec.USED, now - 40 * day, "Fold", now - 2 * day, "Mac")
        }
        val core = setUp(theme, server)
        runBlocking { core.refreshRecoveryKey() }
        show { RecoveryKeyPane(core, onClose = {}) }
        settle("recovery", name)
        val v = core.recoveryKeyView.value ?: fail("$name: Recovery key never read the server")
        ScreenShots.assertShows(compose, name, "Recovery key")
        ScreenShots.assertShows(compose, name, LoneWordGlue.kept(v.line))
        ScreenShots.assertEachOneLine(compose, name, listOf(v.action))
        val lines = listOfNotNull(v.line, v.pageProblem)
        ScreenShots.assertNoLoneWords(compose, name, lines)
        // The replace warning comes with the new words, not on the page (walk-through week 8 A6, g10 3).
        v.warning?.let { if (ScreenShots.anyOnScreen(compose, listOf(it))) fail("$name: the replace warning sits on the page") }
        ScreenShots.assertNoDotStartingALine(compose, name, lines)
        // Week 8, A15: no help open on the page; the status, its button and a problem are one card; one gold thing at most.
        listOf(HELP_WORDS, "photograph").forEach { if (helpShown(it)) fail("$name: \"$it\" is open on the page; it belongs behind the ⓘ") }
        ScreenShots.assertInCard(compose, name, RECOVERY_CARD_TAG, listOf(LoneWordGlue.kept(v.line), v.action) + listOfNotNull(v.pageProblem?.let(LoneWordGlue::kept)))
        assertRecoveryGold(name, v.action.takeIf { !connected || fill != Fill.ONE })
        when {
            !connected -> {
                if (v.problem != RecoveryKeyRules.NOT_CONNECTED) fail("$name: not connected, but the problem says \"${v.problem}\"")
                // One reason, not two, and Make can't be pressed (walk-through week 8 A6, g10 2).
                if (v.line != RecoveryKeyRules.NOT_CONNECTED_LINE) fail("$name: not connected, but the row says \"${v.line}\"")
                if (ScreenShots.anyOnScreen(compose, listOf(RecoveryKeyRules.NOT_CONNECTED))) fail("$name: not connected is said twice")
                if (v.canMake) fail("$name: not connected, yet Make can be pressed")
                // Week 10 A3 (g20 1): not a dead end: the card's button is "Connect this device", and it can be pressed.
                if (v.action != DeviceJoinRules.CONNECT_DEVICE) fail("$name: not connected, but the button says \"${v.action}\"")
                compose.onNode(androidx.compose.ui.test.hasText(v.action) and androidx.compose.ui.test.hasClickAction()).assertIsEnabled()
            }
            fill == Fill.EMPTY -> if (!v.line.startsWith("Not made yet")) fail("$name: no key, but \"${v.line}\"")
            fill == Fill.ONE -> {
                if (v.line != "Made Sat 10 Oct on the Fold · gets you back in if you lose both devices") fail("$name: a key made on the Fold reads \"${v.line}\"")
                if (v.warning == null) fail("$name: a key exists, but no warning that a new one replaces it")
            }
            fill == Fill.MANY -> {
                if (v.line != "Used Mon 19 Oct to connect the Mac · it no longer works, so make a new one") fail("$name: a used key reads \"${v.line}\"")
                // Week 10 A7 slice 12 (g20 11): wraps at its dot, never "…to connect / the Mac".
                ScreenShots.assertWholeOnALine(compose, name, listOf("Used Mon 19 Oct to connect the Mac"))
            }
        }
        return core
    }

    private fun helpShown(words: String) =
        compose.onAllNodes(ScreenShots.plainText(words, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /** Week 8, A15 (core RecoveryKeyPageRules): [gold] is the one gold thing on Recovery key (null: nothing is); Close is in ink. */
    private fun assertRecoveryGold(name: String, gold: String?) {
        fun marked(on: Boolean, m: SemanticsMatcher? = null): Int {
            val lit = SemanticsMatcher.expectValue(LitGoldKey, on)
            return compose.onAllNodes(if (m == null) lit else lit and m, useUnmergedTree = true).fetchSemanticsNodes().size
        }
        val want = if (gold == null) 0 else 1
        if (marked(true) != want) fail("$name: ${marked(true)} gold things on Recovery key, not $want")
        if (gold != null && marked(true, hasAnyDescendant(hasText(gold))) != 1) fail("$name: the gold thing isn't \"$gold\"")
        if (marked(false, hasText("Close")) != 1) fail("$name: Close isn't in ink")
    }

    /** Works by hand (week 8, A15): the ⓘ opens the help and folds it away. */
    private fun recoveryHelpByHand() {
        val name = "cover-dark-help"
        recovery(name, Fill.EMPTY)
        fun tapInfo() {
            compose.onAllNodes(hasContentDescription(LifePageRules.INFO_LABEL) and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
            turns()
        }
        tapInfo()
        if (!helpShown(RecoveryKeyPageRules.INFO)) fail("$name: the ⓘ didn't open the help")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("recovery", name))
        ScreenShots.assertNoBrokenWords(compose, name)
        tapInfo()
        if (helpShown(HELP_WORDS)) fail("$name: the ⓘ left the help open")
    }

    /** Works by hand: words that don't match say so over Save, nothing is sent, and the words can be shown again. */
    private fun recoveryMismatchByHand() {
        val name = "cover-dark-mismatch"
        val server = Server()
        val core = setUp(ThemeChoice.DARK, server)
        show { RecoveryKeyPane(core, onClose = {}) }
        until("$name: the screen never read the server") { core.recoveryKeyView.value != null }
        tapPill("Make a recovery key")
        tapPill(RecoveryKeyRules.WRITE_DOWN)
        texts(Regex("^Word \\d{1,2}$")).forEach { label ->
            compose.onAllNodes(hasContentDescription(label) and hasSetTextAction())[0].performTextInput("zzzz")
            turns(500)
        }
        tapPill("Save")
        untilShows(name, LoneWordGlue.kept(RecoveryKeyRules.NOT_MATCHING))
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("recovery", name))
        // Week 9, A11 (g18 18): the word fields and why they don't match are one card.
        ScreenShots.assertInCard(compose, name, RECOVERY_FIELDS_CARD_TAG,
            RecoveryKeyPageRules.fieldCardLines(texts(Regex("^Word \\d{1,2}$")), LoneWordGlue.kept(RecoveryKeyRules.NOT_MATCHING)))
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        if (server.verifier != null) fail("$name: a key was saved from words that don't match")
        assertRecoveryGold(name, "Save")
        tapPill(RecoveryKeyPageRules.BACK_TO_WORDS)
        ScreenShots.assertShows(compose, name, "Your 24 words")
        assertRecoveryGold(name, RecoveryKeyRules.WRITE_DOWN)
    }

    private fun tapPill(label: String) {
        compose.onAllNodes(hasText(label) and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        turns()
    }

    /** Every drawn text that matches [pattern] whole. */
    private fun texts(pattern: Regex): List<String> =
        compose.onAllNodes(SemanticsMatcher("text matches $pattern") { n ->
            n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }?.let { t -> pattern.matches(t) } == true
        }, useUnmergedTree = true).fetchSemanticsNodes()
            .mapNotNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text } }

    /**
     * Works by hand: Make a recovery key shows the 24 words (six rows of four, each word whole on one line);
     * "I've written them down" asks for three; typing them and Save sends the verifier and says it's saved.
     */
    private fun recoveryByHand(area: String) {
        val server = Server()
        val core = setUp(ThemeChoice.DARK, server)
        show { RecoveryKeyPane(core, onClose = {}) }
        until("$area: the screen never read the server") { core.recoveryKeyView.value != null }
        compose.onAllNodes(hasText("Make a recovery key") and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        turns()
        ScreenShots.assertShows(compose, area, "Your 24 words")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("recovery", "$area-words"))
        ScreenShots.assertSensible(compose, area)
        ScreenShots.assertNoBrokenWords(compose, area)
        // Each numbered word ("1 abandon") reads on one line in its quarter of the row.
        val shown = texts(Regex("^\\d{1,2} [a-z]+$"))
        if (shown.size != 24) fail("$area: ${shown.size} numbered words on screen, not 24")
        ScreenShots.assertEachOneLine(compose, area, shown)
        // Week 8, A15: what matters while writing stays open over the words; "I've written them down" is the gold thing.
        if (!helpShown(RecoveryKeyPageRules.WORDS_NOTE)) fail("$area: the words don't say to keep them off the phone")
        assertRecoveryGold(area, RecoveryKeyRules.WRITE_DOWN)
        ScreenShots.assertWholeTargets(compose, area, everyTap = true)
        compose.onAllNodes(hasText(RecoveryKeyRules.WRITE_DOWN) and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        turns()
        ScreenShots.assertShows(compose, area, RecoveryKeyRules.CONFIRM)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("recovery", "$area-confirm"))
        assertRecoveryGold(area, null)
        ScreenShots.assertWholeTargets(compose, area, everyTap = true)
        val asked = shown.associate { it.substringBefore(' ').toInt() to it.substringAfter(' ') }
        val labels = texts(Regex("^Word \\d{1,2}$"))
        if (labels.size != RecoveryKeyRules.CONFIRM_WORDS) fail("$area: asks for ${labels.size} words, not ${RecoveryKeyRules.CONFIRM_WORDS}")
        // Week 9, A11 (g18 18): the three labels and their fields sit in one card, not loose on the page.
        ScreenShots.assertInCard(compose, area, RECOVERY_FIELDS_CARD_TAG, RecoveryKeyPageRules.fieldCardLines(labels, null))
        labels.forEach { label ->
            if (compose.onAllNodes(hasContentDescription(label) and hasSetTextAction() and hasAnyAncestor(hasTestTag(RECOVERY_FIELDS_CARD_TAG)), useUnmergedTree = true)
                    .fetchSemanticsNodes().isEmpty()) fail("$area: the field for $label isn't inside the card")
        }
        labels.forEach { label ->
            val n = label.removePrefix("Word ").toInt()
            compose.onAllNodes(hasContentDescription(label) and hasSetTextAction())[0].performTextInput(asked.getValue(n))
            repeat(5) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                compose.mainClock.advanceTimeBy(100)
            }
        }
        turns(1_000)
        assertRecoveryGold(area, "Save")
        compose.onAllNodes(hasText("Save") and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        until("$area: Save didn't send the key (${core.recoveryKeyView.value})") { server.verifier != null }
        untilShows(area, LoneWordGlue.kept(RecoveryKeyRules.SAVED))
        assertRecoveryGold(area, null)
        if (asked.values.any { server.verifier!!.contains(it) }) fail("$area: a word reached the server")
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun familyCoverOff() { family("cover-dark-not-connected", Fill.ONE, connected = false) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun familyCoverEmpty() { family("cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun familyCoverOne() { family("cover-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun familyCoverMany() { family("cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun familyCoverManyLight() { family("cover-light-many", Fill.MANY, theme = ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun familyInnerMany() { family("inner-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun familyByHandTest() { familyByHand() }
    @Test @Config(qualifiers = ScreenShots.INNER) fun familySchoolLeadByHand() { schoolLeadByHand() }

    @Test @Config(qualifiers = ScreenShots.COVER) fun recoveryCoverOff() { recovery("cover-dark-not-connected", Fill.EMPTY, connected = false) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun recoveryCoverEmpty() { recovery("cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun recoveryCoverOne() { recovery("cover-dark-one", Fill.ONE) }
    // Week 4's walk-through (A12): there's one recovery key at a time, so its third state is a used key, named "used"
    // (it was "many", which read as more keys than "one").
    @Test @Config(qualifiers = ScreenShots.COVER) fun recoveryCoverUsed() { recovery("cover-dark-used", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun recoveryCoverUsedLight() { recovery("cover-light-used", Fill.MANY, theme = ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun recoveryInnerOne() { recovery("inner-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun recoveryByHandCover() { recoveryByHand("cover-dark-by-hand") }
    @Test @Config(qualifiers = ScreenShots.COVER) fun recoveryHelp() { recoveryHelpByHand() }
    @Test @Config(qualifiers = ScreenShots.COVER) fun recoveryMismatch() { recoveryMismatchByHand() }
    @Test @Config(qualifiers = ScreenShots.INNER) fun recoveryByHandInner() { recoveryByHand("inner-dark-by-hand") }
}
