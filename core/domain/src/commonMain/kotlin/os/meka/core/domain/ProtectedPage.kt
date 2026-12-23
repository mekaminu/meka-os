package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13: help in sentences on Protected time): **Settings → Protected
 * time** shows what's protected, how today stands and what he can set. What protected time leaves alone and which mail
 * waits were two open paragraphs; they are one, behind the title's ⓘ ([info]), true to the settings as they stand.
 *
 * Today's line and its button are one card, and the held mail's line sits in Work mail's. The page's one gold thing is
 * "Protect tonight again" ("… today …") while he has opened it ([actionIsGold]), else nothing: Close, "Open tonight,
 * just this once" and the held mail's line are in ink. Pure; nothing stored.
 *
 * Found and fixing, week 9, A10 (g18 5: 20 px over today's card, 55 px under it): one rhythm. The summary, today's
 * card and the choice rows are three groups [GROUP_GAP_DP] apart, whether or not today's card shows; the choice rows
 * (Evenings from, Weekends, Work mail) are one group, [ROW_GAP_DP] apart.
 */
object ProtectedPageRules {
    const val TITLE = "Protected time"
    const val CLOSE_IS_GOLD = false

    /** The gap between the page's groups: the summary, today's card, the choice rows (week 9, A10). */
    const val GROUP_GAP_DP = 16

    /** The gap between the choice rows inside their group (week 9, A10). */
    const val ROW_GAP_DP = 8

    /** Off: the work mail row only comes once something is protected, so the ⓘ says it exists. */
    const val MAIL_LATER = "Once an evening or weekend is protected, work mail can wait till morning too."

    /** The title's ⓘ: the rule, then what work mail does (nothing once he has it showing as it comes). */
    fun info(v: ProtectedView): String = listOfNotNull(
        ProtectedRules.NOTE,
        when {
            !v.on -> MAIL_LATER
            v.holdMail -> ProtectedMailRules.NOTE
            else -> null
        },
    ).joinToString(" ")

    /** Today's card's button: "Open tonight, just this once", or once opened "Protect tonight again"; null with neither. */
    fun action(v: ProtectedView): String? = if (v.openToday) v.undoAction else v.openAction

    /** Gold only to put back what he opened. */
    fun actionIsGold(v: ProtectedView): Boolean = v.openToday && v.undoAction != null
}
