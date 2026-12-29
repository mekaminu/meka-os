package os.meka.core.domain

/**
 * Found and fixing, week 10, A9 (walk-through 2026-12-27, g20 5): Settings' opened Appearance drew two gold things
 * with nothing to fix, the News ticker row's **Topics ›** in gold words and About this phone's filled gold
 * **Play the opening** pill under the Motion check.
 *
 * Now Topics › is the strong ink, like a row's other links, and Play the opening is the strong ink on the raised fill,
 * as an Undo is ([ReadingPeopleGold.UNDO_IS_GOLD]). Gold is kept for the one thing that fixes something: the Motion
 * check's "animations are off · tap to turn them on" (on the Motion row and as the check's result), shown only when
 * animations are off. With nothing to fix nothing on Appearance is gold. Both apps draw from here.
 */
object SettingsGold {
    /** The News ticker row's Topics ›, opening News' topics. */
    const val TOPICS_IS_GOLD = false
    /** About this phone's Play the opening pill. */
    const val PLAY_OPENING_IS_GOLD = false
    /** The Motion check's fix (animations off · tap to turn them on): the one gold thing, only while it shows. */
    const val FIX_IS_GOLD = true

    /** How many gold things Appearance draws: the fix alone while animations are off, otherwise none. */
    fun goldCount(fixShown: Boolean): Int =
        listOf(TOPICS_IS_GOLD, PLAY_OPENING_IS_GOLD, fixShown && FIX_IS_GOLD).count { it }
}
