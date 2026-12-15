package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13, g7b 5): **News** drew gold on "‹ Ask", Topics, Mark all read,
 * every new story's dot, each lane's "2 NEW" and the picture-less tiles at once. The list now keeps it for its one
 * [lead]; a story's page for "Read full story". Everything else is in the page's ink (Barça keeps its own colour).
 */
object NewsGold {
    /** The list's one gold thing. */
    enum class Lead { MARK_ALL_READ, TOPICS, FOLLOW }

    const val CLOSE_IS_GOLD = false
    /** A new story's dot and its lane's "2 NEW": the strong ink; a read one's dot is faint. */
    const val NEW_IS_GOLD = false
    /** "Marked 6 read", "Following Arsenal" and their Undo. */
    const val NOTE_IS_GOLD = false
    /** The tile standing in for a picture. */
    const val TILE_IS_GOLD = false
    /** A story's "Read full story", its page's one gold. */
    const val READ_IS_GOLD = true
    /** A story's Save for the train, ‹ Previous and Next ›. */
    const val STORY_ACTION_IS_GOLD = false

    /** Whether anything on the list is gold beside its lead. */
    fun anyGoldBesideLead(): Boolean = CLOSE_IS_GOLD || NEW_IS_GOLD || NOTE_IS_GOLD || TILE_IS_GOLD

    /**
     * What's gold on the list: with Topics unfolded ([topicsOpen]; the Fold only), "+ Follow a name or word" while
     * another can be followed; else Mark all read while something is new; else Topics when the page is empty because of
     * what's chosen there (no topics, or sources switched off); else nothing.
     */
    fun lead(place: NewsPlace, topicsOpen: Boolean): Lead? = when {
        topicsOpen -> if (place.canFollowMore) Lead.FOLLOW else null
        place.canMarkAllRead -> Lead.MARK_ALL_READ
        place.lanes.isEmpty() && (place.topics.none { it.chosen } || place.sources.any { !it.on }) -> Lead.TOPICS
        else -> null
    }
}
