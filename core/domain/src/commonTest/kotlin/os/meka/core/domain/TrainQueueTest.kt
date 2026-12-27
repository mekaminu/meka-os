package os.meka.core.domain

import os.meka.core.testing.Device
import os.meka.core.testing.SyncWorld
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Train-time queue, slice 1: links and podcasts shared to MEKA, kept once, offered on an office day's commute. */
class TrainQueueTest {
    private val world = SyncWorld()
    private var n = 0
    private val fold = world.device("android")
    private val mac = world.device("mac")
    private fun queue(dev: Device) = TrainQueue(dev.replica, { "q${n++}" }, { world.clock.nowMs })
    private val qFold = queue(fold)
    private val qMac = queue(mac)

    private fun sync() { fold.sync(); mac.sync(); fold.sync() }

    @Test
    fun aSharedLinkIsFoundAndTidied() {
        assertEquals("https://www.bbc.co.uk/news/uk-123", QueueRules.link("Read this: https://www.bbc.co.uk/news/uk-123."))
        assertEquals("https://en.wikipedia.org/wiki/Rail_(magazine)", QueueRules.link("(see https://en.wikipedia.org/wiki/Rail_(magazine))"))
        assertEquals("http://example.com/a?b=1", QueueRules.link("http://example.com/a?b=1"))
        assertNull(QueueRules.link("no link here"))
        assertNull(QueueRules.link("ftp://files.example.com/x"))
        assertNull(QueueRules.link("https://localhost/x"))
        assertEquals("bbc.co.uk", QueueRules.host("https://www.bbc.co.uk/news/uk-123"))
        assertEquals("theguardian.com", QueueRules.host("https://m.theguardian.com/x"))
        // The same link however it was shared: tracking, fragment and a trailing "/" don't count.
        assertEquals(
            QueueRules.key("https://www.bbc.co.uk/news/uk-123"),
            QueueRules.key("HTTPS://BBC.co.uk/news/uk-123/?utm_source=share&utm_medium=ios#top"),
        )
        assertFalse(QueueRules.key("https://a.com/x?id=1") == QueueRules.key("https://a.com/x?id=2"))
    }

    @Test
    fun podcastsAreToldFromArticlesAndTheTitleComesFromTheShare() {
        assertEquals(QueueKind.PODCAST, QueueRules.kind("https://podcasts.apple.com/gb/podcast/x/id1?i=2", "x"))
        assertEquals(QueueKind.PODCAST, QueueRules.kind("https://open.spotify.com/episode/abc?si=1", "x"))
        assertEquals(QueueKind.PODCAST, QueueRules.kind("https://www.bbc.co.uk/sounds/play/p0abc", "x"))
        assertEquals(QueueKind.PODCAST, QueueRules.kind("https://example.com/ep", "The Rest Is Football podcast"))
        assertEquals(QueueKind.ARTICLE, QueueRules.kind("https://open.spotify.com/track/abc", "A song"))
        assertEquals(QueueKind.ARTICLE, QueueRules.kind("https://www.bbc.co.uk/news/uk-123", "Rail fares rise"))

        val url = "https://www.bbc.co.uk/news/uk-123"
        assertEquals("Rail fares to rise", QueueRules.title("$url", "Rail fares to rise", url))
        assertEquals("Rail fares to rise", QueueRules.title("Rail fares to rise - $url", null, url))
        assertEquals("bbc.co.uk", QueueRules.title(url, null, url))
        val long = QueueRules.title("word ".repeat(60) + url, null, url)
        assertTrue(long.length <= QueueRules.MAX_TITLE + 1 && long.endsWith("…"))
    }

    @Test
    fun whatASaveSaysIsTheAddCardsOwnLine() {
        // Walk-through 2026-12-20 A11 (g11 7): "Saved for the train: …" sits inside the add card, a small step under the row.
        assertTrue(QueueRules.SAID_IN_ADD_CARD)
        assertEquals(4, QueueRules.SAID_GAP_DP)
    }

