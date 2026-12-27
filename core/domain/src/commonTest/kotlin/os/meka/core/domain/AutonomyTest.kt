package os.meka.core.domain

import os.meka.core.testing.SyncWorld
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** "What MEKA may do" (policy engine UI, slice 1): the page's rows and the kill switch. */
class AutonomyTest {
    private val cal = LocalCalendar.fixedOffset(60 * 60_000L) // BST
    private val now = 1_791_476_100_000L // Thu 8 Oct 2026, 17:15 BST

    @Test
    fun eachKindSaysWhereItStands() {
        assertEquals("Asks first · offers after 5 yeses in a row", AutonomyRules.trustLine(TrustState(), paused = false))
        assertEquals("Asks first · 3 of 5 yeses in a row", AutonomyRules.trustLine(TrustState(streak = 3), paused = false))
        assertEquals(AutonomyRules.TRUSTED_LINE, AutonomyRules.trustLine(TrustRules.answered(yes = true), paused = false))
        assertEquals(AutonomyRules.PAUSED_LINE, AutonomyRules.trustLine(TrustRules.answered(yes = true), paused = true))
        assertEquals(AutonomyRules.DECLINED_LINE, AutonomyRules.trustLine(TrustRules.answered(yes = false), paused = false))

        val trusted = AutonomyRules.trustRow(TrustKind.ADD_TASK, TrustRules.answered(yes = true), paused = false)
        assertEquals("Add a task", trusted.title)
        assertEquals(AutonomyRules.ASK_FIRST, trusted.action)
        assertTrue(trusted.onItsOwn)
        assertFalse(AutonomyRules.trustRow(TrustKind.ADD_TASK, TrustRules.answered(yes = true), paused = true).onItsOwn)
        assertEquals(AutonomyRules.OFFER_AGAIN, AutonomyRules.trustRow(TrustKind.ADD_WIN, TrustRules.answered(yes = false), false).action)
        // A14 (g17 5): still earning, it opens too, offering Keep asking.
        assertEquals(AutonomyRules.KEEP_ASKING, AutonomyRules.trustRow(TrustKind.ADD_WIN, TrustState(streak = 4), false).action)
    }

    @Test
    fun thePageListsEveryKindThenTheLockedRows() {
        val v = AutonomyRules.view(mapOf(TrustKind.ADD_SHOPPING to TrustRules.answered(true)), AutonomySetting(false, null), cal, now)
        assertEquals(listOf(AutonomyRules.LISTS_LABEL, AutonomyRules.LOCKED_LABEL), v.sections.map { it.label })
        assertEquals(TrustKind.entries.map { it.key }, v.sections[0].rows.map { it.key })
        assertTrue(v.sections[1].rows.all { it.locked && it.action == null })
        assertEquals("Navilife does 1 thing on its own · each with Undo and in Activity", v.summary)
        assertEquals(AutonomyRules.PAUSE, v.pauseButton)
        val two = mapOf(TrustKind.ADD_SHOPPING to TrustRules.answered(true), TrustKind.ADD_TASK to TrustRules.answered(true))
        assertEquals("Navilife does 2 things on its own · each with Undo and in Activity", AutonomyRules.summary(two, AutonomySetting(false, null), cal, now))
        assertEquals(AutonomyRules.NONE_LINE, AutonomyRules.summary(emptyMap(), AutonomySetting(false, null), cal, now))
        assertEquals(AutonomyView.EMPTY.sections, AutonomyRules.sections(emptyMap(), false))
        // Locked rows never mention a level by number and fit a row.
        assertTrue(AutonomyRules.LOCKED.all { it.line.length <= 100 }, AutonomyRules.LOCKED.joinToString { it.line })
    }

    @Test
    fun pausedSaysSinceWhen() {
        assertEquals("Paused since 17:15 · Navilife asks before everything", AutonomyRules.summary(emptyMap(), AutonomySetting(true, now), cal, now))
        val yesterday = now - 24 * 60 * 60_000L
        assertEquals("Paused since Wed 7 Oct · Navilife asks before everything", AutonomyRules.summary(emptyMap(), AutonomySetting(true, yesterday), cal, now))
        assertEquals("Paused · Navilife asks before everything", AutonomyRules.summary(emptyMap(), AutonomySetting(true, null), cal, now))
        assertEquals(AutonomyRules.RESUME, AutonomyRules.view(emptyMap(), AutonomySetting(true, now), cal, now).pauseButton)
    }

