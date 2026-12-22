package os.meka.core.domain

/**
 * A connected mail account's label as a row opening a sheet (walk-through week 5, A17: no open chip rows on a page; each
 * account card on Mail had an open "Personal · Business · Outlook" chip row beside Disconnect). The row is "Label" ·
 * "Personal" ›; the sheet lists the three, the one in use lit, each saying what being that label does: Business is the
 * account whose mail waits during protected time ([ProtectedMailRules]). Reuses
 * Notifications' row and sheet shapes. Pure; nothing stored.
 */
object MailLabelChoiceRules {
    const val TITLE = "Label"
    const val SHEET_TITLE = "What this account is for"
    const val NOTE = "The name Navilife shows beside this account's mail on Today and Needs you. Synced, so the Mac has the same."

    /**
     * Week 9, A7 (g02 9): "Outlook" is where mail comes from, not what it is for, yet the Label row read "Outlook" and
     * its sheet offered it beside Personal and Business. The row and sheet now say only the two purposes. The stored
     * label is unchanged (an Outlook account keeps [MailLabel.OUTLOOK], so its card is still "Outlook" and its mail
     * still finds its account): [MailLabel.OUTLOOK] reads as Personal, which is what it does, and Personal picked on an
     * Outlook account stores [MailLabel.OUTLOOK] again ([named]).
     */
    val PURPOSES: List<MailLabel> = listOf(MailLabel.PERSONAL, MailLabel.BUSINESS)

    /** What [label] is for: Business, or Personal (an Outlook label is personal mail). */
    fun purpose(label: MailLabel): MailLabel = if (label == MailLabel.BUSINESS) MailLabel.BUSINESS else MailLabel.PERSONAL

    /** "Label" · "Personal". */
    fun row(label: MailLabel): NotifyChoiceRow {
        val p = purpose(label)
        return NotifyChoiceRow(TITLE, p.label, "Label, ${p.label}. Opens the choices")
    }

    /** Each purpose, what it does, the one in use lit. */
    fun sheet(label: MailLabel): NotifyChoiceSheet = NotifyChoiceSheet(SHEET_TITLE, NOTE, PURPOSES.map { l ->
        val lit = l == purpose(label)
        val line = line(l)
        NotifyChoice(l.name, l.label, line, lit, "${l.label}, $line" + if (lit) ", chosen" else "")
    })

    /** What being [l] does. */
    fun line(l: MailLabel): String = when (purpose(l)) {
        MailLabel.BUSINESS -> "Work mail · Protected time can hold it till morning"
        else -> "Your own mail · shows as it comes, even in protected time"
    }

    /** The label a choice picks on a Gmail account, or null when it isn't one or is the purpose in use. */
    fun named(label: MailLabel, name: String): MailLabel? = named(label, MailProviders.GMAIL, name)

    /**
     * The label to store when [name] is picked on a [provider] account, or null when it isn't a purpose or is the one in
     * use. Personal on an Outlook account is [MailLabel.OUTLOOK], its own default, so its card stays "Outlook".
     */
    fun named(label: MailLabel, provider: String, name: String): MailLabel? {
        val picked = PURPOSES.firstOrNull { it.name == name } ?: return null
        if (picked == purpose(label)) return null
        return if (picked == MailLabel.PERSONAL && provider == MailProviders.OUTLOOK) MailLabel.OUTLOOK else picked
    }
}
