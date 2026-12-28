package os.meka.android.screens

import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import os.meka.core.domain.EntityTypes
import os.meka.core.domain.EventFields
import os.meka.core.domain.MekaSchema
import os.meka.core.sync.HlcClock
import os.meka.core.sync.Replica
import os.meka.core.sync.ReplicaStore
import os.meka.core.sync.fv

/**
 * One invented life every screen's shots share (the walk-through 2026-11-08, A8's last pairs): where two screens show
 * the same thing (the GP's number on Emergency and Facts, the younger child's birthday on People, Ask and Gifts, the
 * next trip on Ask, Trips and Trip lists, the call assistant on Health and Setup), their shots read it from here, so
 * the shots never disagree with each other the way the app itself never would. The week's events and the fast
 * (Brief, Calendar, Bedside and Fasting all stand on Wed 21 Oct 2026 in London) are here too. Invented data only (rule 13).
 */
object ShotLife {
    /**
     * Wed 21 Oct 2026, the day every shot stands on. Walk-through 2026-12-20 A6 (g01 17): Needs you's decide shots stood
     * on Mon 14 Dec beside siblings on this day, so one page read October and December at once; they read it from here.
     */
    const val DAY = 20_747L

    /** 17:15 in London on [DAY], the moment the shots are drawn at. */
    const val NOW_MS = 1_792_599_300_000L

    /**
     * The boys' first names. Walk-through 2026-11-22 A22 (g2a 13): Alex and Sam were the children off for an INSET day
     * and also the person asking him to work from home, a missed caller and the football email's sender. A child is
     * never a shot's sender: messages from home are from [PARTNER], everyone else is one of [ADULTS].
     */
    val CHILDREN: List<String> = listOf("Alex", "Sam")

    /** His wife in every shot (her birthday is in [BIRTHDAYS]). */
    const val PARTNER = "Priya"

    /** Grown-ups who message or email him in the shots; none shares a first name with a child. */
    val ADULTS: List<String> = listOf("Jo", "Kim", "Lee", "Robin", "Casey", "Morgan", "Riley", "Chris Taylor", "Jordan")

    /** [who] as a shot's sender, failing the test if it is one of the children (A22: one name, one person). */
    fun sender(who: String): String {
        check(who.substringBefore(' ') !in CHILDREN) { "$who is one of the children, not a sender (ShotLife.CHILDREN)" }
        return who
    }

    /** The family GP, kept under Emergency → Call and as a Fact. */
    const val GP = "GP: Dr Patel, 01632 960123"

    /** Sam's birthday as People and Ask take it (no year) and as Gifts keeps it (with the year he was born). */
    const val SAM_BIRTHDAY = "Sam's birthday 3 Nov"
    const val SAM_BIRTHDAY_WITH_YEAR = "Sam's birthday 3 Nov 2016"

    /** The older child's birthday, the one Gifts' single-occasion shots keep and its gift ideas go on. */
    const val ALEX_BIRTHDAY = "Alex's birthday 31 Oct 2019"

    /**
     * Every birthday a full set knows, as Gifts keeps them and People reads them from Gifts (the walk-through 2026-11-15
     * A13: People's full shot had Priya and Sam, Gifts' had Alex, Sam and Grandma Rose). Soonest first from Wed 21 Oct.
     */
    val BIRTHDAYS: List<String> = listOf(
        "Priya's birthday 24 Oct 1990",
        ALEX_BIRTHDAY,
        SAM_BIRTHDAY_WITH_YEAR,
        "Grandma Rose's eightieth birthday party at the community hall 6 Nov 1946",
    )

    /** The one occasion a full Gifts set has that isn't a birthday (People lists birthdays only). */
    const val ANNIVERSARY = "Wedding anniversary 20 Aug 2015"

    /** The next trip: the one Trips lists first and Trip lists packs for. */
    const val NEXT_TRIP = "Seville 28–31 Oct"

