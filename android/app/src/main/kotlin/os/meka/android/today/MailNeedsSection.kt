package os.meka.android.today

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.ui.semantics.stateDescription
import os.meka.core.domain.AiFeatureRules
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import os.meka.android.ask.litGold
import os.meka.core.domain.MailAnswerInk
import os.meka.core.domain.MailInfoLine
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.launch
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.lightCardEdge
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.bleedBottom
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.lists.fold
import os.meka.android.lists.unfold
import os.meka.core.domain.AiFeature
import os.meka.core.domain.MailChaseCard
import os.meka.core.domain.MailChaseDraftRules
import os.meka.core.domain.MailChaseRow
import os.meka.core.domain.MailChaseRules
import os.meka.core.domain.MailDraft
import os.meka.core.domain.MailFindCard
import os.meka.core.domain.MailFindRow
import os.meka.core.domain.MailDraftRules
import os.meka.core.domain.MailAutoDraftRules
import os.meka.core.domain.MailNeedsCard
import os.meka.core.domain.MailNeedsRow
import os.meka.core.domain.MailNeedsRules
import os.meka.core.domain.MailSendAllRules
import os.meka.core.domain.MeetingRequestRules
import os.meka.core.domain.MailRowAction
import os.meka.core.domain.MailRowActionRules
import os.meka.core.domain.BoardFeedRules
import os.meka.core.domain.MailReaderRules
import os.meka.core.domain.MailReaderView
import os.meka.core.facade.MekaCore

/** Mail to answer's pager in its box: its label on the rows' text line (the row's 16 dp less the pager's own 4 dp). */
internal val MAIL_PAGER_START = MekaSpace.m - MekaSpace.xxs

/**
 * Inbox autopilot, slice 6a: "From your mail" in Needs you — the emails the server sorted as needing Meka, still in
 * the inbox, newest first: who, which account (the business one wears a Business chip), when, the subject and the
 * first words, each with **Reply** (slice 6b-2a: he writes it on the card; it goes from that account only when he taps
 * Send, at the server's next check, Undo on the bar stops it; slice 6b-2b: **Draft it** fills the editor with Navilife's
 * draft in his tone, never over his own words, still sent only on Send), **Done** (archived at the server's next check), **Task** and **Waiting for** (slice 6b-1: made
 * from the email, which is archived too) and **Snooze** (back tomorrow 08:00). Each has Undo on the bar. Slice 6c: emails
 * linked to it (same thread, order number, or person and topic) fold under it and go with it. Tapping the header folds the emails in and out (expand spring; reduced motion: cross-fade).
 * Email triage completeness (2026-10-15): with two or more emails, **Draft replies to N** drafts each one whose editor is
 * empty and opens it under its email to read and change; once two or more open editors hold a short reply, **Send all N**
 * fades in and sends each from the account its email came to (the same path and hold as Send), one Undo for all.
 */
