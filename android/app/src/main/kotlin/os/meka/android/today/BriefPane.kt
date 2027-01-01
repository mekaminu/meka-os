package os.meka.android.today

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import os.meka.android.designsystem.minTouchSquare
import os.meka.core.domain.AiFeatureRules
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.minTouchInPlace
import androidx.compose.foundation.layout.wrapContentHeight
import os.meka.android.designsystem.MekaType
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.android.notify.NotifyChoiceRowView
import os.meka.android.notify.NotifyChoiceSheetView
import os.meka.core.domain.BriefLengthChoiceRules
import os.meka.android.ask.MekaSpeaker
import os.meka.android.ask.litGold
import os.meka.core.domain.BriefGold
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import os.meka.core.domain.AiFeature
import os.meka.core.domain.BriefDayLine
import os.meka.core.domain.BriefFollowOnRules
import os.meka.core.domain.BriefHeadline
import os.meka.core.domain.BriefLine
import os.meka.core.domain.DueState
import os.meka.core.domain.InstantTaskRules
import os.meka.core.domain.LoneWordGlue
import os.meka.android.designsystem.EasedText
import os.meka.core.domain.MorningBriefView
import os.meka.core.domain.NewsChoiceRules
import os.meka.core.domain.TaskMove
import os.meka.core.domain.WaitingItem
import os.meka.core.facade.MekaCore
import os.meka.android.shell.SharedMotion
import os.meka.android.designsystem.sharedTitleInPane

/** How long the "Got it" check stays before the pane drops away. */
private const val GOT_IT_HOLD_MS = 600L

/**
 * Morning brief (build plan M1): today at a glance (work hours, events and what's planned or due, in time order),
 * what you're waiting on, what needs you on your lists, habits and a running fast, and headlines from the news topics
 * chosen on the "Topics" row, which opens a sheet of ticks (synced; tapping one opens the article in the browser). "Got it" puts the card away here
 * and on the Mac until tomorrow morning; so does closing the pane once it has been open long enough to read
 * ([os.meka.core.domain.BriefRules.READ_AFTER_MS], Calm Today). Nothing in the brief changes anything but the topic choice.
 *
 * Motion: sections stagger in 40 ms apart; chases due today are lit in the accent colour; the Topics sheet rises from
 * the bottom and a ticked topic blends its dot with a tick haptic; Got it pops a check (spring) with a light haptic and the pane drops
 * away. Reduced motion: cross-fades only.
 */
