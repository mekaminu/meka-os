package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13): the **Train queue** drew seven or more gold things at once
 * (Close, "+ Add a link", every row's Done or Back, "saved to read offline", a refused link's line). The list keeps gold
 * for its one lead, "+ Add a link"; everything else is in the page's ink, a row's Done and Back in the strong one.
 *
 * The reader (an article opened from the list) keeps gold for its [readerLead]; its way back is in the strong ink.
 */
object QueueGold {
    const val ADD_ROW_IS_GOLD = true
    const val CLOSE_IS_GOLD = false
    const val ROW_ACTION_IS_GOLD = false
    const val OFFLINE_IS_GOLD = false
    const val REFUSED_IS_GOLD = false

    /** Whether anything on the list is gold beside its lead. */
    fun anyGoldBesideLead(): Boolean = CLOSE_IS_GOLD || ROW_ACTION_IS_GOLD || OFFLINE_IS_GOLD || REFUSED_IS_GOLD

    /** The words on a waiting row's button, and on the reader's. */
    const val DONE = "Done"

    /**
     * The reader's one gold button: Done while the article waits and its words are here; Open online when they have gone
     * from this phone ([missing]), or when it is already done.
     */
    fun readerLead(waiting: Boolean, missing: Boolean): String = if (waiting && !missing) DONE else ReaderRules.OPEN_ONLINE
}
