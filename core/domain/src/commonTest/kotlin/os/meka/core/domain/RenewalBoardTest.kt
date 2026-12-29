package os.meka.core.domain

import os.meka.core.testing.SyncWorld
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Renewals keep their email, slice 2: the approved card layout's words, tabs and the Done tab's Put it back. */
class RenewalBoardTest {
    private val world = SyncWorld()
    private val dayMs = CivilDate.DAY_MS
    private var n = 0
    private val d = world.device("android")
    private val r = Renewals(d.replica, { "R${n++}" }, { world.clock.nowMs })
    private val today = CivilDate.toEpochDay(2026, 10, 29)

    init { world.clock.nowMs = today * dayMs + 10 * 3_600_000L }

    @Test
    fun aLongBadgeGoesUnderTheSubLineOnlyWhenItWouldWrapATitleThatFitsBesideTheCost() {
        // Week 10 A7 (g13 9): "Car insurance" (120) beside "cancel in 2 days" (100) in 200 broke "Car / insurance".
        assertTrue(RenewalBoardRules.badgeUnderSub(title = 120, cost = 60, badge = 100, room = 200, gap = 16))
        // Beside the badge it already fits: the badge stays under the cost.
        assertFalse(RenewalBoardRules.badgeUnderSub(title = 80, cost = 60, badge = 100, room = 200, gap = 16))
        // Too long even beside the cost alone: moving the badge wins nothing, so it stays.
        assertFalse(RenewalBoardRules.badgeUnderSub(title = 190, cost = 60, badge = 100, room = 200, gap = 16))
        // No cost: the title may take the whole room once the badge has gone.
        assertTrue(RenewalBoardRules.badgeUnderSub(title = 190, cost = 0, badge = 100, room = 200, gap = 16))
    }

    @Test
    fun theTilesCountTheNextMonthWhatToCancelAndTheYear() {
        r.add("Streaming", ObligationKind.SUBSCRIPTION, today + 27, RenewalRepeat.YEARLY, cost = "24", cancelByDaysBefore = 3)
        r.add("Car insurance", ObligationKind.INSURANCE, today + 14, RenewalRepeat.YEARLY, cost = "412", cancelByDaysBefore = 7)
        r.add("MOT", ObligationKind.MOT, today + 66, RenewalRepeat.YEARLY, cost = "54.85")
        val b = RenewalBoardRules.board(r.view(), today, RenewalTab.COMING_UP)
        assertEquals(listOf("Next 30 days" to "2", "To cancel" to "2", "A year" to "£491"), b.tiles.map { it.label to it.value })
        assertTrue(b.tiles[1].warn)
        assertFalse(b.tiles[0].warn)
        // Walk-through week 7, A11: Coming up is the next 30 days; the MOT in 66 days waits on All.
        assertEquals(listOf("Car insurance", "Streaming"), b.cards.map { it.title })
        assertEquals("1 more renewal after the next 30 days. Pick All under Showing to see it.", b.more)
        assertNull(b.empty)
        val all = RenewalBoardRules.board(r.view(), today, RenewalTab.ALL)
        assertEquals(listOf("Car insurance", "Streaming", "MOT"), all.cards.map { it.title })
        assertNull(all.more)
        assertEquals(RenewalBoardRules.FOOTER, b.footer)
    }

    @Test
    fun theNumbersAreOneLineUnderThePagesOwnTiles() {
        // Walk-through week 5, A17: no second tile set on the Lists page.
        r.add("Streaming", ObligationKind.SUBSCRIPTION, today + 27, RenewalRepeat.MONTHLY, cost = "10.99", cancelByDaysBefore = 3)
        r.add("Car insurance", ObligationKind.INSURANCE, today + 14, RenewalRepeat.YEARLY, cost = "420")
        val b = RenewalBoardRules.board(r.view(), today, RenewalTab.COMING_UP)
        assertEquals("2 in the next 30 days · 1 to cancel · about £552 a year", b.summary)
        assertEquals("Nothing in the next 30 days", RenewalBoardRules.summary(0, 0, 0))
        assertEquals("About £24 a year", RenewalBoardRules.summary(0, 0, 2400))
    }

    @Test
    fun whichRenewalsIsARowOpeningItsThreeChoices() {
        r.add("Streaming", ObligationKind.SUBSCRIPTION, today + 27, RenewalRepeat.YEARLY, cost = "24")
        val b = RenewalBoardRules.board(r.view(), today, RenewalTab.ALL)
        assertEquals(NotifyChoiceRow("Showing", "All", "Showing all. Opens the choices"), b.showRow)
        val sheet = RenewalBoardRules.showSheet(RenewalTab.ALL)
        assertEquals(listOf("Coming up", "All", "Done"), sheet.choices.map { it.label })
        assertEquals(listOf(false, true, false), sheet.choices.map { it.lit })
        assertTrue(sheet.choices.all { it.line.isNotBlank() })
        assertEquals(RenewalTab.DONE, RenewalBoardRules.tabNamed(sheet.choices[2].name))
        assertNull(RenewalBoardRules.tabNamed("nope"))
    }

