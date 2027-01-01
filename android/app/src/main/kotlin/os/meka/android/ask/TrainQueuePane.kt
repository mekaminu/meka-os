package os.meka.android.ask

import os.meka.android.designsystem.DotListText
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.ui.platform.testTag
import os.meka.android.designsystem.lightCardEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.RemovePill
import os.meka.android.designsystem.SmallPill
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.designsystem.sharedTitleInPane
import os.meka.android.goals.GoalAddRowView
import os.meka.android.goals.LineAddSheetView
import os.meka.android.shell.MoreItem
import os.meka.android.shell.SharedMotion
import os.meka.android.today.SectionLabel
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.QueueAdded
import os.meka.core.domain.QueueGold
import os.meka.core.domain.QueueRow
import os.meka.core.domain.QueueRules
import os.meka.core.domain.ReaderPage
import os.meka.core.domain.ReaderRules
import os.meka.core.facade.MekaCore

/**
 * Ask → More → Train queue (V1, train-time queue slice 1), also opened from Today's "For the train" line: links and
 * podcasts shared to MEKA (the share sheet's For the train) or pasted in the "+ Add a link" sheet, newest first. Tap one to open it in its
 * app or the browser; Done when read or listened to (it moves to "Done lately", with Not done), Remove for good.
 *
 * Found and fixing, week 8, A15: "+ Add a link" is the list's one gold thing ([QueueGold]); Close, each row's Done, Not done
 * and "saved to read offline" are in the page's ink. The reader's one gold is Done (Open online once its words have gone).
 *
 * Motion: the pane springs up (MekaPane) with the row's title travelling in; the summary and the field's line
 * cross-fade (the line blends to the strong ink when refused, with a tick haptic; a save gives a light haptic); rows
 * stagger in 40 ms apart and move between Waiting and Done lately with the list's item motion. Reduced motion:
 * cross-fades.
 */
@Composable
fun TrainQueuePane(core: MekaCore, onClose: () -> Unit, closeLabel: String = "Close") {
    val reduced = Meka.reducedMotion
    // Slice 2: an article whose words this phone saved opens in the reader, pushed in from the right like a place in
    // More (an eighth of the width, with a fade); back slides it away. Reduced motion: cross-fades.
    var reading by remember { mutableStateOf<String?>(null) }
    AnimatedContent(
        targetState = reading,
        transitionSpec = {
            if (reduced) fadeIn(MekaMotion.appear(true)) togetherWith fadeOut(MekaMotion.appear(true))
            else {
                val forward = targetState != null
                (slideInHorizontally(MekaMotion.replan(false)) { w -> if (forward) w / 8 else -w / 8 } + fadeIn(MekaMotion.appear(false))) togetherWith
                    (slideOutHorizontally(MekaMotion.replan(false)) { w -> if (forward) -w / 8 else w / 8 } + fadeOut(MekaMotion.appear(false)))
            }
        },
        label = "queue-reader",
    ) { id ->
        if (id == null) QueueList(core, onClose, closeLabel, onRead = { reading = it })
        else QueueReader(core, id, onBack = { reading = null })
    }
}

