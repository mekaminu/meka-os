package os.meka.android.news

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaPane
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.SmallPill
import os.meka.android.designsystem.UndoPill
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.lightCardEdge
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.designsystem.sharedTitleInPane
import os.meka.android.ask.LifePageHeader
import os.meka.android.ask.litGold
import os.meka.android.goals.GoalAddRowView
import os.meka.android.goals.LineAddSheetView
import os.meka.android.notify.NotifyChoiceRowView
import os.meka.android.notify.NotifyChoiceSheetView
import os.meka.android.shell.MoreItem
import os.meka.android.shell.SharedMotion
import os.meka.android.calendar.EventDetailPane
import os.meka.core.domain.BackLabelRules
import os.meka.core.domain.CalendarEvent
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.NewsChoiceRules
import os.meka.core.domain.NewsDetail
import os.meka.core.domain.NewsDetailFoot
import os.meka.core.domain.NewsGold
import os.meka.core.domain.NewsItem
import os.meka.core.domain.NewsLane
import os.meka.core.domain.NewsMatchday
import os.meka.core.domain.NewsRules
import os.meka.core.facade.MekaCore

/** A horizontal drag past this many dp moves to the next or previous story. */
private const val SWIPE_DP = 72f

/**
 * News (build plan M1, "News ticker + AI/tech sources", slice 1): Ask → More → News. The chosen topics as lanes,
 * Barça first, then AI, then the rest, each story once with its source and age; Topics unfolds its rows (synced with
 * the brief's): Topics, Spanish sources, Sources and Following each a row opening its sheet (walk-through week 5, A17). Tapping a story springs its detail sheet up: title, source and time, the feed's own summary as plain
 * text, "Read full story" (opens the browser, https only), and Previous/Next (buttons or a sideways swipe).
 * Headlines are untrusted (ADR-006): text only, nothing in MEKA acts on them.
 *
 * Slice 2: on matchday the place leads with the fixture ("Barça v Real Madrid · 21:00 · in 3 h"; tap for its detail),
 * and the Barça lane wears its own colour (the `barca` token). It also opens over Today from the command centre's
 * News, then [backLabel] says where back goes and [startStoryId] opens straight onto that story.
 *
 * Pictures (images slice): each story shows the picture its feed names, made small by the server and fetched from it
 * by key ([NewsThumb]); the detail leads with it. A tile with the source's initial stands in until it arrives.
 *
 * Found and fixing, week 8, A15: one gold thing at a time ([NewsGold]): Mark all read while something is new, "+ Follow a
 * name or word" while Topics is unfolded, Topics when the page is empty for want of them, and Read full story in a
 * story. Close and Topics lead the page, the title has its ⓘ, and every story is a card.
 *
 * Full news hub, slice 1: a dot (the strong ink) marks a story not read yet (Barça's colour on Barça); opening it marks it read on
 * both apps and its dot and title fade to the quieter colours. Over the lanes "12 new · 6 read" with **Mark all read**
 * (Undo for 6 s); each lane's name carries "3 new". In a story, **Save for the train** puts its link in the train
 * queue, then "✓ In your train queue".
 *
 * Motion: lanes stagger in 40 ms apart; pictures cross-fade in over their tiles; Topics' rows unfold in place and a ticked topic or source blends its dot with a tick
 * haptic; the detail springs up from the bottom; Previous/Next slide the story across the way you moved with a tick
 * haptic. Reduced motion: cross-fades only.
 */
