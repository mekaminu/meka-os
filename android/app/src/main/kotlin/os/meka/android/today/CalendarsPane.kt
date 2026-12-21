package os.meka.android.today

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.saveable.rememberSaveable
import os.meka.core.domain.CalendarRenameRules
import os.meka.core.domain.CalendarRules
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.launch
import os.meka.android.designsystem.DotListText
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaMotion
import os.meka.android.designsystem.TouchPill
import os.meka.android.designsystem.rememberMekaHaptics
import os.meka.core.domain.CalendarAccessAction
import os.meka.core.domain.CalendarAccessRules
import os.meka.core.domain.CalendarChoice
import os.meka.core.domain.CalendarOnTodayChoiceRules
import os.meka.android.notify.NotifyChoiceSheetView
import os.meka.android.designsystem.SkeletonRows
import os.meka.android.designsystem.appear
import os.meka.android.designsystem.lightCardEdge
import os.meka.android.designsystem.rememberAppearance
import os.meka.android.designsystem.MekaRadius
import os.meka.android.designsystem.MekaSpace
import os.meka.android.designsystem.minTouch
import os.meka.android.designsystem.MekaType
import os.meka.core.facade.ConnectStart
import os.meka.core.facade.ConnectedAccount
import os.meka.core.facade.MekaCore
import os.meka.core.domain.CalendarAccountRules
import os.meka.core.domain.CalendarsGold
import os.meka.core.domain.CalendarsPageRules
import os.meka.android.ask.litGold
import androidx.compose.ui.graphics.Color
import os.meka.android.ask.AddChoiceRows
import os.meka.android.ask.LifeEmptyCard
import os.meka.android.ask.LifePageHeader
import os.meka.android.ask.LifeSheet
import os.meka.core.domain.LoneWordGlue
import os.meka.android.shell.SharedMotion
import os.meka.android.shell.MoreItem
import os.meka.android.designsystem.sharedTitleInPane

/**
 * Connected calendars. Connecting opens the provider's own sign-in page in the browser; MEKA OS never sees the
 * password, and the server keeps the resulting access encrypted. Each account is read-only until Meka taps Allow
 * editing (calendar editing), which asks the provider for the write permission; Stop editing gives it up at once. The list refreshes whenever the app
 * comes back to the foreground, so it updates as soon as the owner returns from the browser.
 *
 * Found and fixing, week 8, A15: the page keeps one gold thing ([CalendarsGold]), the first ended sign-in's Reconnect,
 * else + Add or the empty card's button; everything else is in ink.
 */
