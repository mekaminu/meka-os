package os.meka.core.domain

import kotlin.math.roundToLong
import kotlin.math.sqrt

/**
 * Money redesign (B), slice 2 (mockup v4, approved by Meka 2026-10-25 09:30): the Spending tab's new look. The month's
 * spending as a ring (one slice per category, biggest first, in the money palette), the total in the middle with how it
 * compares to usual (tap a category and the middle shows that category and its share), the three tiles (came in, bills
 * still to come before payday, left after them), the category rows (an icon, the share, a thin bar against the biggest,
 * the note against usual; the top [FOLDED_ROWS] until "All"), and the latest [LATEST] payments grouped by day with the
 * day's total out ("See all" opens the month's full list). Both apps draw it from here, so the Fold and the Mac match.
 */
enum class MoneyIcon {
    CART, FORK, CUP, TAKEAWAY, TRAIN, FUEL, BILL, REPEAT, BAG, SHIRT, HOME, HEART, TICKET, PLANE, KID, GIFT, CASH, PERCENT,
    DOTS, IN, MOVE,
}

/** How a line reads: [QUIET] plain, [GOOD] under usual (green), [OVER] over usual (lit). */
enum class MoneyTone { QUIET, GOOD, OVER }

/** One slice of the ring: [start] and [sweep] as fractions of the circle (0–1); [tone] 0–6 a colour, [MoneySpending.REST] quiet. */
data class MoneyRingSlice(val key: String, val label: String, val start: Float, val sweep: Float, val tone: Int)

/** The ring's middle: [top] ("Spent so far"), [big] ("£1,840"), [sub] ("£220 under usual by the 24th") and its tone. */
data class MoneyRingCentre(val top: String, val big: String, val sub: String?, val tone: MoneyTone, val spoken: String)

/** A category row: [pct] ("23%"), [bar] its length against the biggest category (0–1), [note] against usual. */
data class MoneySpendRow(
    val key: String, val label: String, val amount: String, val pct: String, val bar: Float, val note: String,
    val noteTone: MoneyTone, val tone: Int, val icon: MoneyIcon, val spoken: String,
)

/** One of the three tiles under the ring: "Came in £3,200" (lit), "Bills to come £410", "After bills £540" (or "Left £950" with no payday found). */
data class MoneyTile(val label: String, val value: String, val lit: Boolean)

/** A day of the latest payments: [label] ("Today", "Yesterday", "Fri 23 Oct"), [total] the whole day's money out ("−£48.20"), else its money in ("+£3,200"), null only for £0 lines. */
data class MoneyPayDay(val label: String, val total: String?, val rows: List<MoneyTxnRow>)

/** The Spending tab's new look ([MoneySpending.view]). [seeAll] ("See all 42 ›") when the month has more than the latest. */
data class MoneySpendingView(
    val centre: MoneyRingCentre, val slices: List<MoneyRingSlice>, val rows: List<MoneySpendRow>, val tiles: List<MoneyTile>,
    val latest: List<MoneyPayDay>, val seeAll: String?,
    /** Needs and wants: the month as two lines for the "Needs vs wants" view chip ([MoneyNeeds.shown]); null with nothing spent. */
    val needs: MoneyNeedsView? = null,
)

/** A spend category's month for [MoneySpending.view]: its pence out, the note and whether it's over or under usual. */
data class MoneySpendCat(
    val category: MoneyCategory, val pence: Long, val line: String, val over: Boolean, val under: Boolean,
    /** One of his own categories ([MoneyOwnCategories]): its name, icon and colour instead of [category]'s (which is Other). */
    val own: MoneyOwnCategory? = null,
) {
    val key: String get() = own?.key ?: category.key
    val label: String get() = own?.name ?: category.label
    /** Other is always quiet, as is one of his own he hid from the ring (slice 3); the rest of his never are. */
    val quiet: Boolean get() = if (own != null) own.hidden else category == MoneyCategory.OTHER
    /** Ties go in the usual order, his own after the built-in ones. */
    val order: Int get() = if (own != null) MoneyCategory.entries.size else category.ordinal
}

/** A payment for [MoneySpending.view]: its row, day and signed pence (newest first). */
data class MoneySpendTxn(val row: MoneyTxnRow, val day: Long, val pence: Long)

