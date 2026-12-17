package os.meka.core.domain

/**
 * Walk-through 2026-12-06 A15 (g9 6): Routines drew several gold things at once: the filled + New, gold switches, gold
 * starter Adds and gold DAILY / SUN day labels on the list; the filled Run now, a gold switch and gold "Asks you" labels
 * on a routine's page; and on a running routine a gold RUNNING NOW, a gold step line and a gold bar beside Carry on.
 * Each screen now keeps one gold, its lead: + Add (it was + New) on the list, Run now on a routine's page, and Carry on while a run
 * waits on him (+ Add then steps back to a quiet pill). Everything else reads in the strong ink.
 *
 * Week 8, A15 (walk-through 2026-12-13): New routine drew its back link, the mic, every "Asks you", the "Left out" line
 * and Save gold at once. Its one gold is now the next thing to do: the mic until there is a routine to save (and while it
 * listens), then Save routine. What was left out, and a save that didn't go through, read in the calendar's amber.
 */
object RoutinesGold {
    /** Close and "‹ Routines" at the top: the strong ink. */
    const val BACK_IS_GOLD = false

    /** A routine's switch: its track in the strong ink when on (the hairline when off). */
    const val SWITCH_IS_GOLD = false

    /** The day tile's DAILY / SUN while the routine is on: the strong ink. */
    const val DAY_IS_GOLD = false

    /** A starter's Add: its word in the strong ink on the quiet pill. */
    const val ADD_IS_GOLD = false

    /** A step's "Asks you" label: the strong ink (Obi does it is the strong ink too; Just show stays grey). */
    const val ASKS_YOU_IS_GOLD = false

    /** The running card's RUNNING NOW, its "Waiting on you" line and its bar: the strong ink. */
    const val RUN_MARKS_ARE_GOLD = false

    /** Carry on is filled gold: while a run waits, it is the screen's lead. */
    const val CARRY_ON_IS_GOLD = true

    /** Run now is filled gold: a routine's page's lead (it isn't offered while the routine is running). */
    const val RUN_NOW_IS_GOLD = true

    /** + Add is the list's lead only while no routine is running; with a run going, Carry on leads and + Add is outlined. */
    fun leadIsNew(runsGoing: Int): Boolean = runsGoing == 0

    /** New routine's "Left out: …" and why it couldn't be saved: the calendar's amber. */
    const val WARNING_IS_GOLD = false

    /** New routine: Save is the lead once the routine can be saved and the mic isn't listening; until then the mic is. */
    fun saveLeads(canSave: Boolean, listening: Boolean): Boolean = canSave && !listening

    /** Whether anything beside the lead is gold: never. */
    fun anyGoldBesideLead(): Boolean =
        BACK_IS_GOLD || SWITCH_IS_GOLD || DAY_IS_GOLD || ADD_IS_GOLD || ASKS_YOU_IS_GOLD || RUN_MARKS_ARE_GOLD ||
            WARNING_IS_GOLD
}
