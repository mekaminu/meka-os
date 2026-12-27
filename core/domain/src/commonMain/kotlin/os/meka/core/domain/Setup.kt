package os.meka.core.domain

/**
 * The Setup checklist (Meka approved 2026-10-09): one page, Ask → More → Setup on both apps, listing every capability
 * MEKA has with a tick or the next step, and a card on Today while something is left to do. Health asks "is it still
 * working?"; Setup asks "is it set up at all?". Non-AI, pure, unit-tested.
 *
 * A step is [SetupState.DONE] or [SetupState.TODO] (with the next step and, where it can be done from MEKA, a button);
 * a step only the other device can do or see is [SetupState.ELSEWHERE] ("On the Fold"); one that waits on something
 * not built yet or on Meka's own account work is [SetupState.LATER]; one that couldn't be read is
 * [SetupState.UNKNOWN] ("Couldn't check"), never a tick. The head counts every row in one part ([SetupRules.summaryLine]).
 */
enum class SetupState { DONE, TODO, ELSEWHERE, LATER, UNKNOWN }

/** Where a step's button goes; the apps map each to their own screen or the system's. */
enum class SetupFix { CALENDARS, WORK, VOICE, NOTIFICATION_ACCESS, CALL_ROLE, BATTERY, NOTIFICATIONS, RECOVERY, SCREEN_SAVER, ABOUT_YOU, MAIL }

data class SetupStep(
    /** Stable: "calendar.google", "calls.role", "mac"… */
    val key: String,
    val title: String,
    val line: String,
    val state: SetupState,
    val fix: SetupFix? = null,
    val fixLabel: String? = null,
) {
    val toDo: Boolean get() = state == SetupState.TODO
}

data class SetupSection(val title: String, val steps: List<SetupStep>)

data class SetupView(
    val sections: List<SetupSection>,
    val done: Int,
    /** Steps this device can answer for (done + to do). */
    val total: Int,
    val toDo: Int,
    /** "All set · 15 done" · "3 steps left · 12 done · 2 come later" ([SetupRules.summaryLine]: its parts add up to the rows). */
    val summary: String,
    /** Today's card while something is left: "3 steps left · Calendar editing, Family, Pick a voice"; null when all set. */
    val todayLine: String?,
    val checkedAtMs: Long,
) {
    val steps: List<SetupStep> get() = sections.flatMap { it.steps }
}

/** What only this device can tell Setup. Null = not on this device (the Mac has no battery, listener or call role). */
data class SetupDevice(
    val mac: Boolean,
    /** MEKA may post notifications here (Android's permission, macOS's Notifications setting). */
    val notificationsAllowed: Boolean? = null,
    val batteryExempt: Boolean? = null,
    val notificationAccess: Boolean? = null,
    val callRoleHeld: Boolean? = null,
    /** Family and always-notify, which stay on the phone. */
    val people: PeopleLists? = null,
    /** Who MEKA reads for requests, which stays on the phone. */
    val watch: RequestWatch? = null,
)

data class SetupFacts(
    val device: SetupDevice,
    val connected: Boolean,
    /** Null: the server couldn't be reached. */
    val server: ServerHealth?,
    /** Null: the list couldn't be fetched. */
    val accounts: List<HealthAccount>?,
    val signIns: List<SignIn> = emptyList(),
    val ai: AiStatusView?,
    val callAssistantOn: Boolean,
    /** A caller's voice message has reached MEKA at least once (so the carrier's forwarding works). */
    val voiceMessageSeen: Boolean,
    /** MEKA's voice as chosen in Ask → More → MEKA's voice; null while never chosen. */
    val voiceChosen: String?,
    /** The place home's weather follows (the setting, else About you's); null for neither (rule 13: no default in code). */
    val homePlace: String? = null,
    /** The place work's weather follows; null for none. */
    val workPlace: String? = null,
    val nowMs: Long,
)

/** The household's recovery key as Setup sees it ([status] null: MEKA's server couldn't be asked). */
data class SetupRecovery(val status: RecoveryKeyRules.Status?)

/**
 * Whether MEKA's bedside clock is the phone's screen saver (bedside clock, slice 3): [isMeka] null when Android's
 * setting couldn't be read. Only the Fold passes one; the Mac has no screen saver step.
 */
data class SetupScreenSaver(val isMeka: Boolean?)

