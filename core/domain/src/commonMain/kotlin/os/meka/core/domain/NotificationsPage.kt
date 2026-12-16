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

    /** What a digest is; its sheet says only when it comes. */
    const val DIGEST_IS = "A digest is one quiet round-up of what's due: renewals, things to chase, decisions to review and overdue tasks."
    const val SAFETY = "Nothing here sends anything for you."

    /** What a kind of notice can be turned down to; with both digests off a Digest kind has no round-up to wait for. */
    fun kinds(digestsOn: Boolean): String =
        "Any kind of notice can be turned down on its row: Heads-up comes at the time, " +
            (if (digestsOn) "Digest waits for the round-up" else "Digest stays in the app while both digests are off") +
            ", and App only is never a notification."

    /** The title's ⓘ; [settings] null (not read yet) reads as the defaults. */
    fun info(settings: NotificationSettings?, mac: Boolean): String {
        val s = settings ?: NotificationSettings()
        return listOfNotNull(
            Governor.explainLine(s),
            NotifyRules.quietNote(s.digestsOn).takeIf { mac && s.quiet.enabled },
            DIGEST_IS, kinds(s.digestsOn), SAFETY,
        ).joinToString(" ")
    }
}
