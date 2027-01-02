package os.meka.android.today

import os.meka.android.designsystem.ContainerOrigins
import os.meka.android.designsystem.LocalContainerOrigins
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.lightCardEdge
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import os.meka.core.domain.NeedsYouFilter
import os.meka.core.domain.NeedsYouPart
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import os.meka.core.domain.NeedsYouLayoutRules
import os.meka.core.domain.NeedsYouDecideRules
import os.meka.core.domain.NeedsYouSection
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import os.meka.android.designsystem.BreathingRing
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.footFade
import os.meka.android.designsystem.MekaPane
import os.meka.android.designsystem.MekaSharedLayout
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.work.AfterWorkCard
import os.meka.android.work.AfterWorkHost
import androidx.compose.ui.Alignment
import kotlinx.coroutines.launch
import os.meka.android.calendar.EventUndoBar
import os.meka.android.calendar.rememberEventUndo
import os.meka.core.domain.DecisionCard
import os.meka.core.domain.RequestCard
import os.meka.core.domain.SchoolCover
import os.meka.core.domain.TriageCard
import os.meka.core.domain.CardFinish
import os.meka.core.domain.ChatFinishTap
import os.meka.core.domain.ChatShadeRules
import os.meka.core.domain.TriageChat
import os.meka.core.domain.InstantTapRules
import os.meka.core.domain.InstantMailRules
import os.meka.core.domain.ChatSummaryRules
import os.meka.core.domain.TriageChatRules
import os.meka.core.domain.NeedsYouOpenRules
import os.meka.core.domain.TriageReplyRules
import os.meka.android.work.ChatSummarise
import os.meka.android.work.LiveReplies
import os.meka.core.domain.DecisionEffect
import os.meka.core.domain.BoardFeedRules
import os.meka.core.domain.DecisionMove
import os.meka.core.domain.NeedsYouStackRules
import os.meka.core.domain.NeedsYouMeanwhileRules
import os.meka.core.domain.NeedsYouGroup
import os.meka.core.domain.NeedsYouGroupRules
import os.meka.core.domain.HabitItem
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.core.domain.Task
import os.meka.core.domain.NeedsYouStack
import os.meka.core.domain.CommandCentreRules
import os.meka.android.calendar.EventUndo
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.rememberUpdatedState
import os.meka.core.facade.MekaCore
import androidx.compose.runtime.LaunchedEffect
import os.meka.android.MekaApplication
import androidx.compose.ui.platform.LocalContext

/**
 * NEEDS YOU: a stack of decisions (four tabs, slice 2): conflicts, overdue, due today but unscheduled, then "From your
 * lists" when chases, reviews or renewals are due. Right = yes/do, left = later, up = open, each card with its why
 * ([DecisionStackView]). Approvals join the stack in V1. Same layout rules as Today: two panes when wide, the detail
 * springs up over the stack when narrow.
 */
@Composable
fun NeedsYouRoute(core: MekaCore, openLists: () -> Unit = {}) {
    val today by core.today.collectAsState()
    val stack by core.needsYouStack.collectAsState()
    val conflicts by core.conflicts.collectAsState()
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val undo = rememberEventUndo()
    val actions = todayActions(core, scope, { selectedId }, { selectedId = it }, undo)
    val selected = rememberOpenTask(core, selectedId, today.needsYou.map { it.task }, today)
    var showAfterWork by rememberSaveable { mutableStateOf(false) }
    val app = LocalContext.current.applicationContext as MekaApplication
    val openAfterWork by app.openAfterWork.collectAsState()
    LaunchedEffect(openAfterWork) {
        if (openAfterWork) { showAfterWork = true; app.openAfterWork.value = false }
    }
    val moves = rememberDecisionMoves(core, undo, openTask = { selectedId = it }, openLists = openLists)

    // Where the top card sits, so Open grows the task's detail out of it on the closed Fold (container transform).
    val origins = remember { ContainerOrigins() }
    MekaSharedLayout(Modifier.fillMaxSize()) {
      CompositionLocalProvider(LocalContainerOrigins provides origins) {
        BoxWithConstraints(Modifier.fillMaxSize().background(Meka.colors.background)) {
            val twoPane = maxWidth >= 600.dp
            // The approved look on the open Fold: two columns (To decide + Messages | FYI + Mail) while no task is open;
            // a task opened from the stack takes the right side as its detail and the list is one column beside it.
            val columns = NeedsYouLayoutRules.twoColumns(maxWidth.value.toInt(), taskOpen = selected != null)
            // Shared by both columns, so the chips, the open chat and the header's height hold across them.
            val filter = rememberSaveable { mutableStateOf(NeedsYouFilter.ALL) }
            val openChat = rememberSaveable { mutableStateOf<String?>(null) }
            val headerHeight = remember { mutableStateOf(0) }
            // Walk-through A27: the title row's height, so the right column's Close all sits level with "Needs you".
            val headerRowHeight = remember { mutableStateOf(0) }
            // Grouped and folding, slice 3: both columns read one set of open boxes, so Open all / Close all reaches both.
            val openGroups = rememberOpenGroups()
            // Week 8, A15: whether the list has a gold lead of its own, so the task open beside it keeps its Done in ink.
            val listLeads = remember { mutableStateOf(false) }
            val list: @Composable (Modifier) -> Unit = { m ->
                if (columns) {
                    Row(m.testTag(NEEDS_YOU_COLUMNS_TAG)) {
                        NeedsYouColumn(core, stack, moves, Modifier.weight(1f).fillMaxHeight(), openAfterWork = { showAfterWork = true },
                            part = NeedsYouPart.LEFT, filterState = filter, openChatState = openChat, headerHeight = headerHeight, openGroupsState = openGroups,
                            headerRowHeight = headerRowHeight)
                        NeedsYouColumn(core, stack, moves, Modifier.weight(1f).fillMaxHeight(), openAfterWork = { showAfterWork = true },
                            part = NeedsYouPart.RIGHT, filterState = filter, openChatState = openChat, headerHeight = headerHeight, openGroupsState = openGroups,
                            headerRowHeight = headerRowHeight)
                    }
                } else {
                    NeedsYouColumn(core, stack, moves, m, openAfterWork = { showAfterWork = true },
                        filterState = filter, openChatState = openChat, headerHeight = headerHeight, openGroupsState = openGroups, leadState = listLeads)
                }
            }
            // Opening the Fold grows the detail out beside the stack; closed, the detail springs up over it.
            TwoPaneMorph(
                twoPane && !columns,
                list = list,
                detail = { m -> DetailPane(selected, conflicts.filter { it.taskId == selected?.id }, actions, m, besideLead = listLeads.value) },
            )
            var shown by remember { mutableStateOf<Task?>(null) }
            if (selected != null) shown = selected
            MekaPane(visible = selected != null && !twoPane, origin = { origins[shown?.id] }) {
                shown?.let { s ->
                    DetailPane(s, conflicts.filter { it.taskId == s.id }, actions, Modifier.fillMaxSize(), onClose = { selectedId = null })
                }
            }
            MekaPane(visible = showAfterWork) { AfterWorkHost(onClose = { showAfterWork = false }) }
            RequestChangePane(core, moves)
            ArchivedAllHost(core, moves)
            JunkReviewHost(core, moves)
            EventUndoBar(undo, Modifier.align(Alignment.BottomCenter), gold = os.meka.core.domain.NeedsYouPageGold.UNDO_IS_GOLD)
        }
      }
    }
}


/**
 * The task [selectedId] names: one of [known] (the screen's own tasks), else read from the core, so a reminder under
 * Coming up (due tomorrow, not one of Today's tasks) opens its detail too (works by hand, Needs you: its tap did
 * nothing). Read again whenever [today] changes, so the detail follows edits and closes when the task goes.
 */
@Composable
internal fun rememberOpenTask(core: MekaCore, selectedId: String?, known: List<Task>, today: Any): Task? {
    val own = known.firstOrNull { it.id == selectedId }
    val other by androidx.compose.runtime.produceState<Task?>(null, selectedId, own == null, today) {
        value = if (selectedId == null || own != null) null else runCatching { core.taskForDetail(selectedId) }.getOrNull()
    }
    return own ?: other?.takeIf { it.id == selectedId }
}

/** The stack's moves, and the cards set aside with "Later" on this screen (nothing is written; back of the stack). */
internal class DecisionMoves(
    val onMove: (DecisionCard, DecisionMove) -> Unit,
    private val aside: MutableState<List<String>>,
    /** Opens Lists (a Waiting on or renewal row under "Nothing needs you"). */
    val openLists: () -> Unit = {},
    /** Add · Change · Not a task on a request card (V1, requests slice 4). */
    val onRequest: (RequestCard, RequestChoice) -> Unit = { _, _ -> },
    /** The task Change just made, open over the screen ([RequestChangePane]); null when none. */
    val changed: MutableState<RequestChange?> = mutableStateOf(null),
    /**
     * Send · Open chat · Edit · Not now · Seen on a triaged message (V1, messages slice 3). [single]: the card is its
     * chat's only one, so Send and Seen also clear its notification from the shade (messages grouped per chat, slice 2b).
     */
    val onTriage: (TriageCard, TriageChoice, Boolean) -> Unit = { _, _, _ -> },
    /**
     * Done, Mark read or Open … to mark read on a chat's card (messages grouped per chat, slices 1–2): every message in
     * it seen on both devices, the notification's own Mark as read on Meka's tap, then its notifications cleared.
     */
    val onTriageChat: (TriageChat, ChatFinishTap) -> Unit = { _, _ -> },
    /** Later on a chat's open row (the approved look): out of Needs you on both devices till 08:00, Undo on the bar. */
    val onTriageLater: (TriageChat) -> Unit = {},
    /** Task on a chat's open row: one "Reply to …" task, the chat done; Undo deletes the task. */
    val onTriageTask: (TriageChat) -> Unit = {},
    /** "Clear this chat from the shade as it comes" switched on a chat's card (slice 2b). */
    val onChatArrival: (TriageChat, Boolean) -> Unit = { _, _ -> },
    /** The chat read to its last message under Show all (slice 2b): its notifications leave the shade, nothing else. */
    val onChatReadToEnd: (TriageChat) -> Unit = {},
    /** "Send all 3": each easy reply's draft, as its card shows it, on Meka's one tap. */
    val onSendAll: (List<TriageCard>) -> Unit = {},
    /** The undo bar, for the group digest's Caught up and group switches (slice 4). */
    val undoLine: (String, (suspend () -> Unit)?) -> Unit = { _, _ -> },
    /** I'll work from home · Covered on a school day off's cover question (school rhythm, slice 1). */
    val onSchoolCover: (SchoolCover, Boolean) -> Unit = { _, _ -> },
    /** Opens a task (a reminder under Coming up, Fold review 2026-10-12 17:56 item 3). */
    val openTask: (String) -> Unit = {},
    /** "Archived for you" shows which emails, slice 3: All tidied mail open over the screen ([ArchivedAllHost]). */
    val archivedAll: MutableState<Boolean> = mutableStateOf(false),
    /** The kind a Needs you tile opened All tidied mail on ([os.meka.core.domain.TidiedKind] id); null = the last 30 days. */
    val archivedAllKind: MutableState<String?> = mutableStateOf(null),
    /** Review opens its own list, slice 1: the Empty Junk card whose review is open over the screen ([JunkReviewHost]). */
    val junkReview: MutableState<String?> = mutableStateOf(null),
    /** Week board item (5) part 3: To a day… on an overdue or due-today card; Undo on the bar. */
    val onToDay: (DecisionCard, Long) -> Unit = { _, _ -> },
    /**
     * Taps feel instant (Meka 2026-10-25): the message and card ids decided on this screen, hidden in the next frame
     * while the core's write follows ([InstantTapRules]); a failure brings them back with a line saying why.
     */
    val decided: MutableState<Set<String>> = mutableStateOf(emptySet()),
) {
    val setAside: List<String> get() = aside.value
    val hidden: Set<String> get() = decided.value
    fun hide(ids: Collection<String>) { decided.value = InstantTapRules.hide(decided.value, ids) }
    fun restore(ids: Collection<String>) { decided.value = InstantTapRules.restore(decided.value, ids) }
    /** The views changed: forget the decided ids they no longer hold (their writes landed). */
    fun settle(present: Collection<String>) {
        val next = InstantTapRules.settle(decided.value, present)
        if (next != decided.value) decided.value = next
    }
}