    /** The trip after it, as Trips' by-hand shot types it and Trip lists starts from Seville (walk-through 2026-11-15 A13). */
    const val LATER_TRIP = "Rome 20–22 Nov"

    /**
     * The Vault's documents, as the Vault keeps them and Trips reads them for the next trip's travel documents (the
     * walk-through 2026-12-01 A11, g6e 2: Trips said "No documents in the Vault" while the Vault listed two passports
     * and a GHIC). A one-document set keeps the first; a full set all of them.
     */
    val VAULT_DOCUMENTS: List<String> = listOf(
        "Passport expires 3 Mar 2029",
        "Alex passport 20 May 2027",
        "Railcard 05/2027",
        "Driving licence expires 12 Nov 2026",
        "Home insurance renews 1 Dec 2026",
        "GHIC 14 Feb 2028",
    )

    /** Something he promised ([promised]) or is waiting for, to or from [who], due in [inDays] (null: no day). */
    data class Owed(val title: String, val who: String?, val inDays: Int?, val promised: Boolean)

    /**
     * What he promised and waits for, as Lists keeps it and People reads it from Lists (the walk-through 2026-12-01 A11,
     * g6d 2: Lists' full shot had "Fix the gate latch for Casey" due today and a garden shop and Oakfield Fencing to wait
     * on, "2 due or to chase", while People's had other promises to Casey, Taylor to chase and no Jo, "1 due or to chase").
     * Each one owed by a person is someone People lists; the two with nobody named are Lists' only. A one-thing set keeps
     * the first; a full set all of them, so both pages read "2 due or to chase": Casey's latch today, Taylor's sign-off.
     */
    val OWED: List<Owed> = listOf(
        Owed("Send Jo the photos", sender("Jo"), 2, promised = true),
        Owed("Fix the gate latch for Casey", sender("Casey"), 0, promised = true),
        Owed("Return the drill", sender("Casey"), null, promised = true),
        Owed("Quote for the fence", sender("Casey"), 3, promised = false),
        Owed("Their sign-off on the long weekend rota for the whole of November", "Taylor Whitfield", 0, promised = false),
        Owed("Parcel from the garden shop", null, 2, promised = false),
        Owed("A refund for the cancelled flight to Lisbon in the summer", null, 7, promised = false),
    )

    /**
     * What Working on's Follow-up chaser chases (the walk-through 2026-12-06 A12, g7 4: Lists had "Return the drill · Casey"
     * under YOU PROMISED while Working on asked him to "Chase Casey: The drill back"). It is the thing Lists already waits
     * on from Casey, so the two pages agree on who owes whom; Working on's shots make it due today to have a chase to say.
     */
    val CHASED: Owed = OWED.first { !it.promised && it.who == "Casey" }

    /** True when [title] is something [OWED] says he promised, so no page may chase it as owed to him. */
    fun isPromised(title: String): Boolean = OWED.any { it.promised && it.title.equals(title, ignoreCase = true) }

    /** Adds [OWED] (only its first when not [full]) through the core, as Lists' and People's shots both do. */
    suspend fun addOwed(core: os.meka.core.facade.MekaCore, full: Boolean) {
        (if (full) OWED else OWED.take(1)).forEach { o ->
            if (o.promised) core.addPromise(o.title, o.who, o.inDays) else core.addWaiting(o.title, o.who, o.inDays)
        }
    }

    /**
     * Adds only [OWED]'s waiting-fors (all of them), as Lists keeps them: Working on's Follow-up chaser reads these, so it
     * chases whom Lists says is due today (the walk-through 2026-12-20 A4, g12 2: Working on said "Chase Casey" while
     * Lists had "Taylor Whitfield · chase today").
     */
    suspend fun addWaitingFors(core: os.meka.core.facade.MekaCore) {
        OWED.filter { !it.promised }.forEach { core.addWaiting(it.title, it.who, it.inDays) }
    }

