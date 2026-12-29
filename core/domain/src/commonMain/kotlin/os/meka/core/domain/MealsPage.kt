package os.meka.core.domain

/**
 * Ask → Dinners in the page shape (every page under Ask in one shape, slice 8; approved 2026-11-11,
 * `docs/design/look/LifePage.dc.html`): the title with its ⓘ (what the page does and who else sees it), one gold
 * + Add (A favourite dinner, a field in the sheet: "Chilli: mince, beans, rice"), three numbers (dinners planned this
 * week, ingredients still to add to shopping, favourites), then **This week** (tonight and a row a planned day, the days with none as one row, the dinner's name with its
 * ingredients in the grey line and the day on the right, brass for tonight's), **Shopping** (one row: Add n
 * ingredients to shopping, while a dinner is planned) and **Favourites** (by name, See all past five). A day's row
 * opens its sheet with the favourites to pick (or None); Shopping's opens the gold button with its Undo; a favourite's
 * opens its ingredients, the week's days to plan it on and Remove. Built from the [MealPlanView] both apps already
 * have; nothing new is read or sent. Non-AI, pure.
 */
object MealsPageRules {
    const val TITLE = "Dinners"
    /** Everything the page used to say at its foot too (week 8, A15: help sits behind the ⓘ, [MealsGold]). */
    const val INFO = "Your favourite dinners with their ingredients, typed once; pick the week's dinners a day at a time and their ingredients go on the shopping list in one tap. " +
        "Your partner sees the favourites and the week on their family page, where they can add favourites too, and the ingredients go on the shopping list you share. Nothing else is sent anywhere."
    const val ADD_TITLE = "Add to Dinners"
    const val WEEK = "This week"
    const val SHOPPING = "Shopping"
    const val FAVOURITES = "Favourites"
    /**
     * Walk-through 2026-11-22 A15: with no favourites the page said it four ways ("Add a favourite dinner with its
     * ingredients to start", the tiles "None dinners planned · None to add to shopping · None favourites", then
     * [WEEK_EMPTY] and [FAVOURITES_EMPTY], "+ Add" named beside the button). Now this line says it once in one raised
     * card with [ADD_FIRST] under it (it opens + Add on A favourite dinner), and no tiles or cards follow until one is added.
     */
    const val EMPTY_SUMMARY = "No favourite dinners yet. Add each once with its ingredients, then pick the week's dinners and shop in one tap."
    const val ADD_FIRST = "Add a favourite dinner"
    const val WEEK_EMPTY = "Pick the week's dinners here once you have a favourite"
    const val FAVOURITES_EMPTY = "Tap + Add and pick “A favourite dinner”."
    const val PICK = "Tap to pick a dinner"
    /** Under [daysName]: its tap opens the whole week to pick from. */
    const val PICK_DAYS = "Tap to pick a day"
    const val NOTHING_TO_ADD = "Nothing to add"
    const val PLAN_FOR = "Plan it for"
    const val PICK_FIRST = "Add a favourite first"
    const val GONE = "That dinner isn't on your favourites now"

    const val ADD_FAVOURITE = "favourite"
    val ADD_CHOICES = listOf(
        AddChoice(ADD_FAVOURITE, "A favourite dinner", "Its name, a colon, then its ingredients, e.g. ${MealRules.ADD_HINT}"),
    )

    /** The field's hint (the old page's, so TalkBack names it the same). */
    fun hint(@Suppress("UNUSED_PARAMETER") choice: String): String = MealRules.ADD_HINT

    const val KEY_SHOP = "shop"
    /** The one row for the days with no dinner ([weekRows]); its tap opens [WEEK]'s See all, every day a row. */
    const val KEY_DAYS = "days"
    fun dayKey(day: Long): String = "day:$day"
    fun mealKey(id: String): String = "meal:$id"

    /** Whether the page is blank: no favourites, so only the one line and its button show. */
    fun blank(view: MealPlanView): Boolean = view.favourites.isEmpty()