/**
 * What each move on a card does, shared by the Needs you tab and the command centre on the open Fold: Done and
 * Tomorrow go through the core with an undo; Open and Choose open the task ([openTask]); Go through opens Lists; Later
 * sets a card aside on this screen.
 */
@Composable
internal fun rememberDecisionMoves(core: MekaCore, undo: EventUndo, openTask: (String?) -> Unit, openLists: () -> Unit): DecisionMoves {
    val scope = rememberCoroutineScope()
    val aside = remember { mutableStateOf(listOf<String>()) }
    val changed = remember { mutableStateOf<RequestChange?>(null) }
    val junkReview = remember { mutableStateOf<String?>(null) }
    val decided = remember { mutableStateOf(emptySet<String>()) }
    fun hide(ids: Collection<String>) { decided.value = InstantTapRules.hide(decided.value, ids) }
    fun restore(ids: Collection<String>) { decided.value = InstantTapRules.restore(decided.value, ids) }
    val latestOpenTask by rememberUpdatedState(openTask)
    val latestOpenLists by rememberUpdatedState(openLists)
    val context = LocalContext.current.applicationContext
    return remember(core, undo, scope) {
        DecisionMoves({ card, move ->
            when (val effect = card.effect(move)) {
                DecisionEffect.COMPLETE_TASK, DecisionEffect.SNOOZE_TASK -> {
                    val id = card.taskId
                    // Taps feel instant: the card leaves in the next frame; the write follows.
                    if (id != null) hide(listOf(card.id))
                    if (id != null) scope.launch {
                        val done = runCatching { core.decide(id, effect) }.getOrElse { e ->
                            restore(listOf(card.id))
                            undo.show(InstantTapRules.failedLine(card.yesLabel, e.message), null)
                            return@launch
                        }
                        if (done != null) undo.show(NeedsYouStackRules.message(card, move)) { restore(listOf(card.id)); core.undoDecision(done) }
                    }
                }
                DecisionEffect.OPEN_TASK -> latestOpenTask(card.taskId)
                DecisionEffect.OPEN_LISTS -> latestOpenLists()
                // Top up (the call assistant's credit): the billing page in the browser; MEKA never pays anything.
                DecisionEffect.OPEN_LINK -> card.link?.let { link ->
                    val view = android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(link))
                        .addCategory(android.content.Intent.CATEGORY_BROWSABLE)
                        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(view) }
                }
                // Inbox fixes, slice 2: Approve on an account's clean-up (synced; the server moves it from its next
                // check); Undo withdraws it while nothing has moved.
                // Taps feel instant (4b, Meka 2026-10-25 01:50): the card leaves at once and never comes back while the
                // write catches up; a failure brings it back with the reason.
                DecisionEffect.APPROVE_BACKLOG -> {
                    hide(listOf(card.id))
                    scope.launch {
                        val r = runCatching { core.approveMailBacklog(card.id) }.getOrElse { e ->
                            restore(listOf(card.id))
                            undo.show(InstantTapRules.failedLine(card.yesLabel, e.message), null)
                            return@launch
                        }
                        // Approve must land (2026-10-25): nothing written → the card comes back with the reason.
                        if (r.refused) {
                            restore(listOf(card.id))
                            undo.show(r.line, null)
                            return@launch
                        }
                        undo.show(r.line) { restore(listOf(card.id)); core.unapproveMailBacklog(card.id); Unit }
                    }
                }
                // Clean-ups (2026-10-19): Allow or Not this one on a new phone or Mac asking to join; the server answers,
                // the card leaves on every device as the ask's state syncs. Nothing to undo (revoke from the server).
                DecisionEffect.ALLOW_DEVICE, DecisionEffect.REFUSE_DEVICE -> scope.launch {
                    val line = core.answerDeviceJoin(card.id, effect == DecisionEffect.ALLOW_DEVICE)
                    undo.show(line, null)
                }
                // Review: Ask with Mail up, where the plan lists what goes where.
                DecisionEffect.OPEN_MAIL -> (context as? os.meka.android.MekaApplication)?.let { app ->
                    app.openMail.value = true
                    app.openDestination.value = os.meka.android.shell.ShellDestination.ASK
                }
                // Review opens its own list, slice 1: the card's own sheet (Empty Junk: who, ticks, Approve).
                DecisionEffect.OPEN_REVIEW -> { junkReview.value = card.id }
                // Week board item (6) part 2: Plan now on Sunday's card opens Calendar on the Board with Plan your week up.
                DecisionEffect.OPEN_PLAN_WEEK -> (context as? os.meka.android.MekaApplication)?.let { app ->
                    app.openDestination.value = os.meka.android.shell.ShellDestination.CALENDAR
                    app.openPlanWeek.value = true
                }
                DecisionEffect.SET_ASIDE -> {
                    aside.value = aside.value - card.id + card.id
                    undo.show(NeedsYouStackRules.message(card, move)) { aside.value = aside.value - card.id }
                }
            }
        }, aside, { latestOpenLists() }, onRequest = { card, choice ->
            scope.launch {
                when (choice) {
                    // The card leaves on both devices; Undo takes back what Add made (the card stays answered). A reply
                    // card's Copy reply puts the draft on the clipboard: nothing was sent or added, so no Undo.
                    RequestChoice.ADD -> runCatching { core.acceptRequest(card.id) }.getOrNull()?.let { done ->
                        done.copyText?.let { os.meka.android.work.LiveReplies.copyText(context, it) }
                        val undoIt: (suspend () -> Unit)? = if (done.undoable) suspend { core.undoRequest(done); Unit } else null
                        undo.show(done.line, undoIt)
                    }
                    RequestChoice.CHANGE -> runCatching { core.changeRequest(card.id) }.getOrNull()?.let { done ->
                        undo.show(done.line) { core.undoRequest(done); changed.value = null }
                        done.taskId?.let { changed.value = RequestChange(card.proposal.title, it) }
                    }
                    RequestChoice.DECLINE -> if (runCatching { core.declineRequest(card.id) }.getOrDefault(false)) {
                        undo.show("${card.declineLabel} · ${card.from.removePrefix("From ").substringBefore(" · ")}", null)
                    }
                }
                Unit
            }
        }, changed = changed, onTriage = { card, choice, single ->
            val rules = TriageReplyRules
            scope.launch {
                // The keys first: Send's reply re-posts the notification and Seen may follow a removal.
                val keys = if (single) LiveReplies.keysFor(listOf(card.id)) else emptySet()
                val finish = when (choice) {
                    // Meka's tap is the approval (Level 3): the words on the card go through the notification's own Reply.
                    is TriageChoice.Send -> if (LiveReplies.send(context, card.id, choice.reply)) {
                        runCatching { core.sentTriage(card.id) }
                        undo.show(rules.sentLine(card), null)
                        CardFinish.SENT
                    } else {
                        // The notification went meanwhile: WhatsApp opens with the reply typed when the chat's number is
                        // known (WhatsApp replies, slice 1), else the reply is copied and the chat opened; Meka sends it there.
                        val link = rules.replyLink(card, choice.reply)
                        val typed = link != null && LiveReplies.openLink(context, link)
                        if (!typed) LiveReplies.open(context, card.id, card.app, choice.reply)
                        runCatching { core.seenTriage(card.id) }
                        undo.show(if (typed) TriageReplyRules.SEND_FAILED_TO_APP_LINE else TriageReplyRules.SEND_FAILED_LINE, null)
                        CardFinish.OPENED
                    }
                    // Reply in WhatsApp (slice 1): the chat opens with his words typed; he taps WhatsApp's send.
                    is TriageChoice.ReplyInApp -> {
                        val link = rules.replyLink(card, choice.reply)
                        val typed = link != null && LiveReplies.openLink(context, link)
                        if (!typed) LiveReplies.open(context, card.id, card.app, choice.reply)
                        runCatching { core.seenTriage(card.id) }
                        undo.show(if (typed) rules.replyInAppLine(card) else rules.openChatLine(card, rules.appName(card.app)), null)
                        CardFinish.OPENED
                    }
                    TriageChoice.OpenChat -> {
                        LiveReplies.open(context, card.id, card.app, card.draft, rules.replyLink(card, card.draft) ?: rules.chatLink(card))
                        runCatching { core.seenTriage(card.id) }
                        undo.show(rules.openChatLine(card, rules.appName(card.app)), null)
                        CardFinish.OPENED
                    }
                    TriageChoice.NotNow -> {
                        hide(listOf(card.id))
                        runCatching { core.dismissTriage(card.id) }.fold(
                            { if (it) undo.show(rules.notNowLine(card), null) },
                            { e -> restore(listOf(card.id)); undo.show(InstantTapRules.failedLine("Not now", e.message), null) },
                        )
                        CardFinish.NOT_NOW
                    }
                    TriageChoice.Seen -> {
                        hide(listOf(card.id))
                        runCatching { core.seenTriage(card.id) }.fold(
                            { if (it) undo.show(rules.seenLine(card), null) },
                            { e -> restore(listOf(card.id)); undo.show(InstantTapRules.failedLine("Seen", e.message), null) },
                        )
                        CardFinish.SEEN
                    }
                }
                // A one-message card finished: its notification leaves the shade too (hidden only, after the reply went).
                if (single && ChatShadeRules.clearsAfter(finish)) os.meka.android.work.WorkCaptureService.clear(keys)
                Unit
            }
        }, onTriageChat = { chat, tap ->
            // Taps feel instant (Meka 2026-10-25 01:45: "When I click on Done it takes at least 4 seconds"): the chat's
            // card leaves in this frame; Mark read, the shade and the one batched write follow.
            hide(chat.ids)
            scope.launch {
                val markable = ChatShadeRules.markable(chat, LiveReplies.markable.value)
                val onDone = (context as? MekaApplication)?.captures?.triageSettings?.value?.markReadOnDone == true
                var finish = ChatShadeRules.finish(tap, markable, onDone)
                // The keys first: a fired Mark as read makes WhatsApp take its notification (and LiveReplies forgets it).
                val keys = LiveReplies.keysFor(chat.ids)
                val marked = finish.markRead && LiveReplies.markRead(context, chat.ids) > 0
                // Mark read asked for but WhatsApp refused it: open the chat so Meka marks it there.
                if (tap == ChatFinishTap.MARK_READ && !marked) finish = finish.copy(markRead = false, clear = false, openChat = true)
                if (finish.openChat) chat.cards.last().let { last -> LiveReplies.open(context, last.id, chat.app, null, TriageReplyRules.chatLink(last)) }
                // Hidden from the shade only, after any Mark read (its action goes with the notification).
                if (finish.clear) os.meka.android.work.WorkCaptureService.clear(keys)
                val seen = runCatching { core.seenTriageChat(chat.ids) }.getOrElse { e ->
                    restore(chat.ids)
                    undo.show(InstantTapRules.failedLine("Done", e.message), null)
                    return@launch
                }
                // The group's digest chatter rode in this card (slice 3b): finishing the chat catches the group up too,
                // here and in the Mac's digest.
                chat.groupKey?.takeIf { chat.chatter > 0 }?.let { k ->
                    (context as? MekaApplication)?.captures?.caughtUp(listOf(k))
                    runCatching { core.catchUpGroupDigest(listOf(k)) }
                }
                if (seen > 0 || marked || finish.openChat) undo.show(ChatShadeRules.line(chat, finish, marked), null)
                Unit
            }
        }, onTriageLater = { chat ->
            hide(chat.ids)
            scope.launch {
                val later = runCatching { core.laterTriageChat(chat.title, chat.ids) }.getOrElse { e ->
                    restore(chat.ids)
                    undo.show(InstantTapRules.failedLine(NeedsYouOpenRules.LATER, e.message), null)
                    return@launch
                }
                if (later == null) { restore(chat.ids); return@launch }
                undo.show(later.line) { core.laterTriageBack(later.ids); restore(chat.ids) }
            }
        }, onTriageTask = { chat ->
            hide(chat.ids)
            scope.launch {
                val keys = LiveReplies.keysFor(chat.ids)
                val id = runCatching { core.taskFromTriageChat(chat) }.getOrElse { e ->
                    restore(chat.ids)
                    undo.show(InstantTapRules.failedLine(NeedsYouOpenRules.TASK, e.message), null)
                    return@launch
                }
                // Like Done: its notifications leave the shade, a group's digest chatter is caught up.
                os.meka.android.work.WorkCaptureService.clear(keys)
                chat.groupKey?.takeIf { chat.chatter > 0 }?.let { k ->
                    (context as? MekaApplication)?.captures?.caughtUp(listOf(k))
                    runCatching { core.catchUpGroupDigest(listOf(k)) }
                }
                undo.show(NeedsYouOpenRules.taskLine(NeedsYouOpenRules.taskTitle(chat))) { core.delete(id) }
            }
        }, onChatArrival = { chat, on ->
            val store = (context as? MekaApplication)?.captures
            if (store != null) {
                store.setClearOnArrival(ChatShadeRules.setClearOnArrival(store.triageSettings.value.clearOnArrival, chat, on))
                undo.show(ChatShadeRules.arrivalLine(chat.title, on), null)
            }
        }, onChatReadToEnd = { chat ->
            if (ChatShadeRules.readToEndClears(chat)) os.meka.android.work.WorkCaptureService.clear(LiveReplies.keysFor(chat.ids))
        }, onSendAll = { cards ->
            scope.launch {
                var sent = 0
                cards.forEach { card ->
                    val reply = TriageReplyRules.cleanReply(card.draft) ?: return@forEach
                    if (LiveReplies.send(context, card.id, reply)) {
                        sent++
                        runCatching { core.sentTriage(card.id) }
                    }
                }
                // Any that couldn't go stay on their cards, with Open chat.
                if (sent > 0) undo.show(TriageReplyRules.sentAllLine(sent), null)
                Unit
            }
        }, undoLine = { line, back -> undo.show(line, back) }, onSchoolCover = { card, home ->
            scope.launch {
                // The question leaves both apps; Undo opens it again and takes back the work-from-home days it made.
                runCatching { core.coverSchool(card.id, home) }.getOrNull()
                    ?.let { done -> undo.show(done.line) { core.undoSchoolCover(done) } }
                Unit
            }
        }, openTask = { latestOpenTask(it) }, junkReview = junkReview, onToDay = { card, day ->
            // Week board item (5) part 3: the overdue or due-today task to that day of the Board; Undo puts it back.
            val id = card.taskId
            if (id != null) scope.launch {
                val line = runCatching { core.needsYouToDay(id, day) }.getOrNull() ?: return@launch
                if (line != BoardFeedRules.CANT_MOVE) undo.show(line) { core.undoBoardMove(); Unit } else undo.show(line, null)
            }
        }, decided = decided)
    }
}

