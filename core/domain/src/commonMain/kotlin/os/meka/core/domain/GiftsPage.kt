package os.meka.core.domain

/**
 * Ask → Life → Gifts in the page shape (every page under Ask in one shape, slice 3; approved 2026-11-11,
 * `docs/design/look/LifePage.dc.html`): the title with its ⓘ (what the page does and that Navilife never orders
 * anything), one gold + Add (A birthday · An anniversary, each a field in the sheet), three numbers (the next occasion,
 * what to order soon, the gift ideas noted), then **Coming up** (the next two months, soonest first, with what to do:
 * order by, sorted) and **Birthdays and anniversaries** (every occasion, See all past five). A row opens that occasion's
 * sheet: its gift ideas (each with ×), a field for another, To a day…, Gift sorted / Not sorted yet and Remove. Built
 * from the [GiftsView] both apps already have; nothing new is read or sent. Non-AI, pure.
 */
object GiftsPageRules {
    const val TITLE = "Gifts"
    const val INFO = "Each birthday and anniversary, typed once. Navilife reminds you two weeks ahead with your gift ideas, and on the day to order by. It never orders or buys anything."
    const val ADD_TITLE = "Add to Gifts"
    const val COMING_UP = "Coming up"
    const val ALL = "Birthdays and anniversaries"
    const val COMING_EMPTY = "Nothing in the next two months · + Add a birthday and it shows here as it comes round"
    const val ALL_EMPTY = "Nothing yet · + Add puts each birthday and anniversary here, once"

    /**
     * Walk-through 2026-11-22 A15: with nothing entered the page said it four ways (the header's "Nothing entered yet…",
     * the tiles "No dates added yet · Nothing to order yet · No ideas noted yet", then [COMING_EMPTY] and [ALL_EMPTY],
     * "+ Add" named three times beside the button). Now [GiftRules.EMPTY_LINE] says it once in one raised card with
     * [ADD_FIRST] under it (it opens + Add on A birthday), and no tiles or cards follow until an occasion is added.
     */
    const val ADD_FIRST = "Add a birthday"

    /** Whether the page is blank: nothing entered, so only the one line and its button show. */
    fun blank(view: GiftsView): Boolean = view.rows.isEmpty()

    /** Whether the three numbers show: not on a blank page. */
    fun showsTiles(view: GiftsView): Boolean = !blank(view)

    /**
     * Walk-through 2026-12-20 A9 (g19 12): the line under the title ("Next: Alex's birthday · In 5 days") said again what
     * the first tile under it says (the day over the occasion). The apps draw the view's summary only on a blank page,
     * in its one card; once there are tiles, the line under the title shows only what the last add said. Ask and Obi
     * still read the view's own summary.
     */
    fun showsSummary(view: GiftsView): Boolean = blank(view)
    /** Coming up holds the occasions this many days ahead. */
    const val COMING_DAYS = 60L
    /**
     * Walk-through 2026-12-27 A11 (g23 3): a sorted row on Coming up said it twice, "Gift sorted" under its name and
     * "✓ sorted" on the right. Now the line under the name says it once and the right keeps the day, as every other row
     * on Coming up ("Gift sorted" · "In 10 days").
     */
    const val SORTED_SAID_ONCE = true
    /** The second number's words: the unsorted occasions in the next two weeks, the rows lit on Coming up. */
    const val SORT_ONE = "to sort, next two weeks"
    const val SORT_MANY = "to sort, next two weeks"

    const val ADD_BIRTHDAY = "birthday"
    const val ADD_ANNIVERSARY = "anniversary"
    val ADD_CHOICES = listOf(
        AddChoice(ADD_BIRTHDAY, "A birthday", "e.g. Sam's birthday 14 Nov, or 14/11/1990 for the age"),
        AddChoice(ADD_ANNIVERSARY, "An anniversary", "e.g. Wedding 20 Aug 2015 · add delivery 5 days if it's slow"),
    )