    @Test
    fun theKillSwitchSyncsAndResetTakesTrustBackToTheStart() {
        val world = SyncWorld()
        val a = world.device("android")
        val m = world.device("mac")
        val fold = Autonomy(a.replica) { world.clock.nowMs }
        assertFalse(fold.paused())
        assertTrue(fold.setPaused(true))
        assertFalse(fold.setPaused(true))
        a.sync(); m.sync()
        assertTrue(Autonomy(m.replica) { world.clock.nowMs }.paused())
        assertTrue(fold.setPaused(false))
        assertNull(fold.setting().pausedAtMs)

        val trust = EarnedTrust(a.replica)
        assertNull(trust.reset(TrustKind.ADD_TASK))
        trust.answer(TrustKind.ADD_TASK, yes = true)
        assertTrue(trust.reset(TrustKind.ADD_TASK)!!.trusted)
        assertEquals(TrustState(), trust.state(TrustKind.ADD_TASK))
        assertEquals("Navilife will ask before it adds tasks again.", AutonomyRules.resetLine(TrustKind.ADD_TASK, TrustRules.answered(true)))
        assertEquals("Navilife will ask before it adds to the shopping list again.", AutonomyRules.resetLine(TrustKind.ADD_SHOPPING, TrustRules.answered(true)))
        assertEquals("Navilife may offer again after 5 yeses in a row.", AutonomyRules.resetLine(TrustKind.ADD_WIN, TrustRules.answered(false)))
        assertNull(AutonomyRules.resetLine(TrustKind.ADD_WIN, TrustState(streak = 2)))
    }

    /** Quality gate slice 54: on the cover screen a row's button goes under its words, and no row's line runs on. */
    @Test
    fun aRowsButtonGoesUnderItsWordsOnTheCoverScreenAndLinesStayShort() {
        assertTrue(AutonomyRules.actionUnder(312f))
        assertFalse(AutonomyRules.actionUnder(797f))
        val v = AutonomyRules.view(
            mapOf(TrustKind.ADD_TASK to TrustRules.answered(true)), AutonomySetting(false, null), cal, 0L,
            MailAutopilotSetting(on = true, changedAtMs = null), mailFinds = true, direct = DirectAddSetting(askFirst = false),
        )
        val long = v.sections.flatMap { it.rows }.filter { it.line.length > 120 }.map { it.title to it.line.length }
        assertEquals(emptyList(), long)
        assertFalse("Renewals and promises on Waiting" in MailFindAutoRules.ON_LINE)
    }

    /**
     * Found and fixing week 10, A3 (g19 1): with Add what you ask for lit, Add a task's and Add to shopping's asking
     * lines say they cover what Obi suggests, never a bare "Asks first" under "put … on the shopping are added at once".
     */
    @Test
    fun addToShoppingSaysItCoversObisSuggestionsWhileWhatYouAskForIsAddedAtOnce() {
        val on = MailAutopilotSetting(on = true, changedAtMs = null)
        fun rows(direct: Boolean, paused: Boolean = false, states: Map<TrustKind, TrustState> = emptyMap()) =
            AutonomyRules.view(states, AutonomySetting(paused, null), cal, 0L, on, mailFinds = false, direct = DirectAddSetting(askFirst = !direct))
                .sections.flatMap { it.rows }.associate { it.key to it.line }
        val lit = rows(direct = true, states = mapOf(TrustKind.ADD_TASK to TrustState(streak = 3), TrustKind.ADD_SHOPPING to TrustRules.answered(false)))
        assertEquals("What Obi suggests asks first · offers after 5 yeses in a row", rows(direct = true)[TrustKind.ADD_SHOPPING.key])
        assertEquals("What Obi suggests asks first · 3 of 5 yeses in a row", lit[TrustKind.ADD_TASK.key])
        assertEquals("What Obi suggests asks first · you said keep asking", lit[TrustKind.ADD_SHOPPING.key])
        // Tick off and Keep a win aren't direct adds; a trusted row and Ask first (direct off) are as before.
        assertEquals("Asks first · offers after 5 yeses in a row", rows(direct = true)[TrustKind.ADD_WIN.key])
        assertEquals("Asks first · offers after 5 yeses in a row", rows(direct = false)[TrustKind.ADD_SHOPPING.key])
        assertEquals(AutonomyRules.TRUSTED_LINE, rows(direct = true, states = mapOf(TrustKind.ADD_SHOPPING to TrustRules.answered(true)))[TrustKind.ADD_SHOPPING.key])
        assertEquals(AutonomyRules.PAUSED_LINE, rows(direct = true, paused = true, states = mapOf(TrustKind.ADD_SHOPPING to TrustRules.answered(true)))[TrustKind.ADD_SHOPPING.key])
        // Paused, the direct row asks first too, so nothing contradicts: the plain line.
        assertEquals("Asks first · offers after 5 yeses in a row", rows(direct = true, paused = true)[TrustKind.ADD_SHOPPING.key])
    }

