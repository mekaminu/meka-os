package os.meka.core.domain

/**
 * Every page under Ask in one shape (approved by Meka 2026-11-11 22:19, `docs/design/look/LifePage.dc.html`, look
 * review batch 1; Car and People first): the title with an ⓘ that unfolds what the page does, one gold **+ Add** that
 * opens a sheet (no open input boxes or chip rows on the page), **three number tiles**, then **cards of at most five
 * rows** with See all. Both apps draw a page from a [LifePageView]; what a row or + Add's choice does stays the app's
 * own (each is named by a key). Non-AI, pure.
 */
data class PageTile(
    /** "3 wks", "£1.38", "Level 2"; a word while there is nothing to count ("No dates": never a lone dash, the quality gate). */
    val number: String,
    /** "to the MOT", "cheapest unleaded near", "parked · 08:10". */
    val label: String,
    /** Something is due soon or needs him: its words read in the strong ink ([LifePageRules.tileWords]), never gold. */
    val lit: Boolean,
)

/** How a Life page draws a lit thing without gold: the primary ink (strong) or the grey (quiet). */
enum class PageInk { STRONG, QUIET }

data class PageRow(
    /** What the app opens on a tap ("date:car:mot", "parked:car2"). */
    val key: String,
    val name: String,
    /** The grey line under the name. */
    val line: String,
    /** On the right: "Wed 2 Dec", "08:10", or "". */
    val whenText: String,
    /** The right-hand text in the strong ink (due within a week; [LifePageRules.rowDay]), never gold. */
    val lit: Boolean,
)

data class PageCard(
    val key: String,
    val title: String,
    /** The count pill: every row the card has, shown or not. */
    val count: Int,
    /** At most [LifePageRules.MAX_ROWS]. */
    val rows: List<PageRow>,
    /** The link at the card's top right ("See all", "Find my car"), in the page's ink ([LifePageRules.LINK_IS_GOLD]), or null. */
    val more: String?,
    /** What an empty card says ("No dates yet · + Add puts the MOT, tax, insurance and service here"). */
    val empty: String? = null,
    /**
     * A number tile over the page already counts exactly this card's rows ("2 / to call" over Who to call, "3 / bins on
     * your list" over Your bins), so the card's pill would say it a second time (found and fixing, week 9, A9).
     */
    val tileCounts: Boolean = false,
    /**
     * A grey line inside the card, under its rows or its empty line, that says why the card may be out of date (found and
     * fixing, week 9, A11: Family's "Connect this device to your server first." sat loose between + Add and the cards); null
     * with nothing to say.
     */
    val foot: String? = null,
) {
    val rowCount: Int get() = rows.size
    fun rowAt(index: Int): PageRow = rows[index]

    /**
     * Whether the count pill shows: never a "0" beside a card with nothing in it (walk-through 2026-11-15, A9), nor a "1"
     * beside the one row it counts (walk-through 2026-11-22, A22: "Your bins 1", "Parked 1", "Booked 1"). A lone count
     * still shows when its row isn't on the card. Never when a tile over the page counts the same rows ([tileCounts]).
     */
    val showsCount: Boolean get() = !tileCounts && (count > 1 || (count == 1 && rows.isEmpty()))
}

/** One choice in + Add's sheet ("A date", "Where I parked"): the app maps [key] to what it already does. */
data class AddChoice(val key: String, val label: String, val hint: String)

/** One size a page title tries: [sp] on at most [lines] lines ([LifePageRules.titleFits]). */
data class TitleFit(val sp: Int, val lines: Int)