@Composable
fun CalendarsPane(core: MekaCore, onClose: () -> Unit) {
    var accounts by remember { mutableStateOf<List<ConnectedAccount>?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var note by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    LaunchedEffect(reload) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { accounts = core.connectedAccounts() }
    }

    fun connect(provider: String, editing: Boolean = false) = scope.launch {
        message = null
        note = if (editing) CalendarAccessRules.allowNote(provider) else null
        when (val r = core.startConnect(provider, editing)) {
            is ConnectStart.OpenBrowser -> runCatching { uri.openUri(r.url) }.onFailure { message = "Couldn't open the browser." }
            ConnectStart.NotSetUp -> message = "${providerLabel(provider)} isn't set up on your server yet. Finish the registration steps, then try again."
            is ConnectStart.Failed -> message = r.reason
        }
    }

    val onToday by core.calendarsOnToday.collectAsState()
    val phoneCalendars by core.phoneCalendars.collectAsState()
    val haptics = rememberMekaHaptics()
    // Found and fixing, week 8, A9: + Add and the empty card open "Connect a calendar"; the ⓘ holds the help.
    var connecting by remember { mutableStateOf(false) }
    var infoOpen by remember { mutableStateOf(false) }
    // Walk-through week 5, A17: the calendar whose On · Off sheet is open (its key), not a switch on the page.
    var choiceFor by remember { mutableStateOf<String?>(null) }
    // Found and fixing week 9, A4 (g08 7): a calendar whose account needs reconnecting reads "Paused", not "On".
    val expired = accounts.orEmpty().filter { it.needsReconnect }.map { CalendarAccountRules.key(it.provider, it.email) }
    onToday.firstOrNull { it.key == choiceFor }?.let { c ->
        NotifyChoiceSheetView(
            CalendarOnTodayChoiceRules.sheet(c, CalendarOnTodayChoiceRules.paused(c, expired)),
            onChoose = { name ->
                CalendarOnTodayChoiceRules.named(c.onToday, name)?.let { show ->
                    scope.launch { runCatching { if (show) core.showCalendarOnToday(c.key) else core.hideCalendarFromToday(c.key, c.label) } }
                }
            },
            onClose = { choiceFor = null },
        )
    }

    fun stopEditing(a: ConnectedAccount) = scope.launch {
        haptics.tick()
        message = null
        val now = core.stopCalendarEditing(a.provider, a.email)
        if (now == null) message = "Couldn't reach your server. Editing is still on; try again."
        else { accounts = now; note = CalendarAccessRules.stoppedLine(a.provider) }
    }

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().padding(MekaSpace.gutter).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(MekaSpace.xs)) {
        // Week 8, A15: Refresh was bare small words under the last card; it is a pill beside Close, as on Mail.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Close", style = MekaType.itemMeta, color = calendarsInk(CalendarsGold.CLOSE_IS_GOLD),
                modifier = Modifier.clickable(role = Role.Button) { onClose() }.semantics { litGold = CalendarsGold.CLOSE_IS_GOLD }.minTouch())
            TouchPill("Refresh", Meka.colors.surfaceRaised, calendarsInk(CalendarsGold.REFRESH_IS_GOLD),
                modifier = Modifier.semantics { litGold = CalendarsGold.REFRESH_IS_GOLD }) { haptics.tick(); reload++ }
        }
        // Found and fixing, week 8, A9: the Life pages' header: the title, its ⓘ (what the header line and the foot's
        // buttons used to say) and + Add, which steps aside while the empty card's button is the one way to connect.
        LifePageHeader(
            CalendarsPageRules.TITLE, CalendarsPageRules.info(
                anyEditable = accounts.orEmpty().any { it.canEdit }, onToday = onToday.isNotEmpty(),
                phone = !phoneCalendars.isNullOrEmpty(), mac = false,
            ), infoOpen,
            titleModifier = Modifier.sharedTitleInPane(SharedMotion.paneKey(MoreItem.CALENDARS)),
            quietAdd = !CalendarsGold.addIsGold(accounts.orEmpty().count { it.needsReconnect }),
            emptyCardAdds = accounts?.let { CalendarsPageRules.emptyCardAdds(it.size) } ?: false,
            onInfo = { haptics.tick(); infoOpen = !infoOpen },
            onAdd = { haptics.light(); message = null; connecting = true },
        )
        Spacer(Modifier.height(MekaSpace.xs))

        when (val list = accounts) {
            null -> SkeletonRows(count = 2, rowHeight = 56.dp)
            else -> {
                if (list.isEmpty()) LifeEmptyCard(CalendarsPageRules.EMPTY_LINE, CalendarsPageRules.CONNECT, Modifier.appear(rememberAppearance(0))) {
                    haptics.light(); message = null; connecting = true
                }
                list.forEachIndexed { i, a ->
                    AccountRow(
                        a, Modifier.appear(rememberAppearance(i)),
                        reconnectGold = CalendarsGold.reconnectIsGold(list.take(i).count { it.needsReconnect }),
                        onReconnect = { connect(a.provider, editing = CalendarAccessRules.reconnectAsksEditing(a.canEdit)) },
                        onEditing = { if (a.canEdit) stopEditing(a) else { haptics.tick(); connect(a.provider, editing = true) } },
                    )
                }
            }
        }
        // The Week board (j): the phone's own calendars (Samsung's), read on this phone only once he allows it.
        Spacer(Modifier.height(MekaSpace.m))
        PhoneCalendarsSection(core, Modifier.appear(rememberAppearance(accounts.orEmpty().size)))
        // On Today (all-day polish): a planning calendar can stay in the Calendar tab but off Today. Synced.
        if (onToday.isNotEmpty()) {
            Spacer(Modifier.height(MekaSpace.m))
            Text("ON TODAY", style = MekaType.sectionLabel, color = Meka.colors.textTertiary)
            onToday.forEachIndexed { i, c ->
                CalendarSwitchRow(
                    c, Modifier.appear(rememberAppearance(i)), paused = CalendarOnTodayChoiceRules.paused(c, expired),
                    // Rename (Fold review 2026-10-09 07:26, item 9): MEKA's name only; blank goes back to the default.
                    onRename = { typed -> TypingSaves.launch { runCatching { core.renameCalendar(c.key, typed) } } },
                ) { choiceFor = c.key }
            }
        }
        // Weather place setting: the town the forecast is for (home unless Meka types another). Synced.
        Spacer(Modifier.height(MekaSpace.m))
        WeatherPlaceSection(core, Modifier.appear(rememberAppearance(onToday.size + 1)))
        note?.let { Text(LoneWordGlue.kept(it), style = MekaType.itemMeta, color = Meka.colors.textSecondary) }
        message?.let { Text(LoneWordGlue.kept(it), style = MekaType.itemMeta, color = Meka.colors.critical) }
    }
    // "Connect a calendar": Google or Outlook; a choice closes the sheet and opens the provider's own sign-in page.
    LifeSheet(connecting, CalendarsPageRules.SHEET_TITLE, CALENDARS_CONNECT_SHEET_TAG, onClose = { connecting = false }, closeIsGold = CalendarsGold.CLOSE_IS_GOLD) {
        AddChoiceRows(CalendarsPageRules.choices, chosen = null) { c ->
            haptics.light()
            connecting = false
            CalendarsPageRules.provider(c.key)?.let { connect(it) }
        }
    }
    }
}