@Composable
private fun QueueList(core: MekaCore, onClose: () -> Unit, closeLabel: String, onRead: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val haptics = rememberMekaHaptics()
    val reduced = Meka.reducedMotion
    val context = LocalContext.current
    val v by core.queueView.collectAsState()
    val pages by core.queuePages.collectAsState()
    // Completeness: an article whose words couldn't be kept says it opens online (and whether the phone tries again).
    val online by core.queueOnline.collectAsState()
    var adding by rememberSaveable { mutableStateOf(false) }
    var infoOpen by rememberSaveable { mutableStateOf(false) }
    var said by remember { mutableStateOf<QueueAdded?>(null) }
    val saidColor by animateColorAsState(
        if (said?.refused != true) Meka.colors.textSecondary else if (QueueGold.REFUSED_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary, MekaMotion.appear(reduced), label = "queue-said",
    )

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(MekaSpace.gutter),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        item(key = "close") {
            Text(closeLabel, style = MekaType.itemMeta, color = if (QueueGold.CLOSE_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary,
                modifier = Modifier.clickable(role = Role.Button) { onClose() }.minTouch().semantics { litGold = QueueGold.CLOSE_IS_GOLD })
        }
        item(key = "title") {
            // Walk-through 2026-12-06 A15: what the queue keeps offline is behind the title's ⓘ, not open under the rows.
            // No + Add here: the "+ Add a link" row below is the page's one add.
            LifePageHeader(
                QueueRules.TITLE, QueueRules.INFO, infoOpen,
                titleModifier = Modifier.sharedTitleInPane(SharedMotion.paneKey(MoreItem.TRAIN_QUEUE)).appear(rememberAppearance(0)),
                onInfo = { haptics.tick(); infoOpen = !infoOpen },
                onAdd = null,
            )
        }
        item(key = "summary") {
            Crossfade(v.summary, animationSpec = MekaMotion.appear(reduced), label = "queue-summary") { s ->
                Text(LoneWordGlue.kept(s), style = MekaType.body, color = Meka.colors.textSecondary, modifier = Modifier.appear(rememberAppearance(1)))
            }
        }
        item(key = "field") {
            // Walk-through week 5, A17 (the train-queue shots): no open "Paste a link" box on the page in every state; one
            // "+ Add a link" card row opens the link's sheet. Its line (saved, already there) cross-fades under the row.
            // Walk-through 2026-12-20 A11 (g11 7): what a save said is the add card's own last line, inside the same raised
            // card as the row (QueueRules.SAID_IN_ADD_CARD), not a loose caption between the card and WAITING. The row
            // keeps the tap; with a line under it, its words close [SAID_GAP_DP] over the line and the card pads under it.
            val shape = RoundedCornerShape(MekaRadius.m)
            val saidLine = said?.line
            Column(
                Modifier.padding(top = MekaSpace.xs).appear(rememberAppearance(2)).fillMaxWidth().clip(shape)
                    .lightCardEdge(shape).background(Meka.colors.surfaceRaised).testTag(QUEUE_ADD_CARD_TAG),
            ) {
                GoalAddRowView(
                    QueueRules.addRow, Modifier.testTag(QUEUE_ADD_ROW_TAG).semantics { litGold = QueueGold.ADD_ROW_IS_GOLD },
                    gold = QueueGold.ADD_ROW_IS_GOLD, inCard = true,
                    bottomPad = if (saidLine != null && QueueRules.SAID_IN_ADD_CARD) QueueRules.SAID_GAP_DP.dp else MekaSpace.m,
                ) { adding = true }
                AnimatedVisibility(saidLine != null, enter = fadeIn(MekaMotion.appear(reduced)), exit = fadeOut(MekaMotion.appear(reduced))) {
                    Crossfade(saidLine, animationSpec = MekaMotion.appear(reduced), label = "queue-line") { l ->
                        Text(LoneWordGlue.kept(l.orEmpty()), style = MekaType.caption, color = saidColor,
                            modifier = Modifier.fillMaxWidth().padding(start = MekaSpace.l, end = MekaSpace.l, bottom = MekaSpace.m).testTag(QUEUE_SAID_TAG))
                    }
                }
            }
        }
        if (v.waiting.isNotEmpty()) {
            item(key = "label-waiting") { SectionLabel("Waiting", Modifier.padding(top = MekaSpace.l).appear(rememberAppearance(3))) }
        }
        itemsIndexed(v.waiting, key = { _, r -> "q-${r.id}" }) { i, r ->
            QueueRowView(
                r, Modifier.animateItem().appear(rememberAppearance(4 + i)),
                offline = pages[r.id],
                onlineOnly = online[r.id],
                onOpen = { if (pages[r.id] != null) { haptics.tick(); onRead(r.id) } else open(context, r.url) },
                primary = QueueGold.DONE,
                onPrimary = { haptics.light(); scope.launch { runCatching { core.queueDone(r.id, true) } } },
                onRemove = { haptics.tick(); scope.launch { runCatching { core.removeFromQueue(r.id) } } },
            )
        }
        if (v.done.isNotEmpty()) {
            item(key = "label-done") {
                SectionLabel("Done lately", Modifier.animateItem().padding(top = MekaSpace.l).appear(rememberAppearance(4 + v.waiting.size)))
            }
        }
        itemsIndexed(v.done, key = { _, r -> "q-${r.id}" }) { i, r ->
            QueueRowView(
                r, Modifier.animateItem().appear(rememberAppearance(5 + v.waiting.size + i)),
                offline = pages[r.id],
                onOpen = { if (pages[r.id] != null) { haptics.tick(); onRead(r.id) } else open(context, r.url) },
                primary = QueueGold.NOT_DONE,
                onPrimary = { haptics.tick(); scope.launch { runCatching { core.queueDone(r.id, false) } } },
                onRemove = { haptics.tick(); scope.launch { runCatching { core.removeFromQueue(r.id) } } },
            )
        }
    }
    if (adding) {
        LineAddSheetView(
            QueueRules.addSheet, canAdd = QueueRules::canAdd, maxLength = QueueRules.MAX_URL,
            onAdd = { typed ->
                scope.launch {
                    val r = runCatching { core.addToQueue(typed) }.getOrNull() ?: return@launch
                    said = r
                    if (r.refused) haptics.tick()
                }
            },
            onClose = { adding = false },
        )
    }
}

/** The tag the screen tests find the Train queue's "+ Add a link" row by. */
const val QUEUE_ADD_ROW_TAG = "queue-add-row"

/** Opens a saved link in its own app (a podcast app) or the browser. */
private fun open(context: Context, url: String) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
        // Nothing on the phone opens it; the row stays.
    }
}