object MoneySpending {
    /** Colours in the ring before the rest share one quiet slice. */
    const val TONES = 7
    /** The quiet tone: the rest past [TONES], and Other always. */
    const val REST = 7
    const val REST_KEY = "rest"
    const val REST_LABEL = "Everything else"
    /** Category rows shown before "All". */
    const val FOLDED_ROWS = 5
    /** Payments under "Latest payments". */
    const val LATEST = 5
    const val LATEST_HEAD = "LATEST PAYMENTS"
    const val TILE_BILLS = "Bills to come"
    const val TILE_LEFT = "Left"
    /** A32: the month's in less out less the bills still to come before payday. */
    const val TILE_AFTER_BILLS = "After bills"
    const val FEWER = "Fewer"
    const val SEE_ALL_CLOSE = "Latest only"

    /** A category's icon (the mockup's set; the Mac uses the nearest system symbol). */
    fun icon(key: String): MoneyIcon = when (MoneyCategory.of(key)) {
        MoneyCategory.GROCERIES -> MoneyIcon.CART
        MoneyCategory.EATING_OUT -> MoneyIcon.FORK
        MoneyCategory.COFFEE -> MoneyIcon.CUP
        MoneyCategory.TAKEAWAY -> MoneyIcon.TAKEAWAY
        MoneyCategory.TRANSPORT -> MoneyIcon.TRAIN
        MoneyCategory.FUEL -> MoneyIcon.FUEL
        MoneyCategory.BILLS -> MoneyIcon.BILL
        MoneyCategory.SUBSCRIPTIONS -> MoneyIcon.REPEAT
        MoneyCategory.SHOPPING -> MoneyIcon.BAG
        MoneyCategory.CLOTHES -> MoneyIcon.SHIRT
        MoneyCategory.HOME -> MoneyIcon.HOME
        MoneyCategory.HEALTH -> MoneyIcon.HEART
        MoneyCategory.FUN -> MoneyIcon.TICKET
        MoneyCategory.TRAVEL -> MoneyIcon.PLANE
        MoneyCategory.KIDS -> MoneyIcon.KID
        MoneyCategory.GIVING -> MoneyIcon.GIFT
        MoneyCategory.CASH -> MoneyIcon.CASH
        MoneyCategory.FEES -> MoneyIcon.PERCENT
        MoneyCategory.INCOME -> MoneyIcon.IN
        MoneyCategory.TRANSFERS -> MoneyIcon.MOVE
        MoneyCategory.OTHER, null -> MoneyIcon.DOTS
    }

    /**
     * Week 7 A5 (g2a 6): a built-in category's own colour, so Coffee is the same colour this month and next, on the cover
     * and in the review, whatever its rank. Colours used to go to the biggest categories in turn, so a category changed
     * colour whenever the order did. The common ones each have a colour of their own; rarer ones share a home with one
     * they seldom sit beside, and [tones] moves the later one on when both show.
     */
    fun homeTone(category: MoneyCategory?): Int = when (category) {
        MoneyCategory.SHOPPING, MoneyCategory.CLOTHES, MoneyCategory.GIVING -> 0
        MoneyCategory.BILLS, MoneyCategory.HOME, MoneyCategory.FEES -> 1
        MoneyCategory.EATING_OUT, MoneyCategory.TAKEAWAY -> 2
        MoneyCategory.GROCERIES, MoneyCategory.HEALTH -> 3
        MoneyCategory.COFFEE, MoneyCategory.KIDS, MoneyCategory.CASH -> 4
        MoneyCategory.SUBSCRIPTIONS, MoneyCategory.FUN -> 5
        MoneyCategory.TRANSPORT, MoneyCategory.FUEL, MoneyCategory.TRAVEL -> 6
        else -> REST
    }

    /**
     * Each category's tone for the month, [sorted] biggest first. Other is always quiet, as is one of his he hid; his own
     * wear the colour he picked. The biggest built-in ones that fit the colours left get one (the rest share the quiet
     * "Everything else"), each its [homeTone]; when two want the same, the one earlier in the usual category order keeps
     * it and the other takes the next free colour, so a colour depends on which categories show, never on their order,
     * and two slices never share one.
     */
    fun tones(sorted: List<MoneySpendCat>): Map<String, Int> {
        val tones = HashMap<String, Int>()
        val taken = HashSet<Int>()
        sorted.forEach { c ->
            val o = c.own
            when {
                c.quiet -> tones[c.key] = REST
                o != null -> { tones[c.key] = o.tone; taken += o.tone }
            }
        }
        val builtIn = sorted.filter { !it.quiet && it.own == null }
        val coloured = builtIn.take((TONES - taken.size).coerceAtLeast(0))
        coloured.sortedBy { it.category.ordinal }.forEach { c ->
            val home = homeTone(c.category).takeIf { it < TONES } ?: 0
            val tone = (0 until TONES).map { (home + it) % TONES }.firstOrNull { it !in taken } ?: REST
            tones[c.key] = tone
            if (tone != REST) taken += tone
        }
        builtIn.drop(coloured.size).forEach { tones[it.key] = REST }
        return tones
    }