/** The tag the screen tests find "Connect a calendar" by. */
const val CALENDARS_CONNECT_SHEET_TAG = "calendars-connect-sheet"

/** The accent where [CalendarsGold] says gold, else the page's strong ink. */
@Composable
internal fun calendarsInk(gold: Boolean): Color = if (gold) Meka.colors.accent else Meka.colors.textPrimary

/** A weather line's colour on Calendars: amber when it needs a look (never gold, [CalendarsGold.WARNING_IS_GOLD]), else [quiet]. */
@Composable
internal fun calendarsWarning(lit: Boolean, quiet: Color): Color = when {
    !lit -> quiet
    CalendarsGold.WARNING_IS_GOLD -> Meka.colors.accent
    else -> Meka.colors.calendar3
}

@Composable
internal fun AccountRow(a: ConnectedAccount, modifier: Modifier = Modifier, reconnectGold: Boolean = true, onReconnect: () -> Unit, onEditing: () -> Unit) {
    BoxWithConstraints(modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surfaceRaised)
        .lightCardEdge(RoundedCornerShape(MekaRadius.m))
        .testTag("account:${a.provider}:${a.email}")) {
        // Quality gate slice 33: on the cover screen the actions beside the words squeezed them to a sliver; below
        // 420 dp they sit under them, each on one line.
        val under = CalendarAccountRules.actionsUnder((maxWidth - MekaSpace.m * 2).value)
        val hasActions = a.needsReconnect || a.editingAction != null
        // Quality gate slice 34: under the words, the buttons' 48 dp touch height already gives them room, so the card's
        // own bottom padding and the gap above them go (a tall empty band sat under Stop editing / Reconnect).
        val stackedActions = under && hasActions
        val words: @Composable (Modifier) -> Unit = { m ->
            Column(m) {
                // Titled like its main calendar ("Personal", "Hotmail", Meka's own name) or the feed's name; the address and
                // "Headlines" (never "news_more") on the line under it (Meka's screenshot 2026-10-09 09:01).
                Text(LoneWordGlue.kept(a.title), style = MekaType.itemTitle, color = Meka.colors.textPrimary)
                // The time on the core's clock and zone, like Health's (quality gate slice 33).
                // A22: "GOV.UK · England and Wales · synced Tue 20 Oct 17:15" breaks at a dot where it wraps, never mid-part.
                DotListText(a.statusLine(a.syncedAt), style = MekaType.caption,
                    color = if (a.needsReconnect) Meka.colors.critical else Meka.colors.textTertiary,
                    glue = LoneWordGlue::kept, modifier = Modifier.testTag("calendar-status-${a.provider}"))
                // Whether its events come through: "No events in the next 30 days" says an empty calendar, not a broken one.
                a.eventsLine?.let { Text(LoneWordGlue.kept(it), style = MekaType.caption, color = Meka.colors.textTertiary) }
                // Calendar editing: read-only or editing allowed; the line cross-fades as it changes.
                a.editingShown?.let { line ->
                    Crossfade(line, animationSpec = MekaMotion.appear(Meka.reducedMotion), label = "editing-line") {
                        Text(LoneWordGlue.kept(it), style = MekaType.caption, color = if (a.canEdit) calendarsInk(CalendarsGold.EDITING_LINE_IS_GOLD) else Meka.colors.textTertiary,
                            modifier = Modifier.semantics { litGold = a.canEdit && CalendarsGold.EDITING_LINE_IS_GOLD })
                    }
                }
            }
        }
        val actions: @Composable () -> Unit = {
            if (a.needsReconnect) {
                TouchPill("Reconnect", if (reconnectGold) Meka.colors.accent else Meka.colors.surface,
                    if (reconnectGold) Meka.colors.onAccent else Meka.colors.textPrimary,
                    modifier = Modifier.semantics { litGold = reconnectGold }) { onReconnect() }
            }
            a.editingAction?.let { action ->
                // The pill cross-fades its own label as editing turns on or off.
                TouchPill(action.label, Meka.colors.surface,
                    if (action == CalendarAccessAction.ALLOW_EDITING) calendarsInk(CalendarsGold.EDITING_IS_GOLD) else Meka.colors.textSecondary,
                    modifier = Modifier.semantics { litGold = CalendarsGold.EDITING_IS_GOLD }) { onEditing() }
            }
        }
        val inner = Modifier.fillMaxWidth().padding(start = MekaSpace.m, end = MekaSpace.m, top = MekaSpace.m,
            bottom = if (stackedActions) MekaSpace.xxs else MekaSpace.m)
        if (under) {
            Column(inner, verticalArrangement = Arrangement.spacedBy(if (stackedActions) 0.dp else MekaSpace.xs)) {
                words(Modifier.fillMaxWidth())
                if (hasActions) Row(horizontalArrangement = Arrangement.spacedBy(MekaSpace.xs)) { actions() }
            }
        } else {
            Row(inner, horizontalArrangement = Arrangement.spacedBy(MekaSpace.m)) {
                words(Modifier.weight(1f))
                actions()
            }
        }
    }
}

