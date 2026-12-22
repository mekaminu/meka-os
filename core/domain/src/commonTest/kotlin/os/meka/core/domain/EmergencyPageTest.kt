package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Every page under Ask in one shape, slice 12: Ask → Emergency card as the page shape (both apps). */
class EmergencyPageTest {
    private var n = 0
    private fun entry(section: EmergencySection, title: String, detail: String = "") =
        EmergencyEntry("e${++n}", section, title, detail, n.toLong())

    private val some = listOf(
        entry(EmergencySection.CALL, "GP", "Dr Patel, 01632 123456"),
        entry(EmergencySection.CALL, "Plumber", "Sam, 07700 900123"),
        entry(EmergencySection.DOCUMENTS, "Passports", "study desk"),
        entry(EmergencySection.ACCOUNTS, "Home insurance"),
    )

    @Test
    fun theThreeNumbersCountEachPart() {
        val p = EmergencyPageRules.page(EmergencyRules.view(some))
        assertEquals("Emergency card", p.title)
        assertEquals(listOf("2", "1", "1"), p.tiles.map { it.number })
        assertEquals(listOf("to call", "thing placed", "key account"), p.tiles.map { it.label })
        assertTrue(p.tiles.none { it.lit })
        assertEquals(listOf("call", "documents", "accounts"), p.cards.map { it.key })
        assertEquals(listOf("Who to call", "Where things are", "Key accounts"), p.cards.map { it.title })
    }

    @Test
    fun aBlankCardSaysHowToStartOnceWithOneButton() {
        // Walk-through 2026-12-01 A17: no "Empty." summary, no three "None" tiles, no three cards each naming "+ Add".
        val v = EmergencyView.EMPTY
        assertTrue(EmergencyPageRules.blank(v))
        val p = EmergencyPageRules.page(v)
        assertTrue(p.tiles.isEmpty())
        assertTrue(p.cards.isEmpty())
        assertFalse(EmergencyPageRules.showsTiles(v))
        assertEquals(EmergencyPageRules.EMPTY_LINE, EmergencyPageRules.summary(v))
        assertFalse("+ Add" in EmergencyPageRules.EMPTY_LINE)
        assertEquals("Add someone to call", EmergencyPageRules.ADD_FIRST)
        assertEquals("call", EmergencyPageRules.ADD_FIRST_CHOICE)
        // + Add still offers its three parts on a blank card.
        assertEquals(3, p.addChoices.size)
    }

    @Test
    fun aBlankCardAsksForTheOneThingItsButtonAdds() {
        // Walk-through 2026-12-20 A8 (g20 10): the line asked for three things over one button that adds one.
        val line = EmergencyPageRules.EMPTY_LINE
        val ask = line.split(". ").first { it.startsWith(EmergencyPageRules.EMPTY_ASK) }
        // The sentence that asks names only who to call, with a who-to-call example.
        assertFalse("where" in ask.lowercase(), ask)
        assertFalse("account" in ask.lowercase(), ask)
        assertTrue(EmergencySection.CALL.hint.substringBefore(",") in ask || "GP: Dr Patel" in ask, ask)
        // The button adds that same part.
        assertEquals(EmergencySection.CALL.key, EmergencyPageRules.ADD_FIRST_CHOICE)
        assertTrue("call" in EmergencyPageRules.ADD_FIRST)
        // The other two are still named, as what follows, not as asks.
        assertTrue("Where important things are and key accounts by name can follow." in line)
    }

    @Test
    fun oneLineBringsBackTheNumbersAndEveryPartInWordsNeverADash() {
        val one = EmergencyRules.view(listOf(entry(EmergencySection.CALL, "GP", "Dr Patel, 01632 123456")))
        assertFalse(EmergencyPageRules.blank(one))
        assertEquals(one.summary, EmergencyPageRules.summary(one))
        val p = EmergencyPageRules.page(one)
        assertEquals(listOf("1", "Nothing", "No"), p.tiles.map { it.number })
        assertEquals(3, p.cards.size)
        assertTrue(p.cards.drop(1).all { it.rows.isEmpty() && it.empty!!.contains("+ Add") })
        assertTrue(p.tiles.none { it.number == "—" || it.number == "-" })
    }

    @Test
    fun aRowIsTheNameWithItsDetailsAndANameAloneSaysSo() {
        val p = EmergencyPageRules.page(EmergencyRules.view(some))
        val call = p.cards[0].rows
        assertEquals(listOf("GP", "Plumber"), call.map { it.name })
        assertEquals("Dr Patel, 01632 123456", DateGlue.plain(call[0].line))
        assertEquals(EmergencyPageRules.NAME_ONLY, p.cards[2].rows.single().line)
        assertTrue(call.all { it.whenText.isEmpty() && !it.lit })
    }

