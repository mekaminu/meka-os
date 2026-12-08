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
