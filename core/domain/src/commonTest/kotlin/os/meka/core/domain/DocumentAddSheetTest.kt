package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Walk-through week 5, A17: the Vault's add box is a "+ Add a document" row opening its sheet. */
class DocumentAddSheetTest {
    @Test
    fun theRowSaysWhatItAsksFor() {
        assertEquals(GoalAddRow("+ Add a document", "Its name and the day it runs out"), DocumentRules.addRow(0))
        assertEquals("+ Add another document", DocumentRules.addRow(2).label)
    }

    @Test
    fun theSheetOffersAKindNotOnTheListYet() {
        val sheet = DocumentRules.addSheet(DocumentRules.addHint(listOf(DocKind.PASSPORT)))
        assertEquals("Add a document", sheet.title)
        assertEquals("Driving licence 12 Nov 2031", sheet.hint)
        assertEquals(DocumentRules.ADD_SPOKEN, sheet.spokenHint)
        assertEquals("Add", sheet.addLabel)
        // Week 6, A17: "no document numbers" is the page's note, said once there, not again in the sheet.
        assertTrue(sheet.note.isEmpty())
        assertTrue("no document numbers" in DocumentRules.NOTE)
    }

    @Test
    fun addLightsOnceSomethingIsTypedAndNotWhileAdding() {
        assertFalse(DocumentRules.canAdd("", busy = false))
        assertFalse(DocumentRules.canAdd("   ", busy = false))
        assertFalse(DocumentRules.canAdd("Railcard 05/2027", busy = true))
        assertTrue(DocumentRules.canAdd("Railcard 05/2027", busy = false))
    }

    @Test
    fun aRefusalStaysInTheSheetAndWhatWasKeptInItsOwnCard() {
        val refused = DocumentAdded(DocumentRules.NOT_READ, refused = true)
        val kept = DocumentAdded("Added Railcard · runs out May 2027", refused = false, id = "d1")
        assertEquals(DocumentRules.NOT_READ, DocumentRules.sheetProblem(refused))
        assertNull(DocumentRules.rowSaid(refused, "d1"))
        assertNull(DocumentRules.sheetProblem(kept))
        assertTrue(DocumentRules.ADDED_IN_ROW)
        // Walk-through 2026-12-20 A11 (g22 8): the kept line is the kept document's card's last line, on no other row.
        assertEquals(kept.line, DocumentRules.rowSaid(kept, "d1"))
        assertNull(DocumentRules.rowSaid(kept, "d2"))
        assertNull(DocumentRules.rowSaid(DocumentAdded("Added Railcard", refused = false), "d1"))
        assertNull(DocumentRules.rowSaid(null, "d1"))
        assertNull(DocumentRules.sheetProblem(null))
    }

    @Test
    fun theCardSaysTheExpiryOnceAndOnlyWhatIsNew() {
        // Walk-through 2026-12-27 A11 (g25 4): the card above already says "Expires Mon 31 May 2027" and what's left.
        assertTrue(DocumentRules.CARD_SAYS_EXPIRY_ONCE)
        val today = CivilDate.toEpochDay(2026, 10, 21)
        val railcard = DocumentEntry("Railcard", DocKind.RAILCARD, CivilDate.toEpochDay(2027, 5, 31))
        assertEquals("Added · Navilife reminds you from Mon 17 May 2027", DocumentRules.cardLine(railcard, today, replaced = false))
        assertEquals("Updated · Navilife reminds you from Mon 17 May 2027", DocumentRules.cardLine(railcard, today, replaced = true))
        // The longer line (said aloud, and where no card shows) keeps the date.
        assertTrue(DocumentRules.addedLine(railcard, today, replaced = false).contains("expires Mon 31 May 2027"))
        assertFalse(DocumentRules.cardLine(railcard, today, replaced = false).contains("expires", ignoreCase = true))
        // Renew now, run out and no expiry are the card's status already: the line is the verb alone.
        val soon = DocumentEntry("Railcard", DocKind.RAILCARD, today + 5)
        assertEquals("Added", DocumentRules.cardLine(soon, today, replaced = false))
        assertEquals("Added", DocumentRules.cardLine(DocumentEntry("Railcard", DocKind.RAILCARD, today - 3), today, replaced = false))
        assertEquals("Added", DocumentRules.cardLine(DocumentEntry("Birth certificate", DocKind.CERTIFICATE, null), today, replaced = false))
        // The card takes the shorter line; an older result without one keeps its line.
        val kept = DocumentAdded("Added Railcard · expires Mon 31 May 2027 · Navilife reminds you from Mon 17 May 2027", refused = false, id = "d1",
            card = "Added · Navilife reminds you from Mon 17 May 2027")
        assertEquals(kept.card, DocumentRules.rowSaid(kept, "d1"))
    }
}
