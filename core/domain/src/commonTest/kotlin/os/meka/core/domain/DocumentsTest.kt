package os.meka.core.domain

import os.meka.core.testing.SyncWorld
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The Vault, slice 1: documents typed with the day they run out, the rows, and the heads-ups onto the plan. */
class DocumentsTest {
    private val world = SyncWorld()
    private val cal = LocalCalendar.fixedOffset(0)
    private fun d(m: Int, day: Int, y: Int = 2026) = CivilDate.toEpochDay(y, m, day)
    private val mon = d(10, 12)
    private var n = 0
    private val fold = world.device("android")
    private val mac = world.device("mac")
    private val dFold = Documents(fold.replica, { "d${n++}" }, { world.clock.nowMs }, cal)
    private val dMac = Documents(mac.replica, { "d${n++}" }, { world.clock.nowMs }, cal)

    init { world.clock.nowMs = cal.toEpochMs(mon, 10 * 60) }

    private fun sync() { fold.sync(); mac.sync(); fold.sync() }
    private fun doc(title: String, kind: DocKind, day: Long?) = DocumentRules.Read.Doc(DocumentEntry(title, kind, day))

    @Test
    fun aDocumentIsATitleWithTheDayItRunsOut() {
        assertEquals(doc("Passport", DocKind.PASSPORT, d(3, 3, 2029)), DocumentRules.read("Passport expires 3 Mar 2029", mon))
        assertEquals(doc("Theo passport", DocKind.PASSPORT, d(5, 20, 2027)), DocumentRules.read("Theo passport 20 May 2027", mon))
        assertEquals(doc("Driving licence", DocKind.DRIVING_LICENCE, d(6, 12, 2031)), DocumentRules.read("driving licence valid until 12/06/2031", mon))
        // No year: the next time the date comes round.
        assertEquals(doc("Home insurance", DocKind.INSURANCE, d(1, 4, 2027)), DocumentRules.read("Home insurance renews 4 Jan", mon))
        // A card's month: its last day.
        assertEquals(doc("Railcard", DocKind.RAILCARD, d(5, 31, 2027)), DocumentRules.read("Railcard 05/2027", mon))
        assertEquals(doc("GHIC Finn", DocKind.HEALTH_CARD, d(5, 31, 2028)), DocumentRules.read("GHIC Finn exp May 2028", mon))
        assertEquals(doc("Railcard", DocKind.RAILCARD, d(9, 30, 2027)), DocumentRules.read("Railcard 9/27", mon))
        // No date: it doesn't run out.
        assertEquals(doc("Birth certificate Theo", DocKind.CERTIFICATE, null), DocumentRules.read("Birth certificate Theo", mon))
        assertEquals(doc("ID card", DocKind.ID_CARD, d(2, 1, 2030)), DocumentRules.read("ID card 1 Feb 2030", mon))
        // An expired one may be noted to renew.
        assertEquals(doc("Passport", DocKind.PASSPORT, d(10, 1, 2026)), DocumentRules.read("Passport expired 1 Oct 2026", mon))
    }

    @Test
    fun documentNumbersAreNeverKept() {
        assertEquals(doc("Passport", DocKind.PASSPORT, d(3, 3, 2029)), DocumentRules.read("Passport 123456789 expires 3 Mar 2029", mon))
        assertEquals(doc("Driving licence", DocKind.DRIVING_LICENCE, d(6, 12, 2031)), DocumentRules.read("Driving licence AKUNE812345C99 12 Jun 2031", mon))
        assertTrue(DocumentRules.looksLikeNumber("AB123456"))
        assertFalse(DocumentRules.looksLikeNumber("Railcard"))
        assertFalse(DocumentRules.looksLikeNumber("2029"))
    }

    @Test
    fun whatCantBeReadIsRefused() {
        assertEquals(DocumentRules.Read.Refused(DocumentRules.NOT_READ), DocumentRules.read("", mon))
        assertEquals(DocumentRules.Read.Refused(DocumentRules.NOT_READ), DocumentRules.read("expires", mon))
        assertEquals(DocumentRules.Read.Refused(DocumentRules.BAD_DATE), DocumentRules.read("Passport 31 Feb 2029", mon))
        assertEquals(DocumentRules.Read.Refused(DocumentRules.BAD_DATE), DocumentRules.read("Passport 3 Mar 2060", mon))
    }

