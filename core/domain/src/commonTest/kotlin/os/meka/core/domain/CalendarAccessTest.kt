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
        val info = CalendarsPageRules.info(anyEditable = false, onToday = false, phone = false, mac = false)
        assertTrue(info.startsWith(CalendarAccessRules.header(false)))
        assertTrue("never sees your password" in info)
        assertEquals(1, Regex("read-only").findAll(info).count())
        assertTrue(CalendarsPageRules.info(anyEditable = true, onToday = true, phone = true, mac = false).startsWith(CalendarAccessRules.header(true)))
        assertFalse(CalendarsPageRules.EMPTY_LINE.endsWith("."))
    }

    /** Week 8, A15: the page's help is all in the ⓘ, a paragraph each, and only for what the page shows. */
    @Test
    fun theInfoHoldsThePagesHelpForWhatItShows() {
        fun paragraphs(onToday: Boolean, phone: Boolean, mac: Boolean) =
            CalendarsPageRules.info(anyEditable = true, onToday = onToday, phone = phone, mac = mac).split(LifePageRules.PARAGRAPH)
        val fold = paragraphs(onToday = true, phone = true, mac = false)
        assertEquals(6, fold.size)
        assertEquals("On Today: turn a calendar off to keep it in the Calendar tab but off Today and your day.", fold[2])
        assertEquals(PhoneCalendarRules.ONLY_HERE, fold[3])
        assertEquals(CalendarsPageRules.WEATHER_HELP, fold[4])
        assertTrue(fold[5].startsWith("Where I am now: only when you ask") && "keeps nothing" in fold[5])
        // Nothing on Today or kept on the phone yet: their help waits for them.
        assertEquals(listOf(fold[0], fold[1], fold[4], fold[5]), paragraphs(onToday = false, phone = false, mac = false))
        // The Mac has no phone calendars and no Where I am now.
        val mac = paragraphs(onToday = true, phone = true, mac = true)
        assertEquals(4, mac.size)
        assertTrue("Calendar section" in mac[2])
        assertFalse(mac.any { "this phone" in it || "Where I am now" in it })
    }
}