@Composable
fun BriefPane(
    core: MekaCore, onClose: () -> Unit, readAloud: Boolean = false, onTalkAfter: (() -> Unit)? = null,
    closeLabel: String = os.meka.core.domain.BedsideBackRules.OVER_APP,
) {
    val v by core.briefView.collectAsState()
    // One name everywhere: About you's name (none: the greeting leaves it out).
    val about by core.aboutYouView.collectAsState()
    val scope = rememberCoroutineScope()
    val haptics = rememberMekaHaptics()
    // Taps feel instant (InstantTaskRules): a ticked task leaves Focus and Today in the same frame; a failed write puts
    // it back and the Today section says why.
    val taps by TaskTaps.taps.collectAsState()
    val focusLines = remember(v, taps) { InstantTaskRules.lines(v.focusLines, taps) }
    val dayLines = remember(v, taps) { InstantTaskRules.lines(v.dayLines, taps) }
    var failed by remember { mutableStateOf<String?>(null) }
    val tick: (String) -> Unit = { id -> failed = null; TaskTaps.move(scope, id, TaskMove.DONE, { failed = it }) { core.complete(id) } }
    val context = LocalContext.current
    // Listen (Weather and a voice, slice 8): MEKA reads the brief aloud in its voice, else the phone's own.
    val speaker = remember { MekaSpeaker(context, core, scope) }
    DisposableEffect(speaker) { onDispose { speaker.release() } }
    // Calm Today: open long enough to read counts as read, so Today's card folds away once the pane has dropped away
    // (on the core's own scope: this pane's is ending). A glance leaves the card.
    DisposableEffect(Unit) {
        val openedAt = SystemClock.elapsedRealtime()
        onDispose { core.briefClosed("Fold", SystemClock.elapsedRealtime() - openedAt) }
    }
    // Slice 2: MEKA's AI writes the brief from its facts (at most 6 s, "One moment…" on the pill), else MEKA's own.
    var preparing by remember { mutableStateOf<Job?>(null) }
    fun listen() {
        preparing?.cancel()
        preparing = scope.launch {
            val text = core.briefScript()
            preparing = null
            // Slice 7: a read that runs to its end ("Say “plan my day” or “more news”") hands over to Talk for 8 s,
            // when the microphone is already allowed (the brief never asks for it).
            speaker.say(text, reading = true) {
                val mic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                if (onTalkAfter != null && BriefFollowOnRules.handOff(text, finished = true, micAllowed = mic)) onTalkAfter()
            }
        }
    }
    // After the wake alarm the brief reads itself once it has something to say.
    var autoRead by rememberSaveable { mutableStateOf(readAloud) }
    LaunchedEffect(autoRead, v.dateLabel) {
        if (autoRead && v.dateLabel.isNotEmpty()) {
            autoRead = false
            listen()
        }
    }
    var aiLine by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { aiLine = runCatching { core.aiFeatureLine(AiFeature.BRIEF) }.getOrNull() }
    var aiInfo by rememberSaveable { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    var topicsOpen by rememberSaveable { mutableStateOf(false) }
    val uriHandler = LocalUriHandler.current

    LazyColumn(
        Modifier.fillMaxSize(),
        // Walk-through 2026-12-13 A7 (g5a 6): the foot clears the navigation bar, so Done never sits at the screen's edge.
        contentPadding = PaddingValues(
            start = MekaSpace.gutter, end = MekaSpace.gutter, top = MekaSpace.l,
            bottom = MekaSpace.l + WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
        ),
        verticalArrangement = Arrangement.spacedBy(MekaSpace.xs),
    ) {
        item(key = "close") {
            // "Close" over the app, "‹ Clock" over the bedside clock (BedsideBackRules, A22).
            // Walk-through 2026-12-06 A15: Close in the strong ink; Got it is the page's one gold.
            Text(closeLabel, style = MekaType.itemMeta, color = if (BriefGold.CLOSE_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary,
                modifier = Modifier.clickable(role = Role.Button) { onClose() }.semantics { litGold = BriefGold.CLOSE_IS_GOLD }.minTouch())
        }
        item(key = "title") {
            Column(Modifier.padding(bottom = MekaSpace.l).appear(rememberAppearance(0))) {
                // The title arrives from the brief card in Today (Four tabs, slice 3).
                Text(os.meka.core.domain.CallNameRules.opening(v.greeting, about.callName).removeSuffix("."), style = MekaType.greeting, color = Meka.colors.textPrimary,
                    modifier = Modifier.sharedTitleInPane(SharedMotion.paneKey(SharedMotion.BRIEF)))
                Text(LoneWordGlue.kept(listOfNotNull(v.dateLabel, v.workLine).joinToString(" · ")), style = MekaType.itemMeta,
                    color = Meka.colors.textSecondary, modifier = Modifier.padding(top = MekaSpace.xxs))
                // Car completeness slice 2: "MOT ran out Sat 31 Oct · book one before you drive", in red under the date.
                v.carLine?.let { Text(LoneWordGlue.kept(it), style = MekaType.caption, color = Meka.colors.critical, modifier = Modifier.padding(top = MekaSpace.xxs)) }
                // Protected time, slice 5: "Protected from 19:00 tonight" / "Protected all day · tasks wait for Mon 19 Oct".
                v.protectedLine?.let { Text(LoneWordGlue.kept(it), style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.padding(top = MekaSpace.xxs)) }
                // Today's weather (Weather slice 2): "9–15°, light rain from 15:00 — take a coat".
                v.weatherLine?.let { Text(LoneWordGlue.kept(it), style = MekaType.caption, color = Meka.colors.textSecondary, modifier = Modifier.padding(top = MekaSpace.xxs)) }
                // School rhythm, slice 2: "Theo: PE today".
                v.school?.let { Text(LoneWordGlue.kept(it.text), style = MekaType.caption, color = Meka.colors.textSecondary,
                    modifier = Modifier.padding(top = MekaSpace.xxs).semantics { contentDescription = it.spoken }) }
                Row(Modifier.padding(top = MekaSpace.m), verticalAlignment = Alignment.CenterVertically) {
                    ListenPill(speaking = speaker.speaking, preparing = preparing != null) {
                        when {
                            speaker.speaking -> { haptics.tick(); speaker.stop() }
                            preparing != null -> { haptics.tick(); preparing?.cancel(); preparing = null }
                            else -> { haptics.light(); listen() }
                        }
                    }
                    // Walk-through 2026-12-06 A15: how the brief is read without the AI is help, behind an ⓘ beside
                    // Listen (shown only while there is a line), never two open sentences under it.
                    AnimatedVisibility(aiLine != null, enter = fadeIn(MekaMotion.appear(Meka.reducedMotion)), exit = fadeOut(MekaMotion.appear(Meka.reducedMotion))) {
                        Text(
                            os.meka.core.domain.MoneyTabs.INFO, style = MekaType.body, color = Meka.colors.textTertiary,
                            modifier = Modifier.padding(start = MekaSpace.xs).clip(RoundedCornerShape(MekaRadius.pill))
                                .clickable(role = Role.Button) { haptics.tick(); aiInfo = !aiInfo }
                                .semantics {
                                    contentDescription = AiFeatureRules.infoSpoken(AiFeature.BRIEF)
                                    stateDescription = if (aiInfo) "Shown" else "Hidden"
                                }
                                .minTouchSquare().testTag(BRIEF_AI_INFO_TAG),
                        )
                    }
                }
                // AI layer completeness slice 3: while Navilife's AI can't write it, the ⓘ says how it's read instead,
                // unfolding under Listen on the expand spring (a fade in reduced motion).
                val reduced = Meka.reducedMotion
                AnimatedVisibility(
                    aiLine != null && aiInfo,
                    enter = if (reduced) fadeIn(MekaMotion.appear(true)) else expandVertically(MekaMotion.expand(false)) + fadeIn(MekaMotion.appear(false)),
                    exit = if (reduced) fadeOut(MekaMotion.appear(true)) else shrinkVertically(MekaMotion.expand(false)) + fadeOut(MekaMotion.appear(false)),
                ) {
                    Text(LoneWordGlue.kept(aiLine ?: ""), style = MekaType.caption, color = Meka.colors.textSecondary,
                        modifier = Modifier.padding(top = MekaSpace.xs).fillMaxWidth().clip(RoundedCornerShape(MekaRadius.s))
                            .background(Meka.colors.surfaceRaised).padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs)
                            .testTag(BRIEF_AI_LINE_TAG))
                }
                // Slice 3: how long the spoken brief is (synced): Short ~45 s · Standard ~90 s · Full ~3 min.
                // Walk-through week 5, A17: a "Length" · "Standard" row opening its sheet, not an open chip row; each
                // length in the sheet says how long it runs and what it names.
                var choosingLength by rememberSaveable { mutableStateOf(false) }
                NotifyChoiceRowView(
                    BriefLengthChoiceRules.row(v.lengths), Modifier.padding(top = MekaSpace.m).testTag(BRIEF_LENGTH_ROW_TAG),
                ) { haptics.tick(); choosingLength = true }
                if (choosingLength) NotifyChoiceSheetView(
                    BriefLengthChoiceRules.sheet(v.lengths),
                    onChoose = { name ->
                        BriefLengthChoiceRules.named(v.lengths, name)?.let { id ->
                            speaker.stop()
                            scope.launch { runCatching { core.setBriefLength(id) } }
                        }
                    },
                    onClose = { choosingLength = false },
                )
            }
        }

        // Walk-through 2026-11-22, A17 (g3b 10): the Brief was plain stacked text on black. Focus, Waiting on you,
        // Today, Waiting on, On your lists, Habits and Fasting, and Headlines are each one card ([ShutCard], as Shut
        // down's and Week ahead's are: the surface, the large radius, the Light edge, the words 16 dp in); a card
        // glides to its new height as a ticked row leaves (reduced motion: it snaps).

        // Slice 3: the focus the spoken brief names, with why, then the smaller ones counted and Needs you.
        if (focusLines.isNotEmpty() || v.focusMore != null || v.needsYouLine != null) {
            item(key = "focus") {
                BriefSection(Modifier.animateItem().appear(rememberAppearance(1))) {
                    SectionLabel("Focus")
                    focusLines.forEach { r -> key("f-" + r.id) { BriefDayRow(r, Modifier, tick) } }
                    listOfNotNull(v.focusMore, v.needsYouLine).forEach { line ->
                        Crossfade(line, animationSpec = MekaMotion.appear(Meka.reducedMotion), label = "focus-more") {
                            Text(LoneWordGlue.kept(it), style = MekaType.caption, color = Meka.colors.textTertiary, modifier = Modifier.padding(vertical = MekaSpace.xxs))
                        }
                    }
                }
            }
        }

        // Slice 4: who's waiting on you — urgent voice messages (lit), then what people asked for — as the brief says.
        if (v.asks.isNotEmpty()) {
            item(key = "asks") {
                BriefSection(Modifier.animateItem().appear(rememberAppearance(1))) {
                    SectionLabel("Waiting on you")
                    v.asks.forEach { a ->
                        key("k-" + a.id) {
                            Text(LoneWordGlue.kept(a.line), style = MekaType.body, color = if (a.urgent) Meka.colors.accent else Meka.colors.textPrimary,
                                modifier = Modifier.fillMaxWidth().padding(vertical = MekaSpace.xxs).semantics { contentDescription = a.spoken })
                        }
                    }
                }
            }
        }

        item(key = "day") {
            BriefSection(Modifier.animateItem().appear(rememberAppearance(1))) {
                SectionLabel("Today")
                Text(LoneWordGlue.kept(v.daySummary), style = MekaType.itemMeta, color = Meka.colors.textSecondary)
                // Week board slice 5 (A15: no second count): "3 carried over from earlier days · about 4h of tasks".
                v.planLine?.let { plan -> Text(LoneWordGlue.kept(plan), style = MekaType.itemMeta, color = Meka.colors.textSecondary) }
                // Week board item (10): "Friday is stacking up: Trip form, Council tax and Gym" in amber.
                v.pressureLine?.let { line -> Text(LoneWordGlue.kept(line), style = MekaType.itemMeta, color = Meka.colors.calendar3) }
                // A tick whose write failed: the task is back, and this says why.
                failed?.let { line -> Text(LoneWordGlue.kept(line), style = MekaType.itemMeta, color = Meka.colors.critical) }
                // Fold review 2026-10-09 07:26, item 7: titles on one left edge in the regular weight, a tick circle for a
                // task (completes it like Today's rows: ring, check, light haptic, then the row leaves), a dot for an event.
                dayLines.forEach { r -> key("d-" + r.id) { BriefDayRow(r, Modifier, tick) } }
            }
        }

        // Walk-through 2026-11-22 A15: the label and the rows say it; only chases the rows don't show are counted.
        if (v.waiting.isNotEmpty()) {
            item(key = "waiting") {
                BriefSection(Modifier.animateItem().appear(rememberAppearance(2))) {
                    SectionLabel("Waiting on")
                    v.waitingHead?.let { head -> Text(LoneWordGlue.kept(head), style = MekaType.itemMeta, color = Meka.colors.textSecondary) }
                    v.waiting.forEach { w -> key("w-" + w.id) { WaitingLine(w, Modifier) } }
                    if (v.waitingTotal > v.waiting.size) {
                        Text("+${v.waitingTotal - v.waiting.size} more in Lists", style = MekaType.caption, color = Meka.colors.textTertiary)
                    }
                }
            }
        }

        if (v.attention.isNotEmpty()) {
            item(key = "lists") {
                BriefSection(Modifier.animateItem().appear(rememberAppearance(3))) {
                    SectionLabel("On your lists")
                    v.attention.forEach { a -> key("a-" + a.id) { AttentionLine(a, Modifier) } }
                }
            }
        }

        // A15: habits and a running fast each under their own label, so the fast doesn't read as the habit.
        val you = listOfNotNull(v.habitsShown?.let { "Habits" to it }, v.fastingShown?.let { "Fasting" to it })
        if (you.isNotEmpty()) {
            item(key = "you") {
                BriefSection(Modifier.animateItem().appear(rememberAppearance(4))) {
                    you.forEachIndexed { i, (label, line) ->
                        SectionLabel(label, if (i > 0) Modifier.padding(top = MekaSpace.xs) else Modifier)
                        Text(LoneWordGlue.kept(line), style = MekaType.itemMeta, color = Meka.colors.textSecondary, modifier = Modifier.padding(vertical = MekaSpace.xxs))
                    }
                }
            }
        }

        item(key = "news") {
            BriefSection(Modifier.animateItem().appear(rememberAppearance(5))) {
                SectionLabel("Headlines")
                // Walk-through week 5, A17: the topics are one "Topics" · "Barça, AI +2" › row opening a sheet of ticks
                // (the same rules as News's, synced), not a Topics/Done toggle unfolding a wall of chips. Raised, as a
                // row inside a card is.
                Box(Modifier.padding(vertical = MekaSpace.xxs).testTag(BRIEF_TOPICS_ROW_TAG)) {
                    NotifyChoiceRowView(NewsChoiceRules.topicsRow(v.newsTopics), raised = true) { haptics.tick(); topicsOpen = true }
                }
                if (topicsOpen) NotifyChoiceSheetView(
                    NewsChoiceRules.topicsSheet(v.newsTopics),
                    onChoose = { name ->
                        NewsChoiceRules.topicNamed(v.newsTopics, name)?.let { t -> scope.launch { runCatching { core.setNewsTopic(t.id, !t.chosen) } } }
                    },
                    onClose = { topicsOpen = false },
                    several = true,
                )
                when {
                    v.newsTopics.none { it.chosen } -> NewsNote("No topics chosen. Open Topics to pick some.")
                    v.headlines.isEmpty() -> NewsNote("No headlines yet. They're fetched every hour.")
                }
                v.headlines.forEach { h ->
                    key("n-" + h.id) { HeadlineLine(h, Modifier) { url -> runCatching { uriHandler.openUri(url) } } }
                }
            }
        }

        // Slice 3: the one-liner the spoken brief closes with.
        item(key = "one-liner") {
            Text(LoneWordGlue.kept("“${v.oneLiner}”"), style = MekaType.body, color = Meka.colors.textSecondary,
                modifier = Modifier.padding(top = MekaSpace.xl).animateItem().appear(rememberAppearance(6)))
        }

        item(key = "got-it") {
            Column(Modifier.padding(top = MekaSpace.xl).animateItem().appear(rememberAppearance(6)), horizontalAlignment = Alignment.CenterHorizontally) {
                // Walk-through 2026-12-13 A7 (g5a 6): once read, one quiet "✓ Read for today" line over Done (as on the Mac),
                // not a second ✓ pill that read as another button.
                GotItCheck(visible = closing || v.seenToday)
                Spacer(Modifier.height(MekaSpace.m))
                if (!v.seenToday && !closing) {
                    BriefButton("Got it", filled = true) {
                        closing = true
                        haptics.light()
                        speaker.stop()
                        scope.launch {
                            runCatching { core.briefSeen("Fold") }
                            delay(GOT_IT_HOLD_MS)
                            onClose()
                        }
                    }
                } else {
                    BriefButton("Done", filled = false) { onClose() }
                }
            }
        }
        // The page's end: a whole gap under Done, which the screen test scrolls to so the foot is seen whole.
        item(key = "end") { Spacer(Modifier.fillMaxWidth().height(MekaSpace.xl).testTag(BRIEF_END_TAG)) }
    }
}

/**
 * "▶ Listen" under the date, "■ Stop" while MEKA reads; the label cross-fades as it changes, the pill presses in.
 * Reduced motion: the same short cross-fade.
 */
@Composable
private fun ListenPill(speaking: Boolean, preparing: Boolean = false, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val state = when { speaking -> 2; preparing -> 1; else -> 0 }
    // Walk-through 2026-12-01 A21: the 36 dp pill is drawn inside a whole 48 dp tap that bleeds into the gaps above and
    // below it, so the brief's title and first card stay where they were.
    Box(
        modifier.minTouchInPlace().clip(RoundedCornerShape(MekaRadius.pill))
            .semantics { stateDescription = when (state) { 2 -> "Reading the brief aloud"; 1 -> "Getting the brief ready"; else -> "" } }
            .clickable(role = Role.Button, onClickLabel = if (state > 0) "Stop reading" else "Read the brief aloud") { onClick() }
            .wrapContentHeight(Alignment.CenterVertically)
            .clip(RoundedCornerShape(MekaRadius.pill)).background(Meka.colors.surfaceRaised)
            .padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
    ) {
        Crossfade(targetState = state, animationSpec = MekaMotion.appear(Meka.reducedMotion), label = "listen") { on ->
            Text(
                when (on) { 2 -> "■  Stop"; 1 -> "One moment…"; else -> "▶  Listen" },
                // Walk-through 2026-12-06 A15: Listen's word in the strong ink, not gold beside Got it.
                style = MekaType.itemMeta, color = if (BriefGold.LISTEN_IS_GOLD) Meka.colors.accent else Meka.colors.textPrimary,
                modifier = Modifier.semantics { litGold = BriefGold.LISTEN_IS_GOLD },
            )
        }
    }
}

/** The tag on each of the Brief's cards (Focus, Today, Waiting on, On your lists, Habits, Headlines), for the screen test. */
internal const val BRIEF_SECTION_CARD_TAG = "brief-section-card"

/** Walk-through 2026-11-22, A17 (g3b 10): one of the Brief's cards, drawn as Shut down's are ([ShutCard]). */
@Composable
private fun BriefSection(modifier: Modifier, content: @Composable () -> Unit) =
    ShutCard(modifier, tag = BRIEF_SECTION_CARD_TAG, content = content)

/** Test tag on each of the brief's Today rows (BriefDayRowTest). */
internal const val BRIEF_DAY_ROW_TAG = "brief-day-row"
internal const val BRIEF_AI_INFO_TAG = "brief-ai-info"
internal const val BRIEF_AI_LINE_TAG = "brief-ai-line"
internal const val BRIEF_LENGTH_ROW_TAG = "brief-length-row"
internal const val BRIEF_TOPICS_ROW_TAG = "brief-topics-row"
internal const val BRIEF_READ_LINE_TAG = "brief-read-line"
internal const val BRIEF_END_TAG = "brief-end"

/** The line over Done once the brief is read (the Mac's sheet says the same). */
internal const val BRIEF_READ_LINE = "Read for today"

/** The lead slot every brief row's title follows: a task's tick circle or an event's dot. */
private val BRIEF_LEAD = 22.dp

/**
 * One row of the brief's Today section (Fold review 2026-10-09 07:26, item 7; [BriefDayLine]): the 22 dp lead (a
 * task's tick circle, tappable, or an event's small dot), then the title in `body` and the caption (the time and
 * detail; an overdue task's lit in the accent). No time column, so nothing is indented into empty space.
 */
@Composable
internal fun BriefDayRow(r: BriefDayLine, modifier: Modifier = Modifier, onComplete: (String) -> Unit) {
    Row(
        modifier.fillMaxWidth().testTag(BRIEF_DAY_ROW_TAG).padding(vertical = MekaSpace.xs),
        verticalAlignment = Alignment.Top,
    ) {
        Box(Modifier.size(BRIEF_LEAD).offset(y = 1.dp), contentAlignment = Alignment.Center) {
            val taskId = r.taskId
            if (taskId != null) CompleteButton(taskId, r.title, onComplete, size = BRIEF_LEAD, inPlace = true)
            else Box(Modifier.size(6.dp).clip(CircleShape).background(Meka.colors.textTertiary))
        }
        Spacer(Modifier.width(MekaSpace.m))
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = r.spoken }) {
            // Walk-through 2026-12-01, A20 (g3a 7): a long title lets a held small word go rather than break early.
            EasedText(r.title, style = MekaType.body, color = Meka.colors.textPrimary)
            r.caption?.let { Text(LoneWordGlue.kept(it), style = MekaType.caption, color = if (r.lit) Meka.colors.accent else Meka.colors.textTertiary) }
        }
    }
}