@Composable
internal fun MailNeedsSection(
    card: MailNeedsCard, core: MekaCore, undo: (String, (suspend () -> Unit)?) -> Unit, taps: MailTaps,
    modifier: Modifier = Modifier,
    /**
     * Needs you grouped and folding, slice 2b (the folded Fold's Mail to answer box): no card of its own (the box head
     * says who and how many), every email a thin row (sender · time over the subject) that a tap opens for Reply · Done ·
     * Task · More, [page] of every email five at a time with "1–5 of 14" and ‹ ›, Draft replies at the foot.
     */
    boxed: Boolean = false,
    page: Int = 0,
    onPage: (Int) -> Unit = {},
    /** False under Possible scams to check: no Draft replies bar (a possible scam is never answered from here). */
    drafts: Boolean = true,
    /** Boxed, another card (Time to chase) sits under this list in the same box, so its last row or bar isn't the box's foot. */
    cardUnder: Boolean = false,
) {
    val haptics = rememberMekaHaptics()
    val scope = rememberCoroutineScope()
    var open by rememberSaveable { mutableStateOf(true) }
    val pg = os.meka.core.domain.NeedsYouGroupRules.page(card.every.size, page)
    val shownRows = if (boxed) pg.of(card.every) else card.rows
    // Slice 2b: which thin rows are open (Draft replies opens the ones it drafted, so their drafts can be read).
    var openRows by remember { mutableStateOf(setOf<String>()) }
    val reduced = Meka.reducedMotion
    fun answer(action: suspend () -> String) {
        scope.launch {
            val said = runCatching { action() }.getOrNull() ?: return@launch
            undo(said) { runCatching { core.undoMailItem() } }
        }
    }
    // Taps feel instant, slice 20: an answer that takes the row away does so in this frame.
    fun gone(id: String, what: String, work: suspend () -> String) = taps.answer(id, what, { core.undoMailItem() }, work)
    // Draft replies and Send all: each open editor's words by email, the drafts Draft replies put in, and its line.
    val texts = remember { mutableStateMapOf<String, String>() }
    val incoming = remember { mutableStateMapOf<String, Pair<Int, String>>() }
    val drafted = remember { mutableStateMapOf<String, String>() }
    var seq by remember { mutableStateOf(0) }
    var draftingAll by remember { mutableStateOf(false) }
    var allLine by rememberSaveable { mutableStateOf<String?>(null) }
    // AI layer completeness slice 3: while Navilife's AI can't draft, the bar says so and what still works.
    var aiLine by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { aiLine = runCatching { core.aiFeatureLine(AiFeature.DRAFTS) }.getOrNull() }
    // Walk-through A11: no Draft replies over the AI's "nothing is drafted" line.
    val draftAll = MailSendAllRules.draftLabel(shownRows.size, aiDown = aiLine != null)
    val sendAll = MailSendAllRules.sendAll(shownRows, texts.toMap())
    // Found and fixing, week 10, A10 (g01 5): boxed, the box's last row or Draft replies' pills end it with no band.
    val lineUnder = card.snoozedLine != null || card.heldLine != null
    val barShown = drafts && MailSendAllRules.barShows(shownRows.size)
    val rowEndsBox = boxed && os.meka.core.domain.NeedsYouGroupRules.mailRowEndsBox(pg.pages, barShown, lineUnder, cardUnder)
    val barEndsBox = boxed && os.meka.core.domain.NeedsYouGroupRules.draftBarEndsBox(lineUnder, cardUnder)
    Column(
        (if (boxed) modifier.fillMaxWidth() else modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised).lightCardEdge(RoundedCornerShape(MekaRadius.m))
            .padding(MekaSpace.m)).testTag("mail-needs"),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
    ) {
        if (!boxed) Row(
            Modifier.fillMaxWidth().heightIn(min = MekaSpace.touch).clickable(role = Role.Button) { haptics.tick(); open = !open }
                .semantics(mergeDescendants = true) { contentDescription = "${card.title}. ${card.headline}" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                SectionLabel(card.title)
                // The headline cross-fades as emails are done or snoozed.
                AnimatedContent(card.headline, transitionSpec = { fadeIn(MekaMotion.appear(reduced)) togetherWith fadeOut() }, label = "mail-needs-headline") {
                    Text(it, style = MekaType.body, color = Meka.colors.textPrimary, modifier = Modifier.testTag("mail-needs-headline"))
                }
                // Drafted replies: "3 emails need a reply · 2 drafted" (cross-fades as drafts are sent or put away).
                AnimatedContent(card.replyLine, transitionSpec = { fadeIn(MekaMotion.appear(reduced)) togetherWith fadeOut() }, label = "mail-needs-replies") { line ->
                    if (line != null) Text(needsShown(line), style = MekaType.itemMeta, color = Meka.colors.accent, modifier = Modifier.testTag("mail-needs-replies"))
                }
            }
        }
        AnimatedVisibility(open || boxed, enter = unfold(), exit = fold()) {
            // A done or snoozed email leaves and the list closes up on the expand spring.
            Column(Modifier.padding(top = if (boxed) 0.dp else MekaSpace.xs).animateContentSize(MekaMotion.expand(reduced)),
                verticalArrangement = Arrangement.spacedBy(if (boxed) 0.dp else MekaSpace.m)) {
                @Composable fun draftBar() {
                if (drafts && MailSendAllRules.barShows(shownRows.size)) {
                    MailSendAllBar(
                        draftLabel = if (draftingAll) MailSendAllRules.DRAFTING else draftAll, drafting = draftingAll,
                        draftSpoken = MailSendAllRules.draftSpoken(shownRows.size),
                        sendLabel = sendAll?.label, sendSpoken = sendAll?.spoken, line = allLine, aiLine = aiLine,
                        onDraft = {
                            haptics.light()
                            draftingAll = true
                            scope.launch {
                                // Only into an editor that is empty or still holds Navilife's draft: never over his words.
                                val targets = shownRows.filter { MailDraftRules.canDraft(texts[it.id] ?: "", drafted[it.id]) }
                                var n = 0
                                var problem: String? = null
                                for (r in targets) {
                                    val d = runCatching { core.draftMailReply(r.id) }.getOrNull()
                                    val t = d?.text
                                    if (t != null) { n++; drafted[r.id] = t; incoming[r.id] = (seq++) to t; if (boxed) openRows = openRows + r.id } else problem = d?.line ?: problem
                                }
                                draftingAll = false
                                allLine = MailSendAllRules.draftedLine(n, targets.size, problem)
                            }
                        },
                        onSendAll = onSendAll@{
                            val all = sendAll ?: return@onSendAll
                            haptics.medium()
                            scope.launch {
                                val said = runCatching { core.replyToMailItems(all.ids, all.texts) }.getOrNull() ?: return@launch
                                all.ids.forEach { texts.remove(it); incoming.remove(it); drafted.remove(it) }
                                allLine = null
                                undo(said) { runCatching { core.undoMailItem() } }
                            }
                        },
                        // Walk-through A27: in the box, its pills and line start on the rows' text line.
                        modifier = if (boxed) Modifier.padding(horizontal = MekaSpace.m) else Modifier,
                        thin = boxed,
                        foot = barEndsBox,
                    )
                }
                }
                if (!boxed) draftBar()
                shownRows.forEach { row ->
                    androidx.compose.runtime.key(row.id) {
                        val rowOpen = !boxed || row.id in openRows
                        // Week 10 A10 (g01 5): the box's last row hangs its 8 dp foot into the gap; its answers keep their place.
                        val rowBleeds = rowEndsBox && row.id == shownRows.lastOrNull()?.id
                        if (boxed) {
                            NeedsYouMailRowView(os.meka.core.domain.NeedsYouGroupRules.mailRow(row), rowOpen, bleed = rowBleeds) {
                                openRows = if (rowOpen) openRows - row.id else openRows + row.id
                            }
                        }
                        // Slice 2b: a tapped thin row unfolds its answers under it (expand spring; reduced motion: cross-fade).
                        AnimatedVisibility(rowOpen, enter = unfold(), exit = fold()) {
                        MailNeedsRowView(
                            row,
                            head = !boxed,
                            incoming = incoming[row.id],
                            onEditor = { t -> if (t == null) texts.remove(row.id) else texts[row.id] = t },
                            onDone = { haptics.medium(); gone(row.id, MailNeedsRules.DONE) { core.doneMailItem(row.id) } },
                            onTask = { haptics.medium(); gone(row.id, MailNeedsRules.TASK) { core.taskFromMailItem(row.id) } },
                            onToDay = { day -> haptics.medium(); gone(row.id, "To a day") { core.mailToDay(row.id, day) } },
                            toDays = { core.boardFeedDays() },
                            onWaiting = { haptics.medium(); gone(row.id, MailNeedsRules.WAITING) { core.waitingFromMailItem(row.id) } },
                            onSnooze = { haptics.light(); gone(row.id, MailNeedsRules.SNOOZE) { core.snoozeMailItem(row.id) } },
                            // Slice 10b: Done, and Autopilot tidies this sender's later emails as they arrive.
                            onAlwaysTidy = { haptics.medium(); gone(row.id, "Always tidy") { core.alwaysTidyMailItem(row.id) } },
                            // Junk fix slice 2: Block sender (Bin & block on a possible scam) and Unsubscribe, Undo on the bar.
                            onBlock = { haptics.medium(); gone(row.id, "Block") { core.blockMailItem(row.id) } },
                            onUnsubscribe = { haptics.medium(); gone(row.id, "Unsubscribe") { core.unsubscribeMailItem(row.id) } },
                            // Slice 4: Not a scam takes the red line off and keeps the sender; Undo on the bar.
                            onNotScam = { haptics.light(); answer { core.notScamMailItem(row.id) } },
                            // Scam email never a task, slice 3: Move to Trash, just this email (no block); Undo on the bar.
                            onTrash = { haptics.medium(); gone(row.id, "Move to Trash") { core.trashMailItem(row.id) } },
                            onDraft = { core.draftMailReply(row.id) },
                            onSuggestTimes = { core.suggestMeetingTimes(row.id) },
                            // Drafted replies: Not needed puts Navilife's draft away (Undo on the bar); the email stays.
                            onNotNeeded = { haptics.light(); answer { core.dismissMailDraft(row.id) } },
                            onBook = { haptics.medium(); answer { core.bookMeetingPick(row.id) } },
                            onRead = { images -> core.readMailItem(row.id, images) },
                            onAttachment = { v, i -> core.openMailAttachment(v, i) },
                            onSend = { text, sent ->
                                haptics.medium()
                                scope.launch {
                                    val said = runCatching { core.replyToMailItem(row.id, text) }.getOrNull() ?: return@launch
                                    // A problem with the words keeps the editor open with them; otherwise Undo on the bar.
                                    if (MailNeedsRules.replyProblem(text) != null) return@launch
                                    sent()
                                    undo(said) { runCatching { core.undoMailItem() } }
                                }
                            },
                            // Walk-through 2026-12-06 A3 (g1a 5): opened, its lines and answers start on the thin row's
                            // text line (16 dp in), as the Draft replies bar already does, not 16 dp left of it.
                            modifier = if (boxed) Modifier.padding(start = MekaSpace.m, end = MekaSpace.m, bottom = MekaSpace.xs,
                                top = if (rowBleeds) NEEDS_YOU_ROW_FOOT else 0.dp) else Modifier,
                        )
                        }
                    }
                }
                // Walk-through 2026-12-06 A13 (g1b 4): "1–5 of 7" starts on the rows' text line (16 dp in, as the lead's words and
                // each sender), not 12 dp left of it; the pager's own 4 dp start makes up the rest.
                // Walk-through 2026-12-20 A10 (g02 13): the arrows' 48 dp taps bleed (no 8 dp spare under the circles) and
                // that 8 dp moves over the pager, so the circles sit 24 dp from the last email and 24 dp from the box's edge.
                val bleed = os.meka.core.domain.NeedsYouGroupRules.MAIL_PAGER_TAP_BLEEDS
                if (boxed && pg.pages > 1) NeedsYouPager(pg, onPage,
                    Modifier.padding(top = if (bleed) MekaSpace.xxs + MekaSpace.xs else MekaSpace.xxs, start = MAIL_PAGER_START), bleed = bleed)
                if (boxed) draftBar()
                if (!boxed) card.moreLine?.let { Text(needsShown(it), style = MekaType.itemMeta, color = Meka.colors.textTertiary) }
                card.snoozedLine?.let { Text(needsShown(it), style = MekaType.itemMeta, color = Meka.colors.textTertiary) }
                // Protected time, slice 3: the business mail that waits till morning.
                card.heldLine?.let { Text(needsShown(it), style = MekaType.itemMeta, color = Meka.colors.textTertiary) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
/**
 * School emails first, slice 2b: a school email's three to five boxed lines, a short label over a fixed column and its
 * value beside it in the same quiet size (context he reads, not a thing to tick). The whole email stays behind a tap.
 */
@Composable
internal fun SchoolSummaryCard(
    lines: List<os.meka.core.domain.SchoolSummaryLine>, modifier: Modifier = Modifier,
    /**
     * Walk-through 2026-12-13, A10 (g1a 8): under a thin row in From the school, the lines start under the sender (no
     * inset, the box is their card) in the subject's caption, never larger than the sender above them.
     */
    thin: Boolean = false,
) {
    val style = if (thin) MekaType.caption else MekaType.itemMeta
    Column(
        if (thin) modifier.fillMaxWidth() else modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.s)).background(Meka.colors.surface)
            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
    ) {
        lines.forEach { l ->
            Row {
                Text(l.label, style = style, color = Meka.colors.textTertiary, modifier = Modifier.width(SCHOOL_LABEL_WIDTH).alignByBaseline())
                // Walk-through 2026-12-01, A3: a value wraps only at its commas, so "12:00–16:00" never breaks mid-number.
                Text(os.meka.core.domain.ClauseGlue.kept(l.value), style = style, color = Meka.colors.textPrimary, modifier = Modifier.weight(1f).alignByBaseline())
            }
        }
    }
}

private val SCHOOL_LABEL_WIDTH = 76.dp

@Composable
internal fun MailNeedsRowView(
    row: MailNeedsRow, onDone: () -> Unit, onTask: () -> Unit, onWaiting: () -> Unit, onSnooze: () -> Unit,
    onDraft: suspend () -> MailDraft,
    onSend: (String, () -> Unit) -> Unit,
    onAlwaysTidy: (() -> Unit)? = null,
    /** Junk fix slice 2: Block sender / Bin & block and Unsubscribe (null: not offered here). */
    onBlock: (() -> Unit)? = null,
    onUnsubscribe: (() -> Unit)? = null,
    /** Phishing in the body, slice 4: Not a scam on a possible scam (null: not offered here). */
    onNotScam: (() -> Unit)? = null,
    /** Scam email never a task, slice 3: Move to Trash on a possible scam (null: not offered here). */
    onTrash: (() -> Unit)? = null,
    incoming: Pair<Int, String>? = null,
    onEditor: ((String?) -> Unit)? = null,
    /** Scheduling assistant, slice 1: his free times as a reply, for an email that asks to meet (null: not offered here). */
    onSuggestTimes: (suspend () -> MailDraft)? = null,
    /** Scheduling assistant, slice 2: Book the time their reply picked from his offer (null: not offered here). */
    onBook: (() -> Unit)? = null,
    /** Drafted replies: Not needed on Navilife's draft (null: not offered here). */
    onNotNeeded: (() -> Unit)? = null,
    /** Read the full email (2026-10-20): the whole email for the reader (null: not offered here). */
    onRead: (suspend (Boolean) -> MailReaderView)? = null,
    /** Read the full email, slice 2: open one of the reader's attachments (null: listed only). */
    onAttachment: (suspend (MailReaderView, Int) -> os.meka.core.domain.MailAttachmentOpened)? = null,
    /** Week board item (5): To a day… puts the email's task on one of [toDays] (null: not offered here). */
    onToDay: ((Long) -> Unit)? = null,
    toDays: () -> List<os.meka.core.domain.FeedDay> = { emptyList() },
    /**
     * Needs you grouped (slice 2b): false under a thin row in the Mail to answer box, which already says who, when and
     * the subject; then the email opens from "Read the whole email ›" instead of a tap on its head.
     */
    head: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val reduced = Meka.reducedMotion
    val haptics = rememberMekaHaptics()
    val scope = rememberCoroutineScope()
    // Slice 6b-2a: a reply that didn't send opens again with his words.
    var replying by rememberSaveable(row.id, row.replyDraft) { mutableStateOf(row.replyDraft != null) }
    var text by rememberSaveable(row.id, row.replyDraft) { mutableStateOf(row.replyDraft ?: "") }
    // Slice 6b-2b: Navilife's last draft (Draft it never writes over his own words) and the line under the editor.
    var lastDraft by rememberSaveable(row.id) { mutableStateOf<String?>(null) }
    var draftLine by rememberSaveable(row.id) { mutableStateOf<String?>(null) }
    var drafting by remember { mutableStateOf(false) }
    var suggesting by remember { mutableStateOf(false) }
    var showLinked by rememberSaveable(row.id) { mutableStateOf(false) }
    // Read the full email: a tap on the email (its sender, subject and first lines) opens the reader.
    var reading by rememberSaveable(row.id) { mutableStateOf(false) }
    // Draft replies on the card puts its draft in this editor and opens it (the editor unfolds on the expand spring).
    LaunchedEffect(incoming) {
        incoming?.let { (_, t) -> text = t; lastDraft = t; draftLine = MailDraftRules.DRAFTED_LINE; replying = true }
    }
    // The card reads each open editor's words for Send all.
    LaunchedEffect(replying, text) { onEditor?.invoke(if (replying) text else null) }
    Column(modifier.fillMaxWidth().testTag("mail-item-${row.id}"), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
        // Walk-through 2026-12-06 A13: under a thin row with no line of its own to add, no empty block (and its gap)
        // stands between the subject and the answers.
        // Found and fixing week 10, A2 (g02 1): the rounded clip is only for the tap's ripple. On a block nobody taps it
        // cut the last line's corner ("you offered" lost its foot); a tapped block keeps a 4 dp foot inside its corner.
        val opensReader = onRead != null && head
        if (head || os.meka.core.domain.MailThinRowRules.hasLines(row)) Column(
            Modifier.fillMaxWidth()
                .then(if (opensReader) Modifier.clip(RoundedCornerShape(MekaRadius.s)).clickable(role = Role.Button) { haptics.light(); reading = true }.padding(bottom = MekaSpace.xxs) else Modifier)
                .then(if (head) Modifier.semantics(mergeDescendants = true) { contentDescription = if (onRead != null) "${row.spoken}. ${MailReaderRules.READ_WHOLE}" else row.spoken } else Modifier),
        ) {
            // Junk fix slice 3: a link he emailed himself, above the sender.
            // Week 9 A15 slice 2: the opened row's lines to read are never gold (MailRowActionRules.infoInk).
            row.note?.let { Text(needsShown(it), style = MekaType.itemMeta, color = mailInfoColor(MailInfoLine.NOTE), modifier = Modifier.mailInfoMark(MailInfoLine.NOTE).testTag("mail-note-${row.id}")) }
            // Account-security mail: who it's really from and what to do, above the sender.
            row.security?.let { Text(needsShown(it), style = MekaType.itemMeta, color = Meka.colors.critical, modifier = Modifier.testTag("mail-security-${row.id}")) }
            // A possible scam (critical) or a real company's "log in yourself" (brass), above the sender.
            // Slice 4: Not a scam fades the line away (reduced motion: the plain fade).
            val warningLine = row.warning
            val lastWarning = remember(row.id) { mutableStateOf(warningLine) }
            if (warningLine != null) lastWarning.value = warningLine
            val warningScam = remember(row.id) { mutableStateOf(row.scam) }
            if (warningLine != null) warningScam.value = row.scam
            AnimatedVisibility(warningLine != null, enter = fadeIn(MekaMotion.appear(Meka.reducedMotion)), exit = fadeOut(MekaMotion.appear(Meka.reducedMotion))) {
                lastWarning.value?.let {
                    // Walk-through 2026-12-06 A3: under its thin row (flagged "Possible scam" in its own box) only why.
                    Text(needsShown(if (!head && warningScam.value) os.meka.core.domain.MailScamListRules.whyLine(it) else it), style = MekaType.itemMeta, color = if (warningScam.value) Meka.colors.critical else mailInfoColor(MailInfoLine.CAUTION),
                        modifier = (if (warningScam.value) Modifier else Modifier.mailInfoMark(MailInfoLine.CAUTION)).testTag("mail-warning-${row.id}"))
                }
            }
            if (head) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                Text(row.from, style = MekaType.body, color = Meka.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false))
                if (row.business) {
                    Text(
                        MailNeedsRules.BUSINESS_CHIP, style = MekaType.itemMeta, color = mailInfoColor(MailInfoLine.BUSINESS),
                        modifier = Modifier.mailInfoMark(MailInfoLine.BUSINESS).clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.surface)
                            .padding(horizontal = MekaSpace.xs, vertical = MekaSpace.xxs),
                    )
                }
            }
            if (head) Text(row.subject, style = MekaType.body, color = Meka.colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            // Sender and subject only (Needs you bugs, 2026-11-10: the first lines carried greetings, his name, a card's
            // last digits); the body shows once he opens the email.
            if (head) Text(needsShown(row.line), style = MekaType.itemMeta, color = Meka.colors.textTertiary)
            // School emails first, slice 2b: the school email's summary card (When · Where · Cost · Bring / do ·
            // Deadline), read from its whole body; it fades in when the read lands (reduced motion: the plain fade).
            // Under a thin row the thin row shows it already.
            if (head) AnimatedVisibility(row.summary.isNotEmpty(), enter = fadeIn(MekaMotion.appear(reduced)), exit = fadeOut(MekaMotion.appear(reduced))) {
                SchoolSummaryCard(row.summary, Modifier.padding(top = MekaSpace.xxs).testTag("mail-school-summary-${row.id}"))
            }
            // Slice 2b: under a thin row the whole email opens from its own line, now under the answers (walk-through
            // 2026-12-06 A13: between the subject and Reply its 48 dp line was the open row's dead space).
            // Slice 3: an answer turning his times down says so in its own line instead.
            if (row.asksToMeet && row.pickedLine == null) Text(MeetingRequestRules.ASKS, style = MekaType.itemMeta, color = mailInfoColor(MailInfoLine.ASKS_TO_MEET), modifier = Modifier.mailInfoMark(MailInfoLine.ASKS_TO_MEET).testTag("mail-asks-to-meet"))
            // Scheduling assistant, slice 2: the time they picked, then "Booked · …" (cross-fades in place).
            AnimatedContent(
                row.pickedLine, label = "mail-picked",
                transitionSpec = { fadeIn(MekaMotion.appear(reduced)) togetherWith fadeOut() },
            ) { picked ->
                if (picked != null) Text(needsShown(picked), style = MekaType.itemMeta, color = mailInfoColor(MailInfoLine.PICKED), modifier = Modifier.mailInfoMark(MailInfoLine.PICKED).testTag("mail-picked"))
            }
            row.notice?.let { Text(needsShown(it), style = MekaType.itemMeta, color = Meka.colors.critical, modifier = Modifier.testTag("mail-reply-notice")) }
            // Drafted replies: what they want, in their words.
            row.wants?.let { w ->
                Text(
                    if (w == MailAutoDraftRules.NEEDS_REPLY) w else "${MailAutoDraftRules.NEEDS_REPLY} · $w",
                    style = MekaType.itemMeta, color = mailInfoColor(MailInfoLine.WANTS), maxLines = 2, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.mailInfoMark(MailInfoLine.WANTS).testTag("mail-wants-${row.id}"),
                )
            }
        }
        // Drafted replies: Navilife's draft, ready to Send (his tap), Edit or put away; it unfolds on the expand spring and
        // folds away once he edits, sends or says Not needed (reduced motion: cross-fade).
        AnimatedVisibility(row.autoDraft != null && !replying, enter = unfold(), exit = fold()) {
            val draft = row.autoDraft ?: ""
            var full by rememberSaveable(row.id) { mutableStateOf(false) }
            Column(
                Modifier.fillMaxWidth().padding(top = MekaSpace.xs).clip(RoundedCornerShape(MekaRadius.s)).background(Meka.colors.surface)
                    .padding(MekaSpace.xs).animateContentSize(MekaMotion.expand(reduced)).testTag("mail-auto-draft-${row.id}"),
                verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
            ) {
                Text(
                    draft, style = MekaType.body, color = Meka.colors.textPrimary,
                    maxLines = if (full) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { haptics.tick(); full = !full }
                        .semantics { contentDescription = "Navilife's draft reply to ${row.from}: $draft" },
                )
                Text(MailAutoDraftRules.DRAFT_LABEL, style = MekaType.itemMeta, color = Meka.colors.textTertiary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                    MailCardPill(
                        MailAutoDraftRules.SEND, spoken = "Send Navilife's draft to ${row.from} now",
                        onClick = { onSend(draft) { } },
                    )
                    MailCardPill(
                        MailAutoDraftRules.EDIT, spoken = "Edit the draft before sending",
                        onClick = { haptics.light(); text = draft; lastDraft = draft; draftLine = MailDraftRules.DRAFTED_LINE; replying = true },
                    )
                    if (onNotNeeded != null) {
                        MailCardPill(MailAutoDraftRules.NOT_NEEDED, spoken = "No reply needed to ${row.from}; put the draft away", onClick = onNotNeeded)
                    }
                    MailCardPill(MailAutoDraftRules.LATER, spoken = "Remind me about ${row.subject} tomorrow at 8", onClick = onSnooze)
                }
            }
        }
        // Slice 6c: the emails linked to this one, folded under it; the line unfolds them (expand spring; reduced
        // motion: cross-fade). Done, Snooze, Task and Waiting for take them all; one Undo brings them back.
        row.linkedLine?.let { line ->
            Text(
                line, style = MekaType.itemMeta, color = mailInfoColor(MailInfoLine.LINKED),
                // Walk-through 2026-11-15 A20: a whole 48 dp row (it was the words plus 4 dp, about 28 dp). Only an email
                // with linked ones under it has this line, so no other row moves.
                modifier = Modifier.clickable(role = Role.Button) { haptics.tick(); showLinked = !showLinked }
                    .minTouch().padding(vertical = MekaSpace.xxs).testTag("mail-linked-${row.id}")
                    .semantics { contentDescription = if (showLinked) "$line. Hide them" else "$line. Show them" }
                    .mailInfoMark(MailInfoLine.LINKED),
            )
        }
        AnimatedVisibility(showLinked && row.linked.isNotEmpty(), enter = unfold(), exit = fold()) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.s)).background(Meka.colors.surface).padding(MekaSpace.xs),
                verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
            ) {
                row.linked.forEach { l ->
                    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = "${l.from}, ${l.subject}. ${l.line}" }) {
                        Text(l.from, style = MekaType.itemMeta, color = Meka.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(l.subject, style = MekaType.itemMeta, color = Meka.colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(needsShown(l.line), style = MekaType.itemMeta, color = Meka.colors.textTertiary)
                    }
                }
            }
        }
        // Reply unfolds an editor under the email (expand spring; reduced motion: cross-fade). Nothing goes until Send.
        AnimatedVisibility(replying, enter = unfold(), exit = fold()) {
            val problem = MailNeedsRules.replyProblem(text)
            Column(
                Modifier.fillMaxWidth().padding(top = MekaSpace.xs).animateContentSize(MekaMotion.expand(reduced)),
                verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
            ) {
                androidx.compose.foundation.layout.Box(
                    Modifier.fillMaxWidth().heightIn(min = 96.dp).clip(RoundedCornerShape(MekaRadius.s)).background(Meka.colors.surface)
                        .padding(MekaSpace.xs),
                ) {
                    if (text.isEmpty()) Text(MailNeedsRules.REPLY_HINT, style = MekaType.body, color = Meka.colors.textTertiary)
                    BasicTextField(
                        value = text, onValueChange = { text = it },
                        textStyle = MekaType.body.copy(color = Meka.colors.textPrimary),
                        cursorBrush = SolidColor(Meka.colors.accent),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth().testTag("mail-reply-${row.id}").semantics { contentDescription = "Reply to ${row.from}" },
                    )
                }
                Text(needsShown(row.replyLine), style = MekaType.itemMeta, color = Meka.colors.textTertiary)
                // The draft's line cross-fades in under the editor (reduced motion: the plain fade).
                AnimatedContent(draftLine, transitionSpec = { fadeIn(MekaMotion.appear(reduced)) togetherWith fadeOut() }, label = "mail-draft-line") { line ->
                    if (line != null) Text(needsShown(line), style = MekaType.itemMeta, color = Meka.colors.textSecondary, modifier = Modifier.testTag("mail-draft-line"))
                }
                if (problem == MailNeedsRules.REPLY_TOO_LONG) Text(problem, style = MekaType.itemMeta, color = Meka.colors.critical)
                // Send · Draft it · Cancel wrap on the narrow cover screen rather than squeezing.
                FlowRow(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                    MailCardPill(
                        MailNeedsRules.SEND, enabled = problem == null,
                        spoken = "Send this reply to ${row.from} now", onClick = { onSend(text) { replying = false; text = ""; lastDraft = null; draftLine = null } },
                    )
                    if (MailDraftRules.canDraft(text, lastDraft)) {
                        MailCardPill(
                            if (drafting) MailDraftRules.DRAFTING else MailDraftRules.label(text), quiet = true, enabled = !drafting,
                            spoken = "Let Navilife draft a reply to ${row.from} for you to check; nothing is sent",
                            onClick = {
                                haptics.light()
                                drafting = true
                                scope.launch {
                                    val d = runCatching { onDraft() }.getOrNull()
                                    drafting = false
                                    d?.text?.let { text = it; lastDraft = it }
                                    draftLine = d?.line ?: MailDraftRules.UNUSABLE_LINE
                                }
                            },
                        )
                    }
                    MailCardPill(MailNeedsRules.CANCEL, quiet = true, spoken = "Close the reply without sending", onClick = { replying = false })
                }
            }
        }
        // Junk fix slice 3: Reply · Done · Task show and the rest unfold under ⋯ More (expand spring; reduced motion:
        // cross-fade). They wrap on the narrow cover screen. Week 9 A15: the answers are in the strong ink (Bin & block the
        // critical colour), ⋯ More in the secondary grey; Needs you's one gold is a group's lead, never a row's answer.
        val actions = MailRowActionRules.actions(
            row, tidy = onAlwaysTidy != null, block = onBlock != null, unsubscribe = onUnsubscribe != null, toDay = onToDay != null,
            notScam = onNotScam != null, trash = onTrash != null,
        )
        var more by rememberSaveable(row.id) { mutableStateOf(false) }
        // Week board item (5): To a day… unfolds the days under the answers; a tap on one sends it there.
        var choosingDay by rememberSaveable(row.id) { mutableStateOf(false) }
        fun perform(a: MailRowAction) {
            when (a) {
                MailRowAction.BOOK -> onBook?.invoke()
                MailRowAction.SUGGEST -> {
                    haptics.light()
                    suggesting = true
                    scope.launch {
                        val d = onSuggestTimes?.let { f -> runCatching { f() }.getOrNull() }
                        suggesting = false
                        d?.text?.let { if (MailDraftRules.canDraft(text, lastDraft)) { text = it; lastDraft = it } }
                        draftLine = d?.line ?: MeetingRequestRules.NONE_FREE_LINE
                        replying = true
                    }
                }
                MailRowAction.REPLY -> replying = true
                MailRowAction.DONE -> onDone()
                MailRowAction.TASK -> onTask()
                MailRowAction.WAITING -> onWaiting()
                MailRowAction.SNOOZE -> onSnooze()
                MailRowAction.UNSUBSCRIBE -> onUnsubscribe?.invoke()
                MailRowAction.ALWAYS_TIDY -> onAlwaysTidy?.invoke()
                MailRowAction.BIN, MailRowAction.BLOCK -> onBlock?.invoke()
                MailRowAction.TO_DAY -> { haptics.tick(); choosingDay = !choosingDay }
                MailRowAction.NOT_SCAM -> onNotScam?.invoke()
                MailRowAction.TRASH -> onTrash?.invoke()
            }
        }
        fun pillLabel(a: MailRowAction): String =
            if (a == MailRowAction.SUGGEST && suggesting) MeetingRequestRules.FINDING else MailRowActionRules.label(a, row)
        fun offered(a: MailRowAction): Boolean = when (a) {
            MailRowAction.BOOK -> onBook != null
            // Scheduling assistant, slice 1: the editor opens with his free times; never over his own words.
            MailRowAction.SUGGEST -> onSuggestTimes != null && MailDraftRules.canDraft(text, lastDraft)
            MailRowAction.REPLY -> !replying
            else -> true
        }
        // Walk-through 2026-12-06 A3 (g1a 5): under a thin row the box's fill is the surface, so the pills (the surface
        // too) read as bare words; there they take the raised fill and show their shape.
        val pillFill = if (head) null else Meka.colors.surfaceRaised
        // Walk-through 2026-12-06 A13: under a thin row the answers sit straight under it, the pills' own 48 dp taps
        // giving the gap (the extra 4 dp, the empty block's 4 dp and the read line's 48 dp were 33 dp of dead space).
        FlowRow(
            Modifier.padding(top = if (head) MekaSpace.xxs else 0.dp).animateContentSize(MekaMotion.expand(reduced))
                .then(if (head) Modifier else Modifier.testTag("mail-answers-${row.id}")),
            horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs),
        ) {
            actions.shown.filter(::offered).forEach { a ->
                MailCardPill(
                    pillLabel(a), spoken = MailRowActionRules.spoken(a, row), critical = MailRowActionRules.critical(a),
                    enabled = !(a == MailRowAction.SUGGEST && suggesting), fill = pillFill,
                    strong = MailRowActionRules.ink(a) == os.meka.core.domain.MailAnswerInk.STRONG, markGold = true, onClick = { perform(a) },
                )
            }
            if (actions.more.isNotEmpty()) {
                MailCardPill(
                    if (more) MailRowActionRules.FEWER else MailRowActionRules.MORE, spoken = MailRowActionRules.moreSpoken(more, row),
                    quiet = MailRowActionRules.MORE_IS_QUIET, fill = pillFill, markGold = true, onClick = { haptics.tick(); more = !more },
                )
            }
            if (more) actions.more.forEach { a ->
                MailCardPill(
                    pillLabel(a), spoken = MailRowActionRules.spoken(a, row), critical = MailRowActionRules.critical(a), fill = pillFill,
                    strong = MailRowActionRules.ink(a) == os.meka.core.domain.MailAnswerInk.STRONG, markGold = true, onClick = { perform(a) },
                )
            }
        }
        // Slice 2b: under a thin row, the whole email opens from its own line (a full 48 dp tap) under the answers.
        if (!head && onRead != null) {
            Text(
                "${MailReaderRules.READ_WHOLE} ›", style = MekaType.itemMeta,
                color = if (MailRowActionRules.READ_WHOLE_IS_QUIET) Meka.colors.textSecondary else Meka.colors.accent,
                modifier = Modifier.fillMaxWidth().heightIn(min = MekaSpace.touch).clip(RoundedCornerShape(MekaRadius.s))
                    .semantics { litGold = !MailRowActionRules.READ_WHOLE_IS_QUIET }
                    .clickable(role = Role.Button) { haptics.light(); reading = true }
                    .wrapContentHeight(Alignment.CenterVertically).testTag("mail-read-${row.id}"),
            )
        }
        // The days unfold on the expand spring (reduced motion: cross-fade); the email leaves once one is tapped.
        AnimatedVisibility(choosingDay && onToDay != null, enter = unfold(), exit = fold()) {
            Column(Modifier.fillMaxWidth().testTag("mail-to-day-${row.id}"), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
                Text(BoardFeedRules.PICK, style = MekaType.itemMeta, color = Meka.colors.textTertiary)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                    toDays().forEach { d ->
                        MailCardPill(d.label, spoken = "${d.spoken}: ${row.subject}", fill = pillFill, onClick = { choosingDay = false; onToDay?.invoke(d.day) })
                    }
                }
            }
        }
        // The reader, with this card's own answers at its foot (each closes the reader first; Reply opens the editor here).
        if (reading && onRead != null) {
            MailReaderSheet(
                load = onRead,
                openAttachment = onAttachment,
                actions = (actions.shown + actions.more).filter(::offered).map { a ->
                    MailReaderAction(MailRowActionRules.label(a, row), MailRowActionRules.spoken(a, row), MailRowActionRules.critical(a)) { perform(a) }
                },
                // Slice 4: an email the reader opens as a possible scam: Junk it & block, Move to Trash, Not a scam, Done.
                scamActions = MailRowActionRules.readerScam(row, block = onBlock != null, notScam = onNotScam != null, trash = onTrash != null).map { a ->
                    MailReaderAction(MailRowActionRules.label(a, row), MailRowActionRules.spoken(a, row), MailRowActionRules.critical(a)) { perform(a) }
                },
                onClose = { reading = false },
            )
        }
    }
}