    /** "All 9 ›" folded, [FEWER] open; null when every row already shows. */
    fun allLabel(rows: Int, open: Boolean): String? = when {
        rows <= FOLDED_ROWS -> null
        open -> FEWER
        else -> "All $rows ›"
    }

    /** The rows shown: the top [FOLDED_ROWS] until "All" opens them. */
    fun shownRows(v: MoneySpendingView, open: Boolean): List<MoneySpendRow> = if (open) v.rows else v.rows.take(FOLDED_ROWS)

    /** The middle with category [key] picked: its name, amount and share of the month; the month's total when none or gone. */
    fun focus(v: MoneySpendingView, key: String?): MoneyRingCentre {
        val r = v.rows.firstOrNull { it.key == key } ?: return v.centre
        val share = "${r.pct} of spending"
        return MoneyRingCentre(r.label, r.amount, share, MoneyTone.QUIET, "${r.label}, ${r.amount}, $share")
    }

    /** Whether slice [s] is drawn full (nothing picked, or it's the picked one) or faded. */
    fun lit(s: MoneyRingSlice, focus: String?, v: MoneySpendingView): Boolean {
        if (focus == null || v.rows.none { it.key == focus }) return true
        if (s.key == focus) return true
        // A category folded into the rest lights the rest's slice.
        return s.key == REST_KEY && v.slices.none { it.key == focus }
    }

    /** The tone a payment's chip wears: its category's colour this month, else quiet. */
    fun txnTone(v: MoneySpendingView, category: String): Int = v.rows.firstOrNull { it.key == category }?.tone ?: REST

    /** The icon a payment's chip wears: its row's (so his own categories show theirs), else the category's. */
    fun txnIcon(v: MoneySpendingView?, category: String): MoneyIcon = v?.rows?.firstOrNull { it.key == category }?.icon ?: icon(category)

    /**
     * The view. [partial] while the month is this month ([dayOfMonth] of [daysInMonth] gone); [avgTotal] the usual
     * month's spending (null with nothing to compare) named [usual] ("usual", or "September" with one month before);
     * [toGoPence] from Until payday (this month only), [leftPence] the month's in less out; [txns] newest first, [allTxns] the month's count,
     * [dayPence] every payment of the month as day to signed pence, for the day headers' figures (null: [txns]).
     */
    fun view(
        partial: Boolean, monthName: String, spentPence: Long, incomePence: Long, cats: List<MoneySpendCat>,
        avgTotal: Long?, usual: String, dayOfMonth: Int, daysInMonth: Int, toGoPence: Long?, leftPence: Long?,
        txns: List<MoneySpendTxn>, allTxns: Int, today: Long, dayPence: List<Pair<Long, Long>>? = null,
        paceAgainst: Long? = null, rowsDiff: Long? = null,
    ): MoneySpendingView {
        val spent = spentPence.coerceAtLeast(0)
        val sorted = cats.filter { it.pence > 0 }.sortedWith(compareByDescending<MoneySpendCat> { it.pence }.thenBy { it.order }.thenBy { it.label })
        val tones = tones(sorted)
        val slices = ArrayList<MoneyRingSlice>()
        var at = 0f
        var restSweep = 0f
        sorted.forEach { c ->
            val sweep = if (spent > 0) (c.pence.toFloat() / spent).coerceIn(0f, 1f) else 0f
            val tone = tones.getValue(c.key)
            if (tone == REST && !c.quiet) restSweep += sweep
            else { slices += MoneyRingSlice(c.key, c.label, at, sweep, tone); at += sweep }
        }
        if (restSweep > 0f) slices += MoneyRingSlice(REST_KEY, REST_LABEL, at, restSweep, REST)
        val biggest = sorted.firstOrNull()?.pence ?: 0L
        val rows = sorted.map { c ->
            val share = if (spent > 0) c.pence.toDouble() / spent else 0.0
            val pct = pct(share)
            val tone = when { c.over -> MoneyTone.OVER; c.under -> MoneyTone.GOOD; else -> MoneyTone.QUIET }
            MoneySpendRow(
                c.key, c.label, MoneyRules.fmt(c.pence), pct,
                if (biggest > 0) (c.pence.toFloat() / biggest).coerceIn(0.02f, 1f) else 0f, c.line, tone,
                tones.getValue(c.key), c.own?.icon ?: icon(c.key), "${c.label}, ${MoneyRules.fmt(c.pence)}, $pct of spending, ${c.line}",
            )
        }
        val centre = centre(partial, monthName, spent, avgTotal, usual, dayOfMonth, daysInMonth, paceAgainst, rowsDiff)
        val tiles = buildList {
            add(MoneyTile("Came in", whole(incomePence.coerceAtLeast(0)), lit = incomePence > 0))
            val toGo = toGoPence?.coerceAtLeast(0)
            toGo?.let { add(MoneyTile(TILE_BILLS, whole(it), lit = false)) }
            // Walk-through 2026-11-08 A32: "Left £1,942" (in − spent) beside "Bills to come £142" read as if the bills
            // were already out of it. With the bills shown, the third tile takes them off too and says so.
            leftPence?.let { left ->
                val net = if (toGo != null) left - toGo else left
                add(MoneyTile(if (toGo != null) TILE_AFTER_BILLS else TILE_LEFT, if (net < 0) "−" + whole(-net) else whole(net), lit = false))
            }
        }
        val latest = days(txns.take(LATEST), today, dayPence ?: txns.map { it.day to it.pence })
        val seeAll = if (allTxns > LATEST) "See all $allTxns ›" else null
        return MoneySpendingView(centre, slices, rows, tiles, latest, seeAll)
    }

