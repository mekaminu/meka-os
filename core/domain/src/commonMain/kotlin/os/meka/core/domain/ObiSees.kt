package os.meka.core.domain

/**
 * Obi sees everything (Meka 2026-10-28 19:32 and 19:45: "Please ensure he sees everything I have" … "I need the orb to
 * be the same"): the areas of Navilife Obi can read, each with the Ask lines' kind it fills ([kind]), the screen that
 * holds it ([screen], what Obi names when it is empty) and whether its lines can carry other people's words
 * ([max] lines at most, as Ask sends them; [untrusted]: the session's cards then pass the gate as untrusted ones do).
 *
 * The same provider fills Ask's <today> block and answers Live's [LiveToolRules.NAVILIFE_TOOL] look-up on the device,
 * so the orb (Live or not) and typed Ask see the same lines. The day's calendar and tasks, mail and money keep their
 * own look-ups ([LiveToolRules.LOOK_UP_TOOL], [LiveToolRules.MAIL_TOOL], [LiveToolRules.MONEY_TOOL]).
 */
enum class ObiArea(val key: String, val kind: AskItemKind, val label: String, val screen: String, val max: Int, val untrusted: Boolean = false) {
    STUDY("study", AskItemKind.STUDY, "Study", "Goals → Study", StudyAskRules.ASK_MAX),
    GOALS("goals", AskItemKind.GOALS, "Goals", "Goals", GoalAskRules.ASK_GOALS + 1 + GoalDayAskRules.ASK_MAX),
    TRIPS("trips", AskItemKind.TRIPS, "Trips and trip lists", "Trips", TripAskRules.ASK_LINES + TripListAskRules.ASK_LINES),
    CHECKLISTS("checklists", AskItemKind.CHECKLISTS, "Task checklists", "the task's own checklist", ChecklistAskRules.ASK_LISTS + 1),
    SHOPPING("shopping", AskItemKind.SHOPPING, "Shopping list", "Shopping", 1, untrusted = true),
    MEALS("meals", AskItemKind.MEALS, "Meal plan", "Meals", 1, untrusted = true),
    ERRANDS("errands", AskItemKind.ERRANDS, "Errands by place", "Errands", ErrandAskRules.ASK_PLACES + 1),
    APPOINTMENTS("appointments", AskItemKind.APPOINTMENTS, "Appointments", "Appointments", AppointmentAskRules.ASK_ITEMS + 1),
    RENEWALS("renewals", AskItemKind.RENEWALS, "Renewals and home jobs", "Home → Renewals", RenewalAskRules.ASK_ITEMS),
    BINS("bins", AskItemKind.BINS, "Bin days", "Home → Bins", 1 + BinRules.ASK_BINS + BinRules.ASK_DAYS),
    CAR("car", AskItemKind.CAR, "Car", "Car", CarAskRules.ASK_LINES_ALL),
    GIFTS("gifts", AskItemKind.GIFTS, "Birthdays and gifts", "Gifts", 1 + GiftAskRules.ASK_ITEMS),
    PEOPLE("people", AskItemKind.PEOPLE, "People and promises", "People", PeopleAskRules.ASK_LINES),
    // School emails first, slice 6: the week's school things first ([SchoolAskRules.weekLines]); most are written from
    // the school's emails, so other people's words.
    SCHOOL("school", AskItemKind.SCHOOL, "School dates", "Kids → School", SchoolAskRules.ASK_WEEK + SchoolRules.ASK_OFF + SchoolRules.ASK_DATES + SchoolRules.ASK_WEEKLY, untrusted = true),
    LEAVE("leave", AskItemKind.LEAVE, "Annual leave", "Leave", LeaveAskRules.MAX_LINES),
    WINS("wins", AskItemKind.WINS, "Work wins", "Wins", WinAskRules.ASK_ITEMS + 1),
    QUEUE("queue", AskItemKind.QUEUE, "Train queue", "Train queue", QueueAskRules.ASK_ITEMS + QueueAskRules.ASK_DONE + 1, untrusted = true),
    FACTS("facts", AskItemKind.FACTS, "What Navilife knows", "What Navilife knows", FactAskRules.ASK_ALL + 1),
    PROTECTED("protected", AskItemKind.PROTECTED, "Protected time", "Settings → Protected time", ProtectedRules.ASK_LINES),
    LIFE_ADMIN("life_admin", AskItemKind.LIFE_ADMIN, "Life admin hour", "Life admin", 1),
    DATE_NIGHT("date_night", AskItemKind.DATE_NIGHT, "Date night", "Date night", 1),
    COMMUTE("commute", AskItemKind.COMMUTE, "Commute", "Work mode", CommuteAskRules.ASK_LINES),
    // Slice 3: the areas Ask didn't carry yet. All of each when the question is about it, else one counts line.
    NEEDS_YOU("needs_you", AskItemKind.NEEDS_YOU, "Needs you", "Needs you", AskRules.NEEDS_YOU_MAX),
    BOARD("board", AskItemKind.BOARD, "the Week board's No day yet and Someday", "Calendar → Board (⋯ No day yet, Someday)", ObiMoreRules.BOARD_MAX),
    DECISIONS("decisions", AskItemKind.DECISIONS, "Decisions", "Lists → Decisions", ObiMoreRules.DECISIONS_MAX),
    READING("reading", AskItemKind.READING, "Reading", "Reading", ObiMoreRules.READING_MAX),
    // A club session's title comes from a club's calendar, so the Kids lines count as other people's words.
    KIDS("kids", AskItemKind.KIDS, "Kids", "Kids", KidAskRules.ASK_LINES, untrusted = true),
    // Slice 4 ([ObiRestRules]): the places that were Later. Headlines are other people's words.
    EMERGENCY("emergency", AskItemKind.EMERGENCY, "the emergency card", "Ask → Life → Emergency card", ObiRestRules.EMERGENCY_MAX),
    NEWS("news", AskItemKind.NEWS, "News", "Ask → Daily → News", ObiRestRules.NEWS_MAX, untrusted = true),
    VOICE_NOTES("voice_notes", AskItemKind.VOICE_NOTES, "Voice notes", "Ask → Daily → Voice notes", ObiRestRules.VOICE_NOTES_MAX),
    HEALTH("health", AskItemKind.HEALTH, "Navilife's health (what's working)", "Ask → Settings → Health", ObiRestRules.HEALTH_MAX),
    VAULT("vault", AskItemKind.VAULT, "the Vault's documents", "Ask → Settings → Vault", ObiRestRules.VAULT_MAX),
    // Ada plans with you, part 3 slice 1 ([WorkingOnRules]): the standing errands, his own renewals, birthdays and waiting-fors.
    WORKING_ON("working_on", AskItemKind.WORKING_ON, "What Obi is working on", "Ask → Daily → Obi is working on", WorkingOnRules.ASK_MAX),
    // Your team, slice 3 ([TeamAskRules]): each helper's day and what waits on him, the screen's own words.
    TEAM("team", AskItemKind.TEAM, "Your team", "Ask → Daily → Your team", TeamAskRules.ASK_MAX),
    // Countdowns, Obi reads them ([CountdownAskRules]): every countdown with its day and how long to go.
    COUNTDOWNS("countdowns", AskItemKind.COUNTDOWNS, "Countdowns", "Ask → Life → Countdowns", CountdownAskRules.ASK_MAX);