/** The Needs you list, so a by-hand test scrolls it in bounded steps (never performScrollToNode with the clock paused). */
const val NEEDS_YOU_LIST_TAG = "needs-you-list"

/** The open Fold's two columns (To decide + Messages | FYI + Mail), and the right one's list, for the screen tests. */
const val NEEDS_YOU_COLUMNS_TAG = "needs-you-columns"
const val NEEDS_YOU_RIGHT_TAG = "needs-you-right"

/**
 * The Needs you list: its title, the after-work card, then the stack (or "Nothing needs you" beside the breathing
 * check ring). The tab shows it with the big title; the command centre with a smaller heading that carries the count.
 */
@Composable
internal fun NeedsYouColumn(
    core: MekaCore, stack: NeedsYouStack, moves: DecisionMoves, modifier: Modifier, openAfterWork: () -> Unit,
    compact: Boolean = false, play: Boolean = true,
    /** The whole page, or one of the open Fold's two columns ([NeedsYouLayoutRules.side]). */
    part: NeedsYouPart = NeedsYouPart.ALL,
    /** The chip and the open chat, held by the screen so both columns share them; this list's own when null. */
    filterState: MutableState<NeedsYouFilter>? = null,
    openChatState: MutableState<String?>? = null,
    /** The left column's header height, so the right column's first heading lines up with To decide's. */
    headerHeight: MutableState<Int>? = null,
    /** The open boxes, held by the screen so the open Fold's two columns share them; this list's own when null. */
    openGroupsState: MutableState<Set<NeedsYouGroup>>? = null,
    /** The left column's title row height (walk-through A27: the right column's Close all sits level with it). */
    headerRowHeight: MutableState<Int>? = null,
    /** Set to whether the list has a gold lead now, for a task open beside it (week 8, A15). */
    leadState: MutableState<Boolean>? = null,
) {
    // Taps feel instant (2026-10-25): what was just decided here is hidden at once, until the views no longer hold it.
    val hidden = moves.hidden
    val cards = NeedsYouStackRules.ordered(NeedsYouStack(InstantTapRules.stack(stack.cards, hidden)), moves.setAside)
    val requests by core.requests.collectAsState()
    // "Handle her requests for me": what was done for him, at the top (Undo · Change · Clear).
    val allDone by core.doneForYou.collectAsState()
    val doneForYou = remember(allDone, hidden) { allDone.filter { it.id !in hidden } }
    val approvals by core.approvals.collectAsState()
    val allTriage by core.triage.collectAsState()
    // WhatsApp Open chat (2026-10-29): a 1:1 chat's number looked up on this phone (Family, always-notify, then a contact
    // of exactly that name), so Open chat lands in the chat with the reply typed. In memory only, never stored or synced.
    val lookupContext = LocalContext.current.applicationContext
    val lookupLists by (lookupContext as MekaApplication).captures.lists.collectAsState()
    val lookupKey = remember(allTriage) { allTriage.filter(TriageReplyRules::needsLookup).map { it.id to TriageReplyRules.who(it) } }
    val found by androidx.compose.runtime.produceState(emptyMap<String, String>(), lookupKey, lookupLists) {
        value = if (lookupKey.isEmpty()) emptyMap() else kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { os.meka.android.work.ChatNumbers.find(lookupContext, allTriage, lookupLists) }.getOrDefault(emptyMap())
        }
    }
    val triage = remember(allTriage, hidden, found) { TriageReplyRules.withNumbers(InstantTapRules.triage(allTriage, hidden), found) }
    LaunchedEffect(allTriage, stack) { moves.settle(allTriage.map { it.id } + stack.cards.map { it.id }) }
    val school by core.schoolView.collectAsState()
    val covers = school.covers
    // Date night's week-before card (slice 2) sits with the school's questions: Meka's own plans to make.
    val dateNight by core.dateNightView.collectAsState()
    val nudge = dateNight.nudge
    // Appointments that have come due (appointment nudges, slice 1) follow date night: Meka's own bookings to make.
    val appointments by core.appointmentsView.collectAsState()
    val due = appointments.nudges
    var bookRefused by remember { mutableStateOf<Pair<String, String>?>(null) }
    val appContext = LocalContext.current.applicationContext
    val asks = covers.size + (if (nudge != null) 1 else 0) + due.size
    val live by LiveReplies.live.collectAsState()
    val markable by LiveReplies.markable.collectAsState()
    val sendAll = remember(triage, live) { TriageReplyRules.sendAll(triage, live) }
    // A person's requests sit inside their chat's card (slice 3); the rest keep their own cards below.
    val grouped = remember(triage, requests) { TriageChatRules.chatsWith(triage, requests) }
    val looseRequests = remember(grouped, requests) { TriageChatRules.looseRequests(grouped, requests) }
    // Meka's edits of MEKA's drafts, by message id, so Send and "Send all" send what each card shows.
    val edits = remember { mutableStateMapOf<String, String>() }
    // Busy groups' chatter, kept on this phone (V1, messages slice 4): open at the top from 12:30 and 18:30, else a line.
    val captures = (LocalContext.current.applicationContext as MekaApplication).captures
    // A group with a chat card here carries its digest chatter in that card (slice 3b): the digest leaves it out.
    // A group with a card in "While you were at work" is shown there, never twice (Meka, 2026-10-15 20:28).
    val heldGroups = core.afterWork.collectAsState().value.groupKeys
    val chatGroups = remember(grouped, heldGroups) { (TriageChatRules.groupKeys(grouped) + heldGroups).distinct() }
    val digestNow = rememberGroupDigest(captures, core, chatGroups)
    val digest = digestNow.view
    val allArchived by core.archivedForYou.collectAsState()
    val unopened by core.mailUnopened.collectAsState()
    // The approved look, slice 2: MAIL NAVILIFE TIDIED TODAY as four tiles and the one unsubscribe question.
    val needsMail by core.needsYouMail.collectAsState()
    val allMailNeeds by core.mailNeeds.collectAsState()
    // Possible scams to check (Meka 2026-11-18 23:34): out of Mail to answer, into the Mail tidied today box.
    val allMailScams by core.mailScams.collectAsState()
    val allMailChases by core.mailChases.collectAsState()
    val allMailFinds by core.mailFinds.collectAsState()
    // Taps feel instant, slice 20: an answer on a mail card takes its row (or the card) away in this frame.
    val mailScope = rememberCoroutineScope()
    val mailDecided = remember { mutableStateOf(emptySet<String>()) }
    val mailTaps = remember(mailDecided, mailScope, moves) { MailTaps(mailDecided, mailScope, moves.undoLine) }
    val mailHidden = mailTaps.hidden
    LaunchedEffect(allMailNeeds, allMailChases, allMailFinds, allArchived, allMailScams) {
        mailTaps.settle(InstantMailRules.present(allMailNeeds, allMailChases, allMailFinds, allArchived) + allMailScams?.every?.map { it.id }.orEmpty())
    }
    val shownMailNeeds = remember(allMailNeeds, mailHidden) { InstantMailRules.needs(allMailNeeds, mailHidden) }
    // School emails first, slice 1b: boxed, the school's emails leave Mail to answer for From the school, first.
    val schoolSplit = remember(shownMailNeeds, compact) {
        if (compact) null to shownMailNeeds else os.meka.core.domain.SchoolNeedsRules.split(shownMailNeeds)
    }
    val schoolNeeds = schoolSplit.first
    val mailNeeds = schoolSplit.second
    val schoolCount = schoolNeeds?.count ?: 0
    val mailScams = remember(allMailScams, mailHidden) { InstantMailRules.needs(allMailScams, mailHidden) }
    val mailChases = remember(allMailChases, mailHidden) { InstantMailRules.chases(allMailChases, mailHidden) }
    val mailFinds = remember(allMailFinds, mailHidden) { InstantMailRules.finds(allMailFinds, mailHidden) }
    val archived = remember(allArchived, mailHidden) { InstantMailRules.archived(allArchived, mailHidden) }
    val discord by core.discord.collectAsState()
    val mailMoment by core.mailMoment.collectAsState()
    val mailMomentSession by core.mailMomentSession.collectAsState()
    val gists by core.groupGists.collectAsState()
    // A busy chat's one-line summary (slice 3c), made on this phone and synced; asked for when the chats change.
    val summaries by core.chatSummaries.collectAsState()
    val chats = remember(grouped, digestNow.chatter, gists, summaries) {
        ChatSummaryRules.withSummaries(TriageChatRules.withDigest(grouped, digestNow.chatter, gists), summaries)
    }
    val summaryApp = LocalContext.current.applicationContext as MekaApplication
    LaunchedEffect(grouped.map { it.key to it.cards.size }) { ChatSummarise.run(summaryApp) }
    val triageSettings by captures.triageSettings.collectAsState()
    val peopleLists by captures.lists.collectAsState()
    // Taps feel instant: a habit's tick shows in the same frame ([HabitTaps]).
    val goals = os.meka.android.goals.shownGoals(core.goalsView)
    val lists by core.listsView.collectAsState()
    // Coming up (Fold review 2026-10-12 17:56, item 3): the next two reminders, worked out by the core from every task.
    val comingUp = core.today.collectAsState().value.comingUp
    val meanwhile = remember(goals, lists, comingUp) { NeedsYouMeanwhileRules.build(goals, lists, comingUp) }
    // Messages still waiting turn "Nothing needs you" into "Nothing to decide · 9 messages to catch up on".
    val afterWork by core.afterWork.collectAsState()
    val haptics = rememberMekaHaptics()
    val scope = rememberCoroutineScope()
    val tickHabit: (HabitItem) -> Unit = { h -> haptics.light(); os.meka.android.goals.HabitTaps.tick(scope, core, h.id, !h.doneToday) }
    val openMail: () -> Unit = {
        summaryApp.openMail.value = true
        summaryApp.openDestination.value = os.meka.android.shell.ShellDestination.ASK
    }
    // The approved Needs you look (2026-11-09): the chosen chip and the one chat open in place, on this screen only.
    val ownFilter = rememberSaveable { mutableStateOf(NeedsYouFilter.ALL) }
    val ownOpenChat = rememberSaveable { mutableStateOf<String?>(null) }
    var filter by (filterState ?: ownFilter)
    var openChat by (openChatState ?: ownOpenChat)
    val messageChats = remember(chats) { NeedsYouLayoutRules.messages(chats) }
    val fyiChats = remember(chats) { NeedsYouLayoutRules.fyi(chats) }
    val replyCount = NeedsYouLayoutRules.replyCount(chats)
    val decideCount = approvals.size + looseRequests.size + asks + cards.size
    val mailCount = mailNeeds?.count ?: 0  // the card headline's figure, never just the rows shown
    val renewalCount = mailFinds?.renewalRows ?: 0  // the Renewals box's own figures: its renewals and the rest (a booking)
    val toAddCount = mailFinds?.otherRows ?: 0
    val scamCount = mailScams?.count ?: 0  // the possible scams waiting in the tidied box (A9, 2026-11-22)
    fun show(section: NeedsYouSection) = NeedsYouLayoutRules.shows(filter, section) && NeedsYouLayoutRules.inPart(part, section)
    val mailAny = mailNeeds != null || schoolNeeds != null || mailChases != null || mailFinds != null || archived != null || unopened != null || needsMail != null || mailMoment != null || mailMomentSession != null || mailScams != null
    // Needs you grouped and folding (APPROVED 2026-11-10 21:51, needs-you-grouped.dc.html), slice 1: on the folded Fold
    // every section is a box that opens and closes; what he left open is kept on this phone. Slice 3: the open Fold's
    // two columns are boxes too (To decide and Messages left; FYI, Group chats and the mail boxes right), sharing one
    // set of open boxes. The command centre keeps its look.
    val boxed = !compact
    val ownOpenGroups = rememberOpenGroups()
    var openGroups by (openGroupsState ?: ownOpenGroups)
    // Slice 2: the "While you were at work" card is To decide's gold foot line, and the big "From your lists" card one
    // row with Go through at the top of To decide (the rest of the stack stays under it).
    val workNow by core.workMode.collectAsState()
    val afterWorkFoot = remember(boxed, afterWork, peopleLists, workNow) {
        if (!boxed || afterWork.isEmpty) null else {
            val summary = afterWork.withLists(peopleLists, os.meka.android.work.CallerLookup.names(appContext))
            NeedsYouGroupRules.afterWorkFoot(summary, if (workNow.atWork) core.heldPreview(summary).label else null)
        }
    }
    val (listsCard, stackCards) = remember(boxed, cards) { if (boxed) NeedsYouGroupRules.splitLists(cards) else null to cards }
    var msgPage by rememberSaveable { mutableIntStateOf(0) }
    var fyiPage by rememberSaveable { mutableIntStateOf(0) }
    var mailPage by rememberSaveable { mutableIntStateOf(0) }
    var schoolPage by rememberSaveable { mutableIntStateOf(0) }
    var scamPage by rememberSaveable { mutableIntStateOf(0) }
    fun sectionOf(g: NeedsYouGroup): NeedsYouSection = when (g) {
        NeedsYouGroup.DECIDE, NeedsYouGroup.SCHOOL -> NeedsYouSection.DECIDE
        NeedsYouGroup.MESSAGES, NeedsYouGroup.CHATS -> NeedsYouSection.MESSAGES
        NeedsYouGroup.FYI -> NeedsYouSection.FYI
        NeedsYouGroup.MAIL, NeedsYouGroup.SCAMS, NeedsYouGroup.RENEWALS, NeedsYouGroup.TIDIED -> NeedsYouSection.MAIL
    }
    /** Whether [g]'s chip shows it (boxed), else the section's as before. */
    fun showG(g: NeedsYouGroup): Boolean =
        if (boxed) NeedsYouGroupRules.shows(filter, g) && NeedsYouGroupRules.inPart(part, g) else show(sectionOf(g))
    /** Whether [g]'s contents draw: shown, and open while boxed. */
    fun inG(g: NeedsYouGroup): Boolean = showG(g) && (!boxed || g in openGroups)
    val chatsCount = (digest?.cards?.size ?: 0) + (discord?.cards?.size ?: 0)
    val mailAnswerAny = mailMoment != null || mailMomentSession != null || mailNeeds != null || mailChases != null
    // Walk-through 2026-12-06 A3: the possible scams are their own box, no longer a reason for Mail tidied today.
    val tidiedAny = needsMail != null || archived != null || unopened != null
    val msgsAny = messageChats.isNotEmpty() || sendAll != null
    // Every group with something in it on the whole page (the header's Open all / Close all reaches both columns);
    // [present] is this column's.
    val presentAll: List<NeedsYouGroup> = buildList {
        if (schoolNeeds != null) add(NeedsYouGroup.SCHOOL)
        if (decideCount > 0 || afterWorkFoot != null) add(NeedsYouGroup.DECIDE)
        if (msgsAny) add(NeedsYouGroup.MESSAGES)
        if (fyiChats.isNotEmpty()) add(NeedsYouGroup.FYI)
        if (digest != null || discord != null) add(NeedsYouGroup.CHATS)
        if (mailAnswerAny) add(NeedsYouGroup.MAIL)
        if (mailScams != null) add(NeedsYouGroup.SCAMS)
        if (mailFinds != null) add(NeedsYouGroup.RENEWALS)
        if (tidiedAny) add(NeedsYouGroup.TIDIED)
    }.filter { !boxed || NeedsYouGroupRules.shows(filter, it) }
    val present: List<NeedsYouGroup> = presentAll.filter { showG(it) }
    val msgPg = NeedsYouGroupRules.page(messageChats.size, msgPage)
    val fyiPg = NeedsYouGroupRules.page(fyiChats.size, fyiPage)
    val mailPg = NeedsYouGroupRules.page(mailNeeds?.every?.size ?: 0, mailPage)
    val schoolPg = NeedsYouGroupRules.page(schoolNeeds?.every?.size ?: 0, schoolPage)
    // Slice 2b: the ten-minute inbox is Mail to answer's lead line with Start while it is due and not under way.
    val mailLead = NeedsYouGroupRules.mailLead(mailMoment != null, mailMomentSession != null)
    // Walk-through 2026-12-06 A15: one gold on the page (both columns of the open Fold are one screen): the first open
    // group's lead, top to bottom; a lead under it is outlined in the strong ink.
    fun openOnPage(g: NeedsYouGroup): Boolean = boxed && NeedsYouGroupRules.shows(filter, g) && g in openGroups
    val pageLead = os.meka.core.domain.NeedsYouPageGold.lead(
        decideLeads = openOnPage(NeedsYouGroup.DECIDE) && decideCount > 0,
        fyiLeads = openOnPage(NeedsYouGroup.FYI) && fyiChats.isNotEmpty(),
        mailLeads = openOnPage(NeedsYouGroup.MAIL) && mailLead != null,
    )
    androidx.compose.runtime.SideEffect { leadState?.value = pageLead != null }
    val toggleGroup: (NeedsYouGroup) -> Unit = { g -> openGroups = NeedsYouGroupRules.toggle(openGroups, g) }
    fun headOf(g: NeedsYouGroup): os.meka.core.domain.NeedsYouGroupHead {
        val open = g in openGroups
        return when (g) {
            NeedsYouGroup.SCHOOL -> NeedsYouGroupRules.head(g, schoolCount, os.meka.core.domain.SchoolNeedsRules.peek(schoolNeeds), open, schoolPg)
            NeedsYouGroup.DECIDE -> NeedsYouGroupRules.head(g, decideCount,
                NeedsYouGroupRules.decidePeekOf(approvals.size, looseRequests.size, asks, cards)
                    .ifEmpty { afterWorkFoot?.removeSuffix(" ›").orEmpty() }, open)
            NeedsYouGroup.MESSAGES -> NeedsYouGroupRules.head(g, messageChats.size,
                NeedsYouGroupRules.names(messageChats.map { it.title }), open, msgPg)
            NeedsYouGroup.FYI -> NeedsYouGroupRules.head(g, fyiChats.size, NeedsYouGroupRules.fyiPeek(fyiChats.map { it.title }), open, fyiPg)
            NeedsYouGroup.CHATS -> NeedsYouGroupRules.head(g, chatsCount,
                listOfNotNull(digest?.line, discord?.headline).filter { it.isNotBlank() }.joinToString(" · "), open)
            NeedsYouGroup.MAIL -> NeedsYouGroupRules.head(g, (mailNeeds?.count ?: 0) + (mailChases?.rows?.size ?: 0),
                NeedsYouGroupRules.mailPeek(mailMoment != null, mailNeeds?.every.orEmpty(), mailChases?.headline),
                open, mailPg.takeIf { mailMomentSession == null })
            NeedsYouGroup.RENEWALS -> NeedsYouGroupRules.named(NeedsYouGroupRules.head(g, mailFinds?.rows?.size ?: 0,
                NeedsYouGroupRules.renewalsPeek(mailFinds?.rows?.map { it.title }.orEmpty()), open), mailFinds)
            NeedsYouGroup.SCAMS -> NeedsYouGroupRules.head(g, mailScams?.count ?: 0,
                os.meka.core.domain.MailScamListRules.boxPeek(mailScams).orEmpty(), open)
            NeedsYouGroup.TIDIED -> NeedsYouGroupRules.head(g,
                os.meka.core.domain.MailScamListRules.tidiedCount(needsMail?.tiles?.firstOrNull()?.number?.toIntOrNull() ?: 0, mailScams),
                needsMail?.tiles?.takeIf { it.isNotEmpty() }?.let(NeedsYouGroupRules::tidiedPeek) ?: archived?.let { "Archived for you" }.orEmpty(), open)
        }
    }
    // Walk-through 2026-11-15 A17: a group is one box, its rows on the head's surface (NeedsYouGroupBox.kt). Plain lines
    // take the head's inset.
    val boxFill = Meka.colors.surface
    // A21 part 5: in Light the box's sides carry the 1 dp track-ink edge (NeedsYouGroupBox.kt); none in Dark.
    val boxEdge = os.meka.android.designsystem.LightInk.cardEdge(Meka.colors, Meka.theme.isDark)
    // Walk-through 2026-11-22 A17 (g2a 7): a card in a box (To decide's overdue task and its ← Tomorrow · Done → row,
    // the ten-minute inbox's strip, the mail cards) ran to the box's own edges, Done and Start on its border and, in
    // Light, across its outline. Everything in a box now sits 8 dp in from its sides, as on the Mac (ShellView's box);
    // the box's surface and its Light edge still run the full width behind it.
    val box = needsYouBoxPieces()
    val inBox = if (boxed) box.inBox else Modifier
    // Meka 2026-11-18 23:34 ("a tall empty gap" under a box's last card): inside a box a card is as tall as its content
    // and its own padding, and the box's foot closes it; the extra gap under each card is for the unboxed list only.
    val cardGap = if (boxed) Modifier else Modifier.padding(bottom = MekaSpace.m)
    val inBoxLine = if (boxed) Modifier.fillMaxWidth().groupBoxFill(boxFill, boxEdge).padding(horizontal = MekaSpace.m) else Modifier
    val inBoxLead = inBox
    // Messages and FYI rows share the box's colour, so each is parted from the one above by the mockup's hairline.
    fun inBoxRow(first: Boolean): Modifier = if (boxed) box.row(first) else Modifier
    /** An open group's rounded foot, under the last thing in its box (To decide's has its own key). */
    fun androidx.compose.foundation.lazy.LazyListScope.boxEnd(g: NeedsYouGroup) {
        if (boxed && g in present && inG(g)) item(key = "${g.id}-box-end") { NeedsYouGroupBoxEnd(Modifier.animateItem()) }
    }
    // The foot fades into the tabs rather than cutting a card in half; the xl bottom padding clears the fade.
    LazyColumn(
        modifier.footFade().testTag(if (part == NeedsYouPart.RIGHT) NEEDS_YOU_RIGHT_TAG else NEEDS_YOU_LIST_TAG),
        contentPadding = PaddingValues(horizontal = MekaSpace.gutter, vertical = MekaSpace.xl),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        if (compact) {
        item(key = "title") {
            if (compact) {
                SectionLabel(CommandCentreRules.needsYouHeading(cards.size + approvals.size + looseRequests.size + chats.size + asks), Modifier.animateItem().appear(rememberAppearance(0, play)))
            } else {
                Text("Needs you", style = MekaType.pageTitle, color = Meka.colors.textPrimary,
                    modifier = Modifier.padding(bottom = MekaSpace.l).appear(rememberAppearance(0, play)))
            }
        }
        // The approvals inbox (V1, slice 1) first: time-limited, and nothing happens until Meka answers.
        approvals.forEachIndexed { i, card ->
            item(key = "approval-${card.id}") {
                ApprovalCardView(card, core, { line -> moves.undoLine(line, null) },
                    Modifier.animateItem().padding(bottom = MekaSpace.m).appear(rememberAppearance(1 + i, play)),
                    noted = NeedsYouDecideRules.lockNoted(i, approvals.size), of = approvals.size)
            }
        }
        item(key = "after-work") {
            AfterWorkCard(core, Modifier.animateItem().padding(bottom = MekaSpace.m).appear(rememberAppearance(1, play)), moves.undoLine) { openAfterWork() }
        }
        digest?.takeIf { it.due }?.let { d ->
            item(key = "group-digest") {
                GroupDigestSection(d, captures, core, moves.undoLine,
                    Modifier.animateItem().padding(bottom = MekaSpace.m).appear(rememberAppearance(2, play)))
            }
        }
        // Inbox autopilot, slice 7: the ten-minute inbox — from the moment, Start goes through the emails one by one.
        if (mailMoment != null || mailMomentSession != null) {
            item(key = "mail-moment") {
                MailMomentSection(mailMoment, mailMomentSession, core, moves.undoLine,
                    Modifier.animateItem().padding(bottom = MekaSpace.m).appear(rememberAppearance(2, play)))
            }
        }
        // Inbox autopilot, slice 6a: the emails that need Meka, newest first, each with Done and Snooze.
        // While the ten-minute inbox runs, it shows them one at a time instead.
        mailNeeds?.takeIf { mailMomentSession == null }?.let { n ->
            item(key = "mail-needs") {
                MailNeedsSection(n, core, moves.undoLine, mailTaps,
                    Modifier.animateItem().padding(bottom = MekaSpace.m).appear(rememberAppearance(2, play)))
            }
        }
        // Possible scams to check (Meka 2026-11-18 23:34): their own card, not under the mail to answer.
        mailScams?.let { sc ->
            item(key = "mail-scams") {
                MailNeedsSection(sc, core, moves.undoLine, mailTaps,
                    Modifier.animateItem().padding(bottom = MekaSpace.m).appear(rememberAppearance(2, play)), drafts = false)
            }
        }
        // Inbox autopilot, slice 6b-3: Waiting for items from email whose chase is due, a chase drafted for each.
        mailChases?.let { c ->
            item(key = "mail-chases") {
                MailChaseSection(c, core, moves.undoLine, mailTaps,
                    Modifier.animateItem().padding(bottom = MekaSpace.m).appear(rememberAppearance(2, play)))
            }
        }
        // Promises, receipts and renewals, slice 1: renewals read from his mail, each added to Renewals only on his tap.
        mailFinds?.let { f ->
            item(key = "mail-finds") {
                MailFindSection(f, core, moves.undoLine, mailTaps,
                    Modifier.animateItem().padding(bottom = MekaSpace.m).appear(rememberAppearance(2, play)))
            }
        }
        // Discord channel watch, slice 1: one card per channel he follows, its posts since he last looked, Done.
        discord?.let { d ->
            item(key = "discord") {
                DiscordSection(d, core, moves.undoLine,
                    Modifier.animateItem().padding(bottom = MekaSpace.m).appear(rememberAppearance(2, play)))
            }
        }
        // Inbox autopilot, slice 4: what Autopilot archived, with the digests (12:30, 18:30) until Got it.
        archived?.let { a ->
            item(key = "archived-for-you") {
                ArchivedForYouSection(a, core, moves.undoLine, mailTaps,
                    Modifier.animateItem().padding(bottom = MekaSpace.m).appear(rememberAppearance(2, play)),
                    openAll = { moves.archivedAll.value = true })
            }
        }
        // Inbox autopilot, slice 5c: the weekly "Not opened in 30 days", from Saturday 09:00 until answered.
        unopened?.let { u ->
            item(key = "mail-unopened") {
                UnopenedOfferSection(u, core, moves.undoLine,
                    Modifier.animateItem().padding(bottom = MekaSpace.m).appear(rememberAppearance(2, play)))
            }
        }
        // Messages that need a reply (with MEKA's draft), then FYIs (V1, messages slice 3), above the requests: "Send all"
        // first when two or more short replies can go; each card staggers in after the after-work card and folds away
        // with the list's item motion once answered.
        sendAll?.let { all ->
            item(key = "triage-send-all") {
                TriageSendAllRow(all, {
                    val chosen = triage.filter { it.id in all.ids }.sortedBy { it.atMs }
                    moves.onSendAll(chosen.map { c -> edits[c.id]?.let { e -> c.copy(draft = e) } ?: c })
                },
                    Modifier.animateItem().appear(rememberAppearance(2, play)))
            }
        }
        // One card per conversation (messages boxed per chat, slice 1): a chat with one message shows its card as
        // before; two or more show the chat's card, with every message's own card under Show all.
        chats.forEachIndexed { i, chat ->
            item(key = "triage-chat-${chat.key}") {
                val cardFor: @Composable (TriageCard, Modifier) -> Unit = { card, m ->
                    TriageCardView(card, card.id in live, edits[card.id] ?: card.draft.orEmpty(), { edits[card.id] = it }, { moves.onTriage(card, it, false) }, m)
                }
                val m = Modifier.animateItem().padding(bottom = MekaSpace.m).appear(rememberAppearance(2 + i, play))
                val chatMarkable = ChatShadeRules.markable(chat, markable)
                if (chat.single) {
                    // One message (slice 2b): its own Mark read while the notification offers it; Send and Seen clear it.
                    val card = chat.cards.single()
                    TriageCardView(card, card.id in live, edits[card.id] ?: card.draft.orEmpty(), { edits[card.id] = it },
                        { moves.onTriage(card, it, true) }, m,
                        markLabel = ChatShadeRules.singleMarkButton(chat.app, chatMarkable),
                        onMark = { moves.onTriageChat(chat, ChatFinishTap.MARK_READ) })
                } else {
                    val arrival = if (ChatShadeRules.canClearOnArrival(chat, peopleLists)) chat.key in triageSettings.clearOnArrival else null
                    TriageChatView(chat, chatMarkable, { tap -> moves.onTriageChat(chat, tap) }, cardFor, m,
                        requestFor = { card, rm -> RequestCardView(card, { moves.onRequest(card, it) }, rm) },
                        chatter = chat.groupKey?.takeIf { chat.chatter > 0 }?.let { k -> { digestNow.thread(k) } },
                        arrival = arrival, onArrival = { on -> moves.onChatArrival(chat, on) },
                        onReadToEnd = { moves.onChatReadToEnd(chat) })
                }
            }
        }
        // School days off on office days, a week ahead (school rhythm, slice 1): soonest first, above the requests.
        covers.forEachIndexed { i, card ->
            item(key = "school-cover-${card.id}") {
                SchoolCoverCardView(card, { home -> moves.onSchoolCover(card, home) },
                    Modifier.animateItem().padding(bottom = MekaSpace.m).appear(rememberAppearance(2 + triage.size + i, play)))
            }
        }
        nudge?.let { card ->
            item(key = "date-night-${card.day}") {
                DateNightCardView(card, onBooked = {
                    scope.launch {
                        runCatching { core.bookDateNight(card.day, true) }.getOrNull()
                            ?.let { line -> moves.undoLine(line) { core.bookDateNight(card.day, false) } }
                    }
                }, onSkip = {
                    scope.launch {
                        runCatching { core.skipDateNight(card.day, true) }.getOrNull()
                            ?.let { line -> moves.undoLine(line) { core.skipDateNight(card.day, false) } }
                    }
                }, Modifier.animateItem().padding(bottom = MekaSpace.m).appear(rememberAppearance(2 + triage.size + covers.size, play)))
            }
        }
        due.forEachIndexed { i, card ->
            item(key = "appointment-${card.id}") {
                AppointmentCardView(card, remember(card.title) { core.appointmentBookSheet(card.title) }, bookRefused?.takeIf { it.first == card.id }?.second, onBooked = { typed ->
                    bookRefused = null // a second refusal of the same words opens the sheet again
                    scope.launch {
                        val r = runCatching { core.bookAppointment(card.id, typed) }.getOrNull() ?: return@launch
                        if (r.refused) bookRefused = card.id to r.line
                        else { bookRefused = null; moves.undoLine(r.line) { core.undoAppointment(r) } }
                    }
                }, onWent = {
                    scope.launch {
                        runCatching { core.appointmentWent(card.id) }.getOrNull()
                            ?.let { r -> moves.undoLine(r.line) { core.undoAppointment(r) } }
                    }
                }, onNotYet = {
                    scope.launch {
                        runCatching { core.appointmentNotYet(card.id) }.getOrNull()
                            ?.let { r -> moves.undoLine(r.line) { core.undoAppointment(r) } }
                    }
                }, onCall = {
                    scope.launch {
                        runCatching { core.appointmentCallToBook(card.id) }.getOrNull()
                            ?.let { c -> moves.undoLine(c.line) { core.undoAppointmentCall(c) } }
                    }
                }, onEmail = {
                    scope.launch {
                        // Slice 2b: the email goes on the clipboard; nothing was sent or changed, so no Undo.
                        runCatching { core.appointmentBookingEmail(card.id) }.getOrNull()?.let { text ->
                            os.meka.android.work.LiveReplies.copyText(appContext, text)
                            moves.undoLine(os.meka.core.domain.AppointmentRules.EMAIL_COPIED, null)
                        }
                    }
                }, modifier = Modifier.animateItem().padding(bottom = MekaSpace.m)
                    .appear(rememberAppearance(2 + triage.size + covers.size + (if (nudge != null) 1 else 0) + i, play)))
            }
        }
        // Requests from people Meka watches, oldest first, above the stack (V1, requests slice 4): each staggers in
        // after the after-work card and folds away with the list's item motion once answered.
        looseRequests.forEachIndexed { i, card ->
            item(key = "request-${card.id}") {
                RequestCardView(card, { moves.onRequest(card, it) },
                    Modifier.animateItem().padding(bottom = MekaSpace.m).appear(rememberAppearance(2 + triage.size + asks + i, play)))
            }
        }
        // Between digests, groups with news are one quiet line under the cards that Meka can open on demand.
        digest?.takeIf { !it.due }?.let { d ->
            item(key = "group-digest") {
                GroupDigestSection(d, captures, core, moves.undoLine,
                    Modifier.animateItem().padding(bottom = MekaSpace.m).appear(rememberAppearance(2 + triage.size + asks + requests.size, play)))
            }
        }
        if (cards.isEmpty() && approvals.isEmpty() && requests.isEmpty() && triage.isEmpty() && asks == 0) {
            item(key = "clear") {
                // The breathing check ring beside a light line (catalogue "Empty states"; Fold review 2026-10-08,
                // item 7), on the full page and in the open Fold's column alike (Fold review 2026-10-09 00:10, item 6);
                // the caption saying what lands here only on the full page.
                Row(Modifier.animateItem().appear(rememberAppearance(1, play)).semantics(mergeDescendants = true) { },
                    verticalAlignment = Alignment.CenterVertically) {
                    BreathingRing(Modifier.padding(end = MekaSpace.m), size = if (compact) 22.dp else 28.dp, check = true)
                    Column {
                        Text(NeedsYouStackRules.emptyLineBeside(afterWork.toCatchUp, NeedsYouStackRules.waitingElsewhere(mailCount, renewalCount + toAddCount, scamCount)), style = if (compact) MekaType.itemMeta else MekaType.body, color = Meka.colors.textPrimary)
                        if (!compact) Text(needsShown(NeedsYouStackRules.captionBeside(mailCount, renewalCount, scamCount, toAddCount)), style = MekaType.itemMeta, color = Meka.colors.textSecondary)
                    }
                }
            }
            // Approve must land: what Navilife is doing with his mail since his Approve, counting up.
            workingItems(stack.working, play, index = 2, open = openMail)
            // Then what's coming for Meka instead of a blank page: today's habits (ticked inline), Waiting on and the
            // next renewals (NeedsYouMeanwhile; Fold reviews 2026-10-09, 00:10 item 6 and 07:26 item 10).
            meanwhileItems(meanwhile, play, firstIndex = 2, tick = tickHabit, open = moves.openLists, openTask = moves.openTask)
        } else if (cards.isNotEmpty()) {
            item(key = "stack") {
                DecisionStackView(cards, moves.onMove, Modifier.animateItem().appear(rememberAppearance(1, play)),
                    toDays = { core.needsYouFeedDays() }, onToDay = moves.onToDay)
            }
            workingItems(stack.working, play, index = 2, open = openMail)
            // Under the stack, the next reminders (the gate's Needs you re-shot: the page below the stack was blank).
            meanwhileItems(NeedsYouMeanwhileRules.underStack(meanwhile), play, firstIndex = 2, tick = tickHabit, open = moves.openLists, openTask = moves.openTask)
        }
        } else {
        if (part == NeedsYouPart.RIGHT) {
            // The right column starts level with To decide: the left column's header height, empty.
            item(key = "title-space") {
                // Walk-through A27 (2026-11-14): on the open Fold, Open all / Close all reaches both columns, so it sits
                // at the page's right edge, level with "Needs you", not at the end of the left column mid-screen.
                val d = LocalDensity.current
                Box(Modifier.fillMaxWidth().height(with(d) { (headerHeight?.value ?: 0).toDp() })) {
                    if (boxed && presentAll.isNotEmpty()) {
                        Box(Modifier.align(Alignment.TopEnd).height(with(d) { (headerRowHeight?.value ?: 0).toDp() })
                            .appear(rememberAppearance(0, play)), contentAlignment = Alignment.CenterEnd) {
                            NeedsYouHeaderAction(NeedsYouGroupRules.allLabel(openGroups, presentAll),
                                onClick = { openGroups = NeedsYouGroupRules.all(openGroups, presentAll) })
                        }
                    }
                }
            }
            if (NeedsYouLayoutRules.rightEmptyShows(
                    if (boxed) present.isEmpty() else (!show(NeedsYouSection.FYI) || fyiChats.isEmpty()) && (!show(NeedsYouSection.MAIL) || !mailAny),
                    pageEmpty = if (boxed) presentAll.isEmpty() else false)) {
                // Walk-through A15 (2026-11-22): not on an empty page, where "All clear" and "Nothing needs you" say it.
                item(key = "right-empty") {
                    // Walk-through 2026-11-15 A17: level with the left column's first line (its header already ends
                    // with its own gap), not a gap lower, so it no longer floats out of line mid-screen.
                    // Week 8, A13: a card beside the left column's, not a loose line on the page.
                    NeedsYouRightEmptyCard(Modifier.animateItem().appear(rememberAppearance(1, play)))
                }
            }
        } else {
        item(key = "title") {
            if (compact) {
                SectionLabel(CommandCentreRules.needsYouHeading(cards.size + approvals.size + looseRequests.size + chats.size + asks), Modifier.animateItem().appear(rememberAppearance(0, play)))
            } else {
                Column(Modifier.onSizeChanged { headerHeight?.value = it.height }.padding(bottom = MekaSpace.m).appear(rememberAppearance(0, play))) {
                    if (boxed) {
                        // On the open Fold the right column carries Open all / Close all at the page's edge (A27).
                        NeedsYouHeader(NeedsYouGroupRules.subtitle(decideCount, replyCount, fyiChats.size, mailCount, renewalCount, schoolCount, scamCount, toAddCount),
                            presentAll.isNotEmpty() && part != NeedsYouPart.LEFT,
                            onClear = { openGroups = NeedsYouGroupRules.all(openGroups, presentAll) },
                            actionLabel = NeedsYouGroupRules.allLabel(openGroups, presentAll),
                            modifier = Modifier.onSizeChanged { headerRowHeight?.value = it.height })
                    } else {
                        NeedsYouHeader(NeedsYouLayoutRules.subtitle(decideCount, replyCount, fyiChats.size), fyiChats.isNotEmpty(), onClear = {
                            fyiChats.forEach { moves.onTriageChat(it, ChatFinishTap.DONE) }
                        })
                    }
                    NeedsYouChips(NeedsYouLayoutRules.chips(os.meka.core.domain.SchoolNeedsRules.decideChip(decideCount, schoolCount), replyCount, fyiChats.size,
                        os.meka.core.domain.MailScamListRules.mailChip(mailCount, scamCount)), filter, {
                        filter = it
                        if (boxed) openGroups = NeedsYouGroupRules.pick(openGroups, it)
                    }, Modifier.padding(top = MekaSpace.m))
                }
            }
        }
        }
        // School emails first, slice 1b: From the school, above everything else, its emails as Mail to answer's rows.
        groupHead(boxed && NeedsYouGroup.SCHOOL in present, NeedsYouGroup.SCHOOL, ::headOf, toggleGroup, play)
        if (boxed && inG(NeedsYouGroup.SCHOOL)) schoolNeeds?.let { n ->
            item(key = "school-needs") {
                MailNeedsSection(n, core, moves.undoLine, mailTaps,
                    Modifier.animateItem().then(inBox).testTag(NEEDS_YOU_SCHOOL_TAG).appear(rememberAppearance(1, play)),
                    boxed = true, page = schoolPg.page, onPage = { schoolPage = it })
            }
        }
        boxEnd(NeedsYouGroup.SCHOOL)
        if (part != NeedsYouPart.RIGHT) doneForYouItems(doneForYou, core, moves, scope, play)
        if (show(NeedsYouSection.DECIDE) && decideCount > 0 && !boxed) {
            item(key = "decide-head") {
                NeedsYouHead(NeedsYouLayoutRules.head(NeedsYouLayoutRules.DECIDE_HEAD, decideCount), Modifier.animateItem())
            }
        }
        groupHead(boxed && NeedsYouGroup.DECIDE in present, NeedsYouGroup.DECIDE, ::headOf, toggleGroup, play)
        // Walk-through 2026-12-01 A16: To decide has one gold button. Its answers are counted in the box's order (approvals,
        // school days off, date night, appointments, requests, the stack's top card); only the first is gold, and Go through
        // is gold only while there is nothing to answer.
        val stackShown = cards.isNotEmpty() && stackCards.isNotEmpty()
        val coversAt = approvals.size
        val nudgeAt = coversAt + covers.size
        val dueAt = nudgeAt + (if (nudge != null) 1 else 0)
        val requestsAt = dueAt + due.size
        val stackAt = requestsAt + looseRequests.size
        val decisions = stackAt + (if (stackShown) 1 else 0)
        if (inG(NeedsYouGroup.DECIDE)) {
        // Slice 2: From your lists is one row at the top of To decide; Go through opens Lists as the card's did.
        listsCard?.let { lc ->
            item(key = "lists-lead") {
                NeedsYouGroupLead(NeedsYouGroupRules.listsLead(lc.why), lc.yesLabel, { moves.onMove(lc, DecisionMove.YES) },
                    Modifier.animateItem().then(inBoxLead).testTag(NEEDS_YOU_LISTS_LEAD_TAG).padding(bottom = MekaSpace.xs),
                    gold = NeedsYouGroupRules.listsLeadGold(decisions), markGold = true)
            }
        }
        // The approvals inbox (V1, slice 1) first: time-limited, and nothing happens until Meka answers.
        approvals.forEachIndexed { i, card ->
            item(key = "approval-${card.id}") {
                CompositionLocalProvider(LocalDecideGold provides NeedsYouGroupRules.decisionGold(i)) {
                    ApprovalCardView(card, core, { line -> moves.undoLine(line, null) },
                        Modifier.animateItem().then(inBox).then(cardGap).appear(rememberAppearance(1 + i, play)),
                        noted = NeedsYouDecideRules.lockNoted(i, approvals.size), of = approvals.size)
                }
            }
        }
        }
        if (inG(NeedsYouGroup.DECIDE)) {
        // School days off on office days, a week ahead (school rhythm, slice 1): soonest first, above the requests.
        // The approved look (slice 4): school, date night and appointments are compact cards like the requests.
        covers.forEachIndexed { i, card ->
            item(key = "school-cover-${card.id}") {
                CompositionLocalProvider(LocalDecideGold provides NeedsYouGroupRules.decisionGold(coversAt + i)) {
                SchoolCoverDecideView(card, { home -> moves.onSchoolCover(card, home) },
                    Modifier.animateItem().then(inBox).padding(bottom = MekaSpace.xs).appear(rememberAppearance(2 + triage.size + i, play)))
                }
            }
        }
        nudge?.let { card ->
            item(key = "date-night-${card.day}") {
                CompositionLocalProvider(LocalDecideGold provides NeedsYouGroupRules.decisionGold(nudgeAt)) {
                DateNightDecideView(card, onBooked = {
                    scope.launch {
                        runCatching { core.bookDateNight(card.day, true) }.getOrNull()
                            ?.let { line -> moves.undoLine(line) { core.bookDateNight(card.day, false) } }
                    }
                }, onSkip = {
                    scope.launch {
                        runCatching { core.skipDateNight(card.day, true) }.getOrNull()
                            ?.let { line -> moves.undoLine(line) { core.skipDateNight(card.day, false) } }
                    }
                }, Modifier.animateItem().then(inBox).padding(bottom = MekaSpace.xs).appear(rememberAppearance(2 + triage.size + covers.size, play)))
                }
            }
        }
        due.forEachIndexed { i, card ->
            item(key = "appointment-${card.id}") {
                CompositionLocalProvider(LocalDecideGold provides NeedsYouGroupRules.decisionGold(dueAt + i)) {
                AppointmentDecideView(card, remember(card.title) { core.appointmentBookSheet(card.title) }, bookRefused?.takeIf { it.first == card.id }?.second, onBooked = { typed ->
                    bookRefused = null // a second refusal of the same words opens the sheet again
                    scope.launch {
                        val r = runCatching { core.bookAppointment(card.id, typed) }.getOrNull() ?: return@launch
                        if (r.refused) bookRefused = card.id to r.line
                        else { bookRefused = null; moves.undoLine(r.line) { core.undoAppointment(r) } }
                    }
                }, onWent = {
                    scope.launch {
                        runCatching { core.appointmentWent(card.id) }.getOrNull()
                            ?.let { r -> moves.undoLine(r.line) { core.undoAppointment(r) } }
                    }
                }, onNotYet = {
                    scope.launch {
                        runCatching { core.appointmentNotYet(card.id) }.getOrNull()
                            ?.let { r -> moves.undoLine(r.line) { core.undoAppointment(r) } }
                    }
                }, onCall = {
                    scope.launch {
                        runCatching { core.appointmentCallToBook(card.id) }.getOrNull()
                            ?.let { c -> moves.undoLine(c.line) { core.undoAppointmentCall(c) } }
                    }
                }, onEmail = {
                    scope.launch {
                        // Slice 2b: the email goes on the clipboard; nothing was sent or changed, so no Undo.
                        runCatching { core.appointmentBookingEmail(card.id) }.getOrNull()?.let { text ->
                            os.meka.android.work.LiveReplies.copyText(appContext, text)
                            moves.undoLine(os.meka.core.domain.AppointmentRules.EMAIL_COPIED, null)
                        }
                    }
                }, modifier = Modifier.animateItem().then(inBox).padding(bottom = MekaSpace.xs)
                    .appear(rememberAppearance(2 + triage.size + covers.size + (if (nudge != null) 1 else 0) + i, play)))
                }
            }
        }
        // Requests from people Meka watches, oldest first, above the stack (V1, requests slice 4): each staggers in
        // after the after-work card and folds away with the list's item motion once answered.
        // The approved look: a request is one compact card (icon, what, from whom, Add · Change · No); a drafted reply
        // keeps its full card so the draft shows whole.
        looseRequests.forEachIndexed { i, card ->
            item(key = "request-${card.id}") {
                val m = Modifier.animateItem().then(inBox).padding(bottom = MekaSpace.xs).appear(rememberAppearance(2 + triage.size + asks + i, play))
                CompositionLocalProvider(LocalDecideGold provides NeedsYouGroupRules.decisionGold(requestsAt + i)) {
                    if (NeedsYouDecideRules.compact(card)) {
                        NeedsYouDecideCardView(remember(card) { NeedsYouDecideRules.card(card) }, { moves.onRequest(card, it) }, m)
                    } else {
                        RequestCardView(card, { moves.onRequest(card, it) }, m)
                    }
                }
            }
        }
        }
        if (inG(NeedsYouGroup.DECIDE)) {
        if (cards.isNotEmpty()) {
            if (stackCards.isNotEmpty()) item(key = "stack") {
                CompositionLocalProvider(LocalDecideGold provides NeedsYouGroupRules.decisionGold(stackAt)) {
                    // Week 10 A10 (g01 5): alone in To decide, the stack's "To a day…" ends the box with no band under it.
                    val comingUnder = if (NeedsYouGroupRules.DECIDE_HOLDS_COMING_UP) NeedsYouMeanwhileRules.underStack(meanwhile).comingUp.size else 0
                    DecisionStackView(stackCards, moves.onMove, Modifier.animateItem().then(inBox).appear(rememberAppearance(1, play)),
                        toDays = { core.needsYouFeedDays() }, onToDay = moves.onToDay,
                        endsBox = { shown -> boxed && NeedsYouGroupRules.stackEndsBox(shown, stack.working.size, comingUnder, afterWorkFoot != null) })
                }
            }
            workingItems(stack.working, play, index = 2, open = openMail, wrap = inBoxLine)
            // Walk-through 2026-12-13 A10 (g1a 7): To decide holds decisions only; Coming up's reminder stays out of its box.
            if (NeedsYouGroupRules.DECIDE_HOLDS_COMING_UP) {
                meanwhileItems(NeedsYouMeanwhileRules.underStack(meanwhile), play, firstIndex = 2, tick = tickHabit, open = moves.openLists,
                    openTask = moves.openTask, wrap = inBoxLine)
            }
        }
        afterWorkFoot?.let { foot ->
            item(key = "after-work-foot") { NeedsYouGroupFoot(foot, openAfterWork, Modifier.animateItem().then(inBoxLead)) }
        }
        // The box's rounded foot, under the last thing in it.
        if (boxed && NeedsYouGroup.DECIDE in present) item(key = "decide-box-end") { NeedsYouGroupBoxEnd(Modifier.animateItem()) }
        }
        groupHead(boxed && NeedsYouGroup.MESSAGES in present, NeedsYouGroup.MESSAGES, ::headOf, toggleGroup, play)
        // Unboxed (the open Fold), While you were at work still sits in Messages; boxed it is To decide's foot line.
        if (!boxed && showG(NeedsYouGroup.MESSAGES)) {
        item(key = "after-work") {
            AfterWorkCard(core, Modifier.animateItem().padding(bottom = MekaSpace.m).appear(rememberAppearance(1, play)), moves.undoLine) { openAfterWork() }
        }
        }
        if (show(NeedsYouSection.MESSAGES) && !boxed) {
        digest?.takeIf { it.due }?.let { d ->
            item(key = "group-digest") {
                GroupDigestSection(d, captures, core, moves.undoLine,
                    Modifier.animateItem().padding(bottom = MekaSpace.m).appear(rememberAppearance(2, play)))
            }
        }
        }
        if (inG(NeedsYouGroup.MESSAGES)) {
        // Messages that need a reply (with MEKA's draft), then FYIs (V1, messages slice 3), above the requests: "Send all"
        // first when two or more short replies can go; each card staggers in after the after-work card and folds away
        // with the list's item motion once answered.
        sendAll?.let { all ->
            item(key = "triage-send-all") {
                TriageSendAllRow(all, {
                    val chosen = triage.filter { it.id in all.ids }.sortedBy { it.atMs }
                    moves.onSendAll(chosen.map { c -> edits[c.id]?.let { e -> c.copy(draft = e) } ?: c })
                },
                    Modifier.animateItem().then(inBoxLead).appear(rememberAppearance(2, play)))
            }
        }
        }
        // MESSAGES (the approved look): one row per person or group; a tap opens the chat's own card under it.
        if (show(NeedsYouSection.MESSAGES) && messageChats.isNotEmpty() && !boxed) {
            item(key = "messages-head") {
                NeedsYouHead(NeedsYouLayoutRules.head(NeedsYouLayoutRules.MESSAGES_HEAD, messageChats.size), Modifier.animateItem())
            }
        }
        if (inG(NeedsYouGroup.MESSAGES)) (if (boxed) msgPg.of(messageChats) else messageChats).forEachIndexed { i, chat ->
            item(key = "triage-chat-${chat.key}") {
                NeedsYouMessageRowView(NeedsYouLayoutRules.row(chat), openChat == chat.key, { openChat = if (openChat == chat.key) null else chat.key },
                    Modifier.animateItem().then(inBoxRow(i == 0 && sendAll == null)).appear(rememberAppearance(2 + i, play)),
                    onSwipeDone = { moves.onTriageChat(chat, ChatFinishTap.DONE) }, inBox = boxed) {
                    val m = Modifier
                val fullCard: @Composable () -> Unit = {
                val cardFor: @Composable (TriageCard, Modifier) -> Unit = { card, m ->
                    TriageCardView(card, card.id in live, edits[card.id] ?: card.draft.orEmpty(), { edits[card.id] = it }, { moves.onTriage(card, it, false) }, m)
                }
                val chatMarkable = ChatShadeRules.markable(chat, markable)
                if (chat.single) {
                    // One message (slice 2b): its own Mark read while the notification offers it; Send and Seen clear it.
                    val card = chat.cards.single()
                    TriageCardView(card, card.id in live, edits[card.id] ?: card.draft.orEmpty(), { edits[card.id] = it },
                        { moves.onTriage(card, it, true) }, m,
                        markLabel = ChatShadeRules.singleMarkButton(chat.app, chatMarkable),
                        onMark = { moves.onTriageChat(chat, ChatFinishTap.MARK_READ) })
                } else {
                    val arrival = if (ChatShadeRules.canClearOnArrival(chat, peopleLists)) chat.key in triageSettings.clearOnArrival else null
                    TriageChatView(chat, chatMarkable, { tap -> moves.onTriageChat(chat, tap) }, cardFor, m,
                        requestFor = { card, rm -> RequestCardView(card, { moves.onRequest(card, it) }, rm) },
                        chatter = chat.groupKey?.takeIf { chat.chatter > 0 }?.let { k -> { digestNow.thread(k) } },
                        arrival = arrival, onArrival = { on -> moves.onChatArrival(chat, on) },
                        onReadToEnd = { moves.onChatReadToEnd(chat) })
                }
                }
                // The approved look: the chat's messages as lines with Reply · Done · Later · Task; Reply shows the
                // chat's own card (its draft and Send, his tap). A chat carrying requests keeps its full card.
                if (NeedsYouOpenRules.plain(chat)) {
                    NeedsYouOpenView(
                        NeedsYouOpenRules.lines(chat), NeedsYouOpenRules.spoken(chat),
                        onDone = { moves.onTriageChat(chat, ChatFinishTap.DONE) },
                        onLater = { moves.onTriageLater(chat) },
                        onTask = { moves.onTriageTask(chat) },
                    ) { fullCard() }
                } else fullCard()
                }
            }
        }
        if (inG(NeedsYouGroup.MESSAGES) && boxed && msgPg.pages > 1) {
            item(key = "messages-pager") { NeedsYouPager(msgPg, { msgPage = it }, Modifier.animateItem().then(inBoxLead)) }
        }
        if (inG(NeedsYouGroup.MESSAGES) && messageChats.isNotEmpty()) {
            item(key = "messages-hint") {
                // Walk-through 2026-11-22, A22 (g2-needs-01 13): the hint breaks at its dot, never "… swipe right for / Done".
                // Week 9 A11 (g02 7): outside MESSAGES' group box (the folded Fold) the hint is one raised card, not a loose line.
                NeedsYouMessagesHint(boxed, Modifier.animateItem().then(inBoxLine))
            }
        }
        boxEnd(NeedsYouGroup.MESSAGES)
        // FYI · no reply needed: thin rows, each ✓ is the chat's Done (Undo on the bar).
        groupHead(boxed && NeedsYouGroup.FYI in present, NeedsYouGroup.FYI, ::headOf, toggleGroup, play)
        if (boxed && inG(NeedsYouGroup.FYI) && fyiChats.isNotEmpty()) {
            // Clear all leads the group (it was Clear FYI at the top); five a page, ‹ › for the next.
            item(key = "fyi-lead") {
                NeedsYouGroupLead(NeedsYouGroupRules.FYI_LEAD, NeedsYouGroupRules.CLEAR_ALL, {
                    fyiChats.forEach { moves.onTriageChat(it, ChatFinishTap.DONE) }
                }, Modifier.animateItem().then(inBoxLead).testTag(NEEDS_YOU_FYI_LEAD_TAG).padding(bottom = MekaSpace.xs),
                    gold = os.meka.core.domain.NeedsYouPageGold.isGold(pageLead, os.meka.core.domain.NeedsYouPageLead.FYI), markGold = true)
            }
            fyiPg.of(fyiChats).forEachIndexed { i, chat ->
                item(key = "fyi-${chat.key}") {
                    NeedsYouFyiRowView(NeedsYouLayoutRules.fyiRow(chat), { moves.onTriageChat(chat, ChatFinishTap.DONE) },
                        Modifier.animateItem().then(inBoxRow(i == 0)))
                }
            }
            if (fyiPg.pages > 1) item(key = "fyi-pager") { NeedsYouPager(fyiPg, { fyiPage = it }, Modifier.animateItem().then(inBoxLead)) }
        }
        boxEnd(NeedsYouGroup.FYI)
        if (show(NeedsYouSection.FYI) && fyiChats.isNotEmpty() && !boxed) {
            item(key = "fyi-head") {
                NeedsYouHead(NeedsYouLayoutRules.head(NeedsYouLayoutRules.FYI_HEAD, fyiChats.size), Modifier.animateItem())
            }
            fyiChats.forEach { chat ->
                item(key = "fyi-${chat.key}") {
                    NeedsYouFyiRowView(NeedsYouLayoutRules.fyiRow(chat), { moves.onTriageChat(chat, ChatFinishTap.DONE) }, Modifier.animateItem(), card = true)
                }
            }
        }
        groupHead(boxed && NeedsYouGroup.CHATS in present, NeedsYouGroup.CHATS, ::headOf, toggleGroup, play)
        if (inG(NeedsYouGroup.CHATS)) {
        // Between digests, groups with news are one quiet line under the cards that Meka can open on demand; boxed, the
        // digest (due or not) is the Group chats box.
        digest?.takeIf { boxed || !it.due }?.let { d ->
            item(key = "group-digest") {
                GroupDigestSection(d, captures, core, moves.undoLine,
                    Modifier.animateItem().then(inBox).then(cardGap).appear(rememberAppearance(2 + triage.size + asks + requests.size, play)))
            }
        }
        }
        if (inG(NeedsYouGroup.CHATS)) {
        // Discord channel watch, slice 1: one card per channel he follows, its posts since he last looked, Done.
        discord?.let { d ->
            item(key = "discord") {
                DiscordSection(d, core, moves.undoLine,
                    Modifier.animateItem().then(inBox).then(cardGap).appear(rememberAppearance(2, play)))
            }
        }
        }
        boxEnd(NeedsYouGroup.CHATS)
        if (show(NeedsYouSection.MAIL) && mailAny && !boxed) {
            item(key = "mail-head") { NeedsYouHead(NeedsYouLayoutRules.MAIL_HEAD, Modifier.animateItem()) }
        }
        groupHead(boxed && NeedsYouGroup.MAIL in present, NeedsYouGroup.MAIL, ::headOf, toggleGroup, play)
        if (inG(NeedsYouGroup.MAIL)) {
        // Slice 2b: boxed, the due ten-minute inbox is the box's lead line: Start (gold) and Not today (Undo on the bar).
        if (boxed && mailLead != null) {
            item(key = "mail-lead") {
                NeedsYouGroupLead(mailLead, NeedsYouGroupRules.MAIL_START, {
                    mailScope.launch { runCatching { core.startMailMoment() } }
                }, Modifier.animateItem().then(inBox).testTag(NEEDS_YOU_MAIL_LEAD_TAG).padding(bottom = MekaSpace.xs),
                    gold = os.meka.core.domain.NeedsYouPageGold.isGold(pageLead, os.meka.core.domain.NeedsYouPageLead.MAIL), markGold = true,
                    second = os.meka.core.domain.MailMomentRules.NOT_TODAY, onSecond = {
                        mailScope.launch {
                            val said = runCatching { core.notTodayMailMoment() }.getOrNull() ?: return@launch
                            moves.undoLine(said) { runCatching { core.undoMailMoment() } }
                        }
                    })
            }
        }
        // Inbox autopilot, slice 7: the ten-minute inbox — from the moment, Start goes through the emails one by one.
        if (mailMomentSession != null || (mailMoment != null && !boxed)) {
            item(key = "mail-moment") {
                MailMomentSection(mailMoment, mailMomentSession, core, moves.undoLine,
                    Modifier.animateItem().then(inBox).then(cardGap).appear(rememberAppearance(2, play)))
            }
        }
        // Inbox autopilot, slice 6a: the emails that need Meka, newest first, each with Done and Snooze.
        // While the ten-minute inbox runs, it shows them one at a time instead.
        mailNeeds?.takeIf { mailMomentSession == null }?.let { n ->
            item(key = "mail-needs") {
                MailNeedsSection(n, core, moves.undoLine, mailTaps,
                    Modifier.animateItem().then(inBox).then(cardGap).appear(rememberAppearance(2, play)),
                    boxed = boxed, page = mailPg.page, onPage = { mailPage = it }, cardUnder = mailChases != null)
            }
        }
        // Inbox autopilot, slice 6b-3: Waiting for items from email whose chase is due, a chase drafted for each.
        mailChases?.let { c ->
            item(key = "mail-chases") {
                MailChaseSection(c, core, moves.undoLine, mailTaps,
                    Modifier.animateItem().then(inBox).then(cardGap).appear(rememberAppearance(2, play)))
            }
        }
        }
        boxEnd(NeedsYouGroup.MAIL)
        // Possible scams to check (Meka 2026-11-18 23:34): each a thin row flagged Possible scam; tapped, it opens on
        // Junk it & block · Not a scam · Done. Not a scam sends it back to Mail to answer. Walk-through 2026-12-06 A3:
        // its own box (it sat inside the green-bin Mail tidied today box while counted as waiting); boxed, the head
        // names it, so the label and the lead that spelled out the buttons are the unboxed list's only.
        groupHead(boxed && NeedsYouGroup.SCAMS in present, NeedsYouGroup.SCAMS, ::headOf, toggleGroup, play)
        if (inG(NeedsYouGroup.SCAMS)) {
        mailScams?.let { sc ->
            item(key = "mail-scams") {
                Column(Modifier.animateItem().then(inBox).then(cardGap).appear(rememberAppearance(2, play)).testTag(NEEDS_YOU_SCAMS_TAG)) {
                    if (!boxed) Column(Modifier.padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs)
                        .semantics(mergeDescendants = true) { contentDescription = "${sc.headline}. ${os.meka.core.domain.MailScamListRules.LEAD}" }) {
                        SectionLabel(sc.headline)
                        Text(needsShown(os.meka.core.domain.MailScamListRules.LEAD), style = MekaType.itemMeta, color = Meka.colors.textTertiary)
                    }
                    MailNeedsSection(sc, core, moves.undoLine, mailTaps, boxed = true, page = scamPage, onPage = { scamPage = it }, drafts = false)
                }
            }
        }
        }
        boxEnd(NeedsYouGroup.SCAMS)
        groupHead(boxed && NeedsYouGroup.RENEWALS in present, NeedsYouGroup.RENEWALS, ::headOf, toggleGroup, play)
        if (inG(NeedsYouGroup.RENEWALS)) {
        // Promises, receipts and renewals, slice 1: renewals read from his mail, each added to Renewals only on his tap.
        mailFinds?.let { f ->
            item(key = "mail-finds") {
                MailFindSection(f, core, moves.undoLine, mailTaps,
                    Modifier.animateItem().then(inBox).then(cardGap).appear(rememberAppearance(2, play)), boxed = boxed)
            }
        }
        }
        boxEnd(NeedsYouGroup.RENEWALS)
        groupHead(boxed && NeedsYouGroup.TIDIED in present, NeedsYouGroup.TIDIED, ::headOf, toggleGroup, play)
        if (inG(NeedsYouGroup.TIDIED)) {
        // The approved look, slice 2: today's tidies as four tiles, the one unsubscribe question and See all › (All
        // tidied mail keeps every Put back), in place of the long log and the weekly offer's card.
        needsMail?.let { m ->
            item(key = "needs-you-mail") {
                NeedsYouMailCard(m,
                    onUnsubscribe = { q -> mailScope.launch {
                        runCatching { core.unsubscribeUnopenedSender(q.senderId) }.getOrNull()?.let { said ->
                            moves.undoLine(said) { runCatching { core.undoUnopened() } }
                        }
                    } },
                    onKeep = { q -> mailScope.launch {
                        runCatching { core.keepMailSender(q.senderId) }.getOrNull()?.let { said ->
                            moves.undoLine(said) { runCatching { core.undoUnopened() } }
                        }
                    } },
                    onSeeAll = { moves.archivedAllKind.value = null; moves.archivedAll.value = true },
                    modifier = Modifier.animateItem().then(inBox).then(cardGap).appear(rememberAppearance(2, play)),
                    onTile = { t -> moves.archivedAllKind.value = t.kind; moves.archivedAll.value = true })
            }
        }
        // Inbox autopilot, slice 4: what Autopilot archived, with the digests (12:30, 18:30) until Got it; in the
        // approved look only while nothing was tidied today (yesterday evening's tidies), as the tiles stand for today.
        archived?.takeIf { needsMail?.tiles.isNullOrEmpty() }?.let { a ->
            item(key = "archived-for-you") {
                ArchivedForYouSection(a, core, moves.undoLine, mailTaps,
                    Modifier.animateItem().then(inBox).then(cardGap).appear(rememberAppearance(2, play)),
                    openAll = { moves.archivedAll.value = true })
            }
        }
        // Inbox autopilot, slice 5c: the weekly "Not opened in 30 days", from Saturday 09:00 until answered.
        unopened?.takeIf { needsMail?.question == null }?.let { u ->
            item(key = "mail-unopened") {
                UnopenedOfferSection(u, core, moves.undoLine,
                    Modifier.animateItem().then(inBox).then(cardGap).appear(rememberAppearance(2, play)))
            }
        }
        }
        boxEnd(NeedsYouGroup.TIDIED)
        if (filter == NeedsYouFilter.ALL && part != NeedsYouPart.RIGHT) {
        if (cards.isEmpty() && approvals.isEmpty() && requests.isEmpty() && triage.isEmpty() && asks == 0 && schoolNeeds == null) {
            // Walk-through 2026-12-13 A10 (g1a 4, g1b 6): with any box in this column the header and the boxes already say
            // what waits, so the empty line, its "Still waiting on you" and the habits under it stay off. Week 9, A7 (g01 1):
            // on the open Fold that holds for a box in either column; the left column beside mail says its own card.
            val clear = NeedsYouGroupRules.clearShown(if (part == NeedsYouPart.LEFT) presentAll.size else present.size)
            if (part == NeedsYouPart.LEFT && NeedsYouLayoutRules.leftEmptyShows(present.size, presentAll.size)) item(key = "left-empty") {
                NeedsYouRightEmptyCard(Modifier.animateItem().appear(rememberAppearance(1, play)),
                    text = NeedsYouLayoutRules.LEFT_EMPTY, tag = NEEDS_YOU_LEFT_EMPTY_TAG)
            }
            if (clear) item(key = "clear") {
                // The breathing check ring beside a light line (catalogue "Empty states"; Fold review 2026-10-08,
                // item 7), on the full page and in the open Fold's column alike (Fold review 2026-10-09 00:10, item 6);
                // the caption saying what lands here only on the full page.
                Row(Modifier.animateItem().appear(rememberAppearance(1, play)).semantics(mergeDescendants = true) { },
                    verticalAlignment = Alignment.CenterVertically) {
                    BreathingRing(Modifier.padding(end = MekaSpace.m), size = if (compact) 22.dp else 28.dp, check = true)
                    Column {
                        Text(NeedsYouStackRules.emptyLineBeside(afterWork.toCatchUp, NeedsYouStackRules.waitingElsewhere(mailCount, renewalCount + toAddCount, scamCount)), style = if (compact) MekaType.itemMeta else MekaType.body, color = Meka.colors.textPrimary)
                        if (!compact) Text(needsShown(NeedsYouStackRules.captionBeside(mailCount, renewalCount, scamCount, toAddCount)), style = MekaType.itemMeta, color = Meka.colors.textSecondary)
                    }
                }
            }
            // Approve must land: what Navilife is doing with his mail since his Approve, counting up.
            workingItems(stack.working, play, index = 2, open = openMail)
            // Then what's coming for Meka instead of a blank page: today's habits (ticked inline), Waiting on and the
            // next renewals (NeedsYouMeanwhile; Fold reviews 2026-10-09, 00:10 item 6 and 07:26 item 10).
            if (clear) meanwhileItems(meanwhile, play, firstIndex = 2, tick = tickHabit, open = moves.openLists, openTask = moves.openTask)
        }
        }
        }
    }
}

