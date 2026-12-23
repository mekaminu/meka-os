package os.meka.core.domain

/**
 * Inbox autopilot, slice 1 (Meka, 2026-10-12 21:01): connecting mail accounts. Non-AI, pure, unit-tested.
 *
 * Meka decided MEKA may **read, organise (archive, label, link) and send only on his tap**, for three accounts: his
 * personal Gmail, his personal Outlook/Hotmail and a business Gmail. Each account is connected on MEKA's server with
 * the provider's own sign-in page (Google `gmail.modify` + `gmail.send`, Microsoft `Mail.ReadWrite` + `Mail.Send`);
 * the server keeps the sign-in encrypted and the apps only ever see an account's address, label and state. Each
 * account carries a label (Personal · Business · Outlook) so the business mail can get its own section and replies
 * always go from the account the mail came to. Reading, sorting and tidying come in the next slices.
 */
object MailProviders {
    /** A Gmail account (Google's sign-in, mail permissions only; separate from a Google Calendar account). */
    const val GMAIL = "gmail"
    /** An Outlook/Hotmail account (Microsoft's sign-in, mail permissions only). */
    const val OUTLOOK = "outlook_mail"
    val ALL = listOf(GMAIL, OUTLOOK)

    fun isMail(provider: String): Boolean = provider in ALL

    fun name(provider: String): String = when (provider) {
        GMAIL -> "Gmail"
        OUTLOOK -> "Outlook"
        else -> provider
    }
}

/** What an account is for, as Meka names it. The server stores [name]. */
enum class MailLabel(val label: String) {
    PERSONAL("Personal"),
    BUSINESS("Business"),
    OUTLOOK("Outlook");

    companion object {
        fun of(stored: String?): MailLabel? = entries.firstOrNull { it.name == stored }
    }
}

/** One connected account as the server reports it (never a token). */
data class MailAccountFacts(
    val provider: String,
    val email: String,
    /** The server's state: ok, error or needs_reconnect. */
    val status: String,
    val lastSyncAtMs: Long?,
    /** The stored [MailLabel.name], or null before one was set. */
    val label: String?,
    /** Slice 2a: how many emails in its inbox each [MailSort] holds (by name), or null before the server sorted any. */
    val sorted: Map<String, Int>? = null,
    /** Slice 3a: what Autopilot would do per [MailTidy] name (a dry run), or null before the server planned any. */
    val wouldTidy: Map<String, Int>? = null,
    /** Inbox fixes, slice 6: why the last check failed (a [MailCheckRules.WHY] word), or null. */
    val why: String? = null,
    /** The unread count went up (2026-10-18): the inbox's total and unread at the server's last check (counts only), or null. */
    val inboxTotal: Long? = null,
    val inboxUnread: Long? = null,
)

/** One row in Mail. */
data class MailAccountRow(
    val provider: String,
    val email: String,
    val label: MailLabel,
    /** "Personal · Gmail". */
    val title: String,
    /** "Connected · checked 4 min ago · sorting comes next" / "Sign-in ended · Reconnect to keep MEKA reading it". */
    val line: String,
    val needsReconnect: Boolean,
    /** The labels Meka can switch it to, its own first. */
    val labels: List<MailLabel>,
    /** Slice 1b: the Google sign-in ends within the day (Reconnect shows, the line says when). */
    val ending: Boolean = false,
    /** Slice 2a: "In the inbox · 6 need you · 30 newsletters …" ([MailSortRules.summary]), or null before sorting. */
    val sortedLine: String? = null,
    /** Slice 3a: "Autopilot, dry run · would tidy 52 · …" ([MailTidyRules.dryRunLine]), or null before planning. */
    val tidyLine: String? = null,
    /** Slice 3b-2: Autopilot's tidies in this account, newest first, each with Undo ([MailAutopilotPanelRules.rows]). */
    val tidies: List<MailTidyRow> = emptyList(),
    /** Slice 5a: the account's newsletter and promo senders, each with Unsubscribe ([MailSenderPanelRules.rows]). */
    val senders: List<MailSenderRow> = emptyList(),
    /** Slice 5a: "8 senders · tap Unsubscribe and Navilife does it for you", or null with none. */
    val sendersLine: String? = null,
    /** Slice 8a: the backlog clean-up's plan for this account (nothing moves yet), or null before the server started it. */
    val backlog: MailBacklogRow? = null,
    /** Slice 10b: the senders that carry his own rule ([MailSenderRuleRules.rows]), each with Let Autopilot decide. */
    val rules: List<MailRuleRow> = emptyList(),
    /** Slice 10b: "Your rules · 2 senders", or null with none. Inbox fixes, slice 5: empty here, see [MailAccountsView.rules]. */
    val rulesLine: String? = null,
    /** Inbox fixes, slice 5: [MailAccountRules.key] of this account (a hash, never shown). */
    val key: String = "",
)

