package os.meka.core.domain

/**
 * Ask → Life → Bins in the page shape (every page under Ask in one shape, slice 5; approved 2026-11-11,
 * `docs/design/look/LifePage.dc.html`): the title with its ⓘ (what the page does, the evening-before reminder and that
 * nothing is sent), one gold + Add (A bin · A one-off, each a field in the sheet; The council's dates, which opens the
 * file picker), three numbers (the next collection, the bins on his list, the one-offs to come), then **Your bins**
 * (soonest collection first, the day on the right, brass for tonight's), **One-offs** (Christmas weeks and the like)
 * and **Reminder and dates** (when the evening reminder comes, and whether the council's calendar is in use). A row
 * opens its sheet: a bin's pattern, next collection and Remove; a one-off's Remove; the reminder's times; the council's
 * Use the council's dates / Use my own days. Built from the [BinsView] both apps already have; nothing new is read or
 * sent. Non-AI, pure.
 */
object BinsPageRules {
    const val TITLE = "Bins"
    /** What the page does, and how a bin's day is changed (week 8, A15: once a sentence in a bin's sheet). */
    const val INFO = "Each bin typed once with its day. Navilife reminds you the evening before, a day later after a bank holiday, and Today says it from 16:00. To change a bin's day, add it again with the same name."
    /** Once a sentence in a one-off's sheet. */
    const val INFO_ONE_OFF = "Remove a one-off and the collection goes back to its usual day."
    const val INFO_PRIVACY = "Everything stays on your devices; nothing is sent."

    /**
     * All the page's help (week 8, A15: none open in a sheet, [BinsGold]): what it does, Christmas weeks with his own
     * collection as the example and the council's calendar ([BinsView.helpLine]), and what is sent.
     */
    fun info(view: BinsView): String = "$INFO\n\n${view.helpLine} $INFO_ONE_OFF\n\n$INFO_PRIVACY"

    const val ADD_TITLE = "Add to Bins"
    const val YOURS = "Your bins"
    const val ONE_OFFS = "One-offs"
    const val SETTINGS = "Reminder and dates"
    /*
     * Found and fixing week 9, A12 (g21 13): an empty card says only what to tap, as Trips' do. The tiles over them say
     * "0 bins on your list" and "None / one-offs to come", the choice's own hint gives the example, and Christmas weeks
     * are the ⓘ's ([info]).
     */
    const val YOURS_EMPTY = "Tap + Add and pick “A bin”."
    const val ONE_OFFS_EMPTY = "Tap + Add and pick “A one-off”."
    const val REMINDER = "Reminder"
    const val COUNCIL = "Council's dates"
    /**
     * Found and fixing week 5, A12: the row's line fits its two lines on the closed Fold ("…pick “The council's da" was
     * cut on every cover shot) and names what the row's own sheet offers, Use the council's dates, not another route.
     */
    const val OWN_DAYS = "Your own days. Tap here to use the council's dates."
    /** The council sheet's one line while his own days are in use (with the council's, [BinsView.councilLine]). */
    const val OWN_IN_USE = "Your bins go by the days you typed."
    const val USE_COUNCIL = "Use the council's dates"
    const val NEWER_CALENDAR = "Pick a newer calendar"
    const val USE_OWN = "Use my own days"

    fun councilStatus(view: BinsView): String = view.councilLine ?: OWN_IN_USE

    fun councilAction(view: BinsView): String = if (view.councilLine == null) USE_COUNCIL else NEWER_CALENDAR

    /**
     * Walk-through 2026-11-22 A15: a blank page said it four ways (the summary "Nothing entered yet. Type each bin…",
     * the "Nothing / to put out yet" and "0 bins on your list" tiles, a "None" tile, Your bins' and One-offs' lines
     * naming "+ Add", and the Reminder and dates card for bins that don't exist). Now this line is said once, in one
     * raised card with [ADD_FIRST] under it, and no tiles or cards follow until a bin is added. The ⓘ still says how the
     * reminder works, and + Add still offers the council's dates.
     */
    const val EMPTY_LINE = BinRules.EMPTY_LINE

    /** The blank page's one button under [EMPTY_LINE]; it opens + Add on A bin. */
    const val ADD_FIRST = "Add a bin"

    /** Whether the page is blank: no bins, no one-offs and no council calendar, so only the one line and button show. */
    fun blank(view: BinsView): Boolean = view.rows.isEmpty() && view.oneOffs.isEmpty() && view.councilLine == null

    /** The line under the header: [EMPTY_LINE] on a blank page, else the view's summary. */
    fun summary(view: BinsView): String = if (blank(view)) EMPTY_LINE else view.summary