@Composable
private fun WaitingLine(w: WaitingItem, modifier: Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = MekaSpace.xs)) {
        Text(LoneWordGlue.kept(w.title), style = MekaType.rowTitle, color = Meka.colors.textPrimary)
        Text(LoneWordGlue.kept(w.meta), style = MekaType.caption, color = if (w.state == DueState.DUE) Meka.colors.accent else Meka.colors.textTertiary)
    }
}

/** A headline: the title, then "BBC News · World · 2 h ago". Tapping opens the article in the browser (https only). */
@Composable
private fun HeadlineLine(h: BriefHeadline, modifier: Modifier, open: (String) -> Unit) {
    val url = h.url
    Column(
        modifier.fillMaxWidth()
            .then(if (url != null) Modifier.clickable(role = Role.Button, onClickLabel = "Open in browser") { open(url) } else Modifier)
            .padding(vertical = MekaSpace.xs),
    ) {
        Text(LoneWordGlue.kept(h.title), style = MekaType.rowTitle, color = Meka.colors.textPrimary)
        Text(LoneWordGlue.kept(h.meta), style = MekaType.caption, color = Meka.colors.textTertiary)
    }
}

@Composable
private fun NewsNote(text: String) {
    Text(LoneWordGlue.kept(text), style = MekaType.caption, color = Meka.colors.textTertiary, modifier = Modifier.padding(vertical = MekaSpace.xs))
}