/**
 * One "Connect …" button. [gold]: drawn filled gold (walk-through 2026-12-01 A16: every Mail state showed Connect Gmail
 * and Connect Outlook as two gold bars). Only the first, and only while nothing is connected; otherwise outlined in gold.
 */
data class MailConnect(val provider: String, val label: String, val note: String, val gold: Boolean = false)

/** The Mail pane (Fold) and sheet (Mac). */
data class MailAccountsView(
    val header: String,
    val rows: List<MailAccountRow>,
    /** Shown while nothing is connected. */
    val emptyLine: String?,
    val connects: List<MailConnect>,
    /** What's still to connect of the three he named ("Still to connect: Outlook · the business Gmail"), or null. */
    val toConnect: String?,
    /** Slice 3b-2: Autopilot's switch, or null (an older caller, or nothing connected). */
    val autopilot: MailAutopilotPanel? = null,
    /**
     * Inbox fixes, slice 5 (Meka, 2026-10-15 21:09: "the same Your rules list appears under every account"): every sender
     * he set a rule for, in one list under the accounts, each naming its account when more than one is connected.
     */
    val rules: List<MailRuleRow> = emptyList(),
    /** "Your rules · 20 senders", or null with none. */
    val rulesLine: String? = null,
    /** Drafted replies, slice 2: "3 emails need a reply · 2 drafted" or "No emails waiting on you ✓"; null with nothing connected. */
    val repliesLine: String? = null,
)

object MailAccountRules {
    const val TITLE = "Mail"
    const val ROW_LINE = "Gmail and Outlook · read, tidied, sent only on your tap"
    /** What Navilife does with mail and never does: the first words behind the title's ⓘ ([MailPageRules.info]). */
    const val HEADER = "Navilife reads and tidies your mail and sends only when you tap Send. It never deletes mail itself: " +
        "what it moves to Trash can be put back for 30 days."
    /**
     * Said in the card of the two buttons it sits over (week 5, A13). Week 8, A15: how to connect is behind the title's ⓘ
     * ([MailPageRules.ACCOUNTS_HELP]); the buttons name themselves.
     */
    const val EMPTY = "No mail connected yet"
    const val OFFLINE = "Couldn't reach your server. Your accounts are still connected; try again."
    /**
     * Week 9, A7 (g02 5): when the page can't read the accounts at all it was a loose red sentence with nothing to tap.
     * It is one card: this line, and [TRY_AGAIN] under it as the page's one gold (the line names no button, the button
     * says what it does). [OFFLINE] stays the line for a single tap that failed (a label, a switch).
     */
    const val OFFLINE_CARD = "Couldn't reach your server · your accounts are still connected"
    const val TRY_AGAIN = "Try again"
    /** The label chips, always in this order (both apps). */
    val LABELS: List<MailLabel> = MailLabel.entries.toList()

    /**
     * Inbox fixes, slice 5: an account's key on the synced tidies and senders ("ma" + a hash of the provider and the
     * address, lower-cased), so each account's card shows only its own even when two accounts share a label. The
     * server writes it; the apps work it out from the account list. Never the address itself.
     */
    fun key(provider: String, email: String): String = "ma" + ActivityRules.fnv64("mailaccount:$provider:${email.trim().lowercase()}")

