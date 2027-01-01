package os.meka.android.mail

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import os.meka.android.designsystem.MotionMath
import os.meka.android.designsystem.SmallPill
import os.meka.android.designsystem.TouchPill
import os.meka.android.designsystem.UndoPill
import os.meka.android.designsystem.DotListText
import os.meka.android.designsystem.footFade
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.SkeletonRows
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.designsystem.sharedTitleInPane
import os.meka.android.designsystem.lightCardEdge
import os.meka.android.shell.MoreItem
import os.meka.android.shell.SharedMotion
import os.meka.core.domain.FollowUpWaitRow
import os.meka.core.domain.FollowUpWaitsPanel
import os.meka.core.domain.FollowUpWaitsRules
import os.meka.core.domain.LifeAuditReview
import os.meka.core.domain.LifeAuditReviewLine
import os.meka.core.domain.LifeAuditReviewRules
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.MailAccountRow
import os.meka.core.domain.MailConnect
import os.meka.core.domain.MailBacklogRules
import os.meka.core.domain.MailAccountRules
import os.meka.core.domain.MailAutoDraftRules
import os.meka.core.domain.MailAccountsView
import os.meka.core.domain.MailPageGold
import os.meka.core.domain.MailPageRules
import os.meka.android.ask.LifePageHeader
import os.meka.android.ask.litGold
import os.meka.core.domain.MailAutopilotPanel
import os.meka.core.domain.MailAutopilotPanelRules
import os.meka.core.domain.MailTidyRow
import os.meka.core.domain.MailSenderPanelRules
import os.meka.core.domain.MailSenderRow
import os.meka.core.domain.MailRuleRow
import os.meka.core.domain.MailLabel
import os.meka.core.domain.MailMomentTime
import os.meka.core.domain.MailChoiceRules
import os.meka.core.domain.NotifyChoiceRow
import os.meka.core.domain.NotifyChoiceSheet
import os.meka.android.notify.NotifyChoiceRowView
import os.meka.android.notify.NotifyChoiceSaidRow
import os.meka.android.notify.NotifyChoiceSheetView
import os.meka.core.domain.MailLabelChoiceRules
import os.meka.core.domain.MeetingPrepLead
import os.meka.core.domain.MailWarrantyLevel
import os.meka.core.facade.ConnectStart
import os.meka.core.facade.MekaCore

/**
 * Mail (Inbox autopilot, slice 1): the connected mail accounts with their labels, and Connect Gmail / Connect
 * Outlook. Connecting opens the provider's own sign-in page in the browser; MEKA never sees the password and the
 * server keeps the sign-in encrypted. The list refreshes whenever MEKA comes back to the foreground, so it updates as
 * soon as Meka returns from the browser. Reading and tidying come in the next slices.
 *
 * Slice 1b: an account whose Google sign-in ends within the day says so (the strong ink) with Reconnect; **Disconnect** on each
 * account unfolds a question in place (expand spring, tick haptic) and Disconnect there (medium haptic) makes the server
 * forget the sign-in; the row leaves and the note says where to remove MEKA at the provider too. Reduced motion: fades.
 *
 * Slice 3b-2: **Autopilot** on top (its line and Turn off / Turn on; medium haptic, the line cross-fades), and under each
 * account its tidies (time, what moved, the label) with **Undo** (light haptic); an asked Undo cross-fades to "Putting
 * back at the next check…" and then the server's "Put back 6 emails in the inbox". The tidies unfold with the card's
 * size spring; reduced motion: no spring, fades only.
 *
 * Week 8, A15 (core [MailPageRules]): the page's help is behind the title's ⓘ, unfolding on the expand spring (tick haptic;
 * reduced motion: a fade); the page opens on what stands and what he can set.
 */
