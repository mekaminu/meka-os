package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CalendarAccessTest {
    @Test
    fun onlyRealCalendarAccountsOfferEditingAndFeedsSayNothing() {
        assertTrue(CalendarAccessRules.offersEditing("google"))
        assertTrue(CalendarAccessRules.offersEditing("microsoft"))
        for (feed in listOf("fixtures", "news", "bank_holidays", "")) {
            assertFalse(CalendarAccessRules.offersEditing(feed))
            assertNull(CalendarAccessRules.line(feed, canEdit = true))
            assertNull(CalendarAccessRules.action(feed, canEdit = false))
        }
    }

    @Test
    fun aReadOnlyAccountOffersAllowEditingAndAnEditableOneStopEditing() {
        assertEquals("Read-only", CalendarAccessRules.line("google", canEdit = false))
        assertEquals(CalendarAccessAction.ALLOW_EDITING, CalendarAccessRules.action("google", canEdit = false))
        assertEquals("Allow editing", CalendarAccessAction.ALLOW_EDITING.label)
        assertEquals("Editing allowed · events you add or change in Navilife go to Outlook", CalendarAccessRules.line("microsoft", canEdit = true))
        assertEquals(CalendarAccessAction.STOP_EDITING, CalendarAccessRules.action("microsoft", canEdit = true))
        assertEquals("Stop editing", CalendarAccessAction.STOP_EDITING.label)
        assertEquals("Editing off · Navilife only reads Google now", CalendarAccessRules.stoppedLine("google"))
    }

    @Test
    fun anExpiredAccountOnlyOffersReconnectWhichKeepsWhatItHad() {
        assertNull(CalendarAccessRules.action("google", canEdit = true, needsReconnect = true))
        assertNull(CalendarAccessRules.line("google", canEdit = false, needsReconnect = true))
        assertTrue(CalendarAccessRules.reconnectAsksEditing(canEdit = true))
        assertFalse(CalendarAccessRules.reconnectAsksEditing(canEdit = false))
    }

    @Test
    fun theHeaderStopsSayingReadOnlyOnceAnAccountMayEdit() {
        assertEquals("Events appear in Today on all your devices.", CalendarAccessRules.header(anyEditable = false))
        assertTrue(CalendarAccessRules.header(anyEditable = true).contains("Editing is on only where you allowed it"))
        assertTrue(CalendarAccessRules.allowNote("google").startsWith("Google will ask"))
    }

    @Test
    fun readOnlyIsSaidOnceOnTheScreen() {
        // Walk-through week 7, A11: the header, the account's line and its "only reads" said it three times.
        val said = listOf(CalendarAccessRules.header(anyEditable = false), CalendarAccessRules.line("google", canEdit = false)!!)
        assertEquals(1, said.sumOf { Regex("(?i)read-only|only reads").findAll(it).count() })
    }

    @Test
    fun calendarsOffersAClearWayToConnectGoogleOrOutlook() {
        assertEquals(listOf("google", "microsoft"), CalendarsPageRules.choices.map { it.key })
        assertEquals(listOf("Google Calendar", "Outlook Calendar"), CalendarsPageRules.choices.map { it.label })
        assertEquals("google", CalendarsPageRules.provider("google"))
        assertNull(CalendarsPageRules.provider("bank_holidays"))
        // Empty: the card's button is the one add, so + Add steps aside; once connected, + Add is back.
        assertTrue(CalendarsPageRules.emptyCardAdds(0))
        assertFalse(LifePageRules.addShown(CalendarsPageRules.emptyCardAdds(0)))
        assertTrue(LifePageRules.addShown(CalendarsPageRules.emptyCardAdds(2)))
        // The ⓘ says where events go and that the password never reaches Navilife; read-only said once.
        val info = CalendarsPageRules.info(anyEditable = false)
        assertTrue(info.startsWith(CalendarAccessRules.header(false)))
        assertTrue("never sees your password" in info)
        assertEquals(1, Regex("read-only").findAll(info).count())
        assertTrue(CalendarsPageRules.info(anyEditable = true).startsWith(CalendarAccessRules.header(true)))
        assertFalse(CalendarsPageRules.EMPTY_LINE.endsWith("."))
    }
}