    @Test
    fun aCardNeverRepeatsItsTitleUnderIt() {
        // "Boiler service / Boiler service" (walk-through week 5, finding g6 7).
        r.add("Boiler service", ObligationKind.BOILER, today + 40, RenewalRepeat.YEARLY)
        val c = RenewalBoardRules.board(r.view(), today, RenewalTab.ALL).cards.single()
        assertEquals("Every year", c.sub)
    }

    @Test
    fun aCardHasItsDateTileCostAndCancelBadge() {
        r.add("Streaming", ObligationKind.SUBSCRIPTION, CivilDate.toEpochDay(2026, 11, 25), RenewalRepeat.YEARLY, cost = "24", cancelByDaysBefore = 3)
        val c = RenewalBoardRules.board(r.view(), today, RenewalTab.ALL).cards.single()
        assertEquals("NOV", c.month)
        assertEquals("25", c.day)
        assertEquals("Subscription", c.sub)
        assertEquals("£24/yr", c.cost)
        assertEquals("cancel in 24 days", c.badge)
        assertTrue(c.warn)
        assertEquals(
            listOf("Renews" to "In 27 days", "Cancel by" to "Sun 22 Nov", "Repeats" to "Yearly"),
            c.tiles.map { it.label to it.value },
        )
        assertFalse(c.closed)
    }

    @Test
    fun badgesSayOverdueTodayAndInDays() {
        val mot = item(today + 67)
        assertEquals("in 67 days" to false, RenewalBoardRules.badge(mot, today))
        assertEquals("tomorrow" to true, RenewalBoardRules.badge(mot.copy(dueDay = today + 1, state = RenewalState.SOON), today))
        assertEquals("overdue 3 days" to true, RenewalBoardRules.badge(mot.copy(dueDay = today - 3, state = RenewalState.OVERDUE), today))
        assertEquals("cancel today" to true, RenewalBoardRules.badge(mot.copy(cancelByDay = today), today))
        assertEquals("cancelled today" to false, RenewalBoardRules.badge(mot.copy(closedDay = today, closedHow = "Cancelled"), today))
    }

    @Test
    fun shortCostsKeepToTheCard() {
        assertEquals("£9.99/mo", RenewalBoardRules.costShort(999, RenewalRepeat.MONTHLY))
        assertEquals("£30/3 mo", RenewalBoardRules.costShort(3000, RenewalRepeat.QUARTERLY))
        assertEquals("£1,240.50", RenewalBoardRules.costShort(124050, RenewalRepeat.NONE))
    }

    @Test
    fun cancelledGoesToDoneAndPutItBackReturnsIt() {
        val id = r.add("Streaming", ObligationKind.SUBSCRIPTION, today + 20, RenewalRepeat.MONTHLY, cost = "9.99")
        val one = r.add("Passport photos", ObligationKind.OTHER, today + 5)
        r.stop(id)
        r.done(one)
        val done = RenewalBoardRules.board(r.view(), today, RenewalTab.DONE)
        assertEquals(setOf("Streaming", "Passport photos"), done.cards.map { it.title }.toSet())
        val s = done.cards.first { it.title == "Streaming" }
        assertTrue(s.closed)
        assertEquals("cancelled today", s.badge)
        assertEquals("done today", done.cards.first { it.title == "Passport photos" }.badge)
        assertTrue(RenewalBoardRules.board(r.view(), today, RenewalTab.ALL).cards.isEmpty())

        assertTrue(r.reopen(id))
        assertFalse(r.reopen(id))
        assertEquals(listOf("Streaming"), RenewalBoardRules.board(r.view(), today, RenewalTab.ALL).cards.map { it.title })

        world.clock.advance(91 * dayMs)
        assertEquals(
            "Nothing renewed off the list or cancelled in the last three months.",
            RenewalBoardRules.board(r.view(), today + 91, RenewalTab.DONE).empty,
        )
    }

    @Test
    fun theEditSheetSaysWhatEachRowIsNow() {
        val id = r.add("Car insurance", ObligationKind.INSURANCE, CivilDate.toEpochDay(2026, 11, 12), RenewalRepeat.YEARLY, cost = "412", cancelByDaysBefore = 7)
        r.setLead(id, 10)
        val rows = RenewalBoardRules.editRows(r.items().single(), today)
        assertEquals(
            listOf(
                "Renews" to "Thu 12 Nov", "Repeats" to "Every year", "Remind me" to "10 days before",
                "Cancel by" to "A week before", "Kind" to "Insurance", "Cost" to "£412 a year", "Pay link" to "Not set",
            ),
            rows.map { it.label to it.value },
        )
        assertEquals(RenewalEditKey.entries.toList(), rows.map { it.key })
    }