    @Test
    fun rowsSayHowLongIsLeftAndLightWhenItsTimeToRenew() {
        val items = listOf(
            DocumentItem("a", "Theo passport", DocKind.PASSPORT, d(5, 20, 2027), 0),
            DocumentItem("b", "Passport", DocKind.PASSPORT, d(4, 3, 2027), 0),
            DocumentItem("c", "Railcard", DocKind.RAILCARD, d(10, 1, 2026), 0),
            DocumentItem("e", "Birth certificate", DocKind.CERTIFICATE, null, 0),
        )
        val v = DocumentRules.view(items.sortedBy { it.expiresDay ?: Long.MAX_VALUE }, mon)
        assertEquals(listOf("c", "b", "a", "e"), v.rows.map { it.id })
        assertEquals("4 documents · 2 to renew", v.summary)
        val (railcard, passport, theo, cert) = v.rows
        assertEquals("Expired 11 days ago", railcard.status)
        assertTrue(railcard.statusLit)
        assertEquals("Expired Thu 1 Oct 2026", railcard.line)
        assertEquals("Renew now · expires in 5 months", passport.status)
        assertTrue(passport.statusLit)
        assertEquals("Expires Sat 3 Apr 2027", passport.line)
        assertEquals("7 months left", theo.status)
        assertFalse(theo.statusLit)
        assertEquals("Passport · expires Thu 20 May 2027", theo.line)
        assertEquals("No expiry", cert.status)
        assertEquals("Certificate", cert.line)
        assertEquals("Theo passport. Passport · expires Thu 20 May 2027. 7 months left", theo.spoken)

        assertEquals("1 document · next to run out: Theo passport, May 2027", DocumentRules.view(listOf(items[0]), mon).summary)
        assertEquals(DocumentsView.EMPTY, DocumentRules.view(emptyList(), mon))
    }

    @Test
    fun theExpiryGoesOntoThePlanAsHeadsUps() {
        val theo = DocumentItem("a", "Theo passport", DocKind.PASSPORT, d(5, 20, 2027), 0)
        val e = theo.expiresDay!!
        fun at(day: Long) = DocumentRules.notices(listOf(theo), cal.toEpochMs(day, 8 * 60), cal)

        val opens = at(e - 183).single()
        assertEquals("Theo passport expires Thu 20 May 2027", opens.title)
        assertEquals("In 6 months · many countries want six months left on a passport, and renewing can take weeks", opens.text)
        assertEquals(NoticeSource.DOCUMENTS, opens.source)
        assertEquals(NoticeTarget.VAULT, opens.target)
        assertEquals(cal.toEpochMs(e - 183, 9 * 60), opens.atMs)
        assertEquals("In 4 weeks · many countries want six months left on a passport, and renewing can take weeks", at(e - 30).single().text)
        assertTrue(at(e - 7).single().text.startsWith("In 7 days · "))
        assertEquals("Theo passport expires today", at(e).single().title)
        assertTrue(at(e - 100).isEmpty())
        assertTrue(at(e + 1).isEmpty())
        // A railcard's window is two weeks: no month-before heads-up.
        val rail = DocumentItem("r", "Railcard", DocKind.RAILCARD, d(5, 31, 2027), 0)
        assertTrue(DocumentRules.notices(listOf(rail), cal.toEpochMs(rail.expiresDay!! - 30, 600), cal).isEmpty())
        assertEquals(1, DocumentRules.notices(listOf(rail), cal.toEpochMs(rail.expiresDay!! - 14, 600), cal).size)
        // Each key is its own: the same day posts once, a new date posts again.
        assertEquals("doc:a:$e:183", opens.key)
    }