    /**
     * The latest payments by day, newest first: "Today", "Yesterday", else "Fri 23 Oct", each with the day's figure.
     * Walk-through 2026-11-08 A32: one header carried a total and the next none (a day with only money in), and the last
     * day's total counted only the payments shown. Now every header has one, from [whole] (every payment of the month as
     * day to signed pence, default [txns]): the day's money out ("−£48.20"), or with nothing out, its money in ("+£3,200").
     */
    fun days(txns: List<MoneySpendTxn>, today: Long, whole: List<Pair<Long, Long>> = txns.map { it.day to it.pence }): List<MoneyPayDay> {
        val byDay = whole.groupBy({ it.first }, { it.second })
        val out = ArrayList<MoneyPayDay>()
        txns.groupBy { it.day }.entries.sortedByDescending { it.key }.forEach { (day, ts) ->
            val label = when (day) {
                today -> "Today"
                today - 1 -> "Yesterday"
                else -> CivilDate.shortLabel(day)
            }
            out += MoneyPayDay(label, dayFigure(byDay[day] ?: ts.map { it.pence }), ts.map { it.row })
        }
        return out
    }

    /** A day's header figure: its money out, else its money in, else null (only £0 lines). */
    fun dayFigure(pence: List<Long>): String? {
        val outP = pence.filter { it < 0 }.sumOf { -it }
        val inP = pence.filter { it > 0 }.sum()
        return when {
            outP > 0 -> "−" + MoneyRules.fmt(outP)
            inP > 0 -> "+" + MoneyRules.fmt(inP)
            else -> null
        }
    }

    /** "23%", "<1%" for a sliver. */
    fun pct(share: Double): String {
        val p = (share * 100).roundToLong()
        return if (p == 0L && share > 0) "<1%" else "$p%"
    }

    /** The ring's middle before this month's rows compare (week 7 A5). */
    const val TOO_EARLY = "too early to compare"

    /** Whole pounds for the headline figures ("£1,840"). */
    fun whole(pence: Long): String = MoneyRules.fmt((pence / 100.0).roundToLong() * 100)

