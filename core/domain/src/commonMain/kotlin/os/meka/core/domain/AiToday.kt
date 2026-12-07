package os.meka.core.domain

/** One AI feature's calls on the household's day, as MEKA's server counted them ("ask.talk" · 6 · 4,200 µ$). */
data class AiDayUse(val feature: String, val calls: Long, val microUsd: Long)

/**
 * Activity's daily count of MEKA's AI (build plan V1, MEKA as the default assistant: "each turn is one AI call
 * (pennies), inside the cap; show a daily count in Activity"). Non-AI, pure.
 *
 * "MEKA's AI today · Talk 6 · Ask 2 · Messages 4 · 3¢": Talk's spoken answers first, then typed questions, then what
 * MEKA read for Meka (messages, groups' gists, callers' messages checked for spam, emails sorted), then anything else, and what the
 * day cost at list price (Navilife's voice too, "Voice 12" clips). Nothing asked today → no line.
 */
object AiTodayRules {
    const val PREFIX = "Navilife's AI today"

    /**
     * Navilife's own voice (Amazon Polly) counted in the same budget (voice completeness, 2026-10-19): the server meters
     * each clip as "voice.polly" at Polly's list price, so Settings and Activity show it as **Voice** (clips, not calls).
     */
    const val VOICE_PREFIX = "voice."

    /** The groups, in the order they are said, and the server's feature names they gather. */
    enum class Group(val label: String) { TALK("Talk"), ASK("Ask"), CHAT("Chat"), BRIEF("Brief"), MESSAGES("Messages"), CALLS("Calls"), MAIL("Mail"), VOICE("Voice"), OTHER("Other") }

    fun groupOf(feature: String): Group = when {
        feature == "ask.talk" -> Group.TALK
        feature == "ask" -> Group.ASK
        // The companion (slice 1): open conversation, spoken or typed, on the larger model.
        feature == CompanionRules.FEATURE -> Group.CHAT
        // Hello slice 4: the fresh openers Obi writes for his hello, once a week at most.
        feature == HelloFreshRules.FEATURE -> Group.CHAT
        feature == "ask.brief" -> Group.BRIEF
        feature == "extract.message" || feature == "triage.message" || feature.startsWith("digest.") ||
            feature.startsWith("messages.") -> Group.MESSAGES
        feature == "extract.callscam" -> Group.CALLS
        feature.startsWith("mail.") -> Group.MAIL
        feature.startsWith(VOICE_PREFIX) -> Group.VOICE
        else -> Group.OTHER
    }

    fun line(today: List<AiDayUse>): String? = line(today, null)

    /** [line] with the server's day rate: the day's cost in pounds ([AiMoney]). */
    fun line(today: List<AiDayUse>, gbpPerUsdMicros: Long?): String? {
        val used = today.filter { it.calls > 0 }
        if (used.isEmpty()) return null
        val parts = Group.entries.mapNotNull { g ->
            used.filter { groupOf(it.feature) == g }.takeIf { it.isNotEmpty() }?.let { rows -> "${g.label} ${rows.sumOf { it.calls }}" }
        }
        return (listOf(PREFIX) + parts + cost(used.sumOf { it.microUsd }, gbpPerUsdMicros)).joinToString(" · ")
    }

    /**
     * List price of the day: "under 1¢" below a cent, "3¢" (rounded) below a dollar, else "$1.20"; with the server's
     * [gbpPerUsdMicros], in pounds as [AiMoney.small] says it ("under 1p", "3p", "£1.20").
     */
    fun cost(microUsd: Long): String = cost(microUsd, null)

    fun cost(microUsd: Long, gbpPerUsdMicros: Long?): String {
        val m = microUsd.coerceAtLeast(0)
        if (AiMoney.rateOk(gbpPerUsdMicros)) {
            val microGbp = m * gbpPerUsdMicros!! / 1_000_000
            return AiMoney.smallPence((microGbp + 5_000) / 10_000, under = microGbp < 10_000)
        }
        return when {
            m < 10_000 -> "under 1¢"
            m < 995_000 -> "${(m + 5_000) / 10_000}¢"
            else -> AskRules.dollars((m + 5_000) / 10_000)
        }
    }
}

/** One AI feature's calls and cost (whole cents) this month, as Navilife's server metered them. */
data class AiMonthUse(val feature: String, val calls: Long, val cents: Long)

/** One row of the month's spend: "Mail" · "340 calls · 85¢" with its [share] of the month (0–1) for a thin bar. */
data class AiSpendLine(val label: String, val detail: String, val share: Float)

