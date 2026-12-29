package os.meka.core.domain

/**
 * Ask → Annual leave in the page shape (every page under Ask in one shape, slice 9; approved 2026-11-11,
 * `docs/design/look/LifePage.dc.html`): the title with its ⓘ (what the page does, that only work days count, that
 * booked leave is a day off on both apps and nothing is sent), one gold + Add (A stretch of leave, a field in the sheet:
 * "Spain 18 Dec – 4 Jan"), three numbers (days left, or how many over; the next leave; school holidays still to book),
 * then **Booked** (soonest first, how far off on the right, brass while on leave or within a week), **School holidays**
 * (while any are coming: booked, part booked or to book on the right, brass for the nudge), **Taken this leave year**
 * (while any) and **Allowance** (one row). A stretch's row opens its sheet with Remove; a holiday's its note and the gold
 * Book n days; Allowance's the two steppers. Built from the [LeaveView] both apps already have; nothing new is read or
 * sent. Non-AI, pure.
 */
object LeavePageRules {
    const val TITLE = LeaveRules.TITLE
    /** All the page's help (week 8, A15: none at its foot, [LeaveGold]). */
    const val INFO = "Your leave allowance and each stretch you book against it; only work days count, and a day booked twice counts once. Booked leave is a day off on both apps: no work band, no commute, and “Annual leave · no work” in the brief. Nothing is sent anywhere."
    const val ADD_TITLE = "Add to Annual leave"
    const val BOOKED = "Booked"
    /** Walk-through 2026-11-15 A10: stretches whose days count against the next leave year, kept out of Booked. */
    const val NEXT_YEAR = "Next leave year"
    const val HOLIDAYS = "School holidays"
    const val TAKEN = "Taken this leave year"
    const val ALLOWANCE = "Allowance"
    const val BOOKED_EMPTY = "Nothing booked yet · + Add a stretch of leave"
    /** Booked's empty line while only next leave year's stretches are booked. */
    const val BOOKED_EMPTY_THIS_YEAR = "Nothing else to come this leave year"
    const val GONE = "That isn't on your leave now"

    /**
     * Found and fixing, week 8, A12: with nothing booked the page said so twice (the header's line and Booked's), offered
     * two adds and read "No / leave to come", "No / holidays to book". Now [EMPTY_LINE] says it once in one raised card
     * with [ADD_FIRST] under it, and only Allowance follows (it can be set before any leave is booked).
     */
    const val EMPTY_LINE = LeaveRules.EMPTY_LINE

    /** The blank page's one button under [EMPTY_LINE]; it opens + Add on A stretch of leave. */
    const val ADD_FIRST = "Add a stretch of leave"

    /** Whether the page is blank: no stretch to come or taken, and no school holiday to book work days for. */
    fun blank(view: LeaveView): Boolean = view.booked.isEmpty() && view.taken.isEmpty() && view.holidays.isEmpty()

    /**
     * The line under the header, or null when the page's cards already say it (nothing booked, beside school holidays).
     * Found and fixing week 9, A9 (g22 2): it read "17 of 25 days booked · 8 days left" right over the "8 / days left"
     * tile (and "· 2 over your 15" over the "2 over / your 15" one), so it now says only what the tiles don't: how many
     * days are booked, "17 of 25 days booked", or "17 days booked" once over.
     *
     * Found and fixing week 10, A11 (g26 4): "13 of 25 days booked" over a second line "Leave year Jan – Dec 2026 ·
     * 13 to come" still said the tiles again (25 − 13 is the "12 / days left" tile, the allowance is Allowance's row,
     * the days to come and taken are Booked's and Taken's rows). The page now has one line under the title, the one
     * thing nothing below it says: which leave year the numbers are for, "Leave year Jan – Dec 2026"
     * ([YEAR_LINE_DRAWN] is false: the view's year line isn't drawn as well).
     */
    fun headerLine(view: LeaveView): String? {
        if (blank(view) || view.summary == EMPTY_LINE || view.summary.isBlank()) return null
        return view.yearLine.substringBefore(" · ").ifBlank { null }
    }

    /** Week 10 A11 (g26 4): neither app draws [LeaveView.yearLine] under [headerLine]; the header is the year alone. */
    const val YEAR_LINE_DRAWN = false
    const val DAYS_A_YEAR = "Days a year"
    const val YEAR_STARTS = "Leave year starts"

    const val ADD_LEAVE = "leave"
    val ADD_CHOICES = listOf(
        AddChoice(ADD_LEAVE, "A stretch of leave", "A day or a stretch, e.g. 27–30 Oct"),
    )

    /**
     * Found and fixing week 9, A8 (g22 1): after a refusal + Add's sheet showed the field, the amber line and Close, with
     * nothing to tap to try the fixed words again (only the keyboard's Done, which is down by then). The sheet now has
     * [ADD_BUTTON] under the field on both apps, its one gold thing ([LeaveGold.SHEET_ADD_IS_GOLD]), live while the field
     * holds words.
     */
    const val ADD_BUTTON = "Add"

