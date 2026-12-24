package os.meka.core.domain

/** One card of Settings → Talk: its [title], the [line] saying how it stands, [steps] to do now, and its button. */
data class TalkCard(
    val title: String,
    val line: String,
    /** What he has to do to make it work (the side button's setup, freeing ⌥Space); never how it works. */
    val steps: List<String>,
    /** The On / Off row for a switch, or null for a card without one. */
    val row: NotifyChoiceRow?,
    /** A button that does something (Open default apps), or null; a switch's Turn on / Turn off is its [row]. */
    val action: String?,
)

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13, g9b 12: "Talk a wall of paragraphs; gold on Talk; no ⓘ"):
 * **Settings → Talk** shows only what he can set, a card each: the side button (with its setup steps and button until
 * it's set up) and each switch with one line saying what On or Off means now. The rest moves to where it's wanted:
 * - the other ways to start and the safety line are one paragraph behind the title's ⓘ ([info]);
 * - how a switch works is the note in its own sheet ([how], [TalkChoiceRules.sheet]), read while choosing.
 *
 * The page's one gold thing is Open default apps while the side button isn't set up, else nothing. Both apps draw from
 * here; the sections themselves are still [TalkStartRules]' and the switches' own. Pure; nothing stored.
 */
object TalkPageRules {
    /** Open default apps, filled, while the side button isn't set up. */
    const val SET_UP_IS_GOLD = true
    const val CLOSE_IS_GOLD = false
    /** Undo beside "Turned off just now". */
    const val UNDO_IS_GOLD = false

    /** Sections with nothing to set: said once, short, behind the ⓘ. */
    private val BEHIND_INFO = setOf(
        TalkStartRules.HEADPHONES_LABEL, TalkStartRules.HOME_SCREEN_LABEL, TalkStartRules.BEDSIDE_LABEL,
        TalkStartRules.ON_THE_MAC_LABEL, TalkStartRules.SAFETY_LABEL,
    )

    /**
     * A few lines (week 9 A12, g17 12: it ran to 11): the ways to start that have nothing to set, and the safety line.
     * With [BIXBY_TIP] it stays within [LifePageRules.INFO_MAX_WORDS].
     */
    const val FOLD_INFO =
        "Hold your headphones' button, or open Navilife with headphones on or in the car. The Talk widget and bedside " +
            "clock listen too; a notification never does. Nothing is sent, deleted or paid without a spoken or tapped yes, " +
            "and every change has Undo."
    const val MAC_INFO =
        "Press ⌥Space, or click the mic beside Ask's field, to start talking; Talk to Navilife is in the Edit menu too. " +
            "Nothing is sent, deleted or paid without a spoken or clicked yes, and every change has Undo. Rest the pointer " +
            "on a menu to read how it works."
    /** Only once the side button is set up on a Samsung: until then the card's own steps say it. */
    const val BIXBY_TIP = "If holding the side key wakes Bixby: Settings → Advanced features → Side button → Press and hold → Digital assistant."

    /** The title's ⓘ. */
    fun info(mac: Boolean, samsungAssistant: Boolean = false): String = when {
        mac -> MAC_INFO
        samsungAssistant -> "$FOLD_INFO $BIXBY_TIP"
        else -> FOLD_INFO
    }

    /** The sections the page draws, in their order: one with nothing to set is behind the ⓘ instead. */
    fun shown(sections: List<TalkSetupSection>): List<TalkSetupSection> = sections.filter { it.label !in BEHIND_INFO }

    fun cards(sections: List<TalkSetupSection>): List<TalkCard> = shown(sections).map(::card)

    fun card(s: TalkSetupSection): TalkCard {
        val row = TalkChoiceRules.row(s)
        return TalkCard(
            title = s.label,
            line = TalkChoiceRules.plainLine(s.status),
            steps = if (row == null && s.action != null) s.steps else s.steps.filter { it == TalkAnywhereRules.TAKEN_FIX },
            row = row,
            action = s.action.takeIf { row == null },
        )
    }

    /**
     * How the switch called [label] works, said in its sheet; null for a label that isn't one of Talk's switches. Short
     * (week 9 A12, g17 12: the sheet's note ran to six lines): with where it's kept, the note stays within
     * [LifePageRules.NOTE_MAX_WORDS]. The longer steps stay in [TalkStartRules]' sections for Obi's own answers.
     */
    fun how(label: String, mac: Boolean): String? {
        val device = if (mac) "Mac" else "phone"
        return when (label) {
            TalkOnOpenRules.LABEL -> "In a noisy room it says “${if (mac) TalkProblem.TOO_NOISY.macLine else TalkProblem.TOO_NOISY.line}” instead. " +
                "A chime marks listening; 6 quiet seconds bring Today back." + if (mac) " Notifications never start listening." else ""
            HelloWakeRules.LABEL -> (if (mac) "Only while Navilife is in front." else "Only on the charging stand, never in quiet hours.") +
                " Your words stay on this $device: never sent anywhere, never kept. The orb shows ${HelloWakeRules.LISTENING_LINE}."
            BargeInRules.LABEL -> "While Navilife speaks it hears only how loud the mic is: no words, no recording, nothing kept. " +
                "Headphones work best. Your first word or two stop it, so say the rest after."
            TalkAnywhereRules.LABEL -> if (mac) TalkAnywhereRules.SPACE_LINE else null
            WelcomeBackRules.LABEL -> if (mac) WelcomeBackRules.section(on = true).steps.joinToString(" ") else null
            else -> null
        }
    }
}