data class LifePageView(
    val title: String,
    /** What the ⓘ unfolds: one or two plain sentences. */
    val info: String,
    /** Three, or none on a blank page (Lists and Kids with nothing in them say it once in their header). */
    val tiles: List<PageTile>,
    val cards: List<PageCard>,
    /** "Add to Car". */
    val addTitle: String,
    val addChoices: List<AddChoice>,
) {
    val tileCount: Int get() = tiles.size
    fun tileAt(index: Int): PageTile = tiles[index]
    val cardCount: Int get() = cards.size
    fun cardAt(index: Int): PageCard = cards[index]
    val addChoiceCount: Int get() = addChoices.size
    fun addChoiceAt(index: Int): AddChoice = addChoices[index]
}

object LifePageRules {
    /** A card shows at most this many rows; the rest are behind See all. */
    const val MAX_ROWS = 5
    const val SEE_ALL = "See all"
    const val ADD = "+ Add"
    /** The ⓘ's spoken name. */
    const val INFO_LABEL = "What this page does"

    /**
     * Found and fixing, week 9, A15 (g16 4): Family with a partner named and no link yet drew its ⓘ in gold beside the
     * filled gold + Add, two golds on one page (as on every page whose + Add leads). The ⓘ is help, not the thing to do
     * next: its circle and "i" are in the quiet inks (as the Calendar tab's already are), so + Add, or the empty card's
     * button, is the page's one gold.
     */
    const val INFO_IS_GOLD = false

    /**
     * Help is a few lines, not a page (walk-through 2026-12-20 A12, rule 5): what an ⓘ says is at most this many words
     * (about six lines on the closed Fold), and a sheet's note over its choices at most [NOTE_MAX_WORDS] (about four).
     */
    const val INFO_MAX_WORDS = 60
    const val NOTE_MAX_WORDS = 40

    /** The words in [text], as a reader counts them ("▶ Sample" is one, an arrow none). */
    fun words(text: String): Int = text.split(Regex("[\\s\u00A0]+")).count { w -> w.any { it.isLetterOrDigit() } }

    /**
     * One gold action per screen (walk-through 2026-12-01 A16): + Add is gold unless the page is [blank], when its empty
     * card's one button ("Add your first …") is the gold action and + Add is outlined beside it (still there, still opens
     * the same sheet).
     */
    fun addIsGold(blank: Boolean): Boolean = !blank

    /** A + Add that has stepped back ([addIsGold] false): its outline and words are in ink, not gold (week 8, A15). */
    const val QUIET_ADD_IS_GOLD = false

    /**
     * Whether the header's + Add is drawn (walk-through 2026-12-06 A15: Errands, Emergency, Dinners, Gifts, Kids, Facts,
     * Appointments, Trips and Life admin, blank, offered the outlined + Add beside the empty card's "Add an errand" /
     * "Add a birthday" …, two ways to do the same thing). While the page's empty card holds its one button, that button
     * is the page's only add and + Add isn't drawn; it appears with the first thing added. A page whose + Add steps back
     * for another reason (Family not connected) keeps it outlined ([addIsGold]).
     */
    fun addShown(emptyCardAdds: Boolean): Boolean = !emptyCardAdds

    /**
     * + Add (or a blank page's one button) is a Life page's only gold (walk-through 2026-12-06 A15: Gifts, Dinners,
     * Leave, Appointments, Car and Date night lit their tiles' numbers, their rows' days and See all in gold beside the
     * gold + Add). A card's link (See all, Find my car) is never gold: it reads in the page's ink.
     */
    const val LINK_IS_GOLD = false

    /**
     * A tile's words: [PageInk.STRONG] when the tile is lit (something due soon or needing him), else the quiet grey.
     * Its number is always the strong ink, never gold.
     */
    fun tileWords(t: PageTile): PageInk = if (t.lit) PageInk.STRONG else PageInk.QUIET