@Composable
fun MailPane(core: MekaCore, onClose: () -> Unit) {
    // null: loading; Result.failure: couldn't reach the server.
    var view by remember { mutableStateOf<Result<MailAccountsView>?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    // What the last tap did, and whose card says it (MailChoiceRules' keys; null: the page's foot; week 8, A13).
    var note by remember { mutableStateOf<String?>(null) }
    var noteAt by remember { mutableStateOf<String?>(null) }
    fun say(line: String?, at: String? = null) { note = line; noteAt = at }
    var reload by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val haptics = rememberMekaHaptics()
    // Slice 7: when the ten-minute inbox comes (synced).
    var momentTime by remember { mutableStateOf<MailMomentTime?>(null) }
    LaunchedEffect(Unit) { momentTime = runCatching { core.mailMomentTime() }.getOrNull() }
    // Meeting prep, slice 2: how early the prep comes before a meeting, or Off (synced).
    var prepLead by remember { mutableStateOf<MeetingPrepLead?>(null) }
    LaunchedEffect(Unit) { prepLead = runCatching { core.meetingPrepLeadSetting() }.getOrNull() }
    // Slice 3f: the lowest order price that puts a warranty's end on Renewals (synced).
    var warranty by remember { mutableStateOf<MailWarrantyLevel?>(null) }
    LaunchedEffect(Unit) { warranty = runCatching { core.mailWarranty() }.getOrNull() }
    // Follow-up radar, slice 4: the people he set his own chase wait for (synced).
    var waits by remember { mutableStateOf<FollowUpWaitsPanel?>(null) }
    var waitUndo by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { waits = runCatching { core.followUpWaitsPanel() }.getOrNull() }
    // Life audit, slice 2: the review, counted from the synced data once the accounts are listed (on demand: Review).
    var audit by remember { mutableStateOf<LifeAuditReview?>(null) }
    var auditOpen by rememberSaveable { mutableStateOf(false) }
    var infoOpen by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(reload) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            view = core.mailAccounts()?.let { Result.success(it) } ?: Result.failure(IllegalStateException())
            audit = runCatching { core.lifeAuditReview() }.getOrNull()
        }
    }

    fun connect(provider: String, connectNote: String) = scope.launch {
        haptics.light()
        message = null
        say(connectNote)
        when (val r = core.startConnect(provider)) {
            is ConnectStart.OpenBrowser -> runCatching { uri.openUri(r.url) }.onFailure { message = "Couldn't open the browser." }
            ConnectStart.NotSetUp -> message = "Mail isn't set up on your server yet. Finish the registration steps, then try again."
            is ConnectStart.Failed -> message = r.reason
        }
    }

    fun disconnect(row: MailAccountRow, deleteData: Boolean = false) = scope.launch {
        haptics.medium()
        message = null
        val now = if (deleteData) core.disconnectMailAndDeleteData(row.provider, row.email) else core.disconnectMail(row.provider, row.email)
        if (now == null) message = MailAccountRules.DISCONNECT_FAILED
        else {
            view = Result.success(now)
            say(if (deleteData) MailAccountRules.deletedLine(row.provider, row.email) else MailAccountRules.disconnectedLine(row.provider, row.email))
        }
    }

    fun relabel(row: MailAccountRow, label: MailLabel) = scope.launch {
        haptics.tick()
        message = null
        val now = core.setMailLabel(row.provider, row.email, label)
        if (now == null) message = MailAccountRules.OFFLINE
        else { view = Result.success(now); say(MailAccountRules.labelledLine(label)) }
    }

    fun switchAutopilot(on: Boolean) = scope.launch {
        haptics.medium()
        message = null
        val r = core.setMailAutopilot(on)
        say(r.line, MailChoiceRules.AUTOPILOT)
        val now = r.view
        if (now != null) view = Result.success(now) else reload++
    }

    // Inbox fixes, slice 5: "Mark tidied mail as read" (synced; the server follows it from its next check).
    fun switchMarkRead(on: Boolean) = scope.launch {
        haptics.tick()
        message = null
        val r = core.setMailMarkRead(on)
        say(r.line, MailChoiceRules.MARK_READ)
        val now = r.view
        if (now != null) view = Result.success(now) else reload++
    }

    // Read the full email, slice 3: "Mark an email read when I open it" (synced; the server follows it as it reads one).
    fun switchReaderRead(on: Boolean) = scope.launch {
        haptics.tick()
        message = null
        val r = core.setMailReaderMarksRead(on)
        say(r.line, MailChoiceRules.READER_READ)
        val now = r.view
        if (now != null) view = Result.success(now) else reload++
    }

    fun setMoment(time: MailMomentTime) = scope.launch {
        // The choice sheet gives its own tick haptic.
        message = null
        say(core.setMailMomentTime(time), MailChoiceRules.MOMENT)
        momentTime = time
    }

    fun setPrepLead(lead: MeetingPrepLead) = scope.launch {
        // The choice sheet gives its own tick haptic.
        message = null
        say(core.setMeetingPrepLead(lead), MailChoiceRules.PREP)
        prepLead = lead
    }

    fun setWarranty(level: MailWarrantyLevel) = scope.launch {
        // The choice sheet gives its own tick haptic.
        message = null
        say(core.setMailWarranty(level), MailChoiceRules.WARRANTY)
        warranty = level
    }

    fun changeWait(id: String, days: Int) = scope.launch {
        haptics.tick()
        message = null
        say(core.changeFollowUpWait(id, days), MailChoiceRules.WAITS)
        waitUndo = true
        waits = runCatching { core.followUpWaitsPanel() }.getOrNull()
    }

    fun setUsualWait(days: Int) = scope.launch {
        // The choice sheet gives its own tick haptic.
        message = null
        say(core.setUsualFollowUpWait(days), MailChoiceRules.WAITS)
        waitUndo = true
        waits = runCatching { core.followUpWaitsPanel() }.getOrNull()
    }

    fun undoWait() = scope.launch {
        haptics.light()
        waitUndo = false
        core.undoFollowUpWaitChange()?.let { say(it, MailChoiceRules.WAITS) }
        waits = runCatching { core.followUpWaitsPanel() }.getOrNull()
    }

    fun unsubscribe(id: String) = scope.launch {
        haptics.medium()
        message = null
        val r = core.unsubscribeMailSender(id)
        say(r.line)
        val now = r.view
        if (now != null) view = Result.success(now) else reload++
    }

    // Completeness: Keep in inbox / Let Autopilot decide on one sender (synced; the server follows it from its next check).
    fun setRule(id: String, rule: String) = scope.launch {
        haptics.tick()
        message = null
        val r = core.setMailSenderRule(id, rule)
        say(r.line)
        val now = r.view
        if (now != null) view = Result.success(now) else reload++
    }

    // Slice 8b: Approve / Cancel on an account's backlog clean-up (synced; the server applies it from its next check).
    fun approveBacklog(id: String, approve: Boolean) = scope.launch {
        if (approve) haptics.medium() else haptics.light()
        message = null
        val r = if (approve) core.approveMailBacklog(id) else core.unapproveMailBacklog(id)
        say(r.line)
        val now = r.view
        if (now != null) view = Result.success(now) else reload++
    }

    fun undoTidy(id: String) = scope.launch {
        haptics.light()
        message = null
        val r = core.undoMailTidy(id)
        say(r.line)
        val now = r.view
        if (now != null) view = Result.success(now) else reload++
    }

    Column(
        // Found and fixing A10: the gutter's foot was outside the scroll, so the last card was cut flat; now the rows fade
        // out at the foot and the end scrolls clear of it.
        Modifier.fillMaxSize().padding(start = MekaSpace.gutter, top = MekaSpace.gutter, end = MekaSpace.gutter).footFade()
            .verticalScroll(rememberScrollState()).padding(bottom = MekaSpace.gutter + MotionMath.FOOT_FADE_DP.dp),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        // Walk-through 2026-12-06 A15: Mail keeps one gold, its lead (MailPageGold); Close reads in the strong ink.
        // Found and fixing week 8, A13 (g7a 8): Refresh stood as bare small text far under the last card; it sits at the
        // top beside Close, where every state of the page shows it.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Close", style = MekaType.itemMeta, color = if (MailPageGold.CLOSE_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary,
                modifier = Modifier.clickable(role = Role.Button) { onClose() }.semantics { litGold = MailPageGold.CLOSE_IS_GOLD }.minTouch())
            TouchPill(MAIL_REFRESH, Meka.colors.surfaceRaised, Meka.colors.textPrimary,
                modifier = Modifier.semantics { litGold = MailPageGold.REFRESH_IS_GOLD }) { haptics.tick(); reload++ }
        }
        // Week 8, A15 (g7a 12): the page opened on a paragraph of help; it is all behind the title's ⓘ (MailPageRules).
        LifePageHeader(
            MailAccountRules.TITLE, MailPageRules.info(view?.getOrNull()), infoOpen,
            titleModifier = Modifier.sharedTitleInPane(SharedMotion.paneKey(MoreItem.MAIL)),
            onInfo = { haptics.tick(); infoOpen = !infoOpen }, onAdd = null,
        )

        val current = view
        when {
            current == null -> SkeletonRows(count = 2, rowHeight = 72.dp)
            // Week 9, A7 (g02 5): not a loose red sentence: one card with its line and Try again, the page's one gold.
            current.isFailure -> OfflineMailCard(Modifier.appear(rememberAppearance(0))) { haptics.tick(); reload++ }
            else -> {
                val v = current.getOrThrow()
                // Found and fixing week 5, A13: with nothing connected, the line and its two buttons are one card.
                v.emptyLine?.let { line -> EmptyMailCard(line, v, Modifier.appear(rememberAppearance(0))) { connect(it.provider, it.note) } }
                // Drafted replies, slice 2: "3 emails need a reply · 2 drafted", or "No emails waiting on you ✓"
                // (walk-through A16: not over the life audit's own "Nothing needs you from 60 days of mail ✓").
                MailAutoDraftRules.shownLine(v.repliesLine, audit?.summary?.takeIf { v.rows.isNotEmpty() })?.let { line ->
                    Crossfade(line, animationSpec = MekaMotion.appear(Meka.reducedMotion), label = "mail-replies") { t ->
                        Text(LoneWordGlue.kept(t), style = MekaType.itemMeta,
                            color = if (MailAutoDraftRules.calm(t)) Meka.colors.textSecondary else Meka.colors.textPrimary,
                            modifier = Modifier.appear(rememberAppearance(0)))
                    }
                }
                // Life audit, slice 2: what 60 days of mail turned up, as one review.
                if (v.rows.isNotEmpty()) audit?.let { a ->
                    LifeAuditCard(a, auditOpen, Modifier.appear(rememberAppearance(0))) {
                        haptics.tick()
                        auditOpen = !auditOpen
                    }
                }
                // Walk-through week 5, A17 (mail finding g2b 12): the three switches are rows opening On · Off sheets.
                v.autopilot?.let { p ->
                    MailChoiceRules.SWITCHES.forEach { key ->
                        androidx.compose.runtime.key(key) {
                            MailSwitchSetting(key, p, MailChoiceRules.saidUnder(key, note, noteAt, MailChoiceRules.switchUnder(key, p)), Modifier.appear(rememberAppearance(0))) { on ->
                                when (key) {
                                    MailChoiceRules.AUTOPILOT -> switchAutopilot(on)
                                    MailChoiceRules.MARK_READ -> switchMarkRead(on)
                                    else -> switchReaderRead(on)
                                }
                            }
                        }
                    }
                }
                if (v.autopilot != null) momentTime?.let { t ->
                    MailChoiceSetting(MailChoiceRules.momentRow(t), MailChoiceRules.momentSheet(t),
                        MailChoiceRules.saidUnder(MailChoiceRules.MOMENT, note, noteAt), Modifier.appear(rememberAppearance(0))) { n ->
                        MailChoiceRules.moment(n)?.takeIf { it != t }?.let { setMoment(it) }
                    }
                }
                if (v.autopilot != null) warranty?.let { w ->
                    MailChoiceSetting(MailChoiceRules.warrantyRow(w), MailChoiceRules.warrantySheet(w),
                        MailChoiceRules.saidUnder(MailChoiceRules.WARRANTY, note, noteAt), Modifier.appear(rememberAppearance(0))) { n ->
                        MailChoiceRules.warranty(n)?.takeIf { it != w }?.let { setWarranty(it) }
                    }
                }
                if (v.autopilot != null) waits?.let { p ->
                    WaitsCard(p, MailChoiceRules.saidUnder(MailChoiceRules.WAITS, note, noteAt), waitUndo, Modifier.appear(rememberAppearance(0)),
                        onPick = { id, d -> changeWait(id, d) }, onUsual = { d -> setUsualWait(d) }, onUndo = { undoWait() })
                }
                // Meeting prep, slice 2: works from the calendar alone, so it shows whether or not mail is connected.
                prepLead?.let { l ->
                    MailChoiceSetting(MailChoiceRules.prepRow(l), MailChoiceRules.prepSheet(l),
                        MailChoiceRules.saidUnder(MailChoiceRules.PREP, note, noteAt), Modifier.appear(rememberAppearance(0))) { n ->
                        MailChoiceRules.prep(n)?.takeIf { it != l }?.let { setPrepLead(it) }
                    }
                }
                v.rows.forEachIndexed { i, row ->
                    MailAccountCard(
                        row, Modifier.appear(rememberAppearance(i + 1)),
                        reconnectGold = MailPageGold.reconnectIsGold(v, i), approveGold = MailPageGold.approveIsGold(v, i),
                        onReconnect = { v.connects.firstOrNull { it.provider == row.provider }?.let { connect(it.provider, it.note) } },
                        onLabel = { relabel(row, it) },
                        onDisconnect = { disconnect(row) },
                        onDeleteData = { disconnect(row, deleteData = true) },
                        onUndo = { undoTidy(it) },
                        onUnsubscribe = { unsubscribe(it) },
                        onRule = { id, rule -> setRule(id, rule) },
                        onApprove = { id, yes -> approveBacklog(id, yes) },
                    )
                }
                // Inbox fixes, slice 5: every sender with his own rule, once, under the accounts.
                RulesCard(v, Modifier.appear(rememberAppearance(v.rows.size + 1))) { id, sets -> setRule(id, sets) }
                // Week 9 A11 (g02 7): "Still to connect…" and the Connect pills are one raised card, not loose under the
                // accounts (`MailAccountRules.connectCardShown`); with nothing connected the empty card holds the buttons.
                if (MailAccountRules.connectCardShown(v)) {
                    Spacer(Modifier.height(MekaSpace.xs))
                    StillToConnectCard(v, Modifier.appear(rememberAppearance(v.rows.size + 2))) { connect(it.provider, it.note) }
                }
            }
        }
        // Week 8, A13: what an account's tap did, or why it couldn't, is a card at the foot, not loose lines.
        MailFootCard(MailChoiceRules.saidAtFoot(note, noteAt), message)
    }
}