    /**
     * The renewals Lists' Renewals tab keeps, as Working on's Renewals watcher reads them too (the walk-through 2026-12-20
     * A4, g12 1: Working on watched "Home insurance" while Lists listed three renewals without it). The car insurance is
     * Life admin's and Car's (ShotCar), cancel by the day before; then a monthly subscription and the boiler.
     */
    val RENEWAL_TITLES: List<String> = listOf(ShotCar.INSURANCE, "Streaming subscription", "Boiler service")

    suspend fun addRenewals(core: os.meka.core.facade.MekaCore) {
        val today = core.todayEpochDay()
        core.addRenewal(ShotCar.INSURANCE, os.meka.core.domain.ObligationKind.INSURANCE, today + ShotCar.INSURANCE_DAYS, os.meka.core.domain.RenewalRepeat.YEARLY, "£420", 1)
        core.addRenewal(RENEWAL_TITLES[1], os.meka.core.domain.ObligationKind.SUBSCRIPTION, today + 12, os.meka.core.domain.RenewalRepeat.MONTHLY, "£10.99", null)
        core.addRenewal(RENEWAL_TITLES[2], os.meka.core.domain.ObligationKind.BOILER, today + 40, os.meka.core.domain.RenewalRepeat.YEARLY, null, null)
    }

    /** A full set's Work mode switch: Setup's full shot says the call assistant is on, so Health's full one does too. */
    const val CALL_ASSISTANT_ON_WHEN_FULL = true

    /** A full set's phone holds Android's call screening role: Setup's full shot says so, and Health's full one agrees. */
    const val CALL_SCREENING_WHEN_FULL = true

    /** A full set's work calendar sign-in has expired: Health's full shot offers Reconnect, and Setup's full one too. */
    const val WORK_SIGN_IN_EXPIRED_WHEN_FULL = true

    /**
     * Obi's Face setting in every shot (the walk-through 2026-11-08, A32: Obi's voice showed Face On while Health's voice
     * row said "Face · off"). Health reads the device's own setting, off on a new phone, so Obi's voice shows it off too.
     */
    const val FACE_ON = false

    /** One event of the shots' week: on 2026-10-[day], [startMin]–[endMin] minutes after midnight in London. */
    data class WeekEvent(
        val id: String, val title: String, val day: Int, val startMin: Int, val endMin: Int,
        val calendar: String, val place: String? = null, val allDay: Boolean = false,
    )

    val SWIM = WeekEvent("ev-swim", "Swimming lesson", 21, 18 * 60 + 30, 19 * 60 + 15, "Kids", "Oakfield Leisure Centre")
    val PLANNING = WeekEvent(
        "ev-planning", "Quarterly planning with the design and engineering leads", 21, 10 * 60, 11 * 60 + 30,
        "Personal", "Harbour House, Dock Street",
    )
    val DENTIST = WeekEvent("ev-dentist", "Dentist", 21, 13 * 60 + 45, 14 * 60 + 15, "Personal", "Oakfield Dental")
    val CALL = WeekEvent("ev-call", "Call with Priya", 21, 17 * 60, 17 * 60 + 45, "Personal")
    /**
     * Thursday's one event, in the evening (the walk-through 2026-11-15 A13: it sat at 09:30, an "evening" in the morning
     * inside work, and was the bedside's "first thing" while Tomorrow said the day starts with the gym at 07:40).
     */
    val PARENTS_EVENING = WeekEvent("ev-parents", "Parents' evening at Oakfield School", 22, 18 * 60, 19 * 60, "Kids")

    /**
     * Wednesday's and Thursday's timed events as every screen shows them (the walk-through 2026-11-08, A8: the brief and the
     * bedside had the planning meeting on Wednesday while the Calendar had it on Thursday; only the bedside knew Thursday's
     * parents' evening, only the Calendar Wednesday's call). The swim first, as a screen's "one event" shots keep only it.
     */
    val WEEK: List<WeekEvent> = listOf(SWIM, PLANNING, DENTIST, CALL, PARENTS_EVENING)