    @Test
    fun aLongLineIsWholeOnTheCardForTheScreenToCutAndLeadsWithThePhone() {
        val long = listOf(
            entry(EmergencySection.CALL, "Neighbour", "Pat two doors down with the spare key, 07700 900123"),
            entry(EmergencySection.DOCUMENTS, "Wills", "the grey box file in the loft above the landing"),
            entry(EmergencySection.CALL, "Gas", "National Gas emergency line, 0800 111999, any time"),
        )
        val v = EmergencyRules.view(long)
        val p = EmergencyPageRules.page(v)
        // Who to call: the number first, then the rest, so the cover screen shows the number before its one-line cut.
        val call = p.cards[0].rows.map { DateGlue.plain(it.line) }
        assertTrue("07700 900123 · Pat two doors down with the spare key" in call, call.toString())
        assertTrue("0800 111999 · National Gas emergency line, any time" in call, call.toString())
        // Where things are: the whole line, never a count of characters with "…" (A14: cut with ~1,400 px spare).
        val docs = DateGlue.plain(p.cards[1].rows.single().line)
        assertEquals("the grey box file in the loft above the landing", docs)
        assertTrue(p.cards.flatMap { it.rows }.none { it.line.endsWith("…") })
        assertEquals("the grey box file in the loft above the landing", EmergencyPageRules.line(v, p.cards[1].rows.single().key)!!.detail)
    }

    @Test
    fun aCardShowsFiveAndSeeAllHasTheRest() {
        val many = (1..7).map { entry(EmergencySection.DOCUMENTS, "Thing $it", "drawer $it") }
        val v = EmergencyRules.view(many)
        val card = EmergencyPageRules.page(v).cards[1]
        assertEquals(5, card.rows.size)
        assertEquals(7, card.count)
        assertEquals(LifePageRules.SEE_ALL, card.more)
        // Week 9, A9 (g20 4): the "7 / things placed" tile counts this card, so no "7" pill beside its title too.
        assertEquals(PageTile("7", "things placed", false), EmergencyPageRules.page(v).tiles[1])
        assertTrue(EmergencyPageRules.page(v).cards.none { it.showsCount })
        assertEquals(7, EmergencyPageRules.allRows(v, "documents").size)
        assertTrue(EmergencyPageRules.allRows(v, "nope").isEmpty())
    }

    @Test
    fun aRowsKeyFindsItsLineUntilItIsRemoved() {
        val v = EmergencyRules.view(some)
        val key = EmergencyPageRules.page(v).cards[0].rows[0].key
        val row = EmergencyPageRules.line(v, key)!!
        assertEquals("GP", row.title)
        assertEquals("Who to call", EmergencyPageRules.partLabel(row))
        assertNull(EmergencyPageRules.line(EmergencyRules.view(some.drop(1)), key))
        assertNull(EmergencyPageRules.line(v, "other"))
    }

    @Test
    fun addHasThePartsAsChoicesWithTheirExamples() {
        val choices = EmergencyPageRules.page(EmergencyView.EMPTY).addChoices
        assertEquals(listOf("call", "documents", "accounts"), choices.map { it.key })
        assertEquals(listOf("Someone to call", "Where something is", "A key account"), choices.map { it.label })
        assertEquals("GP: Dr Patel, 01632 123456", EmergencyPageRules.hint("call"))
        assertEquals(EmergencySection.ACCOUNTS.spokenHint, EmergencyPageRules.spokenHint("accounts"))
    }

    @Test
    fun changingTheDetailsUpdatesTheSameLineAndStillTurnsAwayNumbers() {
        val v = EmergencyRules.view(some)
        val row = EmergencyPageRules.line(v, EmergencyPageRules.lineKey("e${n - 3}"))!!
        val text = EmergencyPageRules.changeText(row, "  Dr Shah, 01632 654321 ")!!
        val (added, writes) = EmergencyRules.addPlan(EmergencySection.CALL, text, some, 99, { "new" })
        assertFalse(added.refused)
        assertEquals("Updated GP", added.line)
        assertEquals(row.id, writes.single().first)
        val acct = EmergencyPageRules.line(v, EmergencyPageRules.lineKey("e$n"))!!
        val (refused, none) = EmergencyRules.addPlan(EmergencySection.ACCOUNTS, EmergencyPageRules.changeText(acct, "Aviva 12345678")!!, some, 99, { "new" })
        assertTrue(refused.refused)
        assertTrue(none.isEmpty())
        assertNull(EmergencyPageRules.changeText(row, "   "))
    }

