package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13, g8a 3): **Obi on calls** drew the way back, the month's bar
 * and up to eight switches in gold. The page now keeps gold for **Live conversation's switch while it is on**, the one
 * that says whether Obi talks to callers at all; with it off nothing on the page is gold. The other switches, the bar
 * (red at the cap, as before) and ‹ Work mode are in the page's ink, and the help is behind the title's ⓘ
 * ([CallsSettingsRules.HELP]). Both apps draw from here.
 */
object ObiCallsGold {
    const val BACK_IS_GOLD = false
    /** THIS MONTH's bar: the strong ink, the critical red at the cap. */
    const val BAR_IS_GOLD = false
    /** What callers may know's switches, when on. */
    const val KNOWS_IS_GOLD = false

    /** A WHEN SOMEONE CALLS YOU switch: gold only for Live conversation while it's on. */
    fun switchIsGold(kind: CallsSwitch, on: Boolean): Boolean = on && kind == CallsSwitch.LIVE

    /** Whether anything on the page is gold beside Live conversation's switch. */
    fun anyGoldBesideLead(): Boolean = BACK_IS_GOLD || BAR_IS_GOLD || KNOWS_IS_GOLD ||
        CallsSwitch.entries.any { it != CallsSwitch.LIVE && switchIsGold(it, true) }
}
