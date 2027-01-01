package os.meka.android.ask

import os.meka.android.designsystem.sheetEdge
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import os.meka.android.designsystem.EasedText
import os.meka.android.designsystem.MotionMath
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.TouchPill
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.lightCardEdge
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.designsystem.sharedTitleInPane
import os.meka.android.shell.MoreItem
import os.meka.android.shell.SharedMotion
import os.meka.core.domain.HelpPlace
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.ObiJobRow
import os.meka.core.domain.ObiJobRules
import os.meka.core.domain.WorkingOnCard
import os.meka.core.domain.WorkingOnGold
import os.meka.core.domain.WorkingOnRules
import os.meka.core.domain.WorkingOnSwitch
import os.meka.core.domain.WorkingOnView
import os.meka.core.facade.MekaCore

/**
 * Ask → Daily → Obi is working on (Ada plans with you, part 3 slices 1, 4 and 5): first ERRANDS YOU ASKED FOR, with Ask
 * Obi for an errand (a sheet with one field) and a card per errand (status, WHAT I DID, WHAT I NEED FROM YOU, YOU SAID,
 * the draft with Copy, Answer (a sheet with one field) or Carry on after the step cap, Stop); then what the standing errands watch, each a card with WHAT I DID, WHAT I NEED FROM YOU (in the
 * strong ink) and the button to the screen that holds it; then STANDING ERRANDS, one card with a row per errand and its Turn
 * off / Turn on (synced).
 * The words are the core's [WorkingOnRules.view] and [ObiJobRules], the same as the Mac's sheet. Nothing is sent from
 * here: a draft is copied for him to send himself.
 *
 * Found and fixing, week 8, A15: one button is gold, the first thing that waits for him ([WorkingOnGold.lead]), the rest
 * is in the page's ink; the page's help is behind the title's ⓘ, not three paragraphs on it.
 *
 * Motion: the ⓘ's words unfold on the expand spring (LifePageParts); the pane springs up (MekaPane) with the row's title travelling in; cards and switches stagger in 40 ms apart;
 * the ask sheet rises on the expand spring over a fading scrim;
 * a switch presses in with a tick haptic and the list resizes on the expand spring as a card comes or goes. Reduced
 * motion: cross-fades and no resize spring.
 */