    @Test
    fun aLinkIsKeptOnceAndDoneOrRemovedOnBothApps() {
        assertEquals(QueueAdded(QueueRules.NO_LINK, true), qFold.add("just words", null))
        val a = qFold.add("Rail fares to rise https://www.bbc.co.uk/news/uk-123", null)
        assertEquals("Saved for the train: Rail fares to rise", a.line)
        assertFalse(a.refused)
        world.clock.advance(1_000)
        qFold.add("https://podcasts.apple.com/gb/podcast/x/id1?i=2", "The Rest Is Football")
        assertEquals(QueueRules.ALREADY, qFold.add("https://bbc.co.uk/news/uk-123?utm_source=x", null).line)

        sync()
        val v = qMac.view()
        assertEquals("1 article · 1 podcast for the train", v.summary)
        assertEquals(listOf("The Rest Is Football", "Rail fares to rise"), v.waiting.map { it.title }) // newest first
        assertEquals("podcasts.apple.com · Podcast · opens in your podcast app", v.waiting[0].meta)
        assertEquals("Article from bbc.co.uk: Rail fares to rise", v.waiting[1].spoken)

        val rail = v.waiting[1].id
        assertTrue(qMac.setDone(rail, true))
        assertFalse(qMac.setDone(rail, true))
        sync()
        assertEquals("1 podcast for the train", qFold.view().summary)
        assertEquals(listOf("Rail fares to rise"), qFold.view().done.map { it.title })
        // Shared again once read: back in the queue, not a second copy.
        assertEquals("Back in your train queue: Rail fares to rise", qFold.add("https://www.bbc.co.uk/news/uk-123", null).line)
        assertEquals(2, qFold.view().waiting.size)

        assertTrue(qFold.remove(rail))
        assertFalse(qFold.remove(rail))
        sync()
        assertEquals(listOf("The Rest Is Football"), qMac.view().waiting.map { it.title })
        // A link done long ago drops out of "done" altogether.
        qMac.setDone(qMac.view().waiting.single().id, true)
        world.clock.advance((QueueRules.DONE_KEPT_DAYS + 1) * 86_400_000L)
        assertTrue(qMac.view().done.isEmpty())
        assertEquals(QueueRules.EMPTY_SUMMARY, qMac.view().summary)
    }

    @Test
    fun todayOffersTheQueueOnAnOfficeDaysCommuteOnly() {
        // Friday 9 October 2026, British Summer Time (UTC+1).
        val cal = LocalCalendar.fixedOffset(3_600_000L)
        val fri = CivilDate.toEpochDay(2026, 10, 9)
        fun at(h: Int, m: Int = 0) = cal.toEpochMs(fri, h * 60 + m)
        val office = PlacesRules.officeWindow(WorkHours(WorkSchedule.DEFAULT), fri, cal)
        val items = listOf(
            QueueItem("a", "https://bbc.co.uk/1", "One", QueueKind.ARTICLE, "bbc.co.uk", 1, 0),
            QueueItem("b", "https://bbc.co.uk/2", "Two", QueueKind.ARTICLE, "bbc.co.uk", 2, 0),
            QueueItem("c", "https://overcast.fm/+x", "Three", QueueKind.PODCAST, "overcast.fm", 3, 0),
            QueueItem("d", "https://bbc.co.uk/4", "Four", QueueKind.ARTICLE, "bbc.co.uk", 4, 5),
        )
        val morning = QueueRules.trainLine(items, office, at(7, 10), cal)!!
        assertEquals("For the train · 2 articles · 1 podcast", morning.text)
        assertEquals("For the train: 2 articles and 1 podcast saved", morning.spoken)
        assertNull(QueueRules.trainLine(items, office, at(5, 59), cal))
        assertNull(QueueRules.trainLine(items, office, at(12), cal))
        assertNull(QueueRules.trainLine(items, null, at(7, 10), cal)) // not an office day
        assertNull(QueueRules.trainLine(items.filter { it.id == "d" }, office, at(7, 10), cal)) // nothing waiting
        assertTrue(QueueRules.trainLine(items, office, office!!.endMs - 10 * 60_000L, cal) != null) // the way home
    }

