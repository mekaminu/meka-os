package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13: help in sentences on Recovery key, "Show the words again"
 * drawn small): **Settings → Recovery key** shows whether there's a key and the one thing to do about it. What the key
 * is for, where the paper lives and that a key works once are one paragraph behind the title's ⓘ ([info]); while the
 * words are on screen only what matters as he writes stays open ([WORDS_NOTE]).
 *
 * One gold thing at a time: Make while there's no key that works ([makeIsGold]), "I've written them down" under the
 * words, then Save once all three words are typed ([saveIsGold]). With a key made nothing is gold. A used key's line and
 * a problem are amber. Pure; nothing stored.
 */
object RecoveryKeyPageRules {
    const val TITLE = "Recovery key"
    const val CLOSE_IS_GOLD = false
    /** "I've written them down". */
    const val WRITTEN_IS_GOLD = true
    /** Not now and Show the words again: quiet pills, a whole tap each, never bare small words. */
    const val BACK_IS_GOLD = false
    /** A used key's line, words that don't match, no answer from the server: amber, never gold. */
    const val WARNING_IS_GOLD = false

    /** Over the 24 words, where it matters. */
    const val WORDS_NOTE = "Write them on paper, in order. Don't photograph them or keep them in notes."
    const val BACK_TO_WORDS = "Show the words again"
    const val NOT_NOW = "Not now"

    /**
     * The title's ⓘ. Found and fixing, week 9, A2 (walk-through 2026-12-20, g18 16): it said "it can't show them to you
     * again" while the check step offers [BACK_TO_WORDS]; the words are only gone once the key is saved, so it says when.
     */
    const val INFO = "The key is 24 words you keep on paper. If you lose both your phone and your Mac, the words connect a new one " +
        "and your data comes back. Keep the paper at home, away from both. Navilife never keeps the words, so once you've saved " +
        "the key it can't show them to you again. A key works once, and making another stops the old one."

    /** Make is gold while there's no key that works and it can be pressed; never over "Saved". */
    fun makeIsGold(view: RecoveryKeyView, saved: Boolean): Boolean = view.lit && view.canMake && !saved

    /** The line under the title is amber only for a key that was used up. */
    fun lineWarns(view: RecoveryKeyView, saved: Boolean): Boolean = view.used && !saved

    /** Save can be pressed, and is gold, once every word asked for is typed and nothing is being saved. */
    fun saveIsGold(answers: List<String>, busy: Boolean): Boolean = !busy && answers.isNotEmpty() && answers.all { it.isNotBlank() }
}