    /** Whether the three numbers show: not on a blank page. */
    fun showsTiles(view: MealPlanView): Boolean = !blank(view)

    /** Under the header: the week's count ("4 of 7 dinners planned"), or how to start. */
    fun summary(view: MealPlanView): String = if (view.favourites.isEmpty()) EMPTY_SUMMARY else view.paneSummary

    /**
     * Week 7 A15: no "3 of 7 dinners planned" (or "Nothing planned this week · tap a day…") over the tile that counts
     * the same, and the days' own rows that say how to pick ([LifePageRules.headerLine]).
     */
    fun headerLine(view: MealPlanView): String? = LifePageRules.headerLine(summary(view), showsTiles(view), blank(view))

    private fun dayRow(r: MealDayRow, today: Boolean): PageRow =
        PageRow(dayKey(r.day), r.title ?: MealRules.NOT_PLANNED, if (r.title != null) r.line else PICK, r.label, today && r.title != null)

    /** "4 days not planned", or "6 more days not planned" under a Tonight that isn't planned either. */
    fun daysName(n: Int, more: Boolean): String = "$n ${if (more) "more days" else "days"} not planned"

    /**
     * This week's card (walk-through 2026-12-13 A12, g12 3: a week with one dinner read as five identical "Not planned"
     * rows): tonight, then each day with a dinner, then the other days with none as one row ([KEY_DAYS]). A single such
     * day keeps its own row in its place. See all ([allRows]) still has every day.
     */
    fun weekRows(view: MealPlanView): List<PageRow> {
        val rows = view.week.mapIndexed { i, r -> dayRow(r, i == 0) }
        val open = view.week.drop(1).filter { it.title == null }
        if (open.size < 2) return rows
        val keys = open.map { dayKey(it.day) }.toSet()
        return rows.filter { it.key !in keys } +
            PageRow(KEY_DAYS, daysName(open.size, view.week.first().title == null), PICK_DAYS, "", false)
    }

    private fun mealRow(r: MealRow): PageRow = PageRow(mealKey(r.id), r.title, r.line, "", false)

    /**
     * Week 10, A11 (g24 6): the count of ingredients to add is said once, by the "12 / to add to shopping" tile. The
     * Shopping row was "Add 12 ingredients to shopping" and its sheet's gold button said it a third time; now the row is
     * [SHOP_ROW] over its line ("3 are already on the list") and the sheet's button is [SHOP_BUTTON] over the ingredients
     * by name ([shopSheetLine]). [MealPlanView.shoppingLabel] keeps the count for what is spoken.
     */
    const val SHOP_ROW = "Add to shopping"
    const val SHOP_BUTTON = "Add them to the list"
    const val SHOP_BUTTON_ONE = "Add it to the list"
    const val COUNT_SAID_ONCE = true

    /** Shopping's gold button, or null when there is nothing to add. */
    fun shopButton(view: MealPlanView): String? = when {
        view.shoppingLabel == null -> null
        view.toAdd.size == 1 -> SHOP_BUTTON_ONE
        else -> SHOP_BUTTON
    }

    private fun shopRow(view: MealPlanView): PageRow =
        PageRow(KEY_SHOP, if (view.shoppingLabel != null) SHOP_ROW else NOTHING_TO_ADD, view.shoppingLine, "", view.shoppingLabel != null)

    /** How many ingredients Shopping's sheet names before "and n more". */
    const val SHEET_NAMES = 12

    /**
     * Week 9, A9 (g20 6): Shopping's sheet no longer repeats its row. The row already says "Add 9 ingredients to
     * shopping" over "3 are already on the list"; the sheet keeps the button and names what it adds ("Mince, beans,
     * rice"), or, with nothing to add, what is already on the list ("On the list: mince, beans, rice"). After an add,
     * the add's own line ([shoppedLine]) takes its place. Only a week whose dinners have no ingredients falls back to the
     * row's hint.
     */
    fun shopSheetLine(view: MealPlanView, shoppedLine: String?): String = shoppedLine ?: when {
        view.toAdd.isNotEmpty() -> names(view.toAdd).replaceFirstChar { it.uppercaseChar() }
        view.onList.isNotEmpty() -> "$ON_LIST ${names(view.onList).replaceFirstChar { it.lowercaseChar() }}"
        else -> view.shoppingLine
    }