    companion object {
        fun of(key: String?): ObiArea? = key?.trim()?.lowercase()?.let { k -> entries.firstOrNull { it.key == k } }
        val KEYS: List<String> get() = entries.map { it.key }
    }
}

object ObiSees {
    /** What the model is told for an area Navilife doesn't have. */
    val NO_AREA: String get() =
        "Navilife has no area by that name. Use one of: ${ObiArea.KEYS.joinToString(", ")}; for a day's calendar and tasks use " +
            "${LiveToolRules.LOOK_UP_TOOL}, for email ${LiveToolRules.MAIL_TOOL}, for money and trading ${LiveToolRules.MONEY_TOOL}."
    /** ... when the device couldn't read it just now. */
    const val FAILED = "Navilife couldn't read that just now. Say you can't see it at the moment."

    /** The prompt's rule (Meka 2026-10-28): Obi never says he has "no view" of something in the app. */
    const val NEVER_NO_VIEW = "Never say you have no view of, or no access to, something in Navilife: if it isn't in what you were sent, look it up with the tool; if Navilife truly has nothing, say so and which screen would hold it."

    /** The look-up's answer: the area's lines as Ask's <today> block writes them ("study: …"), or where it would be. */
    fun answer(area: ObiArea, lines: List<String>): String =
        if (lines.isEmpty()) "Navilife has nothing in ${area.label} yet; it would be on the ${area.screen} screen. Say so plainly."
        else lines.joinToString("\n") { "${area.kind.wire}: ${it.replace(Regex("""\s+"""), " ").trim().take(AskRules.MAX_LINE)}" }
}
