package os.meka.core.domain

/**
 * Ask → Date night in the page shape (every page under Ask in one shape, slice 11; approved 2026-11-11,
 * `docs/design/look/LifePage.dc.html`): the title with its ⓘ (what the page does, the nudge a week before, that
 * Navilife books nothing and tells no one), one gold + Add (The evening: the weekday, the time and which week it
 * starts, in the sheet, never chips on the page), three numbers (how soon the next one is, whether it's booked, the
 * time and its weekday), then **Coming up** (the next four nights: the day, its line, Booked / To book / Skipped or how
 * far off on the right; always there, saying how to start while it's off) and, while on, **The evening** (one row that
 * opens the same chooser with Turn off). A night's row opens its sheet with Mark as booked (or Mark as not booked), Skip this one
 * or Keep it. Built from the [DateNightView] both apps already have; nothing new is read or sent. Non-AI, pure.
 */
object DateNightPageRules {
    const val TITLE = DateNightRules.TITLE
    /**
     * Walk-through 2026-12-06 A15: "The planner and Gym bookings leave the evening clear. Skip one…" sat open under the
     * cards and again in the evening's sheet; skipping is said here, behind the title's ⓘ, and nowhere else.
     */
    const val INFO = "An evening every two weeks, kept clear: the planner and Gym bookings leave it free. Skip one and that evening is free to plan again. A week before, Needs you asks once whether you've booked somewhere and arranged cover. Navilife books nothing and tells no one."
    const val ADD_TITLE = "Add to Date night"
    const val COMING_UP = "Coming up"
    const val EVENING = "The evening"
    const val COMING_EMPTY = "Off. To keep one evening clear every two weeks, tap + Add and pick “The evening”."
    const val GONE = "That night isn't coming up now"
    /** On a night's right. */
    const val BOOKED = "Booked"
    const val TO_BOOK = "To book"
    const val SKIPPED = "Skipped"
    /** A skipped night's line. */
    const val FREE = "Free to plan"
    /**
     * Walk-through 2026-12-20 A2 (g21 2): a night's sheet showed "Booked" as a filled gold pill on a night that isn't
     * booked, so it read as the night's state. The sheet now says the state in its line ([sheetLine]) and its button
     * says what a tap does: [MARK_BOOKED] until it's booked, then [UNMARK_BOOKED].
     */
    const val NOT_BOOKED = "not booked yet"
    const val MARK_BOOKED = "Mark as booked"
    const val UNMARK_BOOKED = "Mark as not booked"
    /** The evening row's right. */
    const val CHANGE = "Change"
    /** The chooser's three rows. */
    const val WEEKDAY = "Weekday"
    const val START = "Starts at"
    const val FIRST = "First night"

    /**
     * Walk-through 2026-11-22 A15: Date night while off said it four times over (the summary "Off · pick an evening…",
     * the tiles "Off / date night", "None / to book", "Not set / the evening", Coming up's "Off. To keep one evening
     * clear… tap + Add", then the note under it). Now this line is said once, in one raised card with [ADD_FIRST] under
     * it, and no summary, tiles, cards or note follow until an evening is picked. The ⓘ still says what the page does,
     * and + Add still offers The evening.
     */
    const val EMPTY_LINE = "Date night is off. Pick an evening once and Navilife keeps it clear every two weeks, then asks a week before whether you've booked somewhere."

    /** The blank page's one button under [EMPTY_LINE]; it opens the evening's chooser, as + Add → The evening does. */
    const val ADD_FIRST = "Pick the evening"

    /** Whether the page is blank: date night is off, so only [EMPTY_LINE] and [ADD_FIRST] show. */
    fun blank(view: DateNightView): Boolean = !view.on

    const val ADD_EVENING = "evening"
    const val EVENING_KEY = "evening"

    fun nightKey(day: Long): String = "night:$day"

    /** + Add's one choice: the evening, picked or changed. */
    fun addChoices(view: DateNightView): List<AddChoice> = listOf(
        AddChoice(
            ADD_EVENING, EVENING,
            if (view.on) "${weekdayLine(view)} from ${LocalClock.formatMinute(view.startMin)} · change it"
            else "Pick the weekday and time, kept clear every two weeks",
        ),
    )

    /** "Every other Friday". */
    fun weekdayLine(view: DateNightView): String = "Every other ${CivilDate.DAY_LONG[(view.weekday.coerceIn(1, 7)) - 1]}"

    private fun kept(r: DateNightRow): Boolean = !r.skipped