/**
 * Draft replies to N and, once two or more open editors hold a short reply, Send all N (it fades in; reduced motion: the
 * plain fade), with the line saying what Draft replies did or how Send all sends. Wraps on the narrow cover screen.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MailSendAllBar(
    draftLabel: String?, drafting: Boolean, draftSpoken: String, sendLabel: String?, sendSpoken: String?, line: String?,
    onDraft: () -> Unit, onSendAll: () -> Unit, modifier: Modifier = Modifier,
    /**
     * Walk-through 2026-12-06 A15 (g1a 3): while Navilife's AI can't draft, its line is help behind a quiet "No drafts ⓘ"
     * where Draft replies would be; a tap unfolds it under the pills (expand spring; reduced motion: a fade), never open.
     */
    aiLine: String? = null,
    /** Walk-through 2026-12-06 A13 (g1b 6): in the Mail to answer box its line ("This device isn't connected…") reads in the thin rows' caption. */
    thin: Boolean = false,
    /**
     * Found and fixing, week 10, A10 (g01 5): the bar is the box's last thing, so its pills' spare 8 dp under the drawn
     * pill bleeds to the box's edge ("No drafts ⓘ" sat in a band of about 32 dp).
     */
    foot: Boolean = false,
) {
    val reduced = Meka.reducedMotion
    val haptics = rememberMekaHaptics()
    var aiInfo by rememberSaveable { mutableStateOf(false) }
    // Walk-through 2026-12-13, A10 (g1b 11): in the box, whose fill is the surface, the pills wear the raised fill as the
    // open rows' answers do; with no shape to see, "No drafts ⓘ" read as a line set in from the rows above it.
    val pillFill = if (thin) Meka.colors.surfaceRaised else null
    val infoLabel = if (draftLabel == null) MailSendAllRules.aiInfoLabel(aiDown = aiLine != null) else null
    Column(modifier.fillMaxWidth().testTag("mail-send-all"), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        FlowRow(if (thin && foot) Modifier.bleedBottom(mailPillSpare()) else Modifier, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            AnimatedVisibility(sendLabel != null, enter = fadeIn(MekaMotion.appear(reduced)), exit = fadeOut()) {
                MailCardPill(sendLabel ?: "", spoken = sendSpoken ?: "", fill = pillFill, onClick = onSendAll)
            }
            if (draftLabel != null) MailCardPill(draftLabel, quiet = true, enabled = !drafting, spoken = draftSpoken, fill = pillFill, onClick = onDraft)
            if (infoLabel != null) Box(Modifier.testTag(MAIL_AI_INFO_TAG).semantics { stateDescription = if (aiInfo) "Shown" else "Hidden" }) {
                MailCardPill(infoLabel, quiet = true, spoken = AiFeatureRules.infoSpoken(AiFeature.DRAFTS), fill = pillFill) { haptics.tick(); aiInfo = !aiInfo }
            }
        }
        AnimatedVisibility(
            aiLine != null && infoLabel != null && aiInfo,
            enter = if (reduced) fadeIn(MekaMotion.appear(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false)),
            exit = if (reduced) fadeOut(MekaMotion.appear(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false)),
        ) {
            Text(needsShown(aiLine ?: ""), style = if (thin) MekaType.caption else MekaType.itemMeta, color = Meka.colors.textSecondary,
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.s))
                    // In the box (filled with the surface) the raised fill shows its shape; on the raised card, the surface.
                    .background(if (thin) Meka.colors.surfaceRaised else Meka.colors.surface)
                    .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs).testTag(MAIL_AI_LINE_TAG))
        }
        val shown = if (sendLabel != null) MailSendAllRules.LINE else line
        // Week 10 A10 (g01 5): with no line, nothing is laid under the pills (the empty line took the column's 8 dp gap).
        // The last line stays put while it fades out.
        val kept = remember { arrayOfNulls<String>(1) }
        if (shown != null) kept[0] = shown
        AnimatedVisibility(shown != null, enter = fadeIn(MekaMotion.appear(reduced)), exit = fadeOut(MekaMotion.appear(reduced))) {
            AnimatedContent(shown ?: kept[0], transitionSpec = { fadeIn(MekaMotion.appear(reduced)) togetherWith fadeOut() }, label = "mail-send-all-line") { l ->
                if (l != null) Text(needsShown(l), style = if (thin) MekaType.caption else MekaType.itemMeta, color = Meka.colors.textSecondary, modifier = Modifier.testTag("mail-send-all-line"))
            }
        }
    }
}

