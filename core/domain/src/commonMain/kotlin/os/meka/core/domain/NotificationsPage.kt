package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13: "Notifications (three versions of the same rule)"):
 * **Settings → Notifications** shows what he can set and what comes next; the rule itself is said once. Why silence
 * between digests is normal, what a digest holds and what Heads-up, Digest and App only do were three open paragraphs;
 * they are one, behind the title's ⓘ ([info]), true to the settings as they stand. Each choice's own sheet still says
 * what it does. The Mac's choices are menus with no room for that, so its ⓘ also says what quiet hours hold back.
 *
 * The page's one gold thing is Allow notifications (the Mac: Turn on) while the system blocks Navilife, else nothing:
 * Close and Send a test are in ink. Pure; nothing stored.
 */
object NotificationsPageRules {
    const val TITLE = "Notifications"
    /** Allow notifications / Turn on, filled, while nothing can reach this device. */
    const val ALLOW_IS_GOLD = true
    const val CLOSE_IS_GOLD = false
    const val TEST_IS_GOLD = false

    /**
     * Found and fixing, week 9, A10 (g14 4): quiet hours' card stood alone between the Alerts card and DIGESTS, an
     * unlabelled 32 dp band on each side of it. Quiet hours and the two digests (all synced, all about when things come)
     * now share one section under this label, so every gap on the page sits under a label or between rows of a group.
     */
    const val TIMING_LABEL = "Digests and quiet hours"

    /**
     * The Alerts card's room under its last pill, in dp: its side padding, so the pill sits evenly in the card (week 9,
     * A10, g14 4: the card kept its lines' extra 4 dp under the pill's own 8 dp of tap, 20 dp under and 16 at the side).
     */
    const val CARD_PAD_DP = 16

    /**
     * Found and fixing, week 9, A11 (g14 3: "blocked said three ways, red sentence loose"): while nothing can reach this
     * device, a red sentence stood loose under the title, repeating the Alerts row's "Not allowed yet" and the Allow
     * button below it. Why nothing arrives is now the Alerts card's own line, between its row and Allow, in the card's
     * secondary ink: the row says what (Not allowed yet / Off), the line says why, the button is the fix.
     */
    const val OFF_IN_CARD = true
    const val OFF_IS_RED = false

    /**
     * Found and fixing, week 10, A11 (g16 6: "blocked" still said three ways in one card): while the system blocks
     * Navilife, the Fold's Alerts card was a "Not allowed yet ›" row, the line saying why and Allow notifications, the
     * row and the button both reading as the way to allow. The card is now the line and Allow alone; the Alerts row
     * (Everything · Digests only · Off, which can't matter until notifications are allowed) comes back once they are.
     * A phone set to Off keeps its row, the only way back from Off. The Mac's menu never said "Not allowed yet".
     */
    fun alertsRowShown(allowed: Boolean, deviceOff: Boolean): Boolean = allowed || deviceOff

    /** "Blocked" is said once in the card: by its line; Allow is the fix, and no row says it again. */
    const val BLOCKED_SAID_ONCE = true

    /**
     * The Alerts card's line while nothing can reach this device, else null: blocked by the system first (Allow /
     * Turn on is the fix), else this device set to Off in its own row. It says only what the row and button don't;
     * with no row over it while blocked ([alertsRowShown]) it names notifications itself.
     */
    fun offCardLine(allowed: Boolean, deviceOff: Boolean, mac: Boolean): String? = when {
        !allowed -> if (mac) "System Settings blocks notifications, so nothing reaches this Mac." else "Android's settings block notifications, so nothing reaches this phone."
        deviceOff -> if (mac) "Navilife posts nothing on this Mac." else "Navilife posts nothing on this phone."
        else -> null
    }

    /** What a digest is; its sheet says only when it comes. */
    const val DIGEST_IS = "A digest rounds up renewals, chases, decisions and overdue tasks."

    /**
     * What quiet hours hold back, said only by the Mac's ⓘ (its choices are menus with no sheet); the Fold's quiet hours
     * sheet says [NotifyRules.quietNote] in full. Short (week 9 A12): the rule's line already says what still comes.
     */
    fun quietHeld(digestsOn: Boolean): String =
        if (digestsOn) "Quiet hours hold heads-ups for the next digest." else "Quiet hours hold heads-ups until they end."

    /** What a kind of notice can be turned down to; with both digests off a Digest kind has no round-up to wait for. */
    fun kinds(digestsOn: Boolean): String =
        "On a kind's row, " +
            (if (digestsOn) "Digest waits for the round-up" else "Digest stays in the app while both digests are off") +
            " and App only never notifies."

    /**
     * The title's ⓘ; [settings] null (not read yet) reads as the defaults. A few lines (week 9 A12, g14 10: it ran to 12):
     * two short paragraphs, when things come, then what a digest is and what a kind's row can do, within
     * [LifePageRules.INFO_MAX_WORDS] for every setting on both apps.
     */
    fun info(settings: NotificationSettings?, mac: Boolean): String {
        val s = settings ?: NotificationSettings()
        return listOf(
            listOfNotNull(Governor.explainLine(s), quietHeld(s.digestsOn).takeIf { mac && s.quiet.enabled }).joinToString(" "),
            listOfNotNull(DIGEST_IS.takeIf { s.digestsOn }, kinds(s.digestsOn)).joinToString(" "),
        ).joinToString(LifePageRules.PARAGRAPH)
    }

    /**
     * The room the open help keeps under itself on the Fold, in dp, so it sits 16 dp over the quiet and digest lines
     * (week 9 A12, g14 10: the help sat flush on the next line, 8 dp, the page's own gap); it folds away with the help.
     * The Mac's stack already keeps 16.
     */
    const val HELP_EXTRA_DP = 8
}
