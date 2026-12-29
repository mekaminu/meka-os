package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13, g8a 3): **Obi on calls** drew the way back, the month's bar
 * and up to eight switches in gold. The page now keeps gold for **Live conversation's switch while it is on**, the one
 * that says whether Obi talks to callers at all; with it off nothing on the page is gold. The other switches, the bar
 * (red at the cap, as before) and ‹ Work mode are in the page's ink, and the help is behind the title's ⓘ
 * ([CallsSettingsRules.HELP]). Both apps draw from here.
 *
 * Found and fixing, week 10, A9 (walk-through 2026-12-27, g15 7): with Live conversation gold and the other switches
 * in the strong ink, one state ("on") had two looks. Every switch that is on is now the strong ink, Live conversation's
 * too, so the page reads as a page of settings with nothing gold; a switch still says on or off by its track and knob.
 */
object ObiCallsGold {
    const val BACK_IS_GOLD = false
    /** THIS MONTH's bar: the strong ink, the critical red at the cap. */
    const val BAR_IS_GOLD = false
    /** What callers may know's switches, when on. */
    const val KNOWS_IS_GOLD = false

    /** Live conversation's switch, when on: the strong ink like every other switch (week 10 A9). */
    const val LIVE_IS_GOLD = false

    /** A WHEN SOMEONE CALLS YOU switch: never gold; on is the strong ink for every switch, Live conversation's too. */
    fun switchIsGold(kind: CallsSwitch, on: Boolean): Boolean = on && kind == CallsSwitch.LIVE && LIVE_IS_GOLD

    /** How many gold things the page draws: none, whether Live conversation is on or off. */
    fun goldCount(liveOn: Boolean): Int =
        (if (switchIsGold(CallsSwitch.LIVE, liveOn)) 1 else 0) + (if (anyGoldBesideLead()) 1 else 0)

    /** Whether anything on the page is gold beside Live conversation's switch. */
    fun anyGoldBesideLead(): Boolean = BACK_IS_GOLD || BAR_IS_GOLD || KNOWS_IS_GOLD ||
        CallsSwitch.entries.any { it != CallsSwitch.LIVE && switchIsGold(it, true) }
}
