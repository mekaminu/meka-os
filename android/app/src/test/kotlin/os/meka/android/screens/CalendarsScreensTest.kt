package os.meka.android.screens

import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.android.today.CalendarsPane
import os.meka.android.today.CALENDARS_CONNECT_SHEET_TAG
import os.meka.android.ask.LIFE_ADD_GOLD_TAG
import os.meka.android.ask.LIFE_ADD_QUIET_TAG
import os.meka.android.ask.LIFE_EMPTY_TAG
import os.meka.android.ask.LitGoldKey
import os.meka.core.domain.CalendarsPageRules
import os.meka.core.domain.LifePageRules
import os.meka.core.domain.HereRules
import os.meka.android.today.weatherCardTag
import os.meka.core.domain.PhoneCalendarRules
import os.meka.core.domain.WeatherPlaceChoiceRules
import os.meka.core.domain.CalendarAccessAction
import os.meka.core.domain.CalendarAccessRules
import os.meka.core.domain.CalendarRules
import os.meka.core.domain.CalendarAccountRules
import os.meka.core.domain.CalendarOnTodayChoiceRules
import os.meka.android.notify.NOTIFY_CHOICE_SHEET_TAG
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onAllNodesWithTag
import os.meka.core.domain.DateGlue
import os.meka.core.domain.EntityTypes
import os.meka.core.domain.EventFields
import os.meka.core.domain.LoneWordGlue
import os.meka.core.domain.MekaSchema
import os.meka.core.facade.AccountsApi
import os.meka.core.facade.ConnectStart
import os.meka.core.facade.ConnectedAccount
import os.meka.core.facade.MekaCore
import os.meka.core.sync.HlcClock
import os.meka.core.sync.InMemoryReplicaStore
import os.meka.core.sync.InMemoryServerOpStore
import os.meka.core.sync.PullRequest
import os.meka.core.sync.PushRequest
import os.meka.core.sync.Replica
import os.meka.core.sync.ReplicaStore
import os.meka.core.sync.SyncService
import os.meka.core.sync.SyncTransport
import os.meka.core.sync.fv
import kotlin.random.Random
import kotlin.test.fail