object SetupRules {
    const val ON_THE_FOLD = "On the Fold"
    const val TRAVEL_KEY = "travel"
    const val TRAVEL_TITLE = "Travel times"
    const val TRAVEL_ADD_KEY = "Add the Google key · save it on Navilife's server as meka-os-dev/maps/google (steps on the build board)"
    private const val COULDNT = "Couldn't check"
    const val AFTER_CONNECTING = "After connecting this device"

    /**
     * A step only Navilife's server can answer, with no answer (walk-through 2026-12-13 A8, g10 5): before this device is
     * connected there was nothing to ask, so it waits on connecting ([SetupState.LATER], "After connecting this device"),
     * as the recovery key's step does; "Couldn't check" is kept for a connected device whose server didn't answer. The
     * empty page read "17 couldn't be checked", an outage, on a phone that simply hadn't connected yet.
     */
    private fun unanswered(f: SetupFacts, key: String, title: String): SetupStep =
        if (f.connected) SetupStep(key, title, COULDNT, SetupState.UNKNOWN) else SetupStep(key, title, AFTER_CONNECTING, SetupState.LATER)

    fun view(f: SetupFacts): SetupView = view(f, null)

    /**
     * With the household's recovery key (Recovery key, slice 2): [recovery] is what MEKA's server said (null when it
     * couldn't be read); a null [recovery] wrapper leaves the step out.
     */
    fun view(f: SetupFacts, recovery: SetupRecovery?): SetupView = view(f, recovery, null)

    /** With the phone's screen saver (bedside clock, slice 3): a null [screenSaver] leaves the step out. */
    fun view(f: SetupFacts, recovery: SetupRecovery?, screenSaver: SetupScreenSaver?): SetupView = view(f, recovery, screenSaver, null)

    /**
     * With the commute (the commute counts everywhere, slice 8: the commute in onboarding): a null [commute] leaves the
     * step out. Never set, it is a step to do that shows MEKA's guess ("About 1 h 20 each way · …"); set on either app
     * (1 h 20 tapped counts too), it is ticked with his times.
     */
    fun view(f: SetupFacts, recovery: SetupRecovery?, screenSaver: SetupScreenSaver?, commute: CommuteSetting?): SetupView {
        val sections = listOf(
            SetupSection("Calendars", calendars(f)),
            SetupSection("Call assistant", calls(f)),
            SetupSection("Messages", messages(f)),
            SetupSection("Obi's voice", voice(f)),
            SetupSection("Weather and travel", listOfNotNull(commute?.let(::commuteStep)) + places(f)),
            // Inbox autopilot, slice 1b: the facade puts MailAccountRules.setupStep in place of this one (same key).
            SetupSection("Mail", listOf(SetupStep(MailAccountRules.SETUP_KEY, MailAccountRules.SETUP_TITLE, "Connect this device to Navilife's server first", SetupState.LATER))),
            SetupSection(if (f.device.mac) "This Mac" else "This phone", device(f) + listOfNotNull(screenSaver?.takeIf { !f.device.mac }?.let { BedsideDreamRules.setupStep(it.isMeka) })),
            SetupSection("Your devices", listOfNotNull(mac(f), recovery?.let { recoveryStep(f.connected, it.status) })),
        )
        return summarise(sections, f.nowMs)
    }

    /** [v] with [section] first (About you's step, [AboutYouRules.withSetupStep]); counts and lines worked out again. */
    fun withSection(v: SetupView, section: SetupSection): SetupView =
        summarise(listOf(section) + v.sections.filter { it.title != section.title }, v.checkedAtMs)

    /** [v] with [step] in place of the step with its key (counts and lines worked out again). */
    fun replaceStep(v: SetupView, step: SetupStep): SetupView =
        summarise(v.sections.map { sec -> sec.copy(steps = sec.steps.map { if (it.key == step.key) step else it }) }, v.checkedAtMs)

    private fun summarise(sections: List<SetupSection>, nowMs: Long): SetupView {
        val all = sections.flatMap { it.steps }
        val done = all.count { it.state == SetupState.DONE }
        val left = all.filter { it.toDo }
        val total = done + left.size
        val summary = summaryLine(done, left.size, all.count { it.state == SetupState.LATER },
            all.count { it.state == SetupState.ELSEWHERE }, all.count { it.state == SetupState.UNKNOWN })
        return SetupView(sections, done, total, left.size, summary, todayLine(left), nowMs)
    }

    private fun steps(n: Int) = if (n == 1) "1 step" else "$n steps"