    /**
     * Whether an entity (a tidy or a sender) belongs to [row]: by its key when it has one; an older one without a key by
     * its label, and then only on the first card with that label (so it is never listed twice).
     */
    fun belongs(entityKey: String?, entityAccount: String, row: MailAccountRow, rows: List<MailAccountRow>): Boolean =
        if (entityKey != null) entityKey == row.key
        else entityAccount == row.label.label && rows.firstOrNull { it.label == row.label } === row

    fun connectLabel(provider: String): String = "Connect ${MailProviders.name(provider)}"

    /** Said before the provider's page opens, so its permission screen isn't a surprise. */
    fun connectNote(provider: String): String = when (provider) {
        MailProviders.GMAIL -> "Google will ask to let Navilife read, organise and send your email. Keep every box ticked: Navilife sends only when you tap Send. " +
            "Google may say the app is unverified (it's your own): Advanced → Go to Navilife."
        else -> "Microsoft will ask to let Navilife read, organise and send your email. Navilife sends only when you tap Send."
    }

    /** A new account's label: Outlook for Outlook; the first Gmail is Personal, a second one Business. */
    fun defaultLabel(provider: String, existing: Collection<MailLabel>): MailLabel = when {
        provider == MailProviders.OUTLOOK -> MailLabel.OUTLOOK
        MailLabel.PERSONAL in existing -> MailLabel.BUSINESS
        else -> MailLabel.PERSONAL
    }

    /** "4 min ago" style, never a clock time (the rules have no time zone). */
    fun ago(atMs: Long, nowMs: Long): String {
        val min = ((nowMs - atMs).coerceAtLeast(0)) / 60_000
        return when {
            min < 1 -> "just now"
            min < 60 -> "$min min ago"
            min < 24 * 60 -> "${min / 60} h ago"
            min < 48 * 60 -> "1 day ago"
            else -> "${min / (24 * 60)} days ago"
        }
    }

    fun line(status: String, lastSyncAtMs: Long?, nowMs: Long): String = line(status, lastSyncAtMs, nowMs, sorting = false)

    /** [sorting]: the server already sorts this account (slice 2a), so the line no longer promises it. */
    fun line(status: String, lastSyncAtMs: Long?, nowMs: Long, sorting: Boolean): String =
        line(status, lastSyncAtMs, nowMs, sorting, provider = "", why = null)

    /** Inbox fixes, slice 6: a failed check says why ([MailCheckRules.errorLine]) and when it last worked. */
    fun line(status: String, lastSyncAtMs: Long?, nowMs: Long, sorting: Boolean, provider: String, why: String?): String = when {
        status == "needs_reconnect" -> "Sign-in ended · Reconnect to keep Navilife reading it"
        status == "error" && MailCheckRules.read(why) != null -> MailCheckRules.errorLine(provider, why, lastSyncAtMs, nowMs)
        status == "error" -> "Couldn't reach it last time · Navilife tries again every few minutes"
        lastSyncAtMs == null -> "Connected · checking the sign-in…"
        // Inbox fixes: the Autopilot line under it says what moved; this one no longer claims nothing did.
        sorting -> "Connected · checked ${ago(lastSyncAtMs, nowMs)}"
        else -> "Connected · checked ${ago(lastSyncAtMs, nowMs)} · sorting comes in the next update"
    }

    fun row(a: MailAccountFacts, others: Collection<MailLabel>, nowMs: Long): MailAccountRow = row(a, others, nowMs, null)

    /** With the account's sign-in (slice 1b): a Google sign-in in its last day says when it ends, with Reconnect. */
    fun row(a: MailAccountFacts, others: Collection<MailLabel>, nowMs: Long, signIn: SignIn?): MailAccountRow {
        val label = MailLabel.of(a.label) ?: defaultLabel(a.provider, others)
        val endsAt = signIn?.takeIf { it.state == SignInState.ENDING && a.status != "needs_reconnect" }?.untilMs?.takeIf { it > nowMs }
        return MailAccountRow(
            provider = a.provider, email = a.email, label = label,
            title = title(label, a.provider),
            line = endsAt?.let { endingLine(it, nowMs) } ?: line(a.status, a.lastSyncAtMs, nowMs, sorting = a.sorted != null, provider = a.provider, why = a.why),
            needsReconnect = a.status == "needs_reconnect" || endsAt != null,
            labels = listOf(label) + MailLabel.entries.filter { it != label },
            ending = endsAt != null,
            key = key(a.provider, a.email),
            sortedLine = MailSortRules.summary(a.sorted),
            tidyLine = MailTidyRules.dryRunLine(a.wouldTidy),
        )
    }

