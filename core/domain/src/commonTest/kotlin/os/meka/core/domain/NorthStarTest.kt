package os.meka.core.domain

import os.meka.core.sync.fv
import os.meka.core.testing.SyncWorld
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The walk-through 2026-11-22, A18 g4b 13: "North Star mostly says nothing". */
class NorthStarTest {
    private val world = SyncWorld()
    private val dayMs = CivilDate.DAY_MS
    private val hourMs = 3_600_000L
    private fun now() = world.clock.nowMs
    private val a = world.device("android")
    private val m = world.device("mac")
    private val monday: Long

    init {
        val today = world.clock.nowMs.floorDiv(dayMs)
        val thursday = today + (11 - CivilDate.isoDayOfWeek(today)) % 7 + 7
        world.clock.nowMs = thursday * dayMs + 10 * hourMs
        monday = thursday - 3
    }

    private fun at(day: Long, h: Int) = day * dayMs + h * hourMs

    private fun view(r: os.meka.core.sync.Replica = a.replica, offset: Int = 0) =
        WeeklyReview(r, ::now).view(offset, emptyList(), emptyList(), GoalsView.EMPTY, emptyList()) { DayWindow(it * dayMs, (it + 1) * dayMs) }

    private fun logged(id: String, kind: ActivityKind, atMs: Long, undone: Boolean = false) {
        a.replica.commitLocal(
            EntityTypes.AGENT_ACTION, id,
            buildMap {
                put(ActivityFields.KIND, kind.name.fv()); put(ActivityFields.AT, atMs.fv()); put(ActivityFields.SUMMARY, "x".fv())
                if (undone) put(ActivityFields.UNDONE_AT, (atMs + 1).fv())
            },
        )
    }

    private fun tidied(id: String, atMs: Long, count: Long, undone: Boolean = false) {
        a.replica.commitLocal(
            EntityTypes.MAIL_TIDY, id,
            buildMap {
                put(MailTidyBatchFields.AT, atMs.fv()); put(MailTidyBatchFields.COUNT, count.fv())
                if (undone) put(MailTidyBatchFields.UNDONE_AT, (atMs + 1).fv())
            },
        )
    }

    private fun answered(id: String, atMs: Long, approved: Boolean) {
        a.replica.commitLocal(
            EntityTypes.APPROVAL, id,
            mapOf(
                (if (approved) ApprovalFields.APPROVED else ApprovalFields.DECLINED) to true.fv(),
                ApprovalFields.DECIDED_AT to atMs.fv(),
            ),
        )
    }

    // ---- Rules ----

    @Test
    fun handledSaysWhatWasDoneAndTimeIsAnEstimateFromIt() {
        val week = NorthStarRules.Handled(changes = 4, calls = 2, emails = 6)
        val h = NorthStarRules.handled(monday, monday - 30, week)
        assertEquals("12", h.value)
        assertEquals("4 changes you kept · 2 calls screened · 6 emails tidied", h.line)
        val t = NorthStarRules.time(monday, monday - 30, week)
        assertEquals("about 17 min", t.value) // 4×2 + 2×3 + 6×30 s
        assertEquals("An estimate: 2 min a change, 3 min a call, 30 s an email", t.line)
        assertEquals("1 h 10", NorthStarRules.minutesLabel(70))
        assertEquals("2 h", NorthStarRules.minutesLabel(120))
    }

    @Test
    fun aQuietWeekSaysSoRatherThanWaitingForNavilifeToAct() {
        val none = NorthStarRules.Handled(0, 0, 0)
        val h = NorthStarRules.handled(monday, monday - 30, none)
        assertEquals("0", h.value)
        assertEquals("Nothing done for you this week", h.line)
        val t = NorthStarRules.time(monday, monday - 30, none)
        assertNull(t.value)
        assertEquals("None this week: nothing was handled for you", t.line)
        assertTrue(!NorthStarRules.isPending(t))
        // A week before counting began names the day.
        assertTrue(NorthStarRules.handled(monday - 7, monday + 1, none).line.startsWith("Counted from "))
    }

