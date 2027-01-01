package os.meka.core.domain

import os.meka.core.sync.DELETED_FIELD
import os.meka.core.sync.FieldValue
import os.meka.core.sync.MergePolicy
import os.meka.core.sync.SchemaRegistry

/** Entity type names are part of the wire format: never rename, only add. */
object EntityTypes {
    const val HOUSEHOLD = "household"
    const val PERSON = "person"
    const val TASK = "task"
    const val CHECKLIST_ITEM = "checklist_item"
    const val COMMITMENT = "commitment" // direction OWED_BY_ME | OWED_TO_ME (WaitingFor)
    const val OBLIGATION = "obligation"
    const val DECISION = "decision"
    const val GOAL = "goal"
    const val HABIT = "habit"
    const val HABIT_COMPLETION = "habit_completion"
    const val EVENT = "event"
    const val RELATION = "relation"
    const val CONTEXT_MODE = "context_mode"
    /** One fast (start, goal, end). */
    const val FAST = "fast"
    /** The usual goal and eating window; one entity, id `default`. */
    const val FASTING_PLAN = "fasting_plan"
    /** A news headline mirrored by the server (one per topic and slot, see [News]). */
    const val HEADLINE = "headline"
    /** How many notifications one device posted at an interrupting tier on one day (see [Interruptions]). */
    const val INTERRUPTION_DAY = "interruption_day"
    /** One thing MEKA did on its own, with why and, for a change, what it was before (see [ActivityLog]). */
    const val AGENT_ACTION = "agent_action"
    /** MEKA-only marks on a mirrored calendar event (hidden from my day); id = the event's id (see [EventActions]). */
    const val EVENT_MARK = "event_mark"
    /** MEKA-only marks on a calendar (hidden from Today); id from the calendar's key (see [CalendarRules]). */
    const val CALENDAR_MARK = "calendar_mark"
    /** A message or missed call the Fold held during work mode (after-work summary); id from the capture's id. */
    const val HELD_MESSAGE = "held_message"
    /** An alarm (Alarms): the wake alarm for one morning, id `wake.d<epochDay>` (see [AlarmRules]). */
    const val ALARM = "alarm"
    /** A change Meka made to a real calendar event, sent by the server after the undo window (see [CalendarEdits]). */
    const val EVENT_EDIT = "event_edit"
    /** A Needs you card MEKA proposed from a watched person's message (see [RequestCards]); id from the card's id. */
    const val REQUEST_CARD = "request_card"
    /** A message the messages assistant triaged (lane, gist, draft; never the text, see [TriageCards]); id from the message's id. */
    const val TRIAGE_CARD = "triage_card"
    /** One busy group's digest card for one slot (count, who wrote, the AI's gist; never the messages, see [GroupGists]). */
    const val GROUP_GIST = "group_gist"
    /** A number on the call block list (spam protection); id the number's key (see [BlockedCallers]). */
    const val BLOCKED_CALLER = "blocked_caller"
    /** One thing on the shared shopping list (see [Shopping]); Got is a field, never a delete. */
    const val SHOPPING_ITEM = "shopping_item"
    /** A ground Meka drives to for football, with the travel time he last set there (see [FootballRules]). */
    const val VENUE = "venue"
    /** One club fixture's drive from home with traffic, written by the server (see [TravelRules]); id from the event. */
    const val TRAVEL_TIME = "travel_time"
    /** One line of Theo's and Finn's school year: a day off, a date or a weekly thing (see [School]). */
    const val SCHOOL_ITEM = "school_item"
    /** One favourite dinner and its ingredients (see [MealPlan]). */
    const val MEAL = "meal"
    /** What's for dinner on one day, id `d<epoch day>` (see [MealPlan]). */
    const val MEAL_DAY = "meal_day"
    /** One line of the emergency card his wife sees read-only (see [EmergencyCard]). */
    const val EMERGENCY_ENTRY = "emergency_entry"
    /** One link saved for the train (see [TrainQueue]). */
    const val QUEUE_ITEM = "queue_item"
    /** One line of the work wins log (see [WorkWins]). */
    const val WIN = "win"
    /** One stretch of booked annual leave (see [Leave]). */
    const val LEAVE = "leave"
    /** One fact on the "What MEKA knows" page (see [LifeFacts]). */
    const val LIFE_FACT = "life_fact"
    /** One request waiting for Meka's yes in the approvals inbox (see [Approvals]). */
    const val APPROVAL = "approval"
    /** One thing to do or get at a place, "when I'm near Tesco: milk" (see [Errands]). */
    const val ERRAND = "errand"
    /** One appointment kept up with on an interval, "Dentist every 6 months" (see [Appointments]). */
    const val APPOINTMENT = "appointment"
    /** A checklist saved under a name, "Weekly shop" (see [ChecklistTemplates]). */
    const val CHECKLIST_TEMPLATE = "checklist_template"
    /** A milestone on the way to a goal, "Run 10k" (see [Goals]; Goals, properly, slice 2). */
    const val GOAL_MILESTONE = "goal_milestone"
    /** Goals, properly, slice 3 (2026-10-11): one update to a numeric goal ("+£200"). */
    const val GOAL_ENTRY = "goal_entry"
    /** Bin days, slice 1 (2026-10-12): one bin and its collection pattern, "Black bin every other Tuesday" (see [Bins]). */
    const val BIN = "bin"
    /** Bin days, slice 3 (2026-10-12): a one-off move or skip of one collection, "Black bin Sat 2 Jan instead of 29 Dec". */
    const val BIN_MOVE = "bin_move"
    /** Gift planner, slice 1 (2026-10-12): one birthday or anniversary, "Mum's birthday 3 Nov" (see [Gifts]). */
    const val OCCASION = "occasion"
    /** Gift planner, slice 1 (2026-10-12): one gift idea noted against an occasion. */
    const val GIFT_IDEA = "gift_idea"
    /** Travel mode, slice 1 (2026-10-12): one trip, "Barcelona 14–18 Nov" (see [Trips]). */
    const val TRIP = "trip"
    /** Travel mode, slice 1 (2026-10-12): one booking on a trip, "Flight BA478 Sat 14 Nov 07:40 ref ABC123". */
    const val TRIP_BOOKING = "trip_booking"
    /** The Vault, slice 1 (2026-10-12): one document and the day it runs out, "Theo passport 20 May 2027" (see [Documents]). */
    const val VAULT_DOC = "vault_doc"
    /** Messages grouped per chat, slice 3c (2026-10-12): a busy chat's one-line AI summary (never the messages, see [ChatSummaries]). */
    const val CHAT_SUMMARY = "chat_summary"