@Composable
private fun AttentionLine(a: BriefLine, modifier: Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = MekaSpace.xs)) {
        Text(LoneWordGlue.kept(a.title), style = MekaType.rowTitle, color = Meka.colors.textPrimary)
        a.detail?.let { Text(LoneWordGlue.kept(it), style = MekaType.caption, color = Meka.colors.accent) }
    }
}

/** "✓ Read for today", popping in when the brief is read (reduced motion: fades in). */
@Composable
private fun GotItCheck(visible: Boolean) {
    val reduced = Meka.reducedMotion
    AnimatedVisibility(
        visible = visible,
        enter = if (reduced) fadeIn(MekaMotion.appear(true))
        else scaleIn(spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium), initialScale = 0.6f) +
            fadeIn(MekaMotion.appear(false)),
        exit = fadeOut(MekaMotion.appear(reduced)),
    ) {
        Row(
            Modifier.testTag(BRIEF_READ_LINE_TAG).semantics(mergeDescendants = true) { contentDescription = BRIEF_READ_LINE },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("✓", style = MekaType.itemTitle, color = Meka.colors.accent) // type: ok (a glyph)
            Spacer(Modifier.width(MekaSpace.xs))
            Text(BRIEF_READ_LINE, style = MekaType.itemMeta, color = Meka.colors.textSecondary)
        }
    }
}