    /**
     * The sizes a page title tries beside its ⓘ and + Add, in order (found and fixing, week 8, A7: "Life admin / hour",
     * "What Navilife / knows" and "Emergency / card" took two Display lines on the closed Fold once + Add was there,
     * because the title wrapped before it stepped down). A title first steps down from [maxSp] to [minSp] on one line;
     * only one too long for one line at [minSp] ("Things to sort at the places you pass most weeks") takes two lines,
     * from [maxSp] down again. The first size that fits is the one drawn; none fitting draws [minSp] on two lines.
     */
    fun titleFits(maxSp: Int, minSp: Int): List<TitleFit> {
        require(minSp in 1..maxSp) { "minSp must be between 1 and maxSp" }
        return (1..2).flatMap { lines -> (maxSp downTo minSp).map { TitleFit(it, lines) } }
    }

    /**
     * The line under a page's header, or null (found and fixing, week 7, A15: "6 facts · Obi can use 5 · 1 kept from AI"
     * over the tiles "6 facts / 5 Obi can use / 1 kept from AI", "6 errands at 3 places" over "6 errands waiting / 3
     * places", "3 of 7 dinners planned" over a tile reading the same, "7 lines" over the Emergency card's three counts).
     * The tiles are the page's numbers, said once: while they show, a summary that only counts again is not drawn. A
     * [blank] page has no tiles and says its one line in its raised card instead, so nothing goes under its header either.
     */
    fun headerLine(summary: String, showsTiles: Boolean, blank: Boolean): String? = summary.takeUnless { blank || showsTiles || it.isBlank() }

    /** A row's day or time on the right: [PageInk.STRONG] (the primary ink, semibold) when lit, else the grey. */
    fun rowDay(r: PageRow): PageInk = if (r.lit) PageInk.STRONG else PageInk.QUIET

    /** The first words "None" reads with as a sentence ("None to book", "None booked yet"); before a noun it's "No". */
    private val NONE_READS_WITH = setOf("to", "booked", "done", "on", "up", "kept", "promised", "for", "due", "needed", "yet", "weekly", "coming", "placed", "finished", "waiting", "overdue", "joined", "planned")

    /**
     * A tile with nothing to count that reads as one sentence (walk-through A16): "None to book", but "No favourites",
     * "No leave to come" (never "None favourites").
     */
    fun none(label: String): PageTile = PageTile(if (label.substringBefore(' ').lowercase() in NONE_READS_WITH) "None" else "No", label, false)

    /** True when [t] reads as one sentence: "None" only before a word it reads with. */
    fun readsWhole(t: PageTile): Boolean = t.number != "None" || t.label.substringBefore(' ').lowercase() in NONE_READS_WITH

    /**
     * A card of [rows]: the first [MAX_ROWS] shown, the count of all of them, and [more] (else See all once there are
     * more than fit).
     */
    fun card(key: String, title: String, rows: List<PageRow>, more: String? = null, empty: String? = null, count: Int = rows.size, tileCounts: Boolean = false): PageCard =
        PageCard(key, title, count, rows.take(MAX_ROWS), more ?: if (rows.size > MAX_ROWS) SEE_ALL else null, empty, tileCounts)

    /**
     * A card of settings rather than things (Leave's Allowance, Bins' Settings, Date night's Evening, Errands' Near me):
     * it counts nothing, so no count pill sits beside its one row (walk-through 2026-11-15, A22: "Allowance 1" on every
     * Leave shot).
     */
    fun settings(key: String, title: String, rows: List<PageRow>, more: String? = null): PageCard =
        card(key, title, rows, more = more, count = 0)

    /**
     * Words a page draws where they may wrap (the ⓘ's words, a card's empty line, a row's name, + Add's choices), with no
     * word, date or "·" left alone at a line's end (walk-through 2026-11-08, A14: "4 days ·", "Oct", "from AI" on the
     * cover screen): [LoneWordGlue.measured], a paragraph at a time (week 8, A15: Car's ⓘ left "cleared." alone at the end
     * of its second paragraph). Only for drawing; what is read out or compared keeps plain spaces.
     */
    fun shown(text: String): String = text.split(PARAGRAPH).joinToString(PARAGRAPH) { LoneWordGlue.measured(it) }

