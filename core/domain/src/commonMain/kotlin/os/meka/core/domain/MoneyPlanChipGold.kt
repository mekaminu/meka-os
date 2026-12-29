package os.meka.core.domain

/**
 * Found and fixing, week 10, A9 (walk-through 2026-12-27, g06 2): Plan showed more than one brass thing, because the
 * forecast's chosen "6 months" / "12 months" chip and fun money's chosen "£60" chip were filled with a brass tint beside
 * Plan's one gold button (Make it a goal, [MoneyPlanLayout.lead]); on the cover the brass "12 months" even showed
 * through the Add goal sheet's scrim beside its gold Add goal.
 *
 * Now a chosen chip reads as a chosen Money tab does ([MoneyTabGold]): a quiet strong-ink tint with its label in the
 * strong ink, the others the quiet grey on no fill. Obi's orb on a plan's "Doable" line keeps his colour, as on every
 * page. Both apps draw from here.
 */
object MoneyPlanChipGold {
    /** The forecast's chosen span chip (6 · 12 months). */
    const val SPAN_CHIP_IS_GOLD = false

    /** Fun money's chosen weekly amount chip. */
    const val FUN_CHIP_IS_GOLD = false

    /** How strong the chosen chip's strong-ink tint is, over the card. */
    const val CHOSEN_TINT_ALPHA = 0.12f

    /** A chip's label ink: [PageInk.STRONG] when chosen, else [PageInk.QUIET]. */
    fun chipInk(chosen: Boolean): PageInk = if (chosen) PageInk.STRONG else PageInk.QUIET

    /** Gold the chips add beside Plan's lead, whichever are chosen: none. */
    fun goldBesideLead(spanChosen: Boolean = true, funChosen: Boolean = true): Int =
        listOf(spanChosen && SPAN_CHIP_IS_GOLD, funChosen && FUN_CHIP_IS_GOLD).count { it }
}
