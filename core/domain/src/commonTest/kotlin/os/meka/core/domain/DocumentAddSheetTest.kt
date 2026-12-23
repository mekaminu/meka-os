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
}
