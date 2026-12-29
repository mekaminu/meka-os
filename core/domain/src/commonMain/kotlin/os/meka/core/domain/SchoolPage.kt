package os.meka.core.domain

/**
 * Ask → School in the page shape (every page under Ask in one shape, slice 14; approved 2026-11-11,
 * `docs/design/look/LifePage.dc.html`): the title with its ⓘ (what School keeps, where it shows, the week-ahead
 * question, nothing sent to the school), one gold + Add (A day off · A school date · Every week, each one typed line
 * read by [SchoolRules]; The school's INSET days, pasted dates or a letter read by [SchoolTerms]), three numbers (how
 * soon the next day off is, the questions waiting or the dates to come, the weekly things), then **Days off**, **Dates**,
 * **Every week** and **Holidays from the council** (five rows each, See all for the rest). A day off waiting on "who's
 * covering?" says so on its row in brass. A row opens its sheet: its day and who, the cover answer or reminder, where it
 * came from, the cover taps while one is waiting, To a day… for a date, and Remove; a council's row opens the council's
 * Fill in / Remove all with Undo. Built from the [SchoolView] both apps already have; nothing new is read or sent.
 * Non-AI, pure.
 */
object SchoolPageRules {
    const val TITLE = "School"
    const val INFO = "Navilife keeps the children's days off, school dates and weekly things like PE, says them on Today and the evening before, and asks who's covering a week before a day off that falls on an office day. Nothing is sent to the school."
    const val ADD_TITLE = "Add to School"
    const val GONE = "That isn't in School now"

    const val OFF = "off"
    const val DATES = "dates"
    const val WEEKLY = "weekly"
    const val COUNCIL = "council"

    const val ADD_OFF = "off"
    const val ADD_DATE = "date"
    const val ADD_WEEKLY = "weekly"
    const val ADD_INSET = "inset"

    /** + Add's choices; all but [ADD_INSET] go through the same one-line reader, which decides the kind. */
    val ADD_CHOICES = listOf(
        AddChoice(ADD_OFF, "A day off", "INSET 2 Nov, or Half term 26–30 Oct"),
        AddChoice(ADD_DATE, "A school date", "Alex's trip 20 Nov"),
        AddChoice(ADD_WEEKLY, "Every week", "Alex PE Tue"),
        AddChoice(ADD_INSET, "The school's INSET days", "Paste the dates, or the school's letter"),
    )

    /** The field's one-line example for a choice. */
    fun hint(choice: String): String = ADD_CHOICES.firstOrNull { it.key == choice }?.hint ?: ADD_CHOICES.first().hint

    /** What TalkBack and VoiceOver read for the field. */
    fun spokenHint(choice: String): String = when (choice) {
        ADD_INSET -> "The school's INSET days: paste the dates, or the school's letter"
        else -> "${ADD_CHOICES.firstOrNull { it.key == choice }?.label ?: ADD_CHOICES.first().label}, for example ${hint(choice)}"
    }

    /** Whether a choice's line goes to the INSET reader (pasted dates or a letter) rather than the one-line reader. */
    fun isInset(choice: String): Boolean = choice == ADD_INSET

    /** The answer lines that mean nothing was read (shown in the accent, the words kept in the field to fix). */
    fun isNotRead(line: String?): Boolean = line == SchoolRules.NOT_READ || line == SchoolTerms.INSET_NONE

    /**
     * Found and fixing, week 8, A12: with nothing entered the page read "No / No / None" over three cards that each said
     * "None coming up. Tap + Add and pick …". Now [EMPTY_LINE] says it once in one raised card with [ADD_FIRST] under it;
     * only the council's holidays follow, and only while there are some to fill in.
     */
    const val EMPTY_LINE = SchoolRules.EMPTY_LINE

    /** The blank page's one button under [EMPTY_LINE]; it opens + Add on A day off. */
    const val ADD_FIRST = "Add a day off"

