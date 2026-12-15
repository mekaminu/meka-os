package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: News keeps one gold thing, the next thing worth a tap, and none when all is read. */
class NewsGoldTest {
    private fun story(read: Boolean) =
        NewsItem("a", "A title", "https://news.example/a", "BBC News", "top", "BBC News · 1 h ago", null, 1L, null, read = read, queued = false, followed = null)

    private fun place(read: Boolean?, chosen: Boolean = true, sourceOn: Boolean = true, follows: Int = 0) = NewsPlace(
        lanes = if (read == null) emptyList() else listOf(NewsLane("top", "Top stories", "BBC News", listOf(story(read)))),
        topics = listOf(NewsTopicChoice("top", "Top stories", chosen)),
        emptyLine = null,
        sources = listOf(NewsSourceChoice("bbc news", "BBC News", 1, sourceOn)),
        follows = (1..follows).map { NewsFollowChoice("f$it", "F$it", 0) },
    )

    @Test
    fun nothingElseIsGold() {
        assertFalse(NewsGold.anyGoldBesideLead())
        assertFalse(NewsGold.STORY_ACTION_IS_GOLD)
        assertTrue(NewsGold.READ_IS_GOLD)
    }

    @Test
    fun newStoriesLeadWithMarkAllReadAndReadOnesWithNothing() {
        assertEquals(NewsGold.Lead.MARK_ALL_READ, NewsGold.lead(place(read = false), topicsOpen = false))
        assertNull(NewsGold.lead(place(read = true), topicsOpen = false))
    }

    @Test
    fun anEmptyPageLeadsWithTopicsOnlyWhenTopicsCanFillIt() {
        assertEquals(NewsGold.Lead.TOPICS, NewsGold.lead(place(read = null, chosen = false), topicsOpen = false))
        assertEquals(NewsGold.Lead.TOPICS, NewsGold.lead(place(read = null, sourceOn = false), topicsOpen = false))
        assertNull(NewsGold.lead(place(read = null), topicsOpen = false))
    }

    @Test
    fun topicsUnfoldedLeadsWithFollowUntilTheMost() {
        assertEquals(NewsGold.Lead.FOLLOW, NewsGold.lead(place(read = false), topicsOpen = true))
        assertNull(NewsGold.lead(place(read = false, follows = NewsRules.MAX_FOLLOWS), topicsOpen = true))
    }
}