    /** Whether the three numbers show: not on a blank page. */
    fun showsTiles(view: BinsView): Boolean = !blank(view)

    /**
     * Week 7 A15: "Next: Garden waste · Fri 23 Oct" said the first tile again word for word, so no line sits under the
     * header while the three numbers show ([LifePageRules.headerLine]); what an add did still says itself there.
     */
    fun headerLine(view: BinsView): String? = LifePageRules.headerLine(summary(view), showsTiles(view), blank(view))

    const val ADD_BIN = "bin"
    const val ADD_ONE_OFF = "one-off"
    /** No field: the app opens its file picker for the council's bin calendar. */
    const val ADD_COUNCIL = "council"
    val ADD_CHOICES = listOf(
        AddChoice(ADD_BIN, "A bin", "e.g. Food caddy every Tuesday, or Black bin Tue fortnightly from 13 Oct"),
        AddChoice(ADD_ONE_OFF, "A one-off", "e.g. Black bin Sat 2 Jan instead of 29 Dec, or No black bin 29 Dec"),
        AddChoice(ADD_COUNCIL, "The council's dates", "Pick the bin calendar (.ics) you downloaded from your council's bin-day page"),
    )

    /**
     * Walk-through 2026-12-20 A6 (g21 16): + Add's choices with "A one-off" giving his own Christmas collection
     * ([BinsView.example]), the same one the ⓘ gives, instead of a black bin on a day it isn't collected.
     */
    fun addChoices(view: BinsView): List<AddChoice> {
        val ex = view.example ?: return ADD_CHOICES
        return ADD_CHOICES.map { if (it.key == ADD_ONE_OFF) it.copy(hint = "e.g. ${ex.move}, or ${ex.skip}") else it }
    }

    /** Whether a choice takes a typed line (the council's dates open the file picker instead). */
    fun takesText(choice: String): Boolean = choice != ADD_COUNCIL

    /** The field's hint for each choice; a one-off's skips his own Christmas collection when there is one (A6, g21 16). */
    fun hint(choice: String, view: BinsView): String =
        if (choice == ADD_ONE_OFF) view.example?.skip ?: "No black bin 29 Dec" else BinRules.ADD_HINT

    const val KEY_REMIND = "set:remind"
    const val KEY_COUNCIL = "set:council"
    fun binKey(id: String): String = "bin:$id"
    fun moveKey(id: String): String = "move:$id"
    fun binId(key: String): String? = key.takeIf { it.startsWith("bin:") }?.removePrefix("bin:")
    fun moveId(key: String): String? = key.takeIf { it.startsWith("move:") }?.removePrefix("move:")

    /** "Today", "Tomorrow", "Thu", "2 Dec": a collection's day on a tile or a row's right. */
    fun dayWord(day: Long, today: Long): String = PeoplePageRules.dayWord(day, today)

    /**
     * Found and fixing week 4, A22: the right column of Your bins never mixes days and dates ("Fri", "Tue", then
     * "3 Nov"): Today and Tomorrow stay words, every later collection reads "Tue 27 Oct", so this week's Tuesday and
     * next week's can be told apart at a glance.
     */
    fun rowWhen(day: Long, today: Long): String = when (day - today) {
        0L, 1L -> dayWord(day, today)
        else -> LocalClock.DAY_SHORT[CivilDate.isoDayOfWeek(day) - 1] + " " +
            CivilDate.fromEpochDay(day).let { "${it.day} ${Recurrence.MONTH_SHORT[it.month - 1]}" }
    }

    /** Brass: the collection is today or tomorrow (out tonight). */
    private fun soon(day: Long?, today: Long): Boolean = day != null && day - today in 0..1

    /**
     * Found and fixing week 10, A10 (g25 6): the "No / one-offs to come" tile sat over a One-offs card holding only
     * "Tap + Add and pick “A one-off”". A card whose tile already says there's none is left out, so it's said once and
     * + Add (A bin · A one-off) is the way in, as Trips' Booked and School's Every week. The same for Your bins under
     * "0 / bins on your list" (one-offs or the council's calendar with no bin typed). Reminder and dates always stays.
     */
    fun cardLeftOut(view: BinsView, card: String): Boolean = when (card) {
        YOURS -> view.rows.isEmpty()
        ONE_OFFS -> view.oneOffs.isEmpty()
        else -> false
    }