    /** Trading approvals, slice 2 (2026-10-12): one device's fingerprint-only approval key, id = the device's id (see [ApprovalKeys]). */
    const val APPROVAL_KEY = "approval_key"
    /** Fold review 17:56, slice 3 (2026-10-12): whose club session a repeating series is, id from the series (see [ClubChildRules]). */
    const val CLUB_SERIES = "club_series"
    /** About you (rule 13), slice 1 (2026-10-13): the household profile, one entity, id "me" (see [AboutYouStore]). */
    const val HOUSEHOLD_PROFILE = "household_profile"
    /** Inbox autopilot, slice 3b (2026-10-13): one tidy the server did in one mail account, with its Undo (see [MailAutopilotRules]). */
    const val MAIL_TIDY = "mail_tidy"
    /** Inbox autopilot, slice 5a (2026-10-13): one newsletter or promo sender in one mail account, with Unsubscribe (see [MailUnsubscribeRules]). */
    const val MAIL_SENDER = "mail_sender"
    /** Inbox autopilot, slice 6a (2026-10-13): one email that needs Meka, as a card in Needs you, with Done and Snooze (see [MailNeedsRules]). */
    const val MAIL_ITEM = "mail_item"
    /** Inbox autopilot, slice 8a (2026-10-13): one mail account's backlog clean-up plan, from the server (see [MailBacklogRules]). */
    const val MAIL_BACKLOG = "mail_backlog"
    /** Inbox autopilot, slice 3g (2026-10-14): one parcel read from a mail account's shipping emails, from the server (see [ParcelRules]). */
    const val PARCEL = "parcel"
    /** Weekly reflection, slice 1 (2026-10-15): one week's look back, id `w<the week's Monday>` (see [Reflections]). */
    const val REFLECTION = "reflection"
    /** Kids' admin, slice 1 (2026-10-15): one child's sizes and when they were checked, id `c-<name folded>` (see [Kids]). */
    const val KID_ADMIN = "kid_admin"
    /** Kids' admin, slice 5 (2026-10-15): one child's chore, id `<kid_admin id>~<title folded>` (see [KidChores]). */
    const val KID_CHORE = "kid_chore"
    /** Kids' admin, slice 5 (2026-10-15): one chore ticked on one day, id `<chore id>@<epoch day>` (see [KidChores]). */
    const val KID_CHORE_TICK = "kid_chore_tick"
    /** Promises, receipts and renewals from email, slice 1 (2026-10-15): one find the server read from a mail account (a renewal to add), with Add / Not needed (see [MailRenewalRules]). */
    const val MAIL_FIND = "mail_find"
    /** Follow-up radar, slice 3 (2026-10-15): how many days he waits for one person's reply, id "fw" + a hash of the name (see [MailFollowUpRules]). */
    const val FOLLOW_UP_WAIT = "follow_up_wait"
    /** Discord channel watch, slice 1 (2026-10-16): one post from a channel he follows, kept by the Fold, with Done (see [DiscordStore]). */
    const val DISCORD_POST = "discord_post"
    /** Money manager, slice 1 (2026-10-16): one bank or card account he imports statements into, id `a-<name folded>` (see [Money]). */
    const val MONEY_ACCOUNT = "money_account"
    /** Money manager, slice 1 (2026-10-16): one statement line, id from its account, day, amount and words (see [MoneyRules.txnId]). */
    const val MONEY_TXN = "money_txn"
    /** Money manager, slice 1 (2026-10-16): his category for one merchant ("Tesco is Groceries"), id `m<hash>` (see [Money.setCategory]). */
    const val MONEY_RULE = "money_rule"
    /** Money manager, slice 2 (2026-10-16): one kind of money tip he hid ("habit", "over", "rise"), id the kind (see [MoneyTips]). */
    const val MONEY_TIPS = "money_tips"
    /** Money manager, slice 3 (2026-10-16): one watchdog alert he put away ("That's fine"), id the alert's id (see [MoneyWatch]). */
    const val MONEY_ALERT = "money_alert"
    /** Money manager, slice 8 (2026-10-17): one thing he typed for his net worth ("Pension", "Car loan"), id `n-<name folded>` (see [MoneyWorth]). */
    const val MONEY_WORTH = "money_worth"
    /** Money manager, slice 14 (2026-10-17): one shared payment his partner made that he typed ("Tesco £42.50"), id `s<hash>` (see [MoneyShared]). */
    const val MONEY_SHARED = "money_shared"
    /** Trading tracker, slice 1 (2026-10-17): one Hyperliquid public address he follows, id `w<hash>`, with what the server read (see [TradingTracker]). */
    const val TRADING_WALLET = "trading_wallet"
    /** Reading and learning, slice 1 (2026-10-18): one book, podcast or course on his reading list, a random id (see [Reading]). */
    const val READING_ITEM = "reading_item"
    /** The Vault, slice 2a (2026-10-18): the household's Vault key's id, one entity, id "household" (see [VaultKeys]). */
    const val VAULT_KEY = "vault_key"
    /** The Vault, slice 2a: one phone's or Mac's key-agreement key asking for the Vault key, id its device id. */
    const val VAULT_MEMBER = "vault_member"
    /** The Vault, slice 2a: the Vault key sealed for one device (id its device id) or for the recovery key (id "recovery"). */
    const val VAULT_WRAP = "vault_wrap"
    /** Clean-ups (2026-10-19): a new phone or Mac asking to join, id the ask's request id; written only by the server (see [DeviceJoinRules]). */
    const val DEVICE_JOIN = "device_join"
    /** Trip lists, slice 1 (2026-10-26): one thing to buy, pack or do before leaving on a trip (see [TripLists]). */
    const val TRIP_ITEM = "trip_item"
    /** Trip lists, slice 2e (2026-10-26): a trip's lists saved as a template for next time (see [TripLists.saveTemplate]). */
    const val TRIP_TEMPLATE = "trip_template"
    /** Study plan, slice 1 (2026-10-26): a course under Goals (see [Study]). */
    const val STUDY_COURSE = "study_course"
    /** Study plan, slice 1 (2026-10-26): one lesson of a course, in its module (see [Study]). */
    const val STUDY_LESSON = "study_lesson"
    /** Money, his own categories (2026-10-27): one category he made ("Vape"), id `k<hash of the name>` (see [MoneyOwnCategories]). */
    const val MONEY_CATEGORY = "money_category"
    /** Ada plans with you, part 3 slice 3 (2026-11-02): one errand Meka asked Obi for, worked on by the server (see [ObiJobs]). */
    const val OBI_JOB = "obi_job"
    /** Routines, slice 1 (2026-11-06): one routine (name, when, its steps, on/off; see [Routines]). */
    const val ROUTINE = "routine"
    /** Obi on calls, slice 2a (2026-11-07): one call card for a booking Obi rings a business about (see [BookingCalls]). */
    const val BOOKING_CALL = "booking_call"
    /** Countdowns, slice 1 (2026-11-12): one countdown typed in Countdowns, "Holiday 13 Feb" (see [Countdowns]). */
    const val COUNTDOWN = "countdown"
    /** Countdowns, slice 1 (2026-11-12): the one on Today, Days or Sleeps and the hidden automatic ones (one entity). */
    const val COUNTDOWN_SETTING = "countdown_setting"
    /** Spending plans, slice 1 (2026-11-12): one plan under Money's Plan tab, "Christmas gifts" (see [SpendPlans]). */
    const val SPEND_PLAN = "spend_plan"
    /** Spending plans, slice 1 (2026-11-12): one person or thing on a plan, with its amount and month. */
    const val SPEND_PLAN_ITEM = "spend_plan_item"
    /** Coloured tags on tasks (2027-01-01): one of his tags, a name and a colour ([TaskTags]); the defaults are never written until changed. */
    const val TASK_TAG = "task_tag"