    /** Whether the sheet's Add can be tapped: something typed. */
    fun canAdd(typed: String): Boolean = typed.isNotBlank()

    /** The field's hint (the old page's, so TalkBack names it the same). */
    fun hint(@Suppress("UNUSED_PARAMETER") choice: String): String = LeaveRules.ADD_HINT

    const val KEY_ALLOWANCE = "allowance"
    fun leaveKey(id: String): String = "leave:$id"
    fun holidayKey(id: String): String = "holiday:$id"

    /** A stretch this near (days) is lit on its row. */
    const val SOON_DAYS = 7

    private val partRe = Regex("""\d+ of \d+ booked""")

    /** On a holiday's row, right: "Booked", "Part booked", "Book soon", "Covered", "From home", or "". */
    fun holidayWhen(h: LeaveHoliday): String = when {
        h.bookLabel == null -> "Booked"
        // "2 of 5 booked"; never "Not booked" (walk-through 2026-11-22, A7: Christmas read Part booked with none booked).
        partRe.matches(h.note) -> "Part booked"
        h.nudge -> "Book soon"
        h.note == "Covered" -> "Covered"
        h.note == "You're working from home" -> "From home"
        else -> ""
    }

    /**
     * Walk-through 2026-12-06 A9: a booked row's line ends in its length ("Tue 27 – Fri 30 Oct · 4 days") and its right
     * said how far off in days too ("6 days", the tile above's number again), two day counts side by side meaning
     * different things. Within a fortnight it now says which week instead: "tomorrow", "this week", "next week"
     * (weeks run Monday to Sunday), "2 wks" beyond; from 14 days on, the same "2 wks" / "3 mths" as before.
     */
    fun startsIn(day: Long, today: Long): String {
        val d = day - today
        if (d < 2 || d >= 14) return LifePageRules.until(day, today)
        val weeks = (day - CivilDate.isoDayOfWeek(day) - (today - CivilDate.isoDayOfWeek(today))) / 7
        return when (weeks) {
            0L -> THIS_WEEK
            1L -> NEXT_WEEK
            else -> "$weeks wks"
        }
    }

    const val THIS_WEEK = "this week"
    const val NEXT_WEEK = "next week"

    private fun bookedRow(r: LeaveRow, today: Long): PageRow {
        val now = today in r.startDay..r.endDay
        val whenText = if (now) "Now" else startsIn(r.startDay, today)
        // The line stays one line on the cover screen; "Next leave year" is in the row's sheet.
        return PageRow(leaveKey(r.id), r.title, r.lineShown, whenText, now || r.startDay - today <= SOON_DAYS)
    }

    /**
     * Found and fixing week 9, A6 (g22 7): the part of a stretch across the leave year's end that the next leave year
     * counts ("Spain" · "Mon 4 Jan · 1 day · the rest this leave year"), so Next leave year names every day it holds.
     * Its tap opens the stretch's own sheet.
     */
    private fun nextPartRow(r: LeaveRow, today: Long): PageRow {
        val line = "${SchoolRules.spanLabel(r.nextFrom, r.endDay)} · ${LeaveRules.daysWord(r.nextDays)} · $REST_THIS_YEAR"
        return PageRow(leaveKey(r.id), r.title, PhraseGlue.kept(line), startsIn(r.nextFrom, today), false)
    }

    const val REST_THIS_YEAR = "the rest this leave year"

    /** The day a Next leave year row starts from (a stretch's own start, or its part's). */
    private fun nextStart(r: LeaveRow): Long = if (r.nextYear) r.startDay else r.nextFrom

    private fun nextYearRows(view: LeaveView): List<LeaveRow> =
        view.booked.filter { it.nextYear || it.nextDays > 0 }.sortedBy(::nextStart)

    private fun takenRow(r: LeaveRow): PageRow = PageRow(leaveKey(r.id), r.title, r.lineShown, "", false)

    private fun holidayRow(h: LeaveHoliday): PageRow = PageRow(holidayKey(h.id), h.title, h.lineShown, holidayWhen(h), h.nudge)

    private fun allowanceRow(v: LeaveView): PageRow = PageRow(
        KEY_ALLOWANCE, "${LeaveRules.daysWord(v.allowance)} a year",
        "The leave year starts ${yearStartLabel(v.yearStartMonth)}", "", false,
    )

    /** Every row of the card [cardKey] (See all), not only the first five. */
    fun allRows(view: LeaveView, cardKey: String, today: Long): List<PageRow> = when (cardKey) {
        BOOKED -> view.booked.filter { !it.nextYear }.map { bookedRow(it, today) }
        NEXT_YEAR -> nextYearRows(view).map { if (it.nextYear) bookedRow(it, today) else nextPartRow(it, today) }
        HOLIDAYS -> view.holidays.map(::holidayRow)
        TAKEN -> view.taken.map(::takenRow)
        ALLOWANCE -> listOf(allowanceRow(view))
        else -> emptyList()
    }