@Composable
fun WorkingOnPane(core: MekaCore, onClose: () -> Unit, onOpen: (HelpPlace) -> Unit) {
    val haptics = rememberMekaHaptics()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var view by remember { mutableStateOf<WorkingOnView?>(null) }
    var asking by remember { mutableStateOf(false) }
    var infoOpen by remember { mutableStateOf(false) }
    // Part 3 slice 5: the errand whose question he is answering (the answer sheet is open while set).
    var answering by remember { mutableStateOf<ObiJobRow?>(null) }
    var said by remember { mutableStateOf<String?>(null) }
    // Obi on calls, slice 2a: the call card being edited (the edit sheet is open while set) and the line under CALLS FOR YOU.
    var editing by remember { mutableStateOf<os.meka.core.domain.BookingCallRow?>(null) }
    var callSaid by remember { mutableStateOf<String?>(null) }
    // Slice 3: the call whose words are open in Read the call.
    var reading by remember { mutableStateOf<os.meka.core.domain.BookingCallRow?>(null) }
    // The server works an errand a step a minute and sync brings each step in: read again while the pane is open
    // (every two seconds while Obi is on a call, so the live words keep up).
    LaunchedEffect(Unit) {
        while (true) {
            view = runCatching { core.workingOnView() }.getOrNull() ?: view
            delay(if (view?.calls?.any { it.live } == true) os.meka.core.domain.BookingLiveRules.LIVE_REFRESH_MS else REFRESH_MS)
        }
    }
    val reduced = Meka.reducedMotion
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(MekaSpace.gutter).testTag("working-on-pane")
                .let { if (reduced) it else it.animateContentSize(MekaMotion.expand(false)) },
            verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
        ) {
            Text("Close", style = MekaType.itemMeta, color = Meka.colors.textPrimary,
                modifier = Modifier.clickable(role = Role.Button) { onClose() }.minTouch().semantics { litGold = false })
            LifePageHeader(
                MoreItem.WORKING_ON.label, WorkingOnRules.HELP, infoOpen,
                titleModifier = Modifier.sharedTitleInPane(SharedMotion.paneKey(MoreItem.WORKING_ON)).appear(rememberAppearance(0)),
                onInfo = { haptics.tick(); infoOpen = !infoOpen }, onAdd = null,
            )
            val v = view ?: return@Column
            val lead = WorkingOnGold.lead(v)
            Text(LoneWordGlue.kept(v.summary), style = MekaType.body,
                color = if (v.needCount > 0) Meka.colors.textPrimary else Meka.colors.textSecondary,
                modifier = Modifier.appear(rememberAppearance(0)).testTag("working-on-summary").semantics { litGold = false })
            // Part 3 slice 4: the errands he asked for, first, with the row that opens the ask sheet.
            Text(ObiJobRules.TITLE.uppercase(), style = MekaType.sectionLabel, color = Meka.colors.textTertiary,
                modifier = Modifier.padding(top = MekaSpace.m).semantics { heading() }.appear(rememberAppearance(1)))
            Row(Modifier.fillMaxWidth().appear(rememberAppearance(1)), verticalAlignment = Alignment.CenterVertically) {
                LeadPill(ObiJobRules.ASK_ROW, gold = lead == WorkingOnGold.ASK, quiet = Meka.colors.surfaceRaised, modifier = Modifier.testTag("errand-ask")) {
                    haptics.tick(); said = null; asking = true
                }
            }
            said?.let {
                Text(LoneWordGlue.kept(it), style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.testTag("errand-said"))
            }
            if (v.showsNothingAsked) {
                // Walk-through 2026-12-20 A11 (g12 6): the empty list is one raised card, "Nothing asked yet" over its
                // try line (ObiJobRules.EMPTY_IN_CARD), not two loose captions under the ask pill. Week 10 A3 (g14 1):
                // never while a call card he asked for is held or finished below.
                LifeEmptyNote(ObiJobRules.EMPTY_LINE, ObiJobRules.EMPTY_HOW, Modifier.appear(rememberAppearance(2)), tag = ERRAND_EMPTY_TAG)
            }
            v.jobs.forEachIndexed { i, j ->
                JobCard(
                    j, lead, Modifier.appear(rememberAppearance(i + 2)),
                    onCopy = { draft ->
                        haptics.tick()
                        // On the clipboard for him to paste and send himself; Navilife never sends it.
                        context.getSystemService(android.content.ClipboardManager::class.java)
                            ?.setPrimaryClip(android.content.ClipData.newPlainText(ObiJobRules.DRAFT_LABEL, draft))
                        said = ObiJobRules.COPIED
                    },
                    onAnswer = { haptics.tick(); said = null; answering = j },
                    onCarryOn = {
                        haptics.tick()
                        scope.launch {
                            val ok = runCatching { core.carryOnObiErrand(j.id) }.getOrDefault(false)
                            // Week 6 (A17): the card's status says Obi has it; only a failure needs a line here.
                            said = if (ok) null else ObiJobRules.ANSWER_GONE
                            view = runCatching { core.workingOnView() }.getOrNull() ?: view
                        }
                    },
                    onStop = {
                        haptics.tick()
                        scope.launch {
                            val stopped = runCatching { core.stopObiErrand(j.id) }.getOrDefault(false)
                            said = if (stopped) ObiJobRules.STOPPED_LINE else ObiJobRules.STOP_GONE
                            view = runCatching { core.workingOnView() }.getOrNull() ?: view
                        }
                    },
                )
            }
            // Obi on calls, slice 2a: CALLS FOR YOU, the call cards Ask made; nothing rings until Call now.
            if (v.calls.isNotEmpty()) {
                Text(os.meka.core.domain.BookingCallRules.TITLE.uppercase(), style = MekaType.sectionLabel, color = Meka.colors.textTertiary,
                    modifier = Modifier.padding(top = MekaSpace.m).semantics { heading() }.appear(rememberAppearance(v.jobs.size + 2)))
                callSaid?.let {
                    Text(LoneWordGlue.kept(it), style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.testTag("call-said"))
                }
            }
            v.calls.forEachIndexed { i, r ->
                BookingCallCard(
                    r, lead, Modifier.appear(rememberAppearance(v.jobs.size + 3 + i)),
                    // Recordings with both voices, slice 2: ▶ Play the whole call on its result card.
                    audio = { id -> core.bookingCallAudio(id) },
                    onPeople = { n ->
                        haptics.tick()
                        scope.launch { view = runCatching { core.setBookingCallPeople(r.id, n) }.getOrNull() ?: view }
                    },
                    onCall = {
                        haptics.medium()
                        scope.launch {
                            callSaid = runCatching { core.callNowBookingCall(r.id) }.getOrNull() ?: os.meka.core.domain.BookingCallRules.GONE
                            view = runCatching { core.workingOnView() }.getOrNull() ?: view
                        }
                    },
                    onEdit = { haptics.tick(); callSaid = null; editing = r },
                    onHangUp = {
                        haptics.medium()
                        scope.launch {
                            callSaid = runCatching { core.hangUpBookingCall(r.id) }.getOrNull() ?: os.meka.core.domain.BookingLiveRules.NOT_ON_CALL
                            view = runCatching { core.workingOnView() }.getOrNull() ?: view
                        }
                    },
                    onListen = {
                        haptics.tick()
                        scope.launch {
                            callSaid = runCatching { core.listenToBookingCall(r.id) }.getOrNull() ?: os.meka.core.domain.BookingLiveRules.NOT_ON_CALL
                            view = runCatching { core.workingOnView() }.getOrNull() ?: view
                        }
                    },
                    onTakeOver = {
                        haptics.medium()
                        scope.launch {
                            callSaid = runCatching { core.takeOverBookingCall(r.id) }.getOrNull() ?: os.meka.core.domain.BookingLiveRules.NOT_ON_CALL
                            view = runCatching { core.workingOnView() }.getOrNull() ?: view
                        }
                    },
                    onAddToCalendar = {
                        haptics.tick()
                        scope.launch {
                            callSaid = runCatching { core.addBookingCallToCalendar(r.id) }.getOrNull() ?: os.meka.core.domain.BookingCallRules.GONE
                            view = runCatching { core.workingOnView() }.getOrNull() ?: view
                        }
                    },
                    onRead = { haptics.tick(); reading = r },
                    onUseFound = {
                        haptics.tick()
                        scope.launch {
                            callSaid = runCatching { core.useFoundBookingNumber(r.id) }.getOrNull() ?: os.meka.core.domain.BookingCallRules.GONE
                            view = runCatching { core.workingOnView() }.getOrNull() ?: view
                        }
                    },
                    onTryAgain = {
                        haptics.medium()
                        scope.launch {
                            callSaid = runCatching { core.tryAgainBookingCall(r.id) }.getOrNull() ?: os.meka.core.domain.BookingCallRules.GONE
                            view = runCatching { core.workingOnView() }.getOrNull() ?: view
                        }
                    },
                    onCancel = {
                        haptics.tick()
                        scope.launch {
                            val ok = runCatching { core.cancelBookingCall(r.id) }.getOrDefault(false)
                            callSaid = if (ok) os.meka.core.domain.BookingCallRules.CANCELLED_LINE else os.meka.core.domain.BookingCallRules.GONE
                            view = runCatching { core.workingOnView() }.getOrNull() ?: view
                        }
                    },
                )
            }
            val base = v.jobs.size + v.calls.size + 3
            if (v.cards.isNotEmpty()) {
                Text(WorkingOnRules.WATCHING.uppercase(), style = MekaType.sectionLabel, color = Meka.colors.textTertiary,
                    modifier = Modifier.padding(top = MekaSpace.m).semantics { heading() }.appear(rememberAppearance(base)))
            }
            v.cards.forEachIndexed { i, c ->
                // Found and fixing, week 9, A4 (g12 4): an errand with a card carries its Turn off here, not again below.
                val off = v.cardSwitch(c)
                ErrandCard(c, Modifier.appear(rememberAppearance(base + i + 1)), gold = lead == WorkingOnGold.key(c.errand.code, c.errand.openLabel),
                    onTurnOff = {
                        haptics.tick()
                        scope.launch { view = runCatching { core.setStandingErrand(off.errand.code, false) }.getOrNull() ?: view }
                    }) { onOpen(c.errand.place) }
            }
            if (v.listed.isNotEmpty()) {
                Text(WorkingOnRules.SWITCHES.uppercase(), style = MekaType.sectionLabel, color = Meka.colors.textTertiary,
                    modifier = Modifier.padding(top = MekaSpace.m).semantics { heading() }.appear(rememberAppearance(base + v.cards.size + 1)))
                // Walk-through 2026-12-01 A18 (g5c 7): the standing errands were a title, a sentence and a pill each, bare on
                // the page under cards; now they are rows in one card, each with its Turn off / Turn on at the right. Week 9
                // A4: only the errands with no card above, so none is named twice.
                StandingErrandsCard(v.listed, Modifier.appear(rememberAppearance(base + v.cards.size + 2))) { s ->
                    haptics.tick()
                    scope.launch { view = runCatching { core.setStandingErrand(s.errand.code, !s.on) }.getOrNull() ?: view }
                }
            }
        }
        BookingCallWordsSheet(reading, onClose = { reading = null })
        BookingCallEditSheet(editing, onClose = { editing = null }) { business, number, note ->
            val r = editing ?: return@BookingCallEditSheet
            haptics.tick()
            scope.launch {
                val ok = runCatching { core.editBookingCall(r.id, business, number, note) }.getOrDefault(false)
                callSaid = if (ok) os.meka.core.domain.BookingCallRules.SAVED else os.meka.core.domain.BookingCallRules.GONE
                editing = null
                view = runCatching { core.workingOnView() }.getOrNull() ?: view
            }
        }
        ErrandTextSheet(
            open = answering != null,
            title = ObiJobRules.ANSWER_TITLE,
            intro = answering?.need.orEmpty(),
            hint = ObiJobRules.ANSWER_HINT,
            go = ObiJobRules.ANSWER_GO,
            max = ObiJobRules.MAX_ANSWER,
            tag = "answer",
            onClose = { answering = null },
            onSubmit = { text ->
                val j = answering ?: return@ErrandTextSheet
                haptics.tick()
                scope.launch {
                    val ok = runCatching { core.answerObiErrand(j.id, text) }.getOrDefault(false)
                    // Week 6 (A17): the card's status says Obi has the answer; only a failure needs a line here.
                    said = if (ok) null else ObiJobRules.ANSWER_GONE
                    answering = null
                    view = runCatching { core.workingOnView() }.getOrNull() ?: view
                }
            },
        )
        ErrandTextSheet(
            open = asking,
            title = ObiJobRules.SHEET_TITLE,
            intro = ObiJobRules.INTRO,
            hint = ObiJobRules.HINT,
            go = ObiJobRules.SHEET_GO,
            max = ObiJobRules.MAX_ASK,
            tag = "errand",
            onClose = { asking = false },
            onSubmit = { text ->
                haptics.tick()
                scope.launch {
                    val asked = runCatching { core.askObiErrand(text) }.getOrNull()
                    said = asked?.line ?: ObiJobRules.BLANK
                    if (asked?.id != null) asking = false
                    view = runCatching { core.workingOnView() }.getOrNull() ?: view
                }
            },
        )
    }
}