/**
 * The quality gate, slice 33 (build plan: "the remaining screens' shots", Calendars next): Ask → Settings → Calendars
 * with nothing connected, one Google calendar (read-only, two calendars on Today) and three accounts (Google with editing
 * allowed, an Outlook whose sign-in ended, the bank holidays feed synced yesterday), each on the Fold's cover and inner
 * screens, Dark (and the full one in Light). Saved under `calendars/` and read for nonsense, cut lines, broken words,
 * split dates, times and numbers, a word left alone and a line starting with a dot; on the cover screen an account's
 * Reconnect / Allow editing sit under its words. By hand: a calendar's On turns it off Today, Rename opens its field.
 * Talks to a stand-in server held in the test; events are written as the server's calendar mirror writes them.
 * Invented data only (rule 13): example.com addresses.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class)
class CalendarsScreensTest {
    /** Outermost: a hang fails within minutes with every thread's stack, instead of holding CI to its limit. */
    @get:Rule(order = 0)
    val hangWatch = HangWatch()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val london = TimeZone.of("Europe/London")
    private val now = 1_792_599_300_000L // Wed 21 Oct 2026, 17:15 in London
    private val minute = 60_000L
    private val day = 24 * 60 * minute

    private fun at(d: Int, h: Int, m: Int = 0) = LocalDateTime(2026, 10, d, h, m).toInstant(london).toEpochMilliseconds()

    private companion object { const val SETTLE_MS = 3_000L }

    private enum class Fill { EMPTY, ONE, MANY, HAND }

    private val personalEmail = "jordan@example.com"
    private val workEmail = "alex.work@example.com"

    /** Navilife's server, as far as Calendars asks it: sync and the connected accounts (never a token). */
    private val connectAsked = mutableListOf<String>()

    private inner class Server(var list: List<ConnectedAccount>) : SyncTransport, AccountsApi {
        val service = SyncService(InMemoryServerOpStore())
        override suspend fun push(request: PushRequest) = service.push(request)
        override suspend fun pull(request: PullRequest) = service.pull(request)
        override suspend fun startConnect(provider: String, editing: Boolean): ConnectStart { connectAsked += provider; return ConnectStart.NotSetUp }
        override suspend fun accounts(): List<ConnectedAccount> = list
        override suspend fun stopEditing(provider: String, email: String): List<ConnectedAccount> {
            list = list.map { if (it.provider == provider && it.email == email) it.copy(canEdit = false) else it }
            return list
        }
    }

    private fun accounts(fill: Fill): List<ConnectedAccount> = when (fill) {
        Fill.EMPTY -> emptyList()
        Fill.ONE, Fill.HAND -> listOf(ConnectedAccount("google", personalEmail, "ok", now - 4 * minute))
        Fill.MANY -> listOf(
            ConnectedAccount("google", personalEmail, "ok", now - 4 * minute, canEdit = true),
            ConnectedAccount("microsoft", workEmail, "needs_reconnect", now - 2 * day),
            ConnectedAccount("bank_holidays", "GOV.UK · England and Wales", "ok", now - day),
        )
    }

    /** Writes the events into [store] as the server's calendar mirror does, before the core opens it. */
    private fun seed(store: ReplicaStore, fill: Fill) {
        if (fill == Fill.EMPTY) return
        var n = 0
        val mirror = Replica("hh", "server", HlcClock("server", { now }), store, MekaSchema) { "seed${n++}" }
        fun event(
            id: String, title: String, start: Long, end: Long, calendar: String, provider: String = "google",
            account: String = personalEmail, allDay: Boolean = false,
        ) =
            mirror.commitLocal(EntityTypes.EVENT, id, buildMap {
                put(EventFields.TITLE, title.fv()); put(EventFields.START_AT, start.fv()); put(EventFields.END_AT, end.fv())
                put(EventFields.PROVIDER, provider.fv()); put(EventFields.ACCOUNT, account.fv())
                put(EventFields.CALENDAR, calendar.fv())
                if (allDay) put(EventFields.ALL_DAY, true.fv())
            })
        fun weekEvent(e: ShotLife.WeekEvent) =
            if (e.allDay) event(e.id, e.title, utcMidnight(e.day), utcMidnight(e.day + 1), e.calendar, allDay = true)
            else event(e.id, e.title, at(e.day, e.startMin / 60, e.startMin % 60), at(e.day, e.endMin / 60, e.endMin % 60), e.calendar)
        // Found and fixing week 10, A8 (g09 2, 3): the Calendar's own "one" and by-hand events, so the two pages say the
        // same count (the Calendar said "1 event" beside "2 events" here, and "11 events" beside this by-hand's 2).
        if (fill == Fill.ONE) { ShotLife.CALENDAR_ONE.forEach(::weekEvent); return }
        if (fill == Fill.HAND) { (ShotLife.CALENDAR_WEEK + ShotLife.HAND_FRIDAY).forEach(::weekEvent); return }
        // Found and fixing week 8, A1 (g4a 6): the Google account holds the Calendar shot's nine events, so its line says
        // what the Calendar's summary says, not "3 events in the next 30 days" from a week of its own.
        ShotLife.CALENDAR_WEEK.forEach(::weekEvent)
        event("ev3", "Team stand-up", at(26, 9, 30), at(26, 9, 45), "Calendar", provider = "microsoft", account = workEmail)
    }

    private fun utcMidnight(day: Int) = LocalDateTime(2026, 10, day, 0, 0).toInstant(TimeZone.UTC).toEpochMilliseconds()

    /** The Google account's line in the many shots: the Calendar's count of the same nine events. */
    private val manyGoogleLine = "${ShotLife.CALENDAR_WEEK.size} events in the next 30 days, across its 2 calendars"

    private fun setUp(theme: ThemeChoice, fill: Fill): MekaCore {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, theme)
        val store = InMemoryReplicaStore()
        seed(store, fill)
        val core = MekaCore(
            householdId = "hh", deviceId = "android", store = store, transport = Server(accounts(fill)),
            secureRandom = Random(33), timeZone = { london }, nowMs = { now },
        )
        context.useCoreForScreens(core)
        runBlocking { core.tick() }
        return core
    }

    /** Runs the main looper and the frames by turns (the pane reads the accounts once resumed). */
    private fun turns(ms: Long = SETTLE_MS) {
        repeat((ms / 100).toInt()) {
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            compose.mainClock.advanceTimeBy(100)
        }
    }

    private fun calendars(name: String, fill: Fill, theme: ThemeChoice = ThemeChoice.DARK, shot: Boolean = true): MekaCore {
        val core = setUp(theme, fill)
        compose.mainClock.autoAdvance = false
        compose.setContent {
            MekaTheme {
                Box(Modifier.fillMaxSize().background(Meka.colors.background).testTag("screen")) { CalendarsPane(core, onClose = {}) }
            }
        }
        turns()
        val list = runBlocking { core.connectedAccounts() }
        turns()
        compose.waitForIdle()
        // Shot first, so a failing screen is still in the `fold-screens` artifact to look at.
        if (shot) compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("calendars", name))
        ScreenShots.assertSensible(compose, name)
        ScreenShots.assertNoBrokenWords(compose, name)
        ScreenShots.assertDatesWhole(compose, name)
        ScreenShots.assertClocksWhole(compose, name)
        ScreenShots.assertNumbersWhole(compose, name)
        ScreenShots.assertShows(compose, name, "Calendars")
        // Found and fixing, week 8, A9: the header line moved behind the title's ⓘ.
        // Week 8, A15: so did On Today's, the weather's and the phone calendars' help, and all that Where I am now shares.
        listOf("Off under On Today", "town names to Open-Meteo", "stay on this phone", "never tracked").forEach { help ->
            if (shows(help)) fail("$name: \"$help…\" stands open on Calendars, not behind the ⓘ")
        }
        val lines = list.flatMap { listOfNotNull(it.shownStatus, it.eventsLine, it.editingShown) }
        ScreenShots.assertNoLoneWords(compose, name, lines)
        ScreenShots.assertNoDotStartingALine(compose, name, lines)
        // Walk-through week 7, A11: read-only was said three times (the header, then "Read-only · Navilife only reads
        // this calendar"); now once per read-only account, on its own line beside Allow editing.
        val readOnlySaid = lines.sumOf { Regex("(?i)read-only|only reads").findAll(it).count() }
        if (readOnlySaid > list.count { it.editingAction == CalendarAccessAction.ALLOW_EDITING }) {
            fail("Calendars ($name): read-only said $readOnlySaid times for ${list.count { !it.canEdit }} read-only accounts")
        }
        // Walk-through 2026-11-22, A22: "GOV.UK · England and Wales · synced / Tue 20 Oct 17:15"; an account's line is
        // laid by DotListText, so where it wraps it breaks at a dot and never ends a line on one.
        ScreenShots.assertNoDotEndingALine(compose, name, list.map { it.statusLine(it.syncedAt) })
        // Walk-through 2026-11-08, A14: "work's" alone under Where I am now, and a "→" starting a line. Every other line
        // that wraps on the pane holds its last words and its dots and arrows too (an arrow counts as a dot here).
        val here = core.hereSetting(on = false, permitted = false)
        val more = listOf(here.statusLine, HereRules.OFF_NOTE, PhoneCalendarRules.ASK_LINE, PhoneCalendarRules.DENIED_LINE,
            CalendarsPageRules.EMPTY_LINE, WeatherPlaceChoiceRules.line(core.weatherView.value.placeChoice, home = true),
            WeatherPlaceChoiceRules.line(core.weatherView.value.workChoice, home = false))
        ScreenShots.assertNoLoneWords(compose, name, more)
        ScreenShots.assertNoDotStartingALine(compose, name, more)
        // Week 8, A13: Weather's lines sit inside their place's card, and Where I am now is one card.
        ScreenShots.assertInCard(compose, name, weatherCardTag("home"), listOf(WeatherPlaceChoiceRules.line(core.weatherView.value.placeChoice, home = true)))
        ScreenShots.assertInCard(compose, name, weatherCardTag("work"), listOf(WeatherPlaceChoiceRules.line(core.weatherView.value.workChoice, home = false)))
        ScreenShots.assertInCard(compose, name, weatherCardTag("here"), listOf("Where I am now", here.statusLine, here.actionLabel, HereRules.OFF_NOTE))
        // Walk-through week 5, A17: no open input box on the page (Home and Work are rows opening a sheet), and the
        // weather lines never send him to About you for what the row itself sets (g4a 9).
        val fields = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText), useUnmergedTree = true).fetchSemanticsNodes()
        if (fields.isNotEmpty()) fail("$name: ${fields.size} open input boxes on Calendars")
        listOf(WeatherPlaceChoiceRules.HOME, WeatherPlaceChoiceRules.WORK).forEach { label ->
            if (compose.onAllNodes(hasContentDescription("$label weather, ", substring = true) and hasClickAction()).fetchSemanticsNodes().isEmpty()) {
                fail("$name: no $label weather row")
            }
        }
        if (compose.onAllNodes(hasText("About you for office-day weather", substring = true) or hasText("add your home in", substring = true),
                useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) fail("$name: a weather line sends him to About you")
        ScreenShots.assertEachOneLine(compose, name, list.map { it.title } + CalendarAccessAction.entries.map { it.label } + "Reconnect")
        ScreenShots.assertReadable(compose, name, list.map { it.title }, mustShow = false)
        assertOneGold(name, list)
        providerNeverAlone(name, core)
        // Walk-through 2026-11-02 A9: ON TODAY's rows, their On pills, Rename and Refresh are whole targets.
        // Walk-through 2026-12-01 A21: every tap on Calendars, worded or not, takes a whole 48 dp target.
        ScreenShots.assertWholeTargets(compose, name, everyTap = true)
        // Every time on screen is the core's (17:15 in London), never the test machine's zone.
        list.filter { it.lastSyncAtMs != null && !it.needsReconnect }.forEach { a ->
            val synced = a.syncedAt ?: fail("$name: ${a.title} has no synced time")
            if (a.lastSyncAtMs == now - 4 * minute && synced != "17:11") fail("$name: ${a.title} synced at \"$synced\", not 17:11 London")
            if (a.lastSyncAtMs == now - day && synced == "17:15") fail("$name: yesterday's sync reads as today's \"$synced\"")
        }
        if (name.startsWith("cover")) actionsUnderWords(name, list)
        // Quality gate slice 34: the line never says Reconnect over its own Reconnect button.
        list.filter { it.needsReconnect }.forEach { a ->
            if ("Reconnect" in a.shownStatus) fail("$name: ${a.title}'s line says Reconnect above its button: \"${a.shownStatus}\"")
        }
        // Quality gate slice 36: a card titled by its provider ("Outlook") doesn't say it again on its line, and an
        // expired account's line is never drawn ending on a "·" with "access expired" under it.
        list.forEach { a ->
            if (a.shownStatus.replace(' ', ' ').startsWith("${a.title} · ")) fail("$name: ${a.title} said twice: \"${a.shownStatus}\"")
        }
        ScreenShots.assertNoDotEndingALine(compose, name, list.filter { it.needsReconnect }.map { it.shownStatus })
        when (fill) {
            Fill.EMPTY -> {
                if (list.isNotEmpty()) fail("$name: ${list.size} accounts with nothing connected")
                // Found and fixing, week 8, A9: the empty page's card says so and holds the one way to connect; + Add
                // steps aside beside it.
                ScreenShots.assertShows(compose, name, CalendarsPageRules.EMPTY_LINE)
                ScreenShots.assertShows(compose, name, CalendarsPageRules.CONNECT)
                if (compose.onAllNodesWithTag(LIFE_EMPTY_TAG).fetchSemanticsNodes().isEmpty()) fail("$name: no empty card")
                if (compose.onAllNodes(hasContentDescription("Add") and hasClickAction()).fetchSemanticsNodes().isNotEmpty()) {
                    fail("$name: + Add beside the empty card's Connect a calendar")
                }
            }
            Fill.ONE, Fill.HAND -> {
                val a = list.singleOrNull() ?: fail("$name: ${list.size} accounts for one")
                // Week 10, A8 (g09 2, 3): the Calendar's shots of the same events count the same.
                val events = if (fill == Fill.ONE) ShotLife.CALENDAR_ONE.size else ShotLife.CALENDAR_WEEK.size + ShotLife.HAND_FRIDAY.size
                val said = "$events events in the next 30 days, across its 2 calendars"
                if (a.eventsLine != said) fail("$name: the Google account says \"${a.eventsLine}\", not \"$said\" as the Calendar counts them")
                assertCanConnect(name)
                ScreenShots.assertShows(compose, name, a.shownStatus)
                ScreenShots.assertShows(compose, name, CalendarAccessAction.ALLOW_EDITING.label)
                if (core.calendarsOnToday.value.count { it.canRename } < 2) fail("$name: ${core.calendarsOnToday.value.map { it.label }} on Today for Kids and Personal")
                ScreenShots.assertShows(compose, name, "ON TODAY")
            }
            Fill.MANY -> {
                if (list.size != 3) fail("$name: ${list.size} accounts for three")
                assertCanConnect(name)
                ScreenShots.assertShows(compose, name, "Reconnect")
                ScreenShots.assertShows(compose, name, CalendarAccessAction.STOP_EDITING.label)
                // Quality gate slice 34: the feed is titled by what it brings, its source under it.
                ScreenShots.assertShows(compose, name, "Bank holidays")
                if (list.none { it.title == "Bank holidays" }) fail("$name: the bank holidays feed is titled ${list.map { it.title }}")
                ScreenShots.assertShows(compose, name, manyGoogleLine)
                list.first { it.provider == "google" }.eventsLine.let {
                    if (it != manyGoogleLine) fail("$name: the Google account says \"$it\", the Calendar \"$manyGoogleLine\"")
                }
                everyCalendarOnToday(name, core)
            }
        }
        return core
    }

    /**
     * Found and fixing, week 8, A15: one gold thing (core CalendarsGold): the first ended sign-in's Reconnect, with + Add
     * outlined, else + Add, else the empty card's button. Close, Refresh, the phone's Allow and Where I am now's button
     * at least are marked and in ink.
     */
    private fun assertOneGold(name: String, list: List<ConnectedAccount>) {
        fun count(m: SemanticsMatcher) = compose.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().size
        val ended = list.count { it.needsReconnect }
        val lit = SemanticsMatcher.expectValue(LitGoldKey, true)
        if (count(lit) != (if (ended > 0) 1 else 0)) fail("$name: ${count(lit)} gold things beside the add with $ended sign-ins ended")
        if (ended > 0 && count(lit and hasAnyDescendant(hasText("Reconnect"))) != 1) fail("$name: the gold thing isn't Reconnect")
        val goldAdd = count(hasTestTag(LIFE_ADD_GOLD_TAG))
        val quietAdd = count(hasTestTag(LIFE_ADD_QUIET_TAG))
        if (goldAdd != (if (list.isNotEmpty() && ended == 0) 1 else 0)) fail("$name: $goldAdd gold + Add with $ended of ${list.size} sign-ins ended")
        if (quietAdd != (if (ended > 0) 1 else 0)) fail("$name: $quietAdd outlined + Add with $ended of ${list.size} sign-ins ended")
        val ink = count(SemanticsMatcher.expectValue(LitGoldKey, false))
        if (ink < 4) fail("$name: only $ink things on Calendars checked for gold")
        // Week 8, A15: Refresh beside Close, the phone's Allow and every account's actions are pills, never bare words.
        val actions = list.mapNotNull { it.editingAction?.label } + (if (ended > 0) listOf("Reconnect") else emptyList())
        ScreenShots.assertPills(compose, name, (listOf("Refresh") + actions).distinct())
        val close = compose.onAllNodes(hasText("Close") and hasClickAction()).fetchSemanticsNodes().first().boundsInRoot
        val refresh = compose.onAllNodes(hasText("Refresh") and hasClickAction()).fetchSemanticsNodes().singleOrNull()?.boundsInRoot
            ?: fail("$name: not one Refresh on the page")
        if (kotlin.math.abs(close.center.y - refresh.center.y) > 2f) fail("$name: Refresh isn't level with Close")
    }

    /** Found and fixing, week 8, A9: with calendars connected, the title has its ⓘ and + Add (no empty card). */
    private fun assertCanConnect(name: String) {
        if (compose.onAllNodes(hasContentDescription("Add") and hasClickAction()).fetchSemanticsNodes().isEmpty()) fail("$name: no + Add")
        if (compose.onAllNodes(hasContentDescription(LifePageRules.INFO_LABEL) and hasClickAction()).fetchSemanticsNodes().isEmpty()) fail("$name: no ⓘ")
        if (compose.onAllNodesWithTag(LIFE_EMPTY_TAG).fetchSemanticsNodes().isNotEmpty()) fail("$name: an empty card beside calendars")
    }

    /** Whether any text on the page holds [words], its held-together spaces read plain. */
    private fun shows(words: String) = compose.onAllNodes(SemanticsMatcher("shows \"$words\"") { n ->
        n.config.getOrNull(SemanticsProperties.Text)?.any { words in DateGlue.plain(it.text) } == true
    }, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /**
     * Week 8, A15 by hand: with calendars connected the ⓘ unfolds the whole of the page's help (On Today's and the
     * weather's lines, what Where I am now shares) and folds it away again.
     */
    private fun infoByHand(name: String) {
        calendars(name, Fill.ONE, shot = false)
        val info = hasContentDescription(LifePageRules.INFO_LABEL) and hasClickAction()
        val help = listOf("never sees your password", "Off under On Today", "town names to Open-Meteo", "rounded to 1 km")
        compose.onAllNodes(info)[0].performSemanticsAction(SemanticsActions.OnClick)
        turns(1_000)
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("calendars", name))
        help.filterNot { shows(it) }.takeIf { it.isNotEmpty() }?.let { fail("$name: the ⓘ leaves out $it") }
        ScreenShots.assertNoBrokenWords(compose, name)
        compose.onAllNodes(info)[0].performSemanticsAction(SemanticsActions.OnClick)
        turns(1_000)
        help.filter { shows(it) }.takeIf { it.isNotEmpty() }?.let { fail("$name: the ⓘ folded leaves $it open") }
    }

    /**
     * Found and fixing, week 8, A9 by hand: on the empty page, the ⓘ unfolds the help; Connect a calendar opens the
     * sheet with Google Calendar and Outlook Calendar; Google closes it and asks the server to connect Google (here it
     * isn't set up, so the page says so).
     */
    private fun connectByHand(core: MekaCore) {
        compose.onAllNodes(hasContentDescription(LifePageRules.INFO_LABEL) and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        turns(1_000)
        ScreenShots.assertShows(compose, "calendars-connect-by-hand", "never sees your password")
        compose.onAllNodes(hasText(CalendarsPageRules.CONNECT) and hasClickAction())[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        turns(1_000)
        if (compose.onAllNodesWithTag(CALENDARS_CONNECT_SHEET_TAG).fetchSemanticsNodes().isEmpty()) fail("Calendars: Connect a calendar opened no sheet")
        CalendarsPageRules.choices.forEach { ScreenShots.assertShows(compose, "calendars-connect-by-hand", it.label) }
        compose.onNodeWithTag("screen").captureRoboImage(ScreenShots.path("calendars", "cover-dark-connect-by-hand"))
        compose.onAllNodes(hasText("Google Calendar") and hasClickAction())[0]
            .performSemanticsAction(SemanticsActions.OnClick)
        turns(1_500)
        if (compose.onAllNodesWithTag(CALENDARS_CONNECT_SHEET_TAG).fetchSemanticsNodes().isNotEmpty()) fail("Calendars: choosing Google left the sheet open")
        if (connectAsked != listOf("google")) fail("Calendars: Google Calendar asked to connect $connectAsked")
        ScreenShots.assertShows(compose, "calendars-connect-by-hand", "isn't set up on your server yet")
    }

    /**
     * Walk-through week 4, A13: Calendar's legend shows Kids and Personal, but the Calendars shots showed only the
     * accounts ("Personal" is the Google account's title) with ON TODAY under the fold, so the Kids calendar looked
     * missing. Every calendar the events come in has its ON TODAY row (the Google account's Kids and Personal, the
     * Outlook one), named as Calendar names it.
     */
    private fun everyCalendarOnToday(name: String, core: MekaCore) {
        val rows = core.calendarsOnToday.value.map { it.label }
        val wanted = listOf("Kids", "Personal")
        wanted.filter { w -> rows.none { it == w } }.takeIf { it.isNotEmpty() }?.let { fail("$name: ON TODAY has $rows, missing $it") }
        if (rows.size < 3) fail("$name: ON TODAY has $rows, not one row for each of the three calendars with events")
    }

    /** The many shot scrolled to ON TODAY, so the shots show the Kids calendar beside Personal (walk-through week 4, A13). */
    private fun onTodayShot(name: String, theme: ThemeChoice = ThemeChoice.DARK) {
        val core = calendars(name, Fill.MANY, theme, shot = false)
        val header = hasText("ON TODAY")
        val before = ScreenShots.topOf(compose, header)
        compose.onAllNodes(header, useUnmergedTree = true)[0].performScrollTo()
        turns()
        // Found and fixing week 5, A11: on the cover ON TODAY is already on the many shot's screen, so the scroll moves
        // nothing and a second shot would be byte for byte cover-*-many; it's kept only on a screen where it scrolls in.
        ScreenShots.shootIfScrolled(compose, "calendars", name, header, before)
        ScreenShots.assertSensible(compose, name)
        // Found and fixing week 9, A4 (g08 7): the expired Outlook's calendar reads "Paused", never "On", under its
        // account's "Access expired"; the Google calendars stay "On".
        val expired = accounts(Fill.MANY).filter { it.needsReconnect }.map { CalendarAccountRules.key(it.provider, it.email) }
        core.calendarsOnToday.value.forEach { c ->
            val paused = CalendarOnTodayChoiceRules.paused(c, expired)
            if (compose.onAllNodes(hasContentDescription(CalendarOnTodayChoiceRules.row(c, paused).spoken)).fetchSemanticsNodes().isEmpty()) {
                fail("$name: no ON TODAY row for ${c.label} saying ${CalendarOnTodayChoiceRules.row(c, paused).value}")
            }
        }
        val outlook = core.calendarsOnToday.value.filter { it.key.startsWith("microsoft|") }
        if (outlook.isEmpty() || outlook.any { !CalendarOnTodayChoiceRules.paused(it, expired) }) fail("$name: the expired Outlook's calendar isn't paused ($outlook)")
        if (core.calendarsOnToday.value.any { it.key.startsWith("google|") && CalendarOnTodayChoiceRules.paused(it, expired) }) fail("$name: a Google calendar reads paused")
        ScreenShots.assertShows(compose, name, CalendarOnTodayChoiceRules.PAUSED)
        ScreenShots.assertShows(compose, name, "Kids")
        ScreenShots.assertShows(compose, name, "Personal")
    }

    /** Quality gate slice 33: on the cover screen an account's actions sit under its words, never squeezing them. */
    private fun actionsUnderWords(name: String, list: List<ConnectedAccount>) {
        list.forEach { a ->
            val label = when {
                a.needsReconnect -> "Reconnect"
                else -> a.editingAction?.label ?: return@forEach
            }
            val status = compose.onAllNodes(hasText(a.shownStatus), useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()
                ?: return@forEach // below the fold
            val button = compose.onAllNodes(hasText(label), useUnmergedTree = true).fetchSemanticsNodes()
                .firstOrNull { it.boundsInRoot.top >= status.boundsInRoot.top - 1f } ?: fail("$name: no $label for ${a.title}")
            if (button.boundsInRoot.top < status.boundsInRoot.bottom - 1f) fail("$name: ${a.title}'s $label sits beside its words")
            // Quality gate slice 34: the card ends just under its button (its 48 dp touch height is its room), no tall
            // empty band under it.
            ScreenShots.assertHugs(compose, name, "account:${a.provider}:${a.email}", label, maxGapDp = 8f, tap = true)
        }
    }

    /**
     * Quality gate slice 35: an ON TODAY row's line never leaves "Outlook ·" alone above its address; a line too narrow
     * for it whole drops the provider (core CalendarRules.detailShort). Each detail line is shown whole or short.
     */
    private fun providerNeverAlone(name: String, core: MekaCore) {
        val choices = core.calendarsOnToday.value.filter { it.detail != null }
        // Weekly walk-through 2026-11-02, A7: a row names its account by title, never by address.
        choices.firstOrNull { '@' in it.detail.orEmpty() }?.let { fail("$name: ON TODAY shows an address: \"${it.detail}\"") }
        // Found and fixing week 9, A4: an expired account's calendar draws its line with "not updating until you reconnect".
        val expired = runBlocking { core.connectedAccounts() }.filter { it.needsReconnect }.map { CalendarAccountRules.key(it.provider, it.email) }
        val wanted = choices.flatMap { c ->
            val p = CalendarOnTodayChoiceRules.paused(c, expired)
            listOfNotNull(CalendarOnTodayChoiceRules.detail(c, p), CalendarOnTodayChoiceRules.detailShort(c, p))
        }.map { DateGlue.plain(it) }.toSet()
        val bad = mutableListOf<String>()
        var seen = 0
        fun walk(n: SemanticsNode) {
            val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }
            val action = n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action
            if (text != null && action != null && DateGlue.plain(text) in wanted) {
                seen++
                val results = mutableListOf<TextLayoutResult>()
                action(results)
                results.firstOrNull()?.let { r ->
                    for (line in 0 until r.lineCount) {
                        val words = DateGlue.plain(text.substring(r.getLineStart(line), r.getLineEnd(line))).trim()
                        if (CalendarRules.PROVIDER_NAMES.any { words == "$it ·" || words == it && r.lineCount > 1 }) bad += "\"$words\" in \"${DateGlue.plain(text)}\""
                    }
                }
            }
            n.children.forEach { walk(it) }
        }
        walk(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode())
        if (seen < choices.size) fail("$name: ${choices.size - seen} of ON TODAY's lines not drawn as their whole or short line")
        if (bad.isNotEmpty()) fail("$name leaves a provider alone on a line:\n" + bad.joinToString("\n") { "- $it" })
    }

    /**
     * Works by hand: a calendar's row opens its On · Off sheet (walk-through week 5, A17: no switch on the page); Off
     * takes it off Today and the row says Off; On puts it back; Rename opens its sheet and Save keeps a new name.
     */
    private fun byHand(core: MekaCore) {
        // Week 10, A8 (g09 3): the Kids calendar, as the Calendar's by-hand shot has it renamed.
        val first = core.calendarsOnToday.value.firstOrNull { it.canRename && it.label == "Kids" } ?: fail("Calendars: no Kids on Today (${core.calendarsOnToday.value})")
        if (!first.onToday) fail("Calendars: ${first.label} starts off Today")
        if (compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch)).fetchSemanticsNodes().isNotEmpty()) {
            fail("Calendars: a switch is still open on the page")
        }
        fun now() = core.calendarsOnToday.value.firstOrNull { it.key == first.key } ?: fail("Calendars: ${first.label} went away")
        fun waitFor(done: () -> Boolean) {
            repeat(40) {
                if (done()) return
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                Thread.sleep(50)
                compose.mainClock.advanceTimeBy(100)
            }
        }
        fun sheetOpen() = compose.onAllNodesWithTag(NOTIFY_CHOICE_SHEET_TAG).fetchSemanticsNodes().isNotEmpty()
        fun choose(label: String, says: String) {
            val r = CalendarOnTodayChoiceRules.row(now())
            val row = compose.onAllNodes(hasContentDescription(r.spoken) and hasClickAction())
            if (row.fetchSemanticsNodes().isEmpty()) fail("Calendars: no \"${r.spoken}\" row for ${first.label}")
            row[0].performSemanticsAction(SemanticsActions.OnClick)
            waitFor { sheetOpen() }
            if (!sheetOpen()) fail("Calendars: ${first.label}'s row opened no sheet")
            val said = SemanticsMatcher("says \"$says\"") { n ->
                n.config.getOrNull(SemanticsProperties.Text)?.any { DateGlue.plain(it.text).contains(says) } == true
            }
            if (compose.onAllNodes(said and hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) {
                fail("Calendars: ${first.label}'s sheet doesn't say \"$says\"")
            }
            compose.onAllNodes(hasText(label) and hasClickAction() and hasAnyAncestor(hasTestTag(NOTIFY_CHOICE_SHEET_TAG)))[0]
                .performSemanticsAction(SemanticsActions.OnClick)
            waitFor { !sheetOpen() }
            if (sheetOpen()) fail("Calendars: choosing $label didn't close ${first.label}'s sheet")
        }
        choose("Off", "off Today and your day")
        waitFor { !now().onToday }
        turns()
        if (now().onToday) fail("Calendars: Off in ${first.label}'s sheet left it on Today")
        ScreenShots.assertShows(compose, "calendars-by-hand", "Off")
        choose("On", "Its events show on Today")
        waitFor { now().onToday }
        turns()
        if (!now().onToday) fail("Calendars: On in ${first.label}'s sheet left it off Today")
        val after = now()
        // Walk-through week 5, A17: Rename opens the one-line sheet (no box unfolding on the page); Save stays dark
        // until the name changes, then keeps it and closes the sheet, and the row reads the new name.
        val rename = compose.onAllNodes(hasContentDescription("Rename ${after.label}") and hasClickAction(), useUnmergedTree = true)
        if (rename.fetchSemanticsNodes().isEmpty()) fail("Calendars: no Rename for ${after.label}")
        rename[0].performSemanticsAction(SemanticsActions.OnClick)
        turns(1_000)
        fun nameField() = compose.onAllNodes(hasContentDescription("Name for ${after.defaultLabel}") and
            SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText), useUnmergedTree = true)
        if (nameField().fetchSemanticsNodes().isEmpty()) fail("Calendars: Rename ${after.label} opened no sheet with its name field")
        val save = SemanticsMatcher.expectValue(SemanticsProperties.ContentDescription, listOf("Save, Rename ${after.label}"))
        if (compose.onAllNodes(save and androidx.compose.ui.test.isNotEnabled(), useUnmergedTree = true).fetchSemanticsNodes().isEmpty()) {
            fail("Calendars: Rename's Save is lit before the name changed")
        }
        nameField()[0].performSemanticsAction(SemanticsActions.SetText) { it(androidx.compose.ui.text.AnnotatedString(ShotLife.KIDS_RENAMED)) }
        turns(300)
        val lit = compose.onAllNodes(save and androidx.compose.ui.test.isEnabled(), useUnmergedTree = true)
        if (lit.fetchSemanticsNodes().isEmpty()) fail("Calendars: Rename's Save stayed dark for a new name")
        lit[0].performSemanticsAction(SemanticsActions.OnClick)
        waitFor { now().label == "School run" && nameField().fetchSemanticsNodes().isEmpty() }
        turns()
        if (now().label != "School run") fail("Calendars: Save in Rename didn't keep the name (${now().label})")
        if (nameField().fetchSemanticsNodes().isNotEmpty()) fail("Calendars: Save didn't close Rename's sheet")
        ScreenShots.assertShows(compose, "calendars-by-hand", "School run")
        // Walk-through week 7, A11: the renamed row's line says the name it had, so it never reads like the row above.
        if (now().detail?.endsWith("was ${after.defaultLabel}") != true) fail("Calendars: renamed, its line doesn't say it was ${after.defaultLabel} (${now().detail})")
        // Walk-through week 6, A12: the by-hand shot shows what the hand did (the calendar renamed, back on Today), not
        // the one state again; every calendar it started with is still listed.
        if (core.calendarsOnToday.value.none { it.key == first.key && it.onToday }) fail("Calendars: ${first.label} isn't on Today after On")
        ScreenShots.reshootAfterHand(compose, "calendars", "inner-dark-by-hand")
    }

    /**
     * Walk-through week 5, A17 by hand: Home's row opens its sheet; a name that can't be a town keeps it open with why;
     * Oakfield saves, closes the sheet, and the row then reads it. Through the semantics only (no shot, no scrolling).
     */
    private fun weatherByHand(core: MekaCore) {
        fun open() {
            val row = compose.onAllNodes(hasContentDescription("Home weather, ", substring = true) and hasClickAction())
            if (row.fetchSemanticsNodes().isEmpty()) fail("Calendars: no Home weather row")
            row[0].performSemanticsAction(SemanticsActions.OnClick)
            turns(1_000)
        }
        fun field() = compose.onAllNodes(hasContentDescription(WeatherPlaceChoiceRules.HOME_SPOKEN) and
            SemanticsMatcher.keyIsDefined(SemanticsProperties.EditableText), useUnmergedTree = true)
        fun type(text: String) {
            field()[0].performSemanticsAction(SemanticsActions.SetText) { it(androidx.compose.ui.text.AnnotatedString(text)) }
            turns(300)
            compose.onAllNodes(hasContentDescription("Save, Home") and hasClickAction(), useUnmergedTree = true)[0]
                .performSemanticsAction(SemanticsActions.OnClick)
        }
        open()
        if (field().fetchSemanticsNodes().isEmpty()) fail("Calendars: Home's sheet has no field")
        // The sheet is a dialog, a second root: look across both (ScreenShots.assertShows reads the one root).
        // Its lines keep their words together with no-break spaces (LoneWordGlue), so they're read plain.
        fun shows(words: String) = compose.onAllNodes(SemanticsMatcher("shows \"$words\"") { n ->
            n.config.getOrNull(SemanticsProperties.Text)?.any { words in DateGlue.plain(it.text) } == true
        }, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        if (!shows("The town for Today")) fail("Calendars: Home's sheet doesn't say what the town is for")
        type("<b>")
        turns(1_000)
        if (!shows("look like a town")) fail("Calendars: \"<b>\" wasn't refused with why")
        if (field().fetchSemanticsNodes().isEmpty()) fail("Calendars: a refused name closed Home's sheet")
        type("Oakfield")
        // The town reaches the view before the save returns, and the sheet closes only then: wait (in real time) for both.
        fun saved() = core.weatherView.value.placeChoice.name == "Oakfield" && field().fetchSemanticsNodes().isEmpty()
        for (i in 1..100) {
            if (saved()) break
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            compose.mainClock.advanceTimeBy(100)
        }
        turns(1_500)
        if (core.weatherView.value.placeChoice.name != "Oakfield") fail("Calendars: Home saved as \"${core.weatherView.value.placeChoice.name}\"")
        if (field().fetchSemanticsNodes().isNotEmpty()) fail("Calendars: Home's sheet stayed open after Save")
        if (compose.onAllNodes(hasContentDescription("Home weather, Oakfield") and hasClickAction()).fetchSemanticsNodes().isEmpty()) {
            fail("Calendars: the Home row doesn't read Oakfield")
        }
    }

    @Test @Config(qualifiers = ScreenShots.COVER) fun coverEmpty() { calendars("cover-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverOne() { calendars("cover-dark-one", Fill.ONE) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverMany() { calendars("cover-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverManyLight() { calendars("cover-light-many", Fill.MANY, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun innerEmpty() { calendars("inner-dark-empty", Fill.EMPTY) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun innerMany() { calendars("inner-dark-many", Fill.MANY) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverManyOnToday() { onTodayShot("cover-dark-many-on-today") }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverManyOnTodayLight() { onTodayShot("cover-light-many-on-today", ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.INNER) fun byHand() { byHand(calendars("inner-dark-by-hand", Fill.HAND)) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun infoByHand() { infoByHand("cover-dark-one-info") }
    @Test @Config(qualifiers = ScreenShots.COVER) fun connectByHand() { connectByHand(calendars("cover-dark-empty-connect", Fill.EMPTY, shot = false)) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun coverOneLight() { calendars("cover-light-one", Fill.ONE, ThemeChoice.LIGHT) }
    @Test @Config(qualifiers = ScreenShots.COVER) fun weatherByHand() { weatherByHand(calendars("cover-dark-weather-by-hand", Fill.EMPTY, shot = false)) }
}
