package os.meka.core.domain

/**
 * Calendar editing, slice 1 (build plan M1 "Edit your calendars from MEKA"): the per-account permission. Non-AI, pure.
 *
 * An account is read-only until the owner taps **Allow editing** on it in Calendars; that reconnects the account and
 * asks the provider for the write permission (Google `calendar.events`, Microsoft `Calendars.ReadWrite`). The server
 * records whether the permission was actually granted and never writes to a calendar that hasn't got it. **Stop
 * editing** gives the permission up at once (no consent needed), and the server goes back to reading only.
 */
object CalendarAccessRules {
    /** Providers whose events MEKA can change once allowed (the public feeds are never editable). */
    val EDITABLE_PROVIDERS = setOf("google", "microsoft")

    fun offersEditing(provider: String): Boolean = provider in EDITABLE_PROVIDERS

    /**
     * The line under an account's status in Calendars, or null for feeds. Walk-through week 7, A11: read-only is said
     * once, here, beside Allow editing ("Read-only · Navilife only reads this calendar" said it twice, and the
     * screen's line a third time).
     */
    fun line(provider: String, canEdit: Boolean, needsReconnect: Boolean = false): String? = when {
        !offersEditing(provider) -> null
        needsReconnect -> null // the reconnect line says enough
        canEdit -> "Editing allowed · events you add or change in Navilife go to ${providerName(provider)}"
        else -> READ_ONLY
    }

    /** The account's action: allow editing (asks the provider), stop editing (at once), or none for feeds. */
    fun action(provider: String, canEdit: Boolean, needsReconnect: Boolean = false): CalendarAccessAction? = when {
        !offersEditing(provider) || needsReconnect -> null
        canEdit -> CalendarAccessAction.STOP_EDITING
        else -> CalendarAccessAction.ALLOW_EDITING
    }

    /** Reconnecting an expired account keeps what it had: one that could edit asks for editing again. */
    fun reconnectAsksEditing(canEdit: Boolean): Boolean = canEdit

    /** What a read-only account's line says. */
    const val READ_ONLY = "Read-only"

    /**
     * The screen's line under its title. Walk-through week 7, A11: it no longer says "Read-only." too; each account's
     * own line says it beside its Allow editing.
     */
    fun header(anyEditable: Boolean): String =
        if (anyEditable) "Events appear in Today on all your devices. Editing is on only where you allowed it."
        else "Events appear in Today on all your devices."

    /** What the browser hand-off says before the provider's page opens (so the permission screen isn't a surprise). */
    fun allowNote(provider: String): String =
        "${providerName(provider)} will ask to let Navilife see, add, change and delete events. Keep it ticked to allow editing."

    /** After Stop editing. */
    fun stoppedLine(provider: String): String = "Editing off · Navilife only reads ${providerName(provider)} now"

    fun providerName(provider: String): String = when (provider) {
        "google" -> "Google"
        "microsoft" -> "Outlook"
        else -> provider
    }
}

/**
 * Found and fixing, week 8, A9: Calendars had no clear way to connect one (a bare "No calendars connected yet." and two
 * gold buttons at the very foot, under the weather). The page now takes the Life pages' shape: its title with an ⓘ that
 * holds the help, one + Add opening "Connect a calendar" (Google or Outlook), and while nothing is connected an empty
 * card whose button opens the same sheet (+ Add then steps aside, [LifePageRules.addShown]).
 */
object CalendarsPageRules {
    const val TITLE = "Calendars"
    const val EMPTY_LINE = "No calendars connected yet"
    const val CONNECT = "Connect a calendar"
    const val SHEET_TITLE = CONNECT

    const val CONNECT_HELP = "Connecting opens Google's or Microsoft's own sign-in page; Navilife never sees your password. " +
        "Each calendar is read-only until you allow editing."
    const val WEATHER_HELP = "Weather: home and work are the towns for Today's weather line, the brief and Ask. " +
        "Only the names are sent to Open-Meteo."

    /**
     * What the ⓘ unfolds, a paragraph each (week 8, A15, walk-through 2026-12-13: help in sentences on Calendars, which
     * stood open under On Today, the phone's calendars, Weather and Where I am now): where events go; how connecting works
     * (the provider's own page, never his password); then, only for what is on the page, On Today ([onToday], its rows
     * show), the phone's own calendars ([phone], some are listed), the weather's towns, and on the Fold what Where I am
     * now shares. The [mac] has no phone calendars and no Where I am now, and calls the Calendar tab a section.
     */
    fun info(anyEditable: Boolean, onToday: Boolean, phone: Boolean, mac: Boolean): String = listOfNotNull(
        CalendarAccessRules.header(anyEditable),
        CONNECT_HELP,
        "On Today: ${if (mac) CalendarRules.ON_TODAY_HINT_MAC else CalendarRules.ON_TODAY_HINT}".takeIf { onToday },
        PhoneCalendarRules.ONLY_HERE.takeIf { phone && !mac },
        WEATHER_HELP,
        "Where I am now: ${HereRules.PRIVACY}".takeIf { !mac },
    ).joinToString(LifePageRules.PARAGRAPH)

    /** + Add's choices, in the order the page used to list its buttons. */
    val choices: List<AddChoice> = listOf(
        AddChoice("google", "Google Calendar", "Opens Google's sign-in page"),
        AddChoice("microsoft", "Outlook Calendar", "Opens Microsoft's sign-in page"),
    )

    /** The provider a choice connects, or null for a key that isn't one. */
    fun provider(key: String): String? = choices.firstOrNull { it.key == key }?.key

    /** While nothing is connected the empty card's button is the page's one add. */
    fun emptyCardAdds(connected: Int): Boolean = connected == 0
}

/**
 * Found and fixing week 9, A8 (g07 9): with no calendar connected the Calendar tab was "Nothing in your calendars for
 * the next 30 days" over empty days, with no way in. While [CalendarView.noCalendar], Week and Agenda show one raised
 * card under the header: [LINE] over [CONNECT] (the Calendars page's own words and button), which opens Calendars'
 * Connect a calendar; the summary line steps aside so it isn't said twice.
 */
object CalendarNoneRules {
    const val LINE = "${CalendarsPageRules.EMPTY_LINE}. Connect Google or Outlook and its events show here beside your tasks."
    const val CONNECT = CalendarsPageRules.CONNECT

    /** Whether the card shows on [view] (never while the tab is still loading). */
    fun shows(view: CalendarView): Boolean = view.noCalendar && view.sections.isNotEmpty()
}

enum class CalendarAccessAction(val label: String) {
    ALLOW_EDITING("Allow editing"),
    STOP_EDITING("Stop editing"),
}
