package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13, g7b 1 and g7a 5): **Obi is working on** drew gold on almost
 * every line (the head, "Needs you", each need, every Open, Copy, Edit, Turn off and Ask Obi). Now one button is gold:
 * the first thing on the page that waits for him, in the page's order (the errands he asked for, the call cards, what
 * Obi keeps an eye on), else Ask Obi for an errand. Everything else is in the page's ink, what needs him in the strong
 * one. The Fold and the Mac draw a button in gold only when its [key] is [lead].
 *
 * Hang up on a live call keeps the alarm colour: it isn't gold and never the lead.
 */
object WorkingOnGold {
    /** A button's name on the page: the card it sits on (an errand's or call's id, a standing errand's code) and its words. */
    fun key(card: String, act: String): String = "$card|$act"

    /** Ask Obi for an errand, gold while nothing on the page waits for him. */
    val ASK: String = key("ask", ObiJobRules.ASK_ROW)

    /**
     * Week 9 A15 (g12 9): a button that isn't gold is filled with a surface (Ask Obi for an errand the raised one, a
     * card's Open, Copy or Carry on the white one), which on Light's off-white page or raised card is about 1.05:1, so
     * the chip had no shape. In Light it gets the 1 dp `track` edge a quiet pill has elsewhere; Dark's surfaces already
     * step up from the page, and the gold one is its own fill.
     */
    fun quietEdged(gold: Boolean, dark: Boolean): Boolean = !gold && !dark

    /** The [key] of the page's one gold button. */
    fun lead(v: WorkingOnView): String =
        v.jobs.firstNotNullOfOrNull { j -> jobAct(j)?.let { key(j.id, it) } }
            ?: v.calls.firstNotNullOfOrNull { r -> callAct(r)?.let { key(r.id, it) } }
            ?: v.cards.firstOrNull { it.needsYou }?.let { key(it.errand.code, it.errand.openLabel) }
            ?: ASK

    /** What an errand asks of him: send the draft (Copy), Carry on or Answer; null while it needs nothing. */
    fun jobAct(j: ObiJobRow): String? = when {
        j.copyLeads && j.draftShown != null -> ObiJobRules.COPY
        j.canCarryOn -> ObiJobRules.CARRY_ON
        j.canAnswer -> ObiJobRules.ANSWER
        else -> null
    }

    /**
     * What a call card asks of him: Call now, else the number first (Use this number, or Edit to type it); once it's
     * over, Add to calendar, or Try again. Null while Obi is on the call or nothing is left to do.
     */
    fun callAct(r: BookingCallRow): String? = when {
        r.live -> null
        r.showBrief -> when {
            r.canEdit && r.canCall -> BookingCallRules.CALL_NOW
            r.canUseFound -> BookingNumberRules.USE
            r.canEdit && r.needsYou -> BookingCallRules.EDIT
            else -> null
        }
        r.calendarLine != null && r.canAddToCalendar && !r.addedToCalendar -> BookingLiveRules.ADD_TO_CALENDAR
        r.canTryAgain -> BookingCallRules.TRY_AGAIN
        else -> null
    }
}