    /**
     * The page's head (walk-through A8, 2026-10-30: "4 steps left · 0 of 4 done" sat over nine rows, and "21 of 21 done"
     * said the same number twice). Every row on the page is in one of its parts, so the parts add up to the rows:
     * "4 steps left · 2 done · 3 come later · 1 on the Fold"; "All set · 21 done · 3 come later". A part that is 0
     * is left out (no "0 done"); "couldn't check" rows are counted too, never as done, and with one the head is
     * "No steps left", not "All set".
     */
    fun summaryLine(done: Int, left: Int, later: Int, elsewhere: Int = 0, unknown: Int = 0): String {
        val head = when {
            left > 0 -> "${steps(left)} left"
            // Walk-through 2026-11-08 A32: "All set for now" beside "1 couldn't be checked" claimed what wasn't known.
            unknown > 0 -> "No steps left"
            later > 0 || elsewhere > 0 -> "All set for now"
            else -> "All set"
        }
        val parts = listOfNotNull(
            head,
            "$done done".takeIf { done > 0 },
            "$later come later".takeIf { later > 0 },
            "$elsewhere ${ON_THE_FOLD.replaceFirstChar { it.lowercase() }}".takeIf { elsewhere > 0 },
            "$unknown couldn't be checked".takeIf { unknown > 0 },
        )
        return parts.joinToString(" · ")
    }

    /**
     * "1 step left · Pick a voice" · "3 steps left · Calendar editing, Family, Pick a voice" (at most three named).
     * Found and fixing week 10, A2 (g11 3): past three it said "…", which read as a cut line ("Call / screening…" on
     * the open Fold); it now counts the rest, "+ 9 more", as Study's sessions do.
     */
    fun todayLine(left: List<SetupStep>): String? {
        if (left.isEmpty()) return null
        val named = left.take(3).joinToString(", ") { it.title } + if (left.size > 3) " + ${left.size - 3} more" else ""
        return "${steps(left.size)} left · $named"
    }

    /** Today's card: while something is left, unless Meka said "Not today" today ([hiddenOnDay] is that day). */
    fun cardShown(view: SetupView?, hiddenOnDay: Long?, today: Long): Boolean =
        view?.todayLine != null && hiddenOnDay != today

    /** Whether the Fold draws a button under [step]'s words: something to do (or unread) that Navilife can open. */
    fun hasButton(step: SetupStep): Boolean =
        (step.toDo || step.state == SetupState.UNKNOWN) && step.fix != null && step.fixLabel != null

    /**
     * Natural voice's line (quality gate slice 58: it said "On · Amazon Polly" while Google's Chirp 3 HD voices spoke):
     * the voices the server speaks with, as Health names them without its failure notes.
     */
    fun naturalVoiceLine(s: ServerHealth): String = when (s.speechGoogle) {
        ServerHealth.GOOGLE_ON -> "On · Google Chirp 3 HD, Amazon Polly standing by"
        ServerHealth.GOOGLE_FAILED -> "On · Amazon Polly · Google's voices can't be reached"
        else -> "On · Amazon Polly"
    }

    private fun isCalendar(p: String) = p == "google" || p == "microsoft"

    /** "Work's sign-in expired · reconnect it in Calendars" (one or more accounts by title, never an address). */
    internal fun expiredLine(titles: List<String>): String =
        if (titles.size == 1) "${titles[0]}'s sign-in expired · reconnect it in Calendars"
        else "Sign-ins expired for ${titles.joinToString(", ")} · reconnect them in Calendars"