/** Mail's Refresh beside Close, for the screen test too. */
internal const val MAIL_REFRESH = "Refresh"

/** The tag on the foot card saying what the last account tap did (week 8, A13). */
internal const val MAIL_FOOT_TAG = "mail-foot"

/** What the last tap on an account did ([said], cross-fading) and why one couldn't ([problem]); nothing while both are. */
@Composable
private fun MailFootCard(said: String?, problem: String?) {
    val reduced = Meka.reducedMotion
    if (said == null && problem == null) return
    val shape = RoundedCornerShape(MekaRadius.m)
    Column(
        Modifier.appear(rememberAppearance(0)).fillMaxWidth().clip(shape).background(Meka.colors.surface).lightCardEdge(shape)
            .animateContentSize(MekaMotion.expand(reduced)).testTag(MAIL_FOOT_TAG).padding(MekaSpace.m),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
    ) {
        if (said != null) Crossfade(said, animationSpec = MekaMotion.appear(reduced), label = "mail-note") { n ->
            Text(LoneWordGlue.kept(n), style = MekaType.itemMeta, color = Meka.colors.textSecondary)
        }
        problem?.let { Text(LoneWordGlue.kept(it), style = MekaType.itemMeta, color = Meka.colors.critical) }
    }
}

/** One account: its label and provider, the address, its state, Reconnect when the sign-in ended, and the Label row. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MailAccountCard(
    row: MailAccountRow, modifier: Modifier, onReconnect: () -> Unit, onLabel: (MailLabel) -> Unit, onDisconnect: () -> Unit,
    onUndo: (String) -> Unit, onUnsubscribe: (String) -> Unit = {}, onApprove: (String, Boolean) -> Unit = { _, _ -> },
    onRule: (String, String) -> Unit = { _, _ -> }, onDeleteData: () -> Unit = {},
    reconnectGold: Boolean = false, approveGold: Boolean = false,
) {
    val haptics = rememberMekaHaptics()
    val reduced = Meka.reducedMotion
    var asking by rememberSaveable(row.provider, row.email) { mutableStateOf(false) }
    var allSenders by rememberSaveable(row.provider, row.email, "senders") { mutableStateOf(false) }
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised).lightCardEdge(RoundedCornerShape(MekaRadius.m))
            .animateContentSize(MekaMotion.expand(reduced)).padding(MekaSpace.m),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Crossfade(row.title, animationSpec = MekaMotion.appear(Meka.reducedMotion), label = "mail-title") {
                    Text(it, style = MekaType.body, color = Meka.colors.textPrimary)
                }
                Text(row.email, style = MekaType.caption, color = Meka.colors.textSecondary)
            }
            if (row.needsReconnect) {
                // Walk-through 2026-12-06 A15: gold only as the page's lead (the first ended sign-in), else the strong ink.
                TouchPill("Reconnect", if (reconnectGold) Meka.colors.accent else Meka.colors.surface,
                    if (reconnectGold) Meka.colors.onAccent else Meka.colors.textPrimary,
                    Modifier.padding(start = MekaSpace.xs).semantics { litGold = reconnectGold }, onClick = onReconnect)
            }
        }
        Crossfade(row.line, animationSpec = MekaMotion.appear(Meka.reducedMotion), label = "mail-line") {
            Text(LoneWordGlue.kept(it), style = MekaType.caption, color = when {
                row.ending -> Meka.colors.textPrimary
                row.needsReconnect -> Meka.colors.critical
                else -> Meka.colors.textTertiary
            })
        }
        // Slice 2a: what the rules made of the inbox; it fades in once the server has sorted the account.
        AnimatedVisibility(
            row.sortedLine != null,
            enter = if (reduced) fadeIn(MekaMotion.appear(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false)),
            exit = if (reduced) fadeOut(MekaMotion.appear(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false)),
        ) {
            Crossfade(row.sortedLine.orEmpty(), animationSpec = MekaMotion.appear(reduced), label = "mail-sorted") {
                Text(LoneWordGlue.kept(it), style = MekaType.caption, color = Meka.colors.textSecondary)
            }
        }
        // Slice 3a: Autopilot's dry run, what it would tidy (nothing moves yet); unfolds the same way.
        AnimatedVisibility(
            row.tidyLine != null,
            enter = if (reduced) fadeIn(MekaMotion.appear(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false)),
            exit = if (reduced) fadeOut(MekaMotion.appear(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false)),
        ) {
            Crossfade(row.tidyLine.orEmpty(), animationSpec = MekaMotion.appear(reduced), label = "mail-tidy") {
                Text(LoneWordGlue.kept(it), style = MekaType.caption, color = Meka.colors.textTertiary)
            }
        }
        // Slice 3b-2: what Autopilot tidied here, newest first, each with Undo.
        row.tidies.forEach { t -> TidyLine(t) { onUndo(t.id) } }
        // Slice 5a: who sends the newsletters and promos, each with Unsubscribe (Navilife does it at its next check).
        row.sendersLine?.let { line ->
            Text(MailSenderPanelRules.TITLE, style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.padding(top = MekaSpace.xs))
            Text(line, style = MekaType.caption, color = Meka.colors.textTertiary)
            val shown = if (allSenders) row.senders else row.senders.take(SENDERS_FOLDED)
            shown.forEach { s -> SenderLine(s, onRule = { onRule(s.id, s.ruleSets) }) { onUnsubscribe(s.id) } }
            if (row.senders.size > SENDERS_FOLDED) {
                Text(if (allSenders) "Show fewer" else "Show ${row.senders.size - SENDERS_FOLDED} more", style = MekaType.caption, color = Meka.colors.textPrimary,
                    modifier = Modifier.clickable(role = Role.Button) { haptics.tick(); allSenders = !allSenders }.minTouch())
            }
        }
        // Slice 8a: the backlog clean-up's plan (the older mail already in the inbox); unfolds once the server starts it,
        // and its line cross-fades as the scan counts up. Nothing moves yet.
        AnimatedVisibility(
            row.backlog != null,
            enter = if (reduced) fadeIn(MekaMotion.appear(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false)),
            exit = if (reduced) fadeOut(MekaMotion.appear(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false)),
        ) {
            row.backlog?.let { b ->
                Column(Modifier.padding(top = MekaSpace.xs).semantics(mergeDescendants = true) {}) {
                    Text(b.title, style = MekaType.caption, color = Meka.colors.textSecondary)
                    Crossfade(b.line, animationSpec = MekaMotion.appear(reduced), label = "mail-backlog") {
                        Text(it, style = MekaType.caption, color = if (b.ready) Meka.colors.textPrimary else Meka.colors.textTertiary)
                    }
                    b.detail?.let { Text(it, style = MekaType.caption, color = Meka.colors.textTertiary) }
                    Text(b.note, style = MekaType.caption, color = Meka.colors.textTertiary)
                    // Slice 8b: Approve (the plan is final), Cancel (approved, nothing moved yet), Undo (the clean-up's tidy).
                    val action = b.approveId?.let { MailBacklogRules.APPROVE to { onApprove(it, true) } }
                        ?: b.cancelId?.let { MailBacklogRules.CANCEL to { onApprove(it, false) } }
                        ?: b.undoId?.let { MailBacklogRules.UNDO to { onUndo(it) } }
                    Crossfade(action?.first, animationSpec = MekaMotion.appear(reduced), label = "mail-backlog-action") { label ->
                        if (label != null) {
                            val lead = label == MailBacklogRules.APPROVE && approveGold
                            SmallPill(
                                label,
                                when { lead -> Meka.colors.accent; label == MailBacklogRules.CANCEL -> Meka.colors.textSecondary; else -> Meka.colors.textPrimary },
                                label, Modifier.semantics { litGold = lead }, fill = Meka.colors.surface,
                            ) { action?.second?.invoke() }
                        }
                    }
                }
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs), verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(top = MekaSpace.xs),
        ) {
            // Walk-through week 5, A17: a "Label" · "Personal" row opening its sheet, not an open chip row; each label in
            // the sheet says what it does (Business is the mail Protected time can hold). Disconnect stays whole at the end.
            var choosingLabel by rememberSaveable(row.provider, row.email, "label") { mutableStateOf(false) }
            // Week 8, A15 (g7a 6): drawn as Chase waits' rows are, its own row inside the card; in the card's own colour its
            // word sat pushed in past the lines above it, in a tall empty band.
            NotifyChoiceRowView(MailLabelChoiceRules.row(row.label), Modifier.weight(1f)) {
                haptics.tick(); choosingLabel = true
            }
            if (choosingLabel) NotifyChoiceSheetView(
                MailLabelChoiceRules.sheet(row.label),
                onChoose = { name -> MailLabelChoiceRules.named(row.label, row.provider, name)?.let(onLabel) },
                onClose = { choosingLabel = false },
            )
            SmallPill(MailAccountRules.DISCONNECT, Meka.colors.textSecondary, "${MailAccountRules.DISCONNECT} ${row.email}", compact = true,
                fill = Meka.colors.surface) { haptics.tick(); asking = !asking }
        }
        AnimatedVisibility(
            asking,
            enter = if (reduced) fadeIn(MekaMotion.appear(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false)),
            exit = if (reduced) fadeOut(MekaMotion.appear(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false)),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs), modifier = Modifier.padding(top = MekaSpace.xs)) {
                Text(MailAccountRules.disconnectAsk(row), style = MekaType.caption, color = Meka.colors.textSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                    TouchPill(MailAccountRules.DISCONNECT, Meka.colors.surface, Meka.colors.critical) { asking = false; onDisconnect() }
                    TouchPill(MailAccountRules.KEEP, Meka.colors.surface, Meka.colors.textPrimary) { haptics.tick(); asking = false }
                }
                // Completeness: Delete mail data per account, the heavier choice, with what it clears and keeps.
                Text(MailAccountRules.DELETE_DATA_LINE, style = MekaType.caption, color = Meka.colors.textTertiary)
                TouchPill(MailAccountRules.DELETE_DATA, Meka.colors.surface, Meka.colors.critical) { asking = false; onDeleteData() }
            }
        }
    }
}

/**
 * Walk-through week 5, A17 (no open chip rows on a page): Mail's one-choice setting as one card row saying what's
 * chosen ("Meeting prep" · "15 min") that opens Notifications' choice sheet (rises over a fading scrim; the choices with
 * what each does, the one in use lit; a choice ticks, saves and closes it; reduced motion: a cross-fade). Synced.
 */