@Composable
private fun BriefButton(label: String, filled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Text(
        // Walk-through 2026-12-06 A15: Got it is filled gold (the lead); the read brief's Done is quiet, its word in ink.
        label, style = MekaType.itemTitle, // type: ok (a button's label; buttons are slice 4)
        color = when { filled -> Meka.colors.onAccent; BriefGold.DONE_IS_GOLD -> Meka.colors.accent; else -> Meka.colors.textPrimary },
        modifier = modifier.fillMaxWidth().semantics { litGold = if (filled) BriefGold.GOT_IT_IS_GOLD else BriefGold.DONE_IS_GOLD }
            .clip(RoundedCornerShape(MekaRadius.pill))
            .background(if (filled) Meka.colors.accent else Meka.colors.surfaceRaised)
            .clickable(role = Role.Button) { onClick() }.padding(horizontal = MekaSpace.l, vertical = MekaSpace.m),
    )
}

/**
 * The morning card in Today: "Morning brief" with the day in one line. It rises in when the morning starts (the end
 * of quiet hours) and goes at noon or once read.
 */
/** "Brief read on your Mac · Open": the card's quiet stand-in once the brief was read on the other device. */
@Composable
internal fun BriefReadLine(line: String, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        // Walk-through 2026-12-01 A21: the one quiet line takes a whole 48 dp tap but keeps its height on Today.
        modifier.fillMaxWidth().minTouchInPlace().clip(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button, onClickLabel = "Open the morning brief") { onOpen() }
            .padding(vertical = MekaSpace.xxs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(line, style = MekaType.caption, color = Meka.colors.textTertiary)
        Text(" · ", style = MekaType.caption, color = Meka.colors.textTertiary)
        Text("Open", style = MekaType.caption, color = Meka.colors.accent)
    }
}