    /**
     * Walk-through 2026-12-20 A2 (g20 1): the line's sheet field holds its details (empty for a name alone), its hint
     * names the line (never a phone number under Wills), and Save shows only once what's typed differs.
     */
    @Test
    fun theSheetSFieldHoldsTheDetailsWithItsOwnHintAndSavesOnlyAChange() {
        val v = EmergencyRules.view(some)
        val rows = v.groups.flatMap { it.rows }
        val withDetail = rows.first { it.detail != null }
        assertEquals(withDetail.detail!!.trim(), EmergencyPageRules.fieldValue(withDetail))
        assertEquals("New details for ${withDetail.title}", EmergencyPageRules.changeHint(withDetail))
        assertFalse(EmergencyPageRules.changeHint(withDetail).contains("01632"))
        assertFalse(EmergencyPageRules.canSave(withDetail, " ${withDetail.detail} "))
        assertNull(EmergencyPageRules.changeText(withDetail, withDetail.detail!!))
        assertTrue(EmergencyPageRules.canSave(withDetail, "Somewhere new"))
        val nameOnly = EmergencyRules.view(listOf(entry(EmergencySection.DOCUMENTS, "Wills"))).groups.flatMap { it.rows }.single()
        assertEquals("", EmergencyPageRules.fieldValue(nameOnly))
        assertFalse(EmergencyPageRules.canSave(nameOnly, ""))
        assertEquals("Wills: loft, blue box", EmergencyPageRules.changeText(nameOnly, "loft, blue box"))
        assertEquals("Save", EmergencyPageRules.SAVE)
    }

    /** Found and fixing, week 7, A15: "4 lines" over the three counts; the partner's read-only card keeps who keeps it. */
    @Test
    fun noCountUnderTheHeaderButThePartnerStillSeesWhoKeepsIt() {
        assertNull(EmergencyPageRules.headerLine(EmergencyRules.view(some)))
        assertEquals(EmergencyRules.SHARED_SUMMARY, EmergencyPageRules.headerLine(EmergencyRules.view(some, viewer = "partner")))
        assertNull(EmergencyPageRules.headerLine(EmergencyView.EMPTY))
    }

    /** Week 9, A8 (g20 2): "None / accounts yet" and "None / placed yet" had no subject; each empty tile reads whole. */
    @Test
    fun aTileWithNothingToCountReadsAsOneSentence() {
        val p = EmergencyPageRules.page(EmergencyRules.view(listOf(entry(EmergencySection.CALL, "GP", "Dr Patel, 01632 123456"))))
        assertEquals(listOf("1 to call", "Nothing placed yet", "No key accounts yet"), p.tiles.map { "${it.number} ${it.label}" })
        val onlyAccounts = EmergencyPageRules.page(EmergencyRules.view(listOf(entry(EmergencySection.ACCOUNTS, "Home insurance"))))
        assertEquals("No one to call yet", onlyAccounts.tiles.first().let { "${it.number} ${it.label}" })
        (p.tiles + onlyAccounts.tiles).forEach { t -> assertTrue(LifePageRules.readsWhole(t), "${t.number} / ${t.label}") }
    }

    /** Week 9, A8 (g20 3): with only a GP, an empty part is said by its tile; its card says only how to fill it. */
    @Test
    fun anEmptyPartIsSaidByItsTileAndItsCardSaysHowToFillIt() {
        val p = EmergencyPageRules.page(EmergencyRules.view(listOf(entry(EmergencySection.CALL, "GP", "Dr Patel, 01632 123456"))))
        val empties = p.cards.filter { it.rows.isEmpty() }
        assertEquals(listOf("documents", "accounts"), empties.map { it.key })
        empties.forEach { c ->
            val line = c.empty!!
            EmergencyPageRules.EMPTY_SAID_BY_TILE.forEach { w -> assertFalse(w in line, "\"$line\" says \"$w\" under its tile") }
            assertFalse(line.lowercase().startsWith("no"), line)
            assertTrue(line.startsWith("Tap + Add and pick “"), line)
            // The part's own example, so the card adds something the tile doesn't.
            assertTrue(EmergencySection.of(c.key)!!.hint in line, line)
        }
        // The tiles still say the two parts are empty, once each.
        assertEquals(listOf("Nothing placed yet", "No key accounts yet"), p.tiles.drop(1).map { "${it.number} ${it.label}" })
    }
}
