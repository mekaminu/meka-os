package os.meka.core.domain

/**
 * Money's mockup check, item 8 (the approved Spending mockup): each category row's note says how the category compares
 * with his usual month ("£20 under usual", "as usual", "£110 over usual") wherever the months allow it, rather than
 * "3 payments". Both apps draw [MoneySpendRow.note] from here.
 *
 * - No month before the one shown: the payment count, as before (nothing to compare with).
 * - Other: "14 without a category" (what the row is, and the Sort them line under the rows sorts them).
 * - A finished month compares with the usual month whole.
 * - This month compares with the usual month's pace by today (as the ring's middle does), from day [EARLIEST_DAY] on,
 *   before which it's too early to say and the count shows. Bills, subscriptions and fees go out in lumps, so they
 *   compare with the whole usual month: over only once past it, else "as usual". A category already well past its
 *   whole usual month (the over test below) says how far past it, as Plan's idea does, never a bigger pace figure.
 * - Within [MoneyRules.OVER_MIN_PENCE] (and, for over, within [MoneyRules.OVER_SHARE] of usual) is "as usual".
 * [usual] is "usual", or the month's name when only one month came before ("£20 under September").
 */
object MoneySpendNote {
    /** This month's notes compare from this day of the month on. */
    const val EARLIEST_DAY = 7

    /** Categories that go out in lumps on a day, so this month's pace says nothing about them. */
    private val LUMPY = setOf(MoneyCategory.BILLS, MoneyCategory.SUBSCRIPTIONS, MoneyCategory.FEES)

    data class Note(val text: String, val tone: MoneyTone)

    private fun lumpy(category: MoneyCategory, own: Boolean) = !own && category in LUMPY

    /**
     * What a row's [pence] is compared with: the whole usual month [avg] for a finished month, a lump (bills,
     * subscriptions, fees) and a category already well past its whole usual month (walk-through 2026-11-15 A4: the
     * figure Plan's idea gives, "£132 over usual" on both); else the usual month's pace by today.
     */
    fun against(category: MoneyCategory, own: Boolean, pence: Long, avg: Long, partial: Boolean, dayOfMonth: Int, daysInMonth: Int): Long {
        val pastWhole = pence - avg >= MoneyRules.OVER_MIN_PENCE && pence > avg * (1 + MoneyRules.OVER_SHARE)
        return if (partial && !lumpy(category, own) && !pastWhole) avg * dayOfMonth.coerceIn(1, daysInMonth) / daysInMonth.coerceAtLeast(1) else avg
    }

    /**
     * Found and fixing week 6, A4 (g1a 2, g1b 1): the ring's middle pro-rated the whole usual month by today, so the
     * council tax paid whole on the 1st read as overspending ("£424 over usual by the 21st" over rows adding to about
     * £212; "£179 over usual by the 5th" in an on-track month). This month's middle now compares with the sum of what
     * each category's row compares with: a lump counts as usual until it is past its usual month (one not yet out isn't
     * "under", as its row says), a category past its whole month counts against its whole month, the rest at today's
     * pace. [cats] is each category's key to its pence this month (0 when nothing yet) and usual month (null: none).
     */
    fun paceAgainst(cats: List<PaceCat>, dayOfMonth: Int, daysInMonth: Int): Long = cats.sumOf { c ->
        val avg = c.avg ?: 0L
        if (avg <= 0L) return@sumOf 0L
        val pence = c.pence.coerceAtLeast(0)
        val a = against(c.category, c.own, pence, avg, partial = true, dayOfMonth = dayOfMonth, daysInMonth = daysInMonth)
        if (lumpy(c.category, c.own)) minOf(pence, a) else a
    }

    /** A category for [paceAgainst]: its pence this month and its usual month. */
    data class PaceCat(val category: MoneyCategory, val own: Boolean, val pence: Long, val avg: Long?)

    fun of(
        category: MoneyCategory, own: Boolean, pence: Long, payments: Int, avg: Long?, usual: String,
        partial: Boolean, dayOfMonth: Int, daysInMonth: Int,
    ): Note = judge(category, own, pence, payments, avg, usual, partial, dayOfMonth, daysInMonth).first

    /**
     * Found and fixing week 7, A5 (g2a 2): the ring's middle said "£61 over usual by the 5th" while every row still showed
     * its payment count, and "£349 over usual by the 21st" over rows whose overs added to about £212 (small overs under
     * the threshold, Other's and the unders netted in out of sight). The middle now adds exactly what the rows say: a
     * row "£132 over usual" counts +£132, "£20 under usual" −£20, "£58 new this month" its whole amount, and a row that says
     * "as usual", a payment count or "without a category" counts nothing. Same inputs as [of].
     */
    fun shownDiff(
        category: MoneyCategory, own: Boolean, pence: Long, payments: Int, avg: Long?, usual: String,
        partial: Boolean, dayOfMonth: Int, daysInMonth: Int,
    ): Long = judge(category, own, pence, payments, avg, usual, partial, dayOfMonth, daysInMonth).second