    @Test
    fun typedOnTheFoldShowsOnTheMacAndARenewedDateReplacesTheOld() {
        assertEquals(DocumentRules.EMPTY_LINE, dFold.view().summary)
        val added = dFold.add("Theo passport 20 May 2027")
        assertFalse(added.refused)
        assertEquals("Added Theo passport · expires Thu 20 May 2027 · Navilife reminds you from Wed 18 Nov 2026", added.line)
        assertEquals("Added Railcard · expires Mon 31 May 2027 · Navilife reminds you from Mon 17 May 2027", dFold.add("Railcard 05/2027").line)
        assertTrue(dFold.add("Passport 31 Feb 2029").refused)
        sync()
        assertEquals(listOf("Theo passport", "Railcard"), dMac.items().map { it.title })
        val e35 = d(5, 20, 2035)
        assertEquals(
            "Updated Theo passport · expires ${DocumentRules.dateLabel(e35)} · Navilife reminds you from ${DocumentRules.dateLabel(e35 - 183)}",
            dMac.add("theo passport 20 May 2035").line,
        )
        sync()
        val theo = dFold.items().first { it.kind == DocKind.PASSPORT }
        assertEquals(d(5, 20, 2035), theo.expiresDay)
        assertEquals(2, dFold.items().size)
        assertTrue(dFold.remove(theo.id))
        assertFalse(dFold.remove(theo.id))
        sync()
        assertEquals(listOf("Railcard"), dMac.items().map { it.title })
        assertEquals("Added Passport · expires Thu 1 Oct 2026 · it has run out: renew it", dFold.add("Passport expired 1 Oct 2026").line)
        assertEquals("Added Will · no expiry", dFold.add("Will").line)
    }

    @Test
    fun theVaultSaysEachDocumentOnce() {
        // Week 5, A15 (Vault's passport three times): the hint offers a kind not on the list, one document's page line
        // is the count alone (its card says what runs out), and a card's status no longer repeats "Expires".
        val today = CivilDate.toEpochDay(2026, 10, 21)
        DocumentRules.HINTS.forEach { (kind, hint) ->
            val r = DocumentRules.read(hint, today)
            assertTrue(r is DocumentRules.Read.Doc && r.entry.kind == kind, "\"$hint\" reads as a ${kind.label}")
            assertTrue(hint.length <= 28, "\"$hint\" fits one line")
        }
        val passport = DocumentItem("p1", "Passport", DocKind.PASSPORT, CivilDate.toEpochDay(2029, 3, 3), 0L)
        val one = DocumentRules.view(listOf(passport), today)
        assertEquals("1 document", one.pageLine)
        assertTrue("Passport" in one.summary, "Obi's line still names it")
        assertFalse("Passport" in one.addHint, "the hint doesn't repeat the passport on the list")
        val row = one.rows.single()
        assertEquals("Expires Sat 3 Mar 2029", row.line)
        assertEquals("2 years left", row.status)
        val railcard = DocumentItem("r1", "Railcard", DocKind.RAILCARD, CivilDate.toEpochDay(2027, 5, 31), 0L)
        val two = DocumentRules.view(listOf(passport, railcard), today)
        assertEquals(two.summary, two.pageLine)
        assertEquals("Driving licence 12 Nov 2031", two.addHint)
        assertEquals(DocumentRules.ADD_HINT, DocumentsView.EMPTY.addHint)
    }

    @Test
    fun hintIsOneExampleAndTheLinesNeverRepeat() {
        // Quality gate slice 42: the field's hint is one example (the rest goes to TalkBack) and it still reads.
        assertFalse("," in DocumentRules.ADD_HINT)
        assertTrue(DocumentRules.ADD_HINT in DocumentRules.ADD_SPOKEN)
        val today = CivilDate.toEpochDay(2026, 10, 21)
        assertTrue(DocumentRules.read(DocumentRules.ADD_HINT, today) is DocumentRules.Read.Doc, "the hint is a line Navilife can read")
        val renew = DocumentRules.VAULT_LINE.substringAfter(";").trim()
        assertFalse(renew in DocumentRules.EMPTY_LINE, "the empty line doesn't say what the Vault's line says")
    }

    @Test
    fun theVaultSaysEachThingOnce() {
        // Walk-through week 6, A17: the add sheet repeats neither the Vault's line nor the page's note, and the blank
        // Vault's line doesn't say how to add one over "+ Add a document · Its name and the day it runs out".
        val sheet = DocumentRules.addSheet(DocumentRules.ADD_HINT)
        assertTrue(sheet.note.isBlank(), "the sheet's note: \"${sheet.note}\"")
        assertEquals("No documents yet.", DocumentRules.EMPTY_LINE)
        val row = DocumentRules.addRow(0)
        assertFalse("runs out" in DocumentRules.EMPTY_LINE && "runs out" in row.line, "how to add said twice")
        assertFalse("number" in DocumentRules.VAULT_LINE, "names and dates only is the page's note, not its line")
    }
}
