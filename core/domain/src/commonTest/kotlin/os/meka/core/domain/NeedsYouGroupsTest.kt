package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NeedsYouGroupsTest {
    private val R = NeedsYouGroupRules

    @Test fun toDecideAndMessagesStartOpen() {
        assertEquals(setOf(NeedsYouGroup.SCHOOL, NeedsYouGroup.DECIDE, NeedsYouGroup.MESSAGES), R.DEFAULT_OPEN)
        assertEquals(R.DEFAULT_OPEN, R.decode(null))
    }

    @Test fun whatHeLeftOpenIsKept() {
        val open = setOf(NeedsYouGroup.FYI, NeedsYouGroup.TIDIED)
        assertEquals("fyi,tidy,school-closed", R.encode(open))
        assertEquals(open, R.decode("fyi,tidy,school-closed"))
        // All closed is kept as closed, never back to the defaults.
        assertEquals(emptySet(), R.decode(R.encode(emptySet())))
        assertEquals(setOf(NeedsYouGroup.MAIL), R.decode("mail, gone ,school-closed"))
        // School emails first, slice 1b: what an older app kept says nothing of From the school, so it opens.
        assertEquals(setOf(NeedsYouGroup.FYI, NeedsYouGroup.TIDIED, NeedsYouGroup.SCHOOL), R.decode("fyi,tidy"))
        assertEquals(setOf(NeedsYouGroup.SCHOOL), R.decode(""))
        assertEquals("school,mail", R.encode(setOf(NeedsYouGroup.MAIL, NeedsYouGroup.SCHOOL)))
    }

    @Test fun theOpenFoldSplitsTheBoxesIntoTwoColumns() {
        assertEquals(listOf(NeedsYouGroup.SCHOOL, NeedsYouGroup.DECIDE, NeedsYouGroup.MESSAGES), NeedsYouGroup.entries.filter { R.side(it) == NeedsYouPart.LEFT })
        assertEquals(listOf(NeedsYouGroup.FYI, NeedsYouGroup.CHATS, NeedsYouGroup.MAIL, NeedsYouGroup.SCAMS, NeedsYouGroup.RENEWALS,
            NeedsYouGroup.TIDIED), NeedsYouGroup.entries.filter { R.side(it) == NeedsYouPart.RIGHT })
        NeedsYouGroup.entries.forEach { g ->
            assertTrue(R.inPart(NeedsYouPart.ALL, g))
            // Each box draws in exactly one column, never both.
            assertTrue(R.inPart(NeedsYouPart.LEFT, g) != R.inPart(NeedsYouPart.RIGHT, g))
        }
        // A chip's groups share a column, so its list opens together.
        NeedsYouFilter.entries.filter { it != NeedsYouFilter.ALL }.forEach { f ->
            assertEquals(1, NeedsYouGroup.entries.filter { R.shows(f, it) }.map(R::side).distinct().size, "$f")
        }
    }

    @Test fun aTapOpensOrCloses() {
        val once = R.toggle(R.DEFAULT_OPEN, NeedsYouGroup.FYI)
        assertTrue(NeedsYouGroup.FYI in once)
        assertFalse(NeedsYouGroup.FYI in R.toggle(once, NeedsYouGroup.FYI))
    }

    @Test fun openAllAndCloseAll() {
        val shown = listOf(NeedsYouGroup.DECIDE, NeedsYouGroup.MESSAGES, NeedsYouGroup.FYI)
        assertEquals(R.CLOSE_ALL, R.allLabel(R.DEFAULT_OPEN, shown))
        val closed = R.all(R.DEFAULT_OPEN, shown)
        // Groups not shown (From the school, with nothing from the school) keep their state.
        assertEquals(setOf(NeedsYouGroup.SCHOOL), closed)
        assertEquals(R.OPEN_ALL, R.allLabel(closed, shown))
        assertEquals(shown.toSet() + NeedsYouGroup.SCHOOL, R.all(closed, shown))
    }

    @Test fun aChipOpensJustItsGroups() {
        assertTrue(R.shows(NeedsYouFilter.FYI, NeedsYouGroup.CHATS))
        assertFalse(R.shows(NeedsYouFilter.FYI, NeedsYouGroup.MESSAGES))
        assertTrue(R.shows(NeedsYouFilter.MAIL, NeedsYouGroup.RENEWALS))
        val opened = R.pick(emptySet(), NeedsYouFilter.MAIL)
        assertEquals(setOf(NeedsYouGroup.MAIL, NeedsYouGroup.SCAMS, NeedsYouGroup.RENEWALS, NeedsYouGroup.TIDIED), opened)
        assertEquals(emptySet(), R.pick(emptySet(), NeedsYouFilter.ALL))
    }

    @Test fun longGroupsShowFiveAPage() {
        val first = R.page(14, 0)
        assertEquals("1–5 of 14", first.label)
        assertEquals(3, first.pages)
        assertFalse(first.hasPrev)
        assertTrue(first.hasNext)
        val last = R.page(14, 9)
        assertEquals(2, last.page)
        assertEquals("11–14 of 14", last.label)
        assertEquals(listOf(11, 12, 13, 14), last.of((1..14).toList()))
        assertEquals("", R.page(5, 0).label)
        assertEquals(1, R.page(0, 3).pages)
    }

    @Test fun peeksSayWhatIsInside() {
        assertEquals("Alex, Card game testing, Sam, Jo", R.names(listOf("Alex", "Card game testing", "Sam", "Jo")))
        assertEquals("A, B, C, D + 2 more", R.names(listOf("A", "B", "C", "D", "E", "F")))
        assertEquals("No reply needed · Alex, Sam, Jo + 1 more", R.fyiPeek(listOf("Alex", "Sam", "Jo", "Kim")))
        assertEquals("1 approval · 2 requests · 1 from your lists", R.decidePeek(1, 2, 0, 1))
        assertEquals("Streamly · nothing added until you tap Add", R.renewalsPeek(listOf("Streamly")))
        val tiles = listOf(NeedsYouMailTile("41", "tidied", false), NeedsYouMailTile("5", "junk & scams", true))
        assertEquals("41 tidied · 5 junk & scams", R.tidiedPeek(tiles))
    }

    @Test fun aHeadPeeksWhileClosedAndLeavesItsPageToThePagerWhileOpen() {
        val closed = R.head(NeedsYouGroup.FYI, 6, "No reply needed · Alex", open = false, page = R.page(6, 0))
        assertEquals("No reply needed · Alex", closed.peek)
        assertEquals("6", closed.count)
        assertEquals("FYI, 6. Closed. No reply needed · Alex.", closed.spoken)
        val open = R.head(NeedsYouGroup.FYI, 6, "No reply needed · Alex", open = true, page = R.page(6, 0))
        // Walk-through 2026-12-01 A20: the pager at the foot says "1–5 of 6"; the head no longer says it a second time.
        assertEquals("", open.peek)
        assertEquals("FYI, 6. Open. Showing 1–5 of 6.", open.spoken)
        assertEquals("FYI, 2. Open.", R.head(NeedsYouGroup.FYI, 2, "No reply needed · Alex", open = true, page = R.page(2, 0)).spoken)
        assertEquals("Tick each one once you've seen it", R.FYI_LEAD)
        assertFalse(R.FYI_LEAD.contains("reply"), "the FYI lead says what FYI already says")
        assertEquals("", R.head(NeedsYouGroup.MESSAGES, 0, "", open = true).count)
    }

    @Test fun theSubtitleCountsMail() {
        assertEquals("1 to decide · 4 to reply · 5 FYI · 14 mail", R.subtitle(1, 4, 5, 14))
        assertEquals("3 mail", R.subtitle(0, 0, 0, 3))
        assertEquals(NeedsYouLayoutRules.ALL_CLEAR, R.subtitle(0, 0, 0, 0))
    }

    // Slice 2: the lists card as one row with Go through, the after-work card as To decide's foot line.
    private fun card(id: String, kind: DecisionKind, why: String = "") = DecisionCard(
        id = id, kind = kind, title = id, why = why, taskId = null, yesLabel = "Go through", laterLabel = "Later",
        openLabel = "Open Lists", yes = DecisionEffect.OPEN_LISTS, later = DecisionEffect.SET_ASIDE,
        open = DecisionEffect.OPEN_LISTS, urgent = false,
    )

    @Test fun theListsCardBecomesOneRow() {
        val lists = card(NeedsYouStackRules.LISTS_ID, DecisionKind.LISTS, "2 to chase")
        val task = card("t1", DecisionKind.OVERDUE)
        val (row, rest) = R.splitLists(listOf(task, lists))
        assertEquals(lists, row)
        assertEquals(listOf(task), rest)
        assertEquals("2 to chase from your lists", DateGlue.plain(R.listsLead(row!!.why)))
        assertEquals("From your lists", R.listsLead(" "))
        assertEquals(null to listOf(task), R.splitLists(listOf(task)))
    }

    @Test fun toDecidesPeekSaysWhatIsReallyInIt() {
        val lists = card(NeedsYouStackRules.LISTS_ID, DecisionKind.LISTS, "1 renewal due")
        assertEquals("1 approval · 2 tasks · 1 renewal due from your lists",
            R.decidePeekOf(1, 0, 0, listOf(card("a", DecisionKind.OVERDUE), card("b", DecisionKind.DUE_TODAY), lists)))
        assertEquals("1 request · 1 task", R.decidePeekOf(0, 1, 0, listOf(card("a", DecisionKind.CONFLICT))))
        assertEquals("", R.decidePeekOf(0, 0, 0, emptyList()))
    }

    private fun person(name: String, messages: Int, urgent: Boolean = false) = PersonSummary(
        personName = name, isFamily = false, urgent = urgent, messages = messages, missedCalls = 0,
        apps = listOf(CaptureApp.WHATSAPP), firstAtMs = 0, latestAtMs = 0, latestText = null,
        items = listOf(CapturedItem("i-$name", CaptureApp.WHATSAPP, CaptureKind.MESSAGE, name, "Hi", null, 0L)),
    )

    @Test fun theAfterWorkCardBecomesTheFootLine() {
        assertEquals(null, R.afterWorkFoot(AfterWorkSummary(emptyList()), "At work · 3 held for later"))
        val summary = AfterWorkSummary(listOf(person("Alex", 3, urgent = true), person("Sam", 2)))
        assertEquals("At work until 17:30 · 37 held for later ›", R.afterWorkFoot(summary, "At work until 17:30 · 37 held for later"))
        assertEquals("While you were at work · 2 people · 5 messages · 1 urgent ›", R.afterWorkFoot(summary, null))
        assertEquals("While you were at work · 1 person · 2 messages ›", R.afterWorkFoot(AfterWorkSummary(listOf(person("Sam", 2))), null))
    }

    private fun mail(id: String, from: String, scam: Boolean = false) =
        MailNeedsRow(id, from, "Personal · 09:12", "Lunch $id", null, false, "spoken $id", scam = scam, time = "09:12")

    @Test fun mailRowsAreSenderTimeAndSubjectOnly() {
        val row = R.mailRow(mail("a", "Sam Taylor").copy(preview = "Hi Meka, the card ending 1234"))
        assertEquals("Sam Taylor", row.from)
        assertEquals("09:12", row.time)
        assertEquals("Lunch a", row.subject)
        assertEquals(null, row.flag)
        assertEquals("Sam Taylor, Lunch a, 09:12", row.spoken)
        assertFalse(row.spoken.contains("1234"))
        val scam = R.mailRow(mail("b", "PayPal", scam = true))
        assertEquals("Possible scam", scam.flag)
        assertTrue(scam.spoken.startsWith("Possible scam, PayPal"))
        assertEquals("(no subject)", R.mailRow(mail("c", "Jo").copy(subject = " ")).subject)
    }

    @Test fun theTenMinuteInboxLeadsOnlyWhileDueAndNotRunning() {
        assertEquals("Ten-minute inbox · one at a time", R.mailLead(momentDue = true, running = false))
        assertEquals(null, R.mailLead(momentDue = true, running = true))
        assertEquals(null, R.mailLead(momentDue = false, running = false))
    }

    @Test fun mailPeekSaysTheMomentThenWho() {
        val rows = listOf(mail("a", "Sam"), mail("b", "School"), mail("c", "School"), mail("d", "Council"), mail("e", "Gym"))
        assertEquals("Ten-minute inbox · about 2 min each · Sam, School, Council + 1 more · 1 to chase",
            R.mailPeek(true, rows, "1 to chase"))
        assertEquals("Sam", R.mailPeek(false, rows.take(1), null))
    }

    @Test fun mailPagesFiveAtATimeThroughEveryRow() {
        val every = (1..14).map { mail("m$it", "Sender $it") }
        val p = R.page(every.size, 2)
        assertEquals("11–14 of 14", p.label)
        assertEquals(listOf("m11", "m12", "m13", "m14"), p.of(every).map { it.id })
    }

    @Test fun answeredRowsMakeRoomForTheNextOnes() {
        val every = (1..7).map { mail("m$it", "S$it") }
        val card = MailNeedsCard(MailNeedsRules.TITLE, "7 emails need you", every.take(5), null, null, count = 7, every = every)
        val left = InstantMailRules.needs(card, every.take(5).map { it.id }.toSet())!!
        assertEquals(listOf("m6", "m7"), left.rows.map { it.id })
        assertEquals(listOf("m6", "m7"), left.every.map { it.id })
        assertEquals(null, InstantMailRules.needs(card, every.map { it.id }.toSet()))
    }

    private fun facts(
        decide: Int = 0, foot: String? = null, messages: List<String> = emptyList(), fyi: List<String> = emptyList(),
        chats: Int = 0, mailAny: Boolean = false, mailRows: Int = 0, renewals: List<String>? = null, tidied: Boolean = false,
        school: Int = 0, scams: Int = 0,
    ) = NeedsYouGroupFacts(decide, if (decide > 0) "$decide tasks" else "", foot, messages, fyi, chats,
        if (chats > 0) "Five-a-side" else "", mailAny, mailRows, if (mailAny) "Sam" else "", mailRows, renewals, tidied,
        if (tidied) 12 else 0, if (tidied) "12 tidied" else "", school, if (school > 0) "Christmas fair" else "",
        scams, if (scams > 0) "Invest Co" else "")

    /**
     * Walk-through 2026-12-06 A3: a possible scam waiting on him is its own box, between Mail to answer and the
     * renewals, never inside Mail tidied today (whose count stays today's tidies); the Mail chip shows it.
     */
    @Test fun possibleScamsAreTheirOwnBoxNotTidied() {
        val f = facts(mailAny = true, renewals = listOf("Streamly"), tidied = true, scams = 1)
        assertEquals(listOf(NeedsYouGroup.MAIL, NeedsYouGroup.SCAMS, NeedsYouGroup.RENEWALS, NeedsYouGroup.TIDIED),
            R.present(f, NeedsYouFilter.ALL))
        assertEquals(listOf(NeedsYouGroup.MAIL, NeedsYouGroup.SCAMS, NeedsYouGroup.RENEWALS, NeedsYouGroup.TIDIED),
            R.present(f, NeedsYouFilter.MAIL))
        val closed = R.headOf(NeedsYouGroup.SCAMS, f, emptySet(), 0, 0, 0)
        assertEquals("Possible scams to check", closed.title)
        assertEquals("1", closed.count)
        assertEquals("Invest Co", closed.peek)
        assertEquals("12", R.headOf(NeedsYouGroup.TIDIED, f, emptySet(), 0, 0, 0).count)
        assertEquals(listOf(NeedsYouGroup.MAIL, NeedsYouGroup.TIDIED), R.present(facts(mailAny = true, tidied = true), NeedsYouFilter.ALL))
        assertFalse(NeedsYouGroup.SCAMS in R.DEFAULT_OPEN)
        assertEquals(setOf(NeedsYouGroup.SCAMS, NeedsYouGroup.SCHOOL), R.decode("scams"))
    }

    @Test fun theSchoolsEmailsComeFirstWithTheirCount() {
        val f = facts(decide = 1, mailAny = true, school = 2)
        assertEquals(listOf(NeedsYouGroup.SCHOOL, NeedsYouGroup.DECIDE, NeedsYouGroup.MAIL), R.present(f, NeedsYouFilter.ALL))
        assertEquals(listOf(NeedsYouGroup.SCHOOL, NeedsYouGroup.DECIDE), R.present(f, NeedsYouFilter.DECIDE))
        assertEquals(listOf(NeedsYouGroup.MAIL), R.present(f, NeedsYouFilter.MAIL))
        val closed = R.headOf(NeedsYouGroup.SCHOOL, f, emptySet(), 0, 0, 0)
        assertEquals("2", closed.count)
        assertEquals("From the school", closed.title)
        assertEquals("Christmas fair", closed.peek)
        assertEquals("From the school, 2. Closed. Christmas fair.", closed.spoken)
        // Nothing from the school: no box.
        assertEquals(listOf(NeedsYouGroup.DECIDE, NeedsYouGroup.MAIL), R.present(facts(decide = 1, mailAny = true), NeedsYouFilter.ALL))
        assertEquals("2 from the school · 1 to decide · 3 mail", R.subtitle(1, 0, 0, 3, 0, 2))
        assertEquals("1 from the school", R.subtitle(0, 0, 0, 0, 0, 1))
        assertEquals(R.subtitle(1, 0, 0, 3, 0), R.subtitle(1, 0, 0, 3, 0, 0))
    }

    @Test fun macGroupsArePresentOnlyWithSomethingInThem() {
        val f = facts(decide = 2, messages = listOf("Alex"), fyi = listOf("Sam"), mailAny = true, tidied = true)
        assertEquals(listOf(NeedsYouGroup.DECIDE, NeedsYouGroup.MESSAGES, NeedsYouGroup.FYI, NeedsYouGroup.MAIL, NeedsYouGroup.TIDIED),
            R.present(f, NeedsYouFilter.ALL))
        assertEquals(listOf(NeedsYouGroup.MAIL, NeedsYouGroup.TIDIED), R.present(f, NeedsYouFilter.MAIL))
        assertEquals(listOf(NeedsYouGroup.DECIDE), R.present(facts(foot = "At work until 17:30 · 3 held for later ›"), NeedsYouFilter.ALL))
        assertEquals(emptyList(), R.present(facts(), NeedsYouFilter.ALL))
        assertEquals(listOf(NeedsYouGroup.RENEWALS), R.present(facts(renewals = listOf("Streamly")), NeedsYouFilter.ALL))
    }

    @Test fun macHeadsMatchTheFolds() {
        val names = (1..7).map { "Person $it" }
        val f = facts(decide = 0, foot = "While you were at work · 2 people ›", messages = names, fyi = listOf("Sam", "Jo"),
            chats = 2, mailAny = true, mailRows = 12, renewals = listOf("Streamly", "Music Plus"))
        val closed = emptySet<NeedsYouGroup>()
        assertEquals("While you were at work · 2 people", R.headOf(NeedsYouGroup.DECIDE, f, closed, 0, 0, 0).peek)
        val msgs = R.headOf(NeedsYouGroup.MESSAGES, f, closed, 0, 0, 0)
        assertEquals("7", msgs.count)
        assertEquals("Person 1, Person 2, Person 3, Person 4 + 3 more", msgs.peek)
        assertEquals("", R.headOf(NeedsYouGroup.MESSAGES, f, setOf(NeedsYouGroup.MESSAGES), 1, 0, 0).peek)
        assertTrue(R.headOf(NeedsYouGroup.MESSAGES, f, setOf(NeedsYouGroup.MESSAGES), 1, 0, 0).spoken.endsWith("Showing 6–7 of 7."))
        assertEquals("No reply needed · Sam, Jo", R.headOf(NeedsYouGroup.FYI, f, closed, 0, 0, 0).peek)
        assertEquals("", R.headOf(NeedsYouGroup.FYI, f, setOf(NeedsYouGroup.FYI), 0, 0, 0).peek)
        assertEquals("", R.headOf(NeedsYouGroup.MAIL, f, setOf(NeedsYouGroup.MAIL), 0, 0, 0).peek)
        // Slice 4b (the Mac pages Mail to answer too): the last page, and no page line while the ten-minute inbox runs.
        assertTrue(R.headOf(NeedsYouGroup.MAIL, f, setOf(NeedsYouGroup.MAIL), 0, 0, 2).spoken.endsWith("Showing 11–12 of 12."))
        assertEquals("", R.headOf(NeedsYouGroup.MAIL, f.copy(mailRows = 0), setOf(NeedsYouGroup.MAIL), 0, 0, 0).peek)
        assertEquals("Streamly, Music Plus · nothing added until you tap Add", R.headOf(NeedsYouGroup.RENEWALS, f, closed, 0, 0, 0).peek)
        assertEquals("Five-a-side", R.headOf(NeedsYouGroup.CHATS, f, closed, 0, 0, 0).peek)
    }

    @Test fun chatsPeekNamesTheGroupsThenDiscord() {
        assertEquals("Five-a-side, Parents · 3 new in 2 channels", R.chatsPeek(listOf("Five-a-side", "Parents"), "3 new in 2 channels"))
        assertEquals("Five-a-side", R.chatsPeek(listOf("Five-a-side"), null))
        assertEquals("", R.chatsPeek(emptyList(), " "))
    }

    @Test
    fun toDecideHasOneGoldButton() {
        // Walk-through 2026-12-01 A16: Go through steps back while anything waits for an answer; only the first answer is gold.
        assertTrue(R.listsLeadGold(decisions = 0))
        assertFalse(R.listsLeadGold(decisions = 1))
        assertTrue(R.decisionGold(before = 0))
        assertFalse(R.decisionGold(before = 1))
        assertFalse(R.decisionGold(before = 4))
    }

    // Walk-through 2026-12-06 A13: an open thin row with nothing of its own to add puts its answers straight under it.
    @Test fun anOpenThinRowAddsOnlyItsOwnLines() {
        val plain = MailNeedsRow(id = "m1", from = "Alex", line = "Personal · 09:41", subject = "Lunch on Friday?", preview = null, business = false, spoken = "Alex, Lunch on Friday?")
        assertFalse(MailThinRowRules.hasLines(plain))
        assertTrue(MailThinRowRules.hasLines(plain.copy(warning = "Log in yourself, not from the email's link")))
        assertTrue(MailThinRowRules.hasLines(plain.copy(asksToMeet = true)))
        assertTrue(MailThinRowRules.hasLines(plain.copy(pickedLine = "They picked Fri 12:30")))
        assertTrue(MailThinRowRules.hasLines(plain.copy(notice = "Didn't send")))
        assertTrue(MailThinRowRules.hasLines(plain.copy(wants = "A yes or no")))
        assertTrue(MailThinRowRules.hasLines(plain.copy(note = "Note to self · a link")))
        assertTrue(MailThinRowRules.hasLines(plain.copy(security = "From the real bank")))
    }

    @Test fun theEmptyLineAndComingUpStayOutOfABoxedPage() {
        // Walk-through 2026-12-13 A10: "Nothing to decide / Still waiting on you: …" only where no box is shown.
        assertTrue(R.clearShown(0))
        assertFalse(R.clearShown(1))
        assertFalse(R.clearShown(3))
        // To decide holds decisions only: Coming up's reminder isn't drawn in its box.
        assertFalse(R.DECIDE_HOLDS_COMING_UP)
    }

    /** Found and fixing, week 10, A10 (g01 5): a box's last row or pill sits as far over its edge as the pager does. */
    @Test fun theLastThingInABoxEndsItWithNoBand() {
        assertTrue(R.BOX_LAST_TAP_BLEEDS)
        assertEquals(R.MAIL_PAGER_GAP_DP, R.BOX_LAST_GAP_DP)
        // One possible scam, or one email to answer: its row is the box's last thing.
        assertTrue(R.mailRowEndsBox(pages = 1, draftBar = false, lineUnder = false, cardUnder = false))
        // A pager, Draft replies, a snoozed or held line, or Time to chase under it: the row isn't last.
        assertFalse(R.mailRowEndsBox(pages = 2, draftBar = false, lineUnder = false, cardUnder = false))
        assertFalse(R.mailRowEndsBox(pages = 1, draftBar = true, lineUnder = false, cardUnder = false))
        assertFalse(R.mailRowEndsBox(pages = 1, draftBar = false, lineUnder = true, cardUnder = false))
        assertFalse(R.mailRowEndsBox(pages = 1, draftBar = false, lineUnder = false, cardUnder = true))
        // "No drafts ⓘ" at the foot of Mail to answer, unless a line or Time to chase sits under it.
        assertTrue(R.draftBarEndsBox(lineUnder = false, cardUnder = false))
        assertFalse(R.draftBarEndsBox(lineUnder = true, cardUnder = false))
        assertFalse(R.draftBarEndsBox(lineUnder = false, cardUnder = true))
        // One decision with "To a day…" under it and nothing else in To decide.
        assertTrue(R.stackEndsBox(shown = 1, working = 0, comingUp = 0, footLine = false))
        assertFalse(R.stackEndsBox(shown = 3, working = 0, comingUp = 0, footLine = false))
        assertFalse(R.stackEndsBox(shown = 1, working = 1, comingUp = 0, footLine = false))
        assertFalse(R.stackEndsBox(shown = 1, working = 0, comingUp = 2, footLine = false))
        assertFalse(R.stackEndsBox(shown = 1, working = 0, comingUp = 0, footLine = true))
    }
}
