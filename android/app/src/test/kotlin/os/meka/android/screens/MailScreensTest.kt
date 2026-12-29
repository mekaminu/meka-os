package os.meka.android.screens

import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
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
import os.meka.android.mail.MAIL_FOOT_TAG
import os.meka.android.mail.MAIL_REFRESH
import os.meka.android.mail.MailPane
import os.meka.android.notify.NOTIFY_CHOICE_ROW_TAG
import os.meka.android.notify.NOTIFY_CHOICE_SHEET_TAG
import os.meka.android.notify.NOTIFY_CHOICE_UNDER_TAG
import os.meka.core.domain.FollowUpWaitsRules
import os.meka.core.domain.LifePageRules
import os.meka.core.domain.MailChoiceRules
import os.meka.core.domain.MailPageRules
import os.meka.core.domain.MailFollowUpRules
import os.meka.core.domain.MailMomentTime
import os.meka.core.domain.MailWarrantyLevel
import os.meka.core.domain.MeetingPrepLead
import os.meka.core.domain.MeetingPrepRules
import os.meka.core.domain.LifeAuditReviewRules
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.MailAccountFacts
import os.meka.core.domain.MailAccountRules
import os.meka.core.domain.MailLabel
import os.meka.core.domain.MailLabelChoiceRules
import os.meka.core.domain.DateGlue
import os.meka.core.domain.DotBreak
import os.meka.core.domain.MailAccountsView
import os.meka.core.domain.MailAutopilotPanelRules
import os.meka.core.domain.CallChoiceRules
import os.meka.core.domain.MailAutoDraftRules
import os.meka.core.domain.MailProviders
import os.meka.core.facade.AccountsApi
import os.meka.core.facade.ConnectStart
import os.meka.core.facade.ConnectedAccount
import os.meka.core.facade.MekaCore
import os.meka.core.domain.EntityTypes
import os.meka.core.sync.HlcClock
import os.meka.core.sync.InMemoryReplicaStore
import os.meka.core.sync.Op
import os.meka.core.sync.InMemoryServerOpStore
import os.meka.core.sync.PullRequest
import os.meka.core.sync.PushRequest
import os.meka.core.sync.SyncService
import os.meka.core.sync.SyncTransport
import kotlin.random.Random
import kotlin.test.fail

