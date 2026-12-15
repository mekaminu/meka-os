package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Found and fixing, week 8, A15: Money's Trading has at most one gold thing, the one to do next. */
class TradingGoldTest {
    private fun view(wallets: Int, export: Boolean = false) = TradingView(
        TradingTracker.HEAD, null, null, emptyList(), null, emptyList(),
        (1..wallets).map { TradingWalletRow("w$it", "Main", "0x12…34", false) }, null, TradingTracker.HINT, TradingTracker.FOOT, "spoken",
        export = if (export) TradingExportView(TradingExportRules.HEAD, TradingExportRules.LINE, emptyList()) else null,
    )

    private fun kestrel(waiting: Boolean) = TradingKestrelView(
        "KESTREL", if (waiting) "1 trade waiting for your OK" else TradingKestrel.NOTHING, waiting, null, null,
        if (waiting) "r1" else null, if (waiting) TradingKestrel.REVIEW else null, null, "spoken",
    )

    @Test
    fun nothingButTheLeadIsGold() = assertFalse(TradingGold.anyGoldBesideLead())

    @Test
    fun reviewLeadsWhileATradeWaits() {
        assertTrue(TradingGold.reviewIsGold(kestrel(true)))
        assertFalse(TradingGold.reviewIsGold(kestrel(false)))
        assertFalse(TradingGold.reviewIsGold(null))
    }

    @Test
    fun theFirstAddressLeadsOnlyWhenNothingWaits() {
        assertTrue(TradingGold.addIsGold(view(0), null))
        assertTrue(TradingGold.addIsGold(view(0), kestrel(false)))
        assertFalse(TradingGold.addIsGold(view(0), kestrel(true)))
        assertFalse(TradingGold.addIsGold(view(1), null))
    }

    @Test
    fun theTaxExportSaysOneLineAndTheRestBehindTheInfo() {
        assertTrue(TradingExportRules.LINE.length <= 60, TradingExportRules.LINE)
        assertEquals(1, MoneyTradingLayout.info(view(1, export = true)).count { it == TradingExportRules.INFO })
        assertFalse(TradingExportRules.INFO in MoneyTradingLayout.info(view(1)))
        assertTrue("HMRC" in TradingExportRules.INFO && "tax advice" in TradingExportRules.INFO)
    }
}