    val ALL = listOf(
        HOUSEHOLD, PERSON, TASK, CHECKLIST_ITEM, COMMITMENT, OBLIGATION, DECISION,
        GOAL, HABIT, HABIT_COMPLETION, EVENT, RELATION, CONTEXT_MODE, FAST, FASTING_PLAN, HEADLINE, INTERRUPTION_DAY,
        AGENT_ACTION, EVENT_MARK, CALENDAR_MARK, HELD_MESSAGE, ALARM, EVENT_EDIT, REQUEST_CARD,
        TRIAGE_CARD, GROUP_GIST, BLOCKED_CALLER, SHOPPING_ITEM, VENUE, TRAVEL_TIME, SCHOOL_ITEM, MEAL, MEAL_DAY,
        EMERGENCY_ENTRY, WIN, QUEUE_ITEM, LEAVE, LIFE_FACT, APPROVAL, ERRAND, APPOINTMENT,
        CHECKLIST_TEMPLATE, GOAL_MILESTONE, GOAL_ENTRY, BIN, BIN_MOVE, OCCASION, GIFT_IDEA, TRIP, TRIP_BOOKING, CHAT_SUMMARY,
        APPROVAL_KEY, VAULT_DOC, CLUB_SERIES, HOUSEHOLD_PROFILE, MAIL_TIDY, MAIL_SENDER, MAIL_ITEM,
        MAIL_BACKLOG, PARCEL, REFLECTION, KID_ADMIN, KID_CHORE, KID_CHORE_TICK, MAIL_FIND,
        FOLLOW_UP_WAIT, DISCORD_POST, MONEY_ACCOUNT, MONEY_TXN, MONEY_RULE, MONEY_TIPS, MONEY_ALERT, MONEY_WORTH,
        TRADING_WALLET, MONEY_SHARED, READING_ITEM, VAULT_KEY, VAULT_MEMBER, VAULT_WRAP, DEVICE_JOIN, TRIP_ITEM, TRIP_TEMPLATE,
        STUDY_COURSE, STUDY_LESSON, MONEY_CATEGORY, OBI_JOB, ROUTINE, BOOKING_CALL, COUNTDOWN, COUNTDOWN_SETTING, SPEND_PLAN, SPEND_PLAN_ITEM,
        TASK_TAG,
    )
}

enum class Lifecycle { INBOX, ACTIVE, SOMEDAY, WAITING, DONE, CANCELLED;
    val isTerminal: Boolean get() = this == DONE || this == CANCELLED
    /** Someday, done and cancelled items never consume planning capacity (owner amendment 9). */
    val consumesCapacity: Boolean get() = this == INBOX || this == ACTIVE || this == WAITING
}

/** [TRADING]: a trade idea kept from a followed Discord post (Discord channel watch, slice 4): a note, never an order. */
enum class SomedayKind { IDEA, PURCHASE, PROJECT, TRIP, BOOK, RESEARCH, APPLICATION, HOME_IMPROVEMENT, TRADING, OTHER }
enum class CommitmentDirection { OWED_BY_ME, OWED_TO_ME }
/** [HOME]: a home upkeep job (smoke alarm test, gutters, filters; Home upkeep, V1), nothing to pay or renew. */
enum class ObligationKind { MOT, CAR_TAX, CAR_SERVICE, INSURANCE, BOILER, SUBSCRIPTION, BILL, LICENCE, WARRANTY, HOME, OTHER }
/**
 * A goal's horizon (Goals, properly, slice 1, 2026-10-11). Goals written before then carry SHORT, MEDIUM or LONG; they
 * are read as MONTH, QUARTER and YEAR ([GoalRules.parseHorizon]) and never rewritten.
 */
enum class GoalHorizon { WEEK, MONTH, QUARTER, YEAR, SOMEDAY }
enum class DecisionStatus { ACTIVE, REVISITING, SUPERSEDED }
enum class Visibility { HOUSEHOLD, PRIVATE }
enum class MembershipRole { OWNER, ADULT, CHILD_PROFILE }
enum class Trust { TRUSTED_USER, DERIVED, UNTRUSTED_EXTERNAL }

