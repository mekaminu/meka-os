package os.meka.core.domain

/**
 * Mail's three one-choice settings as rows opening a sheet (walk-through week 5, A17: no open chip rows on a page; the
 * walk-through's mail finding 8 named Meeting prep's "Off 5 10 15 30 min" row). Ten-minute inbox (Morning · Evening ·
 * Off), Meeting prep (Off · 5 · 10 · 15 · 30 min) and Warranty reminders (Off · £50 · £100 · £250 · £500) were each a
 * title, a line and an open chip row. Each is now one card row ("Meeting prep" · "15 min") opening Notifications' choice
 * sheet: the choices with a line on what each does, the one in use lit; a choice saves and closes it. Pure; nothing new
 * stored.
 */
object MailChoiceRules {
    const val NOTE = "Syncs with your other devices."

    // ---- Ten-minute inbox ----

    fun momentRow(t: MailMomentTime): NotifyChoiceRow = row(MailMomentRules.TITLE, t.label)

    fun momentLine(t: MailMomentTime): String = when (t) {
        MailMomentTime.OFF -> "No ten minutes offered; From your mail still lists what needs you"
        else -> "From ${LocalClock.formatMinute(t.minute!!)}, Needs you offers a few minutes to clear what needs you"
    }

    fun momentSheet(t: MailMomentTime): NotifyChoiceSheet = NotifyChoiceSheet(
        MailMomentRules.TITLE, NOTE,
        MailMomentTime.entries.map { choice(it.name, it.label, momentLine(it), it == t) },
    )

    fun moment(name: String): MailMomentTime? = MailMomentTime.entries.firstOrNull { it.name == name }

    // ---- Meeting prep ----

    fun prepRow(l: MeetingPrepLead): NotifyChoiceRow = row(MeetingPrepRules.TITLE, l.label)

    fun prepLine(l: MeetingPrepLead): String =
        if (l == MeetingPrepLead.OFF) "No prep on Today and no heads-up before meetings"
        else "${l.label} before a meeting with other people: who's coming, when you last met, your last emails and what's open"

    fun prepSheet(l: MeetingPrepLead): NotifyChoiceSheet = NotifyChoiceSheet(
        MeetingPrepRules.TITLE, NOTE,
        MeetingPrepLead.entries.map { choice(it.name, it.label, prepLine(it), it == l) },
    )

    fun prep(name: String): MeetingPrepLead? = MeetingPrepLead.entries.firstOrNull { it.name == name }

    // ---- Warranty reminders ----

    fun warrantyRow(w: MailWarrantyLevel): NotifyChoiceRow =
        row(MailWarrantyRules.TITLE, if (w == MailWarrantyLevel.OFF) w.label else "${w.label} or more")

    fun warrantyLine(w: MailWarrantyLevel): String =
        if (w == MailWarrantyLevel.OFF) "Receipts don't put warranty ends on Renewals; reminders already there stay"
        else "Orders of ${w.label} or more: Renewals reminds you a month before the warranty ends"

    fun warrantySheet(w: MailWarrantyLevel): NotifyChoiceSheet = NotifyChoiceSheet(
        MailWarrantyRules.TITLE, NOTE,
        MailWarrantyLevel.entries.map { choice(it.name, if (it == MailWarrantyLevel.OFF) it.label else "${it.label} or more", warrantyLine(it), it == w) },
    )

    fun warranty(name: String): MailWarrantyLevel? = MailWarrantyLevel.entries.firstOrNull { it.name == name }

    // ---- The three switches (walk-through week 5, A17 and mail finding g2b 12) ----
    //
    // Autopilot, Mark tidied mail as read and Mark an email read when I open it were cards with a Turn off / Turn on pill,
    // a "How it works" link (a "Hide" where there was nothing more to say) and dead space over the pill on the cover,
    // while Obi on calls and every other Settings page used rows. Each is now one card row ("Autopilot" · "On" ›) opening
    // the shared choice sheet of On · Off, the one in force lit, each saying what it does; a choice writes what the pill
    // wrote and closes the sheet. Autopilot paused with everything reads "Paused", its reason under the row.