@Composable
fun NewsPane(core: MekaCore, onClose: () -> Unit, backLabel: String = BackLabelRules.CLOSE, startStoryId: String? = null) {
    val place by core.newsPlace.collectAsState()
    val scope = rememberCoroutineScope()
    val haptics = rememberMekaHaptics()
    var topicsOpen by rememberSaveable { mutableStateOf(false) }
    var infoOpen by rememberSaveable { mutableStateOf(false) }
    val lead = NewsGold.lead(place, topicsOpen)
    var openId by rememberSaveable { mutableStateOf(startStoryId) }
    // The match's detail; the last one is kept while the pane leaves.
    var eventOpen by remember { mutableStateOf<CalendarEvent?>(null) }
    var eventShown by remember { mutableStateOf<CalendarEvent?>(null) }
    if (eventOpen != null) eventShown = eventOpen
    // Full news hub, slice 1: "Marked 12 read" with Undo for a few seconds after Mark all read.
    var markedLine by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(markedLine) { if (markedLine != null) { delay(6_000); markedLine = null } }
    // Full news hub, slice 3: what Follow just did ("Stopped following …" with Undo, or why nothing was followed; a
    // follow that lands says nothing, week 9 A9: the Following row naming it is the answer).
    var followNote by remember { mutableStateOf<String?>(null) }
    var unfollowed by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(followNote) { if (followNote != null) { delay(6_000); followNote = null; unfollowed = null } }
    // Full news hub, slice 5: which feeds aren't coming through (the server's list, at most every 10 minutes).
    LaunchedEffect(Unit) { core.refreshNewsSources() }
    // Walk-through week 5, A17: Spanish sources' On · Off sheet.
    var spanishOpen by remember { mutableStateOf(false) }
    if (spanishOpen) NotifyChoiceSheetView(
        NewsChoiceRules.spanishSheet(place.spanishSources),
        onChoose = { name -> NewsChoiceRules.named(place.spanishSources, name)?.let { on -> scope.launch { runCatching { core.setNewsSpanish(on) } } } },
        onClose = { spanishOpen = false },
    )
    // Walk-through week 5, A17: Topics' and Sources' sheets of ticks (several lit; a tap writes what the chip wrote).
    var topicsSheetOpen by remember { mutableStateOf(false) }
    var sourcesSheetOpen by remember { mutableStateOf(false) }
    if (topicsSheetOpen) NotifyChoiceSheetView(
        NewsChoiceRules.topicsSheet(place.topics),
        onChoose = { name -> NewsChoiceRules.topicNamed(place.topics, name)?.let { t -> scope.launch { runCatching { core.setNewsTopic(t.id, !t.chosen) } } } },
        onClose = { topicsSheetOpen = false },
        several = true,
    )
    if (sourcesSheetOpen) NotifyChoiceSheetView(
        NewsChoiceRules.sourcesSheet(place.sources),
        onChoose = { name -> NewsChoiceRules.sourceNamed(place.sources, name)?.let { src -> scope.launch { runCatching { core.setNewsSource(src.name, !src.on) } } } },
        onClose = { sourcesSheetOpen = false },
        several = true,
    )
    // Walk-through week 5, A17: the Following list and the Follow sheet.
    var followingOpen by remember { mutableStateOf(false) }
    var followAdding by rememberSaveable { mutableStateOf(false) }
    if (followingOpen) NotifyChoiceSheetView(
        NewsChoiceRules.followingSheet(place.follows),
        onChoose = { name ->
            NewsChoiceRules.unfollowNamed(place.follows, name)?.let { f ->
                scope.launch {
                    if (runCatching { core.newsUnfollow(f) }.getOrDefault(false)) { unfollowed = f; followNote = "Stopped following $f" }
                }
            }
        },
        onClose = { followingOpen = false },
    )
    if (followAdding) LineAddSheetView(
        NewsChoiceRules.followSheet, canAdd = NewsChoiceRules::canFollow, maxLength = NewsRules.MAX_FOLLOW_CHARS * 4,
        onAdd = { typed -> scope.launch { unfollowed = null; followNote = runCatching { core.newsFollow(typed) }.getOrNull() } },
        onClose = { followAdding = false },
    )
    BackHandler(enabled = openId != null && eventOpen == null) { openId = null }
    BackHandler(enabled = eventOpen != null) { eventOpen = null }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = MekaSpace.gutter, vertical = MekaSpace.l),
            verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
        ) {
            item(key = "close") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(backLabel, style = MekaType.itemMeta, color = inkOr(NewsGold.CLOSE_IS_GOLD),
                        modifier = Modifier.clickable(role = Role.Button) { onClose() }.semantics { litGold = NewsGold.CLOSE_IS_GOLD }.minTouch())
                    // Quality gate slice 43: a 48 dp touch, like every other button (it was the words plus 4 dp).
                    val gold = lead == NewsGold.Lead.TOPICS
                    Text(if (topicsOpen) "Done" else "Topics", style = MekaType.itemMeta, color = inkOr(gold),
                        modifier = Modifier.testTag("news-topics").clickable(role = Role.Button) { topicsOpen = !topicsOpen }
                            .semantics { litGold = gold }.minTouch().padding(horizontal = MekaSpace.xs))
                }
            }
            item(key = "title") {
                Box(Modifier.padding(bottom = MekaSpace.xs)) {
                    // The title arrives from Ask's More row.
                    LifePageHeader(
                        // Found and fixing week 9, A12 (g13 8): the ⓘ also says where the stories come from.
                        "News", place.info, infoOpen,
                        titleModifier = Modifier.sharedTitleInPane(SharedMotion.paneKey(MoreItem.NEWS)).appear(rememberAppearance(0)),
                        onInfo = { haptics.tick(); infoOpen = !infoOpen },
                        onAdd = null,
                    )
                }
            }
            item(key = "topics") {
                AnimatedVisibility(
                    visible = topicsOpen,
                    enter = if (Meka.reducedMotion) fadeIn(MekaMotion.appear(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false)),
                    exit = if (Meka.reducedMotion) fadeOut(MekaMotion.appear(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false)),
                ) {
                    Column(Modifier.padding(bottom = MekaSpace.m)) {
                        // Walk-through week 5, A17: the topics are one "Topics" · "Barça, AI +2" › row opening ticks,
                        // not an open wall of chips.
                        Box(Modifier.testTag(NEWS_TOPICS_ROW_TAG)) {
                            NotifyChoiceRowView(NewsChoiceRules.topicsRow(place.topics)) { topicsSheetOpen = true }
                        }
                        // English only by default (Fold review 2026-10-09 07:26). Walk-through week 5, A17: Spanish
                        // sources is a card row ("Spanish sources" · "Off" ›) opening On · Off, not an open chip row.
                        Box(Modifier.padding(top = MekaSpace.m)) {
                            NotifyChoiceRowView(NewsChoiceRules.spanishRow(place.spanishSources)) { spanishOpen = true }
                        }
                        // Found and fixing week 9, A12 (g13 8): the paragraph naming every source is behind the title's
                        // ⓘ now ([NewsPlace.info]); the Sources row's sheet names each one with its switch.
                        // Full news hub, slice 2: a switch per source in the chosen topics; off leaves its stories out
                        // of News, the ticker and the brief on both apps. The chip's colour blends like a topic's.
                        // Walk-through week 5, A17: one "Sources" · "All on" › row opening ticks, not a block of chips.
                        NewsChoiceRules.sourcesRow(place.sources)?.let { row ->
                            Box(Modifier.padding(top = MekaSpace.m).testTag(NEWS_SOURCES_ROW_TAG)) {
                                NotifyChoiceRowView(row) { sourcesSheetOpen = true }
                            }
                            place.sourcesLine?.let { line ->
                                Text(LoneWordGlue.kept(line), style = MekaType.caption, color = Meka.colors.textTertiary, modifier = Modifier.padding(top = MekaSpace.xxs))
                            }
                        }
                        // Full news hub, slice 3: words and names he follows; a story naming one leads News (any topic),
                        // the ticker and the brief. Walk-through week 5, A17: no open chip row or box on the page — the
                        // names are one "Following" · "Arsenal, Lamine Yamal" › row opening the list (choosing one
                        // stops following it, with Undo), and "+ Follow a name or word" opens the Follow sheet.
                        NewsChoiceRules.followingRow(place.follows)?.let { row ->
                            Box(Modifier.padding(top = MekaSpace.m).testTag(NEWS_FOLLOWING_ROW_TAG)) {
                                NotifyChoiceRowView(row) { followingOpen = true }
                            }
                        }
                        if (place.canFollowMore) {
                            Box(Modifier.padding(top = if (place.follows.isEmpty()) MekaSpace.m else MekaSpace.xs)) {
                                val gold = lead == NewsGold.Lead.FOLLOW
                                GoalAddRowView(NewsChoiceRules.followRow, Modifier.testTag(NEWS_FOLLOW_ROW_TAG).semantics { litGold = gold }, gold = gold) { followAdding = true }
                            }
                        }
                        AnimatedContent(followNote, label = "follow-note") { note ->
                            if (note == null) {
                                // Walk-through week 6, A17: only at the most (the card above says what following does).
                                place.followsLine?.let { line ->
                                    Text(LoneWordGlue.kept(line), style = MekaType.caption, color = Meka.colors.textTertiary, modifier = Modifier.padding(top = MekaSpace.xxs))
                                }
                            } else {
                                Row(Modifier.padding(top = MekaSpace.xxs), verticalAlignment = Alignment.CenterVertically) {
                                    Text(LoneWordGlue.kept(note), style = MekaType.caption, color = inkOr(NewsGold.NOTE_IS_GOLD), modifier = Modifier.weight(1f))
                                    unfollowed?.let { name ->
                                        UndoPill(Modifier.semantics { litGold = NewsGold.NOTE_IS_GOLD }, ink = inkOr(NewsGold.NOTE_IS_GOLD)) {
                                            haptics.tick()
                                            scope.launch { runCatching { core.newsFollow(name) }; unfollowed = null; followNote = null }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            place.unreadLine?.let { line ->
                item(key = "unread") {
                    UnreadRow(line, place.canMarkAllRead, lead == NewsGold.Lead.MARK_ALL_READ, markedLine, Modifier.padding(bottom = MekaSpace.m).animateItem().appear(rememberAppearance(1)),
                        markAll = {
                            haptics.tick()
                            scope.launch {
                                val n = runCatching { core.newsMarkAllRead() }.getOrDefault(0)
                                if (n > 0) markedLine = "Marked $n read"
                            }
                        },
                        undo = {
                            haptics.tick()
                            scope.launch { runCatching { core.newsUndoAllRead() }; markedLine = null }
                        },
                    )
                }
            }
            place.matchday?.let { md ->
                item(key = "matchday") {
                    MatchdayRow(md, Modifier.padding(bottom = MekaSpace.m).animateItem().appear(rememberAppearance(1))) {
                        haptics.tick(); eventOpen = md.event
                    }
                }
            }
            place.emptyLine?.let { line ->
                item(key = "empty") {
                    Text(LoneWordGlue.kept(line), style = MekaType.itemMeta, color = Meka.colors.textTertiary, modifier = Modifier.appear(rememberAppearance(1)))
                }
            }
            place.lanes.forEachIndexed { i, lane ->
                item(key = "lane-" + lane.topicId) {
                    LaneHeader(lane, Modifier.padding(top = if (i == 0) 0.dp else MekaSpace.l).animateItem().appear(rememberAppearance(1 + i)))
                }
                items(lane.items, key = { "n-" + it.id }) { n ->
                    StoryRow(core, n, Modifier.animateItem().appear(rememberAppearance(1 + i))) { haptics.tick(); openId = n.id }
                }
            }
            // Full news hub, slice 2: a chosen topic with nothing to show says why, after the lanes. Week 9 A11 (g13 9):
            // one raised card, a line each, not bare lines under the last lane (`NewsRules.QUIET_IN_CARD`).
            if (place.quiet.isNotEmpty()) {
                item(key = "quiet") {
                    Column(
                        Modifier.padding(top = MekaSpace.l).animateItem().appear(rememberAppearance(1 + place.lanes.size))
                            .fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised)
                            .lightCardEdge(RoundedCornerShape(MekaRadius.m))
                            .testTag(NEWS_QUIET_CARD_TAG)
                            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
                        verticalArrangement = Arrangement.spacedBy(MekaSpace.xxs),
                    ) {
                        place.quiet.forEach { line ->
                            Text(LoneWordGlue.kept(line), style = MekaType.itemMeta, color = Meka.colors.textSecondary)
                        }
                    }
                }
            }
        }

        MekaPane(visible = openId != null) {
            // Keep showing the last story while the sheet drops away.
            val detail = remember(openId, place) { openId?.let { place.detail(it) } }
            val last = remember { arrayOfNulls<NewsDetail>(1) }
            if (detail != null) last[0] = detail
            (detail ?: last[0])?.let { d ->
                NewsDetailSheet(core, d, onClose = { openId = null }) { id -> haptics.tick(); openId = id }
            }
        }
        MekaPane(visible = eventOpen != null) {
            eventShown?.let { e -> EventDetailPane(core, e, onClose = { eventOpen = null }) }
        }
    }
}

/**
 * Matchday: a card in the Barça colour leading the place ("MATCHDAY" or "ON NOW", then "Barça v Real Madrid · 21:00 ·
 * in 3 h"); the line cross-fades as the time moves on; tap opens the fixture's detail.
 */
@Composable
private fun MatchdayRow(md: NewsMatchday, modifier: Modifier, open: () -> Unit) {
    val reducedLine = Meka.reducedMotion
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised)
            .lightCardEdge(RoundedCornerShape(MekaRadius.m))
            .clickable(role = Role.Button, onClickLabel = "Open the match") { open() }
            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.padding(end = MekaSpace.xs).size(8.dp).clip(CircleShape).background(Meka.colors.barca))
        Column(Modifier.weight(1f)) {
            Text(if (md.live) "ON NOW" else "MATCHDAY", style = MekaType.sectionLabel, color = Meka.colors.barca)
            AnimatedContent(
                targetState = md.line,
                transitionSpec = { fadeIn(MekaMotion.appear(reducedLine)) togetherWith fadeOut(MekaMotion.appear(reducedLine)) },
                label = "matchday-line",
            ) { line -> Text(line, style = MekaType.body, color = Meka.colors.textPrimary) }
        }
    }
}

/**
 * "12 new · 6 read" with Mark all read (the list's one gold, unless Topics is unfolded) while anything is new; after it, "Marked 12 read" with Undo. The line
 * and the action cross-fade.
 */
@Composable
private fun UnreadRow(line: String, canMark: Boolean, markIsGold: Boolean, marked: String?, modifier: Modifier, markAll: () -> Unit, undo: () -> Unit) {
    val reduced = Meka.reducedMotion
    AnimatedContent(
        targetState = marked to (line to canMark),
        transitionSpec = { fadeIn(MekaMotion.appear(reduced)) togetherWith fadeOut(MekaMotion.appear(reduced)) },
        modifier = modifier.fillMaxWidth(),
        label = "news-unread",
    ) { (m, l) ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(LoneWordGlue.kept(m ?: l.first), style = MekaType.itemMeta, color = if (m != null) inkOr(NewsGold.NOTE_IS_GOLD) else Meka.colors.textSecondary, modifier = Modifier.weight(1f))
            val action = when {
                m != null -> "Undo" to undo
                l.second -> "Mark all read" to markAll
                else -> null
            }
            action?.let { (label, go) ->
                val gold = if (m != null) NewsGold.NOTE_IS_GOLD else markIsGold
                SmallPill(label, inkOr(gold), label, Modifier.semantics { litGold = gold }.padding(start = MekaSpace.xs), compact = true) { go() }
            }
        }
    }
}