    /** The field's hint for each choice. */
    fun hint(choice: String): String = if (choice == ADD_ANNIVERSARY) "Wedding 20 Aug 2015" else "Sam's birthday 14 Nov"

    private val ANNIVERSARY_WORDS = setOf("anniversary", "anniversaries", "anniv", "wedding", "married")

    /**
     * What the field's words go to Gifts as: an anniversary choice without an anniversary word gets one on the end
     * ("Alex and Sam 3 May" → "Alex and Sam 3 May anniversary"; "Wedding 20 Aug 2015" already has it). A birthday is
     * Gifts' own default, so its words go as typed.
     */
    fun entry(choice: String, text: String): String {
        val t = text.trim()
        if (choice != ADD_ANNIVERSARY) return t
        val has = t.lowercase().split(' ', ',', '.').any { it in ANNIVERSARY_WORDS }
        return if (has || t.isEmpty()) t else "$t anniversary"
    }

    /** The key a row carries ("gift:o1"); [occasionId] gives it back. */
    fun rowKey(id: String): String = "gift:$id"
    fun occasionId(rowKey: String): String? = rowKey.takeIf { it.startsWith("gift:") }?.removePrefix("gift:")

    /** The page; a blank one (nothing entered) has no tiles and no cards: the header's one line and button say it all. */
    fun page(view: GiftsView, today: Long): LifePageView {
        if (blank(view)) return LifePageView(TITLE, INFO, emptyList(), emptyList(), ADD_TITLE, ADD_CHOICES)
        val rows = view.rows
        val next = rows.firstOrNull()
        val nextDay = next?.day
        val nextTile = if (next != null && nextDay != null) {
            PageTile(PeoplePageRules.dayWord(nextDay, today), next.title, next.noteLit)
        } else PageTile("No dates", "added yet", false)
        val toOrder = rows.count { it.noteLit }
        val orderTile = when {
            // Found and fixing, week 5, A6: "3 gifts to sort soon" sat over Coming up's four; it counts the unsorted ones
            // in the next two weeks (lit on Coming up), so it says so, as "All sorted for the next two weeks" does.
            toOrder > 0 -> PageTile("$toOrder", if (toOrder == 1) SORT_ONE else SORT_MANY, true)
            else -> PageTile("All sorted", "for the next two weeks", false)
        }
        val ideas = rows.sumOf { it.ideas.size }
        val ideasTile = if (ideas > 0) PageTile("$ideas", if (ideas == 1) "gift idea noted" else "gift ideas noted", false)
        else PageTile("No ideas", "noted yet", false)

        val coming = rows.filter { r -> r.day?.let { it - today in 0..COMING_DAYS } == true }.map { r ->
            PageRow(rowKey(r.id), r.title, r.note.removePrefix("✓ "), PeoplePageRules.dayWord(r.day!!, today), r.noteLit)
        }
        // Found and fixing, week 4, A9: the ideas the third number counts are named on their occasion's row.
        val all = rows.map { r -> PageRow(rowKey(r.id), r.title, rowLine(r), "", false) }
        return LifePageView(
            TITLE, INFO,
            listOf(nextTile, orderTile, ideasTile),
            listOf(
                LifePageRules.card(COMING_UP, COMING_UP, coming, empty = COMING_EMPTY),
                LifePageRules.card(ALL, ALL, all, empty = ALL_EMPTY),
            ),
            ADD_TITLE, ADD_CHOICES,
        )
    }

    /**
     * "Idea: Lego" · "Ideas: Lego, A ball" · "Ideas: Lego, A ball +1 more" · null with none. Found and fixing, week 8, A6:
     * an idea with a comma in it no longer reads as two ("Ideas: Football boots, size 13; A bike helmet", the
     * [GiftRules.ideaSeparator]), and an idea shows whole up to [IDEA_CHARS] (it was cut at 26, "A space Lego set with
     * the…", even on the open Fold where the row's line has room); a longer one is cut on a word.
     */
    fun ideasLine(r: GiftRow): String? = ideasLine(r, Int.MAX_VALUE)