    /**
     * The card's title: "Personal · Gmail", "Business · Gmail", and plain "Outlook" when the label is the provider's own
     * name (found and fixing week 8, A4, g7a 2: "Outlook · Outlook").
     */
    fun title(label: MailLabel, provider: String): String {
        val name = MailProviders.name(provider)
        return if (label.label.equals(name, ignoreCase = true)) name else "${label.label} · $name"
    }

    /**
     * Week 8, A4 (g7a 1): each card's "In the inbox · …" line with its own possible scams said apart from Needs you
     * ([MailSortRules.summary]). [items] are the synced emails; a scam counts for the card its label names while it
     * still shows on Needs you.
     */
    fun withScams(view: MailAccountsView, accounts: List<MailAccountFacts>, items: List<MailItem>, nowMs: Long): MailAccountsView {
        val scams = items.filter { MailNeedsRules.showing(it, nowMs) && MailScamListRules.possibleScam(it) }
        if (scams.isEmpty()) return view
        return view.copy(rows = view.rows.map { r ->
            val n = scams.count { it.account.equals(r.label.label, ignoreCase = true) }
            if (n == 0) r else {
                val a = accounts.firstOrNull { it.provider == r.provider && it.email == r.email }
                r.copy(sortedLine = MailSortRules.summary(a?.sorted, n))
            }
        })
    }

    /** "Sign-in ends in 5 h · Reconnect to keep MEKA reading it" (no clock time: the rules have no time zone). */
    fun endingLine(untilMs: Long, nowMs: Long): String {
        val h = (untilMs - nowMs) / 3_600_000
        val whenText = if (h < 1) "within the hour" else "in $h h"
        return "Sign-in ends $whenText · Reconnect to keep Navilife reading it"
    }

    /** The pane: only mail accounts, Personal first, then Business, then Outlook (then by address). */
    fun view(accounts: List<MailAccountFacts>, nowMs: Long): MailAccountsView = view(accounts, nowMs, emptyList())

    /** With the household's sign-ins (slice 1b), so an account whose Google sign-in is ending says so. */
    fun view(accounts: List<MailAccountFacts>, nowMs: Long, signIns: List<SignIn>): MailAccountsView {
        val mail = accounts.filter { MailProviders.isMail(it.provider) && it.status != SignInRules.DISCONNECTED }
        // Stored labels first, so an unlabelled account defaults around them; then each resolved one counts too.
        val taken = mail.mapNotNull { MailLabel.of(it.label) }.toMutableList()
        fun signIn(a: MailAccountFacts) = signIns.firstOrNull { it.provider == a.provider && it.account.equals(a.email, ignoreCase = true) }
        val rows = mail.map { a -> row(a, taken, nowMs, signIn(a)).also { if (a.label == null) taken += it.label } }
            .sortedWith(compareBy<MailAccountRow> { it.label.ordinal }.thenBy { it.email })
        return MailAccountsView(
            header = HEADER,
            rows = rows,
            emptyLine = if (rows.isEmpty()) EMPTY else null,
            connects = MailProviders.ALL.mapIndexed { i, p -> MailConnect(p, connectLabel(p), connectNote(p), gold = rows.isEmpty() && i == 0) },
            toConnect = toConnect(rows),
        )
    }

