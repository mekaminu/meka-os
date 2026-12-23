package os.meka.android.screens

import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.filter
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.android.today.NEEDS_YOU_FOOT_TAG
import os.meka.android.today.NEEDS_YOU_FYI_TAG
import os.meka.android.today.NEEDS_YOU_GROUP_TAG
import os.meka.android.today.NEEDS_YOU_LISTS_LEAD_TAG
import os.meka.android.today.NEEDS_YOU_PAGER_TAG
import os.meka.android.today.NEEDS_YOU_ROW_TAG
import os.meka.android.today.NeedsYouMessageRowView
import os.meka.android.today.NeedsYouChips
import os.meka.android.today.NeedsYouFyiRowView
import os.meka.android.today.NeedsYouGroupBoxEnd
import os.meka.android.today.NeedsYouGroupFoot
import os.meka.android.today.needsYouBoxPieces
import os.meka.android.today.NEEDS_YOU_BOX_END_TAG
import os.meka.android.today.NeedsYouGroupHeadView
import os.meka.android.today.NeedsYouGroupLead
import os.meka.android.today.NeedsYouGroupStore
import os.meka.android.today.NeedsYouHeader
import os.meka.android.today.NeedsYouPager
import os.meka.android.today.rememberOpenGroups
import os.meka.core.domain.AfterWorkSummary
import os.meka.core.domain.NeedsYouMailRules
import os.meka.core.domain.NeedsYouMailTile
import os.meka.core.domain.CaptureApp
import os.meka.core.domain.TriageChatRules
import os.meka.core.domain.CaptureKind
import os.meka.core.domain.CapturedItem
import os.meka.core.domain.DecisionCard
import os.meka.core.domain.DecisionEffect
import os.meka.core.domain.DecisionKind
import os.meka.core.domain.NeedsYouFilter
import os.meka.core.domain.NeedsYouStackRules
import os.meka.core.domain.PersonSummary
import os.meka.core.domain.NeedsYouFyiRow
import os.meka.core.domain.NeedsYouGroup
import os.meka.core.domain.NeedsYouGroupRules
import os.meka.core.domain.NeedsYouLayoutRules
import kotlin.test.assertEquals
import kotlin.test.fail