    /**
     * The middle with nothing picked. This month compares with the usual month's pace by today ("£220 under usual by the
     * 24th", each category's own pace, [paceAgainst], when given); a finished month with the usual month ("£140 under usual"). Within [MoneyRules.OVER_MIN_PENCE] is "about usual".
     */
    fun centre(
        partial: Boolean, monthName: String, spent: Long, avgTotal: Long?, usual: String, dayOfMonth: Int, daysInMonth: Int,
        paceAgainst: Long? = null, rowsDiff: Long? = null,
    ): MoneyRingCentre {
        val top = if (partial) "Spent so far" else "Spent in $monthName"
        val big = whole(spent)
        if (avgTotal == null || avgTotal <= 0) return MoneyRingCentre(top, big, null, MoneyTone.QUIET, "$top, $big")
        // Week 6 A4: this month's pace is the categories' own ([MoneySpendNote.paceAgainst]) when given, so the middle
        // agrees with the rows under it; a straight pro-rata of the usual month only without them.
        val against = if (partial) paceAgainst ?: avgTotal * dayOfMonth.coerceIn(1, daysInMonth) / daysInMonth.coerceAtLeast(1) else avgTotal
        val by = if (partial) " by the ${ordinal(dayOfMonth)}" else ""
        // Week 7 A5: with the rows' own figures ([MoneySpendNote.shownDiff], summed) the middle says their sum, and
        // before the rows compare at all it says it's too early rather than a figure no row backs.
        if (rowsDiff != null && MoneySpendNote.tooEarly(partial, dayOfMonth)) {
            return MoneyRingCentre(top, big, TOO_EARLY, MoneyTone.QUIET, "$top, $big, $TOO_EARLY")
        }
        val diff = rowsDiff ?: (spent - against)
        val (sub, tone) = when {
            diff >= MoneyRules.OVER_MIN_PENCE -> "${whole(diff)} over $usual$by" to MoneyTone.OVER
            -diff >= MoneyRules.OVER_MIN_PENCE -> "${whole(-diff)} under $usual$by" to MoneyTone.GOOD
            else -> "about $usual$by" to MoneyTone.QUIET
        }
        return MoneyRingCentre(top, big, sub, tone, "$top, $big, $sub")
    }

    /**
     * Walk-through 2026-11-22 A12 (Money's donut): "£91 over September by the 21st" was wider than the ring's hole, so
     * its "£" and "t" sat on the ring. The middle's lines are now no wider than the hole's chord at the block's lower
     * edge, less [RING_TEXT_MARGIN] each side, so a long line wraps inside the hole ("£91 over September / by the
     * 21st"). The Fold's ring is [RING_DP] across with an [RING_BAND_DP] band [RING_INSET_DP] in from its edge; the Mac's
     * is [MAC_RING_DP] with a [MAC_RING_BAND_DP] band centred on its edge.
     */
    const val RING_DP = 236.0
    const val RING_BAND_DP = 18.0
    const val RING_INSET_DP = 2.0
    const val MAC_RING_DP = 200.0
    const val MAC_RING_BAND_DP = 16.0
    const val RING_TEXT_MARGIN = 8.0

    /** Half the height of the middle's block with a two-line [MoneyRingCentre.sub] (top, figure, two lines, two gaps). */
    const val RING_TEXT_HALF_HEIGHT = 50.0
    const val MAC_RING_TEXT_HALF_HEIGHT = 40.0

    /** The Fold's hole: from the middle to the band's inner edge. */
    val ringHole: Double get() = RING_DP / 2 - RING_INSET_DP - RING_BAND_DP

    /** The Mac's hole: its band is stroked on the circle's edge, so half of it sits inside. */
    val macRingHole: Double get() = MAC_RING_DP / 2 - MAC_RING_BAND_DP / 2

    /** The widest a line in the middle may be: the hole's chord [halfHeight] from the middle, less the margin each side. */
    fun ringTextWidth(hole: Double, halfHeight: Double, margin: Double = RING_TEXT_MARGIN): Double {
        val h = halfHeight.coerceIn(0.0, hole)
        return (2 * sqrt(hole * hole - h * h) - 2 * margin).coerceAtLeast(0.0)
    }

    /** The Fold's middle, in dp (whole, rounded down). */
    val ringTextDp: Int get() = ringTextWidth(ringHole, RING_TEXT_HALF_HEIGHT).toInt()

    /** The Mac's middle, in points. */
    val macRingTextPt: Int get() = ringTextWidth(macRingHole, MAC_RING_TEXT_HALF_HEIGHT).toInt()

    /** 1st, 2nd, 3rd, 4th … 11th, 12th, 13th … 21st, 22nd, 23rd, 24th … 31st. */
    fun ordinal(n: Int): String {
        val suffix = if (n % 100 in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }
        return "$n$suffix"
    }
}