    /** Whether the page is blank: no day off, school date or weekly thing. */
    fun blank(view: SchoolView): Boolean = view.off.isEmpty() && view.dates.isEmpty() && view.weekly.isEmpty()

    const val OFF_EMPTY = "None coming up. Tap + Add and pick “A day off”."
    const val DATES_EMPTY = "None coming up. Tap + Add and pick “A school date”."
    const val WEEKLY_EMPTY = "Nothing weekly. Tap + Add and pick “Every week”."
    const val COUNCIL_EMPTY = "Type the holidays: tap + Add and pick “A day off”."
    /** A day off's row while Needs you asks who's covering it. */
    const val COVER_ASK = "Who's covering?"
    /** A council's row on the right while its holidays aren't in, and once they are. */
    const val FILL_IN = "Fill in"
    const val FILLED = "In"
    /** A day off and a date are lit (brass) this many days ahead. */
    const val SOON_DAYS = 7
    /** A card row's grey line fits one line on the cover screen; the whole line is in the row's sheet. */
    const val SHORT_LINE = 34

    fun itemKey(id: String): String = "item:$id"
    fun councilKey(id: String): String = "council:$id"
    fun isCouncil(key: String): Boolean = key.startsWith("council:")

    /** [line] when it fits [SHORT_LINE], else its first part ("Mon 26 – Fri 30 Oct"), else its first words with "…". */
    fun shortLine(line: String): String {
        if (line.length <= SHORT_LINE) return PhraseGlue.kept(line)
        val head = line.substringBefore(" · ")
        if (head.length <= SHORT_LINE) return PhraseGlue.kept(head)
        val cut = head.take(SHORT_LINE - 1).let { it.substringBeforeLast(' ', it) }.trimEnd(',', ';', ' ', '.')
        return PhraseGlue.kept(cut) + "…"
    }

    private fun dayRow(r: SchoolRow, today: Long, cover: SchoolCover?): PageRow {
        val day = r.startDay
        val soon = day != null && day - today in 0..SOON_DAYS.toLong()
        return PageRow(
            itemKey(r.id), r.title, if (cover != null) askLine(r, cover) else shortLine(r.line),
            day?.let { LifePageRules.until(it, today) } ?: "", soon || cover != null,
        )
    }

    /**
     * Walk-through 2026-12-06, A9: a day off whose other work days need no cover says which day is left and why, so
     * "2 office days to cover" beside a five-day half term adds up: "Cover Mon 26 · leave booked 27–30" (or "Mon 26 needs
     * cover" when the reason doesn't fit the line; never "Mon 26 only", which read as a one-day half term); null when every work day in it still needs cover.
     */
    fun partLine(cover: SchoolCover): String? {
        val reason = cover.freeReason ?: return null
        if (cover.days.isEmpty() || cover.freeDays.isEmpty()) return null
        val office = officeWords(cover.days) ?: return null
        val free = dayNumbers(cover.freeDays)
        // Walk-through 2026-12-13, A6: "Mon 26 only · …" read as a one-day half term; the line leads with what's asked.
        return free?.let { "Cover $office · $reason $it" }?.takeIf { it.length <= SHORT_LINE }
            ?: "$office ${if (cover.days.size == 1) "needs" else "need"} cover".takeIf { it.length <= SHORT_LINE }
    }

    /** The row's sheet: "Leave booked Tue 27 – Fri 30 Oct, so only Mon 26 Oct needs cover."; null as [partLine]. */
    fun freeLine(cover: SchoolCover): String? {
        val reason = cover.freeReason ?: return null
        if (cover.days.isEmpty() || cover.freeDays.isEmpty()) return null
        val free = if (consecutive(cover.freeDays)) CalendarAgenda.spanLabel(cover.freeDays.first(), cover.freeDays.last())
        else cover.freeDays.joinToString(", ") { CivilDate.shortLabel(it) }
        val office = if (cover.days.size == 1) "only ${CivilDate.shortLabel(cover.days.single())} needs cover"
        else "only ${cover.days.size} days need cover"
        return "${reason.replaceFirstChar { it.uppercase() }} $free, so $office."
    }

