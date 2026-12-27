package os.meka.android.screens

import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import os.meka.android.ask.MoneyPane
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.core.domain.MoneyChallenges
import os.meka.core.domain.MoneyForecast
import os.meka.core.domain.MoneyPlanLayout
import os.meka.core.domain.MoneySave
import os.meka.core.domain.MoneyRules
import os.meka.core.domain.MoneyTab
import os.meka.core.domain.MoneyTabs
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore

/**
 * Money's layout rules on Plan (Meka 2026-10-26 22:18: "it's sentences and text, not segmented, boxed, grouped"): the
 * money check is one card of one-line ideas each opening a sheet (why, the payments behind it, Remind me, Not for me), the forecast is a card whose what-ifs sit behind one
 * "What if…" row, the challenges' fields live in a "Set a challenge" sheet, and the tab ends on one "Read-only · not
 * financial advice" line whose ⓘ says how each part is worked out. Shot on the cover screen and the open Fold in Dark.
 * Invented data (rule 13).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class MoneyPlanLayoutScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London

    private companion object {
        const val SETTLE_MS = 3_000L
        /**
         * The Money shots' month ([MoneyShotMonth], so OUT / MONTH is the same £510 as on every Plan shot; walk-through
         * 2026-11-15 A13: this statement's own months made it £280) with nine more coffees in October, so twelve Costa
         * Coffees in the last 30 days make Obi's habit idea and its sheet lists six with "more" under them.
         * Walk-through 2026-12-06 A5 (g2b 1): that is a different month from every other Plan shot's (whose money check
         * says [MoneyShotMonth.CHECK_TOTAL]), so these shots' names say "more-coffee".
         * Found and fixing week 10, A1 (g05 1): only the coffees differ now. These shots imported the current account
         * alone, so Groceries read "£72 over" (no card, so no market) and What if I save's "£1,060 spare" took no
         * Christmas off (no goals) beside every other Plan shot's; they open on [MoneyShotMonth.fill] with the coffees
         * added to its current account, so the cards, Savings, the pension and both goals are the shared month's.
         */
        val CURRENT = MoneyShotMonth.CURRENT +
            listOf(1, 2, 5, 6, 7, 8, 9, 10, 12).joinToString("") { d -> "${d.toString().padStart(2, '0')}/10/2026,COSTA COFFEE,-3.40\n" }
    }

    private fun open(): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, ThemeChoice.DARK)
        val core = MekaCore(
            householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
            secureRandom = Random(41), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
        )
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            core.openMoney()
            MoneyShotMonth.fill(core, current = CURRENT)
            core.tick()
        }
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) { MoneyPane(core, onClose = {}) }
            }
        }
        settle()
        return core
    }
    private fun settle() {
        repeat((SETTLE_MS / 100).toInt()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(100)
    }

    private fun shows(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun showsText(text: String) = compose.onAllNodes(ScreenShots.plainText(text, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    /** A22: a why laid at its dot reads back as its line. */
    private fun showsLaid(text: String) = compose.onAllNodes(ScreenShots.laidText(text), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun tap(tag: String) {
        compose.onNodeWithTag(tag, useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }

    private fun pick(tab: MoneyTab) {
        compose.onNodeWithContentDescription(MoneyTabs.spoken(tab, chosen = false), useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        settle()
    }

    private fun scrollTo(tag: String) {
        // A lazy list's scroll waits for a frame, so the clock runs while it scrolls.
        compose.mainClock.autoAdvance = true
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasTestTag(tag))
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        settle()
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun planInCardsWithTheWhatIfsAndChallengeFieldsInSheets() {
        val core = open()
        pick(MoneyTab.PLAN)
        val v = core.moneyView.value
        val idea = v.check?.ideas?.firstOrNull { it.kind == "habit" } ?: fail("twelve coffees should make an idea in Obi's money check")
        val f = v.forecast ?: fail("the forecast isn't on Plan")
        if (f.notReady != null) fail("two whole months should make a forecast: ${f.notReady}")
        if (f.outRounded != MoneyShotMonth.FORECAST_OUT_PENCE) fail("OUT / MONTH is ${f.outRounded}p, not the Money shots' ${MoneyShotMonth.FORECAST_OUT_PENCE}p")
        if (v.challenges == null) fail("the challenges aren't on Plan")
        // Week 10 A1 (g05 1): only the coffees differ from the shared month: Groceries is its £92 over and What if I
        // save takes Christmas off first, as every other Plan shot does.
        run {
            val groceries = v.check?.ideas?.firstOrNull { it.title == "Groceries over usual" } ?: fail("Groceries over usual isn't in Obi's money check")
            assertEquals(MoneyShotMonth.GROCERIES_OVER, groceries.figure, "the more-coffee month's Groceries isn't the shared month's")
            val base = v.save ?: fail("no save base")
            assertEquals(MoneyShotMonth.CHRISTMAS_ASIDE, os.meka.core.domain.MoneyGoalsAside.of(base.goals).words, "What if I save doesn't take Christmas off on the more-coffee month")
        }

        // Obi's money check as the mockup: the brass head card with the yearly total, the lead idea as its own card (its
        // why and buttons on the page), the rest one-line rows; the payments behind each live in its sheet.
        scrollTo("money-check-card")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-plan-more-coffee"))
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-plan-more-coffee")
        assertTrue(shows("money-check-total"), "the money check leads with what the ideas save a year")
        // Walk-through 2026-12-06 A15: nothing on Obi's money check is gold (its label, figures, step and links are
        // checked), so Plan's lead button stays the tab's one gold.
        run {
            val gold = compose.onAllNodes(SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, true), useUnmergedTree = true).fetchSemanticsNodes().size
            assertTrue(gold == 0, "$gold things in gold on Obi's money check")
            val checked = compose.onAllNodes(SemanticsMatcher.keyIsDefined(os.meka.android.ask.LitGoldKey), useUnmergedTree = true).fetchSemanticsNodes().size
            assertTrue(checked >= 4, "only $checked of the money check's label, figures, step and links checked for gold")
        }
        // Walk-through 2026-11-22 A5: "£300 a year from 3 ideas" was the coffee idea alone; the line says how many add to it.
        run {
            val c = v.check ?: fail("no money check")
            val withSum = c.ideas.count { it.savePence > 0 }
            val expect = if (withSum < c.ideas.size) "from $withSum of ${c.ideas.size} ideas" else "from ${c.ideas.size} ideas"
            assertTrue(withSum in 1..c.ideas.size && c.from == expect, "the money check's line is \"${c.from}\", not \"$expect\"")
            assertTrue(showsText(c.from), "\"${c.from}\" isn't on the card")
        }
        val lead = v.check?.ideas?.firstOrNull() ?: fail("no lead idea")
        assertTrue(shows("money-check-lead") && showsLaid(lead.why), "the lead idea is its own card with its why")
        assertTrue(shows("money-lead-remind") && shows("money-lead-not-for-me"), "the lead card has Remind me and Not for me")
        // Walk-through A27: Not for me's word starts on the card's text line when it wraps under the pills (it sat 8 dp
        // in, under nothing), and keeps the pills' own gap when it fits beside them.
        run {
            fun box(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot
            val title = box("money-idea-${lead.id}")
            val remind = box("money-lead-remind")
            val word = box(os.meka.android.ask.TAG_NOT_FOR_ME_WORD)
            val gap = with(compose.density) { os.meka.android.designsystem.MekaSpace.xs.toPx() }
            if (word.top >= remind.bottom - 1f) {
                assertTrue(kotlin.math.abs(word.left - title.left) <= 1f, "Not for me starts ${word.left - title.left} px off the card's text line")
            } else {
                assertTrue(word.left - remind.right <= gap + 1f, "Not for me sits ${word.left - remind.right} px after Remind me, more than the pills' gap")
            }
        }
        if (idea.id != lead.id && showsLaid(idea.why)) fail("a row idea's why sits on the page")
        if (shows("money-idea-behind")) fail("the payments behind an idea sit on the page")
        tap("money-idea-${idea.id}")
        assertTrue(shows("money-idea-sheet"), "an idea's row should open its sheet")
        assertTrue(showsLaid(idea.why) && shows("money-idea-behind"), "the idea's sheet says why, with the payments behind it")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "cover-dark-plan-more-coffee-idea"))
        ScreenShots.assertNoBrokenWords(compose, "cover-dark-plan-more-coffee-idea")
        // Walk-through A26: the payments sit flush with the heading (names under the title, amounts ending under the
        // figure) and a list cut at six says how many more.
        fun box(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot
        val head = box("money-idea-head")
        val figure = box("money-idea-figure")
        val pay = box("money-idea-pay")
        val amount = box("money-idea-pay-amount")
        assertTrue(kotlin.math.abs(pay.left - head.left) <= 1f, "the payments start ${pay.left - head.left} px in from the idea's heading")
        assertTrue(kotlin.math.abs(amount.right - figure.right) <= 1f, "the amounts end ${figure.right - amount.right} px short of the figure")
        if (idea.behindMore == null) fail("twelve coffees list six: the sheet should say how many more")
        assertTrue(shows("money-idea-more") && showsText(idea.behindMore!!), "the sheet should say ${idea.behindMore} under the payments")
        // Found and fixing week 8, A3 (g2b 5): the payments listed and "and 8 more · £30.25" add up to the idea's own total.
        fun pence(s: String) = s.substringAfter('£').takeWhile { it.isDigit() || it == '.' || it == ',' }.replace(",", "")
            .let { if ('.' in it) it.replace(".", "").toLong() else it.toLong() * 100 }
        val listed = idea.behind.sumOf { pence(it.amount) } + pence(idea.behindMore!!.substringAfter('·'))
        assertEquals(pence(idea.why), listed, "the sheet's payments (${idea.behind.map { it.amount }}, ${idea.behindMore}) don't add up to \"${idea.why}\"")
        // Its step: Set a cap opens Set a challenge.
        tap("money-idea-act")
        if (shows("money-idea-sheet")) fail("the idea's step should close its sheet")
        assertTrue(showsText(MoneyChallenges.CAP_HINT), "Set a cap should open the challenge fields")
        tap("money-set-challenge-sheet-done")
        // Remind me puts it away (on both devices) and Show them again brings it back.
        tap("money-idea-${idea.id}")
        tap("money-idea-remind")
        // The write and the fresh view run off the main thread: tick until it lands.
        repeat(40) { if (shows("money-idea-${idea.id}")) { Thread.sleep(50); runBlocking { core.tick() }; settle() } }
        if (shows("money-idea-${idea.id}")) fail("Remind me should put the idea away")
        assertTrue(showsText("1 put away"), "the card should say one is put away")
        tap("money-ideas-show-again")
        repeat(40) { if (!shows("money-idea-${idea.id}")) { Thread.sleep(50); runBlocking { core.tick() }; settle() } }
        assertTrue(shows("money-idea-${idea.id}"), "Show them again should bring the idea back")
        if (shows("money-idea-sheet")) fail("Show them again brought the idea back with its sheet still open (walk-through A4)")
        // Obi's wording: Ask Obi to look again sits in the card's foot; with no server here it says so and comes back.
        assertTrue(shows("money-check-look-again"), "the money check should offer Ask Obi to look again")
        tap("money-check-look-again")
        repeat(40) { if (!shows("money-check-look-again")) { Thread.sleep(50); runBlocking { core.tick() }; settle() } }
        assertTrue(shows("money-check-look-again"), "Ask Obi to look again should come back once answered")
        // The lead card's own Remind me puts the lead away, and the next idea leads; Show them again brings it back.
        scrollTo("money-check-lead")
        tap("money-lead-remind")
        repeat(40) { if (shows("money-idea-${lead.id}")) { Thread.sleep(50); runBlocking { core.tick() }; settle() } }
        if (shows("money-idea-${lead.id}")) fail("the lead card's Remind me should put the idea away")
        tap("money-ideas-show-again")
        repeat(40) { if (!shows("money-idea-${lead.id}")) { Thread.sleep(50); runBlocking { core.tick() }; settle() } }
        assertTrue(shows("money-idea-${lead.id}"), "Show them again should bring the lead back")

        // What if I save names what's left after the saving as well as the spending (walk-through 2026-11-02 A2).
        if (showsText("left each month after usual spending")) fail("What if I save's left-over figure says it's before the saving")
        // The forecast: no field on the page; What if… opens the cuts and the extra-a-month field.
        scrollTo("money-forecast-card")
        if (showsText(MoneyForecast.EXTRA_HINT)) fail("the extra-a-month field sits open on the page")
        assertTrue(showsText(MoneyPlanLayout.WHAT_IF_TRY), "the What if… row says what it's for while nothing is on")
        tap("money-whatif-row")
        assertTrue(shows("money-whatif-sheet") && showsText(MoneyForecast.EXTRA_HINT), "What if… should open the what-ifs")
        if (shows("money-idea-sheet")) fail("an idea's sheet sits under the What if… sheet (walk-through A4)")
        // (Shot on the Money shots' shared month by MoneyScreensTest, walk-through 2026-11-15 A4: this statement's own
        // Groceries made a different usual beside Spending's and Plan's shots.)
        tap("money-whatif-sheet-done")

        // Challenges: the fields only in the Set a challenge sheet.
        scrollTo("money-cap-row")
        if (showsText(MoneyChallenges.FUN_HINT)) fail("the fun money field sits open on the page")
        tap("money-cap-row")
        assertTrue(showsText(MoneyChallenges.FUN_HINT) && showsText(MoneyChallenges.CAP_HINT), "Set a challenge should open both fields")
        tap("money-set-challenge-sheet-done")

        // One foot line; how What if I save and the forecast are worked out sits behind its ⓘ.
        scrollTo("money-foot-info")
        assertTrue(showsText(MoneyTabs.FOOT_SHORT), "Plan should end on one foot line")
        if (showsText(MoneySave.BASIS)) fail("What if I save's basis still sits under its card")
        if (showsText(MoneyChallenges.FOOT)) fail("the challenges' source line still sits on the page")
        ScreenShots.assertSquareTarget(compose, "MoneyPlanLayoutScreensTest", "money-foot-info")
        tap("money-foot-info")
        assertTrue(showsText(MoneyTabs.PLAN_FROM) && showsText(MoneyRules.FOOT), "the foot's ⓘ says how Plan is worked out")
    }

    @Test @Config(qualifiers = ScreenShots.INNER)
    fun planInCardsOnTheOpenFold() {
        open()
        pick(MoneyTab.PLAN)
        assertTrue(shows("money-check-card") || shows("money-save-card"))
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("money", "inner-dark-plan-more-coffee"))
    }
}