    private fun nightRow(r: DateNightRow, view: DateNightView, today: Long): PageRow {
        val hhmm = LocalClock.formatMinute(view.startMin)
        val due = view.nudge?.day == r.day
        val (line, right) = when {
            r.skipped -> FREE to SKIPPED
            r.booked -> "From $hhmm · kept clear" to BOOKED
            due -> "From $hhmm · kept clear" to TO_BOOK
            r.day == today -> "From $hhmm · kept clear" to ""
            else -> "From $hhmm · kept clear" to LifePageRules.until(r.day, today)
        }
        return PageRow(nightKey(r.day), r.label, line, right, lit = !r.skipped && (due || r.day == today))
    }

    /** The coming nights as rows. */
    fun nightRows(view: DateNightView, today: Long): List<PageRow> = view.nights.map { nightRow(it, view, today) }

    private fun nextTile(view: DateNightView, today: Long): PageTile {
        if (!view.on) return PageTile("Off", "date night", false)
        val next = view.nights.firstOrNull(::kept) ?: return PageTile(SKIPPED, "the next ${view.nights.size}", false)
        if (next.day == today) return PageTile("Tonight", "date night", true)
        return PageTile(LifePageRules.until(next.day, today), "to date night", next.day - today <= DateNightRules.NUDGE_DAYS)
    }

    private fun bookedTile(view: DateNightView): PageTile {
        if (!view.on) return PageTile("None", "to book", false)
        val next = view.nights.firstOrNull(::kept) ?: return PageTile("None", "to book", false)
        return when {
            next.booked -> PageTile(BOOKED, "the next one", false)
            view.nudge != null -> PageTile(TO_BOOK, "somewhere and cover", true)
            // Found and fixing week 10, A7 (g24 3): "Not yet / to book · a / week before" left "a" at a line's end and
            // said "book" twice over its tile; Obi asks a week before, which the card and the page's ⓘ already say.
            else -> PageTile("Not yet", "booked", false)
        }
    }

    private fun timeTile(view: DateNightView): PageTile =
        if (!view.on) PageTile("Not set", "the evening", false)
        else PageTile(LocalClock.formatMinute(view.startMin), weekdayLine(view).replaceFirstChar { it.lowercase() }, false)

    /**
     * Walk-through 2026-12-20 A9 (g21 7): "every other Friday · 19:00" was said three times on one page, by the summary
     * under the title ("Every other Friday from 19:00 · next Fri 23 Oct"), the third tile ("19:00 / every other Friday")
     * and this row ("Every other Friday · From 19:00 · kept clear"). The tile now says it alone: the apps draw no
     * summary while date night is on (the first tile and Coming up's first row already say when the next one is), and
     * this row says what it changes, [EVENING_ROW] over [EVENING_ROW_LINE], not the evening again.
     */
    const val EVENING_ROW = "Weekday and time"
    const val EVENING_ROW_LINE = "Pick again or turn off"

    private fun eveningRow(): PageRow = PageRow(EVENING_KEY, EVENING_ROW, EVENING_ROW_LINE, CHANGE, false)

    fun page(view: DateNightView, today: Long): LifePageView {
        if (blank(view)) return LifePageView(TITLE, INFO, emptyList(), emptyList(), ADD_TITLE, addChoices(view))
        val cards = buildList {
            add(LifePageRules.card(COMING_UP, COMING_UP, nightRows(view, today), empty = COMING_EMPTY))
            if (view.on) add(LifePageRules.settings(EVENING, EVENING, listOf(eveningRow())))
        }
        return LifePageView(TITLE, INFO, listOf(nextTile(view, today), bookedTile(view), timeTile(view)), cards, ADD_TITLE, addChoices(view))
    }

    /** The night behind a row's key, as it is now; null once it has gone (or for the evening's row). */
    fun night(view: DateNightView, key: String): DateNightRow? =
        key.takeIf { it.startsWith("night:") }?.removePrefix("night:")?.toLongOrNull()?.let { d -> view.nights.firstOrNull { it.day == d } }

    /** Whether the night's sheet offers Mark as booked / Mark as not booked (a kept night only: a skipped one is free to plan). */
    fun canBook(r: DateNightRow): Boolean = !r.skipped

    /** The sheet's book button, an action: [MARK_BOOKED] to mark it, [UNMARK_BOOKED] to take that back. */
    fun bookLabel(r: DateNightRow): String = if (r.booked) UNMARK_BOOKED else MARK_BOOKED

    /**
     * The sheet's line, saying the night's state: "19:00 · kept clear · booked", "19:00 · kept clear · not booked yet",
     * or a skipped night's own line.
     */
    fun sheetLine(r: DateNightRow): String = if (r.skipped || r.booked) r.line else "${r.line} · $NOT_BOOKED"

    /** The sheet's skip button. */
    fun skipLabel(r: DateNightRow): String = if (r.skipped) DateNightRules.KEEP_LABEL else DateNightRules.SKIP_LABEL
}