@Composable
private fun LaneHeader(lane: NewsLane, modifier: Modifier) {
    Column(modifier.fillMaxWidth()) {
        if (lane.isBarca) {
            Text(lane.label.uppercase() + (lane.unreadLabel?.let { " · " + it.uppercase() } ?: ""),
                style = MekaType.sectionLabel, color = Meka.colors.barca,
                modifier = Modifier.padding(bottom = MekaSpace.xxs).testTag("news-lane-header"))
        } else {
            // Quality gate slice 44: the grey name and the stronger count are one text, so they share a baseline (as two
            // texts in a centred row the label's bottom padding lifted "AI" above "· 2 NEW").
            val tertiary = Meka.colors.textTertiary
            val count = inkOr(NewsGold.NEW_IS_GOLD)
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = tertiary)) { append(lane.label.uppercase()) }
                    lane.unreadLabel?.let { withStyle(SpanStyle(color = count)) { append(" · " + it.uppercase()) } }
                },
                style = MekaType.sectionLabel, color = tertiary,
                modifier = Modifier.padding(bottom = MekaSpace.xxs).testTag("news-lane-header"),
            )
        }
        if (lane.sources.isNotEmpty()) Text(LoneWordGlue.kept(lane.sources), style = MekaType.caption, color = Meka.colors.textTertiary)
    }
}