    /** Found and fixing, week 4, A9: the header counts the lit rows, never "asks before everything" over a lit dot. */
    @Test
    fun theSummaryCountsTheLitRows() {
        val on = MailAutopilotSetting(on = true, changedAtMs = null)
        val off = MailAutopilotSetting(on = false, changedAtMs = null)
        val fresh = AutonomyRules.view(emptyMap(), AutonomySetting(false, null), cal, 0L, on, mailFinds = false, direct = DirectAddSetting(askFirst = false))
        assertEquals(2, AutonomyRules.lit(fresh.sections))
        assertEquals("Navilife does 2 things on its own · each with Undo and in Activity", fresh.summary)
        val one = AutonomyRules.view(
            mapOf(TrustKind.ADD_TASK to TrustRules.answered(true)), AutonomySetting(false, null), cal, 0L, off, mailFinds = false,
            direct = DirectAddSetting(askFirst = false),
        )
        assertEquals("Navilife does 2 things on its own · each with Undo and in Activity", one.summary)
        val none = AutonomyRules.view(emptyMap(), AutonomySetting(false, null), cal, 0L, off, mailFinds = false, direct = DirectAddSetting(askFirst = true))
        assertEquals(0, AutonomyRules.lit(none.sections))
        assertEquals(AutonomyRules.NONE_LINE, none.summary)
        val many = AutonomyRules.view(
            mapOf(TrustKind.ADD_TASK to TrustRules.answered(true), TrustKind.ADD_SHOPPING to TrustRules.answered(true)),
            AutonomySetting(false, null), cal, 0L, on, mailFinds = true, direct = DirectAddSetting(askFirst = false),
        )
        assertEquals("Navilife does ${AutonomyRules.lit(many.sections)} things on its own · each with Undo and in Activity", many.summary)
        assertEquals(5, AutonomyRules.lit(many.sections))
        val paused = AutonomyRules.view(emptyMap(), AutonomySetting(true, null), cal, 0L, on, mailFinds = true, direct = DirectAddSetting(askFirst = false))
        assertEquals(0, AutonomyRules.lit(paused.sections))
        assertEquals("Paused · Navilife asks before everything", paused.summary)
    }

    /** Found and fixing, week 5, A15: the paused header is said once; the last tap's line shows only when it says something new. */
    @Test
    fun thePausedHeaderIsSaidOnce() {
        val header = "Paused since 17:15 · Navilife asks before everything"
        assertEquals(null, AutonomyRules.answerUnder(AutonomyRules.pausedLine(true), header))
        assertEquals(null, AutonomyRules.answerUnder(AutonomyRules.pausedLine(true), "Paused · Navilife asks before everything"))
        assertEquals(null, AutonomyRules.answerUnder(null, header))
        assertEquals(AutonomyRules.pausedLine(false), AutonomyRules.answerUnder(AutonomyRules.pausedLine(false), AutonomyRules.NONE_LINE))
        val reset = "Navilife will ask before it adds tasks again."
        assertEquals(reset, AutonomyRules.answerUnder(reset, header))
    }
}
