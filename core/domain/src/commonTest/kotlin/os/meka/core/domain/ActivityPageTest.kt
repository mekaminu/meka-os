package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ActivityPageTest {
    @Test
    fun anEmptyActivitysHelpIsOneParagraph() {
        assertEquals(ActivityPageRules.HELP, ActivityPageRules.info(null, stopped = false, calls = false, running = emptyList()))
        assertEquals(ActivityPageRules.HELP, ActivityPageRules.info(null, stopped = false, calls = false, running = listOf("")))
    }

    @Test
    fun theHelpSaysOnlyWhatIsOnThePage() {
        val full = ActivityPageRules.info(
            ActivityExportRules.keptLine(3), stopped = true, calls = true, running = listOf("Navilife's AI today · Ask 2", "Obi's Live · 1 talk"),
        ).split(LifePageRules.PARAGRAPH)
        assertEquals(7, full.size)
        assertTrue(full[1].startsWith("Blocked calls: calls from numbers on your block list"), full[1])
        assertTrue(full[2].startsWith("Recent calls: calls your call assistant took"), full[2])
        assertTrue(full[2].endsWith("what happened."), full[2])
        assertTrue(full[3].endsWith("Export saves all 3 entries."), full[3])
        assertEquals(listOf(ActivityPageRules.RUNNING, "Navilife's AI today · Ask 2", "Obi's Live · 1 talk"), full.drop(4))
        val noCalls = ActivityPageRules.info(ActivityExportRules.keptLine(1), stopped = false, calls = false, running = emptyList())
        assertFalse("Blocked calls" in noCalls || "Recent calls" in noCalls || ActivityPageRules.RUNNING in noCalls, noCalls)
    }

    @Test
    fun onlyTheShownDotIsGold() {
        fun choice(lit: Boolean) = ActivityShowChoice(ActivityFilter.ALL, "All", "2 entries", lit, "All")
        assertTrue(ActivityPageRules.showDotIsGold(choice(true)))
        assertFalse(ActivityPageRules.showDotIsGold(choice(false)))
        assertFalse(ActivityPageRules.ACTION_IS_GOLD || ActivityPageRules.CLOSE_IS_GOLD || ActivityPageRules.SHOW_NAME_IS_GOLD)
    }
}
