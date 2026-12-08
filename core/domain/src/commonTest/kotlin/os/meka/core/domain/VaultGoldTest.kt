package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Walk-through 2026-12-06 A15: the Vault keeps gold to "+ Add a document"; Your data's Export everything stays gold. */
class VaultGoldTest {
    @Test
    fun onlyTheAddRowIsGoldOnTheVault() {
        assertTrue(VaultGold.ADD_ROW_IS_GOLD)
        assertFalse(VaultGold.anyGoldBesideLead())
        assertFalse(VaultGold.exportIsGold(onVault = true))
        assertTrue(VaultGold.exportIsGold(onVault = false))
    }
}