@Composable
internal fun QueueRowView(
    row: QueueRow,
    modifier: Modifier,
    offline: String?,
    onOpen: () -> Unit,
    primary: String,
    onlineOnly: String? = null,
    onPrimary: () -> Unit,
    onRemove: () -> Unit,
) {
    val ink = if (row.done) Meka.colors.textSecondary else Meka.colors.textPrimary
    // Walk-through 2026-11-15, A21 part 9: the white card gets Light's 1 dp edge on the off-white page (none in Dark).
    BoxWithConstraints(modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).lightCardEdge(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surface).testTag("queue-card")) {
        // Quality gate slice 51: on the cover screen Done · Remove beside the words squeezed them ("opens in your …", a
        // title's last word alone); below 420 dp they sit under the words, lined up with them.
        val under = QueueRules.actionsUnder((maxWidth - MekaSpace.m * 2).value)
        // The open area is not clipped on its own: its rounded corner cut the first letter's edge off the title and the
        // line ("Vhat"); the row's own rounded shape bounds its press.
        val words: @Composable (Modifier) -> Unit = { m ->
            Column(
                m.clickable(role = Role.Button, onClick = onOpen).minTouch()
                    .semantics(mergeDescendants = true) {
                        contentDescription = (if (offline != null) "Read " else "Open ") + row.spoken +
                            ((offline ?: onlineOnly)?.let { ", $it" } ?: "")
                    },
                verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
            ) {
                // Found and fixing week 10, A2 (g13 3): on the cover the actions sit under the words, so the title has the
                // card's whole width and wraps to its end ("…between Bedford and Brighton this winter" was cut at two
                // lines with no way to see the rest); beside the actions it keeps two lines.
                Text(LoneWordGlue.kept(row.title), style = MekaType.body, color = ink, maxLines = QueueRules.titleLines(under), overflow = TextOverflow.Ellipsis)
                // Slice 50: a podcast's "open.spotify.com · Podcast · opens in your podcast app" was cut to "…" on the
                // cover screen; it wraps (two lines at most). Found and fixing week 10, A7 (g13 9): laid at its dots, each
                // part whole, so the cover reads "open.spotify.com · Podcast / opens in your podcast app", never "… · opens
                // in your / podcast app".
                DotListText(row.meta, style = MekaType.caption, color = Meka.colors.textSecondary, glue = LoneWordGlue::partHeld,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, spoken = false)
                // "6 min read · saved to read offline" fades in once the phone has kept the article's words.
                AnimatedVisibility(offline != null, enter = fadeIn(MekaMotion.appear(Meka.reducedMotion)), exit = fadeOut(MekaMotion.appear(Meka.reducedMotion))) {
                    Text(LoneWordGlue.kept(offline.orEmpty()), style = MekaType.caption, color = if (QueueGold.OFFLINE_IS_GOLD) Meka.colors.accent else ink,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.semantics { litGold = QueueGold.OFFLINE_IS_GOLD })
                }
                // "Online only for now · …" fades in (tertiary) when the phone couldn't keep the words: a paywall, an app page.
                AnimatedVisibility(offline == null && onlineOnly != null, enter = fadeIn(MekaMotion.appear(Meka.reducedMotion)), exit = fadeOut(MekaMotion.appear(Meka.reducedMotion))) {
                    Text(LoneWordGlue.kept(onlineOnly.orEmpty()), style = MekaType.caption, color = Meka.colors.textTertiary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        // Week 8, A15: a pill each, never bare small words; under the words the first pill starts where they do.
        val actions: @Composable () -> Unit = {
            SmallPill(primary, if (QueueGold.ROW_ACTION_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary, "$primary: ${row.title}",
                Modifier.semantics { litGold = QueueGold.ROW_ACTION_IS_GOLD }, compact = !under, onClick = onPrimary)
            RemovePill("Remove ${row.title}", compact = !under, onClick = onRemove)
        }
        if (under) {
            Column(Modifier.fillMaxWidth().padding(start = MekaSpace.m, end = MekaSpace.m, top = MekaSpace.xs)) {
                words(Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) { actions() }
            }
        } else {
            Row(
                Modifier.fillMaxWidth().minTouch().padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs),
            ) {
                words(Modifier.weight(1f))
                actions()
            }
        }
    }
}

/**
 * The reader (slice 2): a saved article's words, read here without a signal. Title, "bbc.co.uk · 6 min read", its
 * headings and paragraphs (staggering in), then Done (light haptic; off the queue and back to the list) and Open online.
 */
@Composable
private fun QueueReader(core: MekaCore, id: String, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val haptics = rememberMekaHaptics()
    val context = LocalContext.current
    val v by core.queueView.collectAsState()
    val row = (v.waiting + v.done).firstOrNull { it.id == id }
    var page by remember(id) { mutableStateOf<ReaderPage?>(null) }
    var missing by remember(id) { mutableStateOf(false) }
    LaunchedEffect(id) {
        page = runCatching { core.queuePage(id) }.getOrNull()
        missing = page == null
    }
    BackHandler { haptics.tick(); onBack() }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(MekaSpace.gutter),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        item(key = "back") {
            Text("‹ Train queue", style = MekaType.itemMeta, color = if (QueueGold.CLOSE_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary,
                modifier = Modifier.clickable(role = Role.Button) { haptics.tick(); onBack() }.minTouch().semantics { litGold = QueueGold.CLOSE_IS_GOLD })
        }
        val p = page
        item(key = "title") {
            Text(p?.title ?: row?.title.orEmpty(), style = MekaType.pageTitle, color = Meka.colors.textPrimary,
                modifier = Modifier.appear(rememberAppearance(0)))
        }
        item(key = "meta") {
            val meta = listOfNotNull(row?.meta?.substringBefore(" · "), p?.minutes).joinToString(" · ")
            Text(meta, style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.appear(rememberAppearance(1)))
        }
        if (p == null && missing) {
            item(key = "missing") {
                Text("This article's words aren't on this phone any more. Open it online.", style = MekaType.body,
                    color = Meka.colors.textSecondary)
            }
        }
        if (p != null) {
            itemsIndexed(p.blocks, key = { i, _ -> "b-$i" }) { i, b ->
                Text(
                    b.text,
                    style = if (b.heading) MekaType.itemTitle else MekaType.body,
                    color = Meka.colors.textPrimary,
                    modifier = Modifier.padding(top = if (b.heading) MekaSpace.xs else 0.dp)
                        .appear(rememberAppearance(2 + i)),
                )
            }
            if (p.cut) {
                item(key = "cut") { Text(ReaderRules.CUT_LINE, style = MekaType.caption, color = Meka.colors.textTertiary) }
            }
        }
        item(key = "actions") {
            val lead = QueueGold.readerLead(waiting = row?.done == false, missing = missing)
            Row(Modifier.padding(top = MekaSpace.l), horizontalArrangement = Arrangement.spacedBy(MekaSpace.m)) {
                if (row != null && !row.done) {
                    val gold = lead == QueueGold.DONE
                    Text(QueueGold.DONE, style = MekaType.itemMeta, color = if (gold) Meka.colors.accent else Meka.colors.textPrimary,
                        modifier = Modifier.clickable(role = Role.Button) {
                            haptics.light()
                            scope.launch { runCatching { core.queueDone(id, true) } }
                            onBack()
                        }.minTouch().semantics { contentDescription = "Done: ${row.title}"; litGold = gold })
                }
                if (row != null) {
                    val gold = lead == ReaderRules.OPEN_ONLINE
                    Text(ReaderRules.OPEN_ONLINE, style = MekaType.itemMeta, color = if (gold) Meka.colors.accent else Meka.colors.textSecondary,
                        modifier = Modifier.clickable(role = Role.Button) { haptics.tick(); open(context, row.url) }.minTouch()
                            .semantics { contentDescription = "Open ${row.title} online"; litGold = gold })
                }
            }
        }
    }
}

/** The tag the screen tests find the Train queue's add card by: + Add a link and, after a save, its said line. */
const val QUEUE_ADD_CARD_TAG = "queue-add-card"

/** The tag of the add card's said line ("Saved for the train: …"). */
const val QUEUE_SAID_TAG = "queue-said"
