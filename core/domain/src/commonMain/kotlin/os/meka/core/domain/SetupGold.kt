package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13, g10 4): **Setup** drew gold on Close, the summary, every step's
 * dot still to do and every step's button, twenty or more at once on a fresh phone. It now keeps gold for one button, the
 * first step this device can do ([lead]), so the page says what to do next; the rest is in the page's ink. A step to do
 * has a strong dot, a done one a green dot and one that waits a faint dot. Both apps draw from here.
 */
object SetupGold {
    const val CLOSE_IS_GOLD = false
    /** "10 steps left · 5 done · 3 come later". */
    const val SUMMARY_IS_GOLD = false
    /** The dot of a step still to do. */
    const val DOT_IS_GOLD = false

    /** Whether anything but the lead is gold: never. */
    fun anyGoldBesideLead(): Boolean = CLOSE_IS_GOLD || SUMMARY_IS_GOLD || DOT_IS_GOLD

    /** The phone's own settings, which the Mac can't open. */
    private val PHONE_ONLY = setOf(SetupFix.NOTIFICATION_ACCESS, SetupFix.CALL_ROLE, SetupFix.BATTERY, SetupFix.SCREEN_SAVER)

    /**
     * The key of the step whose button is gold: the first one still to do, down the page, with a button on this device
     * ([mac]: the phone's own settings have none there); null when nothing is left that a button can do. A step that
     * couldn't be checked keeps its button in ink: it may well be done.
     */
    fun lead(view: SetupView, mac: Boolean): String? =
        view.steps.firstOrNull { it.toDo && SetupRules.hasButton(it) && !(mac && it.fix in PHONE_ONLY) }?.key
}
