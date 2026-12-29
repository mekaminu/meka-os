package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Every page under Ask in one shape, slice 17: Ask → Lists as the page shape (header, + Add, three numbers). */
class ListsPageTest {
    private val today = CivilDate.toEpochDay(2026, 11, 13)

    private fun promise(id: String, state: DueState) = PromiseItem(id, "Send the photos", "Sam", null, 0, today, state, "", false)
    private fun waiting(id: String, state: DueState) = WaitingItem(id, "Parcel", null, null, 0, null, today, state, "", false)
    private fun renewal(id: String, title: String, due: Long, state: RenewalState = RenewalState.LATER, cancelBy: Long? = null) = RenewalItem(
        id = id, title = title, kind = ObligationKind.INSURANCE, subject = null, notes = null, dueDay = due, cancelByDay = cancelBy,
        leadDays = 14, costPence = null, repeats = RenewalRepeat.YEARLY, repeatLabel = "Every year", state = state, meta = "",
        doneLabel = "Renewed", stopLabel = "Stop tracking", hasConflict = false,
    )
    private fun decision(id: String, state: DueState) = DecisionItem(id, "Keep the car", null, 0, today, DecisionStatus.ACTIVE, null, state, "", false)
    private fun shop(vararg t: String) = ShoppingView(t.mapIndexed { i, s -> ShoppingItem("s$i", s, false, null, "meka", 0) }, emptyList())

    private fun view(
        promised: List<PromiseItem> = emptyList(), waits: List<WaitingItem> = emptyList(),
        attention: List<RenewalItem> = emptyList(), upcoming: List<RenewalItem> = emptyList(), shopping: ShoppingView = ShoppingView.EMPTY,
    ) = ListsView(waits, emptyList(), emptyList(), RenewalsView(attention, upcoming, emptyList(), 0, 0), shopping, promised)

    @Test
    fun emptyListsSayItInWords() {
        val p = ListsPageRules.page(ListsView.EMPTY, today)
        assertEquals("Lists", p.title)
        assertEquals(3, p.tileCount)
        assertEquals(listOf("0", "0", "0"), p.tiles.map { it.number })
        assertTrue(p.tiles.none { it.lit })
        assertEquals(0, p.cardCount)
        assertEquals(ListsPageRules.BLANK_LINE, ListsPageRules.summary(ListsView.EMPTY))
    }

    @Test
    fun aBlankPageSaysItOnce() {
        // Walk-through 2026-11-22, A15: the summary, three "None" tiles and the tab's instruction said it five times.
        val v = ListsView.EMPTY
        assertTrue(ListsPageRules.blank(v))
        assertFalse(ListsPageRules.showsTiles(v))
        listOf("waiting", "someday", "decisions", "renewals", "shopping").forEach { assertEquals(null, ListsPageRules.tabEmpty(v, it)) }
        assertTrue(ListsPageRules.BLANK_LINE.contains("+ Add"))
        assertFalse(ListsPageRules.BLANK_LINE.contains("·"))
    }

    @Test
    fun aBlankPageIsOneCardWithNoTabsOverNothing() {
        // Walk-through 2026-12-27 A10 (g13 6): a line, then the tab row, then nothing under the lit tab.
        val v = ListsView.EMPTY
        assertTrue(ListsPageRules.showsBlankCard(v))
        assertFalse(ListsPageRules.showsTabs(v))
        assertEquals(null, ListsPageRules.summaryShown(v))
        assertTrue(ListsPageRules.BLANK_CARD_LINE.startsWith("Nothing on your lists yet."))
        assertEquals("Add to a list", ListsPageRules.ADD_FIRST)
        // The card's button is the page's one add: + Add steps back beside it.
        assertFalse(LifePageRules.addShown(ListsPageRules.showsBlankCard(v)))
        // Anything on any list brings the line and the tabs back, and the card goes.
        val one = view(shopping = shop("Milk"))
        assertFalse(ListsPageRules.showsBlankCard(one))
        assertTrue(ListsPageRules.showsTabs(one))
        // Nothing due: the tiles say so, so no "Nothing to chase, review or renew today." over them (A11, g13 5).
        assertEquals(null, ListsPageRules.summaryShown(one))
    }

    @Test
    fun aTabCountsOnlyWhatNoTileAboveSays() {
        // Walk-through 2026-12-20 A9 (g12 14): "5 to buy" on the tile, "Shopping 5" and the line over the list.
        val shopping = view(shopping = shop("Milk", "Bread", "Eggs", "Tea", "Rice"))
        assertEquals("5", ListsPageRules.tiles(shopping, today)[2].number)
        assertEquals(0, ListsPageRules.tabCount(shopping, "shopping"))
        // Promises either way, nothing due: the tile says "2 promises either way", so the tab says no 2.
        val calm = view(promised = listOf(promise("p", DueState.NONE)), waits = listOf(waiting("w", DueState.NONE)))
        assertEquals("2", ListsPageRules.tiles(calm, today)[0].number)
        assertEquals(0, ListsPageRules.tabCount(calm, "waiting"))
        // One due: the tile counts what's due, so the tab's count of both ways is a different number and stays.
        val due = view(promised = listOf(promise("p", DueState.DUE)), waits = listOf(waiting("w", DueState.NONE)))
        assertEquals("1", ListsPageRules.tiles(due, today)[0].number)
        assertEquals(2, ListsPageRules.tabCount(due, "waiting"))
        // Renewals' tile is a time, not a count: the tab keeps its number.
        val renewals = view(upcoming = listOf(renewal("r", "Home insurance", today + 20)))
        assertEquals(renewals.renewals.count, ListsPageRules.tabCount(renewals, "renewals"))
        listOf("waiting", "someday", "decisions", "renewals", "shopping").forEach { assertEquals(0, ListsPageRules.tabCount(ListsView.EMPTY, it)) }
    }

