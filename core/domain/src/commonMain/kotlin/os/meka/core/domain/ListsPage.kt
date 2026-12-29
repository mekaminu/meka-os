package os.meka.core.domain

/**
 * Ask → Lists in the page shape (every page under Ask in one shape, slice 17, the last page; approved 2026-11-11,
 * `docs/design/look/LifePage.dc.html`): the title with its ⓘ (what Lists keeps, and that nothing is chased, decided,
 * renewed or bought for him), one gold **+ Add** whose sheet holds every way in (Something I promised · Something I'm
 * waiting for · Someday · A decision · A renewal or bill · Shopping; no open input boxes left on the page), and three
 * numbers (promises due or to chase, how soon the next renewal is, what's on the shopping list). Lists keeps its five
 * tabs under the numbers (each list has its own actions and the Renewals tab its own cards), so this page carries no
 * cards of its own. Built from the [ListsView] both apps already have; nothing new is read or sent. Non-AI, pure.
 */
object ListsPageRules {
    const val TITLE = "Lists"
    const val INFO = "Promises both ways, someday ideas, decisions and why you made them, renewals and bills, and the shopping list you share. Navilife tells you when a chase, a review or a renewal is due; it never chases, decides, renews or buys anything for you."
    const val ADD_TITLE = "Add to Lists"
    /** The line under the title while nothing is due (the page's summary). */
    const val NOTHING_DUE = "Nothing to chase, review or renew today."
    /**
     * The one line while every list is empty (walk-through 2026-11-22, A15: the empty page said "nothing" five times,
     * the summary, three "None" tiles and the tab's own instruction). It is then the only thing said: the tiles and
     * the tabs' empty lines are left out until something is on a list.
     */
    const val BLANK_LINE = "Nothing on your lists yet. Tap + Add for a promise, a renewal or the shopping."

    /**
     * The blank page's card (walk-through 2026-12-27 A10, g13 6): the line under the title, then the five tabs with
     * nothing under the lit one, read as a broken page. While every list is empty the page is its header and one raised
     * card saying so with its one button, [ADD_FIRST], which opens + Add's choices (the house rule for a blank Life page:
     * the card's button is the one gold thing and + Add isn't drawn beside it): no summary line, no tiles, no tabs.
     */
    const val BLANK_CARD_LINE = "Nothing on your lists yet. Keep promises either way, renewals and bills, someday ideas, decisions and the shopping here."
    /** The blank page's one button under [BLANK_CARD_LINE]; it opens + Add's choices. */
    const val ADD_FIRST = "Add to a list"

    /** Each tab's empty line, while another list has something in it (keyed as [tabFor]). */
    const val WAITING_EMPTY = "Nothing promised either way. Add what you told someone you'd do, or a reply, a parcel or a refund you're waiting on, and Navilife tells you when it's due."
    const val SOMEDAY_EMPTY = "Ideas, trips, things to buy or read. They stay out of Today and the planner until you say \"Do it now\"."
    const val DECISIONS_EMPTY = "Write down what you decided and why, so it isn't re-made. Add a review date if it should be looked at again."
    const val RENEWALS_EMPTY = "MOT, insurance, the boiler service, subscriptions and bills. Add each with its date and Navilife shows it in good time, with a cancel-by reminder if you set one."

    const val ADD_PROMISE = "promise"
    const val ADD_WAITING = "waiting"
    const val ADD_SOMEDAY = "someday"
    const val ADD_DECISION = "decision"
    const val ADD_RENEWAL = "renewal"
    const val ADD_SHOPPING = "shopping"
    val ADD_CHOICES = listOf(
        AddChoice(ADD_PROMISE, "Something I promised", "What you told someone you'd do, who to and by when"),
        AddChoice(ADD_WAITING, "Something I'm waiting for", "A reply, a parcel or a refund, and when to chase it"),
        AddChoice(ADD_SOMEDAY, "Someday", "An idea, a trip, a thing to buy or read; it stays out of Today"),
        AddChoice(ADD_DECISION, "A decision", "What you decided and why, with a day to look at it again"),
        AddChoice(ADD_RENEWAL, "A renewal or bill", "Insurance, a subscription, a service: its day, cost and cancel-by"),
        AddChoice(ADD_SHOPPING, "Shopping", "Things to buy, with commas between them: milk, bread"),
    )

    /** The tab a choice's list lives on ("waiting", "someday", "decisions", "renewals", "shopping"), to show after an add. */
    fun tabFor(choice: String): String = when (choice) {
        ADD_PROMISE, ADD_WAITING -> "waiting"
        ADD_SOMEDAY -> "someday"
        ADD_DECISION -> "decisions"
        ADD_RENEWAL -> "renewals"
        else -> "shopping"
    }

    /** Whether every list is empty: nothing promised or awaited, no someday, decision, renewal or shopping. */
    fun blank(view: ListsView): Boolean =
        view.promisesBothWays == 0 && view.someday.isEmpty() && view.decisions.isEmpty() &&
            view.renewals.count == 0 && view.renewals.done.isEmpty() &&
            view.shopping.toBuy.isEmpty() && view.shopping.got.isEmpty()

    /** The line under the title: what's due ("1 promise due · 2 to chase"), else [BLANK_LINE] on a blank page, else [NOTHING_DUE]. */
    fun summary(view: ListsView): String = view.dueLine ?: if (blank(view)) BLANK_LINE else NOTHING_DUE