/** A group's head as one list item (grouped and folding): its box head, arriving with the list's item motion. */
private fun androidx.compose.foundation.lazy.LazyListScope.groupHead(
    shows: Boolean, group: NeedsYouGroup, head: (NeedsYouGroup) -> os.meka.core.domain.NeedsYouGroupHead,
    toggle: (NeedsYouGroup) -> Unit, play: Boolean,
) {
    if (!shows) return
    item(key = "group-${group.id}") {
        NeedsYouGroupHeadView(head(group), { toggle(group) },
            Modifier.animateItem().padding(top = NEEDS_YOU_BOX_TOP).appear(rememberAppearance(1 + group.ordinal, play)))
    }
}

/**
 * "Handle her requests for me" (2026-11-11): the Done for you rows, newest first. Undo takes back everything a row made
 * (the bar says so), Change opens its task, Clear takes the row away; each hides the row in this frame (taps feel
 * instant) and both apps follow through the synced cards.
 */
private fun androidx.compose.foundation.lazy.LazyListScope.doneForYouItems(
    rows: List<os.meka.core.domain.DoneForYou>, core: MekaCore, moves: DecisionMoves, scope: kotlinx.coroutines.CoroutineScope, play: Boolean,
) {
    rows.forEachIndexed { i, row ->
        item(key = "done-for-you-${row.id}") {
            DoneForYouRow(
                row,
                onUndo = {
                    moves.hide(listOf(row.id))
                    scope.launch {
                        val ok = runCatching { core.undoDoneForYou(row.id) }.getOrDefault(false)
                        if (ok) moves.undoLine(os.meka.core.domain.HandleForMeRules.UNDONE_LINE, null) else moves.restore(listOf(row.id))
                    }
                },
                onChange = { row.changeTaskId?.let(moves.openTask) },
                onClear = {
                    moves.hide(listOf(row.id))
                    scope.launch { if (!runCatching { core.clearDoneForYou(row.id) }.getOrDefault(false)) moves.restore(listOf(row.id)) }
                },
                onUntick = { taskId -> scope.launch { runCatching { core.untickDoneForYouStep(row.id, taskId) } } },
                modifier = Modifier.animateItem().padding(bottom = MekaSpace.m).appear(rememberAppearance(1 + i, play)),
            )
        }
    }
}