/** A thin mail row's own foot (its 8 dp bottom padding), which bleeds when the row ends its box (week 10, A10). */
internal val NEEDS_YOU_ROW_FOOT = MekaSpace.xs

/**
 * A mail card pill's spare under it in its 48 dp tap (the pill is its words' line and 8 dp over and under them, about
 * 36 dp at the usual text size), which bleeds when the pill ends its box (week 10, A10); none once the words fill the tap.
 */
@Composable
internal fun mailPillSpare(): androidx.compose.ui.unit.Dp {
    val line = with(androidx.compose.ui.platform.LocalDensity.current) { MekaType.itemMeta.lineHeight.toDp() }
    return ((MekaSpace.touch - line - MekaSpace.xs * 2) / 2).coerceAtLeast(0.dp)
}

/** Test tags on Mail to answer's "No drafts ⓘ" and the AI's line it unfolds (walk-through 2026-12-06 A15). */
internal const val MAIL_AI_INFO_TAG = "mail-ai-info"
internal const val MAIL_AI_LINE_TAG = "mail-ai-line"

@Composable
internal fun MailNeedsPill(
    label: String, spoken: String, quiet: Boolean = false, enabled: Boolean = true, critical: Boolean = false,
    /** The pill's own fill (null: the surface); in a box, whose fill is the surface, the raised one shows its shape. */
    fill: androidx.compose.ui.graphics.Color? = null,
    /**
     * Works by hand (quality gate): the slim pill drawn inside a 48 dp touch target, as Lists' chips (Needs you's
     * To a day… chips and every mail card's pills, through [MailCardPill]).
     */
    touch: Boolean = false,
    /** Walk-through 2026-12-06 A15: the strong ink instead of gold (a renewal's Add, which is never Needs you's lead). */
    strong: Boolean = false,
    /** Week 9 A15: carries a gold mark (LitGold) for the screen tests' gold count (an opened row's answers). */
    markGold: Boolean = false,
    onClick: () -> Unit,
) {
    val color = when { !enabled -> Meka.colors.textTertiary; critical -> Meka.colors.critical; quiet -> Meka.colors.textSecondary; strong -> Meka.colors.textPrimary; else -> Meka.colors.accent }
    // Week 9 A15: marked for the screen tests' one-gold check.
    val gold = enabled && !critical && !quiet && !strong
    val shape = RoundedCornerShape(MekaRadius.pill)
    Text(
        label, style = MekaType.itemMeta, color = color,
        modifier = if (touch) {
            Modifier.clip(shape)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .semantics { contentDescription = spoken; if (markGold) litGold = gold }
                .minTouch()
                .clip(shape).background(fill ?: Meka.colors.surface)
                .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs)
        } else {
            Modifier.clip(shape)
                .background(fill ?: Meka.colors.surface)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .semantics { contentDescription = spoken; if (markGold) litGold = gold }
                .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs)
        },
    )
}

