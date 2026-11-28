package os.meka.core.domain

/**
 * Shut down the day's evening card switch as a row opening an On · Off sheet (walk-through week 5, A17: no Turn off /
 * Turn on pills on a page; Shut down's foot was a grey "Evening card · on · with a heads-up when the evening starts" line
 * with a small Turn off beside it). The row is "Evening card" · "On" ›, with "Not on annual leave days" under it while
 * he's on leave; the sheet lists On and Off, the one in force lit, each saying what it does. A choice writes what the
 * pill wrote (MekaCore.setShutdownCard) and closes the sheet. Reuses Notifications' row and sheet shapes.
 * Pure.
 */
object ShutdownCardChoiceRules {
    const val TITLE = "Evening card"
    const val ON_LINE = "Comes on Today at the end of each work day, or 20:00, with a heads-up; never on annual leave days"
    const val OFF_LINE = "No evening card or heads-up; Shut down the day is still here and in Ask → Daily"
    const val LEAVE_UNDER = "Not on annual leave days"
    const val NOTE = "Syncs with your other devices."

    /** "Evening card" · "On". */
    fun row(off: Boolean): NotifyChoiceRow {
        val value = if (off) CallChoiceRules.OFF_LABEL else CallChoiceRules.ON_LABEL
        return NotifyChoiceRow(TITLE, value, "$TITLE, $value. Opens the choices")
    }

    /** The line under the row: only while he's on leave and the card is on, else nothing. */
    fun under(off: Boolean, onLeave: Boolean): String? = if (!off && onLeave) LEAVE_UNDER else null

    /** On · Off, the one in force lit, each saying what it does. */
    fun sheet(off: Boolean): NotifyChoiceSheet = NotifyChoiceSheet(
        TITLE, NOTE,
        listOf(
            choice(CallChoiceRules.ON, CallChoiceRules.ON_LABEL, ON_LINE, !off),
            choice(CallChoiceRules.OFF, CallChoiceRules.OFF_LABEL, OFF_LINE, off),
        ),
    )

    /** True to turn the card on, false off; null when [name] isn't a choice or is already in force. */
    fun named(off: Boolean, name: String): Boolean? = CallChoiceRules.named(!off, name)

    private fun choice(name: String, label: String, line: String, lit: Boolean) =
        NotifyChoice(name, label, line, lit, "$label, $line" + if (lit) ", chosen" else "")
}