/** How often the open pane reads the errands again (each step is at least a minute apart on the server). */
private const val REFRESH_MS = 15_000L

/**
 * A button on Working on: the page's one gold fill when [gold], else its words in the strong ink on [quiet] (the card's
 * darker well, or the raised surface on the page itself). Marked for the screen tests' one-gold check.
 */
@Composable
internal fun LeadPill(
    label: String, gold: Boolean, modifier: Modifier = Modifier, spoken: String? = null, quiet: Color = Meka.colors.surface, onClick: () -> Unit,
) {
    // Week 9 A15 (g12 9): a quiet one gets Light's 1 dp track edge, so it has a shape on the off-white page or card.
    val edged = WorkingOnGold.quietEdged(gold, Meka.theme.isDark)
    TouchPill(
        label, if (gold) Meka.colors.accent else quiet, if (gold) Meka.colors.onAccent else Meka.colors.textPrimary,
        modifier = modifier.semantics { litGold = gold; pillEdged = edged }, spoken = spoken,
        edge = if (edged) Meka.colors.track else null, onClick = onClick,
    )
}

/** Week 9 A15 (g12 9): whether a Working on button is drawn with Light's edge, for the screen tests. */
internal val PillEdgedKey = androidx.compose.ui.semantics.SemanticsPropertyKey<Boolean>("PillEdged")
internal var androidx.compose.ui.semantics.SemanticsPropertyReceiver.pillEdged by PillEdgedKey