    private fun calendars(f: SetupFacts): List<SetupStep> {
        val accounts = f.accounts
            ?: return listOf(
                unanswered(f, "calendar.google", "Google calendar"),
                unanswered(f, "calendar.outlook", "Outlook calendar"),
                unanswered(f, "calendar.editing", "Calendar editing"),
            )
        fun account(provider: String, key: String, title: String): SetupStep {
            val signed = accounts.filter { it.provider == provider }
            // Walk-through 2026-11-22 A8: an expired sign-in read "Connected · Work" here while Health said "Outlook
            // sign-in expired"; it is a step to do, as on Health, never Connected.
            val expired = signed.filter { it.status == "needs_reconnect" }
            if (expired.isNotEmpty()) {
                return SetupStep(key, title, expiredLine(expired.map { it.title }), SetupState.TODO, SetupFix.CALENDARS, "Reconnect")
            }
            // Named by each account's title, never its address (walk-through A2); the facade titles them apart.
            return if (signed.isNotEmpty()) SetupStep(key, title, "Connected · " + signed.joinToString(", ") { it.title }, SetupState.DONE)
            else SetupStep(key, title, "Connect it so its events show in Today and the Calendar", SetupState.TODO, SetupFix.CALENDARS, "Connect")
        }
        val calendars = accounts.filter { isCalendar(it.provider) }
        val editing = when {
            calendars.isEmpty() -> SetupStep("calendar.editing", "Calendar editing", "After connecting a calendar", SetupState.LATER)
            f.signIns.any { isCalendar(it.provider) && it.canEdit } -> {
                val who = f.signIns.filter { isCalendar(it.provider) && it.canEdit }.map { CalendarAccountRules.providerLabel(it.provider) }.distinct()
                SetupStep("calendar.editing", "Calendar editing", "Allowed on ${who.joinToString(" and ")} · add and move events from Navilife", SetupState.DONE)
            }
            else -> SetupStep("calendar.editing", "Calendar editing", "Let Navilife add, move and delete events for you", SetupState.TODO, SetupFix.CALENDARS, "Allow")
        }
        return listOf(account("google", "calendar.google", "Google calendar"), account("microsoft", "calendar.outlook", "Outlook calendar"), editing)
    }

    /** "Home Oakfield · work Riverside · change in Calendars"; a missing place says it's London's weather / add it. */
    internal fun weatherLine(home: String?, work: String?): String =
        "Home ${home ?: "not set, showing ${WeatherPlaceRules.FALLBACK}"} · work ${work ?: "not set"} · " +
            if (home == null || work == null) "add them in About you" else "change in Calendars"

    /** "07700 900123 takes messages for you", or "Takes messages for you" (never the row's own label again). */
    internal fun numberLine(number: String?): String = number?.let { "$it takes messages for you" } ?: "Takes messages for you"

    private fun calls(f: SetupFacts): List<SetupStep> {
        val number = CallScreeningRules.assistantNumber ?: "Navilife's number"
        val service = when (f.server?.calls) {
            null -> unanswered(f, "calls.number", "Navilife's number")
            // Walk-through A29: with no number known the line read "Navilife's number takes messages for you" under its own label.
            true -> SetupStep("calls.number", "Navilife's number", numberLine(CallScreeningRules.assistantNumber), SetupState.DONE)
            false -> SetupStep("calls.number", "Navilife's number", "The phone service isn't set up on Navilife's server yet", SetupState.LATER)
        }
        val on = if (f.callAssistantOn) SetupStep("calls.on", "Call assistant", "On · it answers calls you decline", SetupState.DONE)
        else SetupStep("calls.on", "Call assistant", "Switch it on in Work mode", SetupState.TODO, SetupFix.WORK, "Work mode")
        val role = when (f.device.callRoleHeld) {
            null -> elsewhere(f, "calls.role", "Call screening")
            true -> SetupStep("calls.role", "Call screening", "Navilife screens calls on this phone", SetupState.DONE)
            false -> SetupStep("calls.role", "Call screening", "Let Navilife screen calls (Android allows one app)", SetupState.TODO, SetupFix.CALL_ROLE, "Allow")
        }
        val forwarding = if (f.voiceMessageSeen) SetupStep("calls.forwarding", "Forwarding", "Working · a caller's message has reached Navilife", SetupState.DONE)
        else SetupStep("calls.forwarding", "Forwarding", "Set your network's “forward when busy” to $number, then ring yourself and decline", SetupState.TODO)
        return listOf(service, on, role, forwarding, family(f))
    }

    /**
     * A step only the phone can answer (walk-through 2026-11-02 A11): on the Mac it is "On the Fold"; on the Fold itself a
     * fact it couldn't read is "Couldn't check", never "On the Fold" (that's where he is).
     */
    private fun elsewhere(f: SetupFacts, key: String, title: String): SetupStep =
        if (f.device.mac) SetupStep(key, title, ON_THE_FOLD, SetupState.ELSEWHERE) else SetupStep(key, title, COULDNT, SetupState.UNKNOWN)

    /** "Sam", "Sam and Alex", "Sam, Alex and 1 more": never "and … and" (week 9 A2). */
    internal fun namesLine(names: List<String>): String = when (names.size) {
        0 -> ""
        1 -> names[0]
        2 -> "${names[0]} and ${names[1]}"
        else -> "${names[0]}, ${names[1]} and ${names.size - 2} more"
    }

