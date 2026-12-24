package os.meka.core.domain

/**
 * Found and fixing, week 9, A15 (g03 8): Ask Obi's money chat wore about five gold things at once once Obi answered: every
 * answer's buttons (Make it a goal, Use this plan, Show the numbers) in gold, the mic's gold glyph, a refused line and the
 * gold Done. The chat keeps one gold thing to tap:
 *  - the **latest answer's first button** is the gold one ([actionIsGold]): it's the move Obi just offered; the answer's
 *    other buttons and every earlier answer's are the strong ink on their raised pills;
 *  - **Done** is gold only while no answer offers a button ([doneIsGold]); with one, Done is the strong ink on its raised
 *    pill, in the same place and size;
 *  - the mic at rest is the strong ink ([MIC_IS_GOLD]); while it listens it fills gold, as the one thing to tap to finish;
 *  - a refused line is the strong ink ([REFUSED_IS_GOLD]).
 * Shared by the Fold and the Mac. Non-AI, pure, unit-tested.
 */
object MoneyChatGold {
    const val MIC_IS_GOLD = false
    const val REFUSED_IS_GOLD = false

    /** The answer whose first button is the chat's gold one: the latest turn, when it offers any; else -1. */
    fun leadTurn(turns: List<MoneyChatTurn>): Int =
        turns.lastIndex.takeIf { it >= 0 && turns[it].actions.isNotEmpty() } ?: -1

    /** Whether the [action]th button of the [turn]th answer is gold: only the latest answer's first. */
    fun actionIsGold(turns: List<MoneyChatTurn>, turn: Int, action: Int): Boolean =
        action == 0 && turn == leadTurn(turns)

    /**
     * The same rule from the shape alone (the Mac keeps its own rows): [turnCount] answers so far, [lastOffers] when the
     * latest offers any button.
     */
    fun actionIsGoldAt(turn: Int, action: Int, turnCount: Int, lastOffers: Boolean): Boolean =
        lastOffers && action == 0 && turn == turnCount - 1

    /** Whether Done is gold: only while no answer offers a button to tap. */
    fun doneIsGold(turns: List<MoneyChatTurn>): Boolean = leadTurn(turns) < 0

    /** [doneIsGold] from the shape alone: gold while the latest answer offers nothing (or there is none). */
    fun doneIsGoldWhen(lastOffers: Boolean): Boolean = !lastOffers

    /** How many gold things the chat draws at rest (not listening): always one. */
    fun goldCount(turns: List<MoneyChatTurn>, refusedShown: Boolean = false): Int =
        turns.indices.sumOf { t -> turns[t].actions.indices.count { a -> actionIsGold(turns, t, a) } } +
            (if (doneIsGold(turns)) 1 else 0) + (if (MIC_IS_GOLD) 1 else 0) + (if (refusedShown && REFUSED_IS_GOLD) 1 else 0)
}
