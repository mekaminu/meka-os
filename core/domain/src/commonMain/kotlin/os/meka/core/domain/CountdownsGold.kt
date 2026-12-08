package os.meka.core.domain

/**
 * Walk-through 2026-12-06 A15 (g12b 3): Countdowns drew + Add beside a gold NEXT UP, a gold ring, a gold-edged and
 * gold-tinted hero card, a gold spending-plan line, gold card icons and a gold Show hidden. The page keeps gold to its
 * lead, + Add (with Close and the ⓘ, as on every Life page); the rest reads in the page's ink. The full-screen view
 * keeps gold to Done: its name over the number is grey and Show on Today is in the strong ink.
 */
object CountdownsGold {
    /** The hero's NEXT UP (· ON TODAY) label: the quiet grey of every section label. */
    const val NEXT_UP_IS_GOLD = false

    /** The hero's ring: its arc in the strong ink over the hairline track. */
    const val RING_IS_GOLD = false

    /** The hero card: the raised surface with the light card edge, no gold tint or border. */
    const val HERO_EDGE_IS_GOLD = false

    /** The hero's spending-plan line ("Christmas gifts plan · £185 to go"): the strong ink. */
    const val PLAN_IS_GOLD = false

    /** A small card's icon: the secondary ink. */
    const val ICON_IS_GOLD = false

    /** "Show hidden · N": the strong ink. */
    const val SHOW_HIDDEN_IS_GOLD = false

    /** The full-screen view's name over the number: the secondary ink. */
    const val BIG_NAME_IS_GOLD = false

    /** The full-screen view's Show on Today / Take off Today: the strong ink on its pill. */
    const val SHOW_ON_TODAY_IS_GOLD = false

    /** Done is the full-screen view's lead, filled gold. */
    const val DONE_IS_GOLD = true

    /** Whether anything beside the lead (+ Add on the page, Done on the full screen) is gold: never. */
    fun anyGoldBesideLead(): Boolean =
        NEXT_UP_IS_GOLD || RING_IS_GOLD || HERO_EDGE_IS_GOLD || PLAN_IS_GOLD || ICON_IS_GOLD || SHOW_HIDDEN_IS_GOLD ||
            BIG_NAME_IS_GOLD || SHOW_ON_TODAY_IS_GOLD
}