    const val ON_LIST = "On the list:"

    private fun names(list: List<String>): String {
        val shown = list.take(SHEET_NAMES).joinToString(", ")
        val more = list.size - SHEET_NAMES
        return if (more > 0) "$shown and $more more" else shown
    }

    /** Every row of the card [cardKey] (See all), not only the first five. */
    fun allRows(view: MealPlanView, cardKey: String): List<PageRow> = when (cardKey) {
        WEEK -> if (view.favourites.isEmpty()) emptyList() else view.week.mapIndexed { i, r -> dayRow(r, i == 0) }
        SHOPPING -> if (view.plannedCount > 0) listOf(shopRow(view)) else emptyList()
        FAVOURITES -> view.favourites.map(::mealRow)
        else -> emptyList()
    }

    /**
     * The first tile with no dinner planned: "None / planned this week" (week 9, A8: "No / dinners planned" read as a
     * yes-or-no answer over its label).
     */
    const val NONE_PLANNED = "planned this week"

    /** The page; a blank one (no favourites) has no tiles and no cards: the header's one line and button say it all. */
    fun page(view: MealPlanView): LifePageView {
        if (blank(view)) return LifePageView(TITLE, INFO, emptyList(), emptyList(), ADD_TITLE, ADD_CHOICES)
        val planned = view.plannedCount
        val toAdd = view.toAdd.size
        val favs = view.favourites.size
        val tiles = listOf(
            if (planned > 0) PageTile("$planned of ${MealRules.WEEK_DAYS}", if (planned == 1) "dinner planned" else "dinners planned", false) else LifePageRules.none(NONE_PLANNED),
            PageTile(if (toAdd > 0) "$toAdd" else "None", "to add to shopping", toAdd > 0),
            if (favs > 0) PageTile("$favs", if (favs == 1) "favourite" else "favourites", false) else LifePageRules.none("favourites"),
        )
        val cards = buildList {
            // The pill counts dinners, not the seven days there always are (g12 3); none with nothing planned.
            // Week 9, A9 (g20 4): "3 of 7 / dinners planned" and "6 / favourites" count these cards; no pill says it again.
            add(LifePageRules.card(WEEK, WEEK, weekRows(view), empty = WEEK_EMPTY, count = planned, tileCounts = true))
            if (planned > 0) add(LifePageRules.card(SHOPPING, SHOPPING, allRows(view, SHOPPING)))
            add(LifePageRules.card(FAVOURITES, FAVOURITES, allRows(view, FAVOURITES), empty = FAVOURITES_EMPTY, tileCounts = true))
        }
        return LifePageView(TITLE, INFO, tiles, cards, ADD_TITLE, ADD_CHOICES)
    }

    /** The day behind a row's key, as it is now; null when it's not this week's any more. */
    fun day(view: MealPlanView, key: String): MealDayRow? =
        key.takeIf { it.startsWith("day:") }?.removePrefix("day:")?.toLongOrNull()?.let { d -> view.week.firstOrNull { it.day == d } }

    /** The favourite behind a row's key; null once it's removed. */
    fun meal(view: MealPlanView, key: String): MealRow? =
        key.takeIf { it.startsWith("meal:") }?.removePrefix("meal:")?.let { id -> view.favourites.firstOrNull { it.id == id } }

    /** The days of this week a favourite is planned on (its sheet lights them). */
    fun plannedDays(view: MealPlanView, mealId: String): Set<Long> = view.week.filter { it.mealId == mealId }.map { it.day }.toSet()

    /** Whether [mealId] is [day]'s dinner (the Mac's day buttons; only a Long and a String cross). */
    fun isPlanned(view: MealPlanView, mealId: String, day: Long): Boolean = view.week.any { it.day == day && it.mealId == mealId }
}