    /**
     * Found and fixing week 9, A5 (g08 4, g20 8): an ⓘ's words laid for the width they are drawn at, a paragraph at a time.
     * [shown] holds each small leading word to the next one, so Study's and Calendars' help broke early with a word's room
     * left on the line above ("… suggests / lessons for them"); laid by [LoneWordGlue.filled], a hold lets go when the
     * paragraph then lays differently on no more lines and its last line keeps two words. Durations and percentages stay
     * whole as in [shown]. [lineCount] measures one paragraph at that width. Reads as [shown] where no hold costs room.
     */
    fun laid(text: String, lineCount: (String) -> Int): String = text.split(PARAGRAPH).joinToString(PARAGRAPH) {
        LoneWordGlue.filled(LoneWordGlue.percentsHeld(DurationGlue.kept(it)), lineCount)
    }

    /** The blank line between an ⓘ's paragraphs. */
    const val PARAGRAPH = "\n\n"

    /** The longest last pair a tile's label holds together: the closed Fold's three tiles are about 12 letters wide. */
    const val TILE_PAIR_MAX = 11

    /**
     * A tile's label as drawn: a "·" stays with the word before it, so no line starts with one, and the last two words
     * go down together while they fit a tile's width ([TILE_PAIR_MAX]), so "to the / MOT" reads "to / the MOT". Longer
     * pairs stay free, as a held run wider than the tile would break inside a word.
     */
    fun tileLabel(label: String): String {
        val s = label.trimEnd().replace(" ·", "$NBSP·")
        val starts = s.indices.filter { i -> s[i] != ' ' && s[i] != NBSP && (i == 0 || s[i - 1] == ' ' || s[i - 1] == NBSP) }
        if (starts.size < 3) return s
        val tail = s.substring(starts[starts.size - 2])
        if (tail.length > TILE_PAIR_MAX || '·' in tail) return s
        return s.substring(0, starts[starts.size - 2]) + tail.replace(' ', NBSP)
    }

    private val NBSP = LifeTileRules.GLUE[0]

    /** "today", "tomorrow", "5 days", "3 wks", "2 mths": how far off [day] is, for a tile's number. */
    fun until(day: Long, today: Long): String {
        val d = day - today
        return when {
            d < 0 -> "overdue"
            d == 0L -> "today"
            d == 1L -> "tomorrow"
            d < 14 -> "$d days"
            d < 63 -> "${d / 7} wks"
            else -> "${d / 30} mths"
        }
    }
}

/** Ask → Life → Car in the page shape (slice 1 of "every page under Ask in one shape"). */
object CarPageRules {
    /** Week 8, A15 ([CarGold]): the parking timer's help, once a line under its field. */
    const val TIMER_HELP = "A parking timer reminds you 10 minutes before it ends; you can paste in the parking app's confirmation and Navilife reads when that is."
    /** Week 8, A15: what opened a car's Bluetooth sheet. */
    const val BLUETOOTH_HELP = "Pick each car's Bluetooth and, when it disconnects, Navilife saves where you parked, or asks to. When it connects again, the spot is cleared."
    /** All the page's help on the Fold: what it does, how parking works, and what stays on the phone. */
    const val INFO = "Navilife keeps your cars' dates, where you parked and fuel prices near you, and reminds you a month and a week before anything is due.\n\n$TIMER_HELP $BLUETOOTH_HELP\n\n${ParkingRules.PRIVACY}"
    const val MAC_INFO = "Navilife keeps your cars' dates and reminds you a month and a week before anything is due. Where you parked and fuel prices near you are on your phone.\n\n$TIMER_HELP The timer is on your phone too."
    const val ADD_TITLE = "Add to Car"
    const val DATES = "Dates"
    const val PARKED = "Parked"
    /** The Dates card's link: every car's dates in Lists → Renewals (the registration, the DVLA's dates, adding one). */
    const val ALL_DATES = "All dates"
    const val DATES_EMPTY = "No dates yet · + Add puts the MOT, tax, insurance and service here"
    /**
     * Found and fixing week 9, A12 (g21 13): an empty card says only what to tap, as Trips' do; the "Not parked" tile over
     * it already says there's none, and how parking works is behind the ⓘ.
     */
    const val PARKED_EMPTY = "Tap + Add and pick “Where I parked”."
    /** Slice 4: fuel prices near him and each car's Bluetooth, as cards whose rows open sheets. */
    const val FUEL = "Fuel near you"
    const val BLUETOOTH = "Car Bluetooth"
    /** The Fuel card's link (always there): its sheet holds Allow or Look again, every forecourt and each car's fuel. */
    const val FUEL_MORE = LifePageRules.SEE_ALL
    /** The Bluetooth card's link while Nearby devices isn't allowed. */
    const val BLUETOOTH_ALLOW = "Allow"
    const val BLUETOOTH_EMPTY = "Add a car's dates first · then pick its Bluetooth here"
    /** A date is lit (brass) this many days ahead. */
    const val SOON_DAYS = 7

