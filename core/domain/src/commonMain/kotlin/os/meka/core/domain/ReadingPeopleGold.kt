package os.meka.core.domain

/**
 * Found and fixing, week 10, A9 (walk-through 2026-12-27, g22 2): after an add on Reading or People two gold things
 * showed, the filled gold **+ Add** in the header and a gold **Undo** on the line under it saying what was added.
 *
 * Now the Undo beside that line (and beside a book's Start / Finished / Put down, and People's Kept) is the strong ink
 * on the raised fill, as Kids', Meals' and Trip lists' are ([KidsGold.UNDO_IS_GOLD]), so + Add stays the page's one
 * gold thing. A refused line keeps its own colour. Both apps draw from here.
 */
object ReadingPeopleGold {
    const val ADD_IS_GOLD = true
    /** The Undo beside the line saying what was just added, started, finished or kept. */
    const val UNDO_IS_GOLD = false

    /** Gold things on the page while an add's line shows with its Undo: + Add alone. */
    fun goldAfterAdd(undoShown: Boolean): Int = listOf(ADD_IS_GOLD, undoShown && UNDO_IS_GOLD).count { it }
}
