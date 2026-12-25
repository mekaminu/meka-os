package os.meka.core.domain

/**
 * Found and fixing, week 9, A15 (walk-through 2026-12-20, g07 10, "the Day list's and Calendar's many", the event
 * detail half): an event's detail drew gold on its Close, every action pill (Prep task, Kit reminder, Hide from my day,
 * Edit, the late drafts, Save and Edit result, the score's − and +), Open in Maps, Open in Google Calendar, the
 * "In 25 min" status, a fixture's calendar line, an edit refusal's line, "Allow on time" and the clash chooser's
 * "Yours", beside the filled gold Join.
 *
 * The event detail keeps **one gold, Join** (a filled pill, only when the event has a call link): it is the one thing
 * you came to the sheet to do. Without a call link nothing on the sheet is gold, as the whole-email reader opens
 * ([MailReaderGold]): the event is context you read, and its actions are quiet answers. Everything else is in the
 * page's inks:
 *
 * - Close is the strong ink, as every page's ([PageCloseRules.CLOSE_IS_GOLD]);
 * - the action pills are outlined in the strong ink;
 * - Open in Maps and Open in Google Calendar / Outlook are the strong ink;
 * - the status ("In 25 min", "Now · ends 15:00") while it is soon is the strong ink (later, its dim grey as before);
 * - a fixture's calendar line is the strong ink, as the Calendar's fixture line ([CalendarGold.FIXTURE_LINE_IS_GOLD]);
 * - a refused edit's line, "Allow on time" and the clash chooser's "Yours" are the strong ink;
 * - Delete anyway stays the critical red.
 *
 * Non-AI and pure; the Fold and the Mac both draw from here.
 */
object EventDetailGold {
    /** Join, the filled pill for a call link: the sheet's one gold. */
    const val JOIN_IS_GOLD = true

    const val CLOSE_IS_GOLD = false
    /** Prep task, Kit reminder, Hide/Show in my day, Edit, the late drafts, the result's Save and Edit, − and +. */
    const val ACTION_PILLS_ARE_GOLD = false
    /** Open in Maps and Open in Google Calendar / Outlook. */
    const val OPEN_LINKS_ARE_GOLD = false
    /** The status line while the event is now or within the hour. */
    const val STATUS_IS_GOLD = false
    /** A fixture's calendar line. */
    const val FIXTURE_LINE_IS_GOLD = false
    /** An edit's line when it needs Meka (a refusal). */
    const val EDIT_NOTE_IS_GOLD = false
    /** "Reminders may be up to 5 min late · Allow on time". */
    const val ALLOW_ON_TIME_IS_GOLD = false
    /** The clash chooser's "Yours" label and its Keep mine. */
    const val CLASH_MINE_IS_GOLD = false

    /** Whether anything beside Join is gold: never. */
    fun anyGoldBesideJoin(): Boolean = CLOSE_IS_GOLD || ACTION_PILLS_ARE_GOLD || OPEN_LINKS_ARE_GOLD || STATUS_IS_GOLD ||
        FIXTURE_LINE_IS_GOLD || EDIT_NOTE_IS_GOLD || ALLOW_ON_TIME_IS_GOLD || CLASH_MINE_IS_GOLD

    /** How many gold things the sheet shows: Join when there is one, else none. */
    fun goldCount(hasJoin: Boolean): Int = listOf(hasJoin && JOIN_IS_GOLD, CLOSE_IS_GOLD, ACTION_PILLS_ARE_GOLD,
        OPEN_LINKS_ARE_GOLD, STATUS_IS_GOLD, FIXTURE_LINE_IS_GOLD, EDIT_NOTE_IS_GOLD, ALLOW_ON_TIME_IS_GOLD,
        CLASH_MINE_IS_GOLD).count { it }
}