/**
 * Settings → Navilife's AI, unfolded (build plan V1, AI layer completeness: "per-feature spend in Settings"): the month's
 * calls and cost by what they were for, in [AiTodayRules]' groups, the costliest first ("Mail · 340 calls · 85¢",
 * "Talk · 120 calls · $1.20"). Non-AI, pure; nothing is stored on the device.
 */
object AiSpendRules {
    /**
     * Health and Settings when Anthropic refuses the key itself (revoked, expired or not allowed to use the API). Found
     * and fixing week 6, A18 (g5a 2): it read "make a new key in Anthropic's Console and paste it into Secrets
     * Manager", an instruction for the developer on the page; it now says what happened in plain words and where the
     * steps already are (the "Renew Navilife's AI key" renewal in Lists, [OwnKeys.AI]).
     */
    const val REFUSED_LINE = "Not answering · its key stopped working · how to renew it is in Lists → Renewals"

    /** The last row when the month's whole spend is more than its features add up to (walk-through A5, 2026-10-30). */
    const val UNSPLIT = "Not split by feature"

    /**
     * [spentCents]: the month's whole spend as the heading says it. When it is more than the rows add up to (spend the
     * server metered before it split by feature, or under a cent per feature), the rest is its own last row,
     * "Not split by feature · $15.48", so the rows always add up to the heading.
     */
    fun lines(month: List<AiMonthUse>, spentCents: Long? = null): List<AiSpendLine> = lines(month, spentCents, null)

    /** [lines] with the server's day rate: each cost in pounds ([AiMoney]). */
    fun lines(month: List<AiMonthUse>, spentCents: Long?, gbpPerUsdMicros: Long?): List<AiSpendLine> {
        val used = month.filter { it.calls > 0 || it.cents > 0 }
        if (used.isEmpty()) return emptyList()
        val split = used.sumOf { it.cents }
        val rest = (spentCents ?: 0L) - split
        val total = if (rest > 0) split + rest else split
        val rows = used.groupBy { AiTodayRules.groupOf(it.feature) }
            .map { (g, rows) -> Triple(g, rows.sumOf { it.calls }, rows.sumOf { it.cents }) }
            .sortedWith(compareByDescending<Triple<AiTodayRules.Group, Long, Long>> { it.third }.thenByDescending { it.second }.thenBy { it.first.ordinal })
        val cents = rows.map { it.third } + listOfNotNull(rest.takeIf { it > 0 })
        // In pounds each row is its share of the whole month's pence, so the rows still add up to the heading.
        val said: List<String> = if (AiMoney.rateOk(gbpPerUsdMicros)) {
            AiMoney.share(cents, gbpPerUsdMicros!!).mapIndexed { i, p -> AiMoney.smallPence(p, under = cents[i] <= 0) }
        } else cents.map { cost(it, null) }
        val out = rows.mapIndexed { i, (g, calls, c) ->
            val unit = if (g == AiTodayRules.Group.VOICE) "clip" else "call"
            // Found and fixing week 7, A12 (g9 3): a busy month's counts read "1,640 calls", grouped like its pounds.
            val n = if (calls == 1L) "1 $unit" else "${SpeechRules.grouped(calls)} ${unit}s"
            AiSpendLine(g.label, "$n · ${said[i]}", if (total > 0) (c.toFloat() / total).coerceIn(0f, 1f) else 0f)
        }
        return if (rest > 0) out + AiSpendLine(UNSPLIT, said.last(), (rest.toFloat() / total).coerceIn(0f, 1f)) else out
    }

    /** "under 1¢" for nothing metered, "85¢" below a dollar, else "$1.20"; with [gbpPerUsdMicros], "under 1p", "68p", "£1.20". */
    fun cost(cents: Long): String = cost(cents, null)

    fun cost(cents: Long, gbpPerUsdMicros: Long?): String = when {
        AiMoney.rateOk(gbpPerUsdMicros) -> AiMoney.small(cents, gbpPerUsdMicros)
        cents <= 0 -> "under 1¢"
        cents < 100 -> "$cents¢"
        else -> AskRules.dollars(cents)
    }

    /**
     * The unfolded row's heading line: "This month by feature · $2.05 in all"; with [lines] built from the same total, the
     * rows add up to it. Found and fixing week 4, A16: when the status line over it already says the month's spend
     * ("On · $2.05 of $20 this month", [said]), the heading is "This month by feature" alone, so $2.05 isn't said twice.
     */
    fun heading(lines: List<AiSpendLine>, spentCents: Long?, said: Boolean = false): String? = heading(lines, spentCents, said, null)