    /** "Mon 26" for one day, "Mon, Wed" for two or three, "4 days" beyond. */
    private fun officeWords(days: List<Long>): String? = when {
        days.size == 1 -> "${LocalClock.DAY_SHORT[CivilDate.isoDayOfWeek(days[0]) - 1]} ${CivilDate.fromEpochDay(days[0]).day}"
        days.size <= 3 -> days.joinToString(", ") { LocalClock.DAY_SHORT[CivilDate.isoDayOfWeek(it) - 1] }
        else -> "${days.size} days"
    }

    private fun consecutive(days: List<Long>): Boolean = days.zipWithNext().all { (a, b) -> b == a + 1 }

    /** "27–30" (or "27") for days in a row in one month; "27, 29" in one month; null across months. */
    private fun dayNumbers(days: List<Long>): String? {
        val dates = days.map { CivilDate.fromEpochDay(it) }
        if (dates.any { it.month != dates[0].month || it.year != dates[0].year }) return null
        return when {
            dates.size == 1 -> "${dates[0].day}"
            consecutive(days) -> "${dates.first().day}–${dates.last().day}"
            else -> dates.joinToString(", ") { "${it.day}" }
        }
    }

    /**
     * A day off waiting on its cover question keeps its dates beside the question ("26–30 Oct · Who's covering?"), so
     * the "5 days" on its right reads as how far away it is, never how long it lasts (walk-through 2026-11-15, A10).
     */
    fun askLine(r: SchoolRow, cover: SchoolCover? = null): String {
        cover?.let(::partLine)?.let { return it }
        val first = r.startDay ?: return COVER_ASK
        val last = r.endDay ?: first
        val span = if (last <= first) CivilDate.shortLabel(first) else {
            val a = CivilDate.fromEpochDay(first)
            val b = CivilDate.fromEpochDay(last)
            if (a.month == b.month && a.year == b.year) "${a.day}–${b.day} ${Recurrence.MONTH_SHORT[b.month - 1]}"
            else "${a.day} ${Recurrence.MONTH_SHORT[a.month - 1]}–${b.day} ${Recurrence.MONTH_SHORT[b.month - 1]}"
        }
        return "$span · $COVER_ASK".takeIf { it.length <= SHORT_LINE } ?: COVER_ASK
    }

    private fun weeklyRow(r: SchoolRow): PageRow = PageRow(itemKey(r.id), r.title, shortLine(r.line), "", false)

    private fun councilRows(card: SchoolTermCard?): List<PageRow> {
        card ?: return emptyList()
        card.filled?.let { f -> return listOf(PageRow(councilKey(f.id), f.name, shortLine(f.line), FILLED, card.refresh != null)) }
        return card.choices.map { c -> PageRow(councilKey(c.id), c.name, shortLine(c.line), FILL_IN, true) }
    }

    /** Every row of the card [cardKey] (See all), not only the first five. */
    fun allRows(view: SchoolView, cardKey: String, today: Long): List<PageRow> {
        val asking = view.covers.associateBy { it.id }
        return when (cardKey) {
            OFF -> view.off.map { dayRow(it, today, asking[it.id]) }
            DATES -> view.dates.map { dayRow(it, today, null) }
            WEEKLY -> view.weekly.map(::weeklyRow)
            COUNCIL -> councilRows(view.terms)
            else -> emptyList()
        }
    }

    /** The card's title for See all's sheet. */
    fun cardTitle(cardKey: String): String = when (cardKey) {
        OFF -> "Days off"
        DATES -> "Dates"
        WEEKLY -> "Every week"
        COUNCIL -> SchoolTerms.CARD_TITLE
        else -> TITLE
    }

    private fun offTile(view: SchoolView, today: Long): PageTile {
        val day = view.nextOffDay ?: return LifePageRules.none("days off coming up")
        val title = view.nextOffTitle ?: "day off"
        return PageTile(LifePageRules.until(day, today), "to ${lowerFirst(title)}", day - today <= SOON_DAYS)
    }

