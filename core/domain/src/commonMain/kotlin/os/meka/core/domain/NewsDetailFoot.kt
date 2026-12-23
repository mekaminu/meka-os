package os.meka.core.domain

/**
 * Found and fixing week 9, A10 (g13 15): a story whose feed sent the headline only (no picture, summary or link) left
 * its page as the title, one grey line and then an empty band down to ‹ Previous · Next › docked at the page's foot.
 * The story's page is now only as tall as the story: Previous · Next follow it [NAV_GAP_DP] under its last line, and
 * reach the foot only once a long story fills the page (it then scrolls above them). Fold and Mac read the same rule.
 */
object NewsDetailFoot {
    /** Previous · Next follow the story rather than docking at the page's foot. */
    const val NAV_FOLLOWS_STORY = true

    /** The gap between the story's last line and the Previous · Next row that follows it (was a band of ~400 px). */
    const val NAV_GAP_DP = 16

    /**
     * The story's height: its content's ([contentPx]) up to the room left over ([roomPx], the page less its header and
     * the Previous · Next row), so a short story leaves no band and a long one fills the room and scrolls.
     */
    fun storyHeight(contentPx: Int, roomPx: Int, follows: Boolean = NAV_FOLLOWS_STORY): Int =
        if (!follows) roomPx.coerceAtLeast(0) else contentPx.coerceIn(0, roomPx.coerceAtLeast(0))
}