    /**
     * Walk-through 2026-12-01 A16: Car with two cars had about nine gold things to tap (+ Add, All dates ›, Find my car ›,
     * See all ›, Allow ›, a gold Pick on a Bluetooth row, Stop timer, and in the Fuel sheet the whole notice line and
     * Change). Now the page's one gold action is + Add (on a blank page, [ADD_FIRST]); every card link, the timer's
     * Stop timer and Clear, and the Fuel sheet's Change are drawn in the page's ink, still one tap. The sheets' one gold
     * thing each, and what is amber, are [CarGold]'s (week 8, A15).
     */
    fun gold(action: String, blank: Boolean): Boolean = if (blank) action == ADD_FIRST else action == LifePageRules.ADD

    const val ADD_PARKED = "parked"
    const val ADD_TIMER = "timer"
    const val ADD_DATE = "date"
    val ADD_CHOICES = listOf(
        AddChoice(ADD_PARKED, "Where I parked", "Saves where you are now; type the bay after"),
        AddChoice(ADD_TIMER, "A parking timer", "2 hours, until 15:30, or a pasted confirmation"),
        AddChoice(ADD_DATE, "A date", "MOT, tax, insurance or service: opens the car's dates"),
    )

    /**
     * Walk-through 2026-11-22 A15: a blank Car page said it twice over ("No dates / added yet" over "No dates yet · + Add
     * puts the MOT…", "Not parked / right now" over "Not parked. When you leave the car…"), with See all on a Fuel card
     * holding nothing and a Bluetooth row for a car with no dates. Now this line is said once, in one raised card with
     * [ADD_FIRST] under it, and no tiles or cards follow until a date is added, the car is parked or a timer runs; fuel
     * prices already found near him keep their card. The ⓘ still says what the page does.
     *
     * Found and fixing, week 9, A8 (g21 5): the blank page had two adds, an outlined + Add (where I parked, a timer, a
     * date) beside the card's "Add the car's dates", where every other blank page has its card's one button. Now + Add
     * steps aside on a blank page as everywhere else ([LifePageRules.addShown]) and the card's button is [ADD_FIRST],
     * which opens the same Add to Car sheet with all three choices; the line names all three.
     *
     * Found and fixing week 9, A12 (g21 13): the line was three sentences; when the reminders come (a month and a week
     * before) is the ⓘ's ([INFO], [MAC_INFO]), so the card says only what goes here.
     */
    const val EMPTY_LINE = "No car dates yet. Add the MOT, tax, insurance and service once; where you parked and parking timers go here too."

    /** The Mac's blank line: where he parked stays on the phone, so only a parking timer is added beside the dates. */
    const val MAC_EMPTY_LINE = "No car dates yet. Add the MOT, tax, insurance and service once; a parking timer goes here too."