    /** Wednesday's all-day event (the school's book fair) and its late dinner, as Today's Schedule card and the brief show them. */
    val BOOK_FAIR = WeekEvent("ev-bookfair", "Book fair week", 21, 0, 24 * 60, "Kids", allDay = true)
    val DINNER = WeekEvent("ev-dinner", "Dinner with Grandma Rose", 21, 20 * 60, 21 * 60 + 30, "Personal")

    /** Friday's inset day and Saturday's football, the rest of the Calendar's "many" days. */
    val INSET_DAY = WeekEvent("ev-inset", "Inset day", 23, 0, 24 * 60, "Kids", allDay = true)
    val FOOTBALL = WeekEvent("ev-football", "Football training", 24, 10 * 60, 11 * 60, "Kids", "Oakfield Rec")

    /**
     * Every event on the Google account in the Calendar's and Calendars' "many" shots (found and fixing week 8, A1 g4a 6:
     * Calendars said "3 events in the next 30 days" from a fixture of its own beside the Calendar's 9): [WEEK], the book
     * fair, the dinner, the inset day and the football, nine in all.
     */
    val CALENDAR_WEEK: List<WeekEvent> = WEEK + listOf(BOOK_FAIR, DINNER, INSET_DAY, FOOTBALL)

    /** Saturday's one thing on the Personal calendar in the Calendar's and Calendars' "one" shots. */
    val HAIRCUT = WeekEvent("ev-haircut", "Haircut", 24, 12 * 60, 12 * 60 + 30, "Personal")

    /**
     * The Calendar's and Calendars' "one" shots (found and fixing week 10, A8 g09 2: the Calendar said "1 event" with no
     * key beside Calendars' "2 events in the next 30 days, across its 2 calendars" from a fixture of its own): the swim
     * on Kids and the haircut on Personal, the same two in both.
     */
    val CALENDAR_ONE: List<WeekEvent> = listOf(SWIM, HAIRCUT)

    /**
     * The by-hand shots' extra Friday (week 10, A8 g09 3: the Calendar's by-hand had them, Calendars' by-hand didn't):
     * three more all-day things beside the inset day, so "+1 more" shows under the first three.
     */
    val HAND_FRIDAY: List<WeekEvent> = listOf(
        WeekEvent("ev7", "Cake sale", 23, 0, 24 * 60, "Kids", allDay = true),
        WeekEvent("ev8", "Mufti day", 23, 0, 24 * 60, "Kids", allDay = true),
        WeekEvent("ev9", "Bin day", 23, 0, 24 * 60, "Kids", allDay = true),
    )

    /** What the by-hand shots rename the Kids calendar to (Calendars' Rename, which the Calendar's key then reads). */
    const val KIDS_RENAMED = "School run"

    /**
     * Wednesday as Today and the brief both show it (the walk-through 2026-11-22, A2: the brief had the planning
     * meeting, the dentist, the call and the swimming lesson while Today's Schedule had a "Training" at Oakfield Rec in
     * the swim's 18:30 slot and none of the others): [WEEK]'s Wednesday, the book fair all day and the dinner.
     */
    val WEDNESDAY: List<WeekEvent> = listOf(BOOK_FAIR) + WEEK.filter { it.day == 21 }.sortedBy { it.startMin } + DINNER

