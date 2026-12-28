package os.meka.core.domain

/**
 * Found and fixing, week 8, A15 (walk-through 2026-12-13, g2a 8 and g2b 7): **Money's Trading tab** drew gold on nearly
 * every line (each gain, the P&L line, the chosen range, Kestrel's status and Review, See all, Add an address, the tax
 * years, Close) and its Alerts sheet filled four chips beside a gold Done. Now the tab has at most one gold thing, the
 * one to do next: Kestrel's "Review in Needs you ›" while a trade waits ([reviewIsGold]), else the add row before the
 * first address ([addIsGold]), else nothing. The chosen tab is the strong ink ([MoneyTabGold]), as on every Money tab.
 *
 * A gain is said by its "+" in the strong ink; the line is the strong ink, like Plan's charts. A warning (a position
 * near liquidation, Obi's line about it, an address that couldn't be read) takes Money's amber, never gold: it is a
 * warning, not the thing to tap. Both apps draw from here.
 */
object TradingGold {
    /** Money's Close (the Fold), on every tab. */
    const val CLOSE_IS_GOLD = false
    /** A gain anywhere on the tab: the range's change, a tile, a position, the trades, last month. */
    const val GAIN_IS_GOLD = false
    /** The P&L line and its picked day. Net worth's line (Accounts) is not this tab's. */
    const val LINE_IS_GOLD = false
    /** The chosen 1D · 1W · 1M chip, and the Alerts sheet's chosen chips (its Done is the sheet's one gold). */
    const val CHIP_IS_GOLD = false
    /** "1 trade waiting for your OK", over the gold Review. */
    const val STATUS_IS_GOLD = false
    /** "See all 7 ›" / "Show fewer". */
    const val MORE_IS_GOLD = false
    /** Export for tax's years, and the side hustle's. */
    const val EXPORT_IS_GOLD = false
    /** Near liquidation, Obi's risk line, an address that couldn't be read: amber. */
    const val WARNING_IS_GOLD = false
    /** A refused line under a Money sheet's field or on the tab: the strong ink. */
    const val REFUSED_IS_GOLD = false

    /** Kestrel's "Review in Needs you ›": the tab's gold while a trade waits for his OK. */
    fun reviewIsGold(kestrel: TradingKestrelView?): Boolean = kestrel?.review != null

    /** "Add your Hyperliquid address": the tab's gold before the first address, unless a trade waits. */
    fun addIsGold(t: TradingView, kestrel: TradingKestrelView?): Boolean = MoneyTradingLayout.addRow(t).first && !reviewIsGold(kestrel)

    /** Whether anything but the lead is gold: never. */
    fun anyGoldBesideLead(): Boolean = CLOSE_IS_GOLD || GAIN_IS_GOLD || LINE_IS_GOLD || CHIP_IS_GOLD || STATUS_IS_GOLD ||
        MORE_IS_GOLD || EXPORT_IS_GOLD || WARNING_IS_GOLD || REFUSED_IS_GOLD
}
