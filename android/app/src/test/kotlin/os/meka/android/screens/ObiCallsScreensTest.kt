package os.meka.android.screens

import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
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
import os.meka.android.ask.LitGoldKey
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.android.notify.NOTIFY_CHOICE_ROW_TAG
import os.meka.android.notify.NOTIFY_CHOICE_SHEET_TAG
import os.meka.android.work.ObiCallsPane
import os.meka.android.work.OBI_CALLS_FOOT_TAG
import os.meka.core.domain.CallsChip
import os.meka.core.domain.CallsChoiceRules
import os.meka.core.domain.CallsSettingsRules
import os.meka.core.domain.DateGlue
import os.meka.core.domain.LifePageRules
import os.meka.core.domain.LiveCallRules
import os.meka.core.domain.LoneWordGlue
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore
import kotlin.random.Random
import kotlin.test.fail

/**
 * The quality gate for Work mode → Obi on calls (slice 4): the page on the Fold's cover and inner screens, Dark and
 * Light, read for nonsense, cut lines, broken words and whole touch targets. By hand: the Monthly cap row's sheet sets £30
 * and closes, Booking calls switches off, Where you work's switch turns on, Keep recordings' sheet sets Don't keep.
 * The ⓘ opens the help and folds it away; nothing is gold, Live conversation on or off (week 10, A9). The by-hand shot is
 * the cap's one change (week 10, A8).
 * Walk-through week 5, A17: no open chip row for the cap, what callers may know or the recordings. Invented data only
 * (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class ObiCallsScreensTest {
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London

    private companion object {
        const val SETTLE_MS = 3_000L
        /** Words only the page's help says ([CallsSettingsRules.HELP]). */
        const val HELP_WORDS = "kept encrypted on"
    }

    private fun turns(ms: Long = SETTLE_MS) {
        repeat((ms / 100).toInt()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
    }

    private fun page(name: String, theme: ThemeChoice = ThemeChoice.DARK): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        val core = MekaCore(
            householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
            secureRandom = Random(53), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
        )
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            core.setCallAssistant(true)
            core.setCallLive(true)
            core.tick()
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) { ObiCallsPane(core, onClose = {}) }
            }
        }
        turns()
        // The page reads the core on its own thread: wait in real time until it has drawn, then let it settle.
        ScreenShots.awaitShows(compose, name, CallsChoiceRules.CAP_TITLE)
        turns()
        compose.waitForIdle()
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("obi-calls", name))
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertNumbersWhole(compose, name)
        ScreenShots.assertClocksWhole(compose, name)
        // Walk-through 2026-12-01 A21: every row, pill, link and glyph on Obi on calls takes a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        ScreenShots.assertShows(compose, name, CallsSettingsRules.TITLE)
        capSaidOnce(name, 20)
        ScreenShots.assertShows(compose, name, CallsSettingsRules.SLOTS_TITLE)
        ScreenShots.assertShows(compose, name, "Businesses only")
        ScreenShots.assertShows(compose, name, LoneWordGlue.kept(CallsSettingsRules.FOOTER))
        aiPromiseInKnowsCard(name)
        val lines = listOf(CallsSettingsRules.CAP_NOTE, CallsSettingsRules.NEVER, CallsSettingsRules.SLOTS_SUB, CallsSettingsRules.BOOKING_SUB, LiveCallRules.SUB)
        ScreenShots.assertNoLoneWords(compose, name, lines.map { LoneWordGlue.kept(it) })
        noChoiceChips(name)
        // Found and fixing week 10, A7 (g15 6): each switch's line, and the AI promise, is one line on the cover too, not
        // wrapped early beside the switch ("Obi talks naturally instead / of the script").
        val oneLine = listOf(LiveCallRules.SUB, CallsSettingsRules.SLOTS_SUB, CallsSettingsRules.BOOKING_SUB, CallsSettingsRules.FOOTER) +
            listOf(LiveCallRules.Knows.BACK, LiveCallRules.Knows.NAME, LiveCallRules.Knows.WORK, LiveCallRules.Knows.EMAIL).map { CallsChoiceRules.knowsLine(it.wire) }
        oneLine.forEach { ScreenShots.assertLaidOneLine(compose, name, LoneWordGlue.kept(it)) }
        // Week 8, A15: the help is behind the title's ⓘ. Week 10, A9 (g15 7): Live conversation's switch, on, is the
        // strong ink like every other switch, so nothing on the page is gold.
        if (helpShown()) fail("$name: the help shows before the ⓘ is tapped")
        assertGold(name, live = true)
        return core
    }

    private fun helpShown() = ScreenShots.texts(compose).any { HELP_WORDS in DateGlue.plain(it) }

    /**
     * Found and fixing, week 8, A15 (g8a 3), then week 10, A9 (g15 7): nothing on the page is gold
     * ([os.meka.core.domain.ObiCallsGold.goldCount]), Live conversation on or off; ‹ Work mode, the month's bar and
     * all eight switches are checked and in ink, so "on" has one look.
     */
    private fun assertGold(name: String, live: Boolean) {
        fun marked(gold: Boolean) = SemanticsMatcher.expectValue(LitGoldKey, gold)
        fun count(m: SemanticsMatcher) = compose.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().size
        val gold = count(marked(true))
        val onLive = count(marked(true) and hasAnyAncestor(hasContentDescription(LiveCallRules.TITLE)))
        val want = os.meka.core.domain.ObiCallsGold.goldCount(liveOn = live)
        if (gold != want || onLive != want) fail("$name: $gold gold things, $onLive on Live conversation's switch, not $want")
        val ink = count(marked(false))
        // + 1: the page's ⓘ, quiet since week 9 A15.
        if (ink != 11 - want) fail("$name: $ink things checked and in ink, not ${11 - want}")
    }

    private fun tap(description: String) {
        val n = compose.onAllNodes(hasContentDescription(description) and hasClickAction())
        if (n.fetchSemanticsNodes().isEmpty()) fail("Obi on calls: nothing to tap for $description")
        n[0].performSemanticsAction(SemanticsActions.OnClick)
        // Let the tap land (a sheet rising or closing) before anything reads the screen again.
        turns(1_000)
    }

    private fun waitFor(what: String, ok: () -> Boolean) {
        var i = 0
        while (!ok() && i++ < 40) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
        }
        if (!ok()) fail("Obi on calls: $what")
    }

    /** A17: the caps and keep choices are only in their rows' sheets; the rows and the switch rows are on the page. */
    private fun noChoiceChips(name: String) {
        val labels = LiveCallRules.CAP_CHOICES.map { "£$it" } + listOf("7 days", "Don't keep")
        labels.forEach { label ->
            if (compose.onAllNodes(hasText(label) and hasClickAction() and !hasTestTag(NOTIFY_CHOICE_ROW_TAG)).fetchSemanticsNodes().isNotEmpty())
                fail("$name: a \"$label\" chip on the page; it belongs in its row's sheet")
        }
        listOf("${CallsChoiceRules.CAP_TITLE}, £20. Opens the choices", "${CallsChoiceRules.KEEP_TITLE}, 7 days. Opens the choices",
            CallsChoiceRules.knowsSpoken(CallsChip(LiveCallRules.Knows.WORK.wire, CallsSettingsRules.knowsLabel(LiveCallRules.Knows.WORK), false)),
        ).forEach { said ->
            if (compose.onAllNodes(hasContentDescription(said)).fetchSemanticsNodes().isEmpty()) fail("$name: no row read as \"$said\"")
        }
    }

    /**
     * A17 (week 6): the cap is said once on the page, by the Monthly cap row ("£[gbp]"); THIS MONTH's header no longer
     * says "cap £20" right above it.
     */
    private fun capSaidOnce(name: String, gbp: Int) {
        if (compose.onAllNodes(hasText("cap £", substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
            fail("$name: THIS MONTH still says the cap; the Monthly cap row says it")
        val n = compose.onAllNodes(hasText("£$gbp"), useUnmergedTree = true).fetchSemanticsNodes().size
        if (n != 1) fail("$name: the cap £$gbp is drawn $n times; the Monthly cap row says it once")
    }

    /**
     * Found and fixing, week 9, A11 (g14 8): the AI promise is What callers may know's card's last line, under Never shared and
     * lined up with it, drawn once, never a loose centred caption at the page's foot.
     */
    private fun aiPromiseInKnowsCard(name: String) {
        val promise = LoneWordGlue.kept(CallsSettingsRules.FOOTER)
        val all = compose.onAllNodes(hasText(promise), useUnmergedTree = true).fetchSemanticsNodes()
        if (all.size != 1) fail("$name: the AI promise is drawn ${all.size} times")
        val foot = compose.onAllNodesWithTag(OBI_CALLS_FOOT_TAG, useUnmergedTree = true).fetchSemanticsNodes()
        if (foot.size != 1) fail("$name: the AI promise isn't What callers may know's last line")
        val never = compose.onAllNodes(hasText(LoneWordGlue.kept(CallsSettingsRules.NEVER)), useUnmergedTree = true).fetchSemanticsNodes().single()
        val f = foot.single().boundsInRoot
        val n = never.boundsInRoot
        if (f.top < n.bottom) fail("$name: the AI promise isn't under Never shared")
        if (kotlin.math.abs(f.left - n.left) > 1f) fail("$name: the AI promise (left ${f.left}) isn't lined up with Never shared (${n.left})")
    }

    private fun sheetOpen() = compose.onAllNodesWithTag(NOTIFY_CHOICE_SHEET_TAG).fetchSemanticsNodes().isNotEmpty()

    @Test @Config(qualifiers = ScreenShots.COVER) fun coverDark() {
        page("cover-dark")
        // The shots showed the page's top only: the limits, the recordings' row and the footer are looked at too.
        ScreenShots.shootBelow(compose, "obi-calls", "cover-dark", LoneWordGlue.kept(CallsSettingsRules.FOOTER), settle = { turns(1_000) })
    }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverLight() {
        page("cover-light", ThemeChoice.LIGHT)
        ScreenShots.shootBelow(compose, "obi-calls", "cover-light", LoneWordGlue.kept(CallsSettingsRules.FOOTER), settle = { turns(1_000) })
    }
    @Test @Config(qualifiers = ScreenShots.INNER) fun innerDark() { page("inner-dark") }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun byHand() {
        val core = page("cover-dark-by-hand")
        tap(LifePageRules.INFO_LABEL)
        waitFor("the ⓘ didn't open the help") { helpShown() }
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("obi-calls", "cover-dark-help"))
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-help")
        ScreenShots.assertNoLoneWords(compose, "cover-dark-help", listOf(CallsSettingsRules.HELP))
        tap(LifePageRules.INFO_LABEL)
        waitFor("the ⓘ left the help open") { !helpShown() }
        // Walk-through week 10, A8 (g15 last week, g14 14 the week before): the by-hand shot carried four changes behind
        // no line (the cap £20 → £30, Booking calls off, Where you work on, Don't keep). Now the shot carries the one
        // change it shows at its top, the cap; the other three are still worked by hand after it, unshot.
        val opening = core.workMode.value
        tap("${CallsChoiceRules.CAP_TITLE}, £20. Opens the choices")
        waitFor("the Monthly cap row didn't open its sheet") { sheetOpen() }
        tap("£30, ${CallsChoiceRules.capLine(30)}")
        waitFor("£30 didn't set the cap and close the sheet") { core.workMode.value.callLiveCapGbp == 30 && !sheetOpen() }
        turns()
        waitFor("the Monthly cap row doesn't say £30") {
            compose.onAllNodes(hasContentDescription("${CallsChoiceRules.CAP_TITLE}, £30. Opens the choices")).fetchSemanticsNodes().isNotEmpty()
        }
        capSaidOnce("obi-calls-by-hand", 30)
        val capped = core.workMode.value
        if (capped.callBooking != opening.callBooking || capped.callKnows != opening.callKnows ||
            capped.recordingDays != opening.recordingDays || capped.callLive != opening.callLive
        ) fail("obi-calls-by-hand: setting the cap to £30 changed more than the cap")
        ScreenShots.reshootAfterHand(compose, "obi-calls", "cover-dark-by-hand")
        tap(CallsSettingsRules.BOOKING_TITLE)
        waitFor("Booking calls didn't switch off") { !core.workMode.value.callBooking }
        val work = LiveCallRules.Knows.WORK
        tap(CallsChoiceRules.knowsSpoken(CallsChip(work.wire, CallsSettingsRules.knowsLabel(work), work in core.workMode.value.callKnows)))
        waitFor("Where you work didn't switch on") { work in core.workMode.value.callKnows }
        tap("${CallsChoiceRules.KEEP_TITLE}, 7 days. Opens the choices")
        waitFor("the Keep recordings row didn't open its sheet") { sheetOpen() }
        tap("Don't keep, ${CallsChoiceRules.keepLine(0)}")
        waitFor("Don't keep didn't save and close the sheet") { core.workMode.value.recordingDays == 0 && !sheetOpen() }
        turns()
        // The page reads the core again on its own thread: wait until the row says Don't keep. (No performScrollTo: on
        // this scrolling column with the clock paused its scroll never ends.)
        val kept = "${CallsChoiceRules.KEEP_TITLE}, Don't keep. Opens the choices"
        waitFor("the Keep recordings row doesn't say Don't keep") { compose.onAllNodes(hasContentDescription(kept)).fetchSemanticsNodes().isNotEmpty() }
        turns()
        // With Live conversation off, nothing on the page is gold.
        tap(LiveCallRules.TITLE)
        waitFor("Live conversation didn't switch off") { !core.workMode.value.callLive }
        val off = CallsSettingsRules.view(core.workMode.value, emptyList(), now).toggles.first().line!!
        waitFor("the page doesn't say Live conversation is off") {
            compose.onAllNodes(hasText(LoneWordGlue.kept(off)), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        turns()
        assertGold("obi-calls-live-off", live = false)
    }
}