    /** Before this day of this month no row compares, so neither does the ring's middle ([MoneySpending.centre]). */
    fun tooEarly(partial: Boolean, dayOfMonth: Int) = partial && dayOfMonth < EARLIEST_DAY

    private fun judge(
        category: MoneyCategory, own: Boolean, pence: Long, payments: Int, avg: Long?, usual: String,
        partial: Boolean, dayOfMonth: Int, daysInMonth: Int,
    ): Pair<Note, Long> {
        val count = Note("$payments payment${if (payments == 1) "" else "s"}", MoneyTone.QUIET) to 0L
        if (!own && category == MoneyCategory.OTHER) return Note("$payments without a category", MoneyTone.QUIET) to 0L
        if (avg == null) return count
        val one = usual != "usual"
        val same = Note(if (one) "about the same as $usual" else "as usual", MoneyTone.QUIET) to 0L
        if (avg <= 0L) return newNote(pence, one, usual, partial)
        if (tooEarly(partial, dayOfMonth)) return count
        val lumpy = lumpy(category, own)
        val against = against(category, own, pence, avg, partial, dayOfMonth, daysInMonth)
        val diff = pence - against
        return when {
            diff >= MoneyRules.OVER_MIN_PENCE && pence > against * (1 + MoneyRules.OVER_SHARE) ->
                Note("${MoneySpending.whole(diff)} over $usual", MoneyTone.OVER) to roundPounds(diff)
            // A lump not yet out this month isn't "under".
            partial && lumpy -> same
            -diff >= MoneyRules.OVER_MIN_PENCE -> Note("${MoneySpending.whole(-diff)} under $usual", MoneyTone.GOOD) to -roundPounds(-diff)
            else -> same
        }
    }

    /**
     * Found and fixing week 8, A3 (g2a 1, g2b 1, g2b 6): a category with nothing in the usual months said only "new this
     * month" while the ring's middle counted its whole amount as over, so the rows' figures didn't add up to the middle.
     * Found and fixing week 9, A1 (g04 12, g05 4): "£58 over usual · new this month" then said over a usual that
     * doesn't exist (and Plan's idea "about £0 a month"). A new category now says its figure as new, lit, and the middle
     * still counts it: "£58 new this month", "£58 new · none in September" with one month before, "£58 new" for a
     * finished month. One under [MoneyRules.OVER_MIN_PENCE] stays a quiet "new this month" and counts nothing, like a
     * small over that says "as usual".
     */
    private fun newNote(pence: Long, one: Boolean, usual: String, partial: Boolean): Pair<Note, Long> {
        val p = pence.coerceAtLeast(0)
        if (p < MoneyRules.OVER_MIN_PENCE) return Note(if (one) "none in $usual" else "new this month", MoneyTone.QUIET) to 0L
        val whole = MoneySpending.whole(p)
        val text = when {
            one -> "$whole new · none in $usual"
            partial -> "$whole new this month"
            else -> "$whole new"
        }
        return Note(text, MoneyTone.OVER) to roundPounds(p)
    }

    /** The whole pounds a note shows, in pence, so the middle's sum is the sum of the figures on the rows. */
    private fun roundPounds(pence: Long): Long = (pence + 50) / 100 * 100

    /**
     * Found and fixing week 5, A13 (g1a 1, g1b 1): Spending counted the council tax paid Thu 1 Oct in its Bills row
     * ("as usual") while the Bills to come tile held the next one, due Sun 1 Nov, so two reviewers read the £142 as taken
     * off twice. A row whose payment this month comes round again before payday now says so: one payee "paid Thu 1 Oct ·
     * next Sun 1 Nov" (or, when the note says how it compares, "£30 over usual · next Sun 1 Nov"); several "paid this
     * month · 2 due again". [again] is each such payee's day paid this month to its next due day (epoch days).
     */
    fun dueAgain(base: Note, again: List<Pair<Long, Long>>): Note {
        if (again.isEmpty()) return base
        val quiet = base.tone == MoneyTone.QUIET
        val text = if (again.size == 1) {
            val (paid, next) = again.single()
            val nextLine = "next ${CivilDate.shortLabel(next)}"
            if (quiet) "paid ${CivilDate.shortLabel(paid)} · $nextLine" else "${base.text} · $nextLine"
        } else {
            val n = "${again.size} due again"
            if (quiet) "paid this month · $n" else "${base.text} · $n"
        }
        return Note(text, base.tone)
    }
}