    private fun family(f: SetupFacts): SetupStep {
        val title = "Family"
        val people = f.device.people ?: return elsewhere(f, "calls.family", title)
        val names = people.family.sorted()
        if (names.isEmpty()) return SetupStep("calls.family", title, "Pick family so their calls always ring", SetupState.TODO, SetupFix.WORK, "Pick")
        val missing = names.filterNot(people::hasNumber)
        if (missing.isNotEmpty()) {
            val who = if (missing.size == 1) "${missing[0]} has no number" else "${missing.size} have no number"
            return SetupStep("calls.family", title, "$who · their calls won't be recognised", SetupState.TODO, SetupFix.WORK, "Fix")
        }
        return SetupStep("calls.family", title, "Calls from ${namesLine(names)} always ring", SetupState.DONE)
    }

    private fun messages(f: SetupFacts): List<SetupStep> {
        val access = when (f.device.notificationAccess) {
            null -> elsewhere(f, "messages.access", "WhatsApp and texts")
            true -> SetupStep("messages.access", "WhatsApp and texts", "Navilife reads them as they arrive", SetupState.DONE)
            false -> SetupStep("messages.access", "WhatsApp and texts", "Give Navilife notification access so it can read them", SetupState.TODO, SetupFix.NOTIFICATION_ACCESS, "Allow")
        }
        val ai = when {
            f.ai == null || f.ai == AskRules.STATUS_UNKNOWN -> unanswered(f, "messages.ai", "Navilife's AI")
            f.ai.canAsk -> SetupStep("messages.ai", "Navilife's AI", "On · drafts replies and spots requests", SetupState.DONE)
            else -> SetupStep("messages.ai", "Navilife's AI", f.ai.line, SetupState.LATER)
        }
        val watch = f.device.watch
        val watched = when {
            watch == null -> elsewhere(f, "messages.watch", "Requests from")
            watch.people.isEmpty() && watch.groups.isEmpty() ->
                SetupStep("messages.watch", "Requests from", "Pick who Navilife reads for requests (Work mode → People)", SetupState.TODO, SetupFix.WORK, "Pick")
            else -> {
                val names = (watch.people.sorted() + watch.groups.sorted())
                SetupStep("messages.watch", "Requests from", "Watching " + namesLine(names), SetupState.DONE)
            }
        }
        return listOf(access, ai, watched)
    }

    private fun voice(f: SetupFacts): List<SetupStep> {
        val natural = when (f.server?.speech) {
            null -> unanswered(f, "voice.natural", "Natural voice")
            true -> SetupStep("voice.natural", "Natural voice", naturalVoiceLine(f.server), SetupState.DONE)
            false -> SetupStep("voice.natural", "Natural voice", "Not set up on Navilife's server · the device's own voice speaks", SetupState.LATER)
        }
        val chosen = f.voiceChosen
        val picked = when {
            chosen == MekaVoiceRules.DEVICE -> SetupStep("voice.picked", "Pick a voice", "The device's own voice", SetupState.DONE)
            chosen != null -> SetupStep("voice.picked", "Pick a voice", "Speaking as $chosen", SetupState.DONE)
            else -> SetupStep("voice.picked", "Pick a voice", "Navilife's default for now · hear the others and pick one", SetupState.TODO, SetupFix.VOICE, "Choose")
        }
        return listOf(natural, picked)
    }

    const val COMMUTE_KEY = "commute"

    /** Work mode's door-to-door commute ([CommuteRules]): MEKA's guess until he sets his own, then his times. */
    fun commuteStep(c: CommuteSetting): SetupStep =
        if (c.chosen) SetupStep(COMMUTE_KEY, CommuteRules.TITLE, CommuteRules.timesLine(c.toWorkMin, c.homeMin) + " · the wake alarm counts it", SetupState.DONE)
        else SetupStep(
            COMMUTE_KEY, CommuteRules.TITLE,
            "About ${CommuteRules.label(c.toWorkMin)} each way, Navilife's guess · door to door on office days · tap yours in Work mode → Commute",
            SetupState.TODO, SetupFix.WORK, "Set",
        )

