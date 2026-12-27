package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DotBreakTest {
    private val nbsp = LifeTileRules.GLUE[0]

    /**
     * Greedy wrap at [width] characters as a screen lays text: breaks at plain spaces and at "\n", never at a no-break
     * space, unless a run is longer than a line (then it breaks inside it, as the screen would).
     */
    private fun laidLines(text: String, width: Int): List<String> = text.split(DotBreak.BREAK).flatMap { para ->
        val out = mutableListOf<String>()
        var cur = ""
        for (w in para.trimEnd(' ').split(' ').flatMap { it.chunked(width) }) {
            cur = when {
                cur.isEmpty() -> w
                cur.length + 1 + w.length <= width -> "$cur $w"
                else -> { out += cur; w }
            }
        }
        out += cur
        out
    }

    private fun lines(text: String, width: Int) = laidLines(DotBreak.laid(text, { laidLines(it, width).size }), width)
        .map { it.replace(nbsp, ' ') }

    @Test fun aWideTidyLogKeepsItsDotsBetweenThePartsOnALine() {
        // Found and fixing week 10, A6 (g03 1): on the open Fold the tidy log looked run together, "3 newsletters → …
        // 1 receipt …", over "2 junk emails → Trash". Laid with partHeld, the parts sharing a line keep their dots and
        // only the break drops one; read back, the line is whole.
        val s = "3 newsletters → Navilife/Newsletters · 1 receipt or order → Navilife/Receipts · " +
            "8 notifications and promos archived · 2 junk emails → Trash"
        val laid = DotBreak.laid(s, { laidLines(it, 120).size }, LoneWordGlue::partHeld)
        val got = laidLines(laid, 120).map { it.replace(nbsp, ' ') }
        assertEquals(listOf(
            "3 newsletters → Navilife/Newsletters · 1 receipt or order → Navilife/Receipts · 8 notifications and promos archived",
            "2 junk emails → Trash",
        ), got)
        assertEquals(s, DotBreak.plain(laid))
    }

    @Test fun aLineThatFitsIsLeftAsItWas() {
        val s = "3 steps left · 12 done"
        assertEquals(LoneWordGlue.measured(s), DotBreak.laid(s, { laidLines(it, 40).size }))
    }

    @Test fun setupsHeadBreaksAtADotAndDropsIt() {
        // Walk-through 2026-11-22, A22: "14 steps left · 4 done · 6 come later ·" over the last part.
        val got = lines("14 steps left · 4 done · 6 come later · 1 couldn't be checked", 40)
        assertEquals(listOf("14 steps left · 4 done · 6 come later", "1 couldn't be checked"), got)
        got.forEach { assertFalse(DotBreak.dotEndsLine(it), it); assertFalse(LoneWordGlue.dotStartsLine(it), it) }
    }

    @Test fun activitysIntroBreaksBeforeItsLastPart() {
        val got = lines("What Navilife did and why. This week: 1 reminder (1 digest) · 1 change.", 34)
        got.forEach { assertFalse(DotBreak.dotEndsLine(it), it); assertFalse(LoneWordGlue.dotStartsLine(it), it) }
        assertEquals("1 change.", got.last())
    }

    @Test fun todaysScheduleLabelBreaksAtADotInCapitals() {
        // Walk-through 2026-11-22, A22 (g3b 9): the cover's label read "SCHEDULE · 1 ALL DAY · AT WORK UNTIL / 17:30 · 2 EVENTS".
        val line = "Schedule · 1 all day · At work until 17:30 · 2 events"
        val laid = DotBreak.laid(line, { laidLines(it, 30).size }, EveningCardRules::scheduleLabelGlued)
        val got = laidLines(laid, 30).map { it.replace(nbsp, ' ') }
        assertEquals(listOf("SCHEDULE · 1 ALL DAY", "AT WORK UNTIL 17:30 · 2 EVENTS"), got)
        assertEquals(line.uppercase(), DotBreak.plain(laid))
        // A label that fits reads as it always did.
        assertEquals(LoneWordGlue.kept(line).uppercase(), DotBreak.laid(line, { laidLines(it, 80).size }, EveningCardRules::scheduleLabelGlued))
    }

    @Test fun tomorrowsPeekBreaksAtADot() {
        // Walk-through 2026-11-22, A22: "Tomorrow · Thu 22 Oct · 1 event · / 2 tasks · 1 bill due · first 07:00 Gym".
        val line = "Tomorrow · Thu 22 Oct · 1 event · 2 tasks · 1 bill due · first 07:00 Gym before work"
        val got = laidLines(DotBreak.laid(line, { laidLines(it, 48).size }, LoneWordGlue::kept), 48).map { it.replace(nbsp, ' ') }
        assertTrue(got.size == 2, got.toString())
        got.forEach { assertFalse(DotBreak.dotEndsLine(it), it); assertFalse(LoneWordGlue.dotStartsLine(it), it) }
        assertEquals(line, DotBreak.plain(DotBreak.laid(line, { laidLines(it, 48).size }, LoneWordGlue::kept)))
    }

    @Test fun theBedsidesLinesBreakAtADot() {
        // Walk-through 2026-11-22, A22: "First thing 07:00 Gym before / work · 1 event · 2 tasks" and "… · home / about 16:50".
        for (line in listOf(
            "First thing 07:00 Gym before work · 1 event · 2 tasks",
            "Work 09:00–15:30 · leave 07:40 · home about 16:50",
        )) {
            val laid = DotBreak.laid(line, { laidLines(it, 36).size }, LoneWordGlue::kept)
            val got = laidLines(laid, 36).map { it.replace(nbsp, ' ') }
            assertTrue(got.size == 2, got.toString())
            got.forEach { l -> assertFalse(DotBreak.dotEndsLine(l), l); l.split(" · ").forEach { assertTrue(line.split(" · ").any { p -> p.equals(it, ignoreCase = true) }, "$line broke inside: $it") } }
            assertEquals(line, DotBreak.plain(laid))
        }
    }

    @Test fun planTomorrowsNothingPlannedStaysWhole() {
        // Walk-through 2026-11-22, A22: the cover's Plan tomorrow read "Thu 22 Oct · nothing / planned yet".
        val line = "Thu 22 Oct · nothing planned yet"
        val got = laidLines(DotBreak.laid(line, { laidLines(it, 24).size }, LoneWordGlue::kept), 24).map { it.replace(nbsp, ' ') }
        assertEquals(listOf("Thu 22 Oct", "Nothing planned yet"), got)
    }

    @Test fun aOneWordPartNeverGoesDownAlone() {
        val got = lines("Oakfield Shoes · oakfield-shoes.example · Personal", 40)
        assertEquals(listOf("Oakfield Shoes", "oakfield-shoes.example · Personal"), got)
    }

    @Test fun clearMyCardsDebtFreeTileBreaksAtItsDot() {
        // Walk-through 2026-11-22, A22: the Debt-free tile read "Dec 2027 · / 14 mo"; each half stays whole (A15).
        val tile = "Dec 2027 · 14 mo"
        val laid = DotBreak.laid(tile, { laidLines(it, 10).size }, PhraseGlue::kept)
        assertEquals(listOf("Dec 2027", "14 mo"), laidLines(laid, 10).map { it.replace(nbsp, ' ') })
        assertEquals(tile, DotBreak.plain(laid))
        // Where it fits, it reads as before.
        assertEquals(PhraseGlue.kept(tile), DotBreak.laid(tile, { laidLines(it, 24).size }, PhraseGlue::kept))
    }

    @Test fun anAccountsImportedLineBreaksAtADot() {
        // Walk-through 2026-11-22, A22: the account sheet read "… 20 Oct 2026 · / imported Wed 21 Oct".
        val line = "4 transactions · 1 Aug – 20 Oct 2026 · imported Wed 21 Oct"
        val got = laidLines(DotBreak.laid(line, { laidLines(it, 40).size }), 40).map { it.replace(nbsp, ' ') }
        assertTrue(got.size == 2, got.toString())
        got.forEach { assertFalse(DotBreak.dotEndsLine(it), it); assertFalse(LoneWordGlue.dotStartsLine(it), it) }
        assertEquals("Imported Wed 21 Oct", got.last())
    }

    @Test fun studysNextLessonBreaksAtItsDot() {
        // Walk-through 2026-11-22, A22 (g4a 13): Study read "Next: Pivot tables · / Module 2: Core skills".
        val line = "Next: Pivot tables · Module 2: Core skills"
        val got = lines(line, 26)
        assertEquals(listOf("Next: Pivot tables", "Module 2: Core skills"), got)
        assertEquals(line, DotBreak.plain(DotBreak.laid(line, { laidLines(it, 26).size })))
    }

    @Test fun aCalendarFeedsLineBreaksAtADot() {
        // Walk-through 2026-11-22, A22 (g4a 13): Calendars read "GOV.UK · England and Wales · synced / Tue 20 Oct 17:15".
        val line = CalendarAccountRules.statusLine("bank_holidays", "GOV.UK · England and Wales", "ok", "Tue 20 Oct 17:15", "Bank holidays")
        assertEquals("GOV.UK · England and Wales · synced Tue 20 Oct 17:15", line)
        val got = laidLines(DotBreak.laid(line, { laidLines(it, 36).size }, LoneWordGlue::kept), 36).map { it.replace(nbsp, ' ') }
        assertEquals(listOf("GOV.UK · England and Wales", "Synced Tue 20 Oct 17:15"), got)
        got.forEach { assertFalse(DotBreak.dotEndsLine(it), it); assertFalse(LoneWordGlue.dotStartsLine(it), it) }
    }

    @Test fun anAccountRowsStatementLineBreaksAtItsDot() {
        // Walk-through 2026-11-22, A22: a card's row read "Card · Statement / to Tue 20 Oct"; it breaks at the dot instead.
        val line = "Card · " + MoneyAccountList.STATEMENT_TO + "Tue 20 Oct"
        val got = lines(line, 24)
        assertEquals(listOf("Card", "Statement to Tue 20 Oct"), got)
        assertEquals(line, DotBreak.plain(DotBreak.laid(line, { laidLines(it, 24).size })))
    }

    @Test fun netWorthsMissingLineBreaksAtItsDot() {
        // Walk-through 2026-11-22, A22: "Your 2 accounts aren't in it / yet · add their balances".
        val line = "Your 2 accounts aren't in it yet · add their balances"
        val got = lines(line, 34)
        assertEquals(listOf("Your 2 accounts aren't in it yet", "Add their balances"), got)
    }

    @Test fun anAddressAndItsReadingLineBreakAtADot() {
        // Walk-through 2026-11-22, A22: the Hyperliquid address's line and the equity card's reading line ended on "·".
        val address = "0x12ab…9f3c · $2,140.00 · 4% below this month's high · updated 14:02"
        val got = lines(address, 40)
        got.forEach { assertFalse(DotBreak.dotEndsLine(it), it); assertFalse(LoneWordGlue.dotStartsLine(it), it) }
        assertEquals("Updated 14:02", got.last())
        val foot = "All time +$412.50 · updated 14:02"
        assertEquals(listOf("All time +$412.50", "Updated 14:02"), lines(foot, 24))
    }

    @Test fun healthsRowLinesBreakAtADot() {
        // Walk-through 2026-11-22, A22 (g5c 10): Health's "Call assistant / Off · switch it / on in Work mode" and
        // "Outlook sign-in / expired · not updating".
        val kept: (String) -> String = LoneWordGlue::kept
        fun keptLines(line: String, width: Int) =
            laidLines(DotBreak.laid(line, { laidLines(it, width).size }, kept), width).map { it.replace(nbsp, ' ') }
        assertEquals(listOf("Off", "Switch it on in Work mode"), keptLines("Off · switch it on in Work mode", 26))
        val expired = "Outlook sign-in expired · not updating since Wed 20 Oct"
        val got = keptLines(expired, 30)
        assertEquals(listOf("Outlook sign-in expired", "Not updating since Wed 20 Oct"), got)
        got.forEach { assertFalse(DotBreak.dotEndsLine(it), it); assertFalse(LoneWordGlue.dotStartsLine(it), it) }
        assertEquals(expired, DotBreak.plain(DotBreak.laid(expired, { laidLines(it, 30).size }, kept)))
    }

    @Test fun aTidysWhatMovedLineNeverLeavesACountWithoutItsNoun() {
        // Found and fixing week 9, A5 (g02 4): Mail's log read "… 8 notifications and promos archived · 2" over "junk emails
        // → Trash". Laid at its dots with each short part held, no line ends on a bare count and the junk part stays whole.
        val kinds = linkedMapOf(MailTidy.NEWSLETTER to 3, MailTidy.RECEIPT to 1, MailTidy.ARCHIVE to 8, MailTidy.JUNK_TRASH to 2)
        val detail = MailAutopilotRules.lines(kinds, "Personal").second
        assertTrue("2 junk emails → Trash" in detail, detail)
        val held: (String) -> String = LoneWordGlue::partHeld
        listOf(30, 36, 40, 44, 52).forEach { w ->
            val got = laidLines(DotBreak.laid(detail, { laidLines(it, w).size }, held), w).map { it.replace(nbsp, ' ') }
            got.dropLast(1).forEach { l -> assertFalse(l.trimEnd().last().isDigit(), "width $w: \"$l\" ends on a bare count in $got") }
            assertTrue(got.any { "2 junk emails → Trash" in it }, "width $w: the junk part split in $got")
            assertEquals(detail, DotBreak.plain(DotBreak.laid(detail, { laidLines(it, w).size }, held)))
        }
    }

    @Test fun workModesHoursRowBreaksAtItsDotNeverMidTime() {
        // Found and fixing week 9, A5 (g13 2): Work mode's "When you work" read "Mon–Wed, Fri · 09:00–17:30 · Thu 09:0…"
        // on the cover. Laid at its dots with each part held, the short Thursday goes down whole on its own line.
        val s = WorkSchedule(setOf(1, 2, 3, 4, 5), 540, 1050, dayHours = mapOf(4 to DayHours(540, 930)))
        val value = WorkPageGold.hoursRow(s).value
        assertEquals("Mon–Wed, Fri · 09:00–17:30 · Thu 09:00–15:30", value)
        val held: (String) -> String = LoneWordGlue::partHeld
        val got = laidLines(DotBreak.laid(value, { laidLines(it, 34).size }, held), 34).map { it.replace(nbsp, ' ') }
        assertEquals(listOf("Mon–Wed, Fri · 09:00–17:30", "Thu 09:00–15:30"), got)
        assertEquals(value, DotBreak.plain(DotBreak.laid(value, { laidLines(it, 34).size }, held)))
        // Where it fits it is left on one line.
        assertEquals(1, laidLines(DotBreak.laid(value, { laidLines(it, 60).size }, held), 60).size)
    }

    @Test fun theFoldedBoardsHintBreaksAtItsDot() {
        // Walk-through 2026-11-22, A22 (g3b 13): the folded Week board's "Tap a task to move it to another day · hold its ≡
        // / to reorder" now breaks at its dot.
        val kept: (String) -> String = LoneWordGlue::kept
        val hint = DayListBoardRules.HINT
        val got = laidLines(DotBreak.laid(hint, { laidLines(it, 45).size }, kept), 45).map { it.replace(nbsp, ' ') }
        assertEquals(listOf("Tap a task to move it to another day", "Hold its ≡ to reorder"), got)
        got.forEach { assertFalse(DotBreak.dotEndsLine(it), it); assertFalse(LoneWordGlue.dotStartsLine(it), it) }
        assertEquals(hint, DotBreak.plain(DotBreak.laid(hint, { laidLines(it, 45).size }, kept)))
    }

    @Test fun needsYousMessagesHintBreaksAtItsDot() {
        // Walk-through 2026-11-22, A22 (g2-needs-01 13): "Tap a person to see their messages · swipe right for / Done" left
        // "Done" alone; laid at its dot it reads "Tap a person to see their messages / swipe right for Done".
        val kept: (String) -> String = LoneWordGlue::measured
        for (hint in listOf(NeedsYouOpenRules.HINT, NeedsYouOpenRules.HINT_MAC)) {
            val got = laidLines(DotBreak.laid(hint, { laidLines(it, 40).size }, kept), 40).map { it.replace(nbsp, ' ') }
            assertEquals(hint.split(" · ").map { it.replaceFirstChar(Char::uppercaseChar) }, got)
            got.forEach { assertFalse(DotBreak.dotEndsLine(it), it); assertFalse(LoneWordGlue.alone(it), it) }
            assertEquals(hint, DotBreak.plain(DotBreak.laid(hint, { laidLines(it, 40).size }, kept)))
        }
    }

    @Test fun voicesMemoryLineBreaksAtItsDot() {
        // Walk-through 2026-11-22, A22 (g5a 14): "so Obi can pick up where you / left off · 3 notes" broke with room left,
        // "left off · 3 notes" going down as one. Laid at its dot, "left off" stays on the line it fits and "3 notes" goes.
        val kept: (String) -> String = LoneWordGlue::kept
        val line = CompanionMemoryRules.onLine(3)
        var early = 0
        for (width in 30..120) {
            val before = laidLines(kept(line), width).map { it.replace(nbsp, ' ') }
            val laid = laidLines(DotBreak.laid(line, { laidLines(it, width).size }, kept), width).map { it.replace(nbsp, ' ') }
            laid.forEach { assertFalse(DotBreak.dotEndsLine(it), "$width: $it"); assertFalse(it.trimStart().startsWith("·"), "$width: $it") }
            assertEquals(line, DotBreak.plain(DotBreak.laid(line, { laidLines(it, width).size }, kept)))
            // Where the old glue sent "left off · 3 notes" down with room for "left off" above, it now ends that line.
            val at = before.indexOfFirst { it.startsWith("left off · 3 notes") }
            if (at > 0 && before[at - 1].length + " left off".length <= width) {
                early++
                assertTrue(laid.any { it.endsWith("where you left off") }, "$width: $laid")
                assertEquals("3 notes", laid.last(), "$width: $laid")
            }
        }
        assertTrue(early > 0, "no width showed the early break")
        // With no notes there is no dot, and it reads as before.
        assertEquals(LoneWordGlue.kept(CompanionMemoryRules.onLine(0)), DotBreak.laid(CompanionMemoryRules.onLine(0), { laidLines(it, 50).size }, kept))
    }

    @Test fun needsYousDecideLineAndGroupLeadsBreakAtTheirDot() {
        // Walk-through 2026-11-22, A22 (g2-needs-00 9): "Task: Check / the algorithm · Today" broke after "Check" with room
        // left, "1 renewal / due · from your lists" and "Ten-minute / inbox · one at a time" the same. Laid at their dot
        // they read "Task: Check the algorithm / Today", "1 renewal due / from your lists", "Ten-minute inbox / one at a time".
        val kept: (String) -> String = LoneWordGlue::kept
        fun laidAt(line: String, width: Int) =
            laidLines(DotBreak.laid(line, { laidLines(it, width).size }, kept), width).map { it.replace(nbsp, ' ') }
        val what = "Task: Check the algorithm · Today"
        assertEquals(listOf("Task: Check the algorithm", "Today"), laidAt(what, 28))
        // Week 9 A13 (g01 14): the lists lead is one phrase now, with no dot to lay it at; it wraps before "from".
        assertEquals(listOf("1 renewal due", "from your lists"), laidAt(NeedsYouGroupRules.listsLead("1 renewal due"), 20))
        assertEquals(listOf("Ten-minute inbox", "One at a time"), laidAt(NeedsYouGroupRules.MAIL_LEAD, 24))
        for ((line, width) in listOf(what to 28, NeedsYouGroupRules.MAIL_LEAD to 24)) {
            laidAt(line, width).forEach { assertFalse(DotBreak.dotEndsLine(it), it); assertFalse(it.trimStart().startsWith("·"), it) }
            assertEquals(line, DotBreak.plain(DotBreak.laid(line, { laidLines(it, width).size }, kept)))
        }
        // On the open Fold it fits and reads as before.
        assertEquals(listOf(what), laidAt(what, 60))
    }

    @Test fun appearancesDoneLineAndATwoPartTileBreakAtTheirDot() {
        // Walk-through 2026-11-22, A22 (g5a 14): Settings' Done tasks line read "… Undo after a tick still / works", and the
        // Gifts tile "Sam's / birthday · Tue 3 Nov"; laid at their dot each part stays whole.
        val hidden = DoneShow.HIDDEN.line
        val kept: (String) -> String = LoneWordGlue::kept
        val got = laidLines(DotBreak.laid(hidden, { laidLines(it, 36).size }, kept), 36).map { it.replace(nbsp, ' ') }
        assertEquals(listOf("Done tasks aren't shown", "Undo after a tick still works"), got)
        got.forEach { assertFalse(DotBreak.dotEndsLine(it), it); assertFalse(LoneWordGlue.alone(it), it) }
        assertEquals(hidden, DotBreak.plain(DotBreak.laid(hidden, { laidLines(it, 36).size }, kept)))
        val tile = "Sam's birthday · Tue 3 Nov"
        val shown: (String) -> String = LifeTileRules::shown
        val t = laidLines(DotBreak.laid(tile, { laidLines(it, 18).size }, shown), 18).map { it.replace(nbsp, ' ') }
        assertEquals(listOf("Sam's birthday", "Tue 3 Nov"), t)
        assertEquals(tile, DotBreak.plain(DotBreak.laid(tile, { laidLines(it, 18).size }, shown)))
    }

    @Test fun readsBackAsItsLine() {
        val s = "14 steps left · 4 done · 6 come later · 1 couldn't be checked"
        assertEquals(s, DotBreak.plain(DotBreak.laid(s, { laidLines(it, 20).size })))
        assertTrue(DotBreak.dotEndsLine("4 done ·"))
        assertFalse(DotBreak.dotEndsLine("4 done"))
    }

    @Test fun workingOnsEmptyLineAndNeedBreakAtTheirDot() {
        // Walk-through 2026-11-22, A22 (g2-needs-01 13): Working on's "Nothing asked yet · try “find someone / to service the
        // boiler”" and "Home insurance renews / Thu 5 Nov · keep it, or look / around first?" broke with room left (the
        // glue held each later part to the one before). Laid at their dots each part keeps a line of its own.
        val kept: (String) -> String = LoneWordGlue::kept
        val empty = laidLines(DotBreak.laid(ObiJobRules.EMPTY, { laidLines(it, 50).size }, kept), 50).map { it.replace(nbsp, ' ') }
        assertEquals(listOf("Nothing asked yet", "Try “find someone to service the boiler”"), empty)
        val need = "Home insurance renews Thu 5 Nov · keep it, or look around first?"
        val got = laidLines(DotBreak.laid(need, { laidLines(it, 33).size }, kept), 33).map { it.replace(nbsp, ' ') }
        assertEquals(listOf("Home insurance renews Thu 5 Nov", "Keep it, or look around first?"), got)
        (empty + got).forEach { assertFalse(DotBreak.dotEndsLine(it), it); assertFalse(LoneWordGlue.alone(it), it) }
        assertEquals(need, DotBreak.plain(DotBreak.laid(need, { laidLines(it, 33).size }, kept)))
    }

    @Test fun aBirthdaysCountdownAndATidiedSendersAccountBreakAtTheirDot() {
        // Walk-through 2026-11-22, A22 (g2-needs-01 13): the Birthday keeper's "Sam's birthday · Sun 25 Oct · in / 4 days"
        // split "in" from its number, and tidied select's "Oakfield Shoes · oakfield shoes.example · / Personal" ended a
        // line on the dot over a lone "Personal". Laid at their dots, "in 4 days" and the account go down with their part.
        val kept: (String) -> String = LoneWordGlue::kept
        fun laidAt(s: String, w: Int) = laidLines(DotBreak.laid(s, { laidLines(it, w).size }, kept), w).map { it.replace(nbsp, ' ') }
        val birthday = "Sam's birthday · Sun 25 Oct · in 4 days · no gift ideas yet"
        assertEquals(listOf("Sam's birthday · Sun 25 Oct", "In 4 days · no gift ideas yet"), laidAt(birthday, 36))
        val keeping = "Keeping 2 birthdays and anniversaries · next: Sam's birthday, Tue 3 Nov · in 13 days"
        val k = laidAt(keeping, 44)
        assertTrue(k.any { it.contains("in 13 days") }, k.toString())
        val tidied = "Oakfield Shoes · oakfield shoes.example · Personal"
        assertEquals(listOf("Oakfield Shoes", "oakfield shoes.example · Personal"), laidAt(tidied, 40))
        (laidAt(birthday, 36) + k + laidAt(tidied, 40)).forEach {
            assertFalse(DotBreak.dotEndsLine(it), it)
            assertFalse(it.endsWith(" in"), it)
            assertFalse(it.trim() == "Personal", it)
        }
        assertEquals(tidied, DotBreak.plain(DotBreak.laid(tidied, { laidLines(it, 40).size }, kept)))
    }

    @Test fun aLifePageRowsLineBreaksAtADotKeepingItsPagesGlue() {
        // Walk-through 2026-11-22, A22 (g6 Life b 2): Leave's Christmas row read "Mon 21 Dec – Fri 1 Jan · / 7 work days".
        // Every Life page row's grey line is laid at its dots with the glue its page gave it, part by part.
        val line = PhraseGlue.kept("Mon 21 Dec – Fri 1 Jan · 7 work days")
        val glue: (String) -> String = { DotBreak.partAsDrawn(line, it) }
        // A line that fits reads exactly as the page drew it.
        assertEquals(line, DotBreak.laid(line, { 1 }, glue))
        val laid = laidLines(DotBreak.laid(line, { laidLines(it, 26).size }, glue), 26).map { it.replace(nbsp, ' ') }
        assertEquals(listOf("Mon 21 Dec – Fri 1 Jan", "7 work days"), laid)
        laid.forEach { assertFalse(DotBreak.dotEndsLine(it), it) }
        assertEquals(DateGlue.plain(line), DotBreak.plain(DotBreak.laid(line, { laidLines(it, 26).size }, glue)))
        // Each part keeps its own glue: the date and "7 work days" stay whole.
        assertEquals(PhraseGlue.kept("Mon 21 Dec – Fri 1 Jan"), DotBreak.partAsDrawn(line, "Mon 21 Dec – Fri 1 Jan"))
        assertEquals("7${nbsp}work${nbsp}days", DotBreak.partAsDrawn(line, "7 work days"))
        // A part the line doesn't hold is held as a phrase.
        assertEquals(PhraseGlue.kept("Tue 3 Nov"), DotBreak.partAsDrawn(line, "Tue 3 Nov"))
        assertEquals("", DotBreak.partAsDrawn(line, ""))
    }

    @Test fun aDotBreakNeverCutsALineThatFitsWhole() {
        // A22, CI run 46561864274: Car's "The Golf · Every year from the date on the last certificate" fits a row's two
        // lines whole but takes three laid at its dot, so it was cut with "…"; within two lines it stays whole.
        val line = "The Golf · Every year from the date on the last certificate"
        val glue: (String) -> String = { DotBreak.partAsDrawn(line, it) }
        val count: (String) -> Int = { laidLines(it, 32).size }
        assertTrue(DotBreak.laid(line, count, glue).contains(DotBreak.BREAK))
        assertEquals(3, count(DotBreak.laid(line, count, glue)))
        assertEquals(line, DotBreak.laidWithin(line, count, glue, 2))
        // With room for three, it is laid at its dot as before.
        assertEquals(DotBreak.laid(line, count, glue), DotBreak.laidWithin(line, count, glue, 3))
    }

    @Test fun anIdeasWhyBreaksAtItsCommaNotEarly() {
        // Walk-through 2026-11-22, A22 (g1-moneyb 10): on the open Fold the lead idea's why read "… £191.75 so far / in
        // October · 10 days to go." with a quarter of the card spare. Found and fixing week 6, A20 (g1 8): laid at its dot,
        // the dot went with the break and "£191.75 so far in October / 10 days to go." read as one sentence; the why is
        // prose, so it has a comma there, and the days left still go down whole.
        val why = MoneyCheck.overWhy("Groceries", "£132", "your 2-month average", 6_000, "£191.75 so far in October · 10 days to go")
        assertFalse(why.contains(" · "), why)
        assertTrue(why.endsWith("£191.75 so far in October, 10 days to go."), why)
        val got = lines(why, 40)
        assertEquals("10 days to go.", got.last(), got.toString())
        assertTrue(got.any { it.endsWith("in October,") }, got.toString())
        got.forEach { assertFalse(DotBreak.dotEndsLine(it), it); assertFalse(LoneWordGlue.dotStartsLine(it), it) }
        assertEquals(why, DotBreak.plain(DotBreak.laid(why, { laidLines(it, 40).size })))
    }

    @Test fun theForecastsNotReadyLineBreaksAtItsDot() {
        // A22 (g1-moneya 13): Plan read "A forecast needs two whole months / of statements · import a few months…".
        val got = lines(MoneyForecast.NOT_READY, 48)
        assertEquals("A forecast needs two whole months of statements", got.first())
        got.forEach { assertFalse(DotBreak.dotEndsLine(it), it); assertFalse(LoneWordGlue.dotStartsLine(it), it) }
        assertEquals(MoneyForecast.NOT_READY, DotBreak.plain(DotBreak.laid(MoneyForecast.NOT_READY, { laidLines(it, 48).size })))
    }

    @Test fun aPartThatStartsALineStartsItWithACapital() {
        // Found and fixing week 8, A14: with the dot gone, "… renews Thu 5 Nov / keep it, or look around first?" and "Work …
        // leave 07:40 / home about 16:50" read as one sentence missing its mark; each line now reads as its own.
        val work = "Work 09:00–15:30 · leave 07:40 · home about 16:50"
        assertEquals(listOf("Work 09:00–15:30 · leave 07:40", "Home about 16:50"), lines(work, 34).map { it.trimEnd() })
        val laid = DotBreak.laid(work, { laidLines(it, 34).size })
        assertEquals(listOf("Work 09:00–15:30 · leave 07:40", "Home about 16:50"), DotBreak.lines(laid))
        // Read out, searched or compared, it is still the plain line; where it fits, nothing changes.
        assertEquals(work, DotBreak.plain(laid))
        assertEquals(LoneWordGlue.measured(work), DotBreak.laid(work, { laidLines(it, 80).size }))
    }

    @Test fun aCapitalIsNeverPutWhereItDoesNotBelong() {
        fun at(line: String, width: Int): List<String> {
            val laid = DotBreak.laid(line, { laidLines(it, width).size })
            assertEquals(line, DotBreak.plain(laid))
            return DotBreak.lines(laid)
        }
        // A web address, a name with its own capitals and a figure stay as they are.
        assertEquals("shoes.example · Personal", at("Oakfield Shoes of Bedford · shoes.example · Personal", 28).last())
        assertEquals("iPhone backup done", at("Photos from the summer · iPhone backup done", 24).last())
        assertEquals("2 bills due", at("3 events and the match · 2 bills due", 24).last())
        // A line that itself starts small stays small throughout.
        assertEquals(listOf("due Thursday the fifth", "pay it online today"), at("due Thursday the fifth · pay it online today", 24))
        // Never at the cost of a line: when the capital would wrap the part again, it stays small.
        val wide: (String) -> Int = { t -> t.split(DotBreak.BREAK).map { l -> if (l.trimEnd().length > 24 || l.startsWith("K")) 2 else 1 }.sum() }
        assertEquals("keep it for a year", DotBreak.lines(DotBreak.laid("Home insurance renews · keep it for a year", wide)).last())
    }
}
