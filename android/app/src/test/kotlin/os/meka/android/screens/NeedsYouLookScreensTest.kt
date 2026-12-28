package os.meka.android.screens

import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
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
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.ThemeChoice
import os.meka.android.today.NEEDS_YOU_FYI_CARD_TAG
import os.meka.android.today.NEEDS_YOU_ROW_TAG
import os.meka.android.today.NeedsYouChips
import os.meka.android.today.NeedsYouFyiRowView
import os.meka.android.today.NeedsYouHead
import os.meka.android.today.NeedsYouHeader
import os.meka.android.today.NeedsYouMessageRowView
import os.meka.core.domain.CaptureApp
import os.meka.core.domain.NeedsYouFilter
import os.meka.core.domain.NeedsYouLayoutRules
import os.meka.core.domain.People
import os.meka.core.domain.TriageCard
import os.meka.core.domain.TriageChatRules
import os.meka.core.domain.TriageLane
import kotlin.test.fail

/**
 * The approved Needs you look, slice 1 on the Fold (Meka 2026-11-09 22:33, `docs/design/needs-you/needs-you.dc.html`):
 * the header's counts, the chips, MESSAGES as one row per chat (the first open in place) and FYI as thin rows, from
 * invented chats (rule 13), on the cover and inner screens, Dark and Light. Saved under `needs-you/`. Each row's name,
 * gist and badge stay on one line; a tap on a row opens it and a second closes it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class NeedsYouLookScreensTest {
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private fun card(id: String, who: String, at: Long, gist: String, lane: TriageLane = TriageLane.FYI, group: String? = null): TriageCard {
        val time = "19:" + (at % 60).toString().padStart(2, '0')
        val from = if (group != null) "$who in $group · $time" else "$who · $time"
        return TriageCard(id, lane, People.key(ShotLife.sender(who)), from, gist, null, CaptureApp.WHATSAPP, group != null, at, "spoken", group)
    }

    // Walk-through 2026-12-20 A6 (g01 8): the groups shot's day of chats (ShotMessages), not an evening of its own
    // ("Morgan · 19:23" here beside "Lee · 14:40" there): Lee's lunch leads, the game testing group asks twice.
    private val chats = ShotMessages.chats

    private fun turns(ms: Long = 2_000L) {
        repeat((ms / 100).toInt()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
    }

    private fun draw(theme: ThemeChoice, chats: List<os.meka.core.domain.TriageChat> = this.chats) {
        ThemeChoice.save(ApplicationProvider.getApplicationContext<ShotApplication>(), theme)
        compose.mainClock.autoAdvance = false
        val messages = NeedsYouLayoutRules.messages(chats)
        val fyi = NeedsYouLayoutRules.fyi(chats)
        compose.setContent {
            MekaTheme {
                var open by remember { mutableStateOf<String?>(messages.first().key) }
                var filter by remember { mutableStateOf(NeedsYouFilter.ALL) }
                Column(
                    // Week 10 A8: seven FYI chats make the page taller than the open Fold, so it scrolls as the app's does.
                    Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = MekaSpace.gutter, vertical = MekaSpace.xl),
                    verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
                ) {
                    // A7 (walk-through 2026-11-15): nothing to decide and no mail on this page, so the header and chips
                    // count none (it said "2 to decide" and "Mail 12" over neither).
                    NeedsYouHeader(NeedsYouLayoutRules.subtitle(0, NeedsYouLayoutRules.replyCount(chats), fyi.size), fyi.isNotEmpty(), {})
                    NeedsYouChips(NeedsYouLayoutRules.chips(0, NeedsYouLayoutRules.replyCount(chats), fyi.size, 0), filter, { filter = it })
                    NeedsYouHead(NeedsYouLayoutRules.head(NeedsYouLayoutRules.MESSAGES_HEAD, messages.size))
                    messages.forEach { c ->
                        NeedsYouMessageRowView(NeedsYouLayoutRules.row(c), open == c.key, { open = if (open == c.key) null else c.key }) {
                            Text(c.cards.joinToString("\n") { it.gist }, style = MekaType.caption, color = Meka.colors.textSecondary,
                                modifier = Modifier.padding(MekaSpace.xs).testTag("open-body"))
                        }
                    }
                    NeedsYouHead(NeedsYouLayoutRules.head(NeedsYouLayoutRules.FYI_HEAD, fyi.size))
                    // Found and fixing week 10, A8 (g02 5): the shared day's seven FYI chats, five a page as the app
                    // pages them (NeedsYouGroupRules.page), so this page says "7 FYI" as the groups shot beside it.
                    val pg = os.meka.core.domain.NeedsYouGroupRules.page(fyi.size, 0)
                    pg.of(fyi).forEach { c -> NeedsYouFyiRowView(NeedsYouLayoutRules.fyiRow(c), {}, card = true) }
                    if (pg.pages > 1) os.meka.android.today.NeedsYouPager(pg, {})
                }
            }
        }
        turns()
    }

    private fun onScreen(text: String) = ScreenShots.texts(compose).any { os.meka.core.domain.DateGlue.plain(it).contains(os.meka.core.domain.DateGlue.plain(text)) }

    private fun shoot(name: String, theme: ThemeChoice = ThemeChoice.DARK) {
        draw(theme)
        val messages = NeedsYouLayoutRules.messages(chats)
        // The header's "to reply" is the badges' sum: Lee 1 + Game testing 2 + his wife 1 (A7: it said 3).
        if (ShotMessages.replies != 4) fail("$name: the shared day's chats wait on ${ShotMessages.replies} replies, not 4")
        if (!onScreen("4 to reply · 7 FYI")) fail("$name: the header's counts aren't shown")
        if (onScreen("to decide")) fail("$name: the header counts decisions the page doesn't show")
        if (!onScreen("Clear FYI")) fail("$name: Clear FYI is missing")
        listOf("All", "Decide", "Reply 4", "FYI 7", "Mail").forEach { if (!onScreen(it)) fail("$name: the $it chip is missing") }
        if (onScreen("Decide 2") || onScreen("Mail 12")) fail("$name: a chip counts what the page doesn't show")
        // A11: the last chip showed as an "M" at the cover's edge; every chip is whole now.
        ScreenShots.assertNotSliced(compose, name, listOf("All", "Decide", "Reply 4", "FYI 7", "Mail"))
        // The open row (Lee, the newest, as the groups shot leads) says its message once, in full under it, not also as
        // the row's preview.
        val samLine = ShotMessages.NEWEST_REPLY
        val samTimes = ScreenShots.texts(compose).count { it.contains(samLine) }
        if (samTimes != 1) fail("$name: the open row's message shows $samTimes times")
        messages.forEach { c -> if (!onScreen(c.title)) fail("$name: ${c.title}'s row is missing") }
        if (!onScreen("2 to reply") || !onScreen("1 to reply")) fail("$name: the badges aren't read")
        // The first page of the groups shot's FYI, newest first: Casey, Robin, Morgan, Kim, Jo, then "1–5 of 7".
        val firstPage = ShotMessages.fyiRows.take(os.meka.core.domain.NeedsYouGroupRules.PAGE_SIZE).map { it.who }
        if (firstPage.take(2) != listOf("Casey", "Robin")) fail("$name: the shared day's FYI doesn't lead with Casey and Robin: $firstPage")
        if (!onScreen("1–5 of 7")) fail("$name: FYI's page line is missing")
        assertFyiRowsAreCards(name, firstPage)
        val rows = messages.map { NeedsYouLayoutRules.row(it) }
        ScreenShots.assertEachOneLine(compose, name, rows.drop(1).map { it.line } + rows.map { it.badge })
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("needs-you", name))
    }

    /**
     * Walk-through 2026-11-22 A17 (g2a 16): "Casey · Thanked you…" and "Robin · Jokes the boys…" sat loose on the page
     * under the message cards. Each FYI row is its own card now, its name 16 dp in from the card's edge.
     */
    private fun assertFyiRowsAreCards(name: String, who: List<String>) {
        val cards = compose.onAllNodes(hasTestTag(NEEDS_YOU_FYI_CARD_TAG), useUnmergedTree = true).fetchSemanticsNodes().map { it.boundsInRoot }
        if (cards.size != who.size) fail("$name: ${cards.size} FYI cards for ${who.size} FYI rows")
        val px = compose.density.density
        who.forEach { w ->
            val word = compose.onAllNodes(hasText(w), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.boundsInRoot
                ?: fail("$name: $w's FYI row is missing")
            val card = cards.firstOrNull { it.left <= word.left && it.right >= word.right && it.top <= word.top && it.bottom >= word.bottom }
                ?: fail("$name: $w's FYI row isn't inside a card")
            val inset = (word.left - card.left) / px
            if (inset < 15f || inset > 17f) fail("$name: $w starts ${inset.toInt()} dp from its card's edge, not 16")
        }
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun coverDark() = shoot("cover-dark")
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverLight() = shoot("cover-light", ThemeChoice.LIGHT)
    @Test @Config(qualifiers = ScreenShots.INNER) fun innerDark() = shoot("inner-dark")

    /** Needs you bugs (2026-11-10): his own line never shows as a chat, and a lower-case name gets its capitals. */
    @Test @Config(qualifiers = ScreenShots.COVER)
    fun hisOwnLinesStayOutAndNamesGetCapitals() {
        draw(ThemeChoice.DARK, TriageChatRules.chats(listOf(
            card("m1", "Mato kano", 3, "Sent the photos from Saturday", TriageLane.NEEDS_REPLY),
            card("y1", "You", 5, "You asked whether it's the same tables"),
            card("q1", "Jo", 6, "Asks about the tables", TriageLane.NEEDS_REPLY, group = "Quiz night"),
            card("q2", "You", 8, "Says they are", group = "Quiz night"),
        )))
        if (!onScreen("Mato Kano")) fail("the name isn't shown with its capitals")
        if (onScreen("Mato kano")) fail("the name still shows WhatsApp's casing")
        if (onScreen("You asked") || onScreen("Says they are")) fail("his own message shows in Needs you")
        if (onScreen("Quiz night")) fail("a group whose last word is his still shows")
    }

    @Test @Config(qualifiers = ScreenShots.COVER)
    fun aTapOpensARowAndASecondClosesIt() {
        draw(ThemeChoice.DARK)
        // The newest chat needing a reply leads (Lee), open; its message shows inside it.
        if (!onScreen(ShotMessages.NEWEST_REPLY)) fail("the first row isn't open")
        compose.onAllNodesWithTag(NEEDS_YOU_ROW_TAG)[0].performSemanticsAction(SemanticsActions.OnClick)
        turns()
        if (compose.onAllNodesWithTag("open-body").fetchSemanticsNodes().isNotEmpty()) fail("a second tap didn't close the row")
        compose.onAllNodesWithTag(NEEDS_YOU_ROW_TAG)[1].performSemanticsAction(SemanticsActions.OnClick)
        turns()
        if (compose.onAllNodesWithTag("open-body").fetchSemanticsNodes().size != 1) fail("a tap didn't open the group's row")
    }
}