@Composable
private fun MailChoiceSetting(row: NotifyChoiceRow, sheet: NotifyChoiceSheet, said: String?, modifier: Modifier, onChoose: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    NotifyChoiceSaidRow(row, said, modifier) { open = true }
    if (open) NotifyChoiceSheetView(sheet, onChoose = onChoose, onClose = { open = false })
}

/**
 * Follow-up radar, slice 4: **Chase waits** — the usual wait, then one card row per person he set his own for (walk-through
 * week 5, A17: no open chip rows on a page): who on the left, the wait on the right ("Sam Taylor" · "1 week") and ›,
 * opening Notifications' choice sheet (1 day … 2 weeks, then Back to usual, each saying what it does, the one in use lit;
 * a choice ticks, saves and closes it). Rows enter and leave with the expand spring; the line cross-fades. Reduced
 * motion: fades.
 */
@Composable
private fun WaitsCard(
    panel: FollowUpWaitsPanel, said: String?, canUndo: Boolean, modifier: Modifier, onPick: (String, Int) -> Unit, onUsual: (Int) -> Unit,
    onUndo: () -> Unit,
) {
    val reduced = Meka.reducedMotion
    // Found and fixing week 10, A10 (g03 5): the card is its head row edge to edge (the head's own padding puts its words
    // in line with the sibling rows'), and it grows a padded body only while something sits under the head; before, a
    // padded card round an inset head left a ~70 px empty band under "For everyone, before a chase".
    val body = FollowUpWaitsRules.bodyShown(panel, said, canUndo)
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised).lightCardEdge(RoundedCornerShape(MekaRadius.m))
            .animateContentSize(MekaMotion.expand(reduced)).testTag(MAIL_WAITS_CARD_TAG),
    ) {
        // Found and fixing week 9, A14 (g02 11): the head read like a row with no ›. It is one now, "Chase waits" · "3 days"
        // ›, opening the usual wait for everyone he hasn't set his own for; the line under it says whom it covers.
        var usualOpen by remember { mutableStateOf(false) }
        NotifyChoiceRowView(panel.usualRow, raised = true, under = {
            Crossfade(panel.line, animationSpec = MekaMotion.appear(reduced), label = "waits-line") {
                Text(LoneWordGlue.kept(it), style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.testTag(MAIL_WAITS_LINE_TAG))
            }
        }) { usualOpen = true }
        if (usualOpen) NotifyChoiceSheetView(
            panel.usualSheet,
            onChoose = { n -> FollowUpWaitsRules.usualNamed(n)?.takeIf { it != panel.usualDays }?.let(onUsual) },
            onClose = { usualOpen = false },
        )
        if (body) Column(
            Modifier.fillMaxWidth().padding(start = MekaSpace.m, end = MekaSpace.m, top = MekaSpace.xxs, bottom = MekaSpace.m),
            verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
        ) {
            panel.rows.forEach { r -> key(r.id) { WaitRow(r, onPick) } }
            // Week 8, A13: what the last change did and its Undo (slice 4, light haptic) sit inside the card.
            if (said != null) Crossfade(said, animationSpec = MekaMotion.appear(reduced), label = "waits-said") {
                Text(LoneWordGlue.kept(it), style = MekaType.caption, color = Meka.colors.textSecondary)
            }
            AnimatedVisibility(canUndo, enter = fadeIn(MekaMotion.appear(reduced)), exit = fadeOut(MekaMotion.appear(reduced))) {
                UndoPill(Modifier.semantics { litGold = MailPageGold.UNDO_IS_GOLD }, "Undo the last chase wait change", Meka.colors.textPrimary, Meka.colors.surface) { onUndo() }
            }
        }
    }
}