    @Test
    fun anEmptyComingUpPointsAtAll() {
        r.add("Passport", ObligationKind.LICENCE, today + 400)
        assertEquals("Nothing in the next 30 days. Pick All under Showing for the rest.", RenewalBoardRules.board(r.view(), today, RenewalTab.COMING_UP).empty)
        // An empty Coming up says so once: no "more" line beside it.
        assertNull(RenewalBoardRules.board(r.view(), today, RenewalTab.COMING_UP).more)
        assertNull(RenewalBoardRules.board(RenewalsView.EMPTY, today, RenewalTab.COMING_UP).empty)
    }

    @Test
    fun comingUpAndAllDifferAndOverdueStaysOnComingUp() {
        // Walk-through week 7, A11 (g7 3): the two lists were the same; "in 40 days" sat under "2 in the next 30 days".
        r.add("Car insurance", ObligationKind.INSURANCE, today + 3, RenewalRepeat.YEARLY, cost = "420", cancelByDaysBefore = 1)
        r.add("Streaming", ObligationKind.SUBSCRIPTION, today + 12, RenewalRepeat.MONTHLY, cost = "10.99")
        r.add("Boiler service", ObligationKind.BOILER, today + 40, RenewalRepeat.YEARLY)
        r.add("Gym", ObligationKind.SUBSCRIPTION, today + 75, RenewalRepeat.YEARLY)
        val coming = RenewalBoardRules.board(r.view(), today, RenewalTab.COMING_UP)
        assertEquals(listOf("Car insurance", "Streaming"), coming.cards.map { it.title })
        assertEquals("2 more renewals after the next 30 days. Pick All under Showing to see them.", coming.more)
        assertTrue(coming.summary.startsWith("2 in the next 30 days"))
        coming.cards.forEach { c -> assertFalse(c.badge.matches(Regex("in (3[1-9]|[4-9]\\d|\\d{3,}) days")), c.badge) }
        assertEquals(4, RenewalBoardRules.board(r.view(), today, RenewalTab.ALL).cards.size)
        // A week later the car insurance is overdue: it still leads Coming up.
        val later = RenewalBoardRules.board(r.view(), today + 7, RenewalTab.COMING_UP)
        assertEquals("Car insurance", later.cards.first().title)
        assertEquals("What needs doing now, then the next 30 days", RenewalBoardRules.showSheet(RenewalTab.COMING_UP).choices.first().line)
    }

    private fun item(due: Long) = RenewalItem(
        id = "x", title = "MOT", kind = ObligationKind.MOT, subject = null, notes = null, dueDay = due, cancelByDay = null,
        leadDays = 28, costPence = null, repeats = RenewalRepeat.YEARLY, repeatLabel = "Every year", state = RenewalState.LATER,
        meta = "", doneLabel = "MOT done", stopLabel = "Stop tracking", hasConflict = false,
    )

    @Test
    fun anOpenCardSaysItsDateOnce() {
        // Found and fixing week 10, A11 (g13 8): OCT 24, "Renews Sat 24 Oct" and "cancel in 2 days" by "Cancel by Fri 23 Oct".
        r.add("Car insurance", ObligationKind.INSURANCE, today + 3, RenewalRepeat.YEARLY, cost = "552", cancelByDaysBefore = 1)
        val c = RenewalBoardRules.board(r.view(), today, RenewalTab.ALL).cards.single()
        assertEquals("In 3 days", c.tiles[0].value)
        assertEquals(CivilDate.shortLabel(today + 2), c.tiles[1].value)
        assertTrue(RenewalBoardRules.badgeShown(c, open = false))
        assertFalse(RenewalBoardRules.badgeShown(c, open = true))
        // The date tile's day appears nowhere else on the open card.
        val dated = c.tiles.count { it.value.contains(CivilDate.shortLabel(today + 3)) }
        assertEquals(0, dated)
        assertEquals("Today", RenewalBoardRules.howFar(today, today))
        assertEquals("Tomorrow", RenewalBoardRules.howFar(today + 1, today))
        assertEquals("Yesterday", RenewalBoardRules.howFar(today - 1, today))
        assertEquals("3 days ago", RenewalBoardRules.howFar(today - 3, today))
        // A closed card keeps its badge open: "cancelled Thu 29 Oct" is said nowhere else.
        assertTrue(RenewalBoardRules.badgeShown(c.copy(closed = true), open = true))
    }
}