/**
 * A story, its own card: a small dot (Barça's colour on Barça stories), the title (regular weight: news is context, not something to
 * act on), "Sport · 2 h ago", and its picture on the right (the source's tile until it arrives, or when there is none).
 */
@Composable
private fun StoryRow(core: MekaCore, n: NewsItem, modifier: Modifier, open: () -> Unit) {
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised)
            .lightCardEdge(RoundedCornerShape(MekaRadius.m))
            .clickable(role = Role.Button, onClickLabel = "Open story") { open() }
            .testTag(NEWS_STORY_TAG)
            // 8 dp inside, so the picture sits evenly in its corner and "MIT Technology Review · 5 h ago" keeps one line on the cover.
            .padding(MekaSpace.xs),
        verticalAlignment = Alignment.Top,
    ) {
        // Full news hub, slice 1: the strong ink (Barça's colour) while new, the quiet colour once read; the change blends.
        val dot by animateColorAsState(
            when {
                n.read -> Meka.colors.textTertiary.copy(alpha = 0.4f)
                n.topic == "barca" -> Meka.colors.barca
                else -> inkOr(NewsGold.NEW_IS_GOLD)
            },
            MekaMotion.appear(Meka.reducedMotion), label = "news-dot",
        )
        val titleColour by animateColorAsState(if (n.read) Meka.colors.textSecondary else Meka.colors.textPrimary, MekaMotion.appear(Meka.reducedMotion), label = "news-title")
        Box(Modifier.padding(top = 7.dp, end = MekaSpace.xs).size(6.dp).clip(CircleShape) // rhythm: ok (centres the dot on the title's first line)
            .background(dot))
        Column(Modifier.weight(1f).semantics { if (!n.read) contentDescription = "New. ${n.title}" }) {
            Text(n.title, style = MekaType.body, color = titleColour)
            Text(LoneWordGlue.kept(n.meta), style = MekaType.caption, color = Meka.colors.textTertiary)
        }
        NewsThumb(core, n, Modifier.padding(start = MekaSpace.xs, top = 2.dp).size(width = 72.dp, height = 54.dp), gold = NewsGold.TILE_IS_GOLD) // rhythm: ok (lines the picture up with the title)
    }
}