/** Field names shared by all actionable primitives (ADR-008). */
object ActionableFields {
    const val TITLE = "title"
    const val NOTES = "notes"
    const val LIFECYCLE = "lifecycle"
    const val OWNER_PERSON_ID = "ownerPersonId"
    const val DUE_AT = "dueAtMs"
    const val PRIORITY = "priority"
    const val GOAL_ID = "goalId"
    const val SOMEDAY_KIND = "somedayKind"
    const val VISIBILITY = "visibility"
    const val PROVENANCE_SOURCE = "provenanceSource"
    const val PROVENANCE_TRUST = "provenanceTrust"
    const val CREATED_AT = "createdAtMs"
    const val COMPLETED_AT = "completedAtMs"
    const val DELETED = DELETED_FIELD
}

object TaskFields {
    const val SCHEDULED_AT = "scheduledAtMs"
    const val ESTIMATE_MINUTES = "estimateMinutes"
    const val CONTEXT_MODE = "contextMode"
    /** Repeat rule (iCalendar RRULE subset, see [Recurrence]); Null when the task doesn't repeat. */
    const val RECURRENCE = "recurrence"
    /** The series this occurrence belongs to (the id of the task the repeat was first set on). */
    const val SERIES_ID = "seriesId"
    /** The local day (epoch day) this occurrence belongs to in its series. Never changed by a snooze. */
    const val OCCURRENCE_DAY = "occurrenceDay"
    /** A snoozed occurrence waits until this local day (epoch day) before it shows again. */
    const val DEFERRED_TO_DAY = "deferredToDay"
    /** A prep task's calendar event (calendar actions): the event it prepares for. */
    const val EVENT_ID = "eventId"
    /** Remind me (task detail): when to remind, epoch ms; Null for no reminder. Moves with the task's When. */
    const val REMIND_AT = "remindAtMs"
    /**
     * Roll-over (Week board, slice 1; additive): the local day (epoch day) Meka answered the three-carry prompt
     * ([RollOverRules]); absent until then, so it asks once.
     */
    const val CARRY_ASKED_DAY = "carryAskedDay"
    /**
     * Week board, slice 2 (additive, Lww): the task's place within its day on the Board, smaller first
     * ([WeekBoardRules.RANK_STEP] apart); absent until he orders that day, so the day keeps its usual order.
     */
    const val BOARD_RANK = "boardRank"
    /**
     * Week board, slice 4 (additive, Lww): the Monday (epoch day) of the week a task with no day is parked in, on that
     * week's "This week" lane ([WeekBoardRules.parked]); absent for every other task. Out of Today until it has a day.
     */
    const val BOARD_WEEK = "boardWeek"
    /**
     * Goals with habits, step 6 (additive, Lww): the task's place in his Top priorities, smaller first
     * ([TopPriorityRules.RANK_STEP] apart); absent (or Null once taken off) for a task not in the list.
     */
    const val TOP_RANK = "topRank"
    /**
     * Option B slice 3, the colour categories (additive, Lww): the part of his life a task belongs to, a [BoardArea] name,
     * or [BoardAreaRules.NONE] once he takes it off; absent until he picks one (Navilife guesses meanwhile).
     */
    const val AREA = "boardArea"
    /**
     * Ada plans with you, part 2 (additive, Lww): the keys of Obi's ✦ thoughts on this card he put away, ";"-joined
     * ([BoardHintRules.withDismissed]); absent until he puts one away.
     */
    const val BOARD_HINT_NO = "boardHintNo"
    /**
     * Coloured tags (2027-01-01, additive, Lww): the id of the tag he put on the task ([TaskTags]), or
     * [TaskTagRules.NONE] once he takes it off; absent until he tags it (an area he set shows its tag meanwhile).
     */
    const val TAG = "tag"
}

object ChecklistFields {
    const val TASK_ID = "taskId"
    const val TEXT = "text"
    const val CHECKED = "checked"
    const val POSITION = "position"
}

object CommitmentFields {
    const val DIRECTION = "direction"
    const val COUNTERPARTY_PERSON_ID = "counterpartyPersonId"
    const val COUNTERPARTY_LABEL = "counterpartyLabel"
    const val EXPECTED_AT = "expectedAtMs"
    const val LAST_INTERACTION_AT = "lastInteractionAtMs"
    const val FOLLOW_UP_AT = "followUpAtMs"
    const val CONFIDENCE = "confidencePct"
    const val SOURCE_REF = "sourceRef"
}

object DecisionFields {
    const val STATEMENT = "statement"
    const val DECIDED_AT = "decidedAtMs"
    const val RATIONALE = "rationale"
    const val CONTEXT = "context"
    const val RELATED_GOAL_IDS = "relatedGoalIds" // comma-separated ids; relations are also written as RELATION entities
    const val RELATED_PERSON_IDS = "relatedPersonIds"
    const val REVIEW_AT = "reviewAtMs"
    const val STATUS = "status"
    const val SUPERSEDES = "supersedesDecisionId"
}

/**
 * An obligation (renewals and bills radar): a dated, often repeating duty. The due date is `dueAtMs` (stored as
 * 09:00 local on its day, like chase dates). Fields added 2026-10-06; never rename, only add.
 */
object ObligationFields {
    /** [ObligationKind] name. */
    const val KIND = "kind"
    /** What it's for ("Golf AB12 CDE", "Home"); free text until People/Vault entities can be referenced. */
    const val SUBJECT_LABEL = "subjectLabel"
    /** Repeat rule (the same RRULE subset as tasks, see [Recurrence]); Null for a one-off. */
    const val RECURRENCE = "recurrence"
    /** Cost per occurrence in pence; Null when not known. */
    const val COST_MINOR = "costMinor"
    /** ISO currency code of [COST_MINOR]; GBP for now. */
    const val CURRENCY = "currency"
    /** How many days before the due date MEKA starts showing it. */
    const val LEAD_DAYS = "leadDays"
    /** Last day to cancel or switch before it renews (09:00 local on that day); Null when there is none. */
    const val CANCEL_BY_AT = "cancelByAtMs"
    /** When it was last renewed, paid or done. */
    const val LAST_DONE_AT = "lastDoneAtMs"
    /**
     * Bills due (2026-10-12, additive, LWW): where Meka pays it ("https://www.octopus.energy/dashboard"), opened from the
     * row and the reminder's Pay; http(s) only ([SessionRules.cleanAppLink]). MEKA only opens it, never pays.
     */
    const val PAY_LINK = "payLink"
    /**
     * Kids' admin, slice 2 (2026-10-15, additive, LWW): the child a club fee is for, as the `kid_admin` id
     * ([KidsRules.idFor], "c-alex"); Null for every other radar item. The fee is an ordinary bill (kind BILL), so Bills
     * due's one reminder covers it.
     */
    const val FOR_CHILD = "forChild"
    /**
     * Bills due, completeness (2026-10-19, additive, LWW): the cost in pence before Meka last changed it
     * ([Renewals.setCost]), so this period's reminder can say the bill went up or down; Null when it hasn't changed.
     * Only shown while the due day is still [PREV_COST_FOR] (the period the change was made in).
     */
    const val PREV_COST = "prevCostMinor"
    /** The due time ([ActionableFields.DUE_AT], ms) the [PREV_COST] change belongs to; Done moving it on ends the flag. */
    const val PREV_COST_FOR = "prevCostForMs"
}

