package os.meka.android.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import kotlin.math.abs
import kotlin.test.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import os.meka.android.ask.AiSpendRow
import os.meka.android.ask.ErrandCard
import os.meka.android.ask.slimPill
import os.meka.android.ask.TimerCard
import os.meka.android.ask.FuelRow
import os.meka.android.ask.tripCard
import os.meka.android.goals.FastingTodayCardView
import os.meka.android.today.scheduleSegment
import os.meka.core.domain.CardEdge
import os.meka.core.domain.FastingTodayCard
import androidx.compose.foundation.layout.height
import os.meka.android.ask.LifePageCard
import os.meka.android.designsystem.Meka
import os.meka.android.designsystem.MekaDarkColors
import os.meka.android.designsystem.MekaLightColors
import os.meka.android.designsystem.MekaTheme
import os.meka.android.designsystem.ThemeChoice
import os.meka.android.work.ObiCallsEntry
import os.meka.android.goals.ProgressRing
import os.meka.android.today.NeedsYouGroupBoxEnd
import os.meka.android.today.NeedsYouGroupHeadView
import os.meka.android.today.HeaderTilesRow
import os.meka.android.today.EveningCardView
import os.meka.core.domain.EveningCard
import os.meka.core.domain.HeaderTile
import os.meka.core.domain.HeaderTileKind
import os.meka.core.domain.NeedsYouGroup
import os.meka.core.domain.NeedsYouGroupHead
import os.meka.core.domain.PageCard
import os.meka.core.domain.StandingErrand
import os.meka.core.domain.WorkingOnCard
import os.meka.core.domain.PageRow
import androidx.compose.ui.test.onAllNodesWithTag
import kotlinx.datetime.TimeZone
import kotlin.random.Random
import os.meka.android.designsystem.SwitchPill
import os.meka.android.news.TodayNewsRow
import os.meka.core.domain.NewsItem
import os.meka.core.domain.NewsTicker
import os.meka.core.facade.MekaCore
import os.meka.core.sync.InMemoryReplicaStore