    @Test
    fun approvalRateIsApprovedOverAnswered() {
        val r = NorthStarRules.approval(monday, monday - 3, approved = 3, answered = 4)
        assertEquals("75%", r.value)
        assertEquals("3 of 4 requests approved", r.line)
        assertEquals("1 of 1 request approved", NorthStarRules.approval(monday, monday, 1, 1).line)
        assertEquals("No requests answered this week", NorthStarRules.approval(monday, monday - 3, 0, 0).line)
        // Last week's view says "that week" (found and fixing week 8, A6 g3b 2).
        assertEquals("No requests answered that week", NorthStarRules.approval(monday - 7, monday - 30, 0, 0, thisWeek = false).line)
        assertEquals("Nothing done for you that week", NorthStarRules.handled(monday - 7, monday - 30, NorthStarRules.Handled(0, 0, 0), thisWeek = false).line)
        assertEquals("None that week: nothing was handled for you", NorthStarRules.time(monday - 7, monday - 30, NorthStarRules.Handled(0, 0, 0), thisWeek = false).line)
        assertTrue(NorthStarRules.isPending(NorthStarRules.approval(monday, null, 0, 0)))
    }

    @Test
    fun rowsNeverCountedAreOneLine() {
        val all = NorthStarRules.split(ReviewRules.NORTH_STAR_PENDING)
        assertTrue(all.rows.isEmpty())
        assertEquals("Nothing counted yet. These start the first time Navilife acts, reminds or asks for you.", all.pendingLine)
        val some = NorthStarRules.split(
            ReviewRules.NORTH_STAR_PENDING.map { if (it.key == NorthStarRules.HANDLED) it.copy(value = "2", line = "2 changes you kept") else it },
        )
        assertEquals(listOf(NorthStarRules.HANDLED), some.rows.map { it.key })
        assertEquals("Not counted yet: prevented misses, interruptions, approval rate, suggestions you dismissed and time returned", some.pendingLine)
        assertNull(NorthStarRules.split(some.rows).pendingLine)
    }

    // ---- From the replica, in the review ----

    @Test
    fun theReviewCountsWhatNavilifeDidThisWeekOnBothDevices() {
        logged("c1", ActivityKind.CHANGED, at(monday, 9))
        logged("c2", ActivityKind.CHANGED, at(monday + 1, 9))
        logged("c3", ActivityKind.CHANGED, at(monday + 1, 10), undone = true) // undone: not handled
        logged("c4", ActivityKind.CHANGED, at(monday - 2, 9)) // last week: starts the count, not this week's
        logged("s1", ActivityKind.SCREENED, at(monday + 2, 9))
        logged("r1", ActivityKind.REMINDED, at(monday + 2, 9)) // a reminder is not something handled
        tidied("t1", at(monday + 2, 7), 6)
        tidied("t2", at(monday + 2, 8), 4, undone = true)
        answered("a1", at(monday + 1, 12), approved = true)
        answered("a2", at(monday + 2, 12), approved = false)

        val v = view()
        val handled = v.northStar.single { it.key == NorthStarRules.HANDLED }
        assertEquals("9", handled.value)
        assertEquals("2 changes you kept · 1 call screened · 6 emails tidied", handled.line)
        assertEquals("about 10 min", v.northStar.single { it.key == NorthStarRules.TIME }.value) // 2×2 + 3 + 3
        val rate = v.northStar.single { it.key == NorthStarRules.APPROVAL }
        assertEquals("50%", rate.value)
        assertEquals("1 of 2 requests approved", rate.line)
        assertEquals("Not counted yet: prevented misses, interruptions and suggestions you dismissed", v.northStarPendingLine)

        a.sync(); m.sync()
        assertEquals(v.northStar, view(m.replica).northStar)
    }

    /** Found and fixing week 8, A6 g3b 2: last week's view said "No requests to answer this week". */
    @Test
    fun lastWeeksViewSaysThatWeek() {
        logged("c1", ActivityKind.CHANGED, at(monday - 30, 9))
        answered("a1", at(monday - 30, 12), approved = true)
        val last = view(offset = -1).northStar
        assertEquals("No requests answered that week", last.single { it.key == NorthStarRules.APPROVAL }.line)
        assertEquals("Nothing done for you that week", last.single { it.key == NorthStarRules.HANDLED }.line)
        assertEquals("None that week: nothing was handled for you", last.single { it.key == NorthStarRules.TIME }.line)
        val now = view().northStar
        assertEquals("No requests answered this week", now.single { it.key == NorthStarRules.APPROVAL }.line)
        assertEquals("Nothing done for you this week", now.single { it.key == NorthStarRules.HANDLED }.line)
    }
}