@Composable
internal fun BriefCard(v: MorningBriefView, onOpen: () -> Unit, modifier: Modifier = Modifier, titleModifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.l)).background(Meka.colors.surfaceRaised)
            .clickable(role = Role.Button) { onOpen() }.padding(MekaSpace.l),
    ) {
        Text("Morning brief", style = MekaType.cardTitle, color = Meka.colors.textPrimary, modifier = titleModifier)
        // "16° · drizzle from 15:00 · 2 tasks · Barça v Getafe tomorrow 17:30" (Fold review 2026-10-09 07:26, item 4);
        // it cross-fades as the weather or the day changes.
        Crossfade(v.cardLine, Modifier.padding(top = MekaSpace.xxs), animationSpec = MekaMotion.appear(Meka.reducedMotion), label = "brief-card-line") { line ->
            Text(LoneWordGlue.kept(line), style = MekaType.itemMeta, color = Meka.colors.textSecondary)
        }
        // Slice 3: the first task the spoken brief names: "Focus · Renew passport · overdue · + 2 more".
        v.focusCardLine?.let { focus ->
            Crossfade(focus, Modifier.padding(top = MekaSpace.xxs), animationSpec = MekaMotion.appear(Meka.reducedMotion), label = "brief-card-focus") { line ->
                Text(LoneWordGlue.kept(line), style = MekaType.caption, color = Meka.colors.accent)
            }
        }
    }
}
