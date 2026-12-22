package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Walk-through week 5, A17: a mail account's label is a row opening a sheet, not an open chip row. */
class MailLabelChoicesTest {
    @Test fun theRowSaysTheLabelInUse() {
        val row = MailLabelChoiceRules.row(MailLabel.PERSONAL)
        assertEquals("Label", row.title)
        assertEquals("Personal", row.value)
        assertEquals("Business", MailLabelChoiceRules.row(MailLabel.BUSINESS).value)
    }

    @Test fun theSheetSaysWhatEachLabelDoes() {
        val sheet = MailLabelChoiceRules.sheet(MailLabel.BUSINESS)
        assertEquals(listOf("Personal", "Business"), sheet.choices.map { it.label })
        assertEquals(listOf("Business"), sheet.choices.filter { it.lit }.map { it.label })
        assertTrue(sheet.choices[1].line.contains("Protected time can hold it till morning"))
        assertEquals("Business, " + sheet.choices[1].line + ", chosen", sheet.choices[1].spoken)
        // Only Business is held in protected time, as ProtectedMailRules holds only the Business account's mail.
        assertEquals(1, sheet.choices.count { it.line.contains("hold it") })
    }

    @Test fun pickingTheLabelInUseDoesNothing() {
        assertEquals(MailLabel.BUSINESS, MailLabelChoiceRules.named(MailLabel.PERSONAL, "BUSINESS"))
        assertNull(MailLabelChoiceRules.named(MailLabel.PERSONAL, "PERSONAL"))
        assertNull(MailLabelChoiceRules.named(MailLabel.PERSONAL, "WORK"))
    }

    @Test fun outlookIsWhereMailComesFromNotWhatItIsFor() {
        // Week 9, A7 (g02 9): an Outlook account's Label reads Personal, and its sheet never offers "Outlook".
        val row = MailLabelChoiceRules.row(MailLabel.OUTLOOK)
        assertEquals("Personal", row.value)
        assertEquals("Label, Personal. Opens the choices", row.spoken)
        MailLabel.entries.forEach { l ->
            val sheet = MailLabelChoiceRules.sheet(l)
            assertTrue(sheet.choices.none { it.label == "Outlook" || it.line.contains("Outlook") }, l.name)
            assertEquals(1, sheet.choices.count { it.lit }, l.name)
        }
        assertEquals(listOf("Personal"), MailLabelChoiceRules.sheet(MailLabel.OUTLOOK).choices.filter { it.lit }.map { it.label })
    }

    @Test fun personalOnAnOutlookAccountKeepsItsOutlookLabel() {
        // Business and back: the stored label returns to Outlook, so the card is "Outlook" again and its mail still matches.
        assertEquals(MailLabel.BUSINESS, MailLabelChoiceRules.named(MailLabel.OUTLOOK, MailProviders.OUTLOOK, "BUSINESS"))
        assertEquals(MailLabel.OUTLOOK, MailLabelChoiceRules.named(MailLabel.BUSINESS, MailProviders.OUTLOOK, "PERSONAL"))
        assertEquals(MailLabel.PERSONAL, MailLabelChoiceRules.named(MailLabel.BUSINESS, MailProviders.GMAIL, "PERSONAL"))
        assertNull(MailLabelChoiceRules.named(MailLabel.OUTLOOK, MailProviders.OUTLOOK, "PERSONAL"))
        assertNull(MailLabelChoiceRules.named(MailLabel.OUTLOOK, MailProviders.GMAIL, "PERSONAL"))
        assertNull(MailLabelChoiceRules.named(MailLabel.BUSINESS, MailProviders.OUTLOOK, "OUTLOOK"))
        assertEquals("Outlook", MailAccountRules.title(MailLabelChoiceRules.named(MailLabel.BUSINESS, MailProviders.OUTLOOK, "PERSONAL")!!, MailProviders.OUTLOOK))
    }
}
