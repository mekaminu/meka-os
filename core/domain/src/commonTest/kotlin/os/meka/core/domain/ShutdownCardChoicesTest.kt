package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Walk-through week 5, A17: Shut down the day's evening card switch is an "Evening card" · "On" › row opening an
 * On · Off sheet, not a grey line with a Turn off pill.
 */
class ShutdownCardChoicesTest {
    @Test
    fun theRowSaysWhatIsInForce() {
        assertEquals("Evening card", ShutdownCardChoiceRules.row(off = false).title)
        assertEquals("On", ShutdownCardChoiceRules.row(off = false).value)
        assertEquals("Off", ShutdownCardChoiceRules.row(off = true).value)
        assertEquals("Evening card, Off. Opens the choices", ShutdownCardChoiceRules.row(off = true).spoken)
    }

    @Test
    fun onLeaveTheRowSaysSoUnderIt() {
        assertEquals("Not on annual leave days", ShutdownCardChoiceRules.under(off = false, onLeave = true))
        assertNull(ShutdownCardChoiceRules.under(off = false, onLeave = false))
        // Off on leave: nothing to add, Off says it.
        assertNull(ShutdownCardChoiceRules.under(off = true, onLeave = true))
    }

    @Test
    fun theSheetIsOnAndOffWithWhatEachDoes() {
        listOf(false, true).forEach { off ->
            val s = ShutdownCardChoiceRules.sheet(off)
            assertEquals("Evening card", s.title)
            assertEquals(listOf("On", "Off"), s.choices.map { it.label })
            assertEquals(listOf(if (off) "Off" else "On"), s.choices.filter { it.lit }.map { it.label })
            assertEquals(1, s.choices.count { it.spoken.endsWith(", chosen") })
            assertTrue(s.choices.all { it.line.isNotBlank() && !it.line.endsWith(".") })
            assertTrue(s.note.startsWith("Syncs"))
        }
        assertTrue(ShutdownCardChoiceRules.sheet(false).choices[0].line.contains("heads-up"))
        assertTrue(ShutdownCardChoiceRules.sheet(false).choices[1].line.contains("Ask → Daily"))
    }

    @Test
    fun aChoiceSetsOnlyAChange() {
        assertEquals(false, ShutdownCardChoiceRules.named(off = false, name = "off"))
        assertNull(ShutdownCardChoiceRules.named(off = false, name = "on"))
        assertEquals(true, ShutdownCardChoiceRules.named(off = true, name = "on"))
        assertNull(ShutdownCardChoiceRules.named(off = true, name = "off"))
        assertNull(ShutdownCardChoiceRules.named(off = true, name = "maybe"))
    }
}
