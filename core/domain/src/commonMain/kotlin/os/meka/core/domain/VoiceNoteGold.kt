package os.meka.core.domain

/**
 * Found and fixing, week 10, A9 (walk-through 2026-12-27, g17 1): Voice notes drew up to four gold things on one screen:
 * its Close (the Fold's pane used the accent where Obi's voice and Routines use the strong ink), every note's ▶ Play and
 * "✦ Make cards", a kept note's "Kept" and its "Kept · Navilife won't delete it" line, and the Undo after a delete.
 *
 * The page keeps gold for one thing: **Make cards on the first note that offers it** (the one step on the page that moves
 * something along: the words become tasks in Needs you). Every other note's Make cards, Play, Keep/Kept, Delete, Undo,
 * Close and the kept line are in ink. A page with no note to read for cards has nothing gold. Both apps draw from here.
 */
object VoiceNoteGold {
    const val CLOSE_IS_GOLD = false
    const val PLAY_IS_GOLD = false
    /** "Kept" and the open note's "Kept · Navilife won't delete it": a state, not a step. */
    const val KEPT_IS_GOLD = false
    const val UNDO_IS_GOLD = false

    /** The id of the one note whose Make cards is gold: the first on the list that offers it, else none. */
    fun makeCardsGoldId(rows: List<VoiceNoteRow>): String? = rows.firstOrNull { it.canMakeCards }?.id

    /** Whether [row]'s Make cards is the page's gold thing among [rows]. */
    fun makeCardsIsGold(row: VoiceNoteRow, rows: List<VoiceNoteRow>): Boolean = makeCardsGoldId(rows) == row.id
}
