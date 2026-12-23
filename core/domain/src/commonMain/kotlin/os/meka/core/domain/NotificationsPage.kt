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
     * The Alerts card's line while nothing can reach this device, else null: blocked by the system first (Allow /
     * Turn on is the fix), else this device set to Off in its own row. It says only what the row and button don't.
     */
    fun offCardLine(allowed: Boolean, deviceOff: Boolean, mac: Boolean): String? = when {
        !allowed -> if (mac) "System Settings blocks them, so nothing reaches this Mac." else "Android's settings block them, so nothing reaches this phone."
        deviceOff -> if (mac) "Navilife posts nothing on this Mac." else "Navilife posts nothing on this phone."
        else -> null
    }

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