    /**
     * Slice 3b-2: with Autopilot's setting, the kill switch and the synced tidies: the switch on top (while an account is
     * connected), each account's Autopilot line ("Autopilot · on · tidied 12 today") and its tidies with Undo.
     */
    fun view(
        accounts: List<MailAccountFacts>, nowMs: Long, signIns: List<SignIn>,
        autopilot: MailAutopilotSetting, paused: Boolean, batches: List<MailTidyBatch>, cal: LocalCalendar,
        senders: List<MailSender> = emptyList(),
        backlogs: List<MailBacklog> = emptyList(),
    ): MailAccountsView {
        val base = view(accounts, nowMs, signIns)
        val facts = accounts.filter { MailProviders.isMail(it.provider) }
        val shared = mutableListOf<Pair<MailAccountRow, MailRuleRow>>()
        val rows = base.rows.map { r ->
            val a = facts.firstOrNull { it.provider == r.provider && it.email == r.email }
            val label = r.label.label
            // Inbox fixes, slice 5: only this account's own tidies and senders (by key; older ones by label, once),
            // read as this card's label so a relabelled account keeps its history.
            val own = batches.filter { belongs(it.accountKey, it.account, r, base.rows) }.map { it.copy(account = label) }
            val ownSenders = senders.filter { belongs(it.accountKey, it.account, r, base.rows) }.map { it.copy(account = label) }
            // Slice 8b: the backlog clean-up's tidy has its own lines under Backlog clean-up (Activity lists it too).
            val mine = own.filter { !it.backlog }
            MailSenderRuleRules.rows(ownSenders, label).forEach { shared += r to it }
            r.copy(
                tidyLine = MailAutopilotPanelRules.accountLine(
                    autopilot, paused, a?.wouldTidy, MailAutopilotPanelRules.todays(mine, label, nowMs, cal),
                    // Completeness: a revoked or expired sign-in (not one merely ending today) pauses it.
                    signInEnded = a?.status == "needs_reconnect",
                    checkFailing = a?.status == "error",
                ),
                tidies = MailAutopilotPanelRules.rows(mine, nowMs, cal),
                senders = MailSenderPanelRules.rows(ownSenders, label, nowMs, cal),
                // Approve must land (2026-10-25): this account's own clean-up (by key), read as this card's label.
                backlog = MailBacklogRules.rowFor(
                    backlogs.filter { belongs(it.accountKey, it.account, r, base.rows) }.map { it.copy(account = label) }, label, own, paused, nowMs,
                ),
            ).let { it.copy(sendersLine = MailSenderPanelRules.header(it.senders)) }
        }
        val rules = sharedRules(shared, many = rows.size > 1)
        return base.copy(
            rows = rows, autopilot = if (rows.isEmpty()) null else MailAutopilotPanelRules.panel(autopilot, paused),
            rules = rules, rulesLine = MailSenderRuleRules.header(rules),
        )
    }

    /** Inbox fixes, slice 5: the one "Your rules" list, by sender then account; "· Business" on each line when several are connected. */
    fun sharedRules(rules: List<Pair<MailAccountRow, MailRuleRow>>, many: Boolean): List<MailRuleRow> =
        rules.sortedWith(compareBy<Pair<MailAccountRow, MailRuleRow>> { it.second.name.lowercase() }.thenBy { it.first.label.ordinal }.thenBy { it.second.id })
            .map { (row, rule) ->
                if (!many) rule
                else rule.copy(line = "${rule.line} · ${row.label.label}", spoken = "${rule.spoken}. ${row.label.label}")
            }

    /**
     * Found and fixing, week 9, A11 (g02 7): with an account connected, "Still to connect: Outlook · the business Gmail"
     * and the Connect pills stood loose on the page under the accounts. They are one raised card, the line over its
     * pills, [CONNECT_CARD_PAD_DP] round them, [CONNECT_CARD_GAP_DP] between; with nothing connected the empty card
     * already holds the buttons, so this card is never drawn then, nor when it would be empty.
     */
    const val CONNECT_IN_CARD = true
    const val CONNECT_CARD_PAD_DP = 16
    const val CONNECT_CARD_GAP_DP = 8

    /** Whether the "still to connect" card shows: something connected, and a line or a Connect to put in it. */
    fun connectCardShown(v: MailAccountsView): Boolean =
        CONNECT_IN_CARD && v.emptyLine == null && (v.toConnect != null || v.connects.isNotEmpty())