    fun heading(lines: List<AiSpendLine>, spentCents: Long?, said: Boolean, gbpPerUsdMicros: Long?): String? =
        heading(lines, spentCents, said, gbpPerUsdMicros, null)

    /**
     * Found and fixing week 6, A18 (g5a 2): when the line over it doesn't say the month (a refused key), the heading
     * keeps the month's cap with it, "This month by feature · £14.46 of £15.80", not "£14.46 in all" with no cap.
     */
    fun heading(lines: List<AiSpendLine>, spentCents: Long?, said: Boolean, gbpPerUsdMicros: Long?, budgetCents: Long?): String? {
        if (lines.isEmpty()) return null
        val total = spentCents?.takeIf { !said }?.let { spent ->
            if (budgetCents != null && budgetCents > 0) "${AiMoney.of(spent, gbpPerUsdMicros)} of ${AiMoney.of(budgetCents, gbpPerUsdMicros)}"
            else "${cost(spent, gbpPerUsdMicros)} in all"
        }
        return listOfNotNull("This month by feature", total).joinToString(" · ")
    }
}

/**
 * Found and fixing week 5, A19 (g5a 5): Navilife's AI said its month in dollars ("On · $2.05 of $20 this month") while
 * Obi's voice Live said its own in pounds ("£2.10 of £5 this month"), two currencies for the same AI. Anthropic bills
 * in dollars, so the server still meters in dollars; it now sends the day's pounds-per-dollar rate (the same one Live
 * turns its dollars into pence with) and every AI amount is said in pounds. With no rate (an older server) the
 * amounts stay in dollars, as before, never a guessed rate. Non-AI, pure.
 */
object AiMoney {
    /** A believable pounds-per-dollar × 1,000,000 (the ECB's daily rate's own bounds). */
    fun rateOk(gbpPerUsdMicros: Long?): Boolean = gbpPerUsdMicros != null && gbpPerUsdMicros in 300_000L..2_000_000L

    /** Whole cents → whole pence at [gbpPerUsdMicros], rounded to the nearest penny. */
    fun pence(cents: Long, gbpPerUsdMicros: Long): Long = (cents.coerceAtLeast(0) * gbpPerUsdMicros + 500_000) / 1_000_000

    /**
     * Whole cents → whole pence for each of [cents], largest remainder first, so they add up to [pence] of their sum:
     * rows said in pounds still add up to the month said in pounds.
     */
    fun share(cents: List<Long>, gbpPerUsdMicros: Long): List<Long> {
        val raw = cents.map { it.coerceAtLeast(0) * gbpPerUsdMicros }
        val floor = raw.map { it / 1_000_000 }.toMutableList()
        var left = pence(cents.sumOf { it.coerceAtLeast(0) }, gbpPerUsdMicros) - floor.sum()
        raw.indices.sortedByDescending { raw[it] % 1_000_000 }.forEach { i -> if (left > 0) { floor[i] += 1; left-- } }
        return floor
    }

    /** Pence → "£1.64"; whole pounds → "£16". */
    fun pounds(pence: Long): String {
        val p = pence.coerceAtLeast(0)
        return if (p % 100 == 0L) "£${p / 100}" else "£${p / 100}.${(p % 100).toString().padStart(2, '0')}"
    }

    /** A whole amount (the month's spend and its cap): "£1.64", "£16" with a rate, else "$2.05", "$20". */
    fun of(cents: Long, gbpPerUsdMicros: Long?): String =
        if (rateOk(gbpPerUsdMicros)) pounds(pence(cents, gbpPerUsdMicros!!)) else AskRules.dollars(cents)

    /** A small amount (a feature's month): "under 1p" for nothing metered, "68p" below a pound, else "£1.20". */
    fun small(cents: Long, gbpPerUsdMicros: Long?): String {
        if (!rateOk(gbpPerUsdMicros)) return AiSpendRules.cost(cents, null)
        return if (cents <= 0) "under 1p" else smallPence(pence(cents, gbpPerUsdMicros!!), under = false)
    }

    /** Pence → "under 1p" (none, or [under] a penny before rounding), "68p" below a pound, else "£1.20". */
    fun smallPence(pence: Long, under: Boolean): String = when {
        pence <= 0 || under -> "under 1p"
        pence < 100 -> "${pence}p"
        else -> pounds(pence)
    }
}