    /** "Half term" → "half term"; "INSET day" stays as it is. */
    private fun lowerFirst(s: String): String = if (s.length > 1 && s[1].isUpperCase()) s else s.replaceFirstChar { it.lowercase() }

    private fun middleTile(view: SchoolView, today: Long): PageTile {
        // The office days still to cover over the next two weeks across every day off not answered yet (a 5-day half
        // term over five office days is 5, never "1 day off"; home days, trips and booked leave don't need covering, so
        // it agrees with Annual leave: walk-through 2026-11-22, A7). Lit while a day off is asking who's covering.
        val n = view.toCover
        if (n > 0) return PageTile("$n", if (n == 1) "office day to cover" else "office days to cover", view.covers.isNotEmpty())
        val d = view.dates.size
        if (d == 0) return LifePageRules.none("school dates ahead")
        val soon = view.dates.any { r -> r.startDay?.let { it - today in 0..SOON_DAYS.toLong() } == true }
        return PageTile("$d", if (d == 1) "school date ahead" else "school dates ahead", soon)
    }

    private fun weeklyTile(view: SchoolView): PageTile {
        val n = view.weekly.size
        return if (n == 0) PageTile("None", "weekly yet", false) else PageTile("$n", "every week", false)
    }

    /**
     * The page; a blank one has no tiles and keeps only a council card with something to fill in. Found and fixing week
     * 10, A10 (g21 7): "None · weekly yet" sat over an empty Every week card, "No · school dates ahead" over an empty
     * Dates card; a card whose tile already says there's none is left out, so it's said once and + Add is the way in.
     */
    fun page(view: SchoolView, today: Long): LifePageView {
        if (blank(view)) {
            val council = councilRows(view.terms)
            val cards = if (council.isEmpty()) emptyList() else listOf(LifePageRules.card(COUNCIL, cardTitle(COUNCIL), council))
            return LifePageView(TITLE, INFO, emptyList(), cards, ADD_TITLE, ADD_CHOICES)
        }
        val cards = buildList {
            val off = allRows(view, OFF, today)
            if (off.isNotEmpty() || view.nextOffDay != null) add(LifePageRules.card(OFF, cardTitle(OFF), off, empty = OFF_EMPTY))
            val dates = allRows(view, DATES, today)
            if (dates.isNotEmpty() || view.toCover > 0) add(LifePageRules.card(DATES, cardTitle(DATES), dates, empty = DATES_EMPTY))
            val weekly = allRows(view, WEEKLY, today)
            if (weekly.isNotEmpty()) add(LifePageRules.card(WEEKLY, cardTitle(WEEKLY), weekly, empty = WEEKLY_EMPTY))
            view.terms?.let { add(LifePageRules.card(COUNCIL, cardTitle(COUNCIL), councilRows(it), empty = COUNCIL_EMPTY)) }
        }
        return LifePageView(TITLE, INFO, listOf(offTile(view, today), middleTile(view, today), weeklyTile(view)), cards, ADD_TITLE, ADD_CHOICES)
    }

    /** The row behind a key ("item:…"), as it is now; null once it has been removed (or for a council's key). */
    fun row(view: SchoolView, key: String): SchoolRow? =
        key.takeIf { it.startsWith("item:") }?.removePrefix("item:")?.let { id ->
            (view.off + view.dates + view.weekly).firstOrNull { it.id == id }
        }

    /** The week-ahead question for a day off's row while one is waiting, else null. */
    fun cover(view: SchoolView, key: String): SchoolCover? =
        key.takeIf { it.startsWith("item:") }?.removePrefix("item:")?.let { id -> view.covers.firstOrNull { it.id == id } }

    /** "Day off", "School date", "Every week": the part a row's sheet names. */
    fun partLabel(view: SchoolView, row: SchoolRow): String = when {
        view.off.any { it.id == row.id } -> "Day off"
        view.dates.any { it.id == row.id } -> "School date"
        else -> "Every week"
    }
}