    @Test
    fun askHearsTheQueueAndQueueDoneIsACardForOneWaitingLinkOnly() {
        val cal = LocalCalendar.fixedOffset(3_600_000L)
        val fri = CivilDate.toEpochDay(2026, 10, 9)
        fun at(day: Long, h: Int) = cal.toEpochMs(day, h * 60)
        val now = at(fri, 8)
        assertTrue(QueueAskRules.askLines(emptyList(), now, cal).isEmpty())
        val items = listOf(
            QueueItem("a", "https://bbc.co.uk/1", "Why trains run late", QueueKind.ARTICLE, "bbc.co.uk", at(fri, 7), 0),
            QueueItem("c", "https://overcast.fm/+x", "The Rest Is Football", QueueKind.PODCAST, "overcast.fm", at(fri - 1, 20), 0),
            QueueItem("g", "https://theguardian.com/2", "Rail  fares to rise", QueueKind.ARTICLE, "theguardian.com", at(fri - 3, 9), 0),
            QueueItem("d", "https://ft.com/4", "Done one", QueueKind.ARTICLE, "ft.com", at(fri - 5, 9), at(fri - 1, 18)),
            QueueItem("old", "https://ft.com/5", "Long done", QueueKind.ARTICLE, "ft.com", at(fri - 60, 9), at(fri - 40, 9)),
        )
        assertEquals(
            listOf(
                "Train queue · 2 articles · 1 podcast waiting",
                "Waiting · Article · bbc.co.uk · Why trains run late · saved Fri 9 Oct",
                "Waiting · Podcast · overcast.fm · The Rest Is Football · saved Thu 8 Oct",
                "Waiting · Article · theguardian.com · Rail fares to rise · saved Tue 6 Oct",
                "Done · Article · ft.com · Done one · done Thu 8 Oct",
            ),
            QueueAskRules.askLines(items, now, cal),
        )
        // Only long-done links: nothing to say.
        assertTrue(QueueAskRules.askLines(items.filter { it.id == "old" }, now, cal).isEmpty())
        assertEquals("Train queue · nothing waiting", QueueAskRules.askLines(items.filter { it.done }, now, cal).first())
        // The titles came from other people's pages: the question is untrusted.
        val ctx = AskRules.context(Today(emptyList(), null, emptyList(), emptyList()), now, cal, queue = QueueAskRules.askLines(items, now, cal))
        assertTrue(ctx.untrusted)
        assertEquals(5, ctx.items.count { it.kind == AskItemKind.QUEUE })

        // By its title, by words in it, or "the BBC one" by its site; never a done one, never two at once.
        assertEquals("a", QueueAskRules.find(items, "Why trains run late")?.id)
        assertEquals("c", QueueAskRules.find(items, "rest is football")?.id)
        assertEquals("a", QueueAskRules.find(items, "the BBC one")?.id)
        assertEquals("g", QueueAskRules.find(items, "the Guardian article")?.id)
        assertEquals("g", QueueAskRules.find(items, "theguardian.com")?.id)
        assertNull(QueueAskRules.find(items, "Done one"))
        assertEquals("g", QueueAskRules.find(items, "rail")?.id)
        assertNull(QueueAskRules.find(items, "es")) // two titles hold it ("The Rest", "Rail fares")
        assertNull(QueueAskRules.find(items, "article"))
        assertNull(QueueAskRules.find(items, " "))

        fun card(title: String?) = AskRules.card(AskRawAction("queue_done", title = title), ctx, emptyMap(), now, cal, queue = items)
        val c = card("Why trains run late")!!
        assertEquals(AskProposal.QueueDone("a", "Why trains run late"), c.proposal)
        assertEquals("Done · “Why trains run late” · off the train queue", c.line)
        assertEquals("Done", c.button)
        assertEquals("Marked “Why trains run late” done · off the train queue", AskRules.doneLine(c.proposal, fri))
        assertEquals("mark Why trains run late done in the train queue", TalkRules.phrase(c.proposal, fri, past = false))
        assertNull(card("Done one"))
        assertNull(card(null))
    }