/**
 * Works by hand (quality gate, Needs you's mail cards): every pill on a mail card is [MailNeedsPill] drawn as before
 * inside a 48 dp touch, so the rows of pills sit with no extra gap (the touch leaves 7 dp above and below each).
 */
@Composable
internal fun MailCardPill(
    label: String, spoken: String, quiet: Boolean = false, enabled: Boolean = true, critical: Boolean = false,
    fill: androidx.compose.ui.graphics.Color? = null,
    strong: Boolean = false,
    markGold: Boolean = false,
    onClick: () -> Unit,
) = MailNeedsPill(label, spoken = spoken, quiet = quiet, enabled = enabled, critical = critical, fill = fill, touch = true, strong = strong, markGold = markGold, onClick = onClick)

/**
 * Inbox autopilot, slice 6b-3: "Time to chase" in Needs you — each Waiting for item made from an email whose chase day
 * has come: who, what, which account and since when, with **Chase** (an editor that opens holding Navilife's short
 * chase, his to change; it goes from that account, in the email's thread, only when he taps Send, at the server's next
 * check, Undo on the bar stops it), **Got it** (off Waiting for) and **Not yet** (chase again in 3 days, nothing sent).
 * A chase that didn't send comes back with his words and why. Tapping the header folds the rows in and out (expand
 * spring; reduced motion: cross-fade).
 */