/**
 * The detail sheet: the story with its summary, "Read full story", Previous/Next. A sideways swipe moves too; the
 * story slides across the way you moved (reduced motion: cross-fade).
 */
@Composable
private fun NewsDetailSheet(core: MekaCore, d: NewsDetail, onClose: () -> Unit, go: (String) -> Unit) {
    val uriHandler = LocalUriHandler.current
    val reduced = Meka.reducedMotion
    var dragged by remember { mutableStateOf(0f) }
    val swipePx = SWIPE_DP
    val scope = rememberCoroutineScope()
    // Full news hub, slice 1: opening a story marks it read on both apps; Save for the train's answer under its button.
    LaunchedEffect(d.item.id) { runCatching { core.newsOpened(d.item.id) } }
    var savedLine by remember(d.item.id) { mutableStateOf<Pair<String, Boolean>?>(null) }

    Column(
        Modifier.fillMaxSize().testTag(NEWS_DETAIL_TAG).padding(horizontal = MekaSpace.gutter, vertical = MekaSpace.l)
            .pointerInput(d.item.id) {
                detectHorizontalDragGestures(
                    onDragStart = { dragged = 0f },
                    onDragEnd = {
                        val threshold = swipePx * density
                        when {
                            dragged < -threshold -> d.nextId?.let(go)
                            dragged > threshold -> d.previousId?.let(go)
                        }
                        dragged = 0f
                    },
                ) { _, amount -> dragged += amount }
            },
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Close", style = MekaType.itemMeta, color = inkOr(NewsGold.CLOSE_IS_GOLD),
                modifier = Modifier.clickable(role = Role.Button) { onClose() }.semantics { litGold = NewsGold.CLOSE_IS_GOLD }.minTouch())
            Spacer(Modifier.weight(1f))
            Text(d.position, style = MekaType.caption, color = Meka.colors.textTertiary)
        }
        AnimatedContent(
            targetState = d,
            transitionSpec = {
                if (reduced) fadeIn(MekaMotion.appear(true)) togetherWith fadeOut(MekaMotion.appear(true))
                else {
                    val dir = if (initialState.index() <= targetState.index()) 1 else -1
                    (slideInHorizontally(MekaMotion.expand(false)) { w -> dir * w / 8 } + fadeIn(MekaMotion.appear(false))) togetherWith
                        (slideOutHorizontally(MekaMotion.expand(false)) { w -> -dir * w / 8 } + fadeOut(MekaMotion.appear(false)))
                }
            },
            contentKey = { it.item.id },
            // Week 9 A10 (g13 15): the story is only as tall as itself, so Previous · Next follow a headline-only story
            // instead of sitting under an empty band; a long story still fills the room and scrolls above them.
            modifier = Modifier.weight(1f, fill = !NewsDetailFoot.NAV_FOLLOWS_STORY).fillMaxWidth(),
            label = "news-detail",
        ) { s ->
            Column(
                (if (NewsDetailFoot.NAV_FOLLOWS_STORY) Modifier.fillMaxWidth() else Modifier.fillMaxSize())
                    .verticalScroll(rememberScrollState()).padding(top = MekaSpace.m).testTag(NEWS_DETAIL_STORY_TAG),
            ) {
                // The story's picture leads when it has one (16:9, cropped), cross-fading in over the source's tile.
                if (s.item.imageKey != null) {
                    NewsThumb(
                        core, s.item, Modifier.fillMaxWidth().aspectRatio(16f / 9f).padding(bottom = MekaSpace.l),
                        corner = MekaRadius.m, initialStyle = MekaType.greeting, gold = NewsGold.TILE_IS_GOLD, // type: ok (the tile's initial, a glyph)
                    )
                }
                Text(s.item.title, style = MekaType.nowTitle, color = Meka.colors.textPrimary)
                Text(LoneWordGlue.kept(s.item.meta), style = MekaType.itemMeta, color = Meka.colors.textSecondary, modifier = Modifier.padding(top = MekaSpace.xs))
                Spacer(Modifier.height(MekaSpace.l))
                Text(
                    // Quality gate slice 43: without a link it never says to read the full story (there's no button).
                    s.item.summary ?: LoneWordGlue.kept(NewsRules.noSummary(s.item.source, hasLink = s.item.url != null)),
                    style = MekaType.body, color = if (s.item.summary != null) Meka.colors.textPrimary else Meka.colors.textTertiary,
                )
                val url = s.item.url
                if (url != null) {
                    Text(
                        "Read full story", style = MekaType.itemTitle, color = Meka.colors.onAccent, // type: ok (a filled button: slice 4)
                        modifier = Modifier.padding(top = MekaSpace.xl).fillMaxWidth().clip(RoundedCornerShape(MekaRadius.pill))
                            .background(Meka.colors.accent)
                            .clickable(role = Role.Button) { runCatching { uriHandler.openUri(url) } }
                            .semantics { contentDescription = "Read full story on ${s.item.source}, opens the browser"; litGold = NewsGold.READ_IS_GOLD }
                            .padding(horizontal = MekaSpace.l, vertical = MekaSpace.m),
                    )
                }
                // Save for the train (full news hub, slice 1): the link into the train queue, on both apps.
                if (s.item.url != null) {
                    AnimatedContent(
                        targetState = s.item.queued to savedLine,
                        transitionSpec = { fadeIn(MekaMotion.appear(reduced)) togetherWith fadeOut(MekaMotion.appear(reduced)) },
                        modifier = Modifier.padding(top = MekaSpace.m).fillMaxWidth(),
                        label = "news-train",
                    ) { (queued, line) ->
                        when {
                            line != null && line.second -> Text(line.first, style = MekaType.itemMeta, color = inkOr(NewsGold.NOTE_IS_GOLD))
                            queued -> Text("✓ In your train queue" + (line?.let { "" } ?: " · Ask → Daily → Train queue"), style = MekaType.itemMeta, color = Meka.colors.textSecondary)
                            else -> Text(
                                "Save for the train", style = MekaType.itemMeta, color = inkOr(NewsGold.STORY_ACTION_IS_GOLD),
                                modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.surfaceRaised)
                                    .clickable(role = Role.Button) {
                                        scope.launch {
                                            val r = runCatching { core.newsForTrain(s.item.id) }.getOrNull()
                                            savedLine = r?.let { it.line to it.refused }
                                        }
                                    }
                                    .semantics { litGold = NewsGold.STORY_ACTION_IS_GOLD }
                                    .minTouch().padding(horizontal = MekaSpace.l),
                            )
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = NewsDetailFoot.NAV_GAP_DP.dp).testTag(NEWS_DETAIL_NAV_TAG), horizontalArrangement = Arrangement.SpaceBetween) {
            NavButton("‹ Previous", d.previousId) { go(it) }
            NavButton("Next ›", d.nextId) { go(it) }
        }
    }
}