/** The Chase waits card and the line under its head, for the screen tests (week 10, A10). */
const val MAIL_WAITS_CARD_TAG = "mail-waits-card"
const val MAIL_WAITS_LINE_TAG = "mail-waits-line"

@Composable
private fun WaitRow(r: FollowUpWaitRow, onPick: (String, Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    NotifyChoiceRowView(r.choiceRow) { open = true }
    if (open) NotifyChoiceSheetView(
        r.sheet,
        onChoose = { n -> FollowUpWaitsRules.daysNamed(n)?.takeIf { it != r.days }?.let { onPick(r.id, it) } },
        onClose = { open = false },
    )
}

/**
 * Life audit, slice 2: **Life audit** — the closed card says what the mail turned up in one line ("3 subscriptions · 4
 * emails waiting on you · 2 bills due") with **Review**; open, what was read, then one line per finding (subscriptions,
 * waiting on you, waiting on others, warranties, bills), each saying where it lives, staggering in on the expand spring;
 * clear lines sit quieter. Read-only: nothing here acts. Reduced motion: fades.
 */
@Composable
private fun LifeAuditCard(review: LifeAuditReview, open: Boolean, modifier: Modifier, onToggle: () -> Unit) {
    val reduced = Meka.reducedMotion
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised).lightCardEdge(RoundedCornerShape(MekaRadius.m)).padding(MekaSpace.m)
            .animateContentSize(MekaMotion.expand(reduced)),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = review.title + ". " + review.summary }) {
                Text(review.title, style = MekaType.body, color = Meka.colors.textPrimary)
                Crossfade(review.summary, animationSpec = MekaMotion.appear(reduced), label = "audit-summary") {
                    Text(it, style = MekaType.caption, color = Meka.colors.textSecondary)
                }
            }
            Crossfade(if (open) LifeAuditReviewRules.CLOSE else LifeAuditReviewRules.OPEN, animationSpec = MekaMotion.appear(reduced), label = "audit-toggle") { label ->
                Text(
                    label, style = MekaType.itemMeta, color = if (MailPageGold.REVIEW_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary,
                    modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.hairline)
                        .clickable(role = Role.Button) { onToggle() }
                        .semantics { contentDescription = if (open) "Hide the life audit" else "Review the life audit"; litGold = MailPageGold.REVIEW_IS_GOLD }
                        .minTouch().padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
                )
            }
        }
        AnimatedVisibility(
            open,
            enter = if (reduced) fadeIn(MekaMotion.appear(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false)),
            exit = if (reduced) fadeOut(MekaMotion.appear(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false)),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
                Text("Read: " + review.read, style = MekaType.caption, color = Meka.colors.textTertiary,
                    modifier = Modifier.appear(rememberAppearance(0)))
                review.lines.forEachIndexed { i, l -> key(l.key) { AuditLine(l, Modifier.appear(rememberAppearance(i + 1))) } }
                Text(review.foot, style = MekaType.caption, color = Meka.colors.textTertiary,
                    modifier = Modifier.appear(rememberAppearance(review.lines.size + 1)))
            }
        }
    }
}

