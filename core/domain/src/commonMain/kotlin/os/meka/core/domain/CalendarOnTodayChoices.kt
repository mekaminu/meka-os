package os.meka.core.domain

/**
 * Calendars' ON TODAY without open switches (walk-through week 5, A17). Each calendar was a switch row with an On/Off
 * pill; it is now a card row (its name and line, "On" ›) opening the choice sheet "Kids on Today" of On · Off, the one
 * in force lit, each saying what it does to that calendar's events; a choice writes what the switch wrote (hide or show)
 * and closes the sheet. Rename stays beside the value. Reuses [NotifyChoiceRow], [NotifyChoice], [NotifyChoiceSheet].
 * Pure; nothing new stored.
 */
object CalendarOnTodayChoiceRules {
    const val NOTE = "Syncs with your other devices. The Calendar tab and Search always show its events."
    const val ON_LINE = "Its events show on Today and in your day: Up next, the brief and Plan my day"
    const val OFF_LINE = "Its events stay in the Calendar tab only, off Today and your day"

    /** The row: "Kids" · "On", spoken "Kids on Today, On. Opens the choices". */
    fun row(c: CalendarChoice): NotifyChoiceRow {
        val value = valueOf(c.onToday)
        return NotifyChoiceRow(c.label, value, "${spokenTitle(c)}, $value. Opens the choices")
    }

    /** What the row says it is, for screen readers and tests: "Kids on Today". */
    fun spokenTitle(c: CalendarChoice): String = "${c.label} on Today"

    /** Its sheet: "Kids on Today", On shows its events in my day, Off keeps them in the Calendar tab only. */
    fun sheet(c: CalendarChoice): NotifyChoiceSheet = NotifyChoiceSheet(
        spokenTitle(c), NOTE,
        listOf(
            choice(CallChoiceRules.ON, CallChoiceRules.ON_LABEL, ON_LINE, c.onToday),
            choice(CallChoiceRules.OFF, CallChoiceRules.OFF_LABEL, OFF_LINE, !c.onToday),
        ),
    )

    /** True to show it on Today, false to hide it; null when [name] isn't a choice or is already in force. */
    fun named(onToday: Boolean, name: String): Boolean? = CallChoiceRules.named(onToday, name)

    private fun valueOf(on: Boolean) = if (on) CallChoiceRules.ON_LABEL else CallChoiceRules.OFF_LABEL

    private fun choice(name: String, label: String, line: String, lit: Boolean) =
        NotifyChoice(name, label, line, lit, "$label, $line" + if (lit) ", chosen" else "")
}

/**
 * Calendars' Rename without an open box on the page (walk-through week 5, A17). Rename unfolded a field under the
 * calendar's row in place; it now opens the one-line sheet the other pages use ([GoalAddSheet]): "Rename Kids", the
 * field starting with Meka's own name (empty when it has none, the default as its hint), a note that only Navilife's
 * name changes, Close · Save. Save stays dark until the name would change what's kept; empty goes back to the default.
 * Pure; it stores what the field stored ([CalendarRules.cleanName]).
 */
object CalendarRenameRules {
    const val SAVE = "Save"

    /** "Rename Kids": the sheet's title, and what the Rename button says to a screen reader. */
    fun title(c: CalendarChoice): String = "Rename ${c.label}"

    /** Where the calendar keeps its own name: "Google" from "Google · alex@example.com", else "its app". */
    fun home(c: CalendarChoice): String =
        c.detail?.substringBefore(" · ")?.trim()?.takeIf { it in CalendarRules.PROVIDER_NAMES } ?: "its app"

    fun note(c: CalendarChoice): String =
        "Only in Navilife: the calendar keeps its name in ${home(c)}. Empty goes back to ${c.defaultLabel}."

    fun sheet(c: CalendarChoice): GoalAddSheet =
        GoalAddSheet(title(c), c.defaultLabel, "Name for ${c.defaultLabel}", note(c), SAVE)

    /** What the field starts with: his own name, or empty (the default is the hint). */
    fun initial(c: CalendarChoice): String = if (c.renamed) c.label else ""

    /** The name kept now: his own, or null for the default. */
    private fun kept(c: CalendarChoice): String? = if (c.renamed) c.label else null

    /** Whether Save would change anything: the cleaned name differs from what's kept (the default typed counts as none). */
    fun canSave(typed: String, c: CalendarChoice): Boolean {
        val next = CalendarRules.cleanName(typed)?.takeUnless { it == c.defaultLabel }
        return next != kept(c)
    }
}
