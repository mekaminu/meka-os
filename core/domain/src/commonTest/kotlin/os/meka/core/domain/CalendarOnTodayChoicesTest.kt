package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Walk-through week 5, A17: Calendars' ON TODAY switches are rows opening On · Off sheets. */
class CalendarOnTodayChoicesTest {
    private val rules = CalendarOnTodayChoiceRules
    private val kids = CalendarChoice("google|alex@example.com|Kids", "Kids", "Google · Personal", onToday = true, canRename = true)
    private fun NotifyChoiceSheet.lit() = choices.filter { it.lit }.map { it.label }

    @Test
    fun aCalendarIsARowSayingWhetherItsOnToday() {
        assertEquals(NotifyChoiceRow("Kids", "On", "Kids on Today, On. Opens the choices"), rules.row(kids))
        assertEquals("Off", rules.row(kids.copy(onToday = false)).value)
        assertEquals("Kids on Today", rules.spokenTitle(kids))
    }

    @Test
    fun itsSheetSaysWhatEachChoiceDoesWithTheOneInForceLit() {
        val s = rules.sheet(kids)
        assertEquals("Kids on Today", s.title)
        assertEquals(listOf("On", "Off"), s.choices.map { it.label })
        assertEquals(listOf("On"), s.lit())
        assertTrue(s.choices[0].spoken.endsWith(", chosen"))
        assertEquals(CalendarOnTodayChoiceRules.OFF_LINE, s.choices[1].line)
        assertEquals(listOf("Off"), rules.sheet(kids.copy(onToday = false)).lit())
        assertTrue("Calendar tab" in s.note)
    }

    @Test
    fun aCalendarWhoseAccountNeedsReconnectingSaysPausedNotOn() {
        // Found and fixing week 9, A4 (g08 7): Outlook "Access expired" over its calendar "On".
        val work = CalendarChoice("microsoft|alex.work@example.com|Calendar", "Outlook", "Outlook · main calendar", onToday = true)
        val expired = listOf(CalendarAccountRules.key("microsoft", "Alex.Work@example.com"))
        assertTrue(rules.paused(work, expired))
        assertEquals(false, rules.paused(kids, expired))
        assertEquals(false, rules.paused(work, emptyList()))
        // Another account whose address starts the same isn't caught.
        assertEquals(false, rules.paused(work.copy(key = "microsoft|alex.work@example.com.uk|Calendar"), expired))

        val row = rules.row(work, paused = true)
        assertEquals("Paused", row.value)
        assertEquals("Outlook on Today, On but not updating until you reconnect. Opens the choices", row.spoken)
        assertEquals("Off", rules.row(work.copy(onToday = false), paused = true).value)
        assertEquals(rules.row(work), rules.row(work, paused = false))

        assertEquals("Outlook · main calendar · not updating until you reconnect", rules.detail(work, paused = true))
        assertEquals("Outlook · main calendar", rules.detail(work, paused = false))

        val sheet = rules.sheet(work, paused = true)
        assertTrue(sheet.note.startsWith("Its account's access expired"))
        assertTrue("Calendar tab" in sheet.note)
        assertEquals(listOf("On"), sheet.lit())
        assertEquals(rules.sheet(work), rules.sheet(work, paused = false))
    }

    @Test
    fun aChoiceWritesOnlyWhatChanges() {
        assertEquals(false, rules.named(true, CallChoiceRules.OFF))
        assertEquals(true, rules.named(false, CallChoiceRules.ON))
        assertNull(rules.named(true, CallChoiceRules.ON))
        assertNull(rules.named(false, "maybe"))
    }

    @Test
    fun aRenamedCalendarIsTitledByItsNewName() {
        val home = kids.copy(label = "Home", defaultLabel = "Kids")
        assertEquals("Home", rules.row(home).title)
        assertEquals("Home on Today", rules.sheet(home).title)
    }
}

/** Walk-through week 5, A17: Calendars' Rename opens a one-line sheet, not a box unfolding on the page. */
class CalendarRenameTest {
    private val rules = CalendarRenameRules
    private val kids = CalendarChoice("google|alex@example.com|Kids", "Kids", "Google · alex@example.com", onToday = true, canRename = true)
    private val mine = CalendarChoice("google|alex@example.com|Personal", "Home stuff", "Google · alex@example.com", onToday = true,
        defaultLabel = "Personal", canRename = true)

    @Test
    fun theSheetNamesTheCalendarAndSaysOnlyNavilifesNameChanges() {
        val s = rules.sheet(kids)
        assertEquals("Rename Kids", s.title)
        assertEquals("Kids", s.hint)
        assertEquals("Name for Kids", s.spokenHint)
        assertEquals("Save", s.addLabel)
        assertEquals("Only in Navilife: the calendar keeps its name in Google. Empty goes back to Kids.", s.note)
        assertEquals("its app", rules.home(kids.copy(detail = null)))
        assertEquals("its app", rules.home(kids.copy(detail = "FC Barcelona")))
    }

    @Test
    fun theFieldStartsWithHisOwnNameOrEmpty() {
        assertEquals("", rules.initial(kids))
        assertEquals("Home stuff", rules.initial(mine))
    }

    @Test
    fun saveLightsOnlyForAChange() {
        assertTrue(!rules.canSave("", kids))
        assertTrue(!rules.canSave("  Kids ", kids), "the default typed is no change")
        assertTrue(rules.canSave("School run", kids))
        assertTrue(!rules.canSave("Home   stuff", mine), "the same name, spaces aside")
        assertTrue(rules.canSave("", mine), "empty goes back to the default")
        assertTrue(rules.canSave("Personal", mine), "the default typed goes back to it")
        assertTrue(rules.canSave("Family", mine))
    }
}
