package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SettingsGoldTest {
    @Test fun onlyTheMotionFixIsGold() {
        assertFalse(SettingsGold.TOPICS_IS_GOLD)
        assertFalse(SettingsGold.PLAY_OPENING_IS_GOLD)
        assertTrue(SettingsGold.FIX_IS_GOLD)
        assertEquals(0, SettingsGold.goldCount(fixShown = false))
        assertEquals(1, SettingsGold.goldCount(fixShown = true))
    }
}