/**
 * One calendar as a card row: its name and line, then whether it's on Today ("On" ›), which opens its On · Off sheet
 * (walk-through week 5, A17: no switches on a page); the value cross-fades as it changes. "Rename" (a calendar with events, not the
 * fixtures) opens the one-line sheet (A17: no open box on the page; [CalendarRenameRules]): it rises over a fading scrim
 * with his own name in the field (empty: the default as its hint), Save dark until the name would change; Save keeps
 * MEKA's own name (blank: back to the default) with a light haptic, the sheet closes and the label cross-fades to it.
 * Reduced motion: cross-fades.
 */
@Composable
internal fun CalendarSwitchRow(
    c: CalendarChoice, modifier: Modifier = Modifier, paused: Boolean = false, onRename: (String) -> Unit = {}, onOpen: () -> Unit,
) {
    val row = CalendarOnTodayChoiceRules.row(c, paused)
    var renaming by rememberSaveable(c.key) { mutableStateOf(false) }
    val haptics = rememberMekaHaptics()
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(MekaRadius.m)).background(Meka.colors.surface)
                .lightCardEdge(RoundedCornerShape(MekaRadius.m)).clickable(role = Role.Button) { onOpen() }
                .semantics { contentDescription = row.spoken }
                .minTouch().padding(horizontal = MekaSpace.m, vertical = MekaSpace.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Crossfade(c.label, animationSpec = MekaMotion.appear(Meka.reducedMotion), label = "calendar-name") {
                    Text(it, style = MekaType.itemMeta, color = Meka.colors.textPrimary)
                }
                CalendarOnTodayChoiceRules.detail(c, paused)?.let { CalendarDetailLine(it, CalendarOnTodayChoiceRules.detailShort(c, paused)) }
            }
            if (c.canRename) {
                TouchPill("Rename", Meka.colors.surfaceRaised, calendarsInk(CalendarsGold.RENAME_IS_GOLD),
                    modifier = Modifier.semantics { litGold = CalendarsGold.RENAME_IS_GOLD }, spoken = CalendarRenameRules.title(c),
                    pad = MekaSpace.xs, style = MekaType.caption) { haptics.tick(); renaming = true }
            }
            Crossfade(row.value, animationSpec = MekaMotion.appear(Meka.reducedMotion), label = "on-today-value") {
                Text(it, style = MekaType.itemMeta, color = Meka.colors.textSecondary, maxLines = 1,
                    modifier = Modifier.padding(start = MekaSpace.xs))
            }
            Text("›", style = MekaType.body, color = Meka.colors.textTertiary, modifier = Modifier.padding(start = MekaSpace.xs))
        }
        if (renaming) {
            // The sheet gives its own light haptic on Save.
            os.meka.android.goals.CheckedLineSheetView(
                CalendarRenameRules.sheet(c), CalendarRenameRules.initial(c),
                canSave = { CalendarRenameRules.canSave(it, c) }, maxLength = CalendarRules.MAX_NAME,
                submit = { typed, done -> onRename(typed); done(null) },
                onClose = { renaming = false },
            )
        }
    }
}

/**
 * The line under a calendar's name: whole when it fits on one line, else without its provider so the address starts the
 * line (quality gate slice 35: on the cover screen "Outlook ·" sat alone above its address; core CalendarRules.detailShort).
 */
@Composable
private fun CalendarDetailLine(full: String, short: String?) {
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        val style = MekaType.caption
        val oneLine = remember(full, style, measurer) {
            measurer.measure(full, style, maxLines = 1, softWrap = false).size.width
        }
        val fits = !constraints.hasBoundedWidth || oneLine <= constraints.maxWidth
        val shown = if (fits || short == null) full else short
        Text(LoneWordGlue.kept(shown), style = style, color = Meka.colors.textTertiary,
            modifier = Modifier.semantics { contentDescription = full })
    }
}
