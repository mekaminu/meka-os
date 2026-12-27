package os.meka.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Walk-through week 5, A17: Appearance's theme, motion, done tasks and news ticker are rows opening sheets, not chips. */
class AppearanceChoicesTest {
    private fun NotifyChoiceSheet.lit() = choices.filter { it.lit }.map { it.label }

    @Test
    fun theThemeRowSaysWhatsChosenAndUnknownIsDark() {
        assertEquals(NotifyChoiceRow("Theme", "Dark", "Theme, Dark. Opens the choices"), AppearanceChoiceRules.themeRow("dark"))
        assertEquals("Auto", AppearanceChoiceRules.themeRow("system").value)
        assertEquals("Auto", AppearanceChoiceRules.themeRow("SYSTEM").value)
        assertEquals("Dark", AppearanceChoiceRules.themeRow(null).value)
        assertEquals("Dark", AppearanceChoiceRules.themeRow("purple").value)
    }

    @Test
    fun theThemeSheetLightsTheOneInUseAndReadsBack() {
        val sheet = AppearanceChoiceRules.themeSheet("light")
        assertEquals(listOf("Dark", "Light", "Auto"), sheet.choices.map { it.label })
        assertEquals(listOf("Light"), sheet.lit())
        assertTrue(sheet.choices.all { it.line.isNotBlank() })
        assertTrue(sheet.choices.single { it.lit }.spoken.endsWith(", chosen"))
        assertEquals("system", AppearanceChoiceRules.themeNamed("light", "system"))
        assertNull(AppearanceChoiceRules.themeNamed("light", "light"))
        assertNull(AppearanceChoiceRules.themeNamed(null, "dark"))
        assertNull(AppearanceChoiceRules.themeNamed("dark", "sepia"))
    }

    @Test
    fun motionWithNothingChosenReadsExpressiveAndPickingItStoresIt() {
        assertEquals("Expressive", AppearanceChoiceRules.motionRow(null).value)
        assertEquals(listOf("Expressive"), AppearanceChoiceRules.motionSheet(null).lit())
        assertEquals(listOf("Expressive", "Subtle", "Off"), AppearanceChoiceRules.motionSheet(null).choices.map { it.label })
        assertEquals(listOf("Off"), AppearanceChoiceRules.motionSheet(MotionChoice.OFF).lit())
        assertEquals(MotionChoice.EXPRESSIVE, AppearanceChoiceRules.motionNamed(null, "expressive"))
        assertEquals(MotionChoice.SUBTLE, AppearanceChoiceRules.motionNamed(MotionChoice.OFF, "subtle"))
        assertNull(AppearanceChoiceRules.motionNamed(MotionChoice.SUBTLE, "subtle"))
        assertNull(AppearanceChoiceRules.motionNamed(null, "wobbly"))
    }

    @Test
    fun doneTasksAndTheTickerReadBackTheirChoices() {
        assertEquals(NotifyChoiceRow("Done tasks on Today", "Folded", "Done tasks on Today, Folded. Opens the choices"),
            AppearanceChoiceRules.doneRow(DoneShow.FOLDED))
        val done = AppearanceChoiceRules.doneSheet(DoneShow.HIDDEN)
        assertEquals(listOf("Folded", "Hidden", "Shown"), done.choices.map { it.label })
        assertEquals(listOf("Hidden"), done.lit())
        done.choices.filter { !it.lit }.forEach { assertTrue(AppearanceChoiceRules.doneNamed(DoneShow.HIDDEN, it.name) != null, it.name) }
        assertNull(AppearanceChoiceRules.doneNamed(DoneShow.HIDDEN, "H"))

        assertEquals("Always moving", AppearanceChoiceRules.tickerRow(TickerMode.MOVING).value)
        val ticker = AppearanceChoiceRules.tickerSheet(TickerMode.CALM)
        assertEquals(listOf("Calm", "Always moving", "Off"), ticker.choices.map { it.label })
        assertEquals(listOf("Calm"), ticker.lit())
        assertEquals(TickerMode.OFF, AppearanceChoiceRules.tickerNamed(TickerMode.CALM, "off"))
        assertNull(AppearanceChoiceRules.tickerNamed(TickerMode.CALM, "calm"))
    }

