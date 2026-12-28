package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LoneWordGlueTest {
    private val nb = LifeTileRules.GLUE

    @Test
    fun theLastTwoWordsGoDownTogether() {
        assertEquals("When Obi says something out loud on${nb}his${nb}own", LoneWordGlue.kept(SpeakUpRules.ROW_LINE))
        assertEquals("Gmail and${nb}Outlook${nb}·${nb}read, tidied, sent only on${nb}your${nb}tap", LoneWordGlue.kept(MailAccountRules.ROW_LINE))
    }

    @Test
    fun aShortLastPairTakesTheWordBeforeIt() {
        // Walk-through 2026-11-15, A15: "within a minute / or two" and "updated / just now".
        val reading = LoneWordGlue.kept(TradingTracker.WAITING)
        assertTrue(reading.endsWith("minute${nb}or${nb}two"), reading)
        val updated = LoneWordGlue.kept("0x12…cd34 · \$5,038.20 · updated just now")
        assertTrue(updated.endsWith("updated${nb}just${nb}now"), updated)
        // A joiner or a figure before the pair stays as it was.
        assertTrue(LoneWordGlue.kept("Holiday plan · £185 to go").endsWith("£185 to${nb}go") || LoneWordGlue.kept("Holiday plan · £185 to go").endsWith("to${nb}go"))
    }

    @Test
    fun aDateEndingTheLineGoesDownWithTheWordBeforeIt() {
        // A15: "Card · Imported / Wed 21 Oct" on Accounts.
        val l = LoneWordGlue.kept("Card · Imported Wed 21 Oct")
        assertTrue(l.endsWith("Imported${nb}Wed${nb}21${nb}Oct"), l)
        val sheet = LoneWordGlue.kept("Current account · 18 payments · imported Wed 21 Oct")
        assertTrue(sheet.endsWith("imported${nb}Wed${nb}21${nb}Oct"), sheet)
        // Too long a run to hold with the date: the last two words still go down together as before.
        val long = LoneWordGlue.kept("Statement from Mortgageaccountholders Wed 21 Oct")
        assertTrue(long.endsWith("21${nb}Oct") && !long.contains("Mortgageaccountholders${nb}"), long)
    }

    @Test
    fun aFigureNeverEndsALine() {
        // Walk-through 2026-11-15, A15 part 2: the cover screen left a figure at a line's end.
        val sched = LoneWordGlue.kept("SCHEDULE · 1 ALL DAY · AT WORK UNTIL 17:30 · 2 EVENTS")
        assertTrue(sched.endsWith("17:30${nb}·${nb}2${nb}EVENTS"), sched)
        assertTrue(LoneWordGlue.kept("Thu 22 Oct · 2 tasks · 1 bill due").endsWith("1${nb}bill${nb}due"))
        assertTrue(LoneWordGlue.measured("1 h 30 a week · 5 lessons left").contains("5${nb}lessons"))
        assertTrue(LoneWordGlue.kept("Say nothing for 6 seconds and it stops").contains("6${nb}seconds"))
        val act = LoneWordGlue.kept("This week: 1 reminder (1 digest) · 3 changes · 2 calls stopped.")
        assertTrue(act.contains("1${nb}reminder") && act.contains("2${nb}calls"), act)
        // A price and its period go down together.
        val renews = LoneWordGlue.kept("Renews Tue 3 Nov · £10.99 a month · Subscription")
        assertTrue(renews.contains("a${nb}month") && renews.endsWith("month${nb}·${nb}Subscription"), renews)
        // A figure before a joiner stays free.
        assertEquals("Spent 12 · then more", LoneWordGlue.dotsHeld(LoneWordGlue.figuresHeld("Spent 12 · then more")).replace(nb, " "))
        assertFalse(LoneWordGlue.figuresHeld("Spent 12 · then").contains("12$nb·"))
    }

    @Test
    fun aShareOfATimeGoesDownWhole() {
        // A15 part 2: Week ahead's "family 0 h / of 8 h" and "45 min / of 8 h".
        assertTrue(LoneWordGlue.measured("Balance · family 0 h of 8 h").endsWith("0${nb}h${nb}of${nb}8${nb}h"))
        assertTrue(LoneWordGlue.measured("Balance · family 45 min of 8 h").contains("45${nb}min${nb}of${nb}8${nb}h"))
    }

    @Test
    fun aPhraseThatReadsAsOneGoesDownWhole() {
        // A15 part 3: Needs you's hint ended a line on "‹ ›" over "for the next ·"; the inbox lead read "one / at a time".
        val hint = LoneWordGlue.measured("Tap a heading to open or close it · up to 5 in a page, ‹ › for more · it remembers")
        assertTrue(hint.contains("‹${nb}›${nb}for${nb}more${nb}·${nb}"))
        assertTrue(LoneWordGlue.kept(NeedsYouGroupRules.MAIL_LEAD).contains("one${nb}at${nb}a${nb}time"))
        // A sentence's last word never ends alone: "decisions land / here." goes down as "land here.".
        assertTrue(LoneWordGlue.measured(NeedsYouStackRules.EMPTY_CAPTION).endsWith("land${nb}here."))
        // Elsewhere the words are untouched.
        assertEquals("one at", LoneWordGlue.phrasesHeld("one at"))
    }

    @Test
    fun watchsSummaryHoldsUpNextWhole() {
        // Week 6, A20 (g3b 12): Watch read "it shows Up / next and takes Done"; the screen's name goes down whole.
        val one = WatchLinkRules.view(
            listOf(LinkedWatch("watch0123456789abcdef", "Galaxy Watch", 0L)), 0L, LocalCalendar.UTC,
        ).summary
        assertEquals("Galaxy Watch is linked · it shows Up next and takes Done", one)
        val kept = LoneWordGlue.kept(one)
        assertTrue(kept.contains("Up${nb}next"), kept)
        assertEquals(one, DateGlue.plain(kept))
        // The label on its own is left as it is (Today's card says "Up next").
        assertEquals("Up next", LoneWordGlue.kept("Up next"))
        // Laid at its dot too, each part still reads whole.
        assertTrue(LoneWordGlue.partHeld(one).contains("Up${nb}next"))
    }

    @Test
    fun shutdownsEmptyDayLineBreaksOnlyAtItsDot() {
        // Week 6, A20 (g3b 12): "Nothing ticked off today · some days / are like that". Laid at its dot, a narrow card
        // reads "Nothing ticked off today" over "some days are like that", no dot at either end.
        val line = ShutdownRules.NOTHING_DONE
        val laid = DotBreak.laid(line, { s -> s.split(DotBreak.BREAK).sumOf { (it.length + 29) / 30 } }, LoneWordGlue::partHeld)
        assertEquals(listOf("Nothing ticked off today", "Some days are like that"), DotBreak.lines(laid))
        assertEquals(line, DotBreak.plain(laid))
    }

    @Test
    fun setupsCountAndAsksTilesKeepTheirLastWords() {
        // A15 part 5: Setup's head read "… 3 come later · 1 / couldn't be checked"; the count goes down with its phrase.
        val setup = LoneWordGlue.kept(SetupRules.summaryLine(done = 20, left = 0, later = 3, unknown = 1))
        assertTrue(setup.endsWith("1${nb}couldn't${nb}be${nb}checked"), setup)
        // Ask's welcome "each takes a / minute", Countdowns' "Christmas in 65 / days", People's "waiting for / 1 · +1".
        assertTrue(LifeTileRules.shown(LifeTileRules.WELCOME).endsWith("takes${nb}a${nb}minute"))
        assertTrue(LifeTileRules.shown("Christmas in 65 days").endsWith("in${nb}65${nb}days"))
        assertTrue(LifeTileRules.shown("Alex · waiting for 1" + LifeTileRules.more(1)).endsWith("for${nb}1${nb}·${nb}+1"))
        // The words themselves never change.
        assertEquals("Christmas in 65 days", DateGlue.plain(LifeTileRules.shown("Christmas in 65 days")))
    }

    @Test
    fun monthsAsMoStayWithTheirNumber() {
        // A15: Clear my cards' Debt-free tile "Dec 2027 · 14 / mo".
        assertEquals("Dec${nb}2027 · 14${nb}mo", PhraseGlue.kept("Dec 2027 · 14 mo"))
    }

    @Test
    fun noLineStartsWithADot() {
        assertEquals("Waiting for${nb}·${nb}Someday${nb}· Decisions${nb}·${nb}Renewals", LoneWordGlue.kept("Waiting for · Someday · Decisions · Renewals"))
    }

    @Test
    fun aDotStaysWithTheWordsEitherSide() {
        assertEquals("Instant updates${nb}·${nb}last push 16:55 ago${nb}today", LoneWordGlue.kept("Instant updates · last push 16:55 ago today"))
        assertEquals("jordan@example.com${nb}· sign-in expired${nb}·${nb}sign in${nb}again", LoneWordGlue.kept("jordan@example.com · sign-in expired · sign in again"))
        assertEquals("Fri${nb}13${nb}Nov${nb}·${nb}09:00", LoneWordGlue.kept("Fri 13 Nov · 09:00"))
        assertEquals("a·b stays", LoneWordGlue.kept("a·b stays"))
    }

    @Test
    fun aLongLineKeepsSomewhereToBreak() {
        // CI run 1110: holding both dots and the last words made Health's whole row one run, broken mid-time ("0" alone).
        assertEquals("Google${nb}· jordan@example.com${nb}· synced${nb}17:10", LoneWordGlue.kept("Google · jordan@example.com · synced 17:10"))
        assertEquals("Connected${nb}·${nb}synced${nb}17:10", LoneWordGlue.kept("Connected · synced 17:10"))
        val long = "Sam rings from bbbbbbbbbbbbbbbbbbbbbb${nb}·${nb}cc dd"
        assertEquals(long, LoneWordGlue.kept(long))
    }

    @Test
    fun aDotStartingALineIsSeen() {
        assertTrue(LoneWordGlue.dotStartsLine("· last push 16:55"))
        assertTrue(LoneWordGlue.dotStartsLine("${nb}· last push"))
        assertFalse(LoneWordGlue.dotStartsLine("Outlook sign-in expired ·"))
        assertFalse(LoneWordGlue.dotStartsLine("expired${nb}·${nb}sign in"))
    }

    @Test
    fun shortLinesAndLongPairsAreLeftAlone() {
        assertEquals("Connected accounts", LoneWordGlue.kept("Connected accounts"))
        assertEquals("Talk", LoneWordGlue.kept("Talk"))
        assertEquals("See notifications-and-digests extraordinarily", LoneWordGlue.kept("See notifications-and-digests extraordinarily"))
    }

    @Test
    fun datesAndNumbersStayWholeToo() {
        // A15: the date takes the word before it down with it.
        assertEquals("Next one due${nb}Fri${nb}13${nb}Nov", LoneWordGlue.kept("Next one due Fri 13 Nov"))
        assertEquals("Ring Sam on${nb}07700${nb}900123", LoneWordGlue.kept("Ring Sam on 07700 900123"))
    }

    @Test
    fun aloneIsOneWordOnItsLine() {
        assertTrue(LoneWordGlue.alone("own"))
        assertFalse(LoneWordGlue.alone("his${nb}own"))
        assertFalse(LoneWordGlue.alone("your tap"))
    }

    // Walk-through 2026-11-08, A14: Calendars' "→" alone at a line's start, and "work's" alone under the weather line.
    @Test
    fun anArrowStaysWithTheWordBeforeIt() {
        val s = LoneWordGlue.kept(PhoneCalendarRules.DENIED_LINE)
        assertFalse(s.split(' ').any { it == "→" || it.startsWith("→") }, "an arrow can start a line in \"$s\"")
        assertEquals(PhoneCalendarRules.DENIED_LINE, DateGlue.plain(s))
        assertTrue(LoneWordGlue.dotStartsLine("→ Permissions."))
    }

    @Test
    fun thePossessivePairGoesDownTogether() {
        assertTrue(LoneWordGlue.kept("Off · the weather is home's and work's").endsWith("and${nb}work's"))
    }

    // Walk-through 2026-11-08, A28: Health's "can't see notifications ·" and the call card's "Obi found … · on".
    @Test
    fun aDotTakesTheWordAfterALongWord() {
        val s = LoneWordGlue.kept("Navilife can't see notifications · messages aren't captured")
        assertTrue(s.contains("notifications${nb}·${nb}messages"), s)
        assertEquals("Navilife can't see notifications · messages aren't captured", DateGlue.plain(s))
    }

    @Test
    fun aSmallWordLeadsIntoTheNext() {
        val s = LoneWordGlue.kept("Obi found 01134 960123 on rosaskitchen.example · check it's theirs")
        assertTrue(s.contains("on${nb}rosaskitchen.example"), s)
        assertTrue(LoneWordGlue.kept("Reminder set on both devices").contains("on${nb}both"))
        // Just after a dot the small word is left for the dot, so a chain of dots still has somewhere to break.
        val chain = LoneWordGlue.kept("Sam's birthday · Sun 25 Oct · in 4 days · no gift ideas yet")
        assertTrue(chain.contains("·${nb}in"), chain)
        assertFalse(chain.contains("birthday${nb}·${nb}Sun"), chain)
        assertEquals("Turn it on", DateGlue.plain(LoneWordGlue.kept("Turn it on")))
        assertFalse(LoneWordGlue.leadsHeld("on").contains(nb))
    }

    @Test
    fun aPercentageTakesTheWordAfterIt() {
        val foot = LoneWordGlue.measured(MoneyCards.FOOT)
        assertTrue(foot.contains("0%${nb}ends"), foot)
        assertEquals(MoneyCards.FOOT, DateGlue.plain(foot))
        assertEquals("a drop 10% · a big order", LoneWordGlue.percentsHeld("a drop 10% · a big order"))
        assertTrue(LoneWordGlue.measured("Pitch · 10% higher").endsWith("10%${nb}higher"))
    }

    // A28 slice 5: Ask Obi's foot ended a line on "Not" over "financial advice.".
    @Test
    fun aShortLastSentenceGoesDownWhole() {
        // (Week 5, A15 took the sentence off the sheet's foot; the rule is kept on the line as it was.)
        val was = "Sums are worked out on this device. Anything else goes to Obi with your monthly totals and payees, never your accounts or balances. Not financial advice."
        val foot = LoneWordGlue.measured(was)
        assertTrue(foot.endsWith("Not${nb}financial${nb}advice."), foot)
        assertEquals(was, DateGlue.plain(foot))
        // A last sentence too long to hold keeps only its last two words together.
        val long = LoneWordGlue.kept("All done. Remember everything tomorrow.")
        assertFalse(long.contains("Remember$nb"), long)
        // No sentence end before: as before.
        assertFalse(LoneWordGlue.kept("Read the not financial advice").contains("not$nb"))
    }

    // A15 part 4: Obi on calls read "Obi can ring businesses after / your tap"; a pair led by "your" takes the word before.
    @Test
    fun aPairLedByYourTakesTheWordBefore() {
        val sub = LoneWordGlue.kept(CallsSettingsRules.BOOKING_SUB)
        assertTrue(sub.endsWith("after${nb}your${nb}tap"), sub)
        assertEquals(CallsSettingsRules.BOOKING_SUB, DateGlue.plain(sub))
        assertTrue(LoneWordGlue.kept("Cap a category for the month").endsWith("for${nb}the${nb}month"))
        // Not when the held run would be too long.
        assertFalse(LoneWordGlue.kept("Ask before extraordinarily the questions").contains("extraordinarily$nb"))
        // No determiner: the last two words only, as before.
        assertFalse(LoneWordGlue.kept("Pick something nice today").contains("something$nb"))
    }

    // Walk-through 2026-11-15, g7 7: Dinners' empty line ("+ Add one with its / ingredients"), Emergency's summary ("on
    // their family / page") and the fuel sheet's line ("about 1 km is / sent") each go down with the words before them.
    @Test
    fun lifePagesLastWordsGoDownTogether() {
        assertTrue(LoneWordGlue.kept(MealsPageRules.EMPTY_SUMMARY).endsWith(" in${nb}one${nb}tap."), LoneWordGlue.kept(MealsPageRules.EMPTY_SUMMARY))
        assertTrue(LifePageRules.shown(MealsPageRules.EMPTY_SUMMARY).endsWith(" in${nb}one${nb}tap."), LifePageRules.shown(MealsPageRules.EMPTY_SUMMARY))
        assertTrue(LoneWordGlue.kept("2 lines · your partner sees it read-only on their family page").endsWith("family${nb}page"))
        assertTrue(LoneWordGlue.measured(FuelRules.NO_LOCATION_LINE).endsWith("km${nb}is${nb}sent"))
        assertEquals(FuelRules.NO_LOCATION_LINE, DateGlue.plain(LoneWordGlue.measured(FuelRules.NO_LOCATION_LINE)))
    }

    // A15 part 7 (reviewers g5b 8, g6b 9, g4a 14): an article or "+" never ends a line mid-sentence ("+ Add a / birthday",
    // "hold the / 🎙", "hold its / ≡"); "her", "this" and "that" stay free, and a word after a dot stays for the dot.
    @Test
    fun anArticleOrAPlusLeadsTheWordAfterIt() {
        val gifts = LoneWordGlue.kept(GiftsPageRules.COMING_EMPTY)
        assertTrue(gifts.contains("+${nb}Add a${nb}birthday"), gifts)
        assertTrue(LoneWordGlue.kept(VoiceNoteRules.EMPTY).contains("the${nb}🎙"))
        assertTrue(LoneWordGlue.kept(DayListBoardRules.HINT).contains("its${nb}≡"))
        assertTrue(LoneWordGlue.kept("Ask her about the plan for next week").contains("her about"))
        assertTrue(LoneWordGlue.kept("Off · the weather is home's and work's").startsWith("Off${nb}·${nb}the weather"))
        assertEquals(GiftsPageRules.COMING_EMPTY, DateGlue.plain(gifts))
    }

    // A15 part 4: the card sheet's APR hint ended on "on Plan)" alone on the cover; it now ends on Clear my cards.
    @Test
    fun theAprHintEndsOnClearMyCards() {
        val hint = LoneWordGlue.measured("APR, e.g. 24.9% (for Clear my cards)")
        assertTrue(hint.endsWith("my${nb}cards)"), hint)
        assertFalse(hint.contains("Plan"))
    }

    // A15 part 8 (walk-through g5b 8): Activity's week line could break "(1 / digest)", Voice's memory line "where you
    // left / off · 3 notes".
    @Test
    fun aBracketedFigureAndLeftOffGoDownWhole() {
        val week = LoneWordGlue.measured("What Navilife did and why. This week: 1 reminder (1 digest) · 3 changes · 2 calls stopped.")
        assertTrue(week.contains("(1${nb}digest)"), week)
        assertTrue(week.contains("2${nb}calls"), week)
        val memory = LoneWordGlue.kept(CompanionMemoryRules.onLine(3))
        assertTrue(memory.contains("left${nb}off"), memory)
        assertTrue(memory.endsWith("3${nb}notes"), memory)
        assertEquals(CompanionMemoryRules.onLine(3), DateGlue.plain(memory))
        // A bracket alone is no figure.
        assertFalse(LoneWordGlue.kept("Open the list (it saves) and close it").contains("(it${nb}saves)"))
    }

    @Test
    fun aNumberedPartKeepsItsNameAndAndLeadsItsWord() {
        // Walk-through 2026-11-15, A15 (g4b 9): Study's "Next: Pivot tables · Module 2: / Core skills".
        val next = LoneWordGlue.measured("Next: Pivot tables · Module 2: Core skills")
        assertTrue(next.contains("Module${nb}2:${nb}Core${nb}skills"), next)
        assertEquals("Next: Pivot tables · Module 2: Core skills", DateGlue.plain(next))
        // A long name keeps only its first word with the label.
        val long = LoneWordGlue.kept("Module 3: Advanced formulas and lookups for beginners")
        assertTrue(long.contains("Module${nb}3:${nb}Advanced "), long)
        // "Welcome and / setup · 30 min" (g4b 9) and the Agenda's "design and / engineering leads" (g4a 14).
        assertTrue(LoneWordGlue.measured("Welcome and setup · 30 min").contains("and${nb}setup"))
        assertTrue(LoneWordGlue.kept("Quarterly planning with the design and engineering leads").contains("and${nb}engineering"))
        // A plain number after a label word that isn't a part stays free.
        assertFalse(LoneWordGlue.kept("Room 2: Core skills today").contains("Room${nb}2"))
    }

    @Test
    fun aTitleLetsAHoldGoRatherThanTakeAnExtraLine() {
        // Walk-through 2026-12-01, A20 (g3a 7, g4a 13): "Quarterly planning with / the design / and engineering leads".
        val title = "Quarterly planning with the design and engineering leads"
        // Greedy wrapping at [width] characters a line, breaking only at plain spaces (as a screen does).
        fun lines(width: Int) = { s: String ->
            var n = 1
            var at = 0
            for (w in s.split(' ')) {
                at = if (at == 0) w.length else if (at + 1 + w.length <= width) at + 1 + w.length else { n++; w.length }
            }
            n
        }
        val held = LoneWordGlue.kept(title)
        assertEquals(3, lines(30)(held), held)
        val eased = LoneWordGlue.eased(title, lines(30))
        assertEquals(2, lines(30)(eased), eased)
        assertEquals("Quarterly planning with the design and${nb}engineering${nb}leads", eased)
        assertEquals(title, DateGlue.plain(eased))
        // Wide enough for one line: exactly as kept.
        assertEquals(held, LoneWordGlue.eased(title, lines(80)))
        // At any width it never takes more lines than kept, nor more than the plain words with the last ones held.
        for (w in 22..60) {
            val e = LoneWordGlue.eased(title, lines(w))
            assertTrue(lines(w)(e) <= lines(w)(held), "$w: $e")
            assertTrue(lines(w)(e) <= lines(w)("Quarterly planning with the design and engineering${nb}leads"), "$w: $e")
            assertEquals(title, DateGlue.plain(e))
        }
        // A date and the last words stay whole however the line is eased.
        val dated = LoneWordGlue.eased("Parents' evening with the head of the boys' school on Thu 22 Oct", lines(26))
        assertTrue(dated.contains("Thu${nb}22${nb}Oct"), dated)
        // "+" never lets go of its action.
        assertTrue(LoneWordGlue.eased("Tap + Add for the first one of the many things", lines(14)).contains("+${nb}Add"))
    }

    @Test
    fun aThreeLineTitleLeavesNoShortMiddleLine() {
        // Found and fixing week 9, A5 (g07 8): the Agenda's "Quarterly planning with / the design / and engineering leads"
        // at a width where the title takes three lines held or not.
        fun lines(width: Int) = { s: String ->
            var n = 1
            var at = 0
            for (w in s.split(' ')) {
                at = if (at == 0) w.length else if (at + 1 + w.length <= width) at + 1 + w.length else { n++; w.length }
            }
            n
        }
        fun laid(s: String, width: Int): List<String> {
            val out = mutableListOf<String>()
            var cur = ""
            for (w in s.split(' ')) {
                cur = if (cur.isEmpty()) w else if (cur.length + 1 + w.length <= width) "$cur $w" else { out += cur; w }
            }
            return (out + cur).map { DateGlue.plain(it) }
        }
        val title = "Quarterly planning with the design and engineering leads"
        for (w in 23..26) {
            val held = LoneWordGlue.kept(title)
            assertEquals(listOf("Quarterly planning with", "the design", "and engineering leads"), laid(held, w), "$w")
            val eased = LoneWordGlue.eased(title, lines(w))
            assertEquals(listOf("Quarterly planning", "with the design", "and engineering leads"), laid(eased, w), "$w: $eased")
            assertEquals(title, DateGlue.plain(eased))
        }
        // At every width: never more lines than kept, words unchanged, and no middle line under half the one above it
        // unless taking a word down couldn't help.
        for (w in 18..60) {
            val e = LoneWordGlue.eased(title, lines(w))
            assertTrue(lines(w)(e) <= lines(w)(LoneWordGlue.kept(title)), "$w: $e")
            assertEquals(title, DateGlue.plain(e))
        }
        // Two lines, or a measure that can't be split at its spaces, read as before.
        assertEquals("Renew the${nb}car insurance", LoneWordGlue.evened("Renew the${nb}car insurance", lines(20)))
        assertEquals("a b c", LoneWordGlue.evened("a b c", { 3 }))
    }

    @Test
    fun aTwoLineTitleNeverLeavesItsFirstWordAlone() {
        // Found and fixing week 7, A6 (g6 3): Shut down's cover read "Renew" alone over "the car insurance".
        fun lines(width: Int) = { s: String ->
            var n = 1
            var at = 0
            for (w in s.split(' ')) {
                at = if (at == 0) w.length else if (at + 1 + w.length <= width) at + 1 + w.length else { n++; w.length }
            }
            n
        }
        val title = "Renew the car insurance"
        val held = LoneWordGlue.kept(title)
        assertEquals("Renew the${nb}car${nb}insurance", held)
        assertEquals(2, lines(20)(held))
        val eased = LoneWordGlue.eased(title, lines(20))
        assertEquals("Renew the${nb}car insurance", eased)
        assertEquals(2, lines(20)(eased), eased)
        assertEquals(title, DateGlue.plain(eased))
        // Wide enough for one line, or so narrow the loose title would take three: exactly as kept.
        assertEquals(held, LoneWordGlue.eased(title, lines(30)))
        // Only a line held whole but for its first word may lay its last word alone (the screen test's allowance).
        assertTrue(LoneWordGlue.holdsAllButFirst(title))
        assertFalse(LoneWordGlue.holdsAllButFirst("Take the recycling out tonight please"))
        assertFalse(LoneWordGlue.holdsAllButFirst("Renew insurance"))
        // A date still stays whole when the first word's hold lets go.
        val dated = LoneWordGlue.eased("Pay on Thu 22 Oct", lines(12))
        assertTrue(dated.contains("Thu${nb}22${nb}Oct"), dated)
        assertEquals("Pay on Thu 22 Oct", DateGlue.plain(dated))
    }

    @Test
    fun aRowTitleNeverBreaksAfterItsFirstWordWhenPlainWordsFitTwoLines() {
        // Found and fixing week 8, A7 (g9b 1, g10 6): "Renewals / and promises from mail", "Weekends / and bank holidays":
        // a hold took every word but the first down, so the top line was one word.
        // Eased for the width, each reads as plain words wrap.
        fun lines(width: Int) = { s: String ->
            var n = 1
            var at = 0
            for (w in s.split(' ')) {
                at = if (at == 0) w.length else if (at + 1 + w.length <= width) at + 1 + w.length else { n++; w.length }
            }
            n
        }
        val cases = listOf(
            "Renewals and promises from mail" to 22,
            "Weekends and bank holidays" to 18,
        )
        for ((title, width) in cases) {
            val held = LoneWordGlue.kept(title)
            // Kept alone, the top line is the first word or two and the rest one held run.
            assertEquals(2, lines(width)(held), "$title: $held")
            val eased = LoneWordGlue.eased(title, lines(width))
            assertEquals(2, lines(width)(eased), "$title: $eased")
            assertTrue(eased != held, "$title at $width: $held")
            assertEquals(title, DateGlue.plain(eased))
            // Its top line holds more than its first word, as plain words would lay it.
            var top = ""
            for (w in eased.split(' ')) {
                if (top.isEmpty()) top = w else if (top.length + 1 + w.length <= width) top = "$top $w" else break
            }
            assertTrue(DateGlue.plain(top).count { it == ' ' } >= 1, "$title at $width: top line \"$top\" (held: $held)")
            // Wide enough for one line: exactly as kept.
            assertEquals(held, LoneWordGlue.eased(title, lines(60)))
        }
    }

    @Test
    fun aFreedRowTitleNeverLeavesItsLastWordAlone() {
        // Found and fixing week 10, A7 (g19 3): What Navilife may do's cover read "Renewals and promises from / mail".
        // Freed so its top line holds more than "Renewals", the last two words still go down together.
        fun laid(s: String, width: Int): List<String> {
            val out = mutableListOf<String>()
            var cur = ""
            for (w in s.split(' ')) {
                cur = if (cur.isEmpty()) w else if (cur.length + 1 + w.length <= width) "$cur $w" else { out += cur; w }
            }
            return (out + cur).map { DateGlue.plain(it) }
        }
        val title = "Renewals and promises from mail"
        for (width in 22..40) {
            val lines = laid(LoneWordGlue.eased(title) { laid(it, width).size }, width)
            if (lines.size == 2) {
                assertTrue(lines[0].contains(' '), "$title at $width: $lines")
                assertTrue(lines[1].contains(' '), "$title at $width: $lines")
            }
        }
        assertEquals(listOf("Renewals and promises", "from mail"), laid(LoneWordGlue.eased(title) { laid(it, 26).size }, 26))
    }

    @Test
    fun aSummaryLaidAtItsDotsKeepsItsPartsWholeAndDropsTheDot() {
        // Walk-through 2026-12-01, A20 (g3b 12): "3 office days · Alex and Sam off Fri ·" over "8 events · 1 due".
        val line = "3 office days · Alex and Sam off Fri · 8 events · 1 due"
        // A measure that fits 36 characters a line (the cover's width in body type, near enough).
        val count = { s: String -> s.split(DotBreak.BREAK).sumOf { l -> (DateGlue.plain(l).length + 35) / 36 } }
        val laid = DotBreak.laid(line, count, LoneWordGlue::partHeld)
        val lines = laid.split(DotBreak.BREAK).map { DateGlue.plain(it) }
        assertEquals(listOf("3 office days · Alex and Sam off Fri", "8 events · 1 due"), lines)
        assertFalse(lines.any { DotBreak.dotEndsLine(it) || it.trimStart().startsWith("·") }, laid)
        assertEquals(line, DotBreak.plain(laid))
        // Each part is held whole on its line, and the ranges a screen test checks read the break as a dot.
        assertTrue(laid.contains("Alex${nb}and${nb}Sam${nb}off${nb}Fri"), laid)
        assertEquals(listOf(0..12, 16..35, 37..44, 48..52), LoneWordGlue.partRanges(laid))
        // A part on its own is held whole; a long one reads as measured; a whole line reads as listed.
        assertEquals("8${nb}events", LoneWordGlue.partHeld("8 events"))
        val long = "Quarterly planning with the design and engineering leads"
        assertEquals(LoneWordGlue.measured(long), LoneWordGlue.partHeld(long))
        assertEquals(LoneWordGlue.listed(line), LoneWordGlue.partHeld(line))
        // The balance line breaks between its shares, not after a dot.
        val balance = "Balance with what's planned · family 2 h 45 of 8 h · health 30 min of 3 h · self 0 h of 2 h"
        val b = DotBreak.laid(balance, count, LoneWordGlue::partHeld).split(DotBreak.BREAK).map { DateGlue.plain(it) }
        assertTrue(b.size > 1 && b.none { DotBreak.dotEndsLine(it) }, b.toString())
    }

    @Test
    fun aSummaryWrapsOnlyBetweenItsParts() {
        // Walk-through 2026-11-22, A13: "3 office days · Alex and Sam off / Fri · 8 events" read as 8 events on Friday.
        val s = LoneWordGlue.listed("3 office days · Alex and Sam off Fri · 8 events")
        assertEquals("3${nb}office${nb}days${nb}· Alex${nb}and${nb}Sam${nb}off${nb}Fri${nb}· 8${nb}events", s)
        // The balance line's label and its share go down together.
        assertTrue(LoneWordGlue.listed("Balance with what's planned · family 2 h 45 of 8 h · self 0 h of 2 h")
            .contains("family${nb}2${nb}h${nb}45${nb}of${nb}8${nb}h${nb}·"))
        // A part longer than PART_MAX still wraps inside itself, a line with no dot reads as measured, and plain gives the line back.
        val long = LoneWordGlue.listed("Quarterly planning with the design and engineering leads · 2 events")
        assertTrue(long.startsWith("Quarterly planning"), long)
        assertEquals(LoneWordGlue.measured("A quiet week so far"), LoneWordGlue.listed("A quiet week so far"))
        assertEquals("3 office days · Alex and Sam off Fri · 8 events", DateGlue.plain(s))
        // The ranges a screen test checks: each held part, none for a line with no dot.
        assertEquals(listOf(0..12, 16..35, 39..46), LoneWordGlue.partRanges(s))
        assertEquals(emptyList(), LoneWordGlue.partRanges("A quiet week so far"))
    }

    @Test
    fun noChipIsLeftAloneOnItsRow() {
        // Three of four fit: two and two, not three and one.
        assertEquals(listOf(2, 2), EvenRows.sizes(listOf(80, 80, 90, 90), 8, 280))
        assertEquals(listOf(4), EvenRows.sizes(listOf(60, 60, 60, 60), 8, 280))
        assertEquals(listOf(2, 2), EvenRows.sizes(listOf(100, 100, 100, 100), 8, 220))
        // Five where four fit: three and two.
        assertEquals(listOf(3, 2), EvenRows.sizes(listOf(50, 50, 50, 50, 50), 8, 230))
        // A wide chip that can't share a row keeps plain wrapping.
        assertEquals(listOf(1, 1), EvenRows.sizes(listOf(200, 200), 8, 250))
        assertEquals(emptyList(), EvenRows.sizes(emptyList(), 8, 100))
    }

    @Test
    fun aShortQuoteStaysWhole() {
        // Walk-through 2026-11-22, A22 (g6-lifeb-00): Leave's foot broke its quote, "the brief says “Annual / leave · no work”".
        val kept = LoneWordGlue.kept(LeavePageRules.INFO)
        assertTrue(kept.contains("“Annual${nb}leave${nb}·${nb}no${nb}work”"), kept)
        assertEquals(LeavePageRules.INFO, DateGlue.plain(kept))
        // A long quote still wraps inside itself.
        val long = "Say “please move my dentist appointment to next week” to Obi"
        assertTrue(LoneWordGlue.kept(long).contains("“please move"), LoneWordGlue.kept(long))
    }

    @Test
    fun weekSixsLastLoneWordsAreHeld() {
        // Found and fixing week 6, A20 (g6 10): Fasting's next stage read "Next: ketones rising in 2 h / 30".
        assertTrue(LoneWordGlue.measured("Next: ketones rising in 2 h 30").contains("2${nb}h${nb}30"))
        // (g3b 4): the shutdown's "TOMORROW · THU 22 / OCT" split its date; the label is held whole.
        val label = ShutdownRules.labelHeld("Tomorrow · Thu 22 Oct")
        assertFalse(label.contains(' '), label)
        assertEquals("Tomorrow · Thu 22 Oct", DateGlue.plain(label))
        // (g1 8, 11): "Your 4 accounts aren't in it yet / add their balances" read as one sentence; now two, and the
        // second goes down whole.
        val missing = MoneyWorth.noneCountedLine(4)!!
        assertFalse(missing.contains("·"), missing)
        assertTrue(LoneWordGlue.measured(missing).contains("Add${nb}their${nb}balances"), LoneWordGlue.measured(missing))
    }

    @Test
    fun aRowTitleWhoseLastWordsHoldTakesMoreThanItsTopLineLetsItGo() {
        // Found and fixing week 8, A7 (g7a 4, g10 6): "Find someone / to service the boiler", "Handle Morgan's / requests for
        // me": the last words' hold was the whole second line and longer than the top one.
        fun lines(width: Int) = { s: String ->
            var n = 1
            var at = 0
            for (w in s.split(' ')) {
                at = if (at == 0) w.length else if (at + 1 + w.length <= width) at + 1 + w.length else { n++; w.length }
            }
            n
        }
        fun top(s: String, width: Int): String {
            var t = ""
            for (w in s.split(' ')) {
                if (t.isEmpty()) t = w else if (t.length + 1 + w.length <= width) t = "$t $w" else break
            }
            return DateGlue.plain(t)
        }
        val cases = listOf(
            Triple("Find someone to service the boiler", 24, "Find someone to service"),
            Triple("Handle Morgan's requests for me", 25, "Handle Morgan's requests"),
        )
        for ((title, width, wanted) in cases) {
            val held = LoneWordGlue.kept(title)
            assertEquals(2, lines(width)(held), "$title: $held")
            assertTrue(top(held, width).count { it == ' ' } <= 1, "$title kept: \"${top(held, width)}\"")
            val eased = LoneWordGlue.eased(title, lines(width))
            assertEquals(2, lines(width)(eased), "$title: $eased")
            assertEquals(wanted, top(eased, width), "$title: $eased")
            assertEquals(title, DateGlue.plain(eased))
            // Its bottom line keeps two words or more.
            assertTrue(DateGlue.plain(eased).removePrefix(wanted).trim().contains(' '), "$title: $eased")
            // Wide enough for one line: exactly as kept.
            assertEquals(held, LoneWordGlue.eased(title, lines(60)))
        }
        // A hold shorter than its top line stays: "Obi can ring businesses / after your tap" (A15 part 4).
        val obi = "Obi can ring businesses after your tap"
        assertEquals(LoneWordGlue.kept(obi), LoneWordGlue.eased(obi, lines(30)))
        // At every width it never takes more lines than kept, and never leaves one word alone at the bottom.
        for ((title, _, _) in cases) for (w in 12..40) {
            val e = LoneWordGlue.eased(title, lines(w))
            assertTrue(lines(w)(e) <= lines(w)(LoneWordGlue.kept(title)), "$w: $e")
            assertEquals(title, DateGlue.plain(e))
        }
    }

    @Test
    fun aDotLinesLongPartAloneOnItsLineIsLaidForItsWidth() {
        // Found and fixing week 8, A7 (g5b 1): Week ahead's "Quarterly planning with / the design / and engineering leads ·
        // Harbour House" laid at its dot kept the title's holds, so "the design" sat alone on a short middle line.
        fun lines(width: Int) = { s: String ->
            s.split(DotBreak.BREAK).sumOf { l ->
                var n = 1
                var at = 0
                for (w in l.split(' ')) {
                    at = if (at == 0) w.length else if (at + 1 + w.length <= width) at + 1 + w.length else { n++; w.length }
                }
                n
            }
        }
        val line = "Quarterly planning with the design and engineering leads · Harbour House"
        val laid = DotBreak.laid(line, lines(30))
        assertEquals(3, lines(30)(laid), laid)
        assertEquals("Quarterly planning with the design and${nb}engineering${nb}leads${DotBreak.BREAK}Harbour House", laid)
        assertEquals(line, DotBreak.plain(laid))
        // A part the glue holds whole is drawn as it holds it.
        val held = DotBreak.laid(line, lines(30), LoneWordGlue::partHeld)
        assertEquals(DotBreak.plain(held), line)
        // With no dot, a wrapping line is laid as a title is.
        val title = "Quarterly planning with the design and engineering leads"
        assertEquals(LoneWordGlue.eased(title, lines(30)), DotBreak.laid(title, lines(30)))
    }

    @Test
    fun aWrappedPartLetsASmallWordGoSoItsShortLengthJoinsItsLastLine() {
        // Found and fixing week 8, A7 (g4b 2): Study's Next 7 days read "Welcome / and setup / 30 min" over three lines
        // beside "Spreadsheets / refresher · 45 min"; the length now sits on the title's last line in both.
        fun lines(width: Int) = { s: String ->
            s.split(DotBreak.BREAK).sumOf { l ->
                var n = 1
                var at = 0
                for (w in l.split(' ')) {
                    at = if (at == 0) w.length else if (at + 1 + w.length <= width) at + 1 + w.length else { n++; w.length }
                }
                n
            }
        }
        val welcome = "Welcome and setup · 30 min"
        val laid = DotBreak.laid(welcome, lines(16))
        assertEquals(2, lines(16)(laid), laid)
        assertFalse(laid.contains(DotBreak.BREAK), laid)
        assertEquals(welcome, DotBreak.plain(laid))
        assertTrue(laid.endsWith("setup$nb·${nb}30${nb}min"), laid)
        // The sibling row reads as before.
        val sheets = "Spreadsheets refresher · 45 min"
        assertEquals(2, lines(16)(DotBreak.laid(sheets, lines(16))))
        // Wide enough for one line: exactly as the glue makes it.
        assertEquals(LoneWordGlue.measured(welcome), DotBreak.laid(welcome, lines(40)))
        // A place, a longer last part, still starts its own line.
        val week = "Quarterly planning with the design and engineering leads · Harbour House"
        assertTrue(DotBreak.laid(week, lines(30)).contains("${DotBreak.BREAK}Harbour House"))
        // At every width it never takes more lines than before and reads back whole.
        for (w in 10..40) {
            val l = DotBreak.laid(welcome, lines(w))
            assertEquals(welcome, DotBreak.plain(l), "$w")
            assertTrue(lines(w)(l) <= 3, "$w: $l")
        }
        assertEquals(emptyList(), LoneWordGlue.leadsLetGo("Spreadsheets refresher", "Spreadsheets refresher"))
    }

    /** Found and fixing week 9, A5 (g12 5): a body line laid for its width never breaks early for a hold. */
    @Test
    fun filledLinesNeverBreakEarlyForAHold() {
        fun lines(width: Int) = { s: String ->
            var n = 1
            var at = 0
            for (w in s.split(' ')) {
                at = if (at == 0) w.length else if (at + 1 + w.length <= width) at + 1 + w.length else { n++; w.length }
            }
            n
        }
        fun laid(s: String, width: Int): List<String> {
            val out = mutableListOf<String>()
            var cur = ""
            for (w in s.split(' ')) {
                cur = if (cur.isEmpty()) w else if (cur.length + 1 + w.length <= width) "$cur $w" else { out += cur; w }
            }
            return (out + cur).map { DateGlue.plain(it) }
        }
        // The short last pair no longer takes the word before it down when the line above has room for it.
        val fence = "Done so far: Find fencing firms near home"
        assertEquals(listOf("Done so far: Find fencing", "firms near home"), laid(LoneWordGlue.kept(fence), 32))
        assertEquals(listOf("Done so far: Find fencing firms", "near home"), laid(LoneWordGlue.filled(fence, lines(32)), 32))
        // A small leading word lets go of the next one when that leaves the line above room.
        val renewals = "Your renewals, MOT and subscriptions: a word four weeks ahead"
        assertEquals("Your renewals, MOT", laid(LoneWordGlue.kept(renewals), 30).first())
        val filled = LoneWordGlue.filled(renewals, lines(30))
        assertEquals(listOf("Your renewals, MOT and", "subscriptions: a word four", "weeks ahead"), laid(filled, 30))
        // The determiner's hold stays ("after / your tap"), as does a line that fits.
        val tap = "Obi can ring businesses after your tap"
        for (w in 10..40) assertEquals(LoneWordGlue.kept(tap), LoneWordGlue.filled(tap, lines(w)), "$w")
        assertEquals(LoneWordGlue.kept(fence), LoneWordGlue.filled(fence, lines(60)))
        // At every width: the same words, never more lines than kept, and never a word alone on the last line.
        for (t in listOf(fence, renewals, "Parents' evening at Oakfield School", "Send it to Oakfield Heating when you're ready, or tell me what to change")) {
            for (w in 12..60) {
                val f = LoneWordGlue.filled(t, lines(w))
                assertEquals(t, DateGlue.plain(f), "$w")
                assertTrue(lines(w)(f) <= lines(w)(LoneWordGlue.kept(t)), "$w: $f")
                val l = laid(f, w)
                if (l.size > 1 && laid(LoneWordGlue.kept(t), w).last().contains(' ')) assertTrue(l.last().contains(' '), "$w: $l")
            }
        }
    }

    @Test
    fun aSaidLineKeepsWhatItAddedAndWhoseItIsWhole() {
        // Found and fixing week 10, A7 (g22 6): "…Lend the / ladder" and "…by Andy / Weir · up next" on the cover.
        fun laid(s: String, width: Int): List<String> {
            val out = mutableListOf<String>()
            var cur = ""
            for (w in s.split(' ')) {
                cur = if (cur.isEmpty()) w else if (cur.length + 1 + w.length <= width) "$cur $w" else { out += cur; w }
            }
            return (out + cur).map { DateGlue.plain(it) }
        }
        val promise = PeoplePageRules.addedLine(PeoplePageRules.ADD_PROMISE, PeoplePageRules.Owed("Jordan", "Lend the ladder"))
        assertEquals(listOf("Added your promise to Jordan:", "Lend the ladder"), laid(LoneWordGlue.saidKept(promise), 36))
        val book = "Added book Project Hail Mary by Andy Weir · up next"
        assertEquals(listOf("Added book Project Hail Mary", "by Andy Weir · up next"), laid(LoneWordGlue.saidKept(book), 40))
        // Each held range is whole on every width the line wraps at.
        for (line in listOf(promise, book, "Added to Waiting for: The drill back, from Alex", "Kept your promise to Casey: Return the drill")) {
            val held = LoneWordGlue.saidKept(line)
            assertEquals(line, DateGlue.plain(held))
            val ranges = LoneWordGlue.saidRanges(line)
            assertTrue(ranges.isNotEmpty(), line)
            ranges.forEach { r -> assertFalse(held.substring(r.first, r.last + 1).contains(' '), "$line: ${line.substring(r.first, r.last + 1)}") }
        }
        // A one-word thing, a lower-case "by", or a thing too long to hold stays free.
        assertTrue(LoneWordGlue.saidRanges("Added: Milk").isEmpty())
        assertTrue(LoneWordGlue.saidRanges("Pay the bill by tomorrow").isEmpty())
        assertTrue(LoneWordGlue.saidRanges("Added: a very long thing that no cover line could ever hold whole").isEmpty())
    }

    @Test
    fun aWrappingTitleBreaksBeforeItsClause() {
        // A7 slice 12 (g03 8): "Mark an email read when / I open it" reads "Mark an email read / when I open it".
        fun lines(width: Int) = { s: String ->
            var n = 1
            var at = 0
            for (w in s.split(' ')) {
                val len = w.length
                at = if (at == 0) len else if (at + 1 + len <= width) at + 1 + len else { n++; len }
                while (at > width) { n++; at -= width }
            }
            n
        }
        val title = MailAutopilotPanelRules.READER_READ_TITLE
        assertEquals("Mark${nb}an${nb}email${nb}read when${nb}I${nb}open${nb}it", LoneWordGlue.clauseEased(title, lines(26)))
        // Fits one line: laid as eased, no clause hold.
        assertEquals(LoneWordGlue.eased(title, lines(40)), LoneWordGlue.clauseEased(title, lines(40)))
        // Too narrow for each side to fit a line: as eased.
        assertEquals(LoneWordGlue.eased(title, lines(14)), LoneWordGlue.clauseEased(title, lines(14)))
        // No clause lead, or too few words on a side: as eased.
        assertEquals(LoneWordGlue.eased("Weekends and bank holidays", lines(16)), LoneWordGlue.clauseEased("Weekends and bank holidays", lines(16)))
        assertEquals(null, LoneWordGlue.clauseAt("Remind me when due"))
        assertEquals(19, LoneWordGlue.clauseAt("Mark an email read when I open it"))
    }
}