    fun page(view: BinsView, today: Long): LifePageView {
        if (blank(view)) return LifePageView(TITLE, info(view), emptyList(), emptyList(), ADD_TITLE, addChoices(view))
        val dated = view.rows.filter { it.nextDay != null }
        val firstDay = dated.minOfOrNull { it.nextDay!! }
        val nextTile = if (firstDay != null) {
            val going = dated.filter { it.nextDay == firstDay }.mapIndexed { i, r -> if (i == 0) r.name else r.name.replaceFirstChar { it.lowercase() } }
            val names = if (going.size <= 1) going.joinToString() else going.dropLast(1).joinToString(", ") + " and " + going.last()
            // Walk-through 2026-11-22 A22: the tile names the day as the rows and the subtitle do ("Fri 23 Oct", never a
            // lone "Fri" over "Fri 23 Oct"); Today and Tomorrow stay words everywhere.
            PageTile(rowWhen(firstDay, today), names, soon(firstDay, today))
        } else if (view.rows.isEmpty()) PageTile("Nothing", "to put out yet", false)
        else PageTile("No dates", "in the next six weeks", false)
        val n = view.rows.size
        val countTile = if (n > 0) PageTile("$n", if (n == 1) "bin on your list" else "bins on your list", false)
        else PageTile("0", "bins on your list", false)
        val m = view.oneOffs.size
        val oneOffTile = if (m > 0) PageTile("$m", if (m == 1) "one-off to come" else "one-offs to come", false)
        else LifePageRules.none("one-offs to come")

        val yours = view.rows.sortedWith(compareBy<BinRow> { it.nextDay ?: Long.MAX_VALUE }.thenBy { it.name.lowercase() }).map { r ->
            val line = r.line + (r.shiftNote?.let { " · $it" } ?: "")
            PageRow(binKey(r.id), r.name, line, r.nextDay?.let { rowWhen(it, today) } ?: "", soon(r.nextDay, today))
        }
        val oneOffs = view.oneOffs.map { r -> PageRow(moveKey(r.id), r.name, r.line, "", false) }
        val settings = listOf(
            PageRow(KEY_REMIND, REMINDER, remindRowDrawn(), LocalClock.formatMinute(view.remindMinute), false),
            PageRow(KEY_COUNCIL, COUNCIL, view.councilLine ?: OWN_DAYS, if (view.councilLine != null) "In use" else "", false),
        )
        return LifePageView(
            TITLE, info(view),
            listOf(nextTile, countTile, oneOffTile),
            buildList {
                // Week 9, A9 (g21 14): "3 / bins on your list" and "2 / one-offs to come" count these cards; no pill again.
                if (!cardLeftOut(view, YOURS)) add(LifePageRules.card(YOURS, YOURS, yours, empty = YOURS_EMPTY, tileCounts = true))
                if (!cardLeftOut(view, ONE_OFFS)) add(LifePageRules.card(ONE_OFFS, ONE_OFFS, oneOffs, empty = ONE_OFFS_EMPTY, tileCounts = true))
                add(LifePageRules.settings(SETTINGS, SETTINGS, settings))
            },
            ADD_TITLE, addChoices(view),
        )
    }

    /**
     * The Reminder row's grey line (walk-through 2026-11-15, g7 7: the sheet's "Reminder the evening before at 19:00 · Today
     * says it from 16:00" was cut to "… at 19:00 · …" under the row's own name and time): the time is on the right and
     * the name says Reminder, so the line says only when. Walk-through 2026-11-22 g6 9 (A22): "The evening before · Today
     * says it from 16:00" beside "19:00" read as two reminder times, and "16:00" wrapped alone on the cover; the row now
     * says the time on its right is the heads-up's, and Today's 16:00 stays in the info and the sheet.
     */
    fun remindRowLine(): String = REMIND_ROW_LINE

    const val REMIND_ROW_LINE = "A heads-up at this time the evening before"

    /**
     * [REMIND_ROW_LINE] as the row draws it (found and fixing week 10, A7, g25 8): the cover read "A heads-up at this time
     * the evening / before", its last word alone with room to spare. "the evening before" is held as one phrase, so where
     * the line wraps it reads "A heads-up at this time / the evening before". Read out or compared, it is [remindRowLine].
     */
    fun remindRowDrawn(): String = REMIND_ROW_LINE.replace(HELD_TAIL, HELD_TAIL.replace(' ', LifeTileRules.GLUE[0]))

    private const val HELD_TAIL = "the evening before"

    /** The bin behind a row's key, or null when it's gone (removed while the sheet was opening). */
    fun bin(view: BinsView, key: String): BinRow? = binId(key)?.let { id -> view.rows.firstOrNull { it.id == id } }

    /** The one-off behind a row's key, or null when it's gone. */
    fun oneOff(view: BinsView, key: String): BinRow? = moveId(key)?.let { id -> view.oneOffs.firstOrNull { it.id == id } }
}
