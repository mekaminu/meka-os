package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13, g9a 3: "Obi's voice mostly sentences; no ⓘ"): **Settings →
 * Obi's voice** shows what he can set and how it stands; how it works moves to where it's wanted:
 * - what the one voice is for, what ▶ Sample reads, what the phone's own voices are for, what Speed's times hold and how
 *   to get a better one are one paragraph behind the title's ⓘ ([info]);
 * - what Live is and what it sends to Google are in Live's own sheet, read while choosing ([VoiceChoiceRules.LIVE_NOTE]).
 *   The Mac's choices are a menu with no room for a note, so its card keeps the line about Google ([liveLines]).
 *
 * The page's one gold thing is the dot of the voice Obi speaks in: the phone's own list, the buttons, sliders and
 * every voice's edge are in the page's ink, and a line saying why another voice speaks is amber. Pure; nothing stored.
 */
object VoicePageRules {
    const val CLOSE_IS_GOLD = false
    /** The dot of the voice chosen in the list that sets Obi's voice. */
    const val CHOSEN_DOT_IS_GOLD = true
    /** The dot of the voice chosen for the device itself (the offline stand-in), and of a Live list's. */
    const val DEVICE_DOT_IS_GOLD = false
    const val SAMPLE_IS_GOLD = false
    const val MORE_IS_GOLD = false
    const val SLIDERS_ARE_GOLD = false
    const val CLEAR_IS_GOLD = false
    /** Why another voice speaks, or no English voice being installed: amber, never gold. */
    const val WARNING_IS_GOLD = false

    /**
     * The title's ⓘ, a few short lines (week 9 A12, g15 3: it ran to 13): one voice everywhere, what ▶ Sample reads,
     * the device's own voices, what Speed keeps and how to get a better device voice. "▶ Sample" is held together, so
     * "▶" never ends a line. At most [LifePageRules.INFO_MAX_WORDS] words.
     */
    fun info(mac: Boolean): String {
        val device = if (mac) "Mac" else "phone"
        val better = if (mac) {
            "For a better Mac voice, download a Premium English (UK) voice in System Settings → Accessibility → Spoken Content."
        } else {
            "For a better phone voice, install Speech Services by Google and download English (UK) in high quality."
        }
        return "One voice for Obi in Live, Talk, the brief, reminders and calls, on every device. " +
            "▶\u00A0Sample reads today's brief. This $device's own voices stand in when Obi's can't be reached, set on this $device only. " +
            "Speed keeps times, never what you said. $better"
    }

    /**
     * Live's card, under its On / Off: how it stands (without the "Off" its row already says) and the month so far; on
     * the [mac] also what goes to Google, which the Fold's sheet says.
     */
    fun liveLines(v: LiveSettingsView, mac: Boolean): List<String> =
        listOfNotNull(v.line.removePrefix("Off · ").replaceFirstChar { it.uppercaseChar() }, v.meterLine, if (mac) v.sharing else null)
}