/**
 * Needs you grouped and folding, slice 1 on the folded Fold (APPROVED 2026-11-10 21:51,
 * `docs/design/needs-you/needs-you-grouped.dc.html`): every group a box head with its count and peek, To decide and
 * Messages open, the rest closed; a tap opens a group, FYI shows five a page with ‹ ›, Close all closes them, and what he
 * left open is kept on the phone. Invented names (rule 13). Saved under `needs-you/`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class NeedsYouGroupsScreensTest {
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    // Walk-through 2026-11-22 A9: each FYI says its own thing (seven "Says thanks for Saturday" read as duplicates).
    private val fyi = listOf(
        "Lee" to "Says thanks for Saturday", ShotLife.PARTNER to "Is running ten minutes late", "Jo" to "Sent the photos from the party",
        "Kim" to "Got home safely", "Robin" to "Booked the table for Friday", "Casey" to "Loved your message",
        "Morgan" to "Shared the parking details",
    ).mapIndexed { i, (who, what) -> NeedsYouFyiRow("f$i", ShotLife.sender(who), what, "$who: $what. No reply needed.") }

    // Week 4, A7: Messages opens onto its three chats (it showed open with nothing under it).
    // Walk-through 2026-11-22 A9: the shot is at work until 17:30, so its chats came in during the day, each its own thing.
    // Walk-through 2026-12-13 A8 (g1a 5): the rows are the app's own (TriageChatRules.chats, NeedsYouLayoutRules.row).
    // Walk-through 2026-12-20 A6 (g01 8): the same day of chats as the Look shot (ShotMessages), so both read Lee at 14:40
    // and the game testing group's "2 to reply", 4 to reply in all, not a day of their own each.
    private val chats = ShotMessages.toReply
    private val messages = NeedsYouLayoutRules.messages(chats).map { NeedsYouLayoutRules.row(it) }

    // Slice 2: the lists card as To decide's one row, the after-work card as its foot line.
    private val listsCard = DecisionCard(
        id = NeedsYouStackRules.LISTS_ID, kind = DecisionKind.LISTS, title = "From your lists", why = "1 renewal due",
        taskId = null, yesLabel = "Go through", laterLabel = "Later", openLabel = "Open Lists",
        yes = DecisionEffect.OPEN_LISTS, later = DecisionEffect.SET_ASIDE, open = DecisionEffect.OPEN_LISTS, urgent = false,
    )
    private val held = AfterWorkSummary(listOf(PersonSummary(
        personName = "Riley", isFamily = false, urgent = false, messages = 37, missedCalls = 0,
        apps = listOf(CaptureApp.WHATSAPP), firstAtMs = 0, latestAtMs = 0, latestText = null,
        items = listOf(CapturedItem("i-riley", CaptureApp.WHATSAPP, CaptureKind.MESSAGE, "Riley", "Hi", null, 0L)),
    )))
    private val foot = NeedsYouGroupRules.afterWorkFoot(held, "At work until 17:30 · 37 held for later")!!
    private var goThrough = 0
    private var footTaps = 0

    private val tidiedTiles = ShotMailTidied.let { t ->
        listOf(
            NeedsYouMailTile("${t.TOTAL}", NeedsYouMailRules.TIDIED, false), NeedsYouMailTile("${t.NEWSLETTERS}", NeedsYouMailRules.NEWSLETTERS, false),
            NeedsYouMailTile("${t.PROMOS}", NeedsYouMailRules.PROMOS, false), NeedsYouMailTile("${t.JUNK}", NeedsYouMailRules.JUNK, true),
        )
    }

    private val peeks = mapOf(
        NeedsYouGroup.DECIDE to NeedsYouGroupRules.decidePeekOf(0, 0, 0, listOf(listsCard)),
        NeedsYouGroup.MESSAGES to NeedsYouGroupRules.names(chats.map { it.title }),
        NeedsYouGroup.FYI to NeedsYouGroupRules.fyiPeek(fyi.map { it.who }),
        NeedsYouGroup.CHATS to "1 group · 3 messages · digest at 12:30",
        // Walk-through 2026-11-22 A15: "Mail to answer 3 / 3 emails need you" said the count twice; the peek is the
        // app's own, the senders. Week 7, A2: the senders are the morning every mail shot shares (ShotMailToAnswer), so
        // this box says the 6 the app counts (the possible scam waits with the tidied mail), not 3 names it never shows.
        NeedsYouGroup.MAIL to NeedsYouGroupRules.mailPeek(false, ShotMailToAnswer.answerRows(), null),
        // Week 7, A3: the morning's possible scam is its own box, its sender the peek (never inside Mail tidied today).
        NeedsYouGroup.SCAMS to "PayPal",
        NeedsYouGroup.RENEWALS to NeedsYouGroupRules.renewalsPeek(listOf("Streamly", "Music Plus")),
        // Week 7, A2: the day's tidies are the ones the tidied tile counts (ShotMailTidied), 14, not a 41 of its own.
        NeedsYouGroup.TIDIED to NeedsYouGroupRules.tidiedPeek(tidiedTiles),
    )
    private val counts = mapOf(
        NeedsYouGroup.DECIDE to 1, NeedsYouGroup.MESSAGES to chats.size, NeedsYouGroup.FYI to fyi.size, NeedsYouGroup.CHATS to 1,
        NeedsYouGroup.MAIL to ShotMailToAnswer.toAnswer,
        NeedsYouGroup.SCAMS to ShotMailToAnswer.emails.count { it.scam }, NeedsYouGroup.RENEWALS to 2, NeedsYouGroup.TIDIED to ShotMailTidied.TOTAL,
    )

    /** The header as the app builds it from these boxes' counts (no school mail, nothing else to add). */
    private val header = NeedsYouGroupRules.subtitle(counts.getValue(NeedsYouGroup.DECIDE), ShotMessages.replies, fyi.size,
        counts.getValue(NeedsYouGroup.MAIL), counts.getValue(NeedsYouGroup.RENEWALS), 0, counts.getValue(NeedsYouGroup.SCAMS), 0)

    private fun turns(ms: Long = 1_500L) {
        repeat((ms / 100).toInt()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
    }

    private fun draw(theme: ThemeChoice) {
        ThemeChoice.save(ApplicationProvider.getApplicationContext<ShotApplication>(), theme)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                var open by rememberOpenGroups()
                var filter by remember { mutableStateOf(NeedsYouFilter.ALL) }
                var page by remember { mutableIntStateOf(0) }
                // From the school (slice 1b) has its own check, NeedsYouSchoolScreensTest; this fixture has no school mail.
                val shown = NeedsYouGroup.entries.filter { it != NeedsYouGroup.SCHOOL && NeedsYouGroupRules.shows(filter, it) }
                val pg = NeedsYouGroupRules.page(fyi.size, page)
                Column(
                    Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen").verticalScroll(rememberScrollState())
                        .padding(horizontal = MekaSpace.gutter, vertical = MekaSpace.xl),
                    verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
                ) {
                    // Walk-through 2026-12-20 A7 (g01 4): the header counts every box on the page, as NeedsYouRoute's
                    // does, so the scam and renewals boxes below it are named too ("… · 2 renewals · 1 possible scam").
                    NeedsYouHeader(header, true,
                        onClear = { open = NeedsYouGroupRules.all(open, shown) }, actionLabel = NeedsYouGroupRules.allLabel(open, shown))
                    NeedsYouChips(NeedsYouLayoutRules.chips(1, ShotMessages.replies, fyi.size, ShotMailToAnswer.toAnswer), filter, {
                        filter = it; open = NeedsYouGroupRules.pick(open, it)
                    })
                    // Walk-through 2026-11-22 A17 (g2a 8): an open group is one box as in the app (NeedsYouRoute), its
                    // rows on the head's surface and a rounded foot under the last, not a head over loose rows.
                    val box = needsYouBoxPieces()
                    // Walk-through 2026-12-06 A15: one gold on the page, the first open group's lead (as NeedsYouRoute).
                    val pageLead = os.meka.core.domain.NeedsYouPageGold.lead(
                        decideLeads = NeedsYouGroup.DECIDE in shown && NeedsYouGroup.DECIDE in open,
                        fyiLeads = NeedsYouGroup.FYI in shown && NeedsYouGroup.FYI in open, mailLeads = false)
                    shown.forEach { g ->
                        val o = g in open
                        NeedsYouGroupHeadView(
                            NeedsYouGroupRules.head(g, counts.getValue(g), peeks.getValue(g), o, if (g == NeedsYouGroup.FYI) pg else null),
                            { open = NeedsYouGroupRules.toggle(open, g) },
                        )
                        if (o && g == NeedsYouGroup.DECIDE) {
                            NeedsYouGroupLead(NeedsYouGroupRules.listsLead(listsCard.why), listsCard.yesLabel, { goThrough++ },
                                box.inBox.testTag(NEEDS_YOU_LISTS_LEAD_TAG).padding(bottom = MekaSpace.xs),
                                gold = os.meka.core.domain.NeedsYouPageGold.isGold(pageLead, os.meka.core.domain.NeedsYouPageLead.DECIDE), markGold = true)
                            NeedsYouGroupFoot(foot, { footTaps++ }, box.inBox)
                            NeedsYouGroupBoxEnd()
                        }
                        if (o && g == NeedsYouGroup.MESSAGES) {
                            messages.forEachIndexed { i, m -> NeedsYouMessageRowView(m, false, {}, box.row(i == 0), inBox = true) {} }
                            NeedsYouGroupBoxEnd()
                        }
                        if (o && g == NeedsYouGroup.FYI) {
                            NeedsYouGroupLead(NeedsYouGroupRules.FYI_LEAD, NeedsYouGroupRules.CLEAR_ALL, {}, box.inBox.padding(bottom = MekaSpace.xs),
                                gold = os.meka.core.domain.NeedsYouPageGold.isGold(pageLead, os.meka.core.domain.NeedsYouPageLead.FYI), markGold = true)
                            pg.of(fyi).forEachIndexed { i, f -> NeedsYouFyiRowView(f, {}, box.row(i == 0)) }
                            NeedsYouPager(pg, { page = it }, box.inBox)
                            NeedsYouGroupBoxEnd()
                        }
                    }
                }
            }
        }
        turns()
    }

    private fun onScreen(text: String) = ScreenShots.texts(compose).any { os.meka.core.domain.DotBreak.plain(it).contains(os.meka.core.domain.DateGlue.plain(text)) }
    private fun fyiRows() = compose.onAllNodesWithTag(NEEDS_YOU_FYI_TAG, useUnmergedTree = true).fetchSemanticsNodes().size
    private fun tapHead(g: NeedsYouGroup) {
        compose.onAllNodesWithTag(NEEDS_YOU_GROUP_TAG, useUnmergedTree = true)
            .filter(hasContentDescription(g.title, substring = true))[0].performSemanticsAction(SemanticsActions.OnClick)
        turns()
    }

    /**
     * Walk-through 2026-12-20 A10 (g01 5): To decide's foot line sits in no band of its own. Its one line had about 32 dp
     * over it and 40 dp under it inside a 48 dp row; it now keeps its own height and its tap bleeds, so the gap from the
     * lead strip's drawn foot to the line and from the line to the box's edge are both NeedsYouGroupRules.FOOT_GAP_DP.
     */
    private fun assertFootGaps(name: String) {
        val lead = compose.onNodeWithTag(NEEDS_YOU_LISTS_LEAD_TAG, useUnmergedTree = true).fetchSemanticsNode()
        val d = lead.layoutInfo.density.density
        // The lead's tag sits outside its xs bottom padding; the strip is drawn inside it.
        val stripFoot = lead.boundsInRoot.bottom - MekaSpace.xs.value * d
        // The words are glued (no-break spaces), so the line is the foot's own text child, not a text search.
        val line = compose.onNodeWithTag(NEEDS_YOU_FOOT_TAG, useUnmergedTree = true).onChildren().fetchSemanticsNodes()
            .minBy { it.boundsInRoot.height }.boundsInRoot
        val edge = compose.onAllNodesWithTag(NEEDS_YOU_BOX_END_TAG, useUnmergedTree = true).fetchSemanticsNodes()
            .map { it.boundsInRoot }.filter { it.top >= line.bottom - 1 }.minBy { it.top }.bottom
        val over = (line.top - stripFoot) / d
        val under = (edge - line.bottom) / d
        val want = os.meka.core.domain.NeedsYouGroupRules.FOOT_GAP_DP
        if (kotlin.math.abs(over - want) > 3 || kotlin.math.abs(under - want) > 3)
            fail("$name: the foot line sits in a band: ${over.toInt()} dp over it, ${under.toInt()} dp under it, not $want each")
    }

    /**
     * Walk-through 2026-11-22 A17 (g2a 8): an open group's head and the row under it are one box, so the list's gap
     * between them is the head's own surface (it showed the page's colour, the head squared off over nothing). Reads the
     * pixel just inside the head's foot and the one in the middle of the gap under it, 6 dp in from the box's left side.
     */
    private fun assertJoined(name: String, g: NeedsYouGroup) {
        val head = compose.onAllNodesWithTag(NEEDS_YOU_GROUP_TAG, useUnmergedTree = true)
            .filter(hasContentDescription(g.title, substring = true))[0].fetchSemanticsNode()
        val screen = compose.onNodeWithTag("screen").fetchSemanticsNode()
        val d = head.layoutInfo.density.density
        val shot = compose.onNodeWithTag("screen").captureToImage().toPixelMap()
        val b = head.boundsInRoot
        val x = (b.left - screen.boundsInRoot.left + 6 * d).toInt()
        val inHead = shot[x, (b.bottom - screen.boundsInRoot.top - 2).toInt()]
        val inGap = shot[x, (b.bottom - screen.boundsInRoot.top + MekaSpace.xs.value * d / 2f).toInt()]
        if (inHead != inGap) fail("$name: ${g.title}'s head is split from its box (the gap under it is $inGap, the head $inHead)")
    }

    /**
     * Walk-through 2026-12-06 A13 (g1b 5): in Light each message was an outlined card with the box's old hairlines still
     * between the cards, in Dark plain rows. A row in the box has no edge of its own: the pixel on its left side, half
     * way down, is the box's surface, as 4 dp further out.
     */
    private fun assertRowsPlain(name: String) {
        val screen = compose.onNodeWithTag("screen").fetchSemanticsNode()
        val shot = compose.onNodeWithTag("screen").captureToImage().toPixelMap()
        compose.onAllNodesWithTag(NEEDS_YOU_ROW_TAG, useUnmergedTree = true).fetchSemanticsNodes().forEachIndexed { i, row ->
            val d = row.layoutInfo.density.density
            val b = row.boundsInRoot
            val y = ((b.top + b.bottom) / 2f - screen.boundsInRoot.top).toInt()
            val x = (b.left - screen.boundsInRoot.left + 0.5f * d).toInt()
            val side = shot[x, y]
            val box = shot[(x - 4 * d).toInt(), y]
            if (side != box) fail("$name: message row ${i + 1} draws its own card edge in the box ($side beside the box's $box)")
        }
    }

    /**
     * Walk-through 2026-12-06 A15 (g1b 2): the groups screen drew the filled gold All chip, the filled Go through and the
     * gold "37 held for later ›", and opening FYI added a filled Clear all. Every one of them is marked; exactly one is
     * gold, and it is [goldText]'s.
     */
    private fun assertOneGold(name: String, goldText: String, marked: Int) {
        val lit = compose.onAllNodes(SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, true), useUnmergedTree = true)
            .fetchSemanticsNodes()
        if (lit.size != 1) fail("$name: ${lit.size} gold things on the page, not one")
        val goldAt = compose.onAllNodes(hasText(goldText), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot.center }
        if (goldAt.none { lit[0].boundsInRoot.contains(it) }) fail("$name: the gold one isn't $goldText")
        val all = compose.onAllNodes(SemanticsMatcher.keyIsDefined(os.meka.android.ask.LitGoldKey), useUnmergedTree = true)
            .fetchSemanticsNodes().size
        if (all < marked) fail("$name: only $all of the page's $marked chips, leads and links checked for gold")
    }

    private fun shoot(name: String, theme: ThemeChoice = ThemeChoice.DARK) {
        draw(theme)
        listOf(NeedsYouGroup.DECIDE, NeedsYouGroup.MESSAGES).forEach { assertJoined(name, it) }
        assertRowsPlain(name)
        val ends = compose.onAllNodesWithTag(NEEDS_YOU_BOX_END_TAG, useUnmergedTree = true).fetchSemanticsNodes().size
        if (ends != 2) fail("$name: $ends rounded box feet for the two open groups, not 2")
        if (!onScreen("1 to decide · 4 to reply · 7 FYI · ${ShotMailToAnswer.toAnswer} mail · 2 renewals · 1 possible scam"))
            fail("$name: the header doesn't count every box on the page (the renewals and the possible scam)")
        if (!onScreen(NeedsYouGroupRules.CLOSE_ALL)) fail("$name: Close all is missing while To decide and Messages are open")
        NeedsYouGroup.entries.filter { it != NeedsYouGroup.SCHOOL }.forEach { if (!onScreen(it.title)) fail("$name: the ${it.title} box is missing") }
        if (fyiRows() != 0) fail("$name: FYI starts open")
        val rows = compose.onAllNodesWithTag(NEEDS_YOU_ROW_TAG, useUnmergedTree = true).fetchSemanticsNodes().size
        if (rows != counts.getValue(NeedsYouGroup.MESSAGES)) fail("$name: Messages is open with $rows rows under it, not ${chats.size}")
        if (!onScreen(peeks.getValue(NeedsYouGroup.TIDIED))) fail("$name: a closed box doesn't peek")
        if (onScreen("emails need you")) fail("$name: Mail to answer's peek says its count again")
        if (!onScreen("1 renewal due · from your lists")) fail("$name: From your lists isn't one row inside To decide")
        // Walk-through 2026-11-22, A22 (g2-needs-00 9): the lead is laid at its dot, never "1 renewal / due · from your lists".
        if (compose.onAllNodes(androidx.compose.ui.test.hasTestTag(os.meka.android.today.NEEDS_YOU_GROUP_LEAD_LINE_TAG), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
            fail("$name: the lead line isn't laid at its dot")
        ScreenShots.assertNoDotEndingALine(compose, name, listOf("1 renewal due · from your lists", header))
        ScreenShots.assertNoDotStartingALine(compose, name, listOf("1 renewal due · from your lists"))
        ScreenShots.assertNoLoneWords(compose, name, listOf("1 renewal due · from your lists"))
        if (!onScreen("At work until 17:30 · 37 held for later ›")) fail("$name: the after-work foot line is missing")
        // Walk-through 2026-11-22 A9: no chat shown under the at-work line came in after work ends, and no two say the same.
        val until = Regex("until (\\d{2}:\\d{2})").find(foot)!!.groupValues[1]
        messages.forEach { if (it.time >= until) fail("$name: ${it.name}'s ${it.time} is after work ends at $until, under \"$foot\"") }
        if (messages.map { it.line }.toSet().size != messages.size) fail("$name: two chats show the same preview")
        // Walk-through 2026-12-13 A8 (g1a 5): newest first and the app's initials, as the Look shot's cards.
        if (messages.map { it.time } != messages.map { it.time }.sortedDescending()) fail("$name: Messages isn't newest-first: ${messages.map { it.time }}")
        messages.forEach { if (it.initials != NeedsYouLayoutRules.initials(it.name)) fail("$name: ${it.name} reads ${it.initials}, not the app's ${NeedsYouLayoutRules.initials(it.name)}") }
        // Walk-through 2026-12-20 A6 (g01 8): the badges are the Look shot's, the group's two asks one "2 to reply".
        val badges = ShotMessages.toReply.associate { it.title to NeedsYouLayoutRules.badge(it).first }
        messages.forEach { if (it.badge != badges[it.name]) fail("$name: ${it.name}'s badge reads ${it.badge}, not ${badges[it.name]}") }
        if (messages.firstOrNull()?.time != "14:40") fail("$name: Messages doesn't lead with Lee's 14:40, as the Look shot: ${messages.map { it.time }}")
        if (fyi.map { it.what }.toSet().size != fyi.size) fail("$name: two FYI rows say the same thing")
        // The chips (each marked), Go through and the foot.
        assertOneGold(name, "Go through", NeedsYouLayoutRules.chips(1, ShotMessages.replies, fyi.size, ShotMailToAnswer.toAnswer).size + 2)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("needs-you", "groups-$name"))
        compose.onAllNodes(hasText("Go through"))[0].performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithTag(NEEDS_YOU_FOOT_TAG).performSemanticsAction(SemanticsActions.OnClick)
        turns()
        assertEquals(1, goThrough, "$name: Go through didn't go through the lists")
        assertEquals(1, footTaps, "$name: the foot line doesn't open what's held")
        val footHeight = compose.onNodeWithTag(NEEDS_YOU_FOOT_TAG).fetchSemanticsNode().size.height
        val density = compose.onNodeWithTag(NEEDS_YOU_FOOT_TAG).fetchSemanticsNode().layoutInfo.density.density
        if (footHeight < (48 * density).toInt()) fail("$name: the foot line is under a 48 dp tap ($footHeight px)")
        assertFootGaps(name)

        tapHead(NeedsYouGroup.FYI)
        assertEquals(NeedsYouGroupRules.PAGE_SIZE, fyiRows(), "$name: FYI opened shows one page of five")
        if (!onScreen("1–5 of 7")) fail("$name: FYI's page line is missing")
        // Walk-through 2026-12-01 A20 (g2-needs-00 4): the page line once (the pager's), not in the head as well, and the
        // lead says what to do rather than what FYI already means; FYI opens on its first page and is shot there.
        val pageLines = ScreenShots.texts(compose).count { it.contains("1–5 of 7") }
        if (pageLines != 1) fail("$name: \"1–5 of 7\" shows $pageLines times, not once")
        if (onScreen("Nothing here needs a reply")) fail("$name: FYI's lead says what FYI means again")
        if (!onScreen(NeedsYouGroupRules.FYI_LEAD)) fail("$name: FYI's lead is missing")
        // FYI opened under To decide: its Clear all is outlined in the strong ink, Go through keeps the gold.
        assertOneGold(name, "Go through", NeedsYouLayoutRules.chips(1, ShotMessages.replies, fyi.size, ShotMailToAnswer.toAnswer).size + 3)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("needs-you", "groups-$name-fyi-open"))
        if (compose.onAllNodesWithTag(NEEDS_YOU_PAGER_TAG).fetchSemanticsNodes().isEmpty()) fail("$name: no pager under FYI")
        // Walk-through 2026-11-15 A20: the pager's ‹ › take the tap on a whole 48 × 48, not only their 32 dp circles.
        listOf("Next page", "Previous page").forEach { ScreenShots.assertTallTarget(compose, name, hasContentDescription(it), square = true) }
        compose.onAllNodes(hasContentDescription("Next page"))[0].performSemanticsAction(SemanticsActions.OnClick)
        turns()
        assertEquals(2, fyiRows(), "$name: › shows the last two")
        if (!onScreen("6–7 of 7")) fail("$name: the page line didn't move on")
        if (ScreenShots.texts(compose).count { it.contains("6–7 of 7") } != 1) fail("$name: \"6–7 of 7\" shows more than once")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("needs-you", "groups-$name-fyi-page-2"))

        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        // From the school (not drawn here) keeps its own state: open, as it starts.
        assertEquals(setOf(NeedsYouGroup.SCHOOL, NeedsYouGroup.DECIDE, NeedsYouGroup.MESSAGES, NeedsYouGroup.FYI), NeedsYouGroupStore.load(context),
            "$name: what he left open isn't kept")

        compose.onAllNodes(hasText(NeedsYouGroupRules.CLOSE_ALL))[0].performSemanticsAction(SemanticsActions.OnClick)
        turns()
        if (fyiRows() != 0) fail("$name: Close all left FYI open")
        if (onScreen("held for later")) fail("$name: the foot line shows with To decide closed")
        if (!onScreen(NeedsYouGroupRules.OPEN_ALL)) fail("$name: Close all didn't turn to Open all")
        assertEquals(setOf(NeedsYouGroup.SCHOOL), NeedsYouGroupStore.load(context), "$name: Close all isn't kept")
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun coverDark() = shoot("cover-dark")
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverLight() = shoot("cover-light", ThemeChoice.LIGHT)
}