    /** The blank page's one button under [EMPTY_LINE]: it opens + Add's own sheet ([ADD_TITLE]) with its choices. */
    const val ADD_FIRST = ADD_TITLE

    /** Whether the header's + Add steps aside for the empty card's button: on a blank page, as on every Life page. */
    fun emptyCardAdds(blank: Boolean): Boolean = blank

    /**
     * Whether the page is blank: one car with no registration, no dates and nothing run out, not parked and no parking
     * timer (running or just ended), so only the one line and button show (with the Fuel card if it has prices).
     */
    fun blank(cars: CarsView, parked: List<ParkedRow>, timers: TimersView): Boolean =
        cars.cars.size <= 1 && cars.first.registration == null && dated(cars).isEmpty() && !cars.first.isLapsed &&
            parked.isEmpty() && timers.rows.isEmpty()

    /** The Mac's blank page: as [blank], where parking stays on the phone. */
    fun macBlank(cars: CarsView, timers: TimersView): Boolean = blank(cars, emptyList(), timers)

    /** One car's tracked date, with its car. */
    private data class Dated(val car: CarView, val row: CarRow, val day: Long)

    private fun dated(cars: CarsView): List<Dated> =
        cars.cars.flatMap { c -> c.rows.mapNotNull { r -> r.dueDay?.let { Dated(c, r, it) } } }.sortedBy { it.day }

    private fun dateTile(cars: CarsView, dates: List<Dated>, today: Long): PageTile {
        val many = cars.cars.size > 1
        val next = dates.firstOrNull { it.day >= today } ?: dates.firstOrNull()
        val lapsed = cars.cars.firstOrNull { it.isLapsed }
        return when {
            lapsed != null -> lapseTile(lapsed.lapses.first(), if (many) ParkingRules.heading(lapsed.title) else null)
            // Walk-through 2026-11-15, g7 7: with two cars the car is named in the words, never after a dot ("to the MOT · /
            // The Golf" ended a tile's line on the dot): "to the Golf's MOT".
            next != null -> PageTile(LifePageRules.until(next.day, today), "to ${if (many) "${owner(next.car.title)} " else "the "}${shortName(next.row)}", next.day - today <= SOON_DAYS)
            else -> PageTile("No dates", "added yet", false)
        }
    }

    private fun datesCard(cars: CarsView, dates: List<Dated>, today: Long): PageCard {
        val many = cars.cars.size > 1
        val rows = dates.map { d ->
            PageRow(
                "date:${d.car.carId}:${d.row.presetId}", d.row.title,
                if (many) "${ParkingRules.heading(d.car.title)} · ${d.row.note}" else d.row.note,
                CarCheckRules.dayLabel(d.day, today), d.day - today in 0..SOON_DAYS.toLong() || d.day < today,
            )
        }
        return LifePageRules.card(DATES, DATES, rows, more = ALL_DATES, empty = DATES_EMPTY)
    }

    private fun timerTile(timers: TimersView, many: Boolean): PageTile? =
        timers.rows.firstOrNull { !it.ended }?.let { running ->
            PageTile(running.endText, if (many) "${ParkingRules.heading(running.title)}, paid until" else "paid until", running.lit)
        }

    /**
     * The Mac's Car page: where he parked stays on the phone and fuel is looked up there, so the Mac's three numbers are
     * the next date, how many dates are on the radar and the parking timer; one Dates card; + Add offers a timer or a date.
     */
    fun macPage(cars: CarsView, timers: TimersView, today: Long): LifePageView {
        val dates = dated(cars)
        if (macBlank(cars, timers)) return LifePageView(ParkingRules.TITLE, MAC_INFO, emptyList(), emptyList(), ADD_TITLE, ADD_CHOICES.filter { it.key != ADD_PARKED })
        return LifePageView(
            ParkingRules.TITLE, MAC_INFO,
            listOf(
                dateTile(cars, dates, today),
                PageTile("${dates.size}", if (dates.size == 1) "date on the radar" else "dates on the radar", false),
                timerTile(timers, cars.cars.size > 1) ?: PageTile("No timer", "for parking", false),
            ),
            listOf(datesCard(cars, dates, today)),
            ADD_TITLE, ADD_CHOICES.filter { it.key != ADD_PARKED },
        )
    }

