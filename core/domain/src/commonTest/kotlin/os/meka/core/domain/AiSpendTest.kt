package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AiSpendTest {
    @Test
    fun theMonthIsGroupedByWhatItWasForCostliestFirst() {
        val lines = AiSpendRules.lines(
            listOf(
                AiMonthUse("ask.talk", 40, 120), AiMonthUse("ask", 10, 30),
                AiMonthUse("mail.sort", 300, 60), AiMonthUse("mail.draft", 40, 25),
                AiMonthUse("extract.message", 1, 0), AiMonthUse("unused", 0, 0),
            ),
        )
        assertEquals(listOf("Talk", "Mail", "Ask", "Messages"), lines.map { it.label })
        assertEquals(listOf("40 calls · $1.20", "340 calls · 85¢", "10 calls · 30¢", "1 call · under 1¢"), lines.map { it.detail })
        assertEquals(120f / 235f, lines[0].share)
        assertEquals(0f, lines[3].share)
    }

    @Test
    fun nothingUsedShowsNothing() {
        assertTrue(AiSpendRules.lines(emptyList()).isEmpty())
        assertTrue(AiSpendRules.lines(listOf(AiMonthUse("ask", 0, 0))).isEmpty())
        assertNull(AiSpendRules.heading(emptyList(), 0))
        assertEquals("under 1¢", AiSpendRules.cost(0))
        assertEquals("$20", AiSpendRules.cost(2000))
    }

    @Test
    fun theStatusCarriesTheMonthAndARefusedKey() {
        val month = listOf(AiMonthUse("ask.talk", 40, 120), AiMonthUse("ask", 10, 85))
        val on = AskRules.statusView("on", null, 205, 2000, "ok", month)
        assertEquals("On · $2.05 of $20 this month", on.line)
        // A16: the line above already says $2.05, so the heading doesn't again.
        assertEquals("This month by feature", on.spendHeading)
        assertEquals("This month by feature · $2.05 in all", AiSpendRules.heading(on.spend, 205))
        assertEquals(listOf("Talk", "Ask"), on.spend.map { it.label })
        assertFalse(on.refused)

        val refused = AskRules.statusView("failing", "Anthropic refused the key", 205, 2000, "ok", month, keyRefused = true)
        assertTrue(refused.refused && refused.lit)
        assertEquals(AiSpendRules.REFUSED_LINE, refused.line)
        assertEquals(2, refused.spend.size)
        // With no key at all it's simply off, never "refused".
        assertFalse(AskRules.statusView("off", "No AI key set", 0, 2000, "ok", keyRefused = true).refused)
        // An older server: the line is as before and nothing unfolds.
        assertEquals(AiStatusView("On · $1.20 of $20 this month", lit = false, canAsk = true), AskRules.statusView("on", null, 120, 2000, "ok"))
    }

    @Test
    fun navilifesVoiceIsCountedAsClips() {
        val month = listOf(AiMonthUse("ask.talk", 40, 120), AiMonthUse("voice.polly", 300, 60), AiMonthUse("voice.polly", 1, 0))
        val lines = AiSpendRules.lines(month)
        assertEquals(listOf("Talk", "Voice"), lines.map { it.label })
        assertEquals("301 clips · 60¢", lines[1].detail)
        assertEquals("1 clip · under 1¢", AiSpendRules.lines(listOf(AiMonthUse("voice.polly", 1, 0))).single().detail)
        assertEquals(AiTodayRules.Group.VOICE, AiTodayRules.groupOf("voice.polly"))
        assertEquals(
            "Navilife's AI today · Talk 3 · Voice 12 · 1¢",
            AiTodayRules.line(listOf(AiDayUse("voice.polly", 12, 4_000), AiDayUse("ask.talk", 3, 6_000))),
        )
    }

    @Test
    fun theRowsAlwaysAddUpToTheHeading() {
        // Walk-through A5: "$18.30 in all" over rows worth $2.82.
        val month = listOf(AiMonthUse("ask.talk", 40, 182), AiMonthUse("mail.sort", 300, 100))
        val view = AskRules.statusView("on", null, 1830, 2000, "ok", month)
        assertEquals("This month by feature", view.spendHeading)
        assertEquals("This month by feature · $18.30 in all", AiSpendRules.heading(view.spend, 1830))
        // A refused key's line doesn't say the spend, so its heading does, with the month's cap (week 6, A18).
        val refused = AskRules.statusView("failing", "x", 1830, 2000, "ok", month, keyRefused = true)
        assertEquals("This month by feature · $18.30 of $20", refused.spendHeading)
        assertEquals(AiSpendRules.REFUSED_LINE, refused.line)
        assertEquals("This month by feature · £14.46 of £15.80", AskRules.statusView("on", null, 1830, 2000, "ok", month, true, 790_000L).spendHeading)
        // Plain words, no developer steps on the page: the steps live in the AI key's renewal in Lists.
        listOf("Secrets Manager", "Console", "Anthropic").forEach { assertFalse(it in AiSpendRules.REFUSED_LINE, it) }
        assertTrue("Renewals" in AiSpendRules.REFUSED_LINE)
        assertEquals(listOf("Talk", "Mail", AiSpendRules.UNSPLIT), view.spend.map { it.label })
        assertEquals("$15.48", view.spend.last().detail)
        assertEquals(1548f / 1830f, view.spend.last().share)
        assertEquals(182f / 1830f, view.spend.first().share)
        // When the rows already add up (or the server sends no total), there's no extra row.
        assertEquals(listOf("Talk", "Mail"), AskRules.statusView("on", null, 282, 2000, "ok", month).spend.map { it.label })
        assertEquals(listOf("Talk", "Mail"), AiSpendRules.lines(month).map { it.label })
        // A total under what the rows say (rounding) never makes a negative row.
        assertEquals(2, AiSpendRules.lines(month, 280).size)
    }

    /**
     * Found and fixing week 5, A19 (g5a 5): the AI page said "$2.05 of $20" while Obi's voice Live said "£2.10 of £5",
     * two currencies for the same AI. With the server's day rate every AI amount is in pounds, and still adds up.
     */
    @Test
    fun withTheDaysRateEveryAiAmountIsInPounds() {
        val rate = 790_000L // £0.79 a dollar
        val month = listOf(AiMonthUse("ask.talk", 120, 120), AiMonthUse("mail.triage", 340, 84), AiMonthUse("ask", 3, 1))
        val v = AskRules.statusView("on", null, spentCents = 205, budgetCents = 2_000, level = "ok", month = month, keyRefused = false, gbpPerUsdMicros = rate)
        assertEquals("On · £1.62 of £15.80 this month", v.line)
        assertFalse('$' in v.line + v.spend.joinToString { it.detail } + v.spendHeading.orEmpty())
        assertEquals(listOf("120 calls · 95p", "340 calls · 66p", "3 calls · 1p"), v.spend.map { it.detail })
        // The month's line already says £1.62, so the heading doesn't say it again.
        assertEquals("This month by feature", v.spendHeading)

        // The rows add up to the month in pounds (95p + 66p + 1p = £1.62); on a busy month too, each row its share of the pence.
        val busy = listOf(AiMonthUse("ask.talk", 120, 620), AiMonthUse("mail.triage", 340, 410), AiMonthUse("voice.polly", 412, 180),
            AiMonthUse("ask", 18, 140), AiMonthUse("ask.brief", 23, 160), AiMonthUse("extract.message", 96, 90),
            AiMonthUse("extract.callscam", 4, 30), AiMonthUse("handle.share", 1, 6))
        val lines = AiSpendRules.lines(busy, 1_830, rate)
        fun pence(s: String): Long = when {
            s.endsWith("under 1p") -> 0
            s.endsWith("p") -> s.substringAfterLast("· ").substringAfterLast(' ').removeSuffix("p").toLong()
            else -> s.substringAfterLast('£').let { t -> t.substringBefore('.').toLong() * 100 + (t.substringAfter('.', "0").padEnd(2, '0').toLong()) }
        }
        assertEquals(AiMoney.pence(1_830, rate), lines.sumOf { pence(it.detail) })
        assertEquals("This month by feature · £14.46 in all", AiSpendRules.heading(lines, 1_830, false, rate))
        assertEquals(AiSpendRules.UNSPLIT, lines.last().label)

        // Activity's day and Obi's voice say pounds too.
        assertEquals("Navilife's AI today · Talk 6 · 2p", AiTodayRules.line(listOf(AiDayUse("ask.talk", 6, 20_000)), rate))
        assertEquals("under 1p", AiTodayRules.cost(9_000, rate))
        assertEquals("£1.20", AiTodayRules.cost(1_518_988, rate))
        assertEquals("£0.33 this month, inside your AI budget (Google £0.30 · Amazon £0.03)",
            SpeechRules.costLine(SpeechRules.voiceCost(listOf(SpeechRules.GEMINI_FEATURE to 38L, SpeechRules.POLLY_FEATURE to 4L), rate)!!))
    }

    @Test
    fun withNoRateOrAnUnbelievableOneTheAmountsStayInDollars() {
        assertEquals("On · $2.05 of $20 this month", AskRules.statusView("on", null, 205, 2_000, "ok", emptyList(), false, null).line)
        assertEquals("On · $2.05 of $20 this month", AskRules.statusView("on", null, 205, 2_000, "ok", emptyList(), false, 5_000_000).line)
        assertEquals("$1.20", AiTodayRules.cost(1_200_000))
        assertEquals("$1.20", AiSpendRules.cost(120))
        assertEquals("£16", AiMoney.of(2_000, 800_000))
        assertEquals(listOf(1L, 1L, 1L), AiMoney.share(listOf(1, 1, 1), 1_000_000))
        assertEquals(listOf(2L, 1L), AiMoney.share(listOf(2, 2), 800_000)) // 3.2p in all → 3p, the larger remainder first
    }

    @Test
    fun aBusyMonthsCountsAreGrouped() {
        // Found and fixing week 7, A12 (g9 3): a busy month's counts read like its pounds, "1,640 calls".
        val lines = AiSpendRules.lines(listOf(AiMonthUse("mail.triage", 1_640, 410), AiMonthUse("voice.polly", 2_400, 180), AiMonthUse("ask", 999, 9)))
        assertEquals(listOf("1,640 calls · $4.10", "2,400 clips · $1.80", "999 calls · 9¢"), lines.map { it.detail })
    }
}
