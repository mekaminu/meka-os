package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Walk-through 2026-12-06 A15: Needs you keeps one gold, the first open group's lead. */
class NeedsYouPageGoldTest {
    @Test
    fun chipsFootAndRenewalAddsAreNeverGold() {
        assertFalse(NeedsYouPageGold.anyGoldBesideLead())
    }

    /** Week 10 A9 slice 2 (g01 1, g02 8): Mail's tile and count, the pager, initials and Undo are never gold. */
    @Test
    fun mailsTileCountPagerInitialsAndUndoAreInk() {
        assertFalse(NeedsYouPageGold.MAIL_GROUP_INK_IS_GOLD)
        assertFalse(NeedsYouPageGold.PAGER_IS_GOLD)
        assertFalse(NeedsYouPageGold.INITIALS_ARE_GOLD)
        assertFalse(NeedsYouPageGold.UNDO_IS_GOLD)
        // Week 10 A9 slice 3: an opened chat's Reply is never gold beside the lead.
        assertFalse(NeedsYouPageGold.CHAT_REPLY_IS_GOLD)
    }

    @Test
    fun theFirstOpenGroupWithALeadKeepsTheGold() {
        // The groups shot: To decide open with Go through, FYI opened under it: Clear all is outlined.
        val both = NeedsYouPageGold.lead(decideLeads = true, fyiLeads = true, mailLeads = true)
        assertEquals(NeedsYouPageLead.DECIDE, both)
        assertFalse(NeedsYouPageGold.isGold(both, NeedsYouPageLead.FYI))
        assertFalse(NeedsYouPageGold.isGold(both, NeedsYouPageLead.MAIL))
        // To decide closed: FYI's Clear all leads, Mail's Start is outlined.
        val fyi = NeedsYouPageGold.lead(decideLeads = false, fyiLeads = true, mailLeads = true)
        assertTrue(NeedsYouPageGold.isGold(fyi, NeedsYouPageLead.FYI))
        assertFalse(NeedsYouPageGold.isGold(fyi, NeedsYouPageLead.MAIL))
        // Only Mail open: Start is gold.
        assertTrue(NeedsYouPageGold.isGold(NeedsYouPageGold.lead(false, false, true), NeedsYouPageLead.MAIL))
        assertNull(NeedsYouPageGold.lead(false, false, false))
    }
}
