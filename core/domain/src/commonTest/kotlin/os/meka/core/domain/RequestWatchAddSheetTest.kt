package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Walk-through week 5, A17: Work mode's Watch for requests adds through card rows, the group's opening a sheet. */
class RequestWatchAddSheetTest {
    @Test
    fun theRowsSayWhatTheyAdd() {
        assertEquals("+ Add from contacts", RequestWatchRules.addPersonRow.label)
        assertTrue("Needs you" in RequestWatchRules.addPersonRow.line)
        assertEquals("+ Add from contacts", RequestWatchRules.addToListRow.label)
        assertEquals("+ Add a group chat", RequestWatchRules.addGroupRow.label)
        assertTrue("WhatsApp" in RequestWatchRules.addGroupRow.line)
    }

    @Test
    fun theSheetAsksForTheGroupsNameWithAnExample() {
        val sheet = RequestWatchRules.groupSheet
        assertEquals("Watch a group chat", sheet.title)
        assertEquals(RequestWatchRules.GROUP_SPOKEN, sheet.spokenHint)
        assertEquals("Add", sheet.addLabel)
        assertTrue("Remove" in sheet.note)
        // The example is a name the list would keep.
        assertEquals(RequestWatchRules.GROUP_EXAMPLE, RequestWatchRules.clean(sheet.hint))
    }

    @Test
    fun addLightsOnceANameIsTyped() {
        assertFalse(RequestWatchRules.canAddGroup(""))
        assertFalse(RequestWatchRules.canAddGroup("   "))
        assertTrue(RequestWatchRules.canAddGroup("Book club"))
    }

    @Test
    fun aGroupAlreadyWatchedIsSaidInTheSheetUnderAnySpelling() {
        val watch = RequestWatch(groups = setOf("Book club"))
        assertEquals(RequestWatchRules.ALREADY_WATCHED, RequestWatchRules.groupProblem(watch, "  book   CLUB "))
        assertNull(RequestWatchRules.groupProblem(watch, "Football parents"))
        assertNull(RequestWatchRules.groupProblem(watch, ""))
        // And adding it again changes nothing.
        assertEquals(watch, RequestWatchRules.addGroup(watch, "book club"))
    }
}