    @Test
    fun theDeviceDetailsFoldUnderOneRowAndOnlyAFixStaysOnTheCard() {
        assertEquals("About this phone", AppearanceChoiceRules.aboutHead(mac = false))
        assertEquals("About this Mac", AppearanceChoiceRules.aboutHead(mac = true))
        assertEquals("About this phone, Version · motion check · how it's held, collapsed",
            AppearanceChoiceRules.aboutSpoken(mac = false, open = false))
        assertTrue(AppearanceChoiceRules.aboutSpoken(mac = true, open = true).endsWith("expanded"))
        // No numbers or build words on the row itself.
        listOf(false, true).forEach { mac ->
            val line = AppearanceChoiceRules.aboutLine(mac)
            assertTrue(line.none { it.isDigit() } && "build" !in line.lowercase(), line)
        }
        val off = MotionCheckRules.phone(MotionChoice.OFF, 1f, powerSave = false)
        assertEquals(off.result, AppearanceChoiceRules.motionFixOnCard(off))
        assertNull(AppearanceChoiceRules.motionFixOnCard(MotionCheckRules.phone(MotionChoice.EXPRESSIVE, 1f, powerSave = false)))
        assertNull(AppearanceChoiceRules.motionFixOnCard(MotionCheckRules.mac(MotionChoice.SUBTLE, false, false)))
        assertTrue(FoldPostureRules.NOT_READ.startsWith("Fold:") && "open" !in FoldPostureRules.NOT_READ)
        assertTrue("Motion check" !in AppearanceChoiceRules.MOTION_NOTE)
    }
    @Test
    fun theChoicesAreTheBoxsOwnRowsAndTheMotionCheckReadsAsOneLine() {
        // g18 8: no card inside the Settings box's card.
        assertTrue(AppearanceChoiceRules.ROWS_FLAT)
        // g18 7, week 10 g20 4: one line at its dots, under the result, naming only the device's own settings in plain
        // words; Navilife's own Motion is the result line's ("Animations on · Subtle"), never said twice.
        val phone = MotionCheckRules.phone(null, 1f, powerSave = false)
        assertEquals("This phone: animations at normal speed · power saving off", AppearanceChoiceRules.motionCheckFacts(phone))
        assertEquals("This phone: animations removed · power saving on",
            AppearanceChoiceRules.motionCheckFacts(MotionCheckRules.phone(MotionChoice.SUBTLE, 0f, powerSave = true)))
        assertEquals("This phone: animations at 0.5× speed · power saving off",
            AppearanceChoiceRules.motionCheckFacts(MotionCheckRules.phone(null, 0.5f, powerSave = false)))
        assertEquals("This phone: animation speed not known · power saving off",
            AppearanceChoiceRules.motionCheckFacts(MotionCheckRules.phone(null, null, powerSave = false)))
        val mac = MotionCheckRules.mac(MotionChoice.SUBTLE, reduceMotion = true, lowPower = false)
        assertEquals("This Mac: Reduce Motion on · Low Power Mode off", AppearanceChoiceRules.motionCheckFacts(mac))
        for (c in listOf(phone, mac)) {
            val facts = AppearanceChoiceRules.motionCheckFacts(c)
            assertTrue("Navilife Motion" !in facts && "×:" !in facts && ": Off" !in facts && ": On" !in facts, facts)
        }
        // One part per device fact: the line breaks only between facts.
        assertEquals(phone.rows.size - 1, AppearanceChoiceRules.motionCheckFacts(phone).split(" · ").size)
    }

    @Test
    fun openedAppearanceNeverSaysTheThemeTwice() {
        // g20 2: opened, the line names what the rows hold and no value (the Theme row says "Dark").
        val open = AppearanceChoiceRules.headLine("dark", null, open = true)
        assertEquals("Theme, motion, done tasks, news ticker", open)
        listOf("Dark", "Light", "Auto", "Expressive").forEach { assertTrue(it !in open, open) }
        // Closed, the rows are hidden, so it says what's in force.
        assertEquals("Dark · Expressive motion", AppearanceChoiceRules.headLine(null, null, open = false))
        assertEquals("Auto · Subtle motion", AppearanceChoiceRules.headLine("system", MotionChoice.SUBTLE, open = false))
        assertEquals("Light · motion off", AppearanceChoiceRules.headLine("light", MotionChoice.OFF, open = false))
    }
}
