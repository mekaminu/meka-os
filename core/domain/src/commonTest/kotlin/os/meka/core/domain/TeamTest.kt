package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TeamTest {
    private val cal = LocalCalendar.UTC
    private val day = 20_764L // Sat 7 Nov 2026
    private fun at(h: Int, m: Int = 0) = cal.toEpochMs(day, h * 60 + m)
    private val now = at(18)

    private fun item(
        id: String, atMs: Long, kind: ActivityKind, summary: String, source: String? = null, why: String = "Why", mailTidy: Boolean = false,
    ) = ActivityItem(id, atMs, kind, summary, null, why, source, null, emptyList(), null, null, mailTidy = mailTidy)

    private val activity = listOf(
        item("a", at(8, 2), ActivityKind.REMINDED, "Reminded you: Bins out tonight", "notice:BINS"),
        item("b", at(8, 5), ActivityKind.SPOKE, "Said: your 08:30 is cancelled", "notice:EVENT_REMINDER"),
        item("c", at(7, 30), ActivityKind.CHANGED, "Archived 31 emails", ActivityRules.MAIL_TIDY_SOURCE, mailTidy = true),
        item("d", at(11), ActivityKind.CHANGED, "Unsubscribed from a newsletter", ActivityRules.UNSUBSCRIBE_SOURCE),
        item("e", at(10, 12), ActivityKind.SCREENED, "Blocked a known spam number"),
        item("f", at(14, 37), ActivityKind.CALL, "Took a message from an unknown caller"),
        item("g", at(9), ActivityKind.REMINDED, "Reminded you: a bill is due", "notice:BILLS"),
        item("h", at(9, 40), ActivityKind.APPROVAL, "Declined: Buy 0.05 BTC", "approvals", why = "Kestrel asked · nothing was done"),
        item("i", at(12), ActivityKind.APPROVAL, "Approved: Pay the plumber", "approvals", why = "Bank asked · you approved"),
        item("j", at(12), ActivityKind.CALENDAR, "Moved Dentist", "calendar_edit"),
        // Yesterday's: not today's work.
        item("y", at(9) - CivilDate.DAY_MS, ActivityKind.REMINDED, "Reminded you: yesterday", "notice:BINS"),
    )

    @Test
    fun theTileReadsRightForOneAndForMany() {
        fun tile(requests: Int) = TeamRules.view(TeamInputs(activity, requestsWaiting = requests), now, cal).tiles[1]
        assertEquals("1 needs you", "${tile(1).value} ${tile(1).label}")
        assertEquals("0 need you", "${tile(0).value} ${tile(0).label}")
    }

    @Test fun eachEntryBelongsToOneHelper() {
        val byId = activity.associate { it.id to TeamRules.agentOf(it) }
        assertEquals(TeamAgent.OBI, byId["a"])
        assertEquals(TeamAgent.OBI, byId["b"])
        assertEquals(TeamAgent.INBOX, byId["c"])
        assertEquals(TeamAgent.INBOX, byId["d"])
        assertEquals(TeamAgent.CALLS, byId["e"])
        assertEquals(TeamAgent.CALLS, byId["f"])
        assertEquals(TeamAgent.MONEY, byId["g"])
        assertEquals(TeamAgent.KESTREL, byId["h"])
        assertNull(byId["i"], "another asker's answer is nobody's on the team")
        assertNull(byId["j"], "his own calendar edits are his")
    }

    @Test fun todaysCardsTilesAndSheets() {
        val v = TeamRules.view(
            TeamInputs(activity, requestsWaiting = 1, mailWait = "2 emails need you", moneyIdeas = 1, moneyAccounts = 6, moneyUpdated = "06:10"),
            now, cal,
        )
        assertEquals(listOf("Obi", "Inbox", "Calls", "Money", "Kestrel"), v.cards.map { it.title })
        val obi = v.card("obi")!!
        assertEquals("1 reminder · 1 said out loud", obi.today)
        assertEquals("1 card to tap", obi.wait)
        assertEquals(TeamTarget.NEEDS_YOU, obi.review)
        assertEquals(listOf("08:02", "08:05"), obi.log.map { it.time }, "oldest first, today only")
        val inbox = v.card("inbox")!!
        assertEquals("1 tidy · 1 unsubscribe", inbox.today)
        assertEquals(TeamStatus.WORKING, inbox.status)
        assertEquals("2 emails", inbox.wait)
        assertEquals("2 emails need you", inbox.waitLine)
        val calls = v.card("calls")!!
        assertEquals("1 call stopped · 1 message", calls.today, "Activity's own words for a stopped call")
        assertFalse(calls.waits)
        assertEquals(TeamRules.NOTHING, calls.wait)
        assertNull(calls.review)
        val money = v.card("money")!!
        assertEquals("6 accounts · updated 06:10 · 1 heads-up", money.today)
        assertEquals(TeamTarget.MONEY, money.review)
        val kestrel = v.card("kestrel")!!
        assertTrue(kestrel.readOnly)
        assertEquals(TeamStatus.IDLE, kestrel.status)
        assertEquals("No trades asked", kestrel.today)
        assertEquals(listOf("Declined: Buy 0.05 BTC"), kestrel.log.map { it.text })
        assertEquals(listOf("working", "need you", "done today"), v.tiles.map { it.label })
        assertEquals(listOf("4", "3", "8"), v.tiles.map { it.value })
        assertEquals(v.cards.count { it.status.live }.toString(), v.tiles.first().value, "WORKING is the breathing dots below it")
        assertEquals(TeamStatus.WORKING, obi.status)
        assertEquals(TeamStatus.WORKING, calls.status)
        assertEquals(TeamStatus.WORKING, money.status)
        assertTrue(v.tiles[1].lit)
        assertEquals(3, v.needCount)
    }

    @Test fun aQuietDayAndNothingSetUp() {
        val v = TeamRules.view(TeamInputs(emptyList()), now, cal)
        assertTrue(v.cards.all { it.today == TeamRules.NOTHING_YET || it.agent == TeamAgent.KESTREL || it.agent == TeamAgent.MONEY })
        assertTrue(v.cards.none { it.waits })
        assertEquals(TeamStatus.NOT_SET_UP, v.card("money")!!.status)
        // Week 8's walk-through (A6, g9b 8): never "Not set up" over "Nothing yet today".
        assertEquals(TeamRules.MONEY_SET_UP, v.card("money")!!.line)
        assertEquals(listOf("0", "0", "0"), v.tiles.map { it.value }, "nobody working while every card says Ready or Not set up")
        assertTrue(v.cards.none { it.status.live })
        assertFalse(v.tiles[1].lit)
        assertEquals("Nobody needs you", v.tiles[1].spoken)
        // Week 10, A10 (g19 7): a quiet day draws no 0 / 0 / 0 tiles under "All clear".
        assertFalse(v.tilesShown)
        assertTrue(v.subtitle.startsWith("All clear"))
    }

    @Test fun theTilesShowWhileOneCountsSomething() {
        fun tiles(vararg values: String) = TeamView(values.map { TeamTile("x", it, false, it) }, emptyList(), "", 0)
        assertFalse(tiles("0", "0", "0").tilesShown)
        assertTrue(tiles("0", "0", "1").tilesShown, "something done today")
        assertTrue(tiles("1", "0", "0").tilesShown, "a helper working")
        assertTrue(tiles("0", "2", "0").tilesShown, "something waits")
        assertTrue(tiles("0", "0", "1,204").tilesShown)
        assertFalse(TeamView.EMPTY.tilesShown)
        assertTrue(TeamRules.view(TeamInputs(activity, requestsWaiting = 1), now, cal).tilesShown)
    }

    /**
     * Week 8's walk-through (A6, g9b 5): a number spam protection blocked by itself (an automatic change with Undo, in
     * Activity as "Blocked 01632 960691 · it won't ring again") is Calls' work, never Obi's "1 change" beside Calls'
     * "Nothing yet today"; stopped calls read as Activity counts them.
     */
    @Test fun aCallBlockedByItselfIsCallsWorkInActivitysWords() {
        val day = listOf(
            item("s1", at(9), ActivityKind.SCREENED, "Blocked a call from 01632 960691", "calls"),
            item("s2", at(9, 1), ActivityKind.SCREENED, "Blocked a call from 01632 960691", "calls"),
            item("ab", at(10), ActivityKind.CHANGED, AutoBlockRules.blockedLine("01632 960692"), AutoBlockRules.SOURCE),
            item("ob", at(11), ActivityKind.CHANGED, "Added “Call the garage” to Friday", "ask"),
        )
        assertEquals(TeamAgent.CALLS, TeamRules.agentOf(day[2]))
        assertEquals(TeamAgent.OBI, TeamRules.agentOf(day[3]), "his other changes stay Obi's")
        assertEquals(TeamAgent.OBI, TeamRules.agentOf(item("x", at(9), ActivityKind.CHANGED, "Something", "callsheet")), "only calls and calls:… are Calls'")
        val v = TeamRules.view(TeamInputs(day), now, cal)
        assertEquals("2 calls stopped · 1 number blocked", v.card("calls")!!.today)
        assertEquals(TeamStatus.WORKING, v.card("calls")!!.status)
        assertEquals("1 change", v.card("obi")!!.today)
        assertEquals(3, v.card("calls")!!.log.size)
        // Activity's line under its title counts the same two stopped calls.
        val one = TeamRules.view(TeamInputs(day.take(1)), now, cal)
        assertEquals("1 call stopped", one.card("calls")!!.today)
    }

    @Test fun moneyWithAnAccountOrAnIdeaKeepsItsOwnLine() {
        assertEquals(TeamRules.NOTHING_YET, TeamRules.view(TeamInputs(emptyList(), moneyIdeas = 1), now, cal).card("money")!!.today)
        assertEquals("2 accounts", TeamRules.view(TeamInputs(emptyList(), moneyAccounts = 2), now, cal).card("money")!!.today)
    }

    @Test fun kestrelsWaitingTradeIsReadOnlyAndAnsweredInNeedsYou() {
        val k = TradingKestrelView(
            head = "KESTREL", status = "1 trade waiting for your OK", lit = true, waitingTitle = "Buy 0.05 BTC at market",
            waitingLine = "About £2,410", approvalId = "p1", review = TradingKestrel.REVIEW, tally = "Today: 1 asked", spoken = "",
        )
        val c = TeamRules.view(TeamInputs(emptyList(), kestrel = k, tradesWaiting = 1), now, cal).card("kestrel")!!
        assertEquals(TeamStatus.WATCHING, c.status)
        assertEquals("1 asked", c.today)
        assertEquals("1 trade", c.wait)
        assertEquals("Buy 0.05 BTC at market · answer in Needs you", c.waitLine)
        assertEquals(TeamTarget.NEEDS_YOU, c.review)
        assertTrue(c.spoken.startsWith("Kestrel, Trading agent"))
    }

    /** Week 3's walk-through (A4): Money "Not set up" beside "TODAY 1 heads-up", WORKING 4 over Ready cards. */
    @Test fun aHeadsUpWithNoBankIsMoneyAtWork() {
        val bill = item("g", at(9), ActivityKind.REMINDED, "Reminded you: a bill is due", "notice:BILLS")
        val v = TeamRules.view(TeamInputs(listOf(bill)), now, cal)
        val money = v.card("money")!!
        assertEquals("1 heads-up", money.today)
        assertEquals(TeamStatus.WORKING, money.status)
        assertEquals("1", v.tiles.first().value)
        assertEquals(TeamStatus.READY, v.card("obi")!!.status)
    }

    @Test fun theLogKeepsTheDaysLastEntries() {
        val many = (0 until 12).map { item("r$it", at(6, it), ActivityKind.REMINDED, "Reminder $it", "notice:TASK_REMINDER") }
        val log = TeamRules.view(TeamInputs(many), now, cal).card("obi")!!.log
        assertEquals(TeamRules.LOG_MAX, log.size)
        assertEquals("Reminder 11", log.last().text)
    }

    @Test fun theDailyRowSaysHowManyWait() {
        assertNull(TeamRules.dailyLine(0, false, 0, 0))
        assertEquals(DailyLine("1 needs you", true), TeamRules.dailyLine(0, true, 0, 0))
        assertEquals(DailyLine("3 need you", true), TeamRules.dailyLine(2, true, 0, 1))
    }

    // ---- Slice 2: Pause for today ----

    @Test fun aPauseLastsTillMidnightAndOnlyForTheHelpersThatCanPause() {
        val f = TeamPauseRules.fields(TeamAgent.INBOX, true, now, cal)!!
        assertEquals(cal.toEpochMs(day + 1, 0), (f["inbox"] as os.meka.core.sync.FieldValue.Int64).value)
        assertEquals(setOf(TeamAgent.INBOX), TeamPauseRules.read(f, now))
        assertTrue(TeamPauseRules.inboxPaused(f, at(23, 59)))
        assertFalse(TeamPauseRules.inboxPaused(f, cal.toEpochMs(day + 1, 0)), "over at midnight")
        assertEquals(emptySet(), TeamPauseRules.read(TeamPauseRules.fields(TeamAgent.INBOX, false, now, cal), now), "Resume")
        assertNull(TeamPauseRules.fields(TeamAgent.CALLS, true, now, cal))
        assertNull(TeamPauseRules.fields(TeamAgent.KESTREL, true, now, cal), "Kestrel runs outside Navilife")
        assertEquals(emptySet(), TeamPauseRules.read(null, now))
    }

    @Test fun aPausedHelpersCardSaysSoAndOffersResume() {
        val v = TeamRules.view(TeamInputs(activity, moneyAccounts = 2, paused = setOf(TeamAgent.MONEY, TeamAgent.KESTREL)), now, cal)
        val money = v.card("money")!!
        assertEquals(TeamStatus.PAUSED, money.status)
        assertTrue(money.paused)
        assertEquals(TeamPauseRules.RESUME, money.pauseAction)
        assertTrue(money.spoken.contains("Paused till tomorrow"))
        assertEquals("1 heads-up", money.today.substringAfter(" · "), "what it did before the pause still shows")
        assertFalse(v.card("kestrel")!!.paused, "Kestrel can't be paused")
        assertNull(v.card("kestrel")!!.pauseAction)
        assertNull(v.card("calls")!!.pauseAction)
        assertEquals(TeamPauseRules.PAUSE, v.card("obi")!!.pauseAction)
        assertEquals("3", v.tiles.first().value, "a paused helper isn't working")
    }

    @Test fun pausedHelpersHeadsUpsWaitForTheDigestButRemindersHeSetStillCome() {
        val src = TeamPauseRules.sources(setOf(TeamAgent.OBI, TeamAgent.MONEY))
        assertTrue(NoticeSource.BILLS in src && NoticeSource.BRIEF in src && NoticeSource.ROUTINES in src)
        listOf(NoticeSource.TASK_REMINDER, NoticeSource.EVENT_REMINDER, NoticeSource.APPROVAL, NoticeSource.TRADING, NoticeSource.SCHOOL)
            .forEach { assertFalse(it in src, "$it still comes") }
        fun n(key: String, s: NoticeSource) = Notice(key, s, s.defaultTier, key, "", at(10), NoticeTarget.TODAY)
        val r = Governor.evaluate(
            listOf(n("bill", NoticeSource.BILLS), n("task", NoticeSource.TASK_REMINDER)),
            NotificationSettings(), DeviceAlerts.ALL, GovernorState(lastDigestSlotMs = at(10, 5)), at(10, 5), cal, pausedSources = src,
        )
        assertEquals(listOf("task"), r.post.map { it.key })
    }

    /** Slice 3: Ask's team lines are the screen's counts and fixed words, never the log's summaries. */
    @Test fun askLinesCarryTheScreensWordsNotTheLog() {
        val v = TeamRules.view(TeamInputs(activity, mailWait = "2 emails need you", paused = setOf(TeamAgent.MONEY)), now, cal)
        val head = TeamAskRules.askLines(v, full = false)
        assertEquals(1, head.size)
        assertTrue(head.single().startsWith("Your team · 5 helpers · 3 working · 1 needs you · "), head.single())
        val full = TeamAskRules.askLines(v, full = true)
        assertEquals(TeamAskRules.ASK_MAX, full.size)
        assertTrue(full.any { it.startsWith("Inbox · Working · today: 1 tidy · 1 unsubscribe · waits on you: 2 emails · may: ") }, full.joinToString("\n"))
        assertTrue(full.any { it.startsWith("Money · Paused till tomorrow") }, full.joinToString("\n"))
        assertTrue(full.none { "Archived 31 emails" in it || "Took a message" in it })
        // Every line fits Ask's line whole.
        assertTrue(full.all { it.length <= AskRules.MAX_LINE }, full.joinToString("\n"))
        assertEquals(emptyList(), TeamAskRules.askLines(TeamView.EMPTY, full = true))
        // A quiet day: nothing unless asked about.
        val quiet = TeamRules.view(TeamInputs(emptyList()), now, cal)
        assertEquals(emptyList(), TeamAskRules.askLines(quiet, full = false))
        assertEquals(TeamAskRules.ASK_MAX, TeamAskRules.askLines(quiet, full = true).size)
    }

    @Test fun askedKnowsATeamQuestion() {
        listOf("What did my team do today?", "what did Inbox do today", "Is Obi paused?", "Who needs me?", "Anything from Kestrel?")
            .forEach { assertTrue(TeamAskRules.asked(it), it) }
        listOf("What's in my inbox?", "How much money have I got?", "Why is the sky blue?")
            .forEach { assertFalse(TeamAskRules.asked(it), it) }
    }

    /** "Team, simpler": one Waiting on you box with only what needs him, one line per helper that unfolds. */
    @Test fun teamSimplerWaitingRowsAndHelperLines() {
        val v = TeamRules.view(
            TeamInputs(activity, requestsWaiting = 1, mailWait = "2 emails need you", moneyIdeas = 1, moneyAccounts = 6, tradesWaiting = 1),
            now, cal,
        )
        assertEquals(listOf("1 card to tap", "2 emails to answer", "1 idea to look at", "1 trade to answer"), v.waiting.map { it.what })
        assertEquals(listOf("Obi · from your messages", "Inbox · in Needs you", "Money · Obi's money check",
            "Kestrel · answered in Needs you, with your fingerprint"), v.waiting.map { it.who })
        assertEquals(listOf(TeamTarget.NEEDS_YOU, TeamTarget.NEEDS_YOU, TeamTarget.MONEY, TeamTarget.NEEDS_YOU), v.waiting.map { it.target })
        assertEquals("Needs you", v.waiting.last().cta, "a trade is only answered in Needs you")
        assertEquals("5 helpers on", v.subtitle, "the tile counts what waits and the rows say it (week 10 A11)")
        assertEquals("4", v.tiles[1].value, "need you is the rows in the box")
        val obi = v.card("obi")!!
        assertEquals(obi.today, obi.line)
        assertEquals(listOf("08:05", "08:02"), obi.recent.map { it.time }, "newest first")
        assertEquals("Your assistant · the orb and Ask · Asks before acting", obi.roleLine)
        assertEquals(TeamTarget.ASK, obi.openTarget)
        assertEquals("Pause", obi.pauseShort)
        assertEquals(TeamTarget.TRADING, v.card("kestrel")!!.openTarget)
        assertNull(v.card("kestrel")!!.pauseShort, "Kestrel runs outside Navilife")
        assertEquals(TeamTarget.CALLS, v.card("calls")!!.openTarget)
        assertEquals(TeamTarget.MAIL, v.card("inbox")!!.openTarget)
    }

    @Test fun teamSimplerAllClearAndPaused() {
        val v = TeamRules.view(TeamInputs(emptyList(), paused = setOf(TeamAgent.INBOX)), now, cal)
        assertTrue(v.waiting.isEmpty(), "the box hides with nothing waiting")
        assertEquals(TeamStatus.NOT_SET_UP, v.card("money")!!.status)
        assertEquals("All clear · 3 helpers on", v.subtitle, "neither the paused Inbox nor Money, not set up, is on")
        val inbox = v.card("inbox")!!
        assertEquals("Paused till midnight", inbox.line)
        assertEquals("Turn back on", inbox.pauseShort)
        assertTrue(v.card("obi")!!.recent.isEmpty())
        val one = TeamRules.view(TeamInputs(emptyList(), mailWait = "1 email needs you"), now, cal)
        assertEquals("4 helpers on", one.subtitle, "Money, not set up, isn't counted as on")
        assertEquals("1 email to answer", one.waiting.single().what)
    }

    /**
     * Found and fixing, week 10, A11 (walk-through 2026-12-27, g19 4): the one waiting thing is counted once (the
     * needs-you tile) and said once (its row), and the helper's sheet names its button as the row does.
     */
    @Test fun teamSaysItsWaitingThingOnce() {
        val v = TeamRules.view(TeamInputs(activity, requestsWaiting = 1), now, cal)
        assertEquals("1", v.tiles[1].value)
        assertEquals("1 card to tap", v.waiting.single().what)
        assertFalse(v.subtitle.contains("wait"), "the head line doesn't say it again: ${v.subtitle}")
        assertFalse(TeamSimplerRules.BOX_COUNT_SHOWN, "the box's title carries no count")
        val obi = v.card("obi")!!
        assertEquals(v.waiting.single().cta, obi.reviewLabel, "the sheet says Open, as its row does")
        assertEquals("Open", obi.reviewLabel)
        assertNull(v.card("inbox")!!.reviewLabel, "nothing waits on Inbox")
        val trade = TeamRules.view(TeamInputs(activity, tradesWaiting = 1), now, cal)
        assertEquals("Needs you", trade.card("kestrel")!!.reviewLabel)
        assertEquals("All clear · 3 helpers on", TeamSimplerRules.subtitle(0, 3))
    }

    /** Week 8's walk-through (A6, g9b 4): Obi's level agrees with What Navilife may do's count. */
    @Test fun obiLevelFollowsWhatNavilifeMayDo() {
        val none = TeamRules.view(TeamInputs(emptyList()), now, cal).card("obi")!!
        assertEquals("Asks before acting", none.level, "nothing lit: it asks first")
        val six = TeamRules.view(TeamInputs(emptyList(), onItsOwn = 6), now, cal)
        val obi = six.card("obi")!!
        assertEquals("Does 6 things on its own · asks before the rest", obi.level)
        assertEquals("Your assistant · the orb and Ask · Does 6 things on its own · asks before the rest", obi.roleLine)
        assertTrue(AutonomyRules.onItsOwnLine(6).contains("does 6 things on its own"), "the same number as the page")
        assertEquals("Does 1 thing on its own · asks before the rest", TeamRules.obiLevel(1, false))
        assertEquals(TeamRules.OBI_PAUSED_LEVEL, TeamRules.view(TeamInputs(emptyList(), onItsOwn = 6, autonomyPaused = true), now, cal).card("obi")!!.level)
        assertEquals("Sorts and tidies your mail · Tidies by itself · Undo in Activity", six.card("inbox")!!.roleLine, "the others keep theirs")
        val paused = TeamRules.view(TeamInputs(emptyList(), onItsOwn = 3, paused = setOf(TeamAgent.OBI)), now, cal).card("obi")!!
        assertEquals("Does 3 things on its own · asks before the rest", paused.level, "pausing Obi for today keeps its level line")
    }
}