/*
 * Found and fixing, week 9, A15 (walk-through 2026-12-20, g19 7, "gold inconsistent"): a school date's sheet drew its
 * note and the cover question in gold beside the filled gold "I'll work from home", and the council card drew a gold
 * Fill in on every council (plus a gold new-dates line, its action and Undo). Each sheet now keeps one gold: a day off's
 * sheet its filled I'll work from home; the council card the first council's Fill in while none is in, else its one
 * action (Add them, or the council's page). The rest is the strong ink, and a line nothing could be read from the
 * calendar's amber (as Kids, Study and Trip lists). Shared by the Fold and the Mac.
 */
object SchoolPageGold {
    /** A row's note ("Reminder set for Sun", "Packed lunch"): the strong ink. */
    const val NOTE_IS_GOLD = false
    /** The cover question ("Who's covering Mon 2 Nov?"): the strong ink; its answers below carry the gold. */
    const val QUESTION_IS_GOLD = false
    /** "I'll work from home", filled: the sheet's one gold. Covered stays raised in the strong ink. */
    const val HOME_IS_GOLD = true
    /** Undo after a cover answer, a council's Fill in or Remove all, or Add them. */
    const val UNDO_IS_GOLD = false
    /** The council card's new-dates line ("3 new dates from …"): the strong ink; its action is the gold. */
    const val REFRESH_LINE_IS_GOLD = false
    /** "School's website ›" under The school's INSET days: the strong ink, beside the field's own gold. */
    const val WEBSITE_IS_GOLD = false
    /** A line nothing could be read from: amber, never gold. */
    const val NOT_READ_IS_GOLD = false

    /** Whether the council at [index] of [card]'s choices draws its Fill in gold: only the first, and only while none is in. */
    fun fillInGold(card: SchoolTermCard, index: Int): Boolean = card.filled == null && index == 0 && card.refresh?.action == null

    /** Whether the new-dates action (Add them, or the council's page) is gold: whenever it shows, it is the card's one gold. */
    fun refreshActionGold(card: SchoolTermCard): Boolean = card.refresh?.action != null

    /** How many gold things the council card draws: at most one. */
    fun councilGold(card: SchoolTermCard): Int =
        card.choices.indices.count { fillInGold(card, it) } + (if (refreshActionGold(card)) 1 else 0) + (if (UNDO_IS_GOLD) 1 else 0)

    /*
     * Found and fixing, week 10, A9 (walk-through 2026-12-27, g21 5): a school date's sheet drew the bare "To a day…" in
     * gold and ended on a gold Close (the Mac's Done a filled default button) over the page's dimmed gold + Add. The sheet's
     * Close is the strong ink, as every page's; To a day… is the sheet's one gold only while no cover question is asked
     * (then I'll work from home is), and its Undo the strong ink as every School Undo.
     */

    /** Close (Done on the Mac) on a row's sheet: the strong ink, as every page's Close. */
    const val SHEET_CLOSE_IS_GOLD = false

    /** Whether a school date's To a day… is gold: only when the sheet asks no cover question, so it is the one action. */
    fun toDayGold(asksCover: Boolean): Boolean = !asksCover

    /** How many gold things a row's sheet draws: at most one (I'll work from home, else To a day… on a dated row). */
    fun rowSheetGold(asksCover: Boolean, dated: Boolean): Int =
        (if (asksCover && HOME_IS_GOLD) 1 else 0) + (if (dated && toDayGold(asksCover)) 1 else 0) +
            goldBesideHome() + (if (SHEET_CLOSE_IS_GOLD) 1 else 0)

    /** How many gold things a day off's sheet draws besides [HOME_IS_GOLD]. */
    fun goldBesideHome(): Int = listOf(NOTE_IS_GOLD, QUESTION_IS_GOLD, UNDO_IS_GOLD, NOT_READ_IS_GOLD).count { it }
}