/** Week 9 A11 (g02 7): the raised card holding MESSAGES' "Tap a person…" hint where there's no group box. */
const val NEEDS_YOU_HINT_CARD_TAG = "needs-you-hint-card"

/**
 * MESSAGES' foot line, laid at its dot (walk-through 2026-11-22, A22). Inside the open Fold's group box ([boxed]) it is
 * the box's last line; elsewhere (week 9 A11, g02 7) it is one raised card under the last chat, on the 8/16 rhythm.
 */
@Composable
internal fun NeedsYouMessagesHint(boxed: Boolean, modifier: Modifier = Modifier) {
    if (NeedsYouLayoutRules.hintInOwnCard(boxed)) {
        val shape = RoundedCornerShape(MekaRadius.m)
        Box(
            modifier.fillMaxWidth().clip(shape).background(Meka.colors.surfaceRaised).lightCardEdge(shape).testTag(NEEDS_YOU_HINT_CARD_TAG)
                .padding(horizontal = NeedsYouLayoutRules.MESSAGES_HINT_PAD_H_DP.dp, vertical = NeedsYouLayoutRules.MESSAGES_HINT_PAD_V_DP.dp),
        ) {
            os.meka.android.designsystem.DotListText(NeedsYouLayoutRules.MESSAGES_HINT, style = MekaType.micro, color = Meka.colors.textSecondary,
                glue = ::needsShown, modifier = Modifier.testTag("needs-you-messages-hint"))
        }
    } else {
        os.meka.android.designsystem.DotListText(NeedsYouLayoutRules.MESSAGES_HINT, style = MekaType.micro, color = Meka.colors.textTertiary,
            glue = ::needsShown, modifier = modifier.testTag("needs-you-messages-hint").padding(start = MekaSpace.xxs, bottom = MekaSpace.xxs))
    }
}
