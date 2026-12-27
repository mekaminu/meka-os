package os.meka.core.domain

import os.meka.core.testing.SyncWorld
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Fold review 2026-10-12 17:56, item 3: Needs you's after-work card, its empty line and one rule for today's habits. */
class NeedsYouReviewTest {
    private fun msg(who: String, at: Long) =
        CapturedItem(Capture.itemId(CaptureApp.WHATSAPP, CaptureKind.MESSAGE, who, null, at, "hi $at"), CaptureApp.WHATSAPP, CaptureKind.MESSAGE, who, "hi $at", null, at)

    @Test
    fun theAfterWorkCardNamesTheFirstTwoPeople() {
        assertNull(AfterWorkSummaries.build(emptyList(), PeopleLists()).namesLine)
        assertEquals("Ada", AfterWorkSummaries.build(listOf(msg("Ada", 1)), PeopleLists()).namesLine)
        assertEquals("Tom and Ada", AfterWorkSummaries.build(listOf(msg("Ada", 1), msg("Tom", 2)), PeopleLists()).namesLine)
        val five = AfterWorkSummaries.build(
            listOf(msg("Ada", 1), msg("Tom", 2), msg("Bea", 3), msg("Cal", 4), msg("Jordan", 5), msg("Jordan", 6)),
            PeopleLists(family = setOf("Jordan")),
        )
        // Family first, then by latest.
        assertEquals("Jordan, Cal and 3 more", five.namesLine)
        assertEquals(6, five.toCatchUp)
        assertEquals("Open", AfterWorkSummary.OPEN_LABEL)
    }

    @Test
    fun emptyCaptionNamesTheMailStillWaiting() {
        // Walk-through 2026-11-22 A9: a possible scam waiting is never "nothing" beside the empty state.
        assertEquals(NeedsYouStackRules.EMPTY_CAPTION, NeedsYouStackRules.captionBeside(0, 0, 0))
        assertEquals("Still waiting on you: 1 possible scam to check", NeedsYouStackRules.captionBeside(0, 0, 1))
        assertEquals("Still waiting on you: 2 emails to answer · 1 renewal · 1 possible scam to check",
            NeedsYouStackRules.captionBeside(2, 1, 1))
        assertEquals("Still waiting on you: 1 email to answer · 3 renewals", NeedsYouStackRules.captionBeside(1, 3, 0))
        assertEquals(1, NeedsYouStackRules.waitingElsewhere(0, 0, 1))
        assertEquals("Nothing to decide", NeedsYouStackRules.emptyLineBeside(0, NeedsYouStackRules.waitingElsewhere(0, 0, 1)))
    }

    @Test
    fun nothingToDecideSaysWhatIsWaiting() {
        assertEquals("Nothing needs you", NeedsYouStackRules.emptyLine(0))
        assertEquals("Nothing to decide · 1 message to catch up on", NeedsYouStackRules.emptyLine(1))
        assertEquals("Nothing to decide · 9 messages to catch up on", NeedsYouStackRules.emptyLine(9))
        // Walk-through A22: beside mail to answer or renewals found, the line never says nothing needs him.
        assertEquals("Nothing to decide", NeedsYouStackRules.emptyLineBeside(0, 4))
        assertEquals("Nothing needs you", NeedsYouStackRules.emptyLineBeside(0, 0))
        assertEquals("Nothing to decide · 2 messages to catch up on", NeedsYouStackRules.emptyLineBeside(2, 4))
        assertEquals("2 mail · 2 renewals in mail", NeedsYouGroupRules.subtitle(0, 0, 0, 2, 2))
        assertEquals("1 to decide · 1 renewal in mail", NeedsYouGroupRules.subtitle(1, 0, 0, 0, 1))
        assertEquals("2 mail", NeedsYouGroupRules.subtitle(0, 0, 0, 2))
        assertEquals(NeedsYouLayoutRules.ALL_CLEAR, NeedsYouGroupRules.subtitle(0, 0, 0, 0, 0))
        // Walk-through 2026-12-01, A6: the possible scam is counted in the header as the foot names it.
        assertEquals("1 mail · 1 possible scam", NeedsYouGroupRules.subtitle(0, 0, 0, 1, 0, 0, 1))
        assertEquals("1 to decide · 2 possible scams", NeedsYouGroupRules.subtitle(1, 0, 0, 0, 0, 0, 2))
        assertEquals("2 mail · 1 renewal in mail · 1 possible scam", NeedsYouGroupRules.subtitle(0, 0, 0, 2, 1, 0, 1))
    }

    @Test
    fun theHeadersRenewalsAreTheOnesInMailNeverTheListsOneAgain() {
        // Found and fixing week 10, A3 (g02 4): To decide holds "1 renewal due from your lists" and the box below
        // "Renewals found in mail 2"; the header said "1 to decide · 2 renewals", which read as three renewals.
        val header = NeedsYouGroupRules.subtitle(1, 0, 0, 0, 2)
        assertEquals("1 to decide · 2 renewals in mail", header)
        assertEquals("Renewals found in mail", NeedsYouGroup.RENEWALS.title)
        assertEquals("1 mail · 1 renewal in mail · 1 to add", NeedsYouGroupRules.subtitle(0, 0, 0, 1, 1, 0, 0, 1))
    }

    @Test
    fun habitsShowCapitalisedAndEveryScreenCountsTodaysTheSameWay() {
        val world = SyncWorld()
        var n = 0
        val d = world.device("android")
        val g = Goals(d.replica, { "G${n++}" }, { world.clock.nowMs })
        g.addHabit("gym", perWeek = 7)
        g.addHabit("iPad sketch", perWeek = 7)
        val habits = g.habits()
        assertEquals(setOf("Gym", "iPad sketch"), habits.map { it.title }.toSet())
        // A habit that isn't due today (on pace for the week) isn't today's on any screen.
        val onPace = habits.first().copy(id = "x", pace = HabitPace.ON_TRACK, doneToday = false)
        val all = habits + onPace
        val today = NeedsYouMeanwhileRules.habitsToday(GoalsView.EMPTY.copy(habits = all))
        assertEquals(today.size, DayTileRules.habitsToday(all))
        assertEquals("0 of ${today.size} habits done today",
            LifeTileRules.lines(LifeTileInputs(habits = DayTileRules.habitsToday(all), habitsDone = DayTileRules.habitsDone(all))).of(LifeTile.GOALS)?.text)
    }
}