@Composable
internal fun MailChaseSection(
    card: MailChaseCard, core: MekaCore, undo: (String, (suspend () -> Unit)?) -> Unit, taps: MailTaps,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberMekaHaptics()
    val scope = rememberCoroutineScope()
    var open by rememberSaveable { mutableStateOf(true) }
    val reduced = Meka.reducedMotion
    // Taps feel instant, slice 20: an answer that takes the row away does so in this frame.
    fun gone(id: String, what: String, work: suspend () -> String) = taps.answer(id, what, { core.undoMailChase() }, work)
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised).lightCardEdge(RoundedCornerShape(MekaRadius.m))
            .padding(MekaSpace.m).testTag("mail-chases"),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = MekaSpace.touch).clickable(role = Role.Button) { haptics.tick(); open = !open }
                .semantics(mergeDescendants = true) { contentDescription = "${card.title}. ${card.headline}" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                SectionLabel(card.title)
                AnimatedContent(card.headline, transitionSpec = { fadeIn(MekaMotion.appear(reduced)) togetherWith fadeOut() }, label = "mail-chases-headline") {
                    Text(it, style = MekaType.body, color = Meka.colors.textPrimary)
                }
            }
        }
        AnimatedVisibility(open, enter = unfold(), exit = fold()) {
            Column(Modifier.padding(top = MekaSpace.xs).animateContentSize(MekaMotion.expand(reduced)), verticalArrangement = Arrangement.spacedBy(MekaSpace.m)) {
                card.rows.forEach { row ->
                    androidx.compose.runtime.key(row.id) {
                        MailChaseRowView(
                            row,
                            onGot = { haptics.medium(); gone(row.id, MailChaseRules.GOT_IT) { core.gotMailChase(row.id) } },
                            onNotYet = { haptics.light(); gone(row.id, MailChaseRules.NOT_YET) { core.notYetMailChase(row.id) } },
                            onDraft = { core.draftMailChase(row.id) },
                            onSend = { text, sent ->
                                haptics.medium()
                                scope.launch {
                                    val said = runCatching { core.chaseMailItem(row.id, text) }.getOrNull() ?: return@launch
                                    if (MailNeedsRules.replyProblem(text) != null) return@launch
                                    sent()
                                    undo(said) { runCatching { core.undoMailChase() } }
                                }
                            },
                        )
                    }
                }
                card.moreLine?.let { Text(needsShown(it), style = MekaType.itemMeta, color = Meka.colors.textTertiary) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MailChaseRowView(
    row: MailChaseRow, onGot: () -> Unit, onNotYet: () -> Unit, onDraft: suspend () -> MailDraft, onSend: (String, () -> Unit) -> Unit,
) {
    val reduced = Meka.reducedMotion
    val haptics = rememberMekaHaptics()
    val scope = rememberCoroutineScope()
    // A chase that didn't send opens again with his words.
    var chasing by rememberSaveable(row.id, row.notice) { mutableStateOf(row.notice != null) }
    var text by rememberSaveable(row.id, row.draft) { mutableStateOf(row.draft) }
    // Follow-up radar, slice 5: the AI's last chase (never written over his own words) and the line under the editor.
    var lastDraft by rememberSaveable(row.id) { mutableStateOf<String?>(null) }
    var draftLine by rememberSaveable(row.id) { mutableStateOf<String?>(null) }
    var drafting by remember { mutableStateOf(false) }
    fun draft() {
        if (drafting || !MailChaseDraftRules.canDraft(text, row.draft, lastDraft)) return
        drafting = true
        draftLine = MailChaseDraftRules.DRAFTING
        scope.launch {
            val d = runCatching { onDraft() }.getOrNull()
            drafting = false
            // Only if the editor still holds what was there: a word he typed meanwhile wins.
            if (d?.text != null && MailChaseDraftRules.canDraft(text, row.draft, lastDraft)) { text = d.text!!; lastDraft = d.text }
            draftLine = d?.line ?: MailChaseDraftRules.UNUSABLE_LINE
        }
    }
    Column(Modifier.fillMaxWidth().testTag("mail-chase-${row.id}"), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
        Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = row.spoken }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                Text(row.from, style = MekaType.body, color = Meka.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false))
                if (row.business) {
                    Text(
                        MailNeedsRules.BUSINESS_CHIP, style = MekaType.itemMeta, color = Meka.colors.accent,
                        modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.surface)
                            .padding(horizontal = MekaSpace.xs, vertical = MekaSpace.xxs),
                    )
                }
            }
            Text(row.title, style = MekaType.body, color = Meka.colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(needsShown(row.line), style = MekaType.itemMeta, color = Meka.colors.textTertiary)
            row.notice?.let { Text(needsShown(it), style = MekaType.itemMeta, color = Meka.colors.critical) }
        }
        // Chase unfolds the editor, already holding the chase (expand spring; reduced motion: cross-fade).
        AnimatedVisibility(chasing, enter = unfold(), exit = fold()) {
            val problem = MailNeedsRules.replyProblem(text)
            Column(
                Modifier.fillMaxWidth().padding(top = MekaSpace.xs).animateContentSize(MekaMotion.expand(reduced)),
                verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
            ) {
                androidx.compose.foundation.layout.Box(
                    Modifier.fillMaxWidth().heightIn(min = 96.dp).clip(RoundedCornerShape(MekaRadius.s)).background(Meka.colors.surface)
                        .padding(MekaSpace.xs),
                ) {
                    if (text.isEmpty()) Text(MailNeedsRules.REPLY_HINT, style = MekaType.body, color = Meka.colors.textTertiary)
                    BasicTextField(
                        value = text, onValueChange = { text = it },
                        textStyle = MekaType.body.copy(color = Meka.colors.textPrimary),
                        cursorBrush = SolidColor(Meka.colors.accent),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth().testTag("mail-chase-text-${row.id}").semantics { contentDescription = "Chase ${row.from}" },
                    )
                }
                Text(needsShown(row.replyLine), style = MekaType.itemMeta, color = Meka.colors.textTertiary)
                // The AI's line cross-fades in under the editor (reduced motion: the plain fade).
                AnimatedContent(draftLine, transitionSpec = { fadeIn(MekaMotion.appear(reduced)) togetherWith fadeOut() }, label = "mail-chase-draft-line") { line ->
                    if (line != null) Text(needsShown(line), style = MekaType.itemMeta, color = Meka.colors.textSecondary, modifier = Modifier.testTag("mail-chase-draft-line"))
                }
                if (problem == MailNeedsRules.REPLY_TOO_LONG) Text(problem, style = MekaType.itemMeta, color = Meka.colors.critical)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                    MailCardPill(
                        MailNeedsRules.SEND, enabled = problem == null && !drafting,
                        spoken = "Send this chase to ${row.from} now", onClick = { onSend(text) { chasing = false; lastDraft = null; draftLine = null } },
                    )
                    if (MailChaseDraftRules.canDraft(text, row.draft, lastDraft)) {
                        MailCardPill(
                            if (drafting) MailChaseDraftRules.DRAFTING else MailChaseDraftRules.label(text, lastDraft), quiet = true, enabled = !drafting,
                            spoken = "Let Navilife write the chase to ${row.from} from your email; nothing is sent",
                            onClick = { haptics.light(); draft() },
                        )
                    }
                    MailCardPill(MailNeedsRules.CANCEL, quiet = true, spoken = "Close the chase without sending", onClick = { chasing = false })
                }
            }
        }
        FlowRow(
            Modifier.padding(top = MekaSpace.xxs),
            horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs),
        ) {
            if (!chasing) MailCardPill(
                MailChaseRules.CHASE, spoken = "Chase ${row.from} by email; Navilife drafts it, nothing is sent until you tap Send",
                // Opening a fresh chase asks the AI once for one written from the email; the plain one shows meanwhile.
                onClick = { chasing = true; if (MailChaseDraftRules.autoDraft(row) && lastDraft == null) draft() },
            )
            MailCardPill(MailChaseRules.GOT_IT, spoken = "Got it: ${row.title} arrived, off Waiting for", onClick = onGot)
            MailCardPill(MailChaseRules.NOT_YET, quiet = true, spoken = "Not yet: chase ${row.from} again in 3 days", onClick = onNotYet)
        }
    }
}