    @Test
    fun hintIsShortAndTheFullHowToIsSpoken() {
        assertTrue(QueueRules.HINT.length <= 28)
        assertTrue(QueueRules.HINT_SPOKEN.contains(QueueRules.ACTION))
    }

    @Test
    fun addingALinkIsARowOpeningASheetWhoseSaveWaitsForALink() {
        // Walk-through week 5, A17: no open box on the page; one "+ Add a link" row opens the sheet.
        assertEquals("+ Add a link", QueueRules.addRow.label)
        assertTrue(QueueRules.addRow.line.contains("for the train"))
        assertEquals("Add a link", QueueRules.addSheet.title)
        assertEquals("Save", QueueRules.addSheet.addLabel)
        assertTrue(QueueRules.addSheet.note.contains(QueueRules.ACTION))
        assertEquals(QueueRules.HINT_SPOKEN, QueueRules.addSheet.spokenHint)
        // Save stays dark until there is a web link in the words, so a tap never ends in "That has no link in it".
        assertFalse(QueueRules.canAdd(""))
        assertFalse(QueueRules.canAdd("just words"))
        assertFalse(QueueRules.canAdd("www.bbc.co.uk"))
        assertTrue(QueueRules.canAdd("https://www.bbc.co.uk/news/why-trains-run-late"))
        assertTrue(QueueRules.canAdd("Worth a read: https://bbc.co.uk/x."))
    }

    @Test
    fun actionsGoUnderTheWordsOnTheCoverScreen() {
        // The cover screen's row is ~312 dp inside its padding; unfolded it has room beside the words.
        assertTrue(QueueRules.actionsUnder(312f))
        assertTrue(QueueRules.actionsUnder(419f))
        assertFalse(QueueRules.actionsUnder(420f))
        assertFalse(QueueRules.actionsUnder(760f))
    }

    @Test
    fun aTitleReadsToItsEndWhenTheActionsSitUnderIt() {
        // Week 10, A2 (g13 3): the cover's headline was cut at two lines with the row's whole width free.
        assertEquals(4, QueueRules.titleLines(actionsUnder = true))
        assertEquals(2, QueueRules.titleLines(actionsUnder = false))
    }

    @Test
    fun theHelpSaysWhatTheThirtyAreBehindTheInfo() {
        // Walk-through 2026-12-06 A15: "(up to 30)" read as 30 words; the ⓘ now says 30 articles.
        assertEquals("Train queue", QueueRules.TITLE)
        assertTrue(QueueRules.INFO.contains("up to ${ReaderRules.MAX_SAVED} waiting articles"))
        assertFalse(QueueRules.INFO.contains("("))
        assertTrue(ScreenSenseRules.problems(listOf(QueueRules.INFO)).isEmpty())
    }

    @Test
    fun anEmptyQueueSaysHowToSaveOnceByItsRow() {
        // Walk-through 2026-12-20 A9 (g11 2): the summary said the add row's how-to again, under the title whose ⓘ says it.
        val done = QueueItem("d", "https://example.com/a", "A", QueueKind.ARTICLE, "example.com", 0L, doneAtMs = 1_000L)
        val caughtUp = QueueRules.view(listOf(done), 2_000L).summary
        assertEquals(QueueRules.CAUGHT_UP_SUMMARY, caughtUp)
        for (line in listOf(QueueRules.EMPTY_SUMMARY, caughtUp)) {
            assertFalse("Share" in line || "link" in line || QueueRules.ACTION in line, line)
        }
        assertEquals(QueueRules.EMPTY_SUMMARY, QueueRules.view(emptyList(), 2_000L).summary)
        // The share way in is still said once on the page, behind the ⓘ.
        assertTrue("Share a link from any app and choose ${QueueRules.ACTION}" in QueueRules.INFO)
    }
}