    /** Of the three accounts he named: which kinds have no account yet. */
    fun toConnect(rows: List<MailAccountRow>): String? {
        val gmails = rows.filter { it.provider == MailProviders.GMAIL }
        val left = buildList {
            if (gmails.none { it.label == MailLabel.PERSONAL }) add("your personal Gmail")
            if (rows.none { it.provider == MailProviders.OUTLOOK }) add("Outlook")
            if (gmails.none { it.label == MailLabel.BUSINESS }) add("the business Gmail")
        }
        return if (left.isEmpty() || rows.isEmpty()) null else "Still to connect: " + left.joinToString(" · ")
    }

    /** What changing a label says. */
    fun labelledLine(label: MailLabel): String = "Labelled ${label.label}"

    // ---- Disconnect (slice 1b) ----

    const val DISCONNECT = "Disconnect"
    const val KEEP = "Keep"

    /** Asked before disconnecting, in place on the row. */
    fun disconnectAsk(row: MailAccountRow): String =
        "Disconnect ${row.title} (${row.email})? Navilife stops reading it and forgets the sign-in. Nothing in the mailbox changes."

    /** After disconnecting: done, and where to take MEKA's permission away at the provider as well. */
    fun disconnectedLine(provider: String, email: String): String = "Disconnected $email · " + when (provider) {
        MailProviders.GMAIL -> "Navilife asked Google to withdraw its permission; Google Account → Security → Your connections to third-party apps shows it's gone"
        else -> "to remove Navilife from Microsoft too: account.microsoft.com → Privacy → Apps and services"
    }

    // ---- Delete mail data per account (completeness) ----

    /** The question's second choice: disconnect and clear what Navilife made from this account's mail. */
    const val DELETE_DATA = "Disconnect and delete its mail data"

    /** Under the question: what Delete mail data clears and what it keeps. */
    const val DELETE_DATA_LINE = "Deleting its mail data also takes its email cards, tidies, newsletter senders (and your rules for them), " +
        "the clean-up plan and parcels off both apps. Renewals, Waiting for and tasks keep what's on them; nothing in the mailbox changes."

    /** After Disconnect and delete its mail data. */
    fun deletedLine(provider: String, email: String): String =
        disconnectedLine(provider, email).replaceFirst("Disconnected $email · ", "Disconnected $email and deleted its mail data · ")

    const val DISCONNECT_FAILED = "Couldn't reach your server, so it's still connected. Try again."

    // ---- Setup's Mail step (slice 1b) ----

    const val SETUP_KEY = "mail"
    const val SETUP_TITLE = "Mail"

    /**
     * Setup's Mail step: done once the three accounts he named are connected; to do while one is missing or its
     * sign-in ended ("Reconnect"); [accounts] null when MEKA's server couldn't be asked.
     */
    fun setupStep(accounts: List<MailAccountFacts>?, nowMs: Long): SetupStep {
        if (accounts == null) return SetupStep(SETUP_KEY, SETUP_TITLE, "Couldn't check", SetupState.UNKNOWN)
        val v = view(accounts, nowMs)
        val ended = v.rows.filter { it.needsReconnect }
        return when {
            ended.isNotEmpty() -> SetupStep(
                SETUP_KEY, SETUP_TITLE, "Sign-in ended · " + ended.joinToString(", ") { it.title } + " · Reconnect in Mail",
                SetupState.TODO, SetupFix.MAIL, "Reconnect",
            )
            v.rows.isEmpty() -> SetupStep(
                SETUP_KEY, SETUP_TITLE, "Connect your personal Gmail, Outlook and the business Gmail so Navilife can keep the inbox tidy",
                SetupState.TODO, SetupFix.MAIL, "Connect",
            )
            v.toConnect != null -> SetupStep(
                SETUP_KEY, SETUP_TITLE, "${v.rows.size} connected · ${v.toConnect}", SetupState.TODO, SetupFix.MAIL, "Connect",
            )
            else -> SetupStep(SETUP_KEY, SETUP_TITLE, "Connected · " + v.rows.joinToString(" · ") { it.label.label }, SetupState.DONE)
        }
    }
}
