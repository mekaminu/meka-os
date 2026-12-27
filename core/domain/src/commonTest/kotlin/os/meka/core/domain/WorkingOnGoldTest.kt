package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: Obi is working on has one gold button, the first thing that waits for him. */
class WorkingOnGoldTest {
    private fun job(id: String, need: String? = null, answer: Boolean = false, carry: Boolean = false, draft: String? = null, copyLeads: Boolean = false, canCopy: Boolean = draft != null) =
        ObiJobRow(id = id, title = "Errand $id", status = "Working", did = "Looked", need = need, draft = draft, canStop = true, spoken = id,
            canAnswer = answer, canCarryOn = carry, canCopy = canCopy, copyLeads = copyLeads)

    private fun call(
        id: String, canCall: Boolean = false, canEdit: Boolean = false, needsYou: Boolean = false, found: Boolean = false, live: Boolean = false,
        brief: Boolean = true, calendar: String? = null, canAdd: Boolean = false, added: Boolean = false, again: Boolean = false,
    ) = BookingCallRow(
        id = id, business = "Oakfield Barbers", numberLine = "", numberOk = canCall, status = "", needsYou = needsYou, whenTile = "", windowTile = "",
        peopleTile = "2", what = "Two haircuts", note = null, maySay = emptyList(), wont = emptyList(), foot = null, blocked = null, result = null,
        canCall = canCall, canEdit = canEdit, canChangePeople = false, canCancel = true, spoken = "", live = live, showBrief = brief,
        calendarLine = calendar, canAddToCalendar = canAdd, addedToCalendar = added, canTryAgain = again, canUseFound = found,
    )

    private fun card(e: StandingErrand, need: String?) = WorkingOnCard(e, "Watching 1 thing", need, "")

    private fun view(jobs: List<ObiJobRow> = emptyList(), calls: List<BookingCallRow> = emptyList(), cards: List<WorkingOnCard> = emptyList()) =
        WorkingOnView(cards, emptyList(), "", jobs, calls)

    @Test
    fun nothingAskedOnlyWhileNoErrandOrCallIsOnThePage() {
        // Walk-through 2026-12-27 A3 (g14 1): "Nothing asked yet" never sits over a call Obi holds or has finished.
        assertTrue(WorkingOnView.EMPTY.showsNothingAsked)
        assertTrue(view(cards = listOf(card(StandingErrand.RENEWALS, "Keep it?"))).showsNothingAsked)
        assertFalse(view(calls = listOf(call("barber", canCall = true, needsYou = true))).showsNothingAsked)
        assertFalse(view(calls = listOf(call("done", brief = false))).showsNothingAsked)
        assertFalse(view(jobs = listOf(job("fence"))).showsNothingAsked)
    }

    @Test
    fun askObiLeadsOnlyWhileNothingWaitsForHim() {
        assertEquals(WorkingOnGold.ASK, WorkingOnGold.lead(WorkingOnView.EMPTY))
        assertEquals(WorkingOnGold.ASK, WorkingOnGold.lead(view(listOf(job("fence")), listOf(call("live", live = true)), listOf(card(StandingErrand.INBOX, null)))))
        assertEquals(WorkingOnGold.key("renewals", "Open Renewals"),
            WorkingOnGold.lead(view(listOf(job("fence")), cards = listOf(card(StandingErrand.RENEWALS, "Keep it?"), card(StandingErrand.FOLLOW_UPS, "Chase Sam")))))
    }

    @Test
    fun theFirstThingOnThePageThatNeedsHimLeads() {
        val jobs = listOf(job("fence"), job("boiler", need = "Which morning?", answer = true), job("half-term", need = "Carry on?", carry = true))
        val calls = listOf(call("barber", canCall = true, canEdit = true, needsYou = true))
        val cards = listOf(card(StandingErrand.RENEWALS, "Keep it?"))
        assertEquals(WorkingOnGold.key("boiler", ObiJobRules.ANSWER), WorkingOnGold.lead(view(jobs, calls, cards)))
        assertEquals(WorkingOnGold.key("barber", BookingCallRules.CALL_NOW), WorkingOnGold.lead(view(jobs.take(1), calls, cards)))
    }

    @Test
    fun anErrandAsksForOneThing() {
        assertEquals(ObiJobRules.COPY, WorkingOnGold.jobAct(job("a", need = "Send it", answer = true, draft = "Hello", copyLeads = true)))
        // An old draft his answer hasn't reached can't be copied, so Copy never leads there.
        assertEquals(ObiJobRules.ANSWER, WorkingOnGold.jobAct(job("a", need = "Send it", answer = true, draft = "Hello", copyLeads = true, canCopy = false)))
        assertEquals(ObiJobRules.CARRY_ON, WorkingOnGold.jobAct(job("a", need = "Carry on?", carry = true)))
        assertNull(WorkingOnGold.jobAct(job("a", draft = "Hello")))
    }

    @Test
    fun aCallCardAsksForOneThing() {
        assertEquals(BookingNumberRules.USE, WorkingOnGold.callAct(call("c", canEdit = true, needsYou = true, found = true)))
        assertEquals(BookingCallRules.EDIT, WorkingOnGold.callAct(call("c", canEdit = true, needsYou = true)))
        assertNull(WorkingOnGold.callAct(call("c", live = true)))
        assertEquals(BookingLiveRules.ADD_TO_CALENDAR, WorkingOnGold.callAct(call("c", brief = false, calendar = "Sat 19:30", canAdd = true)))
        assertNull(WorkingOnGold.callAct(call("c", brief = false, calendar = "Sat 19:30", added = true)))
        assertEquals(BookingCallRules.TRY_AGAIN, WorkingOnGold.callAct(call("c", brief = false, again = true)))
    }

    @Test
    fun theHelpSaysEachThingOnce() {
        // The page's three paragraphs are one, behind the title's ⓘ.
        val help = WorkingOnRules.HELP
        assertEquals(1, Regex("never sends").findAll(help).count())
        assertTrue(help.contains(BookingCallRules.INTRO), help)
        assertTrue(help.length < 420, "${help.length}")
    }

    /** Week 9 A15 (g12 9): the light Ask Obi for an errand chip had no shape; a quiet button gets an edge in Light only. */
    @Test
    fun aQuietButtonHasAnEdgeInLightOnly() {
        assertTrue(WorkingOnGold.quietEdged(gold = false, dark = false))
        assertEquals(false, WorkingOnGold.quietEdged(gold = false, dark = true))
        assertEquals(false, WorkingOnGold.quietEdged(gold = true, dark = false))
        assertEquals(false, WorkingOnGold.quietEdged(gold = true, dark = true))
    }
}