/**
 * Walk-through 2026-11-15, A21 part 2 (Light contrast): the white cards on AI, Obi on calls, Setup, Health, Activity
 * and Recovery sat on Light's off-white page with no edge; part 3 adds every Life page's card (Trips, School, Reading…). In Light they now draw a 1 dp edge in the track ink (as
 * Money's, [MoneyLightEdgeTest]); in Dark none. Measured on the card's left edge, half way down. Invented words only.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = ShotApplication::class, qualifiers = ScreenShots.COVER)
class LightCardEdgeTest {
    @get:Rule
    val compose = createComposeRule()

    private fun close(a: Color, b: Color) = abs(a.red - b.red) < 0.04f && abs(a.green - b.green) < 0.04f && abs(a.blue - b.blue) < 0.04f

    private fun leftEdge(choice: ThemeChoice, card: @Composable (Modifier) -> Unit): Color {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, choice)
        compose.setContent {
            MekaTheme {
                Box(Modifier.width(320.dp).background(Meka.colors.background).padding(16.dp)) {
                    card(Modifier.testTag("card"))
                }
            }
        }
        compose.waitForIdle()
        val px = compose.onNodeWithTag("card").captureToImage().toPixelMap()
        return px[0, px.height / 2]
    }

    private val obiCalls: @Composable (Modifier) -> Unit = { m -> ObiCallsEntry("Obi rings businesses for you", m) {} }
    private val ai: @Composable (Modifier) -> Unit = { m -> AiSpendRow(null, m) }

    @Test
    fun obiOnCallsHasAnEdgeInLight() {
        val edge = leftEdge(ThemeChoice.LIGHT, obiCalls)
        if (!close(edge, MekaLightColors.track)) fail("Light: Obi on calls' edge is $edge, not the track ink")
    }

    @Test
    fun theAiRowHasAnEdgeInLight() {
        val edge = leftEdge(ThemeChoice.LIGHT, ai)
        if (!close(edge, MekaLightColors.track)) fail("Light: the AI row's edge is $edge, not the track ink")
    }

    private val lifeCard: @Composable (Modifier) -> Unit = { m ->
        LifePageCard(
            PageCard("trips", "Your trips", 1, listOf(PageRow("trip:1", "Lisbon", "3 nights", "Fri 4 Dec", false)), null),
            m, onMore = {}, onRow = {},
        )
    }

    @Test
    fun aLifePageCardHasAnEdgeInLight() {
        val edge = leftEdge(ThemeChoice.LIGHT, lifeCard)
        if (!close(edge, MekaLightColors.track)) fail("Light: a Life page card's edge is $edge, not the track ink")
    }

    @Test
    fun aLifePageCardHasNoEdgeInDark() {
        val edge = leftEdge(ThemeChoice.DARK, lifeCard)
        if (!close(edge, MekaDarkColors.surface)) fail("Dark: a Life page card's edge is $edge, not the surface")
    }

    /** Walk-through 2026-11-22, A22 (g2-needs-01 14): Working on's light-grey cards sat on the off-white page with no edge. */
    private val workingOnCard: @Composable (Modifier) -> Unit = { m ->
        ErrandCard(WorkingOnCard(StandingErrand.FOLLOW_UPS, "Watching 2 things you're waiting on", null, "Follow-up chaser"), m) {}
    }

    @Test
    fun aWorkingOnCardHasAnEdgeInLight() {
        val edge = leftEdge(ThemeChoice.LIGHT, workingOnCard)
        if (!close(edge, MekaLightColors.track)) fail("Light: a Working on card's edge is $edge, not the track ink")
    }

    @Test
    fun aWorkingOnCardHasNoEdgeInDark() {
        val edge = leftEdge(ThemeChoice.DARK, workingOnCard)
        if (!close(edge, MekaDarkColors.surfaceRaised)) fail("Dark: a Working on card's edge is $edge, not its own surface")
    }

    /** Walk-through 2026-11-22, A22 (g3-today-00 12): Today's fasting card and Schedule card were white on Light's page with no edge. */
    private val fastingCard: @Composable (Modifier) -> Unit = { m ->
        FastingTodayCardView(FastingTodayCard("f1", "Fasting", "13:30", "Switching to fat", "2 h 30 to go · 12:00", 0.6f, "Fasting"), {}, {}, m)
    }

    private fun scheduleRow(edge: CardEdge): @Composable (Modifier) -> Unit = { m -> Box(m.scheduleSegment(edge).height(40.dp)) }

    @Test
    fun todaysFastingCardHasAnEdgeInLight() {
        val edge = leftEdge(ThemeChoice.LIGHT, fastingCard)
        if (!close(edge, MekaLightColors.track)) fail("Light: Today's fasting card's edge is $edge, not the track ink")
    }

    @Test
    fun todaysFastingCardHasNoEdgeInDark() {
        val edge = leftEdge(ThemeChoice.DARK, fastingCard)
        if (!close(edge, MekaDarkColors.surface)) fail("Dark: Today's fasting card's edge is $edge, not the surface")
    }

    // One row per test: the rule's activity takes setContent once.
    private fun scheduleSideInLight(e: CardEdge) {
        val edge = leftEdge(ThemeChoice.LIGHT, scheduleRow(e))
        if (!close(edge, MekaLightColors.track)) fail("Light: a $e Schedule row's side is $edge, not the track ink")
    }

    @Test fun theScheduleCardsOnlyRowHasItsSidesInLight() = scheduleSideInLight(CardEdge.ONLY)
    @Test fun theScheduleCardsFirstRowHasItsSidesInLight() = scheduleSideInLight(CardEdge.FIRST)
    @Test fun aScheduleCardsMiddleRowHasItsSidesInLight() = scheduleSideInLight(CardEdge.MIDDLE)
    @Test fun theScheduleCardsLastRowHasItsSidesInLight() = scheduleSideInLight(CardEdge.LAST)

    @Test
    fun theScheduleCardHasNoEdgeInDark() {
        val edge = leftEdge(ThemeChoice.DARK, scheduleRow(CardEdge.ONLY))
        if (!close(edge, MekaDarkColors.surface)) fail("Dark: the Schedule card's side is $edge, not the surface")
    }

    /** Walk-through 2026-11-22, A22 (finding 13): Trip lists' group cards (Documents) and the unpicked Me / Kids chips were white on Light's page. */
    private fun tripPiece(p: os.meka.core.domain.TripBesideRules.Piece): @Composable (Modifier) -> Unit =
        { m -> Box(m.then(Modifier.tripCard(p)).height(40.dp)) }

    private fun tripSideInLight(p: os.meka.core.domain.TripBesideRules.Piece) {
        val edge = leftEdge(ThemeChoice.LIGHT, tripPiece(p))
        if (!close(edge, MekaLightColors.track)) fail("Light: a $p Trip lists card piece's side is $edge, not the track ink")
    }

    @Test fun aTripListsCardsOnlyPieceHasItsSidesInLight() = tripSideInLight(os.meka.core.domain.TripBesideRules.Piece.ONLY)
    @Test fun aTripListsCardsHeadHasItsSidesInLight() = tripSideInLight(os.meka.core.domain.TripBesideRules.Piece.FIRST)
    @Test fun aTripListsCardsMiddleRowHasItsSidesInLight() = tripSideInLight(os.meka.core.domain.TripBesideRules.Piece.MIDDLE)
    @Test fun aTripListsCardsLastRowHasItsSidesInLight() = tripSideInLight(os.meka.core.domain.TripBesideRules.Piece.LAST)

    @Test
    fun aTripListsCardHasNoEdgeInDark() {
        val edge = leftEdge(ThemeChoice.DARK, tripPiece(os.meka.core.domain.TripBesideRules.Piece.ONLY))
        if (!close(edge, MekaDarkColors.surface)) fail("Dark: a Trip lists card's side is $edge, not the surface")
    }

    private val tripWhoChip: @Composable (Modifier) -> Unit = { m ->
        androidx.compose.material3.Text("Kids", m.then(Modifier.slimPill(Meka.colors.surface, edge = true)))
    }

    @Test
    fun anUnpickedTripWhoChipHasAnEdgeInLight() {
        val edge = leftEdge(ThemeChoice.LIGHT, tripWhoChip)
        if (!close(edge, MekaLightColors.track)) fail("Light: an unpicked Me / Kids chip's edge is $edge, not the track ink")
    }

    @Test
    fun anUnpickedTripWhoChipHasNoEdgeInDark() {
        val edge = leftEdge(ThemeChoice.DARK, tripWhoChip)
        if (!close(edge, MekaDarkColors.surface)) fail("Dark: an unpicked Me / Kids chip's edge is $edge, not the surface")
    }

    /** Walk-through 2026-11-22, A22 (g4 16): Calendars' account and On Today cards barely separated from Light's page. */
    private val calendarAccount: @Composable (Modifier) -> Unit = { m ->
        os.meka.android.today.AccountRow(
            os.meka.core.facade.ConnectedAccount("google", "alex@example.org", "ok", 0L), m, onReconnect = {}, onEditing = {},
        )
    }

    private val calendarOnToday: @Composable (Modifier) -> Unit = { m ->
        os.meka.android.today.CalendarSwitchRow(os.meka.core.domain.CalendarChoice("g:1", "Personal", "Google", true), m) {}
    }

    @Test
    fun aCalendarsAccountCardHasAnEdgeInLight() {
        val edge = leftEdge(ThemeChoice.LIGHT, calendarAccount)
        if (!close(edge, MekaLightColors.track)) fail("Light: a Calendars account card's edge is $edge, not the track ink")
    }

    @Test
    fun aCalendarsAccountCardHasNoEdgeInDark() {
        val edge = leftEdge(ThemeChoice.DARK, calendarAccount)
        if (!close(edge, MekaDarkColors.surfaceRaised)) fail("Dark: a Calendars account card's edge is $edge, not its own surface")
    }

    @Test
    fun aCalendarsOnTodayRowHasAnEdgeInLight() {
        val edge = leftEdge(ThemeChoice.LIGHT, calendarOnToday)
        if (!close(edge, MekaLightColors.track)) fail("Light: a Calendars On Today row's edge is $edge, not the track ink")
    }

    @Test
    fun aCalendarsOnTodayRowHasNoEdgeInDark() {
        val edge = leftEdge(ThemeChoice.DARK, calendarOnToday)
        if (!close(edge, MekaDarkColors.surface)) fail("Dark: a Calendars On Today row's edge is $edge, not the surface")
    }

    @Test
    fun noEdgeInDark() {
        val edge = leftEdge(ThemeChoice.DARK, obiCalls)
        if (!close(edge, MekaDarkColors.surface)) fail("Dark: Obi on calls' edge is $edge, not the surface")
    }

    /** A21 part 4: Goals' empty ring drew its track in surfaceRaised (~1.1:1 on Light's page); now the bars' track ink. */
    private fun ringTop(choice: ThemeChoice): Color {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, choice)
        compose.setContent {
            MekaTheme {
                Box(Modifier.testTag("ring").background(Meka.colors.background).padding(16.dp)) { ProgressRing(0f, 0) }
            }
        }
        compose.waitForIdle()
        val px = compose.onNodeWithTag("ring").captureToImage().toPixelMap()
        // The tag is on the outer box (the tag after the padding would name only the 40 dp ring's own space): the ring is
        // 40 dp inside 16 dp of padding (72 dp across), so its 4 dp stroke's middle sits 18 dp from the top.
        return px[px.width / 2, px.height * 18 / 72]
    }

    @Test
    fun goalsEmptyRingIsSeenInLight() {
        val top = ringTop(ThemeChoice.LIGHT)
        if (!close(top, MekaLightColors.track)) fail("Light: Goals' empty ring is $top, not the track ink")
    }

    @Test
    fun goalsEmptyRingIsSeenInDark() {
        // Week 9 A15 (g06 6, core FaintMarks): Dark's empty ring was surfaceRaised (1.1:1 on its card); it is the ring
        // track ink now, the track token a quarter of the way to the tertiary ink.
        val top = ringTop(ThemeChoice.DARK)
        val want = os.meka.android.designsystem.LightInk.ringTrack(MekaDarkColors, dark = true)
        if (!close(top, want)) fail("Dark: Goals' empty ring is $top, not the ring track ink $want")
        if (close(top, MekaDarkColors.surfaceRaised)) fail("Dark: Goals' empty ring is still surfaceRaised")
    }

    /** A21 part 5: Needs you's group box (head, rows, foot) is the surface on Light's page; in Light it gets the edge. */
    private fun groupHead(open: Boolean): @Composable (Modifier) -> Unit = { m ->
        NeedsYouGroupHeadView(NeedsYouGroupHead(NeedsYouGroup.MESSAGES, "Messages", "2", "${ShotLife.PARTNER}, Lee", open, "Messages, 2"), {}, m)
    }

    @Test
    fun aClosedNeedsYouGroupHasAnEdgeInLight() {
        val edge = leftEdge(ThemeChoice.LIGHT, groupHead(open = false))
        if (!close(edge, MekaLightColors.track)) fail("Light: a closed Needs you group's edge is $edge, not the track ink")
    }

    @Test
    fun anOpenNeedsYouGroupHeadKeepsItsSidesInLight() {
        val edge = leftEdge(ThemeChoice.LIGHT, groupHead(open = true))
        if (!close(edge, MekaLightColors.track)) fail("Light: an open Needs you group head's side is $edge, not the track ink")
    }

    @Test
    fun aNeedsYouGroupHasNoEdgeInDark() {
        val edge = leftEdge(ThemeChoice.DARK, groupHead(open = false))
        if (!close(edge, MekaDarkColors.surface)) fail("Dark: a Needs you group's edge is $edge, not the surface")
    }

    @Test
    fun theNeedsYouBoxFootClosesWithAnEdgeInLight() {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, ThemeChoice.LIGHT)
        compose.setContent {
            MekaTheme {
                Box(Modifier.width(320.dp).background(Meka.colors.background).padding(16.dp)) {
                    NeedsYouGroupBoxEnd(Modifier.testTag("foot"))
                }
            }
        }
        compose.waitForIdle()
        val px = compose.onNodeWithTag("foot").captureToImage().toPixelMap()
        val bottom = px[px.width / 2, px.height - 1]
        if (!close(bottom, MekaLightColors.track)) fail("Light: the box's foot is $bottom along its bottom, not the track ink")
    }

    /** A21 part 6: Today's tiles (TASKS · NEXT · MAIL, Also today, the habit chips, the day tiles) are the surface on Light's page. */
    private val headerTile: @Composable (Modifier) -> Unit = { m ->
        HeaderTilesRow(listOf(HeaderTile(HeaderTileKind.TASKS, "TASKS", "3 left", "of 5 today", "Tasks, 3 left")), {}, m)
    }

    @Test
    fun todaysTilesHaveAnEdgeInLight() {
        val edge = leftEdge(ThemeChoice.LIGHT, headerTile)
        if (!close(edge, MekaLightColors.track)) fail("Light: Today's TASKS tile's edge is $edge, not the track ink")
    }

    @Test
    fun todaysTilesHaveNoEdgeInDark() {
        val edge = leftEdge(ThemeChoice.DARK, headerTile)
        if (!close(edge, MekaDarkColors.surface)) fail("Dark: Today's TASKS tile's edge is $edge, not the surface")
    }

    /** A21 part 7: Today's raised cards (the evening card, the motion card, the mail cards) on Light's page. */
    private val eveningCard: @Composable (Modifier) -> Unit = { m ->
        EveningCardView(EveningCard("This evening", emptyList(), 0), onStep = {}, onLater = null, modifier = m)
    }

    @Test
    fun todaysRaisedCardsHaveAnEdgeInLight() {
        val edge = leftEdge(ThemeChoice.LIGHT, eveningCard)
        if (!close(edge, MekaLightColors.track)) fail("Light: Today's evening card's edge is $edge, not the track ink")
    }

    @Test
    fun todaysRaisedCardsHaveNoEdgeInDark() {
        val edge = leftEdge(ThemeChoice.DARK, eveningCard)
        if (!close(edge, MekaDarkColors.surfaceRaised)) fail("Dark: Today's evening card's edge is $edge, not the raised surface")
    }

    /** A21 part 8: Today's NEWS cards (and the bedside clock's headline strip, the same card ink) on Light's page. */
    private fun newsCardEdge(choice: ThemeChoice): Color {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, choice)
        val core = MekaCore(
            householdId = "hh", deviceId = "android", store = InMemoryReplicaStore(), transport = null,
            secureRandom = Random(3), timeZone = { TimeZone.of("Europe/London") }, nowMs = { 0L },
        )
        val ticker = NewsTicker(null, listOf(NewsItem("s1", "A town opens a new library", null, "BBC News", "top", "BBC News · 49 min ago", null, 0L)))
        compose.setContent {
            MekaTheme {
                Box(Modifier.width(360.dp).background(Meka.colors.background).padding(16.dp)) {
                    TodayNewsRow(core, ticker, openStory = {}, openMatch = {})
                }
            }
        }
        compose.waitForIdle()
        val px = compose.onAllNodesWithTag("today-news-card")[0].captureToImage().toPixelMap()
        return px[0, px.height / 2]
    }

    @Test
    fun todaysNewsCardsHaveAnEdgeInLight() {
        val edge = newsCardEdge(ThemeChoice.LIGHT)
        if (!close(edge, MekaLightColors.track)) fail("Light: Today's news card's edge is $edge, not the track ink")
    }

    @Test
    fun todaysNewsCardsHaveNoEdgeInDark() {
        val edge = newsCardEdge(ThemeChoice.DARK)
        if (!close(edge, MekaDarkColors.surface)) fail("Dark: Today's news card's edge is $edge, not the surface")
    }

    /** A21 part 8: an Off pill's word was onAccent on the hairline fill (1.1:1 in Dark); now the secondary ink. */
    private fun offPillInk(choice: ThemeChoice): List<Float> {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, choice)
        compose.setContent {
            MekaTheme {
                Box(Modifier.background(Meka.colors.surface).padding(16.dp)) {
                    SwitchPill(on = false, fill = Meka.colors.hairline, modifier = Modifier.testTag("card"))
                }
            }
        }
        compose.waitForIdle()
        val px = compose.onNodeWithTag("card").captureToImage().toPixelMap()
        val lum = ArrayList<Float>()
        for (x in 0 until px.width) for (y in px.height / 4 until px.height * 3 / 4) {
            val c = px[x, y]
            lum += 0.2126f * c.red + 0.7152f * c.green + 0.0722f * c.blue
        }
        return lum
    }

    @Test
    fun anOffPillsWordReadsInDark() {
        val brightest = offPillInk(ThemeChoice.DARK).max()
        if (brightest < 0.45f) fail("Dark: the Off pill's word peaks at $brightest, too close to its hairline fill")
    }

    @Test
    fun anOffPillsWordReadsInLight() {
        val darkest = offPillInk(ThemeChoice.LIGHT).min()
        if (darkest > 0.55f) fail("Light: the Off pill's word bottoms at $darkest, too close to its hairline fill")
    }

    /**
     * A21 part 9: Train queue's and Watch's white cards, and Tomorrow's and Talk's pale pills, on the page. Returns the
     * pixel nearest the edge colour among the first three columns at half height (a pill's round end is antialiased).
     */
    private fun edgeOf(choice: ThemeChoice, tag: String, want: Color, content: @Composable () -> Unit): Color {
        val context = ApplicationProvider.getApplicationContext<ShotApplication>()
        ThemeChoice.save(context, choice)
        compose.setContent {
            MekaTheme {
                Box(Modifier.width(360.dp).background(Meka.colors.background).padding(16.dp)) { content() }
            }
        }
        compose.waitForIdle()
        // The unmerged tree: a tag's bounds are its own place in the chain, not a merging node's further in.
        val px = compose.onAllNodesWithTag(tag, useUnmergedTree = true)[0].captureToImage().toPixelMap()
        val y = px.height / 2
        return (0 until minOf(3, px.width)).map { px[it, y] }
            .minBy { abs(it.red - want.red) + abs(it.green - want.green) + abs(it.blue - want.blue) }
    }

    private val queueRow = os.meka.core.domain.QueueRow(
        "q1", "https://example.org/a", "Why trains run late", "example.org · Article", "article", false, "Why trains run late",
    )

    private fun queueCard(): @Composable () -> Unit = {
        os.meka.android.ask.QueueRowView(
            queueRow, Modifier, offline = null, onOpen = {}, primary = "Done", onPrimary = {}, onRemove = {},
        )
    }

    // The row's own semantics (merged, inside its padding) would give the tag the padded bounds, so the test wraps it.
    private fun watchRow(): @Composable () -> Unit = {
        Box(Modifier.testTag("watch-wrap")) { os.meka.android.ask.WatchLinkRowView(
            os.meka.core.domain.LinkedWatchRow("w1", "Galaxy Watch", "Linked today"), enabled = true, modifier = Modifier, onUnlink = {},
        ) }
    }

    private fun talkPill(): @Composable () -> Unit = {
        os.meka.android.ask.TalkSection(
            os.meka.core.domain.TalkSetupSection("Side key", "Not set up yet", false, listOf("Hold the side key."), "Open default apps"),
            Modifier, onAction = {},
        )
    }

    @Test
    fun trainQueuesCardsHaveAnEdgeInLight() {
        val edge = edgeOf(ThemeChoice.LIGHT, "queue-card", MekaLightColors.track, queueCard())
        if (!close(edge, MekaLightColors.track)) fail("Light: Train queue's card's edge is $edge, not the track ink")
    }

    @Test
    fun trainQueuesCardsHaveNoEdgeInDark() {
        val edge = edgeOf(ThemeChoice.DARK, "queue-card", MekaDarkColors.surface, queueCard())
        if (!close(edge, MekaDarkColors.surface)) fail("Dark: Train queue's card's edge is $edge, not the surface")
    }

    @Test
    fun watchsRowsHaveAnEdgeInLight() {
        val edge = edgeOf(ThemeChoice.LIGHT, "watch-wrap", MekaLightColors.track, watchRow())
        if (!close(edge, MekaLightColors.track)) fail("Light: Watch's row's edge is $edge, not the track ink")
    }

    @Test
    fun watchsRowsHaveNoEdgeInDark() {
        val edge = edgeOf(ThemeChoice.DARK, "watch-wrap", MekaDarkColors.surface, watchRow())
        if (!close(edge, MekaDarkColors.surface)) fail("Dark: Watch's row's edge is $edge, not the surface")
    }

    /** Week 8, A15: the pill is gold now, inside a raised card; the card has the edge. */
    @Test
    fun talksCardsHaveAnEdgeInLight() {
        val talk = edgeOf(ThemeChoice.LIGHT, os.meka.android.ask.TALK_CARD_TAG, MekaLightColors.track, talkPill())
        if (!close(talk, MekaLightColors.track)) fail("Light: Talk's card's edge is $talk, not the track ink")
    }

    /** Walk-through 2026-11-22, A22 (g6d 11): Car's parking timer card (and its fuel rows) were white on Light's page. */
    private val timerCard: @Composable (Modifier) -> Unit = { m ->
        TimerCard(
            os.meka.core.domain.TimerRow(
                carId = "c1", title = "Car", line = "Paid until 15:30 · 1 h 20 left", lit = false, ended = false,
                endText = "15:30", note = null, timer = os.meka.core.domain.ParkingTimer("c1", 0L, 1L),
            ),
            showTitle = true, modifier = m, onExtend = {}, onEnd = {},
        )
    }

    private val fuelRow: @Composable (Modifier) -> Unit = { m ->
        FuelRow(
            os.meka.core.domain.FuelPriceRow("Oakfield Fuel", "139.9p", "1.2 km · AB1 2CD", cheapest = false, stale = false, lat = 0.0, lon = 0.0),
            m,
        ) {}
    }

    @Test
    fun theParkingTimerCardHasAnEdgeInLight() {
        val edge = leftEdge(ThemeChoice.LIGHT, timerCard)
        if (!close(edge, MekaLightColors.track)) fail("Light: the parking timer card's edge is $edge, not the track ink")
    }

    @Test
    fun theParkingTimerCardHasNoEdgeInDark() {
        val edge = leftEdge(ThemeChoice.DARK, timerCard)
        if (!close(edge, MekaDarkColors.surface)) fail("Dark: the parking timer card's side is $edge, not the surface")
    }

    @Test
    fun aFuelRowHasAnEdgeInLight() {
        val edge = leftEdge(ThemeChoice.LIGHT, fuelRow)
        if (!close(edge, MekaLightColors.track)) fail("Light: a fuel row's edge is $edge, not the track ink")
    }

    /** Walk-through 2026-11-22, A22 (g5a 12): Autonomy's Pause card and Notifications' choice rows had no edge in Light. */
    private val pauseRow: @Composable (Modifier) -> Unit = { m ->
        // Wrapped, so the capture's tag isn't crossed with the row's own.
        Box(m) { os.meka.android.notify.NotifyChoiceRowView(os.meka.core.domain.AutonomyChoiceRules.pauseRow(false)) {} }
    }

    private val raisedRow: @Composable (Modifier) -> Unit = { m ->
        Box(m) { os.meka.android.notify.NotifyChoiceRowView(os.meka.core.domain.NotifyChoiceRow("Often", "Every day", "Often, Every day"), raised = true) {} }
    }

    @Test
    fun theAutonomyPauseRowHasAnEdgeInLight() {
        val edge = leftEdge(ThemeChoice.LIGHT, pauseRow)
        if (!close(edge, MekaLightColors.track)) fail("Light: the Pause everything row's edge is $edge, not the track ink")
    }

    @Test
    fun theAutonomyPauseRowHasNoEdgeInDark() {
        val edge = leftEdge(ThemeChoice.DARK, pauseRow)
        if (!close(edge, MekaDarkColors.surface)) fail("Dark: the Pause everything row's side is $edge, not the surface")
    }

    @Test
    fun aRaisedChoiceRowInsideACardHasNoEdgeOfItsOwn() {
        val edge = leftEdge(ThemeChoice.LIGHT, raisedRow)
        if (!close(edge, MekaLightColors.surfaceRaised)) fail("Light: a raised choice row's side is $edge, not its raised fill")
    }
    /** Walk-through week 6, A20 (small things): Lists' promise cards sat white on Light's off-white page with no edge. */
    private val listRow: @Composable (Modifier) -> Unit = { m ->
        os.meka.android.lists.ListRow("Return the drill to Sam", "by Fri", os.meka.core.domain.DueState.LATER, false, {}, m) {}
    }

    @Test
    fun aListsCardHasAnEdgeInLight() {
        val edge = leftEdge(ThemeChoice.LIGHT, listRow)
        if (!close(edge, MekaLightColors.track)) fail("Light: a Lists card's edge is $edge, not the track ink")
    }

    @Test
    fun aListsCardHasNoEdgeInDark() {
        val edge = leftEdge(ThemeChoice.DARK, listRow)
        if (!close(edge, MekaDarkColors.surface)) fail("Dark: a Lists card's edge is $edge, not the surface")
    }

    /** Walk-through 2026-12-13, A11: Goals' and Review's "+ Add" card, and Needs you's unchosen chips, had no edge in Light. */
    private fun addRow(inCard: Boolean): @Composable (Modifier) -> Unit = { m ->
        Box(m) { os.meka.android.goals.GoalAddRowView(os.meka.core.domain.GoalAddRules.habitRow, inCard = inCard) {} }
    }

    @Test
    fun anAddCardOnThePageHasAnEdgeInLight() {
        val edge = leftEdge(ThemeChoice.LIGHT, addRow(inCard = false))
        if (!close(edge, MekaLightColors.track)) fail("Light: + New habit's edge is $edge, not the track ink")
    }

    @Test
    fun anAddRowInsideACardHasNoEdgeOfItsOwn() {
        val edge = leftEdge(ThemeChoice.LIGHT, addRow(inCard = true))
        if (!close(edge, MekaLightColors.surfaceRaised)) fail("Light: an add row inside a card is $edge at its side, not its raised fill")
    }

    @Test
    fun anAddCardHasNoEdgeInDark() {
        val edge = leftEdge(ThemeChoice.DARK, addRow(inCard = false))
        if (!close(edge, MekaDarkColors.surfaceRaised)) fail("Dark: + New habit's edge is $edge, not the raised surface")
    }

    private fun needsYouChips(): @Composable () -> Unit = {
        os.meka.android.today.NeedsYouChips(
            listOf(
                os.meka.core.domain.NeedsYouChip(os.meka.core.domain.NeedsYouFilter.ALL, "All", 5),
                os.meka.core.domain.NeedsYouChip(os.meka.core.domain.NeedsYouFilter.REPLY, "Reply 3", 3),
            ),
            chosen = os.meka.core.domain.NeedsYouFilter.ALL, onPick = {},
        )
    }

    private val replyChip = os.meka.android.today.needsYouChipTag(os.meka.core.domain.NeedsYouFilter.REPLY)

    @Test
    fun anUnchosenNeedsYouChipHasAnEdgeInLight() {
        val edge = edgeOf(ThemeChoice.LIGHT, replyChip, MekaLightColors.track, needsYouChips())
        if (!close(edge, MekaLightColors.track)) fail("Light: an unchosen Needs you chip's edge is $edge, not the track ink")
    }
}