object GoalFields {
    const val TARGET = "target"
    const val HORIZON = "horizon"
    const val PROGRESS_PCT = "progressPct"
    /** Goals, properly, slice 1 (2026-10-11, additive, LWW): why it matters, in Meka's words. */
    const val WHY = "why"
    /** Local epoch day it should be done by; null for none. */
    const val DUE_DAY = "dueDay"
    /** The bigger goal this one sits under (year → month → week); null at the top. */
    const val PARENT_ID = "parentId"
    /** Slice 3 (2026-10-11, additive, LWW): a numeric goal's number to reach, in hundredths ("£2,000" = 200000). */
    const val METRIC_TARGET = "metricTarget"
    /** Its unit as typed: "£" (a currency, written before the number) or a word written after it ("books", "km"). */
    const val METRIC_UNIT = "metricUnit"
    /** A habit whose ticks each add 1 to the number (habit-fed); null for none. */
    const val METRIC_HABIT_ID = "metricHabitId"
    /** The local epoch day the number started counting (the chart starts here; habit ticks count from it). */
    const val METRIC_SINCE_DAY = "metricSinceDay"
    /**
     * Money manager (6), 2026-10-18 (additive, LWW): a £ goal that follows a Money account's balance — the account's id;
     * absent or Null for none. Linked inside Money (behind the lock); brought up to date each time Money opens.
     */
    const val METRIC_MONEY_ACCOUNT = "metricMoneyAccount"
    /**
     * Goals, properly, item 6 (2026-10-12, additive, LWW): the Monday (local epoch day) of the week it was picked as one
     * of that week's goals (the week ahead's pick of up to three); absent when it isn't picked.
     */
    const val WEEK_OF = "weekOf"
}

/** Goals, properly, slice 3 (2026-10-11, additive): one update to a numeric goal, one entity each. */
object GoalEntryFields {
    const val GOAL_ID = "goalId"
    /** Local epoch day it counts on. */
    const val DAY = "day"
    /** Signed, in hundredths ("+£200" = 20000, "-1 book" = -100). */
    const val AMOUNT = "amountX100"
    const val AT = "atMs"
    const val DELETED = ActionableFields.DELETED
}

/** Goals, properly, slice 2 (2026-10-11, additive): a goal's milestones, one entity each. */
object GoalMilestoneFields {
    const val GOAL_ID = "goalId"
    const val TITLE = "title"
    /** Ticked; LWW, so a tick and an untick on two devices end on the latest. */
    const val DONE = "done"
    const val DONE_AT = "doneAtMs"
    /** Orders the milestones (oldest first). */
    const val CREATED_AT = "createdAtMs"
    const val DELETED = ActionableFields.DELETED
}

object HabitFields {
    const val TARGET_PER_WEEK = "targetPerWeek"
    const val PREFERRED_TIMING = "preferredTiming"
    /** How long one go takes, so the planner can make room for it. */
    const val MINUTES = "minutes"
    /** Gym (2026-10-08, additive, LWW): MEKA books this habit's sessions into the week around the calendar ([SessionRules]). */
    const val BOOK_SLOTS = "bookSlots"
    /** Gym (additive, LWW): the rotating labels, "Push|Pull|Legs"; absent or empty for none. */
    const val ROTATION = "rotation"
    /** Gym (2026-10-08, additive, LWW): a link to the workout app ("https://hevy.com"), opened from Today's card; http(s) only. */
    const val APP_LINK = "appLink"
    /** Habits rebuilt (2026-11-12, additive, LWW): "avoid" for a habit he keeps off (No biscuits); absent or "do" otherwise. */
    const val KIND = "kind"
    /** Habits rebuilt (additive, LWW): a list of his own ("Weekend"); absent for Morning, All day or Night time (from [PREFERRED_TIMING]). */
    const val LIST = "list"
    /** Habits screen, slice 3 (additive, LWW): the daily reminder, minutes after local midnight (0–1439); absent or Null for none. */
    const val REMIND_AT = "remindAt"
    /** Goals with habits, step 2 (2026-12-29, additive, LWW): the last local epoch day it runs; absent or Null for no end. */
    const val UNTIL_DAY = "untilDay"
    /** Goals with habits, step 2 (additive, LWW): it runs until its goal's number reaches this (×100); absent or Null for none. */
    const val UNTIL_X100 = "untilX100"
    /** Goals with habits, step 2 (additive, LWW): why it finished by itself, "date" or "number"; absent while it runs. */
    const val ENDED_BY = "endedBy"
}

/** One habit on one local day. Id `<habitId>.d<epochDay>` so two devices ticking the same day write one entity. */
object HabitCompletionFields {
    const val HABIT_ID = "habitId"
    const val DAY = "day"
    const val DONE = "done"
    const val AT = "atMs"
    /** Gym (additive, LWW): "Didn't go" on a booked session; the session is rebooked on another day. Done wins over it. */
    const val MISSED = "missed"
    /** Gym (additive, LWW): the rotation label the session was ("Push"). */
    const val LABEL = "label"
    /** Gym (additive, LWW): an optional one-line note ("5 km", "push day"). */
    const val NOTE = "note"
}

/** A fast. `endedAtMs` is Null while it runs. All LWW: a fast has one author at a time. */
object FastFields {
    const val STARTED_AT = "startedAtMs"
    const val ENDED_AT = "endedAtMs"
    const val TARGET_HOURS = "targetHours"
    /** Fasting v2 (additive): "extended" for a fast of days (a 5-day fast, a fast until Friday 18:00); absent for the daily window. */
    const val KIND = "kind"
    /** Fasting v2 (additive): the goal as a moment ("until Friday 18:00"); absent when the goal is [TARGET_HOURS] from the start. */
    const val GOAL_AT = "goalAtMs"
}

