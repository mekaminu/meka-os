package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Walk-through 2026-12-01 A18: Family in the shared Life page shape. */
class FamilyPageTest {
    private val hour = 3_600_000L
    private val cal = LocalCalendar.fixedOffset(hour)
    private val sat = CivilDate.toEpochDay(2026, 10, 10)
    private fun at(day: Long, h: Int) = cal.toEpochMs(day, h * 60)
    private val now = at(sat, 10)

    private fun member(id: String, name: String, state: FamilyState, made: Long) =
        FamilyMember(id, name, state, made, claimedAtMs = if (state == FamilyState.JOINED) made else null)

    private val lead = SchoolLeadRules.view(SchoolLead(), autoOn = true)

    @Test
    fun aBlankFamilyHasTheShapeAndNoParagraphsOnThePage() {
        val v = FamilyRules.view(emptyList(), now, cal, partner = "Jordan")
        val p = FamilyPageRules.page(v, lead)
        assertEquals("Family", p.title)
        // The sharing note is behind the ⓘ, not on the page.
        assertTrue("Nothing else of yours leaves Navilife" in p.info)
        // Week 8 A12: no "None joined / None waiting"; Shared with says it isn't shared.
        assertTrue(p.tiles.isEmpty())
        assertEquals(listOf("Shared with", "School emails"), p.cards.map { it.title })
        assertEquals("Not shared yet · + Add makes Jordan's link to the shopping list", p.cards[0].empty)
        // + Add offers the partner's link, and its sheet needs no note.
        assertEquals(listOf("A link for Jordan"), p.addChoices.map { it.label })
        assertNull(FamilyPageRules.addNote(v))
        assertFalse(FamilyPageRules.quietAdd(v))
    }

    @Test
    fun schoolEmailsIsOneCardOfRowsSayingOnOrOff() {
        val off = SchoolLeadRules.view(SchoolLead(dayTask = false), autoOn = true)
        val card = FamilyPageRules.page(FamilyRules.view(emptyList(), now, cal, partner = null), off).cards[1]
        assertEquals(4, card.rows.size)
        assertFalse(card.showsCount)
        val first = card.rows[0]
        assertEquals("Task on the day", first.name)
        // Week 9 A14 (g16 14): a switch that opens its choices says so with the chevron; the reminder riding on it doesn't.
        assertEquals("Off ›", first.whenText)
        assertEquals("Off", card.rows[1].whenText)
        assertEquals("On ›", card.rows[2].whenText)
        assertTrue(SchoolLeadRules.view(SchoolLead(), autoOn = false).rows.map(FamilyPageRules::leadRow).none { it.whenText.endsWith(FamilyPageRules.OPENS) })
        assertEquals("at the event's time, in that day's list", first.line)
        // A reminder riding on a task that's off says why it can't be chosen.
        assertTrue(card.rows[1].line.startsWith("Needs the task on the day"))
        assertEquals(SchoolLeadRules.DAY_TASK, FamilyPageRules.leadOf(first.key))
        // Week 9 A9: the rows say On or Off, so no tile counts the switches.
        assertTrue(FamilyPageRules.tiles(oneWaiting(), off).none { "school" in it.label })
        assertNull(FamilyPageRules.schoolNote(off))
        val allOff = SchoolLeadRules.view(SchoolLead(), autoOn = false)
        assertNotNull(FamilyPageRules.schoolNote(allOff))
        assertEquals(listOf("waiting"), FamilyPageRules.tiles(oneWaiting(), allOff).map { it.label })
    }

    @Test
    fun nobodySharedIsSaidOneWayEverywhere() {
        // Week 9 A2: four wordings of "nobody shared" on one page. Each empty state leads with "Not shared yet", and the
        // card says what the view's summary says.
        val withPartner = FamilyRules.view(emptyList(), now, cal, partner = "Jordan")
        val noPartner = FamilyRules.view(emptyList(), now, cal, partner = null)
        val offline = FamilyRules.view(emptyList(), now, cal, problem = FamilyRules.NOT_CONNECTED, partner = "Jordan")
        for (v in listOf(withPartner, noPartner, offline)) {
            val empty = FamilyPageRules.page(v, lead).cards[0].empty.orEmpty()
            assertTrue(empty.startsWith(FamilyRules.NOT_SHARED), empty)
            assertFalse("No one yet" in empty || "No one yet" in v.summary, empty)
        }
        assertEquals(withPartner.summary, FamilyPageRules.linksEmpty(withPartner))
        assertEquals(noPartner.summary, FamilyPageRules.linksEmpty(noPartner))
        assertEquals(FamilyRules.NOT_SHARED, FamilyPageRules.linksEmpty(offline))
    }

    private fun oneWaiting() = FamilyRules.view(listOf(member("a", "riley", FamilyState.WAITING, at(sat, 9))), now, cal, partner = "Riley")