    /**
     * Writes [events] (by default [WEDNESDAY]) into [store] as the server's calendar mirror does, before the core opens
     * it, so a screen that times things around the day (the Day list's Fit times, the walk-through 2026-11-22 A3) sees
     * the same swimming lesson and dinner the Calendar and Today show. [nowMs] stamps the writes.
     */
    fun seedEvents(store: ReplicaStore, nowMs: Long, events: List<WeekEvent> = WEDNESDAY) {
        val london = TimeZone.of("Europe/London")
        fun at(day: Int, min: Int, zone: TimeZone) =
            LocalDateTime(2026, 10, day, min / 60, min % 60).toInstant(zone).toEpochMilliseconds()
        var n = 0
        val mirror = Replica("hh", "server", HlcClock("server", { nowMs }), store, MekaSchema) { "life${n++}" }
        events.forEach { e ->
            mirror.commitLocal(EntityTypes.EVENT, e.id, buildMap {
                put(EventFields.TITLE, e.title.fv())
                if (e.allDay) {
                    put(EventFields.START_AT, at(e.day, 0, TimeZone.UTC).fv())
                    put(EventFields.END_AT, at(e.day + 1, 0, TimeZone.UTC).fv())
                    put(EventFields.ALL_DAY, true.fv())
                } else {
                    put(EventFields.START_AT, at(e.day, e.startMin, london).fv())
                    put(EventFields.END_AT, at(e.day, e.endMin, london).fv())
                }
                put(EventFields.PROVIDER, "google".fv()); put(EventFields.ACCOUNT, "jordan@example.com".fv())
                put(EventFields.CALENDAR, e.calendar.fv())
                e.place?.let { put(EventFields.LOCATION, it.fv()) }
            })
        }
    }

    /** One of Wednesday's tasks: its title, its day ([dayOffset] from Wednesday) and its size in minutes. */
    data class DayTask(val title: String, val dayOffset: Int, val minutes: Int?)

    /** The task Today finishes by 17:15 (it is still open in the 07:40 brief). */
    const val DONE_BY_EVENING = "Reply to Oakfield School"

    /**
     * Wednesday's tasks as Today and the brief both have them (A2: the brief's Focus was "…football run with Sam" while
     * Today's was "…with Alex", and the brief left out the window cleaner that Today's "1 of 6" counts). Yesterday's
     * bins first (overdue), then today's in the order they were added.
     */
    val WEDNESDAY_TASKS: List<DayTask> = listOf(
        DayTask("Order new bins", -1, null),
        DayTask("Book the MOT", 0, 30),
        DayTask(DONE_BY_EVENING, 0, 15),
        DayTask("Fix the gate latch", 0, 60),
        DayTask("Pay the window cleaner", 0, 15),
        DayTask("Plan Saturday's football run with Alex", 0, 120),
    )

    /**
     * Found and fixing week 6, A1 (g3a 1): the task both Today's Up next (at 17:15) and the brief's Focus (at 07:40)
     * name: the first one made. The brief said "Fix the gate latch · Up next" over Today's "Pay the window cleaner"
     * because tasks made in the same millisecond sorted by their ids, which each shot's seed made differently.
     */
    val UP_NEXT: String get() = WEDNESDAY_TASKS.first().title

    /** Adds [WEDNESDAY_TASKS] to [core] ([today] the epoch day of Wed 21 Oct) and returns their ids by title. */
    suspend fun addWednesdayTasks(core: os.meka.core.facade.MekaCore, today: Long): Map<String, String?> =
        WEDNESDAY_TASKS.associate { it.title to core.addOnBoardSized(it.title, today + it.dayOffset, it.minutes) }

    /** Three of [WEDNESDAY_TASKS] he ticks after work (17:40 to 18:04), after Today's 17:15 "1 of 6". */
    val TICKED_AFTER_WORK: List<String> = listOf("Order new bins", "Book the MOT", "Pay the window cleaner")

    /** Three small things he does and ticks the same evening (18:16 to 18:44). */
    val EVENING_EXTRAS: List<String> = listOf("Renew the parking permit", "Call the garage about the clutch", "Water the tomatoes")

    /** Wednesday's evening's other open tasks: a renewal due at 12:00 (overdue by evening) and the daily recycling. */
    const val CAR_INSURANCE = "Renew the car insurance"
    const val RECYCLING = "Take the recycling out"

    /** The long-titled task planned for 14:00 and not done (Shut down's "Planned 14:00"). */
    const val LONG_TASK = "Sort out the boys' swimming kit and the school trip forms before Friday"