/**
 * Promises, receipts and renewals from email, slice 1: "Renewals from your mail" in Needs you — each renewal the server
 * read from a renewal email (who, when it renews, the price and how often, the kind, the account and the email's
 * subject), with **Add** (onto Lists → Renewals; Undo on the bar takes it off) and **Not needed** (gone on both apps;
 * Undo brings it back). Nothing reaches the radar without Add. Slice 2: promises made to him share the card ("Waiting
 * for: Signed contract · by Fri 16 Oct"); their Add puts a Waiting for item on, chased the day after. Tapping the header folds the rows in and out (expand
 * spring; reduced motion: cross-fade); an answered row leaves on the same fold.
 */
@Composable
internal fun MailFindSection(
    card: MailFindCard, core: MekaCore, undo: (String, (suspend () -> Unit)?) -> Unit, taps: MailTaps,
    modifier: Modifier = Modifier,
    /** Inside the Renewals box: the box's head names it, so the card's own title is left off (walk-through A15). */
    boxed: Boolean = false,
) {
    val haptics = rememberMekaHaptics()
    val scope = rememberCoroutineScope()
    var open by rememberSaveable { mutableStateOf(true) }
    val reduced = Meka.reducedMotion
    fun answer(action: suspend () -> String) {
        scope.launch {
            val said = runCatching { action() }.getOrNull() ?: return@launch
            undo(said) { runCatching { core.undoMailFind() } }
        }
    }
    // Taps feel instant, slice 20: an answer that takes the row away does so in this frame.
    fun gone(id: String, what: String, work: suspend () -> String) = taps.answer(id, what, { core.undoMailFind() }, work)
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised).lightCardEdge(RoundedCornerShape(MekaRadius.m))
            .padding(MekaSpace.m).testTag("mail-finds"),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = MekaSpace.touch).clickable(role = Role.Button) { haptics.tick(); open = !open }
                .semantics(mergeDescendants = true) { contentDescription = "${card.title}. ${card.headline}" },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                os.meka.core.domain.NeedsYouGroupRules.cardTitle(card.title, boxed)?.let { SectionLabel(it) }
                AnimatedContent(card.headline, transitionSpec = { fadeIn(MekaMotion.appear(reduced)) togetherWith fadeOut() }, label = "mail-finds-headline") {
                    // Walk-through 2026-12-06 A13 (g1b 6): in its box the line is the box's lead, in the ten-minute
                    // strip's type, not the body size that stood out beside the thin mail rows on the open Fold.
                    // Week 9 A13 (g01 14): it wraps at its dot, never "… · nothing goes / on until you tap".
                    if (boxed) os.meka.android.designsystem.DotListText(it, style = MekaType.caption, color = Meka.colors.textSecondary, glue = ::needsShown, spoken = false)
                    else Text(it, style = MekaType.body, color = Meka.colors.textPrimary)
                }
            }
        }
        AnimatedVisibility(open, enter = unfold(), exit = fold()) {
            Column(Modifier.padding(top = MekaSpace.xs).animateContentSize(MekaMotion.expand(reduced)), verticalArrangement = Arrangement.spacedBy(MekaSpace.m)) {
                card.rows.forEach { row ->
                    androidx.compose.runtime.key(row.id) {
                        MailFindRowView(
                            row,
                            thin = boxed,
                            onAdd = { haptics.medium(); gone(row.id, row.addLabel) { core.addMailFind(row.id) } },
                            onNotNeeded = { haptics.light(); gone(row.id, row.notNeededLabel) { core.notNeededMailFind(row.id) } },
                            onWait = { days -> haptics.tick(); answer { core.setFollowUpWait(row.id, days) } },
                        )
                    }
                }
                card.moreLine?.let { Text(needsShown(it), style = MekaType.itemMeta, color = Meka.colors.textTertiary) }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MailFindRowView(
    row: MailFindRow,
    /**
     * Walk-through 2026-12-06 A13 (g1b 6): inside the Renewals box a renewal reads in the thin mail rows' type (who in
     * the strong caption, when and how much in the caption, where it came from in the micro size), so the renewals
     * under Mail to answer on the open Fold no longer stand out in the bigger body type. Out of the box it keeps the card's.
     */
    thin: Boolean = false,
    onAdd: () -> Unit, onNotNeeded: () -> Unit, onWait: (Int) -> Unit,
) {
    // Follow-up radar, slice 3: "Wait 3 days ▾" unfolds the chips for how long he waits for this person's replies.
    var waitOpen by rememberSaveable(row.id) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().testTag("mail-find-${row.id}"), verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs)) {
        Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = row.spoken }) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                Text(row.title, style = if (thin) MekaType.captionStrong else MekaType.body, color = Meka.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false).testTag("mail-find-title-${row.id}"))
                if (row.business) {
                    Text(
                        MailNeedsRules.BUSINESS_CHIP, style = MekaType.itemMeta, color = Meka.colors.accent,
                        modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.surface)
                            .padding(horizontal = MekaSpace.xs, vertical = MekaSpace.xxs),
                    )
                }
            }
            // Week 9 A13 (g01 14): a booking's "Sat 14 Nov 07:40 · / ref ABC123" and a renewal's "£10.99 / a month" wrap
            // at a dot and drop it instead.
            os.meka.android.designsystem.DotListText(row.line, style = if (thin) MekaType.caption else MekaType.body, color = Meka.colors.textSecondary,
                glue = ::needsShown, spoken = false, textModifier = Modifier.testTag("mail-find-line-${row.id}"))
            Text(row.from, style = if (thin) MekaType.micro else MekaType.itemMeta, color = Meka.colors.textTertiary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        FlowRow(
            Modifier.padding(top = MekaSpace.xxs),
            horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs),
        ) {
            // Walk-through 2026-12-06 A15: Add in the strong ink; the page's one gold is a group's lead.
            MailCardPill(row.addLabel, spoken = row.addSpoken, strong = !os.meka.core.domain.NeedsYouPageGold.RENEWAL_ADD_IS_GOLD, onClick = onAdd)
            MailCardPill(row.notNeededLabel, spoken = row.notNeededSpoken, quiet = true, onClick = onNotNeeded)
            row.waitPill?.let { pill ->
                MailCardPill(pill, spoken = row.waitSpoken ?: pill, quiet = true, onClick = { waitOpen = !waitOpen })
            }
        }
        AnimatedVisibility(waitOpen && row.waits.isNotEmpty(), enter = unfold(), exit = fold()) {
            Column(Modifier.padding(top = MekaSpace.xs).testTag("mail-find-wait-${row.id}"), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                row.waitHeading?.let { Text(needsShown(it), style = MekaType.itemMeta, color = Meka.colors.textTertiary) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                    row.waits.forEach { c ->
                        MailCardPill(c.label, spoken = c.spoken, quiet = !c.chosen, onClick = { waitOpen = false; if (!c.chosen) onWait(c.days) })
                    }
                }
            }
        }
    }
}

/** Week 9 A15 slice 2: the colour of an opened mail row's line to read ([MailRowActionRules.infoInk]); never gold. */
@Composable
internal fun mailInfoColor(line: MailInfoLine): androidx.compose.ui.graphics.Color = when (MailRowActionRules.infoInk(line)) {
    MailAnswerInk.GOLD -> Meka.colors.accent
    MailAnswerInk.STRONG -> Meka.colors.textPrimary
    MailAnswerInk.CRITICAL -> Meka.colors.critical
    MailAnswerInk.QUIET -> Meka.colors.textSecondary
}

/** Week 9 A15 slice 2: marks an opened row's line to read for the screen tests' gold count (LitGold). */
internal fun Modifier.mailInfoMark(line: MailInfoLine): Modifier =
    semantics { litGold = MailRowActionRules.infoInk(line) == MailAnswerInk.GOLD }