@Composable
private fun AuditLine(l: LifeAuditReviewLine, modifier: Modifier) {
    val reduced = Meka.reducedMotion
    Column(modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = l.spoken }) {
        Text(l.title, style = MekaType.body, color = if (l.clear) Meka.colors.textSecondary else Meka.colors.textPrimary)
        Crossfade(l.line, animationSpec = MekaMotion.appear(reduced), label = "audit-line") {
            Text(it, style = MekaType.caption, color = if (l.clear) Meka.colors.textTertiary else Meka.colors.textSecondary)
        }
        Text(l.place, style = MekaType.caption, color = Meka.colors.textPrimary)
    }
}

/**
 * One of Mail's switches (walk-through week 5, A17; mail finding g2b 12: a Turn off pill, How it works and dead space
 * where every other page has a row): one card row saying what's in force ("Autopilot" · "On" ›) opening the shared
 * choice sheet of On · Off with what each does; a choice ticks, saves and closes it. Paused Autopilot's reason, or
 * what the last choice did, sits inside its card, cross-fading as it changes.
 */
@Composable
private fun MailSwitchSetting(key: String, p: MailAutopilotPanel, said: String?, modifier: Modifier, onSet: (Boolean) -> Unit) {
    val row = MailChoiceRules.switchRow(key, p) ?: return
    var open by remember { mutableStateOf(false) }
    NotifyChoiceSaidRow(row, said, modifier.testTag("mail-switch-$key")) { open = true }
    if (open) MailChoiceRules.switchSheet(key, p)?.let { sheet ->
        NotifyChoiceSheetView(sheet, onChoose = { name -> MailChoiceRules.switchNamed(key, p, name)?.let(onSet) }, onClose = { open = false })
    }
}