    /**
     * Found and fixing week 7, A1 (g6 1): Wednesday's evening as Shut down and the bedside's own Shut down both see it.
     * Shut down ticked "Book the MOT 13:05" and "Pay the window cleaner 14:18" ("7 done today") from a task list of its
     * own while the bedside's Shut down on the same evening said "1 done today" with both still to do. Now both stand on
     * [WEDNESDAY_TASKS]: the school reply done by 16:40 (Today's 17:15 "1 of 6"), [TICKED_AFTER_WORK] and
     * [EVENING_EXTRAS] ticked after work (seven done), [CAR_INSURANCE], [RECYCLING] and [LONG_TASK] still open.
     * [setClock] moves the core's clock for each tick; the caller puts it back to the shot's own time afterwards.
     */
    suspend fun addWednesdayEvening(core: os.meka.core.facade.MekaCore, today: Long, setClock: (Long) -> Unit) {
        val london = TimeZone.of("Europe/London")
        fun at(h: Int, m: Int) = LocalDateTime(2026, 10, 21, h + m / 60, m % 60).toInstant(london).toEpochMilliseconds()
        setClock(at(7, 0))
        val ids = addWednesdayTasks(core, today)
        core.setDue(core.addTask(CAR_INSURANCE), at(12, 0))
        val bins = core.addTask(RECYCLING)
        core.setRepeat(bins, core.repeatChoices(bins).first { it.label == "Every day" }.rule)
        core.schedule(core.addTask(LONG_TASK), at(14, 0))
        setClock(at(16, 40))
        ids[DONE_BY_EVENING]?.let { core.complete(it) }
        TICKED_AFTER_WORK.forEachIndexed { i, t ->
            setClock(at(17, 40 + i * 12))
            ids[t]?.let { core.complete(it) }
        }
        EVENING_EXTRAS.forEachIndexed { i, t ->
            setClock(at(18, 16 + i * 14))
            core.complete(core.addTask(t))
        }
    }

    /** Wednesday's one timed task, at 12:00, as the Calendar shows it ([addWindowCleaner]). */
    const val WINDOW_CLEANER = "Pay the window cleaner"

    /**
     * Found and fixing week 6, A1 (g4a 1): the Calendar's Wednesday has [WINDOW_CLEANER] at 12:00 and its Thursday
     * [addThursday]'s tasks; the Day list's Wednesday and Thursday are the same through this and [addThursday].
     */
    suspend fun addWindowCleaner(core: os.meka.core.facade.MekaCore): String {
        val id = core.addTask(WINDOW_CLEANER)
        core.schedule(id, LocalDateTime(2026, 10, 21, 12, 0).toInstant(TimeZone.of("Europe/London")).toEpochMilliseconds())
        return id
    }

    /**
     * Thursday's first thing: the task dated tomorrow at 07:00 that Tomorrow, the bedside and the brief all lead with
     * (the walk-through 2026-11-15, A22: it sat at 07:40, the minute he leaves for work, so "before work" couldn't happen).
     */
    const val GYM = "Gym before work"
    const val GYM_MIN = 7 * 60

    /** Thursday's untimed task and the bill due that day (Lists → Renewals), as Tomorrow and the bedside count them. */
    const val RING_SCHOOL = "Ring the school about the trip"

    /** The "one" day's one task (Today's and the brief's, week 7 A1), beside the [SWIM] lesson at 18:30. */
    const val ONE_TASK = "Book the MOT"
    const val WATER_BILL = "Water bill"

    /**
     * Adds Thursday's tasks and bill to [core] ([tomorrow] the epoch day of Thu 22 Oct) and returns the two task ids
     * (gym, school), so every screen that looks at tomorrow sees the same day: [GYM] at 07:00 first, [RING_SCHOOL],
     * the [WATER_BILL] due and, from [WEEK], [PARENTS_EVENING] at 18:00.
     */
    suspend fun addThursday(core: os.meka.core.facade.MekaCore, tomorrow: Long): Pair<String, String> {
        val gym = core.addTask(GYM)
        core.setWhen(gym, tomorrow, GYM_MIN)
        val school = core.addTask(RING_SCHOOL)
        core.setWhen(school, tomorrow, null)
        core.addRenewal(WATER_BILL, os.meka.core.domain.ObligationKind.BILL, tomorrow, os.meka.core.domain.RenewalRepeat.MONTHLY, "32.50", null)
        return gym to school
    }