    @Test
    fun oneListInUseBringsTheNumbersAndTheOtherTabsLinesBack() {
        val v = view(shopping = shop("Milk"))
        assertFalse(ListsPageRules.blank(v))
        assertTrue(ListsPageRules.showsTiles(v))
        assertEquals(ListsPageRules.NOTHING_DUE, ListsPageRules.summary(v))
        assertEquals(ListsPageRules.WAITING_EMPTY, ListsPageRules.tabEmpty(v, "waiting"))
        assertEquals(ListsPageRules.RENEWALS_EMPTY, ListsPageRules.tabEmpty(v, "renewals"))
        assertEquals(null, ListsPageRules.tabEmpty(v, "shopping"))
        val promised = view(promised = listOf(promise("p", DueState.NONE)))
        assertEquals(null, ListsPageRules.tabEmpty(promised, "waiting"))
        assertEquals(ShoppingRules.EMPTY_LINE, ListsPageRules.tabEmpty(promised, "shopping"))
    }

    @Test
    fun promisesDueOrToChaseAreLit() {
        val t = ListsPageRules.tiles(view(listOf(promise("p", DueState.DUE)), listOf(waiting("w", DueState.DUE), waiting("w2", DueState.NONE))), today)[0]
        assertEquals("2", t.number)
        assertEquals("due or to chase", t.label)
        assertTrue(t.lit)
        val calm = ListsPageRules.tiles(view(listOf(promise("p", DueState.NONE))), today)[0]
        assertEquals("1", calm.number)
        assertEquals("promised or awaited", calm.label)
        assertFalse(calm.lit)
    }

    @Test
    fun theLineUnderTheTitleSaysOnlyWhatTheTilesDont() {
        // Walk-through 2026-12-27 A11 (g13 5): "1 promise due · 1 to chase · 1 to cancel or keep" sat over "2 due or to
        // chase" and "2 days to cancel Car insurance".
        assertTrue(ListsPageRules.LINE_SAYS_ONLY_WHAT_TILES_DONT)
        val cancel = renewal("s", "Car insurance", today + 20, RenewalState.CANCEL_BY, cancelBy = today + 2)
        val many = view(promised = listOf(promise("p", DueState.DUE)), waits = listOf(waiting("w", DueState.DUE)), attention = listOf(cancel))
        assertEquals("1 promise due · 1 to chase · 1 to cancel or keep", many.dueLine)
        val tiles = ListsPageRules.tiles(many, today)
        assertEquals("2" to "due or to chase", tiles[0].number to tiles[0].label)
        assertEquals("to cancel Car insurance", tiles[1].label)
        assertEquals(null, ListsPageRules.summaryShown(many))
        // A second renewal needing him isn't on a tile, so the line says it, and only it.
        val over = renewal("o", "TV licence", today - 2, RenewalState.OVERDUE)
        val two = view(promised = listOf(promise("p", DueState.DUE)), attention = listOf(over, cancel))
        assertEquals("1 more renewal needs you", ListsPageRules.summaryShown(two))
        // A decision to review has no tile: the line says it.
        val decided = ListsView(emptyList(), emptyList(), listOf(decision("d", DueState.DUE)))
        assertEquals("1 decision to review", ListsPageRules.summaryShown(decided))
        // A calm page: numbers, not words, and no "promise either way".
        val calm = ListsPageRules.tiles(view(shopping = shop("Milk")), today)
        assertEquals(listOf("0", "0", "1"), calm.map { it.number })
        assertEquals(listOf("promised or awaited", "renewals", "to buy"), calm.map { it.label })
    }

    @Test
    fun theNextRenewalIsHowSoonAndWhat() {
        val t = ListsPageRules.tiles(view(upcoming = listOf(renewal("b", "Boiler service", today + 40), renewal("c", "Car insurance", today + 12))), today)[1]
        assertEquals("12 days", t.number)
        assertEquals("to Car insurance", t.label)
        assertFalse(t.lit)
    }

    @Test
    fun aCancelByOrOverdueRenewalLeadsLit() {
        val cancel = renewal("s", "Streaming", today + 20, RenewalState.CANCEL_BY, cancelBy = today + 3)
        val t = ListsPageRules.tiles(view(attention = listOf(cancel), upcoming = listOf(renewal("c", "Car insurance", today + 5))), today)[1]
        assertEquals("3 days", t.number)
        assertEquals("to cancel Streaming", t.label)
        assertTrue(t.lit)
        val over = ListsPageRules.tiles(view(attention = listOf(renewal("o", "TV licence", today - 2, RenewalState.OVERDUE))), today)[1]
        assertEquals("Overdue", over.number)
        assertEquals("TV licence", over.label)
        assertTrue(over.lit)
    }

    @Test
    fun shoppingCountsWhatsToBuy() {
        assertEquals("3", ListsPageRules.tiles(view(shopping = shop("Milk", "Bread", "Eggs")), today)[2].number)
        assertEquals("0", ListsPageRules.tiles(ListsView.EMPTY, today)[2].number)
    }

    @Test
    fun addHoldsEveryWayInAndEachLandsOnItsTab() {
        val p = ListsPageRules.page(ListsView.EMPTY, today)
        assertEquals(6, p.addChoiceCount)
        assertEquals(
            listOf("waiting", "waiting", "someday", "decisions", "renewals", "shopping"),
            p.addChoices.map { ListsPageRules.tabFor(it.key) },
        )
        assertTrue(p.addChoices.all { it.hint.isNotBlank() })
    }
}