/**
 * Inbox fixes, slice 5: "Your rules" once for every account (each line naming its account when several are
 * connected), each with Let Autopilot decide; unfolds when the first rule comes and closes up when the last goes.
 */
@Composable
private fun RulesCard(v: MailAccountsView, modifier: Modifier, onRule: (String, String) -> Unit) {
    val reduced = Meka.reducedMotion
    AnimatedVisibility(
        v.rulesLine != null,
        modifier = modifier,
        enter = if (reduced) fadeIn(MekaMotion.appear(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false)),
        exit = if (reduced) fadeOut(MekaMotion.appear(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false)),
    ) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised).lightCardEdge(RoundedCornerShape(MekaRadius.m)).padding(MekaSpace.m)
                .animateContentSize(MekaMotion.expand(reduced)),
        ) {
            Crossfade(v.rulesLine.orEmpty(), animationSpec = MekaMotion.appear(reduced), label = "mail-rules") {
                Text(it, style = MekaType.body, color = Meka.colors.textPrimary)
            }
            v.rules.forEach { r ->
                androidx.compose.runtime.key(r.id) { RuleLine(r) { onRule(r.id, r.sets) } }
            }
        }
    }
}

/** A tidy's headline and what-moved lines, and its Undo (week 9, A5), for the screen tests. */
const val MAIL_TIDY_HEAD_TAG = "mail-tidy-head"
const val MAIL_TIDY_DETAIL_TAG = "mail-tidy-detail"
const val MAIL_TIDY_UNDO_TAG = "mail-tidy-undo"

/** One tidy under its account: "09:05 · Tidied 3 emails · Personal", what moved, and Undo (or how the Undo went). */
@Composable
private fun TidyLine(t: MailTidyRow, onUndo: () -> Unit) {
    val reduced = Meka.reducedMotion
    // Found and fixing week 9, A5 (g02 4): the what-moved line read "… archived · 2 / junk emails → Trash", a count left
    // at a line's end without its noun, with Undo floating half way down the lines. Undo now sits level with the tidy's
    // headline, and what moved wraps at its dots, each part whole and the dot dropped at the break.
    Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth().padding(top = MekaSpace.xxs)) {
        Column(Modifier.weight(1f)) {
            Text("${t.time} · ${t.summary}", style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.testTag(MAIL_TIDY_HEAD_TAG))
            t.detail?.let {
                DotListText(it, style = MekaType.caption, color = Meka.colors.textTertiary, glue = LoneWordGlue::partHeld,
                    textModifier = Modifier.testTag(MAIL_TIDY_DETAIL_TAG))
            }
            Crossfade(t.state, animationSpec = MekaMotion.appear(reduced), label = "tidy-state") { st ->
                st?.let { Text(it, style = MekaType.caption, color = Meka.colors.textPrimary) }
            }
        }
        if (t.canUndo) {
            UndoPill(Modifier.testTag(MAIL_TIDY_UNDO_TAG).semantics { litGold = MailPageGold.UNDO_IS_GOLD }, ink = Meka.colors.textPrimary, fill = Meka.colors.surface) { onUndo() }
        }
    }
}

private const val SENDERS_FOLDED = 3

/**
 * One sender under its account: its name, "example.com · 8 emails · last Mon 12 Oct", and Unsubscribe; once asked the
 * state cross-fades in ("Unsubscribing at the next check…", then the server's outcome, accent when done); a sender that
 * only offers a page shows Open page.
 */
/** Slice 10b: one sender under Your rules: its name, the rule, and Let Autopilot decide. */
@Composable
private fun RuleLine(r: MailRuleRow, onClear: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = MekaSpace.xxs)) {
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = r.spoken }) {
            Text(r.name, style = MekaType.body, color = Meka.colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(r.line, style = MekaType.caption, color = Meka.colors.textSecondary)
        }
        SmallPill(r.action, Meka.colors.textPrimary, "${r.action}: ${r.name}", Modifier.padding(start = MekaSpace.xs), compact = true,
            fill = Meka.colors.surface, onClick = onClear)
    }
}