/**
 * One errand he asked for: his words as the title, the status (lit when it needs him), WHAT I DID, WHAT I NEED FROM
 * YOU, the draft in its own box with Copy (and that Navilife never sends it), and Stop while it is open. Its button is
 * gold only when it is the page's [lead].
 */
@Composable
internal fun JobCard(
    j: ObiJobRow, lead: String, modifier: Modifier, onCopy: (String) -> Unit, onAnswer: () -> Unit, onCarryOn: () -> Unit, onStop: () -> Unit,
) {
    Column(
        modifier.fillMaxWidth().padding(top = MekaSpace.xs).clip(RoundedCornerShape(MekaRadius.m))
            .background(Meka.colors.surfaceRaised).lightCardEdge(RoundedCornerShape(MekaRadius.m)).padding(MekaSpace.m)
            .semantics(mergeDescendants = false) { contentDescription = j.spoken }
            .testTag("errand-card"),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
    ) {
        // Found and fixing week 8, A7: laid for its width, so a hold never leaves an errand's first word alone on its line.
        EasedText(j.title, style = MekaType.cardTitle, color = Meka.colors.textPrimary, modifier = Modifier.semantics { heading() })
        Text(LoneWordGlue.kept(j.status), style = MekaType.caption,
            color = if (j.needsYou) Meka.colors.textPrimary else Meka.colors.textSecondary)
        Text(WorkingOnRules.DID.uppercase(), style = MekaType.sectionLabel, color = Meka.colors.textTertiary,
            modifier = Modifier.padding(top = MekaSpace.xs))
        // Found and fixing week 9, A5 (g12 5): laid for its width, so "firms near home" never leaves the line above room.
        os.meka.android.designsystem.FilledText(j.did, style = MekaType.body, color = Meka.colors.textSecondary)
        j.need?.let { need ->
            Text(WorkingOnRules.NEED.uppercase(), style = MekaType.sectionLabel, color = Meka.colors.textTertiary,
                modifier = Modifier.padding(top = MekaSpace.xs))
            // Walk-through 2026-11-22, A22: "Home insurance renews / Thu 5 Nov · keep it, or look / around first?" broke
            // early; the need breaks at its dot where it wraps.
            os.meka.android.designsystem.DotListText(need, style = MekaType.body, color = Meka.colors.textPrimary, glue = LoneWordGlue::kept,
                modifier = Modifier.testTag("working-on-need"))
        }
        // Part 3 slice 5: what he last told Obi on it.
        j.youSaid?.let { said ->
            Text(ObiJobRules.YOU_SAID.uppercase(), style = MekaType.sectionLabel, color = Meka.colors.textTertiary,
                modifier = Modifier.padding(top = MekaSpace.xs))
            Text(LoneWordGlue.kept(said), style = MekaType.body, color = Meka.colors.textSecondary, modifier = Modifier.testTag("errand-you-said"))
        }
        if (j.draft != null) {
            Text(ObiJobRules.DRAFT_LABEL.uppercase(), style = MekaType.sectionLabel, color = Meka.colors.textTertiary,
                modifier = Modifier.padding(top = MekaSpace.xs))
            // Week 3's walk-through (A24): a draft his answer hasn't reached yet has no Copy; week 5's (A10): nor are
            // its old words shown, only the line saying the new draft is coming.
            j.draftShown?.let { draft ->
                Text(draft, style = MekaType.body, color = Meka.colors.textPrimary,
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.s)).background(Meka.colors.surface)
                        .padding(MekaSpace.xs).testTag("errand-draft"))
            }
            Text(LoneWordGlue.kept(j.draftFoot), style = MekaType.caption,
                color = if (j.canCopy) Meka.colors.textTertiary else Meka.colors.textSecondary, modifier = Modifier.testTag("errand-draft-foot"))
        }
        // Week 3's walk-through (A19): a card's buttons start under its words, like the call card's Play and Up next's
        // Done, not pushed to the right edge.
        Row(Modifier.fillMaxWidth().padding(top = MekaSpace.xs).testTag("errand-actions"), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs),
            verticalAlignment = Alignment.CenterVertically) {
            // Week 6's walk-through (A13): when what Obi needs is for him to send the draft, Copy is the gold button
            // and Answer ("or tell me what to change") the quiet one after it.
            val copyLeads = j.copyLeads && j.draftShown != null
            fun gold(act: String) = lead == WorkingOnGold.key(j.id, act)
            if (copyLeads) {
                LeadPill(ObiJobRules.COPY, gold(ObiJobRules.COPY), spoken = "${ObiJobRules.COPY} the draft: ${j.title}",
                    modifier = Modifier.testTag("errand-copy")) { onCopy(j.draftShown!!) }
            }
            if (j.canCarryOn) {
                LeadPill(ObiJobRules.CARRY_ON, gold(ObiJobRules.CARRY_ON), spoken = "${ObiJobRules.CARRY_ON}: ${j.title}",
                    modifier = Modifier.testTag("errand-carry-on"), onClick = onCarryOn)
            } else if (j.canAnswer) {
                LeadPill(ObiJobRules.ANSWER, gold(ObiJobRules.ANSWER),
                    spoken = "${ObiJobRules.ANSWER}: ${j.title}", modifier = Modifier.testTag("errand-answer"), onClick = onAnswer)
            }
            if (!copyLeads) j.draftShown?.let { draft ->
                LeadPill(ObiJobRules.COPY, gold = false, spoken = "${ObiJobRules.COPY} the draft: ${j.title}",
                    modifier = Modifier.testTag("errand-copy")) { onCopy(draft) }
            }
            if (j.canStop) {
                TouchPill(ObiJobRules.STOP, Meka.colors.surface, Meka.colors.textSecondary, spoken = "${ObiJobRules.STOP}: ${j.title}", onClick = onStop)
            }
        }
    }
}