    /**
     * The line under the title, saying only what no number tile says (walk-through 2026-12-27 A11, g13 5): the header
     * repeated the tiles ("1 promise due · 1 to chase · 1 to cancel or keep" over "2 due or to chase" and "2 days to
     * cancel Car insurance") and, with nothing due, "Nothing to chase, review or renew today." sat over the tiles saying
     * so. The promises tile counts what's due or to chase and the renewal tile names the first renewal that needs him,
     * so the line keeps decisions to review and any further renewals that need him ([beyondTiles]); null when the tiles
     * say it all, and on a blank page, where its card ([BLANK_CARD_LINE], [ADD_FIRST]) says it once.
     */
    fun summaryShown(view: ListsView): String? = if (blank(view)) null else beyondTiles(view)

    /** The line under the tiles only ever says what they don't (A11, g13 5); a check for both apps' tests. */
    const val LINE_SAYS_ONLY_WHAT_TILES_DONT = true

    /** "1 decision to review · 1 more renewal needs you": what's due that no tile counts; null when nothing is. */
    fun beyondTiles(view: ListsView): String? = listOfNotNull(
        view.reviewsDue.takeIf { it > 0 }?.let { "$it ${if (it == 1) "decision" else "decisions"} to review" },
        (view.renewals.dueCount - 1).takeIf { it > 0 }?.let { if (it == 1) "1 more renewal needs you" else "$it more renewals need you" },
    ).joinToString(" · ").ifEmpty { null }

    /** The promises tile's words beside its number, whatever the count (never "promise either way", A11 g13 5). */
    const val PROMISES_LABEL = "promised or awaited"
    /** The renewal tile's words while no renewal is on the list ("0 renewals", a number like its siblings). */
    const val NO_RENEWALS_LABEL = "renewals"
    /** The shopping tile's words beside its count, 0 included. */
    const val SHOPPING_LABEL = "to buy"

    /** Whether the five tabs show: not on a blank page, where they'd sit over nothing ([showsBlankCard] instead). */
    fun showsTabs(view: ListsView): Boolean = !blank(view)

    /** Whether the blank page's one card shows, in place of the summary line, the tiles and the tabs. */
    fun showsBlankCard(view: ListsView): Boolean = blank(view)

    /** Whether the three numbers show: not on a blank page, where [BLANK_LINE] says it once. */
    fun showsTiles(view: ListsView): Boolean = !blank(view)

    /**
     * What an empty tab says ("waiting", "someday", "decisions", "renewals", "shopping"): null when the tab has
     * something in it, or when the whole page is blank and [BLANK_LINE] above has said it.
     */
    fun tabEmpty(view: ListsView, tab: String): String? {
        if (blank(view)) return null
        return when (tab) {
            "waiting" -> WAITING_EMPTY.takeIf { view.promisesBothWays == 0 }
            "someday" -> SOMEDAY_EMPTY.takeIf { view.someday.isEmpty() }
            "decisions" -> DECISIONS_EMPTY.takeIf { view.decisions.isEmpty() }
            "renewals" -> RENEWALS_EMPTY.takeIf { view.renewals.count == 0 && view.renewals.done.isEmpty() }
            "shopping" -> ShoppingRules.EMPTY_LINE.takeIf { view.shopping.toBuy.isEmpty() && view.shopping.got.isEmpty() }
            else -> null
        }
    }

    /**
     * The count beside a tab's label ("waiting", "someday", "decisions", "renewals", "shopping"). Walk-through
     * 2026-12-20 A9 (g12 14): "5 to buy" was said three times, by the tile, the Shopping tab's "Shopping 5" and the line
     * over the list. A tab draws no count (0) where a number tile above already says the same number: Shopping always
     * (its tile counts what's to buy) and Promises while its tile counts promises either way (nothing due or to chase).
     * Someday, Decisions and Renewals have no tile counting their rows, so they keep theirs.
     */
    fun tabCount(view: ListsView, tab: String): Int = when (tab) {
        "waiting" -> if (view.promisesDue + view.chaseDue > 0) view.promisesBothWays else 0
        "someday" -> view.somedayCount
        "decisions" -> view.decisions.size
        "renewals" -> view.renewals.count
        else -> 0
    }

    private fun promisesTile(view: ListsView): PageTile {
        val due = view.promisesDue + view.chaseDue
        val both = view.promisesBothWays
        return when {
            due > 0 -> PageTile("$due", "due or to chase", true)
            // Walk-through 2026-12-27 A11 (g13 5): "1 promise either way" was unclear and an empty list a word tile
            // ("None"); the tile is a number and its words say what it counts.
            else -> PageTile("$both", PROMISES_LABEL, false)
        }
    }

    private fun renewalTile(view: ListsView, today: Long): PageTile {
        val r = view.renewals
        // What needs him first (overdue or a cancel-by close), else the soonest coming up.
        val next = r.attention.firstOrNull() ?: r.all.minByOrNull { it.dueDay }
            ?: return PageTile("0", NO_RENEWALS_LABEL, false)
        val lit = r.dueCount > 0
        return when {
            next.state == RenewalState.OVERDUE -> PageTile("Overdue", next.title, true)
            next.state == RenewalState.CANCEL_BY && next.cancelByDay != null ->
                PageTile(LifePageRules.until(next.cancelByDay, today), "to cancel ${next.title}", true)
            else -> PageTile(LifePageRules.until(next.dueDay, today), "to ${next.title}", lit)
        }
    }

    private fun shoppingTile(view: ListsView): PageTile {
        val n = view.shopping.count
        return PageTile("$n", SHOPPING_LABEL, false)
    }

    /** The three numbers: promises (due or both ways), the next renewal, the shopping list. */
    fun tiles(view: ListsView, today: Long): List<PageTile> =
        listOf(promisesTile(view), renewalTile(view, today), shoppingTile(view))

    /** The page: its title, ⓘ, three numbers and + Add's choices (the lists themselves stay under their tabs). */
    fun page(view: ListsView, today: Long): LifePageView =
        LifePageView(TITLE, INFO, tiles(view, today), emptyList(), ADD_TITLE, ADD_CHOICES)
}
