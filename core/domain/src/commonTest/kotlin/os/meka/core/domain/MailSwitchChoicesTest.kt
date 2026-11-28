package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Walk-through week 5, A17 and mail finding g2b 12: Mail's Autopilot, Mark tidied mail as read and Mark an email read
 * when I open it are rows opening On · Off sheets, not cards with a Turn off / Turn on pill and How it works.
 */
class MailSwitchChoicesTest {
    private fun panel(on: Boolean = true, markRead: Boolean = true, reader: Boolean = false, paused: Boolean = false) =
        MailAutopilotPanelRules.panel(MailAutopilotSetting(on, null, markRead, reader), paused)

    @Test
    fun eachRowSaysWhatIsInForce() {
        val p = panel()
        assertEquals("Autopilot", MailChoiceRules.switchRow(MailChoiceRules.AUTOPILOT, p)?.title)
        assertEquals("On", MailChoiceRules.switchRow(MailChoiceRules.AUTOPILOT, p)?.value)
        assertEquals("Mark tidied mail as read, On. Opens the choices", MailChoiceRules.switchRow(MailChoiceRules.MARK_READ, p)?.spoken)
        assertEquals("Off", MailChoiceRules.switchRow(MailChoiceRules.READER_READ, p)?.value)
        assertEquals("Off", MailChoiceRules.switchRow(MailChoiceRules.AUTOPILOT, panel(on = false))?.value)
        assertNull(MailChoiceRules.switchRow("nope", p))
        MailChoiceRules.SWITCHES.forEach { assertNull(MailChoiceRules.switchUnder(it, p), it) }
    }

    @Test
    fun pausedAutopilotSaysPausedAndWhyButKeepsOnLit() {
        val p = panel(paused = true)
        assertEquals("Paused", MailChoiceRules.switchRow(MailChoiceRules.AUTOPILOT, p)?.value)
        assertEquals(MailAutopilotPanelRules.PAUSED_SHORT, MailChoiceRules.switchUnder(MailChoiceRules.AUTOPILOT, p))
        val sheet = MailChoiceRules.switchSheet(MailChoiceRules.AUTOPILOT, p)!!
        assertEquals(listOf("On"), sheet.choices.filter { it.lit }.map { it.label })
        assertTrue(sheet.note.contains("Resume in What Navilife may do"))
        // Off while paused just says Off: nothing to resume.
        assertEquals("Off", MailChoiceRules.switchRow(MailChoiceRules.AUTOPILOT, panel(on = false, paused = true))?.value)
        assertNull(MailChoiceRules.switchUnder(MailChoiceRules.AUTOPILOT, panel(on = false, paused = true)))
        // The other two aren't paused by the kill switch's wording.
        assertEquals("On", MailChoiceRules.switchRow(MailChoiceRules.MARK_READ, p)?.value)
    }

    @Test
    fun eachSheetIsOnAndOffWithWhatEachDoes() {
        val p = panel(reader = true)
        MailChoiceRules.SWITCHES.forEach { key ->
            val s = MailChoiceRules.switchSheet(key, p)!!
            assertEquals(listOf("On", "Off"), s.choices.map { it.label }, key)
            assertEquals(listOf("On"), s.choices.filter { it.lit }.map { it.label }, key)
            assertTrue(s.choices.all { it.line.isNotBlank() && !it.line.startsWith("On ·") && !it.line.startsWith("Off ·") }, key)
            assertEquals(1, s.choices.count { it.spoken.endsWith(", chosen") }, key)
            assertTrue(s.note.startsWith("Syncs"), key)
            assertEquals(MailChoiceRules.switchRow(key, p)?.title, s.title, key)
        }
        assertTrue(MailChoiceRules.switchSheet(MailChoiceRules.AUTOPILOT, p)!!.choices.first().line.contains("Undo"))
        assertNull(MailChoiceRules.switchSheet("nope", p))
    }

    @Test
    fun aChoiceSetsOnlyAChange() {
        val p = panel()
        assertEquals(false, MailChoiceRules.switchNamed(MailChoiceRules.AUTOPILOT, p, "off"))
        assertNull(MailChoiceRules.switchNamed(MailChoiceRules.AUTOPILOT, p, "on"))
        assertEquals(true, MailChoiceRules.switchNamed(MailChoiceRules.READER_READ, p, "on"))
        assertNull(MailChoiceRules.switchNamed(MailChoiceRules.MARK_READ, p, "maybe"))
        assertNull(MailChoiceRules.switchNamed("nope", p, "off"))
    }
}
