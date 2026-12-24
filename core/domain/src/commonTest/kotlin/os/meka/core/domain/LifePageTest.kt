package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LifePageTest {
    private val cal = LocalCalendar.UTC
    private val day = 20_740L // Wed 14 Oct 2026
    private fun at(h: Int, m: Int = 0, d: Long = day) = cal.toEpochMs(d, h * 60 + m)

    private fun row(id: String, title: String, due: Long?) =
        CarRow(id, title, "note for $title", "line", if (due != null) "r-$id" else null, dueDay = due)

    private fun car(id: String, title: String, vararg rows: CarRow, lapses: List<String> = emptyList()) =
        CarView.EMPTY.copy(carId = id, title = title, rows = rows.toList(), lapses = lapses)

    private val fuel = FuelView(
        FuelRules.OK, "line",
        listOf(
            FuelBlock(
                FuelKind.E10, "UNLEADED (E10)", "summary", null,
                listOf(
                    FuelPriceRow("Oakfield Fuel", "141.9p", "2 km", false, false, 51.5, -0.1),
                    FuelPriceRow("Sam's Garage", "138.9p", "1 km", true, false, 51.5, -0.1),
                ),
            ),
        ),
    )

    @Test
    fun aCardShowsFiveRowsCountsAllAndOffersSeeAll() {
        val rows = (1..7).map { PageRow("k$it", "Row $it", "", "", false) }
        val c = LifePageRules.card("x", "Things", rows)
        assertEquals(5, c.rows.size)
        assertEquals(7, c.count)
        assertEquals("See all", c.more)
        assertNull(LifePageRules.card("x", "Things", rows.take(5)).more)
        assertEquals("Find my car", LifePageRules.card("x", "Things", rows.take(1), more = "Find my car").more)
    }

    @Test
    fun untilSaysHowFarOffADayIs() {
        assertEquals("today", LifePageRules.until(day, day))
        assertEquals("tomorrow", LifePageRules.until(day + 1, day))
        assertEquals("5 days", LifePageRules.until(day + 5, day))
        assertEquals("3 wks", LifePageRules.until(day + 21, day))
        assertEquals("4 mths", LifePageRules.until(day + 125, day))
        assertEquals("overdue", LifePageRules.until(day - 1, day))
    }

    @Test
    fun carPageHasThreeTilesDatesSoonestFirstAndParked() {
        val cars = CarsView(listOf(car(CarRules.ENTITY_ID, "Car", row("mot", "MOT", day + 21), row("tax", "Car tax", day + 3), row("service", "Car service", null))), true)
        val spot = ParkedSpot(CarRules.ENTITY_ID, 51.5, -0.1, 6.0, at(8, 10), "Level 2")
        val parked = ParkingRules.rows(mapOf(spot.carId to spot), cars, at(9), cal)
        val p = CarPageRules.page(cars, parked, TimersView.EMPTY, fuel, day, at(9), cal)

        assertEquals("Car", p.title)
        assertEquals(3, p.tiles.size)
        assertEquals(PageTile("3 days", "to the tax", true), p.tiles[0])
        assertEquals(PageTile("138.9p", "cheapest unleaded near", false), p.tiles[1])
        assertEquals(PageTile("Level 2", "parked · 08:10", false), p.tiles[2])

        val dates = p.cards[0]
        assertEquals("Dates", dates.title)
        assertEquals(listOf("Car tax", "MOT"), dates.rows.map { it.name }) // untracked service left out
        assertEquals("Sat 17 Oct", dates.rows[0].whenText)
        assertTrue(dates.rows[0].lit)
        assertFalse(dates.rows[1].lit)
        assertEquals("date:car:tax", dates.rows[0].key)
        assertEquals("All dates", dates.more)

        val park = p.cards[1]
        assertEquals("Find my car", park.more)
        assertEquals("Level 2", park.rows.single().name)
        assertEquals("08:10", park.rows.single().whenText)
        // A22 (g6d 8): the time is on the right, so the line doesn't say "Parked 08:10" again.
        assertEquals("50 min ago · ±6 m", DateGlue.plain(park.rows.single().line))
        assertEquals("parked:car", park.rows.single().key)
        assertEquals(listOf("parked", "timer", "date"), p.addChoices.map { it.key })
    }

    @Test
    fun theFuelTileNeverPromisesPricesTheCardDoesntShow() {
        // Found and fixing week 4, A22: "Fuel / prices below" sat over a card asking for location.
        fun label(state: String) = CarPageRules.page(CarsView(listOf(car(CarRules.ENTITY_ID, "Car", row("mot", "MOT", day + 21))), true), emptyList(), TimersView.EMPTY, FuelView(state, "", emptyList()), day, at(9), cal).tiles[1].label
        assertEquals("needs location", label(FuelRules.NO_LOCATION))
        assertEquals("prices off", label(FuelRules.OFF))
        assertEquals("looking…", label(FuelRules.LOOKING))
        assertEquals("no prices now", label(FuelRules.OFFLINE))
        assertEquals("none near", label(FuelRules.OK))
        assertEquals("near you", label(FuelRules.IDLE))
    }

    @Test
    fun aBlankCarPageSaysItOnceWithNoTilesOrCards() {
        // Walk-through 2026-11-22 A15: "No dates / added yet" over "No dates yet · + Add puts…", "Not parked / right now"
        // over "Not parked. When you leave…", See all on an empty Fuel card; now only the one line and its button.
        val p = CarPageRules.page(CarsView.EMPTY, emptyList(), TimersView.EMPTY, FuelView.IDLE, day, at(9), cal)
        assertTrue(CarPageRules.blank(CarsView.EMPTY, emptyList(), TimersView.EMPTY))
        assertEquals(0, p.tileCount)
        assertEquals(0, p.cards.size)
        assertFalse("+ Add" in CarPageRules.EMPTY_LINE)
        // Week 9 A8 (g21 5): one add on a blank page, the card's, opening the same sheet as + Add with all three.
        assertEquals("Add to Car", CarPageRules.ADD_FIRST)
        assertEquals(CarPageRules.ADD_TITLE, CarPageRules.ADD_FIRST)
        assertFalse(LifePageRules.addShown(CarPageRules.emptyCardAdds(blank = true)))
        assertTrue(LifePageRules.addShown(CarPageRules.emptyCardAdds(blank = false)))
        assertTrue("where you parked" in CarPageRules.EMPTY_LINE && "parking timer" in CarPageRules.EMPTY_LINE)
        // Week 9 A12 (g21 13): the blank line is no paragraph; when the reminders come is said only behind the ⓘ.
        for (line in listOf(CarPageRules.EMPTY_LINE, CarPageRules.MAC_EMPTY_LINE)) {
            assertFalse("reminds" in line, line)
            assertTrue(line.split(". ").size <= 2, line)
        }
        assertTrue("a month and a week before" in CarPageRules.INFO && "a month and a week before" in CarPageRules.MAC_INFO)
        assertEquals("Tap + Add and pick “Where I parked”.", CarPageRules.PARKED_EMPTY)
        assertFalse("parked" in CarPageRules.MAC_EMPTY_LINE)
        assertTrue("parking timer" in CarPageRules.MAC_EMPTY_LINE)
        assertTrue(ScreenSenseRules.problems(listOf(CarPageRules.MAC_EMPTY_LINE)).isEmpty())
        assertEquals(CarPageRules.INFO, p.info)
        assertEquals(listOf("parked", "timer", "date"), p.addChoices.map { it.key })
        assertTrue(ScreenSenseRules.problems(listOf(CarPageRules.EMPTY_LINE)).isEmpty())
        // Fuel prices already found near him keep their card on a blank page, with nothing else.
        assertEquals(listOf(CarPageRules.FUEL), CarPageRules.page(CarsView.EMPTY, emptyList(), TimersView.EMPTY, fuel, day, at(9), cal).cards.map { it.key })
        // The Mac's blank page: no tiles or cards either.
        val mac = CarPageRules.macPage(CarsView.EMPTY, TimersView.EMPTY, day)
        assertEquals(0, mac.tileCount)
        assertEquals(0, mac.cards.size)
        // A registration, a date or a second car brings the page back.
        assertFalse(CarPageRules.blank(CarsView(listOf(CarView("AB12 CDE", emptyList(), "")), true), emptyList(), TimersView.EMPTY))
        assertFalse(CarPageRules.blank(CarsView(listOf(car(CarRules.ENTITY_ID, "Car"), car("car2", "Car 2")), true), emptyList(), TimersView.EMPTY))
        val one = CarsView(listOf(car(CarRules.ENTITY_ID, "Car", row("mot", "MOT", day + 21))), true)
        val q = CarPageRules.page(one, emptyList(), TimersView.EMPTY, FuelView.IDLE, day, at(9), cal)
        assertEquals(listOf("3 wks", "Fuel", "Not parked"), q.tiles.map { it.number })
        assertTrue(ScreenSenseRules.problems(q.tiles.flatMap { listOf(it.number, it.label) }).isEmpty())
        assertEquals(CarPageRules.PARKED_EMPTY, q.cards[1].empty)
        assertNull(q.cards[1].more)
    }

    @Test
    fun twoCarsNameTheCarAndARanOutDateLeads() {
        val cars = CarsView(
            listOf(
                car(CarRules.ENTITY_ID, "the Golf", row("mot", "MOT", day + 40)),
                car("car2", "Car 2", row("insurance", "Car insurance", day + 10), lapses = listOf("Untaxed · tax it before you drive")),
            ),
            true,
        )
        val p = CarPageRules.page(cars, emptyList(), TimersView.EMPTY, FuelView.IDLE, day, at(9), cal)
        assertEquals(PageTile("Untaxed", "tax Car 2 before you drive", true), p.tiles[0])
        assertEquals("Car 2 · note for Car insurance", p.cards[0].rows[0].line)
        assertEquals("date:car2:insurance", p.cards[0].rows[0].key)
    }

    // Walk-through 2026-11-15, g7 7: with two cars a tile names the car in its words, never after a dot ("to the MOT · /
    // The Golf", "paid until · / The Golf" ended the tile's first line on the dot).
    @Test
    fun twoCarsTilesNameTheCarWithNoDot() {
        val cars = CarsView(
            listOf(car(CarRules.ENTITY_ID, "the Golf", row("mot", "MOT", day + 4)), car("car2", "Car 2", row("tax", "Car tax", day + 30))),
            true,
        )
        val p = CarPageRules.page(cars, emptyList(), TimersView.EMPTY, FuelView.IDLE, day, at(9), cal)
        assertEquals(PageTile("4 days", "to the Golf's MOT", true), p.tiles[0])
        val two = CarsView(listOf(car(CarRules.ENTITY_ID, "the Golf", row("mot", "MOT", day + 4)), car("car2", "Car 2", row("tax", "Car tax", day + 2))), true)
        assertEquals("to Car 2's tax", CarPageRules.page(two, emptyList(), TimersView.EMPTY, FuelView.IDLE, day, at(9), cal).tiles[0].label)
        val ranOut = CarsView(listOf(car(CarRules.ENTITY_ID, "The Golf", row("mot", "MOT", day - 2), lapses = listOf("MOT ran out · book it")), car("car2", "Car 2")), true)
        assertEquals(PageTile("Ran out", "The Golf's MOT · book it", true), CarPageRules.page(ranOut, emptyList(), TimersView.EMPTY, FuelView.IDLE, day, at(9), cal).tiles[0])
        assertEquals("the Golf's", CarPageRules.owner("The Golf"))
        assertEquals("Car 2's", CarPageRules.owner("Car 2"))
        p.tiles.forEach { t -> assertFalse("·" in t.label, "a dot in \"${t.label}\"") }
        // The closed Fold's tile holds "Golf's MOT" together, so the words break "to the / Golf's MOT".
        assertTrue(LifePageRules.tileLabel("to the Golf's MOT").endsWith("Golf's${nb}MOT"))
    }

    @Test
    fun theMacPageCountsDatesAndShowsTheTimerWithNoParkingOrFuel() {
        val cars = CarsView(listOf(car(CarRules.ENTITY_ID, "Car", row("mot", "MOT", day + 21), row("tax", "Car tax", day + 40))), true)
        val p = CarPageRules.macPage(cars, TimersView.EMPTY, day)
        assertEquals(listOf("3 wks", "2", "No timer"), p.tiles.map { it.number })
        assertEquals("dates on the radar", p.tiles[1].label)
        assertEquals(listOf("Dates"), p.cards.map { it.title })
        assertEquals(listOf("timer", "date"), p.addChoices.map { it.key })
    }

    @Test
    fun theFuelCardListsForecourtsCheapestLitAndTakesTwoFuelsInTurn() {
        val one = CarPageRules.fuelCard(fuel)
        assertEquals("Fuel near you", one.title)
        assertEquals(listOf("Oakfield Fuel", "Sam's Garage"), one.rows.map { it.name })
        assertEquals("2 km", one.rows[0].line)
        assertEquals("138.9p", one.rows[1].whenText)
        assertTrue(one.rows[1].lit)
        assertEquals("See all", one.more)
        assertEquals("Sam's Garage", CarPageRules.fuelRowOf(fuel, one.rows[1].key)?.second?.title)
        assertNull(CarPageRules.fuelRowOf(fuel, "fuel:B7:0"))

        val diesel = FuelBlock(
            FuelKind.B7, "DIESEL", "summary", null,
            (1..4).map { FuelPriceRow("Diesel $it", "14$it.9p", "$it km", it == 1, false, 51.5, -0.1) },
        )
        val two = CarPageRules.fuelCard(fuel.copy(blocks = fuel.blocks + diesel))
        assertEquals(6, two.count)
        assertEquals(listOf("Oakfield Fuel", "Diesel 1", "Sam's Garage", "Diesel 2", "Diesel 3"), two.rows.map { it.name })
        assertEquals("Diesel · 1 km", two.rows[1].line)
        assertEquals("fuel:B7:2", two.rows[4].key)
    }

    @Test
    fun theFuelCardSaysWhyItIsEmptyAndStillOpensItsSheet() {
        val none = CarPageRules.fuelCard(FuelView(FuelRules.NO_LOCATION, FuelRules.NO_LOCATION_LINE, emptyList()))
        assertTrue(none.rows.isEmpty())
        assertEquals(FuelRules.NO_LOCATION_LINE, none.empty)
        assertEquals("See all", none.more)
        val nothingNear = CarPageRules.fuelCard(FuelView(FuelRules.OK, "line", listOf(FuelBlock(FuelKind.B7, "DIESEL", "No diesel prices within 8 km", null, emptyList()))))
        assertEquals("No diesel prices within 8 km", nothingNear.empty)
    }

    @Test
    fun carHasOneGoldActionPlusAddOrOnABlankPageAddTheCarsDates() {
        assertTrue(CarPageRules.gold(LifePageRules.ADD, blank = false))
        assertFalse(CarPageRules.gold(LifePageRules.ADD, blank = true))
        assertTrue(CarPageRules.gold(CarPageRules.ADD_FIRST, blank = true))
        listOf(CarPageRules.ALL_DATES, ParkingRules.FIND, CarPageRules.FUEL_MORE, CarPageRules.BLUETOOTH_ALLOW, CarBluetoothRules.PICK,
            ParkingTimerRules.STOP, ParkingTimerRules.CLEAR, CarBluetoothRules.CHANGE).forEach {
            assertFalse(CarPageRules.gold(it, blank = false), it)
            assertFalse(CarPageRules.gold(it, blank = true), it)
        }
    }

    @Test
    fun theBluetoothCardHasARowACarAndAsksForNearbyDevicesFirst() {
        val cars = CarsView(listOf(car(CarRules.ENTITY_ID, "the Golf"), car("car2", "Car 2")), true)
        val links = mapOf("car2" to CarLink("car2", "AA:BB", "MY VW 1234"))
        val c = CarPageRules.bluetoothCard(cars, links, allowed = true)
        assertEquals("Car Bluetooth", c.title)
        assertEquals(listOf("The Golf", "Car 2"), c.rows.map { it.name })
        assertEquals(listOf("Pick", "Change"), c.rows.map { it.whenText })
        assertEquals(listOf(false, false), c.rows.map { it.lit })
        assertEquals("Bluetooth · MY VW 1234", c.rows[1].line)
        assertEquals("bt:car2", c.rows[1].key)
        assertNull(c.more)

        val ask = CarPageRules.bluetoothCard(cars, links, allowed = false)
        assertTrue(ask.rows.isEmpty())
        assertEquals("Allow", ask.more)
        assertEquals(CarBluetoothRules.NEEDS_PERMISSION, ask.empty)
    }

    @Test
    fun theCarPageEndsWithTheFuelAndBluetoothCards() {
        val cars = CarsView(listOf(car(CarRules.ENTITY_ID, "Car", row("mot", "MOT", day + 21))), true)
        val p = CarPageRules.page(cars, emptyList(), TimersView.EMPTY, fuel, day, at(9), cal)
        assertEquals(listOf("Dates", "Parked", "Fuel near you", "Car Bluetooth"), p.cards.map { it.title })
        assertTrue(ScreenSenseRules.problems(p.cards.flatMap { c -> c.rows.flatMap { listOf(it.name, it.line, it.whenText) } + listOfNotNull(c.empty) }).isEmpty())
    }

    // Walk-through 2026-11-08, A14: no word or dot left alone at a line's end on a page.
    private val nb = LifeTileRules.GLUE

    @Test
    fun aTileLabelKeepsItsLastShortPairAndItsDotWithTheWordBefore() {
        assertEquals("to${nb}the${nb}MOT".replaceFirst(nb, " "), LifePageRules.tileLabel("to the MOT"))
        assertEquals("parked$nb· 08:10", LifePageRules.tileLabel("parked · 08:10"))
        assertEquals("cheapest unleaded near", LifePageRules.tileLabel("cheapest unleaded near")) // "unleaded near" is wider than a tile
        assertEquals("to go", LifePageRules.tileLabel("to go"))
        assertEquals("next 30 days", LifePageRules.tileLabel("next 30 days").replace(nb, " "))
        assertFalse(LifePageRules.tileLabel("cheapest unleaded near").contains(nb))
    }

    @Test
    fun shownWordsHoldTheirLastPairDatesAndDots() {
        val s = LifePageRules.shown("Seville · 4 days · next one on 28 Oct")
        assertEquals("Seville · 4 days · next one on 28 Oct", DateGlue.plain(s))
        assertTrue("28${nb}Oct" in s)
        assertFalse(s.split(' ').any { it == "·" }, "a dot stands alone in \"$s\"")
        val empty = LifePageRules.shown(CarPageRules.DATES_EMPTY)
        assertTrue(empty.endsWith("service${nb}here"))
    }

    @Test
    fun addIsTheGoldActionUnlessTheEmptyCardsButtonIs() {
        // Walk-through 2026-12-01 A16: a blank page's empty card has the one gold button, so + Add steps back.
        assertTrue(LifePageRules.addIsGold(blank = false))
        assertFalse(LifePageRules.addIsGold(blank = true))
    }

    @Test
    fun aBlankPagesEmptyCardIsItsOnlyAdd() {
        // Walk-through 2026-12-06 A15: Errands, Dinners, Gifts … blank showed + Add beside "Add an errand"; two adds.
        assertTrue(LifePageRules.addShown(emptyCardAdds = false))
        assertFalse(LifePageRules.addShown(emptyCardAdds = true))
    }

    @Test
    fun litThingsReadInTheStrongInkNotGold() {
        // Walk-through 2026-12-06 A15: + Add is a Life page's one gold; a lit tile's words and a lit row's day read in
        // the strong ink, the rest in the grey, and a card's link is never gold.
        assertEquals(PageInk.STRONG, LifePageRules.tileWords(PageTile("Sat", "to Sam's birthday", true)))
        assertEquals(PageInk.QUIET, LifePageRules.tileWords(PageTile("3 wks", "to the MOT", false)))
        assertEquals(PageInk.STRONG, LifePageRules.rowDay(PageRow("r", "MOT", "line", "Sat 24 Oct", true)))
        assertEquals(PageInk.QUIET, LifePageRules.rowDay(PageRow("r", "Tax", "line", "Mon 4 Jan", false)))
        assertFalse(LifePageRules.LINK_IS_GOLD)
    }

    @Test
    fun aTitleStepsDownOnOneLineBeforeItWraps() {
        // Found and fixing, week 8, A7: "Life admin / hour" took two Display lines beside + Add on the closed Fold.
        val fits = LifePageRules.titleFits(maxSp = 34, minSp = 19)
        assertEquals(TitleFit(34, 1), fits.first())
        // Every one-line size comes before any two-line one, each run from the page size down.
        assertEquals((34 downTo 19).map { TitleFit(it, 1) }, fits.takeWhile { it.lines == 1 })
        assertEquals((34 downTo 19).map { TitleFit(it, 2) }, fits.dropWhile { it.lines == 1 })
        assertEquals(TitleFit(19, 2), fits.last())
        assertEquals(listOf(TitleFit(19, 1), TitleFit(19, 2)), LifePageRules.titleFits(19, 19))
    }

    /** Found and fixing week 9, A5 (g08 4): an ⓘ's help laid for its width never breaks early for a hold. */
    @Test
    fun helpLaidForItsWidthNeverBreaksEarlyForAHold() {
        fun lines(width: Int) = { s: String ->
            var n = 1
            var at = 0
            for (w in s.split(' ', '\n')) {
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
            return out + cur
        }
        val study = StudyPageRules.PLAN_HELP
        val calendars = CalendarsPageRules.info(anyEditable = false, onToday = true, phone = true, mac = false)
        // Study's plan help (week 9 A5, then shortened in A12): laid for its width, no line ends with room for the next word.
        val studyLaid = laid(LifePageRules.laid(study, lines(43)), 43)
        assertTrue(studyLaid.size > 1)
        studyLaid.zipWithNext().forEach { (a, b) -> assertTrue(a.length + 1 + b.substringBefore(' ').length > 43, "$a / $b") }
        // At every width, a paragraph at a time: the same words, never more lines than shown, never a word left alone.
        // Week 9 A5 (g20 8): the Emergency card's help goes through the same ⓘ, laid the same way.
        for (text in listOf(study, calendars, EmergencyPageRules.INFO, LeavePageRules.INFO, FactsPageRules.INFO)) {
            val paras = text.split(LifePageRules.PARAGRAPH)
            for (w in 24..60) {
                val got = LifePageRules.laid(text, lines(w)).split(LifePageRules.PARAGRAPH)
                assertEquals(text, DateGlue.plain(got.joinToString(LifePageRules.PARAGRAPH)), "$w")
                paras.zip(got).forEach { (p, g) ->
                    val before = LifePageRules.shown(p)
                    assertTrue(lines(w)(g) <= lines(w)(before), "$w: $g")
                    val l = laid(g, w)
                    if (l.size > 1 && DateGlue.plain(laid(before, w).last()).contains(' ')) assertTrue(DateGlue.plain(l.last()).contains(' '), "$w: $l")
                }
            }
            // A width it fits whole reads as shown.
            assertEquals(LifePageRules.shown(text), LifePageRules.laid(text, lines(10_000)))
        }
    }

    @Test
    fun theInfoGlyphIsNeverGoldSoAddIsThePagesOneGold() {
        // Week 9 A15 (g16 4): Family's ⓘ in gold beside its filled gold + Add was two golds on one page.
        assertFalse(LifePageRules.INFO_IS_GOLD)
        assertTrue(LifePageRules.addIsGold(blank = false))
    }
}