/** The fasting plan: usual goal and the eating window as local minutes of the day. */
object FastingPlanFields {
    const val TARGET_HOURS = "targetHours"
    const val EATING_START_MIN = "eatingStartMin"
    const val EATING_END_MIN = "eatingEndMin"
}

object PersonFields {
    const val DISPLAY_NAME = "displayName"
    const val RELATIONSHIP = "relationship" // SELF, SPOUSE, CHILD, FRIEND, COACH ...
    const val IS_PRINCIPAL = "isPrincipal"
}

object HouseholdFields {
    const val NAME = "name"
    const val TIMEZONE = "timezone"
}

/**
 * Merge policy per field (ADR-003). Anything that a person would be surprised to see silently
 * overwritten is [MergePolicy.UserVisible]; bookkeeping is [MergePolicy.Lww].
 */
object MekaSchema : SchemaRegistry {
    private val lifecycleTerminal = MergePolicy.TerminalWins(
        setOf(FieldValue.Text(Lifecycle.DONE.name), FieldValue.Text(Lifecycle.CANCELLED.name)),
    )

    private val userVisible = setOf(
        ActionableFields.TITLE, ActionableFields.DUE_AT, TaskFields.SCHEDULED_AT,
        ChecklistFields.TEXT, DecisionFields.STATEMENT, DecisionFields.REVIEW_AT,
        CommitmentFields.EXPECTED_AT, CommitmentFields.FOLLOW_UP_AT, GoalFields.TARGET, ObligationFields.CANCEL_BY_AT,
        PersonFields.DISPLAY_NAME, HouseholdFields.NAME,
    )