    /**
     * Slice 4: the Fuel card. Each fuel's forecourts, the blocks taken in turn so two cars' fuels both show in the five
     * (each block's cheapest first, lit); a row is "fuel:<code>:<index in its block>" and opens that forecourt's sheet.
     * See all opens its sheet even with nothing to list (each car's fuel is picked there); with nothing to list it says the view's line ("Allow location to …", "Looking up …", "No diesel prices within 8 km").
     */
    fun fuelCard(fuel: FuelView): PageCard {
        val many = fuel.blocks.size > 1
        val longest = fuel.blocks.maxOfOrNull { it.rows.size } ?: 0
        val rows = (0 until longest).flatMap { i ->
            fuel.blocks.mapNotNull { b ->
                b.rows.getOrNull(i)?.let { r ->
                    PageRow("fuel:${b.fuel.code}:$i", r.title, if (many) "${b.fuel.label} · ${r.line}" else r.line, r.price, r.cheapest)
                }
            }
        }
        val empty = if (fuel.state == FuelRules.OK) fuel.blocks.firstOrNull()?.summary ?: fuel.line else fuel.line
        return LifePageRules.card(FUEL, FUEL, rows, more = FUEL_MORE, empty = empty)
    }

    /** A Fuel card row's forecourt back from its key ("fuel:E10:0"), or null once the prices have moved on. */
    fun fuelRowOf(fuel: FuelView, key: String): Pair<FuelBlock, FuelPriceRow>? {
        val parts = key.split(':')
        if (parts.size != 3 || parts[0] != "fuel") return null
        val b = fuel.blocks.firstOrNull { it.fuel.code == parts[1] } ?: return null
        return parts[2].toIntOrNull()?.let { b.rows.getOrNull(it) }?.let { b to it }
    }

    /**
     * Slice 4: the Car Bluetooth card, one row a car ("bt:<carId>"): the linked device ("Bluetooth · MY VW 1234") or
     * "Not linked …", and on the right Change or Pick (never lit, A16). Without Nearby devices it asks for it.
     */
    fun bluetoothCard(cars: CarsView, links: Map<String, CarLink>, allowed: Boolean): PageCard {
        if (!allowed) return LifePageRules.card(BLUETOOTH, BLUETOOTH, emptyList(), more = BLUETOOTH_ALLOW, empty = CarBluetoothRules.NEEDS_PERMISSION)
        val rows = cars.cars.map { c ->
            val link = links[c.carId]
            PageRow(
                "bt:${c.carId}", ParkingRules.heading(c.title), CarBluetoothRules.rowLine(link),
                // A16: Pick is an action in the page's ink, not a second gold beside + Add.
                if (link != null) CarBluetoothRules.CHANGE else CarBluetoothRules.PICK, false,
            )
        }
        return LifePageRules.card(BLUETOOTH, BLUETOOTH, rows, empty = BLUETOOTH_EMPTY)
    }

    /**
     * Found and fixing week 4, A22: the Fuel tile with no cheapest price says what the Fuel card below actually shows,
     * never "prices below" over a card asking for location or saying prices are off.
     */
    fun fuelTileLabel(fuel: FuelView): String = when (fuel.state) {
        FuelRules.NO_LOCATION -> "needs location"
        FuelRules.OFF -> "prices off"
        FuelRules.LOOKING, FuelRules.LOADING -> "looking…"
        FuelRules.FAILED, FuelRules.OFFLINE -> "no prices now"
        FuelRules.IDLE -> "near you"
        else -> if (fuel.blocks.any { it.rows.isNotEmpty() }) "prices below" else "none near"
    }