/**
 * The ask sheet and the answer sheet (no open field on the pane, the layout rules): a title ("What should Obi look
 * into?" / "Answer Obi"), a line under it (the intro / what Obi needs), one field with the hint, the go button and Cancel.
 * Motion: the scrim fades and the sheet rises on the expand spring; reduced motion cross-fades.
 */
@OptIn(ExperimentalAnimationApi::class)
@Composable
private fun ErrandTextSheet(
    open: Boolean, title: String, intro: String, hint: String, go: String, max: Int, tag: String,
    onClose: () -> Unit, onSubmit: (String) -> Unit,
) {
    val reduced = Meka.reducedMotion
    BackHandler(enabled = open, onBack = onClose)
    AnimatedVisibility(visible = open, enter = fadeIn(MekaMotion.appear(reduced)), exit = fadeOut(MekaMotion.appear(reduced))) {
        var text by remember { mutableStateOf("") }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Box(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = MotionMath.scrimAlpha(1f)))
                    .pointerInput(Unit) { detectTapGestures { onClose() } }
                    .semantics { contentDescription = "Close $title" },
            )
            Column(
                Modifier.widthIn(max = 560.dp).fillMaxWidth()
                    .animateEnterExit(
                        enter = if (reduced) fadeIn(MekaMotion.expand(true)) else slideInVertically(MekaMotion.expand(false)) { it / 3 },
                        exit = if (reduced) fadeOut(MekaMotion.expand(true)) else slideOutVertically(MekaMotion.expand(false)) { it / 3 },
                    )
                    .sheetEdge()
                    .background(Meka.colors.surface)
                    .pointerInput(Unit) { detectTapGestures { } }
                    .heightIn(max = 520.dp)
                    .navigationBarsPadding().imePadding()
                    .padding(MekaSpace.m)
                    .testTag("$tag-sheet"),
                verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
            ) {
                Text(title, style = MekaType.nowTitle, color = Meka.colors.textPrimary, modifier = Modifier.semantics { heading() })
                if (intro.isNotEmpty()) Text(LoneWordGlue.kept(intro), style = MekaType.caption, color = Meka.colors.textSecondary)
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised)
                        .padding(horizontal = MekaSpace.l, vertical = MekaSpace.m),
                ) {
                    if (text.isEmpty()) Text(hint, style = MekaType.body, color = Meka.colors.textTertiary)
                    BasicTextField(
                        value = text,
                        onValueChange = { text = it.take(max) },
                        textStyle = MekaType.body.copy(color = Meka.colors.textPrimary),
                        cursorBrush = SolidColor(Meka.colors.accent),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { if (text.isNotBlank()) onSubmit(text) }),
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = title }.testTag("$tag-field"),
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically) {
                    TouchPill(ObiJobRules.SHEET_CANCEL, Meka.colors.surfaceRaised, Meka.colors.textSecondary, onClick = onClose)
                    TouchPill(go, Meka.colors.accent, Meka.colors.onAccent, modifier = Modifier.testTag("$tag-go")) {
                        if (text.isNotBlank()) onSubmit(text)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ErrandCard(c: WorkingOnCard, modifier: Modifier, gold: Boolean = false, onTurnOff: (() -> Unit)? = null, onOpen: () -> Unit) {
    Column(
        modifier.fillMaxWidth().padding(top = MekaSpace.xs).clip(RoundedCornerShape(MekaRadius.m))
            .background(Meka.colors.surfaceRaised).lightCardEdge(RoundedCornerShape(MekaRadius.m)).padding(MekaSpace.m)
            .semantics(mergeDescendants = false) { contentDescription = c.spoken }
            .testTag("working-on-card"),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
    ) {
        Text(c.title, style = MekaType.cardTitle, color = Meka.colors.textPrimary, modifier = Modifier.semantics { heading() })
        Text(WorkingOnRules.DID.uppercase(), style = MekaType.sectionLabel, color = Meka.colors.textTertiary)
        // Walk-through 2026-11-22, A22: the Birthday keeper's "… Sun 25 Oct · in / 4 days" split "in" from its number; the
        // line breaks at a dot where it wraps, so "in 4 days" goes down whole.
        os.meka.android.designsystem.DotListText(c.did, style = MekaType.body, color = Meka.colors.textSecondary, glue = LoneWordGlue::kept,
            modifier = Modifier.testTag("working-on-did"))
        c.need?.let { need ->
            Text(WorkingOnRules.NEED.uppercase(), style = MekaType.sectionLabel, color = Meka.colors.textTertiary,
                modifier = Modifier.padding(top = MekaSpace.xs))
            // Walk-through 2026-11-22, A22: "Home insurance renews / Thu 5 Nov · keep it, or look / around first?" broke
            // early; the need breaks at its dot where it wraps.
            os.meka.android.designsystem.DotListText(need, style = MekaType.body, color = Meka.colors.textPrimary, glue = LoneWordGlue::kept,
                modifier = Modifier.testTag("working-on-need"))
        }
        Row(Modifier.fillMaxWidth().padding(top = MekaSpace.xs), horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs), verticalAlignment = Alignment.CenterVertically) {
            LeadPill(c.errand.openLabel, gold, spoken = "${c.errand.openLabel}: ${c.title}",
                modifier = Modifier.testTag("working-on-open"), onClick = onOpen)
            onTurnOff?.let { turnOff ->
                LeadPill(WorkingOnRules.TURN_OFF, gold = false, spoken = "${WorkingOnRules.TURN_OFF}: ${c.title}",
                    modifier = Modifier.testTag("working-on-turn-off"), onClick = turnOff)
            }
        }
    }
}

/** The tags the screen tests find the standing errands' card and its rows by. */
const val STANDING_ERRANDS_TAG = "standing-errands"
const val STANDING_ERRAND_ROW_TAG = "standing-errand-row"

/** STANDING ERRANDS as one card: a row per errand (its title, what it watches or "Off", Turn off / Turn on), hairlines between. */
@Composable
private fun StandingErrandsCard(switches: List<WorkingOnSwitch>, modifier: Modifier, onToggle: (WorkingOnSwitch) -> Unit) {
    Column(
        modifier.fillMaxWidth().padding(top = MekaSpace.xs).clip(RoundedCornerShape(MekaRadius.m))
            .background(Meka.colors.surfaceRaised).lightCardEdge(RoundedCornerShape(MekaRadius.m))
            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs)
            .testTag(STANDING_ERRANDS_TAG),
    ) {
        switches.forEachIndexed { i, s ->
            if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Meka.colors.hairline))
            ErrandSwitch(s) { onToggle(s) }
        }
    }
}

@Composable
private fun ErrandSwitch(s: WorkingOnSwitch, onToggle: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = MekaSpace.xs).testTag(STANDING_ERRAND_ROW_TAG), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = MekaSpace.m), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
            Text(s.errand.title, style = MekaType.body, color = if (s.on) Meka.colors.textPrimary else Meka.colors.textTertiary)
            // Week 9, A5 (g12 5): "Your renewals, MOT and / subscriptions: …", never "MOT / and subscriptions" with room left.
            os.meka.android.designsystem.FilledText(s.line, style = MekaType.caption, color = Meka.colors.textSecondary)
        }
        LeadPill(s.action, gold = false, spoken = "${s.action}: ${s.errand.title}", onClick = onToggle)
    }
}

/** The tag of Working on's empty errands card ("Nothing asked yet" over its try line). */
const val ERRAND_EMPTY_TAG = "errand-empty"