/**
 * The quality gate, slice 31 (build plan: "the remaining screens' shots", Mail first): Ask → Settings → Mail when the
 * server can't be reached, with nothing connected, one Gmail sorted and tidied, and three accounts (one sorted, one whose
 * sign-in ended, one whose last check failed), each on the Fold's cover and inner screens, Dark (and the full one in
 * Light). Saved under `mail/` and read for nonsense, cut lines, broken words, split dates, times and numbers, a word left
 * alone and a line starting with a dot. Mail by hand: Autopilot's row opens its On · Off sheet and Off turns it off, the
 * row and Mail's note saying so, then Mark tidied mail as read the same way (walk-through week 5, A17);
 * Meeting prep's row opens its sheet and 30 min, then Off, save and close it; a Chase waits row opens its sheet and 2
 * weeks, then Back to usual, save and close it (walk-through week 5, A17).
 * Week 8, A15: no shot has the page's help open; by hand the ⓘ opens all of it and folds it away.
 * Talks to a stand-in server held in the test. Invented data only (rule 13): example.com addresses.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class MailScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London
    private val minute = 60_000L
    private val day = 24 * 60 * minute

    private companion object { const val SETTLE_MS = 3_000L }

    private enum class Fill { OFFLINE, EMPTY, ONE, MANY }

    /** Invented people with their own chase waits (rule 13). */
    private val waits = listOf(ShotLife.sender("Riley Hughes") to 7, ShotLife.sender("Jo Brown") to 1)

    /** Navilife's server, as far as Mail asks it: sync and the mail accounts (never a token). */
    private inner class Server(var mail: List<MailAccountFacts>) : SyncTransport, AccountsApi {
        val ops = InMemoryServerOpStore()
        val service = SyncService(ops)

        init {
            // Found and fixing week 5, A8: with mail connected, the phone holds the morning's seven emails to answer that
            // Needs you's Mail to answer shows ("1–5 of 7"), so the Life audit counts them instead of saying nothing needs him.
            if (mail.isNotEmpty()) {
                val clock = HlcClock("server", { now })
                var k = 0
                ShotMailToAnswer.serverItems(now).forEach { (id, fields) ->
                    fields.forEach { (f, v) -> ops.append(Op("srv${k++}", "hh", EntityTypes.MAIL_ITEM, id, f, v, clock.now(), emptyList(), "server")) }
                }
                // Found and fixing week 6, A5: today's tidy on Personal, the same 14 the Needs you tile counts
                // ([ShotMailTidied]), so the account doesn't say "nothing tidied today" under a tile of 14.
                ShotMailTidied.fields(now - 60 * minute, ShotMailTidied.promos(now, newestMinsAgo = 65)).forEach { (f, v) ->
                    ops.append(Op("srv${k++}", "hh", EntityTypes.MAIL_TIDY, "mt1", f, v, clock.now(), emptyList(), "server"))
                }
                // Walk-through week 5, A17: with three accounts, two people he set his own chase wait for, so Chase waits
                // has rows (each one card row opening its sheet, not a chip row).
                if (mail.size > 1) waits.forEach { (who, days) ->
                    MailFollowUpRules.waitFields(who, days, now - 3 * day).forEach { (f, v) ->
                        ops.append(Op("srv${k++}", "hh", EntityTypes.FOLLOW_UP_WAIT, MailFollowUpRules.waitId(who), f, v, clock.now(), emptyList(), "server"))
                    }
                }
            }
        }
        override suspend fun push(request: PushRequest) = service.push(request)
        override suspend fun pull(request: PullRequest) = service.pull(request)
        override suspend fun startConnect(provider: String, editing: Boolean): ConnectStart = ConnectStart.NotSetUp
        override suspend fun accounts(): List<ConnectedAccount> = emptyList()
        override suspend fun stopEditing(provider: String, email: String): List<ConnectedAccount> = emptyList()
        override suspend fun mailAccounts(): List<MailAccountFacts> = mail
        // A17: the Label row's sheet relabels an account as the server does.
        override suspend fun setMailLabel(provider: String, email: String, label: String): List<MailAccountFacts> {
            mail = mail.map { if (it.provider == provider && it.email == email) it.copy(label = label) else it }
            return mail
        }
    }

    private val personal = MailAccountFacts(
        MailProviders.GMAIL, "jordan@example.com", "ok", now - 4 * minute, "PERSONAL",
        // Week 6, A5: the inbox's "need you" is Needs you's seven to answer.
        sorted = mapOf("NEEDS_YOU" to ShotMailToAnswer.size, "FYI" to 8, "NEWSLETTER" to 30, "RECEIPT" to 4, "PROMO" to 12),
        wouldTidy = mapOf("NEWSLETTER" to 30, "RECEIPT" to 4, "ARCHIVE" to 12),
        inboxTotal = 1_240, inboxUnread = 86,
    )
    private val business = MailAccountFacts(MailProviders.GMAIL, "jordan.studio@example.com", "needs_reconnect", now - 2 * day, "BUSINESS")
    private val outlook = MailAccountFacts(MailProviders.OUTLOOK, "jordan.work@example.com", "error", now - 3 * 60 * minute, "OUTLOOK", why = "busy")

    private fun accounts(fill: Fill): List<MailAccountFacts> = when (fill) {
        Fill.OFFLINE, Fill.EMPTY -> emptyList()
        Fill.ONE -> listOf(personal)
        Fill.MANY -> listOf(personal, business, outlook)
    }

    private fun setUp(theme: ThemeChoice, fill: Fill): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        val server = if (fill == Fill.OFFLINE) null else Server(accounts(fill))
        val core = MekaCore(
            householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = server,
            secureRandom = Random(31), timeZone = { TimeZone.of("Europe/London") }, nowMs = { now },
        )
        context.useCoreForScreens(core)
        runBlocking {
            core.tick()
            if (server != null && !core.syncNow()) fail("the stand-in server didn't sync")
            core.tick()
        }
        return core
    }

    private fun show(core: MekaCore) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) { MailPane(core, onClose = {}) }
            }
        }
    }

    /**
     * Week 8, A15 (g7a 12, "Mail opens with a help paragraph; no ⓘ"): none of the help is open on the page, and each
     * paragraph stays behind the ⓘ, Chase waits' empty card saying only how it stands.
     */
    private fun assertNoHelp(name: String) {
        helpParagraphs.forEach { p ->
            val words = p.substringBefore('.')
            if (compose.onAllNodes(ScreenShots.plainText(words, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
                fail("$name: \"$words\" is open on the page; it belongs behind the ⓘ")
        }
    }

    private val helpParagraphs = listOf(MailAccountRules.HEADER, MailPageRules.ACCOUNTS_HELP, FollowUpWaitsRules.HELP)

    /** Works by hand (week 8, A15): the ⓘ opens the whole help, every paragraph of it, and folds it away again. */
    private fun helpByHand(core: MekaCore, name: String) {
        val words = MailPageRules.info(runBlocking { core.mailAccounts() })
        helpParagraphs.forEach { if (it !in words) fail("$name: the ⓘ leaves out \"$it\"") }
        fun open() = compose.onAllNodes(ScreenShots.plainText(words), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        tapSaid(name, LifePageRules.INFO_LABEL)
        until { open() }
        if (!open()) fail("$name: the ⓘ didn't open the help")
        turns(1_000)
        ScreenShots.reshootAfterHand(compose, "mail", name)
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertNoLoneWords(compose, name, listOf(words))
        ScreenShots.assertNumbersWhole(compose, name)
        tapSaid(name, LifePageRules.INFO_LABEL)
        until { !open() }
        assertNoHelp(name)
    }

    /** Runs the main looper and the frames by turns (the pane reads the accounts on a lifecycle post). */
    private fun turns(ms: Long = SETTLE_MS) {
        repeat((ms / 100).toInt()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
    }

    /** Every descriptive line Mail draws through [LoneWordGlue.kept]. */
    private fun lines(v: MailAccountsView): List<String> =
        listOfNotNull(v.emptyLine, v.toConnect, v.repliesLine) +
            v.rows.flatMap { listOfNotNull(it.line, it.sortedLine, it.tidyLine) } +
            listOfNotNull(v.autopilot?.title, v.autopilot?.markReadTitle, v.autopilot?.readerReadTitle)

    /** Lines [text] takes as laid out (its first drawn node), or null when it isn't drawn. */
    private fun lineCount(text: String): Int? =
        compose.onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.let { n ->
            val results = mutableListOf<TextLayoutResult>()
            n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
            results.firstOrNull()?.lineCount
        }

    /**
     * Walk-through week 5, A17 (mail finding g2b 12): each switch is one row reading what's in force ("Autopilot" · "On"),
     * with no Turn off / Turn on pill, no How it works or Hide, and none of the old short or full lines on the page.
     */
    private fun switchRows(name: String, v: MailAccountsView) {
        val p = v.autopilot ?: return
        val r = MailAutopilotPanelRules
        listOf(r.TURN_OFF, r.TURN_ON, r.HOW_IT_WORKS, r.HIDE_HOW).forEach {
            if (compose.onAllNodes(hasText(it) and hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
                fail("$name: a \"$it\" on Mail's switches; each is a row opening its sheet")
        }
        listOf(r.ON_SHORT, r.OFF_SHORT, r.ON_LINE, r.OFF_LINE, r.MARK_READ_ON_SHORT, r.MARK_READ_OFF_SHORT, r.MARK_READ_ON_LINE,
            r.MARK_READ_OFF_LINE, r.READER_READ_ON_SHORT, r.READER_READ_OFF_SHORT, r.READER_READ_ON_LINE, r.READER_READ_OFF_LINE).forEach {
            if (ScreenShots.anyOnScreen(compose, listOf(it, LoneWordGlue.kept(it)))) fail("$name: the switch card's line \"$it\" is still drawn")
        }
        MailChoiceRules.SWITCHES.forEach { key ->
            val row = MailChoiceRules.switchRow(key, p)!!
            if (compose.onAllNodes(hasContentDescription(row.spoken)).fetchSemanticsNodes().isEmpty())
                fail("$name: no \"${row.title}\" row reading \"${row.value}\"")
        }
        // Week 10 A7 slice 12 (g03 8): the row's title breaks before its clause, never "Mark an email read when / I open it"
        // (the open Fold's settings sit in their own pane, not always drawn in the shot).
        ScreenShots.assertWholeOnALine(compose, name, listOf("Mark an email read", "when I open it"), mustShow = name.startsWith("cover"))
    }

    private fun mail(name: String, fill: Fill, theme: ThemeChoice = ThemeChoice.DARK, below: Boolean = true): MekaCore {
        val core = setUp(theme, fill)
        show(core)
        turns()
        compose.waitForIdle()
        // Reading the accounts here can land the screen's own read too: let it draw before the shot and the checks
        // (slice 33: the inner shot was taken before it, still drawing its first read).
        val v = if (fill == Fill.OFFLINE) null else runBlocking { core.mailAccounts() } ?: fail("$name: Mail never read the accounts")
        if (v != null) {
            turns()
            compose.waitForIdle()
        }
        // Shot first, so a failing screen is still in the `fold-screens` artifact to look at.
        val top = File(ScreenShots.path("mail", name))
        compose.onNodeWithTag("screen").captureRoboImage(top.path)
        // Walk-through A20 ("mail one = many"): One's accounts and Still to connect sit below the switches, so with none of
        // them on screen its top is Many's top byte for byte; then only its -below shot is kept (once the test passes).
        val topIsMany = fill == Fill.ONE && v != null &&
            !ScreenShots.anyOnScreen(compose, v.rows.map { it.title } + v.connects.map { it.label } + listOfNotNull(v.toConnect))
        ScreenShots.assertSensible(compose, name)
        // Walk-through 2026-12-01 A21: every link, pill, tick and pager circle takes a whole 48 dp tap.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertDatesWhole(compose, name)
        ScreenShots.assertClocksWhole(compose, name)
        ScreenShots.assertNumbersWhole(compose, name)
        ScreenShots.assertShows(compose, name, MailAccountRules.TITLE)
        assertNoHelp(name)
        // Week 8, A13 (g7a 8): Refresh sits level with Close at the top, not as bare text under the last card.
        val close = compose.onAllNodes(hasText("Close") and hasClickAction()).fetchSemanticsNodes().first().boundsInRoot
        val refresh = compose.onAllNodes(hasText(MAIL_REFRESH) and hasClickAction()).fetchSemanticsNodes().singleOrNull()?.boundsInRoot
            ?: fail("$name: not one Refresh on the page")
        if (kotlin.math.abs(close.center.y - refresh.center.y) > 2f) fail("$name: Refresh isn't level with Close")
        ScreenShots.assertPills(compose, name, listOf(MAIL_REFRESH))
        if (v == null) {
            // Week 9, A7 (g02 5): offline is one card, its line and a Try again inside it, not a loose red sentence.
            ScreenShots.assertShows(compose, name, MailAccountRules.OFFLINE_CARD)
            if (ScreenShots.anyOnScreen(compose, listOf(MailAccountRules.OFFLINE))) fail("$name: the loose offline sentence is back")
            val line = compose.onAllNodes(ScreenShots.plainText(MailAccountRules.OFFLINE_CARD), useUnmergedTree = true).fetchSemanticsNodes().single().boundsInRoot
            val tryAgain = compose.onAllNodes(hasText(MailAccountRules.TRY_AGAIN) and hasClickAction()).fetchSemanticsNodes().singleOrNull()?.boundsInRoot
                ?: fail("$name: no Try again on the offline page")
            if (tryAgain.top < line.bottom) fail("$name: Try again isn't under the offline line")
            if (tryAgain.top - line.bottom > 40f * compose.density.density) fail("$name: Try again isn't in the offline line's card")
            return core
        }
        val lines = lines(v)
        ScreenShots.assertNoLoneWords(compose, name, lines)
        ScreenShots.assertNoDotStartingALine(compose, name, lines)
        // Titles ("Personal · Gmail"), the buttons and the label chips each on one line.
        ScreenShots.assertEachOneLine(
            compose, name,
            v.rows.map { it.title } + v.connects.map { it.label } + listOf("Reconnect", MailAccountRules.DISCONNECT),
        )
        ScreenShots.assertReadable(compose, name, v.rows.map { it.title }, mustShow = false)
        switchRows(name, v)
        noChoiceChips(name, core)
        waitsCardTight(name, core)
        // Found and fixing week 5, A8: the Life audit counts the emails Needs you lists (its own rule), never the all-clear
        // over them.
        if (fill == Fill.ONE || fill == Fill.MANY) {
            val audit = runBlocking { core.lifeAuditReview() } ?: fail("$name: no Life audit with mail connected")
            // Week 7, A3: the audit counts what Needs you lists to answer, the possible scam left out (6, not 7).
            val onYou = "${ShotMailToAnswer.toAnswer} emails waiting on you"
            if (onYou !in audit.summary) fail("$name: the Life audit reads \"${audit.summary}\" while Needs you lists ${ShotMailToAnswer.toAnswer} to answer")
            if (ScreenShots.anyOnScreen(compose, listOf(LifeAuditReviewRules.CLEAR, LoneWordGlue.kept(LifeAuditReviewRules.CLEAR))))
                fail("$name: \"${LifeAuditReviewRules.CLEAR}\" beside ${ShotMailToAnswer.size} emails to answer")
        }
        // Found and fixing week 6, A5: with seven to answer, never "No emails waiting on you ✓" above the audit's 7;
        // the account counts today's 14 tidied and its 7 that need him. Week 7, A2: the audit's card counts the 7, so
        // no line over it says "None of the 7 needs a reply" (it read as the opposite of the card and the account).
        if (fill == Fill.ONE || fill == Fill.MANY) {
            if (ScreenShots.anyOnScreen(compose, listOf(LoneWordGlue.kept(MailAutoDraftRules.NONE_WAITING), MailAutoDraftRules.NONE_WAITING)))
                fail("$name: \"${MailAutoDraftRules.NONE_WAITING}\" over ${ShotMailToAnswer.size} emails to answer")
            val summary = runBlocking { core.lifeAuditReview() }?.summary
            MailAutoDraftRules.shownLine(v.repliesLine, summary)?.let { fail("$name: \"$it\" drawn over the audit's \"$summary\"") }
            if (ScreenShots.anyOnScreen(compose, listOf("None of the ${ShotMailToAnswer.size} needs a reply", "none needs a reply")))
                fail("$name: says none needs a reply over ${ShotMailToAnswer.size} waiting on him")
            val tidy = v.rows.first { it.label == MailLabel.PERSONAL }.tidyLine.orEmpty()
            if ("nothing tidied today" in tidy || (tidy.startsWith("Autopilot · on") && "tidied ${ShotMailTidied.TOTAL} today" !in tidy))
                fail("$name: Personal reads \"$tidy\" under a Needs you tile of ${ShotMailTidied.TOTAL} tidied")
            // Found and fixing week 8, A4 (g7a 1): Personal's "need you" leaves the possible scam out, as the audit does
            // ("7 need you" over "6 emails waiting on you").
            val sorted = v.rows.first { it.label == MailLabel.PERSONAL }.sortedLine.orEmpty()
            Regex("(\\d+) need you").find(sorted)?.groupValues?.get(1)?.toInt()?.let { n ->
                if (n > ShotMailToAnswer.toAnswer) fail("$name: Personal says \"$n need you\" over the audit's ${ShotMailToAnswer.toAnswer} waiting")
            }
        }
        // Found and fixing week 4, A16: the all-clear is said once, not "No emails waiting on you ✓" over the life
        // audit's "Nothing needs you from 60 days of mail ✓".
        if (ScreenShots.anyOnScreen(compose, listOf(LifeAuditReviewRules.CLEAR)) &&
            ScreenShots.anyOnScreen(compose, listOf(LoneWordGlue.kept(MailAutoDraftRules.NONE_WAITING), MailAutoDraftRules.NONE_WAITING))
        ) fail("$name: says nothing waits on him twice")
        // Walk-through 2026-12-01 A16: never two filled gold Connect bars. Nothing connected: Connect Gmail is gold and
        // Connect Outlook outlined; with an account connected, both are outlined.
        val connectGold = compose.onAllNodes(SemanticsMatcher.keyIsDefined(os.meka.android.mail.MailConnectGoldKey), useUnmergedTree = true)
            .fetchSemanticsNodes().map { it.config[os.meka.android.mail.MailConnectGoldKey] }
        if (connectGold.count { it } > 1) fail("$name: ${connectGold.count { it }} gold Connect buttons")
        if (fill == Fill.EMPTY && connectGold != listOf(true, false)) fail("$name: the Connects read $connectGold, not Gmail gold and Outlook outlined")
        if (fill != Fill.EMPTY && connectGold.any { it }) fail("$name: a Connect is gold with an account connected")
        // Walk-through 2026-12-06 A15 (mail finding 7): Close, Review, Undo, Reconnect, both Connects and Refresh were all
        // gold. The page now keeps one gold, its lead (the first Connect with nothing connected, else the first ended
        // sign-in's Reconnect, else a clean-up's Approve), and every other action is marked and drawn in the strong ink.
        val gold = compose.onAllNodes(SemanticsMatcher.expectValue(os.meka.android.ask.LitGoldKey, true), useUnmergedTree = true)
            .fetchSemanticsNodes().size
        val wantGold = os.meka.core.domain.MailPageGold.goldCount(v)
        if (gold != wantGold) fail("$name: $gold gold things, not the page's $wantGold lead")
        if (fill == Fill.MANY && os.meka.core.domain.MailPageGold.leadKind(v) != os.meka.core.domain.MailPageGold.RECONNECT)
            fail("$name: the ended sign-in's Reconnect doesn't lead the page")
        val marked = compose.onAllNodes(SemanticsMatcher.keyIsDefined(os.meka.android.ask.LitGoldKey), useUnmergedTree = true)
            .fetchSemanticsNodes().size
        if (marked < 3) fail("$name: only $marked things checked for gold")
        when (fill) {
            Fill.EMPTY -> {
                if (v.rows.isNotEmpty() || v.autopilot != null) fail("$name: $v with nothing connected")
                ScreenShots.assertShows(compose, name, LoneWordGlue.kept(MailAccountRules.EMPTY))
                v.connects.forEach { ScreenShots.assertShows(compose, name, it.label) }
                // Found and fixing week 5, A13: the line and its buttons are one card, the buttons straight under the line
                // (not past the page's other cards), each drawn once.
                val lineBottom = compose.onNode(hasText(LoneWordGlue.kept(MailAccountRules.EMPTY)), useUnmergedTree = true)
                    .fetchSemanticsNode().boundsInRoot.bottom
                v.connects.forEachIndexed { i, c ->
                    val nodes = compose.onAllNodes(hasText(c.label), useUnmergedTree = true).fetchSemanticsNodes()
                    if (nodes.size != 1) fail("$name: \"${c.label}\" is drawn ${nodes.size} times")
                    val gap = nodes[0].boundsInRoot.top - lineBottom
                    val most = (i + 1) * 80 * compose.density.density
                    if (gap < 0 || gap > most) fail("$name: \"${c.label}\" sits ${gap / compose.density.density} dp under the empty line, not in its card")
                }
            }
            Fill.ONE -> {
                val row = v.rows.singleOrNull() ?: fail("$name: ${v.rows.size} rows for one account")
                if (row.sortedLine == null) fail("$name: a sorted inbox says nothing about it")
                ScreenShots.assertShows(compose, name, LoneWordGlue.kept(row.line))
                ScreenShots.assertShows(compose, name, "Still to connect")
                assertConnectInCard(name, v)
            }
            Fill.MANY -> {
                if (v.rows.size != 3) fail("$name: ${v.rows.size} rows for three accounts")
                if (v.toConnect != null) fail("$name: all three connected, yet \"${v.toConnect}\"")
                assertConnectInCard(name, v)
                val ended = v.rows.first { it.email == business.email }
                if (!ended.needsReconnect) fail("$name: an ended sign-in doesn't offer Reconnect")
                ScreenShots.assertShows(compose, name, "Reconnect")
                // A failed check says why, not the catch-all.
                val failed = v.rows.first { it.email == outlook.email }
                if (failed.line.startsWith("Couldn't reach it last time")) fail("$name: a busy check reads \"${failed.line}\"")
                // Personal first, then Business, then Outlook.
                if (v.rows.map { it.email } != listOf(personal.email, business.email, outlook.email)) fail("$name: order ${v.rows.map { it.title }}")
            }
            Fill.OFFLINE -> Unit
        }
        tidiesWhole(name, v)
        // Walk-through A15: One, Many and by-hand shot the same top of the screen (the switches; the accounts sit below
        // them), so the end of the page gets its own shot, which must differ from every other.
        val last = if (fill == Fill.ONE || fill == Fill.MANY) v.connects.lastOrNull()?.label ?: v.rows.last().title else null
        val shotBelow = below && last != null && ScreenShots.shootBelow(compose, "mail", name, last, settle = { turns(1_000) })
        // The whole page on screen from the start (nothing to scroll): the top is One's only shot, and it shows the end.
        if (topIsMany && shotBelow) top.delete()
        return core
    }

    /**
     * Week 9 A11 (g02 7): with an account connected, "Still to connect…" and every Connect pill sit inside one raised
     * card, 16 dp in from its edges, never loose under the accounts; with nothing to put in it there's no card.
     */
    private fun assertConnectInCard(name: String, v: os.meka.core.domain.MailAccountsView) {
        val cards = compose.onAllNodes(hasTestTag(os.meka.android.mail.MAIL_CONNECT_CARD_TAG), useUnmergedTree = true).fetchSemanticsNodes()
        if (!MailAccountRules.connectCardShown(v)) {
            if (cards.isNotEmpty()) fail("$name: a still-to-connect card with nothing to put in it")
            return
        }
        val card = cards.singleOrNull()?.let(::unclipped) ?: fail("$name: ${cards.size} still-to-connect cards")
        val inset = 16 * compose.density.density - 1f
        val inside = { b: androidx.compose.ui.geometry.Rect ->
            b.left >= card.left + inset && b.top >= card.top + inset && b.right <= card.right - inset && b.bottom <= card.bottom - inset
        }
        v.toConnect?.let {
            val line = compose.onNode(hasTestTag("mail-to-connect"), useUnmergedTree = true).fetchSemanticsNode().let(::unclipped)
            if (!inside(line)) fail("$name: \"$it\" ($line) isn't inside its card ($card)")
        }
        v.connects.forEach { c ->
            val nodes = compose.onAllNodes(hasText(c.label), useUnmergedTree = true).fetchSemanticsNodes()
            if (nodes.size != 1) fail("$name: \"${c.label}\" is drawn ${nodes.size} times")
            if (!inside(unclipped(nodes[0]))) fail("$name: \"${c.label}\" (${unclipped(nodes[0])}) isn't inside the card ($card)")
        }
    }

    /** A node's place on the page, not clipped by the scroll's viewport (the card sits below the fold on the cover). */
    private fun unclipped(n: androidx.compose.ui.semantics.SemanticsNode): androidx.compose.ui.geometry.Rect =
        androidx.compose.ui.geometry.Rect(n.positionInRoot, androidx.compose.ui.geometry.Size(n.size.width.toFloat(), n.size.height.toFloat()))

    /**
     * Found and fixing week 9, A5 (g02 4): a tidy's what-moved line read "… archived · 2 / junk emails → Trash" with Undo
     * half way down it. Each line wraps only between its parts (never a count without its noun), and Undo sits level
     * with the tidy's headline, not down the lines under it.
     */
    private fun tidiesWhole(name: String, v: MailAccountsView) {
        val details = v.rows.flatMap { r -> r.tidies.mapNotNull { it.detail } }
        if (details.isEmpty()) return
        ScreenShots.assertPartsWhole(compose, name, details)
        compose.onAllNodesWithTag(os.meka.android.mail.MAIL_TIDY_DETAIL_TAG, useUnmergedTree = true).fetchSemanticsNodes().forEach { n ->
            val results = mutableListOf<TextLayoutResult>()
            n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
            val r = results.firstOrNull() ?: return@forEach
            val text = r.layoutInput.text.text
            // Found and fixing week 10, A6 (g03 1): the open Fold's log read as if its parts ran together with no "·". Each
            // dot is drawn between parts on a line, or stands as a break between lines: read back, the line is whole.
            val plain = os.meka.core.domain.DotBreak.plain(text)
            if (details.none { os.meka.core.domain.DateGlue.plain(it).trimEnd() == plain }) fail("$name: a tidy's line lost a dot: \"${os.meka.core.domain.DateGlue.plain(text)}\" (from ${details})")
            (0 until r.lineCount - 1).forEach { i ->
                val line = text.substring(r.getLineStart(i), r.getLineEnd(i)).trimEnd()
                if (line.isNotEmpty() && line.last().isDigit()) fail("$name: a tidy's line ends on a bare count: \"$line\"")
            }
        }
        val heads = compose.onAllNodesWithTag(os.meka.android.mail.MAIL_TIDY_HEAD_TAG, useUnmergedTree = true).fetchSemanticsNodes()
        val undos = compose.onAllNodesWithTag(os.meka.android.mail.MAIL_TIDY_UNDO_TAG, useUnmergedTree = true).fetchSemanticsNodes()
        val slack = 16 * compose.density.density
        undos.forEach { u ->
            val b = u.boundsInRoot
            val head = heads.minByOrNull { kotlin.math.abs(it.boundsInRoot.top - b.top) }?.boundsInRoot ?: fail("$name: an Undo with no tidy headline")
            if (b.top > head.top + slack) fail("$name: a tidy's Undo starts ${(b.top - head.top) / compose.density.density} dp under its headline")
        }
    }

    /**
     * Walk-through week 5, A17: no open chip row for the ten-minute inbox, meeting prep or warranty reminders; their
     * choices live in each row's sheet, and Meeting prep's row (shown with or without mail) is on the page.
     */
    private fun noChoiceChips(name: String, core: MekaCore) {
        val labels = MailMomentTime.entries.map { it.label } + MeetingPrepLead.entries.map { it.label } + MailWarrantyLevel.entries.map { it.label }
        labels.toSet().forEach { label ->
            if (compose.onAllNodes(hasText(label) and hasClickAction() and !hasTestTag(NOTIFY_CHOICE_ROW_TAG)).fetchSemanticsNodes().isNotEmpty())
                fail("$name: a \"$label\" chip on the page; it belongs in its row's sheet")
        }
        // Each account's label is one "Label" · "Personal" row, no open Personal · Business · Outlook chip row.
        MailLabel.entries.forEach { l ->
            if (compose.onAllNodes(hasText(l.label) and hasClickAction() and !hasTestTag(NOTIFY_CHOICE_ROW_TAG)).fetchSemanticsNodes().isNotEmpty())
                fail("$name: a \"${l.label}\" label chip on the page; it belongs in the account's Label sheet")
        }
        runBlocking { core.mailAccounts() }?.rows?.forEach { r ->
            if (compose.onAllNodes(hasContentDescription(MailLabelChoiceRules.row(r.label).spoken)).fetchSemanticsNodes().isEmpty())
                fail("$name: no Label row reading \"${r.label.label}\" on ${r.title}")
        }
        val prep = runBlocking { core.meetingPrepLeadSetting() }
        if (compose.onAllNodes(hasContentDescription(MailChoiceRules.prepRow(prep).spoken)).fetchSemanticsNodes().isEmpty())
            fail("$name: no Meeting prep row reading \"${prep.label}\"")
        // Chase waits: each person is one row reading their wait; no "1 day … 2 weeks" or Back to usual chip on the page.
        val panel = runBlocking { core.followUpWaitsPanel() }
        val waitLabels = MailFollowUpRules.WAIT_CHOICES.map { MailFollowUpRules.waitLabel(it) } + FollowUpWaitsRules.RESET
        if (panel.rows.isNotEmpty()) waitLabels.forEach { label ->
            if (compose.onAllNodes(hasText(label) and hasClickAction() and !hasTestTag(NOTIFY_CHOICE_ROW_TAG)).fetchSemanticsNodes().isNotEmpty())
                fail("$name: a \"$label\" chase-wait chip on the page; it belongs in the person's sheet")
        }
        panel.rows.forEach { r ->
            if (compose.onAllNodes(hasContentDescription(r.choiceRow.spoken)).fetchSemanticsNodes().isEmpty())
                fail("$name: no Chase waits row reading \"${r.who} · ${r.choiceRow.value}\"")
        }
        // Week 9, A14 (g02 11): the card's head is a row with its ›, reading the usual wait (the card shows once Autopilot runs).
        if (runBlocking { core.mailAccounts() }?.autopilot != null && compose.onAllNodes(hasContentDescription(panel.usualRow.spoken) and hasClickAction()).fetchSemanticsNodes().isEmpty())
            fail("$name: Chase waits' head isn't a row reading \"${panel.usualRow.value}\"")
    }

    /**
     * Found and fixing week 10, A10 (g03 5): with nothing under its head, Chase waits ends right under "For everyone,
     * before a chase" (no ~70 px band), and its words sit 16 dp in from the card's edge like every sibling row's, not ~37 px.
     */
    private fun waitsCardTight(name: String, core: MekaCore) {
        val cards = compose.onAllNodes(hasTestTag(os.meka.android.mail.MAIL_WAITS_CARD_TAG), useUnmergedTree = true).fetchSemanticsNodes()
        if (runBlocking { core.mailAccounts() }?.autopilot == null) {
            if (cards.isNotEmpty()) fail("$name: a Chase waits card with Autopilot not running")
            return
        }
        val card = cards.singleOrNull()?.let(::unclipped) ?: fail("$name: ${cards.size} Chase waits cards")
        val line = compose.onAllNodes(hasTestTag(os.meka.android.mail.MAIL_WAITS_LINE_TAG), useUnmergedTree = true).fetchSemanticsNodes()
            .singleOrNull()?.let(::unclipped) ?: fail("$name: no line under Chase waits' head")
        val d = compose.density.density
        if (line.left - card.left > 17f * d) fail("$name: Chase waits' line starts ${(line.left - card.left) / d} dp into its card (16 dp, like its siblings)")
        val panel = runBlocking { core.followUpWaitsPanel() }
        if (!FollowUpWaitsRules.bodyShown(panel, null, false) && card.bottom - line.bottom > 14f * d)
            fail("$name: ${(card.bottom - line.bottom) / d} dp of empty card under \"${panel.line}\"")
    }

    /** Works by hand (A17): Riley Hughes's Chase waits row opens its sheet; 2 weeks saves, closes it and the row says so; Back to usual takes him off. */
    private fun waitsByHand(core: MekaCore) {
        val name = "mail-waits-by-hand"
        val riley = runBlocking { core.followUpWaitsPanel() }.rows.firstOrNull { it.who == "Riley Hughes" } ?: fail("$name: no Riley Hughes in Chase waits")
        if (riley.days != 7) fail("$name: Riley Hughes starts on ${riley.choiceRow.value}")
        // Its opening shot is Many's top byte for byte, and the row sits below the fold; scrolling the paused-clock page
        // to it never settles (slice 89), so this test keeps no shot and works through the semantics alone.
        File(ScreenShots.path("mail", "cover-dark-waits-by-hand")).delete()
        tapSaid(name, riley.choiceRow.spoken)
        until { sheetOpen() }
        if (!sheetOpen()) fail("$name: Riley Hughes's row didn't open its sheet")
        fun rileyDays() = runBlocking { core.followUpWaitsPanel() }.rows.firstOrNull { it.who == "Riley Hughes" }?.days
        tapSaid(name, riley.sheet.choices.first { it.name == "14" }.spoken)
        until { rileyDays() == 14 && !sheetOpen() }
        if (rileyDays() != 14) fail("$name: 2 weeks didn't save")
        if (sheetOpen()) fail("$name: the sheet stayed open after a choice")
        val row = FollowUpWaitsRules.choiceRow("Riley Hughes", 14).spoken
        until { compose.onAllNodes(hasContentDescription(row)).fetchSemanticsNodes().isNotEmpty() }
        if (compose.onAllNodes(hasContentDescription(row)).fetchSemanticsNodes().isEmpty()) fail("$name: the row doesn't say 2 weeks")
        tapSaid(name, row)
        until { sheetOpen() }
        val reset = runBlocking { core.followUpWaitsPanel() }.rows.first { it.who == "Riley Hughes" }.sheet.choices.first { it.name == FollowUpWaitsRules.RESET_NAME }
        tapSaid(name, reset.spoken)
        until { rileyDays() == null && !sheetOpen() }
        if (rileyDays() != null) fail("$name: Back to usual left Riley Hughes on his own wait")
        // Week 9, A14 (g02 11): the head row opens the usual wait; 1 week saves and closes it; 3 days puts it back.
        fun usual() = runBlocking { core.followUpWaitsPanel() }.usualDays
        val head = runBlocking { core.followUpWaitsPanel() }
        tapSaid(name, head.usualRow.spoken)
        until { sheetOpen() }
        if (!sheetOpen()) fail("$name: Chase waits' head didn't open the usual wait")
        tapSaid(name, head.usualSheet.choices.first { it.name == "7" }.spoken)
        until { usual() == 7 && !sheetOpen() }
        if (usual() != 7) fail("$name: 1 week for everyone didn't save")
        val week = runBlocking { core.followUpWaitsPanel() }
        until { compose.onAllNodes(hasContentDescription(week.usualRow.spoken)).fetchSemanticsNodes().isNotEmpty() }
        tapSaid(name, week.usualRow.spoken)
        until { sheetOpen() }
        tapSaid(name, week.usualSheet.choices.first { it.name == "3" }.spoken)
        until { usual() == 3 && !sheetOpen() }
        if (usual() != 3) fail("$name: 3 days for everyone didn't save")
    }

    /** Works by hand (A17): the account's Label row opens its sheet, which says what Business does; Business relabels it, closes the sheet and the row says so. */
    private fun labelByHand(core: MekaCore) {
        val name = "mail-label-by-hand"
        File(ScreenShots.path("mail", "cover-dark-label-by-hand")).delete()
        fun label() = runBlocking { core.mailAccounts() }?.rows?.firstOrNull()?.label
        if (label() != MailLabel.PERSONAL) fail("$name: the account starts as ${label()}")
        tapSaid(name, MailLabelChoiceRules.row(MailLabel.PERSONAL).spoken)
        until { sheetOpen() }
        if (!sheetOpen()) fail("$name: the Label row didn't open its sheet")
        val business = MailLabelChoiceRules.sheet(MailLabel.PERSONAL).choices.first { it.name == MailLabel.BUSINESS.name }
        tapSaid(name, business.spoken)
        until { label() == MailLabel.BUSINESS && !sheetOpen() }
        if (label() != MailLabel.BUSINESS) fail("$name: Business didn't relabel the account")
        if (sheetOpen()) fail("$name: the sheet stayed open after a choice")
        val row = MailLabelChoiceRules.row(MailLabel.BUSINESS).spoken
        until { compose.onAllNodes(hasContentDescription(row)).fetchSemanticsNodes().isNotEmpty() }
        if (compose.onAllNodes(hasContentDescription(row)).fetchSemanticsNodes().isEmpty()) fail("$name: the row doesn't say Business")
    }

    private fun sheetOpen() = compose.onAllNodesWithTag(NOTIFY_CHOICE_SHEET_TAG).fetchSemanticsNodes().isNotEmpty()

    /** Taps the node TalkBack reads as [desc] (in the sheet's window too). */
    private fun tapSaid(name: String, desc: String) {
        val n = compose.onAllNodes(hasContentDescription(desc) and hasClickAction())
        if (n.fetchSemanticsNodes().isEmpty()) fail("$name: no \"$desc\" to tap")
        n[0].performSemanticsAction(SemanticsActions.OnClick)
        turns(1_000)
    }

    private fun until(check: () -> Boolean) {
        repeat(40) {
            if (check()) return
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
        }
    }

    /** Works by hand (A17): Meeting prep's row opens its sheet; 30 min saves, closes it and the row says 30 min; then Off. */
    private fun prepByHand(core: MekaCore) {
        val name = "mail-prep-by-hand"
        val before = runBlocking { core.meetingPrepLeadSetting() }
        tapSaid(name, MailChoiceRules.prepRow(before).spoken)
        until { sheetOpen() }
        if (!sheetOpen()) fail("$name: Meeting prep's row didn't open its sheet")
        tapSaid(name, MailChoiceRules.prepSheet(before).choices.first { it.name == MeetingPrepLead.THIRTY.name }.spoken)
        until { runBlocking { core.meetingPrepLeadSetting() } == MeetingPrepLead.THIRTY && !sheetOpen() }
        if (runBlocking { core.meetingPrepLeadSetting() } != MeetingPrepLead.THIRTY) fail("$name: 30 min didn't save")
        if (sheetOpen()) fail("$name: the sheet stayed open after a choice")
        val row = MailChoiceRules.prepRow(MeetingPrepLead.THIRTY).spoken
        until { compose.onAllNodes(hasContentDescription(row)).fetchSemanticsNodes().isNotEmpty() }
        if (compose.onAllNodes(hasContentDescription(row)).fetchSemanticsNodes().isEmpty()) fail("$name: the row doesn't say 30 min")
        // The by-hand shot is the row after its choice (its top before the taps is the empty shot byte for byte).
        compose.onAllNodes(hasContentDescription(row))[0].performScrollTo()
        // Found and fixing week 8, A13 (g7a 9): what the choice did sits inside Meeting prep's card, never loose at the foot.
        val did = MeetingPrepRules.switchedLine(MeetingPrepLead.THIRTY)
        until { compose.onAllNodes(ScreenShots.laidText(did), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        ScreenShots.assertInCard(compose, name, NOTIFY_CHOICE_UNDER_TAG, listOf(did))
        if (compose.onAllNodes(hasTestTag(MAIL_FOOT_TAG)).fetchSemanticsNodes().isNotEmpty()) fail("$name: a setting's line is at the page's foot")
        turns(1_000)
        ScreenShots.reshootAfterHand(compose, "mail", "cover-dark-prep-by-hand")
        tapSaid(name, row)
        until { sheetOpen() }
        tapSaid(name, MailChoiceRules.prepSheet(MeetingPrepLead.THIRTY).choices.first { it.name == MeetingPrepLead.OFF.name }.spoken)
        until { runBlocking { core.meetingPrepLeadSetting() } == MeetingPrepLead.OFF && !sheetOpen() }
        if (runBlocking { core.meetingPrepLeadSetting() } != MeetingPrepLead.OFF) fail("$name: Off didn't save")
    }

    /**
     * Works by hand (A17): Autopilot's row opens its On · Off sheet; Off turns it off, closes the sheet, and the row and
     * Mail's note say so. Then Mark tidied mail as read's row, Off, the same way.
     */
    private fun autopilotByHand(core: MekaCore) {
        val name = "mail-by-hand"
        fun panel() = runBlocking { core.mailAccounts() }?.autopilot
        val before = panel() ?: fail("$name: no Autopilot with an account connected")
        if (!before.on) fail("$name: Autopilot starts off (${before.line})")
        tapSaid(name, MailChoiceRules.switchRow(MailChoiceRules.AUTOPILOT, before)!!.spoken)
        until { sheetOpen() }
        if (!sheetOpen()) fail("$name: Autopilot's row didn't open its sheet")
        val sheet = MailChoiceRules.switchSheet(MailChoiceRules.AUTOPILOT, before)!!
        ScreenShots.assertShows(compose, name, LoneWordGlue.kept(MailChoiceRules.AUTOPILOT_OFF_LINE))
        tapSaid(name, sheet.choices.first { it.name == CallChoiceRules.OFF }.spoken)
        until { panel()?.on == false && !sheetOpen() }
        val after = panel() ?: fail("$name: Autopilot went away after Off")
        if (after.on) fail("$name: Off didn't turn Autopilot off")
        if (sheetOpen()) fail("$name: the sheet stayed open after a choice")
        turns()
        val row = MailChoiceRules.switchRow(MailChoiceRules.AUTOPILOT, after)!!.spoken
        if (compose.onAllNodes(hasContentDescription(row)).fetchSemanticsNodes().isEmpty()) fail("$name: Autopilot's row doesn't say Off")
        ScreenShots.assertShows(compose, name, LoneWordGlue.kept(MailAutopilotPanelRules.switchedLine(false)))
        // Found and fixing week 10, A3 (g03 2): off, no account card says "Autopilot, dry run" under the row's Off.
        runBlocking { core.mailAccounts() }?.rows.orEmpty().mapNotNull { it.tidyLine }.forEach { line ->
            if ("dry run" in line || !line.startsWith("Autopilot · off")) fail("$name: an account reads \"$line\" under Autopilot · Off")
        }
        if (ScreenShots.anyOnScreen(compose, listOf("Autopilot, dry run"))) fail("$name: \"Autopilot, dry run\" drawn under Autopilot · Off")
        // Mark tidied mail as read: its own row and sheet.
        tapSaid(name, MailChoiceRules.switchRow(MailChoiceRules.MARK_READ, after)!!.spoken)
        until { sheetOpen() }
        if (!sheetOpen()) fail("$name: Mark tidied mail as read's row didn't open its sheet")
        tapSaid(name, MailChoiceRules.switchSheet(MailChoiceRules.MARK_READ, after)!!.choices.first { it.name == CallChoiceRules.OFF }.spoken)
        until { panel()?.markRead == false && !sheetOpen() }
        if (panel()?.markRead != false) fail("$name: Off didn't turn Mark tidied mail as read off")
        turns()
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun coverOffline() { mail("cover-dark-offline", Fill.OFFLINE) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverEmpty() { mail("cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverOne() { mail("cover-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverMany() { mail("cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverManyLight() { mail("cover-light-many", Fill.MANY, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun innerEmpty() { mail("inner-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun innerMany() { mail("inner-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun helpByHand() { helpByHand(mail("cover-dark-help", Fill.ONE, below = false), "cover-dark-help") }
    @Test @Config(qualifiers = ScreenShots.COVER) fun prepByHand() { prepByHand(mail("cover-dark-prep-by-hand", Fill.EMPTY, below = false)) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun labelByHand() { labelByHand(mail("cover-dark-label-by-hand", Fill.ONE, below = false)) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun waitsByHand() { waitsByHand(mail("cover-dark-waits-by-hand", Fill.MANY, below = false)) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun autopilotByHand() {
        autopilotByHand(mail("cover-dark-by-hand", Fill.ONE, below = false))
        ScreenShots.reshootAfterHand(compose, "mail", "cover-dark-by-hand") // walk-through A15
    }
}