    fun page(
        cars: CarsView, parked: List<ParkedRow>, timers: TimersView, fuel: FuelView, today: Long, nowMs: Long, cal: LocalCalendar,
        links: Map<String, CarLink> = emptyMap(), bluetoothAllowed: Boolean = true,
    ): LifePageView {
        if (blank(cars, parked, timers)) {
            val priced = fuelCard(fuel).takeIf { it.rows.isNotEmpty() }
            return LifePageView(ParkingRules.TITLE, INFO, emptyList(), listOfNotNull(priced), ADD_TITLE, ADD_CHOICES)
        }
        val many = cars.cars.size > 1
        val dates = dated(cars)
        val dateTile = dateTile(cars, dates, today)
        val cheapest = fuel.blocks.flatMap { b -> b.rows.filter { it.cheapest }.map { b to it } }.firstOrNull()
        val fuelTile = cheapest?.let { (b, r) -> PageTile(r.price, "cheapest ${b.fuel.short} near", false) }
            ?: PageTile("Fuel", fuelTileLabel(fuel), false)
        val parkTile = timerTile(timers, many) ?: when {
            parked.size > 1 -> PageTile("${parked.size} cars", "parked", false)
            parked.size == 1 -> parked.first().let { p ->
                val at = LocalClock.formatMinute(cal.minuteOfDay(p.spot.savedAtMs))
                PageTile(p.label ?: "Parked", "parked · $at", false)
            }
            else -> PageTile("Not parked", "right now", false)
        }
        val parkedRows = parked.map { p ->
            PageRow(
                "parked:${p.carId}", p.label ?: ParkingRules.heading(p.title),
                if (p.label != null && many) "${ParkingRules.heading(p.title)} · ${p.pageLine}" else p.pageLine,
                LocalClock.formatMinute(cal.minuteOfDay(p.spot.savedAtMs)), false,
            )
        }
        return LifePageView(
            ParkingRules.TITLE, INFO,
            listOf(dateTile, fuelTile, parkTile),
            listOf(
                datesCard(cars, dates, today),
                LifePageRules.card(PARKED, PARKED, parkedRows, more = if (parked.isNotEmpty()) ParkingRules.FIND else null, empty = PARKED_EMPTY),
                fuelCard(fuel),
                bluetoothCard(cars, links, bluetoothAllowed),
            ),
            ADD_TITLE, ADD_CHOICES,
        )
    }

    /** Something has run out: "Untaxed" / "tax it before you drive", or "Ran out" / "MOT · book one before you drive". */
    private fun lapseTile(lapse: String, car: String?): PageTile {
        val what = lapse.substringBefore(" ran out")
        return if (lapse.startsWith("Untaxed")) PageTile("Untaxed", "tax ${car?.let { owner(it).dropLast(2) } ?: "it"} before you drive", true)
        // A car's name starting the words is capitalised, as everywhere else ("The Golf's MOT", Car slice 22).
        else PageTile("Ran out", "${car?.let { ParkingRules.heading("${owner(it)} ${if (what == "MOT") what else what.lowercase()}") } ?: what} · ${lapse.substringAfter(" · ", "book it")}", true)
    }

    /**
     * A car named as the owner of a date ("the Golf's", "Car 2's"), for a tile's words with two cars (g7 7): "the" stays
     * lower case, as in "to the MOT".
     */
    fun owner(title: String): String {
        val t = title.trim()
        return (if (t.startsWith("The ")) "the " + t.drop(4) else t) + "'s"
    }

    /** "MOT", "tax", "insurance", "service" for the tile's "to the …". */
    private fun shortName(r: CarRow): String = when (r.presetId) {
        "mot" -> "MOT"
        else -> r.title.removePrefix("Car ").lowercase()
    }
}