    /**
     * The fast every screen shows on Wed 21 Oct: a 24 h fast (More options → Longer fast) started at 20:00 the evening
     * before, when his 16:8 plan's eating window closes, so it ends at 20:00 Wednesday as the window does (walk-through
     * 2026-12-27 A8, g10 4: it started at 03:45 on a plan whose page says "Next fast from 20:00 · eating 12:00–20:00").
     * Fasting's and Today's shots at 17:15 are 21 h 15 in, 2 h 45 to go; the brief at 07:40 is 11 h 40 in.
     */
    const val FAST_STARTED_MIN = 20 * 60

    /** The shots' fast's goal, in hours: from 20:00 Tuesday to 20:00 Wednesday. */
    const val FAST_HOURS = 24

    /** Minutes the shots' fast has run at [nowMin] minutes after midnight on Wed 21 Oct (it began the day before). */
    fun fastMinutesAt(nowMin: Int): Int = nowMin + 24 * 60 - FAST_STARTED_MIN

    /** Starts the shots' fast as it stands at [nowMin] minutes after midnight on Wed 21 Oct. */
    suspend fun startFast(core: os.meka.core.facade.MekaCore, nowMin: Int): String =
        core.startExtendedFast(FAST_HOURS, fastMinutesAt(nowMin))

    /** One habit as the Habits screen keeps it: its name, Do or Avoid, and its list. */
    data class Habit(val name: String, val avoid: Boolean, val list: String)

    /**
     * The habits every screen shows (the walk-through 2026-11-15, A13: Goals had Read 20 pages, Run and Stretch while
     * its own "Open Habits ›" led to eight others). Goals and Habits both add these, in this order, six days before
     * Wed 21 Oct, then mark them with [markHabits].
     */
    val HABITS: List<Habit> = listOf(
        Habit("Brush teeth", false, "Morning"), Habit("Drink water", false, "Morning"),
        Habit("Walk 20 minutes", false, "All day"), Habit("No shop coffee", true, "All day"),
        Habit("No biscuits", true, "All day"), Habit("No cake", true, "Night time"),
        Habit("Floss", false, "Night time"), Habit("Read 20 pages", false, "Night time"),
    )

    /** Adds [HABITS] to [core] and returns their ids by name. */
    suspend fun addHabits(core: os.meka.core.facade.MekaCore): Map<String, String> =
        HABITS.associate { it.name to core.addHabitToList(it.name, it.avoid, it.list) }

    /**
     * The week's marks, [today] being the epoch day of Wed 21 Oct: Brush teeth and No shop coffee kept all seven days
     * (a 7-day streak each), Drink water today, No biscuits missed yesterday, Read 20 pages missed two days ago. So
     * 3 of 8 are done today.
     */
    suspend fun markHabits(core: os.meka.core.facade.MekaCore, ids: Map<String, String>, today: Long) {
        for ((name, day, mark) in habitMarks(today)) core.setHabitMark(ids.getValue(name), day, mark)
    }

    /** The marks [markHabits] sets, as (habit, epoch day, mark), so Review's week can read the same ticks (A6, g06 11). */
    fun habitMarks(today: Long = DAY): List<Triple<String, Long, os.meka.core.domain.HabitMark>> {
        val done = os.meka.core.domain.HabitMark.DONE
        val missed = os.meka.core.domain.HabitMark.MISSED
        return (0..6).flatMap { back -> listOf(Triple("Brush teeth", today - back, done), Triple("No shop coffee", today - back, done)) } +
            listOf(
                Triple("Drink water", today, done),
                Triple("No biscuits", today - 1, missed),
                Triple("Read 20 pages", today - 2, missed),
            )
    }

    /** The day [addHabits]' habits are made: six days before [DAY], so Thu 15 Oct. */
    const val HABITS_MADE = DAY - 6
}
