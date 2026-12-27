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
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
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
import os.meka.android.today.MailNeedsRowView
import os.meka.android.today.NEEDS_YOU_MAIL_LEAD_TAG
import os.meka.android.today.NEEDS_YOU_MAIL_ROW_TAG
import os.meka.android.today.NeedsYouGroupHeadView
import os.meka.android.today.NeedsYouGroupLead
import os.meka.android.today.NeedsYouMailRowView
import os.meka.android.today.NeedsYouPager
import os.meka.android.today.NeedsYouGroupBoxEnd
import os.meka.android.today.needsYouBoxPieces
import os.meka.android.today.MAIL_PAGER_START
import os.meka.android.today.NEEDS_YOU_BOX_END_TAG
import os.meka.android.today.NEEDS_YOU_PAGER_TAG
import os.meka.android.today.NEEDS_YOU_LEAD_END
import os.meka.core.domain.MailDraft
import os.meka.core.domain.MailMomentRules
import os.meka.core.domain.NeedsYouGroup
import os.meka.core.domain.NeedsYouGroupRules
import kotlin.test.assertEquals
import kotlin.test.fail

/**
 * Needs you grouped and folding, slice 2b on the folded Fold (`docs/design/needs-you/needs-you-grouped.dc.html`): Mail to
 * answer opened shows the ten-minute inbox as its lead line (Start · Not today), then thin rows (sender · time over the
 * subject, never the body) five a page with ‹ ›; a tap on a row unfolds Reply · Done · Task · More under it and a second
 * tap folds them away. Invented names (rule 13). Saved under `needs-you/`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class NeedsYouMailBoxScreensTest {
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    // Found and fixing week 5, A8: the same seven the Mail shots' phone holds, so its Life audit counts them too.
    private val subjects = ShotMailToAnswer.emails.map { it.subject }
    // Week 7, A3: Mail to answer's rows as the core builds them, the possible scam left out (it has its own box), so
    // the box lists the 6 the header and the chip count, not 7 with the scam among them.
    private val every = ShotMailToAnswer.answerRows()
    private var starts = 0
    private var notToday = 0
    private var done = 0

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
                var page by remember { mutableIntStateOf(0) }
                var openRows by remember { mutableStateOf(setOf<String>()) }
                val pg = NeedsYouGroupRules.page(every.size, page)
                Column(
                    Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen").verticalScroll(rememberScrollState())
                        .padding(horizontal = MekaSpace.gutter, vertical = MekaSpace.xl),
                    verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
                ) {
                    // Walk-through 2026-12-06 A13 (g1b 4): drawn in the box the way the list draws it (NeedsYouRoute's
                    // inBox pieces and the rounded foot), so the head, the ten-minute strip, the rows and the pager are
                    // one card; the shot drew them bare, the head's foot open over loose rows.
                    val box = needsYouBoxPieces()
                    NeedsYouGroupHeadView(
                        NeedsYouGroupRules.head(NeedsYouGroup.MAIL, every.size, NeedsYouGroupRules.mailPeek(true, every, null), true, pg), {},
                    )
                    NeedsYouGroupLead(NeedsYouGroupRules.mailLead(true, false)!!, NeedsYouGroupRules.MAIL_START, { starts++ },
                        box.inBox.testTag(NEEDS_YOU_MAIL_LEAD_TAG).padding(bottom = MekaSpace.xs), second = MailMomentRules.NOT_TODAY, onSecond = { notToday++ })
                    Column(box.inBox) {
                        pg.of(every).forEach { row ->
                            val open = row.id in openRows
                            NeedsYouMailRowView(NeedsYouGroupRules.mailRow(row), open) {
                                openRows = if (open) openRows - row.id else openRows + row.id
                            }
                            if (open) {
                                MailNeedsRowView(
                                    row, onDone = { done++ }, onTask = {}, onWaiting = {}, onSnooze = {},
                                    onDraft = { MailDraft(null, "") }, onSend = { _, _ -> }, head = false,
                                    // As the list passes it, so the shot shows "Read the whole email ›" where the app does.
                                    onRead = { error("the reader isn't opened in this shot") },
                                    modifier = Modifier.padding(start = MekaSpace.m, end = MekaSpace.m, bottom = MekaSpace.xs),
                                )
                            }
                        }
                        // As MailNeedsSection lays it: the arrows' taps bleed and the row's spare 8 dp sits over the pager.
                        val bleed = NeedsYouGroupRules.MAIL_PAGER_TAP_BLEEDS
                        if (pg.pages > 1) NeedsYouPager(pg, { page = it },
                            Modifier.padding(top = if (bleed) MekaSpace.xxs + MekaSpace.xs else MekaSpace.xxs, start = MAIL_PAGER_START), bleed = bleed)
                    }
                    NeedsYouGroupBoxEnd()
                }
            }
        }
        turns()
    }

    private fun bounds(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    /**
     * Walk-through 2026-12-06 A13 (g1b 4): Mail to answer is one card. The box's rounded foot closes it under the pager,
     * the ten-minute strip sits inside the box as wide as the rows' card (not as wide as the head), its gold pill keeps
     * [NEEDS_YOU_LEAD_END] from the strip's edge, and "1–5 of 7" starts on the senders' text line.
     */
    private fun oneCard(name: String) {
        val d = compose.onNodeWithTag("screen").fetchSemanticsNode().layoutInfo.density.density
        val head = bounds(os.meka.android.today.NEEDS_YOU_GROUP_TAG)
        val lead = bounds(NEEDS_YOU_MAIL_LEAD_TAG)
        val pager = bounds(NEEDS_YOU_PAGER_TAG)
        val foot = bounds(NEEDS_YOU_BOX_END_TAG)
        if (foot.top < pager.bottom) fail("$name: the box's foot isn't under the pager")
        if (foot.left > head.left + 1 || foot.right < head.right - 1) fail("$name: the box's foot isn't as wide as its head")
        if (lead.left <= head.left + 1 || lead.right >= head.right - 1) fail("$name: the ten-minute strip runs out to the box's edges")
        val start = compose.onAllNodes(hasText(NeedsYouGroupRules.MAIL_START), useUnmergedTree = true).fetchSemanticsNodes()
            .first().boundsInRoot
        // The pill's words sit inside a 32 dp pill padded 16 dp; the pill keeps the lead's end inset from the strip's edge.
        val gap = (lead.right - start.right) / d
        val want = NEEDS_YOU_LEAD_END.value + 16f
        if (kotlin.math.abs(gap - want) > 2f) fail("$name: Start's pill sits ${gap - 16f} dp from the strip's edge, not ${NEEDS_YOU_LEAD_END.value}")
        val label = compose.onAllNodes(hasText("1–5 of ${ShotMailToAnswer.toAnswer}"), useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot
        val sender = compose.onAllNodes(hasText(NeedsYouGroupRules.mailRow(every[0]).from), useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot
        if (kotlin.math.abs(label.left - sender.left) / d > 1f) fail("$name: the page line starts ${(label.left - sender.left) / d} dp off the senders' text line")
    }

    /**
     * Walk-through 2026-12-20 A10 (g02 13): no band under the pager. Its 32 dp arrows stood in a 48 dp row, so about
     * 32 dp sat under the circles (40 dp under "1–5 of 6") to the box's edge; their taps now bleed, so the circles sit
     * NeedsYouGroupRules.MAIL_PAGER_GAP_DP from the last email's subject above and from the box's edge below.
     */
    private fun pagerGaps(name: String) {
        val d = compose.onNodeWithTag("screen").fetchSemanticsNode().layoutInfo.density.density
        // The arrow's node is its 48 dp tap; the drawn 32 dp circle sits 8 dp inside it.
        val arrow = compose.onAllNodes(hasContentDescription("Next page"), useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot
        val inset = 8f * d
        val circleTop = arrow.top + inset
        val circleBottom = arrow.bottom - inset
        val lastSubject = compose.onAllNodes(hasText(every[NeedsYouGroupRules.PAGE_SIZE - 1].subject), useUnmergedTree = true)
            .fetchSemanticsNodes().minBy { it.boundsInRoot.height }.boundsInRoot
        val edge = bounds(NEEDS_YOU_BOX_END_TAG).bottom
        val over = (circleTop - lastSubject.bottom) / d
        val under = (edge - circleBottom) / d
        val want = NeedsYouGroupRules.MAIL_PAGER_GAP_DP
        if (kotlin.math.abs(under - want) > 3 || kotlin.math.abs(over - under) > 6)
            fail("$name: the pager sits in a band: ${over.toInt()} dp over its arrows, ${under.toInt()} dp under them, not about $want each")
    }

    /**
     * Walk-through 2026-12-06 A13 (g1b 4): the open row had about 33 dp of dead space between its subject and Reply ·
     * Done · Task · More. The answers now sit straight under the thin row (its own 8 dp foot, then the pills' 48 dp taps)
     * and "Read the whole email ›" under them, never between.
     */
    private fun noDeadSpace(name: String) {
        val d = compose.onNodeWithTag("screen").fetchSemanticsNode().layoutInfo.density.density
        val subject = compose.onAllNodes(hasText(every[0].subject), useUnmergedTree = true).fetchSemanticsNodes().first().boundsInRoot
        val answers = bounds("mail-answers-${every[0].id}")
        val read = bounds("mail-read-${every[0].id}")
        val gap = (answers.top - subject.bottom) / d
        if (gap > MAX_GAP_DP) fail("$name: ${gap.toInt()} dp between the open row's subject and its answers (at most $MAX_GAP_DP)")
        if (read.top < answers.bottom - 1) fail("$name: Read the whole email sits above the answers, not under them")
    }

    /**
     * Found and fixing, week 9, A15 (g01 2, g02 2): the opened row's Reply, Done, Task, ⋯ More and "Read the whole
     * email ›" are never gold (they wore the accent beside the box's gold Start); each is marked and checked.
     */
    private fun openRowInInk(name: String) {
        fun marked(gold: Boolean) = compose.onAllNodes(SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, gold), useUnmergedTree = true).fetchSemanticsNodes()
        val answers = bounds("mail-answers-${every[0].id}")
        val read = bounds("mail-read-${every[0].id}")
        val gold = marked(true)
        // The box's Start is the page's one gold; nothing under the open row is.
        if (gold.size > 1) fail("$name: ${gold.size} gold things with a row open, not just the box's Start")
        gold.forEach { n ->
            val b = n.boundsInRoot
            if (b.overlaps(answers) || b.overlaps(read)) fail("$name: one of the open row's answers, More or Read the whole email is gold")
        }
        // Reply, Done, Task, ⋯ More and the read line are all marked, so an unmarked row can't pass.
        val checked = marked(false).count { it.boundsInRoot.overlaps(answers) || it.boundsInRoot.overlaps(read) }
        if (checked < 5) fail("$name: only $checked of the open row's answers checked for gold")
    }

    private fun onScreen(text: String) = ScreenShots.texts(compose).any { os.meka.core.domain.DotBreak.plain(it).contains(os.meka.core.domain.DateGlue.plain(text)) }
    private val mailRow = SemanticsMatcher("a thin mail row") { n ->
        n.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("$NEEDS_YOU_MAIL_ROW_TAG-") == true
    }
    private fun rows() = compose.onAllNodes(mailRow, useUnmergedTree = true).fetchSemanticsNodes().size
    private fun tapRow(id: String) {
        compose.onNodeWithTag("$NEEDS_YOU_MAIL_ROW_TAG-$id", useUnmergedTree = true).performSemanticsAction(SemanticsActions.OnClick)
        turns()
    }

    private fun shoot(name: String, theme: ThemeChoice = ThemeChoice.DARK) {
        draw(theme)
        if (!onScreen("Ten-minute inbox · one at a time")) fail("$name: the ten-minute inbox isn't the box's lead line")
        // Walk-through 2026-11-22, A22 (g2-needs-00 9): the lead is laid at its dot, never "Ten-minute / inbox · one at a time".
        if (compose.onAllNodes(androidx.compose.ui.test.hasTestTag(os.meka.android.today.NEEDS_YOU_GROUP_LEAD_LINE_TAG), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
            fail("$name: the lead line isn't laid at its dot")
        ScreenShots.assertNoDotEndingALine(compose, name, listOf("Ten-minute inbox · one at a time"))
        ScreenShots.assertNoDotStartingALine(compose, name, listOf("Ten-minute inbox · one at a time"))
        ScreenShots.assertNoLoneWords(compose, name, listOf("Ten-minute inbox · one at a time"))
        if (!onScreen("1–5 of ${ShotMailToAnswer.toAnswer}")) fail("$name: the pager doesn't say which page")
        // Walk-through 2026-12-01 A20: the page line once, in the pager at the foot, not in the box's head as well.
        if (ScreenShots.texts(compose).count { it.contains("1–5 of ${ShotMailToAnswer.toAnswer}") } != 1) fail("$name: the page line shows twice")
        assertEquals(NeedsYouGroupRules.PAGE_SIZE, rows(), "$name: Mail to answer shows one page of five")
        if (onScreen("card ending")) fail("$name: a thin row shows the email's body")
        if (onScreen("Possible scam") || onScreen("PayPal")) fail("$name: the possible scam is listed among the mail to answer")
        if (onScreen("Reply")) fail("$name: a row's answers show before it is tapped")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("needs-you", "mail-box-$name"))
        oneCard(name)
        pagerGaps(name)
        // Walk-through 2026-12-01 A21: Start, Not today and the pager's ‹ › take a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, "mail-box-$name", everyTap = true)
        val row = compose.onNodeWithTag("$NEEDS_YOU_MAIL_ROW_TAG-m0", useUnmergedTree = true).fetchSemanticsNode()
        if (row.size.height < (52 * row.layoutInfo.density.density).toInt()) fail("$name: a mail row is under a 52 dp tap")

        // Walk-through 2026-12-20 A14 (g01 10): Not today is a pill beside Start, not bare words.
        if (compose.onAllNodes(hasText(MailMomentRules.NOT_TODAY) and hasTestTag(os.meka.android.today.TEXT_ACTION_PILL_TAG)).fetchSemanticsNodes().isEmpty())
            fail("$name: Not today is bare words, not a pill")
        compose.onAllNodes(hasText(NeedsYouGroupRules.MAIL_START))[0].performSemanticsAction(SemanticsActions.OnClick)
        compose.onAllNodes(hasText(MailMomentRules.NOT_TODAY))[0].performSemanticsAction(SemanticsActions.OnClick)
        turns()
        assertEquals(1, starts, "$name: Start didn't start the ten-minute inbox")
        assertEquals(1, notToday, "$name: Not today wasn't offered")

        tapRow("m0")
        if (!onScreen("Reply") || !onScreen("Done") || !onScreen("Task")) fail("$name: a tapped row doesn't unfold Reply · Done · Task")
        if (!onScreen("More")) fail("$name: More is missing under a tapped row")
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("needs-you", "mail-box-$name-open"))
        noDeadSpace(name)
        openRowInInk(name)
        // Reply · Done · Task · More under the open row, each a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, "mail-box-$name-open", everyTap = true)
        compose.onAllNodes(hasContentDescription("archive ${subjects[0]}", substring = true))[0].performSemanticsAction(SemanticsActions.OnClick)
        turns()
        assertEquals(1, done, "$name: Done under the row didn't answer that email")
        tapRow("m0")
        if (onScreen("Reply")) fail("$name: a second tap didn't fold the answers away")

        compose.onAllNodes(hasContentDescription("Next page"))[0].performSemanticsAction(SemanticsActions.OnClick)
        turns()
        assertEquals(ShotMailToAnswer.toAnswer - NeedsYouGroupRules.PAGE_SIZE, rows(), "$name: › shows the last email")
        val last = NeedsYouGroupRules.page(ShotMailToAnswer.toAnswer, 1).label
        if (!onScreen(last)) fail("$name: the page line didn't move on to $last")
    }

    /**
     * Found and fixing, week 9, A15 slice 2 (g01 2, g02 2): an opened row's lines to read (the note, a real company's
     * "log in yourself", the Business chip, "Asks to meet", the picked time, "Needs a reply · …", "+ 2 linked") are
     * never gold: each is marked and none is lit, under a thin row and on the full row.
     */
    private fun infoLinesInInk(theme: ThemeChoice, name: String) {
        ThemeChoice.save(ApplicationProvider.getApplicationContext<ShotApplication>(), theme)
        compose.mainClock.autoAdvance = false
        // Found and fixing week 10, A2 (g02 1): the shot read as broken. The thin row stood bare with no sender (it is
        // now drawn in the box under its thin row, as the list draws it, Riley's lunch email asking to meet), and the full
        // row (the council's email, from the Business account) says Business on its line, its picked time names its
        // sender in MeetingPickRules' own words ("Sam picked Fri 23 Oct, 12:30–13:30 · one of the times you offered").
        val base = every[0]
        val thin = base.copy(
            id = "info-thin", note = "example.com/a-link", warning = "Log in to your account yourself, not from the email",
            asksToMeet = true, wants = "Asks if you can come on Saturday", linkedLine = "+ 2 linked · same thread",
        )
        val cal = os.meka.core.domain.LocalCalendar.fixedOffset(3_600_000L)
        val friday = java.time.Instant.parse("2026-10-23T11:30:00Z").toEpochMilli()
        val slot = os.meka.core.domain.FreeSlot(friday, friday + 3_600_000L)
        val council = every.first { it.from == "Council" }
        val full = council.copy(
            id = "info-full", from = "Sam Carter", subject = "Re: Council tax review meeting", business = true,
            line = "${os.meka.core.domain.MailLabel.BUSINESS.label} · ${council.time}", spoken = "Sam Carter, Re: Council tax review meeting",
            pickedLine = os.meka.core.domain.MeetingPickRules.pickedLine("Sam Carter", slot, cal),
        )
        compose.setContent {
            MekaTheme {
                Column(
                    Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen").verticalScroll(rememberScrollState())
                        .padding(horizontal = MekaSpace.gutter, vertical = MekaSpace.xl),
                    verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
                ) {
                    val box = needsYouBoxPieces()
                    NeedsYouGroupHeadView(
                        NeedsYouGroupRules.head(NeedsYouGroup.MAIL, 1, NeedsYouGroupRules.mailPeek(true, listOf(thin), null), true, NeedsYouGroupRules.page(1, 0)), {},
                    )
                    Column(box.inBox) {
                        NeedsYouMailRowView(NeedsYouGroupRules.mailRow(thin), true) {}
                        MailNeedsRowView(
                            thin, onDone = {}, onTask = {}, onWaiting = {}, onSnooze = {},
                            onDraft = { MailDraft(null, "") }, onSend = { _, _ -> }, head = false,
                            modifier = Modifier.padding(start = MekaSpace.m, end = MekaSpace.m, bottom = MekaSpace.xs),
                        )
                    }
                    NeedsYouGroupBoxEnd()
                    MailNeedsRowView(
                        full, onDone = {}, onTask = {}, onWaiting = {}, onSnooze = {},
                        onDraft = { MailDraft(null, "") }, onSend = { _, _ -> }, head = true,
                        modifier = Modifier.padding(top = MekaSpace.m).testTag("info-full-row"),
                    )
                }
            }
        }
        turns()
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("needs-you", "mail-row-info-$name"))
        // The thin row has its sender; the Business row doesn't say Personal; the picked time names who picked it, with its date.
        if (compose.onAllNodes(hasText(NeedsYouGroupRules.mailRow(thin).from), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
            fail("$name: the thin row has no sender")
        if (compose.onAllNodes(hasText("Personal", substring = true) and androidx.compose.ui.test.hasAnyAncestor(hasTestTag("info-full-row")), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()) fail("$name: the Business row says Personal")
        val picked = full.pickedLine ?: ""
        if (!picked.startsWith("Sam picked Fri 23 Oct, ")) fail("$name: the picked line reads \"$picked\"")
        fun marked(gold: Boolean) = compose.onAllNodes(SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, gold), useUnmergedTree = true).fetchSemanticsNodes()
        val lit = marked(true)
        if (lit.isNotEmpty()) fail("$name: ${lit.size} gold things on the opened rows")
        // Note, caution, Asks to meet, Needs a reply, + 2 linked; Business and the picked time; plus each row's answers.
        val want = os.meka.core.domain.MailRowActionRules.infoLines(thin, false).size + os.meka.core.domain.MailRowActionRules.infoLines(full, true).size
        assertEquals(7, want, "$name: the rows don't carry every line to read")
        val lines = listOf("mail-note-info-thin", "mail-warning-info-thin", "mail-asks-to-meet", "mail-wants-info-thin", "mail-linked-info-thin", "mail-picked")
        lines.forEach { tag ->
            if (compose.onAllNodes(hasTestTag(tag) and SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, false), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
                fail("$name: $tag isn't marked for the gold check")
        }
        if (compose.onAllNodes(hasText(os.meka.core.domain.MailNeedsRules.BUSINESS_CHIP) and SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, false), useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
            fail("$name: the Business chip isn't marked for the gold check")
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun infoLinesDark() = infoLinesInInk(ThemeChoice.DARK, "cover-dark")
    @Test @Config(qualifiers = ScreenShots.COVER) fun infoLinesLight() = infoLinesInInk(ThemeChoice.LIGHT, "cover-light")

    @Test @Config(qualifiers = ScreenShots.COVER) fun coverDark() = shoot("cover-dark")
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverLight() = shoot("cover-light", ThemeChoice.LIGHT)

    private companion object {
        /** The thin row's 8 dp foot and a pixel of its 52 dp height to spare; before, 4 + 4 (+ the read line's 48) more. */
        const val MAX_GAP_DP = 12
    }
}