    private fun daysLeftTile(v: LeaveView): PageTile =
        if (v.daysLeft >= 0) PageTile("${v.daysLeft}", if (v.daysLeft == 1) "day left" else "days left", false)
        else PageTile("${-v.daysLeft} over", "your ${LeaveRules.daysWord(v.allowance)}", true)

    private fun nextTile(v: LeaveView, today: Long): PageTile {
        val next = v.booked.firstOrNull() ?: return LifePageRules.none("leave to come")
        if (today in next.startDay..next.endDay) return PageTile("Now", "on leave", true)
        val name = if (next.title == LeaveRules.TITLE) "your next leave" else next.title
        return PageTile(LifePageRules.until(next.startDay, today), "to $name", next.startDay - today <= SOON_DAYS)
    }

    /**
     * Found and fixing week 9, A8 (g22 5): with no holiday left to book the tile read "No / holidays / to book", a
     * yes-or-no answer over a label that wrapped. Now it reads as one sentence: "All / holidays covered" while the
     * School holidays card lists some (each booked, covered or from home), else "None / to book".
     */
    private fun holidaysTile(v: LeaveView): PageTile {
        val open = v.holidays.count { it.bookLabel != null }
        return when {
            open > 0 -> PageTile("$open", if (open == 1) "holiday to book" else "holidays to book", v.holidays.any { it.nudge })
            v.holidays.isNotEmpty() -> PageTile(ALL_COVERED_NUMBER, ALL_COVERED, false)
            else -> LifePageRules.none(NONE_TO_BOOK)
        }
    }
    const val ALL_COVERED_NUMBER = "All"
    const val ALL_COVERED = "holidays covered"
    const val NONE_TO_BOOK = "to book"

    /** The page; a blank one has no tiles and keeps only Allowance (its raised card says the rest). */
    fun page(view: LeaveView, today: Long): LifePageView {
        if (blank(view)) {
            val allowance = LifePageRules.settings(ALLOWANCE, ALLOWANCE, allRows(view, ALLOWANCE, today))
            return LifePageView(TITLE, INFO, emptyList(), listOf(allowance), ADD_TITLE, ADD_CHOICES)
        }
        val tiles = listOf(daysLeftTile(view), nextTile(view, today), holidaysTile(view))
        val cards = buildList {
            add(LifePageRules.card(BOOKED, BOOKED, allRows(view, BOOKED, today),
                empty = if (view.booked.any { it.nextYear }) BOOKED_EMPTY_THIS_YEAR else BOOKED_EMPTY))
            if (nextYearRows(view).isNotEmpty()) add(LifePageRules.card(NEXT_YEAR, NEXT_YEAR, allRows(view, NEXT_YEAR, today)))
            if (view.holidays.isNotEmpty()) add(LifePageRules.card(HOLIDAYS, HOLIDAYS, allRows(view, HOLIDAYS, today)))
            if (view.taken.isNotEmpty()) add(LifePageRules.card(TAKEN, TAKEN, allRows(view, TAKEN, today)))
            add(LifePageRules.settings(ALLOWANCE, ALLOWANCE, allRows(view, ALLOWANCE, today)))
        }
        return LifePageView(TITLE, INFO, tiles, cards, ADD_TITLE, ADD_CHOICES)
    }

    /** The stretch behind a row's key (to come or taken), as it is now; null once removed. */
    fun leave(view: LeaveView, key: String): LeaveRow? =
        key.takeIf { it.startsWith("leave:") }?.removePrefix("leave:")?.let { id -> (view.booked + view.taken).firstOrNull { it.id == id } }

    /** The school holiday behind a row's key, as it is now; null once it's gone by. */
    fun holiday(view: LeaveView, key: String): LeaveHoliday? =
        key.takeIf { it.startsWith("holiday:") }?.removePrefix("holiday:")?.let { id -> view.holidays.firstOrNull { it.id == id } }

    /** The month name for the leave year's start ("1 Apr"), for the Allowance sheet's stepper. */
    fun yearStartLabel(month: Int): String = "1 ${Recurrence.MONTH_SHORT[month.coerceIn(1, 12) - 1]}"

    /**
     * Walk-through 2026-11-08 A19: the Allowance sheet's two steppers ("25 days", "1 Apr") put their − at different
     * places because each value was only as wide as itself. Both values now sit centred in the width of the widest one
     * either stepper can show, so − and + line up down the sheet.
     */
    val STEPPER_WIDEST: String = LeaveRules.daysWord(LeaveRules.MAX_ALLOWANCE)

    /** Every value a stepper can show (for the width test). */
    fun stepperValues(): List<String> =
        (LeaveRules.MIN_ALLOWANCE..LeaveRules.MAX_ALLOWANCE).map { LeaveRules.daysWord(it) } + (1..12).map { yearStartLabel(it) }

    /** The month before and after [month] (the stepper's − and +). */
    fun monthBefore(month: Int): Int = (month + 10) % 12 + 1
    fun monthAfter(month: Int): Int = month % 12 + 1
}