@Composable
private fun SenderLine(s: MailSenderRow, onRule: () -> Unit = {}, onUnsubscribe: () -> Unit) {
    val reduced = Meka.reducedMotion
    val uri = LocalUriHandler.current
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = MekaSpace.xxs)) {
        Column(Modifier.weight(1f)) {
            Text(s.name, style = MekaType.body, color = if (s.done) Meka.colors.textTertiary else Meka.colors.textPrimary)
            if (s.line.isNotEmpty()) Text(s.line, style = MekaType.caption, color = Meka.colors.textTertiary)
            Crossfade(s.state, animationSpec = MekaMotion.appear(reduced), label = "sender-state") { st ->
                st?.let { Text(it, style = MekaType.caption, color = if (s.done) Meka.colors.textPrimary else Meka.colors.textSecondary) }
            }
            // Completeness: his rule for the sender ("Always kept in the inbox · …") cross-fades in, with the action
            // that sets or takes it off.
            Crossfade(s.ruleLine, animationSpec = MekaMotion.appear(reduced), label = "sender-rule") { r ->
                r?.let { Text(it, style = MekaType.caption, color = Meka.colors.textSecondary) }
            }
            Crossfade(s.ruleAction, animationSpec = MekaMotion.appear(reduced), label = "sender-rule-action") { a ->
                SmallPill(a, Meka.colors.textPrimary, "$a: ${s.name}", compact = true, fill = Meka.colors.surface, onClick = onRule)
            }
        }
        val link = s.link
        when {
            link != null -> SmallPill(MailSenderPanelRules.OPEN, Meka.colors.textPrimary, "${MailSenderPanelRules.OPEN}: ${s.name}",
                Modifier.padding(start = MekaSpace.xs), compact = true, fill = Meka.colors.surface) { runCatching { uri.openUri(link) } }
            s.canUnsubscribe -> SmallPill(MailSenderPanelRules.UNSUBSCRIBE, Meka.colors.textPrimary, "${MailSenderPanelRules.UNSUBSCRIBE}: ${s.name}",
                Modifier.padding(start = MekaSpace.xs), compact = true, fill = Meka.colors.surface, onClick = onUnsubscribe)
        }
    }
}

/** Nothing connected: the empty line and Connect Gmail · Connect Outlook in one raised card. */
@Composable
private fun EmptyMailCard(line: String, v: MailAccountsView, modifier: Modifier, onConnect: (MailConnect) -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised).lightCardEdge(RoundedCornerShape(MekaRadius.m)).padding(MekaSpace.m),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        Text(LoneWordGlue.kept(line), style = MekaType.itemMeta, color = Meka.colors.textSecondary)
        v.connects.forEach { c -> ConnectButton(c.label, MailPageGold.connectIsGold(v, c)) { onConnect(c) } }
    }
}

/** Week 9 A11 (g02 7): the raised card holding "Still to connect…" and the Connect pills. */
internal const val MAIL_CONNECT_CARD_TAG = "mail-connect-card"

/** Week 9 A11 (g02 7): with an account connected, what's still to connect over its Connect pills, in one raised card. */
@Composable
private fun StillToConnectCard(v: MailAccountsView, modifier: Modifier, onConnect: (MailConnect) -> Unit) {
    val shape = RoundedCornerShape(MekaRadius.m)
    Column(
        modifier.fillMaxWidth().clip(shape).background(Meka.colors.surfaceRaised).lightCardEdge(shape).testTag(MAIL_CONNECT_CARD_TAG)
            .padding(MailAccountRules.CONNECT_CARD_PAD_DP.dp),
        verticalArrangement = Arrangement.spacedBy(MailAccountRules.CONNECT_CARD_GAP_DP.dp),
    ) {
        v.toConnect?.let { Text(LoneWordGlue.kept(it), style = MekaType.itemMeta, color = Meka.colors.textSecondary, modifier = Modifier.testTag("mail-to-connect")) }
        v.connects.forEach { c -> ConnectButton(c.label, MailPageGold.connectIsGold(v, c)) { onConnect(c) } }
    }
}

/**
 * Week 9, A7 (g02 5): the accounts couldn't be read. One raised card like the empty one: what happened, then Try again
 * (filled gold, the page's one gold while offline), which reads the accounts again as Refresh does.
 */
@Composable
private fun OfflineMailCard(modifier: Modifier, onTryAgain: () -> Unit) {
    val card = RoundedCornerShape(MekaRadius.m)
    val pill = RoundedCornerShape(MekaRadius.pill)
    val gold = MailPageGold.TRY_AGAIN_IS_GOLD
    Column(
        modifier.fillMaxWidth().clip(card).background(Meka.colors.surfaceRaised).lightCardEdge(card).padding(MekaSpace.m),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        Text(LoneWordGlue.kept(MailAccountRules.OFFLINE_CARD), style = MekaType.itemMeta, color = Meka.colors.textSecondary)
        Text(
            MailAccountRules.TRY_AGAIN, style = MekaType.itemTitle, color = if (gold) Meka.colors.onAccent else Meka.colors.textPrimary, // type: ok (a filled button: slice 4)
            modifier = Modifier.fillMaxWidth().clip(pill).background(if (gold) Meka.colors.accent else Meka.colors.surface)
                .clickable(role = Role.Button) { onTryAgain() }.semantics { litGold = gold }
                .padding(horizontal = MekaSpace.l, vertical = MekaSpace.m),
        )
    }
}

/** Walk-through 2026-12-01 A16: whether a Connect button is drawn filled gold (true) or outlined (false), for the shots. */
internal val MailConnectGoldKey = SemanticsPropertyKey<Boolean>("MailConnectGold")
internal var SemanticsPropertyReceiver.mailConnectGold by MailConnectGoldKey

/**
 * Filled gold when [gold] (the first, with nothing connected), otherwise outlined: still one tap, not shouting. Walk-through
 * 2026-12-06 A15: the outlined one's word and edge are the strong ink, so the page keeps one gold.
 */
@Composable
private fun ConnectButton(label: String, gold: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(MekaRadius.pill)
    Text(
        label, style = MekaType.itemTitle, color = if (gold) Meka.colors.onAccent else Meka.colors.textPrimary, // type: ok (a filled button: slice 4)
        modifier = Modifier.fillMaxWidth().clip(shape).background(if (gold) Meka.colors.accent else Meka.colors.surface)
            .then(if (gold) Modifier else Modifier.border(1.dp, Meka.colors.textPrimary, shape))
            .clickable(role = Role.Button) { onClick() }.semantics { mailConnectGold = gold; litGold = gold }
            .padding(horizontal = MekaSpace.l, vertical = MekaSpace.m),
    )
}