    const val AUTOPILOT = "autopilot"
    const val MARK_READ = "mark-read"
    const val READER_READ = "reader-read"
    val SWITCHES = listOf(AUTOPILOT, MARK_READ, READER_READ)
    const val PAUSED_LABEL = "Paused"
    const val AUTOPILOT_ON_LINE = "Newsletters, receipts, notifications and promos are archived as they arrive, each with Undo. " +
        "Junk is checked once a day. Never mail from people, schools, banks or threads you wrote in"
    const val AUTOPILOT_OFF_LINE = "New mail stays where it lands; what was tidied stays tidied, with its Undo"
    const val MARK_READ_ON_LINE = "Whatever Navilife tidies is marked read, so your unread counts fall; Undo puts it back unread"
    const val MARK_READ_OFF_LINE = "Tidied mail keeps its unread mark"
    const val READER_READ_ON_LINE = "Opening an email in Navilife's reader marks it read in your mail too"
    const val READER_READ_OFF_LINE = "Emails you read in Navilife stay unread; Done still archives them"
    const val AUTOPILOT_NOTE = "Syncs with your other devices. Each account's first day is a dry run."
    const val PAUSED_NOTE = "Paused with everything Navilife does on its own: nothing moves until you Resume in What Navilife " +
        "may do. Syncs with your other devices."

    /** Whether the switch [key] is on in [p]; null for a key that isn't one of [SWITCHES]. */
    fun switchOn(key: String, p: MailAutopilotPanel): Boolean? = when (key) {
        AUTOPILOT -> p.on
        MARK_READ -> p.markRead
        READER_READ -> p.readerRead
        else -> null
    }

    /** The switch's row: "Autopilot" · "On", "Paused" while everything is paused and it's on. */
    fun switchRow(key: String, p: MailAutopilotPanel): NotifyChoiceRow? {
        val on = switchOn(key, p) ?: return null
        val value = when {
            key == AUTOPILOT && on && p.paused -> PAUSED_LABEL
            on -> CallChoiceRules.ON_LABEL
            else -> CallChoiceRules.OFF_LABEL
        }
        return row(switchTitle(key, p), value)
    }

    /** The line under a switch's row: only Autopilot's reason while it's paused, else nothing. */
    fun switchUnder(key: String, p: MailAutopilotPanel): String? =
        if (key == AUTOPILOT && p.on && p.paused) MailAutopilotPanelRules.PAUSED_SHORT else null

    /** The switch's sheet: On · Off, the one in force lit (paused Autopilot keeps On lit: the setting is still on). */
    fun switchSheet(key: String, p: MailAutopilotPanel): NotifyChoiceSheet? {
        val on = switchOn(key, p) ?: return null
        val (onLine, offLine) = when (key) {
            AUTOPILOT -> AUTOPILOT_ON_LINE to AUTOPILOT_OFF_LINE
            MARK_READ -> MARK_READ_ON_LINE to MARK_READ_OFF_LINE
            else -> READER_READ_ON_LINE to READER_READ_OFF_LINE
        }
        val note = when {
            key == AUTOPILOT && p.paused -> PAUSED_NOTE
            key == AUTOPILOT -> AUTOPILOT_NOTE
            else -> NOTE
        }
        return NotifyChoiceSheet(
            switchTitle(key, p), note,
            listOf(
                choice(CallChoiceRules.ON, CallChoiceRules.ON_LABEL, onLine, on),
                choice(CallChoiceRules.OFF, CallChoiceRules.OFF_LABEL, offLine, !on),
            ),
        )
    }

    /** True for On, false for Off; null when [name] isn't a choice, [key] isn't a switch, or it's already in force. */
    fun switchNamed(key: String, p: MailAutopilotPanel, name: String): Boolean? =
        switchOn(key, p)?.let { CallChoiceRules.named(it, name) }

    // ---- What the last choice did (found and fixing week 8, A13) ----
    //
    // "Meeting prep 30 min before each meeting with other people" stood loose at the foot of the page, far under the row
    // it came from. Each setting's line now sits inside its own card; only an account's line goes to the page's foot.

    const val MOMENT = "moment"
    const val WARRANTY = "warranty"
    const val WAITS = "waits"
    const val PREP = "prep"

    /** The line inside setting [key]'s card: what its last choice did ([note], said at [at]), else its standing [under]. */
    fun saidUnder(key: String, note: String?, at: String?, under: String? = null): String? = note?.takeIf { at == key } ?: under

    /** The line the page's foot card shows: a [note] no setting's card holds (an account's, Connect's). */
    fun saidAtFoot(note: String?, at: String?): String? = note?.takeIf { at == null }

    private fun switchTitle(key: String, p: MailAutopilotPanel): String = when (key) {
        AUTOPILOT -> p.title
        MARK_READ -> p.markReadTitle
        else -> p.readerReadTitle
    }

    private fun row(title: String, value: String) = NotifyChoiceRow(title, value, "$title, $value. Opens the choices")

    private fun choice(name: String, label: String, line: String, lit: Boolean) =
        NotifyChoice(name, label, line, lit, "$label, $line" + if (lit) ", chosen" else "")
}