    @Test
    fun theTilesCountOnlyWhatThereIs() {
        // Week 8 A12: one link waiting is "1 waiting", never "None joined" beside it.
        assertEquals(listOf("waiting"), FamilyPageRules.tiles(oneWaiting(), lead).map { it.label })
        val off = FamilyRules.view(listOf(member("a", "riley", FamilyState.OFF, at(sat, 9))), now, cal, partner = "Riley")
        assertTrue(FamilyPageRules.tiles(off, lead).isEmpty())
    }

    @Test
    fun manyLinksAreCountedNotRepeatedAndEachRowOpensItsLink() {
        val v = FamilyRules.view(
            listOf(
                member("a", "riley", FamilyState.WAITING, at(sat - 1, 9)),
                member("b", "jordan", FamilyState.JOINED, at(sat - 3, 9)),
                member("c", "sam", FamilyState.OFF, at(sat - 5, 9)),
            ),
            now, cal, partner = "Jordan",
        )
        val p = FamilyPageRules.page(v, lead)
        assertEquals(listOf("1", "1"), p.tiles.take(2).map { it.number })
        assertTrue(p.tiles[1].lit)
        val links = p.cards[0]
        assertEquals(listOf("Riley", "Jordan", "Sam"), links.rows.map { it.name })
        assertEquals("Jordan", FamilyPageRules.link(v, links.rows[1].key)?.title)
        assertNull(FamilyPageRules.link(v, FamilyPageRules.leadKey(SchoolLeadRules.EARLY)))
        // Jordan's link is on, so + Add has no choice and says why.
        assertTrue(p.addChoices.isEmpty())
        assertEquals("Jordan's link is already on. Turn it off on their row to make a new one.", FamilyPageRules.addNote(v))
        assertTrue(FamilyPageRules.quietAdd(v))
    }

    @Test
    fun aDeviceThatCantReachTheServerOffersNoLink() {
        val v = FamilyRules.view(emptyList(), now, cal, problem = FamilyRules.NOT_CONNECTED, partner = "Jordan")
        assertFalse(FamilyPageRules.canAdd(v))
        assertTrue(FamilyPageRules.page(v, lead).addChoices.isEmpty())
        assertEquals(FamilyRules.NOT_CONNECTED, FamilyPageRules.addNote(v))
        // Walk-through 2026-12-06 A11: + Add steps back to outlined, and Shared with no longer invites its tap.
        assertTrue(FamilyPageRules.quietAdd(v))
        assertEquals("Not shared yet", FamilyPageRules.page(v, lead).cards[0].empty)
        assertTrue(FamilyPageRules.quietAdd(null))
        val nobody = FamilyRules.view(emptyList(), now, cal, partner = null)
        assertEquals("Add your partner in About you first; their link is made here.", FamilyPageRules.addNote(nobody))
    }

    @Test
    fun whyTheServerCouldntBeReadSitsInsideSharedWith() {
        // Found and fixing, week 9, A11 (g16 3): the problem is the Shared with card's own last line, not loose on the page.
        val off = FamilyRules.view(emptyList(), now, cal, problem = FamilyRules.NOT_CONNECTED, partner = "Jordan")
        val card = FamilyPageRules.page(off, lead).cards.single { it.key == FamilyPageRules.LINKS_KEY }
        assertEquals(FamilyPageRules.NOT_CONNECTED_FOOT, card.foot)
        assertEquals(FamilyPageRules.NOT_SHARED, card.empty)
        // Read fine: no foot on any card.
        val fine = FamilyRules.view(emptyList(), now, cal, partner = "Jordan")
        assertTrue(FamilyPageRules.page(fine, lead).cards.all { it.foot == null })
        assertNull(FamilyPageRules.problemLine(null))
    }

    @Test
    fun notConnectedHasNoAddButOneWayToConnect() {
        // Found and fixing, week 10, A3 (g18 4): no + Add beside "not connected"; one "Connect this device" instead.
        val off = FamilyRules.view(emptyList(), now, cal, problem = FamilyRules.NOT_CONNECTED, partner = "Jordan")
        assertFalse(FamilyPageRules.showsAdd(off))
        assertEquals(DeviceJoinRules.CONNECT_DEVICE, FamilyPageRules.connectAction(off))
        assertFalse(FamilyPageRules.problemLine(off)!!.contains("Connect this device"))
        // Offline (connected, the server not answering): + Add stays, outlined, and no Connect button.
        val offline = FamilyRules.view(emptyList(), now, cal, problem = FamilyRules.OFFLINE, partner = "Jordan")
        assertTrue(FamilyPageRules.showsAdd(offline))
        assertNull(FamilyPageRules.connectAction(offline))
        assertEquals(FamilyRules.OFFLINE, FamilyPageRules.problemLine(offline))
        val fine = FamilyRules.view(emptyList(), now, cal, partner = "Jordan")
        assertTrue(FamilyPageRules.showsAdd(fine))
        assertNull(FamilyPageRules.connectAction(fine))
        assertTrue(FamilyPageRules.showsAdd(null))
    }
}