    /**
     * The row's grey line under its name: the day and age, then the ideas, all within [ROW_CHARS] so the two lines the
     * row gives it hold it whole. Found and fixing, week 9, A5: Alex's "Birthday Sat 31 Oct · turns 7 · Ideas: Football
     * boots, size 13; A space Lego set with the rocket and la…" ran to a third line on the cover and was cut mid-word;
     * now an idea that doesn't fit whole is counted instead ("Ideas: Football boots, size 13 +1 more"), never cut on
     * the row, each one whole in the occasion's sheet.
     */
    fun rowLine(r: GiftRow): String {
        val room = ROW_CHARS - r.line.length - SEP.length
        return listOfNotNull(r.line, ideasLine(r, room)).joinToString(SEP)
    }

    private const val SEP = " · "

    /**
     * The ideas in at most [room] characters, never cut on the row: both of the first two when they fit, else the
     * first one that fits whole with "+N more" for the rest (a lone long one cut on a word, as before), else just how
     * many ("2 gift ideas"); each is whole in the
     * occasion's sheet.
     */
    private fun ideasLine(r: GiftRow, room: Int): String? {
        val i = r.ideas
        if (i.isEmpty()) return null
        val head = if (i.size == 1) "Idea: " else "Ideas: "
        fun more(n: Int) = if (n > 0) " +$n more" else ""
        if (i.size >= 2) {
            val sep = GiftRules.ideaSeparator(i.take(2).map { it.text })
            val two = head + short(i[0].text) + sep + short(i[1].text) + more(i.size - 2)
            if (two.length <= room) return two
        }
        i.map { it.text.trim() }.firstOrNull { it.length <= IDEA_CHARS && (head + it + more(i.size - 1)).length <= room }
            ?.let { return head + it + more(i.size - 1) }
        // A lone idea past IDEA_CHARS keeps its cut on a word (week 8 A6) when that fits.
        if (i.size == 1) (head + short(i[0].text)).takeIf { it.length <= room }?.let { return it }
        return if (i.size == 1) "1 gift idea" else "${i.size} gift ideas"
    }

    /** An idea cut at [IDEA_CHARS] on a word, whole in the occasion's sheet. */
    private fun short(t: String): String {
        val w = t.trim()
        if (w.length <= IDEA_CHARS) return w
        val cut = w.take(IDEA_CHARS).substringBeforeLast(' ').trimEnd(',', ';', ' ')
        return (cut.ifEmpty { w.take(IDEA_CHARS) }) + "…"
    }

    /** An idea this long shows whole on its occasion's row (two lines of caption on the cover at most). */
    const val IDEA_CHARS = 48

    /** A row's whole grey line, day and ideas, in two lines of caption on the closed Fold's cover. */
    const val ROW_CHARS = 84

    /**
     * Walk-through 2026-12-27 A8 (g23 2): an idea noted or Gift sorted changed the page ("3 gift ideas noted", the row's
     * "+2 more", ✓ sorted) with nothing saying so, unlike an added birthday's "Added …". Each change in an occasion's
     * sheet now leaves its own line under the title, as an add does: these are those lines.
     */
    fun ideaNoted(title: String, idea: String): String = "Noted for $title: ${short(idea)}"

    /** The line after × takes an idea off an occasion. */
    fun ideaRemoved(title: String, idea: String): String = "Took off $title: ${short(idea)}"

    /** The line after Gift sorted ([sorted]) or Not sorted yet. */
    fun sortedLine(title: String, sorted: Boolean): String = if (sorted) "Gift sorted for $title" else "Not sorted yet: $title"

    /** The occasion behind a row's key, or null when it's gone (removed while the sheet was opening). */
    fun occasion(view: GiftsView, rowKey: String): GiftRow? = occasionId(rowKey)?.let { id -> view.rows.firstOrNull { it.id == id } }
}