    private fun places(f: SetupFacts): List<SetupStep> {
        val accounts = f.accounts
        val weather = when {
            accounts == null -> unanswered(f, "weather", "Weather")
            accounts.any { it.provider == "weather" } -> SetupStep("weather", "Weather", weatherLine(f.homePlace, f.workPlace), SetupState.DONE)
            else -> SetupStep("weather", "Weather", "Not fetched yet · it starts with Navilife's server", SetupState.LATER)
        }
        val route = RouteRules.route()
        val lines = when {
            accounts == null -> unanswered(f, "trains.status", "Train lines")
            // Rule 13, release 2 slice 6: the lines are About you's Train route, never the code's.
            route == null -> SetupStep("trains.status", "Train lines", RouteRules.NO_ROUTE, SetupState.LATER)
            accounts.any { it.provider == "lines" } -> SetupStep("trains.status", "Train lines", RouteRules.setupLine(route), SetupState.DONE)
            else -> SetupStep("trains.status", "Train lines", "Not fetched yet · it starts with Navilife's server", SetupState.LATER)
        }
        val live = SetupStep("trains.live", "Live departures", "Need a free National Rail data key (on the build board for you)", SetupState.LATER)
        // Weekend football, slice 2b: drive times with traffic once the server has its Google key.
        val travel = accounts?.firstOrNull { it.provider == TravelRules.PROVIDER }
        val drive = when {
            accounts == null -> unanswered(f, TRAVEL_KEY, TRAVEL_TITLE)
            travel == null -> SetupStep(TRAVEL_KEY, TRAVEL_TITLE, "Not on Navilife's server yet · football keeps the time you set last", SetupState.LATER)
            travel.status == TravelRules.STATUS_OFF -> SetupStep(TRAVEL_KEY, TRAVEL_TITLE, TRAVEL_ADD_KEY, SetupState.TODO)
            else -> SetupStep(TRAVEL_KEY, TRAVEL_TITLE, "Drive times to football with traffic, from Google", SetupState.DONE)
        }
        return listOf(weather, lines, live, drive)
    }

    private fun device(f: SetupFacts): List<SetupStep> = buildList {
        add(
            if (f.connected) SetupStep("device.connected", "Connected", "Syncing with Navilife's server", SetupState.DONE)
            else SetupStep("device.connected", "Connected", "Connect this device to Navilife's server", SetupState.TODO),
        )
        when (f.device.notificationsAllowed) {
            null -> add(SetupStep("device.notifications", "Notifications", COULDNT, SetupState.UNKNOWN))
            true -> add(SetupStep("device.notifications", "Notifications", "Allowed", SetupState.DONE))
            false -> add(SetupStep("device.notifications", "Notifications", "Let Navilife tell you when something needs you", SetupState.TODO, SetupFix.NOTIFICATIONS, "Allow"))
        }
        if (!f.device.mac) when (f.device.batteryExempt) {
            // Walk-through 2026-11-02 A11: an unread fact is a row too, so the page has the same rows in every state.
            null -> add(SetupStep("device.battery", "Battery", COULDNT, SetupState.UNKNOWN))
            true -> add(SetupStep("device.battery", "Battery", "Allowed to run in the background", SetupState.DONE))
            false -> add(SetupStep("device.battery", "Battery", "Samsung may put Navilife to sleep", SetupState.TODO, SetupFix.BATTERY, "Keep Navilife awake"))
        }
    }

    const val RECOVERY_KEY = "recovery"

    /** The recovery key's step: made, used (make a new one), not made, or couldn't be read. */
    fun recoveryStep(connected: Boolean, status: RecoveryKeyRules.Status?): SetupStep {
        val title = "Recovery key"
        if (!connected) return SetupStep(RECOVERY_KEY, title, AFTER_CONNECTING, SetupState.LATER)
        return when (status?.state) {
            null -> SetupStep(RECOVERY_KEY, title, COULDNT, SetupState.UNKNOWN)
            RecoveryKeyRules.Status.READY -> SetupStep(RECOVERY_KEY, title, "Made · 24 words on paper get you back in if both devices are lost", SetupState.DONE)
            RecoveryKeyRules.Status.USED -> SetupStep(RECOVERY_KEY, title, "Used to connect a device · make a new one", SetupState.TODO, SetupFix.RECOVERY, "Make one")
            else -> SetupStep(RECOVERY_KEY, title, "24 words on paper get you back in if you lose both devices", SetupState.TODO, SetupFix.RECOVERY, "Make one")
        }
    }

    private fun mac(f: SetupFacts): SetupStep {
        if (f.device.mac) return SetupStep("mac", "Mac", "This Mac", SetupState.DONE)
        return when (val macs = f.server?.macs) {
            null -> unanswered(f, "mac", "Mac")
            0 -> SetupStep("mac", "Mac", "Install Navilife on your Mac (tools/install-mac.sh) and connect it", SetupState.TODO)
            else -> SetupStep("mac", "Mac", if (macs == 1) "Connected" else "$macs Macs connected", SetupState.DONE)
        }
    }
}