    override fun policyFor(entityType: String, field: String): MergePolicy = when {
        // Calendar events are a mirror of the provider, written by one author (the server): plain LWW, never conflicts.
        entityType == EntityTypes.EVENT -> MergePolicy.Lww
        // Headlines likewise: only the server's news ingestion writes them.
        entityType == EntityTypes.HEADLINE -> MergePolicy.Lww
        // Interruption counts: each entity is written only by the device named in its id.
        entityType == EntityTypes.INTERRUPTION_DAY -> MergePolicy.Lww
        // Activity entries: written by MEKA when it acts; only the undo marks change afterwards.
        entityType == EntityTypes.AGENT_ACTION -> MergePolicy.Lww
        // Event marks: a switch per event; the latest tap on any device wins.
        entityType == EntityTypes.EVENT_MARK -> MergePolicy.Lww
        // Calendar marks likewise: a switch per calendar.
        entityType == EntityTypes.CALENDAR_MARK -> MergePolicy.Lww
        // Held messages: written once by the Fold; Done on either device clears them for good.
        entityType == EntityTypes.HELD_MESSAGE && field == HeldMessageFields.CLEARED -> MergePolicy.TrueWins
        entityType == EntityTypes.HELD_MESSAGE && field == HeldMessageFields.URGENT -> MergePolicy.TrueWins
        entityType == EntityTypes.HELD_MESSAGE && field == HeldMessageFields.KEPT_ON_DONE -> MergePolicy.TrueWins
        entityType == EntityTypes.HELD_MESSAGE && field == HeldMessageFields.RECORDING_DELETED -> MergePolicy.TrueWins
        entityType == EntityTypes.HELD_MESSAGE -> MergePolicy.Lww
        // Alarms: the latest set, snooze or dismiss on any device wins.
        entityType == EntityTypes.ALARM -> MergePolicy.Lww
        // Calendar edits: written once by the device that made them; Undo only ever sets true, the outcome only the server.
        entityType == EntityTypes.EVENT_EDIT -> MergePolicy.Lww
        // Request cards: written once by the Fold; Add or Not a task on either device clears them for good.
        entityType == EntityTypes.REQUEST_CARD && field == RequestCardFields.RESOLVED -> MergePolicy.TrueWins
        entityType == EntityTypes.REQUEST_CARD -> MergePolicy.Lww
        // Triage cards likewise: written once by the Fold; Sent, Not now or Seen on either device clears them for good.
        entityType == EntityTypes.TRIAGE_CARD && field == TriageCardFields.RESOLVED -> MergePolicy.TrueWins
        entityType == EntityTypes.TRIAGE_CARD -> MergePolicy.Lww
        // Group digest cards: written once by the Fold; Caught up (and its Undo) on either device, last one wins.
        entityType == EntityTypes.GROUP_GIST -> MergePolicy.Lww
        // Chat summaries: only the Fold writes them; its latest summary of a chat wins.
        entityType == EntityTypes.CHAT_SUMMARY -> MergePolicy.Lww
        // The block list: Block and Unblock on either device, the latest wins.
        entityType == EntityTypes.BLOCKED_CALLER -> MergePolicy.Lww
        // Shopping: Got and Put back on any device (or his wife's page), the latest wins; a removal is for good.
        entityType == EntityTypes.SHOPPING_ITEM && field == ShoppingFields.DELETED -> MergePolicy.TrueWins
        entityType == EntityTypes.SHOPPING_ITEM -> MergePolicy.Lww
        // Venues: the travel time last set for a ground on any device wins.
        entityType == EntityTypes.VENUE -> MergePolicy.Lww
        // Club series: whose session it is, set on any device; the latest wins.
        entityType == EntityTypes.CLUB_SERIES -> MergePolicy.Lww
        // About you: each detail typed on either app (or the Fold's one-off copy); the latest edit wins.
        entityType == EntityTypes.HOUSEHOLD_PROFILE -> MergePolicy.Lww
        // Mail tidies: the server writes what it did and when it put it back; Undo is asked on either app, latest wins.
        entityType == EntityTypes.MAIL_TIDY -> MergePolicy.Lww
        // Mail senders: the server writes the sender and the outcome; Unsubscribe is asked on either app, latest wins.
        entityType == EntityTypes.MAIL_SENDER -> MergePolicy.Lww
        // Mail cards: the server writes the email and what it did; Done, Undo and Snooze come from either app, latest wins.
        entityType == EntityTypes.MAIL_ITEM -> MergePolicy.Lww
        // Backlog plans: the server writes the plan; Approve (slice 8b) comes from either app, latest wins.
        entityType == EntityTypes.MAIL_BACKLOG -> MergePolicy.Lww
        // Parcels: only the server writes them, from the shipping emails; its latest reading wins.
        entityType == EntityTypes.PARCEL -> MergePolicy.Lww
        // Mail finds: the server writes the find once; Add / Not needed (and their Undo) come from either app, latest wins.
        entityType == EntityTypes.MAIL_FIND -> MergePolicy.Lww
        // Discord posts: written once by the Fold; Done and its Undo, the latest tap on either app wins.
        entityType == EntityTypes.DISCORD_POST -> MergePolicy.Lww
        // Follow-up waits: one per person, set (and put back with Undo) on either app; the latest choice wins.
        entityType == EntityTypes.FOLLOW_UP_WAIT -> MergePolicy.Lww
        // Drive times: only the server writes them; its latest answer wins.
        entityType == EntityTypes.TRAVEL_TIME -> MergePolicy.Lww
        // School: a line removed on any device is gone for good; the cover answer and its Undo, the latest wins.
        entityType == EntityTypes.SCHOOL_ITEM && field == SchoolFields.DELETED -> MergePolicy.TrueWins
        entityType == EntityTypes.SCHOOL_ITEM -> MergePolicy.Lww
        // Meals: a favourite removed on any device is gone for good; ingredients and each day's dinner, the latest wins.
        entityType == EntityTypes.MEAL && field == MealFields.DELETED -> MergePolicy.TrueWins
        entityType == EntityTypes.MEAL -> MergePolicy.Lww
        entityType == EntityTypes.MEAL_DAY -> MergePolicy.Lww
        // The emergency card: a line removed on any device is gone for good; its details, the latest edit wins.
        entityType == EntityTypes.EMERGENCY_ENTRY && field == EmergencyFields.DELETED -> MergePolicy.TrueWins
        entityType == EntityTypes.EMERGENCY_ENTRY -> MergePolicy.Lww
        // The train queue: a link removed on any device is gone for good; done/back and the rest, the latest edit wins.
        entityType == EntityTypes.QUEUE_ITEM && field == QueueFields.DELETED -> MergePolicy.TrueWins
        entityType == EntityTypes.QUEUE_ITEM -> MergePolicy.Lww
        entityType == EntityTypes.READING_ITEM -> MergePolicy.Lww
        // The Vault key's bookkeeping (slice 2a): opaque values, the latest write wins.
        entityType == EntityTypes.VAULT_KEY -> MergePolicy.Lww
        entityType == EntityTypes.VAULT_MEMBER -> MergePolicy.Lww
        entityType == EntityTypes.VAULT_WRAP -> MergePolicy.Lww
        entityType == EntityTypes.DEVICE_JOIN -> MergePolicy.Lww
        // Work wins: a win removed on any device is gone for good; its text, the latest edit wins.
        entityType == EntityTypes.WIN && field == WinFields.DELETED -> MergePolicy.TrueWins
        entityType == EntityTypes.WIN -> MergePolicy.Lww
        // Reflections: one per week; the latest save, skip or removal (and its Undo) on any device wins.
        entityType == EntityTypes.REFLECTION -> MergePolicy.Lww
        // Kids' admin: one entity per child; each size and the check stamp, the latest edit on any device wins.
        entityType == EntityTypes.KID_ADMIN -> MergePolicy.Lww
        // Chores: removed and put back with Undo, so the latest edit wins; a day's tick, the latest tap wins.
        entityType == EntityTypes.KID_CHORE -> MergePolicy.Lww
        entityType == EntityTypes.KID_CHORE_TICK -> MergePolicy.Lww
        // Annual leave: a stretch removed on any device is gone for good; its days and name, the latest edit wins.
        entityType == EntityTypes.LEAVE && field == LeaveFields.DELETED -> MergePolicy.TrueWins
        entityType == EntityTypes.LEAVE -> MergePolicy.Lww
        // Facts: a fact removed on any device is gone for good; its value and AI choice, the latest edit wins.
        entityType == EntityTypes.LIFE_FACT && field == FactFields.DELETED -> MergePolicy.TrueWins
        entityType == EntityTypes.LIFE_FACT -> MergePolicy.Lww
        // Approvals: an answer given on any device stands (declined beats approved when both are given, see
        // [Approval.state]); the rest is written once by whoever asked.
        entityType == EntityTypes.APPROVAL && field == ApprovalFields.APPROVED -> MergePolicy.TrueWins
        entityType == EntityTypes.APPROVAL && field == ApprovalFields.DECLINED -> MergePolicy.TrueWins
        entityType == EntityTypes.APPROVAL -> MergePolicy.Lww
        // Approval keys: each device writes only its own; a renewed key replaces the old one.
        entityType == EntityTypes.APPROVAL_KEY -> MergePolicy.Lww
        // Errands: one removed on any device is gone for good; done/back and the rest, the latest edit wins.
        entityType == EntityTypes.ERRAND && field == ErrandFields.DELETED -> MergePolicy.TrueWins
        entityType == EntityTypes.ERRAND -> MergePolicy.Lww
        // Appointments: one removed on any device is gone for good; the rest, the latest edit wins.
        entityType == EntityTypes.APPOINTMENT && field == AppointmentFields.DELETED -> MergePolicy.TrueWins
        entityType == EntityTypes.APPOINTMENT -> MergePolicy.Lww
        // Checklist templates: one removed on any device is gone for good; saving over one, the latest save wins.
        entityType == EntityTypes.CHECKLIST_TEMPLATE && field == ChecklistTemplateFields.DELETED -> MergePolicy.TrueWins
        entityType == EntityTypes.CHECKLIST_TEMPLATE -> MergePolicy.Lww
        // Goal milestones: one removed on any device is gone for good; ticks and titles, the latest edit wins.
        entityType == EntityTypes.GOAL_MILESTONE && field == GoalMilestoneFields.DELETED -> MergePolicy.TrueWins
        entityType == EntityTypes.GOAL_MILESTONE -> MergePolicy.Lww
        // Numeric goal updates: one removed on any device is gone for good; the rest is written once.
        entityType == EntityTypes.GOAL_ENTRY && field == GoalEntryFields.DELETED -> MergePolicy.TrueWins
        entityType == EntityTypes.GOAL_ENTRY -> MergePolicy.Lww
        // Bins: one removed on any device is gone for good; the pattern, the latest edit wins.
        entityType == EntityTypes.BIN && field == BinFields.DELETED -> MergePolicy.TrueWins
        entityType == EntityTypes.BIN -> MergePolicy.Lww
        // Bin one-offs: one taken back on any device is gone for good; the day it moves to, the latest edit wins.
        entityType == EntityTypes.BIN_MOVE && field == BinMoveFields.DELETED -> MergePolicy.TrueWins
        entityType == EntityTypes.BIN_MOVE -> MergePolicy.Lww
        // Birthdays and anniversaries, and gift ideas: one removed on any device is gone for good; the rest, the latest edit wins.
        entityType == EntityTypes.OCCASION && field == OccasionFields.DELETED -> MergePolicy.TrueWins
        entityType == EntityTypes.OCCASION -> MergePolicy.Lww
        entityType == EntityTypes.GIFT_IDEA && field == GiftIdeaFields.DELETED -> MergePolicy.TrueWins
        entityType == EntityTypes.GIFT_IDEA -> MergePolicy.Lww
        // Trips and their bookings: one removed on any device is gone for good; the rest, the latest edit wins.
        entityType == EntityTypes.TRIP && field == TripFields.DELETED -> MergePolicy.TrueWins
        entityType == EntityTypes.TRIP -> MergePolicy.Lww
        entityType == EntityTypes.TRIP_BOOKING && field == TripBookingFields.DELETED -> MergePolicy.TrueWins
        entityType == EntityTypes.TRIP_BOOKING -> MergePolicy.Lww
        entityType == EntityTypes.TRIP_ITEM && field == TripItemFields.DELETED -> MergePolicy.TrueWins
        entityType == EntityTypes.TRIP_ITEM -> MergePolicy.Lww
        entityType == EntityTypes.TRIP_TEMPLATE && field == TripTemplateFields.DELETED -> MergePolicy.TrueWins
        entityType == EntityTypes.TRIP_TEMPLATE -> MergePolicy.Lww
        // Study plan: a removed lesson is gone for good (Undo writes a copy); a course's `removed`, a tick, the rest LWW.
        entityType == EntityTypes.STUDY_LESSON && field == StudyLessonFields.DELETED -> MergePolicy.TrueWins
        entityType == EntityTypes.STUDY_LESSON -> MergePolicy.Lww
        entityType == EntityTypes.STUDY_COURSE -> MergePolicy.Lww
        // Vault documents: one removed on any device is gone for good; the title and date, the latest edit wins.
        entityType == EntityTypes.VAULT_DOC && field == VaultDocFields.DELETED -> MergePolicy.TrueWins
        entityType == EntityTypes.VAULT_DOC -> MergePolicy.Lww
        // Money: imported lines, accounts and his categories; a removal and a re-import (or an Undo), the latest wins.
        entityType == EntityTypes.MONEY_ACCOUNT -> MergePolicy.Lww
        entityType == EntityTypes.MONEY_TXN -> MergePolicy.Lww
        entityType == EntityTypes.MONEY_RULE -> MergePolicy.Lww
        entityType == EntityTypes.MONEY_TIPS -> MergePolicy.Lww
        entityType == EntityTypes.MONEY_ALERT -> MergePolicy.Lww
        entityType == EntityTypes.MONEY_WORTH -> MergePolicy.Lww
        entityType == EntityTypes.MONEY_SHARED -> MergePolicy.Lww
        // His own categories: a removal and a re-make (or an Undo), the latest wins.
        entityType == EntityTypes.MONEY_CATEGORY -> MergePolicy.Lww
        entityType == EntityTypes.TRADING_WALLET -> MergePolicy.Lww
        // Errands he asked Obi for: his Stop on any device stands; the rest (his words, the server's steps), the latest wins.
        entityType == EntityTypes.OBI_JOB && field == ObiJobFields.STOPPED -> MergePolicy.TrueWins
        entityType == EntityTypes.OBI_JOB -> MergePolicy.Lww
        // Routines: one removed on any device is gone for good; the switch, the name and the steps, the latest wins.
        entityType == EntityTypes.ROUTINE && field == RoutineFields.DELETED -> MergePolicy.TrueWins
        entityType == EntityTypes.ROUTINE -> MergePolicy.Lww
        // Call cards: a Cancel on any device stands; his edits, Call now and the server's progress, the latest wins.
        entityType == EntityTypes.BOOKING_CALL && (field == BookingCallFields.CANCELLED || field == BookingCallFields.HANG_UP || field == BookingCallFields.TAKE_OVER || field == BookingCallFields.LISTEN) -> MergePolicy.TrueWins
        entityType == EntityTypes.BOOKING_CALL -> MergePolicy.Lww
        field == ActionableFields.DELETED -> MergePolicy.TrueWins
        field == ActionableFields.LIFECYCLE -> lifecycleTerminal
        // Countdowns: one removed on any device is gone for good; the rest and the setting, the latest edit wins.
        entityType == EntityTypes.COUNTDOWN && field == CountdownFields.DELETED -> MergePolicy.TrueWins
        entityType == EntityTypes.COUNTDOWN -> MergePolicy.Lww
        entityType == EntityTypes.COUNTDOWN_SETTING -> MergePolicy.Lww
        // Spending plans: a plan or thing removed on any device is gone for good; ticks and amounts, the latest edit wins.
        (entityType == EntityTypes.SPEND_PLAN || entityType == EntityTypes.SPEND_PLAN_ITEM) && field == ActionableFields.DELETED -> MergePolicy.TrueWins
        entityType == EntityTypes.SPEND_PLAN || entityType == EntityTypes.SPEND_PLAN_ITEM -> MergePolicy.Lww
        // Tags: a rename, recolour, move, removal or its Undo on any device, the latest wins.
        entityType == EntityTypes.TASK_TAG -> MergePolicy.Lww
        entityType == EntityTypes.CHECKLIST_ITEM && field == ChecklistFields.CHECKED -> MergePolicy.TrueWins
        field in userVisible -> MergePolicy.UserVisible
        else -> MergePolicy.Lww
    }
}