/** The accent where [NewsGold] says gold, else the page's strong ink. */
@Composable
private fun inkOr(gold: Boolean): Color = if (gold) Meka.colors.accent else Meka.colors.textPrimary

/** "3 of 18" → 3. */
private fun NewsDetail.index(): Int = position.substringBefore(' ').toIntOrNull() ?: 0

@Composable
private fun NavButton(label: String, id: String?, go: (String) -> Unit) {
    Text(
        label, style = MekaType.itemMeta, color = if (id != null) inkOr(NewsGold.STORY_ACTION_IS_GOLD) else Meka.colors.textTertiary,
        modifier = Modifier.clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.surfaceRaised)
            .then(if (id != null) Modifier.clickable(role = Role.Button) { go(id) } else Modifier)
            .semantics { litGold = id != null && NewsGold.STORY_ACTION_IS_GOLD }
            .minTouch().padding(horizontal = MekaSpace.l),
    )
}

/** The tags the screen tests find News's Following row and "+ Follow a name or word" row by. */
const val NEWS_FOLLOWING_ROW_TAG = "news-following-row"
const val NEWS_TOPICS_ROW_TAG = "news-topics-row"
const val NEWS_SOURCES_ROW_TAG = "news-sources-row"
const val NEWS_FOLLOW_ROW_TAG = "news-follow-row"

/** The tags of a story's card on the list and of an opened story's page. */
const val NEWS_STORY_TAG = "news-story"

/** Week 9 A11: the raised card holding the chosen topics with nothing to show. */
const val NEWS_QUIET_CARD_TAG = "news-quiet-card"
const val NEWS_DETAIL_TAG = "news-detail-page"

/** The tags of an opened story's scrolling body and of its Previous · Next row (week 9 A10's band check). */
const val NEWS_DETAIL_STORY_TAG = "news-detail-story"
const val NEWS_DETAIL_NAV_TAG = "news-detail-nav"
